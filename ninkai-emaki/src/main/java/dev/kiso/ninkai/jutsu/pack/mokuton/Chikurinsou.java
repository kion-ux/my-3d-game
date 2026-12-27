package dev.kiso.ninkai.jutsu.pack.mokuton;

import dev.kiso.ninkai.combat.Hit;
import dev.kiso.ninkai.combat.effect.NkEffects;
import dev.kiso.ninkai.combat.terrain.Terrain;
import dev.kiso.ninkai.jutsu.Jutsu;
import dev.kiso.ninkai.jutsu.JutsuContext;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * 木遁・竹林槍: 狙った地面から竹が三十本、節を伸ばしながら一息に突き出し、上にいる者を突き上げる。
 * 竹はそのまま十秒、足場にも目隠しにもなる（斬れば倒れる）。最後は一筋の斜めの線が林を渡り、一拍おいて、みな滑り落ちる。
 */
public final class Chikurinsou extends Jutsu {
    public static final int HON = 30;
    public static final double R = 4.2;
    /** 芽が土を割る / 一本が伸びきるまで / 斜めの線が走る / 滑り始める / 倒れて地を打つ（放ってからの tick） */
    public static final int ME = 1, NOBI = 4, KIRU = 206, SUBERU = 212, UTSU = 223;

    public Chikurinsou(Properties p) {
        super(p);
    }

    /** 竹一本: どのマスに、どの高さまで、何 tick 遅れて */
    public record Sao(int x, int y, int z, float height, float delay) {
        float pack() {
            return x + 8 | z + 8 << 4 | y + 8 << 8 | Math.round(height * 10) << 12 | Math.round(delay * 4) << 19;
        }

        public static Sao of(float f) {
            int v = (int) f;
            return new Sao((v & 15) - 8, (v >> 8 & 15) - 8, (v >> 4 & 15) - 8, (v >> 12 & 127) / 10F, (v >> 19) / 4F);
        }

        /** このマスの、立つ地面のブロック */
        public BlockPos base(BlockPos o) {
            return o.offset(x, y, z);
        }
    }

    /** 中心からの距離で決まる、突き出しの遅れ */
    static float okure(double r) {
        return ME + (float) r * 0.62F;
    }

    @Override
    public void execute(JutsuContext ctx) {
        Vec3 at = ctx.aimGround(18);
        BlockPos o = BlockPos.containing(at.x, at.y - 0.05, at.z);
        List<Sao> sao = ueru(ctx, at, o);
        float[] q = new float[sao.size()];
        for (int i = 0; i < q.length; i++) q[i] = sao.get(i).pack();
        ctx.fx("haeru", at).entity(ctx.caster).target(Vec3.atLowerCornerOf(o)).dir(ctx.forward()).params(q).range(96).send();
        ctx.soundAt(at, "mokuton.chikurinsou.tsuku", 1.9F, 1F);
        ctx.later(1, () -> ctx.anim("chikurinsou"));

        // 手ごたえのある柱。誰かの立っているマスは空けておく（竹に埋まらないように）
        List<LivingEntity> near = ctx.level.getEntitiesOfClass(LivingEntity.class, new AABB(at, at).inflate(R + 1, 5, R + 1));
        List<Terrain.Post> posts = new ArrayList<>();
        for (Sao s : sao) {
            Vec3 c = Vec3.atBottomCenterOf(s.base(o)).add(TakeSao.zure(s.base(o))).add(0, 1, 0);
            AABB box = new AABB(c, c).inflate(0.35, 0, 0.35).expandTowards(0, s.height, 0);
            if (near.stream().noneMatch(e -> e.getBoundingBox().intersects(box))) posts.add(new Terrain.Post(s.base(o), Mth.floor(s.height), Math.round(s.delay) + 2));
        }
        Terrain.by(ctx).lasting(KIRU + 40).debris(0, 0).rise(1, 0).raise(posts, Terrain.of(TakeSao.BLOCK.get().defaultBlockState()));

        Set<Integer> done = new HashSet<>();
        ctx.every(5, t -> {
            for (LivingEntity e : ctx.enemies(at, R + 0.4)) {
                double r = Math.max(0, Math.hypot(e.getX() - at.x, e.getZ() - at.z) - e.getBbWidth() * 0.5);
                if (e.getY() > at.y + 5 || e.getY() < at.y - 3 || r > R || okure(r) + 0.5 > t + 1 || !done.add(e.getId())) continue;
                Hit.of(ctx).share(0.8F).from(e.position().add(0, -1, 0)).knockback(0).launch(0.86).slash().hitstop(3).effect(NkEffects.BLEED, 100).apply(e);
                ctx.fxOn(e, "tsuki").range(64).send();
            }
        });
        // 斜めに落ちてくる竹の下敷き
        ctx.later(UTSU - 3, () -> {
            for (LivingEntity e : ctx.enemies(at, R + 0.8)) if (Math.abs(e.getY() - at.y) < 4) Hit.of(ctx).share(0.28F).from(at.add(0, 4, 0)).knockback(0.2).stagger(12).apply(e);
        });
    }

    /** どこに生やすか。並びすぎず、中心ほど高い */
    private static List<Sao> ueru(JutsuContext ctx, Vec3 at, BlockPos o) {
        record Kari(int x, int z, double key) {}
        List<Kari> all = new ArrayList<>();
        for (int x = -4; x <= 4; x++) for (int z = -4; z <= 4; z++) if (Math.hypot(o.getX() + x + 0.5 - at.x, o.getZ() + z + 0.5 - at.z) <= R) all.add(new Kari(x, z, ctx.random.nextDouble() + ((x + z & 1) == 0 ? 0 : 0.42)));
        all.sort(Comparator.comparingDouble(k -> k.key));
        List<Sao> out = new ArrayList<>();
        for (Kari k : all) {
            if (out.size() >= HON) break;
            Vec3 p = new Vec3(o.getX() + k.x + 0.5, at.y, o.getZ() + k.z + 0.5), g = ctx.ground(p.add(0, 0.5, 0), 2.5, 5);
            if (g == null || Math.abs(g.y - at.y) > 5) continue;
            BlockPos b = BlockPos.containing(g.x, g.y - 0.05, g.z);
            double r = Math.hypot(p.x - at.x, p.z - at.z);
            float h = 6.4F - 0.42F * (float) r + (ctx.random.nextFloat() - 0.5F) * 1.4F;
            // 天井があれば、その下まで
            int room = 0;
            while (room < 8 && ctx.level.getBlockState(b.above(room + 1)).getCollisionShape(ctx.level, b.above(room + 1)).isEmpty()) room++;
            if (room < 2) continue;
            out.add(new Sao(k.x, b.getY() - o.getY(), k.z, Math.min(h, room), Math.min(7.5F, okure(r) + 0.6F * ctx.random.nextFloat())));
        }
        return out;
    }
}
