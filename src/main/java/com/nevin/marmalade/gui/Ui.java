package com.nevin.marmalade.gui;

import com.mojang.blaze3d.platform.NativeImage;
import com.nevin.marmalade.Marmalade;
import com.nevin.marmalade.config.ConfigManager;
import com.nevin.marmalade.config.ModConfig;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.GuiPipeline;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.data.AtlasIds;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.Resource;

import java.io.InputStream;
import java.util.List;

/**
 * Draws the parts every Marmalade menu is made of, in the theme that's picked. The menus themselves are written
 * in the Default theme's colours; {@link #ink} turns those into the other themes' colours.
 */
public final class Ui {
	private static final int ACCENT = 0xFF5FD3BC;

	/** A theme made of plain colours. */
	private record Look(int panel, int border, int text, int dim, int faint, int accent, int row, int rowOver,
	                    int button, int buttonOver, int buttonOn, int buttonOff, int danger, int edge, int field, boolean light) {
	}

	private static final Look DARK = new Look(0xFF18191D, 0xFF3A3C44, 0xFFF0F1F4, 0xFFA3A7B1, 0xFF6F737D, 0xFF8DB6FF, 0xFF202227, 0xFF2C2F36,
			0xFF2B2D34, 0xFF3D4049, 0xFF35507E, 0xFF1D1E22, 0xFF8E2F2F, 0xFF454852, 0xFF0F1013, false);
	private static final Look LIGHT = new Look(0xFFF2F3F6, 0xFFAEB3BD, 0xFF1F2227, 0xFF575C66, 0xFF868B95, 0xFF17705F, 0xFFE5E7EC, 0xFFD5D9E1,
			0xFFDADDE4, 0xFFC6CBD5, 0xFFA9DCD0, 0xFFE9EAEE, 0xFFF0B0B0, 0xFFB0B5C0, 0xFFFFFFFF, true);

	private static final Identifier WINDOW = Identifier.withDefaultNamespace("textures/gui/container/generic_54.png");
	/** Textures that make a pack one with a UI of its own. */
	private static final List<Identifier> UI_TEXTURES = List.of(WINDOW, Identifier.withDefaultNamespace("textures/gui/container/inventory.png"),
			Identifier.withDefaultNamespace("textures/gui/sprites/widget/button.png"));
	/** How thick the frame around a window is, in the texture. */
	private static final int FRAME = 4;

	// what the texture pack's chest window looks like, read again after every resource reload
	private static Object readFor;
	private static boolean packHasUi;
	private static boolean readable;
	private static int windowTop;
	private static int windowBottom;
	private static int windowFill;
	private static boolean windowLight;

	private Ui() {
	}

	// ---------------------------------------------------------------- which theme

	/** The theme in use. Texture Pack gives way to the fallback when no pack has a UI. */
	public static ModConfig.Theme theme() {
		ModConfig.Menus menus = ConfigManager.get().menus;
		if (menus.theme != ModConfig.Theme.TEXTURE_PACK) {
			return menus.theme;
		}
		read();
		if (packHasUi && readable) {
			return ModConfig.Theme.TEXTURE_PACK;
		}
		return switch (menus.fallback) {
			case DARK -> ModConfig.Theme.DARK;
			case LIGHT -> ModConfig.Theme.LIGHT;
			case MINECRAFT -> readable ? ModConfig.Theme.TEXTURE_PACK : ModConfig.Theme.DEFAULT;
			case DEFAULT -> ModConfig.Theme.DEFAULT;
		};
	}

	public static boolean isDefault() {
		return theme() == ModConfig.Theme.DEFAULT;
	}

	private static boolean textured() {
		return theme() == ModConfig.Theme.TEXTURE_PACK;
	}

	/** The colours of the Dark or Light theme, or null for the other two. */
	private static Look look() {
		return switch (theme()) {
			case DARK -> DARK;
			case LIGHT -> LIGHT;
			default -> null;
		};
	}

	private static void read() {
		Minecraft mc = Minecraft.getInstance();
		Object sprite;
		try {
			sprite = mc.getAtlasManager().getAtlasOrThrow(AtlasIds.GUI).getSprite(sprite("widget/button"));
		} catch (RuntimeException e) {
			return; // still loading
		}
		if (sprite == readFor) {
			return;
		}
		readFor = sprite;
		packHasUi = false;
		for (Identifier texture : UI_TEXTURES) {
			String pack = mc.getResourceManager().getResource(texture).map(Resource::sourcePackId).orElse("vanilla");
			packHasUi |= !pack.equals("vanilla") && !pack.equals("fabric") && !pack.equals("marmalade");
		}
		readable = false;
		try (InputStream in = mc.getResourceManager().getResourceOrThrow(WINDOW).open(); NativeImage image = NativeImage.read(in)) {
			int scale = Math.max(1, image.getWidth() / 256);
			int top = 0, bottom = 222;
			// some packs leave a gap above the window, for a title bar of their own size
			while (top < 20 && image.getPixel(88 * scale, top * scale) >>> 24 < 30) {
				top++;
			}
			while (bottom > 200 && image.getPixel(88 * scale, (bottom - 1) * scale) >>> 24 < 30) {
				bottom--;
			}
			windowTop = top;
			windowBottom = bottom;
			// the bare strip between the frame and the first column of slots
			windowFill = image.getPixel(5 * scale, 60 * scale);
			windowLight = brightness(windowFill) > 0.55 && windowFill >>> 24 > 100;
			readable = true;
		} catch (Exception e) {
			Marmalade.LOGGER.warn("Could not read the texture pack's window for Marmalade's menus", e);
		}
	}

	private static Identifier sprite(String name) {
		return Identifier.withDefaultNamespace(name);
	}

	/** For the test run. */
	public static String describe() {
		return theme() + " packUi=" + packHasUi + " window " + windowTop + "-" + windowBottom + " fill " + Integer.toHexString(windowFill) + (windowLight ? " light" : " dark");
	}

	// ---------------------------------------------------------------- colours

	private static double brightness(int c) {
		return ((c >> 16 & 255) * 0.299 + (c >> 8 & 255) * 0.587 + (c & 255) * 0.114) / 255;
	}

	private static boolean light() {
		Look look = look();
		return look != null ? look.light() : textured() && windowLight;
	}

	/** A text colour of the Default theme, as it should be on this theme's panels. */
	public static int ink(int color) {
		ModConfig.Theme theme = theme();
		if (theme == ModConfig.Theme.DEFAULT) {
			return color;
		}
		Look look = look();
		if (color == ACCENT) {
			return look != null ? look.accent() : windowLight ? 0xFF25594F : 0xFFFFFFA0;
		}
		int r = color >> 16 & 255, green = color >> 8 & 255, b = color & 255;
		int most = Math.max(r, Math.max(green, b)), least = Math.min(r, Math.min(green, b));
		if (most - least < 40) {
			int step = most >= 0xC8 ? 0 : most >= 0x88 ? 1 : 2;
			if (look != null) {
				return step == 0 ? look.text() : step == 1 ? look.dim() : look.faint();
			}
			return windowLight ? step == 0 ? 0xFF303030 : step == 1 ? 0xFF505050 : 0xFF6C6C6C
					: step == 0 ? 0xFFFFFFFF : step == 1 ? 0xFFC4C8CC : 0xFF979CA2;
		}
		if (!light()) {
			return color;
		}
		// a bright colour would be unreadable on a light panel: the same one, darker
		double by = Math.min(1, 0.36 / brightness(color));
		return color & 0xFF000000 | (int) (r * by) << 16 | (int) (green * by) << 8 | (int) (b * by);
	}

	/** For the test run: the lowest contrast any of the menus' text colours has on a panel. */
	public static double testContrast() {
		Look look = look();
		int panel = look != null ? look.panel() : textured() ? windowFill : 0xFF121419;
		double worst = 99;
		for (int color : new int[]{0xFFFFFFFF, 0xFFE0E3EA, 0xFFA0A0A0, 0xFF8A909C, 0xFF808080, ACCENT, 0xFFFF8080, 0xFF80E080, 0xFFE0C070, 0xFFFFE066, 0xFFFF5555, 0xFF7FA6D6}) {
			double a = luminance(ink(color)) + 0.05, b = luminance(panel) + 0.05;
			worst = Math.min(worst, Math.max(a, b) / Math.min(a, b));
		}
		return worst;
	}

	private static double luminance(int c) {
		double[] part = {(c >> 16 & 255) / 255.0, (c >> 8 & 255) / 255.0, (c & 255) / 255.0};
		for (int i = 0; i < 3; i++) {
			part[i] = part[i] <= 0.04045 ? part[i] / 12.92 : Math.pow((part[i] + 0.055) / 1.055, 2.4);
		}
		return part[0] * 0.2126 + part[1] * 0.7152 + part[2] * 0.0722;
	}

	// ---------------------------------------------------------------- text on a panel

	public static void text(GuiGraphicsExtractor g, Font font, String text, int x, int y, int color, boolean shadow) {
		g.text(font, text, x, y, ink(color), shadow && !light());
	}

	public static void text(GuiGraphicsExtractor g, Font font, Component text, int x, int y, int color, boolean shadow) {
		g.text(font, text, x, y, ink(color), shadow && !light());
	}

	public static void text(GuiGraphicsExtractor g, Font font, net.minecraft.util.FormattedCharSequence text, int x, int y, int color, boolean shadow) {
		g.text(font, text, x, y, ink(color), shadow && !light());
	}

	public static void text(GuiGraphicsExtractor g, Font font, Component text, int x, int y, int color) {
		text(g, font, text, x, y, color, true);
	}

	public static void centered(GuiGraphicsExtractor g, Font font, Component text, int x, int y, int color) {
		text(g, font, text, x - font.width(text) / 2, y, color, true);
	}

	public static void centered(GuiGraphicsExtractor g, Font font, String text, int x, int y, int color) {
		text(g, font, text, x - font.width(text) / 2, y, color, true);
	}

	// ---------------------------------------------------------------- parts

	/** A window. The colour is the Default theme's; the line along its top too, 0 for none. */
	public static void panel(GuiGraphicsExtractor g, int x, int y, int w, int h, int color, int line) {
		Look look = look();
		if (look != null) {
			g.fill(x, y, x + w, y + h, look.panel());
			g.outline(x, y, w, h, look.border());
		} else if (textured()) {
			window(g, x, y, w, h);
		} else {
			g.fill(x, y, x + w, y + h, color);
			if (line != 0) {
				g.fill(x, y, x + w, y + 1, line);
			}
		}
	}

	/** The pack's chest window at any size: its corners, its edges pulled along, and its plain colour inside. */
	private static void window(GuiGraphicsExtractor g, int x, int y, int w, int h) {
		int r = x + w - FRAME, b = y + h - FRAME, right = 176 - FRAME, bottom = windowBottom - FRAME;
		if (windowFill >>> 24 < 150) {
			// a see-through pack: enough behind it to read the text
			g.fill(x + 1, y + 1, x + w - 1, y + h - 1, 0xA0101216);
		}
		g.fill(x + FRAME, y + FRAME, r, b, windowFill);
		piece(g, x, y, FRAME, FRAME, 0, windowTop, FRAME, FRAME);
		piece(g, r, y, FRAME, FRAME, right, windowTop, FRAME, FRAME);
		piece(g, x, b, FRAME, FRAME, 0, bottom, FRAME, FRAME);
		piece(g, r, b, FRAME, FRAME, right, bottom, FRAME, FRAME);
		piece(g, x + FRAME, y, w - FRAME * 2, FRAME, 88, windowTop, 1, FRAME);
		piece(g, x + FRAME, b, w - FRAME * 2, FRAME, 88, bottom, 1, FRAME);
		piece(g, x, y + FRAME, FRAME, h - FRAME * 2, 0, 60, FRAME, 1);
		piece(g, r, y + FRAME, FRAME, h - FRAME * 2, right, 60, FRAME, 1);
	}

	private static void piece(GuiGraphicsExtractor g, int x, int y, int w, int h, int u, int v, int uw, int vh) {
		if (w > 0 && h > 0) {
			g.blit(GuiPipeline.TEXTURED, WINDOW, x, y, u, v, w, h, uw, vh, 256, 256);
		}
	}

	/** A bar across the screen, over the map. */
	public static void bar(GuiGraphicsExtractor g, int x, int y, int w, int h, int color) {
		Look look = look();
		g.fill(x, y, x + w, y + h, look != null ? look.panel() : textured() ? 0xE0000000 | windowFill & 0xFFFFFF : color);
	}

	/** One line of a list. */
	public static void row(GuiGraphicsExtractor g, int x, int y, int w, int h, boolean over, int color) {
		Look look = look();
		int c = look != null ? over ? look.rowOver() : look.row()
				: !textured() ? color : windowLight ? over ? 0x38000000 : 0x14000000 : over ? 0x38FFFFFF : 0x14FFFFFF;
		g.fill(x, y, x + w, y + h, c);
	}

	/** Behind what the mouse is over or what's picked. */
	public static void highlight(GuiGraphicsExtractor g, int x, int y, int w, int h, int color) {
		Look look = look();
		g.fill(x, y, x + w, y + h, look != null ? look.rowOver() : light() ? 0x30000000 : color);
	}

	/** A line or block in the accent colour. */
	public static void accent(GuiGraphicsExtractor g, int x, int y, int w, int h) {
		g.fill(x, y, x + w, y + h, ink(ACCENT));
	}

	/** A button without its label. The colour is the Default theme's for the state it's in. */
	public static void button(GuiGraphicsExtractor g, int x, int y, int w, int h, boolean over, boolean on, boolean enabled, boolean danger, int color) {
		Look look = look();
		if (look != null) {
			g.fill(x, y, x + w, y + h, danger ? look.danger() : !enabled ? look.buttonOff() : on ? look.buttonOn() : over ? look.buttonOver() : look.button());
			g.outline(x, y, w, h, over && enabled ? look.accent() : look.edge());
		} else if (textured()) {
			g.blitSprite(GuiPipeline.TEXTURED, sprite(!enabled ? "widget/button_disabled" : over || on ? "widget/button_highlighted" : "widget/button"), x, y, w, h);
			if (danger) {
				g.fill(x + 1, y + 1, x + w - 1, y + h - 1, 0x80C02020);
			} else if (on) {
				g.fill(x + 1, y + 1, x + w - 1, y + h - 1, 0x405FD3BC);
			}
		} else {
			g.fill(x, y, x + w, y + h, color);
		}
	}

	public static void button(GuiGraphicsExtractor g, int x, int y, int w, int h, boolean over, int color) {
		button(g, x, y, w, h, over, false, true, false, color);
	}

	/** A button's label. Texture packs expect it white, whatever their windows look like. */
	public static void label(GuiGraphicsExtractor g, Font font, String text, int x, int y, int color) {
		if (look() != null) {
			centered(g, font, text, x, y, color);
		} else {
			g.centeredText(font, text, x, y, color);
		}
	}

	public static void label(GuiGraphicsExtractor g, Font font, Component text, int x, int y, int color) {
		if (look() != null) {
			centered(g, font, text, x, y, color);
		} else {
			g.centeredText(font, text, x, y, color);
		}
	}

	/** The colour of a button's label, for one that isn't centred. */
	public static int labelInk(int color) {
		return look() != null ? ink(color) : color;
	}

	/** An item slot, border included. */
	public static void slot(GuiGraphicsExtractor g, int x, int y, int size) {
		Look look = look();
		if (textured()) {
			g.blitSprite(GuiPipeline.TEXTURED, sprite("container/slot"), x, y, size, size);
			return;
		}
		g.fill(x, y, x + size, y + size, look != null ? look.edge() : 0xFF3A3A3A);
		g.fill(x + 1, y + 1, x + size - 1, y + size - 1, look != null ? look.rowOver() : 0xFF1C1C1C);
	}

	public static void scrollbar(GuiGraphicsExtractor g, int x, int y, int w, int h, int color) {
		Look look = look();
		g.fill(x, y, x + w, y + h, look != null ? look.dim() : light() ? 0xA0404040 : color);
	}

	public static void checkbox(GuiGraphicsExtractor g, int x, int y, boolean on, boolean over) {
		if (textured()) {
			g.blitSprite(GuiPipeline.TEXTURED, sprite("widget/checkbox" + (on ? "_selected" : "") + (over ? "_highlighted" : "")), x - 1, y - 1, 12, 12);
			return;
		}
		g.outline(x, y, 10, 10, ink(on ? ACCENT : 0xFFA0A0A0));
		if (on) {
			accent(g, x + 2, y + 2, 6, 6);
		}
	}

	/** A slider in a row of a list; the knob is 3 wide and starts at the given place. */
	public static void slider(GuiGraphicsExtractor g, int x, int y, int w, int knob, boolean over) {
		if (textured()) {
			g.blitSprite(GuiPipeline.TEXTURED, sprite("widget/slider"), x - 1, y - 5, w + 2, 11);
			g.blitSprite(GuiPipeline.TEXTURED, sprite(over ? "widget/slider_handle_highlighted" : "widget/slider_handle"), knob - 1, y - 5, 5, 11);
			return;
		}
		Look look = look();
		g.fill(x, y, x + w, y + 2, look != null ? look.edge() : 0xFF4A4A4A);
		accent(g, x, y, knob - x, 2);
		g.fill(knob, y - 4, knob + 3, y + 5, ink(over ? 0xFFFFFFFF : 0xFFD0D0D0));
	}

	/** Marks a text box as one of ours, so it follows the theme. */
	public static final class Box extends EditBox {
		public Box(Font font, int x, int y, int w, int h, Component name) {
			super(font, x, y, w, h, name);
		}

		/** Without a shadow, which would smudge it on a light box. */
		@Override
		public void setHint(Component hint) {
			super.setHint(hint.copy().withStyle(style -> style.withShadowColor(0)));
		}
	}

	/** Draws a text box of ours in the Dark or Light theme. False when it should look as Minecraft (or the pack) has it. */
	public static boolean field(GuiGraphicsExtractor g, EditBox box) {
		if (!(box instanceof Box)) {
			return false;
		}
		Look look = look();
		box.setTextColor(look != null ? look.text() : EditBox.DEFAULT_TEXT_COLOR);
		box.setTextShadow(look == null || !look.light());
		if (look == null) {
			return false;
		}
		g.fill(box.getX(), box.getY(), box.getX() + box.getWidth(), box.getY() + box.getHeight(), look.field());
		g.outline(box.getX(), box.getY(), box.getWidth(), box.getHeight(), box.isFocused() ? look.accent() : look.edge());
		return true;
	}
}
