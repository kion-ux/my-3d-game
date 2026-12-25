package dev.kiso.ninkai.jutsu.pack.doton;

import dev.kiso.ninkai.combat.melee.Melee;
import dev.kiso.ninkai.anim.NkAnim;
import dev.kiso.ninkai.combat.Hit;
import dev.kiso.ninkai.combat.entity.JutsuZone;
import dev.kiso.ninkai.combat.terrain.Terrain;
import dev.kiso.ninkai.jutsu.Jutsu;
import dev.kiso.ninkai.jutsu.JutsuContext;
import dev.kiso.ninkai.mobility.Mobility;
import dev.kiso.ninkai.util.NkId;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import javax.annotation.Nullable;
import net.minecraft.core.Holder;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/**
 * 土遁・土竜潜り: 頭から地面へ飛び込み、土竜の爪で掻き分けて地中を走る。外からは盛り上がる土の筋だけが見える。
 * 潜っている間は攻撃を受けず、向いた方へ進み続ける。壁に突き当たると、その下をくぐって裏側へ抜ける（家も土壁も素通り）。
 * 離すと真上へ飛び出す。狙いは足元からの一撃と、続けて空中の追い打ち。
 * 進む動きは操作する側で計算する（client/jutsu/doton/MoguriRide）。
 */
public final class Moguri extends Jutsu {
    /** 飛び込んでから体が土に隠れるまで */
    public static final int DIVE = 7;
    /** くぐれる壁の厚さ */
    private static final double THICK = 6;
    private static final AttributeModifier STEP = new AttributeModifier(NkId.of("moguri_step"), 0.65, AttributeModifier.Operation.ADD_VALUE);

    public Moguri(Properties p) {
        super(p);
    }

    private static final class Burrow {
        @Nullable JutsuZone mound;
        boolean under;
        Vec3 last = Vec3.ZERO;
        /** 直前の1tickで進んだ向きと幅 */
        Vec3 pace = Vec3.ZERO;
        int stuck, lost;
        final Map<Integer, Long> tripped = new HashMap<>();
    }

    @Override
    public boolean canCast(JutsuContext ctx) {
        LivingEntity who = ctx.caster;
        if (who.isPassenger()) return ctx.fail(Component.translatable("jutsu.ninkai.doton.moguri.mounted"));
        return !who.isInWater() && !who.isInLava() && ctx.ground(who.position(), 0.5, 1.6) != null || ctx.fail(Component.translatable("jutsu.ninkai.doton.moguri.noground"));
    }

    @Override
    public void channelStart(JutsuContext ctx) {
        Burrow b = ctx.data(Burrow.class, Burrow::new);
        LivingEntity who = ctx.caster;
        b.last = who.position();
        NkAnim.play(who, "cast_dive_in");
        Mobility.root(who, DIVE);
        Mobility.noFall(who, 60);
        b.mound = JutsuZone.make(ctx, "doton/moguri/tunnel").cylinder(1.2F, 0.8F).life(1_000_000).fade(56).attach(who).place();
        Vec3 at = ctx.groundOr(who.position(), 0.5, 1.6);
        ctx.fx("dive", at).entity(who).dir(ctx.forward()).send();
        ctx.sound("doton.moguri.dive", 1.1F, 1F);
    }

    private static void step(LivingEntity who, boolean on) {
        Holder<Attribute> h = Attributes.STEP_HEIGHT;
        AttributeInstance a = who.getAttribute(h);
        if (a == null) return;
        a.removeModifier(STEP.id());
        if (on) a.addTransientModifier(STEP);
    }

    @Override
    public void channelTick(JutsuContext ctx) {
        Burrow b = ctx.data(Burrow.class);
        LivingEntity who = ctx.caster;
        if (b == null || b.mound == null || ctx.tick < DIVE) return;
        if (who.isPassenger()) {
            ctx.endChannel();
            return;
        }
        if (!b.under) {
            b.under = true;
            b.mound.setParam(1);
            step(who, true);
            if (who instanceof Player p) p.setForcedPose(Pose.SWIMMING);
        }
        // 状態異常の付け外しで姿が戻されることがあるので、毎回隠し直す
        who.setInvisible(true);
        Mobility.iframes(who, 3);
        Melee.bar(who, 3); // 潜ったまま殴ることはできない
        who.resetFallDistance();
        who.clearFire();
        Vec3 at = who.position(), step = at.subtract(b.last);
        b.pace = step.multiply(1, 0, 1);
        b.last = at;
        if (ctx.tick % 8 == 0) for (Mob m : ctx.level.getEntitiesOfClass(Mob.class, who.getBoundingBox().inflate(24), m -> m.getTarget() == who)) m.setTarget(null);
        // 足場の無い所（崖の外・水の中）では潜っていられない
        b.lost = who.isInWater() || who.isInLava() || ctx.ground(at, 0.6, 1.8) == null ? b.lost + 1 : 0;
        if (b.lost > 5) {
            ctx.endChannel();
            return;
        }
        if (!(who instanceof Player)) stalk(ctx, who);
        // 壁の下をくぐる
        b.stuck = ctx.tick > DIVE + 2 && step.horizontalDistance() < 0.05 ? b.stuck + 1 : 0;
        if (b.stuck >= 2 && ctx.tick % 2 == 0) pass(ctx, b);
        // 真上に居る敵は足をすくわれる
        long now = ctx.level.getGameTime();
        for (LivingEntity t : ctx.enemies(at.add(0, 0.4, 0), 0.9)) {
            if (b.tripped.getOrDefault(t.getId(), 0L) > now) continue;
            b.tripped.put(t.getId(), now + 24);
            Hit.of(ctx).share(0.15F).dir(ctx.forward()).knockback(0.12).launch(0.24).hitstun(10).apply(t);
            ctx.soundAt(t.position(), "doton.moguri.trip", 0.9F, 1F);
        }
    }

    /** NPC は自分で標的の足元へ進み、着いたら飛び出す */
    private static void stalk(JutsuContext ctx, LivingEntity who) {
        LivingEntity t = ctx.target(24);
        if (t == null) return;
        Vec3 d = t.position().subtract(who.position());
        double far = d.horizontalDistance();
        if (far < 1.1 && ctx.tick > DIVE + 6) {
            ctx.endChannel();
            return;
        }
        double k = Math.min(0.46, far) / Math.max(0.01, far);
        who.setDeltaMovement(d.x * k, who.getDeltaMovement().y, d.z * k);
    }

    /** 進む先が壁なら、下をくぐって向こう側の地面へ出る */
    private static void pass(JutsuContext ctx, Burrow b) {
        LivingEntity who = ctx.caster;
        Vec3 at = who.position(), f = ctx.forward();
        Vec3 low = at.add(0, 0.35, 0);
        if (ctx.level.clip(new ClipContext(low, low.add(f.scale(1.0)), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, who)).getType() == HitResult.Type.MISS) return;
        for (double s = 1.2; s <= THICK; s += 0.4) {
            Vec3 p = at.add(f.scale(s)), g = ctx.ground(p.add(0, 0.1, 0), 1.2, 1.6);
            if (g == null || Math.abs(g.y - at.y) > 1.6) continue;
            // 出た先で立てるだけの高さがあること
            if (!ctx.level.noCollision(who, who.getDimensions(Pose.STANDING).makeBoundingBox(g.add(0, 0.02, 0)))) continue;
            if (!Mobility.blink(who, g, who.getYRot(), who.getXRot(), 0)) continue;
            b.stuck = 0;
            b.last = g;
            ctx.fx("pass", at).dir(f).target(g).send();
            ctx.soundAt(g, "doton.moguri.trip", 1F, 0.8F);
            return;
        }
    }

    @Override
    public void channelEnd(JutsuContext ctx) {
        Burrow b = ctx.data(Burrow.class);
        LivingEntity who = ctx.caster;
        if (b == null) return;
        step(who, false);
        if (who instanceof Player p) p.setForcedPose(null);
        if (b.under) who.setInvisible(who.hasEffect(MobEffects.INVISIBILITY));
        if (b.mound != null) b.mound.finish();
        NkAnim.stop(who, "cast_dive_in");
        if (ctx.aborted()) return;
        // 走ったまま出ると、本人の画面では通信の分だけ先に居る。手の柱がその足元から出るように先を読む
        Vec3 ahead = who instanceof Player ? b.pace.scale(2) : Vec3.ZERO;
        Vec3 at = ctx.ground(who.position().add(ahead.lengthSqr() > 4 ? Vec3.ZERO : ahead), 0.6, 1.8);
        if (at == null) at = ctx.ground(who.position(), 0.6, 1.8);
        Mobility.noFall(who, 60);
        NkAnim.play(who, "cast_dive");
        if (at == null || who.isInWater()) {
            Mobility.launch(who, new Vec3(0, 0.55, 0), 30);
            return;
        }
        Mobility.iframes(who, 6);
        // 近くの相手の方へ寄りながら昇る
        Vec3 lean = Vec3.ZERO;
        LivingEntity prey = ctx.target(5, 40);
        if (prey != null) {
            Vec3 d = prey.position().subtract(at);
            double far = Math.max(0.01, d.horizontalDistance());
            lean = new Vec3(d.x, 0, d.z).scale(Mth.clamp(far - 0.9, 0, 2.2) * 0.075 / far);
        }
        Mobility.launch(who, new Vec3(lean.x, 1.02, lean.z), 40);
        ctx.fx("burst", at).entity(who).dir(ctx.forward()).send();
        ctx.soundAt(at, "doton.moguri.burst", 1.5F, 1F);
        Set<Integer> done = new HashSet<>();
        for (LivingEntity t : ctx.enemies(at, 2.5)) {
            done.add(t.getId());
            Hit.of(ctx).share(1.1F).from(at).knockback(0.14).launch(0.98).heavy().guardBreak(1.5F).apply(t);
        }
        for (LivingEntity t : ctx.enemies(at, 4)) if (done.add(t.getId())) Hit.of(ctx).share(0.45F).from(at).knockback(0.9).launch(0.35).apply(t);
        Terrain.by(ctx).noRim().debris(8, 0.55F).crater(at, 2.1, 1.3);
    }
}
