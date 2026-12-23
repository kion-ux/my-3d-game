package dev.kiso.ninkai.client.hud;

import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import org.joml.Matrix4f;
import org.joml.Vector4f;

/** 世界の位置を画面の位置へ直す。結果は {@link #x} {@link #y} {@link #front} に入る（生成物を出さないため）。 */
final class HudWorld {
    private static final Matrix4f VIEW = new Matrix4f();
    private static final Vector4f V = new Vector4f();
    private static Vec3 camera = Vec3.ZERO;
    static float x, y;
    /** カメラの前にあるか */
    static boolean front;
    /** 1ブロックが画面で何GUI単位になるか */
    static float unit;

    private HudWorld() {}

    static void capture(RenderLevelStageEvent e) {
        if (e.getStage() != RenderLevelStageEvent.Stage.AFTER_LEVEL) return;
        VIEW.set(e.getProjectionMatrix()).mul(e.getModelViewMatrix());
        camera = e.getCamera().getPosition();
    }

    /** 実体の足元から up ブロック上 */
    static void project(Entity e, double up) {
        float p = Hud.partial;
        project(Mth.lerp(p, e.xOld, e.getX()), Mth.lerp(p, e.yOld, e.getY()) + up, Mth.lerp(p, e.zOld, e.getZ()));
    }

    static void project(double wx, double wy, double wz) {
        V.set((float) (wx - camera.x), (float) (wy - camera.y), (float) (wz - camera.z), 1F).mul(VIEW);
        float w = Math.abs(V.w) < 1.0E-4F ? 1.0E-4F : V.w;
        front = w > 0F;
        x = (V.x / w * 0.5F + 0.5F) * Hud.w;
        y = (0.5F - V.y / w * 0.5F) * Hud.h;
        unit = VIEW.m11() == 0F ? 0F : Math.abs(yScale() / w) * Hud.h * 0.5F;
    }

    private static float yScale() {
        return (float) Math.sqrt(VIEW.m01() * VIEW.m01() + VIEW.m11() * VIEW.m11() + VIEW.m21() * VIEW.m21());
    }

    static double distance(Entity e) {
        return Math.sqrt(e.distanceToSqr(camera));
    }
}
