package dev.kiso.ninkai.client.jutsu.teiban;

import dev.kiso.ninkai.client.camera.CutList;
import dev.kiso.ninkai.client.fx.Curve;
import dev.kiso.ninkai.client.fx.FxContext;
import dev.kiso.ninkai.client.fx.FxDraw;
import dev.kiso.ninkai.client.fx.FxEngine;
import dev.kiso.ninkai.client.fx.FxModel;
import dev.kiso.ninkai.client.fx.FxNode;
import dev.kiso.ninkai.client.fx.FxPath;
import dev.kiso.ninkai.client.fx.FxRamp;
import dev.kiso.ninkai.client.fx.FxRegistry;
import dev.kiso.ninkai.client.fx.FxStyle;
import dev.kiso.ninkai.client.jutsu.CoreCurve;
import dev.kiso.ninkai.combat.CombatState;
import dev.kiso.ninkai.combat.effect.NkEffects;
import dev.kiso.ninkai.jutsu.JutsuRank;
import dev.kiso.ninkai.sound.NkSounds;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

import static dev.kiso.ninkai.jutsu.pack.teiban.Nemurineko.*;

/**
 * 瞳術・眠り猫の見た目。
 * 題: 欄間の彫り物。流れ: 木屑と一緒に床から彫り出され、くるりと一回りして丸くなる(〜12) → 天を向いて大あくび(16〜34) → 桃色の「ほわ」が敵から敵へうつる
 * → 鼻ちょうちんがふくらんではしぼむ → 雀が来て、猫は片目を薄くあけ(104)、紙のように畳まれて木屑に返る(122)。
 */
public final class NemurinekoFx {
    /** 春の宵の眠気: 紫 → 桃 → 生成り */
    private static final FxRamp HOWA = FxRamp.stops(0F, 0x5A4A7A, 0.3F, 0xA078A8, 0.58F, 0xE0A6BC, 0.82F, 0xF8D8D8, 1F, 0xFFF8EE);
    private static final FxRamp KUZU = FxRamp.stops(0F, 0x4A2E18, 0.4F, 0x96683C, 0.75F, 0xD2A66C, 1F, 0xF6DEB4);
    private static final FxRamp AWA = FxRamp.stops(0F, 0x8AA8C0, 0.4F, 0xBCD8E4, 0.75F, 0xE8F4F6, 1F, 0xFFFFFF);
    /** 大きさと、術者にも横顔が見えるように斜へ構える角度 */
    private static final float OO = 1.15F, KATAMUKI = 48;

    private NemurinekoFx() {}

    public static void register() {
        FxRegistry.register("doujutsu/nemurineko/neko", c -> FxEngine.add(new Neko(c)));
        FxRegistry.register("doujutsu/nemurineko/uturu", c -> {
            if (c.targetEntity() instanceof LivingEntity e) FxEngine.add(new Uturi(c, e));
        });
    }

    // ------------------------------------------------------------ 猫

    private static final class Neko extends FxNode {
        final FxContext c;
        final Vec3 at, f, botan;
        final FxModel neko = new FxModel("jutsu/nemurineko").play("nemurineko/akubi");
        final FxStyle ti = nuri(0xA06A3A), ko = nuri(0xF2E6D0), ku = nuri(0x3A261A);
        final FxStyle s = neko.plain(), sumi = neko.skin(KUZU).glow(0.1F).lit(0.5F);
        int t;

        Neko(FxContext c) {
            super(KIERU + 12);
            this.c = c;
            at = c.pos;
            f = c.dir.multiply(1, 0, 1).normalize();
            Vec3 mae = f.yRot(-KATAMUKI * Mth.DEG_TO_RAD);
            botan = at.add(new Vec3(mae.z, 0, -mae.x).scale(9.8 / 16 * OO)).add(mae.scale(4.2 / 16 * OO)).add(0, 7.4 / 16 * OO, 0);
            kezuri(16, 0.16F);
            System.out.println("[ramp-probe] full=" + (FxRamp.stops(0F, 0x010203, 1F, 0x030201) == FxRamp.SMOKE)); // TEMP
            if (c.mine() && c.entity() instanceof LivingEntity me) {
                CutList l = CutList.of(me, JutsuRank.C);
                l.gaze(3, 5, () -> at.add(0, 0.5, 0), 0.5F).gaze(AKUBI + 16, 8, null, 0);
                l.play();
            }
        }

        /** 木屑と、削りたての匂うような粉 */
        private void kezuri(int n, float v) {
            c.emit("rock_pebble").ramp(KUZU).matte().at(at.add(0, 0.15, 0)).ring(0.6F, 0.4F).outward().lift(0.16F).speed(0.03F, v).drag(0.95F).gravity(0.03F).bounce(0.3F).life(14, 28).size(0.03F, 0.075F).playSpeed().randomStart().burst(n);
            c.emit("smoke_poof_small").ramp(KUZU).matte().soft(0.4F).at(at.add(0, 0.15, 0)).ring(0.7F, 0.3F).outward().speed(0.03F, v * 0.6F).lift(0.01F).drag(0.88F).life(12, 20).size(0.2F, 0.38F).erode(Curve.of(0, 0.2F, 1, 1)).burst(n / 2);
        }

        @Override
        protected void tick() {
            t++;
            // 寝息: 鼻先から、とろりとした吐息
            Vec3 h = neko.at("hana");
            if (h != null && (t > 20 && t < 32 || t > 40 && t < USUME && t % 16 < 4)) {
                boolean oo = t < 32;
                c.emit("smoke_loop").ramp(HOWA).glow(0.12F).lit(0.4F).soft(0.4F).alpha(Curve.of(0, 0.75F, 1, 0.6F)).at(h).sphere(0.05F).dir(f.add(0, oo ? 1.1 : 0.4, 0), 18).speed(0.03F, oo ? 0.13F : 0.05F).drag(0.93F).lift(0.004F).life(16, 28).size(0.08F, oo ? 0.26F : 0.13F).sizeCurve(Curve.of(0, 0.4F, 1, 1.4F)).erode(Curve.of(0, 0.15F, 0.5F, 0.4F, 1, 1)).burst(1);
            }
            if (t == KIERU) kezuri(18, 0.12F);
        }

        @Override
        protected void render(FxDraw d, float age) {
            float a = t + d.partial(), deru = CoreCurve.back(Mth.clamp(a / 6F, 0, 1)), kie = CoreCurve.smooth((a - KIERU + 4) / 8F), mawari = 360 * CoreCurve.out((a - 1) / 10F);
            float er = Math.max(1 - Mth.clamp(a / 7F, 0, 1), kie);
            if (er < 1) {
                d.at(at.add(0, -0.45 * (1 - deru), 0)).face(f).rotY(mawari - KATAMUKI).scale(1 + 0.1F * kie, Math.max(0.05F, deru * (1 - 0.85F * kie)), 1 + 0.1F * kie);
                if (er > 0.01F) neko.draw(d, OO, s.erode(er), sumi.erode(1 - 0.75F * (1 - Math.abs(er * 2 - 1))));
                else neko.draw(d, OO, s.erode(0));
            }
            if (a > USUME - 14) suzume(d, a);
        }

        /** 雀: 飛んできて牡丹にとまり、小首をかしげ、猫の薄目に驚いて飛び去る */
        private void suzume(FxDraw d, float a) {
            float kuru = CoreCurve.smooth((a - USUME + 14) / 12F), saru = CoreCurve.smooth((a - USUME - 7) / 16F);
            if (saru >= 1) return;
            Vec3 yoko = new Vec3(f.z, 0, -f.x), eda = botan;
            Vec3 p = eda.add(yoko.scale(4 * (1 - kuru))).add(0, 2.4 * (1 - kuru) + 0.12 * Math.sin(kuru * Math.PI), 0).add(yoko.scale(3.5 * saru)).add(f.scale(-2.5 * saru)).add(0, 3.4 * saru, 0);
            boolean tobu = kuru < 0.98F || saru > 0.01F;
            Vec3 muki = saru > 0.01F ? yoko.add(f.scale(-0.7)) : kuru < 0.98F ? yoko.scale(-1) : f.scale(0.4).add(yoko.scale(-1));
            float hane = tobu ? 62 * Mth.sin(a * 2.3F) : 78, kubi = tobu ? 0 : 24 * Mth.sin(a * 0.7F);
            d.at(p).face(muki.normalize()).scale(1.35F);
            d.push().scale(0.075F, 0.07F, 0.115F).sphere(ti, 1).pop();
            d.push().move(0, -0.018, 0.02).scale(0.062F, 0.06F, 0.09F).sphere(ko, 1).pop();
            d.push().move(0, 0.065, 0.085).rotY(kubi).sphere(ti, 0.055F).move(0, -0.012, 0.012).sphere(ko, 0.048F).move(0, 0.002, 0.05).scale(0.4F, 0.4F, 1).sphere(ku, 0.03F).pop();
            d.push().move(0, 0.01, -0.13).rotX(-14).scale(0.03F, 0.008F, 0.07F).sphere(ku, 1).pop();
            for (int q = -1; q <= 1; q += 2) d.push().move(q * 0.055, 0.03, 0).rotZ(q * (tobu ? hane : -hane)).move(q * 0.07, 0, -0.01).scale(tobu ? 0.09F : 0.055F, 0.012F, 0.07F).sphere(ti, 1).pop();
        }
    }

    /** べた塗りの色。羽と体の小さな面に。階段は共用の灰色を使い、色は染める */
    private static FxStyle nuri(int rgb) {
        return FxStyle.tile("noise").uvA(1, 1).calm(1).ramp(FxRamp.GREY).heat(1.6F).tint(rgb).glow(0).bloom(0).lit(1).soft(0).solid(true);
    }

    // ------------------------------------------------------------ うつる眠気と、鼻ちょうちん

    private static final class Uturi extends FxNode {
        final FxContext c;
        final LivingEntity e;
        final Vec3 kara;
        final int tobu, naga;
        final FxPath michi = new FxPath();
        final FxStyle obi = FxStyle.tile("smoke", "noise").uvA(2, 1).uvB(1.6F, 0.8F).scrollA(-0.03F, 0).warp(0.3F).calm(0.5F).ramp(HOWA).glow(0.10F).bloom(0.1F).lit(0.4F).edge(0.25F, 0.4F).soft(0.3F),
            awa = FxStyle.tile("noise").uvA(2, 1).scrollA(0.004F, 0.002F).ramp(AWA).heat(1.3F).calm(0.6F).glow(0.10F).bloom(0.05F).lit(0.4F).alpha(0.55F).edgeSoft(0.3F).fresnel(0.72F, 0.5F).soft(0), teri = FxStyle.disc().ramp(FxRamp.WHITE).glow(0.5F).alpha(0.9F).soft(0);
        int t, neta = -1, wareta = -1;
        float fukure, fukureO;

        Uturi(FxContext c, LivingEntity e) {
            super(-1);
            this.c = c;
            this.e = e;
            kara = c.pos;
            tobu = Math.max(4, Math.round(c.param(0, 10)));
            naga = Math.round(c.param(1, 80));
        }

        private Vec3 kao(float p) {
            return e.getPosition(p).add(0, e.getEyeHeight(), 0);
        }

        private Vec3 basho(float k, float p) {
            Vec3 b = kao(p);
            double an = k * 9;
            return kara.lerp(b, k).add(0, 0.9 * Math.sin(k * Math.PI) + 0.12 * Math.sin(an), 0).add(0.16 * Math.cos(an) * (1 - k), 0, 0.16 * Math.sin(an) * (1 - k));
        }

        @Override
        protected void tick() {
            t++;
            fukureO = fukure;
            if (e.isRemoved() || t > tobu + naga + 30) {
                kill();
                return;
            }
            if (t == tobu) { // 顔の前で、ほわっと開く
                Vec3 k = kao(1);
                FxStyle w = FxStyle.brushRing(0.84F, 0.12F).ramp(HOWA).glow(0.1F).lit(0.5F);
                c.draw(12, (d, tt, age) -> d.at(kao(d.partial())).faceCamera().quad(w.brush(1, 0.3F).erode(0.1F + 0.9F * tt), 0.3F + 0.7F * CoreCurve.out(tt), 0.3F + 0.7F * CoreCurve.out(tt)));
                c.emit("smoke_loop").ramp(HOWA).glow(0.12F).lit(0.4F).soft(0.4F).alpha(Curve.of(0, 0.8F, 1, 0.6F)).at(k).sphere(0.25F).outward().speed(0.02F, 0.06F).lift(0.006F).drag(0.92F).life(16, 28).size(0.14F, 0.30F).erode(Curve.of(0, 0.15F, 0.5F, 0.4F, 1, 1)).burst(7);
            }
            boolean neru = CombatState.has(e, NkEffects.SLUMBER);
            if (neru && neta < 0) neta = t;
            if (neta >= 0 && wareta < 0) {
                float a = (t - neta) % 22;
                fukure = t - neta < 6 ? 0 : 0.35F + 0.65F * (a < 13 ? CoreCurve.smooth(a / 13F) : 1 - CoreCurve.smooth((a - 13) / 9F));
                if (!neru) {
                    wareta = t;
                    Vec3 b = awaPos(1);
                    NkSounds.play(c.level, b, "doujutsu.nemurineko.wareru", 0.8F, 1);
                    c.emit("water_droplet").ramp(AWA).glow(0.1F).lit(0.6F).at(b).sphere(0.12F).outward().speed(0.05F, 0.12F).drag(0.9F).gravity(0.02F).life(6, 12).size(0.03F, 0.06F).burst(8);
                    fukure = fukureO = 0;
                }
            }
            if (wareta >= 0 && t > wareta + 4 || neta < 0 && t > tobu + 14) kill();
        }

        private Vec3 awaPos(float p) {
            float y = Mth.rotLerp(p, e.yBodyRotO, e.yBodyRot) * Mth.DEG_TO_RAD, r = 0.24F * (float) Math.cbrt(e.getBbHeight() / 1.8F) * Mth.lerp(p, fukureO, fukure);
            Vec3 f = new Vec3(-Mth.sin(y), 0, Mth.cos(y));
            return kao(p).add(f.scale(e.getBbWidth() * 0.5 + 0.05 + r * 0.8)).add(-f.z * 0.06, -0.12 - r * 0.25, f.x * 0.06);
        }

        @Override
        protected void render(FxDraw d, float age) {
            float p = d.partial(), a = t + p;
            if (a < tobu + 6) {
                float head = Math.min(1, a / tobu), tail = Mth.clamp((a - 5) / tobu, 0, 1);
                michi.clear();
                for (int i = 0; i <= 12; i++) {
                    float k = Mth.lerp(i / 12F, tail, head);
                    michi.add(basho(k, p), 0.22F * Mth.sin(Mth.PI * (0.12F + 0.8F * i / 12F)));
                }
                d.ribbon(obi.erode(0.12F), michi);
            }
            float r = 0.24F * (float) Math.cbrt(e.getBbHeight() / 1.8F) * Mth.lerp(p, fukureO, fukure);
            if (r > 0.01F) {
                Vec3 b = awaPos(p);
                d.at(b).sphere(awa, r);
                Vec3 hi = b.add(d.right().scale(-r * 0.42)).add(d.up().scale(r * 0.46));
                d.billboard(teri, hi, r * 0.17F, 0);
            }
        }
    }
}
