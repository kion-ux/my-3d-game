package dev.kiso.ninkai.client.item.tool;

import dev.kiso.ninkai.item.NkItems;
import dev.kiso.ninkai.item.tool.GrappleHook;
import javax.annotation.Nullable;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.InputEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

/**
 * 鉤縄にぶら下がる動き。縄は「これ以上離れられない」という縛りとして働き、振り子の速さはそのまま残る。
 * 跳ぶ鍵を押し続ければ手繰り寄せ、しゃがみ続ければ繰り出す。もう一度使えば外れ、勢いのまま飛んでいく。
 */
final class GrappleSwing {
    private static final double GRIP = 1.35, MIN = 1.6, REEL = 0.62;
    @Nullable private static GrappleHook hook;
    private static double length;
    private static boolean held;

    private GrappleSwing() {}

    /** 使う鍵を押したまま、もう一度は使わない。ぶら下がる間に握り続けても鉤が外れないように */
    static void press(InputEvent.InteractionKeyMappingTriggered e) {
        LocalPlayer p = Minecraft.getInstance().player;
        if (!e.isUseItem() || p == null || !p.getItemInHand(e.getHand()).is(NkItems.KAGINAWA.get())) return;
        if (held) {
            e.setSwingHand(false);
            e.setCanceled(true);
        } else if (!p.getCooldowns().isOnCooldown(NkItems.KAGINAWA.get())) held = true;
    }

    static void tick(PlayerTickEvent.Post e) {
        if (!(e.getEntity() instanceof LocalPlayer p) || p != Minecraft.getInstance().player) return;
        if (!Minecraft.getInstance().options.keyUse.isDown()) held = false;
        GrappleHook now = GrappleHook.of(p);
        if (now == null || now.state() != GrappleHook.State.HOOKED) {
            // 外れた瞬間: 上向きの勢いに少しだけ足して、跳び移りやすくする
            if (hook != null && !p.onGround() && p.getDeltaMovement().length() > 0.35) p.addDeltaMovement(new Vec3(0, 0.16, 0));
            hook = null;
            return;
        }
        Vec3 hand = p.position().add(0, GRIP, 0), to = now.hold().subtract(hand);
        double d = to.length();
        if (hook != now) {
            hook = now;
            length = d;
        }
        if (d < 1.0E-3 || p.getAbilities().flying || p.isPassenger()) return;
        Vec3 n = to.scale(1 / d), v = p.getDeltaMovement();
        boolean reel = p.input.jumping, pay = p.input.shiftKeyDown && !p.onGround(), taut = d > length - 0.05;
        if (p.onGround() && !reel) {
            length = Math.min(GrappleHook.RANGE, Math.max(length, d));
            return;
        }
        if (reel) length = Math.max(MIN, Math.min(length, d) - REEL);
        if (pay) length = Math.min(GrappleHook.RANGE, length + 0.34);
        if (!p.onGround() && taut) {
            // 空気の抵抗で振り子がすぐ止まらないよう、バニラの減速を戻す
            v = new Vec3(v.x / 0.91 * 0.992, v.y, v.z / 0.91 * 0.992);
            Vec3 want = p.getLookAngle().multiply(1, 0, 1).normalize().scale(p.input.forwardImpulse * 0.022)
                .add(Vec3.directionFromRotation(0, p.getYRot() - 90).scale(p.input.leftImpulse * 0.014));
            v = v.add(want.subtract(n.scale(want.dot(n))));
        }
        if (d > length) {
            double away = -v.dot(n);
            if (away > 0) v = v.add(n.scale(away));
            double pull = Math.min(reel ? 0.24 : 0.12, (d - length) * 0.35), along = v.dot(n);
            v = v.add(n.scale(Math.max(0, Math.min(pull, (reel ? 1.15 : 0.7) - along))));
        }
        if (reel && d < MIN + 0.9) v = v.scale(0.55).add(0, 0.045, 0); // 鉤の真下で止まってぶら下がる
        double max = 1.75;
        if (v.length() > max) v = v.normalize().scale(max);
        p.setDeltaMovement(v);
    }
}
