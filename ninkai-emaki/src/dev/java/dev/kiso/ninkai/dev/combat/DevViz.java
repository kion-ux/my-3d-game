package dev.kiso.ninkai.dev.combat;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.kiso.ninkai.combat.entity.JutsuBeam;
import dev.kiso.ninkai.combat.entity.JutsuEntity;
import dev.kiso.ninkai.combat.entity.JutsuProjectile;
import dev.kiso.ninkai.combat.entity.JutsuSerpent;
import dev.kiso.ninkai.combat.entity.JutsuWave;
import dev.kiso.ninkai.combat.entity.JutsuZone;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.common.NeoForge;

/** 術の実体の判定の形を、FXが無くても目で見えるようにする開発用の描画。 */
final class DevViz {
    private static boolean on;

    private DevViz() {}

    static void on() {
        if (!on) NeoForge.EVENT_BUS.addListener(DevViz::render);
        on = true;
    }

    private static void render(RenderLevelStageEvent e) {
        if (e.getStage() != RenderLevelStageEvent.Stage.AFTER_ENTITIES) return;
        Minecraft mc = Minecraft.getInstance();
        MultiBufferSource.BufferSource buf = mc.renderBuffers().bufferSource();
        PoseStack ps = e.getPoseStack();
        Vec3 cam = e.getCamera().getPosition();
        float pt = e.getPartialTick().getGameTimeDeltaPartialTick(true);
        ps.pushPose();
        ps.translate(-cam.x, -cam.y, -cam.z);
        for (JutsuEntity j : JutsuEntity.all(mc.level)) {
            int c = j.fxColor() == -1 ? 0xFFFFFF : j.fxColor();
            if (j instanceof JutsuWave w) wave(ps, buf, w, pt, c);
            else if (j instanceof JutsuSerpent s) {
                double len = s.visibleLength(pt);
                for (double d = 0; d < len; d += 0.5) cube(ps, buf, s.along(d, pt), s.radius() * (1 - 0.6 * d / Math.max(1, len)), d == 0 ? 0xFFFFFF : c);
            } else if (j instanceof JutsuBeam b) {
                Vec3 a = b.start(pt), z = b.end(pt);
                for (double d = 0, n = a.distanceTo(z); d < n; d += 0.6) cube(ps, buf, a.lerp(z, d / n), b.radius() * 0.6, c);
                cube(ps, buf, z, b.radius(), 0xFFFFFF);
            } else if (j instanceof JutsuZone z) {
                Vec3 p = z.at(pt);
                for (int i = 0; i < 28; i++) {
                    double a = i * Math.PI * 2 / 28 + (j.age() + pt) * 0.06;
                    for (int k = 0; k < 3; k++) cube(ps, buf, p.add(Math.cos(a) * z.radius(pt), k * z.height(pt) / 2, Math.sin(a) * z.radius(pt)), 0.12, c);
                }
            } else if (j instanceof JutsuProjectile) cube(ps, buf, j.getPosition(pt), 0.28, c);
        }
        ps.popPose();
        buf.endBatch();
    }

    private static void cube(PoseStack ps, MultiBufferSource buf, Vec3 p, double r, int c) {
        LevelRenderer.addChainedFilledBoxVertices(ps, buf.getBuffer(RenderType.debugFilledBox()), p.x - r, p.y - r, p.z - r, p.x + r, p.y + r, p.z + r,
            (c >> 16 & 255) / 255F, (c >> 8 & 255) / 255F, (c & 255) / 255F, 0.85F);
        LevelRenderer.renderLineBox(ps, buf.getBuffer(RenderType.lines()), new AABB(p, p).inflate(r), 0, 0, 0, 0.6F);
    }

    /** 高さの格子に面を張る。FX担当が津波を描く時のお手本でもある */
    private static void wave(PoseStack ps, MultiBufferSource buf, JutsuWave w, float pt, int c) {
        if (w.rowCount() < 2) return;
        VertexConsumer vc = buf.getBuffer(RenderType.debugQuads());
        double front = w.front(pt), back = Math.max(0, front - w.thickness());
        int nu = 16, nd = 24;
        for (int i = 0; i < nd; i++) {
            for (int k = 0; k < nu; k++) {
                double d0 = Mth.lerp(i / (double) nd, back, front), d1 = Mth.lerp((i + 1) / (double) nd, back, front);
                double u0 = k * 2.0 / nu - 1, u1 = (k + 1) * 2.0 / nu - 1;
                Vec3[] q = {w.surface(d0, u0, pt), w.surface(d1, u0, pt), w.surface(d1, u1, pt), w.surface(d0, u1, pt)};
                boolean bad = false;
                for (Vec3 p : q) bad |= Double.isNaN(p.y);
                if (bad) continue;
                float l = 0.55F + 0.45F * (float) (w.crest((d0 + d1) / 2, (u0 + u1) / 2, pt) / w.height()) - ((i + k) % 2 == 0 ? 0.08F : 0);
                for (Vec3 p : q) vc.addVertex(ps.last(), (float) p.x, (float) p.y + 0.02F, (float) p.z).setColor((c >> 16 & 255) / 255F * l, (c >> 8 & 255) / 255F * l, (c & 255) / 255F * l, 0.9F);
            }
        }
    }
}
