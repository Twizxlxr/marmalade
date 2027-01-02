package com.nevin.marmalade.mixin;

import com.nevin.marmalade.config.ConfigManager;
import com.nevin.marmalade.feature.MenuButton;
import net.minecraft.client.gui.screens.PauseScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Marmalade's button on the Escape screen. */
@Mixin(PauseScreen.class)
public abstract class PauseScreenMixin extends Screen {
	protected PauseScreenMixin(Component title) {
		super(title);
	}

	@Shadow
	public abstract boolean showsPauseMenu();

	@Inject(method = "init", at = @At("TAIL"))
	private void marmalade$addMenuButton(CallbackInfo ci) {
		if (this.showsPauseMenu() && ConfigManager.get().menus.button) {
			this.addRenderableWidget(MenuButton.create(this));
		}
	}
}
