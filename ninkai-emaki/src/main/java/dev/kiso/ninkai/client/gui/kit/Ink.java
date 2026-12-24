package dev.kiso.ninkai.client.gui.kit;

import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.VertexFormat;
import java.util.Arrays;
import javax.annotation.Nullable;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.resources.ResourceLocation;
import org.joml.Matrix4f;
import org.lwjgl.opengl.GL11;

/**
 * 墨の描き手。絵と文字を溜めて、{@link #flush()} で「絵 → 外部アイコン → 文字の縁 → 文字」の順にまとめて描く。
 * 絵は1枚のアトラスなので、HUD全体でも描画命令は十数回で済む。
 *
 * <pre>{@code
 * Ink ink = Ink.on(guiGraphics);
 * ink.slice(PANEL, x, y, w, h, Kit.alpha(Kit.SUMI, 0.8F));
 * ink.text(InkFont.FUDE, "紅蓮大玉", x + 8, y + 14, 20, Kit.WASHI);
 * ink.flush();
 * }</pre>
 * 描画スレッド専用・1つを使い回す（毎フレームの生成物を出さないため）。
 */
public final class Ink {
    /** 1字ごとの動き。{@link #glyphs} で使う */
    @FunctionalInterface
    public interface GlyphMotion {
        void apply(int index, int count, Glyph g);
    }

    /** 動きの出力先。毎字ごとに初期値へ戻してから渡す */
    public static final class Glyph {
        public float dx, dy, scale, rot, alpha, reveal;

        void reset() {
            dx = dy = rot = 0F;
            scale = alpha = reveal = 1F;
        }
    }

    private static final Ink INSTANCE = new Ink();
    private static final int KIND_COLOR = 0, KIND_MASK = 1, KIND_ROUND = 2;

    private final ByteBufferBuilder shapeBytes = new ByteBufferBuilder(1 << 18);
    private final ByteBufferBuilder textBytes = new ByteBufferBuilder(1 << 17);
    private final Glyph glyph = new Glyph();
    private GuiGraphics gui;
    private final Matrix4f pose = new Matrix4f();
    private float guiScale = 1F;
    private float alpha = 1F;
    @Nullable private BufferBuilder shapes;

    // 直前の1枚だけに効く指定
    private float from;
    private float to = 1F;
    private int jag = 6;

    // 外部アイコン（1枚ずつ別画像）
    private final ResourceLocation[] iconTex = new ResourceLocation[64];
    private final float[] iconBox = new float[64 * 4];
    private final int[] iconColor = new int[64];
    private final Matrix4f[] iconPose = new Matrix4f[64];
    private int icons;

    // 文字の四角形。頂点8 + uv4 + 局所の原点/大きさは定数なので持たない
    private static final int TS = 12;
    private float[] tq = new float[TS * 256];
    private int[] tc = new int[256 * 2];
    private RenderType[] tp = new RenderType[256];
    private int tn;
    private int outlineColor;
    private float outlineWidth;
    private float reveal = 1F;
    private float dry;

    private Ink() {
        for (int i = 0; i < iconPose.length; i++) iconPose[i] = new Matrix4f();
    }

    /** この GuiGraphics へ描き始める。前の描き残しは無い前提 */
    public static Ink on(GuiGraphics g) {
        INSTANCE.gui = g;
        INSTANCE.pose.set(g.pose().last().pose());
        INSTANCE.guiScale = (float) Minecraft.getInstance().getWindow().getGuiScale();
        INSTANCE.alpha = 1F;
        INSTANCE.plain();
        return INSTANCE;
    }

    /** PoseStack を動かした後に呼ぶ（溜めた物は動く前の位置のまま描かれる） */
    public Ink pose() {
        pose.set(gui.pose().last().pose());
        return this;
    }

    /** 以後の全ての描画に掛かる濃さ */
    public Ink alpha(float a) {
        alpha = Math.min(1F, Math.max(0F, a));
        return this;
    }

    /** PoseStack を k 倍に拡大して描く時に呼ぶ。字の版と線の太さを、拡大後の画素に合わせる */
    public Ink zoom(float k) {
        guiScale *= k;
        return this;
    }

    public float alpha() {
        return alpha;
    }

    public GuiGraphics gui() {
        return gui;
    }

    /** 画面の1画素の大きさ（GUI単位）。細い線や縁取りの太さに使う */
    public float px() {
        return 1F / guiScale;
    }

    /** 画面の画素に揃える */
    public float snap(float v) {
        return Math.round(v * guiScale) / guiScale;
    }

    // ------------------------------------------------------------ 絵

    /** 次の1枚だけ、墨を to まで（0..1）走らせた所で止める */
    public Ink reveal(float to) {
        return reveal(0F, to, 6);
    }

    /** 次の1枚だけ、from〜to の区間を見せる。jag=縁の荒れ 0..100（棒は14前後が筆らしい） */
    public Ink reveal(float from, float to, int jag) {
        this.from = from;
        this.to = Math.min(1F, Math.max(0F, to));
        this.jag = jag;
        return this;
    }

    public void draw(Sprite s, float x, float y, float w, float h, int argb) {
        quad(s, x, y, x, y + h, x + w, y + h, x + w, y, s.u0(), s.v0(), s.u1(), s.v1(), argb);
        endOne();
    }

    /** 中心を指定して描く */
    public void center(Sprite s, float cx, float cy, float w, float h, int argb) {
        draw(s, cx - w / 2F, cy - h / 2F, w, h, argb);
    }

    /** 左右反転 */
    public void flipped(Sprite s, float x, float y, float w, float h, int argb) {
        quad(s, x, y, x, y + h, x + w, y + h, x + w, y, s.u1(), s.v0(), s.u0(), s.v1(), argb);
        endOne();
    }

    /** 中心まわりに回して描く。deg=時計回りの度 */
    public void rotated(Sprite s, float cx, float cy, float w, float h, float deg, int argb) {
        float r = (float) Math.toRadians(deg), c = (float) Math.cos(r), n = (float) Math.sin(r);
        float ax = w / 2F * c, ay = w / 2F * n, bx = -h / 2F * n, by = h / 2F * c;
        quad(s, cx - ax - bx, cy - ay - by, cx - ax + bx, cy - ay + by, cx + ax + bx, cy + ay + by, cx + ax - bx, cy + ay - by,
            s.u0(), s.v0(), s.u1(), s.v1(), argb);
        endOne();
    }

    /** 縁を伸ばさずに引き伸ばす（9分割） */
    public void slice(Sprite s, float x, float y, float w, float h, int argb) {
        slice(s, x, y, w, h, argb, 1F);
    }

    /** @param edge 縁の太さの倍率。小さな面では 0.5 などにして角が潰れるのを防ぐ */
    public void slice(Sprite s, float x, float y, float w, float h, int argb, float edge) {
        float k = Math.min(edge, Math.min(w / Math.max(1F, s.left() + s.right()), h / Math.max(1F, s.top() + s.bottom())));
        float l = s.left() * k, t = s.top() * k, r = s.right() * k, b = s.bottom() * k;
        float du = (s.u1() - s.u0()) / s.w(), dv = (s.v1() - s.v0()) / s.h();
        for (int i = 0; i < 3; i++) {
            float x0 = i == 0 ? x : i == 1 ? x + l : x + w - r, x1 = i == 0 ? x + l : i == 1 ? x + w - r : x + w;
            if (x1 - x0 < 1.0E-3F) continue;
            float u0 = i == 0 ? s.u0() : i == 1 ? s.u0() + s.left() * du : s.u1() - s.right() * du;
            float u1 = i == 0 ? s.u0() + s.left() * du : i == 1 ? s.u1() - s.right() * du : s.u1();
            for (int j = 0; j < 3; j++) {
                float y0 = j == 0 ? y : j == 1 ? y + t : y + h - b, y1 = j == 0 ? y + t : j == 1 ? y + h - b : y + h;
                if (y1 - y0 < 1.0E-3F) continue;
                float v0 = j == 0 ? s.v0() : j == 1 ? s.v0() + s.top() * dv : s.v1() - s.bottom() * dv;
                float v1 = j == 0 ? s.v0() + s.top() * dv : j == 1 ? s.v1() - s.bottom() * dv : s.v1();
                quad(s, x0, y0, x0, y1, x1, y1, x1, y0, u0, v0, u1, v1, argb);
            }
        }
        endOne();
    }

    /** 塗りつぶし */
    public void fill(float x, float y, float w, float h, int argb) {
        draw(KitSprites.white(), x, y, w, h, argb);
    }

    private void endOne() {
        from = 0F;
        to = 1F;
        jag = 6;
    }

    private void quad(Sprite s, float x0, float y0, float x1, float y1, float x2, float y2, float x3, float y3,
                      float u0, float v0, float u1, float v1, int argb) {
        int a = Math.round((argb >>> 24) * alpha);
        if (a <= 0) return;
        if (shapes == null) shapes = new BufferBuilder(shapeBytes, VertexFormat.Mode.QUADS, Kit.FORMAT);
        int c = a << 24 | argb & 0xFFFFFF;
        int p = Math.round(to * 1000F), k = s.mask() ? KIND_MASK | jag << 3 : KIND_COLOR, f = Math.round(from * 1000F);
        vertex(shapes, pose, x0, y0, u0, v0, c, p, k, f, 0);
        vertex(shapes, pose, x1, y1, u0, v1, c, p, k, f, 0);
        vertex(shapes, pose, x2, y2, u1, v1, c, p, k, f, 0);
        vertex(shapes, pose, x3, y3, u1, v0, c, p, k, f, 0);
    }

    private static void vertex(BufferBuilder b, Matrix4f m, float x, float y, float u, float v, int c, int p0, int p1, int a0, int a1) {
        b.addVertex(m, x, y, 0F).setColor(c).setUv(u, v).setUv1(p0, p1).setUv2(a0, a1);
    }

    /** 術のアイコンなど、アトラスの外の画像を丸く抜いて描く。tex は {@link MipTexture#icon} の戻り値 */
    public void roundIcon(ResourceLocation tex, float cx, float cy, float d, int argb) {
        if (icons == iconTex.length) flush();
        iconTex[icons] = tex;
        iconPose[icons].set(pose);
        iconBox[icons * 4] = cx - d / 2F;
        iconBox[icons * 4 + 1] = cy - d / 2F;
        iconBox[icons * 4 + 2] = d;
        iconColor[icons++] = Kit.alpha(argb, alpha);
    }

    // ------------------------------------------------------------ 文字

    /** 以後の文字に縁取りを付ける。width=GUI単位（0で無し） */
    public Ink outline(int argb, float width) {
        outlineColor = argb;
        outlineWidth = width;
        return this;
    }

    /** 以後の文字の筆の進み（0..1）と掠れ（0=無し、0.5=大筆の掠れ） */
    public Ink brush(float reveal, float dry) {
        this.reveal = reveal;
        this.dry = dry;
        return this;
    }

    /** 文字の指定を初期値へ */
    public Ink plain() {
        outlineWidth = 0F;
        reveal = 1F;
        dry = 0F;
        endOne();
        return this;
    }

    public float width(InkFont f, String s, float size) {
        return InkText.of(f, f.variant(size * guiScale), s).width / f.em * size;
    }

    /** 幅 max に収まる字の大きさ。長い英語名は小さくする */
    public float fit(InkFont f, String s, float size, float max) {
        float w = width(f, s, size);
        return w <= max ? size : size * max / w;
    }

    /** 左揃え。y は字の中心の高さ。戻り値は幅 */
    public float text(InkFont f, String s, float x, float y, float size, int argb) {
        InkText t = InkText.of(f, f.variant(size * guiScale), s);
        run(t, f, x, y, size, argb, null);
        return t.width / f.em * size;
    }

    public void textCenter(InkFont f, String s, float cx, float y, float size, int argb) {
        text(f, s, cx - width(f, s, size) / 2F, y, size, argb);
    }

    public void textRight(InkFont f, String s, float right, float y, float size, int argb) {
        text(f, s, right - width(f, s, size), y, size, argb);
    }

    /** 1字ずつ動かす（左揃え・yは字の中心） */
    public void glyphs(InkFont f, String s, float x, float y, float size, int argb, GlyphMotion motion) {
        run(InkText.of(f, f.variant(size * guiScale), s), f, x, y, size, argb, motion);
    }

    /** あらかじめ組んだ行（本文の折り返しなど）。size は1字の高さ */
    public void line(InkText t, InkFont f, float x, float y, float size, int argb) {
        run(t, f, x, y, size, argb, null);
    }

    private void run(InkText t, InkFont f, float x, float y, float size, int argb, @Nullable GlyphMotion motion) {
        float k = size / f.em;
        // 字の箱の中心が y に来るよう、フォントの描画基準へ直す
        float ox = x, oy = f == InkFont.BODY ? y - 4F * k : y - f.box * k / 2F + f.lift * k;
        if (f.crisp()) {
            ox = snap(ox);
            oy = snap(oy);
        }
        int white = argb & 0xFFFFFF;
        for (int i = 0; i < t.count; i++) {
            glyph.reset();
            if (motion != null) motion.apply(i, t.count, glyph);
            float a = (argb >>> 24) * alpha * glyph.alpha;
            if (a < 1F) continue;
            if (tn == tp.length) {
                tp = Arrays.copyOf(tp, tn * 2);
                tc = Arrays.copyOf(tc, tc.length * 2);
                tq = Arrays.copyOf(tq, tq.length * 2);
            }
            int src = i * InkText.STRIDE, dst = tn * TS;
            float cx = 0F, cy = 0F;
            boolean moved = glyph.scale != 1F || glyph.rot != 0F;
            if (moved) {
                cx = (t.quads[src] + t.quads[src + 4]) / 2F;
                cy = (t.quads[src + 1] + t.quads[src + 5]) / 2F;
            }
            float cos = moved ? (float) Math.cos(Math.toRadians(glyph.rot)) * glyph.scale : 1F;
            float sin = moved ? (float) Math.sin(Math.toRadians(glyph.rot)) * glyph.scale : 0F;
            for (int v = 0; v < 4; v++) {
                float px = t.quads[src + v * 2], py = t.quads[src + v * 2 + 1];
                if (moved) {
                    float rx = px - cx, ry = py - cy;
                    px = cx + rx * cos - ry * sin;
                    py = cy + rx * sin + ry * cos;
                }
                px = ox + px * k + glyph.dx;
                py = oy + py * k + glyph.dy;
                tq[dst + v * 2] = pose.m00() * px + pose.m10() * py + pose.m30();
                tq[dst + v * 2 + 1] = pose.m01() * px + pose.m11() * py + pose.m31();
            }
            System.arraycopy(t.quads, src + 8, tq, dst + 8, 4);
            int own = t.color[i];
            int rgb = (own & 0xFFFFFF) == 0xFFFFFF ? white : own & 0xFFFFFF;
            tc[tn * 2] = Math.round(a) << 24 | rgb;
            tc[tn * 2 + 1] = Math.round(Math.min(1F, reveal * glyph.reveal) * 1000F) | Math.round(dry * 1000F) << 16;
            tp[tn] = t.page[i];
            tn++;
            if (outlineWidth > 0F) outlineOf(tn - 1);
        }
    }

    // 縁取りは同じ四角形をずらして重ねる。溜め先は本体と同じ並びで、印（最上位ビット）で先に描く
    private int[] ol = new int[256 * 2];
    private float[] ow = new float[256];
    private int on;

    private void outlineOf(int index) {
        if (on == ow.length) {
            ow = Arrays.copyOf(ow, on * 2);
            ol = Arrays.copyOf(ol, ol.length * 2);
        }
        ol[on * 2] = index;
        float a = (tc[index * 2] >>> 24) / 255F;
        ol[on * 2 + 1] = Kit.alpha(outlineColor, a * a);
        ow[on++] = outlineWidth * pose.m00();
    }

    // ------------------------------------------------------------ 出力

    /** 溜めた物を描く。層を分けたい所（後ろの文字の上に絵を重ねる等）でも呼ぶ */
    public void flush() {
        if (shapes == null && icons == 0 && tn == 0) return;
        if (Kit.shapes == null || Kit.text == null) {
            shapes = null;
            icons = tn = on = 0;
            return;
        }
        gui.flush();
        float z = pose.m32();
        RenderSystem.enableBlend();
        RenderSystem.blendFunc(GlStateManager.SourceFactor.ONE, GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA);
        RenderSystem.setShaderTexture(1, Kit.ATLAS);
        if (shapes != null) {
            MeshData mesh = shapes.build();
            shapes = null;
            RenderSystem.setShaderTexture(0, Kit.ATLAS);
            upload(Kit.shapes, mesh);
        }
        for (int i = 0; i < icons; i++) {
            RenderSystem.setShaderTexture(0, iconTex[i]);
            BufferBuilder b = new BufferBuilder(shapeBytes, VertexFormat.Mode.QUADS, Kit.FORMAT);
            float x = iconBox[i * 4], y = iconBox[i * 4 + 1], d = iconBox[i * 4 + 2];
            vertex(b, iconPose[i], x, y, 0, 0, iconColor[i], 1000, KIND_ROUND, 0, 0);
            vertex(b, iconPose[i], x, y + d, 0, 1, iconColor[i], 1000, KIND_ROUND, 0, 1000);
            vertex(b, iconPose[i], x + d, y + d, 1, 1, iconColor[i], 1000, KIND_ROUND, 1000, 1000);
            vertex(b, iconPose[i], x + d, y, 1, 0, iconColor[i], 1000, KIND_ROUND, 1000, 0);
            upload(Kit.shapes, b.build());
        }
        icons = 0;
        if (tn > 0) {
            if (on > 0) texts(true, z);
            texts(false, z);
            tn = on = 0;
        }
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableBlend();
        shapeBytes.discard();
        textBytes.discard();
    }

    private void texts(boolean outline, float z) {
        int n = outline ? on : tn;
        // 頁ごとにまとめて描く。頁は多くて十数枚なので、描いた物に印を付けながら順に拾う
        for (int start = 0; start < n; start++) {
            RenderType page = tp[outline ? ol[start * 2] : start];
            boolean seen = false;
            for (int i = 0; i < start && !seen; i++) seen = tp[outline ? ol[i * 2] : i] == page;
            if (seen) continue;
            BufferBuilder b = new BufferBuilder(textBytes, VertexFormat.Mode.QUADS, Kit.FORMAT);
            for (int i = start; i < n; i++) {
                int g = outline ? ol[i * 2] : i;
                if (tp[g] != page) continue;
                if (!outline) {
                    glyphQuad(b, g, 0F, 0F, z, tc[g * 2]);
                } else {
                    float w = ow[i], d = w * 0.7071F;
                    int c = ol[i * 2 + 1];
                    glyphQuad(b, g, -w, 0F, z, c);
                    glyphQuad(b, g, w, 0F, z, c);
                    glyphQuad(b, g, 0F, -w, z, c);
                    glyphQuad(b, g, 0F, w, z, c);
                    if (w * guiScale > 1.2F) {
                        glyphQuad(b, g, -d, -d, z, c);
                        glyphQuad(b, g, d, -d, z, c);
                        glyphQuad(b, g, -d, d, z, c);
                        glyphQuad(b, g, d, d, z, c);
                    }
                }
            }
            page.setupRenderState();
            boolean smooth = InkText.smooth(page);
            if (smooth) {
                RenderSystem.bindTexture(RenderSystem.getShaderTexture(0));
                RenderSystem.texParameter(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_LINEAR);
                RenderSystem.texParameter(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_LINEAR);
            }
            RenderSystem.enableBlend();
            RenderSystem.blendFunc(GlStateManager.SourceFactor.ONE, GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA);
            RenderSystem.setShaderTexture(1, Kit.ATLAS);
            Kit.text.safeGetUniform("Smooth").set(smooth ? 1F : 0F);
            upload(Kit.text, b.build());
            page.clearRenderState();
        }
    }

    private void glyphQuad(BufferBuilder b, int g, float dx, float dy, float z, int color) {
        int o = g * TS, par = tc[g * 2 + 1], r = par & 0xFFFF, d = par >>> 16;
        float u0 = tq[o + 8], v0 = tq[o + 9], u1 = tq[o + 10], v1 = tq[o + 11];
        b.addVertex(tq[o] + dx, tq[o + 1] + dy, z).setColor(color).setUv(u0, v0).setUv1(r, d).setUv2(0, 0);
        b.addVertex(tq[o + 2] + dx, tq[o + 3] + dy, z).setColor(color).setUv(u0, v1).setUv1(r, d).setUv2(0, 1000);
        b.addVertex(tq[o + 4] + dx, tq[o + 5] + dy, z).setColor(color).setUv(u1, v1).setUv1(r, d).setUv2(1000, 1000);
        b.addVertex(tq[o + 6] + dx, tq[o + 7] + dy, z).setColor(color).setUv(u1, v0).setUv1(r, d).setUv2(1000, 0);
    }

    private static void upload(ShaderInstance shader, @Nullable MeshData mesh) {
        if (mesh == null) return;
        shader.safeGetUniform("NoiseRect").set(Kit.noiseU, Kit.noiseV, Kit.noiseW, Kit.noiseH);
        RenderSystem.setShader(shader == Kit.shapes ? SHAPES : TEXT);
        BufferUploader.drawWithShader(mesh);
    }

    private static final java.util.function.Supplier<ShaderInstance> SHAPES = () -> Kit.shapes;
    private static final java.util.function.Supplier<ShaderInstance> TEXT = () -> Kit.text;
}
