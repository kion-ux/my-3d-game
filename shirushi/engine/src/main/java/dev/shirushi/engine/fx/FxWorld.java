package dev.shirushi.engine.fx;

import org.joml.Vector3d;
import org.joml.Vector3f;

/** エフェクトから見た世界。Minecraft側とlab側がそれぞれ実装する。 */
public interface FxWorld {
    /** (x,y,z) の up 上から down 下までで最も高い足場の高さ。なければ NaN。 */
    double groundY(double x, double y, double z, double up, double down);

    /** from から dir（正規化済み）へ max まで。当たった距離、なければ -1。normal が非nullなら面の向きを入れる。 */
    double ray(Vector3d from, Vector3f dir, double max, Vector3f normal);

    /** 足元のブロックの代表色 0xRRGGBB。土煙や破片の色に使う。 */
    int groundColor(double x, double y, double z);

    /** その場所の明るさ（空と松明）。0..1 のRGB。発光しない煙や岩に掛ける。 */
    Vector3f light(double x, double y, double z, Vector3f out);

    /** 音。id は sounds.json の名前（"jutsu.enko.roar" など）。 */
    void sound(String id, double x, double y, double z, float volume, float pitch);

    /** 足元のブロックの見た目を持つ破片を飛ばす。 */
    void debris(double x, double y, double z, float vx, float vy, float vz, float size, float life);

    default boolean isWater(double x, double y, double z) { return false; }
}
