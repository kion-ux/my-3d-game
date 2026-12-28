package dev.kiso.ninkai.client.yasha.shino;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import dev.kiso.ninkai.client.yasha.Mizukagami;
import dev.kiso.ninkai.util.NkId;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.phys.Vec3;

/**
 * 銀竹の林。雨の一筋ずつが、鋼の竹になった物。岸を囲んで生える林と、天から切っ先を下げて降る刃の二つを持つ。
 * 水鏡の上に立つ物として、表と逆さの二度描かれる。時刻は世界の時計で測るので、呼び出しは始めと変わり目の一度ずつでよい。
 */
final class Ginchiku implements Mizukagami.Tatsu {
    private static final ResourceLocation GIN = NkId.of("textures/yasha/gin.png");
    private static final float U = 24 / 64F, UK = 48 / 64F;
    static final Ginchiku I = new Ginchiku();

    private record Take(float x, float z, float yaw, float tall, float wide, float phase, float shade, float late) {}

    /** 一斉に降る刃。wait tick 後に水へ着く */
    private static final class Nami {
        final List<Take> l = new ArrayList<>();
        Vec3 c;
        long at;
        int wait;
    }

    private final List<Take> grove = new ArrayList<>();
    private final List<Nami> waves = new ArrayList<>();
    private Vec3 home = Vec3.ZERO;
    private long grown = -1, cut = -1;
    private Vec3 slope = new Vec3(1, 0, 0);
    private float high;

    private Ginchiku() {}

    private static long now() {
        return Minecraft.getInstance().level == null ? 0 : Minecraft.getInstance().level.getGameTime();
    }

    void clear() {
        grove.clear();
        waves.clear();
        grown = cut = -1;
        Mizukagami.unstand(this);
    }

    /** from から外へ、林が湧き立つ */
    void grow(Vec3 home, Vec3 from, long seed) {
        this.home = home;
        grown = now();
        cut = -1;
        grove.clear();
        RandomSource r = RandomSource.create(seed);
        for (int i = 0; i < 300; i++) {
            // 岸に近いほど濃く、内にはまばら
            double a = r.nextDouble() * Mth.TWO_PI, d = 10.2 + 11.5 * Math.pow(r.nextDouble(), 0.8) + 0.8 * Math.sin(a * 6);
            float x = (float) (Math.cos(a) * d), z = (float) (Math.sin(a) * d);
            float late = (float) (Math.hypot(home.x + x - from.x, home.z + z - from.z) * 0.75) + r.nextFloat() * 5;
            grove.add(new Take(x, z, r.nextFloat() * Mth.PI, 6.5F + 5.5F * r.nextFloat(), 0.20F + 0.13F * r.nextFloat(), r.nextFloat() * 6.28F, 0.70F + 0.42F * r.nextFloat(), late));
        }
        Mizukagami.stand(this);
    }

    /** c のまわり r に、wait 後に届く刃の雨。dry（c からの x,z の並び）の円の中には降らない */
    void rain(Vec3 c, long seed, int wait, float radius, float[] dry, float keep) {
        Nami n = new Nami();
        n.c = c;
        n.at = now();
        n.wait = wait;
        RandomSource r = RandomSource.create(seed);
        float step = 1.12F;
        for (float x = -radius; x <= radius; x += step) for (float z = -radius; z <= radius; z += step) {
            float px = x + (r.nextFloat() - 0.5F) * 0.85F, pz = z + (r.nextFloat() - 0.5F) * 0.85F;
            if (px * px + pz * pz > radius * radius) continue;
            boolean in = false;
            for (int i = 0; i + 1 < dry.length; i += 2) in |= Mth.square(px - dry[i]) + Mth.square(pz - dry[i + 1]) < keep * keep;
            if (in) continue;
            n.l.add(new Take(px, pz, r.nextFloat() * Mth.PI, 3.6F + 1.6F * r.nextFloat(), 0.17F + 0.08F * r.nextFloat(), r.nextFloat() * 6.28F, 0.80F + 0.35F * r.nextFloat(), r.nextFloat()));
        }
        waves.add(n);
        Mizukagami.stand(this);
    }

    /** 林をまるごと斬る。切り口は dir へ傾く。すぐには落ちない */
    void sever(Vec3 dir, float at) {
        cut = now();
        slope = dir;
        high = at;
    }

    boolean standing() {
        return grown >= 0;
    }

    @Override
    public void draw(Vec3 cam, float pt, boolean flipped) {
        float t = now() - grown + pt;
        waves.removeIf(n -> now() - n.at > n.wait + 34);
        if (cut >= 0 && now() - cut > 90) {
            grove.clear();
            grown = -1;
        }
        if (grove.isEmpty() && waves.isEmpty()) {
            Mizukagami.unstand(this);
            return;
        }
        RenderSystem.setShader(GameRenderer::getPositionTexColorShader);
        RenderSystem.setShaderTexture(0, GIN);
        RenderSystem.enableDepthTest();
        RenderSystem.depthMask(true);
        RenderSystem.disableCull();
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        BufferBuilder b;
        if (!flipped && !waves.isEmpty()) {
            RenderSystem.depthMask(false);
            b = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);
            for (Nami n : waves) shadows(b, n, cam, now() - n.at + pt);
            MeshData d = b.build();
            if (d != null) BufferUploader.drawWithShader(d);
            RenderSystem.depthMask(true);
        }
        b = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);
        for (Take k : grove) grove(b, k, cam, t, cut < 0 ? -1 : now() - cut + pt, flipped);
        for (Nami n : waves) falling(b, n, cam, now() - n.at + pt, flipped);
        MeshData d = b.build();
        if (d != null) BufferUploader.drawWithShader(d);
        RenderSystem.enableCull();
        RenderSystem.disableBlend();
    }

    private void grove(BufferBuilder b, Take k, Vec3 cam, float t, float sinceCut, boolean flipped) {
        float g = Mth.clamp((t - k.late) / 9F, 0, 1), up = 1 - (1 - g) * (1 - g) * (1 - g);
        if (up <= 0.01F) return;
        float px = (float) (home.x + k.x - cam.x), py = (float) (home.y - cam.y), pz = (float) (home.z + k.z - cam.z), near = px * px + pz * pz;
        if (!flipped && near < 6) return;
        float tall = k.tall * up * (1 + 0.10F * Mth.sin(Math.min(t - k.late, 26) * 0.55F) * Mth.clamp(1 - (t - k.late) / 26F, 0, 1));
        // 風。根は動かず、先だけがゆれる
        float bx = tall * 0.045F * Mth.sin(t * 0.05F + k.phase + k.x * 0.2F), bz = tall * 0.04F * Mth.sin(t * 0.043F + k.phase * 1.3F);
        float hc = high + 0.055F * (float) (k.x * slope.x + k.z * slope.z);
        if (sinceCut < 9 || hc >= tall) {
            stalk(b, k, px, py, pz, 0, tall, bx, bz, tall, 1, 1);
            leaves(b, k, px, py, pz, tall, bx, bz, 1);
            return;
        }
        // 斬られた下半分は残り、上半分は切り口を滑って倒れる。倒れ切る前に、雨へ戻る
        float s = sinceCut - 9 - 3 * k.late / 20F, gone = Mth.clamp((s - 26 - 6 * k.shade) / 12F, 0, 1);
        if (gone < 1) stalk(b, k, px, py, pz, 0, hc * (1 - gone), bx * 0.05F, bz * 0.05F, hc, 1 - 0.4F * gone, 0);
        if (s < 0) s = 0;
        float slide = Math.min(1.3F, 0.012F * s * s), drop = 0.0085F * s * s, lean = Math.min(1.35F, 0.0021F * s * s), a = 1 - Mth.clamp((s - 24) / 10F, 0, 1);
        if (a <= 0.02F) return;
        float base = Math.max(0.05F, hc - 0.35F * slide - drop), dx = (float) slope.x, dz = (float) slope.z;
        float sx = Mth.sin(lean) * dx, sy = Mth.cos(lean), sz = Mth.sin(lean) * dz, len = tall - hc;
        float x0 = px + dx * slide, y0 = py + base, z0 = pz + dz * slide;
        beam(b, k, x0, y0, z0, sx, sy, sz, len, a);
    }

    /** 真っすぐな一本を、向きを決めて置く（倒れる竹・降る刃）。先は切っ先 */
    private static void beam(BufferBuilder b, Take k, float x, float y, float z, float dx, float dy, float dz, float len, float a) {
        float tip = Math.min(len, k.wide * 6.5F), body = len - tip;
        int c0 = tone(0.62F * k.shade, a), c1 = tone(0.95F * k.shade, a), c2 = tone(1.16F * k.shade, a);
        for (int q = 0; q < 2; q++) {
            float w = k.wide, p = k.yaw + q * 1.5708F, sx = Mth.cos(p) * w * dy, sz = Mth.sin(p) * w * dy, sy = -(Mth.cos(p) * dx + Mth.sin(p) * dz) * w;
            float v = body / (k.wide * 13);
            quad(b, x, y, z, x + dx * body, y + dy * body, z + dz * body, sx, sy, sz, 0, U, v, 0, c0, c1);
            quad(b, x + dx * body, y + dy * body, z + dz * body, x + dx * len, y + dy * len, z + dz * len, sx, sy, sz, U, UK, 96 / 256F, 0, c1, c2);
        }
    }

    /** 根から立つ一本。二節でしなう */
    private static void stalk(BufferBuilder b, Take k, float px, float py, float pz, float from, float to, float bx, float bz, float tall, float a, int tipped) {
        if (to <= from) return;
        float tip = tipped > 0 ? Math.min(to * 0.4F, k.wide * 6.5F) : 0, body = to - tip, mid = body * 0.55F;
        int c0 = tone(0.34F * k.shade, a), c1 = tone(0.72F * k.shade, a), c2 = tone(1.02F * k.shade, a), c3 = tone(1.22F * k.shade, a);
        for (int q = 0; q < 2; q++) {
            float p = k.yaw + q * 1.5708F, sx = Mth.cos(p) * k.wide, sz = Mth.sin(p) * k.wide, u = k.wide * 13;
            float m = Mth.square(mid / tall), n = Mth.square(body / tall), e = Mth.square(to / tall);
            quad(b, px, py + from, pz, px + bx * m, py + mid, pz + bz * m, sx, 0, sz, 0, U, mid / u, 0, c0, c1);
            quad(b, px + bx * m, py + mid, pz + bz * m, px + bx * n, py + body, pz + bz * n, sx, 0, sz, 0, U, body / u, mid / u, c1, c2);
            if (tip > 0) quad(b, px + bx * n, py + body, pz + bz * n, px + bx * e, py + to, pz + bz * e, sx, 0, sz, U, UK, 96 / 256F, 0, c2, c3);
        }
    }

    private static void leaves(BufferBuilder b, Take k, float px, float py, float pz, float tall, float bx, float bz, float a) {
        for (int i = 0; i < 3; i++) {
            float h = tall * (0.52F + 0.14F * i), p = k.yaw + i * 2.3F, w = 0.42F + 0.12F * k.shade, m = Mth.square(h / tall), ox = Mth.cos(p + 1.57F) * 0.12F, oz = Mth.sin(p + 1.57F) * 0.12F;
            int c = tone((0.62F + 0.14F * i) * k.shade, a), d = tone((0.95F + 0.12F * i) * k.shade, a);
            quad(b, px + bx * m + ox, py + h, pz + bz * m + oz, px + bx * m + ox * 5, py + h - w * 2.4F, pz + bz * m + oz * 5, Mth.cos(p) * w, 0, Mth.sin(p) * w, U, UK, 96 / 256F, 160 / 256F, c, d);
        }
    }

    private static void falling(BufferBuilder b, Nami n, Vec3 cam, float t, boolean flipped) {
        for (Take k : n.l) {
            float px = (float) (n.c.x + k.x - cam.x), py = (float) (n.c.y - cam.y), pz = (float) (n.c.z + k.z - cam.z);
            float land = n.wait + 1.5F * k.late, y, len = k.tall, a = 1;
            if (t < land) {
                // 天で切っ先を下げ、じりじりと降りて、終いの五つで落ちる
                float in = 1 - (float) Math.pow(1 - Mth.clamp((t - 4 * k.late) / 12F, 0, 1), 3), hang = 7.2F + 1.6F * k.late - 0.9F * Mth.clamp(t / land, 0, 1) + 0.07F * Mth.sin(t * 1.9F + k.phase);
                float f = Mth.clamp((t - land + 5) / 5F, 0, 1);
                y = Mth.lerp(f * f, hang + 12 * (1 - in), -0.35F);
                a = in;
            } else {
                // 水に立って、震え、ほどけて水へ戻る
                float s = t - land, melt = Mth.clamp((s - 5) / 8F, 0, 1);
                y = -0.35F;
                len = k.tall * (1 - melt * melt);
                a = 1 - 0.55F * melt;
                if (len < 0.45F) continue;
                px += 0.03F * Mth.sin(s * 2.6F + k.phase) * Mth.clamp(1 - s / 8, 0, 1);
            }
            if (a <= 0.03F || !flipped && px * px + pz * pz < 1.1F && y < 3 - py) continue;
            // 切っ先が下。根は上
            beam(b, k, px, py + y + len, pz, 0, -1, 0, len, a);
        }
    }

    /** 水に落ちる影。刃が近いほど濃く、締まる */
    private static void shadows(BufferBuilder b, Nami n, Vec3 cam, float t) {
        float k = Mth.clamp(t / n.wait, 0, 1), out = 1 - Mth.clamp((t - n.wait - 6) / 10F, 0, 1);
        int c = (int) (255 * Mth.clamp(0.25F + 0.60F * k, 0, 1) * out * Mth.clamp(t / 8F, 0, 1)) << 24 | 0xFFFFFF;
        float s = 0.62F - 0.26F * k;
        for (Take q : n.l) {
            float x = (float) (n.c.x + q.x - cam.x), y = (float) (n.c.y + 0.035 - cam.y), z = (float) (n.c.z + q.z - cam.z);
            b.addVertex(x - s, y, z - s).setUv(UK, 0).setColor(c);
            b.addVertex(x - s, y, z + s).setUv(UK, 16 / 256F).setColor(c);
            b.addVertex(x + s, y, z + s).setUv(1, 16 / 256F).setColor(c);
            b.addVertex(x + s, y, z - s).setUv(1, 0).setColor(c);
        }
    }

    private static void quad(BufferBuilder b, float x0, float y0, float z0, float x1, float y1, float z1, float sx, float sy, float sz, float u0, float u1, float v0, float v1, int c0, int c1) {
        b.addVertex(x0 - sx, y0 - sy, z0 - sz).setUv(u0, v0).setColor(c0);
        b.addVertex(x0 + sx, y0 + sy, z0 + sz).setUv(u1, v0).setColor(c0);
        b.addVertex(x1 + sx, y1 + sy, z1 + sz).setUv(u1, v1).setColor(c1);
        b.addVertex(x1 - sx, y1 - sy, z1 - sz).setUv(u0, v1).setColor(c1);
    }

    private static int tone(float v, float a) {
        int r = (int) (Mth.clamp(v * 0.94F, 0, 1) * 255), g = (int) (Mth.clamp(v, 0, 1) * 255), b = (int) (Mth.clamp(v * 1.05F, 0, 1) * 255);
        return (int) (Mth.clamp(a, 0, 1) * 255) << 24 | r << 16 | g << 8 | b;
    }
}
