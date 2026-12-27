package dev.kiso.ninkai.jutsu.pack.suiton;

import dev.kiso.ninkai.combat.Hit;
import dev.kiso.ninkai.combat.effect.NkEffects;
import dev.kiso.ninkai.combat.entity.JutsuZone;
import dev.kiso.ninkai.combat.terrain.Terrain;
import dev.kiso.ninkai.fx.CutGuard;
import dev.kiso.ninkai.jutsu.Jutsu;
import dev.kiso.ninkai.jutsu.JutsuContext;
import dev.kiso.ninkai.mobility.Mobility;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

/**
 * 水遁・白糸千条: 髪より細い水の糸が、音もなく宙へ張りめぐらされる（半径8）。中の敵は動けず、もがけば糸が斬る。
 * 水滴が一つ、糸を伝って術者の指へ届く。指を閉じると、千の糸がいっせいに引かれて敵を斬り抜け、糸はただの水に戻って落ちる。
 */
public final class Shiraito extends Jutsu {
    /** 糸の間の半径 / 高さ */
    public static final float R = 8.5F, HIGH = 7.5F;
    /** 張り終わる tick / 雫が走り出す / 指に届く / 引き絞る / 糸が落ちる / 終わり */
    public static final int HARU = 9, SHIZUKU = 15, TODOKU = 30, HIKU = 36, OCHIRU = 47, END = 74;

    public Shiraito(Properties p) {
        super(p);
    }

    @Override
    public void execute(JutsuContext ctx) {
        LivingEntity prey = ctx.target(24, 30F);
        Vec3 f = ctx.forward(), me = ctx.caster.position(), at;
        if (prey != null) {
            Vec3 d = prey.position().subtract(me).multiply(1, 0, 1);
            if (d.lengthSqr() > 0.5) f = d.normalize();
            at = prey.position();
        } else at = me.add(f.scale(10));
        at = ctx.groundOr(at.add(0, 1, 0), 1, 8);
        Vec3 c = at, dir = f;
        CutGuard.offer(ctx, END);
        Mobility.root(ctx.caster, HIKU + 6);
        ctx.anim("jutsu_shiraito");
        ctx.sound("suiton.shiraito.haru", 1.4F, 1F);
        ctx.fxOn("call").dir(f).target(at).range(96).send();
        JutsuZone.make(ctx, "suiton/shiraito/ito").cylinder(R, HIGH).param((float) at.distanceTo(me)).life(END).fade(10).filter(t -> false).onTick(z -> {
            int age = z.age();
            if (z.ending() || !ctx.caster.isAlive()) return;
            if (age == SHIZUKU) ctx.soundAt(c.add(0, 1.5, 0), "suiton.shiraito.shizuku", 1.6F, 1F);
            if (age >= 4 && age < HIKU && age % 4 == 0) {
                for (LivingEntity t : ctx.enemies(c.add(0, 1.5, 0), R)) {
                    // もがいた体を、触れた糸が斬る
                    Vec3 v = t.getDeltaMovement();
                    boolean moves = v.x * v.x + v.z * v.z > 0.0012 || !t.onGround() && v.y > 0.02;
                    Hit.of(ctx).share(moves ? 0.045F : 0.004F).from(c).knockback(0).effect(NkEffects.BOUND, 8).effect(NkEffects.WET, 120).silent().noCombo().apply(t);
                    if (moves) {
                        ctx.fxOn(t, "kire").params(3).range(48).send();
                        ctx.soundAt(t.position(), "suiton.shiraito.kire", 0.8F, 1.1F);
                    }
                }
            }
            if (age == HIKU) {
                ctx.soundAt(c.add(0, 1.5, 0), "suiton.shiraito.hiku", 2.6F, 1F);
                for (LivingEntity t : ctx.enemies(c.add(0, 1.5, 0), R + 0.5)) {
                    Hit.of(ctx).share(0.72F).from(c).knockback(0).launch(0.18).slash().hitstop(4).unblockable().effect(NkEffects.BOUND, 14).effect(NkEffects.STAGGER, 30).apply(t);
                    ctx.fxOn(t, "kire").params(26).range(64).send();
                }
                Terrain.by(ctx).lasting(600).clearPlants(c, R);
            }
            if (age == HIKU + 3 || age == HIKU + 6 || age == HIKU + 9)
                for (LivingEntity t : ctx.enemies(c.add(0, 1.5, 0), R + 0.5)) {
                    Hit.of(ctx).share(0.14F).from(c).knockback(0).slash().hitstop(1).noCombo().apply(t);
                    ctx.soundAt(t.position(), "suiton.shiraito.kire", 1.1F, 0.9F + 0.1F * (age - HIKU) / 3);
                }
            if (age == OCHIRU) ctx.soundAt(c.add(0, 2, 0), "suiton.shiraito.taki", 1.8F, 1F);
        }).place(at);
    }
}
