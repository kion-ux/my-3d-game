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

/** 模型を撮る。 */
final class CmdModel extends Stage {
    CmdModel(Args a) { super(a); }

    void run() throws Exception {
        String name = a.rest.get(0);
        BoxModel m = BoxModel.load(src, "geo/" + name + ".json");
        Tex tex = Tex.load(src, "textures/entity/" + a.str("texture", name) + ".png", false, false, false);
        String glowPath = "textures/entity/" + a.str("texture", name) + "_glow.png";
        Tex glow = src.exists(glowPath) ? Tex.load(src, glowPath, false, false, false) : null;
        Pose pose = new Pose(m.skeleton);
        Clip clip = null;
        if (a.has("anim")) {
            String[] s = a.str("anim", "").split(":");
            clip = clips(s[0]).get(s[1]);
            if (clip == null) throw new IllegalArgumentException("動きがありません: " + a.str("anim", ""));
        }
        float dist = a.num("dist", 4), height = a.num("height", 1);
        float scale = a.num("scale", 1f) / 16f;
        float[] ts = clip == null ? new float[]{0} : a.has("times") ? a.list("times", null) : new Args(new String[]{"--t", "0.." + clip.length + "/" + a.integer("frames", 6)}, 0).list("t", null);
        Sheet sheet = new Sheet();
        // --video 秒: 動かしながら撮る。--turn 回転数 で一周させる（見本の旋回映像）
        Video video = a.has("video") ? new Video(Path.of(a.str("out", "shots/" + name + ".mp4")), w, h, 30) : null;
        int frames = video == null ? ts.length : Math.round(a.num("video", 4) * 30);
        float turn = a.num("turn", video != null && clip == null ? 1 : 0);
        int lod = a.integer("lod", 0);
        for (String v : a.str("view", "hero").split(",")) for (int f = 0; f < frames; f++) {
            float t = video == null ? ts[f] : f / 30f;
            pose.reset();
            if (clip != null) clip.sample(t, pose, null);
            pose.compute(new Matrix4f());
            Vector3d at = a.has("focus") ? vec(a.list("focus", null)) : new Vector3d(0, height, 0);
            float yaw = switch (v) { case "front" -> 0; case "hero" -> -38; case "side" -> -90; case "back" -> 180; case "rear" -> 145; case "left" -> 90; case "top" -> 0; case "low" -> -25; default -> Float.parseFloat(v); } * MathX.DEG;
            if (video != null) yaw -= turn * f / frames * 2 * MathX.PI;
            double ey = v.equals("top") ? height + dist : v.equals("low") ? 0.25 : height + dist * (v.equals("hero") || v.equals("rear") ? 0.32 : 0.06);
            double hd = v.equals("top") ? 0.02 : dist;
            look(new Vector3d(at.x + Math.sin(yaw) * hd, at.y - height + ey, at.z + Math.cos(yaw) * hd), at, a.num("fov", 45));
            renderWorld();
            Matrix4f mm = SceneDraw.camRelative(cam).scale(scale);
            Vector3f l = world.light(0, 1, 0, new Vector3f());
            float[] light = {l.x, l.y, l.z}, fog = {0.74f, 0.83f, 1f, 200};
            int cut = BoxModel.lodReject(lod);
            if (a.has("wire")) org.lwjgl.opengl.GL11.glPolygonMode(org.lwjgl.opengl.GL11.GL_FRONT_AND_BACK, org.lwjgl.opengl.GL11.GL_LINE);
            m.emit(draw, pose, 0xFFFFFFFF, 0, 0, 0, BoxModel.GLOW | BoxModel.TRANSLUCENT | cut);
            draw.flush(tex, view, proj, mm, light, fog, 1, true);
            m.emit(draw, pose, 0xFFFFFFFF, 0, 0, BoxModel.GLOW, cut);
            draw.flush(tex, view, proj, mm, light, fog, 2, true);
            m.emit(draw, pose, 0xFFFFFFFF, 0, 0, BoxModel.TRANSLUCENT, BoxModel.GLOW | cut);
            draw.flush(tex, view, proj, mm, light, fog, 2, true);
            if (glow != null) {
                m.emit(draw, pose, 0xFFFFFFFF, 0, 0, 0, cut);
                draw.flush(glow, view, proj, mm, light, fog, 2, true);
            }
            if (a.has("wire")) org.lwjgl.opengl.GL11.glPolygonMode(org.lwjgl.opengl.GL11.GL_FRONT_AND_BACK, org.lwjgl.opengl.GL11.GL_FILL);
            GlWindow.check("model");
            if (video != null) video.add(Sheet.grab(w, h)); else sheet.add(Sheet.grab(w, h), v + (clip == null ? "" : " " + stamp(t)));
        }
        if (video != null) { video.close(); return; }
        sheet.save(out(name), a.integer("cols", clip == null ? 4 : ts.length));
    }
}
