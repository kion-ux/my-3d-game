package dev.kiso.ninkai.jutsu.pack.teiban;

import dev.kiso.ninkai.combat.Boss;
import dev.kiso.ninkai.combat.WorldLeftovers;
import dev.kiso.ninkai.core.event.JutsuCastEvent;
import dev.kiso.ninkai.entity.Shinobi;
import dev.kiso.ninkai.fx.Fx;
import dev.kiso.ninkai.jutsu.Jutsu;
import dev.kiso.ninkai.jutsu.JutsuContext;
import dev.kiso.ninkai.sound.NkSounds;
import dev.kiso.ninkai.util.NkId;
import java.util.Map;
import java.util.WeakHashMap;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.living.LivingChangeTargetEvent;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;

/**
 * 忍法・変化「狸の葉」: 柿の葉を額にのせてとんぼを切り、狙った生き物や置き物に化ける。何も狙っていなければ茶釜。
 * 背丈も当たりもその物になる。敵は獲物を見失い、じっとしていれば目の前を通っても気づかない。
 * 走る・置き物のまま動く・尾を長く見られる と見破られる。気づいていない相手への最初の一打は倍になり、そこで変化は解ける。
 */
public final class Henge extends Jutsu {
    /** 化ける瞬間（発動からの tick） */
    public static final int PON = 12;
    private static final double TODOKU = 24;
    private static final ResourceLocation ASHI = NkId.of("henge_ashi");
    /** 化けている者（サーバーだけ） */
    private static final Map<LivingEntity, Bake> BAKE = WorldLeftovers.track(new WeakHashMap<>());

    private static final class Bake {
        final Sugata.Katachi katachi;
        @Nullable Vec3 mae;
        /** 見破られている残り / 尾を見られた長さ / 化けてからの tick / 動き続けている tick（打ち込みの一歩では気づかれない） */
        int barero, shippo, tatta = -1, ugoki;
        boolean toku;

        Bake(Sugata.Katachi k) {
            katachi = k;
        }

        /** この相手に正体が見えるか */
        boolean mieru(LivingEntity seer, LivingEntity who) {
            if (tatta < 0 || barero > 0 || Boss.is(seer)) return true;
            double d = seer.distanceToSqr(who);
            return (who.isSprinting() && d < 64 || ugoki > 8 && katachi.shurui() != Sugata.Shurui.IKIMONO && d < 81) && seer.hasLineOfSight(who);
        }
    }

    public Henge(Properties p) {
        super(p);
        NeoForge.EVENT_BUS.addListener(LivingChangeTargetEvent.class, e -> {
            LivingEntity who = e.getNewAboutToBeSetTarget();
            Bake b = who == null ? null : BAKE.get(who);
            if (b != null && !b.mieru(e.getEntity(), who)) e.setCanceled(true);
        });
        NeoForge.EVENT_BUS.addListener(EventPriority.HIGH, LivingIncomingDamageEvent.class, Henge::fuiuchi);
        NeoForge.EVENT_BUS.addListener(LivingDamageEvent.Post.class, e -> {
            Bake b = BAKE.get(e.getEntity());
            if (b != null && b.tatta >= 0) b.toku = true;
        });
        NeoForge.EVENT_BUS.addListener(JutsuCastEvent.Pre.class, e -> {
            Bake b = BAKE.get(e.caster());
            if (b != null && !(e.jutsu() instanceof Henge)) b.toku = true;
        });
    }

    /** 気づいていない相手への一打は倍。打てば必ず解ける */
    private static void fuiuchi(LivingIncomingDamageEvent e) {
        if (!(e.getSource().getEntity() instanceof LivingEntity who) || who == e.getEntity()) return;
        Bake b = BAKE.get(who);
        if (b == null || b.tatta < 0 || b.toku) return;
        b.toku = true;
        if (e.getEntity() instanceof Mob m && m.getTarget() == who || e.getEntity() instanceof Player) return;
        e.setAmount(e.getAmount() * 2);
        Fx.on(e.getEntity(), "ninpo/henge/fuiuchi").pos(e.getEntity().getBoundingBox().getCenter()).dir(e.getEntity().position().subtract(who.position())).send();
        if (who.level() instanceof ServerLevel l) NkSounds.play(l, e.getEntity().position(), "ninpo.henge.fuiuchi", 1.2F, 1F);
    }

    // ------------------------------------------------------------ 何に化けるか

    @Override
    public boolean canCast(JutsuContext ctx) {
        LivingEntity me = ctx.caster;
        if (me.isPassenger()) return ctx.fail(Component.translatable("jutsu.ninkai.ninpo.henge.norimono"));
        if (!(me instanceof ServerPlayer)) return true;
        LivingEntity e = mato(me);
        if (e instanceof Player) return ctx.fail(Component.translatable("jutsu.ninkai.ninpo.henge.hito"));
        Sugata.Katachi k = erabu(ctx);
        if (k.w() > 3.2F || k.h() > 4.2F || e != null && (Boss.is(e) || e.getType() == EntityType.ENDER_DRAGON)) return ctx.fail(Component.translatable("jutsu.ninkai.ninpo.henge.ookii"));
        double r = k.w() / 2 - 0.05;
        if (!ctx.level.noBlockCollision(me, new AABB(me.getX() - r, me.getY() + 0.05, me.getZ() - r, me.getX() + r, me.getY() + k.h() - 0.05, me.getZ() + r)))
            return ctx.fail(Component.translatable("jutsu.ninkai.ninpo.henge.semai"));
        return true;
    }

    @Nullable
    private static LivingEntity mato(LivingEntity me) {
        Vec3 from = me.getEyePosition(), to = from.add(me.getLookAngle().scale(TODOKU));
        HitResult wall = me.level().clip(new ClipContext(from, to, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, me));
        EntityHitResult r = ProjectileUtil.getEntityHitResult(me.level(), me, from, wall.getLocation(), new AABB(from, wall.getLocation()).inflate(1.5), e -> e instanceof LivingEntity && e.isAlive() && !e.isSpectator() && !e.isInvisible(), 0.35F);
        return r == null ? null : (LivingEntity) r.getEntity();
    }

    private static Sugata.Katachi erabu(JutsuContext ctx) {
        LivingEntity me = ctx.caster;
        if (!(me instanceof Player)) return Sugata.Katachi.kama();
        LivingEntity e = mato(me);
        if (e != null) {
            // 化けている相手を写せば、その借り物の姿になる
            Sugata.Katachi k = Sugata.of(e);
            return k != null ? k : Sugata.Katachi.ikimono(e);
        }
        Vec3 from = me.getEyePosition();
        BlockHitResult r = me.level().clip(new ClipContext(from, from.add(me.getLookAngle().scale(TODOKU)), ClipContext.Block.OUTLINE, ClipContext.Fluid.NONE, me));
        if (r.getType() == HitResult.Type.MISS) return Sugata.Katachi.kama();
        BlockPos p = r.getBlockPos();
        BlockState s = me.level().getBlockState(p);
        if (s.isAir() || s.getRenderShape() == RenderShape.INVISIBLE) return Sugata.Katachi.kama();
        VoxelShape v = s.getShape(me.level(), p);
        if (v.isEmpty()) return Sugata.Katachi.block(s, 0.6F, 0.6F);
        AABB b = v.bounds();
        return Sugata.Katachi.block(s, (float) Math.clamp(Math.max(b.getXsize(), b.getZsize()), 0.3, 1.0) * 0.98F, (float) Math.clamp(b.maxY, 0.2, 1.5) * 0.99F);
    }

    // ------------------------------------------------------------ 流れ

    @Override
    public void toggleOn(JutsuContext ctx) {
        LivingEntity me = ctx.caster;
        Bake b = new Bake(erabu(ctx));
        BAKE.put(me, b);
        ctx.fxOn("happa").send();
        ctx.sound("ninpo.henge.happa", 0.8F, 1F);
        ctx.later(PON, () -> {
            if (BAKE.get(me) != b || b.toku) return;
            b.tatta = 0;
            Sugata.set(me, b.katachi);
            ashi(me, b.katachi);
            if (!(me instanceof Player)) me.setInvisible(true);
            ctx.sound("ninpo.henge.pon", 1.2F, b.katachi.h() > 2 ? 0.86F : b.katachi.h() < 0.8F ? 1.16F : 1F);
            // 追っていた者は、目の前で獲物を見失う
            for (Mob m : ctx.level.getEntitiesOfClass(Mob.class, me.getBoundingBox().inflate(40), m -> m.isAlive() && m.getTarget() == me && !Boss.is(m))) {
                m.setTarget(null);
                m.setLastHurtByMob(null);
                m.getBrain().eraseMemory(MemoryModuleType.ATTACK_TARGET);
                m.getNavigation().stop();
                ctx.fxOn(m, "miushinau").send();
            }
        });
    }

    /** 足の速さも借り物に合わせる。置き物は、にじり寄る速さ */
    private static void ashi(LivingEntity me, Sugata.Katachi k) {
        AttributeInstance a = me.getAttribute(Attributes.MOVEMENT_SPEED);
        if (a == null) return;
        double v = -0.45;
        if (k.type() != null) {
            @SuppressWarnings("unchecked") EntityType<? extends LivingEntity> t = (EntityType<? extends LivingEntity>) k.type();
            var of = net.minecraft.world.entity.ai.attributes.DefaultAttributes.hasSupplier(t) ? net.minecraft.world.entity.ai.attributes.DefaultAttributes.getSupplier(t) : null;
            v = of == null || !of.hasAttribute(Attributes.MOVEMENT_SPEED) ? 0 : Math.clamp(of.getBaseValue(Attributes.MOVEMENT_SPEED) / 0.25 - 1, -0.35, 0.25);
        }
        a.addOrUpdateTransientModifier(new AttributeModifier(ASHI, v, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));
    }

    @Override
    public void toggleTick(JutsuContext ctx) {
        LivingEntity me = ctx.caster;
        Bake b = BAKE.get(me);
        if (b == null || b.toku) {
            ctx.endToggle();
            return;
        }
        if (b.tatta < 0) return;
        b.tatta++;
        Vec3 now = me.position();
        b.ugoki = b.mae != null && now.subtract(b.mae).horizontalDistanceSqr() > 0.0009 ? b.ugoki + 1 : 0;
        b.mae = now;
        if (b.barero > 0) b.barero--;
        // 羽のある物は、ふわりと落ちる
        if (hane(b.katachi.type())) me.fallDistance = 0;
        // 忍びは、尻からのぞく尾を見とがめる
        if (b.tatta % 10 == 0 && b.barero == 0) {
            boolean miru = false;
            for (Shinobi s : ctx.level.getEntitiesOfClass(Shinobi.class, me.getBoundingBox().inflate(3.4), s -> s.isAlive() && ctx.isEnemy(s) && s.hasLineOfSight(me)))
                miru |= s.position().subtract(now).normalize().dot(Vec3.directionFromRotation(0, me.yBodyRot)) < 0.2;
            b.shippo = miru ? b.shippo + 1 : Math.max(0, b.shippo - 1);
            if (b.shippo >= 5) {
                b.barero = 120;
                b.shippo = 0;
                ctx.fxOn("bareta").send();
                ctx.sound("ninpo.henge.bareta", 1F, 1F);
            }
        }
        if (!(me instanceof Player) && b.tatta > 60) ctx.endToggle();
    }

    /** 羽ばたいて、ゆっくり落ちる生き物か */
    public static boolean hane(@Nullable EntityType<?> t) {
        return t == EntityType.CHICKEN || t == EntityType.BAT || t == EntityType.PARROT || t == EntityType.BEE || t == EntityType.PHANTOM || t == EntityType.ALLAY || t == EntityType.VEX;
    }

    @Override
    public void toggleOff(JutsuContext ctx) {
        LivingEntity me = ctx.caster;
        Bake b = BAKE.remove(me);
        AttributeInstance a = me.getAttribute(Attributes.MOVEMENT_SPEED);
        if (a != null) a.removeModifier(ASHI);
        if (b == null || Sugata.of(me) == null) return;
        Sugata.set(me, null);
        if (!(me instanceof Player)) me.setInvisible(false);
        if (ctx.aborted()) return;
        ctx.anim("jutsu_henge_toku");
        ctx.sound("ninpo.henge.toku", 1.1F, 1F);
    }
}
