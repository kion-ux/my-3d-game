package dev.kiso.ninkai.jutsu.pack.hyoton;

import dev.kiso.ninkai.combat.Hit;
import dev.kiso.ninkai.combat.entity.JutsuProjectile;
import dev.kiso.ninkai.jutsu.Jutsu;
import dev.kiso.ninkai.jutsu.JutsuContext;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

/** 氷遁・氷針: 肩の後ろに十二本の針が扇に並び、端から順に飛ぶ。刺さるたび冷えが重なり、三つで凍る。 */
public final class Hyoushin extends Jutsu {
    public static final int HARI = 12, HANASU = 7;

    public Hyoushin(Properties p) {
        super(p);
    }

    /** i 本目が並ぶ場所。右の端から左の端へ、頭の後ろを回る扇。見た目（HyoushinFx）と同じ形 */
    public static Vec3 slot(Vec3 feet, Vec3 f, double tall, int i) {
        double a = Math.toRadians(-78 + 156.0 * i / (HARI - 1)), r = 1.05 + 0.18 * (i % 2);
        return feet.add(0, tall * 0.76 + r * 0.92 * Math.cos(a), 0).add(-f.z * -Math.sin(a) * r * 1.15, 0, f.x * -Math.sin(a) * r * 1.15).subtract(f.scale(0.42));
    }

    /** i 本目を放つ時 */
    public static int at(int i) {
        return HANASU + i + i / 4;
    }

    @Override
    public void execute(JutsuContext ctx) {
        Vec3 f = ctx.forward();
        double tall = ctx.caster.getBbHeight();
        ctx.fxOn("call").dir(f).send();
        ctx.sound("hyoton.hyoushin.narabu", 1.1F, 1F);
        for (int i = 0; i < HARI; i++) {
            int k = i;
            ctx.later(at(i), () -> {
                if (!ctx.caster.isAlive()) return;
                Vec3 now = ctx.forward(), from = slot(ctx.caster.position(), now, tall, k);
                // 壁を背にした時も、針は壁の手前から出る
                if (!dev.kiso.ninkai.combat.Targets.clear(ctx.level, ctx.eye(), from, ctx.caster)) from = ctx.eye().add(now.scale(0.3));
                ctx.sound("hyoton.hyoushin.utsu", 0.7F, 0.92F + 0.28F * k / HARI);
                JutsuProjectile.make(ctx, "hyoton/hyoushin/hari").from(from).speed(1.75F).radius(0.22F).life(22).fade(1).range(28).spread(k == 0 ? 0 : 1.6F)
                    .onHitEntity((p, t) -> {
                        Hit.of(ctx).via(p).share(0.105F).knockback(0.06).chill(k % 4 == 0 ? 1 : 0).silent().apply(t);
                        ctx.soundAt(p.position(), "hyoton.hyoushin.sasaru", 0.8F, Mth.lerp(ctx.random.nextFloat(), 0.92F, 1.12F));
                        ctx.fxOn(t, "sasaru").pos(p.position()).dir(p.getDeltaMovement().normalize()).params(1).range(48).send();
                    })
                    .onHitBlock((p, h) -> {
                        ctx.soundAt(h.getLocation(), "hyoton.hyoushin.sasaru", 0.7F, Mth.lerp(ctx.random.nextFloat(), 0.92F, 1.12F));
                        ctx.fx("sasaru", h.getLocation()).dir(p.getDeltaMovement().normalize()).target(h.getLocation().add(Vec3.atLowerCornerOf(h.getDirection().getNormal()))).params(0).range(48).send();
                    }).shoot();
            });
        }
    }
}
