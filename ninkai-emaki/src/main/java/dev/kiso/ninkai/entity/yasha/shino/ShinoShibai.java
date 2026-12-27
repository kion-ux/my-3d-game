package dev.kiso.ninkai.entity.yasha.shino;

import dev.kiso.ninkai.combat.Guard;
import dev.kiso.ninkai.combat.Hit;
import dev.kiso.ninkai.combat.clash.Beat;
import dev.kiso.ninkai.combat.clash.Clash;
import dev.kiso.ninkai.combat.clash.Pattern;
import dev.kiso.ninkai.combat.clash.Quarter;
import dev.kiso.ninkai.combat.clash.Rank;
import dev.kiso.ninkai.entity.yasha.Shibai;
import dev.kiso.ninkai.entity.yasha.Yasha;
import dev.kiso.ninkai.fx.Fx;
import dev.kiso.ninkai.jutsu.Jutsu;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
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
 * <li>三の段「雨が昇る」: 目を開く。雨は逆さに降り、間合いは篠突と一緒に歩く
 * </ul>
 */
public final class ShinoShibai extends Shibai {
    /** 芸の番号。見せる側と揃える */
    public static final int IAI = 1, KIRU = 2, HIRAKU = 3, AMAASHI = 4, AMADOME = 5, NOUTOU = 6;
    /** 間合いの広さ */
    public static final double RING = 6.2;
    /** 鯉口の音から刃が届くまで */
    public static final int CLICK = 13;
    /** 雨脚に紛れ、次に立っているまで */
    public static final int VEIL = 12;
    /** 雨が止まる・納刀の動きに入る・筋が斬れる */
    public static final int STOP = 26, SAYA = 78, CUT = 94;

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
    private static final Rank ONE = Rank.BOSS.with(AMADARE, MURASAME, NAMIDA, KITSUNE), TWO = Rank.BOSS.with(AMADARE, MURASAME, SHIGURE, KIRISAME, YUUDACHI, KITSUNE, YARAZU, NAMIDA).pace(0.95F),
        THREE = Rank.BOSS.with(SHIGURE, KIRISAME, YUUDACHI, YARAZU, NAMIDA, TENKYUU, SHINO).pace(0.88F);

    private final Map<Integer, Vec3> last = new HashMap<>();
    /** 次の大技まで / 居合の鯉口を切る時 / 囮の木鳴り / 斬り筋の種 */
    private int rest = 110, click, feint = -1, seed, order;
    private Vec3 center = Vec3.ZERO;
    private boolean drawn, broken, still;

    public ShinoShibai(Yasha self) {
        super(self);
    }

    @Override
    public Rank rank(int phase) {
        return phase == 1 ? ONE : phase == 2 ? TWO : THREE;
    }

    @Override
    public double reach() {
        return 3.7;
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
        if (t == 8) clip("shino_rei");
        if (t == 40) speak("rei");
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
        switch (self.move()) {
            case IAI -> iai(foe);
            case KIRU -> kiru(foe);
            case HIRAKU -> {
                if (age >= 54) after(70);
            }
            case AMAASHI -> amaashi(foe);
            case AMADOME -> amadome(foe);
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
        if (rest < 50000) rest = wait;
    }

    private void free(ServerPlayer foe) {
        if (stunned() || still) return;
        double d = self.distanceTo(foe);
        if (rest > 0) rest--;
        boolean busy = brain().awake() && brain().hitIn() >= 0;
        if (!busy && rest <= 0) {
            if (d > 8.5) veil();
            else if (self.phase() >= 2 && order++ % 2 == 0) stopRain(foe, random.nextInt(9000));
            else listen();
            return;
        }
        if (!busy && d > 9) {
            // 走らない。雨に紛れて、近くに立っている
            veil();
            return;
        }
        if (!exchange(foe, 6.5)) {
            face(foe.position(), 8);
            self.getNavigation().moveTo(foe, 0.62);
        }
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
            Vec3 p = ground(foe.position().add(d.scale(5.2)));
            if (Math.abs(p.y - foe.getY()) < 3.5 && level().getBlockState(BlockPos.containing(p)).getCollisionShape(level(), BlockPos.containing(p)).isEmpty()) self.teleportTo(p.x, p.y, p.z);
            face(foe.position(), 360);
        }
        if (age >= VEIL * 2) after(chance(0.6) ? 0 : 60);
    }

    // ---- 居合

    /** 間合いを張る。輪の中で動いた者を斬る */
    private void listen() {
        self.getNavigation().stop();
        click = between(self.phase() == 1 ? 54 : 40, 92);
        feint = chance(0.65) ? between(18, click - 16) : -1;
        last.clear();
        act(IAI);
        clip("shino_iai");
        say("iai", 500);
    }

    private void iai(ServerPlayer foe) {
        face(foe.position(), 5);
        if (age == feint) sound("yasha.shino.saya_naru", 1, 1);
        boolean stirred = false;
        if (age > 14) for (ServerPlayer p : foes()) {
            Vec3 at = p.position(), was = last.put(p.getId(), at);
            if (was != null && p.distanceTo(self) < RING && (at.subtract(was).horizontalDistanceSqr() > 0.0036 || p.swingTime > 0 || !p.onGround())) stirred = true;
        }
        if (age >= click || stirred) {
            act(KIRU);
            broken = false;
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
        if (age == CLICK) for (ServerPlayer p : foes()) {
            Vec3 to = p.position().subtract(self.position());
            // 輪の外の者へも、胸の高さの一筋が飛ぶ。しゃがめば頭の上を過ぎる
            boolean near = to.horizontalDistance() < RING + 0.4;
            if (to.horizontalDistance() > 14 || Math.abs(to.y) > 3 || !near && p.isShiftKeyDown()) continue;
            if (facing(to) < 0.35) continue;
            hit(near ? 1.9 : 1.2).dir(to.normalize()).style(Hit.Style.SLASH).knockback(0.5).then((t, r) -> {
                if (r.guard() == Guard.Result.PARRIED) broken = true;
            }).apply(p);
        }
        if (age == CLICK + 1 && broken) {
            act(HIRAKU);
            clip("shino_hiraku");
            say("hiraku", 300);
            return;
        }
        if (age == CLICK + 24) clip("shino_noutou");
        if (age >= CLICK + 66) {
            drawn = false;
            after(between(70, 130));
        }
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
        return self.phase() == 1 ? 1 : self.phase() == 2 ? 3 : 5;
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

    // ------------------------------------------------------------ 傷と崩れ

    @Override
    public float hurt(DamageSource source, float amount) {
        return self.move() == HIRAKU ? amount * 1.5F : self.move() == IAI ? amount * 0.5F : amount;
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
            if (t == 44) self.wear(Shinotsuki.look(false));
        }
    }

    @Override
    public void phase(int n) {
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

    /** 0=ただ立って待つ 1=居合 2=雨を止める 3=雨脚 10〜=その段の n-10 番目の型 */
    @Override
    public void cue(int n) {
        LivingEntity foe = self.getTarget();
        rest = 100000;
        still = n == 0;
        if (foe == null) return;
        if (n == 1) {
            listen();
            click = 46;
            feint = 24;
        } else if (n == 2 && foe instanceof ServerPlayer p) stopRain(p, 5348); // 撮影用: 右へ一歩で抜けられる筋
        else if (n == 3) veil();
        else {
            act(0);
            List<Pattern> l = rank(self.phase()).patterns();
            if (n < 10) return;
            brain().tick(foe);
            brain().begin(l.get(Math.min(l.size() - 1, n - 10)), 0);
        }
    }
}
