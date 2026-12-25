package dev.kiso.ninkai.client.model;

import dev.kiso.ninkai.client.anim.clip.Clip;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import javax.annotation.Nullable;
import net.minecraft.resources.ResourceLocation;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * 焼き込み済みのモデル（不変）。{@code assets/ninkai/nk_models/**.json} 1個につき1つ。
 * 頂点は骨ごとの平らな配列に並べ、毎フレームの仕事を「行列を掛けて流すだけ」にする。座標はすべて「支点を引いた束縛姿勢の px」。
 */
public final class NkModel {
    /** 揺れ骨の設定。意味は docs/api/model.md の「揺れ骨」 */
    public record Dyn(float stiff, float damp, float grav, float drag, float wind, float limitX, float limitY, float limitZ, boolean collide, float air) {}

    /** 揺れ骨がめり込まないためのカプセル（束縛姿勢の px、骨に付いて動く） */
    public record Collider(int bone, Vector3f a, Vector3f b, float radius) {}

    /** 骨に固定した目印。骨と同じように位置を問い合わせられる */
    public record Locator(String name, int bone, Matrix4f local) {}

    /** 骨1本ぶんの面の束。面は大きい順に並ぶので、遠くでは前から必要な数だけ描けばよい */
    public static final class Geo {
        public final int quads;
        /** 重複を除いた頂点。面の並び順に初めて使われた順で入っている */
        final float[] verts;
        final int[] index;
        final float[] uv;
        /** 面法線 3/面。{@link #smooth} なら頂点法線 12/面 */
        final float[] normals;
        final boolean smooth;
        /** 着色枠の番号。-1=なし */
        final byte[] tint;
        /** 面が属する箱/板の見かけの大きさ(px)。降順 */
        final float[] size;
        /** 先頭から i+1 面を描くのに必要な頂点数 */
        final int[] vertsNeeded;
        /** 溶解エフェクトの模様座標（束縛姿勢の px を主軸へ投影） 8/面 */
        final short[] cell;

        Geo(int quads, float[] verts, int[] index, float[] uv, float[] normals, boolean smooth, byte[] tint, float[] size, int[] vertsNeeded, short[] cell) {
            this.quads = quads;
            this.verts = verts;
            this.index = index;
            this.uv = uv;
            this.normals = normals;
            this.smooth = smooth;
            this.tint = tint;
            this.size = size;
            this.vertsNeeded = vertsNeeded;
            this.cell = cell;
        }

        /** 大きさ min 以上の面の数 */
        int visible(float min) {
            if (quads == 0 || size[quads - 1] >= min) return quads;
            int lo = 0, hi = quads;
            while (lo < hi) {
                int mid = (lo + hi) >>> 1;
                if (size[mid] >= min) lo = mid + 1;
                else hi = mid;
            }
            return lo;
        }
    }

    public static final class Bone {
        public final String name;
        public final int index;
        /** 親の番号（必ず自分より小さい）。根は -1 */
        public final int parent;
        /** 束縛姿勢の支点(px) */
        public final float px, py, pz;
        /** 束縛姿勢の角度(度) */
        public final float rx, ry, rz;
        /** 親の支点から見た自分の支点 */
        final float ox, oy, oz;
        @Nullable public final Dyn dyn;
        /** 揺れ骨の先端の向き（骨の局所、単位ベクトル）と長さ(px) */
        final float tx, ty, tz, tailLength;
        Geo[] solid = NONE;
        Geo[] translucent = NONE;

        Bone(String name, int index, int parent, float[] pivot, float[] parentPivot, float[] rot, @Nullable Dyn dyn, Vector3f tail) {
            this.name = name;
            this.index = index;
            this.parent = parent;
            this.px = pivot[0];
            this.py = pivot[1];
            this.pz = pivot[2];
            this.rx = rot[0];
            this.ry = rot[1];
            this.rz = rot[2];
            this.ox = px - parentPivot[0];
            this.oy = py - parentPivot[1];
            this.oz = pz - parentPivot[2];
            this.dyn = dyn;
            float len = tail.length();
            if (len < 0.05F) {
                tail.set(0, -1, 0);
                len = 1F;
            }
            this.tailLength = Math.max(len, 0.5F);
            this.tx = tail.x / len;
            this.ty = tail.y / len;
            this.tz = tail.z / len;
        }
    }

    /** クリップの骨トラックをこのモデルの骨番号に結び付けたもの */
    static final class BoundClip {
        final Clip clip;
        final Clip.Bone[] tracks;

        BoundClip(Clip clip, NkModel model) {
            this.clip = clip;
            this.tracks = new Clip.Bone[model.bones.length];
            clip.bones.forEach((name, track) -> {
                int i = model.boneIndex(name);
                if (i >= 0) tracks[i] = track;
            });
        }
    }

    static final Geo[] NONE = {};

    public final ResourceLocation id;
    public final ResourceLocation texture;
    @Nullable public final ResourceLocation glow;
    /** 発光を加算で重ねる（炎・雷の衣向け）。既定は普通の重ね */
    public final boolean glowAdditive;
    /** nk_anims のどの場所のアニメを使うか（"fox" なら "attack" → "fox/attack"） */
    public final String anims;
    public final Bone[] bones;
    public final String[] tints;
    public final Map<String, Locator> locators;
    public final List<Collider> colliders;
    /** 束縛姿勢の外接箱(px) */
    public final Vector3f min, max;
    public final int quadCount;
    public final int cubeCount;
    public final boolean hasTranslucent;
    /** 揺れ骨と、揺れ骨に挟まれた骨（親が先） */
    final int[] simBones;
    private final Map<String, Integer> index = new LinkedHashMap<>();
    private final Map<Clip, BoundClip> bound = new IdentityHashMap<>();

    NkModel(ResourceLocation id, ResourceLocation texture, @Nullable ResourceLocation glow, boolean glowAdditive, String anims, Bone[] bones, String[] tints,
            Map<String, Locator> locators, List<Collider> colliders, Vector3f min, Vector3f max, int quadCount, int cubeCount) {
        this.id = id;
        this.texture = texture;
        this.glow = glow;
        this.glowAdditive = glowAdditive;
        this.anims = anims;
        this.bones = bones;
        this.tints = tints;
        this.locators = locators;
        this.colliders = colliders;
        this.min = min;
        this.max = max;
        this.quadCount = quadCount;
        this.cubeCount = cubeCount;
        boolean translucentAny = false;
        for (Bone b : bones) {
            index.put(b.name, b.index);
            translucentAny |= b.translucent.length > 0;
        }
        this.hasTranslucent = translucentAny;
        this.simBones = simulated(bones);
    }

    private static int[] simulated(Bone[] bones) {
        boolean[] under = new boolean[bones.length]; // 祖先に揺れ骨がある
        boolean[] above = new boolean[bones.length]; // 子孫に揺れ骨がある
        for (Bone b : bones) under[b.index] = b.parent >= 0 && (under[b.parent] || bones[b.parent].dyn != null);
        for (int i = bones.length - 1; i >= 0; i--) {
            if (bones[i].parent >= 0 && (above[i] || bones[i].dyn != null)) above[bones[i].parent] = true;
        }
        int n = 0;
        int[] out = new int[bones.length];
        for (Bone b : bones) if (b.dyn != null || under[b.index] && above[b.index]) out[n++] = b.index;
        return java.util.Arrays.copyOf(out, n);
    }

    /** @return 骨番号。無ければ -1 */
    public int boneIndex(String name) {
        Integer i = index.get(name);
        return i == null ? -1 : i;
    }

    public boolean hasBone(String name) {
        return index.containsKey(name);
    }

    public int tintIndex(String slot) {
        for (int i = 0; i < tints.length; i++) if (tints[i].equals(slot)) return i;
        return -1;
    }

    /** 外接箱の一番遠い角までの距離(px)。カリング用 */
    public float radius() {
        float x = Math.max(Math.abs(min.x), Math.abs(max.x)), y = Math.max(Math.abs(min.y), Math.abs(max.y)), z = Math.max(Math.abs(min.z), Math.abs(max.z));
        return (float) Math.sqrt(x * x + y * y + z * z);
    }

    BoundClip bind(Clip clip) {
        return bound.computeIfAbsent(clip, c -> new BoundClip(c, this));
    }

    /** 度のオイラー角(X→Y→Z の順に掛かる) → 四元数 */
    public static Quaternionf euler(float x, float y, float z, Quaternionf out) {
        float r = (float) (Math.PI / 180.0);
        return out.rotationZYX(z * r, y * r, x * r);
    }
}
