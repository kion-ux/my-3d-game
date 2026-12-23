package dev.kiso.ninkai.jutsu.pack.doton;

import dev.kiso.ninkai.combat.Hit;
import dev.kiso.ninkai.jutsu.Jutsu;
import dev.kiso.ninkai.jutsu.JutsuContext;
import java.util.HashSet;
import java.util.Set;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

/** 土遁・岩槍: 掌を地につき、敵へ向かって大小の岩の槍を波のように突き出す。 */
public final class Iwayari extends Jutsu {
    private static final int ROWS = 15;

    public Iwayari(Properties p) {
        super(p);
    }

    /** 1体に当たるのは1回だけ */
    private static final class Struck {
        final Set<Integer> ids = new HashSet<>();
        /** 術を始めた場所。途中で動いても槍の列は曲がらない */
        Vec3 origin;
    }

    @Override
    public void execute(JutsuContext ctx) {
        Vec3 fwd = ctx.forward(), side = ctx.right();
        Struck s = ctx.data(Struck.class, Struck::new);
        s.origin = ctx.caster.position();
        // 掌が地に着くのは2tick後
        ctx.later(2, () -> {
            Vec3 palm = ctx.groundOr(s.origin.add(fwd.scale(0.75)).add(0, 0.5, 0), 1, 2);
            ctx.fx("slam", palm).dir(fwd).send();
            ctx.sound("doton.iwayari.slam", 1.2F, 0.9F);
            ctx.every(ROWS, 1, i -> row(ctx, s, fwd, side, i));
        });
    }

    private void row(JutsuContext ctx, Struck s, Vec3 fwd, Vec3 side, int i) {
        double d = 2.0 + i * 1.05, half = 0.35 + d * 0.13;
        float grow = Mth.clamp(0.65F + i * 0.075F, 0, 1.5F);
        int n = 2 + i / 4;
        for (int k = 0; k < n; k++) {
            double u = n == 1 ? 0 : (k / (n - 1.0) - 0.5) * 2;
            Vec3 at = ctx.ground(s.origin.add(fwd.scale(d + ctx.random.nextGaussian() * 0.25)).add(side.scale(u * half + ctx.random.nextGaussian() * 0.18)).add(0, 0.4, 0), 2.5, 5);
            if (at == null) continue;
            // 中央ほど高く、進む向きへ少し傾く
            float h = (1.5F + ctx.random.nextFloat() * 0.9F) * grow * (1.25F - 0.45F * (float) Math.abs(u)) * (i == ROWS - 1 ? 1.35F : 1F);
            Vec3 lean = fwd.scale(0.38 + ctx.random.nextFloat() * 0.25).add(side.scale(u * 0.35)).add(0, 1, 0).normalize();
            ctx.fx("spear", at).dir(lean).scale(h).params(0.20F + h * 0.09F, 70 + ctx.random.nextInt(14) - i).send();
            for (LivingEntity t : ctx.enemies(at.add(0, 0.8, 0), 1.35)) {
                if (s.ids.add(t.getId())) Hit.of(ctx).share(1F).from(at.subtract(fwd)).launch(0.62).knockback(0.35).heavy().apply(t);
            }
        }
        if (i % 3 == 0) ctx.soundAt(s.origin.add(fwd.scale(d)), "doton.iwayari.pierce", 1.1F, 0.85F + i * 0.02F);
    }
}
