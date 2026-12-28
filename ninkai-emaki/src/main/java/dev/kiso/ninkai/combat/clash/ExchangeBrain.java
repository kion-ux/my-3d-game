package dev.kiso.ninkai.combat.clash;

import dev.kiso.ninkai.combat.WorldLeftovers;
import dev.kiso.ninkai.anim.NkAnim;
import dev.kiso.ninkai.combat.Allies;
import dev.kiso.ninkai.combat.CombatConfig;
import dev.kiso.ninkai.combat.CombatState;
import dev.kiso.ninkai.combat.Guard;
import dev.kiso.ninkai.combat.Hit;
import dev.kiso.ninkai.combat.HitStop;
import dev.kiso.ninkai.combat.NkDamage;
import dev.kiso.ninkai.combat.effect.NkEffects;
import dev.kiso.ninkai.combat.melee.AnimTiming;
import dev.kiso.ninkai.combat.melee.MeleeStyles;
import dev.kiso.ninkai.fx.Fx;
import dev.kiso.ninkai.jutsu.School;
import dev.kiso.ninkai.ninja.MoveState;
import dev.kiso.ninkai.ninja.NinjaStatus;
import dev.kiso.ninkai.sound.NkSounds;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
import javax.annotation.Nullable;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

/**
 * 相手と間合いを取り、間（ま）のある攻めを打ち、攻められれば弾く「弾き合いの頭」。どの生き物にも付けられる（サーバー側）。
 *
 * <pre>{@code
 * ExchangeBrain brain = ExchangeBrain.of(this, Rank.CHUUNIN);
 * // 間合いに入っている間、毎tick
 * brain.tick(target);
 * // 離れた・術を使う・逃げる時
 * brain.leave();
 * }</pre>
 * モブの AI に足すだけなら {@link ExchangeGoal}。人型以外の体は {@link Body} を実装して、姿勢を自分で作る。
 */
public final class ExchangeBrain {
    /** 自前の体で応える相手。人型のクリップを使うなら何も実装しなくてよい */
    public interface Body {
        /** 弾く・弾かれる・崩れる姿。true を返したらクリップは流さない */
        default boolean act(Clash.Act act, Quarter q) { return false; }

        /** 一打を振り始める。hitIn tick 後に当たる */
        default boolean swing(Beat b, int hitIn) { return false; }

        /** 弾き・受けの直前に呼ばれる。false なら弾かない */
        default boolean ready() { return true; }

        /** 何でできた得物か。null なら持ち物で決まる */
        @Nullable
        default Clash.Matter matter() { return null; }

        /** 打ち合いで前へ出たり下がったりするか */
        default boolean walks() { return true; }

        default double reach() { return 3.1; }

        /** 打つ前に、来る側などを自分の体に合わせて直す */
        default Beat adjust(Beat b) { return b; }

        /** 稽古の相手。命は取らない */
        default boolean spares() { return false; }

        /** 決め手を入れられた */
        default void finished(LivingEntity by) {}
    }

    public enum Phase {
        /** 息を計る。攻められれば弾く */
        WATCH,
        /** 続けて打つ */
        ATTACK,
        /** 強く弾かれて、体が開いている */
        OPEN
    }

    public enum Answer { NONE, BLOCK, DEFLECT, STRONG }

    private static final Map<LivingEntity, ExchangeBrain> ALL = WorldLeftovers.track(new WeakHashMap<>());

    private final LivingEntity self;
    private Rank rank;
    private Phase phase = Phase.WATCH;
    private int wait = 16, idle;
    @Nullable private Pattern pattern;
    /** 今の一打 */
    @Nullable private Beat now;
    private int beat, lead, untilHit;
    private boolean swinging;
    /** 弾いた回数と、強い弾きを返す回数 */
    private int deflects, strongAt;
    /** 続けて打たれるほど、次は弾こうとする */
    private int pressure;
    /** 立て直せずに続けて食らった数 */
    private int taken;
    private long tickAt = -100;
    @Nullable private LivingEntity target;
    @Nullable private Pattern previous;

    private ExchangeBrain(LivingEntity self, Rank rank) {
        this.self = self;
        this.rank = rank;
        strongAt = next();
    }

    public static ExchangeBrain of(LivingEntity self, Rank rank) {
        ExchangeBrain b = ALL.computeIfAbsent(self, k -> new ExchangeBrain(k, rank));
        b.rank = rank;
        return b;
    }

    @Nullable
    public static ExchangeBrain get(LivingEntity e) {
        return ALL.get(e);
    }

    static void forget(LivingEntity e) {
        ALL.remove(e);
    }

    public Phase phase() {
        return phase;
    }

    public Rank rank() {
        return rank;
    }

    /** いま打ち合っている相手 */
    @Nullable
    public LivingEntity target() {
        return target;
    }

    /** いま振っている一打が当たるまでの tick。振っていなければ -1 */
    public int hitIn() {
        return awake() && phase == Phase.ATTACK && swinging ? untilHit : -1;
    }

    /** この数tickの間に {@link #tick} されているか */
    public boolean awake() {
        return self.level().getGameTime() - tickAt < 4;
    }

    private RandomSource random() {
        return self.getRandom();
    }

    private int next() {
        return Mth.nextInt(random(), rank.strongMin(), rank.strongMax());
    }

    // ------------------------------------------------------------ 毎tick

    public void tick(LivingEntity foe) {
        if (!(self.level() instanceof ServerLevel level)) return;
        long time = level.getGameTime();
        if (!awake()) {
            reset(12);
            Midare.engage(self, true);
        }
        tickAt = time;
        target = foe;
        if (Midare.broken(self) || CombatState.incapacitated(self)) {
            if (phase == Phase.ATTACK) reset(8);
            return;
        }
        face(foe);
        switch (phase) {
            case WATCH -> {
                if (--wait <= 0) begin(pick(), 0);
            }
            case OPEN -> {
                if (--wait <= 0) reset(rank.restMin() / 2);
            }
            case ATTACK -> attack(level, foe);
        }
    }

    /** 間合いを離れた。構えを解く */
    public void leave() {
        tickAt = -100;
        target = null;
        reset(12);
        Midare.engage(self, false);
    }

    /** 少なくとも ticks の間は攻めに出ない（仲間が打っている間・囲んでいる間）。弾きはする */
    public void hold(int ticks) {
        if (phase == Phase.WATCH) wait = Math.max(wait, ticks);
    }

    private void reset(int rest) {
        phase = Phase.WATCH;
        wait = rest;
        pattern = null;
        swinging = false;
    }

    private void rest() {
        reset((int) (Mth.nextInt(random(), rank.restMin(), rank.restMax()) * (0.7F + 0.3F * rank.pace())));
    }

    private Pattern pick() {
        List<Pattern> all = rank.patterns();
        Pattern p = all.get(random().nextInt(all.size()));
        if (p == previous && all.size() > 1) p = all.get((all.indexOf(p) + 1 + random().nextInt(all.size() - 1)) % all.size());
        return previous = p;
    }

    /** 息を計らず、いますぐ攻めに出る。打っている最中や、体が開いている時は何もしない */
    public void rush(int quicker) {
        if (phase == Phase.WATCH && !Midare.broken(self) && !CombatState.incapacitated(self)) begin(pick(), quicker);
    }

    /** 決まった型で攻め始める（稽古・見せ場用） */
    public void begin(Pattern p, int quicker) {
        phase = Phase.ATTACK;
        pattern = p;
        beat = 0;
        pressure = 0;
        load(quicker);
    }

    private void load(int quicker) {
        Beat b = pattern.beats().get(beat);
        // 体の都合（拍に合わせる、腕の高さなど）は、間を数える前に聞く
        if (self instanceof Body body) b = body.adjust(b);
        now = b;
        int gap = Math.max(3, Math.round(b.gap() * rank.pace())) - quicker;
        float natural = AnimTiming.hit(b.anim(), 4F);
        // 続く打ちは、前の当たりから 1tick 置いて振り始める。最初と溜めは、動きを引き延ばして見せる
        lead = Mth.clamp(beat == 0 ? gap : gap - 1, 2, Math.max(3, Math.round(natural * 1.6F)));
        untilHit = Math.max(2, gap);
        swinging = false;
    }

    private void attack(ServerLevel level, LivingEntity foe) {
        Beat b = now;
        if (!swinging && untilHit <= lead) {
            swinging = true;
            swing(level, b, foe);
        }
        if (--untilHit > 0) return;
        strike(level, b, foe);
        // 弾かれた・斬り結んだ時は、もう次の動きへ移っている
        if (phase != Phase.ATTACK || pattern == null || now != b || untilHit > 0) return;
        if (++beat >= pattern.beats().size()) rest();
        else load(0);
    }

    private void swing(ServerLevel level, Beat b, LivingEntity foe) {
        float natural = AnimTiming.hit(b.anim(), 4F);
        if (!(self instanceof Body body && body.swing(b, untilHit))) NkAnim.play(self, b.anim(), Mth.clamp(natural / untilHit, 0.45F, 2.2F));
        boolean heavy = b.power() >= 0.75F;
        Vec3 dir = Vec3Util.flat(foe.position().subtract(self.position()), self.getLookAngle());
        Fx.on(self, "clash/swing").dir(dir).params(untilHit, b.at().ordinal(), b.kind().ordinal(), heavy ? 1 : 0, Clash.matter(self).ordinal()).target(foe).range(56).send();
        if (!b.kind().blockable()) {
            Midare.warn(self, b.kind(), untilHit);
            Fx.on(self, "clash/warn").dir(dir).params(untilHit, b.kind().ordinal()).range(48).send();
            NkSounds.play(self, "hajiki.taiko", 1F, 1F);
        }
        boolean blade = Clash.matter(self) == Clash.Matter.STEEL;
        dev.kiso.ninkai.combat.Later.run(level, Math.max(0, untilHit - 2), () -> {
            if (swinging && !CombatState.incapacitated(self)) NkSounds.play(level, self.getEyePosition(), Clash.matter(self) == Clash.Matter.WOOD ? "hajiki.ki_uko" : blade ? "taijutsu.whoosh_blade" : heavy ? "taijutsu.whoosh_heavy" : "taijutsu.whoosh_light",
                0.75F, heavy ? 0.85F : 1F, 0.08F);
        });
        // 踏み込み: 届く所まで詰める
        double gap = Math.sqrt(foe.distanceToSqr(self)) - 1.9;
        if (gap > 0.1) Clash.nudge(self, dir.scale(Math.min(0.5, gap / 2.2)));
    }

    private void strike(ServerLevel level, Beat b, LivingEntity foe) {
        swinging = false;
        double reach = self instanceof Body body ? body.reach() : 3.1;
        double d = Math.sqrt(foe.getBoundingBox().distanceToSqr(self.getEyePosition().subtract(0, 0.4, 0)));
        Vec3 dir = Vec3Util.flat(foe.position().subtract(self.position()), self.getLookAngle());
        if (d > reach || !Allies.canHarm(self, foe) || !self.hasLineOfSight(foe)) {
            if (b.kind() == Beat.Kind.GRAB && d < reach + 4) Clash.evaded(level, self, foe, b.kind());
            return;
        }
        if (b.kind() == Beat.Kind.SWEEP && foe.getY() > self.getY() + 0.35 || b.kind() == Beat.Kind.GRAB && NinjaStatus.of(foe).move == MoveState.DASH) {
            Clash.evaded(level, self, foe, b.kind());
            return;
        }
        if (b.kind() == Beat.Kind.NORMAL && Kiri.meet(self, foe)) return;
        double atk = self.getAttribute(Attributes.ATTACK_DAMAGE) == null ? 4 : self.getAttributeValue(Attributes.ATTACK_DAMAGE);
        // 木の得物は斬らずに打つ
        boolean armed = MeleeStyles.of(self).armed && !(self instanceof Body w && w.matter() == Clash.Matter.WOOD), heavy = b.power() >= 0.75F;
        float amount = (float) atk * b.power();
        if (self instanceof Body body && body.spares()) amount = Math.min(amount, Math.max(0F, foe.getHealth() - 1.5F));
        Hit h = Hit.by(self).damage(amount).from(self.position()).dir(dir).style(armed ? Hit.Style.SLASH : heavy ? Hit.Style.HEAVY : Hit.Style.LIGHT)
            .knockback(heavy ? 0.55 : 0.16).sound(armed ? "taijutsu.hit_blade" : heavy ? "taijutsu.hit_heavy" : "taijutsu.hit_light").guardBreak(heavy ? 1.4F : 1F);
        if (armed) h.type(NkDamage.WEAPON).weapon(self.getMainHandItem()).color(0xF4F7FF);
        else h.school(School.TAIJUTSU);
        if (!heavy) h.hitstun(4);
        switch (b.kind()) {
            case THRUST -> h.guardBreak(-1F); // 受けは貫く。弾きだけが通じる
            case SWEEP -> h.unblockable().stagger(14).launch(0.22);
            case GRAB -> h.unblockable().effect(NkEffects.BOUND, 14).stagger(18);
            default -> { }
        }
        Clash.striking = b;
        try {
            h.apply(foe);
        } finally {
            Clash.striking = null;
        }
    }

    private void face(LivingEntity foe) {
        double dx = foe.getX() - self.getX(), dz = foe.getZ() - self.getZ();
        if (dx * dx + dz * dz < 0.01 || self instanceof Body b && !b.walks()) return;
        float yaw = Mth.approachDegrees(self.getYRot(), (float) (Mth.atan2(-dx, dz) * Mth.RAD_TO_DEG), 24F);
        self.setYRot(yaw);
        self.yBodyRot = yaw;
        self.setYHeadRot(yaw);
    }

    // ------------------------------------------------------------ 攻められた時

    /** 攻めにどう応えるか。{@link Guard} が当たる直前に尋ねる */
    public Answer answer(DamageSource source, @Nullable LivingEntity foe, boolean projectile) {
        if (awake() && taken >= rank.endure() && CombatConfig.foesDeflect() && !projectile && !Midare.broken(self) && !CombatState.disabled(self)) {
            // 打たれっぱなしにはならない: のけぞりから立て直して割り込む
            taken = 0;
            CombatState.recover(self);
            reset(rank.restMin() / 2);
            pressure = 3;
            deflects++;
            return Answer.DEFLECT;
        }
        if (!awake() || phase == Phase.OPEN || !CombatConfig.foesDeflect() || Midare.broken(self) || CombatState.incapacitated(self)) return Answer.NONE;
        // 自分が打っている最中は、相打ちになる（溜めの間だけは弾ける）
        if (phase == Phase.ATTACK && (swinging && untilHit < 5 || beat > 0)) return Answer.NONE;
        if (self instanceof Body b && !b.ready()) return Answer.NONE;
        float chance = Math.min(0.97F, rank.deflect() + pressure * 0.16F);
        if (random().nextFloat() < chance) {
            pressure = Math.max(0, pressure - 1);
            taken = 0;
            if (projectile) return Answer.DEFLECT;
            if (++deflects < strongAt) return Answer.DEFLECT;
            deflects = 0;
            strongAt = next();
            return Answer.STRONG;
        }
        return random().nextFloat() < rank.block() ? Answer.BLOCK : Answer.NONE;
    }

    /** 強く弾き返した。すぐに攻めへ転じる */
    void turned() {
        pressure = 0;
        begin(pick(), 0);
        untilHit = Math.max(untilHit, 12);
    }

    /** いまの一打が、受けられるふつうの攻めか */
    boolean plain() {
        return now != null && now.kind() == Beat.Kind.NORMAL;
    }

    /** 斬り結んだ。rest tick 後に、また打ってくる */
    void crossed(int rest) {
        begin(pick(), 0);
        untilHit = Math.max(untilHit, rest);
        taken = 0;
    }

    /** 受けられない攻めを見事に返された。ticks の間、体が開く */
    void opened(int ticks) {
        parried(true);
        wait = ticks;
    }

    /** こちらの一打が弾かれた */
    void parried(boolean strong) {
        if (!strong) return;
        phase = Phase.OPEN;
        pattern = null;
        swinging = false;
        wait = 24;
        pressure = 0;
    }

    /** 今の一打が、この攻めの締めか（弾けば強い弾きになる） */
    boolean closing() {
        return phase == Phase.ATTACK && pattern != null && pattern.beats().size() > 1 && beat == pattern.beats().size() - 1;
    }

    /** まともに食らった */
    void struck() {
        pressure = Math.min(5, pressure + 1);
        taken++;
        if (phase == Phase.WATCH) wait = Math.max(4, wait - 3);
    }

    void broken() {
        reset(20);
        deflects = pressure = taken = 0;
    }
}
