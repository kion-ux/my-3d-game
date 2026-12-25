package dev.kiso.ninkai.client.model;

import net.minecraft.util.Mth;

/**
 * 人型の手続き歩行。肘・膝・腰・胸まで使った歩き、座り、泳ぎ、落下、腕振り攻撃を作る。
 * 専用のクリップが再生されている間は、その重みの分だけ引っ込む。
 */
public final class NkGait implements NkProcedural {
    private final boolean hasIdle;
    private float phase, move, sit, swim, fall, crouch;

    /** @param hasIdle 待機クリップがあるか（無ければ呼吸も手続きで作る） */
    public NkGait(boolean hasIdle) {
        this.hasIdle = hasIdle;
    }

    @Override
    public void apply(NkModelInstance m, NkMotion s, double time, float dt) {
        float k = 1F - (float) Math.exp(-dt / 2F), speed = s.speed / Math.max(s.scale, 0.05F), abs = Math.abs(speed);
        float busy = m.animator.fullBody();
        move += (Mth.clamp(abs / 0.11F, 0F, 1.6F) * (s.sitting || s.inWater || !s.onGround ? 0F : 1F) - move) * k;
        sit += ((s.sitting ? 1F : 0F) - sit) * k;
        swim += ((s.inWater && !s.onGround ? 1F : 0F) - swim) * k;
        fall += ((!s.onGround && !s.inWater && !s.sitting && s.vertical < -0.2F ? 1F : 0F) - fall) * k;
        boolean own = NkHumanoidPose.moving(m); // 歩き・宙・しゃがみは体のクリップが作っている
        if (own) move = fall = 0F;
        crouch += ((s.crouching && !own ? 1F : 0F) - crouch) * k;
        // 歩幅は速さとともに伸びる（足の回転だけが速くならないように）
        float stride = 1.35F + Math.min(abs, 0.5F) * 3.2F;
        phase += speed * dt / stride * Mth.TWO_PI;
        float free = 1F - Math.max(busy, m.animator.locomotion().stateWeight());
        if (free < 0.01F) return;
        int hips = m.bone("hips"), torso = m.bone("torso"), chest = m.bone("chest"), head = m.bone("head");
        int armR = m.bone("arm_r"), armL = m.bone("arm_l"), foreR = m.bone("forearm_r"), foreL = m.bone("forearm_l");
        int legR = m.bone("leg_r"), legL = m.bone("leg_l"), shinR = m.bone("shin_r"), shinL = m.bone("shin_l");

        float walk = Math.min(move, 1F) * free, run = Mth.clamp((abs - 0.16F) / 0.14F, 0F, 1F) * walk;
        if (walk > 0.01F) {
            float sin = Mth.sin(phase), cos = Mth.cos(phase), swing = Mth.lerp(run, 27F, 46F) * walk;
            leg(m, legR, shinR, phase, swing, run, walk);
            leg(m, legL, shinL, phase + Mth.PI, swing, run, walk);
            m.offset(hips, 0F, (Math.abs(cos) - 0.72F) * Mth.lerp(run, 0.55F, 1.1F) * walk, 0F);
            m.rotate(hips, 0F, sin * 5F * walk, cos * 1.6F * walk);
            m.rotate(torso, -(3F + 11F * run) * walk, -sin * 5F * walk, 0F);
            m.rotate(chest, -(1F + 5F * run) * walk, -sin * 7F * walk, -cos * 1.2F * walk);
            m.rotate(head, (3F + 14F * run) * walk, sin * 7F * walk, 0F);
            float arms = Mth.lerp(run, 24F, 40F) * walk;
            m.rotate(armR, -sin * arms - 4F * walk, 0F, (4F + 3F * run) * walk);
            m.rotate(armL, sin * arms - 4F * walk, 0F, -(4F + 3F * run) * walk);
            m.rotate(foreR, (14F + 46F * run - sin * 9F) * walk, 0F, 0F);
            m.rotate(foreL, (14F + 46F * run + sin * 9F) * walk, 0F, 0F);
        }
        if (!hasIdle) { // 呼吸
            float b = Mth.sin((float) (time * 0.085)) * free;
            m.rotate(chest, b * 1.3F, 0F, 0F);
            m.rotate(head, -b * 1.0F, 0F, 0F);
            m.rotate(armR, b * 1.1F, 0F, (3F + b) * (1F - walk) * free);
            m.rotate(armL, b * 1.1F, 0F, -(3F + b) * (1F - walk) * free);
            m.rotate(foreR, (9F + b * 2F) * (1F - walk) * free, 0F, 0F);
            m.rotate(foreL, (9F + b * 2F) * (1F - walk) * free, 0F, 0F);
        }
        float sitting = sit * free;
        if (sitting > 0.01F) {
            m.setRotation(legR, 82F, 0F, 0F, sitting);
            m.setRotation(legL, 82F, 0F, 0F, sitting);
            m.rotate(legR, 0F, -14F * sitting, 0F);
            m.rotate(legL, 0F, 14F * sitting, 0F);
            m.setRotation(shinR, -78F, 0F, 0F, sitting);
            m.setRotation(shinL, -78F, 0F, 0F, sitting);
            m.rotate(armR, 26F * sitting, 0F, 0F);
            m.rotate(armL, 26F * sitting, 0F, 0F);
            m.rotate(foreR, 30F * sitting, 0F, 0F);
            m.rotate(foreL, 30F * sitting, 0F, 0F);
        }
        float swimming = swim * free;
        if (swimming > 0.01F) {
            float a = (float) time * 0.32F, b = Mth.sin(a);
            m.rotate(legR, b * 22F * swimming, 0F, 0F);
            m.rotate(legL, -b * 22F * swimming, 0F, 0F);
            m.rotate(shinR, (-18F + b * 14F) * swimming, 0F, 0F);
            m.rotate(shinL, (-18F - b * 14F) * swimming, 0F, 0F);
            float c = Mth.sin(a * 0.6F);
            m.rotate(armR, (35F + c * 16F) * swimming, 0F, (38F + c * 26F) * swimming);
            m.rotate(armL, (35F + c * 16F) * swimming, 0F, -(38F + c * 26F) * swimming);
            m.rotate(torso, -10F * swimming, 0F, 0F);
        }
        float falling = fall * free;
        if (falling > 0.01F) {
            float w = Mth.sin((float) time * 0.9F) * 6F;
            m.rotate(armR, (10F + w) * falling, 0F, (82F + w) * falling);
            m.rotate(armL, (10F - w) * falling, 0F, -(82F - w) * falling);
            m.rotate(legR, 24F * falling, 0F, 0F);
            m.rotate(shinR, -46F * falling, 0F, 0F);
            m.rotate(legL, -8F * falling, 0F, 0F);
            m.rotate(shinL, -20F * falling, 0F, 0F);
        }
        float low = crouch * free;
        if (low > 0.01F) {
            m.offset(hips, 0F, -2.6F * low, 0.8F * low);
            m.rotate(torso, -24F * low, 0F, 0F);
            m.rotate(head, 20F * low, 0F, 0F);
            for (int i = 0; i < 2; i++) {
                m.rotate(i == 0 ? legR : legL, 46F * low, 0F, 0F);
                m.rotate(i == 0 ? shinR : shinL, -78F * low, 0F, 0F);
            }
        }
        float a = s.attack;
        if (a > 0F && !(own && m.animator.armed()) && !m.animator.busy()) { // クリップの無い敵のための振り下ろし
            float hit = Mth.sin(Mth.sqrt(a) * Mth.PI), wind = Mth.sin(Math.min(a * 3F, 1F) * Mth.PI);
            m.rotate(chest, -8F * hit, (28F * hit - 12F * wind) * free, 0F);
            m.rotate(armR, (62F * hit + 70F * wind) * free, 0F, 0F);
            m.rotate(foreR, (18F + 46F * wind) * free, 0F, 0F);
        }
    }

    /** 接地している間は伸び、戻す間は膝を畳んで前へ運ぶ */
    private static void leg(NkModelInstance m, int leg, int shin, float phase, float swing, float run, float walk) {
        float sin = Mth.sin(phase), lift = Math.max(0F, Mth.cos(phase));
        m.rotate(leg, sin * swing + 6F * walk + 10F * run, 0F, 0F);
        m.rotate(shin, -(7F * walk + lift * Mth.lerp(run, 38F, 84F) * walk), 0F, 0F);
    }
}
