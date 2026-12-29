package com.nevin.marmalade.gui;

import com.nevin.marmalade.feature.MapLimit;
import com.nevin.marmalade.feature.Waypoints;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import org.jspecify.annotations.Nullable;

/** Sets how far the maps go on this server and dimension: a size and a centre. */
public class MapLimitScreen extends Screen {
	private static final int W = 260;
	private static final int H = 164;
	private static final int ACCENT = 0xFF5FD3BC;

	private final @Nullable Screen parent;
	private EditBox sizeX;
	private EditBox sizeZ;
	private EditBox centerX;
	private EditBox centerZ;

	public MapLimitScreen(@Nullable Screen parent) {
		super(Component.literal("Map Limit"));
		this.parent = parent;
	}

	private record Button(int x, int y, int w, String label, Runnable action) {
		boolean hit(double mx, double my) {
			return mx >= x && mx < x + w && my >= y && my < y + 16;
		}
	}

	private int left() {
		return (width - W) / 2;
	}

	private int top() {
		return (height - H) / 2;
	}

	private EditBox box(int bx, int by, @Nullable EditBox old, String value, String label) {
		EditBox box = new EditBox(font, bx, by, 70, 16, Component.literal(label));
		box.setMaxLength(12);
		box.setValue(old != null ? old.getValue() : value);
		addRenderableWidget(box);
		return box;
	}

	@Override
	protected void init() {
		MapLimit.Limit now = MapLimit.here(minecraft);
		int lx = left() + 70;
		int ty = top() + 30;
		sizeX = box(lx, ty, sizeX, now == null ? "" : Integer.toString(now.sizeX()), "Size X");
		sizeZ = box(lx + 94, ty, sizeZ, now == null ? "" : Integer.toString(now.sizeZ()), "Size Z");
		centerX = box(lx, ty + 24, centerX, now == null ? "0" : Integer.toString(now.centerX()), "Centre X");
		centerZ = box(lx + 94, ty + 24, centerZ, now == null ? "0" : Integer.toString(now.centerZ()), "Centre Z");
		setInitialFocus(sizeX);
	}

	/** What's typed in, or null while it isn't a proper limit. */
	private MapLimit.@Nullable Limit typed() {
		Integer sx = MapLimit.number(sizeX.getValue());
		// one size is enough for a square
		Integer sz = sizeZ.getValue().isBlank() ? sx : MapLimit.number(sizeZ.getValue());
		Integer cx = MapLimit.number(centerX.getValue());
		Integer cz = MapLimit.number(centerZ.getValue());
		if (sx == null || sz == null || cx == null || cz == null || sx < MapLimit.MIN_SIZE || sz < MapLimit.MIN_SIZE) {
			return null;
		}
		return new MapLimit.Limit(sx, sz, cx, cz);
	}

	private java.util.List<Button> buttons() {
		java.util.List<Button> list = new java.util.ArrayList<>();
		int by = top() + H - 24;
		list.add(new Button(left() + W - 58, by, 48, "Cancel", this::onClose));
		if (typed() != null) {
			list.add(new Button(left() + W - 110, by, 48, "Save", this::save));
		}
		if (MapLimit.here(minecraft) != null) {
			list.add(new Button(left() + 10, by, 60, "No Limit", () -> {
				MapLimit.set(minecraft, null);
				onClose();
			}));
		}
		MapLimit.Limit border = MapLimit.serverBorder(minecraft);
		if (border != null) {
			String label = "Use Server Border (" + border.sizeX() + " x " + border.sizeZ() + ")";
			list.add(new Button(left() + 10, top() + 116, font.width(label) + 12, label, () -> {
				sizeX.setValue(Integer.toString(border.sizeX()));
				sizeZ.setValue(Integer.toString(border.sizeZ()));
				centerX.setValue(Integer.toString(border.centerX()));
				centerZ.setValue(Integer.toString(border.centerZ()));
			}));
		}
		return list;
	}

	private void save() {
		MapLimit.Limit limit = typed();
		if (limit != null) {
			MapLimit.set(minecraft, limit);
			onClose();
		}
	}

	@Override
	public void extractBackground(GuiGraphicsExtractor g) {
		if (minecraft.level == null) {
			super.extractBackground(g);
		} else {
			extractBlurredBackground(g);
		}
		g.fill(0, 0, width, height, 0x90101216);
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor g) {
		int lx = left();
		int ty = top();
		g.fill(lx, ty, lx + W, ty + H, 0xE0101010);
		g.fill(lx, ty, lx + W, ty + 1, ACCENT);
		g.text(font, Component.literal("Map Limit").withStyle(ChatFormatting.BOLD), lx + 10, ty + 10, 0xFFFFFFFF, false);
		String where = minecraft.level == null ? "Join a server or world first" : Waypoints.dimensionName(Waypoints.currentDimension(minecraft)) + ", this server only";
		g.text(font, where, lx + W - 10 - font.width(where), ty + 10, 0xFF808080, false);
		g.text(font, "Size", lx + 10, ty + 34, 0xFFA0A0A0, false);
		g.text(font, "x", lx + 149, ty + 34, 0xFFA0A0A0, false);
		g.text(font, "Centre X, Z", lx + 10, ty + 58, 0xFFA0A0A0, false);
		MapLimit.Limit limit = typed();
		if (limit != null) {
			g.text(font, "X from " + limit.minX() + " to " + limit.maxX(), lx + 10, ty + 82, 0xFFE0E3EA, false);
			g.text(font, "Z from " + limit.minZ() + " to " + limit.maxZ(), lx + 10, ty + 94, 0xFFE0E3EA, false);
		} else if (sizeX.getValue().isBlank()) {
			g.text(font, "Type the full width of the border, like 10000 or 10k", lx + 10, ty + 82, 0xFF808080, false);
		} else {
			g.text(font, "Use whole numbers, " + MapLimit.MIN_SIZE + " blocks or more", lx + 10, ty + 82, 0xFFFF5555, false);
		}
		for (Button b : buttons()) {
			g.fill(b.x(), b.y(), b.x() + b.w(), b.y() + 16, b.hit(g.mouseX(), g.mouseY()) ? 0xC0505050 : 0xC0303030);
			g.centeredText(font, b.label(), b.x() + b.w() / 2, b.y() + 4, 0xFFFFFFFF);
		}
		super.extractRenderState(g);
	}

	@Override
	public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
		if (event.isLeftMouse()) {
			for (Button b : buttons()) {
				if (b.hit(event.x(), event.y())) {
					minecraft.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK));
					b.action().run();
					return true;
				}
			}
		}
		return super.mouseClicked(event, doubleClick);
	}

	@Override
	public boolean keyPressed(KeyEvent event) {
		if (event.isConfirmation() && typed() != null) {
			save();
			return true;
		}
		return super.keyPressed(event);
	}

	@Override
	public void onClose() {
		minecraft.gui.setScreen(parent);
	}

	@Override
	public boolean isPauseScreen() {
		return false;
	}
}
