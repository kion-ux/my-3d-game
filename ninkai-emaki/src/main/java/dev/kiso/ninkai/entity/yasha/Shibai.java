package dev.kiso.ninkai.entity.yasha;

import dev.kiso.ninkai.anim.NkAnim;
import dev.kiso.ninkai.combat.CombatState;
import dev.kiso.ninkai.combat.Hit;
import dev.kiso.ninkai.combat.clash.Beat;
import dev.kiso.ninkai.combat.clash.Clash;
import dev.kiso.ninkai.combat.clash.ExchangeBrain;
import dev.kiso.ninkai.combat.clash.Midare;
import dev.kiso.ninkai.combat.clash.Quarter;
import dev.kiso.ninkai.combat.clash.Rank;
import dev.kiso.ninkai.sound.NkSounds;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

/**
 * 夜叉ひとりの戦い。{@link Yasha} が一戦ごとに一つ持つ（サーバーだけ）。
 * <p>戦いの間は毎tick {@link #tick} が呼ばれる。打ち合いは {@link #exchange} に任せ、独りの大技は「芸」（{@link #act(int)}）として番号で始める。
 * 芸の番号と始まった時刻は配られるので、見せる側（client.yasha.Butai）は同じ番号を見て舞台を動かす。
 */
public abstract class Shibai {
    public final Yasha self;
    protected final RandomSource random;
    /** 今の芸に入ってからの tick */
    protected int age;
    private final Map<String, Long> quiet = new HashMap<>();
    private long spoke = -1000;

    protected Shibai(Yasha self) {
        this.self = self;
        this.random = self.getRandom();
    }

    // ------------------------------------------------------------ 台本が書くもの

    /** 打ち合いの型と腕前。段ごとに変えてよい */
    public abstract Rank rank(int phase);

    /** 戦いの1tick。foe は今の相手 */
    public abstract void tick(ServerPlayer foe);

    /** 姿が見える少し前。歩き出す場所へ立っておく */
    public void setting() {}

    /** 到着の間の1tick。t=始まってから */
    public void arriving(int t) {}

    /** 礼の間の1tick */
    public void bowing(int t) {}

    /** 戦いが始まった。first=向こうから斬りかかられた */
    public void begin(boolean struck) {}

    /** 段 to への見せ場の1tick。t=0 から */
    public void shifting(int to, int t) {}

    /** 段が始まった */
    public void phase(int n) {}

    /** 別れの1tick。t=0 から */
    public void farewell(int t) {}

    /** 勝って（または置いていかれて）立ち去る1tick */
    public void leaving(int t) {}

    /** 体力が尽きた。true なら負けを認める。false を返すと戦いは続くので、自分で {@link Yasha#concede} を呼ぶ */
    public boolean yields(LivingEntity by) {
        return true;
    }

    /** 受けた傷を直す。amount は一撃の上限を掛ける前 */
    public float hurt(DamageSource source, float amount) {
        return amount;
    }

    /** 傷を負った後 */
    public void wounded(float dealt) {}

    /** 相手がしゃがみを二度重ねて煽った */
    public void taunted(ServerPlayer by) {}

    /** 相手が目の前で傷を癒した */
    public void healed(ServerPlayer by, float amount) {}

    /** 相手が術を放った */
    public void cast(ServerPlayer by, dev.kiso.ninkai.jutsu.Jutsu jutsu) {}

    /** 相手を倒した */
    public void felled(ServerPlayer who) {}

    /** 稽古・撮影用の合図（/ninkai yasha cue）。何番が何かは台本ごと */
    public void cue(int n) {}

    // ---- 打ち合いの体

    public boolean act(Clash.Act act, Quarter q) {
        return false;
    }

    public boolean swing(Beat b, int hitIn) {
        return false;
    }

    public boolean ready() {
        return self.move() == 0;
    }

    public double reach() {
        return 3.1;
    }

    public Clash.Matter matter() {
        return Clash.Matter.STEEL;
    }

    public Beat adjust(Beat b) {
        return b;
    }

    // ------------------------------------------------------------ 台本が使うもの

    protected ServerLevel level() {
        return (ServerLevel) self.level();
    }

    public ExchangeBrain brain() {
        return ExchangeBrain.of(self, rank(self.phase()));
    }

    /** 近くで打ち合う。届く所にいれば true */
    protected boolean exchange(ServerPlayer foe, double range) {
        double d = self.distanceTo(foe);
        if (d > range || !self.hasLineOfSight(foe)) {
            leaveExchange();
            return false;
        }
        brain().tick(foe);
        return true;
    }

    protected void leaveExchange() {
        ExchangeBrain b = ExchangeBrain.get(self);
        if (b != null && b.awake()) b.leave();
    }

    /** 芸を始める。0 で素に戻る。arg は見せる側へ渡す数 */
    protected void act(int move, float arg) {
        self.setMove(move, arg);
        age = 0;
        if (move != 0) leaveExchange();
    }

    protected void act(int move) {
        act(move, 0);
    }

    /** 崩れているか、動きを封じられている */
    protected boolean stunned() {
        return Midare.broken(self) || CombatState.incapacitated(self);
    }

    protected void clip(String name) {
        clip(name, 1);
    }

    protected void clip(String name, float speed) {
        NkAnim.play(self, name, speed);
    }

    /** そちらを向く。turn=1tick に回る角度 */
    protected void face(Vec3 at, float turn) {
        self.turnTo(at, turn);
    }

    protected void sound(String id, float volume, float pitch) {
        NkSounds.play(self, id, volume, pitch);
    }

    /** 攻めの傷。威力 power=1 で {@link Yakusha#attack} */
    protected Hit hit(double power) {
        return Hit.by(self).damage(self.power(power)).from(self.position());
    }

    /** 一言。前の一言から間がなければ言わない。同じ言葉は every tick に一度 */
    protected boolean say(String key, int every) {
        long now = level().getGameTime();
        if (now - spoke < 50 || now < quiet.getOrDefault(key, -1L)) return false;
        speak(key);
        quiet.put(key, now + every);
        return true;
    }

    /** 間を置かずに言う（見せ場の台詞） */
    public void speak(String key) {
        spoke = level().getGameTime();
        self.say(key);
    }

    protected boolean chance(double p) {
        return random.nextDouble() < p;
    }

    protected int between(int a, int b) {
        return Mth.nextInt(random, a, b);
    }

    /** この戦いに加わっている人たち */
    protected List<ServerPlayer> foes() {
        return self.kurai().present();
    }
}
