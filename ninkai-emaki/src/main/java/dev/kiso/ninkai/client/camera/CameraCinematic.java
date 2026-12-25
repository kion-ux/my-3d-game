package dev.kiso.ninkai.client.camera;

import dev.kiso.ninkai.client.input.MoveClientConfig;
import dev.kiso.ninkai.client.input.NinjaKeys;
import dev.kiso.ninkai.client.fx.stage.Stage;
import dev.kiso.ninkai.fx.CutGuard;
import dev.kiso.ninkai.jutsu.JutsuRank;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import javax.annotation.Nullable;
import net.minecraft.client.Camera;
import net.minecraft.client.DeltaTracker;
import dev.kiso.ninkai.mixin.input.KeyMappingAccess;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.MovementInputUpdateEvent;
import net.neoforged.neoforge.client.event.RenderGuiEvent;
import net.neoforged.neoforge.client.event.RenderGuiLayerEvent;
import net.neoforged.neoforge.client.event.ViewportEvent;
import net.neoforged.neoforge.client.gui.VanillaGuiLayers;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.network.PacketDistributor;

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
 * 1.5秒以内を目安に、発動の瞬間だけに使う。何枚もの構図をつなぐ奥義は {@link CutList}（こちらは操作と画面を借りる代わりに、
 * X かスニークでいつでも抜けられ、その間は {@link CutGuard} が術者を守る）。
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

    private static final ResourceLocation BAR = dev.kiso.ninkai.util.NkId.of("textures/gui/cut_bar.png");
    @Nullable private static CutList list;
    private static boolean eyes;
    private static double clock, leave = -1, bars, clear = 1;
    private static boolean wasShift;

    private CameraCinematic() {}

    // ------------------------------------------------------------ カット割り

    static void init() {
        NeoForge.EVENT_BUS.addListener(MovementInputUpdateEvent.class, e -> {
            if (!cutting() || e.getEntity() != Minecraft.getInstance().player) return;
            var in = e.getInput();
            in.forwardImpulse = in.leftImpulse = 0;
            in.up = in.down = in.left = in.right = in.jumping = in.shiftKeyDown = false;
        });
        NeoForge.EVENT_BUS.addListener(RenderGuiLayerEvent.Pre.class, e -> {
            var n = e.getName();
            if (cutting() && !n.equals(VanillaGuiLayers.CHAT) && !n.equals(VanillaGuiLayers.TITLE) && !n.equals(VanillaGuiLayers.DEBUG_OVERLAY) && !n.equals(VanillaGuiLayers.SUBTITLE_OVERLAY)) e.setCanceled(true);
        });
        NeoForge.EVENT_BUS.addListener(RenderGuiEvent.Pre.class, e -> bars(e.getGuiGraphics(), e.getPartialTick()));
    }

    static void play(CutList l) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || l.who != mc.player || !MoveClientConfig.CUTS.get().allows(l.rank)) return;
        end();
        eyes = mc.options.getCameraType().isFirstPerson();
        if (eyes ? l.gazes.isEmpty() : l.cuts.isEmpty()) return;
        list = l;
        clock = 0;
        leave = -1;
        clear = 1;
        now = null;
        wasShift = mc.options.keyShift.isDown();
        if (l.rank.ordinal() >= JutsuRank.A.ordinal()) Stage.quiet(eyes ? l.eyesLength() : l.length() + l.out);
        if (!eyes) PacketDistributor.sendToServer(new CutGuard.CutPayload(true));
    }

    /** 三人称のカットの最中（元の視点へ戻る間は含まない） */
    public static boolean cutting() {
        return list != null && !eyes && leave < 0;
    }

    /** 今のカットを抜ける。サーバーの守りも同時に終わる */
    public static void skip() {
        if (list == null) return;
        if (cutting()) {
            PacketDistributor.sendToServer(new CutGuard.CutPayload(false));
            leave = clock;
            Stage.loud();
        } else if (eyes) {
            end();
        }
    }

    private static void end() {
        if (cutting()) PacketDistributor.sendToServer(new CutGuard.CutPayload(false));
        if (list != null) Stage.loud();
        list = null;
    }

    private static void run(double dt) {
        bars = Mth.clamp(bars + (cutting() ? dt * 7 : -dt * 5), 0, 1);
        if (list == null) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || !mc.player.isAlive()) {
            end();
            return;
        }
        clock += dt * 20;
        boolean shift = mc.options.keyShift.isDown();
        if (clock > 3 && (shift && !wasShift || ((KeyMappingAccess) (Object) NinjaKeys.CANCEL).ninkai$raw())) skip(); // 忍モードの外でも効くよう、押されている事だけを見る
        wasShift = shift;
        if (list == null) return;
        if (eyes) {
            CutList.Gaze last = list.gazes.getLast();
            if (clock >= last.at() + last.ticks() || !mc.options.getCameraType().isFirstPerson()) list = null;
        } else {
            if (mc.options.getCameraType().isFirstPerson()) skip();
            if (leave < 0 && clock >= list.length()) {
                PacketDistributor.sendToServer(new CutGuard.CutPayload(false));
                leave = list.length();
            }
            if (leave >= 0 && clock >= leave + list.out) list = null;
        }
    }

    private record View(Vec3 pos, float yaw, float pitch, float roll, float fov) {}

    private static View view(LocalPlayer p, double t) {
        CutList.Cut c = list.cuts.getLast();
        double k = 1;
        for (CutList.Cut q : list.cuts) {
            if (t < q.ticks) {
                c = q;
                k = q.ease.applyAsDouble(Mth.clamp(t / q.ticks, 0, 1));
                break;
            }
            t -= q.ticks;
        }
        Vec3 look = c.look.get().lerp(c.lookTo.get(), k), at = c.from.get().lerp(c.to.get(), k);
        // 壁の向こうへは置かない。塞がれたら、術者（空中のカットは見る点）の側へ寄せる
        Vec3 pivot = c.free ? look : p.getPosition(CutList.partial()).add(0, p.getBbHeight() * 0.8, 0), d = at.subtract(pivot);
        double free = c.free ? open(p, look, at, d) : ShoulderCamera.sweep(p, pivot, d);
        clear = free < clear ? free : Mth.lerp(0.12, clear, free);
        at = pivot.add(d.scale(Math.max(clear, Math.min(1, 0.9 / Math.max(0.9, d.length())))));
        Vec3 f = look.subtract(at);
        float yaw = (float) (Mth.atan2(f.z, f.x) * Mth.RAD_TO_DEG) - 90, pitch = (float) -(Mth.atan2(f.y, f.horizontalDistance()) * Mth.RAD_TO_DEG);
        return new View(at, yaw, pitch, (float) Mth.lerp(k, c.roll, c.rollTo), (float) Mth.lerp(k, c.fov, c.fovTo));
    }

    /**
     * 空中に置くカットの置き場所。屋外では、途中に木が1本あるだけで何十ブロックも寄らないよう、
     * 置きたい所から見る点へ少しずつ近づけて、最初に見通しの開けた所を採る。屋根の下では壁の手前で止める
     */
    private static double open(LocalPlayer p, Vec3 look, Vec3 at, Vec3 d) {
        double len = d.length(), need = Math.min(7, len * 0.4);
        if (len < 4 || !p.level().canSeeSky(p.blockPosition().above())) return ShoulderCamera.sweep(p, look, d);
        for (double k = 1; k > 0.3; k -= 0.06) {
            Vec3 q = look.add(d.scale(k));
            if (p.level().noCollision(AABB.ofSize(q, 0.8, 0.8, 0.8)) && ShoulderCamera.sweep(p, q, d.scale(-need / len)) > 0.99) return k;
        }
        return ShoulderCamera.sweep(p, look, d);
    }

    private static double cutTime() {
        return leave >= 0 ? leave - 0.01 : clock;
    }

    /** 元の視点へ戻った割合 0..1 */
    private static double back(Vec3 cut, Vec3 home) {
        if (leave < 0) return 0;
        double t = list.out <= 0 ? 1 : Mth.clamp((clock - leave) / list.out, 0, 1);
        return cut.distanceTo(home) > 14 ? 1 : smooth(t); // 遠くからは、飛んで帰らず切り替える
    }

    /** カットの間の、カメラの最終的な置き場所。カットが無ければ null（CameraClient から） */
    @Nullable
    static CameraClient.Result place(LocalPlayer p, Camera cam, Vec3 home, boolean detached) {
        if (list == null || eyes) return null;
        View v = view(p, cutTime());
        double b = back(v.pos, home);
        float yaw = v.yaw + Mth.wrapDegrees(cam.getYRot() - v.yaw) * (float) b;
        return new CameraClient.Result(v.pos.lerp(home, b), yaw, Mth.lerp((float) b, v.pitch, cam.getXRot()), v.roll * (float) (1 - b), true, detached || b < 0.9);
    }

    /** 一人称: 視線だけを借りて動かす（照準そのものは変えない） */
    static void eyes(ViewportEvent.ComputeCameraAngles e) {
        if (list == null || !eyes) return;
        Vec3 cam = e.getCamera().getPosition();
        float yaw = e.getYaw(), pitch = e.getPitch(), y0 = 0, p0 = 0, r0 = 0, y1, p1, r1;
        for (CutList.Gaze g : list.gazes) {
            if (clock < g.at()) break;
            double k = smooth((clock - g.at()) / g.ticks());
            y1 = p1 = 0;
            r1 = g.roll();
            Vec3 s = g.spot() == null ? null : g.spot().get();
            if (s != null) {
                Vec3 f = s.subtract(cam);
                y1 = Mth.wrapDegrees((float) (Mth.atan2(f.z, f.x) * Mth.RAD_TO_DEG) - 90 - yaw) * g.weight();
                p1 = ((float) -(Mth.atan2(f.y, f.horizontalDistance()) * Mth.RAD_TO_DEG) - pitch) * g.weight();
            }
            y0 = (float) Mth.lerp(k, y0, y1);
            p0 = (float) Mth.lerp(k, p0, p1);
            r0 = (float) Mth.lerp(k, r0, r1);
        }
        e.setYaw(yaw + y0);
        e.setPitch(Mth.clamp(pitch + p0, -89, 89));
        e.setRoll(e.getRoll() + r0);
    }

    /** 一人称: 爆風で押される量（視線の後ろへ、ブロック） */
    static double push() {
        if (list == null || !eyes) return 0;
        double v = 0;
        for (CutList.Gaze g : list.gazes) {
            if (clock < g.at()) break;
            v = Mth.lerp(smooth((clock - g.at()) / g.ticks()), v, g.push());
        }
        return v;
    }

    /** 視野角の変化の割合 */
    static double fov() {
        LocalPlayer p = Minecraft.getInstance().player;
        if (list == null || eyes || p == null) return 0;
        View v = view(p, cutTime());
        return v.fov * (leave < 0 ? 1 : 1 - Mth.clamp((clock - leave) / Math.max(1, list.out), 0, 1));
    }

    /** 上下に、墨で引いた帯。右下に抜け方 */
    private static void bars(GuiGraphics g, DeltaTracker t) {
        if (bars <= 0.01) return;
        int w = g.guiWidth(), h = g.guiHeight(), b = (int) Math.round(h * 0.105 * smooth(bars)), edge = Math.max(3, Math.round(h * 0.03F));
        g.pose().pushPose();
        g.pose().translate(0, 0, 400);
        com.mojang.blaze3d.systems.RenderSystem.enableBlend();
        g.fill(0, 0, w, b - edge, 0xFF0B090D);
        g.fill(0, h - b + edge, w, h, 0xFF0B090D);
        g.blit(BAR, 0, b - edge, w, edge, 0, 32, 1024, 32, 1024, 64);
        g.blit(BAR, 0, h - b, w, edge, 0, 0, 1024, 32, 1024, 64);
        com.mojang.blaze3d.systems.RenderSystem.disableBlend();
        if (cutting() && clock > 8) {
            var font = Minecraft.getInstance().font;
            Component c = Component.translatable("hud.ninkai.cut.skip", NinjaKeys.CANCEL.getTranslatedKeyMessage(), Minecraft.getInstance().options.keyShift.getTranslatedKeyMessage());
            g.drawString(font, c, w - font.width(c) - 8, h - b / 2 - 1, 0xB0E9DEC4, false);
        }
        g.pose().popPose();
    }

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
        skip();
        if (now != null) time = Math.max(time, now.length - now.out);
    }

    public static boolean playing() {
        return now != null || list != null && !eyes;
    }

    static float baseYaw() {
        return baseYaw;
    }

    static void advance(double dt) {
        run(dt);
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
        list = null;
        bars = 0;
    }
}
