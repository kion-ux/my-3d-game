package dev.kiso.ninkai.client.model;

import dev.kiso.ninkai.client.anim.body.BodyConfig;
import dev.kiso.ninkai.client.anim.body.BodyLayer;
import dev.kiso.ninkai.client.anim.body.BodyMoves;
import dev.kiso.ninkai.client.anim.clip.Clip;
import dev.kiso.ninkai.client.anim.clip.Track;
import dev.kiso.ninkai.client.anim.human.SignLayer;
import dev.kiso.ninkai.client.anim.rig.ArmIk;
import dev.kiso.ninkai.client.anim.rig.Pose;
import dev.kiso.ninkai.client.anim.rig.Rig;
import dev.kiso.ninkai.jutsu.HandSign;
import java.util.List;
import javax.annotation.Nullable;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * 人型モデルの両腕。クリップの ik と印（signs.json）を、2本骨のIKで腕に反映する。胸に付いた「印アンカー」座標は FORMATS §2 のとおり。
 * 腕の形はバニラと同じ前提（手首から先は前腕とひと続き）。
 */
public final class NkHumanoidPose {
    /** 片腕の状態。side: +1=右 / -1=左 */
    private static final class Arm {
        final int arm, forearm, hand;
        final float side;
        final Vector3f pos = new Vector3f();
        final Quaternionf rot = new Quaternionf();
        float weight, aim;

        Arm(NkModel m, String suffix, float side) {
            this.arm = m.boneIndex("arm" + suffix);
            this.forearm = m.boneIndex("forearm" + suffix);
            this.hand = m.boneIndex("hand" + suffix);
            this.side = side;
        }
    }

    private static final float ANCHOR_Y = 18.5F, ANCHOR_Z = -8F, HAND = 3F;
    /** 印は胸へ寄せて組む（プレイヤーと同じ） */
    private static final float SIGN_Y = 1.0F, SIGN_Z = 1.8F;

    private final Arm right, left;
    private final int chest;
    private final ArmIk ik = new ArmIk();
    private final Vector3f v = new Vector3f(), pivot = new Vector3f();
    private final Quaternionf q = new Quaternionf(), chestQ = new Quaternionf(), parentQ = new Quaternionf(), foreQ = new Quaternionf();

    private final SignLayer signs = new SignLayer();
    @Nullable private HandSign sign;
    private long serial;
    private double time;

    private NkHumanoidPose(NkModel m, Arm right, Arm left, int chest) {
        this.right = right;
        this.left = left;
        this.chest = chest;
        ik.maxStretch = 1.15F; // 箱の継ぎ目が開かない範囲
        ik.maxShift = 3F;
    }

    @Nullable
    static NkHumanoidPose create(NkModel m, @Nullable NkHumanoidPose old) {
        Arm r = new Arm(m, "_r", 1F), l = new Arm(m, "_l", -1F);
        int chest = m.boneIndex("chest");
        if (chest < 0 || r.hand < 0 || r.forearm < 0 || r.arm < 0 || l.hand < 0 || l.forearm < 0 || l.arm < 0) return null;
        NkHumanoidPose h = new NkHumanoidPose(m, r, l, chest);
        for (int i = 0; i < Rig.COUNT; i++) h.rig[i] = m.boneIndex(Rig.NAMES[i]);
        if (old != null) {
            h.sign(old.sign);
            h.look = old.look;
        }
        return h;
    }

    /** 印を結ぶ（null=解く）。次の印へは、腕を解いて捻りながら打ち合わせる */
    public void sign(@Nullable HandSign next) {
        sign(next, 4F);
    }

    /** @param ticksPerSign 印1つにかける時間 */
    public void sign(@Nullable HandSign next, float ticksPerSign) {
        if (next == sign) return;
        sign = next;
        if (next == null) signs.release(time);
        else signs.show(next, ++serial, ticksPerSign, false, time);
    }

    void advance(float dt) {
        time += dt;
        signs.update(time);
    }

    /** 再生中のクリップの ik と印を集める */
    void applyClips(NkModelInstance model, List<NkAnimator.Playing> actions) {
        right.weight = left.weight = right.aim = left.aim = 0F;
        for (NkAnimator.Playing p : actions) {
            float w = Mth.clamp(p.weight, 0F, 1F);
            if (w <= 0F) continue;
            float t = p.clip.localTime(p.time);
            clip(right, p.clip.handRight, t, w);
            clip(left, p.clip.handLeft, t, w);
        }
        float s = signs.weight;
        if (s <= 0F) return;
        for (int h = 0; h < 2; h++) {
            Arm a = h == 0 ? right : left;
            float k = a.weight < 0.01F ? 1F : s;
            a.pos.lerp(v.set(signs.pos[h]).add(0F, SIGN_Y, SIGN_Z), k);
            a.rot.slerp(signs.rot[h], k);
            a.aim = Mth.lerp(k, a.aim, 1F);
            a.weight = Mth.lerp(s, a.weight, 1F);
        }
    }

    private void clip(Arm a, @Nullable Clip.Hand hand, float t, float w) {
        if (hand == null) return;
        float goal = sample(hand.weight(), t, 1F), k = a.weight < 0.01F ? 1F : w;
        if (hand.pos() != null) a.pos.lerp(hand.pos().sample(t, v), k);
        if (hand.rot() != null) {
            hand.rot().sample(t, v);
            a.rot.slerp(NkModel.euler(v.x, v.y, v.z, q), k);
        }
        a.weight = Mth.lerp(w, a.weight, goal);
    }

    // ------------------------------------------------------------ 体の物理

    private final int[] rig = new int[Rig.COUNT];
    private static final Pose BODY = new Pose();

    /** 体を運ぶクリップの体つき */
    BodyMoves.Look look = BodyMoves.Look.SHINOBI;

    /** 歩き・走り・宙・着地を {@link BodyMoves} が作っているか。NkGait はその分を休む */
    static boolean moving(NkModelInstance m) {
        return m.animator.human() && m.entity() instanceof LivingEntity e && NkClock.inWorld() && BodyLayer.wanted(e) && !e.isBaby();
    }

    private void read(NkModelInstance m, Pose p) {
        p.reset();
        for (int i = 0; i < Rig.COUNT; i++) {
            if (rig[i] < 0) continue;
            p.rot[i].set(m.rot[rig[i]]);
            p.pos[i].set(m.pos[rig[i]]);
        }
        p.slim = false;
        p.stiffFeet = rig[Rig.FOOT_R] < 0;
    }

    private void write(NkModelInstance m, Pose p) {
        for (int i = 0; i < Rig.COUNT; i++) {
            if (rig[i] < 0) continue;
            m.rot[rig[i]].set(p.rot[i]);
            m.pos[rig[i]].set(p.pos[i]);
        }
    }

    /** 立ち姿の上に、歩き・宙・着地と並の振りを重ねる。攻撃や術のクリップはこの後 */
    void move(NkModelInstance m, NkAnimator animator) {
        if (!moving(m)) return;
        LivingEntity e = (LivingEntity) m.entity();
        float partial = Minecraft.getInstance().getTimer().getGameTimeDeltaPartialTick(true), k = Math.min(1F, BodyConfig.strength()) * (1F - animator.locomotion().stateWeight());
        BodyMoves mv = BodyMoves.use(e, look, true);
        if (e.deathTime > 0) return;
        read(m, BODY);
        float arms = BodyLayer.aiming(e) ? 0F : 1F;
        mv.gait(e, BODY, partial, k, arms);
        mv.over(e, BODY, partial, k, arms);
        mv.weapon(e, BODY, partial, k * (1F - Math.min(1F, animator.actionWeight())));
        write(m, BODY);
    }

    /** 倒れる動きを自分で見せるか（描く側が横倒しにしない） */
    static boolean falls(NkModelInstance m, LivingEntity e) {
        return m.animator.human() && NkClock.inWorld() && BodyMoves.collapses(e);
    }

    /** 姿勢の最後に、プレイヤーと同じ体の重さ（着地・傾き・被弾・足の接地）を足す */
    void body(NkModelInstance m, NkAnimator animator) {
        if (!(m.entity() instanceof LivingEntity e) || !NkClock.inWorld() || !BodyLayer.wanted(e)) return;
        Pose p = BODY;
        read(m, p);
        BodyMoves mv = BodyMoves.use(e, look, true);
        if (e.deathTime > 0) {
            if (falls(m, e) && !dev.kiso.ninkai.client.anim.clip.ClipLibrary.has(animator.resolve("death")) && mv.dying(e, p)) write(m, p);
            return;
        }
        BodyLayer.Mix x = BodyLayer.MIX.clear();
        x.partial = Minecraft.getInstance().getTimer().getGameTimeDeltaPartialTick(true);
        boolean own = moving(m);
        x.busy = Math.max(Math.max(animator.actionWeight(), signs.weight * 0.5F), own ? Math.max(mv.landing() * 0.7F, mv.striking(x.partial) * 0.85F) : 0F);
        if (own) mv.react(e, p, x.partial, 1F);
        x.fly = own ? mv.airborne(x.partial) : 0F;
        x.loco = animator.locomotion().stateWeight();
        x.walk = (own ? mv.moving(x.partial) : Mth.clamp(Math.abs(m.motion.speed) / 0.11F, 0F, 1F)) * (1F - x.loco) * (m.motion.onGround ? 1F : 0F);
        x.headYaw = m.motion.headYaw;
        BodyLayer.apply(p, e, x);
        write(m, p);
    }

    // ------------------------------------------------------------ 人の姿勢を写す

    private static final Pose UTSUSU = new Pose();
    @Nullable private Pose moto;
    private boolean kagami;
    private float utsuri;

    /** ほかの人の、解き終えた姿勢（{@code PlayerPoser.pose}）をそのまま着る。毎フレーム呼び、呼ばなければ解ける。mirror=鏡のように左右を入れ替える */
    public void utsusu(Pose from, boolean mirror, float weight) {
        moto = from;
        kagami = mirror;
        utsuri = Mth.clamp(weight, 0F, 1F);
    }

    /** 姿勢のいちばん終わり */
    void utsusu(NkModelInstance m) {
        Pose p = moto;
        moto = null;
        if (p == null || utsuri <= 0.001F) return;
        UTSUSU.copy(p);
        UTSUSU.localsFromWorld();
        for (int i = 0; i < Rig.COUNT; i++) {
            if (rig[i] < 0) continue;
            int j = kagami ? Rig.mirror(i) : i;
            Quaternionf r = UTSUSU.rot[j];
            q.set(r.x, kagami ? -r.y : r.y, kagami ? -r.z : r.z, r.w);
            Vector3f o = UTSUSU.pos[j];
            m.rot[rig[i]].slerp(q, utsuri);
            m.pos[rig[i]].lerp(v.set(kagami ? -o.x : o.x, o.y, o.z), utsuri);
        }
    }

    private float sample(@Nullable Track track, float t, float fallback) {
        return track == null ? fallback : track.sample(t, v).x;
    }

    void applyHands(NkModelInstance model) {
        if (right.weight <= 0.01F && left.weight <= 0.01F) return;
        model.computeGlobals();
        model.globalRotation(chest, chestQ);
        solve(model, right);
        solve(model, left);
    }

    private void solve(NkModelInstance m, Arm a) {
        float w = a.weight;
        if (w <= 0.01F) return;
        NkModel.Bone c = m.model().bones[chest], arm = m.model().bones[a.arm], forearm = m.model().bones[a.forearm], hand = m.model().bones[a.hand];
        ik.upper = Math.abs(forearm.oy);
        ik.fore = Math.abs(hand.oy) + HAND * a.aim;
        ik.aim = a.aim;
        a.rot.transform(v.set(0F, -HAND * a.aim, 0F)).add(a.pos);
        m.globalPoint(chest, v.x - c.px, v.y + ANCHOR_Y - c.py, v.z + ANCHOR_Z - c.pz, ik.target);
        a.rot.transform(ik.wish.set(0F, ik.fore, 0F));
        chestQ.transform(ik.wish).add(ik.target);
        // 腕の中心線は支点から横にずれている。肩は中心線の上に取る
        m.globalRotation(arm.parent, parentQ);
        m.globalPoint(a.arm, 0F, 0F, 0F, pivot);
        parentQ.transform(ik.shoulder.set(forearm.ox, 0F, 0F)).add(pivot);
        chestQ.transform(ik.pole.set(a.side * 0.75F, -1F, 0.25F));
        chestQ.transform(ik.lean.set(-a.side * 0.55F, 0.05F, -0.83F));
        ik.solve();
        parentQ.conjugate(q).mul(ik.arm);
        m.rot[a.arm].slerp(q, w);
        ik.arm.transform(v.set(-forearm.ox, 0F, 0F)).add(ik.base).sub(pivot);
        parentQ.transformInverse(v);
        m.pos[a.arm].fma(w, v);
        m.rot[a.forearm].slerp(q.rotationX(ik.bend), w);
        float s = Mth.lerp(w, 1F, ik.upperLen / ik.upper);
        if (s > 1F) {
            m.scl[a.arm].y *= s;
            m.scl[a.hand].y /= s;
        }
        // 手の骨の向き（持ち物用）。印では腕とまっすぐ
        m.globalRotation(a.forearm, foreQ);
        chestQ.mul(a.rot, parentQ);
        foreQ.conjugate(q).mul(parentQ).slerp(foreQ.identity(), a.aim);
        m.rot[a.hand].slerp(q, w);
    }
}
