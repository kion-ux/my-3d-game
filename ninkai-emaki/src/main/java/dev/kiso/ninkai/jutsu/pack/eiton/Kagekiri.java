package dev.kiso.ninkai.jutsu.pack.eiton;

import dev.kiso.ninkai.combat.Boss;
import dev.kiso.ninkai.combat.Hit;
import dev.kiso.ninkai.combat.effect.NkEffects;
import dev.kiso.ninkai.jutsu.Jutsu;
import dev.kiso.ninkai.jutsu.JutsuContext;
import dev.kiso.ninkai.combat.WorldLeftovers;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;

/**
 * 影遁・影切り鋏。
 * 題: 影は足に縫い付いた一枚の紙。糸を切れば、剥がれて舞う。
 * 流れ: 黒い和鋏が口を開けたまま地をすべって、敵の踵をまたぐ → シャキン → 影が端からめくれて舞い上がり、術者の手へ → 二つに折り、また折って、懐へ → 影のない敵は薄く透ける。
 * もう一度: 折った影を振って広げ、敵の前へ投げる。立ち上がった影が、持ち主を殴る。
 */
public final class Kagekiri extends Jutsu {
    /** 刃が閉じる / 影が手に届く / 懐へしまう / 影のない長さ */
    public static final int KIRU = 9, TODOKU = 27, SHIMAU = 40, NAGASA = 200;
    /** 投げた影が着く / 立つ / 殴る / 足もとへ帰る */
    public static final int TSUKU = 12, TATSU = 16, NAGURU = 21, KAERU = 30;
    private static final float MOROI = 1.25F, YOWAI = 0.75F;

    /** 影を切られた者 → 影のない期限 */
    private static final Map<LivingEntity, Long> NASHI = WorldLeftovers.track(new WeakHashMap<>());

    private static final class Futokoro {
        LivingEntity nushi;
        long until;
    }

    public Kagekiri(Properties p) {
        super(p);
        NeoForge.EVENT_BUS.addListener(LivingIncomingDamageEvent.class, Kagekiri::usui);
    }

    /** 影のない者は脆く、その攻めは軽い */
    private static void usui(LivingIncomingDamageEvent e) {
        if (NASHI.isEmpty()) return;
        if (nai(e.getEntity())) e.setAmount(e.getAmount() * MOROI);
        if (e.getSource().getEntity() instanceof LivingEntity a && nai(a)) e.setAmount(e.getAmount() * YOWAI);
    }

    private static boolean nai(LivingEntity e) {
        Long t = NASHI.get(e);
        if (t == null) return false;
        if (e.level().getGameTime() < t) return true;
        NASHI.remove(e);
        return false;
    }

    @Override
    public void execute(JutsuContext ctx) {
        LivingEntity who = ctx.caster, foe = ctx.target(14, 14F);
        Futokoro f = ctx.data(Futokoro.class, Futokoro::new);
        f.nushi = null;
        Vec3 at = ctx.groundOr((foe == null ? ctx.aimGround(8) : foe.position()).add(0, 0.4, 0), 1, 6);
        var fx = ctx.fxOn("hasami").target(at);
        if (foe != null) fx.target(foe);
        Vec3 mae = ctx.forward();
        fx.dir(mae).send();
        ctx.later(KIRU, () -> {
            LivingEntity t = foe != null && foe.isAlive() && foe.level() == ctx.level && foe.position().distanceTo(at) < 4 ? foe : ctx.enemies(at.add(0, 0.6, 0), 1.7).stream().findFirst().orElse(null);
            if (t == null || !Hit.of(ctx).share(0.55F).slash().from(who.position().add(0, 0.3, 0)).knockback(0.05).hitstop(3).effect(NkEffects.EXHAUST, NAGASA).apply(t).landed()) {
                ctx.closeFollowUp();
                return;
            }
            if (!t.isAlive()) {
                ctx.closeFollowUp();
                return;
            }
            int naga = Boss.is(t) ? NAGASA / 2 : NAGASA;
            f.nushi = t;
            f.until = ctx.level.getGameTime() + naga;
            NASHI.put(t, f.until);
            ctx.fxOn(t, "hagareru").target(who).dir(mae).params(naga).range(64).send();
        });
    }

    @Override
    public FollowUp followUp() {
        return new FollowUp("jutsu.ninkai.eiton.kagekiri.follow", SHIMAU, NAGASA - SHIMAU, ctx -> {
            Futokoro f = ctx.data(Futokoro.class, Futokoro::new);
            LivingEntity t = f.nushi, who = ctx.caster;
            if (t == null || !t.isAlive() || t.level() != ctx.level || ctx.level.getGameTime() > f.until || t.distanceTo(who) > 26) return;
            f.nushi = null;
            ctx.anim("jutsu_kagekiri_kaeshi");
            ctx.fxOn("kaesu").target(t).range(64).send();
            // 影が持ち主の前に立つまで、よけても付いて行く
            ctx.later(NAGURU, () -> {
                if (!t.isAlive() || t.level() != ctx.level) return;
                NASHI.remove(t);
                t.removeEffect(NkEffects.EXHAUST);
                Vec3 v = t.position().subtract(who.position()).multiply(1, 0, 1), d = v.lengthSqr() < 0.01 ? ctx.forward() : v.normalize();
                Hit.of(ctx).share(1.05F).heavy().unblockable().from(t.position().subtract(d.scale(1.5)).add(0, 1, 0)).dir(d).knockback(1.0).launch(0.36).effect(NkEffects.STAGGER, 26).apply(t);
            });
        });
    }
}
