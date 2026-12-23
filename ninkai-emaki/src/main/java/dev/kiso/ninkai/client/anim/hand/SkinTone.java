package dev.kiso.ninkai.client.anim.hand;

import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderSystem;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.ResourceLocation;
import org.lwjgl.opengl.GL11;

/** プレイヤーのスキン画像から手の肌と袖の色を拾う。スキンごとに1回だけ読む */
public record SkinTone(int skin, int sleeve, int nail) {
    private static final Map<ResourceLocation, SkinTone> CACHE = new HashMap<>();
    /** 手の絵の肌は 0.92 の明るさで描いてある */
    private static final float PAINTED = 0.92F;
    private static final SkinTone FALLBACK = make(0xD6A07C, 0x2C3454);

    public static SkinTone of(ResourceLocation texture) {
        return CACHE.computeIfAbsent(texture, SkinTone::read);
    }

    public static void clear() {
        CACHE.clear();
    }

    private static SkinTone make(int skin, int sleeve) {
        int nail = 0, tone = 0;
        int[] pale = {255, 222, 209};
        for (int i = 0; i < 3; i++) {
            int c = skin >> (16 - i * 8) & 255, lit = Math.min(255, Math.round(c / PAINTED));
            tone = tone << 8 | lit;
            nail = nail << 8 | Math.min(255, Math.round(lit * 0.55F + pale[i] * 0.45F));
        }
        return new SkinTone(tone, sleeve, nail);
    }

    private static SkinTone read(ResourceLocation texture) {
        RenderSystem.assertOnRenderThread();
        Minecraft.getInstance().getTextureManager().getTexture(texture).bind();
        int w = GlStateManager._getTexLevelParameter(GL11.GL_TEXTURE_2D, 0, GL11.GL_TEXTURE_WIDTH), h = GlStateManager._getTexLevelParameter(GL11.GL_TEXTURE_2D, 0, GL11.GL_TEXTURE_HEIGHT);
        if (w < 64 || h < 32) return FALLBACK;
        try (NativeImage img = new NativeImage(w, h, false)) {
            img.downloadTexture(0, false);
            int k = w / 64;
            int skin = average(img, 44 * k, 29 * k, 4 * k, 3 * k), sleeve = average(img, 44 * k, 24 * k, 4 * k, 3 * k);
            return skin < 0 ? FALLBACK : make(skin, sleeve < 0 ? skin : sleeve);
        }
    }

    private static int average(NativeImage img, int x0, int y0, int w, int h) {
        long r = 0, g = 0, b = 0, n = 0;
        for (int y = y0; y < y0 + h; y++) for (int x = x0; x < x0 + w; x++) {
            int c = img.getPixelRGBA(x, y); // ABGR
            if ((c >>> 24) < 128) continue;
            r += c & 255;
            g += c >> 8 & 255;
            b += c >> 16 & 255;
            n++;
        }
        return n == 0 ? -1 : (int) (r / n) << 16 | (int) (g / n) << 8 | (int) (b / n);
    }
}
