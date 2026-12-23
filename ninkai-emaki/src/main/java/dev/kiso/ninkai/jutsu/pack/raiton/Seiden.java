package dev.kiso.ninkai.jutsu.pack.raiton;

import dev.kiso.ninkai.combat.Flood;
import dev.kiso.ninkai.combat.Hit;
import dev.kiso.ninkai.combat.effect.NkEffects;
import dev.kiso.ninkai.jutsu.Jutsu;
import dev.kiso.ninkai.jutsu.JutsuContext;
import java.util.List;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/** 雷遁・静電: 指先で弾けた静電気を、目の前の相手へ触れるように流す。出が速く、相手の手を一瞬止める。濡れた相手には倍。 */
public final class Seiden extends Jutsu {
    private static final double REACH = 5;

    public Seiden(Properties p) {
        super(p);
    }

    @Override
    public void execute(JutsuContext ctx) {
        LivingEntity t = ctx.target(REACH, 35);
        if (t == null) {
            List<LivingEntity> near = ctx.enemiesInCone(ctx.eye(), ctx.look(), REACH, 70);
            near.removeIf(e -> !ctx.caster.hasLineOfSight(e));
            if (!near.isEmpty()) t = near.get(0);
        }
        Vec3 hand = ctx.rightHand();
        if (t == null) {
            // 相手がいなくても火花は散る。照準の先の壁や地面、無ければ宙で弾ける
            BlockHitResult b = ctx.level.clip(new ClipContext(ctx.eye(), ctx.eye().add(ctx.look().scale(REACH)), ClipContext.Block.COLLIDER, ClipContext.Fluid.ANY, ctx.caster));
            Vec3 at = b.getType() == HitResult.Type.MISS ? hand.add(ctx.look().scale(1.6)) : b.getLocation();
            boolean wet = Flood.wet(ctx.level, at);
            ctx.fxOn("zap").pos(at).scale(wet ? 1.3F : 0.8F).params(wet ? 1 : 0).send();
            ctx.soundAt(at, "raiton.seiden.zap", 0.8F, 1.1F);
            ctx.later(2, () -> conduct(ctx, at, null));
            return;
        }
        LivingEntity target = t;
        // 触れる所は体のおもて。少し手前に出して、松葉が体に埋もれないようにする
        AABB box = t.getBoundingBox();
        double low = box.minY + t.getBbHeight() * 0.35, high = box.minY + t.getBbHeight() * 0.72;
        Vec3 heart = new Vec3(t.getX(), Mth.clamp(hand.y, low, high), t.getZ()), toHand = hand.subtract(heart).multiply(1, 0, 1).normalize();
        Vec3 at = heart.add(toHand.scale(t.getBbWidth() * 0.5 + 0.14));
        boolean wet = NkEffects.isWet(t);
        ctx.fxOn("zap").pos(at).target(t).scale(wet ? 1.55F : 1F).params(wet ? 1 : 0).send();
        ctx.soundAt(at, wet ? "raiton.seiden.wet" : "raiton.seiden.zap", 1F, 0.95F + ctx.random.nextFloat() * 0.1F);
        // 指先のはぜが相手へ届くのは2tick後。濡れた相手は Hit の相性（1.4倍）と合わせて倍になる
        ctx.later(2, () -> {
            if (!target.isAlive()) return;
            Hit.of(ctx).share(wet ? 1.43F : 1F).from(hand).knockback(0.18).hitstun(8).effect(NkEffects.PARALYSIS, 10).silent().apply(target);
            conduct(ctx, target.position(), target);
        });
    }

    private static void conduct(JutsuContext ctx, Vec3 at, LivingEntity first) {
        for (LivingEntity o : Flood.conduct(ctx, at, 1, 5)) {
            if (o != first) Hit.of(ctx).share(0.4F).effect(NkEffects.PARALYSIS, 10).apply(o);
        }
    }
}
