package com.nevin.marmalade.recipes;

import com.nevin.marmalade.gui.Ui;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.context.ContextMap;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.display.FurnaceRecipeDisplay;
import net.minecraft.world.item.crafting.display.RecipeDisplay;
import net.minecraft.world.item.crafting.display.ShapedCraftingRecipeDisplay;
import net.minecraft.world.item.crafting.display.ShapelessCraftingRecipeDisplay;
import net.minecraft.world.item.crafting.display.SlotDisplay;
import net.minecraft.world.item.crafting.display.SmithingRecipeDisplay;
import net.minecraft.world.item.crafting.display.StonecutterRecipeDisplay;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Deque;
import java.util.List;
import java.util.Locale;

/**
 * How to make an item: its vanilla recipes one at a time, laid out like the station that makes
 * it; and the other way round, everything that's made with it. Click an ingredient to see how to
 * make that, right-click it to see what it's used in; Back (or Backspace) goes back; Esc returns to
 * the inventory.
 */
public class RecipeScreen extends Screen {
	private static final int W = 230;
	private static final int H = 150;
	private static final int ACCENT = 0xFF5FD3BC;
	private static final int SLOT = 18;
	private static final int COLUMNS = 12;
	private static final int PER_PAGE = COLUMNS * 5;
	private static final int HELPER_W = 78;

	/** What you were looking at, to come back to. */
	private record View(ItemStack target, boolean uses, int index) {
	}

	/** Something made with the item, and the recipe that does it. */
	private record Use(ItemStack result, RecipeIndex.Entry entry) {
	}

	private final Screen parent;
	private final Deque<View> history = new ArrayDeque<>();
	private ItemStack target;
	/** Showing what the item is used in, rather than how to make it. */
	private boolean uses;
	/** The recipes, or null while they're still being read. */
	private List<RecipeIndex.Entry> entries;
	private List<Use> made = List.of();
	/** The Craft Helper can work out how to make it. */
	private boolean plannable;
	/** The recipe shown, or the page of uses. */
	private int index;

	/** Slots drawn this frame, for hover tooltips and clicks. */
	private final List<Shown> shown = new ArrayList<>();

	private record Shown(int x, int y, int size, ItemStack stack) {
	}

	public RecipeScreen(Screen parent, ItemStack target) {
		this(parent, target, false);
	}

	private RecipeScreen(Screen parent, ItemStack target, boolean uses) {
		super(Component.literal("Recipe"));
		this.parent = parent;
		show(new View(target, uses, 0));
	}

	/** Everything that can be made with an item. */
	public static RecipeScreen uses(Screen parent, ItemStack item) {
		return new RecipeScreen(parent, item, true);
	}

	private void show(View view) {
		this.target = view.target().copyWithCount(1);
		this.uses = view.uses();
		this.index = view.index();
		RecipeIndex.prepare(this.minecraft);
		this.entries = null;
		this.plannable = false;
		load();
	}

	private void load() {
		if (!RecipeIndex.ready()) {
			return;
		}
		this.entries = RecipeIndex.recipesFor(this.target);
		this.plannable = !this.uses && CraftPlan.possible(this.target);
		List<Use> found = new ArrayList<>();
		for (RecipeIndex.Entry entry : RecipeIndex.usesOf(this.target)) {
			ItemStack result = entry.results().getFirst();
			if (found.stream().noneMatch(use -> ItemStack.isSameItemSameComponents(use.result(), result))) {
				found.add(new Use(result.copyWithCount(1), entry));
			}
		}
		found.sort(Comparator.comparing(use -> use.result().getHoverName().getString(), String.CASE_INSENSITIVE_ORDER));
		this.made = found;
	}

	/** How many recipes or pages there are to go through. */
	private int count() {
		return entries == null ? 0 : uses ? (made.size() + PER_PAGE - 1) / PER_PAGE : entries.size();
	}

	private void turn(int by) {
		index = Math.floorMod(index + by, count());
	}

	/** Goes to another item or view, remembering this one. */
	private void go(View next) {
		history.push(new View(target, uses, index));
		show(next);
		click();
	}

	private int helperY() {
		return top() + H - 38;
	}

	private int left() {
		return (width - W) / 2;
	}

	private int top() {
		return (height - H) / 2;
	}

	// ---------------------------------------------------------------- drawing

	@Override
	public void extractBackground(GuiGraphicsExtractor g) {
		if (this.minecraft.level == null) {
			super.extractBackground(g);
		} else {
			// blur the world, chat and HUD behind the menu, like vanilla menus
			this.extractBlurredBackground(g);
		}
		g.fill(0, 0, width, height, 0x90101216);
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor g) {
		shown.clear();
		int x = left();
		int y = top();
		int mx = g.mouseX();
		int my = g.mouseY();
		Ui.panel(g, x, y, W, H, 0xE0101010, ACCENT);

		g.item(target, x + 6, y + 6);
		Ui.text(g, this.font, Component.literal(target.getHoverName().getString()).withStyle(ChatFormatting.BOLD), x + 26, y + 6, 0xFFFFFFFF, false);

		if (entries == null) {
			load();
		}
		if (entries == null) {
			Ui.text(g, this.font, "Loading recipes...", x + 26, y + 17, 0xFFA0A0A0, false);
		} else if (uses) {
			drawUses(g, x, y);
		} else if (entries.isEmpty()) {
			Ui.text(g, this.font, "No vanilla recipe", x + 26, y + 17, 0xFFA0A0A0, false);
			Ui.centered(g, this.font, "This item is found, traded or dropped,", x + W / 2, y + 60, 0xFFA0A0A0);
			Ui.centered(g, this.font, "not made with a recipe.", x + W / 2, y + 72, 0xFFA0A0A0);
		} else {
			RecipeIndex.Entry entry = entries.get(Math.clamp(index, 0, entries.size() - 1));
			String counter = entries.size() > 1 ? "  \u2022  " + (index + 1) + " of " + entries.size() : "";
			Ui.text(g, this.font, entry.type() + counter, x + 26, y + 17, ACCENT, false);
			drawEntry(g, entry, x + 20, y + 40);
		}

		// footer
		int fy = y + H - 18;
		if (count() > 1) {
			button(g, "\u25C0", x + 6, fy, 20, mx, my);
			button(g, "\u25B6", x + 30, fy, 20, mx, my);
		}
		if (entries != null) {
			button(g, switchLabel(), switchX(), fy, switchWidth(), mx, my);
		}
		if (!history.isEmpty()) {
			button(g, "Back", x + W - 46, fy, 40, mx, my);
		}
		if (plannable) {
			button(g, "Craft Helper", x + W - 6 - HELPER_W, helperY(), HELPER_W, mx, my);
		}
		// below the panel
		g.centeredText(this.font, "Click: how to make it  \u00b7  Right-click: what it's used in", x + W / 2, y + H + 5, 0xFFA0A0A0);

		for (Shown s : shown) {
			if (!s.stack.isEmpty() && mx >= s.x && mx < s.x + s.size && my >= s.y && my < s.y + s.size) {
				g.fill(s.x + 1, s.y + 1, s.x + s.size - 1, s.y + s.size - 1, 0x50FFFFFF);
				g.setTooltipForNextFrame(this.font, s.stack, mx, my);
			}
		}
		super.extractRenderState(g);
	}

	private void button(GuiGraphicsExtractor g, String label, int x, int y, int w, int mx, int my) {
		boolean over = mx >= x && mx < x + w && my >= y && my < y + 14;
		Ui.button(g, x, y, w, 14, over, over ? 0xC0404040 : 0xA0202020);
		Ui.label(g, this.font, label, x + w / 2, y + 3, 0xFFFFFFFF);
	}

	/** The button that turns the page over: from how it's made to what it's used in, and back. */
	private String switchLabel() {
		return uses ? "How to make it" : "Used in (" + made.size() + ")";
	}

	private int switchWidth() {
		return this.font.width(switchLabel()) + 12;
	}

	private int switchX() {
		return left() + W / 2 - switchWidth() / 2;
	}

	private void drawUses(GuiGraphicsExtractor g, int x, int y) {
		if (made.isEmpty()) {
			Ui.text(g, this.font, "Not used in anything", x + 26, y + 17, 0xFFA0A0A0, false);
			Ui.centered(g, this.font, "No vanilla recipe needs this item.", x + W / 2, y + 66, 0xFFA0A0A0);
			return;
		}
		String pages = count() > 1 ? "  \u2022  page " + (index + 1) + " of " + count() : "";
		Ui.text(g, this.font, "Used to make " + made.size() + (made.size() == 1 ? " item" : " items") + pages, x + 26, y + 17, ACCENT, false);
		for (int i = 0; i < PER_PAGE && index * PER_PAGE + i < made.size(); i++) {
			slot(g, x + 7 + i % COLUMNS * SLOT, y + 33 + i / COLUMNS * SLOT, SLOT, made.get(index * PER_PAGE + i).result());
		}
	}

	private ContextMap context() {
		return RecipeIndex.context(this.minecraft);
	}

	private List<ItemStack> resolve(SlotDisplay display) {
		return display == null ? List.of() : display.resolveForStacks(context());
	}

	/** One stack from a list of options, changing every second. */
	private static ItemStack cycle(List<ItemStack> options) {
		if (options.isEmpty()) {
			return ItemStack.EMPTY;
		}
		return options.get((int) ((System.currentTimeMillis() / 1000) % options.size()));
	}

	private void slot(GuiGraphicsExtractor g, int x, int y, List<ItemStack> options) {
		slot(g, x, y, SLOT, cycle(options));
	}

	private void slot(GuiGraphicsExtractor g, int x, int y, int size, ItemStack stack) {
		Ui.slot(g, x, y, size);
		int off = (size - 16) / 2;
		if (!stack.isEmpty()) {
			g.item(stack, x + off, y + off);
			g.itemDecorations(this.font, stack, x + off, y + off);
		}
		shown.add(new Shown(x, y, size, stack));
	}

	private void arrow(GuiGraphicsExtractor g, int x, int y) {
		int color = Ui.ink(0xFFA0A0A0);
		g.fill(x, y + 7, x + 18, y + 10, color);
		for (int i = 0; i < 5; i++) {
			g.fill(x + 18 + i, y + 3 + i, x + 19 + i, y + 14 - i, color);
		}
	}

	private void result(GuiGraphicsExtractor g, int x, int y, List<ItemStack> results) {
		ItemStack shownResult = results.stream().filter(r -> ItemStack.isSameItemSameComponents(r, target)).findFirst().orElse(cycle(results));
		slot(g, x, y, 26, shownResult);
	}

	private void drawEntry(GuiGraphicsExtractor g, RecipeIndex.Entry entry, int bx, int by) {
		if (entry.brewing() != null) {
			RecipeIndex.Brewing b = entry.brewing();
			slot(g, bx + 30, by, b.reagent());
			slot(g, bx + 30, by + 40, b.input());
			arrow(g, bx + 62, by + 40);
			result(g, bx + 94, by + 36, List.of(b.output()));
			Ui.text(g, this.font, "reagent", bx + 52, by + 5, 0xFF808080, false);
			Ui.text(g, this.font, "potion", bx - 4, by + 45, 0xFF808080, false);
			return;
		}
		RecipeDisplay display = entry.display();
		List<ItemStack> results = entry.results();
		switch (display) {
			case ShapedCraftingRecipeDisplay shaped -> {
				for (int row = 0; row < shaped.height(); row++) {
					for (int col = 0; col < shaped.width(); col++) {
						slot(g, bx + col * SLOT, by + row * SLOT, resolve(shaped.ingredients().get(row * shaped.width() + col)));
					}
				}
				arrow(g, bx + 66, by + 18);
				result(g, bx + 98, by + 14, results);
			}
			case ShapelessCraftingRecipeDisplay shapeless -> {
				List<SlotDisplay> ingredients = shapeless.ingredients();
				for (int i = 0; i < 9; i++) {
					slot(g, bx + (i % 3) * SLOT, by + (i / 3) * SLOT, i < ingredients.size() ? resolve(ingredients.get(i)) : List.of());
				}
				arrow(g, bx + 66, by + 18);
				result(g, bx + 98, by + 14, results);
				Ui.text(g, this.font, "shapeless", bx + 60, by + 46, 0xFF808080, false);
			}
			case FurnaceRecipeDisplay furnace -> {
				slot(g, bx + 30, by, resolve(furnace.ingredient()));
				Ui.text(g, this.font, "\u2668", bx + 35, by + 22, 0xFFFF8C1A, false);
				slot(g, bx + 30, by + 36, resolve(furnace.fuel()));
				arrow(g, bx + 62, by + 18);
				result(g, bx + 94, by + 14, results);
				String info = String.format(Locale.ROOT, "%.1fs", furnace.duration() / 20.0F)
						+ (furnace.experience() > 0 ? String.format(Locale.ROOT, ",  %.1f xp", furnace.experience()) : "");
				Ui.text(g, this.font, info, bx + 62, by + 46, 0xFF808080, false);
			}
			case StonecutterRecipeDisplay cutter -> {
				slot(g, bx + 30, by + 18, resolve(cutter.input()));
				arrow(g, bx + 62, by + 18);
				result(g, bx + 94, by + 14, results);
			}
			case SmithingRecipeDisplay smithing -> {
				slot(g, bx, by + 18, resolve(smithing.template()));
				slot(g, bx + SLOT, by + 18, resolve(smithing.base()));
				slot(g, bx + SLOT * 2, by + 18, resolve(smithing.addition()));
				arrow(g, bx + 66, by + 18);
				result(g, bx + 98, by + 14, results);
			}
			default -> {
				Ui.text(g, this.font, "This recipe type cannot be shown.", bx, by + 18, 0xFFA0A0A0, false);
				result(g, bx + 98, by + 14, results);
			}
		}
	}

	// ---------------------------------------------------------------- input

	private void click() {
		this.minecraft.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK));
	}

	@Override
	public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
		double mx = event.x();
		double my = event.y();
		int x = left();
		int fy = top() + H - 18;
		if (event.isLeftMouse() && my >= fy && my < fy + 14) {
			if (count() > 1 && mx >= x + 6 && mx < x + 26) {
				turn(-1);
				click();
				return true;
			}
			if (count() > 1 && mx >= x + 30 && mx < x + 50) {
				turn(1);
				click();
				return true;
			}
			if (entries != null && mx >= switchX() && mx < switchX() + switchWidth()) {
				show(new View(target, !uses, 0));
				click();
				return true;
			}
			if (!history.isEmpty() && mx >= x + W - 46 && mx < x + W - 6) {
				back();
				return true;
			}
		}
		if (event.isLeftMouse() && plannable && my >= helperY() && my < helperY() + 14 && mx >= x + W - 6 - HELPER_W && mx < x + W - 6) {
			click();
			this.minecraft.gui.setScreen(new CraftHelperScreen(this, target));
			return true;
		}
		if (!event.isLeftMouse() && !event.isRightMouse()) {
			return super.mouseClicked(event, doubleClick);
		}
		for (Shown s : shown) {
			if (s.stack.isEmpty() || mx < s.x || mx >= s.x + s.size || my < s.y || my >= s.y + s.size) {
				continue;
			}
			boolean wantUses = event.isRightMouse();
			if (wantUses == uses && ItemStack.isSameItemSameComponents(s.stack, target)) {
				break; // already here
			}
			go(new View(s.stack, wantUses, wantUses ? 0 : recipeAt(s)));
			return true;
		}
		return super.mouseClicked(event, doubleClick);
	}

	/** From the uses, open the recipe that has this item in it rather than the first one. */
	private int recipeAt(Shown s) {
		int at = index * PER_PAGE + shown.indexOf(s);
		return uses && at < made.size() ? Math.max(0, RecipeIndex.recipesFor(s.stack).indexOf(made.get(at).entry())) : 0;
	}

	@Override
	public boolean mouseScrolled(double mx, double my, double scrollX, double scrollY) {
		if (count() > 1 && scrollY != 0) {
			turn(scrollY > 0 ? -1 : 1);
			return true;
		}
		return super.mouseScrolled(mx, my, scrollX, scrollY);
	}

	private void back() {
		if (!history.isEmpty()) {
			show(history.pop());
			click();
		}
	}

	@Override
	public boolean keyPressed(KeyEvent event) {
		if (event.key() == InputConstants.KEY_BACKSPACE) {
			back();
			return true;
		}
		if (com.nevin.marmalade.Keybinds.FIND_ITEM.matches(event) && com.nevin.marmalade.config.ConfigManager.get().helpers.chestMemory) {
			double mx = this.minecraft.mouseHandler.getScaledXPos(this.minecraft.getWindow());
			double my = this.minecraft.mouseHandler.getScaledYPos(this.minecraft.getWindow());
			for (Shown s : shown) {
				if (!s.stack.isEmpty() && mx >= s.x && mx < s.x + s.size && my >= s.y && my < s.y + s.size) {
					com.nevin.marmalade.gui.ChestSearchScreen.findMore(this, s.stack);
					return true;
				}
			}
		}
		if ((event.key() == InputConstants.KEY_LEFT || event.key() == InputConstants.KEY_RIGHT) && count() > 1) {
			turn(event.key() == InputConstants.KEY_LEFT ? -1 : 1);
			return true;
		}
		if (this.minecraft.options.keyInventory.matches(event)) {
			onClose();
			return true;
		}
		return super.keyPressed(event);
	}

	@Override
	public void onClose() {
		this.minecraft.gui.setScreen(parent);
	}

	@Override
	public boolean isPauseScreen() {
		return false;
	}
}
