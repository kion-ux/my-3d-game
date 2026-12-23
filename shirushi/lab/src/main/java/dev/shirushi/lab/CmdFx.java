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

/** 術を時系列で撮る。 */
final class CmdFx extends Stage {
    CmdFx(Args a) { super(a); }

    void run() throws Exception {
        String name = a.rest.get(0);
        FxAssets assets = new FxAssets(src);
        FxManager mgr = new FxManager(assets);
        mgr.setWorld(world);
        Tex skin = skin("lab_ninja"), foe = skin("lab_foe");
        Human caster = new Human(skin, 0, 0, 0, 0);
        caster.pitch = a.num("pitch", 0) * MathX.DEG;
        humans.add(caster);
        float dist = a.num("dist", 8);
        FxArgs fa = new FxArgs();
        fa.caster = caster;
        fa.target.set(0, 0, dist);
        fa.seed = a.integer("seed", 7);
        fa.power = a.num("power", 1);
        fa.quality = a.num("quality", 1);
        caster.look(fa.dir);
        if (a.has("param")) for (String kv : a.str("param", "").split(",")) { String[] p = kv.split("="); fa.put(p[0], Float.parseFloat(p[1])); }
        int n = a.integer("targets", 3);
        float[][] at = {{0, 0}, {-2.6f, 1.4f}, {2.4f, 2.2f}, {-1.2f, 4f}, {3.6f, -1f}, {-4.2f, -0.6f}};
        for (int i = 0; i < n; i++) {
            Human t = new Human(foe, at[i % 6][0], 0, dist + at[i % 6][1], 180 + at[i % 6][0] * 6);
            humans.add(t);
            fa.targets.add(t);
        }
        Map<String, Clip> pc = clips(a.str("clips", "player"));
        String clip = a.str("clip", "cast_" + name);
        Clip cast = pc.get(clip);
        if (cast != null) caster.play(cast, 0f);
        else if (!a.has("quiet")) System.out.println("（術者の動き " + clip + " はまだ無いので棒立ち）");
        for (Human hu : humans) hu.computePose();

        Fx f = create(a.str("class", null), name, fa);
        String[] cams = a.str("cam", "third").split(",");
        camera(cams[0], caster, fa.target);
        mgr.setCamera(cam);
        mgr.spawn(f);
        mgr.update(0);
        float[] times = a.list("times", "0.1..2.4/12");
        Sheet sheet = new Sheet();
        float t = 0;
        long nanos = 0;
        int frames = 0;
        for (float goal : times) {
            while (t < goal - 1e-4f) {
                float dt = Math.min(1 / 60f, goal - t);
                for (Human hu : humans) { hu.update(dt); hu.computePose(); }
                world.update(dt);
                mgr.update(dt);
                t += dt;
            }
            for (String c : cams) {
                camera(c, caster, fa.target);
                mgr.setCamera(cam);
                if (!a.has("steady")) {
                    Vector3f r = mgr.screen().shakeRotation(new Vector3f()), o = mgr.screen().shakeOffset(new Vector3f());
                    view.rotateLocalX(r.x).rotateLocalY(r.y).rotateLocalZ(r.z);
                    cam.add(o.x, o.y, o.z);
                }
                renderWorld();
                glFinish();
                long t0 = System.nanoTime();
                mgr.render(target(), view, proj, cam, false, true);
                mgr.render(target(), view, proj, cam, true, false);
                glFinish();
                nanos += System.nanoTime() - t0;
                frames++;
                GlWindow.check(name + " t=" + goal);
                main.bind();
                sheet.add(Sheet.grab(w, h), stamp(goal) + (cams.length > 1 ? " " + c : ""));
            }
        }
        sheet.save(out(name), a.integer("cols", cams.length > 1 ? cams.length : 4));
        System.out.printf(Locale.ROOT, "描画 平均%.1fms（CPU描画なので実機よりはるかに遅い） 寿命%.2fs 生存中%d 使った音%s%n", nanos / 1e6 / frames, f.life, mgr.live().size(), world.sounds);
    }

    private static Fx create(String cls, String id, FxArgs args) throws Exception {
        if (cls == null) {
            StringBuilder sb = new StringBuilder();
            for (String p : id.split("_")) sb.append(Character.toUpperCase(p.charAt(0))).append(p.substring(1));
            for (String pkg : new String[]{"fire", "water", "wind", "earth", "thunder", "illusion", "stealth", "medic", "seal", "summon", "demo"}) {
                try { return (Fx) Class.forName("dev.shirushi.engine.fx." + pkg + "." + sb + "Fx").getConstructor(FxArgs.class).newInstance(args); }
                catch (ClassNotFoundException ignored) { }
            }
            throw new IllegalArgumentException("エフェクトの型が見つかりません: " + sb + "Fx");
        }
        return (Fx) Class.forName(cls).getConstructor(FxArgs.class).newInstance(args);
    }
}
