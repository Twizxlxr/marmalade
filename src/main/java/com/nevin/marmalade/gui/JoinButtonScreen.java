package com.nevin.marmalade.gui;

import com.nevin.marmalade.config.ConfigManager;
import com.nevin.marmalade.feature.SmoothScroll;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.multiplayer.ServerList;
import net.minecraft.client.multiplayer.resolver.ServerAddress;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.StringUtil;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

/** Chooses the server for the title screen's Join button: type one, or pick one from your server list. */
public class JoinButtonScreen extends Screen {
	private static final int ACCENT = 0xFF5FD3BC;
	private static final int W = 260;
	private static final int ROW = 16;
	private static final int LIST_TOP = 92;

	private final @Nullable Screen parent;
	private final List<ServerData> servers = new ArrayList<>();
	private EditBox name;
	private EditBox address;
	private String error = "";
	private double scroll;
	private final SmoothScroll.Glide glide = new SmoothScroll.Glide();

	public JoinButtonScreen(@Nullable Screen parent) {
		super(Component.literal("Join Button"));
		this.parent = parent;
	}

	private int left() {
		return (width - W) / 2;
	}

	private int panelHeight() {
		return Math.min(height - 16, LIST_TOP + 34 + Math.max(2, servers.size()) * ROW);
	}

	private int top() {
		return (height - panelHeight()) / 2;
	}

	private int listTop() {
		return top() + LIST_TOP;
	}

	private int listBottom() {
		return top() + panelHeight() - 32;
	}

	private EditBox box(int y, String value, int max, String label) {
		EditBox box = new Ui.Box(font, left() + 60, y, W - 70, 16, Component.literal(label));
		box.setMaxLength(max);
		box.setValue(value);
		addRenderableWidget(box);
		return box;
	}

	@Override
	protected void init() {
		if (servers.isEmpty()) {
			ServerList list = new ServerList(minecraft);
			list.load();
			for (int i = 0; i < list.size(); i++) {
				servers.add(list.get(i));
			}
		}
		var settings = ConfigManager.get().serverList;
		name = box(top() + 26, name != null ? name.getValue() : settings.joinName, 32, "Name");
		address = box(top() + 48, address != null ? address.getValue() : settings.joinAddress, 128, "Address");
		setInitialFocus(address);
	}

	@Override
	public void extractBackground(GuiGraphicsExtractor g) {
		super.extractBackground(g);
		g.fill(0, 0, width, height, 0x90101216);
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor g) {
		int lx = left(), ty = top(), h = panelHeight(), mx = g.mouseX(), my = g.mouseY();
		Ui.panel(g, lx, ty, W, h, 0xF0121419, ACCENT);
		Ui.text(g, font, Component.literal("Join Button").withStyle(ChatFormatting.BOLD), lx + 10, ty + 10, 0xFFFFFFFF, false);
		Ui.text(g, font, "Name", lx + 10, ty + 30, 0xFFA0A0A0, false);
		Ui.text(g, font, "Address", lx + 10, ty + 52, 0xFFA0A0A0, false);
		if (error.isEmpty()) {
			Ui.text(g, font, servers.isEmpty() ? "Your server list is empty" : "Or pick one of your servers", lx + 10, ty + 76, ACCENT, false);
		} else {
			Ui.text(g, font, error, lx + 10, ty + 76, 0xFFFF5555, false);
		}
		int top = listTop(), bottom = listBottom(), most = Math.max(0, servers.size() * ROW - (bottom - top));
		scroll = Math.clamp(glide.frame(scroll), 0, most);
		g.enableScissor(lx, top, lx + W, bottom);
		for (int i = 0; i < servers.size(); i++) {
			ServerData server = servers.get(i);
			int y = top + i * ROW - (int) scroll;
			if (y + ROW < top || y > bottom) {
				continue;
			}
			boolean over = at(mx, my) == i;
			Ui.row(g, lx + 8, y, W - 18, ROW - 1, over, over ? 0xC0000000 : 0x80000000);
			boolean picked = server.ip.equalsIgnoreCase(address.getValue().trim());
			String title = font.plainSubstrByWidth(plain(server.name), 110);
			Ui.text(g, font, title, lx + 12, y + 4, picked ? ACCENT : 0xFFFFFFFF, false);
			String ip = font.plainSubstrByWidth(server.ip, W - 40 - font.width(title));
			Ui.text(g, font, ip, lx + W - 14 - font.width(ip), y + 4, 0xFF808080, false);
		}
		g.disableScissor();
		if (most > 0) {
			int space = bottom - top, bar = Math.max(12, space * space / (space + most));
			Ui.scrollbar(g, lx + W - 8, top + (int) ((space - bar) * (scroll / most)), 2, bar, 0xA0FFFFFF);
		}
		button(g, "Save", lx + W - 118, mx, my);
		button(g, "Cancel", lx + W - 62, mx, my);
		super.extractRenderState(g);
	}

	private int buttonY() {
		return top() + panelHeight() - 25;
	}

	private void button(GuiGraphicsExtractor g, String label, int x, int mx, int my) {
		boolean over = over(mx, my, x);
		Ui.button(g, x, buttonY(), 52, 16, over, over ? 0xC0404040 : 0xA0202020);
		Ui.label(g, font, label, x + 26, buttonY() + 4, 0xFFFFFFFF);
	}

	private boolean over(double mx, double my, int x) {
		return mx >= x && mx < x + 52 && my >= buttonY() && my < buttonY() + 16;
	}

	/** The server under the mouse, or -1. */
	private int at(double mx, double my) {
		if (mx < left() + 8 || mx >= left() + W - 10 || my < listTop() || my >= listBottom()) {
			return -1;
		}
		int i = (int) ((my - listTop() + scroll) / ROW);
		return i < servers.size() ? i : -1;
	}

	private static String plain(String text) {
		return StringUtil.stripColor(text).trim();
	}

	/** An empty address is fine: the button then asks for a server again. */
	private void save() {
		String to = address.getValue().trim();
		if (!to.isEmpty() && !ServerAddress.isValidAddress(to)) {
			error = "That address doesn't look right";
			return;
		}
		var settings = ConfigManager.get().serverList;
		settings.joinName = name.getValue().trim();
		settings.joinAddress = to;
		ConfigManager.save();
		onClose();
	}

	private void sound() {
		minecraft.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK));
	}

	@Override
	public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
		if (event.isLeftMouse()) {
			int i = at(event.x(), event.y());
			if (i >= 0) {
				sound();
				error = "";
				name.setValue(plain(servers.get(i).name));
				address.setValue(servers.get(i).ip);
				return true;
			}
			if (over(event.x(), event.y(), left() + W - 118)) {
				sound();
				save();
				return true;
			}
			if (over(event.x(), event.y(), left() + W - 62)) {
				sound();
				onClose();
				return true;
			}
		}
		return super.mouseClicked(event, doubleClick);
	}

	@Override
	public boolean mouseScrolled(double mx, double my, double scrollX, double scrollY) {
		scroll = glide.by(scroll, -scrollY * ROW * 2, servers.size() * ROW - (listBottom() - listTop()));
		return true;
	}

	@Override
	public boolean keyPressed(KeyEvent event) {
		if (event.key() == com.mojang.blaze3d.platform.InputConstants.KEY_RETURN) {
			save();
			return true;
		}
		return super.keyPressed(event);
	}

	@Override
	public void onClose() {
		minecraft.gui.setScreen(parent);
	}

	/** For the test run: types a server in and saves it; true when it was accepted. */
	public boolean testSave(String newName, String newAddress) {
		name.setValue(newName);
		address.setValue(newAddress);
		save();
		return error.isEmpty();
	}
}
