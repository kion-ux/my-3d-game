package dev.kiso.ninkai.combat.clash;

import dev.kiso.ninkai.anim.NkAnim;
import dev.kiso.ninkai.combat.CombatState;
import dev.kiso.ninkai.combat.HitStop;
import dev.kiso.ninkai.combat.Later;
import dev.kiso.ninkai.combat.melee.Melee;
import dev.kiso.ninkai.fx.Fx;
import dev.kiso.ninkai.ninja.NinjaStatus;
import dev.kiso.ninkai.sound.NkSounds;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

/**
 * 斬り結び: 二人の一撃が同じ瞬間に届いた時、どちらも傷つかず、足で地を掻きながら互いに離れる（サーバー側）。
 * 続けて三合目は大きく離れる。二合目に二人とも打ち続けていれば鍔迫り合い（{@link Tsuba}）になる。
 *
 * <p>先に届いた側の当たりの瞬間に、相手の一撃があと何 tick で届くかを見る。人どうしの時は通信の遅れの分だけ幅を広げる。
 */
public final class Kiri {
    /** これだけ間が空いたら、また一合目から数える */
    private static final int CHAIN = 70;

    private Kiri() {}

    /** who の一撃が foe に届く所。同時に打っていれば斬り結びにして true（その一撃は当てない） */
    public static boolean meet(LivingEntity who, LivingEntity foe) {
        if (!(who.level() instanceof ServerLevel level) || !who.isAlive() || !foe.isAlive()) return false;
        if (foe instanceof Player p && !NinjaStatus.of(p).ninjaMode || foe instanceof ExchangeBrain.Body b && b.spares() && Clash.striking != null) return false;
        if (Midare.broken(who) || Midare.broken(foe) || CombatState.incapacitated(foe) || Kimete.inside(who) || Kimete.inside(foe) || Tsuba.locked(who) || Tsuba.locked(foe)) return false;
        int in = hitIn(foe, who);
        if (in < 0 || in > slack(who, foe)) return false;
        Vec3 to = Vec3Util.flat(foe.position().subtract(who.position()), who.getLookAngle());
        if (Vec3.directionFromRotation(0, foe.getYRot()).dot(to) > -0.4 || Math.abs(foe.getY() - who.getY()) > 1.2) return false;
        cross(level, who, foe, to);
        return true;
    }

    /** foe の一撃が who へ届くまでの tick。打っていなければ -1 */
    private static int hitIn(LivingEntity foe, LivingEntity who) {
        ExchangeBrain b = ExchangeBrain.get(foe);
        int in = b != null && b.target() == who && b.plain() ? b.hitIn() : -1;
        return in >= 0 ? in : foe.distanceToSqr(who) < 16 ? Melee.hitIn(foe) : -1;
    }

    /** 同じ瞬間と見なす幅。人どうしは、遅れの大きい側の往復の半分まで広げる（上限 4） */
    private static int slack(LivingEntity a, LivingEntity b) {
        if (!(a instanceof Player) || !(b instanceof Player)) return 3;
        return Mth.clamp(2 + (latency(a) + latency(b)) / 2, 2, 4);
    }

    /** 往復の遅れ（tick）。サーバーが測った物 */
    static int latency(LivingEntity e) {
        return e instanceof ServerPlayer p && p.connection != null ? Mth.clamp(p.connection.latency() / 50, 0, 6) : 0;
    }

    static void cross(ServerLevel level, LivingEntity who, LivingEntity foe, Vec3 to) {
        long now = level.getGameTime();
        Midare a = Midare.of(who), b = Midare.of(foe);
        int count = a.kiriWith == foe.getId() && b.kiriWith == who.getId() && now - a.kiriAt < CHAIN ? a.kiri + 1 : 1;
        boolean wide = count >= 3;
        a.kiri = b.kiri = wide ? 0 : count;
        a.kiriAt = b.kiriAt = now;
        a.kiriWith = foe.getId();
        b.kiriWith = who.getId();
        Melee.cancel(who);
        Melee.cancel(foe);
        int stop = wide ? 5 : count == 2 ? 4 : 3;
        a.attackLock = b.attackLock = now + stop + (wide ? 13 : 7);
        ExchangeBrain x = ExchangeBrain.get(who), y = ExchangeBrain.get(foe);
        if (x != null) x.crossed(stop + (wide ? 30 : 16));
        if (y != null) y.crossed(stop + (wide ? 30 : 16));
        pose(who, wide);
        pose(foe, wide);
        Vec3 at = spot(who, foe);
        Clash.Matter m = Clash.matter(who) == Clash.Matter.CHI ? Clash.matter(foe) : Clash.matter(who);
        Fx.at(level, "clash/kiri", at).dir(to).entity(who).target(foe).params(count, m.ordinal(), stop).range(64).send();
        NkSounds.play(level, at, m == Clash.Matter.STEEL ? "hajiki.kirimusubi" : "hajiki.kirimusubi_te", 1F, wide ? 0.9F : 1F, 0.01F);
        HitStop.apply(level, stop, who, foe);
        shake(who, wide ? 14F : 8F, foe);
        shake(foe, wide ? 14F : 8F, who);
        Later.run(level, stop, () -> {
            if (!who.isAlive() || !foe.isAlive()) return;
            if (count == 2 && Tsuba.wants(who, now) && Tsuba.wants(foe, now) && Tsuba.begin(level, who, foe)) return;
            part(level, who, foe, wide);
        });
    }

    /** 刃の噛み合う所 */
    static Vec3 spot(LivingEntity a, LivingEntity b) {
        return a.position().add(b.position()).scale(0.5).add(0, 0.72 * Math.min(a.getBbHeight(), b.getBbHeight()), 0);
    }

    /** 乱れは増えるが、斬り結びだけで崩れはしない */
    private static void shake(LivingEntity e, float amount, LivingEntity by) {
        float room = Midare.FULL * (1 - Midare.ratio(e)) - 3F;
        if (room > 0) Midare.add(e, Math.min(amount, room), by);
        else Midare.touch(e);
    }

    private static void pose(LivingEntity e, boolean wide) {
        if (e instanceof ExchangeBrain.Body b && b.act(wide ? Clash.Act.RECOIL_STRONG : Clash.Act.RECOIL, Quarter.RIGHT_UP)) return;
        NkAnim.play(e, wide ? "kiri_tsuyoi" : "kiri");
    }

    /** 踏ん張ったまま滑って離れる */
    static void part(ServerLevel level, LivingEntity a, LivingEntity b, boolean wide) {
        Vec3 to = Vec3Util.flat(b.position().subtract(a.position()), a.getLookAngle());
        slide(level, a, to.scale(-1), wide);
        slide(level, b, to, wide);
        NkSounds.play(level, a.position(), "hajiki.ashi", 1F, wide ? 0.85F : 1F, 0.05F);
        NkSounds.play(level, b.position(), "hajiki.ashi", 1F, wide ? 0.85F : 1F, 0.05F);
        Fx.on(a, "clash/suberi").target(b).params(wide ? 1 : 0).range(48).send();
    }

    /** 地に立っているか。止め(ヒットストップ)で動かない間は onGround が外れるので、足の下を見る */
    static boolean standing(LivingEntity e) {
        return e.onGround() || !e.level().noCollision(e, e.getBoundingBox().move(0, -0.08, 0));
    }

    static void slide(ServerLevel level, LivingEntity e, Vec3 way, boolean wide) {
        if (e instanceof ExchangeBrain.Body b && !b.walks()) return;
        int n = wide ? 10 : 7;
        double v = wide ? 0.66 : 0.40;
        Later.repeat(level, 0, i -> {
            if (i >= n || !e.isAlive() || e.level() != level || Tsuba.locked(e) || Kimete.inside(e)) return false;
            Vec3 step = way.scale(v * (1 - i / (double) n));
            // 縁からは落ちない
            if (level.noCollision(e, e.getBoundingBox().move(way.scale(0.6)).expandTowards(0, -1.6, 0)) && standing(e)) step = Vec3.ZERO;
            HitStop.set(e, new Vec3(step.x, wide && i == 0 ? 0.2 : e.getDeltaMovement().y, step.z));
            return true;
        });
    }
}
