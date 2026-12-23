package dev.kiso.ninkai.fx;

import net.minecraft.resources.ResourceLocation;

/**
 * 見た目がすべて FX で作られるエンティティ（術の弾・領域・竜など）が実装する。
 * クライアントは {@link #fxKind()} をキーに {@code client.fx.EntityFx} を引き、生成〜消滅まで追従描画する。
 */
public interface FxBound {
    ResourceLocation fxKind();

    default float fxScale() { return 1F; }

    default int fxColor() { return -1; }

    /** 種類ごとに自由に使う数値（溜め率など）。同期されていること */
    default float fxParam() { return 0F; }
}
