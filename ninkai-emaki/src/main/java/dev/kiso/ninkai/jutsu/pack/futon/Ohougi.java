package dev.kiso.ninkai.jutsu.pack.futon;

import dev.kiso.ninkai.anim.NkAnim;
import dev.kiso.ninkai.combat.Boss;
import dev.kiso.ninkai.combat.Guard;
import dev.kiso.ninkai.combat.Hit;
import dev.kiso.ninkai.combat.Targets;
import dev.kiso.ninkai.combat.entity.JutsuEntity;
import dev.kiso.ninkai.combat.entity.JutsuProjectile;
import dev.kiso.ninkai.combat.entity.JutsuZone;
import dev.kiso.ninkai.fx.CutGuard;
import dev.kiso.ninkai.fx.Fx;
import dev.kiso.ninkai.combat.terrain.Terrain;
import dev.kiso.ninkai.jutsu.CastManager;
import dev.kiso.ninkai.jutsu.Jutsu;
import dev.kiso.ninkai.jutsu.JutsuContext;
import dev.kiso.ninkai.jutsu.JutsuMode;
import dev.kiso.ninkai.mobility.Mobility;
import dev.kiso.ninkai.ninja.NinjaLogic;
import dev.kiso.ninkai.util.NkId;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import javax.annotation.Nullable;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;

/**
 * 風遁・大扇 三日月紋: 巻物から身の丈を超える大扇を口寄せし、肩に担ぐ術装。
 * 薙風=前を扇形に薙ぎ払う風、裂嵐=横倒しに掘り進む竜巻、颪=跳んで扇を開き切り、空から風を叩き落とす。
 * 右クリックで開いた扇を盾にし、飛び道具を煽り返す。F で足元を煽って舞い上がる。
 */
public final class Ohougi extends Jutsu {
    /** 扇がすることの番号。見た目(OugiFan)はこの番号と始まった時刻だけを受け取る */
    public static final int HOLD = 0, NAGI_R = 1, NAGI_L = 2, REN = 3, OROSHI = 4, TATE = 5, AORI = 6;
    /** 構えられるようになるまで。巻物を開いて印を打ち、煙の中から扇が現れる */
    public static final int DRAWN = 14;
    /** 各技の、振り始めから風が出るまで */
    public static final int NAGI_AT = 4, REN_AT = 8, OROSHI_AT = 18, TELEGRAPH = 14;
    public static final float NAGI_WIDE = 38, NAGI_REACH = 14, NAGI_SPEED = 1.35F;
    public static final float OROSHI_R = 4.2F;
    /** 颪のあと、扇の形のまま地を走る風。要は的の手前 RUN_BACK、毎tick RUN_SPEED で RUN_REACH まで */
    public static final float RUN_BACK = 3, RUN_FROM = 4, RUN_SPEED = 1.5F, RUN_REACH = 14.5F, RUN_WIDE = 48;

    private static final List<JutsuZone> FANS = new ArrayList<>();

    public Ohougi(Properties p) {
        super(p);
        NeoForge.EVENT_BUS.addListener(LivingIncomingDamageEvent.class, Ohougi::parry);
    }

    private static final class Ougi {
        @Nullable JutsuZone fan;
        int slot, serial, action, ready = DRAWN, tate = -1, rose = -100, now;
        boolean flip, held;
        /** 振り切る前に押された次の一手 */
        @Nullable Runnable next;

        void show(int what) {
            action = what;
            serial = (serial + 1) % 1000;
            tell();
        }

        void tell() {
            if (fan != null) fan.setParam(serial * 100 + slot * 10 + action);
        }
    }

    // ------------------------------------------------------------ 構える・仕舞う

    @Override
    public void execute(JutsuContext ctx) {
        Ougi o = ctx.data(Ougi.class, Ougi::new);
        CutGuard.offer(ctx, 34);
        ctx.fxOn("scroll").pos(ctx.caster.position()).dir(ctx.forward()).send();
        ctx.sound("futon.ohougi.scroll", 1F, 1F);
        ctx.later(9, () -> {
            FANS.removeIf(JutsuEntity::isRemoved);
            o.fan = JutsuZone.make(ctx, "futon/ohougi/fan").cylinder(1, 2).life(1_000_000).fade(14).attach(ctx.caster).place();
            o.tell();
            FANS.add(o.fan);
            ctx.sound("futon.ohougi.appear", 1.2F, 1F);
        });
        ctx.later(DRAWN, () -> ctx.sound("futon.ohougi.open", 1.1F, 1F));
        ctx.later(17, () -> { if (o.action == HOLD) ctx.anim("ougi_hold"); });
    }

    @Override
    public JutsuMode mode() { return new Mode(); }

    private static final class Mode extends JutsuMode {
        @Override public ResourceLocation id() { return NkId.of("ohougi"); }

        @Override public List<Slot> slots() { return List.of(slot(1), slot(2), slot(3)); }

        private static Slot slot(int n) {
            return new Slot("mode.ninkai.ohougi.slot" + n, NkId.of("textures/jutsu/mode/ohougi_" + n + ".png"));
        }

        @Nullable
        private static Ougi of(ServerPlayer p) {
            JutsuContext ctx = CastManager.modeContext(p);
            return ctx == null ? null : ctx.data(Ougi.class);
        }

        @Override
        public void tick(ServerPlayer p, int slot, int ticks) {
            JutsuContext ctx = CastManager.modeContext(p);
            Ougi o = of(p);
            if (ctx == null || o == null) return;
            o.now = ticks;
            if (o.fan != null && o.fan.isRemoved()) o.fan = null;
            if (o.tate >= 0) shield(ctx, o);
            if (o.next != null && ticks >= o.ready) {
                Runnable go = o.next;
                o.next = null;
                go.run();
            } else if (o.held && ticks > o.ready + 1 && o.tate < 0) press(ctx, o, slot);
        }

        @Override
        public void slotChanged(ServerPlayer p, int from, int to) {
            JutsuContext ctx = CastManager.modeContext(p);
            Ougi o = of(p);
            if (ctx == null || o == null) return;
            o.slot = to;
            o.tell();
            if (o.fan != null) ctx.sound("futon.ohougi.snap", 0.9F, 0.92F + 0.09F * to);
        }

        @Override
        public void primary(ServerPlayer p, int slot, boolean pressed) {
            JutsuContext ctx = CastManager.modeContext(p);
            Ougi o = of(p);
            if (ctx == null || o == null) return;
            o.held = pressed && slot == 0;
            if (pressed && o.tate < 0) press(ctx, o, slot);
        }

        private static void press(JutsuContext ctx, Ougi o, int slot) {
            Runnable go = () -> {
                if (o.fan == null || o.tate >= 0) return;
                switch (slot) {
                    case 0 -> { if (pay(ctx, 3)) nagi(ctx, o); }
                    case 1 -> { if (pay(ctx, 9)) ren(ctx, o); }
                    default -> { if (pay(ctx, 16)) oroshi(ctx, o); }
                }
            };
            if (o.now >= o.ready) go.run();
            else if (o.ready - o.now < 8) o.next = go;
        }

        @Override
        public void secondary(ServerPlayer p, int slot, boolean pressed) {
            JutsuContext ctx = CastManager.modeContext(p);
            Ougi o = of(p);
            if (ctx == null || o == null || o.fan == null) return;
            if (pressed && o.tate < 0 && o.now >= o.ready) {
                o.tate = o.now;
                o.next = null;
                o.show(TATE);
                ctx.anim("ougi_tate");
                ctx.sound("futon.ohougi.snap", 1.1F, 0.86F);
            } else if (!pressed && o.tate >= 0) lower(ctx, o);
        }

        private static void lower(JutsuContext ctx, Ougi o) {
            o.tate = -1;
            o.ready = o.now + 3;
            NkAnim.stop(ctx.caster, "ougi_tate");
            o.show(HOLD);
        }

        /** 盾: 正面から来る矢や術を煽り返す */
        private static void shield(JutsuContext ctx, Ougi o) {
            if (o.now - o.tate < 2) return;
            if ((o.now - o.tate) % 10 == 0 && !pay(ctx, 1)) {
                lower(ctx, o);
                return;
            }
            Vec3 eye = ctx.eye(), look = ctx.look();
            for (Entity e : ctx.level.getEntities(ctx.caster, ctx.caster.getBoundingBox().inflate(3.4), e -> e instanceof Projectile || e instanceof JutsuProjectile)) {
                Vec3 v = e.getDeltaMovement(), to = e.position().subtract(eye);
                if (v.lengthSqr() < 0.02 || v.dot(look) > 0 || to.normalize().dot(look) < 0.35) continue;
                if (e instanceof JutsuProjectile j ? j.owner() == ctx.caster || j.owner() == null || !ctx.isEnemy(j.owner()) || j.radius() > 1.2F : ((Projectile) e).getOwner() == ctx.caster) continue;
                Guard.reflect(e, ctx.caster);
                pay(ctx, 1);
                gust(ctx, e.position(), look, 1F);
            }
        }

        /** F: 足元を煽って舞い上がる。周りの敵は吹き倒される */
        @Override
        public void special(ServerPlayer p, int slot, boolean pressed) {
            JutsuContext ctx = CastManager.modeContext(p);
            Ougi o = of(p);
            if (!pressed || ctx == null || o == null || o.fan == null || o.now < o.ready || o.now - o.rose < 30 || !pay(ctx, 6)) return;
            if (o.tate >= 0) lower(ctx, o);
            o.rose = o.now;
            o.ready = o.now + 12;
            o.show(AORI);
            ctx.anim("ougi_nagi_l");
            ctx.sound("futon.ohougi.swing", 1.1F, 0.86F);
            ctx.later(3, () -> {
                Vec3 at = ctx.groundOr(ctx.caster.position(), 1, 4), f = ctx.forward();
                Mobility.launch(ctx.caster, new Vec3(f.x * 0.55, 1.12, f.z * 0.55), 60);
                Mobility.noFall(ctx.caster, 70);
                ctx.fxOn("aori").pos(at).dir(f).send();
                ctx.sound("futon.ohougi.aori", 1.3F, 1F);
                for (LivingEntity t : ctx.enemies(at, 4)) Hit.of(ctx).share(0.25F).from(at).knockback(1.1).launch(0.4).apply(t);
                Terrain.by(ctx).clearPlants(at, 2.4);
            });
        }

        @Override
        public void exit(ServerPlayer p) {
            JutsuContext ctx = CastManager.modeContext(p);
            Ougi o = of(p);
            for (String a : new String[] {"ougi_hold", "ougi_tate"}) NkAnim.stop(p, a);
            if (o == null || ctx == null) return;
            o.next = null;
            if (o.fan == null) return;
            o.tate = -1;
            o.show(HOLD);
            o.fan.finish();
            ctx.sound("futon.ohougi.fold", 1F, 1F);
        }
    }

    private static boolean pay(JutsuContext ctx, float chakra) {
        if (!(ctx.caster instanceof ServerPlayer p)) return true;
        if (NinjaLogic.spendChakra(p, chakra)) return true;
        ctx.sound("futon.ohougi.snap", 0.7F, 0.7F);
        return false;
    }

    /** 盾の正面で受けた傷を減らす */
    private static void parry(LivingIncomingDamageEvent e) {
        LivingEntity v = e.getEntity();
        Vec3 from = e.getSource().getSourcePosition();
        if (FANS.isEmpty() || v.level().isClientSide || from == null) return;
        for (JutsuZone z : FANS) {
            if (z.isRemoved() || z.ending() || z.owner() != v || (int) z.fxParam() % 10 != TATE || z.ctx == null) continue;
            Vec3 to = from.subtract(v.getEyePosition()).multiply(1, 0, 1).normalize(), f = v.getLookAngle().multiply(1, 0, 1).normalize();
            if (to.dot(f) < 0.3) return;
            e.setAmount(e.getAmount() * 0.35F);
            gust(z.ctx, v.getEyePosition().add(f.scale(1.3)).add(0, -0.3, 0), f, 0.8F);
            return;
        }
    }

    private static void gust(JutsuContext ctx, Vec3 at, Vec3 dir, float size) {
        Fx.at(ctx.level, "futon/ohougi/guard", at).dir(dir).scale(size).send();
        ctx.soundAt(at, "futon.ohougi.guard", 1F, 1F);
    }

    // ------------------------------------------------------------ 三つの技

    /** 薙風: 左右へ交互に薙ぐ。風は折り目のついた扇形のまま、地を舐めて走る */
    private static void nagi(JutsuContext ctx, Ougi o) {
        o.flip = !o.flip;
        o.ready = o.now + 12;
        o.show(o.flip ? NAGI_R : NAGI_L);
        ctx.anim(o.flip ? "ougi_nagi_r" : "ougi_nagi_l");
        ctx.sound("futon.ohougi.swing", 1.1F, 1F);
        boolean right = o.flip;
        ctx.later(NAGI_AT, () -> {
            Vec3 dir = ctx.look(), from = ctx.eye().add(0, -0.55, 0).add(dir.scale(0.7));
            HitResult wall = ctx.level.clip(new ClipContext(from, from.add(dir.scale(NAGI_REACH)), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, ctx.caster));
            // 地面を擦るだけなら止まらない。壁なら、当たった所までで砕ける
            float reach = wall.getType() == HitResult.Type.MISS || wall instanceof net.minecraft.world.phys.BlockHitResult b && b.getDirection().getStepY() > 0 ? NAGI_REACH : (float) Math.max(2.5, wall.getLocation().distanceTo(from) + 0.6);
            ctx.fxOn("nagi").pos(from).dir(dir).params(right ? 1 : -1, reach).send();
            ctx.sound("futon.ohougi.nagi", 1.2F, 1F);
            Set<Integer> hit = new HashSet<>();
            Terrain.by(ctx).clearPlants(from.add(dir.scale(2.2)), 1.6);
            ctx.every(Math.round(reach / NAGI_SPEED) + 1, 1, i -> {
                double front = 1.4 + NAGI_SPEED * i;
                for (LivingEntity t : ctx.enemiesInCone(from, dir, Math.min(front, reach) + 0.4, NAGI_WIDE)) {
                    if (!hit.add(t.getId())) continue;
                    boolean near = front < 5;
                    Hit.of(ctx).share(near ? 0.44F : 0.34F).slash().from(from).dir(dir).knockback(near ? 0.9 : 0.6).launch(0.16).apply(t);
                    ctx.soundAt(Targets.center(t), "futon.ohougi.cut", 0.9F, 1F);
                }
            });
        });
    }

    /** 裂嵐: 扇で絡め取った風を捻じって突き放つ。横倒しの竜巻が掘り進み、巻き込んだ敵を刻みながら運ぶ */
    private static void ren(JutsuContext ctx, Ougi o) {
        o.ready = o.now + 26;
        o.show(REN);
        ctx.anim("ougi_ren");
        ctx.sound("futon.ohougi.whirl", 1.1F, 1F);
        ctx.later(REN_AT, () -> {
            Vec3 dir = ctx.look(), from = ctx.eye().add(0, -0.35, 0).add(dir.scale(1.6));
            ctx.fxOn("thrust").pos(from).dir(dir).send();
            ctx.sound("futon.ohougi.ren", 1.4F, 1F);
            JutsuProjectile.make(ctx, "futon/ohougi/ren").from(from).direction(dir).speed(0.62F).radius(0.5F).pierce(200).life(24).fade(12).filter(t -> false)
                .onTick(p -> drill(ctx, p))
                .onImpact(p -> burst(ctx, p)).burstOnExpire().shoot();
        });
    }

    private static void drill(JutsuContext ctx, JutsuProjectile p) {
        Vec3 v = p.getDeltaMovement(), d = v.normalize(), at = p.position(), tail = at.subtract(d.scale(Math.min(5.5, p.age() * 0.62)));
        for (LivingEntity t : Targets.capsule(ctx.caster, ctx.level, tail, at.add(d.scale(0.6)), 1.75)) {
            double keep = Boss.is(t) ? 0.15 : 1;
            Vec3 c = Targets.center(t), axis = at.subtract(d.scale(1.2)).subtract(c);
            // 芯へ吸い寄せ、竜巻と同じ速さで運ぶ
            t.setDeltaMovement(t.getDeltaMovement().scale(1 - 0.7 * keep).add(v.scale(0.75 * keep)).add(axis.scale(0.12 * keep)));
            t.hurtMarked = true;
            t.resetFallDistance();
            if (Hit.of(ctx).via(p).share(0.105F).slash().from(at).knockback(0).hitstop(0).every("ohougi.ren", 4).apply(t).landed()) ctx.soundAt(c, "futon.ohougi.cut", 0.7F, 1.12F);
        }
        if (p.age() % 3 == 1) {
            List<net.minecraft.core.BlockPos> light = new ArrayList<>();
            net.minecraft.core.BlockPos b = net.minecraft.core.BlockPos.containing(at);
            for (net.minecraft.core.BlockPos q : net.minecraft.core.BlockPos.betweenClosed(b.offset(-1, -1, -1), b.offset(1, 1, 1))) if (Terrain.isLight(ctx.level.getBlockState(q))) light.add(q.immutable());
            if (!light.isEmpty()) Terrain.sweepLight(ctx.level, ctx.caster, light, d.scale(0.8).add(0, 0.3, 0));
        }
    }

    private static void burst(JutsuContext ctx, JutsuProjectile p) {
        Vec3 at = p.position(), d = p.getDeltaMovement().lengthSqr() > 1.0e-4 ? p.getDeltaMovement().normalize() : ctx.look();
        ctx.fx("burst", at).dir(d).send();
        ctx.soundAt(at, "futon.ohougi.burst", 1.3F, 1F);
        for (LivingEntity t : ctx.enemies(at, 3.2)) Hit.of(ctx).share(0.36F).heavy().from(at.subtract(d)).dir(d).knockback(1.0).launch(0.5).apply(t);
        Terrain.by(ctx).debris(6, 0.3F).clearPlants(at, 2);
    }

    /** 颪: 跳んで扇を開き切り、振り下ろす。狙った地へ、空の高みから冷たい風の塊が落ちて地を抉る */
    private static void oroshi(JutsuContext ctx, Ougi o) {
        o.ready = o.now + 41;
        o.show(OROSHI);
        CutGuard.offer(ctx, 48);
        ctx.anim("ougi_oroshi");
        ctx.sound("futon.ohougi.leap", 1.1F, 1F);
        ctx.later(2, () -> {
            Mobility.launch(ctx.caster, new Vec3(0, 0.80, 0), 40);
            Mobility.noFall(ctx.caster, 60);
            ctx.fxOn("leap").pos(ctx.groundOr(ctx.caster.position(), 1, 3)).dir(ctx.forward()).send();
        });
        ctx.later(OROSHI_AT - TELEGRAPH, () -> {
            Vec3 aim = ctx.aimGround(16);
            Vec3 at = aim != null ? aim : ctx.groundOr(ctx.caster.position().add(ctx.forward().scale(6)), 3, 12);
            ctx.fx("oroshi", at).dir(ctx.forward()).scale(1).send();
            ctx.soundAt(at, "futon.ohougi.sky", 1.4F, 1F);
            Vec3 f = ctx.forward();
            ctx.later(TELEGRAPH, () -> fall(ctx, at, f));
        });
        ctx.later(OROSHI_AT - 2, () -> ctx.sound("futon.ohougi.swing", 1.3F, 0.8F));
    }

    private static void fall(JutsuContext ctx, Vec3 at, Vec3 f) {
        ctx.soundAt(at, "futon.ohougi.oroshi", 2F, 1F);
        Set<Integer> hit = new HashSet<>();
        for (LivingEntity t : Targets.cylinder(ctx.caster, ctx.level, at.subtract(0, 1.5, 0), OROSHI_R, 12)) {
            hit.add(t.getId());
            double d = Targets.horizontalDistance(t.getBoundingBox(), at);
            Hit.of(ctx).share((float) (1.05 - 0.09 * d)).heavy().from(at.add(0, 6, 0)).dir(new Vec3(0, -1, 0)).push(new Vec3(0, t.onGround() ? 0.05 : -1.5, 0)).knockback(0).stagger(20).hitstop(4).apply(t);
        }
        Terrain.by(ctx).debris(12, 0.42F).crater(at, 3.1, 1.7);
        Terrain.by(ctx).clearPlants(at, 6.5);
        // 叩きつけた扇の形のまま、風が地を滑って前へ走り抜ける
        Vec3 pivot = at.subtract(f.scale(RUN_BACK)).add(0, 0.8, 0);
        Set<Integer> swept = new HashSet<>();
        ctx.every(Math.round((RUN_REACH - RUN_FROM) / RUN_SPEED) + 1, 1, i -> {
            double front = RUN_FROM + RUN_SPEED * i;
            for (LivingEntity t : ctx.enemiesInCone(pivot, f, front + 0.4, RUN_WIDE)) {
                if (Math.abs(t.getY() - at.y) > 3 || !swept.add(t.getId())) continue;
                boolean fresh = hit.add(t.getId());
                Hit.of(ctx).share(fresh ? 0.34F : 0.12F).from(pivot).dir(f).knockback(1.25).launch(0.42).apply(t);
            }
            Terrain.by(ctx).clearPlants(pivot.add(f.scale(front - 1)), 2.2);
        });
    }
}
