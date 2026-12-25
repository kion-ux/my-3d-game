package dev.kiso.ninkai.client.cloth;

/**
 * 布1枚の裁ち方。体の骨に留める点と、縦横の長さ、画像のどこを貼るか。単位は px（モデル座標。+X=本人の右、+Y=上、+Z=背）。
 * 外套・首巻の端・帯・鉢巻の尾は、どれもこれを書くだけで揺れる（docs/api/cloth.md）。
 */
public final class ClothSheet {
    final String bone;
    /** 骨の支点から見た、上の段の点。列の順 */
    final float[][] pins;
    final int rows;
    /** 列ごとの丈 */
    final float[] length;
    /** 段ごとの、隣の列までの幅（0..1 の段の割合から求める） */
    float topWide, hemWide, flare = 1F, hangTop, hangHem;
    /** 画像の中の範囲 0..1（表・裏） */
    float u0, v0, u1 = 1F, v1 = 1F, bu0, bv0, bu1 = 1F, bv1 = 1F;
    float thick = 0.24F, hem = 0.24F;
    float folds;
    float light = 1F;
    float phase;
    int fineU = 5, fineV;

    private ClothSheet(String bone, float[][] pins, int rows, float[] length) {
        this.bone = bone;
        this.pins = pins;
        this.rows = rows;
        this.length = length;
        fineV = (rows - 1) * 2 + 1;
        topWide = hangTop = hemWide = hangHem = span(pins) / Math.max(1, pins.length - 1);
    }

    private static float span(float[][] p) {
        float d = 0F;
        for (int i = 1; i < p.length; i++) d += (float) Math.sqrt(sq(p[i][0] - p[i - 1][0]) + sq(p[i][1] - p[i - 1][1]) + sq(p[i][2] - p[i - 1][2]));
        return d;
    }

    private static float sq(float v) {
        return v * v;
    }

    /**
     * 骨に留めた一枚布。
     *
     * @param bone 骨の名前（chest / head / hips など） @param pins 上の段を留める点（骨の支点からの px）。2〜5 点 @param rows 段の数。3〜14 @param length 丈(px)
     */
    public static ClothSheet of(String bone, float[][] pins, int rows, float length) {
        float[] l = new float[pins.length];
        java.util.Arrays.fill(l, length);
        return new ClothSheet(bone, pins, rows, l);
    }

    /** 細長い帯・首巻の端・鉢巻の尾。at の点から幅 width で垂れる。節は丈 4px ごとが目安 */
    public static ClothSheet strip(String bone, float x, float y, float z, float width, float length) {
        return of(bone, new float[][] {{x - width / 2, y, z}, {x + width / 2, y, z}}, Math.max(4, Math.min(14, Math.round(length / 3.4F) + 1)), length).fine(3).weight(1.15F);
    }

    /** 列ごとに丈を変える */
    public ClothSheet lengths(float... px) {
        System.arraycopy(px, 0, length, 0, length.length);
        return this;
    }

    /**
     * 裾へ広がる裁ち方。
     *
     * @param hem 裾での、列と列の間の布の幅(px) @param hang 風が無い時に落ち着く幅(px)。残りは襞になる @param flare 1=まっすぐ広がる。大きいほど裾で急に広がる @param folds 襞の数
     */
    public ClothSheet flare(float hem, float hang, float flare, float folds) {
        hemWide = hem;
        hangHem = hang;
        this.flare = flare;
        this.folds = folds;
        return this;
    }

    /** 画像の中の範囲（表、裏）。0..1 */
    public ClothSheet uv(float u0, float v0, float u1, float v1, float bu0, float bv0, float bu1, float bv1) {
        this.u0 = u0;
        this.v0 = v0;
        this.u1 = u1;
        this.v1 = v1;
        this.bu0 = bu0;
        this.bv0 = bv0;
        this.bu1 = bu1;
        this.bv1 = bv1;
        return this;
    }

    /** 布の厚み(px)と、裾を折り返した所の厚み */
    public ClothSheet thick(float px, float hem) {
        thick = px;
        this.hem = hem;
        return this;
    }

    /** 1=ふつう。小さいほど重く、風に流れにくい */
    public ClothSheet weight(float light) {
        this.light = light;
        return this;
    }

    /** はためきの癖。左右や二本の帯で違う値にする */
    public ClothSheet phase(float p) {
        phase = p;
        return this;
    }

    /** 横の細かさ（近くで描く時の列数） */
    public ClothSheet fine(int columns) {
        fineU = columns;
        return this;
    }

    float wide(float s) {
        return topWide + (hemWide - topWide) * (float) Math.pow(s, flare);
    }

    float hang(float s) {
        return Math.min(wide(s), hangTop + (hangHem - hangTop) * (float) Math.pow(s, 0.7));
    }

    ClothGrid grid() {
        ClothGrid g = new ClothGrid(pins.length, rows);
        g.phase = phase;
        g.light = light;
        return g;
    }
}
