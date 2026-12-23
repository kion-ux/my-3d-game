package dev.kiso.ninkai.client.combat;

import dev.kiso.ninkai.combat.Allies;
import dev.kiso.ninkai.combat.CombatState;
import dev.kiso.ninkai.combat.Targets;
import dev.kiso.ninkai.combat.effect.NkEffects;
import dev.kiso.ninkai.combat.melee.WeaponSet;
import dev.kiso.ninkai.combat.net.CombatInputPayload;
import dev.kiso.ninkai.ninja.NinjaStatus;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.HitResult;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * 入力 → 近接戦闘の窓口（クライアント専用）。入力担当が {@link #attack} と {@link #guard} を呼ぶ。
 * サーバーが動作の時計を持つので、ここでは「攻撃として扱うか、採掘に回すか」だけを決める。
 */
public final class CombatControl {
    /** 敵がこの距離にいれば、道具を持っていても攻撃を優先する */
    private static final double THREAT_RANGE = 5.5;
    private static boolean guarding;
    private static boolean jumpWas;

    private CombatControl() {}

    /** 忍モード中の左クリック。true を返したらバニラの攻撃/採掘は行わない */
    public static boolean attack() {
        LocalPlayer p = Minecraft.getInstance().player;
        if (p == null || p.isSpectator() || !NinjaStatus.of(p).ninjaMode) return false;
        if (CombatState.incapacitated(p)) return true;
        if (!isCombat(p)) return false;
        PacketDistributor.sendToServer(new CombatInputPayload(p.input.shiftKeyDown ? CombatInputPayload.ATTACK_SNEAK : CombatInputPayload.ATTACK));
        return true;
    }

    /** 左クリックを攻撃として扱う状況か。素手・刀・クナイなら常に、道具なら敵が近い時だけ */
    public static boolean isCombat(LocalPlayer p) {
        ItemStack held = p.getMainHandItem();
        WeaponSet set = WeaponSet.of(held);
        if (held.isEmpty() || set == WeaponSet.SWORD || set == WeaponSet.KUNAI) return true;
        if (threatNear(p)) return true;
        HitResult hit = Minecraft.getInstance().hitResult;
        return hit == null || hit.getType() != HitResult.Type.BLOCK;
    }

    private static boolean threatNear(LocalPlayer p) {
        for (LivingEntity e : p.level().getEntitiesOfClass(LivingEntity.class, p.getBoundingBox().inflate(THREAT_RANGE))) {
            if (Allies.canHarm(p, e) && Targets.angleTo(p.getEyePosition(), p.getLookAngle(), e.getBoundingBox()) < 40 && p.hasLineOfSight(e)) return true;
        }
        return false;
    }

    /** F: 受け（押している間）。押した直後は弾き */
    public static void guard(boolean pressed) {
        LocalPlayer p = Minecraft.getInstance().player;
        if (p == null || pressed == guarding) return;
        guarding = pressed;
        PacketDistributor.sendToServer(new CombatInputPayload(pressed ? CombatInputPayload.GUARD_ON : CombatInputPayload.GUARD_OFF));
    }

    static void tick(LocalPlayer p) {
        // 凍結・拘束中はジャンプ連打でもがく
        boolean jump = Minecraft.getInstance().options.keyJump.isDown();
        if (jump && !jumpWas && (CombatState.has(p, NkEffects.FROZEN) || CombatState.has(p, NkEffects.BOUND))) {
            PacketDistributor.sendToServer(new CombatInputPayload(CombatInputPayload.STRUGGLE));
            StatusFx.struggle(p);
        }
        jumpWas = jump;
    }

    static void reset() {
        guarding = false;
    }
}
