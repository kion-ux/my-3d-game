package dev.kiso.ninkai.jutsu.pack.saton;

import dev.kiso.ninkai.combat.Hit;
import dev.kiso.ninkai.combat.entity.JutsuZone;
import dev.kiso.ninkai.jutsu.Jutsu;
import dev.kiso.ninkai.jutsu.JutsuContext;
import net.minecraft.util.Mth;
import net.minecraft.core.BlockPos;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

/**
 * 砂遁・黒鉄の撒菱雨。
 * 題: 空で鋳上がる、家ほどの撒菱が一つ。割れて、千の撒菱になる。
 * 流れ: 振り上げた両腕に砂鉄が地から昇り、頭上で渦を巻く → 渦の芯で大撒菱が赤く鋳上がる → 縁の赤みが冷えながら、ゆっくり回って落ちる → 地に刺さった瞬間に割れ、小さな撒菱が跳ね散って八秒のあいだ地面を守る。
 * 見せ場: 三人称は、赤い四つ棘が渦の芯から抜けて落ちる一瞬。一人称は、落ちたあと、足もとまで転がってくる撒菱の海。
 */
public final class KuroganeMakibishi extends Jutsu {
    /** 渦が芯を結ぶ / 渦を離れて落ちる / 地に刺さる / 撒菱が敷き終わる */
    public static final int IRU = 7, HANARERU = 19, SASARU = 32, SHIKU = 42;
    public static final double TAKASA = 6.6;
    public static final float HAN = 6;
    /** 地面を守る長さ */
    public static final int NOKORU = 160;
    private static final double REACH = 26;

    public KuroganeMakibishi(Properties p) {
        super(p);
    }

    /** 落ち始めてからの高さの割合 1→0。はじめはゆっくり */
    public static double ochiru(float age) {
        double q = Mth.clamp((age - HANARERU) / (SASARU - HANARERU), 0, 1);
        return 1 - (0.22 * q + 0.78 * q * q * q);
    }

    @Override
    public void execute(JutsuContext ctx) {
        LivingEntity prey = ctx.target(REACH, 12);
        Vec3 at = ctx.groundOr(prey != null ? prey.position().add(0, 0.5, 0) : ctx.aimGround(REACH).add(0, 0.5, 0), 1, 6);
        // 低い天井の下では、渦もそのぶん低くなる
        double h = 3;
        while (h < TAKASA && ctx.level.getBlockState(BlockPos.containing(at.x, at.y + h + 0.5, at.z)).isAir()) h += 0.5;
        double ue = h;
        ctx.anim("makibishi_furi");
        ctx.fx("iru", at).dir(ctx.forward()).params((float) ue).entity(ctx.caster).range(90).send();
        ctx.soundAt(at.add(0, ue * 0.6, 0), "saton.makibishi.uzu", 2.2F, 1F);
        ctx.later(IRU + 5, () -> ctx.soundAt(at.add(0, ue * 0.7, 0), "saton.makibishi.iru", 1.8F, 1F));
        ctx.later(HANARERU, () -> ctx.soundAt(at.add(0, ue * 0.5, 0), "saton.makibishi.ochiru", 1.8F, 1F));
        ctx.later(SASARU, () -> {
            ctx.soundAt(at, "saton.makibishi.sasaru", 2.4F, 1F);
            for (LivingEntity t : ctx.enemies(at, 2.6)) Hit.of(ctx).share(0.62F).from(at).knockback(0.5).launch(0.30).stagger(20).apply(t);
            JutsuZone.make(ctx, "saton/kurogane_makibishi/umi").cylinder(HAN, 1.0F).delay(3).every(16).life(NOKORU).fade(24)
                .filter(t -> ctx.isEnemy(t) && t.onGround())
                .onHit((z, t) -> {
                    boolean first = z.tickCount < SHIKU - SASARU + 6;
                    // 立ち止まっていれば軽く、動けば深く刺さる
                    float f = first ? 0.14F : t.getDeltaMovement().horizontalDistanceSqr() > 0.002 ? 0.07F : 0.035F;
                    z.hit().share(f).from(z.position()).knockback(first ? 0.25 : 0).stagger(first ? 8 : 0).effect(MobEffects.MOVEMENT_SLOWDOWN, 30, 2).apply(t);
                    ctx.fx("fumu", t.position()).send();
                    ctx.soundAt(t.position(), "saton.makibishi.fumu", 0.7F, 1F);
                }).place(at);
        });
    }
}
