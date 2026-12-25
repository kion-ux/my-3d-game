package dev.kiso.ninkai.jutsu.pack.suiton;

import dev.kiso.ninkai.combat.Boss;
import dev.kiso.ninkai.combat.Flood;
import dev.kiso.ninkai.combat.Hit;
import dev.kiso.ninkai.combat.effect.NkEffects;
import dev.kiso.ninkai.combat.entity.JutsuWave;
import dev.kiso.ninkai.combat.entity.JutsuZone;
import dev.kiso.ninkai.combat.terrain.Terrain;
import dev.kiso.ninkai.fx.CutGuard;
import dev.kiso.ninkai.jutsu.Jutsu;
import dev.kiso.ninkai.jutsu.JutsuContext;
import dev.kiso.ninkai.mixin.input.ServerFlyingAccess;
import dev.kiso.ninkai.mobility.Mobility;
import java.util.HashSet;
import java.util.Set;
import javax.annotation.Nullable;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/**
 * 水遁・大海嘯: 口から吐いた海が足元で膨れ、高さ7の巻き波になって地形に沿って前へ26ブロック押し寄せる。吐き続ける間、二の波が追いかける。
 * 波は敵を乗せて運び、行き着いた所（壁があればその前）で砕ける。通った跡は20秒の間、深さ1の海に沈み、術者だけがその水面を走れる。
 * 使いどころ: 群れを押し流して離し、水の上を駆けて追う。雷遁を落とせば海の全域に走る。
 */
public final class Daikaishou extends Jutsu {
    /** 波の速さ・高さ・走る距離 */
    public static final float SPEED = 0.64F, HEIGHT = 7.4F, LENGTH = 26F, WIDTH = 9F, SPREAD = 0.24F;
    /** 海の深さと、一の波・二の波が立つ tick。波は術者の START 先から走り出す */
    public static final float DEPTH = 0.95F, START = 2.6F;
    public static final int RISE = 8, SECOND = 31, STAY = 400;

    public Daikaishou(Properties p) {
        super(p);
    }

    private static final class Tide {
        Vec3 from = Vec3.ZERO, fwd = Vec3.ZERO;
        float high;
        @Nullable JutsuZone sea, breath;
        @Nullable JutsuWave first;
        double reach;
        int released = -1, rows;
        final Set<Integer> crushed = new HashSet<>();
    }

    /** 術者から d ブロック先での、海の半分の幅。演出と判定の両方が使う */
    public static float half(double d) {
        return (float) (WIDTH * 0.5 + Math.max(0, d - START) * SPREAD) * 0.96F * Mth.clamp((float) (d + 4.5) / 5F, 0.2F, 1);
    }

    @Override
    public void channelStart(JutsuContext ctx) {
        Tide t = ctx.data(Tide.class, Tide::new);
        t.fwd = ctx.forward();
        t.from = ctx.groundOr(ctx.caster.position().add(0, 0.5, 0), 1, 6);
        Vec3 front = t.from.add(t.fwd.scale(START));
        // 天井の低い所では、波も低く詰まって走る
        t.high = Mth.clamp((float) Math.min(room(ctx, t.from), room(ctx, front.add(t.fwd.scale(3)))) - 0.4F, 2.4F, HEIGHT);
        if (t.high > 5) CutGuard.offer(ctx, 44);
        ctx.fxOn("call").dir(t.fwd).params(t.high, (float) Mth.atan2(-t.fwd.x, t.fwd.z)).range(130).send();
        t.breath = JutsuZone.make(ctx, "suiton/daikaishou/breath").cylinder(1, 2).life(200).fade(6).attach(ctx.caster).place();
        t.sea = JutsuZone.make(ctx, "suiton/daikaishou/sea").cylinder(1.5F, DEPTH).param((float) Mth.atan2(-t.fwd.x, t.fwd.z) * Mth.RAD_TO_DEG).life(STAY + 200).fade(50).onTick(z -> sea(ctx, t, z)).place(t.from);
        ctx.sound("suiton.daikaishou.cast", 1.6F, 1F);
        ctx.later(RISE, () -> {
            t.first = wave(ctx, t, "suiton/daikaishou/wave", t.high, 1F, 0.42F, 7.5F);
            ctx.fx("rise", front).dir(t.fwd).scale(t.high / HEIGHT).params(t.high).range(130).send();
            ctx.soundAt(front, "suiton.daikaishou.rise", 2.6F, 1F);
        });
    }

    private static double room(JutsuContext ctx, Vec3 p) {
        Vec3 a = p.add(0, 1.2, 0), b = p.add(0, HEIGHT + 2, 0);
        HitResult h = ctx.level.clip(new ClipContext(a, b, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, ctx.caster));
        return h.getType() == HitResult.Type.MISS ? 99 : h.getLocation().y - p.y;
    }

    private static JutsuWave wave(JutsuContext ctx, Tide t, String kind, float high, float quick, float share, float thick) {
        return JutsuWave.make(ctx, kind).width(WIDTH, SPREAD).height(high).speed(SPEED * quick).length(LENGTH).thickness(thick).climb(3).carry(0.86F).body(0.55F).sweepPlants().life(160).fade(12)
            .onTick(x -> run(ctx, t, x)).onEnd(x -> crash(ctx, t, x, high))
            .onRow((x, r) -> {
                if (x == t.first && t.rows++ % 5 == 1) spread(ctx, x);
            })
            .onHit((x, e) -> {
                x.hit().share(share).dir(t.fwd).knockback(1.1).launch(0.42).effect(NkEffects.WET, 200).effect(MobEffects.MOVEMENT_SLOWDOWN, 40, 1).heavy().apply(e);
                ctx.soundAt(e.position(), "suiton.daikaishou.hit", 1.6F, 1F);
            }).start(t.from.add(t.fwd.scale(START)), t.fwd);
    }

    private static void run(JutsuContext ctx, Tide t, JutsuWave w) {
        if (w.ending()) return;
        if (!ctx.caster.isAlive() || ctx.caster.level() != w.level()) {
            w.finish();
            return;
        }
        if (w == t.first) t.reach = Math.max(t.reach, START + w.front(1));
        // 吐くのをやめると、波はしばらく走ってから力尽きて崩れる
        if (w == t.first && t.released >= 0 && ++t.released > 9) {
            crash(ctx, t, w, w.height());
            w.finish();
        }
    }

    /** 波の通った所を、雷の伝わる水浸しにする（見た目は海が引き受ける） */
    private static void spread(JutsuContext ctx, JutsuWave w) {
        Vec3 at = w.ground(w.front(1), 0);
        if (Double.isNaN(at.y)) return;
        Flood.soak(ctx, at, half(START + w.front(1)) + 0.8F, DEPTH, STAY).setParam(-1);
    }

    /** 波が砕ける。溜めた水が一度に落ちて、前の列の敵をまとめて叩く */
    private static void crash(JutsuContext ctx, Tide t, JutsuWave w, float high) {
        Vec3 at = w.ground(w.front(1), 0);
        if (Double.isNaN(at.y)) at = w.position();
        float half = half(START + w.front(1));
        ctx.fx("break", at).dir(t.fwd).scale(high / HEIGHT).params(half, w.blocked() ? 1 : 0).range(130).send();
        ctx.soundAt(at, "suiton.daikaishou.break", high > 5 ? 3F : 2F, high > 5 ? 1F : 1.15F);
        Vec3 side = new Vec3(-t.fwd.z, 0, t.fwd.x);
        for (LivingEntity e : ctx.enemies(at.add(0, 1, 0), half + 5)) {
            Vec3 d = e.position().subtract(at);
            double along = d.dot(t.fwd);
            if (along < -7 || along > 5 || Math.abs(d.dot(side)) > half + 1 || d.y < -3 || d.y > high || !t.crushed.add(e.getId() * 2 + (w == t.first ? 0 : 1))) continue;
            Hit.of(ctx).share(w == t.first ? 0.38F : 0.14F).dir(t.fwd).knockback(0.9).launch(0.82).effect(NkEffects.WET, 240).heavy().apply(e);
        }
    }

    private static void sea(JutsuContext ctx, Tide t, JutsuZone z) {
        if (z.ending()) return;
        LivingEntity who = ctx.caster;
        if (!who.isAlive() || who.level() != z.level()) {
            z.finish();
            return;
        }
        int age = z.age();
        z.setRadius((float) Math.max(t.reach, Math.min(3.2, 1.2 + age * 0.3)));
        if (age > STAY + 40) {
            z.finish();
            return;
        }
        if (inside(t, z, who.position())) {
            // 術者は水面に立つ。浮いている間、サーバーに飛行と思われないようにする
            if (who instanceof ServerPlayer p) ((ServerFlyingAccess) p.connection).ninkai$aboveGroundTicks(0);
            Mobility.noFall(who, 20);
        }
        if (age % 5 == 0) for (LivingEntity e : ctx.enemies(t.from.add(t.fwd.scale(z.radius() * 0.5)), z.radius() * 0.5 + 9)) {
            if (inside(t, z, e.position()) && !Boss.is(e)) e.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 14, 1, false, false));
        }
    }

    private static boolean inside(Tide t, JutsuZone z, Vec3 p) {
        Vec3 d = p.subtract(t.from);
        double along = d.dot(t.fwd);
        return along > -4.5 && along < z.radius() + 0.5 && Math.abs(d.x * -t.fwd.z + d.z * t.fwd.x) < half(along) + 0.3 && Math.abs(d.y) < 7;
    }

    @Override
    public void channelTick(JutsuContext ctx) {
        Tide t = ctx.data(Tide.class);
        if (t != null && ctx.tick == SECOND && t.released < 0) {
            wave(ctx, t, "suiton/daikaishou/wave", Math.max(2, t.high * 0.62F), 1.12F, 0.20F, 5.5F);
            ctx.soundAt(t.from.add(t.fwd.scale(START)), "suiton.daikaishou.rise", 1.7F, 1.16F);
        }
    }

    @Override
    public void channelEnd(JutsuContext ctx) {
        Tide t = ctx.data(Tide.class);
        if (t == null) return;
        t.released = 0;
        if (t.breath != null) t.breath.finish();
        if (!ctx.aborted()) ctx.anim("daikaishou_shime");
    }
}
