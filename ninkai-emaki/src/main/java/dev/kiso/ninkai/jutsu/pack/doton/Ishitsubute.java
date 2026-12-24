package dev.kiso.ninkai.jutsu.pack.doton;

import dev.kiso.ninkai.combat.entity.JutsuProjectile;
import dev.kiso.ninkai.jutsu.Jutsu;
import dev.kiso.ninkai.jutsu.JutsuContext;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

/**
 * 土遁・石礫: 踏んだ地面から川原の丸石を6つ弾き上げ、掌で順に撃ち出す。
 * 1発ごとにその時の照準へ飛ぶので、撃ちながら的を替えられる。壁や地面では水切りのように跳ね、跳ねた石も当たる。
 * 締めの1つは漬物石ほどもあり、相手をよろめかせる。
 */
public final class Ishitsubute extends Jutsu {
    public static final int STONES = 6;
    /** 撃つtick。トントントン…と続けて、最後だけひと呼吸置く */
    private static final int[] AT = {4, 6, 8, 10, 12, 16};
    /** 弧の上の並び（度。0=真上 正=右）。外から内へ左右交互に撃ち、最後は真ん中の大石 */
    private static final float[] ARC = {80, -80, 52, -52, 27, 0};

    public Ishitsubute(Properties p) {
        super(p);
    }

    public static int shotAt(int i) {
        return AT[i];
    }

    /** 石の大きさ（ブロック） */
    public static float size(int i) {
        return i == STONES - 1 ? 0.62F : 0.34F + 0.03F * (i * 2 % 3);
    }

    /** 浮いて並ぶ場所。腕の届く弧で、一人称では的を縁取る */
    public static Vec3 slot(Vec3 feet, Vec3 forward, int i) {
        float a = ARC[i] * Mth.DEG_TO_RAD;
        Vec3 right = new Vec3(-forward.z, 0, forward.x);
        return feet.add(forward.scale(i == STONES - 1 ? 1.45 : 1.22)).add(right.scale(Mth.sin(a) * 1.08)).add(0, 1.38 + Mth.cos(a) * 0.84, 0);
    }

    @Override
    public void execute(JutsuContext ctx) {
        ctx.fxOn("rise").pos(ctx.caster.position()).dir(ctx.forward()).send();
        ctx.sound("doton.ishitsubute.rise", 1F, 1F);
        for (int i = 0; i < STONES; i++) {
            int k = i;
            ctx.later(AT[i], () -> shoot(ctx, k));
        }
    }

    private static void shoot(JutsuContext ctx, int i) {
        boolean big = i == STONES - 1;
        Vec3 from = slot(ctx.caster.position(), ctx.forward(), i), dir = ctx.aimFrom(from, 26);
        JutsuProjectile.make(ctx, "doton/ishitsubute/stone").from(from).range(26).speed(big ? 1.55F : 1.75F).gravity(0.016F).radius(big ? 0.42F : 0.30F).life(30).bounce(2, 0.62F).scale(size(i)).param(i)
            .onHitEntity((p, t) -> {
                if (big) p.hit().share(0.34F).knockback(0.62).launch(0.16).hitstop(3).stagger(8).apply(t);
                else p.hit().share(0.155F).knockback(0.10).hitstop(1).apply(t);
            })
            .onHitBlock((p, h) -> {
                ctx.fx("tap", h.getLocation()).entity(ctx.caster).dir(Vec3.atLowerCornerOf(h.getDirection().getNormal())).scale(p.fxScale()).send();
                ctx.soundAt(h.getLocation(), "doton.ishitsubute.tap", 0.7F, (big ? 0.72F : 1F) + 0.05F * i);
            })
            .onImpact(p -> {
                ctx.fx("hit", p.position()).entity(ctx.caster).dir(p.velocity()).scale(p.fxScale()).params(i).send();
                ctx.soundAt(p.position(), big ? "doton.ishitsubute.thud" : "doton.ishitsubute.hit", big ? 1.1F : 0.85F, big ? 1F : 0.94F + 0.04F * i);
            }).burstOnExpire().shoot();
        ctx.fx("flick", from).entity(ctx.caster).dir(dir).scale(size(i)).send();
        ctx.soundAt(from, "doton.ishitsubute.flick", big ? 1.1F : 0.85F, big ? 0.72F : 0.94F + 0.05F * i);
    }
}
