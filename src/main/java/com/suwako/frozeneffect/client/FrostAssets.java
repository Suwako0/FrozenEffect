package com.suwako.frozeneffect.client;

import com.suwako.frozeneffect.FrozenEffect;
import net.minecraft.client.particle.*;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.*;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.world.item.alchemy.PotionUtils;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod.EventBusSubscriber;
import net.minecraftforge.client.event.*;

@EventBusSubscriber(modid = FrozenEffect.ID, value = Dist.CLIENT, bus = EventBusSubscriber.Bus.MOD)
public final class FrostAssets {
    private static final ResourceLocation DRINK = model("frozen");
    private static final ResourceLocation SPLASH = model("splash_frozen");
    private static final ResourceLocation LINGER = model("lingering_frozen");

    private static ResourceLocation model(String path) {
        return new ResourceLocation(FrozenEffect.ID, "item/" + path);
    }

    @SubscribeEvent
    public static void models(ModelEvent.RegisterAdditional event) {
        event.register(DRINK);
        event.register(SPLASH);
        event.register(LINGER);
    }

    @SubscribeEvent
    public static void reloadIce(TextureStitchEvent.Post event) {
        if (event.getAtlas().location().equals(TextureAtlas.LOCATION_BLOCKS)) IceMesh.reload();
    }

    public static ResourceLocation bottle(ItemStack stack) {
        if (!stack.is(Items.POTION) && !stack.is(Items.SPLASH_POTION) && !stack.is(Items.LINGERING_POTION)) return null;
        var potion = PotionUtils.getPotion(stack);
        if (potion != FrozenEffect.NORMAL.get() && potion != FrozenEffect.LONG.get()) return null;
        return stack.is(Items.POTION) ? DRINK : stack.is(Items.SPLASH_POTION) ? SPLASH : LINGER;
    }

    @SubscribeEvent
    public static void burst(RegisterParticleProvidersEvent event) {
        event.register(FrozenEffect.BURST.get(), sprites -> (type, level, x, y, z, dx, dy, dz) -> {
            var particle = new IceBurst(level, x, y, z);
            particle.pickSprite(sprites);
            return particle;
        });
        event.register(FrozenEffect.SHARD.get(), sprites -> (type, level, x, y, z, dx, dy, dz) -> {
            var particle = new Shard(level, x, y, z, dx, dy, dz);
            particle.pickSprite(sprites);
            return particle;
        });
    }

    private static final class Shard extends TextureSheetParticle {
        private final float spin;

        Shard(ClientLevel level, double x, double y, double z, double dx, double dy, double dz) {
            super(level, x, y, z);
            xd = dx;
            yd = .1 + Math.abs(dy);
            zd = dz;
            gravity = .95f;
            friction = .93f;
            lifetime = 12 + random.nextInt(9);
            quadSize = .055f + random.nextFloat() * .09f;
            roll = oRoll = random.nextFloat() * 6.28f;
            spin = (random.nextFloat() - .5f) * .7f;
        }

        @Override public void tick() {
            super.tick();
            oRoll = roll;
            if (!onGround) roll += spin;
            alpha = net.minecraft.util.Mth.clamp((lifetime - age) / 6f, 0f, 1f);
        }
        @Override public ParticleRenderType getRenderType() { return ParticleRenderType.PARTICLE_SHEET_TRANSLUCENT; }
        @Override protected int getLightColor(float partial) { return LightTexture.FULL_BRIGHT; }
    }

    // A fast radial wave hugging the floor, with slower crystals arcing up through it.
    private static final class IceBurst extends TextureSheetParticle {
        IceBurst(ClientLevel level, double x, double y, double z) {
            super(level, x, y, z);
            boolean wave = random.nextFloat() < .56f;
            double angle = random.nextDouble() * Math.PI * 2;
            double speed = wave ? .30 + .10 * random.nextDouble() : .05 + .17 * random.nextDouble();
            xd = Math.cos(angle) * speed;
            zd = Math.sin(angle) * speed;
            yd = wave ? .012 : .12 + random.nextDouble() * .23;
            gravity = wave ? .045f : .64f;
            friction = wave ? .94f : .92f;
            lifetime = wave ? 15 : 21 + random.nextInt(10);
            quadSize = .07f + random.nextFloat() * .12f;
            roll = oRoll = random.nextFloat() * 6.28f;
        }

        @Override public void tick() {
            super.tick();
            oRoll = roll;
            roll += .13f;
            alpha = net.minecraft.util.Mth.clamp((lifetime - age) / 9f, 0f, 1f);
        }
        @Override public ParticleRenderType getRenderType() { return ParticleRenderType.PARTICLE_SHEET_TRANSLUCENT; }
        @Override protected int getLightColor(float partial) { return LightTexture.FULL_BRIGHT; }
    }
}
