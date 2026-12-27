package dev.kiso.ninkai.jutsu.pack.mokuton;

import dev.kiso.ninkai.combat.Hit;
import dev.kiso.ninkai.combat.terrain.Terrain;
import dev.kiso.ninkai.jutsu.Jutsu;
import dev.kiso.ninkai.jutsu.JutsuContext;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.PinkPetalsBlock;
import net.minecraft.world.phys.Vec3;

/**
 * 木遁・桜花結界: 目の前に枝垂れ桜が一本、一気に立ち上がる。高さ十。枝は噴き上がって弧を描き、花の簾になって地まで垂れる。
 * その簾の内が結界。味方の傷はふさがり、受ける傷は浅くなる。踏み込んだ敵には花びらの刃が舞う。
 * 十五秒で風がやみ、花という花が幹へ吸い寄せられて、ひと息に散る。
 */
public final class OukaKekkai extends Jutsu {
    public static final double R = 8;
    /** 枝が地へ届く / 満開になる / 風がやむ / 一斉に散る（放ってからの tick） */
    public static final int TARE = 24, SAKU = 28, TOMARU = 316, CHIRU = 328;

    public OukaKekkai(Properties p) {
        super(p);
    }

    @Override
    public void execute(JutsuContext ctx) {
        Vec3 at = ne(ctx);
        ctx.later(1, () -> ctx.anim("ouka_kekkai"));
        ctx.fx("sakura", at).entity(ctx.caster).dir(ctx.forward()).range(128).send();
        ctx.soundAt(at.add(0, 2, 0), "mokuton.ouka_kekkai.nobiru", 1.8F, 1F);
        ctx.later(SAKU, () -> ctx.soundAt(at.add(0, 5, 0), "mokuton.ouka_kekkai.saku", 2F, 1F));
        // 幹の芯。寄りかかれて、矢も止まる
        if (Math.hypot(at.x - ctx.caster.getX(), at.z - ctx.caster.getZ()) > 1.1) Terrain.by(ctx).lasting(CHIRU + 26).delay(12).debris(0, 0).rise(2, 0).raise(List.of(new Terrain.Post(BlockPos.containing(at.x, at.y - 0.05, at.z), 5, 0)), Terrain.of(Blocks.CHERRY_LOG.defaultBlockState()));
        ctx.later(SAKU + 14, () -> Terrain.by(ctx).lasting(CHIRU + 60).spreadSpeed(0.10).debris(0, 0).cover(at, R - 0.5, (s, r) -> r.nextInt(5) > 1 ? null
            : Blocks.PINK_PETALS.defaultBlockState().setValue(PinkPetalsBlock.AMOUNT, 1 + r.nextInt(3)).setValue(HorizontalDirectionalBlock.FACING, Direction.from2DDataValue(r.nextInt(4)))));

        ctx.every(CHIRU, t -> {
            if (t < SAKU) return;
            if (t % 10 == 0) for (LivingEntity a : ctx.allies(at.add(0, 1, 0), R)) {
                if (!naka(a, at, R)) continue;
                a.addEffect(new MobEffectInstance(MobEffects.REGENERATION, 60, 1, true, false, true), ctx.caster);
                a.addEffect(new MobEffectInstance(MobEffects.DAMAGE_RESISTANCE, 24, 1, true, false, true), ctx.caster);
                if (t % 40 == 0) ctx.fxOn(a, "mamoru").range(48).send();
            }
            for (LivingEntity e : ctx.enemies(at.add(0, 1, 0), R)) {
                if (!naka(e, at, R)) continue;
                Vec3 out = e.position().subtract(at).multiply(1, 0, 1);
                Hit.of(ctx).share(0.13F).every("ouka", 26).from(at.add(0, 1, 0)).dir(out.lengthSqr() < 0.01 ? ctx.forward() : out.normalize()).knockback(0.55).slash().hitstop(1).then((who, r) -> {
                    if (r.landed()) ctx.fxOn(who, "yaiba").dir(out).range(64).send();
                }).apply(e);
            }
        });
        ctx.later(TOMARU, () -> ctx.soundAt(at.add(0, 4, 0), "mokuton.ouka_kekkai.iki", 1.8F, 1F));
        ctx.later(CHIRU, () -> {
            ctx.soundAt(at.add(0, 4, 0), "mokuton.ouka_kekkai.chiru", 2.2F, 1F);
            for (LivingEntity a : ctx.allies(at.add(0, 1, 0), R + 3)) a.heal(4);
        });
        // 花の環が広がるのに合わせて
        ctx.later(CHIRU + 1, () -> ctx.every(8, t -> {
            double r = 1.5 + t * 1.4;
            for (LivingEntity e : ctx.enemies(at.add(0, 1, 0), Math.min(r, R + 3))) if (naka(e, at, R + 3)) Hit.of(ctx).share(0.45F).every("ouka_chiru", 60).from(at).knockback(1.3).launch(0.35).slash().hitstop(2).apply(e);
        }));
    }

    private static boolean naka(LivingEntity e, Vec3 at, double r) {
        return Math.hypot(e.getX() - at.x, e.getZ() - at.z) <= r && Math.abs(e.getY() - at.y) < 8;
    }

    /** 根を張る所: 術者の少し前、やや右。狭ければ近くへ寄せる */
    private static Vec3 ne(JutsuContext ctx) {
        Vec3 me = ctx.caster.position(), f = ctx.forward(), r = ctx.right();
        for (double k = 1; k > 0.3; k -= 0.2) {
            Vec3 p = ctx.ground(me.add(f.scale(3.6 * k)).add(r.scale(1.5 * k)).add(0, 1, 0), 1.5, 4);
            if (p != null && Math.abs(p.y - me.y) < 3) return new Vec3(Math.floor(p.x) + 0.5, p.y, Math.floor(p.z) + 0.5);
        }
        Vec3 p = ctx.groundOr(me.add(0, 0.5, 0), 1, 6);
        return new Vec3(Math.floor(p.x) + 0.5, p.y, Math.floor(p.z) + 0.5);
    }
}
