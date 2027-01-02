package com.nevin.marmalade.mixin;

import com.nevin.marmalade.gui.Gliding;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractWidget;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Smooth scrolling: moves a list on just before it is drawn. */
@Mixin(AbstractWidget.class)
public abstract class AbstractWidgetMixin {
	@Inject(method = "extractRenderState", at = @At("HEAD"))
	private void marmalade$glide(GuiGraphicsExtractor g, CallbackInfo ci) {
		if (this instanceof Gliding list) {
			list.marmalade$glideFrame();
		}
	}
}
