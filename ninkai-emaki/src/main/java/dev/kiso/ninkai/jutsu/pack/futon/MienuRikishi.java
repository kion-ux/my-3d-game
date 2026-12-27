package dev.kiso.ninkai.jutsu.pack.futon;

import dev.kiso.ninkai.combat.Boss;
import dev.kiso.ninkai.combat.Hit;
import dev.kiso.ninkai.combat.terrain.Terrain;
import dev.kiso.ninkai.jutsu.Jutsu;
import dev.kiso.ninkai.jutsu.JutsuContext;
import dev.kiso.ninkai.mobility.Mobility;
import java.util.List;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/**
 * 風遁・見えずの力士: 拍子木に呼ばれ、風でできた高さ 7 の力士が四股を踏む。姿は無く、足跡だけが近づいてくる。
 * 突っ張り三度で押し込み、抱え上げて投げる。抱えられない相手には、両手突きで締める。
 * 時刻はすべて発動からの tick。見た目（MienuRikishiFx）も同じ数字で動く。
 */
public final class MienuRikishi extends Jutsu {
    /** 拍子木 / 二つ目 / 四股を踏む / 歩き出す / 一歩の間 */
    public static final int KI = 2, KI2 = 8, SHIKO = 17, DERU = 21, HO = 4;
    /** 組み合ってから: 突っ張りの一つ目 / 間 / 抱える / 差し上げきる / 投げる / 両手突き / ほどける */
    public static final int TSUKI = 3, MA = 6, KAKAE = 21, SASHI = 31, NAGE = 36, MOROTE = 24, HODOKE = 58;
    /** 背の高さ / 歩幅 / 腕の届く先 */
    public static final float TAKE = 7F, HOHABA = 2.9F, UDE = 2.7F;

    public MienuRikishi(Properties p) {
        super(p);
    }

    private static final class Data {
        Vec3 at, f;
        LivingEntity foe;
        boolean held;
    }

    @Override
    public void execute(JutsuContext ctx) {
        LivingEntity who = ctx.caster;
        LivingEntity seen = ctx.target(20, 26);
        Vec3 f0 = seen == null ? ctx.forward() : flat(seen.position().subtract(who.position()), ctx.forward());
        Vec3 right = new Vec3(-f0.z, 0, f0.x), from = ctx.groundOr(who.position().add(right.scale(3.1)).add(f0.scale(0.6)), 3, 6);
        // 天井が低ければ、その分だけ小さく現れる
        HitResult roof = ctx.level.clip(new ClipContext(from.add(0, 1, 0), from.add(0, TAKE + 1.5, 0), ClipContext.Block.VISUAL, ClipContext.Fluid.NONE, who));
        float size = roof.getType() == HitResult.Type.MISS ? 1 : (float) Mth.clamp((roof.getLocation().y - from.y - 0.3) / (TAKE + 0.4), 0.42, 1);
        Mobility.root(who, SHIKO);
        Data d = ctx.data(Data.class, Data::new);
        d.at = from;
        d.f = f0;
        ctx.fxOn("yobu").pos(from).dir(f0).params(size).range(120).send();
        ctx.later(KI, () -> ctx.sound("futon.mienu_rikishi.ki", 1.8F, 1F));
        ctx.later(KI2, () -> ctx.sound("futon.mienu_rikishi.ki", 2.0F, 1.06F));

        // 四股。地が鳴り、周りの者は腰が砕ける
        ctx.later(SHIKO, () -> {
            Vec3 foot = ctx.groundOr(from.add(right.scale(1.25 * size)), 2, 4);
            ctx.soundAt(foot, "futon.mienu_rikishi.shiko", 3.4F, 1F);
            fumu(ctx, foot, f0, size, 1.25F);
            for (LivingEntity e : ctx.enemies(foot, 4.2 * size)) Hit.of(ctx).share(0.14F).heavy().from(foot).dir(new Vec3(0, 1, 0)).knockback(0).launch(0.32).stagger(16).hitstun(10).plain().apply(e);
        });

        // 足跡だけが近づいてくる
        ctx.later(DERU, () -> {
            LivingEntity foe = seen != null && seen.isAlive() ? seen : ctx.target(20, 26);
            Vec3 aim = foe != null ? foe.position() : who.position().add(f0.scale(12));
            Vec3 f = flat(aim.subtract(from), f0);
            double far = Mth.clamp(aim.subtract(from).horizontalDistance() - UDE * size, 0.6, 19);
            int n = Math.max(1, Mth.ceil(far / (HOHABA * size)));
            d.f = f;
            Vec3 goal = ctx.groundOr(from.add(f.scale(far)).add(0, aim.y - from.y, 0), 5, 9), r = new Vec3(-f.z, 0, f.x);
            ctx.fxOn("aruku").pos(from).dir(f).target(goal).params(n).range(120).send();
            for (int i = 1; i <= n; i++) {
                int k = i;
                ctx.later(i * HO, () -> {
                    Vec3 mid = from.lerp(goal, Math.min(1, (k + 0.25) / n)), foot = ctx.groundOr(new Vec3(mid.x, Mth.lerp(k / (double) n, from.y, goal.y), mid.z).add(r.scale((k % 2 == 0 ? 0.78 : -0.78) * size)), 3, 5);
                    ctx.soundAt(foot, "futon.mienu_rikishi.ashi", 2.6F, 0.96F + 0.03F * k);
                    fumu(ctx, foot, f, size, 0.8F);
                    for (LivingEntity e : ctx.enemies(foot, 1.7 * size)) if (e != d.foe) Hit.of(ctx).share(0.12F).heavy().from(foot.add(0, 3, 0)).dir(new Vec3(0, -1, 0)).knockback(0.3).launch(0).stagger(12).plain().apply(e);
                });
            }
            ctx.later(n * HO, () -> torikumi(ctx, d, goal, f, foe, size));
        });
    }

    private void torikumi(JutsuContext ctx, Data d, Vec3 at, Vec3 f0, LivingEntity aimed, float size) {
        LivingEntity near = aimed != null && aimed.isAlive() && aimed.position().distanceTo(at) < 7 * size ? aimed : ctx.enemies(at.add(f0.scale(2 * size)), 4.5 * size).stream().min((a, b) -> Double.compare(a.distanceToSqr(at), b.distanceToSqr(at))).orElse(null);
        d.foe = near;
        d.f = near == null ? f0 : flat(near.position().subtract(at), f0);
        Vec3 f = d.f;
        d.at = near == null ? at : ctx.groundOr(near.position().subtract(f.scale(UDE * size)), 3, 5);
        ctx.fxOn("kumu").pos(d.at).dir(f).target(at).range(120).send();
        for (int i = 0; i < 3; i++) {
            int k = i;
            ctx.later(TSUKI + i * MA, () -> {
                // 突くたびに半歩ずつ前へ
                Vec3 root = susumu(ctx, d.at, f, k * 1.5 * size), palm = root.add(f.scale((UDE + 0.3) * size)).add(0, 1.3 * size, 0);
                ctx.soundAt(palm, "futon.mienu_rikishi.tsuki", 3F, 0.94F + 0.07F * k);
                ctx.fx("tsuki", palm).dir(f).target(root).params(k, size).range(120).send();
                for (LivingEntity e : mae(ctx, root, f, size)) {
                    Hit.of(ctx).share(0.17F).heavy().from(palm.subtract(f)).dir(f).knockback(0).launch(0).hitstop(3).hitstun(MA + 5).stagger(12).plain().sound("futon.mienu_rikishi.haru").apply(e);
                    if (Boss.is(e)) continue;
                    e.setDeltaMovement(f.scale(0.66 * size).add(0, 0.13, 0));
                    e.hurtMarked = true;
                }
            });
        }
        ctx.later(KAKAE, () -> {
            Vec3 root = susumu(ctx, d.at, f, 3.4 * size);
            LivingEntity foe = d.foe;
            if (foe == null || !foe.isAlive() || Boss.is(foe) || foe.getBbHeight() > 4 * size || foe.position().distanceTo(root.add(f.scale(UDE * size))) > 4.5 * size) {
                morote(ctx, root, f, size);
                return;
            }
            d.held = true;
            ctx.fxOn("kakae").pos(root).dir(f).params(foe.getId()).range(120).send();
            ctx.soundAt(root.add(0, 2, 0), "futon.mienu_rikishi.kakae", 3F, 1F);
            Hit.of(ctx).share(0.08F).from(root).dir(f).knockback(0).launch(0).hitstop(2).hitstun(NAGE - KAKAE + 4).plain().unblockable().apply(foe);
            for (int t = 1; t <= NAGE - KAKAE; t++) {
                int q = t;
                ctx.later(t, () -> {
                    if (!foe.isAlive()) return;
                    Vec3 to = tenohira(root, f, size, q - 1F).subtract(0, foe.getBbHeight() * 0.35, 0);
                    foe.setDeltaMovement(to.subtract(foe.position()).scale(0.8));
                    foe.fallDistance = 0;
                    foe.hurtMarked = true;
                });
            }
            ctx.later(NAGE - KAKAE, () -> nageru(ctx, root, f, foe, size));
        });
    }

    private void nageru(JutsuContext ctx, Vec3 root, Vec3 f, LivingEntity foe, float size) {
        ctx.fxOn("nage").pos(root).dir(f).range(120).send();
        ctx.soundAt(root.add(0, 5 * size, 0), "futon.mienu_rikishi.nage", 3F, 1F);
        if (!foe.isAlive()) return;
        foe.setDeltaMovement(f.scale(1.45).add(0, 0.20, 0));
        foe.hurtMarked = true;
        boolean[] done = {false};
        for (int t = 2; t <= 30; t++) {
            int q = t;
            ctx.later(t, () -> {
                if (done[0] || !foe.isAlive()) return;
                foe.fallDistance = 0;
                boolean wall = foe.horizontalCollision && q > 2;
                if (!foe.onGround() && !wall && q < 30 && !foe.isInWater()) return;
                done[0] = true;
                Vec3 g = ctx.groundOr(foe.position(), 1, 3);
                ctx.fx("ochi", g).dir(f).params(size).range(120).send();
                ctx.soundAt(g, "futon.mienu_rikishi.ochi", 3.6F, 1F);
                Terrain.by(ctx).strength(3F).debris(14, 0.6F).crater(g, 2.3, 1.0);
                for (LivingEntity e : ctx.enemies(g, 2.8)) {
                    boolean him = e == foe;
                    Hit.of(ctx).share(him ? 0.52F : 0.26F).heavy().from(g.subtract(f)).dir(him ? new Vec3(0, 1, 0) : flat(e.position().subtract(g), f)).knockback(him ? 0 : 0.7).launch(him ? 0.26 : 0.3).hitstop(5).hitstun(20).stagger(22).plain().apply(e);
                }
            });
        }
    }

    /** 抱えられない相手、または空いた所へは、両手突き */
    private void morote(JutsuContext ctx, Vec3 root, Vec3 f, float size) {
        ctx.fxOn("morote").pos(root).dir(f).range(120).send();
        ctx.later(MOROTE - KAKAE + 5, () -> {
            Vec3 palm = root.add(f.scale((UDE + 0.7) * size)).add(0, 1.6 * size, 0);
            ctx.soundAt(palm, "futon.mienu_rikishi.tsuki", 3.6F, 0.8F);
            ctx.fx("tsuki", palm).dir(f).target(root).params(3, size).range(120).send();
            for (LivingEntity e : mae(ctx, root, f, size * 1.15F)) Hit.of(ctx).share(0.56F).heavy().from(palm.subtract(f)).dir(f).knockback(2.2).launch(0.34).hitstop(5).hitstun(20).stagger(20).plain().sound("futon.mienu_rikishi.haru").apply(e);
        });
    }

    /** 一足の跡。踵から爪先まで、地面が沈む */
    private void fumu(JutsuContext ctx, Vec3 foot, Vec3 f, float size, float power) {
        ctx.fx("ashi", foot).dir(f).params(size, power).range(120).send();
        Vec3 heel = foot.subtract(f.scale(1.05 * size));
        if (size > 0.7F) Terrain.by(ctx).strength(1.6F).debris(power > 1 ? 9 : 4, 0.45F).noRim().rift(List.of(heel, heel.add(f.scale(0.7)), heel.add(f.scale(1.4)), heel.add(f.scale(2.1))), 1.35, 0.7);
    }

    /** 掌の届く、目の前の者たち */
    private static List<LivingEntity> mae(JutsuContext ctx, Vec3 root, Vec3 f, float size) {
        Vec3 r = new Vec3(-f.z, 0, f.x);
        return ctx.enemies(root.add(f.scale(3 * size)).add(0, 1.5, 0), 5 * size).stream().filter(e -> {
            Vec3 q = e.position().subtract(root);
            double z = q.dot(f), w = e.getBbWidth() * 0.5;
            return z > 0.4 && z - w < 5.2 * size && Math.abs(q.dot(r)) - w < 1.7 * size && q.y > -2 && q.y < 5 * size;
        }).toList();
    }

    private static Vec3 susumu(JutsuContext ctx, Vec3 at, Vec3 f, double by) {
        return ctx.groundOr(at.add(f.scale(by)), 2, 4);
    }

    private static Vec3 flat(Vec3 v, Vec3 or) {
        Vec3 h = v.multiply(1, 0, 1);
        return h.lengthSqr() < 0.04 ? or : h.normalize();
    }

    /** 抱え上げた掌の高さ。t=抱えてからの tick。敵の体と、見えない両手が同じ所を通る */
    public static Vec3 tenohira(Vec3 root, Vec3 f, float size, float t) {
        float k = Mth.clamp(t / (SASHI - KAKAE), 0, 1);
        k = k * k * (3 - 2 * k);
        // 腹に寄せてから、頭の上へ
        double z = Mth.lerp(k, UDE, 0.35) + 0.5 * Math.sin(k * Math.PI), y = Mth.lerp(k, 0.9, 7.5);
        return root.add(f.scale(z * size)).add(0, y * size, 0);
    }
}
