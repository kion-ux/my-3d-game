package dev.shirushi.engine.fx;

import org.joml.Vector3d;
import org.joml.Vector3f;

/** 術者や標的。位置は描画時点に補間された値を返す。 */
public interface FxActor {
    enum Point { FEET, WAIST, CHEST, HEAD, MOUTH, HAND_R, HAND_L, BACK }

    boolean alive();

    Vector3d point(Point p, Vector3d out);

    /** 視線（正規化）。 */
    Vector3f look(Vector3f out);

    /** 体の向き[rad]。0 で +Z を向く。Minecraftの yaw とは符号が逆。 */
    float yaw();

    float height();

    float width();

    /** 自分自身を一人称で見ているか。口元や手元の演出を画面の邪魔にならない位置へずらす判断に使う。 */
    default boolean firstPerson() { return false; }
}
