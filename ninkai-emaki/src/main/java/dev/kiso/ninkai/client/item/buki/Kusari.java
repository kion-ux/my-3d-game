package dev.kiso.ninkai.client.item.buki;

import dev.kiso.ninkai.client.anim.clip.ClipLibrary;
import dev.kiso.ninkai.client.anim.clip.Clip;
import dev.kiso.ninkai.client.anim.human.HumanAnimator;
import dev.kiso.ninkai.client.fx.Curve;
import dev.kiso.ninkai.client.fx.FxAnchor;
import dev.kiso.ninkai.client.fx.FxContext;
import dev.kiso.ninkai.client.fx.FxDraw;
import dev.kiso.ninkai.client.fx.FxModel;
import dev.kiso.ninkai.client.fx.FxNode;
import dev.kiso.ninkai.client.fx.FxPath;
import dev.kiso.ninkai.client.fx.FxPose;
import dev.kiso.ninkai.client.fx.FxRamp;
import dev.kiso.ninkai.client.fx.FxStyle;
import dev.kiso.ninkai.client.fx.stage.BrushTrail;
import dev.kiso.ninkai.client.model.NkModelInstance;
import dev.kiso.ninkai.fx.FxPayload;
import dev.kiso.ninkai.item.buki.BukiItems;
import dev.kiso.ninkai.util.NkId;
import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.WeakHashMap;
import javax.annotation.Nullable;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * 鎖鎌の生きた鎖。鎌の柄尻から左手へ垂れ、左手から先は分銅の重さで張る。分銅は、いま流れている動きの時刻から場所を決め、
 * 構えている間は拳の先で回り、投げれば伸び、当たれば相手に巻き付き、手繰れば戻る。
 */
final class Kusari {
    private static final Map<LivingEntity, Kusari> ALL = new WeakHashMap<>();
    private static final Map<String, Clip> CLIPS = new HashMap<>();
    private static final double REACH = 5.2, FAR = 9.2;
    private static final FxRamp TETSU = FxRamp.stops(0F, 0x15161A, 0.35F, 0x3A3D44, 0.7F, 0x7C828C, 1F, 0xC4CBD4), HARAI = FxRamp.stops(0F, 0x3C4048, 0.4F, 0x9CA6B2, 0.75F, 0xE6EDF4, 1F, 0xFFFFFF);

    private final LivingEntity who;
    private final FxContext fx;
    private final FxNode node;
    private final FxModel weight = new FxModel("item/fundou");
    /** 分銅の場所（使い手の足元から） */
    private Vec3 at, speed = Vec3.ZERO;
    private float then;
    private double phase, stop;
    private boolean hitting;
    @Nullable private Entity caught;
    private long until;

    private Kusari(LivingEntity who) {
        this.who = who;
        FxContext c = new FxContext(new FxPayload(NkId.of("buki/kusari"), who.position(), new Vec3(0, 0, 1), who.position(), 1F, -1, who.getId(), -1, who.getId(), new float[0]));
        FxStyle iron = FxStyle.tile("noise").uvA(1, 1).calm(0.75F).ramp(TETSU).heat(1.25F).glow(0).bloom(0).lit(1).soft(0).solid(true);
        BrushTrail wake = new BrushTrail(HARAI, 3);
        wake.layer(0).alpha(0.25F);
        fx = c;
        node = c.draw(-1, (d, t, age) -> render(d, iron, wake));
    }

    static void tick() {
        ClientLevel level = Minecraft.getInstance().level;
        if (level == null) {
            ALL.clear();
            return;
        }
        for (LivingEntity e : BukiClient.HELD.keySet().toArray(LivingEntity[]::new)) {
            if (e != null && e.level() == level && holds(e) && !ALL.containsKey(e)) ALL.put(e, new Kusari(e));
        }
        for (Iterator<Kusari> it = ALL.values().iterator(); it.hasNext(); ) {
            Kusari k = it.next();
            if (k.who.level() == level && holds(k.who)) continue;
            k.node.kill();
            it.remove();
        }
    }

    private static boolean holds(LivingEntity e) {
        return e.isAlive() && !e.isRemoved() && e.getMainHandItem().is(BukiItems.KUSARIGAMA.get());
    }

    static boolean live(@Nullable LivingEntity e) {
        return e != null && ALL.containsKey(e);
    }

    /** 手繰りの分銅が巻き付いた相手 */
    static void caught(Entity by, @Nullable Entity target, int ticks) {
        Kusari k = by instanceof LivingEntity l ? ALL.get(l) : null;
        if (k == null || target == null) return;
        k.caught = target;
        k.until = by.level().getGameTime() + ticks;
    }

    static float time(HumanAnimator a, String clip) {
        Clip c = CLIPS.computeIfAbsent(clip, n -> ClipLibrary.get(NkId.of("player/" + n)));
        if (c == null) return Float.NaN;
        Clip now = ClipLibrary.get(c.id);
        if (now != null && now != c) CLIPS.put(clip, c = now); // 読み直された
        return a.clipTime(c);
    }

    // ------------------------------------------------------------ 分銅の行き先

    /** 向き yaw（体の正面から、右回りの度）へ r ブロック */
    private static Vec3 polar(Vec3 f, Vec3 r, double deg, double dist, double y) {
        double a = Math.toRadians(deg);
        return f.scale(Math.cos(a) * dist).add(r.scale(Math.sin(a) * dist)).add(0, y, 0);
    }

    private static float ramp(float t, float a, float b) {
        float x = Mth.clamp((t - a) / (b - a), 0, 1);
        return x * x * (3 - 2 * x);
    }

    /** 足元からの場所。hand=左手（足元から）。返り値の w[0]=ばねの強さ w[1]=張り 0..1 w[2]=勢いよく動いているか */
    private Vec3 aim(Vec3 hand, float now, float partial, float[] w) {
        HumanAnimator a = HumanAnimator.peek(who);
        float yaw = Mth.rotLerp(partial, who.yHeadRotO, who.yHeadRot);
        Vec3 look = who.getViewVector(partial), f = Vec3.directionFromRotation(0, yaw), r = new Vec3(-f.z, 0, f.x);
        int m = who.getMainArm() == HumanoidArm.LEFT ? -1 : 1; // 鎖を持つ手は、利き手の反対
        w[0] = 1.6F;
        w[1] = 1;
        w[2] = 1;
        Vec3 eye = new Vec3(0, who.getEyeHeight() - 0.25, 0);
        if (a != null) {
            float t;
            if (on(t = time(a, "kusari_2"), 3.2F, 11.5F)) return hand.lerp(eye.add(look.scale(stop(t < 4.6F, eye, look, REACH, partial))), t < 5 ? ramp(t, 3.4F, 5.2F) : 1 - ramp(t, 6.6F, 11));
            if (on(t = time(a, "kusari_3"), 2.6F, 11)) return polar(f, r, m * (-125 + 250 * ramp(t, 3.0F, 8.6F)), 1.2 + 3.1 * Mth.sin(ramp(t, 2.6F, 10.4F) * Mth.PI), eye.y - 0.15);
            if (on(t = time(a, "kusari_air2"), 1.2F, 9)) return polar(f, r, m * (-130 + 430 * ramp(t, 1.4F, 8.4F)), 1.0 + 3.0 * Mth.sin(ramp(t, 1.2F, 9) * Mth.PI), eye.y - 0.35);
            if (on(t = time(a, "kusari_dash"), 2.2F, 10.5F)) return polar(f, r, m * (-120 + 240 * ramp(t, 2.6F, 7.6F)), 1.2 + 3.1 * Mth.sin(ramp(t, 2.2F, 9.6F) * Mth.PI), 0.35);
            if (on(t = time(a, "kusari_slam"), 0, 13)) {
                double up = Math.toRadians(150 - 176 * ramp(t, 3.2F, 6.1F));
                return t < 9 ? eye.add(f.scale(Math.cos(up) * 2.7)).add(0, Math.max(Math.sin(up) * 2.7, -eye.y + 0.15), 0) : hand;
            }
            if (on(t = time(a, "kusari_tame"), 2.6F, 19)) {
                boolean held = caught != null && caught.isAlive() && who.level().getGameTime() < until;
                Vec3 end = held ? caught.getPosition(partial).add(0, caught.getBbHeight() * 0.55, 0).subtract(who.getPosition(partial)) : eye.add(look.scale(stop(t < 4.6F, eye, look, FAR, partial)));
                w[0] = 2.6F;
                if (held) return hand.lerp(end, t < 5 ? ramp(t, 3, 5) : 1);
                return hand.lerp(end, t < 5.4F ? ramp(t, 3, 5.2F) : 1 - ramp(t, 9.5F, 16));
            }
            if (!Float.isNaN(time(a, "kusari_tame_hold"))) return spin(hand.add(0, 0.12, 0), f, r, 1.05, 0.78F * m, true, now);
            if (!Float.isNaN(time(a, "kusari_1")) || !Float.isNaN(time(a, "kusari_4")) || !Float.isNaN(time(a, "kusari_age")) || !Float.isNaN(time(a, "kusari_air1"))) {
                w[0] = 0;
                return hand;
            }
            if (a.arms() && !who.isSprinting() && a.stance(partial) > 0.6F) return spin(hand, f, r, 0.52, 0.55F * m, false, now);
        }
        // 垂らしておく
        w[0] = w[2] = 0;
        return hand;
    }

    /** 投げた分銅が止まる所まで: 正面の相手か壁。投げている間だけ測り直す */
    private double stop(boolean flying, Vec3 eye, Vec3 look, double reach, float partial) {
        if (!flying && stop > 0) return stop;
        Vec3 a = who.getPosition(partial).add(eye), b = a.add(look.scale(reach));
        HitResult wall = who.level().clip(new ClipContext(a, b, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, who));
        double best = wall.getType() == HitResult.Type.MISS ? reach : wall.getLocation().distanceTo(a) - 0.1;
        for (LivingEntity e : who.level().getEntitiesOfClass(LivingEntity.class, new AABB(a, b).inflate(1), e -> e != who && e.isPickable() && !e.isSpectator())) {
            Vec3 hit = e.getBoundingBox().inflate(0.35).clip(a, b).orElse(null);
            if (hit != null) best = Math.min(best, hit.distanceTo(a) + 0.35);
        }
        hitting = best < reach - 0.2;
        return stop = Math.max(0.8, best);
    }

    private static boolean on(float t, float a, float b) {
        return t >= a && t < b;
    }

    /** 拳の先で回す。flat=頭上で水平に */
    private Vec3 spin(Vec3 c, Vec3 f, Vec3 r, double radius, float speed, boolean flat, float now) {
        phase += Mth.clamp(now - then, 0, 4) * speed;
        double s = Math.sin(phase), k = Math.cos(phase);
        return flat ? c.add(f.scale(k * radius)).add(r.scale(s * radius)).add(0, 0.10 * s, 0) : c.add(f.scale(k * radius)).add(0, s * radius, 0).add(r.scale(-0.10 * (speed > 0 ? 1 : -1)));
    }

    // ------------------------------------------------------------ 描く

    /** 一人称の手元（視点座標）を、画面の同じ所に見える世界の点へ */
    private static Vec3 out(Vec3 v, Camera cam) {
        double k = Math.tan(Math.toRadians(Minecraft.getInstance().options.fov().get()) / 2) / Math.tan(Math.toRadians(35));
        Vector3f q = new Vector3f((float) (v.x * k), (float) (v.y * k), (float) v.z).rotate(cam.rotation());
        return cam.getPosition().add(q.x, q.y, q.z);
    }

    private static Vec3 in(Vec3 world, Camera cam) {
        Vec3 d = world.subtract(cam.getPosition());
        Vector3f q = new Vector3f((float) d.x, (float) d.y, (float) d.z).rotate(cam.rotation().conjugate(new Quaternionf()));
        return new Vec3(q.x, q.y, q.z);
    }

    private void render(FxDraw d, FxStyle iron, BrushTrail wake) {
        float now = d.time(), dt = Mth.clamp(now - then, 0, 4);
        if (BukiClient.hidden(who) || who.isRemoved()) return;
        boolean own = BukiClient.firstPerson(who);
        Camera cam = Minecraft.getInstance().gameRenderer.getMainCamera();
        Vec3 feet = who.getPosition(d.partial());
        FxPose p = new FxPose();
        if (!FxAnchor.bone(who, who.getMainArm() == HumanoidArm.LEFT ? "hand_r" : "hand_l").resolve(d.partial(), p)) return;
        Vec3 hand = p.view ? out(p.pos(), cam) : p.pos();
        NkModelInstance m = BukiClient.HELD.get(who);
        Vec3 butt = m == null || m.model() == null ? null : m.worldPos("kusari");
        if (butt != null && own) butt = out(in(butt, cam), cam);
        if (butt == null || butt.distanceToSqr(feet) > 25) butt = hand;
        HumanAnimator a = HumanAnimator.peek(who);
        boolean loose = a == null || own && !a.arms();
        if (loose) hand = butt; // 左手が見えていない間は、鎌の柄尻から垂らす

        float[] w = new float[3];
        Vec3 h = hand.subtract(feet), want = aim(h, now, d.partial(), w);
        then = now;
        if (at == null || at.distanceToSqr(h) > 400) at = h.add(0, -0.6, 0);
        if (w[0] > 0) {
            Vec3 next = at.lerp(want, 1 - Math.exp(-dt * w[0]));
            if (dt > 0.01F) speed = next.subtract(at).scale(1 / dt);
            at = next;
        } else {
            // 手の先に鎖の長さで吊られた振り子
            double len = 0.72;
            speed = speed.scale(Math.pow(0.90, dt)).add(0, -0.055 * dt, 0);
            Vec3 next = at.add(speed.scale(dt)), gap = next.subtract(h);
            double l = gap.length();
            if (l > len) next = h.add(gap.scale(Mth.lerp(1 - Math.exp(-dt * 1.4), l, len) / l));
            if (next.y < 0.06) next = new Vec3(next.x, 0.06, next.z);
            if (dt > 0.01F) speed = next.subtract(at).scale(1 / dt);
            at = next;
        }
        Vec3 end = feet.add(at);
        float link = own ? 0.066F : 0.095F;
        // 柄尻から左手まで。たるませる
        if (!loose) {
            double gap = butt.distanceTo(hand);
            string(d, iron, butt, hand, Math.max(0.10, 1.25 - gap) * 0.62, link);
        }
        double gap = hand.distanceTo(end);
        string(d, iron, hand, end, w[0] > 0 ? Math.min(0.25, gap * 0.03) : Math.max(0, 0.75 - gap) * 0.5, link);
        // 投げた分銅が相手や壁に食い込んだ所で火花
        if (hitting && gap > stop * 0.9) {
            hitting = false;
            Vec3 back = hand.subtract(end).normalize();
            fx.emit(FxStyle.spark()).ramp(FxRamp.SPARK).glow(1).bloom(0.7F).at(end).dir(back.add(0, 0.25, 0).normalize(), 55).speed(0.12F, 0.42F).gravity(0.04F).drag(0.88F).life(4, 10).size(0.018F, 0.036F).sizeCurve(Curve.SHRINK).alpha(Curve.ONE).streak(1.4F).burst(9);
        }
        Vec3 dir = end.subtract(hand);
        dir = dir.lengthSqr() < 1.0E-5 ? new Vec3(0, -1, 0) : dir.normalize();
        weight.draw(d.at(end).face(dir.scale(-1)), own && gap < 1.2 ? 0.8F : 1F, weight.plain());
        // 速い分銅は、空に筋を残す
        if (w[2] > 0 && speed.length() > 0.55 && !(own && gap < 1.2)) wake.add(now, end, speed.cross(new Vec3(0, 1, 0)).lengthSqr() < 1.0E-4 ? new Vec3(1, 0, 0) : new Vec3(0, 1, 0), 0.030F);
        else wake.lift();
        wake.draw(d);
    }

    private static void string(FxDraw d, FxStyle iron, Vec3 a, Vec3 b, double sag, float link) {
        FxPath path = new FxPath();
        int n = 10;
        for (int i = 0; i <= n; i++) {
            double u = i / (double) n;
            path.add(a.lerp(b, u).add(0, -sag * 4 * u * (1 - u), 0), link);
        }
        if (a.distanceToSqr(b) > 1.0E-4) d.chain(iron, path, link);
    }
}
