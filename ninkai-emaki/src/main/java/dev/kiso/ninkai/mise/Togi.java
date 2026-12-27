package dev.kiso.ninkai.mise;

import dev.kiso.ninkai.combat.NkDamage;
import net.minecraft.core.component.DataComponents;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.EquipmentSlotGroup;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;

/** 研ぎと直し。研いだ刃は、決まった数だけ斬るあいだ少しよく切れる */
public final class Togi {
    /** 研ぎが持つ数と、増える割合 */
    public static final int EDGE = 120;
    public static final float BONUS = 1.12F;

    private Togi() {}

    /** 刃物・得物の素の強さ。武器でなければ 0 */
    private static double power(ItemStack s) {
        if (!s.isDamageableItem()) return 0;
        double[] sum = {0};
        s.getOrDefault(DataComponents.ATTRIBUTE_MODIFIERS, net.minecraft.world.item.component.ItemAttributeModifiers.EMPTY)
            .forEach(EquipmentSlotGroup.MAINHAND, (a, m) -> {
                if (a.is(Attributes.ATTACK_DAMAGE)) sum[0] += m.amount();
            });
        if (sum[0] == 0) s.getItem().getDefaultAttributeModifiers(s).forEach(EquipmentSlotGroup.MAINHAND, (a, m) -> {
            if (a.is(Attributes.ATTACK_DAMAGE)) sum[0] += m.amount();
        });
        return sum[0];
    }

    /** 研ぎの値。研ぎたての物・武器でない物は 0 */
    static int price(ItemStack s) {
        double p = power(s);
        return p < 2 || s.getOrDefault(MiseInit.TOGI.get(), 0) > EDGE / 2 ? 0 : 12 + (int) Math.round(p * 4);
    }

    static void sharpen(ItemStack s) {
        s.set(MiseInit.TOGI.get(), EDGE);
    }

    /** 直しの値。傷みに比例する */
    static int repair(ItemStack s) {
        if (!s.isDamageableItem() || !s.isDamaged()) return 0;
        float worth = 30F + Math.min(1600, s.getMaxDamage()) * 0.11F;
        return Math.max(4, Mth.ceil(worth * s.getDamageValue() / Math.max(1, s.getMaxDamage())));
    }

    static void strike(LivingIncomingDamageEvent e) {
        DamageSource src = e.getSource();
        if (!(src.getEntity() instanceof Player p) || src.getDirectEntity() != p || !src.is(NkDamage.WEAPON) && !src.is(DamageTypes.PLAYER_ATTACK)) return;
        ItemStack s = p.getMainHandItem();
        int left = s.getOrDefault(MiseInit.TOGI.get(), 0);
        if (left <= 0) return;
        e.setAmount(e.getAmount() * BONUS);
        if (p.level().isClientSide) return;
        if (left == 1) s.remove(MiseInit.TOGI.get());
        else s.set(MiseInit.TOGI.get(), left - 1);
    }
}
