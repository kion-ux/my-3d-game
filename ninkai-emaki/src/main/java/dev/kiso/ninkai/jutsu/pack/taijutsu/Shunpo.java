package dev.kiso.ninkai.jutsu.pack.taijutsu;

import dev.kiso.ninkai.combat.WorldLeftovers;
import dev.kiso.ninkai.combat.Allies;
import dev.kiso.ninkai.combat.CombatState;
import dev.kiso.ninkai.combat.HitEvent;
import dev.kiso.ninkai.combat.HitStop;
import dev.kiso.ninkai.combat.Targets;
import dev.kiso.ninkai.combat.clash.Midare;
import dev.kiso.ninkai.fx.Fx;
import dev.kiso.ninkai.jutsu.Jutsu;
import dev.kiso.ninkai.jutsu.JutsuContext;
import dev.kiso.ninkai.sound.NkSounds;
import java.util.Map;
import java.util.WeakHashMap;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;

/**
 * 体術・瞬歩: 残像と砂煙を残して消え、相手の背後に現れる。相手の首筋に朱の「隙」が浮かび、消える前に当てた一撃は会心になる。
 * 相手がいなければ、向いている方へ8ブロック跳ぶ。
 */
public final class Shunpo extends Jutsu {
    private static final int WINDOW = 36;
    private static final float CRIT = 1.6F;

    /** 術者ごとの、背後を取った相手と期限 */
    private record Opening(int target, long until) {}

    private static final Map<LivingEntity, Opening> OPEN = WorldLeftovers.track(new WeakHashMap<>());

    public Shunpo(Properties p) {
        super(p);
        NeoForge.EVENT_BUS.addListener(Shunpo::strike);
    }

    private static void strike(HitEvent.Pre e) {
        LivingEntity who = e.hit.attacker;
        Opening o = who == null ? null : OPEN.get(who);
        if (o == null || e.amount <= 0 || o.target != e.target.getId()) return;
        OPEN.remove(who);
        if (!(who.level() instanceof ServerLevel level) || level.getGameTime() > o.until) return;
        e.amount *= CRIT;
        Vec3 at = Targets.center(e.target).add(0, e.target.getBbHeight() * 0.22, 0);
        Fx.on(e.target, "taijutsu/shunpo/crit").pos(at).dir(Karada.flat(e.target.position().subtract(who.position()), who.getLookAngle())).scale(Mth.clamp(e.target.getBbHeight() / 1.9F, 0.7F, 2.5F)).send();
        NkSounds.play(level, at, "taijutsu.shunpo.crit", 1F, 1F, 0.03F);
        // 死角からの一撃は構えを大きく崩す。二人とも一拍止まる
        Midare.add(e.target, 26F, who);
        HitStop.apply(level, 4, who, e.target);
    }

    @Override
    public void execute(JutsuContext ctx) {
        LivingEntity w = ctx.caster, foe = ctx.target(16, 14);
        Vec3 from = w.position();
        ctx.sound("taijutsu.shunpo.vanish", 0.9F, 1F);
        // 影が抜けるのは構えが沈み切った時（1.6）
        ctx.later(2, () -> {
            LivingEntity t = foe != null && foe.isAlive() && foe.level() == w.level() && foe.distanceToSqr(w) < 24 * 24 ? foe : null;
            Vec3 to = t == null ? null : behind(ctx, t);
            if (to == null) {
                t = null;
                to = ahead(ctx, 8);
            }
            Vec3 left = w.position(), look = t == null ? ctx.forward() : Karada.flat(t.position().subtract(to), ctx.forward());
            var fx = ctx.fx("step", left).entity(w).target(to).dir(look).params(t == null ? 0 : 1, t == null ? 0 : t.getId());
            fx.send();
            move(w, to, look, t);
            ctx.soundAt(to, "taijutsu.shunpo.appear", 0.9F, 1F);
            if (t == null) return;
            // 目の前から消えられた相手は、一瞬だけ見失う
            CombatState.hitstun(t, 8);
            if (t instanceof Mob m) m.getNavigation().stop();
            OPEN.put(w, new Opening(t.getId(), ctx.level.getGameTime() + WINDOW));
            ctx.fxOn(t, "opening").entity(w).target(t).params(WINDOW).send();
        });
    }

    private static void move(LivingEntity w, Vec3 to, Vec3 look, @Nullable LivingEntity t) {
        float yaw = (float) (Mth.atan2(-look.x, look.z) * Mth.RAD_TO_DEG), pitch = 0;
        if (t != null) {
            Vec3 d = Targets.center(t).add(0, t.getBbHeight() * 0.2, 0).subtract(to.add(0, w.getEyeHeight(), 0));
            pitch = (float) Mth.clamp(-Mth.atan2(d.y, d.horizontalDistance()) * Mth.RAD_TO_DEG, -50, 50);
        }
        w.stopRiding();
        w.setDeltaMovement(Vec3.ZERO);
        w.fallDistance = 0;
        if (w instanceof ServerPlayer p) p.connection.teleport(to.x, to.y, to.z, t == null ? p.getYRot() : yaw, t == null ? p.getXRot() : pitch);
        else {
            w.moveTo(to.x, to.y, to.z, yaw, pitch);
            w.setYHeadRot(yaw);
            w.setYBodyRot(yaw);
        }
        w.hurtMarked = true;
    }

    // ------------------------------------------------------------ 立てる場所

    /** 相手の背後。塞がっていれば斜め後ろ、横の順に探す */
    @Nullable
    private static Vec3 behind(JutsuContext ctx, LivingEntity t) {
        float yaw = t instanceof Mob ? t.yBodyRot : t.getYHeadRot();
        Vec3 back = Vec3.directionFromRotation(0, yaw).scale(-1);
        double r = 2.1 + Math.max(0, t.getBbWidth() - 0.6) * 0.6;
        for (double k : new double[] {r, r * 0.75, r * 1.35}) {
            for (int a : new int[] {0, 28, -28, 56, -56, 90, -90, 125, -125}) {
                Vec3 p = safe(ctx, t.position().add(back.yRot(a * Mth.DEG_TO_RAD).scale(k)), t.onGround() ? 1.3 : 0.4, t.onGround() ? 3 : 0.4, !t.onGround());
                if (p != null && Targets.clear(ctx.level, p.add(0, ctx.caster.getBbHeight() * 0.7, 0), Targets.center(t), t)) return p;
            }
        }
        return null;
    }

    /** 前へ。段差は上がり、壁と奈落の手前で止まる */
    private static Vec3 ahead(JutsuContext ctx, double range) {
        LivingEntity w = ctx.caster;
        Vec3 at = w.position(), dir = ctx.forward(), best = at;
        boolean air = !w.onGround() && !w.isInWater();
        for (double d = 0.5; d <= range; d += 0.5) {
            Vec3 p = safe(ctx, at.add(dir.scale(0.5)), 1.15, air ? 0 : 2.5, true);
            if (p == null) break;
            at = p;
            if (air || ctx.surface(p.add(0, 0.3, 0), 0, 3.5) != null) best = p;
        }
        return best;
    }

    /** 体が入り、足元が危なくない場所。air なら地面が無くてもよい */
    @Nullable
    private static Vec3 safe(JutsuContext ctx, Vec3 p, double up, double down, boolean air) {
        LivingEntity w = ctx.caster;
        Vec3 g = ctx.surface(p.add(0, 0.02, 0), up, Math.max(0.05, down));
        if (g == null && !air) return null;
        Vec3 at = g == null ? p : g.add(0, 0.01, 0);
        AABB box = w.getDimensions(w.getPose()).makeBoundingBox(at);
        if (!ctx.level.noCollision(w, box) || !ctx.level.getWorldBorder().isWithinBounds(box) || at.y < ctx.level.getMinBuildHeight()) return null;
        for (BlockPos b : BlockPos.betweenClosed(BlockPos.containing(box.minX, box.minY - 0.5, box.minZ), BlockPos.containing(box.maxX, box.maxY, box.maxZ))) {
            BlockState s = ctx.level.getBlockState(b);
            if (s.getFluidState().is(FluidTags.LAVA) || s.is(net.minecraft.tags.BlockTags.FIRE) || s.is(Blocks.MAGMA_BLOCK) || s.is(Blocks.CACTUS) || s.is(net.minecraft.tags.BlockTags.CAMPFIRES)) return null;
        }
        return at;
    }

    /** AI や他の術から: いま隙を突ける相手か */
    static boolean opened(LivingEntity who, LivingEntity t) {
        Opening o = OPEN.get(who);
        return o != null && o.target == t.getId() && who.level().getGameTime() <= o.until && Allies.canHarm(who, t);
    }
}
