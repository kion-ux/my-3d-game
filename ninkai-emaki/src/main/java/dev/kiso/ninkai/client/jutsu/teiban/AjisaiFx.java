package dev.kiso.ninkai.client.jutsu.teiban;

import static dev.kiso.ninkai.jutsu.pack.teiban.Ajisai.*;

import dev.kiso.ninkai.client.fx.Curve;
import dev.kiso.ninkai.client.fx.FxAnchor;
import dev.kiso.ninkai.client.fx.FxContext;
import dev.kiso.ninkai.client.fx.FxDraw;
import dev.kiso.ninkai.client.fx.FxEngine;
import dev.kiso.ninkai.client.fx.FxModel;
import dev.kiso.ninkai.client.fx.FxNode;
import dev.kiso.ninkai.client.fx.FxPose;
import dev.kiso.ninkai.client.fx.FxRamp;
import dev.kiso.ninkai.client.fx.FxRegistry;
import dev.kiso.ninkai.client.fx.FxScreen;
import dev.kiso.ninkai.client.fx.FxStyle;
import dev.kiso.ninkai.client.jutsu.CoreCurve;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

/** 封癒術・紫陽花の煙の見た目。煙の玉の上へ、四枚の萼の小花が螺旋の順に開く。終わりは一輪ずつ滴になって落ちる */
public final class AjisaiFx {
    /** 青・紫・赤。土の色で選ぶ */
    private static final FxRamp[] HANA = {FxRamp.stops(0F, 0x1E2E5E, 0.35F, 0x3E62A8, 0.7F, 0x86AEE0, 1F, 0xE4F0F6), FxRamp.stops(0F, 0x34205A, 0.35F, 0x6E4A9E, 0.7F, 0xB592D6, 1F, 0xF0E4F6), FxRamp.stops(0F, 0x5A1838, 0.35F, 0xA83A68, 0.7F, 0xE488A6, 1F, 0xFCE4E2)};
    private static final FxRamp HA = FxRamp.stops(0F, 0x10241C, 0.35F, 0x2C583A, 0.7F, 0x6E9A54, 1F, 0xD0DC90), KEMURI = FxRamp.stops(0F, 0x7C8A8E, 0.4F, 0xB4C0BC, 0.75F, 0xE4E6DA, 1F, 0xFCFAF0), KAMI = FxRamp.stops(0F, 0x8C7A5C, 0.5F, 0xDCCFAE, 1F, 0xFFFAEC);

    private AjisaiFx() {}

    public static void register() {
        FxRegistry.register("fuuin/ajisai/saku", AjisaiFx::saku);
        FxRegistry.register("fuuin/ajisai/ataru", c -> {
            FxRamp r = HANA[c.param(0, 0) < 0.25F ? 0 : c.param(0, 0) > 0.75F ? 2 : 1];
            c.emit("ajisai_hana").ramp(r).matte().sphere(0.35F).outward().lift(0.5F).speed(0.03F, 0.10F).gravity(0.006F).drag(0.92F).life(16, 28).size(0.10F, 0.17F).pickFrame().spin(-8, 8).sizeCurve(Curve.SHRINK).burst(4);
            c.emit("smoke_poof_small").ramp(r).matte().alpha(0.55F, Curve.HOLD_FADE).sphere(0.3F).outward().speed(0.02F, 0.06F).drag(0.9F).life(12, 20).size(0.25F, 0.45F).burst(2);
        });
    }

    private static void saku(FxContext c) {
        if (!(c.entity() instanceof LivingEntity w)) return;
        Vec3 at = c.pos;
        // 薬包: 手の中で折り目がつぶれ、粉が指のあいだから漏れる
        FxModel tutumi = new FxModel("jutsu/yakuhou");
        FxStyle kami = tutumi.plain().lit(1);
        FxAnchor te = c.bone("hand_r");
        FxPose p = new FxPose();
        c.draw(NIGIRU + 3, (d, t, a) -> {
            if (!te.resolve(d.partial(), p)) return;
            float k = CoreCurve.smooth((a - NIGIRU + 1) / 2F);
            d.anchor(p).move(0, -0.12, -0.02).scale(1 + 0.25F * k, 1 - 0.65F * k, 1 + 0.25F * k);
            tutumi.draw(d, 0.62F, kami.erode(CoreCurve.smooth((a - NIGIRU - 1) / 2F)));
        });
        c.after(NIGIRU, () -> {
            c.emit("item_scrap").ramp(KAMI).matte().at(te).sphere(0.06F).outward().lift(0.6F).speed(0.04F, 0.12F).gravity(0.012F).drag(0.92F).life(14, 26).size(0.04F, 0.08F).pickFrame().spin(-20, 20).burst(9);
            c.emit("smoke_poof_small").ramp(KEMURI).matte().at(te).sphere(0.06F).outward().speed(0.02F, 0.07F).drag(0.88F).life(10, 18).size(0.12F, 0.24F).burst(4);
        });
        FxRamp iro = HANA[c.param(4, 0) > 0.5F ? 2 : 0];
        // 息: 掌の上から、煙と小花が帯になって走る
        double far = w.getEyePosition().distanceTo(at);
        c.every(HUKU + 9, t -> {
            if (t < HUKU) return;
            Vec3 kuti = w.getEyePosition().add(w.getLookAngle().scale(0.7)).add(0, -0.22, 0), way = at.add(0, 0.7, 0).subtract(kuti), v = way.normalize();
            int life = Math.max(6, (int) (far / HAYASA));
            for (int i = 0; i < 2; i++) c.emit(i == 0 ? "smoke_billow" : "smoke_steam").ramp(i == 0 ? KEMURI : iro).matte().lit(0.9F).soft(0.4F).at(kuti).sphere(0.08F).dir(v, 7).speed((float) HAYASA * 0.92F, (float) HAYASA * 1.12F).drag(0.985F).life(life * 0.8F, life * 1.15F).size(0.5F + 0.04F * (float) far, 0.7F + 0.07F * (float) far).sizeCurve(Curve.of(0, 0.16F, 0.5F, 0.6F, 1, 1)).erode(Curve.of(0, 0, 0.6F, 0.15F, 1, 1)).rotation(-60, 60).burst(1);
            c.emit("ajisai_hana").ramp(iro).matte().at(kuti).sphere(0.12F).dir(v, 9).speed((float) HAYASA * 0.8F, (float) HAYASA * 1.2F).drag(0.98F).life(life * 0.8F, life * 1.2F).size(0.10F, 0.20F).sizeCurve(Curve.of(0, 0.3F, 0.4F, 1, 1, 0.8F)).pickFrame().spin(-24, 24).tumble().burst(3);
        });
        FxEngine.add(new Sigemi(c, todoku(mouth(w).distanceTo(at))));
    }

    private static Vec3 mouth(LivingEntity w) {
        return w.getEyePosition().add(0, -0.2, 0);
    }

    /** 花の玉ひとつ */
    private static final class Tama {
        Vec3 g, sin;
        float r;
        int iro, saku;
        /** 小花: 向き x y z, 大きさ, 回り, 明るさ, 散る時 */
        float[] hana;
        /** 葉の向き */
        float ha;
    }

    private static final class Sigemi extends FxNode {
        final FxContext c;
        final int tuku;
        final Tama[] tama = new Tama[TAMA];
        final FxStyle[] hana = new FxStyle[3], sin = new FxStyle[3];
        final FxStyle ha = FxStyle.sprite("ajisai_ha").ramp(HA).matte().lit(1).edgeSoft(0.05F).solid(true), kuki = FxStyle.strip().ramp(HA).matte().heat(0.6F).lit(1);

        Sigemi(FxContext c, int tuku) {
            super(tuku + SAKU + 40);
            this.c = c;
            this.tuku = tuku;
            for (int i = 0; i < 3; i++) {
                hana[i] = FxStyle.sprite("ajisai_hana").ramp(HANA[i]).matte().lit(0.92F).glow(0.04F).soft(0.05F).edgeSoft(0.04F).solid(true);
                sin[i] = FxStyle.tile("smoke", "noise").uvA(2, 1).uvB(3, 2).scrollA(0.004F, 0.006F).warp(0.3F).calm(0.55F).ramp(HANA[i]).matte().lit(0.9F).heat(0.62F).soft(0.4F).edgeSoft(0.2F);
            }
            float mazaru = 0;
            for (int i = 0; i < TAMA; i++) mazaru += c.param(i * 5 + 4, 0);
            boolean ryou = mazaru > 0.5F && mazaru < TAMA - 0.5F;
            for (int i = 0; i < TAMA; i++) {
                Tama t = tama[i] = new Tama();
                t.g = c.pos.add(c.param(i * 5, 0), c.param(i * 5 + 1, 0), c.param(i * 5 + 2, 0));
                t.r = c.param(i * 5 + 3, 1);
                t.sin = t.g.add(0, t.r * (i == 0 ? 0.95 : 0.72) + (i == 0 ? 0.25 : 0), 0);
                // 色の違う土が隣り合う所は、混ざって紫になる玉も出る
                t.iro = ryou && i % 2 == 0 ? 1 : c.param(i * 5 + 4, 0) > 0.5F ? 2 : 0;
                t.saku = tuku + (i == 0 ? 0 : 2 + i);
                t.ha = c.rand(0, 360);
                int n = Math.round(46 * t.r * t.r + 14);
                t.hana = new float[n * 7];
                for (int k = 0; k < n; k++) {
                    float y = 1 - 1.62F * (k + 0.5F) / n, q = Mth.sqrt(Math.max(0, 1 - y * y)), a = k * 2.39996F;
                    int o = k * 7;
                    t.hana[o] = Mth.sin(a) * q + c.rand(-0.05F, 0.05F);
                    t.hana[o + 1] = y;
                    t.hana[o + 2] = Mth.cos(a) * q + c.rand(-0.05F, 0.05F);
                    t.hana[o + 3] = c.rand(0.40F, 0.52F);
                    t.hana[o + 4] = c.rand(0, 360);
                    t.hana[o + 5] = 0.86F + 0.16F * y + c.rand(-0.08F, 0.10F);
                    t.hana[o + 6] = SAKU - 14 + 26 * (float) Math.pow(c.rand(0, 1), 0.8);
                }
            }
        }

        @Override
        protected void tick() {
            for (Tama t : tama) {
                int a = age - t.saku;
                if (a == 0) {
                    c.emit("smoke_billow").ramp(KEMURI).matte().lit(0.9F).soft(0.5F).at(t.sin).sphere(t.r * 0.4F).outward().speed(0.05F, 0.14F).drag(0.86F).life(14, 24).size(t.r * 0.5F, t.r * 0.8F).erode(Curve.of(0, 0, 0.4F, 0.15F, 1, 1)).rotation(-50, 50).burst(6);
                    c.emit("ajisai_hana").ramp(HANA[t.iro]).matte().at(t.sin).sphere(t.r * 0.7F).outward().lift(0.3F).speed(0.08F, 0.20F).gravity(0.008F).drag(0.90F).life(20, 36).size(0.09F, 0.16F).pickFrame().spin(-16, 16).tumble().sizeCurve(Curve.SHRINK).burst(6);
                    if (t == tama[0]) FxScreen.shake(0.16F, 5, t.g, 14);
                }
                // 立ちのぼる薬の香り
                if (a > 8 && a < SAKU - 10 && age % 14 == (int) (t.ha % 14)) c.emit("smoke_steam").ramp(HANA[t.iro]).matte().lit(0.9F).soft(0.5F).at(t.sin.add(0, t.r * 0.6, 0)).sphere(t.r * 0.6F).upward(30).speed(0.015F, 0.04F).drag(0.98F).life(30, 46).size(0.4F, 0.8F).alpha(0.45F, Curve.HOLD_FADE).burst(1);
                if (a < SAKU - 14 || a > SAKU + 14) continue;
                // 一輪ずつ、滴になって落ちる
                for (int k = 0; k < t.hana.length; k += 7) {
                    if ((int) t.hana[k + 6] != a || k % 14 != 0) continue;
                    Vec3 p = t.sin.add(t.hana[k] * t.r, t.hana[k + 1] * t.r, t.hana[k + 2] * t.r);
                    c.emit("water_droplet").ramp(HANA[t.iro]).matte().lit(0.9F).at(p).dir(new Vec3(0, -1, 0), 8).speed(0.02F, 0.06F).gravity(0.035F).life(14, 22).size(0.06F, 0.10F).pickFrame().dieOnHit().burst(1);
                }
                if (a == SAKU - 2) c.decal(FxStyle.sprite("ink_splash_" + (1 + (int) (t.ha % 5))).ramp(HANA[t.iro]).matte().lit(1).heat(0.7F).alpha(0.75F).frame(0), t.g, t.r * 1.5F, t.ha, 90);
            }
        }

        @Override
        protected void render(FxDraw d, float age) {
            for (int i = 0; i < tama.length; i++) {
                Tama t = tama[i];
                float a = age - t.saku;
                if (a < -1) continue;
                float hiraku = CoreCurve.back(a / 7F), kieru = CoreCurve.smooth((a - SAKU + 6) / 16F), yure = Mth.sin(age * 0.07F + i * 1.7F);
                Vec3 o = t.sin.add(0.04 * yure, -0.18 * kieru, 0.03 * Mth.cos(age * 0.06F + i));
                // 縁がぎざぎざの葉が、玉の下から四方へ
                for (int k = 0; k < 4; k++) {
                    float b = CoreCurve.back((a - k) / 6F);
                    if (b <= 0 || kieru >= 1) continue;
                    d.at(t.g.add(0, 0.10 + 0.05 * k, 0)).rotY(t.ha + k * 90 + 13 * k).rotX(-64 + 5 * yure + 16 * kieru).move(0, 0.80 * t.r * b, 0);
                    d.quad(ha.heat(0.92F + 0.06F * k).erode(kieru), 1.15F * t.r * b, 1.5F * t.r * b);
                }
                // 芯の煙
                float r = t.r * 0.80F * Math.max(0.01F, hiraku) * (1 - 0.25F * kieru);
                d.at(o).sphere(sin[t.iro].erode(Mth.clamp(0.10F + kieru, 0, 1)), r);
                FxStyle s = hana[t.iro];
                int n = t.hana.length / 7;
                for (int k = 0; k < n; k++) {
                    int q = k * 7;
                    float h = CoreCurve.back((a - HIRAKU * (float) k / n) / 5F), ti = CoreCurve.smooth((a - t.hana[q + 6]) / 6F), z = t.hana[q + 3] * h * (1 - ti);
                    if (z <= 0.01F) continue;
                    float x = t.hana[q], y = t.hana[q + 1], w = t.hana[q + 2], rr = t.r * (0.86F + 0.14F * h) + 0.02F * Mth.sin(age * 0.11F + k);
                    d.at(o.x + x * rr, o.y + y * rr - 0.5 * ti, o.z + w * rr).face(new Vec3(x, y, w)).rotZ(t.hana[q + 4] + 5 * yure).quad(s.frame(k % 4).heat(t.hana[q + 5]).erode(ti * 0.8F), z, z);
                }
            }
        }
    }
}
