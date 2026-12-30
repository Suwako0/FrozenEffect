package com.suwako.frozeneffect.client;

import com.mojang.blaze3d.platform.NativeImage;
import java.io.IOException;
import java.util.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.RenderStateShard;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;

/** Pixel coverage of one sprite or standalone model texture, shared by frozen poses. */
final class TextureMask {
    private static final Map<TextureAtlasSprite, TextureMask> SPRITES = new IdentityHashMap<>();
    private static final Map<ResourceLocation, Optional<TextureMask>> TEXTURES = new HashMap<>();
    private final TextureAtlasSprite sprite;
    private final int width, height;
    private final BitSet[] rows;

    private interface Pixel { boolean visible(int x, int y); }

    TextureMask(NativeImage image) {
        this(null, image.getWidth(), image.getHeight(), (x, y) -> (image.getPixelRGBA(x, y) >>> 24) != 0);
    }

    private TextureMask(TextureAtlasSprite sprite, int width, int height, Pixel pixel) {
        this.sprite = sprite;
        this.width = width;
        this.height = height;
        rows = new BitSet[height];
        for (int y = 0; y < height; y++) {
            BitSet row = rows[y] = new BitSet(width);
            for (int x = 0; x < width; x++) {
                if (pixel.visible(x, y)) row.set(x);
            }
        }
    }

    static void clear() {
        SPRITES.clear();
        TEXTURES.clear();
    }

    private static TextureMask sprite(TextureAtlasSprite sprite) {
        return SPRITES.computeIfAbsent(sprite, s -> {
            var contents = s.contents();
            int frame = contents.getUniqueFrames().findFirst().orElse(0);
            return new TextureMask(s, contents.width(), contents.height(), (x, y) -> !contents.isTransparent(frame, x, y));
        });
    }

    static ResourceLocation texture(RenderType type) {
        if (!(type instanceof RenderType.CompositeRenderType composite)
                || !(composite.state.textureState instanceof RenderStateShard.TextureStateShard state)) return null;
        return state.texture.orElse(null);
    }

    static TextureMask find(ResourceLocation id, TextureAtlasSprite baked, float u, float v) {
        if (baked != null) return sprite(baked);
        if (id == null) return null;
        var cached = TEXTURES.get(id);
        if (cached != null) return cached.orElse(null);
        var mc = Minecraft.getInstance();
        // Some vertex wrappers expand a baked quad before it reaches our consumer.
        if (mc.getTextureManager().getTexture(id, null) instanceof TextureAtlas atlas) {
            for (var s : atlas.texturesByName.values()) {
                if (u >= s.getU0() && u < s.getU1() && v >= s.getV0() && v < s.getV1()) return sprite(s);
            }
            return null;
        }
        var mask = load(mc.getResourceManager(), id);
        TEXTURES.put(id, mask);
        return mask.orElse(null);
    }

    static Optional<TextureMask> load(ResourceManager resources, ResourceLocation id) {
        var resource = resources.getResource(id);
        if (resource.isEmpty()) return Optional.empty();
        try (var stream = resource.get().open(); NativeImage image = NativeImage.read(stream)) {
            return Optional.of(new TextureMask(image));
        } catch (IOException e) {
            return Optional.empty();
        }
    }

    interface Patch { void draw(float left, float top, float right, float bottom); }

    // Return false for a solid region so the original shell and icicles can be used unchanged.
    boolean clip(float u0, float v0, float u1, float v1, int maxPatches, Patch patch) {
        if (sprite != null) {
            u0 = sprite.getUOffset(u0) / 16f;
            v0 = sprite.getVOffset(v0) / 16f;
            u1 = sprite.getUOffset(u1) / 16f;
            v1 = sprite.getVOffset(v1) / 16f;
        }
        float x0 = u0 * width, x1 = u1 * width, y0 = v0 * height, y1 = v1 * height;
        int left = (int)Math.floor(Math.min(x0, x1)), right = (int)Math.ceil(Math.max(x0, x1));
        int top = (int)Math.floor(Math.min(y0, y1)), bottom = (int)Math.ceil(Math.max(y0, y1));
        if (left < 0 || top < 0 || right > width || bottom > height || x0 == x1 || y0 == y1) return false;
        int y = top;
        while (y < bottom && rows[y].nextClearBit(left) >= right) y++;
        if (y == bottom) return false;

        // Merge equal scanlines, then emit each continuous run once. Keep fractional UV insets.
        for (y = top; y < bottom;) {
            int end = y + 1;
            while (end < bottom && rows[y].equals(rows[end])) end++;
            float t0 = fraction(y, y0, y1), t1 = fraction(end, y0, y1);
            for (int x = rows[y].nextSetBit(left); x >= 0 && x < right;) {
                if (maxPatches-- <= 0) return true;
                int next = Math.min(right, rows[y].nextClearBit(x));
                float s0 = fraction(x, x0, x1), s1 = fraction(next, x0, x1);
                patch.draw(Math.min(s0, s1), Math.min(t0, t1), Math.max(s0, s1), Math.max(t0, t1));
                x = rows[y].nextSetBit(next);
            }
            y = end;
        }
        return true;
    }

    private static float fraction(int edge, float start, float end) {
        return net.minecraft.util.Mth.clamp((edge - start) / (end - start), 0f, 1f);
    }
}
