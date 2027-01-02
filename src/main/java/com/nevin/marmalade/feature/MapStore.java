package com.nevin.marmalade.feature;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderSystem;
import com.nevin.marmalade.Marmalade;
import com.nevin.marmalade.config.SafeFile;
import java.nio.ByteBuffer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.ExternalTextureProvider;
import net.minecraft.client.renderer.texture.TextureResources;
import net.minecraft.resources.Identifier;
import org.jspecify.annotations.Nullable;
import org.lwjgl.system.MemoryUtil;

/**
 * Everywhere you've explored, saved as one PNG per 512x512-block region (unexplored is transparent), in
 * config/marmalade-map/&lt;server or world&gt;/&lt;dimension&gt;/r.X.Z.png. Filled from the minimap's chunk colours as you
 * play, and from a Xaero import. Regions load in the background and save every 30 seconds and when you leave.
 *
 * Dimensions with a roof (the Nether) also have a picture for every 16 blocks of height, in folders named after the
 * lowest block (y64 is 64 to 79), next to the one of whatever floor you saw last.
 *
 * How much light from torches, lamps and lava falls on a block is kept in its pixel's alpha: 255 for none, down to 240.
 */
public final class MapStore {
	public static final int REGION = 512;
	private static final int MAX_LOADED = 48;
	/** Regions kept only as small zoomed-out copies (64 KB each). */
	private static final int MAX_LOD = 1000;
	/** How long a frame may spend making and refreshing the map's pictures, so opening the map or zooming out doesn't stall it. */
	private static final long FRAME_NANOS = 1_500_000;
	private static long workUntil;
	private static boolean workedThisFrame;
	public static final int LOD = 128;
	private static final long SAVE_EVERY_MS = 30_000;
	private static final Path ROOT = FabricLoader.getInstance().getConfigDir().resolve(Marmalade.ID + "-map");
	private static final ExecutorService IO = Executors.newSingleThreadExecutor(r -> {
		Thread t = new Thread(r, "Marmalade map files");
		t.setDaemon(true);
		return t;
	});

	/** The picture that isn't of one height: the only one under open sky. */
	public static final int WHOLE = 127;
	/** How tall the layers of roofed dimensions are. */
	public static final int LAYER = 16;

	/** A second picture of only what's lit, drawn over the darkened map at night. */
	private static final class Glow {
		@Nullable TextureResources texture;
		@Nullable Identifier id;
		volatile boolean stale;
		long madeAt;

		void release(Minecraft mc) {
			if (texture != null) {
				mc.getTextureManager().release(id);
				texture.close();
				texture = null;
			}
		}
	}

	public static final class Region {
		public final int layer;
		public final int rx;
		public final int rz;
		/** ARGB per block, row by row (z then x); 0 = not explored. */
		public volatile int @Nullable [] pixels;
		volatile boolean loading;
		/** Someone needs every block, not only the small copy. */
		volatile boolean wantFull;
		volatile boolean dirty;
		/** Its file is there but couldn't be read, so what's drawn here isn't all of it yet. */
		volatile boolean unread;
		boolean textureDirty = true;
		/** The part of the region changed since the last upload (block coordinates inside it). */
		int dirtyX0 = 0, dirtyZ0 = 0, dirtyX1 = REGION, dirtyZ1 = REGION;
		long lodMadeAt;

		/** The whole region needs uploading again. */
		void wholeDirty() {
			dirtyX0 = dirtyZ0 = 0;
			dirtyX1 = dirtyZ1 = REGION;
			textureDirty = true;
		}
		long lastUsed;
		@Nullable TextureResources texture;
		 Identifier textureId;
		/** A quarter-size copy (128x128) for zoomed-out views; kept when the full pixels are let go. */
		volatile int @Nullable [] lod;
		/** The small copy changed since its texture was filled. */
		volatile boolean lodNew;
		boolean lodDirty = true;
		@Nullable TextureResources lodTexture;
		@Nullable Identifier lodTextureId;

		/** Nothing explored in it: there's nothing to draw. */
		public volatile boolean empty;
		/** Something in it is lit. */
		volatile boolean lit;
		final Glow glow = new Glow(), smallGlow = new Glow();

		Region(int layer, int rx, int rz) {
			this.layer = layer;
			this.rx = rx;
			this.rz = rz;
		}
	}

	/** Regions waiting to be read. */
	private static final java.util.concurrent.atomic.AtomicInteger LOADING = new java.util.concurrent.atomic.AtomicInteger();
	/** The zoomed-out map asks for this many at a time, so that what you're looking at now never waits behind what you've scrolled past. */
	private static final int MAX_WAITING = 24;
	private static final Map<Long, Region> regions = new ConcurrentHashMap<>();
	private static @Nullable String folder;
	private static long lastSave = System.currentTimeMillis();
	private static @Nullable ByteBuffer upload;
	private static int textureCounter;

	private MapStore() {
	}

	/** Runs file work after everything already waiting; closing the game waits for it. */
	static void inBackground(Runnable work) {
		IO.execute(work);
	}

	private static long key(int layer, int rx, int rz) {
		return (long) layer << 56 | (rx & 0xFFFFFFFL) << 28 | rz & 0xFFFFFFFL;
	}

	/** How brightly a map pixel is lit by the blocks around it, 0 to 15. */
	static int light(int argb) {
		return argb == 0 ? 0 : 255 - (argb >>> 24);
	}

	/** A map pixel with this much light on it. */
	static int withLight(int argb, int light) {
		return argb & 0xFFFFFF | 255 - light << 24;
	}

	/** A map pixel as it's drawn: solid, or nothing where it's unexplored. */
	static int solid(int argb) {
		return argb == 0 ? 0 : argb | 0xFF000000;
	}

	/** How strongly each light level shows, about as bright as it looks in the game. */
	private static final int[] GLOW = new int[16];

	static {
		for (int level = 0; level < 16; level++) {
			float f = level / 15F;
			float plain = f / (4 - 3 * f);
			float lifted = 1 - (float) Math.pow(1 - plain, 4);
			GLOW[level] = Math.round(255 * (plain + lifted) / 2) << 24;
		}
	}

	/** A map pixel for the picture of what's lit: the more light, the more of it shows. */
	static int glow(int argb) {
		return GLOW[light(argb) & 15] | argb & 0xFFFFFF;
	}

	private static final int EXPLORED = 1, IS_LIT = 2;

	/** What's in these pixels: EXPLORED if anything is, IS_LIT if there's light on any of it. */
	private static int contents(int[] pixels) {
		int found = 0;
		for (int argb : pixels) {
			if (argb != 0) {
				found |= light(argb) == 0 ? EXPLORED : EXPLORED | IS_LIT;
			}
		}
		return found;
	}

	static String safe(String text) {
		return text.replaceAll("[^A-Za-z0-9._-]", "_");
	}

	public static Path folderFor(String context, String dimension) {
		return ROOT.resolve(safe(context)).resolve(safe(dimension));
	}

	private static Path file(Path dir, int layer, int rx, int rz) {
		return (layer == WHOLE ? dir : dir.resolve("y" + layer * LAYER)).resolve("r." + rx + "." + rz + ".png");
	}

	/** The layers there are pictures of here, lowest first. */
	private static volatile int[] layers = {};

	public static int[] layers() {
		return layers;
	}

	/** Looks which layers there are, on the file thread; the answer shows up in {@link #layers()}. */
	public static void lookForLayers() {
		Path dir = currentDir();
		if (dir == null) {
			return;
		}
		// new ones may not be saved yet
		int[] open = regions.values().stream().filter(region -> region.layer != WHOLE && region.dirty).mapToInt(region -> region.layer).toArray();
		IO.execute(() -> {
			var saved = java.util.stream.IntStream.empty();
			try (var folders = Files.list(dir)) {
				saved = java.util.Arrays.stream(folders.map(path -> path.getFileName().toString()).filter(name -> name.matches("y-?\\d{1,3}"))
						.mapToInt(name -> Math.floorDiv(Integer.parseInt(name.substring(1)), LAYER)).toArray());
			} catch (java.io.IOException e) {
				// none yet
			}
			layers = java.util.stream.IntStream.concat(java.util.Arrays.stream(open), saved).distinct().sorted().toArray();
		});
	}

	/** Switches to the current server/world and dimension, saving and dropping the old one. */
	public static void use(@Nullable String context, @Nullable String dimension) {
		String next = context == null || dimension == null ? null : context + "|" + dimension;
		if (next == null ? folder == null : next.equals(folder)) {
			return;
		}
		// no waiting for the files: anything read back later is read after these are written
		saveAll();
		Minecraft mc = Minecraft.getInstance();
		for (Region region : regions.values()) {
			release(mc, region);
		}
		regions.clear();
		layers = new int[0];
		folder = next;
	}

	static @Nullable Path currentDir() {
		if (folder == null) {
			return null;
		}
		String[] parts = folder.split("\\|", 2);
		return folderFor(parts[0], parts[1]);
	}

	/** The region, loading it in the background if needed (pixels stay null until loaded). */
	public static Region region(int layer, int rx, int rz) {
		Region region = regions.computeIfAbsent(key(layer, rx, rz), k -> new Region(layer, rx, rz));
		region.lastUsed = System.currentTimeMillis();
		if (region.pixels == null) {
			region.wantFull = true;
			load(region);
		}
		return region;
	}

	/** Starts reading a region's file in the background, unless that's already happening. */
	private static void load(Region region) {
		synchronized (region) {
			if (region.loading || region.pixels != null) {
				return;
			}
			region.loading = true;
		}
		Path dir = currentDir();
		LOADING.incrementAndGet();
		IO.execute(() -> {
			LOADING.decrementAndGet();
			warmUp();
			int[] pixels = dir == null ? new int[REGION * REGION] : read(file(dir, region.layer, region.rx, region.rz));
			region.unread = pixels == null;
			if (pixels == null) {
				pixels = new int[REGION * REGION];
			}
			// the slow part first, so the game never waits for it
			int found = contents(pixels);
			int[] lod = shrink(pixels);
			synchronized (region) {
				// keep anything drawn while it was loading
				int[] early = region.pixels;
				region.empty = early == null && found == 0;
				region.lit |= (found & IS_LIT) != 0;
				if (early != null) {
					for (int i = 0; i < pixels.length; i++) {
						if (early[i] != 0) {
							pixels[i] = early[i];
						}
					}
				}
				region.lod = lod;
				region.lodNew = true;
				region.lodDirty = early != null; // what was drawn since goes into the small copy a little later
				region.glow.stale = region.smallGlow.stale = true;
				if (early != null || region.wantFull) {
					region.pixels = pixels;
					region.wholeDirty();
				}
				region.loading = false;
			}
		});
	}

	/** The saved picture: blank if there's none (or it was damaged, and set aside), null if it can't be read right now. */
	static int @Nullable [] read(Path path) {
		int[] pixels = new int[REGION * REGION];
		if (Files.notExists(path)) {
			return pixels;
		}
		byte[] bytes = SafeFile.bytes(path);
		if (bytes == null) {
			return null;
		}
		try (NativeImage image = NativeImage.read(bytes)) {
			for (int z = 0; z < REGION && z < image.getHeight(); z++) {
				for (int x = 0; x < REGION && x < image.getWidth(); x++) {
					pixels[z * REGION + x] = image.getPixel(x, z);
				}
			}
			return pixels;
		} catch (Exception e) {
			Marmalade.LOGGER.warn("Map region {} is damaged: {}", path, e.toString());
			return SafeFile.setAside(path) ? new int[REGION * REGION] : null;
		}
	}

	/** The file couldn't be read when the region loaded: tries again, and puts what's in it under what was mapped since. */
	private static boolean catchUp(Region region, Path path, int[] drawn) {
		int[] saved = read(path);
		if (saved == null) {
			return false;
		}
		for (int i = 0; i < saved.length; i++) {
			if (drawn[i] == 0) {
				drawn[i] = saved[i];
			}
		}
		synchronized (region) {
			int[] live = region.pixels;
			if (live == null) {
				region.lod = shrink(drawn);
				region.lodNew = true;
			} else {
				for (int i = 0; i < saved.length; i++) {
					if (live[i] == 0) {
						live[i] = saved[i];
					}
				}
			}
		}
		int found = contents(drawn);
		region.empty &= found == 0;
		region.lit |= (found & IS_LIT) != 0;
		region.glow.stale = region.smallGlow.stale = true;
		region.unread = false;
		region.wholeDirty();
		region.lodDirty = true;
		return true;
	}

	static boolean write(Path path, int[] pixels) {
		try (NativeImage image = new NativeImage(REGION, REGION, true)) {
			for (int z = 0; z < REGION; z++) {
				for (int x = 0; x < REGION; x++) {
					image.setPixel(x, z, pixels[z * REGION + x]);
				}
			}
			// to a spare file first, so a picture is never left half written
			Files.createDirectories(path.getParent());
			Path temp = path.resolveSibling(path.getFileName() + ".tmp");
			image.writeToFile(temp);
			Files.move(temp, path, java.nio.file.StandardCopyOption.REPLACE_EXISTING);
			return true;
		} catch (Exception e) {
			Marmalade.LOGGER.warn("Could not save map region {}", path, e);
			return false;
		}
	}

	/** New colours for one chunk, from the minimap. */
	public static void putChunk(int layer, int cx, int cz, int[] argb) {
		if (folder == null) {
			return;
		}
		int rx = Math.floorDiv(cx * 16, REGION);
		int rz = Math.floorDiv(cz * 16, REGION);
		Region region = region(layer, rx, rz);
		// not while what's been read is being put in, or this chunk could get lost
		synchronized (region) {
			put(region, cx, cz, argb);
		}
	}

	private static void put(Region region, int cx, int cz, int[] argb) {
		int[] pixels = region.pixels;
		if (pixels == null) {
			// still loading: draw into a temporary array that gets merged in
			load(region); // in case it had only been read for its small copy
			if (region.pixels == null) {
				region.pixels = new int[REGION * REGION];
			}
			pixels = region.pixels;
		}
		int ox = Math.floorMod(cx * 16, REGION);
		int oz = Math.floorMod(cz * 16, REGION);
		boolean changed = false, lit = false;
		for (int i = 0; i < 256; i++) {
			int at = (oz + (i >> 4)) * REGION + ox + (i & 15);
			// nothing found there (solid rock at your height): what's known stays
			if (argb[i] != 0 && argb[i] != pixels[at]) {
				changed = true;
				lit |= light(argb[i]) != 0 || light(pixels[at]) != 0;
				pixels[at] = argb[i];
			}
		}
		if (!changed) {
			return;
		}
		region.empty = false;
		if (lit) {
			region.lit = true;
			region.glow.stale = true;
		}
		region.dirty = true;
		if (!region.textureDirty) {
			region.dirtyX0 = ox;
			region.dirtyZ0 = oz;
			region.dirtyX1 = ox + 16;
			region.dirtyZ1 = oz + 16;
		} else {
			region.dirtyX0 = Math.min(region.dirtyX0, ox);
			region.dirtyZ0 = Math.min(region.dirtyZ0, oz);
			region.dirtyX1 = Math.max(region.dirtyX1, ox + 16);
			region.dirtyZ1 = Math.max(region.dirtyZ1, oz + 16);
		}
		region.textureDirty = true;
		region.lodDirty = true;
	}

	/** Every tick: save now and then, and drop regions nobody has looked at for a while. */
	public static void tick(Minecraft mc) {
		String context = mc.level == null ? null : Place.context();
		String dimension = mc.level == null ? null : Waypoints.currentDimension(mc);
		use(context, dimension);
		long now = System.currentTimeMillis();
		if (now - lastSave > SAVE_EVERY_MS) {
			lastSave = now;
			saveAll();
		}
		if (regions.size() <= MAX_LOADED) {
			return;
		}
		List<Region> full = new ArrayList<>();
		for (Region region : regions.values()) {
			if (region.pixels != null && !region.loading) {
				full.add(region);
			}
		}
		if (full.size() > MAX_LOADED) {
			// let go of the full pixels of regions not looked at lately, keeping their small copy
			full.sort(Comparator.comparingLong(r -> r.lastUsed));
			for (int i = 0; i < full.size() - MAX_LOADED; i++) {
				Region region = full.get(i);
				if (region.dirty) {
					saveRegion(region);
				}
				if (region.lod == null || region.lodDirty) {
					region.lod = shrink(region.pixels);
					region.lodNew = true;
					region.lodDirty = false;
				}
				releaseFull(mc, region);
				region.wantFull = false;
				region.pixels = null;
			}
		}
		if (regions.size() > MAX_LOD) {
			List<Region> old = new ArrayList<>(regions.values());
			old.sort(Comparator.comparingLong(r -> r.lastUsed));
			for (int i = 0; i < old.size() - MAX_LOD; i++) {
				Region region = old.get(i);
				if (region.loading || region.dirty) {
					continue;
				}
				release(mc, region);
				regions.remove(key(region.layer, region.rx, region.rz));
			}
		}
	}

	/** Measuring runs: everything loaded needs saving again. */
	public static void testDirty() {
		regions.values().forEach(region -> region.dirty = region.pixels != null);
	}

	private static void saveRegion(Region region) {
		Path dir = currentDir();
		int[] pixels = region.pixels;
		if (dir == null || pixels == null || region.loading) {
			return;
		}
		region.dirty = false;
		int[] copy = pixels.clone();
		Path path = file(dir, region.layer, region.rx, region.rz);
		IO.execute(() -> {
			if (region.unread && !catchUp(region, path, copy) || !write(path, copy)) {
				region.dirty = true; // try again at the next save
			}
		});
	}

	/** Saves everything and waits until it's on disk: for leaving a world or closing the game. */
	public static void flush() {
		saveAll();
		try {
			IO.submit(() -> {
			}).get(15, java.util.concurrent.TimeUnit.SECONDS);
		} catch (Exception e) {
			Marmalade.LOGGER.warn("Map save did not finish in time", e);
		}
	}

	public static void saveAll() {
		for (Region region : regions.values()) {
			if (region.dirty) {
				saveRegion(region);
			} else if (region.unread && !region.loading && currentDir() != null) {
				Path path = file(currentDir(), region.layer, region.rx, region.rz);
				IO.execute(() -> {
					if (region.unread) {
						catchUp(region, path, new int[REGION * REGION]);
					}
				});
			}
		}
		IO.execute(BiomeMap::save);
	}

	// ---------------------------------------------------------------- textures for the world map screen

	/** Call once per frame before drawing regions. */
	public static void beginFrame() {
		workUntil = System.nanoTime() + FRAME_NANOS;
		workedThisFrame = false;
	}

	/** May another picture be made this frame? Always at least one, then as many as fit in the time. */
	private static boolean mayWork() {
		if (workedThisFrame && System.nanoTime() > workUntil) {
			return false;
		}
		workedThisFrame = true;
		return true;
	}

	/** A new texture showing these pixels as they are. */
	private static TextureResources makeTexture(String name, int[] argb, int size, boolean solid) {
		try (NativeImage image = new NativeImage(size, size, false)) {
			java.nio.IntBuffer out = MemoryUtil.memIntBuffer(image.getPointer(), size * size);
			for (int row = 0; row < size; row++) {
				fill(out, argb, row * size, size, solid);
			}
			return TextureResources.from2dImage(() -> name, image);
		}
	}

	/** Colours into a buffer for a texture: solid, or faded by how much light is on them. */
	private static void fill(java.nio.IntBuffer out, int[] argb, int from, int count, boolean solid) {
		for (int i = from; i < from + count; i++) {
			out.put(i, rgba(solid ? solid(argb[i]) : glow(argb[i])));
		}
	}

	private static boolean warm;

	/**
	 * Things that are slow only the first time, done on the file thread so that opening the world map isn't: Java
	 * runs code slowly until it has run it a lot, and loads a class when it's first used.
	 */
	private static void warmUp() {
		if (warm) {
			return;
		}
		warm = true;
		java.nio.IntBuffer out = MemoryUtil.memAllocInt(REGION * REGION);
		int[] blank = new int[REGION * REGION];
		for (int row = 0; row < REGION; row++) {
			fill(out, blank, row * REGION, REGION, row % 2 == 0);
		}
		MemoryUtil.memFree(out);
		XaeroImport.offer();
	}

	/** The region's texture, made or refreshed from its pixels; null while it's still loading. */
	public static @Nullable Identifier texture(Minecraft mc, Region region) {
		int[] pixels = region.pixels;
		if (pixels == null) {
			return null;
		}
		if (region.texture == null) {
			if (!mayWork()) {
				return null; // enough for this frame: it shows in the next one
			}
			region.textureDirty = false;
			region.texture = makeTexture("Marmalade map region", pixels, REGION, true);
			region.textureId = Identifier.fromNamespaceAndPath(Marmalade.ID, "map/" + (textureCounter++));
			mc.getTextureManager().registerProvider(region.textureId, new ExternalTextureProvider(region.texture));
			MapPerf.regionUploads++;
			return region.textureId;
		}
		if (region.textureDirty && mayWork()) {
			region.textureDirty = false;
			MapPerf.regionUploads++;
			if (upload == null) {
				upload = MemoryUtil.memAlloc(REGION * REGION * 4);
			}
			// only the changed part of the region
			int x0 = Math.clamp(region.dirtyX0, 0, REGION), z0 = Math.clamp(region.dirtyZ0, 0, REGION);
			int x1 = Math.clamp(region.dirtyX1, x0, REGION), z1 = Math.clamp(region.dirtyZ1, z0, REGION);
			if (x1 > x0 && z1 > z0) {
				ByteBuffer buf = upload;
				buf.clear();
				int at = 0;
				for (int z = z0; z < z1; z++) {
					int row = z * REGION;
					for (int x = x0; x < x1; x++, at += 4) {
						buf.putInt(at, rgba(solid(pixels[row + x])));
					}
				}
				buf.limit(at);
				RenderSystem.getDevice().createCommandEncoder().writeToTexture(region.texture.texture(), buf, 0, 0, x0, z0, x1 - x0, z1 - z0);
			}
		}
		return region.textureId;
	}

	/** A colour as the four bytes a texture wants (red, green, blue, alpha), for a buffer in the computer's own byte order. */
	static int rgba(int argb) {
		return LITTLE_ENDIAN ? argb & 0xFF00FF00 | argb >>> 16 & 0xFF | (argb & 0xFF) << 16 : Integer.rotateLeft(argb, 8);
	}

	private static final boolean LITTLE_ENDIAN = java.nio.ByteOrder.nativeOrder() == java.nio.ByteOrder.LITTLE_ENDIAN;

	private static void releaseFull(Minecraft mc, Region region) {
		if (region.texture != null) {
			mc.getTextureManager().release(region.textureId);
			region.texture.close();
			region.texture = null;
		}
		region.glow.release(mc);
		region.wholeDirty();
	}

	private static void release(Minecraft mc, Region region) {
		if (region.lodTexture != null) {
			mc.getTextureManager().release(region.lodTextureId);
			region.lodTexture.close();
			region.lodTexture = null;
		}
		if (region.texture != null) {
			mc.getTextureManager().release(region.textureId);
			region.texture.close();
			region.texture = null;
		}
		region.glow.release(mc);
		region.smallGlow.release(mc);
	}

	/** The picture of what's lit in a region, or null when nothing is (or it isn't ready). */
	public static @Nullable Identifier glowTexture(Minecraft mc, Region region, boolean small) {
		if (!region.lit) {
			return null;
		}
		Glow glow = small ? region.smallGlow : region.glow;
		int[] from = small ? region.lod : region.pixels;
		long now = System.currentTimeMillis();
		if (from != null && (glow.texture == null || glow.stale && now - glow.madeAt > 1000) && mayWork()) {
			glow.stale = false;
			glow.madeAt = now;
			int size = small ? LOD : REGION;
			if (glow.texture == null) {
				glow.texture = makeTexture("Marmalade map light", from, size, false);
				glow.id = Identifier.fromNamespaceAndPath(Marmalade.ID, "map/light" + (textureCounter++));
				mc.getTextureManager().registerProvider(glow.id, new ExternalTextureProvider(glow.texture));
			} else {
				writeTexture(glow.texture, from, size, false);
			}
		}
		return glow.texture == null ? null : glow.id;
	}

	/**
	 * Adds imported map colours for a region, only where nothing is mapped yet (or, to recolour, wherever the pixel
	 * is marked in {@code replace}). Merges into the loaded region if
	 * it's open for this server/world and dimension, otherwise into the file. Called from the import thread.
	 */
	public static synchronized void importRegion(String context, String dimension, int rx, int rz, int[] imported, boolean @Nullable [] replace) {
		String target = context + "|" + dimension;
		Region live = target.equals(folder) ? regions.get(key(WHOLE, rx, rz)) : null;
		if (live != null && live.pixels != null && !live.loading) {
			int[] pixels = live.pixels;
			for (int i = 0; i < pixels.length; i++) {
				if (pixels[i] == 0 || (replace != null && replace[i] && imported[i] != 0)) {
					pixels[i] = imported[i];
				}
			}
			live.empty = contents(pixels) == 0;
			live.dirty = true;
			live.wholeDirty();
			live.lodDirty = true;
			return;
		}
		Path path = file(folderFor(context, dimension), WHOLE, rx, rz);
		// on the file thread, after any save of the same region that's still waiting
		try {
			IO.submit(() -> {
				int[] pixels = read(path);
				if (pixels == null) {
					return;
				}
				for (int i = 0; i < pixels.length; i++) {
					if (pixels[i] == 0 || (replace != null && replace[i] && imported[i] != 0)) {
						pixels[i] = imported[i];
					}
				}
				write(path, pixels);
			}).get();
		} catch (Exception e) {
			Marmalade.LOGGER.warn("Could not add to map region {}", path, e);
		}
	}

	/** For zoomed-out views: the region, reading its file only if there's no small copy yet. */
	public static Region regionForLod(int layer, int rx, int rz) {
		Region region = regions.computeIfAbsent(key(layer, rx, rz), k -> new Region(layer, rx, rz));
		region.lastUsed = System.currentTimeMillis();
		if (region.lod == null && LOADING.get() < MAX_WAITING) {
			load(region);
		}
		return region;
	}

	/** The small copy's texture, made from the full pixels when they change. */
	public static @Nullable Identifier lodTexture(Minecraft mc, Region region) {
		int[] pixels = region.pixels;
		long nowMs = System.currentTimeMillis();
		if ((region.lod == null || (region.lodDirty && nowMs - region.lodMadeAt > 2000)) && pixels != null && !region.loading) {
			region.lodMadeAt = nowMs;
			region.lod = shrink(pixels);
			region.lodNew = true;
			region.lodDirty = false;
			region.smallGlow.stale |= region.lit;
		}
		int[] lod = region.lod;
		if (lod == null) {
			return null;
		}
		if (region.lodTexture == null) {
			if (!mayWork()) {
				return null;
			}
			region.lodNew = false;
			region.lodTexture = makeTexture("Marmalade map region (small)", lod, LOD, true);
			region.lodTextureId = Identifier.fromNamespaceAndPath(Marmalade.ID, "map/small" + (textureCounter++));
			mc.getTextureManager().registerProvider(region.lodTextureId, new ExternalTextureProvider(region.lodTexture));
		} else if (region.lodNew && mayWork()) {
			region.lodNew = false;
			writeTexture(region.lodTexture, lod, LOD, true);
		}
		return region.lodTextureId;
	}

	/** Averages 4x4 blocks into one pixel (ignoring unexplored ones). */
	private static int[] shrink(int[] pixels) {
		int[] out = new int[LOD * LOD];
		int step = REGION / LOD;
		for (int z = 0; z < LOD; z++) {
			for (int x = 0; x < LOD; x++) {
				int r = 0, g = 0, b = 0, light = 0, n = 0;
				for (int dz = 0; dz < step; dz++) {
					for (int dx = 0; dx < step; dx++) {
						int c = pixels[(z * step + dz) * REGION + x * step + dx];
						if (c != 0) {
							r += c >> 16 & 255;
							g += c >> 8 & 255;
							b += c & 255;
							light += light(c);
							n++;
						}
					}
				}
				out[z * LOD + x] = n == 0 ? 0 : withLight((r / n) << 16 | (g / n) << 8 | (b / n), Math.round(light / (float) n));
			}
		}
		return out;
	}

	private static void writeTexture(TextureResources texture, int[] argb, int size, boolean solid) {
		ByteBuffer buf = MemoryUtil.memAlloc(size * size * 4);
		try {
			java.nio.IntBuffer out = buf.asIntBuffer();
			for (int row = 0; row < size; row++) {
				fill(out, argb, row * size, size, solid);
			}
			RenderSystem.getDevice().createCommandEncoder().writeToTexture(texture.texture(), buf, 0, 0, 0, 0, size, size);
		} finally {
			MemoryUtil.memFree(buf);
		}
	}

	/** Region files saved for a server/world and dimension (for the import screen). */
	public static boolean hasSaved(String context, String dimension) {
		Path dir = folderFor(context, dimension);
		try (var files = Files.list(dir)) {
			return files.findAny().isPresent();
		} catch (Exception e) {
			return false;
		}
	}
}
