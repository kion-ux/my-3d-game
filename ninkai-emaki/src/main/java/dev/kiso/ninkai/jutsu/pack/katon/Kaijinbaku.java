package dev.kiso.ninkai.jutsu.pack.katon;

import dev.kiso.ninkai.combat.Hit;
import dev.kiso.ninkai.combat.Targets;
import dev.kiso.ninkai.combat.entity.JutsuEntity;
import dev.kiso.ninkai.combat.entity.JutsuZone;
import dev.kiso.ninkai.combat.terrain.Terrain;
import dev.kiso.ninkai.jutsu.Jutsu;
import dev.kiso.ninkai.jutsu.JutsuContext;
import dev.kiso.ninkai.jutsu.School;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

/**
 * 火遁・灰燼爆: 熱い灰の雲で包んで目と足を奪い、左クリックの火打ちで雲ごと連鎖爆発させる。
 * 雲は火に触れると自分から爆ぜる。燃えている相手を包む、ほかの火遁を撃ち込む、で追撃を待たずに起爆できる。
 */
public final class Kaijinbaku extends Jutsu {
    private static final float RADIUS = 4.6F, HEIGHT = 2.8F;
    private static final int LIFE = 150, GROW = 12, FUSE = 8;

    private static final class Cloud {
        JutsuZone zone;
        boolean lit;
    }

    public Kaijinbaku(Properties p) {
        super(p);
    }

    @Override
    public FollowUp followUp() {
        return new FollowUp("jutsu.ninkai.katon.kaijinbaku.follow", 8, 130, ctx -> ignite(ctx, true));
    }

    @Override
    public void execute(JutsuContext ctx) {
        Vec3 at = center(ctx);
        Cloud c = ctx.data(Cloud.class, Cloud::new);
        c.lit = false;
        c.zone = JutsuZone.make(ctx, "katon/kaijinbaku/cloud").cylinder(RADIUS, HEIGHT).grow(0.3F, GROW).life(LIFE).fade(44).delay(3).every(10)
            .onTick(z -> {
                if (z.age() == 10) ctx.sound("katon.kaijinbaku.settle", 0.9F, 1F);
                if (z.age() > GROW && !c.lit && z.age() % 2 == 0 && touchedByFire(z)) ignite(ctx, false);
            })
            .onHit((z, t) -> { if (!c.lit) smother(z, t); }).onEnd(z -> { if (!c.lit) ctx.closeFollowUp(); }).place(at);
        ctx.sound("katon.kaijinbaku.breath", 1.4F, 1F);
        // 術者がプレイヤーでなければ、包み終えたところで自分から火を入れる
        if (ctx.player() == null) ctx.later(30, () -> ignite(ctx, true));
    }

    /** 雲の中心。6.6先まで足元をたどり、壁や崖の手前で止める */
    private static Vec3 center(JutsuContext ctx) {
        Vec3 f = ctx.forward(), base = ctx.caster.position(), best = base.add(f.scale(1.5));
        double y = base.y;
        for (double d = 1.5; d <= 6.6; d += 0.85) {
            Vec3 p = base.add(f.scale(d)), g = ctx.surface(new Vec3(p.x, y + 0.4, p.z), 1.6, 4);
            if (g == null || !Targets.clear(ctx.level, ctx.eye(), g.add(0, 1.3, 0), ctx.caster)) break;
            best = g;
            y = g.y;
        }
        return best;
    }

    /** 灰が目と喉をふさぐ。獣や魔物は相手を見失う */
    private static void smother(JutsuZone z, LivingEntity t) {
        z.hit().share(0.05F).silent().noCombo().effect(MobEffects.MOVEMENT_SLOWDOWN, 30, 2).effect(MobEffects.BLINDNESS, 40).apply(t);
        if (t instanceof Mob m && t.getMaxHealth() < 100) m.setTarget(null);
    }

    private static boolean touchedByFire(JutsuZone z) {
        for (LivingEntity t : z.level().getEntitiesOfClass(LivingEntity.class, z.getBoundingBox().inflate(RADIUS, HEIGHT, RADIUS), t -> t.isAlive() && t.isOnFire() && z.contains(t.position().add(0, 0.5, 0)))) {
            if (!(t instanceof Player p && p.isCreative())) return true;
        }
        for (JutsuEntity j : List.copyOf(JutsuEntity.all(z.level()))) {
            if (j != z && !(j instanceof JutsuZone) && j.school() == School.KATON && z.contains(j.position())) return true;
        }
        return false;
    }

    /** 火を入れる。struck=歯を鳴らして火花を飛ばした（追撃）、false=雲が火に触れた */
    private static void ignite(JutsuContext ctx, boolean struck) {
        Cloud c = ctx.data(Cloud.class);
        if (c == null || c.lit || c.zone == null || c.zone.isRemoved() || c.zone.ending()) return;
        c.lit = true;
        ctx.closeFollowUp();
        JutsuZone z = c.zone;
        Vec3 mid = z.position();
        int fly = struck ? 3 : 0;
        if (struck) {
            ctx.sound("katon.kaijinbaku.flint", 1.5F, 1F);
            ctx.fxOn("flint").pos(ctx.mouth()).dir(ctx.look()).target(mid.add(0, 1.1, 0)).send();
        }
        ctx.later(Math.max(1, fly), () -> {
            if (z.isRemoved()) return;
            z.setParam(1);
            z.setLife(z.age() + 62);
            ctx.soundAt(mid, "katon.kaijinbaku.fuse", 1.6F, 1F);
        });
        Map<Integer, Integer> hits = new HashMap<>();
        Vec3 from = ctx.caster.position(), f = new Vec3(mid.x - from.x, 0, mid.z - from.z);
        f = f.lengthSqr() < 0.01 ? ctx.forward() : f.normalize();
        // 手前から奥へ。真ん中が一番大きい
        for (int i = 0; i < 7; i++) {
            double a = Math.toRadians(30 + 60 * i), r = i == 6 ? 0 : 2.7;
            Vec3 off = f.scale(-Math.cos(a) * r).add(new Vec3(-f.z, 0, f.x).scale(Math.sin(a) * r));
            Vec3 at = ctx.groundOr(mid.add(off).add(0, 1, 0), 1.5, 3);
            boolean core = i == 6;
            int when = fly + FUSE + (int) Math.round((off.dot(f) + 2.7) * 1.25) + (core ? 2 : i % 2);
            ctx.later(when, () -> blast(ctx, z, at, core, hits));
        }
    }

    private static void blast(JutsuContext ctx, JutsuZone z, Vec3 at, boolean core, Map<Integer, Integer> hits) {
        ctx.fx("blast", at).dir(ctx.forward()).scale(core ? 1.35F : 0.85F).params(core ? 1 : 0).range(112).send();
        ctx.soundAt(at, core ? "katon.kaijinbaku.core" : "katon.kaijinbaku.blast", core ? 2.4F : 1.5F, core ? 1F : 0.92F + 0.16F * ctx.random.nextFloat());
        for (LivingEntity t : ctx.enemies(at.add(0, 0.9, 0), core ? 3.6 : 2.4)) {
            int n = hits.merge(t.getId(), 1, Integer::sum);
            if (n > 3) continue;
            Hit h = Hit.of(ctx).share(n == 1 ? 0.8F : 0.3F).from(at.subtract(0, 0.6, 0)).knockback(core ? 0.9 : 0.35).launch(core ? 0.7 : 0.32).fire(100);
            (n == 1 || core ? h.heavy() : h).apply(t);
        }
        Terrain ground = Terrain.by(ctx);
        ground.clearPlants(at, 2);
        ground.surface(at, core ? 2.2 : 1.6, Terrain.ASH);
        if (!core) ground.ignite(at, 1.2, 0.10F);
    }
}
