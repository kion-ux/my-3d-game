package dev.kiso.ninkai.jutsu.pack.futon;

import dev.kiso.ninkai.anim.NkAnim;
import dev.kiso.ninkai.combat.Boss;
import dev.kiso.ninkai.combat.Hit;
import dev.kiso.ninkai.combat.entity.JutsuZone;
import dev.kiso.ninkai.combat.terrain.Terrain;
import dev.kiso.ninkai.fx.CutGuard;
import dev.kiso.ninkai.jutsu.Jutsu;
import dev.kiso.ninkai.jutsu.JutsuContext;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/**
 * 風遁・天昇大竜巻: 天気が一匹の生き物になる。雲の天井が漏斗になって引き降ろされ、地の砂と触れ合った瞬間に柱が立つ。
 * 柱は10秒生き、術者の見る方へゆっくり歩く。吸い寄せ、巻き上げ、最後は根元から崩れて、運んだ物がすべて降ってくる。
 * 時刻は放ってからの tick。見た目（TatsumakiFx）も同じ数字で動く。
 */
public final class TenshouTatsumaki extends Jutsu {
    /** 天と地が触れる / 術者の見る方へ歩き始める / 崩れ始める / 崩れ切って静まる */
    public static final int FURE = 38, ARUKU = 140, KUZURE = FURE + 200, NAGORI = 84;
    /** 巻き上げる半径と、吸い寄せる半径 */
    public static final float MAKU = 9F, SUU = 21F, TAKASA = 46F;

    public TenshouTatsumaki(Properties p) {
        super(p);
    }

    @Override
    public void execute(JutsuContext ctx) {
        Vec3 aim = ctx.aimGround(38), foot = ctx.groundOr(ctx.caster.position(), 1, 4), f = ctx.forward();
        // 狙った相手がいれば、その足もとへ降ろす
        LivingEntity foe = ctx.target(38);
        if (foe != null) aim = foe.position();
        Vec3 flat = aim == null ? f.scale(18) : aim.subtract(foot).multiply(1, 0, 1);
        if (flat.lengthSqr() > 0.5) f = flat.normalize();
        // 術者が柱に呑まれない所まで離す
        Vec3 at = ctx.groundOr(foot.add(f.scale(Mth.clamp(flat.length() + (foe == null ? 0 : 2), 15, 38))).add(0, aim == null ? 0 : Mth.clamp(aim.y - foot.y, -10, 10), 0), 6, 16);
        HitResult roof = ctx.level.clip(new ClipContext(at.add(0, 1, 0), at.add(0, TAKASA + 6, 0), ClipContext.Block.VISUAL, ClipContext.Fluid.NONE, ctx.caster));
        float h = roof.getType() == HitResult.Type.MISS ? TAKASA : (float) Mth.clamp(roof.getLocation().y - at.y - 1, 6, TAKASA);
        CutGuard.offer(ctx, ARUKU + 6);
        ctx.fxOn("yobi").pos(foot).dir(f).target(at).params(h).range(220).send();
        ctx.anim("tatsu_yobi");
        ctx.sound("futon.tenshou_tatsumaki.yobi", 2.2F, 1F);
        Set<Integer> held = new HashSet<>();
        Vec3 way = f;
        JutsuZone.make(ctx, "futon/tenshou_tatsumaki/hashira").cylinder(MAKU, Math.min(26, h - 1)).delay(FURE).life(KUZURE).fade(NAGORI).followGround().param(h).every(9)
            .onTick(z -> tick(ctx, z, held, way))
            .onHit((z, t) -> {
                if (z.age() > FURE + 6) z.hit().share(0.052F).silent().from(z.position()).knockback(0).hitstop(0).hitstun(14).apply(t);
            })
            .onEnd(z -> crumble(ctx, z, held)).place(at);
    }

    private static void tick(JutsuContext ctx, JutsuZone z, Set<Integer> held, Vec3 way) {
        Vec3 c = z.position();
        int t = z.age();
        if (t < 14 || z.ending()) return;
        boolean stands = t >= FURE;
        if (t == FURE) touch(ctx, z, way);
        // 天井が降りてくる間から、地の物は渦の方へ引かれる
        double pull = stands ? 1 : 0.35 * (t - 14) / (FURE - 14.0);
        for (LivingEntity e : ctx.enemies(c.add(0, 2, 0), SUU)) {
            double dx = e.getX() - c.x, dz = e.getZ() - c.z, r = Math.max(0.4, Math.sqrt(dx * dx + dz * dz));
            boolean boss = Boss.is(e);
            if (!stands || r > MAKU || boss) {
                double k = pull * (boss ? 0.05 : 0.14) * (1 - 0.6 * r / SUU);
                e.setDeltaMovement(e.getDeltaMovement().multiply(0.82, 1, 0.82).add(-dx / r * k - dz / r * k * 0.8, 0, -dz / r * k + dx / r * k * 0.8));
                e.hurtMarked = true;
            } else lift(z, e, held, dx, dz, r, t);
        }
        if (stands) for (ItemEntity i : z.level().getEntitiesOfClass(ItemEntity.class, new AABB(c, c).inflate(MAKU, 1, MAKU).expandTowards(0, 14, 0))) spin(i, c, 0.6, 5, 7);
        if (stands && t % 8 == 0) Terrain.by(ctx).clearPlants(c, 11);
        if (stands && t % 26 == 0 && t < KUZURE - 20) Terrain.by(ctx).strength(1.2F).debris(9, 0.7F).noRim().crater(c, 3.4, 1.1);
        // 立ち上がりの場面が済んだら、術者の見る方へ歩く
        if (t > ARUKU && t % 4 == 0) {
            LivingEntity o = z.owner();
            if (o == null || !o.isAlive()) return;
            Vec3 to = ctx.aimGround(46);
            Vec3 d = to == null ? Vec3.ZERO : to.subtract(c).multiply(1, 0, 1);
            Vec3 want = d.length() < 2 ? Vec3.ZERO : d.normalize().scale(0.16);
            // 術者自身は踏まない
            Vec3 near = c.subtract(o.position()).multiply(1, 0, 1);
            if (near.length() < 12 && want.dot(near) < 0) want = near.normalize().scale(0.10);
            z.setVelocity(z.velocity().lerp(want, 0.25));
        }
    }

    /** 1体ごとに違う高さと半径の輪で回す。捕まった順に、ゆっくり昇っていく */
    private static void lift(JutsuZone z, LivingEntity e, Set<Integer> held, double dx, double dz, double r, int t) {
        if (held.add(e.getId())) NkAnim.play(e, "kirimomi");
        double n = Mth.frac(e.getId() * 0.618034), top = Math.min(z.height() - 3, 6 + 11 * n);
        spin(e, z.position(), 0.95, 4.6 + 2.6 * n, top + 1.6 * Math.sin(t * 0.07 + n * 9));
    }

    private static void spin(Entity e, Vec3 c, double speed, double ring, double high) {
        double dx = e.getX() - c.x, dz = e.getZ() - c.z, r = Math.max(0.3, Math.sqrt(dx * dx + dz * dz)), h = e.getY() - c.y;
        double in = Mth.clamp((ring - r) * 0.25, -0.6, 0.6), up = Mth.clamp((high - h) * 0.10, -0.3, 0.42), s = speed * Math.min(1, 0.45 + r / ring * 0.55);
        e.setDeltaMovement(new Vec3(-dz / r * s + dx / r * (in - s * s / (2 * r)), up, dx / r * s + dz / r * (in - s * s / (2 * r))));
        e.hurtMarked = true;
        e.resetFallDistance();
    }

    /** 天と地が触れた */
    private static void touch(JutsuContext ctx, JutsuZone z, Vec3 way) {
        Vec3 c = z.position();
        ctx.soundAt(c.add(0, 8, 0), "futon.tenshou_tatsumaki.fureru", 6F, 1F);
        for (LivingEntity e : ctx.enemies(c.add(0, 1, 0), 12)) Hit.of(ctx).share(0.26F).heavy().from(c).knockback(0).launch(0.5).hitstop(0).apply(e);
        Terrain.by(ctx).strength(6F).debris(40, 1.0F).crater(c, 5.5, 2.2);
        // 地に残る渦の傷
        for (int k = 0; k < 5; k++) {
            List<Vec3> path = new ArrayList<>();
            for (int i = 0; i < 15; i++) {
                double r = 5 + i * 0.85, a = k * Math.PI * 2 / 5 + i * 0.17;
                Vec3 g = ctx.ground(c.add(Math.cos(a) * r, 0, Math.sin(a) * r), 4, 6);
                if (g == null) break;
                path.add(g);
            }
            if (path.size() > 3) Terrain.by(ctx).strength(3F).delay(3).debris(8, 0.9F).spreadSpeed(1.6).noRim().rift(path, 1.4, 1.3);
        }
    }

    /** 根元から崩れる。支えを失った者は、外へ放り出されて落ちる */
    private static void crumble(JutsuContext ctx, JutsuZone z, Set<Integer> held) {
        Vec3 c = z.position();
        ctx.soundAt(c.add(0, 6, 0), "futon.tenshou_tatsumaki.kuzure", 5F, 1F);
        z.setVelocity(Vec3.ZERO);
        for (LivingEntity e : z.inside()) {
            int wait = (int) Mth.clamp((e.getY() - c.y) * 0.9, 0, 18);
            ctx.detached(wait, 1, 1, i -> {
                if (!e.isAlive()) return;
                NkAnim.stop(e, "kirimomi");
                Vec3 out = e.position().subtract(c).multiply(1, 0, 1);
                Hit.of(ctx).share(0.42F).heavy().from(c).dir(out.lengthSqr() < 0.1 ? ctx.forward() : out.normalize()).knockback(1.5).launch(0.1).hitstop(0).apply(e);
                // 高さの分は術の威力に入っているので、落ちた痛みは軽くする
                e.fallDistance = -9;
            });
        }
        held.clear();
    }
}
