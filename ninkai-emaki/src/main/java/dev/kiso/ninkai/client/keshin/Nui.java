package dev.kiso.ninkai.client.keshin;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.platform.TextureUtil;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.logging.LogUtils;
import dev.kiso.ninkai.client.fx.FxEngine;
import dev.kiso.ninkai.client.model.NkCompat;
import dev.kiso.ninkai.keshin.Keshin;
import dev.kiso.ninkai.util.NkId;
import java.io.IOException;
import java.io.InputStream;
import java.util.EnumMap;
import java.util.Map;
import javax.annotation.Nullable;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderStateShard;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.client.renderer.texture.AbstractTexture;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.util.Mth;
import net.neoforged.neoforge.client.event.RegisterShadersEvent;
import org.lwjgl.opengl.GL30C;

/** 化身の縫い物。衣・面・扇を描く素材（独自のシェーダー）と、布の格子を滑らかな面にして送り出す仕事 */
final class Nui extends RenderType {
    /** 絵の中の布きれの場所（1024 角の画素）。tools/nk/content/keshin_nui.py と同じ */
    enum Kire {
        BODY(0, 0, 1024, 512), SLEEVE(0, 512, 512, 384), MO(512, 512, 512, 256), LINING(512, 768, 256, 128), OBI(768, 768, 256, 64), COLLAR(768, 832, 256, 32), CORD(768, 864, 256, 32), TARE(0, 896, 256, 128),
        KNOT(256, 896, 256, 128);

        final float u, v, w, h;

        Kire(int x, int y, int w, int h) {
            u = (x + 0.75F) / 1024;
            v = (y + 0.75F) / 1024;
            this.w = (w - 1.5F) / 1024;
            this.h = (h - 1.5F) / 1024;
        }
    }

    static final int CLOTH = 0, MASK = 1, FAN = 2, SCREEN = 3;
    @Nullable private static ShaderInstance shader;
    /** まとう者の場所（カメラからの相対）と、手前を透かす強さ */
    static float veilX, veilY, veilZ, veil;
    private static final Map<Keshin, RenderType[]> TYPES = new EnumMap<>(Keshin.class);
    private static final String[] TAILS = {"_nui", "_men", "_ougi", "_byoubu"};

    private Nui(String n, VertexFormat f, VertexFormat.Mode m, int b, boolean c, boolean s, Runnable on, Runnable off) {
        super(n, f, m, b, c, s, on, off);
    }

    static void register(RegisterShadersEvent e) {
        try {
            e.registerShader(new ShaderInstance(e.getResourceProvider(), NkId.of("keshin_nui"), DefaultVertexFormat.NEW_ENTITY), s -> shader = s);
        } catch (IOException ex) {
            LogUtils.getLogger().error("ninkai: 化身の衣のシェーダーを読めません。ふつうの布で代用します", ex);
        }
    }

    private static ResourceLocation tex(Keshin k, int what, boolean mat) {
        return NkId.of("textures/keshin/" + k.id + TAILS[what] + (mat ? "_m" : "") + ".png");
    }

    static boolean plain() {
        return shader == null || NkCompat.shaderPack();
    }

    private static RenderType type(Keshin k, int what) {
        RenderType[] t = TYPES.computeIfAbsent(k, x -> new RenderType[4]);
        if (t[what] == null) {
            ResourceLocation a = tex(k, what, false), b = tex(k, what, true);
            Minecraft.getInstance().getTextureManager().register(a, new Fine(a));
            Minecraft.getInstance().getTextureManager().register(b, new Fine(b));
            Iro iro = Iro.of(k);
            t[what] = create("ninkai_keshin_" + k.id + what, DefaultVertexFormat.NEW_ENTITY, VertexFormat.Mode.QUADS, 1 << 18, false, false, CompositeState.builder()
                .setShaderState(new ShaderStateShard(() -> shader)).setTextureState(new TextureStateShard(a, true, true)).setTransparencyState(NO_TRANSPARENCY).setCullState(NO_CULL).setLightmapState(LIGHTMAP)
                .setTexturingState(new RenderStateShard.TexturingStateShard("ninkai_keshin_" + k.id, () -> {
                    Minecraft.getInstance().getTextureManager().getTexture(b).setFilter(true, true);
                    RenderSystem.setShaderTexture(3, b);
                    if (shader == null) return;
                    set("Inner", iro.inner, iro.innerPower);
                    set("Rim", iro.rim, iro.rimPower);
                    set("Shade", iro.shade, iro.floor);
                    shader.safeGetUniform("Veil").set(veilX, veilY, veilZ, veil);
                    shader.safeGetUniform("Time").set((float) (FxEngine.ticks() % 24000) + Minecraft.getInstance().getTimer().getGameTimeDeltaPartialTick(true));
                }, () -> { })).createCompositeState(false));
        }
        return t[what];
    }

    private static void set(String n, int c, float a) {
        shader.safeGetUniform(n).set((c >> 16 & 255) / 255F, (c >> 8 & 255) / 255F, (c & 255) / 255F, a);
    }

    /** 塗りの筆。what は {@link #CLOTH} {@link #MASK} {@link #FAN} {@link #SCREEN} */
    static Fude fude(MultiBufferSource buffers, Keshin k, int what, int light) {
        boolean plain = plain();
        return new Fude(buffers.getBuffer(plain ? RenderType.entityCutoutNoCull(tex(k, what, false)) : type(k, what)), what == FAN && k != Keshin.HIOUGI ? SCREEN : what, light, plain);
    }

    /** 頂点を1つずつ送る。位置はカメラからの相対 */
    static final class Fude {
        private final VertexConsumer out;
        private final int kind, light;
        private final boolean plain;
        /** 焼け落ち 0..1、中の灯り 0..1、染め */
        float burn, inner = 1;
        /** 見ている本人の化身か（目の前に来た所を透かす） */
        boolean own;
        int tint = 0xFFFFFF;

        private Fude(VertexConsumer out, int kind, int light, boolean plain) {
            this.out = out;
            this.kind = kind;
            this.light = light;
            this.plain = plain;
        }

        boolean gone() {
            return burn >= 0.995F;
        }

        void v(float x, float y, float z, float u, float v, float nx, float ny, float nz) {
            v(x, y, z, u, v, nx, ny, nz, burn, inner);
        }

        void v(float x, float y, float z, float u, float v, float nx, float ny, float nz, float burn, float inner) {
            if (plain) {
                out.addVertex(x, y, z, 0xFF000000 | tint, u, v, OverlayTexture.NO_OVERLAY, light, nx, ny, nz);
                return;
            }
            out.addVertex(x, y, z, Mth.clamp((int) (burn * 255), 0, 255) << 24 | tint, u, v, kind | (own ? 4 : 0) | Mth.clamp((int) (inner * 255), 0, 255) << 16, light, nx, ny, nz);
        }
    }

    /** 何色で光り、何色の影を落とすか */
    record Iro(int inner, float innerPower, int rim, float rimPower, int shade, float floor) {
        static Iro of(Keshin k) {
            return switch (k) {
                case HIOUGI -> new Iro(0xFF6A1A, 0.55F, 0xFFC46A, 0.45F, 0x561A2E, 0.50F);
                case MIO -> new Iro(0x3FB4E0, 0.42F, 0xBFF0FF, 0.50F, 0x4A5C92, 0.62F);
                case CHIHAYA -> new Iro(0xBFE8D2, 0.36F, 0xF2FFF4, 0.45F, 0x7C8CA4, 0.66F);
                case TOONARI -> new Iro(0x8C6CFF, 0.55F, 0xF6E27A, 0.60F, 0x3C3464, 0.58F);
                case IWATO -> new Iro(0xE09A3C, 0.45F, 0xF0D9A0, 0.40F, 0x5E4E52, 0.60F);
                case HOKUSHIN -> new Iro(0x6C90FF, 0.42F, 0xDCE8FF, 0.70F, 0x34407A, 0.62F);
            };
        }
    }

    /** 縮めても粒立たない絵（段階の縮小版を持つ） */
    private static final class Fine extends AbstractTexture {
        private final ResourceLocation id;

        Fine(ResourceLocation id) {
            this.id = id;
        }

        @Override
        public void load(ResourceManager rm) throws IOException {
            try (InputStream in = rm.open(id); NativeImage im = NativeImage.read(in)) {
                int levels = Mth.log2(Math.min(im.getWidth(), im.getHeight())) - 3;
                TextureUtil.prepareImage(getId(), levels, im.getWidth(), im.getHeight());
                im.upload(0, 0, 0, 0, 0, im.getWidth(), im.getHeight(), true, false);
                bind();
                GL30C.glGenerateMipmap(GL30C.GL_TEXTURE_2D);
                setFilter(true, true);
            }
        }
    }

    // ------------------------------------------------------------ 布の格子 → 滑らかな面

    /** 1=絵の横を布の縦へ使う 2=さらに表裏を入れ替える */
    static int turned;
    private static float[] fine = new float[0], nrm = new float[0], mid = new float[0];
    private static final float[] W = new float[4];

    /** 点ごとの焼け具合と中の灯り */
    interface Mura {
        /** @param u 0..1 横 @param v 0..1 縦 */
        float burn(float u, float v);

        default float inner(float u, float v) {
            return 1;
        }
    }

    static void sheet(Fude f, Kire k, float[] p, int cols, int rows, boolean loop, int fineness, float ox, float oy, float oz, @Nullable Mura m) {
        sheet(f, k, p, cols, rows, loop, fineness, ox, oy, oz, m, 0, 0, 1, 1);
    }

    /**
     * 布1枚。p は cols×rows の x y z の並び（足元からの相対）。ox oy oz は足元（カメラからの相対）。
     * fineness=1 でそのまま、2 以上で点の間を曲線でつないで割る。u0..v1 は絵のどこを貼るか（きれの中の割合）
     */
    static void sheet(Fude f, Kire k, float[] p, int cols, int rows, boolean loop, int fineness, float ox, float oy, float oz, @Nullable Mura m, float u0, float v0, float u1, float v1) {
        int cu = (loop ? cols : cols - 1) * fineness + 1, rv = (rows - 1) * fineness + 1, need = cu * rv * 3;
        if (fine.length < need) {
            fine = new float[need];
            nrm = new float[need];
            mid = new float[need];
        }
        // 横を割ってから縦を割る
        for (int r = 0; r < rows; r++) {
            for (int i = 0; i < cu; i++) {
                int c = i / fineness;
                float t = (i % fineness) / (float) fineness;
                weights(t);
                for (int a = 0; a < 3; a++) {
                    float s = 0;
                    if (t == 0) s = p[(r * cols + wrap(c, cols, loop)) * 3 + a];
                    else for (int q = 0; q < 4; q++) s += W[q] * p[(r * cols + wrap(c + q - 1, cols, loop)) * 3 + a];
                    mid[(r * cu + i) * 3 + a] = s;
                }
            }
        }
        for (int j = 0; j < rv; j++) {
            int r = j / fineness;
            float t = (j % fineness) / (float) fineness;
            weights(t);
            for (int i = 0; i < cu; i++) {
                for (int a = 0; a < 3; a++) {
                    float s = 0;
                    if (t == 0) s = mid[(r * cu + i) * 3 + a];
                    else for (int q = 0; q < 4; q++) s += W[q] * mid[(Mth.clamp(r + q - 1, 0, rows - 1) * cu + i) * 3 + a];
                    fine[(j * cu + i) * 3 + a] = s;
                }
            }
        }
        for (int j = 0; j < rv; j++) {
            int ja = Math.max(0, j - 1), jb = Math.min(rv - 1, j + 1);
            for (int i = 0; i < cu; i++) {
                int ia = i > 0 ? i - 1 : loop ? cu - 2 : 0, ib = i < cu - 1 ? i + 1 : loop ? 1 : cu - 1;
                int a = (j * cu + ia) * 3, b = (j * cu + ib) * 3, c = (ja * cu + i) * 3, d = (jb * cu + i) * 3;
                float ux = fine[b] - fine[a], uy = fine[b + 1] - fine[a + 1], uz = fine[b + 2] - fine[a + 2], vx = fine[d] - fine[c], vy = fine[d + 1] - fine[c + 1], vz = fine[d + 2] - fine[c + 2];
                float nx = vy * uz - vz * uy, ny = vz * ux - vx * uz, nz = vx * uy - vy * ux, l = Mth.invSqrt(nx * nx + ny * ny + nz * nz + 1.0E-9F);
                int o = (j * cu + i) * 3;
                nrm[o] = nx * l;
                nrm[o + 1] = ny * l;
                nrm[o + 2] = nz * l;
            }
        }
        for (int j = 0; j + 1 < rv; j++) {
            for (int i = 0; i + 1 < cu; i++) {
                put(f, k, j * cu + i, i, j, cu, rv, ox, oy, oz, m, u0, v0, u1, v1);
                put(f, k, (j + 1) * cu + i, i, j + 1, cu, rv, ox, oy, oz, m, u0, v0, u1, v1);
                put(f, k, (j + 1) * cu + i + 1, i + 1, j + 1, cu, rv, ox, oy, oz, m, u0, v0, u1, v1);
                put(f, k, j * cu + i + 1, i + 1, j, cu, rv, ox, oy, oz, m, u0, v0, u1, v1);
            }
        }
    }

    private static void put(Fude f, Kire k, int o, int i, int j, int cu, int rv, float ox, float oy, float oz, @Nullable Mura m, float u0, float v0, float u1, float v1) {
        o *= 3;
        float u = i / (cu - 1F), v = j / (rv - 1F);
        if (turned > 0 || k == Kire.SLEEVE || k == Kire.TARE || k == Kire.CORD) {
            f.v(fine[o] + ox, fine[o + 1] + oy, fine[o + 2] + oz, k.u + k.w * v, k.v + k.h * u, nrm[o], nrm[o + 1], nrm[o + 2], m == null ? f.burn : Math.max(f.burn, m.burn(u, v)), m == null ? f.inner : f.inner * m.inner(u, v));
            return;
        }
        f.v(fine[o] + ox, fine[o + 1] + oy, fine[o + 2] + oz, k.u + k.w * (u0 + (u1 - u0) * u), k.v + k.h * (v0 + (v1 - v0) * v), nrm[o], nrm[o + 1], nrm[o + 2], m == null ? f.burn : Math.max(f.burn, m.burn(u, v)),
            m == null ? f.inner : f.inner * m.inner(u, v));
    }

    private static int wrap(int c, int cols, boolean loop) {
        return loop ? Math.floorMod(c, cols) : Mth.clamp(c, 0, cols - 1);
    }

    /** Catmull-Rom */
    private static void weights(float t) {
        float t2 = t * t, t3 = t2 * t;
        W[0] = -0.5F * t3 + t2 - 0.5F * t;
        W[1] = 1.5F * t3 - 2.5F * t2 + 1;
        W[2] = -1.5F * t3 + 2 * t2 + 0.5F * t;
        W[3] = 0.5F * t3 - 0.5F * t2;
    }
}
