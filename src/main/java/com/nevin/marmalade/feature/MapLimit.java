package com.nevin.marmalade.feature;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.reflect.TypeToken;
import com.nevin.marmalade.Marmalade;
import java.io.Reader;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import org.jspecify.annotations.Nullable;

/**
 * How far the maps go, set by you per server or world and dimension: for servers with a border. It only hides
 * what's outside; nothing explored is deleted.
 */
public final class MapLimit {
	public static final int MIN_SIZE = 16;
	public static final int MAX_SIZE = 60_000_000;

	/** An area of sizeX by sizeZ blocks around a centre. */
	public record Limit(int sizeX, int sizeZ, int centerX, int centerZ) {
		public int minX() {
			return centerX - sizeX / 2;
		}

		public int minZ() {
			return centerZ - sizeZ / 2;
		}

		/** The first block past the east edge. */
		public int maxX() {
			return minX() + sizeX;
		}

		/** The first block past the south edge. */
		public int maxZ() {
			return minZ() + sizeZ;
		}
	}

	private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
	private static final Path FILE = FabricLoader.getInstance().getConfigDir().resolve(Marmalade.ID + "-map-limits.json");
	private static @Nullable Map<String, Limit> data;

	private MapLimit() {
	}

	private static Map<String, Limit> data() {
		if (data == null) {
			data = new LinkedHashMap<>();
			if (Files.isRegularFile(FILE)) {
				try (Reader reader = Files.newBufferedReader(FILE, StandardCharsets.UTF_8)) {
					Map<String, Limit> loaded = GSON.fromJson(reader, new TypeToken<Map<String, Limit>>() {
					}.getType());
					if (loaded != null) {
						loaded.forEach((key, limit) -> {
							if (limit != null && limit.sizeX() >= MIN_SIZE && limit.sizeZ() >= MIN_SIZE) {
								data.put(key, limit);
							}
						});
					}
				} catch (Exception e) {
					Marmalade.LOGGER.warn("Could not read {}", FILE, e);
				}
			}
		}
		return data;
	}

	private static @Nullable String key(Minecraft mc) {
		return mc.level == null ? null : Place.context() + "|" + Waypoints.currentDimension(mc);
	}

	/** The limit where you are now, or null for none. */
	public static @Nullable Limit here(Minecraft mc) {
		if (data().isEmpty()) {
			return null;
		}
		String key = key(mc);
		return key == null ? null : data().get(key);
	}

	/** Sets the limit where you are now; null removes it. */
	public static void set(Minecraft mc, @Nullable Limit limit) {
		String key = key(mc);
		if (key == null) {
			return;
		}
		if (limit == null) {
			data().remove(key);
		} else {
			data().put(key, limit);
		}
		Minimap.redraw();
		try (Writer writer = Files.newBufferedWriter(FILE, StandardCharsets.UTF_8)) {
			GSON.toJson(data(), writer);
		} catch (Exception e) {
			Marmalade.LOGGER.warn("Could not save {}", FILE, e);
		}
	}

	/** The server's own world border, when it has set one. */
	public static @Nullable Limit serverBorder(Minecraft mc) {
		if (mc.level == null) {
			return null;
		}
		var border = mc.level.getWorldBorder();
		// untouched borders are about 60 million blocks wide
		if (border.getSize() > 59_000_000 || border.getSize() < MIN_SIZE) {
			return null;
		}
		int size = (int) Math.round(border.getSize());
		return new Limit(size, size, (int) Math.round(border.getCenterX()), (int) Math.round(border.getCenterZ()));
	}

	/** Reads a whole number as people type them: 10000, 10,000, 10k or 1.5k. Null when it isn't one. */
	public static @Nullable Integer number(String text) {
		String t = text.trim().toLowerCase(Locale.ROOT).replace(",", "").replace(" ", "").replace("_", "");
		double times = 1;
		if (t.endsWith("k") || t.endsWith("m")) {
			times = t.endsWith("k") ? 1_000 : 1_000_000;
			t = t.substring(0, t.length() - 1);
		}
		if (!t.matches("-?\\d+(\\.\\d+)?")) {
			return null;
		}
		double value = Double.parseDouble(t) * times;
		return Math.abs(value) > MAX_SIZE || value != Math.rint(value) ? null : (Integer) (int) value;
	}
}
