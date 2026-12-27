package dev.kiso.ninkai.jutsu.pack.mokuton;

import dev.kiso.ninkai.anim.NkAnim;
import dev.kiso.ninkai.combat.Hit;
import dev.kiso.ninkai.combat.Targets;
import dev.kiso.ninkai.combat.entity.JutsuZone;
import dev.kiso.ninkai.combat.terrain.Terrain;
import dev.kiso.ninkai.jutsu.Jutsu;
import dev.kiso.ninkai.jutsu.JutsuContext;
import dev.kiso.ninkai.mixin.input.ServerFlyingAccess;
import dev.kiso.ninkai.mobility.Mobility;
import javax.annotation.Nullable;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

/**
 * 木遁・高下駄: 足もとの下駄の一本歯が入れ子に伸びて、背が2ブロック高くなる。体が本当に上がるので、低い攻めは歯の下を抜ける。
 * 跳べば6ブロック。踏み下ろすと、下駄の歯が地面から輪になって起き上がり、敵の足をすくう。
 * 体の動きは操作する側で計算する（client/jutsu/mokuton/TakagetaAruki）。ここは踏み鳴らしの当たりと後始末を受け持つ。
 */
public final class Takageta extends Jutsu {
    /** 歯の長さ */
    public static final double TAKASA = 2.0;
    /** 踏み鳴らしの輪の半径と、輪が広がる速さ（ブロック/tick） */
    public static final float WA = 3.8F, HAYASA = 0.62F;
    /** 発動の動き（足踏み二つ）が終わるまで */
    private static final int HAJIME = 13;

    public Takageta(Properties p) {
        super(p);
    }

    private static final class Geta {
        @Nullable JutsuZone zone;
        Vec3 last = Vec3.ZERO;
        double top;
        int busy = HAJIME, same, rest;
        boolean air;
        String now = "", want = "";
    }

    @Override
    public boolean canCast(JutsuContext ctx) {
        if (ctx.caster.isPassenger()) return ctx.fail(Component.translatable("jutsu.ninkai.mokuton.takageta.notteiru"));
        return ctx.level.noCollision(ctx.caster, ctx.caster.getBoundingBox().move(0, 1.2, 0)) || ctx.fail(Component.translatable("jutsu.ninkai.mokuton.takageta.hikui"));
    }

    @Override
    public void toggleOn(JutsuContext ctx) {
        Geta g = ctx.data(Geta.class, Geta::new);
        g.last = ctx.caster.position();
        g.zone = JutsuZone.make(ctx, "mokuton/takageta/geta").cylinder(0.6F, 2).life(1_000_000).fade(9).attach(ctx.caster).place();
        ctx.sound("mokuton.takageta.nobiru", 1.1F, 1);
        ctx.later(1, () -> ctx.anim("takageta"));
    }

    @Override
    public void toggleTick(JutsuContext ctx) {
        Geta g = ctx.data(Geta.class);
        LivingEntity who = ctx.caster;
        if (g == null || g.zone == null || g.zone.isRemoved() || who.isPassenger() || who.isFallFlying()) {
            ctx.endToggle();
            return;
        }
        who.resetFallDistance();
        if (who instanceof ServerPlayer p) ((ServerFlyingAccess) p.connection).ninkai$aboveGroundTicks(0);
        Vec3 at = who.position(), step = at.subtract(g.last);
        g.last = at;
        if (g.busy > 0) g.busy--;
        if (g.rest > 0) g.rest--;
        if (step.lengthSqr() > 9) return; // 瞬身などで跳んだ
        double floor = Targets.groundY(ctx.level, at.x, at.y + 0.1, at.z, 1, 12), high = Double.isNaN(floor) ? 99 : at.y - floor;
        if (!(who instanceof ServerPlayer)) aruku(ctx, who, high);
        if (!g.air && ctx.tick > 8 && high > TAKASA + 0.9) {
            g.air = true;
            g.top = at.y;
            if (step.y > 0.3) ctx.sound("mokuton.takageta.tobu", 1, 1);
            play(ctx, g, "takageta_tobu");
        }
        if (g.air) {
            g.top = Math.max(g.top, at.y);
            if (high > TAKASA + 0.30 || step.y > 0.05) return;
            g.air = false;
            if (g.top - at.y > 1.4 && g.rest == 0) fumu(ctx, g, new Vec3(at.x, floor, at.z), (float) Mth.clamp((g.top - at.y) / 6, 0.35, 1));
            else g.now = "";
            return;
        }
        // 歩く・立つ
        String to = step.horizontalDistance() > 0.05 ? "takageta_aruku" : "takageta_tatsu";
        g.same = to.equals(g.want) ? g.same + 1 : 0;
        g.want = to;
        if (g.busy == 0 && g.same >= 2) play(ctx, g, to);
    }

    /** 踏み鳴らす: 起き上がる歯の輪が届いた順に、足をすくって転ばせる */
    private static void fumu(JutsuContext ctx, Geta g, Vec3 at, float power) {
        g.busy = 13;
        g.rest = 18;
        play(ctx, g, "takageta_fumu");
        ctx.fx("wa", at).scale(power).send();
        ctx.soundAt(at, "mokuton.takageta.fumu", 1.2F + 0.8F * power, 1.12F - 0.12F * power);
        float r = WA * (0.6F + 0.4F * power);
        for (LivingEntity e : ctx.enemies(at.add(0, 0.5, 0), r + 0.4)) {
            if (Math.abs(e.getY() - at.y) > 1.6) continue;
            double far = e.position().subtract(at).horizontalDistance();
            ctx.later(Math.max(1, (int) (far / HAYASA)), () -> {
                if (e.isAlive()) Hit.of(ctx).share(0.35F + 0.55F * power).from(at).knockback(0.30).launch(0.30).stagger(24).apply(e);
            });
        }
        Terrain.by(ctx).debris(6, 0.3F).clearPlants(at, r * 0.7);
    }

    private static void play(JutsuContext ctx, Geta g, String clip) {
        if (clip.equals(g.now)) return;
        g.now = clip;
        NkAnim.play(ctx.caster, clip);
    }

    /** 人でない術者は自分で浮いていられないので、ここで支える。間合いが合えば跳んで踏みつける */
    private static void aruku(JutsuContext ctx, LivingEntity who, double high) {
        Vec3 v = who.getDeltaMovement();
        LivingEntity prey = ctx.tick > 20 && ctx.tick % 55 == 0 && high < TAKASA + 0.3 ? ctx.target(9) : null;
        if (prey != null) {
            Vec3 to = prey.position().subtract(who.position()).multiply(1, 0, 1);
            who.setDeltaMovement(to.scale(1 / 24.0).add(0, 1.02, 0));
        } else if (v.y <= 0.45 && high < TAKASA + 0.8) {
            who.setDeltaMovement(v.x, Mth.clamp((TAKASA - high) * 0.42, -0.5, 0.5) + 0.078, v.z);
        } else return;
        who.hurtMarked = true;
    }

    @Override
    public void toggleOff(JutsuContext ctx) {
        Geta g = ctx.data(Geta.class);
        if (g == null || g.zone == null) return;
        g.zone.finish();
        for (String s : new String[] {"takageta", "takageta_tatsu", "takageta_aruku", "takageta_tobu"}) NkAnim.stop(ctx.caster, s);
        Mobility.noFall(ctx.caster, 60);
        ctx.sound("mokuton.takageta.chijimu", 1, 1);
    }
}
