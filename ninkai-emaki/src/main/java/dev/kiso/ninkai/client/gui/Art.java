package dev.kiso.ninkai.client.gui;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import dev.kiso.ninkai.client.gui.kit.Ink;
import dev.kiso.ninkai.client.gui.kit.Kit;
import dev.kiso.ninkai.client.gui.kit.MipTexture;
import dev.kiso.ninkai.util.NkId;
import java.util.HashMap;
import java.util.Map;
import javax.annotation.Nullable;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.resources.ResourceLocation;
import org.joml.Matrix4f;

/** 画面専用の大きな絵（textures/gui/screen/*.png）の描き手。溜めてある墨を先に流してから描くので、呼んだ順に重なる。 */
final class Art {
    private static final Map<String, ResourceLocation> TEX = new HashMap<>();
    private static int epoch = -1;

    private Art() {}

    @Nullable
    private static ResourceLocation tex(String name) {
        if (epoch != Kit.epoch()) {
            epoch = Kit.epoch();
            TEX.clear();
        }
        return TEX.computeIfAbsent(name, n -> MipTexture.icon(NkId.of("textures/gui/screen/" + n + ".png")));
    }

    static void draw(Ink ink, String name, float x, float y, float w, float h, int argb) {
        draw(ink, name, x, y, w, h, 0F, 0F, 1F, 1F, argb);
    }

    static void draw(Ink ink, String name, float x, float y, float w, float h, float u0, float v0, float u1, float v1, int argb) {
        BufferBuilder b = begin(ink, name);
        if (b == null) return;
        quad(b, ink.gui().pose().last().pose(), x, y, w, h, u0, v0, u1, v1, Kit.alpha(argb, ink.alpha()));
        end(b);
    }

    /** 横に継ぎ目なく並べる。tile=絵1枚ぶんの幅、shift=左へずらす量（どちらもGUI単位） */
    static void tile(Ink ink, String name, float x, float y, float w, float h, float tile, float shift, float v0, float v1, int argb) {
        tile(ink, name, x, y, w, h, tile, shift, 0F, 1F, v0, v1, argb);
    }

    static void tile(Ink ink, String name, float x, float y, float w, float h, float tile, float shift, float ua, float ub, float v0, float v1, int argb) {
        BufferBuilder b = w <= 0F ? null : begin(ink, name);
        if (b == null) return;
        Matrix4f m = ink.gui().pose().last().pose();
        int c = Kit.alpha(argb, ink.alpha());
        float off = shift % tile;
        if (off < 0F) off += tile;
        for (float at = x - off; at < x + w; at += tile) {
            float a = Math.max(at, x), z = Math.min(at + tile, x + w);
            if (z <= a) continue;
            quad(b, m, a, y, z - a, h, ua + (ub - ua) * (a - at) / tile, v0, ua + (ub - ua) * (z - at) / tile, v1, c);
        }
        end(b);
    }

    /** 縁を伸ばさない9分割。tw,th=絵の画素数、edge=縁の画素数、k=縁の1画素を何GUI単位で描くか */
    static void nine(Ink ink, String name, float x, float y, float w, float h, float tw, float th, float edge, float k, int argb) {
        BufferBuilder b = begin(ink, name);
        if (b == null) return;
        Matrix4f m = ink.gui().pose().last().pose();
        int c = Kit.alpha(argb, ink.alpha());
        float e = Math.min(edge * k, Math.min(w, h) / 2F), eu = edge / tw, ev = edge / th;
        // 中ほどは絵の比率を保って切り出し、紙の繊維が引き伸ばされないようにする
        float mu = Math.min(1F - eu * 2F, (w - e * 2F) / k / tw), mv = Math.min(1F - ev * 2F, (h - e * 2F) / k / th);
        float[] xs = {x, x + e, x + w - e, x + w}, ys = {y, y + e, y + h - e, y + h};
        float[][] us = {{0F, eu}, {eu, eu + mu}, {1F - eu, 1F}}, vs = {{0F, ev}, {ev, ev + mv}, {1F - ev, 1F}};
        for (int i = 0; i < 3; i++) for (int j = 0; j < 3; j++) {
            quad(b, m, xs[i], ys[j], xs[i + 1] - xs[i], ys[j + 1] - ys[j], us[i][0], vs[j][0], us[i][1], vs[j][1], c);
        }
        end(b);
    }

    /** 縦のぼかし（上の色 → 下の色） */
    static void shade(Ink ink, float x, float y, float w, float h, int top, int bottom) {
        ink.flush();
        ink.gui().flush();
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.setShader(GameRenderer::getPositionColorShader);
        BufferBuilder b = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
        Matrix4f m = ink.gui().pose().last().pose();
        int a = Kit.alpha(top, ink.alpha()), z = Kit.alpha(bottom, ink.alpha());
        b.addVertex(m, x, y, 0F).setColor(a);
        b.addVertex(m, x, y + h, 0F).setColor(z);
        b.addVertex(m, x + w, y + h, 0F).setColor(z);
        b.addVertex(m, x + w, y, 0F).setColor(a);
        BufferUploader.drawWithShader(b.buildOrThrow());
    }

    @Nullable
    private static BufferBuilder begin(Ink ink, String name) {
        ink.flush();
        ResourceLocation t = tex(name);
        if (t == null) return null;
        ink.gui().flush();
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.setShaderTexture(0, t);
        RenderSystem.setShader(GameRenderer::getPositionTexColorShader);
        return Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);
    }

    private static void end(BufferBuilder b) {
        var mesh = b.build();
        if (mesh != null) BufferUploader.drawWithShader(mesh);
    }

    private static void quad(BufferBuilder b, Matrix4f m, float x, float y, float w, float h, float u0, float v0, float u1, float v1, int c) {
        b.addVertex(m, x, y, 0F).setUv(u0, v0).setColor(c);
        b.addVertex(m, x, y + h, 0F).setUv(u0, v1).setColor(c);
        b.addVertex(m, x + w, y + h, 0F).setUv(u1, v1).setColor(c);
        b.addVertex(m, x + w, y, 0F).setUv(u1, v0).setColor(c);
    }
}
