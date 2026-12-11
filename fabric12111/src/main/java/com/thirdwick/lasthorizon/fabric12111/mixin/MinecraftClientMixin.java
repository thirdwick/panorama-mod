package com.thirdwick.lasthorizon.fabric12111.mixin;

import com.thirdwick.lasthorizon.fabric12111.LastHorizonClient;
import net.minecraft.client.MinecraftClient;
import net.minecraft.text.Text;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(MinecraftClient.class)
public abstract class MinecraftClientMixin {
    @Inject(method = "disconnect(Lnet/minecraft/text/Text;)V", at = @At("HEAD"), cancellable = true)
    private void lastHorizon$captureBeforeDisconnect(Text reason, CallbackInfo callback) {
        if (LastHorizonClient.interceptDisconnect(reason)) {
            callback.cancel();
        }
    }
}
