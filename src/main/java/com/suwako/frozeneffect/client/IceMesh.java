package com.suwako.frozeneffect.client;

import com.mojang.blaze3d.vertex.*;
import com.suwako.frozeneffect.Freeze;
import java.util.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.world.entity.Entity;
import com.mojang.math.Matrix3f;
import com.mojang.math.Matrix4f;
import net.minecraft.world.phys.Vec3;

/** Record the posed model in dispatcher-local space. Camera movement and lighting remain live. */
public final class IceMesh {
    private static final Map<Entity, IceMesh> CACHE = new WeakHashMap<>();
    private static final RenderType ICE = RenderType.entityTranslucent(FrostClient.texture("ice"));
    private static final RenderType STAR = RenderType.entityTranslucent(FrostClient.texture("flake"));
    private final List<Batch> batches = new ArrayList<>();
    private final List<Point> shell = new ArrayList<>();
    private final float width, height;
    private final Object renderer;
    private final boolean invisible;
    private int count;
    private boolean overflow;

    IceMesh(float width, float height, boolean invisible, Object renderer) {
        this.renderer = renderer;
        this.width = width;
        this.height = height;
        this.invisible = invisible;
    }

    public static void clean() {
        CACHE.keySet().removeIf(e -> e.isRemoved() || !Freeze.active(e) || e.level != Minecraft.getInstance().level);
    }

    public static <T extends Entity> void render(EntityRenderer<T> renderer, T entity, float yaw, float partial,
            PoseStack poses, MultiBufferSource buffers, int light) {
        IceMesh mesh = CACHE.get(entity);
        if (mesh == null || mesh.renderer != renderer || mesh.width != entity.getBbWidth()
                || mesh.height != entity.getBbHeight() || mesh.invisible != entity.isInvisible()) {
            mesh = new IceMesh(entity.getBbWidth(), entity.getBbHeight(), entity.isInvisible(), renderer);
            mesh.capture(renderer, entity, yaw, partial, poses, buffers, light);
            CACHE.put(entity, mesh);
        }
        if (mesh.overflow || mesh.count == 0) {
            renderer.render(entity, yaw, partial, poses, buffers, light);
        } else {
            for (Batch b : mesh.batches) {
                if (b.points.isEmpty()) continue;
                VertexConsumer out = buffers.getBuffer(b.type);
                for (Point v : b.points) v.draw(poses.last(), out, light);
            }
            if (!mesh.shell.isEmpty()) {
                VertexConsumer ice = buffers.getBuffer(ICE);
                for (Point v : mesh.shell) v.draw(poses.last(), ice, light);
            }
        }
        if (!entity.isInvisible()) mesh.snow(entity, poses, buffers, partial);
    }

    private <T extends Entity> void capture(EntityRenderer<T> renderer, T entity, float yaw, float partial,
            PoseStack poses, MultiBufferSource buffers, int light) {
        Matrix4f inverse = poses.last().pose().copy();
        Matrix3f normal = poses.last().normal().copy();
        if (!inverse.invert() || !normal.invert()) {
            overflow = true;
            return;
        }
        // Keep non-model passes (text, lines, glint) out of the ice geometry.
        renderer.render(entity, yaw, partial, poses, type -> {
            boolean model = type.mode() == VertexFormat.Mode.QUADS &&
                    (type.format() == DefaultVertexFormat.NEW_ENTITY || type.format() == DefaultVertexFormat.BLOCK);
            return batch(type, inverse, normal, model);
        }, light);
        buildShell(entity.getUUID().getLeastSignificantBits());
    }

    VertexConsumer batch(RenderType type, Matrix4f inverse, Matrix3f normal, boolean model) {
        Batch batch = new Batch(type, inverse, normal, model);
        if (model) batches.add(batch);
        return batch;
    }

    int shellVertices() { return shell.size(); }

    void buildShell(long seed) {
        if (overflow || batches.stream().anyMatch(b -> b.points.size() % 4 != 0)) {
            overflow = true;
            batches.clear();
            return;
        }
        Random rng = new Random(seed);
        for (Batch batch : batches) {
            List<Point> p = batch.points;
            for (int i = 0; i < p.size(); i += 4) coat(p.get(i), p.get(i+1), p.get(i+2), p.get(i+3), rng);
        }
    }

    private static class Point {
        final Vec3 pos;
        Vec3 norm = new Vec3(0, 1, 0);
        int color = -1, overlay = OverlayTexture.NO_OVERLAY, originalLight;
        float u, v;
        Point(Vec3 pos) { this.pos = pos; }
        void draw(PoseStack.Pose pose, VertexConsumer out, int light) {
            out.vertex(pose.pose(), (float)pos.x, (float)pos.y, (float)pos.z).color(color).uv(u,v).overlayCoords(overlay)
                    .uv2(originalLight == LightTexture.FULL_BRIGHT ? originalLight : light)
                    .normal(pose.normal(), (float)norm.x, (float)norm.y, (float)norm.z).endVertex();
        }
    }

    private final class Batch implements VertexConsumer {
        final RenderType type;
        final List<Point> points = new ArrayList<>();
        final Matrix4f inverse;
        final Matrix3f normal;
        final boolean capture;
        Point p;
        int defaultColor = -1;
        Batch(RenderType type, Matrix4f inverse, Matrix3f normal, boolean capture) {
            this.type = type;
            this.inverse = inverse;
            this.normal = normal;
            this.capture = capture;
        }
        public VertexConsumer vertex(double x, double y, double z) {
            if (capture && !overflow) {
                if (++count > 32768) { overflow = true; p = null; return this; }
                var v = new com.mojang.math.Vector4f((float)x, (float)y, (float)z, 1);
                v.transform(inverse);
                p = new Point(new Vec3(v.x(), v.y(), v.z()));
                p.color = defaultColor;
                points.add(p);
            }
            return this;
        }
        public void endVertex() { p = null; }
        public void defaultColor(int r, int g, int b, int a) { defaultColor = a<<24 | r<<16 | g<<8 | b; }
        public void unsetDefaultColor() { defaultColor = -1; }
        public VertexConsumer color(int r, int g, int b, int a) {
            if (p != null) p.color = a<<24 | r<<16 | g<<8 | b;
            return this;
        }
        public VertexConsumer uv(float u, float v) { if (p != null) {p.u=u; p.v=v;} return this; }
        public VertexConsumer overlayCoords(int u, int v) { if (p != null) p.overlay = v<<16 | u; return this; }
        public VertexConsumer uv2(int u, int v) { if (p != null) p.originalLight = v<<16 | u; return this; }
        public VertexConsumer normal(float x, float y, float z) {
            if (p != null) {
                var v = new com.mojang.math.Vector3f(x, y, z);
                v.transform(normal);
                p.norm = new Vec3(v.x(), v.y(), v.z());
            }
            return this;
        }
    }

    private void ice(Vec3 pos, Vec3 n, float u, float v, int color) {
        Point p = new Point(pos);
        p.norm = n;
        p.u = u;
        p.v = v;
        p.color = color;
        shell.add(p);
    }

    private void coat(Point a, Point b, Point c, Point d, Random rng) {
        Vec3 n = a.norm;
        if (n.lengthSqr() < .001f || !Double.isFinite(n.lengthSqr()) || a.color >>> 24 < 80) return;
        n = n.normalize();
        float span = (float)Math.min(a.pos.distanceTo(b.pos), a.pos.distanceTo(d.pos));
        if (span < .008f) return;
        float lift = net.minecraft.util.Mth.clamp(span * .026f, .002f, .035f);
        int tint = n.y > .55f ? 0xeaffffff : 0xb9c2edff;
        ice(a.pos.add(n.scale(lift)), n, 0,0,tint);
        ice(b.pos.add(n.scale(lift)), n, 1,0,tint);
        ice(c.pos.add(n.scale(lift)), n, 1,1,tint);
        ice(d.pos.add(n.scale(lift)), n, 0,1,tint);
        // Hang stepped square icicles from low, exposed edges.
        if (n.y > .22f || span < .055f || rng.nextFloat() > .43f) return;
        Point[] face = {a,b,c,d};
        Arrays.sort(face, Comparator.comparingDouble(v -> v.pos.y));
        Vec3 edge = face[0].pos.lerp(face[1].pos, .12f + .76f*rng.nextFloat()).add(n.scale(lift));
        float length = Math.min(net.minecraft.util.Mth.clamp(height*.20f, .08f, 1.4f), span*(.29f + rng.nextFloat()*.65f));
        if (edge.y < length*.65f) return;
        icicleStep(edge, length * .18f, length * .55f);
        icicleStep(edge.subtract(0, length * .55f, 0), length * .09f, length * .45f);
    }

    private void icicleStep(Vec3 top, float radius, float drop) {
        Vec3[] base = new Vec3[4];
        for (int i = 0; i < 4; i++) {
            float x = i == 1 || i == 2 ? radius : -radius;
            base[i] = top.add(x, -drop, i < 2 ? -radius : radius);
        }
        for (int i = 0; i < 4; i++) {
            Vec3 a = base[i], b = base[(i + 1) % 4];
            Vec3 side = new Vec3(b.z - a.z, 0, a.x - b.x).normalize();
            int color = i % 2 == 0 ? 0xffeaffff : 0xff92ceff;
            ice(a.add(0, drop, 0), side, 0, 0, color);
            ice(b.add(0, drop, 0), side, .25f, 0, color);
            ice(b, side, .25f, .5f, color);
            ice(a, side, 0, .5f, color);
        }
        Vec3 down = new Vec3(0, -1, 0);
        for (int i = 0; i < 4; i++) {
            ice(base[i], down, i == 1 || i == 2 ? .25f : 0, i < 2 ? 0 : .25f, 0xff90bcff);
        }
    }

    private void snow(Entity entity, PoseStack poses, MultiBufferSource buffers, float partial) {
        var out = buffers.getBuffer(STAR);
        float time = (entity.tickCount + partial) * .012f;
        float size = net.minecraft.util.Mth.clamp(height*.032f,.026f,.19f);
        int flakes = net.minecraft.util.Mth.clamp((int)(6 + width*4), 6, 36);
        for (int i=0; i<flakes; i++) {
            double angle = i*2.4 + entity.getId() + time*.48;
            double phase = (i*.618 + time) % 1;
            float r = width*.61f + size*3;
            poses.pushPose();
            poses.translate(r*Math.cos(angle), (.1 + phase)*height, r*Math.sin(angle));
            poses.mulPose(Minecraft.getInstance().gameRenderer.getMainCamera().rotation());
            int alpha = (int)(Math.sin(phase*Math.PI)*218);
            for (int j=0; j<4; j++) {
                int x = j==1 || j==2 ? 1 : 0, y = j>=2 ? 1 : 0;
                out.vertex(poses.last().pose(), size*(2*x-1), size*(2*y-1),0)
                        .color(214,249,255,alpha).uv(x,y).overlayCoords(OverlayTexture.NO_OVERLAY)
                        .uv2(LightTexture.FULL_BRIGHT).normal(poses.last().normal(),0,0,1).endVertex();
            }
            poses.popPose();
        }
    }
}
