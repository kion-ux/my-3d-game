package dev.kiso.ninkai.jutsu.pack.katon;

import dev.kiso.ninkai.combat.entity.JutsuProjectile;
import dev.kiso.ninkai.combat.terrain.Terrain;
import dev.kiso.ninkai.fx.CutGuard;
import dev.kiso.ninkai.fx.Fx;
import dev.kiso.ninkai.jutsu.Jutsu;
import dev.kiso.ninkai.jutsu.JutsuContext;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

/** 火遁・紅蓮大玉: 溜めるほど大きな火球を吐く。通った地面を焦がし、着弾で火柱と衝撃の輪を上げる。溜めきると「満開」になり、大蓮が咲いて吸い寄せてから爆ぜる。 */
public final class GurenOhdama extends Jutsu {
    /** 満開の花が爆ぜる tick。見た目（GurenOhdamaFx）と動き（guren_renge/open.json）も同じ数 */
    private static final int SAKU = 19;

    public GurenOhdama(Properties p) {
        super(p);
    }

    @Override
    public void execute(JutsuContext ctx) {
        float r = ctx.byCharge(0.9F, 2.7F);
        Vec3 mouth = ctx.mouth();
        Vec3 dir = ctx.aimFrom(mouth, 48);
        boolean full = ctx.charge >= 0.97F;
        ctx.fxOn("breath").pos(mouth).dir(dir).scale(r).params(full ? 1 : 0).range(128).send();
        ctx.sound("katon.guren_ohdama.breath", 1.2F, 1.1F - 0.25F * ctx.charge);
        // 吐いた息が膨らんで玉になってから飛び出す
        ctx.later(3, () -> JutsuProjectile.make(ctx, "katon/guren_ohdama/ball").from(mouth.add(dir.scale(0.8 + r * 0.8))).speed(ctx.byCharge(1.15F, 0.85F)).radius(r * 0.9F).life(60).scale(r)
            .onHitEntity((p, t) -> p.hit().share(0.5F).knockback(0.8).fire(80).heavy().apply(t))
            .onImpact(p -> {
                if (full) mankai(ctx, p);
                else burst(ctx, p);
            }).burstOnExpire().shoot());
    }

    /** 満開（溜めきった時だけ）: 着いた所に大蓮が咲いて敵を花の芯へ吸い寄せ、すぼんで、爆ぜる */
    private static void mankai(JutsuContext ctx, JutsuProjectile p) {
        Vec3 at = p.position(), g = ctx.ground(at, 1.5, 6), foot = g == null ? at : g;
        float r = p.fxScale();
        CutGuard.offer(ctx, 50);
        ctx.fx("mankai", foot).entity(ctx.caster).dir(ctx.forward()).scale(r).params(g == null ? 0 : 1).range(192).send();
        ctx.soundAt(foot, "katon.guren_ohdama.saku", 4F, 1F);
        // 咲いた熱が先に当たる。近い敵ほど逃げられない
        for (LivingEntity t : ctx.enemies(at, r * 2.5)) p.hit().share(0.35F).from(at).fire(60).apply(t);
        ctx.detached(3, 1, 13, i -> {
            for (LivingEntity t : ctx.enemies(foot.add(0, 1, 0), r * 3.2)) {
                Vec3 in = foot.subtract(t.position()).multiply(1, 0, 1);
                double soft = 1 - Mth.clamp(t.getAttributeValue(Attributes.KNOCKBACK_RESISTANCE), 0, 1);
                if (in.lengthSqr() > 1) t.push(in.normalize().scale(0.06).x, 0.006, in.normalize().scale(0.06).z);
                // 芯まで来た敵は、昇る炎に花の上へ持ち上げられる。踏ん張りの強い相手は浮かない
                if (soft > 0.05 && in.lengthSqr() < r * r * 3) {
                    Vec3 lift = new Vec3(in.x * 0.18, Mth.clamp((foot.y + r * 1.75 - t.getY()) * 0.26, -0.05, 0.75), in.z * 0.18).scale(soft);
                    // よろけの間は速度が効かないので、人以外は体ごと運ぶ
                    if (!(t instanceof Player)) t.move(MoverType.SELF, lift);
                    t.setDeltaMovement(t instanceof Player ? lift : Vec3.ZERO);
                    t.resetFallDistance();
                }
                t.hurtMarked = true;
            }
        });
        ctx.detached(SAKU, 1, 1, i -> {
            ctx.soundAt(foot, "katon.guren_ohdama.mankai", 4F, 1F);
            for (LivingEntity t : ctx.enemies(foot.add(0, 1, 0), r * 2.9)) {
                t.resetFallDistance();
                p.hit().share(0.45F).from(foot).knockback(1.1).launch(0.5).fire(100).heavy().apply(t);
            }
            if (g == null) return;
            Terrain.by(ctx).lining(Terrain.SCORCHED).debris(Mth.ceil(r * 9), 0.5F + r * 0.12F).crater(foot, r * 1.35, r * 0.65);
            Terrain.by(ctx).ignite(foot, r * 2.2, 0.18F);
        });
    }

    private static void burst(JutsuContext ctx, JutsuProjectile p) {
        Vec3 at = p.position();
        float r = p.fxScale();
        Fx.at(p.serverLevel(), "katon/guren_ohdama/burst", at).dir(p.velocity().lengthSqr() < 1.0E-4 ? ctx.look() : p.velocity().normalize()).scale(r).range(128).send();
        ctx.soundAt(at, "katon.guren_ohdama.burst", 2.5F, 1.1F - 0.1F * r);
        for (LivingEntity t : ctx.enemies(at, r * 2.3)) p.hit().share(0.75F).from(at).knockback(0.7 + r * 0.25).launch(0.3 + r * 0.06).fire(100).heavy().apply(t);
        Vec3 ground = ctx.ground(at, 1, r + 1.5);
        if (ground == null) return;
        if (r > 1.2F) Terrain.by(ctx).lining(Terrain.SCORCHED).debris(Mth.ceil(r * 7), 0.5F + r * 0.1F).crater(ground, r * 1.15, r * 0.55);
        Terrain.by(ctx).ignite(ground, r * 2, 0.18F);
    }
}
