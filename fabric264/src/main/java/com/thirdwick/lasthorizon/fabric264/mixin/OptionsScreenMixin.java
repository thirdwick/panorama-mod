package com.thirdwick.lasthorizon.fabric264.mixin;

import com.thirdwick.lasthorizon.fabric264.LastHorizonClient;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.options.OptionsScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(OptionsScreen.class)
public abstract class OptionsScreenMixin {
    @Inject(method = "init()V", at = @At("TAIL"))
    private void lastHorizon$addSettingsButton(CallbackInfo callback) {
        LastHorizonClient.addSettingsButton((Screen) (Object) this);
    }
}
