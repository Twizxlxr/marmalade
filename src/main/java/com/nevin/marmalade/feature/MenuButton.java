package com.nevin.marmalade.feature;

import com.nevin.marmalade.Marmalade;
import com.nevin.marmalade.gui.SettingsScreen;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.SpriteIconButton;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** The small button that opens Marmalade, in the row of icons on the title and Escape screens. */
public final class MenuButton {
	public static final Component NAME = Component.literal("Marmalade Settings");
	private static final int SIZE = 20;

	private MenuButton() {
	}

	public static Button create(Screen screen) {
		Button button = SpriteIconButton.builder(NAME, b -> Minecraft.getInstance().gui.setScreen(new SettingsScreen(screen)), true)
				.sprite(Identifier.fromNamespaceAndPath(Marmalade.ID, "menu_button"), 16, 16).build();
		button.setSize(SIZE, SIZE);
		button.setTooltip(Tooltip.create(NAME));
		List<AbstractWidget> row = iconRow(screen);
		if (!row.isEmpty()) {
			// last in the row, which moves over by half a button to stay centred
			AbstractWidget last = row.getLast();
			int step = last.getX() - row.get(row.size() - 2).getX();
			row.forEach(icon -> icon.setX(icon.getX() - step / 2));
			button.setPosition(last.getX() + step, last.getY());
			return button;
		}
		int x = screen.width - SIZE - 6, y = 6;
		// another mod may have put something in the corner already
		while (x > screen.width / 2 && taken(screen, x, y)) {
			x -= SIZE + 2;
		}
		button.setPosition(x, y);
		return button;
	}

	/** The most icon buttons side by side, from left to right; none when there aren't at least two. */
	private static List<AbstractWidget> iconRow(Screen screen) {
		Map<Integer, List<AbstractWidget>> rows = new HashMap<>();
		for (var child : screen.children()) {
			if (child instanceof AbstractWidget w && w.getWidth() == SIZE && w.getHeight() == SIZE) {
				rows.computeIfAbsent(w.getY(), y -> new ArrayList<>()).add(w);
			}
		}
		List<AbstractWidget> most = rows.values().stream().filter(r -> r.size() > 1).max(Comparator.comparingInt(List::size)).orElse(List.of());
		return most.stream().sorted(Comparator.comparingInt(AbstractWidget::getX)).toList();
	}

	private static boolean taken(Screen screen, int x, int y) {
		return screen.children().stream().anyMatch(c -> c instanceof AbstractWidget w
				&& w.getX() < x + SIZE && w.getX() + w.getWidth() > x && w.getY() < y + SIZE && w.getY() + w.getHeight() > y);
	}
}
