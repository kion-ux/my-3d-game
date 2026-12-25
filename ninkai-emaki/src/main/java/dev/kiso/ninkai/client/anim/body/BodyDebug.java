package dev.kiso.ninkai.client.anim.body;

import dev.kiso.ninkai.client.anim.human.PlayerPoser;
import dev.kiso.ninkai.client.anim.rig.Pose;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.phys.Vec3;
import org.slf4j.LoggerFactory;

/** 台本の call から使う確かめ用 */
public final class BodyDebug {
    private BodyDebug() {}

    /** 1人1こまにかかる時間を計って記録に書く */
    public static void bench() {
        LocalPlayer p = Minecraft.getInstance().player;
        Pose pose = PlayerPoser.pose(p, 1F);
        int n = 20000;
        long t = 0;
        for (int i = 0; i < n * 2; i++) {
            if (i == n) t = System.nanoTime();
            BodyLayer.Mix m = BodyLayer.MIX.clear();
            m.partial = 1F;
            BodyLayer.apply(pose, p, m);
        }
        LoggerFactory.getLogger("BodyDebug").info("[NKBODY] {} us/人", String.format("%.2f", (System.nanoTime() - t) / 1000.0 / n));
    }

    /** 本人を押す。dir は体に対する角度(度、0=正面から押される 90=右から) */
    public static void hit(String... a) {
        LocalPlayer p = Minecraft.getInstance().player;
        Vec3 d = Vec3.directionFromRotation(0F, p.yBodyRot + Float.parseFloat(a[0])).scale(-1);
        BodyState.hit(p, d, Float.parseFloat(a[1]), Float.parseFloat(a[2]));
    }

    /** 一番近い敵を、強い打撃で飛ばす（倒れ・壁・宙返りの確認）。角度は敵から見た当たった側 0=正面 90=右 180=背後 */
    public static void launch(String... args) {
        Minecraft mc = Minecraft.getInstance();
        var server = mc.getSingleplayerServer();
        if (server == null || mc.player == null) return;
        java.util.UUID id = mc.player.getUUID();
        server.execute(() -> {
            var me = server.getPlayerList().getPlayer(id);
            if (me == null) return;
            var e = me.serverLevel().getNearestEntity(net.minecraft.world.entity.Mob.class, net.minecraft.world.entity.ai.targeting.TargetingConditions.forNonCombat().ignoreLineOfSight(), me, me.getX(), me.getY(), me.getZ(), me.getBoundingBox().inflate(16));
            if (e == null) return;
            double a = Math.toRadians(e.yBodyRot + Float.parseFloat(args[0]));
            var from = e.position().add(-Math.sin(a) * 2, 0, Math.cos(a) * 2);
            dev.kiso.ninkai.combat.Hit.by(me).damage(1F).from(from).knockback(Double.parseDouble(args[1])).launch(Double.parseDouble(args[2])).apply(e);
        });
    }

    /** バニラの敵への適用を切り替える（true / false） */
    public static void mobs(String... a) {
        BodyConfig.vanillaMobs(Boolean.parseBoolean(a[0]));
    }
}
