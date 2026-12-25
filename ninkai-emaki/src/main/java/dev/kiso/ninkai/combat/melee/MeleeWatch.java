package dev.kiso.ninkai.combat.melee;

import dev.kiso.ninkai.combat.WorldLeftovers;
import dev.kiso.ninkai.anim.NkAnim;
import dev.kiso.ninkai.combat.Allies;
import dev.kiso.ninkai.combat.CombatState;
import dev.kiso.ninkai.jutsu.School;
import dev.kiso.ninkai.ninja.NinjaData;
import dev.kiso.ninkai.ninja.NinjaStatus;
import java.util.Map;
import java.util.WeakHashMap;
import javax.annotation.Nullable;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

/** 振っていない間の見張り: 気拳が使えるかの同期と、得物を手にした時・戦い終えた時の見得 */
final class MeleeWatch {
    /** 得意系統の無い人の気の色 */
    static final int PLAIN = 0x9FE6FF;
    private static final Map<ServerPlayer, MeleeWatch> ALL = WorldLeftovers.track(new WeakHashMap<>());

    @Nullable private ItemStack held;
    private boolean ninja;

    private MeleeWatch() {}

    static int color(@Nullable School s) {
        return s == null ? PLAIN : s.main;
    }

    @Nullable
    static School school(LivingEntity who) {
        return who instanceof Player p ? NinjaData.of(p).affinity : null;
    }

    /** 気拳を使える状態か（忍モード・チャクラがある） */
    static boolean chi(LivingEntity who) {
        return who instanceof Player p ? NinjaStatus.of(p).ninjaMode && NinjaData.of(p).chakra >= Melee.CHI_COST : CombatState.chi(who) != 0;
    }

    static void tick(ServerPlayer p) {
        boolean on = NinjaStatus.of(p).ninjaMode;
        MeleeWatch w = ALL.get(p);
        if (w == null) {
            if (!on) return;
            ALL.put(p, w = new MeleeWatch());
        }
        ItemStack now = p.getMainHandItem();
        boolean swapped = w.held == null || !ItemStack.isSameItem(w.held, now);
        if (swapped || w.ninja != on || p.tickCount % 10 == 0) dirty(p);
        if (on && (swapped || !w.ninja)) {
            MeleeStyle s = MeleeStyles.of(now);
            if (s.draw != null && !Melee.busy(p) && !CombatState.incapacitated(p)) NkAnim.play(p, s.draw);
        }
        if (swapped) w.held = now.copy();
        w.ninja = on;
    }

    /** 拳の光を今の状態に合わせる */
    static void dirty(LivingEntity who) {
        if (!(who instanceof ServerPlayer p)) return;
        School s = school(p);
        CombatState.setChi(p, chi(p) && !MeleeStyles.of(p).armed && !p.isSpectator() ? s == null ? 1 : s.ordinal() + 2 : 0);
    }

    /** 戦い終えた。まわりに敵がいなければ見得を切る */
    static void rest(ServerPlayer p, MeleeStyle style) {
        if (style.rest == null || !NinjaStatus.of(p).ninjaMode || !p.onGround() || MeleeStyles.of(p) != style || p.getDeltaMovement().horizontalDistanceSqr() > 0.002) return;
        for (LivingEntity e : p.level().getEntitiesOfClass(LivingEntity.class, p.getBoundingBox().inflate(9))) {
            if (e != p && e.isAlive() && e instanceof net.minecraft.world.entity.monster.Enemy && Allies.canHarm(p, e)) return;
        }
        NkAnim.play(p, style.rest);
    }
}
