package dev.kiso.ninkai.jutsu.pack.hyoton;

import dev.kiso.ninkai.combat.Boss;
import dev.kiso.ninkai.combat.Hit;
import dev.kiso.ninkai.combat.Targets;
import dev.kiso.ninkai.combat.effect.NkEffects;
import dev.kiso.ninkai.combat.terrain.Terrain;
import dev.kiso.ninkai.fx.CutGuard;
import dev.kiso.ninkai.jutsu.Jutsu;
import dev.kiso.ninkai.jutsu.JutsuContext;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/**
 * 氷遁・氷瀑: 足元から海が噴き、左・右・左と波が立っては、立った形のまま凍る。最後の大波は敵の背後から返して、
 * 呑んだまま持ち上げ、術者の頭上まで軒のように張り出した氷の瀑布になる。呑まれた者は氷の中に浮いたまま動けず、やがて瀑布ごと崩れ落ちる。
 */
public final class Hyoubaku extends Jutsu {
    /** 三つの小波の 距離の割合・立ち始め・高さの割合。見た目（HyoubakuFx）と同じ数 */
    public static final float[] FAR = {0.28F, 0.48F, 0.68F}, HIGH = {0.27F, 0.34F, 0.42F};
    public static final int[] START = {1, 6, 11};
    /** 大波の 立ち始め・凍りきる時・崩れる時 / 高さ / 幅 */
    public static final int BIG = 17, KOORU = 31, KUZURE = 62;
    public static final float HEIGHT = 11.5F, WIDTH = 17F;

    public Hyoubaku(Properties p) {
        super(p);
    }

    /** 呑まれた者と、氷の中での居場所 */
    private static final class Taki {
        final Map<LivingEntity, Vec3> held = new HashMap<>();
        final Set<Integer> hit = new HashSet<>();
    }

    /** 小波 i の足元。左右へ振り分け、真ん中の道はあけておく */
    public static Vec3 wave(Vec3 from, Vec3 f, double reach, int i, float size) {
        double side = (i % 2 == 0 ? -1 : 1) * (2.2 + 0.80 * HEIGHT * HIGH[i] * size);
        return from.add(f.scale(reach * FAR[i])).add(-f.z * side, 0, f.x * side);
    }

    @Override
    public void execute(JutsuContext ctx) {
        Taki w = ctx.data(Taki.class, Taki::new);
        Vec3 f = ctx.forward(), from = ctx.groundOr(ctx.caster.position().add(0, 0.4, 0), 1, 6);
        LivingEntity foe = ctx.target(24, 26F);
        double reach = foe == null ? 14 : Mth.clamp(foe.position().subtract(from).dot(f), 11, 24);
        Vec3 flat = foe == null ? f : foe.position().subtract(from).multiply(1, 0, 1).normalize(), dir = foe == null || flat.dot(f) < 0.5 ? f : flat;
        Vec3 big = ctx.groundOr(from.add(dir.scale(reach)).add(0, 1.5, 0), 3, 8);
        Vec3 a = big.add(0, 1.2, 0);
        HitResult roof = ctx.level.clip(new ClipContext(a, a.add(0, HEIGHT + 3, 0), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, ctx.caster));
        float size = roof.getType() == HitResult.Type.MISS ? 1 : (float) Mth.clamp((roof.getLocation().y - big.y - 0.6) / HEIGHT, 0.3, 1);
        CutGuard.offer(ctx, KUZURE + 26);
        ctx.later(1, () -> ctx.anim("hyoubaku_uneri"));
        ctx.fxOn("call").dir(dir).target(big).params(size).range(160).send();
        // 小波は当たりも軽い。足を取られて凍りつく
        for (int i = 0; i < 3; i++) {
            int k = i;
            Vec3 at = ctx.groundOr(wave(from, dir, reach, i, size).add(0, 1.5, 0), 3, 8);
            float h = HEIGHT * HIGH[i] * size;
            ctx.later(START[i] + 5, () -> {
                ctx.soundAt(at, "hyoton.hyoubaku.nami", 1.8F, 1.18F - 0.09F * k);
                for (LivingEntity t : ctx.enemies(at.add(0, 1, 0), 2 + h * 0.5)) if (w.hit.add(t.getId())) Hit.of(ctx).share(0.16F).dir(dir).knockback(0.3).launch(0.25).effect(NkEffects.FROZEN, 40).apply(t);
            });
            ctx.later(START[i] + 9, () -> Terrain.by(ctx).lasting(260).debris(0, 0).surface(at, 1.6 + h * 0.35, (s, r) -> (r.nextInt(3) == 0 ? Blocks.BLUE_ICE : Blocks.PACKED_ICE).defaultBlockState()));
        }
        Terrain.by(ctx).delay(2).spreadSpeed(1.2).lasting(260).debris(0, 0).surface(from.add(dir.scale(reach * 0.5)), reach * 0.52, (s, r) -> r.nextInt(3) == 0 ? null : (r.nextInt(5) == 0 ? Blocks.PACKED_ICE : Blocks.SNOW_BLOCK).defaultBlockState());
        // 大波: 下から掬い上げ、氷の中へ吊るす
        ctx.later(BIG + 3, () -> {
            ctx.soundAt(big, "hyoton.hyoubaku.oonami", 3.2F, 1F);
            Vec3 side = new Vec3(-dir.z, 0, dir.x);
            for (LivingEntity t : ctx.enemies(big.add(0, 1.5, 0), WIDTH * 0.5F * size + 1)) {
                Vec3 d = t.position().subtract(big);
                double along = d.dot(dir), wide = d.dot(side);
                if (along > 4.6 * size + 1 || along < -7.5 * size || Math.abs(wide) > WIDTH * 0.46 * size + 1) continue;
                Hit.of(ctx).share(0.2F).dir(dir).knockback(0).effect(NkEffects.FROZEN, KUZURE - BIG + 2).effect(NkEffects.WET, 100).apply(t);
                if (!t.isAlive()) continue;
                // 壁の厚みの真ん中。高さは少しずつ違える
                double up = Boss.is(t) ? 0.4 : (2.3 + 2.6 * ctx.random.nextDouble()) * size;
                w.held.put(t, big.add(side.scale(Mth.clamp(wide, -WIDTH * 0.34 * size, WIDTH * 0.34 * size))).add(dir.scale(1.1 * size)).add(0, up, 0));
            }
        });
        ctx.later(KOORU, () -> {
            ctx.soundAt(big, "hyoton.hyoubaku.kooru", 3.2F, 1F);
            Terrain.by(ctx).lasting(KUZURE - KOORU + 200).debris(0, 0).surface(big, 7.5 * size, (s, r) -> (r.nextInt(3) == 0 ? Blocks.BLUE_ICE : Blocks.PACKED_ICE).defaultBlockState());
        });
        ctx.every(KUZURE, i -> {
            for (Map.Entry<LivingEntity, Vec3> e : w.held.entrySet()) {
                LivingEntity t = e.getKey();
                if (!t.isAlive() || t.level() != ctx.level || t.position().distanceTo(e.getValue()) > 14) continue;
                Vec3 d = e.getValue().subtract(t.position());
                double pull = i < KOORU ? 0.24 : 0.5;
                t.setDeltaMovement(d.scale(pull).add(0, t.isNoGravity() || Boss.is(t) ? 0 : 0.04, 0));
                t.hurtMarked = true;
                t.resetFallDistance();
            }
        });
        ctx.later(KUZURE - 12, () -> ctx.soundAt(big, "hyoton.hyoubaku.hibi", 3F, 1F));
        ctx.later(KUZURE, () -> {
            ctx.soundAt(big, "hyoton.hyoubaku.kuzure", 4F, 1F);
            Terrain.by(ctx).lasting(200).debris(26, 0.5F).surface(big.add(dir.scale(-3 * size)), 4 * size, (s, r) -> r.nextInt(3) == 0 ? null : Blocks.SNOW_BLOCK.defaultBlockState());
            Set<LivingEntity> all = new HashSet<>(w.held.keySet());
            all.addAll(ctx.enemies(big.add(dir.scale(-2 * size)).add(0, 1.5, 0), 7.5 * size));
            for (LivingEntity t : all) {
                if (!t.isAlive() || t.level() != ctx.level) continue;
                t.removeEffect(NkEffects.FROZEN);
                Hit.of(ctx).share(w.held.containsKey(t) ? 0.72F : 0.45F).from(Targets.center(t).add(0, 2, 0).subtract(dir)).knockback(0.4).push(new Vec3(0, -0.5, 0)).heavy().effect(NkEffects.CHILL, 140).effect(NkEffects.STAGGER, 24).apply(t);
            }
        });
    }
}
