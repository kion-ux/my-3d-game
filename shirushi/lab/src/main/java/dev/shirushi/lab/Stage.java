package dev.shirushi.lab;

import dev.shirushi.engine.fx.Fx;
import dev.shirushi.engine.fx.FxArgs;
import dev.shirushi.engine.fx.FxAssets;
import dev.shirushi.engine.fx.FxManager;
import dev.shirushi.engine.fx.FxPipeline;
import dev.shirushi.engine.fx.ScreenFx;
import dev.shirushi.engine.gl.Fbo;
import dev.shirushi.engine.gl.Tex;
import dev.shirushi.engine.hand.Mudra;
import dev.shirushi.engine.math.MathX;
import dev.shirushi.engine.model.BoxModel;
import dev.shirushi.engine.model.SkinBody;
import dev.shirushi.engine.rig.Clip;
import dev.shirushi.engine.rig.HumanRig;
import dev.shirushi.engine.rig.Pose;
import org.joml.Matrix4f;
import org.joml.Vector3d;
import org.joml.Vector3f;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import static org.lwjgl.opengl.GL32C.*;

/** 撮影の舞台。地形・人物・カメラ・空を用意し、各コマンドが上に描き足す。 */
class Stage {
    final Args a;
    final int w, h;
    final FileSource src;
    final SceneDraw draw = new SceneDraw();
    final Fbo main = new Fbo(GL_RGBA8, true, false);
    final LabWorld world;
    final List<Human> humans = new ArrayList<>();
    final Vector3d cam = new Vector3d();
    final Matrix4f view = new Matrix4f(), proj = new Matrix4f();
    private final int sky, emptyVao;

    Stage(Args a) {
        this.a = a;
        String[] s = a.str("size", "640x360").split("x");
        w = Integer.parseInt(s[0]); h = Integer.parseInt(s[1]);
        src = new FileSource(Path.of(System.getProperty("shirushi.assets")));
        world = new LabWorld(a.has("flat"));
        world.night = a.has("night");
        world.makeAtlas();
        sky = SceneDraw.link("sky");
        emptyVao = glGenVertexArrays();
        main.resize(w, h);
    }

    static String stamp(float t) { return String.format(Locale.ROOT, "%.2fs", t); }

    Path out(String def) { return Path.of(a.str("out", "shots/" + def + ".png")); }

    // ---- 舞台 ----

    Tex skin(String name) { return Tex.load(src, "textures/entity/" + name + ".png", false, false, false); }

    void look(Vector3d eye, Vector3d at, float fov) {
        cam.set(eye);
        Vector3f d = new Vector3f((float) (at.x - eye.x), (float) (at.y - eye.y), (float) (at.z - eye.z));
        Vector3f up = Math.abs(new Vector3f(d).normalize().y) > 0.98f ? new Vector3f(0, 0, 1) : new Vector3f(0, 1, 0);
        view.setLookAt(0, 0, 0, d.x, d.y, d.z, up.x, up.y, up.z);
        proj.setPerspective(fov * MathX.DEG, w / (float) h, 0.05f, 768f);
    }

    static Vector3d vec(float[] f) { return new Vector3d(f[0], f[1], f[2]); }

    /** 名前つきの視点。--eye x,y,z --at x,y,z --fov で上書きできる。 */
    void camera(String name, Human caster, Vector3d target) {
        Vector3d eye = new Vector3d(), at = new Vector3d();
        float fov = a.num("fov", 70);
        if (caster != null) caster.first = false;
        switch (name) {
            case "first" -> {
                caster.first = true;
                eye.set(caster.pos.x, caster.pos.y + 1.62, caster.pos.z);
                Vector3f l = caster.look(new Vector3f());
                at.set(eye.x + l.x, eye.y + l.y, eye.z + l.z);
            }
            case "third" -> { eye.set(-2.6, 3.0, -4.6); at.set(0.4, 1.4, 4.5); }
            case "side" -> { eye.set(-11.5, 3.6, target.z * 0.5 + 0.5); at.set(0, 1.6, target.z * 0.5); }
            case "front" -> { eye.set(1.6, 1.9, 6.2); at.set(0, 1.2, 0); }
            case "enemy" -> { eye.set(target.x + 2.2, 2.2, target.z + 4.2); at.set(0, 1.5, 0); }
            case "top" -> { eye.set(0, 17, target.z * 0.5 - 7); at.set(0, 0, target.z * 0.5); }
            case "wide" -> { eye.set(-15, 9, -9); at.set(1, 2.5, 6); }
            case "close" -> { eye.set(-1.5, 1.75, 2.6); at.set(0, 1.35, 0); fov = a.num("fov", 50); }
            default -> throw new IllegalArgumentException("視点: first third side front enemy top wide close");
        }
        if (a.has("eye")) eye.set(vec(a.list("eye", null)));
        if (a.has("at")) at.set(vec(a.list("at", null)));
        look(eye, at, fov);
    }

    void renderWorld() {
        main.bind();
        glDepthMask(true); glColorMask(true, true, true, true);
        glClearDepth(1); glClear(GL_COLOR_BUFFER_BIT | GL_DEPTH_BUFFER_BIT);
        boolean n = world.night;
        float[] fog = n ? new float[]{0.055f, 0.07f, 0.13f, 70} : new float[]{0.74f, 0.83f, 1f, 90};
        glDisable(GL_DEPTH_TEST); glDepthMask(false); glDisable(GL_BLEND); glDisable(GL_CULL_FACE);
        glUseProgram(sky);
        Matrix4f inv = new Matrix4f(proj).mul(view).invert();
        glUniformMatrix4fv(glGetUniformLocation(sky, "uInv"), false, inv.get(new float[16]));
        glUniform3f(glGetUniformLocation(sky, "uTop"), n ? 0.02f : 0.42f, n ? 0.03f : 0.62f, n ? 0.08f : 1f);
        glUniform3f(glGetUniformLocation(sky, "uHorizon"), fog[0], fog[1], fog[2]);
        glUniform1f(glGetUniformLocation(sky, "uNight"), n ? 1 : 0);
        glBindVertexArray(emptyVao);
        glDrawArrays(GL_TRIANGLES, 0, 3);
        glBindVertexArray(0);
        glDepthMask(true);
        Vector3f l = world.light(0, 1, 0, new Vector3f());
        float[] light = {l.x, l.y, l.z};
        world.emit(draw);
        world.emitDebris(draw);
        draw.flush(world.atlas, view, proj, SceneDraw.camRelative(cam), light, fog, 0, true);
        for (Human hu : humans) {
            if (!hu.visible || hu.first) continue;
            hu.emit(draw, SkinBody.ALL);
            draw.flush(hu.skin, view, proj, hu.model(cam), light, fog, 1, true);
        }
    }

    FxPipeline.Target target() { return new FxPipeline.Target(main.fbo, main.color, main.depth, w, h); }

    Map<String, Clip> clips(String file) {
        String p = "anims/" + file + ".json";
        return src.exists(p) ? Clip.parse(src.text(p)) : Map.of();
    }
}
