package dev.kiso.ninkai.item.tool;

import dev.kiso.ninkai.anim.NkAnim;
import dev.kiso.ninkai.item.NkComponents;
import dev.kiso.ninkai.sound.NkSounds;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/** 鋼糸。一点に結び、もう一点で張る */
public final class WireItem extends ToolItem {
    public WireItem(Properties p) {
        super(p);
    }

    @Override
    public InteractionResult useOn(UseOnContext c) {
        Player p = c.getPlayer();
        Level level = c.getLevel();
        if (p == null) return InteractionResult.PASS;
        if (level.isClientSide) return InteractionResult.SUCCESS;
        ItemStack stack = c.getItemInHand();
        Vec3 at = c.getClickLocation().add(Vec3.atLowerCornerOf(c.getClickedFace().getNormal()).scale(0.04));
        // 床に結ぶ時は脛の高さまで杭のように浮かせる
        if (c.getClickedFace() == net.minecraft.core.Direction.UP) at = at.add(0, 0.12, 0);
        WireAnchor here = WireAnchor.of(at, c.getClickedFace()), first = stack.get(NkComponents.WIRE);
        if (first == null) {
            stack.set(NkComponents.WIRE, here);
            say(p, Component.translatable("message.ninkai.kousen.first"));
            NkAnim.play(p, "slap_tag");
            NkSounds.play(level, at, "item.kousen_tie", 0.8F, 1F);
            return InteractionResult.CONSUME;
        }
        if (first.pos().distanceTo(at) > SteelWire.MAX || first.pos().distanceTo(at) < 0.6) {
            say(p, Component.translatable("message.ninkai.kousen.far", (int) SteelWire.MAX));
            if (first.pos().distanceTo(at) > SteelWire.MAX * 2) stack.remove(NkComponents.WIRE);
            return InteractionResult.FAIL;
        }
        if (level.clip(new ClipContext(first.pos(), at, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, p)).getType() != HitResult.Type.MISS) {
            say(p, Component.translatable("message.ninkai.kousen.blocked"));
            return InteractionResult.FAIL;
        }
        stack.remove(NkComponents.WIRE);
        level.addFreshEntity(new SteelWire(p, first, here));
        stack.consume(1, p);
        NkAnim.play(p, "slap_tag");
        NkSounds.play(level, at, "item.kousen_tie", 1F, 1.1F);
        return InteractionResult.CONSUME;
    }

    /** 何も無い所でしゃがんで使えば、結びかけの片端を解く */
    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player p, InteractionHand hand) {
        ItemStack stack = p.getItemInHand(hand);
        if (!p.isSecondaryUseActive() || !stack.has(NkComponents.WIRE)) return InteractionResultHolder.pass(stack);
        if (!level.isClientSide) {
            stack.remove(NkComponents.WIRE);
            say(p, Component.translatable("message.ninkai.kousen.untied"));
        }
        return InteractionResultHolder.consume(stack);
    }

    private static void say(Player p, Component text) {
        p.displayClientMessage(text, true);
    }

    @Override
    public boolean isFoil(ItemStack stack) {
        return false;
    }
}
