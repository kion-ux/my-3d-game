package dev.kiso.ninkai.client.jutsu.suiton;

import dev.kiso.ninkai.client.fx.FxContext;
import dev.kiso.ninkai.client.fx.FxDraw;
import dev.kiso.ninkai.client.fx.FxGround;
import dev.kiso.ninkai.client.fx.FxPath;
import dev.kiso.ninkai.client.fx.FxRegistry;
import dev.kiso.ninkai.client.fx.FxScreen;
import dev.kiso.ninkai.client.fx.FxStyle;
import dev.kiso.ninkai.client.jutsu.BodyFx;
import dev.kiso.ninkai.client.jutsu.CoreCurve;
import dev.kiso.ninkai.combat.entity.JutsuZone;
import dev.kiso.ninkai.jutsu.pack.suiton.Suisha;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

/**
 * 題: 川の無い所を、川ごと転がってくる水車。
 * 流れ: 地面から水が巻き上がり、輻・輪・桶の順に組み上がる(0-13) → 「ギィ…ゴトン」。軋んで溜めてから、一桶ぶん落ちる(15tickごと) → 桶は後ろで水を汲み、頂を越えると前へ滝にして零す → 止まると、木目がほどけてただの水に還る。
 * 見せ場: 斜め前の低い所から見上げた、頂の桶が傾いて水の簾が落ちてくる一枚。
 */
final class SuishaFx {
    private static final float DEG = Mth.DEG_TO_RAD, OUT = 0.985F, IN = 0.66F, FUKASA = 0.125F, YOKO = Suisha.HALF * 0.86F;
    /** 頂を越えた水が前へ飛ぶ速さ */
    private static final double TOBU = 0.15;
    private static float[] hone, oke;

    private SuishaFx() {}

    static void register() {
        FxRegistry.registerEntity("suiton/suisha/wa", (JutsuZone e) -> new Wa(e));
        FxRegistry.register("suiton/suisha/sukuu", SuishaFx::sukuu);
        FxRegistry.register("suiton/suisha/otosu", SuishaFx::otosu);
    }

    // ------------------------------------------------------------ 当たり

    /** 桶が足元をすくう。体を包んで、水が巻き上がる */
    private static void sukuu(FxContext c) {
        Entity t = c.entity();
        Vec3 at = c.pos;
        float w = (t == null ? 0.6F : t.getBbWidth()) * 0.5F + 0.35F, h = t == null ? 1.8F : t.getBbHeight();
        Mizu.crown(c, at, Mizu.UP, 0.9F + w * 0.6F, 4, false);
        FxStyle obi = Mizu.lines(2.2F, 0.8F, -0.07F, 0).edge(0.03F, 0.16F);
        float yaw = c.rand(0, 360);
        c.draw(16, (d, u, age) -> {
            Vec3 o = t == null || t.isRemoved() ? at : t.getPosition(d.partial());
            float up = CoreCurve.out(age / 9F), er = CoreCurve.smooth((age - 7) / 9F);
            for (int k = 0; k < 2; k++) {
                float a0 = yaw + 180 * k;
                d.at(o).rotY(a0 + age * 15).cloth(obi.erode(er), 26, 2, (p, v, n) -> {
                    float a = p * 5.4F, r = w * (1.12F - 0.25F * p), y = h * up * p * 0.95F + (v - 0.5F) * (0.34F - 0.20F * p);
                    n.set(Mth.sin(a) * r, y, Mth.cos(a) * r);
                    n.heat = 0.9F + 0.35F * v;
                });
            }
        });
        Mizu.beads(c, 0.09F).at(at.add(0, h * 0.4, 0)).sphere(w).dir(c.dir.scale(-0.4).add(0, 1, 0), 34).speed(0.14F, 0.30F).burst(12);
        if (c.mine()) FxScreen.shake(0.22F, 6);
    }

    /** 頂から放られて、水ごと落ちる */
    private static void otosu(FxContext c) {
        float s = c.scale;
        Mizu.crown(c, c.pos, Mizu.UP, 1.7F * s, 6, false);
        Mizu.ripple(c, c.pos, 3.6F * s, 0, 22);
        Mizu.drops(c, 0.07F).at(c.pos.add(0, 0.3, 0)).ring(0.6F * s, 0.4F).outward().speed(0.16F, 0.36F).lift(0.20F).burst(34);
        c.debris(c.pos.add(0, 0.1, 0), Mizu.UP, 0.8F, 0.26F, 8, 0.12F);
        FxScreen.shake(0.24F * s, 7, c.pos, 14);
    }

    // ------------------------------------------------------------ 木組み（半径1、軸は X、真下が φ=0）

    /** 板を一枚。c=芯、a b n=半分の長さを持つ三つの向き。木目は a の向きへ流れる */
    private static int ita(float[] o, int i, Vec3 c, Vec3 a, Vec3 b, Vec3 n, float u, float v0, float kage) {
        Vec3[][] m = {{a, b, n}, {a, b.scale(-1), n.scale(-1)}, {a, n, b.scale(-1)}, {a, n.scale(-1), b}, {b, n, a}, {b.scale(-1), n, a.scale(-1)}};
        for (int k = 0; k < 6; k++) {
            Vec3 x = m[k][0], y = m[k][1], z = c.add(m[k][2]);
            float lu = k < 4 ? u : 0.12F, lv = k < 2 ? 0.25F : 0.10F, s = k < 2 ? 1 : k < 4 ? 0.80F : 0.62F;
            for (int q = 0; q < 4; q++) {
                float p = q == 1 || q == 2 ? 1 : -1, r = q > 1 ? 1 : -1;
                Vec3 w = z.add(x.scale(p)).add(y.scale(r));
                o[i++] = (float) w.x;
                o[i++] = (float) w.y;
                o[i++] = (float) w.z;
                o[i++] = (p * 0.5F + 0.5F) * lu + v0 * 1.7F;
                o[i++] = v0 + (r * 0.5F + 0.5F) * lv;
                o[i++] = s * kage;
            }
        }
        return i;
    }

    /** 真下から後ろへ昇る角度 φ の、外向きと、進む向き */
    private static Vec3 soto(float phi) {
        return new Vec3(0, -Mth.cos(phi * DEG), -Mth.sin(phi * DEG));
    }

    private static Vec3 susumu(float phi) {
        return new Vec3(0, Mth.sin(phi * DEG), -Mth.cos(phi * DEG));
    }

    private static void kumu() {
        if (hone != null) return;
        int wa = 24, ude = 8;
        float[] o = new float[(2 * wa * 2 + 2 * ude * 2 + 8 + 6) * 144];
        int i = 0;
        Vec3 x = new Vec3(1, 0, 0);
        for (int side = -1; side <= 1; side += 2) {
            Vec3 to = x.scale(side * Suisha.HALF * 0.94);
            for (int k = 0; k < wa; k++) {
                float phi = (k + 0.5F) * 360F / wa, half = Mth.PI / wa;
                // 外の輪と、桶の口を支える内の輪。継ぎ目は一枚ごとに半分ずれる
                i = ita(o, i, to.add(soto(phi).scale(0.955)), susumu(phi).scale(half * 0.98), soto(phi).scale(0.050), x.scale(0.040), 0.9F, k % 4 * 0.25F, 1);
                i = ita(o, i, to.add(soto(phi + 7.5F).scale(0.665)), susumu(phi + 7.5F).scale(half * 0.70), soto(phi + 7.5F).scale(0.026), x.scale(0.026), 0.6F, (k + 1) % 4 * 0.25F, 0.86F);
            }
            for (int k = 0; k < ude; k++) {
                // 二本ずつ寄り添う輻。軸を挟んで井桁に組む
                float phi = k * 360F / ude + 11;
                for (int q = -1; q <= 1; q += 2)
                    i = ita(o, i, to.add(soto(phi).scale(0.50)).add(susumu(phi).scale(q * 0.055)).add(x.scale(-side * 0.02)), soto(phi).scale(0.43), susumu(phi).scale(0.020), x.scale(0.024), 1.1F, (k + (q + 1)) % 4 * 0.25F, 0.94F);
            }
        }
        for (int k = 0; k < 8; k++) i = ita(o, i, soto(k * 45F).scale(0.085), x.scale(Suisha.HALF * 1.55), susumu(k * 45F).scale(0.042), soto(k * 45F).scale(0.020), 1.4F, k % 4 * 0.25F, 0.9F);
        for (int k = 0; k < 6; k++) i = ita(o, i, soto(k * 60F + 20).scale(0.15), x.scale(Suisha.HALF * 0.24), susumu(k * 60F + 20).scale(0.082), soto(k * 60F + 20).scale(0.018), 0.4F, k % 4 * 0.25F, 0.8F);
        hone = java.util.Arrays.copyOf(o, i);
        // 桶: 底板・外板・内板。口は、昇る側で上を向く
        o = new float[Suisha.OKE * 3 * 144];
        i = 0;
        for (int k = 0; k < Suisha.OKE; k++) {
            float phi = k * 360F / Suisha.OKE, mid = (OUT + IN) / 2;
            i = ita(o, i, soto(phi).scale(mid).add(susumu(phi).scale(-FUKASA)), x.scale(YOKO), soto(phi).scale((OUT - IN) / 2), susumu(phi).scale(0.014), 0.8F, k % 4 * 0.25F, 0.92F);
            i = ita(o, i, soto(phi).scale(OUT), x.scale(YOKO), susumu(phi).scale(FUKASA), soto(phi).scale(0.014), 0.8F, (k + 1) % 4 * 0.25F, 1);
            i = ita(o, i, soto(phi).scale(IN), x.scale(YOKO), susumu(phi).scale(FUKASA * 0.86), soto(phi).scale(0.012), 0.8F, (k + 2) % 4 * 0.25F, 0.84F);
        }
        oke = java.util.Arrays.copyOf(o, i);
    }

    // ------------------------------------------------------------ 水車

    private static final class Wa extends BodyFx<JutsuZone> {
        private final float r = Suisha.radius(e.fxParam()), lane = Suisha.lane(e.fxParam());
        private final Vec3 fwd, side;
        private final FxStyle ki = FxStyle.tile("mizu_ki").uvA(1, 1).ramp(Mizu.AI).heat(1.10F).glow(0.02F).bloom(0).lit(0.35F).refract().alpha(0.90F).edgeSoft(0.05F).soft(0.04F);
        private final FxStyle maku = Mizu.lines(9, 0.8F, 0, 0).alpha(0.80F), men = Mizu.body(1.2F, 0.7F, 0.010F, 0.004F).alpha(0.86F).heat(1.2F);
        private final FxStyle sudare = Mizu.lines(1.5F, 0.6F, -0.085F, 0).heat(1.15F).edge(0.05F, 0.03F), sudareUra = Mizu.body(1.4F, 0.8F, -0.07F, 0).heat(1.2F).alpha(0.80F).edge(0.05F, 0.06F);
        private final FxStyle uzu = Mizu.lines(1.8F, 0.6F, -0.06F, 0).edge(0.05F, 0.2F), tsume = Mizu.claws(9, 0.012F), nawa = FxStyle.tile("tsuna").uvA(3, 1).ramp(Mizu.AI).heat(1.15F).glow(0).bloom(0).lit(0.4F);
        private FxGround ground;
        private boolean chitta;

        Wa(JutsuZone e) {
            super(e);
            kumu();
            Vec3 v = e.getDeltaMovement().multiply(1, 0, 1);
            fwd = v.lengthSqr() < 1e-8 ? new Vec3(0, 0, 1) : v.normalize();
            side = new Vec3(fwd.z, 0, -fwd.x);
            ground = FxGround.around(c.level, e.position(), r + 2);
        }

        private int wheels() {
            return lane > 0 ? 2 : 1;
        }

        private Vec3 foot(float partial, int k) {
            Vec3 p = e.at(partial);
            return lane > 0 ? p.add(side.scale(k == 0 ? -lane : lane)) : p;
        }

        /** その角度の桶に、水がどれだけ残っているか */
        private static float mizu(float psi) {
            return CoreCurve.smooth((psi - 12) / 26F) * (1 - CoreCurve.smooth((psi - 150) / 84F));
        }

        @Override
        protected void update() {
            Vec3 p = e.position();
            if (age % 10 == 0) ground = FxGround.around(c.level, p, r + 2);
            if (e.ending()) {
                if (!chitta) chiru(p);
                chitta = true;
                return;
            }
            if (age == 0) for (int k = 0; k < wheels(); k++) {
                Vec3 f = foot(1, k);
                Mizu.crown(c, f, Mizu.UP, 1.5F, 5, false);
                Mizu.drops(c, 0.08F).at(f.add(0, 0.4, 0)).ring(r * 0.9F, 0.4F).inward().speed(0.18F, 0.34F).lift(0.20F).life(10, 16).burst(40);
                Mizu.haze(c, 1.3F).at(f.add(0, 0.4, 0)).ring(r * 0.6F, 0.6F).upward(40).speed(0.02F, 0.07F).burst(5);
            }
            if (age < Suisha.RISE) return;
            float turn = Suisha.turn(age);
            int haku = (age - Suisha.RISE) % Suisha.BEAT;
            for (int k = 0; k < wheels(); k++) {
                Vec3 f = foot(1, k), axis = f.add(0, r, 0);
                if (haku == 9) {
                    // ゴトン。一桶ぶん、前へ落ちる
                    Vec3 mae = f.add(fwd.scale(r * 0.35));
                    Mizu.drops(c, 0.07F).at(mae.add(0, 0.15, 0)).sphere(r * 0.3F).dir(fwd.scale(0.6).add(0, 1, 0), 38).speed(0.14F, 0.32F).burst(18);
                    c.draw(15, (d, t, a) -> d.groundRing(tsume.erode(CoreCurve.smooth(t)), f, r * (0.30F + 0.55F * CoreCurve.out(t)), r * (0.44F + 0.62F * CoreCurve.out(t)), 0.10F * (1 - t), ground));
                    c.debris(mae, Mizu.UP, 0.7F, 0.20F, 4, 0.10F);
                    FxScreen.shake(0.16F, 6, f, 15);
                }
                // 桶から零れた水が、前の地面を打つ
                for (int i = 0; i < Suisha.OKE; i++) {
                    float psi = Mth.positiveModulo(turn + i * 360F / Suisha.OKE, 360);
                    if (psi < 152 || psi > 232) continue;
                    Vec3 lip = Suisha.bucket(f, fwd, r, psi).add(fwd.scale(r * 0.16));
                    double t = Math.sqrt(2 * Math.max(0.2, lip.y - f.y) / 0.05);
                    Vec3 g = lip.add(fwd.scale(TOBU * t)), at = new Vec3(g.x, ground.height(g.x, g.z), g.z).add(side.scale(c.rand(-YOKO, YOKO) * r));
                    if (age % 2 == 0) Mizu.drops(c, 0.055F).at(at.add(0, 0.05, 0)).sphere(0.18F).upward(44).speed(0.10F, 0.24F).burst(3);
                    if (age % 4 == 0) Mizu.beads(c, 0.05F).at(at.add(0, 0.05, 0)).sphere(0.2F).upward(30).speed(0.10F, 0.20F).burst(1);
                    if (age % 6 == 0) Mizu.haze(c, 0.9F).at(at.add(0, 0.2, 0)).sphere(0.3F).upward(50).speed(0.01F, 0.04F).burst(1);
                }
                // 輪を伝う雫
                float a = c.rand(0, 360);
                Vec3 q = axis.add(fwd.scale(-Mth.sin(a * DEG) * r)).add(0, -Mth.cos(a * DEG) * r, 0).add(side.scale((c.random.nextBoolean() ? 1 : -1) * r * Suisha.HALF));
                Mizu.drops(c, 0.045F).at(q).sphere(0.05F).dir(new Vec3(0, -1, 0), 20).speed(0.01F, 0.05F).burst(2);
                if (age % 18 == 0) Mizu.wet(c, f.add(fwd.scale(-r * 0.3)), Mizu.UP, r * 0.55F, 110);
            }
        }

        /** 水に還る。形のまま緩み、上から順に崩れ落ちる */
        private void chiru(Vec3 p) {
            for (int k = 0; k < wheels(); k++) {
                Vec3 f = foot(1, k);
                Mizu.drops(c, 0.09F).at(f.add(0, r, 0)).sphere(r * 0.95F).dir(new Vec3(0, -1, 0), 60).speed(0.02F, 0.14F).life(16, 34).burst(90);
                Mizu.beads(c, 0.10F).at(f.add(0, r * 1.2, 0)).sphere(r * 0.8F).dir(fwd, 60).speed(0.03F, 0.14F).burst(30);
                c.after(9, () -> {
                    Mizu.crown(c, f, Mizu.UP, r * 0.95F, 8, false);
                    Mizu.haze(c, 2.0F).at(f.add(0, 0.7, 0)).ring(r * 0.6F, 0.8F).outward().speed(0.03F, 0.09F).burst(9);
                    FxScreen.shake(0.35F, 10, f, 18);
                });
            }
        }

        @Override
        public void render(FxDraw d, float partial) {
            float a = age + partial, er = e.fade(partial), turn = Suisha.turn(a), yaw = (float) (Mth.atan2(fwd.x, fwd.z) * Mth.RAD_TO_DEG);
            float up = CoreCurve.back(CoreCurve.clamp((a - 1) / (Suisha.RISE - 1F))), sink = CoreCurve.in(CoreCurve.clamp(er * 2.0F));
            // 軋む間、輪はわずかに撓んで首を振る
            float giii = Mth.sin(CoreCurve.clamp((a - Suisha.RISE) % Suisha.BEAT / Suisha.BEAT) * Mth.TWO_PI), sway = a < Suisha.RISE ? 0 : 1.1F * giii;
            for (int k = 0; k < wheels(); k++) {
                Vec3 f = foot(partial, k), axis = f.add(0, r * (0.25 + 0.75 * up) - r * 0.95 * sink, 0);
                float t = turn + (k == 0 ? 0 : 15), show = CoreCurve.clamp((Suisha.RISE + 1 - a) / 9F), gone = Math.max(CoreCurve.smooth(show), CoreCurve.smooth(er * 1.7F));
                if (gone < 1) {
                    ki.scrollA(0.004F, 0);
                    d.at(axis).rotY(yaw).rotZ(sway).rotX(t).scale(r * (0.55F + 0.45F * up), r * up * (1 - 0.45F * sink), r * up * (1 + 0.25F * sink)).mesh(ki.erode(gone).heat(1.10F), hone);
                    d.at(axis).rotY(yaw).rotZ(sway).rotX(t).scale(r * (0.55F + 0.45F * up), r * up * (1 - 0.45F * sink), r * up * (1 + 0.25F * sink)).mesh(ki.erode(Math.max(gone, CoreCurve.smooth((Suisha.RISE + 3 - a) / 7F))).heat(1.18F), oke);
                    // 軸の両端に巻いた縄
                    for (int q = -1; q <= 1; q += 2) d.at(axis).rotY(yaw).rotZ(sway - 90 * q).rotY(q * t).move(0, r * Suisha.HALF * 1.12F, 0).cylinder(nawa.erode(gone), r * 0.112F * up, r * 0.112F * up, r * 0.16F);
                    // 輪の背を流れる薄い水。回る向きと逆へ落ちる
                    float skin = Math.max(gone, 0.46F);
                    d.at(axis).rotY(yaw).rotZ(sway).rotZ(90).lathe(maku.scrollA(-0.016F, 0).erode(skin), 40, 3, (u, v, o) -> {
                        float w = u * Mth.TWO_PI;
                        o.set(r * up * (1.012F + 0.018F * Mth.sin(w * 7 + a * 0.5F) * Mth.sin(v * Mth.PI)), (v - 0.5F) * 2 * r * Suisha.HALF * 1.02F, 1, 0.9F + 0.3F * Mth.sin(v * Mth.PI));
                    });
                }
                if (a < Suisha.RISE + 6) makiage(d, f, a, k);
                if (a > Suisha.RISE - 2 && er < 0.6F) for (int i = 0; i < Suisha.OKE; i++) hitotsu(d, f, axis, Mth.positiveModulo(t + i * 360F / Suisha.OKE, 360), i, a, Math.max(gone, er * 1.6F));
                if (a > Suisha.RISE) {
                    float wake = CoreCurve.clamp((a - Suisha.RISE) / 8F) * (1 - er);
                    // 轍に湧く泡
                    d.at(f.add(fwd.scale(-r * 0.25))).rotY(yaw).cloth(tsume.erode(0.20F + 0.8F * (1 - wake)), 14, 3, (u, v, o) -> {
                        float x = (u - 0.5F) * 2 * r * Suisha.HALF * (1.15F + 0.5F * v), z = -r * (0.10F + 0.85F * v);
                        Vec3 w = f.add(fwd.scale(z - r * 0.25)).add(side.scale(x));
                        o.set(x, (float) (ground.height(w.x, w.z) - f.y) + 0.05F + 0.14F * Mth.sin(v * Mth.PI) * wake, z);
                        o.erode = CoreCurve.clamp(0.15F + 0.75F * v + 0.8F * (1 - wake));
                    });
                }
            }
        }

        /** 組み上がる間、地から巻き上がる四筋の水 */
        private void makiage(FxDraw d, Vec3 f, float a, int k) {
            float grow = CoreCurve.out(a / 8F), er = CoreCurve.smooth((a - 8) / 11F), yaw = (float) (Mth.atan2(fwd.x, fwd.z) * Mth.RAD_TO_DEG);
            for (int i = 0; i < 4; i++) {
                float ph = i * 90 + k * 45;
                d.at(f.add(0, r, 0)).rotY(yaw).rotX(a * 13 + ph).cloth(uzu.erode(er), 30, 3, (u, v, o) -> {
                    float w = u * 2.6F * grow, q = r * (1.10F - 0.55F * u) * (0.45F + 0.55F * grow);
                    o.set((v - 0.5F) * r * (0.95F - 0.6F * u), -Mth.cos(w) * q, -Mth.sin(w) * q);
                    o.heat = 0.8F + 0.5F * v;
                });
            }
        }

        /** 桶一つぶんの水: 汲んで、揺れて、頂を越えると前へ零れる */
        private void hitotsu(FxDraw d, Vec3 f, Vec3 axis, float psi, int i, float a, float er) {
            float m = mizu(psi);
            if (m <= 0.02F || er >= 1) return;
            float s = Mth.sin(psi * DEG), co = Mth.cos(psi * DEG), yaw = (float) (Mth.atan2(fwd.x, fwd.z) * Mth.RAD_TO_DEG);
            if (psi < 158 && s > 0.30F) {
                // 口の低い方の縁までで、水は平ら。残りが少ないほど下がる
                float lo = Math.min(-co * OUT + s * FUKASA, -co * IN + s * FUKASA * 0.86F) - 0.012F - 0.10F * (1 - m) * s, nami = 0.012F * Mth.sin(a * 0.55F + i * 2);
                d.at(axis).rotY(yaw).scale(r).cloth(men.erode(er), 6, 3, (u, v, o) -> {
                    float rho = Mth.lerp(v, IN, OUT), tau = Mth.clamp((lo + co * rho) / s, -FUKASA, FUKASA), w = nami * Mth.sin(u * 5 + a * 0.3F) * Mth.sin(v * Mth.PI);
                    o.set((u - 0.5F) * 2 * YOKO, -co * rho + s * tau + w, -s * rho - co * tau);
                    o.heat = 1.0F + 0.35F * v;
                });
            }
            if (psi < 138) return;
            // 簾: 口の縁を離れて、放物線で前の地面へ
            float tip = CoreCurve.smooth((psi - 138) / 26F), thick = tip * CoreCurve.smooth(m * 2.6F);
            if (thick < 0.03F) return;
            Vec3 lip = axis.add(fwd.scale(r * (-s * 0.90 - co * FUKASA))).add(0, r * (-co * 0.90 + s * FUKASA), 0);
            double drop = Math.max(0.3, lip.y - f.y - 0.05), t1 = Math.sqrt(2 * drop / 0.05);
            float reach = (float) (TOBU * t1), len = CoreCurve.clamp((psi - 140) / 26F);
            for (int q = 0; q < 2; q++) {
                int ura = q;
                d.at(lip).rotY(yaw).cloth((q == 0 ? sudareUra : sudare).erode(er), 12, 8, (u, v, o) -> {
                    float k = v * len, w = (u - 0.5F) * 2 * YOKO * r * (1 + 0.10F * k) * (0.55F + 0.45F * thick), yure = 0.05F * r * k * Mth.sin(u * 9 + a * 0.5F + i);
                    o.set(w + 0.04F * Mth.sin(k * 7 - a * 0.6F + u * 4), (float) (-drop * k * k), reach * k + yure + ura * 0.03F);
                    // 下ほど千切れて、筋になる
                    o.erode = CoreCurve.clamp((ura == 0 ? 0.02F : 0.20F) + (ura == 0 ? 0.34F : 0.26F) * k * k + 0.40F * (1 - thick) + 0.12F * Mth.sin(u * 23 + i * 2));
                    o.heat = 0.80F + 0.20F * k;
                });
            }
        }
    }
}
