package dev.kiso.ninkai.jutsu.pack.mokuton;

import dev.kiso.ninkai.combat.Hit;
import dev.kiso.ninkai.combat.effect.NkEffects;
import dev.kiso.ninkai.combat.terrain.Terrain;
import dev.kiso.ninkai.fx.CutGuard;
import dev.kiso.ninkai.jutsu.CastManager;
import dev.kiso.ninkai.jutsu.Jutsu;
import dev.kiso.ninkai.jutsu.JutsuContext;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

/**
 * 木遁・五重塔 心柱: 槌音が三つ。柱・壁・組物・屋根が空から飛んできて、敵を囲んで五重塔が一層ずつ組み上がる。
 * 一層嵌まるごとに風鐸が鳴り、中の敵を縫い止める。相輪まで載った静けさのあと、吊られていた心柱が抜けて落ち、
 * 塔は根元から外へほどけて、大きな木の蓮になって咲く。
 */
public final class Gojuunotou extends Jutsu {
    /** 三つの槌音 / 心柱を吊る / 相輪が載る / 心柱が抜ける / 地を打つ / ほどける / 満開 / 葉になって散る */
    public static final int TSUCHI1 = 3, TSUCHI2 = 8, TSUCHI3 = 13, TSURU = 26, SOURIN = 53, NUKU = 61, OTOSU = 65, HIRAKU = 68, MANKAI = 80, CHIRU = 92;
    /** 各層の木組みが飛び始める tick。HAMARU 後に屋根が嵌まる */
    private static final int[] SOU = {3, 14, 23, 30, 36};
    public static final int HAMARU = 10;
    /** 塔の内側の半径と、軒を含めた半径 */
    public static final double UCHI = 2.5, SOTO = 7.5;

    public Gojuunotou(Properties p) {
        super(p);
    }

    public static int sou(int k) {
        return SOU[k];
    }

    @Override
    public void execute(JutsuContext ctx) {
        LivingEntity prey = ctx.target(28, 22);
        Vec3 me = ctx.caster.position(), want = prey != null ? prey.position() : ctx.aimGround(18), flat = want.subtract(me).multiply(1, 0, 1);
        Vec3 way = flat.lengthSqr() < 1 ? ctx.forward() : flat.normalize();
        // 術者は塔の外。近すぎる相手は、槌音の風で塔の中へ押し込む
        Vec3 at = ctx.groundOr(me.add(way.scale(Mth.clamp(flat.length(), 6.2, 26))).add(0, 1.5, 0), 5, 12);
        CutGuard.offer(ctx, CHIRU + 8);
        ctx.fx("tatsu", at).entity(ctx.caster).dir(way).range(160).send();
        ctx.later(2, () -> {
            if (ctx.caster.isAlive() && !CastManager.isBusy(ctx.caster) && !ctx.caster.swinging) ctx.anim("gojuunotou");
        });
        for (int t : new int[] {TSUCHI1, TSUCHI2, TSUCHI3}) ctx.later(t, () -> {
            ctx.sound("mokuton.gojuunotou.tsuchi", 1.7F, t == TSUCHI1 ? 0.94F : t == TSUCHI2 ? 1 : 1.12F);
            for (LivingEntity e : ctx.enemies(at, 5.6)) {
                Vec3 in = at.subtract(e.position()).multiply(1, 0, 1);
                if (in.length() > 1.4) e.setDeltaMovement(in.scale(0.20).add(0, 0.12, 0));
                e.hurtMarked = true;
            }
        });
        for (int k = 0; k < 5; k++) {
            int n = k;
            ctx.later(sou(k), () -> ctx.soundAt(at.add(0, 1 + 3 * n, 0), "mokuton.gojuunotou.kumu", 1.9F, 0.92F + 0.05F * n));
            ctx.later(sou(k) + HAMARU, () -> {
                if (!ctx.caster.isAlive()) return;
                ctx.soundAt(at.add(0, 2 + 3 * n, 0), "mokuton.gojuunotou.fuutaku", 2.0F, 0.84F + 0.09F * n);
                // 鐸の音で縫い止める
                for (LivingEntity e : ctx.enemies(at.add(0, 1, 0), UCHI + 0.9)) {
                    Hit.of(ctx).share(0.05F).from(at).knockback(0).stagger(12).hitstop(1).effect(NkEffects.BOUND, OTOSU - sou(n) - HAMARU + 6).apply(e);
                    Vec3 in = at.subtract(e.position()).multiply(1, 0, 1);
                    e.setDeltaMovement(in.length() > 0.9 ? in.scale(0.16) : Vec3.ZERO);
                    e.hurtMarked = true;
                }
            });
        }
        ctx.later(TSURU, () -> ctx.soundAt(at.add(0, 9, 0), "mokuton.gojuunotou.kishimu", 2.0F, 1));
        ctx.later(SOURIN, () -> ctx.soundAt(at.add(0, 16, 0), "mokuton.gojuunotou.sourin", 2.4F, 1));
        ctx.later(NUKU, () -> ctx.soundAt(at.add(0, 8, 0), "mokuton.gojuunotou.nuku", 2.4F, 1));
        ctx.later(OTOSU, () -> {
            ctx.soundAt(at, "mokuton.gojuunotou.otosu", 4F, 1);
            for (LivingEntity e : ctx.enemies(at.add(0, 1, 0), UCHI + 0.6)) Hit.of(ctx).share(0.78F).from(at.add(0, 6, 0)).dir(new Vec3(0, -1, 0)).knockback(0.1).heavy().hitstop(6).stagger(16).apply(e);
            Terrain.by(ctx).lasting(260).debris(20, 0.55F).crater(at, 2.4, 1.3);
        });
        ctx.later(HIRAKU, () -> {
            ctx.soundAt(at.add(0, 3, 0), "mokuton.gojuunotou.hiraku", 3F, 1);
            for (LivingEntity e : ctx.enemies(at.add(0, 1, 0), SOTO)) Hit.of(ctx).share(0.22F).from(at).knockback(1.1).launch(0.62).hitstop(2).apply(e);
        });
        ctx.later(CHIRU, () -> ctx.soundAt(at.add(0, 3, 0), "mokuton.gojuunotou.chiru", 2.4F, 1));
    }
}
