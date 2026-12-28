package dev.kiso.ninkai.dev.yasha;

import com.mojang.logging.LogUtils;
import dev.kiso.ninkai.dev.DevCamera;
import dev.kiso.ninkai.dev.clash.ClashDebug;
import dev.kiso.ninkai.entity.yasha.Yasha;
import dev.kiso.ninkai.entity.yasha.daishou.DaiShibai;
import dev.kiso.ninkai.entity.yasha.daishou.Hyoushi;
import dev.kiso.ninkai.entity.yasha.daishou.Jidaiko;
import dev.kiso.ninkai.entity.yasha.daishou.Nanae;
import dev.kiso.ninkai.entity.yasha.daishou.Tsurigane;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.List;
import net.minecraft.client.CameraType;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Options;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.common.NeoForge;

/** 大鐘坊を、人の指と同じ操作（鍵とマウスだけ）で遊ぶ自動操縦。{@code call dev.kiso.ninkai.dev.yasha.DaiDebug#play on|caught|deaf|off}。yoke は初めの輪を見送ってから返す、caught は伏せ鐘にわざと入る、deaf は何も避けず拍も外す、koma は独楽を打ち返す、nomase は木霊呑みに刃を呑ませる、noru は地太鼓に乗って斬る、narasu は七つの鐘を拍で鳴らして回る */
public final class DaiDebug {
    private static String mode = "off";
    private static boolean ready, clash, film;
    private static float hp = -1, foeHp = -1;
    private static int move = -1, phase, jump, rung;
    private static long last;
    private static Vec3 nanae;

    private DaiDebug() {}

    public static void play(String[] a) {
        mode = a.length > 0 ? a[0] : "on";
        hp = foeHp = -1;
        film = false;
        if (mode.equals("off")) {
            loose(Minecraft.getInstance().options);
            clash(false);
        }
        if (ready) return;
        ready = true;
        NeoForge.EVENT_BUS.addListener(ClientTickEvent.Pre.class, e -> tick());
    }

    /** 最後の一打を撮る。太鼓が一つ鳴るたびに絵が替わり、消えてからは手元、目、そして自分の目 */
    public static void kazoe(String[] a) {
        play(new String[] {"on"});
        film = true;
    }

    private static void film(Yasha y, LocalPlayer p, long d) {
        Vec3 a = p.position(), b = y.position(), f = b.subtract(a).multiply(1, 0, 1).normalize(), s = new Vec3(-f.z, 0, f.x), mid = a.lerp(b, 0.5);
        Minecraft mc = Minecraft.getInstance();
        switch ((int) d) {
            case -168 -> cut(at(b, f, s, -2.6, 0.5, 0.9), b.add(0, 4.4, 0), at(b, f, s, -2.2, 0.35, 0.5), b.add(0, 4.7, 0), 24);
            case -144 -> cut(at(b, f, s, -2.5, 1.7, 0.7), b.add(0, 1.95, 0), at(b, f, s, -1.8, 1.8, 0.5), b.add(0, 2.05, 0), 24);
            case -120 -> cut(at(a, f, s, -2.3, 1.75, -0.95), b.add(0, 2.3, 0), at(a, f, s, -1.7, 1.7, -0.80), b.add(0, 2.5, 0), 24);
            case -96 -> cut(at(mid, f, s, 0, 7.5, 9), mid.add(0, 1.2, 0), at(mid, f, s, 0, 6.6, 10), mid.add(0, 1.4, 0), 26);
            case -70 -> cut(at(a, f, s, 1.25, 0.95, 0.75), a.add(0, 1.0, 0), at(a, f, s, 1.05, 1.0, 0.60), a.add(0, 1.05, 0), 24);
            case -46 -> cut(at(b, f, s, -1.9, 1.75, -0.35), b.add(0, 1.95, 0), at(b, f, s, -1.45, 1.8, -0.2), b.add(0, 2.02, 0), 18);
            case -28 -> {
                DevCamera.off();
                mc.options.setCameraType(CameraType.FIRST_PERSON);
            }
            case -2 -> {
                mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
                cut(at(mid, f, s, -0.4, 1.5, 8.6), mid.add(0, 1.9, 0), at(mid, f, s, -0.2, 1.7, 8.0), mid.add(0, 1.7, 0), 40);
            }
            case 14 -> DevCamera.off();
            default -> {}
        }
    }

    private static Vec3 at(Vec3 o, Vec3 f, Vec3 s, double ahead, double up, double side) {
        return o.add(f.scale(ahead)).add(s.scale(side)).add(0, up, 0);
    }

    private static void cut(Vec3 from, Vec3 look, Vec3 to, Vec3 then, int ticks) {
        DevCamera.lookAt(from, look, 0);
        DevCamera.lookAt(to, then, ticks);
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
            long hit = Hyoushi.next(y.moveAt(), Hyoushi.SAIGO, 84) + 24L * 7;
            if (film) film(y, p, now - hit);
            if (now == hit - 3) tap(o);
            return;
        }
        if (in) {
            if (Hyoushi.in(now, per) == 0) tap(o);
            return;
        }
        if (k.mode() == Tsurigane.KOMA) {
            // 独楽: 来る鐘を間合いの寸前で打つ（koma）か、線から横へ外れる
            boolean run = k.hashiru();
            if (mode.equals("koma")) {
                if (run && d < 3.9 && now - last > 8) {
                    last = now;
                    tap(o);
                }
            } else o.keyRight.setDown(run || Hyoushi.in(now, per) > per / 2 - 7);
            return;
        }
        if (y.move() == DaiShibai.KODAMA) {
            // 木霊呑み: nomase は二拍のあいだ斬って呑ませる。吐かれたら横へ歩き続ける
            boolean sui = now < y.moveAt() + Math.round(y.moveArg()) + 2L * per;
            if (sui && mode.equals("nomase") && y.moveAge() > 50) {
                o.keyUp.setDown(to.horizontalDistance() > 3.4);
                o.keyDown.setDown(to.horizontalDistance() < 3.0);
                if (now - last > 11 && to.horizontalDistance() < 4.2) {
                    last = now;
                    tap(o);
                }
            } else if (y.moveAge() > 50) o.keyRight.setDown(true);
            return;
        }
        if (y.move() == DaiShibai.JIDAI) {
            // 地太鼓: 打たれる寸前に跳んで乗り、影からは退く。noru は舞い上がった先で斬る
            int h = per / 2;
            long t = now - Jidaiko.first(y);
            for (int i : Jidaiko.fu(y)) if (t >= (long) i * h - 5 && t <= (long) i * h - 2) o.keyJump.setDown(true);
            Vec3 to2 = y.position().subtract(p.position());
            if (mode.equals("noru") && t > 4) {
                p.setXRot((float) -(Mth.atan2(to2.y + 0.6, Math.max(0.3, to2.horizontalDistance())) * Mth.RAD_TO_DEG));
                o.keyUp.setDown(to2.horizontalDistance() > 2.2);
                if (y.getY() - k.level().getMinBuildHeight() > 0 && p.distanceTo(y) < 3.6 && !p.onGround() && now - last > 8) {
                    last = now;
                    tap(o);
                }
            } else o.keyRight.setDown(t > -20);
            return;
        }
        if (y.move() == DaiShibai.NANAE) {
            // 七重塔: narasu は落ちた鐘へ走って拍で打つ。それ以外は、塔の影から横へ
            Vec3 home = y.home(), f = nanae == null ? nanae = p.position().subtract(home).multiply(1, 0, 1).normalize() : nanae;
            long t = now - Hyoushi.next(y.moveAt(), per, Nanae.MIE + 8);
            int h = per / 2, i = 0;
            while (i < 7 && t >= (long) Nanae.OCHI[i] * h) i++;
            if (mode.equals("narasu") && i > 0 && rung < i) {
                Vec3 to3 = Nanae.at(home, f, rung).subtract(p.position()).multiply(1, 0, 1);
                p.setYRot((float) (Mth.atan2(-to3.x, to3.z) * Mth.RAD_TO_DEG));
                p.setXRot(2);
                o.keyUp.setDown(to3.length() > 2.4);
                o.keySprint.setDown(to3.length() > 3);
                if (to3.length() < 3 && Hyoushi.in(now + 1, h) == 0 && now - last > 8) {
                    last = now;
                    tap(o);
                    rung++;
                }
            } else o.keyRight.setDown(y.moveAge() > Nanae.MIE);
            return;
        }
        nanae = null;
        rung = 0;
        // 落ちてくる所からは横へ
        int mode2 = k.mode();
        if (y.move() == DaiShibai.TOBU || mode2 == Tsurigane.TATAKI && !bell || y.move() == DaiShibai.FUSE && !bell && !mode.equals("caught")) {
            o.keyRight.setDown(true);
            return;
        }
        if (!bell) return;
        o.keyUp.setDown(d > (mode.equals("yoke") ? 3.2 : 2.5) && !duck);
        o.keyDown.setDown(d < 1.7);
        boolean ring = y.move() == DaiShibai.TSUKU || y.move() == DaiShibai.HYAKU;
        if (d < (mode.equals("yoke") ? 5.4 : 3.4) && (ring ? tsuku(y, now + 3, per / 2) : Hyoushi.in(now + 3, per) == 0) && now - last > 12) {
            last = now;
            tap(o);
        }
    }

    /** その時に、本当に鐘が撞かれるか。一人の世界では台本を覗き、サーバーでは拍だけを頼る。yoke は初めの六つ（半拍で数える）を見送る */
    private static boolean tsuku(Yasha y, long at, int half) {
        var s = Minecraft.getInstance().getSingleplayerServer();
        if (s == null) return Hyoushi.in(at, half) == 0;
        if (!(s.getLevel(y.level().dimension()).getEntity(y.getId()) instanceof Yasha q) || !(q.shibai() instanceof DaiShibai d)) return false;
        try {
            Field f = DaiShibai.class.getDeclaredField("fu"), g = DaiShibai.class.getDeclaredField("first");
            f.setAccessible(true);
            g.setAccessible(true);
            String fu = (String) f.get(d);
            long t = at - ((Number) g.get(d)).longValue();
            int i = (int) (t / half);
            return t >= 0 && t % half == 0 && i < fu.length() && fu.charAt(i) != '.' && (i >= 6 || !mode.equals("yoke"));
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }

    private static void tap(Options o) {
        KeyMapping.click(o.keyAttack.getKey());
    }
}
