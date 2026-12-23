package dev.kiso.ninkai.client.fx;

import net.minecraft.world.entity.Entity;

/**
 * {@link dev.kiso.ninkai.fx.FxBound} エンティティに追従するエフェクト。実体1つにつき {@link #create} が1回呼ばれる。
 */
@FunctionalInterface
public interface EntityFx<T extends Entity> {
    Instance create(T entity);

    interface Instance {
        /** 毎クライアントtick */
        void tick();

        /** 毎フレーム。粒子だけで足りるなら空でよい */
        default void render(FxDraw draw, float partial) {}

        /** 実体が消えた瞬間（着弾演出は通常サーバーからの Fx で出すので、ここは後始末だけ） */
        default void end() {}
    }
}
