package dev.kiso.ninkai.entity.yasha.nana;

import dev.kiso.ninkai.combat.Guard;
import dev.kiso.ninkai.combat.Hit;
import dev.kiso.ninkai.combat.NkDamage;
import dev.kiso.ninkai.combat.clash.Beat;
import dev.kiso.ninkai.combat.clash.Beat.Kind;
import dev.kiso.ninkai.combat.clash.Clash;
import dev.kiso.ninkai.combat.clash.Pattern;
import dev.kiso.ninkai.combat.clash.Quarter;
import dev.kiso.ninkai.combat.clash.Rank;
import dev.kiso.ninkai.entity.yasha.Enmoku;
import dev.kiso.ninkai.entity.yasha.Migaru;
import dev.kiso.ninkai.entity.yasha.Yasha;
import dev.kiso.ninkai.jutsu.Jutsu;
import dev.kiso.ninkai.jutsu.School;
import dev.kiso.ninkai.keshin.Keshin;
import dev.kiso.ninkai.keshin.KeshinLogic;
import java.util.EnumMap;
import java.util.Map;
import javax.annotation.Nullable;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

/**
 * 名無の戦い。試されるのは「自分の癖」。
 * <ul>
 * <li>人の応え方（{@link Narai}）を七つに分けて見ている。同じ応えばかり使うと、その星が消えて「見取られ」、もう通じない
 * <li>星が消えると、その応えを狩る一手（映し返し {@link NanaWaza#UTSUSHI}）が来る。別の応えで返せば「知らない」。長い隙が開き、星が戻る
 * <li>一の段は水鏡。映った姿が先に動く。二の段は星消しの闇。三の段は、化身・北辰
 * <li>体力が尽きると、面に罅が入り、相手の鏡になる。礼をすれば、礼を返して終わる
 * </ul>
 */
public final class NanaShibai extends Enmoku {
    /** 芸の番号。見せる側と揃える（{@link NanaWaza} の 10〜30 も） */
    public static final int SHIRANU = 2, MITORU = 3, MANERU = 5, KAGAMINI = 6;
    /** 「知らない」の隙・見取る所作・真似る */
    public static final int SHIRANU_NAGASA = 78, MITORU_NAGASA = 30, MANERU_NAGASA = 34;
    /** 最後: 面に罅が入る・一言目・二言目・三言目・待ちくたびれて先に礼をする・礼の長さ */
    public static final int KAGA_WARE = 18, KAGA_1 = 60, KAGA_2 = 118, KAGA_3 = 186, KAGA_MATSU = 1300, KAGA_REI = 46;

    private static final Quarter RU = Quarter.RIGHT_UP, RD = Quarter.RIGHT_DOWN, LU = Quarter.LEFT_UP, LD = Quarter.LEFT_DOWN;

    private static Beat b(String anim, int gap, Quarter at, double power) {
        return Beat.of("nana_" + anim, gap, at, power);
    }

    private static Beat b(String anim, int gap, Quarter at, double power, Kind kind) {
        return Beat.of("nana_" + anim, gap, at, power, kind);
    }

    /** 逆手の短い直刀と、足と、肘。無駄が無い */
    private static final Pattern[] KATA = {
        Pattern.of("nana_a", b("kesa", 16, RU, 0.8), b("gyaku", 11, LU, 0.8), b("mawari", 18, RU, 1.2)),
        Pattern.of("nana_b", b("hiji", 13, LU, 0.6), b("kesa", 9, RU, 0.7), b("ashi", 18, RD, 0.8, Kind.SWEEP), b("otoshi", 19, RU, 1.3)),
        Pattern.of("nana_c", b("tsuki", 17, RU, 0.8, Kind.THRUST), b("age", 11, LD, 0.7), b("gyaku", 12, LU, 0.8), b("keri", 17, RU, 1.2)),
        Pattern.of("nana_d", b("age", 15, LD, 0.7), b("otoshi", 14, RU, 1.0), b("tsukami", 24, RU, 0.9, Kind.GRAB)),
        Pattern.of("nana_e", b("kesa", 14, RU, 0.6), b("gyaku", 8, LU, 0.6), b("kesa", 8, RU, 0.6), b("gyaku", 8, LU, 0.6), b("tsuki", 20, RU, 1.2, Kind.THRUST)),
        Pattern.of("nana_f", b("ashi", 17, RD, 0.7, Kind.SWEEP), b("keri", 13, RU, 0.9), b("ashi", 16, RD, 0.7, Kind.SWEEP), b("mawari", 15, RU, 1.2)),
        Pattern.of("nana_g", b("mawari", 22, RU, 1.1), b("hiji", 9, LU, 0.6), b("tsuki", 13, RU, 0.9, Kind.THRUST), b("gyaku", 13, LU, 0.9)),
        Pattern.of("nana_h", b("otoshi", 26, RU, 1.5), b("age", 9, LD, 0.7), b("kesa", 18, RU, 1.0)),
        Pattern.of("nana_i", b("keri", 15, RU, 0.8), b("tsukami", 21, RU, 0.9, Kind.GRAB), b("otoshi", 17, RU, 1.2))};
    private static final Rank[] RANK = {Rank.BOSS.with(KATA).pace(1), Rank.BOSS.with(KATA).pace(0.92F), Rank.BOSS.with(KATA).pace(0.86F)};
    private static final int[][] JUN = {{NanaWaza.KAGAMI, NanaWaza.IN, NanaWaza.MINAMO, NanaWaza.KAGAMI, NanaWaza.MINAMO, NanaWaza.IN},
        {NanaWaza.HOSHIKESHI, NanaWaza.KAGE, NanaWaza.NOBORI, NanaWaza.NANATSU, NanaWaza.KAGE, NanaWaza.MINAMO, NanaWaza.IN, NanaWaza.KAGE, NanaWaza.KAGAMI},
        {NanaWaza.HOSHIKUMI, NanaWaza.YORU, NanaWaza.AMAMAWARI, NanaWaza.KAGE, NanaWaza.NANATACHI, NanaWaza.YORU, NanaWaza.NOBORI, NanaWaza.IN}};
    /** 性分: 何でもする。背後取りと瞬歩が多い */
    private static final Migaru.Kuse[] KUSE = {new Migaru.Kuse(4, 2, 2, 0.6, 2, 0.3, false, 100, 160), new Migaru.Kuse(4, 3, 3, 1, 3, 0.6, false, 70, 120), new Migaru.Kuse(4, 4, 3, 1.4, 3, 1, false, 60, 100)};

    private final NanaWaza waza;
    final Narai.Mitori mitori = new Narai.Mitori();
    final Narai.Kokoroe kokoroe = new Narai.Kokoroe();
    private boolean nuki, kagamita;
    private int wareme, kizanda = -1;
    /** 映し返しまでの間 */
    private int utsusu = 60;
    /** 次に見取る習い（芸の合間に、所作をする） */
    @Nullable private Narai miru;
    private int utareIn = -1;
    private boolean utareta;
    /** 相手がこの戦いで使った術の系統 */
    private final Map<School, Integer> jutsu = new EnumMap<>(School.class);
    private int rei = -1, shagami;
    private Vec3 was = Vec3.ZERO, hayasa = Vec3.ZERO;
    private int sutta, side = 1, jikan;

    public NanaShibai(Yasha self) {
        super(self);
        waza = new NanaWaza(this);
    }

    // ------------------------------------------------------------ 刻む

    /** 星と刀と面の様子を、手持ちの刀へ。変わった時だけ配られる */
    private void kizamu() {
        Nana.Sugata s = new Nana.Sugata(mitori.pack(), nuki, wareme);
        if (s.hashCode() == kizanda) return;
        kizanda = s.hashCode();
        self.setItemSlot(EquipmentSlot.MAINHAND, s.stack());
    }

    void nuku(boolean on) {
        nuki = on;
        kizamu();
    }

    /** 相手がこのところ、一tick にどれだけ動いているか */
    Vec3 hayasa() {
        return hayasa;
    }

    /** 相手の得意な系統。分からなければ、まだ使われていない物の中から */
    School tokui() {
        School best = null;
        int n = 0;
        for (var e : jutsu.entrySet()) if (e.getValue() > n) {
            n = e.getValue();
            best = e.getKey();
        }
        School[] go = {School.KATON, School.SUITON, School.FUTON, School.RAITON, School.DOTON};
        for (School s : go) if (s == best) return chance(0.7) ? s : go[random.nextInt(5)];
        return go[random.nextInt(5)];
    }

    // ------------------------------------------------------------ 習い

    /** 使った応えを数える。見取られたら、星が消える */
    void tsukau(ServerPlayer p, Narai n, double k) {
        if (still || self.scene() != Yasha.Scene.FIGHT || self.move() == KAGAMINI) return;
        if (!mitori.tsukau(n, (float) k) || mitori.kazu() >= Mth.clamp(self.phase(), 1, 3)) {
            kizamu();
            return;
        }
        mitori.kesu(n);
        miru = n;
        utsusu = 50;
        fx("yasha/nana/kieru").target(p).params(n.ordinal()).send();
        sound("yasha.nana.kieru", 1, 1 - 0.04F * n.ordinal());
        kizamu();
    }

    /** 知らない応えだった。立ち尽くす */
    void shiranu(LivingEntity by, @Nullable Narai n) {
        waza.cancel();
        if (n != null) mitori.okosu(n);
        else mitori.okosu();
        kizamu();
        act(SHIRANU, n == null ? -1 : n.ordinal());
        clip("nana_shiranu");
        fx("yasha/nana/shiranu").target(by).params(n == null ? -1 : n.ordinal()).send();
        sound("yasha.nana.shiranu", 1, 1);
        say("shiranu", 160);
        self.setHealth(self.getHealth() - self.getMaxHealth() * 0.012F);
        utsusu = 150;
    }

    /** 当たるはずの時。何で応えたかを見て、数える */
    @Nullable
    Narai kotae(ServerPlayer p) {
        Narai n = kokoroe.kotae(p);
        if (n != null && n != Narai.HAJIKU && n != Narai.UKERU) tsukau(p, n, 1);
        return n;
    }

    @Override
    public void answered(ServerPlayer p, Hit hit, Hit.Result r) {
        utareta = true;
        if (r.guard() == Guard.Result.PARRIED) {
            kokoroe.kizamu(p, Narai.HAJIKU);
            tsukau(p, Narai.HAJIKU, 1);
        } else if (r.guard() == Guard.Result.BLOCKED) {
            kokoroe.kizamu(p, Narai.UKERU);
            tsukau(p, Narai.UKERU, 1);
        }
    }

    // ------------------------------------------------------------ 打ち合いの体

    @Override
    public Rank rank(int phase) {
        return RANK[Mth.clamp(phase, 1, 3) - 1];
    }

    @Override
    public double reach() {
        return 3.4;
    }

    @Override
    protected int[] jun(int phase) {
        return JUN[phase - 1];
    }

    @Override
    protected Migaru.Kuse kuse() {
        return KUSE[Mth.clamp(self.phase(), 1, 3) - 1];
    }

    @Override
    protected boolean restless() {
        return !still;
    }

    @Override
    protected double arena() {
        return Nana.BA;
    }

    @Override
    public boolean open() {
        int m = self.move();
        return m == SHIRANU || waza.open();
    }

    @Override
    public boolean hides(ServerPlayer p) {
        return self.move() == KAGAMINI;
    }

    @Override
    protected boolean kaeshi(ServerPlayer foe, Migaru.How how) {
        waza.begin(how == Migaru.How.TOBI || distance(foe) > 6 ? NanaWaza.KUNAI : NanaWaza.KAWARI, foe);
        return true;
    }

    @Override
    protected boolean ranged(ServerPlayer foe) {
        waza.begin(chance(0.5) ? NanaWaza.MIZUKIRI : NanaWaza.KUNAI, foe);
        return true;
    }

    private double distance(LivingEntity e) {
        return self.distanceTo(e);
    }

    /** 見取った習いに合わせて、打ちが変わる。弾きには間をずらし、受けには突き、滑りには踏み込みで */
    @Override
    public Beat adjust(Beat b) {
        if (mitori.shiru(Narai.UKERU) && b.kind() == Kind.NORMAL && chance(0.45)) return b("tsuki", b.gap() + 2, RU, b.power(), Kind.THRUST);
        if (mitori.shiru(Narai.HAJIKU) && chance(0.5)) return new Beat(b.anim(), b.gap() + between(5, 11), b.at(), b.kind(), b.power());
        return b;
    }

    @Override
    public boolean swing(Beat b, int hitIn) {
        utareta = false;
        // 映った姿が、先に振る
        fx("yasha/nana/saki").params(hitIn, Nana.uchi(b.anim())).send();
        return false;
    }

    @Override
    public boolean act(Clash.Act act, Quarter q) {
        if (act != Clash.Act.COLLAPSE) return false;
        clip("nana_kuzure");
        return true;
    }

    // ------------------------------------------------------------ 出会い

    @Override
    public void setting() {
        center = self.position();
        KeshinLogic.hide(self);
    }

    /** 誰もいない水に、逆さの旅人だけが歩いてくる。真ん中で止まると、その上に体が在る */
    @Override
    public void arriving(int t) {
        boolean full = self.fullArrival();
        int aruku = full ? 150 : 34;
        walkIn(t, aruku, full ? 0.075 : 0.12);
        if (t == 0) clip("nana_aruku");
        if (t == aruku) clip("nana_tatsu");
        if (full && t == 206) speak("arrive1");
        if (full && t == 250) speak("arrive2");
        LivingEntity foe = self.getTarget();
        if (foe != null && t > aruku) face(foe.position(), 4);
    }

    @Override
    public void bowing(int t) {
        LivingEntity foe = self.getTarget();
        if (foe != null) face(foe.position(), 4);
        if (t == 0) clip("nana_rei");
        if (t == 8) speak("rei");
        if (t == 40) clip("nana_nuku");
        if (t == 47) {
            nuku(true);
            sound("yasha.nana.nuku", 1, 1);
        }
    }

    @Override
    public void begin(boolean struck) {
        self.getNavigation().stop();
        nuku(true);
        rest = struck ? 150 : 190;
        speak(struck ? "struck" : "begin");
    }

    // ------------------------------------------------------------ 戦う

    @Override
    public void tick(ServerPlayer foe) {
        if (foe == null) return;
        kokoroe.susumu();
        for (ServerPlayer p : foes()) kokoroe.miru(p, uki(p));
        Vec3 v = foe.position().subtract(was).multiply(1, 0, 1);
        was = foe.position();
        hayasa = v.lengthSqr() > 9 ? Vec3.ZERO : hayasa.scale(0.6).add(v.scale(0.4));
        mitori.tick();
        if (age % 10 == 0) kizamu();
        yokeru(foe);
        int m = self.move();
        // 三の段の間、北辰はいつも背に居る。七太刀で退いた後は、また天から下りてくる
        if (self.phase() >= 3 && m != SHIRANU && m != KAGAMINI && m != NanaWaza.NANATACHI) KeshinLogic.show(self, Keshin.HOKUSHIN, KeshinLogic.OPEN_SHORT);
        if (NanaWaza.is(m)) {
            waza.tick(foe);
            return;
        }
        switch (m) {
            case SHIRANU -> {
                if (age >= SHIRANU_NAGASA) back(24);
            }
            case MITORU -> {
                face(foe.position(), 10);
                if (age >= MITORU_NAGASA) back(10);
            }
            case MANERU -> {
                face(foe.position(), 8);
                if (age >= MANERU_NAGASA) act(0);
            }
            case KAGAMINI -> kagamini(foe);
            default -> free(foe);
        }
    }

    /** 打ち合いの一打を、当てられずにやり過ごした。どうやってかを見ている */
    private void yokeru(ServerPlayer foe) {
        int in = brain().awake() ? brain().hitIn() : -1;
        if (utareIn >= 0 && utareIn <= 1 && in != utareIn && !utareta && distance(foe) < 7) kotae(foe);
        utareIn = in;
    }

    private void free(ServerPlayer foe) {
        if (stunned() || still) return;
        if (miru != null && !busy()) {
            Narai n = miru;
            miru = null;
            leaveExchange();
            act(MITORU, n.ordinal());
            clip("nana_mitoru");
            speak("mita." + n.id);
            return;
        }
        if (utsusu > 0) utsusu--;
        else if (!busy()) {
            Narai n = mitori.furui();
            if (n != null) {
                utsusu = 130;
                waza.begin(NanaWaza.UTSUSHI + n.ordinal(), foe);
                return;
            }
        }
        // 見取った瞬歩には先に回り、見取った跳びには空で追いつく
        if (mitori.shiru(Narai.SHUNPO) && kokoroe.kara(foe, Narai.SHUNPO) == 3 && distance(foe) > 3 && chance(0.4)) {
            waza.begin(NanaWaza.KAWARI, foe);
            return;
        }
        if (mitori.shiru(Narai.TOBU) && uki(foe) > 0.9 && distance(foe) > 3 && distance(foe) < 9 && chance(0.12)) {
            migaru.kick(foe, way(foe));
            return;
        }
        if (next(foe)) return;
        if (exchange(foe, brain().awake() ? 5.2 : 4.0)) return;
        self.getNavigation().stop();
        face(foe.position(), 12);
        double d = distance(foe);
        Vec3 w = way(foe);
        if (d > 3.4) drift(w.scale(d > 9 ? 0.34 : 0.21));
        else if (++jikan % 70 < 44 && !drift(Nana.migi(w).scale(0.09 * side))) side = -side;
    }

    @Override
    protected void perform(int m, ServerPlayer foe) {
        waza.begin(m, foe);
    }

    // ------------------------------------------------------------ 最後

    /** 面に罅が入る。もう構えも技も無い。相手のすることを、するだけ */
    @Override
    public boolean yields(LivingEntity by) {
        if (self.move() == KAGAMINI) return false;
        if (kagamita || still) return true;
        kagamita = true;
        waza.cancel();
        KeshinLogic.hide(self);
        self.setNoGravity(false);
        self.getNavigation().stop();
        mitori.okosu();
        rei = -1;
        shagami = 0;
        act(KAGAMINI);
        clip("nana_kuzure");
        return false;
    }

    private void kagamini(ServerPlayer foe) {
        face(foe.position(), 14);
        if (age == KAGA_WARE) {
            wareme = 2;
            kizamu();
            sound("yasha.nana.wareru", 1, 1);
            fx("yasha/nana/wareru").params(1).send();
        }
        if (age == 40) {
            clip("nana_tatsu");
            // 鏡の向こうに立つ
            Vec3 p = stand(foe.position().add(way(foe.position(), self.position()).scale(4.2)));
            if (p != null) self.teleportTo(p.x, p.y, p.z);
            fx("yasha/nana/kagamini").pos(self.position().lerp(foe.position(), 0.5)).dir(way(foe)).send();
        }
        if (age == KAGA_1) speak("saigo1");
        if (age == KAGA_2) speak("saigo2");
        if (age == KAGA_3) speak("saigo3");
        if (rei >= 0) {
            if (++rei >= KAGA_REI) self.concede(foe);
            return;
        }
        if (age < KAGA_2) return;
        shagami = foe.isCrouching() && hayasa.length() < 0.06 ? shagami + 1 : 0;
        if (age > KAGA_3 && age % 300 == 0) speak("matsu");
        if (shagami == 12 || age >= KAGA_MATSU) {
            rei = 0;
            clip("nana_rei");
            fx("yasha/nana/kaesu_rei").target(foe).send();
            sound("yasha.nana.rei", 1, 1);
            speak("kaesu");
        }
    }

    // ------------------------------------------------------------ 傷

    @Override
    public float hurt(DamageSource source, float amount) {
        int m = self.move();
        LivingEntity by = source.getEntity() instanceof LivingEntity e ? e : null;
        if (m == KAGAMINI) {
            // 打てば、同じ打ちが返る。どちらにも届かない
            if (rei < 0 && by instanceof ServerPlayer p) {
                fx("yasha/nana/utsuru_uchi").target(p).send();
                sound("yasha.nana.kagami", 0.9F, 1);
                say("utsu", 160);
            }
            return 0;
        }
        NkDamage.Source nk = source instanceof NkDamage.Source n ? n : null;
        boolean waza = nk != null && nk.jutsu != null;
        if (m == SHIRANU) return amount * 1.35F;
        if (waza && mitori.shiru(Narai.JUTSU) && !open()) {
            // 見取った術は、水が吸う
            if (age != sutta) fx("yasha/nana/suu").target(by == null ? self : by).send();
            sutta = age;
            return amount * 0.1F;
        }
        if (!waza && by instanceof ServerPlayer p) {
            if (mitori.shiru(Narai.OSU) && m == 0 && !open() && !Kosoku.osaeru(self) && front(way(self.position(), p.position())) > 0.2) {
                migaru.step(self.position().add(Nana.migi(way(p)).scale(chance(0.5) ? 2.6 : -2.6)));
                return 0;
            }
            if (!open() && amount > 0) tsukau(p, Narai.OSU, 1);
        }
        return NanaWaza.is(m) ? this.waza.hurt(source, amount) : amount;
    }

    /** 崩れと縛りの確かめ */
    private static final class Kosoku {
        static boolean osaeru(Yasha y) {
            return dev.kiso.ninkai.combat.clash.Midare.broken(y) || dev.kiso.ninkai.combat.CombatState.incapacitated(y);
        }
    }

    // ------------------------------------------------------------ 段

    @Override
    public void shifting(int to, int t) {
        if (t == 0) {
            waza.cancel();
            self.setNoGravity(false);
            mitori.okosu();
            miru = null;
            kizamu();
            clip(to == 2 ? "nana_shift2" : "nana_shift3");
        }
        if (to == 2) {
            if (t == 30) speak("shift2");
        } else {
            if (t == 20) speak("shift3");
            if (t == 44) {
                KeshinLogic.show(self, Keshin.HOKUSHIN, KeshinLogic.OPEN_FULL);
                wareme = 1;
                kizamu();
            }
            if (t == 112) speak("hokushin");
        }
    }

    @Override
    public void phase(int n) {
        rest = 0;
        order = 0;
        utsusu = 90;
    }

    @Override
    public void farewell(int t) {
        LivingEntity foe = self.getTarget();
        if (t == 0) {
            waza.cancel();
            KeshinLogic.hide(self);
            nuku(false);
            clip("nana_wakare");
        }
        if (t == 54) {
            wareme = 3;
            kizamu();
            fx("yasha/nana/men").send();
            sound("yasha.nana.men", 1, 1);
        }
        if (foe != null && t < 250) face(foe.position(), 4);
        if (t == 84) speak("wakare1");
        if (t == 158) speak("wakare2");
        if (t == 232) speak("wakare3");
        if (t == 292) clip("nana_kaeru");
        if (t == 350) fx("yasha/nana/shizumu").params(1).send();
    }

    @Override
    public void leaving(int t) {
        if (t == 0) {
            waza.cancel();
            KeshinLogic.hide(self);
            self.setNoGravity(false);
        }
        if (t == 4) clip("nana_rei");
        if (t == 40) clip("nana_shizumu");
        if (t == 41) fx("yasha/nana/shizumu").send();
    }

    // ------------------------------------------------------------ 生きている

    /** 煽れば、同じ所作を返す */
    @Override
    public void taunted(ServerPlayer by) {
        if (self.move() == 0 && !busy()) {
            say("taunt", 400);
            act(MANERU);
            clip("nana_maneru");
        }
    }

    @Override
    public void healed(ServerPlayer by, float amount) {
        if (say("heal", 500)) rest = Math.max(rest, 50);
    }

    @Override
    public void cast(ServerPlayer by, Jutsu j) {
        School s = j.school();
        if (s != null) jutsu.merge(s, 1, Integer::sum);
        kokoroe.kizamu(by, Narai.JUTSU);
        if (self.move() == KAGAMINI) return;
        waza.cast(by, j);
        tsukau(by, Narai.JUTSU, 1);
    }

    @Override
    public void felled(ServerPlayer who) {
        speak("felled");
    }

    @Override
    public void finished(LivingEntity by) {
        rest = Math.max(rest, 40);
        if (self.move() == 0 && by instanceof ServerPlayer p) waza.begin(NanaWaza.KAWARI, p);
    }

    /** 0=ただ立って待つ 1〜7=その習いを見取る 8=知らない 9=星を戻す 10〜19=その番目の型 20〜26=映し返し 30〜50=技（{@link NanaWaza} の 10〜30） 51=最後 */
    @Override
    public void cue(int n) {
        rest = HOLD;
        still = n == 0 || n >= 60;
        utsusu = HOLD;
        if (!(self.getTarget() instanceof ServerPlayer p) || migaruCue(n)) return;
        if (n >= 1 && n <= 7) {
            mitori.kesu(Narai.at(n - 1));
            miru = Narai.at(n - 1);
            fx("yasha/nana/kieru").target(p).params(n - 1).send();
            kizamu();
        } else if (n == 8) shiranu(p, null);
        else if (n == 9) {
            mitori.okosu();
            kizamu();
        } else if (n >= 20 && n < 27) waza.begin(NanaWaza.UTSUSHI + n - 20, p);
        else if (n >= 30 && n < 51) waza.begin(n - 20, p);
        else if (n == 51) {
            kagamita = false;
            yields(p);
        } else if (n >= 10 && n < 20) only(p, n - 10);
        else act(0);
    }
}
