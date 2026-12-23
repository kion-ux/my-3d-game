package dev.shirushi.engine.fx;

import dev.shirushi.engine.gl.Blend;
import dev.shirushi.engine.gl.Shader;
import dev.shirushi.engine.gl.VertexStream;
import dev.shirushi.engine.math.Curve;
import dev.shirushi.engine.math.MathX;
import dev.shirushi.engine.math.Noise;
import dev.shirushi.engine.math.Rand;
import org.joml.Vector3f;

import java.util.Arrays;

/**
 * 粒子の群れ。一つの Style を共有し、一度の描画で出る。
 * 位置はエフェクトの origin 相対。色は 階調表(熱) × 粒の色 × 強さ。
 */
public final class Particles {
    public enum Align {
        /** カメラを向く。 */ BILLBOARD,
        /** 速度の向きに引き伸ばす（火花・水滴・光条）。 */ STRETCH,
        /** 地面に寝かせる（波紋・土埃の輪）。 */ GROUND,
        /** 縦軸だけ固定してカメラを向く（立ちのぼる炎）。 */ UPRIGHT
    }

    /** 粒の見た目と動き。of(...) から連ねて作る。曲線の横軸は寿命に対する 0..1。 */
    public static final class Style {
        final String sprite;
        String ramp = "white";
        float additive = 0f, power = 1f, soft = 0.4f, drag = 0f, gravity = 0f, turbulence = 0f, turbScale = 0.6f, turbSpeed = 0.5f;
        float stretch = 0f, spin = 0f, bounce = -1f, fps = 0f, edge = 0.12f, lit = 0f, cameraFade = 0.6f;
        boolean randomFrame, sort, randomRot = true;
        Align align = Align.BILLBOARD;
        Curve size = Curve.constant(1), alpha = Curve.of(0, 1, 0.7f, 1, 1, 0), erode = Curve.constant(0), heat = Curve.constant(1);

        private Style(String sprite) { this.sprite = sprite; }

        public static Style of(String sprite) { return new Style(sprite); }

        /** 階調表の名前。heat 曲線が横の位置を決める。 */
        public Style ramp(String n) { ramp = n; return this; }

        /** 0=普通に重なる（煙・土） 1=光として足す（炎・稲妻）。 */
        public Style additive(float v) { additive = v; return this; }

        /** 色の強さ。1を超えると滲んで光る。 */
        public Style power(float v) { power = v; return this; }

        public Style size(Curve c) { size = c; return this; }

        public Style alpha(Curve c) { alpha = c; return this; }

        /** 侵食。0で全形、1で消滅。薄くならず、縁から千切れて消える。 */
        public Style erode(Curve c) { erode = c; return this; }

        /** 侵食の縁の柔らかさ。0.02で切り絵、0.3で霧。 */
        public Style edge(float v) { edge = v; return this; }

        /** 熱。階調表のどこを使うか（1=芯 0=消え際）。 */
        public Style heat(Curve c) { heat = c; return this; }

        public Style drag(float v) { drag = v; return this; }

        /** 下向きの加速度[ブロック/s²]。負で浮く。 */
        public Style gravity(float v) { gravity = v; return this; }

        /** 渦に流される強さ[ブロック/s²]、渦の細かさ。 */
        public Style turbulence(float strength, float scale) { turbulence = strength; turbScale = scale; return this; }

        public Style align(Align a) { align = a; return this; }

        /** STRETCH のとき、速さ1につき何倍伸ばすか。 */
        public Style stretch(float v) { align = Align.STRETCH; stretch = v; return this; }

        /** 回転の速さの幅[rad/s]。 */
        public Style spin(float v) { spin = v; return this; }

        /** 初期の向きを揃える（文字や花弁の向きを保ちたいとき）。 */
        public Style upright() { randomRot = false; return this; }

        /** 地形との交わりを溶かす距離[ブロック]。 */
        public Style soft(float v) { soft = v; return this; }

        /** 床で跳ねる係数。0で貼り付く。 */
        public Style bounce(float v) { bounce = v; return this; }

        /** 連番画像の再生速度。0なら寿命に合わせて一巡。 */
        public Style fps(float v) { fps = v; return this; }

        /** 連番を動かさず、粒ごとに違う一枚を使う（破片・葉）。 */
        public Style randomFrame() { randomFrame = true; return this; }

        /** 奥から順に描く（煙など不透明寄りの粒）。 */
        public Style sorted() { sort = true; return this; }

        /** 周囲の明るさを受ける割合。煙・土・葉は1、光は0。 */
        public Style lit(float v) { lit = v; return this; }
    }

    private final Style st;
    private final Rand rnd;
    private int n;
    private float[] x, y, z, vx, vy, vz, age, life, size, rot, spin, seed, r, g, b, floor;
    private int frameSeed;
    private long[] order = new long[0];
    /** 風など、全体に掛かる加速度。 */
    public final Vector3f force = new Vector3f();
    private float clock;
    private final Vector3f lightTmp = new Vector3f(1);

    public Particles(Style style, long seed) {
        this.st = style; this.rnd = new Rand(seed ^ style.sprite.hashCode());
        alloc(128);
    }

    private void alloc(int c) {
        x = grow(x, c); y = grow(y, c); z = grow(z, c); vx = grow(vx, c); vy = grow(vy, c); vz = grow(vz, c);
        age = grow(age, c); life = grow(life, c); size = grow(size, c); rot = grow(rot, c); spin = grow(spin, c); seed = grow(seed, c);
        r = grow(r, c); g = grow(g, c); b = grow(b, c); floor = grow(floor, c);
    }

    private static float[] grow(float[] a, int c) { return a == null ? new float[c] : Arrays.copyOf(a, c); }

    public int count() { return n; }

    public Style style() { return st; }

    /** @return 粒の番号。直後に tint や floorAt で個別に変えられる。 */
    public int emit(float px, float py, float pz, float ux, float uy, float uz, float lifeSec, float sz) {
        if (n == x.length) alloc(n * 2);
        int i = n++;
        x[i] = px; y[i] = py; z[i] = pz; vx[i] = ux; vy[i] = uy; vz[i] = uz;
        age[i] = 0; life[i] = Math.max(0.02f, lifeSec); size[i] = sz;
        rot[i] = st.randomRot ? rnd.next() * MathX.TAU : 0;
        spin[i] = rnd.sym() * st.spin; seed[i] = rnd.next();
        r[i] = g[i] = b[i] = 1; floor[i] = Float.NEGATIVE_INFINITY;
        return i;
    }

    public int emit(Vector3f p, Vector3f v, float lifeSec, float sz) { return emit(p.x, p.y, p.z, v.x, v.y, v.z, lifeSec, sz); }

    public void tint(int i, float cr, float cg, float cb) { r[i] = cr; g[i] = cg; b[i] = cb; }

    public void tint(int i, int rgb) { tint(i, ((rgb >> 16) & 255) / 255f, ((rgb >> 8) & 255) / 255f, (rgb & 255) / 255f); }

    public void rotation(int i, float rad) { rot[i] = rad; }

    /** 床の高さ（origin 相対）。bounce を設定した Style で使う。 */
    public void floorAt(int i, float h) { floor[i] = h; }

    public void update(float dt) {
        if (dt <= 0) return;
        clock += dt;
        float damp = (float) Math.exp(-st.drag * dt);
        Vector3f c = new Vector3f();
        for (int i = 0; i < n; ) {
            age[i] += dt;
            if (age[i] >= life[i]) { copy(--n, i); continue; }
            if (st.turbulence > 0) {
                Noise.curl(x[i] * st.turbScale + seed[i] * 3f, y[i] * st.turbScale - clock * st.turbSpeed, z[i] * st.turbScale, c);
                vx[i] += c.x * st.turbulence * dt; vy[i] += c.y * st.turbulence * dt; vz[i] += c.z * st.turbulence * dt;
            }
            vx[i] = (vx[i] + force.x * dt) * damp;
            vy[i] = (vy[i] + (force.y - st.gravity) * dt) * damp;
            vz[i] = (vz[i] + force.z * dt) * damp;
            x[i] += vx[i] * dt; y[i] += vy[i] * dt; z[i] += vz[i] * dt;
            rot[i] += spin[i] * dt;
            if (st.bounce >= 0 && y[i] < floor[i]) {
                y[i] = floor[i];
                if (vy[i] < 0) { vy[i] = -vy[i] * st.bounce; vx[i] *= 0.6f; vz[i] *= 0.6f; spin[i] *= 0.5f; }
            }
            i++;
        }
    }

    private void copy(int from, int to) {
        if (from == to) return;
        x[to] = x[from]; y[to] = y[from]; z[to] = z[from]; vx[to] = vx[from]; vy[to] = vy[from]; vz[to] = vz[from];
        age[to] = age[from]; life[to] = life[from]; size[to] = size[from]; rot[to] = rot[from]; spin[to] = spin[from]; seed[to] = seed[from];
        r[to] = r[from]; g[to] = g[from]; b[to] = b[from]; floor[to] = floor[from];
    }

    /** 全粒子へ個別の処理（吸い込み・周回など）。 */
    public interface Mover { void move(int i, float t, Vector3f pos, Vector3f vel); }

    public void forEach(Mover m) {
        Vector3f p = new Vector3f(), v = new Vector3f();
        for (int i = 0; i < n; i++) {
            p.set(x[i], y[i], z[i]); v.set(vx[i], vy[i], vz[i]);
            m.move(i, age[i] / life[i], p, v);
            x[i] = p.x; y[i] = p.y; z[i] = p.z; vx[i] = v.x; vy[i] = v.y; vz[i] = v.z;
        }
    }

    public void render(FxContext ctx) {
        if (n == 0) return;
        FxAssets.Sprite sp = ctx.assets.sprite(st.sprite);
        Shader s = ctx.shader("particle", "particle")
                .set("uSprite", sp.u(), sp.v(), sp.w(), sp.h()).set("uGrid", sp.cols(), sp.rows(), sp.frames())
                .set("uRampRow", ctx.assets.ramp(st.ramp)).set("uAdditive", st.additive).set("uSoft", st.soft).set("uEdge", st.edge)
                .set("uCameraFade", st.cameraFade);
        ctx.assets.spriteTex().bind(0);
        ctx.blend(Blend.PREMUL).cull(0);

        float lr = 1, lg = 1, lb = 1;
        if (st.lit > 0 && ctx.world != null) {
            ctx.world.light(ctx.cam.x + ctx.rel.x, ctx.cam.y + ctx.rel.y + 0.6, ctx.cam.z + ctx.rel.z, lightTmp);
            lr = MathX.lerp(1, lightTmp.x, st.lit); lg = MathX.lerp(1, lightTmp.y, st.lit); lb = MathX.lerp(1, lightTmp.z, st.lit);
        }
        if (st.sort) sortBackToFront(ctx);

        VertexStream vs = ctx.stream();
        Vector3f ax = new Vector3f(), ay = new Vector3f(), camL = ctx.cameraLocal(new Vector3f());
        for (int k = 0; k < n; k++) {
            int i = st.sort ? (int) order[k] : k;
            float t = age[i] / life[i];
            float sz = size[i] * st.size.at(t) * 0.5f;
            if (sz <= 0) continue;
            float al = st.alpha.at(t), er = st.erode.at(t), heat = st.heat.at(t);
            float c = MathX.cos(rot[i]), q = MathX.sin(rot[i]);
            switch (st.align) {
                case BILLBOARD -> {
                    ax.set(ctx.right).mul(c).add(ctx.up.x * q, ctx.up.y * q, ctx.up.z * q).mul(sz);
                    ay.set(ctx.up).mul(c).sub(ctx.right.x * q, ctx.right.y * q, ctx.right.z * q).mul(sz);
                }
                case GROUND -> { ax.set(c, 0, q).mul(sz); ay.set(q, 0, -c).mul(sz); }
                case UPRIGHT -> {
                    ay.set(0, sz, 0);
                    ax.set(camL.x - x[i], 0, camL.z - z[i]);
                    if (ax.lengthSquared() < 1e-6f) ax.set(0, 0, 1);
                    ax.set(ax.z, 0, -ax.x).normalize().mul(sz * (seed[i] < 0.5f ? 1 : -1));
                }
                case STRETCH -> {
                    ay.set(vx[i], vy[i], vz[i]);
                    float sp2 = ay.length();
                    if (sp2 < 1e-4f) ay.set(0, 1, 0); else ay.div(sp2);
                    ax.set(camL.x - x[i], camL.y - y[i], camL.z - z[i]).cross(ay);
                    if (ax.lengthSquared() < 1e-8f) ax.set(ctx.right); else ax.normalize();
                    ax.mul(sz);
                    ay.mul(sz * (1f + sp2 * st.stretch));
                }
            }
            float frame = sp.frames() <= 1 ? 0 : st.randomFrame ? (float) Math.floor(seed[i] * sp.frames())
                    : st.fps > 0 ? (age[i] * st.fps + seed[i] * sp.frames()) % sp.frames() : Math.min(sp.frames() - 1.001f, t * sp.frames());
            float cr = r[i] * st.power * lr, cg = g[i] * st.power * lg, cb = b[i] * st.power * lb;
            float X = x[i], Y = y[i], Z = z[i], sd = seed[i];
            vs.vertex(X - ax.x - ay.x, Y - ax.y - ay.y, Z - ax.z - ay.z, 0, 1, cr, cg, cb, al, 0, 1, 0, frame, er, heat, sd);
            vs.vertex(X + ax.x - ay.x, Y + ax.y - ay.y, Z + ax.z - ay.z, 1, 1, cr, cg, cb, al, 0, 1, 0, frame, er, heat, sd);
            vs.vertex(X + ax.x + ay.x, Y + ax.y + ay.y, Z + ax.z + ay.z, 1, 0, cr, cg, cb, al, 0, 1, 0, frame, er, heat, sd);
            vs.vertex(X - ax.x + ay.x, Y - ax.y + ay.y, Z - ax.z + ay.z, 0, 0, cr, cg, cb, al, 0, 1, 0, frame, er, heat, sd);
        }
        ctx.flushQuads(s);
    }

    private void sortBackToFront(FxContext ctx) {
        if (order.length < n) order = new long[Math.max(n, order.length * 2)];
        for (int i = 0; i < n; i++) {
            float d = x[i] * ctx.fwd.x + y[i] * ctx.fwd.y + z[i] * ctx.fwd.z;
            // 上位32bitに「遠いほど小さい」キー、下位に番号
            int key = (int) (-d * 4096f);
            order[i] = ((long) key << 32) | i;
        }
        Arrays.sort(order, 0, n);
        for (int i = 0; i < n; i++) order[i] &= 0xFFFFFFFFL;
    }
}
