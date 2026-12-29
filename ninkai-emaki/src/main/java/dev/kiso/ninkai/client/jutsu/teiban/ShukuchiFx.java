package dev.kiso.ninkai.client.jutsu.teiban;

import dev.kiso.ninkai.client.fx.Curve;
import dev.kiso.ninkai.client.fx.FxCapture;
import dev.kiso.ninkai.client.fx.FxContext;
import dev.kiso.ninkai.client.fx.FxDebris;
import dev.kiso.ninkai.client.fx.FxDraw;
import dev.kiso.ninkai.client.fx.FxEngine;
import dev.kiso.ninkai.client.fx.FxGround;
import dev.kiso.ninkai.client.fx.FxModel;
import dev.kiso.ninkai.client.fx.FxNode;
import dev.kiso.ninkai.client.fx.FxRamp;
import dev.kiso.ninkai.client.fx.FxRegistry;
import dev.kiso.ninkai.client.fx.FxScreen;
import dev.kiso.ninkai.client.fx.FxStyle;
import dev.kiso.ninkai.client.jutsu.BodyFx;
import dev.kiso.ninkai.client.jutsu.CoreCurve;
import dev.kiso.ninkai.combat.entity.JutsuZone;
import dev.kiso.ninkai.util.NkId;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import javax.annotation.Nullable;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

import static dev.kiso.ninkai.jutsu.pack.teiban.Shukuchi.*;

/**
 * 題: 道のほうが、屏風のように畳まれて足もとへ来る。
 * 畳まれる土地は十二扇。表はその場の本物の地面、裏は金屏風（同じ道の四季）。省いた道のりは源氏雲が隠す。
 * 見ている人の近い側を軸にして畳む。術者の側から見れば標が寄ってきて、標の側から見れば術者が寄ってくる。
 */
public final class ShukuchiFx {
    private static final FxStyle BYOUBU = FxStyle.texture(NkId.of("textures/fx_mesh/shukuchi/byoubu.png")).lit(0.80F).glow(0.10F).bloom(0.04F).soft(0).solid(true),
        KUMO = FxStyle.texture(NkId.of("textures/fx_mesh/shukuchi/kumo.png")).lit(0.55F).glow(0.24F).bloom(0.10F).soft(0);
    private static final FxRamp KIN = FxRamp.stops(0F, 0x6A3E10, 0.35F, 0xC8942C, 0.7F, 0xF4D878, 1F, 0xFFFBE4), TUTI = FxRamp.stops(0F, 0x3A2A1C, 0.5F, 0x86684A, 1F, 0xD0B898);
    private static final Map<Integer, Shirube> TATI = new HashMap<>();
    /** 道の幅の半分 */
    private static final double HABA = 1.5;

    private ShukuchiFx() {}

    public static void register() {
        FxRegistry.registerEntity("ninpo/shukuchi_shirube/shirube", (JutsuZone e) -> new Shirube(e));
        FxRegistry.register("ninpo/shukuchi_shirube/tatu", ShukuchiFx::tatu);
        FxRegistry.register("ninpo/shukuchi_shirube/suzu", ShukuchiFx::suzu);
        FxRegistry.register("ninpo/shukuchi_shirube/tatamu", c -> kaku(c, false));
        FxRegistry.register("ninpo/shukuchi_shirube/tatamu_saki", c -> kaku(c, true));
    }

    /** 術者の側と標の側、両方に知らせが来る。近い側の見え方だけを出す。本人には、またぐ前も後も */
    private static void kaku(FxContext c, boolean saki) {
        Vec3 r = new Vec3(c.param(0, 0), c.param(1, 0), c.param(2, 0)), o = saki ? c.pos.subtract(r) : c.pos, g = o.add(r), eye = Minecraft.getInstance().gameRenderer.getMainCamera().getPosition();
        boolean mine = c.entity() == Minecraft.getInstance().player;
        if (mine || saki == eye.distanceToSqr(g) < eye.distanceToSqr(o)) FxEngine.add(new Miti(c, o, g, saki, mine));
    }

    // ------------------------------------------------------------ 標

    /** 石の道しるべ。土からせり上がり、鈴を提げて立っている */
    private static final class Shirube extends BodyFx<JutsuZone> {
        final FxModel isi = new FxModel("jutsu/shirube").play("shirube/tatu");
        final FxStyle s = isi.plain();
        final float muki;
        int naru = -1, kakusu;

        Shirube(JutsuZone e) {
            super(e);
            muki = e.fxParam();
            TATI.put(e.getId(), this);
        }

        @Override
        protected void update() {
            if (age == 17) isi.play("shirube/idle");
            if (naru >= 0 && --naru == 0) isi.play("shirube/idle");
            if (kakusu > 0) kakusu--;
        }

        void naru() {
            naru = 36;
            isi.play("shirube/naru");
        }

        @Override
        public void render(FxDraw d, float partial) {
            if (kakusu > 0) return;
            float f = CoreCurve.in(e.fade(partial));
            if (f >= 1) return;
            isi.draw(d.at(e.at(partial).add(0, -1.5 * f, 0)).rotY(muki), 1, s);
        }

        @Override
        public void end() {
            TATI.remove(e.getId());
        }
    }

    private static void tatu(FxContext c) {
        c.debris(c.pos.add(0, 0.1, 0), new Vec3(0, 1, 0), 55, 0.20F, 14, 0.13F);
        c.emit("smoke_poof_small").ramp(TUTI).matte().ring(0.45F, 0.1F).outward().lift(0.3F).speed(0.03F, 0.09F).drag(0.88F).life(14, 26).size(0.25F, 0.5F).alpha(0.6F, Curve.HOLD_FADE).burst(12);
        c.after(4, () -> c.emit("light_sparkle").ramp(KIN).glow(0.6F).bloom(0.3F).at(c.pos.add(0, 0.85, 0)).sphere(0.3F).outward().speed(0.01F, 0.05F).drag(0.9F).life(8, 14).size(0.08F, 0.18F).burst(5));
        FxScreen.shake(0.10F, 5, c.pos, 10);
        FxGround g = c.ground(3);
        FxStyle wa = FxStyle.brushRing(0.84F, 0.10F).ramp(KIN).glow(0.35F).bloom(0.15F).lit(0);
        c.draw(3, 12, (d, t, age) -> d.groundRing(wa.alpha(0.8F * (1 - t)).erode(t * 0.7F), c.pos, 0.3F + 1.5F * CoreCurve.out(t), 0.7F + 1.6F * CoreCurve.out(t), 0.04F, g));
    }

    private static void suzu(FxContext c) {
        Shirube s = c.entity() == null ? null : TATI.get(c.entity().getId());
        if (s != null) s.naru();
        FxStyle wa = FxStyle.brushRing(0.88F, 0.06F).ramp(KIN).glow(0.45F).bloom(0.2F).lit(0);
        for (int i = 0; i < 3; i++) c.draw(i * 7, 14, (d, t, age) -> d.at(c.pos.add(0, 0.85, 0)).floor(wa.alpha(0.7F * (1 - t)).erode(t * 0.5F), 0.2F + 1.3F * CoreCurve.out(t), 0.2F + 1.3F * CoreCurve.out(t)));
    }

    // ------------------------------------------------------------ 畳まれる道

    /** 表の地面の一枚。扇の番号と、扇の中の場所 */
    private record Masu(int sen, float a0, float a1, float w0, float w1) {}

    private static final class Miti extends FxNode {
        final FxContext c;
        /** 軸のある側と、寄ってくる側 */
        final Vec3 o, g, f, s;
        /** 軸の人から、最初の折れ目まで。標の側では、またいできた人の背中のうしろから */
        final double temae;
        final double len;
        final boolean saki, mine;
        final Map<FxStyle, List<Masu>> omote = new LinkedHashMap<>();
        final Map<String, FxStyle> iro = new HashMap<>();
        final double[] y0 = new double[SEN + 1], x = new double[SEN + 1], y = new double[SEN + 1];
        final FxModel isi = new FxModel("jutsu/shirube").play("shirube/idle");
        final FxStyle si = isi.plain();
        final float isiYaw;
        final FxGround moto;
        @Nullable FxCapture hito;
        float[] ura = new float[SEN * 48 * 4];
        int n;

        Miti(FxContext c, Vec3 o, Vec3 g, boolean saki, boolean mine) {
            super(-1);
            this.c = c;
            this.saki = saki;
            this.mine = mine;
            this.o = saki ? g : o;
            this.g = saki ? o : g;
            Vec3 d = this.g.subtract(this.o).multiply(1, 0, 1);
            f = d.normalize();
            s = new Vec3(-f.z, 0, f.x);
            temae = saki ? 1.8 : TEMAE;
            len = Math.max(1.2, d.length() - temae - SAKI);
            Shirube t = c.targetEntity() == null ? null : TATI.get(c.targetEntity().getId());
            isiYaw = t == null ? 0 : t.muki;
            if (t != null && !saki && d.length() < 26) t.kakusu = MATAGU + 1;
            hakaru();
            moto = FxGround.around(c.level, this.o, 4);
            if (!mine || !saki) FxScreen.shake(0.08F, KURU, this.o, 14);
            if (mine && saki) c.after(KURU + 1, () -> FxScreen.chroma(0.35F, 6));
        }

        /** 道すじの高さと、表に貼る本物の地面 */
        private void hakaru() {
            double yy = o.y;
            for (int i = 0; i <= SEN; i++) {
                Vec3 p = o.add(f.scale(temae + len * i / SEN));
                FxGround q = FxGround.around(c.level, new Vec3(p.x, Mth.lerp(i / (double) SEN, yy, g.y), p.z), 1);
                y0[i] = q.height(p.x, p.z);
            }
            int dan = Mth.clamp((int) Math.round(len / SEN), 1, 5);
            for (int i = 0; i < SEN; i++) for (int k = 0; k < dan; k++) for (int w = 0; w < 3; w++) haru(i, k / (float) dan, (k + 1F) / dan, w, temae + len * (i + (k + 0.5) / dan) / SEN, Mth.lerp((k + 0.5) / dan, y0[i], y0[i + 1]));
            for (int k = 0; k < 3; k++) for (int w = 0; w < 3; w++) haru(SEN, k / 3F, (k + 1) / 3F, w, temae + len + (k + 0.5) * NIWA / 3, y0[SEN]);
        }

        private void haru(int sen, float a0, float a1, int w, double far, double yy) {
            Vec3 p = o.add(f.scale(far)).add(s.scale((w - 1) * HABA * 2 / 3));
            BlockState b = FxDebris.below(c.level, new Vec3(p.x, yy + 0.05, p.z));
            if (b == null) b = Blocks.DIRT.defaultBlockState();
            BlockPos at = BlockPos.containing(p.x, yy - 0.4, p.z);
            BlockState ue = b;
            // 草の色は場所で変わるので、二ブロックごとに引き直す
            FxStyle st = iro.computeIfAbsent(b + "/" + (at.getX() >> 1) + "/" + (at.getZ() >> 1), k -> FxStyle.top(ue, at).lit(1).glow(0).bloom(0).soft(0).solid(true));
            omote.computeIfAbsent(st, k -> new ArrayList<>()).add(new Masu(sen, a0, a1, w / 3F * 2 - 1, (w + 1) / 3F * 2 - 1));
        }

        /** 標（術者）の立つ土地の奥行き */
        static final double NIWA = 2.7;

        /** 畳み具合。0=ひらいた道、1=畳みきり。軸に近い扇から折れる */
        float k(int pair, float a) {
            float t = a < MATAGU ? (a - TATAMU - pair * 0.6F) / 7.5F : 1 - (a - MATAGU - 0.5F - (SEN / 2 - 1 - pair) * 0.55F) / (HIRAKU - 4.5F);
            return CoreCurve.smooth(t);
        }

        /** 地面が巻き取られて、絵が出ている割合 */
        float maku(int sen, float a) {
            return CoreCurve.smooth((k(sen / 2, a) - 0.18F) / 0.55F);
        }

        /** 扇の折れ目を、近い方から順に置いていく */
        void oru(float a) {
            float sizumu = a < MATAGU ? CoreCurve.smooth((a - TATAMU - 8.5F) / 4F) : 1 - CoreCurve.smooth((a - MATAGU) / 4F);
            double l0 = len / SEN, take = Math.min(l0 * 1.02, 2.5);
            x[0] = temae;
            y[0] = Mth.lerp(k(0, a), y0[0], o.y) + 0.04;
            for (int i = 0; i < SEN; i++) {
                float k = k(i / 2, a);
                double l = Mth.lerp(k, l0, take) * Mth.lerp(sizumu, 1, Math.min(1, 0.42 / take)), th = k * 1.53;
                x[i + 1] = x[i] + Math.max(l * Math.cos(th), 0.085);
                double soko = Mth.lerp(k, y0[i + 1], o.y) + 0.04 + (k > 0.01 && k < 0.99 ? 0.02 : 0);
                y[i + 1] = i % 2 == 0 ? soko + l * Math.sin(th) : soko;
            }
        }

        private void kado(float[] v, Vec3 p, float u, float w, float sh) {
            int q = n;
            v[q] = (float) p.x;
            v[q + 1] = (float) p.y;
            v[q + 2] = (float) p.z;
            v[q + 3] = u;
            v[q + 4] = w;
            v[q + 5] = sh;
            n += 6;
        }

        /** 表裏どちらからも見える四角 */
        private void men(float[] v, Vec3 a, Vec3 b, Vec3 c, Vec3 d, float u0, float v0, float u1, float v1, float sh) {
            kado(v, a, u0, v0, sh);
            kado(v, b, u1, v0, sh);
            kado(v, c, u1, v1, sh);
            kado(v, d, u0, v1, sh);
            kado(v, d, u0, v1, sh);
            kado(v, c, u1, v1, sh);
            kado(v, b, u1, v0, sh);
            kado(v, a, u0, v0, sh);
        }

        Vec3 at(double far, double yy, double w) {
            return new Vec3(o.x + f.x * far + s.x * w * HABA, yy, o.z + f.z * far + s.z * w * HABA);
        }

        @Override
        protected void tick() {
            if (hito == null && age <= 2 && c.entity() != null && saki) hito = utusu(c.entity());
            if (age == MATAGU - 1 && !saki && !mine && c.entity() != null) hito = utusu(c.entity());
            if (age < MATAGU + HIRAKU && age % 2 == 0 && !(mine && saki && age < MATAGU)) {
                // 折れ目から金の粉と土ぼこり
                oru(age);
                int i = c.random.nextInt(SEN / 2) * 2 + 1;
                float k = k(i / 2, age);
                if (k > 0.05F && k < 0.95F) {
                    Vec3 a = at(x[i], y[i], c.rand(-1, 1));
                    c.emit("light_sparkle").ramp(KIN).glow(0.6F).bloom(0.3F).at(a).sphere(0.3F).outward().speed(0.01F, 0.05F).gravity(0.004F).drag(0.94F).life(12, 24).size(0.06F, 0.15F).burst(3);
                    c.emit("smoke_poof_small").ramp(TUTI).matte().at(at(x[i - 1], y[i - 1], c.rand(-1, 1))).sphere(0.3F).outward().lift(0.2F).speed(0.01F, 0.05F).drag(0.9F).life(12, 22).size(0.25F, 0.5F).alpha(0.45F, Curve.HOLD_FADE).burst(2);
                }
            }
            if (age == KURU && !(mine && saki)) {
                FxScreen.shake(0.14F, 4, o, 8);
                c.emit("smoke_poof_small").ramp(TUTI).matte().at(at(x[SEN], o.y + 0.1, 0)).sphere(0.8F).outward().speed(0.03F, 0.10F).drag(0.88F).life(12, 22).size(0.3F, 0.6F).alpha(0.5F, Curve.HOLD_FADE).burst(8);
            }
            if (age > MATAGU + HIRAKU + 12) kill();
            if (mine && !saki && age >= MATAGU) kill();
        }

        @Nullable
        static FxCapture utusu(Entity e) {
            FxCapture q = FxCapture.entity(e, 1);
            return q == null || q.isEmpty() || q.texture == null ? null : q;
        }

        @Override
        protected void render(FxDraw d, float a) {
            if (mine && saki && a < MATAGU || mine && !saki && a >= MATAGU) return;
            if (a < MATAGU + HIRAKU + 1 && a > TATAMU - 1) {
                oru(a);
                byoubu(d, a);
            }
            kumo(d, a);
        }

        private void byoubu(FxDraw d, float a) {
            // 表: 本物の地面
            for (Map.Entry<FxStyle, List<Masu>> e : omote.entrySet()) {
                float[] v = new float[e.getValue().size() * 48];
                n = 0;
                for (Masu m : e.getValue()) {
                    boolean owari = m.sen == SEN;
                    double xa = owari ? x[SEN] : x[m.sen], xb = owari ? x[SEN] + NIWA : x[m.sen + 1], ya = owari ? y[SEN] : y[m.sen], yb = owari ? y[SEN] : y[m.sen + 1];
                    double dx = xb - xa, dy = yb - ya, l = Math.max(1e-4, Math.hypot(dx, dy));
                    // 上を向くほど明るく、手前へ起きた面は少し暗く
                    float sh = (float) (0.60 + 0.40 * dx / l + 0.10 * dy / l);
                    // 起き上がるにつれて、地面は谷の側へ巻き取られ、下から金屏風の絵が出てくる
                    float a0 = m.a0, a1 = m.a1, nokori = owari ? 1 : 1 - maku(m.sen, a);
                    if (m.sen % 2 == 0) a1 = Math.min(a1, nokori);
                    else a0 = Math.max(a0, 1 - nokori);
                    if (a1 - a0 < 0.001F) continue;
                    float t0 = (m.a1 - a1) / (m.a1 - m.a0), t1 = (m.a1 - a0) / (m.a1 - m.a0);
                    double p0 = xa + dx * a0, p1 = xa + dx * a1, q0 = ya + dy * a0 + 0.02, q1 = ya + dy * a1 + 0.02;
                    men(v, at(p1, q1, m.w0), at(p1, q1, m.w1), at(p0, q0, m.w1), at(p0, q0, m.w0), 0, t0, 1, t1, sh);
                }
                d.at(0, 0, 0).mesh(e.getKey(), v);
            }
            // 裏: 金屏風と、扇の厚み
            java.util.Arrays.fill(ura, 0);
            n = 0;
            for (int i = 0; i < SEN; i++) {
                double dx = x[i + 1] - x[i], dy = y[i + 1] - y[i], l = Math.max(1e-4, Math.hypot(dx, dy)), nx = dy / l * 0.05, ny = -dx / l * 0.05;
                float u = (i % 3) / 3F, w = (i / 3 % 2) / 2F, sh = (float) (0.86 + 0.14 * Math.abs(dy) / l);
                Vec3 p = at(x[i + 1] + nx, y[i + 1] + ny, -1), q = at(x[i + 1] + nx, y[i + 1] + ny, 1), r = at(x[i] + nx, y[i] + ny, 1), t = at(x[i] + nx, y[i] + ny, -1);
                men(ura, p, q, r, t, u, w, u + 1 / 3F, w + 0.5F, sh);
                // 表の絵。山の側が上
                boolean ue = i % 2 == 0;
                men(ura, at(x[i + 1], y[i + 1] + 0.01, -1), at(x[i + 1], y[i + 1] + 0.01, 1), at(x[i], y[i] + 0.01, 1), at(x[i], y[i] + 0.01, -1), ue ? u : u + 1 / 3F, ue ? w : w + 0.5F, ue ? u + 1 / 3F : u, ue ? w + 0.5F : w, 1.06F);
                // 両わきの框
                float b = 0.004F;
                men(ura, at(x[i + 1], y[i + 1], -1), p, t, at(x[i], y[i], -1), u + b, w + 0.1F, u + b * 2, w + 0.4F, 1);
                men(ura, at(x[i + 1], y[i + 1], 1), q, r, at(x[i], y[i], 1), u + b, w + 0.1F, u + b * 2, w + 0.4F, 1);
            }
            d.at(0, 0, 0).mesh(BYOUBU, ura);
            // 寄ってくる側: 標と、またいだ人
            Vec3 owari = at(x[SEN] + SAKI, y[SEN] + 0.02, 0);
            if (!saki) {
                isi.draw(d.at(owari).rotY(isiYaw), 1, si);
                if (hito != null && a >= MATAGU) d.at(owari.subtract(f.scale(1.05))).captured(FxStyle.texture(hito.texture).lit(1).glow(0).bloom(0).soft(0).solid(true), hito);
            } else if (hito != null && a < MATAGU) {
                d.at(at(x[SEN] + SAKI + temae, y[SEN] + 0.02, 0)).captured(FxStyle.texture(hito.texture).lit(1).glow(0).bloom(0).soft(0).solid(true), hito);
            }
        }

        private static float hash(int n) {
            float q = Mth.sin(n * 12.9898F + 4.1F) * 43758.547F;
            return q - Mth.floor(q);
        }

        /** 源氏雲。省かれた道のりの上を、左右から寄せて隠す。畳まれた分だけ増え、道が開くと散る */
        private void kumo(FxDraw d, float a) {
            double all = len + SAKI + 2;
            int m = Math.min(34, (int) (all / 0.85) + 3), up = m / 2;
            float[] v = new float[(m + up) * 48];
            n = 0;
            for (int i = 0; i < m + up; i++) {
                boolean tatu = i >= m;
                float h0 = hash(i * 3 + 1), h1 = hash(i * 3 + 2), h2 = hash(i * 3 + 3);
                double far = temae + 1.6 + (all - 1.2) * (tatu ? (i - m + h0) / up : (i + 0.5F * h0) / m);
                int gawa = i % 2 == 0 ? -1 : 1;
                float de = CoreCurve.out((a - 1 - 5 * h1) / 7F), hiku = CoreCurve.in((a - MATAGU - 2 - (float) (far / all) * 7) / 9F), k = de * (1 - hiku);
                if (k <= 0.01F) continue;
                double w = tatu ? gawa * (2.0 + 1.3 * h2) : gawa * (0.5 + 1.2 * h2), yoko = w + gawa * (1 - k) * 4.5, takasa = tatu ? 0.35 + 1.1 * h1 : 0.10 + 0.012 * i;
                // 畳んだ屏風の上には掛からない
                double yy = Mth.lerp(Mth.clamp((far - temae) / len, 0, 1), o.y, g.y);
                int j = (int) Mth.clamp((far - temae) / len * SEN, 0, SEN);
                yy = Math.max(yy - 2, y0[j]) + takasa + 0.04 * Mth.sin(a * 0.12F + i);
                double hx = (1.7 + 1.0 * h2) * (0.35 + 0.65 * k), hy = hx * (tatu ? 0.25 : 0.34);
                far += 0.25 * Mth.sin(a * 0.05F + i * 2) * (tatu ? 1 : 0.4);
                Vec3 c0 = o.add(f.scale(far)).add(s.scale(yoko)), e = f.scale(hx), t = tatu ? new Vec3(0, hy, 0).add(s.scale(gawa * 0.25 * hy)) : s.scale(hy);
                Vec3 p = new Vec3(c0.x, yy, c0.z);
                float r = (i % 3) / 3F;
                men(v, p.subtract(e).add(t), p.add(e).add(t), p.add(e).subtract(t), p.subtract(e).subtract(t), h0 > 0.5F ? 0 : 1, r + 0.004F, h0 > 0.5F ? 1 : 0, r + 1 / 3F - 0.004F, tatu ? 1.0F : 1.5F);
            }
            if (n > 0) d.at(0, 0, 0).mesh(KUMO, v);
        }
    }
}
