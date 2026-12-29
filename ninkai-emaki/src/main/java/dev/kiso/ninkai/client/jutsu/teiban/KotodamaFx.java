package dev.kiso.ninkai.client.jutsu.teiban;

import dev.kiso.ninkai.client.fx.Curve;
import dev.kiso.ninkai.client.fx.FxContext;
import dev.kiso.ninkai.client.fx.FxDraw;
import dev.kiso.ninkai.client.fx.FxEngine;
import dev.kiso.ninkai.client.fx.FxModel;
import dev.kiso.ninkai.client.fx.FxNode;
import dev.kiso.ninkai.client.fx.FxPath;
import dev.kiso.ninkai.client.fx.FxRamp;
import dev.kiso.ninkai.client.fx.FxRegistry;
import dev.kiso.ninkai.client.fx.FxScreen;
import dev.kiso.ninkai.client.fx.FxStyle;
import dev.kiso.ninkai.client.fx.stage.Stage;
import dev.kiso.ninkai.client.jutsu.CoreCurve;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

import static dev.kiso.ninkai.jutsu.pack.teiban.Kotodama.*;

/**
 * 題: 言葉になったものは、もう動かない。
 * 流れ: 見えない大筆が、宙に「止」を四画で書く。一画ごとに太鼓、墨が跳ね、画の尻から雫が垂れる(〜14) → 一拍おいて朱の落款が押される(18) →
 *   その瞬間、世界の色が抜けて墨絵になる。跳ねた墨の粒も、雫も、敵も、宙に止まる。動くのは味方と、朱の色だけ → 三秒ののち字が重さに負けて流れ落ち、止まっていた粒が雨になって落ち、色が戻る。
 * 見せ場: 落款が押されて、飛び散った墨の粒が宙で止まる所。
 */
public final class KotodamaFx {
    private static final Map<Integer, Ji> IMA = new HashMap<>();
    private static final FxRamp SUMI = FxRamp.stops(0F, 0x050408, 0.5F, 0x17131C, 1F, 0x4A444E), USUZUMI = FxRamp.stops(0F, 0x1C1820, 0.5F, 0x4E4854, 1F, 0x9A929C), SHU = FxRamp.stops(0F, 0x6A0A08, 0.45F, 0xD02A18, 0.8F, 0xFF6A48, 1F, 0xFFD8C0),
        WASHI = FxRamp.stops(0F, 0x6E665C, 0.6F, 0xD8CEB8, 1F, 0xFFFAEC);
    /** 四画の筆の道（tools/fx/kotodama.py の MICHI と同じ。×0.95） */
    private static final float[][][] MICHI = {{{0.08F, 0.92F}, {0.13F, 0.80F}, {0.10F, 0.40F}, {0.09F, 0}, {0.11F, -0.46F}, {0.10F, -0.60F}}, {{0.10F, 0.26F}, {0.24F, 0.28F}, {0.46F, 0.31F}, {0.66F, 0.37F}, {0.74F, 0.33F}},
        {{-0.50F, 0.34F}, {-0.45F, 0.24F}, {-0.47F, -0.10F}, {-0.46F, -0.44F}, {-0.47F, -0.58F}}, {{-0.94F, -0.60F}, {-0.82F, -0.55F}, {-0.40F, -0.565F}, {0.10F, -0.55F}, {0.56F, -0.52F}, {0.84F, -0.50F}, {0.95F, -0.585F}}};
    /** 雫: 場所・長さ・出る時・太さ */
    private static final float[][] SIZUKU = {{0.09F, -0.62F, 0.34F, 4.4F, 0.055F}, {0.05F, -0.64F, 0.16F, 5.2F, 0.035F}, {0.66F, 0.30F, 0.26F, 7.0F, 0.035F}, {-0.47F, -0.62F, 0.22F, 10.0F, 0.045F}, {-0.86F, -0.64F, 0.42F, 12.4F, 0.065F}, {-0.70F, -0.64F, 0.18F, 13.0F, 0.035F},
        {-0.18F, -0.62F, 0.28F, 13.6F, 0.045F}, {0.40F, -0.59F, 0.22F, 14.2F, 0.035F}, {0.86F, -0.60F, 0.46F, 14.6F, 0.060F}};
    private static final int TUBU = 84;

    private KotodamaFx() {}

    public static void register() {
        FxRegistry.register("fuuin/kotodama_shi/kaku", c -> {
            Ji j = new Ji(c, c.entity() == null ? -1 : c.entity().getId());
            Ji was = IMA.put(j.nusi, j);
            if (was != null && was.toketa < 0) was.toku();
            FxEngine.add(j);
        });
        FxRegistry.register("fuuin/kotodama_shi/osu", c -> {
            Ji j = c.entity() == null ? null : IMA.get(c.entity().getId());
            if (j != null) j.osu(Math.round(c.param(0, TOMARU)));
        });
        FxRegistry.register("fuuin/kotodama_shi/toku", c -> {
            Ji j = c.entity() == null ? null : IMA.get(c.entity().getId());
            if (j != null) j.toku();
        });
        FxRegistry.register("fuuin/kotodama_shi/tomaru", KotodamaFx::tomaru);
        FxRegistry.register("fuuin/kotodama_shi/hajikeru", KotodamaFx::hajikeru);
    }

    private static float hash(int n) {
        float x = Mth.sin(n * 12.9898F) * 43758.547F;
        return x - Mth.floor(x);
    }

    /** 縫い止められた相手: 足もとに墨の輪、胸の前に小さな「止」 */
    private static void tomaru(FxContext c) {
        Entity e = c.entity();
        if (e == null) return;
        int n = Math.round(c.param(0, TOMARU));
        float w = e.getBbWidth(), h = e.getBbHeight(), oo = Mth.clamp(0.42F + 0.28F * w, 0.5F, 1.6F);
        FxStyle wa = FxStyle.brushRing(0.86F, 0.10F).ramp(SUMI).glow(0).bloom(0).lit(0.8F).soft(0.1F), ji = FxStyle.sprite("kotodama_ko").ramp(SHU).heat(1.25F).glow(0.35F).bloom(0.25F).lit(0).soft(0.05F);
        float mawari = 360 * hash(e.getId());
        c.draw(n + 8, (d, u, a) -> {
            Vec3 p = e.getPosition(d.partial());
            float k = CoreCurve.clamp(a / 5F), kie = CoreCurve.clamp((a - n) / 8F);
            d.at(p.add(0, 0.05, 0)).rotY(mawari).floor(wa.brush(k, 0.15F).erode(kie), w * 0.9F + 0.55F, w * 0.9F + 0.55F);
            d.billboard(ji.erode(Math.max(1 - CoreCurve.clamp((a - 1) / 6F), kie)), p.add(0, h + 0.42 + 0.25 * oo, 0), oo * (1.35F - 0.35F * CoreCurve.out(a / 4F)), 0);
        });
        c.emit("ink_splash_" + (1 + c.random.nextInt(4))).ramp(SUMI).matte().at(e.position().add(0, h * 0.55, 0)).sphere(w * 0.6F).outward().speed(0.10F, 0.26F).drag(0.72F).life(14, 26).size(0.06F, 0.16F).playSpeed().rotation(0, 360).burst(10);
    }

    /** ほどけた瞬間、体から墨が弾ける */
    private static void hajikeru(FxContext c) {
        Entity e = c.entity();
        if (e == null) return;
        Vec3 p = e.position().add(0, e.getBbHeight() * 0.55, 0), n = c.dir.lengthSqr() < 0.01 ? new Vec3(0, 0, 1) : c.dir;
        for (int i = 0; i < 3; i++) c.emit("ink_splash_" + (1 + i)).ramp(SUMI).matte().at(p).sphere(0.3F).dir(n.add(0, 0.35, 0), 60).speed(0.16F, 0.52F).gravity(0.035F).drag(0.92F).life(12, 24).size(0.10F, 0.34F).playSpeed().rotation(0, 360).burst(9);
        FxStyle w = FxStyle.brushRing(0.90F, 0.035F).ramp(SUMI).glow(0).bloom(0).lit(0.6F);
        c.draw(8, (d, u, a) -> d.at(p).face(n).quad(w.brush(1, 0.3F).erode(u), 0.4F + 1.7F * CoreCurve.out(u), 0.4F + 1.7F * CoreCurve.out(u)));
        FxScreen.shake(0.45F, 6, p, 24);
    }

    private static final class Ji extends FxNode {
        final FxContext c;
        final int nusi;
        final Vec3 at, f, r;
        final float yaw;
        final FxStyle sumi = ji(SUMI), usu = ji(USUZUMI), in = FxStyle.sprite("kotodama_in").ramp(SHU).heat(1.1F).glow(0.30F).bloom(0.25F).lit(0.25F), kasumi = FxStyle.glow().ramp(WASHI).heat(0.75F).glow(0.05F).bloom(0).soft(1.2F), tare = FxStyle.strip().ramp(SUMI).glow(0).bloom(0).lit(1).edge(0, 0.25F),
            tubu = FxStyle.sprite("water_droplet").ramp(SUMI).glow(0).bloom(0).lit(1).frameAt(0.3F);
        final FxModel fude = new FxModel("item/oofude");
        final FxStyle fudeS = fude.skin(USUZUMI);
        final float[][] tb = new float[TUBU][8];
        int t, osita = -1, toketa = -1, n = TOMARU;
        FxScreen.Mode iro;

        Ji(FxContext c, int nusi) {
            super(-1);
            this.c = c;
            this.nusi = nusi;
            at = c.pos;
            f = c.dir.lengthSqr() < 0.01 ? new Vec3(0, 0, 1) : c.dir.multiply(1, 0, 1).normalize();
            r = new Vec3(-f.z, 0, f.x);
            yaw = (float) (Mth.atan2(f.x, f.z) * Mth.RAD_TO_DEG);
            for (int i = 0; i < TUBU; i++) { // 跳ねる粒: 出どころ(字の上) 飛ぶ向き 大きさ
                float[] m = MICHI[i % 4][1 + (int) (hash(i) * 3.9F)], q = tb[i];
                float an = 6.283F * hash(i + 200), tate = (hash(i + 300) - 0.35F) * 1.5F, l = 1.4F + 5.6F * hash(i + 400) * hash(i + 450);
                q[0] = m[0] * OO;
                q[1] = m[1] * OO;
                q[2] = Mth.cos(an) * l;
                q[3] = tate * l * 0.7F;
                q[4] = Mth.sin(an) * l;
                q[5] = 0.05F + 0.16F * hash(i + 500) * hash(i + 550);
                q[6] = 360 * hash(i + 600);
                q[7] = 1.4F + 1.4F * hash(i + 700);
            }
        }

        private static FxStyle ji(FxRamp w) {
            return FxStyle.sprite("kotodama_si").ramp(w).glow(0).bloom(0).lit(0.85F);
        }

        /** 字の枠 (x, y) → 世界 */
        private Vec3 tokoro(float x, float y, float z) {
            return at.add(r.scale(x * OO)).add(0, y * OO, 0).add(f.scale(z));
        }

        private boolean tikai(double d) {
            return Minecraft.getInstance().gameRenderer.getMainCamera().getPosition().distanceTo(at) < d;
        }

        void osu(int n) {
            if (osita >= 0) return;
            osita = t;
            this.n = n;
            FxScreen.shake(0.9F, 10, at, 40);
            Vec3 p = tokoro(0.60F, 0.74F, -0.1F);
            c.emit("ink_splash_2").ramp(SHU).matte().at(p).sphere(0.3F).dir(f.scale(-1), 75).speed(0.12F, 0.4F).drag(0.74F).life(18, 34).size(0.06F, 0.16F).playSpeed().rotation(0, 360).burst(16);
            FxStyle w = FxStyle.brushRing(0.90F, 0.05F).ramp(SUMI).glow(0).bloom(0).lit(0.8F).soft(0.2F);
            Vec3 g = at.add(f.scale(-SAKI * 0.5)).add(0, 0.10 - TAKASA, 0);
            c.draw(11, (d, u, a) -> d.at(g).floor(w.brush(1, 0.1F).erode(0.1F + 0.9F * u * u), 1 + 14 * CoreCurve.out(u), 1 + 14 * CoreCurve.out(u)));
            c.draw(9, (d, u, a) -> d.warpRing(at, 20, 0.1F + 0.9F * u, 0.12F, 1 - u));
            if (tikai(26)) {
                FxScreen.impact(2, false);
                iro = FxScreen.mode(FxScreen.Grade.SUMIE, 1, n - 2, 12);
                iro.red = 1;
                if (c.mine()) Stage.hush(14);
            }
        }

        void toku() {
            if (toketa >= 0) return;
            toketa = t;
            FxScreen.shake(0.4F, 8, at, 30);
            for (int i = 0; i < 4; i++) for (float[] m : MICHI[i]) c.emit("ink_splash_" + (1 + i)).ramp(SUMI).matte().at(tokoro(m[0], m[1], 0)).sphere(0.35F).dir(new Vec3(0, -1, 0), 40).speed(0.04F, 0.24F).gravity(0.045F).drag(0.97F).life(14, 30).size(0.08F, 0.26F).playSpeed().randomStart().rotation(0, 360).burst(5);
        }

        /** 書き進み 0..1（四画で一つ） */
        private float susumi(float a) {
            float k = 0;
            for (float[] q : KAKU) k += 0.25F * CoreCurve.clamp((a - q[0]) / (q[1] - q[0]));
            return k;
        }

        /** 筆先の今の場所（字の枠） */
        private float[] hosaki(float a) {
            int i = 0;
            while (i < 3 && a > KAKU[i][1]) {
                if (a < KAKU[i + 1][0]) { // 次の画へ移る。宙を弧で
                    float k = CoreCurve.smooth((a - KAKU[i][1]) / (KAKU[i + 1][0] - KAKU[i][1]));
                    float[] p = MICHI[i][MICHI[i].length - 1], q = MICHI[i + 1][0];
                    return new float[] {Mth.lerp(k, p[0], q[0]), Mth.lerp(k, p[1], q[1]), -0.9F * Mth.sin(k * Mth.PI)};
                }
                i++;
            }
            float k = CoreCurve.clamp((a - KAKU[i][0]) / (KAKU[i][1] - KAKU[i][0])) * (MICHI[i].length - 1);
            int j = Math.min(MICHI[i].length - 2, (int) k);
            float[] p = MICHI[i][j], q = MICHI[i][j + 1];
            float ato = a > KAKU[3][1] ? CoreCurve.smooth((a - KAKU[3][1]) / 5) : a < KAKU[0][0] ? 1 - CoreCurve.clamp(a / KAKU[0][0]) : 0;
            return new float[] {Mth.lerp(k - j, p[0], q[0]) * 0.95F, Mth.lerp(k - j, p[1], q[1]) * 0.95F + 0.35F * ato, -1.6F * ato};
        }

        @Override
        protected void tick() {
            t++;
            for (int i = 0; i < 4; i++) {
                float a = t;
                if (a >= KAKU[i][0] && a <= KAKU[i][1] + 1) {
                    float[] q = hosaki(a);
                    Vec3 p = tokoro(q[0], q[1], 0);
                    c.emit("ink_splash_" + (1 + i)).ramp(SUMI).matte().at(p).sphere(0.28F).dir(f.scale(-1).add(0, 0.25, 0), 80).speed(0.08F, 0.34F).gravity(0.03F).drag(0.93F).life(8, 18).size(0.07F, 0.22F).playSpeed().randomStart().rotation(0, 360).burst(9);
                }
                if (t == Math.round(KAKU[i][1])) FxScreen.shake(i == 3 ? 0.42F : 0.28F, 5, at, 26);
            }
            if (osita < 0 && t > OSU + 20) kill(); // 途中で止められた
            if (osita >= 0 && toketa < 0 && t > osita + n + 20) toku();
            if (toketa >= 0 && t > toketa + 24) kill();
            if (!alive()) IMA.remove(nusi, this);
        }

        // -------------------------------------------------------- 描く

        @Override
        protected void render(FxDraw d, float age) {
            float p = d.partial(), a = t + p - 1, s = osita < 0 ? -1 : a - osita, o = toketa < 0 ? -1 : a - toketa, kaku = susumi(a), nagareru = o < 0 ? 0 : CoreCurve.clamp(o / 15F);
            // 夜でも字が読めるように、うしろに淡い紙の明るみ
            float usui = CoreCurve.smooth(a / 8F) * (1 - nagareru);
            if (usui > 0) d.billboard(kasumi.alpha(0.34F * usui), at.add(f.scale(0.9)), OO * 1.35F, 0);
            if (kaku > 0 && nagareru < 1) {
                float buru = s >= 0 ? 0.16F * (float) Math.exp(-s / 2.5F) : 0, er = 1 - kaku;
                moji(d, usu.erode(Math.min(1, er + 0.02F)), 0.13F, 1.015F, buru, nagareru, a);
                moji(d, sumi.erode(er), 0, 1, buru, nagareru, a);
                moji(d, sumi.erode(Math.min(1, er + 0.03F)), -0.10F, 0.995F, buru, nagareru, a);
            }
            sizuku(d, a, s, o);
            if (s >= -1 && osita >= 0) rakkan(d, s, nagareru);
            if (osita >= 0) tubu(d, s, o);
            if (a < OSU + 2) {
                float[] h = hosaki(a);
                Vec3 q = tokoro(h[0], h[1], h[2] - 0.05F);
                float[] m = hosaki(a - 1.2F);
                Vec3 oku = f.scale(-0.80).add(0, 0.75, 0).add(r.scale((m[0] - h[0]) * 1.4 + 0.18)).add(0, (m[1] - h[1]) * 0.8, 0).normalize();
                float er = Math.max(1 - CoreCurve.clamp(a / 2.5F), CoreCurve.clamp((a - KAKU[3][1] - 0.5F) / 4F));
                if (er < 1) {
                    d.push().at(q).litFrom(q).face(oku.scale(-1)).move(0, 0, -28.6F / 16 * 2.5F);
                    fude.draw(d, 2.5F, fudeS.erode(0.12F + 0.88F * er).alpha(0.92F));
                    d.pop();
                }
            }
        }

        private void moji(FxDraw d, FxStyle st, float z, float ookii, float buru, float nagareru, float a) {
            d.at(at.add(f.scale(z))).litFrom(at.subtract(f));
            d.cloth(st, 18, 18, (u, v, w) -> {
                float x = (u * 2 - 1) * ookii, y = (1 - v * 2) * ookii, R = Mth.sqrt(x * x + y * y), nami = buru == 0 ? 0 : buru * Mth.sin(R * 9 - a * 2.6F);
                float oti = 0;
                if (nagareru > 0) { // 重さに負けて、筋ごとに違う速さで流れ落ちる
                    float h = 0.5F + 0.5F * Mth.sin(x * 21 + 2 * Mth.sin(x * 7)), k = nagareru * nagareru;
                    oti = k * (0.35F + 1.25F * h) * (0.5F + 0.5F * v);
                    w.erode = Mth.clamp(nagareru * 1.5F - 0.5F + 0.25F * h * nagareru, 0, 1);
                }
                w.set((float) (r.x * x * OO + f.x * nami), (y - oti) * OO, (float) (r.z * x * OO + f.z * nami));
            });
        }

        /** 画の尻から垂れる雫。止まった世界では、垂れた途中で止まる */
        private void sizuku(FxDraw d, float a, float s, float o) {
            for (float[] q : SIZUKU) {
                float ima = s >= 0 ? osita : a, k = (ima - q[3]) * 0.085F;
                if (k <= 0) continue;
                float l = q[2] * OO * Math.min(1, k) * 1.15F, oti = o < 0 ? 0 : 0.045F * o * o, er = o < 0 ? 0 : CoreCurve.clamp((o - 5) / 9F);
                Vec3 h = tokoro(q[0], q[1] + 0.05F, -0.03F).add(0, -oti, 0);
                FxPath m = new FxPath();
                for (int j = 0; j <= 7; j++) {
                    float u = j / 7F;
                    m.add(h.add(0, -l * u, 0), q[4] * (1.15F - 0.75F * u + (u > 0.8F ? 0.55F * (u - 0.8F) * 5 : 0)));
                }
                d.ribbon(tare.erode(er), m);
            }
        }

        /** 朱の落款。上から「どん」と押される */
        private void rakkan(FxDraw d, float s, float nagareru) {
            float k = CoreCurve.clamp((s + 1.4F) / 1.4F), oo = 0.70F * (1 + 0.9F * (1 - k) * (1 - k)) * (1 + 0.10F * (float) Math.exp(-Math.max(s, 0) / 2) * Mth.sin(Math.max(s, 0) * 2.4F));
            if (nagareru >= 1) return;
            Vec3 p = tokoro(0.60F, 0.74F, -0.22F - 1.6F * (1 - k)).add(0, -2.2 * nagareru * nagareru, 0);
            d.push().at(p).litFrom(p.subtract(f)).rotY(yaw + 180).rotZ(-4).quad(in.alpha(k).erode(nagareru), oo, oo).pop();
            if (s >= 0 && s < 8) d.light(p, 7, 0xFF4020, 1.1F * (1 - s / 8));
        }

        /** 飛び散って、宙で止まった墨の粒 */
        private void tubu(FxDraw d, float s, float o) {
            if (s < 0) return;
            for (int i = 0; i < TUBU; i++) {
                float[] q = tb[i];
                float k = 1 - (float) Math.exp(-s / q[7]), oti = o < 0 ? 0 : 0.040F * o * o * (0.7F + 0.6F * hash(i));
                Vec3 p = at.add(r.scale(q[0] + q[2] * k)).add(f.scale(q[4] * k)).add(0, q[1] + q[3] * k - oti, 0);
                if (p.y < at.y - TAKASA + 0.1) continue;
                float er = o < 0 ? 0 : CoreCurve.clamp((o - 10) / 10F);
                d.billboard(tubu.erode(er), p, q[5] * (0.6F + 0.4F * CoreCurve.clamp(s / 2)), o < 0 ? q[6] : 0);
            }
        }
    }
}
