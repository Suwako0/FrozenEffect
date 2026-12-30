package com.suwako.frozeneffect.client;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import java.util.ArrayList;
import net.neoforged.neoforge.client.model.pipeline.VertexConsumerWrapper;
import net.minecraft.client.model.*;
import net.minecraft.client.model.geom.builders.*;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.block.model.BlockModel;
import net.minecraft.client.renderer.entity.EnderDragonRenderer;
import net.minecraft.client.renderer.texture.SpriteContents;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.metadata.animation.FrameSize;
import net.minecraft.client.resources.model.BlockModelRotation;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.resources.ResourceMetadata;
import net.minecraft.world.inventory.InventoryMenu;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Vector2f;
import org.joml.Vector3f;

import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.data.event.GatherDataEvent;

@EventBusSubscriber(modid="frozeneffect", value=Dist.CLIENT)
public class CheckClient {
    @SubscribeEvent
    public static void check(GatherDataEvent event) throws Exception {
        var models = new java.util.HashSet<net.minecraft.client.resources.model.ModelResourceLocation>();
        for (var item : new net.minecraft.world.item.Item[]{net.minecraft.world.item.Items.POTION,
                net.minecraft.world.item.Items.SPLASH_POTION, net.minecraft.world.item.Items.LINGERING_POTION}) {
            var base = net.minecraft.world.item.alchemy.PotionContents.createItemStack(item,
                    com.suwako.frozeneffect.FrozenEffect.NORMAL);
            var longer = net.minecraft.world.item.alchemy.PotionContents.createItemStack(item,
                    com.suwako.frozeneffect.FrozenEffect.LONG);
            var mundane = net.minecraft.world.item.alchemy.PotionContents.createItemStack(item,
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
        verifyAlphaMask(event);
        probe("chicken", ChickenModel.createBodyLayer(), .4f, .7f);
        probe("player", LayerDefinition.create(PlayerModel.createMesh(CubeDeformation.NONE, false),64,64), .6f, 1.8f);
        probe("dragon", EnderDragonRenderer.createBodyLayer(), 16f, 8f);
        for (String name : new String[]{"net.minecraft.client.Minecraft",
                "net.minecraft.client.renderer.entity.EntityRenderDispatcher",
                "net.minecraft.client.renderer.entity.player.PlayerRenderer",
                "net.minecraft.client.renderer.entity.ItemRenderer", "net.minecraft.client.renderer.ItemInHandRenderer"}) {
            Class.forName(name, false, CheckClient.class.getClassLoader()).getDeclaredMethods();
            System.out.println("Verified mixins: " + name);
        }
    }

    private static void verifyAlphaMask(GatherDataEvent event) {
        var id = ResourceLocation.withDefaultNamespace("textures/entity/cow/red_mooshroom.png");
        var type = RenderType.entityCutoutNoCull(id);
        if (!id.equals(TextureMask.texture(type))
                || TextureMask.load(event.getResourceManager(PackType.CLIENT_RESOURCES), id).isEmpty())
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
        var resources = event.getResourceManager(PackType.CLIENT_RESOURCES);
        BlockModel cross;
        try (var reader = resources.openAsReader(ResourceLocation.withDefaultNamespace("models/block/cross.json"))) {
            cross = BlockModel.fromStream(reader);
        }
        for (String name : new String[]{"red_mushroom", "brown_mushroom"}) {
            var id = ResourceLocation.withDefaultNamespace("textures/block/" + name + ".png");
            try (var stream = resources.open(id);
                 var contents = new SpriteContents(id, new FrameSize(16, 16), NativeImage.read(stream), ResourceMetadata.EMPTY)) {
                var sprite = new TextureAtlasSprite(InventoryMenu.BLOCK_ATLAS, contents, 1024, 512, 400, 80) {};
                int faces = 0;
                for (var element : cross.getElements()) {
                    for (var face : element.faces.entrySet()) {
                        var quad = BlockModel.bakeFace(element, face.getValue(), sprite, face.getKey(), BlockModelRotation.X0_Y0);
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
        var input = mesh.batch(null, new Matrix4f(), new Matrix3f(), true);
        input.putBulkData(pose, quad, 1, 1, 1, 1, 0, 0);
        mesh.buildShell(42L);

        // Project the generated corners back onto the original face, including atlas UV shrink.
        var sprite = quad.getSprite();
        var pixels = new ArrayList<Vector2f>();
        var data = quad.getVertices();
        Vector3f a = position(data, 0), ab = position(data, 8).sub(a), ad = position(data, 24).sub(a);
        Vector2f start = uv(data, 0), along = uv(data, 8).sub(start), down = uv(data, 24).sub(start);
        var sink = mesh.batch(null, new Matrix4f(), new Matrix3f(), false);
        mesh.drawShell(pose, new VertexConsumerWrapper(sink) {
            @Override public VertexConsumer addVertex(float x, float y, float z) {
                var delta = new Vector3f(x, y, z).sub(a);
                float s = delta.dot(ab) / ab.lengthSquared(), t = delta.dot(ad) / ad.lengthSquared();
                var uv = new Vector2f(start).fma(s, along).fma(t, down);
                pixels.add(new Vector2f(sprite.getUOffset(uv.x), sprite.getVOffset(uv.y)).mul(16));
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
            if (hits != (sprite.contents().isTransparent(0, x, y) ? 0 : 1))
                throw new AssertionError(sprite + " at " + x + "," + y + " ice layers: " + hits);
        }
    }

    private static Vector3f position(int[] vertices, int index) {
        return new Vector3f(Float.intBitsToFloat(vertices[index]), Float.intBitsToFloat(vertices[index+1]),
                Float.intBitsToFloat(vertices[index+2]));
    }

    private static Vector2f uv(int[] vertices, int index) {
        return new Vector2f(Float.intBitsToFloat(vertices[index+4]), Float.intBitsToFloat(vertices[index+5]));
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
            @Override public VertexConsumer setColor(int r, int g, int b, int a) {
                color = a << 24 | r << 16 | g << 8 | b;
                return this;
            }
        }
        var sample = new Sample();
        new ThawTint(sample, 1).setColor(0x80ffffff);
        if (sample.color != 0x806ec2ff) throw new AssertionError("incorrect blue tint or alpha");
        new ThawTint(sample, 0).setColor(0x809a7043);
        if (sample.color != 0x809a7043) throw new AssertionError("tint did not fade");
        System.out.println("Verified thaw tint and alpha");
    }

    private static void probe(String name, LayerDefinition model, float width, float height) {
        IceMesh mesh = new IceMesh(width, height, false, null);
        PoseStack pose = new PoseStack();
        pose.translate(5, 1, -9);
        pose.mulPose(com.mojang.math.Axis.YP.rotationDegrees(37));
        var vertices = mesh.batch(null, new Matrix4f(pose.last().pose()).invert(),
                new Matrix3f(pose.last().normal()).invert(), true);
        pose.scale(-1, -1, 1);
        pose.translate(0, -1.501, 0);
        model.bakeRoot().render(pose, vertices, 0xf000f0, 0);
        mesh.buildShell(42L);
        int count = mesh.shellVertices();
        if (count < 24 || count % 4 != 0) throw new AssertionError(name + ": " + count);
        System.out.println("Ice vertices " + name + ": " + count);
    }
}
