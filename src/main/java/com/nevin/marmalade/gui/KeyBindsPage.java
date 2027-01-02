package com.nevin.marmalade.gui;

import com.mojang.blaze3d.platform.InputConstants;
import com.nevin.marmalade.feature.ExtraKeys;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import org.jspecify.annotations.Nullable;

import java.util.Locale;

/** What Marmalade adds to Minecraft's own Key Binds page: a search box and the extra keys of each action. */
public final class KeyBindsPage {
	private KeyBindsPage() {
	}

	/** The page itself: which extra key is waiting for a press. */
	public interface Listener {
		void marmalade$listen(KeyMapping mapping, int slot);

		boolean marmalade$listening(KeyMapping mapping, int slot);

		void marmalade$search(String text);
	}

	/** The list of actions. */
	public interface Filter {
		void marmalade$filter(String text);
	}

	/** One action's row. */
	public interface Row {
		KeyMapping marmalade$key();
	}

	public static @Nullable Listener page() {
		return Minecraft.getInstance().gui.screen() instanceof Listener listener ? listener : null;
	}

	/**
	 * Every word has to be in the action's name, its category or one of its keys.
	 * A single letter only finds that key, or names with a word starting with it.
	 */
	public static boolean matches(KeyMapping mapping, String query) {
		String name = (Component.translatable(mapping.getName()).getString() + " " + mapping.getCategory().label().getString()).toLowerCase(Locale.ROOT);
		for (String word : query.toLowerCase(Locale.ROOT).trim().split("\\s+")) {
			if (word.isEmpty() || (word.length() == 1 ? name.startsWith(word) || name.contains(" " + word) : name.contains(word))) {
				continue;
			}
			boolean key = !mapping.isUnbound() && isKey(mapping.getTranslatedKeyMessage(), word);
			for (int slot = 0; slot < ExtraKeys.SLOTS && !key; slot++) {
				InputConstants.Key extra = ExtraKeys.get(mapping, slot);
				key = extra != InputConstants.UNKNOWN && isKey(extra.getDisplayName(), word);
			}
			if (!key) {
				return false;
			}
		}
		return true;
	}

	private static boolean isKey(Component key, String word) {
		String text = key.getString().toLowerCase(Locale.ROOT);
		return word.length() == 1 ? text.equals(word) : text.contains(word);
	}
}
