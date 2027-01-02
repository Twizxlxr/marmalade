package com.nevin.marmalade.feature;

import com.nevin.marmalade.config.ConfigManager;
import net.minecraft.client.Minecraft;

/** Lists glide to where the mouse wheel sent them instead of jumping, and the hotbar selector slides between slots. */
public final class SmoothScroll {
	/** How quickly a list catches up: after a tenth of a second about a fifth of the way is left. */
	private static final double LIST_SPEED = 16;
	private static final double HOTBAR_SPEED = 30;

	private SmoothScroll() {
	}

	/** With the Smooth Scrolling mod installed, that one does it. */
	private static final boolean OTHER = net.fabricmc.loader.api.FabricLoader.getInstance().isModLoaded("smoothscroll");

	public static boolean on() {
		return !OTHER && ConfigManager.get().menus.smoothScrolling;
	}

	/** The part of a scroll position smaller than one GUI pixel, in whole screen pixels so text stays sharp. */
	public static float fraction(double scroll) {
		if (!on()) {
			return 0;
		}
		int scale = Math.max(1, Minecraft.getInstance().getWindow().getGuiScale());
		return (float) (Math.floor((scroll - (int) scroll) * scale) / scale);
	}

	/** Moves one scroll position. The position stays with its owner: if anything else changes it, the glide ends. */
	public static final class Glide {
		private final double speed;
		private double target = Double.NaN;
		private double last;
		private long time;

		public Glide() {
			this(LIST_SPEED);
		}

		Glide(double speed) {
			this.speed = speed;
		}

		private boolean moving(double current) {
			return !Double.isNaN(target) && current == last;
		}

		/** Scrolls by an amount; returns the position to use right now. */
		public double by(double current, double amount, double max) {
			boolean moving = moving(current);
			double to = Math.rint(Math.clamp((moving ? target : current) + amount, 0, Math.max(0, max)));
			return to(current, to, moving);
		}

		private double to(double current, double to, boolean moving) {
			if (!on()) {
				target = Double.NaN;
				return to;
			}
			if (!moving) {
				time = System.nanoTime();
			}
			target = to;
			last = current;
			return current;
		}

		/** Called once per frame with the current position; returns the next one. */
		public double frame(double current) {
			if (Double.isNaN(target)) {
				return current;
			}
			if (!moving(current)) {
				target = Double.NaN;
				return current;
			}
			long now = System.nanoTime();
			double seconds = Math.min(0.1, (now - time) / 1e9);
			time = now;
			double next = current + (target - current) * (1 - Math.exp(-seconds * speed));
			if (Math.abs(target - next) < 0.3) {
				next = target;
				target = Double.NaN;
			}
			last = next;
			return next;
		}

		public void stop() {
			target = Double.NaN;
		}

		public boolean active() {
			return !Double.isNaN(target);
		}
	}

	// ---------------------------------------------------------------- hotbar

	private static final Glide HOTBAR = new Glide(HOTBAR_SPEED);
	private static Object hotbarOwner;
	private static int slot = -1;
	/** Where the selector is drawn, in GUI pixels from the first slot. */
	private static double shown;

	/** How far from its slot the selector is drawn this frame. Also where the slot change is noticed for its sound. */
	public static float hotbar(Object player, int selected) {
		if (player != hotbarOwner) {
			hotbarOwner = player;
			slot = selected;
			shown = selected * 20;
		}
		if (selected != slot) {
			slot = selected;
			UiSounds.hotbar();
			shown = HOTBAR.to(shown, selected * 20, HOTBAR.moving(shown));
		}
		shown = HOTBAR.frame(shown);
		if (!HOTBAR.active()) {
			shown = selected * 20;
			return 0;
		}
		int scale = Math.max(1, Minecraft.getInstance().getWindow().getGuiScale());
		return (float) (Math.rint((shown - selected * 20) * scale) / scale);
	}
}
