package dev.kiso.ninkai.jutsu.pack.teiban;

import dev.kiso.ninkai.combat.CombatState;
import dev.kiso.ninkai.combat.Hit;
import dev.kiso.ninkai.combat.Targets;
import dev.kiso.ninkai.combat.effect.NkEffects;
import dev.kiso.ninkai.combat.entity.JutsuZone;
import dev.kiso.ninkai.combat.melee.Melee;
import dev.kiso.ninkai.jutsu.Jutsu;
import dev.kiso.ninkai.jutsu.JutsuContext;
import dev.kiso.ninkai.mobility.Mobility;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/**
 * 忍法・千糸の手毬。溜めの間に手毬を三度つき、つくたびに絹糸が巻かれて大きくなる。放つと回し蹴り。
 * 毬は跳ねながら敵を追い、当たると千本の糸が一気にほどけ、敵を独楽のように回して巻き上げ、空に菊のかがり模様を描いて弾ける。
 */
public final class SenshiTemari extends Jutsu {
    /** 溜めの長さ / 毬が地につく時 / 蹴りが当たる時。体（jutsu_temari）と同じ数 */
    public static final int TAME = 30, TUKU = 5, MA = 10, KERI = 7;
    /** ほどけてから: 絡む / 巻き上げ終わって菊を描く / 弾ける / 終わる */
    public static final int KARAMU = 3, KIKU = 24, HAJIKE = 37, OWARI = 66;
    /** 落ちる速さ / 跳ねる回数 / いちばん大きな毬の半径 */
    public static final float OTI = 0.075F, OOKI = 1.25F;
    private static final int HANERU = 7;

    private static final class Mari {
        LivingEntity prey;
        int hane, machi;
        boolean hodoketa;
    }

    public SenshiTemari(Properties p) {
        super(p);
    }

    private static float smooth(float x) {
        x = Mth.clamp(x, 0, 1);
        return x * x * (3 - 2 * x);
    }

    /** 溜めはじめて t tick 目の毬の半径。見た目と共有 */
    public static float ookisa(float t) {
        return t < 15 ? Mth.lerp(smooth((t - 5) / 3), 0.16F, 0.27F) : t < 25 ? Mth.lerp(smooth((t - 15) / 3.5F), 0.27F, 0.60F) : Mth.lerp(smooth((t - 25) / 4), 0.60F, OOKI);
    }

    /** つく毬の底の高さ */
    public static float hazumi(float t) {
        if (t >= 25) return t < 31 ? 0.22F * 4 * (t - 25) / 6 * (1 - (t - 25) / 6) : 0;
        float q = Math.abs(2 * (t % 10) / 10 - 1), h = t < 5 ? 0.86F : t < 15 ? 0.88F : 0.55F;
        return h * (1 - (1 - q) * (1 - q));
    }

    /** ほどけてから t tick 目に、敵が巻き上げられている高さ。s=毬の大きさ 0..1 */
    public static float takasa(float t, float s) {
        return (1.6F + 2.6F * s) * smooth((t - KARAMU) / (KIKU - KARAMU));
    }

    /** 何人かで回る時の輪の半径と角度 */
    public static Vec3 wa(int i, int n, float t) {
        float r = n < 2 ? 0 : (0.9F + 0.22F * n) * smooth((t - 1) / 8), a = i * Mth.TWO_PI / Math.max(1, n) + t * 0.17F;
        return new Vec3(Mth.cos(a) * r, 0, Mth.sin(a) * r);
    }

    @Override
    public void execute(JutsuContext ctx) {
        float r = ookisa(ctx.charge * TAME);
        Vec3 f = ctx.forward();
        ctx.fx("keru", ctx.caster.position()).entity(ctx.caster).dir(f).params(r, ctx.charge * TAME).range(80).send();
        ctx.later(KERI, () -> {
            if (!ctx.caster.isAlive()) return;
            Mari m = ctx.data(Mari.class, Mari::new);
            m.prey = ctx.target(30, 22);
            Vec3 o = ctx.caster.position().add(ctx.forward().scale(0.55 + r)).add(0, Math.max(1.05, r), 0);
            ctx.sound("ninpo.senshi_temari.keru", 1.4F, 1.25F - 0.3F * r / OOKI);
            JutsuZone.make(ctx, "ninpo/senshi_temari/mari").sphere(r + 0.12F).life(90).gravity(OTI, 1)
                .move(m.prey != null ? toDoku(o, m.prey, r) : ctx.aimDir(30).scale(1.1).add(0, 0.12, 0))
                .onTick(z -> haneru(ctx, z, m, r)).onHit((z, e) -> hodoku(ctx, z, m, r, e)).onEnd(z -> hodoku(ctx, z, m, r, null)).place(o);
        });
    }

    /** 相手の胸へ落ちる弧の、はじめの速さ */
    private static Vec3 toDoku(Vec3 o, LivingEntity e, float r) {
        Vec3 to = e.position().add(0, Math.min(1, e.getBbHeight() * 0.5), 0).add(e.getDeltaMovement().multiply(5, 0, 5)).subtract(o);
        double t = Mth.clamp(to.horizontalDistance() / 1.05, 5, 15);
        return new Vec3(to.x / t, to.y / t + OTI * t * 0.5, to.z / t);
    }

    private static void haneru(JutsuContext ctx, JutsuZone z, Mari m, float r) {
        if (m.hodoketa) return;
        Vec3 p = z.position(), v = z.velocity(), h = v.multiply(1, 0, 1);
        if (m.machi > 0) m.machi--;
        if (h.lengthSqr() > 1.0E-4 && m.machi == 0) { // 壁: 向きを返す
            BlockHitResult k = ctx.level.clip(new ClipContext(p, p.add(h).add(h.normalize().scale(r)), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, ctx.caster));
            if (k.getType() == HitResult.Type.BLOCK && k.getDirection().getAxis() != Direction.Axis.Y) {
                boolean x = k.getDirection().getAxis() == Direction.Axis.X;
                z.setVelocity(new Vec3(x ? -v.x * 0.85 : v.x, Math.max(v.y, 0.28), x ? v.z : -v.z * 0.85));
                m.machi = 3;
                hane(ctx, z, m, r, k.getLocation(), Vec3.atLowerCornerOf(k.getDirection().getNormal()));
                return;
            }
        }
        double y = Targets.groundY(ctx.level, p.x, p.y, p.z, 1, Mth.ceil(r) + 2);
        if (Double.isNaN(y) || v.y > 0 || p.y + v.y - r > y) return;
        z.setPos(p.x, y + r, p.z);
        if (m.prey == null || !m.prey.isAlive() || m.prey.distanceTo(z) > 26) m.prey = Targets.nearest(ctx.level, z.position(), 13, ctx::isEnemy);
        z.setVelocity(m.prey != null ? toDoku(z.position(), m.prey, r) : new Vec3(v.x * 0.94, Math.max(0.34, -v.y * 0.72), v.z * 0.94));
        hane(ctx, z, m, r, new Vec3(p.x, y, p.z), new Vec3(0, 1, 0));
    }

    private static void hane(JutsuContext ctx, JutsuZone z, Mari m, float r, Vec3 at, Vec3 muki) {
        ctx.fx("hazumu", at).dir(muki).params(r).range(64).send();
        ctx.soundAt(at, "ninpo.senshi_temari.hazumu", 0.8F + 0.5F * r / OOKI, 1.35F - 0.5F * r / OOKI);
        if (++m.hane > HANERU) hodoku(ctx, z, m, r, null);
    }

    private static void hodoku(JutsuContext ctx, JutsuZone z, Mari m, float r, LivingEntity saki) {
        if (m.hodoketa) return;
        m.hodoketa = true;
        float s = r / OOKI, k = 0.35F + 0.65F * s;
        Vec3 c = z.position(), at = ctx.groundOr(saki != null ? saki.position().add(0, 0.5, 0) : c, 0.5, 5);
        z.discard();
        List<LivingEntity> l = new ArrayList<>();
        if (saki != null) l.add(saki);
        for (LivingEntity e : ctx.enemies(at.add(0, 1, 0), 1.4 + 2.4 * s)) if (l.size() < 5 && !l.contains(e)) l.add(e);
        l.removeIf(e -> e.isPassenger() || e.isVehicle() || !Hit.of(ctx).share(0.18F * k).from(c).knockback(0).noCombo().apply(e).landed());
        float[] p = new float[2 + l.size()];
        p[0] = r;
        p[1] = l.size();
        for (int i = 0; i < l.size(); i++) p[2 + i] = l.get(i).getId() * (Makuragaeshi.oomono(l.get(i)) ? -1 : 1);
        ctx.fx("hodoku", at).entity(ctx.caster).target(c).dir(ctx.caster.position().subtract(at).multiply(1, 0, 1).normalize()).params(p).range(96).send();
        ctx.soundAt(at, "ninpo.senshi_temari.hodokeru", 1.6F, 1);
        if (!l.isEmpty()) ctx.later(KARAMU + 1, () -> ctx.soundAt(at.add(0, 1.5, 0), "ninpo.senshi_temari.maku", 1.5F, 1));
        ctx.later(KIKU, () -> ctx.soundAt(at.add(0, 4, 0), "ninpo.senshi_temari.kiku", 1.8F, 1));
        ctx.later(HAJIKE, () -> ctx.soundAt(at.add(0, 4, 0), "ninpo.senshi_temari.hajikeru", 2.2F, 1));
        int n = l.size();
        ctx.detached(1, 1, HAJIKE, i -> maku(ctx, at, s, k, l, n, i + 1));
    }

    private static void maku(JutsuContext ctx, Vec3 at, float s, float k, List<LivingEntity> l, int n, int t) {
        for (int i = 0; i < l.size(); i++) {
            LivingEntity e = l.get(i);
            if (e == null || e.isRemoved() || !e.isAlive() || e.level() != ctx.level) continue;
            boolean oo = Makuragaeshi.oomono(e);
            CombatState.hitstun(e, oo ? 1 : 4);
            Melee.bar(e, 3);
            if (e instanceof Mob m) m.getNavigation().stop();
            if (!oo) {
                e.fallDistance = 0;
                Vec3 g = at.add(wa(i, n, t + 1)).add(0, takasa(t + 1, s), 0).subtract(e.position());
                e.setDeltaMovement(g.x * 0.6, Mth.clamp(g.y, -0.8, 1.1), g.z * 0.6);
                e.hurtMarked = true;
            }
            if (t < HAJIKE) {
                if (t >= KARAMU + 2 && t <= KIKU && t % 5 == 0) Hit.of(ctx).share(0.06F * k).knockback(0).silent().noCombo().unblockable().apply(e);
                continue;
            }
            Mobility.noFall(e, 30);
            Hit.of(ctx).share(0.62F * k).from(at.add(0, 2, 0)).knockback(oo ? 0.2 : 0.55).launch(oo ? 0 : 0.25).heavy().unblockable().effect(NkEffects.STAGGER, 24).apply(e);
        }
    }
}
