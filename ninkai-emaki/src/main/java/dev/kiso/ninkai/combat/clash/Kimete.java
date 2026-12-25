package dev.kiso.ninkai.combat.clash;

import dev.kiso.ninkai.anim.NkAnim;
import dev.kiso.ninkai.combat.Allies;
import dev.kiso.ninkai.combat.Boss;
import dev.kiso.ninkai.combat.CombatState;
import dev.kiso.ninkai.combat.Defense;
import dev.kiso.ninkai.combat.Hit;
import dev.kiso.ninkai.combat.HitStop;
import dev.kiso.ninkai.combat.Later;
import dev.kiso.ninkai.combat.NkDamage;
import dev.kiso.ninkai.combat.Targets;
import dev.kiso.ninkai.combat.melee.MeleeStyles;
import dev.kiso.ninkai.fx.Fx;
import dev.kiso.ninkai.jutsu.School;
import dev.kiso.ninkai.ninja.Aim;
import dev.kiso.ninkai.sound.NkSounds;
import java.util.Map;
import java.util.WeakHashMap;
import javax.annotation.Nullable;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

/** 決め手: 構えの崩れた相手へ踏み込み、二人の動きがひと続きになった止めの一撃を入れる（サーバー側） */
public final class Kimete {
    private static final double RANGE = 5.5, NEAR = 1.45;
    /** 当たる tick（{@code kimete_*} の "hit" と同じ）と、体が自由になる tick */
    private static final int HIT = 10, END = 24;
    private static final Map<LivingEntity, Long> RUNNING = new WeakHashMap<>();
    private static final Map<LivingEntity, Integer> VARIANT = new WeakHashMap<>();

    private Kimete() {}

    /** 決め手の動きの最中か */
    public static boolean running(LivingEntity who) {
        Long until = RUNNING.get(who);
        return until != null && until > who.level().getGameTime();
    }

    /** 攻撃ボタン。崩れた相手が目の前にいれば決め手に入り true */
    public static boolean begin(LivingEntity who) {
        if (!(who.level() instanceof ServerLevel level)) return false;
        if (running(who)) return true;
        LivingEntity foe = find(who);
        if (foe == null) return false;
        run(level, who, foe);
        return true;
    }

    @Nullable
    private static LivingEntity find(LivingEntity who) {
        LivingEntity best = null;
        for (LivingEntity t : Targets.cone(who, who.getEyePosition(), Aim.direction(who, 24), RANGE, 60)) {
            if (Midare.broken(t) && Allies.canHarm(who, t) && Math.abs(t.getY() - who.getY()) < 2 && (best == null || t.distanceToSqr(who) < best.distanceToSqr(who))) best = t;
        }
        return best;
    }

    private static void run(ServerLevel level, LivingEntity who, LivingEntity foe) {
        long now = level.getGameTime();
        RUNNING.put(who, now + END);
        boolean blade = MeleeStyles.of(who).armed;
        int variant = VARIANT.merge(who, 1, Integer::sum) & 1;
        Defense.add(who, "kimete", END, (w, src, amount) -> Defense.BLOCK);
        Midare.of(foe).brokenUntil = now + END + 8;
        Midare.of(foe).dirty = true;
        NkAnim.play(who, (blade ? "kimete_katana_" : "kimete_te_") + (variant + 1));
        Clash.stance(foe, Clash.Act.COLLAPSE, Quarter.RIGHT_UP, 1F);
        NkSounds.play(who, "hajiki.fumikomi", 1F, 1F);
        double near = NEAR + (foe.getBbWidth() - 0.6) * 0.5;
        Later.repeat(level, 0, i -> {
            if (!who.isAlive() || who.isRemoved() || !foe.isAlive() || foe.isRemoved() || i > HIT) return false;
            Vec3 to = Vec3Util.flat(foe.position().subtract(who.position()), who.getLookAngle());
            double gap = Math.sqrt(sq(foe.getX() - who.getX()) + sq(foe.getZ() - who.getZ())) - near;
            HitStop.set(who, to.scale(Mth.clamp(gap * 0.55, -0.4, 1.4)).add(0, Math.min(0, who.getDeltaMovement().y), 0));
            if (!(foe instanceof ExchangeBrain.Body b && !b.walks())) HitStop.set(foe, new Vec3(0, Math.min(0, foe.getDeltaMovement().y), 0));
            if (i == HIT) blow(level, who, foe, to, blade, variant);
            return true;
        });
    }

    private static double sq(double v) {
        return v * v;
    }

    private static void blow(ServerLevel level, LivingEntity who, LivingEntity foe, Vec3 dir, boolean blade, int variant) {
        Vec3 at = foe.position().add(0, foe.getBbHeight() * 0.62, 0);
        Fx.at(level, "clash/kimete", at).dir(dir).entity(who).target(foe).scale((float) Mth.clamp(foe.getBbHeight() / 1.8, 0.8, 2.4)).params(blade ? 1 : 0, variant).range(64).send();
        NkSounds.play(level, at, blade ? "hajiki.kimete_ha" : "hajiki.kimete_te", 1F, 1F);
        HitStop.apply(level, 6, who, foe);
        boolean boss = Boss.is(foe);
        float amount = foe instanceof Player ? 14F : boss || foe.getMaxHealth() > 60F ? foe.getMaxHealth() * 0.4F : foe.getMaxHealth() * 4F;
        // ボスは1発の上限があるので、同じ一撃を三つに分けて通す
        for (int i = 0; i < (boss ? 3 : 1); i++) {
            Hit h = Hit.by(who).damage(amount).from(who.position()).dir(dir).unblockable().style(Hit.Style.NONE).knockback(foe instanceof Player ? 0.9 : 0.55).launch(0.16).hitstop(6);
            if (blade) h.type(NkDamage.WEAPON).weapon(who.getMainHandItem());
            else h.school(School.TAIJUTSU);
            h.apply(foe);
        }
        if (foe instanceof ExchangeBrain.Body b) b.finished(who);
        Midare.clear(foe);
        Midare.clear(who);
        if (foe.isAlive()) CombatState.hitstun(foe, 26);
        if (who instanceof ServerPlayer p) p.causeFoodExhaustion(0.4F);
    }
}
