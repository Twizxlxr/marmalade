package com.nevin.marmalade.mixin;

import com.nevin.marmalade.config.ConfigManager;
import com.nevin.marmalade.feature.JoinButton;
import com.nevin.marmalade.gui.JoinButtonScreen;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** The title screen's Join button, for one server of your choice, and Marmalade's own button. */
@Mixin(TitleScreen.class)
public abstract class TitleScreenMixin extends Screen {
	@Unique
	private @Nullable Button marmalade$join;

	protected TitleScreenMixin(Component title) {
		super(title);
	}

	@Inject(method = "init", at = @At("TAIL"))
	private void marmalade$addJoin(CallbackInfo ci) {
		this.marmalade$join = null;
		if (!ConfigManager.get().serverList.joinButton) {
			return;
		}
		for (var child : this.children()) {
			if (child instanceof Button button && button.getMessage().getContents() instanceof TranslatableContents text && text.getKey().equals("menu.multiplayer")) {
				this.marmalade$join = this.addRenderableWidget(JoinButton.create(this, button));
				return;
			}
		}
	}

	@Inject(method = "init", at = @At("TAIL"))
	private void marmalade$addMenuButton(CallbackInfo ci) {
		if (ConfigManager.get().menus.button) {
			this.addRenderableWidget(com.nevin.marmalade.feature.MenuButton.create(this));
		}
	}

	@Inject(method = "mouseClicked", at = @At("HEAD"), cancellable = true)
	private void marmalade$changeJoin(MouseButtonEvent event, boolean doubleClick, CallbackInfoReturnable<Boolean> cir) {
		if (event.isRightMouse() && this.marmalade$join != null && this.marmalade$join.isMouseOver(event.x(), event.y())) {
			this.minecraft.gui.setScreen(new JoinButtonScreen(this));
			cir.setReturnValue(true);
		}
	}
}
