package dev.kiso.ninkai.client.item.tool;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.kiso.ninkai.util.NkId;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/** 縄と糸。点の列に沿う四角い断面の筒で、太さの分だけ本当に立体に見える */
final class Cord {
    static final ResourceLocation ROPE = NkId.of("textures/entity/rope.png"), WIRE = NkId.of("textures/entity/wire.png");

    private Cord() {}

    /**
     * @param origin pose の原点のワールド座標
     * @param pts ワールド座標の点の列
     * @param r 太さの半分(ブロック)
     * @param turn 1ブロックで絵が何回繰り返すか
     */
    static void draw(PoseStack pose, MultiBufferSource buffers, Level level, Vec3 origin, Vec3[] pts, float r, ResourceLocation tex, float turn) {
        VertexConsumer out = buffers.getBuffer(RenderType.entityCutoutNoCull(tex));
        PoseStack.Pose p = pose.last();
        Vec3 up = null, a = null;
        Vec3[] before = null;
        float v = 0;
        int lightBefore = 0;
        for (int i = 0; i < pts.length; i++) {
            Vec3 t = pts[Math.min(i + 1, pts.length - 1)].subtract(pts[Math.max(i - 1, 0)]).normalize();
            Vec3 ref = up == null ? Math.abs(t.y) > 0.95 ? new Vec3(1, 0, 0) : new Vec3(0, 1, 0) : up;
            Vec3 side = t.cross(ref).normalize();
            up = side.cross(t).normalize();
            Vec3 at = pts[i].subtract(origin);
            Vec3[] ring = {at.add(side.scale(r)), at.add(up.scale(r)), at.subtract(side.scale(r)), at.subtract(up.scale(r))};
            int light = LevelRenderer.getLightColor(level, BlockPos.containing(pts[i]));
            if (before != null) {
                float v1 = v + (float) at.distanceTo(a) * turn;
                for (int k = 0; k < 4; k++) {
                    int n = (k + 1) & 3;
                    Vec3 normal = ring[k].add(ring[n]).subtract(at.scale(2)).normalize();
                    float u0 = k / 4F, u1 = (k + 1) / 4F;
                    put(out, p, before[k], normal, u0, v, lightBefore);
                    put(out, p, ring[k], normal, u0, v1, light);
                    put(out, p, ring[n], normal, u1, v1, light);
                    put(out, p, before[n], normal, u1, v, lightBefore);
                }
                v = v1;
            }
            before = ring;
            lightBefore = light;
            a = at;
        }
    }

    private static void put(VertexConsumer out, PoseStack.Pose p, Vec3 at, Vec3 n, float u, float v, int light) {
        out.addVertex(p, (float) at.x, (float) at.y, (float) at.z).setColor(-1).setUv(u, v).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(p, (float) n.x, (float) n.y, (float) n.z);
    }
}
