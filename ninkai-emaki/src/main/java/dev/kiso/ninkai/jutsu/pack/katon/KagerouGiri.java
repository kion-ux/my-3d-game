package dev.kiso.ninkai.jutsu.pack.katon;

import dev.kiso.ninkai.combat.Hit;
import dev.kiso.ninkai.combat.Targets;
import dev.kiso.ninkai.jutsu.Jutsu;
import dev.kiso.ninkai.jutsu.JutsuContext;
import dev.kiso.ninkai.mobility.Mobility;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/**
 * 火遁・陽炎斬り: 輪郭が揺らぎ、次には相手の向こう側に立っている。半秒、何も起きない。遅れて、空に残った線が灼け、世界がずれ、火を噴く。
 * 線は斬られた相手に付いて動くので、気づいて逃げても遅い。道筋にいた者もみな斬れている。相手がいなければ前へ抜け、線はその場に残って燃える。
 */
public final class KagerouGiri extends Jutsu {
    /** 抜ける / 線が灼け始める / 世界がずれる / 火を噴く / 指の火を払う。体（jutsu_kagerou_giri）と見た目も同じ数 */
    public static final int NUKE = 4, YAKE = 15, ZURE = 19, MOE = 23, HARAU = 36;
    private static final double REACH = 13;

    public KagerouGiri(Properties p) {
        super(p);
    }

    @Override
    public void execute(JutsuContext ctx) {
        LivingEntity me = ctx.caster, aim = ctx.target(REACH, 20);
        ctx.fxOn("yuragi").dir(ctx.forward()).range(64).send();
        ctx.sound("katon.kagerou_giri.yuragi", 1F, 1F);
        Mobility.root(me, NUKE + 1);
        ctx.later(NUKE, () -> nukeru(ctx, aim));
    }

    private static void nukeru(JutsuContext ctx, LivingEntity aim) {
        LivingEntity me = ctx.caster;
        Vec3 from = me.position(), d = aim == null ? ctx.forward() : aim.position().subtract(from).multiply(1, 0, 1);
        d = d.lengthSqr() < 0.04 ? ctx.forward() : d.normalize();
        Vec3 to = aim != null && aim.isAlive() && aim.distanceToSqr(me) < (REACH + 5) * (REACH + 5) ? behind(ctx, aim, d) : null;
        if (to == null) to = ahead(ctx, from, d);
        Mobility.iframes(me, 9);
        Vec3 f = d, end = to;
        ctx.fxOn("nuke").pos(from).target(end).dir(f).range(96).send();
        ctx.soundAt(end, "katon.kagerou_giri.nuke", 1.1F, 1F);
        List<LivingEntity> cut = new ArrayList<>();
        for (LivingEntity e : Targets.capsule(me, ctx.level, from.add(0, 1, 0), end.add(0, 1, 0), 1.5)) if (cut.size() < 5) cut.add(e);
        if (aim != null && aim.isAlive() && !cut.contains(aim) && aim.distanceToSqr(end) < 25) cut.add(0, aim);
        // 線は一人に一本。向きは互い違い
        for (int i = 0; i < cut.size(); i++) ctx.fxOn(cut.get(i), "sen").dir(f).params(YAKE - NUKE, i, cut.get(i) == aim || cut.size() == 1 ? 1 : 0).range(96).send();
        Vec3 mid = from.lerp(end, 0.55).add(0, 1.1, 0);
        if (cut.isEmpty()) ctx.fx("sen", mid).dir(f).params(YAKE - NUKE, 0, 1).range(96).send();
        ctx.later(YAKE - NUKE, () -> ctx.soundAt(cut.isEmpty() ? mid : Targets.center(cut.get(0)), "katon.kagerou_giri.yaku", 1.7F, 1F));
        ctx.later(ZURE - NUKE, () -> ctx.soundAt(cut.isEmpty() ? mid : Targets.center(cut.get(0)), "katon.kagerou_giri.zure", 1.7F, 1F));
        ctx.later(MOE - NUKE, () -> {
            ctx.soundAt(cut.isEmpty() ? mid : Targets.center(cut.get(0)), "katon.kagerou_giri.moeru", 2F, 1F);
            Vec3 r = new Vec3(-f.z, 0, f.x);
            List<LivingEntity> all = new ArrayList<>(cut);
            // 残った線に、いま触れている者も燃える
            if (cut.isEmpty()) all.addAll(Targets.capsule(me, ctx.level, mid.subtract(r.scale(2.6)), mid.add(r.scale(2.6)), 0.9));
            for (LivingEntity e : all) {
                if (e.isAlive()) Hit.of(ctx).share(1.0F).from(e.position().subtract(f)).dir(f).knockback(0.35).launch(0.30).fire(100).slash().stagger(12).plain().apply(e);
            }
        });
        ctx.later(HARAU - NUKE, () -> ctx.sound("katon.kagerou_giri.harau", 0.9F, 1F));
    }

    private static Vec3 behind(JutsuContext ctx, LivingEntity t, Vec3 d) {
        Vec3 side = new Vec3(-d.z, 0, d.x);
        double w = t.getBbWidth() * 0.5 + 0.5;
        for (double[] q : new double[][] {{w + 2.0, 0}, {w + 1.4, 0.5}, {w + 1.4, -0.5}, {w + 0.8, 0.9}, {w + 0.8, -0.9}, {0.3, w + 0.6}, {0.3, -w - 0.6}}) {
            Vec3 p = t.position().add(d.scale(q[0])).add(side.scale(q[1])), g = ctx.ground(p, 1.3, 3);
            if (step(ctx, g == null ? p : g, d)) return g == null ? p : g;
        }
        return null;
    }

    private static Vec3 ahead(JutsuContext ctx, Vec3 from, Vec3 d) {
        for (double far = 7.5; far >= 1.5; far -= 1) {
            Vec3 p = from.add(d.scale(far)), g = ctx.ground(p, 1.3, 2.5);
            if (g != null) p = g;
            if (ctx.level.clip(new ClipContext(ctx.eye(), p.add(0, 1, 0), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, ctx.caster)).getType() != HitResult.Type.MISS) continue;
            if (step(ctx, p, d)) return p;
        }
        return from;
    }

    /** 抜けた先でも、背を向けたまま（来た向きのまま）立つ */
    private static boolean step(JutsuContext ctx, Vec3 to, Vec3 dir) {
        return Mobility.blink(ctx.caster, to, (float) (Mth.atan2(dir.z, dir.x) * Mth.RAD_TO_DEG) - 90F, 0, 2);
    }
}
