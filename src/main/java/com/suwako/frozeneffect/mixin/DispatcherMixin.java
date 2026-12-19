package com.suwako.frozeneffect.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import com.suwako.frozeneffect.Freeze;
import com.suwako.frozeneffect.client.IceMesh;
import com.suwako.frozeneffect.client.ThawTint;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.*;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;

@Mixin(EntityRenderDispatcher.class)
abstract class DispatcherMixin {
    @Redirect(method = "render", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/entity/EntityRenderer;render(Lnet/minecraft/world/entity/Entity;FFLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V"))
    private <T extends Entity> void frozen$render(EntityRenderer<T> renderer, T entity, float yaw, float partial,
            PoseStack poses, MultiBufferSource buffers, int light) {
        if (Freeze.active(entity)) {
            // Apply the same rigid transform to the snapshot, ice and icicles, never the hitbox.
            double t = (entity.tickCount + partial) * 2.26 + entity.getId() * .73;
            double amplitude = net.minecraft.util.Mth.clamp(entity.getBbHeight() * .006, .004, .034);
            poses.pushPose();
            try {
                poses.translate(amplitude * Math.sin(t), amplitude * .38 * Math.cos(t * 1.53),
                        amplitude * .82 * Math.sin(t * 1.17));
                IceMesh.render(renderer, entity, yaw, partial, poses, buffers, light);
            } finally {
                poses.popPose();
            }
        } else renderer.render(entity, yaw, partial, poses, ThawTint.apply(entity, buffers), light);
    }
}
