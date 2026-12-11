package com.thirdwick.lasthorizon.fabric12111.mixin;

import com.thirdwick.lasthorizon.fabric12111.LastHorizonClient;
import net.minecraft.client.render.Camera;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

@Mixin(Camera.class)
public abstract class CameraMixin {
    @ModifyVariable(method = "setRotation", at = @At("HEAD"), argsOnly = true, ordinal = 0)
    private float lastHorizon$overrideYaw(float yaw) {
        return LastHorizonClient.isCapturing() ? LastHorizonClient.getCaptureYaw() : yaw;
    }

    @ModifyVariable(method = "setRotation", at = @At("HEAD"), argsOnly = true, ordinal = 1)
    private float lastHorizon$overridePitch(float pitch) {
        return LastHorizonClient.isCapturing() ? LastHorizonClient.getCapturePitch() : pitch;
    }
}
