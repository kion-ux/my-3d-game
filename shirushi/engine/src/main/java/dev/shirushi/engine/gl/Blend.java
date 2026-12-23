package dev.shirushi.engine.gl;

import static org.lwjgl.opengl.GL32C.*;

/** 合成方法。エフェクトの色は常に「アルファ乗算済み」で出力する。 */
public enum Blend {
    /** 不透明。 */
    OPAQUE,
    /** 乗算済みアルファ。a=0 なら加算、a=1 なら上書き。粒子も光もこれ一つで混ぜられる。 */
    PREMUL,
    /** 純粋な加算。 */
    ADD,
    /** 下の色を暗くする（影・焦げ跡）。出力色を掛ける。 */
    MULTIPLY;

    public void apply() {
        if (this == OPAQUE) { glDisable(GL_BLEND); return; }
        glEnable(GL_BLEND);
        glBlendEquation(GL_FUNC_ADD);
        switch (this) {
            case PREMUL -> glBlendFuncSeparate(GL_ONE, GL_ONE_MINUS_SRC_ALPHA, GL_ONE, GL_ONE_MINUS_SRC_ALPHA);
            case ADD -> glBlendFuncSeparate(GL_ONE, GL_ONE, GL_ZERO, GL_ONE);
            case MULTIPLY -> glBlendFuncSeparate(GL_ZERO, GL_SRC_COLOR, GL_ZERO, GL_ONE);
            default -> { }
        }
    }
}
