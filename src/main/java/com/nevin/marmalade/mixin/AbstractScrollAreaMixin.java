package com.nevin.marmalade.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.nevin.marmalade.feature.SmoothScroll;
import net.minecraft.client.gui.components.AbstractScrollArea;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

/** Smooth scrolling in every list: the wheel sets where to go, and each frame moves a little closer. */
@Mixin(AbstractScrollArea.class)
public abstract class AbstractScrollAreaMixin implements com.nevin.marmalade.gui.Gliding {
	@Shadow
	public abstract double scrollAmount();

	@Shadow
	public abstract void setScrollAmount(double amount);

	@Shadow
	public abstract int maxScrollAmount();

	@Unique
	private final SmoothScroll.Glide marmalade$glide = new SmoothScroll.Glide();

	@WrapOperation(method = "mouseScrolled", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/components/AbstractScrollArea;setScrollAmount(D)V"))
	private void marmalade$wheel(AbstractScrollArea area, double amount, Operation<Void> original) {
		if (SmoothScroll.on()) {
			this.marmalade$glide.by(this.scrollAmount(), amount - this.scrollAmount(), this.maxScrollAmount());
		} else {
			original.call(area, amount);
		}
	}

	@Override
	public void marmalade$glideFrame() {
		if (this.marmalade$glide.active()) {
			double now = this.scrollAmount();
			double next = this.marmalade$glide.frame(now);
			if (next != now) {
				this.setScrollAmount(next);
			}
		}
	}
}
