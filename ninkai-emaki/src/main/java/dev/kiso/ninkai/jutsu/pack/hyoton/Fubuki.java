package dev.kiso.ninkai.jutsu.pack.hyoton;

import dev.kiso.ninkai.combat.Hit;
import dev.kiso.ninkai.combat.Targets;
import dev.kiso.ninkai.combat.effect.NkEffects;
import dev.kiso.ninkai.combat.entity.JutsuZone;
import dev.kiso.ninkai.combat.terrain.Terrain;
import dev.kiso.ninkai.jutsu.Jutsu;
import dev.kiso.ninkai.jutsu.JutsuContext;
import java.util.HashMap;
import java.util.Map;
import javax.annotation.Nullable;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SnowLayerBlock;
import net.minecraft.world.phys.Vec3;

/**
 * 氷遁・吹雪: 双掌から吹雪を吹きつける。風は視線に遅れて曲がり、地面に雪が積もっていく。浴びた者は風上の側から樹氷に覆われ、やがて凍りつく。
 * 吹き終わりの一陣で、凍った者をまとめて吹き飛ばす。
 */
public final class Fubuki extends Jutsu {
    public static final double REACH = 15;
    public static final double SPREAD = 24;

    public Fubuki(Properties p) {
        super(p);
    }

    private static final class Kaze {
        @Nullable JutsuZone wind;
        Vec3 dir = Vec3.ZERO;
        final Map<Integer, Integer> rime = new HashMap<>();
    }

    @Override
    public void channelStart(JutsuContext ctx) {
        Kaze k = ctx.data(Kaze.class, Kaze::new);
        k.dir = ctx.look();
        k.wind = JutsuZone.make(ctx, "hyoton/fubuki/kaze").cylinder(1, 2).life(maxChannelTicks() + 30).fade(16).attach(ctx.caster).place();
        k.wind.setVelocity(Vec3.ZERO);
        ctx.sound("hyoton.fubuki.start", 1.4F, 1F);
    }

    @Override
    public void channelTick(JutsuContext ctx) {
        Kaze k = ctx.data(Kaze.class);
        if (k == null) return;
        k.dir = JutsuTurn.turn(k.dir, ctx.look(), 6);
        Vec3 from = ctx.eye().subtract(0, 0.35, 0).add(k.dir.scale(0.4));
        double reach = Math.min(REACH, 1 + ctx.tick * 1.1);
        if (ctx.tick > 4 && ctx.tick % 5 == 0) for (LivingEntity t : Targets.cone(ctx.caster, from, k.dir, reach, SPREAD)) {
            int n = k.rime.merge(t.getId(), 1, Integer::sum);
            if (n == 1) ctx.fxOn(t, "juhyou").dir(k.dir).range(64).send();
            Hit.of(ctx).share(0.075F).from(from).dir(k.dir).knockback(0.10).chill(n % 2 == 0 ? 1 : 0).every("fubuki", 4).silent().apply(t);
        }
        // 地に雪が積もる。近い所から、だんだん深く
        if (ctx.tick > 3 && ctx.tick % 3 == 0) {
            double d = 2 + (reach - 2) * Math.sqrt(ctx.random.nextDouble()), a = (ctx.random.nextDouble() - 0.5) * 2 * Math.toRadians(SPREAD * 0.9);
            Vec3 flat = k.dir.multiply(1, 0, 1).normalize().yRot((float) a), g = ctx.ground(from.add(flat.scale(d)).add(0, 0.6, 0), 1, 5);
            if (g != null) {
                Terrain.by(ctx).lasting(240).debris(0, 0).surface(g, 2.1, Terrain.SNOW);
                if (ctx.tick > 24) Terrain.by(ctx).lasting(230).debris(0, 0).cover(g, 1.6, (s, r) -> Blocks.SNOW.defaultBlockState().setValue(SnowLayerBlock.LAYERS, Mth.clamp(ctx.tick / 22 + r.nextInt(2), 1, 5)));
            }
        }
    }

    @Override
    public void channelEnd(JutsuContext ctx) {
        Kaze k = ctx.data(Kaze.class);
        if (k == null) return;
        if (k.wind != null) k.wind.finish();
        if (ctx.aborted() || !ctx.caster.isAlive() || ctx.tick < 26) return;
        Vec3 from = ctx.eye().subtract(0, 0.35, 0);
        ctx.fxOn("gust").pos(from).dir(k.dir).range(80).send();
        ctx.sound("hyoton.fubuki.gust", 1.8F, 1F);
        ctx.later(3, () -> {
            for (LivingEntity t : Targets.cone(ctx.caster, from, k.dir, REACH + 1, SPREAD + 5)) {
                boolean ice = t.hasEffect(NkEffects.FROZEN);
                Hit.of(ctx).share(ice ? 0.55F : 0.35F).from(from).dir(k.dir).knockback(1.0).launch(0.28).chill(2).heavy().apply(t);
            }
        });
    }
}
