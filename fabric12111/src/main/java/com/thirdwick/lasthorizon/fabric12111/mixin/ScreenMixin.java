package com.thirdwick.lasthorizon.fabric12111.mixin;

import com.thirdwick.lasthorizon.fabric12111.LastHorizonClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gl.RenderPipelines;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.screen.TitleScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Screen.class)
public abstract class ScreenMixin {
    @Inject(method = "renderPanoramaBackground", at = @At("HEAD"), cancellable = true)
    private void lastHorizon$renderSavedPanorama(DrawContext context, float delta, CallbackInfo callback) {
        if ((Object) this instanceof TitleScreen && LastHorizonClient.hasPanorama()) {
            Screen screen = (Screen) (Object) this;
            int panoramaWidth = LastHorizonClient.getPanoramaWidth();
            int panoramaHeight = LastHorizonClient.getPanoramaHeight();
            int sourceX = 0;
            int sourceY = 0;
            int sourceWidth = panoramaWidth;
            int sourceHeight = panoramaHeight;
            float screenAspect = (float) screen.width / screen.height;
            float panoramaAspect = (float) panoramaWidth / panoramaHeight;
            if (panoramaAspect > screenAspect) {
                sourceWidth = Math.round(panoramaHeight * screenAspect);
                sourceX = (panoramaWidth - sourceWidth) / 2;
            } else {
                sourceHeight = Math.round(panoramaWidth / screenAspect);
                sourceY = (panoramaHeight - sourceHeight) / 2;
            }
            context.drawTexture(RenderPipelines.GUI_TEXTURED, LastHorizonClient.PANORAMA_TEXTURE, 0, 0, 0.0F, 0.0F,
                    screen.width, screen.height, sourceWidth, sourceHeight, panoramaWidth, panoramaHeight, 0xFFFFFFFF);
            context.fill(0, 0, screen.width, screen.height, 0x64000000);
            callback.cancel();
        }
    }
}
