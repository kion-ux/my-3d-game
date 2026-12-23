package dev.kiso.ninkai.combat;

import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

/** 術が「どこから出るか」。サーバーは骨の位置を知らないので、体格と視線から手・口の位置を求める。両サイドで使える。 */
public enum Hands {
    /** 右手の先 */
    RIGHT(0.34, -0.30, 0.62),
    LEFT(-0.34, -0.30, 0.62),
    /** 両手を合わせた前 */
    BOTH(0, -0.28, 0.70),
    /** 口元（息・吐く術） */
    MOUTH(0, -0.10, 0.45),
    /** 掲げた手の上 */
    ABOVE(0.1, 0.75, 0.15),
    /** 胸の前 */
    CHEST(0, -0.45, 0.45);

    private final double side, up, forward;

    Hands(double side, double up, double forward) {
        this.side = side;
        this.up = up;
        this.forward = forward;
    }

    public Vec3 of(LivingEntity who) {
        return of(who, 1F);
    }

    /** 描画用に補間した位置 */
    public Vec3 of(LivingEntity who, float partial) {
        return at(who.getEyePosition(partial), who.getViewXRot(partial), who.getViewYRot(partial), who.getBbHeight() / 1.8);
    }

    private Vec3 at(Vec3 eye, float xRot, float yRot, double size) {
        // 真上・真下を向いた時に手が背中へ回らないよう、上下の追従は半分にする
        Vec3 fwd = Vec3.directionFromRotation(this == ABOVE ? 0 : Mth.clamp(xRot, -75, 75) * 0.85F, yRot);
        Vec3 right = new Vec3(-Mth.cos(yRot * Mth.DEG_TO_RAD), 0, -Mth.sin(yRot * Mth.DEG_TO_RAD));
        return eye.add(fwd.scale(forward * size)).add(right.scale(side * size)).add(0, up * size, 0);
    }
}
