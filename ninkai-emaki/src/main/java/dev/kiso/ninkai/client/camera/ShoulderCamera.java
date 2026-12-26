package dev.kiso.ninkai.client.camera;

import dev.kiso.ninkai.client.input.MoveClientConfig;
import dev.kiso.ninkai.client.input.move.MoveEngine;
import dev.kiso.ninkai.ninja.MoveState;
import dev.kiso.ninkai.ninja.NinjaStatus;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/**
 * 肩越し三人称と、全視点に共通の「体の動きに応じたカメラの動き」（段差ならし・着地の沈み・傾き）。
 * カメラの向きは常にプレイヤーの視線と同じ。位置だけを肩へずらす。
 */
public final class ShoulderCamera {
    private static final double RADIUS = 0.2;

    /** 利用者が肩越しを選んでいるか。F5 で視点を変えたら解除される */
    private static boolean shoulder;
    private static boolean wantShoulder;
    private static CameraType before = CameraType.FIRST_PERSON;

    // ---- なめらかに動く値
    private static Vec3 anchor;
    private static double side, distance = 3, roll;
    private static boolean swapped;
    private static double sideBlocked, sideFree, sinceSwap = 10;
    private static double softUntil = -1;

    // ---- 段差と着地
    private static double step, stepO;
    /** 続いている坂や階段の、1tick あたりの上り下り。ここからの外れだけをならす（全部ならすと、速い階段で体が段に埋まる） */
    private static double climb;
    private static boolean stepGround;
    private static double dip, dipV;

    private static double lastDistance = 4;

    private ShoulderCamera() {}

    // ------------------------------------------------------------ 切り替え

    /** V: 一人称 ↔ 肩越し */
    public static void cycle() {
        Minecraft mc = Minecraft.getInstance();
        boolean on = !(shoulder && mc.options.getCameraType() == CameraType.THIRD_PERSON_BACK);
        wantShoulder = on;
        set(mc, on);
    }

    private static void set(Minecraft mc, boolean on) {
        shoulder = on;
        apply(mc, on ? CameraType.THIRD_PERSON_BACK : CameraType.FIRST_PERSON);
        if (on) {
            distance = 0.6; // 目の位置から後ろへ引いていく
            side = 0;
            anchor = null;
            swapped = false;
        }
    }

    private static void apply(Minecraft mc, CameraType type) {
        CameraType old = mc.options.getCameraType();
        if (old == type) return;
        mc.options.setCameraType(type);
        if (old.isFirstPerson() != type.isFirstPerson()) mc.gameRenderer.checkEntityPostEffect(type.isFirstPerson() ? mc.getCameraEntity() : null);
        mc.levelRenderer.needsUpdate();
    }

    public static void ninjaModeChanged(boolean on) {
        Minecraft mc = Minecraft.getInstance();
        if (on) {
            if (shoulder) return; // 復活や入り直しで、もう一度知らされることがある
            before = mc.options.getCameraType();
            if (MoveClientConfig.SHOULDER.get() && before == CameraType.FIRST_PERSON && (wantShoulder || MoveClientConfig.SHOULDER_BY_DEFAULT.get())) set(mc, true);
        } else if (shoulder) {
            shoulder = false;
            apply(mc, before); // 忍モードの外の視点は、入る前のまま返す
        }
    }

    /** 術装モードなどが三人称を求める時。終わったら restore() で戻す */
    public static void requestThirdPerson() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.options.getCameraType().isFirstPerson()) set(mc, true);
    }

    public static void restoreFirstPerson() {
        if (shoulder && !wantShoulder) set(Minecraft.getInstance(), false);
    }

    /** いま肩越しで描いているか */
    public static boolean active() {
        Minecraft mc = Minecraft.getInstance();
        return shoulder && MoveClientConfig.SHOULDER.get() && mc.player != null && mc.options.getCameraType() == CameraType.THIRD_PERSON_BACK
            && mc.getCameraEntity() == mc.player && NinjaStatus.of(mc.player).ninjaMode;
    }

    /** カメラと体の距離。近すぎる時は体を描かない */
    static double bodyDistance() {
        return lastDistance;
    }

    // ------------------------------------------------------------ 体の動きへの反応

    /** 着地。strength 0..1.4 */
    public static void landed(float strength) {
        dipV -= strength * 3.2;
    }

    /** 瞬間移動の直後、カメラを一瞬で飛ばさず素早く滑らせる */
    public static void snapSoft() {
        softUntil = CameraClock.seconds() + 0.35;
    }

    static void tick(Minecraft mc) {
        if (shoulder && mc.options.getCameraType() != CameraType.THIRD_PERSON_BACK) {
            shoulder = false; // F5 で変えられた。以後はバニラの視点に従う
            wantShoulder = false;
        }
        LocalPlayer p = mc.player;
        stepO = step;
        step *= 0.58;
        if (Math.abs(step) < 0.002) step = 0;
        if (p != null) {
            double dy = p.getY() - p.yo;
            boolean ground = p.onGround();
            double most = MoveEngine.state() == MoveState.DASH || MoveEngine.state() == MoveState.SHIKKU || MoveEngine.speed() > 0.7 ? 2.6 : 1.3; // 速いほど、1tick に何段も上る
            if (MoveClientConfig.STEP_SMOOTH.get() && NinjaStatus.of(p).ninjaMode && ground && stepGround && Math.abs(dy) > 0.2 && Math.abs(dy) < most) {
                step = Mth.clamp(step - (dy - climb) * 0.75, -0.9, 0.9);
            }
            climb = ground && stepGround && Math.abs(dy) < most ? climb + (dy - climb) * 0.45 : 0;
            stepGround = ground;
        }
    }

    /** 一人称・三人称共通: 傾き（度） */
    static float roll(double dt, LocalPlayer p) {
        double target = 0;
        if (NinjaStatus.of(p).ninjaMode) {
            MoveState s = MoveEngine.state();
            if (s == MoveState.WALL_RUN_LEFT) target = 11;
            else if (s == MoveState.WALL_RUN_RIGHT) target = -11;
        }
        roll += (target - roll) * CameraClock.approach(target == 0 ? 7 : 11, dt);
        double k = MoveClientConfig.ROLL.get();
        boolean first = Minecraft.getInstance().options.getCameraType().isFirstPerson();
        double max = (first ? FlightCamera.FIRST : FlightCamera.THIRD) * Math.max(1, k);
        return (float) Mth.clamp((roll + FlightCamera.roll()) * k, -max, max);
    }

    static double stepOffset(float partial) {
        return Mth.lerp(partial, stepO, step);
    }

    /** 段差ならしと着地の沈みによる、カメラの高さのずれ */
    private static double crouch;

    private static double bodyOffset(double dt, float partial) {
        for (int n = (int) Math.ceil(dt / 0.008); n > 0; n--) {
            double h = dt / Math.ceil(dt / 0.008);
            dipV += (-230 * dip - 22 * dipV) * h;
            dip += dipV * h;
        }
        return stepOffset(partial) + Mth.clamp(dip, -0.55, 0.2) * MoveClientConfig.KICK.get();
    }

    // ------------------------------------------------------------ 位置

    /**
     * {@code Camera.setup} の最後に呼ばれ、カメラの位置を決める。
     * @param eye 補間済みの目の位置 @param current バニラが決めた位置
     */
    static Vec3 position(LocalPlayer p, Vec3 eye, Vec3 current, float yaw, float pitch, float partial, double dt) {
        double lift = bodyOffset(dt, partial);
        if (!active()) {
            anchor = null;
            boolean first = Minecraft.getInstance().options.getCameraType().isFirstPerson();
            if (first && lift != 0) return current.add(0, clearance(p, current, lift), 0);
            return current;
        }
        double smooth = MoveClientConfig.FOLLOW_SMOOTH.get();
        if (anchor == null || anchor.distanceToSqr(eye) > (softUntil > CameraClock.seconds() ? 40 * 40 : 6 * 6)) anchor = eye;
        boolean soft = softUntil > CameraClock.seconds();
        double kh = soft ? 14 : Mth.lerp(smooth, 60, 17), kv = soft ? 14 : Mth.lerp(smooth, 45, 11);
        double fh = smooth <= 0 && !soft ? 1 : CameraClock.approach(kh, dt), fv = smooth <= 0 && !soft ? 1 : CameraClock.approach(kv, dt);
        anchor = new Vec3(Mth.lerp(fh, anchor.x, eye.x), Mth.lerp(fv, anchor.y, eye.y), Mth.lerp(fh, anchor.z, eye.z));
        if (!soft) { // 速くても体が画面から逃げないよう、遅れに上限を付ける
            Vec3 lag = anchor.subtract(eye);
            double max = 0.9 * smooth + 0.05;
            if (lag.lengthSqr() > max * max) anchor = eye.add(lag.normalize().scale(max));
        }

        Vec3 look = Vec3.directionFromRotation(pitch, yaw);
        Vec3 right = Vec3.directionFromRotation(0, yaw + 90);
        double fly = FlightCamera.away(); // 飛ぶほど引いて、体を画面の真ん中へ
        // 滑り込みで目が地面すれすれでも、画面は体と行く手を見下ろせる高さに残す（下り坂で地面へめり込まない）
        double low = MoveEngine.state() == dev.kiso.ninkai.ninja.MoveState.SLIDE ? Math.max(0, 1.25 - (eye.y - p.getPosition(partial).y)) : 0;
        crouch += (low - crouch) * CameraClock.approach(low > crouch ? 14 : 9, dt);
        double height = MoveClientConfig.SHOULDER_HEIGHT.get() + fly * 0.35 + crouch;
        Vec3 pivot = anchor.add(0, clearance(p, anchor, height + lift * 0.6), 0);

        double want = MoveClientConfig.SHOULDER_SIDE.get() * (MoveClientConfig.SHOULDER_LEFT.get() ? -1 : 1);
        updateSwap(p, pivot, right, want, dt);
        double sideWant = (swapped ? -want : want) * (1 - fly * 0.85);
        side += (sideWant - side) * CameraClock.approach(9, dt);
        Vec3 sidePoint = pivot.add(right.scale(side * sweep(p, pivot, right.scale(side))));

        double speed = Mth.clamp((MoveEngine.speed() - 0.2) / 0.4, 0, 1.5);
        double wantDist = MoveClientConfig.SHOULDER_DISTANCE.get() + speed * 0.45 + (LockOn.target() != null ? 0.35 : 0) + fly * 2.9 - (MoveEngine.state() == MoveState.WALL_RUN_LEFT || MoveEngine.state() == MoveState.WALL_RUN_RIGHT ? 0.55 : 0);
        Vec3 boom = look.scale(-wantDist);
        MoveState move = MoveEngine.state();
        boolean along = move == MoveState.WALL_RUN_LEFT || move == MoveState.WALL_RUN_RIGHT;
        double aside = MoveEngine.speed() > 0.3 && MoveEngine.inFlow() ? glance(p, sidePoint, boom, right) : 0;
        if (along) aside = move == MoveState.WALL_RUN_RIGHT ? Math.min(aside, -1.05) : Math.max(aside, 1.05); // 壁走り: 壁と反対へ半歩退いて、走る体を画面の真ん中に
        slip += (aside - slip) * CameraClock.approach(Math.abs(aside) > Math.abs(slip) || aside * slip < 0 ? 20 : 4, dt);
        if (Math.abs(slip) > 0.02) boom = boom.add(right.scale(slip));
        double free = wantDist * sweep(p, sidePoint, boom);
        // 壁が来たら即座に寄り、離れたらゆっくり戻る。逆にすると壁の中が見えてしまう
        // ただし、速く駆けていて画面がまだ空いた所にある間は、数こまかけて寄る（柱や角をかすめただけで跳ねない）
        boolean rush = MoveEngine.speed() > 0.3 && MoveEngine.inFlow() && open(p, sidePoint.add(boom.scale(distance / wantDist)));
        distance = free < distance ? rush ? distance + (free - distance) * CameraClock.approach(18, dt) : free : distance + (free - distance) * CameraClock.approach(5.5, dt);
        Vec3 out = sidePoint.add(boom.scale(distance / wantDist));
        lastDistance = out.distanceTo(eye);
        return out;
    }

    /** 壁ぎわを駆ける時の、カメラの横への逃げ（ブロック）。壁で体へ寄り切る前に、空いた側へ滑る */
    private static double slip;

    /** 引いた先が壁に当たる時、横へどれだけずらせば引けるか */
    private static double glance(LocalPlayer p, Vec3 from, Vec3 boom, Vec3 right) {
        boolean l = clear(p, from, boom.add(right.scale(-0.55))), r = clear(p, from, boom.add(right.scale(0.55)));
        if (l && r || !l && !r && clear(p, from, boom)) return 0;
        for (double d = 0.4; d <= 3.2; d += 0.4) {
            if (!l && clear(p, from, boom.add(right.scale(d + 0.45)))) return d;
            if (!r && clear(p, from, boom.add(right.scale(-d - 0.45)))) return -d;
        }
        return 0;
    }

    /** 画面を置く所が、ブロックの中でない */
    private static boolean open(Entity e, Vec3 at) {
        return e.level().noBlockCollision(null, net.minecraft.world.phys.AABB.ofSize(at, RADIUS * 2, RADIUS * 2, RADIUS * 2));
    }

    private static boolean clear(Entity e, Vec3 from, Vec3 d) {
        return e.level().clip(new ClipContext(from, from.add(d), ClipContext.Block.VISUAL, ClipContext.Fluid.NONE, e)).getType() == HitResult.Type.MISS;
    }

    /** カメラ側の肩に壁があれば反対の肩へ移り、空いたら戻る */
    private static void updateSwap(LocalPlayer p, Vec3 pivot, Vec3 right, double want, double dt) {
        sinceSwap += dt;
        if (!MoveClientConfig.SHOULDER_AUTO_SWAP.get() || Math.abs(want) < 0.05) {
            swapped = false;
            return;
        }
        MoveState s = MoveEngine.state();
        boolean wallOnHome = want > 0 ? s == MoveState.WALL_RUN_RIGHT : s == MoveState.WALL_RUN_LEFT;
        double home = sweep(p, pivot, right.scale(want * 1.25)), other = sweep(p, pivot, right.scale(-want * 1.25));
        boolean blocked = home < 0.7 || wallOnHome;
        sideBlocked = blocked ? sideBlocked + dt : 0;
        sideFree = blocked ? 0 : sideFree + dt;
        if (!swapped && other > home && (sideBlocked > 0.18 || wallOnHome) && sinceSwap > 0.6) {
            swapped = true;
            sinceSwap = 0;
        } else if (swapped && (sideFree > 0.9 || other < 0.5 && home > other) && sinceSwap > 0.6) {
            swapped = false;
            sinceSwap = 0;
        }
    }

    /** 太さのある線で d だけ動かし、ぶつからずに進める割合を返す */
    static double sweep(Entity e, Vec3 from, Vec3 d) {
        double len = d.length();
        if (len < 1.0E-4) return 1;
        Vec3 dir = d.scale(1 / len);
        Vec3 u = Math.abs(dir.y) > 0.9 ? new Vec3(1, 0, 0) : new Vec3(0, 1, 0);
        Vec3 a = dir.cross(u).normalize().scale(RADIUS * 0.7), b = dir.cross(a.normalize()).scale(RADIUS * 0.7);
        double best = len;
        for (int i = 0; i < 5; i++) {
            Vec3 o = i == 0 ? Vec3.ZERO : a.scale((i & 1) == 0 ? 1 : -1).add(b.scale((i & 2) == 0 ? 1 : -1));
            HitResult hit = e.level().clip(new ClipContext(from.add(o), from.add(o).add(dir.scale(len + RADIUS)), ClipContext.Block.VISUAL, ClipContext.Fluid.NONE, e));
            if (hit.getType() != HitResult.Type.MISS) best = Math.min(best, Math.max(0, hit.getLocation().distanceTo(from.add(o)) - RADIUS));
        }
        return best / len;
    }

    private static double clearance(Entity e, Vec3 from, double lift) {
        return Math.abs(lift) < 1.0E-4 ? 0 : lift * sweep(e, from, new Vec3(0, lift, 0));
    }

    static void clear() {
        if (shoulder) { // 肩越しのまま出たら、視点を元に戻しておく
            shoulder = false;
            apply(Minecraft.getInstance(), before);
        }
        anchor = null;
        step = stepO = climb = dip = dipV = roll = slip = 0;
    }
}
