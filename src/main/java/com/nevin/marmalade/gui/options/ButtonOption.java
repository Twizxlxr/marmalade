package com.nevin.marmalade.gui.options;

/** A row that runs an action when clicked, such as opening the controls screen. */
public class ButtonOption extends Option<Void> {
	public final String buttonText;
	public final Runnable action;
	/** Asks "Really?" first, for buttons that wipe something. */
	public boolean confirm;

	public ButtonOption(String name, String description, String buttonText, Runnable action) {
		super(name, description, c -> null, (c, v) -> {
		});
		this.buttonText = buttonText;
		this.action = action;
	}

	/** Makes the button ask before it acts. */
	public ButtonOption confirmed() {
		confirm = true;
		return this;
	}

	@Override
	public String valueText(com.nevin.marmalade.config.ModConfig c) {
		return buttonText;
	}
}
