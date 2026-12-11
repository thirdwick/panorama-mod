package com.thirdwick.lasthorizon.fabric263.mixin;

import com.thirdwick.lasthorizon.fabric263.LastHorizonClient;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.state.level.PlayerRenderState;
import com.mojang.renderpearl.api.textures.GpuTextureView;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(GameRenderer.class)
public abstract class GameRendererMixin {
    @Inject(method = "renderLevel()V", at = @At("TAIL"))
    private void lastHorizon$captureFace(CallbackInfo callback) {
        LastHorizonClient.captureRenderedFace();
    }

    @Inject(method = "renderItemInHand(Lnet/minecraft/client/renderer/state/level/CameraRenderState;Lnet/minecraft/client/renderer/state/level/PlayerRenderState;Lcom/mojang/renderpearl/api/textures/GpuTextureView;)V", at = @At("HEAD"), cancellable = true)
    private void lastHorizon$hideHand(CameraRenderState camera, PlayerRenderState player, GpuTextureView textureView,
            CallbackInfo callback) {
        if (LastHorizonClient.shouldHideHand()) {
            callback.cancel();
        }
    }
}
