package dev.shirushi.engine.fx;

import dev.shirushi.engine.gl.Blend;
import dev.shirushi.engine.gl.Fbo;
import dev.shirushi.engine.gl.GlSnapshot;
import dev.shirushi.engine.gl.Shader;
import dev.shirushi.engine.math.MathX;
import org.joml.Matrix4f;
import org.joml.Vector3d;
import org.joml.Vector3f;
import org.joml.Vector4f;

import java.util.ArrayList;
import java.util.List;

import static org.lwjgl.opengl.GL32C.*;

/**
 * 世界を描き終えた画面へエフェクトを重ねる。
 * 1) 画面と深度を写し取る 2) HDRバッファへエフェクト 3) 光源で地形を照らす 4) 歪み 5) 滲み 6) 合成。
 * 出すものがないフレームは何もしない（負荷ゼロ）。
 */
public final class FxPipeline implements AutoCloseable {
    /** 描き込む先（Minecraftではメインの RenderTarget）。 */
    public record Target(int fbo, int colorTex, int depthTex, int width, int height) {}

    private static final int BLOOM_LEVELS = 6;

    private final FxAssets assets;
    private final FxContext ctx;
    private final GlSnapshot snapshot = new GlSnapshot();
    private final Fbo scene = new Fbo(GL_RGBA8, false, true);
    private final Fbo fx = new Fbo(GL_RGBA16F, true, true);
    private final Fbo light = new Fbo(GL_R11F_G11F_B10F, false, true);
    private final Fbo distort = new Fbo(GL_RG16F, false, true);
    private final Fbo[] bloom = new Fbo[BLOOM_LEVELS];
    private final LightList lights = new LightList();
    private int emptyVao;
    /** 滲みの強さ（設定で調整できる）。 */
    public float bloomPower = 0.85f;
    /** 地形を照らすか。 */
    public boolean dynamicLights = true;

    public FxPipeline(FxAssets assets) {
        this.assets = assets;
        this.ctx = new FxContext(assets);
        for (int i = 0; i < BLOOM_LEVELS; i++) bloom[i] = new Fbo(GL_R11F_G11F_B10F, false, true);
    }

    public FxContext context() { return ctx; }

    /** @param handPhase true なら handLayer() のエフェクトだけを描く（画面演出は最後の段でのみ掛ける）。 */
    public void render(Target main, Matrix4f view, Matrix4f proj, Vector3d cam, float time, FxWorld world,
                       List<Fx> all, ScreenFx screen, boolean handPhase, boolean applyScreen) {
        List<Fx> list = new ArrayList<>();
        for (Fx f : all) if (f.handLayer() == handPhase) list.add(f);
        boolean screenOn = applyScreen && screen.active();
        if (list.isEmpty() && !screenOn) return;

        snapshot.capture();
        try {
            if (emptyVao == 0) emptyVao = glGenVertexArrays();
            int w = main.width, h = main.height;
            glDisable(GL_SCISSOR_TEST); glDisable(GL_STENCIL_TEST); glDisable(GL_POLYGON_OFFSET_FILL);
            glColorMask(true, true, true, true);

            scene.resize(w, h);
            glBindFramebuffer(GL_READ_FRAMEBUFFER, main.fbo);
            glBindFramebuffer(GL_DRAW_FRAMEBUFFER, scene.fbo);
            glBlitFramebuffer(0, 0, w, h, 0, 0, w, h, GL_COLOR_BUFFER_BIT, GL_NEAREST);

            fx.resize(w, h);
            fx.bind();
            glClearColor(0, 0, 0, 0);
            glClear(GL_COLOR_BUFFER_BIT);
            copyDepth(main.depthTex);

            ctx.begin(view, proj, cam, time, w, h);
            ctx.world = world;
            ctx.sceneDepthTex = main.depthTex;
            ctx.sceneColorTex = scene.color;
            ctx.lightList = lights;
            lights.clear();
            boolean anyDistort = false;
            for (Fx f : list) { f.lights(lights); anyDistort |= f.hasDistortion(); }

            // 奥から順に
            Vector3f d = new Vector3f();
            list.sort((a, b) -> Double.compare(dist(b, cam), dist(a, cam)));
            for (Fx f : list) {
                ctx.origin(f.origin);
                ctx.defaults();
                f.render(ctx);
            }

            boolean lit = dynamicLights && lights.count > 0 && !handPhase;
            if (lit) lightPass(w, h, main.depthTex);

            if (anyDistort) {
                distort.resize(w, h);
                distort.clear(0, 0, 0, 0);
                for (Fx f : list) if (f.hasDistortion()) {
                    ctx.origin(f.origin);
                    ctx.defaults();
                    ctx.depthTest(false).blend(Blend.ADD);
                    f.renderDistortion(ctx);
                }
            }

            boolean glow = !list.isEmpty() && bloomPower > 0;
            if (glow) bloomPass(w, h);

            composite(main, lit, anyDistort, glow, screenOn ? screen : null, cam);
        } finally {
            snapshot.restore();
        }
    }

    private static double dist(Fx f, Vector3d cam) { return f.origin.distance(cam) + f.sortBias(); }

    private void fullscreen() {
        glBindVertexArray(emptyVao);
        glDrawArrays(GL_TRIANGLES, 0, 3);
        glBindVertexArray(0);
    }

    private void copyDepth(int depthTex) {
        Shader s = assets.shader("post/screen", "post/copy_depth").use().set("uDepth", 0);
        glActiveTexture(GL_TEXTURE0); glBindTexture(GL_TEXTURE_2D, depthTex);
        glColorMask(false, false, false, false);
        glEnable(GL_DEPTH_TEST); glDepthFunc(GL_ALWAYS); glDepthMask(true); glDisable(GL_CULL_FACE); glDisable(GL_BLEND);
        fullscreen();
        glDepthFunc(GL_LEQUAL); glDepthMask(false); glColorMask(true, true, true, true);
    }

    private void lightPass(int w, int h, int depthTex) {
        light.resize(w, h);
        light.clear(0, 0, 0, 0);
        glDisable(GL_DEPTH_TEST); glDepthMask(false); glDisable(GL_CULL_FACE);
        Blend.ADD.apply();
        Shader s = assets.shader("post/screen", "post/light").use();
        s.set("uSceneDepth", 1).set("uSceneColor", 2).set("uInvViewProj", ctx.invViewProj).set("uScreen", w, h);
        glActiveTexture(GL_TEXTURE1); glBindTexture(GL_TEXTURE_2D, depthTex);
        scene.bindColor(2);
        glEnable(GL_SCISSOR_TEST);
        for (int i = 0; i < lights.count; i++) {
            float x = (float) (lights.x[i] - ctx.cam.x), y = (float) (lights.y[i] - ctx.cam.y), z = (float) (lights.z[i] - ctx.cam.z), rad = lights.radius[i];
            int[] box = bounds(x, y, z, rad, w, h);
            if (box == null) continue;
            glScissor(box[0], box[1], box[2] - box[0], box[3] - box[1]);
            s.set("uLight", x, y, z, rad).set("uColor", lights.r[i], lights.g[i], lights.b[i]);
            fullscreen();
        }
        glDisable(GL_SCISSOR_TEST);
    }

    /** 光の届く球が画面に占める矩形。見えなければ null。 */
    private int[] bounds(float x, float y, float z, float r, int w, int h) {
        if (x * x + y * y + z * z < r * r * 1.7f) return new int[]{0, 0, w, h};
        float x0 = 1, y0 = 1, x1 = -1, y1 = -1;
        Vector4f v = new Vector4f();
        boolean front = false;
        for (int i = 0; i < 8; i++) {
            ctx.viewProj.transform(v.set(x + ((i & 1) == 0 ? -r : r), y + ((i & 2) == 0 ? -r : r), z + ((i & 4) == 0 ? -r : r), 1));
            if (v.w <= 0.01f) return ctx.fwd.dot(x, y, z) < -r ? null : new int[]{0, 0, w, h};
            front = true;
            x0 = Math.min(x0, v.x / v.w); x1 = Math.max(x1, v.x / v.w);
            y0 = Math.min(y0, v.y / v.w); y1 = Math.max(y1, v.y / v.w);
        }
        int ax = (int) ((MathX.clamp(x0, -1, 1) * 0.5f + 0.5f) * w), bx = (int) Math.ceil((MathX.clamp(x1, -1, 1) * 0.5f + 0.5f) * w);
        int ay = (int) ((MathX.clamp(y0, -1, 1) * 0.5f + 0.5f) * h), by = (int) Math.ceil((MathX.clamp(y1, -1, 1) * 0.5f + 0.5f) * h);
        return !front || bx <= ax || by <= ay ? null : new int[]{ax, ay, bx, by};
    }

    private void bloomPass(int w, int h) {
        glDisable(GL_DEPTH_TEST); glDepthMask(false); glDisable(GL_CULL_FACE); glDisable(GL_BLEND);
        int bw = w, bh = h, levels = 0;
        for (int i = 0; i < BLOOM_LEVELS; i++) {
            bw = Math.max(1, bw / 2); bh = Math.max(1, bh / 2);
            if (i > 1 && (bw < 8 || bh < 8)) break;
            bloom[i].resize(bw, bh);
            levels++;
        }
        Shader down = assets.shader("post/screen", "post/bloom_down").use().set("uTex", 0);
        for (int i = 0; i < levels; i++) {
            Fbo src = i == 0 ? fx : bloom[i - 1];
            src.bindColor(0);
            bloom[i].bind();
            down.set("uTexel", 1f / src.width, 1f / src.height).set("uFirst", i == 0 ? 1 : 0);
            fullscreen();
        }
        Shader up = assets.shader("post/screen", "post/bloom_up").use().set("uTex", 0);
        Blend.ADD.apply();
        for (int i = levels - 1; i > 0; i--) {
            bloom[i].bindColor(0);
            bloom[i - 1].bind();
            up.set("uTexel", 1f / bloom[i].width, 1f / bloom[i].height).set("uWeight", 0.92f);
            fullscreen();
        }
        glDisable(GL_BLEND);
    }

    private void composite(Target main, boolean lit, boolean distorted, boolean glow, ScreenFx sc, Vector3d cam) {
        glBindFramebuffer(GL_FRAMEBUFFER, main.fbo);
        glViewport(0, 0, main.width, main.height);
        glDisable(GL_DEPTH_TEST); glDepthMask(false); glDisable(GL_CULL_FACE); glDisable(GL_BLEND);
        glColorMask(true, true, true, false);
        Shader s = assets.shader("post/screen", "post/composite").use();
        s.set("uScene", 0).set("uFx", 1).set("uBloom", 2).set("uDistort", 3).set("uLight", 4).set("uDepth", 5).set("uNoise", 6);
        scene.bindColor(0);
        fx.bindColor(1);
        if (glow) bloom[0].bindColor(2);
        if (distorted) distort.bindColor(3);
        if (lit) light.bindColor(4);
        fx.bindDepth(5);
        assets.noise().bind(6);
        s.set("uHasBloom", glow ? bloomPower : 0f).set("uHasDistort", distorted ? 1f : 0f).set("uHasLight", lit ? 1f : 0f)
                .set("uScreen", main.width, main.height).set("uInvViewProj", ctx.invViewProj);
        float fx0 = 0.5f, fy0 = 0.5f;
        if (sc != null && sc.hasFocus) {
            Vector4f v = ctx.viewProj.transform(new Vector4f((float) (sc.focus.x - cam.x), (float) (sc.focus.y - cam.y), (float) (sc.focus.z - cam.z), 1));
            if (v.w > 0.05f) { fx0 = MathX.clamp(v.x / v.w * 0.5f + 0.5f, -0.2f, 1.2f); fy0 = MathX.clamp(v.y / v.w * 0.5f + 0.5f, -0.2f, 1.2f); }
        }
        s.set("uFocus", fx0, fy0);
        boolean on = sc != null;
        s.set("uTime", on ? sc.time() % 600f : 0f)
                .set("uBlur", on ? sc.blurAmount() : 0f).set("uChroma", on ? sc.chromaAmount() : 0f)
                .set("uImpact", on ? sc.impactAmount() : 0f).set("uImpactMode", on ? sc.impactModeIndex() : 0).set("uImpactSeed", on ? sc.impactSeed() : 0f)
                .set("uInk", on ? sc.ink : 0f).set("uDesat", on ? sc.desaturate : 0f);
        if (on) {
            Vector3f f = sc.flashColor(), l = sc.linesColor(), v = sc.vignetteColor();
            s.set("uFlash", f.x, f.y, f.z, sc.flashAmount()).set("uLines", l.x, l.y, l.z, sc.linesAmount()).set("uVignette", v.x, v.y, v.z, sc.vignetteAmount());
        } else s.set("uFlash", 0, 0, 0, 0).set("uLines", 0, 0, 0, 0).set("uVignette", 0, 0, 0, 0);
        fullscreen();
        glColorMask(true, true, true, true);
    }

    @Override public void close() {
        scene.close(); fx.close(); light.close(); distort.close();
        for (Fbo b : bloom) b.close();
        ctx.close();
        if (emptyVao != 0) glDeleteVertexArrays(emptyVao);
        emptyVao = 0;
    }
}
