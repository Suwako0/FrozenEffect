package com.suwako.frozeneffect.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraftforge.client.model.pipeline.VertexConsumerWrapper;
import net.minecraft.client.model.*;
import net.minecraft.client.model.geom.builders.*;
import net.minecraft.client.renderer.entity.EnderDragonRenderer;
import com.mojang.math.Matrix3f;
import com.mojang.math.Matrix4f;

import net.minecraftforge.fml.common.Mod.EventBusSubscriber;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.data.event.GatherDataEvent;

@EventBusSubscriber(modid="frozeneffect", value=Dist.CLIENT, bus=EventBusSubscriber.Bus.MOD)
public class CheckClient {
    @SubscribeEvent
    public static void check(GatherDataEvent event) throws Exception {
        var models = new java.util.HashSet<net.minecraft.resources.ResourceLocation>();
        for (var item : new net.minecraft.world.item.Item[]{net.minecraft.world.item.Items.POTION,
                net.minecraft.world.item.Items.SPLASH_POTION, net.minecraft.world.item.Items.LINGERING_POTION}) {
            var base = com.suwako.frozeneffect.FrozenEffect.bottle(item,
                    com.suwako.frozeneffect.FrozenEffect.NORMAL.get());
            var longer = com.suwako.frozeneffect.FrozenEffect.bottle(item,
                    com.suwako.frozeneffect.FrozenEffect.LONG.get());
            var mundane = com.suwako.frozeneffect.FrozenEffect.bottle(item,
                    net.minecraft.world.item.alchemy.Potions.MUNDANE);
            var model = FrostAssets.bottle(base);
            if (model == null || !model.equals(FrostAssets.bottle(longer)) || FrostAssets.bottle(mundane) != null)
                throw new AssertionError("potion selection: " + item);
            models.add(model);
        }
        if (models.size() != 3) throw new AssertionError("expected three bottle models");
        System.out.println("Verified bottle models " + models);
        verifyThawTint();
        verifyRimeFade();
        probe("chicken", ChickenModel.createBodyLayer(), .4f, .7f);
        probe("player", LayerDefinition.create(PlayerModel.createMesh(CubeDeformation.NONE, false),64,64), .6f, 1.8f);
        probe("dragon", EnderDragonRenderer.createBodyLayer(), 16f, 8f);
        for (String name : new String[]{"net.minecraft.client.Minecraft", "net.minecraft.client.multiplayer.ClientLevel",
                "net.minecraft.client.renderer.entity.EntityRenderDispatcher",
                "net.minecraft.client.renderer.entity.player.PlayerRenderer",
                "net.minecraft.client.renderer.entity.ItemRenderer", "net.minecraft.client.renderer.ItemInHandRenderer"}) {
            Class.forName(name, false, CheckClient.class.getClassLoader()).getDeclaredMethods();
            System.out.println("Verified mixins: " + name);
        }
    }
    private static void verifyRimeFade() {
        var fade = new FrostClient.RimeFade();
        fade.tick(true);
        if (fade.opacity(0) != 0 || fade.opacity(.5f) <= 0 || fade.opacity(.5f) >= fade.opacity(1))
            throw new AssertionError("missing interpolated fade-in");
        float early = fade.opacity(1);
        fade.tick(false);
        if (fade.opacity(0) != early || fade.opacity(1) >= early || fade.opacity(1) <= 0)
            throw new AssertionError("early thaw jumped");
        fade.tick(false);
        if (fade.opacity(1) != 0) throw new AssertionError("early thaw did not clear");
        for (int i = 0; i < 5; i++) fade.tick(true);
        if (fade.opacity(1) != 1) throw new AssertionError("incomplete fade-in");
        for (int i = 0; i < 10; i++) {
            fade.tick(false);
            if (fade.opacity(1) >= fade.opacity(0)) throw new AssertionError("fade-out stalled");
        }
        if (fade.opacity(1) != 0) throw new AssertionError("residual frost");
        System.out.println("Verified first-person frost fade-in, early thaw and fade-out");
    }

    private static void verifyThawTint() {
        class Sample extends VertexConsumerWrapper {
            int color;
            Sample() { super(null); }
            @Override public VertexConsumer color(int r, int g, int b, int a) {
                color = a << 24 | r << 16 | g << 8 | b;
                return this;
            }
        }
        var sample = new Sample();
        new ThawTint(sample, 1).color(0x80ffffff);
        if (sample.color != 0x806ec2ff) throw new AssertionError("incorrect blue tint or alpha");
        new ThawTint(sample, 0).color(0x809a7043);
        if (sample.color != 0x809a7043) throw new AssertionError("tint did not fade");
        System.out.println("Verified thaw tint and alpha");
    }

    private static void probe(String name, LayerDefinition model, float width, float height) {
        IceMesh mesh = new IceMesh(width, height, false, null);
        PoseStack pose = new PoseStack();
        pose.translate(5, 1, -9);
        pose.mulPose(com.mojang.math.Vector3f.YP.rotationDegrees(37));
        Matrix4f inverse = pose.last().pose().copy();
        Matrix3f normal = pose.last().normal().copy();
        if (!inverse.invert() || !normal.invert()) throw new AssertionError("singular pose");
        var vertices = mesh.batch(null, inverse, normal, true);
        pose.scale(-1, -1, 1);
        pose.translate(0, -1.501, 0);
        model.bakeRoot().render(pose, vertices, 0xf000f0, 0, 1, 1, 1, 1);
        mesh.buildShell(42L);
        int count = mesh.shellVertices();
        if (count < 24 || count % 4 != 0) throw new AssertionError(name + ": " + count);
        System.out.println("Ice vertices " + name + ": " + count);
    }
}
