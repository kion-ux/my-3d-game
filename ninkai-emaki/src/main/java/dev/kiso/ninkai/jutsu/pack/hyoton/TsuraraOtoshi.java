package dev.kiso.ninkai.jutsu.pack.hyoton;

import dev.kiso.ninkai.combat.Hit;
import dev.kiso.ninkai.combat.terrain.Terrain;
import dev.kiso.ninkai.jutsu.Jutsu;
import dev.kiso.ninkai.jutsu.JutsuContext;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/** 氷遁・氷柱落とし: 狙いの上に雪雲が渦を巻き、その底から十四本の氷柱が育っては落ちる。最後は身の丈を超える一本。 */
public final class TsuraraOtoshi extends Jutsu {
    public static final int HON = 14, OCHIRU = 5, KUDAKERU = 62;
    public static final double HIROSA = 3.5, TAKASA = 9;

    public TsuraraOtoshi(Properties p) {
        super(p);
    }

    /** i 本目が離れる時 */
    public static int at(int i) {
        return i == HON - 1 ? 32 : 9 + (int) (i * 1.35);
    }

    /** i 本目の長さ */
    public static float size(int i, int seed) {
        return i == HON - 1 ? 3.9F : 1.15F + 1.25F * hash(seed + i * 7);
    }

    /** 真ん中から見た、i 本目の落ちる所（x, z） */
    public static Vec3 spot(int i, int seed) {
        if (i == HON - 1) return Vec3.ZERO;
        double a = i * 2.39996 + seed, r = HIROSA * Math.sqrt((i + 0.6) / (HON - 1.0));
        return new Vec3(Math.cos(a) * r, 0, Math.sin(a) * r);
    }

    private static float hash(int i) {
        i = (i ^ 61) ^ i >>> 16;
        i *= 9;
        i ^= i >>> 4;
        i *= 0x27d4eb2d;
        return ((i ^ i >>> 15) & 0xFFFF) / 65536F;
    }

    @Override
    public void execute(JutsuContext ctx) {
        LivingEntity foe = ctx.target(24, 20F);
        Vec3 aim = foe != null ? foe.position() : ctx.aimGround(22), mid = ctx.groundOr(aim.add(0, 0.6, 0), 2, 14), up = mid.add(0, 1, 0);
        HitResult roof = ctx.level.clip(new ClipContext(up, up.add(0, TAKASA + 1, 0), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, ctx.caster));
        double high = roof.getType() == HitResult.Type.MISS ? TAKASA : Mth.clamp(roof.getLocation().y - mid.y - 0.7, 3, TAKASA);
        int seed = ctx.random.nextInt(1024);
        ctx.fx("call", mid).target(mid.add(0, high, 0)).dir(ctx.forward()).params(seed).range(96).send();
        ctx.soundAt(mid.add(0, high * 0.6, 0), "hyoton.tsurara_otoshi.kumo", 2F, 1F);
        for (int i = 0; i < HON; i++) {
            int k = i;
            boolean big = i == HON - 1;
            Vec3 s = mid.add(spot(i, seed)), g = ctx.groundOr(s.add(0, 1.5, 0), 1, 6);
            if (i % 3 == 0 || big) ctx.later(at(i), () -> ctx.soundAt(g.add(0, high * 0.7, 0), "hyoton.tsurara_otoshi.ochiru", big ? 1.8F : 1F, big ? 0.7F : 1F + 0.05F * (k % 4)));
            ctx.later(at(i) + OCHIRU, () -> {
                ctx.soundAt(g, "hyoton.tsurara_otoshi.sasaru", big ? 2.6F : 1.3F, big ? 0.72F : 0.95F + 0.06F * (k % 4));
                for (LivingEntity t : ctx.enemies(g.add(0, 0.8, 0), big ? 2.6 : 1.35))
                    Hit.of(ctx).share(big ? 0.55F : 0.26F).from(g.add(0, 3, 0)).push(new Vec3(0, -0.25, 0)).knockback(0.05).chill(1).every("tsurara", big ? 0 : 5).apply(t);
                if (big) Terrain.by(ctx).lasting(140).debris(10, 0.3F).surface(g, 3.4, (b, r) -> r.nextInt(4) == 0 ? null : (r.nextInt(3) == 0 ? Blocks.PACKED_ICE : Blocks.SNOW_BLOCK).defaultBlockState());
            });
        }
        // 刺さった氷柱が、いっせいに割れて跳ねる
        ctx.later(KUDAKERU, () -> {
            ctx.soundAt(mid.add(0, 0.5, 0), "hyoton.shatter", 2F, 0.85F);
            for (LivingEntity t : ctx.enemies(mid.add(0, 0.8, 0), HIROSA + 0.6)) Hit.of(ctx).share(0.22F).from(mid).knockback(0.25).chill(1).apply(t);
        });
    }
}
