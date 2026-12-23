package dev.shirushi.engine.fx;

import dev.shirushi.engine.gl.Blend;
import dev.shirushi.engine.gl.GpuMesh;
import dev.shirushi.engine.gl.Shader;
import dev.shirushi.engine.gl.Tex;
import dev.shirushi.engine.gl.VertexStream;
import dev.shirushi.engine.math.MathX;
import dev.shirushi.engine.mesh.Bolt;
import dev.shirushi.engine.mesh.Shapes;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Vector3d;
import org.joml.Vector3f;

import java.util.List;

import static org.lwjgl.opengl.GL32C.*;

/**
 * 描画中のエフェクトへ渡す道具箱。
 * 座標は「エフェクトの origin からの相対」。色は乗算済みアルファのHDR（1を超えると光って滲む）。
 */
public final class FxContext {
    public final FxAssets assets;
    /** 回転だけのビュー行列（カメラ位置は原点扱い）と射影。 */
    public final Matrix4f view = new Matrix4f(), proj = new Matrix4f(), viewProj = new Matrix4f(), invViewProj = new Matrix4f();
    public final Vector3d cam = new Vector3d();
    public final Vector3f right = new Vector3f(), up = new Vector3f(), fwd = new Vector3f();
    public float time;
    public int width, height;
    public FxWorld world;

    /** いま描いているエフェクトの原点（カメラ相対）。 */
    final Vector3f rel = new Vector3f();
    int sceneDepthTex, sceneColorTex;
    private final VertexStream stream = new VertexStream(4096);
    private final Matrix4f model = new Matrix4f();
    private final Matrix3f normalMat = new Matrix3f();
    LightList lightList;

    FxContext(FxAssets assets) { this.assets = assets; }

    void begin(Matrix4f viewIn, Matrix4f projIn, Vector3d camPos, float time, int w, int h) {
        view.set(viewIn); proj.set(projIn); cam.set(camPos); this.time = time; width = w; height = h;
        viewProj.set(proj).mul(view);
        viewProj.invert(invViewProj);
        right.set(view.m00(), view.m10(), view.m20());
        up.set(view.m01(), view.m11(), view.m21());
        fwd.set(-view.m02(), -view.m12(), -view.m22());
    }

    void origin(Vector3d o) { rel.set((float) (o.x - cam.x), (float) (o.y - cam.y), (float) (o.z - cam.z)); }

    /** エフェクト相対の点から見たカメラの位置。 */
    public Vector3f cameraLocal(Vector3f out) { return out.set(rel).negate(); }

    // ---- 状態 ----

    public FxContext blend(Blend b) { b.apply(); return this; }

    /** 深度を書くか。岩や氷など中身の詰まった形だけ true。 */
    public FxContext depthWrite(boolean on) { glDepthMask(on); return this; }

    public FxContext depthTest(boolean on) { if (on) glEnable(GL_DEPTH_TEST); else glDisable(GL_DEPTH_TEST); return this; }

    /** 0=両面, 1=裏面を捨てる, -1=表面を捨てる（内側だけ描く）。 */
    public FxContext cull(int mode) {
        if (mode == 0) glDisable(GL_CULL_FACE);
        else { glEnable(GL_CULL_FACE); glCullFace(mode > 0 ? GL_BACK : GL_FRONT); }
        return this;
    }

    /** 標準状態へ戻す。エフェクトごとに自動で呼ばれる。 */
    public void defaults() { blend(Blend.PREMUL).depthWrite(false).depthTest(true).cull(0); glDepthFunc(GL_LEQUAL); }

    // ---- シェーダ ----

    /** 形状用のシェーダを有効にし、共通の値を入れる。frag は shaders/fx/ からの相対名（拡張子なし）。 */
    public Shader mesh(String frag) { return shader("mesh", frag); }

    /** 頂点シェーダも差し替える場合。 */
    public Shader shader(String vert, String frag) {
        Shader s = assets.shader(vert, frag).use();
        common(s);
        return s;
    }

    void common(Shader s) {
        s.set("uView", view).set("uProj", proj).set("uInvViewProj", invViewProj)
                .set("uTime", time % 3600f).set("uScreen", width, height)
                .set("uCamRight", right).set("uCamUp", up).set("uCamFwd", fwd)
                .set("uOrigin", rel)
                .set("uSceneDepth", 1).set("uSceneColor", 2).set("uNoise", 3).set("uRamp", 4).set("uTex", 0);
        glActiveTexture(GL_TEXTURE1); glBindTexture(GL_TEXTURE_2D, sceneDepthTex);
        glActiveTexture(GL_TEXTURE2); glBindTexture(GL_TEXTURE_2D, sceneColorTex);
        assets.noise().bind(3);
        assets.rampTex().bind(4);
        if (lightList != null) {
            int n = Math.min(8, lightList.count);
            s.set("uLightCount", n);
            for (int i = 0; i < n; i++) {
                s.set("uLightPos[" + i + "]", (float) (lightList.x[i] - cam.x), (float) (lightList.y[i] - cam.y), (float) (lightList.z[i] - cam.z), lightList.radius[i]);
                s.set("uLightCol[" + i + "]", lightList.r[i], lightList.g[i], lightList.b[i]);
            }
        }
    }

    public void bindTexture(Tex t) { t.bind(0); }

    // ---- 描画 ----

    /** 静的な形状を、エフェクト相対の行列 local で描く。 */
    public void draw(GpuMesh mesh, Shader s, Matrix4f local) {
        applyModel(s, local);
        mesh.draw();
    }

    private void applyModel(Shader s, Matrix4f local) {
        model.translation(rel);
        if (local != null) model.mul(local);
        model.normal(normalMat);
        s.set("uModel", model).set("uNormalMat", normalMat);
    }

    /** その場で頂点を積むための作業領域。積み終えたら flushQuads / flushTriangles。 */
    public VertexStream stream() { stream.clear(); return stream; }

    public void flushQuads(Shader s) { applyModel(s, null); stream.drawQuads(); }

    public void flushTriangles(Shader s) { applyModel(s, null); stream.drawTriangles(); }

    /**
     * 地面や壁に貼り付く模様。center を中心とする箱の中にある地形へ投影する。
     * シェーダ側では decalUv（-1..1）と decalNormal が使える（decal.glsl を include）。
     */
    public void decal(Shader s, Vector3f center, float yaw, float radius, float depth) {
        Matrix4f local = new Matrix4f().translation(center).rotateY(yaw).scale(radius * 2, depth * 2, radius * 2);
        model.translation(rel).mul(local);
        Matrix4f inv = new Matrix4f(model).invert();
        s.set("uModel", model).set("uInvModel", inv).set("uNormalMat", new Matrix3f());
        depthTest(false); cull(-1);
        assets.mesh("#unitbox", () -> Shapes.box(1, 1, 1)).draw();
        depthTest(true); cull(0);
    }

    /**
     * カメラを向く帯。点列に沿って幅を持たせる。uv.x=根元0→先端1, uv.y=端0→端1。
     * @param d0 aData.x に入る値（種など）
     */
    public void strip(VertexStream out, List<Vector3f> pts, float[] widths, float r, float g, float b, float a, float d0, float u0, float u1) {
        int n = pts.size();
        if (n < 2) return;
        Vector3f camL = cameraLocal(new Vector3f()), t = new Vector3f(), side = new Vector3f(), prev = new Vector3f();
        float px0 = 0, py0 = 0, pz0 = 0, px1 = 0, py1 = 0, pz1 = 0, pu = 0;
        for (int i = 0; i < n; i++) {
            Vector3f p = pts.get(i);
            t.set(pts.get(Math.min(n - 1, i + 1))).sub(pts.get(Math.max(0, i - 1)));
            side.set(camL).sub(p).cross(t);
            if (side.lengthSquared() < 1e-10f) side.set(prev.lengthSquared() > 0 ? prev : right); else side.normalize();
            if (prev.lengthSquared() > 0 && side.dot(prev) < 0) side.negate();
            prev.set(side);
            float w = widths[i] * 0.5f, u = MathX.lerp(u0, u1, i / (float) (n - 1));
            float ax = p.x - side.x * w, ay = p.y - side.y * w, az = p.z - side.z * w;
            float bx = p.x + side.x * w, by = p.y + side.y * w, bz = p.z + side.z * w;
            if (i > 0) {
                out.vertex(px0, py0, pz0, pu, 0, r, g, b, a, side.x, side.y, side.z, d0, 0, 0, 0);
                out.vertex(px1, py1, pz1, pu, 1, r, g, b, a, side.x, side.y, side.z, d0, 0, 0, 0);
                out.vertex(bx, by, bz, u, 1, r, g, b, a, side.x, side.y, side.z, d0, 0, 0, 0);
                out.vertex(ax, ay, az, u, 0, r, g, b, a, side.x, side.y, side.z, d0, 0, 0, 0);
            }
            px0 = ax; py0 = ay; pz0 = az; px1 = bx; py1 = by; pz1 = bz; pu = u;
        }
    }

    /**
     * 稲妻を描く。grow 0..1 で根元から伸び、fade 1→0 で細く消える。
     * @param width 幹の芯の太さ[ブロック]。光の滲みはこの約7倍に広がる。
     */
    public void bolt(List<Bolt.Strand> strands, float width, int coreRgb, int glowRgb, float power, float grow, float fade) {
        Shader s = mesh("bolt").rgb("uCore", coreRgb, power * 2.2f).rgb("uGlow", glowRgb, power).set("uFade", fade);
        VertexStream vs = stream();
        for (Bolt.Strand st : strands) {
            int n = st.points().size();
            float local = MathX.sat((grow - st.start()) / Math.max(0.05f, 1f - st.start()));
            int show = Math.max(0, (int) Math.ceil(local * (n - 1))) + 1;
            if (show < 2) continue;
            float[] w = new float[show];
            for (int i = 0; i < show; i++) {
                float k = i / (float) (n - 1);
                float taper = st.width() >= 1f ? MathX.lerp(1f, 0.75f, k) : (1f - k * 0.85f);
                w[i] = width * 7f * st.width() * taper * MathX.lerp(0.35f, 1f, fade);
            }
            strip(vs, st.points().subList(0, show), w, 1, 1, 1, 1, st.width(), 0, 1);
        }
        blend(Blend.PREMUL);
        flushQuads(s);
    }

    void close() { stream.close(); }
}
