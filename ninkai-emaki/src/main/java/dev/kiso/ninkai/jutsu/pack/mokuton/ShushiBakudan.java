package dev.kiso.ninkai.jutsu.pack.mokuton;

import dev.kiso.ninkai.combat.Hit;
import dev.kiso.ninkai.combat.entity.JutsuProjectile;
import dev.kiso.ninkai.combat.entity.JutsuZone;
import dev.kiso.ninkai.jutsu.Jutsu;
import dev.kiso.ninkai.jutsu.JutsuContext;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

/**
 * 木遁・種子爆弾: 三粒の種を山なりに投げる。敵や地面に根を張り、芽 → つぼみ → 大輪の花へ一気に育ち、咲ききった所で花粉ごと弾ける。花は毎回ちがう。
 */
public final class ShushiBakudan extends Jutsu {
    /** 刺さってから弾けるまで / 花の種類 */
    public static final int SAKU = 30, HANA = 6;
    public static final float R = 2.7F;

    public ShushiBakudan(Properties p) {
        super(p);
    }

    /** param: 花の種類 + 10 × 生えた面 */
    public static int kind(float param) {
        return (int) param % 10;
    }

    public static Vec3 up(float param) {
        return Vec3.atLowerCornerOf(Direction.from3DDataValue((int) param / 10).getNormal());
    }

    @Override
    public void execute(JutsuContext ctx) {
        LivingEntity prey = ctx.target(24, 14);
        Vec3 aim = prey != null ? prey.position().add(0, prey.getBbHeight() * 0.5, 0) : ctx.aim(20), from = ctx.rightHand(), way = aim.subtract(from);
        double far = Mth.clamp(way.multiply(1, 0, 1).length(), 3, 20);
        int first = ctx.random.nextInt(HANA);
        ctx.later(1, () -> ctx.anim("tanemaki"));
        ctx.sound("mokuton.shushi_bakudan.nageru", 1F, 1F);
        // 狙った所へ、扇に散らして落とす
        double g = 0.045, n = 9 + far * 0.45;
        Vec3 side = new Vec3(-way.z, 0, way.x).normalize();
        for (int i = 0; i < 3; i++) {
            int no = i;
            Vec3 to = aim.add(side.scale((i - 1) * (0.9 + far * 0.07))).add(way.multiply(1, 0, 1).normalize().scale(i == 1 ? 0.2 : -0.4)), v = to.subtract(from).scale(1 / n).add(0, 0.5 * g * n, 0);
            int kind = (first + i * 2 + (i == 2 ? 1 : 0)) % HANA;
            JutsuProjectile.make(ctx, "mokuton/shushi_bakudan/tane").from(from).direction(v).speed((float) v.length()).gravity((float) g).radius(0.3F).param(kind).life(70).onHitEntity((p, e) -> plant(ctx, p.position(), Direction.UP, e, kind, no)).onHitBlock((p, h) -> plant(ctx, h.getLocation(), h.getDirection(), null, kind, no)).shoot();
        }
    }

    private static void plant(JutsuContext ctx, Vec3 at, Direction face, LivingEntity host, int kind, int no) {
        JutsuZone.Builder z = JutsuZone.make(ctx, "mokuton/shushi_bakudan/hana").sphere(R).scale(host == null ? 1 : 0.85F).param(kind + 10 * face.get3DDataValue()).filter(e -> false).life(SAKU + no * 2).onEnd(q -> hajiku(ctx, q.position(), kind, face, no));
        if (host != null) {
            // 体の表に根を張る
            Vec3 in = at.subtract(host.position());
            double r = host.getBbWidth() * 0.5 + 0.02;
            Vec3 flat = in.multiply(1, 0, 1);
            flat = flat.lengthSqr() < 1.0E-4 ? new Vec3(0, 0, r) : flat.normalize().scale(r);
            z.attach(host).offset(new Vec3(flat.x, Mth.clamp(in.y, host.getBbHeight() * 0.45, host.getBbHeight() * 0.85), flat.z)).place();
        } else z.place(at);
        ctx.soundAt(at, "mokuton.shushi_bakudan.sasaru", 1F, 0.95F + 0.06F * no);
        ctx.soundAt(at, "mokuton.shushi_bakudan.sodatsu", 1.1F, 0.96F + 0.05F * no);
    }

    private static void hajiku(JutsuContext ctx, Vec3 at, int kind, Direction face, int no) {
        ctx.fx("hajiku", at).dir(Vec3.atLowerCornerOf(face.getNormal())).params(kind).range(72).send();
        ctx.soundAt(at, "mokuton.shushi_bakudan.hajiku", 1.8F, 0.94F + 0.06F * no);
        for (LivingEntity e : ctx.enemies(at.add(0, 0.3, 0), R)) Hit.of(ctx).share(0.37F).from(at).knockback(0.45).launch(0.26).heavy().hitstop(1).apply(e);
    }
}
