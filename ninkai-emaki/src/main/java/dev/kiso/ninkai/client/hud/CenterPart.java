package dev.kiso.ninkai.client.hud;

import static dev.kiso.ninkai.client.hud.Hud.art;
import static dev.kiso.ninkai.client.hud.Hud.cast;
import static dev.kiso.ninkai.client.hud.Hud.dt;
import static dev.kiso.ninkai.client.hud.Hud.ink;
import static dev.kiso.ninkai.client.hud.Hud.now;

import dev.kiso.ninkai.client.camera.LockOn;
import dev.kiso.ninkai.client.camera.ShoulderCamera;
import dev.kiso.ninkai.client.gui.kit.Kit;
import dev.kiso.ninkai.client.gui.kit.Motion;
import dev.kiso.ninkai.client.gui.kit.UiSounds;
import dev.kiso.ninkai.jutsu.CastState;
import dev.kiso.ninkai.jutsu.School;
import javax.annotation.Nullable;
import net.minecraft.client.AttackIndicatorStatus;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.monster.Enemy;

/** 照準・溜めの円相・照準固定の印。肩越しの三人称でも同じ照準を出す。 */
final class CenterPart {
    private static float hot, spread, ring, chargeShown, full, lockAge, attack = 1F;
    private static boolean wasFull;
    @Nullable private static LivingEntity locked;

    private CenterPart() {}

    /** この照準を使う場面か（バニラと肩越しの照準を止める条件と同じ） */
    static boolean ownCrosshair() {
        return Hud.ready() && Hud.status != null && Hud.status.ninjaMode && HudConfig.ENABLED.get() && HudConfig.CROSSHAIR.get()
            && !Hud.MC.options.hideGui && Hud.mode > 0F;
    }

    static void render(GuiGraphics g) {
        if (Hud.mode <= 0.01F) {
            locked = null;
            return;
        }
        Hud.on(g).alpha(HudConfig.opacity() * Hud.mode);
        lock();
        boolean aiming = Hud.MC.options.getCameraType().isFirstPerson() || ShoulderCamera.active();
        if (aiming && HudConfig.CROSSHAIR.get() && !Hud.debugOpen()) crosshair();
        if (aiming || cast.phase == CastState.Phase.CHARGE) charge();
        ink.flush();
    }

    private static void crosshair() {
        float cx = Hud.w / 2F, cy = Hud.h / 2F;
        boolean enemy = TargetWatch.aimed() instanceof Enemy || TargetWatch.aimed() != null && TargetWatch.aimed() == LockOn.target();
        hot = Motion.approach(hot, enemy ? 1F : 0F, dt, 16F);
        CastState.Phase p = cast.phase;
        float want = p == CastState.Phase.CHARGE ? 7F : p == CastState.Phase.SIGNS ? 1.5F : p == CastState.Phase.RELEASE ? 4F * (1F - cast.ticks / 12F) : 0F;
        if (Hud.player.isSprinting()) want += 1.6F;
        spread = Motion.approach(spread, want, dt, 14F);
        float r = 6.4F + spread - 1.8F * hot;
        int col = Kit.mix(Kit.WASHI, Kit.SHU_BRIGHT, hot);
        int edge = Kit.alpha(0xFF0C0A10, 0.80F);
        // 狙いが敵に乗ると、色だけでなく「×」へ回り込んで締まる
        float turn = 45F * Motion.smooth(hot);
        for (int i = 0; i < 4; i++) {
            float deg = i * 90F + turn;
            float c = (float) Math.cos(Math.toRadians(deg)), s = (float) Math.sin(Math.toRadians(deg));
            ink.rotated(art.tick, cx + c * r, cy + s * r, 7.2F, 2.9F, deg + 180F, edge);
            ink.rotated(art.tick, cx + c * r, cy + s * r, 5.8F, 1.6F, deg + 180F, col);
        }
        ink.center(art.dot, cx, cy, 3.1F, 3.1F, edge);
        ink.center(art.dot, cx, cy, 1.9F, 1.9F, col);
        // 殴りの溜まり具合（バニラの設定が「照準」の時だけ）
        if (Hud.MC.options.attackIndicator().get() == AttackIndicatorStatus.CROSSHAIR) {
            float a = Hud.player.getAttackStrengthScale(0F);
            attack = a >= 1F ? Motion.toward(attack, 1.3F, dt) : a;
            if (attack < 1.3F) {
                float fade = 1F - Motion.span(attack, 1F, 1.3F);
                ink.center(art.ringTrack, cx, cy, 27F, 27F, Kit.alpha(0xFF0C0A10, 0.35F * fade));
                ink.reveal(0F, Math.min(1F, attack), 2).center(art.ringBrush, cx, cy, 27F, 27F, Kit.alpha(Kit.WASHI, 0.75F * fade));
            }
        }
    }

    /** 溜めると円相が一筆で閉じていく。閉じ切ると光が走る。照射中は残り時間が輪で減る */
    private static void charge() {
        boolean on = cast.phase == CastState.Phase.CHARGE && cast.jutsu != null;
        boolean channel = cast.phase == CastState.Phase.CHANNEL && cast.jutsu != null;
        ring = Motion.toward(ring, on || channel ? 1F : 0F, dt * (on || channel ? 9F : 5F));
        if (ring <= 0F) {
            wasFull = false;
            full = 0F;
            return;
        }
        School s = cast.jutsu != null ? cast.jutsu.school() : HeaderPart.selected() != null ? HeaderPart.selected().school() : School.KATON;
        if (on) chargeShown = Motion.clamp((cast.ticks + Hud.partial) / Math.max(1F, cast.jutsu.maxChargeTicks()));
        if (channel) chargeShown = 1F - Motion.clamp((cast.ticks + Hud.partial) / Math.max(1F, cast.jutsu.maxChannelTicks()));
        boolean isFull = on && chargeShown >= 1F;
        if (isFull && !wasFull) {
            full = 0F;
            UiSounds.READY.play();
        }
        wasFull = isFull;
        full += dt;
        float cx = Hud.w / 2F, cy = Hud.h / 2F;
        int main = Kit.mix(Kit.rgb(s.main), Kit.rgb(s.bright), 0.2F);
        float d = (channel ? 40F : 48F) * (1.25F - 0.25F * Motion.outCubic(ring));
        float shake = isFull && !HudConfig.calm() ? (float) Math.sin(now * 40F) * 0.35F : 0F;
        ink.center(art.enso, cx, cy, d, d, Kit.alpha(0xFF0C0A10, 0.42F * ring));
        if (isFull) {
            float p = Motion.outCubic(full / 0.45F);
            ink.center(art.halo, cx, cy, d * (1.1F + 0.5F * p), d * (1.1F + 0.5F * p), Kit.alpha(Kit.rgb(s.bright), (1F - p) * 0.9F));
            ink.center(art.glow, cx, cy, d * 1.5F, d * 1.5F, Kit.alpha(main, 0.22F + 0.10F * Motion.pulse(now, 0.5F)));
        }
        ink.reveal(0F, chargeShown, 3).center(art.enso, cx + shake, cy, d, d, Kit.alpha(isFull ? Kit.rgb(s.bright) : main, ring));
    }

    private static void lock() {
        LivingEntity t = LockOn.target();
        if (t != locked) {
            locked = t;
            lockAge = 0F;
        }
        if (t == null) return;
        lockAge += dt;
        HudWorld.project(t, t.getBbHeight() * 0.55);
        float x = HudWorld.x, y = HudWorld.y, m = 16F;
        if (HudWorld.front && x > m && x < Hud.w - m && y > m && y < Hud.h - m) {
            float size = Math.max(18F, Math.min(64F, Math.max(t.getBbHeight(), t.getBbWidth()) * HudWorld.unit * 0.62F));
            float in = Motion.outCubic(lockAge / 0.28F);
            float r = size * 0.5F * (2.1F - 1.1F * in), b = Math.max(7F, size * 0.34F);
            float turn = (1F - in) * 90F + (HudConfig.calm() ? 0F : now * 24F % 360F);
            for (int i = 0; i < 4; i++) {
                float deg = turn + i * 90F, rad = (float) Math.toRadians(deg + 225F);
                float px = x + (float) Math.cos(rad) * r * 1.16F, py = y + (float) Math.sin(rad) * r * 1.16F;
                ink.rotated(art.bracket, px, py, b + 1.4F, b + 1.4F, deg, Kit.alpha(0xFF0C0A10, 0.7F * in));
                ink.rotated(art.bracket, px, py, b, b, deg, Kit.alpha(Kit.SHU_BRIGHT, in));
            }
            return;
        }
        // 画面の外: 縁に矢印
        float cx = Hud.w / 2F, cy = Hud.h / 2F, dx = x - cx, dy = y - cy;
        if (!HudWorld.front) {
            dx = -dx;
            dy = Math.abs(dy) + 1F;
        }
        float k = Math.min((cx - 22F) / Math.max(1F, Math.abs(dx)), (cy - 30F) / Math.max(1F, Math.abs(dy)));
        float deg = (float) Math.toDegrees(Math.atan2(dy, dx));
        float push = 2F * Motion.pulse(now, 0.8F);
        float px = cx + dx * k + (float) Math.cos(Math.toRadians(deg)) * push, py = cy + dy * k + (float) Math.sin(Math.toRadians(deg)) * push;
        ink.rotated(art.chevron, px, py, 13F, 13F, deg, Kit.alpha(0xFF0C0A10, 0.7F));
        ink.rotated(art.chevron, px, py, 11F, 11F, deg, Kit.SHU_BRIGHT);
    }
}
