package dev.kiso.ninkai.client.input.move;

import dev.kiso.ninkai.client.camera.CameraKick;
import dev.kiso.ninkai.client.camera.CameraShake;
import dev.kiso.ninkai.client.camera.LeapCamera;
import dev.kiso.ninkai.jutsu.hiden.sumi.SumiSuberi;
import dev.kiso.ninkai.mobility.Mobility;
import dev.kiso.ninkai.mobility.MoveAction;
import dev.kiso.ninkai.mobility.WallProbe;
import dev.kiso.ninkai.ninja.MoveState;
import javax.annotation.Nullable;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * 途切れない流れ: 急降下・滑り込み・跳び越え（docs/MOTION.md 3-2）。{@link MoveEngine} の部品で、速さはどれも次の動きへ9割以上渡す。
 * 速さ（ブロック/tick）は {@code deltaMovement} に持つので、どの動きも前の動きの速さから始まる。
 */
final class Flow {
    /** 滑り込める速さ・止まる速さ */
    private static final double SLIDE_IN = 0.26, SLIDE_OUT = 0.20;
    private static final double TOP = 1.35;

    // ---- しゃがみの押し始めを覚える
    private static int tap, held;
    /** 宙に出てから押し直したか（溜めたまま跳んだ指は、離すまで急降下にしない） */
    private static boolean fresh;
    /** 滑ったまま縁から飛び出した。押し続けていれば、降りた所でまた滑る */
    private static boolean resume;

    // ---- 滑り込み
    private static int slideTicks, slideAir, ban;

    // ---- 急降下
    private static int diveTicks;

    // ---- 跳び越え
    /** @param near 体が物に触れるまで @param far 物の向こうへ抜けるまで @param top 物の高さ */
    record Vault(double near, double far, double top, MoveAction kind) {}
    @Nullable private static Vault vault;
    private static double gone, base;
    private static int count;

    private Flow() {}

    static void reset() {
        tap = held = slideTicks = slideAir = ban = diveTicks = 0;
        fresh = resume = false;
        vault = null;
    }

    static void timers(LocalPlayer p) {
        if (tap > 0) tap--;
        if (ban > 0) ban--;
        boolean down = MoveEngine.sneakHeld;
        if (down && held == 0) {
            tap = 7;
            fresh = !p.onGround();
        }
        held = down ? held + 1 : 0;
        if (!down) resume = false;
        if (p.onGround()) fresh = false;
    }

    // ------------------------------------------------------------ 滑り込み

    static boolean canStand(LocalPlayer p) {
        Vec3 at = p.position();
        return p.level().noBlockCollision(p, p.getDimensions(Pose.STANDING).height() > 1 ? p.getDimensions(Pose.STANDING).makeBoundingBox(at).deflate(1.0E-4)
            : new AABB(at.x - 0.3, at.y, at.z - 0.3, at.x + 0.3, at.y + 1.8, at.z + 0.3).deflate(1.0E-4));
    }

    /** 地上: いま滑り込むか */
    static boolean wantsSlide(LocalPlayer p, Vec3 v) {
        return ban == 0 && (tap > 0 || held > 0 && MoveEngine.sinceLand() <= 2) && v.horizontalDistance() >= SLIDE_IN && !p.isUsingItem();
    }

    /** 水面へ浅く入る時は、しゃがんでいても沈まずに滑る。真下へ近い急降下なら、そのまま潜る */
    static boolean skims(LocalPlayer p) {
        double s = p.getDeltaMovement().horizontalDistance();
        return held > 0 && s >= SLIDE_IN && s > -p.getDeltaMovement().y * 0.4;
    }

    static void startSlide(LocalPlayer p, Vec3 v, double drop) {
        Vec3 h = new Vec3(v.x, 0, v.z);
        double s = h.length();
        // 落ちてきた速さの3割を、前へ滑る速さに変える
        s = Math.max(s, Math.min(TOP, Math.max(s * 1.08 + 0.03, 0.52) + Math.max(0, drop - 0.35) * 0.34));
        Vec3 dir = h.normalize();
        tap = 0;
        slideTicks = slideAir = 0;
        diveTicks = 0;
        MoveEngine.momentum = true;
        MoveEngine.setState(MoveState.SLIDE);
        Mobility.fitBody(p, MoveState.SLIDE);
        p.setDeltaMovement(dir.x * s, Math.min(p.getDeltaMovement().y, -0.0784), dir.z * s);
        MoveFx.act(p, MoveAction.SLIDE, dir, (float) s);
        CameraKick.add(1.2F, 0F, 0F);
    }

    /** @return 滑りが続いたか。false なら、この tick の続き（走り・跳躍）は呼び出し側が決める */
    static boolean slideStep(LocalPlayer p, Vec3 v, boolean ground) {
        Vec3 h = new Vec3(v.x, 0, v.z);
        double s = h.length();
        boolean under = !canStand(p);
        slideTicks++;
        slideAir = ground ? 0 : slideAir + 1;
        boolean stuck = under && p.horizontalCollision && MoveEngine.speed() < 0.05 && slideTicks > 6;
        if (stuck || !under && (s < SLIDE_OUT || !MoveEngine.sneakHeld && slideTicks > 7 || slideAir > 2)) {
            end(p);
            resume = held > 0 && slideAir > 2;
            return false;
        }
        Vec3 dir = s > 0.02 ? h.scale(1 / s) : MoveEngine.wish != Vec3.ZERO ? MoveEngine.wish : Vec3.directionFromRotation(0, p.getYRot());
        if (MoveEngine.wish != Vec3.ZERO) dir = MoveEngine.turn(dir, MoveEngine.wish, MoveEngine.wish.dot(dir) < -0.3 ? 0 : 4.5);
        double brake = MoveEngine.wish.dot(dir) < -0.3 ? 0.03 : 0; // 後ろへ入れると踏ん張る
        // 平らな所ではゆっくり落ち、下りでは増し、上りでは早く落ちる
        double fall = ground ? -MoveEngine.motion().y : 0;
        boolean ink = SumiSuberi.inked(p); // 墨すべりは、氷の上のように長く伸びる
        s = s * (MoveEngine.onWater ? 0.982 : ink ? 0.989 : 0.972) - (ink ? 0.0015 : 0.0025) - brake + (fall > 0 ? fall * 0.12 : fall * 0.10);
        if (s > TOP) s = Math.max(TOP, s * 0.965); // 急降下の勢いは、切り捨てずに少しずつ落ち着かせる
        if (under) s = Math.max(s, 0.30); // 梁の下では必ず向こうへ抜ける
        MoveEngine.momentum = true;
        MoveEngine.move(p, new Vec3(dir.x * s, ground ? Math.min(v.y, -0.0784) : v.y, dir.z * s), MoveEngine.gravity(p));
        return true;
    }

    private static void end(LocalPlayer p) {
        ban = 6;
        MoveEngine.setState(MoveState.NONE);
        Mobility.fitBody(p, MoveState.NONE);
        MoveEngine.momentum = true;
    }

    /** 着地の瞬間。しゃがみを押していれば、受け身ではなく滑り込みで勢いを逃がす。@return 着地を引き受けたか */
    static boolean land(LocalPlayer p, double height, double vy, Vec3 motion) {
        boolean dove = diveTicks > 0;
        diveTicks = 0;
        vault = null;
        Vec3 h = new Vec3(motion.x, 0, motion.z);
        if ((held > 0 || tap > 0) && h.length() >= SLIDE_IN && !p.isUsingItem() && (fresh || dove || resume || tap > 0)) {
            startSlide(p, h, -vy);
            if (height > 5) CameraShake.add(0.18F);
            return true;
        }
        if (dove && h.length() < SLIDE_IN) { // 真下へ突き刺さる
            MoveFx.act(p, MoveAction.LAND_HARD, Vec3.ZERO, (float) Math.max(height, 4));
            CameraShake.add((float) Mth.clamp(0.2 + height * 0.02, 0.2, 0.5));
            return true;
        }
        return false;
    }

    // ------------------------------------------------------------ 急降下

    static boolean diving() {
        return diveTicks > 0;
    }

    static boolean wantsDive(LocalPlayer p) {
        return fresh && held > 0 && diveTicks == 0 && WallProbe.groundBelow(p, p.getBoundingBox(), 3) > 2.2;
    }

    static void startDive(LocalPlayer p, Vec3 v) {
        diveTicks = 1;
        tap = 0;
        MoveEngine.momentum = true;
        vault = null;
        MoveFx.act(p, MoveAction.DIVE, Vec3.directionFromRotation(0, p.getYRot()), 0F);
        CameraKick.add(3.5F, 0F, 0F);
    }

    static boolean diveStep(LocalPlayer p, Vec3 v) {
        Vec3 h = new Vec3(v.x, 0, v.z);
        double s = h.length(), y = v.y;
        if (held == 0) { // 引き起こす: 落ちる速さが前へ流れる
            diveTicks = 0;
            Vec3 dir = MoveEngine.wish != Vec3.ZERO ? MoveEngine.wish : s > 0.1 ? h.scale(1 / s) : Vec3.directionFromRotation(0, p.getYRot());
            double out = Math.min(Math.max(1.3, s), s + Math.max(0, -y) * 0.34);
            CameraKick.add(-2.5F, 0F, 0F);
            p.setDeltaMovement(dir.x * out, y * 0.45, dir.z * out);
            return false;
        }
        diveTicks++;
        MoveEngine.setState(MoveState.DIVE);
        if (diveTicks <= 4) y = Math.min(y, Mth.lerp(diveTicks / 4.0, Math.min(y, 0.1), -0.55)); // 頂点を待たずに頭が下を向く
        if (MoveEngine.wish != Vec3.ZERO) {
            Vec3 dir = s > 0.05 ? MoveEngine.turn(h.scale(1 / s), MoveEngine.wish, 7) : MoveEngine.wish;
            h = dir.scale(s < 0.72 ? Math.min(0.72, s + 0.025) : s * 0.998);
        } else {
            h = h.scale(0.985);
        }
        MoveEngine.move(p, new Vec3(h.x, Math.max(y, -2.4), h.z), 0.115);
        return true;
    }

    static void stopDive() {
        diveTicks = 0;
    }

    // ------------------------------------------------------------ 跳び越え

    /** 進む先に、足を止めずに越えられる物があるか。階段・広い台は含まない（段はそのまま駆け上がる） */
    @Nullable
    static Vault look(LocalPlayer p, Vec3 h) {
        double s = h.length();
        if (s < 0.28) return null;
        Vec3 dir = h.scale(1 / s);
        AABB box = p.getBoundingBox().deflate(0.02, 0, 0.02);
        double near = -1, reach = s * 3.6 + 0.1;
        for (double d = 0.1; d <= reach; d += 0.1) {
            if (!free(p, box, dir, d, 0.62)) {
                near = d - 0.1;
                break;
            }
        }
        if (near < 0) return null;
        double top = 0;
        for (double y = 0.65; y <= 1.62 && top == 0; y += 0.05) if (free(p, box, dir, near + 0.3, y)) top = y;
        if (top == 0) return null;
        // 上の面に沿って、体が通るか・どこで途切れるか
        double far = -1;
        for (double d = near; d <= near + 4.0; d += 0.15) {
            if (!free(p, box, dir, d, top + 0.02)) return null;
            if (d > near + 0.5 && free(p, box, dir, d, 0.62)) {
                far = d;
                break;
            }
        }
        if (far < 0) {
            if (top <= 1.05) return null;
            return new Vault(near, near + 0.7, top, MoveAction.VAULT_CAT); // 1.5段の台へ跳び乗る
        }
        double depth = far - near - 0.56;
        if (depth > 1.3) return new Vault(near, far, top, top > 1.05 ? MoveAction.VAULT_CAT : MoveAction.VAULT_ROLL);
        return new Vault(near, far, top, top > 1.05 || count % 3 == 2 ? MoveAction.VAULT_CAT : MoveAction.VAULT);
    }

    private static boolean free(LocalPlayer p, AABB box, Vec3 dir, double d, double y) {
        return p.level().noBlockCollision(p, box.move(dir.x * d, y, dir.z * d));
    }

    static void begin(LocalPlayer p, Vault v, Vec3 dir) {
        vault = v;
        gone = 0;
        base = p.getY();
        float power = (float) v.top;
        if (v.kind == MoveAction.VAULT && count % 2 == 1) power = -power; // 左右の手を替える
        count++;
        MoveFx.act(p, v.kind, dir, power);
    }

    static boolean vaulting() {
        return vault != null;
    }

    static void stopVault() {
        vault = null;
    }

    /** 跳び越えの間の、この tick の上下の動き。物の上をなめるように通り、抜けたら速く降りる */
    static double vaultY(LocalPlayer p, double s, double vy) {
        Vault v = vault;
        if (v == null) return vy;
        if (gone > v.far + 0.03) { // 体がすっかり抜けてから降りる（縁に足を置くと吸い付いてしまう）
            vault = null;
            return Math.min(vy, -0.10);
        }
        gone += s;
        double k = v.near < 0.12 ? 1 : Math.min(1, gone / v.near);
        return base + (v.top + 0.05) * Math.sin(k * Math.PI / 2) - p.getY();
    }

    /** 跳び越えて物の向こうへ降りる間の重力の倍率 */
    static double heavy() {
        return 1.45;
    }

    static void lookUp(LocalPlayer p, float charge, Vec3 dir) {
        if (charge > 0.5F) LeapCamera.start(p, dir, charge);
    }
}
