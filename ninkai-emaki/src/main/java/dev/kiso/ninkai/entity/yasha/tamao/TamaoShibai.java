package dev.kiso.ninkai.entity.yasha.tamao;

import dev.kiso.ninkai.combat.Hit;
import dev.kiso.ninkai.combat.clash.Beat;
import dev.kiso.ninkai.combat.clash.Clash;
import dev.kiso.ninkai.combat.clash.Pattern;
import dev.kiso.ninkai.combat.clash.Quarter;
import dev.kiso.ninkai.combat.clash.Rank;
import dev.kiso.ninkai.combat.terrain.TempBlocks;
import dev.kiso.ninkai.combat.terrain.Terrain;
import dev.kiso.ninkai.entity.yasha.Enmoku;
import dev.kiso.ninkai.entity.yasha.Migaru;
import dev.kiso.ninkai.entity.yasha.Yasha;
import dev.kiso.ninkai.jutsu.Jutsu;
import dev.kiso.ninkai.jutsu.School;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Deque;
import java.util.Iterator;
import java.util.List;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LanternBlock;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * 玉緒の戦い。試されるのは「空」。
 * <ul>
 * <li>高い時: 相手のまわりを凧で回りながら、玉を投げる。玉は落ちてから割れるまでの間に打てば凧へ返り、凧の下を滑る糸巻きを斬れば糸が傷む。鉤糸で飛び込んでもよい
 * <li>低い時: 凧を板にして地すれすれを滑り、手筒で打ち合う
 * <li>凧の傷みが {@link #YABURE} に届くと墜ちる。長い、本物の隙
 * <li>体力が尽きると、打ち上げたまま開かない四尺玉が落ちてくる。三度、下から打ち返して天へ戻す
 * </ul>
 */
public final class TamaoShibai extends Enmoku {
    /** 芸の番号。{@link TamaoWaza} の 10〜19 も */
    public static final int OCHIRU = 2, HARIKAE = 3, WARAU = 4, SAIGO = 5;
    /** 長い登場で、降りてくるまで */
    public static final int KURU = 134;
    /** 素で浮いている高さ・高い時の高さ */
    public static final double UKI = 0.55, TAKASA = 6.2;
    /** 凧が破れる傷み・玉を返した時・糸を斬った時・凧の上で斬った時・下からの術 */
    static final int YABURE = 100, KIZU_TAMA = 34, KIZU_ITO = 34, KIZU_KIRI = 10, KIZU_JUTSU = 14;
    /** 墜ちるまで・へたりこんでいる長さ・張り替え */
    public static final int OCHI = 20, HETARU = 112, HARI = 34;
    /** 最後の四尺玉: 打ち上げる・昇る長さ・落ちてくる長さ（一度目から）・天の高さ・打てる高さ */
    public static final int YON_AGE = 40, YON_NOBORU = 42;
    public static final int[] YON_OCHI = {74, 62, 54};
    public static final double YON_TEN = 26, YON_UTSU = 4.4;

    private static final Beat YOKO = Beat.of("tamao_yoko", 15, Quarter.RIGHT_UP, 1.0), KAESU = Beat.of("tamao_kaesu", 12, Quarter.LEFT_UP, 0.9), TATE = Beat.of("tamao_tate", 19, Quarter.RIGHT_UP, 1.4), KERI = Beat.of("tamao_keri", 12, Quarter.LEFT_DOWN, 0.9),
        MAWARI = Beat.of("tamao_mawari", 18, Quarter.RIGHT_DOWN, 1.2), ASHI = Beat.of("tamao_ashi", 22, Quarter.RIGHT_DOWN, 1.2, Beat.Kind.SWEEP), TSUKI = Beat.of("tamao_tsuki", 20, Quarter.RIGHT_UP, 1.3, Beat.Kind.THRUST), HI = Beat.of("tamao_hi", 26, Quarter.RIGHT_UP, 1.7, Beat.Kind.THRUST);
    private static final Pattern CHIN = Pattern.of("chinchiki", YOKO, KAESU, YOKO, KERI),
        DON = Pattern.of("dondoko", TATE, Beat.of("tamao_yoko", 24, Quarter.RIGHT_UP, 1.1), Beat.of("tamao_tate", 15, Quarter.RIGHT_UP, 1.4)),
        TEKE = Pattern.of("teketeke", Beat.of("tamao_kaesu", 14, Quarter.LEFT_UP, 0.6), Beat.of("tamao_yoko", 8, Quarter.RIGHT_UP, 0.6), Beat.of("tamao_kaesu", 8, Quarter.LEFT_UP, 0.6), Beat.of("tamao_keri", 9, Quarter.LEFT_DOWN, 0.7), HI),
        HYORO = Pattern.of("hyororo", MAWARI, Beat.of("tamao_keri", 10, Quarter.LEFT_DOWN, 0.8), Beat.of("tamao_mawari", 20, Quarter.RIGHT_DOWN, 1.2)),
        SOIYA = Pattern.of("soiya", TSUKI, KAESU, ASHI),
        WASSHOI = Pattern.of("wasshoi", Beat.of("tamao_keri", 13, Quarter.LEFT_DOWN, 0.7), Beat.of("tamao_keri", 13, Quarter.RIGHT_DOWN, 0.7), Beat.of("tamao_keri", 9, Quarter.LEFT_DOWN, 0.7), TATE),
        CHOCHIN = Pattern.of("chouchin", YOKO, ASHI, Beat.of("tamao_tsuki", 13, Quarter.RIGHT_UP, 1.0, Beat.Kind.THRUST)),
        NAKABI = Pattern.of("nakabi", Beat.of("tamao_mawari", 16, Quarter.RIGHT_DOWN, 0.9), Beat.of("tamao_yoko", 9, Quarter.RIGHT_UP, 0.7), Beat.of("tamao_kaesu", 9, Quarter.LEFT_UP, 0.7), Beat.of("tamao_mawari", 13, Quarter.LEFT_DOWN, 0.9), HI),
        TEJIME = Pattern.of("tejime", Beat.of("tamao_yoko", 12, Quarter.RIGHT_UP, 0.6), Beat.of("tamao_kaesu", 7, Quarter.LEFT_UP, 0.6), Beat.of("tamao_yoko", 7, Quarter.RIGHT_UP, 0.6), Beat.of("tamao_tate", 21, Quarter.RIGHT_UP, 1.5));
    private static final Rank ONE = Rank.BOSS.with(CHIN, DON, HYORO, SOIYA, WASSHOI), TWO = Rank.BOSS.with(CHIN, DON, TEKE, HYORO, SOIYA, WASSHOI, CHOCHIN).pace(0.93F),
        THREE = Rank.BOSS.with(DON, TEKE, HYORO, SOIYA, CHOCHIN, NAKABI, TEJIME).pace(0.85F);
    private static final int[][] JUN = {{TamaoWaza.MIDARE, TamaoWaza.SHAKU, TamaoWaza.TAKI}, {TamaoWaza.NOBORI, TamaoWaza.MIDARE, TamaoWaza.SHAKU, TamaoWaza.TAKI},
        {TamaoWaza.SAKASA, TamaoWaza.SHAKU, TamaoWaza.TAKI, TamaoWaza.NOBORI, TamaoWaza.MIDARE}};
    /** 性分: 凧を蹴って、くるくるとよく動く */
    private static final Migaru.Kuse[] KUSE = {new Migaru.Kuse(2, 1, 4, 1, 1, 1, false, 110, 180), new Migaru.Kuse(2, 1.5, 4, 1.5, 1.5, 1.5, false, 90, 150), new Migaru.Kuse(2, 2, 4, 2, 2, 2, false, 70, 120)};
    /** 段ごとの、投げる玉の袋と間 */
    private static final int[][] FUKURO = {{Sora.KIKU, Sora.KIKU, Sora.BOTAN, Sora.YANAGI}, {Sora.KIKU, Sora.BOTAN, Sora.YANAGI, Sora.HACHI, Sora.BOTAN}, {Sora.KIKU, Sora.HACHI, Sora.BOTAN, Sora.YANAGI, Sora.HACHI, Sora.KIKU}};
    private static final int[] NAGE = {58, 46, 36}, JIRI = {30, 27, 24};

    final TamaoWaza waza;
    private final List<Tama> tama = new ArrayList<>();
    /** 柳の残り火と、走っている蜂: 所・消える時・種 */
    private final List<Nokori> nokori = new ArrayList<>();
    private final Deque<Integer> fukuro = new ArrayDeque<>();
    @Nullable private Itomaki ito;
    private Vec3 v = Vec3.ZERO;
    private double orbit;
    private int mawari = 1, kizu, kiri;
    /** 高く飛んでいるか。次に高い低いを替えるまで。次に投げるまで */
    boolean takai;
    private int kawaru, nageIn = 30;
    private Vec3 from = Vec3.ZERO, to = Vec3.ZERO;

    // ---- 最後の四尺玉
    private Tama yon;
    private int kaeshita, tries, yonAt, yonStep;

    private record Nokori(Vec3 at, int shu, int tane, long since) {}

    public TamaoShibai(Yasha self) {
        super(self);
        waza = new TamaoWaza(this);
    }

    // ------------------------------------------------------------ 性分

    @Override
    public Rank rank(int phase) {
        return phase == 1 ? ONE : phase == 2 ? TWO : THREE;
    }

    @Override
    public double reach() {
        return 3.6;
    }

    @Override
    public Clash.Matter matter() {
        return Clash.Matter.WOOD;
    }

    @Override
    protected int[] jun(int phase) {
        return JUN[phase - 1];
    }

    @Override
    protected void perform(int m, ServerPlayer foe) {
        waza.begin(m, foe);
    }

    /** 高く飛んでいる間は、凧そのものが身のこなし */
    @Override
    protected Migaru.Kuse kuse() {
        return takai ? null : KUSE[Mth.clamp(self.phase(), 1, 3) - 1];
    }

    @Override
    protected double hover() {
        return UKI;
    }

    @Override
    protected double arena() {
        return 22;
    }

    @Override
    protected boolean restless() {
        return !still && !takai;
    }

    @Override
    public boolean ready() {
        return super.ready() && !takai;
    }

    @Override
    public boolean open() {
        int m = self.move();
        return m == OCHIRU && age >= OCHI - 4 && age < OCHI + HETARU || waza.open();
    }

    @Override
    protected boolean kaeshi(ServerPlayer foe, Migaru.How how) {
        return waza.kaeshi(foe, how);
    }

    @Override
    protected boolean ranged(ServerPlayer foe) {
        waza.begin(chance(0.5) ? TamaoWaza.NEZUMI : TamaoWaza.RYUU, foe);
        return true;
    }

    // ------------------------------------------------------------ 出会い

    /** 登場の空の道。u=0 遠い空 u=1 礼をする所 */
    public static Vec3 kuruMichi(Vec3 c, float yaw, double u) {
        double k = 1 - u * u * (3 - 2 * u), a = k * 7.4;
        Vec3 f = Vec3.directionFromRotation(0, yaw), r = new Vec3(-f.z, 0, f.x);
        return c.add(r.scale(Math.sin(a) * 15 * Math.min(1, k * 1.8))).subtract(f.scale((1 - Math.cos(a) * 0.6) * 13 * k)).add(0, 1.4 + 13 * k * k + 1.6 * Math.sin(a * 1.3) * k, 0);
    }

    private int kuru() {
        return self.fullArrival() ? KURU : 44;
    }

    @Override
    public void setting() {
        center = self.position();
        self.setNoGravity(true);
        Vec3 p = kuruMichi(center, self.getYRot(), 0);
        self.teleportTo(p.x, p.y, p.z);
        if (ito == null) ito = Itomaki.put(self);
    }

    @Override
    public void arriving(int t) {
        self.setNoGravity(true);
        int n = kuru();
        Vec3 p = kuruMichi(center, self.getYRot(), Math.min(1, (double) t / n));
        self.setPos(p.x, p.y, p.z);
        self.setDeltaMovement(Vec3.ZERO);
        if (t == n - 6) clip("tamao_tomaru");
    }

    @Override
    public void bowing(int t) {
        LivingEntity foe = self.getTarget();
        if (foe != null) face(foe.position(), 5);
        if (t == 0) {
            clip("tamao_rei");
            yagura();
        }
        if (t == 20) speak("rei");
        self.setPos(center.x, center.y + 1.4 + 0.12 * Math.sin(t * 0.12), center.z);
    }

    /** 四隅に、提灯櫓を立てる。鉤糸も掛かるし、登れもする */
    private void yagura() {
        Vec3 h = self.home();
        List<Terrain.Post> l = new ArrayList<>();
        for (int i = 0; i < 4; i++) {
            double a = Math.PI / 4 + i * Math.PI / 2;
            Vec3 g = ground(h.add(Math.cos(a) * 15.5, 0, Math.sin(a) * 15.5));
            if (Math.abs(g.y - h.y) > 6) continue;
            l.add(new Terrain.Post(BlockPos.containing(g.add(0, 0.1, 0)).below(), YAGURA, i * 5));
        }
        var log = Blocks.STRIPPED_SPRUCE_LOG.defaultBlockState();
        var kasa = Blocks.LANTERN.defaultBlockState().setValue(LanternBlock.HANGING, false);
        Terrain.by(level(), self).lasting(20 * 60 * 30).rise(14, 0).noRim().raise(l, (level, base, i, n) -> i >= n - 1 ? kasa : i == n - 2 ? Blocks.SPRUCE_PLANKS.defaultBlockState() : log.setValue(RotatedPillarBlock.AXIS, net.minecraft.core.Direction.Axis.Y));
    }

    /** 櫓の高さ */
    public static final int YAGURA = 11;

    /** 櫓を片付ける */
    private void katazuke() {
        TempBlocks.restoreNow(level(), new AABB(BlockPos.containing(self.home())).inflate(20, 30, 20));
    }

    @Override
    public void begin(boolean struck) {
        self.getNavigation().stop();
        rest = struck ? 210 : 260;
        agaru(170);
        speak(struck ? "struck" : "begin");
    }

    // ------------------------------------------------------------ 飛ぶ

    /** aim へ滑ってゆく。speed=一tickに進む長さの上限 kasoku=向きの変わりやすさ */
    void tobu(Vec3 aim, double speed, double kasoku) {
        Vec3 d = aim.subtract(self.position());
        double l = d.length();
        Vec3 want = l < 0.001 ? Vec3.ZERO : d.scale(Math.min(speed, l * 0.24) / l);
        v = v.add(want.subtract(v).scale(kasoku));
        Vec3 p = self.position().add(v);
        double g = ground(p).y + 0.35;
        if (p.y < g) {
            p = new Vec3(p.x, g, p.z);
            v = v.multiply(1, 0, 1);
        }
        oku(p);
    }

    /** そこに居る */
    void oku(Vec3 p) {
        self.setNoGravity(true);
        self.setPos(p.x, p.y, p.z);
        self.setDeltaMovement(Vec3.ZERO);
        self.fallDistance = 0;
    }

    /** 相手のまわりを、r の輪で回る。h=地からの高さ */
    void mawaru(LivingEntity foe, double r, double h, double speed) {
        orbit += mawari * speed / Math.max(3, r);
        Vec3 a = foe.position().add(Math.cos(orbit) * r, 0, Math.sin(orbit) * r), c = a.subtract(self.home()).multiply(1, 0, 1);
        if (c.horizontalDistance() > arena()) {
            a = self.home().add(c.normalize().scale(arena()));
            mawari = -mawari;
            orbit += mawari * 0.3;
        }
        double g = Math.max(ground(a).y, foe.position().y - 3);
        tobu(new Vec3(a.x, g + h + 0.5 * Math.sin(self.tickCount * 0.09), a.z), speed * 1.7, 0.14);
    }

    /** 高く上がる。ticks の間は降りてこない */
    void agaru(int ticks) {
        takai = true;
        kawaru = ticks;
        kiri = 0;
        nageIn = 34;
        leaveExchange();
        LivingEntity foe = self.getTarget();
        if (foe != null) orbit = Mth.atan2(self.getZ() - foe.getZ(), self.getX() - foe.getX());
        mawari = chance(0.5) ? 1 : -1;
        clip("tamao_agaru");
        if (ito != null && ito.mode() != Itomaki.HIKU) {
            Vec3 g = floor(self.position());
            ito.setPos(g.x, g.y, g.z);
            ito.go(Itomaki.HIKU, 1, g, g);
        }
    }

    /** 低く降りて、打ち合う */
    void oriru(int ticks) {
        takai = false;
        kawaru = ticks;
        if (ito != null) ito.go(Itomaki.SHIMAU, 1, Vec3.ZERO, Vec3.ZERO);
    }

    // ------------------------------------------------------------ 戦う

    @Override
    public void tick(ServerPlayer foe) {
        tamaTick();
        itoTick();
        waza.always();
        if (foe == null) return;
        int m = self.move();
        if (TamaoWaza.is(m)) {
            waza.tick(foe);
            return;
        }
        switch (m) {
            case OCHIRU -> ochiru();
            case HARIKAE -> {
                oku(self.position().add(0, age > 16 ? 0.035 : 0, 0));
                if (age >= HARI) {
                    kizu = 0;
                    if (ito != null) ito.kizu(0);
                    act(0);
                    agaru(200);
                    back(70);
                }
            }
            case WARAU -> {
                hover(foe);
                if (age >= 40) act(0);
            }
            case SAIGO -> saigo(foe);
            default -> free(foe);
        }
    }

    private void hover(ServerPlayer foe) {
        if (takai) mawaru(foe, 8.5, TAKASA, 0.24);
        else tobu(new Vec3(self.getX(), ground(self.position()).y + UKI, self.getZ()), 0.3, 0.3);
    }

    private void free(ServerPlayer foe) {
        if (stunned()) {
            // 高い所で崩れたら、墜ちる
            if (takai) ochi();
            else oku(new Vec3(self.getX(), Mth.lerp(0.3, self.getY(), ground(self.position()).y + UKI), self.getZ()));
            return;
        }
        if (still) {
            hover(foe);
            return;
        }
        if (next(foe)) return;
        kawaru--;
        if (takai) {
            mawaru(foe, 8.5, TAKASA + (self.phase() - 1) * 0.6, self.phase() >= 3 ? 0.34 : 0.27);
            face(foe.position(), 14);
            nageru(foe);
            if (kawaru <= 0 && self.distanceTo(foe) < 16) {
                oriru(between(150, 210));
                clip("tamao_oriru");
            }
            return;
        }
        double g = ground(self.position()).y + UKI, d = self.position().subtract(foe.position()).horizontalDistance();
        if (d < 5.4 && Math.abs(self.getY() - g) < 0.9 && Math.abs(foe.getY() + UKI - g) < 2.4 && exchange(foe, 6.5)) {
            oku(new Vec3(self.getX(), Mth.lerp(0.35, self.getY(), g), self.getZ()));
            v = Vec3.ZERO;
        } else {
            leaveExchange();
            face(foe.position(), 14);
            Vec3 a = foe.position().subtract(way(foe).scale(2.7));
            tobu(new Vec3(a.x, ground(a).y + UKI, a.z), 0.42, 0.2);
        }
        if (kawaru <= 0 && !busy()) agaru(between(190, 250));
    }

    /** 回りながら、玉を投げる。三つに一つは、足で蹴り落とす */
    private void nageru(ServerPlayer foe) {
        if (--nageIn == 9) clip(tama.size() % 3 == 2 ? "tamao_keriotosu" : "tamao_nageru");
        if (nageIn > 0) return;
        int p = Mth.clamp(self.phase(), 1, 3) - 1;
        nageIn = NAGE[p] + between(-6, 8);
        if (tama.size() > 5) return;
        if (fukuro.isEmpty()) {
            List<Integer> l = new ArrayList<>();
            for (int k : FUKURO[p]) l.add(k);
            Collections.shuffle(l, new java.util.Random(random.nextLong()));
            fukuro.addAll(l);
        }
        Vec3 lead = foe.getDeltaMovement().multiply(1, 0, 1).scale(chance(0.6) ? 9 : 0);
        nage(fukuro.poll(), floor(foe.position().add(lead.length() > 5 ? lead.normalize().scale(5) : lead)), 26, JIRI[p]);
        if (p == 2 && chance(0.4)) nage(Sora.KIKU, floor(foe.position().add(way(foe).yRot(chance(0.5) ? 1.5F : -1.5F).scale(4.6))), 32, JIRI[p]);
    }

    /** 手から to へ玉をひとつ。落ちてから jiri tick で割れる */
    Tama nage(int shu, Vec3 to, int dur, int jiri) {
        Vec3 h = self.position().add(Vec3.directionFromRotation(0, self.getYRot()).scale(0.6)).add(0, 1.5, 0);
        Tama t = Tama.put(self, shu, h);
        t.count = jiri;
        t.fly(Tama.TOBU, h, to.add(0, t.futosa(), 0), 1.8, dur);
        level().addFreshEntity(t);
        tama.add(t);
        fx("yasha/tama/shirushi").pos(to).params(shu, dur + jiri).send();
        sound("yasha.tama.nageru", 1, 0.95F + random.nextFloat() * 0.1F);
        return t;
    }

    void add(Tama t) {
        level().addFreshEntity(t);
        tama.add(t);
    }

    // ------------------------------------------------------------ 玉

    private void tamaTick() {
        for (Tama t : List.copyOf(tama)) {
            if (t.isRemoved()) {
                tama.remove(t);
                continue;
            }
            float a = t.age(0);
            switch (t.mode()) {
                case Tama.TOBU -> {
                    if (a < t.dur()) break;
                    if (t.shu() == Sora.YA) ya(t);
                    else if (t.shu() == Sora.SHAKU || t.shu() == Sora.YONSHAKU) waza.tsuita(t);
                    else {
                        t.go(Tama.JIRI, t.count, t.to(), t.to());
                        soundAt(t.position(), "yasha.tama.jiri", 1, 1);
                    }
                }
                case Tama.JIRI -> {
                    if (a >= t.dur()) wareru(t);
                }
                case Tama.KAESU -> {
                    if (a < t.dur()) break;
                    if (t.shu() == Sora.SHAKU || t.shu() == Sora.YONSHAKU) waza.kaetta(t);
                    else atatta(t, t.shu() == Sora.YA ? KIZU_JUTSU : KIZU_TAMA);
                }
                case Tama.OCHIRU -> {
                    if (a >= t.dur()) waza.tsuita(t);
                }
                case Tama.HASHIRU -> hashiru(t, a);
                default -> { }
            }
        }
        long now = level().getGameTime();
        for (Iterator<Nokori> i = nokori.iterator(); i.hasNext(); ) {
            Nokori n = i.next();
            int t = (int) (now - n.since);
            if (n.shu == Sora.YANAGI) {
                if (t > Sora.YANAGI_NAGA) {
                    i.remove();
                    continue;
                }
                if (t % 10 == 0) for (ServerPlayer p : foes()) {
                    Vec3 d = p.position().subtract(n.at);
                    if (d.horizontalDistance() < Sora.HIRO[Sora.YANAGI] && d.y > -1 && d.y < 6) hit(0.22).from(mae(p)).style(Hit.Style.LIGHT).knockback(0).fire(30).apply(p);
                }
            } else {
                if (t > Sora.HACHI_NAGA) {
                    i.remove();
                    continue;
                }
                for (int k = 0; k < Sora.HACHI_KAZU; k++) {
                    Vec3 b = n.at.add(Sora.hachi(n.tane, k, t));
                    for (ServerPlayer p : foes()) {
                        if (p.position().subtract(b).horizontalDistance() < 0.75 && uki(p) < 0.9 && Math.abs(p.getY() - n.at.y) < 1.6) hit(0.55).from(b).style(Hit.Style.LIGHT).knockback(0.35).every("yasha_hachi", 10).apply(p);
                    }
                }
            }
        }
    }

    /** 玉が割れた。種ごとの広さで傷を負わせる */
    void wareru(Tama t) {
        int k = t.shu();
        Vec3 at = floor(t.position());
        fx("yasha/tama/hana").pos(at).params(k, t.tane(), 0).send();
        for (ServerPlayer p : foes()) {
            Vec3 d = p.position().subtract(at);
            double r = d.horizontalDistance();
            if (r > Sora.HIRO[k] || d.y < -2 || d.y > (k == Sora.SHAKU ? 7 : 4.6) || k == Sora.HACHI || k == Sora.YANAGI) continue;
            // 牡丹は中が空いている
            if (k == Sora.BOTAN && r < Sora.BOTAN_NAKA) {
                fx("yasha/tama/naka").pos(p.position()).target(p).send();
                continue;
            }
            hit(k == Sora.SHAKU ? 1.55 : 1.0).from(at.add(0, 0.5, 0)).style(Hit.Style.HEAVY).knockback(0.7).launch(0.42).fire(40).apply(p);
        }
        if (k == Sora.YANAGI || k == Sora.HACHI) nokori.add(new Nokori(at, k, t.tane(), level().getGameTime()));
        kesu(t);
    }

    void kesu(Tama t) {
        tama.remove(t);
        t.discard();
    }

    /** 打ち返された玉が、凧に当たった */
    void atatta(Tama t, int n) {
        fx("yasha/tama/hana").pos(self.position().add(0, 0.7, 0)).params(t.shu() == Sora.YA ? Sora.KIKU : t.shu(), t.tane(), 1).send();
        kesu(t);
        self.setHealth(self.getHealth() - self.getMaxHealth() * 0.012F);
        clip("tamao_yureru");
        say("kaesareta", 260);
        kizu(n);
    }

    /** 玉が打たれた。@return 当たったか */
    boolean tama(Tama t, ServerPlayer by) {
        int k = t.shu();
        if (k == Sora.NEZUMI) {
            fx("yasha/tama/nezumi_shi").pos(t.position()).send();
            kesu(t);
            return true;
        }
        if (k == Sora.SHAKU || k == Sora.YONSHAKU) return waza.utareta(t, by);
        fx("yasha/tama/kaesu").pos(t.position()).entity(by).params(k).send();
        t.fly(Tama.KAESU, t.position(), self.position(), 1.2, Mth.clamp((int) (t.distanceTo(self) * 1.1), 8, 18));
        return true;
    }

    /** 龍勢が着いた。弾けば、来た道を戻る */
    private void ya(Tama t) {
        Vec3 at = t.to(), dir = at.subtract(t.from()).normalize();
        boolean[] parried = {false};
        for (ServerPlayer p : foes()) {
            if (p.position().add(0, 0.9, 0).distanceTo(at) > Sora.HIRO[Sora.YA] + 0.4) continue;
            hit(0.7).from(p.position().subtract(dir.scale(2))).style(Hit.Style.SLASH).knockback(0.3).fire(40).then((w, r) -> parried[0] |= r.guard() == dev.kiso.ninkai.combat.Guard.Result.PARRIED).apply(p);
        }
        if (parried[0]) {
            fx("yasha/tama/kaesu").pos(at).params(Sora.YA).send();
            t.fly(Tama.KAESU, at, self.position(), 0.4, 9);
            return;
        }
        fx("yasha/tama/hana").pos(at).params(Sora.YA, t.tane(), 0).send();
        kesu(t);
    }

    /** 鼠花火。地を這って追ってくる。高い所へは来られない */
    private void hashiru(Tama t, float a) {
        ServerPlayer foe = null;
        double near = 24;
        for (ServerPlayer p : foes()) if (p.position().subtract(t.position()).horizontalDistance() < near) {
            near = p.position().subtract(t.position()).horizontalDistance();
            foe = p;
        }
        if (a >= t.dur()) {
            fx("yasha/tama/nezumi_shi").pos(t.position()).send();
            kesu(t);
            return;
        }
        if (foe != null) {
            Vec3 w = way(t.position(), foe.position());
            t.run = t.run.lengthSqr() < 0.01 ? w : t.run.lerp(w, 0.13).normalize();
            if (near < 0.95 && uki(foe) < 0.9 && Math.abs(foe.getY() - t.getY()) < 1.4) {
                hit(0.5).from(t.position()).style(Hit.Style.LIGHT).knockback(0.35).launch(0.22).fire(30).apply(foe);
                fx("yasha/tama/hana").pos(t.position()).params(Sora.NEZUMI, t.tane(), 0).send();
                kesu(t);
                return;
            }
        }
        Vec3 r = new Vec3(-t.run.z, 0, t.run.x).scale(Math.sin(a * 0.7 + t.tane()) * 0.13), p = floor(t.position().add(t.run.scale(0.275)).add(r));
        t.setPos(p.x, p.y + 0.14, p.z);
    }

    void clear() {
        for (Tama t : tama) t.discard();
        tama.clear();
        nokori.clear();
        yon = null;
    }

    // ------------------------------------------------------------ 凧

    /** 糸巻きは、凧の下を少し遅れて滑ってくる */
    private void itoTick() {
        if (ito == null || ito.isRemoved()) ito = Itomaki.put(self);
        if (ito.mode() != Itomaki.HIKU) return;
        Vec3 g = floor(self.position().subtract(v.multiply(9, 0, 9))), d = g.subtract(ito.position()).multiply(1, 0, 1);
        double l = d.length(), s = Math.min(0.36, l * 0.10);
        Vec3 p = l < 0.05 ? ito.position() : ito.position().add(d.scale(s / l));
        p = floor(p);
        ito.setPos(p.x, Mth.lerp(0.5, ito.getY(), p.y + 0.05), p.z);
    }

    /** 糸が斬られた */
    boolean ito(ServerPlayer by) {
        if (self.move() != 0 && !TamaoWaza.is(self.move())) return false;
        fx("yasha/tama/ito").pos(ito.position()).entity(by).params(kizu + KIZU_ITO).send();
        // 驚いて跳ね、離れた所へ落ちる
        Vec3 p = floor(ito.position().add(way(by.position(), ito.position()).yRot(chance(0.5) ? 0.7F : -0.7F).scale(3.4)));
        ito.setPos(p.x, p.y + 0.05, p.z);
        say("ito", 300);
        kizu(KIZU_ITO);
        return true;
    }

    void kizu(int n) {
        int m = self.move();
        if (m == OCHIRU || m == HARIKAE || m == SAIGO || self.scene() != Yasha.Scene.FIGHT) return;
        kizu += n;
        if (ito != null) ito.kizu(Math.min(YABURE, kizu));
        fx("yasha/tama/yabure").params(Math.min(YABURE, kizu)).send();
        if (kizu >= YABURE) ochi();
    }

    /** 凧が破れ、くるくると墜ちる */
    void ochi() {
        waza.cancel();
        takai = false;
        kizu = YABURE;
        from = self.position();
        Vec3 c = from.add(v.multiply(8, 0, 8)), h = c.subtract(self.home()).multiply(1, 0, 1);
        if (h.horizontalDistance() > 15) c = self.home().add(h.normalize().scale(15));
        to = floor(c);
        act(OCHIRU);
        clip("tamao_ochiru");
        if (ito != null) {
            Vec3 k = floor(to.add(new Vec3(1.9, 0, 0).yRot(random.nextFloat() * 6)));
            ito.kizu(YABURE);
            ito.setPos(k.x, k.y, k.z);
            ito.go(Itomaki.KIRETA, OCHI, from, k);
        }
        fx("yasha/tama/ochiru").pos(to).params(OCHI).send();
        speak("ochiru");
    }

    private void ochiru() {
        if (age <= OCHI) {
            double u = (double) age / OCHI, a = u * 9;
            Vec3 p = from.lerp(to, u).add(Math.cos(a) * 1.3 * u * (1 - u) * 4 * 0.5, (from.y - to.y) * (u - u * u) * 0.5, Math.sin(a) * 1.3 * u * (1 - u) * 4 * 0.5);
            oku(p);
            if (age == OCHI) {
                clip("tamao_hetaru");
                fx("yasha/tama/shirimochi").pos(to).send();
            }
            return;
        }
        oku(to);
        if (age == OCHI + 34) speak("jimen");
        if (age >= OCHI + HETARU) {
            v = Vec3.ZERO;
            act(HARIKAE);
            clip("tamao_harikae");
            if (ito != null) ito.go(Itomaki.HARIKAE, HARI, self.position(), ito.position());
        }
    }

    // ------------------------------------------------------------ 傷

    @Override
    public float hurt(DamageSource source, float amount) {
        int m = self.move();
        if (m == SAIGO || m == HARIKAE) return 0;
        if (m == OCHIRU) return age < OCHI ? amount : amount * 1.35F;
        if (TamaoWaza.is(m)) return waza.hurt(source, amount);
        if (!takai || !(source.getEntity() instanceof LivingEntity by)) return amount;
        if (by.distanceTo(self) < 5) {
            kizu(KIZU_KIRI);
            // 三度斬られたら、手筒の勢いで離れる
            if (++kiri >= 3 && self.move() == 0 && by instanceof ServerPlayer p) {
                kiri = 0;
                waza.begin(TamaoWaza.TEZUTSU, p);
            }
            return amount * 1.15F;
        }
        // 下からの術は、凧が盾になる。代わりに紙が焦げる
        kizu(KIZU_JUTSU);
        return amount * 0.55F;
    }

    @Override
    public boolean act(Clash.Act act, Quarter q) {
        if (act != Clash.Act.COLLAPSE) return false;
        clip("tamao_yureru");
        kizu(24);
        return true;
    }

    // ------------------------------------------------------------ 最後の四尺玉

    @Override
    public boolean yields(LivingEntity by) {
        if (self.move() == SAIGO) return false;
        waza.cancel();
        clear();
        takai = false;
        act(SAIGO);
        clip("tamao_yobu");
        kaeshita = 0;
        yonStep = 0;
        yonAt = YON_AGE;
        if (tries++ > 0) yonAt = 24;
        if (ito != null) {
            ito.kizu(0);
            ito.go(Itomaki.SHIMAU, 1, Vec3.ZERO, Vec3.ZERO);
        }
        kizu = 0;
        center = floor(self.home());
        speak("ichi");
        return false;
    }

    /** yonStep: 0=打ち上げを待つ 1=昇る 2=天で黙っている 3=落ちてくる 4=外した 5=咲いた */
    private void saigo(ServerPlayer foe) {
        Vec3 a = foe.position().subtract(way(foe).scale(8.5));
        tobu(new Vec3(a.x, ground(a).y + 2.2, a.z), 0.24, 0.12);
        face(yonStep == 3 && yon != null ? yon.position() : foe.position(), 10);
        int t = age - yonAt;
        if (t < 0) return;
        switch (yonStep) {
            case 0 -> {
                Vec3 g = floor(self.position().add(way(foe).scale(2.5)));
                yon = Tama.put(self, Sora.YONSHAKU, g.add(0, 1, 0));
                add(yon);
                yon.fly(Tama.TOBU, g.add(0, 1.4, 0), g.add(0, YON_TEN, 0), 0, YON_NOBORU);
                clip("tamao_utsu");
                fx("yasha/tama/uchiage").pos(g).params(YON_NOBORU).send();
                susumu(1, YON_NOBORU + 26);
            }
            case 1 -> {
                if (kaeshita == 0) speak("are");
                yonStep = 2;
            }
            case 2 -> {
                Vec3 w = way(foe.position(), self.position()).yRot((chance(0.5) ? 1 : -1) * (0.7F + random.nextFloat())), g = floor(foe.position().add(w.scale(kaeshita == 0 ? 3 : 5.2)));
                int d = YON_OCHI[Math.min(kaeshita, 2)];
                yon.fly(Tama.OCHIRU, g.add(0, YON_TEN, 0), g.add(0, 1.35, 0), 0, d);
                fx("yasha/tama/kage").pos(g).params(d, 3.4F).send();
                yonStep = 3;
            }
            case 4 -> {
                yon.fly(Tama.TOBU, yon.position(), yon.position().add(0, YON_TEN, 0), 0, YON_NOBORU);
                fx("yasha/tama/uchiage").pos(floor(yon.position())).params(YON_NOBORU).send();
                clip("tamao_utsu");
                yonStep = 1;
                yonAt = age + YON_NOBORU + 8;
            }
            case 5 -> self.concede(foe);
            default -> { }
        }
    }

    private void susumu(int step, int wait) {
        yonStep = step;
        yonAt = age + wait;
    }

    /** 四尺玉が、打たれずに地に着いた */
    void yonOchita(Tama t) {
        if (yonStep != 3) return;
        Vec3 g = floor(t.position());
        fx("yasha/tama/fuhatsu").pos(g).send();
        for (ServerPlayer p : foes()) {
            Vec3 d = p.position().subtract(g);
            if (d.horizontalDistance() < 3.4 && Math.abs(d.y) < 3) hit(0.9).from(g).style(Hit.Style.HEAVY).knockback(0.9).launch(0.4).apply(p);
        }
        t.go(Tama.MATSU, 1, g.add(0, 1.35, 0), g.add(0, 1.35, 0));
        speak("mada");
        self.setHealth(self.getHealth() + self.getMaxHealth() * 0.02F);
        susumu(4, 30);
    }

    /** 四尺玉が、下から打ち返された */
    boolean yonUtareta(Tama t, ServerPlayer by) {
        if (yonStep != 3 || t.getY() > floor(t.position()).y + YON_UTSU) return false;
        kaeshita++;
        fx("yasha/tama/yon_kaesu").pos(t.position()).entity(by).params(kaeshita).send();
        Vec3 g = floor(t.position());
        boolean last = kaeshita >= 3;
        t.fly(Tama.TOBU, t.position(), g.add(0, last ? YON_TEN + 16 : YON_TEN, 0), 0, last ? 50 : 34);
        if (last) {
            clip("tamao_miageru");
            speak("agare");
            fx("yasha/tama/yonshaku").pos(g.add(0, YON_TEN + 16, 0)).params(52).send();
            susumu(5, 66);
        } else {
            clip("tamao_warau");
            say("ikkai", 1);
            susumu(1, 40);
        }
        return true;
    }

    // ------------------------------------------------------------ 段

    @Override
    public void shifting(int to, int t) {
        if (t == 0) {
            waza.cancel();
            clear();
            kizu = 0;
            if (ito != null) {
                ito.kizu(0);
                ito.go(Itomaki.SHIMAU, 1, Vec3.ZERO, Vec3.ZERO);
            }
            from = self.position();
            this.to = floor(self.home());
            clip(to == 2 ? "tamao_yobu" : "tamao_warau");
        }
        // 場の真ん中へ、ふわりと上がる
        double u = Math.min(1, t / 40.0);
        u = u * u * (3 - 2 * u);
        oku(from.lerp(this.to.add(0, to == 2 ? 3.4 : 2.4, 0), u));
        if (self.getTarget() != null) face(self.getTarget().position(), 6);
        if (t == 30) speak("shift" + to);
        if (to == 3 && t == 52) clip("tamao_yobu");
    }

    @Override
    public void phase(int n) {
        rest = 0;
        order = 0;
        fukuro.clear();
        takai = true;
        kawaru = 200;
    }

    @Override
    public void farewell(int t) {
        LivingEntity foe = self.getTarget();
        if (t == 0) {
            waza.cancel();
            clear();
            nokori.clear();
            if (ito != null) ito.go(Itomaki.OITA, 1, Vec3.ZERO, Vec3.ZERO);
            clip("tamao_miageru");
            from = self.position();
            Vec3 w = foe == null ? Vec3.ZERO : foe.position().subtract(way(foe).scale(3.0));
            to = floor(foe == null ? from : w);
        }
        // 初めて、自分から降りる
        double u = Mth.clamp((t - 24) / 34.0, 0, 1);
        u = u * u * (3 - 2 * u);
        oku(from.lerp(to, u));
        if (foe != null && t < Sora.SENKOU_OWARI) face(foe.position(), 5);
        if (t == 52) clip("tamao_suwaru");
        if (t == 62) speak("suwaru");
        if (t == Sora.SENKOU_TOMOSU) fx("yasha/tama/senkou").target(foe).send();
        if (t == Sora.SENKOU_BOTAN + 10) speak("wakare1");
        if (t == Sora.SENKOU_YANAGI) speak("wakare2");
        if (t == Sora.SENKOU_OWARI + 6) katazuke();
    }

    @Override
    public void leaving(int t) {
        if (t == 0) {
            waza.cancel();
            clear();
            clip("tamao_agaru");
            from = self.position();
            if (ito != null) ito.go(Itomaki.SHIMAU, 1, Vec3.ZERO, Vec3.ZERO);
            katazuke();
        }
        double u = Math.max(0, t - 24) / 66.0;
        Vec3 f = Vec3.directionFromRotation(0, self.getYRot());
        oku(from.add(0, 16 * u * u + 0.6 * Math.min(1, t / 20.0), 0).subtract(f.scale(18 * u * u)));
    }

    // ------------------------------------------------------------ 生きている

    @Override
    public void taunted(ServerPlayer by) {
        if (say("taunt", 400) && self.move() == 0) {
            act(WARAU);
            clip("tamao_warau");
        }
    }

    @Override
    public void healed(ServerPlayer by, float amount) {
        if (say("heal", 500)) nageIn = Math.min(nageIn, 14);
    }

    @Override
    public void cast(ServerPlayer by, Jutsu jutsu) {
        // 水を浴びれば、火は湿る。近くで鳴っている導火線が消える
        if (jutsu.school() == School.SUITON) for (Tama t : List.copyOf(tama)) {
            if (t.mode() != Tama.JIRI || t.distanceTo(by) > 9 || t.shu() == Sora.SHAKU || t.shu() == Sora.YONSHAKU) continue;
            fx("yasha/tama/shikeru").pos(t.position()).send();
            kesu(t);
        }
        say(jutsu.school() == School.SUITON ? "suiton" : jutsu.school() == School.KATON ? "katon" : jutsu.school() == School.FUTON ? "futon" : "cast", 900);
    }

    @Override
    public void felled(ServerPlayer who) {
        speak("felled");
    }

    @Override
    public void finished(LivingEntity by) {
        rest = Math.max(rest, 50);
        // 決め手を受けると、凧が大きく裂ける
        if (self.move() != OCHIRU) kizu(60);
    }

    /** 0=高く回って待つ 1=低く降りて待つ 2=墜ちる 3=笑う 4=糸を斬られる 6=最後の四尺玉 7=玉を片付ける 10〜=その段の n-10 番目の型 30〜39=返し・遠間・大技（{@link TamaoWaza} の 10〜19） 40〜43=その種の玉を投げる */
    @Override
    public void cue(int n) {
        rest = HOLD;
        still = n <= 1 || n >= 60;
        if (!(self.getTarget() instanceof ServerPlayer p) || migaruCue(n)) return;
        if (n == 0) {
            act(0);
            agaru(HOLD);
        } else if (n == 1) {
            act(0);
            oriru(HOLD);
        } else if (n == 2) ochi();
        else if (n == 3) taunted(p);
        else if (n == 4) kizu(KIZU_ITO);
        else if (n == 6) {
            tries = 0;
            yields(p);
        } else if (n == 7) clear();
        else if (n >= 30 && n < 40) waza.begin(n - 20, p);
        else if (n >= 40 && n < 44) nage(n - 40, floor(p.position()), 26, 30);
        else if (n >= 10) {
            takai = false;
            only(p, n - 10);
        }
    }
}
