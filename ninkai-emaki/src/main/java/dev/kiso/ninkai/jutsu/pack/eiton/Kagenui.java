package dev.kiso.ninkai.jutsu.pack.eiton;

import dev.kiso.ninkai.combat.Boss;
import dev.kiso.ninkai.combat.Hit;
import dev.kiso.ninkai.combat.effect.NkEffects;
import dev.kiso.ninkai.jutsu.Jutsu;
import dev.kiso.ninkai.jutsu.JutsuContext;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.phys.Vec3;

/**
 * 影遁・影縫い。
 * 題: 影の糸で地面を縫い、逃げる影を一本の大針で留める。
 * 流れ: 小さな針が地を出たり入ったりして縫い目を残して走る → 黒塗りの大針が空から落ち、影だけを地へ留める → 体は動けず、影だけがもがく → 糸を引くと縫い目が裂けて、敵は自分の影に引き倒される。
 * 見せ場: 朱の糸を引いた大針が影の真ん中に立ち、留められた影が暴れている一枚。
 */
public final class Kagenui extends Jutsu {
    /** 縫い目が着いてから針が刺さるまで / 留めておく長さ / 糸を引いてから倒れるまで */
    public static final int OCHIRU = 5, TOMERU = 80, HIKU = 5;
    /** 影の真ん中（敵の足もとから、術者と反対の向きへ） */
    public static final double KAGE = 1.25;

    public Kagenui(Properties p) {
        super(p);
    }

    private static final class Nui {
        final List<LivingEntity> tome = new ArrayList<>();
        Vec3 from = Vec3.ZERO, hari = Vec3.ZERO;
        long until;
    }

    @Override
    public void execute(JutsuContext ctx) {
        LivingEntity who = ctx.caster, foe = ctx.target(24, 16);
        Nui n = ctx.data(Nui.class, Nui::new);
        n.from = ctx.groundOr(who.position(), 0.6, 4);
        Vec3 to = ctx.groundOr(foe == null ? ctx.aimGround(14) : foe.position(), 0.8, 8);
        int nuu = Mth.clamp((int) Math.ceil(to.distanceTo(n.from) / 2.0), 3, 9);
        var fx = ctx.fxOn("nuu").pos(n.from);
        if (foe != null) fx.target(foe);
        fx.target(to).params(nuu).range(80).send();
        ctx.sound("eiton.kagenui.nuu", 1.2F, 1F);
        ctx.later(nuu + OCHIRU - 3, () -> ctx.soundAt(to, "eiton.kagenui.ochiru", 1.4F, 1F));
        ctx.later(nuu + OCHIRU, () -> {
            Vec3 at = foe != null && foe.isAlive() && foe.level() == ctx.level && foe.position().distanceTo(to) < 4 ? ctx.groundOr(foe.position(), 0.8, 4) : to;
            n.hari = at;
            n.until = ctx.level.getGameTime() + TOMERU;
            ctx.soundAt(at, "eiton.kagenui.tomeru", 1.8F, 1F);
            for (LivingEntity t : ctx.enemies(at.add(0, 0.8, 0), 1.9)) {
                int naga = Boss.is(t) ? TOMERU / 3 : TOMERU;
                Hit.of(ctx).share(0.42F).from(at).knockback(0).heavy().effect(NkEffects.BOUND, naga).apply(t);
                t.setDeltaMovement(0, Math.min(0, t.getDeltaMovement().y), 0);
                if (t instanceof Mob m) m.getNavigation().stop();
                n.tome.add(t);
            }
            Vec3 d = at.subtract(n.from).multiply(1, 0, 1);
            var hari = ctx.fx("tomeru", at).entity(who).dir(d.lengthSqr() < 0.01 ? ctx.forward() : d.normalize()).params(TOMERU);
            if (!n.tome.isEmpty()) hari.target(n.tome.getFirst());
            hari.target(n.from).range(80).send();
            if (n.tome.isEmpty()) ctx.closeFollowUp();
        });
    }

    @Override
    public FollowUp followUp() {
        return new FollowUp("jutsu.ninkai.eiton.kagenui.follow", 17, TOMERU - 10, ctx -> {
            Nui n = ctx.data(Nui.class, Nui::new);
            if (n.tome.isEmpty() || ctx.level.getGameTime() > n.until) return;
            Vec3 at = n.hari, te = ctx.caster.position();
            ctx.anim("cast_grip");
            ctx.fx("hiku", at).entity(ctx.caster).target(n.from).params(HIKU).range(80).send();
            ctx.sound("eiton.kagenui.hiku", 1.3F, 1F);
            for (LivingEntity t : n.tome) if (t.isAlive()) ctx.fxOn(t, "sakeru").dir(te.subtract(t.position()).multiply(1, 0, 1).normalize()).params(HIKU).range(80).send();
            ctx.later(HIKU, () -> {
                for (LivingEntity t : n.tome) {
                    if (!t.isAlive() || t.level() != ctx.level) continue;
                    t.removeEffect(NkEffects.BOUND);
                    Hit.of(ctx).share(0.85F).pull(te, 0.85).launch(0.16).heavy().unblockable().effect(NkEffects.STAGGER, 34).apply(t);
                }
                ctx.soundAt(at, "eiton.kagenui.taoreru", 1.6F, 1F);
                n.tome.clear();
            });
        });
    }
}
