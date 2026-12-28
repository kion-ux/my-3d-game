package dev.kiso.ninkai.entity.yasha.tetsu;

import dev.kiso.ninkai.combat.Hit;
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
import dev.kiso.ninkai.ninja.MoveState;
import dev.kiso.ninkai.ninja.NinjaStatus;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

/**
 * 鉄心の戦い。試されるのは「得物ごとの答え」。
 * <ul>
 * <li>七つの道具には、正しい応え方が一つずつある（{@link TetsuWaza}）。正しく応えるたびに罅が入り、{@link #ORERU_KAZU} で折れる
 * <li>折れると、礼をして橋板に立てる。その間が本物の隙。残った道具へ持ち替える
 * <li>一の段は薙刀・鉞・槍。二の段は弓で幕が開き、鎖・刺股・金砕棒。三の段は七人懸かりの後、笈を下ろして素手
 * <li>体力が尽きても倒れない。橋の真ん中に腕を広げて立つ。打たずに横を渡れば、終わる
 * </ul>
 */
public final class TetsuShibai extends Enmoku {
    /** 芸の番号。見せる側と揃える（{@link TetsuWaza} の 10〜25 も） */
    public static final int KUZURE = 2, ORERU = 3, KAERU = 4, UNAZUKU = 5, TATSU = 6, NUKENU = 7;
    /** 折れるまでの罅の数（見える罅は、二つごとに一段） */
    public static final int ORERU_KAZU = 6;
    /** 折れる: 柄を見る・橋に立てる・頭を下げる・立つ */
    public static final int ORE_MIRU = 20, ORE_TATERU = 46, ORE_REI = 58, ORE_OWARI = 96;
    /** 持ち替え: 掴む・抜き打ち */
    public static final int KAE_TSUKAMU = 9, KAE_UCHI = 19, KAE_OWARI = 34;
    /** 最後: 一言目・二言目・通れ・待ちくたびれる */
    public static final int TATSU_1 = 46, TATSU_2 = 104, TATSU_TOORE = 160, TATSU_MATSU = 900;

    private static final Dougu[][] DAN = {{Dougu.NAGINATA, Dougu.MASAKARI, Dougu.YARI}, {Dougu.KUSARI, Dougu.SASUMATA, Dougu.KANABOU}, {Dougu.SUDE}};

    private static Beat b(String anim, int gap, Quarter at, double power) {
        return Beat.of("tetsu_" + anim, gap, at, power);
    }

    private static Beat b(String anim, int gap, Quarter at, double power, Kind kind) {
        return Beat.of("tetsu_" + anim, gap, at, power, kind);
    }

    private static final Quarter RU = Quarter.RIGHT_UP, RD = Quarter.RIGHT_DOWN, LU = Quarter.LEFT_UP, LD = Quarter.LEFT_DOWN;

    /** 道具ごとの型。間も重さも、答えも違う */
    private static final Pattern[][] KATA = {
        // 薙刀: 高い薙ぎと低い薙ぎが混ざる
        {Pattern.of("nagi_a", b("nagi_yoko", 22, RU, 1.1), b("nagi_kaesu", 17, LU, 1.0), b("nagi_ashi", 24, RD, 1.0, Kind.SWEEP)),
            Pattern.of("nagi_b", b("nagi_ishi", 15, LD, 0.6), b("nagi_yoko", 14, RU, 0.9), b("nagi_tate", 24, RU, 1.5)),
            Pattern.of("nagi_c", b("nagi_ashi", 21, RD, 0.9, Kind.SWEEP), b("nagi_kaesu", 15, LU, 0.9), b("nagi_ashi", 20, RD, 0.9, Kind.SWEEP), b("nagi_tate", 22, RU, 1.4))},
        // 鉞: 遅くて重い。最後は橋板ごと
        {Pattern.of("ono_a", b("ono_yoko", 27, RU, 1.5), b("ono_otosu", 33, RU, 2.0)),
            Pattern.of("ono_b", b("ono_kachi", 22, LD, 1.1), b("ono_yoko", 25, RU, 1.4), b("ono_otosu", 30, RU, 1.9)),
            Pattern.of("ono_c", b("ono_otosu", 38, RU, 2.1))},
        // 槍: 突きは受けを貫く
        {Pattern.of("yari_a", b("yari_tsuki", 19, RU, 0.8, Kind.THRUST), b("yari_tsuki", 13, RU, 0.8, Kind.THRUST), b("yari_harai", 17, LU, 0.9), b("yari_tsuki", 21, RU, 1.2, Kind.THRUST)),
            Pattern.of("yari_b", b("yari_harai", 18, LU, 0.9), b("yari_tsuki", 14, RU, 1.0, Kind.THRUST), b("yari_tsuki", 27, RU, 1.3, Kind.THRUST)),
            Pattern.of("yari_c", b("yari_tsuki", 17, RU, 0.7, Kind.THRUST), b("yari_tsuki", 10, RU, 0.7, Kind.THRUST), b("yari_tsuki", 10, RU, 0.7, Kind.THRUST), b("yari_ashi", 22, RD, 1.0, Kind.SWEEP))},
        // 鎖分銅: 遠くから絡めに来る
        {Pattern.of("kusari_a", b("kusari_mawasu", 20, RU, 0.9), b("kusari_mawasu", 13, LU, 0.9), b("kusari_nage", 26, RU, 0.9, Kind.GRAB)),
            Pattern.of("kusari_b", b("kusari_kama", 17, LU, 0.8), b("kusari_kama", 11, RU, 0.8), b("kusari_mawasu", 20, RU, 1.0), b("kusari_kama", 15, LU, 0.9)),
            Pattern.of("kusari_c", b("kusari_nage", 24, RU, 0.8, Kind.GRAB), b("kusari_kama", 16, LU, 1.0), b("kusari_nage", 24, RU, 0.8, Kind.GRAB))},
        // 刺股: 押して、挟んで、払う
        {Pattern.of("sasu_a", b("sasu_osu", 22, RU, 1.0, Kind.THRUST), b("sasu_harai", 17, LU, 0.9), b("sasu_ashi", 22, RD, 0.9, Kind.SWEEP)),
            Pattern.of("sasu_b", b("sasu_harai", 19, LU, 0.9), b("sasu_harai", 14, RU, 0.9), b("sasu_osu", 24, RU, 1.3, Kind.THRUST)),
            Pattern.of("sasu_c", b("sasu_ashi", 20, RD, 0.9, Kind.SWEEP), b("sasu_osu", 17, RU, 1.0, Kind.THRUST), b("sasu_harai", 15, RU, 1.0))},
        // 金砕棒: 受けた腕が痺れる
        {Pattern.of("bou_a", b("bou_yoko", 27, RU, 1.6), b("bou_yoko", 23, LU, 1.6), b("bou_otosu", 32, RU, 2.1)),
            Pattern.of("bou_b", b("bou_tsuki", 20, RU, 1.0), b("bou_otosu", 29, RU, 2.0)),
            Pattern.of("bou_c", b("bou_otosu", 28, RU, 1.6), b("bou_tsuki", 16, RU, 0.9), b("bou_yoko", 25, RU, 1.7))},
        {},
        // 素手: 速い。間が詰まる
        {Pattern.of("te_a", b("te_migi", 14, RU, 0.8), b("te_hidari", 10, LU, 0.8), b("te_migi", 10, RU, 0.8), b("te_age", 17, RD, 1.2)),
            Pattern.of("te_b", b("te_hidari", 13, LU, 0.7), b("te_hidari", 9, LU, 0.7), b("te_tataku", 24, RU, 1.7)),
            Pattern.of("te_c", b("te_migi", 13, RU, 0.8), b("te_tsukamu", 22, RU, 1.0, Kind.GRAB), b("te_tataku", 20, RU, 1.5)),
            Pattern.of("te_d", b("te_hidari", 12, LU, 0.6), b("te_migi", 9, RU, 0.6), b("te_hidari", 9, LU, 0.6), b("te_migi", 9, RU, 0.6), b("te_ashi", 20, RD, 1.0, Kind.SWEEP), b("te_age", 17, RD, 1.4)),
            Pattern.of("te_e", b("te_tataku", 25, RU, 1.5), b("te_age", 15, RD, 1.0), b("te_migi", 21, RU, 1.6))}};
    /** 打ちの途中で持ち替える型。使う道具が、みな残っている時だけ */
    private static final Pattern[][] MAZE = {
        {Pattern.of("maze_a", b("nagi_yoko", 20, RU, 1.0), b("ono_otosu", 27, RU, 1.8)), Pattern.of("maze_b", b("yari_tsuki", 18, RU, 0.8, Kind.THRUST), b("nagi_kaesu", 16, LU, 1.0), b("yari_tsuki", 17, RU, 1.0, Kind.THRUST)),
            Pattern.of("maze_c", b("ono_yoko", 24, RU, 1.3), b("yari_tsuki", 16, RU, 0.9, Kind.THRUST), b("nagi_ashi", 21, RD, 1.0, Kind.SWEEP))},
        {Pattern.of("maze_d", b("kusari_mawasu", 18, RU, 0.9), b("bou_otosu", 27, RU, 1.9)), Pattern.of("maze_e", b("sasu_osu", 20, RU, 1.0, Kind.THRUST), b("kusari_kama", 14, LU, 0.8), b("sasu_ashi", 20, RD, 0.9, Kind.SWEEP)),
            Pattern.of("maze_f", b("bou_tsuki", 18, RU, 0.9), b("sasu_harai", 15, LU, 0.9), b("kusari_nage", 23, RU, 0.9, Kind.GRAB), b("bou_yoko", 23, RU, 1.6))},
        {}};
    private static final Rank SUDE = Rank.BOSS.with(KATA[Dougu.SUDE.ordinal()]).pace(0.90F);
    private static final int[][] JUN = {{TetsuWaza.GEI, KAERU, TetsuWaza.GEI, KAERU, TetsuWaza.GEI, KAERU}, {TetsuWaza.TSUKI, TetsuWaza.GEI, KAERU, TetsuWaza.GEI, KAERU, TetsuWaza.GEI, TetsuWaza.TOOYA, KAERU},
        {TetsuWaza.SHICHININ, TetsuWaza.SENGAN, TetsuWaza.KETA, TetsuWaza.TOBIKOMI, TetsuWaza.SENGAN, TetsuWaza.TOBIKOMI, TetsuWaza.KETA}};
    /** 性分: 大きな体で、かわすより受ける。背は取らせない */
    private static final Migaru.Kuse[] KUSE = {new Migaru.Kuse(1, 5, 0.3, 0, 0.4, 0, true, 170, 260), new Migaru.Kuse(1, 5, 0.4, 0.2, 0.6, 0, true, 150, 220), new Migaru.Kuse(3, 4, 0.8, 0.5, 1.2, 0.3, true, 90, 150)};

    private final TetsuWaza waza;
    /** 手にしている道具と、その罅。笈から無くなった道具 */
    private Dougu te = Dougu.SUDE;
    private final int[] kake = new int[8];
    private int nashi, jikan;
    private boolean ore, tsugi;
    private Rank rank = SUDE;
    private int rankKey = -1;
    private Dougu tsugiwa = Dougu.NAGINATA;
    /** 大振りが空を切ったかを、当たりの後で見る */
    private int kui = -1;
    private Vec3 jiku = new Vec3(0, 0, 1), was = Vec3.ZERO, hayasa = Vec3.ZERO;
    private int side = 1, muki = 1;
    private boolean tatta;

    public TetsuShibai(Yasha self) {
        super(self);
        waza = new TetsuWaza(this);
    }

    // ------------------------------------------------------------ 手の中

    Dougu te() {
        return te;
    }

    /** 橋の向き */
    Vec3 jiku() {
        return jiku;
    }

    /** 相手がこのところ、一tick にどれだけ動いているか */
    Vec3 hayasa() {
        return hayasa;
    }

    void motsu(Dougu d) {
        motsu(d, false, false);
    }

    void motsu(Dougu d, boolean ore, boolean tsugi) {
        te = d;
        this.ore = ore;
        this.tsugi = tsugi;
        kizamu();
    }

    /** 手の様子を品に刻む。変わった時だけ配られる */
    private void kizamu() {
        self.setItemSlot(EquipmentSlot.MAINHAND, new Dougu.Te(te, te == Dougu.SUDE ? 0 : Math.min(3, kake[te.ordinal()] / 2), ore, tsugi, nashi, Math.floorMod(Math.round((float) (Mth.atan2(-jiku.x, jiku.z) * Mth.RAD_TO_DEG) / 90), 4)).stack());
    }

    /** その道具は、もう折れて無いか */
    boolean nai(Dougu d) {
        return d != Dougu.SUDE && (nashi & 1 << d.ordinal()) != 0;
    }

    void nakusu(Dougu d) {
        if (d != Dougu.SUDE) nashi |= 1 << d.ordinal();
        kizamu();
    }

    /** この段で、まだ使える道具 */
    private List<Dougu> nokori() {
        List<Dougu> l = new ArrayList<>();
        for (Dougu d : DAN[Mth.clamp(self.phase(), 1, 3) - 1]) if (!nai(d)) l.add(d);
        return l;
    }

    /** 次に抜く道具。段の道具が尽きたら素手 */
    Dougu tsugi() {
        List<Dougu> l = nokori();
        if (l.isEmpty()) return Dougu.SUDE;
        int i = l.indexOf(te);
        return l.get((i + 1) % l.size());
    }

    /**
     * 正しい答えの分だけ、罅が入る。{@link #ORERU_KAZU} で折れる
     * @return 折れたか
     */
    boolean kakeru(int n, LivingEntity by) {
        if (te == Dougu.SUDE || ore || tsugi || self.scene() != Yasha.Scene.FIGHT) return false;
        int i = te.ordinal(), was = kake[i];
        kake[i] += n;
        fx("yasha/tetsu/kakeru").target(by).params(i, Math.min(3, kake[i] / 2), n).send();
        sound("yasha.tetsu.hibi", 1, 0.85F + 0.08F * Math.min(6, kake[i]));
        if (kake[i] < ORERU_KAZU) {
            if (was / 2 != kake[i] / 2) kizamu();
            return false;
        }
        oreru();
        return true;
    }

    /** 折れた。礼をして、橋に立ててやる */
    void oreru() {
        waza.cancel();
        kui = -1;
        ore = true;
        kizamu();
        act(ORERU, te.ordinal());
        clip("tetsu_oreru");
        fx("yasha/tetsu/oreru").params(te.ordinal()).send();
        wound(0.035F);
    }

    void wound(float share) {
        self.setHealth(self.getHealth() - self.getMaxHealth() * share);
    }

    void stagger(boolean say) {
        self.setNoGravity(false);
        act(KUZURE);
        clip("tetsu_kuzure");
        if (say) say("kuzure", 300);
    }

    // ------------------------------------------------------------ 打ち合いの体

    @Override
    public Rank rank(int phase) {
        if (te == Dougu.SUDE || te == Dougu.YUMI) return SUDE;
        int key = te.ordinal() | nashi << 4 | phase << 12;
        if (key != rankKey) {
            rankKey = key;
            List<Pattern> l = new ArrayList<>(List.of(KATA[te.ordinal()]));
            for (Pattern p : MAZE[Mth.clamp(phase, 1, 3) - 1]) {
                boolean aru = Dougu.by(p.beats().get(0).anim()) == te;
                for (Beat b : p.beats()) aru &= !nai(Dougu.by(b.anim()));
                if (aru) l.add(p);
            }
            rank = Rank.BOSS.with(l.toArray(Pattern[]::new)).pace(phase == 1 ? 1 : 0.94F);
        }
        return rank;
    }

    @Override
    public double reach() {
        return te.reach;
    }

    @Override
    public Clash.Matter matter() {
        return te.matter;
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
        return !still && te != Dougu.YUMI;
    }

    @Override
    protected double arena() {
        return 20;
    }

    @Override
    public boolean open() {
        int m = self.move();
        return m == KUZURE || m == ORERU || m == NUKENU || waza.open();
    }

    @Override
    protected boolean kaeshi(ServerPlayer foe, Migaru.How how) {
        return waza.kaeshi(foe, how);
    }

    @Override
    protected boolean ranged(ServerPlayer foe) {
        return waza.ranged(foe);
    }

    /** 打ちごとに、動きの名の道具へ持ち替える。抜きながら打つ */
    @Override
    public boolean swing(Beat b, int hitIn) {
        Dougu d = Dougu.by(b.anim());
        if (d != null && d != te && !nai(d)) {
            fx("yasha/tetsu/kaeru").params(te.ordinal(), d.ordinal()).send();
            sound("yasha.tetsu.nuku", 0.8F, 1.1F);
            motsu(d);
        }
        kui = b.anim().equals("tetsu_ono_otosu") || b.anim().equals("tetsu_bou_otosu") ? hitIn + 1 : -1;
        if (b.kind() == Kind.GRAB && te == Dougu.KUSARI) fx("yasha/tetsu/kusari").target(self.getTarget()).params(hitIn, 0).send();
        return false;
    }

    /** 大振りが当たりの時を過ぎた。鉞が空を切っていれば橋板に食い込んで抜けない。金砕棒は、懐に居れば頭の上を過ぎる */
    private void kuikomu(ServerPlayer foe) {
        boolean ono = te == Dougu.MASAKARI;
        Vec3 f = Vec3.directionFromRotation(0, self.getYRot()), at = self.position().add(f.scale(3.2));
        fx("yasha/tetsu/itawari").pos(at).params(ono ? 1 : 0).send();
        soundAt(at, "yasha.tetsu.ita", 1, ono ? 1.0F : 0.8F);
        if (foe.hurtTime > 7) return;
        if (ono && foe.position().subtract(at).horizontalDistance() < 5) {
            leaveExchange();
            act(NUKENU);
            clip("tetsu_nukenu");
            kakeru(2, foe);
        }
    }

    @Override
    public boolean act(Clash.Act act, Quarter q) {
        LivingEntity foe = self.getTarget();
        if (act == Clash.Act.RECOIL || act == Clash.Act.RECOIL_STRONG) {
            kui = -1;
            // 弾きは、槍の正しい答え。ほかの道具にも、少しだけ響く
            if (foe != null && kakeru(te == Dougu.YARI ? 2 : act == Clash.Act.RECOIL_STRONG ? 1 : (age & 1), foe)) return true;
        }
        if (act != Clash.Act.COLLAPSE) return false;
        kui = -1;
        clip("tetsu_kuzure");
        return true;
    }

    // ------------------------------------------------------------ 出会い

    @Override
    public void setting() {
        center = self.position();
        jiku = Hashi.jiku(self.getYRot());
        self.setYRot((float) (Mth.atan2(-jiku.x, jiku.z) * Mth.RAD_TO_DEG));
    }

    /** 組み上がった橋の真ん中に、もう座っている。月が欄干を越えた時に、笈ごと立ち上がる */
    @Override
    public void arriving(int t) {
        boolean full = self.fullArrival();
        int tatsu = full ? 158 : 26;
        if (t == 1) clip("tetsu_suwaru", 1);
        if (t == tatsu) clip("tetsu_okiru");
        if (full && t == 196) speak("toosanu");
        LivingEntity foe = self.getTarget();
        if (foe != null && t > tatsu + 20) face(foe.position(), 4);
    }

    @Override
    public void bowing(int t) {
        LivingEntity foe = self.getTarget();
        if (foe != null) face(foe.position(), 4);
        if (t == 0) clip("tetsu_rei");
        if (t == 10) speak("rei");
        if (t == 40) {
            clip("tetsu_nuku");
            sound("yasha.tetsu.nuku", 1, 0.9F);
        }
        if (t == 40 + KAE_TSUKAMU) motsu(Dougu.NAGINATA);
    }

    @Override
    public void begin(boolean struck) {
        self.getNavigation().stop();
        if (te == Dougu.SUDE) motsu(Dougu.NAGINATA);
        rest = struck ? 170 : 210;
        speak(struck ? "struck" : "na.yahei");
    }

    // ------------------------------------------------------------ 戦う

    @Override
    public void tick(ServerPlayer foe) {
        if (foe == null) return;
        Vec3 v = foe.position().subtract(was).multiply(1, 0, 1);
        was = foe.position();
        hayasa = v.lengthSqr() > 9 ? Vec3.ZERO : hayasa.scale(0.6).add(v.scale(0.4));
        if (kui >= 0 && kui-- == 0 && self.move() == 0) kuikomu(foe);
        int m = self.move();
        if (TetsuWaza.is(m)) {
            waza.tick(foe);
            return;
        }
        switch (m) {
            case KUZURE -> {
                if (age >= 82) back(30);
            }
            case ORERU -> ore(foe);
            case KAERU -> kaeru(foe);
            case NUKENU -> {
                if (age == 40) sound("yasha.tetsu.nukeru", 1, 1);
                if (age >= 54) back(26);
            }
            case UNAZUKU -> {
                face(foe.position(), 6);
                if (age >= 40) act(0);
            }
            case TATSU -> tatsu(foe);
            default -> free(foe);
        }
    }

    private void free(ServerPlayer foe) {
        if (stunned() || still) {
            kui = -1;
            return;
        }
        if (te == Dougu.YUMI && nokori().size() > 0) motsu(tsugi());
        if (next(foe)) return;
        double d = self.distanceTo(foe);
        if ((d < te.reach + 0.6 || brain().awake() && d < te.reach + 2.2) && exchange(foe, te.reach + 2.4)) return;
        leaveExchange();
        self.getNavigation().stop();
        face(foe.position(), 7);
        // 急がない。橋を鳴らして、まっすぐ来る
        Vec3 w = way(foe);
        if (d > te.reach - 0.6) drift(w.scale(d > 10 ? 0.24 : 0.17));
        else if (++jikan % 90 < 40 && !drift(Hashi.migi(w).scale(0.06 * side))) side = -side;
    }

    /** 折れた得物を見て、橋板に立て、頭を下げる。打つなら、いつでも打てる */
    private void ore(ServerPlayer foe) {
        if (age == ORE_MIRU) speak("oreta." + te.nushi);
        if (age == ORE_TATERU) {
            Vec3 at = floor(self.position().add(Vec3.directionFromRotation(0, self.getYRot()).scale(1.5)));
            fx("yasha/tetsu/tateru").pos(at).params(te.ordinal(), self.getYRot()).send();
            sound("yasha.tetsu.tateru", 1, 1);
            Dougu d = te;
            nakusu(d);
            motsu(Dougu.SUDE);
        }
        if (age >= ORE_OWARI) {
            back(50);
            Dougu d = tsugi();
            // 段の道具をみな折った。体力が残っていても、その段は終わり
            if (d != Dougu.SUDE) nuku(d);
            else if (self.phase() < 3) {
                self.setHealth(1);
                self.breakPhase(foe);
            }
        }
    }

    /** 肩越しに掴み、抜きざまに一打 */
    private void nuku(Dougu d) {
        self.getNavigation().stop();
        tsugiwa = d;
        act(KAERU, d.ordinal());
        clip("tetsu_nuku");
        fx("yasha/tetsu/kaeru").params(te.ordinal(), d.ordinal()).send();
    }

    private void kaeru(ServerPlayer foe) {
        if (age < KAE_UCHI - 4) face(foe.position(), 14);
        if (age == KAE_TSUKAMU) {
            motsu(tsugiwa);
            sound("yasha.tetsu.nuku", 1, 1);
            if (!tsugiwa.nushi.isEmpty()) say("na." + tsugiwa.nushi, 260);
            warn(self, foe, KAE_UCHI - KAE_TSUKAMU, 1);
        }
        if (age > KAE_TSUKAMU && age < KAE_UCHI && self.distanceTo(foe) > 3.2) stride(0.30);
        if (age == KAE_UCHI && te != Dougu.YUMI) cut(self, 1.0, te.reach - 0.4, 0.2, 0.1, te.matter == Clash.Matter.CHI ? Hit.Style.HEAVY : Hit.Style.SLASH);
        if (age >= KAE_OWARI) back(70);
    }

    @Override
    protected void perform(int m, ServerPlayer foe) {
        kui = -1;
        if (m == KAERU) {
            Dougu d = tsugi();
            if (d == te) waza.begin(TetsuWaza.TOBIKOMI, foe);
            else nuku(d);
        } else if (m == TetsuWaza.GEI) waza.begin(te == Dougu.SUDE ? self.phase() < 3 ? TetsuWaza.TOBIKOMI : order % 2 == 0 ? TetsuWaza.SENGAN : TetsuWaza.KETA : TetsuWaza.GACHIRIN + te.ordinal(), foe);
        else if (m == TetsuWaza.TOOYA && nai(Dougu.YUMI)) waza.begin(TetsuWaza.TOBIKOMI, foe);
        else waza.begin(m, foe);
    }

    // ------------------------------------------------------------ 最後

    /** 打っても倒れない。得物も構えも無く、ただ橋の真ん中に立つ */
    @Override
    public boolean yields(LivingEntity by) {
        if (self.move() == TATSU) return false;
        if (tatta || still) return true;
        tatta = true;
        waza.cancel();
        self.setNoGravity(false);
        self.getNavigation().stop();
        nashi = 127;
        motsu(Dougu.SUDE);
        act(TATSU);
        clip("tetsu_kuzure");
        return false;
    }

    /** 腕を広げて立つ。打たずに横を抜け、向こう側へ渡れば終わる */
    private void tatsu(ServerPlayer foe) {
        if (age == 26) {
            // 相手から見て、橋の先を塞ぐ所へ
            muki = Hashi.saki(foe.position(), self.home(), jiku) > 0 ? 1 : -1;
            Vec3 k = self.home(), p = stand(k.add(jiku.scale(Hashi.saki(foe.position(), k, jiku) * 0.25 - muki * 3.0)));
            if (p != null) self.teleportTo(p.x, p.y, p.z);
            face(self.position().add(jiku.scale(muki * 10)), 360);
            clip("tetsu_hirogeru");
            fx("yasha/tetsu/michi").pos(self.position()).dir(jiku.scale(-muki)).send();
        }
        if (age == TATSU_1) speak("saigo1");
        if (age == TATSU_2) speak("saigo2");
        if (age == TATSU_TOORE) speak("toore");
        if (age < 30) return;
        boolean watatta = false;
        for (ServerPlayer p : foes()) watatta |= Hashi.saki(p.position(), self.position(), jiku.scale(-muki)) > 3.4 && p.position().subtract(self.position()).horizontalDistance() < 26;
        if (age > TATSU_TOORE && age % 260 == 0) speak("matsu");
        if (watatta || age > TATSU_MATSU) self.concede(foe);
    }

    // ------------------------------------------------------------ 傷

    @Override
    public float hurt(DamageSource source, float amount) {
        int m = self.move();
        if (m == TATSU) {
            fx("yasha/tetsu/utsu").send();
            sound("yasha.tetsu.kane", 0.8F, 0.7F);
            say("utsuna", 80);
            return 0;
        }
        if (m == NUKENU && self.getTarget() != null && age > 4) kakeru(1, self.getTarget());
        return m == KUZURE || m == ORERU || m == NUKENU ? amount * 1.35F : TetsuWaza.is(m) ? waza.hurt(source, amount) : amount;
    }

    // ------------------------------------------------------------ 段

    @Override
    public void shifting(int to, int t) {
        if (t == 0) {
            waza.cancel();
            kui = -1;
            self.setNoGravity(false);
            // 使っていた三つは、折れていなくても休ませる
            for (Dougu d : DAN[to - 2]) nashi |= 1 << d.ordinal();
            motsu(te, ore, false);
            clip("tetsu_kuzure");
        }
        if (to == 2) {
            if (t == 22) clip("tetsu_tateru");
            if (t == 40) {
                fx("yasha/tetsu/yasumeru").params(0b111).send();
                motsu(Dougu.SUDE);
                sound("yasha.tetsu.tateru", 1, 1);
            }
            if (t == 48) speak("shift2");
            if (t == 78) clip("tetsu_nuku");
            if (t == 78 + KAE_TSUKAMU) motsu(Dougu.YUMI);
        } else {
            if (t == 16) {
                nashi = 127;
                motsu(Dougu.SUDE);
                clip("tetsu_orosu");
                fx("yasha/tetsu/yasumeru").params(0b1111000).send();
            }
            if (t == 52) {
                fx("yasha/tetsu/orosu").pos(self.position().add(Vec3.directionFromRotation(0, self.getYRot()).scale(-1.6))).params(self.getYRot()).send();
                sound("yasha.tetsu.orosu", 1, 1);
                speak("shift3");
            }
        }
    }

    @Override
    public void phase(int n) {
        rest = 0;
        order = 0;
        rankKey = -1;
    }

    @Override
    public void farewell(int t) {
        LivingEntity foe = self.getTarget();
        if (t == 0) {
            waza.cancel();
            nashi = 127;
            motsu(Dougu.SUDE);
            clip("tetsu_wakare");
        }
        if (foe != null && t > 20 && t < 120) face(foe.position(), 3);
        if (t == 40) speak("wakare1");
        if (t == 128) speak("wakare2");
        if (t == 214) speak("wakare3");
        // 七人の後を追って、渡っていく
        if (t > 236) {
            face(self.position().add(jiku.scale(-muki * 10)), 5);
            if (t == 240) clip("tetsu_aruku");
            stride(0.085);
        }
    }

    @Override
    public void leaving(int t) {
        if (t == 0) {
            waza.cancel();
            self.setNoGravity(false);
        }
        if (t == 6) clip("tetsu_rei");
    }

    // ------------------------------------------------------------ 生きている

    @Override
    public void taunted(ServerPlayer by) {
        if (say("taunt", 400) && self.move() == 0 && !busy()) {
            act(UNAZUKU);
            clip("tetsu_unazuku");
        }
    }

    @Override
    public void healed(ServerPlayer by, float amount) {
        if (say("heal", 500)) rest = Math.max(rest, 60);
    }

    @Override
    public void cast(ServerPlayer by, Jutsu jutsu) {
        School s = jutsu.school();
        say(s == School.RAITON ? "raiton" : s == School.KATON ? "katon" : s == School.DOTON ? "doton" : "cast", 900);
    }

    @Override
    public void felled(ServerPlayer who) {
        speak("felled");
    }

    @Override
    public void finished(LivingEntity by) {
        rest = Math.max(rest, 40);
        // 決め手は、得物ごと砕く
        if (te != Dougu.SUDE && !ore && !tsugi) kakeru(ORERU_KAZU, by);
        else if (self.move() == 0 && by instanceof ServerPlayer p) waza.begin(TetsuWaza.TOBIKOMI, p);
    }

    /** 瞬歩の最中か */
    static boolean shunpo(ServerPlayer p) {
        return NinjaStatus.of(p).move == MoveState.DASH;
    }

    static boolean suberu(ServerPlayer p) {
        return NinjaStatus.of(p).move == MoveState.SLIDE;
    }

    /** 0=ただ立って待つ 1=持ち替え 2=いまの道具を折る 3=膝をつく 4=頷く 6=最後 7=食い込む 10〜=その段の n-10 番目の型 20〜27=その道具を持つ 30〜45=返し・遠間・大技（{@link TetsuWaza} の 10〜25） */
    @Override
    public void cue(int n) {
        rest = HOLD;
        still = n == 0 || n >= 60;
        if (!(self.getTarget() instanceof ServerPlayer p) || migaruCue(n)) return;
        if (n == 1) nuku(tsugi());
        else if (n == 2) kakeru(ORERU_KAZU, p);
        else if (n == 3) stagger(true);
        else if (n == 4) taunted(p);
        else if (n == 6) {
            tatta = false;
            yields(p);
        } else if (n == 7) {
            act(NUKENU);
            clip("tetsu_nukenu");
        } else if (n >= 20 && n < 28) {
            act(0);
            motsu(Dougu.at(n - 20));
        } else if (n >= 30 && n < 46) waza.begin(n - 20, p);
        else if (n >= 10 && n < 20) only(p, n - 10);
        else act(0);
    }
}
