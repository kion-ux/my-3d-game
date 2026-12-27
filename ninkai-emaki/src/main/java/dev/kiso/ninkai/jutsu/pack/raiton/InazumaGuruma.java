package dev.kiso.ninkai.jutsu.pack.raiton;

import dev.kiso.ninkai.Ninkai;
import dev.kiso.ninkai.anim.NkAnim;
import dev.kiso.ninkai.combat.Hit;
import dev.kiso.ninkai.combat.Targets;
import dev.kiso.ninkai.combat.effect.NkEffects;
import dev.kiso.ninkai.combat.entity.JutsuProjectile;
import dev.kiso.ninkai.combat.entity.JutsuZone;
import dev.kiso.ninkai.jutsu.Jutsu;
import dev.kiso.ninkai.jutsu.JutsuContext;
import dev.kiso.ninkai.mobility.Mobility;
import java.util.List;
import javax.annotation.Nullable;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/**
 * 雷遁・稲妻車: 跳んで前へ回り、体を丸めて雷の車輪になる。向いた方へ曲がりながら走り、壁に当たれば垂直に駆け上がる。
 * 敵に乗り上げると歯が連続で削り、その反動で高く跳ね上がって踵を落とす。誰にも当たらなくても、最後は踵で締める。
 */
public final class InazumaGuruma extends Jutsu {
    /** 踏み切り / 車輪になる / 走る長さ / 乗り上げて削る長さ / 跳ねてから落ち始めるまで / 踵が着くまで */
    public static final int TOBU = 2, MARU = 6, HASHIRU = 26, NORU = 9, OCHIRU = 9, KAKATO = 13;
    /** 宙に居る間、余分に回っていられる長さ */
    private static final int ROGUE = 22;
    /** fxParam: 走る / 削る / 弾け飛ぶ */
    public static final int RUN = 0, KEZURU = 1, HAJIKE = 2;
    private static final ResourceLocation STEP = ResourceLocation.fromNamespaceAndPath(Ninkai.MOD_ID, "inazuma_guruma");

    public InazumaGuruma(Properties p) {
        super(p);
    }

    private static final class Wa {
        Vec3 dir, last;
        @Nullable JutsuZone e;
        @Nullable LivingEntity foe;
        int t, noru, nobori;
        double ochi;
        boolean done;

        Wa(Vec3 dir, Vec3 last) {
            this.dir = dir;
            this.last = last;
        }
    }

    @Override
    public void execute(JutsuContext ctx) {
        LivingEntity me = ctx.caster;
        Wa w = new Wa(ctx.forward(), me.position());
        AttributeInstance step = me.getAttribute(Attributes.STEP_HEIGHT);
        if (step != null) {
            step.addOrUpdateTransientModifier(new AttributeModifier(STEP, 0.65, AttributeModifier.Operation.ADD_VALUE));
            ctx.detached(MARU + HASHIRU + ROGUE + NORU + 4, 1, 1, i -> step.removeModifier(STEP));
        }
        ctx.sound("raiton.inazuma_guruma.tobu", 1.1F, 1F);
        ctx.later(TOBU, () -> Mobility.launch(me, w.dir.scale(0.42).add(0, 0.46, 0), 60));
        ctx.later(MARU, () -> {
            w.dir = ctx.forward();
            w.last = me.position();
            w.e = JutsuZone.make(ctx, "raiton/inazuma_guruma/wa").cylinder(1.2F, 2).attach(me).filter(t -> false).life(HASHIRU + ROGUE + NORU + 10).fade(2).onEnd(z -> NkAnim.stop(me, "jutsu_inazuma_guruma_mawaru")).place();
            ctx.anim("jutsu_inazuma_guruma_mawaru");
            ctx.every(HASHIRU + ROGUE + NORU + 2, i -> susumu(ctx, w));
        });
    }

    private static void susumu(JutsuContext ctx, Wa w) {
        if (w.done || w.e == null) return;
        LivingEntity me = ctx.caster;
        Vec3 now = me.position(), mid = new Vec3(0, me.getBbHeight() * 0.5, 0);
        if (w.foe != null) {
            kezuru(ctx, w);
            return;
        }
        // 時間が来ても、崖や屋根から飛び出している間は、地面が近づくまで回り続ける
        if (w.t++ >= HASHIRU && (w.t > HASHIRU + ROGUE || chikai(ctx, now))) {
            haneru(ctx, w);
            return;
        }
        // 向いた方へ、車輪らしく大回りに曲がる
        w.dir = JutsuProjectile.turn(w.dir, ctx.forward(), 8).multiply(1, 0, 1).normalize();
        double speed = Math.min(1.15, 0.62 + 0.09 * w.t);
        Vec3 c = now.add(mid), v;
        BlockHitResult kabe = ctx.level.clip(new ClipContext(now.add(0, 1.15, 0), now.add(0, 1.15, 0).add(w.dir.scale(1.35)), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, me));
        if (kabe.getType() == HitResult.Type.BLOCK && kabe.getDirection().getAxis() != Direction.Axis.Y && w.nobori < 16) {
            // 壁を噛んで、垂直に駆け上がる
            w.nobori++;
            w.ochi = 0;
            v = w.dir.scale(0.10).add(0, 0.85, 0);
        } else if (w.nobori > 0 && w.ochi == 0) {
            w.ochi = -0.42;     // 登りきった勢いで、縁を跳び越える
            w.nobori = 0;
            v = w.dir.scale(speed).add(0, 0.42, 0);
        } else {
            w.ochi = me.onGround() ? 0.24 : Math.min(1.1, w.ochi + 0.10);
            v = w.dir.scale(speed).add(0, -w.ochi, 0);
        }
        Mobility.rush(me, v, 3, 0.4F);
        List<LivingEntity> hit = Targets.capsule(me, ctx.level, w.last.add(mid), c.add(w.dir.scale(0.9)), 1.05);
        w.last = now;
        for (LivingEntity t : hit) {
            if (!ctx.isEnemy(t)) continue;
            w.foe = t;
            w.noru = 0;
            w.e.setParam(KEZURU);
            kezuru(ctx, w);
            return;
        }
    }

    private static boolean chikai(JutsuContext ctx, Vec3 p) {
        return ctx.level.clip(new ClipContext(p.add(0, 0.3, 0), p.add(0, -2.6, 0), ClipContext.Block.COLLIDER, ClipContext.Fluid.ANY, ctx.caster)).getType() == HitResult.Type.BLOCK;
    }

    /** 乗り上げて、歯で削る。車輪は相手の胸の高さで空転する */
    private static void kezuru(JutsuContext ctx, Wa w) {
        LivingEntity me = ctx.caster, t = w.foe;
        int n = w.noru++;
        if (n >= NORU || t == null || !t.isAlive() || t.level() != ctx.level || t.distanceTo(me) > 5) {
            haneru(ctx, w);
            return;
        }
        Vec3 want = t.position().subtract(w.dir.scale(t.getBbWidth() * 0.5 + 0.75)).add(0, Math.min(1.6, t.getBbHeight() * 0.42), 0);
        if (n < 2) Mobility.rush(me, want.subtract(me.position()).scale(n == 0 ? 0.5 : 1), 2, 0);
        else if (n == 2) Mobility.rush(me, Vec3.ZERO, NORU, 0);
        if (n % 2 != 0) return;
        Vec3 at = t.position().add(w.dir.scale(-t.getBbWidth() * 0.5)).add(0, t.getBbHeight() * 0.6, 0);
        ctx.fx("kezuru", at).dir(w.dir).params(n).send();
        ctx.soundAt(at, "raiton.inazuma_guruma.kezuru", 1.1F, 0.92F + 0.035F * n);
        Hit.of(ctx).share(0.085F).from(me.position()).knockback(0.02).hitstun(5).hitstop(1).effect(NkEffects.PARALYSIS, 10).silent().apply(t);
        for (LivingEntity o : ctx.enemies(me.position().add(0, 1, 0), 1.7)) if (o != t) Hit.of(ctx).share(0.085F).from(me.position()).knockback(0.35).silent().apply(o);
    }

    /** 車輪が弾けて、その反動で高く跳ね上がる → 踵を落とす */
    private static void haneru(JutsuContext ctx, Wa w) {
        w.done = true;
        LivingEntity me = ctx.caster, t = w.foe != null && w.foe.isAlive() && w.foe.distanceTo(me) < 6 ? w.foe : null;
        if (w.e != null) {
            w.e.setParam(HAJIKE);
            w.e.setLife(w.e.age() + 8);
        }
        NkAnim.stop(me, "jutsu_inazuma_guruma_mawaru");
        ctx.anim("jutsu_inazuma_guruma_kakato");
        ctx.sound("raiton.inazuma_guruma.haneru", 1.2F, 1F);
        Mobility.launch(me, w.dir.scale(t == null ? 0.22 : 0.05).add(0, 0.86, 0), 80);
        ctx.fxOn("kakato").pos(me.position()).dir(w.dir).send();
        ctx.later(OCHIRU, () -> {
            Vec3 want = t != null && t.isAlive() ? t.position().subtract(w.dir.scale(t.getBbWidth() * 0.5 + 0.7)) : me.position().add(w.dir.scale(1.6));
            want = ctx.groundOr(want.add(0, 1, 0), 1, 10);
            Mobility.rush(me, want.subtract(me.position()).scale(1.0 / (KAKATO - OCHIRU)), KAKATO - OCHIRU, 0);
        });
        ctx.later(KAKATO, () -> {
            Mobility.root(me, 7);
            Vec3 at = ctx.groundOr(me.position().add(w.dir.scale(0.8)).add(0, 0.6, 0), 1, 5);
            ctx.fx("otosu", at).dir(w.dir).send();
            ctx.sound("raiton.inazuma_guruma.kakato", 1.5F, 1F);
            for (LivingEntity o : ctx.enemies(at.add(0, 0.6, 0), 2.7)) Hit.of(ctx).share(o == t ? 0.46F : 0.36F).from(me.position()).knockback(0.5).launch(0.34).hitstop(3).effect(NkEffects.PARALYSIS, 26).apply(o);
        });
    }
}
