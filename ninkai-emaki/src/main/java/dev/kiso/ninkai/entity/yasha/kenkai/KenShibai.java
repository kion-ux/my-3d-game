package dev.kiso.ninkai.entity.yasha.kenkai;

import dev.kiso.ninkai.combat.Hit;
import dev.kiso.ninkai.combat.clash.Beat;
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
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Deque;
import java.util.List;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

/**
 * 硯海の戦い。試されるのは「読む」こと。
 * <ul>
 * <li>一の段「白紙」: 身の丈の大筆の打ち合い。型の終わりの一点が地に落ちると、そこに字が書かれ、乾くと本当になる。弾けば書けない。滑り込めば擦れて消える
 * <li>二の段「墨」: 硯の墨を世界に流す。天の大筆が、升の中に字を書く。先に見せられる字が分かれば、次の画がどこへ落ちるか分かる
 * <li>三の段「紺紙金泥」: 紙を裏返す。金の字の命じるとおりに刃が来る
 * <li>体力が尽きると座り、最後の一行を書く。跳・伏・止・進と来て、斬。そのとおりに動けた者にだけ、朱で丸をくれる
 * </ul>
 * 字は硯海にも効く。弾かれて退がった先や、誘い出された足元に、自分の字があれば掛かる。
 */
public final class KenShibai extends Enmoku {
    /** 芸の番号。見せる側と揃える（{@link KenWaza} の 10〜19 も） */
    public static final int KUZURE = 2, KAKU = 3, SORA = 4, SUBERU = 5, NEMURU = 6, UKU = 7, MOERU = 8, TSUBURE = 9, TOMARU = 20, ICHI = 21, WARAU = 22;
    /** 一字書く: 最後の一画・足元を追うのをやめる・字の広さ */
    public static final int KAKU_OWARI = 36, KAKU_TOME = 28;
    public static final double KAKU_HIRO = 3.1, UCHI_HIRO = 2.1;
    /** 宙に浮いている長さ */
    public static final int UKI_NAGA = 54;

    // ---- 最後の一行
    /** 座って筆を取るまで・書いてから効くまで・一字に応える長さ・朱が入るまで・次の字まで */
    public static final int GYOU_HAJIME = 66, GYOU_KAKU = 14, GYOU_SHU = 6, GYOU_TSUGI = 26;
    private static final int[] GYOU_MACHI = {44, 40, 36, 34, 48};
    /** 字: 跳 伏 止 進 斬 */
    public static final int TOBE = 0, FUSE = 1, TOMARE = 2, SUSUME = 3, KIRE = 4;
    public static final String GYOU = "跳伏止進斬";

    private static final Beat YOKO = Beat.of("ken_yoko", 17, Quarter.RIGHT_UP, 1.0), KAESU = Beat.of("ken_kaesu", 14, Quarter.LEFT_UP, 0.9), TATE = Beat.of("ken_tate", 21, Quarter.RIGHT_UP, 1.4), HANE = Beat.of("ken_hane", 14, Quarter.LEFT_DOWN, 0.9), MAWARI = Beat.of("ken_mawari", 19, Quarter.RIGHT_DOWN, 1.2),
        ASHI = Beat.of("ken_ashi", 25, Quarter.RIGHT_DOWN, 1.2, Beat.Kind.SWEEP), TSUKI = Beat.of("ken_tsuki", 24, Quarter.RIGHT_UP, 1.4, Beat.Kind.THRUST);
    /** 型の終わりの一点。地に落ちれば、そこに字が書かれる */
    private static final Beat TEN = Beat.of("ken_ten", 19, Quarter.LEFT_UP, 1.1);
    private static final float KAKERU = 1.05F;
    private static final Pattern KAISHO = Pattern.of("kaisho", YOKO, KAESU, TATE, TEN),
        GYOUSHO = Pattern.of("gyousho", Beat.of("ken_yoko", 15, Quarter.RIGHT_UP, 0.8), Beat.of("ken_kaesu", 11, Quarter.LEFT_UP, 0.8), HANE, TATE),
        SOUSHO = Pattern.of("sousho", Beat.of("ken_kaesu", 14, Quarter.LEFT_UP, 0.65), Beat.of("ken_yoko", 9, Quarter.RIGHT_UP, 0.65), Beat.of("ken_kaesu", 9, Quarter.LEFT_DOWN, 0.65), Beat.of("ken_mawari", 14, Quarter.RIGHT_DOWN, 0.9), TEN),
        REISHO = Pattern.of("reisho", Beat.of("ken_mawari", 25, Quarter.RIGHT_DOWN, 1.3), Beat.of("ken_mawari", 25, Quarter.LEFT_DOWN, 1.3), TEN),
        TENSHO = Pattern.of("tensho", Beat.of("ken_tsuki", 23, Quarter.RIGHT_UP, 1.0, Beat.Kind.THRUST), Beat.of("ken_tsuki", 19, Quarter.LEFT_UP, 1.0, Beat.Kind.THRUST), Beat.of("ken_tate", 22, Quarter.RIGHT_UP, 1.4)),
        TOME = Pattern.of("tome", YOKO, Beat.of("ken_tate", 34, Quarter.RIGHT_UP, 1.6), TEN),
        HARAI = Pattern.of("harai", Beat.of("ken_tate", 19, Quarter.RIGHT_UP, 1.0), ASHI, HANE),
        KASURE = Pattern.of("kasure", Beat.of("ken_yoko", 17, Quarter.RIGHT_UP, 0.6), Beat.of("ken_kaesu", 9, Quarter.LEFT_UP, 0.6), Beat.of("ken_yoko", 8, Quarter.RIGHT_DOWN, 0.6), Beat.of("ken_kaesu", 8, Quarter.LEFT_DOWN, 0.6), Beat.of("ken_ten", 27, Quarter.LEFT_UP, 1.2)),
        TENTEN = Pattern.of("tenten", Beat.of("ken_ten", 16, Quarter.LEFT_UP, 0.6), Beat.of("ken_ten", 10, Quarter.RIGHT_UP, 0.6), Beat.of("ken_ten", 10, Quarter.LEFT_UP, 0.6), TSUKI),
        SOROE = Pattern.of("soroe", HANE, Beat.of("ken_yoko", 25, Quarter.RIGHT_UP, 1.2), Beat.of("ken_kaesu", 11, Quarter.LEFT_UP, 0.8), TATE),
        HISSEI = Pattern.of("hissei", Beat.of("ken_yoko", 16, Quarter.RIGHT_UP, 0.6), Beat.of("ken_kaesu", 9, Quarter.LEFT_UP, 0.6), Beat.of("ken_hane", 10, Quarter.LEFT_DOWN, 0.6), Beat.of("ken_mawari", 14, Quarter.RIGHT_DOWN, 0.9), Beat.of("ken_ten", 13, Quarter.LEFT_UP, 0.6), Beat.of("ken_kaesu", 10, Quarter.LEFT_UP, 0.6), Beat.of("ken_ashi", 22, Quarter.RIGHT_DOWN, 1.0, Beat.Kind.SWEEP),
            Beat.of("ken_tate", 21, Quarter.RIGHT_UP, 1.6), TEN);
    private static final Rank ONE = Rank.BOSS.with(KAISHO, GYOUSHO, REISHO, TOME, HARAI), TWO = Rank.BOSS.with(KAISHO, GYOUSHO, SOUSHO, TENSHO, HARAI, KASURE, TENTEN, SOROE).pace(0.95F),
        THREE = Rank.BOSS.with(SOUSHO, REISHO, TENSHO, TOME, KASURE, TENTEN, SOROE, HISSEI).pace(0.87F);
    private static final int[][] JUN = {{KenWaza.YOJI, KAKU, KenWaza.SANSUI, KAKU, KenWaza.NAGASHI, KAKU},
        {KenWaza.TENCHI, SORA, KenWaza.SANSUI, KAKU, KenWaza.YOJI, SORA, KenWaza.NAGASHI, KAKU},
        {KenWaza.KONDEI, SORA, KenWaza.NAGASHI, KenWaza.YOJI, SORA, KenWaza.TENCHI, KAKU, KenWaza.SANSUI, SORA}};
    /** 性分: 年寄りは跳ね回らない。半身でかわし、ときどき消える */
    private static final Migaru.Kuse[] KUSE = {new Migaru.Kuse(4, 1, 0.5, 0, 1.5, 0, false, 150, 230), new Migaru.Kuse(4, 2, 1, 0.3, 2, 0, false, 120, 190), new Migaru.Kuse(3, 3, 2, 0.6, 3, 0.3, false, 90, 150)};
    private static final Moji[][] FUDE = {{Moji.SUBERU, Moji.OMOI, Moji.MOERU, Moji.TOMARU}, {Moji.SAKASA, Moji.SUBERU, Moji.NEMURU, Moji.MOERU, Moji.OMOI, Moji.TOMARU}, {Moji.SAKASA, Moji.MOERU, Moji.NEMURU, Moji.OMOI, Moji.SUBERU, Moji.TOMARU, Moji.NASHI}};

    final KenJi ji;
    private final KenWaza waza;
    /** 書く字の袋。尽きたら詰め直す */
    private final Deque<Moji> bag = new ArrayDeque<>();
    /** 型の終わりの一点が落ちるまで（-1 なら書かない） */
    private int dropIn = -1;
    /** 弾かれて退がる向きと残り */
    private Vec3 osareru = Vec3.ZERO;
    private int osare;
    private int side = 1;

    // ---- 最後の一行
    private final List<Integer> gyou = new ArrayList<>();
    private int tries, line, at, misses;
    private boolean live, kitta;
    private Vec3 stood = Vec3.ZERO;
    private int fused;

    public KenShibai(Yasha self) {
        super(self);
        ji = new KenJi(this);
        waza = new KenWaza(this);
    }

    @Override
    public Rank rank(int phase) {
        return phase == 1 ? ONE : phase == 2 ? TWO : THREE;
    }

    @Override
    public double reach() {
        return 4.7;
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
    protected Migaru.Kuse kuse() {
        return KUSE[Mth.clamp(self.phase(), 1, 3) - 1];
    }

    @Override
    protected boolean restless() {
        return !still;
    }

    @Override
    public boolean open() {
        int m = self.move();
        return m == KUZURE || m >= SUBERU && m <= TSUBURE || m == TOMARU || waza.open();
    }

    /** 「無」の中には、何も届かない */
    @Override
    public boolean hides(ServerPlayer p) {
        return ji.nashi(p.position());
    }

    @Override
    protected boolean kaeshi(ServerPlayer foe, Migaru.How how) {
        return waza.kaeshi(foe, how);
    }

    @Override
    protected boolean ranged(ServerPlayer foe) {
        waza.begin(chance(0.5) ? KenWaza.HASHIRI : KenWaza.TSUBUTE, foe);
        return true;
    }

    // ------------------------------------------------------------ 出会い

    /** 白い紙の奥から歩いてくる長さ（ブロック / tick） */
    public static final double WALK = 0.058;

    private int walk() {
        return self.fullArrival() ? 100 : 28;
    }

    @Override
    public void setting() {
        center = self.position();
        Vec3 b = ground(center.subtract(Vec3.directionFromRotation(0, self.getYRot()).scale(walk() * WALK)));
        self.teleportTo(b.x, b.y, b.z);
    }

    /** 真っ白に抜けた世界を、墨の足跡を残して歩いてくる。立ち止まって、宙に自分の名を書く */
    @Override
    public void arriving(int t) {
        int walk = walk();
        walkIn(t, walk, WALK);
        if (t == walk + 4) clip("ken_kaku", self.fullArrival() ? 0.8F : 1);
    }

    @Override
    public void bowing(int t) {
        LivingEntity foe = self.getTarget();
        if (foe != null) face(foe.position(), 4);
        if (t == 0) clip("ken_rei");
        if (t == 24) speak("rei");
    }

    @Override
    public void begin(boolean struck) {
        self.getNavigation().stop();
        rest = struck ? 200 : 240;
        speak(struck ? "struck" : "begin");
    }

    // ------------------------------------------------------------ 戦う

    @Override
    public void tick(ServerPlayer foe) {
        ji.tick();
        if (osare > 0) {
            osare--;
            drift(osareru);
        }
        if (foe == null) return;
        int m = self.move();
        if (KenWaza.is(m)) {
            waza.tick(foe);
            return;
        }
        switch (m) {
            case KUZURE, SUBERU, MOERU, TSUBURE -> {
                if (age >= (m == SUBERU ? 80 : m == MOERU ? 68 : 74)) {
                    act(0);
                    back(30);
                }
            }
            case NEMURU -> {
                if (age >= 110) wake();
            }
            case UKU -> uku();
            case TOMARU -> {
                if (age >= 56) {
                    act(0);
                    back(20);
                }
            }
            case KAKU -> kaku(foe);
            case SORA -> sora(foe);
            case WARAU -> {
                if (age >= 44) act(0);
            }
            case ICHI -> ichi(foe);
            default -> free(foe);
        }
    }

    private void free(ServerPlayer foe) {
        if (stunned() || still) {
            dropIn = -1;
            return;
        }
        if (dropIn >= 0 && dropIn-- == 0) drop(foe);
        ji.fumu();
        if (self.move() != 0) return;
        if (next(foe)) return;
        double d = self.distanceTo(foe);
        if ((d < 5 || brain().awake() && d < 6.6) && exchange(foe, 7)) return;
        leaveExchange();
        dropIn = -1;
        self.getNavigation().stop();
        face(foe.position(), 9);
        Vec3 w = way(foe);
        // 急がない。すり足で寄り、ときどき横へ回って字の乾きを待つ
        boolean wait = ji.count() > 0 && age % 120 < 50 && d < 9;
        if (wait) {
            if (!drift(new Vec3(-w.z, 0, w.x).scale(0.07 * side))) side = -side;
        } else if (d > 4.4) drift(w.scale(d > 9 ? 0.20 : 0.145));
    }

    /** 次に書く字 */
    Moji fude() {
        if (bag.isEmpty()) {
            List<Moji> l = new ArrayList<>(List.of(FUDE[Mth.clamp(self.phase(), 1, 3) - 1]));
            Collections.shuffle(l, new java.util.Random(random.nextLong()));
            bag.addAll(l);
        }
        return bag.poll();
    }

    @Override
    public boolean swing(Beat b, int hitIn) {
        dropIn = b.anim().equals("ken_ten") && b.power() >= KAKERU ? hitIn + 1 : -1;
        return false;
    }

    /** 型の終わりの一点が落ちた。二人の間に一字 */
    private void drop(ServerPlayer foe) {
        dropIn = -1;
        Vec3 f = Vec3.directionFromRotation(0, self.getYRot());
        ji.write(fude(), self.position().add(f.scale(3.0)), UCHI_HIRO, foe.position());
        say("kaku", 700);
    }

    private void kaku(ServerPlayer foe) {
        if (age < KAKU_TOME) {
            face(foe.position(), 14);
            center = foe.position();
        }
        if (age == KAKU_OWARI) {
            ji.write(fude(), center, KAKU_HIRO, foe.position());
            sound("yasha.ken.kaku_haya", 1, 0.8F);
        }
        if (age >= 54) after(between(120, 170));
    }

    /** 空に二字三字と書き、相手の足元と、行く先へ落とす */
    private void sora(ServerPlayer foe) {
        if (age < 26) face(foe.position(), 14);
        if (age == 34) {
            Vec3 at = foe.position(), go = foe.getDeltaMovement().multiply(1, 0, 1);
            go = go.lengthSqr() < 0.004 ? way(foe).yRot(chance(0.5) ? 1.4F : -1.4F) : go.normalize();
            ji.write(fude(), at, 2.4, self.position().add(way(foe).scale(40)));
            ji.write(fude(), at.add(go.scale(5.2)), 2.4, self.position().add(way(foe).scale(40)));
            if (self.phase() >= 3) ji.write(fude(), at.add(go.scale(2.6)).add(go.yRot(Mth.HALF_PI).scale(chance(0.5) ? 4.6 : -4.6)), 2.4, self.position().add(way(foe).scale(40)));
        }
        if (age >= 50) after(between(120, 170));
    }

    @Override
    protected void perform(int m, ServerPlayer foe) {
        dropIn = -1;
        switch (m) {
            case KAKU, SORA -> {
                self.getNavigation().stop();
                center = foe.position();
                act(m);
                clip(m == KAKU ? "ken_kaku" : "ken_sora");
            }
            default -> waza.begin(m, foe);
        }
    }

    // ------------------------------------------------------------ 自分の字

    /** 自分の字に掛かってよい時か。大技と最後の一行の間は、足元を見ている */
    boolean ukatsu() {
        int m = self.move();
        return !still && (m == 0 || m == KAKU || m == SORA) && self.scene() == Yasha.Scene.FIGHT;
    }

    /** 自分の字が効いた */
    void jibun(Moji m) {
        dropIn = -1;
        leaveExchange();
        act(switch (m) {
            case SUBERU -> SUBERU;
            case NEMURU -> NEMURU;
            case SAKASA -> UKU;
            case MOERU -> MOERU;
            case OMOI -> TSUBURE;
            default -> TOMARU;
        }, m.ordinal());
        switch (m) {
            case SUBERU -> clip("ken_suberu");
            case NEMURU -> clip("ken_nemuru");
            case SAKASA -> {
                clip("ken_uku");
                center = self.position();
                self.setNoGravity(true);
            }
            case MOERU -> {
                clip("ken_moeru");
                wound(0.015F);
            }
            case OMOI -> clip("ken_tsubureru");
            default -> clip("ken_kamae", 0.02F);
        }
        fx("yasha/ken/jibun").params(m.ordinal()).send();
        speak("jibun." + m.name().toLowerCase(java.util.Locale.ROOT));
    }

    private void uku() {
        if (age <= UKI_NAGA) {
            float u = Math.min(1, age / 14F);
            self.setPos(center.x, center.y + 2.3 * u * (2 - u) + 0.12 * Mth.sin(age * 0.2F), center.z);
            self.setDeltaMovement(Vec3.ZERO);
        }
        if (age == UKI_NAGA) {
            self.setNoGravity(false);
            clip("ken_suberu");
        }
        if (age >= UKI_NAGA + 70) {
            act(0);
            back(30);
        }
    }

    private void wake() {
        act(0);
        clip("ken_tatsu");
        back(20);
    }

    void wound(float share) {
        self.setHealth(self.getHealth() - self.getMaxHealth() * share);
    }

    /** 技を破られた・使い切った。膝をつく本物の隙 */
    void stagger(boolean say) {
        self.setNoGravity(false);
        act(KUZURE);
        clip("ken_kuzure");
        if (say) say("kuzure", 300);
    }

    /** 字を擦り消された */
    void kesareta() {
        say("kesu", 340);
    }

    /** 眠の字で眠らせた。起こすのは大筆の一撃 */
    void nemutta(ServerPlayer p) {
        say("nemutta", 200);
        if (self.move() == 0 && !busy()) waza.okosu(p);
    }

    // ------------------------------------------------------------ 最後の一行

    @Override
    public boolean yields(LivingEntity by) {
        if (self.move() == ICHI) return false;
        if (tries >= 2 || still) return true;
        tries++;
        waza.cancel();
        ji.clear();
        self.setNoGravity(false);
        self.getNavigation().stop();
        act(ICHI);
        clip("ken_kuzure");
        gyou.clear();
        List<Integer> l = new ArrayList<>(List.of(TOBE, FUSE, TOMARE));
        Collections.shuffle(l, new java.util.Random(random.nextLong()));
        gyou.addAll(l);
        gyou.add(SUSUME);
        gyou.add(KIRE);
        line = misses = 0;
        at = GYOU_HAJIME;
        live = kitta = false;
        return false;
    }

    /**
     * 座って、膝の前の紙に一字ずつ書く。書かれたとおりに動けば朱の丸、違えば墨のしっぺ。最後の字は斬。
     * 斬れと書かれている間に打てば、それで終わる
     */
    private void ichi(ServerPlayer foe) {
        if (age < 40 && age > 20) {
            Vec3 p = stand(foe.position().add(way(foe.position(), self.position()).scale(7.5)));
            if (age == 24 && p != null) self.teleportTo(p.x, p.y, p.z);
        }
        if (age == 30) clip("ken_saigo");
        if (age == 40) {
            speak("ichi");
            fx("yasha/ken/gyou").target(foe).params(gyou.size()).send();
        }
        if (age > 24) face(foe.position(), 10);
        if (age < at) return;
        int t = age - at, w = gyou.get(line), wait = GYOU_MACHI[line] - (tries > 1 ? 6 : 0);
        if (t == 0) {
            live = false;
            fused = 0;
            fx("yasha/ken/gyou_ji").target(foe).params(w, line, GYOU_KAKU, wait).send();
        }
        if (t == GYOU_KAKU) {
            live = true;
            stood = foe.position();
        }
        if (t < GYOU_KAKU) return;
        int u = t - GYOU_KAKU;
        boolean ok = false, ng = false;
        MoveState m = NinjaStatus.of(foe).move;
        switch (w) {
            case TOBE -> ok = uki(foe) > 0.45;
            case FUSE -> {
                fused = foe.isCrouching() || m == MoveState.SLIDE ? fused + 1 : 0;
                ok = fused >= 4;
            }
            case TOMARE -> {
                // 書き上がってすぐの一歩は、見逃してやる
                if (u == 7) stood = foe.position();
                if (u > 7 && (foe.position().subtract(stood).horizontalDistance() > 0.45 || uki(foe) > 0.4)) ng = true;
                ok = u >= wait - 6;
            }
            case SUSUME -> ok = self.distanceTo(foe) < stood.distanceTo(self.position()) - 1.8 || self.distanceTo(foe) < 3 && u > 4;
            default -> ok = kitta;
        }
        if (!live) return;
        if (ok) {
            live = false;
            fx("yasha/ken/shu").target(foe).params(1, line, w).send();
            if (w == KIRE) {
                self.concede(foe);
                return;
            }
            line++;
            at = age + GYOU_TSUGI;
        } else if (ng || u >= wait) {
            live = false;
            fx("yasha/ken/shu").target(foe).params(0, line, w).send();
            if (w == KIRE) {
                // 斬れなかった。もう少しだけ、書かせてもらう
                speak("mada");
                self.setHealth(self.getHealth() + self.getMaxHealth() * 0.09F);
                after(140);
                clip("ken_warau");
                return;
            }
            misses++;
            hit(0.9).from(mae(foe)).style(Hit.Style.LIGHT).knockback(0.2).apply(foe);
            say("machigai", 60);
            if (misses >= 3) line++;
            at = age + GYOU_TSUGI + 6;
        }
    }

    // ------------------------------------------------------------ 傷と崩れ

    @Override
    public float hurt(DamageSource source, float amount) {
        if (source.getEntity() instanceof ServerPlayer p && ji.nashi(p.position())) {
            say("nashi", 200);
            return 0;
        }
        int m = self.move();
        if (m == ICHI) {
            if (live && gyou.get(line) == KIRE) kitta = true;
            return 0;
        }
        if (m == NEMURU) {
            wake();
            stagger(false);
            speak("okita");
            return amount * 2.0F;
        }
        return m == KUZURE || m >= SUBERU && m <= TSUBURE || m == TOMARU ? amount * 1.35F : KenWaza.is(m) ? waza.hurt(amount) : amount;
    }

    @Override
    public boolean act(Clash.Act act, Quarter q) {
        if (act == Clash.Act.RECOIL || act == Clash.Act.RECOIL_STRONG) {
            // 弾かれた。筆が浮き、字は書けない。体は墨の上を滑って退がる
            dropIn = -1;
            osareru = Vec3.directionFromRotation(0, self.getYRot()).scale(act == Clash.Act.RECOIL_STRONG ? -0.24 : -0.13);
            osare = 6;
        }
        if (act != Clash.Act.COLLAPSE) return false;
        clip("ken_kuzure");
        osareru = Vec3.directionFromRotation(0, self.getYRot()).scale(-0.28);
        osare = 8;
        return true;
    }

    // ------------------------------------------------------------ 段

    @Override
    public void shifting(int to, int t) {
        if (t == 0) {
            waza.cancel();
            ji.clear();
            self.setNoGravity(false);
            dropIn = -1;
            osare = 0;
            clip(to == 2 ? "ken_somaru" : "ken_warau");
        }
        if (to == 2) {
            if (t == 40) speak("shift2");
        } else {
            if (t == 6) speak("shift3");
            if (t == 26) clip("ken_mekuru");
        }
    }

    @Override
    public void phase(int n) {
        rest = 0;
        order = 0;
        bag.clear();
    }

    @Override
    public void farewell(int t) {
        LivingEntity foe = self.getTarget();
        if (foe != null && t < 100) face(foe.position(), 5);
        if (t == 0) {
            waza.cancel();
            ji.clear();
            clip("ken_warau");
        }
        if (t == 50) clip("ken_wakare");
        if (t == 86) speak("wakare1");
        if (t == 164) speak("wakare2");
    }

    @Override
    public void leaving(int t) {
        if (t == 0) {
            waza.cancel();
            ji.clear();
            self.setNoGravity(false);
        }
        if (t == 4) clip("ken_rei");
    }

    // ------------------------------------------------------------ 生きている

    @Override
    public void taunted(ServerPlayer by) {
        if (say("taunt", 400) && self.move() == 0) {
            act(WARAU);
            clip("ken_warau");
        }
    }

    @Override
    public void healed(ServerPlayer by, float amount) {
        if (say("heal", 500)) rest = Math.min(rest, 40);
    }

    @Override
    public void cast(ServerPlayer by, Jutsu jutsu) {
        if (jutsu.school() == School.SUITON) ji.wash(by);
        say(jutsu.school() == School.SUITON ? "suiton" : jutsu.school() == School.KATON ? "katon" : "cast", 900);
    }

    @Override
    public void felled(ServerPlayer who) {
        speak("felled");
    }

    @Override
    public void finished(LivingEntity by) {
        rest = Math.max(rest, 40);
        // 決め手の後は、留守にして間を取る
        if (self.move() == 0 && by instanceof ServerPlayer p) waza.begin(KenWaza.RUSU, p);
    }

    /** 0=ただ立って待つ 1=足元へ一字 2=空に書く 3=膝をつく 4=笑う 6=最後の一行 7=墨だまりを片付ける 10〜=その段の n-10 番目の型 30〜39=返し・遠間・大技（{@link KenWaza} の 10〜19） 40〜46=その字を足元へ 50〜55=自分の字に掛かる */
    @Override
    public void cue(int n) {
        rest = HOLD;
        still = n == 0 || n >= 60;
        if (!(self.getTarget() instanceof ServerPlayer p) || migaruCue(n)) return;
        if (n == 1 || n == 2) {
            perform(n == 1 ? KAKU : SORA, p);
            rest = HOLD;
        } else if (n == 3) stagger(true);
        else if (n == 4) taunted(p);
        else if (n == 6) {
            tries = 0;
            yields(p);
        } else if (n == 7) ji.clear();
        else if (n >= 30 && n < 40) waza.begin(n - 20, p);
        else if (n >= 40 && n < 47) ji.write(Moji.at(n - 40), p.position(), KAKU_HIRO, p.position());
        else if (n >= 50 && n < 56) jibun(Moji.at(n - 50));
        else if (n >= 10) only(p, n - 10);
        else act(0);
    }
}
