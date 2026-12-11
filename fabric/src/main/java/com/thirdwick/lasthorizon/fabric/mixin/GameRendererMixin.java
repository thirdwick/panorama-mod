package com.thirdwick.lasthorizon.fabric.mixin;

import com.thirdwick.lasthorizon.fabric.LastHorizonClient;
import net.minecraft.client.render.Camera;
import net.minecraft.client.render.GameRenderer;
import net.minecraft.client.util.math.MatrixStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(GameRenderer.class)
public abstract class GameRendererMixin {
    @Inject(method = "render", at = @At("TAIL"))
    private void lastHorizon$captureAutomaticPanorama(float tickDelta, long startTime, boolean tick,
            CallbackInfo callback) {
        LastHorizonClient.captureRenderedFace();
    }

    @Inject(method = "getFov", at = @At("RETURN"), cancellable = true)
    private void lastHorizon$usePanoramaFov(Camera camera, float tickDelta, boolean changingFov,
            CallbackInfoReturnable<Double> callback) {
        if (LastHorizonClient.isCapturing()) {
            callback.setReturnValue(90.0);
        }
    }

    @Inject(method = "renderHand", at = @At("HEAD"), cancellable = true)
    private void lastHorizon$hidePlayerHand(MatrixStack matrices, Camera camera, float tickDelta,
            CallbackInfo callback) {
        if (LastHorizonClient.isCapturing()) {
            callback.cancel();
        }
    }
}
