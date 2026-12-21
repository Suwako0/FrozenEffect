package com.suwako.frozeneffect.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import com.suwako.frozeneffect.Freeze;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.*;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ItemInHandRenderer.class)
abstract class HandsMixin {
    @Inject(method = "renderArmWithItem", at = @At("HEAD"))
    private void frozen$shake(AbstractClientPlayer player, float partial, float pitch, InteractionHand hand,
            float swing, ItemStack stack, float equip, PoseStack poses, MultiBufferSource buffers, int light, CallbackInfo ci) {
        poses.pushPose();
        if (Freeze.active(player)) {
            double t = (player.tickCount + partial) * 2.7 + hand.ordinal();
            poses.translate(.005 * Math.sin(t), .004 * Math.cos(t * 1.43), .002 * Math.sin(t * .73));
        }
    }

    @Inject(method = "renderArmWithItem", at = @At("RETURN"))
    private void frozen$restore(AbstractClientPlayer player, float partial, float pitch, InteractionHand hand,
            float swing, ItemStack stack, float equip, PoseStack poses, MultiBufferSource buffers, int light, CallbackInfo ci) {
        poses.popPose();
    }
}
