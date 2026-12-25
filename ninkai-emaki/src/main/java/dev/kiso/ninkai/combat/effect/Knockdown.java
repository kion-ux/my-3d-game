package dev.kiso.ninkai.combat.effect;

import dev.kiso.ninkai.anim.NkAnim;
import dev.kiso.ninkai.combat.Boss;
import dev.kiso.ninkai.combat.CombatState;
import dev.kiso.ninkai.combat.Later;
import dev.kiso.ninkai.util.NkId;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.TagKey;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

/**
 * 強く飛ばされた人型の、宙で回る・壁に打たれる・床に倒れる・起き上がる。{@link dev.kiso.ninkai.combat.Hit} が飛ばした直後に呼ぶ。
 * プレイヤーは操作を奪われず、低く滑って受けるだけ。ボスは倒れない。人型かどうかは {@link #BODY}（データパックで足せる）。
 */
public final class Knockdown {
    /** player/ の体のクリップで動ける人型 */
    public static final TagKey<EntityType<?>> BODY = TagKey.create(Registries.ENTITY_TYPE, NkId.of("hitogata"));
    private static final int DOWN = 20, RISE = 24;
    private static final Map<LivingEntity, Flight> FLYING = new WeakHashMap<>();

    private static final class Flight {
        Vec3 dir;
        double power, lastSpeed;
        int age, down = -1, wall = -1, flips;
        boolean tumbling, back, rising;
    }

    private Knockdown() {}

    /** @param v 与えた速度 @param stop ヒットストップの長さ */
    public static void launched(ServerLevel level, LivingEntity e, Vec3 v, int stop) {
        double flat = Math.sqrt(v.x * v.x + v.z * v.z), power = flat + Math.max(0, v.y - 0.3) * 0.9;
        if (power < 0.72 || Boss.is(e) || e.isPassenger() || !e.getType().is(BODY)) return;
        Flight f = FLYING.get(e);
        boolean fresh = f == null;
        if (fresh) FLYING.put(e, f = new Flight());
        else quiet(e, f);
        f.dir = flat < 0.05 ? e.getLookAngle().scale(-1) : new Vec3(v.x / flat, 0, v.z / flat);
        f.power = power;
        f.age = -stop;
        f.down = f.wall = -1;
        f.tumbling = f.rising = false;
        // 正面から受けたら背中へ、後ろから受けたら前へ倒れる
        double r = e.yBodyRot * Mth.DEG_TO_RAD;
        f.back = -Math.sin(r) * f.dir.x + Math.cos(r) * f.dir.z < 0.2;
        if (!fresh) return;
        Flight it = f;
        Later.repeat(level, 1, i -> {
            if (!e.isRemoved() && e.isAlive() && tick(e, it)) return true;
            FLYING.remove(e, it);
            return false;
        });
    }

    /** いま床に倒れている、または起き上がっている途中か */
    public static boolean down(LivingEntity e) {
        Flight f = FLYING.get(e);
        return f != null && f.down >= 0;
    }

    private static void quiet(LivingEntity e, Flight f) {
        if (f.tumbling) NkAnim.stop(e, "kirimomi");
        if (f.wall >= 0) NkAnim.stop(e, "kabe_uchi");
        if (f.down >= 0) for (String s : new String[] {"down", "taore_mae", "getup", "okiru_mae", "okiru_yoko"}) NkAnim.stop(e, s);
    }

    private static boolean tick(LivingEntity e, Flight f) {
        f.age++;
        if (f.age <= 1) return true;
        boolean player = e instanceof Player;
        Vec3 v = e.getDeltaMovement();
        double flat = Math.sqrt(v.x * v.x + v.z * v.z), was = f.lastSpeed;
        f.lastSpeed = flat;
        if (f.down >= 0) return lying(e, f);
        if (e.isInWater() || e.onClimbable() || e.isPassenger() || f.age > 80) {
            quiet(e, f);
            return false;
        }
        if (player) {
            if (e.onGround() && f.age > 3) {
                if (flat > 0.12 || was > 0.25) NkAnim.play(e, "suberi_uke");
                return false;
            }
            return true;
        }
        if (f.wall >= 0) { // 壁からずり落ちて、膝から前へ崩れる
            if (++f.wall < 12) return true;
            f.back = false;
            fall(e, f);
            return true;
        }
        if (e.horizontalCollision && was > 0.32) {
            quiet(e, f);
            f.tumbling = false;
            f.wall = 0;
            f.dir = f.dir.scale(-1); // 壁を背にして、手前へ崩れる
            face(e, f.dir);
            e.setDeltaMovement(0, Math.min(0, v.y), 0);
            NkAnim.play(e, "kabe_uchi");
            CombatState.hitstun(e, 14);
            return true;
        }
        if (!e.onGround()) {
            CombatState.hitstun(e, 3);
            if (!f.tumbling && f.age > 2 && (f.power > 1.25 || f.age > 11)) {
                f.tumbling = true;
                NkAnim.play(e, "kirimomi");
            }
            return true;
        }
        if (f.age < 4) return true;
        if (f.power < 0.9 && !f.tumbling) return false; // 踏ん張って滑るだけ（体の層が見せる）
        fall(e, f);
        return true;
    }

    private static void fall(LivingEntity e, Flight f) {
        if (f.tumbling) NkAnim.stop(e, "kirimomi");
        if (f.wall >= 0) NkAnim.stop(e, "kabe_uchi");
        f.tumbling = false;
        f.down = 0;
        face(e, f.back ? f.dir.scale(-1) : f.dir);
        NkAnim.play(e, f.back ? "down" : "taore_mae");
        CombatState.hitstun(e, DOWN + RISE - 4);
    }

    private static boolean lying(LivingEntity e, Flight f) {
        if (++f.down == DOWN) {
            NkAnim.stop(e, f.back ? "down" : "taore_mae");
            NkAnim.play(e, f.back ? "okiru_yoko" : "okiru_mae");
        }
        return f.down < DOWN + RISE;
    }

    private static void face(LivingEntity e, Vec3 dir) {
        float yaw = (float) (Mth.atan2(dir.z, dir.x) * Mth.RAD_TO_DEG) - 90F;
        e.setYRot(yaw);
        e.setYBodyRot(yaw);
        e.setYHeadRot(yaw);
    }
}
