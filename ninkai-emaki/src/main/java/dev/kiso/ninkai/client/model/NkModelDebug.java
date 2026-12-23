package dev.kiso.ninkai.client.model;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.kiso.ninkai.client.anim.clip.ClipLibrary;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.slf4j.Logger;

/**
 * モデルの確認用。開発ハーネスの {@code call dev.kiso.ninkai.client.model.NkModelDebug#show beast/fox ~2 -60 ~3 180} のように呼ぶ。
 * 座標の {@code ~} はプレイヤー基準。使い方の一覧は docs/api/model.md。
 */
public final class NkModelDebug {
    private static final class Shown {
        NkModelInstance m;
        double x, y, z;
        float yaw, spin, scale = 1F;
        /** 左右に往復させて揺れを見る: 振れ幅(ブロック)と周期(tick) */
        float swayAmp, swayPeriod = 40F;
        int light = -1, overlay = OverlayTexture.NO_OVERLAY;
        float dissolveFrom = -1F, dissolveTicks = 30F;
        double start;
    }

    private static final Logger LOG = com.mojang.logging.LogUtils.getLogger();
    private static final List<Shown> SHOWN = new ArrayList<>();
    private static boolean showBones, showBoxes;
    private static int stressLeft;
    private static long stressNanos, stressWorst, stressVerts, updateNanos;
    private static int stressFrames;

    private NkModelDebug() {}

    // ---------------------------------------------------------------- 台本から呼ぶもの

    /** show モデル [x y z] [yaw] [クリップ] [拡大] */
    public static void show(String[] a) {
        Shown s = new Shown();
        s.m = new NkModelInstance(a[0]);
        Minecraft mc = Minecraft.getInstance();
        s.x = a.length > 3 ? coord(a[1], mc.player.getX()) : mc.player.getX();
        s.y = a.length > 3 ? coord(a[2], mc.player.getY()) : mc.player.getY();
        s.z = a.length > 3 ? coord(a[3], mc.player.getZ()) : mc.player.getZ() + 3;
        s.yaw = a.length > 4 ? Float.parseFloat(a[4]) : 180F;
        if (a.length > 5 && !a[5].equals("-")) s.m.animator.play(a[5]);
        if (a.length > 6) s.scale = Float.parseFloat(a[6]);
        s.start = NkClock.now();
        SHOWN.add(s);
        NkModel m = s.m.model();
        LOG.info("[NKMODEL] show {} bones={} parts={} quads={}", a[0], m == null ? -1 : m.bones.length, m == null ? -1 : m.cubeCount, m == null ? -1 : m.quadCount);
    }

    /** 直前に出したモデルへ: play クリップ */
    public static void play(String[] a) {
        last().m.animator.play(a[0]);
    }

    public static void stop(String[] a) {
        last().m.animator.stop(a[0]);
    }

    /** loco 待機 歩き 歩幅 速さ [走り 歩幅 速さ]。続けて speed で動かす */
    public static void loco(String[] a) {
        NkLocomotion l = last().m.animator.locomotion().clear().idle(a[0]);
        for (int i = 1; i + 2 < a.length; i += 3) l.walk(a[i], Float.parseFloat(a[i + 1]), Float.parseFloat(a[i + 2]));
    }

    /** その場で走らせる速さ(ブロック/tick) */
    public static void speed(String[] a) {
        last().m.motion.speed = Float.parseFloat(a[0]);
    }

    /** 人型の手続き歩行を付ける */
    public static void gait() {
        last().m.animator.add(new NkGait(false));
    }

    public static void look(String[] a) {
        last().m.motion.headYaw = Float.parseFloat(a[0]);
        last().m.motion.headPitch = Float.parseFloat(a[1]);
    }

    /** turntable 度/tick */
    public static void turntable(String[] a) {
        last().spin = Float.parseFloat(a[0]);
    }

    /** sway 振れ幅 周期 */
    public static void sway(String[] a) {
        last().swayAmp = Float.parseFloat(a[0]);
        last().swayPeriod = Float.parseFloat(a[1]);
    }

    /** tint 枠 rrggbb */
    public static void tint(String[] a) {
        last().m.tint(a[0], Integer.parseInt(a[1], 16));
    }

    /** alpha 0..255 */
    public static void alpha(String[] a) {
        last().m.color = Integer.parseInt(a[0]) << 24 | 0xFFFFFF;
    }

    /** dissolve 様式 tick数 [sweep]: 今から消えていく。dissolve 様式 =0.4 なら止めて見る */
    public static void dissolve(String[] a) {
        Shown s = last();
        s.m.dissolveStyle = NkModelInstance.Dissolve.valueOf(a[0].toUpperCase(Locale.ROOT));
        if (a.length > 2) s.m.dissolveSweep = Float.parseFloat(a[2]);
        if (a[1].startsWith("=")) {
            s.m.dissolve = Float.parseFloat(a[1].substring(1));
            s.dissolveFrom = -1F;
        } else {
            s.dissolveFrom = (float) NkClock.now();
            s.dissolveTicks = Float.parseFloat(a[1]);
        }
    }

    /** light ブロック光 空光 */
    public static void light(String[] a) {
        last().light = LightTexture.pack(Integer.parseInt(a[0]), Integer.parseInt(a[1]));
    }

    public static void hurt() {
        last().overlay = OverlayTexture.pack(OverlayTexture.u(0F), OverlayTexture.v(true));
    }

    public static void sign(String[] a) {
        last().m.animator.sign(a[0].equals("-") ? null : dev.kiso.ninkai.jutsu.HandSign.valueOf(a[0]));
    }

    public static void bones() {
        showBones = !showBones;
    }

    public static void boxes() {
        showBoxes = !showBoxes;
    }

    public static void clear() {
        SHOWN.clear();
        showBones = showBoxes = false;
    }

    /** 骨の一覧と今のモデル座標をログに出す */
    public static void list(String[] a) {
        NkModelInstance m = a.length > 0 ? new NkModelInstance(a[0]) : last().m;
        NkModel model = m.model();
        if (model == null) return;
        Vector3f p = new Vector3f();
        for (NkModel.Bone b : model.bones) {
            m.globalPoint(b.index, 0, 0, 0, p);
            LOG.info("[NKMODEL] {} parent={} pivot=({}, {}, {}) now=({}, {}, {}){}", b.name, b.parent < 0 ? "-" : model.bones[b.parent].name, b.px, b.py, b.pz, f(p.x), f(p.y), f(p.z),
                b.dyn == null ? "" : " dyn");
        }
        model.locators.values().forEach(l -> LOG.info("[NKMODEL] locator {} on {}", l.name(), model.bones[l.bone()].name));
    }

    /** 骨の局所の点(px)がモデル座標のどこへ行くかを出す（手計算との突き合わせ用）: point 骨 x y z */
    public static void point(String[] a) {
        NkModelInstance m = last().m;
        Vector3f p = new Vector3f();
        m.globalPoint(m.bone(a[0]), Float.parseFloat(a[1]), Float.parseFloat(a[2]), Float.parseFloat(a[3]), p);
        LOG.info("[NKMODEL] point {} ({}, {}, {}) -> ({}, {}, {})", a[0], a[1], a[2], a[3], f(p.x), f(p.y), f(p.z));
    }

    /** stress モデル [体数=60] [クリップ] [フレーム数=120] */
    public static void stress(String[] a) {
        Minecraft mc = Minecraft.getInstance();
        int n = a.length > 1 ? Integer.parseInt(a[1]) : 60;
        int side = (int) Math.ceil(Math.sqrt(n));
        for (int i = 0; i < n; i++) {
            Shown s = new Shown();
            s.m = new NkModelInstance(a[0]);
            s.x = mc.player.getX() + (i % side - side / 2.0) * 1.6;
            s.y = mc.player.getY();
            s.z = mc.player.getZ() + 4 + (i / side) * 1.6;
            s.yaw = 180F + (i * 37) % 60 - 30;
            s.start = NkClock.now() - i * 3.7;
            if (a.length > 2 && !a[2].equals("-")) s.m.animator.locomotion().idle(a[2]);
            SHOWN.add(s);
        }
        stressLeft = a.length > 3 ? Integer.parseInt(a[3]) : 120;
        stressNanos = stressWorst = stressVerts = updateNanos = 0;
        stressFrames = 0;
    }

    private static Shown last() {
        if (SHOWN.isEmpty()) throw new IllegalStateException("先に show で出す");
        return SHOWN.get(SHOWN.size() - 1);
    }

    private static double coord(String s, double base) {
        return s.startsWith("~") ? base + (s.length() > 1 ? Double.parseDouble(s.substring(1)) : 0) : Double.parseDouble(s);
    }

    private static String f(float v) {
        return String.format(Locale.ROOT, "%.3f", v);
    }

    // ---------------------------------------------------------------- 描画

    static void render(PoseStack pose, MultiBufferSource.BufferSource buffers) {
        if (SHOWN.isEmpty()) return;
        Minecraft mc = Minecraft.getInstance();
        Vec3 cam = NkClock.camera();
        double now = NkClock.now();
        long t0 = System.nanoTime(), upd = 0;
        NkDraw.vertices = 0;
        for (Shown s : SHOWN) {
            double age = now - s.start;
            double x = s.x + (s.swayAmp == 0 ? 0 : Math.sin(age / s.swayPeriod * Math.PI * 2) * s.swayAmp);
            Matrix4f root = new Matrix4f().rotationY((float) Math.toRadians(180 - s.yaw - s.spin * age)).scale(s.scale / 16F);
            if (s.dissolveFrom >= 0F) s.m.dissolve = Math.min(1F, (float) (now - s.dissolveFrom) / s.dissolveTicks);
            Vec3 at = new Vec3(x, s.y, s.z);
            long u = System.nanoTime();
            s.m.springsEnabled = ModelConfig.springs(at.distanceToSqr(cam));
            s.m.update(now, at, root, 1F);
            upd += System.nanoTime() - u;
            BlockPos bp = BlockPos.containing(x, s.y + 0.5, s.z);
            int light = s.light >= 0 ? s.light : LightTexture.pack(mc.level.getBrightness(LightLayer.BLOCK, bp), mc.level.getBrightness(LightLayer.SKY, bp));
            pose.pushPose();
            pose.translate(x - cam.x, s.y - cam.y, s.z - cam.z);
            NkDraw.model(s.m, pose.last().pose(), root, buffers, light, s.overlay, NkDraw.Visibility.NORMAL);
            if (showBones) bones(s.m, pose, root, buffers);
            if (showBoxes && s.m.model() != null) {
                NkModel m = s.m.model();
                pose.mulPose(root);
                LevelRenderer.renderLineBox(pose, buffers.getBuffer(RenderType.lines()), m.min.x, m.min.y, m.min.z, m.max.x, m.max.y, m.max.z, 1F, 0.6F, 0.1F, 1F);
            }
            pose.popPose();
        }
        long cost = System.nanoTime() - t0;
        if (stressLeft > 0 && ++stressFrames > 10) { // 最初の数フレームは暖機
            stressNanos += cost;
            updateNanos += upd;
            stressVerts += NkDraw.vertices;
            stressWorst = Math.max(stressWorst, cost);
            if (--stressLeft == 0) {
                int n = stressFrames - 10;
                LOG.info("[NKMODEL] stress models={} frames={} 平均={}ms (姿勢と揺れ {}ms) 最悪={}ms 頂点/フレーム={} fps={}", SHOWN.size(), n, f(stressNanos / 1e6F / n), f(updateNanos / 1e6F / n),
                    f(stressWorst / 1e6F), stressVerts / n, mc.getFps());
            }
        }
    }

    /** 骨を線で描く。揺れ骨は橙、ほかは水色 */
    static void bones(NkModelInstance m, PoseStack pose, Matrix4f root, MultiBufferSource buffers) {
        NkModel model = m.model();
        if (model == null) return;
        VertexConsumer lines = buffers.getBuffer(RenderType.lines());
        Matrix4f full = pose.last().pose().mul(root, new Matrix4f());
        Vector3f a = new Vector3f(), b = new Vector3f();
        for (NkModel.Bone bone : model.bones) {
            if (bone.parent < 0) continue;
            m.globalPoint(bone.parent, 0, 0, 0, a);
            m.globalPoint(bone.index, 0, 0, 0, b);
            line(lines, full, a, b, bone.dyn != null ? 0xFFFF8A2A : 0xFF4FD0FF);
        }
    }

    private static void line(VertexConsumer out, Matrix4f m, Vector3f a, Vector3f b, int color) {
        m.transformPosition(a);
        m.transformPosition(b);
        Vector3f n = new Vector3f(b).sub(a);
        if (n.lengthSquared() < 1e-9F) return;
        n.normalize();
        out.addVertex(a.x, a.y, a.z).setColor(color).setNormal(n.x, n.y, n.z);
        out.addVertex(b.x, b.y, b.z).setColor(color).setNormal(n.x, n.y, n.z);
    }

    /** そのモデルが使えるクリップの一覧 */
    public static void clips(String[] a) {
        NkModel m = NkModelLibrary.get(a[0]);
        if (m != null) LOG.info("[NKMODEL] {} のアニメ置き場: nk_anims/{}/ （idle={}）", a[0], m.anims, ClipLibrary.has(m.id.withPath(m.anims + "/idle")));
    }
}
