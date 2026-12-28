package dev.kiso.ninkai.entity.yasha.shino;

import dev.kiso.ninkai.combat.Guard;
import dev.kiso.ninkai.combat.Hit;
import dev.kiso.ninkai.combat.clash.Beat;
import dev.kiso.ninkai.combat.clash.Clash;
import dev.kiso.ninkai.combat.clash.Pattern;
import dev.kiso.ninkai.combat.clash.Quarter;
import dev.kiso.ninkai.combat.clash.Rank;
import dev.kiso.ninkai.entity.yasha.Migaru;
import dev.kiso.ninkai.entity.yasha.Shibai;
import dev.kiso.ninkai.entity.yasha.Yasha;
import dev.kiso.ninkai.fx.Fx;
import dev.kiso.ninkai.jutsu.Jutsu;
import dev.kiso.ninkai.jutsu.JutsuRank;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;

/**
 * 篠突の戦い。
 * <ul>
 * <li>一の段「雨を聴く」: 間合いの輪の中で動いた者を斬る。居合は鯉口の音が合図、鞘の木鳴りは囮
 * <li>二の段「雨を止める」: 雨粒を止め、その中に斬り筋を引く。納刀の音ですべて斬れる
 * <li>三の段「雨が昇る」: 目を開く。雨は逆さに降り、間合いは篠突と一緒に歩き、水たまりから太刀が昇る。十二打の「篠突く雨」。
 *     体力が尽きてもまだ終わらない。音の無い中で、最後の一太刀だけを交わす
 * </ul>
 */
public final class ShinoShibai extends Shibai {
    /** 芸の番号。見せる側と揃える */
    public static final int IAI = 1, KIRU = 2, HIRAKU = 3, AMAASHI = 4, AMADOME = 5, NOUTOU = 6, SAKASA = 7, OWARI = 8;
    /** 芸ではなく、順番の中だけの印: 柳の構え・十二打 */
    private static final int YANAGI = 100, JUUNI = 101;
    /** 間合いの広さ */
    public static final double RING = 6.2;
    /** 鯉口の音から刃が届くまで */
    public static final int CLICK = 13;
    /** 雨脚に紛れ、次に立っているまで */
    public static final int VEIL = 12;
    /** 雨が止まる・納刀の動きに入る・筋が斬れる */
    public static final int STOP = 26, SAYA = 78, CUT = 94;

    /** 逆さ雨: 最初の輪が水に浮く・次までの間・浮いてから昇るまで・回数 */
    public static final int WAKU = 26, AIDA = 15, NOBORU = 20, KAI = 6;
    /** 昇り太刀の太さ */
    private static final double FUTO = 1.2;
    /** 最後の一太刀: 雨が止まり、間合いが場のすべてになるまで */
    public static final int SHIZUKA = 74;

    private record Mizu(Vec3 at, int due) {}

    private static final Beat KESA = Beat.of("shino_kesa", 17, Quarter.LEFT_UP, 1.0), GYAKU = Beat.of("shino_gyaku", 13, Quarter.LEFT_DOWN, 1.0), URA = Beat.of("shino_ura", 13, Quarter.LEFT_DOWN, 0.9);
    private static final Pattern AMADARE = Pattern.of("amadare", Beat.of("shino_nuki", 22, Quarter.RIGHT_UP, 1.0), Beat.of("shino_kesa", 20, Quarter.LEFT_UP, 1.0), Beat.of("shino_tame", 26, Quarter.RIGHT_UP, 1.5)),
        MURASAME = Pattern.of("murasame", KESA, Beat.of("shino_gyaku", 9, Quarter.LEFT_DOWN, 0.8), Beat.of("shino_ura", 9, Quarter.LEFT_DOWN, 0.8), Beat.of("shino_nagi", 24, Quarter.RIGHT_DOWN, 1.3)),
        SHIGURE = Pattern.of("shigure", KESA, GYAKU, Beat.of("shino_nagi", 13, Quarter.RIGHT_DOWN, 1.0), Beat.of("shino_kesa", 25, Quarter.LEFT_UP, 1.2)),
        KIRISAME = Pattern.of("kirisame", Beat.of("shino_ura", 15, Quarter.LEFT_DOWN, 0.7), Beat.of("shino_kesa", 9, Quarter.LEFT_UP, 0.7), Beat.of("shino_gyaku", 9, Quarter.LEFT_DOWN, 0.7), Beat.of("shino_kesa", 9, Quarter.LEFT_UP, 0.7), Beat.of("shino_tame", 28, Quarter.RIGHT_UP, 1.5)),
        YUUDACHI = Pattern.of("yuudachi", Beat.of("shino_nagi", 20, Quarter.RIGHT_DOWN, 1.1), Beat.of("shino_tame", 16, Quarter.RIGHT_UP, 1.4), GYAKU),
        KITSUNE = Pattern.of("kitsune_no_yomeiri", URA, Beat.of("shino_tsuki", 30, Quarter.RIGHT_UP, 1.5, Beat.Kind.THRUST)),
        YARAZU = Pattern.of("yarazu_no_ame", KESA, Beat.of("shino_ashi", 26, Quarter.RIGHT_DOWN, 1.4, Beat.Kind.SWEEP), Beat.of("shino_gyaku", 15, Quarter.LEFT_DOWN, 1.0)),
        NAMIDA = Pattern.of("namidaame", Beat.of("shino_kesa", 30, Quarter.LEFT_UP, 1.2), Beat.of("shino_gyaku", 28, Quarter.LEFT_DOWN, 1.3)),
        TENKYUU = Pattern.of("tenkyuu", Beat.of("shino_tsuki", 26, Quarter.RIGHT_UP, 1.3, Beat.Kind.THRUST), Beat.of("shino_tsuki", 24, Quarter.RIGHT_UP, 1.4, Beat.Kind.THRUST)),
        SHINO = Pattern.of("shinotsuku_ame", Beat.of("shino_kesa", 18, Quarter.LEFT_UP, 0.7), Beat.of("shino_gyaku", 8, Quarter.LEFT_DOWN, 0.6), Beat.of("shino_kesa", 8, Quarter.LEFT_UP, 0.6), Beat.of("shino_ura", 8, Quarter.LEFT_DOWN, 0.6), Beat.of("shino_nagi", 14, Quarter.RIGHT_DOWN, 0.9),
            Beat.of("shino_ura", 9, Quarter.LEFT_DOWN, 0.6), Beat.of("shino_kesa", 8, Quarter.LEFT_UP, 0.6), Beat.of("shino_gyaku", 8, Quarter.LEFT_DOWN, 0.6), Beat.of("shino_kesa", 8, Quarter.LEFT_UP, 0.6), Beat.of("shino_gyaku", 8, Quarter.LEFT_DOWN, 0.6), Beat.of("shino_nagi", 13, Quarter.RIGHT_DOWN, 0.9), Beat.of("shino_tame", 26, Quarter.RIGHT_UP, 1.6));
    /** 段を追って増える四つ。霞=目の高さの突き、逆手=脛から掬う、風車=一回りして落とす、二段=止まり際の返し */
    private static final Pattern KASUMI = Pattern.of("kasumi", Beat.of("shino_kasumi", 20, Quarter.RIGHT_UP, 1.1), Beat.of("shino_nidan", 9, Quarter.LEFT_UP, 0.8), Beat.of("shino_nagi", 18, Quarter.RIGHT_DOWN, 1.1)),
        SAMIDARE = Pattern.of("samidare", Beat.of("shino_gyakute", 18, Quarter.RIGHT_DOWN, 1.0), Beat.of("shino_nidan", 9, Quarter.LEFT_UP, 0.7), Beat.of("shino_gyakute", 11, Quarter.RIGHT_DOWN, 0.8), Beat.of("shino_kaza", 23, Quarter.RIGHT_UP, 1.5)),
        KAZAGURUMA = Pattern.of("kazaguruma", Beat.of("shino_nagi", 18, Quarter.RIGHT_DOWN, 1.0), Beat.of("shino_kaza", 15, Quarter.RIGHT_UP, 1.2), Beat.of("shino_ashi", 25, Quarter.RIGHT_DOWN, 1.4, Beat.Kind.SWEEP)),
        NIWAKA = Pattern.of("niwakaame", Beat.of("shino_tsuki", 24, Quarter.RIGHT_UP, 1.2, Beat.Kind.THRUST), Beat.of("shino_gyakute", 13, Quarter.RIGHT_DOWN, 0.9), Beat.of("shino_nidan", 8, Quarter.LEFT_UP, 0.7), Beat.of("shino_tame", 27, Quarter.RIGHT_UP, 1.6));
    private static final Rank ONE = Rank.BOSS.with(AMADARE, MURASAME, NAMIDA, KITSUNE, KASUMI), TWO = Rank.BOSS.with(AMADARE, MURASAME, SHIGURE, KIRISAME, YUUDACHI, KITSUNE, YARAZU, NAMIDA, KASUMI, SAMIDARE, KAZAGURUMA).pace(0.95F),
        THREE = Rank.BOSS.with(SHIGURE, KIRISAME, YUUDACHI, YARAZU, NAMIDA, TENKYUU, SAMIDARE, KAZAGURUMA, NIWAKA, SHINO).pace(0.88F);
    /** 段ごとの大技の順。同じ答えが二つ続かない。段の初めは必ず S級 */
    private static final int[][] JUN = {{IAI, ShinoWaza.TSUBAME, YANAGI, IAI, ShinoWaza.YAE, AMADOME}, {ShinoWaza.GINCHIKU, IAI, ShinoWaza.OTO, YANAGI, AMADOME, ShinoWaza.TSUBAME, IAI, ShinoWaza.YAE, SAKASA},
        {ShinoWaza.KUMOI, JUUNI, SAKASA, ShinoWaza.OTO, YANAGI, IAI, ShinoWaza.YAE, JUUNI, AMADOME, ShinoWaza.TSUBAME, ShinoWaza.GINCHIKU}};

    private final Map<Integer, Vec3> last = new HashMap<>();
    /** 次の大技まで / 居合の鯉口を切る時 / 囮の木鳴り / 斬り筋の種 */
    private int rest = 110, click, feint = -1, seed, order, tries;
    private double near = 5.2;
    private final List<Mizu> waki = new ArrayList<>();
    private Vec3 center = Vec3.ZERO;
    private boolean drawn, broken, landed, still, twelve, twice;
    private final ShinoWaza waza;
    /** 柳の構えの残り。構えを解いて誘い、打ち込ませて返す */
    private int yanagi, seen;
    private boolean swaying, away;

    public ShinoShibai(Yasha self) {
        super(self);
        waza = new ShinoWaza(this);
    }

    @Override
    public Rank rank(int phase) {
        return phase == 1 ? ONE : phase == 2 ? TWO : THREE;
    }

    @Override
    public double reach() {
        return 3.7;
    }

    // ------------------------------------------------------------ 身のこなし

    /** 篠突は滑る。見切りと瞬歩が主で、宙を返るのは稀。段が進むほど、雨のように間が詰まる */
    private static final Migaru.Kuse[] KUSE = {new Migaru.Kuse(5, 2, 1, 0.6, 3, 0.4, false, 80, 120), new Migaru.Kuse(5, 3, 1.6, 1.2, 3, 1, false, 60, 100), new Migaru.Kuse(5, 4, 2.2, 1.8, 3, 1.6, false, 50, 80)};

    @Override
    protected Migaru.Kuse kuse() {
        return KUSE[Mth.clamp(self.phase(), 1, 3) - 1];
    }

    @Override
    protected boolean restless() {
        return !still;
    }

    /** 崩れて目を開いた間と、居合の後の納刀は、打ち込んでよい */
    @Override
    public boolean open() {
        return self.move() == HIRAKU || self.move() == KIRU && age > CLICK + 4 && age < CLICK + 48 || self.move() == AMADOME && age > CUT + 4 || waza.open();
    }

    @Override
    protected boolean kaeshi(ServerPlayer foe, Migaru.How how) {
        return waza.kaeshi(foe, how);
    }

    @Override
    protected boolean ranged(ServerPlayer foe) {
        waza.begin(chance(0.5) ? ShinoWaza.HASHIRI : ShinoWaza.TSUBAME, foe);
        return true;
    }

    // ------------------------------------------------------------ 出会い

    /** 奥から歩いてくる長さ（ブロック / tick） */
    public static final double WALK = 0.068;

    private int walk() {
        return self.fullArrival() ? 118 : 40;
    }

    @Override
    public void setting() {
        center = self.position();
        Vec3 b = ground(center.subtract(Vec3.directionFromRotation(0, self.getYRot()).scale(walk() * WALK)));
        self.teleportTo(b.x, b.y, b.z);
    }

    @Override
    public void arriving(int t) {
        int walk = walk();
        if (t < walk) {
            Vec3 p = center.subtract(Vec3.directionFromRotation(0, self.getYRot()).scale((walk - t) * WALK)), g = ground(p);
            self.setPos(p.x, Math.abs(g.y - p.y) < 2.5 ? g.y : p.y, p.z);
        } else if (t == walk) self.setPos(center);
    }

    private Vec3 ground(Vec3 p) {
        return new Vec3(p.x, level().getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, Mth.floor(p.x), Mth.floor(p.z)), p.z);
    }

    @Override
    public void bowing(int t) {
        LivingEntity foe = self.getTarget();
        if (foe != null) face(foe.position(), 3);
        // 礼は短く。頭が下がり切ったら、もう始まっている
        if (t == 0) clip("shino_rei");
        if (t == 14) speak("rei");
    }

    @Override
    public void begin(boolean struck) {
        self.getNavigation().stop();
        rest = struck ? 90 : 20;
        if (struck) speak("struck");
        else speak("begin");
    }

    // ------------------------------------------------------------ 戦う

    @Override
    public void tick(ServerPlayer foe) {
        if (foe == null) return;
        if (ShinoWaza.is(self.move())) {
            waza.tick(foe);
            return;
        }
        switch (self.move()) {
            case IAI -> iai(foe);
            case KIRU -> kiru(foe);
            case HIRAKU -> {
                if (age >= 54) after(70);
            }
            case AMAASHI -> amaashi(foe);
            case AMADOME -> amadome(foe);
            case SAKASA -> sakasa(foe);
            case OWARI -> owari(foe);
            case NOUTOU -> {
                if (age >= 40) {
                    drawn = false;
                    act(0);
                }
            }
            default -> free(foe);
        }
    }

    private void after(int wait) {
        act(0);
        // 本気の時は、息をつく間が短い
        if (rest < 50000) rest = self.serious() ? wait * 2 / 3 : wait;
    }

    private void free(ServerPlayer foe) {
        if (age < seen) swaying = false;
        seen = age;
        if (stunned() || still) return;
        double d = self.distanceTo(foe);
        if (rest > 0) rest--;
        boolean busy = brain().awake() && brain().hitIn() >= 0;
        if (yanagi > 0) {
            willow(foe, d);
            return;
        }
        if (!busy && rest <= 0) {
            next(foe, d);
            return;
        }
        if (!busy && d > 9) {
            // 走らない。水を走らせるか、雨に紛れて近くに立っている
            away = !away;
            if (away) ranged(foe);
            else veil();
            return;
        }
        if (!exchange(foe, 6.5)) {
            face(foe.position(), 8);
            self.getNavigation().moveTo(foe, 0.62);
        }
    }

    /** 本気の時は、長い間合いの拍が少しだけ詰まる */
    @Override
    public Beat adjust(Beat b) {
        return self.serious() && b.gap() >= 9 ? new Beat(b.anim(), b.gap() - 1, b.at(), b.kind(), b.power()) : b;
    }

    /** 次の大技。遠ければ、まず雨に紛れて寄る */
    private void next(ServerPlayer foe, double d) {
        int[] l = JUN[Mth.clamp(self.phase(), 1, 3) - 1];
        int m = l[order % l.length];
        if (d > (m == JUUNI ? 4.4 : 9.5) && !twelve) {
            near = m == JUUNI ? 3.4 : 5.2;
            twelve = true;
            veil();
            return;
        }
        twelve = false;
        order++;
        perform(m, foe);
    }

    private void perform(int m, ServerPlayer foe) {
        switch (m) {
            case IAI -> listen();
            case AMADOME -> stopRain(foe, random.nextInt(9000));
            case SAKASA -> reverse(foe);
            case YANAGI -> {
                yanagi = between(80, 120);
                swaying = false;
                leaveExchange();
                say("yanagi", 900);
            }
            case JUUNI -> {
                rest = 90;
                speak("shino");
                brain().tick(foe);
                brain().begin(SHINO, 0);
            }
            default -> waza.begin(m, foe, true);
        }
    }

    /** 柳の構え。頭は眠らせ、打ち込みはすべて身のこなしで受け流す。待っても何も起きなければ、こちらから袖を擦る */
    private void willow(ServerPlayer foe, double d) {
        leaveExchange();
        self.getNavigation().stop();
        face(foe.position(), 6);
        if (!swaying) {
            clip("shino_yanagi");
            drawn = true;
        }
        swaying = true;
        if (d > 3.2 && age % 2 == 0) stride(0.05);
        if (--yanagi > 0) return;
        after(50);
        waza.begin(d < 5 ? ShinoWaza.SODESURI : ShinoWaza.OTOSHI, foe);
    }

    /** 今、立っていれば当たらない所。無ければ null */
    @Nullable
    public Vec3 shelter(Vec3 from) {
        return waza.shelter(from);
    }

    /** 音置きの、いま寄ってくる筋。1=高い 0=低い -1=無い */
    public int suji() {
        return waza.suji();
    }

    // ---- ShinoWaza が使うもの

    Yasha body() {
        return self;
    }

    int time() {
        return age;
    }

    void play(int move, float arg) {
        act(move, arg);
        drawn = move != ShinoWaza.SENARI;
    }

    void clip2(String name) {
        clip(name);
    }

    void play2(String sound, float volume, float pitch) {
        sound(sound, volume, pitch);
    }

    void look(Vec3 at, float turn) {
        face(at, turn);
    }

    void walk(double step) {
        stride(step);
    }

    double front(Vec3 to) {
        return facing(to);
    }

    Vec3 floor(Vec3 p) {
        Vec3 g = ground(p);
        // 屋根や木の上へは乗らない
        return Math.abs(g.y - self.getY()) < 5 ? g : new Vec3(p.x, self.getY(), p.z);
    }

    List<ServerPlayer> all() {
        return foes();
    }

    Hit hit2(double power) {
        return hit(power);
    }

    void waza(String key, JutsuRank rank, int ticks) {
        ougi(key, rank, ticks);
        say("say." + key, 400);
    }

    void after(String key, JutsuRank rank, int ticks) {
        ato(key, rank, ticks);
    }

    void rest(int wait) {
        // 返しの後は、大技までの間を縮めない
        int was = rest;
        after(wait);
        if (rest < 50000) rest = Math.max(was, rest);
    }

    /** 見破られた・弾き切られた。膝をつく本物の隙 */
    void stagger() {
        self.setNoGravity(false);
        act(HIRAKU);
        clip("shino_hiraku");
        drawn = true;
        say("hiraku", 300);
    }

    // ---- 雨脚

    private void veil() {
        self.getNavigation().stop();
        act(AMAASHI);
        sound("yasha.shino.amaashi", 1, 1);
    }

    private void amaashi(ServerPlayer foe) {
        if (age == VEIL) {
            Vec3 d = self.position().subtract(foe.position()).multiply(1, 0, 1).normalize();
            Vec3 p = ground(foe.position().add(d.scale(near)));
            if (Math.abs(p.y - foe.getY()) < 3.5 && level().getBlockState(BlockPos.containing(p)).getCollisionShape(level(), BlockPos.containing(p)).isEmpty()) self.teleportTo(p.x, p.y, p.z);
            face(foe.position(), 360);
        }
        if (age >= VEIL * 2) {
            near = 5.2;
            after(twelve || chance(0.6) ? 0 : 60);
        }
    }

    // ---- 居合

    /** 間合いを張る。輪の中で動いた者を斬る */
    private void listen() {
        self.getNavigation().stop();
        click = between(self.phase() == 1 ? 54 : 40, 92);
        feint = chance(0.65) ? between(18, click - 16) : -1;
        last.clear();
        act(IAI);
        clip(self.phase() >= 3 ? "shino_iai_ayumi" : "shino_iai");
        say("iai", 500);
    }

    private void iai(ServerPlayer foe) {
        face(foe.position(), 5);
        // 目を開いてからは、間合いごと歩いてくる
        if (self.phase() >= 3 && age > 10 && self.distanceTo(foe) > 2.8) stride(0.062);
        if (age == feint) sound("yasha.shino.saya_naru", 1, 1);
        boolean stirred = false;
        if (age > 14) for (ServerPlayer p : foes()) {
            Vec3 at = p.position(), was = last.put(p.getId(), at);
            if (was != null && p.distanceTo(self) < RING && (at.subtract(was).horizontalDistanceSqr() > 0.0036 || p.swingTime > 0 || !p.onGround())) stirred = true;
        }
        if (age >= click || stirred) {
            act(KIRU);
            broken = twice = false;
            sound("yasha.shino.koiguchi", 1, 1);
            clip("shino_koiguchi");
        }
    }

    private void kiru(ServerPlayer foe) {
        if (age <= CLICK - 4) face(foe.position(), 9);
        if (age == CLICK - 3) {
            clip("shino_ittou");
            sound("yasha.shino.nuku", 1, 1);
            drawn = true;
        }
        if (age == CLICK) blade(1);
        if (age == CLICK + 1 && broken) {
            act(HIRAKU);
            clip("shino_hiraku");
            say("hiraku", 300);
            return;
        }
        if (age == CLICK + 20 && self.serious() && !twice && chance(0.5)) {
            // 二度鳴り: 納める途中で鯉口がもう一度鳴る。本気の時だけの、返しの一刀
            act(KIRU);
            twice = true;
            sound("yasha.shino.koiguchi", 1, 1.12F);
            clip("shino_koiguchi");
            return;
        }
        if (age == CLICK + 24) clip("shino_noutou");
        if (age >= CLICK + 66) {
            drawn = false;
            after(between(70, 130));
        }
    }

    /** 居合の一筋が届く者すべてを斬る。power は輪の中での威力の倍率 */
    private void blade(double power) {
        broken = landed = false;
        for (ServerPlayer p : foes()) {
            Vec3 to = p.position().subtract(self.position());
            // 輪の外の者へも、胸の高さの一筋が飛ぶ。しゃがめば頭の上を過ぎる
            boolean in = to.horizontalDistance() < RING + 0.4;
            if (to.horizontalDistance() > 14 || Math.abs(to.y) > 3 || !in && p.isShiftKeyDown()) continue;
            if (facing(to) < 0.35) continue;
            hit((in ? 1.9 : 1.2) * power).dir(to.normalize()).style(Hit.Style.SLASH).knockback(0.5).then((t, r) -> {
                if (r.guard() == Guard.Result.PARRIED) broken = true;
                else if (r.landed() && r.dealt() > 0) landed = true;
            }).apply(p);
        }
    }

    /** 向いている方へ、ひと足 */
    private void stride(double step) {
        Vec3 f = Vec3.directionFromRotation(0, self.getYRot()), p = ground(self.position().add(f.scale(step)));
        if (Math.abs(p.y - self.getY()) < 1.2) self.setPos(p.x, p.y, p.z);
    }

    private double facing(Vec3 to) {
        Vec3 f = Vec3.directionFromRotation(0, self.getYRot()), h = to.multiply(1, 0, 1).normalize();
        return f.dot(h);
    }

    // ---- 雨を止める

    private void stopRain(ServerPlayer foe, int layout) {
        self.getNavigation().stop();
        seed = layout;
        center = foe.position();
        act(AMADOME, seed);
        clip("shino_amadome");
        say("tomeru", 700);
        drawn = true;
    }

    private int lines() {
        return (self.phase() == 1 ? 1 : self.phase() == 2 ? 3 : 5) + (self.serious() ? 1 : 0);
    }

    private void amadome(ServerPlayer foe) {
        if (age < STOP) face(foe.position(), 6);
        if (age == STOP) {
            center = foe.position();
            Fx.on(self, "yasha/shino/ito").pos(center).params(seed, lines(), CUT - STOP).range(72).send();
            sound("yasha.shino.tomaru", 1, 1);
        }
        if (age == STOP + 14) clip("shino_amadome_ma");
        if (age == SAYA) clip("shino_chin");
        if (age == CUT) {
            sound("yasha.shino.tsuba", 1.2F, 1);
            for (ServerPlayer p : foes()) for (Ito i : Ito.draw(center, seed, lines())) if (i.crosses(p.position(), p.getBbWidth())) {
                hit(1.5).dir(i.dir()).style(Hit.Style.SLASH).knockback(0.3).apply(p);
                break;
            }
            drawn = false;
        }
        if (age >= CUT + 26) after(between(80, 140));
    }

    // ---- 逆さ雨

    /** 切っ先で水を斬り上げる。輪がすぼむ所から、水の太刀が昇る。立ち止まれば斬られ、歩けば抜けられる */
    private void reverse(ServerPlayer foe) {
        self.getNavigation().stop();
        waki.clear();
        act(SAKASA);
        clip("shino_mizukiri");
        say("sakasa", 500);
        drawn = true;
    }

    private void sakasa(ServerPlayer foe) {
        face(foe.position(), 4);
        if (age == 10) sound("yasha.shino.mizukiri", 1, 1);
        if (age == 34) clip("shino_sakasa_ma");
        int k = age - WAKU, end = WAKU + AIDA * (KAI - 1);
        if (k >= 0 && age <= end && k % AIDA == 0) {
            boolean last = age == end;
            for (ServerPlayer p : foes()) {
                // 足元に一つ。止まっていなければ、もうそこには居ない
                well(p.position());
                double a = random.nextDouble() * Math.PI * 2;
                int n = last ? 7 : 3;
                for (int i = 0; i < n; i++) {
                    double t = a + Math.PI * 2 * i / n + (last ? 0 : random.nextDouble() * 0.9), r = last ? 3.6 : 2.6 + random.nextDouble() * 2.6;
                    well(p.position().add(Math.cos(t) * r, 0, Math.sin(t) * r));
                }
            }
        }
        for (Mizu m : waki) if (m.due == age) for (ServerPlayer p : foes()) {
            Vec3 d = p.position().subtract(m.at);
            if (d.horizontalDistance() < FUTO && d.y > -1.5 && d.y < 4) hit(1.0).dir(new Vec3(0, 1, 0)).from(m.at).style(Hit.Style.SLASH).launch(0.32).knockback(0).every("yasha_nobori", 14).apply(p);
        }
        waki.removeIf(m -> m.due <= age);
        if (age == end + NOBORU + 6) clip("shino_chin");
        if (age == end + NOBORU + 22) {
            sound("yasha.shino.tsuba", 1, 1);
            drawn = false;
        }
        if (age >= end + NOBORU + 44) after(between(60, 100));
    }

    private void well(Vec3 at) {
        Vec3 p = ground(at);
        if (Math.abs(p.y - at.y) > 3) return;
        waki.add(new Mizu(p, age + NOBORU));
        Fx.on(self, "yasha/shino/nobori").pos(p).params(NOBORU, (float) FUTO).range(64).send();
    }

    // ---- 最後の一太刀

    /** 体力が尽きても、もう一太刀だけ。雨も曲も止まり、鯉口の音だけが頼り。弾くか、かわせば決着。斬られれば、戦いは少しだけ続く */
    @Override
    public boolean yields(LivingEntity by) {
        if (self.move() == OWARI) return false;
        if (tries >= 2 || still) return true;
        tries++;
        self.getNavigation().stop();
        click = SHIZUKA + between(26, 96);
        feint = click - SHIZUKA > 46 ? SHIZUKA + between(8, click - SHIZUKA - 26) : -1;
        last.clear();
        act(OWARI);
        clip(drawn ? "shino_noutou" : "shino_tatsu");
        drawn = false;
        return false;
    }

    private void owari(ServerPlayer foe) {
        if (age < 44) face(foe.position(), 6);
        if (age == 6) {
            // 雨の帳をくぐって、四歩の向こうへ下がる
            Vec3 d = self.position().subtract(foe.position()).multiply(1, 0, 1).normalize(), p = ground(foe.position().add(d.scale(4.2)));
            if (Math.abs(p.y - foe.getY()) < 3.5 && level().getBlockState(BlockPos.containing(p)).getCollisionShape(level(), BlockPos.containing(p)).isEmpty()) self.teleportTo(p.x, p.y, p.z);
        }
        if (age == 44) speak("owari");
        if (age == 48) clip("shino_iai");
        if (age <= click && age > 44) face(foe.position(), 4);
        if (age == feint) sound("yasha.shino.saya_naru", 1, 1);
        if (age > SHIZUKA && age < click) for (ServerPlayer p : foes()) {
            Vec3 at = p.position(), was = last.put(p.getId(), at);
            if (was != null && (at.subtract(was).horizontalDistanceSqr() > 0.0036 || p.swingTime > 0 || !p.onGround())) click = age;
        }
        int t = age - click;
        if (t == 0) {
            sound("yasha.shino.koiguchi", 1.1F, 1);
            clip("shino_koiguchi");
            Fx.on(self, "yasha/shino/owari").pos(self.position()).params(CLICK).range(72).send();
        }
        if (t == CLICK - 3) {
            clip("shino_ittou");
            sound("yasha.shino.nuku", 1.1F, 1);
            drawn = true;
        }
        if (t == CLICK) blade(1.15);
        if (t == CLICK + 1 && broken) clip("shino_hiraku");
        if (t == CLICK + (broken ? 8 : 20)) {
            if (landed && !broken) {
                // 届かなかった。もう少しだけ、続ける
                speak("mada");
                self.setHealth(self.getHealth() + self.getMaxHealth() * 0.09F);
            } else if (foe != null) self.concede(foe);
        }
        if (t == CLICK + 24) clip("shino_noutou");
        if (t >= CLICK + 66) {
            drawn = false;
            after(60);
        }
    }

    // ------------------------------------------------------------ 傷と崩れ

    @Override
    public float hurt(DamageSource source, float amount) {
        waza.struck();
        int m = self.move();
        // 大きな技の最中は、水を斬っているようなもの。隙になれば、そのまま通る
        if (m >= ShinoWaza.HASHIRI && ShinoWaza.is(m) && m != ShinoWaza.YAE && !waza.open()) return amount * 0.4F;
        return m == OWARI ? 0 : m == HIRAKU ? amount * 1.5F : m == IAI ? amount * 0.5F : amount;
    }

    @Override
    public boolean act(Clash.Act act, Quarter q) {
        drawn = true;
        if (act == Clash.Act.COLLAPSE) {
            clip("shino_hiraku");
            return true;
        }
        return false;
    }

    @Override
    public boolean swing(Beat b, int hitIn) {
        drawn = true;
        if (self.phase() >= 3) Fx.on(self, "yasha/shino/hamon").pos(self.position()).params(hitIn, (float) b.power()).range(48).send();
        return false;
    }

    // ------------------------------------------------------------ 段

    @Override
    public void shifting(int to, int t) {
        if (t == 0) clip("shino_miageru");
        if (to == 2) {
            if (t == 18) speak("shift2");
        } else {
            if (t == 14) speak("shift3");
            if (t == 42) self.wear(Shinotsuki.look(false, false));
            if (t == 70) self.wear(Shinotsuki.look(false, true));
        }
    }

    @Override
    public void phase(int n) {
        yanagi = 0;
        rest = 0;
        order = 0;
    }

    @Override
    public void farewell(int t) {
        LivingEntity foe = self.getTarget();
        if (foe != null && t < 90) face(foe.position(), 4);
        if (t == 0) clip("shino_hiraku");
        if (t == 44) clip("shino_noutou");
        if (t == 88) speak("wakare1");
        if (t == 96) clip("shino_wakare");
        if (t == 140) speak("wakare2");
    }

    @Override
    public void leaving(int t) {
        if (t == 4 && drawn) clip("shino_noutou");
    }

    // ------------------------------------------------------------ 生きている

    @Override
    public void taunted(ServerPlayer by) {
        say("taunt", 400);
        rest = Math.min(rest, 20);
    }

    @Override
    public void healed(ServerPlayer by, float amount) {
        if (say("heal", 500)) rest = Math.min(rest, 30);
    }

    @Override
    public void cast(ServerPlayer by, Jutsu jutsu) {
        String e = jutsu.school().name().toLowerCase(java.util.Locale.ROOT);
        say(switch (e) {
            case "katon" -> "katon";
            case "suiton" -> "suiton";
            case "raiton" -> "raiton";
            default -> "cast";
        }, 900);
    }

    @Override
    public void felled(ServerPlayer who) {
        speak("felled");
    }

    @Override
    public void finished(LivingEntity by) {
        // 決め手の後は、雨に紛れて間を取る
        yanagi = 0;
        rest = Math.max(rest, 30);
        if (self.move() == 0) veil();
    }

    /** 0=ただ立って待つ 1=居合 2=雨を止める 3=雨脚 4=逆さ雨 5=十二打 6=最後の一太刀 7=柳 10〜=その段の n-10 番目の型 30〜33=返し 34=水走り 35=雨燕 36=八重時雨 37=音置き 38=銀竹林 39=雲居断ち 45=三羽の雨燕 */
    @Override
    public void cue(int n) {
        LivingEntity foe = self.getTarget();
        rest = 100000;
        still = n == 0 || n >= 60;
        if (foe == null || migaruCue(n)) return;
        if (n == 1) {
            listen();
            click = 46;
            feint = 24;
        } else if (n == 2 && foe instanceof ServerPlayer p) stopRain(p, 5348); // 撮影用: 右へ一歩で抜けられる筋
        else if (n == 3) veil();
        else if (n == 4 && foe instanceof ServerPlayer p) reverse(p);
        else if (n == 5 && foe instanceof ServerPlayer p) {
            perform(JUUNI, p);
            rest = 100000;
        } else if (n == 7 && foe instanceof ServerPlayer p) perform(YANAGI, p);
        else if (n >= 30 && n < 40 && foe instanceof ServerPlayer p) waza.begin(n - 20, p, true);
        else if (n == 45 && foe instanceof ServerPlayer p) waza.begin(ShinoWaza.TSUBAME, p, false);
        else if (n == 6) {
            tries = 0;
            yields(foe);
            click = SHIZUKA + 40;
            feint = SHIZUKA + 12;
        }
        else {
            act(0);
            List<Pattern> l = rank(self.phase()).patterns();
            if (n < 10) return;
            brain().tick(foe);
            brain().begin(l.get(Math.min(l.size() - 1, n - 10)), 0);
        }
    }
}
