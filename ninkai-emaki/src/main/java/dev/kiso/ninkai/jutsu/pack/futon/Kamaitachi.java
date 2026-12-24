package dev.kiso.ninkai.jutsu.pack.futon;

import dev.kiso.ninkai.combat.Hit;
import dev.kiso.ninkai.combat.Targets;
import dev.kiso.ninkai.combat.entity.JutsuProjectile;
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
import net.minecraft.world.phys.Vec3;

/**
 * 風遁・鎌鼬: 腕の一振りごとに一枚、傾きの違う三日月の刃を放つ。相手を貫き、草花・葉・蜘蛛の巣を刈って進む。
 * 言い伝えのとおり、一匹目は転ばせ、二匹目は斬り、三匹目は薬を塗る。三枚とも当てると、忘れた頃に傷が開く。
 */
public final class Kamaitachi extends Jutsu {
    /** 刃の傾き（度）。横 → 斜め → 縦 */
    public static final float[] TILT = {-8, -48, 88};
    private static final int[] AT = {1, 4, 8};
    private static final float[] VEER = {17, -17, 0};

    private static final class Wounds {
        final Map<Integer, Integer> cuts = new HashMap<>();
    }

    public Kamaitachi(Properties p) {
        super(p);
    }

    @Override
    public void execute(JutsuContext ctx) {
        Wounds w = ctx.data(Wounds.class, Wounds::new);
        ctx.anim("kamaitachi");
        for (int i = 0; i < 3; i++) {
            int k = i;
            ctx.later(AT[i], () -> loose(ctx, w, k));
        }
    }

    private static void loose(JutsuContext ctx, Wounds w, int k) {
        Vec3 from = ctx.center().add(ctx.forward().scale(0.7)).add(0, 0.15, 0), aim = ctx.aim(24), f = aim.subtract(from).normalize();
        Vec3 dir = f.yRot(VEER[k] * Mth.DEG_TO_RAD).add(0, k == 2 ? 0.16 : 0, 0).normalize();
        ctx.fxOn("swing").pos(from).dir(f).params(TILT[k], k == 1 ? -1 : 1).send();
        ctx.sound("futon.kamaitachi.slash", 1F, 0.94F + 0.07F * k);
        double far = from.distanceTo(aim);
        JutsuProjectile.make(ctx, "futon/kamaitachi/blade").from(from).direction(dir).speed(1.12F).radius(0.75F).life(20).pierce(12).param(k)
            .onTick(p -> {
                // 左右と上から、狙った一点へ寄っていく
                if (p.age() < 12 && p.position().distanceTo(from) < far - 1) p.setVelocity(JutsuProjectile.turn(p.velocity(), aim.subtract(p.position()), 4.2));
                reap(ctx, p, TILT[k]);
            })
            .onHitEntity((p, t) -> bite(ctx, w, p, t, k))
            .onHitBlock((p, h) -> {
                ctx.fx("scar", h.getLocation()).dir(p.velocity().normalize()).params(TILT[k]).send();
                ctx.soundAt(h.getLocation(), "futon.kamaitachi.scar", 0.8F, 0.95F + ctx.random.nextFloat() * 0.1F);
            }).shoot();
    }

    private static void bite(JutsuContext ctx, Wounds w, JutsuProjectile p, LivingEntity t, int k) {
        Vec3 dir = p.velocity().normalize();
        Hit h = p.hit().share(0.33F).slash().dir(dir);
        if (k == 0) h.knockback(0.1).launch(0.16).hitstun(9); // 足を払う
        else if (k == 1) h.knockback(0.15).hitstun(7);
        else h.knockback(0.55).launch(0.14);
        if (!h.apply(t).landed()) return;
        ctx.fx("cut", Targets.center(t)).dir(dir).params(TILT[k]).scale(Mth.clamp(t.getBbHeight() * 0.5F, 0.7F, 2.2F)).send();
        ctx.soundAt(Targets.center(t), "futon.kamaitachi.cut", 0.9F, 0.94F + 0.08F * k);
        if (w.cuts.merge(t.getId(), 1, Integer::sum) != 3) return;
        ctx.later(12, () -> {
            if (!t.isAlive() || t.level() != ctx.level) return;
            Hit.of(ctx).share(0.35F).slash().from(t.position().subtract(dir)).knockback(0.35).launch(0.34).hitstop(4).apply(t);
            ctx.fxOn(t, "wound").pos(Targets.center(t)).dir(dir).scale(Mth.clamp(t.getBbHeight() * 0.5F, 0.7F, 2.2F)).send();
            ctx.soundAt(Targets.center(t), "futon.kamaitachi.wound", 1.1F, 1F);
        });
    }

    /** 刃に触れた軽い物を刈る */
    private static void reap(JutsuContext ctx, JutsuProjectile p, float tilt) {
        Vec3 f = p.velocity().normalize(), r = Math.abs(f.y) > 0.98 ? new Vec3(1, 0, 0) : new Vec3(-f.z, 0, f.x).normalize(), u = r.cross(f);
        float a = -tilt * Mth.DEG_TO_RAD;
        Vec3 span = r.scale(Mth.cos(a)).add(u.scale(Mth.sin(a)));
        List<BlockPos> cut = new ArrayList<>();
        for (int i = -2; i <= 2; i++) {
            for (int j = 0; j < 2; j++) {
                BlockPos b = BlockPos.containing(p.position().add(span.scale(i * 0.55)).add(f.scale(j * 0.6)));
                if (!cut.contains(b) && Terrain.isLight(ctx.level.getBlockState(b))) cut.add(b);
            }
        }
        if (!cut.isEmpty()) Terrain.sweepLight(ctx.level, ctx.caster, cut, f.scale(0.35).add(0, 0.15, 0));
    }
}
