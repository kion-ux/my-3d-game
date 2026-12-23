package dev.kiso.ninkai.item.tool;

import dev.kiso.ninkai.anim.NkAnim;
import dev.kiso.ninkai.combat.Allies;
import dev.kiso.ninkai.combat.Later;
import dev.kiso.ninkai.combat.Targets;
import dev.kiso.ninkai.sound.NkSounds;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/** 爆符。面か敵に貼る。何も無い所では札を飛ばす */
public final class PaperBombItem extends ToolItem {
    public PaperBombItem(Properties p) {
        super(p);
    }

    @Override
    public InteractionResult useOn(UseOnContext c) {
        Player p = c.getPlayer();
        if (p == null) return InteractionResult.PASS;
        if (!c.getLevel().isClientSide) {
            NkAnim.play(p, "slap_tag");
            PaperBomb.place(p, c.getLevel(), c.getClickLocation(), c.getClickedFace(), p.isSecondaryUseActive());
            c.getItemInHand().consume(1, p);
            p.getCooldowns().addCooldown(this, 8);
        }
        return InteractionResult.sidedSuccess(c.getLevel().isClientSide);
    }

    @Override
    public InteractionResult interactLivingEntity(ItemStack stack, Player p, LivingEntity target, InteractionHand hand) {
        if (p.level().isClientSide) return InteractionResult.SUCCESS;
        if (!Allies.canHarm(p, target)) return InteractionResult.PASS;
        NkAnim.play(p, "slap_tag");
        PaperBomb.slap(p, target, p.getEyePosition().add(0, -0.3, 0));
        stack.consume(1, p);
        p.getCooldowns().addCooldown(this, 8);
        return InteractionResult.CONSUME;
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player p, InteractionHand hand) {
        ItemStack stack = p.getItemInHand(hand);
        ToolHooks.thrown(p, hand, 4);
        if (level instanceof ServerLevel server) {
            NkAnim.play(p, "throw_shuriken");
            stack.consume(1, p);
            p.getCooldowns().addCooldown(this, 10);
            Later.run(server, 3, () -> {
                Vec3 from = Throwing.from(p, hand), to = Targets.aimPoint(p, 20);
                PaperBomb.fling(p, from, Throwing.aim(from, to, 1.0, 0.03).scale(1.0));
                NkSounds.play(server, from, "item.bakufu_throw", 0.8F, 1F, 0.08F);
            });
        }
        return InteractionResultHolder.consume(stack);
    }
}
