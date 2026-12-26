package dev.kiso.ninkai.jutsu.pack.saton;

import dev.kiso.ninkai.combat.Hit;
import dev.kiso.ninkai.jutsu.Jutsu;
import dev.kiso.ninkai.jutsu.JutsuContext;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * 砂遁・砂柏手。
 * 題: 地から生えた大きな砂の両手が、神前の柏手をひとつ打つ。
 * 流れ: 術者が手を合わせる → 的の左右の地面から両手が生える(2〜10) → 術者と砂の手がそろって左右へ開く(15) → 音が消える → パン(18) → 砂の輪が広がり、体に砂の手形が残って重くなる。左クリックでもう一度。
 * 見せ場: 三人称は、開いた両手の間に敵がひとり立つ、打つ前の間。一人称は、自分の両手と砂の両手が重なって開き、同時に打つ所。
 */
public final class SunaKashiwade extends Jutsu {
    /** 手が生え始める / 打つ / 追撃でもう一度打つまで / 手が崩れるまで */
    public static final int HAERU = 2, UTSU = 18, NIDO = 9, NOKORU = 58;
    /** 手形が残る tick */
    public static final int TEGATA = 80;

    private static final class Basho {
        Vec3 at, f;
    }

    public SunaKashiwade(Properties p) {
        super(p);
    }

    @Override
    public FollowUp followUp() {
        return new FollowUp("jutsu.ninkai.saton.sunakashiwade.follow", UTSU + 3, 30, SunaKashiwade::nido);
    }

    @Override
    public void execute(JutsuContext ctx) {
        LivingEntity t = ctx.target(18, 10);
        Vec3 at = t == null ? ctx.aimGround(16) : ctx.groundOr(t.position().add(t.getDeltaMovement().multiply(6, 0, 6)), 1, 4), d = at.subtract(ctx.caster.position()).multiply(1, 0, 1);
        Basho b = ctx.data(Basho.class, Basho::new);
        b.at = at;
        b.f = d.lengthSqr() < 0.5 ? ctx.forward() : d.normalize();
        ctx.anim("sunakashiwade");
        ctx.fxOn("te").target(at).dir(b.f).range(64).send();
        ctx.later(UTSU, () -> utsu(ctx, b, 0.72F, 1));
    }

    private static void nido(JutsuContext ctx) {
        Basho b = ctx.data(Basho.class, Basho::new);
        if (b.at == null) return;
        ctx.anim("sunakashiwade_nido");
        ctx.fxOn("nido").target(b.at).dir(b.f).range(64).send();
        ctx.later(NIDO, () -> utsu(ctx, b, 0.50F, 1.2F));
    }

    /** 両手の間にいる相手すべてに当たる */
    private static void utsu(JutsuContext ctx, Basho b, float share, float big) {
        Vec3 r = new Vec3(-b.f.z, 0, b.f.x);
        for (LivingEntity e : ctx.level.getEntitiesOfClass(LivingEntity.class, new AABB(b.at, b.at).inflate(4, 4.5, 4), ctx::isEnemy)) {
            Vec3 o = e.position().subtract(b.at);
            double w = e.getBbWidth() * 0.5;
            if (Math.abs(o.dot(r)) > 3.0 + w || Math.abs(o.dot(b.f)) > 1.4 + w || o.y > 4.2 || o.y + e.getBbHeight() < -0.6) continue;
            Hit.of(ctx).share(share).from(b.at).knockback(0).launch(0.12).heavy().hitstop(4).stagger(12).effect(MobEffects.MOVEMENT_SLOWDOWN, TEGATA, 2).apply(e);
            ctx.fxOn(e, "tegata").dir(b.f).send();
        }
        // 輪の縁は、押し出すだけ
        for (LivingEntity e : ctx.enemies(b.at, 4.6 * big)) if (e.position().distanceTo(b.at) > 2) Hit.of(ctx).share(0.12F).from(b.at).knockback(0.55).apply(e);
    }
}
