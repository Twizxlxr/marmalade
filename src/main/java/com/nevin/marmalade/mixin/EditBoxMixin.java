package com.nevin.marmalade.mixin;

import com.nevin.marmalade.feature.UiSounds;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.input.CharacterEvent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Menu sounds: typing in a text box. */
@Mixin(EditBox.class)
public abstract class EditBoxMixin {
	@Shadow
	public abstract String getValue();

	@Inject(method = "charTyped", at = @At("RETURN"))
	private void marmalade$typed(CharacterEvent event, CallbackInfoReturnable<Boolean> cir) {
		if (cir.getReturnValueZ()) {
			UiSounds.typed();
		}
	}

	/** Themes: Marmalade's own text boxes follow the theme. */
	@com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation(method = "extractWidgetRenderState", at = @At(value = "INVOKE",
			target = "Lnet/minecraft/client/gui/GuiGraphicsExtractor;blitSprite(Lnet/minecraft/client/gui/GuiPipeline;Lnet/minecraft/resources/Identifier;IIII)V", ordinal = 0))
	private void marmalade$field(net.minecraft.client.gui.GuiGraphicsExtractor g, net.minecraft.client.gui.GuiPipeline pipeline, net.minecraft.resources.Identifier sprite,
	                             int x, int y, int w, int h, com.llamalad7.mixinextras.injector.wrapoperation.Operation<Void> original) {
		if (!com.nevin.marmalade.gui.Ui.field(g, (EditBox) (Object) this)) {
			original.call(g, pipeline, sprite, x, y, w, h);
		}
	}

	@Inject(method = "deleteText", at = @At("HEAD"))
	private void marmalade$deleted(int amount, boolean words, CallbackInfo ci) {
		if (!this.getValue().isEmpty()) {
			UiSounds.typed();
		}
	}
}
