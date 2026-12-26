package dev.kiso.ninkai.client.combat;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.kiso.ninkai.combat.CombatState;
import dev.kiso.ninkai.combat.effect.NkEffects;
import dev.kiso.ninkai.util.NkId;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

/**
 * 凍結した相手を包む氷。体を覆う多面体の塊と、足元から斜めに突き出す氷柱でできている。
 * 形は実体のIDから決まるので、全員に同じ形で見える。どのレンダラの実体にも効くよう、実体の描画とは別に描く。
 */
public final class IceRenderer {
    static final ResourceLocation ICE = NkId.of("textures/combat/ice.png");

    private IceRenderer() {}

    static void render(PoseStack pose, MultiBufferSource buffers, Vec3 cam, float partial) {
        Minecraft mc = Minecraft.getInstance();
        boolean first = mc.options.getCameraType().isFirstPerson();
        for (Entity e : mc.level.entitiesForRendering()) {
            if (!(e instanceof LivingEntity who) || !CombatState.has(e, NkEffects.FROZEN)) continue;
            if (first && e == mc.getCameraEntity() || e.isInvisible() || FrostLayer.isClear(e)) continue;
            Vec3 p = e.getPosition(partial);
            if (p.distanceToSqr(cam) > 80 * 80) continue;
            CombatState s = CombatState.get(e);
            if (s.frozenSince < 0 || s.frozenSince > e.tickCount) s.frozenSince = e.tickCount;
            float t = e.tickCount - s.frozenSince + partial;
            pose.pushPose();
            pose.translate(p.x - cam.x, p.y - cam.y, p.z - cam.z);
            int light = LevelRenderer.getLightColor(mc.level, BlockPos.containing(p.x, p.y + e.getBbHeight() * 0.5, p.z));
            encase(pose, buffers, e.getId(), e.getBbWidth(), e.getBbHeight(), t, light);
            pose.popPose();
        }
    }

    /**
     * 氷の塊を足元の原点に描く。術の演出（氷柱に閉じ込める等）からも使える。
     * @param t 凍り始めてからのtick
     */
    public static void encase(PoseStack pose, MultiBufferSource buffers, long seed, float w, float h, float t, int light) {
        VertexConsumer vc = buffers.getBuffer(RenderType.entityTranslucent(ICE));
        RandomSource r = RandomSource.create(seed * 7919L + 13);
        float grow = Mth.clamp(t / 4F, 0F, 1F);
        grow = 1F - (1F - grow) * (1F - grow) * (1F - grow);
        // 氷を少し明るく持ち上げる（暗い夜でも氷とわかるように）
        int block = Math.max(light & 0xF0, 0x60);
        light = light & 0xFFFF0000 | block;
        PoseStack.Pose last = pose.last();

        // ---- 体を包む塊: 7角の輪を5段
        int sides = 7;
        float rad = w * 0.72F + 0.12F, top = h * 1.06F * grow;
        float[] hs = {-0.05F, 0.22F, 0.55F, 0.85F, 1F}, rs = {1.28F, 1.08F, 1.0F, 0.72F, 0.22F};
        Vector3f[][] ring = new Vector3f[hs.length][sides];
        float turn = r.nextFloat() * 6.28F;
        for (int i = 0; i < hs.length; i++) {
            for (int k = 0; k < sides; k++) {
                float a = turn + (k + (r.nextFloat() - 0.5F) * 0.5F) * Mth.TWO_PI / sides;
                float d = rad * rs[i] * (0.86F + r.nextFloat() * 0.3F) * (0.4F + 0.6F * grow);
                ring[i][k] = new Vector3f(Mth.cos(a) * d, hs[i] * top + (i == 0 ? 0 : (r.nextFloat() - 0.5F) * h * 0.09F), Mth.sin(a) * d);
            }
        }
        for (int i = 0; i + 1 < hs.length; i++) {
            for (int k = 0; k < sides; k++) {
                int n = (k + 1) % sides;
                quad(last, vc, ring[i][k], ring[i][n], ring[i + 1][n], ring[i + 1][k], light, 0.52F, k * 0.31F + i * 0.17F, 1F);
            }
        }
        Vector3f tip = new Vector3f((r.nextFloat() - 0.5F) * w * 0.3F, top * 1.12F, (r.nextFloat() - 0.5F) * w * 0.3F);
        for (int k = 0; k < sides; k++) {
            Vector3f a = ring[hs.length - 1][k], b = ring[hs.length - 1][(k + 1) % sides];
            quad(last, vc, a, b, tip, tip, light, 0.6F, k * 0.2F, 1F);
        }

        // ---- 突き出す氷柱
        int n = Mth.clamp(Math.round(5 + w * 4), 6, 16);
        for (int i = 0; i < n; i++) {
            float a = (i + r.nextFloat() * 0.6F) * Mth.TWO_PI / n;
            float delay = 1F + r.nextFloat() * 4F;
            float k = Mth.clamp((t - delay) / 3F, 0F, 1F);
            float base = r.nextFloat(), y = i % 3 == 0 ? h * (0.3F + base * 0.3F) : 0F;
            float len = (0.35F + r.nextFloat() * 0.55F) * (0.5F + w * 0.55F + h * 0.14F) * (y > 0 ? 0.6F : 1F);
            float thick = len * (0.14F + r.nextFloat() * 0.07F);
            float lean = 0.45F + r.nextFloat() * 0.65F;
            if (k <= 0) continue;
            k = 1F - (1F - k) * (1F - k);
            Vector3f root = new Vector3f(Mth.cos(a) * rad * 0.75F, y, Mth.sin(a) * rad * 0.75F);
            Vector3f dir = new Vector3f(Mth.cos(a) * lean, 1F, Mth.sin(a) * lean).normalize();
            crystal(last, vc, root, dir, len * k, thick * (0.5F + 0.5F * k), light, r.nextFloat(), 0.72F);
        }
    }

    /** 先の尖った6角の結晶 */
    static void crystal(PoseStack.Pose pose, VertexConsumer vc, Vector3f root, Vector3f dir, float len, float r, int light, float uv, float alpha) {
        Vector3f side = Math.abs(dir.y) > 0.95F ? new Vector3f(1, 0, 0) : new Vector3f(dir.z, 0, -dir.x).normalize();
        Vector3f up = new Vector3f(dir).cross(side);
        int n = 6;
        Vector3f[] a = new Vector3f[n], b = new Vector3f[n];
        for (int i = 0; i < n; i++) {
            float t = i * Mth.TWO_PI / n;
            Vector3f o = new Vector3f(side).mul(Mth.cos(t)).add(new Vector3f(up).mul(Mth.sin(t)));
            a[i] = new Vector3f(root).add(new Vector3f(o).mul(r));
            b[i] = new Vector3f(root).add(new Vector3f(dir).mul(len * 0.72F)).add(new Vector3f(o).mul(r * 0.82F));
        }
        Vector3f tip = new Vector3f(root).add(new Vector3f(dir).mul(len));
        for (int i = 0; i < n; i++) {
            int j = (i + 1) % n;
            quad(pose, vc, a[i], a[j], b[j], b[i], light, alpha, uv + i * 0.13F, 0.5F);
            quad(pose, vc, b[i], b[j], tip, tip, light, alpha, uv + i * 0.13F + 0.4F, 0.5F);
        }
    }

    private static void quad(PoseStack.Pose pose, VertexConsumer vc, Vector3f a, Vector3f b, Vector3f c, Vector3f d, int light, float alpha, float uv, float uvScale) {
        Vector3f n = new Vector3f(b).sub(a).cross(new Vector3f(c).sub(a));
        if (n.lengthSquared() < 1.0E-9F) return;
        n.normalize();
        // 上を向いた面ほど白く、下や横は青く沈ませる。面ごとの差が結晶らしさになる
        float up = n.y * 0.5F + 0.5F, facet = 0.80F + 0.20F * Math.abs(n.x * 0.8F + n.z * 0.35F);
        int cr = (int) (255 * Mth.clamp((0.62F + 0.38F * up) * facet, 0, 1)), cg = (int) (255 * Mth.clamp((0.80F + 0.20F * up) * facet, 0, 1)), cb = (int) (255 * Mth.clamp(facet + 0.1F, 0, 1));
        int color = (int) (255 * alpha) << 24 | cr << 16 | cg << 8 | cb;
        float w = a.distance(b) * uvScale, h = a.distance(d.equals(c) ? c : d) * uvScale;
        put(pose, vc, a, uv, h, n, light, color);
        put(pose, vc, b, uv + w, h, n, light, color);
        put(pose, vc, c, uv + w, 0, n, light, color);
        put(pose, vc, d, uv, 0, n, light, color);
    }

    private static void put(PoseStack.Pose pose, VertexConsumer vc, Vector3f p, float u, float v, Vector3f n, int light, int color) {
        vc.addVertex(pose, p.x, p.y, p.z).setColor(color).setUv(u, v).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(pose, n.x, n.y, n.z);
    }
}
