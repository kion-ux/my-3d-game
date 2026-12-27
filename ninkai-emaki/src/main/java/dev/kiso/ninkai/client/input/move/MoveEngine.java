package dev.kiso.ninkai.client.input.move;

import dev.kiso.ninkai.client.camera.CameraKick;
import dev.kiso.ninkai.client.camera.CameraShake;
import dev.kiso.ninkai.client.camera.ShoulderCamera;
import dev.kiso.ninkai.client.input.MoveClientConfig;
import dev.kiso.ninkai.jutsu.CastState;
import dev.kiso.ninkai.mobility.Mobility;
import dev.kiso.ninkai.mobility.MobilityConfig;
import dev.kiso.ninkai.mobility.MobilityNet.ActionPayload;
import dev.kiso.ninkai.mobility.MobilityNet.CommandPayload;
import dev.kiso.ninkai.mobility.MobilityNet.StatePayload;
import dev.kiso.ninkai.mobility.MoveAction;
import dev.kiso.ninkai.mobility.WallProbe;
import dev.kiso.ninkai.mobility.WaterSurface;
import dev.kiso.ninkai.ninja.MoveState;
import dev.kiso.ninkai.ninja.NinjaData;
import dev.kiso.ninkai.ninja.NinjaStatus;
import javax.annotation.Nullable;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.Input;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * 本人の移動の先読み。忍モード中の走り・跳躍・壁・水面・瞬身をここで計算し、結果の位置はバニラの移動パケットで届く。
 *
 * <p>方針: 忍の動きをしていない時（歩き・しゃがみ・水泳・はしご・飛行・エリトラ・騎乗）は {@link #travel} が false を返し、
 * バニラの計算をそのまま使う。忍の動きの間、速度は {@code deltaMovement} に「実際に動く量」で持つので、
 * ノックバックなど外からの速度変更もそのまま効く。
 */
public final class MoveEngine {
    private static final int BUFFER = 6;
    private static final int COYOTE = 5;
    private static final int CHARGE_MIN = 5;
    private static final int CHARGE_FULL = 20;

    // ---- 入力
    static Vec3 wish = Vec3.ZERO;
    static float forward;
    static boolean jumpHeld, sneakHeld;
    static int jumpBuffer;
    private static boolean wantCharge;

    // ---- 状態
    private static MoveState state = MoveState.NONE;
    private static MoveState sent = MoveState.NONE;
    private static int stateTicks;
    static boolean running;
    /** 忍の空中制御・慣性が続いているか */
    static boolean momentum;
    private static boolean handled;
    private static Vec3 lastPos = Vec3.ZERO;
    private static boolean wasGrounded = true;
    static boolean onWater;
    private static int coyote, airTicks, sinceJump;
    private static double apexY;
    private static int airJumps;
    private static boolean airDash;
    private static int sneakTicks;
    /** 溜めの姿勢のまま方向を入れた tick（跳ぶ向きを決める余裕） */
    private static int chargeStray;

    private static Vec3 rushVel = Vec3.ZERO;
    private static int rushTicks;
    private static float rushKeep;

    @Nullable private static Direction wall;
    private static Vec3 tangent = Vec3.ZERO;
    private static int wallMiss, wallBan, waterBan, climbs;
    private static final int[] WALL_COOLDOWN = new int[4];

    private static Vec3 vaultDir = Vec3.ZERO;
    private static double vaultSpeed;
    private static int vaultTicks;
    private static int popOut;
    /** 三角跳びの続き: この間は跳躍キーを押したままでも次の壁を蹴る */
    private static int shaft;
    /** 蹴った壁から離れる向き。前へ入れていても、向かいの壁へ届くまでこの速さは消えない */
    private static Vec3 across = Vec3.ZERO;
    private static int sinceLand = 100;

    private static int root, hover, substitute;
    private static boolean glide;
    private static double speed;
    /** 前のtickと今のtickに動いた量（傾き・視野・風の演出が読む） */
    private static Vec3 motion = Vec3.ZERO, motionO = Vec3.ZERO;

    private MoveEngine() {}

    // ------------------------------------------------------------ HUD・カメラが読むもの

    public static MoveState state() { return state; }
    public static int stateTicks() { return stateTicks; }
    static int sinceLand() { return sinceLand; }
    /** 直前のtickに水平に動いた量（ブロック/tick） */
    public static double speed() { return speed; }
    /** 直前のtickに動いた量（ブロック/tick、上下も含む） */
    public static Vec3 motion() { return motion; }
    public static Vec3 motionO() { return motionO; }
    /** 溜め跳躍の溜まり具合 0..1（溜めていなければ 0） */
    public static float jumpCharge() { return Mth.clamp((sneakTicks - CHARGE_MIN) / (float) (CHARGE_FULL - CHARGE_MIN), 0F, 1F); }
    /** 瞬身が使えるまで 1→0 */
    public static float dashCooldown() { return Dash.cooling() / (float) Math.max(1, MobilityConfig.dashCooldown()); }
    /** 瞬身で横へ走っている割合 -1..1（+=右）。視点の傾きに使う */
    public static double dashSway(LocalPlayer p) { return Dash.sway(p); }
    /** 打撃を押した。前への瞬身の途中なら、行く手の相手の前で足を止める */
    public static void striking(LocalPlayer p) { Dash.strike(p); }
    public static int airJumpsLeft(Player p) { return Math.max(0, Mobility.maxAirJumps(p) - airJumps); }
    /** 変わり身の受付の残りtick。0 なら受付外（HUDの「Q 変わり身」表示用） */
    public static int substituteWindow() { return substitute; }
    /** 触れている壁の方向（壁の動きの間だけ） */
    @Nullable public static Direction wall() { return wall; }
    public static boolean onWater() { return onWater; }
    public static boolean airborne() { return !wasGrounded; }
    /** 忍の空中制御が続いているか */
    public static boolean inFlow() { return momentum || state != MoveState.NONE; }

    // ------------------------------------------------------------ 操作の入口

    public static void requestDash() {
        LocalPlayer p = Minecraft.getInstance().player;
        if (p == null) return;
        if (substitute > 0) {
            substitute = 0;
            PacketDistributor.sendToServer(new ActionPayload(MoveAction.SUBSTITUTE, Vec3.ZERO, 0F));
            return;
        }
        Dash.ask();
    }

    /** @return 練る姿勢に入れる状態なら true */
    public static boolean setCharging(boolean on) {
        wantCharge = on;
        return !on || root == 0;
    }

    public static void onCommand(CommandPayload c) {
        LocalPlayer p = Minecraft.getInstance().player;
        if (p == null) return;
        switch (c.command()) {
            case LAUNCH -> {
                WireEngine.drop(p);
                endWall(0);
                Dash.stop();
                rushTicks = 0;
                momentum = true;
                handled = true;
                p.setDeltaMovement(c.v());
                if (c.v().y > 0) {
                    p.setOnGround(false);
                    jumped(p);
                }
            }
            case RUSH -> {
                WireEngine.drop(p);
                endWall(0);
                Dash.stop();
                rushVel = c.v();
                rushTicks = Math.max(1, c.ticks());
                rushKeep = c.a();
                setState(MoveState.DASH);
            }
            case ROOT -> root = c.ticks();
            case GLIDE -> glide = c.a() > 0F;
            case REJECT -> {
                // 見た目だけ取り消し、位置は引き戻さない（ガクつかせるより、特典を失うほうが自然）
                if (onWall()) {
                    endWall(0);
                    wallBan = 25;
                }
                if (state == MoveState.WATER_RUN) waterBan = 40;
                Dash.refused(p);
                state = MoveState.NONE;
                sent = MoveState.NONE;
                NinjaStatus.of(p).move = MoveState.NONE;
            }
            case SUBSTITUTE_WINDOW -> substitute = c.ticks();
            case BLINKED -> {
                WireEngine.drop(p);
                endWall(0);
                Dash.stop();
                Dash.forget();
                rushTicks = jumpBuffer = 0;
                hover = c.ticks();
                momentum = false;
                airJumps = 0;
                airDash = false;
                apexY = p.getY();
                airTicks = 0;
                p.setDeltaMovement(Vec3.ZERO);
                lastPos = p.position();
                ShoulderCamera.snapSoft();
                CameraKick.add(3F, 0F, 6F);
            }
            case REFRESH -> {
                airJumps = 0;
                airDash = false;
            }
        }
    }

    public static void reset() {
        state = sent = MoveState.NONE;
        running = momentum = handled = onWater = glide = wantCharge = airDash = false;
        wall = null;
        jumpBuffer = rushTicks = root = hover = substitute = vaultTicks = popOut = sneakTicks = 0;
        shaft = 0;
        Dash.reset();
        Flow.reset();
        Wings.reset();
        airJumps = climbs = wallBan = waterBan = 0;
        wasGrounded = true;
        motion = motionO = Vec3.ZERO;
        WireEngine.reset();
    }

    // ------------------------------------------------------------ 入力

    /** {@code LocalPlayer.aiStep} の中、バニラが入力を使う直前 */
    public static void onInput(LocalPlayer p, Input in) {
        boolean pressed = in.jumping && !jumpHeld;
        jumpHeld = in.jumping;
        Wings.timers(p, jumpHeld);
        sneakHeld = in.shiftKeyDown;
        if (!eligible(p)) {
            jumpBuffer = 0;
            wish = Vec3.ZERO;
            return;
        }
        if (pressed && !Wings.snap(p, motion)) jumpBuffer = BUFFER;

        boolean rooted = root > 0 || hover > 0 || state == MoveState.CHAKRA_CHARGE || !Mobility.canAct(p);
        if (rooted) {
            in.leftImpulse = 0F;
            in.forwardImpulse = 0F;
            in.jumping = false;
            if (root > 0 || state == MoveState.CHAKRA_CHARGE) jumpBuffer = 0;
        }
        forward = in.forwardImpulse;
        double len = Math.sqrt(in.leftImpulse * in.leftImpulse + in.forwardImpulse * in.forwardImpulse);
        if (len < 1.0E-3) {
            wish = Vec3.ZERO;
        } else {
            float s = Mth.sin(p.getYRot() * Mth.DEG_TO_RAD), c = Mth.cos(p.getYRot() * Mth.DEG_TO_RAD);
            wish = new Vec3((in.leftImpulse * c - in.forwardImpulse * s) / len, 0, (in.forwardImpulse * c + in.leftImpulse * s) / len);
        }

        // しゃがみのキーは壁では「張り付く」、瞬身中は無視。バニラのしゃがみ姿勢や縁の踏みとどまりを起こさない
        if (onWall() || state == MoveState.DASH || state == MoveState.SWING || state == MoveState.SLIDE || state == MoveState.DIVE || momentum && !p.onGround()) in.shiftKeyDown = false;
        if (in.jumping && ownsJump(p)) in.jumping = false;
    }

    /** 跳躍を自分で扱うか。false ならバニラの跳躍（歩き・水中・クリエイティブ飛行・エリトラ）に任せる */
    private static boolean ownsJump(LocalPlayer p) {
        if (inFluid(p) && popOut == 0) return false;
        if (caught(p, p.getDeltaMovement())) return false;
        if (onWall() || state == MoveState.DASH || state == MoveState.SWING || state == MoveState.SLIDE || glide || Wings.open()) return true;
        if (p.onGround()) return running || momentum || sneakTicks >= CHARGE_MIN || vaultTicks > 0;
        if (elytraReady(p)) return false;
        // 空中跳躍を使い切ったら、2度押しをバニラへ返す（クリエイティブの飛行を始められるように）
        return airJumps < Mobility.maxAirJumps(p) || momentum && !p.getAbilities().mayfly;
    }

    /** 蔦や梯子につかまるか。勢いよく渡っている間は、垂れた蔦に絡まれずに抜ける（しゃがめばつかまれる） */
    private static boolean caught(LocalPlayer p, Vec3 v) {
        if (!p.onClimbable() || onWall()) return false;
        return !momentum || sneakHeld || p.onGround() || state != MoveState.SWING && v.lengthSqr() < 0.09;
    }

    private static boolean elytraReady(LocalPlayer p) {
        return p.getItemBySlot(EquipmentSlot.CHEST).canElytraFly(p);
    }

    /** 術が体の移動を引き受けている間 true（波乗りなど）。その間この機動はすべて休む */
    public static java.util.function.Predicate<LocalPlayer> carried = p -> false;

    static boolean eligible(LocalPlayer p) {
        return !carried.test(p) && NinjaStatus.of(p).ninjaMode && p.isAlive() && !p.getAbilities().flying && !p.isPassenger() && !p.isFallFlying() && !p.isSpectator()
            && !p.isSleeping() && !p.isAutoSpinAttack() && !p.hasEffect(MobEffects.LEVITATION) && !p.noPhysics;
    }

    private static boolean inFluid(LocalPlayer p) {
        return p.isInWater() || p.isInLava() || p.isInFluidType();
    }

    private static boolean onWall() {
        return switch (state) {
            case WALL_RUN_LEFT, WALL_RUN_RIGHT, WALL_CLIMB, WALL_CLING -> true;
            default -> false;
        };
    }

    // ------------------------------------------------------------ 移動の本体

    /** @return true なら移動を済ませた。false ならバニラの計算を使う */
    public static boolean travel(LocalPlayer p) {
        Vec3 moved = p.position().subtract(lastPos);
        speed = moved.lengthSqr() > 100 ? 0 : moved.horizontalDistance();
        motionO = motion;
        motion = moved.lengthSqr() > 100 ? Vec3.ZERO : moved;
        lastPos = p.position();
        timers();
        Dash.timers();
        Flow.timers(p);
        if (!eligible(p)) {
            if (WireEngine.any()) WireEngine.drop(p);
            if (handled || state != MoveState.NONE) softReset(p);
            wasGrounded = p.onGround();
            apexY = p.getY();
            return false;
        }

        Vec3 v = p.getDeltaMovement();
        // バニラの速度は摩擦を掛けた後の値なので、引き継ぐ瞬間だけ実際の速さに直す
        if (!handled && speed > v.horizontalDistance() && speed < 1.0 && v.horizontalDistance() > 0.01) {
            v = new Vec3(moved.x, v.y, moved.z);
        }
        if (!landAhead(p, v)) {
            p.move(MoverType.SELF, new Vec3(0, -0.04, 0));
            p.setDeltaMovement(v);
            p.fallDistance = 0F;
            handled = true;
            publish(p);
            return true;
        }
        boolean ground = p.onGround();
        updateGroundInfo(p, ground);
        updateRunning(p);
        boolean result = step(p, v, ground);
        afterStep(p, ground, v.y);
        handled = result;
        publish(p);
        if (result) p.calculateEntityAnimation(false);
        return result;
    }

    /** 次に入る所の土地がもう届いているか。糸は土地の届く速さを追い越すことがあり、無い土地へ入ると底まで落ちて引き戻される。届くまで、勢いを持ったまま宙で待つ */
    private static boolean landAhead(LocalPlayer p, Vec3 v) {
        for (int i = 0; i <= 1; i++) {
            int x = Mth.floor(p.getX() + v.x * 1.3 * i) >> 4, z = Mth.floor(p.getZ() + v.z * 1.3 * i) >> 4;
            if (p.level().getChunkSource().getChunkNow(x, z) == null) return false;
        }
        return true;
    }

    private static void timers() {
        stateTicks++;
        sinceJump++;
        sinceLand++;
        if (shaft > 0) shaft--;
        if (jumpBuffer > 0) jumpBuffer--;
        if (coyote > 0) coyote--;
        if (wallBan > 0) wallBan--;
        if (waterBan > 0) waterBan--;
        if (root > 0) root--;
        if (substitute > 0) substitute--;
        if (popOut > 0) popOut--;
        if (vaultTicks > 0) vaultTicks--;
        for (int i = 0; i < 4; i++) if (WALL_COOLDOWN[i] > 0) WALL_COOLDOWN[i]--;
    }

    private static void updateGroundInfo(LocalPlayer p, boolean ground) {
        if (ground) {
            airJumps = 0;
            airDash = false;
            climbs = 0;
        }
        sneakTicks = ground && sneakHeld && !onWall() && state != MoveState.CHAKRA_CHARGE && !inFluid(p) ? sneakTicks + 1 : 0;
    }

    private static void updateRunning(LocalPlayer p) {
        boolean can = wish != Vec3.ZERO && !sneakHeld && !p.isUsingItem() && root == 0 && (p.getFoodData().getFoodLevel() > 6 || p.getAbilities().mayfly)
            && !p.hasEffect(MobEffects.BLINDNESS);
        if (!can) {
            running = false;
        } else if (p.isSprinting() || Minecraft.getInstance().options.keySprint.isDown() || MoveClientConfig.AUTO_RUN.get() && forward > 0) {
            running = true;
        }
        if (running && !p.isSprinting()) p.setSprinting(true); // 壁に触れた程度で走りを止めない
    }

    private static boolean step(LocalPlayer p, Vec3 v, boolean ground) {
        if (hover > 0) {
            hover--;
            if (jumpBuffer > 0 || Dash.asked()) hover = 0;
            if (hover == 0) momentum = true;
            setState(MoveState.NONE);
            move(p, Vec3.ZERO, 0);
            return true;
        }
        // ---- 術などによる突進
        if (rushTicks > 0) {
            setState(MoveState.DASH);
            move(p, rushVel, 0);
            if (--rushTicks == 0) {
                momentum = true;
                p.setDeltaMovement(rushVel.scale(rushKeep));
                setState(MoveState.NONE);
            }
            return true;
        }
        // ---- 瞬身
        v = Dash.spacing(p, v);
        if (Dash.active() || Dash.tryStart(p, ground, inFluid(p) && popOut == 0)) {
            if (Dash.step(p)) return true;
            v = p.getDeltaMovement();
        }
        if (Dash.wantsBrake(p, v, ground)) Dash.startBrake(p, v, false);
        if (Dash.brakeStep(p, v, ground)) return true;

        // ---- 鉤糸
        if (WireEngine.any() && !Mobility.canAct(p)) WireEngine.drop(p);
        if (WireEngine.step(p, v, ground)) {
            Flow.stopDive();
            Flow.stopVault();
            return true;
        }
        if (!v.equals(p.getDeltaMovement())) v = p.getDeltaMovement(); // 糸を離した勢い
        if (state == MoveState.SWING) setState(MoveState.NONE);

        boolean fluid = inFluid(p);
        if (fluid && popOut == 0) {
            if (jumpBuffer > 0 && canStandOnWater(p) && p.isInWater() && !p.isUnderWater() && !p.isEyeInFluid(net.minecraft.tags.FluidTags.WATER)) {
                // 水に浸かった所から水面へ跳び上がる
                jumpBuffer = 0;
                popOut = 9;
                momentum = true;
                jumped(p);
                MoveFx.act(p, MoveAction.SPLASH, Vec3.ZERO, 0.6F);
                return airStep(p, new Vec3(v.x, 0.46, v.z));
            }
            endWall(0);
            if (Flow.diving() || state == MoveState.DIVE) MoveFx.act(p, MoveAction.SPLASH, Vec3.ZERO, 1.6F);
            Flow.stopDive();
            Flow.stopVault();
            momentum = false;
            setState(MoveState.NONE);
            return false;
        }
        if (caught(p, v)) {
            momentum = false;
            setState(MoveState.NONE);
            return false;
        }
        // ---- チャクラを練る
        if (wantCharge && ground && Mobility.canAct(p) && !CastState.of(p).active()) {
            setState(MoveState.CHAKRA_CHARGE);
            running = false;
            move(p, new Vec3(v.x * 0.55, v.y, v.z * 0.55), gravity(p));
            momentum = false;
            return true;
        } else if (state == MoveState.CHAKRA_CHARGE) {
            setState(MoveState.NONE);
        }
        if (!Mobility.canAct(p)) {
            endWall(0);
            momentum = false;
            setState(MoveState.NONE);
            return false;
        }

        // ---- 跳躍
        boolean kick = false;
        if (jumpBuffer == 0 && jumpHeld && !ground && airTicks > 2) { // 向かい合う壁の間では、押したままで壁から壁へ
            Direction k = kickable(p, v);
            kick = k != null && (shaft > 0 || opposite(p, normal(k)));
        }
        if ((jumpBuffer > 0 || kick) && (state != MoveState.SLIDE || Flow.canStand(p))) {
            Vec3 j = tryJump(p, v, ground);
            if (j != null) {
                jumpBuffer = 0;
                return airStep(p, j);
            }
            if (!handled && ground) jumpBuffer = 0; // バニラの跳躍に任せた
        }

        // ---- 壁
        if (onWall()) return wallStep(p, v);
        if (tryWall(p, v, ground)) return wallStep(p, v);

        // ---- 滑り込み・急降下
        if (state != MoveState.SLIDE && ground && Flow.wantsSlide(p, v)) {
            Flow.startSlide(p, v, 0);
            v = p.getDeltaMovement();
        }
        if (state == MoveState.SLIDE) {
            if (Flow.slideStep(p, v, ground)) return true;
            if (wish != Vec3.ZERO && forward > 0 && !sneakHeld) running = true;
        }
        if (!ground && !glide && Flow.wantsDive(p)) Flow.startDive(p, v);
        if (!ground && Flow.diving()) {
            if (Flow.diveStep(p, v)) return true;
            v = p.getDeltaMovement();
        }
        if (ground) Wings.fold(p);
        return ground ? groundStep(p, v) : airStep(p, v);
    }

    /** 進む先でいま蹴れる壁（三角跳びの続き用） */
    @Nullable
    private static Direction kickable(LocalPlayer p, Vec3 v) {
        if (!MobilityConfig.wallMoves() || wallBan > 0) return null;
        Direction d = WallProbe.find(p, v, 0.42);
        return d != null && WALL_COOLDOWN[d.get2DDataValue()] == 0 && v.x * d.getStepX() + v.z * d.getStepZ() > 0.05 ? d : null;
    }

    // ------------------------------------------------------------ 瞬身

    /** いま自分の意思で動けるか */
    static boolean free(LocalPlayer p) {
        return root == 0 && Mobility.canAct(p);
    }

    static boolean airDashLeft() {
        return !airDash;
    }

    /** 壁に向かっては飛べないので、離れる側へ */
    static Vec3 awayFromWall(Vec3 dir) {
        return onWall() && wall != null && dir.dot(normal(wall)) < 0 ? normal(wall) : dir;
    }

    /** 瞬身に入る: ほかの動きをすべて手放す */
    static void dashing(LocalPlayer p, boolean ground) {
        endWall(6);
        WireEngine.drop(p);
        Flow.stopDive();
        Flow.stopVault();
        vaultTicks = 0;
        airDash = !ground;
        setState(MoveState.DASH);
    }

    /** 瞬身から跳ぶ。勢いを乗せた大跳躍になる */
    static void leapOut(LocalPlayer p, Vec3 h) {
        jumpBuffer = 0;
        jumped(p);
        p.jumpFromGround();
        airStep(p, h.add(0, 0.5, 0));
    }

    /** 瞬身で物に当たった。壁なら駆け上がり・壁走りへ、低い塀なら跳び越える。@return 引き受けたか */
    static boolean meetWall(LocalPlayer p, Vec3 v) {
        boolean ran = running;
        MoveState was = state;
        running = true;
        momentum = true;
        if (tryWall(p, v, p.onGround())) return wallStep(p, v);
        int before = vaultTicks;
        if (p.onGround() && wish != Vec3.ZERO) fenceVault(p, v);
        if (vaultTicks > before) return true;
        running = ran;
        setState(was);
        return false;
    }

    // ------------------------------------------------------------ 跳躍

    /** @return 跳んだ後の速度。跳ばない（またはバニラに任せる）なら null */
    @Nullable
    private static Vec3 tryJump(LocalPlayer p, Vec3 v, boolean ground) {
        double boost = p.getJumpBoostPower() + (p.getAttributeValue(Attributes.JUMP_STRENGTH) - 0.42);
        if (onWall()) return wallJump(p, v, boost);
        if (ground || coyote > 0) {
            Vec3 h = new Vec3(v.x, 0, v.z);
            if (sneakTicks >= CHARGE_MIN) {
                float c = jumpCharge();
                double up = Mth.lerp(Math.sqrt(c), 0.60, MobilityConfig.chargedJump()), lead = Math.max(h.length(), Mth.lerp(c, 0.38, 0.92));
                boolean slid = state == MoveState.SLIDE;
                Vec3 aim = wish != Vec3.ZERO ? wish : slid && h.lengthSqr() > 1.0E-4 ? h.normalize() : Vec3.ZERO;
                if (slid) up = Mth.lerp(0.35, up, 0.62); // 滑りながら跳ぶと、低く遠く
                Vec3 out = aim.scale(lead);
                p.jumpFromGround();
                jumped(p);
                sneakTicks = 0;
                MoveFx.act(p, MoveAction.CHARGE_JUMP, out.add(0, up, 0).normalize(), c);
                CameraKick.add(-2F - 4F * c, 0F, 0F);
                setState(MoveState.FLOW_AIR);
                if (!slid) Flow.lookUp(p, c, out.add(0, up, 0).normalize());
                return out.add(0, up + boost, 0);
            }
            if (running || momentum || onWater && !ground || state == MoveState.SLIDE) {
                p.jumpFromGround();
                jumped(p);
                double s = Math.max(h.length(), Math.min(0.78, Math.max(h.length(), running ? runSpeed(p) * 0.9 : 0) + 0.04)); // 速い時はそのまま持っていく
                Vec3 dir = wish != Vec3.ZERO ? wish : h.lengthSqr() > 1.0E-4 ? h.normalize() : Vec3.ZERO;
                return dir.scale(dir == Vec3.ZERO ? 0 : s).add(0, 0.50 + boost, 0);
            }
            if (!ground) { // 歩いて縁を踏み外した直後でも跳べる
                p.jumpFromGround();
                jumped(p);
                momentum = false;
                Vec3 d = p.getDeltaMovement();
                return new Vec3(d.x, d.y, d.z);
            }
            return null;
        }
        Direction near = MobilityConfig.wallMoves() && wallBan == 0 ? WallProbe.find(p, wish != Vec3.ZERO ? wish.reverse() : look(p).reverse(), 0.35) : null;
        if (near != null && WALL_COOLDOWN[near.get2DDataValue()] == 0) {
            wall = near;
            tangent = Vec3.ZERO;
            return wallJump(p, v, boost);
        }
        // 壁の間を行き来している時は、少し早く押しても次の壁まで待つ（空中跳躍に化けない）
        if (shaft > 0 && v.horizontalDistance() > 0.2) {
            AABB box = p.getBoundingBox().deflate(0.02, 0.2, 0.02);
            for (int k = 1; k <= 5; k++) {
                if (p.level().noBlockCollision(p, box.move(v.x * k, 0, v.z * k))) continue;
                jumpBuffer = Math.max(jumpBuffer, 2);
                return null;
            }
        }
        if (elytraReady(p) || airJumps >= Mobility.maxAirJumps(p) || sinceJump < 3) return null;
        // 着地寸前なら空中跳躍を使わず、着地と同時の跳躍に回す
        if (v.y < -0.1 && WallProbe.groundBelow(p, p.getBoundingBox(), 0.9) < Math.min(0.85, -v.y * 2)) return null;
        airJumps++;
        Flow.stopDive();
        jumped(p);
        Vec3 h = new Vec3(v.x, 0, v.z);
        double s = Math.max(h.length(), wish != Vec3.ZERO ? runSpeed(p) * 0.92 : 0);
        Vec3 out = wish == Vec3.ZERO ? h.scale(0.8) : h.scale(0.25).add(wish.scale(s * 0.85));
        MoveFx.act(p, MoveAction.AIR_JUMP, out.lengthSqr() > 1.0E-3 ? out.normalize() : new Vec3(0, 1, 0), 0F);
        setState(MoveState.AIR_JUMP);
        CameraKick.add(-1.5F, 0F, 0F);
        return out.add(0, 0.54 + boost, 0);
    }

    /** 蹴った先 6 ブロック以内に、向かい合う壁があるか */
    private static boolean opposite(LocalPlayer p, Vec3 n) {
        AABB b = p.getBoundingBox();
        AABB probe = new AABB(b.minX + 0.1, b.minY + 0.7, b.minZ + 0.1, b.maxX - 0.1, b.minY + 1.7, b.maxZ - 0.1).expandTowards(n.x * 6, 0, n.z * 6);
        return p.level().getBlockCollisions(p, probe).iterator().hasNext();
    }

    private static Vec3 wallJump(LocalPlayer p, Vec3 v, double boost) {
        Direction w = wall;
        Vec3 n = normal(w);
        boolean running = state == MoveState.WALL_RUN_LEFT || state == MoveState.WALL_RUN_RIGHT;
        boolean cling = state == MoveState.WALL_CLING;
        Vec3 look = look(p);
        Vec3 h, along = new Vec3(v.x, 0, v.z);
        along = along.subtract(n.scale(along.dot(n)));
        double up = 0.54;
        int cooldown = 9;
        boolean pair = opposite(p, n);
        if (pair && !(cling && look.dot(n) < 0.35 && wish.dot(n) <= 0.2)) {
            // 三角跳び: 向かいの壁へ。壁に沿った速さはそのまま残り、登りながら前へも進む
            if (along.length() > 0.62) along = along.normalize().scale(0.62 + (along.length() - 0.62) * 0.9);
            h = n.scale(0.50).add(along);
            up = Mth.clamp(0.60 - p.getXRot() * 0.003, 0.54, 0.72);
            cooldown = 10;
            shaft = 26;
            across = n;
        } else if (running) {
            h = tangent.scale(Math.max(0.42, v.dot(tangent))).add(n.scale(wish.dot(n) > 0.3 ? 0.46 : 0.32));
        } else if (cling && wish.dot(n) <= 0.2 && look.dot(n) < 0.35) {
            // 張り付いたまま、もう一段上へよじ登る
            h = n.scale(-0.05);
            up = 0.60;
            cooldown = 0;
        } else {
            Vec3 aim = wish.dot(n) > 0.1 ? wish : look.dot(n) > 0.1 ? look : n;
            h = n.scale(0.35).add(aim).normalize().scale(Math.max(cling ? 0.74 : 0.58, Math.min(1.2, v.horizontalDistance() * 0.95)));
            if (cling) up = Mth.clamp(0.50 - p.getXRot() * 0.006, 0.46, 0.80); // 見上げて跳ぶほど高く
        }
        endWall(cooldown);
        if (cooldown > 0) airJumps = Math.min(airJumps, Math.max(0, Mobility.maxAirJumps(p) - 1));
        airDash = false;
        momentum = true;
        jumped(p);
        MoveFx.act(p, MoveAction.WALL_JUMP, h.add(0, up, 0).normalize(), 0F);
        Flow.stopDive();
        if (cooldown > 0) setState(MoveState.FLOW_AIR);
        return h.add(0, up + boost, 0);
    }

    private static void jumped(LocalPlayer p) {
        coyote = 0;
        sinceJump = 0;
        momentum = true;
        vaultTicks = 0;
        Flow.stopVault();
        apexY = Math.max(apexY, p.getY());
    }

    // ------------------------------------------------------------ 壁

    private static boolean tryWall(LocalPlayer p, Vec3 v, boolean ground) {
        if (!MobilityConfig.wallMoves() || wallBan > 0 || vaultTicks > 0 || popOut > 0 || !p.isCreative() && NinjaData.of(p).stamina < 2F) return false;
        if (sneakHeld) {
            if (ground || v.y > 0.45 || state == MoveState.SLIDE) return false;
            Direction w = WallProbe.find(p, wish != Vec3.ZERO ? wish : look(p), 0.28);
            // 急降下や速い飛びの途中では、壁へ向かって入れた時だけ張り付く
            if (w != null && (Flow.diving() || v.horizontalDistance() > 0.7) && wish.dot(normal(w)) > -0.6) return false;
            if (w == null || WALL_COOLDOWN[w.get2DDataValue()] > 0) return false;
            attach(p, w, MoveState.WALL_CLING);
            return true;
        }
        if (wish == Vec3.ZERO || !running && !momentum) return false;
        Direction w = WallProbe.find(p, wish, ground ? 0.1 : 0.2);
        if (w == null || WALL_COOLDOWN[w.get2DDataValue()] > 0) return false;
        double into = -wish.dot(normal(w));
        if (into < 0.08) return false;
        if (into > 0.78) {
            if (climbs >= 1 && w == wall || climbs >= 2 || ground && !(MoveClientConfig.AUTO_WALL.get() && running && WallProbe.solid(p, w, 0.1, 1.6, 2.3))) return false;
            if (!WallProbe.solid(p, w, 0.2, 1.0, 1.7)) return false;
            climbs++;
            attach(p, w, MoveState.WALL_CLIMB);
            return true;
        }
        if (ground || v.y < -0.75) return false;
        Vec3 n = normal(w);
        Vec3 t = wish.subtract(n.scale(wish.dot(n))).normalize();
        if (WallProbe.groundBelow(p, p.getBoundingBox(), 0.6) < 0.5 && v.y <= 0) return false; // 着地寸前
        tangent = t;
        attach(p, w, w.getStepX() * t.z - w.getStepZ() * t.x > 0 ? MoveState.WALL_RUN_LEFT : MoveState.WALL_RUN_RIGHT);
        return true;
    }

    private static void attach(LocalPlayer p, Direction w, MoveState s) {
        wall = w;
        wallMiss = 0;
        momentum = true;
        jumpBuffer = 0;
        setState(s);
        stateTicks = 0;
        MoveFx.wallTouch(p, w);
    }

    private static boolean wallStep(LocalPlayer p, Vec3 v) {
        Direction w = wall;
        if (w == null) {
            setState(MoveState.NONE);
            return airStep(p, v);
        }
        Vec3 in = normal(w).reverse();
        if (sneakHeld && state != MoveState.WALL_CLING && WallProbe.touching(p, w, 0.3)) {
            setState(MoveState.WALL_CLING);
            stateTicks = 0;
        }
        switch (state) {
            case WALL_CLING -> {
                if (!sneakHeld || !WallProbe.solid(p, w, 0.35, 0.9, 1.7) || p.onGround()) {
                    endWall(4);
                    return airStep(p, new Vec3(0, 0, 0));
                }
                boolean tired = !p.isCreative() && NinjaData.of(p).stamina < 1.5F;
                double keep = stateTicks < 3 ? 0.4 : 0; // ぴたりと止まる前に、わずかに滑る
                move(p, new Vec3(in.x * 0.03, tired ? -0.09 : v.y * keep, in.z * 0.03), 0);
                p.setDeltaMovement(0, tired ? -0.09 : v.y * keep, 0);
                return true;
            }
            case WALL_CLIMB -> {
                if (!WallProbe.solid(p, w, 0.3, 1.0, 1.75)) return ledge(p, w, v);
                int max = (int) (15 * Mobility.agility(p));
                double t = stateTicks / (double) max;
                if (t >= 1 || wish.dot(in) < 0.3 || p.verticalCollision && !p.onGround() && stateTicks > 1) {
                    endWall(10);
                    coyote = 0;
                    return airStep(p, new Vec3(0, Math.min(0.12, v.y), 0));
                }
                double up = 0.52 * (1 - t * t) + 0.10;
                move(p, new Vec3(in.x * 0.06, up, in.z * 0.06), 0);
                p.setDeltaMovement(0, up, 0);
                return true;
            }
            default -> {
                wallMiss = WallProbe.solid(p, w, 0.3, 0.3, 1.5) ? 0 : wallMiss + 1;
                int max = (int) (44 * Mobility.agility(p));
                double s = Math.max(0.3, v.dot(tangent));
                double target = runSpeed(p) * 1.08;
                s = s < target ? Math.min(target, s + 0.05) : Math.max(target, s - 0.015);
                // 上へ弧を描き、頂点を過ぎたらゆっくり下り始める
                double up = stateTicks <= 1 ? Mth.clamp(v.y, 0.20, 0.36) : v.y - 0.0165 - Mth.clamp(p.getXRot(), -40F, 40F) * 0.00012;
                boolean blocked = stateTicks > 1 && speed < 0.12;
                if (wallMiss > 3 || stateTicks > max || up < -0.24 || wish == Vec3.ZERO || wish.dot(tangent) < -0.2 || p.onGround()) {
                    endWall(10);
                    return airStep(p, tangent.scale(s).add(0, Math.max(up, -0.1), 0));
                }
                if (blocked) { // 入り隅。正面の壁を駆け上がりに切り替える
                    Direction front = Direction.getNearest(tangent.x, 0, tangent.z);
                    endWall(10);
                    if (climbs < 2 && WallProbe.touching(p, front, 0.25)) {
                        climbs++;
                        attach(p, front, MoveState.WALL_CLIMB);
                        return wallStep(p, v);
                    }
                    return airStep(p, new Vec3(0, up, 0));
                }
                double press = wallMiss > 0 ? 0 : 0.05;
                move(p, new Vec3(tangent.x * s + in.x * press, up, tangent.z * s + in.z * press), 0);
                p.setDeltaMovement(tangent.x * s, p.verticalCollision && up > 0 ? 0 : up, tangent.z * s);
                return true;
            }
        }
    }

    /** 壁の上端に手が届いた。縁を越えて上に降り立つ */
    private static boolean ledge(LocalPlayer p, Direction w, Vec3 v) {
        double top = WallProbe.obstacleTop(p, w, 0.45, 2.4);
        Vec3 in = normal(w).reverse();
        endWall(0);
        if (top < 0) return airStep(p, new Vec3(0, Math.min(v.y, 0.2), 0));
        startVault(p, in, Math.max(0.36, running ? runSpeed(p) * 0.85 : 0), top, MoveAction.VAULT_CAT);
        return airStep(p, new Vec3(in.x * 0.05, jumpVelocity(p, top + 0.08), in.z * 0.05));
    }

    private static void startVault(LocalPlayer p, Vec3 dir, double s, double height, @Nullable MoveAction how) {
        jumped(p);
        vaultDir = dir;
        vaultSpeed = s;
        vaultTicks = 12;
        if (how != null) MoveFx.act(p, how, dir, (float) height);
    }

    /** @param cooldown 同じ壁にもう一度触れられるまで（tick） */
    private static void endWall(int cooldown) {
        if (wall != null && onWall()) {
            WALL_COOLDOWN[wall.get2DDataValue()] = cooldown;
            setState(MoveState.NONE);
        }
    }

    // ------------------------------------------------------------ 地上

    private static boolean groundStep(LocalPlayer p, Vec3 v) {
        Vec3 h = new Vec3(v.x, 0, v.z);
        double s = h.length();
        boolean water = onWater;
        if (!running && !water && s < 0.24) {
            if (momentum) p.setDeltaMovement(v.x * 0.546, v.y, v.z * 0.546); // バニラの歩みへ渡す。地面の摩擦を掛けた後の速度を渡さないと、一瞬だけ速くなる
            momentum = false;
            boolean crouch = sneakTicks >= 3 && (wish == Vec3.ZERO || state == MoveState.LEAP_CHARGE && ++chargeStray < 5) && !p.isUsingItem() && !CastState.of(p).active();
            if (wish == Vec3.ZERO) chargeStray = 0;
            setState(crouch ? MoveState.LEAP_CHARGE : MoveState.NONE);
            return waterAhead(p, h) && airStep(p, v);
        }
        if (!running && !water && !momentum) {
            setState(MoveState.NONE);
            return false; // 忍の動きの続きでなければ、氷の上の滑りなども含めてバニラに任せる
        }
        BlockPos below = p.getBlockPosBelowThatAffectsMyMovement();
        float friction = water ? 0.6F : p.level().getBlockState(below).getFriction(p.level(), below, p);
        double slip = Mth.clamp((friction - 0.6) / 0.38, 0, 1);
        boolean boost = Dash.boosting(p);
        double target = boost ? Dash.boost(p) : running ? runSpeed(p) * (forward < 0 ? 0.8 : 1) : wish != Vec3.ZERO ? 0.21 * speedRatio(p) * (sneakHeld ? 0.3 : 1) : 0;
        h = steer(h, wish, target, Mth.lerp(slip, boost ? 0.09 : 0.065, 0.02), Mth.lerp(slip, boost ? 18 : 50, 10), Mth.lerp(slip, 0.70, 0.96));
        if (!running) h = Dash.settle(p, h, target);
        setState(boost ? MoveState.SHIKKU : water ? MoveState.WATER_RUN : running ? MoveState.NINJA_RUN : MoveState.NONE);

        if (running && !water && MoveClientConfig.AUTO_VAULT.get()) {
            Flow.Vault over = Flow.look(p, h);
            if (over != null) {
                startVault(p, h.normalize(), Math.max(h.length(), runSpeed(p) * 0.94), over.top(), null);
                vaultTicks = 26;
                Flow.begin(p, over, vaultDir);
                return airStep(p, h);
            }
            double hop = gapHop(p, h);
            if (hop > 0) {
                startVault(p, h.normalize(), h.length(), 0, null);
                return airStep(p, h.add(0, hop, 0));
            }
        }
        stride(p, new Vec3(h.x, water ? -0.02 : Math.min(v.y, -0.0784), h.z), water ? 1 : (int) Math.ceil(h.length() / Dash.GRAIN));
        if (p.horizontalCollision && running && wish != Vec3.ZERO) fenceVault(p, h);
        return true;
    }

    /** 柵・塀・1.5段の段差に当たったら、勢いを保ったまま飛び越える */
    private static void fenceVault(LocalPlayer p, Vec3 h) {
        if (!MoveClientConfig.AUTO_VAULT.get()) return;
        Direction d = Direction.getNearest(wish.x, 0, wish.z);
        double top = WallProbe.obstacleTop(p, d, 0.4, 1.7);
        if (top <= 1.0) return;
        startVault(p, wish, Math.max(0.3, h.length()), top, MoveAction.VAULT_CAT);
        p.setDeltaMovement(new Vec3(wish.x * 0.1, jumpVelocity(p, top + 0.1), wish.z * 0.1));
        p.setOnGround(false);
    }

    /** 進む先の足場が切れていて、3ブロック以内に着地できる所があれば、跳び越えるのに要る初速を返す */
    private static double gapHop(LocalPlayer p, Vec3 h) {
        double s = h.length();
        if (s < 0.3) return 0;
        AABB box = p.getBoundingBox();
        AABB next = box.move(h.x, 0, h.z);
        if (WallProbe.groundBelow(p, next, 1.06) < 1.06 || waterAt(p, next, 1.1)) return 0;
        Vec3 dir = h.scale(1 / s);
        for (double d = 1.0; d <= 3.7; d += 0.3) {
            AABB far = box.move(dir.x * d, 0.3, dir.z * d);
            if (!p.level().noBlockCollision(p, far)) return 0;
            if (WallProbe.groundBelow(p, far, 1.35) < 1.35) {
                double t = (d + 0.3) / s;
                return Mth.clamp(0.04 * t + 0.02, 0.17, 0.42);
            }
        }
        return 0;
    }

    // ------------------------------------------------------------ 空中

    private static boolean airStep(LocalPlayer p, Vec3 v) {
        Vec3 h = new Vec3(v.x, 0, v.z);
        double g = gravity(p), y = v.y;
        if (!glide && Wings.wants(p, v)) {
            Vec3 f = Wings.step(p, v);
            if (vaultTicks > 0) vaultTicks = 0;
            Flow.stopVault();
            Flow.stopDive();
            move(p, f, 0);
            return true;
        }
        Wings.fold(p);
        if (glide && v.y < 0.05) {
            momentum = true;
            setState(MoveState.GLIDE);
            Vec3 dir = wish != Vec3.ZERO ? wish : look(p);
            h = steer(h, dir, sneakHeld ? 0.8 : 0.58, 0.03, 8, 0.99);
            double fall = sneakHeld ? -0.55 : -0.115;
            move(p, new Vec3(h.x, Mth.lerp(0.25, v.y, fall), h.z), 0);
            return true;
        }
        if (state == MoveState.GLIDE) setState(MoveState.NONE);
        if (vaultTicks > 0) {
            h = vaultDir.scale(vaultSpeed);
            if (p.horizontalCollision && speed < 0.05 && vaultTicks < 22) vaultTicks = 0; // 引っかかったら手放す
            if (Flow.vaulting()) {
                y = Flow.vaultY(p, vaultSpeed, v.y);
                g = Flow.vaulting() ? 0 : g;
            } else {
                g *= Flow.heavy();
            }
        } else if (momentum) {
            if (WireEngine.flying() && h.length() > 0.55) h = wish == Vec3.ZERO ? h.scale(0.995) : steer(h, wish, h.length() * 0.998, 0.02, 7, 0.97); // 糸の勢いは空では落ちない
            else if (wish == Vec3.ZERO) h = h.scale(0.965);
            else h = steer(h, wish, Math.max(h.length() * 0.997, runSpeed(p) * 0.85), 0.024, 11, 0.95);
            if (shaft > 12) { // 三角跳びの間: 壁から離れる速さはそのまま、舵は壁に沿う向きにだけ利く
                double out = v.x * across.x + v.z * across.z;
                Vec3 along = new Vec3(v.x, 0, v.z).subtract(across.scale(out)), to = wish.subtract(across.scale(wish.dot(across)));
                double s = along.length();
                if (to.length() > 0.3) along = steer(along, to.normalize(), s > 0.62 ? s * 0.985 : Math.max(s, 0.5), 0.02, 9, 0.95);
                h = along.add(across.scale(Mth.clamp(out, 0.46, 0.52)));
            }
        } else {
            boolean toWater = waterAt(p, p.getBoundingBox().move(h.x, 0, h.z), Math.max(0.1, -v.y + 0.1)) && v.y <= 0;
            if (!toWater) {
                if (state != MoveState.NONE && state != MoveState.AIR_JUMP) setState(MoveState.NONE);
                return false;
            }
        }
        if (state == MoveState.AIR_JUMP && stateTicks > 9 || state != MoveState.AIR_JUMP) {
            if (WireEngine.flying()) setState(MoveState.WIRE_AIR);
            else if (onWater && airTicks < 3 && v.y <= 0) setState(MoveState.WATER_RUN);
            else if (momentum && (airTicks > 1 || v.y > 0.25 || vaultTicks > 0)) setState(MoveState.FLOW_AIR);
            else setState(running && !onWater ? state == MoveState.SHIKKU ? MoveState.SHIKKU : MoveState.NINJA_RUN : MoveState.NONE);
        }
        // 頂点でふわりと浮く時間を作る。跳んだ高さが読め、次の手を選ぶ余裕になる
        if ((jumpHeld || WireEngine.flying()) && Math.abs(v.y) < 0.11 && momentum) g *= 0.55;
        move(p, new Vec3(h.x, y, h.z), g);
        return true;
    }

    // ------------------------------------------------------------ 物理の部品

    /** 速い足を何歩かに刻んで動かす。1tick に1段しか上り下りできないと、階段で勢いが切れるため */
    private static void stride(LocalPlayer p, Vec3 v, int n) {
        boolean hit = false;
        for (int i = 1; i < n; i++) {
            move(p, new Vec3(v.x / n, p.onGround() ? -0.0784 : 0, v.z / n), 0);
            hit |= p.horizontalCollision;
        }
        move(p, new Vec3(v.x / Math.max(1, n), p.onGround() ? v.y : 0, v.z / Math.max(1, n)), gravity(p));
        p.horizontalCollision |= hit;
        if (n > 1) {
            Vec3 a = p.getDeltaMovement();
            p.setDeltaMovement(a.x * n, a.y, a.z * n);
        }
    }

    /** 1tick動かし、重力を掛けた次の速度を残す。水面と下り段差もここで扱う */
    static void move(LocalPlayer p, Vec3 v, double gravity) {
        boolean ground = p.onGround();
        double feet = p.getY();
        boolean water = false;
        if (v.y <= 0.02 && popOut < 5 && canStandOnWater(p)) {
            AABB next = p.getBoundingBox().move(v.x, 0, v.z);
            double s = WaterSurface.find(p, next, feet + v.y - 0.03, feet + (onWater ? 0.5 : 0.06));
            if (s != WaterSurface.NONE && feet + v.y <= s + WaterSurface.SKIN + 0.001) {
                v = new Vec3(v.x, s + WaterSurface.SKIN - feet, v.z);
                water = true;
            }
        }
        p.setDeltaMovement(v);
        p.move(MoverType.SELF, v);
        Vec3 a = p.getDeltaMovement();
        if (water && !p.onGround()) {
            p.setOnGround(true);
            p.fallDistance = 0F;
        }
        onWater = water;
        // 階段や坂を下る時に宙へ浮かないよう、足場へ吸い付ける
        if (ground && !p.onGround() && v.y <= 0 && v.y > -0.3 && (running || momentum) && vaultTicks == 0) {
            double step = state == MoveState.SLIDE ? 1.55 : 1.05; // 滑っている時は、速くても坂を離さない
            double drop = WallProbe.groundBelow(p, p.getBoundingBox(), step);
            if (drop < step && !(canStandOnWater(p) && waterAt(p, p.getBoundingBox(), drop))) {
                p.setPos(p.getX(), p.getY() - drop, p.getZ());
                p.setOnGround(true);
            }
        }
        // 魂の砂などの減速は、忍の足では3割だけ受ける
        double want = v.horizontalDistance(), got = a.horizontalDistance();
        if (!p.horizontalCollision && want > 0.05 && got < want * 0.98) {
            double k = got / want;
            a = new Vec3(v.x * (k + (1 - k) * 0.7), a.y, v.z * (k + (1 - k) * 0.7));
        }
        double y = water ? 0 : a.y;
        p.setDeltaMovement(a.x, water ? 0 : (y - gravity) * (gravity == 0 ? 1 : 0.98), a.z);
    }

    /** 速度の向きを wish へ回しながら目標の速さへ近づける。急に曲がるほど少し速さを失う */
    private static Vec3 steer(Vec3 h, Vec3 wish, double target, double accel, double turnDeg, double brake) {
        double s = h.length();
        if (wish == Vec3.ZERO || target <= 0) return h.scale(brake);
        if (s < 0.06) return wish.scale(Math.min(target, s + accel * 2));
        Vec3 dir = h.scale(1 / s);
        double angle = Math.toDegrees(Math.atan2(dir.x * wish.z - dir.z * wish.x, dir.x * wish.x + dir.z * wish.z));
        if (Math.abs(angle) > 125) { // 切り返し: 踏ん張ってから反対へ
            double left = s - Math.max(accel * 2.4, 0.05);
            return left <= 0.12 ? wish.scale(0.12) : dir.scale(left);
        }
        double turn = Mth.clamp(angle, -turnDeg, turnDeg);
        double r = Math.toRadians(turn), c = Math.cos(r), n = Math.sin(r);
        dir = new Vec3(dir.x * c - dir.z * n, 0, dir.x * n + dir.z * c);
        s *= 1 - 0.10 * Math.abs(turn) / 90;
        s = s < target ? Math.min(target, s + accel) : Math.max(target, s - 0.004 - (s - target) * 0.05);
        return dir.scale(s);
    }

    /** 向き dir を to へ最大 deg 度だけ回す */
    static Vec3 turn(Vec3 dir, Vec3 to, double deg) {
        double a = Mth.clamp(Math.toDegrees(Math.atan2(dir.x * to.z - dir.z * to.x, dir.x * to.x + dir.z * to.z)), -deg, deg) * Mth.DEG_TO_RAD, c = Math.cos(a), n = Math.sin(a);
        return new Vec3(dir.x * c - dir.z * n, 0, dir.x * n + dir.z * c);
    }

    /** 走りの速さ。移動速度の属性（ポーション・装備・術の補正）も反映する */
    static double runSpeed(LocalPlayer p) {
        return MobilityConfig.runSpeed() * Mobility.agility(p) * speedRatio(p);
    }

    private static double speedRatio(LocalPlayer p) {
        double r = p.getAttributeValue(Attributes.MOVEMENT_SPEED) / 0.1 / (p.isSprinting() ? 1.3 : 1);
        return Mth.clamp(r < 1 ? r : Math.pow(r, 0.7), 0.05, 2.2);
    }

    static double gravity(LocalPlayer p) {
        double g = p.getGravity();
        return p.getDeltaMovement().y <= 0 && p.hasEffect(MobEffects.SLOW_FALLING) ? Math.min(g, 0.01) : g;
    }

    /** 高さ h に届くのに要る初速 */
    static double jumpVelocity(LocalPlayer p, double h) {
        double g = p.getGravity();
        for (double v0 = 0.1; v0 < 1.6; v0 += 0.02) {
            double y = 0, v = v0;
            while (v > 0) {
                y += v;
                v = (v - g) * 0.98;
            }
            if (y >= h) return v0;
        }
        return 1.6;
    }

    private static boolean canStandOnWater(LocalPlayer p) {
        return MobilityConfig.waterRun() && waterBan == 0 && (!sneakHeld || state == MoveState.SLIDE || momentum && Flow.skims(p)) && !p.isUnderWater() && (p.isCreative() || NinjaData.of(p).chakra > 1F) && Mobility.canAct(p);
    }

    private static boolean waterAt(LocalPlayer p, AABB box, double depth) {
        return canStandOnWater(p) && WaterSurface.find(p, box, box.minY - depth, box.minY + 0.06) != WaterSurface.NONE;
    }

    /** 歩いて岸から水面へ踏み出す瞬間 */
    private static boolean waterAhead(LocalPlayer p, Vec3 h) {
        AABB next = p.getBoundingBox().move(wish.scale(0.25));
        return wish != Vec3.ZERO && waterAt(p, next, 0.2) && WallProbe.groundBelow(p, next, 0.3) >= 0.3;
    }

    private static Vec3 normal(Direction wall) {
        return new Vec3(-wall.getStepX(), 0, -wall.getStepZ());
    }

    private static Vec3 look(LocalPlayer p) {
        return Vec3.directionFromRotation(0, p.getYRot());
    }

    private static Vec3 right(LocalPlayer p) {
        return Vec3.directionFromRotation(0, p.getYRot() + 90);
    }

    // ------------------------------------------------------------ 着地・公開

    private static void afterStep(LocalPlayer p, boolean wasGround, double vyBefore) {
        boolean ground = p.onGround();
        if (ground) {
            if (!wasGrounded && airTicks > 2) land(p, apexY - p.getY(), vyBefore);
            airTicks = 0;
            apexY = p.getY();
        } else {
            if (wasGrounded && sinceJump > 1) coyote = COYOTE;
            airTicks++;
            apexY = onWall() ? p.getY() : Math.max(apexY, p.getY());
        }
        wasGrounded = ground;
    }

    private static void land(LocalPlayer p, double height, double vy) {
        ShoulderCamera.landed((float) Mth.clamp(-vy * 0.9 + height * 0.02, 0, 1.4));
        dev.kiso.ninkai.client.fx.wind.WindClient.landed(p, motion);
        WireEngine.landed();
        sinceLand = 0;
        shaft = vaultTicks = 0;
        if (Flow.land(p, height, vy, motionNow(p))) return;
        if (onWater) {
            MoveFx.act(p, MoveAction.SPLASH, wish, (float) Mth.clamp(0.35 + height * 0.12, 0.35, 2));
            return;
        }
        if (inFluid(p) || height < 3.2) return;
        if (wish != Vec3.ZERO && (momentum || running)) {
            MoveFx.act(p, MoveAction.LAND_ROLL, wish, (float) height);
            Vec3 d = p.getDeltaMovement(); // 転がる間に落ちた勢いが足される
            double s = d.horizontalDistance();
            if (s > 0.1 && s < 0.9) p.setDeltaMovement(d.x * 1.12, d.y, d.z * 1.12);
        } else {
            MoveFx.act(p, MoveAction.LAND_HARD, Vec3.ZERO, (float) height);
            if (height > 7) {
                root = Math.max(root, 4);
                CameraShake.add((float) Math.min(0.45, height * 0.02));
            }
        }
    }

    /** この tick に動いた後の水平の速さ（着地した tick の計算用） */
    private static Vec3 motionNow(LocalPlayer p) {
        Vec3 d = p.getDeltaMovement(), m = p.position().subtract(lastPos);
        return m.horizontalDistance() > d.horizontalDistance() && m.lengthSqr() < 25 ? m : d;
    }

    /** 糸に取られて宙へ出た。着地の受け身・踏み外しの猶予を仕切り直す */
    static void launched() {
        LocalPlayer p = Minecraft.getInstance().player;
        if (p != null) jumped(p);
    }

    /** 鉤が固い所に掛かった: 空中跳躍と空中瞬身が戻る */
    static void airReset(boolean full) {
        endWall(6);
        if (!full) return;
        airJumps = 0;
        airDash = false;
    }

    static void setState(MoveState s) {
        if (state != s) {
            state = s;
            stateTicks = 0;
            LocalPlayer p = Minecraft.getInstance().player;
            if (p != null) Mobility.fitBody(p, s);
            if (p != null) NinjaStatus.of(p).move = s; // 段差の高さなど、この後の計算が見る
        }
    }

    private static void softReset(LocalPlayer p) {
        endWall(0);
        running = momentum = handled = onWater = false;
        Dash.stop();
        rushTicks = vaultTicks = popOut = sneakTicks = 0;
        Flow.reset();
        setState(MoveState.NONE);
        publish(p);
    }

    private static void publish(LocalPlayer p) {
        NinjaStatus.of(p).move = state;
        if (state != sent) {
            sent = state;
            PacketDistributor.sendToServer(new StatePayload(state));
        }
    }

    /** クライアントtickの最後。サーバーからの古い状態で上書きされていたら、先読みの値に戻す */
    public static void afterTick(Minecraft mc) {
        if (mc.player == null || mc.level == null || mc.isPaused()) return;
        if (NinjaStatus.of(mc.player).ninjaMode) NinjaStatus.of(mc.player).move = state;
        WireEngine.afterTick(mc.player);
        MoveFx.tick(mc.player);
    }

    static void fail(LocalPlayer p, String key) {
        p.displayClientMessage(Component.translatable(key), true);
    }
}
