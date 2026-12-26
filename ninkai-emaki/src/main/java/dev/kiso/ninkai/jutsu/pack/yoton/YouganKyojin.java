package dev.kiso.ninkai.jutsu.pack.yoton;

import dev.kiso.ninkai.combat.Hit;
import dev.kiso.ninkai.combat.Targets;
import dev.kiso.ninkai.combat.entity.JutsuZone;
import dev.kiso.ninkai.combat.terrain.Terrain;
import dev.kiso.ninkai.fx.CutGuard;
import dev.kiso.ninkai.jutsu.CastManager;
import dev.kiso.ninkai.jutsu.Jutsu;
import dev.kiso.ninkai.jutsu.JutsuContext;
import dev.kiso.ninkai.jutsu.pack.katon.Suzaku;
import java.util.Comparator;
import java.util.List;
import net.minecraft.util.Mth;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

/**
 * 熔遁・熔岩大入道: 熔岩の池に寝ていた岩の大坊主を起こし、二十五秒のあいだ暴れさせる。
 * 寝起きが悪い。近くの者は拳で叩き潰し、遠くの者には熔岩を吐き、腹を立てすぎると頭の火口から火山弾を噴く。敵がいなければ、うたた寝に戻る。
 * 熔遁でただ一つ、術者が離れて別の事をしていられる術。池から動けないので、間合いの外なら逃げられる。
 */
public final class YouganKyojin extends Jutsu {
    /** 今していること。見た目へ「向き + 360 ×(これ + 8 × 通し番号)」の一つの数で送る */
    public static final int OKIRU = 0, MATI = 1, KOBUSHI_R = 2, KOBUSHI_L = 3, HAKU = 4, FUNKA = 5, NEMURU = 6;
    /** 動きの長さ。見た目のクリップ（tools/nk/content/fx_yoton.py）と同じ */
    private static final int[] LONG = {76, 12, 34, 34, 28, 62, 70};
    /** 拳が着く時 / 吐く時 / 頭から噴く時と間隔 / 欠伸の火の始まりと終わり */
    public static final int HIT = 13, SPIT = 10, BLOW = 26, GAP = 4, YAWN = 46, SHUT = 63;
    /** 体の大きさ（模型 16px あたりのブロック）、池の半径、拳の届く所の真ん中 */
    public static final float SIZE = 2.35F, POOL = 4.4F, REACH = 9.5F;
    private static final int LIFE = 500;
    private static final double SEE = 21;

    public YouganKyojin(Properties p) {
        super(p);
    }

    public static Vec3 way(float yaw) {
        return new Vec3(Mth.sin(yaw * Mth.DEG_TO_RAD), 0, Mth.cos(yaw * Mth.DEG_TO_RAD));
    }

    /** 池。湧き出して丸く溜まり、起きている間は冷えない */
    public static Nagare pool(net.minecraft.world.level.Level level, Vec3 at) {
        Nagare f = new Nagare(at.x, at.z, 9, Nagare.on(level));
        f.cooling = 0.10F;
        return f;
    }

    /** 拳の着く所 */
    public static Vec3 fist(Vec3 at, float yaw, float dist, float s) {
        return at.add(way(yaw).scale(Mth.clamp(dist, REACH - 3.5F, REACH + 1) * s));
    }

    /** 頭の火口と口（体の向きに対して） */
    public static Vec3 crown(Vec3 at, float yaw, float s) {
        return at.add(way(yaw).scale(7.4 * s)).add(0, 4.2 * s, 0);
    }

    public static Vec3 mouth(Vec3 at, float yaw, float s) {
        return at.add(way(yaw).scale(5.4 * s)).add(0, 3.4 * s, 0);
    }

    private static final class Mind {
        int act = OKIRU, age, serial, count, rest;
        float yaw, dist = REACH, anger;
        LivingEntity prey;
        Vec3 spot;
    }

    @Override
    public void execute(JutsuContext ctx) {
        LivingEntity prey = ctx.target(22, 16);
        Vec3 me = ctx.caster.position(), want = prey != null ? prey.position() : ctx.aimGround(18), d = want.subtract(me).multiply(1, 0, 1), f = d.lengthSqr() < 1 ? ctx.forward() : d.normalize();
        // 獲物の向こうに湧いて、挟み撃ちにする
        Vec3 at = want;
        for (double back = prey != null ? 8 : 0; back >= 0; back -= 2) {
            Vec3 g = ctx.ground(want.add(f.scale(back)).add(0, 1, 0), 3, 5);
            if (g != null && (prey == null || Targets.lineOfSight(ctx.level, g.add(0, 2.2, 0), prey)) && Suzaku.headroom(ctx.level, g.add(0, 1, 0), 10) > 5) {
                at = g;
                break;
            }
            if (back < 2) at = ctx.groundOr(want, 2, 8);
        }
        float s = (float) Mth.clamp((Suzaku.headroom(ctx.level, at.add(0, 1, 0), 10) + 1) / 9.5, 0.45, 1);
        Vec3 pool = at, face = want.subtract(at).horizontalDistance() < 1 ? f.scale(-1) : want.subtract(at);
        Mind m = new Mind();
        m.yaw = (float) Math.toDegrees(Math.atan2(face.x, face.z));
        m.prey = prey;
        CutGuard.offer(ctx, 80);
        Terrain.by(ctx).lasting(LIFE + 80).clearPlants(at, POOL + 1.5);
        Terrain.by(ctx).lasting(LIFE + 80).spreadSpeed(0.5F).surface(at, (POOL + 1.6) * s, Terrain.SCORCHED);
        ctx.soundAt(at.add(0, 1, 0), "yoton.yougan_kyojin.waku", 3F, 1F);
        ctx.later(26, () -> ctx.soundAt(pool.add(0, 3, 0), "yoton.yougan_kyojin.okiru", 3.4F, 1F));
        ctx.later(YAWN - 6, () -> ctx.soundAt(pool.add(0, 6, 0), "yoton.yougan_kyojin.akubi", 3.4F, 1F));
        JutsuZone.make(ctx, "yoton/yougan_kyojin/nyudou").cylinder(POOL * s, 3).scale(s).param(pack(m)).color((int) (REACH * 100)).life(LIFE).fade(50)
            .every(10).onHit((z, e) -> {
                // 池に浸かった者を焼き、外へ押し出す
                if (z.age() < 8 || m.act == NEMURU && m.age > 40) return;
                Vec3 out = e.position().subtract(pool).multiply(1, 0, 1);
                z.hit().share(0.06F).from(pool).dir(out.lengthSqr() < 0.1 ? way(m.yaw) : out.normalize()).knockback(0.45).fire(60).silent().noCombo().apply(e);
            }).onTick(z -> think(ctx, z, m, pool, s)).place(at);
    }

    private static float pack(Mind m) {
        return Mth.positiveModulo(m.yaw, 360) + 360 * (m.act + 8 * (m.serial % 64));
    }

    private static void begin(JutsuZone z, Mind m, int act) {
        m.act = act;
        m.age = 0;
        m.serial++;
        z.setColor(Math.round(m.dist * 100));
        z.setParam(pack(m));
    }

    private static void think(JutsuContext ctx, JutsuZone z, Mind m, Vec3 at, float s) {
        int t = z.age();
        boolean gone = !ctx.caster.isAlive() || ctx.caster.isRemoved() || ctx.caster.level() != z.level();
        if (m.act != NEMURU && (gone || t > LIFE - LONG[NEMURU] - 2 && (m.act == MATI || t > LIFE - 40))) {
            begin(z, m, NEMURU);
            ctx.soundAt(at.add(0, 4, 0), "yoton.yougan_kyojin.nemuru", 2.6F, 1F);
        }
        m.age++;
        switch (m.act) {
            case OKIRU -> wake(ctx, m, at, s);
            case MATI -> idle(ctx, z, m, at, s);
            case KOBUSHI_R, KOBUSHI_L -> fist(ctx, z, m, at, s);
            case HAKU -> spit(ctx, z, m, at, s);
            case FUNKA -> blow(ctx, m, at, s);
            default -> {
                if (m.age >= LONG[NEMURU]) z.finish();
                return;
            }
        }
        if (m.act != MATI && m.age >= LONG[m.act]) {
            m.rest = m.act == FUNKA ? 26 : 5 + ctx.random.nextInt(7);
            begin(z, m, MATI);
        }
    }

    private static void wake(JutsuContext ctx, Mind m, Vec3 at, float s) {
        if (m.age == 28) {
            // 体を引き抜く。池の縁に居た者は飛沫ごと放り出される
            for (LivingEntity e : ctx.enemies(at.add(0, 1.5, 0), 6.5 * s)) {
                Vec3 out = e.position().subtract(at).multiply(1, 0, 1);
                Hit.of(ctx).share(0.34F).from(at).dir(out.lengthSqr() < 0.1 ? way(m.yaw) : out.normalize()).knockback(0.8).launch(0.75).fire(80).heavy().hitstop(4).apply(e);
            }
        }
        if (m.age == 66) {
            // 睨む。起こしたのはお前かと
            for (LivingEntity e : ctx.enemies(at.add(way(m.yaw).scale(8)).add(0, 1.5, 0), 11)) e.addEffect(new net.minecraft.world.effect.MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 36, 2, false, false), ctx.caster);
        }
    }

    private static void idle(JutsuContext ctx, JutsuZone z, Mind m, Vec3 at, float s) {
        if (m.age % 90 == 50 && look(ctx, m, at) == null) ctx.soundAt(at.add(0, 5, 0), "yoton.yougan_kyojin.ibiki", 1.8F, 1F);
        if (m.age % 90 == 68 && look(ctx, m, at) == null) ctx.soundAt(at.add(0, 5, 0), "yoton.yougan_kyojin.chouchin", 1.6F, 1F);
        if (m.age < m.rest) return;
        LivingEntity e = look(ctx, m, at);
        if (e == null) return;
        Vec3 d = e.position().add(e.getDeltaMovement().multiply(6, 0, 6)).subtract(at);
        float want = (float) Math.toDegrees(Math.atan2(d.x, d.z)), off = Mth.wrapDegrees(want - m.yaw);
        m.yaw += Mth.clamp(off, -9, 9);
        z.setParam(pack(m));
        if (Math.abs(off) > 24) return;
        m.dist = (float) d.horizontalDistance() / s;
        m.count++;
        m.anger += 1 + 0.35F * Math.max(0, ctx.enemies(at, SEE).size() - 1);
        int act = m.anger >= 5.5F ? FUNKA : m.dist < REACH + 2.5F && Math.abs(d.y) < 4 ? m.count % 2 == 0 ? KOBUSHI_L : KOBUSHI_R : HAKU;
        if (act == FUNKA) {
            m.anger = 0;
            ctx.soundAt(at.add(0, 5, 0), "yoton.yougan_kyojin.ikari", 3F, 1F);
        } else if (act == HAKU) ctx.soundAt(at.add(0, 5, 0), "yoton.yougan_kyojin.haku", 2.6F, 0.96F + 0.08F * ctx.random.nextFloat());
        else ctx.soundAt(at.add(0, 5, 0), "yoton.yougan_kyojin.furu", 2.2F, 0.94F + 0.12F * ctx.random.nextFloat());
        begin(z, m, act);
    }

    /** いちばん近い敵。見える者を優先する */
    private static LivingEntity look(JutsuContext ctx, Mind m, Vec3 at) {
        List<LivingEntity> l = ctx.enemies(at.add(0, 2, 0), SEE);
        if (m.prey != null && m.prey.isAlive() && l.contains(m.prey) && m.count % 3 != 2) return m.prey;
        return l.stream().filter(e -> Targets.lineOfSight(ctx.level, at.add(0, 5, 0), e)).min(Comparator.comparingDouble(e -> e.distanceToSqr(at))).orElse(null);
    }

    private static void turn(JutsuZone z, Mind m, Vec3 at, float most) {
        if (m.prey == null && m.spot == null) return;
        Vec3 d = (m.spot != null ? m.spot : m.prey.position()).subtract(at);
        m.yaw += Mth.clamp(Mth.wrapDegrees((float) Math.toDegrees(Math.atan2(d.x, d.z)) - m.yaw), -most, most);
        z.setParam(pack(m));
    }

    private static void fist(JutsuContext ctx, JutsuZone z, Mind m, Vec3 at, float s) {
        if (m.age < 9) {
            LivingEntity e = look(ctx, m, at);
            if (e != null) {
                m.spot = e.position();
                m.dist = (float) m.spot.subtract(at).horizontalDistance() / s;
                z.setColor(Math.round(m.dist * 100));
                turn(z, m, at, 5);
            }
        }
        if (m.age != HIT) return;
        m.spot = null;
        Vec3 p = ctx.groundOr(fist(at, m.yaw, m.dist, s).add(0, 2, 0), 2, 6);
        ctx.soundAt(p, "yoton.yougan_kyojin.kobushi", 3F, 0.94F + 0.1F * ctx.random.nextFloat());
        for (LivingEntity e : ctx.enemies(p.add(0, 1, 0), 3.8 * s)) {
            Vec3 out = e.position().subtract(p).multiply(1, 0, 1);
            boolean core = out.length() < 1.9 * s;
            Hit.of(ctx).share(core ? 0.55F : 0.34F).from(p).dir(out.lengthSqr() < 0.1 ? way(m.yaw) : out.normalize()).knockback(core ? 0.3 : 0.9).launch(core ? 0.25 : 0.6).fire(70).heavy().hitstop(core ? 6 : 4).apply(e);
        }
        if (p.distanceTo(ctx.caster.position()) > 4) Terrain.by(ctx).lasting(400).lining(Terrain.MOLTEN).debris(16, 0.55F).crater(p, 2.4 * s, 1.2 * s);
        Terrain.by(ctx).lasting(400).debris(6, 0.4F).noRim().spreadSpeed(2).rift(List.of(p.add(way(m.yaw).scale(2 * s)), p.add(way(m.yaw + 9).scale(4.4 * s)), p.add(way(m.yaw - 6).scale(7 * s))), 1.2, 1.4);
    }

    private static void spit(JutsuContext ctx, JutsuZone z, Mind m, Vec3 at, float s) {
        LivingEntity e = look(ctx, m, at);
        if (m.age < SPIT && e != null) {
            m.spot = e.position();
            turn(z, m, at, 6);
        }
        if (m.age != SPIT) return;
        Vec3 from = mouth(at, m.yaw, s), aim = m.spot != null ? m.spot : at.add(way(m.yaw).scale(12));
        m.spot = null;
        for (int i = -1; i <= 1; i++) {
            double far = aim.subtract(from).horizontalDistance();
            int fly = 9 + (int) (far * 0.55) + Math.abs(i) * 2;
            Vec3 lead = e == null ? Vec3.ZERO : e.getDeltaMovement().multiply(fly, 0, fly);
            throwOne(ctx, from, aim.add(lead).add(way(m.yaw + 90).scale(i * 2.6)), 1.2F + 0.12F * (float) far, fly, i == 0 ? 1.15F : 0.75F, i == 0 ? 0.30F : 0.18F);
        }
    }

    private static void blow(JutsuContext ctx, Mind m, Vec3 at, float s) {
        // 二度の地団駄
        if (m.age == 9 || m.age == 16) {
            ctx.soundAt(at.add(way(m.yaw).scale(6 * s)), "yoton.yougan_kyojin.jidanda", 2.4F, m.age == 9 ? 1F : 0.92F);
            for (LivingEntity e : ctx.enemies(at.add(way(m.yaw).scale(5 * s)).add(0, 1, 0), 6.5 * s)) Hit.of(ctx).share(0.12F).from(at).knockback(0.4).launch(0.42).heavy().hitstop(2).apply(e);
        }
        if (m.age == BLOW - 1) ctx.soundAt(crown(at, m.yaw, s), "yoton.yougan_kyojin.funka", 3.6F, 1F);
        int k = m.age - BLOW;
        if (k < 0 || k % GAP != 0 || k / GAP >= 6) return;
        List<LivingEntity> foes = ctx.enemies(at.add(0, 2, 0), SEE + 4);
        Vec3 from = crown(at, m.yaw, s), to;
        int n = k / GAP;
        if (!foes.isEmpty() && n % 3 != 2) {
            LivingEntity e = foes.get(n % foes.size());
            to = e.position().add(e.getDeltaMovement().multiply(12, 0, 12));
        } else to = at.add(way(m.yaw + (ctx.random.nextFloat() - 0.5F) * 130).scale(8 + 9 * ctx.random.nextDouble()));
        float far = (float) to.subtract(from).horizontalDistance();
        throwOne(ctx, from, to, 6 + 0.25F * far, 20 + (int) (far * 0.4), 0.8F + 0.4F * ctx.random.nextFloat(), 0.24F);
    }

    private static void throwOne(JutsuContext ctx, Vec3 from, Vec3 to, float high, int fly, float big, float share) {
        Vec3 g = ctx.ground(to.add(0, 2.5, 0), 5, 12);
        if (g == null) return;
        Dan.hurl(ctx, from, g, high, fly, big, () -> {
            ctx.soundAt(g, "yoton.yougan_kyojin.chakudan", 2F, 1.15F - 0.15F * big + 0.1F * ctx.random.nextFloat());
            for (LivingEntity e : ctx.enemies(g.add(0, 0.7, 0), 1.7 + 0.9 * big)) {
                if (Targets.lineOfSight(ctx.level, g.add(0, 1.4, 0), e)) Hit.of(ctx).share(share).from(g).knockback(0.5).launch(0.35).fire(80).heavy().hitstop(3).apply(e);
            }
            // 残った熔岩だまり
            ctx.every(10, 12, i -> {
                for (LivingEntity e : ctx.enemies(g.add(0, 0.4, 0), 1.1 + 0.7 * big)) Hit.of(ctx).share(0.03F).every("nyudou_damari", 11).from(g).knockback(0).fire(50).silent().noCombo().apply(e);
            });
        });
    }
}
