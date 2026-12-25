package dev.kiso.ninkai.jutsu.hiden.hiryuu;

import dev.kiso.ninkai.anim.NkAnim;
import dev.kiso.ninkai.combat.Hit;
import dev.kiso.ninkai.combat.terrain.Terrain;
import dev.kiso.ninkai.fx.CutGuard;
import dev.kiso.ninkai.jutsu.Jutsu;
import dev.kiso.ninkai.jutsu.JutsuContext;
import dev.kiso.ninkai.combat.effect.NkEffects;
import net.minecraft.util.Mth;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/**
 * 緋龍流の奥義・緋龍天昇。槍を天へ投げ、火の輪の芯から全長七十の緋の龍を呼ぶ。龍は紅の珠を顎の前で白く練り、放つ。
 * 術者は背を向けて腕を組み、背で爆炎を受けてから、落ちて来た槍を抜く。時間割は docs/MOTION.md 五。
 */
public final class HiryuuTenshou extends Jutsu {
    /** 槍が手を離れる / 輪が開く / 輪が閉じて光る / 龍が雲を割る / 顎が開く / 放つ / 爆ぜる / 腕組みを解く / 槍が立つ / 抜く / 終わり */
    public static final int THROW = 29, WA = 30, HIKARI = 52, RYUU = 56, TAMA = 86, HANATSU = 110, BAKU = 114, YOIN = 160, OCHI = 168, NUKU = 177, END = 200;
    /** 連なる爆炎の時刻 */
    public static final int[] REN = {123, 131, 140, 150};
    /** 的までの最も近い間合い。爆ぜる所が術者に掛からないように */
    private static final double NEAR = 19;

    public HiryuuTenshou(Properties p) {
        super(p);
    }

    @Override
    public void execute(JutsuContext ctx) {
        Vec3 me = ctx.caster.position(), f = ctx.forward();
        LivingEntity foe = ctx.target(56, 7F);
        Vec3 aim = foe == null ? ctx.aimGround(56) : foe.position();
        double far = Math.max(NEAR, aim.subtract(me).multiply(1, 0, 1).length());
        Vec3 way = aim.subtract(me).multiply(1, 0, 1);
        way = way.lengthSqr() < 1 ? f : way.normalize();
        // 近い相手の向こうへ送る。壁があれば、その手前で小さく爆ぜる
        Vec3 from = me.add(0, 1.6, 0);
        HitResult wall = ctx.level.clip(new ClipContext(from, from.add(way.scale(far)), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, ctx.caster));
        double open = wall.getType() == HitResult.Type.MISS || aim.y > me.y + 3 ? far : Math.max(6, wall.getLocation().distanceTo(from) - 1);
        float s = (float) Mth.clamp(open / NEAR, 0.42, 1);
        Vec3 flat = me.add(way.scale(open)), at = ctx.groundOr(new Vec3(flat.x, Math.max(aim.y, me.y) + 1.5, flat.z), 6, 32);
        Vec3 fwd = way;
        CutGuard.offer(ctx, 178);
        ctx.fxOn("call").pos(me).dir(fwd).target(at).scale(s).range(192).send();
        ctx.sound("hiden.hiryuu_tenshou.sora", 2.4F, 1F);
        ctx.later(THROW - 1, () -> ctx.sound("hiden.tentou_yari.throw", 2F, 0.9F));
        Vec3 sky = me.add(0, 18, 0);
        ctx.detached(WA, 1, 1, i -> ctx.soundAt(sky, "hiden.hiryuu_tenshou.wa", 4F, 1F));
        ctx.detached(RYUU - 1, 1, 1, i -> ctx.soundAt(sky, "hiden.hiryuu_tenshou.kumo", 5F, 1F));
        // 龍の咆哮に竦む
        ctx.detached(RYUU + 10, 1, 1, i -> {
            for (LivingEntity t : ctx.enemies(at.add(0, 1, 0), 16 * s)) Hit.of(ctx).damage(0).silent().effect(NkEffects.PARALYSIS, HANATSU - RYUU).effect(MobEffects.MOVEMENT_SLOWDOWN, BAKU - RYUU, 3).apply(t);
        });
        ctx.detached(TAMA - 2, 1, 1, i -> ctx.soundAt(me.add(0, 8, 0), "hiden.hiryuu_tenshou.tama", 4F, 1F));
        ctx.detached(HANATSU, 1, 1, i -> ctx.soundAt(me.add(0, 8, 0), "hiden.hiryuu_tenshou.hanatsu", 5F, 1F));
        ctx.detached(BAKU, 1, 1, i -> {
            ctx.fx("baku", at).dir(fwd).scale(s).range(192).send();
            ctx.soundAt(at, "hiden.hiryuu_tenshou.bakuen", 6F, 1F);
            for (LivingEntity t : ctx.enemies(at.add(0, 1, 0), 14 * s)) Hit.of(ctx).share(0.60F).from(at).fire(160).launch(1.0).knockback(1.6).heavy().apply(t);
            Terrain.by(ctx).strength(6F).debris(44, 1.0F).lining(Terrain.SCORCHED).crater(at, 7.5 * s, 3.4 * s);
            Terrain.by(ctx).ignite(at, 13 * s, 0.05F);
        });
        for (int n = 0; n < REN.length; n++) {
            int k = n;
            ctx.detached(REN[n], 1, 1, i -> {
                Vec3 p = ctx.groundOr(link(at, fwd, k, s).add(0, 3, 0), 5, 16);
                ctx.fx("ren", p).dir(fwd).scale(s).params(k).range(192).send();
                ctx.soundAt(p, "hiden.hiryuu_tenshou.ren", 4F, 0.92F + 0.05F * k);
                for (LivingEntity t : ctx.enemies(p.add(0, 1, 0), 7 * s)) Hit.of(ctx).share(0.13F).from(p).fire(100).launch(0.55).knockback(0.6).apply(t);
                Terrain.by(ctx).strength(6F).debris(14, 0.8F).lining(Terrain.SCORCHED).crater(p, 3 * s, 1.4 * s);
            });
        }
        ctx.later(OCHI - 6, () -> ctx.sound("hiden.hiryuusou.stick", 1.5F, 1F));
        // 途中で歩き出したら、舞をほどいて槍を手に戻す。龍はもう空にいるので止まらない
        boolean[] free = {false};
        ctx.every(NUKU, i -> {
            if (free[0] || ctx.caster.position().multiply(1, 0, 1).distanceToSqr(me.multiply(1, 0, 1)) < 2.2) return;
            free[0] = true;
            NkAnim.stop(ctx.caster, "hiryuu_tenshou");
            if (ctx.caster instanceof net.minecraft.server.level.ServerPlayer p) CutGuard.stop(p);
            ctx.fxOn("hand").range(192).send();
        });
    }

    /** 連なる爆炎の場所。的のまわりを左右に跳びながら、奥へ抜けていく */
    public static Vec3 link(Vec3 at, Vec3 f, int n, float s) {
        Vec3 r = new Vec3(-f.z, 0, f.x);
        double[][] q = {{-11, 1}, {12, 3}, {-7, 12}, {8, 15}};
        return at.add(r.scale(q[n][0] * s)).add(f.scale(q[n][1] * s));
    }
}
