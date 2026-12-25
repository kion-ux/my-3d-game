package dev.kiso.ninkai.client.anim.body;

import dev.kiso.ninkai.client.anim.rig.Pose;
import dev.kiso.ninkai.client.anim.rig.Rig;
import dev.kiso.ninkai.client.model.NkClock;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.item.CrossbowItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ProjectileWeaponItem;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * クリップの姿勢の最後に、体の重さを足す（docs/MOTION.md 1-3）。
 * 局所値を書き換えて {@link Pose#solve} を済ませ、最後に脚を足の目標へ合わせる。プレイヤー・自作の人型・バニラの人型の敵が同じ物を使う。
 */
public final class BodyLayer {
    /** 呼ぶ側の事情 */
    public static final class Mix {
        /** 全体の強さ。忍モードの外のプレイヤーは控えめに */
        public float strength = 1F;
        /** 体じゅうを決めているクリップ（攻撃・術・受け）の重み。加速の傾き・首に合わせた捻りが引く */
        public float busy;
        /** 専用の移動クリップ（忍走り・壁走りなど）の重み。傾きと空中の姿勢が引く */
        public float loco;
        /** 宙のクリップの重み。手続きの宙の姿が引く（足を床から離すのはそのまま） */
        public float fly;
        /** 歩きの手続きの重み。体の上下を足の接地に合わせる */
        public float walk;
        /** 世界の中で描いているか。false（持ち物画面など）では足の踏み替えと地面を使わない */
        public boolean world = true;
        /** 立ち止まった構えで足を床へ留めるか */
        public boolean plant = true;
        public float headYaw;
        public float partial;

        public Mix clear() {
            strength = 1F;
            busy = loco = fly = walk = headYaw = 0F;
            world = plant = true;
            return this;
        }
    }

    public static final Mix MIX = new Mix();
    private static final float U = 0.9375F / 16F;
    private static final Quaternionf Q = new Quaternionf(), C0 = new Quaternionf(), C1 = new Quaternionf(), FLAT = new Quaternionf();
    private static final Vector3f V = new Vector3f();
    private static final Vector3f[] SOLE = {new Vector3f(), new Vector3f()};
    private static final Quaternionf[] FOOT = {new Quaternionf(), new Quaternionf()};

    private BodyLayer() {}

    /** この相手に今、体の物理が要るか */
    public static boolean wanted(LivingEntity e) {
        return BodyConfig.strength() > 0F && !e.isSpectator();
    }

    public static boolean mobs() {
        return BodyConfig.vanillaMobs();
    }

    /** 弓・弩・盾などで腕の向きが決まっている（上体に手を出さない） */
    public static boolean aiming(LivingEntity e) {
        if (e.isUsingItem()) return true;
        for (InteractionHand h : InteractionHand.values()) {
            ItemStack s = e.getItemInHand(h);
            if (CrossbowItem.isCharged(s) || e instanceof Mob m && m.isAggressive() && s.getItem() instanceof ProjectileWeaponItem) return true;
        }
        return false;
    }

    private static float rad(float deg) {
        return deg * Mth.DEG_TO_RAD;
    }

    private static Quaternionf rot(float x, float y, float z) {
        return Q.rotationZYX(rad(z), rad(y), rad(x));
    }

    /** p の局所値に体の重さを足し、{@link Pose#solve} と脚のIKまで済ませる */
    public static void apply(Pose p, LivingEntity e, Mix m) {
        float k = BodyConfig.strength() * m.strength;
        double now = NkClock.now();
        BodyState s = BodyState.of(e);
        float rest = s.advance(now), all = Mth.clamp(s.all.at(rest), 0F, 1F);
        k *= all;
        if (k <= 0.005F) {
            p.solve();
            s.footKnown = false;
            return;
        }
        boolean world = m.world;
        float busy = Mth.clamp(m.busy, 0F, 1F), loco = Mth.clamp(m.loco, 0F, 1F), up = k * Mth.clamp(s.upper.at(rest), 0F, 1F), calm = 1F - Math.max(busy, loco);
        float air = Mth.clamp(s.air.at(rest), 0F, 1F) * k * calm, tired = Mth.clamp(s.tired.at(rest), 0F, 1F) * k * (1F - busy * 0.7F);
        float kneel = Mth.clamp(s.kneel.at(rest), 0F, 1F) * k * (1F - loco), skid = Mth.clamp(s.skid.at(rest), 0F, 1F) * k, brake = Mth.clamp(s.brake.at(rest), 0F, 1.2F) * k * (1F - busy) * (1F - skid);
        float blown = Mth.clamp(s.blown.at(rest), 0F, 1.1F) * k * (1F - busy * 0.8F);
        air *= 1F - Math.min(1F, blown);
        float off = air;
        air *= 1F - Mth.clamp(m.fly, 0F, 1F);
        float soft = 1F - 0.8F * busy; // 着地や打撃のクリップが自分で沈む時は、ばねを重ねすぎない
        kneel *= soft;
        float yr = e.yBodyRot * Mth.DEG_TO_RAD, ys = Mth.sin(yr), yc = Mth.cos(yr);
        float bf = -ys * s.brakeX + yc * s.brakeZ, br0 = -yc * s.brakeX - ys * s.brakeZ;
        float ff = -ys * s.flyX + yc * s.flyZ, fr = -yc * s.flyX - ys * s.flyZ;

        // 1. クリップの足の位置を覚える
        p.solveLegs();
        float low = Float.MAX_VALUE;
        for (int h = 0; h < 2; h++) {
            int shin = h == 0 ? Rig.SHIN_R : Rig.SHIN_L;
            FOOT[h].set(p.wrot[shin]).mul(p.rot[Rig.FOOT_R + h]);
            p.wrot[Rig.FOOT_R + h].transform(SOLE[h].set(0F, -Rig.SOLE, 0F)).add(p.wpos[Rig.FOOT_R + h]);
            low = Math.min(low, SOLE[h].y);
        }
        // 歩き: 低いほうの足がいつも床に触れるよう、体ごと下げる
        float hug = Mth.clamp(low, -1F, 3.2F) * m.walk * k * (1F - off);
        for (int h = 0; h < 2; h++) SOLE[h].y -= hug;

        // 2. 体幹
        float body = (float) Math.min(1, k);
        C0.set(p.rot[Rig.HIPS]).mul(p.rot[Rig.TORSO]).mul(p.rot[Rig.CHEST]);
        float lp = s.leanP.at(rest) * k * (1F - loco * 0.6F) * (1F - busy * 0.6F), lr = s.leanR.at(rest) * k * (1F - loco * 0.6F) * (1F - busy * 0.6F);
        float cp = s.chestP.at(rest) * k, cr = s.chestR.at(rest) * k, cy = s.chestY.at(rest) * k, bp = s.lowP.at(rest) * k * (1F - 0.5F * busy), br = s.lowR.at(rest) * k * (1F - 0.5F * busy);
        cp *= 1F - 0.5F * busy;
        float slump = Mth.clamp(s.slump.at(rest), 0F, 1F) * k;
        float rise = Mth.clamp(s.rise.at(rest), -1F, 1F), reach = Mth.clamp(s.reach.at(rest), 0F, 1F) * air;
        // 空中: 進む向きへ沿う。昇りは伸び、落ちは腹が折れる
        float flyP = air * (-Mth.clamp(s.forward * 26F, -9F, 13F) + rise * 5F - (rise < 0F ? -rise * 11F : 0F)), flyR = air * Mth.clamp(-s.right * 26F, -11F, 11F);
        float sway = (float) Math.sin(now * (0.28 + tired * 0.02)), breath = tired * sway;
        // 向きの遅れ: 胸 → 腰 → 足
        float by = Mth.rotLerp(m.partial, e.yBodyRotO, e.yBodyRot);
        float hipLag = world ? Mth.clamp(Mth.wrapDegrees(by - s.hipYaw.at(rest)), -38F, 38F) * k * (1F - busy * 0.5F) : 0F;
        float chestLag = world ? Mth.clamp(Mth.wrapDegrees(by - s.chestYaw.at(rest)), -26F, 26F) * k * (1F - busy * 0.5F) : 0F;
        // 首に合わせて胸が付いていく
        float follow = Mth.clamp(m.headYaw, -60F, 60F) * (1F - busy) * Math.min(1F, up);

        // 押された向きへ滑っている間: 体を進む向きの反対へ倒して踏ん張る
        float sp = Math.max(s.speed, 0.05F), sf = s.forward / sp, sr = s.right / sp;
        float digP = skid * sf * 17F, digR = skid * sr * 15F;

        p.rot[Rig.HIPS].premul(rot(lp * 0.4F + bp * 0.35F + flyP * 0.5F + digP * 0.5F - 8F * kneel + 13F * brake * bf - 17F * blown * ff, hipLag + follow * 0.08F + 12F * brake, lr * 0.45F + br * 0.35F + flyR * 0.5F + digR * 0.5F + 11F * brake * br0 - 17F * blown * fr));
        p.rot[Rig.TORSO].premul(rot((lp * 0.3F + bp * 0.65F + flyP * 0.25F + digP * 0.25F) * up / Math.max(k, 0.01F) - 7F * tired - 4F * slump - 8F * kneel - 9F * brake * bf - 4F * blown,
            -hipLag * 0.45F + follow * 0.12F, lr * 0.3F + br * 0.65F + flyR * 0.25F + digR * 0.25F));
        float uk = up / Math.max(k, 0.01F);
        p.rot[Rig.CHEST].premul(rot((lp * 0.3F + cp + flyP * 0.25F + digP * 0.25F - 7F * slump) * uk - 8F * tired + 3.6F * breath - 5F * kneel,
            (chestLag - hipLag * 0.55F + cy) * uk + follow * 0.18F - 20F * brake * uk, (lr * 0.25F + cr + flyR * 0.25F + digR * 0.25F) * uk));
        // 腰: 足の上に重さを保つ
        Vector3f hp = p.pos[Rig.HIPS];
        float drop = 0F;
        if (world) drop = Mth.clamp(Math.min(s.ground[0], s.ground[1]) + 0.6F, Mth.lerp(Math.min(1F, m.walk), -8.2F, -3.2F), 0F) * body * (1F - off);
        float py = s.pelvis.at(rest) * k * soft, sink = -hug + drop + s.stepY.at(rest) * k * (1F - off);
        sink = Mth.lerp(Math.min(1F, m.walk), sink, Math.max(sink, -5.2F)); // 段を上る間に腰まで沈まない
        hp.y += sink + py - 4.6F * kneel - 2.9F * brake - 2.6F * skid - 0.8F * tired - 0.5F * slump + 0.35F * breath;
        hp.x += s.shiftX.at(rest) * k - 11F * Mth.sin(rad(lr * 0.4F)) * 0.45F;
        hp.z += s.shiftZ.at(rest) * k + 11F * Mth.sin(rad(lp * 0.4F)) * 0.55F;
        hp.z += skid * sf * 1.6F + 2.4F * brake * bf - 1.5F * blown * ff;
        hp.x += -2.0F * brake * br0 + 1.2F * blown * fr;
        hp.x += -skid * sr * 1.6F;

        // 首は相手を見続ける。体が急に動いた分だけ遅れて揺れる
        C1.set(p.rot[Rig.HIPS]).mul(p.rot[Rig.TORSO]).mul(p.rot[Rig.CHEST]);
        C1.conjugate().mul(C0).mul(p.rot[Rig.HEAD]);
        p.rot[Rig.HEAD].slerp(C1, 0.82F);
        p.rot[Rig.HEAD].premul(rot(s.headP.at(rest) * up * (1F - 0.6F * busy) - 7F * tired - 2F * breath - 5F * slump, s.headY.at(rest) * up, s.headR.at(rest) * up));
        // 腕: 肩からぶらさがって遅れる
        float ap = s.armP.at(rest) * up, ar = s.armR.at(rest) * up, ao = s.armOut.at(rest) * up;
        for (int h = 0; h < 2; h++) {
            float side = h == 0 ? 1F : -1F, w = (1F - busy * 0.72F) * (1F - loco * 0.6F);
            int a = h == 0 ? Rig.ARM_R : Rig.ARM_L;
            float out = Math.max(ao, -7F) * 0.7F * w + air * uk * (rise < 0F ? -rise * 58F : -rise * 3F) + reach * uk * 16F + 7F * skid + 5F * kneel + uk * brake * (h == 0 ? 34F : 20F) + uk * blown * 16F;
            float back = ap * 0.75F * w + air * uk * (rise > 0F ? -16F * rise : (h == 0 ? 8F : 34F) * -rise) - 6F * tired + uk * brake * (h == 0 ? -26F : 30F) + uk * blown * (h == 0 ? 6F : 20F) * -ff;
            p.rot[a].premul(rot(back, 0F, side * out + ar * 0.6F * w));
            p.rot[a + 1].rotateX(rad(Math.min(34F, (Math.abs(ap) * 0.35F + Math.max(ao, 0F) * 0.55F) * w + air * uk * 16F + 10F * tired + 8F * kneel + uk * 16F * brake + uk * 14F * blown)));
            if (tired > 0F) p.pos[a].y += (0.25F + 0.45F * sway) * tired;
        }
        p.solve();

        // 3. 足
        feet(p, e, s, m, now, k, air, off, rise, reach, busy, loco, kneel, skid, brake, blown, sf, sr, bf, br0, ff, fr);
    }

    /** 足を世界の床へ合わせて脚を解く */
    private static void feet(Pose p, LivingEntity e, BodyState s, Mix m, double now, float k, float air, float off, float rise, float reach, float busy, float loco, float kneel, float skid, float brake, float blown, float sf, float sr, float bf, float br, float ff, float fr) {
        float yaw = Mth.rotLerp(m.partial, e.yBodyRotO, e.yBodyRot), r = yaw * Mth.DEG_TO_RAD, sin = Mth.sin(r), cos = Mth.cos(r), u = U * BodyMoves.size(e);
        double x = Mth.lerp(m.partial, e.xo, e.getX()), z = Mth.lerp(m.partial, e.zo, e.getZ());
        float dt = Double.isNaN(s.footAt) ? 20F : (float) Mth.clamp(now - s.footAt, 0, 20);
        if (m.world) {
            s.footAt = now;
            if (dt > 6F) s.footKnown = false;
        }
        boolean hold = m.world && m.plant && s.onGround && s.speed < 0.035F && busy < 0.35F && loco < 0.2F && off < 0.2F && skid < 0.2F;
        int back = e.getMainArm() == net.minecraft.world.entity.HumanoidArm.LEFT ? 1 : 0; // 膝をつくのは後ろ足
        for (int h = 0; h < 2; h++) {
            Vector3f t = SOLE[h];
            Quaternionf q = FOOT[h];
            // クリップの足の向き（つま先の左右）
            q.transform(V.set(0F, 0F, -1F));
            float toe = Math.abs(V.y) > 0.97F ? 0F : (float) Mth.atan2(-V.x, -V.z), free = t.y;
            float side = h == 0 ? 1F : -1F;
            // 踏ん張り・片膝・滑り
            boolean lead = h == 1 - back; // 踵を立てる前の足
            if (brake > 0F) {
                float w = Math.min(1F, brake), reachF = lead ? 7.6F : -3.0F;
                t.z = Mth.lerp(w, t.z, -bf * reachF + (1F - Math.abs(bf)) * side * 0.6F);
                t.x = Mth.lerp(w, t.x, br * reachF + side * 2.6F);
                t.y = Mth.lerp(w, t.y, lead ? 0.7F : 0F);
                free = Mth.lerp(w, free, 0F);
                toe = Mth.lerp(w, toe, lead ? 0F : -side * 0.55F);
            }
            if (kneel > 0F) {
                t.z = Mth.lerp(kneel, t.z, h == back ? 4.6F : -3.6F);
                t.x = Mth.lerp(kneel, t.x, side * 2.6F);
            }
            if (skid > 0F) {
                // 押される側へ後ろ足を伸ばし、来た側の足を残す
                float along = h == back ? 5.4F : -4.4F;
                t.z = Mth.lerp(skid, t.z, -sf * along + (Math.abs(sf) < 0.5F ? side * 0.8F : 0F));
                t.x = Mth.lerp(skid, t.x, sr * along * 0.8F + side * 2.7F);
                t.y = Mth.lerp(skid, t.y, 0F);
                free = Mth.lerp(skid, free, 0F);
            }

            if (blown > 0F) { // 飛ばされる: 足は打たれた側に残り、膝が緩む
                float w = Math.min(1F, blown);
                t.z = Mth.lerp(w, t.z, ff * (lead ? 7.0F : 4.0F) + (lead ? -1.2F : 1.6F));
                t.x = Mth.lerp(w, t.x, -fr * (h == 0 == fr > 0F ? 3.4F : 6.0F) + side * 2.1F);
                t.y = Mth.lerp(w, t.y, lead ? 3.0F : 1.0F);
                free = Mth.lerp(w, free, 5F);
            }

            float lift = 0F, yawFix = 0F;
            if (m.world) {
                // 目標（モデル座標）→ ワールド
                double wx = x + (-cos * t.x + sin * t.z) * u, wz = z + (-sin * t.x - cos * t.z) * u;
                float wy = yaw - toe * Mth.RAD_TO_DEG;
                lift = plant(s, h, wx, wz, wy, free, hold, dt, u);
                double ox = s.footX[h] - wx, oz = s.footZ[h] - wz;
                t.x += (float) (-cos * ox - sin * oz) / u * k;
                t.z += (float) (sin * ox - cos * oz) / u * k;
                yawFix = -Mth.wrapDegrees(s.footYaw[h] - wy) * k;
            }
            float floor = m.world ? s.ground[h] * Math.min(1F, k) * (1F - off) : 0F;
            t.y += floor + lift;
            // 空中: 足が流れ、着地の前に伸びる
            if (air > 0F) {
                float flow = (1F - reach), still = 0.6F * Math.min(1F, air) * m.walk; // 歩きの足の振りは空中では弱まる
                t.z = Mth.lerp(still, t.z, 0F);
                t.y = Mth.lerp(still, t.y, 0.6F);
                t.z += air * (h == back ? 1F : -1F) * 1.6F * flow + air * Mth.clamp(s.forward * 9F, -3F, 3F) * flow * (rise > 0F ? 1F : -0.4F);
                t.y += air * ((h == back ? 2.2F : 6.0F) * Math.max(0F, -rise) * flow);
                t.y = Mth.lerp(reach, t.y, h == back ? 0.2F : -0.2F);
                t.z = Mth.lerp(reach, t.z, h == back ? 1.4F : -2.0F);
            }
            t.y = Math.max(t.y, off > 0.3F ? -3F : floor - 0.6F);

            // 足の裏を床に合わせる
            float contact = Mth.clamp(1F - (free - 0.4F) / 2.4F, 0F, 1F) * (1F - off) * Math.min(1F, k * 1.5F);
            if (yawFix != 0F) q.premul(Q.rotationY(rad(yawFix)));
            FLAT.rotationY(toe + rad(yawFix));
            q.conjugate(C1).mul(FLAT);
            Pose.clamp(C1, 25F * contact);
            q.mul(C1);
            if (kneel > 0F && h == back) q.mul(Q.rotationX(rad(-46F * kneel)));
            if (brake > 0F && lead) q.mul(Q.rotationX(rad(27F * brake)));
            if (blown > 0F) q.mul(Q.rotationX(rad((lead ? 10F : -26F) * blown)));
            if (air > 0F) q.mul(Q.rotationX(rad(-16F * air * (1F - reach * 0.6F))));
            q.transform(V.set(0F, Rig.SOLE, 0F)).add(t);
            p.leg(h, V, q, 34F);
        }
        if (m.world) s.footKnown = true;
    }

    /** 足の踏み替え。床に着いた足は世界に留まり、離れすぎたら浮かせて置き直す。@return 浮かせる高さ(px) */
    private static float plant(BodyState s, int h, double x, double z, float yaw, float free, boolean hold, float dt, float u) {
        if (!s.footKnown) {
            s.foot[h] = BodyState.FREE;
            s.resX[h] = s.resZ[h] = s.resYaw[h] = 0F;
            set(s, h, x, z, yaw);
            return 0F;
        }
        boolean up = free > 0.45F;
        if (!hold || up) {
            if (s.foot[h] != BodyState.FREE) {
                s.foot[h] = BodyState.FREE;
                s.resX[h] = (float) (s.footX[h] - x);
                s.resZ[h] = (float) (s.footZ[h] - z);
                s.resYaw[h] = Mth.wrapDegrees(s.footYaw[h] - yaw);
            }
            float k = (float) Math.exp(-dt / 1.1F);
            s.resX[h] *= k;
            s.resZ[h] *= k;
            s.resYaw[h] *= k;
            set(s, h, x + s.resX[h], z + s.resZ[h], yaw + s.resYaw[h]);
            return Math.min(1.1F, (Math.abs(s.resX[h]) + Math.abs(s.resZ[h])) / u * 0.4F);
        }
        if (s.foot[h] == BodyState.FREE) s.foot[h] = BodyState.LOCKED;
        double dx = x - s.footX[h], dz = z - s.footZ[h];
        float far = (float) Math.sqrt(dx * dx + dz * dz) / u, turn = Math.abs(Mth.wrapDegrees(yaw - s.footYaw[h])), need = Math.max(far / 1.9F, turn / 42F);
        if (s.foot[h] == BodyState.LOCKED) {
            boolean other = s.foot[1 - h] == BodyState.STEPPING && s.stepT[1 - h] < 0.62F;
            // 二人の足のうち遠いほうから動かす
            double ox = x - s.footX[1 - h];
            if (need > 1F && (!other || need > 4F)) {
                s.foot[h] = BodyState.STEPPING;
                s.stepT[h] = 0F;
                s.stepLen[h] = Mth.clamp(4.6F - need * 0.35F, 3F, 4.4F);
                s.fromX[h] = s.footX[h];
                s.fromZ[h] = s.footZ[h];
                s.fromYaw[h] = s.footYaw[h];
            }
            return 0F;
        }
        float t = s.stepT[h] = Math.min(1F, s.stepT[h] + dt / s.stepLen[h]), w = t * t * (3F - 2F * t);
        float dist = (float) Math.hypot(x - s.fromX[h], z - s.fromZ[h]) / u + Math.abs(Mth.wrapDegrees(yaw - s.fromYaw[h])) * 0.05F;
        set(s, h, Mth.lerp(w, s.fromX[h], x), Mth.lerp(w, s.fromZ[h], z), s.fromYaw[h] + Mth.wrapDegrees(yaw - s.fromYaw[h]) * w);
        if (t >= 1F) s.foot[h] = BodyState.LOCKED;
        return 4F * t * (1F - t) * Mth.clamp(0.7F + dist * 0.22F, 0F, 2.4F);
    }

    private static void set(BodyState s, int h, double x, double z, float yaw) {
        s.footX[h] = x;
        s.footZ[h] = z;
        s.footYaw[h] = yaw;
    }
}
