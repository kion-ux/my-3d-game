package dev.kiso.ninkai.client.fx;

import net.minecraft.world.entity.Entity;

/**
 * 骨の現在位置を返すもの（人型アニメータ・モデルエンジンが実装する）。{@link FxAnchor#addSource} で登録する。
 * 自分の一人称の手なら {@code out.view=true} の視点座標、それ以外はワールド座標を書き、答えられない時は false。
 * 骨の名前は FORMATS.md の人型骨格＋ {@code palms}（合わせた掌の間）{@code mouth}（口元）{@code eyes}。
 */
@FunctionalInterface
public interface BoneSource {
    boolean bone(Entity entity, String bone, float partial, FxPose out);
}
