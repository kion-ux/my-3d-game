package dev.kiso.ninkai.client.anim.human;

import dev.kiso.ninkai.client.anim.body.BodyConfig;
import dev.kiso.ninkai.client.anim.body.BodyLayer;
import dev.kiso.ninkai.client.anim.body.BodyMoves;
import dev.kiso.ninkai.client.anim.body.Walk;
import dev.kiso.ninkai.client.anim.clip.Clip;
import dev.kiso.ninkai.client.anim.clip.ClipLibrary;
import dev.kiso.ninkai.client.anim.rig.Pose;
import dev.kiso.ninkai.client.anim.rig.Rig;
import dev.kiso.ninkai.client.model.NkClipEvents;
import dev.kiso.ninkai.client.model.NkClock;
import dev.kiso.ninkai.core.NkAttachments;
import dev.kiso.ninkai.jutsu.CastState;
import dev.kiso.ninkai.jutsu.HandSign;
import dev.kiso.ninkai.mobility.MoveCues;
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
    /** 三人称の印は、短い腕でも前腕を立てられるように胸へ寄せて組む（印アンカーからのずれ） */
    private static final Vector3f TP_SIGN = new Vector3f(0F, 1.0F, 1.8F);
    /** 一人称の印アンカー（視点座標px） */
    public static final Vector3f FP_ANCHOR = new Vector3f(0F, -5F, -12.5F);

    private final List<Playing> loco = new ArrayList<>(), actions = new ArrayList<>(), casts = new ArrayList<>(), adds = new ArrayList<>();
    @Nullable private Playing idle, move, cast, seal;
    /** 構え替えで抜けていく前の構え */
    private final List<Playing> oldIdle = new ArrayList<>();
    /** 両手で扱う得物を持っているか */
    @Nullable private Wield wield;
    private float grip, gripO, swell = 1F, swellO = 1F;
    private String moveName = "";
    public final SignLayer signs = new SignLayer();
    private boolean ninja;
    private float moving, movingO, armsFree = 1F, armsFreeO = 1F, lean, leanO, stance, stanceO;
    /** 弓・弩・望遠鏡・食べ物などを使っている度合い。体はバニラの構えに戻り、狙った先へ腕がまっすぐ伸びる */
    private float aim, aimO;
    private float aura, auraO;
    private int auraColor = 0x7FC8FF;
    private CastState.Phase phase = CastState.Phase.NONE;
    private int serial = Integer.MIN_VALUE;
    @Nullable private Object castJutsu;
    /** 最後に放ったのが流派の術（得物で放つ術）か。術が明けても、構えを解くまでは得物を持ったまま */
    private boolean styled;
    private double x, z;
    private boolean fresh = true;

    // デバッグ用の固定
    @Nullable private HandSign forcedSign;
    @Nullable private Playing forced;
    private float forcedTime;
    private boolean forcedNinja;

    private final Quaternionf q = new Quaternionf();
    private final Vector3f v = new Vector3f();
    private final Vector3f[] basePos = new Vector3f[Rig.COUNT];

    private HumanAnimator() {
        for (int i = 0; i < Rig.COUNT; i++) basePos[i] = new Vector3f();
    }

    public static HumanAnimator of(LivingEntity e) {
        return ALL.computeIfAbsent(e, k -> new HumanAnimator());
    }

    /** いま流れているこのクリップの時刻。流れていなければ NaN */
    public float clipTime(Clip c) {
        double now = NkClock.now();
        for (int i = actions.size() - 1; i >= 0; i--) if (actions.get(i).clip == c) return actions.get(i).time(now);
        return Float.NaN;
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
            if (Wield.of(e) == null && !status(e).ninjaMode && status(e).move == MoveState.NONE && (c == null || c.phase == CastState.Phase.NONE)) return;
            a = of(e);
        }
        a.tick(e);
        if (a.facesAim()) e.yBodyRot = Mth.approachDegrees(e.yBodyRot, e.yHeadRot, 25F);
        else if (a.facesFoe()) e.yBodyRot = Mth.approachDegrees(e.yBodyRot, e.yHeadRot, 60F); // 瞬身の姿は、見ている向きを基準に8方向ぶん書いてある
    }

    /** 忍モードへの切り替わり 0..1（滑らか） */
    public float stance(float partial) {
        return SignLayer.smooth(Math.max(Mth.lerp(partial, stanceO, stance), signs.weight));
    }

    // ------------------------------------------------------------ 操作

    /** 開発用: 印を結んだまま、またはクリップの1コマで固定する。どちらも null なら元に戻す */
    public void freeze(LivingEntity e, @Nullable HandSign sign, @Nullable ResourceLocation clip, float time) {
        forcedSign = sign;
        Clip c = clip == null ? null : ClipLibrary.get(resolve(clip));
        forced = c == null ? null : new Playing(c, left(e), 1F, NkClock.now());
        forcedTime = time;
        forcedNinja = sign != null || c != null;
    }

    /** 単発のアニメを重ねる。同じ物を再生中なら頭から再生し直す */
    public void play(LivingEntity e, ResourceLocation id, float speed) {
        Clip c = ClipLibrary.get(resolve(id));
        if (c == null) return;
        double now = NkClock.now();
        stop(id);
        if (c.mask != Clip.Mask.ADD) {
            // 術が ctx.anim で自分の動きを流したら、共通の構えに代わってそれを見せる
            ownAt = now;
            if (cast != null && phase == CastState.Phase.RELEASE) cast.stop(now);
        }
        (c.mask == Clip.Mask.ADD ? adds : actions).add(new Playing(c, left(e), speed, now));
    }

    /** 当たりの止め。単発の動きを ticks だけ止める */
    public void halt(float ticks) {
        double now = NkClock.now();
        for (Playing p : actions) p.halt(now, ticks);
    }

    /** 構え以外の動きを最後に始めた時刻 */
    private double ownAt = -100;

    public void stop(ResourceLocation id) {
        ResourceLocation r = resolve(id);
        double now = NkClock.now();
        for (List<Playing> l : List.of(actions, adds)) for (Playing p : l) if (p.clip.id.equals(r)) p.stop(now);
    }

    /** いま再生中の単発の動きに、名前の終わりがこれの物があるか */
    public boolean playing(String suffix) {
        for (Playing p : actions) if (p.clip.id.getPath().endsWith(suffix) && !p.stopping()) return true;
        return false;
    }

    /** 両手で得物を握るクリップ（連撃・溜め・見得）を流しているか */
    static boolean wielding(LivingEntity e) {
        HumanAnimator a = peek(e);
        if (a != null) for (Playing p : a.actions) if (!p.stopping() && p.clip.bones.containsKey("item_l")) return true;
        return false;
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
        return ninja || wield != null || gripO > 0.001F || forcedNinja || forcedSign != null || forced != null || signs.on() || signs.weight > 0.001F || stance > 0.001F || stanceO > 0.001F
            || !loco.isEmpty() || !actions.isEmpty() || !casts.isEmpty() || !adds.isEmpty();
    }

    /** 一人称で両腕を構えて見せるか。忍モードの外でも、巻物を読む・忍具を投げるなど手を使う動きの間は見せる */
    public boolean arms() {
        if (ninja || wield != null || forcedNinja || forcedSign != null || forced != null || signs.on() || signs.weight > 0.001F || !casts.isEmpty()) return true;
        for (Playing p : actions) if (p.clip.handRight != null || p.clip.handLeft != null || p.clip.firstPerson != null) return true;
        return false;
    }

    /**
     * 術の間は手の物をしまい、印と腕の動きを見せる。印を結ぶ手と、術を放つのに使う腕だけ。刀や体術の動きでは消さない。
     *
     * @param h 0=右手 1=左手
     */
    public boolean stowed(int h) {
        if (wield != null && (castJutsu instanceof dev.kiso.ninkai.jutsu.Jutsu j ? j.style() != null : styled && signs.weight <= 0.3F)) return false; // 流派の術は得物で放つ
        if (signs.weight > 0.3F) return true;
        double now = NkClock.now();
        for (Playing p : casts) {
            boolean right = p.mirror ? h == 1 : h == 0;
            Clip c = p.clip;
            boolean uses = (right ? c.handRight : c.handLeft) != null || c.bones.containsKey(right ? "arm_r" : "arm_l");
            if (uses && p.weight(now) > 0.3F) return true;
        }
        return false;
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
        boolean aiming = BodyLayer.aiming(e), using = aiming || e.swinging || e.isVisuallySwimming() || e.isFallFlying();
        aimO = aim;
        aim = Mth.approach(aim, aiming ? 1F : 0F, aiming ? 0.34F : 0.2F);
        armsFree += ((using ? 0F : 1F) - armsFree) * (using ? 0.8F : 0.3F);
        stanceO = stance;
        stance = Mth.approach(stance, ninja || wield != null || forcedNinja ? 1F : 0F, 0.2F);
        gripO = grip;
        swellO = swell;
        swell += ((wield == null ? 1F : wield.swell(e)) - swell) * 0.45F;
        grip = Mth.approach(grip, wield != null ? 1F : 0F, 0.34F);
        oldIdle.removeIf(p -> p.dead(now));

        // 旋回と横移動で体を傾ける
        leanO = lean;
        float turn = Mth.wrapDegrees(e.yBodyRot - e.yBodyRotO);
        lean += (Mth.clamp(turn * Mth.clamp(dist * 4F, 0F, 1F) * 1.1F, -22F, 22F) - lean) * 0.25F;

        wentO = went;
        went = went.lerp(new net.minecraft.world.phys.Vec3(dx, Mth.clamp(e.getY() - e.yo, -4, 4), dz), 0.6);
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
            case NINJA_RUN, SHIKKU -> {
                // 疾駆の姿は速さだけで決める。押し続けている間も、離して勢いが落ちていく間も、他人の画面でも同じに見える
                fast = dist > (fast ? 0.57F : 0.64F) && (dx * -Mth.sin(e.yBodyRot * Mth.DEG_TO_RAD) + dz * Mth.cos(e.yBodyRot * Mth.DEG_TO_RAD)) > dist * 0.6;
                want = wield != null && has(wield.running(e)) ? wield.running(e) : fast && has("shikku") ? "shikku" : "ninja_run";
            }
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
                want = moveName.startsWith("dash") ? moveName : dist < 0.05F ? "dash_f" : MoveCues.groundClip(MoveCues.side(e.yBodyRot, new net.minecraft.world.phys.Vec3(dx, 0, dz)));
            }
            case AIR_JUMP -> want = "air_jump";
            case GLIDE -> want = dev.kiso.ninkai.item.gaitou.Gaitou.worn(e) && has("glide_gaitou") ? "glide_gaitou" : "glide";
            case CHAKRA_CHARGE -> want = "chakra_charge";
            case SWING, WIRE_AIR -> {
                want = WirePose.clip(e, m);
                mirror = WirePose.left(e);
            }
            case LEAP_CHARGE -> want = "leap_charge";
            case FLOW_AIR -> {
                want = "flow_air";
                mirror = moveName.startsWith(want) ? moveName.endsWith("*") : swap;
            }
            case DIVE -> want = "dive";
            case SLIDE -> want = lowRoof(e, dx, dz) ? "slide_low" : wield != null && wield.slide != null ? wield.slide : "slide";
            default -> { }
        }
        if (!want.isEmpty() && !has(want)) want = "";
        String key = want + (mirror ? "*" : "");
        if (!key.equals(moveName)) {
            if (move != null) move.stop(now);
            move = null;
            moveName = key;
            if (want.equals("dive") || want.startsWith("slide")) for (Playing pl : actions) if (BODY_MOVE.matcher(pl.clip.id.getPath()).matches()) pl.stop(now);
            if (!want.isEmpty()) {
                Playing was = loco.isEmpty() ? null : loco.getLast();
                move = new Playing(ClipLibrary.get("player/" + want), mirror, 1F, now);
                boolean run = strides(want) || want.startsWith("wall_run") || want.equals("wall_climb");
                // 走りから走りへ移る時は、足の運びを引き継ぐ
                if (run) move.phase = move.phaseO = was != null && !Float.isNaN(was.phase) && strides(want) && strides(was.clip.id.getPath()) ? Mth.frac(was.phase / was.clip.length) * move.clip.length : 0F;
                if (want.equals("wire_swing")) move.phase = move.phaseO = WirePose.phase(e) * move.clip.length;
                if (want.equals("flow_air")) {
                    swap = !swap; // 跳ぶたびに前へ出る膝を替える
                    move.phase = move.phaseO = airPhase(e);
                }
                if (want.equals("leap_charge")) move.phase = move.phaseO = 3F;
                loco.add(move);
            }
        }
        for (Playing p : loco) {
            if (Float.isNaN(p.phase)) continue;
            p.phaseO = p.phase;
            if (p.clip.id.getPath().endsWith("wire_swing")) { // 時間ではなく、振り子のどこにいるかで進む
                p.phase = WirePose.phase(e) * p.clip.length;
                continue;
            }
            if (p.clip.id.getPath().endsWith("flow_air")) { // 上下の速さで進む
                p.phase += (airPhase(e) - p.phase) * 0.55F;
                continue;
            }
            if (p.clip.id.getPath().endsWith("leap_charge")) { // 20で溜まり切り、その後は震え続ける
                crouch = p.phase < 20F ? 0 : crouch + 1;
                p.phase = p.phase < 20F ? p.phase + 1F : 20F + 4F * (1F - Mth.cos(crouch * 0.9F));
                continue;
            }
            float d = p.clip.id.getPath().endsWith("wall_climb") ? (float) Math.abs(e.getY() - e.yo) : dist;
            p.phase += Math.max(d, 0.02F) / (p.clip.id.getPath().endsWith("shikku") ? 5.2F : STRIDE) * p.clip.length;
        }
        // 忍モードの立ち姿
        String kamae = wield != null && has(wield.standing(e)) ? wield.standing(e) : "idle_ninja";
        // 8秒なにも起きなければ気を抜く。敵が近い・傷を負った・動いた時はすぐ構え直す
        boolean calm = wield == null && moving < 0.05F && actions.isEmpty() && casts.isEmpty() && m == MoveState.NONE && phase == CastState.Phase.NONE && e.hurtTime == 0 && !e.swinging && !e.isUsingItem() && !e.isCrouching();
        quiet = calm ? quiet + 1 : 0;
        if (quiet > 0 && quiet % 20 == 0 && threatened(e)) quiet = 1;
        if (quiet > 160 && has("idle_ninja_yasumi")) kamae = "idle_ninja_yasumi";
        if (idle != null && !idle.clip.id.getPath().endsWith("/" + kamae)) {
            idle.stop(now);
            oldIdle.add(idle);
            idle = null;
        }
        if (idle == null && stance > 0F && has(kamae)) idle = new Playing(ClipLibrary.get("player/" + kamae), left(e), 1F, now);
        if (stance <= 0F && stanceO <= 0F) idle = null;
    }

    /** 滑り込みの深さ 0..1（一人称の脚に使う） */
    public float sliding() {
        double now = NkClock.now();
        float w = 0F;
        for (Playing pl : loco) if (pl.clip.id.getPath().contains("/slide")) w = Math.max(w, pl.weight(now));
        return w;
    }

    /** 体の動きそのものを表すクリップ。急降下や滑り込みに入ったら、すぐ譲る */
    private static final java.util.regex.Pattern BODY_MOVE = java.util.regex.Pattern.compile("player/(leap|air_jump|land_.*|tri_.|vault_.*|dash_.*|wire_.*)");

    private int quiet, crouch;
    /** 疾駆の姿で走っているか */
    private boolean fast;
    private boolean swap;
    /** 直前と今の tick に動いた量。急降下で体を落ちる向きへ沿わせる */
    private net.minecraft.world.phys.Vec3 went = net.minecraft.world.phys.Vec3.ZERO, wentO = net.minecraft.world.phys.Vec3.ZERO;

    private static float airPhase(LivingEntity e) {
        float vy = (float) (e.getY() - e.yo);
        return Mth.clamp(vy > 0F ? 10F - vy * 20F : 10F - vy * 15F, 0F, 20F);
    }

    /** 滑っていく先の頭上が低いか */
    private static boolean lowRoof(LivingEntity e, double dx, double dz) {
        net.minecraft.world.phys.AABB b = e.getBoundingBox();
        return !e.level().noBlockCollision(e, new net.minecraft.world.phys.AABB(b.minX + 0.05, b.minY + 0.7, b.minZ + 0.05, b.maxX - 0.05, b.minY + 1.5, b.maxZ - 0.05).expandTowards(dx * 3, 0, dz * 3));
    }

    /** 敵対する生き物がそばにいるか */
    private static boolean threatened(LivingEntity e) {
        return !e.level().getEntitiesOfClass(net.minecraft.world.entity.Mob.class, e.getBoundingBox().inflate(12), o -> o != e && o.isAlive() && o instanceof net.minecraft.world.entity.monster.Enemy).isEmpty();
    }

    private static boolean strides(String clip) {
        return clip.endsWith("run") && !clip.contains("wall") || clip.endsWith("shikku");
    }

    private static boolean has(String name) {
        return ClipLibrary.has(NkId.of("player/" + name));
    }

    // ------------------------------------------------------------ 術の段階

    /** 印と術の構えを今の CastState に合わせる。描画の直前にも呼ぶので、入力した次のフレームには手が動き出す */
    void refresh(LivingEntity e, double now) {
        ninja = status(e).ninjaMode;
        wield = Wield.of(e);
        CastState st = e.getExistingDataOrNull(NkAttachments.CAST);
        if (forcedSign != null) {
            signs.show(forcedSign, forcedSign.ordinal() - 1000L, 5F, left(e), now);
            setAura(0.35F);
            return;
        }
        CastState.Phase ph = st == null ? CastState.Phase.NONE : st.phase;
        int i = st == null ? -1 : st.signIndex();
        Clip in = wield == null || st == null || st.jutsu == null || st.jutsu.style() == null ? null : Wield.clip(wield.seal);
        if (seal != null && (i < 0 || in == null)) {
            seal.stop(now);
            seal = null;
        }
        if (in != null) {
            // 流派の術は、印を手で結ばず得物で切る
            if (i >= 0 && seal == null) casts.add(seal = new Playing(in, left(e), 1F, now));
        } else if (i >= 0) signs.show(st.signs.get(i), st.serial * 64L + i, st.manual ? 4F : st.ticksPerSign, left(e), now);
        if (st != null && ph != CastState.Phase.NONE && (ph != phase || st.serial != serial || st.jutsu != castJutsu && ph != CastState.Phase.SIGNS) && ph != CastState.Phase.SIGNS && st.jutsu != null) {
            String pose = st.jutsu.pose();
            boolean hold = ph != CastState.Phase.RELEASE;
            String name = hold && has(pose + "_hold") ? pose + "_hold" : has(pose) ? pose : hold && has("cast_palm_hold") ? "cast_palm_hold" : "cast_palm";
            if (has(name) && (hold || now - ownAt > 2.5 || now < ownAt)) {
                if (cast != null) cast.stop(now);
                casts.add(cast = new Playing(ClipLibrary.get("player/" + name), left(e), 1F, now));
                styled = st.jutsu.style() != null;
            }
        } else if (cast != null && ph != phase && (ph == CastState.Phase.SIGNS || phase != CastState.Phase.RELEASE)) {
            cast.stop(now); // 中断・持続の終わり・次の術の印
        }
        if (i < 0 && signs.on() && (cast == null || cast.stopping() || now - cast.start >= cast.clip.keepSign)) signs.release(now);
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

    /** 瞬身の間は、体を見ている向きへ保つ（バニラは進む向きへ体を回すので、横や後ろの姿が崩れる） */
    private boolean facesFoe() {
        for (Playing p : actions) if (!p.stopping() && p.clip.id.getPath().startsWith("player/dash_") && NkClock.now() - p.start < p.clip.length - 2) return true;
        return false;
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
        float mov = Mth.lerp(partial, movingO, moving), arms = Mth.lerp(partial, armsFreeO, armsFree);
        float st = SignLayer.smooth(Mth.lerp(partial, stanceO, stance)) * (1F - SignLayer.smooth(Mth.lerp(partial, aimO, aim)));
        BodyMoves mv = BodyMoves.use(e, st > 0.5F ? BodyMoves.Look.SHINOBI : BodyMoves.Look.HITO, false);
        boolean clips = BodyLayer.wanted(e);
        float legs = Math.min(1F, BodyConfig.strength()), run = 0F;
        if (clips) {
            mv.gait(e, p, partial, legs, arms);
            mov = Math.max(mv.moving(partial), mv.airborne(partial));
            run = mv.dashing(partial);
        } else Walk.apply(e, p, partial, st * mov, arms);
        for (Playing pl : oldIdle) layer(p, pl, now, st * (1F - mov) * pl.weight(now), 1F, arms, e);
        if (idle != null) layer(p, idle, now, st * idle.weight(now) * (wield != null ? 1F - run : 1F - mov), 1F - mov, arms, e);
        if (clips) mv.over(e, p, partial, legs, arms);
        for (Playing pl : loco) {
            float w = pl.weight(now);
            layer(p, pl, now, w, 1F, arms, e);
            if (w > 0.001F && pl.clip.id.getPath().endsWith("/dive")) {
                net.minecraft.world.phys.Vec3 g = wentO.lerp(went, partial);
                WirePose.along(e, p, partial, new net.minecraft.world.phys.Vec3(g.x * 0.62, Math.min(g.y, 0) - 0.42, g.z * 0.62), w, 7F);
            }
        }
        float ln = Mth.lerp(partial, leanO, lean);
        for (Playing pl : loco) if (pl.clip.id.getPath().endsWith("/glide_gaitou")) {
            // 翼の舵: 曲がる側へ体ごと傾き、上げ下げに合わせて頭が起き伏しする
            float w = pl.weight(now), b = dev.kiso.ninkai.client.item.gaitou.Glide.bank(e, partial) * w, r = dev.kiso.ninkai.client.item.gaitou.Glide.rise(e, partial) * w;
            p.rot[Rig.HIPS].premul(q.rotationZ(-b * 44F * Mth.DEG_TO_RAD)).mul(new Quaternionf().rotationX(r * (r > 0F ? 26F : 20F) * Mth.DEG_TO_RAD));
            p.rot[Rig.CHEST].mul(q.rotationZ(-b * 9F * Mth.DEG_TO_RAD));
            p.rot[Rig.HEAD].mul(q.rotationZ(b * 26F * Mth.DEG_TO_RAD)).mul(new Quaternionf().rotationX(-r * 14F * Mth.DEG_TO_RAD));
            p.rot[Rig.ARM_R].premul(q.rotationZ(-Math.max(0F, b) * 16F * Mth.DEG_TO_RAD));
            p.rot[Rig.ARM_L].premul(q.rotationZ(-Math.min(0F, b) * 16F * Mth.DEG_TO_RAD));
            ln *= 1F - w;
        }
        if ((move != null || run > 0.3F) && Math.abs(ln) > 0.05F) {
            // 曲がる側へ体を倒す（旋回の右=+ で右へ傾く）
            p.rot[Rig.HIPS].premul(q.rotationZ(-ln * Mth.DEG_TO_RAD * 0.8F));
            p.rot[Rig.CHEST].mul(q.rotationZ(-ln * Mth.DEG_TO_RAD * 0.35F));
            p.rot[Rig.HEAD].mul(q.rotationZ(ln * Mth.DEG_TO_RAD * 0.6F));
        }
        for (Playing pl : actions) layer(p, pl, now, pl.weight(now), 1F - mov, 1F, e);
        if (move != null && move.clip.id.getPath().endsWith("flow_air")) {
            // 昇る間は、飛んでいく向きへ体の軸を倒す
            net.minecraft.world.phys.Vec3 g = wentO.lerp(went, partial);
            float up = (float) (Mth.clamp((g.y - 0.12) / 0.35, 0, 1) * Mth.clamp((g.horizontalDistance() - 0.45) / 0.35, 0, 1));
            if (up > 0.01F) WirePose.along(e, p, partial, g, 0.55F * up * move.weight(now), 0F);
        }
        for (Playing pl : casts) layer(p, pl, now, pl.weight(now), 1F - mov, 1F, e);
        float s = signs.weight;
        if (s > 0F) {
            // 印を結ぶ体: 胸を丸めて手元へ気を集め、打ち合わせるたびに肩が沈み、左右へ切り返す
            float body = s * (casts.isEmpty() ? 1F : 0.3F);
            p.rot[Rig.CHEST].slerp(q.rotationZYX(-signs.sway * 0.05F, signs.sway * 0.10F, -0.10F), body * (1F - mov * 0.5F));
            p.pos[Rig.CHEST].y -= signs.impact * 0.28F * body;
            p.rot[Rig.HEAD].premul(q.rotationZYX(signs.sway * 0.04F, -signs.sway * 0.10F, 0.04F - signs.impact * 0.05F).slerp(new Quaternionf(), 1F - body));
            for (int h = 0; h < 2; h++) target(p, h, signs.wrist(h, p.slim, v).add(TP_SIGN), signs.rot[h], s, 1F);
        }
        if (forced != null) layer(p, forced, now, 1F, 1F, 1F, e);
        for (Playing pl : adds) layer(p, pl, now, pl.weight(now), 1F, 1F, e);
        WirePose.apply(e, p, partial);
        if (clips) mv.react(e, p, partial, legs);
        body(e, p, partial, now, st, clips ? mv.moving(partial) : mov);
        if (wield != null) {
            p.slide = wield.slide(e.getMainHandItem()) * Mth.lerp(partial, gripO, grip);
            p.lead = e.getMainArm();
            p.swell = Mth.lerp(partial, swellO, swell);
            // 体が傾いた後で、もう片方の手を柄へ届かせる
            int lead = left(e) ? 1 : 0;
            float g = stowed(lead) || wield.free(e) ? 0F : Mth.lerp(partial, gripO, grip) * Mth.clamp(p.scl[lead == 0 ? Rig.ITEM_L : Rig.ITEM_R].x, 0F, 1F);
            if (g > 0.001F) {
                wield.reach(p, lead, g);
                p.solve();
            }
        }
    }

    private double foeAt = Double.NaN;
    private float foeStance;

    /** クリップの位置のずれを数える元の姿勢。{@link #foe} の前、まだ何も重ねていない時に呼ぶ */
    void base(Pose p) {
        for (int i = 0; i < Rig.COUNT; i++) basePos[i].set(p.pos[i]);
    }

    /** バニラの敵に流れている動きがあるか */
    boolean acting() {
        return !actions.isEmpty() || !adds.isEmpty() || foeStance > 0.001F;
    }

    /**
     * バニラの人型の敵の姿勢に、サーバーから流された動きと打ち合いの構えを重ねる（{@link Pose#solve} は呼ばない）。
     *
     * @param engaged 打ち合いの構えに入っているか
     * @param mov     歩いている度合い
     * @return 体が動きに使われている度合い 0..1
     */
    float foe(LivingEntity e, Pose p, boolean engaged, float mov) {
        double now = NkClock.now();
        float dt = Double.isNaN(foeAt) ? 0F : Mth.clamp((float) (now - foeAt), 0F, 4F);
        foeAt = now;
        foeStance = Mth.approach(foeStance, engaged ? 1F : 0F, dt * 0.16F);
        actions.removeIf(x -> x.dead(now));
        adds.removeIf(x -> x.dead(now));
        if (idle == null && foeStance > 0F && has("kamae_teki")) idle = new Playing(ClipLibrary.get("player/kamae_teki"), left(e), 1F, now);
        float st = SignLayer.smooth(foeStance), busy = st * 0.35F;
        if (idle != null) layer(p, idle, now, st, 1F - mov, 1F, e);
        if (foeStance <= 0F) idle = null;
        for (Playing pl : actions) {
            float w = pl.weight(now);
            layer(p, pl, now, w, 1F - mov * 0.6F, 1F, e);
            busy = Math.max(busy, w);
        }
        for (Playing pl : adds) layer(p, pl, now, pl.weight(now), 1F, 1F, e);
        return busy;
    }

    /** 忍モードの外のプレイヤー: バニラの姿勢に、控えめな重さだけを足す */
    static void plain(LivingEntity e, Pose p, float partial) {
        BodyMoves mv = BodyMoves.use(e, BodyMoves.Look.HITO, false);
        float k = Math.min(1F, BodyConfig.strength()), arms = e.isUsingItem() || e.swinging ? 0F : 1F;
        mv.gait(e, p, partial, k, arms);
        mv.over(e, p, partial, k, arms);
        mv.react(e, p, partial, k);
        BodyLayer.Mix m = BodyLayer.MIX.clear();
        m.strength = 0.62F;
        m.walk = mv.moving(partial);
        m.fly = mv.airborne(partial);
        m.busy = mv.landing() * 0.7F;
        m.partial = partial;
        m.world = AnimWorld.inWorld() || PlayerPoser.drawing() == null;
        m.headYaw = headYaw(e, partial);
        BodyLayer.apply(p, e, m);
    }

    /** 体に対する頭の向き(度、+=左) */
    public static float headYaw(LivingEntity e, float partial) {
        return -Mth.wrapDegrees(Mth.rotLerp(partial, e.yHeadRotO, e.yHeadRot) - Mth.rotLerp(partial, e.yBodyRotO, e.yBodyRot));
    }

    /** 体の物理の層。姿勢を解くところまで */
    private void body(LivingEntity e, Pose p, float partial, double now, float st, float mov) {
        BodyLayer.Mix m = BodyLayer.MIX.clear();
        m.partial = partial;
        m.strength = forced != null || forcedSign != null ? 0F : Mth.lerp(st, 0.62F, 1F);
        for (List<Playing> l : List.of(actions, casts)) for (Playing pl : l) m.busy = Math.max(m.busy, pl.weight(now) * (pl.clip.mask == Clip.Mask.ARMS ? 0.3F : 1F));
        m.busy = Math.max(m.busy, signs.weight * 0.5F);
        for (Playing pl : loco) m.loco = Math.max(m.loco, pl.weight(now));
        m.walk = mov * (1F - m.loco);
        if (BodyLayer.wanted(e)) {
            BodyMoves mv = BodyMoves.use(e, st > 0.5F ? BodyMoves.Look.SHINOBI : BodyMoves.Look.HITO, false);
            m.fly = mv.airborne(partial);
            m.busy = Math.max(m.busy, mv.landing() * 0.7F);
        }
        m.world = AnimWorld.inWorld() || PlayerPoser.drawing() == null;
        m.headYaw = headYaw(e, partial);
        BodyLayer.apply(p, e, m);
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
        // 得物を知らない動き（投げる・飲む・ほかの流派の技）が反対の腕を使う間は、柄から手を離す
        if (wield != null && !add && c.mask != Clip.Mask.ADD && !c.bones.containsKey("item_l")) {
            int o = left(e) ? Rig.ITEM_R : Rig.ITEM_L;
            if (c.handLeft != null || c.bones.containsKey(pl.mirror == left(e) ? "arm_l" : "arm_r")) p.scl[o].x *= 1F - w;
        }
        for (int h = 0; h < 2; h++) {
            int src = pl.mirror ? 1 - h : h;
            Clip.Hand hand = src == 0 ? c.handRight : c.handLeft;
            float k = w * arms;
            if (hand != null && hand.pos() != null) {
                float hw = hand.weight() == null ? 1F : hand.weight().sample(t, v).x;
                hand(hand, t, pl.mirror);
                target(p, h, v, q, k * hw, 0F);
            } else if (armBones && !add) p.ikWeight[h] *= 1F - k;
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

    /** @param aim {@link Pose#ikAim} */
    private static void target(Pose p, int h, Vector3f pos, Quaternionf rot, float w, float aim) {
        if (w <= 0F) return;
        float before = p.ikWeight[h], total = before + (1F - before) * w;
        float k = Math.min(1F, w / Math.max(total, 1.0e-4F));
        if (before < 0.001F) k = 1F;
        p.ikPos[h].lerp(pos, k);
        p.ikRot[h].slerp(rot, k);
        p.ikAim[h] = Mth.lerp(k, p.ikAim[h], aim);
        p.ikWeight[h] = total;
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
        out.item[0].identity();
        out.item[1].identity();
        fpGrip = 1F;
        out.camRot.zero();
        out.camPos.zero();
        float st = SignLayer.smooth(Mth.lerp(partial, stanceO, stance));
        if (idle != null && idle.clip.firstPerson != null) fpLayer(out, idle, now, st * idle.weight(now), body, wield != null);
        for (Playing p : loco) if (p.clip.firstPerson != null) fpLayer(out, p, now, p.weight(now), body, false);
        for (Playing p : actions) fpLayer(out, p, now, p.weight(now), body, true);
        for (Playing p : casts) fpLayer(out, p, now, p.weight(now), body, true);
        WirePose.firstPerson(e, out);
        float s = signs.weight;
        if (s > 0F) {
            // 印を結んだまま保つ構え(sign)では、手を画面の下へ降ろして前を見せる
            float low = cast == null || cast.clip.keepSign <= 0F ? 0F : SignLayer.smooth(Mth.clamp((float) (now - cast.start) / 4F, 0F, 1F)) * 6.4F;
            for (int h = 0; h < 2; h++) {
                out.pos[h].lerp(signs.wrist(h, body.slim, v).add(FP_ANCHOR).sub(0F, low, 0F), s);
                out.rot[h].slerp(signs.rot[h], s);
                out.busy[h] += (1F - out.busy[h]) * s;
            }
            out.camRot.add(signs.impact * s * 0.22F, 0F, signs.sway * s * 0.25F);
        }
        if (forced != null) fpLayer(out, forced, now, 1F, body, true);
        if (wield != null) {
            int lead = left(e) ? 1 : 0;
            float g = stowed(lead) || wield.free(e) ? 0F : Mth.lerp(partial, gripO, grip) * fpGrip;
            out.busy[lead] = Math.max(out.busy[lead], Mth.lerp(partial, gripO, grip));
            if (g > 0.001F) wield.reach(out, lead, g);
        }
    }

    /** 一人称で、反対の手が柄を握っている度合い */
    private float fpGrip = 1F;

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
        if (wield != null) {
            Clip.Bone il = c.bones.get("item_l");
            float hold = fp != null && fp.left() != null ? 0F : il != null && il.scl() != null ? Mth.clamp(il.scl().sample(t, v).x, 0F, 1F) : 1F;
            fpGrip = Mth.lerp(Math.min(1F, w), fpGrip, hold);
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
                } else if (fp != null && (src == 0 ? fp.left() : fp.right()) != null) {
                    continue; // 片腕だけの一人称が書かれた動き。もう片方は体の腕をなぞらず、構えのまま（袖が視界をふさぐため）
                } else if (busy && (c.bones.containsKey(src == 0 ? "arm_r" : "arm_l") || c.bones.containsKey(src == 0 ? "forearm_r" : "forearm_l"))) mirrorBody(body, h);
                else continue;
            }
            out.pos[h].lerp(v, k);
            out.rot[h].slerp(q, k);
            if (hand != null && hand.item() != null) {
                SignLayer.euler(hand.item().sample(t, v), q);
                if (pl.mirror) SignLayer.mirror(q);
                out.item[h].slerp(q, k);
            } else out.item[h].slerp(q.identity(), k);
            if (busy) out.busy[h] += (1F - out.busy[h]) * k;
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
