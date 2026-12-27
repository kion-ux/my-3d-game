package dev.kiso.ninkai.jutsu.pack.futon;

import dev.kiso.ninkai.combat.Boss;
import dev.kiso.ninkai.combat.Hit;
import dev.kiso.ninkai.combat.effect.NkEffects;
import dev.kiso.ninkai.combat.Targets;
import dev.kiso.ninkai.combat.entity.JutsuProjectile;
import dev.kiso.ninkai.fx.Fx;
import dev.kiso.ninkai.jutsu.Jutsu;
import dev.kiso.ninkai.jutsu.JutsuContext;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import javax.annotation.Nullable;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

/**
 * 風遁・鯉のぼり: 黒・朱・藍の三匹が背中から泳ぎ出す。口から呑み、胴を通して、尾からぽんと吐く。
 * 呑む相手のいない鯉は、尾で撫でていく。役目が済むと、竿へ戻るように天へ昇る。
 */
public final class Koinobori extends Jutsu {
    /** 呑んでから尾に着くまで / 三匹の泳ぎ出し */
    public static final int NOMU = 12;
    private static final int[] DERU = {2, 6, 10};
    /** 真鯉・緋鯉・藍の鯉の大きさ。長さは {@link #NAGASA} 倍 */
    private static final float[] OOKISA = {1F, 0.80F, 0.68F};
    public static final float NAGASA = 6.6F;

    public Koinobori(Properties p) {
        super(p);
    }

    /** 三匹で分け合う獲物の覚え書き */
    private static final class Mure {
        final Set<Integer> eaten = new HashSet<>();
        final Set<Integer> aimed = new HashSet<>();
    }

    private static final class Koi {
        int no, held, age, idle;
        @Nullable LivingEntity aim, prey;
        boolean noboru;
        /** 口の通った跡。尾へ送る道になる */
        final List<Vec3> ato = new ArrayList<>();
        final Set<Integer> nadeta = new HashSet<>();
    }

    @Override
    public void execute(JutsuContext ctx) {
        LivingEntity who = ctx.caster;
        Vec3 f = ctx.forward(), r = ctx.right();
        ctx.fxOn("ageru").pos(ctx.groundOr(who.position(), 1, 3)).dir(f).send();
        ctx.sound("futon.koinobori.ageru", 1.4F, 1F);
        Mure all = ctx.data(Mure.class, Mure::new);
        LivingEntity first = ctx.target(20, 28);
        Vec3[] side = {r.scale(-1.3).add(0, 4.0, 0), r.scale(2.5).add(0, 2.5, 0), r.scale(-2.4).add(0, 2.1, 0)};
        for (int i = 0; i < 3; i++) {
            int no = i;
            ctx.later(DERU[i], () -> {
                Koi k = new Koi();
                k.no = no;
                float s = OOKISA[no];
                k.aim = no == 0 ? first : null;
                Vec3 from = who.position().add(side[no]).subtract(f.scale(3.2));
                JutsuProjectile.make(ctx, "futon/koinobori/koi").from(from).direction(f.add(0, 0.10, 0)).speed(0.72F).radius(0.01F).scale(s).param(no).ghost().filter(e -> false).life(125).fade(16).pierce(99)
                    .onTick(p -> oyogu(ctx, p, k, all, s)).shoot();
                ctx.soundAt(from, "futon.koinobori.haku", 1.6F, 1.08F - 0.12F * s + 0.06F * no);
            });
        }
    }

    private static void oyogu(JutsuContext ctx, JutsuProjectile p, Koi k, Mure all, float s) {
        Vec3 at = p.position(), v = p.velocity();
        k.age++;
        k.ato.add(at);
        if (k.age % 11 == 5 && !k.noboru) ctx.soundAt(at, "futon.koinobori.haku", 1.0F, 1.15F - 0.2F * s);
        if (k.prey != null) {
            hakobu(ctx, p, k, all, s);
            return;
        }
        if (k.noboru) {
            // 大きく輪を描いて、天へ
            double turn = Math.toRadians(k.no == 1 ? -7 : 7);
            Vec3 h = v.multiply(1, 0, 1);
            h = h.lengthSqr() < 1e-3 ? new Vec3(1, 0, 0) : h.normalize();
            Vec3 w = new Vec3(h.x * Math.cos(turn) - h.z * Math.sin(turn), Math.min(1.5, 0.25 + 0.05 * k.idle), h.x * Math.sin(turn) + h.z * Math.cos(turn));
            p.setVelocity(JutsuProjectile.turn(v.normalize().scale(Math.min(1.05, v.length() + 0.02)), w, 9));
            if (++k.idle > 42) p.finish();
            return;
        }
        // 獲物を選ぶ。まだ誰にも呑まれていない、いちばん近い前の敵
        if (k.aim == null || !k.aim.isAlive() || all.eaten.contains(k.aim.getId())) {
            k.aim = null;
            LivingEntity best = null;
            double near = 1e9;
            for (LivingEntity e : ctx.enemies(at.add(v.normalize().scale(7)), 10)) {
                double d = e.distanceToSqr(at) + (all.aimed.contains(e.getId()) ? 60 : 0);
                if (all.eaten.contains(e.getId()) || d > near || Targets.angleTo(at, v.normalize(), e.getBoundingBox()) > 80) continue;
                near = d;
                best = e;
            }
            k.aim = best;
        }
        double speed = Math.min(0.98, v.length() + 0.03);
        if (k.aim != null) {
            all.aimed.add(k.aim.getId());
            Vec3 mid = Targets.center(k.aim), to = mid.subtract(at);
            double far = to.length();
            // 遠いうちは体をくねらせ、近づくとまっすぐ口を開ける
            Vec3 h = to.multiply(1, 0, 1).normalize(), side = new Vec3(-h.z, 0, h.x);
            double wave = Math.sin(k.age * 0.42 + k.no * 2) * Mth.clamp((far - 3) / 8, 0, 1) * 2.2;
            p.setVelocity(JutsuProjectile.turn(v.normalize().scale(speed), to.add(side.scale(wave)).add(0, Mth.clamp(far - 4, 0, 6) * 0.10, 0), far < 5 ? 26 : 12));
            if (Targets.sweep(k.aim.getBoundingBox(), at, at.add(v), 1.1F * s) >= 0 || far < 1.2) nomu(ctx, p, k, all, s);
            else if (++k.idle > 46) agaru(k);
        } else {
            Vec3 f = v.normalize(), side = new Vec3(-f.z, 0, f.x);
            p.setVelocity(JutsuProjectile.turn(f.scale(speed), f.multiply(1, 0.2, 1).add(side.scale(0.35 * Math.sin(k.age * 0.35 + k.no * 2))), 6));
            // 呑む相手がいなければ、通りすがりに尾で撫でる
            for (LivingEntity e : ctx.enemies(at, 2.6 * s)) if (k.nadeta.add(e.getId())) Hit.of(ctx).share(0.16F).from(at).dir(f).knockback(0.5).launch(0.16).hitstop(1).plain().sound("futon.koinobori.haku").apply(e);
            if (++k.idle > 20) agaru(k);
        }
    }

    private static void agaru(Koi k) {
        k.noboru = true;
        k.idle = 0;
    }

    private static void nomu(JutsuContext ctx, JutsuProjectile p, Koi k, Mure all, float s) {
        LivingEntity e = k.aim;
        all.eaten.add(e.getId());
        ctx.soundAt(p.position(), "futon.koinobori.nomu", 2F, 1.12F - 0.16F * s);
        boolean big = Boss.is(e) || e.getBbHeight() > 3.2F * s || e.getBbWidth() > 2.0F * s;
        Hit.Result got = Hit.of(ctx).share(big ? 0.62F : 0.34F).from(p.position().subtract(p.velocity())).dir(p.velocity().normalize()).knockback(big ? 0.4 : 0).launch(0).hitstop(2).hitstun(big ? 6 : NOMU + 4).plain().apply(e);
        if (big || !got.landed()) {
            // 呑めない大物は、体ごとぶつかって撫で上げる
            Fx.on(p, "futon/koinobori/nomu").params(0).send();
            agaru(k);
            return;
        }
        k.prey = e;
        k.held = 0;
        Fx.on(p, "futon/koinobori/nomu").target(e).params(e.getBbHeight()).send();
    }

    /** 腹の中を、口から尾へ送る */
    private static void hakobu(JutsuContext ctx, JutsuProjectile p, Koi k, Mure all, float s) {
        LivingEntity e = k.prey;
        Vec3 v = p.velocity(), f = v.normalize();
        k.held++;
        // 腹が重いので、泳ぎは鈍り、地をこすらない高さを保つ
        double low = Targets.groundY(ctx.level, p.getX(), p.getY(), p.getZ(), 2, 6), lift = Double.isNaN(low) ? 0 : Mth.clamp(low + 1.35 * s - p.getY(), -0.3, 0.8);
        p.setVelocity(JutsuProjectile.turn(f.scale(0.62), f.multiply(1, 0.3, 1).add(0, lift, 0), 14));
        if (!e.isAlive()) {
            k.prey = null;
            agaru(k);
            return;
        }
        Vec3 in = ushiro(k.ato, p.position(), f, NAGASA * s * Math.min(1, k.held / (double) NOMU) * 0.96);
        if (k.held < NOMU) {
            e.setDeltaMovement(in.subtract(0, e.getBbHeight() * 0.5, 0).subtract(e.position()).scale(0.85));
            e.fallDistance = 0;
            e.hurtMarked = true;
            return;
        }
        Vec3 out = f.scale(-1);
        ctx.soundAt(in, "futon.koinobori.pon", 2.4F, 1.14F - 0.16F * s);
        ctx.fx("pon", in).dir(out).target(e).params(s, k.no).range(90).send();
        Hit.of(ctx).share(0.52F).from(in.add(f)).dir(out).knockback(0).launch(0).hitstop(2).hitstun(16).stagger(14).effect(NkEffects.CONFUSION, 80).plain().unblockable().apply(e);
        e.setDeltaMovement(out.multiply(0.34, 0, 0.34).add(0, 0.62, 0));
        e.hurtMarked = true;
        k.prey = null;
        agaru(k);
    }

    /** 口から道のりで back だけ後ろの、体の中の一点 */
    public static Vec3 ushiro(List<Vec3> trail, Vec3 head, Vec3 f, double back) {
        Vec3 a = head;
        for (int i = trail.size() - 1; i >= 0; i--) {
            Vec3 b = trail.get(i);
            double l = a.distanceTo(b);
            if (l > 1e-4) {
                if (back <= l) return a.lerp(b, back / l);
                back -= l;
                a = b;
            }
        }
        return a.subtract(f.scale(back));
    }
}
