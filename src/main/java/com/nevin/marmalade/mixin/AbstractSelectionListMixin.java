package com.nevin.marmalade.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.nevin.marmalade.feature.SmoothScroll;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractSelectionList;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Smooth scrolling: rows sit on whole GUI pixels, which is several screen pixels, so the rest is added while drawing. */
@Mixin(AbstractSelectionList.class)
public abstract class AbstractSelectionListMixin {
	@WrapOperation(method = "extractWidgetRenderState", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/components/AbstractSelectionList;extractListItems(Lnet/minecraft/client/gui/GuiGraphicsExtractor;)V"))
	private void marmalade$between(AbstractSelectionList<?> list, GuiGraphicsExtractor g, Operation<Void> original) {
		float fraction = SmoothScroll.fraction(list.scrollAmount());
		if (fraction == 0) {
			original.call(list, g);
			return;
		}
		g.pose().pushMatrix();
		g.pose().translate(0, -fraction);
		original.call(list, g);
		g.pose().popMatrix();
	}
}
