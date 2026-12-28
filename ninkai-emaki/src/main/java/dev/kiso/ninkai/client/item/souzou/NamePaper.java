package dev.kiso.ninkai.client.item.souzou;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.platform.TextureUtil;
import dev.kiso.ninkai.Ninkai;
import dev.kiso.ninkai.jutsu.Jutsu;
import dev.kiso.ninkai.jutsu.NkJutsu;
import dev.kiso.ninkai.jutsu.School;
import dev.kiso.ninkai.util.NkId;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.ByteBuffer;
import java.nio.IntBuffer;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import javax.annotation.Nullable;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.AbstractTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.util.Mth;
import org.lwjgl.opengl.GL11C;
import org.lwjgl.opengl.GL30C;
import org.lwjgl.stb.STBTTFontinfo;
import org.lwjgl.stb.STBTruetype;
import org.lwjgl.system.MemoryStack;
import org.lwjgl.system.MemoryUtil;

/**
 * 大絵巻の紙に書く字。いま在るすべての術の名を、筆の字体から縦書きに起こす（術が増えれば行も増える）。
 * 1枚=輪ひとつ分。明るさ=墨の濃さ（1=芯、低い所=紙へのにじみ）、色は塗る側の階段が決める。裏の作業で書き、書き終えたら画面へ渡す。
 */
final class NamePaper {
    static final int W = 4096, H = 256;
    /** 字の行の下端と、印の上端（紙の高さ 0..1） */
    static final float TEXT = 200F / H, SEAL = 206F / H;
    private static final int BODY = 200;
    /** 使い終えてから片づけるまで */
    private static final long KEEP = 20_000;

    /** 1行。u0..u1 は輪の上の場所（右の行が先）。jutsu が無ければ系統の題 */
    record Column(@Nullable Jutsu jutsu, School school, float u0, float u1) {}

    /** 系統ひとつ分の続き */
    record Span(School school, float u0, float u1, List<Column> columns) {}

    static final class Ring {
        final List<Span> spans = new ArrayList<>();
        ResourceLocation texture;
    }

    @Nullable private static NamePaper all, one;
    @Nullable private static ResourceLocation washi, kaiden;

    final List<Ring> rings = new ArrayList<>();
    @Nullable final School only;
    private final List<NativeImage> images = new ArrayList<>();
    private volatile boolean written;
    private boolean ready;
    private long used = Util.getMillis();

    private NamePaper(@Nullable School only) {
        this.only = only;
        if (only != null) {
            Ring r = new Ring();
            List<Jutsu> list = NkJutsu.bySchool(only);
            int copies = Math.max(1, Math.round(46F / (list.size() + 2)));
            List<List<Jutsu>> parts = new ArrayList<>();
            List<School> of = new ArrayList<>();
            for (int i = 0; i < copies; i++) {
                parts.add(list);
                of.add(only);
            }
            lay(r, of, parts);
            rings.add(r);
            return;
        }
        for (int k = 0; k < 3; k++) {
            Ring r = new Ring();
            List<School> of = new ArrayList<>(School.OPEN.subList(Math.min(k * 5, School.OPEN.size()), k == 2 ? School.OPEN.size() : Math.min(k * 5 + 5, School.OPEN.size())));
            if (k == 2) of.add(School.HIDEN);
            List<List<Jutsu>> parts = new ArrayList<>();
            for (School s : of) parts.add(NkJutsu.bySchool(s));
            lay(r, of, parts);
            rings.add(r);
        }
    }

    /** 行を右から左へ割り付ける。題は1行半を取る */
    private static void lay(Ring r, List<School> of, List<List<Jutsu>> parts) {
        float n = 0;
        for (List<Jutsu> p : parts) n += p.size() + 2F;
        float at = 1;
        for (int i = 0; i < of.size(); i++) {
            School s = of.get(i);
            List<Column> cols = new ArrayList<>();
            float from = at;
            at -= 1.5F / n;
            cols.add(new Column(null, s, at, from));
            for (Jutsu j : parts.get(i)) {
                cols.add(new Column(j, s, at - 1 / n, at));
                at -= 1 / n;
            }
            at -= 0.5F / n;
            r.spans.add(new Span(s, Math.max(0, at), from, cols));
        }
    }

    // ------------------------------------------------------------ 借りる・返す

    /** 書き始める（もう在ればそれを使う）。描く前に {@link #ready} を確かめること */
    static NamePaper of(@Nullable School only) {
        NamePaper p = only == null ? all : one;
        if (p == null || p.only != only) {
            if (p != null) p.free();
            p = new NamePaper(only);
            if (only == null) all = p;
            else one = p;
            NamePaper q = p;
            Util.backgroundExecutor().execute(q::write);
        }
        p.used = Util.getMillis();
        return p;
    }

    boolean ready() {
        used = Util.getMillis();
        if (ready) return true;
        if (!written) return false;
        for (int i = 0; i < images.size(); i++) {
            ResourceLocation id = NkId.of("souzou_names_" + (only == null ? "all_" : "one_") + i);
            Minecraft.getInstance().getTextureManager().register(id, new Mipped(images.get(i)));
            rings.get(i).texture = id;
        }
        images.clear();
        return ready = true;
    }

    /** 毎tick。しばらく使わなければ片づける */
    static void sweep() {
        long now = Util.getMillis();
        if (all != null && now - all.used > KEEP && all.free()) all = null;
        if (one != null && now - one.used > KEEP && one.free()) one = null;
    }

    private boolean free() {
        if (!written) return false;
        images.forEach(NativeImage::close);
        images.clear();
        for (Ring r : rings) if (r.texture != null) Minecraft.getInstance().getTextureManager().release(r.texture);
        return true;
    }

    /** 和紙（横に続く） */
    static ResourceLocation washi() {
        return washi != null ? washi : (washi = load("washi", true));
    }

    static ResourceLocation kaiden() {
        return kaiden != null ? kaiden : (kaiden = load("kaiden", false));
    }

    private static final java.util.Map<String, ResourceLocation> JI = new java.util.HashMap<>();

    /** 宙に立てる大きな一字（{@code textures/souzou/ji_<名>.png}） */
    static ResourceLocation ji(String name) {
        return JI.computeIfAbsent(name, k -> load("ji_" + k, false));
    }

    /** 資源を読み直した時 */
    static void forget() {
        JI.clear();
        washi = kaiden = null;
    }

    private static ResourceLocation load(String name, boolean repeat) {
        ResourceLocation id = NkId.of("souzou_" + name);
        try (InputStream in = Minecraft.getInstance().getResourceManager().open(NkId.of("textures/souzou/" + name + ".png"))) {
            Minecraft.getInstance().getTextureManager().register(id, new Mipped(NativeImage.read(in)));
        } catch (Exception e) {
            Ninkai.LOG.error("大絵巻の絵が読めない: {}", name, e);
        }
        return id;
    }

    /** 遠目にちらつかないよう、縮小用の段を持つ1枚絵 */
    private static final class Mipped extends AbstractTexture {
        Mipped(NativeImage im) {
            int levels = 5;
            TextureUtil.prepareImage(getId(), levels, im.getWidth(), im.getHeight());
            bind();
            im.upload(0, 0, 0, 0, 0, im.getWidth(), im.getHeight(), true, false, true, true);
            bind();
            GL30C.glGenerateMipmap(GL11C.GL_TEXTURE_2D);
            setFilter(true, true);
            GL11C.glTexParameteri(GL11C.GL_TEXTURE_2D, GL11C.GL_TEXTURE_WRAP_S, GL11C.GL_REPEAT);
        }

        @Override
        public void load(ResourceManager m) {}
    }

    // ------------------------------------------------------------ 書く（裏の作業）

    private void write() {
        ByteBuffer font = null;
        try (STBTTFontinfo info = STBTTFontinfo.malloc()) {
            ResourceManager rm = Minecraft.getInstance().getResourceManager();
            byte[] b;
            try (InputStream in = rm.open(NkId.of("font/fude.ttf"))) {
                b = in.readAllBytes();
            }
            font = MemoryUtil.memAlloc(b.length).put(b).flip();
            if (!STBTruetype.stbtt_InitFont(info, font)) throw new IllegalStateException("fude.ttf");
            JsonObject names;
            try (InputStreamReader in = new InputStreamReader(rm.open(NkId.of("lang/ja_jp.json")), StandardCharsets.UTF_8)) {
                names = JsonParser.parseReader(in).getAsJsonObject();
            }
            for (Ring r : rings) images.add(sheet(r, info, names));
        } catch (Exception e) {
            Ninkai.LOG.error("大絵巻に字を書けない", e);
            images.forEach(NativeImage::close);
            images.clear();
            for (Ring r : rings) images.add(new NativeImage(NativeImage.Format.RGBA, 16, 16, true));
        } finally {
            if (font != null) MemoryUtil.memFree(font);
            written = true;
        }
    }

    private static String name(JsonObject names, String key, String fallback) {
        return names.has(key) ? names.get(key).getAsString() : fallback;
    }

    private static NativeImage sheet(Ring r, STBTTFontinfo info, JsonObject names) {
        float[] ink = new float[W * H], plate = new float[W * H];
        for (Span s : r.spans) {
            for (Column c : s.columns) {
                float cx = (c.u0 + c.u1) * 0.5F * W, w = (c.u1 - c.u0) * W;
                String t = c.jutsu == null ? name(names, "school.ninkai." + s.school.getSerializedName(), s.school.kanji) : name(names, c.jutsu.langKey(), "");
                int n = t.codePointCount(0, t.length());
                if (n == 0) continue;
                float size = Math.min(w * (c.jutsu == null ? 0.96F : 0.90F), BODY / (float) n * 0.98F), step = Math.min(size * 1.02F, BODY / (float) n);
                if (c.jutsu == null) step = Math.min(size * 1.12F, BODY / (float) n);
                float y = 6 + (c.jutsu == null ? (BODY - step * n) / 2 : 0) + step / 2;
                for (int cp : t.codePoints().toArray()) {
                    glyph(ink, info, cp, cx, y, size);
                    y += step;
                }
                seal(plate, info, s.school.kanji.codePointAt(0), cx, 229, c.jutsu == null ? 44 : 34);
            }
        }
        float[] halo = blur(blur(ink, 3), 3);
        NativeImage im = new NativeImage(NativeImage.Format.RGBA, W, H, true);
        for (int y = 0; y < H; y++) {
            for (int x = 0; x < W; x++) {
                int i = y * W + x;
                float lum, a;
                if (y >= 204) {
                    a = Math.min(1, plate[i]);
                    lum = plate[i] > 1 ? Math.min(1, 0.36F + (plate[i] - 1) * 0.64F) : 0.36F;
                } else {
                    // 墨の芯と、紙の繊維に沿ったにじみ
                    float core = ink[i], bleed = Math.min(1, halo[i] * 1.5F) * (0.55F + 0.45F * grain(x, y));
                    a = Math.max(core, bleed * 0.62F);
                    lum = Mth.lerp(core, 0.10F + 0.25F * bleed, 0.78F + 0.22F * grain(x / 3, y / 9));
                }
                int l = (int) (lum * 255);
                im.setPixelRGBA(x, y, (int) (a * 255) << 24 | l << 16 | l << 8 | l);
            }
        }
        return im;
    }

    private static float grain(int x, int y) {
        int h = x * 374761393 + y * 668265263;
        h = (h ^ h >>> 13) * 1274126177;
        return ((h ^ h >>> 16) & 255) / 255F;
    }

    private static float[] blur(float[] a, int r) {
        float[] b = new float[a.length], c = new float[a.length];
        float k = 1F / (2 * r + 1);
        for (int y = 0; y < H; y++) {
            float s = 0;
            for (int x = -r; x < W + r; x++) {
                if (x + r < W) s += a[y * W + x + r];
                if (x - r - 1 >= 0) s -= a[y * W + x - r - 1];
                if (x >= 0 && x < W) b[y * W + x] = s * k;
            }
        }
        for (int x = 0; x < W; x++) {
            float s = 0;
            for (int y = -r; y < H + r; y++) {
                if (y + r < H) s += b[(y + r) * W + x];
                if (y - r - 1 >= 0) s -= b[(y - r - 1) * W + x];
                if (y >= 0 && y < H) c[y * W + x] = s * k;
            }
        }
        return c;
    }

    /** 1字を (cx,cy) を中心に。長音は縦に寝かせ直す */
    private static void glyph(float[] out, STBTTFontinfo info, int cp, float cx, float cy, float size) {
        if (STBTruetype.stbtt_FindGlyphIndex(info, cp) == 0) return;
        boolean turn = cp == 'ー' || cp == '〜';
        float k = STBTruetype.stbtt_ScaleForPixelHeight(info, size * 1.12F);
        try (MemoryStack st = MemoryStack.stackPush()) {
            IntBuffer w = st.mallocInt(1), h = st.mallocInt(1), ox = st.mallocInt(1), oy = st.mallocInt(1);
            ByteBuffer g = STBTruetype.stbtt_GetCodepointBitmap(info, k, k, cp, w, h, ox, oy);
            if (g == null) return;
            int gw = w.get(0), gh = h.get(0), tw = turn ? gh : gw, th = turn ? gw : gh;
            // 小さな仮名は右上へ寄せる
            float nudge = "ャュョッァィゥェォゃゅょっ".indexOf(cp) >= 0 ? size * 0.12F : 0;
            int x0 = Math.round(cx - tw / 2F + nudge), y0 = Math.round(cy - th / 2F - nudge);
            for (int y = 0; y < th; y++) {
                for (int x = 0; x < tw; x++) {
                    int px = x0 + x, py = y0 + y;
                    if (px < 0 || px >= W || py < 0 || py >= 204) continue;
                    int v = (turn ? g.get((gh - 1 - x) * gw + y) : g.get(y * gw + x)) & 255;
                    out[py * W + px] = Math.max(out[py * W + px], v / 255F);
                }
            }
            STBTruetype.stbtt_FreeBitmap(g);
        }
    }

    /** 系統の角印。字は白く抜く（1 を超えた分が字） */
    private static void seal(float[] out, STBTTFontinfo info, int cp, float cx, float cy, float size) {
        float h = size / 2;
        for (int y = (int) (cy - h) - 1; y <= cy + h + 1; y++) {
            for (int x = (int) (cx - h) - 1; x <= cx + h + 1; x++) {
                if (x < 0 || x >= W || y < 204 || y >= H) continue;
                float dx = Math.max(0, Math.abs(x - cx) - h + 5), dy = Math.max(0, Math.abs(y - cy) - h + 5), d = 5 - (float) Math.sqrt(dx * dx + dy * dy);
                out[y * W + x] = Mth.clamp(d + 0.5F + (grain(x / 2, y / 2) - 0.5F), 0, 1);
            }
        }
        // 印の字は本文と同じ筆で小さく
        if (STBTruetype.stbtt_FindGlyphIndex(info, cp) == 0) return;
        float k = STBTruetype.stbtt_ScaleForPixelHeight(info, size * 0.98F);
        try (MemoryStack st = MemoryStack.stackPush()) {
            IntBuffer w = st.mallocInt(1), hh = st.mallocInt(1), ox = st.mallocInt(1), oy = st.mallocInt(1);
            ByteBuffer b = STBTruetype.stbtt_GetCodepointBitmap(info, k, k, cp, w, hh, ox, oy);
            if (b == null) return;
            int gw = w.get(0), gh = hh.get(0), x0 = Math.round(cx - gw / 2F), y0 = Math.round(cy - gh / 2F);
            for (int y = 0; y < gh; y++) {
                for (int x = 0; x < gw; x++) {
                    int px = x0 + x, py = y0 + y, i = py * W + px;
                    if (px >= 0 && px < W && py >= 204 && py < H && out[i] > 0.5F) out[i] = 1 + (b.get(y * gw + x) & 255) / 255F;
                }
            }
            STBTruetype.stbtt_FreeBitmap(b);
        }
    }
}
