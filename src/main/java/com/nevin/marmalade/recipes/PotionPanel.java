package com.nevin.marmalade.recipes;

import com.nevin.marmalade.gui.Ui;
import com.nevin.marmalade.config.ConfigManager;
import com.nevin.marmalade.feature.ChestMemory;
import com.nevin.marmalade.feature.SmoothScroll;
import com.nevin.marmalade.gui.ChestSearchScreen;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.BrewingStandScreen;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponents;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.inventory.BrewingStandMenu;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.alchemy.Potion;
import net.minecraft.world.item.alchemy.PotionContents;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * The Potion Helper, right of the brewing stand: pick a potion, and it lists what to put in, in order. It follows
 * the bottles in the stand to show which step is next. It only shows things; you put them in yourself.
 */
public final class PotionPanel {
	private static final int ACCENT = 0xFF5FD3BC;
	private static final int MAX_W = 160;
	private static final int MIN_W = 104;
	private static final int ROW = 18;
	private static final int TOP = 17;
	/** What a potion can come as: to drink, splash, lingering, or on arrows. */
	private static final Item[] FORMS = {Items.POTION, Items.SPLASH_POTION, Items.LINGERING_POTION, Items.TIPPED_ARROW};
	private static final String[] FORM_NAMES = {"Drink", "Splash", "Lingering", "Arrows"};
	private static final String[] KINDS = {"", "long_", "strong_"};
	private static final String[] KIND_NAMES = {"Normal", "Longer", "Stronger"};
	/** For when those don't fit. */
	private static final String[] SHORT_NAMES = {"Basic", "Long", "II"};

	/** Kept while you play, so the panel is how you left it. */
	private static @Nullable Holder<Potion> chosen;
	private static int form;
	private static int kind;
	private static double scroll;
	private static final SmoothScroll.Glide GLIDE = new SmoothScroll.Glide();

	private static List<Holder<Potion>> potions = List.of();
	private static @Nullable Object listedFor;
	private static List<Step> steps = List.of();
	private static @Nullable Object screenFor;
	private static Map<Item, List<ChestMemory.Location>> chests = Map.of();
	private static long updated;
	/** Items drawn this frame, for the tooltip, clicks and the Find Item key. */
	private static final List<Shown> SHOWN = new ArrayList<>();

	private record Shown(int x, int y, int w, int h, ItemStack stack) {
	}

	/** Something to put in. The result is what the bottles are afterwards; null for the fuel. */
	private record Step(ItemStack add, String note, boolean there, @Nullable ItemStack result) {
	}

	private PotionPanel() {
	}

	public static boolean active(Screen screen) {
		return screen instanceof BrewingStandScreen && ConfigManager.get().recipes.potionHelper && Minecraft.getInstance().player != null;
	}

	/** {x, y, width, height}, or null when there's no room. */
	private static int @Nullable [] area(Screen screen, int leftPos, int imageWidth) {
		int x = leftPos + imageWidth + 4;
		int w = Math.min(MAX_W, screen.width - 4 - x);
		int h = Math.min(screen.height - 8, 200);
		return !active(screen) || w < MIN_W ? null : new int[]{x, (screen.height - h) / 2, w, h};
	}

	private static BrewingStandMenu menu(Screen screen) {
		return ((BrewingStandScreen) screen).getMenu();
	}

	// ---------------------------------------------------------------- working it out

	private static void update(Screen screen) {
		Minecraft mc = Minecraft.getInstance();
		if (!RecipeIndex.ready()) {
			RecipeIndex.prepare(mc);
			return;
		}
		if (listedFor != mc.getConnection()) {
			listedFor = mc.getConnection();
			potions = PotionPlan.all();
		}
		if (screenFor != screen) {
			screenFor = screen;
			chests = ConfigManager.get().helpers.chestMemory ? ChestMemory.byItem() : Map.of();
			updated = 0;
		}
		// what you carry and what's in the stand changes while it's open
		if (chosen == null || System.currentTimeMillis() - updated < 250) {
			return;
		}
		updated = System.currentTimeMillis();
		Map<Item, Integer> have = new HashMap<>();
		int water = 0;
		for (var slot : menu(screen).slots) {
			ItemStack stack = slot.getItem();
			if (stack.has(DataComponents.POTION_CONTENTS)) {
				water += PotionPlan.same(stack, PotionPlan.water()) ? stack.getCount() : 0;
			} else if (!stack.isEmpty()) {
				have.merge(stack.getItem(), stack.getCount(), Integer::sum);
			}
		}
		Holder<Potion> potion = potion();
		boolean arrows = FORMS[form] == Items.TIPPED_ARROW;
		List<PotionPlan.Brew> brews = PotionPlan.brews(arrows ? Items.LINGERING_POTION : FORMS[form], potion, item -> have.containsKey(item) || chests.containsKey(item));
		List<Step> list = new ArrayList<>();
		if (menu(screen).getFuel() == 0) {
			list.add(step(new ItemStack(Items.BLAZE_POWDER), have, "fuel", null));
		}
		list.add(new Step(PotionPlan.water(), water > 0 ? "have " + water : have.containsKey(Items.GLASS_BOTTLE) ? "fill your bottles" : "up to 3", water > 0, PotionPlan.water()));
		for (PotionPlan.Brew brew : brews) {
			list.add(step(brew.reagent(), have, "", brew.result()));
		}
		if (arrows) {
			list.add(step(new ItemStack(Items.ARROW, 8), have, "craft", PotionContents.createItemStack(Items.TIPPED_ARROW, potion)));
		}
		steps = list;
	}

	private static Step step(ItemStack add, Map<Item, Integer> have, String note, @Nullable ItemStack result) {
		int count = have.getOrDefault(add.getItem(), 0);
		String start = note.isEmpty() ? "" : note + ", ";
		if (count >= add.getCount()) {
			return new Step(add, start + "have " + count, true, result);
		}
		List<ChestMemory.Location> places = chests.get(add.getItem());
		return new Step(add, start + (places != null ? ChestSearchScreen.near(places.getFirst()) : "missing"), false, result);
	}

	private static Holder<Potion> potion() {
		Holder<Potion> other = kind == 0 ? null : PotionPlan.kind(chosen, KINDS[kind]);
		return other == null ? chosen : other;
	}

	/** How many steps the bottles in the stand have had, or -1 when they aren't on the way to this potion. */
	private static int reached(Screen screen) {
		int reached = -1;
		for (int bottle = 0; bottle < 3; bottle++) {
			ItemStack stack = menu(screen).getSlot(bottle).getItem();
			for (int i = 0; i < steps.size() && !stack.isEmpty(); i++) {
				if (steps.get(i).result() != null && PotionPlan.same(stack, steps.get(i).result())) {
					reached = Math.max(reached, i);
				}
			}
		}
		return reached;
	}

	private static void choose(@Nullable Holder<Potion> potion) {
		chosen = potion;
		if (potion != null && kind != 0 && PotionPlan.kind(potion, KINDS[kind]) == null) {
			kind = 0;
		}
		changed();
	}

	private static void changed() {
		scroll = 0;
		updated = 0;
		steps = List.of();
	}

	// ---------------------------------------------------------------- drawing

	public static void render(GuiGraphicsExtractor g, Screen screen, int leftPos, int imageWidth) {
		SHOWN.clear();
		int[] a = area(screen, leftPos, imageWidth);
		if (a == null) {
			return;
		}
		update(screen);
		Font font = Minecraft.getInstance().font;
		int x = a[0], y = a[1], w = a[2], h = a[3], mx = g.mouseX(), my = g.mouseY();
		Ui.panel(g, x, y, w, h, 0xE0121419, ACCENT);
		if (chosen == null) {
			Ui.text(g, font, "Potion Helper", x + 6, y + 6, 0xFFFFFFFF, false);
		} else {
			boolean over = inside(mx, my, x + 2, y + 3, w - 4, 13);
			Ui.text(g, font, fit(font, "\u25C0 " + PotionPlan.name(chosen), w - 10), x + 5, y + 6, over ? ACCENT : 0xFFFFFFFF, false);
		}
		if (!RecipeIndex.ready()) {
			Ui.text(g, font, "Loading recipes...", x + 6, y + TOP + 4, 0xFFA0A0A0, false);
			return;
		}
		if (chosen != null) {
			choices(g, font, x, y + TOP, w, mx, my);
		}
		int top = y + listTop(), bottom = y + h - 4;
		scroll = Math.clamp(GLIDE.frame(scroll), 0, max(h));
		g.enableScissor(x, top, x + w, bottom);
		int iy = top - (int) scroll;
		if (chosen == null) {
			for (Holder<Potion> potion : potions) {
				if (iy + ROW > top && iy < bottom) {
					if (inside(mx, my, x + 2, Math.max(iy, top), w - 4, Math.min(iy + ROW, bottom) - Math.max(iy, top))) {
						Ui.highlight(g, x + 4, iy, w - 8, ROW, 0x40FFFFFF);
					}
					g.item(PotionContents.createItemStack(Items.POTION, potion), x + 4, iy + 1);
					Ui.text(g, font, fit(font, PotionPlan.name(potion), w - 30), x + 24, iy + 5, 0xFFE0E3EA, false);
				}
				iy += ROW;
			}
		} else {
			int next = reached(screen) + 1;
			for (int i = 0; i < steps.size(); i++) {
				Step step = steps.get(i);
				boolean fuel = step.result() == null;
				boolean done = !fuel && i < next, now = !fuel && i == Math.max(next, steps.getFirst().result() == null ? 1 : 0);
				if (now) {
					Ui.highlight(g, x + 4, iy, w - 8, ROW, 0x305FD3BC);
					Ui.accent(g, x + 4, iy, 1, ROW);
				}
				g.item(step.add(), x + 5, iy + 1);
				g.itemDecorations(font, step.add(), x + 5, iy + 1);
				if (step.result() != null) {
					g.item(step.result(), x + w - 20, iy + 1);
					show(x + w - 20, iy + 1, step.result(), top, bottom);
				}
				show(x + 5, iy + 1, step.add(), top, bottom);
				int room = w - 48;
				Ui.text(g, font, fit(font, net.minecraft.util.StringUtil.stripColor(step.add().getHoverName().getString()).trim(), room), x + 25, iy + 1, done ? 0xFF707680 : 0xFFE0E3EA, false);
				Ui.text(g, font, fit(font, done ? "done" : step.note(), room), x + 25, iy + 10, done ? 0xFF707680 : step.there() ? 0xFF80E080 : step.note().endsWith("missing") ? 0xFFFF8080 : 0xFFE0C070, false);
				iy += ROW;
			}
			if (next > 0 && next >= steps.size()) {
				Ui.text(g, font, "Ready!", x + 6, iy + 4, 0xFF80E080, false);
			}
		}
		g.disableScissor();
		if (max(h) > 0) {
			int space = bottom - top, bar = Math.max(12, space * space / (space + max(h)));
			int by = top + (int) ((space - bar) * (scroll / max(h)));
			Ui.scrollbar(g, x + w - (Ui.isDefault() ? 2 : 5), by, 1, bar, 0xA0FFFFFF);
		}
		for (Shown s : SHOWN) {
			if (inside(mx, my, s.x(), s.y(), s.w(), s.h())) {
				g.setTooltipForNextFrame(font, s.stack(), mx, my);
			}
		}
	}

	/** Drink, splash, lingering or arrows; and normal, longer or stronger. */
	private static void choices(GuiGraphicsExtractor g, Font font, int x, int y, int w, int mx, int my) {
		for (int i = 0; i < FORMS.length; i++) {
			int bx = x + 5 + i * 22;
			boolean over = inside(mx, my, bx, y, 20, 18);
			Ui.button(g, bx, y, 20, 18, over, i == form, true, false, i == form ? 0xFF2F5F56 : over ? 0xFF3A3E47 : 0xFF23262D);
			g.item(PotionContents.createItemStack(FORMS[i], potion()), bx + 2, y + 1);
			if (over) {
				g.setTooltipForNextFrame(font, net.minecraft.network.chat.Component.literal(FORM_NAMES[i]), mx, my);
			}
		}
		int bx = x + 5;
		String[] names = kindNames(font, w);
		for (int i = 0; i < KINDS.length; i++) {
			if (!available(i)) {
				continue;
			}
			int bw = font.width(names[i]) + 4;
			boolean over = inside(mx, my, bx, y + 20, bw, 12);
			Ui.button(g, bx, y + 20, bw, 12, over, i == kind, true, false, i == kind ? 0xFF2F5F56 : over ? 0xFF3A3E47 : 0xFF23262D);
			g.text(font, names[i], bx + 2, y + 22, Ui.labelInk(0xFFFFFFFF), false);
			bx += bw + 1;
		}
	}

	private static String[] kindNames(Font font, int w) {
		int all = 0;
		for (int i = 0; i < KINDS.length; i++) {
			all += available(i) ? font.width(KIND_NAMES[i]) + 5 : 0;
		}
		return all <= w - 9 ? KIND_NAMES : SHORT_NAMES;
	}

	private static boolean available(int kind) {
		return kind == 0 || PotionPlan.kind(chosen, KINDS[kind]) != null;
	}

	private static int listTop() {
		return chosen == null ? TOP : TOP + 35;
	}

	private static int max(int h) {
		return Math.max(0, (chosen == null ? potions.size() : steps.size()) * ROW - (h - 4 - listTop()));
	}

	private static void show(int x, int y, ItemStack stack, int top, int bottom) {
		int from = Math.max(y, top), to = Math.min(y + 16, bottom);
		if (to > from) {
			SHOWN.add(new Shown(x, from, 16, to - from, stack));
		}
	}

	private static boolean inside(double mx, double my, int x, int y, int w, int h) {
		return mx >= x && mx < x + w && my >= y && my < y + h;
	}

	private static String fit(Font font, String text, int room) {
		return font.width(text) <= room ? text : font.plainSubstrByWidth(text, Math.max(0, room - font.width("..."))) + "...";
	}

	// ---------------------------------------------------------------- input

	/** True when the click was on the panel. */
	public static boolean click(Screen screen, int leftPos, int imageWidth, double mx, double my, boolean left, boolean right) {
		int[] a = area(screen, leftPos, imageWidth);
		if (a == null || !inside(mx, my, a[0], a[1], a[2], a[3])) {
			return false;
		}
		int x = a[0], y = a[1];
		if (!left && !right) {
			return true;
		}
		ItemStack item = hovered(mx, my);
		if (item != null) {
			if (menu(screen).getCarried().isEmpty()) {
				sound();
				Minecraft.getInstance().gui.setScreen(right ? RecipeScreen.uses(screen, item) : new RecipeScreen(screen, item));
			}
			return true;
		}
		if (!left) {
			return true;
		}
		if (chosen == null) {
			int index = (int) Math.floor((my - y - TOP + scroll) / ROW);
			if (my >= y + TOP && my < y + a[3] - 4 && index < potions.size()) {
				sound();
				choose(potions.get(index));
			}
			return true;
		}
		if (my < y + TOP) {
			sound();
			choose(null);
			return true;
		}
		int cy = y + TOP;
		for (int i = 0; i < FORMS.length; i++) {
			if (inside(mx, my, x + 5 + i * 22, cy, 20, 18)) {
				sound();
				form = i;
				changed();
				return true;
			}
		}
		Font font = Minecraft.getInstance().font;
		int bx = x + 5;
		String[] names = kindNames(font, a[2]);
		for (int i = 0; i < KINDS.length; i++) {
			if (!available(i)) {
				continue;
			}
			int bw = font.width(names[i]) + 4;
			if (inside(mx, my, bx, cy + 20, bw, 12)) {
				sound();
				kind = i;
				changed();
				return true;
			}
			bx += bw + 1;
		}
		return true;
	}

	private static void sound() {
		Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK));
	}

	public static boolean scroll(Screen screen, int leftPos, int imageWidth, double mx, double my, double amount) {
		int[] a = area(screen, leftPos, imageWidth);
		if (a == null || !inside(mx, my, a[0], a[1], a[2], a[3])) {
			return false;
		}
		scroll = GLIDE.by(scroll, -amount * ROW * 2, max(a[3]));
		return true;
	}

	/** The item of a step under the mouse, or null. */
	public static @Nullable ItemStack hovered(double mx, double my) {
		for (Shown s : SHOWN) {
			if (inside(mx, my, s.x(), s.y(), s.w(), s.h())) {
				return s.stack();
			}
		}
		return null;
	}

	/** For the test run. */
	public static void testChoose(@Nullable Holder<Potion> potion, int newForm, int newKind) {
		form = newForm;
		kind = newKind;
		choose(potion);
	}

	/** For the test run: each step's item and note, and how far the bottles are. */
	public static String testText(Screen screen) {
		StringBuilder text = new StringBuilder("reached " + reached(screen) + ":");
		steps.forEach(s -> text.append(" [").append(s.add().getItem().toString().replace("minecraft:", "")).append(' ').append(s.note()).append(']'));
		return text.toString();
	}
}
