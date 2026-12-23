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

/** 手形を撮る。 */
final class CmdHands extends Stage {
    CmdHands(Args a) { super(a); }

    void run() throws Exception {
        Map<String, Mudra> all = Mudra.parse(src.text("anims/mudra.json"));
        String want = a.str("pose", "shizuku,wa,tomoshi,kiba,hane,iwao");
        String[] views = a.str("view", "front").split(",");
        Human hu = new Human(skin(a.str("skin", "lab_ninja")), 0, 0, 0, 0);
        hu.body.hands = true;
        humans.add(hu);
        Sheet sheet = new Sheet();
        for (String n : want.split(",")) {
            hu.mudra = all.get(n);
            if (hu.mudra == null) throw new IllegalArgumentException("手形がありません: " + n + " / " + all.keySet());
            for (String v : views) {
                hu.first = false;
                hu.sealCenter.set(0, 20.5f, 8.2f);
                float s = Human.SCALE;
                Vector3d c = new Vector3d(0, 20.5 * s, 8.2 * s);
                int parts = SkinBody.ALL;
                switch (v) {
                    case "front" -> look(new Vector3d(0.18, c.y + 0.10, c.z + 0.95), c, 42);
                    case "hero" -> look(new Vector3d(-0.9, 1.75, 2.1), new Vector3d(0, 1.25, 0.2), 45);
                    case "side" -> look(new Vector3d(-0.95, c.y + 0.12, c.z + 0.18), c, 42);
                    case "back" -> { look(new Vector3d(0, 1.62, 0.02), new Vector3d(0, 1.12, 0.62), 62); parts = SkinBody.ARMS; }
                    default -> throw new IllegalArgumentException("向き: front hero side back");
                }
                hu.computePose();
                hu.visible = false;
                renderWorld();
                Vector3f l = world.light(0, 1, 0, new Vector3f());
                hu.emit(draw, parts);
                draw.flush(hu.skin, view, proj, hu.model(cam), new float[]{l.x, l.y, l.z}, new float[]{0.74f, 0.83f, 1f, 90}, 1, true);
                sheet.add(Sheet.grab(w, h), n + (views.length > 1 ? " " + v : ""));
            }
        }
        sheet.save(out("hands"), a.integer("cols", views.length > 1 ? views.length : 3));
    }
}
