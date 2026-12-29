package com.nevin.marmalade.feature;

import java.util.List;
import net.minecraft.client.multiplayer.chat.GuiMessage;
import org.jspecify.annotations.Nullable;

/** Extra methods Marmalade adds to the chat box (see ChatComponentMixin). */
public interface ChatAccess {
	List<GuiMessage> marmalade$messages();

	/** Rebuild the visible lines, for example after the search text changed. */
	void marmalade$refresh();

	/** The message drawn at this spot on the screen, or null. */
	@Nullable GuiMessage marmalade$messageAt(double mouseX, double mouseY);

	/** How many lines are visible with the current search. */
	int marmalade$visibleLines();
}
