package dev.kiso.ninkai.entity.yasha;

import dev.kiso.ninkai.combat.CombatState;
import dev.kiso.ninkai.combat.Guard;
import dev.kiso.ninkai.combat.Hit;
import dev.kiso.ninkai.combat.NkDamage;
import dev.kiso.ninkai.combat.clash.ExchangeBrain;
import dev.kiso.ninkai.combat.clash.Kimete;
import dev.kiso.ninkai.combat.clash.Midare;
import dev.kiso.ninkai.combat.entity.JutsuProjectile;
import dev.kiso.ninkai.fx.Fx;
import dev.kiso.ninkai.jutsu.JutsuRank;
import dev.kiso.ninkai.ninja.NinjaStatus;
import dev.kiso.ninkai.sound.NkSounds;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * 身のこなし。夜叉がただ斬られて立っていることは無い: 見切り、弾き、宙返りで退き、背後を取り、跳び越え、空で斬り結ぶ。
 * {@link Shibai} が一つ持ち、{@link Shibai#kuse()} が性分（どれを好むか）を返した夜叉にだけ働く。サーバーだけ。
 * <p>決まり:
 * <ul>
 * <li>打ち合いの頭（{@link ExchangeBrain}）が正面を見張っている間は、頭に任せて黙っている
 * <li>応えるたびに構えが乱れ、続けて {@link #LIMIT} 回応えると息が切れて {@link #GAP} tick の本物の隙ができる
 * <li>崩れた体・{@link Shibai#open()} の隙・決め手は、いつでも通る。ほかの芸の最中は半分だけ通る
 * <li>A級・S級の術は、かわしても四割が届く
 * </ul>
 * 動きの番号は 100〜119 で、七人とも同じ。クライアントは {@code client.yasha.MigaruFx} が残像と土煙を付ける。
 */
public final class Migaru {
    /** 見切り（紙一重） / 弾き / 飛び退き / 側転 / 後ろ宙返り / 跳び越し / 瞬歩 / 空蹴り / 空中戦 / 受け / 息切れ */
    public static final int MIKIRI = 100, HAJIKI = 101, TOBINOKI = 102, SOKUTEN_L = 103, SOKUTEN_R = 104, BAKUTEN = 105, TOBIKOSHI = 106, SHUNPO = 107, KUUGERI = 108, KUUCHUU = 109, UKE = 110, SUKI = 111;
    /** 動きの長さ（{@link #MIKIRI} から順に） */
    private static final int[] TICKS = {13, 11, 15, 18, 18, 21, 23, 17, 22, 0, 13, 24};
    /** 初めのこの間は、体がもうそこに無い */
    private static final int[] GHOST = {10, 9, 11, 14, 14, 16, 17, 13, 12, 0, 10, 0};
    private static final String[] CLIP = {"mikiri_r", "hajiki", "tobinoki", "sokuten_l", "sokuten_r", "bakuten", "tobikoshi", "shunpo", "kuugeri", "kuu_noboru", "uke", "suki"};
    /** 続けて応えられる回数（段ごと）と、その後の隙 */
    public static final int[] LIMIT = {3, 4, 5};
    public static final int GAP = 24;
    /** 応えの後に返しが来る割合（段ごと） */
    private static final float[] KAESHI = {0.35F, 0.50F, 0.65F};
    /** 瞬歩: 消え切る・別の所に立つ */
    public static final int KIE = 5;
    /** 空中戦: 昇る長さ・一合の間・当たりまで */
    public static final int NOBORU = 9, GOU = 11, ATARI = 7;

    /** どう応えたか。{@link Shibai#kaeshi} に渡る */
    public enum How { MIKIRI, HAJIKI, TOBI, HAIGO, UKE }

    /**
     * 性分。どれも重み（0 なら使わない）。
     * @param sway 見切り @param behind 背後取り @param flip 宙返り・側転 @param over 跳び越し @param step 瞬歩 @param kick 空蹴り
     * @param heavy かわさずに受ける重い体（近い刃は {@link #UKE} で四分の一にする） @param min 自分から動くまでの間（tick） @param max 同じく長い方
     */
    public record Kuse(double sway, double behind, double flip, double over, double step, double kick, boolean heavy, int min, int max) {}

    private final Shibai s;
    private final Yasha self;
    private final RandomSource random;
    /** 続けて応えた数、最後に応えた時、次に自分から動くまで、遠くに居られた長さ、空に居られた長さ */
    private int chain, idle = 70, far, air;
    private long lastAnswer = -1000, lastAir = -1000;
    @Nullable private How how;
    private Vec3 from = Vec3.ZERO, to = Vec3.ZERO;
    private double high;
    private int fly, gou, fall;
    private boolean floating, beaten;
    /** 測り: 応え・返し・隙・空中戦の数 */
    public int answers, counters, gaps, duels;

    Migaru(Shibai s) {
        this.s = s;
        this.self = s.self;
        this.random = s.self.getRandom();
    }

    public static boolean is(int move) {
        return move >= MIKIRI && move < 120;
    }

    /** その動きの長さ（両サイド）。空中戦は決まっていない */
    public static int ticks(int move) {
        int i = move - MIKIRI;
        return i >= 0 && i < TICKS.length ? TICKS[i] : 0;
    }

    private Kuse kuse() {
        return s.kuse();
    }

    private int phase() {
        return Mth.clamp(self.phase(), 1, 3) - 1;
    }

    // ------------------------------------------------------------ 打たれた時

    /** 打たれる直前に尋ねる。@return 通す傷。0 なら当たらなかった */
    float answer(DamageSource source, ServerPlayer by, float amount) {
        if (kuse() == null || Kimete.inside(self)) return amount;
        int m = self.move();
        if (Midare.broken(self) || CombatState.incapacitated(self) || m == SUKI || s.open()) return amount;
        NkDamage.Source nk = source instanceof NkDamage.Source n ? n : null;
        JutsuRank rank = nk == null || nk.jutsu == null ? null : nk.jutsu.rank();
        // 大きな術は、かわし切れない
        float leak = rank != null && rank.ordinal() >= JutsuRank.A.ordinal() ? 0.4F : 0;
        if (is(m)) {
            int g = m == KUUCHUU ? NOBORU : GHOST[m - MIKIRI];
            return s.age <= g ? amount * Math.max(leak, m == UKE ? 0.25F : 0) : amount * 0.5F;
        }
        if (m != 0) return amount * 0.5F;
        Entity direct = source.getDirectEntity();
        boolean thrown = direct instanceof Projectile || direct instanceof JutsuProjectile, close = by.distanceTo(self) < 5.5F;
        Vec3 way = by.position().subtract(self.position()).multiply(1, 0, 1).normalize(), look = Vec3.directionFromRotation(0, self.getYRot());
        boolean front = way.dot(look) > 0.15, blade = !thrown && close && (rank == null || rank.ordinal() < JutsuRank.B.ordinal());
        ExchangeBrain b = ExchangeBrain.get(self);
        if (b != null && b.awake()) {
            if (b.phase() == ExchangeBrain.Phase.OPEN) return amount;
            // 斬り込んでいる最中は、相打ちを恐れない
            if (b.phase() == ExchangeBrain.Phase.ATTACK) return amount * 0.5F;
            if (blade && front && NinjaStatus.of(by).ninjaMode) return amount;
        }
        long now = self.level().getGameTime();
        if (now - lastAnswer > 110) chain = 0;
        lastAnswer = now;
        chain++;
        answers++;
        self.turnTo(by.position(), thrown || !blade || front ? 360 : 40);
        // 応えるほど、構えは乱れる
        Midare.add(self, 20, by);
        Kuse k = kuse();
        if (thrown) {
            if (rank == null || rank.ordinal() < JutsuRank.B.ordinal()) {
                parry(way);
                if (direct instanceof JutsuProjectile) Guard.reflect(direct, self);
                return 0;
            }
            if (!flip(by, way)) parry(way);
            return amount * leak;
        }
        if (!blade) {
            if (k.heavy() && random.nextInt(3) > 0) {
                begin(UKE, 0, How.UKE);
                return amount * Math.max(0.25F, leak);
            }
            if (!flip(by, way) && !behind(by)) sway(way);
            return amount * leak;
        }
        if (k.heavy() && random.nextInt(5) > 0) {
            begin(UKE, 0, How.UKE);
            Fx.at(s.level(), "clash/deflect", self.position().add(way.scale(0.9)).add(0, 1.3, 0)).dir(way).entity(self).params(2, 0, s.matter().ordinal(), by.getId()).range(56).send();
            return amount * 0.25F;
        }
        double r = random.nextDouble() * (k.sway() + k.behind() + k.flip());
        if (!front || r > k.sway() + k.flip()) if (behind(by)) return 0;
        if (r > k.sway() && flip(by, way)) return 0;
        sway(way);
        return 0;
    }

    /** 紙一重で体を反らす。刃の来た側と反対へ */
    private void sway(Vec3 way) {
        int side = random.nextBoolean() ? 1 : -1;
        begin(MIKIRI, side, How.MIKIRI);
        s.clip(side > 0 ? "migaru_mikiri_r" : "migaru_mikiri_l");
        Vec3 r = new Vec3(-way.z, 0, way.x);
        path(self.position().add(r.scale(0.55 * side)).subtract(way.scale(0.35)), 0, 5);
    }

    private void parry(Vec3 way) {
        begin(HAJIKI, 0, How.HAJIKI);
        Vec3 at = self.position().add(way.scale(0.95)).add(0, 1.35, 0);
        Fx.at(s.level(), "clash/deflect", at).dir(way).entity(self).params(3, random.nextInt(4), s.matter().ordinal(), -1).range(56).send();
        NkSounds.play(s.level(), at, "hajiki.hagane_4", 1, 1.1F);
    }

    /** 宙返りか側転で退く。空いた所が無ければ false */
    private boolean flip(ServerPlayer foe, Vec3 way) {
        Vec3 r = new Vec3(-way.z, 0, way.x);
        int first = random.nextInt(4);
        for (int i = 0; i < 4; i++) {
            int n = (first + i) % 4;
            Vec3 d = n == 0 ? way.scale(-4.6) : n == 1 ? way.scale(-3.4) : r.scale(n == 2 ? 3.6 : -3.6).subtract(way.scale(0.6));
            Vec3 at = clear(self.position().add(d), 1.6);
            if (at == null) continue;
            // 相手から見て右へ飛ぶ時、本人にとっては左の側転
            begin(n == 0 ? BAKUTEN : n == 1 ? TOBINOKI : n == 2 ? SOKUTEN_L : SOKUTEN_R, 0, How.TOBI);
            path(at, n == 0 ? 1.25 : n == 1 ? 0.55 : 0.35, TICKS[self.move() - MIKIRI] - 5);
            return true;
        }
        return false;
    }

    /** 消えて、相手の背に立つ */
    private boolean behind(ServerPlayer foe) {
        Vec3 d = Vec3.directionFromRotation(0, foe.getYRot());
        for (double a : new double[] {0, 0.6, -0.6, 1.2, -1.2}) {
            Vec3 at = clear(foe.position().subtract(d.yRot((float) a).scale(1.9)), 99);
            if (at == null) continue;
            begin(SHUNPO, 1, How.HAIGO);
            from = self.position();
            to = at.add(0, s.hover(), 0);
            return true;
        }
        return false;
    }

    // ------------------------------------------------------------ 自分から

    /** 戦いの毎tick、台本より先に呼ばれる。true の間は台本を休ませる */
    boolean tick(ServerPlayer foe) {
        if (kuse() == null || foe == null) return false;
        int m = self.move();
        if (!is(m)) {
            land();
            return m == 0 && s.free() && !Midare.broken(self) && !CombatState.incapacitated(self) && restless(foe);
        }
        if (Midare.broken(self) || CombatState.incapacitated(self)) {
            land();
            s.act(0);
            return true;
        }
        int t = s.age;
        if (m == SHUNPO) {
            if (t == KIE) {
                self.teleportTo(to.x, to.y, to.z);
                self.turnTo(foe.position(), 360);
            }
        } else if (m == KUUCHUU) {
            duel(foe, t);
            return true;
        } else if (fly > 0) {
            float u = Math.min(1, (float) t / fly);
            // 踏み切りは速く、頂点で浮き、着地で受ける
            double e = u * (1.35 - 0.35 * u);
            Vec3 p = from.lerp(to, e).add(0, high * 4 * e * (1 - e), 0);
            self.setPos(p.x, p.y, p.z);
            self.setDeltaMovement(Vec3.ZERO);
            self.fallDistance = 0;
            if (m == TOBIKOSHI || m == KUUGERI) self.turnTo(foe.position(), m == TOBIKOSHI ? 30 : 12);
            if (t >= fly) {
                fly = 0;
                land();
            }
        }
        if (m == KUUGERI && t == TICKS[KUUGERI - MIKIRI] - 8 && self.distanceTo(foe) < 3.4F) s.hit(0.9).style(Hit.Style.HEAVY).knockback(0.9).launch(0.2).apply(foe);
        if (m != TOBIKOSHI && m != SUKI) self.turnTo(foe.position(), 14);
        if (t < TICKS[m - MIKIRI]) return true;
        done(foe, m);
        return true;
    }

    /** 応えが終わった。息が切れるか、返すか、素に戻るか */
    private void done(ServerPlayer foe, int m) {
        land();
        How h = how;
        how = null;
        if (m == SUKI) {
            idle = Math.max(idle, 26);
            s.act(0);
            return;
        }
        if (h != null && chain >= LIMIT[phase()]) {
            gap();
            return;
        }
        s.act(0);
        if (h != null && random.nextFloat() < KAESHI[phase()] && s.kaeshi(foe, h)) {
            counters++;
            idle = between(kuse().min(), kuse().max());
        }
    }

    /** 息が切れた。{@link #GAP} の間、打てば通る */
    public void gap() {
        chain = 0;
        gaps++;
        s.act(SUKI);
        s.clip("migaru_suki");
    }

    private boolean restless(ServerPlayer foe) {
        double d = self.distanceTo(foe);
        ExchangeBrain b = ExchangeBrain.get(self);
        boolean busy = b != null && b.awake() && b.phase() != ExchangeBrain.Phase.WATCH;
        if (busy) return false;
        far = d > 9 ? far + 1 : 0;
        air = !foe.onGround() && !foe.isInWater() && foe.getY() > self.getY() + 1.6 ? air + 1 : 0;
        if (!s.restless()) return false;
        long now = self.level().getGameTime();
        if (air > 9 && d < 13 && now - lastAir > 90 && self.hasLineOfSight(foe)) {
            lastAir = now;
            rise(foe);
            return true;
        }
        if (far > 40) {
            far = 0;
            return s.ranged(foe) || approach(foe);
        }
        if (--idle > 0) return false;
        Kuse k = kuse();
        idle = between(k.min(), k.max());
        return stroll(foe, d);
    }

    /** 気ままな一手。近ければ越えるか退き、半端な間合いなら回り込み、遠ければ跳び込む */
    private boolean stroll(ServerPlayer foe, double d) {
        Kuse k = kuse();
        Vec3 way = foe.position().subtract(self.position()).multiply(1, 0, 1).normalize();
        double over = d < 4.2 ? k.over() : 0, flip = d < 6.5 ? k.flip() : 0, step = k.step(), kick = d > 4.5 && d < 9 ? k.kick() : 0, r = random.nextDouble() * (over + flip + step + kick);
        if (r < over && over(foe, way)) return true;
        if (r < over + flip && flip(foe, way)) {
            how = null;
            return true;
        }
        if (r < over + flip + kick && kick(foe, way)) return true;
        if (step <= 0) return false;
        Vec3 side = new Vec3(-way.z, 0, way.x).scale(random.nextBoolean() ? 1 : -1);
        Vec3 at = clear(foe.position().subtract(way.scale(2.4)).add(side.scale(2.4)), 99);
        if (at == null) return false;
        step(at);
        return true;
    }

    /** 遠い相手へ、消えて詰める */
    public boolean approach(ServerPlayer foe) {
        Vec3 way = foe.position().subtract(self.position()).multiply(1, 0, 1).normalize();
        for (double b : new double[] {3.4, 4.6, 2.4}) {
            Vec3 at = clear(foe.position().subtract(way.scale(b)), 99);
            if (at == null) continue;
            step(at);
            return true;
        }
        return false;
    }

    /** 瞬歩で at に立つ */
    public void step(Vec3 at) {
        begin(SHUNPO, 0, null);
        from = self.position();
        to = at.add(0, s.hover(), 0);
    }

    /** 頭の上をひねって越え、背に降りる */
    public boolean over(ServerPlayer foe, Vec3 way) {
        Vec3 at = clear(foe.position().add(way.scale(2.2)), 99);
        if (at == null || !sky(3.6)) return false;
        begin(TOBIKOSHI, 0, null);
        path(at, 2.9 + Math.max(0, foe.getY() - self.getY()), 17);
        return true;
    }

    /** 高く跳び、空を蹴って斜めに落ちてくる */
    public boolean kick(ServerPlayer foe, Vec3 way) {
        Vec3 at = clear(foe.position().subtract(way.scale(1.7)), 99);
        if (at == null || !sky(4.2)) return false;
        begin(KUUGERI, 0, null);
        path(at, 3.2, TICKS[KUUGERI - MIKIRI] - 8);
        return true;
    }

    // ------------------------------------------------------------ 空中戦

    private void rise(ServerPlayer foe) {
        gou = phase() == 0 ? 2 : 3;
        duels++;
        fall = 0;
        beaten = false;
        begin(KUUCHUU, gou, null);
        from = self.position();
        to = foe.position();
        self.setNoGravity(true);
        floating = true;
    }

    /** 昇り、すれ違いながら斬り結び、最後は二人とも落ちる */
    private void duel(ServerPlayer foe, int t) {
        self.setDeltaMovement(Vec3.ZERO);
        self.fallDistance = 0;
        if (fall > 0) {
            float u = Math.min(1, (t - fall) / 9F);
            Vec3 p = from.lerp(to, u).add(0, from.y > to.y + 1 ? 0.9 * 4 * u * (1 - u) * 0.5 : 0, 0);
            self.setPos(p.x, p.y, p.z);
            if (u < 1) return;
            land();
            Fx.on(self, "move/land").pos(self.position()).scale(0.9F).send();
            if (beaten) gap();
            else if (t >= fall + 16) s.act(0);
            return;
        }
        self.turnTo(foe.position(), 40);
        if (t <= NOBORU) {
            float u = (float) t / NOBORU, e = u * (2 - u);
            Vec3 at = foe.position().add(side(0));
            Vec3 p = from.lerp(at, e).add(0, 0.7 * Math.sin(Math.PI * e), 0);
            self.setPos(p.x, p.y, p.z);
            if (t == NOBORU) hang(foe, 0.30);
            return;
        }
        int k = (t - NOBORU - 1) / GOU, q = (t - NOBORU - 1) % GOU;
        boolean lost = foe.onGround() && q < ATARI || self.distanceTo(foe) > 8 || !foe.isAlive();
        if (k >= gou || lost) {
            fall(foe);
            return;
        }
        // すれ違って、反対の側へ
        Vec3 a = side(Math.max(0, k - 1)), b = side(k), go = a.lerp(b, Math.min(1, q / 4F));
        if (go.horizontalDistance() < 1.2) go = go.add(new Vec3(-b.z, 0, b.x).normalize().scale(1.2));
        Vec3 p = self.position().lerp(foe.position().add(go), 0.55);
        self.setPos(p.x, p.y, p.z);
        boolean last = k == gou - 1;
        if (q == 0) {
            s.clip("migaru_kuu_" + (last ? 3 : 1 + k % 2));
            Vec3 dir = foe.position().subtract(self.position()).multiply(1, 0, 1).normalize();
            Fx.on(self, "clash/swing").dir(dir).params(ATARI, last ? 0 : 1 + k % 2, 0, last ? 1 : 0, s.matter().ordinal()).target(foe).range(56).send();
            NkSounds.play(self, last ? "taijutsu.whoosh_heavy" : "taijutsu.whoosh_blade", 0.9F, 1);
        }
        if (q != ATARI || self.distanceTo(foe) > 4.4F) return;
        s.hit(last ? 1.2 : 0.7).style(Hit.Style.SLASH).knockback(0).then((who, r) -> {
            boolean parried = r.guard() == Guard.Result.PARRIED;
            if (last && parried) beaten = true;
            if (!(who instanceof ServerPlayer w)) return;
            if (last && r.landed()) {
                w.setDeltaMovement(w.getDeltaMovement().multiply(0.2, 0, 0.2).add(0, -0.95, 0));
                w.hurtMarked = true;
            } else hang(w, 0.34);
        }).apply(foe);
    }

    private Vec3 side(int k) {
        Vec3 d = from.subtract(to).multiply(1, 0, 1);
        d = d.lengthSqr() < 0.01 ? new Vec3(1, 0, 0) : d.normalize();
        return d.yRot(k * 2.4F).scale(1.9);
    }

    private static void hang(ServerPlayer w, double up) {
        w.setDeltaMovement(w.getDeltaMovement().multiply(0.25, 0, 0.25).add(0, up, 0));
        w.fallDistance = 0;
        w.hurtMarked = true;
    }

    private void fall(ServerPlayer foe) {
        fall = s.age;
        from = self.position();
        Vec3 way = foe.position().subtract(self.position()).multiply(1, 0, 1).normalize(), at = null;
        for (double k : new double[] {1.6, 0.4, 3}) if (at == null) at = drop(from.subtract(way.scale(k)));
        to = (at == null ? new Vec3(from.x, self.home().y, from.z) : at).add(0, s.hover(), 0);
        s.clip("migaru_kuu_ochiru");
    }

    // ------------------------------------------------------------ 道具

    private void begin(int move, float arg, @Nullable How h) {
        land();
        how = h;
        self.getNavigation().stop();
        s.act(move, arg);
        String c = CLIP[move - MIKIRI];
        if (move != MIKIRI) s.clip("migaru_" + c);
    }

    private void path(Vec3 at, double up, int ticks) {
        from = self.position();
        to = at.add(0, s.hover(), 0);
        high = up;
        fly = ticks;
        self.setNoGravity(true);
        floating = true;
    }

    /** 宙の支度を解く */
    void land() {
        fly = 0;
        if (floating) self.setNoGravity(s.hover() > 0);
        floating = false;
    }

    /** そこへ行けるか。足場を探し、体が入り、途中に壁が無い。far=高さの差をどこまで許すか */
    @Nullable
    private Vec3 clear(Vec3 want, double far) {
        if (want.subtract(self.home()).horizontalDistance() > s.arena()) return null;
        Vec3 at = drop(want.add(0, 1.6, 0));
        if (at == null || Math.abs(at.y - self.getY()) > Math.min(4.5, far + 0.6)) return null;
        for (double h : new double[] {0.5, 1.5}) {
            HitResult r = self.level().clip(new ClipContext(self.position().add(0, h, 0), at.add(0, h, 0), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, self));
            if (r.getType() != HitResult.Type.MISS) return null;
        }
        return at;
    }

    /** そこから真下の足場。体が入らなければ null */
    @Nullable
    private Vec3 drop(Vec3 p) {
        BlockPos.MutableBlockPos m = BlockPos.containing(p).mutable();
        for (int i = 0; i < 24; i++, m.move(0, -1, 0)) {
            VoxelShape v = self.level().getBlockState(m).getCollisionShape(self.level(), m);
            if (v.isEmpty()) continue;
            Vec3 at = new Vec3(p.x, m.getY() + v.max(net.minecraft.core.Direction.Axis.Y), p.z);
            return self.level().noCollision(self, AABB.ofSize(at.add(0, 1, 0), 0.6, 1.9, 0.6)) ? at : null;
        }
        return null;
    }

    private boolean sky(double up) {
        return self.level().clip(new ClipContext(self.getEyePosition(), self.getEyePosition().add(0, up, 0), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, self)).getType() == HitResult.Type.MISS;
    }

    private int between(int a, int b) {
        return Mth.nextInt(random, a, Math.max(a, b));
    }

    /** 稽古・撮影用: 決まった動きをさせる。n は 100 からの番号。応えとして行えば（reply）返しが続く */
    boolean cue(int n, ServerPlayer foe, boolean reply) {
        Vec3 way = foe.position().subtract(self.position()).multiply(1, 0, 1).normalize(), r = new Vec3(-way.z, 0, way.x);
        switch (n) {
            case MIKIRI -> sway(way);
            case HAJIKI -> parry(way);
            case TOBINOKI, SOKUTEN_L, SOKUTEN_R, BAKUTEN -> {
                Vec3 at = clear(self.position().add(n == BAKUTEN ? way.scale(-4.6) : n == TOBINOKI ? way.scale(-3.4) : r.scale(n == SOKUTEN_L ? 3.6 : -3.6)), 1.6);
                if (at == null) return false;
                begin(n, 0, reply ? How.TOBI : null);
                path(at, n == BAKUTEN ? 1.25 : n == TOBINOKI ? 0.55 : 0.35, TICKS[n - MIKIRI] - 5);
            }
            case TOBIKOSHI -> over(foe, way);
            case SHUNPO -> behind(foe);
            case KUUGERI -> kick(foe, way);
            case KUUCHUU -> rise(foe);
            case UKE -> begin(UKE, 0, How.UKE);
            default -> gap();
        }
        if (!reply) how = null;
        return true;
    }
}
