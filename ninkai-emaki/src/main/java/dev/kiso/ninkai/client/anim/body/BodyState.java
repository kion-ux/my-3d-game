package dev.kiso.ninkai.client.anim.body;

import dev.kiso.ninkai.client.anim.rig.Rig;
import dev.kiso.ninkai.client.model.NkClock;
import java.util.Map;
import java.util.WeakHashMap;
import javax.annotation.Nullable;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.phys.Vec3;

/**
 * 1人ぶんの体の物理。tick ごとに実体の動きを読んで力に直し、ばねを固定の刻みで進める。姿勢への反映は {@link BodyLayer}。
 * 描かれなくなった人の分は止まり、次に描かれた時に静かな状態から始まる。
 */
public final class BodyState {
    private static final Map<LivingEntity, BodyState> ALL = new WeakHashMap<>();
    static final float STEP = 0.25F;

    // 体のばね。長さは px、角度は度（モデル座標の符号: 前傾=-X / 左へ倒れる=+Z / 左を向く=+Y）
    final Spring pelvis = new Spring(3.2F, 0.55F), stepY = new Spring(3.4F, 1F);
    final Spring leanP = new Spring(1.9F, 0.5F), leanR = new Spring(1.8F, 0.55F);
    final Spring chestP = new Spring(1.9F, 0.42F), chestR = new Spring(1.9F, 0.42F), chestY = new Spring(2.0F, 0.42F);
    final Spring lowP = new Spring(2.2F, 0.45F), lowR = new Spring(2.2F, 0.45F);
    final Spring headP = new Spring(2.4F, 0.4F), headR = new Spring(2.4F, 0.4F), headY = new Spring(2.4F, 0.45F);
    final Spring armP = new Spring(1.9F, 0.33F), armR = new Spring(1.9F, 0.33F), armOut = new Spring(2.0F, 0.35F);
    final Spring shiftX = new Spring(2.2F, 0.5F), shiftZ = new Spring(2.2F, 0.5F);
    final Spring hipYaw = new Spring(2.3F, 0.85F), chestYaw = new Spring(4.0F, 0.9F);
    // ゆっくり効く量 0..1
    final Spring air = new Spring(4.0F, 1F), reach = new Spring(3.0F, 1F), rise = new Spring(3.2F, 1F), kneel = new Spring(2.4F, 0.8F), skid = new Spring(3.2F, 0.9F), brake = new Spring(2.9F, 0.72F), blown = new Spring(3.0F, 0.85F);
    final Spring tired = new Spring(0.8F, 1F), slump = new Spring(0.35F, 1F), all = new Spring(3F, 1F), upper = new Spring(3F, 1F);
    private final Spring[] springs = {pelvis, stepY, leanP, leanR, chestP, chestR, chestY, lowP, lowR, headP, headR, headY, armP, armR, armOut, shiftX, shiftZ, hipYaw, chestYaw,
        air, reach, rise, kneel, skid, brake, blown, tired, slump, all, upper};

    // 足
    static final int FREE = 0, LOCKED = 1, STEPPING = 2;
    final int[] foot = new int[2];
    /** 見せている足の場所（ワールド）と向き(度) */
    final double[] footX = new double[2], footZ = new double[2];
    final float[] footYaw = new float[2], stepT = new float[2], stepLen = new float[2], fromYaw = new float[2], resX = new float[2], resZ = new float[2], resYaw = new float[2];
    final double[] fromX = new double[2], fromZ = new double[2];
    boolean footKnown;
    double footAt = Double.NaN;
    /** 足の下の地面。実体の高さからの差(px) */
    final float[] ground = new float[2], groundTo = new float[2];

    double seen = Double.NaN, clock = Double.NaN;
    private boolean fresh = true, wasGround = true;
    private float pvx, pvz, pvy, fallV;
    private int airTicks;
    float speed, forward, right;
    private float rising;
    boolean onGround = true;
    /** 押された向き（ワールド）と、押されてからの tick */
    private double hitX, hitZ;
    private int hitAge = 100, kneelT, twist = 1, mergeAge = 100;
    private float mergeS;
    private float health = Float.NaN;
    private int brakeT, skidT;
    /** 踏ん張って滑った向き（ワールド） */
    float brakeX, brakeZ, flyX, flyZ;
    /** 押された後の折れが残る量(度)。飛ばされている間は体がほどけない */
    private float holdP, holdR, holdB, holdS;
    /** 足で土を削っている間 */
    boolean scraping;
    int scrapeId;

    /** 体を運ぶクリップ */
    final BodyMoves moves = new BodyMoves(this);

    /** 押された勢いで滑っている間（歩きの足を出さない） */
    boolean sliding() {
        return skidT > 0 || hitAge < 10 && speed > 0.06F || skid.to > 0.3F;
    }

    /** 描かれている印。これが途絶えた人は計算しない */
    void look() {
        seen = NkClock.now();
    }

    int hitAge() {
        return hitAge;
    }

    double hitDirX() {
        return hitX;
    }

    double hitDirZ() {
        return hitZ;
    }

    float hitPower() {
        return mergeS;
    }

    private BodyState() {
        all.to = all.x = upper.to = upper.x = 1F;
    }

    static BodyState of(LivingEntity e) {
        return ALL.computeIfAbsent(e, k -> new BodyState());
    }

    @Nullable
    static BodyState peek(LivingEntity e) {
        return ALL.get(e);
    }

    public static void clear() {
        ALL.clear();
    }

    /** 毎tick、最近描かれた人だけ進める */
    static void tickAll() {
        if (ALL.isEmpty() || BodyConfig.strength() <= 0F) return;
        double now = NkClock.now();
        ALL.entrySet().removeIf(en -> en.getKey().isRemoved());
        for (Map.Entry<LivingEntity, BodyState> en : ALL.entrySet()) {
            BodyState s = en.getValue();
            if (Double.isNaN(s.seen) || now - s.seen > 8 || now < s.seen) s.fresh = true;
            else s.tick(en.getKey());
        }
    }

    // ------------------------------------------------------------ 毎tick: 動き → 力

    /** 床に立っているか。AIを切られた置物の敵は床の判定が来ないので、立っているとみなす */
    static boolean grounded(LivingEntity e) {
        return e.onGround() || e instanceof net.minecraft.world.entity.Mob m && m.isNoAi() && !m.isInWater();
    }

    private void tick(LivingEntity e) {
        float vx = (float) (e.getX() - e.xo), vz = (float) (e.getZ() - e.zo), vy = (float) (e.getY() - e.yo);
        boolean jump = vx * vx + vz * vz > 9F || Math.abs(vy) > 6F;
        if (jump || e.isPassenger()) vx = vz = vy = 0F;
        float dx = vx - pvx, dz = vz - pvz;
        float r = e.yBodyRot * Mth.DEG_TO_RAD, sin = Mth.sin(r), cos = Mth.cos(r);
        boolean g = grounded(e);
        if (fresh || jump) {
            reset(e, vx, vy, vz, g);
            return;
        }
        speed = Mth.sqrt(vx * vx + vz * vz);
        forward = -sin * vx + cos * vz;
        right = -cos * vx - sin * vz;

        boolean out = e.isPassenger() || e.isSwimming() || e.isVisuallySwimming() || e.isFallFlying() || e.isAutoSpinAttack() || e.isSleeping() || e.hasPose(Pose.SLEEPING) || e.isVisuallyCrawling() || e.deathTime > 0;
        all.to = out ? 0F : 1F;
        upper.to = BodyLayer.aiming(e) ? 0.12F : 1F;

        // 加速の傾き
        float len = Mth.sqrt(dx * dx + dz * dz), cap = len > 0.45F ? 0.45F / len : 1F;
        float df = (-sin * dx + cos * dz) * cap, dr = (-cos * dx - sin * dz) * cap;
        float grip = g ? 1F : 0.35F;
        leanP.hit(-df * 60F * grip);
        leanR.hit(-dr * 44F * grip);
        leanP.to = g ? -Mth.clamp(forward * 16F, -3F, 6F) : 0F;
        // 上体と腕は遅れて残る
        chestP.hit(df * 14F * grip);
        if (g && wasGround && df < -0.09F && speed + len > 0.2F) {
            float was = Mth.sqrt(pvx * pvx + pvz * pvz);
            if (was > 0.2F && brakeT <= 0) { // 急停止: 踵を立てて滑り、腰が後ろへ残る
                brakeT = 4 + Math.round(Math.min(was, 0.6F) * 13F);
                brakeX = pvx / was;
                brakeZ = pvz / was;
                brake.hit(0.55F);
                if (was > 0.24F) scrape(e, brakeX, brakeZ, Mth.clamp(was * 2.6F, 0.6F, 1.3F));
            }
        }
        if (brakeT > 0 && (!g || speed > 0.16F && df > 0.02F)) brakeT = 0; // また走り出した
        brake.to = --brakeT > 0 ? 1F : 0F;

        // 上下
        boolean climbing = e.onClimbable(), wet = e.isInWater() || e.isInLava();
        // 駆け上がる時は、段の角に埋まらないよう、腰が段の角を結んだ線の上を行く
        float fast = Mth.clamp((speed - 0.16F) / 0.14F, 0F, 1F);
        rising += ((g && vy > 0.05F ? Math.min(vy, 0.55F) : 0F) - rising) * 0.55F;
        stepY.to = rising * 17F * fast;
        if (g && !wasGround) {
            float v = Math.max(-pvy, fallV);
            if (!climbing && !wet && airTicks > 1 && v > 0.12F) land(v);
        } else if (g && Math.abs(vy) > 0.05F && Math.abs(vy) < 0.75F) {
            stepY.x -= vy * 8.5F * (1F - fast); // 段を上る: 腰はなめらかに追いつく
        } else if (!g && wasGround && vy > 0.2F) {
            armOut.hit(-7F);
            chestP.hit(4F);
        }
        if (!g) fallV = Math.max(fallV * 0.9F, -vy);
        else fallV = 0F;
        airTicks = g ? 0 : airTicks + 1;
        boolean flying = e instanceof AbstractClientPlayer p && p.getAbilities().flying;
        boolean free = !g && !climbing && !wet && !flying && airTicks > 1;
        air.to = free ? 1F : 0F;
        rise.to = free ? Mth.clamp(vy * 2.2F, -1F, 1F) : 0F;
        // 着地の前に足を伸ばす
        reach.to = 0F;
        if (free && vy < -0.2F) {
            float d = Ground.height(e.level(), e.getX(), e.getZ(), e.getY(), 0.1, Math.min(6F, -vy * 3.2F + 0.3F));
            if (!Float.isNaN(d)) reach.to = 1F;
        }

        // 被弾の続き
        hitAge++;
        mergeAge++;
        float hp = e.getHealth();
        if (!Float.isNaN(health) && hp < health - 0.01F && mergeAge <= 3) { // 傷の深さは体力の減りで後から分かる
            float s = Mth.clamp(0.4F + (health - hp) / Math.max(8F, Math.min(40F, e.getMaxHealth())) * 1.7F, 0F, 1F);
            if (s > mergeS) {
                float more = s - mergeS;
                mergeS = s;
                push(e, more, lastH, lastDown);
                if (s >= 0.8F) kneelT = 9;
            }
        }
        health = hp;
        kneelT--;
        kneel.to = kneelT > 0 && g ? 1F : 0F;
        boolean pushed = hitAge < 26 && vx * hitX + vz * hitZ > 0.1F;
        skidT--;
        skid.to = g && skidT > 0 ? Mth.clamp(0.55F + speed * 3F, 0F, 1F) : pushed && g && hitAge > 4 ? Mth.clamp((speed - 0.05F) * 8F, 0F, 1F) : 0F;
        if (skid.to > 0.35F && !scraping && speed > 0.05F) scrape(e, (float) hitX, (float) hitZ, 0.7F + skid.to * 0.6F);
        scraping = g && (brakeT > 0 && speed > 0.02F || skid.to > 0F && speed > 0.02F);
        // 飛ばされている間: 打たれた所を先頭に体が弓なりになり、手足は後に残る
        boolean fly = hitAge < 16 && !g && !climbing && !wet && !flying;
        blown.to = fly ? 1F : 0F;
        if (fly) {
            flyX = (float) hitX;
            flyZ = (float) hitZ;
        }
        float keep = !g ? 0.94F : skidT > 0 ? 0.86F : 0.62F;
        holdP *= keep;
        holdR *= keep;
        holdB *= keep;
        holdS *= keep;
        chestP.to = holdP;
        chestR.to = holdR;
        lowP.to = holdB;
        lowR.to = holdS;
        armP.to = holdP * -0.9F;
        armR.to = holdR * 0.8F;
        tired.to = hp > 0F && (hp < e.getMaxHealth() * 0.25F || dev.kiso.ninkai.keshin.KeshinState.breathless(e)) ? 1F : 0F;

        // 向きの遅れ
        hipYaw.to += Mth.wrapDegrees(e.yBodyRot - hipYaw.to);
        chestYaw.to = hipYaw.to;

        // 足の下の地面
        for (int h = 0; h < 2; h++) {
            groundTo[h] = 0F;
            if (!footKnown || !g || wet) continue;
            float yaw = footYaw[h] * Mth.DEG_TO_RAD;
            double fx = -Mth.sin(yaw), fz = Mth.cos(yaw), px = footX[h] + vx * 0.5, pz = footZ[h] + vz * 0.5;
            float best = Float.NaN;
            for (int i = -1; i <= 1; i++) {
                float d = Ground.height(e.level(), px + fx * 0.11 * i, pz + fz * 0.11 * i, e.getY(), 0.61, 0.61);
                if (!Float.isNaN(d) && !(d <= best)) best = d;
            }
            if (!Float.isNaN(best)) groundTo[h] = best * 17.07F / Math.max(0.1F, e.getScale()) * (best < 0F ? 1F - 0.7F * fast : 1F);
        }
        moves.tick(e, out, free, vy, brakeT > 0);
        onGround = g;
        wasGround = g;
        pvx = vx;
        pvz = vz;
        pvy = vy;
    }

    private void reset(LivingEntity e, float vx, float vy, float vz, boolean g) {
        fresh = false;
        for (Spring s : springs) {
            s.to = s == all || s == upper ? 1F : 0F;
            s.reset();
        }
        hipYaw.x = hipYaw.to = chestYaw.x = chestYaw.to = e.yBodyRot;
        footKnown = false;
        foot[0] = foot[1] = FREE;
        ground[0] = ground[1] = groundTo[0] = groundTo[1] = 0F;
        pvx = vx;
        pvy = vy;
        pvz = vz;
        fallV = 0F;
        wasGround = onGround = g;
        airTicks = 0;
        health = e.getHealth();
        clock = NkClock.now();
        hitAge = mergeAge = 100;
        kneelT = brakeT = skidT = 0;
        holdP = holdR = holdB = holdS = 0F;
        scraping = false;
        moves.reset();
        speed = forward = right = rising = 0F;
    }

    /** @param v 落ちていた速さ(ブロック/tick)。ふつうの跳びで 0.4、6ブロックで 0.95 */
    private void land(float v) {
        float k = Mth.clamp((v - 0.1F) / 0.85F, 0F, 1.15F);
        pelvis.hit(-Math.min(5.2F, 1.2F * Math.min(1F, k * 5F) + 4.2F * k));
        lowP.hit(-13F * k);
        chestP.hit(-12F * k);
        headP.hit(-5F * k);
        armOut.hit(24F * k);
        if (hitAge > 3 && hitAge < 40) { // 飛ばされて着いた: 低く沈み、両足で地面を掻いて止まる
            skidT = 5 + Math.round(4F * mergeS);
            pelvis.hit(-1.2F - 1.6F * mergeS);
            if (mergeS >= 0.75F) kneelT = Math.max(kneelT, 7);
        }
        if (k > 0.75F) {
            kneelT = Math.max(kneelT, 5);
        }
    }

    // ------------------------------------------------------------ 被弾

    private float lastH = 0.7F, lastDown;

    /**
     * 当たった力を体へ伝える。どこからでも呼んでよい（描かれていない人には何も起きない）。
     *
     * @param dir      押される向き（ワールド。長さは問わない。真下なら上からの打撃）
     * @param height   当たった高さ 0=足 0.5=腹 0.75=胸 1=頭
     * @param strength 0.3=軽い 0.6=ふつう 1=吹き飛ぶ
     */
    public static void hit(LivingEntity e, Vec3 dir, float height, float strength) {
        BodyState s = ALL.get(e);
        if (s == null || s.fresh || strength <= 0F) return;
        double l = dir.length();
        if (l < 1.0e-4) return;
        float down = (float) Mth.clamp(-dir.y / l, 0, 1);
        double f = Math.sqrt(dir.x * dir.x + dir.z * dir.z);
        s.hitX = f < 1.0e-4 ? 0 : dir.x / f;
        s.hitZ = f < 1.0e-4 ? 0 : dir.z / f;
        s.lastH = Mth.clamp(height, 0F, 1F);
        s.lastDown = down < 0.45F ? 0F : down;
        // 同じ打撃の知らせが2か所から来ても、強いほう1回ぶんにする
        float k = Mth.clamp(strength, 0F, 1.2F), more = s.mergeAge <= 2 ? k - s.mergeS : k;
        s.mergeS = s.mergeAge <= 2 ? Math.max(s.mergeS, k) : k;
        if (s.mergeAge > 2) s.twist = -s.twist;
        s.mergeAge = 0;
        s.hitAge = 0;
        if (s.lastDown <= 0F) {
            float r = e.yBodyRot * Mth.DEG_TO_RAD, sin = Mth.sin(r), cos = Mth.cos(r);
            s.moves.hurt(e, (float) (-sin * s.hitX + cos * s.hitZ), (float) (-cos * s.hitX - sin * s.hitZ), k, more == k);
        }
        if (more > 0F) s.push(e, more * BodyMoves.hurtSoft(s), s.lastH, s.lastDown);
        if (k >= 0.8F) s.kneelT = 9;
    }

    private void push(LivingEntity e, float s, float h, float down) {
        float r = e.yBodyRot * Mth.DEG_TO_RAD, sin = Mth.sin(r), cos = Mth.cos(r), side = 1F - down;
        float f = (float) (-sin * hitX + cos * hitZ) * side, rt = (float) (-cos * hitX - sin * hitZ) * side;
        // 上を打たれれば押された側へ反り、腹なら打たれた側へ折れ、足なら足が持っていかれる
        float up = Mth.clamp((h - 0.5F) / 0.2F, -1F, 1F), k = 0.5F + 0.5F * s, a = s <= 0F ? 0F : k * Math.min(1F, s * 2F);
        chestP.hit(-f * 27F * a * up);
        chestR.hit(-rt * 30F * a * up);
        holdP = Mth.clamp(holdP - f * 19F * a * up - 11F * a * down, -26F, 26F);
        holdR = Mth.clamp(holdR - rt * 20F * a * up, -24F, 24F);
        holdB = Mth.clamp(holdB + (up > 0F ? -f * 7F : f * 13F) * a, -16F, 16F);
        holdS = Mth.clamp(holdS + (up > 0F ? -rt * 8F : rt * 12F) * a, -14F, 14F);
        lowP.hit((up > 0F ? -f * 9F : f * 17F) * a);
        lowR.hit((up > 0F ? -rt * 10F : rt * 16F) * a);
        shiftX.hit(rt * 2.6F * a);
        shiftZ.hit(-f * 3.0F * a);
        float turn = Math.abs(rt) > 0.35F ? Math.signum(rt) : twist;
        chestY.hit(-turn * (10F + 12F * Math.abs(rt)) * a * side);
        headP.hit(f * 20F * a * Math.max(0.2F, up));
        headR.hit(rt * 20F * a * Math.max(0.2F, up));
        armOut.hit(20F * a);
        armP.hit(-f * 22F * a);
        pelvis.hit(-(0.8F + 1.6F * s) * a - 4.2F * down * a);
        if (down > 0F) { // 上から: 首と背が縮む
            chestP.hit(-20F * a * down);
            lowP.hit(-13F * a * down);
            headP.hit(-20F * a * down);
        }
        slump.x = Math.min(1F, slump.x + 0.22F * a);
    }

    /** 傷を負った知らせ（全実体。クライアント）から、向きと高さを見積もる */
    public static void damaged(LivingEntity e, @Nullable net.minecraft.world.damagesource.DamageSource src) {
        BodyState s = ALL.get(e);
        if (s == null || s.fresh || src == null) return;
        if (src.is(net.minecraft.tags.DamageTypeTags.IS_FALL)) return; // 着地の沈みで足りる
        Vec3 from = src.getSourcePosition(), at = e.position();
        double tall = Math.max(0.2, e.getBbHeight());
        var direct = src.getDirectEntity();
        if (from == null) {
            if (src.is(net.minecraft.tags.DamageTypeTags.IS_FIRE) || src.is(net.minecraft.world.damagesource.DamageTypes.MAGIC)) {
                hit(e, new Vec3(s.twist * 0.3, 0, 0.3), 0.5F, 0.16F); // 向きの無い傷は身じろぎだけ
                return;
            }
            Vec3 back = Vec3.directionFromRotation(0, e.yBodyRot).scale(-1);
            hit(e, back, 0.7F, 0.3F);
            return;
        }
        float h = 0.72F;
        Vec3 dir = at.subtract(from);
        if (direct != null && direct == src.getEntity() && direct instanceof LivingEntity a) {
            // 殴った人の視線が体のどこを通るか
            Vec3 eye = a.getEyePosition(), look = a.getViewVector(1F);
            double flat = Math.sqrt(look.x * look.x + look.z * look.z), d = Math.sqrt((at.x - eye.x) * (at.x - eye.x) + (at.z - eye.z) * (at.z - eye.z));
            if (a instanceof net.minecraft.world.entity.player.Player && flat > 0.2) h = (float) Mth.clamp((eye.y + look.y / flat * Math.max(0, d - 0.3) - at.y) / tall, 0.1, 1);
            if (a.getY() > at.y + tall * 0.75) dir = new Vec3(dir.x * 0.4, -tall, dir.z * 0.4);
            else dir = new Vec3(dir.x, 0, dir.z);
        } else if (direct != null) {
            h = (float) Mth.clamp((direct.getY() + direct.getBbHeight() * 0.5 - at.y) / tall, 0.05, 1);
            Vec3 v = direct.getDeltaMovement();
            if (v.lengthSqr() > 0.04) dir = v;
            else if (from.y > at.y + tall * 0.95) dir = new Vec3(dir.x * 0.3, -tall, dir.z * 0.3);
        } else if (from.y > at.y + tall) dir = new Vec3(dir.x * 0.3, -tall, dir.z * 0.3);
        if (dir.lengthSqr() < 1.0e-4) dir = Vec3.directionFromRotation(0, e.yBodyRot).scale(-1);
        hit(e, dir, h, 0.55F);
    }

    /** 両足が土を削り始める。2本の溝と土煙 */
    private void scrape(LivingEntity e, float dx, float dz, float power) {
        scraping = true;
        scrapeId++;
        if (e.isInvisible() || !footKnown || e.isInWater()) return;
        Vec3 dir = new Vec3(dx, 0, dz);
        for (int h = 0; h < 2; h++) BodyFx.start(e, h, new Vec3(footX[h], e.getY() + 0.02, footZ[h]), dir, power);
    }

    // ------------------------------------------------------------ 描く時刻まで進める

    /** @return 刻みの端数(tick) */
    float advance(double now) {
        seen = now;
        if (Double.isNaN(clock) || now < clock || now - clock > 40) clock = now;
        while (clock + STEP <= now) {
            float cp = chestP.v + lowP.v + leanP.v * 0.7F, cr = chestR.v + lowR.v + leanR.v * 0.7F, cy = chestY.v, py = pelvis.v;
            for (Spring s : springs) s.step(STEP);
            chestP.limit(35F);
            chestR.limit(32F);
            chestY.limit(32F);
            lowP.limit(26F);
            lowR.limit(22F);
            leanP.limit(12F);
            leanR.limit(12F);
            headP.limit(34F);
            headR.limit(26F);
            headY.limit(26F);
            armP.limit(60F);
            armR.limit(40F);
            armOut.limit(60F);
            pelvis.limit(5.5F);
            stepY.limit(9F);
            shiftX.limit(3.5F);
            shiftZ.limit(3.5F);
            // 胸が動いた分だけ、首と腕は元の所に残ろうとする
            float ap = chestP.v + lowP.v + leanP.v * 0.7F - cp, ar = chestR.v + lowR.v + leanR.v * 0.7F - cr, ay = chestY.v - cy, dy = pelvis.v - py;
            headP.v -= ap * 0.45F;
            headR.v -= ar * 0.45F;
            headY.v -= ay * 0.55F;
            armP.v -= ap * 0.9F;
            armR.v -= ar * 0.8F;
            armOut.v += Math.abs(ay) * 0.25F - dy * 3.4F;
            float k = 1F - (float) Math.exp(-STEP / 1.7F);
            for (int h = 0; h < 2; h++) ground[h] += (groundTo[h] - ground[h]) * k;
            clock += STEP;
        }
        return (float) (now - clock);
    }

    static float pivot(int bone) {
        return Rig.pivot(bone, false)[1];
    }
}
