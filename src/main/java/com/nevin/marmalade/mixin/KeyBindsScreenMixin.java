package com.nevin.marmalade.mixin;

import com.mojang.blaze3d.platform.InputConstants;
import com.nevin.marmalade.feature.ExtraKeys;
import com.nevin.marmalade.gui.KeyBindsPage;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Options;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.StringWidget;
import net.minecraft.client.gui.layouts.LinearLayout;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.options.OptionsSubScreen;
import net.minecraft.client.gui.screens.options.controls.KeyBindsList;
import net.minecraft.client.gui.screens.options.controls.KeyBindsScreen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Util;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** The Key Binds page: a search box under the title, and setting the extra keys of an action. */
@Mixin(KeyBindsScreen.class)
public abstract class KeyBindsScreenMixin extends OptionsSubScreen implements KeyBindsPage.Listener {
	@Shadow
	public @Nullable KeyMapping selectedKey;
	@Shadow
	public long lastKeySelection;
	@Shadow
	private KeyBindsList keyBindsList;
	@Shadow
	private Button resetButton;

	@Unique
	private static final Component MARMALADE$HINT = Component.literal("Search actions or keys...").withStyle(EditBox.SEARCH_HINT_STYLE);
	@Unique
	private @Nullable EditBox marmalade$box;
	@Unique
	private @Nullable KeyMapping marmalade$waiting;
	@Unique
	private int marmalade$slot;

	private KeyBindsScreenMixin(Screen lastScreen, Options options, Component title) {
		super(lastScreen, options, title);
	}

	@Override
	protected void addTitle() {
		this.layout.setHeaderHeight(50);
		LinearLayout header = this.layout.addToHeader(LinearLayout.vertical().spacing(6));
		header.defaultCellSetting().alignHorizontallyCenter();
		header.addChild(new StringWidget(this.title, this.font));
		EditBox box = new EditBox(this.font, 200, 18, Component.literal("Search key binds"));
		box.setHint(MARMALADE$HINT);
		if (this.marmalade$box != null) {
			box.setValue(this.marmalade$box.getValue());
		}
		box.setResponder(text -> {
			if (this.keyBindsList instanceof KeyBindsPage.Filter filter) {
				filter.marmalade$filter(text);
			}
		});
		this.marmalade$box = header.addChild(box);
	}

	@Inject(method = "addContents", at = @At("TAIL"))
	private void marmalade$keepSearch(CallbackInfo ci) {
		if (this.marmalade$box != null && !this.marmalade$box.getValue().isBlank() && this.keyBindsList instanceof KeyBindsPage.Filter filter) {
			filter.marmalade$filter(this.marmalade$box.getValue());
		}
	}

	@Override
	protected void setInitialFocus() {
		if (this.marmalade$box != null) {
			this.setInitialFocus(this.marmalade$box);
		} else {
			super.setInitialFocus();
		}
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor g) {
		super.extractRenderState(g);
		// Minecraft hides the hint while the box is ready to type in, which it is from the start
		if (this.marmalade$box != null && this.marmalade$box.isFocused() && this.marmalade$box.getValue().isEmpty()) {
			g.text(this.font, MARMALADE$HINT, this.marmalade$box.getX() + 12, this.marmalade$box.getY() + 5, 0xFF808080);
		}
		if (this.keyBindsList != null && this.keyBindsList.children().isEmpty()) {
			g.centeredText(this.font, Component.literal("Nothing found"), this.width / 2, this.keyBindsList.getY() + 20, 0xFFA0A0A0);
		}
	}

	@Override
	public void marmalade$search(String text) {
		if (this.marmalade$box != null) {
			this.marmalade$box.setValue(text);
		}
	}

	@Override
	public void marmalade$listen(KeyMapping mapping, int slot) {
		this.selectedKey = null;
		this.marmalade$waiting = mapping;
		this.marmalade$slot = slot;
		this.keyBindsList.refreshEntries();
	}

	@Override
	public boolean marmalade$listening(KeyMapping mapping, int slot) {
		return this.marmalade$waiting == mapping && this.marmalade$slot == slot;
	}

	@Unique
	private void marmalade$assign(InputConstants.Key key) {
		ExtraKeys.set(this.marmalade$waiting, this.marmalade$slot, key);
		this.marmalade$waiting = null;
		this.lastKeySelection = Util.getMillis();
		this.keyBindsList.resetMappingAndUpdateButtons();
	}

	@Inject(method = "mouseClicked", at = @At("HEAD"), cancellable = true)
	private void marmalade$mouse(MouseButtonEvent event, boolean doubleClick, CallbackInfoReturnable<Boolean> cir) {
		if (this.marmalade$waiting != null) {
			marmalade$assign(InputConstants.Type.MOUSE.getOrCreate(event.button()));
			cir.setReturnValue(true);
		}
	}

	@Inject(method = "keyPressed", at = @At("HEAD"), cancellable = true)
	private void marmalade$key(KeyEvent event, CallbackInfoReturnable<Boolean> cir) {
		if (this.marmalade$waiting == null) {
			return;
		}
		InputConstants.Key key = event.isEscape() ? InputConstants.UNKNOWN : InputConstants.getKey(event);
		if (event.isEscape() || !key.equals(InputConstants.UNKNOWN)) {
			marmalade$assign(key);
		}
		cir.setReturnValue(true);
	}

	@Inject(method = "updateResetAllButton", at = @At("TAIL"))
	private void marmalade$resetAllActive(CallbackInfo ci) {
		this.resetButton.active |= ExtraKeys.count() > 0;
	}

	/** "Reset Keys" goes back to how Minecraft comes, so without extra keys. */
	@Inject(method = "lambda$addFooter$0", at = @At("HEAD"))
	private void marmalade$resetAll(Button button, CallbackInfo ci) {
		ExtraKeys.clearAll();
	}
}
