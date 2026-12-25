package dev.kiso.ninkai.jutsu.hiden.sumi;

import dev.kiso.ninkai.combat.Hit;
import dev.kiso.ninkai.combat.Targets;
import dev.kiso.ninkai.combat.effect.NkEffects;
import dev.kiso.ninkai.fx.Fx;
import dev.kiso.ninkai.sound.NkSounds;
import net.minecraft.world.entity.LivingEntity;

/** 墨染み。濡らされた相手は足が鈍り、大筆の一打か墨の獣に触れると弾ける */
public final class SumiShimi {
    private SumiShimi() {}

    public static void soak(LivingEntity who, LivingEntity target, int ticks) {
        NkEffects.apply(target, NkEffects.SUMIZOMI, ticks, who);
    }

    /** 染みていれば弾けさせる。まわりの敵にもしぶきが掛かる */
    public static boolean burst(LivingEntity who, LivingEntity target, float damage) {
        if (!target.removeEffect(NkEffects.SUMIZOMI)) return false;
        var at = Targets.center(target);
        Fx.on(target, "hiden/sumi/hajike").pos(at).range(48).send();
        NkSounds.play(target, "hiden.sumi.hajike", 1F, 1F);
        Hit.by(who).damage(damage).from(at).knockback(0.2).plain().apply(target);
        for (LivingEntity t : Targets.sphere(who, target.level(), at, 2.4)) if (t != target) Hit.by(who).damage(damage * 0.5F).from(at).knockback(0.45).plain().apply(t);
        return true;
    }
}
