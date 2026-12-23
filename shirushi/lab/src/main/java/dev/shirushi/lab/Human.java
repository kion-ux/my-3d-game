package dev.shirushi.lab;

import dev.shirushi.engine.fx.FxActor;
import dev.shirushi.engine.gl.Tex;
import dev.shirushi.engine.hand.Mudra;
import dev.shirushi.engine.math.MathX;
import dev.shirushi.engine.model.SkinBody;
import dev.shirushi.engine.model.VertexSink;
import dev.shirushi.engine.rig.Animator;
import dev.shirushi.engine.rig.Clip;
import dev.shirushi.engine.rig.HumanRig;
import dev.shirushi.engine.rig.Pose;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3d;
import org.joml.Vector3f;

/** 検証用の人物。術者にも標的にもなる。 */
final class Human implements FxActor {
    /** プレイヤーの縮尺。Minecraftと同じ 15/16。 */
    static final float SCALE = 0.9375f / 16f;
    final Vector3d pos = new Vector3d();
    float yaw, pitch;
    final Pose pose = new Pose(HumanRig.SKELETON);
    final Animator anim = new Animator(HumanRig.SKELETON, 4);
    final SkinBody body = new SkinBody();
    final Tex skin;
    boolean first, visible = true;
    Mudra mudra;
    float mudraWeight = 1f;
    /** 印を結ぶ位置（胸の座標系 px）。 */
    final Vector3f sealCenter = new Vector3f(0, 20.5f, 8.2f);

    Human(Tex skin, double x, double y, double z, float yawDeg) { this.skin = skin; pos.set(x, y, z); yaw = yawDeg * MathX.DEG; }

    void play(Clip c, float fade) { anim.play(1, c, fade, 1f, true); }

    void update(float dt) { anim.update(dt); }

    void computePose() {
        pose.reset();
        // 休めの姿勢でも棒立ちに見えないよう、わずかに腕を開く
        pose.rotate("arm_r", 3, 0, 3).rotate("arm_l", -3, 0, -3);
        anim.evaluate(pose);
        pose.rot[HumanRig.HEAD].rotateX(pitch);
        pose.compute(new Matrix4f());
        if (mudra != null) mudra.apply(pose, new Matrix4f(), sealCenter, 1f, mudraWeight);
    }

    void emit(VertexSink out, int parts) { body.emit(out, pose, parts, 0xFFFFFFFF, 0, 0); }

    Matrix4f model(Vector3d cam) {
        return new Matrix4f().translation((float) (pos.x - cam.x), (float) (pos.y - cam.y), (float) (pos.z - cam.z)).rotateY(yaw).scale(SCALE);
    }

    private Vector3d world(Vector3f local, Vector3d out) {
        Vector3f p = new Quaternionf().rotationY(yaw).transform(new Vector3f(local).mul(SCALE));
        return out.set(pos.x + p.x, pos.y + p.y, pos.z + p.z);
    }

    @Override public boolean alive() { return true; }

    @Override public Vector3d point(Point p, Vector3d out) {
        Vector3f v = new Vector3f();
        switch (p) {
            case FEET -> { return out.set(pos); }
            case WAIST -> pose.world[HumanRig.HIPS].transformPosition(v.set(0, 13, 0));
            case CHEST -> pose.world[HumanRig.CHEST].transformPosition(v.set(0, 20, 0));
            case HEAD -> pose.world[HumanRig.HEAD].transformPosition(v.set(0, 28, 0));
            case MOUTH -> pose.world[HumanRig.HEAD].transformPosition(v.set(0, 25.5f, 4.2f));
            case HAND_R -> pose.world[HumanRig.HAND_R].transformPosition(v.set(-6, 12.5f, 0));
            case HAND_L -> pose.world[HumanRig.HAND_L].transformPosition(v.set(6, 12.5f, 0));
            case BACK -> pose.world[HumanRig.CHEST].transformPosition(v.set(0, 21, -3));
        }
        return world(v, out);
    }

    @Override public Vector3f look(Vector3f out) {
        return out.set(MathX.sin(yaw) * MathX.cos(pitch), -MathX.sin(pitch), MathX.cos(yaw) * MathX.cos(pitch));
    }

    @Override public float yaw() { return yaw; }

    @Override public float height() { return 1.8f; }

    @Override public float width() { return 0.6f; }

    @Override public boolean firstPerson() { return first; }
}
