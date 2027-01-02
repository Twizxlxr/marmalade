package com.nevin.marmalade.recipes;

import com.nevin.marmalade.gui.Ui;
import com.mojang.blaze3d.platform.InputConstants;
import com.nevin.marmalade.config.ConfigManager;
import com.nevin.marmalade.feature.ChestMemory;
import com.nevin.marmalade.feature.SmoothScroll;
import com.nevin.marmalade.gui.ChestSearchScreen;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** What it takes to make something: what's missing, which chests to go to, and every step in order. */
public class CraftHelperScreen extends Screen {
	private static final int MAX_W = 320;
	private static final int ACCENT = 0xFF5FD3BC;
	private static final int ICON_ROW = 20;
	private static final int CELL = 140;
	private static final int TEXT_ROW = 14;
	private static final int MAX_AMOUNT = 999;

	private final @Nullable Screen parent;
	private final ItemStack target;
	private int amount;
	private @Nullable CraftPlan plan;
	private final List<Row> rows = new ArrayList<>();
	private double scroll;
	private final SmoothScroll.Glide glide = new SmoothScroll.Glide();
	private int left, top, w;
	/** Items drawn this frame, for tooltips and clicks. */
	private final List<Shown> shown = new ArrayList<>();

	private record Shown(int x, int y, ItemStack stack) {
	}

	/** A line of the list: a heading, a row of items, a container to go to, or a step. */
	private record Row(int height, @Nullable String title, int color, List<ItemStack> items, CraftPlan.@Nullable Pickup pickup, CraftPlan.@Nullable Step step) {
		static Row title(String text, int color) {
			return new Row(TEXT_ROW, text, color, List.of(), null, null);
		}
	}

	public CraftHelperScreen(@Nullable Screen parent, ItemStack target) {
		super(Component.literal("Craft Helper"));
		this.parent = parent;
		this.target = target.copyWithCount(1);
		this.amount = 1;
	}

	@Override
	protected void init() {
		w = Math.min(MAX_W, width - 8);
		left = (width - w) / 2;
		top = Math.max(6, Math.min(24, height / 12));
		update();
	}

	private static boolean useChests() {
		return ConfigManager.get().recipes.helperUsesChests && ConfigManager.get().helpers.chestMemory;
	}

	private void update() {
		rows.clear();
		if (!RecipeIndex.ready() || this.minecraft.level == null) {
			plan = null;
			return;
		}
		plan = CraftPlan.make(this.minecraft, target.getItem(), amount, useChests());
		if (!plan.missing.isEmpty()) {
			rows.add(Row.title("Still to find", 0xFFFF8080));
			icons(plan.missing);
		} else {
			rows.add(Row.title("You have everything for this", 0xFF80E080));
		}
		if (!plan.pickups.isEmpty()) {
			rows.add(Row.title("In your chests", ACCENT));
			for (CraftPlan.Pickup pickup : plan.pickups) {
				rows.add(new Row(ICON_ROW, null, 0, List.of(new ItemStack(pickup.item())), pickup, null));
			}
		}
		if (!plan.carried.isEmpty()) {
			rows.add(Row.title("On you", ACCENT));
			icons(plan.carried);
		}
		rows.add(Row.title(plan.steps.size() == 1 ? "How to make it" : "Steps", ACCENT));
		for (CraftPlan.Step step : plan.steps) {
			rows.add(new Row(ICON_ROW, null, 0, List.of(), null, step));
		}
		scroll = Math.clamp(scroll, 0, Math.max(0, contentHeight() - listHeight()));
	}

	/** Items side by side, as many to a row as fit. */
	private void icons(Map<Item, Integer> items) {
		int perRow = Math.max(1, (w - 16) / CELL);
		List<ItemStack> row = new ArrayList<>();
		for (Map.Entry<Item, Integer> entry : items.entrySet()) {
			row.add(new ItemStack(entry.getKey(), entry.getValue()));
			if (row.size() == perRow) {
				rows.add(new Row(ICON_ROW, null, 0, List.copyOf(row), null, null));
				row.clear();
			}
		}
		if (!row.isEmpty()) {
			rows.add(new Row(ICON_ROW, null, 0, List.copyOf(row), null, null));
		}
	}

	private int contentHeight() {
		return rows.stream().mapToInt(Row::height).sum();
	}

	private int listTop() {
		return top + 48;
	}

	private int listHeight() {
		return height - 30 - listTop();
	}

	// ---------------------------------------------------------------- drawing

	@Override
	public void extractBackground(GuiGraphicsExtractor g) {
		if (this.minecraft.level == null) {
			super.extractBackground(g);
		} else {
			this.extractBlurredBackground(g);
		}
		g.fill(0, 0, width, height, 0x90101216);
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor g) {
		if (plan == null) {
			update();
		}
		shown.clear();
		int mx = g.mouseX();
		int my = g.mouseY();
		Ui.panel(g, left, top, w, height - 6 - top, 0xF0121419, ACCENT);
		g.item(target, left + 8, top + 6);
		Ui.text(g, this.font, Component.literal("Craft Helper").withStyle(ChatFormatting.BOLD), left + 30, top + 6, 0xFFFFFFFF, false);
		Ui.text(g, this.font, fit(target.getHoverName().getString(), w - 120), left + 30, top + 17, 0xFFA0A8B4, false);

		int by = top + 29;
		Ui.text(g, this.font, "Make", left + 8, by + 3, 0xFFA0A8B4, false);
		button(g, "-", minusX(), by, 16, mx, my);
		Ui.centered(g, this.font, String.valueOf(amount), minusX() + 31, by + 3, 0xFFFFFFFF);
		button(g, "+", minusX() + 46, by, 16, mx, my);
		if (ConfigManager.get().helpers.chestMemory) {
			button(g, chestLabel(), chestX(), by, chestW(), mx, my);
		}

		int y0 = listTop();
		int bottom = y0 + listHeight();
		scroll = glide.frame(scroll);
		if (plan == null) {
			Ui.text(g, this.font, "Loading recipes...", left + 8, y0 + 4, 0xFFA0A0A0, false);
		}
		g.enableScissor(left, y0, left + w, bottom);
		g.pose().pushMatrix();
		g.pose().translate(0, -SmoothScroll.fraction(scroll));
		int y = y0 - (int) scroll;
		int number = 0;
		for (Row row : rows) {
			number += row.step() != null ? 1 : 0;
			if (y + row.height() > y0 && y < bottom) {
				draw(g, row, number, y, mx, my >= y0 && my < bottom ? my : -1);
			}
			y += row.height();
		}
		g.pose().popMatrix();
		g.disableScissor();
		int content = contentHeight();
		if (content > listHeight()) {
			int barH = Math.max(16, listHeight() * listHeight() / content);
			int barY = y0 + (int) ((listHeight() - barH) * (scroll / (content - listHeight())));
			Ui.scrollbar(g, left + w - (Ui.isDefault() ? 3 : 6), barY, 2, barH, 0xA0FFFFFF);
		}

		button(g, "Back", left + w - 48, height - 24, 40, mx, my);
		Ui.text(g, this.font, fit(plan != null && !plan.pickups.isEmpty() ? "Click a chest to mark it, or an item for its recipe" : "Click an item to see its recipe", w - 64), left + 8, height - 20, 0xFF6A707C, false);
		if (my >= y0 && my < bottom) {
			Shown over = at(mx, my);
			if (over != null) {
				g.setTooltipForNextFrame(this.font, over.stack(), mx, my);
			}
		}
		super.extractRenderState(g);
	}

	private void draw(GuiGraphicsExtractor g, Row row, int number, int y, int mx, int my) {
		if (row.title() != null) {
			Ui.text(g, this.font, Component.literal(row.title()).withStyle(ChatFormatting.BOLD), left + 8, y + 4, row.color(), false);
			return;
		}
		if (row.pickup() != null) {
			ChestMemory.Location from = row.pickup().from();
			boolean mark = !ChestMemory.isEnderChest(from.container());
			if (mark && mx >= left + 4 && mx < left + w - 4 && my >= y && my < y + ICON_ROW) {
				Ui.highlight(g, left + 4, y, w - 8, ICON_ROW, 0xFF2A2E37);
			}
			item(g, row.items().getFirst(), left + 10, y + 2);
			String text = "\u00d7" + row.pickup().count() + "  " + ChestSearchScreen.where(from);
			String seen = ChestSearchScreen.ago(System.currentTimeMillis() - from.container().seen);
			Ui.text(g, this.font, seen, left + w - 10 - this.font.width(seen), y + 6, 0xFF7A808C, false);
			Ui.text(g, this.font, fit(text, w - 56 - this.font.width(seen)), left + 32, y + 6, 0xFFD0D4DC, false);
			return;
		}
		if (row.step() != null) {
			step(g, row.step(), number, y);
			return;
		}
		int cell = (w - 16) / Math.max(1, (w - 16) / CELL);
		int x = left + 10;
		for (ItemStack stack : row.items()) {
			item(g, stack.copyWithCount(1), x, y + 2);
			String count = "\u00d7" + stack.getCount();
			Ui.text(g, this.font, count, x + 20, y + 6, 0xFFFFFFFF, false);
			Ui.text(g, this.font, fit(stack.getHoverName().getString(), cell - 30 - this.font.width(count)), x + 24 + this.font.width(count), y + 6, 0xFFA0A8B4, false);
			x += cell;
		}
	}

	/** "1. [4 planks] from [1 log]   Crafting Table" */
	private void step(GuiGraphicsExtractor g, CraftPlan.Step step, int number, int y) {
		int x = left + 10;
		Ui.text(g, this.font, number + ".", x, y + 6, 0xFF8A909C, false);
		x += 18;
		x = counted(g, step.result, step.made, x, y);
		Ui.text(g, this.font, "from", x, y + 6, 0xFF8A909C, false);
		x += this.font.width("from") + 5;
		String station = step.recipe.type();
		int end = left + w - 12 - this.font.width(station);
		for (Map.Entry<Item, Integer> use : step.uses.entrySet()) {
			if (x + 20 + this.font.width("\u00d7" + use.getValue()) > end) {
				Ui.text(g, this.font, "...", x, y + 6, 0xFF8A909C, false);
				break;
			}
			x = counted(g, use.getKey(), use.getValue(), x, y);
		}
		Ui.text(g, this.font, station, left + w - 10 - this.font.width(station), y + 6, 0xFF7A808C, false);
	}

	private int counted(GuiGraphicsExtractor g, Item item, int count, int x, int y) {
		item(g, new ItemStack(item), x, y + 2);
		String text = "\u00d7" + count;
		Ui.text(g, this.font, text, x + 17, y + 6, 0xFFFFFFFF, false);
		return x + 17 + this.font.width(text) + 7;
	}

	private void item(GuiGraphicsExtractor g, ItemStack stack, int x, int y) {
		g.item(stack, x, y);
		shown.add(new Shown(x, y, stack));
	}

	private @Nullable Shown at(double mx, double my) {
		for (Shown s : shown) {
			if (mx >= s.x() && mx < s.x() + 16 && my >= s.y() && my < s.y() + 16) {
				return s;
			}
		}
		return null;
	}

	private String fit(String text, int room) {
		return this.font.width(text) <= room ? text : this.font.plainSubstrByWidth(text, Math.max(0, room - this.font.width("..."))) + "...";
	}

	private void button(GuiGraphicsExtractor g, String label, int x, int y, int bw, int mx, int my) {
		boolean over = mx >= x && mx < x + bw && my >= y && my < y + 14;
		Ui.button(g, x, y, bw, 14, over, over ? 0xC0505050 : 0xA0303030);
		Ui.label(g, this.font, label, x + bw / 2, y + 3, 0xFFFFFFFF);
	}

	private int minusX() {
		return left + 12 + this.font.width("Make");
	}

	private String chestLabel() {
		return "Use my chests: " + (useChests() ? "On" : "Off");
	}

	private int chestW() {
		return this.font.width(chestLabel()) + 12;
	}

	private int chestX() {
		return left + w - 8 - chestW();
	}

	// ---------------------------------------------------------------- input

	private void click() {
		this.minecraft.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK));
	}

	private static boolean shift() {
		return InputConstants.isKeyDown(InputConstants.KEY_LSHIFT) || InputConstants.isKeyDown(InputConstants.KEY_RSHIFT);
	}

	private void change(int by) {
		int before = amount;
		// from 1, ten more is 10 rather than 11
		amount = Math.clamp(before == 1 && by >= 10 ? by : before + by, 1, MAX_AMOUNT);
		if (amount != before) {
			update();
		}
	}

	@Override
	public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
		double mx = event.x();
		double my = event.y();
		if (!event.isLeftMouse()) {
			return super.mouseClicked(event, doubleClick);
		}
		int by = top + 29;
		if (my >= by && my < by + 14) {
			boolean minus = mx >= minusX() && mx < minusX() + 16;
			if (minus || mx >= minusX() + 46 && mx < minusX() + 62) {
				click();
				change((minus ? -1 : 1) * (shift() ? 10 : 1));
				return true;
			}
			if (ConfigManager.get().helpers.chestMemory && mx >= chestX() && mx < chestX() + chestW()) {
				click();
				ConfigManager.get().recipes.helperUsesChests = !ConfigManager.get().recipes.helperUsesChests;
				ConfigManager.save();
				update();
				return true;
			}
		}
		if (my >= height - 24 && my < height - 10 && mx >= left + w - 48 && mx < left + w - 8) {
			click();
			onClose();
			return true;
		}
		if (my >= listTop() && my < listTop() + listHeight()) {
			Shown over = at(mx, my);
			if (over != null) {
				click();
				this.minecraft.gui.setScreen(new RecipeScreen(this, over.stack()));
				return true;
			}
			int y = listTop() - (int) scroll;
			for (Row row : rows) {
				if (my >= y && my < y + row.height() && row.pickup() != null && !ChestMemory.isEnderChest(row.pickup().from().container())) {
					click();
					ChestMemory.show(row.pickup().from().container(), new ItemStack(row.pickup().item()).getHoverName().getString());
					// out of every menu, to go there
					this.minecraft.player.closeContainer();
					return true;
				}
				y += row.height();
			}
		}
		return super.mouseClicked(event, doubleClick);
	}

	@Override
	public boolean mouseScrolled(double mx, double my, double scrollX, double scrollY) {
		if (my < listTop()) {
			change((int) Math.signum(scrollY) * (shift() ? 10 : 1));
		} else {
			scroll = glide.by(scroll, -scrollY * ICON_ROW * 2, contentHeight() - listHeight());
		}
		return true;
	}

	@Override
	public boolean keyPressed(KeyEvent event) {
		if (event.key() == InputConstants.KEY_BACKSPACE) {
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
