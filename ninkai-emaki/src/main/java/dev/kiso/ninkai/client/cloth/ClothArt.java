package dev.kiso.ninkai.client.cloth;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.logging.LogUtils;
import dev.kiso.ninkai.jutsu.School;
import dev.kiso.ninkai.util.NkId;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import javax.annotation.Nullable;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;

/** 布の画像から作る物: 破れた縁の形（厚みを描くため）と、系統の色に染めた縁の光 */
public final class ClothArt {
    private static final Map<ResourceLocation, NativeImage> SHAPES = new HashMap<>();
    private static final Map<String, float[]> RIMS = new HashMap<>();
    private static final Map<String, ResourceLocation> GLOWS = new HashMap<>();

    private ClothArt() {}

    static void clear() {
        SHAPES.values().forEach(i -> { if (i != null) i.close(); });
        SHAPES.clear();
        RIMS.clear();
        GLOWS.values().forEach(Minecraft.getInstance().getTextureManager()::release);
        GLOWS.clear();
    }

    @Nullable
    private static NativeImage read(ResourceLocation id) {
        if (SHAPES.containsKey(id)) return SHAPES.get(id);
        NativeImage im = null;
        try (InputStream in = Minecraft.getInstance().getResourceManager().open(id)) {
            im = NativeImage.read(in);
        } catch (IOException e) {
            LogUtils.getLogger().error("ninkai: 布の画像 {} を読めません", id, e);
        }
        SHAPES.put(id, im);
        return im;
    }

    private static boolean solid(NativeImage im, int x, int y) {
        return im.getPixelRGBA(x, y) >>> 24 > 25;
    }

    /** 布の範囲の中で、不透明な画素が途切れる所。上の辺（体に隠れる）は省く */
    static float[] rim(ResourceLocation shape, ClothSheet s) {
        return RIMS.computeIfAbsent(shape + "|" + s.u0 + "," + s.v0 + "," + s.u1 + "," + s.v1, k -> {
            NativeImage im = read(shape);
            if (im == null) return new float[0];
            int x0 = Math.round(Math.min(s.u0, s.u1) * im.getWidth()), x1 = Math.round(Math.max(s.u0, s.u1) * im.getWidth());
            int y0 = Math.round(s.v0 * im.getHeight()), y1 = Math.round(s.v1 * im.getHeight());
            boolean flip = s.u1 < s.u0;
            List<Float> out = new ArrayList<>();
            for (int y = y0; y < y1; y++) for (int x = x0; x < x1; x++) {
                if (!solid(im, x, y)) continue;
                boolean l = x == x0 || !solid(im, x - 1, y), r = x == x1 - 1 || !solid(im, x + 1, y), u = y > y0 && !solid(im, x, y - 1), d = y == y1 - 1 || !solid(im, x, y + 1);
                if (l) edge(out, x, y + 1, x, y, x, y, x0, y0, x1, y1, flip);
                if (r) edge(out, x + 1, y, x + 1, y + 1, x, y, x0, y0, x1, y1, flip);
                if (u) edge(out, x, y, x + 1, y, x, y, x0, y0, x1, y1, flip);
                if (d) edge(out, x + 1, y + 1, x, y + 1, x, y, x0, y0, x1, y1, flip);
            }
            float[] a = new float[out.size()];
            for (int i = 0; i < a.length; i++) a[i] = out.get(i);
            return a;
        });
    }

    private static void edge(List<Float> out, int ax, int ay, int bx, int by, int px, int py, int x0, int y0, int x1, int y1, boolean flip) {
        float w = x1 - x0, h = y1 - y0;
        float[] v = {(ax - x0) / w, (ay - y0) / h, (bx - x0) / w, (by - y0) / h, (px + 0.5F - x0) / w, (py + 0.5F - y0) / h};
        for (int i = 0; i < 6; i++) out.add(flip && i % 2 == 0 ? 1F - v[i] : v[i]);
    }

    /** 明るさだけの画像（白いほど芯）を、系統の 暗 → 基調 → 明 → 白に近い芯 の段階で染める */
    public static ResourceLocation glow(ResourceLocation mask, @Nullable School school) {
        return GLOWS.computeIfAbsent(mask + "|" + school, k -> {
            NativeImage im = read(mask);
            if (im == null) return mask;
            int dark = school == null ? 0x243A5C : school.dark, main = school == null ? 0x7FA6D6 : school.main, bright = school == null ? 0xE6F2FF : school.bright;
            NativeImage o = new NativeImage(im.getWidth(), im.getHeight(), false);
            for (int y = 0; y < im.getHeight(); y++) for (int x = 0; x < im.getWidth(); x++) {
                int p = im.getPixelRGBA(x, y);
                float v = (p >>> 24) == 0 ? 0F : (p & 255) / 255F;
                // 縁の外ほど濃い色。白へ飛ばすと、空の前で縁が消える
                int c = v < 0.45F ? mix(dark, main, v / 0.45F) : v < 0.8F ? mix(main, mix(main, bright, 0.7F), (v - 0.45F) / 0.35F) : mix(mix(main, bright, 0.7F), bright, (v - 0.8F) / 0.2F);
                int a = v <= 0F ? 0 : (int) (255F * Mth.clamp(0.16F + v * 1.25F, 0F, 1F));
                o.setPixelRGBA(x, y, a << 24 | (c & 255) << 16 | c & 0xFF00 | c >> 16 & 255); // NativeImage は ABGR
            }
            ResourceLocation id = NkId.of("dynamic/cloth_glow/" + mask.getPath().replaceAll("[^a-z0-9_]", "_") + "_" + (school == null ? "none" : school.getSerializedName()));
            Minecraft.getInstance().getTextureManager().register(id, new DynamicTexture(o));
            return id;
        });
    }

    private static int mix(int a, int b, float t) {
        t = Mth.clamp(t, 0F, 1F);
        return (int) Mth.lerp(t, a >> 16 & 255, b >> 16 & 255) << 16 | (int) Mth.lerp(t, a >> 8 & 255, b >> 8 & 255) << 8 | (int) Mth.lerp(t, a & 255, b & 255);
    }
}
