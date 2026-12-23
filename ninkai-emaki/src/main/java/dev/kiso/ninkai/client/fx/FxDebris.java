package dev.kiso.ninkai.client.fx;

import com.mojang.blaze3d.vertex.PoseStack;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;

/** 飛び散るブロック片。見た目だけのもので、転がって跳ね、縮んで消える。 */
public final class FxDebris {
    private static final List<Chunk> CHUNKS = new ArrayList<>();
    private static final BlockPos.MutableBlockPos POS = new BlockPos.MutableBlockPos();

    private static final class Chunk {
        BlockState state;
        double x, y, z, ox, oy, oz;
        float vx, vy, vz, size, age, life, wx, wy, wz, stretch;
        final Quaternionf rot = new Quaternionf(), prev = new Quaternionf();
        boolean rest;
    }

    private FxDebris() {}

    static void clear() {
        CHUNKS.clear();
    }

    static boolean isEmpty() {
        return CHUNKS.isEmpty();
    }

    static int size() {
        return CHUNKS.size();
    }

    /**
     * @param from 欠片の元になる場所。その真下で最初に見つかったブロックの見た目を使う
     * @param power 飛ぶ勢い（0.3=小 0.8=大爆発） @param size 1片の大きさ（ブロック）
     */
    public static void burst(ClientLevel level, Vec3 from, Vec3 dir, float spread, float power, int count, float size, RandomSource r) {
        BlockState under = below(level, from);
        if (under != null) burst(level, under, from, dir, spread, power, count, size, r);
    }

    public static void burst(ClientLevel level, BlockState state, Vec3 from, Vec3 dir, float spread, float power, int count, float size, RandomSource r) {
        if (state.getRenderShape() != RenderShape.MODEL) return;
        if (Minecraft.getInstance().gameRenderer.getMainCamera().getPosition().distanceToSqr(from) > 64 * 64) return;
        count = Math.min(count, FxQuality.maxDebris() - CHUNKS.size());
        Vec3 d = dir.lengthSqr() < 1e-6 ? new Vec3(0, 1, 0) : dir.normalize();
        for (int i = 0; i < count; i++) {
            Chunk c = new Chunk();
            c.state = state;
            Vec3 v = d.add((r.nextFloat() * 2 - 1) * spread, (r.nextFloat() * 2 - 1) * spread * 0.6, (r.nextFloat() * 2 - 1) * spread).scale(power * (0.45 + 0.75 * r.nextFloat()));
            c.x = c.ox = from.x + (r.nextFloat() - 0.5) * 0.6;
            c.y = c.oy = from.y + 0.1 + r.nextFloat() * 0.3;
            c.z = c.oz = from.z + (r.nextFloat() - 0.5) * 0.6;
            c.vx = (float) v.x;
            c.vy = (float) v.y;
            c.vz = (float) v.z;
            c.size = size * (0.45F + 0.8F * r.nextFloat() * r.nextFloat() + 0.2F * r.nextFloat());
            c.stretch = 0.6F + 0.7F * r.nextFloat();
            c.life = 26 + r.nextInt(26);
            c.wx = (r.nextFloat() * 2 - 1) * 0.5F;
            c.wy = (r.nextFloat() * 2 - 1) * 0.5F;
            c.wz = (r.nextFloat() * 2 - 1) * 0.5F;
            c.rot.rotationXYZ(r.nextFloat() * 6, r.nextFloat() * 6, r.nextFloat() * 6);
            c.prev.set(c.rot);
            CHUNKS.add(c);
        }
    }

    /** 決まった速さで1片だけ飛ばす（壊れたブロックをその場から飛ばす時に）。size は一辺（ブロック） */
    public static void launch(BlockState state, Vec3 at, Vec3 velocity, float size, int life, RandomSource r) {
        if (state.getRenderShape() != RenderShape.MODEL || CHUNKS.size() >= FxQuality.maxDebris()) return;
        Chunk c = new Chunk();
        c.state = state;
        c.x = c.ox = at.x;
        c.y = c.oy = at.y;
        c.z = c.oz = at.z;
        c.vx = (float) velocity.x;
        c.vy = (float) velocity.y;
        c.vz = (float) velocity.z;
        c.size = size;
        c.stretch = 0.8F + 0.4F * r.nextFloat();
        c.life = life;
        c.wx = (r.nextFloat() * 2 - 1) * 0.4F;
        c.wy = (r.nextFloat() * 2 - 1) * 0.4F;
        c.wz = (r.nextFloat() * 2 - 1) * 0.4F;
        CHUNKS.add(c);
    }

    /** 足元のブロック。地面の色で塵や破片を作る時に使う */
    @javax.annotation.Nullable
    public static BlockState below(ClientLevel level, Vec3 p) {
        for (int i = 0; i < 4; i++) {
            BlockState s = level.getBlockState(POS.set(p.x, p.y + 0.4 - i, p.z));
            if (!s.isAir() && !s.getCollisionShape(level, POS).isEmpty()) return s;
        }
        return null;
    }

    static void tick(ClientLevel level) {
        for (int i = CHUNKS.size() - 1; i >= 0; i--) {
            Chunk c = CHUNKS.get(i);
            c.ox = c.x;
            c.oy = c.y;
            c.oz = c.z;
            c.prev.set(c.rot);
            if (++c.age >= c.life) {
                CHUNKS.set(i, CHUNKS.get(CHUNKS.size() - 1));
                CHUNKS.remove(CHUNKS.size() - 1);
                continue;
            }
            if (c.rest) continue;
            c.vy -= 0.045F;
            c.vx *= 0.985F;
            c.vz *= 0.985F;
            float r = c.size * 0.4F;
            c.y += c.vy;
            if (c.vy < 0 && blocked(level, c.x, c.y - r, c.z)) {
                c.y = c.oy;
                if (c.vy > -0.10F) {
                    c.rest = true;
                } else {
                    c.vy *= -0.42F;
                    c.vx *= 0.68F;
                    c.vz *= 0.68F;
                    float k = c.vx;
                    c.wx = c.vz * 1.6F;
                    c.wz = -k * 1.6F;
                    c.wy *= 0.6F;
                }
            }
            c.x += c.vx;
            if (blocked(level, c.x, c.y, c.z)) {
                c.x = c.ox;
                c.vx *= -0.4F;
            }
            c.z += c.vz;
            if (blocked(level, c.x, c.y, c.z)) {
                c.z = c.oz;
                c.vz *= -0.4F;
            }
            if (!c.rest) c.rot.premul(new Quaternionf().rotationXYZ(c.wx, c.wy, c.wz));
        }
    }

    private static boolean blocked(ClientLevel level, double x, double y, double z) {
        BlockState s = level.getBlockState(POS.set(x, y, z));
        return !s.isAir() && s.isCollisionShapeFullBlock(level, POS);
    }

    static void render(PoseStack ps, MultiBufferSource buffers, Vec3 cam, float partial) {
        Minecraft mc = Minecraft.getInstance();
        Quaternionf q = new Quaternionf();
        for (Chunk c : CHUNKS) {
            double x = c.ox + (c.x - c.ox) * partial, y = c.oy + (c.y - c.oy) * partial, z = c.oz + (c.z - c.oz) * partial;
            float a = c.age + partial, s = c.size * Math.min(1F, a / 1.5F + 0.5F) * Math.min(1F, (c.life - a) / 9F);
            if (s <= 0.01F) continue;
            ps.pushPose();
            ps.translate(x - cam.x, y - cam.y, z - cam.z);
            ps.mulPose(c.prev.slerp(c.rot, partial, q));
            ps.scale(s, s * c.stretch, s * (1.6F - c.stretch * 0.6F));
            ps.translate(-0.5F, -0.5F, -0.5F);
            int light = LevelRenderer.getLightColor(mc.level, POS.set(x, y + 0.3, z));
            mc.getBlockRenderer().renderSingleBlock(c.state, ps, buffers, light, OverlayTexture.NO_OVERLAY, net.neoforged.neoforge.client.model.data.ModelData.EMPTY, null);
            ps.popPose();
        }
    }
}
