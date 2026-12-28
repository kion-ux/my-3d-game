package dev.kiso.ninkai.entity.yasha;

import dev.kiso.ninkai.combat.Guard;
import dev.kiso.ninkai.combat.Hit;
import dev.kiso.ninkai.combat.clash.Pattern;
import dev.kiso.ninkai.fx.Fx;
import dev.kiso.ninkai.jutsu.JutsuRank;
import dev.kiso.ninkai.sound.NkSounds;
import java.util.List;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;

/**
 * 台本の下地。三人目からの夜叉が使う。
 * 大技の順番と間、足場、刃の知らせ、斬りつけ、跳びを持つ。台本は、段ごとの順 {@link #jun} と、始め方 {@link #perform} を書けば回る。
 * 技を別の組（傀儡の一座など）に分けて書けるように、{@link Shibai} の道具はここで外へ開けてある。
 */
public abstract class Enmoku extends Shibai {
    /** 次の大技までの間。撮影の時は {@link #HOLD} を入れて止める */
    protected int rest = 110;
    protected static final int HOLD = 100000;
    protected int order;
    /** 合図でだけ動く（撮影・稽古） */
    protected boolean still;
    protected Vec3 center = Vec3.ZERO;

    protected Enmoku(Yasha self) {
        super(self);
    }

    // ------------------------------------------------------------ 台本が書くもの

    /** 段ごとの大技の順。同じ答えが二つ続かないように。段の初めは S級 */
    protected abstract int[] jun(int phase);

    /** 大技 waza を始める */
    protected abstract void perform(int waza, ServerPlayer foe);

    // ------------------------------------------------------------ 間

    /** 打ち合いの刃が、いま相手へ向かっているか */
    protected boolean busy() {
        return brain().awake() && brain().hitIn() >= 0;
    }

    /** 休みを数える。時が来て、手が空いていれば次の大技を始めて true */
    protected boolean next(ServerPlayer foe) {
        if (rest > 0) rest--;
        if (rest > 0 || busy()) return false;
        int[] l = jun(Mth.clamp(self.phase(), 1, 3));
        perform(l[order++ % l.length], foe);
        return true;
    }

    /** 芸を終えて素に戻る。本気の時は、息をつく間が短い */
    public void after(int wait) {
        act(0);
        if (rest < HOLD / 2) rest = self.serious() ? wait * 2 / 3 : wait;
    }

    /** 返しや遠間の手を終える。大技までの間は縮めない */
    public void back(int wait) {
        int was = rest;
        after(wait);
        if (rest < HOLD / 2) rest = Math.max(was, rest);
    }

    /** 撮影・稽古用: その段の n 番目の型だけを打つ */
    protected void only(ServerPlayer foe, int n) {
        List<Pattern> l = rank(self.phase()).patterns();
        act(0);
        brain().tick(foe);
        brain().begin(l.get(Mth.clamp(n, 0, l.size() - 1)), 0);
    }

    // ------------------------------------------------------------ 足場

    /** p の真下の、空の見える地面 */
    public Vec3 ground(Vec3 p) {
        return new Vec3(p.x, level().getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, Mth.floor(p.x), Mth.floor(p.z)), p.z);
    }

    /** 同じ。屋根や木の上へは乗らない */
    public Vec3 floor(Vec3 p) {
        Vec3 g = ground(p);
        return Math.abs(g.y - self.getY()) < 5 ? g : new Vec3(p.x, self.getY(), p.z);
    }

    /** そこに立てるか。立てなければ null */
    @Nullable
    public Vec3 stand(Vec3 want) {
        Vec3 g = ground(want);
        if (Math.abs(g.y - want.y) > 3.5 || g.subtract(self.home()).horizontalDistance() > arena()) return null;
        for (int i = 0; i < 2; i++) {
            BlockPos b = BlockPos.containing(g.add(0, i + 0.05, 0));
            if (!level().getBlockState(b).getCollisionShape(level(), b).isEmpty()) return null;
        }
        return g;
    }

    /** 相手のまわり r の輪の上の、立てる所。いちばん自分に近い向きから順に探す */
    @Nullable
    public Vec3 around(Vec3 at, double r) {
        Vec3 d = self.position().subtract(at).multiply(1, 0, 1);
        d = d.lengthSqr() < 0.01 ? new Vec3(1, 0, 0) : d.normalize();
        for (int i = 0; i < 9; i++) {
            Vec3 p = stand(at.add(d.yRot((i + 1) / 2 * 0.66F * (i % 2 == 0 ? 1 : -1)).scale(r)));
            if (p != null) return p;
        }
        return null;
    }

    public Vec3 way(Entity foe) {
        return way(self.position(), foe.position());
    }

    public Vec3 way(Vec3 from, Vec3 to) {
        Vec3 w = to.subtract(from).multiply(1, 0, 1);
        return w.lengthSqr() < 0.01 ? Vec3.directionFromRotation(0, self.getYRot()) : w.normalize();
    }

    /** 向いている方と、そちらとの揃い具合。1=真正面 */
    public double front(Vec3 to) {
        return Vec3.directionFromRotation(0, self.getYRot()).dot(to.multiply(1, 0, 1).normalize());
    }

    /** 向いている方へ、ひと足 */
    public void stride(double step) {
        Vec3 f = Vec3.directionFromRotation(0, self.getYRot()), p = ground(self.position().add(f.scale(step)));
        if (Math.abs(p.y - self.getY()) < 1.2) self.setPos(p.x, p.y, p.z);
    }

    /** a から b へ運ぶ。u=0..1 high=弧の高さ */
    public void slide(Vec3 a, Vec3 b, float u, double high) {
        u = Mth.clamp(u, 0, 1);
        Vec3 p = a.lerp(b, u).add(0, high * 4 * u * (1 - u), 0);
        self.setPos(p.x, p.y, p.z);
        self.setDeltaMovement(Vec3.ZERO);
        self.fallDistance = 0;
    }

    /** 登場: 奥から歩いてくる。walk tick かけて、一tick に pace 進み、center に着く */
    protected void walkIn(int t, int walk, double pace) {
        if (t < walk) {
            Vec3 p = center.subtract(Vec3.directionFromRotation(0, self.getYRot()).scale((walk - t) * pace)), g = ground(p);
            self.setPos(p.x, Math.abs(g.y - p.y) < 2.5 ? g.y : p.y, p.z);
        } else if (t == walk) self.setPos(center);
    }

    // ------------------------------------------------------------ 刃

    /** 刃の来る筋の知らせ。打ち合いの一打と同じ物が出る。heavy=1 重い */
    public void warn(Entity by, Entity foe, int ticks, int heavy) {
        Fx.on(by, "clash/swing").dir(way(by.position(), foe.position())).params(ticks, random.nextInt(4), 0, heavy, matter().ordinal()).target(foe).range(56).send();
    }

    /**
     * by の手の届く所にいる者すべてを打つ。
     * @param front 向きの広さ（{@link #front} と同じ数。-1 なら全方位）
     * @return 誰かに弾かれたか
     */
    public boolean cut(Entity by, double power, double reach, double front, double launch, Hit.Style style) {
        boolean[] broke = {false};
        Vec3 look = Vec3.directionFromRotation(0, by.getYRot());
        for (ServerPlayer p : foes()) {
            Vec3 to = p.position().subtract(by.position());
            if (to.horizontalDistance() > reach || Math.abs(to.y) > 2.6 || to.horizontalDistance() > 0.4 && look.dot(to.multiply(1, 0, 1).normalize()) < front) continue;
            Hit h = hit(power).from(by.position()).style(style).knockback(0.3).launch(launch);
            if (by != self) h.via(by);
            h.then((w, r) -> broke[0] |= r.guard() == Guard.Result.PARRIED).apply(p);
        }
        return broke[0];
    }

    /** その人の目の前。どちらを向いていても弾ける技（床・天井からの物）の「来た所」に使う */
    public static Vec3 mae(LivingEntity p) {
        return p.position().add(Vec3.directionFromRotation(0, p.getYRot()));
    }

    /** 足元が地面からどれだけ浮いているか */
    public double uki(LivingEntity p) {
        return p.onGround() ? 0 : Math.max(0, p.getY() - floor(p.position()).y);
    }

    /** 体が入るなら、地を滑ってずれる（後ろへも横へも。向きは変えない） */
    public boolean drift(Vec3 v) {
        Vec3 p = ground(self.position().add(v));
        if (Math.abs(p.y - self.getY()) > 1.2 || p.subtract(self.home()).horizontalDistance() > arena() || !level().noCollision(self, self.getBoundingBox().move(p.subtract(self.position())))) return false;
        self.setPos(p.x, p.y, p.z);
        return true;
    }

    public Fx fx(String id) {
        return Fx.on(self, id).range(72);
    }

    public void soundAt(Vec3 at, String id, float volume, float pitch) {
        NkSounds.play(level(), at, id, volume, pitch);
    }

    /** 大技の名乗り。say.鍵 があれば一言を添える */
    public void waza(String key, JutsuRank rank, int ticks) {
        ougi(key, rank, ticks);
        say("say." + key, 400);
    }

    // ------------------------------------------------------------ 外へ開ける

    public final Yasha body() {
        return self;
    }

    public final int time() {
        return age;
    }

    @Override
    public ServerLevel level() {
        return super.level();
    }

    @Override
    public void act(int move, float arg) {
        super.act(move, arg);
    }

    @Override
    public void act(int move) {
        super.act(move);
    }

    @Override
    public void clip(String name) {
        super.clip(name);
    }

    @Override
    public void clip(String name, float speed) {
        super.clip(name, speed);
    }

    @Override
    public void face(Vec3 at, float turn) {
        super.face(at, turn);
    }

    @Override
    public void sound(String id, float volume, float pitch) {
        super.sound(id, volume, pitch);
    }

    @Override
    public Hit hit(double power) {
        return super.hit(power);
    }

    @Override
    public boolean say(String key, int every) {
        return super.say(key, every);
    }

    @Override
    public void ougi(String key, JutsuRank rank, int ticks) {
        super.ougi(key, rank, ticks);
    }

    @Override
    public void ato(String key, JutsuRank rank, int ticks) {
        super.ato(key, rank, ticks);
    }

    @Override
    public boolean chance(double p) {
        return super.chance(p);
    }

    @Override
    public int between(int a, int b) {
        return super.between(a, b);
    }

    @Override
    public List<ServerPlayer> foes() {
        return super.foes();
    }

    @Override
    public void leaveExchange() {
        super.leaveExchange();
    }

}
