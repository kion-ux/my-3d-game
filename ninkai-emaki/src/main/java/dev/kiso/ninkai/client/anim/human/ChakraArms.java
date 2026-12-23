package dev.kiso.ninkai.client.anim.human;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.kiso.ninkai.client.model.NkClock;
import dev.kiso.ninkai.util.NkId;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.util.Mth;

/** 印を結ぶほど腕の先に満ちていくチャクラの光（三人称）。一人称は {@link #color} と {@link #TYPE} を使って自分で描く */
public final class ChakraArms extends RenderLayer<AbstractClientPlayer, PlayerModel<AbstractClientPlayer>> {
    /** 足し算の光。色の強さがそのまま光の強さになる */
    public static final RenderType TYPE = RenderType.eyes(NkId.of("textures/nk/chakra.png"));

    public ChakraArms(RenderLayerParent<AbstractClientPlayer, PlayerModel<AbstractClientPlayer>> parent) {
        super(parent);
    }

    /** 重ねる色。光っていなければ 0 */
    public static int color(HumanAnimator a, float partial) {
        float k = a.aura(partial);
        if (k < 0.03F) return 0;
        k *= 0.85F + 0.15F * Mth.sin((float) ((NkClock.now() * 0.9) % (Math.PI * 2)));
        int c = a.auraColor();
        return 0xFF000000 | (int) ((c >> 16 & 255) * k) << 16 | (int) ((c >> 8 & 255) * k) << 8 | (int) ((c & 255) * k);
    }

    /** 模様の流れ(テクセル)。必ず0より大きい */
    public static float flow() {
        return (float) (NkClock.now() * 1.3 % 64) + 0.01F;
    }

    @Override
    public void render(PoseStack pose, MultiBufferSource buffers, int light, AbstractClientPlayer p, float swing, float amount, float partial, float age, float yaw, float pitch) {
        HumanAnimator a = HumanAnimator.peek(p);
        if (a == null || PlayerPoser.current() == null || p.isInvisible()) return;
        int c = color(a, partial);
        if (c != 0) PlayerPoser.glowArms(getParentModel(), pose, buffers.getBuffer(TYPE), light, c, flow());
    }
}
