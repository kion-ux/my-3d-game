package dev.kiso.ninkai.client.model;

import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Pose;

/** 実体の動きを、アニメが使いやすい形にならしたもの。描画のたびに {@link #sample} で更新される。モデルだけを飾る時は値を直接入れてよい。 */
public final class NkMotion {
    /** 水平の速さ(ブロック/tick)。後ろ向きに歩いている時は負 */
    public float speed;
    /** 体から見た横移動(ブロック/tick、+=右) */
    public float strafe;
    public float vertical;
    /** 体の旋回(度/tick、+=左) */
    public float turn;
    /** 体に対する頭の向き(度、FORMATS の符号: yaw +=左 / pitch +=上) */
    public float headYaw, headPitch;
    public boolean onGround = true, inWater, sitting, sleeping, crouching;
    /** 0..1。バニラの腕振り */
    public float attack;
    /** 0..1。死んでからの進み具合 */
    public float death;
    public float scale = 1F;
    private float lastYaw = Float.NaN;

    void sample(Entity e, float bodyYaw, float partial, float dt) {
        float k = dt <= 0F ? 0F : 1F - (float) Math.exp(-dt / 1.6F);
        double dx = e.getX() - e.xo, dz = e.getZ() - e.zo, dy = e.getY() - e.yo;
        if (dx * dx + dz * dz > 25) dx = dz = 0; // 瞬間移動を「走った」とみなさない
        float r = bodyYaw * Mth.DEG_TO_RAD, sin = Mth.sin(r), cos = Mth.cos(r);
        boolean ride = e.isPassenger();
        float forward = ride ? 0F : (float) (-sin * dx + cos * dz), side = ride ? 0F : (float) (-cos * dx - sin * dz);
        float flat = ride ? 0F : (float) Math.sqrt(dx * dx + dz * dz);
        speed += ((forward < -0.35F * flat ? -flat : flat) - speed) * k;
        strafe += (side - strafe) * k;
        vertical += ((float) (ride ? 0 : Mth.clamp(dy, -4, 4)) - vertical) * k;
        if (!Float.isNaN(lastYaw) && dt > 0.001F) turn += (Mth.clamp(-Mth.wrapDegrees(bodyYaw - lastYaw) / Math.max(dt, 0.05F), -40F, 40F) - turn) * (1F - (float) Math.exp(-dt / 2.5F));
        lastYaw = bodyYaw;
        onGround = e.onGround();
        inWater = e.isInWater();
        sitting = ride && e.getVehicle() != null && e.getVehicle().shouldRiderSit();
        crouching = e.isCrouching();
        if (e instanceof LivingEntity l) {
            sleeping = l.hasPose(Pose.SLEEPING);
            attack = l.getAttackAnim(partial);
            death = l.deathTime > 0 ? Math.min((l.deathTime + partial - 1F) / 20F, 1F) : 0F;
            scale = l.getScale();
            headYaw = Mth.clamp(-Mth.wrapDegrees(Mth.rotLerp(partial, l.yHeadRotO, l.yHeadRot) - bodyYaw), -90F, 90F);
        } else {
            headYaw = 0F;
        }
        headPitch = Mth.clamp(-e.getViewXRot(partial), -80F, 80F);
    }
}
