package dev.kiso.ninkai.entity.yasha.shino;

import dev.kiso.ninkai.combat.Guard;
import dev.kiso.ninkai.combat.Hit;
import dev.kiso.ninkai.combat.clash.Midare;
import dev.kiso.ninkai.entity.yasha.Migaru;
import dev.kiso.ninkai.entity.yasha.Yasha;
import dev.kiso.ninkai.fx.Fx;
import dev.kiso.ninkai.jutsu.JutsuRank;
import java.util.ArrayList;
import java.util.List;
import javax.annotation.Nullable;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.phys.Vec3;

/**
 * 篠突の返しと、遠間の手と、A級・S級の技。時刻の定数は見せる側（{@code client.yasha.shino.ShinoOugi}）と分け合う。
 * <ul>
 * <li>返し: 袖擦り（見切り） 背鳴り（背後取り） 柄当て（弾き） 軒落ち（宙返り）
 * <li>遠間: 水走り、雨燕の三羽
 * <li>A級: 雨燕（群れ） 八重時雨 音置き
 * <li>S級: 銀竹林（二の段の幕開け） 雲居断ち（三の段の幕開け）
 * </ul>
 */
public final class ShinoWaza {
    public static final int SODESURI = 10, SENARI = 11, TSUKAATE = 12, OTOSHI = 13, HASHIRI = 14, TSUBAME = 15, YAE = 16, OTO = 17, GINCHIKU = 18, KUMOI = 19;

    /** 水走り: 放つ・一tickに走る長さ・届く先・壁の厚み */
    public static final int HASHIRU = 16;
    public static final double HAYASA = 0.95, SAKI = 24, HABA = 0.95;
    /** 雨燕: カットの長さ（群れの時）・一羽目・間・相手に届くまで・飛び去るまで */
    public static final int TSUBAME_CUT = 48, TSUBAME_AIDA = 9, TSUBAME_KURU = 18, TSUBAME_SARU = 32;
    /** 八重時雨: カット・散る時・鯉口・刃・輪の広さ */
    public static final int YAE_CUT = 50, YAE_CHIRU = 26, YAE_KOI = 126, YAE_HA = YAE_KOI + 14;
    public static final double YAE_WA = 6.4;
    /** 音置き: カット・消える時・最初の筋・間・筋が見えてから音が着くまで */
    public static final int OTO_CUT = 40, OTO_KIE = 26, OTO_SUJI = 46, OTO_AIDA = 27, OTO_OKURE = 24;
    /** 高い筋（しゃがめば過ぎる）と低い筋（跳べば過ぎる）の、足元からの高さ */
    public static final double TAKAI = 1.65, HIKUI = 0.42;
    /** 銀竹林: カット・刃が落ちる三度・見せてから落ちるまで・締めの鯉口・一刀・余韻・終い */
    public static final int GIN_CUT = 98, GIN_MIE = 32, GIN_KOI = 246, GIN_HA = GIN_KOI + 14, GIN_ATO = GIN_HA + 8, GIN_OWARI = GIN_ATO + 50;
    public static final int[] GIN_CHIN = {138, 178, 216};
    /** 竹の降らない、乾いた円の広さ */
    public static final double KAWAKI = 1.7;
    /** 雲居断ち: カット・雲が落ちる・霧の中の鯉口・余韻・終い */
    public static final int KUMO_CUT = 106, KUMO_OCHI = 156, KUMO_ATO = 262, KUMO_OWARI = KUMO_ATO + 60;
    public static final int[] KUMO_KOI = {186, 222};
    /** 星明かりの帯の、半分の幅 */
    public static final double KUMO_SUKI = 1.9;

    private record Tori(int id, Vec3 from, Vec3 at, int due, double power) {}

    private final ShinoShibai s;
    private final Yasha self;
    private final RandomSource random;
    private final List<Tori> birds = new ArrayList<>();
    private Vec3 from = Vec3.ZERO, to = Vec3.ZERO, center = Vec3.ZERO, line = Vec3.ZERO;
    private double[] dry = new double[0];
    private int count, id;
    private boolean big, broke, high;

    ShinoWaza(ShinoShibai s) {
        this.s = s;
        this.self = s.body();
        this.random = self.getRandom();
    }

    static boolean is(int move) {
        return move >= SODESURI && move <= KUMOI;
    }

    // ------------------------------------------------------------ 始める

    boolean kaeshi(ServerPlayer foe, Migaru.How how) {
        double d = self.distanceTo(foe);
        switch (how) {
            case MIKIRI -> begin(d < 4.6 ? SODESURI : OTOSHI, foe);
            case HAIGO -> begin(SENARI, foe);
            case HAJIKI -> begin(d < 4 ? TSUKAATE : d < 9 ? OTOSHI : HASHIRI, foe);
            default -> begin(d < 8 ? OTOSHI : HASHIRI, foe);
        }
        return true;
    }

    /** big=群れの雨燕（A級） */
    void begin(int move, ServerPlayer foe) {
        begin(move, foe, false);
    }

    void begin(int move, ServerPlayer foe, boolean big) {
        self.getNavigation().stop();
        this.big = big;
        broke = false;
        count = 0;
        birds.clear();
        from = self.position();
        to = from;
        center = foe.position();
        s.play(move, big ? 1 : 0);
        s.look(foe.position(), 360);
        switch (move) {
            case SODESURI -> {
                Vec3 w = way(foe), r = new Vec3(-w.z, 0, w.x).scale(random.nextBoolean() ? 1 : -1);
                to = s.floor(foe.position().add(w.scale(2.0)).add(r.scale(1.1)));
                s.clip2("shino_sodesuri");
                warn(foe, 9, 0);
            }
            case SENARI -> {
                s.clip2("shino_senari");
                warn(foe, 12, 0);
            }
            case TSUKAATE -> {
                s.clip2("shino_tsukaate");
                warn(foe, 7, 0);
            }
            case OTOSHI -> {
                to = s.floor(foe.position().subtract(way(foe).scale(1.5)));
                s.clip2("shino_otoshi");
                warn(foe, 17, 1);
            }
            case HASHIRI -> s.clip2("shino_hashiri");
            case TSUBAME -> {
                s.clip2("shino_tsubame");
                if (big) s.waza("tsubame", JutsuRank.A, TSUBAME_CUT);
            }
            case YAE -> {
                s.clip2("shino_yae");
                s.waza("yae", JutsuRank.A, YAE_CUT);
            }
            case OTO -> {
                s.clip2("shino_oto");
                s.waza("oto", JutsuRank.A, OTO_CUT);
            }
            case GINCHIKU -> {
                s.clip2("shino_ginchiku");
                s.waza("ginchiku", JutsuRank.S, GIN_CUT);
            }
            case KUMOI -> {
                s.clip2("shino_kumoi");
                s.waza("kumoi", JutsuRank.S, KUMO_CUT);
            }
            default -> { }
        }
    }

    private Vec3 way(ServerPlayer foe) {
        Vec3 w = foe.position().subtract(self.position()).multiply(1, 0, 1);
        return w.lengthSqr() < 0.01 ? Vec3.directionFromRotation(0, self.getYRot()) : w.normalize();
    }

    /** 刃の来る筋の知らせ。打ち合いの一打と同じ物が出る */
    private void warn(ServerPlayer foe, int ticks, int heavy) {
        Fx.on(self, "clash/swing").dir(way(foe)).params(ticks, random.nextInt(4), 0, heavy, s.matter().ordinal()).target(foe).range(56).send();
    }

    // ------------------------------------------------------------ 毎tick

    void tick(ServerPlayer foe) {
        int t = s.time();
        switch (self.move()) {
            case SODESURI -> sodesuri(foe, t);
            case SENARI -> {
                if (t < 9) s.look(foe.position(), 14);
                if (t == 12) cut(foe, 1.2, 4.2, 0.1, Hit.Style.SLASH);
                if (t >= 34) s.rest(30);
            }
            case TSUKAATE -> tsukaate(foe, t);
            case OTOSHI -> otoshi(foe, t);
            case HASHIRI -> hashiri(foe, t);
            case TSUBAME -> tsubame(foe, t);
            case YAE -> yae(foe, t);
            case OTO -> oto(foe, t);
            case GINCHIKU -> ginchiku(foe, t);
            case KUMOI -> kumoi(foe, t);
            default -> { }
        }
    }

    /** 打ち込んでよい時。技を出し切った後には、必ずある */
    boolean open() {
        int t = s.time();
        return switch (self.move()) {
            case SODESURI -> t > 12;
            case SENARI -> t > 15;
            case TSUKAATE -> t > 21;
            case OTOSHI -> t > 18;
            case HASHIRI -> t > 20;
            case TSUBAME -> big && t > TSUBAME_CUT + 8 * TSUBAME_AIDA + 24;
            case YAE -> t > YAE_HA + 2;
            case OTO -> t > OTO_SUJI + (lines() - 1) * OTO_AIDA + OTO_OKURE;
            case GINCHIKU -> t > GIN_ATO + 4;
            case KUMOI -> t > KUMO_ATO + 4;
            default -> false;
        };
    }

    /** 今、立っていれば当たらない所（銀竹林の乾いた円・雲居断ちの星明かりの帯）。無ければ null */
    @Nullable
    Vec3 shelter(Vec3 p) {
        int t = s.time();
        if (self.move() == GINCHIKU) for (int due : GIN_CHIN) if (t >= due - GIN_MIE && t <= due + 2) {
            Vec3 best = null;
            for (int i = 0; i + 1 < dry.length; i += 2) {
                Vec3 q = new Vec3(dry[i], p.y, dry[i + 1]);
                if (best == null || q.distanceToSqr(p) < best.distanceToSqr(p)) best = q;
            }
            return best;
        }
        if (self.move() == KUMOI && t > 40 && t <= KUMO_OCHI) return new Vec3(center.x, p.y, center.z).add(line.scale(p.subtract(center).dot(line)));
        return null;
    }

    /** 音置きの、いま寄ってくる筋。1=高い 0=低い -1=無い */
    int suji() {
        int t = s.time() - OTO_SUJI;
        return self.move() == OTO && t >= 0 && t / OTO_AIDA < lines() && t % OTO_AIDA <= OTO_OKURE ? high ? 1 : 0 : -1;
    }

    /** 手の届く相手を斬る。弾かれれば true を残す */
    private boolean cut(ServerPlayer foe, double power, double reach, double launch, Hit.Style style) {
        broke = false;
        for (ServerPlayer p : s.all()) {
            Vec3 to = p.position().subtract(self.position());
            if (to.horizontalDistance() > reach || Math.abs(to.y) > 2.6 || p != foe && s.front(to) < 0.2) continue;
            s.hit2(power).style(style).knockback(0.3).launch(launch).then((w, r) -> broke |= r.guard() == Guard.Result.PARRIED).apply(p);
        }
        return broke;
    }

    private void slide(Vec3 a, Vec3 b, float u, double high) {
        Vec3 p = a.lerp(b, u).add(0, high * 4 * u * (1 - u), 0);
        self.setPos(p.x, p.y, p.z);
        self.setDeltaMovement(Vec3.ZERO);
        self.fallDistance = 0;
    }

    private void sodesuri(ServerPlayer foe, int t) {
        if (t < 5) s.look(foe.position(), 20);
        if (t >= 5 && t <= 12) {
            float u = (t - 5) / 7F;
            slide(from, to, u * (2 - u), 0);
        }
        if (t == 9) cut(foe, 1.0, 3.4, 0, Hit.Style.SLASH);
        if (t > 13) s.look(foe.position(), 12);
        if (t >= 30) s.rest(24);
    }

    private void tsukaate(ServerPlayer foe, int t) {
        if (t < 16) s.look(foe.position(), 12);
        if (t >= 4 && t <= 7) s.walk(0.22);
        if (t == 7) {
            // 柄は軽い。弾かれれば、二の太刀は出ない
            if (cut(foe, 0.5, 3.0, 0, Hit.Style.HEAVY)) {
                s.rest(16);
                return;
            }
            warn(foe, 11, 0);
        }
        if (t == 18) cut(foe, 1.1, 3.6, 0, Hit.Style.SLASH);
        if (t >= 36) s.rest(24);
    }

    private void otoshi(ServerPlayer foe, int t) {
        if (t < 12) s.look(foe.position(), 14);
        // 頂点まで追い、そこで落ちる所が決まる
        if (t == 8) to = s.floor(foe.position().subtract(way(foe).scale(1.4)));
        if (t >= 2 && t <= 17) {
            self.setNoGravity(true);
            float u = (t - 2) / 15F, e = u < 0.6F ? u * 0.75F : 0.45F + (u - 0.6F) * 1.375F;
            Vec3 p = from.lerp(to, Mth.clamp(e, 0, 1));
            double h = 3.9 * (u < 0.55F ? Math.sin(Math.PI / 2 * u / 0.55) : 1 - Math.pow((u - 0.55) / 0.45, 2));
            self.setPos(p.x, p.y + Math.max(0, h), p.z);
            self.setDeltaMovement(Vec3.ZERO);
            self.fallDistance = 0;
        }
        if (t == 17) {
            self.setNoGravity(false);
            Fx.on(self, "yasha/shino/noki").pos(self.position()).dir(Vec3.directionFromRotation(0, self.getYRot())).range(56).send();
            cut(foe, 1.5, 3.3, 0.25, Hit.Style.HEAVY);
        }
        if (t >= 42) s.rest(30);
    }

    // ------------------------------------------------------------ 遠間

    private int walls() {
        return self.phase() == 1 ? 1 : self.phase() == 2 ? 2 : 3;
    }

    private void hashiri(ServerPlayer foe, int t) {
        if (t < HASHIRU - 5) s.look(foe.position(), 18);
        if (t == HASHIRU - 5) line = way(foe);
        if (t == HASHIRU) {
            from = self.position();
            for (int i = 0; i < walls(); i++) Fx.on(self, "yasha/shino/hashiri").pos(from).dir(fan(i)).params((float) HAYASA, (float) SAKI).range(72).send();
            s.play2("yasha.shino.hashiri", 1.1F, 1);
        }
        if (t > HASHIRU && (t - HASHIRU) * HAYASA < SAKI) {
            double run = (t - HASHIRU) * HAYASA;
            for (ServerPlayer p : s.all()) for (int i = 0; i < walls(); i++) {
                Vec3 d = fan(i), q = p.position().subtract(from);
                double along = q.dot(d), side = Math.abs(q.x * d.z - q.z * d.x);
                if (Math.abs(along - run) < 0.9 && side < HABA && Math.abs(q.y) < 2.2) {
                    s.hit2(1.0).dir(d).from(p.position().subtract(d.scale(2))).style(Hit.Style.SLASH).knockback(0.4).launch(0.3).every("shino_hashiri", 20).apply(p);
                    break;
                }
            }
        }
        if (t >= 44) s.rest(20);
    }

    private Vec3 fan(int i) {
        return line.yRot((i == 0 ? 0 : i == 1 ? 0.42F : -0.42F));
    }

    // ------------------------------------------------------------ 雨燕

    private void tsubame(ServerPlayer foe, int t) {
        s.look(foe.position(), 8);
        int first = big ? TSUBAME_CUT : 12, n = big ? 9 : 3, gap = big ? TSUBAME_AIDA : 7, k = t - first;
        if (k >= 0 && k % gap == 0 && k / gap < n) {
            int i = k / gap;
            boolean boss = big && i == n - 1;
            for (ServerPlayer p : s.all()) fly(p, i, boss);
            s.play2("yasha.shino.tsubame", boss ? 1.3F : 0.9F, boss ? 0.7F : 0.95F + 0.1F * random.nextFloat());
        }
        for (Tori b : List.copyOf(birds)) {
            float u = (float) (t - b.due + TSUBAME_KURU) / TSUBAME_KURU;
            Vec3 at = path(b.from, b.at, u);
            boolean gone = u > (float) TSUBAME_SARU / TSUBAME_KURU;
            if (u > 0.55F) for (ServerPlayer p : s.all()) {
                Vec3 q = p.position().add(0, 0.9, 0).subtract(at);
                double r = b.power > 1.2 ? 1.7 : 0.95;
                if (q.horizontalDistance() > r || Math.abs(q.y) > r + 0.3) continue;
                s.hit2(b.power).dir(b.at.subtract(b.from).multiply(1, 0, 1).normalize()).from(b.from).style(Hit.Style.SLASH).knockback(0.2).apply(p);
                Fx.on(self, "yasha/shino/tsubame_chiru").pos(at).params(b.id).range(72).send();
                gone = true;
                break;
            }
            if (gone) birds.remove(b);
        }
        if (t >= first + (n - 1) * gap + TSUBAME_SARU + (big ? 14 : 2)) s.rest(big ? 70 : 20);
    }

    private void fly(ServerPlayer p, int i, boolean boss) {
        // 篠突の右と左から代わる代わる。群れの終いの一羽は正面から
        Vec3 w = way(p), d = boss ? w.scale(-1) : w.scale(-1).yRot((i % 2 == 0 ? 1 : -1) * (0.7F + 0.7F * random.nextFloat()));
        Vec3 aim = p.position().add(p.getDeltaMovement().multiply(1, 0, 1).scale(4)).add(0, 0.95, 0), f = aim.add(d.scale(boss ? 13 : 11)).add(0, boss ? 5.5 : 4 + random.nextDouble() * 2, 0);
        Tori b = new Tori(id++, f, aim, s.time() + TSUBAME_KURU, boss ? 1.6 : 0.75);
        birds.add(b);
        Fx.on(self, "yasha/shino/tsubame").pos(f).target(aim).params(b.id, boss ? 1 : 0).range(80).send();
    }

    /** 燕の道。u=1 で相手の胸、そこから同じ弧で昇って去る。両側で同じ */
    public static Vec3 path(Vec3 from, Vec3 at, float u) {
        Vec3 d = from.subtract(at);
        double k = 1 - u, dip = d.y * k * k * (0.55 + 0.45 * Math.abs(k));
        return new Vec3(at.x + d.x * k, at.y + dip, at.z + d.z * k);
    }

    // ------------------------------------------------------------ 八重時雨

    private void yae(ServerPlayer foe, int t) {
        if (t == YAE_CHIRU) {
            center = s.floor(foe.position());
            count = random.nextInt(8);
            float turn = random.nextFloat() * 360;
            Vec3 at = s.floor(ring(center, turn, count));
            self.teleportTo(at.x, at.y, at.z);
            s.look(center, 360);
            Fx.on(self, "yasha/shino/yae").pos(center).params(turn, count, YAE_HA - t).range(80).send();
        }
        if (t < YAE_CHIRU) return;
        if (t <= YAE_KOI) s.look(center, 360);
        if (t == YAE_CUT - 4) s.clip2("shino_iai");
        if (broke && t < YAE_HA) {
            // 本物が斬られた。七つの影は水に戻る
            Fx.on(self, "yasha/shino/yae_yabure").pos(self.position()).range(80).send();
            Midare.add(self, 60, foe);
            s.stagger();
            return;
        }
        if (t == YAE_KOI) {
            s.play2("yasha.shino.koiguchi", 1.3F, 1);
            s.clip2("shino_koiguchi");
        }
        if (t == YAE_HA - 3) {
            s.clip2("shino_ittou");
            s.play2("yasha.shino.nuku", 1.1F, 1);
            from = self.position();
            to = s.floor(center.add(center.subtract(from).normalize().scale(3.4)));
        }
        if (t >= YAE_HA - 2 && t <= YAE_HA + 3) {
            float u = (t - YAE_HA + 2) / 5F;
            slide(from, to, u * (2 - u), 0);
        }
        if (t == YAE_HA) {
            broke = false;
            for (ServerPlayer p : s.all()) if (p.position().subtract(center).horizontalDistance() < YAE_WA + 1) s.hit2(1.9).from(from).dir(center.subtract(from).normalize()).style(Hit.Style.SLASH).knockback(0.4).then((w, r) -> broke |= r.guard() == Guard.Result.PARRIED).apply(p);
            if (broke) {
                Midare.add(self, 40, foe);
                s.stagger();
                return;
            }
        }
        if (t == YAE_HA + 6) s.after("yae", JutsuRank.A, 30);
        if (t == YAE_HA + 12) s.clip2("shino_noutou");
        if (t >= YAE_HA + 58) s.rest(60);
    }

    /** 輪の i 番目。両側で同じ */
    public static Vec3 ring(Vec3 center, float turn, int i) {
        double a = Math.toRadians(turn + i * 45);
        return center.add(Math.sin(a) * YAE_WA, 0, Math.cos(a) * YAE_WA);
    }

    /** 芸の最中に斬られた。八重時雨なら、本物を見破られたことになる */
    void struck() {
        if (self.move() == YAE && s.time() > YAE_CUT && s.time() < YAE_HA - 2) broke = true;
    }

    // ------------------------------------------------------------ 音置き

    private int lines() {
        return (self.phase() >= 3 ? 4 : 3) + (self.serious() ? 1 : 0);
    }

    private void oto(ServerPlayer foe, int t) {
        if (t == OTO_KIE) {
            // もう斬り終えて、背の向こうに立っている
            Vec3 w = way(foe);
            to = s.floor(foe.position().add(w.scale(5.4)));
            Vec3 was = self.position();
            self.teleportTo(to.x, to.y, to.z);
            self.setYRot((float) (Mth.atan2(-w.x, w.z) * Mth.RAD_TO_DEG));
            self.yBodyRot = self.yHeadRot = self.getYRot();
            Fx.on(self, "yasha/shino/oto_ayumi").pos(was).target(to).range(72).send();
            high = random.nextBoolean();
        }
        int n = lines();
        for (int i = 0; i < n; i++) {
            int show = OTO_SUJI + i * OTO_AIDA, hit = show + OTO_OKURE;
            if (t == show) {
                // 二度続けて同じ高さのこともある。よく見ること
                if (i > 0) high = random.nextInt(4) > 0 ? !high : high;
                Vec3 c = s.floor(foe.position());
                line = way(foe).yRot((random.nextFloat() - 0.5F) * 0.8F);
                count = high ? 1 : 0;
                to = c;
                Fx.on(self, "yasha/shino/oto").pos(c.add(0, high ? TAKAI : HIKUI, 0)).dir(line).params(OTO_OKURE, high ? 1 : 0, i == n - 1 ? 1 : 0).range(80).send();
            }
            if (t == hit) {
                double h = to.y + (high ? TAKAI : HIKUI);
                s.play2("yasha.shino.oto", 1.2F, high ? 1.08F : 0.92F);
                for (ServerPlayer p : s.all()) if (p.getBoundingBox().minY < h - 0.04 && p.getBoundingBox().maxY > h + 0.04) s.hit2(i == n - 1 ? 1.5 : 1.1).dir(line).from(p.position().subtract(line.scale(3))).style(Hit.Style.SLASH).knockback(0.2).apply(p);
            }
        }
        int end = OTO_SUJI + (n - 1) * OTO_AIDA + OTO_OKURE;
        if (t == end - 12) s.clip2("shino_noutou");
        if (t == end + 4) s.after("oto", JutsuRank.A, 26);
        if (t >= end + 54) s.rest(60);
    }

    // ------------------------------------------------------------ 銀竹林

    private void ginchiku(ServerPlayer foe, int t) {
        if (t == 0 || t == 1) center = s.floor(self.home());
        if (t < 60) s.look(foe.position(), 6);
        if (t > GIN_CUT - 10 && t < GIN_KOI) s.look(foe.position(), 5);
        // 林の中を、歩いて寄ってくる
        if (t > GIN_CUT && t < GIN_KOI - 20 && self.distanceTo(foe) > 4.6 && !near(t)) s.walk(0.07);
        for (int i = 0; i < GIN_CHIN.length; i++) {
            int due = GIN_CHIN[i];
            if (t == due - GIN_MIE) {
                dry = dry(i);
                float[] v = new float[3 + dry.length];
                v[0] = i;
                v[1] = GIN_MIE;
                v[2] = random.nextInt(9000);
                for (int k = 0; k < dry.length; k++) v[3 + k] = (float) (dry[k] - (k % 2 == 0 ? center.x : center.z));
                Fx.on(self, "yasha/shino/ginchiku").pos(center).params(v).range(80).send();
                s.clip2("shino_aruku");
            }
            if (t == due - 16) s.clip2("shino_tsubanari");
            if (t == due + 2) for (ServerPlayer p : s.all()) if (!inside(p.position())) s.hit2(1.3).dir(new Vec3(0, -1, 0)).from(p.position().add(Vec3.directionFromRotation(0, p.getYRot()))).style(Hit.Style.SLASH).knockback(0).apply(p);
        }
        if (t == GIN_KOI - 20) s.clip2("shino_iai");
        if (t == GIN_KOI) {
            s.play2("yasha.shino.koiguchi", 1.4F, 1);
            s.clip2("shino_koiguchi");
        }
        if (t == GIN_HA - 3) {
            s.clip2("shino_ittou");
            s.play2("yasha.shino.nuku", 1.2F, 1);
        }
        if (t == GIN_HA) {
            Fx.on(self, "yasha/shino/gin_ittou").pos(self.position().add(0, 1.2, 0)).dir(Vec3.directionFromRotation(0, self.getYRot())).range(80).send();
            broke = false;
            for (ServerPlayer p : s.all()) {
                Vec3 q = p.position().subtract(self.position());
                if (p.isShiftKeyDown() && q.horizontalDistance() > 3 || q.y > 1.3) continue;
                s.hit2(2.1).dir(q.normalize()).style(Hit.Style.SLASH).knockback(0.7).then((w, r) -> broke |= r.guard() == Guard.Result.PARRIED).apply(p);
            }
            if (broke) Midare.add(self, 40, foe);
        }
        if (t == GIN_ATO) s.after("ginchiku", JutsuRank.S, GIN_OWARI - GIN_ATO - 4);
        if (t == GIN_ATO + 8) s.clip2("shino_noutou");
        if (t >= GIN_OWARI + (broke ? 30 : 12)) s.rest(80);
    }

    private static boolean near(int t) {
        for (int d : GIN_CHIN) if (t > d - 18 && t < d + 8) return true;
        return false;
    }

    private double[] dry(int wave) {
        List<Double> l = new ArrayList<>();
        for (ServerPlayer p : s.all()) {
            double a = random.nextDouble() * Math.PI * 2, r = 2.6 + 0.5 * wave;
            for (int k = 0; k < 8; k++, a += Math.PI / 4) {
                Vec3 q = p.position().add(Math.cos(a) * r, 0, Math.sin(a) * r);
                if (q.subtract(center).horizontalDistance() > 11.5 || q.subtract(self.position()).horizontalDistance() < 1.6 && k < 7) continue;
                l.add(q.x);
                l.add(q.z);
                break;
            }
            // 反対の側にも、もう一つ
            if (wave < 2 && l.size() < 40) {
                l.add(p.getX() - Math.cos(a) * 4.4);
                l.add(p.getZ() - Math.sin(a) * 4.4);
            }
            if (l.size() >= 40) break;
        }
        return l.stream().mapToDouble(d -> d).toArray();
    }

    private boolean inside(Vec3 p) {
        for (int i = 0; i + 1 < dry.length; i += 2) if (Mth.square(p.x - dry[i]) + Mth.square(p.z - dry[i + 1]) < Mth.square(KAWAKI + 0.25)) return true;
        return false;
    }

    // ------------------------------------------------------------ 雲居断ち

    private void kumoi(ServerPlayer foe, int t) {
        if (t < 24) s.look(foe.position(), 8);
        if (t == 10) {
            Vec3 w = way(foe), r = new Vec3(-w.z, 0, w.x).scale(random.nextBoolean() ? 1 : -1);
            // 星明かりの帯は、相手から三歩半ほど横を、少し斜めに走る
            center = s.floor(foe.position().add(r.scale(4.2)));
            line = w.yRot((random.nextFloat() - 0.5F) * 0.7F);
            Fx.on(self, "yasha/shino/kumoi").pos(center).dir(line).params(KUMO_OCHI - t, (float) KUMO_SUKI).range(90).send();
        }
        if (t == KUMO_CUT) s.clip2("shino_sei");
        if (t > KUMO_CUT && t < KUMO_OCHI) s.look(foe.position(), 6);
        if (t == KUMO_OCHI) {
            for (ServerPlayer p : s.all()) {
                Vec3 q = p.position().subtract(center);
                if (Math.abs(q.x * line.z - q.z * line.x) < KUMO_SUKI + 0.3) continue;
                s.hit2(2.2).dir(new Vec3(0, -1, 0)).from(p.position().add(Vec3.directionFromRotation(0, p.getYRot()))).style(Hit.Style.HEAVY).knockback(0).apply(p);
            }
            // 落ちた雲の中へ消える
            hide(foe);
        }
        for (int i = 0; i < KUMO_KOI.length; i++) {
            int k = KUMO_KOI[i];
            if (t == k - 14) {
                s.clip2("shino_iai");
                s.play2("yasha.shino.saya_naru", 1, 1);
            }
            if (t > k - 14 && t < k + 10) s.look(foe.position(), 20);
            if (t == k) {
                s.play2("yasha.shino.koiguchi", 1.4F, 1);
                s.clip2("shino_koiguchi");
                Fx.on(self, "yasha/shino/kumo_koi").pos(self.position()).range(72).send();
            }
            if (t == k + 11) {
                s.clip2("shino_ittou");
                s.play2("yasha.shino.nuku", 1.2F, 1);
                from = self.position();
                to = s.floor(foe.position().add(way(foe).scale(2.6)));
            }
            if (t >= k + 12 && t <= k + 17) {
                float u = (t - k - 12) / 5F;
                slide(from, to, u * (2 - u), 0);
            }
            if (t == k + 14) {
                Fx.on(self, "yasha/shino/kumo_ha").pos(from).target(to).range(72).send();
                if (cut(foe, 1.6, 4.4, 0, Hit.Style.SLASH)) {
                    Midare.add(self, 30, foe);
                    s.stagger();
                    return;
                }
            }
            if (t == k + 20 && i + 1 < KUMO_KOI.length) hide(foe);
        }
        if (t == KUMO_KOI[KUMO_KOI.length - 1] + 22) s.clip2("shino_noutou");
        if (t == KUMO_ATO) s.after("kumoi", JutsuRank.S, KUMO_OWARI - KUMO_ATO - 4);
        if (t >= KUMO_OWARI + 12) s.rest(80);
    }

    /** 霧に紛れて、別の側の五歩先に立つ */
    private void hide(ServerPlayer foe) {
        float a = (1.2F + random.nextFloat() * 1.8F) * (random.nextBoolean() ? 1 : -1);
        for (int i = 0; i < 6; i++, a += 0.9F) {
            Vec3 at = s.floor(foe.position().subtract(way(foe).yRot(a).scale(5.4)));
            if (at.subtract(self.home()).horizontalDistance() > 15 || Math.abs(at.y - foe.getY()) > 2.5) continue;
            self.teleportTo(at.x, at.y, at.z);
            s.look(foe.position(), 360);
            return;
        }
    }
}
