package dev.kiso.ninkai.entity.yasha.kurine;

import dev.kiso.ninkai.combat.Guard;
import dev.kiso.ninkai.combat.Hit;
import dev.kiso.ninkai.combat.clash.Beat;
import dev.kiso.ninkai.combat.clash.Clash;
import dev.kiso.ninkai.combat.clash.Midare;
import dev.kiso.ninkai.combat.clash.Pattern;
import dev.kiso.ninkai.combat.clash.Quarter;
import dev.kiso.ninkai.combat.clash.Rank;
import dev.kiso.ninkai.entity.yasha.Enmoku;
import dev.kiso.ninkai.entity.yasha.Migaru;
import dev.kiso.ninkai.entity.yasha.Yasha;
import dev.kiso.ninkai.fx.Fx;
import dev.kiso.ninkai.jutsu.Jutsu;
import java.util.Locale;
import javax.annotation.Nullable;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

/**
 * 繰音の戦い。試されるのは「誰が打っていて、誰が操っているか」を見分ける目。
 * <ul>
 * <li>一の段「二体」: 傀儡が二体ずつ出て、交わるがわる打ってくる。光る糸の傀儡だけが打つ。糸を切れば崩れ、返った糸が繰音の構えを乱す。みな崩せば、手が空く
 * <li>二の段「黒衣まぎれ」: 傀儡は三体。ときどき繰音が五人の黒衣にまぎれる。傀儡の糸をたどれば、本人の指に着く
 * <li>三の段「大一座」: 頭巾の垂れを上げ、四体が二つ重ねで打ってくる。
 *     体力が尽きても終わらない。拍子木が刻み、止み、最後の一打で、赤い一糸の先が来る
 * </ul>
 */
public final class KuriShibai extends Enmoku {
    /** 芸の番号。見せる側と揃える（{@link KuriWaza} の 10〜19 も） */
    public static final int KUZURE = 2, KURO = 3, UTSU = 4, WARAU = 5, ICHI = 8;
    /** 芸ではなく、順番の中だけの印: 顔ぶれを替える */
    private static final int KAWARU = UTSU;
    /** 黒衣にまぎれるまでの煙と、まぎれている長さ */
    public static final int KEMURI = 14, MAGIRE = 300;
    /** 最後の一糸: 糸が見える・拍子木が鳴り出す・止んでから最後の一打まで（短い方と長い方）・一打から針が届くまで */
    public static final int ICHI_ITO = 36, ICHI_KI = 72, ICHI_HARI = 11;
    /** 拍子木の刻み。だんだん詰まる */
    public static final int[] KIZAMI = {24, 20, 16, 12, 9, 7, 5, 4, 3, 3, 3, 3};

    private static final Beat HARAI = Beat.of("kuri_harai", 17, Quarter.RIGHT_UP, 1.0), KAESU = Beat.of("kuri_kaesu", 12, Quarter.LEFT_UP, 0.9), OROSHI = Beat.of("kuri_oroshi", 22, Quarter.RIGHT_UP, 1.4),
        HIKU = Beat.of("kuri_hiku", 21, Quarter.LEFT_DOWN, 1.1), MAWARI = Beat.of("kuri_mawari", 20, Quarter.RIGHT_DOWN, 1.2);
    private static final Pattern AYAORI = Pattern.of("ayaori", HARAI, KAESU, HARAI, OROSHI),
        ITOMAKI = Pattern.of("itomaki", MAWARI, KAESU, Beat.of("kuri_mawari", 24, Quarter.LEFT_DOWN, 1.3)),
        TSUZURE = Pattern.of("tsuzure", Beat.of("kuri_harai", 15, Quarter.RIGHT_UP, 0.7), Beat.of("kuri_kaesu", 9, Quarter.LEFT_UP, 0.7), Beat.of("kuri_harai", 9, Quarter.RIGHT_DOWN, 0.7), Beat.of("kuri_kaesu", 9, Quarter.LEFT_DOWN, 0.7), OROSHI),
        HARISHIGOTO = Pattern.of("harishigoto", KAESU, Beat.of("kuri_tsuki", 25, Quarter.RIGHT_UP, 1.4, Beat.Kind.THRUST)),
        ASHIGARAMI = Pattern.of("ashigarami", HARAI, Beat.of("kuri_ashi", 25, Quarter.RIGHT_DOWN, 1.3, Beat.Kind.SWEEP), KAESU),
        HIKIITO = Pattern.of("hikiito", HARAI, HIKU, OROSHI),
        MACHIBARI = Pattern.of("machibari", Beat.of("kuri_harai", 29, Quarter.RIGHT_UP, 1.2), Beat.of("kuri_kaesu", 27, Quarter.LEFT_UP, 1.3)),
        KAKENUI = Pattern.of("kakenui", Beat.of("kuri_tsuki", 22, Quarter.RIGHT_UP, 1.1, Beat.Kind.THRUST), KAESU, Beat.of("kuri_tsuki", 24, Quarter.RIGHT_UP, 1.3, Beat.Kind.THRUST)),
        KASURI = Pattern.of("kasuri", Beat.of("kuri_kaesu", 15, Quarter.LEFT_UP, 0.8), Beat.of("kuri_harai", 14, Quarter.RIGHT_UP, 0.8), Beat.of("kuri_kaesu", 9, Quarter.LEFT_DOWN, 0.7), MAWARI),
        MISUJI = Pattern.of("misuji", Beat.of("kuri_ashi", 24, Quarter.RIGHT_DOWN, 1.2, Beat.Kind.SWEEP), HIKU, Beat.of("kuri_oroshi", 26, Quarter.RIGHT_UP, 1.6)),
        SENBON = Pattern.of("senbonnui", Beat.of("kuri_harai", 17, Quarter.RIGHT_UP, 0.6), Beat.of("kuri_kaesu", 8, Quarter.LEFT_UP, 0.6), Beat.of("kuri_harai", 8, Quarter.RIGHT_DOWN, 0.6), Beat.of("kuri_kaesu", 8, Quarter.LEFT_DOWN, 0.6), Beat.of("kuri_mawari", 15, Quarter.RIGHT_DOWN, 0.9),
            Beat.of("kuri_kaesu", 10, Quarter.LEFT_UP, 0.6), Beat.of("kuri_harai", 8, Quarter.RIGHT_UP, 0.6), Beat.of("kuri_tsuki", 26, Quarter.RIGHT_UP, 1.5, Beat.Kind.THRUST));
    private static final Rank ONE = Rank.BOSS.with(AYAORI, ITOMAKI, HARISHIGOTO, HIKIITO, MACHIBARI), TWO = Rank.BOSS.with(AYAORI, ITOMAKI, TSUZURE, HARISHIGOTO, ASHIGARAMI, HIKIITO, KAKENUI, KASURI).pace(0.95F),
        THREE = Rank.BOSS.with(TSUZURE, ASHIGARAMI, HIKIITO, MACHIBARI, KAKENUI, KASURI, MISUJI, SENBON).pace(0.88F);
    private static final int[][] JUN = {{KAWARU, KuriWaza.AYATORI, KAWARU, KuriWaza.HAYA, KAWARU, KuriWaza.NARAKU},
        {KuriWaza.MAKU, KURO, KuriWaza.AYATORI, KAWARU, KuriWaza.NARAKU, KURO, KuriWaza.HAYA, KAWARU},
        {KuriWaza.TEN, KuriWaza.NARAKU, KURO, KuriWaza.AYATORI, KAWARU, KuriWaza.HAYA, KURO, KuriWaza.MAKU, KAWARU}};
    /** 性分: 自分からは寄らない。瞬歩と宙返りで間を取り直す */
    private static final Migaru.Kuse[] KUSE = {new Migaru.Kuse(3, 1, 3, 0.2, 2, 0, false, 130, 190), new Migaru.Kuse(3, 2, 3, 0.4, 3, 0, false, 110, 160), new Migaru.Kuse(3, 3, 3, 0.8, 3, 0.4, false, 80, 130)};

    final KuriZa za;
    private final KuriWaza waza;
    /** 黒衣にまぎれている残り・顔ぶれを替える約束・最後の一糸の刻み */
    private int magire, tries, beat, due;
    private boolean recast, landed, broken, masked;
    private int side = 1;

    public KuriShibai(Yasha self) {
        super(self);
        za = new KuriZa(this);
        waza = new KuriWaza(this);
    }

    @Override
    public Rank rank(int phase) {
        return phase == 1 ? ONE : phase == 2 ? TWO : THREE;
    }

    @Override
    public double reach() {
        return 4.2;
    }

    @Override
    protected int[] jun(int phase) {
        return JUN[phase - 1];
    }

    @Override
    protected Migaru.Kuse kuse() {
        return masked || magire > 0 ? null : KUSE[Mth.clamp(self.phase(), 1, 3) - 1];
    }

    @Override
    protected boolean restless() {
        return !still && magire <= 0;
    }

    @Override
    public boolean open() {
        return self.move() == KUZURE || magire > 0 || waza.open();
    }

    @Override
    protected boolean kaeshi(ServerPlayer foe, Migaru.How how) {
        return waza.kaeshi(foe, how);
    }

    @Override
    protected boolean ranged(ServerPlayer foe) {
        waza.begin(za.ready() != null && chance(0.55) ? KuriWaza.FURIKO : KuriWaza.HARI, foe);
        return true;
    }

    // ------------------------------------------------------------ 出会い

    /** 奥から歩いてくる長さ（ブロック / tick） */
    public static final double WALK = 0.062;

    private int walk() {
        return self.fullArrival() ? 92 : 30;
    }

    @Override
    public void setting() {
        center = self.position();
        Vec3 b = ground(center.subtract(Vec3.directionFromRotation(0, self.getYRot()).scale(walk() * WALK)));
        self.teleportTo(b.x, b.y, b.z);
    }

    /** 暗い中を黒衣がひとり。立ち止まって拍子木を打つと、灯りが入り、天から二体が吊り下りてくる */
    @Override
    public void arriving(int t) {
        int walk = walk();
        walkIn(t, walk, WALK);
        LivingEntity foe = self.getTarget();
        if (t == walk + 6) clip("kuri_utsu");
        if (t == walk + 18 && foe instanceof ServerPlayer p) za.change(p);
        if (foe instanceof ServerPlayer p) za.tick(p, false);
    }

    @Override
    public void bowing(int t) {
        LivingEntity foe = self.getTarget();
        if (foe != null) face(foe.position(), 4);
        if (t == 0) clip("kuri_rei");
        if (t == 20) speak("rei");
        if (foe instanceof ServerPlayer p) za.tick(p, false);
    }

    @Override
    public void begin(boolean struck) {
        self.getNavigation().stop();
        rest = struck ? 220 : 260;
        speak(struck ? "struck" : "begin");
    }

    // ------------------------------------------------------------ 戦う

    @Override
    public void tick(ServerPlayer foe) {
        if (foe == null) return;
        int m = self.move();
        if (KuriWaza.is(m)) {
            waza.tick(foe);
            za.tick(foe, false);
            return;
        }
        switch (m) {
            case KUZURE -> {
                za.tick(foe, false);
                if (age >= 78) {
                    act(0);
                    back(40);
                }
            }
            case UTSU -> {
                za.tick(foe, false);
                face(foe.position(), 10);
                if (age == 8) za.change(foe);
                if (age >= 24) after(between(130, 190));
            }
            case KURO -> {
                za.tick(foe, false);
                if (age == KEMURI) {
                    za.hide(foe);
                    magire = MAGIRE;
                    say("magire", 500);
                }
                if (age >= KEMURI + 12) act(0);
            }
            case WARAU -> {
                za.tick(foe, true);
                if (age >= 30) act(0);
            }
            case ICHI -> ichi(foe);
            default -> free(foe);
        }
    }

    private void free(ServerPlayer foe) {
        if (stunned() || still) {
            za.tick(foe, false);
            return;
        }
        if (magire > 0) {
            // 糸は、まぎれた本人の指から出ている
            za.kuroTick(foe);
            za.tick(foe, true);
            if (--magire == 0) scatter(foe);
            return;
        }
        if (recast) {
            recast = false;
            act(UTSU);
            clip("kuri_utsu");
            return;
        }
        double d = self.distanceTo(foe);
        za.tick(foe, !busy());
        if (next(foe)) return;
        if (!za.standing()) {
            // みな崩れた。指の先に、もう誰もいない
            stagger(true);
            return;
        }
        if ((d < 4.4 || brain().awake() && d < 6) && exchange(foe, 6.5)) return;
        leaveExchange();
        self.getNavigation().stop();
        face(foe.position(), 8);
        // 八歩の間を保つ。寄られれば滑って退き、離れれば追う
        Vec3 w = way(foe);
        if (d < 7.4) {
            if (!drift(w.scale(-0.12)) && !drift(new Vec3(-w.z, 0, w.x).scale(0.12 * side))) side = -side;
        } else if (d > 11) drift(w.scale(0.15));
        else if (age % 160 < 90 && !drift(new Vec3(-w.z, 0, w.x).scale(0.045 * side))) side = -side;
    }

    /** まぎれた間に見つけてもらえなかった。黒衣たちが煙になり、くすりと笑う */
    private void scatter(ServerPlayer foe) {
        za.clearKuro(true);
        Fx.on(self, "yasha/kuri/kemuri").pos(self.position()).range(64).send();
        act(WARAU);
        clip("kuri_warau");
        rest = Math.max(rest, 60);
    }

    @Override
    protected void perform(int m, ServerPlayer foe) {
        switch (m) {
            case UTSU -> {
                act(UTSU);
                clip("kuri_utsu");
            }
            case KURO -> {
                self.getNavigation().stop();
                za.still();
                act(KURO);
                clip("kuri_hayagawari");
                fx("yasha/kuri/kemuri").pos(self.position()).send();
                rest = between(150, 200);
            }
            default -> waza.begin(m, foe);
        }
    }

    // ---- 一座と技が使うもの

    /** 顔ぶれを替える約束。次に手が空いた時に拍子木を打つ */
    void recast() {
        recast = true;
    }

    /** 糸が尽きた・見破られた。膝をつく本物の隙 */
    void stagger(boolean say) {
        self.setNoGravity(false);
        act(KUZURE);
        clip("kuri_kuzure");
        if (say) say("kuzure", 300);
    }

    void wound(float share) {
        self.setHealth(self.getHealth() - self.getMaxHealth() * share);
    }

    /** 傀儡の糸を切られた。返った糸が指を弾く */
    void kire(Kugutsu k, @Nullable ServerPlayer by) {
        if (self.scene() != Yasha.Scene.FIGHT) return;
        Midare.add(self, 24, by);
        wound(0.008F);
        say("kire", 340);
    }

    /** 傀儡が打たれた（{@link Kugutsu#hurt}） */
    void struck(Kugutsu k, ServerPlayer by) {
        switch (k.kata()) {
            case Kugutsu.KURO -> {
                za.empty(k, by);
                say("hazure", 160);
            }
            case Kugutsu.AKAITO -> waza.red(k, by);
            default -> {
                if (!waza.miss(k, by)) za.struck(k, by);
            }
        }
    }

    /** 早替わりの装い。kata が負なら元の姿へ */
    void disguise(int kata) {
        masked = kata >= 0;
        self.wear(masked ? Kugutsu.sugata(kata) : Kurine.look(self.phase() >= 3));
        self.setItemSlot(EquipmentSlot.MAINHAND, masked ? Kugutsu.held(kata) : self.role().held());
    }

    // ------------------------------------------------------------ 最後の一糸

    @Override
    public boolean yields(LivingEntity by) {
        if (self.move() == ICHI) return false;
        if (tries >= 2 || still) return true;
        tries++;
        waza.cancel();
        if (masked) disguise(-1);
        za.clearKuro(true);
        magire = 0;
        za.exitAll();
        self.getNavigation().stop();
        act(ICHI);
        clip("kuri_kuzure");
        landed = broken = false;
        beat = 0;
        int end = ICHI_KI;
        for (int g : KIZAMI) end += g;
        due = end + between(16, 58);
        return false;
    }

    /**
     * 小指に残った一本の赤い糸が、相手の手首に結ばれている。拍子木が刻むたびに糸が詰まり、引き寄せられる。
     * 刻みが止み、しばらくして、一打。それが合図。弾くか、横へ外せば糸は切れる
     */
    private void ichi(ServerPlayer foe) {
        za.tick(foe, false);
        if (age == 20) {
            Vec3 p = stand(foe.position().add(way(foe.position(), self.position()).scale(8.5)));
            if (p != null) self.teleportTo(p.x, p.y, p.z);
            clip("kuri_ichi");
        }
        if (age < due) face(foe.position(), 8);
        if (age == ICHI_ITO) {
            speak("ichi");
            fx("yasha/kuri/ichi").target(foe).params(due - ICHI_ITO + ICHI_HARI).send();
        }
        int at = ICHI_KI;
        for (int i = 0; i < beat; i++) at += KIZAMI[i];
        if (beat < KIZAMI.length && age == at) {
            sound("yasha.kuri.ki", 0.9F + 0.03F * beat, 1);
            double d = self.distanceTo(foe);
            if (d > 4.2) {
                Vec3 w = way(foe.position(), self.position());
                foe.setDeltaMovement(w.scale(Math.min(0.34, (d - 3.6) * 0.12)).add(0, 0.05, 0));
                foe.hurtMarked = true;
            }
            beat++;
        }
        int t = age - due;
        if (t == 0) {
            sound("yasha.kuri.ki_oo", 1.3F, 1);
            clip("kuri_tsuki");
            warn(self, foe, ICHI_HARI, 1);
            center = self.position();
        }
        if (t >= 3 && t <= ICHI_HARI) {
            double d = self.distanceTo(foe);
            if (d > 2.6) slide(self.position(), floor(self.position().add(way(foe).scale(d - 2.4))), 1F / Math.max(1, ICHI_HARI - t + 1), 0);
        }
        if (t == ICHI_HARI) for (ServerPlayer p : foes()) {
            Vec3 to = p.position().subtract(self.position());
            if (to.horizontalDistance() > 4.2 || front(to) < 0.6 || Math.abs(to.y) > 2.6) continue;
            hit(2.0).dir(to.normalize()).style(Hit.Style.SLASH).knockback(0.4).then((w, r) -> {
                if (r.guard() == Guard.Result.PARRIED) broken = true;
                else if (r.landed() && r.dealt() > 0) landed = true;
            }).apply(p);
        }
        if (t == ICHI_HARI + 1) {
            fx("yasha/kuri/ichi_kire").target(foe).params(landed && !broken ? 0 : 1).send();
            if (!landed || broken) clip("kuri_kuzure");
        }
        if (t == ICHI_HARI + 16) {
            if (landed && !broken) {
                // 届かなかった。もう少しだけ、続ける
                speak("mada");
                self.setHealth(self.getHealth() + self.getMaxHealth() * 0.09F);
            } else self.concede(foe);
        }
        if (t >= ICHI_HARI + 40) {
            recast();
            after(140);
        }
    }

    // ------------------------------------------------------------ 傷と崩れ

    @Override
    public float hurt(DamageSource source, float amount) {
        if (magire > 0) {
            // 見つかった。頭巾の下で息を呑む
            magire = 0;
            za.clearKuro(true);
            za.still();
            stagger(false);
            say("mitsukatta", 200);
            return amount * 1.6F;
        }
        int m = self.move();
        if (m == ICHI || m == KURO) return 0;
        return m == KUZURE ? amount * 1.4F : KuriWaza.is(m) ? waza.hurt(amount) : amount;
    }

    @Override
    public boolean act(Clash.Act act, Quarter q) {
        if (act != Clash.Act.COLLAPSE) return false;
        clip("kuri_kuzure");
        return true;
    }

    // ------------------------------------------------------------ 段

    @Override
    public void shifting(int to, int t) {
        if (t == 0) {
            waza.cancel();
            if (masked) disguise(-1);
            magire = 0;
            za.clearKuro(true);
            za.exitAll();
            clip(to == 2 ? "kuri_warau" : "kuri_miageru");
        }
        if (to == 2) {
            if (t == 12) speak("shift2");
            if (t == 52) clip("kuri_utsu");
        } else {
            if (t == 42) self.wear(Kurine.look(true));
            if (t == 58) speak("shift3");
        }
        if (self.getTarget() instanceof ServerPlayer p) za.tick(p, false);
    }

    @Override
    public void phase(int n) {
        rest = 0;
        order = 0;
        recast = false;
        za.phase(n);
    }

    @Override
    public void farewell(int t) {
        LivingEntity foe = self.getTarget();
        if (foe != null && t < 90) face(foe.position(), 5);
        if (t == 0) {
            waza.cancel();
            za.exitAll();
            clip("kuri_kuzure");
        }
        if (t == 48) clip("kuri_wakare");
        if (t == 84) speak("wakare1");
        if (t == 164) speak("wakare2");
        if (foe instanceof ServerPlayer p) za.tick(p, false);
        if (t == 222) za.dismiss();
    }

    @Override
    public void leaving(int t) {
        if (t == 0) {
            waza.cancel();
            if (masked) disguise(-1);
            za.clearKuro(true);
            za.exitAll();
        }
        if (t == 4) clip("kuri_rei");
        if (self.getTarget() instanceof ServerPlayer p) za.tick(p, false);
        if (t == 60) za.dismiss();
    }

    // ------------------------------------------------------------ 生きている

    @Override
    public void taunted(ServerPlayer by) {
        if (say("taunt", 400) && self.move() == 0 && magire <= 0) {
            act(WARAU);
            clip("kuri_warau");
        }
    }

    @Override
    public void healed(ServerPlayer by, float amount) {
        if (say("heal", 500)) rest = Math.min(rest, 40);
    }

    @Override
    public void cast(ServerPlayer by, Jutsu jutsu) {
        String e = jutsu.school().name().toLowerCase(Locale.ROOT);
        say(e.equals("katon") ? "katon" : e.equals("futon") ? "futon" : "cast", 900);
    }

    @Override
    public void felled(ServerPlayer who) {
        speak("felled");
    }

    @Override
    public void finished(LivingEntity by) {
        rest = Math.max(rest, 40);
        // 決め手の後は、身代わりを残して間を取る
        if (self.move() == 0 && by instanceof ServerPlayer p && magire <= 0) waza.begin(KuriWaza.MIGAWARI, p);
    }

    /** 0=ただ立って待つ 1=顔ぶれを替える 2=黒衣まぎれ 3=膝をつく 4=笑う 6=最後の一糸 10〜=その段の n-10 番目の型 30〜39=返し・遠間・大技（{@link KuriWaza} の 10〜19） 40〜45=その傀儡に打たせる 46=荒武者の横薙ぎ */
    @Override
    public void cue(int n) {
        rest = HOLD;
        still = n == 0 || n >= 60;
        if (!(self.getTarget() instanceof ServerPlayer p) || migaruCue(n)) return;
        if (n == 1) perform(UTSU, p);
        else if (n == 2) {
            perform(KURO, p);
            rest = HOLD;
        } else if (n == 3) stagger(true);
        else if (n == 4) taunted(p);
        else if (n == 6) {
            tries = 0;
            yields(p);
        } else if (n >= 30 && n < 40) waza.begin(n - 20, p);
        else if (n >= 40 && n < 47) {
            int i = n == 46 ? Kugutsu.MUSHA : n - 40;
            if (!za.out(i)) za.enter(i, p.position().add(way(p.position(), self.position()).scale(5)), 20);
            za.play(za.get(i), n == 46 ? 1 : 0);
        } else if (n >= 10) only(p, n - 10);
        else act(0);
    }
}
