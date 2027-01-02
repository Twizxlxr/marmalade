package com.nevin.marmalade.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.blaze3d.platform.InputConstants;
import com.nevin.marmalade.feature.ExtraKeys;
import com.nevin.marmalade.gui.KeyBindsPage;
import net.minecraft.ChatFormatting;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.options.controls.KeyBindsList;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.ArrayList;
import java.util.List;

/** A row of the Key Binds list: its extra keys, left of the main key, and a "+" to add one. */
@Mixin(targets = "net.minecraft.client.gui.screens.options.controls.KeyBindsList$KeyEntry")
public abstract class KeyBindsEntryMixin implements KeyBindsPage.Row {
	@Shadow
	@Final
	private KeyMapping key;
	@Shadow
	@Final
	private Button changeButton;
	@Shadow
	@Final
	private Button resetButton;
	@Shadow
	private boolean hasCollision;

	@Unique
	private Button[] marmalade$extras;
	@Unique
	private final boolean[] marmalade$shown = new boolean[ExtraKeys.SLOTS];

	@Override
	public KeyMapping marmalade$key() {
		return this.key;
	}

	@Inject(method = "<init>", at = @At("TAIL"))
	private void marmalade$buttons(KeyBindsList list, KeyMapping mapping, Component name, CallbackInfo ci) {
		Button[] extras = new Button[ExtraKeys.SLOTS];
		for (int i = 0; i < extras.length; i++) {
			int slot = i;
			extras[i] = Button.builder(Component.literal("+"), button -> {
				KeyBindsPage.Listener page = KeyBindsPage.page();
				if (page != null) {
					page.marmalade$listen(mapping, slot);
				}
			}).bounds(0, 0, 20, 20).createNarration(text -> Component.literal("Extra key for ").append(name).append(": ").append(text.get())).build();
		}
		this.marmalade$extras = extras;
		marmalade$refreshExtras();
	}

	@Inject(method = "refreshEntry", at = @At("TAIL"))
	private void marmalade$refresh(CallbackInfo ci) {
		if (this.marmalade$extras != null) {
			marmalade$refreshExtras();
		}
	}

	@Unique
	private void marmalade$refreshExtras() {
		KeyBindsPage.Listener page = KeyBindsPage.page();
		boolean add = true;
		for (int slot = 0; slot < this.marmalade$extras.length; slot++) {
			Button button = this.marmalade$extras[slot];
			InputConstants.Key extra = ExtraKeys.get(this.key, slot);
			boolean set = extra != InputConstants.UNKNOWN;
			boolean waiting = page != null && page.marmalade$listening(this.key, slot);
			this.marmalade$shown[slot] = set || waiting || add;
			button.setWidth(set || waiting ? 58 : 20);
			this.resetButton.active |= set;
			if (waiting) {
				button.setMessage(Component.literal("> ").append(set ? extra.getDisplayName().copy().withStyle(ChatFormatting.WHITE, ChatFormatting.UNDERLINE) : Component.literal("...")).append(" <").withStyle(ChatFormatting.YELLOW));
				button.setTooltip(null);
			} else if (set) {
				String others = ExtraKeys.others(this.key, extra);
				button.setMessage(others.isEmpty() ? extra.getDisplayName() : extra.getDisplayName().copy().withStyle(ChatFormatting.YELLOW));
				button.setTooltip(Tooltip.create(Component.literal(others.isEmpty() ? "Extra key. Click to change it, Esc removes it." : "Extra key, also used for:\n" + others)));
			} else {
				button.setMessage(Component.literal("+"));
				button.setTooltip(Tooltip.create(Component.literal("Add another key for this")));
			}
			// one "+" at a time, for the first free spot
			add &= set || waiting;
		}
		if (!this.hasCollision && !this.key.isUnbound()) {
			String others = ExtraKeys.extraOthers(this.key, InputConstants.getKey(this.key.saveString()));
			if (!others.isEmpty()) {
				this.hasCollision = true;
				this.changeButton.setTooltip(Tooltip.create(Component.literal("Also an extra key for:\n" + others)));
			}
		}
	}

	@Inject(method = "extractContent", at = @At("TAIL"))
	private void marmalade$drawExtras(GuiGraphicsExtractor g, boolean hovered, CallbackInfo ci) {
		int x = this.changeButton.getX() - (this.hasCollision ? 9 : 4);
		for (int slot = 0; slot < this.marmalade$extras.length; slot++) {
			if (this.marmalade$shown[slot]) {
				Button button = this.marmalade$extras[slot];
				x -= button.getWidth();
				button.setPosition(x, this.changeButton.getY());
				button.extractRenderState(g);
				x -= 3;
			}
		}
	}

	/** A long name stops before the extra keys. */
	@WrapOperation(method = "extractContent", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/GuiGraphicsExtractor;text(Lnet/minecraft/client/gui/Font;Lnet/minecraft/network/chat/Component;III)V"))
	private void marmalade$shortName(GuiGraphicsExtractor g, Font font, Component name, int x, int y, int color, Operation<Void> original) {
		int room = this.changeButton.getX() - 14 - x;
		for (int slot = 0; slot < this.marmalade$extras.length; slot++) {
			room -= this.marmalade$shown[slot] ? this.marmalade$extras[slot].getWidth() + 3 : 0;
		}
		if (font.width(name) > room) {
			name = Component.literal(font.plainSubstrByWidth(name.getString(), room - font.width("...")) + "...");
		}
		original.call(g, font, name, x, y, color);
	}

	@Unique
	private <T> List<T> marmalade$withExtras(List<T> buttons) {
		List<T> all = new ArrayList<>(buttons);
		for (int slot = this.marmalade$extras.length - 1; slot >= 0; slot--) {
			if (this.marmalade$shown[slot]) {
				@SuppressWarnings("unchecked")
				T button = (T) this.marmalade$extras[slot];
				all.add(0, button);
			}
		}
		return java.util.Collections.unmodifiableList(all);
	}

	@ModifyReturnValue(method = "children", at = @At("RETURN"))
	private List<?> marmalade$children(List<?> buttons) {
		return marmalade$withExtras(buttons);
	}

	@ModifyReturnValue(method = "narratables", at = @At("RETURN"))
	private List<?> marmalade$narratables(List<?> buttons) {
		return marmalade$withExtras(buttons);
	}

	/** The row's Reset also takes away its extra keys. */
	@Inject(method = "lambda$new$2", at = @At("HEAD"))
	private static void marmalade$reset(KeyMapping mapping, KeyBindsList list, Button button, CallbackInfo ci) {
		for (int slot = ExtraKeys.SLOTS - 1; slot >= 0; slot--) {
			if (ExtraKeys.get(mapping, slot) != InputConstants.UNKNOWN) {
				ExtraKeys.set(mapping, slot, InputConstants.UNKNOWN);
			}
		}
	}
}
