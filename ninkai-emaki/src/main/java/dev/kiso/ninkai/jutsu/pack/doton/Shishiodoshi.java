package dev.kiso.ninkai.jutsu.pack.doton;

import dev.kiso.ninkai.combat.Hit;
import dev.kiso.ninkai.combat.Targets;
import dev.kiso.ninkai.combat.entity.JutsuZone;
import dev.kiso.ninkai.combat.terrain.Terrain;
import dev.kiso.ninkai.jutsu.Jutsu;
import dev.kiso.ninkai.jutsu.JutsuContext;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

/**
 * 土遁・大鹿威し: 敵の足もとに苔むした庭石、その上に長さ7の青竹。水が溜まるのを待つ静けさのあと、
 * 竹は傾き、こぼし、跳ね返って敵を石ごと打つ。「コーン」の音の波が、まわりの全員を一瞬だけ止める。
 */
public final class Shishiodoshi extends Jutsu {
    /** せり上がる / 傾きはじめる / 水がこぼれる / 跳ね返る / 打つ / 土へ帰る / 終わり */
    public static final int DERU = 9, KATAMUKU = 36, KOBORU = 43, MODORU = 52, UTU = 57, KAERU = 92, OWARI = 108;
    /** 支点の高さと、支点から石の真ん中まで */
    public static final float TAKA = 2.4F, ISI = 2.75F;
    /** 音の波の届く遠さと、1tick に進む速さ */
    public static final float HIBIKI = 12, HAYASA = 1.7F;
    /** 口を下げきった角度と、尻が石に乗る角度（度。正で口が下がる） */
    private static final float SAGE = 25, NORU = -25.5F;

    public Shishiodoshi(Properties p) {
        super(p);
    }

    /** 竹の傾き。溜まるほど口がわずかに沈み、こらえきれずに傾いて、空になって一息に返る。見た目も当たりもこれで決まる */
    public static float katamuki(float t) {
        if (t < KATAMUKU) {
            float k = Mth.clamp((t - DERU) / (KATAMUKU - DERU), 0, 1);
            return 1.5F + 5 * k * k + (t < DERU + 10 ? 5 * (float) Math.exp(-Math.max(0, t - DERU) * 0.35F) * Mth.sin(t * 1.1F) : 0) + 0.7F * k * Mth.sin(t * 0.9F);
        }
        if (t < KOBORU) {
            float k = (t - KATAMUKU) / (KOBORU - KATAMUKU);
            return Mth.lerp(k * k * k, 6.5F, SAGE);
        }
        if (t < MODORU) return SAGE + 4 * (float) Math.exp(-(t - KOBORU) * 0.5F) * Mth.sin((t - KOBORU) * 1.4F) - 3 * (t - KOBORU) / (MODORU - KOBORU);
        if (t < UTU) {
            float k = (t - MODORU) / (UTU - MODORU);
            return Mth.lerp(k * k, SAGE - 3, NORU);
        }
        // 石の上で、二度はずんで静まる
        float a = t - UTU;
        if (a < 9) return NORU + 13 * 4 * (a / 9) * (1 - a / 9);
        if (a < 15) return NORU + 4.5F * 4 * ((a - 9) / 6) * (1 - (a - 9) / 6);
        return NORU;
    }

    @Override
    public void execute(JutsuContext ctx) {
        LivingEntity prey = ctx.target(18, 14F);
        Vec3 at = ctx.groundOr(prey == null ? ctx.aimGround(14) : prey.position(), 1, 5), me = ctx.caster.position();
        float s = prey == null ? 1 : Mth.clamp(prey.getBbHeight() / 1.9F, 1, 1.6F);
        Vec3 way = at.subtract(me).multiply(1, 0, 1), f = way.lengthSqr() < 0.04 ? ctx.forward() : way.normalize(), r = new Vec3(-f.z, 0, f.x);
        // 術者から真横に見える向きで、足場の平らな方へ竹を伸ばす
        Vec3 muki = taira(ctx, at, r, s) <= taira(ctx, at, r.scale(-1), s) ? r : r.scale(-1), jiku = at.add(muki.scale(ISI * s));
        ctx.soundAt(at, "doton.shishiodoshi.deru", 1.6F, 1F);
        Terrain.by(ctx).clearPlants(jiku.add(muki.scale(0.6 * s)), 4.2 * s);
        JutsuZone.make(ctx, "doton/shishiodoshi/dai").cylinder(4.5F * s, 5 * s).param((float) Math.toDegrees(Math.atan2(muki.x, muki.z))).scale(s).life(OWARI).fade(4).place(new Vec3(jiku.x, at.y, jiku.z));
        ctx.detached(DERU, 1, 1, i -> ctx.soundAt(jiku, "doton.shishiodoshi.tamaru", 1.1F, 1F));
        ctx.detached(KATAMUKU, 1, 1, i -> ctx.soundAt(jiku, "doton.shishiodoshi.katamuku", 1.2F, 1F));
        ctx.detached(KOBORU, 1, 1, i -> ctx.soundAt(jiku.add(muki.scale(3 * s)), "doton.shishiodoshi.koboreru", 1.3F, 1F));
        ctx.detached(UTU, 1, 1, i -> utu(ctx, at, muki, s));
        Set<Integer> tomatta = new HashSet<>();
        ctx.detached(UTU + 1, 1, Mth.ceil(HIBIKI / HAYASA), i -> hibiku(ctx, at, (i + 1) * HAYASA, tomatta));
    }

    /** その向きの足場の荒れ具合。小さいほど平ら */
    private static double taira(JutsuContext ctx, Vec3 at, Vec3 m, float s) {
        double sum = 0;
        for (double d : new double[] {2.75, 4.6, 6.4, 7.6}) {
            Vec3 p = at.add(m.scale(d * s));
            double g = Targets.groundY(ctx.level, p.x, at.y + 0.6, p.z, 3, 4);
            sum += Double.isNaN(g) ? 5 : Math.abs(g - at.y);
        }
        return sum;
    }

    /** 竹の尻が、石ごと打つ */
    private static void utu(JutsuContext ctx, Vec3 at, Vec3 muki, float s) {
        ctx.soundAt(at, "doton.shishiodoshi.kon", 3.2F, 1F);
        ctx.fx("kon", at).dir(muki).scale(s).range(96).send();
        for (LivingEntity e : ctx.enemies(at.add(0, 1, 0), 3 * s)) {
            Vec3 d = e.position().subtract(at).multiply(1, 0, 1);
            double naga = d.dot(muki), yoko = Math.abs(d.x * muki.z - d.z * muki.x);
            if (yoko > 1.15 * s + e.getBbWidth() * 0.5 || naga < -1.6 * s || naga > 2.1 * s || e.getY() > at.y + 3 * s) continue;
            Hit.of(ctx).from(at.add(0, 2, 0)).dir(muki.scale(-1)).knockback(0.55).launch(0.34).heavy().hitstop(5).stagger(22).apply(e);
        }
    }

    /** 音の波。届いた所の者から、順に動きが止まる */
    private static void hibiku(JutsuContext ctx, Vec3 at, float r, Set<Integer> tomatta) {
        List<LivingEntity> l = ctx.enemies(at.add(0, 1, 0), r);
        for (LivingEntity e : l) {
            if (!tomatta.add(e.getId()) || e.hurtTime > 0 && e.position().distanceTo(at) < 2.6) continue;
            if (!Hit.of(ctx).share(0.10F).from(at).knockback(0).silent().noCombo().unblockable().hitstun(16).stagger(14).apply(e).landed()) continue;
            ctx.fxOn(e, "tomaru").range(56).send();
        }
    }
}
