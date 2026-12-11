package com.thirdwick.lasthorizon.fabric264.mixin;

import net.minecraft.client.gui.GuiPipeline;
import com.thirdwick.lasthorizon.fabric264.LastHorizonClient;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.Panorama;
import net.minecraft.resources.Identifier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyConstant;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.Constant;

@Mixin(Panorama.class)
public abstract class PanoramaMixin {
    @ModifyConstant(method = "extractRenderState(Lnet/minecraft/client/gui/GuiGraphicsExtractor;II)V", constant = @Constant(floatValue = 0.1F))
    private float lastHorizon$setRotationSpeed(float original) {
        return LastHorizonClient.getRotationSpeed();
    }

    @Redirect(method = "extractRenderState(Lnet/minecraft/client/gui/GuiGraphicsExtractor;II)V", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/GuiGraphicsExtractor;blit(Lnet/minecraft/client/gui/GuiPipeline;Lnet/minecraft/resources/Identifier;IIFFIIIIII)V"))
    private void lastHorizon$togglePanoramaOverlay(GuiGraphicsExtractor graphics, GuiPipeline pipeline,
            Identifier texture, int x, int y, float u, float v, int width, int height, int textureWidth,
            int textureHeight, int uWidth, int vHeight) {
        if (LastHorizonClient.hasMenuGradients()) {
            graphics.blit(pipeline, texture, x, y, u, v, width, height, textureWidth, textureHeight, uWidth, vHeight);
        }
    }
}
