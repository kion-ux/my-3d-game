package dev.kiso.ninkai.jutsu.pack.hyoton;

import dev.kiso.ninkai.combat.Hit;
import dev.kiso.ninkai.combat.Targets;
import dev.kiso.ninkai.combat.effect.NkEffects;
import dev.kiso.ninkai.combat.entity.JutsuZone;
import dev.kiso.ninkai.combat.terrain.Terrain;
import dev.kiso.ninkai.jutsu.Jutsu;
import dev.kiso.ninkai.jutsu.JutsuContext;
import java.util.List;
import javax.annotation.Nullable;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * 氷遁・氷牙狼: 掌を着いた地面が割れ、氷の狼が五頭、扇に散って駆け出す。先頭が正面から、残りは左右へ回り込んで順に跳びかかり、
 * 噛みついた所で砕けて氷の牙を残す。凍えは重なり、三頭に噛まれた者は凍りつく。
 */
public final class Hyougarou extends Jutsu {
    public static final int PACK = 5, FLIGHT = 7;
    /** 領域の param に載せる段階 */
    public static final int RUN = 0, LEAP = 1;
    private static final float[] FAN = {0, 24, -24, 46, -46};
    private static final int[] WAIT = {1, 3, 4, 7, 8};
    private static final double SPEED = 0.66;
    private static final int LIFE = 70;

    public Hyougarou(Properties p) {
        super(p);
    }

    /** 一頭 */
    private static final class Wolf {
        Vec3 dir = Vec3.ZERO, goal = Vec3.ZERO;
        @Nullable LivingEntity prey;
        int index, age, leap = -1, stuck;
        double speed = 0.30;
        boolean done;
    }

    @Override
    public void execute(JutsuContext ctx) {
        Vec3 f = ctx.forward(), me = ctx.groundOr(ctx.caster.position().add(0, 0.3, 0), 1, 4);
        LivingEntity first = ctx.target(28, 24F);
        Vec3 goal = first != null ? first.position() : ctx.aimGround(26);
        List<LivingEntity> foes = ctx.enemies(goal.add(0, 1, 0), 9);
        ctx.later(1, () -> ctx.anim("hyougarou_hanatsu"));
        ctx.fxOn("call").pos(me).dir(f).range(96).send();
        ctx.sound("hyoton.hyougarou.call", 1.4F, 1F);
        Terrain.by(ctx).lasting(160).debris(0, 0).spreadSpeed(0.6).surface(me, 3, (s, r) -> (r.nextInt(5) == 0 ? Blocks.PACKED_ICE : Blocks.SNOW_BLOCK).defaultBlockState());
        for (int i = 0; i < PACK; i++) {
            Wolf w = new Wolf();
            w.index = i;
            w.dir = f.yRot(-FAN[i] * Mth.DEG_TO_RAD);
            w.goal = goal;
            w.prey = foes.isEmpty() ? first : foes.get(i % foes.size());
            ctx.later(WAIT[i], () -> {
                Vec3 at = ctx.groundOr(me.add(w.dir.scale(1.5)).add(0, 0.4, 0), 2, 3);
                JutsuZone z = JutsuZone.make(ctx, "hyoton/hyougarou/ookami").cylinder(0.7F, 1.4F).life(LIFE + 20).fade(2).onTick(s -> hunt(ctx, w, s)).place(at);
                z.setVelocity(w.dir.scale(w.speed));
            });
        }
    }

    private static void hunt(JutsuContext ctx, Wolf w, JutsuZone z) {
        if (z.ending() || w.done) return;
        Vec3 at = z.position();
        w.age++;
        if (!ctx.caster.isAlive() || ctx.caster.level() != z.level() || w.age > LIFE) {
            shatter(ctx, w, z, null);
            return;
        }
        if (w.prey != null && (!w.prey.isAlive() || w.prey.level() != z.level())) w.prey = null;
        if (w.prey == null && w.age % 4 == 0) for (LivingEntity t : ctx.enemies(at, 9)) {
            w.prey = t;
            break;
        }
        if (w.leap >= 0) {
            leap(ctx, w, z, at);
            return;
        }
        Vec3 to = (w.prey != null ? w.prey.position() : w.goal).subtract(at);
        double gap = to.horizontalDistance();
        if (w.prey == null && gap < 1.2) w.goal = at.add(w.dir.scale(8));
        // 左右の狼は、獲物の脇を目がけて回り込んでから向きを変える
        double side = w.age < 26 ? Math.min(gap * 0.42, 4.2) * Math.signum(FAN[w.index]) * (Math.abs(FAN[w.index]) > 30 ? 1.25 : 0.7) : 0;
        Vec3 flat = to.multiply(1, 0, 1), want = flat.lengthSqr() < 1.0E-4 ? w.dir : flat.normalize();
        Vec3 aim = flat.add(new Vec3(-want.z, 0, want.x).scale(side));
        if (w.age > 3 && aim.lengthSqr() > 1.0E-4) w.dir = turn(w.dir, aim.normalize(), 15);
        w.speed = Math.min(SPEED, w.speed + 0.09);
        if (w.prey != null && w.age > 5 && gap < 4.4 + w.prey.getBbWidth() * 0.5 && Math.abs(to.y) < 4 && w.dir.dot(want) > 0.55 && Targets.lineOfSight(ctx.level, at.add(0, 1, 0), w.prey)) {
            w.leap = 0;
            z.setParam(LEAP);
            ctx.soundAt(at, "hyoton.hyougarou.leap", 1.2F, 0.9F + 0.2F * ctx.random.nextFloat());
            leap(ctx, w, z, at);
            return;
        }
        Vec3 next = at.add(w.dir.scale(w.speed));
        double y = Targets.groundY(ctx.level, next.x, at.y + 0.3, next.z, 2, 5);
        if (Double.isNaN(y) || !ctx.level.noCollision(new AABB(next.x - 0.35, y + 0.15, next.z - 0.35, next.x + 0.35, y + 1.1, next.z + 0.35))) {
            // 壁の前では脇へ逸れ、行き場がなければそこで砕ける
            w.dir = w.dir.yRot((w.index % 2 == 0 ? 1 : -1) * 0.6F);
            z.setVelocity(Vec3.ZERO);
            if (++w.stuck > 6) shatter(ctx, w, z, null);
            return;
        }
        w.stuck = 0;
        z.setVelocity(new Vec3(next.x - at.x, Mth.clamp(y - at.y, -0.7, 0.6), next.z - at.z));
        // 走りながら触れた相手をかすめる
        for (LivingEntity t : ctx.enemies(at.add(0, 0.6, 0), 0.9)) if (t != w.prey) Hit.of(ctx).share(0.06F).dir(w.dir).knockback(0.25).chill(1).every("hyougarou" + w.index, 40).apply(t);
    }

    private static void leap(JutsuContext ctx, Wolf w, JutsuZone z, Vec3 at) {
        w.leap++;
        LivingEntity t = w.prey;
        Vec3 bite = t == null ? at.add(w.dir.scale(1)).add(0, 0.2, 0) : t.position().add(0, Math.min(t.getBbHeight() * 0.42, 1.4), 0).subtract(w.dir.scale(0.7 + t.getBbWidth() * 0.4));
        int left = FLIGHT - w.leap;
        if (left <= 0 || t != null && at.distanceTo(bite) < 0.5) {
            shatter(ctx, w, z, t);
            return;
        }
        // 残りの tick で牙が届く弧
        Vec3 d = bite.subtract(at).scale(1.0 / left);
        z.setVelocity(new Vec3(d.x, d.y + 0.045 * (left - 1), d.z));
        if (d.horizontalDistanceSqr() > 0.01) w.dir = turn(w.dir, d.multiply(1, 0, 1).normalize(), 20);
    }

    private static void shatter(JutsuContext ctx, Wolf w, JutsuZone z, @Nullable LivingEntity prey) {
        w.done = true;
        Vec3 at = z.position();
        ctx.fx("kudake", at).dir(w.dir).params(prey == null ? 0 : 1, w.index, prey == null ? 0 : prey.getId()).range(80).send();
        ctx.soundAt(at, "hyoton.hyougarou.kamu", 1.7F, 0.92F + 0.16F * ctx.random.nextFloat());
        z.setVelocity(Vec3.ZERO);
        z.finish();
        for (LivingEntity t : ctx.enemies(at.add(w.dir.scale(0.6)).add(0, 0.4, 0), 1.9)) {
            boolean main = t == prey;
            Hit.of(ctx).share(main ? 0.30F : 0.12F).dir(w.dir).knockback(main ? 0.15 : 0.3).chill(main ? 2 : 1).slash().apply(t);
        }
        Vec3 g = ctx.ground(at, 1, 3);
        if (g != null) Terrain.by(ctx).lasting(140).debris(4, 0.25F).surface(g, 1.7, (s, r) -> (r.nextInt(3) == 0 ? Blocks.PACKED_ICE : Blocks.SNOW_BLOCK).defaultBlockState());
    }

    private static Vec3 turn(Vec3 v, Vec3 want, double degrees) {
        double a = Math.atan2(v.x, v.z), d = Mth.wrapDegrees(Math.toDegrees(Math.atan2(want.x, want.z) - a));
        double b = a + Math.toRadians(Mth.clamp(d, -degrees, degrees));
        return new Vec3(Math.sin(b), 0, Math.cos(b));
    }
}
