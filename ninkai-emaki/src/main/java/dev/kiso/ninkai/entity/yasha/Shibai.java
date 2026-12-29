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
    /** 身のこなし（{@link #kuse()} を返した夜叉だけ） */
    public final Migaru migaru;

    protected Shibai(Yasha self) {
        this.self = self;
        this.random = self.getRandom();
        this.migaru = new Migaru(this);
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

    /** 決め手を受けたが、まだ段の途中 */
    public void finished(LivingEntity by) {}

    /** 相手がしゃがみを二度重ねて煽った */
    public void taunted(ServerPlayer by) {}

    /** 相手が目の前で傷を癒した */
    public void healed(ServerPlayer by, float amount) {}

    /** 自分の刃が、その者に届いた（受けられた・弾かれた場合も） */
    public void answered(ServerPlayer p, Hit hit, Hit.Result result) {}

    /** 相手が術を放った */
    public void cast(ServerPlayer by, dev.kiso.ninkai.jutsu.Jutsu jutsu) {}

    /** 相手を倒した */
    public void felled(ServerPlayer who) {}

    /** 稽古・撮影用の合図（/ninkai yasha cue）。何番が何かは台本ごと */
    public void cue(int n) {}

    // ---- 身のこなし（{@link Migaru}）

    /** 性分。返せば、見切り・弾き・宙返り・背後取り・空中戦が付く。段ごとに変えてよい。null なら使わない */
    @javax.annotation.Nullable
    protected Migaru.Kuse kuse() {
        return null;
    }

    /** 応えた後の返しの一手を始める（{@link #act(int)}）。6 tick 以上の前触れを付け、弾けるようにする。始めなければ false */
    protected boolean kaeshi(ServerPlayer foe, Migaru.How how) {
        return false;
    }

    /** 遠くへ逃げた相手への一手（弾・線・跳び込み）を始める。false なら瞬歩で詰める */
    protected boolean ranged(ServerPlayer foe) {
        return false;
    }

    /** 撮影・稽古用。60〜71=身のこなし 100〜111 をただ行う、80〜91=応えとして行い返しへ続く。{@link #cue} の頭で呼ぶ */
    protected final boolean migaruCue(int n) {
        int m = n >= 60 && n < 72 ? n + 40 : n >= 80 && n < 92 ? n + 20 : 0;
        return m > 0 && self.getTarget() instanceof ServerPlayer p && migaru.cue(m, p, n >= 80);
    }

    /** 今の芸のこの時は、打ち込んでよい隙か。応えも守りもせず、傷がそのまま通る */
    public boolean open() {
        return false;
    }

    /** その者には今、誰の刃も届かないか（「無」と書かれた場の中など） */
    public boolean hides(ServerPlayer p) {
        return false;
    }

    /** 身のこなしが割り込んでよい時か（芸の合間だけ呼ばれる） */
    protected boolean free() {
        return true;
    }

    /** 自分から跳んだり回り込んだりしてよいか */
    protected boolean restless() {
        return true;
    }

    /** 素の時に、地からどれだけ浮いているか（凧に乗る玉緒）。身のこなしの着く高さに足される */
    protected double hover() {
        return 0;
    }

    /** 場の中心から、どこまで跳んでよいか */
    protected double arena() {
        return 24;
    }

    /**
     * A級・S級の技の名乗り。加わっている者の画面に、夜叉の目元と大題字が出て、{@code client.yasha.YashaOugi} に登録したカットが流れる。
     * 始めてから ticks の間は誰も傷つかない（カットが目を奪っている間）。危ない瞬間は、必ずその後に置く。
     * @param key 技の名の鍵。{@code yasha.ninkai.<夜叉>.waza.<key>} が題字、{@code .yomi} が読み
     */
    protected void ougi(String key, dev.kiso.ninkai.jutsu.JutsuRank rank, int ticks) {
        self.kurai().shield(ticks);
        for (ServerPlayer p : self.kurai().near(64)) YashaNet.ougi(p, self, key, rank, ticks);
    }

    /** 技の余韻のカット。同じ鍵に .ato を付けて登録したカットが流れ、ticks の間は誰も傷つかない */
    protected void ato(String key, dev.kiso.ninkai.jutsu.JutsuRank rank, int ticks) {
        ougi(key + ".ato", rank, ticks);
    }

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
