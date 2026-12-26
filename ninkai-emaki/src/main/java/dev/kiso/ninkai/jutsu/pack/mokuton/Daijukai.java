package dev.kiso.ninkai.jutsu.pack.mokuton;

import dev.kiso.ninkai.combat.Hit;
import dev.kiso.ninkai.combat.Targets;
import dev.kiso.ninkai.combat.effect.NkEffects;
import dev.kiso.ninkai.combat.entity.JutsuZone;
import dev.kiso.ninkai.combat.terrain.Terrain;
import dev.kiso.ninkai.fx.CutGuard;
import dev.kiso.ninkai.jutsu.CastManager;
import dev.kiso.ninkai.jutsu.Jutsu;
import dev.kiso.ninkai.jutsu.JutsuContext;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.Mth;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.PinkPetalsBlock;
import net.minecraft.world.level.block.SnowLayerBlock;
import net.minecraft.world.phys.Vec3;

/**
 * 木遁・四季大樹海: 握った掌から一粒の種を落とす。根が走り、森が立ち、八秒で一年が過ぎる。
 * 春は花に眠り、夏は根に抱き上げられ、秋は紅葉の刃に斬られ、冬は閉じた根の中で枯れる。木は土へ還り、芽がひとつ残る。
 */
public final class Daijukai extends Jutsu {
    /** 森の半径 */
    public static final double R = 18;
    /** 発動からの tick: 種が落ちる / 若木が地を破る / 花が満ちる / 夏 / 根が抱く / 秋 / 葉が離れる / 冬 / 根が閉じる / 土へ還る / 終い */
    public static final int OCHI = 14, HARU = 26, HANA = 48, NATSU = 66, NE = 78, AKI = 106, CHIRU = 117, FUYU = 146, UCHI = 176, KAERU = 190, OWARI = 250;
    /** 根が抱き上げる高さ */
    public static final double LIFT = 2.5;

    public Daijukai(Properties p) {
        super(p);
    }

    /** param に、森へ向かう角度(度)と術者からの隔たりを詰める */
    static float pack(Vec3 fwd, double gap) {
        int deg = Math.floorMod((int) Math.round(Math.toDegrees(Math.atan2(fwd.z, fwd.x))), 360);
        return deg * 1000 + (int) Math.min(999, Math.round(gap * 10));
    }

    public static Vec3 fwd(float param) {
        double a = Math.toRadians((int) param / 1000);
        return new Vec3(Math.cos(a), 0, Math.sin(a));
    }

    public static double gap(float param) {
        return (int) param % 1000 / 10.0;
    }

    /** 根に抱かれた者 */
    private record Held(LivingEntity who, Vec3 at) {}

    private static final class Nen {
        final List<Held> held = new ArrayList<>();
    }

    @Override
    public void execute(JutsuContext ctx) {
        LivingEntity prey = ctx.target(36, 14);
        Vec3 want = prey != null ? ctx.groundOr(prey.position(), 1, 12) : ctx.aimGround(30), me = ctx.caster.position();
        Vec3 flat = want.subtract(me).multiply(1, 0, 1), fwd = flat.lengthSqr() < 1 ? ctx.forward() : flat.normalize();
        // 自分も森の内に入る。近すぎる相手も、遠すぎる相手も、森の腹に収まる所を中心にする
        double gap = Mth.clamp(flat.length(), 9, 17);
        Vec3 at = ctx.groundOr(me.add(fwd.scale(gap)).add(0, 1, 0), 4, 12);
        if (!Targets.clear(ctx.level, me.add(0, 1.6, 0), at.add(0, 1.6, 0), ctx.caster)) at = ctx.groundOr(want.add(0, 1, 0), 4, 12);
        Vec3 mid = at;
        CutGuard.offer(ctx, KAERU + 38);
        Nen nen = ctx.data(Nen.class, Nen::new);
        ctx.sound("mokuton.daijukai.tane", 1.4F, 1F);
        ctx.later(HARU - 5, () -> pose(ctx, "cast_raise"));
        ctx.later(HARU - 8, () -> ctx.soundAt(mid.add(0, 2, 0), "mokuton.daijukai.nebashiri", 3F, 1F));
        ctx.later(HARU, () -> ctx.soundAt(mid.add(0, 6, 0), "mokuton.daijukai.haru", 4F, 1F));
        ctx.later(HANA, () -> ctx.soundAt(mid.add(0, 9, 0), "mokuton.daijukai.hana", 4F, 1F));
        ctx.later(NATSU - 2, () -> ctx.soundAt(mid.add(0, 9, 0), "mokuton.daijukai.natsu", 4F, 1F));
        ctx.later(NATSU + 2, () -> pose(ctx, "cast_seal_hold"));
        ctx.later(NE - 1, () -> ctx.soundAt(mid.add(0, 1, 0), "mokuton.daijukai.idaku", 3F, 1F));
        ctx.later(AKI - 3, () -> pose(ctx, "cast_sweep"));
        ctx.later(AKI - 2, () -> ctx.soundAt(mid.add(0, 9, 0), "mokuton.daijukai.aki", 4F, 1F));
        ctx.later(FUYU, () -> ctx.soundAt(mid.add(0, 5, 0), "mokuton.daijukai.fuyu", 4F, 1F));
        ctx.later(UCHI - 6, () -> pose(ctx, "cast_grip"));
        ctx.later(UCHI - 1, () -> ctx.soundAt(mid.add(0, 3, 0), "mokuton.daijukai.kishimi", 5F, 1F));
        ctx.later(KAERU, () -> ctx.soundAt(mid.add(0, 4, 0), "mokuton.daijukai.kaeru", 4F, 1F));
        ctx.later(KAERU + 4, () -> pose(ctx, "cast_heal"));
        ctx.later(KAERU + 22, () -> ctx.sound("mokuton.daijukai.me", 1F, 1F));
        JutsuZone.make(ctx, "mokuton/daijukai/mori").cylinder((float) R, 14).param(pack(fwd, gap)).life(OWARI).fade(20).onTick(z -> {
            if (z.ending()) return;
            if (!ctx.caster.isAlive() || ctx.caster.isRemoved() || ctx.caster.level() != z.level()) {
                z.finish();
                return;
            }
            season(ctx, mid, nen, z.age());
        }).place(mid);
    }

    private static void pose(JutsuContext ctx, String clip) {
        if (ctx.caster.isAlive() && !CastManager.isBusy(ctx.caster) && !ctx.caster.swinging) ctx.anim(clip);
    }

    private static List<LivingEntity> foes(JutsuContext ctx, Vec3 at) {
        List<LivingEntity> l = new ArrayList<>();
        for (LivingEntity e : Targets.cylinder(ctx.caster, ctx.level, at.subtract(0, 3, 0), R, 14)) if (ctx.isEnemy(e)) l.add(e);
        return l;
    }

    private static void season(JutsuContext ctx, Vec3 at, Nen nen, int t) {
        int rest = OWARI - t;
        switch (t) {
            case OCHI + 2 -> Terrain.by(ctx).lasting(rest + 20).spreadSpeed(1.6).surface(at, R, (s, r) -> s.is(BlockTags.DIRT) ? (r.nextInt(6) == 0 ? Blocks.GRASS_BLOCK : Blocks.MOSS_BLOCK).defaultBlockState() : null);
            case HARU + 2 -> {
                // 走ってきた根が足もとを突き上げる
                for (LivingEntity e : foes(ctx, at)) Hit.of(ctx).share(0.08F).from(e.position().subtract(0, 1, 0)).knockback(0).launch(0.28).hitstop(2).apply(e);
            }
            case HANA + 2 -> Terrain.by(ctx).lasting(rest).spreadSpeed(2).cover(at, R - 1, (s, r) -> r.nextInt(3) > 0 ? null : Blocks.PINK_PETALS.defaultBlockState().setValue(PinkPetalsBlock.AMOUNT, 1 + r.nextInt(4)));
            case NATSU + 6 -> Terrain.by(ctx).lasting(rest).spreadSpeed(2.4).cover(at, R - 1, (s, r) -> switch (r.nextInt(14)) {
                case 0, 1 -> Blocks.FERN.defaultBlockState();
                case 2, 3, 4 -> Blocks.SHORT_GRASS.defaultBlockState();
                default -> null;
            });
            case NE -> grab(ctx, at, nen);
            case AKI + 6 -> {
                Terrain.by(ctx).debris(0, 0).spreadSpeed(8).clearPlants(at, R);
                Terrain.by(ctx).lasting(rest).spreadSpeed(2.4).surface(at, R, (s, r) -> s.is(BlockTags.DIRT) || s.is(Blocks.MOSS_BLOCK) ? (r.nextInt(4) == 0 ? Blocks.COARSE_DIRT : Blocks.PODZOL).defaultBlockState() : null);
            }
            case FUYU - 4 -> Terrain.by(ctx).debris(0, 0).spreadSpeed(8).clearPlants(at, R);
            case FUYU + 2 -> Terrain.by(ctx).lasting(rest).spreadSpeed(1.5).cover(at, R, (s, r) -> Blocks.SNOW.defaultBlockState().setValue(SnowLayerBlock.LAYERS, 1 + (r.nextInt(4) == 0 ? 1 : 0)));
            case UCHI -> strike(ctx, at, nen);
            default -> { }
        }
        // 春: 花の中で足が鈍り、まぶたが落ちる
        if (t >= HANA + 4 && t < NE && t % 10 == 0) for (LivingEntity e : foes(ctx, at)) {
            e.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 24, t > HANA + 12 ? 3 : 1, true, false, false), ctx.caster);
            if (t == HANA + 12) NkEffects.apply(e, NkEffects.SLUMBER, NE - t, ctx.caster);
        }
        if (t >= NE && t < UCHI) hold(ctx, nen, t);
        // 秋: 紅葉の刃。舞うたびに別の向きから斬る
        if (t >= CHIRU + 4 && t <= CHIRU + 24 && (t - CHIRU - 4) % 5 == 0) {
            int n = (t - CHIRU - 4) / 5;
            double a = n * 2.3 + 0.7;
            boolean any = false;
            for (LivingEntity e : foes(ctx, at)) {
                Vec3 d = new Vec3(Math.cos(a + e.getId()), 0, Math.sin(a + e.getId()));
                Hit.of(ctx).share(0.08F).from(e.position().add(0, e.getBbHeight() * 0.5, 0).add(d)).knockback(0).slash().hitstop(1).effect(NkEffects.BLEED, 80).apply(e);
                ctx.fxOn(e, "yaiba").dir(d).params(n).range(96).send();
                any = true;
            }
            if (any) ctx.soundAt(at.add(0, 2, 0), "mokuton.daijukai.yaiba", 2F, 0.92F + 0.05F * n);
        }
        // 冬: 凍えながら力を吸われる
        if (t >= FUYU + 8 && t < UCHI && t % 8 == 0) for (LivingEntity e : foes(ctx, at)) Hit.of(ctx).share(0.02F).silent().hitstop(0).knockback(0).chill(1).apply(e);
    }

    /** 根が足もとから巻きつき、抱き上げる */
    private static void grab(JutsuContext ctx, Vec3 at, Nen nen) {
        for (LivingEntity e : foes(ctx, at)) {
            Hit.of(ctx).share(0.12F).from(e.position()).knockback(0).hitstop(3).apply(e);
            NkEffects.apply(e, NkEffects.BOUND, UCHI - NE + 4, ctx.caster);
            Vec3 g = ctx.ground(e.position().add(0, 0.5, 0), 1, 6);
            if (g == null || e.getBbWidth() > 2.4F || e.getAttributeValue(Attributes.KNOCKBACK_RESISTANCE) >= 0.95) continue;
            // 森の中心へ少し引き寄せる
            Vec3 in = at.subtract(g).multiply(1, 0, 1), to = ctx.groundOr(g.add(in.scale(0.22)).add(0, 1, 0), 3, 5);
            nen.held.add(new Held(e, to));
            ctx.fxOn(e, "ne").target(to).range(128).send();
        }
    }

    private static void hold(JutsuContext ctx, Nen nen, int t) {
        double k = Mth.clamp((t - NE - 3) / 9.0, 0, 1);
        k = k * k * (3 - 2 * k);
        // 冬、根が締まるにつれて少し沈む
        double sag = 0.5 * Mth.clamp((t - FUYU) / 26.0, 0, 1);
        for (Held h : nen.held) {
            LivingEntity e = h.who;
            if (!e.isAlive() || e.level() != ctx.level || e.position().distanceToSqr(h.at) > 100) continue;
            Vec3 to = h.at.add(0, LIFT * k - sag + 0.08 * Math.sin(t * 0.23 + e.getId()), 0), v = to.subtract(e.position()).scale(0.45);
            e.setDeltaMovement(v.length() > 0.9 ? v.normalize().scale(0.9) : v.add(0, e.isNoGravity() ? 0 : 0.03, 0));
            e.resetFallDistance();
            e.hurtMarked = true;
        }
    }

    /** 冬: 根が閉じる。力は大地へ還る */
    private static void strike(JutsuContext ctx, Vec3 at, Nen nen) {
        ctx.fx("tojiru", at).range(160).send();
        for (LivingEntity e : foes(ctx, at)) {
            Hit.of(ctx).share(0.62F).from(e.position().add(0, 0.5, 0)).knockback(0).push(new Vec3(0, -0.6, 0)).heavy().hitstop(6).unblockable().effect(NkEffects.EXHAUST, 200).effect(NkEffects.STAGGER, 40).chill(2).apply(e);
        }
        nen.held.clear();
        Terrain.by(ctx).lasting(OWARI - UCHI).noRim().debris(24, 0.55F).crater(at, 3.4, 1.4);
        // 味方の足もとには、吸い上げた力が戻ってくる
        for (LivingEntity a : ctx.allies(BlockPos.containing(at).getCenter(), R + 4)) a.heal(4);
    }
}
