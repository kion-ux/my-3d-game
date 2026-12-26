package dev.kiso.ninkai.client.model;

import java.lang.ref.WeakReference;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;
import javax.annotation.Nullable;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * モデル1体ぶんの状態（姿勢・アニメ・揺れ・見た目）。実体・ブロック・手持ちごとに1つ作って使い回す。
 * 描き方は {@link NkDraw#model}、時間を進めるのは {@link #update}。どちらも各レンダラの土台が呼ぶので、普通は見た目の欄と {@link #animator} だけ触ればよい。
 */
public final class NkModelInstance {
    /** 消える/現れる時の模様 */
    public enum Dissolve {
        /** 墨に溶ける（既定） */ INK(0x141318, 0.35F),
        /** 火の粉になって燃え尽きる */ EMBER(0xFF7A1E, 1F),
        /** 白煙（口寄せ） */ SMOKE(0xF3EFE4, 0.8F),
        /** チャクラの青い光 */ CHAKRA(0x6FD0FF, 1F),
        /** 影に沈む */ SHADOW(0x2A1840, 0.2F),
        /** 砂になって崩れる */ SAND(0xD8B87A, 0.5F);

        final int color;
        /** 縁が光を無視して光る割合 */
        final float glow;

        Dissolve(int color, float glow) {
            this.color = color;
            this.glow = glow;
        }
    }

    private final ResourceLocation id;
    @Nullable private NkModel model;
    private int generation = -1;
    public final NkAnimator animator = new NkAnimator(this);
    public final NkMotion motion = new NkMotion();
    /** 実体からもこちらを引くので、弱参照にして互いに居残らないようにする */
    private WeakReference<Entity> entity = new WeakReference<>(null);

    // 見た目
    /** 全体に掛ける色 ARGB。A&lt;255 で半透明の幽霊描画になる */
    public int color = 0xFFFFFFFF;
    /** 発光の強さ 0..1（明滅させてよい） */
    public float glow = 1F;
    /** 0=完全に見える … 1=消えた */
    public float dissolve;
    public Dissolve dissolveStyle = Dissolve.INK;
    /** 模様の広がる向き: 0=一様に / 1=足元から消える / -1=頭から消える */
    public float dissolveSweep = 0.6F;
    /** 差し替えの絵（色違い）。null ならモデルの既定 */
    @Nullable public ResourceLocation texture;
    @Nullable public ResourceLocation glowTexture;
    /** 付呪の光を重ねる */
    public boolean foil;
    private final Map<String, Integer> tintBySlot = new HashMap<>();
    int[] tints = {};
    private final Set<String> hiddenNames = new HashSet<>();
    boolean[] hidden = {};

    // 姿勢
    Quaternionf[] rot = {};
    Vector3f[] pos = {};
    Vector3f[] scl = {};
    /** 骨 → モデル座標(px)。1骨 12要素（列優先 3x3 ＋ 平行移動） */
    float[] global = {};
    private boolean[] external = {};
    private boolean anyExternal;
    private float[] externalMatrix = {};
    private NkSprings springs;
    /** 揺れ骨を計算するか */
    public boolean springsEnabled = true;

    // 時間と場所
    private double time = Double.NaN;
    private int updatedFrame = -1;
    private long lastUse;
    private boolean placed;
    private double worldX, worldY, worldZ;
    private final Matrix4f worldRoot = new Matrix4f();
    private final Quaternionf rootQ = new Quaternionf();
    @Nullable private Consumer<NkModelInstance> onRebind;

    public NkModelInstance(ResourceLocation id) {
        this.id = id;
        model();
    }

    public NkModelInstance(String path) {
        this(dev.kiso.ninkai.util.NkId.of(path));
    }

    public ResourceLocation id() {
        return id;
    }

    /** 今のモデル。読み込みに失敗していれば null（描画は何もしない） */
    @Nullable
    public NkModel model() {
        if (generation != NkModelLibrary.generation() || model == null && NkModelLibrary.built(id) != null) rebind();
        return model;
    }

    /** 骨番号に依存する準備をここで行う（最初と、F3+T で形が変わるたびに呼ばれる） */
    public NkModelInstance onRebind(Consumer<NkModelInstance> setup) {
        this.onRebind = setup;
        if (model != null) setup.accept(this);
        return this;
    }

    private void rebind() {
        generation = NkModelLibrary.generation();
        model = NkModelLibrary.get(id);
        if (model == null) return;
        int n = model.bones.length;
        rot = new Quaternionf[n];
        pos = new Vector3f[n];
        scl = new Vector3f[n];
        for (int i = 0; i < n; i++) {
            NkModel.Bone b = model.bones[i];
            rot[i] = NkModel.euler(b.rx, b.ry, b.rz, new Quaternionf());
            pos[i] = new Vector3f();
            scl[i] = new Vector3f(1F);
        }
        global = new float[n * 12];
        external = new boolean[n];
        externalMatrix = new float[n * 12];
        springs = model.simBones.length > 0 ? new NkSprings(model) : null;
        hidden = new boolean[n];
        for (NkModel.Bone b : model.bones) hidden[b.index] = hiddenNames.contains(b.name) || b.parent >= 0 && hidden[b.parent];
        tints = new int[model.tints.length];
        for (int i = 0; i < tints.length; i++) tints[i] = tintBySlot.getOrDefault(model.tints[i], 0xFFFFFFFF);
        updatedFrame = -1;
        animator.reloaded();
        computeGlobals();
        if (onRebind != null) onRebind.accept(this);
    }

    // ---------------------------------------------------------------- 見た目

    /** 着色枠に色を掛ける（0xRRGGBB）。モデルに無い枠名は黙って無視される */
    public NkModelInstance tint(String slot, int rgb) {
        int argb = 0xFF000000 | rgb;
        Integer old = tintBySlot.put(slot, argb);
        if (model != null && (old == null || old != argb)) {
            int i = model.tintIndex(slot);
            if (i >= 0) tints[i] = argb;
        }
        return this;
    }

    /** 骨ごと（子も含めて）表示を切り替える。装備の有無や、抜いた刀の鞘など */
    public NkModelInstance visible(String bone, boolean show) {
        if (show ? hiddenNames.remove(bone) : hiddenNames.add(bone)) {
            if (model != null) {
                for (NkModel.Bone b : model.bones) hidden[b.index] = hiddenNames.contains(b.name) || b.parent >= 0 && hidden[b.parent];
            }
        }
        return this;
    }

    // ---------------------------------------------------------------- 姿勢（手続きから使う）

    public int bone(String name) {
        return model == null ? -1 : model.boneIndex(name);
    }

    /** 局所の回転を足す(度)。骨番号が負なら何もしない */
    public void rotate(int bone, float x, float y, float z) {
        if (bone < 0) return;
        rot[bone].mul(NkModel.euler(x, y, z, scratchQ));
    }

    /** 束縛姿勢からの角度(度)を直接決める（それまでのアニメを weight だけ上書き） */
    public void setRotation(int bone, float x, float y, float z, float weight) {
        if (bone < 0) return;
        NkModel.Bone b = model.bones[bone];
        rot[bone].slerp(NkModel.euler(b.rx + x, b.ry + y, b.rz + z, scratchQ), weight);
    }

    /** 束縛姿勢からの回転を四元数で決める。半回転を超える動きでも裏返らない */
    public void setRotation(int bone, org.joml.Quaternionfc q) {
        if (bone < 0) return;
        NkModel.Bone b = model.bones[bone];
        rot[bone].set(q).mul(NkModel.euler(b.rx, b.ry, b.rz, scratchQ));
    }

    /** 束縛姿勢からの位置をずらす(px) */
    public void offset(int bone, float x, float y, float z) {
        if (bone >= 0) pos[bone].add(x, y, z);
    }

    public void scale(int bone, float x, float y, float z) {
        if (bone >= 0) scl[bone].mul(x, y, z);
    }

    private final Quaternionf scratchQ = new Quaternionf();

    // ---------------------------------------------------------------- 時間

    /** この実体に付いているもの（FX・音の位置に使う） */
    @Nullable
    public Entity entity() {
        return entity.get();
    }

    public NkModelInstance entity(@Nullable Entity e) {
        this.entity = new WeakReference<>(e);
        return this;
    }

    /**
     * 姿勢を時刻 now まで進める。同じフレームの2度目以降は計算済みの姿勢を使う。
     *
     * @param origin 根の原点のワールド座標。null なら場所なし（GUI）で、揺れは前の形のまま止まる
     * @param root   モデル座標(px) → 原点基準・ワールド軸(ブロック)
     */
    public void update(double now, @Nullable Vec3 origin, Matrix4f root, float wind) {
        if (model() == null) return;
        lastUse = System.currentTimeMillis();
        boolean done = updatedFrame == NkClock.frame();
        if (done || origin == null && placed && NkClock.frame() - updatedFrame <= 2) { // 同じ実体が世界にも居る（インベントリの試着人形）
            if (anyExternal) computeGlobals(); // 借りている骨だけは、描く場所ごとに違う
            return;
        }
        updatedFrame = NkClock.frame();
        tickTo(now);
        float dt = pendingDt;
        pendingDt = 0F;
        animator.evaluate(now, dt);
        computeGlobals();
        if (origin != null) {
            placed = true;
            worldX = origin.x;
            worldY = origin.y;
            worldZ = origin.z;
            worldRoot.set(root);
        }
        if (springs != null) {
            if (origin != null && springsEnabled) {
                root.getNormalizedRotation(rootQ);
                springs.simulate(this, now, origin, rootQ, scaleOf(root), wind);
            } else if (!springsEnabled) {
                springs.relax();
            }
            springs.apply(this);
            computeGlobals();
        }
    }

    /** 前に姿勢を作ってからの経過tick */
    private float pendingDt;

    /** 時計だけ進める（クリップの進行とイベント）。画面外の実体のために tick からも呼ばれる */
    void tickTo(double now) {
        if (Double.isNaN(time)) time = now;
        float dt = (float) Math.max(0, now - time);
        time = Math.max(time, now);
        if (dt > 0F && model() != null) animator.advance(Math.min(dt, 40F));
        pendingDt += dt;
    }

    /** 描く場所の PoseStack から、世界での置き場所を求めて進める（重ね着・手持ち用）。GUI では揺れを止める */
    public void updateFrom(double now, Matrix4f poseTimesRoot, float wind) {
        if (NkClock.inWorld()) {
            Vec3 cam = NkClock.camera();
            Vec3 at = cam.add(poseTimesRoot.m30(), poseTimesRoot.m31(), poseTimesRoot.m32());
            update(now, at, scratchM.set(poseTimesRoot).setTranslation(0, 0, 0), wind);
        } else {
            update(now, null, poseTimesRoot, wind);
        }
    }

    private final Matrix4f scratchM = new Matrix4f();

    // レンダラの土台が使う覚え書き
    int lastHurt;
    float lastAttack;
    boolean dead, autoDissolve;
    private double sampled = Double.NaN;

    /** 動きを前に測ってからの経過tick */
    float sinceSample(double now) {
        float dt = Double.isNaN(sampled) ? 20F : (float) Math.max(0, now - sampled);
        sampled = now;
        return dt;
    }

    /** このフレームに姿勢を計算済みか */
    boolean fresh(int frames) {
        return updatedFrame >= 0 && NkClock.frame() - updatedFrame <= frames;
    }

    long lastUse() {
        return lastUse;
    }

    private static float scaleOf(Matrix4f m) {
        return (float) Math.cbrt(Math.abs(m.determinant3x3()));
    }

    // ---------------------------------------------------------------- 行列

    /** 骨の行列を外から与える（重ね着・乗り物に付ける時）。行列は「骨の局所(px) → モデル座標(px)」。null で戻す */
    public void external(int bone, @Nullable Matrix4f m) {
        if (bone < 0) return;
        external[bone] = m != null;
        if (m == null) return;
        anyExternal = true;
        int o = bone * 12;
        float[] g = externalMatrix;
        g[o] = m.m00();
        g[o + 1] = m.m01();
        g[o + 2] = m.m02();
        g[o + 3] = m.m10();
        g[o + 4] = m.m11();
        g[o + 5] = m.m12();
        g[o + 6] = m.m20();
        g[o + 7] = m.m21();
        g[o + 8] = m.m22();
        g[o + 9] = m.m30();
        g[o + 10] = m.m31();
        g[o + 11] = m.m32();
    }

    /** 局所姿勢から全骨の行列を作り直す */
    void computeGlobals() {
        float[] g = global;
        for (NkModel.Bone b : model.bones) {
            int o = b.index * 12;
            if (external[b.index]) {
                System.arraycopy(externalMatrix, o, g, o, 12);
                continue;
            }
            Quaternionf q = rot[b.index];
            Vector3f p = pos[b.index], s = scl[b.index];
            float x2 = q.x + q.x, y2 = q.y + q.y, z2 = q.z + q.z;
            float xx = q.x * x2, yy = q.y * y2, zz = q.z * z2, xy = q.x * y2, xz = q.x * z2, yz = q.y * z2, wx = q.w * x2, wy = q.w * y2, wz = q.w * z2;
            float a0 = (1F - yy - zz) * s.x, a1 = (xy + wz) * s.x, a2 = (xz - wy) * s.x;
            float b0 = (xy - wz) * s.y, b1 = (1F - xx - zz) * s.y, b2 = (yz + wx) * s.y;
            float c0 = (xz + wy) * s.z, c1 = (yz - wx) * s.z, c2 = (1F - xx - yy) * s.z;
            float tx = b.ox + p.x, ty = b.oy + p.y, tz = b.oz + p.z;
            if (b.parent < 0) {
                g[o] = a0;
                g[o + 1] = a1;
                g[o + 2] = a2;
                g[o + 3] = b0;
                g[o + 4] = b1;
                g[o + 5] = b2;
                g[o + 6] = c0;
                g[o + 7] = c1;
                g[o + 8] = c2;
                g[o + 9] = tx;
                g[o + 10] = ty;
                g[o + 11] = tz;
                continue;
            }
            int h = b.parent * 12;
            float p0 = g[h], p1 = g[h + 1], p2 = g[h + 2], p3 = g[h + 3], p4 = g[h + 4], p5 = g[h + 5], p6 = g[h + 6], p7 = g[h + 7], p8 = g[h + 8];
            g[o] = p0 * a0 + p3 * a1 + p6 * a2;
            g[o + 1] = p1 * a0 + p4 * a1 + p7 * a2;
            g[o + 2] = p2 * a0 + p5 * a1 + p8 * a2;
            g[o + 3] = p0 * b0 + p3 * b1 + p6 * b2;
            g[o + 4] = p1 * b0 + p4 * b1 + p7 * b2;
            g[o + 5] = p2 * b0 + p5 * b1 + p8 * b2;
            g[o + 6] = p0 * c0 + p3 * c1 + p6 * c2;
            g[o + 7] = p1 * c0 + p4 * c1 + p7 * c2;
            g[o + 8] = p2 * c0 + p5 * c1 + p8 * c2;
            g[o + 9] = p0 * tx + p3 * ty + p6 * tz + g[h + 9];
            g[o + 10] = p1 * tx + p4 * ty + p7 * tz + g[h + 10];
            g[o + 11] = p2 * tx + p5 * ty + p8 * tz + g[h + 11];
        }
    }

    /** 骨のモデル座標での回転（拡大は無視）。-1 は無回転 */
    void globalRotation(int bone, Quaternionf out) {
        out.identity();
        for (int i = bone; i >= 0; i = model.bones[i].parent) {
            if (external[i]) {
                externalRotation(i, scratchQ).mul(out, out);
                return;
            }
            rot[i].mul(out, out);
        }
    }

    private Quaternionf externalRotation(int bone, Quaternionf out) {
        return out.setFromNormalized(matrix(externalMatrix, bone, new Matrix4f()).normalize3x3());
    }

    /** 骨の局所の点(px) → モデル座標(px) */
    public void globalPoint(int bone, float x, float y, float z, Vector3f out) {
        int o = bone * 12;
        float[] g = global;
        out.set(g[o] * x + g[o + 3] * y + g[o + 6] * z + g[o + 9], g[o + 1] * x + g[o + 4] * y + g[o + 7] * z + g[o + 10],
            g[o + 2] * x + g[o + 5] * y + g[o + 8] * z + g[o + 11]);
    }

    private static Matrix4f matrix(float[] g, int bone, Matrix4f out) {
        int o = bone * 12;
        return out.set(g[o], g[o + 1], g[o + 2], 0, g[o + 3], g[o + 4], g[o + 5], 0, g[o + 6], g[o + 7], g[o + 8], 0, g[o + 9], g[o + 10], g[o + 11], 1);
    }

    /** 骨または locator の行列（骨の局所 px → モデル座標 px）。直近の {@link #update} の結果 */
    public boolean matrix(String boneOrLocator, Matrix4f out) {
        NkModel m = model();
        if (m == null) return false;
        NkModel.Locator l = m.locators.get(boneOrLocator);
        if (l != null) {
            matrix(global, l.bone(), out).mul(l.local());
            return true;
        }
        int i = m.boneIndex(boneOrLocator);
        if (i < 0) return false;
        matrix(global, i, out);
        return true;
    }

    /** モデル座標(px) → 原点基準・ワールド軸(ブロック) */
    public Matrix4f worldRoot() {
        return worldRoot;
    }

    /** 骨/locator の最新のワールド座標。null は根。場所が無い(GUI)時は null */
    @Nullable
    public Vec3 worldPos(@Nullable String boneOrLocator) {
        Entity entity = entity();
        if (!placed) return entity == null ? null : entity.position().add(0, entity.getBbHeight() * 0.5, 0);
        double x = worldX, y = worldY, z = worldZ;
        if (entity != null && NkClock.frame() - updatedFrame > 5) { // しばらく描かれていない
            x = entity.getX();
            y = entity.getY();
            z = entity.getZ();
        }
        if (boneOrLocator == null) return new Vec3(x, y, z);
        Matrix4f m = new Matrix4f();
        if (!matrix(boneOrLocator, m)) return new Vec3(x, y, z);
        Vector3f p = worldRoot.transformPosition(m.getTranslation(new Vector3f()));
        return new Vec3(x + p.x, y + p.y, z + p.z);
    }

    static boolean mirrored(Matrix4f m) {
        return m.determinant3x3() < 0F;
    }
}
