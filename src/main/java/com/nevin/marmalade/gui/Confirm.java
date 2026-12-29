package com.nevin.marmalade.gui;

import org.jspecify.annotations.Nullable;

/** Buttons that wipe something ask "Really?" for three seconds and only act on a second click. */
final class Confirm {
	static final String LABEL = "Really?";
	private static final long ASK_MS = 3000;
	/** A second click this soon is an accidental double click. */
	static final long TOO_SOON_MS = 350;

	private @Nullable Object asking;
	private long askedAt;

	/** Is the button for this thing asking right now? */
	boolean asking(Object what) {
		return asking == what && System.currentTimeMillis() - askedAt < ASK_MS;
	}

	/** Call on each click; true when it's confirmed and should happen. */
	boolean click(Object what) {
		if (!asking(what)) {
			asking = what;
			askedAt = System.currentTimeMillis();
			return false;
		}
		if (System.currentTimeMillis() - askedAt < TOO_SOON_MS) {
			return false;
		}
		asking = null;
		return true;
	}
}
