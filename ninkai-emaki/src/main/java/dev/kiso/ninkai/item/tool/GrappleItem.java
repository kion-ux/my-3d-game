package dev.kiso.ninkai.item.tool;

import dev.kiso.ninkai.anim.NkAnim;
import dev.kiso.ninkai.combat.Later;
import dev.kiso.ninkai.combat.Targets;
import dev.kiso.ninkai.sound.NkSounds;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/** 鉤縄。投げて掛け、もう一度使うと外れる */
public final class GrappleItem extends ToolItem {
    public GrappleItem(Properties p) {
        super(p);
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player p, InteractionHand hand) {
        ItemStack stack = p.getItemInHand(hand);
        GrappleHook out = GrappleHook.of(p);
        if (out != null) {
            if (!level.isClientSide) out.recall();
            p.getCooldowns().addCooldown(this, 6);
            return InteractionResultHolder.consume(stack);
        }
        ToolHooks.thrown(p, hand, 4);
        p.getCooldowns().addCooldown(this, 12);
        if (level instanceof ServerLevel server) {
            NkAnim.play(p, "throw_kunai");
            NkSounds.play(p, "item.grapple_throw", 1F, 1F);
            stack.hurtAndBreak(1, p, LivingEntity.getSlotForHand(hand));
            Later.run(server, 3, () -> {
                if (!p.isAlive() || GrappleHook.of(p) != null) return;
                Vec3 from = Throwing.from(p, hand), to = Targets.aimPoint(p, GrappleHook.RANGE);
                server.addFreshEntity(new GrappleHook(p, from, Throwing.aim(from, to, 2.8, 0.02).scale(2.8), hand == InteractionHand.OFF_HAND));
            });
        }
        return InteractionResultHolder.consume(stack);
    }

    @Override
    public boolean isValidRepairItem(ItemStack stack, ItemStack repair) {
        return repair.is(dev.kiso.ninkai.item.NkItems.ARANAWA.get());
    }
}
