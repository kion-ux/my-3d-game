package dev.kiso.ninkai.item.tool;

import dev.kiso.ninkai.fx.Fx;
import dev.kiso.ninkai.item.NkItems;
import dev.kiso.ninkai.mobility.Mobility;
import dev.kiso.ninkai.sound.NkSounds;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;

/** 身代わり札: 持っているだけで、大きな一撃を一度だけ引き受ける */
public final class SubstitutionTag {
    /** 一撃がこれ以上なら働く */
    private static final float BIG = 9F;
    private static final int REST = 100;

    private SubstitutionTag() {}

    public static void hurt(LivingIncomingDamageEvent e) {
        if (!(e.getEntity() instanceof ServerPlayer p) || e.isCanceled() || p.isCreative() || p.isSpectator()) return;
        if (e.getSource().is(DamageTypeTags.BYPASSES_INVULNERABILITY) || Mobility.hasIframes(p) || p.getCooldowns().isOnCooldown(NkItems.MIGAWARI_FUDA.get())) return;
        // 防具で減る分をおおまかに見込む。残り体力を奪い切るか、大きな一撃の時だけ使う
        float amount = e.getAmount() * (1 - Math.min(0.6F, p.getArmorValue() * 0.03F));
        if (amount < BIG && amount < p.getHealth() + p.getAbsorptionAmount()) return;
        ItemStack tag = find(p);
        if (tag.isEmpty()) return;
        Vec3 from = p.position();
        LivingEntity attacker = e.getSource().getEntity() instanceof LivingEntity l && l != p ? l : null;
        if (!Mobility.substitute(p, attacker)) return;
        e.setCanceled(true);
        tag.shrink(1);
        p.getCooldowns().addCooldown(NkItems.MIGAWARI_FUDA.get(), REST);
        Fx.at((ServerLevel) p.level(), "item/migawari", from.add(0, 1, 0)).entity(p).send();
        NkSounds.play(p.level(), from, "item.migawari", 1F, 1F);
        p.displayClientMessage(Component.translatable("message.ninkai.migawari"), true);
    }

    private static ItemStack find(ServerPlayer p) {
        if (p.getOffhandItem().is(NkItems.MIGAWARI_FUDA.get())) return p.getOffhandItem();
        for (ItemStack s : p.getInventory().items) if (s.is(NkItems.MIGAWARI_FUDA.get())) return s;
        return ItemStack.EMPTY;
    }
}
