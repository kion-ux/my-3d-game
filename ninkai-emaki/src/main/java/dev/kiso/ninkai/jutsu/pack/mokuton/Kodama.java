package dev.kiso.ninkai.jutsu.pack.mokuton;

import dev.kiso.ninkai.combat.terrain.Terrain;
import dev.kiso.ninkai.jutsu.Jutsu;
import dev.kiso.ninkai.jutsu.JutsuContext;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.PinkPetalsBlock;
import net.minecraft.world.phys.Vec3;

/**
 * 木遁・木霊の癒し: 二つ手を打つと、森が「こん、こん」と返す（木霊=こだま）。切り株の子が六人、輪になって座り、
 * 小枝の手を順に打ち鳴らす。その拍ごとに、輪の中の味方の傷がふさがる。最後は六人そろって打ち、手を振って土へ帰る。
 */
public final class Kodama extends Jutsu {
    public static final int KAZU = 6;
    public static final double R = 8;
    /** 手を打つ二度 / 返ってくる二度 / 一人目が顔を出す / 癒しの拍 / 締めの拍（放ってからの tick） */
    public static final int TE1 = 2, TE2 = 6, KAESU1 = 10, KAESU2 = 14, DERU = 8, HAKU = 20, KAISUU = 8, SHIME = HAKU * (KAISUU + 1);

    public Kodama(Properties p) {
        super(p);
    }

    @Override
    public void execute(JutsuContext ctx) {
        Vec3 at = ctx.groundOr(ctx.caster.position().add(0, 0.6, 0), 2, 6), f = ctx.forward().multiply(1, 0, 1).normalize();
        ctx.later(1, () -> ctx.anim("kodama_yobi"));
        List<Vec3> wa = suwaru(ctx, at, f);
        float[] q = new float[wa.size() * 3];
        for (int i = 0; i < wa.size(); i++) {
            Vec3 d = wa.get(i).subtract(at);
            q[i * 3] = (float) d.x;
            q[i * 3 + 1] = (float) d.y;
            q[i * 3 + 2] = (float) d.z;
        }
        ctx.fxOn("wa").pos(at).dir(f).params(q).range(64).send();
        ctx.later(TE1, () -> ctx.sound("mokuton.kodama.te", 1F, 1F));
        ctx.later(TE2, () -> ctx.sound("mokuton.kodama.te", 1F, 1.06F));
        // 座った所から、若草と小花
        for (int i = 0; i < wa.size(); i++) {
            Vec3 p = wa.get(i);
            ctx.later(DERU + 8 + 2 * i, () -> Terrain.by(ctx).lasting(SHIME + 80).spreadSpeed(0.16).debris(0, 0).cover(p, 2.3, (s, r) -> kusa(r.nextInt(16), r.nextInt(3))));
        }
        ctx.every(KAISUU, HAKU, i -> {
            if (i > 0) iyasu(ctx, at, q, 0.2F * wa.size());
        });
        ctx.later(HAKU * KAISUU, () -> iyasu(ctx, at, q, 0.2F * wa.size()));
        ctx.later(SHIME, () -> iyasu(ctx, at, q, 0.5F * wa.size()));
    }

    /** 術者を囲む六つの席。立てない所は内へ寄せ、それでもだめなら欠ける */
    private static List<Vec3> suwaru(JutsuContext ctx, Vec3 at, Vec3 f) {
        List<Vec3> out = new ArrayList<>();
        for (int i = 0; i < KAZU; i++) {
            double a = (i + 0.5) * Math.PI * 2 / KAZU + (ctx.random.nextDouble() - 0.5) * 0.3, far = 3.7 + 1.1 * ctx.random.nextDouble();
            for (double k = 1; k > 0.4; k -= 0.2) {
                Vec3 p = ctx.ground(at.add(f.scale(far * k).yRot((float) a)).add(0, 1.2, 0), 1, 4);
                if (p == null || Math.abs(p.y - at.y) > 3 || !ctx.level.getFluidState(net.minecraft.core.BlockPos.containing(p.add(0, 0.2, 0))).isEmpty()) continue;
                out.add(p);
                break;
            }
        }
        return out;
    }

    private static net.minecraft.world.level.block.state.BlockState kusa(int n, int amount) {
        Block b = switch (n) {
            case 0, 1, 2 -> Blocks.SHORT_GRASS;
            case 3 -> Blocks.FERN;
            case 4 -> Blocks.DANDELION;
            case 5 -> Blocks.OXEYE_DAISY;
            case 6 -> Blocks.AZURE_BLUET;
            case 7 -> Blocks.CORNFLOWER;
            default -> null;
        };
        if (n == 8 || n == 9) return Blocks.PINK_PETALS.defaultBlockState().setValue(PinkPetalsBlock.AMOUNT, 1 + amount);
        return b == null ? null : b.defaultBlockState();
    }

    private static void iyasu(JutsuContext ctx, Vec3 at, float[] seki, float much) {
        for (LivingEntity a : ctx.allies(at.add(0, 1, 0), R)) {
            if (Math.abs(a.getY() - at.y) > 5) continue;
            boolean kizu = a.getHealth() < a.getMaxHealth();
            a.heal(much);
            if (a.isOnFire()) a.clearFire();
            if (kizu || a == ctx.caster) ctx.fxOn(a, "morau").target(at).params(seki).scale(kizu ? 1 : 0.6F).range(48).send();
        }
    }

    /** 席の数（演出が読む） */
    public static int kazu(int params) {
        return Mth.clamp(params / 3, 0, KAZU);
    }
}
