package dev.kiso.ninkai.item.scroll;

import dev.kiso.ninkai.anim.NkAnim;
import dev.kiso.ninkai.core.CoreRules;
import dev.kiso.ninkai.fx.Fx;
import dev.kiso.ninkai.item.NkComponents;
import dev.kiso.ninkai.jutsu.Jutsu;
import dev.kiso.ninkai.ninja.Mastery;
import dev.kiso.ninkai.ninja.NinjaData;
import dev.kiso.ninkai.ninja.NinjaLogic;
import dev.kiso.ninkai.sound.NkSounds;
import javax.annotation.Nullable;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.UseAnim;
import net.minecraft.world.level.Level;

/**
 * 忍術の巻物。見た目と名前は中の術（等級・系統）で変わる。
 * 使うと読み解きの儀: 開く → 印の字が一つずつ灯る → 紋が体に焼き付く。途中で手を離せば、何も失わずに巻き戻る。
 */
public final class MakimonoItem extends Item {
    /** 儀の時刻(tick)。クライアントの見た目もこの値に合わせる */
    public static final int OPENED = 13, WRITTEN = 46, BURN = 52, END = 60;
    /** 知っている術を読み返した時の熟練 */
    public static final int REVIEW = 120;

    public MakimonoItem(Properties p) {
        super(p);
    }

    @Override
    public Component getName(ItemStack stack) {
        Jutsu j = JutsuScrolls.jutsu(stack);
        if (j != null) return Component.translatable("item.ninkai.jutsu_makimono.of", j.displayName()).withColor(j.rank().color);
        ResourceLocation id = stack.get(NkComponents.JUTSU);
        return id == null ? super.getName(stack) : Component.translatable("item.ninkai.jutsu_makimono.unreadable");
    }

    /** i 番目の印の字を書き始める時刻 */
    public static float letterAt(int i, int count) {
        return OPENED + 1 + (WRITTEN - OPENED - 7F) * i / Math.max(1, count);
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player p, InteractionHand hand) {
        ItemStack stack = p.getItemInHand(hand);
        Component why = refusal(p, JutsuScrolls.jutsu(stack));
        if (why != null) {
            if (!level.isClientSide) {
                p.displayClientMessage(why, true);
                NkSounds.play(p, "item.scroll_refuse", 0.8F, 1F);
                p.getCooldowns().addCooldown(this, 12);
            }
            return InteractionResultHolder.fail(stack);
        }
        p.startUsingItem(hand);
        return InteractionResultHolder.consume(stack);
    }

    /** 読めない理由。読めるなら null */
    @Nullable
    public static Component refusal(Player p, @Nullable Jutsu j) {
        if (j == null) return Component.translatable("message.ninkai.scroll.unreadable");
        NinjaData d = NinjaData.of(p);
        if (d.knows(j.id())) return d.mastery(j.id()) >= Mastery.MAX ? Component.translatable("message.ninkai.scroll.mastered", j.displayName()) : null;
        return CoreRules.of(p.level()).levelRequired() && d.level < j.rank().level ? Component.translatable("message.ninkai.scroll.level", j.rank().level) : null;
    }

    @Override
    public void onUseTick(Level level, LivingEntity who, ItemStack stack, int left) {
        if (level.isClientSide) return;
        int t = END - left;
        Jutsu j = JutsuScrolls.jutsu(stack);
        if (j == null) return;
        if (t == 1) {
            NkAnim.play(who, "read_scroll");
            NkSounds.play(who, "item.scroll_open", 1F, 1F);
            Fx.on(who, "item/scroll/read").params(marks(j)).send();
        }
        int n = j.signs().size();
        for (int i = 0; i < n; i++) if (t == Math.round(letterAt(i, n))) NkSounds.play(who, "item.scroll_letter", 0.9F, 0.9F + 0.35F * i / Math.max(1, n));
        if (t == BURN) {
            Fx.on(who, "item/scroll/burn").params(marks(j)).send();
            NkSounds.play(who, "item.scroll_burn", 1F, 1F);
        }
    }

    /** 効果へ渡す: 系統・等級・印の並び */
    private static float[] marks(Jutsu j) {
        float[] out = new float[2 + j.signs().size()];
        out[0] = j.school().ordinal();
        out[1] = j.rank().ordinal();
        for (int i = 2; i < out.length; i++) out[i] = j.signs().get(i - 2).ordinal();
        return out;
    }

    @Override
    public void releaseUsing(ItemStack stack, Level level, LivingEntity who, int left) {
        if (level.isClientSide) return;
        NkAnim.stop(who, "read_scroll");
        NkSounds.play(who, "item.scroll_close", 0.9F, 1F);
    }

    @Override
    public ItemStack finishUsingItem(ItemStack stack, Level level, LivingEntity who) {
        Jutsu j = JutsuScrolls.jutsu(stack);
        if (!(who instanceof ServerPlayer p) || j == null || refusal(p, j) != null) return stack;
        if (NinjaData.of(p).knows(j.id())) {
            NinjaLogic.addMastery(p, j.id(), REVIEW);
            p.displayClientMessage(Component.translatable("message.ninkai.scroll.review", j.displayName(), REVIEW), true);
        } else {
            NinjaLogic.learn(p, j);
        }
        // 読み終えた巻物は紙の芯から燃え尽きる
        stack.consume(1, p);
        return stack;
    }

    @Override
    public int getUseDuration(ItemStack stack, LivingEntity who) {
        return END;
    }

    @Override
    public UseAnim getUseAnimation(ItemStack stack) {
        return UseAnim.NONE;
    }
}
