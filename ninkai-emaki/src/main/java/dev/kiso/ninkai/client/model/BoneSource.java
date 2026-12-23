package dev.kiso.ninkai.client.model;

import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import org.joml.Matrix4f;

/**
 * 「実体Yの骨Xは今どこにあるか」に答える窓口。レンダラ・FX・重ね着が、骨を動かしている仕組み（自作モデル/プレイヤーの骨格アニメ）を
 * 知らずに使えるようにする。登録は {@link BoneSources#register}。
 *
 * <p>行列は「骨の局所(px, 原点=支点) → モデル座標(px, docs/FORMATS.md §1)」。束縛姿勢の点 v を動かすには {@code out * (v - 支点)}。
 */
public interface BoneSource {
    /**
     * @param bone 骨名（自作モデルでは locators の名前も可）
     * @return この実体・この骨を知らなければ false（out は変えない）
     */
    boolean bone(Entity entity, String bone, float partial, Matrix4f out);

    /** モデル座標(px) → 実体の足元(補間済み)を原点とするワールド軸(ブロック)。既定はバニラ人型と同じ向き・大きさ */
    default void root(Entity entity, float partial, Matrix4f out) {
        float yaw = entity instanceof LivingEntity l ? Mth.rotLerp(partial, l.yBodyRotO, l.yBodyRot) : entity.getViewYRot(partial);
        float s = 0.9375F / 16F * (entity instanceof LivingEntity l ? l.getScale() : 1F);
        out.rotationY((180F - yaw) * Mth.DEG_TO_RAD).scale(s);
    }
}
