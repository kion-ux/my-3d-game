package dev.kiso.ninkai.jutsu.pack.suiton;

import dev.kiso.ninkai.anim.NkAnim;
import dev.kiso.ninkai.combat.Boss;
import dev.kiso.ninkai.combat.Flood;
import dev.kiso.ninkai.combat.Hit;
import dev.kiso.ninkai.combat.effect.NkEffects;
import dev.kiso.ninkai.combat.entity.JutsuZone;
import dev.kiso.ninkai.combat.terrain.Terrain;
import dev.kiso.ninkai.fx.CutGuard;
import dev.kiso.ninkai.jutsu.Jutsu;
import dev.kiso.ninkai.jutsu.JutsuContext;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/**
 * 水遁・海割り: 両手で空を左右へ引き裂くと、足元から光の筋が走り、その両側に高さ18の海が立つ。長さ50の回廊ができる。
 * 立ち上がる海は敵を回廊の底へ掃き落とす。底では、壁から伸びた波の手が足をつかむ。
 * 術者は海の底をゆっくり歩き、立ち止まって柏手を一つ。海は回廊の果てから術者へ向かって閉じ、その激突が敵を打つ。術者の目の前で水は二つに分かれる。
 */
public final class Umiwari extends Jutsu {
    /** 回廊の半幅 / 海の高さ / 手前の端と果て（術者からの前後） */
    public static final float HALF = 4.7F, HIGH = 18F, NEAR = -12F, FAR = 44F;
    /** 海が立ち始める tick / 立つ波の速さ / 一か所が立ちきるまで */
    public static final int RISE = 8, GROW = 15;
    public static final float RUN = 2.6F;
    /** 歩き始め / 立ち止まる / 柏手 / 海が閉じ始める / 閉じる速さ / 一か所が閉じるまで / 海がすべて消える */
    public static final int WALK = 38, STOP = 90, CLAP = 101, CLOSE = 110, MEET = 5, END = 214;
    public static final float SHUT = 3.1F, PACE = 0.085F;
    /** 術者のまわりで水が分かれる半径 */
    public static final float SPARE = 3.0F;

    public Umiwari(Properties p) {
        super(p);
    }

    /** そこの海が立ち始める tick */
    public static float riseAt(float z) {
        return RISE + (z < 0 ? -z * 0.55F : z / RUN);
    }

    /** そこの海が閉じ始める tick。術者のいる所（me）へ向かって、両端から走る。果ての方が先に閉じる */
    public static float shutAt(float z, float me) {
        return z > me ? CLOSE + Math.max(0, FAR - z) / SHUT : CLOSE + 4 + Math.max(0, z - NEAR) / SHUT;
    }

    private static final class Umi {
        Vec3 at = Vec3.ZERO, f = Vec3.ZERO, s = Vec3.ZERO;
        float high = HIGH, me;
        final Set<Integer> risen = new HashSet<>(), struck = new HashSet<>();
        int hand;

        Vec3 p(double x, double y, double z) {
            return at.add(s.x * x + f.x * z, y, s.z * x + f.z * z);
        }

        double z(Vec3 p) {
            return (p.x - at.x) * f.x + (p.z - at.z) * f.z;
        }

        double x(Vec3 p) {
            return (p.x - at.x) * s.x + (p.z - at.z) * s.z;
        }
    }

    @Override
    public void execute(JutsuContext ctx) {
        Umi u = new Umi();
        u.at = ctx.groundOr(ctx.caster.position().add(0, 0.5, 0), 1, 8);
        u.f = ctx.forward();
        LivingEntity prey = ctx.target(FAR - 4, 25F);
        if (prey != null) {
            Vec3 d = prey.position().subtract(ctx.caster.position()).multiply(1, 0, 1);
            if (d.lengthSqr() > 4) u.f = d.normalize();
        }
        u.s = new Vec3(u.f.z, 0, -u.f.x);
        u.high = Mth.clamp((float) room(ctx, u) - 1.5F, 3.5F, HIGH);
        boolean open = u.high > HIGH * 0.7F;
        if (open) CutGuard.offer(ctx, 200);
        ctx.fxOn("call").dir(u.f).params(u.high).range(160).send();
        ctx.anim("jutsu_umiwari");
        ctx.sound("suiton.umiwari.call", 1.8F, 1F);
        float yaw = (float) (Mth.atan2(u.f.x, u.f.z));
        JutsuZone.make(ctx, "suiton/umiwari/umi").cylinder(48, 20).param(yaw).color(Math.round(u.high * 100)).life(END).fade(16).filter(t -> false).onTick(z -> tick(ctx, u, z)).place(u.at);
        floor(ctx, u);
    }

    /** 天井までの高さ。三か所で測り、低い所に合わせる */
    private static double room(JutsuContext ctx, Umi u) {
        double low = 99;
        for (double z : new double[]{0, 9, 18}) {
            Vec3 a = u.p(0, 1.2, z);
            HitResult h = ctx.level.clip(new ClipContext(a, a.add(0, 26, 0), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, ctx.caster));
            if (h.getType() != HitResult.Type.MISS && (z == 0 || h.getLocation().y - a.y > 2)) low = Math.min(low, h.getLocation().y - u.at.y);
        }
        return low;
    }

    /** 割れた海の底。光の筋を追って、草の地が砂と礫に変わる */
    private static void floor(JutsuContext ctx, Umi u) {
        List<Terrain.Dab> dabs = new ArrayList<>();
        Set<BlockPos> seen = new HashSet<>();
        for (float z = NEAR + 3; z < FAR + 3; z += 0.7F) {
            float w = HALF + 1.6F + Mth.sin(z * 0.7F) * 0.9F;
            if (z < NEAR + 8) w *= (z - NEAR - 3) / 5F;
            if (z > FAR - 4) w *= (FAR + 3 - z) / 7F;
            for (float x = -w; x <= w; x += 0.7F) {
                Vec3 g = ctx.ground(u.p(x, 1.5, z), 3, 7);
                if (g == null) continue;
                BlockPos b = BlockPos.containing(g.x, g.y - 0.3, g.z);
                if (!seen.add(b)) continue;
                float n = Mth.sin(b.getX() * 0.9F + 1.7F * Mth.sin(b.getZ() * 0.6F)) * Mth.sin(b.getZ() * 0.8F - b.getX() * 0.3F);
                BlockState st = (n > 0.70F ? Blocks.GRAVEL : n < -0.86F ? Blocks.CLAY : Blocks.SAND).defaultBlockState();
                dabs.add(new Terrain.Dab(b, st, Math.max(0, riseAt(z) - RISE) * RUN + Math.abs(x) * 0.7));
            }
        }
        Terrain.by(ctx).debris(0, 0).delay(4).spreadSpeed(RUN).lasting(900).paint(u.at, dabs);
    }

    private static void tick(JutsuContext ctx, Umi u, JutsuZone z) {
        int age = z.age();
        if (z.ending()) return;
        LivingEntity who = ctx.caster;
        if (!who.isAlive() || who.level() != z.level()) {
            for (String a : new String[] {"jutsu_umiwari_aruki", "jutsu_umiwari_kashiwade"}) NkAnim.stop(who, a);
            z.finish();
            return;
        }
        if (age == RISE) ctx.soundAt(u.p(0, 3, 8), "suiton.umiwari.rise", 3.2F, 1F);
        if (age >= RISE - 5 && age < RISE + 30) for (LivingEntity t : z.level().getEntitiesOfClass(LivingEntity.class, new AABB(u.at, u.at).inflate(FAR + 4, 6, FAR + 4), LivingEntity::isAlive)) lift(t);
        if (age >= RISE && age < CLOSE + 24) for (LivingEntity t : near(ctx, u)) bottom(ctx, u, t, age);
        if (age == WALK - 1) ctx.anim("jutsu_umiwari_aruki");
        if (age == 48) ctx.soundAt(u.p(0, 9, 10), "suiton.umiwari.kujira", 3.0F, 1F);
        if (age >= WALK && age < STOP && !(who instanceof ServerPlayer)) {
            Vec3 v = who.getDeltaMovement();
            who.setDeltaMovement(u.f.x * PACE, v.y, u.f.z * PACE);
            who.hurtMarked = true;
        }
        if (age >= WALK + 2 && age < CLAP - 6 && (age - WALK) % 5 == 2) grab(ctx, u);
        if (age == STOP) ctx.anim("jutsu_umiwari_kashiwade");
        if (age == CLAP) ctx.soundAt(who.position().add(0, 1.4, 0), "suiton.umiwari.kashiwade", 2.4F, 1F);
        if (age == CLOSE - 1) {
            double me = u.z(who.position());
            u.me = Math.abs(u.x(who.position())) < HALF + 2 && me > NEAR && me < FAR - 8 ? (float) me : 0;
            ctx.soundAt(u.p(0, 4, 18), "suiton.umiwari.close", 3.4F, 1F);
        }
        if (age == CLOSE + 8) ctx.soundAt(u.p(0, 5, 14), "suiton.umiwari.gekitotsu", 3.6F, 1F);
        if (age >= CLOSE + MEET - 1 && age < CLOSE + 34) crush(ctx, u, age);
        if (age == CLOSE + 26) {
            for (int i = 0; i < 3; i++) {
                Vec3 g = ctx.ground(u.p(0, 2, 7 + i * 13), 4, 8);
                if (g != null) Flood.soak(ctx, g, 10, 0.26F, 220);
            }
            ctx.soundAt(u.p(0, 3, 6), "suiton.umiwari.ame", 1.8F, 1F);
        }
        if (age == 150) ctx.anim("jutsu_umiwari_miageru");
        for (int i = 0; i < 3; i++) if (age == TAI + HOP[i]) ctx.soundAt(u.p(1.4, 0.4, u.me + 3.2), "suiton.umiwari.uo", 1.0F, 0.94F + 0.08F * i);
    }

    /** 小道や畑のような低い地面が砂に変わると、足が砂にめり込んで沈む。上へ押し戻す */
    private static void lift(LivingEntity t) {
        BlockPos b = BlockPos.containing(t.getX(), t.getY() + 0.01, t.getZ());
        if (!t.level().getBlockState(b).isCollisionShapeFullBlock(t.level(), b) || !t.level().getBlockState(b.above()).getCollisionShape(t.level(), b.above()).isEmpty()) return;
        t.teleportRelative(0, b.getY() + 1.001 - t.getY(), 0);
    }

    /** 真鯛が落ちてくる tick と、跳ねて着くまで */
    public static final int TAI = 168;
    public static final int[] HOP = {0, 10, 18, 24};

    private static List<LivingEntity> near(JutsuContext ctx, Umi u) {
        Vec3 a = u.p(-26, -5, NEAR - 2), b = u.p(26, 22, FAR + 2), c = u.p(26, -5, NEAR - 2), d = u.p(-26, 22, FAR + 2);
        return ctx.level.getEntitiesOfClass(LivingEntity.class, new AABB(a, b).minmax(new AABB(c, d)), t -> t.isAlive() && ctx.isEnemy(t) && Math.abs(u.x(t.position())) < 25 && u.z(t.position()) > NEAR && u.z(t.position()) < FAR);
    }

    /** 立ち上がる海が底へ掃き落とし、壁の中へは戻さない */
    private static void bottom(JutsuContext ctx, Umi u, LivingEntity t, int age) {
        double x = u.x(t.position()), z = u.z(t.position());
        if (age < riseAt((float) z) + 1 || age > shutAt((float) z, u.me) + MEET || t.getY() > u.at.y + u.high) return;
        double in = HALF - 1.1 - t.getBbWidth() * 0.5, over = Math.abs(x) - in;
        if (u.risen.add(t.getId())) {
            Vec3 v = u.s.scale(-Math.signum(x) * Mth.clamp(over * 0.16, 0, 1.6));
            Hit.of(ctx).share(0.12F).from(u.p(x * 2, 1, z)).knockback(0).push(v).launch(over > 0 ? 0.42 : 0.55).effect(NkEffects.WET, 260).heavy().apply(t);
            return;
        }
        if (over > 0) {
            double hold = Boss.is(t) ? 0.4 : 1, pull = Math.min(0.75, 0.10 + over * 0.12) * hold;
            Vec3 v = t.getDeltaMovement(), side = u.s.scale(-Math.signum(x) * pull);
            t.setDeltaMovement(side.x + v.x * 0.4, Math.max(v.y, over > 1.5 ? 0.02 : -0.4), side.z + v.z * 0.4);
            t.hurtMarked = true;
            t.resetFallDistance();
        }
    }

    /** 壁から波の手が伸びて、足をつかむ。一人ずつ順に */
    private static void grab(JutsuContext ctx, Umi u) {
        List<LivingEntity> all = near(ctx, u);
        all.removeIf(t -> Math.abs(u.x(t.position())) > HALF || t.getY() > u.at.y + 3);
        if (all.isEmpty()) return;
        LivingEntity t = all.get(u.hand++ % all.size());
        double x = u.x(t.position());
        float side = Math.abs(x) < 0.8 ? (u.hand % 2 == 0 ? 1 : -1) : (float) Math.signum(x);
        ctx.fx("te", u.p(side * HALF, 1.6 + ctx.random.nextFloat() * 1.8, u.z(t.position()) + (ctx.random.nextFloat() - 0.5) * 2.4)).entity(t).dir(u.s.scale(-side)).range(64).send();
        ctx.later(3, () -> {
            if (!t.isAlive()) return;
            Hit.of(ctx).share(0.05F).from(t.position().add(0, 1, 0)).knockback(0).effect(NkEffects.BOUND, 26).silent().noCombo().apply(t);
            ctx.soundAt(t.position(), "suiton.umiwari.te", 1F, 1F);
        });
    }

    /** 閉じた海の激突 */
    private static void crush(JutsuContext ctx, Umi u, int age) {
        for (LivingEntity t : near(ctx, u)) {
            float z = (float) u.z(t.position());
            if (age < shutAt(z, u.me) + MEET - 1 || Math.abs(z - u.me) < SPARE * 0.5F || t.getY() > u.at.y + u.high + 4 || !u.struck.add(t.getId())) continue;
            double x = u.x(t.position());
            Vec3 out = u.s.scale(Math.signum(x == 0 ? 1 : x) * 0.25).add(u.f.scale(0.35));
            Hit.of(ctx).share(1.0F).from(u.p(x, 0, z + 2)).knockback(0).push(out).launch(1.0).heavy().hitstop(5).unblockable().effect(NkEffects.WET, 300).effect(NkEffects.STAGGER, 30).apply(t);
        }
    }
}
