package dev.kiso.ninkai.client.jutsu.teiban;

import dev.kiso.ninkai.client.fx.Curve;
import dev.kiso.ninkai.client.fx.FxContext;
import dev.kiso.ninkai.client.fx.FxDraw;
import dev.kiso.ninkai.client.fx.FxEngine;
import dev.kiso.ninkai.client.fx.FxNode;
import dev.kiso.ninkai.client.fx.FxPath;
import dev.kiso.ninkai.client.fx.FxRamp;
import dev.kiso.ninkai.client.fx.FxRegistry;
import dev.kiso.ninkai.client.fx.FxScreen;
import dev.kiso.ninkai.client.fx.FxStyle;
import dev.kiso.ninkai.client.jutsu.CoreCurve;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

import static dev.kiso.ninkai.jutsu.pack.teiban.Orizuru.*;

/**
 * 題: 一枚の紙が、四つ折れば鳥になる。
 * 流れ: 懐から撒いた三十枚の千代紙が宙でひるがえる → 一枚ずつ、ぱた、ぱた、と折られて菱になり、翼がひらいて鶴になる → 体のまわりを列になって舞う →
 *   六羽ずつ、ばらばらの弧を描いて敵へ飛び、紙の刃で切り抜ける → 役目を終えた鶴は一枚の紙にほどけて、ひらひら落ちる。
 * 見せ場: 三十枚がばらばらに折れていき、羽ばたきがそろう所。
 */
public final class OrizuruFx {
    private static final Map<Integer, Mure> IMA = new HashMap<>();
    /** 紅の桜・藍の青海波・朱の麻の葉・萌黄の矢絣・紫の七宝・金茶の菊市松 */
    private static final FxRamp[] IRO = {FxRamp.stops(0F, 0x4A0614, 0.35F, 0xB01E38, 0.75F, 0xF4A8B0, 1F, 0xFFF8F0), FxRamp.stops(0F, 0x081434, 0.35F, 0x1E4A8A, 0.75F, 0x9CC4E4, 1F, 0xF8FCFF),
        FxRamp.stops(0F, 0x5A1408, 0.35F, 0xD04A20, 0.75F, 0xFFC890, 1F, 0xFFF6E0), FxRamp.stops(0F, 0x102C18, 0.35F, 0x34743C, 0.75F, 0xB0D890, 1F, 0xFAFFE8), FxRamp.stops(0F, 0x260C3C, 0.35F, 0x64348A, 0.75F, 0xCFA4DC, 1F, 0xFFF4FF),
        FxRamp.stops(0F, 0x4A2A08, 0.35F, 0xB87A20, 0.75F, 0xF4D070, 1F, 0xFFFBE4)};
    private static final FxRamp KAMI = FxRamp.stops(0F, 0x8A8076, 0.5F, 0xE4DCCC, 1F, 0xFFFCF4);
    private static final float OO = 0.40F;
    private static final int TIRU = 0, MAU = 1, TOBU = 2, NUKERU = 3, OTIRU = 4, NAI = 5;

    private OrizuruFx() {}

    public static void register() {
        FxRegistry.register("ninpo/orizuru/mau", c -> {
            Mure m = new Mure(c);
            IMA.put(m.id, m);
            FxEngine.add(m);
        });
        FxRegistry.register("ninpo/orizuru/tobu", c -> {
            Mure m = c.entity() == null ? null : IMA.get(c.entity().getId());
            if (m != null) m.tobu(c);
        });
        FxRegistry.register("ninpo/orizuru/yabureru", c -> {
            Mure m = c.entity() == null ? null : IMA.get(c.entity().getId());
            if (m != null) m.yabureru(c);
        });
    }

    private static float hash(int n) {
        float x = Mth.sin(n * 12.9898F) * 43758.547F;
        return x - Mth.floor(x);
    }

    /** 一枚の紙、一羽の鶴 */
    private static final class Turu {
        final int i;
        double x, y, z, px, py, pz, vx, vy, vz;
        /** 向き（度）: 左右・上下・傾き。紙のあいだは勝手に回る */
        float yaw, pitch, roll, yaw0, pitch0, roll0, sy, sp, sr;
        /** 折りの段、羽ばたきの位相 */
        float dan, dan0, hane, hane0, haya = 0.75F;
        int j = TIRU, tj, todoku, mato = -1;
        Vec3 p0 = Vec3.ZERO, c1 = Vec3.ZERO, c2 = Vec3.ZERO, saki = Vec3.ZERO, zure = Vec3.ZERO;
        final double[][] ato = new double[7][3];
        int an;

        Turu(int i) {
            this.i = i;
        }

        Vec3 at(float p) {
            return new Vec3(Mth.lerp(p, px, x), Mth.lerp(p, py, y), Mth.lerp(p, pz, z));
        }
    }

    private static final class Mure extends FxNode {
        final FxContext c;
        final int id;
        final Vec3 f;
        final boolean sora;
        final Turu[] ta = new Turu[KAZU];
        final Origami kata = new Origami();
        final FxStyle[] kami = new FxStyle[6];
        final FxStyle suji = FxStyle.strip().ramp(KAMI).heat(0.9F).glow(0.10F).bloom(0.05F).lit(0.5F).edge(0.3F, 0.9F);
        int t;
        Vec3 nusi;

        Mure(FxContext c) {
            super(-1);
            this.c = c;
            id = c.entity() == null ? -1 : c.entity().getId();
            f = c.dir.lengthSqr() < 0.01 ? new Vec3(0, 0, 1) : c.dir.normalize();
            sora = c.param(0, 0) > 0.5F;
            nusi = c.entity() == null ? c.pos : c.entity().position();
            for (int i = 0; i < KAZU; i++) ta[i] = new Turu(i);
            for (int i = 0; i < 6; i++) kami[i] = FxStyle.sprite("tiyogami").ramp(IRO[i]).matte().frame(i);
        }

        /** 折りはじめる時 */
        private float oru(int i) {
            return sora && i % 3 == 0 ? MAKU + 0.2F : MAKU + 4 + 9 * hash(i * 7 + 3);
        }

        void tobu(FxContext k) {
            int T = Math.round(k.param(0, 10)), e = Math.round(k.param(1, -1)), n = 0;
            for (int q = 0; q < WA; q++) {
                int i = Math.round(k.param(2 + q, -1));
                if (i < 0 || i >= KAZU || ta[i].j > MAU) continue;
                Turu u = ta[i];
                u.j = TOBU;
                u.tj = t;
                u.todoku = T + n / 2 * 2 + n % 2;
                u.mato = e;
                u.saki = k.target;
                u.p0 = new Vec3(u.x, u.y, u.z);
                Vec3 d = k.target.subtract(u.p0), h = d.multiply(1, 0, 1).normalize(), yo = new Vec3(-h.z, 0, h.x);
                float s = (n % 2 == 0 ? 1 : -1) * (0.7F + 1.5F * hash(i + 40)), ue = 0.4F + 2.0F * hash(i + 90);
                double L = d.length();
                u.c1 = u.p0.add(u.vx * 5, u.vy * 5, u.vz * 5).add(h.scale(L * 0.18)).add(yo.scale(s * 1.3)).add(0, ue, 0);
                u.zure = yo.scale(s * 1.35).add(h.scale(-2.4)).add(0, ue * 0.55 - 0.2, 0);
                n++;
            }
        }

        void yabureru(FxContext k) {
            for (int q = 0; q < 4; q++) {
                int i = Math.round(k.param(q, -1));
                if (i < 0 || i >= KAZU || ta[i].j > MAU) continue;
                Turu u = ta[i];
                u.x = k.pos.x + (hash(i) - 0.5) * 0.4;
                u.y = k.pos.y + (hash(i + 5) - 0.5) * 0.4;
                u.z = k.pos.z + (hash(i + 9) - 0.5) * 0.4;
                ukasu(u, 0.05F);
                kire(new Vec3(u.x, u.y, u.z), i, 8);
            }
            c.emit(FxStyle.spark()).ramp(KAMI).glow(0.4F).bloom(0.3F).at(k.pos).sphere(0.15F).outward().speed(0.10F, 0.24F).drag(0.9F).life(4, 9).size(0.015F, 0.035F).streak(0.4F).burst(8);
        }

        /** 紙の切れはし */
        private void kire(Vec3 p, int i, int n) {
            c.emit(kami[i % 6].copy()).at(p).sphere(0.18F).outward().lift(0.05F).speed(0.05F, 0.17F).gravity(0.012F).drag(0.91F).turbulence(0.02F, 0.8F).life(14, 30).size(0.03F, 0.085F).tumble().spin(-20, 20).rotation(0, 360).burst(n);
        }

        /** 役目を終えて、紙にほどけながら落ちはじめる */
        private void ukasu(Turu u, float up) {
            u.j = OTIRU;
            u.tj = t;
            u.vx *= 0.35;
            u.vz *= 0.35;
            u.vy = up;
            u.sy = 14 * (hash(u.i + 60) - 0.5F);
            u.sp = 16 * (hash(u.i + 61) - 0.5F);
            u.sr = 20 * (hash(u.i + 62) - 0.5F);
        }

        @Override
        protected void tick() {
            t++;
            Entity me = c.entity();
            if (me != null && !me.isRemoved()) nusi = me.position();
            boolean iru = false;
            for (Turu u : ta) {
                u.px = u.x;
                u.py = u.y;
                u.pz = u.z;
                u.yaw0 = u.yaw;
                u.pitch0 = u.pitch;
                u.roll0 = u.roll;
                u.dan0 = u.dan;
                u.hane0 = u.hane;
                if (u.j == NAI) continue;
                iru = true;
                ugoku(u);
            }
            if (t == MAKU) {
                Vec3 p = nusi.add(f.scale(0.45)).add(0, 1.35, 0);
                for (int i = 0; i < 6; i++) kire(p, i, 5);
            }
            if (sora && t == MAKU + 2) for (int i = 0; i < 6; i++) kire(nusi.add(0, -0.1, 0), i, 3);
            if (!iru || t > OWARI + 30) {
                kill();
                IMA.remove(id, this);
            }
        }

        private void ugoku(Turu u) {
            int i = u.i;
            if (t < MAKU) {
                Vec3 p = nusi.add(f.scale(0.35)).add(0, 1.25, 0);
                u.x = u.px = p.x;
                u.y = u.py = p.y;
                u.z = u.pz = p.z;
                return;
            }
            if (t == MAKU) { // 撒く
                float a = i * 2.399F, h = 0.10F + 0.20F * hash(i + 11);
                u.vx = Mth.sin(a) * h + f.x * 0.07;
                u.vy = 0.17 + 0.24 * hash(i + 12);
                u.vz = Mth.cos(a) * h + f.z * 0.07;
                u.yaw = u.yaw0 = 360 * hash(i + 13);
                u.pitch = u.pitch0 = 120 * (hash(i + 14) - 0.5F);
                u.roll = u.roll0 = 120 * (hash(i + 15) - 0.5F);
                u.sy = 46 * (hash(i + 16) - 0.5F);
                u.sp = 60 * (hash(i + 17) - 0.5F);
                u.sr = 60 * (hash(i + 18) - 0.5F);
                u.hane = 6.28F * hash(i + 19);
            }
            u.hane += u.haya;
            switch (u.j) {
                case TIRU -> {
                    float s = t - oru(i);
                    boolean isogu = sora && i % 3 == 0;
                    u.vx *= 0.86;
                    u.vy = u.vy * 0.86 - 0.004;
                    u.vz *= 0.86;
                    if (isogu && t < MAKU + 5) { // 足の下へ
                        float a = i / 3 * 0.628F;
                        u.vx = (nusi.x + Mth.sin(a) * 0.55 - u.x) * 0.6;
                        u.vy = (nusi.y - 0.18 - u.y) * 0.6;
                        u.vz = (nusi.z + Mth.cos(a) * 0.55 - u.z) * 0.6;
                    }
                    float sizuka = s < 0 ? 0.96F : 0.62F;
                    u.sy *= sizuka;
                    u.sp *= sizuka;
                    u.sr *= sizuka;
                    u.yaw += u.sy;
                    u.pitch += u.sp;
                    u.roll += u.sr;
                    if (s > 0) {
                        u.pitch *= 0.78F;
                        u.roll *= 0.78F;
                        // ぱた、と折って、ひと呼吸。段ごとに間がある
                        float k = s / (isogu ? 0.9F : 2.6F);
                        u.dan = Math.min(Origami.TURU, Mth.floor(k) + Math.min(1, (k - Mth.floor(k)) * 1.5F));
                        if (u.dan >= Origami.TURU) {
                            u.j = MAU;
                            u.tj = t;
                            u.vy += 0.10;
                        }
                    }
                }
                case MAU -> {
                    int retu = i % 3;
                    float r = (c.mine() ? 2.0F : 1.55F) + 0.42F * retu, w = (retu == 1 ? -1 : 1) * (12.5F - 1.7F * retu) * Mth.DEG_TO_RAD, a = i * 0.6283F + w * t, k = CoreCurve.clamp((t - u.tj) / 10F), h = 0.72F + 0.62F * retu + 0.26F * Mth.sin(t * 0.13F + i * 1.9F);
                    double tx = nusi.x + Mth.sin(a) * r, tz = nusi.z + Mth.cos(a) * r, ty = nusi.y + h;
                    double ox = Mth.cos(a) * r * w, oz = -Mth.sin(a) * r * w;
                    u.vx = Mth.lerp(0.10 + 0.34 * k, u.vx, ox * k + (tx - u.x) * 0.22);
                    u.vy = Mth.lerp(0.10 + 0.30 * k, u.vy, (ty - u.y) * 0.20);
                    u.vz = Mth.lerp(0.10 + 0.34 * k, u.vz, oz * k + (tz - u.z) * 0.22);
                    u.haya = 0.72F + 0.10F * hash(i + 3);
                    muku(u, 0.35F, (retu == 1 ? 1 : -1) * 20);
                }
                case TOBU -> {
                    float k = (t - u.tj) / (float) u.todoku;
                    Entity e = u.mato < 0 ? null : c.level.getEntity(u.mato);
                    if (e != null && !e.isRemoved()) u.saki = e.position().add(0, e.getBbHeight() * (0.42 + 0.34 * hash(i + 70)), 0);
                    if (k >= 1) {
                        kiru(u);
                        return;
                    }
                    float q = (float) Math.pow(k, 1.35), s = 1 - q;
                    Vec3 c2 = u.saki.add(u.zure);
                    double nx = u.p0.x * s * s * s + 3 * u.c1.x * s * s * q + 3 * c2.x * s * q * q + u.saki.x * q * q * q, ny = u.p0.y * s * s * s + 3 * u.c1.y * s * s * q + 3 * c2.y * s * q * q + u.saki.y * q * q * q, nz = u.p0.z * s * s * s + 3 * u.c1.z * s * s * q + 3 * c2.z * s * q * q + u.saki.z * q * q * q;
                    u.vx = nx - u.x;
                    u.vy = ny - u.y;
                    u.vz = nz - u.z;
                    u.haya = 1.25F - 0.9F * CoreCurve.smooth((k - 0.45F) / 0.3F); // 終わりは翼をたたみぎみに滑る
                    muku(u, 0.7F, 0);
                }
                case NUKERU -> {
                    u.vx *= 0.90;
                    u.vy = u.vy * 0.90 + 0.022;
                    u.vz *= 0.90;
                    u.haya = 0.5F;
                    muku(u, 0.5F, 0);
                    if (t - u.tj > 5 + i % 4) ukasu(u, 0.06F);
                }
                default -> {
                    int s = t - u.tj;
                    u.dan = Math.max(0, Origami.TURU - s * 0.48F);
                    u.vx = u.vx * 0.90 + 0.012 * Mth.sin(s * 0.5F + i);
                    u.vy = Math.max(-0.085, u.vy - 0.012);
                    u.vz = u.vz * 0.90 + 0.012 * Mth.cos(s * 0.43F + i * 2);
                    u.yaw += u.sy;
                    u.pitch = Mth.lerp(0.2F, u.pitch, 26 * Mth.sin(s * 0.34F + i));
                    u.roll = Mth.lerp(0.2F, u.roll, 30 * Mth.cos(s * 0.29F + i));
                    if (s > 26) u.j = NAI;
                }
            }
            u.x += u.vx;
            u.y += u.vy;
            u.z += u.vz;
            if (u.j == TOBU || u.j == NUKERU) {
                for (int q = u.ato.length - 1; q > 0; q--) System.arraycopy(u.ato[q - 1], 0, u.ato[q], 0, 3);
                u.ato[0][0] = u.x;
                u.ato[0][1] = u.y;
                u.ato[0][2] = u.z;
                u.an = Math.min(u.ato.length, u.an + 1);
            } else if (u.an > 0) u.an--;
        }

        /** 進む向きへ頭を向け、曲がる側へ傾く */
        private void muku(Turu u, float k, float katamuki) {
            double h = Math.sqrt(u.vx * u.vx + u.vz * u.vz);
            if (h > 0.01) {
                float y = (float) (Mth.atan2(u.vx, u.vz) * Mth.RAD_TO_DEG), d = Mth.wrapDegrees(y - u.yaw) * k;
                u.yaw += d;
                u.roll = Mth.lerp(0.4F, u.roll, Mth.clamp(-d * 2.2F + katamuki, -62, 62));
            }
            u.pitch = Mth.lerp(k, u.pitch, (float) (-Mth.atan2(u.vy, Math.max(h, 0.05)) * Mth.RAD_TO_DEG));
        }

        /** 切り抜ける */
        private void kiru(Turu u) {
            u.j = NUKERU;
            u.tj = t;
            Vec3 v = new Vec3(u.vx, u.vy, u.vz), n = v.lengthSqr() < 1.0E-4 ? f : v.normalize(), p = u.saki;
            u.x = p.x;
            u.y = p.y;
            u.z = p.z;
            double l = Math.max(0.45, Math.min(1.1, v.length()));
            u.vx = n.x * l;
            u.vy = n.y * l + 0.05;
            u.vz = n.z * l;
            kire(p, u.i, 3);
            float mawari = 180 * hash(u.i + 30) - 90, s = 0.95F + 0.35F * hash(u.i + 31);
            FxStyle k = FxStyle.strip().ramp(IRO[u.i % 6]).heat(1.35F).glow(0.45F).bloom(0.35F).edge(0.25F, 0.85F);
            Vec3 me = n;
            c.draw(5, (d, w, a) -> d.at(p).face(me).rotZ(mawari).rotX(82).slash(k.erode(Math.max(0, w * 1.5F - 0.5F)), s * 0.80F, s * (1.02F + 0.12F * w), -72, -72 + 144 * CoreCurve.out(w * 2.2F)));
            if (u.i % WA == WA - 1) FxScreen.shake(u.i >= KAZU - WA ? 0.4F : 0.16F, 4, p, 18);
        }

        // -------------------------------------------------------- 描く

        @Override
        protected void render(FxDraw d, float age) {
            if (t < MAKU) return;
            float p = d.partial();
            Entity me = c.entity();
            Vec3 zure = Vec3.ZERO;
            for (Turu u : ta) {
                if (u.j == NAI) continue;
                Vec3 q = u.at(p).add(zure);
                float s = t + p - 1, dan = Mth.lerp(p, u.dan0, u.dan), ph = Mth.lerp(p, u.hane0, u.hane), naru = CoreCurve.back(CoreCurve.clamp((s - MAKU + 1) / 3F)), er = u.j == OTIRU ? CoreCurve.clamp((s - u.tj - 15) / 10F) : 0;
                float haba = u.j == TOBU ? 20 + 22 * CoreCurve.clamp(1.4F * (u.haya - 0.35F)) : u.j == NUKERU ? 16 : 34, moto = u.j == TOBU && u.haya < 0.6F ? 22 : 6;
                kata.oru(dan, moto + haba * Mth.sin(ph), 0.62F * haba * Mth.sin(ph - 1.15F), 9 * Mth.sin(ph * 0.5F + u.i));
                d.push().at(q).litFrom(q).rotY(Mth.rotLerp(p, u.yaw0, u.yaw)).rotX(Mth.rotLerp(p, u.pitch0, u.pitch)).rotZ(Mth.rotLerp(p, u.roll0, u.roll));
                if (u.j == MAU || u.j == TOBU) d.move(0, -0.035 * Mth.sin(ph), 0); // 羽ばたくと体が浮く
                kata.draw(d, kami[u.i % 6].erode(er), OO * naru * (0.92F + 0.16F * hash(u.i + 77)) * (dan < 2 ? 1 : 1));
                d.pop();
                if (u.an > 2 && u.j != OTIRU) {
                    FxPath m = new FxPath();
                    for (int k = 0; k < u.an; k++) m.add(k == 0 ? q.x : u.ato[k][0], k == 0 ? q.y : u.ato[k][1], k == 0 ? q.z : u.ato[k][2], 0.055F * (1 - k / (float) u.an), 0.75F * (1 - k / (float) u.an));
                    d.ribbon(suji, m);
                }
            }
        }
    }
}
