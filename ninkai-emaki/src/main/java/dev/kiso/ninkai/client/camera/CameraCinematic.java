package dev.kiso.ninkai.client.camera;

import dev.kiso.ninkai.client.input.MoveClientConfig;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import javax.annotation.Nullable;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.util.Mth;

/**
 * 大技のための短いカメラ演出。術者を中心にした軌道を、時刻つきの構図でつなぐ。
 * 操作は奪わない: 視線も照準もそのままで、写す位置だけが変わり、終わると元の視点へ溶けて戻る。
 *
 * <pre>
 * CameraCinematic.register("katon_insei", new Shot(24, 3, 7,
 *     new Key(0, 3.0, 35, 5, 0.2, 0),        // t, 距離, 方位(0=背後, 180=正面), 俯角, 高さ, 視野角の変化
 *     new Key(14, 5.5, 10, -20, 0.6, 0.1)));
 * CameraCinematic.play("katon_insei");       // 自分のクライアントで
 * CameraCue.cinematic(player, "katon_insei") // サーバーから
 * </pre>
 * 1.5秒以内を目安に、S級・A級の発動の瞬間だけに使う。
 */
public final class CameraCinematic {
    /** @param t tick @param distance 注視点からの距離 @param yaw 背後からの回り込み（度。正で右へ） @param pitch 正で見下ろす @param height 注視点の高さの調整 @param fov 視野角の変化の割合 */
    public record Key(double t, double distance, double yaw, double pitch, double height, double fov) {}

    /** @param length 全体の長さ（tick） @param in 入りの溶け込み @param out 戻りの溶け込み */
    public record Shot(double length, double in, double out, List<Key> keys) {
        public Shot(double length, double in, double out, Key... keys) {
            this(length, in, out, List.of(keys));
        }
    }

    record Pose(double distance, double yaw, double pitch, double height, double fov, double weight) {}

    private static final Map<String, Shot> SHOTS = new HashMap<>();
    @Nullable private static Shot now;
    private static double time;
    private static float baseYaw;

    static {
        register("reveal", new Shot(26, 3, 8, new Key(0, 2.6, 150, -6, -0.1, -0.08), new Key(16, 3.4, 125, 2, 0.0, 0.0), new Key(26, 4.6, 95, 8, 0.2, 0.05)));
        register("low_hero", new Shot(22, 3, 7, new Key(0, 2.8, 25, -22, -0.7, 0.05), new Key(22, 4.4, 8, -14, -0.4, 0.12)));
        register("overhead", new Shot(24, 4, 8, new Key(0, 5.0, 0, 30, 0.8, 0.0), new Key(24, 9.0, -18, 55, 1.6, 0.1)));
        register("orbit", new Shot(28, 3, 8, new Key(0, 3.6, -50, 8, 0.0, 0.0), new Key(28, 4.4, 60, 12, 0.2, 0.06)));
        register("pull_back", new Shot(20, 2, 9, new Key(0, 3.0, 12, 8, 0.0, -0.05), new Key(12, 8.0, 6, 14, 0.8, 0.14), new Key(20, 8.6, 5, 15, 0.9, 0.1)));
    }

    private CameraCinematic() {}

    public static void register(String name, Shot shot) {
        SHOTS.put(name, shot);
    }

    public static void play(String name) {
        Shot s = SHOTS.get(name);
        if (s != null) play(s);
    }

    public static void play(Shot shot) {
        LocalPlayer p = Minecraft.getInstance().player;
        if (p == null || !MoveClientConfig.CINEMATIC.get()) return;
        now = shot;
        time = 0;
        baseYaw = p.getYRot();
    }

    public static void stop() {
        if (now != null) time = Math.max(time, now.length - now.out);
    }

    public static boolean playing() {
        return now != null;
    }

    static float baseYaw() {
        return baseYaw;
    }

    static void advance(double dt) {
        if (now != null && (time += dt * 20) >= now.length) now = null;
    }

    @Nullable
    static Pose pose() {
        if (now == null) return null;
        List<Key> k = now.keys;
        int i = 0;
        while (i < k.size() - 1 && k.get(i + 1).t <= time) i++;
        Key a = k.get(i), b = k.get(Math.min(i + 1, k.size() - 1));
        double f = a == b ? 0 : smooth((time - a.t) / (b.t - a.t));
        double w = Math.min(now.in <= 0 ? 1 : time / now.in, now.out <= 0 ? 1 : (now.length - time) / now.out);
        return new Pose(Mth.lerp(f, a.distance, b.distance), Mth.lerp(f, a.yaw, b.yaw), Mth.lerp(f, a.pitch, b.pitch),
            Mth.lerp(f, a.height, b.height), Mth.lerp(f, a.fov, b.fov), smooth(w));
    }

    private static double smooth(double x) {
        double c = Mth.clamp(x, 0, 1);
        return c * c * (3 - 2 * c);
    }

    static void clear() {
        now = null;
    }
}
