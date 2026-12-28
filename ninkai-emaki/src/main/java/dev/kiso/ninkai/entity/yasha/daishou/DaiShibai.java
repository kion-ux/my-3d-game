package dev.kiso.ninkai.entity.yasha.daishou;

import dev.kiso.ninkai.combat.Guard;
import dev.kiso.ninkai.combat.Hit;
import dev.kiso.ninkai.combat.clash.Beat;
import dev.kiso.ninkai.combat.clash.Clash;
import dev.kiso.ninkai.combat.clash.Pattern;
import dev.kiso.ninkai.combat.clash.Quarter;
import dev.kiso.ninkai.combat.clash.Rank;
import dev.kiso.ninkai.combat.melee.Melee;
import dev.kiso.ninkai.combat.melee.MeleeSwing;
import dev.kiso.ninkai.entity.yasha.Migaru;
import dev.kiso.ninkai.entity.yasha.Shibai;
import dev.kiso.ninkai.entity.yasha.Yasha;
import dev.kiso.ninkai.fx.Fx;
import dev.kiso.ninkai.jutsu.JutsuRank;
import dev.kiso.ninkai.jutsu.Jutsu;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import javax.annotation.Nullable;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;

/**
 * 大鐘坊の戦い。すべてが拍（{@link Hyoushi}）の上にある。
 * <ul>
 * <li>一の段「夕鐘」: 鐘を置いて撞く。低い音の輪は跳び、高い音の輪はしゃがむ。撞かれる拍に向こう側から鐘を打てば、輪は大鐘坊へ返る。鎖の鐘は、懐かしゃがみで避ける
 * <li>二の段「伏せ鐘」: 鐘が空から降って、人を閉じ込める。中からは拍に合わせて打ち、外の仲間も叩ける。半拍の二つ打ちが混じる
 * <li>三の段「百八」: 額で鐘を割り、抱えて撞き続ける。体力が尽きると、太鼓の消えた中で、数えてただ一打を合わせる
 * </ul>
 * 座っている鐘はいつでも、拍に合わせて叩けば返る。
 */
public final class DaiShibai extends Shibai {
    /** 芸の番号。見せる側と揃える */
    public static final int TSUKU = 1, FURU = 2, FUSE = 3, TOJI = 4, HIRAKU = 5, TOBU = 6, HYAKU = 7, SAIGO = 8;
    /** 奥義。独楽鐘・木霊呑み・地太鼓（A）、北斗七重塔・除夜鯨音（S） */
    public static final int KOMA = 11, KODAMA = 12, JIDAI = 13, NANAE = 14, GEION = 15;
    /** 返しの一手。石頭（頭突き）・鐘ばたき（背の鐘ごと回る）・腹鼓（低い輪） */
    public static final int ISHI = 21, HATAKU = 22, HARA = 23;
    /** 奥義の鍵（題字は yasha.ninkai.daishoubou.waza.鍵） */
    public static final String[] WAZA = {"koma", "kodama", "jidai", "nanae", "geion"};
    /** 輪の速さ（ブロック / tick）と、消えるまでの半径 */
    public static final double HAYASA = 0.52, HATE = 17;
    /** 登場: 鐘が落ちる時・持ち上がり始める時 */
    public static final int OCHI = 34, AGE = 74;
    /** 差し上げ切るまで / 太鼓が鳴る数 / 何拍目に打つか */
    public static final int SASAGE = 30, NARU = 4, UTSU = 7;
    /** 閉じ込められた者が、拍に合わせて打つ数 */
    public static final int YABURU = 3;
    /** 石畳の広さ。大鐘坊はここから出ない */
    public static final double NIWA = 15;

    private record Wa(Vec3 at, long since, boolean high, double power, double reach, Set<Integer> done) {}

    private static final Quarter LU = Quarter.LEFT_UP, LD = Quarter.LEFT_DOWN, RU = Quarter.RIGHT_UP, RD = Quarter.RIGHT_DOWN;
    /** 間は半拍を 14 と書く。打つ時に、いまの拍へ寄せる */
    private static final Pattern ASA = Pattern.of("dai_asa", b("oroshi", 28, RU, 1.2), b("yoko", 28, RD, 1.0), b("ura", 14, LU, 0.9)),
        SUTE = Pattern.of("dai_sute", b("age", 28, RD, 1.0), b("yoko", 28, RU, 1.0), b("oroshi", 42, RU, 1.3)),
        HAYA = Pattern.of("dai_haya", b("yoko", 28, RU, 0.8), b("ura", 14, LU, 0.7), b("yoko", 14, RD, 0.7), b("ura", 14, LD, 0.7), b("oroshi", 28, RU, 1.3)),
        IRI = Pattern.of("dai_iri", b("oroshi", 42, RU, 1.2), b("oroshi", 42, RU, 1.3)),
        YOBI = Pattern.of("dai_yobi", Beat.of("dai_tsuki", 28, RU, 1.2, Beat.Kind.THRUST), b("ura", 28, LU, 1.0)),
        JIDANDA = Pattern.of("dai_jidanda", Beat.of("dai_fumi", 28, RD, 1.1, Beat.Kind.SWEEP), Beat.of("dai_fumi", 28, RD, 1.1, Beat.Kind.SWEEP), b("yoko", 28, RD, 1.0)),
        WARI = Pattern.of("dai_wari", b("yoko", 28, RU, 0.7), b("ura", 14, LD, 0.7), b("yoko", 14, RD, 0.7), Beat.of("dai_zutsuki", 28, RU, 1.35)),
        OKURI = Pattern.of("dai_okuri", b("age", 28, RD, 1.0), Beat.of("dai_tsuki", 28, RU, 1.2, Beat.Kind.THRUST), Beat.of("dai_fumi", 28, RD, 1.1, Beat.Kind.SWEEP)),
        JOYA = Pattern.of("dai_joya", b("oroshi", 28, RU, 1.0), b("yoko", 28, RU, 0.7), b("ura", 14, LU, 0.6), b("yoko", 14, RD, 0.6), b("ura", 14, LD, 0.6), Beat.of("dai_fumi", 28, RD, 1.0, Beat.Kind.SWEEP),
            b("age", 28, RD, 0.9), b("ura", 14, LU, 0.6), b("yoko", 14, RU, 0.6), Beat.of("dai_tsuki", 28, RU, 1.1, Beat.Kind.THRUST), Beat.of("dai_zutsuki", 28, RU, 1.2), b("oroshi", 42, RU, 1.4));
    private static final Rank ONE = new Rank("dai", 0.55F, 0.7F, 2, 3, 12, 22, 1F, List.of(ASA, SUTE, IRI, YOBI)), TWO = ONE.with(ASA, SUTE, HAYA, YOBI, JIDANDA, WARI), THREE = ONE.with(HAYA, JIDANDA, WARI, OKURI, IRI, JOYA);
    /** 撞く譜。一文字が半拍。L=低い輪 H=高い輪 */
    private static final String[][] FU = {
        {"L.L.H.L.H", "L.H.L.L.H", "H.L.H.L.L"},
        {"L.LH.L.LL.H", "H.L.LL.H.LH", "LL.H.L.HL.L"},
        {"LL.LH.L.HL.H", "H.LL.H.LH.LL", "LH.LL.H.L.LH"}};
    private static final String HYAKU_FU = "L.H.LL.H.L.HL.LH.L.HLL";

    private final List<Wa> waves = new ArrayList<>();
    private final Map<Integer, Object> swung = new HashMap<>();
    private final Map<Integer, Long> swungAt = new HashMap<>(), struckAt = new HashMap<>();
    @Nullable private Tsurigane kane;
    private int rest = 70, order, tries, laps, good, until;
    private String fu = "";
    /** 芸の中の拍: 初めの一打・落ちる時・終わり */
    private long first, land, end;
    private Vec3 spot = Vec3.ZERO, center = Vec3.ZERO, from = Vec3.ZERO;
    private double theta, chain;
    private boolean still, returned, caught, landed, matched, lift;
    private final Map<Integer, DaiWaza> waza = new HashMap<>();

    public DaiShibai(Yasha self) {
        super(self);
        for (DaiWaza w : new DaiWaza[] {new Komagane(this), new Kodamanomi(this), new Jidaiko(this), new Nanae(this)}) waza.put(w.move, w);
    }

    private static Beat b(String anim, int gap, Quarter at, double power) {
        return Beat.of("dai_" + anim, gap, at, power);
    }

    @Override
    public Rank rank(int phase) {
        return phase == 1 ? ONE : phase == 2 ? TWO : THREE;
    }

    /** 丸太の槌。斬らずに打つ */
    @Override
    public Clash.Matter matter() {
        return Clash.Matter.WOOD;
    }

    @Override
    public double reach() {
        return 4.2;
    }

    // ------------------------------------------------------------ 道具

    /** 境内の真ん中からの隔たり */
    double off(Vec3 p) {
        return p.subtract(self.home()).horizontalDistance();
    }

    long now() {
        return level().getGameTime();
    }

    int period() {
        return Hyoushi.period(self);
    }

    Tsurigane kane() {
        if (kane == null || kane.isRemoved()) kane = Tsurigane.hang(self);
        return kane;
    }

    Vec3 ground(Vec3 p) {
        double y = level().getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, Mth.floor(p.x), Mth.floor(p.z));
        return new Vec3(p.x, Math.abs(y - p.y) < 4 ? y : p.y, p.z);
    }

    Vec3 ahead(double d) {
        return self.position().add(Vec3.directionFromRotation(0, self.getYRot()).scale(d));
    }

    // ---- 奥義（{@link DaiWaza}）が使う道具

    int age() {
        return age;
    }

    RandomSource random() {
        return random;
    }

    void begin(DaiWaza w, float arg) {
        self.getNavigation().stop();
        returned = false;
        waves.clear();
        act(w.move, arg);
    }

    /** 名乗り。ticks の間は見る者の目を預かるので、何も当てない */
    void mie(DaiWaza w, JutsuRank rank, int ticks) {
        ougi(WAZA[w.move - KOMA], rank, ticks);
    }

    void yoin(DaiWaza w, JutsuRank rank, int ticks) {
        ato(WAZA[w.move - KOMA], rank, ticks);
    }

    void play(String clip, float speed) {
        clip(clip, speed);
    }

    void look(Vec3 at, float turn) {
        face(at, turn);
    }

    void noise(String id, float volume, float pitch) {
        sound(id, volume, pitch);
    }

    Hit blow(double power) {
        return hit(power);
    }

    boolean tell(String key, int every) {
        return say(key, every);
    }

    List<ServerPlayer> all() {
        return foes();
    }

    /** 誰かが、この tick から n tick 前までの間に振ったか */
    boolean swung(ServerPlayer p, int n) {
        Long s = swungAt.get(p.getId());
        return s != null && now() - s <= n;
    }

    /** 石畳の縁から出ない所まで引き戻す */
    Vec3 inside(Vec3 p, double margin) {
        Vec3 out = p.subtract(self.home()).multiply(1, 0, 1);
        double r = NIWA - margin;
        return ground(out.length() > r ? self.home().add(out.normalize().scale(r)) : p);
    }

    /** 鐘が鳴って、輪がひとつ走り出す */
    void ring(Vec3 at, boolean high, double power, double reach) {
        waves.add(new Wa(at, now(), high, power, reach, new HashSet<>()));
        Fx.on(self, "yasha/dai/wa").pos(at).params(high ? 1 : 0, (float) reach, (float) power).range(80).send();
    }

    /** 走っている輪。低い輪は跳べば足の下、高い輪はしゃがめば頭の上を過ぎる */
    void hibiku() {
        waves();
        watch();
        for (DaiWaza w : waza.values()) w.hibiku();
    }

    private void waves() {
        long now = now();
        for (Wa w : waves) {
            double r = (now - w.since) * HAYASA;
            for (ServerPlayer p : foes()) {
                Vec3 to = p.position().subtract(w.at);
                double d = to.horizontalDistance(), foot = p.getY() - ground(p.position()).y;
                if (w.done.contains(p.getId()) || Math.abs(d - r) > 0.62 || r > w.reach || Math.abs(to.y) > 5) continue;
                boolean clear = w.high ? foot + p.getBbHeight() < 1.62 || foot > 2.1 : foot > 0.32;
                if (clear) {
                    // 触れずに抜けたかどうかは、輪が体を通り切ってから決まる
                    if (r > d + 0.35) w.done.add(p.getId());
                    continue;
                }
                w.done.add(p.getId());
                hit(w.power).dir(to.multiply(1, 0, 1).normalize()).from(w.at).style(Hit.Style.HEAVY).knockback(0.75).launch(w.high ? 0.12 : 0.34).apply(p);
            }
        }
        waves.removeIf(w -> (now - w.since) * HAYASA > w.reach + 1);
    }

    /** 誰がいつ振ったかを覚えておく */
    private void watch() {
        for (ServerPlayer p : foes()) {
            MeleeSwing s = Melee.swing(p);
            Object k = s != null ? s : p.swinging && p.swingTime <= 1 ? Boolean.TRUE : null;
            if (k != null && swung.get(p.getId()) != k) swungAt.put(p.getId(), now());
            swung.put(p.getId(), k);
        }
    }

    // ------------------------------------------------------------ 鐘が叩かれた

    /** 拍の上なら響き、外せば鈍く止まる。動きが届くまでの分だけ、遅い方へ広い */
    void struck(ServerPlayer p) {
        long now = now(), was = struckAt.getOrDefault(p.getId(), -99L);
        if (now - was < 7) return;
        struckAt.put(p.getId(), now);
        if (self.move() == SAIGO || self.move() == HIRAKU) return;
        DaiWaza w = waza.get(self.move());
        if (w != null) {
            w.struck(p);
            return;
        }
        // 半拍の打ちも拾う。撞いている間は、撞かれる瞬間が拍になる
        boolean two = self.phase() >= 2 && (self.move() == TSUKU || self.move() == HYAKU);
        int off = Hyoushi.off(now, two ? period() / 2 : period());
        boolean on = off >= -3 && off <= 6 && sounding(now);
        Vec3 at = kane().position();
        Fx.on(self, "yasha/dai/utsu").pos(at).dir(p.position().subtract(at).multiply(1, 0, 1).normalize()).params(on ? 1 : 0, good).target(p).range(72).send();
        if (!on) {
            say("nibui", 260);
            if (self.move() == TOJI && good > 0) good--;
            return;
        }
        if (self.move() == TOJI) {
            good++;
            kane().crack(Math.max(self.phase() >= 3 ? 1 : 0, good));
            if (good >= YABURU) burst(p);
            return;
        }
        if (!returned) turnBack(p);
    }

    /** 撞く芸の途中なら、実際に撞かれる拍だけが返せる */
    private boolean sounding(long now) {
        if (self.move() != TSUKU && self.move() != HYAKU) return true;
        int half = period() / 2;
        for (int i = 0; i < fu.length(); i++) if (fu.charAt(i) != '.') {
            long d = now - (first + (long) i * half);
            if (d >= -3 && d <= 6) return true;
        }
        return false;
    }

    /** 輪が、撞いた者へ返る */
    private void turnBack(ServerPlayer by) {
        returned = true;
        waves.clear();
        Fx.on(self, "yasha/dai/kaesu").pos(kane().position()).params((float) self.distanceTo(kane())).range(72).send();
        open(72);
    }

    /** 自分の音にやられて、しばらく目を回す */
    void open(int ticks) {
        self.getNavigation().stop();
        act(HIRAKU, ticks);
        until = ticks;
        clip("dai_hiraku", 60F / ticks);
        say("hiraku", 200);
    }

    // ------------------------------------------------------------ 出会い

    @Override
    public void setting() {
        center = ground(self.position());
        self.setPos(center);
        boolean full = self.fullArrival();
        kane().go(Tsurigane.OCHIRU, full ? OCHI : 14, center, Vec3.ZERO);
        lift = false;
    }

    @Override
    public void arriving(int t) {
        boolean full = self.fullArrival();
        int fall = full ? OCHI : 14, up = full ? AGE : 26;
        if (t == 0) kane().go(Tsurigane.OCHIRU, fall, center, Vec3.ZERO);
        if (t == up) {
            clip("dai_mochiage", full ? 1 : 1.6F);
            kane().go(Tsurigane.SASAGE, full ? 46 : 28, center, Vec3.ZERO);
            lift = true;
        }
        if (full && t == up + 56) speak("deru");
    }

    @Override
    public void bowing(int t) {
        LivingEntity foe = self.getTarget();
        if (foe != null) face(foe.position(), 3);
        // 鐘を背負う間に、もう頭を下げている。上げた時には始まる
        if (t == 0) {
            kane().go(Tsurigane.MODORU, 10, self.position().add(0, Tsurigane.HOLD, 0), Vec3.ZERO);
            sound("yasha.dai.kusari", 1, 1);
            clip("dai_rei", 2.0F);
        }
        if (t == 12) speak("rei");
    }

    @Override
    public void begin(boolean struck) {
        self.getNavigation().stop();
        rest = struck ? 80 : 30;
        speak(struck ? "struck" : "begin");
        home();
    }

    /** 鐘が背に無ければ、背へ戻す */
    void home() {
        Tsurigane k = kane();
        k.trap(null);
        if (k.worn() || k.mode() == Tsurigane.MODORU || k.mode() == Tsurigane.HAZUMU) return;
        k.go(Tsurigane.MODORU, 14, k.sugata(0).at(), Vec3.ZERO);
        sound("yasha.dai.kusari", 1, 1);
    }

    // ------------------------------------------------------------ 戦う

    @Override
    public void tick(ServerPlayer foe) {
        Vec3 at = kane().rider(0);
        if (at != null) {
            self.setPos(at);
            self.setDeltaMovement(Vec3.ZERO);
            self.fallDistance = 0;
        }
        if (foe == null) return;
        switch (self.move()) {
            case TSUKU -> tsuku(foe);
            case FURU -> furu(foe);
            case FUSE -> fuse(foe);
            case TOJI -> toji(foe);
            case HIRAKU -> {
                // 返された鐘は跳ね上がって、背へ落ちてくる。前が空くので、そのまま打ち込める
                if (age == 8 && kane().struckable()) kane().go(Tsurigane.HAZUMU, 28, kane().position(), Vec3.ZERO);
                if (age == 36) sound("yasha.dai.suwaru", 1, 1.1F);
                if (age == until - 16) home();
                if (age >= until) after(between(50, 80));
            }
            case TOBU -> tobu(foe);
            case ISHI -> ishi(foe);
            case HATAKU -> hataku(foe);
            case HARA -> hara(foe);
            case HYAKU -> hyaku(foe);
            case SAIGO -> saigo(foe);
            default -> {
                DaiWaza w = waza.get(self.move());
                if (w != null) w.tick(foe);
                else free(foe);
            }
        }
    }

    void after(int wait) {
        act(0);
        home();
        returned = false;
        if (rest < 50000) rest = self.serious() ? wait * 2 / 3 : wait;
    }

    private void free(ServerPlayer foe) {
        if (stunned() || still) return;
        double d = self.distanceTo(foe);
        if (rest > 0) rest--;
        boolean busy = brain().awake() && brain().hitIn() >= 0;
        // 大技は、必ず拍の頭から始まる
        boolean head = Hyoushi.in(now(), period()) == 0;
        if (!busy && rest <= 0) {
            if (head) big(foe, d);
            else {
                face(foe.position(), 6);
                self.getNavigation().stop();
            }
            return;
        }
        if (!busy && d > 9.5) {
            face(foe.position(), 8);
            // 境内の外までは追わない。撞いて、呼ぶ
            if (off(foe.position()) > NIWA && off(self.position()) > NIWA - 5) rest = Math.min(rest, 20);
            else if (Hyoushi.in(now() + 24, period() / 2) == 0) leap(foe, foe.position());
            return;
        }
        if (!exchange(foe, 6.5)) {
            face(foe.position(), 6);
            if (off(foe.position()) < NIWA) self.getNavigation().moveTo(foe, 0.70);
            else self.getNavigation().stop();
        }
    }

    private void big(ServerPlayer foe, double d) {
        // 大技は、境内の真ん中寄りで。外れていれば、まず跳んで戻る
        if (off(self.position()) > 8) {
            Vec3 out = foe.position().subtract(self.home()).multiply(1, 0, 1);
            leap(foe, self.home().add(out.normalize().scale(Math.min(3, out.length() * 0.3))));
            return;
        }
        if (d > 12 && off(foe.position()) <= NIWA) {
            leap(foe, foe.position());
            return;
        }
        int o = d > 12 ? 0 : order++;
        switch (self.phase()) {
            case 1 -> {
                switch (o % 4) {
                    case 0 -> plant(foe);
                    case 1 -> waza.get(KOMA).start(foe);
                    case 2 -> whirl(foe);
                    default -> waza.get(KODAMA).start(foe);
                }
            }
            case 2 -> {
                // 七重塔(NANAE)は、まだ実機で確かめていない。確かめたら、ここの頭に置く
                switch (o % 7) {
                    case 0 -> waza.get(JIDAI).start(foe);
                    case 1 -> toss(foe);
                    case 2 -> plant(foe);
                    case 3 -> waza.get(KOMA).start(foe);
                    case 4 -> whirl(foe);
                    case 5 -> waza.get(KODAMA).start(foe);
                    default -> plant(foe);
                }
            }
            default -> {
                switch (o % 5) {
                    case 0 -> hug();
                    case 1 -> {
                        rest = 90;
                        speak("joya");
                        brain().tick(foe);
                        brain().begin(JOYA, 0);
                    }
                    case 2 -> toss(foe);
                    case 3 -> whirl(foe);
                    default -> plant(foe);
                }
            }
        }
    }

    /** 打ちの間を、いまの拍の（半分の）頭へ寄せる */
    @Override
    public Beat adjust(Beat b) {
        int half = period() / 2, n = Math.max(1, Math.round(b.gap() / 14F));
        long now = now(), at = now + (long) n * half;
        int off = Hyoushi.off(at, half);
        int gap = (int) (at - off - now);
        return new Beat(b.anim(), gap < 8 ? gap + half : gap, b.at(), b.kind(), b.power());
    }

    // ---- 撞く

    /** 鐘を降ろして撞く。譜の通りに、低い輪と高い輪が拍で走る */
    private void plant(ServerPlayer foe) {
        self.getNavigation().stop();
        String[] l = FU[Mth.clamp(self.phase(), 1, 3) - 1];
        fu = l[random.nextInt(l.length)];
        returned = false;
        act(TSUKU);
        first = Hyoushi.next(now(), period(), 46);
        clip("dai_orosu");
        say("tsuku", 600);
    }

    private void tsuku(ServerPlayer foe) {
        if (age < 8) face(foe.position(), 12);
        if (age == 8) {
            spot = ground(ahead(2.75));
            kane().go(Tsurigane.ORU, 12, spot, Vec3.ZERO);
        }
        if (age == 20) sound("yasha.dai.suwaru", 1, 1);
        if (age > 8) face(spot, 10);
        if (chime(spot, 9, "dai_tsuku", 1)) after(between(60, 100));
    }

    /** 譜を進める。lead tick 前に振り始め、拍で鳴らす。終わったら true */
    private boolean chime(Vec3 at, int lead, String clip, double power) {
        long now = now();
        int half = period() / 2, n = fu.length();
        for (int i = 0; i < n; i++) {
            char c = fu.charAt(i);
            if (c == '.') continue;
            long t = first + (long) i * half;
            boolean quick = i > 0 && fu.charAt(i - 1) != '.';
            if (now == t - (quick ? Math.min(lead, half - 3) : lead)) clip(clip + (c == 'H' && clip.equals("dai_tsuku") ? "_ue" : ""), quick ? (float) lead / Math.min(lead, half - 3) : 1);
            if (now == t) ring(at, c == 'H', 0.8 * power, HATE);
        }
        return now >= first + (long) (n - 1) * half + 24;
    }

    // ---- 振り回す

    /** 鎖の鐘を頭上で回す。一周が一拍。懐に入るか、頭の高さを通る時にしゃがむ。最後は頭上から打ち下ろす */
    private void whirl(ServerPlayer foe) {
        self.getNavigation().stop();
        returned = false;
        act(FURU);
        laps = self.phase() == 1 ? 4 : 5;
        chain = 1.4;
        clip("dai_furu", 28F / period());
        lap(foe, 0);
        say("furu", 600);
    }

    private void lap(ServerPlayer foe, int n) {
        Vec3 to = foe.position().subtract(self.position());
        double want = Math.atan2(to.z, to.x), was = n == 0 ? want : theta, add = Mth.wrapDegrees((want - was) * Mth.RAD_TO_DEG) * Mth.DEG_TO_RAD, r = n == 0 ? 2.4 : Mth.clamp(to.horizontalDistance(), 3.6, 8.2);
        kane().go(Tsurigane.FURU, period(), new Vec3(1, chain, add), new Vec3(r, 2.95, was));
        theta = was + add;
        chain = r;
    }

    private void furu(ServerPlayer foe) {
        int p = period(), n = age / p;
        face(foe.position(), 5);
        if (n < laps) {
            if (age % p == 0) lap(foe, n);
            if (age % p == p / 2) sound("yasha.dai.furu", 1, 1);
            if (n > 0) sweep();
            return;
        }
        if (age == laps * p) {
            // 遠心のまま、頭上から。落ちる所は、いま立っている場所
            from = kane().whirl(self.position(), p);
            spot = ground(foe.position());
            Vec3 d = spot.subtract(self.position());
            if (d.horizontalDistance() > 9) spot = ground(self.position().add(d.normalize().scale(9)));
            if (d.horizontalDistance() < 2.6) spot = ground(self.position().add(Vec3.directionFromRotation(0, self.getYRot()).scale(2.6)));
            kane().go(Tsurigane.TATAKI, p, spot, from);
            Fx.on(self, "yasha/dai/kage").pos(spot).params(p, p, 0).range(72).send();
            clip("dai_oroshi", 13F / p);
        }
        if (age == (laps + 1) * p) {
            crash(spot, 1.9, 1.5);
            ring(spot, false, 0.8, 12);
        }
        rung(foe, (laps + 1) * p);
    }

    /** 鎖の先の鐘が薙いだ者 */
    private void sweep() {
        Vec3 c0 = kane().whirl(self.position(), kane().age(-1)).subtract(self.position()), c1 = kane().whirl(self.position(), kane().age(0)).subtract(self.position());
        for (ServerPlayer p : foes()) {
            Vec3 to = p.position().subtract(self.position());
            double d = to.horizontalDistance(), r = c1.horizontalDistance();
            if (Math.abs(d - r) > 1.5 || d < 1.6 || to.y + p.getBbHeight() < 1.62 || to.y > 4.4) continue;
            double a0 = Math.atan2(c0.z, c0.x), a = Math.atan2(to.z, to.x), s = wrap(Math.atan2(c1.z, c1.x) - a0), q = wrap(a - a0), w = 0.75 / Math.max(1.5, d);
            if (q < -w || q > s + w) continue;
            hit(1.1).dir(new Vec3(-c1.z, 0, c1.x).normalize().add(to.normalize().scale(0.6)).normalize()).style(Hit.Style.HEAVY).knockback(1.3).launch(0.4).every("yasha_furu", 14).apply(p);
        }
    }

    private static double wrap(double a) {
        return Mth.wrapDegrees(a * Mth.RAD_TO_DEG) * Mth.DEG_TO_RAD;
    }

    /** 鐘が地に打ち付けられた */
    void crash(Vec3 at, double r, double power) {
        sound("yasha.dai.ochiru", 1.2F, 1);
        Fx.on(self, "yasha/dai/ochiru").pos(at).params((float) r).range(80).send();
        for (ServerPlayer p : foes()) {
            Vec3 to = p.position().subtract(at);
            if (to.horizontalDistance() < r && Math.abs(to.y) < 3) hit(power).dir(to.multiply(1, 0, 1).add(0, 0.01, 0).normalize()).from(at).style(Hit.Style.HEAVY).knockback(1.1).launch(0.4).apply(p);
        }
    }

    /** 落とした鐘は、しばらくそこに座っている。拍に合わせて叩けば返る。誰も叩かなければ、鎖を手繰って戻す */
    private void rung(ServerPlayer foe, int landed) {
        int t = age - landed;
        if (t < 0) return;
        if (t > 10) face(foe.position(), 4);
        if (t == 34) clip("dai_hiku");
        if (t >= period() * 3) after(between(60, 100));
    }

    // ---- 伏せる

    /** 鐘を天へ放る。影が追い、止まり、拍で落ちてくる。当たれば中に閉じ込められる */
    private void toss(ServerPlayer foe) {
        self.getNavigation().stop();
        returned = caught = false;
        act(FUSE);
        land = Hyoushi.next(now(), period(), 78);
        spot = foe.position();
        clip("dai_nageru");
        say("fuse", 500);
        Fx.on(self, "yasha/dai/kage").pos(spot).params((float) (land - now()), period() * 0.75F, 1).target(foe).range(80).send();
    }

    private void fuse(ServerPlayer foe) {
        int left = (int) (land - now()), lock = Math.round(period() * 0.75F);
        face(foe.position(), 5);
        if (age == 12) {
            kane().go(Tsurigane.AGARU, 20, Vec3.ZERO, Vec3.ZERO);
            sound("yasha.dai.nageru", 1, 1);
        }
        if (left > lock) spot = ground(foe.position());
        if (left == 11) kane().go(Tsurigane.OCHIRU, 11, spot, Vec3.ZERO);
        if (left == 0) {
            ServerPlayer in = null;
            for (ServerPlayer p : foes()) if (p.position().subtract(spot).horizontalDistance() < 1.15 && Math.abs(p.getY() - spot.y) < 1.6) in = p;
            if (in != null) {
                sound("yasha.dai.ochiru", 1.2F, 1);
                Fx.on(self, "yasha/dai/ochiru").pos(spot).params(1.4F).range(80).send();
                shut(in);
                return;
            }
            crash(spot, 2.2, 1.0);
            ring(spot, false, 0.9, HATE);
        }
        if (left < 0) {
            if (left == -8 && chance(0.7)) speak("hazure");
            rung(foe, (int) (age + left));
        }
    }

    /** 閉じ込めた。中の者が拍で三度打てば、鐘は弾け飛ぶ。大鐘坊は外から二拍に一度撞く */
    private void shut(ServerPlayer in) {
        caught = true;
        good = 0;
        kane().trap(in);
        kane().crack(self.phase() >= 3 ? 1 : 0);
        in.teleportTo(spot.x, in.getY(), spot.z);
        act(TOJI);
        end = Hyoushi.next(now(), period(), 1) + period() * 9L;
        speak("toji");
    }

    private void toji(ServerPlayer foe) {
        ServerPlayer in = kane().victim() instanceof ServerPlayer p && p.isAlive() ? p : null;
        long now = now();
        if (in == null || now >= end) {
            // 数え切れなかった。持ち上げてやる
            if (in != null) say("dase", 200);
            kane().crack(self.phase() >= 3 ? 1 : 0);
            after(between(70, 100));
            return;
        }
        if (in.position().subtract(spot).horizontalDistance() > 0.9) in.teleportTo(spot.x, in.getY(), spot.z);
        face(spot, 10);
        Vec3 to = spot.subtract(self.position()).multiply(1, 0, 1);
        if (to.length() > 3.1) self.getNavigation().moveTo(spot.x, spot.y, spot.z, 0.85);
        else self.getNavigation().stop();
        // 中の者の素手や刃は、狙いがどこを向いていても内壁に当たる
        Long s = swungAt.get(in.getId());
        if (s != null && s == now - 3) struck(in);
        if (self.move() != TOJI) return;
        int p = period(), k = (int) ((end - now) / p);
        if (age > 30 && to.length() < 4 && k % 2 == 1) {
            int i = Hyoushi.in(now, p);
            if (i == p - 9) clip("dai_tsuku");
            if (i == 0 && lift) {
                Fx.on(self, "yasha/dai/uchi").pos(spot).range(64).send();
                if (now - struckAt.getOrDefault(in.getId(), -99L) > 7) hit(0.55).dir(new Vec3(0, 1, 0)).from(self.position()).style(Hit.Style.NONE).knockback(0).apply(in);
            }
            lift = i >= p - 9 || i == 0 && lift;
        } else lift = Hyoushi.in(now, p) == p - 1 && lift;
    }

    private void burst(ServerPlayer by) {
        kane().trap(null);
        kane().crack(self.phase() >= 3 ? 1 : 0);
        kane().go(Tsurigane.HAZUMU, 30, spot, Vec3.ZERO);
        Fx.on(self, "yasha/dai/hajikeru").pos(spot).range(80).send();
        speak("yabure");
        open(70);
    }

    // ---- 跳ぶ

    /** 遠い相手へ、山がひと跳び。着地は拍（か半拍）の頭 */
    private void leap(ServerPlayer foe, Vec3 to) {
        self.getNavigation().stop();
        act(TOBU);
        clip("dai_tobu");
        from = self.position();
        Vec3 d = to.subtract(from).multiply(1, 0, 1);
        double far = Math.min(20, Math.max(0, d.length() - (to.equals(foe.position()) ? 3.0 : 0)));
        spot = ground(from.add(d.normalize().scale(far)));
        Vec3 out = spot.subtract(self.home()).multiply(1, 0, 1);
        if (out.length() > NIWA - 2) spot = ground(self.home().add(out.normalize().scale(NIWA - 2)));
        Fx.on(self, "yasha/dai/kage").pos(spot).params(24, 24, 0).range(72).send();
    }

    private void tobu(ServerPlayer foe) {
        if (age < 10) face(spot.distanceToSqr(self.position()) > 1 ? spot : foe.position(), 14);
        if (age == 10) kane().carry(from, spot, 4.6, 14);
        if (age == 24) {
            sound("yasha.dai.shiko", 1.3F, 1);
            crash(spot, 2.2, 1.0);
            ring(spot, false, 0.7, 9);
        }
        if (age >= 46) {
            act(0);
            rest = Math.min(rest, 60);
        }
    }

    // ------------------------------------------------------------ 身のこなし

    /** 山は受ける。かわすのは稀で、その代わり、不意に跳ぶ */
    private static final Migaru.Kuse[] KUSE = {new Migaru.Kuse(0.2, 0, 1, 1.4, 0, 2, true, 110, 170), new Migaru.Kuse(0.2, 0, 1, 1.8, 0, 2.4, true, 90, 140), new Migaru.Kuse(0.3, 0, 1.4, 2.2, 0, 3, true, 70, 110)};

    @Override
    protected Migaru.Kuse kuse() {
        return KUSE[Mth.clamp(self.phase(), 1, 3) - 1];
    }

    @Override
    protected double arena() {
        return NIWA - 1.5;
    }

    /** 芸の拍が迫っている時は、拍を待つ */
    @Override
    protected boolean restless() {
        return !still && rest > 26;
    }

    @Override
    public boolean open() {
        DaiWaza w = waza.get(self.move());
        return self.move() == HIRAKU || self.move() == ISHI && age > 16 || self.move() == HATAKU && age > 24 || w != null && w.open();
    }

    @Override
    protected boolean kaeshi(ServerPlayer foe, Migaru.How how) {
        if (still && self.level().getGameTime() - self.moveAt() > 60) return false;
        double d = self.distanceTo(foe);
        if (how == Migaru.How.TOBI) leap(foe, foe.position());
        else if (how == Migaru.How.HAJIKI || d > 4.2) gaeshi(HARA);
        else gaeshi(d < 3.2 && random.nextInt(5) < 2 ? ISHI : random.nextBoolean() ? HATAKU : HARA);
        return true;
    }

    /** 逃げる者へは、山が跳ぶ */
    @Override
    protected boolean ranged(ServerPlayer foe) {
        if (off(foe.position()) > NIWA) return false;
        // 三度に一度は、跳ばずに呑む
        if (rest < 200 && rest > 40 && random.nextInt(3) == 0) waza.get(KODAMA).start(foe);
        else leap(foe, foe.position());
        return true;
    }

    @Override
    public void finished(LivingEntity by) {
        say("struck", 100);
        after(50);
    }

    private void gaeshi(int n) {
        self.getNavigation().stop();
        act(n);
        clip(n == ISHI ? "dai_ishiatama" : n == HATAKU ? "dai_hataku" : "dai_haratsuzumi");
        Fx.on(self, "yasha/dai/gaeshi").pos(self.position()).params(n).range(56).send();
    }

    /** 石頭。のけぞって、額が光ったら、落ちてくる。弾けば、自分の頭が鳴る */
    private void ishi(ServerPlayer foe) {
        if (age < 9) face(foe.position(), 12);
        if (age == 11) {
            Vec3 f = Vec3.directionFromRotation(0, self.getYRot()), at = self.position().add(f.scale(1.7));
            for (ServerPlayer p : foes()) {
                if (p.position().subtract(at).horizontalDistance() > 1.9 || Math.abs(p.getY() - self.getY()) > 2.4) continue;
                hit(1.15).dir(f).style(Hit.Style.HEAVY).knockback(1.1).launch(0.2).then((e, r) -> {
                    if (r.guard() == Guard.Result.PARRIED && self.move() == ISHI) open(52);
                }).apply(p);
            }
        }
        if (age >= 34) after(Math.max(rest, 30));
    }

    /** 鐘ばたき。背の鐘ごと、頭の高さを一回りする。しゃがめば頭の上を過ぎる */
    private void hataku(ServerPlayer foe) {
        if (age < 8) face(foe.position(), 10);
        if (age == 10) sound("yasha.dai.furu", 1, 1.2F);
        if (age >= 11 && age <= 17) for (ServerPlayer p : foes()) {
            Vec3 d = p.position().subtract(self.position());
            if (d.horizontalDistance() > 3.7 || d.y > 2.2 || d.y + p.getBbHeight() < 1.62) continue;
            hit(1.0).dir(d.multiply(1, 0, 1).normalize()).style(Hit.Style.HEAVY).knockback(1.5).launch(0.22).every("yasha_hataku", 20).then((e, r) -> {
                if (r.guard() == Guard.Result.PARRIED && self.move() == HATAKU) open(46);
            }).apply(p);
        }
        if (age >= 40) after(Math.max(rest, 30));
    }

    /** 腹鼓。二つ打つ。低い輪が二つ、間を空けて走る */
    private void hara(ServerPlayer foe) {
        if (age < 10) face(foe.position(), 8);
        if (age == 10 || age == 19) ring(self.position(), false, 0.8, 10);
        if (age >= 36) after(Math.max(rest, 24));
    }

    // ---- 百八

    /** 鐘を抱え、額で撞き続ける。低い輪と高い輪が途切れずに来る。撞き終えると、息が切れる */
    private void hug() {
        self.getNavigation().stop();
        returned = false;
        fu = HYAKU_FU;
        act(HYAKU);
        first = Hyoushi.next(now(), period(), 50);
        kane().go(Tsurigane.KAKAE, 1, self.position(), Vec3.ZERO);
        sound("yasha.dai.kusari", 1, 1);
        clip("dai_kakae");
        speak("hyaku");
    }

    private void hyaku(ServerPlayer foe) {
        if (age < 40) face(foe.position(), 3);
        if (chime(ahead(1.55), 6, "dai_zuchi", 0.85)) {
            say("iki", 100);
            open(90);
        }
    }

    // ---- 最後の一打

    /** 体力が尽きても、百八つ目が残っている。太鼓は四つで消える。数えて、八つ目に合わせて打つ（弾いてもよい） */
    @Override
    public boolean yields(LivingEntity by) {
        if (self.move() == SAIGO) return false;
        if (tries >= 2 || still) return true;
        tries++;
        self.getNavigation().stop();
        waves.clear();
        kane().trap(null);
        kane().crack(2);
        landed = matched = false;
        act(SAIGO);
        first = Hyoushi.next(now(), Hyoushi.SAIGO, 84);
        kane().go(Tsurigane.SASAGE, SASAGE, Vec3.ZERO, Vec3.ZERO);
        clip("dai_sasage");
        sound("yasha.dai.kusari", 1, 1);
        return false;
    }

    private void saigo(ServerPlayer foe) {
        long now = now(), strike = first + (long) Hyoushi.SAIGO * UTSU;
        int t = (int) (now - strike);
        if (age == 6) {
            Vec3 d = self.position().subtract(foe.position()).multiply(1, 0, 1);
            d = d.lengthSqr() < 0.01 ? Vec3.directionFromRotation(0, self.getYRot()).scale(-1) : d.normalize();
            from = self.position();
            spot = ground(foe.position().add(d.scale(3.7)));
        }
        if (age > 6 && age <= 22) {
            // のしのしと、三歩半の所へ
            Vec3 p = from.lerp(spot, (age - 6) / 16.0);
            self.setPos(p.x, ground(p).y, p.z);
            self.setDeltaMovement(Vec3.ZERO);
        }
        if (t < -10) face(foe.position(), 6);
        if (age == 40) speak("saigo");
        if (t == -8) {
            Vec3 d = foe.position().subtract(self.position()).multiply(1, 0, 1);
            center = ground(self.position().add(d.normalize().scale(Mth.clamp(d.length(), 2.4, 4.4))));
            clip("dai_saigo");
            kane().go(Tsurigane.NAGU, 8, center, Vec3.ZERO);
        }
        if (t >= -4 && t <= 4 && !matched && !landed) for (ServerPlayer p : foes()) {
            Long s = swungAt.get(p.getId());
            if (s != null && s >= strike - 7 && p.distanceTo(self) < 7) matched = true;
        }
        if (t == 0) {
            sound("yasha.dai.saigo", 1.3F, 1);
            Fx.on(self, "yasha/dai/saigo").pos(center).params(matched ? 1 : 0).range(90).send();
        }
        if (t == 4 && !matched) for (ServerPlayer p : foes()) {
            Vec3 to = p.position().subtract(center);
            if (to.horizontalDistance() > 5 || Math.abs(to.y) > 4) continue;
            hit(1.7).dir(to.multiply(1, 0, 1).add(0, 0.01, 0).normalize()).from(self.position()).style(Hit.Style.HEAVY).knockback(1.4).launch(0.5).then((e, r) -> {
                if (r.guard() == Guard.Result.PARRIED) matched = true;
                else if (r.landed()) landed = true;
            }).apply(p);
        }
        if (t == 6 && matched) {
            // 二つの音が重なり、鐘が割れる
            kane().go(Tsurigane.WARETA, 1, center, Vec3.ZERO);
            Fx.on(self, "yasha/dai/wareru").pos(center).range(90).send();
        }
        if (t == 16 && matched) self.concede(foe);
        if (t == 18 && !matched) {
            speak("mada");
            self.setHealth(self.getHealth() + self.getMaxHealth() * 0.09F);
            kane().crack(2);
        }
        if (t >= 34 && !matched) after(70);
    }

    // ------------------------------------------------------------ 傷と崩れ

    @Override
    public float hurt(DamageSource source, float amount) {
        return switch (self.move()) {
            case SAIGO -> 0;
            case HIRAKU -> amount * 1.5F;
            default -> waza.containsKey(self.move()) ? waza.get(self.move()).hurt(source, amount) : amount;
        };
    }

    @Override
    public boolean act(Clash.Act act, Quarter q) {
        if (act == Clash.Act.COLLAPSE) {
            clip("dai_hiraku");
            return true;
        }
        return false;
    }

    // ------------------------------------------------------------ 段

    @Override
    public void shifting(int to, int t) {
        if (t == 0) {
            waves.clear();
            kane().trap(null);
            if (to == 2) {
                home();
                clip("dai_shiko");
            } else {
                clip("dai_wari");
                kane().go(Tsurigane.KAKAE, 1, self.position(), Vec3.ZERO);
            }
        }
        if (to == 2 && t == 26) speak("shift2");
        if (to == 3) {
            if (t == 28) {
                kane().crack(1);
                sound("yasha.dai.wari", 1.3F, 1);
                ring(ahead(1.55), false, 0, HATE);
            }
            if (t == 52) speak("shift3");
            if (t == 62) home();
            if (t == 78) clip("dai_warau");
        }
    }

    @Override
    public void phase(int n) {
        rest = 10;
        order = 0;
    }

    @Override
    public void farewell(int t) {
        LivingEntity foe = self.getTarget();
        if (foe != null && t < 60) face(foe.position(), 4);
        if (t == 0) {
            waves.clear();
            kane().trap(null);
            if (kane().mode() != Tsurigane.WARETA) kane().go(Tsurigane.WARETA, 1, kane().position(), Vec3.ZERO);
        }
        if (t == 20) clip("dai_suwaru");
        if (t == 74) speak("wakare1");
        if (t == 134) speak("wakare2");
    }

    @Override
    public void leaving(int t) {
        if (t == 0) {
            waves.clear();
            home();
        }
        if (t == 6) clip("dai_warau");
    }

    // ------------------------------------------------------------ 生きている

    @Override
    public void taunted(ServerPlayer by) {
        if (say("taunt", 400)) rest = Math.min(rest, 20);
    }

    @Override
    public void healed(ServerPlayer by, float amount) {
        if (say("heal", 500)) rest = Math.min(rest, 30);
    }

    @Override
    public void cast(ServerPlayer by, Jutsu jutsu) {
        say("cast", 900);
    }

    @Override
    public void felled(ServerPlayer who) {
        speak("felled");
    }

    /** 0=ただ立って待つ 1=撞く 2=振り回す 3=伏せる 4=跳ぶ 5=百八 6=最後の一打 7=目を回す 21=石頭 22=鐘ばたき 23=腹鼓 31=独楽鐘 32=木霊呑み 33=地太鼓 34=七重塔 35=鯨音 60〜91=身のこなし 10〜=その段の n-10 番目の型 */
    @Override
    public void cue(int n) {
        LivingEntity foe = self.getTarget();
        rest = 100000;
        still = n == 0 || n >= 60;
        if (!(foe instanceof ServerPlayer p) || migaruCue(n)) return;
        switch (n) {
            case 0 -> act(0);
            case 1 -> plant(p);
            case 2 -> whirl(p);
            case 3 -> toss(p);
            case 4 -> leap(p, p.position());
            case 5 -> hug();
            case 6 -> {
                tries = 0;
                yields(p);
            }
            case 7 -> open(62);
            case 21, 22, 23 -> gaeshi(n);
            case 31, 32, 33, 34, 35 -> waza.get(n - 20).start(p);
            default -> {
                act(0);
                List<Pattern> l = rank(self.phase()).patterns();
                if (n < 10) return;
                brain().tick(p);
                brain().begin(l.get(Math.min(l.size() - 1, n - 10)), 0);
            }
        }
    }
}
