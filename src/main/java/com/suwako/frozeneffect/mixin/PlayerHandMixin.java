package com.suwako.frozeneffect.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import com.suwako.frozeneffect.client.ThawTint;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.player.PlayerRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

@Mixin(PlayerRenderer.class)
abstract class PlayerHandMixin {
    @ModifyVariable(method = "renderHand", at = @At("HEAD"), argsOnly = true)
    private MultiBufferSource frozen$tintArm(MultiBufferSource buffers, PoseStack poses,
            MultiBufferSource original, int light, AbstractClientPlayer player) {
        return ThawTint.apply(player, buffers);
    }
}
