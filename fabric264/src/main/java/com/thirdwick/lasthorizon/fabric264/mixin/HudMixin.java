package com.thirdwick.lasthorizon.fabric264.mixin;

import com.thirdwick.lasthorizon.fabric264.LastHorizonClient;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.Hud;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Hud.class)
public abstract class HudMixin {
    @Inject(method = "extractRenderState(Lnet/minecraft/client/gui/GuiGraphicsExtractor;)V", at = @At("HEAD"), cancellable = true)
    private void lastHorizon$hideHud(GuiGraphicsExtractor graphics, CallbackInfo callback) {
        if (LastHorizonClient.shouldHideHud()) {
            callback.cancel();
        }
    }
}
