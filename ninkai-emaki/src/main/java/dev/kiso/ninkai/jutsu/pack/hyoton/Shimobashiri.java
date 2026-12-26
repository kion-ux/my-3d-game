package dev.kiso.ninkai.jutsu.pack.hyoton;

import dev.kiso.ninkai.combat.Hit;
import dev.kiso.ninkai.combat.Targets;
import dev.kiso.ninkai.combat.effect.NkEffects;
import dev.kiso.ninkai.combat.terrain.Terrain;
import dev.kiso.ninkai.jutsu.Jutsu;
import dev.kiso.ninkai.jutsu.JutsuContext;
import java.util.HashSet;
import java.util.Set;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

/**
 * 氷遁・霜走り: 掌を着いた所から霜の筋が地を走り、左右へ氷の棘が逆立つ。触れた者は足を凍らされて止まる。
 * 水の上では水が凍って道になる。術者は霜の上を滑るように駆けられる。
 */
public final class Shimobashiri extends Jutsu {
    /** 走り出し・1tick に進む長さ・走りきる長さ */
    public static final int DERU = 4;
    public static final double HAYASA = 1.6, NAGASA = 16.5;
    private static final int NOKORU = 120;

    public Shimobashiri(Properties p) {
        super(p);
    }

    @Override
    public void execute(JutsuContext ctx) {
        Vec3 f = ctx.forward(), from = ctx.groundOr(ctx.caster.position().add(0, 0.4, 0), 1, 4);
        Set<LivingEntity> hit = new HashSet<>();
        double[] y = {from.y};
        boolean[] stop = new boolean[1];
        ctx.fxOn("hashiru").pos(from).dir(f).params(NOKORU).range(80).send();
        ctx.sound("hyoton.shimobashiri.hashiru", 1.6F, 1F);
        int n = (int) Math.ceil(NAGASA / HAYASA);
        ctx.later(DERU, () -> ctx.every(n, i -> {
            if (stop[0]) return;
            Vec3 at = from.add(f.scale(0.9 + i * HAYASA));
            double g = Targets.groundY(ctx.level, at.x, y[0] + 0.3, at.z, 1, 4);
            // 段差一つより高い壁か、深い穴で止まる
            if (Double.isNaN(g) || g - y[0] > 1.3) {
                stop[0] = true;
                return;
            }
            y[0] = g;
            Vec3 p = new Vec3(at.x, g, at.z);
            Terrain.by(ctx).lasting(NOKORU + 20).debris(0, 0).freeze(p, 2.2, Blocks.PACKED_ICE.defaultBlockState());
            Terrain.by(ctx).lasting(NOKORU).debris(0, 0).surface(p, 1.35, (s, r) -> r.nextInt(6) == 0 ? null : (r.nextInt(3) == 0 ? Blocks.SNOW_BLOCK : Blocks.PACKED_ICE).defaultBlockState());
            for (LivingEntity t : Targets.capsule(ctx.caster, ctx.level, p.add(0, 0.4, 0).subtract(f.scale(HAYASA)), p.add(0, 0.6, 0), 1.75)) {
                if (!hit.add(t)) continue;
                Hit.of(ctx).share(1F).from(p.subtract(f)).knockback(0).launch(0.05).effect(NkEffects.FROZEN, 30).apply(t);
                ctx.fxOn(t, "ashi").pos(t.position()).dir(f).range(64).send();
                ctx.soundAt(t.position(), "hyoton.freeze", 1.2F, 1.1F);
            }
        }));
        ctx.later(DERU + 3, () -> ctx.caster.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SPEED, 80, 2, true, false, true)));
    }
}
