package com.nevin.marmalade.mixin;

import com.nevin.marmalade.gui.SettingsScreen;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.options.OptionsScreen;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Adds a small "Marmalade..." button to the top-right corner of the Options screen. */
@Mixin(OptionsScreen.class)
public abstract class OptionsScreenMixin extends Screen {
	@Unique
	private Button marmalade$button;

	protected OptionsScreenMixin(Component title) {
		super(title);
	}

	@Inject(method = "init", at = @At("TAIL"))
	private void marmalade$addButton(CallbackInfo ci) {
		Screen self = this;
		this.marmalade$button = this.addRenderableWidget(Button.builder(Component.translatable("marmalade.options_button"),
				b -> this.minecraft.gui.setScreen(new SettingsScreen(self))).bounds(this.width - 86, 6, 80, 20).build());
	}

	@Inject(method = "repositionElements", at = @At("TAIL"))
	private void marmalade$moveButton(CallbackInfo ci) {
		if (this.marmalade$button != null) {
			this.marmalade$button.setPosition(this.width - 86, 6);
		}
	}
}
