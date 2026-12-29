package com.nevin.marmalade.mixin;

import com.nevin.marmalade.feature.Place;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.ConnectScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.multiplayer.TransferState;
import net.minecraft.client.multiplayer.resolver.ServerAddress;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Notes which address you're connecting to, so each server behind one address gets its own map. */
@Mixin(ConnectScreen.class)
public abstract class ServerHandoverMixin {
	@Inject(method = "startConnecting", at = @At("HEAD"))
	private static void marmalade$noteAddress(Screen parent, Minecraft mc, ServerAddress address, ServerData server, boolean quickPlay, @Nullable TransferState transfer, CallbackInfo ci) {
		Place.connecting(address, server);
	}
}
