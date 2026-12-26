package dev.kiso.ninkai.jutsu.pack.hyoton;

import dev.kiso.ninkai.anim.NkAnim;
import dev.kiso.ninkai.combat.Hit;
import dev.kiso.ninkai.combat.Targets;
import dev.kiso.ninkai.combat.effect.NkEffects;
import dev.kiso.ninkai.combat.entity.JutsuProjectile;
import dev.kiso.ninkai.combat.entity.JutsuZone;
import dev.kiso.ninkai.combat.terrain.Terrain;
import dev.kiso.ninkai.jutsu.CastManager;
import dev.kiso.ninkai.jutsu.Jutsu;
import dev.kiso.ninkai.jutsu.JutsuContext;
import dev.kiso.ninkai.jutsu.JutsuMode;
import dev.kiso.ninkai.ninja.NinjaLogic;
import dev.kiso.ninkai.util.NkId;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import javax.annotation.Nullable;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

/**
 * 氷遁・氷刃刀: 手の中に霜が集まり、透きとおった太刀が鍔元から伸びる術装。
 * 霜月=斬った軌跡がそのまま凍って宙に残る三連斬り。三の太刀は三日月になって飛ぶ。
 * 氷渡り=足元を凍らせながら滑り抜ける居合。刃を返した時、抜けた相手に遅れて氷の花が咲く。
 * 霧氷=地に突き立て、まわりに霜の林を生やして凍らせる。
 */
public final class Hyoujintou extends Jutsu {
    /** 刀がすることの番号。見た目はこの番号と始まった時刻だけを受け取る */
    public static final int HOLD = 0, KIRI = 1, WATARI = 2, MUHYOU = 3;
    public static final int DRAWN = 9, CUT_AT = 5, STAB_AT = 8;
    /** 滑り出し・滑る長さ・刃を返す時 */
    public static final int GLIDE_FROM = 2, GLIDE = 8, KAESHI = 17;

    public Hyoujintou(Properties p) {
        super(p);
    }

    private static final class Ken {
        @Nullable JutsuZone blade;
        int serial, action, ready = DRAWN, now, stage, last = -99;
        @Nullable Runnable next;

        void show(int what) {
            action = what;
            serial = (serial + 1) % 1000;
            if (blade != null) blade.setParam(serial * 10 + what);
        }
    }

    @Override
    public void execute(JutsuContext ctx) {
        Ken k = ctx.data(Ken.class, Ken::new);
        ctx.sound("hyoton.hyoujintou.nuku", 1.2F, 1F);
        ctx.later(2, () -> k.blade = JutsuZone.make(ctx, "hyoton/hyoujintou/katana").cylinder(1, 2).life(1_000_000).fade(12).attach(ctx.caster).place());
        ctx.later(14, () -> {
            if (k.action == HOLD) ctx.anim("sword_kamae");
        });
    }

    @Override
    public JutsuMode mode() {
        return new Mode();
    }

    private static final class Mode extends JutsuMode {
        @Override
        public ResourceLocation id() {
            return NkId.of("hyoujintou");
        }

        @Override
        public List<Slot> slots() {
            return List.of(slot(1), slot(2), slot(3));
        }

        private static Slot slot(int n) {
            return new Slot("mode.ninkai.hyoujintou.slot" + n, NkId.of("textures/jutsu/mode/hyoujintou_" + n + ".png"));
        }

        @Nullable
        private static Ken of(ServerPlayer p) {
            JutsuContext ctx = CastManager.modeContext(p);
            return ctx == null ? null : ctx.data(Ken.class);
        }

        @Override
        public void tick(ServerPlayer p, int slot, int ticks) {
            JutsuContext ctx = CastManager.modeContext(p);
            Ken k = of(p);
            if (ctx == null || k == null) return;
            k.now = ticks;
            if (k.next != null && ticks >= k.ready) {
                Runnable go = k.next;
                k.next = null;
                go.run();
            }
        }

        @Override
        public void primary(ServerPlayer p, int slot, boolean pressed) {
            JutsuContext ctx = CastManager.modeContext(p);
            Ken k = of(p);
            if (!pressed || ctx == null || k == null) return;
            Runnable go = () -> {
                if (k.blade == null) return;
                switch (slot) {
                    case 0 -> { if (pay(ctx, 2)) shimotsuki(ctx, k); }
                    case 1 -> { if (pay(ctx, 6)) watari(ctx, k); }
                    default -> { if (pay(ctx, 9)) muhyou(ctx, k); }
                }
            };
            if (k.now >= k.ready) go.run();
            else if (k.ready - k.now < 8) k.next = go;
        }

        @Override
        public void exit(ServerPlayer p) {
            JutsuContext ctx = CastManager.modeContext(p);
            Ken k = of(p);
            NkAnim.stop(p, "sword_kamae");
            if (k == null || ctx == null) return;
            k.next = null;
            if (k.blade == null) return;
            k.show(HOLD);
            k.blade.finish();
            ctx.sound("hyoton.hyoujintou.chiru", 1F, 1F);
        }
    }

    private static boolean pay(JutsuContext ctx, float chakra) {
        if (!(ctx.caster instanceof ServerPlayer p) || NinjaLogic.spendChakra(p, chakra)) return true;
        ctx.sound("hyoton.hyoujintou.kachi", 0.6F, 0.7F);
        return false;
    }

    /** 霜月: 袈裟・逆袈裟・真っ向。三の太刀の軌跡は三日月になって飛ぶ */
    private static void shimotsuki(JutsuContext ctx, Ken k) {
        k.stage = k.now - k.last > 24 ? 0 : (k.stage + 1) % 3;
        k.last = k.now;
        int s = k.stage, at = s == 2 ? STAB_AT : CUT_AT;
        k.ready = k.now + (s == 2 ? 20 : 9);
        k.show(KIRI);
        ctx.anim(s == 0 ? "sword_1" : s == 1 ? "sword_2" : "sword_4");
        ctx.later(at - 2, () -> {
            ctx.sound("hyoton.hyoujintou.kiri", 1.1F, s == 2 ? 0.84F : 1F + 0.06F * s);
            Vec3 f = ctx.forward();
            if (ctx.caster.onGround()) {
                ctx.caster.setDeltaMovement(ctx.caster.getDeltaMovement().add(f.scale(0.34)));
                ctx.caster.hurtMarked = true;
            }
        });
        ctx.later(at - 1, () -> {
            Vec3 dir = ctx.look(), from = ctx.eye().subtract(0, 0.42, 0);
            if (s < 2) ctx.fxOn("kiri").pos(from).dir(dir).params(s).send();
            for (LivingEntity t : ctx.enemiesInCone(from.subtract(dir.scale(0.6)), dir, s == 2 ? 4.2 : 4.0, 62)) {
                Hit.of(ctx).share(s == 2 ? 0.55F : 0.40F).slash().from(from).dir(dir).knockback(s == 2 ? 0.4 : 0.12).chill(1).hitstop(s == 2 ? 3 : 2).apply(t);
                ctx.soundAt(Targets.center(t), "hyoton.hit", 0.9F, 1F);
            }
            if (s == 2) JutsuProjectile.make(ctx, "hyoton/hyoujintou/tsuki").from(from.add(dir.scale(1.2))).direction(dir).speed(1.15F).radius(0.9F).pierce(8).life(12).fade(16)
                .onHitEntity((p, t) -> Hit.of(ctx).via(p).share(0.55F).slash().dir(dir).knockback(0.3).chill(2).apply(t)).shoot();
        });
    }

    /** 氷渡り: 滑り抜けながら斬り、背を向けたまま刃を返す。氷の花はその時に咲く */
    private static void watari(JutsuContext ctx, Ken k) {
        k.ready = k.now + 24;
        k.show(WATARI);
        Vec3 f = ctx.forward();
        LivingEntity me = ctx.caster;
        Vec3 start = me.position();
        Set<LivingEntity> cut = new LinkedHashSet<>();
        ctx.anim("sword_iai");
        ctx.sound("hyoton.hyoujintou.suberu", 1.2F, 1F);
        ctx.fxOn("watari").pos(ctx.groundOr(start.add(0, 0.3, 0), 1, 4)).dir(f).send();
        ctx.later(GLIDE_FROM, () -> ctx.every(GLIDE, i -> {
            Vec3 d = me.getDeltaMovement();
            double v = 1.25 * (1 - 0.55 * i / GLIDE);
            me.setDeltaMovement(f.x * v, Math.min(d.y, 0.05), f.z * v);
            me.hurtMarked = true;
            me.resetFallDistance();
            Terrain.by(ctx).lasting(120).debris(0, 0).surface(ctx.groundOr(me.position().add(f).add(0, 0.4, 0), 1, 3), 1.6, (s, r) -> Blocks.PACKED_ICE.defaultBlockState());
            for (LivingEntity t : ctx.enemies(me.position().add(0, 0.9, 0), 2.1)) if (cut.add(t)) {
                Hit.of(ctx).share(0.30F).slash().dir(f).knockback(0).chill(1).silent().apply(t);
                ctx.soundAt(Targets.center(t), "hyoton.hyoujintou.kiri", 0.8F, 1.25F);
            }
        }));
        ctx.later(KAESHI, () -> {
            ctx.sound("hyoton.hyoujintou.kachi", 1.2F, 1F);
            ctx.fxOn("kaeshi").pos(start).target(me.position()).dir(f).send();
            for (LivingEntity t : cut) {
                if (!t.isAlive() || t.level() != ctx.level) continue;
                ctx.fxOn(t, "saku").pos(t.position()).dir(f).range(64).send();
                ctx.soundAt(Targets.center(t), "hyoton.shatter", 1.3F, 1.05F);
                Hit.of(ctx).share(0.80F).slash().dir(f).knockback(0.1).effect(NkEffects.FROZEN, 30).heavy().apply(t);
            }
        });
    }

    /** 霧氷: 突き立てた刃から地の下を冷気が走り、霜の林が立つ */
    private static void muhyou(JutsuContext ctx, Ken k) {
        k.ready = k.now + 30;
        k.show(MUHYOU);
        ctx.anim("sword_4");
        ctx.later(STAB_AT - 3, () -> ctx.sound("hyoton.hyoujintou.kiri", 1.1F, 0.78F));
        ctx.later(STAB_AT, () -> {
            Vec3 f = ctx.forward(), at = ctx.groundOr(ctx.caster.position().add(f.scale(1.7)).add(0, 0.5, 0), 1.5, 4);
            ctx.fxOn("muhyou").pos(at).dir(f).send();
            ctx.soundAt(at, "hyoton.hyoujintou.muhyou", 1.8F, 1F);
            Terrain.by(ctx).spreadSpeed(0.8).lasting(140).debris(5, 0.2F).surface(at, 4.6, (s, r) -> r.nextInt(5) == 0 ? null : (r.nextInt(3) == 0 ? Blocks.PACKED_ICE : Blocks.SNOW_BLOCK).defaultBlockState());
            ctx.every(3, 2, i -> {
                for (LivingEntity t : ctx.enemies(at.add(0, 0.6, 0), 2.2 + 1.5 * i)) Hit.of(ctx).share(0.62F).from(at).knockback(0.1).launch(0.12).effect(NkEffects.FROZEN, 40).every("muhyou", 20).apply(t);
            });
        });
    }
}
