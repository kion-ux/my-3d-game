package dev.kiso.ninkai.client.item;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.kiso.ninkai.client.anim.human.FpFrame;
import dev.kiso.ninkai.client.anim.human.PlayerPoser;
import dev.kiso.ninkai.client.anim.rig.Pose;
import dev.kiso.ninkai.client.anim.rig.Rig;
import dev.kiso.ninkai.client.fx.FxAnchor;
import dev.kiso.ninkai.client.model.NkClock;
import dev.kiso.ninkai.client.model.NkDraw;
import dev.kiso.ninkai.client.model.NkModelInstance;
import dev.kiso.ninkai.item.NkItems;
import dev.kiso.ninkai.item.scroll.JutsuScrolls;
import dev.kiso.ninkai.item.scroll.MakimonoItem;
import dev.kiso.ninkai.item.scroll.TornMakimonoItem;
import dev.kiso.ninkai.jutsu.Jutsu;
import dev.kiso.ninkai.jutsu.JutsuRank;
import java.util.Locale;
import java.util.Map;
import java.util.WeakHashMap;
import javax.annotation.Nullable;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.RenderHandEvent;
import net.neoforged.neoforge.client.event.RenderPlayerEvent;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/**
 * 両手の間に持つ物: 開いた巻物、継ぎ合わせる切れ端、感応紙。
 * 手の場所から毎フレーム決めるので、腕が開けば紙も伸び、腕が揺れれば紙も揺れる。一人称と三人称で同じ式を使う。
 */
final class OpenScroll {
    private static final float TILT = -16F, WIDEST = 11F;
    /** 読んでいる人ごとの紙 */
    private static final Map<LivingEntity, Sheet> SHEETS = new WeakHashMap<>();
    private static final FpFrame FRAME = new FpFrame();

    private OpenScroll() {}

    private static final class Sheet {
        final NkModelInstance scroll = new NkModelInstance("item/makimono_open"), torn = new NkModelInstance("item/yabure_makimono"), paper = new NkModelInstance("item/kannoushi");
        /** 開いた半幅(px) */
        float half = 1F;

        Sheet() {
            scroll.animator.add((m, motion, time, dt) -> {
                int l = m.bone("roll_l"), r = m.bone("roll_r");
                m.scale(m.bone("paper"), half / 7F, 1F, 1F);
                m.offset(l, 7F - half, 0F, 0F);
                m.offset(r, half - 7F, 0F, 0F);
                // 開くにつれて軸が回る
                m.rotate(l, 0F, half * 40F, 0F);
                m.rotate(r, 0F, -half * 40F, 0F);
            });
        }
    }

    /** 両手の物を描く使い方をしているか */
    static boolean reading(LivingEntity p) {
        if (!p.isUsingItem()) return false;
        ItemStack s = p.getUseItem();
        return s.getItem() instanceof MakimonoItem || s.getItem() instanceof TornMakimonoItem || s.is(NkItems.KANNOUSHI.get());
    }

    static float age(LivingEntity p, float partial) {
        return p.getTicksUsingItem() + partial;
    }

    /** 両手の先から決まる紙の枠。原点=紙の中央、+Z=読み手、px */
    private record Frame(Matrix4f at, float half) {}

    private static Frame between(Vector3f r, Vector3f l, boolean fp) {
        Vector3f mid = new Vector3f(r).add(l).mul(0.5F), across = new Vector3f(r).sub(l);
        float half = Math.max(0.6F, across.length() * 0.5F - 0.4F);
        // 両手の高さの差に合わせて傾く
        float roll = (float) Math.atan2(across.y, Math.max(0.5F, Math.hypot(across.x, across.z))), yaw = (float) Math.atan2(-across.z, Math.max(0.5F, across.x));
        Matrix4f m = new Matrix4f().translation(mid.x, mid.y + (fp ? 3.0F : 2.6F), mid.z + (fp ? -0.6F : 0F)).rotateY(yaw).rotateZ(roll).rotateX(TILT * Mth.DEG_TO_RAD);
        return new Frame(m, half);
    }

    // ------------------------------------------------------------ 一人称

    static void view(RenderHandEvent e, LocalPlayer p) {
        if (!reading(p) || !HeldView.frame(p, e.getPartialTick(), FRAME) || Math.max(FRAME.busy[0], FRAME.busy[1]) < 0.3F) return;
        Frame f = between(HeldView.tip(FRAME, 0), HeldView.tip(FRAME, 1), true);
        paint(p, p.getUseItem(), f, e.getPoseStack(), new Matrix4f().scaling(1F / 16F), e.getMultiBufferSource(), e.getPackedLight(), age(p, e.getPartialTick()));
    }

    // ------------------------------------------------------------ 三人称

    static void player(RenderPlayerEvent.Post e) {
        if (!(e.getEntity() instanceof AbstractClientPlayer p) || !reading(p) || p.isInvisible() || Minecraft.getInstance().screen instanceof AbstractContainerScreen<?>) return; // 持ち物欄の人形には描かない
        Pose b = PlayerPoser.pose(p, e.getPartialTick());
        Matrix4f root = new Matrix4f();
        PlayerPoser.root(p, e.getPartialTick(), root);
        paint(p, p.getUseItem(), between(tip(b, Rig.HAND_R), tip(b, Rig.HAND_L), false), e.getPoseStack(), root, e.getMultiBufferSource(), e.getPackedLight(), age(p, e.getPartialTick()));
    }

    private static Vector3f tip(Pose b, int hand) {
        return b.wrot[hand].transform(new Vector3f(0F, -Rig.HAND, 0F)).add(b.wpos[hand]);
    }

    // ------------------------------------------------------------ 描く

    private static void paint(LivingEntity who, ItemStack stack, Frame f, PoseStack pose, Matrix4f space, MultiBufferSource buffers, int light, float age) {
        Matrix4f m = new Matrix4f(space).mul(f.at);
        Sheet s = SHEETS.computeIfAbsent(who, k -> new Sheet());
        if (stack.getItem() instanceof MakimonoItem) scroll(s, JutsuScrolls.jutsu(stack), f.half, age, m, pose, buffers, light);
        else if (stack.getItem() instanceof TornMakimonoItem) torn(s.torn, f.half, m, pose, buffers, light);
        else {
            ItemLooks.ink(stack, s.paper);
            draw(s.paper, m.translate(0F, 1F, 0F).rotateX(78F * Mth.DEG_TO_RAD).scale(fp(who) ? 0.95F : 1.1F), pose, buffers, light);
        }
    }

    private static boolean fp(LivingEntity who) {
        return who instanceof AbstractClientPlayer p && FxAnchor.firstPerson(p);
    }

    private static void scroll(Sheet s, @Nullable Jutsu j, float half, float age, Matrix4f m, PoseStack pose, MultiBufferSource buffers, int light) {
        if (j == null) return;
        s.half = Math.min(half, WIDEST);
        for (JutsuRank r : JutsuRank.values()) {
            String n = r.name().toLowerCase(Locale.ROOT);
            for (String part : new String[] {"back_", "cap_l_", "cap_r_"}) s.scroll.visible(part + n, r == j.rank());
        }
        s.scroll.tint("school", j.school().main);
        // 焼き付いた後は火の粉になって消える
        s.scroll.dissolveStyle = NkModelInstance.Dissolve.EMBER;
        s.scroll.dissolveSweep = 0F;
        s.scroll.dissolve = Mth.clamp((age - MakimonoItem.BURN) / 8F, 0F, 1F);
        draw(s.scroll, m, pose, buffers, light);
    }

    /** 三つの切れ端。左右の手から寄って重なる */
    private static void torn(NkModelInstance torn, float half, Matrix4f m, PoseStack pose, MultiBufferSource buffers, int light) {
        for (int i = -1; i <= 1; i++) {
            Matrix4f one = new Matrix4f(m).translate(i * Math.max(0.6F, half - 1F), i == 0 ? 0.6F : -0.6F, i * 0.35F).rotateZ(i * half * 3F * Mth.DEG_TO_RAD).rotateY(i * 18F * Mth.DEG_TO_RAD).scale(0.85F);
            draw(torn, one, pose, buffers, light);
        }
    }

    private static void draw(NkModelInstance m, Matrix4f root, PoseStack pose, MultiBufferSource buffers, int light) {
        if (m.model() == null) return;
        m.update(NkClock.now(), Vec3.ZERO, root, 0F);
        NkDraw.model(m, pose.last().pose(), root, buffers, light, OverlayTexture.NO_OVERLAY, NkDraw.Visibility.NORMAL);
    }

    // ------------------------------------------------------------ 効果から尋ねる

    /** 紙の上の点（px、+Z=読み手側）の今の場所。view は一人称の視点座標なら真 */
    record Spot(boolean view, Vec3 pos, float px) {}

    /** @param u 紙の左端 -1 … 右端 1 @param y 中央からの高さpx */
    @Nullable
    static Spot spot(AbstractClientPlayer p, float partial, float u, float y, float z) {
        boolean fp = FxAnchor.firstPerson(p);
        Vector3f v = new Vector3f();
        if (fp) {
            if (!(p instanceof LocalPlayer l) || !HeldView.frame(l, partial, FRAME)) return null;
            Frame f = between(HeldView.tip(FRAME, 0), HeldView.tip(FRAME, 1), true);
            f.at.transformPosition(v.set(u * Math.min(f.half, WIDEST), y, z)).div(16F);
            return new Spot(true, new Vec3(v), 1F / 16F);
        }
        Pose b = PlayerPoser.pose(p, partial);
        Matrix4f root = new Matrix4f();
        PlayerPoser.root(p, partial, root);
        Frame f = between(tip(b, Rig.HAND_R), tip(b, Rig.HAND_L), false);
        root.mul(f.at).transformPosition(v.set(u * Math.min(f.half, WIDEST), y, z));
        Vec3 at = p.getPosition(partial);
        return new Spot(false, at.add(v.x, v.y, v.z), 0.9375F / 16F);
    }
}
