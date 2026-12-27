package dev.kiso.ninkai.dev.yasha;

import com.mojang.logging.LogUtils;
import dev.kiso.ninkai.dev.clash.ClashDebug;
import dev.kiso.ninkai.entity.yasha.Yasha;
import dev.kiso.ninkai.entity.yasha.daishou.DaiShibai;
import dev.kiso.ninkai.entity.yasha.daishou.Hyoushi;
import dev.kiso.ninkai.entity.yasha.daishou.Tsurigane;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.List;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Options;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.common.NeoForge;

/** 大鐘坊を、人の指と同じ操作（鍵とマウスだけ）で遊ぶ自動操縦。{@code call dev.kiso.ninkai.dev.yasha.DaiDebug#play on|caught|deaf|off}。caught は伏せ鐘にわざと入る、deaf は何も避けず拍も外す */
public final class DaiDebug {
    private static String mode = "off";
    private static boolean ready, clash;
    private static float hp = -1, foeHp = -1;
    private static int move = -1, phase, jump;
    private static long last;

    private DaiDebug() {}

    public static void play(String[] a) {
        mode = a.length > 0 ? a[0] : "on";
        hp = foeHp = -1;
        if (mode.equals("off")) {
            loose(Minecraft.getInstance().options);
            clash(false);
        }
        if (ready) return;
        ready = true;
        NeoForge.EVENT_BUS.addListener(ClientTickEvent.Pre.class, e -> tick());
    }

    private static void loose(Options o) {
        for (KeyMapping k : new KeyMapping[] {o.keyUp, o.keyDown, o.keyLeft, o.keyRight, o.keyJump, o.keyShift}) k.setDown(false);
    }

    private static void clash(boolean on) {
        if (on != clash && Minecraft.getInstance().hasSingleplayerServer()) ClashDebug.auto(new String[] {on ? "on" : "off", "999"});
        clash = on;
    }

    private static Object get(Object of, String name) throws ReflectiveOperationException {
        if (of instanceof Class<?> c) {
            Field f = c.getDeclaredField(name);
            f.setAccessible(true);
            return f.get(null);
        }
        Method m = of.getClass().getDeclaredMethod(name);
        m.setAccessible(true);
        return m.invoke(of);
    }

    private static void tick() {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer p = mc.player;
        if (mode.equals("off") || p == null) return;
        Yasha y = null;
        for (var e : mc.level.entitiesForRendering()) if (e instanceof Yasha q) y = q;
        Options o = mc.options;
        if (y == null || !p.isAlive()) {
            loose(o);
            clash(false);
            return;
        }
        long now = mc.level.getGameTime();
        int per = Hyoushi.period(y);
        if (p.getHealth() != hp || y.getHealth() != foeHp || y.move() != move || y.phase() != phase) {
            LogUtils.getLogger().info("[DAI] t={} in={} scene={} phase={} move={}->{} me={} foe={} d={}", now, Hyoushi.in(now, per), y.scene(), y.phase(), move, y.move(), p.getHealth(), y.getHealth(), String.format("%.1f", p.distanceTo(y)));
            hp = p.getHealth();
            foeHp = y.getHealth();
            move = y.move();
            phase = y.phase();
        }
        loose(o);
        Tsurigane k = Tsurigane.of(y);
        if (y.scene() != Yasha.Scene.FIGHT || k == null) {
            clash(false);
            return;
        }
        boolean deaf = mode.equals("deaf"), in = k.victim() == p;
        boolean free = y.move() == 0 || y.move() == DaiShibai.HIRAKU;
        clash(free && !deaf);
        if (deaf) return;
        // 低い輪は跳ぶ、高い輪はしゃがむ
        boolean duck = y.move() == DaiShibai.FURU && !k.seated() && k.mode() == Tsurigane.FURU;
        try {
            Class<?> c = Class.forName("dev.kiso.ninkai.client.yasha.daishou.Ishidatami");
            int age = (int) get(c, "age");
            for (Object w : (List<?>) get(c, "WAVES")) {
                double r = (age - (int) get(w, "born")) * DaiShibai.HAYASA, d = p.position().subtract((Vec3) get(w, "at")).horizontalDistance(), eta = (d - r) / DaiShibai.HAYASA;
                if (r > (float) get(w, "reach")) continue;
                if ((boolean) get(w, "high")) duck |= eta > -3 && eta < 5;
                else if (eta > 0 && eta < 4 && p.onGround()) jump = 2;
            }
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
        o.keyShift.setDown(duck);
        o.keyJump.setDown(!duck && jump-- > 0);
        boolean bell = k.seated() || k.mode() == Tsurigane.KAKAE;
        if (free && Minecraft.getInstance().hasSingleplayerServer()) return;
        for (KeyMapping m : o.keyMappings) if (m.getName().equals("key.ninkai.guard")) m.setDown(y.move() == 0 && !duck);
        if (free) {
            // 専用サーバーでは、鍵だけで打ち合う。隙には打ち込み、それ以外は受けて待つ
            Vec3 at = y.position().subtract(p.position());
            double far = at.horizontalDistance();
            p.setYRot((float) (Mth.atan2(-at.x, at.z) * Mth.RAD_TO_DEG));
            p.setXRot(-6);
            o.keyUp.setDown(far > 2.4 && (y.move() != 0 || far > 4));
            if (y.move() != 0 && far < 3.4 && now - last > 8) {
                last = now;
                tap(o);
            }
            return;
        }
        Vec3 to = (bell ? k.position() : y.position()).subtract(p.position());
        double d = to.horizontalDistance();
        if (!in) {
            p.setYRot((float) (Mth.atan2(-to.x, to.z) * Mth.RAD_TO_DEG));
            p.setXRot(8);
        }
        if (y.move() == DaiShibai.SAIGO) {
            if (now == Hyoushi.next(y.moveAt(), Hyoushi.SAIGO, 84) + 24L * 7 - 3) tap(o);
            return;
        }
        if (in) {
            if (Hyoushi.in(now, per) == 0) tap(o);
            return;
        }
        // 落ちてくる所からは横へ
        int mode2 = k.mode();
        if (y.move() == DaiShibai.TOBU || mode2 == Tsurigane.TATAKI && !bell || y.move() == DaiShibai.FUSE && !bell && !mode.equals("caught")) {
            o.keyRight.setDown(true);
            return;
        }
        if (!bell) return;
        o.keyUp.setDown(d > 2.5 && !duck);
        o.keyDown.setDown(d < 1.7);
        int step = y.move() == DaiShibai.TSUKU || y.move() == DaiShibai.HYAKU ? per / 2 : per;
        if (d < 3.4 && Hyoushi.in(now + 3, step) == 0 && now - last > 12) {
            last = now;
            tap(o);
        }
    }

    private static void tap(Options o) {
        KeyMapping.click(o.keyAttack.getKey());
    }
}
