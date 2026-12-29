package dev.kiso.ninkai.combat.melee;

import dev.kiso.ninkai.Ninkai;
import dev.kiso.ninkai.combat.WorldLeftovers;
import dev.kiso.ninkai.anim.NkAnim;
import dev.kiso.ninkai.combat.Allies;
import dev.kiso.ninkai.combat.CombatConfig;
import dev.kiso.ninkai.combat.CombatState;
import dev.kiso.ninkai.combat.Guard;
import dev.kiso.ninkai.combat.Hit;
import dev.kiso.ninkai.combat.HitStop;
import dev.kiso.ninkai.combat.Later;
import dev.kiso.ninkai.combat.clash.Kimete;
import dev.kiso.ninkai.combat.clash.Kiri;
import dev.kiso.ninkai.combat.clash.Midare;
import dev.kiso.ninkai.combat.clash.Tsuba;
import dev.kiso.ninkai.combat.NkDamage;
import dev.kiso.ninkai.combat.Targets;
import dev.kiso.ninkai.combat.effect.NkEffects;
import dev.kiso.ninkai.combat.terrain.Terrain;
import dev.kiso.ninkai.fx.Fx;
import dev.kiso.ninkai.jutsu.School;
import dev.kiso.ninkai.ninja.Aim;
import dev.kiso.ninkai.ninja.MoveState;
import dev.kiso.ninkai.ninja.NinjaData;
import dev.kiso.ninkai.ninja.NinjaLogic;
import dev.kiso.ninkai.ninja.NinjaStat;
import dev.kiso.ninkai.ninja.NinjaStatus;
import dev.kiso.ninkai.sound.NkSounds;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
import javax.annotation.Nullable;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * 体術と武器の連撃（サーバー側の状態機械）。プレイヤーもNPCも {@link #press} を呼ぶだけで、
 * 状況（地上/空中/走り込み/しゃがみ/長押し）と持ち物の型 {@link MeleeStyle} から次の1手が決まる。
 *
 * <pre>
 * 地上: 移動入力で枝の変わる連撃（最後は締め）   しゃがみ+攻撃: 打ち上げ → そのまま攻撃で追いかけて空中連撃
 * 走り込み: 飛び込みの一撃                     空中でしゃがみ+攻撃、または空中の最後: 叩き落とし
 * 長押し: 溜めて、離して打つ（型にある時だけ）
 * </pre>
 * 間は docs/MOTION.md 2-1。当たり → 止め → {@link MeleeStyle#FLOW} tick 後に、予約された次の手の溜めへそのまま流れる。
 */
public final class Melee {
    private static final Map<LivingEntity, Melee> ACTIVE = WorldLeftovers.track(new WeakHashMap<>());
    private static final Map<LivingEntity, Long> BARRED = new WeakHashMap<>();
    /** 打ち上げが当たってから、跳んで追いかけられる時間 */
    private static final int FOLLOW_WINDOW = 18;
    /** 連撃の間隔の計算に入れておく止めの長さ */
    private static final int STOP = 2;
    /** 当たる瞬間の間合い（体の中心どうし、ブロック） */
    private static final double SPACE = 1.75;
    private static final int CHARGE_MIN = 5, CHARGE_FULL = 26, CHARGE_LIMIT = 100;
    /** 気拳の1打が使うチャクラ */
    public static final float CHI_COST = 2F;

    private final LivingEntity who;
    @Nullable private MeleeMove move;
    @Nullable private MeleeSwing swing;
    private MeleeStyle set = MeleeStyles.GOU;
    /** 刀の構えと、その間・溜め。構えの無い型では型の物 */
    private Kamae kamae = Kamae.CHUUDAN;
    private MeleeStyle.Timing pace = MeleeStyle.Timing.FIST;
    @Nullable private MeleeMove tame;
    /** いま続けている地上の連撃 */
    @Nullable private List<MeleeMove> run;
    private MeleeDir letGo = MeleeDir.STAND;
    private int t;
    private int hitAt, chainAt, endAt, stepAt;
    private int step, airStep;
    /** 連撃が途切れるまでの残り */
    private int memory;
    private boolean buffered, bufferedSneak;
    private MeleeDir bufferedDir = MeleeDir.STAND;
    private boolean tired, chase;
    @Nullable private LivingEntity focus;
    @Nullable private LivingEntity launched;
    /** 走り抜けの速さ。滑っている間、毎tick保つ */
    @Nullable private Vec3 slide;
    private int followWindow;
    /** 長押し中か / 溜めに入ってからの tick（-1=溜めていない） */
    private boolean holding;
    private int charging = -1;
    /** 続けて当てた数（見得を切るかどうか） */
    private int blows;
    private double lastX, lastZ;

    private Melee(LivingEntity who) {
        this.who = who;
        lastX = who.getX();
        lastZ = who.getZ();
    }

    // ------------------------------------------------------------ 入力

    /** 攻撃ボタンを先に受け取る術（経絡断ちなど）。true を返すと、ふだんの連打は出ない */
    private static final java.util.List<java.util.function.Predicate<LivingEntity>> UKERU = new java.util.concurrent.CopyOnWriteArrayList<>();

    public static void uketoru(java.util.function.Predicate<LivingEntity> f) {
        UKERU.add(f);
    }

    /** {@link #press(LivingEntity, boolean, MeleeDir)}。向きを持たない相手（NPC）は、枝を気まぐれに選ぶ */
    public static void press(LivingEntity who, boolean sneak) {
        press(who, sneak, who instanceof Player ? MeleeDir.STAND : MeleeDir.of(who.getRandom().nextInt(3)));
    }

    /**
     * 攻撃ボタン。動作の途中なら1回分だけ予約する。
     * @param sneak しゃがみ（打ち上げ・叩き落とし）
     * @param dir   その時の移動入力
     */
    public static void press(LivingEntity who, boolean sneak, MeleeDir dir) {
        if (!(who.level() instanceof ServerLevel) || !who.isAlive() || who.isSpectator() || CombatState.incapacitated(who)) return;
        if (Tsuba.press(who) || barred(who) || Midare.attackLocked(who)) return;
        for (java.util.function.Predicate<LivingEntity> f : UKERU) if (f.test(who)) return;
        if (Kimete.begin(who)) return;
        Melee m = ACTIVE.computeIfAbsent(who, Melee::new);
        if (m.charging >= 0) return;
        if (m.move != null && m.t < m.chainAt) {
            // 予約は受付の少し前からだけ。連打で古い入力が残らないようにする
            if (m.chainAt - m.t <= 10) {
                m.buffered = true;
                m.bufferedSneak = sneak;
                m.bufferedDir = dir;
            }
            return;
        }
        m.begin(sneak, dir, m.move != null && m.t <= m.chainAt + 2);
    }

    /** 攻撃ボタンの長押し。型に溜め技があれば、いまの手が終わり次第溜めに入り、離すと打つ */
    public static void hold(LivingEntity who, boolean down) {
        if (!(who.level() instanceof ServerLevel) || !who.isAlive() || who.isSpectator() || down && barred(who)) return;
        Melee m = down ? ACTIVE.computeIfAbsent(who, Melee::new) : ACTIVE.get(who);
        if (m == null) return;
        m.holding = down && charged(who, MeleeStyles.of(who)) != null && !CombatState.incapacitated(who);
        if (m.holding) m.memory = Math.max(m.memory, 10);
    }

    /** 長押しを離した。dir=その時の移動入力（居合が立ち居合か抜けかを決める） */
    public static void letGo(LivingEntity who, MeleeDir dir) {
        Melee m = ACTIVE.get(who);
        if (m != null) m.letGo = dir;
        hold(who, false);
    }

    /** いまの構えの溜め技。無ければ型の物 */
    @Nullable
    static MeleeMove charged(LivingEntity who, MeleeStyle style) {
        MeleeStyle.Form f = style.form(Kamae.now(who, style));
        return f != null && f.charged() != null ? f.charged() : style.charged;
    }

    /** しばらく攻撃ボタンを受け付けない（土に潜っている間など）。続ける間は毎tick呼ぶ。振りかけの一手と溜めは打ち切る */
    public static void bar(LivingEntity who, int ticks) {
        BARRED.put(who, who.level().getGameTime() + ticks);
        if (ACTIVE.containsKey(who)) cancel(who);
    }

    private static boolean barred(LivingEntity who) {
        Long until = BARRED.get(who);
        return until != null && until > who.level().getGameTime();
    }

    /** 攻撃動作の最中か（移動・詠唱の可否判定用） */
    public static boolean busy(LivingEntity who) {
        Melee m = ACTIVE.get(who);
        return m != null && (m.charging >= 0 || m.move != null && m.t < m.chainAt);
    }

    /** いま何手目か（1始まり）。攻撃していなければ 0 */
    public static int step(LivingEntity who) {
        Melee m = ACTIVE.get(who);
        return m == null || m.swing == null ? 0 : m.swing.step + 1;
    }

    /** いま振っている1手。無ければ null */
    @Nullable
    public static MeleeSwing swing(LivingEntity who) {
        Melee m = ACTIVE.get(who);
        return m == null || m.move == null ? null : m.swing;
    }

    /** いま振っている一手が当たるまでの tick。振っていない・もう当てた後なら -1 */
    public static int hitIn(LivingEntity who) {
        Melee m = ACTIVE.get(who);
        return m == null || m.move == null || m.t > m.hitAt ? -1 : m.hitAt - m.t;
    }

    /** 攻撃ボタンを押したままか */
    public static boolean holding(LivingEntity who) {
        Melee m = ACTIVE.get(who);
        return m != null && m.holding;
    }

    /** 溜めに入ってからの tick。溜めていなければ -1 */
    public static int charging(LivingEntity who) {
        Melee m = ACTIVE.get(who);
        return m == null ? -1 : m.charging;
    }

    /** 溜めの途中でも、いますぐ溜め技を放つ（受け流しからの返しなど）。k=溜めの深さ 0..1 */
    public static void release(LivingEntity who, float k) {
        Melee m = ACTIVE.get(who);
        if (m == null || m.charging < 0) return;
        m.charging = -1;
        m.holding = false;
        NkAnim.stop(who, m.tame.anim + "_hold");
        m.start(m.tame, 0, MeleeDir.STAND, false, false, k);
    }

    /** 瞬身や術の発動で動作を打ち切る */
    public static void cancel(LivingEntity who) {
        Melee m = ACTIVE.remove(who);
        if (m == null) return;
        if (m.charging >= 0) NkAnim.stop(who, m.tame.anim + "_hold");
        if (m.move != null) NkAnim.stop(who, m.move.anim);
        m.finish(true);
    }

    public static void tick(ServerLevel level) {
        for (ServerPlayer p : level.players()) MeleeWatch.tick(p);
        if (ACTIVE.isEmpty()) return;
        List<Melee> run = null;
        for (var it = ACTIVE.values().iterator(); it.hasNext(); ) {
            Melee m = it.next();
            if (m.who.level() != level) {
                if (m.who.isRemoved()) it.remove();
                continue;
            }
            if (m.who.isRemoved() || !m.who.isAlive() || m.move == null && m.charging < 0 && !m.holding && --m.memory <= 0 && m.followWindow <= 0) {
                it.remove();
                if (m.blows >= 3 && m.who instanceof ServerPlayer p) MeleeWatch.rest(p, m.set);
                continue;
            }
            if (run == null) run = new ArrayList<>();
            run.add(m);
        }
        if (run != null) for (Melee m : run) {
            try {
                m.update();
            } catch (RuntimeException ex) { // 一人の動作の誤りで、世界ごと止めない
                Ninkai.LOG.error("体術の動作を打ち切りました: {}", m.who, ex);
                ACTIVE.remove(m.who, m);
            }
        }
    }

    // ------------------------------------------------------------ 状態機械

    private void begin(boolean sneak, MeleeDir dir, boolean flowing) {
        Guard.lower(who);
        MeleeStyle now = MeleeStyles.of(who);
        if (now != set) {
            step = airStep = 0;
            flowing = false;
        }
        set = now;
        Kamae k = Kamae.now(who, set);
        MeleeStyle.Form form = set.form(k);
        if (k != kamae && !(step > 0 && kamae == Kamae.IAI && CombatState.kamae(who) == Kamae.CHUUDAN)) step = 0;
        kamae = step == 0 ? k : kamae;
        pace = form != null && form.timing() != null ? form.timing() : set.timing;
        boolean airborne = !who.onGround() && !who.isInWater() && Double.isNaN(Targets.groundY(who.level(), who.getX(), who.getY(), who.getZ(), 0, 1));
        boolean chase = followWindow > 0 && launched != null && launched.isAlive() && launched.distanceToSqr(who) < 100;
        MoveState ms = NinjaStatus.of(who).move;

        MeleeMove next;
        int n;
        if ((airborne || chase) && (!set.air.isEmpty() || set.slam != null)) {
            boolean down = set.slam != null && (sneak && !chase || airStep >= set.air.size());
            n = down ? set.air.size() : airStep % set.air.size();
            next = down ? set.slam : set.air.get(n);
            airStep = down ? 0 : airStep + 1;
            step = 0;
        } else if (sneak && set.launcher != null) {
            next = set.launcher;
            n = step = airStep = 0;
        } else if (form != null && form.riposte() != null && CombatState.of(who).riposteUntil >= who.level().getGameTime()) {
            // 受けた直後: 構えごとの返し
            CombatState.of(who).riposteUntil = 0;
            next = form.riposte();
            n = step = airStep = 0;
            flowing = false;
        } else if (step == 0 && form == null && set.opener != null && MeleeWatch.sheathed(who, set) && !who.isSprinting() && !ms.runs()) {
            next = set.opener;
            n = 0;
            step = 1;
            airStep = 0;
        } else if (step == 0 && set.sprint != null && (who.isSprinting() || ms.runs() || ms == MoveState.WATER_RUN)) {
            next = set.sprint;
            n = 0;
            step = 1;
            airStep = 0;
        } else {
            if (step == 0) run = form == null || form.chain() == null || k == Kamae.IAI && !MeleeWatch.sheathed(who, set) ? null : form.chain();
            List<MeleeMove> chain = run != null ? run : set.chain(dir);
            n = step >= chain.size() ? 0 : step;
            next = chain.get(n);
            step = next.finisher ? 0 : n + 1;
            airStep = 0;
        }
        start(next, n, dir, chase, flowing, 0F);
    }

    private void start(MeleeMove next, int n, MeleeDir dir, boolean chase, boolean flowing, float charge) {
        finish(false);
        ServerLevel level = (ServerLevel) who.level();
        move = next;
        swing = new MeleeSwing(level, who, set, next, n, dir);
        swing.charge = charge;
        this.chase = chase;
        t = 0;
        buffered = false;
        followWindow = 0;
        slide = null;
        MeleeWatch.drawn(who, set);
        tired = !NinjaLogic.spendStamina(who, next.stamina);

        // 武器の攻撃速度を反映する（剣1.6が基準）。疲れていると遅い
        double rate = !set.armed || !(who instanceof Player) ? 1 : Mth.clamp(who.getAttributeValue(Attributes.ATTACK_SPEED) / 1.6, 0.8, 1.3);
        if (who instanceof Player && pace.first() >= 8) rate = Mth.clamp(who.getAttributeValue(Attributes.ATTACK_SPEED), 0.85, 1.3);
        if (tired) rate *= 0.8;
        double want = (next.hit > 0 ? next.hit : wind(next, flowing)) / rate;
        float natural = AnimTiming.hit(next.anim, (float) want);
        float speed = (float) Mth.clamp(natural / want, 0.6, 2.0);
        hitAt = Math.max(1, Math.round(natural / speed));
        int late = next.again.length == 0 ? 0 : next.again[next.again.length - 1];
        chainAt = hitAt + late + (next.chain > 0 ? next.chain - next.hit : next.finisher ? MeleeStyle.RELEASE : MeleeStyle.FLOW + STOP);
        endAt = hitAt + late + (next.end > 0 ? next.end - next.hit : next.finisher ? pace.zanshin() : MeleeStyle.RELEASE + 4);
        boolean planted = who.onGround() && !chase && next.kind != MeleeMove.Kind.SPRINT;
        // 踏み込みは、体が前へ出る瞬間に合わせる
        stepAt = planted ? Math.max(0, hitAt - 4) : 0;
        swing.hitAt = hitAt;
        NkAnim.play(who, next.anim, speed);

        focus = chase ? launched : pick(next);
        swing.focus = focus;
        swing.aim = aim();
        if (stepAt == 0) lunge(next, chase);
        else if (focus != null) face(new Vec3(focus.getX() - who.getX(), 0, focus.getZ() - who.getZ()).normalize());
        boolean heavy = next.style == Hit.Style.HEAVY || next.finisher;
        String whoosh = next.whoosh != null ? next.whoosh : set.whoosh != null && next.kind != MeleeMove.Kind.LAUNCH && next.kind != MeleeMove.Kind.SLAM ? set.whoosh
            : heavy ? "taijutsu.whoosh_heavy" : "taijutsu.whoosh_light";
        Later.run(level, Math.max(0, hitAt - 2), () -> {
            if (move == next && !CombatState.incapacitated(who)) NkSounds.play(who.level(), who.getEyePosition(), whoosh, 0.7F, 1F, 0.08F);
        });
        if (!set.armed) {
            swing.school = MeleeWatch.school(who);
            swing.chi = MeleeWatch.chi(who);
        }
        // 刃や拳の軌跡: params = [当たるtick, 型の番号, 手の番号(1始まり), 種別(MeleeMove.Kind), 型の中の手, 気を纏うか, 溜めの深さ, 再生の速さ]
        Fx fx = Fx.on(who, "core/melee_swing").dir(aim()).params(hitAt, set.net, n + 1, next.kind.ordinal(), set.indexOf(next), swing.chi ? 1 : 0, charge, speed).range(64);
        if (swing.chi) fx.color(MeleeWatch.color(swing.school));
        fx.send();
        set.hooks.onStart(swing);
    }

    /** 動き出しから当たりまで */
    private int wind(MeleeMove m, boolean flowing) {
        MeleeStyle.Timing k = pace;
        return switch (m.kind) {
            case NORMAL -> flowing ? Math.max(2, (m.finisher ? k.finish() : k.interval()) - MeleeStyle.FLOW - STOP) : k.first() + (m.finisher ? 2 : 0);
            case AIR -> flowing ? Math.max(3, k.interval() - MeleeStyle.FLOW - STOP - 1) : Math.min(4, k.first());
            case SLAM, LAUNCH -> Math.min(6, k.first() + 1);
            case SPRINT, CHARGED -> Math.min(6, k.first());
        };
    }

    private void finish(boolean cut) {
        if (swing != null) set.hooks.onEnd(swing, cut);
        swing = null;
        move = null;
    }

    /** 主目標: 固定中の相手 → 直前まで殴っていた相手 → 照準に近い相手 */
    @Nullable
    private LivingEntity pick(MeleeMove m) {
        double range = Math.max(m.track, m.reach);
        LivingEntity seen = Targets.inView(who, range, 60);
        if (focus != null && focus != seen && Allies.canHarm(who, focus) && Aim.lockedTarget(who) < 0) {
            double d = Math.sqrt(focus.getBoundingBox().distanceToSqr(who.getEyePosition()));
            // 群れの中で標的がころころ変わらないよう、まだ正面にいるなら優先する
            if (d <= range * 0.75 && Targets.angleTo(who.getEyePosition(), aim(), focus.getBoundingBox()) < 45) return focus;
        }
        return seen;
    }

    private Vec3 aim() {
        return Aim.direction(who, 24);
    }

    private void lunge(MeleeMove m, boolean chase) {
        if (m.through > 0 && who.onGround()) {
            pass(m);
            return;
        }
        Vec3 look = aim();
        Vec3 flat = new Vec3(look.x, 0, look.z);
        flat = flat.lengthSqr() < 1.0E-4 ? Vec3.directionFromRotation(0, who.getYRot()) : flat.normalize();
        Vec3 v = who.getDeltaMovement();
        if (focus != null) {
            AABB bb = focus.getBoundingBox();
            Vec3 to = new Vec3(Mth.clamp(who.getX(), bb.minX, bb.maxX) - who.getX(), 0, Mth.clamp(who.getZ(), bb.minZ, bb.maxZ) - who.getZ());
            // 体の中心どうしで SPACE は空ける（近すぎると一人称で相手の胸しか見えない）
            double gap = to.length() - Math.max(SPACE - focus.getBbWidth() * 0.5, who.getBbWidth() * 0.5 + 0.65);
            Vec3 d = to.lengthSqr() < 0.01 ? flat : to.normalize();
            face(d);
            if (who.onGround() && !chase) {
                // 地面の摩擦で毎tick 0.546 倍に落ちるので、進む総量はおよそ 2.2 倍になる
                double k = tired ? 0 : Mth.clamp(gap / 2.2, -0.3, m.kind == MeleeMove.Kind.SPRINT ? 1.6 : 1.15);
                HitStop.set(who, d.scale(k).add(0, v.y, 0));
            } else {
                double ticks = Math.max(2, hitAt);
                double up = Mth.clamp((bb.minY + bb.getYsize() * 0.08 - who.getY()) / ticks + 0.08 * ticks * 0.45, -0.7, 1.1);
                HitStop.set(who, d.scale(Mth.clamp(gap / (ticks * 0.9), -0.28, 1.2)).add(0, m.kind == MeleeMove.Kind.SLAM && !chase ? Math.max(up, 0.18) : up, 0));
                who.fallDistance = 0;
            }
        } else if (who.onGround()) {
            HitStop.set(who, flat.scale(tired ? 0 : m.step).add(0, v.y, 0));
        } else {
            HitStop.set(who, v.multiply(0.6, 0, 0.6).add(flat.scale(m.step)).add(0, Math.max(v.y * 0.4, 0.12), 0));
        }
    }

    /** 相手の横をすり抜ける。右から左へ抜く刃が届くよう、相手を右に見て通る */
    private void pass(MeleeMove m) {
        Vec3 look = aim(), flat = new Vec3(look.x, 0, look.z);
        flat = flat.lengthSqr() < 1.0E-4 ? Vec3.directionFromRotation(0, who.getYRot()) : flat.normalize();
        double ticks = hitAt + 3, far = 0.62 * ticks;
        Vec3 go = flat;
        if (focus != null) {
            Vec3 to = new Vec3(focus.getX() - who.getX(), 0, focus.getZ() - who.getZ());
            Vec3 d = to.lengthSqr() < 0.01 ? flat : to.normalize(), side = new Vec3(d.z, 0, -d.x);
            Vec3 goal = to.add(side.scale(0.55 + (focus.getBbWidth() + who.getBbWidth()) * 0.5)).add(d.scale(m.through));
            far = goal.length();
            go = goal.normalize();
            face(d);
        }
        // 摩擦の分、書いた速さより少し短く進む
        slide = go.scale(tired ? 0.3 : Mth.clamp(far / ticks * 1.08, 0.3, m.track >= 10 ? 1.55 : 1.15));
        HitStop.set(who, slide.add(0, who.getDeltaMovement().y, 0));
    }

    private void face(Vec3 d) {
        if (who instanceof Mob) {
            float yaw = (float) (Mth.atan2(-d.x, d.z) * Mth.RAD_TO_DEG);
            who.setYRot(yaw);
            who.setYHeadRot(yaw);
            who.setYBodyRot(yaw);
        }
    }

    private void update() {
        if (followWindow > 0) followWindow--;
        double dx = who.getX() - lastX, dz = who.getZ() - lastZ;
        lastX = who.getX();
        lastZ = who.getZ();
        if (CombatState.incapacitated(who)) {
            if (charging >= 0) NkAnim.stop(who, tame.anim + "_hold");
            charging = -1;
            holding = false;
            finish(true);
            memory = 0;
            step = airStep = 0;
            return;
        }
        if (charging >= 0) {
            charge();
            return;
        }
        if (holding && (move == null || t >= chainAt) && who.onGround() && !Kimete.running(who) && !Midare.attackLocked(who)) {
            beginCharge();
            return;
        }
        if (move == null) return;
        // 自分がヒットストップ中は時計も止まる
        CombatState s = CombatState.get(who);
        if (s != null && s.hitstopUntil > who.level().getGameTime()) return;
        t++;
        if (t == stepAt) lunge(move, chase);
        if (slide != null) {
            if (t <= hitAt + 3 && !who.horizontalCollision) HitStop.set(who, new Vec3(slide.x, Math.min(0, who.getDeltaMovement().y), slide.z));
            else slide = null;
        }
        if (t == hitAt) strike();
        if (move == null) return;
        for (int after : move.again) {
            if (t != hitAt + after) continue;
            NkSounds.play(who.level(), who.getEyePosition(), set.whoosh != null ? set.whoosh : "taijutsu.whoosh_light", 0.6F, 1.12F, 0.06F);
            strike();
            if (move == null) return;
        }
        if (t >= chainAt && buffered) begin(bufferedSneak, bufferedDir, true);
        else if (t >= endAt || who instanceof Player && t > hitAt + MeleeStyle.RELEASE && who.onGround() && dx * dx + dz * dz > 0.0064) {
            // 残心は歩き出せば解ける
            if (t < endAt) NkAnim.stop(who, move.anim);
            finish(false);
            memory = 12;
        }
    }

    // ------------------------------------------------------------ 溜め

    private void beginCharge() {
        MeleeStyle now = MeleeStyles.of(who);
        tame = charged(who, now);
        if (tame == null) {
            holding = false;
            return;
        }
        finish(false);
        set = now;
        kamae = Kamae.now(who, set);
        MeleeStyle.Form form = set.form(kamae);
        pace = form != null && form.timing() != null ? form.timing() : set.timing;
        step = airStep = 0;
        charging = 0;
        letGo = MeleeDir.STAND;
        NkAnim.play(who, tame.anim + "_hold");
        if (kamae == Kamae.IAI) {
            Iai.breathe(who);
            return;
        }
        Fx.on(who, "core/melee_charge").dir(aim()).params(set.net, CHARGE_FULL, MeleeWatch.chi(who) && !set.armed ? 1 : 0).color(MeleeWatch.color(MeleeWatch.school(who))).range(48).send();
    }

    private void charge() {
        set.hooks.onCharge(who, charging);
        if (charging < 0) return; // 受け流しなど、型が自分で次へ移った
        if (++charging < CHARGE_MIN || holding && charging < CHARGE_LIMIT) return;
        float k = Mth.clamp((charging - CHARGE_MIN) / (float) (CHARGE_FULL - CHARGE_MIN), 0F, 1F);
        int held = charging;
        charging = -1;
        holding = false;
        NkAnim.stop(who, tame.anim + "_hold");
        if (kamae == Kamae.IAI) {
            boolean clear = Iai.clear(held);
            start(Iai.pick(who, set, tame, letGo), 0, MeleeDir.STAND, false, false, clear ? 1F : Math.min(k, 0.8F));
            Iai.release(swing, clear);
            return;
        }
        start(tame, 0, MeleeDir.STAND, false, false, k);
    }

    // ------------------------------------------------------------ 当たり

    private float base() {
        double atk = who.getAttribute(Attributes.ATTACK_DAMAGE) == null ? 3 : who.getAttributeValue(Attributes.ATTACK_DAMAGE);
        double b = who instanceof Player && (!set.armed || move.kind == MeleeMove.Kind.LAUNCH) ? 2.2 + Math.min(atk, 6) : atk;
        if (who instanceof Player p) {
            NinjaData d = NinjaData.of(p);
            b *= 1 + d.stats[NinjaStat.TAI.ordinal()] * 0.02 + (d.level - 1) * 0.006;
        }
        if (swing.chi) b *= 1.12;
        return (float) (b * move.power * (1 + swing.charge * 1.2F) * CombatConfig.taijutsu() * (tired ? 0.6 : 1));
    }

    private void strike() {
        ServerLevel level = (ServerLevel) who.level();
        MeleeMove m = move;
        MeleeSwing sw = swing;
        MeleeHooks hooks = set.hooks;
        Vec3 look = aim();
        Vec3 dir = focus != null && focus.isAlive() ? Targets.center(focus).subtract(who.getEyePosition()).normalize() : look;
        sw.aim = dir;
        if (sw.chi && !(sw.chi = who instanceof Player ? NinjaLogic.spendChakra(who, CHI_COST) : true)) MeleeWatch.dirty(who);
        hooks.onStrike(sw);
        if (move != m) return; // 型が自分で次へ移った
        Vec3 origin = who.position().add(0, who.getBbHeight() * 0.7, 0);
        List<LivingEntity> near = Targets.cone(who, origin, dir, m.reach + who.getBbWidth() * 0.3, m.arc);
        LivingEntity main = near.contains(focus) ? focus : near.isEmpty() ? null : near.get(0);
        // 相手の一撃も同じ瞬間に届く: 斬り結ぶ
        if (main != null && Kiri.meet(who, main)) return;
        ItemStack weapon = who.getMainHandItem();
        boolean armed = set.armed && m.kind != MeleeMove.Kind.LAUNCH;
        List<LivingEntity> struck = new ArrayList<>();
        boolean blade = set.family == MeleeStyles.SWORD;
        int stop = blade ? m.finisher ? sw.data == Iai.CLEAR ? 8 : 6 : m.kind == MeleeMove.Kind.SPRINT || m.kind == MeleeMove.Kind.LAUNCH ? 4 : kamae == Kamae.JOUDAN ? 3 : 2 : m.finisher ? 4 : m.style == Hit.Style.HEAVY ? 3 : 2;
        for (LivingEntity target : near) {
            if (target != main && m.crowd <= 0) continue;
            if (who instanceof Player p && !net.neoforged.neoforge.common.CommonHooks.onPlayerAttackTarget(p, target)) continue;
            float amount = base() * (target == main ? 1 : m.crowd);
            Hit h = Hit.by(who).damage(amount).from(who.position()).dir(new Vec3(dir.x, 0, dir.z)).style(m.style).hitstop(stop);
            if (armed) {
                DamageSource plain = who instanceof Player p ? who.damageSources().playerAttack(p) : who.damageSources().mobAttack(who);
                h.type(NkDamage.WEAPON).weapon(weapon).color(0xF4F7FF)
                    .damage(EnchantmentHelper.modifyDamage(level, weapon, target, plain, amount));
            } else {
                h.school(School.TAIJUTSU);
            }
            h.knockback(m.knockback * (1 + sw.charge * 0.5)).launch(m.launch)
                .sound(armed && set.sound != null ? set.sound : m.style == Hit.Style.HEAVY || m.finisher ? "taijutsu.hit_heavy" : "taijutsu.hit_light");
            if (!m.finisher && m.kind != MeleeMove.Kind.SPRINT) h.hitstun(pace.interval() + 4);
            if (m.style == Hit.Style.HEAVY || m.finisher) h.guardBreak(1.6F);
            if (blade && kamae == Kamae.JOUDAN) h.guardBreak(m.finisher ? 2.6F : 1.9F);
            if (m.kind == MeleeMove.Kind.SLAM) h.push(new Vec3(0, -1.5, 0)).hitstop(5);
            if (m.again.length > 0) h.hitstop(1);
            h.flare(flare(m, sw));
            if (m.kind == MeleeMove.Kind.SPRINT && target == main) h.stagger(12);
            // 気拳の時は、当たりの絵を拳の側でまとめて描く
            if (sw.chi) h.plain();
            hooks.prepare(sw, target, h);
            Hit.Result r = h.apply(target);
            if (move != m || swing != sw) return; // 強く弾かれて、この一手そのものが打ち切られた
            if (!r.landed()) continue;
            struck.add(target);
            if (armed) {
                DamageSource plain = who instanceof Player p ? who.damageSources().playerAttack(p) : who.damageSources().mobAttack(who);
                EnchantmentHelper.doPostAttackEffects(level, target, plain);
                if (who instanceof Player p && weapon.hurtEnemy(target, p)) weapon.postHurtEnemy(target, p);
            }
            if (target == main) confirm(level, m, target);
            hooks.onHit(sw, target, r);
        }
        sw.landed = !struck.isEmpty();
        if (sw.landed) {
            blows++;
            HitStop.apply(level, m.again.length > 0 ? 1 : stop, who);
            if (who instanceof Player p) p.causeFoodExhaustion(0.08F);
            if (!m.finisher && m.chain == 0) chainAt = hitAt + MeleeStyle.FLOW + (m.again.length == 0 ? 0 : m.again[m.again.length - 1]);
        }
        if (m.kind == MeleeMove.Kind.SLAM && !sw.landed) crash(level, who, 1.6);
        if (sw.chi) {
            // 気拳: params = [型の中の手, 当たったか, 締めか, 溜めの深さ]
            Vec3 at = main != null && struck.contains(main) ? Hit.contact(main, who.position()) : origin.add(dir.scale(Math.min(1.5, m.reach * 0.45)));
            Fx.on(who, "melee/kiken").pos(at).dir(dir).color(MeleeWatch.color(sw.school)).params(set.indexOf(m), sw.landed ? 1 : 0, m.finisher ? 1 : 0, sw.charge).range(72).send();
            NkSounds.play(level, at, "taijutsu.chi_blow", sw.landed ? 0.95F : 0.55F, m.finisher ? 0.86F : 1F, 0.08F);
        }
        if (m.quake > 0) quake(level, m, sw, dir, struck);
        if (move != m || swing != sw) return;
        hooks.afterStrike(sw, struck);
    }

    private void confirm(ServerLevel level, MeleeMove m, LivingEntity target) {
        focus = target;
        switch (m.kind) {
            case LAUNCH -> {
                launched = target;
                followWindow = FOLLOW_WINDOW;
                memory = FOLLOW_WINDOW;
            }
            case AIR -> {
                // 当てるたびに自分も少し浮いて、相手と一緒に空中に残る
                // 上へ抜けてしまわないよう、相手の高さに合わせて浮き方を加減する
                double lift = Mth.clamp(0.34 + (target.getY() - who.getY()) * 0.22, 0.10, 0.44);
                HitStop.set(who, new Vec3(who.getDeltaMovement().x * 0.3, lift, who.getDeltaMovement().z * 0.3));
                who.fallDistance = 0;
                launched = target;
                followWindow = FOLLOW_WINDOW;
            }
            case SLAM -> {
                HitStop.set(who, new Vec3(0, 0.25, 0));
                who.fallDistance = 0;
                Later.repeat(level, 6, i -> {
                    if (target.isRemoved() || i > 30) return false;
                    if (!target.onGround() && !target.isInWater()) return true;
                    crash(level, target, 2.4);
                    return false;
                });
            }
            default -> { }
        }
    }

    /** 当たりの星。いちばん大きいのは締めだけ。途中の手では、体と得物の形を隠さない */
    private static double flare(MeleeMove m, MeleeSwing sw) {
        if (m.again.length > 0) return 0.55;
        if (m.finisher || m.kind == MeleeMove.Kind.SLAM || m.kind == MeleeMove.Kind.CHARGED) return 1.1 + 0.2 * sw.charge;
        return m.kind == MeleeMove.Kind.LAUNCH || m.kind == MeleeMove.Kind.SPRINT ? 0.72 : Math.min(0.62, 0.52 + 0.05 * sw.step);
    }

    /** 締めの叩きつけ: 拳の落ちた所から地が割れ、まわりの者を浮かせる（地形は壊さない） */
    private void quake(ServerLevel level, MeleeMove m, MeleeSwing sw, Vec3 dir, List<LivingEntity> struck) {
        Vec3 flat = new Vec3(dir.x, 0, dir.z);
        flat = flat.lengthSqr() < 1.0E-4 ? Vec3.directionFromRotation(0, who.getYRot()) : flat.normalize();
        boolean slam = m.kind != MeleeMove.Kind.CHARGED;
        Vec3 p = who.position().add(flat.scale(slam ? 1.05 : 0.4));
        double y = Targets.groundY(level, p.x, who.getY() + 0.6, p.z, 1, 2);
        if (Double.isNaN(y)) return;
        p = new Vec3(p.x, y, p.z);
        double r = m.quake * (1 + sw.charge * 0.5);
        float shock = base() * 0.35F;
        // params = [気を纏うか, 締めの叩きつけか]。scale=割れの長さ
        Fx.on(who, "melee/jiware").pos(p).dir(flat).scale((float) r).color(sw.chi ? MeleeWatch.color(sw.school) : set.dust).params(sw.chi ? 1 : 0, slam ? 1 : 0).range(80).send();
        NkSounds.play(level, p, "taijutsu.ground_slam", slam ? 1F : 0.6F, slam ? 1F : 1.15F, 0.05F);
        for (LivingEntity t : Targets.sphere(who, level, p, r)) {
            if (struck.contains(t) || !t.onGround()) continue;
            Hit.by(who).school(School.TAIJUTSU).damage(shock).from(p).knockback(0.45).launch(0.34).silent().apply(t);
            if (move != m || swing != sw) return;
        }
    }

    /** 叩き落とした所に小さな衝撃波を起こす */
    private void crash(ServerLevel level, LivingEntity at, double radius) {
        Vec3 p = at.position();
        if (at == who) {
            // 空振りの叩き落としは、自分が着地した時に
            HitStop.set(who, new Vec3(who.getDeltaMovement().x * 0.5, -1.3, who.getDeltaMovement().z * 0.5));
            Later.repeat(level, 1, i -> {
                who.fallDistance = 0;
                if (!who.isAlive() || i > 40) return false;
                if (!who.onGround()) return true;
                impact(level, who, radius);
                return false;
            });
            return;
        }
        impact(level, at, radius);
        if (at.isAlive()) NkEffects.apply(at, NkEffects.STAGGER, 24, who);
        at.fallDistance = 0;
        Terrain.by(level, who).noRim().debris(14, 0.35F).lasting(400).crater(p, 1.6, 1.0);
    }

    private void impact(ServerLevel level, LivingEntity center, double radius) {
        Vec3 p = center.position();
        Fx.at(level, "core/slam", p).dir(new Vec3(0, 1, 0)).scale((float) radius).color(set == null ? -1 : set.dust).send();
        NkSounds.play(level, p, "taijutsu.hit_heavy", 1F, 0.8F);
        for (LivingEntity t : Targets.sphere(who, level, p, radius + 0.8)) {
            if (t != center) Hit.by(who).school(School.TAIJUTSU).damage(2F).from(p).knockback(0.6).launch(0.3).silent().apply(t);
        }
    }
}
