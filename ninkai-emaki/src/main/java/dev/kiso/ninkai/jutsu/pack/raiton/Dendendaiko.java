package dev.kiso.ninkai.jutsu.pack.raiton;

import dev.kiso.ninkai.combat.Hit;
import dev.kiso.ninkai.combat.Targets;
import dev.kiso.ninkai.combat.effect.NkEffects;
import dev.kiso.ninkai.combat.entity.JutsuZone;
import dev.kiso.ninkai.jutsu.Jutsu;
import dev.kiso.ninkai.jutsu.JutsuContext;
import java.util.List;
import javax.annotation.Nullable;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

/**
 * 雷遁・雷でんでん: 柄つきの小太鼓を手首で回す。紐の玉が皮を打つたび、右の敵、左の敵へと交互に短い雷が跳ぶ。
 * 拍は「デン・デン・デンデン」から、だんだん詰まる。放すと最後の「デデン！」で両側が同時に鳴る。
 */
public final class Dendendaiko extends Jutsu {
    /** 皮を打つ拍(tick)。模型の動き dendendaiko/furu と体の動き jutsu_dendendaiko_hold も同じ並びで振っている */
    public static final int[] UCHI = {4, 8, 12, 14, 18, 21, 24, 26, 29, 31, 33, 35, 37, 39, 41, 43, 45, 47, 49};
    /** 放してから鳴るまで。デ・デン */
    public static final int DE = 2, DEN = 4, SHIMAU = 16;
    /** 放した印（fxParam） */
    public static final int HANASHITA = 1;
    private static final double TODOKU = 8.5;

    public Dendendaiko(Properties p) {
        super(p);
    }

    private static final class Taiko {
        @Nullable JutsuZone e;
        int t, n;
    }

    @Override
    public void channelStart(JutsuContext ctx) {
        Taiko o = ctx.data(Taiko.class, Taiko::new);
        o.e = JutsuZone.make(ctx, "raiton/dendendaiko/taiko").cylinder(0.5F, 1).attach(ctx.caster).filter(t -> false).life(maxChannelTicks() + 60).fade(4).place();
    }

    @Override
    public void channelTick(JutsuContext ctx) {
        Taiko o = ctx.data(Taiko.class);
        if (o == null) return;
        int t = o.t++;
        if (o.n >= UCHI.length || t != UCHI[o.n]) return;
        int side = o.n % 2 == 0 ? 1 : -1;
        // 四拍ごとの頭は少し低く。拍が耳に残る
        ctx.sound("raiton.dendendaiko.den", 0.9F, (side > 0 ? 1F : 1.12F) - (o.n % 4 == 0 ? 0.08F : 0));
        naru(ctx, side, 0.052F, false);
        o.n++;
    }

    @Override
    public void channelEnd(JutsuContext ctx) {
        Taiko o = ctx.data(Taiko.class);
        if (o == null || o.e == null || o.e.isRemoved()) return;
        if (ctx.aborted() || !ctx.caster.isAlive()) {
            o.e.finish();
            return;
        }
        o.e.setParam(HANASHITA);
        o.e.setLife(o.e.age() + SHIMAU);
        ctx.anim("jutsu_dendendaiko");
        ctx.later(DE, () -> ctx.sound("raiton.dendendaiko.den", 1.0F, 1.12F));
        ctx.later(DEN, () -> {
            ctx.sound("raiton.dendendaiko.dededen", 1.4F, 1F);
            naru(ctx, 1, 0.13F, true);
            naru(ctx, -1, 0.13F, true);
        });
    }

    /** side の側にいる、いちばん近い敵へ。そちらに居なければ、前のいちばん近い敵が代わりに鳴らされる */
    private static void naru(JutsuContext ctx, int side, float share, boolean shime) {
        Vec3 eye = ctx.eye(), right = ctx.right();
        List<LivingEntity> foes = ctx.enemiesInCone(eye, ctx.look(), TODOKU + (shime ? 1.5 : 0), 80);
        LivingEntity t = null;
        for (LivingEntity f : foes) if (Targets.center(f).subtract(eye).dot(right) * side > 0) {
            t = f;
            break;
        }
        if (t == null && !foes.isEmpty()) t = foes.get(0);
        Vec3 at = t != null ? Targets.center(t) : ctx.groundOr(eye.add(ctx.forward().scale(4.5)).add(right.scale(side * 2.6)), 1, 6);
        ctx.fxOn("naru").pos(at).target(t).dir(ctx.forward()).params(side, shime ? 1 : 0).send();
        if (t == null) return;
        Hit.of(ctx).share(share).from(eye).knockback(shime ? 0.55 : 0.05).launch(shime ? 0.2 : 0).hitstop(shime ? 2 : 0).effect(NkEffects.PARALYSIS, shime ? 24 : 6).silent().apply(t);
    }
}
