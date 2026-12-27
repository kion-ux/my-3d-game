package dev.kiso.ninkai.jutsu.pack.teiban;

import dev.kiso.ninkai.combat.Hit;
import dev.kiso.ninkai.combat.Targets;
import dev.kiso.ninkai.combat.effect.NkEffects;
import dev.kiso.ninkai.jutsu.Jutsu;
import dev.kiso.ninkai.jutsu.JutsuContext;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

/**
 * 封癒術・紫陽花の煙: 薬包を握りつぶし、掌から吹く。煙は紫陽花の茂みになって咲き、足もとの土で色が変わる。
 * 土と草の上は青（痺れ）、石と砂の上は赤（蝕み）、混ざった所は紫（眠気）。六秒で雨だれのように崩れる。
 */
public final class Ajisai extends Jutsu {
    /** 握りつぶす・吹く */
    public static final int NIGIRU = 5, HUKU = 10;
    /** 花の玉の数、咲いている長さ、玉ひとつが咲ききる長さ、煙の速さ（ブロック/tick） */
    public static final int TAMA = 7, SAKU = 120, HIRAKU = 9;
    public static final double HAYASA = 1.1;
    private static final double HANI = 14, HIROSA = 3.6;

    public Ajisai(Properties p) {
        super(p);
    }

    /** 煙が届くまでの tick */
    public static int todoku(double far) {
        return HUKU + (int) Math.round(far / HAYASA);
    }

    /** 足もとの色。0=青（土と草） 1=赤（石と砂） */
    private static float tuti(JutsuContext ctx, Vec3 g) {
        BlockState s = ctx.level.getBlockState(BlockPos.containing(g.x, g.y - 0.2, g.z));
        if (s.is(BlockTags.DIRT) || s.is(BlockTags.LEAVES) || s.is(BlockTags.LOGS) || s.is(BlockTags.PLANKS) || s.is(BlockTags.WOOL) || !s.getFluidState().isEmpty()) return 0;
        SoundType t = s.getSoundType(ctx.level, BlockPos.containing(g), null);
        return t == SoundType.GRASS || t == SoundType.GRAVEL && !s.is(BlockTags.SAND) || t == SoundType.WOOD || t == SoundType.MOSS || t == SoundType.MUD || t == SoundType.ROOTED_DIRT ? 0 : 1;
    }

    @Override
    public void execute(JutsuContext ctx) {
        LivingEntity mato = ctx.target(HANI, 14);
        Vec3 saki = mato != null ? mato.position() : ctx.aimGround(HANI), me = ctx.caster.position();
        Vec3 at = ctx.groundOr(saki.add(0, 1, 0), 2, 8);
        double muki = Math.atan2(at.x - me.x, at.z - me.z);
        // 真ん中にひとつ、まわりに六つ。玉ごとに、その下の土の色で咲く
        float[] p = new float[TAMA * 5];
        float aka = 0;
        for (int i = 0; i < TAMA; i++) {
            double a = muki + i * 2.399 + ctx.random.nextDouble() * 0.4, r = i == 0 ? 0 : 1.35 + 0.95 * ((i * 5 % 6) / 5.0);
            double x = at.x + Math.sin(a) * r, z = at.z + Math.cos(a) * r, y = Targets.groundY(ctx.level, x, at.y + 0.5, z, 2, 3);
            Vec3 g = new Vec3(x, Double.isNaN(y) ? at.y : y, z);
            float t = tuti(ctx, g);
            aka += i == 0 ? 2 * t : t;
            p[i * 5] = (float) (x - at.x);
            p[i * 5 + 1] = (float) (g.y - at.y);
            p[i * 5 + 2] = (float) (z - at.z);
            p[i * 5 + 3] = i == 0 ? 1.45F : 0.80F + 0.28F * ctx.random.nextFloat();
            p[i * 5 + 4] = t;
        }
        float iro = aka / (TAMA + 1);
        int k = iro < 0.25F ? 0 : iro > 0.75F ? 2 : 1, tuku = todoku(ctx.mouth().distanceTo(at));
        ctx.later(NIGIRU, () -> ctx.sound("fuuin.ajisai.nigiru", 0.9F, 1));
        ctx.later(HUKU, () -> ctx.sound("fuuin.ajisai.huku", 1, 1));
        ctx.fx("saku", at).entity(ctx.caster).params(p).range(64).send();
        ctx.detached(tuku, 1, 1, i -> ctx.soundAt(at, "fuuin.ajisai.saku", 1.2F, 1.04F - 0.05F * k));
        ctx.detached(tuku + SAKU - 8, 1, 1, i -> ctx.soundAt(at, "fuuin.ajisai.sizuku", 1, 1));
        Map<Integer, Integer> suu = new HashMap<>();
        ctx.detached(tuku + 4, 10, SAKU / 10, i -> {
            for (LivingEntity e : ctx.enemies(at.add(0, 0.8, 0), HIROSA)) {
                int n = suu.merge(e.getId(), 1, Integer::sum);
                Hit h = Hit.of(ctx).silent().noCombo().from(at).knockback(0).hitstun(0).color(k == 0 ? 0x7FA8DC : k == 2 ? 0xE07FA0 : 0xB08CD0);
                switch (k) {
                    case 0 -> h.share(i == 0 ? 0.30F : 0.03F).effect(NkEffects.PARALYSIS, 40);
                    case 2 -> h.share(i == 0 ? 0.30F : 0.15F).effect(NkEffects.EXHAUST, 40);
                    default -> {
                        h.share(i == 0 ? 0.30F : 0.03F).effect(NkEffects.EXHAUST, 30);
                        if (n == 4) h.effect(NkEffects.SLUMBER, 50);
                    }
                }
                h.apply(e);
                ctx.fx("ataru", e.position().add(0, e.getBbHeight() * 0.6, 0)).params(iro).send();
            }
        });
    }
}
