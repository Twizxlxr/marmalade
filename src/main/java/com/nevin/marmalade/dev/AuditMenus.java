package com.nevin.marmalade.dev;

import com.mojang.blaze3d.platform.InputConstants;
import com.nevin.marmalade.Marmalade;
import com.nevin.marmalade.config.ConfigManager;
import com.nevin.marmalade.feature.ChestMemory;
import com.nevin.marmalade.feature.ExtraKeys;
import com.nevin.marmalade.feature.ItemLabels;
import com.nevin.marmalade.feature.UiSounds;
import com.nevin.marmalade.gui.ChestSearchScreen;
import com.nevin.marmalade.gui.KeyBindsPage;
import com.nevin.marmalade.gui.SettingsScreen;
import com.nevin.marmalade.recipes.CraftHelperScreen;
import com.nevin.marmalade.recipes.CraftPlan;
import com.nevin.marmalade.recipes.PotionPanel;
import com.nevin.marmalade.recipes.RecipeIndex;
import com.nevin.marmalade.recipes.RecipeScreen;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.gui.screens.options.controls.KeyBindsList;
import net.minecraft.client.gui.screens.options.controls.KeyBindsScreen;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.item.alchemy.Potions;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.item.enchantment.EnchantmentInstance;
import net.minecraft.world.item.enchantment.Enchantments;

import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** The fourth part of the self-test: the Key Binds page, menu sounds, smooth scrolling, item labels and the Craft Helper. */
final class AuditMenus {
	private static double scrolled;
	private static int sounds;

	private AuditMenus() {
	}

	private static void result(String name, String details, boolean ok) {
		Marmalade.LOGGER.info("SELFTEST {}: {} -> {}", name, details, ok ? "PASS" : "FAIL");
	}

	private static KeyBindsList list(Minecraft mc) {
		return mc.gui.screen().children().stream().filter(KeyBindsList.class::isInstance).map(KeyBindsList.class::cast).findFirst().orElseThrow();
	}

	private static KeyBindsList.Entry row(Minecraft mc, net.minecraft.client.KeyMapping key) {
		return list(mc).children().stream().filter(e -> e instanceof KeyBindsPage.Row r && r.marmalade$key() == key).findFirst().orElseThrow();
	}

	private static KeyEvent key(int key) {
		return new KeyEvent(key, 0, 0, false);
	}

	private static ItemStack book(Minecraft mc, int level, net.minecraft.resources.ResourceKey<net.minecraft.world.item.enchantment.Enchantment> which) {
		return EnchantmentHelper.createBook(new EnchantmentInstance(mc.level.registryAccess().lookupOrThrow(Registries.ENCHANTMENT).getOrThrow(which), level));
	}

	/** One step a second; true when finished. */
	static boolean tick(Minecraft mc, int t) {
		if (t % 20 == 15) {
			AuditRunner.shot(mc, "menus_" + t / 20);
		}
		// in the middle of a glide
		if (t % 20 == 1 && (t / 20 == 3 || t / 20 == 7 || t / 20 == 10)) {
			AuditRunner.shot(mc, "menus_" + t / 20 + "_moving");
		}
		if (t % 20 != 0) {
			return false;
		}
		var c = mc.player.connection;
		switch (t / 20) {
			case 0 -> {
				c.sendCommand("gamemode survival");
				c.sendCommand("clear");
				c.sendCommand("give @s minecraft:oak_log 3");
				c.sendCommand("give @s minecraft:iron_ingot 2");
				c.sendCommand("give @s minecraft:stone 20");
				c.sendCommand("give @s minecraft:potion[potion_contents={potion:\"minecraft:strong_swiftness\"}]");
				c.sendCommand("give @s minecraft:enchanted_book[stored_enchantments={\"minecraft:mending\":1}]");
				c.sendCommand("give @s minecraft:enchanted_book[stored_enchantments={\"minecraft:efficiency\":5}]");
				c.sendCommand("give @s minecraft:enchanted_book[stored_enchantments={\"minecraft:fire_protection\":4,\"minecraft:unbreaking\":3}]");
				c.sendCommand("give @s minecraft:tipped_arrow[potion_contents={potion:\"minecraft:poison\"}] 12");
				labels(mc);
				plans(mc);
				everyPlan(mc);
				mc.gui.setScreen(new KeyBindsScreen(null, mc.options));
			}
			case 1 -> {
				var drop = mc.options.keyDrop;
				var row = row(mc, drop);
				int before = row.children().size();
				// the "+" comes right before the main key
				((Button) row.children().getFirst()).onPress(key(InputConstants.KEY_RETURN));
				boolean waiting = ((KeyBindsPage.Listener) mc.gui.screen()).marmalade$listening(drop, 0);
				mc.gui.screen().keyPressed(key(InputConstants.KEY_DELETE));
				String set = ExtraKeys.get(drop, 0).getName();
				int after = row.children().size();
				((Button) row(mc, mc.options.keyJump).children().getFirst()).onPress(key(InputConstants.KEY_RETURN));
				mc.gui.screen().keyPressed(key(InputConstants.KEY_DELETE));
				result("extra keys in Key Binds", "buttons " + before + " then " + after + ", waiting " + waiting + ", set " + set,
						before == 3 && after == 4 && waiting && set.equals("key.keyboard.delete") && !(mc.gui.screen() == null));
				list(mc).setScrollAmount(list(mc).children().indexOf(row) * 20 - 60);
			}
			case 2 -> {
				var page = (KeyBindsPage.Listener) mc.gui.screen();
				int all = list(mc).children().size();
				page.marmalade$search("waypoint");
				int waypoints = list(mc).children().size();
				page.marmalade$search("delete");
				int onDelete = list(mc).children().size();
				page.marmalade$search("zzzz");
				int none = list(mc).children().size();
				page.marmalade$search("inventory");
				int category = list(mc).children().size();
				page.marmalade$search("");
				result("search in Key Binds", all + " rows, waypoint " + waypoints + ", delete " + onDelete + ", nonsense " + none + ", inventory " + category + ", cleared " + list(mc).children().size(),
						waypoints >= 3 && waypoints < 8 && onDelete >= 3 && onDelete <= 5 && none == 0 && category > 3 && category < all && list(mc).children().size() == all);
			}
			case 3 -> {
				list(mc).setScrollAmount(0);
				list(mc).mouseScrolled(mc.gui.screen().width / 2.0, 120, 0, -6);
				scrolled = list(mc).scrollAmount();
			}
			case 4 -> {
				double now = list(mc).scrollAmount();
				ConfigManager.get().menus.smoothScrolling = false;
				list(mc).mouseScrolled(mc.gui.screen().width / 2.0, 120, 0, 1);
				double jumped = list(mc).scrollAmount();
				ConfigManager.get().menus.smoothScrolling = true;
				result("smooth scrolling", "right away " + scrolled + ", a second later " + now + ", switched off " + jumped, scrolled == 0 && now > 30 && jumped < now);
				((KeyBindsPage.Listener) mc.gui.screen()).marmalade$search("drop");
			}
			case 5 -> {
				((Button) row(mc, mc.options.keyDrop).children().getLast()).onPress(key(InputConstants.KEY_RETURN));
				boolean reset = ExtraKeys.get(mc.options.keyDrop, 0) == InputConstants.UNKNOWN;
				ExtraKeys.clearAll();
				result("reset takes extra keys away", "gone " + reset + ", left " + ExtraKeys.count(), reset && ExtraKeys.count() == 0);
				sounds = UiSounds.played;
				mc.gui.setScreen(new InventoryScreen(mc.player));
				result("opening sound", UiSounds.last, UiSounds.played == sounds + 1 && UiSounds.last.endsWith("toast.in"));
			}
			case 6 -> {
				var screen = (AbstractContainerScreen<?>) mc.gui.screen();
				sounds = UiSounds.played;
				StringBuilder heard = new StringBuilder();
				int click = 0;
				for (var slot : screen.getMenu().slots) {
					if (slot.hasItem() && slot.container == mc.player.getInventory()) {
						UiSounds.testQuiet();
						UiSounds.slot(slot, 0, net.minecraft.world.inventory.ContainerInput.PICKUP, ItemStack.EMPTY);
						heard.append(slot.getItem().getItem()).append('=').append(UiSounds.last).append(' ');
						click++;
					}
				}
				result("item sounds", heard.toString(), click >= 8 && UiSounds.played == sounds + click && heard.toString().contains("oak_log=minecraft:block.wood") && heard.toString().contains("stone=minecraft:block.stone"));
				var box = new EditBox(mc.font, 100, 20, net.minecraft.network.chat.Component.empty());
				box.setFocused(true);
				sounds = UiSounds.played;
				box.charTyped(new CharacterEvent('a'));
				int typed = UiSounds.played - sounds;
				ConfigManager.get().menus.sounds = false;
				UiSounds.testQuiet();
				box.charTyped(new CharacterEvent('b'));
				ConfigManager.get().menus.sounds = true;
				result("typing sound", "typed " + typed + ", switched off " + (UiSounds.played - sounds - typed), typed == 1 && UiSounds.played - sounds == 1);
				c.sendCommand("gamemode creative");
			}
			case 7 -> {
				mc.gui.setScreen(new CreativeModeInventoryScreen(mc.player, mc.player.connection.enabledFeatures(), false));
				mc.gui.screen().mouseScrolled(mc.gui.screen().width / 2.0, mc.gui.screen().height / 2.0, 0, -3);
			}
			case 8 -> {
				mc.gui.setScreen(null);
				mc.player.getInventory().setSelectedSlot(0);
			}
			case 9 -> sounds = UiSounds.played;
			case 10 -> mc.player.getInventory().setSelectedSlot(6);
			case 11 -> {
				result("hotbar tick", UiSounds.last + " \u00d7" + (UiSounds.played - sounds), UiSounds.played == sounds + 1 && UiSounds.last.endsWith("note_block.hat"));
				int px = mc.player.getBlockX(), py = mc.player.getBlockY(), pz = mc.player.getBlockZ();
				ChestMemory.testPut(px + 72, py, pz + 5, book(mc, 1, Enchantments.MENDING), new ItemStack(Items.REDSTONE, 40), new ItemStack(Items.IRON_INGOT, 3));
				ChestMemory.testPut(px - 90, py, pz + 9, book(mc, 3, Enchantments.UNBREAKING), book(mc, 1, Enchantments.MENDING), new ItemStack(Items.COBBLESTONE, 64), new ItemStack(Items.IRON_INGOT, 20));
				int mending = ChestMemory.more(book(mc, 1, Enchantments.MENDING)).stream().mapToInt(ChestMemory.Result::total).sum();
				int books = ChestMemory.search("enchanted book").stream().mapToInt(ChestMemory.Result::total).sum();
				int byName = ChestMemory.search("mending").stream().mapToInt(ChestMemory.Result::total).sum();
				result("find more of this", "mending books " + mending + " of " + books + ", typing mending " + byName, mending == 2 && books == 3 && byName == 2);
				mc.gui.setScreen(new InventoryScreen(mc.player));
				ChestSearchScreen.findMore(mc.gui.screen(), book(mc, 1, Enchantments.MENDING));
			}
			case 12 -> {
				boolean found = mc.gui.screen() instanceof ChestSearchScreen s && s.lineCount() == 3;
				result("find from an item", mc.gui.screen() + "", found);
				mc.gui.setScreen(new RecipeScreen(null, new ItemStack(Items.PISTON)));
			}
			case 13 -> mc.gui.setScreen(new CraftHelperScreen(null, new ItemStack(Items.PISTON)));
			case 14 -> {
				for (int n = 0; n < 11; n++) {
					mc.gui.screen().mouseScrolled(10, 10, 0, 1);
				}
			}
			case 15 -> mc.gui.setScreen(new CraftHelperScreen(null, new ItemStack(Items.ENCHANTING_TABLE)));
			case 16 -> mc.gui.setScreen(new CraftHelperScreen(null, new ItemStack(Items.STICK)));
			case 17 -> {
				ChestMemory.testClear();
				SettingsScreen.presetPage("Other");
				mc.gui.setScreen(new SettingsScreen(null));
			}
			case 18 -> mc.gui.setScreen(new InventoryScreen(mc.player));
			case 19 -> point(mc, 4);
			case 20 -> mc.gui.screen().keyPressed(key(InputConstants.KEY_H));
			case 21 -> {
				result("H over an item", mc.gui.screen() + "", mc.gui.screen() instanceof ChestSearchScreen);
				mc.gui.setScreen(null);
				potions(mc);
				c.sendCommand("clear");
				c.sendCommand("give @s minecraft:potion[potion_contents={potion:\"minecraft:water\"}] 1");
				c.sendCommand("give @s minecraft:nether_wart 5");
				c.sendCommand("give @s minecraft:redstone 2");
				ChestMemory.testPut(mc.player.getBlockX() + 72, mc.player.getBlockY(), mc.player.getBlockZ() + 5, new ItemStack(Items.SUGAR, 12));
				int bx = mc.player.getBlockX(), by = mc.player.getBlockY(), bz = mc.player.getBlockZ() + 2;
				c.sendCommand("setblock " + bx + " " + by + " " + bz + " minecraft:brewing_stand{Fuel:5b,Items:[{Slot:0b,id:\"minecraft:potion\",count:1,components:{\"minecraft:potion_contents\":{potion:\"minecraft:awkward\"}}}]}");
				PotionPanel.testChoose(null, 0, 0);
			}
			case 22 -> mc.gameMode.useItemOn(mc.player, net.minecraft.world.InteractionHand.MAIN_HAND, new net.minecraft.world.phys.BlockHitResult(
					mc.player.position().add(0, 0.5, 2), net.minecraft.core.Direction.NORTH, net.minecraft.core.BlockPos.containing(mc.player.position().add(0, 0, 2)), false));
			case 23 -> {
				var screen = mc.gui.screen();
				boolean stand = screen instanceof net.minecraft.client.gui.screens.inventory.BrewingStandScreen;
				int px = (screen.width + 176) / 2 + 30;
				boolean scrolls = stand && screen.mouseScrolled(px, screen.height / 2.0, 0, -2);
				boolean clicks = stand && screen.mouseClicked(new net.minecraft.client.input.MouseButtonEvent(px, screen.height / 2.0, new net.minecraft.client.input.MouseButtonInfo(InputConstants.MOUSE_BUTTON_LEFT, 0)), false);
				result("potion panel", screen + ", scrolls " + scrolls + ", clicks " + clicks, scrolls && clicks);
			}
			case 24 -> PotionPanel.testChoose(Potions.SWIFTNESS, 1, 1);
			case 25 -> {
				String text = PotionPanel.testText(mc.gui.screen());
				result("potion steps in the stand", text, text.startsWith("reached 1: [potion have 1] [nether_wart have 5] [sugar chest 7") && text.contains("[redstone have 2] [gunpowder missing]"));
				PotionPanel.testChoose(Potions.HARMING, 3, 2);
			}
			case 26 -> ChestMemory.testClear();
			case 27 -> {
				mc.player.closeContainer();
				mc.gui.setScreen(new net.minecraft.client.gui.screens.PauseScreen(true));
			}
			case 28 -> {
				Button button = mc.gui.screen().children().stream().filter(b -> b instanceof Button x && x.getMessage() == com.nevin.marmalade.feature.MenuButton.NAME)
						.map(Button.class::cast).findFirst().orElseThrow();
				String at = button.getX() + " " + button.getY();
				button.onPress(key(InputConstants.KEY_RETURN));
				result("Marmalade button in the Escape screen", at + " opens " + mc.gui.screen(), mc.gui.screen() instanceof SettingsScreen);
				mc.gui.setScreen(null);
				return true;
			}
			default -> {
			}
		}
		return false;
	}

	/** Puts the game's idea of the mouse over a hotbar slot of the open inventory. */
	private static void point(Minecraft mc, int slot) {
		try {
			var screen = (AbstractContainerScreen<?>) mc.gui.screen();
			var at = screen.getMenu().slots.stream().filter(s -> s.container == mc.player.getInventory() && s.getContainerSlot() == slot).findFirst().orElseThrow();
			int scale = mc.getWindow().getGuiScale();
			var left = AbstractContainerScreen.class.getDeclaredField("leftPos");
			var top = AbstractContainerScreen.class.getDeclaredField("topPos");
			left.setAccessible(true);
			top.setAccessible(true);
			double[] to = {(left.getInt(screen) + at.x + 8) * scale, (top.getInt(screen) + at.y + 8) * scale};
			for (int n = 0; n < 2; n++) {
				var field = net.minecraft.client.MouseHandler.class.getDeclaredField(n == 0 ? "xpos" : "ypos");
				field.setAccessible(true);
				field.setDouble(mc.mouseHandler, to[n]);
			}
		} catch (ReflectiveOperationException e) {
			throw new IllegalStateException(e);
		}
	}

	/** Every potion, in every form and strength, has steps that lead from water to it. */
	private static void potions(Minecraft mc) {
		var all = com.nevin.marmalade.recipes.PotionPlan.all();
		int kinds = 0, wrong = 0, longest = 0;
		long start = System.nanoTime();
		for (var potion : all) {
			for (String prefix : List.of("", "long_", "strong_")) {
				var kind = prefix.isEmpty() ? potion : com.nevin.marmalade.recipes.PotionPlan.kind(potion, prefix);
				if (kind == null) {
					continue;
				}
				for (Item form : List.of(Items.POTION, Items.SPLASH_POTION, Items.LINGERING_POTION)) {
					kinds++;
					var brews = com.nevin.marmalade.recipes.PotionPlan.brews(form, kind, i -> false);
					longest = Math.max(longest, brews.size());
					if (brews.isEmpty() || !com.nevin.marmalade.recipes.PotionPlan.same(brews.getLast().result(), PotionContents.createItemStack(form, kind))) {
						wrong++;
						Marmalade.LOGGER.warn("no way to brew {} {}", prefix, com.nevin.marmalade.recipes.PotionPlan.name(potion));
					}
				}
			}
		}
		String names = String.join(", ", all.stream().map(com.nevin.marmalade.recipes.PotionPlan::name).toList());
		String slow = String.join(" > ", com.nevin.marmalade.recipes.PotionPlan.brews(Items.POTION, Potions.SLOWNESS, i -> false).stream().map(b -> b.reagent().getItem().toString()).toList());
		result("every potion", String.format(java.util.Locale.ROOT, "%d effects, %d kinds, %d wrong, longest %d, %.2f ms each; slowness %s; %s", all.size(), kinds, wrong, longest, (System.nanoTime() - start) / 1e6 / kinds, slow, names),
				all.size() >= 15 && wrong == 0 && slow.equals("minecraft:nether_wart > minecraft:sugar > minecraft:fermented_spider_eye"));
	}

	private static void labels(Minecraft mc) {
		String text = "";
		for (ItemStack stack : List.of(book(mc, 1, Enchantments.MENDING), book(mc, 5, Enchantments.EFFICIENCY), book(mc, 2, Enchantments.FIRE_ASPECT), book(mc, 4, Enchantments.BANE_OF_ARTHROPODS),
				PotionContents.createItemStack(Items.POTION, Potions.STRONG_SWIFTNESS), PotionContents.createItemStack(Items.POTION, Potions.WATER), new ItemStack(Items.STONE))) {
			var label = ItemLabels.of(stack);
			text += (label == null ? "-" : label.name() + " " + label.level()).trim() + ", ";
		}
		result("item labels", text, text.equals("Mend, Eff V, FAsp II, BoA IV, Spee II, -, -, "));
	}

	private static CraftPlan plan(Minecraft mc, Item target, int amount, Map<Item, Integer> has) {
		return CraftPlan.make(has, Map.of(), RecipeIndex.context(mc), target, amount);
	}

	private static Item item(String id) {
		return BuiltInRegistries.ITEM.getValue(net.minecraft.resources.Identifier.withDefaultNamespace(id));
	}

	private static String text(CraftPlan plan) {
		StringBuilder text = new StringBuilder("missing ").append(plan.missing).append(" steps");
		plan.steps.forEach(s -> text.append(" [").append(s.made).append(' ').append(s.result).append(" from ").append(s.uses).append(']'));
		return text.toString();
	}

	private static void plans(Minecraft mc) {
		CraftPlan shelf = plan(mc, Items.BOOKSHELF, 1, Map.of(Items.OAK_LOG, 2, Items.BOOK, 1, Items.LEATHER, 1));
		result("craft helper bookshelf", text(shelf), shelf.missing.equals(Map.of(Items.LEATHER, 1, Items.SUGAR_CANE, 6)) && shelf.steps.getLast().result == Items.BOOKSHELF && shelf.steps.size() == 4);
		CraftPlan block = plan(mc, Items.IRON_BLOCK, 1, Map.of());
		result("craft helper iron block", text(block), block.missing.equals(Map.of(Items.RAW_IRON, 9)));
		CraftPlan table = plan(mc, Items.ENCHANTING_TABLE, 2, Map.of(Items.DIAMOND_BLOCK, 1));
		result("craft helper enchanting tables", text(table), table.missing.getOrDefault(Items.OBSIDIAN, 0) == 8 && !table.missing.containsKey(Items.DIAMOND) && !table.missing.containsKey(Items.DIAMOND_ORE));
		CraftPlan sword = plan(mc, Items.DIAMOND_SWORD, 1, Map.of(Items.BIRCH_LOG, 1, Items.DIAMOND, 1));
		CraftPlan piston = plan(mc, Items.PISTON, 4, Map.of());
		result("craft helper pistons", text(piston), piston.missing.keySet().equals(Set.of(Items.OAK_LOG, Items.COBBLESTONE, Items.RAW_IRON, Items.REDSTONE)));
		CraftPlan wool = plan(mc, item("red_bed"), 1, Map.of(item("black_wool"), 9));
		result("craft helper red bed", text(wool), wool.steps.getLast().result == item("red_bed"));
		result("craft helper diamond sword", text(sword), sword.missing.equals(Map.of(Items.DIAMOND, 1)) && sword.steps.stream().anyMatch(s -> s.result == Items.BIRCH_PLANKS));
	}

	/** Every item with a recipe: the steps must be in an order that works, and add up. */
	private static void everyPlan(Minecraft mc) {
		int count = 0, wrong = 0;
		long slowest = 0;
		String which = "";
		Map<String, List<String>> raws = new java.util.TreeMap<>();
		long start = System.nanoTime();
		for (Item item : BuiltInRegistries.ITEM) {
			if (!CraftPlan.possible(new ItemStack(item))) {
				continue;
			}
			count++;
			long one = System.nanoTime();
			CraftPlan plan = plan(mc, item, 3, Map.of());
			if (System.nanoTime() - one > slowest) {
				slowest = System.nanoTime() - one;
				which = item.toString();
			}
			plan.missing.keySet().forEach(raw -> {
				if (raw != item) {
					raws.computeIfAbsent(raw.toString().replace("minecraft:", ""), r -> new java.util.ArrayList<>()).add(item.toString().replace("minecraft:", ""));
				}
			});
			Set<Item> done = new HashSet<>();
			Map<Item, Integer> left = new java.util.HashMap<>(plan.missing);
			boolean ok = true;
			for (CraftPlan.Step step : plan.steps) {
				for (var use : step.uses.entrySet()) {
					ok &= left.merge(use.getKey(), -use.getValue(), Integer::sum) >= 0;
				}
				left.merge(step.result, step.made, Integer::sum);
				done.add(step.result);
			}
			ok &= done.contains(item) ? left.get(item) >= 3 : plan.missing.containsKey(item);
			if (!ok) {
				wrong++;
				if (wrong <= 5) {
					Marmalade.LOGGER.warn("plan for {}: {}", item, text(plan));
				}
			}
		}
		StringBuilder all = new StringBuilder();
		raws.forEach((raw, made) -> all.append(raw).append('=').append(made.size()).append('(').append(made.getFirst()).append(") "));
		Marmalade.LOGGER.info("RAWS {}", all);
		result("craft helper for everything", String.format(java.util.Locale.ROOT, "%d items, %d wrong, %.2f ms each, slowest %s %.1f ms", count, wrong,
				(System.nanoTime() - start) / 1e6 / count, which, slowest / 1e6), count > 700 && wrong == 0 && slowest < 100_000_000L);
	}
}
