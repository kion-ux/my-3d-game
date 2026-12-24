package dev.kiso.ninkai.client.combat;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.kiso.ninkai.combat.net.RisePayload;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

/** 地面からせり上がる土壁・岩槍と、時間切れで沈んでいく姿。本物のブロックと入れ替わるまでの間を埋める。 */
public final class RiseRenderer {
    private static final List<Active> ACTIVE = new ArrayList<>();

    private RiseRenderer() {}

    private static final class Active {
        final RisePayload.Column column;
        final boolean sink;
        final int ticks;
        int age;

        Active(RisePayload.Column column, boolean sink, int ticks) {
            this.column = column;
            this.sink = sink;
            this.ticks = ticks;
        }

        /** 地面からの出具合 0..1 */
        float out(float partial) {
            float k = Mth.clamp((age + partial - column.delay()) / ticks, 0F, 1F);
            if (sink) return 1F - k * k;
            // 勢いよく出て、わずかに行き過ぎて戻る
            float b = 1.5F, u = k - 1F;
            return 1F + u * u * ((b + 1F) * u + b);
        }
    }

    public static void handle(RisePayload p) {
        for (RisePayload.Column c : p.columns()) if (ACTIVE.size() < 3000) ACTIVE.add(new Active(c, p.sink(), p.riseTicks()));
    }

    static void tick(ClientLevel level) {
        for (int i = ACTIVE.size() - 1; i >= 0; i--) {
            Active a = ACTIVE.get(i);
            a.age++;
            int run = a.age - a.column.delay();
            BlockPos b = a.column.base();
            if (run >= 0 && run < a.ticks && a.column.states().length > 0) {
                BlockState s = a.column.states()[0];
                for (int k = 0; k < (a.sink ? 1 : 3); k++) {
                    level.addParticle(new BlockParticleOption(ParticleTypes.BLOCK, s), b.getX() + level.random.nextDouble(), b.getY() + 0.05, b.getZ() + level.random.nextDouble(),
                        (level.random.nextDouble() - 0.5) * 0.3, 0.25, (level.random.nextDouble() - 0.5) * 0.3);
                }
            }
            // 立ち上がりは本物が届いてから消す。届かない場合も居残らせない
            boolean landed = !level.getBlockState(b).isAir() || run > a.ticks + 8;
            // 本物が届いても、その区画の描き直しが済むまで少し重ねておく（一瞬の穴を防ぐ）
            if (run >= a.ticks + (a.sink ? 0 : 4) && (a.sink || landed)) ACTIVE.remove(i);
        }
    }

    static void clear() {
        ACTIVE.clear();
    }

    static void render(PoseStack pose, MultiBufferSource buffers, Vec3 cam, float partial) {
        if (ACTIVE.isEmpty()) return;
        Minecraft mc = Minecraft.getInstance();
        for (Active a : ACTIVE) {
            if (!a.sink && a.age + partial < a.column.delay()) continue;
            BlockState[] states = a.column.states();
            BlockPos b = a.column.base();
            float out = a.out(partial);
            float drop = -states.length * (1F - out);
            for (int i = 0; i < states.length; i++) {
                if (states[i].getRenderShape() != RenderShape.MODEL || i + drop < -1.05F) continue;
                pose.pushPose();
                // 隣の列と面が重なってちらつかないよう、ほんの少しだけ細くする
                pose.translate(b.getX() - cam.x + 0.002, b.getY() + i + drop - cam.y, b.getZ() - cam.z + 0.002);
                pose.scale(0.996F, 1F, 0.996F);
                int light = LevelRenderer.getLightColor(mc.level, b.above(i));
                if (light == 0) light = LevelRenderer.getLightColor(mc.level, b.above(states.length));
                mc.getBlockRenderer().renderSingleBlock(states[i], pose, buffers, light, OverlayTexture.NO_OVERLAY,
                    net.neoforged.neoforge.client.model.data.ModelData.EMPTY, null);
                pose.popPose();
            }
        }
    }
}
