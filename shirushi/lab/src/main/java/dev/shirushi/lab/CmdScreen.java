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

/** 画面演出の見本を撮る。 */
final class CmdScreen extends Stage {
    CmdScreen(Args a) { super(a); }

    void run() throws Exception {
        FxManager mgr = new FxManager(new FxAssets(src));
        mgr.setWorld(world);
        Human c = new Human(skin("lab_ninja"), 0, 0, 0, 0), t = new Human(skin("lab_foe"), 0.4, 0, 6, 180);
        humans.add(c); humans.add(t);
        for (Human hu : humans) hu.computePose();
        camera(a.str("cam", "third"), c, new Vector3d(0, 0, 8));
        Vector3d focus = new Vector3d(0.4, 1.2, 6);
        Sheet sheet = new Sheet();
        String[] kinds = a.str("kind", "none,paper,ink,vermilion,blur,lines,shingan,vignette").split(",");
        for (String k : kinds) {
            ScreenFx s = mgr.screen();
            s.reset();
            mgr.update(0.5f);
            switch (k) {
                case "paper" -> s.impact(ScreenFx.Impact.PAPER, 0.2f, focus);
                case "ink" -> s.impact(ScreenFx.Impact.INK, 0.2f, focus);
                case "vermilion" -> s.impact(ScreenFx.Impact.VERMILION, 0.2f, focus);
                case "blur" -> { s.radialBlur(focus, 0.35f, 0.5f); s.chroma(1f, 0.5f); }
                case "lines" -> s.speedLines(0xFFFFFF, 0.8f, 0.5f, focus);
                case "shingan" -> s.ink = a.num("ink", 1);
                case "vignette" -> s.vignette(0x000000, 0.7f, 0.5f);
                default -> { }
            }
            mgr.update(k.equals("vignette") ? 0.15f : 0.01f);
            renderWorld();
            mgr.render(target(), view, proj, cam, false, true);
            GlWindow.check(k);
            main.bind();
            sheet.add(Sheet.grab(w, h), k);
        }
        sheet.save(out("screen"), a.integer("cols", 4));
    }
}
