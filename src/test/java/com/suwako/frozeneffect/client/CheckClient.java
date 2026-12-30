package com.suwako.frozeneffect.client;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import java.util.ArrayList;
import net.minecraftforge.client.model.pipeline.VertexConsumerWrapper;
import net.minecraft.client.model.*;
import net.minecraft.client.model.geom.builders.*;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.block.model.BlockModel;
import net.minecraft.client.renderer.entity.EnderDragonRenderer;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.BlockModelRotation;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.PackType;
import net.minecraft.client.resources.metadata.animation.AnimationMetadataSection;
import com.mojang.math.Matrix3f;
import com.mojang.math.Matrix4f;
import net.minecraft.world.phys.Vec2;
import net.minecraft.world.phys.Vec3;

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
        verifyMushrooms(event);
        verifyAlphaMask();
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

    private static void verifyAlphaMask() {
        var id = new ResourceLocation("textures/entity/cow/red_mooshroom.png");
        var type = RenderType.entityCutoutNoCull(id);
        if (!id.equals(TextureMask.texture(type)))
            throw new AssertionError("missing standalone model texture");

        try (var image = new NativeImage(4, 2, true)) {
            image.setPixelRGBA(0, 0, 0x00ffffff);
            image.setPixelRGBA(1, 0, 0x01000000);
            image.setPixelRGBA(2, 0, 0x80ffffff);
            image.setPixelRGBA(3, 0, 0xff000000);
            var mask = new TextureMask(image);
            int[] count = {0};
            if (!mask.clip(1, 1, 0, 0, 8, (l, t, r, b) -> {
                count[0]++;
                if (l != 0 || t != .5f || r != .75f || b != 1) throw new AssertionError("mirrored cutout");
            }) || count[0] != 1) throw new AssertionError("expected a single merged patch");
            TextureMask.Patch none = (l, t, r, b) -> { throw new AssertionError("unexpected patch"); };
            if (mask.clip(.25f, 0, 1, .5f, 8, none)) throw new AssertionError("split solid face");
            if (!mask.clip(0, .5f, 1, 1, 8, none)) throw new AssertionError("coated empty face");
            if (!mask.clip(0, 0, 1, 1, 0, none)) throw new AssertionError("exceeded vertex budget");
        }
        System.out.println("Verified standalone texture, mirrored UVs, alpha, empty and solid faces, patch limit");
    }

    private static void verifyMushrooms(GatherDataEvent event) throws Exception {
        var resources = event.getExistingFileHelper();
        BlockModel cross;
        try (var reader = resources.getResource(new ResourceLocation("models/block/cross.json"), PackType.CLIENT_RESOURCES).openAsReader()) {
            cross = BlockModel.fromStream(reader);
        }
        for (String name : new String[]{"red_mushroom", "brown_mushroom"}) {
            var id = new ResourceLocation("textures/block/" + name + ".png");
            var info = new TextureAtlasSprite.Info(id, 16, 16, AnimationMetadataSection.EMPTY);
            try (var stream = resources.getResource(id, PackType.CLIENT_RESOURCES).open();
                 var sprite = new TextureAtlasSprite(null, info, 0, 1024, 512, 400, 80, NativeImage.read(stream)) {}) {
                int faces = 0;
                for (var element : cross.getElements()) {
                    for (var face : element.faces.entrySet()) {
                        var quad = BlockModel.bakeFace(element, face.getValue(), sprite, face.getKey(), BlockModelRotation.X0_Y0, id);
                        verifyCutout(quad);
                        faces++;
                    }
                }
                if (faces != 4) throw new AssertionError("expected two double-sided planes");
                System.out.println("Verified all four faces of " + name);
            }
        }
        IceMesh.reload();
    }

    private static void verifyCutout(BakedQuad quad) {
        var mesh = new IceMesh(1, 1, false, null);
        var pose = new PoseStack().last();
        var input = mesh.batch(null, pose.pose(), pose.normal(), true);
        input.putBulkData(pose, quad, 1, 1, 1, 0, 0);
        mesh.buildShell(42L);

        // Project the generated corners back onto the original face, including atlas UV shrink.
        var sprite = quad.getSprite();
        var pixels = new ArrayList<Vec2>();
        var data = quad.getVertices();
        Vec3 a = position(data, 0), ab = position(data, 8).subtract(a), ad = position(data, 24).subtract(a);
        Vec2 start = uv(data, 0), b = uv(data, 8), d = uv(data, 24);
        var sink = mesh.batch(null, pose.pose(), pose.normal(), false);
        mesh.drawShell(pose, new VertexConsumerWrapper(sink) {
            @Override public VertexConsumer vertex(double x, double y, double z) {
                var delta = new Vec3(x, y, z).subtract(a);
                double s = delta.dot(ab) / ab.lengthSqr(), t = delta.dot(ad) / ad.lengthSqr();
                float u = (float)(start.x + s * (b.x - start.x) + t * (d.x - start.x));
                float v = (float)(start.y + s * (b.y - start.y) + t * (d.y - start.y));
                pixels.add(new Vec2(sprite.getUOffset(u), sprite.getVOffset(v)));
                return this;
            }
        }, 0);
        for (int y = 0; y < 16; y++) for (int x = 0; x < 16; x++) {
            int hits = 0;
            for (int i = 0; i < pixels.size(); i += 4) {
                var p = pixels.get(i);
                var q = pixels.get(i+2);
                if (x+.5f > Math.min(p.x, q.x) && x+.5f < Math.max(p.x, q.x)
                        && y+.5f > Math.min(p.y, q.y) && y+.5f < Math.max(p.y, q.y)) hits++;
            }
            if (hits != (sprite.isTransparent(0, x, y) ? 0 : 1))
                throw new AssertionError(sprite + " at " + x + "," + y + " ice layers: " + hits);
        }
    }

    private static Vec3 position(int[] vertices, int index) {
        return new Vec3(Float.intBitsToFloat(vertices[index]), Float.intBitsToFloat(vertices[index+1]),
                Float.intBitsToFloat(vertices[index+2]));
    }

    private static Vec2 uv(int[] vertices, int index) {
        return new Vec2(Float.intBitsToFloat(vertices[index+4]), Float.intBitsToFloat(vertices[index+5]));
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
