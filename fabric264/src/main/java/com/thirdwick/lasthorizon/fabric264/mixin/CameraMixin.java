package com.thirdwick.lasthorizon.fabric264.mixin;

import com.thirdwick.lasthorizon.fabric264.LastHorizonClient;
import net.minecraft.client.Camera;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Camera.class)
public abstract class CameraMixin {
    @ModifyVariable(method = "setRotation(FF)V", at = @At("HEAD"), argsOnly = true, ordinal = 0)
    private float lastHorizon$setYaw(float yaw) {
        return LastHorizonClient.isCapturing() ? LastHorizonClient.getCaptureYaw() : yaw;
    }

    @ModifyVariable(method = "setRotation(FF)V", at = @At("HEAD"), argsOnly = true, ordinal = 1)
    private float lastHorizon$setPitch(float pitch) {
        return LastHorizonClient.isCapturing() ? LastHorizonClient.getCapturePitch() : pitch;
    }

    @Inject(method = "calculateFov(F)F", at = @At("RETURN"), cancellable = true)
    private void lastHorizon$setFov(float tickDelta, CallbackInfoReturnable<Float> callback) {
        if (LastHorizonClient.isCapturing()) {
            callback.setReturnValue(LastHorizonClient.getCaptureFov());
        }
    }
}
