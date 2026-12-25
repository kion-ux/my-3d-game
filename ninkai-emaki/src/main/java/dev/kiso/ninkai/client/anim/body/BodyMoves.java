package dev.kiso.ninkai.client.anim.body;

import dev.kiso.ninkai.client.anim.clip.Clip;
import dev.kiso.ninkai.client.anim.clip.ClipLibrary;
import dev.kiso.ninkai.client.anim.clip.Track;
import dev.kiso.ninkai.client.anim.rig.Pose;
import dev.kiso.ninkai.client.anim.rig.Rig;
import dev.kiso.ninkai.client.model.NkClipEvents;
import dev.kiso.ninkai.client.model.NkClock;
import dev.kiso.ninkai.client.model.BoneSources;
import dev.kiso.ninkai.core.NkAttachments;
import dev.kiso.ninkai.ninja.MoveState;
import dev.kiso.ninkai.ninja.NinjaStatus;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import javax.annotation.Nullable;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.AxeItem;
import net.minecraft.world.item.BowItem;
import net.minecraft.world.item.CrossbowItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ProjectileWeaponItem;
import net.minecraft.world.item.TridentItem;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * 体を運ぶクリップ（tools/nk/content/clips_ashi.py・clips_yarare.py）を、実体の動きだけを見て選び、混ぜる。
 * 歩き〜走り、踏み切り・宙・着地、走り出し・止まり・振り向き、軽い被弾、最期、並の敵の振り。プレイヤー・自作の人型・バニラの敵で共通。
 * 呼ぶ順: {@link #gait}（土台） → 立ち姿 → {@link #over}（宙・着地） → 攻撃や術 → {@link #react}（被弾） → {@link BodyLayer#apply}。
 */
public final class BodyMoves {
    /** 体つき */
    public enum Look {
        /** 忍 */
        SHINOBI,
        /** 忍モードの外の人 */
        HITO,
        /** 得物を持つ兵（骸骨・豚鬼・略奪者など） */
        HEI,
        /** 屍（ゾンビの仲間） */
        SHIKABANE
    }

    private static final int WALK = 0, JOG = 1, RUN = 2, NINJA = 3, BACK = 4, SIDE = 5, SNEAK = 6, CORPSE = 7, N = 8;
    private static final String[] GAIT = {"aruki", "kobashiri", "hashiri", "ninja_run", "ushiro", "yoko", "shinobi_ashi", "shikabane"};
    /** 1周期で進む距離(ブロック)。clips_ashi.py の STRIDE と揃える */
    private static final float[] STRIDE = {1.25F, 2.3F, 3.05F, 3.4F, 1.05F, 1.0F, 1.0F, 1.0F};

    /** 一度きりの動き */
    private static final class Shot {
        final Clip clip;
        final boolean mirror;
        final double start;
        float strength;
        double stop = Double.NaN;
        float fired = -1.0e-3F;

        Shot(Clip clip, boolean mirror, float strength, double now) {
            this.clip = clip;
            this.mirror = mirror;
            this.strength = strength;
            this.start = now;
        }

        void stop(double now) {
            if (Double.isNaN(stop)) stop = now;
        }

        float weight(double now) {
            if (clip.loop == Clip.Loop.ONCE && now - start >= clip.length) stop(start + clip.length);
            float in = clip.fadeIn <= 0F ? 1F : smooth((float) (now - start) / clip.fadeIn);
            return in * (Double.isNaN(stop) ? 1F : smooth(1F - (float) (now - stop) / Math.max(0.01F, clip.fadeOut)));
        }

        boolean dead(double now) {
            weight(now);
            return !Double.isNaN(stop) && now - stop >= clip.fadeOut;
        }
    }

    private final BodyState s;
    private Look look = Look.HITO;
    /** 自作の模型（基準の位置をクリップだけで決める） */
    private boolean rigged;
    private final float[] w = new float[N], wO = new float[N];
    private float phase, phaseO, move, moveO, turn, turnO, sneak, sneakO, stand, standO;
    /** 宙: 姿の重みと、落ちる速さで進む時刻 */
    private float air, airO, u, uO;
    private boolean leap, leapLeft, wasGround = true;
    private int airTicks, turnWait, stopWait = -1;
    private float lastSpeed, fall;
    private final List<Shot> adds = new ArrayList<>(), lands = new ArrayList<>(), hurts = new ArrayList<>();
    @Nullable private Shot death;
    /** 並の敵の振り */
    private float wind, windO, swing = -1F, swingO = -1F, reach, reachO, draw, drawO;
    private int since = 40, swings, lastSwing;
    private boolean swinging, near, drew, loaded;
    @Nullable private String arm;

    BodyMoves(BodyState s) {
        this.s = s;
    }

    static BodyMoves of(LivingEntity e) {
        return BodyState.of(e).moves;
    }

    @Nullable
    private static Clip clip(String name) {
        return ClipLibrary.has(dev.kiso.ninkai.util.NkId.of("player/" + name)) ? ClipLibrary.get("player/" + name) : null;
    }

    private static float smooth(float x) {
        x = Mth.clamp(x, 0F, 1F);
        return x * x * (3F - 2F * x);
    }

    private static float step(float a, float b, float x) {
        return smooth((x - a) / (b - a));
    }

    static float size(LivingEntity e) {
        return Math.max(0.05F, e.getScale() * (e.isBaby() && !(e instanceof Player) ? 0.5F : 1F));
    }

    private static MoveState moveState(LivingEntity e) {
        NinjaStatus st = e.getExistingDataOrNull(NkAttachments.STATUS);
        return st == null ? MoveState.NONE : st.move;
    }

    // ------------------------------------------------------------ 毎tick

    void reset() {
        java.util.Arrays.fill(w, 0F);
        java.util.Arrays.fill(wO, 0F);
        phase = phaseO = move = moveO = turn = turnO = sneak = sneakO = air = airO = 0F;
        stand = standO = 1F;
        wasGround = true;
        airTicks = 0;
        adds.clear();
        lands.clear();
        hurts.clear();
        death = null;
        wind = windO = reach = reachO = draw = drawO = 0F;
        swing = swingO = -1F;
        stopWait = -1;
    }

    void tick(LivingEntity e, boolean out, boolean free, float vy, boolean braking) {
        double now = NkClock.now();
        float size = size(e), v = s.speed / size;
        boolean g = BodyState.grounded(e);
        System.arraycopy(w, 0, wO, 0, N);
        phaseO = phase;
        moveO = move;
        turnO = turn;
        sneakO = sneak;
        airO = air;
        uO = u;
        standO = stand;
        if (phase > 64F) {
            phase -= 64F;
            phaseO -= 64F;
        }
        boolean slid = s.sliding();
        float mv = out || slid || !g && airTicks > 1 ? 0F : step(0.012F, 0.06F, v);
        move += (mv - move) * (mv > move ? 0.55F : 0.4F);
        if (move < 0.004F) move = 0F;
        stand += ((out ? 0F : 1F) - stand) * 0.35F;
        // 進む向き
        float f = v < 0.008F ? 1F : s.forward / s.speed, r = v < 0.008F ? 0F : s.right / s.speed, ar = Math.abs(r);
        float back = v < 0.008F ? 0F : step(-0.12F, -0.5F, f), side = v > 0.2F ? 0F : step(0.8F, 0.95F, ar) * (1F - back);
        float want = (float) Mth.atan2(-r * (back > 0.5F ? -1F : 1F), Math.max(0.05F, Math.abs(f))) * Mth.RAD_TO_DEG;
        turn += (Mth.clamp(want, -58F, 58F) * (1F - side) - turn) * 0.35F;
        sneak += ((e.isCrouching() && g ? 1F : 0F) - sneak) * 0.4F;
        boolean ninja = look == Look.SHINOBI && (moveState(e) == MoveState.NINJA_RUN || !(e instanceof Player) && v > 0.24F);
        float[] t = new float[N];
        float fwd = (1F - back) * (1F - side);
        if (e.isCrouching()) t[SNEAK] = 1F;
        else {
            t[BACK] = back;
            t[SIDE] = side;
            if (ninja) t[NINJA] = fwd;
            else {
                float run = step(0.235F, 0.28F, v), jog = step(0.125F, 0.19F, v);
                t[RUN] = fwd * run;
                t[JOG] = fwd * (1F - run) * jog;
                t[look == Look.SHIKABANE ? CORPSE : WALK] = fwd * (1F - run) * (1F - jog);
            }
        }
        float stride = 0F, sum = 0F, k = move < 0.05F ? 1F : 0.34F;
        for (int i = 0; i < N; i++) {
            w[i] += (t[i] - w[i]) * k;
            stride += w[i] * STRIDE[i];
            sum += w[i];
        }
        // ゆっくりなら歩幅も縮む
        stride = stride / Math.max(0.01F, sum) * (0.62F + 0.38F * step(0.02F, 0.1F, v));
        float before = phase;
        if (!out && (g || airTicks < 3)) phase += v / stride * (e.isCrouching() && f < -0.3F ? -1F : 1F);
        if (g && (w[JOG] + w[RUN] + w[NINJA]) * move > 0.7F && Mth.floor(phase * 2F) != Mth.floor(before * 2F) && !e.isInWater()) stepDust(e, w[RUN] + w[NINJA] > 0.5F ? 0.5F : 0.25F);

        // 宙
        if (!g) fall = Math.max(fall * 0.92F, -vy);
        if (!g && wasGround) {
            leap = v > 0.1F && f > 0.2F;
            leapLeft = Mth.frac(phase) >= 0.5F;
            u = uO = vy > 0.1F ? 0F : 12F;
            for (Shot x : lands) x.stop(now);
        }
        airTicks = g ? 0 : airTicks + 1;
        air += ((free ? 1F : 0F) - air) * (free ? 0.5F : 0.6F);
        if (air < 0.01F) air = 0F;
        if (free) {
            float to = vy > 0F ? 14F * (1F - Math.min(1F, vy / 0.4F)) : vy > -0.5F ? 14F - vy * 16F : Math.min(30F, 22F + (-vy - 0.5F) * 11F);
            u += (Math.max(to, vy > 0F ? u : 0F) - u) * 0.45F;
        }
        if (g && !wasGround) {
            if (fall > 0.14F && !out && !e.onClimbable() && !e.isInWater()) land(e, fall, v, now);
            fall = 0F;
        }

        // 走り出し・止まり・振り向き
        if (g && !out && look != Look.SHIKABANE) {
            if (lastSpeed < 0.05F && v > 0.09F && f > 0.3F && !slid) shot(adds, "hashiri_dashi", Mth.frac(phase) >= 0.5F, Mth.clamp(v * 3.2F, 0.3F, 1F), now);
            if (braking) stopWait = 2;
            else if (stopWait > 0 && --stopWait == 0 && v < 0.08F) shot(adds, "tomari", false, 0.9F, now);
        }
        turnWait--;
        float lag = Mth.wrapDegrees(e.yBodyRot - s.hipYaw.x);
        if (g && v < 0.05F && turnWait <= 0 && Math.abs(lag) > 26F && !out) {
            shot(adds, "furimuki", lag > 0F, Mth.clamp(Math.abs(lag) / 55F, 0.4F, 1F), now);
            turnWait = 11;
        }
        lastSpeed = v;
        wasGround = g;
        for (List<Shot> l : List.of(adds, lands, hurts)) {
            for (Shot x : l) events(e, x, (float) (now - x.start));
            l.removeIf(x -> x.dead(now));
        }
        if (look == Look.HEI || look == Look.SHIKABANE) foe(e, v);
        if (e.deathTime > 0 && death == null) die(e, now);
        if (death != null) events(e, death, (float) (now - death.start));
    }

    private static void events(LivingEntity e, Shot x, float t) {
        for (Clip.Event ev : x.clip.events) if (ev.time() > x.fired && ev.time() <= t) NkClipEvents.run(ev.id(), e, bone -> BoneSources.pos(e, bone == null ? "chest" : bone, 1F));
        x.fired = Math.max(x.fired, t);
    }

    private static void stepDust(LivingEntity e, float k) {
        if (e.isInvisible()) return;
        NkClipEvents.run("fx:core/step_dust@root", e, bone -> e.position());
    }

    private static void shot(List<Shot> to, String name, boolean mirror, float strength, double now) {
        Clip c = clip(name);
        if (c == null) return;
        for (Shot x : to) x.stop(now);
        to.add(new Shot(c, mirror, strength, now));
    }

    private void land(LivingEntity e, float v, float speed, double now) {
        if (speed > 0.1F) shot(lands, "chaku_hashiri", false, Mth.clamp(v * 1.5F, 0.4F, 1.1F), now);
        else if (v < 0.62F) shot(lands, "chaku_karui", false, Mth.clamp(v * 2.4F, 0.4F, 1F), now);
        else if (v < 0.95F || look == Look.SHINOBI && e instanceof Player) shot(lands, "chaku_naka", false, 1F, now);
        else shot(lands, "land_hard", false, 1F, now);
    }

    /** 当たった力から軽い被弾を選ぶ。@param f 前へ押される分 @param r 右へ押される分 */
    void hurt(LivingEntity e, float f, float r, float power, boolean fresh) {
        double now = NkClock.now();
        float k = Mth.clamp(0.35F + power * 0.75F, 0F, 1.1F);
        if (!fresh && !hurts.isEmpty()) {
            Shot x = hurts.getLast();
            x.strength = Math.max(x.strength, k);
            return;
        }
        if (!BodyState.grounded(e) || e.deathTime > 0) return;
        if (Math.abs(r) > Math.abs(f)) shot(hurts, "yarare_yoko", r > 0F, k, now);
        else shot(hurts, f < 0F ? "yarare_mae" : "yarare_ushiro", (e.getId() + e.tickCount / 3 & 1) == 0, k, now);
    }

    private void die(LivingEntity e, double now) {
        float yaw = e.yBodyRot * Mth.DEG_TO_RAD, sin = Mth.sin(yaw), cos = Mth.cos(yaw);
        float f = (float) (-sin * s.hitDirX() + cos * s.hitDirZ()), r = (float) (-cos * s.hitDirX() - sin * s.hitDirZ());
        boolean known = s.hitAge() < 12, odd = (e.getId() & 1) == 0;
        String name = !known ? odd ? "saigo_mae" : "saigo_yoko" : Math.abs(r) > Math.abs(f) ? "saigo_yoko" : f > 0F ? "saigo_mae" : s.hitPower() > 0.62F || odd ? "saigo_ushiro" : "saigo_mae";
        Clip c = clip(name);
        if (c != null) death = new Shot(c, name.equals("saigo_yoko") && r > 0F, 1F, now - 1);
    }

    // ------------------------------------------------------------ 並の敵の得物

    private void foe(LivingEntity e, float v) {
        windO = wind;
        swingO = swing;
        reachO = reach;
        drawO = draw;
        since++;
        ItemStack held = e.getMainHandItem();
        boolean shooter = held.getItem() instanceof ProjectileWeaponItem, angry = e instanceof Mob m && m.isAggressive(), alive = e.deathTime == 0 && s.hitAge() > 5;
        reach += ((look == Look.SHIKABANE && angry && held.isEmpty() ? 1F : 0F) - reach) * 0.18F;
        if (angry && e.tickCount % 3 == 0) near = !shooter && victim(e);
        if (!angry) near = false;
        boolean started = e.swinging && (!swinging || e.swingTime < lastSwing);
        swinging = e.swinging;
        lastSwing = e.swingTime;
        if (started && alive && !shooter) {
            if (arm == null || wind < 0.2F) arm = pick(held);
            swing = swingO = Math.max(5.6F, wind * 7.4F);
            since = 0;
            wind = 0F;
            swings++;
        } else if (swing >= 0F) {
            swing += swing < 8F ? 1.25F : 1F;
            Clip c = arm == null ? null : clip(arm);
            if (c == null || swing >= c.length + c.fadeOut) swing = -1F;
        }
        // 振りかぶり: 間合いに入り、前の一撃から間があけば、ゆっくり溜める
        if (swing < 0F || swing > 16F) {
            if (near && alive && since > 9) {
                if (wind <= 0F) {
                    arm = pick(held);
                    swing = swingO = -1F;
                }
                wind = Math.min(1F, wind + 0.1F);
            } else wind = Math.max(0F, wind - 0.12F);
        }
        // 弓: 引く手と、射た後の跳ね
        boolean bow = e.isUsingItem() && e.getUseItem().getItem() instanceof BowItem;
        draw = bow ? Math.min(1F, draw + 0.06F) : Math.max(0F, draw - 0.5F);
        boolean charged = CrossbowItem.isCharged(held);
        double now = NkClock.now();
        if (drew && !bow && e.getTicksUsingItem() == 0 || loaded && !charged && held.getItem() instanceof CrossbowItem) shot(hurts, "teki_iru", e.getMainArm() == HumanoidArm.LEFT, 1F, now);
        drew = bow && draw > 0.5F;
        loaded = charged;
    }

    private String pick(ItemStack held) {
        if (held.isEmpty()) return "teki_tsume";
        if (held.getItem() instanceof AxeItem) return "teki_ono";
        if (held.getItem() instanceof TridentItem) return "teki_tsuku";
        return (swings & 1) == 0 ? "teki_kiru" : "teki_kaesu";
    }

    /** 正面の間合いに獲物がいるか */
    private static boolean victim(LivingEntity e) {
        double r = 2.2 + e.getBbWidth() * 0.5;
        for (LivingEntity o : e.level().getEntitiesOfClass(LivingEntity.class, e.getBoundingBox().inflate(r, 1, r))) {
            if (o == e || !o.isAlive() || o.getType() == e.getType() || o.isSpectator()) continue;
            double dx = o.getX() - e.getX(), dz = o.getZ() - e.getZ(), a = e.yHeadRot * Mth.DEG_TO_RAD, d = Math.sqrt(dx * dx + dz * dz);
            if (d < r + o.getBbWidth() * 0.5 && (-Math.sin(a) * dx + Math.cos(a) * dz) > 0.75 * d) return true;
        }
        return false;
    }

    // ------------------------------------------------------------ 姿勢へ

    private static final Vector3f T = new Vector3f();
    private static final Quaternionf Q = new Quaternionf(), H = new Quaternionf();
    private static final Vector3f[] BASE = new Vector3f[Rig.COUNT], ANKLE = {new Vector3f(), new Vector3f()};
    private static final Quaternionf[] FOOT = {new Quaternionf(), new Quaternionf()};

    static {
        for (int i = 0; i < BASE.length; i++) BASE[i] = new Vector3f();
    }

    private static float lerp(float k, float a, float b) {
        return a + (b - a) * k;
    }

    /** 今のこまの強さ */
    public float moving(float partial) {
        return lerp(partial, moveO, move);
    }

    /** 宙の姿が占めている度合い。{@link BodyLayer} の手続きの宙はこの分だけ引く */
    public float airborne(float partial) {
        return smooth(lerp(partial, airO, air));
    }

    /** 着地の動きが体を使っている度合い */
    public float landing() {
        double now = NkClock.now();
        float k = 0F;
        for (Shot x : lands) if (x.clip.mask != Clip.Mask.ADD) k = Math.max(k, x.weight(now) * x.strength);
        return Math.min(1F, k);
    }

    /** 並の敵の振りが体を使っている度合い */
    public float striking(float partial) {
        return swingWeight(partial);
    }

    private float swingWeight(float partial) {
        float a = lerp(partial, swingO, swing), b = smooth(lerp(partial, windO, wind) * 1.5F);
        if (swing < 0F || swingO < 0F || arm == null) return swing >= 0F ? 1F : b;
        Clip c = clip(arm);
        return c == null ? 0F : Math.max(wind > 0F ? b : 0F, smooth((c.length + 1F - a) / 6F));
    }

    public static BodyMoves use(LivingEntity e, Look look, boolean rigged) {
        BodyMoves m = of(e);
        m.look = look;
        m.rigged = rigged;
        m.s.look();
        return m;
    }

    /** 土台: 歩き・走り・忍び足と、並の敵の立ち姿。@param k 全体の強さ @param arms 腕を使ってよい度合い */
    public void gait(LivingEntity e, Pose p, float partial, float k, float arms) {
        k *= lerp(partial, standO, stand);
        float mov = moving(partial), sn = lerp(partial, sneakO, sneak);
        keep(p);
        if (e.isCrouching() && e instanceof Player) for (Vector3f v : BASE) v.zero(); // しゃがみのずれは、こちらの姿で作り直す
        if (k <= 0.004F) return;
        double now = NkClock.now() + (e.getId() * 13 % 97);
        if (look == Look.HEI || look == Look.SHIKABANE) {
            Clip c = clip(look == Look.HEI ? "teki_tatsu" : "shikabane_tatsu");
            if (c != null) put(p, c, c.localTime((float) (now % c.length)), k, false, 1F, arms);
        }
        if (sn > 0.01F) {
            Clip c = clip("shinobi_machi");
            float before = p.pos[Rig.HIPS].y;
            if (c != null) put(p, c, c.localTime((float) (now % c.length)), k * sn * (1F - mov), false, 1F, arms);
            if (e instanceof Player) p.pos[Rig.HIPS].y = p.pos[Rig.HIPS].y + 2.1F * k * sn; // 描く側が2px下げている分
        }
        if (mov <= 0.004F) return;
        float total = 0F, ph = Mth.frac(lerp(partial, phaseO, phase));
        for (int i = 0; i < N; i++) {
            float a = lerp(partial, wO[i], w[i]);
            if (a < 0.01F) continue;
            Clip c = clip(GAIT[i]);
            if (c == null) continue;
            total += a;
            boolean flip = i == SIDE && s.right > 0F || i == CORPSE && (e.getId() & 1) == 0;
            put(p, c, (flip ? Mth.frac(ph + 0.5F) : ph) * c.length, k * mov * (a / total), flip, 1F, arms);
        }
        if (e.isCrouching() && e instanceof Player) p.pos[Rig.HIPS].y += 2.1F * k * mov * sn;
        // 斜めへは、腰から下を進む向きへ捻り、胸と顔は前へ残す
        float t = lerp(partial, turnO, turn) * mov * k;
        if (Math.abs(t) > 0.5F) {
            float rad = t * Mth.DEG_TO_RAD;
            p.rot[Rig.HIPS].premul(Q.rotationY(rad));
            p.rot[Rig.TORSO].premul(Q.rotationY(-rad * 0.45F));
            p.rot[Rig.CHEST].premul(Q.rotationY(-rad * 0.4F));
            p.rot[Rig.HEAD].premul(Q.rotationY(-rad * 0.15F));
        }
    }

    /** 宙と着地、走り出し・止まり・振り向き */
    public void over(LivingEntity e, Pose p, float partial, float k, float arms) {
        k *= lerp(partial, standO, stand);
        if (k <= 0.004F) return;
        double now = NkClock.now();
        float a = airborne(partial) * k, mov = moving(partial);
        if (a > 0.004F) {
            Clip c = clip(leap ? "sora_mae" : "sora_ue");
            if (c != null) put(p, c, lerp(partial, uO, u), a, leapLeft, 1F, arms * (look == Look.SHIKABANE ? 0.6F : 1F));
        }
        for (Shot x : lands) {
            float q = x.weight(now) * k * x.strength;
            if (x.clip.mask == Clip.Mask.ADD) add(p, x, now, q, arms);
            else put(p, x.clip, x.clip.localTime((float) (now - x.start)), Math.min(1F, q), x.mirror, 1F - mov, arms);
        }
        for (Shot x : adds) add(p, x, now, x.weight(now) * k * x.strength * (1F - a), arms);
    }

    /** 並の敵の腕: 屍の伸ばした手、振りかぶり・振り抜き、弓を引く手。@param armed 敵の持ち物の構えを上書きしてよいか */
    public void weapon(LivingEntity e, Pose p, float partial, float k) {
        boolean left = e.getMainArm() == HumanoidArm.LEFT;
        float mov = moving(partial), sw = swingWeight(partial) * k, rc = smooth(lerp(partial, reachO, reach)) * k * (1F - sw);
        if (rc > 0.01F) {
            Clip c = clip("shikabane_te");
            if (c != null) put(p, c, c.localTime((float) ((NkClock.now() + e.getId() * 7) % c.length)), rc, (e.getId() & 2) == 0, 0F, 1F);
        }
        if (sw > 0.004F && arm != null) {
            Clip c = clip(arm);
            if (c != null) {
                float wd = lerp(partial, windO, wind), t = swing >= 0F && !(wind > 0F && wd > 0.3F) ? lerp(partial, Math.max(0F, swingO), swing) : 7.4F * (1F - (1F - wd) * (1F - wd));
                boolean flip = left ^ (arm.equals("teki_tsume") && (swings & 1) == (swing >= 0F ? 1 : 0));
                put(p, c, Math.min(t, c.length), sw, flip, 1F - mov, 1F);
                // 歩きながらでも顔は獲物を見る
                H.set(p.rot[Rig.HIPS]).mul(p.rot[Rig.TORSO]).mul(p.rot[Rig.CHEST]).conjugate();
                p.rot[Rig.HEAD].slerp(H, 0.8F * sw);
            }
        }
        float d = smooth(lerp(partial, drawO, draw)) * k;
        if (d > 0.01F) { // 弦を引く手は、弓の先から頬まで戻る
            int a = left ? Rig.ARM_R : Rig.ARM_L;
            float sd = left ? -1F : 1F;
            p.rot[a].rotateY(sd * 34F * d * Mth.DEG_TO_RAD);
            p.rot[a].rotateX(-26F * d * Mth.DEG_TO_RAD);
            p.rot[a + 1].rotateX(92F * d * Mth.DEG_TO_RAD);
        }
    }

    /** 軽い被弾 */
    public void react(LivingEntity e, Pose p, float partial, float k) {
        double now = NkClock.now();
        for (Shot x : hurts) add(p, x, now, x.weight(now) * k * x.strength, 1F);
    }

    /** 軽い被弾のクリップが効いている間、ばねの折れを控えめにする */
    static float hurtSoft(BodyState s) {
        return s.moves.hurts.isEmpty() ? 1F : 0.62F;
    }

    /** 最期の姿。まだ選ばれていなければ false */
    public boolean dying(LivingEntity e, Pose p) {
        if (death == null) return false;
        double now = NkClock.now();
        keep(p);
        put(p, death.clip, Math.min(death.clip.length, (float) (now - death.start)), smooth((float) (now - death.start) / 2.5F), death.mirror, 1F, 1F);
        p.look.slerp(Q.identity(), Mth.clamp((float) (now - death.start) / 5F, 0F, 1F));
        p.ikWeight[0] = p.ikWeight[1] = 0F;
        p.solve();
        return true;
    }

    /** 自然に倒れる動きがあるか（バニラの横倒しを止めてよいか） */
    public static boolean collapses(LivingEntity e) {
        return BodyLayer.wanted(e) && !e.isPassenger() && !e.isSleeping() && clip("saigo_mae") != null;
    }

    /** 忍走りの姿が占めている度合い */
    public float dashing(float partial) {
        return lerp(partial, wO[NINJA], w[NINJA]) * moving(partial);
    }

    private void keep(Pose p) {
        for (int i = 0; i < Rig.COUNT; i++) {
            if (rigged) BASE[i].zero();
            else BASE[i].set(p.pos[i]);
        }
    }

    private static void euler(Vector3f v, Quaternionf out) {
        out.rotationZYX(v.z * Mth.DEG_TO_RAD, v.y * Mth.DEG_TO_RAD, v.x * Mth.DEG_TO_RAD);
    }

    private static void mirror(Quaternionf q) {
        q.set(q.x, -q.y, -q.z, q.w);
    }

    /** クリップの姿を k だけ混ぜる */
    private static void put(Pose p, Clip c, float t, float k, boolean mir, float lower, float arms) {
        if (k <= 0.002F) return;
        for (Map.Entry<String, Clip.Bone> en : c.bones.entrySet()) {
            int i = Rig.index(en.getKey());
            if (i < 0) continue;
            float w = k * (Rig.arm(i) ? arms : Rig.lowerBody(i) ? lower : c.mask == Clip.Mask.ARMS ? 0F : 1F);
            if (w <= 0.002F) continue;
            if (mir) i = Rig.mirror(i);
            Track rot = en.getValue().rot(), pos = en.getValue().pos();
            if (rot != null) {
                euler(rot.sample(t, T), Q);
                if (mir) mirror(Q);
                p.rot[i].slerp(Q, w);
            }
            if (pos != null) {
                pos.sample(t, T);
                if (mir) T.x = -T.x;
                p.pos[i].lerp(T.add(BASE[i]), w);
            } else p.pos[i].lerp(BASE[i], w);
        }
        // 動きの無い骨は元の形へ（前の動きの名残を消す）
        if (c.mask != Clip.Mask.ARMS) for (int i = Rig.HIPS; i <= Rig.CHEST; i++) if (!c.bones.containsKey(Rig.NAMES[i])) p.rot[i].slerp(Q.identity(), k * (i == Rig.HIPS ? lower : 1F));
    }

    /** 加算の動き。足は床に残し、foot_*_pos の分だけ踏み直す */
    private static void add(Pose p, Shot x, double now, float k, float arms) {
        if (k <= 0.004F) return;
        float t = x.clip.localTime((float) (now - x.start));
        p.solveLegs();
        for (int h = 0; h < 2; h++) {
            ANKLE[h].set(p.wpos[Rig.FOOT_R + h]);
            FOOT[h].set(p.wrot[Rig.FOOT_R + h]);
        }
        for (Map.Entry<String, Clip.Bone> en : x.clip.bones.entrySet()) {
            int i = Rig.index(en.getKey());
            if (i < 0) continue;
            float w = k * (Rig.arm(i) ? arms : 1F);
            if (x.mirror) i = Rig.mirror(i);
            Track rot = en.getValue().rot(), pos = en.getValue().pos();
            if (rot != null) {
                euler(rot.sample(t, T).mul(w), Q);
                if (x.mirror) mirror(Q);
                p.rot[i].mul(Q);
            }
            if (pos != null) {
                pos.sample(t, T).mul(w);
                if (x.mirror) T.x = -T.x;
                (i >= Rig.FOOT_R ? ANKLE[i - Rig.FOOT_R] : p.pos[i]).add(T);
            }
        }
        p.solveLegs();
        for (int h = 0; h < 2; h++) p.leg(h, ANKLE[h], FOOT[h], 40F);
    }
}
