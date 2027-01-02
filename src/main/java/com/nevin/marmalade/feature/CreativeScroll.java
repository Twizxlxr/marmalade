package com.nevin.marmalade.feature;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.world.Container;
import net.minecraft.world.item.ItemStack;
import org.jspecify.annotations.Nullable;

import java.util.List;

/**
 * Smooth scrolling for the creative inventory. Minecraft only ever shows whole rows there, so while it moves
 * the slots draw no items and the rows in between are drawn here. The slots themselves change right away.
 */
public final class CreativeScroll {
	private static final int ROWS = 5;
	private static final int COLUMNS = 9;
	private static final int SLOT = 18;
	private static final SmoothScroll.Glide GLIDE = new SmoothScroll.Glide();
	/** The container whose slots must not draw their items right now. */
	private static @Nullable Container hidden;
	private static double shown;
	private static int row;
	private static int size;

	private CreativeScroll() {
	}

	public static int row(float scroll, int items) {
		return Math.max(0, (int) (scroll * (Math.ceilDiv(items, COLUMNS) - ROWS) + 0.5));
	}

	/** The wheel moved the list from one row to another. */
	public static void scrolled(Container slots, int from, int to, int items) {
		if (from == to || !SmoothScroll.on()) {
			return;
		}
		if (hidden == null || row != from) {
			GLIDE.stop();
			shown = from * SLOT;
		}
		shown = GLIDE.by(shown, (to - from) * SLOT, Double.MAX_VALUE);
		hidden = slots;
		row = to;
		size = items;
	}

	public static void stop() {
		hidden = null;
	}

	public static boolean hides(Container container) {
		return hidden != null && container == hidden;
	}

	/** Once per frame, before the slots are drawn. */
	public static void frame(int currentRow, int items) {
		if (hidden == null) {
			return;
		}
		if (currentRow != row || items != size) {
			hidden = null;
			return;
		}
		shown = GLIDE.frame(shown);
		if (!GLIDE.active()) {
			hidden = null;
		}
	}

	public static void draw(GuiGraphicsExtractor g, List<ItemStack> items, int x, int y) {
		if (hidden == null) {
			return;
		}
		var font = Minecraft.getInstance().font;
		int first = (int) shown / SLOT;
		g.enableScissor(x - 1, y - 1, x - 1 + COLUMNS * SLOT, y - 1 + ROWS * SLOT);
		g.pose().pushMatrix();
		g.pose().translate(0, -SmoothScroll.fraction(shown));
		for (int r = first; r <= first + ROWS; r++) {
			for (int c = 0; c < COLUMNS; c++) {
				int index = r * COLUMNS + c;
				if (index >= 0 && index < items.size() && !items.get(index).isEmpty()) {
					int iy = y + r * SLOT - (int) shown;
					g.item(items.get(index), x + c * SLOT, iy);
					g.itemDecorations(font, items.get(index), x + c * SLOT, iy);
				}
			}
		}
		g.pose().popMatrix();
		g.disableScissor();
	}

	/** For the scroll bar: where it is while moving, otherwise what it was going to be. */
	public static float bar(float scroll, int items) {
		int rows = Math.ceilDiv(items, COLUMNS) - ROWS;
		return hidden == null || rows <= 0 ? scroll : (float) Math.clamp(shown / (rows * SLOT), 0, 1);
	}
}
