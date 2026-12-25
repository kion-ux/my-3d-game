package dev.kiso.ninkai.client.anim.human;

import dev.kiso.ninkai.client.anim.body.BodyLayer;
import dev.kiso.ninkai.client.anim.body.BodyMoves;
import dev.kiso.ninkai.client.anim.body.Walk;
import dev.kiso.ninkai.combat.clash.Midare;
import dev.kiso.ninkai.client.anim.rig.Pose;
import dev.kiso.ninkai.client.anim.rig.Rig;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.IllagerModel;
import net.minecraft.client.model.PiglinModel;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.monster.AbstractIllager;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.entity.monster.ZombifiedPiglin;
import net.minecraft.world.entity.monster.piglin.AbstractPiglin;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * バニラの人型の敵に、肘と膝の曲げ・体の重さ・足の接地を足す（docs/MOTION.md 1-5）。
 * 模型の角度が全部決まった後に手を加え、描き終えたら元の値へ戻すので、ほかの仕組みには何も残らない。
 */
public final class VanillaMobs {
    private static final Set<EntityType<?>> TYPES = Set.of(EntityType.ZOMBIE, EntityType.HUSK, EntityType.DROWNED, EntityType.ZOMBIE_VILLAGER, EntityType.SKELETON, EntityType.STRAY, EntityType.BOGGED,
        EntityType.WITHER_SKELETON, EntityType.PIGLIN, EntityType.PIGLIN_BRUTE, EntityType.ZOMBIFIED_PIGLIN, EntityType.VINDICATOR, EntityType.PILLAGER, EntityType.EVOKER, EntityType.ILLUSIONER);

    private record Saved(ModelPart part, PartPose pose, float sx, float sy, float sz) {}

    private static final List<Saved> SAVED = new ArrayList<>();
    private static final Pose POSE = new Pose();
    private static EntityModel<?> posed;

    private VanillaMobs() {}

    private static boolean ours(EntityModel<?> m) {
        return (!(m instanceof PlayerModel) || m instanceof PiglinModel) && (m instanceof HumanoidModel || m instanceof IllagerModel) && m.getClass().getName().startsWith("net.minecraft.");
    }

    private static Parts parts(EntityModel<?> m) {
        return m instanceof HumanoidModel<?> h ? Parts.of(h) : Parts.of((IllagerModel<?>) m);
    }

    private static void save(Parts p) {
        for (ModelPart x : p.all()) SAVED.add(new Saved(x, x.storePose(), x.xScale, x.yScale, x.zScale));
    }

    private static ModelPart[] over(PlayerModel<?> m) {
        return new ModelPart[] {m.jacket, m.rightSleeve, m.leftSleeve, m.rightPants, m.leftPants};
    }

    private static BodyMoves.Look look(LivingEntity e) {
        return e instanceof Zombie && !(e instanceof ZombifiedPiglin) ? BodyMoves.Look.SHIKABANE : BodyMoves.Look.HEI;
    }

    /** 倒れる動きをこちらで見せる相手か。横倒しの代わりに {@link #begin} が最期の姿を作る */
    public static boolean falls(LivingEntity e, EntityModel<?> model) {
        if (e.deathTime <= 0 || !AnimWorld.inWorld() || !BodyMoves.collapses(e)) return false;
        return e instanceof net.minecraft.client.player.AbstractClientPlayer ? model instanceof PlayerModel : TYPES.contains(e.getType()) && ours(model) && BodyLayer.mobs();
    }

    /** 腕がバニラの決まった形（術・喜び・品定め・踊り）を取っている */
    private static boolean posing(LivingEntity e) {
        if (e instanceof AbstractIllager i) return switch (i.getArmPose()) {
            case SPELLCASTING, CELEBRATING, CROSSBOW_CHARGE, CROSSBOW_HOLD, BOW_AND_ARROW -> true;
            default -> false;
        };
        return e instanceof AbstractPiglin p && switch (p.getArmPose()) {
            case ADMIRING_ITEM, DANCING, CROSSBOW_CHARGE, CROSSBOW_HOLD -> true;
            default -> false;
        };
    }

    /** {@code setupAnim} の直後 */
    public static void begin(LivingEntity e, EntityModel<?> model) {
        if (!TYPES.contains(e.getType()) || !ours(model) || !AnimWorld.inWorld() || e.deathTime > 0 && !falls(e, model)) return;
        HumanAnimator anim = HumanAnimator.peek(e);
        boolean engaged = Midare.engaged(e), physics = BodyLayer.mobs() && BodyLayer.wanted(e);
        if (engaged && anim == null) anim = HumanAnimator.of(e);
        boolean acting = engaged || anim != null && anim.acting();
        if (!physics && !acting) return;
        float partial = Minecraft.getInstance().getTimer().getGameTimeDeltaPartialTick(true);
        Parts parts = parts(model);
        save(parts);
        if (model instanceof PlayerModel<?> o) for (ModelPart x : over(o)) SAVED.add(new Saved(x, x.storePose(), x.xScale, x.yScale, x.zScale));
        posed = model;
        Pose p = POSE;
        PlayerPoser.base(parts, false, p);
        Vector3f chest0 = new Vector3f(p.wpos[Rig.CHEST]);
        Quaternionf chestQ = new Quaternionf(p.wrot[Rig.CHEST]);
        float arms = BodyLayer.aiming(e) || posing(e) ? 0F : 1F, k = physics ? Math.min(1F, dev.kiso.ninkai.client.anim.body.BodyConfig.strength()) : 0F;
        BodyMoves mv = BodyMoves.use(e, look(e), false);
        if (acting) anim.base(p);
        boolean dead = e.deathTime > 0 && mv.dying(e, p);
        if (!dead) {
            mv.gait(e, p, partial, k, arms);
            mv.over(e, p, partial, k, arms);
            float mov = mv.moving(partial) * k;
            float act = acting ? anim.foe(e, p, engaged, mov) : 0F;
            mv.weapon(e, p, partial, k * (1F - Math.min(1F, act)));
            mv.react(e, p, partial, k);
            BodyLayer.Mix m = BodyLayer.MIX.clear();
            m.partial = partial;
            m.walk = mov;
            if (!physics) m.strength = 0F;
            m.fly = mv.airborne(partial) * k;
            m.busy = Math.max(Math.max(act, mv.landing() * 0.7F), mv.striking(partial) * 0.85F * k);
            m.headYaw = HumanAnimator.headYaw(e, partial);
            BodyLayer.apply(p, e, m);
        }
        PlayerPoser.apply(parts, p);
        if (parts.hat() != null) parts.hat().copyFrom(parts.head());
        if (model instanceof PlayerModel<?> o) { // ピグリンの服
            ModelPart[] outer = over(o), inner = {parts.body(), parts.rightArm(), parts.leftArm(), parts.rightLeg(), parts.leftLeg()};
            for (int i = 0; i < outer.length; i++) outer[i].copyFrom(inner[i]);
        }
        if (parts.crossed() != null) { // 組んだ腕は胸に付いていく
            ModelPart c = parts.crossed();
            Quaternionf d = p.wrot[Rig.CHEST].mul(chestQ.conjugate(), new Quaternionf());
            Vector3f v = new Vector3f(-c.x, 24F - c.y, c.z).sub(chest0);
            d.transform(v).add(p.wpos[Rig.CHEST]);
            PlayerPoser.write(c, d.mul(new Quaternionf().rotationZYX(c.zRot, -c.yRot, -c.xRot)), v, new Vector3f(1));
        }
        PlayerPoser.mob(p);
    }

    /** 重ね着の模型（ドラウンドの外皮・ストレイの衣）へ、本体の姿勢を写す */
    public static void copy(EntityModel<?> from, EntityModel<?> to) {
        if (posed == null || from != posed || !(to instanceof HumanoidModel<?> h)) return;
        Parts a = parts(from), b = Parts.of(h);
        save(b);
        ModelPart[] x = a.all(), y = b.all();
        for (int i = 0; i < Math.min(x.length, y.length); i++) y[i].copyFrom(x[i]);
    }

    /** 描き終えた */
    public static void end() {
        if (SAVED.isEmpty()) return;
        for (Saved s : SAVED) {
            s.part.loadPose(s.pose);
            s.part.xScale = s.sx;
            s.part.yScale = s.sy;
            s.part.zScale = s.sz;
            ((Bendable) (Object) s.part).ninkai$bend(null);
        }
        SAVED.clear();
        posed = null;
        PlayerPoser.end();
    }
}
