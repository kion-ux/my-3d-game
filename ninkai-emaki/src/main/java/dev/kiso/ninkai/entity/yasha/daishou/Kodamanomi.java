package dev.kiso.ninkai.entity.yasha.daishou;

import dev.kiso.ninkai.combat.Guard;
import dev.kiso.ninkai.combat.Hit;
import dev.kiso.ninkai.combat.entity.JutsuProjectile;
import dev.kiso.ninkai.fx.Fx;
import dev.kiso.ninkai.jutsu.JutsuRank;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.phys.Vec3;

/**
 * 木霊呑み（こだまのみ・A級）。鐘を肩に担いで口を向け、二拍のあいだ、風も刃も術も呑む。呑んだ分だけ、鐘の形の音にして半拍ごとに吐き返し、最後に家ほどの一つを吐く。
 * 呑んでいる間の背中はがら空き。吐く時は、半拍前に線が決まる。横へ外すか、弾いて返す。二つ返されると、自分の音にむせる。
 */
public final class Kodamanomi extends DaiWaza {
    public static final int MIE = 50, KAMAE = 12;
    /** 吸う届き / 音の速さ・届き / 大きい音 */
    public static final double SUI = 14, HAYASA = 1.15, TODOKU = 17, OO_HAYASA = 0.85, OO_TODOKU = 21;

    private static final class Dama {
        final Vec3 from, dir;
        final long since;
        final boolean oo;
        final Set<Integer> done = new HashSet<>();

        Dama(Vec3 from, Vec3 dir, long since, boolean oo) {
            this.from = from;
            this.dir = dir;
            this.since = since;
            this.oo = oo;
        }
    }

    private final List<Dama> dama = new ArrayList<>();
    private long first;
    private int swallowed, good, shots;
    private Vec3 aim = new Vec3(1, 0, 0);

    Kodamanomi(DaiShibai s) {
        super(s, DaiShibai.KODAMA);
    }

    @Override
    void start(ServerPlayer foe) {
        first = Hyoushi.next(s.now(), s.period(), MIE);
        swallowed = good = 0;
        shots = 0;
        s.begin(this, first - s.now());
        s.mie(this, JutsuRank.A, MIE);
        s.play("dai_kodama_katsugu", 1);
        s.kane().go(Tsurigane.NOMU, KAMAE, Vec3.ZERO, Vec3.ZERO);
    }

    private Vec3 forward() {
        return Vec3.directionFromRotation(0, s.self.getYRot());
    }

    /** 鐘の口 */
    private Vec3 kuchi() {
        return s.self.position().add(forward().scale(2.3)).add(0, 1.5, 0);
    }

    @Override
    void tick(ServerPlayer foe) {
        long t = s.now() - first;
        int p = s.period(), h = p / 2;
        if (s.age() < MIE) {
            s.look(foe.position(), 5);
            return;
        }
        if (t < 0) return;
        if (t < 2L * p) {
            if (t == 0) {
                s.play("dai_kodama_suu", 28F / p);
                s.tell("kodama", 300);
            }
            s.look(foe.position(), 3.2F);
            suu();
            return;
        }
        t -= 2L * p;
        if (t == 0) {
            shots = 3 + Math.min(5, swallowed);
            s.play("dai_kodama_kamae", 1);
        }
        // 半拍ごとに一つ。最後の一つの前に、一拍黙る
        int i = (int) (t / h), in = (int) (t % h);
        int oo = shots + 3;
        if (i < shots || i >= oo - 1 && i <= oo) {
            if (i < shots && in < 3 || i == oo - 1 && in < h - 2) s.look(foe.position(), 14);
            if (in == 3 && i < shots) line(foe, h - 3, false);
            if (i == oo - 1 && in == h - 2) line(foe, h + 2, true);
        }
        if (in == 0 && i >= 1 && i <= shots) haku(false, i);
        if (in == 0 && i == oo + 1) haku(true, shots + 1);
        if (t >= (long) (oo + 1) * h + 48) s.after(50);
    }

    /** 口へ吸い寄せ、飛ぶ物は呑む */
    private void suu() {
        Vec3 k = kuchi(), f = forward();
        for (ServerPlayer p : s.all()) {
            Vec3 d = k.subtract(p.position().add(0, 0.9, 0)), flat = d.multiply(1, 0, 1);
            double far = flat.length();
            if (far > SUI || flat.normalize().dot(f) > -0.55) continue;
            if (far < 1.3) {
                // 呑まれて、吐き出される
                s.blow(0.9).from(k).dir(f).style(Hit.Style.HEAVY).knockback(1.9).launch(0.30).every("yasha_kodama_nomu", 30).then((e, r) -> {
                    if (r.landed()) gulp(k);
                }).apply(p);
                continue;
            }
            double pull = p.isShiftKeyDown() && p.onGround() ? 0.028 : 0.062;
            Vec3 v = flat.normalize().scale(pull * (1.15 - 0.5 * far / SUI));
            p.push(v.x, 0, v.z);
            p.hurtMarked = true;
        }
        for (Entity e : s.self.level().getEntities(s.self, s.self.getBoundingBox().inflate(9), e -> e instanceof Projectile || e instanceof JutsuProjectile)) {
            Vec3 d = e.position().subtract(k);
            if (d.length() > 7 || d.normalize().dot(f) < 0.3) continue;
            if (e instanceof JutsuProjectile j && j.getOwner() == s.self) continue;
            if (d.length() < 2.6) {
                e.discard();
                gulp(k);
            } else e.setDeltaMovement(e.getDeltaMovement().scale(0.6).subtract(d.normalize().scale(0.5)));
        }
    }

    private void gulp(Vec3 k) {
        if (swallowed < 5) swallowed++;
        Fx.on(s.self, "yasha/dai/kodama_nomu").pos(k).dir(forward()).params(swallowed).range(72).send();
    }

    /** 前からの刃も術も、傷にならずに呑まれる。背中は、そのまま通る */
    @Override
    float hurt(DamageSource source, float amount) {
        long t = s.now() - first;
        if (t < 0 || t >= 2L * s.period()) return amount;
        Vec3 from = source.getEntity() == null ? s.self.position() : source.getEntity().position();
        if (from.subtract(s.self.position()).multiply(1, 0, 1).normalize().dot(forward()) < 0.1) return amount * 2.4F;
        if (s.now() % 4 == 0 || swallowed == 0) gulp(kuchi());
        return 0;
    }

    private void line(ServerPlayer foe, int ticks, boolean oo) {
        Vec3 k = kuchi(), d = foe.position().subtract(s.self.position()).multiply(1, 0, 1);
        aim = d.lengthSqr() < 0.5 ? forward() : d.normalize();
        s.look(s.self.position().add(aim.scale(8)), 60);
        Fx.on(s.self, "yasha/dai/kodama_sen").pos(s.ground(k)).dir(aim).params(ticks, (float) (oo ? OO_TODOKU : TODOKU), oo ? 2.6F : 1.05F).range(80).send();
    }

    private void haku(boolean oo, int n) {
        Vec3 k = s.self.position().add(aim.scale(2.3)).add(0, 1.2, 0);
        dama.add(new Dama(k, aim, s.now(), oo));
        s.play(oo ? "dai_kodama_oo" : "dai_kodama_haku", 1);
        Fx.on(s.self, "yasha/dai/kodama").pos(k).dir(aim).params(oo ? 1 : 0, n).range(90).send();
    }

    @Override
    void hibiku() {
        long now = s.now();
        for (Dama q : dama) {
            double r = (now - q.since) * (q.oo ? OO_HAYASA : HAYASA), wide = q.oo ? 2.7 : 1.15;
            Vec3 at = q.from.add(q.dir.scale(r));
            for (ServerPlayer p : s.all()) {
                Vec3 d = p.position().subtract(at).multiply(1, 0, 1);
                double along = d.dot(q.dir), side = d.subtract(q.dir.scale(along)).length();
                if (q.done.contains(p.getId()) || Math.abs(along) > 1.1 || side > wide || Math.abs(p.getY() - q.from.y + 1.2) > (q.oo ? 4.4 : 2.2)) continue;
                q.done.add(p.getId());
                s.blow(q.oo ? 1.5 : 0.8).from(q.from).dir(q.dir).style(Hit.Style.HEAVY).knockback(q.oo ? 1.8 : 0.8).launch(q.oo ? 0.45 : 0.15).then((e, h) -> {
                    if (h.guard() == Guard.Result.PARRIED) back(p, q);
                }).apply(p);
            }
        }
        dama.removeIf(q -> (now - q.since) * (q.oo ? OO_HAYASA : HAYASA) > (q.oo ? OO_TODOKU : TODOKU));
    }

    /** 弾いた音は、吐いた口へ帰る */
    private void back(ServerPlayer p, Dama q) {
        good += q.oo ? 3 : 1;
        Fx.on(s.self, "yasha/dai/kaesu").pos(p.position()).target(p).range(80).send();
        if (s.self.move() != move || good < (s.self.phase() >= 3 ? 3 : 2)) return;
        s.tell("kodama_museru", 0);
        s.home();
        s.open(q.oo ? 92 : 76);
    }

    @Override
    boolean open() {
        long t = s.now() - first - 2L * s.period();
        return shots > 0 && t > (long) (shots + 4) * (s.period() / 2) + 6;
    }
}
