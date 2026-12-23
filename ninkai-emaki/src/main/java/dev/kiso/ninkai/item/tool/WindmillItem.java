package dev.kiso.ninkai.item.tool;

import dev.kiso.ninkai.anim.NkAnim;
import dev.kiso.ninkai.combat.Later;
import dev.kiso.ninkai.combat.Targets;
import dev.kiso.ninkai.sound.NkSounds;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.stats.Stats;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/** 大風車手裏剣。長押しで開き、離して投げる */
public final class WindmillItem extends ToolItem {
    /** 開き切るまで */
    public static final int OPEN = 9;
    private static final int RELEASE = 9;

    public WindmillItem(Properties p) {
        super(p);
    }

    /** 開き具合 0..1 */
    public static float open(float held) {
        float t = Math.clamp((held - 1) / (OPEN - 1), 0, 1);
        return 1 - (1 - t) * (1 - t) * (1 - t);
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        player.startUsingItem(hand);
        if (!level.isClientSide) NkSounds.play(player, "item.windmill_open", 1F, 1F);
        return InteractionResultHolder.consume(player.getItemInHand(hand));
    }

    @Override
    public void onUseTick(Level level, LivingEntity who, ItemStack stack, int left) {
        if (!level.isClientSide && getUseDuration(stack, who) - left == 2) NkAnim.play(who, "windmill_ready");
    }

    @Override
    public void releaseUsing(ItemStack stack, Level level, LivingEntity who, int left) {
        int held = getUseDuration(stack, who) - left;
        if (!level.isClientSide) NkAnim.stop(who, "windmill_ready");
        if (held < OPEN) {
            if (!level.isClientSide) NkSounds.play(who, "item.windmill_open", 0.6F, 0.8F);
            return;
        }
        InteractionHand hand = who.getUsedItemHand();
        ToolHooks.thrown(who, hand, RELEASE);
        if (!(level instanceof ServerLevel server)) return;
        NkAnim.play(who, "throw_big");
        if (who instanceof Player p) {
            p.getCooldowns().addCooldown(this, 20);
            p.awardStat(Stats.ITEM_USED.get(this));
        }
        Later.run(server, RELEASE, () -> {
            ItemStack now = who.getItemInHand(hand);
            if (!who.isAlive() || !now.is(this)) return;
            ItemStack thrown = now.copyWithCount(1);
            if (who instanceof Player p) thrown.hurtAndBreak(1, server, p instanceof net.minecraft.server.level.ServerPlayer sp ? sp : null, i -> {});
            now.shrink(1);
            if (!thrown.isEmpty()) launch(server, who, thrown, hand);
        });
    }

    public static void launch(ServerLevel level, LivingEntity who, ItemStack stack, InteractionHand hand) {
        Vec3 from = who.getEyePosition().add(0, -0.45, 0).add(who.getLookAngle().scale(0.6));
        level.addFreshEntity(new Windmill(who, stack, from, Targets.aimPoint(who, 20), hand == InteractionHand.OFF_HAND));
        NkSounds.play(level, from, "item.windmill_throw", 1.2F, 1F);
    }

    @Override
    public boolean isValidRepairItem(ItemStack stack, ItemStack repair) {
        return repair.is(dev.kiso.ninkai.item.NkItems.TAMAHAGANE.get());
    }
}
