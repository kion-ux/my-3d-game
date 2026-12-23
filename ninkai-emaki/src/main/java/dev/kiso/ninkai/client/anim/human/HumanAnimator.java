package dev.kiso.ninkai.client.anim.human;

import dev.kiso.ninkai.client.anim.clip.Clip;
import dev.kiso.ninkai.client.anim.clip.ClipLibrary;
import dev.kiso.ninkai.client.anim.clip.HandShape;
import dev.kiso.ninkai.client.anim.rig.Pose;
import dev.kiso.ninkai.client.anim.rig.Rig;
import dev.kiso.ninkai.client.model.NkClipEvents;
import dev.kiso.ninkai.client.model.NkClock;
import dev.kiso.ninkai.core.NkAttachments;
import dev.kiso.ninkai.jutsu.CastState;
import dev.kiso.ninkai.jutsu.HandSign;
import dev.kiso.ninkai.ninja.MoveState;
import dev.kiso.ninkai.ninja.NinjaStatus;
import dev.kiso.ninkai.util.NkId;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
import javax.annotation.Nullable;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * 人型1体のアニメータ。層は下から 土台の姿勢 → 移動 → 単発 → 術の構え → 印 → 加算。
 * {@link CastState} と {@link NinjaStatus} を読んで自分で切り替わるので、外から呼ぶのは単発再生の {@link #play} だけでよい。
 * 描き方（バニラのプレイヤー模型か自作モデルか）は知らない: {@link #evaluate} が {@link Pose} を作り、それを各自の骨へ写す。
 */
public final class HumanAnimator {
    private static final Map<LivingEntity, HumanAnimator> ALL = new WeakHashMap<>();
    /** 1ループで進む距離(ブロック) */
    private static final float STRIDE = 3.2F;
    /** 印の手形は模型の手の大きさ(1.16倍)に合わせて広げる */
    public static final float TP_SCALE = 1.16F;
    /** 一人称の印アンカー（視点座標px） */
    public static final Vector3f FP_ANCHOR = new Vector3f(0F, -3.6F, -9F);

    private final List<Playing> loco = new ArrayList<>(), actions = new ArrayList<>(), casts = new ArrayList<>(), adds = new ArrayList<>();
    @Nullable private Playing idle, move, cast;
    private String moveName = "";
    public final SignLayer signs = new SignLayer();
    private boolean ninja;
    private float moving, movingO, armsFree = 1F, armsFreeO = 1F, lean, leanO, stance, stanceO;
    private float aura, auraO;
    private int auraColor = 0x7FC8FF;
    private CastState.Phase phase = CastState.Phase.NONE;
    private int serial = Integer.MIN_VALUE;
    @Nullable private Object castJutsu;
    private double x, z;
    private boolean fresh = true;

    // デバッグ用の固定
    @Nullable HandSign forcedSign;
    @Nullable Playing forced;
    float forcedTime;
    boolean forcedNinja;

    private final Quaternionf q = new Quaternionf();
    private final Vector3f v = new Vector3f();
    private final Vector3f[] basePos = new Vector3f[Rig.COUNT];
    private final float[] shape = new float[20];

    private HumanAnimator() {
        for (int i = 0; i < Rig.COUNT; i++) basePos[i] = new Vector3f();
    }

    public static HumanAnimator of(LivingEntity e) {
        return ALL.computeIfAbsent(e, k -> new HumanAnimator());
    }

    /** まだ何もしていない相手には作らない */
    @Nullable
    public static HumanAnimator peek(LivingEntity e) {
        return ALL.get(e);
    }

    /** ワールドを離れた */
    public static void reset() {
        ALL.clear();
        PlayerPoser.clear();
    }

    /** 毎tick、プレイヤー1人ぶん。忍モードでも詠唱中でもない人には何も作らない */
    public static void tickPlayer(LivingEntity e) {
        HumanAnimator a = peek(e);
        if (a == null) {
            CastState c = e.getExistingDataOrNull(NkAttachments.CAST);
            if (!status(e).ninjaMode && status(e).move == MoveState.NONE && (c == null || c.phase == CastState.Phase.NONE)) return;
            a = of(e);
        }
        a.tick(e);
        if (a.facesAim()) e.yBodyRot = Mth.approachDegrees(e.yBodyRot, e.yHeadRot, 25F);
    }

    /** 忍モードへの切り替わり 0..1（滑らか） */
    public float stance(float partial) {
        return SignLayer.smooth(Math.max(Mth.lerp(partial, stanceO, stance), signs.weight));
    }

    // ------------------------------------------------------------ 操作

    /** 単発のアニメを重ねる。同じ物を再生中なら頭から再生し直す */
    public void play(LivingEntity e, ResourceLocation id, float speed) {
        Clip c = ClipLibrary.get(resolve(id));
        if (c == null) return;
        double now = NkClock.now();
        stop(id);
        (c.mask == Clip.Mask.ADD ? adds : actions).add(new Playing(c, left(e), speed, now));
    }

    public void stop(ResourceLocation id) {
        ResourceLocation r = resolve(id);
        double now = NkClock.now();
        for (List<Playing> l : List.of(actions, adds)) for (Playing p : l) if (p.clip.id.equals(r)) p.stop(now);
    }

    /** "cast_palm" → "player/cast_palm" */
    public static ResourceLocation resolve(ResourceLocation id) {
        return id.getPath().indexOf('/') >= 0 ? id : id.withPrefix("player/");
    }

    private static boolean left(LivingEntity e) {
        return e.getMainArm() == HumanoidArm.LEFT;
    }

    /** 姿勢に手を加える必要があるか。false の相手はバニラのまま描く */
    public boolean active() {
        return ninja || forcedNinja || forcedSign != null || forced != null || signs.on() || signs.weight > 0.001F || stance > 0.001F || stanceO > 0.001F
            || !loco.isEmpty() || !actions.isEmpty() || !casts.isEmpty() || !adds.isEmpty();
    }

    /** 腕の先を自作の手（忍の手甲）に置き換えるか */
    public boolean gloves() {
        return ninja || forcedNinja || forcedSign != null || forced != null || signs.on() || signs.weight > 0.001F || !casts.isEmpty();
    }

    public int auraColor() {
        return auraColor;
    }

    /** 手の縁の光の強さ 0..1 */
    public float aura(float partial) {
        return Mth.clamp(Mth.lerp(partial, auraO, aura) + signs.impact * signs.weight * 0.35F, 0F, 1F);
    }

    // ------------------------------------------------------------ 毎tick

    void tick(LivingEntity e) {
        double now = NkClock.now();
        refresh(e, now);
        if (!active()) {
            fresh = true;
            return;
        }
        double dx = e.getX() - x, dz = e.getZ() - z;
        if (fresh || dx * dx + dz * dz > 16) dx = dz = 0;
        x = e.getX();
        z = e.getZ();
        fresh = false;
        float dist = (float) Math.sqrt(dx * dx + dz * dz);

        movingO = moving;
        boolean loose = e.isPassenger() || e.isSwimming() || e.isFallFlying() || e.isVisuallyCrawling() || !e.onGround() && !e.isInWater() && Math.abs(e.getDeltaMovement().y) > 0.12;
        moving += ((loose ? 1F : Mth.clamp(e.walkAnimation.speed() * 3F, 0F, 1F)) - moving) * 0.35F;
        armsFreeO = armsFree;
        boolean using = e.isUsingItem() || e.swinging || e.isVisuallySwimming() || e.isFallFlying();
        armsFree += ((using ? 0F : 1F) - armsFree) * (using ? 0.8F : 0.3F);
        stanceO = stance;
        stance = Mth.approach(stance, ninja || forcedNinja ? 1F : 0F, 0.2F);

        // 旋回と横移動で体を傾ける
        leanO = lean;
        float turn = Mth.wrapDegrees(e.yBodyRot - e.yBodyRotO);
        lean += (Mth.clamp(turn * Mth.clamp(dist * 4F, 0F, 1F) * 1.1F, -22F, 22F) - lean) * 0.25F;

        MoveState m = status(e).move;
        tickLoco(e, m, dist, dx, dz, now);

        for (List<Playing> l : List.of(loco, actions, casts, adds)) {
            for (Playing p : l) p.events(now, id -> NkClipEvents.run(id, e, bone -> dev.kiso.ninkai.client.model.BoneSources.pos(e, bone == null ? "chest" : bone, 1F)));
            l.removeIf(p -> p.dead(now) && p != forced);
        }
        if (cast != null && !casts.contains(cast)) cast = null;
    }

    private static NinjaStatus status(LivingEntity e) {
        NinjaStatus s = e.getExistingDataOrNull(NkAttachments.STATUS);
        return s == null ? NONE : s;
    }

    private static final NinjaStatus NONE = new NinjaStatus();

    private void tickLoco(LivingEntity e, MoveState m, float dist, double dx, double dz, double now) {
        String want = "";
        boolean mirror = false;
        switch (m) {
            case NINJA_RUN -> want = "ninja_run";
            case WATER_RUN -> want = has("water_run") ? "water_run" : "ninja_run";
            case WALL_RUN_LEFT -> want = "wall_run_left";
            case WALL_RUN_RIGHT -> {
                boolean own = has("wall_run_right");
                want = own ? "wall_run_right" : "wall_run_left";
                mirror = !own;
            }
            case WALL_CLIMB -> want = "wall_climb";
            case WALL_CLING -> want = "wall_cling";
            case DASH -> {
                float yaw = e.yBodyRot * Mth.DEG_TO_RAD, fx = -Mth.sin(yaw), fz = Mth.cos(yaw);
                double f = dx * fx + dz * fz, r = -dx * fz + dz * fx;
                want = moveName.startsWith("dash") ? moveName : Math.abs(f) >= Math.abs(r) ? f >= 0 ? "dash_f" : "dash_b" : r > 0 ? "dash_r" : "dash_l";
            }
            case AIR_JUMP -> want = "air_jump";
            case GLIDE -> want = "glide";
            case CHAKRA_CHARGE -> want = "chakra_charge";
            default -> { }
        }
        if (!want.isEmpty() && !has(want)) want = "";
        String key = want + (mirror ? "*" : "");
        if (!key.equals(moveName)) {
            if (move != null) move.stop(now);
            move = null;
            moveName = key;
            if (!want.isEmpty()) {
                move = new Playing(ClipLibrary.get("player/" + want), mirror, 1F, now);
                boolean run = want.endsWith("run") || want.startsWith("wall_run") || want.equals("wall_climb");
                if (run) move.phase = move.phaseO = 0F;
                loco.add(move);
            }
        }
        for (Playing p : loco) {
            if (Float.isNaN(p.phase)) continue;
            p.phaseO = p.phase;
            float d = p.clip.id.getPath().endsWith("wall_climb") ? (float) Math.abs(e.getY() - e.yo) : dist;
            p.phase += Math.max(d, 0.02F) / STRIDE * p.clip.length;
        }
        // 忍モードの立ち姿
        if (idle == null && stance > 0F && has("idle_ninja")) idle = new Playing(ClipLibrary.get("player/idle_ninja"), left(e), 1F, now);
        if (stance <= 0F && stanceO <= 0F) idle = null;
    }

    private static boolean has(String name) {
        return ClipLibrary.has(NkId.of("player/" + name));
    }

    // ------------------------------------------------------------ 術の段階

    /** 印と術の構えを今の CastState に合わせる。描画の直前にも呼ぶので、入力した次のフレームには手が動き出す */
    void refresh(LivingEntity e, double now) {
        ninja = status(e).ninjaMode;
        CastState st = e.getExistingDataOrNull(NkAttachments.CAST);
        if (forcedSign != null) {
            signs.show(forcedSign, forcedSign.ordinal() - 1000L, 5F, left(e), now);
            setAura(0.35F);
            return;
        }
        CastState.Phase ph = st == null ? CastState.Phase.NONE : st.phase;
        int i = st == null ? -1 : st.signIndex();
        if (i >= 0) signs.show(st.signs.get(i), st.serial * 64L + i, st.manual ? 4F : st.ticksPerSign, left(e), now);
        else if (signs.on()) signs.release(now);
        if (st != null && ph != CastState.Phase.NONE && (ph != phase || st.serial != serial || st.jutsu != castJutsu && ph != CastState.Phase.SIGNS) && ph != CastState.Phase.SIGNS && st.jutsu != null) {
            String pose = st.jutsu.pose();
            boolean hold = ph != CastState.Phase.RELEASE;
            String name = hold && has(pose + "_hold") ? pose + "_hold" : has(pose) ? pose : hold && has("cast_palm_hold") ? "cast_palm_hold" : "cast_palm";
            if (has(name)) {
                if (cast != null) cast.stop(now);
                casts.add(cast = new Playing(ClipLibrary.get("player/" + name), left(e), 1F, now));
            }
        } else if (cast != null && ph != phase && (ph == CastState.Phase.SIGNS || phase != CastState.Phase.RELEASE)) {
            cast.stop(now); // 中断・持続の終わり・次の術の印
        }
        phase = ph;
        serial = st == null ? serial : st.serial;
        castJutsu = st == null ? null : st.jutsu;
        if (st != null && st.jutsu != null) auraColor = st.jutsu.school().bright;
        else if (ph == CastState.Phase.NONE && aura <= 0.01F) auraColor = 0x7FC8FF;
        setAura(switch (ph) {
            case NONE -> status(e).move == MoveState.CHAKRA_CHARGE ? 0.6F : 0F;
            case SIGNS -> 0.25F + 0.35F * Math.min(1F, (i + 1F) / Math.max(1, st.signs.size()));
            case CHARGE -> 0.5F + 0.5F * st.charge();
            case CHANNEL -> 0.75F;
            case RELEASE -> 1F - st.ticks / (float) CastState.RELEASE_TICKS;
        });
    }

    private double auraAt = Double.NaN;

    /** 1tickに1回だけ目標へ寄せる */
    private void setAura(float want) {
        double t = NkClock.now();
        if (Double.isNaN(auraAt) || t - auraAt >= 1 || t < auraAt) {
            auraAt = Math.floor(t);
            auraO = aura;
            aura += (want - aura) * 0.35F;
        }
    }

    /** 詠唱中は体を狙いの方向へ向ける */
    boolean facesAim() {
        return phase != CastState.Phase.NONE || forcedSign != null;
    }

    public CastState.Phase phase() {
        return phase;
    }

    // ------------------------------------------------------------ 姿勢の計算

    private double prepare(LivingEntity e, float partial) {
        double now = NkClock.now();
        refresh(e, now);
        signs.update(now);
        for (Playing p : loco) p.partial = partial;
        return now;
    }

    /**
     * p の局所値（土台の姿勢）にすべての層を重ね、{@link Pose#solve} まで済ませる。
     */
    public void evaluate(LivingEntity e, Pose p, float partial) {
        double now = prepare(e, partial);
        for (int i = 0; i < Rig.COUNT; i++) basePos[i].set(p.pos[i]);
        float mov = Mth.lerp(partial, movingO, moving), arms = Mth.lerp(partial, armsFreeO, armsFree), st = SignLayer.smooth(Mth.lerp(partial, stanceO, stance));
        if (!e.getMainHandItem().isEmpty()) System.arraycopy(ClipLibrary.shape("grip_rod").v, 0, p.fingers[left(e) ? 1 : 0], 0, 20);
        if (!e.getOffhandItem().isEmpty()) System.arraycopy(ClipLibrary.shape("grip_rod").v, 0, p.fingers[left(e) ? 0 : 1], 0, 20);
        if (st > 0F) walk(e, p, partial, st * mov);
        if (idle != null) layer(p, idle, now, st * (1F - mov), 1F, arms, e);
        for (Playing pl : loco) layer(p, pl, now, pl.weight(now), 1F, arms, e);
        float ln = Mth.lerp(partial, leanO, lean);
        if (move != null && Math.abs(ln) > 0.05F) {
            // 曲がる側へ体を倒す（旋回の右=+ で右へ傾く）
            p.rot[Rig.HIPS].premul(q.rotationZ(-ln * Mth.DEG_TO_RAD * 0.8F));
            p.rot[Rig.CHEST].mul(q.rotationZ(-ln * Mth.DEG_TO_RAD * 0.35F));
            p.rot[Rig.HEAD].mul(q.rotationZ(ln * Mth.DEG_TO_RAD * 0.6F));
        }
        for (Playing pl : actions) layer(p, pl, now, pl.weight(now), 1F - mov, 1F, e);
        for (Playing pl : casts) layer(p, pl, now, pl.weight(now), 1F - mov, 1F, e);
        float s = signs.weight;
        if (s > 0F) {
            // 印を結ぶ体: 胸をわずかに丸め、手元へ気を集める
            if (casts.isEmpty() && mov < 1F) {
                p.rot[Rig.CHEST].slerp(q.rotationX(-0.07F), s * 0.6F);
                p.pos[Rig.CHEST].y -= signs.impact * 0.10F * s;
            }
            for (int h = 0; h < 2; h++) {
                v.set(signs.pos[h]).mul(TP_SCALE);
                target(p, h, v, signs.rot[h], s);
                fingers(p.fingers[h], signs.shape[h], s);
            }
        }
        if (forced != null) layer(p, forced, now, 1F, 1F, 1F, e);
        for (Playing pl : adds) layer(p, pl, now, pl.weight(now), 1F, 1F, e);
        p.solve();
    }

    /** 忍モードの歩き: バニラの足の振りに膝と肘の曲げを足す */
    private void walk(LivingEntity e, Pose p, float partial, float w) {
        if (w <= 0.01F || e.isPassenger() || e.isVisuallySwimming() || e.isFallFlying()) return;
        float a = Math.min(1F, e.walkAnimation.speed(partial)), t = e.walkAnimation.position(partial) * 0.6662F;
        for (int h = 0; h < 2; h++) {
            float ph = h == 0 ? t : t + Mth.PI;
            // 足が前へ運ばれている間だけ膝を畳む
            float knee = Math.max(0F, Mth.sin(ph)) * 62F * a + 6F * a;
            p.rot[h == 0 ? Rig.SHIN_R : Rig.SHIN_L].rotateX(-knee * w * Mth.DEG_TO_RAD);
            p.rot[h == 0 ? Rig.FOREARM_R : Rig.FOREARM_L].rotateX((14F + 22F * a) * w * Mth.DEG_TO_RAD);
        }
    }

    private void layer(Pose p, Playing pl, double now, float w, float lower, float arms, LivingEntity e) {
        if (w <= 0.001F) return;
        Clip c = pl.clip;
        float t = pl == forced ? forcedTime : pl.time(now);
        boolean add = c.mask == Clip.Mask.ADD;
        boolean armBones = false;
        for (Map.Entry<String, Clip.Bone> en : c.bones.entrySet()) {
            int i = Rig.index(en.getKey());
            if (i < 0) continue;
            armBones |= Rig.arm(i);
            float k = w;
            if (Rig.lowerBody(i)) k *= switch (c.mask) {
                case FULL, ADD -> 1F;
                case AUTO -> lower;
                case UPPER, ARMS -> 0F;
            };
            else if (Rig.arm(i)) k *= arms;
            else if (c.mask == Clip.Mask.ARMS) k = 0F;
            if (k <= 0.001F) continue;
            if (pl.mirror) i = Rig.mirror(i);
            Clip.Bone b = en.getValue();
            if (b.rot() != null) {
                SignLayer.euler(b.rot().sample(t, v), q);
                if (pl.mirror) SignLayer.mirror(q);
                if (add) p.rot[i].mul(new Quaternionf().slerp(q, k));
                else p.rot[i].slerp(q, k);
            }
            if (b.pos() != null) {
                b.pos().sample(t, v);
                if (pl.mirror) v.x = -v.x;
                if (add) p.pos[i].fma(k, v);
                else p.pos[i].lerp(v.add(basePos[i]), k);
            } else if (!add) p.pos[i].lerp(basePos[i], k);
            if (b.scl() != null) p.scl[i].lerp(b.scl().sample(t, v), k);
        }
        for (int h = 0; h < 2; h++) {
            int src = pl.mirror ? 1 - h : h;
            Clip.Hand hand = src == 0 ? c.handRight : c.handLeft;
            float k = w * arms;
            if (hand != null && hand.pos() != null) {
                float hw = hand.weight() == null ? 1F : hand.weight().sample(t, v).x;
                hand(hand, t, pl.mirror);
                target(p, h, v, q, k * hw);
            } else if (armBones && !add) p.ikWeight[h] *= 1F - k;
            Clip.Fingers f = src == 0 ? c.fingersRight : c.fingersLeft;
            if (f != null) fingers(p.fingers[h], sample(f, t), k);
        }
    }

    /** 手の目標を v と q へ */
    private void hand(Clip.Hand hand, float t, boolean mirror) {
        if (hand.rot() != null) SignLayer.euler(hand.rot().sample(t, v), q);
        else q.rotationX(Mth.PI);
        hand.pos().sample(t, v);
        if (mirror) {
            v.x = -v.x;
            SignLayer.mirror(q);
        }
    }

    private static void target(Pose p, int h, Vector3f pos, Quaternionf rot, float w) {
        if (w <= 0F) return;
        float before = p.ikWeight[h], total = before + (1F - before) * w;
        float k = Math.min(1F, w / Math.max(total, 1.0e-4F));
        if (before < 0.001F) k = 1F;
        p.ikPos[h].lerp(pos, k);
        p.ikRot[h].slerp(rot, k);
        p.ikWeight[h] = total;
    }

    private static void fingers(float[] into, float[] to, float k) {
        for (int i = 0; i < 20; i++) into[i] += (to[i] - into[i]) * k;
    }

    private float[] sample(Clip.Fingers f, float t) {
        int n = f.times().length, hi = 0;
        while (hi < n && f.times()[hi] <= t) hi++;
        if (hi == 0) return ClipLibrary.shape(f.poses()[0]).v;
        if (hi == n) return ClipLibrary.shape(f.poses()[n - 1]).v;
        float span = f.times()[hi] - f.times()[hi - 1], a = f.eases()[hi].apply(span <= 0F ? 1F : (t - f.times()[hi - 1]) / span);
        HandShape from = ClipLibrary.shape(f.poses()[hi - 1]), to = ClipLibrary.shape(f.poses()[hi]);
        for (int i = 0; i < 20; i++) shape[i] = Mth.lerp(a, from.v[i], to.v[i]);
        return shape;
    }

    private static boolean grips(@Nullable Clip.Fingers f, float t) {
        if (f == null) return false;
        String name = f.poses()[0];
        for (int i = 0; i < f.times().length && f.times()[i] <= t; i++) name = f.poses()[i];
        return name.startsWith("grip");
    }

    // ------------------------------------------------------------ 一人称

    /**
     * 一人称の手。out には待機の位置を入れてから渡す。fp → ik → 三人称の腕の動き の順に、クリップにある物を使う。
     *
     * @param body 同じ瞬間の三人称の姿勢（腕の動きを写す時に使う）
     */
    public void firstPerson(LivingEntity e, FpFrame out, Pose body, float partial) {
        double now = prepare(e, partial);
        out.busy[0] = out.busy[1] = out.hidden = 0F;
        out.grip[0] = out.grip[1] = false;
        out.camRot.zero();
        out.camPos.zero();
        float st = SignLayer.smooth(Mth.lerp(partial, stanceO, stance));
        if (idle != null && idle.clip.firstPerson != null) fpLayer(out, idle, now, st, body, false);
        for (Playing p : loco) if (p.clip.firstPerson != null) fpLayer(out, p, now, p.weight(now), body, false);
        for (Playing p : actions) fpLayer(out, p, now, p.weight(now), body, true);
        for (Playing p : casts) fpLayer(out, p, now, p.weight(now), body, true);
        float s = signs.weight;
        if (s > 0F) {
            for (int h = 0; h < 2; h++) {
                out.pos[h].lerp(v.set(signs.pos[h]).add(FP_ANCHOR), s);
                out.rot[h].slerp(signs.rot[h], s);
                fingers(out.fingers[h], signs.shape[h], s);
                out.busy[h] += (1F - out.busy[h]) * s;
                if (s > 0.5F) out.grip[h] = false;
            }
            out.camRot.x += signs.impact * s * 0.10F;
        }
        if (forced != null) fpLayer(out, forced, now, 1F, body, true);
    }

    private void fpLayer(FpFrame out, Playing pl, double now, float w, Pose body, boolean busy) {
        if (w <= 0.001F) return;
        Clip c = pl.clip;
        float t = pl == forced ? forcedTime : pl.time(now);
        Clip.FirstPerson fp = c.firstPerson;
        if (fp != null) {
            if (fp.hidden()) out.hidden += (1F - out.hidden) * w;
            if (fp.camRot() != null) {
                fp.camRot().sample(t, v);
                out.camRot.add(v.x * w, (pl.mirror ? -v.y : v.y) * w, (pl.mirror ? -v.z : v.z) * w);
            }
            if (fp.camPos() != null) out.camPos.fma(w, fp.camPos().sample(t, v));
        }
        for (int h = 0; h < 2; h++) {
            int src = pl.mirror ? 1 - h : h;
            Clip.Hand hand = fp == null ? null : src == 0 ? fp.right() : fp.left();
            float k = w;
            if (hand != null && hand.pos() != null) {
                if (hand.weight() != null) k *= hand.weight().sample(t, v).x;
                hand(hand, t, pl.mirror);
            } else {
                hand = src == 0 ? c.handRight : c.handLeft;
                if (hand != null && hand.pos() != null) {
                    if (hand.weight() != null) k *= hand.weight().sample(t, v).x;
                    hand(hand, t, pl.mirror);
                    v.add(FP_ANCHOR);
                } else if (busy && (c.bones.containsKey(src == 0 ? "arm_r" : "arm_l") || c.bones.containsKey(src == 0 ? "forearm_r" : "forearm_l"))) mirrorBody(body, h);
                else continue;
            }
            out.pos[h].lerp(v, k);
            out.rot[h].slerp(q, k);
            if (busy) out.busy[h] += (1F - out.busy[h]) * k;
            Clip.Fingers f = fp == null ? null : src == 0 ? fp.fingersRight() : fp.fingersLeft();
            if (f == null) f = src == 0 ? c.fingersRight : c.fingersLeft;
            if (f != null) {
                fingers(out.fingers[h], sample(f, t), k);
                if (busy && k > 0.5F) out.grip[h] = grips(f, t);
            }
        }
    }

    /** 三人称の手首を、胸の前の印アンカーを基準に視点座標へ写す */
    private void mirrorBody(Pose body, int h) {
        int hand = h == 0 ? Rig.HAND_R : Rig.HAND_L;
        // 上体のひねりごと見せたいので、胸ではなく体の正面の座標のまま使う
        v.set(body.wpos[hand]).sub(0F, Pose.ANCHOR_Y, Pose.ANCHOR_Z);
        v.mul(0.95F, 0.8F, 1.0F).add(FP_ANCHOR);
        // 体の横や後ろにある手は画面の外（下）へ逃がす
        float behind = Mth.clamp((v.z + 6.5F) / 5F, 0F, 1F);
        v.y -= behind * 5F;
        v.z = Math.min(v.z, -6F);
        q.set(body.wrot[hand]);
    }
}
