package dev.kiso.ninkai.client.fx;

import java.util.function.Supplier;
import javax.annotation.Nullable;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

/**
 * 粒子の出し方。組み立てて最後に {@link #burst} か {@link #rate} を呼ぶ。
 *
 * <pre>{@code
 * ctx.emit("spark").ramp(FxRamp.SPARK).sphere(0.1F).speed(0.2F, 0.5F).gravity(0.03F).bounce(0.4F)
 *    .life(8, 18).size(0.05F).streak(1.5F).burst(24);
 * }</pre>
 * 数値の単位はブロックと tick。
 */
public final class FxEmitter extends FxNode {
    enum Shape { POINT, SPHERE, RING, CONE, LINE, BOX, BODY, MESH }

    enum Heading { OUT, DIR, UP, TANGENT, IN }

    enum Hit { NONE, STICK, BOUNCE, SLIDE, DIE }

    enum Face { CAMERA, STREAK, FLAT, TUMBLE }

    final RandomSource rnd;
    final FxStyle style;
    private FxAnchor anchor;
    final FxPose pose = new FxPose(), last = new FxPose();
    private boolean placed;
    boolean local;

    private Shape shape = Shape.POINT;
    private float sa, sb, sc;
    private Vec3 lineTo;
    private Entity body;
    private float[] mesh;
    private Heading heading = Heading.OUT;
    private Vec3 dir;
    private float spread = 180, speed0, speed1, lift;
    private Vec3 inherit = Vec3.ZERO;

    float gravity, drag = 1, turb, turbScale = 0.7F, attract, attractKill, orbit, spin0, spin1, rot0, rot1 = 360, restitution = 0.4F, streak, wander;
    @Nullable Supplier<Vec3> attractor;
    Vec3 orbitAxis = new Vec3(0, 1, 0);
    Hit hit = Hit.NONE;
    Face face = Face.CAMERA;
    float life0 = 12, life1 = 20, size0 = 0.2F, size1 = 0.2F;
    float[] size = Curve.ONE.bake(), alpha = Curve.HOLD_FADE.bake(), heat, erode;
    int[] tints = {0xFFFFFF};
    /** コマの進め方: 0=寿命いっぱいで1周 / 1=等倍 / 2=1コマを無作為に選んで固定 */
    int play;
    boolean randomStart, core;
    @Nullable FxStyle trail;
    float trailWidth;
    int trailLength;
    @Nullable FxEmitter onDeath, onHit;
    int onDeathCount, onHitCount;

    private float perTick, acc, baseHeat = -1;
    private int emitFor;
    private boolean started;
    // 骨や手に付いている粒の描画用。1フレームに1回だけ引き直す
    final FxPose drawPose = new FxPose();
    boolean drawPoseOk;
    int drawStamp = -1;

    FxEmitter(FxStyle style, FxAnchor anchor, Vec3 dir, RandomSource rnd) {
        super(-1);
        this.style = style;
        this.anchor = anchor;
        this.dir = dir;
        this.rnd = rnd;
    }

    // ------------------------------------------------------------ 素材

    public FxEmitter ramp(FxRamp r) { style.ramp(r); return this; }
    public FxEmitter ramp(dev.kiso.ninkai.jutsu.School s) { style.ramp(s); return this; }
    public FxEmitter glow(float v) { style.glow(v); return this; }
    public FxEmitter bloom(float v) { style.bloom(v); return this; }
    public FxEmitter lit(float v) { style.lit(v); return this; }
    /** 煙・塵・葉など、光らず周囲の明るさを受ける粒 */
    public FxEmitter matte() { style.matte(); return this; }
    public FxEmitter soft(float v) { style.soft(v); return this; }
    public FxEmitter bias(float v) { style.bias(v); return this; }
    public FxEmitter edgeSoft(float v) { style.edgeSoft(v); return this; }
    /** 粒ごとにこの中から1色を選んで掛ける */
    public FxEmitter tint(int... rgb) { tints = rgb; return this; }

    // ------------------------------------------------------------ 出る場所

    public FxEmitter at(Vec3 p) { anchor = FxAnchor.at(p); return this; }
    /** 手や骨から出す */
    public FxEmitter at(FxAnchor a) { anchor = a; return this; }
    /** 出た後も付け先と一緒に動く（手元の玉のまわりの粒など） */
    public FxEmitter local() { local = true; return this; }
    /** 球の中（shell=1 で表面だけ） */
    public FxEmitter sphere(float r) { return sphere(r, 0); }
    public FxEmitter sphere(float r, float shell) { return shape(Shape.SPHERE, r, shell, 0); }
    /** 水平な輪。width は幅 */
    public FxEmitter ring(float r, float width) { return shape(Shape.RING, r, width, 0); }
    public FxEmitter box(float x, float y, float z) { return shape(Shape.BOX, x, y, z); }
    /** 発射方向へ伸びる円錐の中（長さ len、先端の半径 r） */
    public FxEmitter cone(float len, float r) { return shape(Shape.CONE, len, r, 0); }
    public FxEmitter line(Vec3 to, float jitter) { lineTo = to; return shape(Shape.LINE, jitter, 0, 0); }
    /** 実体の体の表面から */
    public FxEmitter body(Entity e) { body = e; anchor = FxAnchor.body(e, 0); return shape(Shape.BODY, 0, 0, 0); }
    /** 任意の点群（x,y,z の並び。ワールド座標での付け先からの相対）から。{@link FxCapture} の頂点も使える */
    public FxEmitter points(float[] xyz) { mesh = xyz; return shape(Shape.MESH, 3, 0, 0); }
    public FxEmitter points(FxCapture c) { mesh = java.util.Arrays.copyOf(c.data, c.size); return shape(Shape.MESH, 8, 0, 0); }

    private FxEmitter shape(Shape s, float a, float b, float c) {
        shape = s;
        sa = a;
        sb = b;
        sc = c;
        return this;
    }

    // ------------------------------------------------------------ 飛び方

    public FxEmitter speed(float min, float max) { speed0 = min; speed1 = max; return this; }
    /** 向き d のまわり spreadDeg 度に散らす */
    public FxEmitter dir(Vec3 d, float spreadDeg) { heading = Heading.DIR; dir = d; spread = spreadDeg; return this; }
    /** 発火時の向きのまわりに散らす */
    public FxEmitter spread(float deg) { heading = Heading.DIR; spread = deg; return this; }
    public FxEmitter upward(float spreadDeg) { return dir(new Vec3(0, 1, 0), spreadDeg); }
    /** 中心から外へ（既定） */
    public FxEmitter outward() { heading = Heading.OUT; return this; }
    public FxEmitter inward() { heading = Heading.IN; return this; }
    /** 輪に沿って回る向き */
    public FxEmitter tangent() { heading = Heading.TANGENT; return this; }
    /** 上向きの初速を足す */
    public FxEmitter lift(float v) { lift = v; return this; }
    public FxEmitter inherit(Vec3 v) { inherit = v; return this; }
    /** 正で落ちる、負で昇る */
    public FxEmitter gravity(float v) { gravity = v; return this; }
    /** 毎tickの速度の残り（0.9 で素早く止まる） */
    public FxEmitter drag(float v) { drag = v; return this; }
    /** 渦を巻く乱れ */
    public FxEmitter turbulence(float amount, float scale) { turb = amount; turbScale = scale; return this; }
    /** 目標へ吸い寄せる。killRadius 以内で消える */
    public FxEmitter attract(Supplier<Vec3> target, float strength, float killRadius) { attractor = target; attract = strength; attractKill = killRadius; return this; }
    /** 付け先のまわりを回す（度/tick） */
    public FxEmitter orbit(float degPerTick) { orbit = degPerTick * 0.017453292F; return this; }
    public FxEmitter orbit(Vec3 axis, float degPerTick) { orbitAxis = axis.normalize(); return orbit(degPerTick); }
    public FxEmitter bounce(float keep) { hit = Hit.BOUNCE; restitution = keep; return this; }
    public FxEmitter stick() { hit = Hit.STICK; return this; }
    public FxEmitter slide() { hit = Hit.SLIDE; return this; }
    public FxEmitter dieOnHit() { hit = Hit.DIE; return this; }

    // ------------------------------------------------------------ 見え方

    public FxEmitter life(float min, float max) { life0 = min; life1 = max; return this; }
    public FxEmitter size(float v) { return size(v, v); }
    /** 一辺の半分（ブロック） */
    public FxEmitter size(float min, float max) { size0 = min; size1 = max; return this; }
    public FxEmitter sizeCurve(Curve c) { size = c.bake(); return this; }
    public FxEmitter alpha(Curve c) { alpha = c.bake(); return this; }
    public FxEmitter alpha(float v, Curve c) { alpha = c.times(v).bake(); return this; }
    public FxEmitter heat(Curve c) { heat = c.bake(); return this; }
    public FxEmitter heat(float v) { style.heat(v); return this; }
    /** 端から欠けて消える */
    public FxEmitter erode(Curve c) { erode = c.bake(); return this; }
    /** 度/tick */
    public FxEmitter spin(float min, float max) { spin0 = min; spin1 = max; return this; }
    /** 最初の傾き（度） */
    public FxEmitter rotation(float min, float max) { rot0 = min; rot1 = max; return this; }
    /** 進む向きへ伸ばす。k は「速さ1ブロック/tick あたりの伸び」 */
    public FxEmitter streak(float k) { face = Face.STREAK; streak = k; return this; }
    /** 地面に寝かせる */
    public FxEmitter flat() { face = Face.FLAT; return this; }
    /** くるくる舞う紙・葉・花びら */
    public FxEmitter tumble() { face = Face.TUMBLE; return this; }
    /** 画像を等倍で再生（既定は寿命に合わせて1周） */
    public FxEmitter playSpeed() { play = 1; return this; }
    /** コマを1つ選んで固定（破片や葉の種類違い） */
    public FxEmitter pickFrame() { play = 2; return this; }
    public FxEmitter randomStart() { randomStart = true; return this; }
    /** 遠くや低品質でも間引かない主役の粒 */
    public FxEmitter core() { core = true; return this; }
    /** 尾を引く帯 */
    public FxEmitter trail(FxStyle s, float width, int ticks) { trail = s; trailWidth = width; trailLength = Math.max(2, ticks); return this; }
    /** 消える時に別の粒を出す */
    public FxEmitter onDeath(FxEmitter e, int count) { onDeath = e; onDeathCount = count; return this; }
    /** 地形に当たった時に別の粒を出す */
    public FxEmitter onHit(FxEmitter e, int count) { onHit = e; onHitCount = count; return this; }

    // ------------------------------------------------------------ 発射

    public FxEmitter after(int ticks) { delay = ticks; return this; }

    /** 一度に n 個。以後この組み立て物を変えないこと */
    public FxEmitter burst(int n) {
        perTick = n;
        emitFor = 0;
        life = 1;
        if (delay == 0) {
            start();
            emit(n);
            dead = true;
        } else {
            FxEngine.add(this);
        }
        return this;
    }

    /** 毎tick perTick 個（小数可）を ticks の間。負なら {@link #kill} まで */
    public FxEmitter rate(float perTick, int ticks) {
        this.perTick = perTick;
        this.emitFor = ticks;
        this.life = ticks;
        return FxEngine.add(this);
    }

    private void start() {
        if (!started) {
            started = true;
            placed = anchor.resolve(1F, pose);
            copy(pose, last);
        }
    }

    @Override
    protected void tick() {
        start();
        copy(pose, last);
        if (!anchor.resolve(1F, pose)) {
            dead = true;
            return;
        }
        if (emitFor == 0) {
            emit(Math.round(perTick));
            dead = true;
            return;
        }
        acc += perTick;
        int n = (int) acc;
        acc -= n;
        emit(n);
    }

    private static void copy(FxPose a, FxPose b) {
        b.view = a.view;
        b.x = a.x;
        b.y = a.y;
        b.z = a.z;
        b.rot.set(a.rot);
    }

    private void emit(int n) {
        if (!placed && !anchor.resolve(1F, pose)) return;
        placed = true;
        boolean moved = last.view == pose.view && emitFor != 0;
        n = FxEngine.PARTICLES.allowance(this, n, pose);
        for (int i = 0; i < n; i++) {
            float back = moved ? rnd.nextFloat() : 0;
            spawnOne(pose.x + (last.x - pose.x) * back, pose.y + (last.y - pose.y) * back, pose.z + (last.z - pose.z) * back, emitFor != 0 ? rnd.nextFloat() : 0);
        }
    }

    /** 親の粒の位置から出す（onDeath / onHit） */
    void emitAt(double x, double y, double z, boolean view, int n) {
        pose.set(view, x, y, z);
        for (int i = 0; i < n; i++) spawnOne(x, y, z, 0);
    }

    private final Vector3f off = new Vector3f(), v = new Vector3f();

    private float r() {
        return rnd.nextFloat() * 2 - 1;
    }

    private void unit(Vector3f o) {
        do {
            o.set(r(), r(), r());
        } while (o.lengthSquared() > 1 || o.lengthSquared() < 1e-3F);
        o.normalize();
    }

    private void spawnOne(double x, double y, double z, float age) {
        off.set(0);
        boolean turn = shape == Shape.CONE || shape == Shape.BOX || shape == Shape.RING;
        switch (shape) {
            case SPHERE -> {
                unit(off);
                off.mul(sa * (float) Math.cbrt(sb + (1 - sb) * rnd.nextFloat()));
            }
            case RING -> {
                float a = rnd.nextFloat() * 6.2831855F, q = sa + r() * sb * 0.5F;
                off.set((float) Math.sin(a) * q, 0, (float) Math.cos(a) * q);
                turn = pose.view;
            }
            case BOX -> {
                off.set(r() * sa, r() * sb, r() * sc);
                turn = false;
            }
            case CONE -> {
                float t = (float) Math.sqrt(rnd.nextFloat());
                float a = rnd.nextFloat() * 6.2831855F, q = (float) Math.sqrt(rnd.nextFloat()) * sb * t;
                aim(off.set((float) Math.sin(a) * q, (float) Math.cos(a) * q, sa * t), dir);
            }
            case LINE -> {
                float t = rnd.nextFloat();
                off.set((float) ((lineTo.x - x) * t) + r() * sa, (float) ((lineTo.y - y) * t) + r() * sa, (float) ((lineTo.z - z) * t) + r() * sa);
            }
            case BODY -> {
                // 胴と手足の幅を高さで変えた人型の筒
                float h = rnd.nextFloat(), a = rnd.nextFloat() * 6.2831855F, w = body.getBbWidth() * (h > 0.45F && h < 0.8F ? 0.62F : 0.38F);
                off.set((float) Math.sin(a) * w, h * body.getBbHeight() * 1.02F, (float) Math.cos(a) * w);
            }
            case MESH -> {
                int step = (int) sa, i = rnd.nextInt(Math.max(1, mesh.length / step)) * step;
                if (mesh.length >= step) off.set(mesh[i], mesh[i + 1], mesh[i + 2]);
            }
            default -> { }
        }
        if (local && turn && shape != Shape.CONE) pose.rot.transform(off);
        switch (heading) {
            case OUT -> {
                v.set(off);
                if (shape == Shape.BODY) v.y = 0;
                if (v.lengthSquared() < 1e-6F) unit(v);
                v.normalize();
            }
            case IN -> {
                v.set(off).negate();
                if (v.lengthSquared() < 1e-6F) unit(v);
                v.normalize();
            }
            case TANGENT -> v.set(off.z, 0, -off.x).normalize();
            default -> {
                float a = rnd.nextFloat() * 6.2831855F, c = 1 - rnd.nextFloat() * (1 - (float) Math.cos(Math.min(180, spread) * 0.017453292F)), s = (float) Math.sqrt(Math.max(0, 1 - c * c));
                aim(v.set((float) Math.cos(a) * s, (float) Math.sin(a) * s, c), dir);
            }
        }
        if (!Float.isFinite(v.x)) v.set(0, 1, 0);
        v.mul(speed0 + (speed1 - speed0) * rnd.nextFloat());
        v.add((float) inherit.x, (float) inherit.y + lift, (float) inherit.z);
        double ox = local ? off.x : x + off.x, oy = local ? off.y : y + off.y, oz = local ? off.z : z + off.z;
        FxEngine.PARTICLES.spawn(this, ox, oy, oz, v.x, v.y, v.z, age, pose.view);
    }

    /** +Z 基準の v を方向 d の枠へ回す */
    private static void aim(Vector3f v, Vec3 d) {
        double l = d.length();
        if (l < 1e-6) return;
        float dx = (float) (d.x / l), dy = (float) (d.y / l), dz = (float) (d.z / l);
        float ux = Math.abs(dy) > 0.98F ? 1 : 0, uy = ux == 0 ? 1 : 0;
        float rx = uy * dz, ry = -ux * dz, rz = ux * dy - uy * dx;
        float il = 1F / (float) Math.sqrt(rx * rx + ry * ry + rz * rz);
        rx *= il;
        ry *= il;
        rz *= il;
        float wx = dy * rz - dz * ry, wy = dz * rx - dx * rz, wz = dx * ry - dy * rx;
        v.set(rx * v.x + wx * v.y + dx * v.z, ry * v.x + wy * v.y + dy * v.z, rz * v.x + wz * v.y + dz * v.z);
    }

    /** 素材に元から決めてあった熱（描画中に書き換わるので最初に控える） */
    float baseHeat() {
        if (baseHeat < 0) baseHeat = style.heat;
        return baseHeat;
    }

    /** 描画時の付け先 */
    boolean resolveForDraw(float partial, int stamp) {
        if (drawStamp != stamp) {
            drawStamp = stamp;
            drawPoseOk = anchor.resolve(partial, drawPose);
        }
        return drawPoseOk;
    }
}
