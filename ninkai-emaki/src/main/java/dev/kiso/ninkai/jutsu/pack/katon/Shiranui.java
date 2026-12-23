package dev.kiso.ninkai.jutsu.pack.katon;

import dev.kiso.ninkai.combat.Targets;
import dev.kiso.ninkai.combat.terrain.Terrain;
import dev.kiso.ninkai.jutsu.Jutsu;
import dev.kiso.ninkai.jutsu.JutsuContext;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.Vec3;

/** 火遁・不知火: 青い怪火が一直線に並び、手前から拍子木の間で火柱になる。焼き印が先に灯るので、見てから避けられる。 */
public final class Shiranui extends Jutsu {
    private static final int COUNT = 10, FIRST = 11, BEAT = 3;
    private static final double START = 3.2, STEP = 2.0;

    public Shiranui(Properties p) {
        super(p);
    }

    /** 奥の火柱ほど大きい。山場は敵を最初に捉えた1本（いなければ最後の1本） */
    private static float size(int i, int n) {
        return i == n - 1 ? 1.5F : 0.80F + 0.055F * i;
    }

    @Override
    public void execute(JutsuContext ctx) {
        List<Vec3> row = row(ctx);
        if (row.isEmpty()) {
            ctx.fizzle(null);
            return;
        }
        int n = row.size();
        Set<Integer> done = new HashSet<>();
        float[] xyz = new float[n * 3];
        Vec3 from = ctx.caster.position();
        for (int i = 0; i < n; i++) {
            Vec3 r = row.get(i).subtract(from);
            xyz[i * 3] = (float) r.x;
            xyz[i * 3 + 1] = (float) r.y;
            xyz[i * 3 + 2] = (float) r.z;
        }
        ctx.fxOn("omen").pos(from).dir(ctx.forward()).params(xyz).range(96).send();
        ctx.sound("katon.shiranui.omen", 1.2F, 1F);
        for (int i = 0; i < n; i++) {
            int k = i;
            ctx.later(FIRST + BEAT * i, () -> erupt(ctx, row, k, done));
        }
    }

    /** 足元の起伏をたどる10か所。崖の切れ目は飛び越え、壁に当たればそこまで */
    private static List<Vec3> row(JutsuContext ctx) {
        List<Vec3> out = new ArrayList<>();
        Vec3 fwd = ctx.forward(), base = ctx.caster.position(), last = base.add(0, 1.2, 0);
        double y = base.y;
        for (int i = 0; i < COUNT; i++) {
            Vec3 at = base.add(fwd.scale(START + STEP * i)), g = ctx.surface(new Vec3(at.x, y + 0.4, at.z), 2.4, 6);
            if (g == null) continue;
            if (!Targets.clear(ctx.level, last, g.add(0, 1.2, 0), ctx.caster)) break;
            out.add(g);
            y = g.y;
            last = g.add(0, 1.2, 0);
        }
        return out;
    }

    /** その相手に一番近い火柱の番号。手前の小さな柱が先に触れて山場を奪わないようにする */
    private static int nearest(List<Vec3> row, LivingEntity t) {
        int best = 0;
        for (int i = 1; i < row.size(); i++) if (t.distanceToSqr(row.get(i)) < t.distanceToSqr(row.get(best))) best = i;
        return best;
    }

    private static void erupt(JutsuContext ctx, List<Vec3> row, int i, Set<Integer> done) {
        int n = row.size();
        Vec3 at = row.get(i);
        List<LivingEntity> prey = new ArrayList<>(Targets.cylinder(ctx.caster, ctx.level, at.subtract(0, 0.6, 0), 1.7, 6));
        prey.removeIf(t -> done.contains(t.getId()) || nearest(row, t) != i);
        boolean caught = done.isEmpty() && !prey.isEmpty();
        boolean last = caught || i == n - 1 && done.isEmpty();
        float s = caught ? 1.75F : size(i, n);
        BlockState under = ctx.level.getBlockState(BlockPos.containing(at.x, at.y - 0.05, at.z));
        boolean wet = !under.getFluidState().isEmpty();
        ctx.fx("pillar", at).dir(ctx.forward()).scale(s).params(i, last ? 1 : 0, wet ? 1 : 0).range(112).send();
        ctx.soundAt(at, "katon.shiranui.clap", 1.1F, 0.86F + 0.045F * i);
        ctx.soundAt(at, last ? "katon.shiranui.last" : "katon.shiranui.pillar", last ? 2F : 1.1F, last ? 1F : 1.12F - 0.03F * i);
        for (LivingEntity t : prey) {
            if (done.add(t.getId())) dev.kiso.ninkai.combat.Hit.of(ctx).share(last ? 1.25F : 1.05F).from(at).knockback(0.25).launch(last ? 1.05 : 0.88).fire(100).heavy().apply(t);
        }
        if (wet) return;
        Terrain.by(ctx).clearPlants(at, 1.2);
        Terrain.by(ctx).surface(at, last ? 1.7 : 0.9, Terrain.SCORCHED);
        Terrain.by(ctx).ignite(at, last ? 2 : 1, 0.12F);
    }
}
