package com.nevin.marmalade.feature;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderSystem;
import com.nevin.marmalade.Marmalade;
import com.nevin.marmalade.config.ConfigManager;
import java.nio.ByteBuffer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.BiomeColors;
import net.minecraft.client.renderer.texture.ExternalTextureProvider;
import net.minecraft.client.renderer.texture.TextureResources;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.DataLayer;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.level.material.MapColor;
import org.jspecify.annotations.Nullable;
import org.lwjgl.system.MemoryUtil;

/**
 * A surface-only minimap in vanilla map colours: no caves, no mobs. Under a roof (the Nether) it shows the floor at
 * your height, in layers. Each loaded chunk's colours are worked
 * out from the top block (shaded by height like a held map) and kept, refreshing a few chunks per tick.
 * They go into one fixed, north-up texture with a pixel per block; the HUD slides and turns that picture, so
 * blocks keep their shape at every angle.
 */
public final class Minimap {
	/** The minimap's size setting, in chunks shown from side to side at the normal zoom (a block is one GUI pixel). */
	public static final int MIN_CHUNKS = 4, MAX_CHUNKS = 12;
	/** Chunks along each side of the texture: the biggest map zoomed out and turned (272 blocks each way), plus room to walk. */
	private static final int TEXTURE_CHUNKS = 36;
	public static final int TEXTURE_SIZE = TEXTURE_CHUNKS * 16;
	/** How far you can walk from the texture's middle before it's moved along with you, in blocks. */
	private static final int SLACK = 10;
	/** Blocks per GUI pixel at each zoom level. */
	private static final float[] ZOOMS = {0.5F, 1F, 2F};
	private static final int UNKNOWN = 0xFF1A1C21;
	public static final int LIMIT_LINE = 0xFFE05A5A;
	private static MapLimit.@Nullable Limit limit;
	private static final int REFRESH_MS = 5000;
	/** Even with the same surface, work a chunk out again after this long (for changes under water or glass). */
	private static final int REWORK_MS = 60_000;
	private static final int CHUNKS_PER_TICK = 6;
	/** Of those, how many may be ones already mapped, so the rest of the map gets its turn. */
	private static final int REFRESHES_PER_TICK = 4;
	public static final Identifier TEXTURE = Identifier.fromNamespaceAndPath(Marmalade.ID, "minimap");
	public static final Identifier GLOW_TEXTURE = Identifier.fromNamespaceAndPath(Marmalade.ID, "minimap_light");

	/** @param surface a fingerprint of the chunk's top blocks and heights, to notice when nothing changed; {@code worked} when it was last worked out in full */
	private record ChunkColors(int[] argb, long made, long surface, long worked, int layer, int from) {
	}

	private static final it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap<ChunkColors> chunks = new it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap<>();
	/** Chunks whose colours changed since they were last put in the texture. */
	private static final it.unimi.dsi.fastutil.longs.LongOpenHashSet changed = new it.unimi.dsi.fastutil.longs.LongOpenHashSet();
	/** The whole texture needs filling again. */
	private static boolean allChanged = true;
	/** Which chunk each part of the texture holds. The texture wraps around, so walking only replaces the far edge. */
	private static final long[] held = new long[TEXTURE_CHUNKS * TEXTURE_CHUNKS];
	/** The texture's north-west chunk. */
	private static int originX, originZ;
	/** Saved regions that were still loading when the texture was filled. */
	private static final java.util.List<MapStore.Region> waitingFor = new java.util.ArrayList<>();
	private static @Nullable ClientLevel cachedFor;
	private static @Nullable TextureResources texture;
	private static @Nullable ByteBuffer pixels;
	/** The same picture with only what torches, lamps and lava light up, for the night. */
	private static @Nullable TextureResources glowTexture;
	private static @Nullable ByteBuffer glowPixels;
	/** Which parts of the texture have light in them. */
	private static final java.util.BitSet LIT = new java.util.BitSet();
	private static int zoom = 1;

	private Minimap() {
	}

	public static boolean enabled() {
		return ConfigManager.get().minimap.enabled;
	}

	/** Blocks shown from the centre to the edge. */
	public static float radiusBlocks() {
		return sizePixels() / 2F * ZOOMS[zoom];
	}

	/** The size setting in chunks. */
	public static int sizeChunks() {
		return Math.clamp(Math.round(ConfigManager.get().minimap.size / 16F), MIN_CHUNKS, MAX_CHUNKS);
	}

	/** The minimap's size on screen, in GUI pixels. */
	public static int sizePixels() {
		return sizeChunks() * 16;
	}

	public static float blocksPerPixel() {
		return ZOOMS[zoom];
	}

	public static void cycleZoom() {
		zoom = (zoom + 1) % ZOOMS.length;
	}

	/** Is another player drawn on the maps? Not yourself, and nobody who's invisible to you or in spectator mode. */
	public static boolean shows(Minecraft mc, net.minecraft.world.entity.player.Player other) {
		if (other == mc.player || other.isInvisibleTo(mc.player) || other.isSpectator()) {
			return false;
		}
		// the player keeps the tab list entry it first had, so ask for the one that's there now too
		var entry = mc.getConnection() == null ? null : mc.getConnection().getPlayerInfo(other.getUUID());
		return entry == null || entry.getGameMode() != net.minecraft.world.level.GameType.SPECTATOR;
	}

	/** Every dimension has a map now: roofed ones (the Nether) show the floor at your height. */
	public static boolean hasSurface(ClientLevel level) {
		return true;
	}

	/** Dimensions with a roof, mapped at your height rather than from the sky. */
	public static boolean roofed(ClientLevel level) {
		return level.dimensionType().hasCeiling();
	}

	/** The layer being mapped: by your height in roofed dimensions, otherwise always the whole. */
	private static int layer = MapStore.WHOLE;

	public static int layer() {
		return layer;
	}

	/** The layer for standing at a height. Two blocks past the edge still counts, so a step or a jump there doesn't switch back and forth. */
	static int layerAt(int current, int feetY) {
		int bottom = current * MapStore.LAYER;
		return current != MapStore.WHOLE && feetY >= bottom - 2 && feetY < bottom + MapStore.LAYER + 2 ? current : Math.floorDiv(feetY, MapStore.LAYER);
	}

	/** In roofed dimensions: the height the floor is looked for from (just above your feet). */
	private static int scanFromY;
	private static final BlockPos.MutableBlockPos SCAN = new BlockPos.MutableBlockPos();

	private static boolean open(ChunkAccess chunk, BlockPos pos) {
		BlockState state = chunk.getBlockState(pos);
		return state.isAir() || (!state.isSolid() && state.getFluidState().isEmpty());
	}

	/**
	 * The top block of a column: from the height map under open sky, or in roofed dimensions the floor below
	 * your level (out of any rock you're in, then down through air). MIN_VALUE when the chunk isn't loaded, or there's
	 * only rock.
	 */
	static int surface(ClientLevel level, int x, int z) {
		return surface(level, chunk(level, x >> 4, z >> 4), x, z);
	}

	private static int surface(ClientLevel level, @Nullable ChunkAccess chunk, int x, int z) {
		if (chunk == null) {
			return Integer.MIN_VALUE;
		}
		if (!roofed(level)) {
			return chunk.getHeight(Heightmap.Types.MOTION_BLOCKING, x & 15, z & 15);
		}
		int min = level.getMinY();
		int y = Math.min(scanFromY, level.getMaxY() - 1);
		int limit = y - 48;
		while (y > min && y > limit && !open(chunk, SCAN.set(x, y, z))) {
			y--;
		}
		if (!open(chunk, SCAN.set(x, y, z))) {
			return Integer.MIN_VALUE; // solid rock all the way down
		}
		limit = y - 96;
		while (y > min && y > limit && open(chunk, SCAN.set(x, y, z))) {
			y--;
		}
		return y;
	}

	/** Whether the server has really sent this chunk (level.hasChunk always says yes on the client). */
	private static boolean loaded(ClientLevel level, int cx, int cz) {
		return chunk(level, cx, cz) != null;
	}

	private static @Nullable ChunkAccess chunk(ClientLevel level, int cx, int cz) {
		return level.getChunkSource().getChunk(cx, cz, net.minecraft.world.level.chunk.status.ChunkStatus.FULL, false);
	}

	/** How old a chunk's colours may get: what you can see on the map stays fresh, the rest is only for the world map. */
	private static int refreshMs(int ring) {
		return ring <= 4 ? REFRESH_MS : ring <= 8 ? REFRESH_MS * 2 : REFRESH_MS * 6;
	}

	/** Chunks with nothing to draw in them (void, or not filled in yet), and when to look at them again. */
	private static final it.unimi.dsi.fastutil.longs.Long2LongOpenHashMap NOTHING = new it.unimi.dsi.fastutil.longs.Long2LongOpenHashMap();
	private static final int NOTHING_MS = 1000;

	// ---------------------------------------------------------------- colours per chunk

	public static void tick(Minecraft mc) {
		ClientLevel level = mc.level;
		if (level != cachedFor) {
			forgetChunks();
			cachedFor = level;
			layer = MapStore.WHOLE;
		}
		boolean record = ConfigManager.get().minimap.worldMap;
		if (!(enabled() || record) || level == null || mc.player == null || !hasSurface(level)) {
			return;
		}
		// refresh the chunks nearest you first: missing ones, then ones older than a few seconds
		ChunkPos centre = mc.player.chunkPosition();
		scanFromY = roofed(level) ? mc.player.getBlockY() + 2 : 0;
		int nowIn = roofed(level) ? layerAt(layer, mc.player.getBlockY()) : MapStore.WHOLE;
		if (nowIn != layer) {
			layer = nowIn;
			redraw(); // the parts that come from what's saved are of another layer now
		}
		int reach = (int) Math.ceil(radiusBlocks() * 1.5 / 16) + 1;
		if (record) {
			// the world map remembers everything loaded around you
			reach = Math.max(reach, Math.min(mc.options.getEffectiveRenderDistance(), 16));
		}
		long tickStarted = System.nanoTime();
		long now = System.currentTimeMillis();
		int done = 0, refreshed = 0;
		int budget = CHUNKS_PER_TICK;
		// never more than about 1.5 ms of mapping in one tick, however many chunks are waiting
		long deadline = tickStarted + 1_500_000L;
		for (int ring = 0; ring <= reach && done < budget; ring++) {
			int maxAge = refreshMs(ring);
			for (int dx = -ring; dx <= ring && done < budget; dx++) {
				for (int dz = -ring; dz <= ring && done < budget; dz++) {
					if (Math.max(Math.abs(dx), Math.abs(dz)) != ring) {
						continue;
					}
					int cx = centre.x() + dx;
					int cz = centre.z() + dz;
					long key = ChunkPos.pack(cx, cz);
					ChunkColors cached = chunks.get(key);
					boolean missing = cached == null || cached.layer() != layer;
					if (missing ? now < NOTHING.get(key) : refreshed >= REFRESHES_PER_TICK
							|| now - cached.made() <= (cached.from() == scanFromY ? maxAge : REFRESH_MS)) {
						continue;
					}
					if (loaded(level, cx, cz)) {
						if (missing) {
							// fill in missing chunks quickly after joining; refresh old ones gently
							budget = Math.max(budget, 32);
						} else {
							refreshed++;
						}
						if (done > 0 && System.nanoTime() > deadline) {
							budget = done;
							break;
						}
						long surface = readSurface(level, cx, cz);
						if (cached != null && cached.surface() == surface && now - cached.worked() < REWORK_MS) {
							if (cached.layer() != layer && record) {
								MapStore.putChunk(layer, cx, cz, cached.argb());
							}
							chunks.put(key, new ChunkColors(cached.argb(), now, surface, cached.worked(), layer, scanFromY));
							done++;
							continue;
						}
						int[] colors = colors(level, cx, cz);
						if (colors != null) {
							boolean same = cached != null && java.util.Arrays.equals(cached.argb(), colors);
							chunks.put(key, new ChunkColors(same ? cached.argb() : colors, now, surface, now, layer, scanFromY));
							if (!same) {
								changed.add(key);
								if (record) {
									MapStore.putChunk(MapStore.WHOLE, cx, cz, colors);
									BiomeMap.putChunk(level, cx, cz);
								}
							}
							if (record && layer != MapStore.WHOLE && (!same || cached.layer() != layer)) {
								MapStore.putChunk(layer, cx, cz, colors);
							}
						} else {
							NOTHING.put(key, now + NOTHING_MS);
						}
						done++;
					}
				}
			}
		}
		long spent = System.nanoTime() - tickStarted;
		MapPerf.tickCount++;
		MapPerf.tickNanos += spent;
		MapPerf.worstTickNanos = Math.max(MapPerf.worstTickNanos, spent);
		// forget chunks far away
		if (chunks.size() > 2000) {
			int keep = reach + 8;
			chunks.keySet().removeIf(key -> Math.abs(ChunkPos.getX(key) - centre.x()) > keep || Math.abs(ChunkPos.getZ(key) - centre.z()) > keep);
		}
	}

	/** The heights read by readSurface: the chunk plus one row to the north and west. */
	private static final int[] HEIGHTS = new int[17 * 17];

	/** The light on each of those columns, from blocks (not the sky). */
	private static final int[] LIGHTS = new int[16 * 16];

	/** Is the light on the ground worth keeping? Only where there are nights. Kept with the setting off too, so it's there when it's turned on. */
	private static boolean lights(ClientLevel level) {
		return level.dimensionType().hasSkyLight();
	}

	/** Reads a chunk's heights and light into HEIGHTS and LIGHTS, and returns a fingerprint of them and its top blocks. */
	private static long readSurface(ClientLevel level, int cx, int cz) {
		ChunkAccess chunk = chunk(level, cx, cz);
		int[] heights = HEIGHTS;
		ChunkAccess north = chunk(level, cx, cz - 1), west = chunk(level, cx - 1, cz), corner = chunk(level, cx - 1, cz - 1);
		// heights of this chunk plus one row to the north and west, for the shading
		// colours also depend on the resource pack and the colour setting
		long print = BlockTextureColors.enabled() ? BlockTextureColors.version() : 0;
		for (int hz = -1; hz < 16; hz++) {
			for (int hx = -1; hx < 16; hx++) {
				ChunkAccess in = hz < 0 ? hx < 0 ? corner : north : hx < 0 ? west : chunk;
				int height = heights[(hz + 1) * 17 + hx + 1] = surface(level, in, cx * 16 + hx, cz * 16 + hz);
				print = print * 0x9E3779B97F4A7C15L + height;
				if (hx >= 0 && hz >= 0) {
					// the block, and what lies on it (thin snow)
					print = print * 31 + System.identityHashCode(chunk.getBlockState(SCAN.set(cx * 16 + hx, height, cz * 16 + hz)));
					print = print * 31 + System.identityHashCode(chunk.getBlockState(SCAN.set(cx * 16 + hx, height + 1, cz * 16 + hz)));
				}
			}
		}
		var engine = lights(level) ? level.getLightEngine().getLayerListener(LightLayer.BLOCK) : null;
		DataLayer section = null;
		int sectionY = Integer.MIN_VALUE;
		for (int i = 0; i < 256; i++) {
			int light = 0;
			int height = heights[(i >> 4) * 17 + 17 + (i & 15) + 1];
			if (engine != null && height != Integer.MIN_VALUE) {
				// just above the ground, where a torch would stand
				int y = height + 1;
				if (y >> 4 != sectionY) {
					sectionY = y >> 4;
					section = engine.getDataLayerData(SectionPos.of(cx, sectionY, cz));
				}
				light = section == null ? 0 : section.get(i & 15, y & 15, i >> 4);
			}
			LIGHTS[i] = light;
			print = print * 31 + light;
		}
		return print;
	}

	/** Null while the chunk has no height data yet (just after it arrives), so it's tried again next tick. */
	private static int[] colors(ClientLevel level, int cx, int cz) {
		int[] out = new int[256];
		// under a roof, solid rock at your height stays open, so what's known of it isn't covered up
		boolean roofed = roofed(level);
		int unknown = roofed ? 0 : UNKNOWN;
		ChunkAccess chunk = chunk(level, cx, cz);
		if (chunk == null) {
			return null;
		}
		int[] heights = HEIGHTS;
		boolean textures = BlockTextureColors.enabled();
		int known = 0;
		BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
		for (int lz = 0; lz < 16; lz++) {
			for (int lx = 0; lx < 16; lx++) {
				int x = cx * 16 + lx;
				int z = cz * 16 + lz;
				int top = heights[(lz + 1) * 17 + lx + 1];
				if (top == Integer.MIN_VALUE) {
					out[lz * 16 + lx] = unknown;
					continue;
				}
				MapColor color = MapColor.NONE;
				int y = top;
				BlockState state = null;
				// skip blocks with no map colour (glass, air gaps) a few blocks down
				for (int k = 0; k < 6 && y > level.getMinY(); k++, y--) {
					pos.set(x, y, z);
					state = chunk.getBlockState(pos);
					color = state.getMapColor(level, pos);
					if (color != MapColor.NONE) {
						break;
					}
				}
				if (color == MapColor.NONE) {
					out[lz * 16 + lx] = unknown;
					continue;
				}
				// a thin snow layer doesn't count in the height map, so look one block up for it
				if (y == top) {
					pos.set(x, top + 1, z);
					BlockState above = chunk.getBlockState(pos);
					if (!above.isAir() && above.getMapColor(level, pos) == MapColor.SNOW) {
						state = above;
						color = MapColor.SNOW;
					}
					pos.set(x, y, z);
				}
				FluidState fluid = state.getFluidState();
				if (!fluid.isEmpty() && color == MapColor.WATER) {
					pos.set(x, y, z);
					int waterTint = level.getBlockTint(pos, BiomeColors.WATER_COLOR_RESOLVER);
					// find the ground under the water, to see it through shallow water
					int depth = 1;
					int floor = -1;
					for (int d = y - 1; d > y - 16 && d > level.getMinY(); d--) {
						pos.set(x, d, z);
						BlockState below = chunk.getBlockState(pos);
						if (below.getFluidState().isEmpty()) {
							MapColor floorColor = below.getMapColor(level, pos);
							floor = floorColor == MapColor.NONE ? -1 : blockColor(level, pos, below, floorColor, textures);
							break;
						}
						depth++;
					}
					out[lz * 16 + lx] = MapShading.water(floor, depth, waterTint);
				} else {
					int toNorth = orSelf(heights[lz * 17 + lx + 1], top);
					int toWest = orSelf(heights[(lz + 1) * 17 + lx], top);
					int northWest = orSelf(heights[lz * 17 + lx], top);
					pos.set(x, y, z);
					out[lz * 16 + lx] = MapShading.land(blockColor(level, pos, state, color, textures), y, toNorth, toWest, northWest);
				}
				int light = LIGHTS[lz * 16 + lx];
				if (light != 0) {
					out[lz * 16 + lx] = MapStore.withLight(out[lz * 16 + lx], light);
				}
				known++;
			}
		}
		return known == 0 && !roofed ? null : out;
	}

	private static int orSelf(int neighbour, int self) {
		return neighbour == Integer.MIN_VALUE ? self : neighbour;
	}

	/** The block's colour from its texture (with biome tint), or its map colour when textures are off. */
	private static int blockColor(ClientLevel level, BlockPos pos, BlockState state, MapColor color, boolean textures) {
		if (color == MapColor.SNOW) {
			return color.col;
		}
		if (textures) {
			int c = BlockTextureColors.inWorld(state, level, pos);
			if (c >= 0) {
				return c;
			}
		}
		return biomeColor(level, pos, color);
	}

	/** Grass, leaves and water take their biome's colour; everything else its vanilla map colour. */
	private static int biomeColor(ClientLevel level, BlockPos pos, MapColor color) {
		if (color == MapColor.GRASS) {
			return MapShading.grass(level.getBlockTint(pos, BiomeColors.GRASS_COLOR_RESOLVER));
		}
		if (color == MapColor.PLANT) {
			return MapShading.foliage(level.getBlockTint(pos, BiomeColors.FOLIAGE_COLOR_RESOLVER));
		}
		return color.col;
	}

	/** Fill the picture again from what's already mapped. */
	public static void redraw() {
		allChanged = true;
	}

	/** Tests: redraw every chunk from scratch. */
	public static void forgetChunks() {
		chunks.clear();
		changed.clear();
		NOTHING.clear();
		allChanged = true;
	}

	/** Test runs: is this chunk mapped at your height? */
	public static boolean mappedNow(int cx, int cz) {
		ChunkColors chunk = chunks.get(ChunkPos.pack(cx, cz));
		return chunk != null && chunk.layer() == layer;
	}

	public static int debugColorAt(int x, int z) {
		ChunkColors chunk = chunks.get(ChunkPos.pack(x >> 4, z >> 4));
		return chunk == null ? UNKNOWN : chunk.argb()[(z & 15) * 16 + (x & 15)] | 0xFF000000;
	}

	public static int debugLightAt(int x, int z) {
		ChunkColors chunk = chunks.get(ChunkPos.pack(x >> 4, z >> 4));
		return chunk == null ? 0 : MapStore.light(chunk.argb()[(z & 15) * 16 + (x & 15)]);
	}

	// ---------------------------------------------------------------- the picture

	/** Where a world position is in the texture, 0 to 1 (it wraps around past the edges). */
	public static float inTexture(double at) {
		double blocks = at % TEXTURE_SIZE;
		return (float) ((blocks < 0 ? blocks + TEXTURE_SIZE : blocks) / TEXTURE_SIZE);
	}

	/**
	 * Keeps the texture around you up to date: a new edge when you've walked far enough, otherwise only the
	 * chunks whose colours changed. Turning, zooming and small steps don't touch it.
	 */
	public static void updateTexture(Minecraft mc, double px, double pz) {
		long started = System.nanoTime();
		MapPerf.minimapFrames++;
		if (texture == null) {
			try (NativeImage blank = new NativeImage(TEXTURE_SIZE, TEXTURE_SIZE, true)) {
				var sampler = RenderSystem.getSamplerCache().getRepeat(com.mojang.renderpearl.api.textures.FilterMode.NEAREST);
				texture = TextureResources.from2dImage(() -> "Marmalade minimap", blank, sampler);
				glowTexture = TextureResources.from2dImage(() -> "Marmalade minimap light", blank, sampler);
			}
			mc.getTextureManager().registerProvider(TEXTURE, new ExternalTextureProvider(texture));
			mc.getTextureManager().registerProvider(GLOW_TEXTURE, new ExternalTextureProvider(glowTexture));
			pixels = MemoryUtil.memAlloc(TEXTURE_SIZE * TEXTURE_SIZE * 4);
			glowPixels = MemoryUtil.memAlloc(TEXTURE_SIZE * TEXTURE_SIZE * 4);
			allChanged = true;
		}
		limit = MapLimit.here(mc);
		double half = TEXTURE_SIZE / 2.0;
		if (Math.abs(px - originX * 16.0 - half) > SLACK || Math.abs(pz - originZ * 16.0 - half) > SLACK) {
			originX = (int) Math.round(px / 16) - TEXTURE_CHUNKS / 2;
			originZ = (int) Math.round(pz / 16) - TEXTURE_CHUNKS / 2;
			for (int cz = originZ; cz < originZ + TEXTURE_CHUNKS; cz++) {
				for (int cx = originX; cx < originX + TEXTURE_CHUNKS; cx++) {
					if (held[slot(cx, cz)] != ChunkPos.pack(cx, cz)) {
						changed.add(ChunkPos.pack(cx, cz));
					}
				}
			}
		}
		// saved areas that have finished loading since
		if (waitingFor.removeIf(region -> !region.loading)) {
			allChanged = true;
		}
		if (allChanged || changed.size() > 200) {
			allChanged = false;
			waitingFor.clear();
			for (int cz = originZ; cz < originZ + TEXTURE_CHUNKS; cz++) {
				for (int cx = originX; cx < originX + TEXTURE_CHUNKS; cx++) {
					int slot = slot(cx, cz);
					boolean lit = putPixels(cx, cz, (slot / TEXTURE_CHUNKS * 16 * TEXTURE_SIZE + slot % TEXTURE_CHUNKS * 16) * 4, TEXTURE_SIZE * 4);
					LIT.set(slot, lit);
					held[slot] = ChunkPos.pack(cx, cz);
				}
			}
			upload(texture, pixels, 0, 0, TEXTURE_SIZE);
			upload(glowTexture, glowPixels, 0, 0, TEXTURE_SIZE);
			MapPerf.minimapRebuilds++;
		} else {
			for (long key : changed) {
				int cx = ChunkPos.getX(key);
				int cz = ChunkPos.getZ(key);
				if (cx >= originX && cz >= originZ && cx < originX + TEXTURE_CHUNKS && cz < originZ + TEXTURE_CHUNKS) {
					int slot = slot(cx, cz);
					boolean lit = putPixels(cx, cz, 0, 16 * 4);
					upload(texture, pixels, slot % TEXTURE_CHUNKS * 16, slot / TEXTURE_CHUNKS * 16, 16);
					if (lit || LIT.get(slot)) {
						upload(glowTexture, glowPixels, slot % TEXTURE_CHUNKS * 16, slot / TEXTURE_CHUNKS * 16, 16);
						LIT.set(slot, lit);
					}
					held[slot] = key;
				}
			}
		}
		changed.clear();
		MapPerf.minimapFrameNanos += System.nanoTime() - started;
	}

	/** Where a chunk goes in the texture. */
	private static int slot(int cx, int cz) {
		return Math.floorMod(cz, TEXTURE_CHUNKS) * TEXTURE_CHUNKS + Math.floorMod(cx, TEXTURE_CHUNKS);
	}

	private static void upload(TextureResources to, ByteBuffer from, int x, int y, int size) {
		from.position(0).limit(size * size * 4);
		RenderSystem.getDevice().createCommandEncoder().writeToTexture(to.texture(), from, 0, 0, x, y, size, size);
		from.clear();
	}

	/** What's saved of a chunk's region, or null while it's being read. */
	private static int @Nullable [] saved(int layer, int cx, int cz) {
		MapStore.Region region = MapStore.region(layer, cx >> 5, cz >> 5);
		if (region.loading) {
			if (!waitingFor.contains(region)) {
				waitingFor.add(region);
			}
			return null;
		}
		return region.pixels;
	}

	/** Another layer's part of the map, shown darker where yours has nothing yet. */
	private static int faded(int argb) {
		return argb == 0 ? 0 : 0xFF000000 | (argb >> 16 & 255) * 2 / 5 << 16 | (argb >> 8 & 255) * 2 / 5 << 8 | (argb & 255) * 2 / 5;
	}

	/** One chunk's colours into the buffers: freshly mapped, else as saved for the world map, else blank. Returns whether any of it is lit. */
	private static boolean putPixels(int cx, int cz, int offset, int stride) {
		ChunkColors chunk = chunks.get(ChunkPos.pack(cx, cz));
		int[] fresh = chunk == null ? null : chunk.argb();
		int[] kept = null, under = null;
		int start = ((cz & 31) * MapStore.REGION + (cx & 31)) * 16;
		boolean lit = false;
		if ((fresh == null || layer != MapStore.WHOLE) && ConfigManager.get().minimap.worldMap) {
			kept = saved(layer, cx, cz);
			under = layer == MapStore.WHOLE ? null : saved(MapStore.WHOLE, cx, cz);
		}
		// past the map limit is only possible in chunks that reach over it
		boolean cut = limit != null && (cx * 16 < limit.minX() || cz * 16 < limit.minZ() || cx * 16 + 16 > limit.maxX() || cz * 16 + 16 > limit.maxZ());
		for (int z = 0; z < 16; z++) {
			int at = offset + z * stride;
			for (int x = 0; x < 16; x++, at += 4) {
				int argb = fresh == null ? 0 : fresh[z * 16 + x];
				if (argb == 0 && kept != null) {
					argb = kept[start + z * MapStore.REGION + x];
				}
				if (argb == 0 && under != null) {
					argb = faded(under[start + z * MapStore.REGION + x]);
				}
				if (argb == 0) {
					argb = UNKNOWN;
				}
				if (cut) {
					// blank past your map limit, with a thin line along it
					int wx = cx * 16 + x, wz = cz * 16 + z;
					if (wx < limit.minX() || wz < limit.minZ() || wx >= limit.maxX() || wz >= limit.maxZ()) {
						boolean edge = wx >= limit.minX() - 1 && wz >= limit.minZ() - 1 && wx <= limit.maxX() && wz <= limit.maxZ();
						argb = edge ? LIMIT_LINE : UNKNOWN;
					}
				}
				pixels.putInt(at, MapStore.rgba(argb | 0xFF000000));
				glowPixels.putInt(at, MapStore.rgba(MapStore.glow(argb)));
				lit |= MapStore.light(argb) != 0;
			}
		}
		return lit;
	}

	/** Is there any light from blocks on the picture? */
	public static boolean hasGlow() {
		return !LIT.isEmpty();
	}

	/**
	 * Colour to draw the map with: white by day, a dim blue at night, in between at dusk and dawn (and in
	 * storms), so the map matches the world. White where there's no sky or when turned off.
	 */
	public static int dayNightTint(Minecraft mc) {
		float night = night(mc);
		int r = Math.round(255 * (1 - 0.62F * night));
		int g = Math.round(255 * (1 - 0.56F * night));
		int b = Math.round(255 * (1 - 0.38F * night));
		return 0xFF000000 | r << 16 | g << 8 | b;
	}

	/** How dark it is outside, 0 by day to 1 at night; always 0 where the map doesn't get dark. */
	private static float night(Minecraft mc) {
		return mc.level == null || !lights(mc.level) || !ConfigManager.get().minimap.dayNight ? 0 : Math.clamp(mc.level.getSkyDarken() / 11F, 0F, 1F);
	}

	/**
	 * Colour to draw the picture of what's lit with, over the darkened map: the warm light of torches, fading in as
	 * it gets dark. 0 when there's no need to.
	 */
	public static int glowTint(Minecraft mc) {
		int alpha = Math.round(255 * night(mc));
		return alpha == 0 ? 0 : alpha << 24 | 0xFFE9C4;
	}

	/** Where a world position lands on the map, as an offset in texture pixels from the centre. */
	public static float[] toMap(double px, double pz, double x, double z, float yaw, boolean rotate) {
		float dx = (float) (x - px) / blocksPerPixel();
		float dz = (float) (z - pz) / blocksPerPixel();
		if (!rotate) {
			return new float[] {dx, dz};
		}
		float sin = Mth.sin((float) Math.toRadians(yaw));
		float cos = Mth.cos((float) Math.toRadians(yaw));
		// the inverse of the turn used when drawing the picture
		return new float[] {-cos * dx - sin * dz, sin * dx - cos * dz};
	}
}
