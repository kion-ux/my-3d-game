package dev.kiso.ninkai.jutsu.pack.saton;

import dev.kiso.ninkai.combat.Hit;
import dev.kiso.ninkai.combat.Targets;
import dev.kiso.ninkai.combat.effect.NkEffects;
import dev.kiso.ninkai.combat.terrain.Terrain;
import dev.kiso.ninkai.jutsu.Jutsu;
import dev.kiso.ninkai.jutsu.JutsuContext;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

/**
 * 砂遁・砂絵 払い。
 * 題: 手をかけて描いた物を、惜しまず払う。描く長さと、消える一瞬。
 * 流れ: 五色の砂が渦を巻く → 絵が外から内へ描かれ、線の上の敵は平たい絵になる → 最後の一粒を置く → 静けさ → 掌のひと払い → 絵も敵も、色の砂嵐になって前へ吹き飛ぶ。
 * 見せ場: 一粒の「とん」のあとの六 tick。何も動かない、完成した絵。
 *
 * 時刻は放ってからの tick。見た目（SunaeFx）と動き（player/jutsu_sunae）も同じ数を読む。
 */
public final class Sunae extends Jutsu {
    /** 描き始め / 描き終わり / 最後の一粒 / 払う / 終わり */
    public static final int EGAKU = 4, NURI = 44, TSUBU = 48, HARAU = 57, OWARI = 86;
    /** 絵の半径、払いの風が進む速さ（ブロック/tick） */
    public static final double HIROSA = 8, KAZE = 2.6;

    private static final class E {
        Vec3 at = Vec3.ZERO, f = new Vec3(0, 0, 1);
        int gara;
        final Set<LivingEntity> hari = new LinkedHashSet<>();
        final Set<Integer> blown = new HashSet<>();
    }

    public Sunae(Properties p) {
        super(p);
    }

    /** 中心から r の所に、砂の線が置かれる tick。外が先 */
    public static double egaku(double r) {
        return EGAKU + (NURI - EGAKU) * Math.pow(Math.max(0, 1 - r / HIROSA), 0.86);
    }

    @Override
    public void execute(JutsuContext ctx) {
        E s = ctx.data(E.class, E::new);
        s.at = ctx.groundOr(ctx.caster.position().add(0, 0.2, 0), 1, 6);
        s.hari.clear();
        s.blown.clear();
        s.gara = ctx.random.nextInt(4);
        ctx.fxOn("egaku").pos(s.at).dir(ctx.forward()).params(s.gara).range(96).send();
        if (Terrain.by(ctx).canDestroy()) ctx.later(2, () -> soko(ctx, s));
        ctx.every(HARAU, 1, t -> haru(ctx, s, t));
        ctx.later(HARAU, () -> {
            // 払う向きは、払う瞬間に見ている方
            s.f = ctx.forward();
            ctx.fxOn("harau").pos(s.at).dir(s.f).params(s.gara).range(96).send();
            ctx.detached(0, 1, 11, t -> harau(ctx, s, t));
        });
    }

    /** 絵の下になる草花を、そっと除ける */
    private static void soko(JutsuContext ctx, E s) {
        List<BlockPos> grass = new ArrayList<>();
        int r = (int) HIROSA;
        for (int x = -r; x <= r; x++) {
            for (int z = -r; z <= r; z++) {
                if (x * x + z * z > HIROSA * HIROSA) continue;
                double y = Targets.groundY(ctx.level, s.at.x + x, s.at.y + 0.6, s.at.z + z, 3, 4);
                if (Double.isNaN(y)) continue;
                BlockPos top = BlockPos.containing(s.at.x + x, y - 0.01, s.at.z + z);
                grass.add(top.above());
                grass.add(top.above(2));
            }
        }
        Terrain.sweepLight(ctx.level, ctx.caster, grass, new Vec3(0, 0.10, 0));
    }

    /** 線が通った所の敵を、絵の一部にして張り付ける。あとから踏み込んだ者も */
    private static void haru(JutsuContext ctx, E s, int t) {
        for (LivingEntity e : Targets.cylinder(ctx.caster, ctx.level, s.at.add(0, -2.5, 0), HIROSA, 6)) {
            double r = e.position().subtract(s.at).horizontalDistance();
            if (s.hari.contains(e) || r > HIROSA || t < egaku(r)) continue;
            s.hari.add(e);
            Hit.of(ctx).share(0.18F).from(e.position().add(0, 2, 0)).knockback(0).silent().effect(NkEffects.BOUND, HARAU - t + 6).apply(e);
            ctx.fxOn(e, "haru").params(HARAU - t, (float) s.at.x, (float) s.at.y, (float) s.at.z).send();
        }
        for (LivingEntity e : s.hari) if (e.isAlive()) e.setDeltaMovement(0, Math.min(0, e.getDeltaMovement().y), 0);
    }

    /** 風の先が通った所から、色の砂嵐になって吹き飛ぶ。絵の先へ八ブロック余り溢れる */
    private static void harau(JutsuContext ctx, E s, int t) {
        double front = -HIROSA + (t + 1) * KAZE;
        for (LivingEntity e : Targets.cylinder(ctx.caster, ctx.level, s.at.add(s.f.scale(4)).add(0, -2.5, 0), HIROSA + 5, 7)) {
            Vec3 d = e.position().subtract(s.at);
            double ahead = d.dot(s.f), side = Math.abs(d.dot(new Vec3(-s.f.z, 0, s.f.x)));
            boolean painted = s.hari.contains(e);
            if (ahead > front || side > HIROSA - Math.max(0, ahead - HIROSA) * 0.3 || !painted && ahead < 0 || !s.blown.add(e.getId())) continue;
            Hit.of(ctx).share(painted ? 0.95F : 0.55F).from(e.position().subtract(s.f)).dir(s.f).knockback(painted ? 1.9 : 1.2).launch(painted ? 0.62 : 0.35).heavy().hitstop(3).effect(NkEffects.STAGGER, 30).apply(e);
        }
    }
}
