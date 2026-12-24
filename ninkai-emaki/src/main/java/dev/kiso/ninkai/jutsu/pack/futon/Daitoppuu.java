package dev.kiso.ninkai.jutsu.pack.futon;

import dev.kiso.ninkai.combat.Boss;
import dev.kiso.ninkai.combat.Hands;
import dev.kiso.ninkai.combat.Hit;
import dev.kiso.ninkai.combat.Targets;
import dev.kiso.ninkai.combat.entity.JutsuBeam;
import dev.kiso.ninkai.combat.entity.JutsuProjectile;
import dev.kiso.ninkai.combat.terrain.Terrain;
import dev.kiso.ninkai.jutsu.Jutsu;
import dev.kiso.ninkai.jutsu.JutsuContext;
import dev.kiso.ninkai.jutsu.School;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.BaseFireBlock;
import net.minecraft.world.level.block.CampfireBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/**
 * 風遁・大突風: 胸いっぱいに吸い、前方の円錐へ暴風を吹き続ける。敵は後ずさり、壁に当たれば叩きつけられる。
 * 飛んでくる矢や小さな術は吹き戻し、味方の火の術は煽って育て、燃えている物の火は風下へ走らせる。
 */
public final class Daitoppuu extends Jutsu {
    public static final double REACH = 13, FRONT = 2.2;
    public static final float SPREAD = 23;
    /** 吸い込む長さ。この後に吹き出す */
    public static final int INHALE = 4;

    public Daitoppuu(Properties p) {
        super(p);
    }

    private static final class Gale {
        @Nullable JutsuBeam wind;
        int ticks;
        final Map<Integer, Integer> slammed = new HashMap<>();
        final Set<Integer> fanned = new HashSet<>();
        final Set<BlockPos> burnt = new HashSet<>();
    }

    @Override
    public void channelStart(JutsuContext ctx) {
        ctx.data(Gale.class, Gale::new);
        ctx.fxOn("inhale").pos(ctx.mouth()).dir(ctx.look()).send();
        ctx.sound("futon.daitoppuu.inhale", 0.9F, 1F);
    }

    @Override
    public void channelTick(JutsuContext ctx) {
        Gale g = ctx.data(Gale.class);
        if (g == null) return;
        g.ticks++;
        if (g.ticks < INHALE) return;
        if (g.wind == null) {
            g.wind = JutsuBeam.make(ctx, "futon/daitoppuu/gale").hand(Hands.MOUTH).length(REACH).extend(FRONT).turn(7).radius(0.6F).pierce().every(20).life(maxChannelTicks() + 20).fade(16).start();
            ctx.sound("futon.daitoppuu.blow", 1.5F, 1F);
            return;
        }
        if (g.wind.isRemoved()) return;
        int age = g.ticks - INHALE;
        Vec3 from = g.wind.position(), dir = g.wind.direction();
        double reach = Math.min(REACH, age * FRONT);
        for (LivingEntity t : ctx.enemiesInCone(from, dir, reach, SPREAD)) push(ctx, g, t, from, dir, age);
        AABB box = new AABB(from, from.add(dir.scale(reach))).inflate(reach * 0.42);
        for (Entity o : ctx.level.getEntities(ctx.caster, box, o -> o instanceof ItemEntity || o instanceof Projectile || o instanceof JutsuProjectile)) if (inside(o.position(), from, dir, reach)) blow(ctx, g, o, dir);
        if (age % 3 == 1) sweep(ctx, g, from, dir, reach, age);
    }

    private static boolean inside(Vec3 p, Vec3 from, Vec3 dir, double reach) {
        Vec3 v = p.subtract(from);
        double s = v.dot(dir);
        return s > 0.3 && s < reach && v.subtract(dir.scale(s)).lengthSqr() < Mth.square(0.8 + s * Math.tan(Math.toRadians(SPREAD)));
    }

    private static void push(JutsuContext ctx, Gale g, LivingEntity t, Vec3 from, Vec3 dir, int age) {
        double d = Targets.center(t).distanceTo(from), hold = 1 - Mth.clamp(t.getAttributeValue(Attributes.KNOCKBACK_RESISTANCE), 0, 1) * 0.8;
        if (Boss.is(t)) hold *= 0.25;
        Vec3 v = t.getDeltaMovement(), want = dir.multiply(1, 0.5, 1).normalize().scale((0.62 - 0.026 * d) * hold);
        // 向かい風: 風に逆らう向きの動きだけを奪う
        t.setDeltaMovement(Mth.lerp(0.45 * hold, v.x, want.x), Math.max(v.y, -0.3) + (t.onGround() ? 0.05 : 0.035) * hold, Mth.lerp(0.45 * hold, v.z, want.z));
        t.hurtMarked = true;
        t.resetFallDistance();
        if (age % 8 == 1) Hit.of(ctx).via(g.wind).share(0.10F).from(from).dir(dir).knockback(0).hitstop(0).silent().apply(t);
        if (age < 3 || !t.horizontalCollision || g.slammed.getOrDefault(t.getId(), -99) > age - 18) return;
        Vec3 c = Targets.center(t), flat = dir.multiply(1, 0, 1).normalize();
        BlockHitResult wall = ctx.level.clip(new ClipContext(c, c.add(flat.scale(t.getBbWidth() / 2 + 0.9)), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, t));
        if (wall.getType() == HitResult.Type.MISS || Math.abs(wall.getDirection().getStepY()) > 0) return;
        g.slammed.put(t.getId(), age);
        Vec3 n = Vec3.atLowerCornerOf(wall.getDirection().getNormal());
        ctx.fx("slam", wall.getLocation()).dir(n).scale(Math.max(0.8F, t.getBbHeight() / 1.8F)).send();
        ctx.soundAt(wall.getLocation(), "futon.daitoppuu.slam", 1.2F, 1F);
        Hit.of(ctx).via(g.wind).share(0.38F).from(from).dir(dir).knockback(0).stagger(14).heavy().apply(t);
    }

    /** 落ち物は飛び、矢は吹き戻り、味方の火の術は煽られて育つ */
    private static void blow(JutsuContext ctx, Gale g, Entity o, Vec3 dir) {
        if (o instanceof JutsuProjectile p) {
            LivingEntity owner = p.owner();
            if (!g.fanned.add(p.getId()) || owner == null) return;
            if (ctx.isEnemy(owner)) {
                if (p.radius() < 0.75F) p.deflect(ctx.caster, dir.scale(Math.max(0.8, p.getDeltaMovement().length())));
                else p.setDeltaMovement(p.getDeltaMovement().scale(0.55));
            } else if (p.school() == School.KATON && p.getDeltaMovement().dot(dir) > 0) {
                p.boost *= 1.4F;
                p.setDeltaMovement(p.getDeltaMovement().scale(1.25));
                ctx.fx("kindle", p.position()).dir(dir).scale(1.2F).send();
                ctx.soundAt(p.position(), "futon.daitoppuu.kindle", 1.1F, 1.1F);
            }
            return;
        }
        if (o instanceof Projectile p) {
            if (p.getOwner() == ctx.caster || p.onGround() || p.getDeltaMovement().lengthSqr() < 0.01) return;
            if (g.fanned.add(p.getId())) {
                p.setDeltaMovement(dir.scale(Math.max(0.7, p.getDeltaMovement().length() * 0.8)));
                p.setOwner(ctx.caster);
            }
        } else o.setDeltaMovement(o.getDeltaMovement().scale(0.7).add(dir.scale(0.22)).add(0, 0.045, 0));
        o.hurtMarked = true;
    }

    /** 風が通った所の軽い物を飛ばし、火を風下へ走らせる */
    private static void sweep(JutsuContext ctx, Gale g, Vec3 from, Vec3 dir, double reach, int age) {
        List<BlockPos> light = new ArrayList<>();
        int fires = 0;
        double wide = reach * Math.tan(Math.toRadians(SPREAD)) + 1;
        AABB box = new AABB(from, from.add(dir.scale(reach))).inflate(wide * Math.abs(dir.z) + 1, wide * 0.7 + 1, wide * Math.abs(dir.x) + 1);
        // 出だしは進む先端だけ、吹き続けている間はまばらに見て回る
        boolean opening = age * FRONT < REACH + 6;
        for (BlockPos p : BlockPos.betweenClosed(BlockPos.containing(box.getMinPosition()), BlockPos.containing(box.getMaxPosition()))) {
            if (!opening && ctx.random.nextInt(4) != 0) continue;
            Vec3 c = Vec3.atCenterOf(p);
            if (!inside(c, from, dir, reach)) continue;
            BlockState s = ctx.level.getBlockState(p);
            if (s.isAir()) continue;
            boolean fire = s.getBlock() instanceof BaseFireBlock || CampfireBlock.isLitCampfire(s);
            if (fire) {
                if (fires < 2 && g.burnt.size() < 14 && g.burnt.add(p.immutable())) {
                    fires++;
                    spread(ctx, c, dir);
                }
            } else if (light.size() < 40 && Terrain.isLight(s) && Targets.clear(ctx.level, from, c, ctx.caster)) light.add(p.immutable());
        }
        if (!light.isEmpty()) Terrain.sweepLight(ctx.level, ctx.caster, light, dir.scale(0.9));
        for (LivingEntity t : ctx.enemiesInCone(from, dir, reach, SPREAD)) {
            if (!t.isOnFire() || !g.fanned.add(-t.getId())) continue;
            t.igniteForSeconds(6);
            spread(ctx, Targets.center(t), dir);
        }
    }

    private static void spread(JutsuContext ctx, Vec3 at, Vec3 dir) {
        Vec3 flat = dir.multiply(1, 0, 1).normalize();
        ctx.fx("kindle", at).dir(dir).scale(1F).send();
        ctx.soundAt(at, "futon.daitoppuu.kindle", 1F, 1F);
        for (LivingEntity t : ctx.enemiesInCone(at.subtract(flat), flat, 5.5, 30)) Hit.of(ctx).share(0.22F).from(at).dir(dir).knockback(0.2).fire(100).every("daitoppuu.fire", 10).apply(t);
        for (int i = 1; i <= 2; i++) {
            Vec3 p = at.add(flat.scale(1.9 * i));
            ctx.later(2 * i, () -> {
                Vec3 q = ctx.ground(p, 2, 3);
                if (q != null) Terrain.by(ctx).ignite(q, 1.3, 0.4F);
            });
        }
    }

    @Override
    public void channelEnd(JutsuContext ctx) {
        Gale g = ctx.data(Gale.class);
        if (g == null || g.wind == null) return;
        g.wind.finish();
        if (!ctx.aborted()) ctx.sound("futon.daitoppuu.end", 1.1F, 1F);
    }
}
