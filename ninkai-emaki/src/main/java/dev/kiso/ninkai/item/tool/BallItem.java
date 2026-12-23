package dev.kiso.ninkai.item.tool;

import dev.kiso.ninkai.anim.NkAnim;
import dev.kiso.ninkai.combat.Later;
import dev.kiso.ninkai.combat.entity.JutsuProjectile;
import dev.kiso.ninkai.sound.NkSounds;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/** 煙玉と閃光玉。投げれば着いた所で、しゃがんで使えば足元で割れる */
public final class BallItem extends ToolItem {
    @FunctionalInterface
    public interface Burst {
        void at(ServerLevel level, LivingEntity owner, Vec3 pos);
    }

    private final String kind;
    private final Burst burst;
    private final int cooldown;

    public BallItem(Properties p, String kind, Burst burst, int cooldown) {
        super(p);
        this.kind = kind;
        this.burst = burst;
        this.cooldown = cooldown;
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player p, InteractionHand hand) {
        ItemStack stack = p.getItemInHand(hand);
        boolean drop = p.isSecondaryUseActive();
        ToolHooks.thrown(p, hand, 4);
        if (level instanceof ServerLevel server) {
            NkAnim.play(p, drop ? "slam_ball" : "throw_kunai");
            stack.consume(1, p);
            p.getCooldowns().addCooldown(this, cooldown);
            Later.run(server, 3, () -> {
                if (!p.isAlive()) return;
                if (drop) burst.at(server, p, p.position().add(0, 0.1, 0));
                else shoot(p, Throwing.from(p, hand));
            });
        }
        return InteractionResultHolder.consume(stack);
    }

    public void shoot(LivingEntity who, Vec3 from) {
        JutsuProjectile.make(who, kind).from(from).speed(1.25F).gravity(0.045F).drag(0.99F).radius(0.2F).range(40).life(100).burstOnExpire()
            .onImpact(b -> burst.at(b.serverLevel(), who, b.position())).shoot();
        NkSounds.play(who, "item.ball_throw", 0.8F, 1F);
    }
}
