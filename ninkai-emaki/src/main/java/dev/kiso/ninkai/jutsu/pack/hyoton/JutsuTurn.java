package dev.kiso.ninkai.jutsu.pack.hyoton;

import net.minecraft.world.phys.Vec3;

/** 向きを、決まった角度までしか変えずに寄せる */
final class JutsuTurn {
    private JutsuTurn() {}

    static Vec3 turn(Vec3 v, Vec3 want, double degrees) {
        double a = Math.toDegrees(Math.acos(Math.max(-1, Math.min(1, v.dot(want)))));
        return a <= degrees ? want : v.scale(1 - degrees / a).add(want.scale(degrees / a)).normalize();
    }
}
