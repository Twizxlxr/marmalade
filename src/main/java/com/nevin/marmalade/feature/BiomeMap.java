package com.nevin.marmalade.feature;

import com.nevin.marmalade.Marmalade;
import com.nevin.marmalade.config.SafeFile;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.zip.GZIPInputStream;
import java.util.zip.GZIPOutputStream;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import org.jspecify.annotations.Nullable;

/**
 * The biome of everywhere you've explored, one per 4x4 blocks, saved next to the map's pictures as
 * b.X.Z.gz per 512x512-block region, so the world map can name the biome under your mouse.
 */
public final class BiomeMap {
	private static final int CELLS = MapStore.REGION / 4;
	private static final int MAX_LOADED = 64;

	private static final class Region {
		final List<String> names = new ArrayList<>();
		/** Per 4x4 blocks: 0 unknown, otherwise the place in names plus one. */
		final short[] cells = new short[CELLS * CELLS];
		boolean dirty;
		/** When to read the file again, if it was there but couldn't be read; 0 when all is well. */
		long retryAt;
	}

	/** Most recently used last. Only ever locked for a moment, so the game can look at it while files are read. */
	private static final LinkedHashMap<Path, Region> regions = new LinkedHashMap<>(16, 0.75F, true);
	/** Held while reading or writing files. The game itself never waits for this one. */
	private static final Object FILES = new Object();
	private static final Set<Path> asked = new HashSet<>();

	private BiomeMap() {
	}

	private static Path path(Path dir, int x, int z) {
		return dir.resolve("b." + Math.floorDiv(x, MapStore.REGION) + "." + Math.floorDiv(z, MapStore.REGION) + ".gz");
	}

	private static @Nullable Region loaded(Path path) {
		synchronized (regions) {
			Region region = regions.get(path);
			return region == null || region.retryAt != 0 && System.currentTimeMillis() > region.retryAt ? null : region;
		}
	}

	/** The region, read from its file if needed. */
	private static Region region(Path path) {
		Region region = loaded(path);
		if (region != null) {
			return region;
		}
		synchronized (FILES) {
			region = loaded(path);
			if (region != null) {
				return region;
			}
			region = read(path);
			Map.Entry<Path, Region> oldest = null;
			synchronized (regions) {
				regions.put(path, region);
				if (regions.size() > MAX_LOADED) {
					var entries = regions.entrySet().iterator();
					var entry = entries.next();
					oldest = Map.entry(entry.getKey(), entry.getValue());
					entries.remove();
				}
			}
			if (oldest != null && oldest.getValue().dirty) {
				write(oldest.getKey(), encode(oldest.getValue()));
			}
			return region;
		}
	}

	private static int cell(int x, int z) {
		return Math.floorMod(z, MapStore.REGION) / 4 * CELLS + Math.floorMod(x, MapStore.REGION) / 4;
	}

	/** Remembers the biome at a block. */
	public static void put(Path dir, int x, int z, String biome) {
		Region region = region(path(dir, x, z));
		synchronized (regions) {
			int name = region.names.indexOf(biome);
			if (name < 0) {
				region.names.add(biome);
				name = region.names.size() - 1;
			}
			int cell = cell(x, z);
			if (region.cells[cell] != name + 1) {
				region.cells[cell] = (short) (name + 1);
				region.dirty = true;
			}
		}
	}

	private static @Nullable String nameIn(Region region, int x, int z) {
		synchronized (regions) {
			int name = region.cells[cell(x, z)] - 1;
			return name < 0 || name >= region.names.size() ? null : region.names.get(name);
		}
	}

	/** The remembered biome id at a block, or null. */
	public static @Nullable String get(Path dir, int x, int z) {
		return nameIn(region(path(dir, x, z)), x, z);
	}

	/** Like get, but never waits for a file: null while the region is still being read. */
	private static @Nullable String getSoon(Path dir, int x, int z) {
		Path path = path(dir, x, z);
		Region region = loaded(path);
		if (region != null) {
			return nameIn(region, x, z);
		}
		synchronized (asked) {
			if (!asked.add(path)) {
				return null;
			}
		}
		MapStore.inBackground(() -> {
			region(path);
			synchronized (asked) {
				asked.remove(path);
			}
		});
		return null;
	}

	/** Writes whatever changed; run on the map's file thread. */
	static void save() {
		synchronized (FILES) {
			Map<Path, Region> out = new LinkedHashMap<>();
			synchronized (regions) {
				regions.forEach((path, region) -> {
					if (region.dirty && region.retryAt == 0) {
						region.dirty = false;
						// a quick copy, so the game never waits for the packing below
						Region copy = new Region();
						copy.names.addAll(region.names);
						System.arraycopy(region.cells, 0, copy.cells, 0, copy.cells.length);
						out.put(path, copy);
					}
				});
			}
			out.forEach((path, region) -> write(path, encode(region)));
		}
	}

	private static byte[] encode(Region region) {
		ByteArrayOutputStream bytes = new ByteArrayOutputStream();
		try (DataOutputStream out = new DataOutputStream(new GZIPOutputStream(bytes))) {
			out.writeByte(1);
			out.writeShort(region.names.size());
			for (String name : region.names) {
				out.writeUTF(name);
			}
			for (short cell : region.cells) {
				out.writeShort(cell);
			}
		} catch (IOException e) {
			throw new IllegalStateException(e);
		}
		return bytes.toByteArray();
	}

	private static void write(Path path, byte[] bytes) {
		try {
			Files.createDirectories(path.getParent());
			Path temp = path.resolveSibling(path.getFileName() + ".tmp");
			Files.write(temp, bytes);
			Files.move(temp, path, StandardCopyOption.REPLACE_EXISTING);
		} catch (IOException e) {
			Marmalade.LOGGER.warn("Could not save map biomes {}", path, e);
		}
	}

	private static Region read(Path path) {
		Region region = new Region();
		if (Files.notExists(path)) {
			return region;
		}
		byte[] bytes = SafeFile.bytes(path);
		if (bytes == null) {
			region.retryAt = System.currentTimeMillis() + 10_000; // and never saved over the file until then
			return region;
		}
		try (DataInputStream in = new DataInputStream(new GZIPInputStream(new ByteArrayInputStream(bytes)))) {
			in.readByte();
			int names = in.readShort();
			for (int i = 0; i < names; i++) {
				region.names.add(in.readUTF());
			}
			for (int i = 0; i < region.cells.length; i++) {
				region.cells[i] = in.readShort();
			}
			return region;
		} catch (IOException e) {
			Marmalade.LOGGER.warn("Map biomes {} are damaged: {}", path, e.toString());
			Region blank = new Region();
			if (!SafeFile.setAside(path)) {
				blank.retryAt = System.currentTimeMillis() + 10_000;
			}
			return blank;
		}
	}

	/** Remembers a freshly mapped chunk's biomes, at the height the map shows. */
	static void putChunk(ClientLevel level, int cx, int cz) {
		Path dir = MapStore.currentDir();
		if (dir == null) {
			return;
		}
		String[] ids = new String[16];
		for (int i = 0; i < 16; i++) {
			ids[i] = live(level, cx * 16 + 2 + i % 4 * 4, cz * 16 + 2 + i / 4 * 4);
		}
		// remembered on the file thread, as the region may have to be read first
		MapStore.inBackground(() -> {
			for (int i = 0; i < 16; i++) {
				if (ids[i] != null) {
					put(dir, cx * 16 + 2 + i % 4 * 4, cz * 16 + 2 + i / 4 * 4, ids[i]);
				}
			}
		});
	}

	private static @Nullable String live(ClientLevel level, int x, int z) {
		int y = Minimap.surface(level, x, z);
		if (y == Integer.MIN_VALUE) {
			return null;
		}
		return level.getBiome(x, Math.max(y, level.getMinY()), z).unwrapKey().map(key -> key.identifier().toString()).orElse(null);
	}

	/** The biome's name at a block of the current map, from the world if it's loaded or from what's remembered. */
	public static @Nullable String nameAt(Minecraft mc, int x, int z) {
		if (mc.level == null) {
			return null;
		}
		String id = live(mc.level, x, z);
		Path dir = MapStore.currentDir();
		if (id == null && dir != null) {
			id = getSoon(dir, x, z);
		}
		return id == null ? null : name(id);
	}

	/** The biome someone stands in. */
	public static @Nullable String nameAt(net.minecraft.world.entity.Entity entity) {
		var pos = entity.blockPosition();
		return entity.level().getBiome(pos.getX(), pos.getY(), pos.getZ()).unwrapKey().map(key -> name(key.identifier().toString())).orElse(null);
	}

	private static String name(String id) {
		Identifier key = Identifier.tryParse(id);
		if (key == null) {
			return id;
		}
		// a server's own biome may have no translation: make its id readable
		StringBuilder plain = new StringBuilder();
		for (String word : key.getPath().substring(key.getPath().lastIndexOf('/') + 1).split("_")) {
			if (!word.isEmpty()) {
				plain.append(plain.isEmpty() ? "" : " ").append(Character.toUpperCase(word.charAt(0))).append(word.substring(1));
			}
		}
		return Component.translatableWithFallback(key.toLanguageKey("biome"), plain.toString()).getString();
	}
}
