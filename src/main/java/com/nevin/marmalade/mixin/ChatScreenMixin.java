package com.nevin.marmalade.mixin;

import com.mojang.blaze3d.platform.InputConstants;
import com.nevin.marmalade.config.ConfigManager;
import com.nevin.marmalade.config.ModConfig;
import com.nevin.marmalade.feature.ChatAccess;
import com.nevin.marmalade.feature.ChatTweaks;
import com.nevin.marmalade.gui.TextFormatterScreen;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.multiplayer.chat.GuiMessage;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Chat screen: Find and Aa buttons, the search box (Ctrl+F) and right-click to copy a message. */
@Mixin(ChatScreen.class)
public abstract class ChatScreenMixin extends Screen {
	@Unique
	private static final int BUTTON_H = 12;
	@Unique
	private EditBox marmalade$search;
	@Unique
	private boolean marmalade$searchOpen;
	@Unique
	private String marmalade$note = "";
	@Unique
	private long marmalade$noteAt;

	protected ChatScreenMixin(Component title) {
		super(title);
	}

	@Unique
	private static ModConfig.ChatSettings marmalade$config() {
		return ConfigManager.get().chat;
	}

	@Unique
	private int marmalade$buttonsY() {
		return this.height - 28;
	}

	/** Left edge of the Find button and of the Aa button (or -1 when hidden). */
	@Unique
	private int[] marmalade$buttonX() {
		int x = this.width - 2;
		int aa = -1;
		int find = -1;
		if (marmalade$config().formatterButton) {
			x -= 20;
			aa = x;
			x -= 3;
		}
		if (marmalade$config().search) {
			x -= 28;
			find = x;
		}
		return new int[] {find, aa};
	}

	@Inject(method = "init", at = @At("TAIL"))
	private void marmalade$addSearch(CallbackInfo ci) {
		// bottom left, just above the input: clear of the hotbar at any window size
		this.marmalade$search = new EditBox(this.font, 6, this.marmalade$buttonsY() + 1, 140, 10, Component.literal("Search chat"));
		this.marmalade$search.setMaxLength(60);
		this.marmalade$search.setHint(Component.literal("Search chat...").withColor(0xFF777777));
		this.marmalade$search.setValue(ChatTweaks.query());
		this.marmalade$search.setResponder(ChatTweaks::setQuery);
		this.marmalade$search.setVisible(this.marmalade$searchOpen);
		this.addRenderableWidget(this.marmalade$search);
	}

	@Unique
	private void marmalade$toggleSearch() {
		this.marmalade$searchOpen = !this.marmalade$searchOpen;
		this.marmalade$search.setVisible(this.marmalade$searchOpen);
		if (this.marmalade$searchOpen) {
			this.setFocused(this.marmalade$search);
		} else {
			this.marmalade$search.setValue("");
			ChatTweaks.setQuery("");
			this.setFocused(((ChatScreenAccessor) this).marmalade$input());
		}
	}

	@Inject(method = "extractRenderState", at = @At("TAIL"))
	private void marmalade$drawButtons(GuiGraphicsExtractor g, CallbackInfo ci) {
		int[] buttons = this.marmalade$buttonX();
		int y = this.marmalade$buttonsY();
		int mx = g.mouseX();
		int my = g.mouseY();
		if (buttons[0] >= 0) {
			this.marmalade$button(g, buttons[0], y, 28, "Find", this.marmalade$searchOpen, mx, my);
			if (this.marmalade$searchOpen) {
				g.fill(this.marmalade$search.getX() - 3, y, this.marmalade$search.getX() + this.marmalade$search.getWidth() + 2, y + BUTTON_H, 0xC0101216);
				if (!ChatTweaks.query().isEmpty() && this.minecraft.gui.hud.getChat() instanceof ChatAccess chat) {
					String found = chat.marmalade$visibleLines() == 0 ? "No results" : "";
					if (!found.isEmpty()) {
						g.text(this.font, Component.literal(found), this.marmalade$search.getX() + this.marmalade$search.getWidth() + 6, y + 2, 0xFFFF7777);
					}
				}
			}
		}
		if (buttons[1] >= 0) {
			this.marmalade$button(g, buttons[1], y, 20, "Aa", false, mx, my);
			if (mx >= buttons[1] && mx < buttons[1] + 20 && my >= y && my < y + BUTTON_H) {
				g.setTooltipForNextFrame(Component.literal("Text formatter: colours, gradients and symbols"), mx, my);
			}
		}
		if (!this.marmalade$note.isEmpty() && System.currentTimeMillis() - this.marmalade$noteAt < 1500) {
			g.text(this.font, Component.literal(this.marmalade$note), this.marmalade$searchOpen ? 160 : 4, y + 2, 0xFF7FD8A8);
		}
	}

	@Unique
	private void marmalade$button(GuiGraphicsExtractor g, int x, int y, int w, String label, boolean on, int mx, int my) {
		boolean hover = mx >= x && mx < x + w && my >= y && my < y + BUTTON_H;
		com.nevin.marmalade.gui.Ui.button(g, x, y, w, BUTTON_H, hover, on, true, false, on ? 0xE03D5A80 : hover ? 0xE02A2E37 : 0xC0101216);
		com.nevin.marmalade.gui.Ui.label(g, this.font, Component.literal(label), x + w / 2, y + 2, 0xFFE0E3EA);
	}

	@Inject(method = "mouseClicked", at = @At("HEAD"), cancellable = true)
	private void marmalade$clicks(MouseButtonEvent event, boolean doubleClick, CallbackInfoReturnable<Boolean> cir) {
		double mx = event.x();
		double my = event.y();
		int[] buttons = this.marmalade$buttonX();
		int y = this.marmalade$buttonsY();
		if (event.isLeftMouse() && my >= y && my < y + BUTTON_H) {
			if (buttons[0] >= 0 && mx >= buttons[0] && mx < buttons[0] + 28) {
				this.marmalade$click();
				this.marmalade$toggleSearch();
				cir.setReturnValue(true);
				return;
			}
			if (buttons[1] >= 0 && mx >= buttons[1] && mx < buttons[1] + 20) {
				this.marmalade$click();
				this.minecraft.gui.setScreen(new TextFormatterScreen((Screen) (Object) this));
				cir.setReturnValue(true);
				return;
			}
		}
		if (event.isRightMouse() && marmalade$config().copyOnRightClick && this.minecraft.gui.hud.getChat() instanceof ChatAccess chat) {
			GuiMessage message = chat.marmalade$messageAt(mx, my);
			if (message != null) {
				this.minecraft.keyboardHandler.setClipboard(ChatTweaks.original(message).getString());
				this.marmalade$note = "Message copied";
				this.marmalade$noteAt = System.currentTimeMillis();
				this.marmalade$click();
				cir.setReturnValue(true);
			}
		}
	}

	@Inject(method = "keyPressed", at = @At("HEAD"), cancellable = true)
	private void marmalade$keys(KeyEvent event, CallbackInfoReturnable<Boolean> cir) {
		if (marmalade$config().search && event.key() == InputConstants.KEY_F && event.hasControlDown()) {
			this.marmalade$toggleSearch();
			cir.setReturnValue(true);
			return;
		}
		if (this.marmalade$searchOpen && this.getFocused() == this.marmalade$search) {
			if (event.key() == InputConstants.KEY_ESCAPE) {
				this.marmalade$toggleSearch();
			} else if (event.key() != InputConstants.KEY_RETURN && event.key() != InputConstants.KEY_NUMPADENTER) {
				this.marmalade$search.keyPressed(event);
			}
			cir.setReturnValue(true);
		}
	}

	/** Searching ends when chat closes. */
	@Inject(method = "removed", at = @At("HEAD"))
	private void marmalade$endSearch(CallbackInfo ci) {
		if (!(this.minecraft.gui.screen() instanceof TextFormatterScreen)) {
			ChatTweaks.setQuery("");
			this.marmalade$searchOpen = false;
		}
	}

	@Unique
	private void marmalade$click() {
		this.minecraft.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK));
	}

	/** For the test run. */
	@Unique
	public void marmalade$openSearch(String text) {
		if (!this.marmalade$searchOpen) {
			this.marmalade$toggleSearch();
		}
		this.marmalade$search.setValue(text);
	}
}
