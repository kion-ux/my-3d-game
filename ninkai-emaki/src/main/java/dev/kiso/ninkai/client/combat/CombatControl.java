package dev.kiso.ninkai.client.combat;

import dev.kiso.ninkai.client.input.move.MoveEngine;
import dev.kiso.ninkai.combat.Allies;
import dev.kiso.ninkai.combat.CombatState;
import dev.kiso.ninkai.combat.Targets;
import dev.kiso.ninkai.combat.effect.NkEffects;
import dev.kiso.ninkai.combat.melee.MeleeDir;
import dev.kiso.ninkai.combat.melee.MeleeStyle;
import dev.kiso.ninkai.combat.melee.MeleeStyles;
import dev.kiso.ninkai.combat.net.CombatInputPayload;
import dev.kiso.ninkai.ninja.NinjaStatus;
import dev.kiso.ninkai.mixin.input.KeyMappingAccess;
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
    /** 攻撃ボタンを押し続けている tick。0=押していない */
    private static int held;
    /** これだけ押し続ければ溜めになる */
    private static final int HOLD = 6;

    private CombatControl() {}

    /** 忍モード中の左クリック。true を返したらバニラの攻撃/採掘は行わない */
    public static boolean attack() {
        LocalPlayer p = Minecraft.getInstance().player;
        if (p == null || p.isSpectator() || !NinjaStatus.of(p).ninjaMode) return false;
        if (CombatState.incapacitated(p)) return true;
        if (!isCombat(p)) return false;
        MeleeDir dir = p.input.up == p.input.down ? MeleeDir.STAND : p.input.up ? MeleeDir.FORWARD : MeleeDir.BACK; // 打つ間は歩みを抑えるので、進む強さでなく押されている向きで見る
        int code = (p.input.shiftKeyDown ? CombatInputPayload.ATTACK_SNEAK : CombatInputPayload.ATTACK) | dir.ordinal() << CombatInputPayload.DIR_SHIFT;
        PacketDistributor.sendToServer(new CombatInputPayload((byte) code));
        if (held == 0) held = 1;
        MoveEngine.striking(p);
        return true;
    }

    /** 左クリックを攻撃として扱う状況か。素手・刀・クナイなら常に、道具なら敵が近い時だけ */
    public static boolean isCombat(LocalPlayer p) {
        ItemStack held = p.getMainHandItem();
        MeleeStyle style = MeleeStyles.of(held);
        if (held.isEmpty() || style.armed && style.always) return true;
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
        if (held > 0) {
            // isDown() は忍の側で受けた押しを隠すので、生の状態を見る
            boolean down = ((KeyMappingAccess) Minecraft.getInstance().options.keyAttack).ninkai$raw() && Minecraft.getInstance().screen == null;
            if (down) {
                if (++held == HOLD) PacketDistributor.sendToServer(new CombatInputPayload(CombatInputPayload.HOLD_ON));
            } else {
                if (held >= HOLD) PacketDistributor.sendToServer(new CombatInputPayload(CombatInputPayload.HOLD_OFF));
                held = 0;
            }
        }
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
        held = 0;
    }
}
