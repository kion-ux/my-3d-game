package dev.kiso.ninkai.client.anim.rig;

import java.util.Locale;
import org.joml.Matrix4f;
import org.joml.Quaternionf;

/**
 * 指の関節。{@code tools/anim/handrig.py} と同じ計算（片方を直したら必ず両方直す）。
 * 右手の局所座標: 原点=手首 / -Y=指先 / -Z=親指側 / -X=掌の向き。左手は X を反転した鏡像として描く側で扱う。
 */
public final class HandRig {
    private static final float[][] MCP = {{-0.22F, -0.55F, -0.62F}, {0.05F, -2.40F, -0.93F}, {0.10F, -2.52F, -0.30F}, {0.07F, -2.40F, 0.32F}, {0.00F, -2.14F, 0.90F}};
    private static final float[][] LEN = {{1.18F, 0.98F, 0.74F}, {1.05F, 0.68F, 0.54F}, {1.16F, 0.76F, 0.57F}, {1.07F, 0.70F, 0.54F}, {0.84F, 0.52F, 0.48F}};
    private static final float THUMB_SPLAY = 42F, THUMB_ROLL = -38F, RAD = (float) (Math.PI / 180.0);

    private HandRig() {}

    /** 頂点が付く骨。JSON の骨名1つに対応する */
    public record Bone(Kind kind, int finger, int joint, float t) {
        public enum Kind { ARM, WRIST, HAND, FINGER }

        private static final String[] NAMES = {"thumb", "index", "middle", "ring", "pinky"};

        public static Bone parse(String name) {
            if (name.equals("arm")) return new Bone(Kind.ARM, 0, 0, 0F);
            if (name.equals("hand")) return new Bone(Kind.HAND, 0, 0, 1F);
            int at = name.indexOf('@');
            float t = Float.parseFloat(name.substring(at + 1));
            if (name.startsWith("wrist")) return new Bone(Kind.WRIST, 0, 0, t);
            for (int f = 0; f < 5; f++) if (name.startsWith(NAMES[f])) return new Bone(Kind.FINGER, f, name.charAt(at - 1) - '0', t);
            throw new IllegalArgumentException(String.format(Locale.ROOT, "手の骨の名前が不正: %s", name));
        }
    }

    /** 関節 j を割合 t だけ曲げた局所行列を out へ右から掛ける */
    public static Matrix4f joint(int finger, int j, float[] shape, float t, Matrix4f out) {
        int o = finger * 4;
        if (finger == 0) {
            if (j == 0) {
                float[] c = MCP[0];
                return out.translate(c[0], c[1], c[2]).rotateX(-shape[0] * RAD).rotateY(shape[3] * RAD).rotateX(THUMB_SPLAY * RAD).rotateY(THUMB_ROLL * RAD);
            }
            float a = j == 1 ? shape[1] * 0.45F + shape[2] : shape[1];
            return out.translate(0, -LEN[0][j - 1], 0).rotateX(-a * t * RAD);
        }
        if (j == 0) {
            float[] c = MCP[finger];
            return out.translate(c[0], c[1], c[2]).rotateX(shape[o + 3] * RAD).rotateZ(-shape[o] * t * RAD);
        }
        return out.translate(0, -LEN[finger][j - 1], 0).rotateZ(-shape[o + j] * t * RAD);
    }

    /** 骨ごとの行列（右手の局所座標）。armRot は手首から見た前腕の向き */
    public static void palette(Bone[] bones, float[] shape, Quaternionf armRot, Matrix4f[] out) {
        Matrix4f[][] full = new Matrix4f[5][4];
        Quaternionf q = new Quaternionf();
        for (int f = 0; f < 5; f++) {
            full[f][0] = new Matrix4f();
            for (int j = 0; j < 3; j++) full[f][j + 1] = joint(f, j, shape, 1F, new Matrix4f(full[f][j]));
        }
        for (int i = 0; i < bones.length; i++) {
            Bone b = bones[i];
            switch (b.kind) {
                case ARM -> out[i].rotation(armRot);
                case WRIST -> out[i].rotation(q.set(armRot).slerp(new Quaternionf(), b.t));
                case HAND -> out[i].identity();
                case FINGER -> {
                    if (b.t >= 1F) out[i].set(full[b.finger][b.joint + 1]);
                    else joint(b.finger, b.joint, shape, b.t, out[i].set(full[b.finger][b.joint]));
                }
            }
        }
    }

    /** 自作モデルの指の骨用: 関節 j(0..2) の局所回転。左手は {@code left=true} */
    public static Quaternionf fingerRotation(int finger, int j, float[] shape, boolean left, Quaternionf out) {
        joint(finger, j, shape, 1F, new Matrix4f()).getNormalizedRotation(out);
        return left ? out.set(out.x, -out.y, -out.z, out.w) : out;
    }
}
