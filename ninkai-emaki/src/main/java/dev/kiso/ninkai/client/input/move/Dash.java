package dev.kiso.ninkai.client.input.move;

import dev.kiso.ninkai.client.camera.CameraKick;
import dev.kiso.ninkai.client.camera.LockOn;
import dev.kiso.ninkai.client.input.MoveClientConfig;
import dev.kiso.ninkai.client.input.NinjaKeys;
import dev.kiso.ninkai.combat.Allies;
import dev.kiso.ninkai.mobility.MobilityConfig;
import dev.kiso.ninkai.mobility.MoveAction;
import dev.kiso.ninkai.mobility.MoveCues;
import dev.kiso.ninkai.ninja.MoveState;
import dev.kiso.ninkai.ninja.NinjaData;
import javax.annotation.Nullable;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

/**
 * 瞬身（docs/MOTION.md 3-1）。前＝疾駆、左右＝横疾り、後ろ＝飛び退き、斜めはその間。{@link MoveEngine} の部品。
 *
 * <p>押した tick にもう体が動き、2tick 目がいちばん速い。終わりの速さは次の動きへ渡し、止まるのは指を全部離した時だけで、その時も足で滑ってから止まる。
 * 終わってすぐ向きを変えると、待たずに次が出る（稲妻走り）。前へ出たまま押し続けると、忍走りより速い疾駆が続く。
 */
final class Dash {
    private static final int BUFFER = 6;
    /** 進む距離の配分。最後の値が、次の動きへ渡る速さになる */
    private static final double[] FRONT = {0.76, 1.0, 1.0, 0.86, 0.73, 0.62}, SIDE = {0.86, 1.0, 0.88, 0.64, 0.46}, BACK = {0.92, 1.0, 0.86, 0.66, 0.48, 0.34, 0.22};
    /** 1回の当たり判定で動く最大の量。速くても階段を1段ずつ拾う */
    static final double GRAIN = 0.45;

    // ---- 押した事を覚える
    private static int buffer, cooldown;
    /** 押したまま離していない（疾駆が続く） */
    private static boolean held;

    // ---- いまの瞬身
    @Nullable private static double[] curve;
    private static int tick;
    private static double reach, sum;
    private static Vec3 dir = Vec3.ZERO, left = Vec3.ZERO;
    /** 体に対する向き（度。0=前、+=右） */
    private static float rel;
    private static boolean fromGround;
    private static double before;
    /** 狙いを定めた相手。横へは、この相手との間合いを保って回り込む */
    @Nullable private static LivingEntity foe;
    private static double toward, around;
    /** 走りながら打った相手と、その後しばらくの見張り */
    @Nullable private static LivingEntity struck;
    private static int near;

    // ---- 稲妻走り
    private static int count, window;

    // ---- 踏ん張り
    private static int brake;
    private static boolean must;
    /** 横へ走り抜けた後、歩みへ落ち着くまで */
    private static int settle;

    private Dash() {}

    // ------------------------------------------------------------ 外から見えるもの

    static boolean active() { return curve != null; }
    static int cooling() { return cooldown; }
    static boolean asked() { return buffer > 0; }
    static void ask() { buffer = BUFFER; }
    static void forget() { buffer = 0; }

    /** 視点から見て横へ走っている割合 -1..1（+=右）。瞬身の間だけ */
    static double sway(LocalPlayer p) {
        if (curve == null) return 0;
        Vec3 r = Vec3.directionFromRotation(0, p.getYRot() + 90);
        return (dir.x * r.x + dir.z * r.z) * (1 + 0.18 * (count - 1));
    }

    static void stop() {
        curve = null;
        foe = null;
        brake = 0;
    }

    static void reset() {
        stop();
        buffer = cooldown = count = window = near = 0;
        struck = null;
        held = false;
    }

    /** サーバーが認めなかった */
    static void refused(LocalPlayer p) {
        held = false;
        window = count = 0;
        if (curve == null) return;
        stop();
        p.setDeltaMovement(p.getDeltaMovement().multiply(0.3, 1, 0.3));
    }

    static void timers() {
        if (buffer > 0) buffer--;
        if (window > 0) window--;
        if (settle > 0) settle--;
        if (cooldown > 0 && --cooldown == 0 && curve == null) count = 0;
        if (!NinjaKeys.DASH.isDown()) held = false;
    }

    /** 疾駆を続けているか（地上で前へ走りながら、押し続けている） */
    static boolean boosting(LocalPlayer p) {
        if (!held || curve != null || brake > 0 || !MoveEngine.running || MoveEngine.forward <= 0) return false;
        if (p.isCreative() || NinjaData.of(p).stamina > 2F) return true;
        held = false;
        return false;
    }

    // ------------------------------------------------------------ 出だし

    /** @return この tick から走り出したか */
    static boolean tryStart(LocalPlayer p, boolean ground, boolean wet) {
        if (curve != null) return false;
        Vec3 want = MoveEngine.wish;
        boolean linked = linked(p, want, ground);
        if (buffer == 0 && !(linked && held && turnedKeys(p, want))) return false;
        if (cooldown > 0 && !linked || wet || !MoveEngine.free(p)) return false;
        if (!ground && !MoveEngine.airDashLeft()) {
            buffer = 0;
            return false;
        }
        buffer = 0;
        if (!p.isCreative() && NinjaData.of(p).stamina < MobilityConfig.dashStamina()) {
            MoveEngine.fail(p, "msg.ninkai.stamina");
            window = count = 0;
            return false;
        }
        Vec3 d = want != Vec3.ZERO ? want : Vec3.directionFromRotation(0, p.getYRot()).scale(MoveClientConfig.NEUTRAL_DASH_BACK.get() ? -1 : 1);
        begin(p, MoveEngine.awayFromWall(d), ground, linked);
        return true;
    }

    /** 稲妻走り: 終わってすぐ、別の向きへ */
    private static boolean linked(LocalPlayer p, Vec3 want, boolean ground) {
        return window > 0 && count > 0 && count < MobilityConfig.dashChain() && ground && want != Vec3.ZERO && want.dot(dir) < MoveCues.CHAIN_TURN;
    }

    /** 押したまま、方向のキーだけを大きく替えた */
    private static boolean turnedKeys(LocalPlayer p, Vec3 want) {
        return Math.abs(Mth.wrapDegrees(MoveCues.side(p.getYRot(), want) - rel)) >= 60F;
    }

    private static void begin(LocalPlayer p, Vec3 d, boolean ground, boolean linked) {
        count = linked ? count + 1 : 1;
        near = 0;
        struck = null;
        rel = MoveCues.side(p.getYRot(), d);
        dir = d;
        float a = Math.abs(rel);
        curve = a <= 67.5F ? FRONT : a <= 112.5F ? SIDE : BACK;
        sum = 0;
        for (double w : curve) sum += w;
        double front = MobilityConfig.dashFront(), side = MobilityConfig.dashSide();
        reach = a <= 90F ? Mth.lerp(Math.pow(a / 90, 1.3), front, side) : side * (1 - 0.14 * (a - 90) / 90);
        tick = 0;
        window = settle = 0;
        brake = 0;
        fromGround = ground;
        before = p.getDeltaMovement().horizontalDistance();
        held = true;
        cooldown = MobilityConfig.dashCooldown();
        aim(p);
        MoveEngine.dashing(p, ground);
        MoveFx.act(p, MoveAction.DASH, d, count - 1 + (ground ? 0 : MoveCues.AIR));
        CameraKick.add(a <= 67.5F ? 1.6F : a > 112.5F ? -1.4F : 0.5F, 0F, 0F);
    }

    /** 狙いを定めていれば、相手へ寄る分と回り込む分に分ける */
    private static void aim(LocalPlayer p) {
        foe = LockOn.target();
        if (foe == null) return;
        Vec3 to = foe.position().subtract(p.position()).multiply(1, 0, 1);
        if (to.lengthSqr() < 0.25 || to.lengthSqr() > 40 * 40) {
            foe = null;
            return;
        }
        Vec3 n = to.normalize();
        toward = dir.dot(n);
        around = -dir.x * n.z + dir.z * n.x;
        double off = Math.toRadians(MoveCues.side(p.getYRot(), n));
        if (Math.abs(off) < 0.7) { // 視点は相手を少し遅れて追う。キーの向きを、視点からではなく相手から測る
            toward = Math.cos(Math.toRadians(rel));
            around = Math.sin(Math.toRadians(rel));
        }
    }

    /** 走りながら打つ: 行く手に相手がいれば、通り過ぎずに間合いの内で足を止める */
    static void strike(LocalPlayer p) {
        if (curve == null || foe != null || Math.abs(rel) > 67.5F) return;
        double best = 9;
        for (LivingEntity e : p.level().getEntitiesOfClass(LivingEntity.class, p.getBoundingBox().expandTowards(dir.scale(8)).inflate(1.2, 0.8, 1.2), e -> e.isPickable() && Allies.canHarm(p, e))) {
            Vec3 to = e.position().subtract(p.position()).multiply(1, 0, 1);
            double r = to.length();
            if (r < 0.9 || r >= best || to.dot(dir) < r * 0.86 || !p.hasLineOfSight(e)) continue;
            best = r;
            foe = e;
        }
        toward = 1;
        around = 0;
        struck = foe;
        near = 14;
    }

    /** 相手の前で止まる位置（体の中心どうし） */
    private static double gap(LivingEntity e) { return 1.35 + e.getBbWidth() * 0.5; }

    /** 打撃の踏み込みはサーバーが少し前の位置から決めるので、もう詰めてあれば行き過ぎる。残りの間合いの分だけ進ませる */
    static Vec3 spacing(LocalPlayer p, Vec3 v) {
        if (near == 0 || struck == null) return v;
        if (--near == 0 || !struck.isAlive()) {
            struck = null;
            return v;
        }
        if (curve != null && Math.hypot(v.x - left.x, v.z - left.z) <= 0.06) return v; // 瞬身そのものの速さ
        double x = struck.getX() - p.getX(), z = struck.getZ() - p.getZ(), r = Math.sqrt(x * x + z * z);
        if (r < 0.05) return v;
        double go = (v.x * x + v.z * z) / r, most = Math.max(0, r - gap(struck)) / 2.8;
        if (go <= most) return v;
        Vec3 out = v.add(x / r * (most - go), 0, z / r * (most - go));
        p.setDeltaMovement(out);
        return out;
    }

    // ------------------------------------------------------------ 走っている間

    /** @return この tick の動きを済ませたか。false なら続き（跳躍・滑り込み・外からの力）を本体が決める */
    static boolean step(LocalPlayer p) {
        Vec3 v = p.getDeltaMovement();
        if (tick > 0) {
            if (Math.hypot(v.x - left.x, v.z - left.z) > 0.06 || v.y > 0.1) { // 踏み込み・打ち上げなど、外からの力へ譲る
                end(p);
                return false;
            }
            if (MoveEngine.jumpBuffer > 0 && fromGround) { // 勢いを乗せた大跳躍
                end(p);
                if (MoveEngine.forward > 0) MoveEngine.running = true; // 着いた足は、そのまま走りへ続く
                MoveEngine.leapOut(p, dir.scale(Math.max(0.92, before)));
                return true;
            }
            if (tick >= 2 && p.onGround() && Flow.wantsSlide(p, v)) { // そのまま滑り込む
                end(p);
                p.setDeltaMovement(dir.scale(Math.min(0.98, v.horizontalDistance())));
                return false;
            }
        }
        Vec3 go = path(p, curve[tick] / sum * reach);
        boolean hit = glide(p, go);
        double s = go.horizontalDistance();
        if (s > 0.05) dir = new Vec3(go.x / s, 0, go.z / s);
        if (hit && MoveEngine.forward > 0 && Math.abs(rel) <= 67.5F && MoveEngine.meetWall(p, dir.scale(0.8))) {
            end(p);
            return true;
        }
        if (++tick >= curve.length) finish(p, Math.min(s, 1));
        left = p.getDeltaMovement();
        return true;
    }

    private static Vec3 path(LocalPlayer p, double s) {
        if (foe == null || !foe.isAlive()) return dir.scale(s);
        Vec3 to = foe.position().subtract(p.position());
        double r = to.horizontalDistance(), near = gap(foe);
        if (r < 0.4) return dir.scale(s);
        double nx = to.x / r, nz = to.z / r, out = Math.max(Math.min(r, near), r - toward * s);
        double turn = Mth.clamp(around * s / Math.max(0.8, (r + out) / 2), -1.3, 1.3), c = Math.cos(turn), n = Math.sin(turn);
        // 相手から見た今の位置を、右手の側へ turn だけ回す
        return new Vec3(foe.getX() + (-nx * c - nz * n) * out - p.getX(), 0, foe.getZ() + (-nz * c + nx * n) * out - p.getZ());
    }

    /** 細かく刻んで動く。@return 何かに当たったか */
    private static boolean glide(LocalPlayer p, Vec3 go) {
        int n = Math.max(1, (int) Math.ceil(go.horizontalDistance() / GRAIN));
        boolean hit = false;
        for (int i = 0; i < n; i++) {
            MoveEngine.move(p, new Vec3(go.x / n, p.onGround() ? -0.0784 : 0, go.z / n), 0);
            hit |= p.horizontalCollision;
        }
        p.setDeltaMovement(go.x, p.onGround() ? -0.0784 : 0, go.z);
        return hit;
    }

    private static void end(LocalPlayer p) {
        curve = null;
        foe = null;
        MoveEngine.momentum = true;
        MoveEngine.setState(MoveState.NONE);
    }

    /** 走り切った。指の残り方で、走り・横走り・踏ん張りのどれかへ渡す */
    private static void finish(LocalPlayer p, double s) {
        boolean ground = p.onGround(), front = Math.abs(rel) <= 67.5F, last = count >= MobilityConfig.dashChain() && count > 1;
        Vec3 want = MoveEngine.wish;
        boolean keep = want != Vec3.ZERO && !MoveEngine.sneakHeld && want.dot(dir) > -0.3;
        boolean met = foe != null && toward > 0.7 && foe.isAlive() && foe.position().subtract(p.position()).horizontalDistance() < 1.8 + foe.getBbWidth() * 0.5;
        window = last || !ground ? 0 : MobilityConfig.dashWindow();
        end(p);
        if (met) { // 相手の目の前。押し込まずに、そこで構える
            MoveEngine.running = false;
            out(p, 0.08);
            return;
        }
        double run = MoveEngine.runSpeed(p);
        if (!ground) {
            if (keep && front && MoveEngine.forward > 0) MoveEngine.running = true; // 着いた足は、そのまま走りへ続く
            out(p, Math.max(keep ? Math.max(run, 0.62) : 0.34, keep ? Math.min(1.2, before * 0.95) : 0));
            return;
        }
        if (keep && !last) {
            if (front && MoveEngine.forward > 0) MoveEngine.running = true;
            out(p, front ? Math.max(boost(p), Math.min(1.2, before * 0.95)) : MoveEngine.running ? run : s);
            MoveEngine.setState(MoveEngine.running ? MoveState.NINJA_RUN : MoveState.NONE);
            settle = 9;
            return;
        }
        startBrake(p, dir.scale(Math.max(s, last ? 0.62 : 0.4)), last);
    }

    /** 走りへ続かない瞬身の後: 足を滑らせながら、歩みの速さへ落ち着く */
    static Vec3 settle(LocalPlayer p, Vec3 h, double target) {
        double s = h.length();
        if (settle == 0 || s <= target || s < 0.05) return h;
        double go = Math.max(target, s * 0.84);
        LivingEntity e = LockOn.target();
        if (e != null && Math.abs(Math.abs(rel) - 90) < 22.5F) { // 相手を回り込んだ後の足も、円の上へ流す
            Vec3 to = e.position().subtract(p.position()).multiply(1, 0, 1);
            double r = to.length();
            if (r > 1) {
                double a = Math.signum(rel) * go / r, nx = to.x / r, nz = to.z / r;
                return new Vec3(nx * (1 - Math.cos(a)) * r - nz * Math.sin(a) * r, 0, nz * (1 - Math.cos(a)) * r + nx * Math.sin(a) * r);
            }
        }
        return h.scale(go / s);
    }

    /** 疾駆の速さ */
    static double boost(LocalPlayer p) {
        return MoveEngine.runSpeed(p) * Math.max(1, MobilityConfig.boostSpeed() / MobilityConfig.runSpeed());
    }

    private static void out(LocalPlayer p, double s) {
        p.setDeltaMovement(dir.x * s, p.onGround() ? -0.0784 : 0, dir.z * s);
    }

    // ------------------------------------------------------------ 踏ん張って止まる

    /** 速く走ったまま指を全部離したか */
    static boolean wantsBrake(LocalPlayer p, Vec3 v, boolean ground) {
        return brake == 0 && curve == null && ground && MoveEngine.wish == Vec3.ZERO && !MoveEngine.sneakHeld && MoveEngine.jumpBuffer == 0 && v.horizontalDistance() > 0.56
            && (MoveEngine.state() == MoveState.NINJA_RUN || MoveEngine.state() == MoveState.SHIKKU);
    }

    static void startBrake(LocalPlayer p, Vec3 v, boolean forced) {
        double s = v.horizontalDistance();
        dir = new Vec3(v.x / s, 0, v.z / s);
        brake = forced ? 9 : 7;
        must = forced;
        rel = MoveCues.side(p.getYRot(), dir);
        p.setDeltaMovement(v.x, -0.0784, v.z);
        MoveEngine.momentum = true;
        MoveEngine.setState(MoveState.NONE);
        if (Math.abs(rel) <= 112.5F) MoveFx.act(p, MoveAction.BRAKE, dir, (float) s * (forced ? 1.35F : 1F)); // 飛び退きの着地は、技の動きの中に入っている
    }

    /** @return 滑りが続いたか */
    static boolean brakeStep(LocalPlayer p, Vec3 v, boolean ground) {
        if (brake <= 0) return false;
        boolean move = MoveEngine.wish != Vec3.ZERO && (!must || brake < 4);
        if (!ground || move || MoveEngine.jumpBuffer > 0 || Flow.wantsSlide(p, v) || !MoveEngine.free(p)) {
            brake = 0;
            if (move && MoveEngine.forward > 0) MoveEngine.running = true;
            return false;
        }
        brake--;
        double k = must ? 0.84 : 0.78;
        MoveEngine.move(p, new Vec3(v.x * k, Math.min(v.y, -0.0784), v.z * k), MoveEngine.gravity(p));
        MoveEngine.setState(MoveState.NONE);
        return true;
    }
}
