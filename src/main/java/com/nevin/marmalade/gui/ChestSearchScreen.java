package com.nevin.marmalade.gui;

import com.nevin.marmalade.feature.ChestMemory;
import com.nevin.marmalade.feature.SmoothScroll;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.item.ItemStack;
import org.jspecify.annotations.Nullable;

/** "Where did I put it?" Search the chests you've opened; click a chest to mark it in the world. */
public class ChestSearchScreen extends Screen {
	private static final int MAX_W = 340;
	/** Places listed for an item before "more". */
	private static final int SHOWN = 5;
	private static final int ROW = 12;
	private static final int HEADER = 20;
	private static @Nullable Runnable next;
	private final @Nullable Screen parent;
	/** Looking for more of this, until you type something else. */
	private @Nullable ItemStack exact;
	private EditBox box;
	private List<ChestMemory.Result> results = List.of();
	private double scroll;
	private final SmoothScroll.Glide glide = new SmoothScroll.Glide();
	private int w;
	private int left;
	private int top;

	/** An item, one of the places it's in, or how many more places there are. */
	private record Line(ChestMemory.Result result, ChestMemory.@Nullable Location location, int more) {
	}

	private final List<Line> lines = new ArrayList<>();
	/** Items whose every place is listed. */
	private final Set<String> opened = new HashSet<>();

	public ChestSearchScreen(@Nullable Screen parent) {
		super(Component.literal("Find Item"));
		this.parent = parent;
	}

	/** Where there's more of an item. Opens next tick, or the key press that asked for it would be typed into the search box. */
	public static void findMore(Screen from, ItemStack stack) {
		ItemStack item = stack.copyWithCount(1);
		next = () -> {
			var mc = net.minecraft.client.Minecraft.getInstance();
			if (mc.gui.screen() == from) {
				ChestSearchScreen screen = new ChestSearchScreen(from);
				screen.exact = item;
				mc.gui.setScreen(screen);
			}
		};
	}

	public static void openNext() {
		if (next != null) {
			Runnable open = next;
			next = null;
			open.run();
		}
	}

	@Override
	protected void init() {
		w = Math.min(MAX_W, width - 8);
		left = (width - w) / 2;
		top = 20;
		String old = box != null ? box.getValue() : exact != null ? exact.getHoverName().getString() : "";
		box = new Ui.Box(font, left + 8, top + 18, w - 16, 16, Component.literal("Search"));
		box.setHint(Component.literal("What are you looking for?").withColor(0xFF777777));
		box.setValue(old);
		if (exact != null) {
			// typing replaces it
			box.moveCursorToEnd(false);
			box.setHighlightPos(0);
		}
		box.setResponder(text -> {
			exact = null;
			opened.clear();
			update(text);
		});
		addRenderableWidget(box);
		setInitialFocus(box);
		update(old);
	}

	private void update(String query) {
		results = exact != null ? ChestMemory.more(exact) : ChestMemory.search(query);
		scroll = 0;
		list();
	}

	private void list() {
		lines.clear();
		for (ChestMemory.Result result : results) {
			lines.add(new Line(result, null, 0));
			List<ChestMemory.Location> places = result.locations();
			// "1 more" would take the line that place could have had
			int shown = opened.contains(key(result)) || places.size() == SHOWN + 1 ? places.size() : Math.min(SHOWN, places.size());
			for (ChestMemory.Location location : places.subList(0, shown)) {
				lines.add(new Line(result, location, 0));
			}
			if (shown < places.size()) {
				lines.add(new Line(result, null, places.size() - shown));
			}
		}
	}

	private static String key(ChestMemory.Result result) {
		return result.id() + "|" + result.name();
	}

	/** How long ago, in a word: chests change, so an old sighting may not be true any more. */
	public static String ago(long millis) {
		long minutes = Math.max(0, millis) / 60_000;
		if (minutes < 1) {
			return "just now";
		}
		if (minutes < 60) {
			return minutes + "m ago";
		}
		if (minutes < 48 * 60) {
			return minutes / 60 + "h ago";
		}
		long days = minutes / (24 * 60);
		return days < 60 ? days + "d ago" : days / 30 + "mo ago";
	}

	private int listTop() {
		return top + 42;
	}

	private int visibleLines() {
		return Math.max(1, (height - listTop() - 24) / ROW);
	}

	private static String direction(double dx, double dz) {
		String[] names = {"S", "SW", "W", "NW", "N", "NE", "E", "SE"};
		double angle = Math.toDegrees(Math.atan2(-dx, dz));
		return names[Math.floorMod((int) Math.round(angle / 45), 8)];
	}

	/** Where a container is, in a few words. */
	public static String near(ChestMemory.Location location) {
		ChestMemory.Stored s = location.container();
		var player = net.minecraft.client.Minecraft.getInstance().player;
		if (ChestMemory.isEnderChest(s)) {
			return "ender chest";
		}
		return location.distance() == Double.MAX_VALUE ? "in a far chest" : "chest " + Math.round(location.distance()) + "m " + direction(s.x - player.getX(), s.z - player.getZ());
	}

	public static String where(ChestMemory.Location location) {
		var player = net.minecraft.client.Minecraft.getInstance().player;
		ChestMemory.Stored s = location.container();
		String block = ChestMemory.itemName(s.block);
		if (ChestMemory.isEnderChest(s)) {
			return "Ender Chest";
		}
		if (location.distance() == Double.MAX_VALUE) {
			return block + " in " + com.nevin.marmalade.feature.Waypoints.dimensionName(s.dimension) + " at " + s.x + " " + s.y + " " + s.z;
		}
		String way = direction(s.x - player.getX(), s.z - player.getZ());
		return String.format(Locale.ROOT, "%s, %dm %s (%d %d %d)", block, Math.round(location.distance()), way, s.x, s.y, s.z);
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor g) {
		int mx = g.mouseX();
		int my = g.mouseY();
		Ui.panel(g, left, top, w, height - 10 - top, 0xF0121419, 0xFF3D5A80);
		Ui.centered(g, font, title, width / 2, top + 6, 0xFFE0E3EA);
		int y = listTop();
		if (box.getValue().isBlank()) {
			Ui.centered(g, font, Component.literal(ChestMemory.countHere() + (ChestMemory.countHere() == 1 ? " container" : " containers") + " remembered here"), width / 2, y + 4, 0xFF8A909C);
			Ui.centered(g, font, Component.literal("Open chests, barrels and shulker boxes to add them."), width / 2, y + 18, 0xFF8A909C);
		} else if (lines.isEmpty()) {
			Ui.centered(g, font, Component.literal("Not in any container you've opened here"), width / 2, y + 4, 0xFFFF7777);
		}
		long now = System.currentTimeMillis();
		scroll = glide.frame(scroll);
		int listBottom = listTop() + visibleLines() * ROW;
		g.enableScissor(left, listTop() - 2, left + w, listBottom);
		g.pose().pushMatrix();
		g.pose().translate(0, -SmoothScroll.fraction(scroll));
		int first = (int) scroll / ROW;
		y -= (int) scroll % ROW;
		for (int i = first; i < Math.min(lines.size(), first + visibleLines() + 1); i++) {
			Line line = lines.get(i);
			if (line.location() == null && line.more() == 0) {
				ChestMemory.Result result = line.result();
				ItemStack icon = new ItemStack(BuiltInRegistries.ITEM.getValue(Identifier.parse(result.id())));
				g.pose().pushMatrix();
				g.pose().translate(left + 8, y - 2);
				g.pose().scale(0.75F, 0.75F);
				g.item(icon, 0, 0);
				g.pose().popMatrix();
				Ui.text(g, font, Component.literal(result.name() + "  \u00d7" + result.total()), left + 24, y + 2, 0xFFFFFFFF);
			} else {
				boolean hover = mx >= left + 4 && mx < left + w - 4 && my >= y && my < y + ROW && my >= listTop() && my < listBottom;
				if (hover) {
					Ui.highlight(g, left + 4, y, w - 8, ROW, 0xFF2A2E37);
				}
				if (line.location() == null) {
					Ui.text(g, font, Component.literal("+" + line.more() + " more, click to show"), left + 24, y + 2, hover ? 0xFFFFFFFF : 0xFF7FA6D6);
				} else {
					String text = "\u00d7" + line.location().count() + "  " + where(line.location());
					Ui.text(g, font, Component.literal(text), left + 24, y + 2, hover ? 0xFFFFFFFF : 0xFFB8BDC7);
					String seen = ago(now - line.location().container().seen);
					Ui.text(g, font, Component.literal(seen), left + w - 10 - font.width(seen), y + 2, 0xFF7A808C);
				}
			}
			y += ROW;
		}
		g.pose().popMatrix();
		g.disableScissor();
		Ui.centered(g, font, Component.literal("Click a chest to mark it in the world"), width / 2, height - 22, 0xFF5A5F6A);
		super.extractRenderState(g);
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
	public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
		if (event.isLeftMouse() && event.x() >= left + 4 && event.x() < left + w - 4) {
			int index = (int) ((event.y() - listTop() + scroll) / ROW);
			if (event.y() >= listTop() && event.y() < listTop() + visibleLines() * ROW && index < lines.size()) {
				Line line = lines.get(index);
				if (line.more() > 0) {
					minecraft.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK));
					opened.add(key(line.result()));
					list();
					return true;
				}
				if (line.location() != null && !ChestMemory.isEnderChest(line.location().container())) {
					minecraft.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK));
					ChestMemory.show(line.location().container(), line.result().name());
					if (parent != null && minecraft.player != null) {
						minecraft.player.closeContainer(); // out of every menu, to go there
					} else {
						onClose();
					}
					return true;
				}
			}
		}
		return super.mouseClicked(event, doubleClick);
	}

	@Override
	public boolean mouseScrolled(double mx, double my, double scrollX, double scrollY) {
		scroll = glide.by(scroll, -Math.signum(scrollY) * 3 * ROW, (lines.size() - visibleLines()) * ROW);
		return true;
	}

	@Override
	public void onClose() {
		minecraft.gui.setScreen(parent);
	}

	@Override
	public boolean isPauseScreen() {
		return false;
	}

	/** For the test run. */
	public int lineCount() {
		return lines.size();
	}

	/** For the test run. */
	public void setQuery(String text) {
		box.setValue(text);
	}
}
