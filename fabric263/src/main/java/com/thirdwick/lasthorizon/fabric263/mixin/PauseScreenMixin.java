package com.thirdwick.lasthorizon.fabric263.mixin;

import com.thirdwick.lasthorizon.fabric263.LastHorizonClient;
import net.minecraft.client.gui.screens.PauseScreen;
import net.minecraft.client.gui.screens.Screen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(PauseScreen.class)
public abstract class PauseScreenMixin {
    @Inject(method = "init()V", at = @At("TAIL"))
    private void lastHorizon$addSettingsButton(CallbackInfo callback) {
        LastHorizonClient.addSettingsButton((Screen) (Object) this);
    }
}
