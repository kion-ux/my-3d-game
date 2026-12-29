package dev.kiso.ninkai.client.yasha.nana;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.kiso.ninkai.client.anim.human.PlayerPoser;
import dev.kiso.ninkai.client.anim.human.Wield;
import dev.kiso.ninkai.client.combat.melee.MeleeTrails;
import dev.kiso.ninkai.client.entity.NpcRenderer.Mood;
import dev.kiso.ninkai.client.model.NkHumanoidPose;
import dev.kiso.ninkai.client.model.NkItemRenderer;
import dev.kiso.ninkai.client.model.NkModelInstance;
import dev.kiso.ninkai.client.yasha.Butai;
import dev.kiso.ninkai.client.yasha.Kao;
import dev.kiso.ninkai.entity.yasha.Yasha;
import dev.kiso.ninkai.entity.yasha.Yasha.Scene;
import dev.kiso.ninkai.entity.yasha.YashaItems;
import dev.kiso.ninkai.entity.yasha.nana.Nana;
import dev.kiso.ninkai.entity.yasha.nana.NanaShibai;
import javax.annotation.Nullable;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.IEventBus;
import org.joml.Matrix4f;

/** 名無の描き方。白い面に表情は無い。罅・刀・面の様子は、配られた {@link Nana.Sugata} の通りに見える。面の下の顔は、見ている本人の顔 */
public final class NanaKao extends Kao {
    private static final Matrix4f ATAMA = new Matrix4f();

    public NanaKao(IEventBus modBus) {
        NanaButai.register();
        Utsushie.init(modBus);
        NkItemRenderer.register(YashaItems.NANASHI, "item/nanashi", (stack, holder, ctx, m) -> {
            Nana.Sugata s = Nana.sugata(stack);
            m.visible("root", (s == null || s.nuki()) && (!(holder instanceof Yasha y) || NanaButai.karada(y)));
        });
        MeleeTrails.blade(YashaItems.NANASHI, 3F, 16F, 0.11F);
        MeleeTrails.register("nanashi", NanaFx::sweep);
        Wield.register(new Wield(s -> s.is(YashaItems.NANASHI.get())).stance("sword_kamae").run("sword_run").rest("sword_osame", "sword_run_osame").grip(4.4F).ninja());
    }

    public static void event(@Nullable Entity e, Vec3 pos, String arg) {
        NanaFx.event(e, pos, arg);
    }

    public static void clear() {
        Suikyou.clear();
        Hikari.clear();
    }

    @Override
    protected String idle(Yasha y) {
        return "player/nana_tatsu";
    }

    @Override
    protected String guard(Yasha y) {
        return "player/nana_kamae";
    }

    @Override
    protected boolean guards(Yasha y) {
        return y.scene() == Scene.FIGHT && y.move() != NanaShibai.KAGAMINI && Nana.sugata(y).nuki();
    }

    @Override
    protected String walk(Yasha y) {
        return y.scene() == Scene.FIGHT ? "player/nana_susumu" : "player/nana_aruku";
    }

    @Override
    protected float stride() {
        return 2.4F;
    }

    /** 面の下で何を思っているかは、誰にも分からない */
    @Override
    protected Mood mood(Yasha y) {
        return Mood.NORMAL;
    }

    @Override
    protected boolean mieru(Yasha y) {
        return NanaButai.karada(y);
    }

    @Override
    protected void animate(Yasha y, NkModelInstance m, float partial) {
        Nana.Sugata s = Nana.sugata(y);
        boolean men = s.wareme() < 3;
        for (int i = 0; i < 4; i++) {
            m.visible("ware_1_" + i, men && s.wareme() >= 1);
            m.visible("ware_2_" + i, men && s.wareme() >= 2);
        }
        m.visible("men", men);
        m.visible("menhimo", men);
        m.visible("sword_hilt", !s.nuki());
        // 鏡になる。相手のすることを、左右を入れ替えて、そのままする
        if (y.move() == NanaShibai.KAGAMINI && y.moveAge() >= 46 && y.foe() instanceof AbstractClientPlayer p) {
            NkHumanoidPose h = m.animator.humanoid();
            if (h != null) h.utsusu(PlayerPoser.pose(p, partial), true, Math.min(1, (y.moveAge() - 46 + partial) / 12F) * (1 - Math.min(1, m.animator.actionWeight())));
        }
    }

    /** 面が落ちた後の顔。頭の前に、見ている本人の顔を置く */
    @Override
    protected void kasaneru(Yasha y, NkModelInstance m, PoseStack pose, Matrix4f root, MultiBufferSource buffers, int light) {
        LocalPlayer p = Minecraft.getInstance().player;
        if (p == null || y.isInvisible() || Nana.sugata(y).wareme() < 3 || !m.matrix("head", ATAMA)) return;
        Matrix4f all = new Matrix4f(pose.last().pose()).mul(root).mul(ATAMA);
        VertexConsumer b = buffers.getBuffer(RenderType.entityCutoutNoCull(p.getSkin().texture()));
        ita(b, all, 4.0F, 4.06F, 8, light);
        ita(b, all, 4.2F, 4.34F, 40, light);
    }

    /** 皮の顔の一枚。+X=本人の右、-Z=前。皮の左端は、向かって左＝本人の右 */
    private static void ita(VertexConsumer b, Matrix4f m, float w, float mae, int u, int light) {
        float t = w - 4, u0 = u / 64F, u1 = (u + 8) / 64F, v0 = 8 / 64F, v1 = 16 / 64F;
        ten(b, m, w, 8 + t, -mae, u0, v0, light);
        ten(b, m, -w, 8 + t, -mae, u1, v0, light);
        ten(b, m, -w, -t, -mae, u1, v1, light);
        ten(b, m, w, -t, -mae, u0, v1, light);
    }

    private static void ten(VertexConsumer b, Matrix4f m, float x, float y, float z, float u, float v, int light) {
        b.addVertex(m, x, y, z).setColor(-1).setUv(u, v).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(0, 1, 0);
    }

    @Override
    protected Butai stage(Yasha y) {
        return new NanaButai(y);
    }
}
