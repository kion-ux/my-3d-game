package dev.kiso.ninkai.entity.yasha.daishou;

import dev.kiso.ninkai.combat.Guard;
import dev.kiso.ninkai.combat.Hit;
import dev.kiso.ninkai.fx.Fx;
import dev.kiso.ninkai.jutsu.JutsuRank;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

/**
 * 独楽鐘（こまがね・A級）。鎖を紐に巻いて鐘を逆さに放ち、唸る独楽の口の縁に、山が立つ。
 * 拍の前半は止まって唸り、狙いの線が石に走る。後半で一気に駆け抜ける。横へ外すか、来る鐘を弾く・打つと、独楽はよろけ、続けば倒れる。
 */
public final class Komagane extends DaiWaza {
    /** 見せ場 / 逆さに放つ / 刺さる / 跳び乗る / 乗る */
    public static final int MIE = 62, HANATSU = 27, SASARU = 37, HANE = 38, NORU = 50;
    /** 線が決まってから駆け出すまで */
    public static final int KIME = 8;
    private long first;
    private int runs, good;
    private Vec3 spot = Vec3.ZERO, from = Vec3.ZERO, to = Vec3.ZERO;
    private boolean dash, off;

    Komagane(DaiShibai s) {
        super(s, DaiShibai.KOMA);
    }

    @Override
    void start(ServerPlayer foe) {
        first = Hyoushi.next(s.now(), s.period(), MIE);
        good = 0;
        runs = s.self.phase() >= 2 ? 5 : 4;
        dash = off = false;
        s.begin(this, first - s.now());
        s.mie(this, JutsuRank.A, MIE);
        s.play("dai_koma_maku", 1);
        s.kane().go(Tsurigane.NOMU, 9, Vec3.ZERO, Vec3.ZERO);
    }

    @Override
    void tick(ServerPlayer foe) {
        int age = s.age(), p = s.period(), h = p / 2;
        Tsurigane k = s.kane();
        if (age < HANATSU) s.look(foe.position(), 5);
        if (age == HANATSU) {
            spot = s.inside(s.ahead(3.4), 3);
            Tsurigane.Sugata g = k.sugata(0);
            k.go(Tsurigane.SAKASA, SASARU - HANATSU, spot, g.at().add(g.up().scale(Tsurigane.TALL / 2)));
        }
        if (age == HANE) k.carry(s.self.position(), spot.add(0, Tsurigane.SAKADACHI, 0), 2.6, NORU - HANE);
        if (age == SASARU) k.go(Tsurigane.KOMA, 1, spot, spot);
        if (age == NORU) {
            k.yure(0);
            s.play("dai_koma_noru", 1);
        }
        if (age <= NORU) return;
        long t = s.now() - first;
        if (t < 0) {
            s.look(foe.position(), 8);
            return;
        }
        int n = (int) (t / p), i = (int) (t % p);
        if (n >= runs) {
            finish(foe, (int) (t - (long) runs * p), p);
            return;
        }
        s.look(foe.position(), dash ? 2 : 10);
        if (i == h - KIME) aim(foe, h);
        if (i == h) {
            dash = true;
            k.go(Tsurigane.KOMA, h, to, from);
        }
        if (i == 0) dash = false;
        if (dash) ram();
    }

    /** 駆ける線を決める。相手の少し先まで */
    private void aim(ServerPlayer foe, int h) {
        from = s.kane().shin(0);
        Vec3 d = foe.position().subtract(from).multiply(1, 0, 1);
        d = d.length() < 0.6 ? Vec3.directionFromRotation(0, s.self.getYRot()) : d;
        to = s.inside(from.add(d.normalize().scale(Mth.clamp(d.length() + 4.2, 7, 17))), 1.4);
        Fx.on(s.self, "yasha/dai/koma_sen").pos(from).target(to).params(KIME, h).range(80).send();
    }

    private void ram() {
        Vec3 at = s.kane().shin(0), go = to.subtract(from).multiply(1, 0, 1).normalize();
        for (ServerPlayer p : s.all()) {
            Vec3 d = p.position().subtract(at);
            // 逆さの鐘は、上ほど太い
            double up = Mth.clamp(d.y + p.getBbHeight() * 0.7, 0, 3), wide = 0.55 + 0.27 * up + 0.35;
            if (d.y > 3.2 || d.y < -2.5 || d.horizontalDistance() > wide) continue;
            Vec3 side = d.multiply(1, 0, 1).subtract(go.scale(d.dot(go)));
            Vec3 out = go.scale(0.8).add(side.length() < 0.05 ? new Vec3(-go.z, 0, go.x).scale(0.6) : side.normalize().scale(0.6)).normalize();
            s.blow(1.15).from(at).dir(out).style(Hit.Style.HEAVY).knockback(1.35).launch(0.42).every("yasha_koma", 18).then((e, r) -> {
                if (r.guard() == Guard.Result.PARRIED && e instanceof ServerPlayer q) repel(q);
            }).apply(p);
        }
    }

    /** 駆けてくる鐘を、間合いの寸前で打つ。止まっている間は、拍の上だけ通る */
    @Override
    void struck(ServerPlayer p) {
        if (s.now() < first || off) return;
        Vec3 at = s.kane().shin(0), d = p.position().subtract(at).multiply(1, 0, 1);
        int o = Hyoushi.off(s.now(), s.period());
        if (dash ? d.dot(to.subtract(from)) > -0.4 : o >= -3 && o <= 6) repel(p);
        else {
            Fx.on(s.self, "yasha/dai/utsu").pos(at).dir(d.normalize()).params(0, 0).target(p).range(72).send();
            s.tell("nibui", 260);
        }
    }

    /** 体ごと落ちた後の、息をつく間 */
    @Override
    boolean open() {
        return s.now() - first > (long) runs * s.period() + s.period() + 6;
    }

    private void repel(ServerPlayer p) {
        if (off || s.self.move() != move) return;
        good++;
        Vec3 at = s.kane().shin(0), d = at.subtract(p.position()).multiply(1, 0, 1);
        d = d.length() < 0.1 ? Vec3.directionFromRotation(0, p.getYRot()) : d.normalize();
        Fx.on(s.self, "yasha/dai/koma_hajiku").pos(at.add(0, 1.5, 0)).dir(d).params(good).target(p).range(80).send();
        if (good >= (s.self.phase() >= 3 ? 3 : 2)) {
            topple(at, d);
            return;
        }
        int i = (int) Math.floorMod(s.now() - first, (long) s.period());
        from = at;
        to = s.inside(at.add(d.scale(6)), 1.4);
        dash = false;
        s.kane().go(Tsurigane.KOMA, Math.max(6, s.period() - i), to, from);
        s.kane().yure(good);
    }

    /** 弾かれ続けた独楽は、皿のように鳴りながら倒れる。乗っていた山も落ちる */
    private void topple(Vec3 at, Vec3 d) {
        off = true;
        s.kane().carry(s.self.position(), s.inside(at.add(d.scale(3.6)), 1), 1.8, 13);
        s.kane().go(Tsurigane.TAORE, 40, at, new Vec3(Math.atan2(d.z, d.x), 0, 0));
        Fx.on(s.self, "yasha/dai/koma_taore").pos(at).params(40).range(80).send();
        s.tell("koma_taore", 0);
        s.open(92);
    }

    /** 回り終わり: 乗り捨てて跳び、体ごと落ちてくる。残された独楽は勝手に倒れる */
    private void finish(ServerPlayer foe, int t, int p) {
        if (t == 0) {
            from = s.self.position();
            to = s.inside(foe.position().add(s.self.position().subtract(foe.position()).multiply(1, 0, 1).normalize().scale(1.6)), 1.5);
            Fx.on(s.self, "yasha/dai/kage").pos(to).params(p, p, 0).range(72).send();
            s.play("dai_koma_oriru", 24F / p);
        }
        if (t == p - 14) {
            Vec3 at = s.kane().shin(0);
            s.kane().carry(from, to, 4.2, 14);
            s.kane().go(Tsurigane.TAORE, 40, at, new Vec3(s.random().nextDouble() * 6.28, 0, 0));
            Fx.on(s.self, "yasha/dai/koma_taore").pos(at).params(40).range(80).send();
        }
        if (t == p) {
            s.noise("yasha.dai.shiko", 1.3F, 1);
            s.crash(to, 2.3, 1.1);
            s.ring(to, false, 0.8, 11);
        }
        if (t >= p + 44) s.after(60);
    }
}
