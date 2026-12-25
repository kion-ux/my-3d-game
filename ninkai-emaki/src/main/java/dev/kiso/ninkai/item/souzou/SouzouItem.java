package dev.kiso.ninkai.item.souzou;

import dev.kiso.ninkai.item.tool.ToolItem;
import dev.kiso.ninkai.sound.NkSounds;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

/**
 * 創造専用の秘具の土台。使ってよいのは、創造モードの者・権限2以上の者（設定で全員にもできる）。
 * 確かめるのは必ずサーバー。サバイバルでは一言だけ応えて何も起きない。
 */
public abstract class SouzouItem extends ToolItem {
    protected SouzouItem(Properties p) {
        super(p.stacksTo(1).fireResistant());
    }

    /** 使ってよい者か（両サイドで使えるが、決めるのはサーバー） */
    public static boolean allowed(Player p) {
        return p.isCreative() || p.hasPermissions(2) || SouzouConfig.survival();
    }

    /** 使えない者へ一言。使えるなら false */
    protected final boolean refuse(Player p) {
        if (allowed(p)) return false;
        if (!p.level().isClientSide) {
            p.displayClientMessage(Component.translatable("message.ninkai.souzou.refuse"), true);
            NkSounds.play(p, "item.scroll_refuse", 0.8F, 1F);
            p.getCooldowns().addCooldown(this, 12);
        }
        return true;
    }

    @Override
    public final InteractionResultHolder<ItemStack> use(Level level, Player p, InteractionHand hand) {
        ItemStack stack = p.getItemInHand(hand);
        if (p.isSpectator() || p.getCooldowns().isOnCooldown(this) || !everywhere() && refuse(p)) return InteractionResultHolder.fail(stack);
        if (holds()) {
            if (!begin(level, p, stack, hand)) return InteractionResultHolder.fail(stack);
            p.startUsingItem(hand);
        } else {
            if (p instanceof ServerPlayer sp) fire(sp, stack, hand, sp.isShiftKeyDown());
            p.getCooldowns().addCooldown(this, wait(p));
        }
        return InteractionResultHolder.consume(stack);
    }

    /** 使う動きの間、片手に見せておく物か（大絵巻だけは両手で掲げる） */
    public boolean inHand() {
        return true;
    }

    /** サバイバルに持ち込んでも働くか（試すための勾玉と指貫だけ） */
    protected boolean everywhere() {
        return false;
    }

    /** 押し続けて使う物か */
    protected boolean holds() {
        return false;
    }

    /** 押し続ける物の使い始め（両サイド）。false なら始めない */
    protected boolean begin(Level level, Player p, ItemStack stack, InteractionHand hand) {
        return true;
    }

    /** 一度押せば働く物の本体（サーバー） */
    protected void fire(ServerPlayer p, ItemStack stack, InteractionHand hand, boolean sneak) {}

    /** 続けて使えるまで */
    protected int wait(Player p) {
        return 8;
    }

    @Override
    public final void onUseTick(Level level, LivingEntity who, ItemStack stack, int left) {
        if (who instanceof ServerPlayer p) held(p, stack, getUseDuration(stack, who) - left);
    }

    /** 押し続けている間の毎tick（サーバー）。t は 1 から */
    protected void held(ServerPlayer p, ItemStack stack, int t) {}

    @Override
    public final void releaseUsing(ItemStack stack, Level level, LivingEntity who, int left) {
        if (who instanceof ServerPlayer p) released(p, stack, getUseDuration(stack, who) - left);
    }

    /** 途中で離した（サーバー） */
    protected void released(ServerPlayer p, ItemStack stack, int t) {}

    /** 灯りや呼ぶ相手が替わっても、持ち直す動きはしない */
    @Override
    public boolean shouldCauseReequipAnimation(ItemStack from, ItemStack to, boolean slotChanged) {
        return slotChanged || !from.is(to.getItem());
    }
}
