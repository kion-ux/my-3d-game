package dev.kiso.ninkai.jutsu.pack.doton;

import dev.kiso.ninkai.combat.Hit;
import dev.kiso.ninkai.jutsu.Jutsu;
import dev.kiso.ninkai.jutsu.JutsuContext;
import java.util.HashSet;
import java.util.Set;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/**
 * 土遁・岩拳: 自分の拳に合わせて、足元の大地から仁王の岩の腕が突き出て殴り飛ばす。
 * 土遁でいちばん出が速く、いちばん遠くへ飛ばす。空を向いて打てば真上の敵へも届く。壁を殴ると、拳はそこで止まって岩を散らす。
 */
public final class Ganken extends Jutsu {
    /** 当たりのtick。体の拳が伸び切る時と同じ */
    public static final int STRIKE = 4;
    /** 岩の腕の倍率と、拳が出ていける距離 */
    public static final float SIZE = 1.5F, REACH = 3.9F;

    public Ganken(Properties p) {
        super(p);
    }

    @Override
    public void execute(JutsuContext ctx) {
        Vec3 f = ctx.forward(), feet = ctx.caster.position();
        LivingEntity prey = ctx.target(7, 24);
        Vec3 goal = prey != null ? prey.position().add(0, prey.getBbHeight() * 0.62, 0) : ctx.caster.getEyePosition().add(ctx.look().scale(5.2)).add(0, -0.25, 0);
        double away = goal.subtract(feet).horizontalDistance(), start = Mth.clamp(away - 3.8, 0.7, 2.4);
        // 右腕に添うように、右前の地面から出る
        Vec3 base = ctx.groundOr(feet.add(f.scale(start)).add(ctx.right().scale(0.85)).add(0, 0.6, 0), 1.5, 3).subtract(0, 0.55, 0);
        Vec3 d = goal.subtract(base);
        double flat = Math.max(0.05, d.horizontalDistance()), rise = Mth.clamp(d.y, flat * 0.30, flat * 3.2);
        Vec3 dir = new Vec3(d.x, rise, d.z).normalize();
        // 壁があればそこまで
        Vec3 from = base.add(dir.scale(1.6)).add(0, 0.2, 0);
        BlockHitResult wall = ctx.level.clip(new ClipContext(from, base.add(dir.scale(REACH + 2.0)), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, ctx.caster));
        boolean blocked = wall.getType() != HitResult.Type.MISS;
        float reach = blocked ? (float) Math.max(1.4, wall.getLocation().distanceTo(base) - 1.9) : REACH;
        ctx.fx("arm", base).entity(ctx.caster).dir(dir).scale(SIZE).params(reach).range(64).send();
        ctx.soundAt(base, "doton.ganken.rise", 1.1F, 1F);
        ctx.later(STRIKE, () -> {
            Vec3 tip = base.add(dir.scale(reach + 1.9));
            Set<Integer> hit = new HashSet<>();
            boolean any = false;
            for (double s = 0.9; s <= reach + 1.7; s += 0.8) for (LivingEntity t : ctx.enemies(base.add(dir.scale(s)), 1.35)) {
                if (!hit.add(t.getId())) continue;
                any = true;
                Vec3 at = t.position().add(0, t.getBbHeight() * 0.55, 0);
                Hit.of(ctx).share(1.1F).from(base).dir(new Vec3(dir.x, 0, dir.z).add(f.scale(0.15)).normalize()).knockback(1.75).launch(Mth.clamp(0.30 + dir.y * 0.55, 0.38, 0.95)).heavy().hitstop(5).guardBreak(1.6F).apply(t);
                ctx.fx("impact", at.subtract(dir.scale(0.4))).entity(ctx.caster).dir(dir).scale(1F).send();
            }
            if (blocked) ctx.fx("impact", tip).entity(ctx.caster).dir(dir).scale(0.8F).params(1).send();
            ctx.soundAt(tip, any || blocked ? "doton.ganken.hit" : "doton.ganken.swing", any ? 1.4F : 1F, 1F);
        });
        ctx.later(STRIKE + 14, () -> ctx.soundAt(base.add(dir.scale(2)), "doton.crumble", 1F, 0.95F));
    }
}
