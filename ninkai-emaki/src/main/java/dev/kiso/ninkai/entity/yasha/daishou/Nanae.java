package dev.kiso.ninkai.entity.yasha.daishou;

import dev.kiso.ninkai.combat.Guard;
import dev.kiso.ninkai.combat.Hit;
import dev.kiso.ninkai.fx.Fx;
import dev.kiso.ninkai.jutsu.JutsuRank;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;

/**
 * 北斗七重塔（ほくとしちじゅうのとう・S級、二の段を開く）。北斗の七つの星が、七つの鐘になって境内へ落ちる。落ちた鐘を拍に合わせて四つ鳴らせば、鎖が切れて塔は建たない。
 * 鳴らせなければ、鎖が七つの鐘を積み上げて塔にし、大鐘坊はそれを槌にして振り下ろす。長い影の外へ出るか、拍で受け止める。
 */
public final class Nanae extends DaiWaza {
    public static final int MIE = 62, TSUMU = 56, NERAI = 46, KIME = 15;
    /** 鐘が落ちる譜（半拍で数える）。だんだん詰まる */
    public static final int[] OCHI = {0, 2, 4, 6, 7, 8, 9};
    /** 北斗の形（挑む者から見て右, 奥）。升の四つ、柄の三つ */
    public static final double[][] HOSHI = {{8.6, 4.4}, {8.9, -1.8}, {3.2, -3.4}, {2.9, 2.6}, {-2.2, 3.5}, {-5.9, 4.3}, {-9.8, 1.2}};
    /** 塔の長さと、影の半幅 */
    public static final double NAGASA = 28, HABA = 3.0;
    /** 鎖を切るのに要る数 */
    public static final int KIRU = 4;

    private final boolean[] rung = new boolean[7];
    private long first, tsumu, strike;
    private int fell, count;
    private boolean built;
    private Vec3 front = new Vec3(0, 0, 1), aim = front, home = Vec3.ZERO;

    Nanae(DaiShibai s) {
        super(s, DaiShibai.NANAE);
    }

    /** i 番目の鐘が落ちる所 */
    public static Vec3 at(Vec3 home, Vec3 front, int i) {
        return home.add(new Vec3(front.z, 0, -front.x).scale(HOSHI[i][0])).add(front.scale(-HOSHI[i][1]));
    }

    @Override
    void start(ServerPlayer foe) {
        int p = s.period();
        first = Hyoushi.next(s.now(), p, MIE + 8);
        tsumu = first + (long) OCHI[6] * (p / 2) + 2L * p + p / 2;
        strike = Hyoushi.next(tsumu, p, TSUMU + NERAI);
        java.util.Arrays.fill(rung, false);
        fell = count = 0;
        built = false;
        home = s.ground(s.self.home());
        Vec3 d = foe.position().subtract(home).multiply(1, 0, 1);
        front = aim = d.length() < 0.5 ? Vec3.directionFromRotation(0, s.self.getYRot()) : d.normalize();
        s.begin(this, first - s.now());
        s.mie(this, JutsuRank.S, MIE);
        s.play("dai_nanae_yobu", 1);
        s.home();
        Fx.on(s.self, "yasha/dai/nanae").pos(home).dir(front).params(first - s.now(), p / 2F, tsumu - s.now(), strike - s.now()).range(160).send();
    }

    @Override
    void tick(ServerPlayer foe) {
        long now = s.now(), t = now - first;
        int h = s.period() / 2;
        if (s.age() == 6) s.kane().carry(s.self.position(), home, 2.4, 10);
        if (now < tsumu) {
            s.look(s.age() < 20 ? home.add(front.scale(4)) : foe.position(), 5);
            if (fell < 7 && t == (long) OCHI[fell] * h) land(fell++);
            else if (fell < 7 && t == (long) OCHI[fell] * h - 5) s.play("dai_nanae_otosu", 1);
            narasu(h);
            return;
        }
        if (now == tsumu) {
            built = true;
            s.yoin(this, JutsuRank.S, TSUMU);
            s.play("dai_nanae_katsugu", 1);
            s.tell("nanae_tou", 0);
        }
        if (now < strike) {
            int left = (int) (strike - now);
            if (left == 26) s.play("dai_nanae_furu", 1);
            if (left > KIME) {
                Vec3 d = foe.position().subtract(home).multiply(1, 0, 1);
                if (d.length() > 0.8) aim = d.normalize();
            }
            if (left == NERAI) Fx.on(s.self, "yasha/dai/nanae_sen").pos(home).params(NERAI, KIME).target(foe).range(120).send();
            if (left == KIME) Fx.on(s.self, "yasha/dai/nanae_kimaru").pos(home).dir(aim).range(120).send();
            s.look(home.add(aim.scale(6)), left > KIME ? 12 : 40);
            return;
        }
        if (now == strike) taore();
        if (now >= strike + 78) s.after(70);
    }

    private void land(int i) {
        Vec3 at = s.ground(at(home, front, i));
        Fx.on(s.self, "yasha/dai/nanae_ochi").pos(at).params(i).range(100).send();
        for (ServerPlayer p : s.all()) {
            Vec3 d = p.position().subtract(at);
            if (d.horizontalDistance() < 2.0 && Math.abs(d.y) < 3.4) s.blow(1.1).from(at).dir(d.multiply(1, 0, 1).add(0.001, 0, 0).normalize()).style(Hit.Style.HEAVY).knockback(1.1).launch(0.4).apply(p);
        }
        s.ring(at, false, 0.55, 6.5);
    }

    /** 落ちた鐘を、拍（半拍も可）に合わせて打つ */
    private void narasu(int h) {
        int off = Hyoushi.off(s.now(), h);
        for (ServerPlayer p : s.all()) {
            if (!s.swung(p, 0)) continue;
            for (int i = 0; i < fell; i++) {
                Vec3 at = s.ground(at(home, front, i)), d = at.subtract(p.position()).multiply(1, 0, 1);
                if (rung[i] || d.length() > 3.4 || d.length() > 1.2 && d.normalize().dot(p.getLookAngle().multiply(1, 0, 1).normalize()) < 0.4) continue;
                boolean on = off >= -2 && off <= 4;
                if (on) {
                    rung[i] = true;
                    count++;
                }
                Fx.on(s.self, "yasha/dai/nanae_narasu").pos(at).dir(d.scale(-1).normalize()).params(i, on ? 1 : 0, count).target(p).range(100).send();
                if (count >= KIRU) {
                    // 鎖が切れ、星が空へ帰る
                    Fx.on(s.self, "yasha/dai/nanae_kireru").pos(home).range(120).send();
                    s.tell("nanae_kireru", 0);
                    s.open(104);
                    return;
                }
                break;
            }
        }
    }

    /** 塔が倒れ込む。影の中にいた者は、拍で受け止めるしかない */
    private void taore() {
        Fx.on(s.self, "yasha/dai/nanae_taore").pos(home).dir(aim).range(140).send();
        boolean[] held = {false};
        for (ServerPlayer p : s.all()) {
            Vec3 d = p.position().subtract(home).multiply(1, 0, 1);
            double along = d.dot(aim), side = d.subtract(aim.scale(along)).length();
            if (along < 0.6 || along > NAGASA || side > HABA || p.getY() - home.y > 4) continue;
            Vec3 r = new Vec3(-aim.z, 0, aim.x);
            s.blow(1.9).from(p.position().add(0, 6, 0)).dir(r.scale(d.dot(r) < 0 ? -1 : 1)).style(Hit.Style.HEAVY).knockback(1.6).launch(0.7).then((e, q) -> {
                if (q.guard() == Guard.Result.PARRIED) held[0] = true;
            }).apply(p);
        }
        if (held[0]) {
            s.tell("nanae_uke", 0);
            s.open(100);
            return;
        }
        for (double q : new double[] {6, 12.5}) s.ring(s.ground(home.add(aim.scale(q))), false, 0.7, 9);
    }

    @Override
    boolean open() {
        return built && s.now() > strike + 5;
    }
}
