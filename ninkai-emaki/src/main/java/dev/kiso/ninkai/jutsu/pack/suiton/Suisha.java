package dev.kiso.ninkai.jutsu.pack.suiton;

import dev.kiso.ninkai.combat.Boss;
import dev.kiso.ninkai.combat.Hit;
import dev.kiso.ninkai.combat.effect.NkEffects;
import dev.kiso.ninkai.combat.entity.JutsuZone;
import dev.kiso.ninkai.jutsu.Jutsu;
import dev.kiso.ninkai.jutsu.JutsuContext;
import dev.kiso.ninkai.mobility.Mobility;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * 水遁・大水車: 水の水車が軋みながら転がり、敵を桶にすくって頂上まで運び、向こう側へ落とす。落ちた先へまた転がってくる。
 * 水辺では大きくなり、二輪が並ぶ。
 */
public final class Suisha extends Jutsu {
    /** 半径 / 水辺での半径 / 組み上がるまで / 転がる長さ / 「ギィ…ゴトン」の一拍 / 桶の数 */
    public static final float R = 3F, BIG = 3.8F;
    public static final int RISE = 13, ROLL = 150, BEAT = 15, OKE = 12;
    private static final double SPEED = 0.155;
    /** 桶の芯の半径（輪の半径を1として）、軸から車までの横幅の半分 */
    public static final float RIM = 0.80F, HALF = 0.40F;

    public Suisha(Properties p) {
        super(p);
    }

    /** 回った角度（度）。じわりと軋んでから、ゴトンと落ちる。演出と桶の当たりの両方が使う */
    public static float turn(float age) {
        float t = Mth.clamp(age - RISE, 0, ROLL) / BEAT;
        return 90 * (t - 0.66F * Mth.sin(t * Mth.TWO_PI) / Mth.TWO_PI);
    }

    /** 車輪どうしの間隔の半分（二輪の時だけ）、輪の半径 */
    public static float lane(float big) {
        return big > 0 ? BIG * HALF + 0.35F : 0;
    }

    public static float radius(float big) {
        return big > 0 ? BIG : R;
    }

    /** 桶の場所。psi は真下を0として、後ろへ昇っていく向きの角度 */
    public static Vec3 bucket(Vec3 foot, Vec3 fwd, float r, float psi) {
        float a = psi * Mth.DEG_TO_RAD;
        return foot.add(fwd.scale(-Mth.sin(a) * r * RIM)).add(0, r - Mth.cos(a) * r * RIM, 0);
    }

    private record Rider(LivingEntity who, int bucket, double side, int since) {}

    private static final class Wheel {
        final List<Rider> riders = new ArrayList<>();
        final Map<LivingEntity, Integer> falling = new HashMap<>();
        final Map<LivingEntity, Integer> rest = new HashMap<>();
        Vec3 last;
        int stuck;
    }

    @Override
    public void execute(JutsuContext ctx) {
        LivingEntity prey = ctx.target(24, 14F);
        Vec3 me = ctx.caster.position(), to = prey == null ? me.add(ctx.forward().scale(10)) : prey.position(), way = to.subtract(me).multiply(1, 0, 1);
        Vec3 fwd = way.lengthSqr() < 0.01 ? ctx.forward() : way.normalize();
        boolean big = nearWater(ctx, me.add(fwd.scale(3)));
        float r = radius(big ? 1 : 0);
        double far = Math.max(r * 0.55 + 1.2, Math.min(r + 1.6, way.length() - r * 0.6));
        Vec3 at = ctx.groundOr(me.add(fwd.scale(far)).add(0, 1, 0), 1, 4);
        Wheel w = new Wheel();
        w.last = at;
        ctx.sound("suiton.suisha.deru", 1.6F, big ? 0.86F : 1F);
        JutsuZone.make(ctx, "suiton/suisha/wa").cylinder(r + 0.4F, r * 2).life(RISE + ROLL).fade(26).param(big ? 1 : 0).followGround().move(fwd.scale(0.004)).onTick(z -> roll(ctx, z, w, fwd, r)).onEnd(z -> crumble(ctx, z, w)).place(at);
    }

    private static boolean nearWater(JutsuContext ctx, Vec3 at) {
        BlockPos p = BlockPos.containing(at);
        for (BlockPos q : BlockPos.betweenClosed(p.offset(-6, -3, -6), p.offset(6, 1, 6))) if (ctx.level.getFluidState(q).is(FluidTags.WATER)) return true;
        return false;
    }

    private static void roll(JutsuContext ctx, JutsuZone z, Wheel w, Vec3 fwd, float r) {
        if (z.ending()) return;
        int age = z.age() - RISE;
        Vec3 at = z.position();
        falls(ctx, w);
        if (age < 0) return;
        float f = age % BEAT / (float) BEAT;
        if (age % 5 == 0) z.setVelocity(fwd.scale(SPEED * (1 - 0.66 * Mth.cos((f + 0.16F) * Mth.TWO_PI))));
        if (age % BEAT == 0 && age < ROLL - 4) ctx.soundAt(at.add(0, r, 0), "suiton.suisha.mawaru", 1.5F, (r > R ? 0.88F : 1F) + ctx.random.nextFloat() * 0.04F);
        // 登れない壁に当たったら、そこで崩れる
        if (age % 6 == 5) {
            w.stuck = at.subtract(w.last).dot(fwd) < 0.12 ? w.stuck + 1 : 0;
            w.last = at;
            if (w.stuck >= 2) {
                crumble(ctx, z, w);
                z.finish();
                return;
            }
        }
        float turn = turn(z.age());
        double lane = lane(r > R ? 1 : 0), wide = r * HALF + 0.25;
        Vec3 side = new Vec3(fwd.z, 0, -fwd.x);
        for (LivingEntity t : ctx.enemies(new AABB(at, at).inflate(1).getCenter().add(0, 0.8, 0), r + lane + wide)) {
            if (w.riders.stream().anyMatch(q -> q.who == t) || w.falling.containsKey(t) || w.rest.getOrDefault(t, -99) > z.age()) continue;
            Vec3 d = t.position().subtract(at);
            double along = d.dot(fwd), across = d.dot(side), off = Math.abs(across) - lane;
            if (Math.abs(off) > wide && Math.abs(across) > lane || along > r * 0.62 || along < -r * 0.5 || d.y > 1.6 || d.y < -1.2) continue;
            float want = (float) -Math.asin(along / r) * Mth.RAD_TO_DEG;
            if (Boss.is(t)) {
                if (Hit.of(ctx).share(0.24F).from(at.subtract(fwd)).knockback(0.3).effect(NkEffects.WET, 120).every("suisha", 24).apply(t).landed()) scoopFx(ctx, t, fwd);
                continue;
            }
            for (int i = 0; i < OKE; i++) {
                float gap = Mth.wrapDegrees(turn + i * 360F / OKE - want);
                if (Math.abs(gap) > 13) continue;
                w.riders.add(new Rider(t, i, lane == 0 ? Mth.clamp(across, -wide * 0.5, wide * 0.5) : Math.copySign(lane, across), z.age()));
                Hit.of(ctx).share(0.14F).from(at.subtract(fwd)).knockback(0).effect(NkEffects.WET, 160).hitstun(8).unblockable().noCombo().apply(t);
                scoopFx(ctx, t, fwd);
                break;
            }
        }
        for (Iterator<Rider> it = w.riders.iterator(); it.hasNext(); ) {
            Rider q = it.next();
            LivingEntity t = q.who;
            if (!t.isAlive() || t.level() != z.level()) {
                it.remove();
                continue;
            }
            float psi = Mth.positiveModulo(turn + q.bucket * 360F / OKE + 90, 360) - 90;
            Vec3 want = bucket(at, fwd, r, psi).add(side.scale(q.side)).add(0, -t.getBbHeight() * 0.35, 0), gap = want.subtract(t.position());
            int on = z.age() - q.since;
            if (psi > 226 || on > 10 && gap.lengthSqr() > 9) {
                it.remove();
                Mobility.launch(t, psi > 226 ? fwd.scale(0.36).add(0, 0.10, 0) : t.getDeltaMovement().scale(0.4), 60);
                w.falling.put(t, 0);
                continue;
            }
            Vec3 v = gap.scale(on < 4 ? 0.34 : 0.62);
            t.setDeltaMovement(v.lengthSqr() > 1.1 ? v.normalize().scale(1.05) : v.add(0, 0.05, 0));
            t.hurtMarked = true;
            t.resetFallDistance();
        }
    }

    private static void scoopFx(JutsuContext ctx, LivingEntity t, Vec3 fwd) {
        ctx.fxOn(t, "sukuu").dir(fwd).range(56).send();
        ctx.soundAt(t.position(), "suiton.suisha.sukuu", 1.1F, 0.95F + ctx.random.nextFloat() * 0.1F);
    }

    /** 頂上の向こうへ放り出された相手が、地面に落ちるのを待つ */
    private static void falls(JutsuContext ctx, Wheel w) {
        for (Iterator<Map.Entry<LivingEntity, Integer>> it = w.falling.entrySet().iterator(); it.hasNext(); ) {
            var en = it.next();
            LivingEntity t = en.getKey();
            int n = en.getValue() + 1;
            en.setValue(n);
            if (!t.isAlive() || n > 46) {
                it.remove();
                continue;
            }
            if (n < 5 || !t.onGround() && !t.isInWater()) continue;
            it.remove();
            w.rest.put(t, 0);
            land(ctx, t);
        }
    }

    private static void land(JutsuContext ctx, LivingEntity t) {
        Vec3 p = t.position();
        ctx.fx("otosu", p).scale(0.8F + t.getBbWidth() * 0.5F).range(56).send();
        ctx.soundAt(p, "suiton.suisha.otosu", 1.2F, 0.95F + ctx.random.nextFloat() * 0.1F);
        Hit.of(ctx).share(0.26F).from(p.add(0, -0.5, 0)).knockback(0).effect(NkEffects.WET, 160).stagger(12).noCombo().apply(t);
    }

    /** 車が止まり、水に還って崩れる。乗っていた者は、そのまま落ちる */
    private static void crumble(JutsuContext ctx, JutsuZone z, Wheel w) {
        for (Rider q : w.riders) {
            if (!q.who.isAlive()) continue;
            Mobility.launch(q.who, new Vec3(0, 0.05, 0), 60);
            w.falling.put(q.who, 0);
        }
        w.riders.clear();
        ctx.soundAt(z.position().add(0, 1, 0), "suiton.suisha.kuzure", 1.6F, 1F);
        if (!w.falling.isEmpty()) ctx.detached(1, 1, 46, i -> falls(ctx, w));
    }
}
