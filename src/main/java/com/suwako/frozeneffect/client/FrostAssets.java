package com.suwako.frozeneffect.client;

import com.suwako.frozeneffect.FrozenEffect;
import net.minecraft.client.particle.*;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.resources.model.ModelResourceLocation;
import net.minecraft.core.component.DataComponents;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.item.*;
import net.minecraft.world.item.alchemy.PotionContents;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.ModList;
import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;
import net.neoforged.neoforge.client.event.*;
import net.neoforged.neoforge.client.gui.ConfigurationScreen;
import net.neoforged.neoforge.client.gui.IConfigScreenFactory;

@EventBusSubscriber(modid = FrozenEffect.ID, value = Dist.CLIENT)
public final class FrostAssets {
    private static final ModelResourceLocation DRINK = model("frozen");
    private static final ModelResourceLocation SPLASH = model("splash_frozen");
    private static final ModelResourceLocation LINGER = model("lingering_frozen");

    @SubscribeEvent
    public static void configScreen(FMLClientSetupEvent event) {
        ModList.get().getModContainerById(FrozenEffect.ID).orElseThrow()
                .registerExtensionPoint(IConfigScreenFactory.class, ConfigurationScreen::new);
    }

    private static ModelResourceLocation model(String path) {
        return ModelResourceLocation.standalone(ResourceLocation.fromNamespaceAndPath(FrozenEffect.ID, "item/" + path));
    }

    @SubscribeEvent
    public static void models(ModelEvent.RegisterAdditional event) {
        event.register(DRINK);
        event.register(SPLASH);
        event.register(LINGER);
    }

    @SubscribeEvent
    public static void reloadIce(TextureAtlasStitchedEvent event) {
        if (event.getAtlas().location().equals(InventoryMenu.BLOCK_ATLAS)) IceMesh.reload();
    }

    public static ModelResourceLocation bottle(ItemStack stack) {
        if (!stack.is(Items.POTION) && !stack.is(Items.SPLASH_POTION) && !stack.is(Items.LINGERING_POTION)) return null;
        var potion = stack.getOrDefault(DataComponents.POTION_CONTENTS, PotionContents.EMPTY).potion();
        if (potion.isEmpty() || !(potion.get().is(FrozenEffect.NORMAL) || potion.get().is(FrozenEffect.LONG))) return null;
        return stack.is(Items.POTION) ? DRINK : stack.is(Items.SPLASH_POTION) ? SPLASH : LINGER;
    }

    @SubscribeEvent
    public static void burst(RegisterParticleProvidersEvent event) {
        event.registerSprite(FrozenEffect.BURST.get(), (type, level, x, y, z, dx, dy, dz) ->
                new IceBurst(level, x, y, z));
        event.registerSprite(FrozenEffect.SHARD.get(), (type, level, x, y, z, dx, dy, dz) ->
                new Shard(level, x, y, z, dx, dy, dz));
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
            alpha = Math.clamp((lifetime - age) / 6f, 0f, 1f);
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
            alpha = Math.clamp((lifetime - age) / 9f, 0f, 1f);
        }
        @Override public ParticleRenderType getRenderType() { return ParticleRenderType.PARTICLE_SHEET_TRANSLUCENT; }
        @Override protected int getLightColor(float partial) { return LightTexture.FULL_BRIGHT; }
    }
}
