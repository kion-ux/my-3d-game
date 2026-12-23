package dev.shirushi.engine.fx;

import org.joml.Vector3d;

/** エフェクトが頼れる外側の機能。 */
public interface FxHost {
    FxWorld world();

    ScreenFx screen();

    /** 別のエフェクトを追加する。 */
    void spawn(Fx fx);

    double cameraDistance(Vector3d p);
}
