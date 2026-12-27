package dev.kiso.ninkai.client.fx;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.logging.LogUtils;
import dev.kiso.ninkai.Ninkai;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.ByteBuffer;
import java.nio.IntBuffer;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import javax.annotation.Nullable;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.util.GsonHelper;
import org.lwjgl.opengl.GL11C;
import org.lwjgl.opengl.GL12C;
import org.lwjgl.opengl.GL14C;
import org.lwjgl.opengl.GL30C;
import org.lwjgl.stb.STBImage;
import org.lwjgl.system.MemoryStack;
import org.lwjgl.system.MemoryUtil;
import org.slf4j.Logger;

/**
 * エフェクト画像の読み込み。スプライトは 2048² の層、敷き詰め模様は 256² の層としてそれぞれ1つの配列テクスチャに積む。
 * こうすると全エフェクトを1回の描画で出せる。
 */
public final class FxTextures {
    private static final Logger LOG = LogUtils.getLogger();
    static final int PAGE = 2048;
    static final int TILE = 256;
    private static final int PAD = 4;
    private static final Map<String, FxSprite> SPRITES = new HashMap<>();
    private static final Map<String, Integer> TILES = new HashMap<>();
    private static final Set<String> WARNED = new HashSet<>();
    static int spriteTex, tileTex, rampTex;
    /** 標準の雑音の層。無ければ手続きで作った物 */
    static int noiseLayer;

    private FxTextures() {}

    /** 例: {@code FxTextures.sprite("flame_burst")}。呼ぶのは読み込み前でもよい */
    public static FxSprite sprite(String name) {
        return SPRITES.computeIfAbsent(name, FxSprite::new);
    }

    public static boolean has(String name) {
        FxSprite s = SPRITES.get(name);
        return s != null && s.ready;
    }

    public static boolean hasTile(String name) {
        return TILES.containsKey(name);
    }

    static int tile(String name) {
        Integer l = TILES.get(name);
        if (l == null) {
            if (!TILES.isEmpty() && WARNED.add(name)) LOG.warn("ninkai: FXタイル {} が無いので雑音で代用します", name);
            return noiseLayer;
        }
        return l;
    }

    static void warnMissing(FxSprite s) {
        if (!TILES.isEmpty() && WARNED.add(s.name)) LOG.warn("ninkai: FX画像 {} が無いので光の玉で代用します", s.name);
    }

    static Set<String> names() {
        Set<String> out = new java.util.TreeSet<>();
        SPRITES.forEach((k, v) -> { if (v.ready) out.add(k); });
        return out;
    }

    static Set<String> tileNames() {
        return new java.util.TreeSet<>(TILES.keySet());
    }

    // ------------------------------------------------------------ 読み込み（別スレッド）

    private static final class Sheet {
        String name;
        int w, h, cols = 1, rows = 1, frames = 1;
        float fps = 20;
        boolean loop, color, linear;
        ByteBuffer px;
        int x0, y0, x1, y1; // コマ内の余白を除いた範囲
        int[] fx, fy, fl;
    }

    static final class Prepared {
        final List<Sheet> sprites = new ArrayList<>();
        final List<Sheet> tiles = new ArrayList<>();
        int layers;

        void free() {
            sprites.forEach(s -> STBImage.stbi_image_free(s.px));
            tiles.forEach(s -> STBImage.stbi_image_free(s.px));
        }
    }

    static Prepared prepare(ResourceManager rm) {
        Prepared p = new Prepared();
        for (Map.Entry<ResourceLocation, Resource> e : rm.listResources("textures/fx", r -> r.getNamespace().equals(Ninkai.MOD_ID) && r.getPath().endsWith(".png")).entrySet()) {
            String path = e.getKey().getPath();
            String name = path.substring("textures/fx/".length(), path.length() - 4);
            try {
                Sheet s = decode(e.getValue());
                s.name = name.startsWith("tile/") ? name.substring(5) : name;
                Resource meta = rm.getResource(e.getKey().withPath(path.substring(0, path.length() - 4) + ".json")).orElse(null);
                if (meta != null) readMeta(s, meta);
                if (name.startsWith("tile/")) {
                    p.tiles.add(s);
                } else {
                    trimAndPremultiply(s);
                    p.sprites.add(s);
                }
            } catch (IOException | RuntimeException ex) {
                LOG.error("ninkai: FX画像 {} を読めません: {}", name, ex.toString());
            }
        }
        pack(p);
        return p;
    }

    private static void readMeta(Sheet s, Resource meta) throws IOException {
        try (InputStreamReader r = new InputStreamReader(meta.open(), StandardCharsets.UTF_8)) {
            JsonObject o = JsonParser.parseReader(r).getAsJsonObject();
            s.cols = Math.max(1, GsonHelper.getAsInt(o, "cols", 1));
            s.rows = Math.max(1, GsonHelper.getAsInt(o, "rows", 1));
            s.frames = Math.max(1, Math.min(s.cols * s.rows, GsonHelper.getAsInt(o, "frames", s.cols * s.rows)));
            s.fps = Math.max(0.1F, GsonHelper.getAsFloat(o, "fps", 20));
            s.loop = GsonHelper.getAsBoolean(o, "loop", false);
            s.color = GsonHelper.getAsString(o, "mode", "ramp").equals("color");
            s.linear = GsonHelper.getAsString(o, "filter", "nearest").equals("linear");
        }
    }

    private static Sheet decode(Resource res) throws IOException {
        byte[] bytes;
        try (InputStream in = res.open()) {
            bytes = in.readAllBytes();
        }
        ByteBuffer raw = MemoryUtil.memAlloc(bytes.length);
        try (MemoryStack stack = MemoryStack.stackPush()) {
            raw.put(bytes).flip();
            IntBuffer w = stack.mallocInt(1), h = stack.mallocInt(1), c = stack.mallocInt(1);
            ByteBuffer px = STBImage.stbi_load_from_memory(raw, w, h, c, 4);
            if (px == null) throw new IOException(STBImage.stbi_failure_reason());
            Sheet s = new Sheet();
            s.px = px;
            s.w = w.get(0);
            s.h = h.get(0);
            return s;
        } finally {
            MemoryUtil.memFree(raw);
        }
    }

    /** 透明部分の色が補間でにじまないよう濃さを掛け、全コマ共通の余白を測る */
    private static void trimAndPremultiply(Sheet s) {
        int cw = s.w / s.cols, ch = s.h / s.rows;
        int x0 = cw, y0 = ch, x1 = 0, y1 = 0;
        long base = MemoryUtil.memAddress(s.px);
        for (int y = 0; y < s.h; y++) {
            for (int x = 0; x < s.w; x++) {
                long a = base + ((long) y * s.w + x) * 4;
                int v = MemoryUtil.memGetInt(a);
                if (v == 0) continue;
                int cx = x % cw, cy = y % ch;
                if (cx < x0) x0 = cx;
                if (cx >= x1) x1 = cx + 1;
                if (cy < y0) y0 = cy;
                if (cy >= y1) y1 = cy + 1;
                int al = v >>> 24;
                if (s.color) {
                    // color 絵は乗算済み。シェーダーで割り戻すため、加算画素(A=0)だけ最低限の濃さを与える
                    if (al == 0) MemoryUtil.memPutInt(a, v | 0x01000000);
                    continue;
                }
                int r = (v & 255) * al / 255, g = (v >> 8 & 255) * al / 255, b = (v >> 16 & 255) * al / 255;
                MemoryUtil.memPutInt(a, al << 24 | b << 16 | g << 8 | r);
            }
        }
        if (x1 <= x0) {
            x0 = y0 = 0;
            x1 = cw;
            y1 = ch;
        }
        s.x0 = x0;
        s.y0 = y0;
        s.x1 = x1;
        s.y1 = y1;
    }

    /** 高さ順の棚詰め */
    private static void pack(Prepared p) {
        p.sprites.sort(Comparator.comparingInt((Sheet s) -> -(s.y1 - s.y0)).thenComparing(s -> s.name));
        int x = 0, y = 0, shelf = 0, layer = 0;
        for (Sheet s : p.sprites) {
            int w = s.x1 - s.x0 + PAD * 2, h = s.y1 - s.y0 + PAD * 2;
            if (w > PAGE || h > PAGE) {
                LOG.error("ninkai: FX画像 {} の1コマが大きすぎます", s.name);
                s.frames = 0;
                continue;
            }
            s.fx = new int[s.frames];
            s.fy = new int[s.frames];
            s.fl = new int[s.frames];
            for (int i = 0; i < s.frames; i++) {
                if (x + w > PAGE) {
                    x = 0;
                    y += shelf;
                    shelf = 0;
                }
                if (y + h > PAGE) {
                    x = y = shelf = 0;
                    layer++;
                }
                s.fx[i] = x + PAD;
                s.fy[i] = y + PAD;
                s.fl[i] = layer;
                x += w;
                shelf = Math.max(shelf, h);
            }
        }
        p.layers = layer + 1;
    }

    // ------------------------------------------------------------ 転送（描画スレッド）

    static void upload(Prepared p) {
        GlStateManager._activeTexture(GL_TEXTURE0);
        for (int name : new int[] {GL11C.GL_UNPACK_ROW_LENGTH, GL11C.GL_UNPACK_SKIP_PIXELS, GL11C.GL_UNPACK_SKIP_ROWS, GL12C.GL_UNPACK_IMAGE_HEIGHT, GL12C.GL_UNPACK_SKIP_IMAGES}) {
            GL11C.glPixelStorei(name, 0);
        }
        GL11C.glPixelStorei(GL11C.GL_UNPACK_ALIGNMENT, 4);
        uploadSprites(p);
        uploadTiles(p);
        GL11C.glPixelStorei(GL11C.GL_UNPACK_ROW_LENGTH, 0);
        GL11C.glBindTexture(GL30C.GL_TEXTURE_2D_ARRAY, 0);
        p.free();
        FxRamp.dirty = true;
        LOG.info("ninkai: FX画像 {}種 {}層 / 模様 {}種", p.sprites.size(), p.layers, p.tiles.size());
    }

    private static final int GL_TEXTURE0 = 0x84C0;

    private static void uploadSprites(Prepared p) {
        if (spriteTex != 0) GL11C.glDeleteTextures(spriteTex);
        spriteTex = GL11C.glGenTextures();
        int t = GL30C.GL_TEXTURE_2D_ARRAY;
        GL11C.glBindTexture(t, spriteTex);
        GL12C.glTexImage3D(t, 0, GL11C.GL_RGBA8, PAGE, PAGE, p.layers, 0, GL11C.GL_RGBA, GL11C.GL_UNSIGNED_BYTE, (ByteBuffer) null);
        ByteBuffer zero = MemoryUtil.memCalloc(PAGE * PAGE * 4);
        for (int i = 0; i < p.layers; i++) {
            GL12C.glTexSubImage3D(t, 0, 0, 0, i, PAGE, PAGE, 1, GL11C.GL_RGBA, GL11C.GL_UNSIGNED_BYTE, zero);
        }
        MemoryUtil.memFree(zero);
        SPRITES.values().forEach(s -> s.ready = false);
        for (Sheet s : p.sprites) {
            if (s.frames == 0) continue;
            int cw = s.w / s.cols, ch = s.h / s.rows, w = s.x1 - s.x0, h = s.y1 - s.y0;
            FxSprite d = sprite(s.name);
            d.frames = s.frames;
            d.fps = s.fps;
            d.loop = s.loop;
            d.color = s.color;
            d.pixel = !s.linear;
            d.aspect = cw / (float) ch;
            d.tx0 = s.x0 / (float) cw;
            d.ty0 = s.y0 / (float) ch;
            d.tx1 = s.x1 / (float) cw;
            d.ty1 = s.y1 / (float) ch;
            d.u0 = new float[s.frames];
            d.v0 = new float[s.frames];
            d.u1 = new float[s.frames];
            d.v1 = new float[s.frames];
            d.layer = s.fl;
            GL11C.glPixelStorei(GL11C.GL_UNPACK_ROW_LENGTH, s.w);
            long base = MemoryUtil.memAddress(s.px);
            for (int i = 0; i < s.frames; i++) {
                long src = base + ((long) (i / s.cols * ch + s.y0) * s.w + i % s.cols * cw + s.x0) * 4;
                GL12C.nglTexSubImage3D(t, 0, s.fx[i], s.fy[i], s.fl[i], w, h, 1, GL11C.GL_RGBA, GL11C.GL_UNSIGNED_BYTE, src);
                d.u0[i] = s.fx[i] / (float) PAGE;
                d.v0[i] = s.fy[i] / (float) PAGE;
                d.u1[i] = (s.fx[i] + w) / (float) PAGE;
                d.v1[i] = (s.fy[i] + h) / (float) PAGE;
            }
            d.ready = true;
        }
        params(t, GL12C.GL_CLAMP_TO_EDGE, 2);
    }

    private static void uploadTiles(Prepared p) {
        if (tileTex != 0) GL11C.glDeleteTextures(tileTex);
        tileTex = GL11C.glGenTextures();
        int t = GL30C.GL_TEXTURE_2D_ARRAY;
        GL11C.glBindTexture(t, tileTex);
        int n = p.tiles.size() + 1;
        GL12C.glTexImage3D(t, 0, GL11C.GL_RGBA8, TILE, TILE, n, 0, GL11C.GL_RGBA, GL11C.GL_UNSIGNED_BYTE, (ByteBuffer) null);
        TILES.clear();
        GL11C.glPixelStorei(GL11C.GL_UNPACK_ROW_LENGTH, 0);
        ByteBuffer buf = MemoryUtil.memAlloc(TILE * TILE * 4);
        builtinNoise(buf);
        GL12C.glTexSubImage3D(t, 0, 0, 0, 0, TILE, TILE, 1, GL11C.GL_RGBA, GL11C.GL_UNSIGNED_BYTE, buf);
        TILES.put("builtin", 0);
        for (int i = 0; i < p.tiles.size(); i++) {
            Sheet s = p.tiles.get(i);
            for (int y = 0; y < TILE; y++) {
                for (int x = 0; x < TILE; x++) buf.putInt((y * TILE + x) * 4, wrapSample(s, (x + 0.5F) * s.w / TILE - 0.5F, (y + 0.5F) * s.h / TILE - 0.5F));
            }
            GL12C.glTexSubImage3D(t, 0, 0, 0, i + 1, TILE, TILE, 1, GL11C.GL_RGBA, GL11C.GL_UNSIGNED_BYTE, buf);
            TILES.put(s.name, i + 1);
        }
        MemoryUtil.memFree(buf);
        noiseLayer = TILES.getOrDefault("noise", 0);
        params(t, GL11C.GL_REPEAT, 6);
    }

    private static int wrapSample(Sheet s, float x, float y) {
        int x0 = (int) Math.floor(x), y0 = (int) Math.floor(y);
        float fx = x - x0, fy = y - y0;
        int out = 0;
        for (int c = 0; c < 4; c++) {
            float a = texel(s, x0, y0, c) * (1 - fx) + texel(s, x0 + 1, y0, c) * fx;
            float b = texel(s, x0, y0 + 1, c) * (1 - fx) + texel(s, x0 + 1, y0 + 1, c) * fx;
            out |= Math.round(a * (1 - fy) + b * fy) << c * 8;
        }
        return out;
    }

    private static int texel(Sheet s, int x, int y, int c) {
        return s.px.get((Math.floorMod(y, s.h) * s.w + Math.floorMod(x, s.w)) * 4 + c) & 255;
    }

    /** 画像が1枚も無くても成立する最低限の雑音 */
    private static void builtinNoise(ByteBuffer buf) {
        for (int y = 0; y < TILE; y++) {
            for (int x = 0; x < TILE; x++) {
                float r = fbm(x, y, 1), b = fbm(x, y, 7);
                int ri = Math.round(r * 255), bi = Math.round(b * 255);
                buf.putInt((y * TILE + x) * 4, 0xFF000000 | bi << 16 | ri);
            }
        }
    }

    private static float fbm(int x, int y, int seed) {
        float v = 0, amp = 0.5F;
        for (int cells = 4; cells <= 64; cells *= 2) {
            float fx = x * (float) cells / TILE, fy = y * (float) cells / TILE;
            int ix = (int) fx, iy = (int) fy;
            float tx = fx - ix, ty = fy - iy;
            tx = tx * tx * (3 - 2 * tx);
            ty = ty * ty * (3 - 2 * ty);
            float a = rnd(ix % cells, iy % cells, cells + seed), b = rnd((ix + 1) % cells, iy % cells, cells + seed);
            float c = rnd(ix % cells, (iy + 1) % cells, cells + seed), d = rnd((ix + 1) % cells, (iy + 1) % cells, cells + seed);
            v += amp * (a + (b - a) * tx + (c - a + (a - b - c + d) * tx) * ty);
            amp *= 0.5F;
        }
        return Math.max(0, Math.min(1, (v - 0.48F) * 1.9F + 0.5F));
    }

    private static float rnd(int x, int y, int s) {
        int h = x * 374761393 + y * 668265263 + s * 974634777;
        h = (h ^ h >>> 13) * 1274126177;
        return (h >>> 8 & 0xFFFF) / 65535F;
    }

    private static void params(int t, int wrap, int maxLevel) {
        GL11C.glTexParameteri(t, GL11C.GL_TEXTURE_WRAP_S, wrap);
        GL11C.glTexParameteri(t, GL11C.GL_TEXTURE_WRAP_T, wrap);
        GL11C.glTexParameteri(t, GL12C.GL_TEXTURE_MAX_LEVEL, maxLevel);
        GL11C.glTexParameteri(t, GL11C.GL_TEXTURE_MIN_FILTER, GL11C.GL_LINEAR_MIPMAP_LINEAR);
        GL11C.glTexParameteri(t, GL11C.GL_TEXTURE_MAG_FILTER, GL11C.GL_LINEAR);
        GL11C.glTexParameterf(t, GL14C.GL_TEXTURE_LOD_BIAS, -0.35F);
        GL30C.glGenerateMipmap(t);
    }

    /** 段を借りた色階段があれば送る */
    static void syncRamps() {
        if (!FxRamp.dirty && rampTex != 0) return;
        FxRamp.dirty = false;
        if (rampTex == 0) rampTex = GL11C.glGenTextures();
        IntBuffer b = MemoryUtil.memCallocInt(256 * 256);
        for (int row = 0; row < FxRamp.ROWS.length; row++) {
            FxRamp r = FxRamp.ROWS[row];
            if (r == null) continue;
            for (int i = 0; i < 256; i++) {
                int c = r.table[i];
                b.put(row * 256 + i, 0xFF000000 | (c & 255) << 16 | c & 0xFF00 | c >> 16 & 255);
            }
        }
        GlStateManager._activeTexture(GL_TEXTURE0 + 2);
        GlStateManager._bindTexture(rampTex);
        GL11C.glPixelStorei(GL11C.GL_UNPACK_ROW_LENGTH, 0);
        GL11C.glPixelStorei(GL11C.GL_UNPACK_SKIP_PIXELS, 0);
        GL11C.glPixelStorei(GL11C.GL_UNPACK_SKIP_ROWS, 0);
        GL11C.glPixelStorei(GL11C.GL_UNPACK_ALIGNMENT, 4);
        GL11C.glTexImage2D(GL11C.GL_TEXTURE_2D, 0, GL11C.GL_RGBA8, 256, 256, 0, GL11C.GL_RGBA, GL11C.GL_UNSIGNED_BYTE, b);
        GL11C.glTexParameteri(GL11C.GL_TEXTURE_2D, GL11C.GL_TEXTURE_MIN_FILTER, GL11C.GL_LINEAR);
        GL11C.glTexParameteri(GL11C.GL_TEXTURE_2D, GL11C.GL_TEXTURE_MAG_FILTER, GL11C.GL_LINEAR);
        GL11C.glTexParameteri(GL11C.GL_TEXTURE_2D, GL11C.GL_TEXTURE_WRAP_S, GL12C.GL_CLAMP_TO_EDGE);
        GL11C.glTexParameteri(GL11C.GL_TEXTURE_2D, GL11C.GL_TEXTURE_WRAP_T, GL12C.GL_CLAMP_TO_EDGE);
        MemoryUtil.memFree(b);
    }

    @Nullable
    static FxSprite find(String name) {
        FxSprite s = SPRITES.get(name);
        return s != null && s.ready ? s : null;
    }
}
