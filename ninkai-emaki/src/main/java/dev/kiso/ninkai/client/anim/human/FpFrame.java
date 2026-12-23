package dev.kiso.ninkai.client.anim.human;

import org.joml.Quaternionf;
import org.joml.Vector3f;

/** 一人称の両手1フレーム分。座標は視点座標(px, +X右 +Y上 -Z前方) */
public final class FpFrame {
    public final Vector3f[] pos = {new Vector3f(), new Vector3f()};
    public final Quaternionf[] rot = {new Quaternionf(), new Quaternionf()};
    public final float[][] fingers = {new float[20], new float[20]};
    /** 待機の位置から離れて「使っている」度合い 0..1。1に近いほどバニラの持ち物を隠す */
    public final float[] busy = new float[2];
    /** 手を画面外へ下げる度合い */
    public float hidden;
    /** 握る形の時に持ち物を手に付ける度合い */
    public final boolean[] grip = new boolean[2];
    public final Vector3f camRot = new Vector3f(), camPos = new Vector3f();
}
