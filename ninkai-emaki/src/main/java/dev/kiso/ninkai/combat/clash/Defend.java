package dev.kiso.ninkai.combat.clash;

import dev.kiso.ninkai.combat.CombatState;
import dev.kiso.ninkai.combat.Guard;
import dev.kiso.ninkai.combat.NkDamage;
import dev.kiso.ninkai.jutsu.JutsuRank;
import dev.kiso.ninkai.ninja.NinjaLogic;
import dev.kiso.ninkai.ninja.NinjaStatus;
import javax.annotation.Nullable;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.phys.Vec3;

/** 当たる直前の裁き: 弾いたか、受けたか、崩されたか。{@link Guard} から呼ばれる */
public final class Defend {
    private Defend() {}

    /** 弾きの受付（tick）。空振りの連打をすると狭まり、少し待つか弾けば戻る */
    public static final int WINDOW = 4, WINDOW_PVP = 3;

    /** 構え直した。続けざまに押し直していれば受付を狭める。@return 今回の受付 */
    public static int press(LivingEntity who) {
        Midare m = Midare.of(who);
        long now = who.level().getGameTime();
        m.waste = now - m.wasteAt < 9 ? m.waste + 1 : 0;
        m.wasteAt = now;
        return Math.max(0, WINDOW + dev.kiso.ninkai.core.BodyTraits.parryWindow(who) - Math.max(0, m.waste - 1));
    }

    /**
     * @param pressed 弾きの受付の中か
     * @param age     押してからの tick
     * @param holding 構えているか
     */
    public static Guard.Result judge(LivingEntity who, DamageSource source, float amount, boolean pressed, int age, boolean holding, float weight, boolean strongJutsu, Vec3 toFoe, Vec3 spot) {
        ServerLevel level = (ServerLevel) who.level();
        Entity direct = source.getDirectEntity();
        LivingEntity foe = source.getEntity() instanceof LivingEntity l && (direct == l || direct == null) && l.distanceToSqr(who) < 49 ? l : null;
        boolean thrown = direct instanceof Projectile || direct instanceof dev.kiso.ninkai.combat.entity.JutsuProjectile;
        if (foe instanceof Player && who instanceof Player && age >= WINDOW_PVP) pressed = false;
        ExchangeBrain brain = ExchangeBrain.get(who);
        ExchangeBrain.Answer a = ExchangeBrain.Answer.NONE;
        if (!pressed && !holding && brain != null && !thrown && foe != null && (!(foe instanceof Player p) || NinjaStatus.of(p).ninjaMode)) {
            a = brain.answer(source, foe, false);
            if (a == ExchangeBrain.Answer.NONE) return Guard.Result.NONE;
            pressed = a != ExchangeBrain.Answer.BLOCK;
            holding = !pressed;
        }
        if (pressed && !strongJutsu) {
            ExchangeBrain other = foe == null ? null : ExchangeBrain.get(foe);
            // 締めの一打を弾くか、五つ続けて弾けば、攻めと受けが入れ替わる
            boolean strong = a == ExchangeBrain.Answer.STRONG || brain == null && foe != null && (other != null && other.closing() || (series(who) + 1) % Clash.STEPS == 0);
            Clash.deflect(level, who, foe, toFoe, strong);
            if (who instanceof Player p) NinjaLogic.addStamina(p, 6F);
            dev.kiso.ninkai.core.BodyTraits.deflected(who, spot);
            if (thrown) {
                Guard.reflect(direct, who);
            } else if (foe != null) {
                if (other != null) other.parried(strong);
                else if (!(foe instanceof Player)) CombatState.hitstun(foe, strong ? 24 : 12);
                if (a == ExchangeBrain.Answer.STRONG) brain.turned();
            }
            return Guard.Result.PARRIED;
        }
        if (!holding || weight < 0F) return Guard.Result.NONE;
        Clash.block(level, who, foe, spot, toFoe, amount, weight);
        return Midare.broken(who) ? Guard.Result.BROKEN : Guard.Result.BLOCKED;
    }

    private static int series(LivingEntity who) {
        Midare m = Midare.of(who);
        return who.level().getGameTime() - m.seriesAt > Midare.SERIES_GAP ? 0 : m.series;
    }

    /** 飛んで来た物を、打ち合いの頭が弾くか（当たる手前で尋ねる） */
    public static boolean swats(LivingEntity who, Projectile p) {
        ExchangeBrain brain = ExchangeBrain.get(who);
        if (brain == null || !(p.getOwner() instanceof Player o) || !NinjaStatus.of(o).ninjaMode || brain.answer(who.damageSources().thrown(p, o), null, true) != ExchangeBrain.Answer.DEFLECT) return false;
        Vec3 from = Vec3Util.flat(p.position().subtract(who.position()), who.getLookAngle());
        Clash.deflect((ServerLevel) who.level(), who, null, from, false);
        // 持ち主へは返さず、斜め上へ弾き飛ばす
        Vec3 out = from.add(Vec3Util.right(from).scale(who.getRandom().nextBoolean() ? 0.8 : -0.8)).add(0, 0.9, 0).normalize();
        p.setDeltaMovement(out.scale(0.55));
        p.hasImpulse = true;
        p.hurtMarked = true;
        return true;
    }

    /** B級以上の術は弾けない（受けて減らすだけ） */
    public static boolean strong(@Nullable NkDamage.Source s) {
        return s != null && s.jutsu != null && s.jutsu.rank().ordinal() >= JutsuRank.B.ordinal();
    }
}
