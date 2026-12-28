package dev.kiso.ninkai.combat.clash;

import dev.kiso.ninkai.anim.NkAnim;
import dev.kiso.ninkai.combat.CombatState;
import dev.kiso.ninkai.combat.HitStop;
import dev.kiso.ninkai.combat.melee.Kamae;
import dev.kiso.ninkai.combat.melee.Melee;
import dev.kiso.ninkai.combat.melee.MeleeStyle;
import dev.kiso.ninkai.combat.melee.MeleeStyles;
import dev.kiso.ninkai.fx.Fx;
import dev.kiso.ninkai.ninja.NinjaLogic;
import dev.kiso.ninkai.sound.NkSounds;
import javax.annotation.Nullable;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

/**
 * 受け流し: 刀で受けている間に横へ動いていれば、相手の一太刀を刃の上で滑らせ、体を入れ替える。
 * 傷は無く、相手は勢いのまま脇を泳いでいく。直後の一太刀は構えごとの返しになる。
 * 弾き（当たる寸前の一押し）には及ばない: 相手の構えは少ししか乱れず、足腰（スタミナ）を使う。
 */
public final class Nagashi {
    /** 横へこれだけ動いていれば流せる（ブロック/tick）。受けたまま歩く速さより少し下 */
    private static final double SIDE = 0.028;
    private static final float COST = 5F;

    private Nagashi() {}

    /** @return 流したら true（当たりは消える） */
    public static boolean turn(ServerLevel level, LivingEntity who, DamageSource source, Vec3 toFoe, boolean strongJutsu) {
        if (strongJutsu || !(who instanceof ServerPlayer p) || !p.onGround() || !(source.getEntity() instanceof LivingEntity foe) || source.getDirectEntity() != null && source.getDirectEntity() != foe) return false;
        if (foe.distanceToSqr(who) > 36 || !blade(who) || Midare.broken(who)) return false;
        Vec3 v = p.getKnownMovement(), right = Vec3Util.right(toFoe);
        double side = v.x * right.x + v.z * right.z, ahead = v.x * toFoe.x + v.z * toFoe.z;
        if (Math.abs(side) < SIDE || Math.abs(side) < Math.abs(ahead) * 0.8 || !NinjaLogic.spendStamina(p, COST)) return false;
        flow(level, who, foe, toFoe, side > 0 ? 1 : -1);
        return true;
    }

    /** 流す。side=体の逃げる側（+1=自分の右）。NPCにも使える */
    public static void flow(ServerLevel level, LivingEntity who, LivingEntity foe, Vec3 toFoe, int side) {
        Vec3 right = Vec3Util.right(toFoe);
        NkAnim.play(who, side > 0 ? "ken_nagashi_r" : "ken_nagashi_l");
        double tall = who.getBbHeight() / 1.8;
        Vec3 at = who.position().add(toFoe.scale(0.62)).add(0, 1.62 * tall, 0);
        // 刃の滑り落ちる向きへ火花が流れる。params = [側]
        Fx.at(level, "clash/nagashi", at).dir(right.scale(-side).add(toFoe.scale(-0.35)).add(0, -0.55, 0).normalize()).entity(who).target(foe).params(side).range(56).send();
        NkSounds.play(level, at, "sword.nagashi", 1F, 1F, 0.05F);
        HitStop.apply(level, 1, who);
        who.setDeltaMovement(Vec3.ZERO);
        HitStop.set(who, right.scale(side * 0.46).add(toFoe.scale(0.10)).add(0, who.getDeltaMovement().y, 0));
        if (foe instanceof ExchangeBrain.Body b) {
            Clash.stance(foe, Clash.Act.RECOIL, side > 0 ? Quarter.RIGHT_DOWN : Quarter.LEFT_DOWN, 1F);
            ExchangeBrain brain = ExchangeBrain.get(foe);
            if (brain != null) brain.opened(18);
        } else {
            Melee.cancel(foe);
            NkAnim.play(foe, "ken_nagasare");
            CombatState.hitstun(foe, 20);
        }
        // 勢いのまま、体の抜けた跡へつんのめる
        Clash.nudge(foe, toFoe.scale(-0.42).add(right.scale(-side * 0.14)));
        Midare.add(foe, 12F, who);
        Midare.touch(who);
    }

    /** 刀の型（構えを持つ得物）か */
    static boolean blade(LivingEntity who) {
        return MeleeStyles.of(who).form(Kamae.CHUUDAN) != null;
    }

    /** 受けた・弾いた・流した。しばらくの間、次の一太刀が返しになる */
    public static void ready(LivingEntity who, int more) {
        MeleeStyle s = MeleeStyles.of(who);
        MeleeStyle.Form f = s.form(Kamae.now(who, s));
        if (f != null && f.riposte() != null) CombatState.of(who).riposteUntil = who.level().getGameTime() + f.grace() + more;
    }

    /** 受けた瞬間の姿。どこへ来たかで替わる。刀の型でなければ null */
    @Nullable
    static String catchClip(LivingEntity who, Quarter q) {
        return blade(who) ? "uke_ken_" + q.key : null;
    }
}
