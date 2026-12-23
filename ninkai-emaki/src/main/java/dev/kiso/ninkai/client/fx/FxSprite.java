package dev.kiso.ninkai.client.fx;

/**
 * エフェクト画像1枚（フリップブック）への取っ手。{@link FxTextures#sprite} で名前から得る。
 * 取っ手は読み直しても同じ物なので、static final に置いてよい。画像が無い時は柔らかい光で代用される。
 */
public final class FxSprite {
    public final String name;
    boolean ready;
    int frames = 1;
    float fps = 20;
    boolean loop;
    boolean color;
    boolean pixel;
    /** 1コマの縦横比（横/縦） */
    float aspect = 1;
    /** 全コマに共通する余白を除いた範囲（0..1）。塗り面積を減らすため、板もこの範囲だけ描く */
    float tx0, ty0, tx1 = 1, ty1 = 1;
    float[] u0 = {0}, v0 = {0}, u1 = {1}, v1 = {1};
    int[] layer = {0};

    FxSprite(String name) {
        this.name = name;
    }

    public boolean ready() {
        return ready;
    }

    public int frames() {
        return frames;
    }

    public boolean loops() {
        return loop;
    }

    /** 等倍再生の長さ(tick) */
    public float ticks() {
        return frames / fps * 20F;
    }

    int wrap(int frame) {
        return loop ? Math.floorMod(frame, frames) : Math.max(0, Math.min(frames - 1, frame));
    }
}
