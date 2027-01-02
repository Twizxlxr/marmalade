package com.nevin.marmalade.mixin;

import com.nevin.marmalade.feature.ItemLabels;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Labels on enchanted books and potions, wherever an item is drawn with its count. */
@Mixin(GuiGraphicsExtractor.class)
public abstract class ItemLabelMixin {
	@Inject(method = "itemDecorations(Lnet/minecraft/client/gui/Font;Lnet/minecraft/world/item/ItemStack;IILjava/lang/String;)V", at = @At("TAIL"))
	private void marmalade$label(Font font, ItemStack stack, int x, int y, String count, CallbackInfo ci) {
		ItemLabels.draw((GuiGraphicsExtractor) (Object) this, font, stack, x, y);
	}
}
