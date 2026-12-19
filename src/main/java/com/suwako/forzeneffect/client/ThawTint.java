package com.suwako.forzeneffect.client;

import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.suwako.forzeneffect.Freeze;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.neoforged.neoforge.client.model.pipeline.VertexConsumerWrapper;

/** Multiply model colours while leaving animation, lighting and non-model passes intact. */
public final class ThawTint extends VertexConsumerWrapper {
    private final float red, green;

    ThawTint(VertexConsumer parent, float strength) {
        super(parent);
        red = 1 - .57f * strength;
        green = 1 - .24f * strength;
    }

    public static MultiBufferSource apply(Entity entity, MultiBufferSource buffers) {
        long remaining = Freeze.protectionLeft(entity);
        if (remaining == 0 || entity instanceof LivingEntity living && living.hurtTime > 0) return buffers;
        float strength = Math.min(1f, remaining / 20f);
        return type -> {
            VertexConsumer out = buffers.getBuffer(type);
            if (type.mode() != VertexFormat.Mode.QUADS || (type.format() != DefaultVertexFormat.NEW_ENTITY
                    && type.format() != DefaultVertexFormat.BLOCK)) return out;
            return new ThawTint(out, strength);
        };
    }

    @Override public VertexConsumer setColor(int r, int g, int b, int a) {
        return super.setColor(Math.round(r * red), Math.round(g * green), b, a);
    }
}
