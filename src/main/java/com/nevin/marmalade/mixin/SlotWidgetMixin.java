package com.nevin.marmalade.mixin;

import com.nevin.marmalade.feature.SlotLock;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.inventory.SlotWidget;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Padlock in the corner of locked slots. */
@Mixin(SlotWidget.class)
public abstract class SlotWidgetMixin {
	/** While the creative inventory glides, its items are drawn in between the slots instead. */
	@com.llamalad7.mixinextras.injector.ModifyExpressionValue(method = "extractWidgetRenderState", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/inventory/Slot;getItem()Lnet/minecraft/world/item/ItemStack;"))
	private net.minecraft.world.item.ItemStack marmalade$gliding(net.minecraft.world.item.ItemStack stack) {
		return com.nevin.marmalade.feature.CreativeScroll.hides(((SlotWidget) (Object) this).slot().container) ? net.minecraft.world.item.ItemStack.EMPTY : stack;
	}

	@Inject(method = "extractWidgetRenderState", at = @At("RETURN"))
	private void marmalade$lockIcon(GuiGraphicsExtractor graphics, CallbackInfo ci) {
		SlotWidget self = (SlotWidget) (Object) this;
		if (self.slot().isActive() && SlotLock.isLocked(self.slot())) {
			SlotLock.drawIcon(graphics, self.getX() + 1, self.getY() + 1);
		}
	}
}
