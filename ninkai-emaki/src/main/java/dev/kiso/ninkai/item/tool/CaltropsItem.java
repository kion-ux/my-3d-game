package dev.kiso.ninkai.item.tool;

import dev.kiso.ninkai.anim.NkAnim;
import dev.kiso.ninkai.combat.Later;
import dev.kiso.ninkai.sound.NkSounds;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/** 撒菱。腕を払って前へ撒く */
public final class CaltropsItem extends ToolItem {
    public CaltropsItem(Properties p) {
        super(p);
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player p, InteractionHand hand) {
        ItemStack stack = p.getItemInHand(hand);
        ToolHooks.thrown(p, hand, 4);
        if (level instanceof ServerLevel server) {
            NkAnim.play(p, "throw_shuriken");
            stack.consume(1, p);
            p.getCooldowns().addCooldown(this, 14);
            Later.run(server, 3, () -> {
                Vec3 flat = p.getLookAngle().multiply(1, 0, 1);
                Vec3 dir = flat.lengthSqr() < 1.0E-3 ? Vec3.directionFromRotation(0, p.getYRot()) : flat.normalize();
                // 走りながら使えば足元の後ろへ落とせるよう、下を向けば近くに撒く
                double far = 0.12 + 0.30 * Math.clamp((60 - p.getXRot()) / 60, 0, 1.2);
                server.addFreshEntity(new Caltrops(p, p.position().add(0, 0.9, 0).add(dir.scale(0.3)), dir.scale(far).add(0, 0.12, 0)));
                NkSounds.play(p, "item.makibishi_throw", 0.9F, 1F);
            });
        }
        return InteractionResultHolder.consume(stack);
    }
}
