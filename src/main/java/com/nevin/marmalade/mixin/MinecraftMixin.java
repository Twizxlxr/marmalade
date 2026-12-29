package com.nevin.marmalade.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.nevin.marmalade.Marmalade;
import com.nevin.marmalade.feature.SlotLock;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ServerboundPlayerActionPacket;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Minecraft.class)
public abstract class MinecraftMixin {
	/** Save the explored map before leaving a world or closing the game. */
	@Inject(method = "disconnect(Lnet/minecraft/client/gui/screens/Screen;ZZ)V", at = @At("HEAD"))
	private void marmalade$saveMapOnLeave(CallbackInfo ci) {
		if (((Minecraft) (Object) this).isRunning()) {
			com.nevin.marmalade.feature.MapStore.saveAll(); // finishes in the background
		} else {
			com.nevin.marmalade.feature.MapStore.flush();
		}
	}

	@Inject(method = "stop", at = @At("HEAD"))
	private void marmalade$saveMapOnQuit(CallbackInfo ci) {
		com.nevin.marmalade.feature.MapStore.flush();
	}

	@Inject(method = "tick", at = @At("TAIL"))
	private void marmalade$endTick(CallbackInfo ci) {
		Marmalade.onEndTick((Minecraft) (Object) this);
	}

	/** Slot lock: F (swap hands) does not move a locked hotbar or offhand item. */
	@WrapOperation(method = "handleKeybinds", at = @At(value = "INVOKE",
			target = "Lnet/minecraft/client/multiplayer/ClientPacketListener;send(Lnet/minecraft/network/protocol/Packet;)V"))
	private void marmalade$lockedHandSwap(ClientPacketListener connection, Packet<?> packet, Operation<Void> original) {
		Minecraft mc = (Minecraft) (Object) this;
		if (packet instanceof ServerboundPlayerActionPacket action
				&& action.getAction() == ServerboundPlayerActionPacket.Action.SWAP_ITEM_WITH_OFFHAND
				&& mc.player != null && SlotLock.blocksHandSwap(mc.player)) {
			SlotLock.blockedMessage();
			return;
		}
		original.call(connection, packet);
	}
}
