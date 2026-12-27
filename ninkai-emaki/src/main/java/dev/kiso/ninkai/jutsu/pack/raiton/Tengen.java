package dev.kiso.ninkai.jutsu.pack.raiton;

import dev.kiso.ninkai.combat.Flood;
import dev.kiso.ninkai.combat.Hit;
import dev.kiso.ninkai.combat.effect.NkEffects;
import dev.kiso.ninkai.combat.terrain.Terrain;
import dev.kiso.ninkai.fx.CutGuard;
import dev.kiso.ninkai.jutsu.Jutsu;
import dev.kiso.ninkai.jutsu.JutsuContext;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

/**
 * 雷遁・天元、雷の一局: 戦場が十九路の碁盤になり、敵は線の上しか歩けない。四隅の星に四手、的の四方に四手、
 * 囲んだ目を雷の柱で満たし、最後に天の碁打ちの手が、大石を盤の真ん中（天元）へ打つ。取った敵は盤ごと白く光って散る。
 */
public final class Tengen extends Jutsu {
    /** 路の間隔（ブロック）と、盤の端の路までの数。絵 tengen_ban も同じ数 */
    public static final double ROJI = 2.1;
    public static final int HASHI = 9;
    /** 一手ごとの置き場（右へ何路, 奥へ何路）と、石が盤を打つ tick。黒から始めて交互 */
    public static final int[][] TE = {{6, 6}, {-6, -6}, {6, -6}, {-6, 6}, {0, 3}, {3, 0}, {-3, 0}, {0, -3}};
    public static final int[] TOKI = {37, 47, 55, 62, 71, 77, 82, 86};
    /** 盤の線が走り終える / 囲んだ目が満ちる / 天の手が降り始める / 天元を打つ / 石を片づけて礼をする */
    public static final int BAN = 18, KAKOMI = 88, AMA = 92, UCHI = AMA + 45, REI = UCHI + 26;

    public Tengen(Properties p) {
        super(p);
    }

    /** 盤の上の点。x=術者から見て右へ何路 y=奥へ何路 */
    public static Vec3 me(Vec3 center, Vec3 f, double x, double y) {
        return center.add(f.scale(y * ROJI)).add(new Vec3(-f.z, 0, f.x).scale(x * ROJI));
    }

    @Override
    public void execute(JutsuContext ctx) {
        // 的を天元に置く。近すぎても遠すぎても、術者が盤の手前の縁に立つ間合いに収める
        Vec3 f = ctx.forward(), me = ctx.caster.position();
        LivingEntity foe = ctx.target(28, 20);
        Vec3 aim = foe != null ? foe.position() : ctx.aimGround(24);
        double ahead = Mth.clamp(aim.subtract(me).multiply(1, 0, 1).length(), 10, 17);
        if (foe != null) {
            Vec3 to = aim.subtract(me).multiply(1, 0, 1);
            if (to.lengthSqr() > 4) f = to.normalize();
        }
        Vec3 dir = f, at = ctx.groundOr(new Vec3(me.x + f.x * ahead, Mth.clamp(aim.y, me.y - 8, me.y + 8) + 0.3, me.z + f.z * ahead), 6, 20);
        CutGuard.offer(ctx, REI + 56);
        ctx.fxOn("kyoku").pos(me).dir(dir).target(at).range(192).send();
        ctx.sound("raiton.tengen.hiraku", 1.6F, 1F);
        ctx.later(27, () -> ctx.sound("raiton.tengen.sensu", 1.3F, 1F));

        // 盤が開く時、線に触れた者が痺れる。それからは線の上しか歩けない
        ctx.later(BAN - 2, () -> {
            for (LivingEntity t : ctx.enemies(at, HASHI * ROJI * 1.42)) if (onBoard(at, dir, t)) Hit.of(ctx).share(0.06F).from(t.position()).silent().effect(NkEffects.PARALYSIS, 14).apply(t);
        });
        ctx.later(BAN, () -> ctx.every(UCHI - BAN, i -> rail(ctx, at, dir, i + BAN >= KAKOMI)));

        for (int i = 0; i < TE.length; i++) {
            int n = i;
            if (i > 0) ctx.later(TOKI[i] - 3, () -> ctx.anim(TE[n][0] > 0 ? "jutsu_tengen_sasu_r" : TE[n][0] < 0 ? "jutsu_tengen_sasu_l" : "jutsu_tengen_sasu_o"));
            ctx.later(TOKI[i], () -> stone(ctx, at, dir, n));
        }
        ctx.later(KAKOMI, () -> fill(ctx, at, dir));
        ctx.later(AMA, () -> {
            ctx.anim("jutsu_tengen_tame");
            ctx.soundAt(at.add(0, 14, 0), "raiton.tengen.ama", 4F, 1F);
        });
        ctx.later(UCHI - 3, () -> ctx.anim("jutsu_tengen_utsu"));
        ctx.later(REI, () -> ctx.anim("jutsu_tengen_rei"));
        ctx.later(REI + 6, () -> ctx.sound("raiton.tengen.goke", 1.3F, 1F));
        // 天の手はもう振り上がっている。術者が倒れても、最後の一手は打たれる
        ctx.later(AMA + 34, () -> ctx.detached(UCHI - AMA - 34, 1, 1, i -> tengen(ctx, at, dir)));
    }

    private static boolean onBoard(Vec3 at, Vec3 f, LivingEntity t) {
        Vec3 d = t.position().subtract(at);
        double edge = HASHI * ROJI + 0.8;
        return Math.abs(d.x * f.x + d.z * f.z) < edge && Math.abs(-d.x * f.z + d.z * f.x) < edge && Math.abs(d.y) < 9;
    }

    /** 線から外れた体を、近い方の線へ引き戻す。囲まれた後は、囲みの外へも出られない */
    private static void rail(JutsuContext ctx, Vec3 at, Vec3 f, boolean closed) {
        for (LivingEntity t : ctx.enemies(at, HASHI * ROJI * 1.42)) {
            if (!onBoard(at, f, t) || t.getAttributeValue(net.minecraft.world.entity.ai.attributes.Attributes.KNOCKBACK_RESISTANCE) >= 1) continue;
            Vec3 d = t.position().subtract(at), r = new Vec3(-f.z, 0, f.x), v = t.getDeltaMovement();
            double x = d.dot(r), y = d.x * f.x + d.z * f.z, dx = Math.round(x / ROJI) * ROJI - x, dy = Math.round(y / ROJI) * ROJI - y;
            Vec3 axis = Math.abs(dx) < Math.abs(dy) ? r : f;
            double off = Math.abs(dx) < Math.abs(dy) ? dx : dy, along = v.x * axis.x + v.z * axis.z, want = Mth.clamp(off * 0.45, -0.22, 0.22);
            Vec3 push = axis.scale(want - along * 0.8);
            if (closed && Math.abs(x) + Math.abs(y) < 5 * ROJI && Math.abs(x) + Math.abs(y) > 2.2 * ROJI) push = push.add(new Vec3(-d.x, 0, -d.z).normalize().scale(0.12));
            if (push.lengthSqr() < 0.0009) continue;
            t.setDeltaMovement(v.add(push));
            if (t instanceof ServerPlayer) t.hurtMarked = true;
        }
    }

    /** 一手。石の下の者は叩かれ、石から縦横に走る雷が線の上の者を痺れさせ、盤の真ん中へ追い立てる */
    private static void stone(JutsuContext ctx, Vec3 at, Vec3 f, int n) {
        Vec3 p = ctx.groundOr(me(at, f, TE[n][0], TE[n][1]).add(0, 4, 0), 1, 14), r = new Vec3(-f.z, 0, f.x);
        ctx.soundAt(p, "raiton.tengen.te", 3F, n % 2 == 0 ? 0.94F : 1.06F);
        for (LivingEntity t : ctx.enemies(at, HASHI * ROJI * 1.42)) {
            if (!onBoard(at, f, t)) continue;
            Vec3 d = t.position().subtract(p);
            double x = Math.abs(d.dot(r)), y = Math.abs(d.x * f.x + d.z * f.z), dist = Math.hypot(x, y);
            if (dist < 3.2) Hit.of(ctx).share(0.16F).from(p).knockback(0.4).launch(0.25).heavy().effect(NkEffects.PARALYSIS, 24).apply(t);
            else if (Math.min(x, y) < 1.2 && dist < 15) Hit.of(ctx).share(0.07F).from(p).effect(NkEffects.PARALYSIS, 10).silent().apply(t);
            if (n < 4 && d.lengthSqr() > 1) t.push(Mth.clamp((at.x - t.getX()) * 0.05, -0.35, 0.35), 0.06, Mth.clamp((at.z - t.getZ()) * 0.05, -0.35, 0.35));
        }
        Terrain.by(ctx).strength(3F).debris(9, 0.45F).lining(Terrain.SCORCHED).noRim().crater(p, 1.2, 0.8);
        for (LivingEntity t : Flood.conduct(ctx, p, 2, 10)) Hit.of(ctx).share(0.08F).silent().effect(NkEffects.PARALYSIS, 20).apply(t);
    }

    /** 四方を塞いだ。囲んだ目を雷の柱が満たし、中の者を釘づけにする */
    private static void fill(JutsuContext ctx, Vec3 at, Vec3 f) {
        ctx.soundAt(at, "raiton.tengen.kakomi", 3F, 1F);
        for (LivingEntity t : ctx.enemies(at, 7.4)) Hit.of(ctx).share(0.10F).from(at).effect(NkEffects.PARALYSIS, UCHI - KAKOMI + 8).silent().apply(t);
    }

    /** 天元。真ん中の一手と、盤の端まで順に立つ光の柱 */
    private static void tengen(JutsuContext ctx, Vec3 at, Vec3 f) {
        ctx.soundAt(at, "raiton.tengen.uchi", 5F, 1F);
        for (LivingEntity t : ctx.enemies(at, 7.6)) Hit.of(ctx).share(0.72F).from(at).knockback(1.1).launch(0.7).heavy().effect(NkEffects.PARALYSIS, 40).apply(t);
        Terrain.by(ctx).strength(8F).debris(30, 0.6F).spreadSpeed(1.6).lining(Terrain.SCORCHED).crater(at, 6.2, 3.0);
        for (int i = 0; i < 8; i++) {
            int n = i;
            ctx.detached(3 + i, 1, 1, q -> {
                for (LivingEntity t : ctx.enemies(at, 27)) {
                    double d = t.position().subtract(at).multiply(1, 0, 1).length();
                    if (onBoard(at, f, t) && d >= 7.6 + n * 2.4 && d < 10 + n * 2.4) Hit.of(ctx).share(0.34F).from(at).launch(0.5).knockback(0.7).effect(NkEffects.PARALYSIS, 30).apply(t);
                }
            });
        }
    }
}
