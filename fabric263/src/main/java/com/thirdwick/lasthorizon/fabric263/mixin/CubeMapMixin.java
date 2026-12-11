package com.thirdwick.lasthorizon.fabric263.mixin;

import com.thirdwick.lasthorizon.fabric263.LastHorizonClient;
import net.minecraft.client.renderer.CubeMap;
import org.joml.Matrix4f;
import org.joml.Matrix4fStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.ModifyConstant;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin(CubeMap.class)
public abstract class CubeMapMixin {
    @ModifyConstant(method = "render(FF)V", constant = @Constant(floatValue = 85.0F))
    private float lastHorizon$setPanoramaFieldOfView(float original) {
        return LastHorizonClient.getFieldOfView();
    }

    @Redirect(method = "render(FF)V", at = @At(value = "INVOKE", target = "Lorg/joml/Matrix4fStack;rotationX(F)Lorg/joml/Matrix4f;"))
    private Matrix4f lastHorizon$alignCapturedPanorama(Matrix4fStack stack, float angle) {
        return LastHorizonClient.isCustomPanoramaLoaded() ? stack.rotationY((float) Math.PI) : stack.rotationX(angle);
    }
}
