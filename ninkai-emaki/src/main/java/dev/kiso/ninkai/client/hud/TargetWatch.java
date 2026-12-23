package dev.kiso.ninkai.client.hud;

import dev.kiso.ninkai.client.camera.LockOn;
import dev.kiso.ninkai.client.camera.ShoulderCamera;
import dev.kiso.ninkai.ninja.Aim;
import javax.annotation.Nullable;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.decoration.ArmorStand;

/** 狙っている相手。探すのは毎tick1回だけ */
final class TargetWatch {
    @Nullable private static LivingEntity aimed;

    private TargetWatch() {}

    static void tick() {
        aimed = null;
        if (Hud.mode <= 0F || !(Hud.MC.options.getCameraType().isFirstPerson() || ShoulderCamera.active())) return;
        Entity e = Aim.entity(Hud.player, 40, 0.15, x -> x instanceof LivingEntity && !(x instanceof ArmorStand) && !x.isInvisibleTo(Hud.player));
        aimed = e instanceof LivingEntity l && l.isAlive() ? l : null;
    }

    /** 照準が乗っている相手 */
    @Nullable
    static LivingEntity aimed() {
        return aimed;
    }

    /** 固定中の相手、無ければ照準の先 */
    @Nullable
    static LivingEntity main() {
        LivingEntity l = LockOn.target();
        return l != null ? l : aimed;
    }
}
