package com.nevin.marmalade.dev;

import com.nevin.marmalade.Marmalade;
import com.nevin.marmalade.config.ConfigManager;
import com.nevin.marmalade.config.ModConfig;
import com.nevin.marmalade.feature.ChestMemory;
import com.nevin.marmalade.feature.Waypoints;
import com.nevin.marmalade.gui.*;
import com.nevin.marmalade.recipes.CraftHelperScreen;
import com.nevin.marmalade.recipes.PotionPanel;
import com.nevin.marmalade.recipes.RecipeScreen;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.BrewingStandScreen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.world.inventory.BrewingStandMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.alchemy.Potions;

/** The fifth part of the self-test: every menu in every theme, with the texture pack and then without one. */
final class AuditThemes {
	private static final int STEP = 8;
	private static final String[] LOOKS = {"pack", "default", "dark", "light", "minecraft"};
	private static final String[] SCREENS = {"settings", "sliders", "recipe", "craft", "brewing", "inventory", "find", "waypoints", "waypoint", "limit", "formatter", "map", "gallery"};
	private static int step;
	private static int wait = 20;

	private AuditThemes() {
	}

	private static void result(String name, String details, boolean ok) {
		Marmalade.LOGGER.info("SELFTEST {}: {} -> {}", name, details, ok ? "PASS" : "FAIL");
	}

	private static void look(Minecraft mc, int look) {
		ModConfig.Menus menus = ConfigManager.get().menus;
		menus.theme = switch (look) {
			case 1 -> ModConfig.Theme.DEFAULT;
			case 2 -> ModConfig.Theme.DARK;
			case 3 -> ModConfig.Theme.LIGHT;
			default -> ModConfig.Theme.TEXTURE_PACK;
		};
		menus.fallback = look == 4 ? ModConfig.Fallback.MINECRAFT : ModConfig.Fallback.DARK;
		if (look == 4) {
			mc.gui.setScreen(null);
			var packs = mc.getResourcePackRepository();
			packs.setSelected(packs.getSelectedIds().stream().filter(id -> !id.startsWith("file/")).toList());
			mc.reloadResourcePacks();
			wait = 20;
		}
	}

	private static void open(Minecraft mc, int screen) {
		mc.gui.setScreen(switch (screen) {
			case 0 -> {
				SettingsScreen.presetPage("Other");
				yield new SettingsScreen(null);
			}
			case 1 -> {
				SettingsScreen.presetPage("Map");
				yield new SettingsScreen(null);
			}
			case 2 -> new RecipeScreen(null, new ItemStack(Items.PISTON));
			case 3 -> new CraftHelperScreen(null, new ItemStack(Items.ENCHANTING_TABLE));
			case 4 -> {
				PotionPanel.testChoose(Potions.SWIFTNESS, 1, 1);
				yield new BrewingStandScreen(new BrewingStandMenu(0, mc.player.getInventory()), mc.player.getInventory(), net.minecraft.network.chat.Component.literal("Brewing Stand"));
			}
			case 5 -> new InventoryScreen(mc.player);
			case 6 -> {
				ChestMemory.testPut(mc.player.getBlockX() + 12, mc.player.getBlockY(), mc.player.getBlockZ() + 5, new ItemStack(Items.SUGAR, 12), new ItemStack(Items.PISTON, 3));
				yield new ChestSearchScreen(null);
			}
			case 7 -> new WaypointListScreen(null);
			case 8 -> new WaypointEditScreen(null, Waypoints.create(mc), true);
			case 9 -> new MapLimitScreen(null);
			case 10 -> new TextFormatterScreen(null);
			case 11 -> new WorldMapScreen(null);
			default -> new ScreenshotGalleryScreen(null);
		});
	}

	/** True when finished. */
	static boolean tick(Minecraft mc, int t) {
		if (mc.gui.overlay() != null || wait > 0) {
			wait--; // textures are reloading
			return false;
		}
		if (t % STEP != 0) {
			return false;
		}
		int look = step / 2 / SCREENS.length, screen = step / 2 % SCREENS.length;
		if (step % 2 == 1) {
			AuditRunner.shot(mc, "theme_" + LOOKS[look] + "_" + SCREENS[screen]);
			step++;
			return false;
		}
		if (look == LOOKS.length) {
			mc.gui.setScreen(null);
			ChestMemory.testClear();
			ConfigManager.get().menus.theme = ModConfig.Theme.TEXTURE_PACK;
			ConfigManager.get().menus.fallback = ModConfig.Fallback.DARK;
			result("no pack UI", Ui.describe(), Ui.theme() == ModConfig.Theme.DARK);
			return true;
		}
		if (screen == 0) {
			if (look == 4 && mc.getResourcePackRepository().getSelectedIds().stream().anyMatch(id -> id.startsWith("file/"))) {
				look(mc, look);
				return false;
			}
			look(mc, look == 4 ? 0 : look);
			if (look == 4) {
				ConfigManager.get().menus.fallback = ModConfig.Fallback.MINECRAFT;
			}
			double worst = Ui.testContrast();
			result("theme " + LOOKS[look], Ui.describe() + String.format(java.util.Locale.ROOT, ", weakest text %.1f:1", worst), worst >= 3);
		}
		open(mc, screen);
		step++;
		return false;
	}
}
