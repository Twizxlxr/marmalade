package com.nevin.marmalade.gui;

import com.nevin.marmalade.config.ConfigManager;
import com.nevin.marmalade.feature.SlotLock;
import com.nevin.marmalade.feature.Waypoints;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/** All waypoints for this server or world: show/hide, share in chat, edit, delete, or add one here. */
public class WaypointListScreen extends Screen {
	private static final int W = 348;
	private static final int ROW = 22;
	private static final int DEATHS_W = 120;
	private static final int DEATHS_X = (W - DEATHS_W) / 2;
	private static final int ACCENT = 0xFF5FD3BC;

	private final Screen parent;
	private double scroll;
	private final com.nevin.marmalade.feature.SmoothScroll.Glide glide = new com.nevin.marmalade.feature.SmoothScroll.Glide();
	private final Confirm confirm = new Confirm();

	public WaypointListScreen(Screen parent) {
		super(Component.literal("Waypoints"));
		this.parent = parent;
	}

	private int left() {
		return (width - W) / 2;
	}

	private int listTop() {
		return 34;
	}

	private int listBottom() {
		return height - 34;
	}

	/** This dimension first, then the others; nearest first within each. */
	private List<Waypoints.Waypoint> sorted() {
		String dim = Waypoints.currentDimension(this.minecraft);
		List<Waypoints.Waypoint> list = new ArrayList<>(Waypoints.here());
		list.sort(Comparator.<Waypoints.Waypoint, Boolean>comparing(w -> !w.dimension.equals(dim)).thenComparingDouble(this::distance));
		return list;
	}

	private double distance(Waypoints.Waypoint w) {
		if (this.minecraft.player == null) {
			return 0;
		}
		double dx = w.x + 0.5 - this.minecraft.player.getX();
		double dy = w.y - this.minecraft.player.getY();
		double dz = w.z + 0.5 - this.minecraft.player.getZ();
		return Math.sqrt(dx * dx + dy * dy + dz * dz);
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

	private enum Action {VISIBLE, SHARE, EDIT, DELETE}

	/** While a row asks "Really?", its delete button covers the edit button too. */
	private int actionX(Action a, boolean sure) {
		return actionX(sure && a == Action.DELETE ? Action.EDIT : a);
	}

	private int actionW(Action a, boolean sure) {
		return sure && a == Action.DELETE ? actionX(Action.DELETE) + actionW(Action.DELETE) - actionX(Action.EDIT) : actionW(a);
	}

	private int actionX(Action a) {
		int right = left() + W - 6;
		return switch (a) {
			case DELETE -> right - 16;
			case EDIT -> right - 16 - 4 - 28;
			case SHARE -> right - 16 - 4 - 28 - 4 - 30;
			case VISIBLE -> right - 16 - 4 - 28 - 4 - 30 - 4 - 30;
		};
	}

	private int actionW(Action a) {
		return switch (a) {
			case DELETE -> 16;
			case EDIT -> 28;
			case VISIBLE, SHARE -> 30;
		};
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor g) {
		int mx = g.mouseX();
		int my = g.mouseY();
		int lx = left();
		Ui.panel(g, lx, 8, W, height - 16, 0xE0101010, ACCENT);
		Ui.text(g, font, Component.literal("Waypoints").withStyle(ChatFormatting.BOLD), lx + 8, 16, 0xFFFFFFFF, false);
		Ui.text(g, font, SlotLockName.here(), lx + 80, 16, 0xFF707070, false);

		List<Waypoints.Waypoint> list = sorted();
		String dim = Waypoints.currentDimension(this.minecraft);
		scroll = glide.frame(scroll);
		g.enableScissor(lx, listTop(), lx + W, listBottom());
		for (int i = 0; i < list.size(); i++) {
			Waypoints.Waypoint w = list.get(i);
			int y = listTop() + i * ROW - (int) scroll;
			if (y + ROW < listTop() || y > listBottom()) {
				continue;
			}
			boolean here = w.dimension.equals(dim);
			boolean hovered = mx >= lx && mx < lx + W && my >= y && my < y + ROW - 2 && my >= listTop() && my < listBottom();
			Ui.row(g, lx + 4, y, W - 8, ROW - 2, hovered, hovered ? 0xC0000000 : 0x80000000);
			g.fill(lx + 8, y + 5, lx + 18, y + 15, w.color);
			String symbol = w.symbolOrInitial();
			g.text(font, symbol, lx + 13 - font.width(symbol) / 2, y + 6, 0xFFFFFFFF, true);
			int textColor = Waypoints.shown(w) ? (here ? 0xFFFFFFFF : 0xFF909090) : 0xFF606060;
			Ui.text(g, font, w.name, lx + 24, y + 2, textColor, false);
			String info = w.x + " " + w.y + " " + w.z + "   " + (here ? (int) distance(w) + "m" : Waypoints.dimensionName(w.dimension));
			Ui.text(g, font, info, lx + 24, y + 11, 0xFF808080, false);
			boolean sure = confirm.asking(w);
			for (Action a : Action.values()) {
				if (sure && a == Action.EDIT) {
					continue;
				}
				String label = switch (a) {
					case VISIBLE -> w.visible ? "Hide" : "Show";
					case SHARE -> "Chat";
					case EDIT -> "Edit";
					case DELETE -> sure ? Confirm.LABEL : "\u2716";
				};
				int bx = actionX(a, sure);
				int bw = actionW(a, sure);
				boolean over = hovered && mx >= bx && mx < bx + bw;
				boolean asks = sure && a == Action.DELETE;
				Ui.button(g, bx, y + 3, bw, ROW - 8, over, false, true, asks, asks ? 0xC0A03030 : over ? 0xC0404040 : 0x90303030);
				Ui.label(g, font, label, bx + bw / 2, y + 6, a == Action.DELETE && !asks ? 0xFFFF6666 : 0xFFFFFFFF);
			}
		}
		g.disableScissor();
		if (list.isEmpty()) {
			Ui.centered(g, font, "No waypoints yet. Press \"Add Here\" or your New Waypoint key.", width / 2, listTop() + 20, 0xFFA0A0A0);
		}

		int by = height - 28;
		button(g, "Add Here", lx + 8, by, 70, mx, my);
		button(g, "Death Markers: " + (Waypoints.deathMarkers(ConfigManager.get(), SlotLock.context()) ? "On" : "Off"), lx + DEATHS_X, by, DEATHS_W, mx, my);
		button(g, "Done", lx + W - 78, by, 70, mx, my);
		super.extractRenderState(g);
	}

	private void button(GuiGraphicsExtractor g, String label, int bx, int by, int bw, int mx, int my) {
		boolean over = mx >= bx && mx < bx + bw && my >= by && my < by + 16;
		Ui.button(g, bx, by, bw, 16, over, over ? 0xC0404040 : 0xA0202020);
		Ui.label(g, font, label, bx + bw / 2, by + 4, 0xFFFFFFFF);
	}

	// ---------------------------------------------------------------- input

	private void click() {
		this.minecraft.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK));
	}

	@Override
	public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
		if (!event.isLeftMouse()) {
			return super.mouseClicked(event, doubleClick);
		}
		double mx = event.x();
		double my = event.y();
		int lx = left();
		int by = height - 28;
		if (my >= by && my < by + 16) {
			if (mx >= lx + 8 && mx < lx + 78 && this.minecraft.player != null) {
				click();
				this.minecraft.gui.setScreen(new WaypointEditScreen(this, Waypoints.create(this.minecraft), true));
				return true;
			}
			if (mx >= lx + DEATHS_X && mx < lx + DEATHS_X + DEATHS_W) {
				// for this server or world only
				click();
				ConfigManager.get().waypoints.deathMarkers.put(SlotLock.context(), !Waypoints.deathMarkers(ConfigManager.get(), SlotLock.context()));
				ConfigManager.save();
				return true;
			}
			if (mx >= lx + W - 78 && mx < lx + W - 8) {
				click();
				onClose();
				return true;
			}
		}
		if (my < listTop() || my >= listBottom()) {
			return super.mouseClicked(event, doubleClick);
		}
		List<Waypoints.Waypoint> list = sorted();
		int index = (int) Math.floor((my - listTop() + scroll) / ROW);
		if (index < 0 || index >= list.size()) {
			return super.mouseClicked(event, doubleClick);
		}
		Waypoints.Waypoint w = list.get(index);
		boolean sure = confirm.asking(w);
		for (Action a : Action.values()) {
			if (sure && a == Action.EDIT) {
				continue;
			}
			int bx = actionX(a, sure);
			if (mx >= bx && mx < bx + actionW(a, sure)) {
				click();
				switch (a) {
					case VISIBLE -> {
						w.visible = !w.visible;
						Waypoints.save();
					}
					case SHARE -> Waypoints.share(this.minecraft, w);
					case EDIT -> this.minecraft.gui.setScreen(new WaypointEditScreen(this, w, false));
					case DELETE -> {
						if (confirm.click(w)) {
							Waypoints.remove(w);
						}
					}
				}
				return true;
			}
		}
		return true;
	}

	@Override
	public boolean mouseScrolled(double mx, double my, double scrollX, double scrollY) {
		scroll = glide.by(scroll, -scrollY * ROW * 2, sorted().size() * ROW - (listBottom() - listTop()));
		return true;
	}

	@Override
	public void onClose() {
		this.minecraft.gui.setScreen(parent);
	}

	@Override
	public boolean isPauseScreen() {
		return false;
	}

	/** Where the waypoints belong, shown in the header ("server: play.example.net"). */
	private static final class SlotLockName {
		static String here() {
			String context = com.nevin.marmalade.feature.Place.context();
			return context.startsWith("server:") ? context.substring(7) : context.startsWith("world:") ? context.substring(6) : "";
		}
	}
}
