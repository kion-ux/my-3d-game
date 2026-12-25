package dev.kiso.ninkai.client.combat.clash;

import dev.kiso.ninkai.anim.AnimPayload;
import dev.kiso.ninkai.client.anim.AnimDispatch;
import dev.kiso.ninkai.client.camera.CutList;
import dev.kiso.ninkai.combat.clash.KimePair;
import dev.kiso.ninkai.combat.clash.KimetePayload;
import dev.kiso.ninkai.combat.clash.KimeteScene;
import dev.kiso.ninkai.jutsu.JutsuRank;
import dev.kiso.ninkai.util.NkId;
import java.util.ArrayList;
import java.util.List;
import javax.annotation.Nullable;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.MovementInputUpdateEvent;
import net.neoforged.neoforge.client.event.RenderLivingEvent;

/**
 * 決め手のクライアント側。二人のクリップを同じ瞬間に始め、{@link KimeteScene} の道筋の上へ体を置いて描く。
 * 相手の実体は通信のぶん遅れて動くので、描く場所だけを道筋へ合わせ直す。自分の体は自分で道筋を歩く。
 */
public final class KimeteClient {
    private static final class Live {
        final KimeteScene scene;
        final LivingEntity who, foe;
        int age;

        Live(KimeteScene scene, LivingEntity who, LivingEntity foe) {
            this.scene = scene;
            this.who = who;
            this.foe = foe;
        }

        float time(float partial) {
            return Math.max(0, age + partial);
        }
    }

    private record Kept(LivingEntity e, float body, float bodyO, float head, float headO, float x, float xO, int death, int hurt) {}

    private static final List<Live> LIVE = new ArrayList<>();
    /** 一人称で、目から相手の胸までの短さの限り */
    private static final double ROOM = 1.6;
    @Nullable private static Kept kept;

    private KimeteClient() {}

    static void init(IEventBus bus) {
        bus.addListener(ClientTickEvent.Post.class, e -> tick());
        bus.addListener(RenderLivingEvent.Pre.class, KimeteClient::before);
        bus.addListener(RenderLivingEvent.Post.class, e -> after());
        bus.addListener(MovementInputUpdateEvent.class, e -> {
            if (of(e.getEntity()) == null) return;
            var in = e.getInput();
            in.forwardImpulse = in.leftImpulse = 0;
            in.jumping = in.shiftKeyDown = false;
        });
    }

    static void clear() {
        LIVE.clear();
        kept = null;
    }

    @Nullable
    private static Live of(Entity e) {
        for (Live l : LIVE) if (l.who == e || l.foe == e) return l;
        return null;
    }

    /** 決め手の中にいるか */
    public static boolean inside(Entity e) {
        return of(e) != null;
    }

    public static void handle(KimetePayload p) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;
        Entity a = mc.level.getEntity(p.who()), v = mc.level.getEntity(p.foe());
        LIVE.removeIf(l -> l.who == a || l.foe == v);
        KimePair pair = KimePair.get(p.pair());
        if (pair == null || !(a instanceof LivingEntity who) || !(v instanceof LivingEntity foe)) return;
        Live l = new Live(new KimeteScene(pair, who, foe, p.origin(), p.yaw(), p.start()), who, foe);
        LIVE.add(l);
        dev.kiso.ninkai.client.combat.melee.MeleeTrails.stop(who);
        dev.kiso.ninkai.client.combat.melee.MeleeTrails.stop(foe);
        AnimDispatch.handle(new AnimPayload(who.getId(), NkId.of("kime_" + pair.id + "_a"), 1F, false));
        if (pair.victim) AnimDispatch.handle(new AnimPayload(foe.getId(), NkId.of("kime_" + pair.id + "_v"), 1F, false));
        if (who == mc.player) film(l, who);
    }

    private static float partial() {
        return Minecraft.getInstance().getTimer().getGameTimeDeltaPartialTick(true);
    }

    /** 三人称は構図を割り、一人称は目が相手を追う */
    private static void film(Live l, LivingEntity me) {
        KimeteScene s = l.scene;
        KimePair pair = s.pair;
        CutList cuts = CutList.of(me, JutsuRank.A);
        for (KimePair.Shot c : pair.shots) {
            cuts.cut(c.ticks()).from(() -> s.world(c.from())).to(() -> s.world(c.to())).look(() -> s.world(c.look())).lookTo(() -> s.world(c.lookTo())).fov(c.fov0(), c.fov1()).roll(c.roll0(), c.roll1());
        }
        cuts.gaze(0, 4, () -> gaze(l), 1F);
        cuts.gaze(pair.length - 7, 7, null, 0F);
        cuts.play();
    }

    private static Vec3 gaze(Live l) {
        Vec3 c = l.scene.eyes(l.time(partial()));
        // 倒れた相手を真下に見下ろしすぎない
        Vec3 eye = l.who.getEyePosition(partial());
        double far = c.subtract(eye).horizontalDistance();
        Vec3 out = far < 0.9 ? c.add(Vec3.directionFromRotation(0, l.scene.whoYaw(l.time(partial()))).scale(0.9 - far)) : c;
        return new Vec3(out.x, Math.max(out.y, eye.y - Math.max(0.9, far) * 0.95), out.z);
    }

    private static void tick() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.isPaused()) return;
        for (int i = LIVE.size() - 1; i >= 0; i--) {
            Live l = LIVE.get(i);
            l.age++;
            if (l.age > l.scene.pair.length || l.who.isRemoved() || l.who.level() != mc.level) {
                LIVE.remove(i);
                continue;
            }
            LocalPlayer me = mc.player;
            if (me == null) continue;
            if (l.who == me) carry(me, l.scene.who(l.age));
            else if (l.foe == me && me.isAlive()) carry(me, l.scene.foe(l.age));
            // 終わりに視線が戻る先を、今の相手のほうへ向けておく
            if (l.who == me && l.age == 3) {
                Vec3 to = l.scene.foe(l.scene.pair.length).subtract(l.scene.who(l.scene.pair.length));
                if (to.horizontalDistanceSqr() > 0.04) {
                    float yaw = (float) (Mth.atan2(-to.x, to.z) * Mth.RAD_TO_DEG);
                    yaw = me.getYRot() + Mth.wrapDegrees(yaw - me.getYRot());
                    me.setYRot(yaw);
                    me.yRotO = yaw;
                    me.setXRot(18);
                    me.xRotO = 18;
                }
            }
        }
    }

    private static void carry(LocalPlayer me, Vec3 to) {
        me.setPos(to);
        me.setDeltaMovement(Vec3.ZERO);
        me.resetFallDistance();
    }

    // ------------------------------------------------------------ 描く場所を合わせる

    private static void before(RenderLivingEvent.Pre<?, ?> e) {
        after();
        LivingEntity x = e.getEntity();
        Live l = of(x);
        if (l == null || !dev.kiso.ninkai.client.anim.human.AnimWorld.inWorld()) return;
        boolean victim = l.foe == x;
        float p = e.getPartialTick(), t = l.time(p);
        if (victim && !l.scene.pair.victim) {
            crush(e, x, l, t);
            return;
        }
        Vec3 want = victim ? l.scene.foe(t) : l.scene.who(t);
        Vec3 is = new Vec3(Mth.lerp(p, x.xOld, x.getX()), Mth.lerp(p, x.yOld, x.getY()), Mth.lerp(p, x.zOld, x.getZ()));
        // 始まりの数tickは、見えていた所から寄せる
        Vec3 off = want.subtract(is).scale(victim || x == Minecraft.getInstance().player ? 1 : Mth.clamp(t / 3, 0, 1));
        if (victim) off = off.add(room(l, t, p));
        if (off.lengthSqr() < 36) e.getPoseStack().translate(off.x, off.y, off.z);
        kept = new Kept(x, x.yBodyRot, x.yBodyRotO, x.yHeadRot, x.yHeadRotO, x.getXRot(), x.xRotO, x.deathTime, x.hurtTime);
        float yaw = victim ? l.scene.foeYaw(t) : l.scene.whoYaw(t);
        if (t < 4) yaw = Mth.rotLerp(t / 4, Mth.rotLerp(p, x.yBodyRotO, x.yBodyRot), yaw);
        x.yBodyRot = x.yBodyRotO = x.yHeadRot = x.yHeadRotO = yaw;
        x.setXRot(0);
        x.xRotO = 0;
        // 倒れ方は動きが持っている。バニラの横倒しと赤い色は使わない
        if (victim) x.deathTime = x.hurtTime = 0;
    }

    /** 一人称では、組み付いた相手の体が目を塞がないよう、胸が腕一本ぶん先に見える所まで離して描く */
    private static Vec3 room(Live l, float t, float partial) {
        Minecraft mc = Minecraft.getInstance();
        if (l.who != mc.getCameraEntity() || !mc.options.getCameraType().isFirstPerson()) return Vec3.ZERO;
        Vec3 look = l.who.getViewVector(partial), eye = l.who.getEyePosition(partial);
        double far = l.scene.chest(t).distanceTo(eye);
        if (far >= ROOM) return Vec3.ZERO;
        // 目の向いている先へ離す。投げられて頭の上を越える間も、視界の中を通る。床へは押し込まない
        Vec3 off = look.scale((ROOM - far) * KimeFx.ease(t / 4));
        return new Vec3(off.x, Math.max(off.y, 0), off.z);
    }

    /** 人の形でない相手は、踏み込みの重さで潰れたまま墨になる。バニラの赤い色と横倒しは使わない */
    private static void crush(RenderLivingEvent.Pre<?, ?> e, LivingEntity x, Live l, float t) {
        kept = new Kept(x, x.yBodyRot, x.yBodyRotO, x.yHeadRot, x.yHeadRotO, x.getXRot(), x.xRotO, x.deathTime, x.hurtTime);
        x.deathTime = x.hurtTime = 0;
        float k = t - l.scene.pair.hit;
        if (k <= 0) return;
        float down = 1 - (float) Math.exp(-k * 1.1F);
        // 倒れない相手は、沈んでから戻る
        if (x.isAlive() && kept.death == 0) down *= 1 - KimeFx.ease((k - l.scene.pair.slow - 3) / 6F);
        e.getPoseStack().scale(1 + 0.14F * down, 1 - 0.42F * down, 1 + 0.14F * down);
    }

    private static void after() {
        Kept k = kept;
        if (k == null) return;
        kept = null;
        k.e.yBodyRot = k.body;
        k.e.yBodyRotO = k.bodyO;
        k.e.yHeadRot = k.head;
        k.e.yHeadRotO = k.headO;
        k.e.setXRot(k.x);
        k.e.xRotO = k.xO;
        k.e.deathTime = k.death;
        k.e.hurtTime = k.hurt;
    }
}
