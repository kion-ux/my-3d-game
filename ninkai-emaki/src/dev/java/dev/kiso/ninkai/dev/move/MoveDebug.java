package dev.kiso.ninkai.dev.move;

import dev.kiso.ninkai.client.camera.CameraCinematic;
import dev.kiso.ninkai.client.camera.CameraKick;
import dev.kiso.ninkai.client.camera.CameraShake;
import dev.kiso.ninkai.client.camera.LockOn;
import dev.kiso.ninkai.client.camera.ShoulderCamera;
import dev.kiso.ninkai.client.input.InputController;
import dev.kiso.ninkai.client.input.JutsuSelection;
import dev.kiso.ninkai.client.input.ManualWeave;
import dev.kiso.ninkai.client.input.move.MoveEngine;
import dev.kiso.ninkai.jutsu.CastState;
import dev.kiso.ninkai.jutsu.Jutsu;
import dev.kiso.ninkai.mobility.Mobility;
import dev.kiso.ninkai.ninja.Aim;
import dev.kiso.ninkai.ninja.NinjaData;
import dev.kiso.ninkai.ninja.NinjaStatus;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.MouseHandler;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.common.NeoForge;
import org.lwjgl.glfw.GLFW;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** 移動・入力・カメラの検証用（開発時のみ）。台本から {@code call dev.kiso.ninkai.dev.move.MoveDebug#k w down} のように呼ぶ。 */
public final class MoveDebug {
    private record Later(int at, Runnable run) {}

    private static final Map<String, Integer> NAMES = Map.ofEntries(Map.entry("space", GLFW.GLFW_KEY_SPACE), Map.entry("shift", GLFW.GLFW_KEY_LEFT_SHIFT),
        Map.entry("ctrl", GLFW.GLFW_KEY_LEFT_CONTROL), Map.entry("alt", GLFW.GLFW_KEY_LEFT_ALT), Map.entry("tab", GLFW.GLFW_KEY_TAB),
        Map.entry("esc", GLFW.GLFW_KEY_ESCAPE), Map.entry("f5", GLFW.GLFW_KEY_F5), Map.entry("enter", GLFW.GLFW_KEY_ENTER));
    private static final List<Later> LATER = new ArrayList<>();
    private static boolean init, trace;
    private static int tick;
    private static Vec3 last = Vec3.ZERO, mark = Vec3.ZERO;
    private static double top, fastest;
    private static int markTick;

    private static final Logger LOG = LoggerFactory.getLogger("ninkai_dev");

    private MoveDebug() {}

    private static void log(String text) {
        LOG.info("[NKDEV] {}", text);
    }

    private static void init() {
        if (init) return;
        init = true;
        NeoForge.EVENT_BUS.addListener(ClientTickEvent.Pre.class, e -> {
            tick++;
            for (Iterator<Later> it = LATER.iterator(); it.hasNext();) {
                Later l = it.next();
                if (l.at <= tick) {
                    it.remove();
                    l.run.run();
                    break;
                }
            }
        });
        NeoForge.EVENT_BUS.addListener(ClientTickEvent.Post.class, e -> {
            LocalPlayer p = Minecraft.getInstance().player;
            if (p == null) return;
            Vec3 d = p.position().subtract(last);
            last = p.position();
            top = Math.max(top, p.getY());
            fastest = Math.max(fastest, d.horizontalDistance());
            if (trace) {
                log(String.format(Locale.ROOT, "tr %d %s y=%.3f h=%.3f dy=%+.3f x=%.2f z=%.2f g=%s j=%d%s", tick - markTick, MoveEngine.state(), p.getY(),
                    d.horizontalDistance(), d.y, p.getX(), p.getZ(), p.onGround() ? 1 : 0, MoveEngine.airJumpsLeft(p), MoveEngine.wall() == null ? "" : " w=" + MoveEngine.wall()));
            }
        });
    }

    /** 本物と同じ経路のキーイベント: k 名前 down|up|tap [tick]|repeat */
    public static void k(String[] a) {
        init();
        int code = NAMES.containsKey(a[0]) ? NAMES.get(a[0]) : GLFW.GLFW_KEY_A + a[0].charAt(0) - 'a';
        if (Character.isDigit(a[0].charAt(0))) code = GLFW.GLFW_KEY_0 + a[0].charAt(0) - '0';
        int c = code;
        switch (a[1]) {
            case "down" -> send(c, GLFW.GLFW_PRESS);
            case "up" -> send(c, GLFW.GLFW_RELEASE);
            case "repeat" -> send(c, GLFW.GLFW_REPEAT);
            default -> {
                send(c, GLFW.GLFW_PRESS);
                LATER.add(new Later(tick + (a.length > 2 ? Integer.parseInt(a[2]) : 1), () -> send(c, GLFW.GLFW_RELEASE)));
            }
        }
    }

    private static void send(int code, int action) {
        Minecraft mc = Minecraft.getInstance();
        mc.keyboardHandler.keyPress(mc.getWindow().getWindow(), code, GLFW.glfwGetKeyScancode(code), action, 0);
    }

    /** マウス: m 0|1|2 down|up|tap [tick] / m scroll 量 / m turn dx dy */
    public static void m(String[] a) throws ReflectiveOperationException {
        init();
        Minecraft mc = Minecraft.getInstance();
        if (a[0].equals("turn")) {
            mc.player.turn(Double.parseDouble(a[1]), Double.parseDouble(a[2]));
            return;
        }
        if (a[0].equals("scroll")) {
            Method s = MouseHandler.class.getDeclaredMethod("onScroll", long.class, double.class, double.class);
            s.setAccessible(true);
            s.invoke(mc.mouseHandler, mc.getWindow().getWindow(), 0.0, Double.parseDouble(a[1]));
            return;
        }
        int b = Integer.parseInt(a[0]);
        if (!a[1].equals("up")) button(b, GLFW.GLFW_PRESS);
        if (a[1].equals("up")) button(b, GLFW.GLFW_RELEASE);
        if (a[1].equals("tap")) LATER.add(new Later(tick + (a.length > 2 ? Integer.parseInt(a[2]) : 1), () -> button(b, GLFW.GLFW_RELEASE)));
    }

    private static void button(int b, int action) {
        try {
            Minecraft mc = Minecraft.getInstance();
            Method s = MouseHandler.class.getDeclaredMethod("onPress", long.class, int.class, int.class, int.class);
            s.setAccessible(true);
            s.invoke(mc.mouseHandler, mc.getWindow().getWindow(), b, action, 0);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }

    public static void ninja(String[] a) {
        init();
        InputController.setNinjaMode(a[0].equals("on"));
    }

    public static void trace(String[] a) {
        init();
        trace = a[0].equals("on");
        mark();
    }

    /** ここから測る */
    public static void mark() {
        init();
        LocalPlayer p = Minecraft.getInstance().player;
        mark = p.position();
        markTick = tick;
        top = p.getY();
        fastest = 0;
    }

    /** mark からの移動量・最高点・最高速 */
    public static void measure(String[] a) {
        LocalPlayer p = Minecraft.getInstance().player;
        Vec3 d = p.position().subtract(mark);
        ServerPlayer s = server();
        log(String.format(Locale.ROOT, "[%s] 水平=%.2f 上下=%+.2f 最高=+%.2f 最高速=%.3f tick=%d 状態=%s/%s 地上=%s 体力=%.1f スタミナ=%.0f チャクラ=%.0f ずれ=%.3f", String.join(" ", a),
            d.horizontalDistance(), d.y, top - mark.y, fastest, tick - markTick, MoveEngine.state(), s == null ? "?" : NinjaStatus.of(s).move, p.onGround(), p.getHealth(),
            NinjaData.of(p).stamina, NinjaData.of(p).chakra, s == null ? -1 : s.position().distanceTo(p.position())));
    }

    /** 入力まわりの状態を1行で */
    public static void state(String[] a) {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer p = mc.player;
        CastState c = CastState.of(p);
        ServerPlayer s = server();
        Jutsu sel = JutsuSelection.selected();
        log(String.format("[%s] 忍=%s/%s 画面=%s 枠=%d 主手=%s 副手=%s 選択=%s 詠唱=%s %s 結印=%s %s 視点=%s 肩越し=%s 固定=%s 押下 W%s E%s 屈%s", String.join(" ", a),
            NinjaStatus.of(p).ninjaMode, s != null && NinjaStatus.of(s).ninjaMode, mc.screen == null ? "-" : mc.screen.getClass().getSimpleName(), p.getInventory().selected,
            p.getMainHandItem(), p.getOffhandItem(), sel == null ? "-" : sel.id().getPath(), c.phase, c.jutsu == null ? "-" : c.jutsu.id().getPath(),
            ManualWeave.active(), ManualWeave.entered(), mc.options.getCameraType(), ShoulderCamera.active(), LockOn.target() == null ? "-" : LockOn.target().getName().getString(),
            mc.options.keyUp.isDown(), mc.options.keyInventory.isDown(), p.isShiftKeyDown()));
    }

    /** 照準の点を、本人の画面とサーバーの両方で出す */
    public static void aim(String[] a) {
        LocalPlayer p = Minecraft.getInstance().player;
        ServerPlayer s = server();
        Entity e = Aim.entity(s, 32, 0.2, x -> x instanceof LivingEntity);
        Entity k = s.level().getEntity(Aim.lockedTarget(s));
        log(String.format(Locale.ROOT, "[%s] 照準 画面=%s サーバー=%s 原点ずれ=%.3f 相手=%s 固定=%s", String.join(" ", a), f(Aim.point(p, 40)), f(Aim.point(s, 40)),
            Aim.origin(p).distanceTo(Aim.origin(s)), e == null ? "-" : e.getName().getString(), k == null ? "-" : k.getName().getString()));
    }

    private static String f(Vec3 v) {
        return String.format(Locale.ROOT, "(%.2f, %.2f, %.2f)", v.x, v.y, v.z);
    }

    public static void shoulder() {
        ShoulderCamera.cycle();
    }

    public static void cine(String[] a) {
        CameraCinematic.play(a[0]);
    }

    public static void shake(String[] a) {
        CameraShake.add(Float.parseFloat(a[0]));
    }

    public static void kick(String[] a) {
        CameraKick.add(Float.parseFloat(a[0]), Float.parseFloat(a[1]), Float.parseFloat(a[2]));
    }

    /** サーバーAPIの確認: launch x y z / rush x y z tick / glide on|off / blink dx dy dz / root tick */
    public static void api(String[] a) {
        Minecraft.getInstance().getSingleplayerServer().execute(() -> {
            ServerPlayer s = server();
            switch (a[0]) {
                case "launch" -> Mobility.launch(s, v(a), 40);
                case "rush" -> Mobility.rush(s, v(a), Integer.parseInt(a[4]), 0.5F);
                case "glide" -> Mobility.glide(s, a[1].equals("on"));
                case "blink" -> Mobility.blink(s, s.position().add(v(a)), s.getYRot(), s.getXRot(), 6);
                case "root" -> Mobility.root(s, Integer.parseInt(a[1]));
                default -> throw new IllegalArgumentException(a[0]);
            }
        });
    }

    private static Vec3 v(String[] a) {
        return new Vec3(Double.parseDouble(a[1]), Double.parseDouble(a[2]), Double.parseDouble(a[3]));
    }

    private static ServerPlayer server() {
        Minecraft mc = Minecraft.getInstance();
        return mc.getSingleplayerServer() == null || mc.player == null ? null : mc.getSingleplayerServer().getPlayerList().getPlayer(mc.player.getUUID());
    }
}
