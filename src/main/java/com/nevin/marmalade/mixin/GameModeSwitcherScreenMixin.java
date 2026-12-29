package com.nevin.marmalade.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.nevin.marmalade.config.ConfigManager;
import net.minecraft.client.gui.screens.debug.GameModeSwitcherScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(GameModeSwitcherScreen.class)
public abstract class GameModeSwitcherScreenMixin {
	@ModifyExpressionValue(method = "switchToHoveredGameMode(Lnet/minecraft/client/Minecraft;Lnet/minecraft/client/gui/screens/debug/GameModeSwitcherScreen$GameModeIcon;)V",
			at = @At(value = "INVOKE", target = "Lnet/minecraft/server/permissions/PermissionCheck;check(Lnet/minecraft/server/permissions/PermissionSet;)Z"))
	private static boolean marmalade$allowSwitch(boolean allowed) {
		return allowed || ConfigManager.get().misc.gameModeSwitcherWithoutOp;
	}
}
