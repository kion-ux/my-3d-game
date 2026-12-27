package dev.kiso.ninkai.client.keshin;

import dev.kiso.ninkai.keshin.KeshinState.Phase;
import javax.annotation.Nullable;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/** 化身をまとう間の視点。一人称は化身の目の高さから見下ろし、三人称は踊り手ごと収まる所まで引く */
public final class KeshinCamera {
    private static float rise, pull;
    private static double high = 5.6;

    private KeshinCamera() {}

    /** @return 化身のためのカメラの場所。まとっていなければ null（CameraClient から毎フレーム1度） */
    @Nullable
    public static Vec3 place(LocalPlayer p, Vec3 eye, Vec3 usual, float partial, double dt) {
        if (!KeshinConfig.HIGH.get()) return null;
        Odori o = KeshinClient.of(p);
        boolean first = Minecraft.getInstance().options.getCameraType().isFirstPerson(), live = o != null && o.alive() && o.fallAge < 0;
        float ticks = (float) Math.min(dt * 20, 4);
        float wantRise = live && first ? o.risen(partial) : 0, wantPull = live && !first && o.openAge > 24 ? 1 : 0;
        // 面の闇の中で上がりきる。消える時は、ゆっくり地上へ降りる
        rise = wantRise > rise ? wantRise : first ? Mth.approach(rise, wantRise, ticks / 16F) : 0;
        pull = first ? 0 : Mth.approach(pull, wantPull, ticks / 18F);
        if (rise <= 0 && pull <= 0) return null;
        if (first) {
            float e = rise * rise * (3 - 2 * rise);
            Vec3 f = Vec3.directionFromRotation(0, p.getViewYRot(partial)), up = eye.add(f.scale(0.25)).add(0, 5.75, 0);
            double room = clear(p, eye, up);
            high = Mth.lerp(Math.min(1, ticks * 0.25), high, room);
            double bob = o == null ? 0 : o.sway(partial);
            return eye.add(up.subtract(eye).scale(Math.min(high, room) * e)).add(0, bob * e, 0);
        }
        float e = pull * pull * (3 - 2 * pull), yaw = p.getViewYRot(partial), pitch = p.getViewXRot(partial);
        Vec3 look = Vec3.directionFromRotation(pitch, yaw), flat = Vec3.directionFromRotation(0, yaw), right = new Vec3(-flat.z, 0, flat.x);
        Vec3 focus = eye.add(0, 1.3, 0), want = eye.add(right.scale(0.8)).add(0, 2.9, 0).add(look.scale(-12.4));
        Vec3 far = focus.add(want.subtract(focus).scale(clear(p, focus, want)));
        return usual.lerp(far, e);
    }

    /** a から b へ、壁に当たらずに行ける割合 */
    private static double clear(LocalPlayer p, Vec3 a, Vec3 b) {
        Vec3 d = b.subtract(a);
        double len = d.length(), best = 1;
        for (int i = 0; i < 5; i++) {
            Vec3 s = i == 0 ? Vec3.ZERO : new Vec3((i & 1) == 0 ? 0.35 : -0.35, i < 3 ? 0.25 : -0.25, (i & 1) == 0 ? -0.35 : 0.35);
            HitResult h = p.level().clip(new ClipContext(a.add(s), b.add(s), ClipContext.Block.VISUAL, ClipContext.Fluid.NONE, p));
            if (h.getType() != HitResult.Type.MISS) best = Math.min(best, Math.max(0.02, (h.getLocation().distanceTo(a.add(s)) - 0.35) / len));
        }
        return best;
    }

    /** 自分の手と武器を隠すか */
    static boolean hidesHands(LocalPlayer p) {
        Odori o = KeshinClient.of(p);
        return rise > 0.05F || o != null && o.fallAge < 0 && (o.phase() != Phase.OPEN || o.openAge > 40 || o.openTicks < 60);
    }

    static float rise() {
        return rise;
    }

    static void clear() {
        rise = pull = 0;
    }
}
