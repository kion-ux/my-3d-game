package dev.kiso.ninkai.client.anim.human;

import org.joml.Quaternionf;
import org.joml.Vector3f;

/** 一人称の両腕1フレーム分。座標は視点座標(px, +X右 +Y上 -Z前方)。pos=手首、rot の -Y が腕の先 */
public final class FpFrame {
    public final Vector3f[] pos = {new Vector3f(), new Vector3f()};
    public final Quaternionf[] rot = {new Quaternionf(), new Quaternionf()};
    /** 拳に対する持ち物の傾き */
    public final Quaternionf[] item = {new Quaternionf(), new Quaternionf()};
    /** 待機の位置から離れて「使っている」度合い 0..1。1に近いほどバニラの持ち物を隠す */
    public final float[] busy = new float[2];
    /** 腕を画面外へ下げる度合い */
    public float hidden;
    public final Vector3f camRot = new Vector3f(), camPos = new Vector3f();
}
