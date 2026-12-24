package dev.kiso.ninkai.jutsu.pack.suiton;

import dev.kiso.ninkai.combat.Boss;
import dev.kiso.ninkai.combat.Flood;
import dev.kiso.ninkai.combat.Hit;
import dev.kiso.ninkai.combat.effect.NkEffects;
import dev.kiso.ninkai.combat.entity.JutsuZone;
import dev.kiso.ninkai.combat.terrain.Terrain;
import dev.kiso.ninkai.fx.Fx;
import dev.kiso.ninkai.jutsu.Jutsu;
import dev.kiso.ninkai.jutsu.JutsuContext;
import javax.annotation.Nullable;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * 水遁・渦潮: 掌から地の中を水脈が走り、狙った大地を半径7の渦に変える。中の者は渦に乗って回りながら中心へ落ち、
 * 5秒後（または追撃「噴潮」でいつでも）水柱になって噴き上がる。集めてから好きな時に打ち上げるのが使いどころ。
 */
public final class Uzushio extends Jutsu {
    public static final float RADIUS = 7F, DEPTH = 2.5F;
    /** 渦が開き切るまで / 噴き上がる前に息を呑むまで */
    public static final int OPEN = 9, GULP = 8;
    private static final int LIFE = 100;
    /** 濡れて黒ずんだ底。土は泥に変わり、石や砂はそのまま */
    static final Terrain.Palette DORO = (s, r) -> s.is(BlockTags.DIRT) ? Blocks.MUD.defaultBlockState() : null;

    public Uzushio(Properties p) {
        super(p);
    }

    private static final class Whirl {
        @Nullable JutsuZone zone;
        int gulp = -1;
        boolean done;
    }

    /** 中心からの割合 q(0..1) での水面の高さ。縁が盛り上がり、中心へ漏斗に落ちる。演出と流れの両方が使う */
    public static float surface(float q, float open, float gulp) {
        float lip = q < 0.84F ? smooth(q / 0.84F) : 1 - smooth((q - 0.84F) / 0.16F), in = Mth.clamp(1 - q / 0.86F, 0, 1);
        return (0.55F * lip - DEPTH * (1 + 0.45F * gulp) * (float) Math.pow(in, 1.75)) * open;
    }

    private static float smooth(float t) {
        t = Mth.clamp(t, 0, 1);
        return t * t * (3 - 2 * t);
    }

    @Override
    public FollowUp followUp() {
        return new FollowUp("jutsu.ninkai.suiton.uzushio.follow", 24, 82, ctx -> {
            Whirl w = ctx.data(Whirl.class);
            if (w != null && w.zone != null && w.gulp < 0) w.gulp = w.zone.age() + GULP;
        });
    }

    @Override
    public void execute(JutsuContext ctx) {
        Vec3 fwd = ctx.forward(), hand = ctx.groundOr(ctx.caster.position().add(fwd.scale(1.25)).add(0, 0.5, 0), 1, 3), at = place(ctx, fwd);
        int run = Mth.clamp(Mth.ceil(at.distanceTo(hand) / 3.2), 2, 6);
        Whirl w = ctx.data(Whirl.class, Whirl::new);
        w.zone = null;
        w.gulp = -1;
        w.done = false;
        ctx.later(2, () -> {
            ctx.fx("vein", hand).target(at).dir(fwd).params(run).send();
            ctx.soundAt(hand, "suiton.uzushio.cast", 1.2F, 1F);
        });
        ctx.later(2 + run, () -> open(ctx, w, at));
    }

    /** 渦の中心。狙った相手の足元、いなければ照準の先の地面。自分の足元は呑まないよう、近すぎる時は前へずらす */
    private static Vec3 place(JutsuContext ctx, Vec3 fwd) {
        LivingEntity prey = ctx.target(24, 9F);
        Vec3 p = prey == null ? ctx.aimGround(22) : ctx.groundOr(prey.position().add(0, 0.5, 0), 1, 8), me = ctx.caster.position();
        double far = p.subtract(me).horizontalDistance();
        if (far >= RADIUS + 0.7) return p;
        Vec3 want = new Vec3(me.x + fwd.x * (RADIUS + 0.7), p.y, me.z + fwd.z * (RADIUS + 0.7));
        Vec3 g = ctx.ground(want.add(0, 1, 0), 2, 5);
        return g == null ? p : g;
    }

    private static void open(JutsuContext ctx, Whirl w, Vec3 at) {
        w.zone = JutsuZone.make(ctx, "suiton/uzushio/whirl").cylinder(RADIUS, 3).life(LIFE + 60).fade(14).onTick(z -> turn(ctx, w, z)).place(at);
        Terrain.by(ctx).lining(DORO).noRim().debris(0, 0).spreadSpeed(1.1).lasting(LIFE + 270).crater(at, RADIUS * 0.80, DEPTH + 0.3);
        ctx.soundAt(at, "suiton.uzushio.open", 1.7F, 1F);
    }

    private static void turn(JutsuContext ctx, Whirl w, JutsuZone z) {
        if (z.ending() || w.done) return;
        int age = z.age();
        if (!ctx.caster.isAlive() || ctx.caster.level() != z.level()) {
            w.done = true;
            z.finish();
            return;
        }
        if (w.gulp < 0 && age >= LIFE) w.gulp = age + GULP;
        if (w.gulp >= 0 && z.fxParam() == 0) {
            z.setParam(1);
            ctx.closeFollowUp();
            ctx.soundAt(z.position(), "suiton.uzushio.gulp", 1.5F, 1F);
        }
        Vec3 c = z.position();
        if (w.gulp >= 0 && age >= w.gulp) {
            w.done = true;
            z.finish();
            erupt(ctx, c);
            return;
        }
        float open = Mth.clamp(age / (float) OPEN, 0, 1), gulp = w.gulp < 0 ? 0 : 1 - (w.gulp - age) / (float) GULP;
        for (LivingEntity t : ctx.enemies(c, RADIUS + 1)) {
            if (!within(t, c)) continue;
            drag(t, c, open, gulp, Boss.is(t) ? 0.25 : 1);
            if (age % 10 == 5) Hit.of(ctx).share(0.055F).from(c).knockback(0).effect(NkEffects.WET, 80).silent().every("uzushio", 9).apply(t);
        }
        for (ItemEntity i : z.level().getEntitiesOfClass(ItemEntity.class, new AABB(c, c).inflate(RADIUS, 3, RADIUS))) if (within(i, c)) drag(i, c, open, gulp, 1);
    }

    private static boolean within(Entity t, Vec3 c) {
        double x = t.getX() - c.x, y = t.getY() - c.y, z = t.getZ() - c.z;
        return x * x + z * z < RADIUS * RADIUS && y > -DEPTH - 2.5 && y < 2.6;
    }

    /** 渦に乗せる: 胸まで沈めて回し、内ほど速く、中心へ寄せる */
    private static void drag(Entity t, Vec3 c, float open, float gulp, double hold) {
        double x = t.getX() - c.x, z = t.getZ() - c.z, r = Math.max(0.25, Math.sqrt(x * x + z * z)), q = r / RADIUS;
        double spin = (0.26 + 0.34 * (1 - q)) * Math.min(1, r / 0.9) * open, in = r < 1.05 - 0.5 * gulp ? 0 : (0.050 + 0.045 * (1 - q) + 0.10 * gulp) * open;
        double y = c.y + surface((float) q, open, gulp) - Math.min(1.15, t.getBbHeight() * 0.55), dy = Mth.clamp((y - t.getY()) * 0.32, -0.40, 0.34);
        Vec3 want = new Vec3(-z / r * spin - x / r * in, dy, x / r * spin - z / r * in);
        if (hold < 1) want = t.getDeltaMovement().lerp(new Vec3(want.x, t.getDeltaMovement().y, want.z), hold);
        t.setDeltaMovement(want);
        t.hurtMarked = true;
        t.resetFallDistance();
    }

    private static void erupt(JutsuContext ctx, Vec3 c) {
        Fx.at(ctx.level, "suiton/uzushio/erupt", c).range(110).send();
        ctx.soundAt(c, "suiton.uzushio.erupt", 2.0F, 1F);
        for (LivingEntity t : ctx.enemies(c, RADIUS + 1)) {
            if (!within(t, c)) continue;
            double r = t.position().subtract(c).horizontalDistance();
            boolean core = r < 3.4;
            Hit.of(ctx).share(core ? 0.62F : 0.38F).from(c).knockback(core ? 0.15 : 0.7).launch(core ? 1.12 : 0.62).effect(NkEffects.WET, 160).heavy().apply(t);
        }
        for (ItemEntity i : ctx.level.getEntitiesOfClass(ItemEntity.class, new AABB(c, c).inflate(4, 4, 4))) {
            i.setDeltaMovement(ctx.random.nextGaussian() * 0.12, 0.7 + ctx.random.nextFloat() * 0.3, ctx.random.nextGaussian() * 0.12);
            i.hurtMarked = true;
        }
        // 柱が落ちきった所から、一面が水浸しになる
        ctx.detached(11, 1, 1, i -> Flood.soak(ctx, ctx.groundOr(c.add(RADIUS * 0.85, 0.5, 0), 1, 3).with(net.minecraft.core.Direction.Axis.X, c.x), RADIUS, 0.12F, 240));
    }
}
