package dev.kiso.ninkai.jutsu.pack.futon;

import dev.kiso.ninkai.combat.Boss;
import dev.kiso.ninkai.combat.Hit;
import dev.kiso.ninkai.combat.effect.NkEffects;
import dev.kiso.ninkai.combat.terrain.Terrain;
import dev.kiso.ninkai.fx.CutGuard;
import dev.kiso.ninkai.jutsu.Jutsu;
import dev.kiso.ninkai.jutsu.JutsuContext;
import java.util.HashSet;
import java.util.Set;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/**
 * 風遁・真空圏: 音の無い場所を作る。空気を抜いた球（鳴らない大鈴）が敵を芯へ吸い寄せ、三度締まり、音が尽きた瞬間に弾ける。
 * 中に捕らわれた者は声が出ず、しばらく術を結べない。見た目（ShinkuukenFx）も同じ数字で動く。
 */
public final class Shinkuuken extends Jutsu {
    /** 球が開き切る / 三度の締め / 音が尽きる / 弾ける */
    public static final int HIRAKU = 8, SHIME1 = 21, SHIME2 = 30, SHIME3 = 39, SHIZUKA = 44, HAJIKE = 53;
    /** 球の半径と、吸い寄せの届く半径 */
    public static final float TAMA = 4.2F, SUU = 13F;

    public Shinkuuken(Properties p) {
        super(p);
    }

    @Override
    public void execute(JutsuContext ctx) {
        float s = ctx.byCharge(0.78F, 1.08F);
        Vec3 aim = ctx.aimGround(24), foot = ctx.groundOr(ctx.caster.position(), 1, 4), f = ctx.forward();
        LivingEntity foe = ctx.target(24);
        if (foe != null) aim = foe.position();
        Vec3 flat = aim == null ? f.scale(12) : aim.subtract(foot).multiply(1, 0, 1);
        if (flat.lengthSqr() > 0.5) f = flat.normalize();
        Vec3 g = ctx.groundOr(foot.add(f.scale(Mth.clamp(flat.length(), 7.5, 24))).add(0, aim == null ? 0 : Mth.clamp(aim.y - foot.y, -10, 10), 0), 5, 14);
        HitResult roof = ctx.level.clip(new ClipContext(g.add(0, 0.6, 0), g.add(0, TAMA * 2, 0), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, ctx.caster));
        double high = roof.getType() == HitResult.Type.MISS ? TAMA * 0.72 * s : Math.max(1.2, (roof.getLocation().y - g.y) * 0.5);
        Vec3 core = g.add(0, high, 0);
        CutGuard.offer(ctx, HAJIKE + 31);
        ctx.fxOn("suzu").pos(foot).dir(f).target(core).scale(s).range(120).send();
        ctx.anim("suzu_shizume");
        ctx.sound("futon.shinkuuken.shimeru", 1.4F, 1F);
        ctx.soundAt(core, "futon.shinkuuken.suu", 3F, 1F);
        Set<Integer> caught = new HashSet<>();
        ctx.later(3, () -> ctx.every(HAJIKE - 3, 1, i -> pull(ctx, core, s, i + 3, caught)));
        ctx.later(HAJIKE, () -> burst(ctx, g, core, s));
    }

    private static void pull(JutsuContext ctx, Vec3 core, float s, int t, Set<Integer> caught) {
        boolean beat = t == SHIME1 || t == SHIME2 || t == SHIME3;
        double hold = TAMA * s * 0.8;
        for (LivingEntity e : ctx.enemies(core, SUU * s)) {
            Vec3 d = core.subtract(e.position().add(0, e.getBbHeight() * 0.5, 0));
            double l = Math.max(0.05, d.length());
            boolean boss = Boss.is(e);
            if (l < hold && !boss) {
                // 芯に浮いたまま、もがく。声は出ない
                Vec3 sway = new Vec3(Math.sin(t * 0.4 + e.getId()) * 0.05, Math.cos(t * 0.33 + e.getId()) * 0.04, Math.sin(t * 0.37 + e.getId() * 2) * 0.05);
                e.setDeltaMovement(d.scale(t > SHIME3 ? 0.30 : 0.16).add(sway));
                e.resetFallDistance();
                if (caught.add(e.getId())) NkEffects.apply(e, NkEffects.SEALED, HAJIKE - t + 50, 0, ctx.caster);
            } else {
                double k = (boss ? 0.05 : 0.17) * (1.15 - l / (SUU * s)) * (beat ? 3.2 : 1);
                e.setDeltaMovement(e.getDeltaMovement().scale(0.84).add(d.scale(k / l)).add(0, l < 7 && !boss ? 0.07 : 0.02, 0));
            }
            e.hurtMarked = true;
            if (beat && l < hold + 1.5) Hit.of(ctx).share(0.09F).silent().from(core).knockback(0).hitstop(0).hitstun(12).apply(e);
        }
    }

    private static void burst(JutsuContext ctx, Vec3 g, Vec3 core, float s) {
        ctx.fx("hajike", core).scale(s).target(g).range(140).send();
        ctx.soundAt(core, "futon.shinkuuken.hajike", 4F, 1F);
        double r = 6.2 * s;
        for (LivingEntity e : ctx.enemies(core, 10.5 * s)) {
            double l = e.position().add(0, e.getBbHeight() * 0.5, 0).distanceTo(core);
            Hit.of(ctx).share(l < r ? 0.78F : (float) Mth.clamp(0.78 - 0.09 * (l - r), 0.35, 0.78)).heavy().from(core).knockback(l < r ? 1.7 : 1.2).launch(0.45).apply(e);
        }
        // 匙で掬ったような、なめらかな椀形の跡
        Terrain.by(ctx).strength(3F).debris(12, 0.5F).noRim().crater(g, 4.4 * s, 2.3 * s);
        Terrain.by(ctx).clearPlants(g, 9 * s);
    }
}
