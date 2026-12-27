package dev.kiso.ninkai.dev.clash;

import dev.kiso.ninkai.combat.Guard;
import dev.kiso.ninkai.combat.clash.Beat;
import dev.kiso.ninkai.combat.clash.ExchangeBrain;
import dev.kiso.ninkai.combat.clash.KimePair;
import dev.kiso.ninkai.combat.clash.Kimete;
import dev.kiso.ninkai.combat.clash.Midare;
import dev.kiso.ninkai.combat.clash.Mokujin;
import dev.kiso.ninkai.combat.clash.Pattern;
import dev.kiso.ninkai.combat.clash.Rank;
import dev.kiso.ninkai.combat.clash.Tsuba;
import dev.kiso.ninkai.combat.melee.Melee;
import dev.kiso.ninkai.combat.melee.MeleeDir;
import java.util.Comparator;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/** 弾き合いの撮影用の自動操縦。{@code call dev.kiso.ninkai.dev.clash.ClashDebug#auto on|deflect|attack|kiri|off [打つ回数の上限] [保つ間合い] [競り合いで拍を外す tick]}。kiri は相手の一打に合わせて同時に打つ */
public final class ClashDebug {
    private static boolean deflect, attack, cross, face, ready;
    /** 競り合いで拍を外す tick 数 */
    private static int off;
    private static int raised = -1, rest, blows, limit = 99, string, wait;
    private static float gap = 2.6F;
    /** 払いは跳び、掴みは瞬身でかわす。クライアント側で押す */
    private static volatile String press;
    private static int held;

    private ClashDebug() {}

    public static void auto(String[] a) {
        String m = a.length > 0 ? a[0] : "on";
        deflect = m.equals("on") || m.equals("deflect");
        attack = m.equals("on") || m.equals("attack");
        cross = m.equals("kiri");
        off = cross && a.length > 3 ? Integer.parseInt(a[3]) : 0;
        face = !m.equals("off");
        limit = a.length > 1 ? Integer.parseInt(a[1]) : 99;
        blows = string = wait = 0;
        gap = a.length > 2 ? Float.parseFloat(a[2]) : 2.6F;
        rest = 4;
        if (ready) return;
        ready = true;
        NeoForge.EVENT_BUS.addListener(ServerTickEvent.Pre.class, e -> tick(e.getServer().getPlayerList().getPlayers()));
        NeoForge.EVENT_BUS.addListener(ClientTickEvent.Post.class, e -> look());
    }

    private static String then;
    private static int delay, broke;

    /** 相手が崩れたら、決まった一組の決め手へ入る（映像の通し撮り用）。 一組の名|off [崩れてからの tick] */
    public static void kime(String[] a) {
        then = a[0].equals("off") ? null : a[0];
        delay = a.length > 1 ? Integer.parseInt(a[1]) : 10;
        broke = 0;
    }

    /** 木人の手ごわさ 0..2 */
    public static void grade(String[] a) {
        run(p -> {
            for (LivingEntity l : p.serverLevel().getEntitiesOfClass(Mokujin.class, p.getBoundingBox().inflate(16))) {
                var t = new net.minecraft.nbt.CompoundTag();
                l.addAdditionalSaveData(t);
                t.putByte("Grade", Byte.parseByte(a[0]));
                l.readAdditionalSaveData(t);
            }
        });
    }

    /** いちばん近い相手に、決まった型で打たせる */
    public static void pattern(String[] a) {
        run(p -> {
            LivingEntity foe = foe(p);
            ExchangeBrain b = foe == null ? null : ExchangeBrain.get(foe);
            if (b == null) return;
            Midare.clear(p);
            Midare.clear(foe);
            for (Pattern q : Rank.JOUNIN.patterns()) if (q.name().equals(a[0])) b.begin(q, 0);
            for (Pattern q : Rank.GENIN.patterns()) if (q.name().equals(a[0])) b.begin(q, 0);
        });
    }

    /** 乱れを足す。 me|foe 量 */
    public static void midare(String[] a) {
        run(p -> {
            LivingEntity who = a[0].equals("me") ? p : foe(p);
            if (who != null) Midare.add(who, Float.parseFloat(a[1]), a[0].equals("me") ? foe(p) : p);
        });
    }

    /** いちばん近い相手へ、決まった一組の決め手を入れる。 一組の名 [攻め手との間合い] [behind|air] */
    public static void kimete(String[] a) {
        run(p -> {
            LivingEntity foe = foe(p);
            KimePair pair = KimePair.get(a[0]);
            if (foe == null || pair == null) return;
            Kimete.start(p.serverLevel(), p, foe, pair);
        });
    }

    /** 人どうしの判定の確かめ: 見えない二人目を前に立たせ、同時に打たせる。 [打つ回数] [相手が遅れる tick] */
    public static void pvp(String[] a) {
        int n = a.length > 0 ? Integer.parseInt(a[0]) : 3, late = a.length > 1 ? Integer.parseInt(a[1]) : 0;
        run(p -> {
            var other = net.neoforged.neoforge.common.util.FakePlayerFactory.get(p.serverLevel(), new com.mojang.authlib.GameProfile(java.util.UUID.nameUUIDFromBytes("aite".getBytes()), "aite"));
            var l = p.getLookAngle();
            other.moveTo(p.getX() + l.x * 2.2, p.getY(), p.getZ() + l.z * 2.2, p.getYRot() + 180, 0);
            other.setHealth(20);
            p.serverLevel().addFreshEntity(other);
            dev.kiso.ninkai.ninja.NinjaStatus.of(other).ninjaMode = true;
            var log = com.mojang.logging.LogUtils.getLogger();
            dev.kiso.ninkai.combat.Later.repeat(p.serverLevel(), 0, i -> {
                int at = i % 22;
                int t = Tsuba.clock(p);
                if (t >= 0) {
                    for (int beat : Tsuba.BEATS) {
                        if (t == beat) Melee.press(p, false, MeleeDir.STAND);
                        if (t == beat + 3) Melee.press(other, false, MeleeDir.STAND);
                    }
                } else if (i / 22 < n) {
                    if (at == 0) {
                        var d = Vec3.directionFromRotation(0, p.getYRot());
                        other.moveTo(p.getX() + d.x * 2.2, p.getY(), p.getZ() + d.z * 2.2, p.getYRot() + 180, 0);
                    }
                    if (at == 0) Melee.press(p, false, MeleeDir.STAND);
                    if (at == late) Melee.press(other, false, MeleeDir.STAND);
                    if (at > late && at < 14) {
                        Tsuba.press(p);
                        Tsuba.press(other);
                    }
                }
                if (i % 4 == 0) log.info("[pvp] {} lock={} hp={}/{} midare={}/{} dist={}", i, t, p.getHealth(), other.getHealth(), (int) (Midare.ratio(p) * 100), (int) (Midare.ratio(other) * 100), p.distanceTo(other));
                if (i < n * 22 + 60) return true;
                other.discard();
                return false;
            });
        });
    }

    /** 今の体力・乱れ・位置を記録へ書く（数の確かめ用） */
    public static void see(String[] a) {
        run(p -> {
            LivingEntity foe = foe(p);
            ExchangeBrain b = foe == null ? null : ExchangeBrain.get(foe);
            com.mojang.logging.LogUtils.getLogger().info("[hajiki] {} hp={} midare={} broken={} | foe={} hp={} midare={} broken={} phase={} dist={}", a.length > 0 ? a[0] : "", p.getHealth(), Midare.ratio(p) * 100, Midare.broken(p),
                foe == null ? "-" : foe.getType().toShortString(), foe == null ? 0 : foe.getHealth(), foe == null ? 0 : Midare.ratio(foe) * 100, foe != null && Midare.broken(foe), b == null ? "-" : b.phase(), foe == null ? 0 : p.distanceTo(foe));
        });
    }

    private static void run(java.util.function.Consumer<ServerPlayer> f) {
        var s = Minecraft.getInstance().getSingleplayerServer();
        s.execute(() -> f.accept(s.getPlayerList().getPlayers().get(0)));
    }

    private static LivingEntity foe(Player p) {
        return p.level().getEntitiesOfClass(LivingEntity.class, p.getBoundingBox().inflate(9), e -> e != p && e.isAlive() && !(e instanceof dev.kiso.ninkai.entity.yasha.daishou.Tsurigane)).stream().min(Comparator.comparingDouble(e -> e.distanceToSqr(p))).orElse(null);
    }

    private static void tick(java.util.List<ServerPlayer> all) {
        if (all.isEmpty() || !face) return;
        ServerPlayer p = all.get(0);
        LivingEntity foe = foe(p);
        if (foe == null) return;
        if (then != null && Midare.broken(foe) && !Tsuba.locked(p)) {
            if (++broke < delay) return;
            KimePair pair = KimePair.get(then);
            then = null;
            face = false;
            Guard.set(p, false);
            raised = -1;
            if (pair != null) Kimete.start(p.serverLevel(), p, foe, pair);
            return;
        }
        ExchangeBrain b = ExchangeBrain.get(foe);
        int hit = b == null ? -1 : b.hitIn();
        if (cross) {
            int t = Tsuba.clock(p);
            if (t >= 0) {
                for (int beat : Tsuba.BEATS) if (t == beat + off) Melee.press(p, false, MeleeDir.STAND);
            } else if (hit >= 0 && hit <= 4 && !Melee.busy(p) && blows < limit) {
                Melee.press(p, false, MeleeDir.STAND);
                blows++;
            } else if (hit < 0 || hit > 6) Tsuba.press(p);
            return;
        }
        if (raised >= 0 && ++raised > 3 && hit < 0) {
            Guard.set(p, false);
            raised = -1;
            rest = 3;
        }
        Beat.Kind kind = Midare.warning(foe);
        if (deflect && hit >= 0 && (kind == Beat.Kind.SWEEP || kind == Beat.Kind.GRAB)) {
            if (hit == 4) press = kind == Beat.Kind.SWEEP ? "key.jump" : "key.ninkai.dash";
            return;
        }
        if (deflect && hit >= 0 && hit <= 2) {
            // 人の指のように、一打ごとに押し直す
            if (raised < 0 || raised > 2) {
                Melee.cancel(p);
                Guard.set(p, false);
                Midare.of(p).calm();
                Guard.set(p, true);
                raised = 0;
            }
            return;
        }
        boolean mine = b == null || b.phase() != ExchangeBrain.Phase.ATTACK;
        // 三つ打ったら相手の番を待つ。崩れたら打ち込む
        if (!mine) string = wait = 0;
        if (string >= 3 && !Midare.broken(foe) && ++wait < 34) return;
        if (string >= 3) string = wait = 0;
        if (attack && mine && p.distanceTo(foe) < 3.6F && blows < limit && raised < 0 && --rest <= 0 && !Melee.busy(p)) {
            Melee.press(p, false, MeleeDir.STAND);
            blows++;
            string++;
            rest = 1;
        }
    }

    private static void look() {
        LocalPlayer p = Minecraft.getInstance().player;
        if (held > 0 && --held == 0) for (var k : Minecraft.getInstance().options.keyMappings) if (k.getName().equals("key.jump")) k.setDown(false);
        String want = press;
        if (want != null) {
            press = null;
            held = 3;
            for (var k : Minecraft.getInstance().options.keyMappings) {
                if (!k.getName().equals(want)) continue;
                if (want.equals("key.jump")) k.setDown(true);
                else net.minecraft.client.KeyMapping.click(k.getKey());
            }
        }
        if (!face || p == null) return;
        LivingEntity foe = foe(p);
        Minecraft.getInstance().options.keyUp.setDown(foe != null && p.distanceTo(foe) > gap + 0.5F);
        if (foe == null) return;
        double dx = foe.getX() - p.getX(), dz = foe.getZ() - p.getZ();
        p.setYRot(Mth.approachDegrees(p.getYRot(), (float) (Mth.atan2(-dx, dz) * Mth.RAD_TO_DEG), 14F));
    }
}
