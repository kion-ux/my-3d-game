package dev.kiso.ninkai.client.fx;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.MultiBufferSource;

/** 演出の1部品。寿命があり、毎tick進み、毎フレーム描かれる。ふつうは {@link FxContext} の便利メソッド経由で作る。 */
public abstract class FxNode {
    /** 経過tick */
    public int age;
    /** 寿命(tick)。負なら {@link #kill} まで続く */
    public int life;
    /** 現れるまでの遅れ(tick) */
    int delay;
    boolean dead;

    protected FxNode(int life) {
        this.life = life;
    }

    protected void tick() {}

    /** @param age 小数つきの経過tick */
    protected void render(FxDraw d, float age) {}

    /** 不透明なモデル（破片・龍頭の芯など）。ps はカメラ相対、バニラの明るさと霧で描かれる */
    protected void solid(PoseStack ps, MultiBufferSource buffers, FxDraw d, float partial) {}

    public void kill() {
        dead = true;
    }

    public boolean alive() {
        return !dead;
    }
}
