package dev.kiso.ninkai.jutsu.pack.raiton;

import dev.kiso.ninkai.combat.Hit;
import dev.kiso.ninkai.combat.Targets;
import dev.kiso.ninkai.combat.effect.NkEffects;
import dev.kiso.ninkai.combat.melee.Melee;
import dev.kiso.ninkai.jutsu.Jutsu;
import dev.kiso.ninkai.jutsu.JutsuContext;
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
 * 雷遁・稲光・影焼き: 指を鳴らすと世界が白く飛び、敵は目がくらむ。光が引くと、影だけが地面と壁に黒く焼き付いて残る。
 * 敵が動いても影は動かない。三秒の間、焼き付いた影の上で拳や刃を振るえば、本人に痛みが届く（一つの影に三度まで）。
 */
public final class Inabikari extends Jutsu {
    /** 指が鳴り、光る / 影の残る長さ */
    public static final int HIKARU = 6, NOKORU = 62;
    private static final double TODOKU = 14;
    private static final int KAZU = 8, UTERU = 3;

    public Inabikari(Properties p) {
        super(p);
    }

    /** 焼き付いた影ひとつ。at=足のあった所 dir=伸びた向き len=長さ */
    private static final class Kage {
        final LivingEntity foe;
        final Vec3 at, dir;
        final double len, hi;
        int uta;

        /** hi=壁に立ち上がった分の高さ */
        Kage(LivingEntity foe, Vec3 at, Vec3 dir, double len, double hi) {
            this.foe = foe;
            this.at = at;
            this.dir = dir;
            this.len = len;
            this.hi = hi;
        }
    }

    @Override
    public void execute(JutsuContext ctx) {
        ctx.fxOn("hikari").pos(ctx.eye()).dir(ctx.forward()).send();
        ctx.later(HIKARU, () -> hikaru(ctx));
    }

    private static void hikaru(JutsuContext ctx) {
        LivingEntity me = ctx.caster;
        Vec3 hi = me.position().add(0, me.getBbHeight() * 1.25, 0).add(ctx.forward().scale(0.3));
        ctx.sound("raiton.inabikari.pachin", 1.6F, 1F);
        List<Kage> kage = new ArrayList<>();
        for (LivingEntity t : ctx.enemies(ctx.center(), TODOKU)) {
            if (kage.size() >= KAZU) break;
            if (!Targets.lineOfSight(ctx.level, hi, t)) continue;
            Vec3 at = ctx.groundOr(t.position().add(0, 0.3, 0), 0.5, 4), to = t.position().subtract(hi).multiply(1, 0, 1);
            Vec3 dir = to.lengthSqr() < 0.05 ? ctx.forward() : to.normalize();
            // 遠いほど光は低く差し、影は長くなる
            float nobi = (float) Mth.clamp(1.1 + to.length() * 0.11, 1.2, 2.3);
            double len = nobi * t.getBbHeight();
            // 影の先に壁があれば、そこから壁へ立ち上がる
            Vec3 a = at.add(0, 0.7, 0);
            BlockHitResult h = ctx.level.clip(new ClipContext(a, a.add(dir.scale(len)), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, t));
            boolean kabe = h.getType() == HitResult.Type.BLOCK && h.getDirection().getAxis() != Direction.Axis.Y;
            double d = kabe ? h.getLocation().subtract(a).length() : 0;
            Direction n = h.getDirection();
            ctx.fx("kage", at).dir(dir).target(t).scale(nobi).params(kabe ? 1 : 0, (float) d, n.getStepX(), n.getStepZ(), NOKORU).range(64).send();
            kage.add(new Kage(t, at, dir, kabe ? d + 0.3 : len, kabe ? (len - d) / nobi : 0));
            if (t instanceof Mob m) {
                m.setTarget(null);
                m.getNavigation().stop();
            }
            Hit.of(ctx).share(0.34F).from(hi).knockback(0.08).hitstun(8).effect(NkEffects.PARALYSIS, 34).silent().apply(t);
        }
        if (kage.isEmpty()) return;
        ctx.sound("raiton.inabikari.yaku", 1.1F, 1F);
        int[] mae = {-1};
        ctx.every(NOKORU - 4, i -> {
            // 手が当たる瞬間に、足元か目の前の影を探す
            int in = Melee.hitIn(me);
            boolean utta = mae[0] >= 0 && in < 0 || !Melee.busy(me) && me.swinging && me.swingTime == 1;
            mae[0] = in;
            if (utta) for (Kage k : kage) utsu(ctx, k);
        });
    }

    /** 影の上を打った。痛みは、いまどこに居ようと本人へ */
    private static void utsu(JutsuContext ctx, Kage k) {
        if (k.uta >= UTERU || !k.foe.isAlive() || k.foe.level() != ctx.level) return;
        Vec3 te = ctx.caster.position().add(ctx.forward().scale(1.4)), v = te.subtract(k.at);
        double s = Mth.clamp(v.x * k.dir.x + v.z * k.dir.z, 0, k.len);
        Vec3 near = k.at.add(k.dir.scale(s));
        if (near.subtract(te).horizontalDistance() > 1.5 || Math.abs(te.y - near.y) > 2 + k.hi) return;
        k.uta++;
        Vec3 at = Targets.center(k.foe);
        ctx.fx("utsu", near.add(0, 0.05, 0)).dir(k.dir).target(k.foe).send();
        ctx.soundAt(near, "raiton.inabikari.utsu", 1.1F, 0.94F + 0.05F * k.uta);
        ctx.soundAt(at, "raiton.inabikari.utsu", 0.9F, 1.1F + 0.05F * k.uta);
        Hit.of(ctx).share(0.22F).from(near).knockback(0.1).launch(0.12).hitstop(2).effect(NkEffects.PARALYSIS, 14).silent().apply(k.foe);
    }
}
