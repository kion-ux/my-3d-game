package dev.kiso.ninkai.dev.move;

import dev.kiso.ninkai.client.input.move.MoveEngine;
import dev.kiso.ninkai.ninja.MoveState;
import java.util.Locale;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.common.NeoForge;
import org.slf4j.LoggerFactory;

/** 外套の翼の検証用（開発時のみ）: {@link WireStage} の大路の手前に大鳥居を建て、その上から飛び降りて大路を縫う。 */
public final class WingStage {
    private static final int G = -61, HIGH = 44, X = -26;

    private WingStage() {}

    public static void build(String[] a) {
        WireStage.build(a);
        ServerLevel l = Minecraft.getInstance().getSingleplayerServer().overworld();
        l.getServer().execute(() -> WireStage.torii(l, X, HIGH));
    }

    private static boolean init, on;
    private static int phase, since;
    private static double yaw, pitch, yawV, end;

    /** fly [降りる x]: 鳥居の上 (-24.5, -13, 0.5) から。飛び降り → 急降下 → 翼 → 大路を縫う → 走って降りる */
    public static void fly(String[] a) {
        if (!init) {
            init = true;
            NeoForge.EVENT_BUS.addListener(ClientTickEvent.Pre.class, e -> tick());
        }
        end = a.length > 0 ? Double.parseDouble(a[0]) : 190;
        phase = since = 0;
        yaw = -90;
        pitch = 2;
        yawV = 0;
        on = true;
        MoveDebug.k(new String[] {"ctrl", "down"});
        MoveDebug.k(new String[] {"w", "down"});
    }

    public static void stop(String[] a) {
        on = false;
        for (String k : new String[] {"w", "ctrl", "shift", "space"}) MoveDebug.k(new String[] {k, "up"});
    }

    private static void next() {
        phase++;
        since = 0;
    }

    private static void tick() {
        LocalPlayer p = Minecraft.getInstance().player;
        if (!on || p == null) return;
        Vec3 v = MoveEngine.motion();
        double h = p.getY() - (G + 1), s = Math.max(0.3, v.horizontalDistance()), look = 2, want = -90;
        since++;
        switch (phase) {
            case 0 -> { // 縁で踏み切る
                if (p.getX() > X + 2.2 && p.onGround()) MoveDebug.k(new String[] {"space", "tap", "2"});
                if (!p.onGround() && v.y < 0.1 && since > 3) next();
            }
            case 1 -> { // 頭から落ちる
                look = 40;
                if (since == 2) MoveDebug.k(new String[] {"shift", "down"});
                if (h < 27) {
                    MoveDebug.k(new String[] {"shift", "up"});
                    MoveDebug.k(new String[] {"space", "down"});
                    next();
                }
            }
            case 2 -> {
                boolean land = p.getX() > end;
                double t = land ? 0 : 12 + 6 * Mth.smoothstep(Mth.clamp((p.getX() - 128) / 24, 0, 1));
                double vy = Mth.clamp((t - h) * 0.07, land ? -0.42 : -0.55, 0.40);
                look = -Math.toDegrees(Math.asin(Mth.clamp((vy + 0.072) / (0.92 * s) - 0.05, -0.75, 0.55)));
                double w = Mth.TWO_PI / 62, x = p.getX() - 119 + s * 5, amp = Mth.clamp((p.getX() + 6) / 22, 0, 1) * (land ? 0 : 5.4);
                double z = amp * Math.sin(w * x), slope = amp * w * Math.cos(w * x);
                want = -90 + Math.toDegrees(Math.atan(slope)) + Mth.clamp((z - p.getZ()) * 5, -22, 22);
                if (p.onGround()) {
                    MoveDebug.k(new String[] {"space", "up"});
                    next();
                }
            }
            default -> {
                if (since > 14) {
                    stop(null);
                    return;
                }
            }
        }
        yawV += (Mth.wrapDegrees(want - yaw) * 0.20 - yawV) * 0.35;
        yaw += yawV;
        pitch += (look - pitch) * 0.16;
        p.setYRot((float) yaw);
        p.setXRot((float) pitch);
        if (since % 5 == 0) LoggerFactory.getLogger("ninkai_dev").info("[NKDEV] {}", String.format(Locale.ROOT, "翼 %d %s x=%.1f y=%.1f z=%.1f v=%.2f vy=%+.2f", phase, MoveEngine.state(), p.getX(), h, p.getZ(), s, v.y));
    }
}
