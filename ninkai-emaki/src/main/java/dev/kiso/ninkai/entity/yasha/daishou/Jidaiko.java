package dev.kiso.ninkai.entity.yasha.daishou;

import dev.kiso.ninkai.combat.Hit;
import dev.kiso.ninkai.entity.yasha.Yasha;
import dev.kiso.ninkai.fx.Fx;
import dev.kiso.ninkai.jutsu.JutsuRank;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.phys.Vec3;

/**
 * 地太鼓（じだいこ・A級）。境内いっぱいに皮を張り、山が太鼓の上を跳ねる。譜の通りに落ちるたび、皮の上に立つ者はみな放り上げられる。
 * 落ちる寸前に跳べば、皮に乗って高く舞える（傷は無い）。しゃがめば、皮に張り付いてやり過ごす。影の下からは退く。
 * 舞い上がった先で大鐘坊を二度打てば、山が落ちる。最後の「どん」は皮を破り、足が抜けなくなる。
 */
public final class Jidaiko extends DaiWaza {
    public static final int MIE = 56, TOBU = 42;
    /** 皮の半径 */
    public static final double HIRO = 12.5;
    /** 打つ譜（半拍で数える）。最後の一つが皮を破る */
    private static final int[][] FU = {{0, 2, 4, 5, 8}, {0, 2, 3, 5, 6, 9}};

    private long first;
    private int next, utare;
    private Vec3 to = Vec3.ZERO;
    private boolean done;

    Jidaiko(DaiShibai s) {
        super(s, DaiShibai.JIDAI);
    }

    public static int[] fu(Yasha y) {
        return FU[y.phase() >= 3 ? 1 : 0];
    }

    /** 最初の一打の時刻（どちらの側でも同じ） */
    public static long first(Yasha y) {
        return y.moveAt() + Math.round(y.moveArg());
    }

    @Override
    void start(ServerPlayer foe) {
        first = Hyoushi.next(s.now(), s.period(), MIE + 10);
        next = utare = 0;
        done = false;
        s.begin(this, first - s.now());
        s.mie(this, JutsuRank.A, MIE);
        s.play("dai_jidai_haru", 1);
        s.home();
    }

    private Vec3 heart() {
        return s.ground(s.self.home());
    }

    private double foot(ServerPlayer p) {
        return p.getY() - s.ground(p.position()).y;
    }

    @Override
    void tick(ServerPlayer foe) {
        long now = s.now(), t = now - first;
        int h = s.period() / 2;
        int[] fu = fu(s.self);
        if (s.age() < TOBU) {
            s.look(foe.position(), 6);
            return;
        }
        if (s.age() == TOBU) {
            to = heart();
            s.kane().carry(s.self.position(), to, 14, (int) (first - now));
        }
        if (t == -8) s.play("dai_jidai_fumu", 1);
        s.look(foe.position(), 8);
        if (next < fu.length && t == (long) fu[next] * h) {
            boolean last = next == fu.length - 1;
            don(last);
            next++;
            if (last) {
                done = true;
                return;
            }
            int gap = (fu[next] - fu[next - 1]) * h;
            boolean oo = next == fu.length - 1;
            Vec3 from = s.self.position(), d = foe.position().subtract(from).multiply(1, 0, 1);
            double far = Math.min(oo ? 11 : 5.5, d.length());
            to = d.length() < 0.2 ? from : from.add(d.normalize().scale(far));
            to = s.inside(to, DaiShibai.NIWA - HIRO + 1.8);
            Fx.on(s.self, "yasha/dai/kage").pos(to).params(gap, gap, 0).range(72).send();
            s.kane().carry(from, to, oo ? 8.5 : gap > h ? 4.4 : 1.9, gap);
            s.play(oo ? "dai_jidai_don" : "dai_jidai_hane", (oo ? 36F : 24F) / gap);
        }
        if (done && t >= (long) fu[fu.length - 1] * h + 66) s.after(50);
    }

    /** どん。皮の上の全員が、同じ瞬間に放り上がる */
    private void don(boolean oo) {
        Vec3 at = s.self.position();
        Fx.on(s.self, "yasha/dai/jidai_don").pos(at).params(oo ? 1 : 0, next).range(90).send();
        for (ServerPlayer p : s.all()) {
            Vec3 d = p.position().subtract(at).multiply(1, 0, 1);
            double foot = foot(p), r = oo ? 2.5 : 1.7;
            if (d.length() < r && foot < 2.4) {
                s.blow(oo ? 1.5 : 1.1).from(at).dir(d.length() < 0.1 ? Vec3.directionFromRotation(0, s.self.getYRot()) : d.normalize()).style(Hit.Style.HEAVY).knockback(1.2).launch(0.55).apply(p);
                continue;
            }
            if (p.position().subtract(heart()).horizontalDistance() > HIRO || foot > 2.6) continue;
            if (!p.onGround() && foot > 0.02) {
                // 皮に乗った
                Vec3 v = p.getDeltaMovement();
                p.setDeltaMovement(v.x * 1.2, oo ? 1.15 : 0.98, v.z * 1.2);
                p.hurtMarked = true;
                Fx.on(s.self, "yasha/dai/jidai_noru").pos(p.position()).target(p).range(72).send();
            } else if (!p.isShiftKeyDown()) s.blow(oo ? 0.9 : 0.65).from(at).dir(d.length() < 0.1 ? new Vec3(0, 0, 1) : d.normalize()).style(Hit.Style.HEAVY).knockback(0.25).launch(oo ? 1.0 : 0.8).apply(p);
        }
        if (oo) s.ring(at, false, 0.8, HIRO);
    }

    /** 宙で打たれると、二度目で落ちる */
    @Override
    float hurt(DamageSource source, float amount) {
        if (done || s.now() < first || !(source.getEntity() instanceof ServerPlayer p) || source.getDirectEntity() != p) return amount;
        if (s.self.getY() - s.ground(s.self.position()).y < 0.9 || foot(p) < 0.9) return amount;
        if (++utare < 2) return amount * 2;
        Vec3 at = s.self.position(), d = at.subtract(p.position()).multiply(1, 0, 1);
        d = d.length() < 0.1 ? new Vec3(0, 0, 1) : d.normalize();
        done = true;
        s.kane().carry(at, s.inside(at.add(d.scale(3)), 1), 0.6, 9);
        Fx.on(s.self, "yasha/dai/jidai_ochi").pos(s.inside(at.add(d.scale(3)), 1)).range(80).send();
        s.tell("jidai_ochi", 0);
        s.open(92);
        return amount * 2;
    }

    @Override
    void hibiku() {
        if (s.self.move() != move && s.now() - first > 400) return;
        // 皮の上から落ちても、足は痛まない
        for (ServerPlayer p : s.all()) if (p.position().subtract(s.self.home()).horizontalDistance() < HIRO + 4) p.resetFallDistance();
    }

    @Override
    boolean open() {
        return done && s.now() - first > (long) fu(s.self)[fu(s.self).length - 1] * (s.period() / 2) + 4;
    }
}
