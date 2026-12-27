package dev.kiso.ninkai.dev.move;

import dev.kiso.ninkai.client.input.move.MoveEngine;
import dev.kiso.ninkai.client.input.move.WireEngine;
import dev.kiso.ninkai.ninja.MoveState;
import dev.kiso.ninkai.world.chikei.Land;
import dev.kiso.ninkai.world.chikei.LandSculpt;
import dev.kiso.ninkai.world.chikei.Meisho;
import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.common.NeoForge;
import org.slf4j.LoggerFactory;

/**
 * 鉤糸の試し飛び（開発時のみ）: 本物のキーを押して、道すじに沿って糸を渡って行く。人の手に近づけるため、
 * 視線はなめらかに追わせ、掛け所は選ばない（掛かるかどうかは鉤糸まかせ）。最後に、振りごとの速さと止まりを数えて書く。
 * <pre>
 * river 長さ [向き(度)] [log]   足元に一番近い谷の川筋をたどる
 * way x,z x,z … [log]          点をつないだ道
 * row 半径 [set]               近くの大杉の並木を渡る（set は並木の手前へ立つだけ）
 * climb                        前へ進みながら、手繰って高い所へ上がる（way/river の前に書く）
 * stop
 * </pre>
 */
public final class ItoStage {
    private static final List<Vec3> WAY = new ArrayList<>();
    private static boolean init, on, down, reel, climb, log;
    private static int wait, held, at, tick, air, blocked;
    private static double yaw, pitch, yawV;
    // 記録
    private static int shots, pegs, slow, ticks, touch, swingTicks, bumps, longestSlow, slowRun;
    private static double sum, top, least, outSum;
    private static int outs;

    private ItoStage() {}

    public static void climb(String[] a) {
        climb = true;
    }

    public static void river(String[] a) {
        LocalPlayer p = Minecraft.getInstance().player;
        Land land = LandSculpt.of(Minecraft.getInstance().getSingleplayerServer().overworld().getChunkSource().randomState());
        double x = p.getX(), z = p.getZ(), want = Math.toRadians(a.length > 1 && !a[1].equals("log") ? Double.parseDouble(a[1]) : p.getYRot());
        double px = -Math.sin(want), pz = Math.cos(want);
        WAY.clear();
        for (int i = 0; i < Integer.parseInt(a[0]) / 4; i++) {
            double gx = (g(land, x + 6, z) - g(land, x - 6, z)) / 12, gz = (g(land, x, z + 6) - g(land, x, z - 6)) / 12, l = Math.max(0.05, Math.hypot(gx, gz));
            double pull = Mth.clamp(g(land, x, z) / l, -4, 4), tx = -gz / l, tz = gx / l;
            if (tx * px + tz * pz < 0) {
                tx = -tx;
                tz = -tz;
            }
            x += tx * 4 - gx / l * pull;
            z += tz * 4 - gz / l * pull;
            px = tx;
            pz = tz;
            WAY.add(new Vec3(x, 0, z));
        }
        go(a);
    }

    private static double g(Land land, double x, double z) {
        return land.view(Mth.floor(x), Mth.floor(z)).g();
    }

    public static void way(String[] a) {
        WAY.clear();
        Vec3 last = Minecraft.getInstance().player.position();
        for (String s : a) {
            if (!s.contains(",")) continue;
            String[] q = s.split(",");
            Vec3 to = new Vec3(Double.parseDouble(q[0]), 0, Double.parseDouble(q[1]));
            int n = Math.max(1, (int) (Math.hypot(to.x - last.x, to.z - last.z) / 4));
            for (int i = 1; i <= n; i++) WAY.add(new Vec3(Mth.lerp(i / (double) n, last.x, to.x), 0, Mth.lerp(i / (double) n, last.z, to.z)));
            last = to;
        }
        go(a);
    }

    /** 近くの大杉を順につないだ道。幹から決めた幅だけ脇を通る（row 半径 幅。負なら反対側）。最初の1本の手前へ飛ばすだけなら row 半径 幅 set */
    public static void row(String[] a) {
        LocalPlayer p = Minecraft.getInstance().player;
        Land land = LandSculpt.of(Minecraft.getInstance().getSingleplayerServer().overworld().getChunkSource().randomState());
        List<Meisho.Sight> all = Meisho.trees(land, p.getBlockX(), p.getBlockZ(), Integer.parseInt(a[0]));
        WAY.clear();
        List<Vec3> line = new ArrayList<>();
        for (Meisho.Sight s0 : all) { // どの1本から始めると一番長くつながるか
            List<Meisho.Sight> left = new ArrayList<>(all);
            List<Vec3> l = new ArrayList<>();
            Meisho.Sight s = s0;
            while (s != null) {
                left.remove(s);
                l.add(new Vec3(s.x(), s.y(), s.z()));
                Meisho.Sight h = s;
                s = left.stream().filter(o -> Math.hypot(o.x() - h.x(), o.z() - h.z()) < 34).min(java.util.Comparator.comparingDouble(o -> Math.hypot(o.x() - h.x(), o.z() - h.z()))).orElse(null);
            }
            if (l.size() > line.size()) line = l;
        }
        for (Vec3 t : line) say("大杉 %.0f %.0f %.0f", t.x, t.y, t.z);
        say("近くの大杉 %d 本、つながる並木 %d 本", all.size(), line.size());
        if (line.size() < 2) return;
        double wide = a.length > 1 && a[1].matches("-?[0-9.]+") ? Double.parseDouble(a[1]) : 3;
        Vec3 first = line.get(0).subtract(line.get(1)).multiply(1, 0, 1).normalize(), last = line.get(line.size() - 1);
        Vec3 end = last.subtract(line.get(line.size() - 2)).multiply(1, 0, 1).normalize();
        if (a[a.length - 1].equals("set")) {
            Vec3 from = line.get(0).add(first.scale(22)).add(first.scale(-1).yRot(1.5708F).scale(wide));
            Minecraft.getInstance().player.connection.sendCommand(String.format(Locale.ROOT, "execute positioned %.1f 200 %.1f positioned over motion_blocking_no_leaves run tp @s ~ ~ ~ facing %.1f %.1f %.1f", from.x, from.z, line.get(0).x, from.y + 14, line.get(0).z));
            return;
        }
        line.add(0, p.position());
        line.add(last.add(end.scale(26)));
        for (int i = 1; i < line.size(); i++) {
            Vec3 b = line.get(i - 1), c = line.get(i), d = c.subtract(b).multiply(1, 0, 1), o = d.normalize().yRot(1.5708F).scale(wide);
            int n = Math.max(1, (int) (d.length() / 4));
            for (int k = 1; k <= n; k++) WAY.add(b.lerp(c, k / (double) n).add(o));
        }
        go(a);
    }

    private static void go(String[] a) {
        if (!init) {
            init = true;
            NeoForge.EVENT_BUS.addListener(ClientTickEvent.Pre.class, e -> tick());
        }
        log = a.length > 0 && a[a.length - 1].equals("log");
        LocalPlayer p = Minecraft.getInstance().player;
        yaw = p.getYRot();
        pitch = p.getXRot();
        yawV = 0;
        at = wait = held = tick = air = 0;
        shots = pegs = slow = ticks = touch = swingTicks = bumps = longestSlow = slowRun = outs = 0;
        sum = top = outSum = 0;
        least = 99;
        on = true;
        MoveDebug.ninja(new String[] {"on"});
        MoveDebug.k(new String[] {"ctrl", "down"});
        MoveDebug.k(new String[] {"w", "down"});
        MoveDebug.mark();
    }

    public static void stop(String[] a) {
        if (!on) return;
        on = climb = false;
        wire(false);
        reel(false);
        MoveDebug.k(new String[] {"w", "up"});
        MoveDebug.k(new String[] {"ctrl", "up"});
        say("まとめ %d tick, 糸 %d 本（うち空杭 %d）, 平均の速さ %.2f 最高 %.2f, 離した時の平均 %.2f, 遅い(<0.30) %d tick 最長 %d, 地面 %d tick, 着いた点 %d/%d", ticks, shots, pegs, sum / Math.max(1, ticks), top,
            outSum / Math.max(1, outs), slow, longestSlow, touch, at, WAY.size());
        MoveDebug.measure(new String[] {"ito"});
    }

    private static void say(String f, Object... a) {
        LoggerFactory.getLogger("ninkai_dev").info("[NKDEV] {}", String.format(Locale.ROOT, "ito " + f, a));
    }

    private static void wire(boolean d) {
        if (d == down) return;
        down = d;
        MoveDebug.k(new String[] {"c", d ? "down" : "up"});
    }

    private static void reel(boolean d) {
        if (d == reel) return;
        reel = d;
        MoveDebug.k(new String[] {"space", d ? "down" : "up"});
    }

    /** いま掛かっている糸 */
    private static String line() {
        try {
            Field f = WireEngine.class.getDeclaredField("LINES");
            f.setAccessible(true);
            for (Object o : (Object[]) f.get(null)) {
                if (!(boolean) of(o, "on")) continue;
                Vec3 h = (Vec3) of(o, "at");
                return String.format(Locale.ROOT, "%s(%.0f,%.0f,%.0f)長%.1f/%.1f", of(o, "kind"), h.x, h.y, h.z, of(o, "len"), of(o, "goal"));
            }
        } catch (ReflectiveOperationException e) {
            return e.toString();
        }
        return "";
    }

    private static Object of(Object o, String name) throws ReflectiveOperationException {
        Field f = o.getClass().getDeclaredField(name);
        f.setAccessible(true);
        return f.get(o);
    }

    private static double under(LocalPlayer p) {
        Vec3 q = p.position().add(0, 0.2, 0);
        BlockHitResult r = p.level().clip(new ClipContext(q, q.add(0, -80, 0), ClipContext.Block.COLLIDER, ClipContext.Fluid.ANY, p));
        return r.getType() == HitResult.Type.MISS ? 80 : q.y - r.getLocation().y - 0.2;
    }

    private static void tick() {
        LocalPlayer p = Minecraft.getInstance().player;
        if (!on || p == null) return;
        tick++;
        Vec3 v = MoveEngine.motion(), here = p.position();
        double speed = v.length(), height = under(p);
        // 道の上のいまの所と、その先
        while (at < WAY.size() - 1 && flat(WAY.get(at + 1), here) <= flat(WAY.get(at), here)) at++;
        Vec3 to = WAY.get(Math.min(WAY.size() - 1, at + 5 + (int) (v.horizontalDistance() * 3)));
        if (at >= WAY.size() - 2) {
            stop(null);
            return;
        }
        double want = Math.toDegrees(Math.atan2(-(to.x - here.x), to.z - here.z));
        double rise = p.level().getHeight(Heightmap.Types.MOTION_BLOCKING, Mth.floor(to.x), Mth.floor(to.z)) - here.y;
        double look = climb ? Mth.clamp(-Math.toDegrees(Math.atan2(rise + 4, Math.max(8, flat(to, here)))), -48, 6) : Mth.clamp(-6 - v.y * 14, -20, 14);
        yawV += (Mth.wrapDegrees(want - yaw) * 0.10 - yawV) * 0.25;
        yaw += yawV;
        pitch += (look - pitch) * 0.10;
        p.setYRot((float) yaw);
        p.setXRot((float) pitch);
        // 記録
        ticks++;
        sum += speed;
        top = Math.max(top, speed);
        if (p.onGround()) touch++;
        if (speed < 0.30) {
            slow++;
            longestSlow = Math.max(longestSlow, ++slowRun);
        } else slowRun = 0;
        if (wait > 0) wait--;
        air = p.onGround() ? 0 : air + 1;
        blocked = p.horizontalCollision && !down ? blocked + 1 : 0;
        if (!down) reel(p.onGround() && blocked > 3 || reel && !p.onGround() && blocked > 0); // 行き当たったら、人なら跳ぶ
        if (!down) {
            boolean ready = p.onGround() ? wait == 0 && v.horizontalDistance() > 0.33 || climb && wait == 0 : v.y < (height > 13 ? -0.45 : 0.12) && height < 34 || v.y < 0 && height < 8 || climb && v.y < 0.15;
            if (wait == 0 && ready) {
                wire(true);
                held = 0;
                shots++;
            }
        } else {
            held++;
            boolean swing = MoveEngine.state() == MoveState.SWING;
            if (held == 4) {
                String l = line();
                if (l.startsWith("PEG")) pegs++;
                say("掛 %d: %s 体(%.1f,%.1f,%.1f) 地上から%.1f 速さ%.2f", shots, l, here.x, here.y, here.z, height, speed);
            }
            reel(climb && swing && held > 3);
            if (swing && held > 7 && !climb && v.y > (height > 12 ? 0.30 : 0.55) || climb && held > 10 && !swing || held > (climb ? 70 : 45) || held > 8 && !WireEngine.any()) {
                say("離 %d: %d tick 速さ%.2f 上%+.2f 地上から%.1f", shots, held, speed, v.y, height);
                outs++;
                outSum += speed;
                wire(false);
                reel(false);
                wait = 5;
            }
        }
        if (log) say("%d %s (%.1f,%.1f,%.1f) 高%.1f v=%.2f vy=%+.2f 道%d%s %s", tick, MoveEngine.state(), here.x, here.y, here.z, height, speed, v.y, at, p.horizontalCollision ? " 当" : "", down ? line() : "");
    }

    private static double flat(Vec3 a, Vec3 b) {
        return Math.hypot(a.x - b.x, a.z - b.z);
    }
}
