package dev.kiso.ninkai.client.yasha.daishou;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import dev.kiso.ninkai.util.NkId;
import dev.kiso.ninkai.client.yasha.Ame;
import dev.kiso.ninkai.entity.yasha.daishou.DaiShibai;
import java.util.ArrayList;
import java.util.List;
import javax.annotation.Nullable;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.common.NeoForge;

/**
 * 大鐘坊の境内。同心円に敷いた石畳と、その上の落ち葉（三の段では雪）、縁の石灯籠。
 * 拍のたびに葉が跳ね、鐘の輪が通ると敷石が一枚ずつ持ち上がって落ちる。絵だけで、世界の地面には触らない。
 */
public final class Ishidatami {
    private static final ResourceLocation KEIDAI = NkId.of("textures/yasha/keidai.png");
    private static final int DAN = 11, HA = 620;
    private static final float HABA = 1.55F, TEN = 0.055F;
    public static final double HIRO = DAN * HABA + 0.3;

    private record Ita(float[] x, float[] z, float cx, float cz, float r, float y, float u, float v, int turn, float shade, float top) {}

    private static final class Ha {
        float x, y, z, ox, oy, oz, vx, vy, vz, yaw, spin, turn, turnO, base, size, shade, quick;
        int kind;
    }

    private record Nami(Vec3 at, int born, boolean high, float power, float reach) {}

    private record Tourou(float x, float y, float z, float yaw) {}

    private static final List<Ita> STONES = new ArrayList<>();
    private static final List<Ha> LEAVES = new ArrayList<>();
    private static final List<Nami> WAVES = new ArrayList<>();
    private static final List<Tourou> LAMPS = new ArrayList<>();
    private static final float[] LIT = new float[8], TONE = {1.05F, 0.80F, 0.58F}, TONE_TO = TONE.clone();
    @Nullable private static Vec3 home;
    @Nullable private static ClientLevel level;
    private static Vec3 heart = Vec3.ZERO;
    private static float live, liveO, to, hop, snow, snowTo, kawa;
    private static int age, hopAt = -100, lamps;
    private static boolean ready;

    private Ishidatami() {}

    static void init() {
        if (ready) return;
        ready = true;
        // 芝居が終わった後も、石が沈み切るまで自分で進む
        NeoForge.EVENT_BUS.addListener(ClientTickEvent.Post.class, e -> {
            Minecraft mc = Minecraft.getInstance();
            if (home == null || mc.isPaused()) return;
            if (mc.level != level) clear();
            else tick();
        });
        NeoForge.EVENT_BUS.addListener(RenderLevelStageEvent.class, e -> {
            if (home == null || e.getStage() != RenderLevelStageEvent.Stage.AFTER_CUTOUT_BLOCKS) return;
            // 地形のすぐ後の段では、視点の向きがまだ行列に入っていない
            RenderSystem.getModelViewStack().pushMatrix().set(e.getModelViewMatrix());
            RenderSystem.applyModelViewMatrix();
            draw(e.getCamera().getPosition(), e.getPartialTick().getGameTimeDeltaPartialTick(false));
            RenderSystem.getModelViewStack().popMatrix();
            RenderSystem.applyModelViewMatrix();
        });
    }

    // ------------------------------------------------------------ 舞台から

    /** ここを境内にする。石は真ん中から外へ、地からせり上がる */
    static void open(Vec3 at) {
        if (home == null || home.distanceToSqr(at) > 1) {
            clear();
            home = heart = at;
            level = Minecraft.getInstance().level;
            lay();
        }
        to = 1;
    }

    static void shut() {
        to = 0;
    }

    static void clear() {
        home = null;
        level = null;
        STONES.clear();
        LEAVES.clear();
        WAVES.clear();
        LAMPS.clear();
        live = liveO = to = snow = snowTo = hop = 0;
        lamps = 0;
        java.util.Arrays.fill(LIT, 0);
        hopAt = -100;
        tone(1.05F, 0.80F, 0.58F);
        System.arraycopy(TONE_TO, 0, TONE, 0, 3);
    }

    /** 石に当たる光の色 */
    static void tone(float r, float g, float b) {
        TONE_TO[0] = r;
        TONE_TO[1] = g;
        TONE_TO[2] = b;
    }

    /** 灯っている石灯籠の数 0..8 */
    static void lamps(int n) {
        lamps = n;
    }

    /** 落ち葉が雪に替わる */
    static void snow(boolean on) {
        snowTo = on ? 1 : 0;
    }

    /** 地太鼓の皮が張られた。石は皮の下で動かず、葉は皮の上に乗る */
    static void kawa(float k) {
        kawa = k;
        if (k <= 0) JidaiFx.clear();
    }

    /** 拍。from を中心に、葉がいっせいに跳ねる */
    static void beat(Vec3 from, float k) {
        heart = from;
        hop = k;
        hopAt = age;
    }

    static void wave(Vec3 at, boolean high, float power, float reach) {
        if (WAVES.size() > 14) WAVES.removeFirst();
        WAVES.add(new Nami(at, age, high, power, reach));
    }

    /** その場所の石の面の高さ（世界の高さ）。無ければ y のまま */
    static double top(Vec3 p) {
        return p.y + TEN;
    }

    // ------------------------------------------------------------ 敷く

    private static float ground(ClientLevel l, double x, double z) {
        int bx = Mth.floor(x), bz = Mth.floor(z), y = Ame.top(l, bx, bz);
        BlockPos p = new BlockPos(bx, y - 1, bz);
        var s = l.getBlockState(p);
        return Math.abs(y - home.y) > 2.2 || !s.getFluidState().isEmpty() || !s.isCollisionShapeFullBlock(l, p) ? Float.NaN : (float) (y - home.y);
    }

    private static void lay() {
        ClientLevel l = Minecraft.getInstance().level;
        if (l == null || home == null) return;
        RandomSource r = RandomSource.create(BlockPos.containing(home).asLong() * 31 + 7);
        for (int j = 0; j < DAN; j++) {
            float r0 = j == 0 ? 0 : j * HABA - 0.4F, r1 = (j + 1) * HABA - 0.4F, mid = (r0 + r1) / 2, off = r.nextFloat() * 6.28F;
            int n = j == 0 ? 5 : Math.max(6, Math.round(Mth.TWO_PI * mid / 1.72F));
            for (int i = 0; i < n; i++) {
                float a0 = off + Mth.TWO_PI * i / n, a1 = off + Mth.TWO_PI * (i + 1) / n, g = 0.045F;
                float i0 = Math.max(0.04F, r0 + g), i1 = r1 - g, w0 = g / Math.max(0.5F, i0), w1 = g / i1;
                float[] x = {Mth.cos(a0 + w0) * i0, Mth.cos(a0 + w1) * i1, Mth.cos(a1 - w1) * i1, Mth.cos(a1 - w0) * i0}, z = {Mth.sin(a0 + w0) * i0, Mth.sin(a0 + w1) * i1, Mth.sin(a1 - w1) * i1, Mth.sin(a1 - w0) * i0};
                float am = (a0 + a1) / 2, cx = Mth.cos(am) * mid, cz = Mth.sin(am) * mid, y = ground(l, home.x + cx, home.z + cz);
                // 縁の石は、ところどころ欠けている
                if (Float.isNaN(y) || j >= DAN - 2 && r.nextFloat() < 0.10F * (j - DAN + 3)) continue;
                STONES.add(new Ita(x, z, cx, cz, mid, y, r.nextInt(3) * 8 / 128F, r.nextInt(3) * 8 / 128F, r.nextInt(4), 0.82F + 0.30F * r.nextFloat(), TEN + 0.020F * r.nextFloat()));
            }
        }
        for (int i = 0; i < HA; i++) {
            Ha h = new Ha();
            double a = r.nextDouble() * Mth.TWO_PI, d = HIRO * Math.sqrt(r.nextDouble()) * (0.62 + 0.42 * r.nextDouble());
            h.x = h.ox = (float) (Math.cos(a) * d);
            h.z = h.oz = (float) (Math.sin(a) * d);
            float y = ground(l, home.x + h.x, home.z + h.z);
            if (Float.isNaN(y)) continue;
            h.base = y + 0.085F + 0.012F * r.nextFloat();
            h.y = h.oy = h.base;
            h.yaw = r.nextFloat() * 6.28F;
            h.size = 0.13F + 0.09F * r.nextFloat();
            h.shade = 0.80F + 0.35F * r.nextFloat();
            h.kind = r.nextInt(4);
            h.quick = 0.7F + 0.6F * r.nextFloat();
            LEAVES.add(h);
        }
        for (int i = 0; i < 8; i++) {
            double a = Math.PI / 8 + Math.PI * 2 * i / 8, d = HIRO - 0.9;
            float x = (float) (Math.cos(a) * d), z = (float) (Math.sin(a) * d), y = ground(l, home.x + x, home.z + z);
            LAMPS.add(new Tourou(x, y, z, (float) a));
        }
    }

    // ------------------------------------------------------------ 進む

    static void tick() {
        if (home == null) return;
        liveO = live;
        live += Mth.clamp(to - live, -0.03F, 0.055F);
        snow += Mth.clamp(snowTo - snow, -0.02F, 0.02F);
        for (int i = 0; i < 3; i++) TONE[i] += (TONE_TO[i] - TONE[i]) * 0.05F;
        for (int i = 0; i < 8; i++) LIT[i] += Mth.clamp((i < lamps ? 1 : 0) - LIT[i], -0.05F, 0.18F);
        age++;
        WAVES.removeIf(w -> (age - w.born) * DaiShibai.HAYASA > w.reach + 4);
        float hx = (float) (heart.x - home.x), hz = (float) (heart.z - home.z);
        for (Ha h : LEAVES) {
            h.ox = h.x;
            h.oy = h.y;
            h.oz = h.z;
            h.turnO = h.turn;
            float d = Mth.sqrt((h.x - hx) * (h.x - hx) + (h.z - hz) * (h.z - hz));
            // 拍は中心から一瞬で外へ伝わる
            if (hop > 0 && age - hopAt == Mth.clamp((int) (d * 0.16F), 0, 3)) {
                h.vy = Math.max(h.vy, hop * h.quick * 0.135F);
                h.spin = (h.quick - 1) * 0.9F;
            }
            for (Nami w : WAVES) {
                float dx = (float) (h.x + home.x - w.at.x), dz = (float) (h.z + home.z - w.at.z), e = Mth.sqrt(dx * dx + dz * dz), f = (float) ((age - w.born) * DaiShibai.HAYASA);
                if (e < f && e >= f - DaiShibai.HAYASA && f < w.reach) {
                    h.vy = Math.max(h.vy, (w.high ? 0.30F : 0.19F) * h.quick);
                    h.vx += dx / Math.max(0.3F, e) * 0.06F;
                    h.vz += dz / Math.max(0.3F, e) * 0.06F;
                    h.spin = (h.quick - 1) * 2.2F + 0.3F;
                }
            }
            boolean air = h.y > h.base + 0.002F || h.vy > 0;
            if (!air) continue;
            h.vy -= 0.026F;
            if (h.vy < -0.07F) h.vy = -0.07F;
            h.y += h.vy;
            h.x += h.vx;
            h.z += h.vz;
            h.vx *= 0.90F;
            h.vz *= 0.90F;
            h.turn += h.spin * 0.42F;
            if (h.y <= h.base) {
                h.y = h.base;
                h.vy = h.vx = h.vz = 0;
                h.turn = h.turnO = Math.round(h.turn / Mth.PI) * Mth.PI;
            }
            if (h.x * h.x + h.z * h.z > HIRO * HIRO) {
                // 外へ吹かれた葉は、また真ん中の方へ舞い戻る
                h.x *= 0.35F;
                h.z *= 0.35F;
                h.ox = h.x;
                h.oz = h.z;
            }
        }
        if (to <= 0 && live <= 0.001F) clear();
    }

    /** 輪と拍で、そこがどれだけ持ち上がるか */
    private static float lift(float x, float z, float t) {
        float h = 0;
        for (int i = 0; i < WAVES.size(); i++) {
            Nami w = WAVES.get(i);
            float dx = (float) (x + home.x - w.at.x), dz = (float) (z + home.z - w.at.z), d = Mth.sqrt(dx * dx + dz * dz), f = (t - w.born) * (float) DaiShibai.HAYASA;
            if (d > f + 2 || d < f - 4.5F) continue;
            float e = (d - f) / 0.85F, tail = (d - f + 2.1F) / 0.8F, fade = Mth.clamp((w.reach + 1.5F - f) / 3, 0, 1) * Math.min(1, f / 1.2F);
            h += (w.high ? 0.08F : 0.50F) * w.power * fade * (float) (Math.exp(-e * e) + 0.22 * Math.exp(-tail * tail));
        }
        float hx = (float) (x + home.x - heart.x), hz = (float) (z + home.z - heart.z), q = (t - hopAt - Mth.sqrt(hx * hx + hz * hz) * 0.16F) / 5F;
        if (q > 0 && q < 1) h += 0.045F * hop * Mth.sin(q * Mth.PI);
        return h;
    }

    /** 輪の縁の照り。低い輪は橙、高い輪は月白 */
    private static void glow(float x, float z, float t, float[] c) {
        for (int i = 0; i < WAVES.size(); i++) {
            Nami w = WAVES.get(i);
            float dx = (float) (x + home.x - w.at.x), dz = (float) (z + home.z - w.at.z), e = (Mth.sqrt(dx * dx + dz * dz) - (t - w.born) * (float) DaiShibai.HAYASA) / 0.7F;
            if (e * e > 6) continue;
            float k = (float) Math.exp(-e * e) * w.power * 0.75F;
            c[0] += k * (w.high ? 0.42F : 0.95F);
            c[1] += k * (w.high ? 0.62F : 0.52F);
            c[2] += k * (w.high ? 0.72F : 0.16F);
        }
        for (int i = 0; i < LAMPS.size(); i++) if (LIT[i] > 0.01F) {
            Tourou l = LAMPS.get(i);
            float d2 = (x - l.x) * (x - l.x) + (z - l.z) * (z - l.z), k = LIT[i] * 0.95F / (1 + d2 * 0.16F);
            c[0] += k;
            c[1] += k * 0.56F;
            c[2] += k * 0.20F;
        }
    }

    // ------------------------------------------------------------ 描く

    private static int color(float r, float g, float b) {
        return 0xFF000000 | Mth.clamp((int) (r * 255), 0, 255) << 16 | Mth.clamp((int) (g * 255), 0, 255) << 8 | Mth.clamp((int) (b * 255), 0, 255);
    }

    private static void draw(Vec3 c, float pt) {
        float k = Mth.lerp(pt, liveO, live), t = age + pt;
        if (k <= 0.004F || c.distanceTo(home) > 90) return;
        RenderSystem.setShader(GameRenderer::getPositionTexColorShader);
        RenderSystem.setShaderTexture(0, KEIDAI);
        RenderSystem.setShaderColor(1, 1, 1, 1);
        RenderSystem.enableDepthTest();
        RenderSystem.depthMask(true);
        RenderSystem.disableCull();
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        BufferBuilder b = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);
        float ox = (float) (home.x - c.x), oy = (float) (home.y - c.y), oz = (float) (home.z - c.z);
        stones(b, ox, oy, oz, k, t);
        for (int i = 0; i < LAMPS.size(); i++) lamp(b, LAMPS.get(i), LIT[i], ox, oy, oz, Mth.clamp((k * 1.5F - 0.5F) * 1.4F, 0, 1));
        leaves(b, ox, oy, oz, k, pt);
        MeshData d = b.build();
        if (d != null) BufferUploader.drawWithShader(d);
        RenderSystem.enableCull();
        RenderSystem.disableBlend();
    }

    private static void stones(BufferBuilder b, float ox, float oy, float oz, float k, float t) {
        float[] y = new float[4], l = new float[3];
        for (Ita s : STONES) {
            float up = Mth.clamp((k * (float) (HIRO + 3) - s.r) / 2.4F, 0, 1);
            if (up <= 0) continue;
            float flat = kawa > 0 && s.r < dev.kiso.ninkai.entity.yasha.daishou.Jidaiko.HIRO ? 0 : 1, sink = -0.34F * (1 - up) * (1 - up), mid = flat * lift(s.cx, s.cz, t), base = oy + s.y + sink;
            for (int i = 0; i < 4; i++) y[i] = base + s.top * (0.3F + 0.7F * flat) + mid * 0.62F + 0.38F * flat * lift(s.x[i], s.z[i], t);
            l[0] = TONE[0];
            l[1] = TONE[1];
            l[2] = TONE[2];
            glow(s.cx, s.cz, t, l);
            float sh = s.shade;
            // 傾いた面は、少しだけ明るさが変わる
            float tilt = Mth.clamp((y[1] + y[2] - y[0] - y[3]) * 0.55F, -0.22F, 0.22F);
            int top = color(l[0] * (sh + tilt), l[1] * (sh + tilt), l[2] * (sh + tilt));
            float w = 40 / 128F;
            for (int i = 0; i < 4; i++) {
                int q = i + s.turn & 3;
                b.addVertex(ox + s.x[i], y[i], oz + s.z[i]).setUv(s.u + (q == 1 || q == 2 ? w : 0), s.v + (q >= 2 ? w : 0)).setColor(top);
            }
            int side = color(l[0] * sh * 0.62F, l[1] * sh * 0.60F, l[2] * sh * 0.62F), low = color(l[0] * sh * 0.24F, l[1] * sh * 0.23F, l[2] * sh * 0.26F);
            // 浮いた石の下には、石の厚みと、暗い地が見える
            float thick = 0.10F + Math.min(0.30F, mid * 0.8F);
            for (int i = 0; i < 4; i++) {
                int j = i + 1 & 3;
                b.addVertex(ox + s.x[i], y[i], oz + s.z[i]).setUv(0.5F, 0).setColor(side);
                b.addVertex(ox + s.x[j], y[j], oz + s.z[j]).setUv(0.5F + 0.30F, 0).setColor(side);
                b.addVertex(ox + s.x[j], Math.max(oy + s.y - 0.02F, y[j] - thick), oz + s.z[j]).setUv(0.5F + 0.30F, 0.12F).setColor(low);
                b.addVertex(ox + s.x[i], Math.max(oy + s.y - 0.02F, y[i] - thick), oz + s.z[i]).setUv(0.5F, 0.12F).setColor(low);
            }
            if (mid > 0.05F) for (int i = 0; i < 4; i++) b.addVertex(ox + s.x[i], oy + s.y + 0.012F, oz + s.z[i]).setUv(0.02F, 0.02F).setColor(0xFF120E0C);
        }
    }

    private static void leaves(BufferBuilder b, float ox, float oy, float oz, float k, float pt) {
        float[] l = new float[3];
        for (Ha h : LEAVES) {
            float r = Mth.sqrt(h.x * h.x + h.z * h.z), up = Mth.clamp((k * (float) (HIRO + 3) - r) / 2.4F, 0, 1);
            if (up <= 0) continue;
            float dx = ox + h.x, dy = oy + h.y, dz = oz + h.z;
            // 目の前をかすめる葉は描かない
            if (dx * dx + dy * dy + dz * dz < 1.2F) continue;
            boolean white = h.quick * 0.7F < snow * 1.2F && snow > 0.02F;
            float x = ox + Mth.lerp(pt, h.ox, h.x), y = oy + Mth.lerp(pt, h.oy, h.y) + (kawa > 0 ? JidaiFx.takasa(home.x + h.x, home.z + h.z) : 0), z = oz + Mth.lerp(pt, h.oz, h.z), a = h.yaw, e = Mth.lerp(pt, h.turnO, h.turn), s = h.size * up * (white ? 0.8F : 1);
            l[0] = TONE[0];
            l[1] = TONE[1];
            l[2] = TONE[2];
            glow(h.x, h.z, age + pt, l);
            float sh = h.shade * 1.12F;
            int col = color(l[0] * sh, l[1] * sh, l[2] * sh);
            float ax = Mth.cos(a) * s, az = Mth.sin(a) * s, bx = -Mth.sin(a) * Mth.cos(e) * s, by = Mth.sin(e) * s, bz = Mth.cos(a) * Mth.cos(e) * s;
            float u = white ? h.kind * 16 / 128F : h.kind * 32 / 128F, v = white ? 96 / 128F : 64 / 128F, w = white ? 16 / 128F : 32 / 128F;
            b.addVertex(x - ax - bx, y - by, z - az - bz).setUv(u, v).setColor(col);
            b.addVertex(x + ax - bx, y - by, z + az - bz).setUv(u + w, v).setColor(col);
            b.addVertex(x + ax + bx, y + by, z + az + bz).setUv(u + w, v + w).setColor(col);
            b.addVertex(x - ax + bx, y + by, z - az + bz).setUv(u, v + w).setColor(col);
        }
    }

    /** 石灯籠 */
    private static void lamp(BufferBuilder b, Tourou t, float lit, float ox, float oy, float oz, float up) {
        if (Float.isNaN(t.y) || up <= 0) return;
        float x = ox + t.x, y = oy + t.y - 2.6F * (1 - up) * (1 - up), z = oz + t.z;
        box(b, x, y, z, t.yaw, 0.46F, 0.46F, 0, 0.22F, false, 0);
        box(b, x, y, z, t.yaw, 0.17F, 0.17F, 0.22F, 1.24F, false, 0);
        box(b, x, y, z, t.yaw, 0.42F, 0.42F, 1.24F, 1.42F, false, 0);
        box(b, x, y, z, t.yaw, 0.29F, 0.29F, 1.42F, 1.96F, true, lit);
        box(b, x, y, z, t.yaw, 0.60F, 0.36F, 1.96F, 2.20F, false, lit * 0.3F);
        box(b, x, y, z, t.yaw, 0.34F, 0.14F, 2.20F, 2.36F, false, 0);
        box(b, x, y, z, t.yaw, 0.11F, 0.05F, 2.36F, 2.62F, false, 0);
    }

    /** r0=下の半幅 r1=上の半幅 */
    private static void box(BufferBuilder b, float x, float y, float z, float yaw, float r0, float r1, float y0, float y1, boolean fire, float lit) {
        float r = TONE[0] * 0.92F, g = TONE[1] * 0.92F, bl = TONE[2] * 0.95F;
        float[] px = new float[8], pz = new float[8];
        for (int i = 0; i < 4; i++) {
            float a = -yaw + Mth.HALF_PI * i + Mth.PI / 4, q = 1.41421356F;
            px[i] = Mth.cos(a) * r0 * q;
            pz[i] = Mth.sin(a) * r0 * q;
            px[i + 4] = Mth.cos(a) * r1 * q;
            pz[i + 4] = Mth.sin(a) * r1 * q;
        }
        for (int i = 0; i < 4; i++) {
            int j = i + 1 & 3;
            float s = i % 2 == 0 ? 0.80F : 0.62F, u0 = fire ? (lit > 0.5F ? 96 : 64) / 128F : 0.52F, u1 = fire ? u0 + 0.25F : 0.80F, v0 = fire ? 0.25F : 0.01F, v1 = fire ? 0.5F : 0.22F;
            int c = fire && lit > 0.01F ? color(Mth.lerp(lit, r * s, 1.1F), Mth.lerp(lit, g * s, 1.05F), Mth.lerp(lit, bl * s, 0.95F)) : color(r * s, g * s, bl * s);
            b.addVertex(x + px[i], y + y0, z + pz[i]).setUv(u0, v1).setColor(c);
            b.addVertex(x + px[j], y + y0, z + pz[j]).setUv(u1, v1).setColor(c);
            b.addVertex(x + px[j + 4], y + y1, z + pz[j + 4]).setUv(u1, v0).setColor(c);
            b.addVertex(x + px[i + 4], y + y1, z + pz[i + 4]).setUv(u0, v0).setColor(c);
        }
        int c = color(r, g, bl), d = color(r * 0.42F + lit * 0.9F, g * 0.42F + lit * 0.5F, bl * 0.42F + lit * 0.2F);
        for (int i = 0; i < 4; i++) b.addVertex(x + px[i + 4], y + y1, z + pz[i + 4]).setUv(i == 1 || i == 2 ? 0.2F : 0, i >= 2 ? 0.2F : 0).setColor(c);
        for (int i = 0; i < 4; i++) b.addVertex(x + px[i], y + y0, z + pz[i]).setUv(i == 1 || i == 2 ? 0.2F : 0, i >= 2 ? 0.2F : 0).setColor(d);
    }
}
