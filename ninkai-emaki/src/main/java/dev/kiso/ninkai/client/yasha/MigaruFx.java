package dev.kiso.ninkai.client.yasha;

import dev.kiso.ninkai.client.fx.FxContext;
import dev.kiso.ninkai.client.fx.FxGround;
import dev.kiso.ninkai.client.fx.FxPath;
import dev.kiso.ninkai.client.fx.FxRamp;
import dev.kiso.ninkai.client.fx.FxStyle;
import dev.kiso.ninkai.client.fx.stage.Sakuga;
import dev.kiso.ninkai.client.jutsu.CoreCurve;
import dev.kiso.ninkai.entity.yasha.Migaru;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

/**
 * 身のこなし（{@link Migaru}）の見せ方。七人とも同じ道具で、色だけがその夜叉の物（{@link Butai#iro()}）。
 * 題: 置いていかれる姿。体がもう無い所に、薄い写し絵が残って欠ける。
 * 流れ: 踏み切りの土 → 通り道に残る写し絵と、体の芯を追う細い筆の二筋 → 着地の土。
 */
final class MigaruFx {
    private static final FxStyle SUJI = FxStyle.tile("fude", "noise").glow(0.10F).bloom(0.05F).uvA(1, 1).uvB(3, 1).edge(0.06F, 0.40F).soft(0);

    private MigaruFx() {}

    static void play(Butai b, int m, int late) {
        if (late > 8) return;
        Sakuga.Iro iro = b.iro();
        FxRamp ramp = FxRamp.stops(0F, FxRamp.mix(iro.dark(), 0x05060A, 0.4F), 0.35F, iro.dark(), 0.7F, iro.main(), 1F, iro.bright());
        FxContext c = b.fx(b.who.position(), Butai.UP);
        int life = Migaru.ticks(m);
        switch (m) {
            case Migaru.MIKIRI -> {
                nukegara(b, c, ramp, 11, 0.85F);
                c.after(2, () -> nukegara(b, c, ramp, 9, 0.55F));
                b.sound("taijutsu.whoosh_light", 0.8F, 1.25F);
            }
            case Migaru.TOBINOKI, Migaru.SOKUTEN_L, Migaru.SOKUTEN_R, Migaru.BAKUTEN, Migaru.TOBIKOSHI, Migaru.KUUGERI -> {
                keru(b, c, b.who.position(), 1);
                b.sound("taijutsu.whoosh_heavy", 0.7F, 1.15F);
                int fly = life - 6;
                zanzou(b, c, ramp, fly, m == Migaru.TOBIKOSHI || m == Migaru.KUUGERI ? 2 : 3);
                michi(b, c, ramp, fly);
                c.after(life - 5, () -> {
                    if (b.move == m) keru(b, b.fx(b.who.position(), Butai.UP), b.who.position(), 0.8F);
                });
                if (m == Migaru.KUUGERI) c.after(9, () -> sora(b, ramp));
            }
            case Migaru.SHUNPO -> {
                nukegara(b, c, ramp, 14, 0.9F);
                keru(b, c, b.who.position(), 0.7F);
                b.sound("taijutsu.whoosh_blade", 0.8F, 0.8F);
                c.after(Migaru.KIE + 2, () -> {
                    if (b.move != m) return;
                    FxContext q = b.fx(b.who.position(), Butai.UP);
                    tsukuri(b, q, ramp);
                    keru(b, q, b.who.position(), 0.6F);
                    b.sound("taijutsu.whoosh_light", 0.9F, 0.9F);
                });
            }
            case Migaru.KUUCHUU -> {
                keru(b, c, b.who.position(), 1.3F);
                b.sound("taijutsu.whoosh_heavy", 0.9F, 0.9F);
                zanzou(b, c, ramp, 46, 3);
                michi(b, c, ramp, 46);
            }
            case Migaru.UKE -> {
                FxGround g = c.ground(3);
                Vec3 at = b.who.position();
                FxStyle s = FxStyle.tile("smoke", "noise").uvA(7, 1).uvB(4, 1).ramp(c.dustRamp(at)).matte().edge(0, 0.48F).edgeSoft(0.2F).soft(0.4F);
                c.draw(12, (d, t, a) -> d.groundRing(s.erode(0.1F + 0.9F * t).alpha(0.9F), at, 0.4F + 1.4F * CoreCurve.out(t), 0.9F + 1.7F * CoreCurve.out(t), 0.3F * (1 - t) + 0.04F, g));
            }
            default -> { }
        }
    }

    /** 今の姿の写し絵を一枚残す */
    private static void nukegara(Butai b, FxContext c, FxRamp ramp, int life, float a) {
        c.ghost(b.who, FxContext.ghostStyle(ramp, 0.12F).alpha(a), life);
    }

    /** 動いている間、every tick ごとに写し絵を残していく。後の物ほど濃い */
    private static void zanzou(Butai b, FxContext c, FxRamp ramp, int ticks, int every) {
        int m = b.move;
        for (int t = 1; t < ticks; t += every) {
            float a = 0.30F + 0.35F * t / ticks;
            c.after(t, () -> {
                if (b.move == m && b.alive()) nukegara(b, c, ramp, 7, a);
            });
        }
    }

    /** 肩と腰から引く、二筋の筆 */
    private static void michi(Butai b, FxContext c, FxRamp ramp, int ticks) {
        Deque<Vec3> trail = new ArrayDeque<>();
        int m = b.move;
        FxPath p = new FxPath();
        FxStyle s = SUJI.copy().ramp(ramp);
        c.draw(ticks + 9, (d, t, a) -> {
            if (a < ticks && b.move == m) {
                Vec3 at = b.feet().add(0, 0.95, 0);
                if (trail.isEmpty() || trail.peekLast().distanceToSqr(at) > 0.04) trail.addLast(at);
                while (trail.size() > 26) trail.removeFirst();
            }
            if (trail.size() < 3) return;
            float gone = CoreCurve.clamp((a - ticks) / 9F);
            List<Vec3> l = new ArrayList<>(trail);
            for (int k = 0; k < 2; k++) {
                p.clear();
                for (int i = 0; i < l.size(); i++) {
                    float u = (float) i / (l.size() - 1);
                    Vec3 q = l.get(i);
                    p.add(q.x, q.y + (k == 0 ? 0.42 : -0.38) + 0.05 * Mth.sin(i * 0.9F + k), q.z, (k == 0 ? 0.075F : 0.045F) * u, 1);
                }
                d.ribbon(s.erode(Mth.clamp(0.12F + gone * 0.88F, 0, 1)).alpha(0.75F), p);
            }
        });
    }

    /** 土を蹴る。本物のブロックの色 */
    private static void keru(Butai b, FxContext c, Vec3 at, float k) {
        b.kick(c, at, k);
    }

    /** {@link Butai#kick} の元の姿 */
    static void tsuchi(Butai b, FxContext c, Vec3 at, float k) {
        if (b.who.level().getBlockState(net.minecraft.core.BlockPos.containing(at.x, at.y - 0.3, at.z)).isAir()) return;
        FxRamp dust = c.dustRamp(at);
        c.debris(at.add(0, 0.1, 0), new Vec3(0, 1, 0), 0.8F, 0.17F * k, (int) (7 * k), 0.075F);
        c.emit("smoke_poof_b").ramp(dust).matte().soft(0.4F).at(at.add(0, 0.12, 0)).ring(0.35F * k, 0.6F).outward().lift(0.02F).speed(0.05F, 0.15F * k).drag(0.86F).life(12, 24).size(0.20F * k, 0.42F * k)
            .erode(dev.kiso.ninkai.client.fx.Curve.of(0, 0, 0.45F, 0.12F, 1, 1)).rotation(-50, 50).burst((int) (8 * k));
    }

    /** 空を蹴った所に、弾けた輪 */
    private static void sora(Butai b, FxRamp ramp) {
        if (b.move != Migaru.KUUGERI) return;
        Vec3 at = b.who.position(), f = b.forward();
        FxContext c = b.fx(at, Butai.UP);
        FxStyle s = FxStyle.tile("fude", "noise").ramp(ramp).glow(0.2F).uvA(5, 1).uvB(7, 1).edge(0, 0.35F).soft(0);
        c.draw(10, (d, t, a) -> d.at(at).face(f).rotX(-38).ring(s.erode(0.08F + 0.92F * t * t), 0.25F + 1.3F * CoreCurve.out(t), 0.55F + 1.5F * CoreCurve.out(t)));
        b.sound("taijutsu.whoosh_heavy", 0.9F, 0.75F);
    }

    /** 瞬歩で立った所。縦の筆が三本、体へ寄って消える */
    private static void tsukuri(Butai b, FxContext c, FxRamp ramp) {
        FxStyle s = SUJI.copy().ramp(ramp);
        c.draw(7, (d, t, a) -> {
            for (int i = -1; i <= 1; i++) {
                Vec3 at = b.feet().add(d.right().scale(i * 0.75 * (1 - t)));
                d.beam(s.erode(0.15F + 0.85F * t * t).alpha(0.8F), at.add(0, 0.05, 0), at.add(0, 2.1 + 0.4 * (i & 1), 0), 0.10F * (1 - 0.6F * t));
            }
        });
    }
}
