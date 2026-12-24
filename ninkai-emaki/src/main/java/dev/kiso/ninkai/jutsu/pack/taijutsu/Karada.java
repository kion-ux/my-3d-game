package dev.kiso.ninkai.jutsu.pack.taijutsu;

import dev.kiso.ninkai.combat.CombatState;
import dev.kiso.ninkai.combat.HitStop;
import dev.kiso.ninkai.combat.Targets;
import dev.kiso.ninkai.jutsu.JutsuContext;
import java.util.List;
import javax.annotation.Nullable;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** 体術に共通の体さばき（踏み込み・向き・間） */
final class Karada {
    private Karada() {}

    /** ヒットストップで体が止まっている間は、技の時計も進めない（アニメの時計と同じ動き） */
    static boolean still(LivingEntity e) {
        CombatState s = CombatState.get(e);
        return s != null && s.hitstopUntil > e.level().getGameTime();
    }

    /** 相手の胴の表面までの水平の隙間（ブロック） */
    static double gap(LivingEntity who, LivingEntity to) {
        AABB b = to.getBoundingBox();
        double x = Mth.clamp(who.getX(), b.minX, b.maxX) - who.getX(), z = Mth.clamp(who.getZ(), b.minZ, b.maxZ) - who.getZ();
        return Math.sqrt(x * x + z * z) - who.getBbWidth() * 0.5;
    }

    static Vec3 flat(Vec3 v, Vec3 fallback) {
        Vec3 f = new Vec3(v.x, 0, v.z);
        return f.lengthSqr() < 1e-4 ? fallback : f.normalize();
    }

    static Vec3 toward(LivingEntity who, @Nullable LivingEntity to, Vec3 fallback) {
        return to == null ? fallback : flat(to.position().subtract(who.position()), fallback);
    }

    /** モブは相手へ体ごと向き直る（プレイヤーの視線は動かさない） */
    static void face(LivingEntity who, Vec3 d) {
        if (!(who instanceof Mob)) return;
        float yaw = (float) (Mth.atan2(-d.x, d.z) * Mth.RAD_TO_DEG);
        who.setYRot(yaw);
        who.setYHeadRot(yaw);
        who.setYBodyRot(yaw);
    }

    /** 地面の摩擦を見込んで dist だけ滑り込む速さを与える。縁から飛び出さないよう、先に足場が無ければ半分にする */
    static void slide(JutsuContext ctx, Vec3 dir, double dist, double max) {
        LivingEntity w = ctx.caster;
        Vec3 v = w.getDeltaMovement();
        double k = Mth.clamp(dist / 2.2, -0.2, max);
        if (w.onGround() && k > 0.25 && ctx.ground(w.position().add(dir.scale(dist)).add(0, 0.6, 0), 1, 3.5) == null) k *= 0.45;
        HitStop.set(w, new Vec3(dir.x * k, w.onGround() ? v.y : Math.max(v.y * 0.5, -0.05), dir.z * k));
        w.fallDistance = 0;
    }

    /** 正面の相手。先頭が主目標 */
    static List<LivingEntity> front(LivingEntity who, Vec3 dir, double reach, double half, @Nullable LivingEntity focus) {
        List<LivingEntity> near = Targets.cone(who, who.position().add(0, who.getBbHeight() * 0.6, 0).subtract(dir.scale(0.3)), dir, reach + 0.3 + who.getBbWidth() * 0.3, half);
        if (focus != null && near.size() > 1 && near.contains(focus)) {
            near = new java.util.ArrayList<>(near);
            near.remove(focus);
            near.add(0, focus);
        }
        return near;
    }
}
