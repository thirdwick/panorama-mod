package com.thirdwick.lasthorizon.fabric.mixin;

import com.thirdwick.lasthorizon.fabric.LastHorizonClient;
import net.minecraft.client.gui.screen.GameMenuScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(GameMenuScreen.class)
public abstract class GameMenuScreenMixin {
    @Inject(method = "disconnect", at = @At("HEAD"), cancellable = true)
    private void lastHorizon$captureBeforeDisconnect(CallbackInfo callback) {
        if (LastHorizonClient.interceptDisconnect((GameMenuScreen) (Object) this)) {
            callback.cancel();
        }
    }
}
