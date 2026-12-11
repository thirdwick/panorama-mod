package com.thirdwick.lasthorizon.fabric263.mixin;

import com.thirdwick.lasthorizon.fabric263.LastHorizonClient;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import com.mojang.blaze3d.vertex.PoseStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(EntityRenderDispatcher.class)
public abstract class EntityRenderDispatcherMixin {
    @Inject(method = "submit(Lnet/minecraft/client/renderer/entity/state/EntityRenderState;Lnet/minecraft/client/renderer/state/level/CameraRenderState;DDDLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;)V", at = @At("HEAD"), cancellable = true)
    private void lastHorizon$hideLocalPlayer(EntityRenderState renderState, CameraRenderState camera, double x,
            double y, double z, PoseStack poseStack, SubmitNodeCollector collector, CallbackInfo callback) {
        if (LastHorizonClient.shouldHideLocalPlayer() && renderState instanceof AvatarRenderState
                && ((AvatarRenderState) renderState).id == Minecraft.getInstance().player.getId()) {
            callback.cancel();
        }
    }
}
