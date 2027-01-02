package com.nevin.marmalade.feature;

import com.nevin.marmalade.config.ConfigManager;
import com.nevin.marmalade.config.ModConfig;
import com.nevin.marmalade.gui.JoinButtonScreen;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.ConnectScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.multiplayer.SafetyScreen;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.multiplayer.ServerList;
import net.minecraft.client.multiplayer.resolver.ServerAddress;
import net.minecraft.network.chat.Component;

/** The button next to Multiplayer on the title screen that joins one server of your choice. */
public final class JoinButton {
	private JoinButton() {
	}

	public static boolean isSet() {
		return !ConfigManager.get().serverList.joinAddress.isBlank();
	}

	/** Makes room beside the Multiplayer button and returns the new one. */
	public static Button create(Screen screen, Button multiplayer) {
		int x, w;
		if (multiplayer.getWidth() >= 150) {
			int half = (multiplayer.getWidth() - 4) / 2;
			x = multiplayer.getX() + multiplayer.getWidth() - half;
			w = half;
			multiplayer.setWidth(half);
		} else {
			// another mod already put something there: go beside the whole row
			x = screen.width / 2 + 104;
			w = Math.min(98, screen.width - x - 4);
		}
		Button button = Button.builder(Component.literal(label()), b -> press(screen)).bounds(x, multiplayer.getY(), w, multiplayer.getHeight()).build();
		button.active = multiplayer.active;
		button.setTooltip(Tooltip.create(Component.literal(isSet() ? ConfigManager.get().serverList.joinAddress + "\nRight-click to change" : "Choose a server to join from here")));
		return button;
	}

	private static String label() {
		ModConfig.ServerListSettings settings = ConfigManager.get().serverList;
		if (!isSet()) {
			return "Join Server...";
		}
		return "Join " + (settings.joinName.isBlank() ? settings.joinAddress : settings.joinName);
	}

	private static void press(Screen screen) {
		if (isSet()) {
			join(screen);
		} else {
			Minecraft.getInstance().gui.setScreen(new JoinButtonScreen(screen));
		}
	}

	/** The same as picking the server in the multiplayer list. */
	private static void join(Screen screen) {
		Minecraft mc = Minecraft.getInstance();
		if (!mc.options.skipMultiplayerWarning) {
			// Minecraft's own notice about online play comes first, once
			mc.gui.setScreen(new SafetyScreen(screen));
			return;
		}
		ModConfig.ServerListSettings settings = ConfigManager.get().serverList;
		String address = settings.joinAddress.trim();
		// from your list when it's there, for what you chose about its resource pack
		ServerList list = new ServerList(mc);
		list.load();
		ServerData server = list.get(address);
		if (server == null) {
			server = new ServerData(settings.joinName.isBlank() ? address : settings.joinName, address, ServerData.Type.OTHER);
		}
		ConnectScreen.startConnecting(screen, mc, ServerAddress.parseString(address), server, false, null);
	}
}
