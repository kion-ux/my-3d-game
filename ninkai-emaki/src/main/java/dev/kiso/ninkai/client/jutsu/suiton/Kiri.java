package dev.kiso.ninkai.client.jutsu.suiton;

import dev.kiso.ninkai.client.fx.FxScreen;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderLivingEvent;
import net.neoforged.neoforge.client.event.ViewportEvent;
import net.neoforged.neoforge.common.NeoForge;

/** 霧の中の見え方: 景色が淡い墨絵へ溶けていく視界の霧と、霧に紛れた者の本来の姿を隠す役。 */
final class Kiri {
    /** 霧の濃さ 0..1。前tick / 今 / 目標 */
    private static float last, now, want;
    /** 見通せる距離 */
    private static float sight = 16, wantSight = 16;
    private static FxScreen.Mode ink;
    /** 紛れている者 → 期限（クライアントの通し時刻） */
    private static final Map<Integer, Integer> VEILED = new HashMap<>();
    private static int clock;
    /** 姿を写し取っている間は隠さない */
    static boolean capturing;

    private Kiri() {}

    static void init() {
        var bus = NeoForge.EVENT_BUS;
        bus.addListener(ClientTickEvent.Post.class, e -> tick());
        bus.addListener(ViewportEvent.RenderFog.class, Kiri::fog);
        bus.addListener(ViewportEvent.ComputeFogColor.class, Kiri::color);
        bus.addListener(RenderLivingEvent.Pre.class, e -> {
            if (!capturing && !VEILED.isEmpty() && VEILED.containsKey(e.getEntity().getId())) e.setCanceled(true);
        });
    }

    /** 毎tick、霧の中にいる間だけ呼ぶ */
    static void hold(float power, float far) {
        if (power <= want) return;
        want = power;
        wantSight = far;
    }

    static void veil(Entity e) {
        VEILED.put(e.getId(), clock + 2);
    }

    private static void tick() {
        clock++;
        if (Minecraft.getInstance().level == null) {
            VEILED.clear();
            last = now = want = 0;
        }
        VEILED.values().removeIf(t -> t < clock);
        last = now;
        now += Mth.clamp(want - now, -0.05F, 0.08F);
        if (want > 0) sight = Mth.lerp(0.2F, sight, wantSight);
        if (now > 0.02F && ink == null) ink = FxScreen.mode(FxScreen.Grade.SUMIE, 1, -1, 6);
        if (ink != null) {
            ink.power = 0.22F * now;
            if (now <= 0.02F) {
                ink.end();
                ink = null;
            }
        }
        want = 0;
    }

    private static float power(double partial) {
        return Mth.lerp((float) partial, last, now);
    }

    private static void fog(ViewportEvent.RenderFog e) {
        float k = power(e.getPartialTick());
        if (k <= 0.001F) return;
        float far = e.getFarPlaneDistance(), q = (float) Math.exp(Mth.lerp(Math.sqrt(k), Math.log(Math.max(far, sight)), Math.log(sight)));
        e.setFarPlaneDistance(Math.min(far, q));
        e.setNearPlaneDistance(Mth.lerp(k, Math.min(e.getNearPlaneDistance(), q * 0.8F), -sight * 0.18F));
        e.setCanceled(true);
    }

    private static void color(ViewportEvent.ComputeFogColor e) {
        float k = power(e.getPartialTick());
        if (k <= 0.001F) return;
        var level = Minecraft.getInstance().level;
        float day = level == null ? 1 : 0.16F + 0.84F * Mth.clamp(Mth.cos(level.getTimeOfDay((float) e.getPartialTick()) * Mth.TWO_PI) * 2 + 0.5F, 0, 1);
        e.setRed(Mth.lerp(k, e.getRed(), 0.60F * day));
        e.setGreen(Mth.lerp(k, e.getGreen(), 0.685F * day));
        e.setBlue(Mth.lerp(k, e.getBlue(), 0.735F * day + 0.025F));
    }
}
