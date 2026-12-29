package dev.kiso.ninkai.jutsu.pack.teiban;

import dev.kiso.ninkai.combat.Hit;
import dev.kiso.ninkai.combat.Targets;
import dev.kiso.ninkai.combat.effect.NkEffects;
import dev.kiso.ninkai.jutsu.Jutsu;
import dev.kiso.ninkai.jutsu.JutsuContext;
import dev.kiso.ninkai.mobility.Mobility;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.phys.Vec3;

/**
 * 瞳術・胡蝶の夢。
 * 題: 眠っているのは、私か、蝶か。
 * 流れ: 指先に一匹の蝶がとまる(0〜8) → 指から、袖から、体が蝶へほどけていく(8〜18) → 数百の蝶の川が敵の群れをくぐり抜ける。触れた敵は、頭に一匹をのせたまま眠りに落ちる
 * → 川の先で蝶が人の形に集まり、翅を閉じるたびに体が戻る。最後の一匹が肩から飛び立つ。
 * 川になっているあいだは、誰にも触れられない。触れた敵の命は、鱗粉になって少しだけこちらへ流れる。
 */
public final class KochouNoYume extends Jutsu {
    /** ほどけ始める / 姿が消える / 川が流れ出す / 川の先で集まる / 姿が戻る（集まり始めてから） */
    public static final int HODOKE = 8, KIERU = 15, NAGARE = 18, ATUMARU = 16, MODORU = 11;
    /** 川の速さ（ブロック/tick）・届く先・通る人数・眠り */
    public static final double HAYASA = 0.66, HANI = 22;
    private static final int NINZU = 6, NEMURI = 90;

    public KochouNoYume(Properties p) {
        super(p);
    }

    /** 点の列をなめらかに通る道。u は 0..1 */
    public static Vec3 miti(Vec3[] p, double u) {
        int n = p.length - 1;
        double t = Mth.clamp(u, 0, 1) * n;
        int i = Math.min(n - 1, (int) t);
        double f = t - i;
        Vec3 b = p[i], c = p[i + 1], a = i > 0 ? p[i - 1] : b.scale(2).subtract(c), d = i + 2 <= n ? p[i + 2] : c.scale(2).subtract(b);
        double f2 = f * f, f3 = f2 * f;
        return a.scale(-0.5 * f3 + f2 - 0.5 * f).add(b.scale(1.5 * f3 - 2.5 * f2 + 1)).add(c.scale(-1.5 * f3 + 2 * f2 + 0.5 * f)).add(d.scale(0.5 * f3 - 0.5 * f2));
    }

    /** 流れの進み。出だしと終わりをゆるめる */
    public static double susumi(double t) {
        double x = Mth.clamp(t, 0, 1);
        return x < 0.15 ? x * x / 0.255 : x > 0.85 ? 1 - (1 - x) * (1 - x) / 0.255 : (x - 0.075) / 0.85;
    }

    @Override
    public void execute(JutsuContext ctx) {
        LivingEntity me = ctx.caster;
        Vec3 from = me.position(), f = ctx.forward().multiply(1, 0, 1).normalize();
        List<LivingEntity> foes = new ArrayList<>();
        LivingEntity first = ctx.target(HANI, 30);
        if (first != null) for (LivingEntity e : Targets.chain(me, first, NINZU, 7)) if (ctx.isEnemy(e)) foes.add(e);
        // 川の道: 敵の胸を順にくぐり、最後の一人の向こう側へ
        List<Vec3> p = new ArrayList<>();
        p.add(from);
        for (LivingEntity e : foes) p.add(e.position().add(0, Math.max(0, e.getBbHeight() * 0.5 - 0.9), 0));
        Vec3 last = p.getLast(), d = foes.isEmpty() ? f : last.subtract(p.get(p.size() - 2)).multiply(1, 0, 1), way = d.lengthSqr() < 0.04 ? f : d.normalize();
        Vec3 to = null;
        for (double far : foes.isEmpty() ? new double[] {12, 9, 6, 4, 2.5} : new double[] {3.6, 2.6, 1.8, 4.6}) {
            for (int a : new int[] {0, 35, -35, 75, -75, 180}) {
                Vec3 g = ctx.ground(last.add(way.scale(far).yRot(a * Mth.DEG_TO_RAD)).add(0, 1, 0), 2, 5);
                if (g != null && ctx.level.noCollision(me, me.getDimensions(me.getPose()).makeBoundingBox(g.add(0, 0.02, 0))) && Targets.clear(ctx.level, last.add(0, 1, 0), g.add(0, 1, 0), me)) {
                    to = g;
                    break;
                }
            }
            if (to != null) break;
        }
        if (to == null) to = foes.isEmpty() ? from : last;
        p.add(to);
        Vec3[] q = p.toArray(Vec3[]::new);
        double len = 0;
        for (int i = 0; i < 40; i++) len += miti(q, i / 40.0).distanceTo(miti(q, (i + 1) / 40.0));
        int nagasa = Mth.clamp((int) Math.ceil(len / HAYASA), 12, 52), tuku = NAGARE + nagasa;
        float[] v = new float[2 + q.length * 3];
        v[0] = nagasa;
        v[1] = q.length;
        for (int i = 0; i < q.length; i++) {
            Vec3 r = q[i].subtract(from);
            v[2 + i * 3] = (float) r.x;
            v[3 + i * 3] = (float) r.y;
            v[4 + i * 3] = (float) r.z;
        }
        Mobility.root(me, NAGARE);
        Mobility.noFall(me, tuku + 40);
        ctx.fx("mau", from).entity(me).dir(f).params(v).range(96).send();
        ctx.sound("doujutsu.kochou.yubi", 1.1F, 1);
        ctx.later(HODOKE, () -> {
            Mobility.iframes(me, tuku - HODOKE + MODORU);
            ctx.sound("doujutsu.kochou.hodokeru", 1.4F, 1);
        });
        boolean[] sawatta = new boolean[foes.size()];
        Vec3 goal = to;
        ctx.detached(HODOKE, 1, tuku + ATUMARU - HODOKE, i -> {
            int t = HODOKE + i;
            if (!me.isAlive() || me.level() != ctx.level) return;
            if (t % 6 == 0) for (Mob m : ctx.level.getEntitiesOfClass(Mob.class, me.getBoundingBox().inflate(24), m -> m.getTarget() == me)) m.setTarget(null);
            if (t < NAGARE) return;
            if (t < tuku) {
                double u = susumi((t - NAGARE + 1) / (double) nagasa);
                if ((t - NAGARE) % 2 == 0) {
                    Vec3 next = miti(q, susumi((t - NAGARE + 2) / (double) nagasa)), step = next.subtract(me.position()).scale(0.5);
                    Mobility.rush(me, step.length() > 1.6 ? step.normalize().scale(1.6) : step, 2, 0);
                }
                for (int k = 0; k < sawatta.length; k++) if (!sawatta[k] && u >= (k + 0.82) / (q.length - 1)) {
                    sawatta[k] = true;
                    fureru(ctx, foes.get(k));
                }
                return;
            }
            if (t == tuku) {
                if (me.position().distanceToSqr(goal) > 0.05) Mobility.blink(me, goal, me.getYRot(), me.getXRot(), 2);
                Mobility.root(me, MODORU);
                ctx.sound("doujutsu.kochou.modoru", 1.3F, 1);
                ctx.anim("cast_embrace");
            }
        });
    }

    /** 蝶の川が体を抜けていく。眠りと、鱗粉になって流れ出す命 */
    private static void fureru(JutsuContext ctx, LivingEntity e) {
        if (!e.isAlive() || !ctx.isEnemy(e)) return;
        Hit.Result r = Hit.of(ctx).share(0.22F).from(ctx.caster.position()).silent().knockback(0).noCombo().effect(NkEffects.SLUMBER, NEMURI).apply(e);
        if (!r.landed()) return;
        ctx.caster.heal(Math.min(3, 1 + r.dealt() * 0.25F));
        ctx.fxOn("nemuru").target(e).params(e.hasEffect(NkEffects.SLUMBER) ? e.getEffect(NkEffects.SLUMBER).getDuration() : 24).range(80).send();
        ctx.soundAt(Targets.center(e), "doujutsu.kochou.nemuru", 1.2F, 0.96F + 0.08F * ctx.random.nextFloat());
    }
}
