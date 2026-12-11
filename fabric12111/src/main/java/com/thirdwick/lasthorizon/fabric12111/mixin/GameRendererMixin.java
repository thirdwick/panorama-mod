package com.thirdwick.lasthorizon.fabric12111.mixin;

import com.thirdwick.lasthorizon.fabric12111.LastHorizonClient;
import net.minecraft.client.render.Camera;
import net.minecraft.client.render.GameRenderer;
import net.minecraft.client.render.RenderTickCounter;
import org.joml.Matrix4f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(GameRenderer.class)
public abstract class GameRendererMixin {
    @Inject(method = "render", at = @At("TAIL"))
    private void lastHorizon$captureAutomaticPanorama(RenderTickCounter tickCounter, boolean tick,
            CallbackInfo callback) {
        LastHorizonClient.captureRenderedFace();
    }

    @Inject(method = "getFov", at = @At("RETURN"), cancellable = true)
    private void lastHorizon$usePanoramaFov(Camera camera, float tickDelta, boolean changingFov,
            CallbackInfoReturnable<Float> callback) {
        if (LastHorizonClient.isCapturing()) {
            callback.setReturnValue(90.0F);
        }
    }

    @Inject(method = "renderHand", at = @At("HEAD"), cancellable = true)
    private void lastHorizon$hidePlayerHand(float tickDelta, boolean renderWorld, Matrix4f matrix,
            CallbackInfo callback) {
        if (LastHorizonClient.isCapturing()) {
            callback.cancel();
        }
    }
}
