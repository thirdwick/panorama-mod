package com.thirdwick.lasthorizon.fabric.mixin;

import com.thirdwick.lasthorizon.fabric.LastHorizonClient;
import net.minecraft.client.gui.RotatingCubeMapRenderer;
import net.minecraft.client.gui.screen.TitleScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin(TitleScreen.class)
public abstract class TitleScreenMixin {
    @Redirect(method = "render", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/RotatingCubeMapRenderer;render(FF)V"))
    private void lastHorizon$renderSavedPanorama(RotatingCubeMapRenderer renderer, float delta, float alpha) {
        if (!LastHorizonClient.renderTitleBackground()) {
            renderer.render(delta, alpha);
        }
    }
}
