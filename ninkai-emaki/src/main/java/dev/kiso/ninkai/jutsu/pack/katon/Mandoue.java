package dev.kiso.ninkai.jutsu.pack.katon;

import dev.kiso.ninkai.combat.Boss;
import dev.kiso.ninkai.combat.Hit;
import dev.kiso.ninkai.combat.terrain.Terrain;
import dev.kiso.ninkai.fx.CutGuard;
import dev.kiso.ninkai.jutsu.Jutsu;
import dev.kiso.ninkai.jutsu.JutsuContext;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

/**
 * 火遁・万灯・一息: 地に万の灯をともし、ひと息で消す。真っ暗な一拍のあと、芯を離れた火が金の針になって四方から敵を縫い、縫い目の糸が燃える。
 * 溜めるほど灯は遠くまで広がり、灯の内にいる敵が残らず縫われる。灯の外でも、狙っていた一人だけは縫える。
 */
public final class Mandoue extends Jutsu {
    /** 吹く / 針が飛ぶ / 縫い終わる / 糸が燃え着く / 灯の台をつまんで消す。見た目（MandoueFx）と体（jutsu_mandoue）も同じ数 */
    public static final int FUKI = 5, HARI = 17, NUI = 28, MOE = 43, KESU = 58;
    /** 灯の広がる半径: 溜め 0 と 1 */
    public static final float NEAR = 5.5F, FAR = 16;

    public Mandoue(Properties p) {
        super(p);
    }

    /** 溜め具合から灯の輪の半径。見た目と共有 */
    public static float reach(float charge) {
        return Mth.lerp((float) Math.pow(Mth.clamp(charge, 0, 1), 0.85), NEAR, FAR);
    }

    private static final class Nui {
        final List<LivingEntity> prey = new ArrayList<>();
        final List<Vec3> pin = new ArrayList<>();
    }

    @Override
    public void execute(JutsuContext ctx) {
        float r = reach(ctx.charge);
        Vec3 o = ctx.caster.position();
        LivingEntity aimed = ctx.target(24);
        Vec3 spot = aimed != null ? aimed.position() : ctx.aimGround(Math.max(6, r));
        CutGuard.offer(ctx, 52);
        ctx.fxOn("fuki").pos(o).dir(ctx.forward()).target(spot).scale(ctx.charge).params(r).range(128).send();
        ctx.later(FUKI - 1, () -> ctx.sound("katon.mandoue.fuku", 2.2F, 1F));
        ctx.later(FUKI + 5, () -> ctx.soundAt(spot.add(0, 3, 0), "katon.mandoue.hari", 2.4F, 1F));
        Nui n = ctx.data(Nui.class, Nui::new);
        ctx.later(HARI - 1, () -> pin(ctx, n, o, r, aimed, spot));
        ctx.later(HARI, () -> {
            for (int i = 0; i < 5; i++) {
                int k = i;
                ctx.later(1 + i * 2, () -> sew(ctx, n, k));
            }
        });
        // 縫い止め: 糸が張っている間は、その場から動けない
        ctx.every(MOE + 1, t -> {
            if (t < HARI + 2) return;
            for (int i = 0; i < n.prey.size(); i++) {
                LivingEntity e = n.prey.get(i);
                if (!e.isAlive() || Boss.is(e)) continue;
                Vec3 to = n.pin.get(i).subtract(e.position());
                e.setDeltaMovement(to.x * 0.4, Math.min(0, e.getDeltaMovement().y), to.z * 0.4);
                e.hurtMarked = true;
            }
        });
        ctx.later(MOE, () -> burn(ctx, n, spot));
        ctx.later(KESU, () -> ctx.sound("katon.mandoue.kesu", 1F, 1F));
    }

    /** 縫う相手を決め、針の群れを分ける */
    private static void pin(JutsuContext ctx, Nui n, Vec3 o, float r, LivingEntity aimed, Vec3 spot) {
        if (aimed != null && aimed.isAlive() && aimed.distanceToSqr(o) < 30 * 30) n.prey.add(aimed);
        for (LivingEntity e : ctx.enemies(o.add(0, 1, 0), r + 1.5)) if (n.prey.size() < 7 && !n.prey.contains(e)) n.prey.add(e);
        for (LivingEntity e : n.prey) n.pin.add(e.position());
        int all = Math.max(1, n.prey.size());
        for (int i = 0; i < all; i++) {
            var fx = ctx.fxOn("nuu").pos(n.prey.isEmpty() ? spot : n.prey.get(i).position()).dir(ctx.forward()).params(i, all, r).range(128);
            (n.prey.isEmpty() ? fx.target(spot) : fx.target(n.prey.get(i))).send();
            ctx.soundAt(n.prey.isEmpty() ? spot : n.prey.get(i).position(), "katon.mandoue.nuu", i == 0 ? 2.2F : 1.2F, 1 + 0.04F * i);
        }
    }

    private static void sew(JutsuContext ctx, Nui n, int k) {
        for (LivingEntity e : n.prey) {
            if (!e.isAlive()) continue;
            Vec3 side = Vec3.directionFromRotation(0, k * 137F + e.getId() * 31).scale(3);
            Hit.of(ctx).share(0.07F).from(e.position().add(side)).knockback(0).launch(0).hitstun(6).hitstop(0).plain().noCombo().apply(e);
        }
    }

    private static void burn(JutsuContext ctx, Nui n, Vec3 spot) {
        for (LivingEntity e : n.prey) {
            if (!e.isAlive()) continue;
            ctx.soundAt(e.position(), "katon.mandoue.moeru", 2.2F, 1F);
            Hit.of(ctx).share(0.68F).from(e.position().subtract(ctx.forward())).knockback(0.5).launch(0.42).fire(120).heavy().apply(e);
            Terrain.by(ctx).surface(ctx.groundOr(e.position().add(0, 1, 0), 1, 3), 1.6, Terrain.SCORCHED);
        }
        if (n.prey.isEmpty()) ctx.soundAt(spot, "katon.mandoue.moeru", 1.6F, 1.1F);
    }
}
