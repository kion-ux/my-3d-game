package dev.kiso.ninkai.combat;

import dev.kiso.ninkai.combat.effect.NkEffects;
import dev.kiso.ninkai.combat.entity.JutsuZone;
import dev.kiso.ninkai.jutsu.JutsuContext;
import dev.kiso.ninkai.util.NkId;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * 水浸しの場所。水遁が残し、雷遁がその全域へ伝わり、氷遁が凍らせる。水のブロックは置かず、浅い水の層として扱う。
 * 見た目は {@code suiton/flood}（半径 = {@code zone.radius(partial)}、深さ = {@code zone.height(partial) - 0.6}）。
 */
public final class Flood {
    public static final ResourceLocation KIND = NkId.of("suiton/flood");

    private Flood() {}

    /** 半径 radius を ticks の間、水浸しにする。中に居る者は濡れる。@param depth 0.05=水たまり … 1=腰まで */
    public static JutsuZone soak(JutsuContext ctx, Vec3 at, float radius, float depth, int ticks) {
        LivingEntity owner = ctx.caster;
        return JutsuZone.make(ctx, "suiton/flood").cylinder(radius, depth + 0.6F).grow(0.3F, 12).life(ticks).fade(30).every(10)
            .filter(t -> t != owner).onHit((z, t) -> NkEffects.apply(t, NkEffects.WET, 80, z.getOwner())).place(at);
    }

    /** その点が水浸しの領域の中か */
    public static boolean covers(Level level, Vec3 p) {
        return !zones(level, p, 0.5).isEmpty();
    }

    /** その点が水につかっているか（水のブロック・水浸しの領域） */
    public static boolean wet(Level level, Vec3 p) {
        return level.getFluidState(BlockPos.containing(p)).is(FluidTags.WATER) || covers(level, p);
    }

    /** at から reach 以内に縁が届く水浸しと、そこに重なってつながる水浸しすべて */
    public static List<JutsuZone> connected(Level level, Vec3 at, double reach) {
        Set<JutsuZone> found = new LinkedHashSet<>(zones(level, at, reach));
        ArrayDeque<JutsuZone> open = new ArrayDeque<>(found);
        while (!open.isEmpty() && found.size() < 24) {
            JutsuZone z = open.poll();
            for (JutsuZone n : zones(level, z.position(), z.radius())) if (found.add(n)) open.add(n);
        }
        return new ArrayList<>(found);
    }

    /**
     * 水を伝わって届く敵。at に電気が落ちた時、水浸しならつながった全域、水のブロックなら waterReach 以内で水に触れている者。
     * どちらにも触れていなければ空。
     */
    public static List<LivingEntity> conduct(JutsuContext ctx, Vec3 at, double reach, double waterReach) {
        Set<LivingEntity> hit = new LinkedHashSet<>();
        for (JutsuZone z : connected(ctx.level, at, reach)) {
            for (LivingEntity e : ctx.enemies(z.position(), z.radius() + 0.5F)) if (z.contains(e.position().add(0, 0.1, 0))) hit.add(e);
        }
        if (touchesWater(ctx.level, at, reach)) {
            for (LivingEntity e : ctx.enemies(at, (float) waterReach)) if (e.isInWater()) hit.add(e);
        }
        return new ArrayList<>(hit);
    }

    private static boolean touchesWater(Level level, Vec3 at, double reach) {
        int r = (int) Math.ceil(Math.min(reach, 6));
        for (BlockPos p : BlockPos.betweenClosed(BlockPos.containing(at).offset(-r, -2, -r), BlockPos.containing(at).offset(r, 1, r))) {
            if (level.getFluidState(p).is(FluidTags.WATER) && p.getCenter().distanceToSqr(at) <= (reach + 1) * (reach + 1)) return true;
        }
        return false;
    }

    private static List<JutsuZone> zones(Level level, Vec3 p, double reach) {
        return level.getEntitiesOfClass(JutsuZone.class, new AABB(p, p).inflate(reach + 24, 6, reach + 24), z -> z.isAlive() && !z.ending() && KIND.equals(z.fxKind())
            && z.position().subtract(p).horizontalDistance() <= z.radius() + reach && Math.abs(z.getY() - p.y) < z.height() + 3);
    }
}
