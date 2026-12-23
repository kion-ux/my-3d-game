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

/** 人物の動きを撮る。 */
final class CmdAnim extends Stage {
    CmdAnim(Args a) { super(a); }

    void run() throws Exception {
        String[] spec = a.rest.get(0).split(":");
        Map<String, Clip> all = clips(spec[0]);
        Sheet sheet = new Sheet();
        Human hu = new Human(skin(a.str("skin", "lab_ninja")), 0, 0, 0, 0);
        hu.body.hands = a.has("hands");
        humans.add(hu);
        String[] names = spec.length > 1 ? spec[1].split(",") : all.keySet().toArray(String[]::new);
        int frames = a.integer("frames", 8);
        for (String n : names) {
            Clip c = all.get(n);
            if (c == null) throw new IllegalArgumentException("動きがありません: " + n + " / " + all.keySet());
            float[] ts = a.has("times") ? a.list("times", null) : null;
            int count = ts != null ? ts.length : frames;
            for (String v : a.str("view", "hero").split(",")) for (int i = 0; i < count; i++) {
                float t = ts != null ? ts[i] : c.loop == Clip.Loop.LOOP ? c.length * i / count : c.length * i / Math.max(1, count - 1);
                hu.pose.reset();
                c.sample(t, hu.pose, null);
                hu.pose.compute(new Matrix4f());
                Vector3f r = hu.pose.world[HumanRig.CHEST].transformPosition(new Vector3f(0, 15, 0)).mul(Human.SCALE);
                Vector3d at = new Vector3d(r.x, Math.max(0.95, r.y), r.z);
                float dist = a.num("dist", 3.4f);
                switch (v) {
                    case "hero" -> look(new Vector3d(at.x - dist * 0.62, at.y + 0.5, at.z + dist * 0.78), at, 45);
                    case "side" -> look(new Vector3d(at.x - dist, at.y + 0.15, at.z), at, 45);
                    case "front" -> look(new Vector3d(at.x, at.y + 0.15, at.z + dist), at, 45);
                    case "back" -> look(new Vector3d(at.x + 0.8, at.y + 0.7, at.z - dist), at, 45);
                    default -> throw new IllegalArgumentException("向き: hero side front back");
                }
                renderWorld();
                sheet.add(Sheet.grab(w, h), n + " " + stamp(t));
            }
        }
        sheet.save(out("anim"), a.integer("cols", frames));
    }
}
