package dev.kiso.ninkai.jutsu.pack.katon;

import dev.kiso.ninkai.combat.Hit;
import dev.kiso.ninkai.combat.Targets;
import dev.kiso.ninkai.combat.entity.JutsuZone;
import dev.kiso.ninkai.combat.terrain.Terrain;
import dev.kiso.ninkai.fx.CutGuard;
import dev.kiso.ninkai.jutsu.CastManager;
import dev.kiso.ninkai.jutsu.Jutsu;
import dev.kiso.ninkai.jutsu.JutsuContext;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;

/**
 * 火遁・隕星落とし: 天に金の割れ目が走り、山ほどの岩が燃えながら押し出されてくる。
 * 落ちるまでの間、風は岩へ吸い上げられ、影の中の獲物は中心へ引きずられて逃げられない。露払いの子星が十一、先に降って足を止める。
 * 屋根の下では天井を突き破って落ちる。火遁でただ一つ、落ちる前から相手を捕らえる術。
 */
public final class InseiOtoshi extends Jutsu {
    /** 天に割れ目が走る / 割れ落ちて星が覗く / 落ち始める / 地に届く（tick）。見た目もこの値を使う */
    public static final int CRACK = 9, OPEN = 18, DROP = 86, HIT = 93;
    /** 子星が見えてから落ちるまで */
    public static final int KO_FALL = 11;
    /** 星が割れ目から出る距離、宙で止まる距離。軸は真上から少し奥へ傾く */
    public static final double FAR = 78, NEAR = 31, LEAN = 0.34;
    /** 屋外での岩の半径 */
    public static final float SIZE = 12F;
    private static final double REACH = 34, SKY = 60;

    public InseiOtoshi(Properties p) {
        super(p);
    }

    /** 星が降りてくる軸。的から見た天の向き */
    public static Vec3 axis(Vec3 fwd) {
        return fwd.scale(LEAN).add(0, 1, 0).normalize();
    }

    @Override
    public void execute(JutsuContext ctx) {
        LivingEntity prey = ctx.target(REACH, 14);
        Vec3 want = prey != null ? ctx.groundOr(prey.position(), 1, 12) : ctx.aimGround(REACH), me = ctx.caster.position();
        Vec3 flat = want.subtract(me).multiply(1, 0, 1);
        Vec3 fwd = flat.lengthSqr() < 1 ? ctx.forward() : flat.normalize();
        // 足元には落とさない。近い相手も影の内に入る
        double gap = Math.sqrt(flat.lengthSqr());
        Vec3 at = gap >= 11 ? want : ctx.groundOr(me.add(fwd.scale(11)).add(0, 1, 0), 3, 12);
        if (!Targets.clear(ctx.level, me.add(0, 1.6, 0), at.add(0, 1.6, 0), ctx.caster)) at = want;
        Vec3 mid = at, ax = axis(fwd);
        double room = Suzaku.headroom(ctx.level, at.add(0, 1, 0), SKY) + 1;
        // 天井の上がすぐ空なら、屋根を割って本来の大きさで落ちる。深い洞窟では天井なりの大きさになる
        boolean roof = room < SKY, thin = roof && ctx.level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, Mth.floor(at.x), Mth.floor(at.z)) - (at.y + room) < 14;
        float size = roof && !thin ? (float) Mth.clamp(room * 0.6, 4.5, SIZE) : SIZE, s = size / SIZE;
        CutGuard.offer(ctx, HIT + 62);
        ctx.sound("katon.insei_otoshi.yobu", 1.6F, 1F);
        ctx.later(4, () -> pose(ctx, "insei_yobu"));
        ctx.later(CRACK, () -> ctx.soundAt(ctx.eye().add(fwd.scale(6)).add(0, 8, 0), "katon.insei_otoshi.wareru", 4F, 1F));
        ctx.later(OPEN + 2, () -> ctx.soundAt(mid.add(0, 10, 0), "katon.insei_otoshi.semaru", 4F, 1F));
        ctx.later(DROP - 7, () -> pose(ctx, "insei_otoshi"));
        ctx.later(DROP, () -> ctx.soundAt(mid.add(0, 10, 0), "katon.insei_otoshi.ochiru", 4F, 1F));
        if (roof) ctx.later(OPEN + 16, () -> ctx.soundAt(mid.add(0, room - 1, 0), "katon.insei_otoshi.tenjou", 2F, 1F));
        Set<Integer> hit = new HashSet<>();
        JutsuZone.make(ctx, "katon/insei_otoshi/hoshi").cylinder(4, 5).scale(size).param((float) room).life(HIT + 80).fade(70).onTick(z -> {
            if (z.ending()) return;
            if (!ctx.caster.isAlive() || ctx.caster.isRemoved() || ctx.caster.level() != z.level()) {
                z.finish();
                return;
            }
            int t = z.age();
            if (t >= OPEN + 8 && t <= DROP + 5) suck(ctx, mid, t, s);
            if (t >= 20 && t <= 72 && (t - 20) % 5 == 0) child(ctx, mid, fwd, prey, (t - 20) / 5, room, s);
            if (roof && t == HIT - 1) Terrain.by(ctx).strength(30).debris(20, 0.6F).blast(mid.add(fwd.scale(LEAN * room)).add(0, room + 1, 0), size * 0.62);
            if (t == HIT) {
                strike(ctx, mid, fwd, s, hit);
                z.finish();
            }
        }).place(mid);
    }

    private static void pose(JutsuContext ctx, String clip) {
        if (ctx.caster.isAlive() && !CastManager.isBusy(ctx.caster) && !ctx.caster.swinging) ctx.anim(clip);
    }

    /** 吸い上げる風。影の中心へ引きずり、岩が近づくほど強くなる */
    private static void suck(JutsuContext ctx, Vec3 at, int t, float s) {
        double k = Mth.clamp((t - OPEN) / (double) (DROP - OPEN), 0, 1), reach = 17 * Math.max(0.6, s);
        for (LivingEntity e : ctx.enemies(at.add(0, 1, 0), reach)) {
            Vec3 d = at.subtract(e.position()).multiply(1, 0, 1);
            double far = d.length();
            if (far < 1.2 || !Targets.lineOfSight(ctx.level, at.add(0, 2, 0), e)) continue;
            double pull = Math.min(far * 0.12, (0.06 + 0.15 * k) * (1.15 - 0.5 * far / reach));
            Vec3 v = d.scale(pull / far), was = e.getDeltaMovement();
            e.setDeltaMovement(was.x * 0.6 + v.x, was.y + (e.onGround() && t % 9 == e.getId() % 9 ? 0.16 + 0.10 * k : 0), was.z * 0.6 + v.z);
            e.hurtMarked = true;
        }
    }

    /** 露払いの子星。奇数番は敵を狙い、残りは影の縁へ散る */
    private static void child(JutsuContext ctx, Vec3 at, Vec3 fwd, LivingEntity prey, int n, double room, float s) {
        Vec3 p = null;
        List<LivingEntity> foes = ctx.enemies(at.add(0, 1, 0), 15 * s + 2);
        if (n == 0 && prey != null && prey.isAlive()) p = prey.position();
        else if (n % 2 == 1 && !foes.isEmpty()) {
            LivingEntity e = foes.get(ctx.random.nextInt(foes.size()));
            p = e.position().add(e.getDeltaMovement().multiply(4, 0, 4));
        }
        if (p == null) {
            double a = n * 2.4 + ctx.random.nextDouble() * 0.6, r = (5 + 8 * ctx.random.nextDouble()) * s;
            p = at.add(Math.cos(a) * r, 0, Math.sin(a) * r);
        }
        Vec3 g = ctx.ground(p.add(0, 1.5, 0), 3, 9);
        if (g == null || g.distanceToSqr(ctx.caster.position()) < 4.2 * 4.2) return;
        double up = Math.min(room, Suzaku.headroom(ctx.level, g.add(0, 1, 0), 44) + 1);
        float big = 0.8F + 0.45F * ctx.random.nextFloat();
        ctx.fx("koboshi", g).dir(axis(fwd)).scale(big).params((float) Math.min(44, up)).range(140).send();
        ctx.soundAt(g.add(0, 5, 0), "katon.insei_otoshi.hyuu", 1.4F, 0.9F + 0.25F * ctx.random.nextFloat());
        ctx.later(KO_FALL, () -> {
            ctx.soundAt(g, "katon.insei_otoshi.koboshi", 1.8F, 0.92F + 0.16F * ctx.random.nextFloat());
            for (LivingEntity e : ctx.enemies(g.add(0, 0.8, 0), 2.6 * big + 0.4)) {
                if (!Targets.lineOfSight(ctx.level, g.add(0, 1.2, 0), e)) continue;
                Hit.of(ctx).share(0.13F).from(g).knockback(0.25).launch(0.22).fire(50).hitstun(8).hitstop(2).apply(e);
            }
            Terrain t = Terrain.by(ctx);
            t.clearPlants(g, 2);
            t.lining(Terrain.SCORCHED).debris(5, 0.35F).crater(g, 1.7, 0.9);
        });
    }

    private static void strike(JutsuContext ctx, Vec3 at, Vec3 fwd, float s, Set<Integer> done) {
        ctx.fx("chakudan", at).dir(fwd).scale(SIZE * s).range(220).send();
        ctx.soundAt(at.add(0, 2, 0), "katon.insei_otoshi.chakudan", 5F, 1F);
        Vec3 eye = at.add(0, 2.2, 0);
        for (LivingEntity e : ctx.enemies(at.add(0, 1, 0), 7.5 * s)) {
            done.add(e.getId());
            Hit.of(ctx).share(1F).from(at).dir(Suzaku.away(at, e.position(), fwd)).knockback(1.9).launch(0.95).fire(160).heavy().hitstop(6).unblockable().apply(e);
        }
        // 走る衝撃波。遠いほど遅く、弱く届く。壁の陰なら避けられる
        ctx.every(6, 1, i -> {
            double r = (7.5 + 1.9 * (i + 1)) * s;
            for (LivingEntity e : ctx.enemies(at.add(0, 1, 0), r)) {
                if (done.contains(e.getId()) || !Targets.lineOfSight(ctx.level, eye, e)) continue;
                done.add(e.getId());
                Hit.of(ctx).share(0.72F - 0.07F * i).from(at).dir(Suzaku.away(at, e.position(), fwd)).knockback(1.5 - 0.12 * i).launch(0.62 - 0.05 * i).fire(100).heavy().apply(e);
            }
        });
        Terrain g = Terrain.by(ctx);
        g.clearPlants(at, 15 * s);
        g.surface(at, 11.5 * s, Terrain.SCORCHED);
        Terrain.by(ctx).lining(Terrain.MOLTEN).debris(46, 0.95F).spreadSpeed(3).crater(at, 7.6 * s, 4.2 * s);
        if (ctx.level.getFluidState(BlockPos.containing(at)).isEmpty()) ctx.later(6, () -> Terrain.by(ctx).ignite(at, 12 * s, 0.10F));
        // 灼けた窪地に残った者は焼かれ続ける
        ctx.every(9, 14, i -> {
            if (i == 0) return;
            for (LivingEntity e : ctx.enemies(at, 6.2 * s)) Hit.of(ctx).share(0.03F).from(at).knockback(0).fire(40).silent().noCombo().apply(e);
        });
    }
}
