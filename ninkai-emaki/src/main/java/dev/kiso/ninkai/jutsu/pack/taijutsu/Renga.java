package dev.kiso.ninkai.jutsu.pack.taijutsu;

import dev.kiso.ninkai.anim.NkAnim;
import dev.kiso.ninkai.combat.Hit;
import dev.kiso.ninkai.combat.HitStop;
import dev.kiso.ninkai.combat.Targets;
import dev.kiso.ninkai.combat.clash.Midare;
import dev.kiso.ninkai.combat.effect.NkEffects;
import dev.kiso.ninkai.jutsu.Jutsu;
import dev.kiso.ninkai.jutsu.JutsuContext;
import dev.kiso.ninkai.mobility.CameraCue;
import java.util.List;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/**
 * 体術・連牙: 左拳 → 右拳 → 肘 → 回し蹴り → 掌底。
 * 一打ごとに墨の牙が1本ずつ相手を囲み、掌底で顎が閉じる。飛ばした相手が壁に当たるともう一撃。
 */
public final class Renga extends Jutsu {
    private static final int[] AT = {2, 4, 7, 10, 14};
    private static final float[] SHARE = {0.13F, 0.13F, 0.17F, 0.25F, 0.42F};

    public Renga(Properties p) {
        super(p);
    }

    private static final class Rush {
        LivingEntity focus;
        Vec3 dir;
        int clock, blow;
    }

    @Override
    public void execute(JutsuContext ctx) {
        Rush r = ctx.data(Rush.class, Rush::new);
        r.focus = ctx.target(6.5, 40);
        r.dir = Karada.toward(ctx.caster, r.focus, ctx.forward());
        ctx.sound("taijutsu.breath", 0.8F, 1F);
        ctx.fxOn("rush").dir(r.dir).send();
        approach(ctx, r, 1.6);
        ctx.every(48, i -> tick(ctx, r));
    }

    private void tick(JutsuContext ctx, Rush r) {
        if (r.blow >= AT.length || Karada.still(ctx.caster)) return;
        // 強く弾かれたら、そこで連打は途切れる
        if (Midare.attackLocked(ctx.caster)) {
            r.blow = AT.length;
            NkAnim.stop(ctx.caster, "tai_renga");
            ctx.fxOn("break").send();
            return;
        }
        int t = r.clock++;
        // 打つ2tick前から弧が走る
        if (t == AT[r.blow] - 2) {
            if (r.focus == null || !r.focus.isAlive()) r.focus = ctx.target(5, 60);
            r.dir = Karada.toward(ctx.caster, r.focus, ctx.forward());
            Karada.face(ctx.caster, r.dir);
            if (r.blow > 0) approach(ctx, r, r.blow == 4 ? 1.1 : 0.7);
            ctx.fxOn("swing").dir(r.dir).params(r.blow).send();
        }
        // 当たる直前にもう一度詰める。前の一打で相手が離れていても、最後の掌底まで届く
        if (r.blow > 0 && t == AT[r.blow] - 1) approach(ctx, r, r.blow == 4 ? 1.3 : 0.9);
        if (t == AT[r.blow]) blow(ctx, r, r.blow++);
    }

    /** 拳の届く所まで踏み込む。相手がいなければ前へ出る */
    private static void approach(JutsuContext ctx, Rush r, double max) {
        double d = 0.75;
        if (r.focus != null && r.focus.isAlive()) {
            // 相手が流れていく分も見込む
            double drift = Karada.still(r.focus) ? 0 : Math.max(0, r.focus.getDeltaMovement().dot(r.dir)) * 2.5;
            // 掌底は腕を伸ばしきる間合い。近すぎると顎が見えない
            d = Karada.gap(ctx.caster, r.focus) - (r.blow == 4 ? 1.3 : 1.05) + drift;
        }
        Karada.slide(ctx, r.dir, d, max);
    }

    private void blow(JutsuContext ctx, Rush r, int n) {
        boolean kick = n == 3, palm = n == 4;
        List<LivingEntity> near = Karada.front(ctx.caster, r.dir, kick ? 3.0 : palm ? 3.3 : 2.7, kick ? 75 : 50, r.focus);
        LivingEntity main = near.isEmpty() ? null : near.getFirst();
        boolean landed = false;
        for (LivingEntity t : near) {
            Hit h = Hit.of(ctx).share(SHARE[n] * (t == main ? 1 : 0.6F)).from(ctx.caster.position()).dir(r.dir).style(kick || palm ? Hit.Style.HEAVY : Hit.Style.LIGHT).plain();
            if (palm) h.knockback(1.0).launch(0.36).hitstop(5).guardBreak(1.8F);
            else if (kick) h.knockback(0.20).launch(0.10).hitstop(3).hitstun(10).guardBreak(1.3F);
            else h.knockback(0.16).hitstop(2).hitstun(8);
            if (!h.apply(t).landed()) continue;
            landed = true;
            if (palm) flight(ctx, t, r.dir);
        }
        Vec3 at = main != null ? Targets.center(main).add(0, main.getBbHeight() * 0.12, 0) : ctx.caster.position().add(0, 1.15, 0).add(r.dir.scale(1.5));
        var fx = ctx.fx(palm ? "bite" : "blow", at).entity(ctx.caster).dir(r.dir).params(n, landed ? 1 : 0).scale(main == null ? 1 : (float) Math.clamp(main.getBbHeight() / 1.9, 0.7, 2.2));
        if (main != null) fx.target(main);
        fx.send();
        if (landed) {
            r.focus = main;
            HitStop.apply(ctx.level, palm ? 5 : kick ? 3 : 2, ctx.caster);
            ctx.soundAt(at, palm ? "taijutsu.renga.palm" : kick ? "taijutsu.renga.kick" : "taijutsu.renga.fist", 1F, 1F + (palm || kick ? 0 : n * 0.07F));
            if (ctx.player() != null) CameraCue.kick(ctx.player(), palm ? -2.6F : kick ? 0.4F : -0.5F, kick ? -2.2F : n % 2 == 0 ? 0.9F : -0.9F, palm ? 0 : n % 2 == 0 ? -0.8F : 0.8F);
        }
        if (palm) ctx.soundAt(at, "taijutsu.renga.bite", landed ? 1F : 0.6F, 1F);
    }

    /** 吹き飛んだ体が壁に当たるのを見張る */
    private void flight(JutsuContext ctx, LivingEntity t, Vec3 dir) {
        boolean[] done = {false};
        Vec3[] last = {t.position()};
        ctx.every(26, i -> {
            if (done[0] || t.isRemoved() || i < 4 || Karada.still(t)) return;
            Vec3 c = Targets.center(t), moved = t.position().subtract(last[0]);
            last[0] = t.position();
            if (i > 8 && moved.horizontalDistanceSqr() < 0.004 && t.onGround()) {
                done[0] = true;
                return;
            }
            BlockHitResult b = ctx.level.clip(new ClipContext(c, c.add(dir.scale(t.getBbWidth() * 0.5 + 0.55)), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, t));
            if (b.getType() != HitResult.Type.BLOCK || b.getDirection().getAxis().isVertical()) return;
            done[0] = true;
            Vec3 n = Vec3.atLowerCornerOf(b.getDirection().getNormal());
            ctx.fx("wall", b.getLocation()).dir(n).scale((float) Math.clamp(t.getBbHeight() / 1.9, 0.7, 2)).send();
            ctx.soundAt(b.getLocation(), "taijutsu.renga.wall", 1.1F, 1F);
            Hit.of(ctx).share(0.22F).from(b.getLocation().add(dir)).knockback(0.25).dir(n).hitstop(3).style(Hit.Style.HEAVY).plain().unblockable().apply(t);
            NkEffects.apply(t, NkEffects.STAGGER, 24, ctx.caster);
        });
    }
}
