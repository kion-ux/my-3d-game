package dev.kiso.ninkai.jutsu.pack.doton;

import dev.kiso.ninkai.anim.NkAnim;
import dev.kiso.ninkai.combat.Element;
import dev.kiso.ninkai.combat.HitEvent;
import dev.kiso.ninkai.combat.effect.NkEffects;
import dev.kiso.ninkai.combat.entity.JutsuEntity;
import dev.kiso.ninkai.combat.entity.JutsuZone;
import dev.kiso.ninkai.combat.terrain.Terrain;
import dev.kiso.ninkai.jutsu.Jutsu;
import dev.kiso.ninkai.jutsu.JutsuContext;
import dev.kiso.ninkai.util.NkId;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.BaseFireBlock;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;

/**
 * 土遁・泥沼: 地面を渦巻く泥に変える。中の敵は渦に流されながらゆっくり沈み、やがて足が抜けなくなる。渦の底では大鯰が口を開けて待つ。
 * 8秒後、鯰は寄ってきた者を呑んで吐き出す。
 * 火の術・炎・溶岩が触れると泥は素焼きに変わり、中の者は胸まで固められて何もできなくなる。固まった土は最後に砕け散る。
 */
public final class Doronuma extends Jutsu {
    public static final float RADIUS = 5F;
    /** 地面が本当に掘れる深さと半径（縁は1段、芯は2段落ちる）。敵はこの中へ沈む */
    public static final double DEEP = 2.6, BOWL = 5.3;
    /** 泥の面は、まわりの地面よりこれだけ低い */
    public static final double LEVEL = 0.26;
    public static final int LIFE = 160;
    /** 焼き固まってから砕けるまで */
    public static final int BAKED = 90;
    /** 足が抜けなくなるまで */
    private static final int STUCK = 46;
    /** 1tickに沈む深さ */
    private static final double SINK = 0.034;
    private static final String CLIP = "doro_mogaku";
    private static final ResourceLocation MIRE = NkId.of("doton/doronuma/mire");

    public Doronuma(Properties p) {
        super(p);
        NeoForge.EVENT_BUS.addListener(HitEvent.Post.class, Doronuma::fireHit);
    }

    /** 沼1つぶんの覚え */
    private static final class Pool {
        final Map<Integer, Integer> sunk = new HashMap<>();
        boolean baked, ignite;
    }

    @Override
    public void execute(JutsuContext ctx) {
        // 狙った相手がいれば、その足元を渦の芯にする
        LivingEntity prey = ctx.target(20, 9);
        Vec3 at = prey != null ? ctx.ground(prey.position(), 0.6, 4) : null;
        if (at == null) at = ctx.aimGround(20);
        if (at == null || ctx.level.getFluidState(BlockPos.containing(at.add(0, 0.3, 0))).isSource()) {
            ctx.fizzle(Component.translatable("jutsu.ninkai.doton.doronuma.noground"));
            return;
        }
        Vec3 from = ctx.groundOr(ctx.caster.position().add(ctx.forward().scale(0.9)).add(0, 0.4, 0), 1, 2);
        int run = Mth.clamp((int) (from.distanceTo(at) / 2.4), 2, 7);
        ctx.fx("call", from).entity(ctx.caster).dir(at.subtract(from).normalize()).target(at).params(run).send();
        ctx.soundAt(from, "doton.doronuma.cast", 1.1F, 1F);
        Vec3 core = at;
        ctx.later(run, () -> {
            Pool pool = new Pool();
            JutsuZone.make(ctx, "doton/doronuma/mire").cylinder(RADIUS, 2.4F).grow(0.2F, 10).life(LIFE).fade(24).param(0).data(pool)
                .onTick(z -> tick(ctx, z, pool)).onEnd(z -> end(ctx, z, pool)).place(core.add(0, 0.02, 0));
            // 柔らかい地面だけが溶ける。石畳や床の上では、表面を流れる泥になる
            Terrain.by(ctx).strength(1.5F).noRim().debris(0, 0).lasting(LIFE + 50).spreadSpeed(0.8).crater(core, BOWL, DEEP);
            ctx.soundAt(core, "doton.doronuma.open", 1.4F, 1F);
        });
    }

    private static void tick(JutsuContext ctx, JutsuZone z, Pool pool) {
        int age = z.age();
        if (pool.baked) {
            for (LivingEntity t : ctx.enemies(z.position(), RADIUS - 0.6)) if (caught(z, t) && (!(t instanceof Player) || age % 2 == 0)) {
                boolean up = !t.onGround() && t.getY() < z.getY() - LEVEL; // 焼き固まった土に胸で支えられている
                t.setDeltaMovement(0, up ? 0 : Math.min(0, t.getDeltaMovement().y), 0);
                t.hurtMarked = true;
            }
            return;
        }
        if (age > 8 && (pool.ignite || age % 4 == 0 && heated(z))) {
            bake(ctx, z, pool);
            return;
        }
        Vec3 c = z.position();
        float r = z.radius();
        for (LivingEntity t : z.inside()) {
            if (!caught(z, t)) continue;
            int in = pool.sunk.merge(t.getId(), 1, Integer::sum);
            double x = t.getX() - c.x, zz = t.getZ() - c.z, d = Math.max(0.2, Math.sqrt(x * x + zz * zz)), deep = Math.min(1, in / (double) STUCK);
            // 渦に流され、芯へ寄せられる。胸まで沈んだら、もう沈まない
            double spin = 0.045 + 0.05 * (1 - d / r), in2 = (1.35 - d) * 0.040, mud = c.y - LEVEL, down = mud - t.getY();
            boolean held = !t.onGround() && down > -0.4 && t.level().getBlockState(BlockPos.containing(t.getX(), c.y - 0.5, t.getZ())).getCollisionShape(t.level(), t.blockPosition()).isEmpty();
            double fall = !held ? Math.min(t.getDeltaMovement().y, 0) - 0.02 : down < t.getBbHeight() * 0.66 ? -SINK : 0;
            Vec3 v = new Vec3(-zz / d * spin + x / d * in2, fall, x / d * spin + zz / d * in2);
            if (!(t instanceof Player)) {
                t.setDeltaMovement(v);
                t.hurtMarked = true;
            } else {
                if (held && age % 5 == 0) t.addEffect(new MobEffectInstance(MobEffects.SLOW_FALLING, 10, 0, false, false, false), ctx.caster);
                if (age % 4 == 0) {
                    t.setDeltaMovement(t.getDeltaMovement().multiply(0.4, 0, 0.4).add(v.x * 1.5, held ? -SINK : t.getDeltaMovement().y * 0.4 + v.y, v.z * 1.5));
                    t.hurtMarked = true;
                }
            }
            t.resetFallDistance();
            if (in == 14 && !(t instanceof Player)) NkAnim.play(t, CLIP); // 腕だけが泥の上でもがく
            if (age % 5 == 0) t.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 12, 1 + (int) (deep * 3), false, false, false), ctx.caster);
            if (in == STUCK) {
                NkEffects.apply(t, NkEffects.BOUND, Math.max(20, z.life() - age), ctx.caster);
                ctx.soundAt(t.position(), "doton.doronuma.gulp", 0.8F, 1.15F);
            }
            if (in % 40 == 10) z.hit().share(0.14F).silent().noCombo().apply(t);
        }
    }

    /** 泥に浸かっているか。飛んでいる者・跳び越えている者は捕まらない */
    private static boolean caught(JutsuZone z, LivingEntity t) {
        return t.getY() < z.getY() + 0.7 && !(t instanceof Player p && p.getAbilities().flying);
    }

    // ------------------------------------------------------------ 火で焼き固める

    private static void fireHit(HitEvent.Post e) {
        if (!e.result.landed() || e.hit.element() != Element.FIRE || e.target.level().isClientSide) return;
        for (JutsuEntity j : JutsuEntity.all(e.target.level())) if (j instanceof JutsuZone z && mire(z) && z.position().distanceToSqr(e.target.position()) < RADIUS * RADIUS && z.data instanceof Pool p) p.ignite = true;
    }

    private static boolean mire(JutsuZone z) {
        return MIRE.equals(z.fxKind()) && !z.ending();
    }

    /** 火の術の弾・領域が触れているか、炎や溶岩が面に接しているか */
    private static boolean heated(JutsuZone z) {
        Vec3 c = z.position();
        double r = RADIUS;
        for (JutsuEntity j : JutsuEntity.all(z.level())) if (j != z && !j.ending() && Element.of(j.school()) == Element.FIRE && j.getBoundingBox().inflate(0.4).intersects(c.x - r, c.y - 2, c.z - r, c.x + r, c.y + 1.4, c.z + r)) return true;
        int n = (int) r;
        BlockPos o = BlockPos.containing(c);
        for (BlockPos p : BlockPos.betweenClosed(o.offset(-n, -2, -n), o.offset(n, 1, n))) {
            double x = p.getX() + 0.5 - c.x, y = p.getZ() + 0.5 - c.z;
            if (x * x + y * y > r * r) continue;
            BlockState s = z.level().getBlockState(p);
            if (s.getBlock() instanceof BaseFireBlock || s.getFluidState().is(net.minecraft.tags.FluidTags.LAVA)) return true;
        }
        return false;
    }

    private static void bake(JutsuContext ctx, JutsuZone z, Pool pool) {
        pool.baked = true;
        calm(ctx, pool);
        z.setParam(1);
        int stay = Math.min(BAKED, LIFE + 40 - z.age()); // 地面が元に戻る前に砕ける
        z.setLife(z.age() + stay);
        Vec3 c = z.position();
        for (LivingEntity t : ctx.enemies(c, RADIUS - 0.4)) {
            if (!caught(z, t)) continue;
            z.hit().share(0.4F).noCombo().heavy().apply(t);
            t.removeEffect(NkEffects.BOUND);
            NkEffects.apply(t, NkEffects.STAGGER, stay, ctx.caster);
            t.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, stay, 6, false, false, false), ctx.caster);
            ctx.fxOn(t, "clay").params(stay, (float) Math.max(0, c.y - LEVEL - t.getY())).send();
        }
        ctx.fx("bake", c).scale(RADIUS).send();
        ctx.soundAt(c, "doton.doronuma.bake", 1.5F, 1F);
    }

    /** もがく動きを止める */
    private static void calm(JutsuContext ctx, Pool pool) {
        for (int id : pool.sunk.keySet()) if (ctx.level.getEntity(id) instanceof LivingEntity t) NkAnim.stop(t, CLIP);
    }

    /** 泥のまま: 鯰が呑んで吐き出す。固まった時: 素焼きが砕ける */
    private static void end(JutsuContext ctx, JutsuZone z, Pool pool) {
        Vec3 c = z.position();
        if (pool.baked) {
            ctx.fx("shatter", c).scale(RADIUS).send();
            ctx.soundAt(c, "doton.doronuma.shatter", 1.5F, 1F);
            for (LivingEntity t : ctx.enemies(c, RADIUS)) if (caught(z, t)) z.hit().share(0.6F).from(c.subtract(0, 1, 0)).knockback(0.5).launch(0.55).heavy().apply(t);
            return;
        }
        calm(ctx, pool);
        ctx.fx("spit", c).scale(1).send();
        ctx.soundAt(c, "doton.doronuma.spit", 1.4F, 1F);
        for (LivingEntity t : z.inside()) {
            if (!caught(z, t)) continue;
            boolean near = t.position().subtract(c).horizontalDistance() < 3;
            t.removeEffect(NkEffects.BOUND);
            z.hit().share(near ? 0.55F : 0.2F).from(c).knockback(near ? 0.7 : 0.3).launch(near ? 0.75 : 0.3).apply(t);
        }
    }
}
