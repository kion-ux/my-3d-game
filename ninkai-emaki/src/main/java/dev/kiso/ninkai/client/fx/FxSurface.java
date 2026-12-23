package dev.kiso.ninkai.client.fx;

/**
 * 地形に沿って広がる面（氾濫の水面・砂の津波・熔岩流・渦）の形。戦闘側の JutsuWave などがこれを実装すれば、
 * {@link FxDraw#surface} がそのまま滑らかな面として描く。格子の交点ごとに高さを返す。
 */
public interface FxSurface {
    int cols();

    int rows();

    /** 格子 (0,0) のワールド座標 */
    double originX();

    double originZ();

    /** 1格子の幅（ブロック） */
    default float cell() { return 1F; }

    /** 格子点のワールドX。道に沿って曲がる波のように、升目が軸に揃わない面はこの2つを差し替える（origin は使われない） */
    default double x(int i, int j) { return originX() + i * cell(); }

    default double z(int i, int j) { return originZ() + j * cell(); }

    /** 面の高さ（ワールドY）。無い所は NaN */
    double height(int i, int j, float partial);

    /** その点の厚み（0で縁として欠ける）。1以上で十分に濃い */
    default float depth(int i, int j, float partial) { return 1F; }

    /** 泡・白波・赤熱の量 0..1 */
    default float foam(int i, int j, float partial) { return 0F; }

    /** 流れの向き（1tickあたりのブロック） */
    default float flowX(int i, int j) { return 0F; }

    default float flowZ(int i, int j) { return 0F; }
}
