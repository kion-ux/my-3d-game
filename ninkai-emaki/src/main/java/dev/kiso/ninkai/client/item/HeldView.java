package dev.kiso.ninkai.client.item;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.kiso.ninkai.client.anim.human.FpFrame;
import dev.kiso.ninkai.client.anim.human.HumanAnimator;
import dev.kiso.ninkai.client.anim.human.PlayerPoser;
import dev.kiso.ninkai.client.anim.rig.Pose;
import dev.kiso.ninkai.client.anim.rig.Rig;
import dev.kiso.ninkai.client.model.NkHeldItems;
import dev.kiso.ninkai.client.model.NkItemRenderer;
import dev.kiso.ninkai.combat.melee.MeleeStyles;
import dev.kiso.ninkai.item.food.MedicineItem;
import dev.kiso.ninkai.item.souzou.SouzouItem;
import dev.kiso.ninkai.item.tool.ThrowingItem;
import dev.kiso.ninkai.item.tool.ToolItem;
import java.util.Map;
import java.util.WeakHashMap;
import javax.annotation.Nullable;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.client.event.RenderHandEvent;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * 忍具や巻物を使う腕に、使っている物を持たせる。腕の動き(クリップ)が画面を取っている間、土台は空の腕だけを描くので、
 * 投げ終えるまでの忍具や、開いた巻物をここで手の中へ描き足す。
 */
public final class HeldView {
    /** 手を離れるまで見せておく物 */
    private record Shown(ItemStack stack, InteractionHand hand, int until) {}

    private static final Map<LivingEntity, Shown> SHOWN = new WeakHashMap<>();
    private static final FpFrame FRAME = new FpFrame();
    /** 肘と手首の待機位置。動きが触れない腕の目安にだけ使う */
    private static final Vector3f[] REST = {new Vector3f(8.6F, -8.2F, -13F), new Vector3f(-9F, -7.8F, -13.6F)};
    private static final float GRIP = -1.8F;

    private HeldView() {}

    static void thrown(LivingEntity who, InteractionHand hand, int ticks) {
        SHOWN.put(who, new Shown(who.getItemInHand(hand).copy(), hand, who.tickCount + ticks));
    }

    /** 受け止めた物を、腕が下りるまで見せる */
    public static void show(LivingEntity who, InteractionHand hand, ItemStack stack, int ticks) {
        SHOWN.put(who, new Shown(stack, hand, who.tickCount + ticks));
    }

    /** 投げる・受ける動きの間に見せている物か */
    static boolean showing(@Nullable LivingEntity who, ItemStack stack) {
        Shown s = who == null ? null : shown(who);
        return s != null && s.stack == stack;
    }

    @Nullable
    private static Shown shown(LivingEntity who) {
        Shown s = SHOWN.get(who);
        return s == null || who.tickCount >= s.until ? null : s;
    }

    /** 一人称の手首を求める。@return 腕の動きが無ければ false */
    public static boolean frame(LocalPlayer p, float partial, FpFrame out) {
        HumanAnimator a = HumanAnimator.peek(p);
        if (a == null || !a.arms()) return false;
        for (int h = 0; h < 2; h++) {
            out.pos[h].set(REST[h]);
            out.rot[h].identity().rotateX(1F);
        }
        Pose body = PlayerPoser.pose(p, partial);
        a.firstPerson(p, out, body, partial);
        return true;
    }

    public static Vector3f tip(FpFrame f, int h) {
        return f.rot[h].transform(new Vector3f(0F, -Rig.HAND, 0F)).add(f.pos[h]);
    }

    static void hand(RenderHandEvent e) {
        LocalPlayer p = Minecraft.getInstance().player;
        if (p == null || p.isInvisible()) return;
        if (e.getHand() == InteractionHand.MAIN_HAND) OpenScroll.view(e, p);
        Shown s = shown(p);
        ItemStack stack = ItemStack.EMPTY;
        int fan = 1;
        if (s != null) {
            if (s.hand == e.getHand()) stack = s.stack;
        } else if (p.isUsingItem() && p.getUsedItemHand() == e.getHand() && (p.getUseItem().getItem() instanceof ToolItem || p.getUseItem().getItem() instanceof MedicineItem)
            && !OpenScroll.reading(p)) stack = p.getUseItem();
        else if (e.getItemStack().getItem() instanceof SouzouItem q && q.inHand() && !stowed(p, e.getHand())) stack = e.getItemStack(); // 秘具は、使う動きの間も手にある
        else if (MeleeStyles.of(e.getItemStack()).armed && !stowed(p, e.getHand())) stack = e.getItemStack(); // 刀や忍具の連撃。印と術の間はしまう
        if (stack.isEmpty()) return;
        if (!frame(p, e.getPartialTick(), FRAME)) return;
        int h = (e.getHand() == InteractionHand.MAIN_HAND) == (p.getMainArm() == HumanoidArm.RIGHT) ? 0 : 1;
        if (FRAME.busy[h] < 0.3F) return;
        if (stack.getItem() instanceof ThrowingItem t) fan = fan(p, t, stack);
        PoseStack pose = e.getPoseStack();
        for (int i = 0; i < fan; i++) {
            pose.pushPose();
            pose.scale(1F / 16F, 1F / 16F, 1F / 16F);
            Matrix4f grip = new Matrix4f().translationRotate(FRAME.pos[h].x, FRAME.pos[h].y, FRAME.pos[h].z, FRAME.rot[h]).translate(0F, GRIP, 0F).rotate(FRAME.item[h]);
            if (fan > 1) grip.rotate(new Quaternionf().rotationY((i - (fan - 1) / 2F) * spread(p, e.getPartialTick(), fan) * Mth.DEG_TO_RAD)).translate(0F, i * 0.12F, 0F);
            dev.kiso.ninkai.client.anim.human.Wield w = e.getHand() == InteractionHand.MAIN_HAND ? dev.kiso.ninkai.client.anim.human.Wield.of(p) : null;
            if (w != null) grip.translate(0F, 0F, -w.slide(stack));
            NkItemRenderer.eye(true);
            NkHeldItems.render(p, stack, h == 0 ? HumanoidArm.RIGHT : HumanoidArm.LEFT, pose, grip, e.getMultiBufferSource(), e.getPackedLight());
            NkItemRenderer.eye(false);
            pose.popPose();
        }
    }

    private static boolean stowed(LocalPlayer p, InteractionHand hand) {
        HumanAnimator a = HumanAnimator.peek(p);
        return a == null || a.stowed((hand == InteractionHand.MAIN_HAND) == (p.getMainArm() == HumanoidArm.RIGHT) ? 0 : 1);
    }

    /** 長押しで扇に開いた本数 */
    private static int fan(LivingEntity p, ThrowingItem t, ItemStack stack) {
        if (!p.isUsingItem() || p.getTicksUsingItem() < ThrowingItem.HOLD - 2) return 1;
        return p.hasInfiniteMaterials() ? t.fan() : Math.max(1, Math.min(t.fan(), stack.getCount()));
    }

    private static float spread(LivingEntity p, float partial, int fan) {
        float k = Mth.clamp((p.getTicksUsingItem() + partial - ThrowingItem.HOLD + 2) / 3F, 0F, 1F);
        return k * (2F - k) * (fan > 5 ? 7F : fan > 3 ? 15F : 20F);
    }
}
