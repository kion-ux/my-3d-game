package dev.kiso.ninkai.client.world;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import dev.kiso.ninkai.util.NkId;
import dev.kiso.ninkai.world.block.RopeHookBlock;
import dev.kiso.ninkai.world.block.RopeHookBlockEntity;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** 引き綱の描画: たるんだ綱と、風に揺れる提灯・旗。提灯の胴は夜でも光って見える */
public final class RopeRenderer implements BlockEntityRenderer<RopeHookBlockEntity> {
    private static final ResourceLocation TEX = NkId.of("textures/entity/hikizuna.png");
    private static final float T = 64F;

    public RopeRenderer(BlockEntityRendererProvider.Context c) {}

    @Override
    public void render(RopeHookBlockEntity be, float pt, PoseStack ps, MultiBufferSource buf, int light, int overlay) {
        if (be.links().isEmpty() || be.getLevel() == null) {
            return;
        }
        RopeHookBlock.Style style = be.getBlockState().getValue(RopeHookBlock.STYLE);
        VertexConsumer vc = buf.getBuffer(RenderType.entityCutoutNoCull(TEX));
        float time = (be.getLevel().getGameTime() % 24000) + pt;
        BlockPos at = be.getBlockPos();
        for (BlockPos d : be.links()) {
            Vec3 a = new Vec3(0.5, 0.45, 0.5), b = new Vec3(d.getX() + 0.5, d.getY() + 0.45, d.getZ() + 0.5);
            double len = a.distanceTo(b);
            int seg = Math.max(6, (int) (len * 1.5));
            Vec3 prev = a;
            int l0 = lightAt(be, at, prev);
            for (int i = 1; i <= seg; i++) {
                Vec3 q = sway(RopeHookBlockEntity.point(a, b, i / (double) seg), i / (double) seg, time, at);
                int l1 = lightAt(be, at, q);
                rope(ps.last(), vc, prev, q, l0, l1);
                prev = q;
                l0 = l1;
            }
            if (style == RopeHookBlock.Style.NAWA) {
                continue;
            }
            int n = style == RopeHookBlock.Style.HATA ? Math.max(2, (int) (len / 0.95)) : RopeHookBlockEntity.lamps(at, at.offset(d));
            float yaw = (float) Math.toDegrees(Math.atan2(b.x - a.x, b.z - a.z));
            for (int i = 0; i < n; i++) {
                double t = (i + 0.5) / n;
                Vec3 q = sway(RopeHookBlockEntity.point(a, b, t), t, time, at);
                float ph = (at.getX() * 31 + at.getZ() * 17 + i * 23) % 97;
                float wind = (float) (Math.sin(time * 0.045 + ph) * 5 + Math.sin(time * 0.11 + ph * 2) * 2.5);
                ps.pushPose();
                ps.translate(q.x, q.y, q.z);
                ps.mulPose(Axis.YP.rotationDegrees(yaw));
                ps.mulPose(Axis.ZP.rotationDegrees(wind));
                ps.mulPose(Axis.XP.rotationDegrees(wind * 0.4F));
                if (style == RopeHookBlock.Style.HATA) {
                    flag(ps.last(), vc, i % 3, lightAt(be, at, q), time, ph);
                } else {
                    int kind = switch (style) {
                        case AKA -> 0;
                        case SHIRO -> 1;
                        case KI -> 2;
                        default -> i % 2;
                    };
                    lantern(ps.last(), vc, kind, lightAt(be, at, q));
                }
                ps.popPose();
            }
        }
    }

    private static Vec3 sway(Vec3 p, double t, float time, BlockPos seed) {
        double w = Math.sin(Math.PI * t) * (Math.sin(time * 0.05 + (seed.getX() + seed.getZ()) * 0.7) * 0.05);
        return p.add(w, 0, w * 0.6);
    }

    private static int lightAt(RopeHookBlockEntity be, BlockPos at, Vec3 p) {
        return LevelRenderer.getLightColor(be.getLevel(), BlockPos.containing(at.getX() + p.x, at.getY() + p.y - 0.4, at.getZ() + p.z));
    }

    private static void rope(PoseStack.Pose m, VertexConsumer vc, Vec3 a, Vec3 b, int la, int lb) {
        float r = 0.028F;
        double dx = b.x - a.x, dz = b.z - a.z, h = Math.max(1e-4, Math.sqrt(dx * dx + dz * dz));
        float nx = (float) (-dz / h) * r, nz = (float) (dx / h) * r, u1 = (float) (a.distanceTo(b) * 16 % 32);
        quad(m, vc, (float) a.x + nx, (float) a.y, (float) a.z + nz, (float) b.x + nx, (float) b.y, (float) b.z + nz, (float) b.x - nx, (float) b.y, (float) b.z - nz,
            (float) a.x - nx, (float) a.y, (float) a.z - nz, 0, 34, u1, 38, la, lb, 255);
        quad(m, vc, (float) a.x, (float) a.y + r, (float) a.z, (float) b.x, (float) b.y + r, (float) b.z, (float) b.x, (float) b.y - r, (float) b.z,
            (float) a.x, (float) a.y - r, (float) a.z, 0, 34, u1, 38, la, lb, 220);
    }

    private static void lantern(PoseStack.Pose m, VertexConsumer vc, int kind, int light) {
        int glow = LightTexture.FULL_BRIGHT, u = kind * 16;
        box(m, vc, -0.4F, -3F, 0.8F, 3F, 0, 30, 2, 2, light);                       // 吊り紐
        box(m, vc, -2.4F, -4.4F, 4.8F, 1.5F, 0, 30, 16, 4, light);                  // 上の輪
        box(m, vc, -3.6F, -5.6F, 7.2F, 1.3F, u, 0, 16, 3, glow);
        box(m, vc, -4.3F, -12.4F, 8.6F, 7F, u, 2, 16, 16, glow);                    // 胴
        box(m, vc, -3.6F, -13.6F, 7.2F, 1.3F, u, 17, 16, 3, glow);
        box(m, vc, -2.4F, -14.8F, 4.8F, 1.4F, 0, 30, 16, 4, light);                 // 下の輪
        box(m, vc, -0.5F, -17.2F, 1F, 2.4F, kind == 1 ? 36 : 2, kind == 1 ? 42 : 42, 3, 8, light);  // 房
    }

    private static void flag(PoseStack.Pose m, VertexConsumer vc, int kind, int light, float time, float ph) {
        float w = 0.36F, h = 0.62F, s = (float) Math.sin(time * 0.09 + ph) * 0.09F;
        // 綱に沿って張り、裾だけ風になびく
        quad(m, vc, 0, 0, -w / 2, 0, 0, w / 2, s, -h, w / 2, s * 1.4F, -h, -w / 2, kind * 16, 40, kind * 16 + 14, 58, light, light, 255);
    }

    private static void box(PoseStack.Pose m, VertexConsumer vc, float x, float y, float w, float h, float u, float v, float uw, float vh, int light) {
        float a = x / 16, b = (x + w) / 16, lo = y / 16, hi = (y + h) / 16;
        float u1 = u + uw, v1 = v + vh;
        quad(m, vc, a, hi, b, b, hi, b, b, lo, b, a, lo, b, u, v, u1, v1, light, light, 255);
        quad(m, vc, b, hi, a, a, hi, a, a, lo, a, b, lo, a, u, v, u1, v1, light, light, 255);
        quad(m, vc, b, hi, b, b, hi, a, b, lo, a, b, lo, b, u, v, u1, v1, light, light, 238);
        quad(m, vc, a, hi, a, a, hi, b, a, lo, b, a, lo, a, u, v, u1, v1, light, light, 238);
        quad(m, vc, a, hi, a, b, hi, a, b, hi, b, a, hi, b, u, v, u1, Math.min(v1, v + 3), light, light, 230);
        quad(m, vc, a, lo, b, b, lo, b, b, lo, a, a, lo, a, u, v, u1, Math.min(v1, v + 3), light, light, 200);
    }

    private static void quad(PoseStack.Pose m, VertexConsumer vc, float x0, float y0, float z0, float x1, float y1, float z1, float x2, float y2, float z2, float x3, float y3,
                             float z3, float u0, float v0, float u1, float v1, int la, int lb, int c) {
        // 光は面の向きによらず上向きの法線で受ける(薄い物が真っ黒にならないように)
        vc.addVertex(m, x0, y0, z0).setColor(c, c, c, 255).setUv(u0 / T, v0 / T).setOverlay(OverlayTexture.NO_OVERLAY).setLight(la).setNormal(m, 0, 1, 0);
        vc.addVertex(m, x1, y1, z1).setColor(c, c, c, 255).setUv(u1 / T, v0 / T).setOverlay(OverlayTexture.NO_OVERLAY).setLight(lb).setNormal(m, 0, 1, 0);
        vc.addVertex(m, x2, y2, z2).setColor(c, c, c, 255).setUv(u1 / T, v1 / T).setOverlay(OverlayTexture.NO_OVERLAY).setLight(lb).setNormal(m, 0, 1, 0);
        vc.addVertex(m, x3, y3, z3).setColor(c, c, c, 255).setUv(u0 / T, v1 / T).setOverlay(OverlayTexture.NO_OVERLAY).setLight(la).setNormal(m, 0, 1, 0);
    }

    @Override
    public boolean shouldRenderOffScreen(RopeHookBlockEntity be) { return true; }

    @Override
    public int getViewDistance() { return 128; }

    @Override
    public AABB getRenderBoundingBox(RopeHookBlockEntity be) { return be.bounds(); }
}
