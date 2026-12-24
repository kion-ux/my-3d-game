package dev.kiso.ninkai.combat.clash;

import java.util.function.BiConsumer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

final class Vec3Util {
    private Vec3Util() {}

    /** 胸の高さと、体の正面 */
    static void chest(LivingEntity who, BiConsumer<Vec3, Vec3> f) {
        f.accept(who.position().add(0, who.getBbHeight() * 0.7, 0), Vec3.directionFromRotation(0, who.getYRot()));
    }

    static Vec3 flat(Vec3 v, Vec3 fallback) {
        Vec3 f = new Vec3(v.x, 0, v.z);
        return f.lengthSqr() < 1.0E-4 ? fallback : f.normalize();
    }

    /** 受ける側の体の右 */
    static Vec3 right(Vec3 look) {
        return new Vec3(-look.z, 0, look.x);
    }
}
