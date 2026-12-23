package dev.kiso.ninkai.jutsu.pack.raiton;

import dev.kiso.ninkai.combat.Allies;
import dev.kiso.ninkai.combat.Flood;
import dev.kiso.ninkai.combat.Hit;
import dev.kiso.ninkai.combat.Targets;
import dev.kiso.ninkai.combat.effect.NkEffects;
import dev.kiso.ninkai.jutsu.Jutsu;
import dev.kiso.ninkai.jutsu.JutsuContext;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.Vec3;

/**
 * 雷遁・連鎖雷: 1人目から次々と跳ぶ稲妻。跳ぶたびに少し細るが、濡れた相手を通れば衰えない。
 * 最後に雷の鎖が張り詰め、繋がれた全員を1か所へ引き寄せる（次の大技の的をまとめる術）。
 */
public final class Rensarai extends Jutsu {
    private static final int HOP = 3, MOST = 6;
    private static final double REACH = 16, JUMP = 7;

    public Rensarai(Properties p) {
        super(p);
    }

    @Override
    public void execute(JutsuContext ctx) {
        LivingEntity first = ctx.target(REACH, 22);
        if (first == null) {
            Vec3 at = ctx.level.clip(new ClipContext(ctx.eye(), ctx.eye().add(ctx.look().scale(9)), ClipContext.Block.COLLIDER, ClipContext.Fluid.ANY, ctx.caster)).getLocation();
            ctx.fxOn("whiff").pos(at).send();
            ctx.sound("raiton.rensarai.hop", 0.9F, 0.9F);
            // 水面を叩けば、そこに浸かる者へは届く
            ctx.later(2, () -> {
                for (LivingEntity t : Flood.conduct(ctx, at, 1.5, 8)) Hit.of(ctx).share(0.4F).effect(NkEffects.PARALYSIS, 20).apply(t);
            });
            return;
        }
        List<LivingEntity> chain = new ArrayList<>(List.of(first)), source = new ArrayList<>();
        source.add(null);
        link(ctx, chain, source);
        List<LivingEntity> bound = new ArrayList<>();
        int n = chain.size(), end = n * HOP + 3;
        float power = 1;
        for (int i = 0; i < n; i++) {
            LivingEntity t = chain.get(i), from = source.get(i);
            // 濡れた体を通る間は衰えない
            if (i > 0 && !NkEffects.isWet(t)) power *= 0.88F;
            float w = power;
            int order = i;
            // 指が前へ伸びきる1tick後に1人目へ
            ctx.later(1 + i * HOP, () -> hop(ctx, from, t, w, order, end - 1 - order * HOP, bound));
        }
        if (n > 1) ctx.later(end, () -> haul(ctx, bound));
    }

    /** 次に跳ぶ相手を決める。今いる相手から近い順に、行き止まりなら前に通った相手から枝分かれして続ける */
    private static void link(JutsuContext ctx, List<LivingEntity> chain, List<LivingEntity> source) {
        while (chain.size() < MOST) {
            LivingEntity next = null, from = null;
            for (int i = chain.size() - 1; i >= 0 && next == null; i--) {
                from = chain.get(i);
                Vec3 c = Targets.center(from);
                next = Targets.nearest(ctx.level, c, JUMP, t -> !chain.contains(t) && Allies.canHarm(ctx.caster, t) && Targets.lineOfSight(ctx.level, c, t));
            }
            if (next == null) return;
            chain.add(next);
            source.add(from);
        }
    }

    private static void hop(JutsuContext ctx, LivingEntity from, LivingEntity t, float w, int order, int hold, List<LivingEntity> bound) {
        if (!t.isAlive() || t.isRemoved()) return;
        boolean wet = NkEffects.isWet(t);
        Vec3 a = from == null ? ctx.rightHand() : Targets.center(from);
        ctx.fxOn("hop").pos(a).target(t).params(from == null ? -1 : from.getId(), w, hold, wet ? 1 : 0).range(96).send();
        ctx.soundAt(Targets.center(t), "raiton.rensarai.hop", 1.1F, 0.92F + order * 0.07F);
        // 稲妻の先頭が届く2tick後に当たる
        ctx.later(2, () -> {
            if (!t.isAlive()) return;
            Hit.of(ctx).share(0.60F * w).from(a).knockback(0.1).hitstun(10).effect(NkEffects.PARALYSIS, hold + 14).silent().apply(t);
            bound.add(t);
            for (LivingEntity o : Flood.conduct(ctx, t.position(), 1, 6)) if (o != t) Hit.of(ctx).share(0.25F * w).effect(NkEffects.PARALYSIS, 16).every("rensarai.wet", 12).apply(o);
        });
    }

    /** 鎖が張って、繋がれた者を真ん中へ引き寄せる */
    private static void haul(JutsuContext ctx, List<LivingEntity> bound) {
        bound.removeIf(e -> !e.isAlive() || e.isRemoved());
        if (bound.size() < 2) return;
        Vec3 mid = Vec3.ZERO;
        for (LivingEntity e : bound) mid = mid.add(Targets.center(e));
        Vec3 at = mid.scale(1.0 / bound.size());
        ctx.fx("haul", at).scale(1).send();
        ctx.soundAt(at, "raiton.rensarai.haul", 1.4F, 1F);
        for (LivingEntity e : bound) {
            double far = e.position().distanceTo(at);
            Hit.of(ctx).share(0.22F).pull(new Vec3(at.x, e.getY() + 0.4, at.z), Math.min(1.1, 0.15 + far * 0.17)).hitstun(12).effect(NkEffects.PARALYSIS, 24).apply(e);
        }
    }
}
