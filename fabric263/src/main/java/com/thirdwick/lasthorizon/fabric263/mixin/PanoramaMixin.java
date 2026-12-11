package com.thirdwick.lasthorizon.fabric263.mixin;

import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import com.thirdwick.lasthorizon.fabric263.LastHorizonClient;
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

    @Redirect(method = "extractRenderState(Lnet/minecraft/client/gui/GuiGraphicsExtractor;II)V", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/GuiGraphicsExtractor;blit(Lcom/mojang/renderpearl/api/pipeline/RenderPipeline;Lnet/minecraft/resources/Identifier;IIFFIIIIII)V"))
    private void lastHorizon$togglePanoramaOverlay(GuiGraphicsExtractor graphics, RenderPipeline pipeline,
            Identifier texture, int x, int y, float u, float v, int width, int height, int textureWidth,
            int textureHeight, int uWidth, int vHeight) {
        if (LastHorizonClient.hasMenuGradients()) {
            graphics.blit(pipeline, texture, x, y, u, v, width, height, textureWidth, textureHeight, uWidth, vHeight);
        }
    }
}
