package dev.kiso.ninkai.jutsu.pack.futon;

import dev.kiso.ninkai.combat.Hit;
import dev.kiso.ninkai.combat.Targets;
import dev.kiso.ninkai.combat.entity.JutsuEntity;
import dev.kiso.ninkai.combat.entity.JutsuZone;
import dev.kiso.ninkai.fx.Fx;
import dev.kiso.ninkai.jutsu.Jutsu;
import dev.kiso.ninkai.jutsu.JutsuContext;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/**
 * 風遁・風鈴: 宙に硝子の風鈴を吊る（三つまで。四つ目を吊ると一番古い物が落ちる）。
 * 敵が6ブロックに入ると鳴って輪郭を照らし、短冊が伸びて斬る。三つは高さの違う音で、続けて鳴ると和音になる。
 */
public final class Fuurin extends Jutsu {
    /** 吊るまで / 鳴ってから刃が届くまで / 次に鳴れるまで */
    public static final int TSURU = 5, KIRU = 5, MA = 44;
    public static final float KIKU = 6;
    private static final String KIND = "futon/fuurin/suzu";
    private static final String[] OTO = {"ichi", "ni", "san"};

    public Fuurin(Properties p) {
        super(p);
    }

    /** 一つの風鈴 */
    private static final class Suzu {
        int machi = 12, naru;
        /** 斬った回数。初めの一太刀が一番よく切れる */
        int kazu;
    }

    @Override
    public void execute(JutsuContext ctx) {
        Vec3 at = basho(ctx);
        ctx.fxOn("tsuru").target(at).send();
        ctx.sound("futon.fuurin.tsuru", 0.9F, 1F);
        ctx.later(TSURU, () -> {
            int no = aki(ctx);
            Suzu s = new Suzu();
            JutsuZone.make(ctx, KIND).sphere(KIKU).param(no).life(1200).fade(16).data(s).onTick(z -> kiku(ctx, z, s)).place(at);
        });
    }

    /** 吊る所。見ている方の3ブロック先の右寄り、頭より少し上（狙う相手を隠さない）。壁や天井の手前で止める */
    private static Vec3 basho(JutsuContext ctx) {
        Vec3 eye = ctx.eye(), f = ctx.forward(), to = eye.add(f.scale(3.2)).add(ctx.right().scale(1.25)).add(0, 1.15, 0);
        HitResult w = ctx.level.clip(new ClipContext(eye, to, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, ctx.caster));
        if (w.getType() != HitResult.Type.MISS) to = eye.lerp(w.getLocation(), 0.8);
        HitResult up = ctx.level.clip(new ClipContext(to, to.add(0, 0.9, 0), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, ctx.caster));
        if (up.getType() != HitResult.Type.MISS) to = to.add(0, up.getLocation().y - to.y - 0.9, 0);
        return to;
    }

    /** 空いている音の番号。三つとも吊ってあれば、一番古い物を落として譲ってもらう */
    private static int aki(JutsuContext ctx) {
        List<JutsuZone> mine = new ArrayList<>();
        for (JutsuEntity j : JutsuEntity.all(ctx.level)) if (j instanceof JutsuZone z && z.data instanceof Suzu && !z.ending() && !z.isRemoved() && z.getOwner() == ctx.caster) mine.add(z);
        mine.sort(Comparator.comparingInt((JutsuZone z) -> z.age()).reversed());
        while (mine.size() > 2) ochiru(ctx, mine.removeFirst());
        for (int i = 0; i < 3; i++) {
            int n = i;
            if (mine.stream().noneMatch(z -> Math.round(z.fxParam()) == n)) return i;
        }
        return 0;
    }

    private static void ochiru(JutsuContext ctx, JutsuZone z) {
        ctx.soundAt(z.position(), "futon.fuurin.ware", 1F, 1F);
        z.finish();
    }

    private static void kiku(JutsuContext ctx, JutsuZone z, Suzu s) {
        if (z.life() - z.age() == 1) ctx.soundAt(z.position(), "futon.fuurin.ware", 1F, 1F);
        if (s.machi > 0) s.machi--;
        // 誰もいなくても、たまに風で小さく鳴る
        if (z.age() % 97 == 60 + z.getId() % 30) ctx.soundAt(z.position(), "futon.fuurin.yure", 0.35F, 1F + 0.12F * z.fxParam());
        if (s.machi > 0 || z.age() % 3 != 0) return;
        LivingEntity near = null;
        double best = KIKU * KIKU;
        for (LivingEntity e : z.inside()) {
            double d = e.distanceToSqr(z.position());
            if (d >= best || !Targets.lineOfSight(z.level(), z.position().add(0, -0.4, 0), e)) continue;
            best = d;
            near = e;
        }
        if (near == null) return;
        LivingEntity foe = near;
        s.machi = MA;
        int no = Math.round(z.fxParam()), n = s.kazu++;
        ctx.soundAt(z.position(), "futon.fuurin." + OTO[no], 1.8F, 1F);
        foe.addEffect(new MobEffectInstance(MobEffects.GLOWING, 26, 0, false, false), ctx.caster);
        Fx.on(z, "futon/fuurin/naru").target(foe).range(48).send();
        ctx.detached(KIRU, 1, 1, i -> {
            if (z.isRemoved() || !foe.isAlive() || foe.level() != z.level() || foe.distanceToSqr(z.position()) > (KIKU + 3) * (KIKU + 3)) return;
            Vec3 way = Targets.center(foe).subtract(z.position());
            Vec3 flat = way.multiply(1, 0, 1);
            flat = flat.lengthSqr() < 0.01 ? new Vec3(0, 0, 1) : flat.normalize();
            z.hit().share(n == 0 ? 0.80F : 0.30F).from(z.position()).dir(flat).knockback(0.45).launch(0.06).hitstop(2).hitstun(8).plain().apply(foe);
            Fx.at((ServerLevel) z.level(), "futon/fuurin/kiru", Targets.center(foe)).dir(way.normalize()).params(no).range(48).send();
            ctx.soundAt(Targets.center(foe), "futon.fuurin.kiru", 1.3F, 1F + 0.05F * no);
        });
    }
}
