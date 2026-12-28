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

    /** 打ち終わりから納め始めるまで / 納め終わって抜き打ちになるまで（動き出しから） */
    static final int SHEATHE = 46, SHEATHED = 78;
    private record Drawn(MeleeStyle style, long at) {}
    /** 最後に刃を振った時 */
    private static final Map<LivingEntity, Drawn> DRAWN = new WeakHashMap<>();

    /** 刃を振った・受けた */
    static void drawn(LivingEntity who, MeleeStyle style) {
        DRAWN.put(who, new Drawn(style, who.level().getGameTime()));
    }

    /** 得物が鞘にあるか（納める型だけ） */
    static boolean sheathed(LivingEntity who, MeleeStyle style) {
        if (style.sheath == null) return false;
        Kamae k = CombatState.kamae(who);
        if (k == Kamae.JOUDAN || k == Kamae.WAKI) return false; // 構えたままでいる
        Drawn d = DRAWN.get(who);
        return d == null || d.style != style || who.level().getGameTime() - d.at >= SHEATHED - early(k);
    }

    /** 居合腰では、斬った後すぐに血を振って納める */
    static int early(Kamae k) {
        return k == Kamae.IAI ? 14 : 0;
    }

    /** いま納め始めた */
    static void sheathe(LivingEntity who, MeleeStyle style) {
        DRAWN.put(who, new Drawn(style, who.level().getGameTime() - SHEATHE + early(Kamae.IAI) - 1));
    }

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
        if (on && !swapped) {
            MeleeStyle s = MeleeStyles.of(now);
            Drawn d = DRAWN.get(p);
            if (s.sheath != null && d != null && d.style == s) {
                long age = p.level().getGameTime() - d.at;
                if (CombatState.guarding(p) && age < SHEATHED) DRAWN.put(p, new Drawn(s, p.level().getGameTime()));
                else if (age == SHEATHE - early(CombatState.kamae(p)) && CombatState.kamae(p) != Kamae.JOUDAN && CombatState.kamae(p) != Kamae.WAKI && !Melee.busy(p) && !CombatState.incapacitated(p) && p.onGround() && !p.isSprinting() && NinjaStatus.of(p).move == dev.kiso.ninkai.ninja.MoveState.NONE
                    && !p.isUsingItem()) NkAnim.play(p, s.sheath);
            }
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
