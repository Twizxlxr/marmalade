package com.nevin.marmalade.config;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.nevin.marmalade.Marmalade;
import net.fabricmc.loader.api.FabricLoader;

import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;

/** Loads and saves config/marmalade.json. Missing or unknown entries fall back to defaults. */
public final class ConfigManager {
	private static final Gson GSON = new GsonBuilder().setPrettyPrinting().serializeNulls().create();
	private static final Path FILE = FabricLoader.getInstance().getConfigDir().resolve(Marmalade.ID + ".json");

	private static ModConfig config = new ModConfig();

	private ConfigManager() {
	}

	private static boolean loaded;

	public static ModConfig get() {
		if (!loaded) {
			load();
		}
		return config;
	}

	public static void load() {
		loaded = true;
		moveOldFiles();
		if (Files.isRegularFile(FILE)) {
			try (Reader reader = Files.newBufferedReader(FILE, StandardCharsets.UTF_8)) {
				JsonElement tree = JsonParser.parseReader(reader);
				if (tree.isJsonObject()) {
					config = merge(tree.getAsJsonObject());
					renameExtraKeys(config);
				}
			} catch (Exception e) {
				Marmalade.LOGGER.error("Could not read {}, using defaults", FILE, e);
				try {
					Files.copy(FILE, FILE.resolveSibling(Marmalade.ID + ".json.broken"), StandardCopyOption.REPLACE_EXISTING);
				} catch (IOException ignored) {
				}
				config = new ModConfig();
			}
		}
		save();
	}

	/** What the mod's files were called before: "My Mod" at first, then TwizKit up to 1.16.0. */
	private static final String[] OLD_NAMES = {"twizkit", "mymod"};
	private static final String[] FILES = {".json", "-waypoints.json", "-chests.json", "-portals.json", "-map-limits.json", "-map"};

	/** Moves settings, waypoints, maps and the rest over from the mod's old names, once. Never replaces a newer file. */
	private static void moveOldFiles() {
		for (String suffix : FILES) {
			Path current = FILE.resolveSibling(Marmalade.ID + suffix);
			for (String oldName : OLD_NAMES) {
				Path old = FILE.resolveSibling(oldName + suffix);
				if (Files.exists(current) || !Files.exists(old)) {
					continue;
				}
				try {
					Files.move(old, current);
					Marmalade.LOGGER.info("Moved {} to {}", old.getFileName(), current.getFileName());
				} catch (IOException e) {
					Marmalade.LOGGER.warn("Could not move {}", old, e);
				}
			}
		}
	}

	/** Extra Keys are saved by key name, and the mod's own key names had its old name in them. */
	private static void renameExtraKeys(ModConfig c) {
		for (String oldName : OLD_NAMES) {
			String prefix = "key." + oldName + ".";
			for (String name : java.util.List.copyOf(c.extraKeys.keySet())) {
				if (name.startsWith(prefix)) {
					c.extraKeys.putIfAbsent("key." + Marmalade.ID + "." + name.substring(prefix.length()), c.extraKeys.get(name));
					c.extraKeys.remove(name);
				}
			}
		}
	}

	public static void save() {
		try {
			Files.createDirectories(FILE.getParent());
			Path tmp = FILE.resolveSibling(Marmalade.ID + ".json.tmp");
			try (Writer writer = Files.newBufferedWriter(tmp, StandardCharsets.UTF_8)) {
				GSON.toJson(config, writer);
			}
			Files.move(tmp, FILE, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
		} catch (IOException e) {
			Marmalade.LOGGER.error("Could not save {}", FILE, e);
		}
	}

	/** A detached copy for editing in the settings screen. */
	public static ModConfig copy(ModConfig source) {
		return merge(GSON.toJsonTree(source).getAsJsonObject());
	}

	/** Replaces the live settings with an edited copy and saves them. */
	public static void apply(ModConfig edited) {
		ModConfig next = copy(edited);
		// Not edited in the settings screen, and may have changed while it was open.
		next.hudPositions = new java.util.LinkedHashMap<>(config.hudPositions);
		next.slotLocks = new java.util.LinkedHashMap<>(config.slotLocks);
		config.waypoints.deathMarkers.forEach(next.waypoints.deathMarkers::putIfAbsent);
		next.lighting.fullbrightOn = config.lighting.fullbrightOn;
		config = next;
		save();
	}

	public static String toJson(ModConfig c) {
		return GSON.toJson(c);
	}

	/**
	 * Lays the saved values over a fresh default config. Missing sections or fields keep their
	 * defaults, and a value whose type no longer matches (after a setting changed type) is skipped
	 * instead of breaking the whole file.
	 */
	private static ModConfig merge(JsonObject saved) {
		JsonObject result = GSON.toJsonTree(new ModConfig()).getAsJsonObject();
		for (var section : saved.entrySet()) {
			JsonElement defaultSection = result.get(section.getKey());
			if (defaultSection == null || !defaultSection.isJsonObject() || !section.getValue().isJsonObject()) {
				continue;
			}
			JsonObject target = defaultSection.getAsJsonObject();
			if (target.isEmpty()) {
				// A map (such as saved HUD positions): keep every saved entry.
				result.add(section.getKey(), section.getValue());
				continue;
			}
			for (var field : section.getValue().getAsJsonObject().entrySet()) {
				JsonElement def = target.get(field.getKey());
				if (def != null && sameKind(def, field.getValue())) {
					target.add(field.getKey(), field.getValue());
				}
			}
		}
		try {
			ModConfig parsed = GSON.fromJson(result, ModConfig.class);
			fillNulls(parsed, new ModConfig());
			return parsed;
		} catch (RuntimeException e) {
			Marmalade.LOGGER.warn("Some settings could not be read and were reset", e);
			return new ModConfig();
		}
	}

	/** An unknown option name (for example a renamed choice) reads as null; put the default back. */
	private static void fillNulls(Object target, Object defaults) {
		for (var field : target.getClass().getFields()) {
			if (java.lang.reflect.Modifier.isStatic(field.getModifiers())) {
				continue;
			}
			try {
				Object value = field.get(target);
				Object def = field.get(defaults);
				if (value == null) {
					field.set(target, def);
				} else if (def != null && def.getClass().getName().startsWith(ModConfig.class.getName() + "$")) {
					fillNulls(value, def);
				}
			} catch (IllegalAccessException ignored) {
			}
		}
	}

	private static boolean sameKind(JsonElement a, JsonElement b) {
		if (a.isJsonObject() || b.isJsonObject()) {
			return a.isJsonObject() && b.isJsonObject();
		}
		if (a.isJsonArray() || b.isJsonArray()) {
			return a.isJsonArray() && b.isJsonArray();
		}
		if (!a.isJsonPrimitive() || !b.isJsonPrimitive()) {
			return false;
		}
		var pa = a.getAsJsonPrimitive();
		var pb = b.getAsJsonPrimitive();
		return pa.isBoolean() == pb.isBoolean() && pa.isNumber() == pb.isNumber() && pa.isString() == pb.isString();
	}
}
