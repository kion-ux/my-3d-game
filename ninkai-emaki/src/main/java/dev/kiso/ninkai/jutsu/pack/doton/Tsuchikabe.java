package dev.kiso.ninkai.jutsu.pack.doton;

import dev.kiso.ninkai.combat.Hit;
import dev.kiso.ninkai.combat.terrain.Terrain;
import dev.kiso.ninkai.jutsu.Jutsu;
import dev.kiso.ninkai.jutsu.JutsuContext;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

/**
 * 土遁・土壁: 目の前の大地を幅7・高さ4の築地塀にして立てる。両面に鬼瓦の顔が彫られ、瓦屋根が載る。
 * 本物のブロックなので矢も術も止まる。立ち上がりに乗っていた者は打ち上げられ、鬼が一声吼えて前にいる者を押し返す。12秒で崩れて元に戻る。
 */
public final class Tsuchikabe extends Jutsu {
    public static final int HALF = 3, HEIGHT = 4, DELAY = 2, RISE = 6, STAY = 240;
    /** 中央から端へ1マスごとの遅れ */
    public static final float STAGGER = 0.7F;

    public Tsuchikabe(Properties p) {
        super(p);
    }

    @Override
    public void execute(JutsuContext ctx) {
        // 壁はマス目に沿わせる。斜めを向いていても近い方の軸に正対させる
        Direction face = Direction.getNearest(ctx.forward().x, 0, ctx.forward().z);
        Vec3 f = Vec3.atLowerCornerOf(face.getNormal()), side = Vec3.atLowerCornerOf(face.getClockWise().getNormal());
        Vec3 want = ctx.caster.position().add(ctx.forward().scale(2.9));
        BlockPos mid = BlockPos.containing(want);
        Vec3 g = ctx.ground(new Vec3(mid.getX() + 0.5, want.y + 0.5, mid.getZ() + 0.5), 2.5, 5);
        if (g == null) {
            ctx.fizzle(null);
            return;
        }
        // 屋根がそろうように、上端の高さは段差があっても同じにする
        int top = Mth.ceil(g.y - 0.01) + HEIGHT;
        List<Terrain.Post> posts = new ArrayList<>();
        for (int i = -HALF; i <= HALF; i++) {
            Vec3 at = ctx.ground(g.add(side.scale(i)).add(0, 0.5, 0), 2.5, 4);
            if (at == null) continue;
            BlockPos base = BlockPos.containing(at.x, at.y - 0.01, at.z);
            int h = top - base.getY() - 1;
            if (h > 0) posts.add(new Terrain.Post(base, Math.min(h, HEIGHT + 4), (int) (Math.abs(i) * STAGGER)));
        }
        Terrain.by(ctx).lasting(STAY).delay(DELAY).rise(RISE, 0).raise(posts, Terrain::ground);
        Vec3 foot = new Vec3(g.x, top - HEIGHT, g.z);
        ctx.fx("wall", foot).dir(f).range(72).send();
        ctx.soundAt(foot, "doton.tsuchikabe.rise", 1.3F, 1F);
        Set<Integer> hit = new HashSet<>();
        // 上にいた者を打ち上げる
        ctx.every(5, 1, k -> {
            if (k == 0) return;
            for (LivingEntity t : ctx.enemies(foot.add(0, 1.5, 0), 5)) {
                Vec3 d = t.position().subtract(foot);
                if (Math.abs(d.dot(f)) < 1.05 && Math.abs(d.dot(side)) < HALF + 0.9 && hit.add(t.getId())) Hit.of(ctx).share(0.45F).from(foot).launch(0.86).push(f.scale(0.18)).heavy().apply(t);
            }
        });
        // 鬼の一声
        ctx.later(9, () -> {
            ctx.soundAt(foot.add(0, 1, 0), "doton.tsuchikabe.roar", 1.1F, 1F);
            for (LivingEntity t : ctx.enemies(foot.add(f.scale(2)).add(0, 1, 0), 4)) {
                Vec3 d = t.position().subtract(foot);
                double ahead = d.dot(f);
                if (ahead > 0.2 && ahead < 4.5 && Math.abs(d.dot(side)) < 1.2 + ahead * 0.5 && hit.add(t.getId())) Hit.of(ctx).share(0.35F).from(foot).dir(f).knockback(1.15).launch(0.24).apply(t);
            }
        });
        ctx.detached(STAY + 2, 1, 1, i -> ctx.soundAt(foot, "doton.tsuchikabe.fall", 1.1F, 1F));
    }
}
