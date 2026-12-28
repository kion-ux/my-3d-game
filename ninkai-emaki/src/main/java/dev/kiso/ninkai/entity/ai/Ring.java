package dev.kiso.ninkai.entity.ai;

import dev.kiso.ninkai.combat.WorldLeftovers;
import dev.kiso.ninkai.combat.clash.ExchangeBrain;
import dev.kiso.ninkai.entity.NpcConfig;
import dev.kiso.ninkai.entity.Shinobi;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
import javax.annotation.Nullable;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.LivingEntity;

/**
 * 一人の相手を囲む輪。斬り込む番・投げる番・術の番を配り、いちどきに襲いかからせない。
 * 打つのはいつも一人ずつなので、囲まれても一つずつ弾ける。
 */
public final class Ring {
    private static final Map<LivingEntity, Ring> ALL = WorldLeftovers.track(new WeakHashMap<>());

    private static final class Seat {
        final Shinobi who;
        long seen;
        boolean press;
        long pressSince, restUntil;

        Seat(Shinobi who) {
            this.who = who;
        }
    }

    private final LivingEntity target;
    private final List<Seat> seats = new ArrayList<>();
    private long lastThrow = -200, lastCast = -200, lastSignature = -200, lastBlow = -200, lastSmoke = -400;
    @Nullable private Shinobi blower;

    private Ring(LivingEntity target) {
        this.target = target;
    }

    public static Ring of(LivingEntity target) {
        return ALL.computeIfAbsent(target, Ring::new);
    }

    public static void leave(LivingEntity target, Shinobi who) {
        Ring r = ALL.get(target);
        if (r != null) r.seats.removeIf(s -> s.who == who);
    }

    private long now() {
        return target.level().getGameTime();
    }

    private Seat seat(Shinobi who) {
        for (Seat s : seats) if (s.who == who) return s;
        Seat s = new Seat(who);
        seats.add(s);
        return s;
    }

    /** 輪に居ることを知らせる。毎tick */
    public void attend(Shinobi who) {
        long now = now();
        seat(who).seen = now;
        if (now % 10 == 0) seats.removeIf(s -> !s.who.isAlive() || s.who.isRemoved() || now - s.seen > 20 || s.who.getTarget() != target);
    }

    public int size() {
        return seats.size();
    }

    float mercy() {
        return Shinobi.mercy(target);
    }

    /** 相手が崩れている・動けない・倒れている。追い打ちは、斬り込んでいる一人だけに任せる */
    boolean down() {
        return !target.isAlive() || dev.kiso.ninkai.combat.clash.Midare.broken(target) || dev.kiso.ninkai.combat.CombatState.incapacitated(target);
    }

    private int limit() {
        int set = NpcConfig.pressers();
        if (set > 0) return set;
        Difficulty d = target.level().getDifficulty();
        int n = seats.size();
        return d == Difficulty.EASY || mercy() > 0.6F ? 1 : d == Difficulty.HARD ? n >= 5 ? 4 : n >= 3 ? 3 : 2 : n >= 6 ? 3 : n >= 2 ? 2 : 1;
    }

    /** 斬り込む番を求める。既に持っていれば true のまま */
    public boolean press(Shinobi who) {
        Seat me = seat(who);
        if (me.press) return true;
        if (me.restUntil > now()) return false;
        int busy = 0;
        for (Seat s : seats) if (s.press && s.who.isAlive()) busy++;
        if (busy >= limit()) return false;
        // 近い者から。ただし誰も名乗らない間は待たない
        double d = who.distanceToSqr(target);
        for (Seat s : seats) if (s != me && !s.press && s.restUntil <= now() && s.who.distanceToSqr(target) < d * 0.5 && front(s.who)) return false;
        me.press = true;
        me.pressSince = now();
        return true;
    }

    /** 斬られた者は、番を待たずに前へ出る */
    public void seize(Shinobi who) {
        Seat s = seat(who);
        if (!s.press) s.pressSince = now();
        s.press = true;
        s.restUntil = 0;
    }

    /** 自分から斬り込む持ち場か */
    static boolean front(Shinobi who) {
        return switch (who.profile().role()) {
            case CASTER, ARCHER -> false;
            default -> true;
        };
    }

    public boolean pressing(Shinobi who) {
        for (Seat s : seats) if (s.who == who) return s.press;
        return false;
    }

    /** 番を譲る。rest tick の間は求めない */
    public void yield(Shinobi who, int rest) {
        Seat s = seat(who);
        s.press = false;
        s.restUntil = now() + rest;
    }

    public int pressedFor(Shinobi who) {
        Seat s = seat(who);
        return s.press ? (int) (now() - s.pressSince) : 0;
    }

    /** 代わりに前へ出られる者がいるか */
    public boolean relief(Shinobi who) {
        for (Seat s : seats) if (s.who != who && !s.press && s.restUntil <= now() && front(s.who) && !s.who.acting()) return true;
        return false;
    }

    /** いま、ほかの誰かが打っている最中か。重ねて打たない。打ち終わりにも一呼吸おき、打ち返す間をつくる */
    public boolean struckAt(Shinobi who) {
        Difficulty d = target.level().getDifficulty();
        return striking(who) || blower != who && now() - lastBlow < (d == Difficulty.HARD ? 3 : 9) + 22 * mercy();
    }

    private boolean striking(Shinobi who) {
        for (Seat s : seats) {
            if (s.who == who) continue;
            ExchangeBrain b = ExchangeBrain.get(s.who);
            if (b != null && b.awake() && b.phase() == ExchangeBrain.Phase.ATTACK || s.who.act() instanceof Signatures.Move m && m.threatens() || s.who.act() instanceof Acts.DropStrike) {
                lastBlow = now();
                blower = s.who;
                return true;
            }
        }
        return false;
    }

    /** 煙で退くのは、一人ずつ。続けざまに煙だらけにしない */
    public boolean maySmoke() {
        return now() - lastSmoke > 260;
    }

    public void smoked() {
        lastSmoke = now();
    }

    public boolean mayThrow() {
        return !down() && now() - lastThrow > (target.level().getDifficulty() == Difficulty.HARD ? 16 : 26) * (1 + mercy());
    }

    public void threw() {
        lastThrow = now();
    }

    public boolean mayCast() {
        if (down() || now() - lastCast < 36 + 90 * mercy()) return false;
        int n = 0;
        for (Seat s : seats) if (dev.kiso.ninkai.jutsu.CastManager.isBusy(s.who)) n++;
        return n < (seats.size() >= 4 ? 2 : 1);
    }

    public void cast() {
        lastCast = now();
    }

    public boolean maySignature() {
        return !down() && now() - lastSignature > 55 + 90 * mercy();
    }

    public void signature() {
        lastSignature = now();
    }

    /** 術を練っている味方。守りに入る者が使う */
    @Nullable
    public Shinobi weaver(Shinobi except) {
        for (Seat s : seats) if (s.who != except && dev.kiso.ninkai.jutsu.CastState.of(s.who).phase == dev.kiso.ninkai.jutsu.CastState.Phase.SIGNS) return s.who;
        return null;
    }

    /** 輪の中でいちばん近い隣の者の、相手から見た方角との差（度）。いなければ 180 */
    public float spacing(Shinobi who) {
        float mine = bearing(who), best = 180F;
        for (Seat s : seats) {
            if (s.who == who || !s.who.isAlive()) continue;
            float d = net.minecraft.util.Mth.wrapDegrees(mine - bearing(s.who));
            if (Math.abs(d) < Math.abs(best)) best = d == 0F ? (who.getId() < s.who.getId() ? 1F : -1F) : d;
        }
        return best;
    }

    private float bearing(Shinobi who) {
        return (float) (net.minecraft.util.Mth.atan2(who.getZ() - target.getZ(), who.getX() - target.getX()) * net.minecraft.util.Mth.RAD_TO_DEG);
    }
}
