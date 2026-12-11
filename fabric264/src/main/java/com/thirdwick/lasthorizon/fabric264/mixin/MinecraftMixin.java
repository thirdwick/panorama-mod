package com.thirdwick.lasthorizon.fabric264.mixin;

import com.mojang.renderpearl.api.commands.CommandEncoder;
import com.mojang.renderpearl.api.device.GpuSurface;
import com.mojang.renderpearl.api.textures.GpuTextureView;
import com.thirdwick.lasthorizon.fabric264.LastHorizonClient;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Minecraft.class)
public abstract class MinecraftMixin {
    @Inject(method = "disconnectFromWorld(Lnet/minecraft/network/chat/Component;)V", at = @At("HEAD"), cancellable = true)
    private void lastHorizon$interceptDisconnect(Component reason, CallbackInfo callback) {
        if (LastHorizonClient.interceptDisconnect(reason)) {
            callback.cancel();
        }
    }

    @Redirect(method = "renderFrame(Z)V", at = @At(value = "INVOKE", target = "Lcom/mojang/renderpearl/api/device/GpuSurface;blitFromTexture(Lcom/mojang/renderpearl/api/commands/CommandEncoder;Lcom/mojang/renderpearl/api/textures/GpuTextureView;)V"))
    private void lastHorizon$freezePresentedFrame(GpuSurface surface, CommandEncoder encoder,
            GpuTextureView currentFrame) {
        GpuTextureView frozenFrame = LastHorizonClient.shouldFreezeDisplayedFrame()
                ? LastHorizonClient.getFrozenFrameTextureView()
                : null;
        surface.blitFromTexture(encoder, frozenFrame == null ? currentFrame : frozenFrame);
    }
}
