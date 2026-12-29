package com.nevin.marmalade.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.nevin.marmalade.feature.CalmLoading;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.LoadingOverlay;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyConstant;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Startup and resource pack reloads: a calm dark screen with a thin bar instead of the Mojang logo. */
@Mixin(LoadingOverlay.class)
public abstract class LoadingOverlayMixin {
	private static final Component RELOADING = Component.literal("Reloading resources");

	@Shadow
	@Final
	private Minecraft minecraft;
	@Shadow
	@Final
	private boolean fadeIn;
	@Shadow
	private float currentProgress;

	@Shadow
	private float fadeOutAnim() {
		throw new AssertionError();
	}

	@Shadow
	private float fadeInAnim() {
		throw new AssertionError();
	}

	/**
	 * The game keeps this screen up for two seconds after everything has loaded, just to fade it out. The calm
	 * screen fades in a third of a second instead, so you're in the menu (or back in the game) sooner.
	 */
	@ModifyReturnValue(method = "fadeOutAnim", at = @At("RETURN"))
	private float marmalade$quickFadeOut(float progress) {
		return progress > 0 && CalmLoading.startup() ? progress * 6 : progress;
	}

	@ModifyReturnValue(method = "fadeInAnim", at = @At("RETURN"))
	private float marmalade$quickFadeIn(float progress) {
		return progress > 0 && CalmLoading.startup() ? progress * 3 : progress;
	}

	/** Reloads (resource packs, joining a server with one) also wait at least a second before they may finish. */
	@ModifyConstant(method = "isReadyToFadeOut", constant = @Constant(longValue = 1000L))
	private long marmalade$noMinimum(long millis) {
		return CalmLoading.startup() ? 170 : millis;
	}

	@Inject(method = "extractRenderState", at = @At("HEAD"), cancellable = true)
	private void marmalade$calmLoading(GuiGraphicsExtractor graphics, CallbackInfo ci) {
		if (!CalmLoading.startup()) {
			return;
		}
		ci.cancel();
		float fadeOut = this.fadeOutAnim();
		float fadeInProgress = this.fadeInAnim();
		Screen screen = this.minecraft.gui.screen();
		float backgroundAlpha;
		float contentAlpha;
		if (fadeOut >= 1.0F) {
			// Finished: show what's underneath and fade the background away.
			if (screen != null) {
				graphics.extractWithoutMouse(() -> screen.extractRenderStateWithTooltipAndSubtitles(graphics));
			}
			graphics.nextStratum();
			backgroundAlpha = 1.0F - Math.clamp(fadeOut - 1.0F, 0.0F, 1.0F);
			contentAlpha = 0;
		} else if (this.fadeIn) {
			// A reload while playing or in a menu: fade in over the current screen.
			if (screen != null && fadeInProgress < 1.0F) {
				screen.extractRenderStateWithTooltipAndSubtitles(graphics);
			}
			graphics.nextStratum();
			backgroundAlpha = Math.clamp(fadeInProgress, 0.15F, 1.0F);
			contentAlpha = Math.clamp(fadeInProgress, 0.0F, 1.0F);
		} else {
			backgroundAlpha = 1.0F;
			contentAlpha = 1.0F;
		}
		if (fadeOut >= 0 && fadeOut < 1.0F) {
			contentAlpha *= 1.0F - fadeOut;
		}
		CalmLoading.Theme theme = this.fadeIn ? CalmLoading.Theme.RELOAD : CalmLoading.Theme.STARTUP;
		CalmLoading.background(graphics, backgroundAlpha, theme);
		if (contentAlpha > 0.02F) {
			// Fonts aren't ready during the first load, so text only shows on reloads.
			CalmLoading.status(graphics, theme, this.fadeIn ? RELOADING : null, this.currentProgress, contentAlpha);
		}
	}
}
