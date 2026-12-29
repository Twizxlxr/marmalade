package com.nevin.marmalade.mixin;

import com.nevin.marmalade.Keybinds;
import com.nevin.marmalade.feature.SlotLock;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.components.inventory.SlotWidget;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerInput;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Slot lock in every inventory screen: the lock key, and refusing actions on locked slots. */
@Mixin(AbstractContainerScreen.class)
public abstract class AbstractContainerScreenMixin extends Screen {
	@Shadow
	@Final
	protected AbstractContainerMenu menu;

	@Shadow
	protected abstract @Nullable SlotWidget getHoveredSlot();

	@Shadow
	protected int leftPos;

	@Shadow
	@Final
	protected int imageWidth;

	@org.spongepowered.asm.mixin.Unique
	private net.minecraft.client.gui.components.EditBox marmalade$search;

	protected AbstractContainerScreenMixin(Component title) {
		super(title);
	}

	/** Recipe viewer: the item list's search box. */
	/** Chest memory: note which block this screen belongs to, and store its contents when it closes. */
	@Inject(method = "init", at = @At("TAIL"))
	private void marmalade$chestOpened(CallbackInfo ci) {
		com.nevin.marmalade.feature.ChestMemory.onScreenOpened();
	}

	@Inject(method = "removed", at = @At("HEAD"))
	private void marmalade$chestClosed(CallbackInfo ci) {
		com.nevin.marmalade.feature.ChestMemory.onScreenClosed(this.menu);
	}

	@Inject(method = "init", at = @At("TAIL"))
	private void marmalade$addSearch(CallbackInfo ci) {
		this.marmalade$search = null;
		if (com.nevin.marmalade.recipes.ItemListOverlay.active(this)) {
			this.marmalade$search = com.nevin.marmalade.recipes.ItemListOverlay.createSearchBox(this, this.leftPos, this.imageWidth);
			if (this.marmalade$search != null) {
				this.addRenderableWidget(this.marmalade$search);
			}
		}
	}

	/** Recipe viewer: draw the item list, keeping the search box lined up under it. */
	// extractContents is used by every inventory screen (recipe-book screens skip extractRenderState).
	@Inject(method = "extractContents", at = @At("TAIL"))
	private void marmalade$drawList(net.minecraft.client.gui.GuiGraphicsExtractor graphics, CallbackInfo ci) {
		if (this.marmalade$search == null || !com.nevin.marmalade.recipes.ItemListOverlay.active(this)) {
			return;
		}
		int[] area = com.nevin.marmalade.recipes.ItemListOverlay.area(this, this.leftPos, this.imageWidth);
		this.marmalade$search.setVisible(area != null);
		if (area != null) {
			this.marmalade$search.setX(area[0]);
			this.marmalade$search.setWidth(area[2] * 18);
			com.nevin.marmalade.recipes.ItemListOverlay.render(graphics, this, this.leftPos, this.imageWidth);
		}
	}

	/** Recipe viewer: clicks on the list; clicking anywhere else takes focus off the search box. */
	@Inject(method = "mouseClicked", at = @At("HEAD"), cancellable = true)
	private void marmalade$clickList(net.minecraft.client.input.MouseButtonEvent event, boolean doubleClick, CallbackInfoReturnable<Boolean> cir) {
		if (this.marmalade$search == null) {
			return;
		}
		if (!this.marmalade$search.isMouseOver(event.x(), event.y()) && this.marmalade$search.isFocused()) {
			this.marmalade$search.setFocused(false);
			this.setFocused(null);
		}
		if (com.nevin.marmalade.recipes.ItemListOverlay.click((AbstractContainerScreen<?>) (Object) this, this.leftPos, this.imageWidth,
				event.x(), event.y(), event.isLeftMouse())) {
			cir.setReturnValue(true);
		}
	}

	/** Recipe viewer: scrolling over the list turns its pages. (Inventory screens have no scroll handler of their own.) */
	@Override
	public boolean mouseScrolled(double mx, double my, double scrollX, double scrollY) {
		if (this.marmalade$search != null && com.nevin.marmalade.recipes.ItemListOverlay.scroll(this, this.leftPos, this.imageWidth, mx, my, scrollY)) {
			return true;
		}
		return super.mouseScrolled(mx, my, scrollX, scrollY);
	}

	/** Every pickup, shift-click, swap, throw, double-click and drag goes through here. */
	@Inject(method = "slotClicked", at = @At("HEAD"), cancellable = true)
	private void marmalade$lockedSlot(@Nullable SlotWidget widget, int slotId, int button, ContainerInput input, CallbackInfo ci) {
		if (SlotLock.blocks(widget == null ? null : widget.slot(), button, input, this.menu)) {
			ci.cancel();
		}
	}

	/** The lock key while hovering one of your inventory slots. */
	@Inject(method = "keyPressed", at = @At("HEAD"), cancellable = true)
	private void marmalade$lockKey(KeyEvent event, CallbackInfoReturnable<Boolean> cir) {
		if (this.isInputCaptured() || !SlotLock.enabled() || !Keybinds.SLOT_LOCK.matches(event)) {
			return;
		}
		SlotWidget hovered = this.getHoveredSlot();
		if (hovered != null && SlotLock.inventoryIndex(hovered.slot()) >= 0) {
			SlotLock.toggle(hovered.slot());
			Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1.4F, 0.5F));
			cir.setReturnValue(true);
		}
	}
}
