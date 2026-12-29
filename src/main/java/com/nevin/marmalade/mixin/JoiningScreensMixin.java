package com.nevin.marmalade.mixin;

import com.nevin.marmalade.feature.CalmLoading;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.GenericMessageScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Message screens ("Saving world" and the like): the calm background. Level loading has its own hook. */
@Mixin(GenericMessageScreen.class)
public abstract class JoiningScreensMixin {
	@Inject(method = "extractBackground", at = @At("HEAD"), cancellable = true)
	private void marmalade$calmBackground(GuiGraphicsExtractor graphics, CallbackInfo ci) {
		if (CalmLoading.joining()) {
			ci.cancel();
			CalmLoading.background(graphics, 1.0F, CalmLoading.Theme.MESSAGE);
		}
	}
}
