package dev.kiso.ninkai.jutsu.pack.doton;

import dev.kiso.ninkai.combat.Hit;
import dev.kiso.ninkai.combat.Targets;
import dev.kiso.ninkai.combat.entity.JutsuZone;
import dev.kiso.ninkai.combat.terrain.Terrain;
import dev.kiso.ninkai.jutsu.Jutsu;
import dev.kiso.ninkai.jutsu.JutsuContext;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.phys.Vec3;

/**
 * 土遁・土俵 四股踏み: 術者のまわりに俵を埋めた円い土俵が盛り上がり、四股を三度踏む。中の敵はそのたびに跳ね上がる。
 * 中の敵は歩いては出られず、外の敵は入れない。術者に打たれた敵だけが大きく飛び、俵の外へ出れば負け（大きな追加の痛みと勝ち名乗り）。
 * 使いどころ: 一対一に持ち込み、体術で押し出す。
 */
public final class Dohyou extends Jutsu {
    /** 勝負の輪の半径 / 土俵の高さ */
    public static final double R = 6, HIGH = 1;
    /** 盛り上がる / 塩をまく / 四股を踏み下ろす tick */
    public static final int RISE = 9, SALT = 10;
    public static final int[] SHIKO = {24, 40, 56};
    public static final int LIFE = 220, FADE = 24;
    /** 打たれてからこの間に俵を越えたら、押し出し */
    private static final int FLY = 16;

    public Dohyou(Properties p) {
        super(p);
    }

    /** 土俵の上の一人 */
    private static final class Rikishi {
        int hurt, fly = -99, push = -99;
    }

    /** 勝負の様子 */
    private static final class Shoubu {
        final Map<Integer, Rikishi> in = new HashMap<>();
        boolean began, done;
        int stomp = -9;
    }

    @Override
    public void execute(JutsuContext ctx) {
        Vec3 c = ctx.groundOr(ctx.caster.position(), 1, 5);
        ctx.anim("jutsu_dohyou");
        ctx.sound("doton.dohyou.agaru", 2.2F, 1F);
        raise(ctx, c);
        JutsuZone zone = JutsuZone.make(ctx, "doton/dohyou/ba").cylinder((float) R, 5).param(0).life(LIFE).fade(FADE).place(c);
        Shoubu s = new Shoubu();
        Vec3 top = c.add(0, HIGH, 0);
        ctx.later(SALT, () -> ctx.sound("doton.dohyou.shio", 1.1F, 1F));
        for (int i = 0; i < SHIKO.length; i++) {
            int k = i;
            ctx.later(SHIKO[i], () -> {
                if (zone.isRemoved() || flat(ctx.caster.position(), c) > R + 0.6) return;
                s.stomp = zone.age();
                ctx.sound("doton.dohyou.shiko", 2.6F, 1F - 0.05F * k);
                ctx.fx("shiko", top).entity(ctx.caster).dir(ctx.forward()).params(k).range(80).send();
                for (LivingEntity e : ctx.enemies(top.add(0, 1.5, 0), R + 2)) {
                    if (flat(e.position(), c) > R + 0.3 || e.getY() > top.y + 2.2) continue;
                    // 押し出しと紛れないよう、真上へだけ跳ねる
                    Hit.of(ctx).share(0.17F).from(top).knockback(0).launch(0.62 + 0.08 * k).hitstop(k == 2 ? 3 : 1).apply(e);
                }
            });
        }
        ctx.every(LIFE, t -> {
            if (zone.isRemoved() || zone.ending()) return;
            for (LivingEntity e : ctx.enemies(top.add(0, 1.5, 0), R + 5)) match(ctx, s, e, c, top, t);
            // いなくなった者（倒れた・跳んで消えた）は土俵から下ろす
            s.in.keySet().removeIf(id -> !(ctx.level.getEntity(id) instanceof LivingEntity e) || !e.isAlive() || flat(e.position(), c) > R + 4);
            s.began |= !s.in.isEmpty();
            if (s.began && s.in.isEmpty() && !s.done && t > SHIKO[2]) {
                s.done = true;
                // 勝負あり。幕が上がり、土俵は残る
                zone.setParam(1);
            }
        });
    }

    private static double flat(Vec3 a, Vec3 c) {
        return Math.hypot(a.x - c.x, a.z - c.z);
    }

    private static void match(JutsuContext ctx, Shoubu s, LivingEntity e, Vec3 c, Vec3 top, int t) {
        Vec3 d = e.position().subtract(c).multiply(1, 0, 1);
        double r = d.length(), half = e.getBbWidth() * 0.5;
        if (e.getY() < c.y - 2 || e.getY() > c.y + 9) return;
        Vec3 o = r < 0.05 ? ctx.forward() : d.scale(1 / r), v = e.getDeltaMovement();
        if (t <= RISE && r < R - 0.1) s.in.computeIfAbsent(e.getId(), i -> new Rikishi());
        Rikishi k = s.in.get(e.getId());
        if (k == null) {
            // 外の者は入れない
            if (!s.done && t > RISE && r < R + 0.4 + half) move(e, o.x * 0.30, Math.max(v.y, 0.04), o.z * 0.30);
            return;
        }
        boolean struck = e.hurtTime > k.hurt && e.getLastHurtByMob() == ctx.caster && t - s.stomp > 3 && t > RISE;
        k.hurt = e.hurtTime;
        if (struck) {
            double give = 1 - Mth.clamp(e.getAttributeValue(Attributes.KNOCKBACK_RESISTANCE), 0, 1);
            Vec3 way = e.position().subtract(ctx.caster.position()).multiply(1, 0, 1);
            way = way.lengthSqr() < 0.01 ? o : way.normalize();
            k.fly = t;
            move(e, v.x + way.x * 0.62 * give, Math.max(v.y, 0.30 * give), v.z + way.z * 0.62 * give);
            return;
        }
        boolean flying = t - k.fly < FLY;
        if (r > R + 0.15 && flying) {
            s.in.remove(e.getId());
            out(ctx, e, c.add(o.scale(R)).add(0, HIGH, 0), o);
            return;
        }
        double way = v.x * o.x + v.z * o.z;
        if (flying || r < R - 0.35 - half) return;
        // 俵に足が掛かって、残る
        if (r > R - half || way > 0.02) move(e, v.x - o.x * (Math.max(0, way) + (r > R - half ? 0.22 : 0.05)), v.y, v.z - o.z * (Math.max(0, way) + (r > R - half ? 0.22 : 0.05)));
        if (t - k.push > 14 && way > 0.03) {
            k.push = t;
            Vec3 p = c.add(o.scale(R)).add(0, HIGH, 0);
            ctx.fx("nokoru", p).dir(o).range(32).send();
            ctx.soundAt(p, "doton.dohyou.nokoru", 0.9F, 0.9F + ctx.random.nextFloat() * 0.2F);
        }
    }

    private static void move(LivingEntity e, double x, double y, double z) {
        e.setDeltaMovement(x, y, z);
        e.hurtMarked = true;
    }

    /** 押し出し。俵を越えた所でもう一度、大きく飛ばす */
    private static void out(JutsuContext ctx, LivingEntity e, Vec3 at, Vec3 o) {
        Hit.of(ctx).share(0.5F).from(at.subtract(o)).dir(o).knockback(1.1).launch(0.5).heavy().unblockable().hitstop(5).apply(e);
        ctx.soundAt(at, "doton.dohyou.nanori", 2.6F, 1F);
        ctx.fx("nanori", at).entity(ctx.caster).dir(o).range(80).send();
    }

    /** 土俵の土。まわりより 1 ブロック高い、平らな円い台 */
    private static void raise(JutsuContext ctx, Vec3 c) {
        List<Terrain.Post> posts = new ArrayList<>();
        int y0 = Mth.floor(c.y + 0.01), m = Mth.ceil(R);
        for (int i = -m; i <= m; i++) for (int j = -m; j <= m; j++) {
            double x = Mth.floor(c.x) + i + 0.5, z = Mth.floor(c.z) + j + 0.5, r = Math.hypot(x - c.x, z - c.z);
            if (r > 5.7) continue;
            double g = Targets.groundY(ctx.level, x, c.y + 0.6, z, 2, 4);
            if (Double.isNaN(g)) continue;
            int h = y0 + 1 - Mth.floor(g + 0.01);
            if (h > 0) posts.add(new Terrain.Post(BlockPos.containing(x, g - 0.05, z), Math.min(h, 4), (int) (r * 0.35)));
        }
        Terrain.by(ctx).clearPlants(c, 7.5);
        if (!posts.isEmpty()) Terrain.by(ctx).lasting(LIFE + 6).debris(8, 0.4F).rise(6, 0).raise(posts, Terrain::ground);
    }
}
