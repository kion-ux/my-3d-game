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
    public static void hit(String deg, String height, String strength) {
        LocalPlayer p = Minecraft.getInstance().player;
        Vec3 d = Vec3.directionFromRotation(0F, p.yBodyRot + Float.parseFloat(deg)).scale(-1);
        BodyState.hit(p, d, Float.parseFloat(height), Float.parseFloat(strength));
    }
}
