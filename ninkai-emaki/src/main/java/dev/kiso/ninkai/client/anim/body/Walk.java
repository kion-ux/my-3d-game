package dev.kiso.ninkai.client.anim.body;

import dev.kiso.ninkai.client.anim.rig.Pose;
import dev.kiso.ninkai.client.anim.rig.Rig;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import org.joml.Quaternionf;

/** バニラの棒のような足の振りに、膝・肘・腰・胸を足して歩きにする */
public final class Walk {
    private static final Quaternionf Q = new Quaternionf();

    private Walk() {}

    /** 歩いている度合い 0..1 */
    public static float amount(LivingEntity e, float partial) {
        if (e.isPassenger() || e.isVisuallySwimming() || e.isFallFlying() || e.isSleeping()) return 0F;
        return Mth.clamp(e.walkAnimation.speed(partial) * 3F, 0F, 1F);
    }

    /** @param w 強さ @param arms 腕を曲げてよい度合い */
    public static void apply(LivingEntity e, Pose p, float partial, float w, float arms) {
        if (w <= 0.01F || e.isPassenger() || e.isVisuallySwimming() || e.isFallFlying()) return;
        float a = Math.min(1F, e.walkAnimation.speed(partial)), t = e.walkAnimation.position(partial) * 0.6662F, cos = Mth.cos(t), k = w * Mth.DEG_TO_RAD;
        for (int h = 0; h < 2; h++) {
            float ph = h == 0 ? t : t + Mth.PI, s = Mth.sin(ph);
            // 足が前へ運ばれている間だけ膝を畳む。踵が着く頃には伸び、体重が乗ると少し沈む
            float carry = Math.max(0F, s), knee = (carry * carry * 26F + carry * 44F + 7F * Math.max(0F, -s)) * a + 5F * a;
            p.rot[h == 0 ? Rig.LEG_R : Rig.LEG_L].slerp(Q.identity(), 0.2F * Math.min(1F, w) * a); // バニラの振りは開きすぎる
            p.rot[h == 0 ? Rig.LEG_R : Rig.LEG_L].rotateX(carry * 13F * a * k);
            p.rot[h == 0 ? Rig.SHIN_R : Rig.SHIN_L].rotateX(-knee * k);
            p.rot[h == 0 ? Rig.FOREARM_R : Rig.FOREARM_L].rotateX((13F + 24F * a - 10F * Mth.cos(ph) * a) * k * arms);
            p.rot[h == 0 ? Rig.ARM_R : Rig.ARM_L].premul(Q.rotationZ((h == 0 ? 1F : -1F) * 3F * a * k * arms));
        }
        // 前へ出る足の側の腰が前へ、胸は逆へ
        p.rot[Rig.HIPS].premul(Q.rotationYXZ(-cos * 7F * a * k, 0F, Mth.sin(t) * 2.2F * a * k));
        p.rot[Rig.TORSO].premul(Q.rotationY(cos * 8F * a * k));
        p.rot[Rig.CHEST].premul(Q.rotationYXZ(cos * 9F * a * k * arms, 0F, -Mth.sin(t) * 2.4F * a * k));
        p.rot[Rig.HEAD].premul(Q.rotationY(-cos * 10F * a * k));
    }
}
