package dev.kiso.ninkai.client.gui.kit;

/**
 * {@code textures/gui/kit.png} の中の絵1枚。大きさは GUI 単位（絵の4画素 = 1）。
 *
 * @param mask true なら墨の型（描く時に色を掛け、進み具合で滲ませられる）。false なら和紙や木など色つきの絵
 */
public record Sprite(float u0, float v0, float u1, float v1, float w, float h, boolean mask, float left, float top, float right, float bottom) {
    static final Sprite MISSING = new Sprite(0, 0, 0, 0, 16, 16, true, 0, 0, 0, 0);
}
