package dev.kiso.ninkai.client.jutsu.teiban;

import dev.kiso.ninkai.client.camera.CutList;
import dev.kiso.ninkai.client.fx.Curve;
import dev.kiso.ninkai.client.fx.FxContext;
import dev.kiso.ninkai.client.fx.FxDebris;
import dev.kiso.ninkai.client.fx.FxDraw;
import dev.kiso.ninkai.client.fx.FxEngine;
import dev.kiso.ninkai.client.fx.FxModel;
import dev.kiso.ninkai.client.fx.FxNode;
import dev.kiso.ninkai.client.fx.FxPath;
import dev.kiso.ninkai.client.fx.FxRamp;
import dev.kiso.ninkai.client.fx.FxRegistry;
import dev.kiso.ninkai.client.fx.FxScreen;
import dev.kiso.ninkai.client.fx.FxStyle;
import dev.kiso.ninkai.client.jutsu.CoreCurve;
import dev.kiso.ninkai.jutsu.JutsuRank;
import dev.kiso.ninkai.jutsu.pack.teiban.Makuragaeshi;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

import static dev.kiso.ninkai.jutsu.pack.teiban.Makuragaeshi.*;

/**
 * 題: 目が合ったが最後、枕を返される。
 * 流れ: 敵の前に大きな目がひとつ開いて、閉じる → 足もとに箱枕が跳ね上がり、陰から小僧がのぞく → 「ぱたん」。小石も葉も敵も、空へ落ちていく →
 *   空に敷かれた畳へ頭から着く → もう一度「ぱたん」。小僧は枕ごと逃げ、敵は本当の地面へ → あかんべをして引っこむ。
 * 見せ場: 上へ落ちる敵と、空の畳。
 */
public final class MakuragaeshiFx {
    private static final FxRamp NUNO = FxRamp.stops(0F, 0x2A0C24, 0.35F, 0x7A2C58, 0.7F, 0xC8688E, 1F, 0xFFD8E0), KIN = FxRamp.stops(0F, 0x4A2C08, 0.4F, 0xB87E22, 0.75F, 0xF2CC68, 1F, 0xFFF8DC),
        TIRI = FxRamp.stops(0F, 0x4A3C30, 0.4F, 0x8E7A62, 0.75F, 0xD0BC9A, 1F, 0xFFF6E0), KARA = FxRamp.stops(0F, 0x140C08, 0.5F, 0x3A241A, 1F, 0x7A583C), KAGE = FxRamp.stops(0F, 0x0A060C, 1F, 0x140C18), HA = FxRamp.stops(0F, 0x1E3214, 0.5F, 0x5C8030, 1F, 0xC8DC78);
    /** 枕・小僧・畳の大きさ */
    private static final float OM = TAKA / 14.8F * 16, OK = 2.1F, OT = 1.3F;

    private MakuragaeshiFx() {}

    public static void register() {
        Sakasama.init();
        FxRegistry.register("doujutsu/makuragaeshi/awaseru", MakuragaeshiFx::awaseru);
        FxRegistry.register("doujutsu/makuragaeshi/makura", c -> FxEngine.add(new Makura(c)));
    }

    /** べた塗り */
    private static FxStyle nuri(int rgb) {
        return FxStyle.tile("noise").uvA(1, 1).calm(1).ramp(FxRamp.GREY).heat(1.6F).tint(rgb).glow(0).bloom(0).lit(1).soft(0).solid(true);
    }

    // ------------------------------------------------------------ 目が合う

    private static void awaseru(FxContext c) {
        Vec3 kara = c.pos;
        FxStyle ito = FxStyle.tile("slash", "noise").uvA(1, 1).ramp(KIN).glow(0.35F).bloom(0.25F).lit(0.2F).edge(0.05F, 0.3F);
        FxStyle siro = nuri(0xF6EEDC).lit(0.3F).glow(0.12F), hito = nuri(0xB8761E).lit(0.3F).glow(0.2F), kuro = nuri(0x140A12).lit(0.3F), mabuta = nuri(0x7A2C58).lit(0.4F).glow(0.05F), sumi = nuri(0x160A14).lit(0.2F);
        java.util.function.Function<Float, Vec3> me = p -> {
            if (!(c.targetEntity() instanceof LivingEntity e) || e.isRemoved()) return c.target.add(0, 1.4, 0);
            return e.getPosition(p).add(0, e.getBbHeight() + 0.75, 0);
        };
        FxPath michi = new FxPath();
        c.draw(MAKURA + 5, (d, u, a) -> {
            Vec3 b = me.apply(d.partial());
            if (a < 5) { // 視線
                float h = CoreCurve.out(a / 2.2F), t = CoreCurve.smooth((a - 1.6F) / 3F);
                michi.clear();
                for (int i = 0; i <= 10; i++) {
                    float k = Mth.lerp(i / 10F, t, h);
                    michi.add(kara.lerp(b, k).add(0, 0.10 * Mth.sin(k * 9), 0), 0.045F * Mth.sin(Mth.PI * i / 10F) + 0.004F);
                }
                d.ribbon(ito, michi);
            }
            // 敵の頭の上に、大きな目がひとつ。開いて、こちらを見て、閉じる
            float hiraku = CoreCurve.back(CoreCurve.clamp((a - 0.5F) / 2.2F)) * (1 - CoreCurve.smooth((a - 5.2F) / 1.6F)), kie = CoreCurve.clamp((a - 7.4F) / 1.6F);
            if (a < 0.4F || kie >= 1) return;
            float w = 0.80F * CoreCurve.back(CoreCurve.clamp(a / 1.6F)), h = 0.44F * Math.max(0.02F, hiraku), migi = 0.10F * Mth.sin(a * 1.4F);
            d.at(b).faceCamera().scale(1 - 0.3F * kie);
            me(d, siro, w * 0.96F, h, 0, 0);
            d.push().move(migi, 0, 0.006);
            maru(d, hito, 0.30F, Math.min(0.30F, h * 0.97F));
            maru(d.move(0, 0, 0.006), kuro, 0.15F, Math.min(0.15F, h * 0.8F));
            maru(d.move(0.08, Math.min(0.09F, h * 0.3F), 0.006), siro, 0.05F, Math.min(0.05F, h * 0.3F));
            d.pop();
            me(d, mabuta, w, 0.62F, h, 1);
            me(d, mabuta, w, 0.40F, h, -1);
            for (int i = -3; i <= 3; i++) { // まつ毛
                float x = i / 3.6F, muki = Mth.clamp(h / 0.16F - 1, -1, 1), y = h * (float) Math.sqrt(1 - x * x);
                maru(d.push().move(x * w, y + 0.01, 0.02).rotZ(-x * 46 * muki).move(0, 0.10 * muki, 0), sumi, 0.022F, 0.13F);
                d.pop();
            }
        });
    }

    /** 楕円の布 */
    private static void maru(FxDraw d, FxStyle s, float w, float h) {
        d.cloth(s, 8, 6, (u, v, n) -> {
            float x = u * 2 - 1;
            n.set(x * w, (1 - 2 * v) * h * (float) Math.sqrt(Math.max(0, 1 - x * x)), 0);
        });
    }

    /** 目の形の布。gawa 0=白目 1=上まぶた（白目の上の縁から h の高さまで） -1=下まぶた */
    private static void me(FxDraw d, FxStyle s, float w, float h, float aki, int gawa) {
        d.cloth(s, 14, 4, (u, v, n) -> {
            float x = u * 2 - 1, k = (float) Math.sqrt(Math.max(0, 1 - x * x));
            if (gawa == 0) n.set(x * w, h * k * (1 - 2 * v), 0);
            else n.set(x * w, gawa * Mth.lerp(v, Math.max(aki * k, h * k), aki * k), 0.012F);
        });
    }

    // ------------------------------------------------------------ 枕と小僧と、空の畳

    private static final class Makura extends FxNode {
        final FxContext c;
        final Vec3 at, f, w;
        final float ten;
        final FxModel makura = new FxModel("jutsu/hakomakura"), kozou = new FxModel("jutsu/makurakozou").play("makurakozou/kaesu");
        final FxModel[] ita = {new FxModel("jutsu/tatami"), new FxModel("jutsu/tatami"), new FxModel("jutsu/tatami")};
        final FxStyle sm = makura.plain(), sk = kozou.plain(), st = ita[0].plain(), kage = FxStyle.disc().ramp(KAGE).glow(0).bloom(0).lit(0).soft(0.2F),
            nagare = FxStyle.tile("slash", "noise").uvA(1, 1).calm(0.6F).ramp(TIRI).glow(0.10F).bloom(0).lit(0.7F).edge(0, 0.3F).soft(0.3F);
        final FxPath michi = new FxPath();
        final List<LivingEntity> hito = new ArrayList<>();
        final boolean jibun;
        /** 術の時計（出た時が MAKURA） */
        int t = MAKURA;

        Makura(FxContext c) {
            super(-1);
            this.c = c;
            at = c.pos;
            f = c.dir.multiply(1, 0, 1).normalize();
            w = new Vec3(f.z, 0, -f.x);
            ten = c.param(0, TAKA + SORA + 1.8F);
            boolean me = false;
            for (int i = 0; i < c.param(1, 0); i++) {
                int id = Math.round(c.param(2 + i, 0));
                if (!(c.level.getEntity(Math.abs(id)) instanceof LivingEntity e)) continue;
                boolean oo = id < 0;
                hito.add(e);
                me |= e == Minecraft.getInstance().player;
                Sakasama.mawase(e, w, p -> !alive() ? 0 : Makuragaeshi.sakasa(t + p, oo));
            }
            jibun = me;
            BlockState tuti = FxDebris.below(c.level, at.add(0, 0.3, 0));
            if (tuti != null) FxDebris.burst(c.level, tuti, at.add(0, 0.2, 0), new Vec3(0, 1, 0), 0.8F, 0.26F, 10, 0.18F, c.random);
            hokori(1.0F, 0, 12);
            if (c.mine() && c.entity() instanceof LivingEntity m) {
                CutList l = CutList.of(m, JutsuRank.B);
                l.gaze(1, 5, () -> at.add(0, 1.4, 0), 0.5F).gaze(KAESU - MAKURA, 9, () -> at.add(0, ten * 0.7, 0), 0.6F).gaze(MODOSU - MAKURA, 6, () -> at.add(0, 1.0, 0), 0.6F, 2, 0).gaze(OTIRU - MAKURA + 4, 8, null, 0);
                l.play();
            }
        }

        private void hokori(float r, double y, int n) {
            c.emit("dust_kick").ramp(TIRI).matte().soft(0.5F).at(at.add(0, 0.12 + y, 0)).ring(r, 0.3F).outward().speed(0.08F, 0.20F).drag(0.86F).life(9, 17).size(0.28F, 0.58F).burst(n);
        }

        /** そば殻 */
        private void sobagara(Vec3 p, int n, float v) {
            c.emit("rock_pebble").ramp(KARA).matte().at(p).sphere(0.7F).outward().lift(0.02F).speed(0.05F, v).drag(0.95F).gravity(0.02F).bounce(0.3F).life(14, 28).size(0.025F, 0.055F).playSpeed().randomStart().rotation(0, 360).burst(n);
        }

        @Override
        protected void tick() {
            t++;
            if (t > OWARI + 2) {
                for (LivingEntity e : hito) Sakasama.modosu(e);
                kill();
                return;
            }
            if (t == KAESU) {
                FxScreen.shake(0.45F, 8, at, 26);
                hokori(1.5F, 0, 16);
                sobagara(at.add(0, TAKA * 0.8, 0), 26, 0.18F);
                if (jibun) FxScreen.vignette(0x140A18, 0.7F, MODOSU - KAESU, 8);
            }
            if (t >= KAESU && t < TENJO + 2) { // 小石も葉も土も、上へ落ちる
                float r = HIROSA + 0.9F;
                c.emit("rock_pebble").ramp(TIRI).matte().at(at.add(0, 0.1, 0)).ring(r * 0.55F, r * 0.5F).dir(new Vec3(0, 1, 0), 6).speed(0.05F, 0.16F).gravity(-0.045F).life(14, 20).size(0.03F, 0.10F).playSpeed().randomStart().rotation(0, 360).burst(7);
                c.emit("leaf_" + (1 + t % 4)).ramp(HA).matte().at(at.add(0, 0.1, 0)).ring(r * 0.55F, r * 0.5F).dir(new Vec3(0, 1, 0), 16).speed(0.04F, 0.12F).gravity(-0.030F).turbulence(0.02F, 0.5F).life(16, 24).size(0.10F, 0.18F).playSpeed().randomStart().rotation(0, 360).burst(1);
                if (t % 2 == 0) c.emit("dust_kick").ramp(TIRI).matte().soft(0.5F).at(at.add(0, 0.1, 0)).ring(r * 0.55F, r * 0.5F).dir(new Vec3(0, 1, 0), 8).speed(0.10F, 0.24F).gravity(-0.02F).drag(0.98F).life(12, 18).size(0.22F, 0.46F).alpha(0.75F, Curve.BELL).burst(2);
            }
            if (t == TENJO && !hito.isEmpty()) {
                FxScreen.shake(0.40F, 7, at, 26);
                Vec3 u = at.add(0, ten - 0.25, 0);
                c.emit("dust_kick").ramp(TIRI).matte().soft(0.5F).at(u).ring(0.6F, 0.4F).outward().speed(0.10F, 0.24F).drag(0.86F).life(10, 20).size(0.3F, 0.7F).burst(16);
                c.emit("sand_grain").ramp(KIN).matte().at(u).ring(0.7F, 0.4F).outward().speed(0.06F, 0.2F).drag(0.94F).gravity(0.03F).life(16, 30).size(0.03F, 0.06F).playSpeed().burst(16);
            }
            if (t == MODOSU) {
                FxScreen.shake(0.40F, 7, at, 26);
                hokori(1.5F, 0, 14);
                sobagara(at.add(0, TAKA * 0.8, 0), 22, 0.18F);
            }
            if (t == OTIRU && !hito.isEmpty()) otiru();
            if (t == OWARI - 5) {
                Vec3 p = at.add(f.scale(HIKU));
                c.emit("smoke_poof_small").ramp(NUNO).matte().soft(0.4F).at(p.add(0, 0.5, 0)).sphere(0.8F).outward().speed(0.03F, 0.12F).lift(0.01F).drag(0.88F).life(12, 22).size(0.4F, 0.8F).erode(Curve.of(0, 0.15F, 1, 1)).burst(16);
                sobagara(p.add(0, 0.6, 0), 16, 0.14F);
            }
        }

        /** 小僧が枕ごと逃げる長さ */
        private static final double HIKU = 2.3;

        private void otiru() {
            FxScreen.shake(0.85F, 12, at, 30);
            hokori(0.8F, 0, 26);
            BlockState b = FxDebris.below(c.level, at.add(0, 0.3, 0));
            if (b != null) FxDebris.burst(c.level, b, at.add(0, 0.2, 0), new Vec3(0, 1, 0), 1.1F, 0.42F, 26, 0.24F, c.random);
            FxStyle wa = FxStyle.brushRing(0.88F, 0.035F).ramp(TIRI).glow(0.05F).bloom(0).lit(0.8F).soft(0.2F).alpha(0.8F);
            c.draw(9, (d, u, a) -> d.at(at.add(0, 0.08, 0)).floor(wa.brush(1, 0.2F).erode(0.06F + 0.94F * u), 0.7F + 3.0F * CoreCurve.out(u), 0.7F + 3.0F * CoreCurve.out(u)));
            c.draw(6, (d, u, a) -> d.warpRing(at.add(0, 0.6, 0), 4.5F, u, 0.2F, 0.6F * (1 - u)));
        }

        @Override
        protected void render(FxDraw d, float age) {
            float a = t + d.partial() - 1, deru = CoreCurve.back(CoreCurve.clamp((a - MAKURA) / 3.5F)), kie = CoreCurve.clamp((a - OWARI + 5) / 5F);
            Vec3 p = at.add(f.scale(HIKU * CoreCurve.smooth((a - MODOSU - 2) / 5F)));
            // 枕: 芯を軸に、長い辺をはさんで返る
            float k1 = CoreCurve.clamp((a - KAESU) / 4F), k2 = CoreCurve.clamp((a - MODOSU) / 4F), k = k2 > 0 ? k2 : k1, mawari = 180 * (gaeshi(k1) + gaeshi(k2)), hane = 0.75F * Mth.sin(k * Mth.PI);
            float tubure = 1 - 0.16F * Mth.sin(CoreCurve.clamp((a - MAKURA - 2) / 8F) * Mth.PI * 2) * (float) Math.exp(-(a - MAKURA) * 0.12F);
            if (kie < 1) {
                d.at(p.add(0, TAKA * 0.5 * deru - (1 - deru) * 1.0 + hane, 0)).litFrom(p.add(0, 4, 0).subtract(f.scale(2))).face(f).rotX(-mawari).scale(1, tubure, 1).move(0, -TAKA * 0.5, 0);
                makura.draw(d, OM, sm.erode(kie));
            }
            // 小僧: 枕の陰
            if (a < OWARI - 1) {
                Vec3 q = p.add(f.scale(1.0));
                d.at(q.add(0, 0.30, 0)).litFrom(q.add(0, 3, 0).subtract(f.scale(3))).face(f.scale(-1));
                kozou.draw(d, OK, sk);
            }
            // 影: 上へ落ちるほど地面の影は薄く、畳の影は濃く
            for (LivingEntity e : hito) if (!e.isRemoved()) {
                Vec3 z = e.getPosition(d.partial());
                float h = CoreCurve.clamp((float) ((z.y - at.y) / (ten - 1.8)));
                if (a > KAESU && a < OTIRU + 2) d.at(new Vec3(z.x, at.y + 0.03, z.z)).floor(kage.alpha(0.55F * (1 - 0.8F * h)), 0.55F + 0.8F * h, 0.55F + 0.8F * h);
                if (a > KAESU + 3 && a < MODOSU + 4) d.at(new Vec3(z.x, at.y + ten - 0.03, z.z)).rotX(180).floor(kage.alpha(0.6F * h * h), 1.5F - 0.8F * h, 1.5F - 0.8F * h);
            }
            tatami(d, a);
            // 上へ走る筋
            float s = CoreCurve.smooth((a - KAESU) / 3F) * (1 - CoreCurve.smooth((a - TENJO) / 4F));
            if (s > 0.02F) for (int i = 0; i < 22; i++) {
                float h1 = hash(i * 7 + 1), h2 = hash(i * 13 + 5), r = HIROSA * (0.45F + 0.75F * h1), an = i * 2.39996F, y0 = ((h2 + a * (0.055F + 0.05F * h1)) % 1) * (ten + 2) - 1.4F, y1 = y0 + 1.0F + 1.6F * h2;
                Vec3 b = at.add(Mth.cos(an) * r, 0, Mth.sin(an) * r);
                michi.clear();
                for (int q = 0; q <= 6; q++) michi.add(b.add(0, Mth.clamp(Mth.lerp(q / 6F, y0, y1), 0.05F, ten - 0.1F), 0), 0.060F * Mth.sin(Mth.PI * q / 6F) + 0.004F);
                d.ribbon(nagare.alpha(0.55F * s), michi);
            }
        }

        private static float hash(int n) {
            float x = Mth.sin(n * 12.9898F) * 43758.547F;
            return x - Mth.floor(x);
        }

        /** 返る勢い: ためて、最後に「ぱたん」と落ちる */
        private static float gaeshi(float k) {
            return k <= 0 ? 0 : k >= 1 ? 1 : k * k * (1.6F - 0.6F * k);
        }

        /** 空に敷かれる畳。奥から順にぱたぱたと敷かれ、最後は蓋のように開いて消える */
        private void tatami(FxDraw d, float a) {
            for (int i = 0; i < 3; i++) {
                float k = CoreCurve.clamp((a - KAESU + 3 - 1.6F * i) / 4F), h = CoreCurve.smooth((a - MODOSU - 0.8F * i) / 7F);
                if (k <= 0 || h >= 1) continue;
                float ang = -100 * (1 - gaeshi(k)) + 5 * Mth.sin((a - KAESU - 1.6F * i) * 1.1F) * (float) Math.exp(-Math.max(0, a - KAESU - 1.6F * i) * 0.35F) * (k >= 1 ? 1 : 0) - 112 * h * h;
                float yure = a >= TENJO && a < MODOSU ? 0.14F * Mth.sin((a - TENJO) * 1.2F) * (float) Math.exp(-(a - TENJO) * 0.4F) : 0;
                d.at(at.add(w.scale((i - 1) * OT)).add(f.scale(OT)).add(0, ten + 2.55 / 16 * OT + yure, 0)).litFrom(at.add(0, ten - 5, 0).subtract(f.scale(3))).face(f).rotX(180 + ang);
                ita[i].draw(d, OT, st.erode(Math.max(0.55F * (1 - k), h)));
            }
        }
    }
}
