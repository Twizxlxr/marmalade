package com.nevin.marmalade;

import com.nevin.marmalade.config.ConfigManager;
import com.nevin.marmalade.feature.Fullbright;
import com.nevin.marmalade.feature.Zoom;
import com.nevin.marmalade.gui.SettingsScreen;
import com.nevin.marmalade.hooks.Hooks;
import net.fabricmc.api.ClientModInitializer;
import net.minecraft.client.Minecraft;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class Marmalade implements ClientModInitializer {
	public static final String ID = "marmalade";
	public static final Logger LOGGER = LoggerFactory.getLogger("Marmalade");

	@Override
	public void onInitializeClient() {
		ConfigManager.get();
		Keybinds.init();
		LOGGER.info("Loaded");
	}

	/** The test tools (dev package) are left out of the jar, so this is only true when run from the project. */
	private static final boolean TESTS = Marmalade.class.getResource("dev/AuditRunner.class") != null;

	/** Measuring run ("gradlew runPerf"): every part is timed. */
	public static final boolean PERF = TESTS && System.getProperty("marmalade.perf") != null;

	private static void testTick(Minecraft mc) {
		if (PERF) {
			com.nevin.marmalade.dev.PerfRunner.tick(mc);
		}
		if (System.getProperty("marmalade.audit") != null) {
			com.nevin.marmalade.dev.AuditRunner.tick(mc);
		}
		if (System.getProperty("marmalade.showcase") != null) {
			com.nevin.marmalade.dev.ShowcaseRunner.tick(mc);
		}
		if (System.getProperty("marmalade.testworld") != null) {
			com.nevin.marmalade.dev.TestWorldBuilder.tick(mc);
		}
	}

	/** Runs at the end of every client tick (from MinecraftMixin). */

	public static void onEndTick(Minecraft mc) {
		if (TESTS) {
			testTick(mc);
		}
		while (Keybinds.FULLBRIGHT.consumeClick()) {
			Fullbright.toggle(mc);
		}
		Hooks.reportIfNeeded(mc);
		Hooks.tick("Zoom", () -> Zoom.tick(mc));
		Hooks.tick("Fullbright", () -> Fullbright.tick(mc));
		Hooks.tick("Info overlay", () -> com.nevin.marmalade.hud.InfoOverlay.tick(mc));
		Hooks.tick("Durability guard", () -> com.nevin.marmalade.feature.DurabilityWatch.tick(mc));
		Hooks.tick("Food preview", () -> com.nevin.marmalade.feature.FoodInfo.tick(mc));
		Hooks.tick("Look-at info", () -> com.nevin.marmalade.feature.LookAtInfo.tick(mc));
		Hooks.tick("Waypoints", () -> com.nevin.marmalade.feature.Waypoints.tick(mc));
		Hooks.tick("Screenshots", () -> com.nevin.marmalade.feature.Screenshots.tick(mc));
		Hooks.tick("Restart countdown", () -> com.nevin.marmalade.feature.RestartCountdown.tick(mc));
		Hooks.tick("Tabbed-out alerts", () -> com.nevin.marmalade.feature.AwayAlerts.tick(mc));
		Hooks.tick("Chest memory", () -> com.nevin.marmalade.feature.ChestMemory.tick(mc));
		Hooks.tick("World map", () -> com.nevin.marmalade.feature.MapStore.tick(mc));
		Hooks.tick("Minimap", () -> com.nevin.marmalade.feature.Minimap.tick(mc));
		Hooks.tick("Item list", () -> com.nevin.marmalade.recipes.ItemListOverlay.tick(mc));
		Hooks.tick("Portal memory", () -> com.nevin.marmalade.feature.PortalMemory.tick(mc));
		Hooks.tick("Trail", () -> com.nevin.marmalade.feature.Trail.tick(mc));
		while (Keybinds.MINIMAP_ZOOM.consumeClick()) {
			com.nevin.marmalade.feature.Minimap.cycleZoom();
		}
		while (Keybinds.WORLD_MAP.consumeClick()) {
			if (mc.gui.screen() == null && mc.player != null) {
				mc.gui.setScreen(new com.nevin.marmalade.gui.WorldMapScreen(null));
			}
		}
		com.nevin.marmalade.gui.ChestSearchScreen.openNext();
		while (Keybinds.FIND_ITEM.consumeClick()) {
			if (mc.gui.screen() == null && mc.player != null) {
				mc.gui.setScreen(new com.nevin.marmalade.gui.ChestSearchScreen(null));
			}
		}
		while (Keybinds.WAYPOINT_ADD.consumeClick()) {
			if (mc.gui.screen() == null && mc.player != null) {
				mc.gui.setScreen(new com.nevin.marmalade.gui.WaypointEditScreen(null, com.nevin.marmalade.feature.Waypoints.create(mc), true));
			}
		}
		while (Keybinds.WAYPOINT_LIST.consumeClick()) {
			if (mc.gui.screen() == null && mc.player != null) {
				mc.gui.setScreen(new com.nevin.marmalade.gui.WaypointListScreen(null));
			}
		}
		while (Keybinds.ARMOR_HUD_TOGGLE.consumeClick()) {
			var armor = com.nevin.marmalade.config.ConfigManager.get().armorHud;
			armor.enabled = !armor.enabled;
			com.nevin.marmalade.config.ConfigManager.save();
			mc.gui.hud.setOverlayMessage(net.minecraft.network.chat.Component.literal("Armor HUD: " + (armor.enabled ? "On" : "Off")), false);
		}
		while (Keybinds.HUD_EDITOR.consumeClick()) {
			if (mc.gui.screen() == null) {
				mc.gui.setScreen(new com.nevin.marmalade.hud.HudEditorScreen(null));
			}
		}
		while (Keybinds.OPEN_SETTINGS.consumeClick()) {
			if (mc.gui.screen() == null) {
				mc.gui.setScreen(new SettingsScreen(null));
			}
		}
	}
}
