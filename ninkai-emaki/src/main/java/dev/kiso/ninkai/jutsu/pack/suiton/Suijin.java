package dev.kiso.ninkai.jutsu.pack.suiton;

import dev.kiso.ninkai.combat.Targets;
import dev.kiso.ninkai.combat.terrain.Terrain;
import dev.kiso.ninkai.jutsu.Jutsu;
import dev.kiso.ninkai.jutsu.JutsuContext;
import dev.kiso.ninkai.combat.Hit;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/**
 * 水遁・水刃: 指先の細い水で右から左へ薙ぐ。通った面の相手をすべて貫き、薙いだ向きへ押し流す。しゃがみながらなら真上から縦に断つ。
 */
public final class Suijin extends Jutsu {
    public static final int TICKS = 5;
    public static final float LENGTH = 13F;
    private static final float HALF = 58F;

    public Suijin(Properties p) {
        super(p);
    }

    /** 発動から t tick の時の、薙ぎの進み 0..1 */
    public static float progress(float t) {
        float k = Mth.clamp(t / TICKS, 0, 1);
        return k * k * (3 - 2 * k);
    }

    /** 進み k の所を通る tick（{@link #progress} の逆） */
    public static float passes(float k) {
        float a = 0, b = 1;
        for (int i = 0; i < 14; i++) {
            float m = (a + b) * 0.5F;
            if (m * m * (3 - 2 * m) < k) a = m;
            else b = m;
        }
        return a * TICKS;
    }

    /** 進み k の時の糸の向き。side は始まりの側 */
    public static Vec3 ray(Vec3 f, Vec3 side, float k) {
        float a = Mth.lerp(k, HALF, -HALF) * Mth.DEG_TO_RAD;
        return f.scale(Mth.cos(a)).add(side.scale(Mth.sin(a)));
    }

    @Override
    public void execute(JutsuContext ctx) {
        Vec3 from = ctx.rightHand(), f = ctx.aimFrom(from, 24), r = new Vec3(-f.z, 0, f.x);
        r = r.lengthSqr() < 1.0E-4 ? ctx.right() : r.normalize();
        Vec3 up = r.cross(f).normalize();
        double roll = Math.toRadians(ctx.sneaking() ? 84 : 13);
        Vec3 side = r.scale(Math.cos(roll)).add(up.scale(Math.sin(roll))).normalize();
        Set<Integer> cut = new HashSet<>();
        ctx.fxOn("fan").pos(from).dir(f).params((float) side.x, (float) side.y, (float) side.z).range(80).send();
        ctx.sound("suiton.suijin.slice", 1.2F, 1F);
        ctx.every(TICKS + 1, 1, t -> {
            float k0 = progress(t - 0.5F), k1 = progress(t + 0.5F);
            int n = Math.max(1, Mth.ceil((k1 - k0) * HALF * 2 / 3.5F));
            List<BlockPos> soft = new ArrayList<>();
            for (int i = 0; i <= n; i++) sweep(ctx, from, ray(f, side, Mth.lerp(i / (float) n, k0, k1)), side, cut, soft);
            if (!soft.isEmpty()) Terrain.sweepLight(ctx.level, ctx.caster, soft, side.scale(-0.35).add(0, 0.1, 0));
        });
    }

    private static void sweep(JutsuContext ctx, Vec3 from, Vec3 dir, Vec3 side, Set<Integer> cut, List<BlockPos> soft) {
        BlockHitResult h = ctx.level.clip(new ClipContext(from, from.add(dir.scale(LENGTH)), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, ctx.caster));
        Vec3 end = h.getLocation();
        for (LivingEntity t : Targets.capsule(ctx.caster, ctx.level, from, end, 0.30)) {
            if (!cut.add(t.getId())) continue;
            Hit.of(ctx).share(1F).slash().dir(side.scale(-1).add(dir.scale(0.7)).normalize()).knockback(0.55).launch(0.12).hitstop(2).apply(t);
            ctx.soundAt(Targets.center(t), "suiton.suijin.cut", 1F, 0.95F + ctx.random.nextFloat() * 0.1F);
        }
        double len = end.distanceTo(from);
        BlockPos last = null;
        for (double d = 0.6; d < len; d += 0.6) {
            BlockPos p = BlockPos.containing(from.add(dir.scale(d)));
            if (!p.equals(last) && !soft.contains(p) && Terrain.isLight(ctx.level.getBlockState(p))) soft.add(p);
            last = p;
        }
        if (h.getType() != HitResult.Type.MISS && !soft.contains(h.getBlockPos()) && Terrain.isLight(ctx.level.getBlockState(h.getBlockPos()))) soft.add(h.getBlockPos());
    }
}
