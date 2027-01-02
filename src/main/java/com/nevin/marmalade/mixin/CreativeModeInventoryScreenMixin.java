package com.nevin.marmalade.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.nevin.marmalade.feature.CreativeScroll;
import com.nevin.marmalade.feature.SlotLock;
import com.nevin.marmalade.feature.UiSounds;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.inventory.SlotWidget;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.item.CreativeModeTab;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** The creative inventory handles clicks and scrolling itself, so it needs its own lock check, sounds and smooth scrolling. */
@Mixin(CreativeModeInventoryScreen.class)
public abstract class CreativeModeInventoryScreenMixin extends AbstractContainerScreen<CreativeModeInventoryScreen.ItemPickerMenu> {
	@Shadow
	@Final
	private static SimpleContainer CONTAINER;
	@Shadow
	private float scrollOffs;
	@Unique
	private int marmalade$rowBefore;

	private CreativeModeInventoryScreenMixin(CreativeModeInventoryScreen.ItemPickerMenu menu, Inventory inventory, Component title) {
		super(menu, inventory, title);
	}

	@Inject(method = "slotClicked", at = @At("HEAD"), cancellable = true)
	private void marmalade$lockedSlot(@Nullable SlotWidget widget, int slotId, int button, ContainerInput input, CallbackInfo ci) {
		if (SlotLock.blocks(widget == null ? null : widget.slot(), button, input, this.menu)) {
			ci.cancel();
			return;
		}
		UiSounds.slot(widget == null ? null : widget.slot(), button, input, this.menu.getCarried());
	}

	@Unique
	private int marmalade$row() {
		return CreativeScroll.row(this.scrollOffs, this.menu.items.size());
	}

	@Inject(method = "mouseScrolled", at = @At("HEAD"))
	private void marmalade$beforeScroll(double mx, double my, double dx, double dy, CallbackInfoReturnable<Boolean> cir) {
		this.marmalade$rowBefore = marmalade$row();
	}

	@Inject(method = "mouseScrolled", at = @At("RETURN"))
	private void marmalade$afterScroll(double mx, double my, double dx, double dy, CallbackInfoReturnable<Boolean> cir) {
		CreativeScroll.scrolled(CONTAINER, this.marmalade$rowBefore, marmalade$row(), this.menu.items.size());
	}

	@Inject(method = "selectTab", at = @At("HEAD"))
	private void marmalade$otherTab(CreativeModeTab tab, CallbackInfo ci) {
		CreativeScroll.stop();
	}

	@Inject(method = "extractBackground", at = @At("HEAD"))
	private void marmalade$frame(GuiGraphicsExtractor g, CallbackInfo ci) {
		CreativeScroll.frame(marmalade$row(), this.menu.items.size());
	}

	@ModifyExpressionValue(method = "extractBackground", at = @At(value = "FIELD", target = "Lnet/minecraft/client/gui/screens/inventory/CreativeModeInventoryScreen;scrollOffs:F"))
	private float marmalade$bar(float scroll) {
		return CreativeScroll.bar(scroll, this.menu.items.size());
	}

	@Override
	protected void extractSlots(GuiGraphicsExtractor g) {
		super.extractSlots(g);
		CreativeScroll.draw(g, this.menu.items, this.leftPos + 9, this.topPos + 18);
	}
}
