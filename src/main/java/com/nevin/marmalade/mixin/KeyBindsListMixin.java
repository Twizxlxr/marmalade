package com.nevin.marmalade.mixin;

import com.nevin.marmalade.gui.KeyBindsPage;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.ContainerObjectSelectionList;
import net.minecraft.client.gui.screens.options.controls.KeyBindsList;
import net.minecraft.client.gui.screens.options.controls.KeyBindsScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.ArrayList;
import java.util.List;

/** The Key Binds list: shows only what the search box asks for, and is a little wider to fit extra keys. */
@Mixin(KeyBindsList.class)
public abstract class KeyBindsListMixin extends ContainerObjectSelectionList<KeyBindsList.Entry> implements KeyBindsPage.Filter {
	@Unique
	private List<KeyBindsList.Entry> marmalade$all = List.of();

	private KeyBindsListMixin(Minecraft minecraft, int width, int height, int y, int itemHeight) {
		super(minecraft, width, height, y, itemHeight);
	}

	@Inject(method = "<init>", at = @At("TAIL"))
	private void marmalade$remember(KeyBindsScreen screen, Minecraft mc, CallbackInfo ci) {
		this.marmalade$all = List.copyOf(this.children());
	}

	@Override
	public void marmalade$filter(String text) {
		List<KeyBindsList.Entry> shown = new ArrayList<>();
		KeyBindsList.Entry heading = null;
		for (KeyBindsList.Entry entry : this.marmalade$all) {
			if (!(entry instanceof KeyBindsPage.Row row)) {
				heading = entry;
			} else if (text.isBlank() || KeyBindsPage.matches(row.marmalade$key(), text)) {
				if (heading != null) {
					shown.add(heading);
					heading = null;
				}
				shown.add(entry);
			}
		}
		this.setFocused(null);
		this.replaceEntries(shown);
		this.setScrollAmount(0);
		// rows that were hidden missed any changes made meanwhile
		((KeyBindsList) (Object) this).refreshEntries();
	}

	@Inject(method = "getRowWidth", at = @At("RETURN"), cancellable = true)
	private void marmalade$wider(CallbackInfoReturnable<Integer> cir) {
		cir.setReturnValue(Math.max(cir.getReturnValueI(), Math.min(this.width - 60, 430)));
	}
}
