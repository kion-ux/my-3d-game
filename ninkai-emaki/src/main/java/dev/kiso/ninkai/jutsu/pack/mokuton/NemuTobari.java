package dev.kiso.ninkai.jutsu.pack.mokuton;

import dev.kiso.ninkai.combat.Hit;
import dev.kiso.ninkai.combat.effect.NkEffects;
import dev.kiso.ninkai.jutsu.Jutsu;
import dev.kiso.ninkai.jutsu.JutsuContext;
import java.util.HashSet;
import java.util.Set;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.block.BaseFireBlock;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * 木遁・合歓の帳: 狙った地面から合歓の木が立ち、扇のように枝をひらいて、薄紅の刷毛の花を一斉に咲かせる。
 * 夕暮れの鐘が一つ。外の枝から順に羽の葉が対になって閉じてゆき、その下の敵のまぶたも同じ順に落ちる。
 * ただし花の糸はよく燃える。燃えている物が近づけば、火は糸を伝って一面に走り、眠りは破れる。
 */
public final class NemuTobari extends Jutsu {
    public static final double R = 8;
    /** 花が咲く / 鐘 / 葉が閉じ始める / 閉じきるまで / 木が枯れ始める（放ってからの tick） */
    public static final int SAKU = 24, KANE = 40, TOJI = 42, MATSU = 58, OWARI = 178;
    /** 火が糸を伝う速さ（1 tick に進むブロック） */
    public static final float HASHIRU = 0.62F;

    public NemuTobari(Properties p) {
        super(p);
    }

    /** 木から r 離れた所の葉が閉じる時。外ほど早い */
    public static float toji(double r) {
        return TOJI + (float) (1 - Math.min(1, r / R)) * MATSU;
    }

    @Override
    public void execute(JutsuContext ctx) {
        Vec3 at = ctx.aimGround(20);
        boolean[] moeta = {false};
        ctx.later(1, () -> ctx.anim("nemu_tobari"));
        ctx.fx("ki", at).entity(ctx.caster).dir(ctx.forward()).range(96).send();
        ctx.soundAt(at, "mokuton.nemu_tobari.nobiru", 1.5F, 1F);
        ctx.later(SAKU, () -> ctx.soundAt(at.add(0, 5, 0), "mokuton.nemu_tobari.saku", 1.6F, 1F));
        ctx.later(KANE, () -> {
            if (!moeta[0]) ctx.soundAt(at.add(0, 4, 0), "mokuton.nemu_tobari.kane", 2F, 1F);
        });
        Set<Integer> done = new HashSet<>();
        ctx.every(TOJI + MATSU + 6, t -> {
            if (moeta[0] || t < SAKU) return;
            for (LivingEntity e : ctx.enemies(at.add(0, 1, 0), R)) {
                if (Math.abs(e.getY() - at.y) > 6) continue;
                double r = Math.hypot(e.getX() - at.x, e.getZ() - at.z);
                if (r > R) continue;
                // 花の香に当てられて、足が重くなる
                if (t % 10 == 0 && !done.contains(e.getId())) NkEffects.apply(e, NkEffects.EXHAUST, 30, ctx.caster);
                if (t < toji(r) || !done.add(e.getId())) continue;
                if (NkEffects.apply(e, NkEffects.SLUMBER, OWARI - t, ctx.caster)) ctx.fxOn(e, "mabuta").range(64).send();
            }
        });
        ctx.every(OWARI / 3, 3, i -> {
            if (moeta[0] || i * 3 < SAKU) return;
            Vec3 hi = hi(ctx, at, i % 3 == 0);
            if (hi == null) return;
            moeta[0] = true;
            moeru(ctx, at, hi);
        });
    }

    /** 近くに燃えている物があるか */
    @Nullable
    private static Vec3 hi(JutsuContext ctx, Vec3 at, boolean blocks) {
        for (Entity e : ctx.level.getEntities((Entity) null, new AABB(at, at).inflate(R, 0, R).expandTowards(0, 7, 0), e -> e.isOnFire() && !e.isSpectator())) if (Math.hypot(e.getX() - at.x, e.getZ() - at.z) < R) return e.position().add(0, e.getBbHeight() * 0.5, 0);
        if (!blocks) return null;
        BlockPos o = BlockPos.containing(at);
        for (BlockPos p : BlockPos.betweenClosed(o.offset(-7, -1, -7), o.offset(7, 4, 7))) if (ctx.level.getBlockState(p).getBlock() instanceof BaseFireBlock) return p.getCenter();
        return null;
    }

    /** 火が花の糸を伝って走る */
    private static void moeru(JutsuContext ctx, Vec3 at, Vec3 hi) {
        ctx.fx("moeru", at).target(hi).range(96).send();
        ctx.soundAt(hi, "mokuton.nemu_tobari.moeru", 1.8F, 1F);
        Set<Integer> done = new HashSet<>();
        ctx.every((int) (R * 2 / HASHIRU) + 2, t -> {
            for (LivingEntity e : ctx.enemies(at.add(0, 1, 0), R + 0.5)) {
                if (Math.abs(e.getY() - at.y) > 6 || Math.hypot(e.getX() - hi.x, e.getZ() - hi.z) > (t + 1) * HASHIRU || !done.add(e.getId())) continue;
                Hit.of(ctx).share(0.55F).from(hi).knockback(0.35).fire(80).hitstop(1).apply(e);
            }
        });
    }
}
