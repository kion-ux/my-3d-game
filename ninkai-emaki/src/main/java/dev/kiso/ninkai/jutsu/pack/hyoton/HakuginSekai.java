package dev.kiso.ninkai.jutsu.pack.hyoton;

import dev.kiso.ninkai.combat.Hit;
import dev.kiso.ninkai.combat.Targets;
import dev.kiso.ninkai.combat.effect.NkEffects;
import dev.kiso.ninkai.combat.terrain.Terrain;
import dev.kiso.ninkai.fx.CutGuard;
import dev.kiso.ninkai.jutsu.Jutsu;
import dev.kiso.ninkai.jutsu.JutsuContext;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

/**
 * 氷遁・白銀世界: 柏手ひとつで音も熱も凍る。霜の輪が地を走り、触れた者は動きの途中で氷に閉じ込められる。
 * 背後に氷の五重塔が育ち、術者が背を向けて拍子木がひとつ鳴ると、白い世界がまるごと砕け落ちる。追撃（左クリック）で早く砕くこともできる。
 */
public final class HakuginSekai extends Jutsu {
    /** 柏手 / 霜の輪が1tickに進むブロック / 祈り・歩みの動きの始まり / 砕ける時。見た目（HakuginSekaiFx）と同じ数 */
    public static final int CLAP = 3, INORI = 25, AYUMI = 98, KUDAKE = 161;
    public static final double SPEED = 0.75, RADIUS = 24;

    public HakuginSekai(Properties p) {
        super(p);
    }

    /** この1回の世界 */
    private static final class Sekai {
        Vec3 at;
        boolean broken;
        final Set<LivingEntity> held = new LinkedHashSet<>();
    }

    @Override
    public FollowUp followUp() {
        return new FollowUp("jutsu.ninkai.hyoton.hakugin_sekai.follow", 62, KUDAKE - 70, HakuginSekai::kudaku);
    }

    @Override
    public void execute(JutsuContext ctx) {
        Sekai w = ctx.data(Sekai.class, Sekai::new);
        Vec3 at = w.at = ctx.groundOr(ctx.caster.position().add(0, 0.3, 0), 1, 6), f = ctx.forward();
        LivingEntity foe = ctx.target(RADIUS, 40F);
        Vec3 to = foe == null ? ctx.groundOr(at.add(f.scale(12)).add(0, 1, 0), 3, 8) : foe.position();
        CutGuard.offer(ctx, KUDAKE + 62);
        ctx.fxOn("call").dir(f).target(to).range(192).send();
        ctx.later(INORI, () -> ctx.anim("hakugin_inori"));
        ctx.later(AYUMI - 2, () -> {
            if (!w.broken) ctx.anim("hakugin_ayumi");
        });
        // 霜の羽が通った少し後から、地面が雪と氷に変わる
        int stay = KUDAKE + 150;
        Terrain.by(ctx).delay(CLAP + 15).spreadSpeed(SPEED).lasting(stay).debris(0, 0).surface(at, RADIUS - 2, Terrain.SNOW);
        for (int i = 0; i < 7; i++) {
            double a = i * 2.4 + ctx.random.nextDouble(), r = 5 + ctx.random.nextDouble() * 14;
            Vec3 pool = ctx.ground(at.add(Math.cos(a) * r, 1, Math.sin(a) * r), 4, 8);
            if (pool != null) Terrain.by(ctx).delay(CLAP + 19 + (int) (r / SPEED)).lasting(stay).debris(0, 0).surface(pool, 1.6 + ctx.random.nextDouble() * 1.8, (s, q) -> (q.nextInt(4) == 0 ? Blocks.BLUE_ICE : Blocks.PACKED_ICE).defaultBlockState());
        }
        // 輪が触れた者から凍る。あとから踏み込んだ者も、砕けるまでは凍りつく
        ctx.every(KUDAKE - 2, i -> {
            if (w.broken || i < CLAP) return;
            double r = Math.min(RADIUS, (i - CLAP) * SPEED + 1);
            if (r >= RADIUS && i % 5 != 0) return;
            for (LivingEntity t : ctx.enemies(at.add(0, 1, 0), r + 1)) {
                if (Math.abs(t.getY() - at.y) > 14 || !w.held.add(t)) continue;
                Hit.of(ctx).share(0.14F).from(at).hitstop(0).knockback(0).silent().effect(NkEffects.FROZEN, KUDAKE - i + 6).apply(t);
                ctx.fxOn(t, "toraware").params(KUDAKE - i).range(96).send();
                ctx.soundAt(Targets.center(t), "hyoton.hakugin_sekai.toraware", 1.6F, 0.92F + ctx.random.nextFloat() * 0.16F);
            }
        });
        ctx.later(KUDAKE, () -> kudaku(ctx));
    }

    /** 世界が砕ける。凍っていた者には、溜め込んだ寒さがいちどに返る */
    private static void kudaku(JutsuContext ctx) {
        Sekai w = ctx.data(Sekai.class, Sekai::new);
        if (w.broken || w.at == null) return;
        w.broken = true;
        ctx.closeFollowUp();
        ctx.fxOn("kudake").range(192).send();
        ctx.soundAt(w.at, "hyoton.hakugin_sekai.kudake", 5F, 1F);
        List<LivingEntity> all = new ArrayList<>(w.held);
        for (LivingEntity t : ctx.enemies(w.at.add(0, 1, 0), RADIUS)) if (!w.held.contains(t)) all.add(t);
        for (LivingEntity t : all) {
            if (!t.isAlive() || t.level() != ctx.level || t.position().distanceTo(w.at) > RADIUS + 12) continue;
            t.removeEffect(NkEffects.FROZEN);
            Hit.of(ctx).share(w.held.contains(t) ? 0.95F : 0.45F).from(w.at).knockback(0.5).push(new Vec3(0, -0.4, 0)).heavy().effect(NkEffects.STAGGER, 30).effect(NkEffects.CHILL, 120).apply(t);
        }
    }
}
