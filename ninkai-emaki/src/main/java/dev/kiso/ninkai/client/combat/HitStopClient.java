package dev.kiso.ninkai.client.combat;

import dev.kiso.ninkai.client.anim.human.HumanAnimator;
import dev.kiso.ninkai.combat.CombatState;
import dev.kiso.ninkai.combat.net.HitStopPayload;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

/**
 * ヒットストップの見た目。人型の単発の動きは {@link HumanAnimator#halt} で止まる。ほかのアニメを再生する側は {@link #timeScale} を時計に掛ける。
 * バニラの描画（歩き・呼吸）はこちらの mixin が止める。
 */
public final class HitStopClient {
    private HitStopClient() {}

    public static void handle(HitStopPayload p) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || !(mc.level.getEntity(p.entityId()) instanceof LivingEntity e)) return;
        CombatState s = CombatState.of(e);
        long until = mc.level.getGameTime() + p.ticks();
        if (until <= s.hitstopUntil) return;
        s.hitstopUntil = until;
        HumanAnimator a = HumanAnimator.peek(e);
        if (a != null) a.halt(p.ticks());
    }

    /** アニメの進む速さ。止まっている間は 0（ほんのわずかに動かしたければ呼び出し側で max を取る） */
    public static float timeScale(LivingEntity e) {
        return CombatState.stiff(e) ? 0F : 1F;
    }

    /** 止まっている間の体の細かい震え（ブロック）。凍結中は震えない */
    public static Vec3 shake(LivingEntity e, float partial) {
        CombatState s = CombatState.get(e);
        if (s == null || e == Minecraft.getInstance().player && Minecraft.getInstance().options.getCameraType().isFirstPerson()) return Vec3.ZERO;
        float left = s.hitstopUntil - e.level().getGameTime() - partial;
        if (left <= 0 || left > 16) return Vec3.ZERO; // 長く縫い止められた体（言霊など）は、終わり際まで震えない
        double t = (e.level().getGameTime() + partial) * 2.6;
        double a = Math.min(0.055, 0.014 * left) * Mth.clamp(e.getBbWidth() / 0.6, 0.7, 2.5);
        return new Vec3(Math.sin(t * 2.1) * a, 0, Math.cos(t * 1.7) * a);
    }
}
