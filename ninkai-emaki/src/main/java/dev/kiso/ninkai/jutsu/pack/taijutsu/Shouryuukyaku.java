package dev.kiso.ninkai.jutsu.pack.taijutsu;

import dev.kiso.ninkai.anim.NkAnim;
import dev.kiso.ninkai.combat.Hit;
import dev.kiso.ninkai.combat.HitStop;
import dev.kiso.ninkai.combat.Targets;
import dev.kiso.ninkai.combat.effect.NkEffects;
import dev.kiso.ninkai.combat.terrain.Terrain;
import dev.kiso.ninkai.jutsu.Jutsu;
import dev.kiso.ninkai.jutsu.JutsuContext;
import dev.kiso.ninkai.mobility.CameraCue;
import dev.kiso.ninkai.util.NkId;
import java.util.List;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.phys.Vec3;

/**
 * 体術・昇竜脚: 地に付くほど沈み、踵で相手を真上へ蹴り上げて共に昇る。
 * 当たれば追撃の受付が開き、左クリックで空中の三連打、三打目からかかと落としへつながる。
 */
public final class Shouryuukyaku extends Jutsu {
    private static final double RISE = 0.97;
    /** 空中の三打: 振り下ろしの拳 → 一回りして突き込む踵 → 突き上げる膝。どれも 6 tick 目が当たりの形なので、SWING tick で当たる速さに合わせる */
    private static final String[] AIR = {"air_combo_1", "air_combo_2", "tai_kuu_hiza"};
    private static final int SWING = 5;
    private static final AttributeModifier FLOAT = new AttributeModifier(NkId.of("shouryuu_float"), -0.86, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL);

    public Shouryuukyaku(Properties p) {
        super(p);
    }

    private static final class Air {
        LivingEntity foe;
        Vec3 dir;
        int clock, stage, next, queued;
        /** 空中で漂っていられる残り */
        int hang;
        /** 踵を当ててから自分が落ち始めるまで。相手が先に地に着く */
        int sink;
        boolean kicked, dropping, floating, over;
    }

    @Override
    public FollowUp followUp() {
        return new FollowUp("jutsu.ninkai.taijutsu.shouryuukyaku.follow", 14, 34, ctx -> chase(ctx, ctx.data(Air.class, Air::new)));
    }

    // ------------------------------------------------------------ 蹴り上げ

    @Override
    public void execute(JutsuContext ctx) {
        Air a = ctx.data(Air.class, Air::new);
        a.foe = ctx.target(5.5, 40);
        a.dir = Karada.toward(ctx.caster, a.foe, ctx.forward());
        ctx.sound("taijutsu.breath", 0.8F, 0.86F);
        ctx.fxOn("coil").dir(a.dir).send();
        if (a.foe != null) Karada.slide(ctx, a.dir, Karada.gap(ctx.caster, a.foe) - 0.7, 1.5);
        ctx.every(170, i -> tick(ctx, a));
    }

    private void tick(JutsuContext ctx, Air a) {
        LivingEntity w = ctx.caster;
        if (a.over) return;
        if (Karada.still(w)) return;
        int t = a.clock++;
        if (t == 3) {
            a.dir = Karada.toward(w, a.foe != null && a.foe.isAlive() ? a.foe : null, ctx.forward());
            Karada.face(w, a.dir);
        }
        if (t == 4) kick(ctx, a);
        if (t <= 4) return;
        w.fallDistance = 0;
        // 相手の体が先に浮く。追いかけて並ぶ
        if (t == (a.kicked ? 7 : 5)) HitStop.set(w, new Vec3(a.dir.x * 0.06, a.kicked ? RISE : 0.72, a.dir.z * 0.06));
        if (t < 10) return;

        // 頂の近くでは二人とも漂う
        if (a.kicked && !a.dropping && a.hang > 0 && a.foe.isAlive() && a.foe.level() == w.level()) {
            a.hang--;
            if (!a.floating && w.getDeltaMovement().y < 0.22) lift(a, w, true);
        } else if (a.floating && !a.dropping) lift(a, w, false);

        if (a.next > 0 && --a.next == 0) {
            land(ctx, a);
            return;
        }
        if (a.dropping) {
            if (a.sink > 0) a.sink--;
            else if (a.next == 0 && !w.onGround() && !w.isInWater()) HitStop.set(w, new Vec3(a.dir.x * -0.24, -1.7, a.dir.z * -0.24)); // 割れ目の縁へ、相手から少し退いて降りる
            else if (a.next == 0) {
                heel(ctx, w.position(), a);
                finish(a, w);
                return;
            }
        }
        if (t > 11 && a.next == 0 && !a.dropping && (w.onGround() || w.isInWater() || w.onClimbable())) {
            Vec3 g = ctx.ground(w.position().add(0, 0.3, 0), 0.5, 1.2);
            if (g != null) ctx.fx("touch", g).send();
            finish(a, w);
        }
    }

    private void kick(JutsuContext ctx, Air a) {
        LivingEntity w = ctx.caster;
        List<LivingEntity> near = Karada.front(w, a.dir, 2.7, 58, a.foe);
        LivingEntity main = near.isEmpty() ? null : near.getFirst();
        for (LivingEntity t : near) {
            Hit h = Hit.of(ctx).share(t == main ? 0.36F : 0.24F).from(w.position()).dir(a.dir).knockback(t == main ? 0.02 : 0.35).launch(t == main ? RISE + 0.04 : 0.6).hitstop(4).hitstun(t == main ? 26 : 8).guardBreak(1.6F).style(Hit.Style.HEAVY).plain();
            if (h.apply(t).landed() && t == main) a.kicked = true;
        }
        if (a.kicked) a.foe = main;
        Vec3 foot = w.position().add(a.dir.scale(0.7));
        var fx = ctx.fx("rise", ctx.groundOr(foot.add(0, 0.6, 0), 0.5, 2)).entity(w).dir(a.dir).params(a.kicked ? 1 : 0);
        if (a.kicked) fx.target(main);
        fx.send();
        ctx.sound(a.kicked ? "taijutsu.shouryuu.kick" : "taijutsu.whoosh_heavy", 1F, 1F);
        ctx.sound("taijutsu.shouryuu.dragon", a.kicked ? 1F : 0.6F, 1F);
        // 追撃は当たった時だけ
        if (!a.kicked) {
            ctx.closeFollowUp();
            return;
        }
        HitStop.apply(ctx.level, 4, w);
        a.hang = 30;
        // 術者が途中で倒れても、相手が漂ったままにならないように
        ctx.detached(10, 10, 16, i -> {
            if (a.floating && (i == 15 || !w.isAlive() || w.isRemoved())) lift(a, w, false);
        });
        if (ctx.player() != null) CameraCue.kick(ctx.player(), -4.5F, 0, 1.2F);
        ctx.openFollowUp(5, 38);
    }

    /** 漂う間は重力を弱める。保存されない一時的な物なので、抜けても体に残らない */
    private static void lift(Air a, LivingEntity w, boolean on) {
        a.floating = on;
        for (LivingEntity e : new LivingEntity[] {w, a.foe}) {
            if (e == null) continue;
            AttributeInstance g = e.getAttribute(Attributes.GRAVITY);
            if (g == null) continue;
            g.removeModifier(FLOAT.id());
            if (on) {
                g.addTransientModifier(FLOAT);
                HitStop.set(e, new Vec3(e.getDeltaMovement().x * 0.4, Math.min(0.1, e.getDeltaMovement().y), e.getDeltaMovement().z * 0.4));
            }
        }
    }

    private void finish(Air a, LivingEntity w) {
        a.over = true;
        lift(a, w, false);
        w.fallDistance = 0;
    }

    // ------------------------------------------------------------ 追撃

    /** 左クリック。打っている途中なら1回だけ予約する */
    private void chase(JutsuContext ctx, Air a) {
        if (a.over || a.dropping || a.foe == null || !a.foe.isAlive()) return;
        if (a.next > 0) {
            a.queued = 1;
            ctx.openFollowUp(0, 30);
            return;
        }
        LivingEntity w = ctx.caster;
        a.stage++;
        a.next = SWING;
        a.hang = Math.max(a.hang, 32);
        a.dir = Karada.toward(w, a.foe, a.dir);
        Karada.face(w, a.dir);
        Vec3 want = a.foe.position().subtract(a.dir.scale(1.5 + a.foe.getBbWidth() * 0.4)).add(0, -0.35, 0).subtract(w.position());
        HitStop.set(w, want.scale(1.0 / 4.2));
        NkAnim.play(w, AIR[a.stage - 1], 6F / SWING);
        ctx.fxOn("air_swing").dir(a.dir).params(a.stage).send();
        if (a.stage < 3) ctx.openFollowUp(1, 34);
    }

    /** 空中の一打、またはかかと落としが当たる時 */
    private void land(JutsuContext ctx, Air a) {
        LivingEntity w = ctx.caster, f = a.foe;
        if (a.dropping) {
            boolean near = f.isAlive() && f.distanceToSqr(w) < 4.2 * 4.2;
            Vec3 at = near ? Targets.center(f) : w.position().add(a.dir.scale(0.8));
            if (near) {
                Hit.of(ctx).share(0.34F).from(w.position()).dir(a.dir).push(new Vec3(a.dir.x * 0.12, -2.0, a.dir.z * 0.12)).hitstop(5).hitstun(16).guardBreak(2).style(Hit.Style.HEAVY).plain().apply(f);
                HitStop.apply(ctx.level, 5, w);
                a.sink = 3;
                HitStop.set(w, new Vec3(0, 0.12, 0));
                fall(ctx, a, f);
            }
            var fx = ctx.fx("spike", at).entity(w).dir(a.dir).params(near ? 1 : 0);
            if (near) fx.target(f);
            fx.send();
            ctx.soundAt(at, "taijutsu.shouryuu.heel", 1F, 1F);
            if (ctx.player() != null) CameraCue.kick(ctx.player(), 4F, 0, -1F);
            return;
        }
        if (f.isAlive() && f.distanceToSqr(w) < 4.4 * 4.4) {
            boolean knee = a.stage >= 3;
            int stop = knee ? 3 : 2;
            Vec3 at = Targets.center(f).add(0, 0.2, 0);
            boolean hit = Hit.of(ctx).share(knee ? 0.16F : 0.12F).from(w.position()).dir(a.dir).knockback(knee ? 0.04 : 0.12).launch(knee ? 0.26 : 0.10).hitstop(stop).hitstun(24).style(knee ? Hit.Style.HEAVY : Hit.Style.LIGHT).plain().apply(f).landed();
            ctx.fx("air_hit", at).entity(w).target(f).dir(a.dir).params(a.stage).send();
            if (hit) {
                ctx.soundAt(at, a.stage == 1 ? "taijutsu.renga.fist" : "taijutsu.renga.kick", 1F, 0.92F + 0.09F * a.stage);
                HitStop.apply(ctx.level, stop, w);
                if (ctx.player() != null) CameraCue.kick(ctx.player(), knee ? -2.4F : 0.6F, a.stage == 1 ? -0.8F : a.stage == 2 ? 1.2F : 0, a.stage == 2 ? -1F : 0.5F);
                HitStop.set(w, new Vec3(a.dir.x * 0.08, 0.08, a.dir.z * 0.08));
            }
        }
        if (a.stage >= 3) {
            // 三打目からはそのまま脚を天へ振り上げる
            a.dropping = true;
            a.next = 6;
            lift(a, w, true);
            Vec3 up = f.position().subtract(a.dir.scale(0.8)).add(0, 1.5, 0).subtract(w.position());
            HitStop.set(w, new Vec3(up.x * 0.22, Mth.clamp(up.y * 0.27, 0.10, 0.6), up.z * 0.22));
            ctx.anim("tai_drop");
            ctx.fxOn("heel_swing").dir(a.dir).send();
        } else if (a.queued > 0) {
            a.queued = 0;
            ctx.later(2, () -> chase(ctx, a));
        }
    }

    /** 叩き落とした相手が地に着く所を割る */
    private void fall(JutsuContext ctx, Air a, LivingEntity f) {
        lift(a, ctx.caster, false);
        boolean[] done = {false};
        ctx.every(40, i -> {
            if (done[0] || f.isRemoved() || Karada.still(f)) return;
            f.fallDistance = 0;
            if (!f.onGround() && !f.isInWater()) return;
            done[0] = true;
            crash(ctx, f.position(), f, 1F);
            NkEffects.apply(f, NkEffects.STAGGER, 28, ctx.caster);
        });
    }

    private void heel(JutsuContext ctx, Vec3 at, Air a) {
        NkAnim.stop(ctx.caster, "tai_drop");
        ctx.anim("tai_drop_land");
        if (a.foe == null || a.foe.distanceToSqr(at) > 6 || !a.foe.onGround()) crash(ctx, at, a.foe, 0.8F);
    }

    private void crash(JutsuContext ctx, Vec3 at, LivingEntity center, float s) {
        Vec3 g = ctx.groundOr(at.add(0, 0.4, 0), 0.5, 1.5);
        ctx.fx("crash", g).dir(Karada.toward(ctx.caster, center, ctx.forward())).scale(s).send();
        ctx.soundAt(g, "taijutsu.shouryuu.crash", 1.1F, 1F);
        for (LivingEntity t : ctx.enemies(g, 3)) {
            if (t != center) Hit.of(ctx).share(0.16F).from(g).knockback(0.6).launch(0.32).hitstop(2).silent().apply(t);
        }
        Terrain.by(ctx).noRim().debris(12, 0.36F).lasting(400).crater(g, 1.7 * s, 1.0);
    }
}
