package dev.kiso.ninkai.entity.yasha.kurine;

import dev.kiso.ninkai.anim.NkAnim;
import dev.kiso.ninkai.combat.Guard;
import dev.kiso.ninkai.combat.Hit;
import dev.kiso.ninkai.combat.effect.NkEffects;
import dev.kiso.ninkai.entity.yasha.Enmoku;
import dev.kiso.ninkai.entity.yasha.Migaru;
import dev.kiso.ninkai.entity.yasha.Yasha;
import dev.kiso.ninkai.fx.Fx;
import dev.kiso.ninkai.jutsu.JutsuRank;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import javax.annotation.Nullable;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.phys.Vec3;

/**
 * 繰音の返しと、遠間の手と、A級・S級の技。時刻の定数は見せる側（{@code client.yasha.kurine.KuriOugi}）と分け合う。
 * <ul>
 * <li>返し: 糸払い 身代わり 糸吊り
 * <li>遠間: 傀儡振り 糸針
 * <li>A級: 綾取り 早替わり 奈落
 * <li>S級: 定式幕（二の段の幕開け） 天の十指（三の段の幕開け）
 * </ul>
 */
public final class KuriWaza {
    public static final int ITOBARAI = 10, MIGAWARI = 11, TSURI = 12, FURIKO = 13, HARI = 14, AYATORI = 15, HAYA = 16, NARAKU = 17, MAKU = 18, TEN = 19;

    /** 糸吊り: 輪が足元を追うのをやめる・引き上げる・輪の広さ */
    public static final int TSURI_TOME = 9, TSURI_HIKU = 15;
    public static final double TSURI_WA = 1.5;
    /** 傀儡振り: 吊り上げる・振り始める・振り切る */
    public static final int FURI_AGE = 3, FURI_HAJIME = 17, FURI_NAGA = 16;
    /** 糸針: 放つ・一tickに進む長さ・届く先・引き戻す */
    public static final int HARI_HANATSU = 12, HARI_MODOSU = 38;
    public static final double HARI_HAYASA = 1.5, HARI_SAKI = 21;
    /** 綾取り: カット・一つ目が描かれる・次までの間・描かれてから引かれるまで */
    public static final int AYA_CUT = 44, AYA_HAJIME = 50, AYA_AIDA = 27, AYA_HIKU = 14;
    /** 早替わり: カット・三度の入れ替わり・跳ぶ長さ・見分ける間の始まりと長さ（段ごと）・斉打ちの間 */
    public static final int HAYA_CUT = 46, HAYA_TOBU = 13, HAYA_MIRU = 112, HAYA_UCHI = 13;
    public static final int[] HAYA_KAWARU = {52, 72, 90};
    private static final int[] HAYA_MACHI = {104, 88, 76};
    private static final double HAYA_WA = 5.6;
    /** 奈落: カット・踏み鳴らす一度目・間・落ちている長さ・印が出てから落ちるまで */
    public static final int NARA_CUT = 40, NARA_FUMU = 66, NARA_AIDA = 20, NARA_AKU = 10, NARA_SHIRUSI = 20;
    /** 定式幕: カット・一度目の幕・間・一tickに走る長さ・半分の長さと半分の幅・提灯の隙間の半分・余韻・終い */
    public static final int MAKU_CUT = 98, MAKU_HAJIME = 122, MAKU_AIDA = 64, MAKU_ATO = MAKU_HAJIME + 3 * MAKU_AIDA + 34, MAKU_OWARI = MAKU_ATO + 74;
    public static final double MAKU_HAYASA = 0.52, MAKU_NAGASA = 14, MAKU_HABA = 17, MAKU_SUKI = 1.6;
    /** 天の十指: カット・一本目・間・影が出てから刺さるまで・手を打つ・赤い糸が垂れる・切るまでの間・余韻 */
    public static final int TEN_CUT = 106, TEN_HAJIME = 128, TEN_AIDA = 12, TEN_KAGE = 20, TEN_UTSU = TEN_HAJIME + 10 * TEN_AIDA + 22, TEN_ITO = TEN_UTSU + 26, TEN_MACHI = 130;
    public static final double TEN_YUBI = 1.5;

    private record Yubi(Vec3 at, int due) {}

    private record Hiki(int due, List<Aya.Ito> ito) {}

    private record Maku(Vec3 center, Vec3 dir, double gap, int due, double from, double to) {}

    private final KuriShibai s;
    private final Yasha self;
    private final KuriZa za;
    private final RandomSource random;
    private Vec3 from = Vec3.ZERO, to = Vec3.ZERO, center = Vec3.ZERO, line = Vec3.ZERO;
    private boolean broke, found;
    private int count, over;
    /** 奈落の、踏むごとに落ちる板 */
    private final int[] mask = new int[8];
    @Nullable private Kugutsu one;
    private final List<Yubi> yubi = new ArrayList<>();
    private final List<Hiki> hiki = new ArrayList<>();
    private final List<Maku> maku = new ArrayList<>();
    private final List<Integer> kata = new ArrayList<>();
    /** 早替わりの五人（本人は -1）と、それぞれの立つ所 */
    private final List<Integer> men = new ArrayList<>();
    private final List<Integer> seat = new ArrayList<>();
    private float turn;

    KuriWaza(KuriShibai s) {
        this.s = s;
        self = s.body();
        za = s.za;
        random = self.getRandom();
    }

    static boolean is(int move) {
        return move >= ITOBARAI && move <= TEN;
    }

    static boolean big(int move) {
        return move >= AYATORI && move <= TEN;
    }

    private int phase() {
        return Mth.clamp(self.phase(), 1, 3) - 1;
    }

    // ------------------------------------------------------------ 始める

    boolean kaeshi(ServerPlayer foe, Migaru.How how) {
        double d = self.distanceTo(foe);
        begin(switch (how) {
            case MIKIRI, HAJIKI -> d < 5 ? ITOBARAI : TSURI;
            case HAIGO -> MIGAWARI;
            default -> d < 9 ? TSURI : za.ready() != null ? FURIKO : HARI;
        }, foe);
        return true;
    }

    void begin(int move, ServerPlayer foe) {
        self.getNavigation().stop();
        broke = found = false;
        count = over = 0;
        one = null;
        yubi.clear();
        hiki.clear();
        maku.clear();
        from = to = self.position();
        center = foe.position();
        if (big(move)) {
            za.still();
            // 場の端で始めても、技は場の中に収める
            Vec3 c = center.subtract(self.home()).multiply(1, 0, 1);
            if (c.horizontalDistance() > 12) center = s.floor(self.home().add(c.normalize().scale(12)));
        }
        s.act(move);
        s.face(foe.position(), 360);
        switch (move) {
            case ITOBARAI -> {
                s.clip("kuri_itobarai");
                s.warn(self, foe, 9, 0);
            }
            case MIGAWARI -> {
                s.clip("kuri_migawari");
                one = za.ready();
                to = back(foe, 7);
            }
            case TSURI -> {
                s.clip("kuri_tsuri");
                s.fx("yasha/kuri/tsuri").pos(foe.position()).target(foe).params(TSURI_TOME, TSURI_HIKU, (float) TSURI_WA).send();
            }
            case FURIKO -> {
                s.clip("kuri_furiko");
                one = za.ready();
                if (one == null) begin(HARI, foe);
            }
            case HARI -> s.clip("kuri_tsuki");
            case AYATORI -> {
                s.clip("kuri_utsu");
                s.waza("ayatori", JutsuRank.A, AYA_CUT);
                kata.clear();
                kata.addAll(List.of(Aya.KAWA, Aya.FUNE, Aya.HOUKI, Aya.HASHI));
                Collections.shuffle(kata, new java.util.Random(random.nextLong()));
                if (phase() == 2) kata.add(1 + random.nextInt(3), Aya.HOSHI);
            }
            case HAYA -> {
                s.clip("kuri_hayagawari");
                s.waza("hayagawari", JutsuRank.A, HAYA_CUT);
            }
            case NARAKU -> {
                s.clip("kuri_warau");
                s.waza("naraku", JutsuRank.A, NARA_CUT);
            }
            case MAKU -> {
                s.clip("kuri_kamae");
                za.exitAll();
                s.waza("joushikimaku", JutsuRank.S, MAKU_CUT);
            }
            case TEN -> {
                s.clip("kuri_ten");
                za.exitAll();
                s.waza("ten_no_jusshi", JutsuRank.S, TEN_CUT);
            }
            default -> { }
        }
    }

    private Vec3 back(ServerPlayer foe, double r) {
        Vec3 w = s.way(foe.position(), self.position());
        for (float a : new float[] {0, 0.6F, -0.6F, 1.2F, -1.2F}) {
            Vec3 p = s.stand(foe.position().add(w.yRot(a).scale(r)));
            if (p != null) return p;
        }
        return self.position();
    }

    // ------------------------------------------------------------ 毎tick

    void tick(ServerPlayer foe) {
        int t = s.time();
        switch (self.move()) {
            case ITOBARAI -> {
                if (t < 6) s.face(foe.position(), 16);
                if (t == 9 && s.cut(self, 1.0, 5.0, 0, 0, Hit.Style.SLASH)) broke = true;
                if (t >= 32) s.back(26);
            }
            case MIGAWARI -> migawari(foe, t);
            case TSURI -> tsuri(foe, t);
            case FURIKO -> furiko(foe, t);
            case HARI -> hari(foe, t);
            case AYATORI -> ayatori(foe, t);
            case HAYA -> hayagawari(foe, t);
            case NARAKU -> naraku(foe, t);
            case MAKU -> maku(foe, t);
            case TEN -> ten(foe, t);
            default -> { }
        }
    }

    /** 打ち込んでよい時。技を出し切った後には、必ずある。早替わりの間は、見破れば通る */
    boolean open() {
        int t = s.time();
        return switch (self.move()) {
            case ITOBARAI -> t > 13;
            case MIGAWARI -> t > 22;
            case TSURI -> t > TSURI_HIKU + 3;
            case FURIKO -> t > FURI_HAJIME + FURI_NAGA;
            case HARI -> t > HARI_MODOSU + 16;
            case AYATORI -> t > AYA_HAJIME + AYA_AIDA * (kata() - 1) + AYA_HIKU + 6;
            case HAYA -> t > HAYA_MIRU && t < over || t > over + 6 * HAYA_UCHI;
            case NARAKU -> t > stomp(stomps() - 1) + NARA_AKU;
            case MAKU -> t > MAKU_ATO;
            case TEN -> over > 0 && t > over + 4;
            default -> false;
        };
    }

    /** 技の間に受けた傷の通り方。早替わりを見破ったなら、そこで崩れる */
    float hurt(float amount) {
        int m = self.move(), t = s.time();
        if (m == HAYA && t > HAYA_MIRU && t < over) {
            found = true;
            return amount * 1.5F;
        }
        return big(m) && !open() ? amount * 0.4F : amount;
    }

    // ------------------------------------------------------------ 返し

    private void migawari(ServerPlayer foe, int t) {
        if (t >= 5 && t <= 15) s.slide(from, to, (t - 5) / 10F, 1.3);
        if (t == 5) {
            s.fx("yasha/kuri/kemuri").pos(from).send();
            if (one != null) {
                one.setPos(from.add(0, 4.5, 0));
                one.carry(from.add(0, 4.5, 0), s.floor(from), 0, 5);
                one.turnTo(foe.position(), 360);
                za.play(one, 1);
            }
        }
        s.face(foe.position(), 14);
        if (t >= 34) s.back(24);
    }

    private void tsuri(ServerPlayer foe, int t) {
        s.face(foe.position(), 12);
        if (t <= TSURI_TOME) center = foe.position();
        if (t == TSURI_HIKU) for (ServerPlayer p : s.foes()) {
            Vec3 d = p.position().subtract(center);
            if (d.horizontalDistance() > TSURI_WA || Math.abs(d.y) > 1.6 || s.uki(p) > 0.5) continue;
            s.hit(0.8).from(Enmoku.mae(p)).style(Hit.Style.LIGHT).knockback(0).launch(0.95).then((w, r) -> broke |= r.guard() == Guard.Result.PARRIED).apply(p);
        }
        if (t >= 46) s.back(24);
    }


    // ------------------------------------------------------------ 遠間

    /** 一体を天へ吊り、大きく振って相手のいる所を通す */
    private void furiko(ServerPlayer foe, int t) {
        if (one == null || one.isRemoved()) {
            if (t > 20) s.back(20);
            return;
        }
        s.face(foe.position(), 10);
        if (t == FURI_AGE) {
            Vec3 w = s.way(foe);
            // 右手から左手へ、相手の胸の高さを抜ける弧
            line = new Vec3(-w.z, 0, w.x).scale(random.nextBoolean() ? 1 : -1);
            Vec3 a = foe.position().subtract(line.scale(Kugutsu.haba() / 2)).add(0, Kugutsu.takasa(), 0);
            one.teru(FURI_HAJIME + FURI_NAGA - FURI_AGE);
            one.mode(Kugutsu.FURIKO, FURI_HAJIME + FURI_NAGA - FURI_AGE);
            one.carry(one.position(), a, 1.5, FURI_HAJIME - FURI_AGE);
            NkAnim.play(one, "kugutsu_kamae");
        }
        if (t == FURI_HAJIME) {
            // 振り始めで狙いが決まる。ここからは曲がらない
            center = foe.position();
            Vec3 h = line.scale(Kugutsu.haba() / 2), up = new Vec3(0, Kugutsu.takasa(), 0);
            one.swing(center.subtract(h).add(up), center.add(h).add(up), FURI_NAGA);
            one.turnTo(center, 360);
            s.fx("yasha/kuri/furiko").pos(center).dir(line).params(FURI_NAGA).send();
            s.warn(one, foe, FURI_NAGA / 2 - 1, 1);
        }
        if (t > FURI_HAJIME + 3 && t < FURI_HAJIME + FURI_NAGA - 3) for (ServerPlayer p : s.foes()) {
            Vec3 d = p.position().subtract(one.position());
            if (d.horizontalDistance() > 1.7 || d.y > 1.9 || d.y < -2.2) continue;
            Kugutsu k = one;
            s.hit(1.4).via(k).from(k.position().subtract(line)).dir(line).style(Hit.Style.HEAVY).knockback(1.1).launch(0.25).every("kuri_furiko", 20).then((w, r) -> {
                if (r.guard() == Guard.Result.PARRIED && k.mode() == Kugutsu.FURIKO) za.snap(k, p);
            }).apply(p);
        }
        if (t >= 48) s.back(20);
    }

    /** 三本の針。刺さって、糸で引き戻され、背から来る */
    private void hari(ServerPlayer foe, int t) {
        if (t < HARI_HANATSU - 4) s.face(foe.position(), 18);
        if (t == HARI_HANATSU - 4) line = s.way(foe);
        if (t == HARI_HANATSU) {
            from = self.position();
            s.fx("yasha/kuri/hari").pos(from).dir(line).params((float) HARI_HAYASA, (float) HARI_SAKI, HARI_MODOSU - HARI_HANATSU, needles()).send();
        }
        if (t == HARI_MODOSU - 14) s.clip("kuri_hiku");
        double run = t <= HARI_MODOSU ? (t - HARI_HANATSU) * HARI_HAYASA : HARI_SAKI - (t - HARI_MODOSU) * HARI_HAYASA;
        if (t > HARI_HANATSU && run > 0 && run < HARI_SAKI) for (ServerPlayer p : s.foes()) for (int i = 0; i < needles(); i++) {
            Vec3 d = fan(line, i), q = p.position().subtract(from);
            double along = q.dot(d), side = Math.abs(q.x * d.z - q.z * d.x);
            if (Math.abs(along - run) > 1.0 || side > 0.65 || Math.abs(q.y) > 2.4) continue;
            boolean kaeri = t > HARI_MODOSU;
            s.hit(kaeri ? 0.8 : 0.9).from(p.position().subtract(d.scale(kaeri ? -2 : 2))).dir(kaeri ? d.scale(-1) : d).style(Hit.Style.LIGHT).knockback(0.2).every(kaeri ? "kuri_hari_k" : "kuri_hari", 22).apply(p);
            break;
        }
        if (t >= HARI_MODOSU + 26) s.back(20);
    }

    private int needles() {
        return phase() == 0 ? 3 : 5;
    }

    /** 針の向き。真ん中から左右へ交互に開く */
    public static Vec3 fan(Vec3 d, int i) {
        return d.yRot((i + 1) / 2 * 0.27F * (i % 2 == 0 ? 1 : -1));
    }

    // ------------------------------------------------------------ 綾取り

    private int kata() {
        return Math.min(kata.size(), 2 + phase() + (phase() == 2 ? 1 : 0));
    }

    private void ayatori(ServerPlayer foe, int t) {
        s.face(foe.position(), 6);
        if (t == AYA_HAJIME - 10) s.clip("kuri_ayatori");
        int i = (t - AYA_HAJIME) / AYA_AIDA, q = (t - AYA_HAJIME) % AYA_AIDA;
        if (t >= AYA_HAJIME && i < kata() && q == 0) {
            Vec3 c = s.floor(foe.position());
            float yaw = random.nextInt(360);
            hiki.add(new Hiki(t + AYA_HIKU, Aya.draw(kata.get(i), c, yaw)));
            s.fx("yasha/kuri/aya").pos(c).params(kata.get(i), yaw, AYA_HIKU).send();
            // 五つ目は、もう一度あたまから
            if (i == 4) s.clip("kuri_ayatori");
        }
        for (Hiki h : hiki) if (h.due == t) {
            s.sound("yasha.kuri.hajiku", 1.1F, 1);
            for (ServerPlayer p : s.foes()) if (Aya.hits(h.ito, p.position(), s.uki(p)))
                s.hit(1.1).from(Enmoku.mae(p)).style(Hit.Style.SLASH).knockback(0).launch(0.35).then((w, r) -> broke |= r.guard() == Guard.Result.PARRIED).apply(p);
        }
        hiki.removeIf(h -> h.due <= t);
        int end = AYA_HAJIME + AYA_AIDA * (kata() - 1) + AYA_HIKU;
        if (t == end + 6) s.clip(broke ? "kuri_kuzure" : "kuri_warau");
        if (t >= end + (broke ? 66 : 44)) s.after(s.between(110, 150));
    }

    // ------------------------------------------------------------ 早替わり

    private Vec3 seatAt(int i) {
        return s.floor(center.add(new Vec3(0, 0, HAYA_WA).yRot((turn + i * 72) * Mth.DEG_TO_RAD)));
    }

    /**
     * 自分も傀儡の装いになって、五人で輪になり、三度入れ替わる。糸の付いていないひとりが本物。
     * 目で追ってもいいし、糸を探してもいい。違う者を打てば糸が絡む。見つけられなければ、順に打ちかかってくる
     */
    private void hayagawari(ServerPlayer foe, int t) {
        if (t == HAYA_CUT - 18) {
            turn = random.nextFloat() * 360;
            over = HAYA_MIRU + HAYA_MACHI[phase()];
            List<Integer> all = new ArrayList<>(List.of(Kugutsu.MUSHA, Kugutsu.HANA, Kugutsu.KITSUNE, Kugutsu.OKINA));
            int as = all.remove(random.nextInt(all.size()));
            all.add(Kugutsu.ONI);
            men.clear();
            men.addAll(all);
            men.add(random.nextInt(5), -1);
            seat.clear();
            for (int i = 0; i < 5; i++) seat.add(i);
            za.exitAll();
            s.disguise(as);
            for (int i = 0; i < 5; i++) {
                Vec3 p = seatAt(i);
                s.fx("yasha/kuri/kemuri").pos(p).send();
                int m = men.get(i);
                if (m < 0) self.teleportTo(p.x, p.y, p.z);
                else {
                    za.enter(m, p, 1);
                    Kugutsu k = za.get(m);
                    k.setPos(p);
                    k.drop();
                    k.mode(Kugutsu.TSURI, 1);
                    NkAnim.play(k, "kugutsu_tatsu");
                }
            }
            from = to = self.position();
        }
        if (men.isEmpty()) return;
        for (int n = 0; n < HAYA_KAWARU.length; n++) if (t == HAYA_KAWARU[n]) {
            // 二組ずつ入れ替わる。速くなるが、誰も消えない
            List<Integer> to2 = new ArrayList<>(seat);
            Collections.rotate(to2, 1 + random.nextInt(4));
            if (random.nextBoolean()) Collections.swap(to2, random.nextInt(5), random.nextInt(5));
            s.sound("yasha.kuri.ki", 1.1F, 0.94F + 0.06F * n);
            for (int i = 0; i < 5; i++) {
                Vec3 p = seatAt(to2.get(i));
                double high = 0.9 + 0.7 * (i % 3);
                if (men.get(i) < 0) {
                    from = self.position();
                    to = p;
                } else {
                    Kugutsu k = za.get(men.get(i));
                    k.carry(k.position(), p, high, HAYA_TOBU);
                }
            }
            count = t;
            Collections.copy(seat, to2);
        }
        if (count > 0 && t > count && t <= count + HAYA_TOBU) {
            float u = (float) (t - count) / HAYA_TOBU;
            s.slide(from, to, u * u * (3 - 2 * u) * 0.5F + u * 0.5F, 1.2);
        }
        if (t < over || found) {
            s.face(center, 14);
            for (int m : men) if (m >= 0) za.get(m).turnTo(center, 14);
        }
        if (t == HAYA_MIRU) s.say("mitsukete", 200);
        if (t > HAYA_MIRU && t < over && found) {
            reveal();
            men.clear();
            for (int i = 0; i < 6; i++) if (za.out(i)) za.fall(za.get(i), 400);
            s.recast();
            s.stagger(true);
            return;
        }
        // 見つけられなかった。輪の順に、ひとりずつ
        if (t >= over) {
            int i = (t - over) / HAYA_UCHI, q = (t - over) % HAYA_UCHI;
            if (i < 5) rush(foe, men.get(i), q, i == 4);
            if (i >= 1 && i <= 5) rush2(men.get(i - 1), q);
            if (t == over + 5 * HAYA_UCHI + 8) reveal();
            if (t >= over + 6 * HAYA_UCHI + 34) {
                men.clear();
                s.recast();
                s.after(s.between(90, 130));
            }
        }
    }

    /** 番が来た者が、知らせを出してから跳び込む */
    private void rush(ServerPlayer foe, int m, int q, boolean last) {
        Kugutsu k = m < 0 ? null : za.get(m);
        if (k != null && k.mode() == Kugutsu.KUZURE) return;
        if (q == 0) {
            if (k != null) {
                k.turnTo(foe.position(), 360);
                k.teru(HAYA_UCHI);
                s.warn(k, foe, HAYA_UCHI, last ? 1 : 0);
                Vec3 w = s.way(k.position(), foe.position());
                k.carry(k.position(), s.floor(foe.position().subtract(w.scale(1.6))), 0.7, HAYA_UCHI - 1);
                NkAnim.play(k, "kugutsu_uchi");
            } else {
                s.face(foe.position(), 360);
                s.warn(self, foe, HAYA_UCHI, 1);
                from = self.position();
                to = s.floor(foe.position().subtract(s.way(foe).scale(2.2)));
                s.clip("kuri_harai");
            }
        }
        if (k == null && q > 0) s.slide(from, to, q / (HAYA_UCHI - 1F), 0.5);
    }

    /** 跳び込んだ者の刃が届く時 */
    private void rush2(int m, int q) {
        if (q != 0) return;
        if (m < 0) {
            s.cut(self, 1.2, 4.0, 0, 0, Hit.Style.SLASH);
            return;
        }
        Kugutsu k = za.get(m);
        if (k.mode() == Kugutsu.KUZURE) return;
        if (s.cut(k, 0.8, 3.0, 0, 0, Hit.Style.SLASH)) za.snap(k, null);
        else k.teru(0);
    }

    /** 元の装いに戻る */
    private void reveal() {
        s.fx("yasha/kuri/kemuri").pos(self.position()).send();
        s.sound("yasha.kuri.ki", 1.2F, 1);
        s.disguise(-1);
    }

    /** 輪の中の、違う者を打った */
    boolean miss(Kugutsu k, ServerPlayer by) {
        if (self.move() != HAYA || s.time() <= HAYA_CUT) return false;
        if (s.time() < over) {
            s.hit(0.4).via(k).from(k.position()).style(Hit.Style.LIGHT).knockback(0).effect(NkEffects.BOUND, 20).apply(by);
            s.say("hazure", 160);
        }
        za.fall(k, 400);
        return true;
    }

    // ------------------------------------------------------------ 奈落

    private int stomps() {
        return phase() == 2 ? 8 : 4;
    }

    private static int stomp(int k) {
        return NARA_FUMU + NARA_AIDA * k + (k >= 4 ? 16 : 0);
    }

    private void naraku(ServerPlayer foe, int t) {
        s.face(foe.position(), 6);
        if (t == NARA_CUT - 1) center = s.floor(Butaiita.snap(self.home(), foe.position()));
        for (int k = 0; k < stomps(); k++) {
            int due = stomp(k);
            if (t == due - 14 && k % 4 == 0) s.clip("kuri_naraku");
            if (t == due - NARA_SHIRUSI) {
                int[] feet = s.foes().stream().mapToInt(p -> Butaiita.at(center, p.position())).toArray();
                mask[k] = Butaiita.pick(random, feet, k == stomps() - 1 ? 0.72F : 0.34F + 0.05F * (k % 4));
                s.fx("yasha/kuri/naraku").pos(center).params(Butaiita.low(mask[k]), Butaiita.high(mask[k]), NARA_SHIRUSI, NARA_AKU, k == stomps() - 1 ? 1 : 0).send();
            }
            if (t >= due && t < due + NARA_AKU) for (ServerPlayer p : s.foes()) {
                if (!Butaiita.open(mask[k], Butaiita.at(center, p.position())) || s.uki(p) > 0.9 || Math.abs(p.getY() - center.y) > 3) continue;
                s.hit(1.2).from(Enmoku.mae(p)).dir(new Vec3(0, 1, 0)).style(Hit.Style.HEAVY).knockback(0).launch(0.78).every("kuri_naraku", 24).apply(p);
            }
        }
        int end = stomp(stomps() - 1) + NARA_AKU;
        if (t == end + 4) s.clip("kuri_warau");
        if (t >= end + 46) s.after(s.between(100, 140));
    }

    // ------------------------------------------------------------ 定式幕

    /** 三色の幕が、場を端から端まで三度走る。提灯の灯った切れ目だけが抜け道。四度目は両の袖から同時に来て、真ん中で合わさる */
    private void maku(ServerPlayer foe, int t) {
        if (t == 26) s.clip("kuri_maku");
        if (t == MAKU_CUT - 6) {
            // 幕の間、本人は舞台の袖へ下がる
            Vec3 p = back(foe, 11);
            self.teleportTo(p.x, p.y, p.z);
            center = s.floor(clampHome(foe.position()));
        }
        if (t > MAKU_CUT) s.face(foe.position(), 6);
        for (int k = 0; k < 4; k++) {
            int due = MAKU_HAJIME + MAKU_AIDA * k;
            if (t == due - 24) {
                // 前と同じ袖からは来ない
                count += 1 + random.nextInt(3);
                Vec3 d = new Vec3(1, 0, 0).yRot(count * Mth.HALF_PI);
                double g = gap(foe, d);
                sweep(center, d, g, due, -MAKU_NAGASA, k == 3 ? 0 : MAKU_NAGASA);
                if (k == 3) sweep(center, d.scale(-1), -g + (g > 0 ? 5.5 : -5.5), due, -MAKU_NAGASA, 0);
                if (k % 2 == 1) s.clip("kuri_maku");
            }
        }
        for (Maku m : maku) {
            double x = m.from + (t - m.due) * MAKU_HAYASA;
            if (t < m.due || x > m.to) continue;
            Vec3 side = new Vec3(-m.dir.z, 0, m.dir.x);
            for (ServerPlayer p : s.foes()) {
                Vec3 q = p.position().subtract(m.center);
                double a = q.dot(m.dir), b = q.dot(side);
                if (Math.abs(a - x) > 0.6 || Math.abs(b) > MAKU_HABA || Math.abs(b - m.gap) < MAKU_SUKI || Math.abs(q.y) > 7) continue;
                s.hit(1.2).from(p.position().subtract(m.dir.scale(2))).dir(m.dir).style(Hit.Style.HEAVY).knockback(0.9).launch(0.3).every("kuri_maku", 22).apply(p);
            }
        }
        maku.removeIf(m -> m.from + (t - m.due) * MAKU_HAYASA > m.to);
        if (t == MAKU_ATO - 10) {
            Vec3 p = back(foe, 5);
            self.teleportTo(p.x, p.y, p.z);
            s.face(foe.position(), 360);
        }
        if (t == MAKU_ATO) {
            s.clip("kuri_kuzure");
            s.ato("joushikimaku", JutsuRank.S, 24);
        }
        if (t >= MAKU_OWARI) {
            za.change(foe);
            s.after(130);
        }
    }

    private Vec3 clampHome(Vec3 p) {
        Vec3 c = p.subtract(self.home()).multiply(1, 0, 1);
        return c.horizontalDistance() > 10 ? self.home().add(c.normalize().scale(10)) : p;
    }

    /** 提灯の切れ目。いま立っている所のまわりから、走れば届く所に */
    private double gap(ServerPlayer foe, Vec3 d) {
        double b = foe.position().subtract(center).dot(new Vec3(-d.z, 0, d.x)), g = b + (random.nextBoolean() ? 1 : -1) * (3.2 + 3.2 * random.nextDouble());
        if (Math.abs(g) > 9) g = b - Math.signum(g) * 4;
        return Mth.clamp(g, -9, 9);
    }

    private void sweep(Vec3 c, Vec3 d, double gap, int due, double a, double b) {
        maku.add(new Maku(c, d, gap, due, a, b));
        s.fx("yasha/kuri/maku").pos(c).dir(d).params((float) gap, 24, (float) a, (float) b).send();
    }

    // ------------------------------------------------------------ 天の十指

    /** 舞台の天井が開いて、大きな手が下りてくる。十本の指が順に刺さり、手が打ち鳴らされ、最後に一本の赤い糸が垂れる */
    private void ten(ServerPlayer foe, int t) {
        s.face(foe.position(), 4);
        for (int i = 0; i < 10; i++) if (t == TEN_HAJIME + TEN_AIDA * i - TEN_KAGE) poke(foe, i, t);
        for (Yubi y : yubi) if (y.due == t) for (ServerPlayer p : s.foes()) {
            Vec3 d = p.position().subtract(y.at);
            if (d.horizontalDistance() < TEN_YUBI && Math.abs(d.y) < 3) s.hit(1.3).from(p.position().add(d.lengthSqr() < 0.01 ? new Vec3(0.1, 0, 0) : d.scale(-1))).style(Hit.Style.HEAVY).knockback(0.7).launch(0.2).every("kuri_yubi", 8).apply(p);
        }
        yubi.removeIf(y -> y.due <= t);
        if (t == TEN_UTSU - 18) {
            s.clip("kuri_te_utsu");
            center = s.floor(foe.position());
            s.fx("yasha/kuri/utsu").pos(center).dir(s.way(foe)).params(18).send();
        }
        if (t >= TEN_UTSU && t < TEN_UTSU + 26) {
            // 打ち鳴らした手から、ひと筋の輪。跳べば過ぎる
            double r = 0.8 + (t - TEN_UTSU) * 0.62;
            for (ServerPlayer p : s.foes()) {
                Vec3 d = p.position().subtract(center);
                if (Math.abs(d.horizontalDistance() - r) < 0.6 && s.uki(p) < 0.35 && Math.abs(d.y) < 3) s.hit(1.4).from(center).style(Hit.Style.HEAVY).knockback(0.8).launch(0.4).every("kuri_utsu", 20).apply(p);
            }
        }
        if (t == TEN_ITO) {
            s.clip("kuri_ten");
            Vec3 at = s.around(foe.position(), 5.5);
            if (at == null) at = s.floor(center);
            one = Kugutsu.summon(self, Kugutsu.AKAITO, at);
            one.mode(Kugutsu.TSURI, 1);
            one.kizu = 0;
            s.fx("yasha/kuri/akaito").pos(at).entity(one).params(TEN_MACHI).send();
            s.say("akaito", 300);
        }
        if (over == 0 && one != null && t > TEN_ITO && t < TEN_ITO + TEN_MACHI && (t - TEN_ITO) % 26 == 13) poke(foe, (t - TEN_ITO) / 26 % 10, t);
        if (over == 0 && t == TEN_ITO + TEN_MACHI) {
            // 切れなかった。手が握り込む
            if (one != null) one.discard();
            one = null;
            center = s.floor(foe.position());
            s.fx("yasha/kuri/nigiru").pos(center).params(26, 3.6F).send();
            s.clip("kuri_te_utsu", 0.8F);
        }
        if (over == 0 && t == TEN_ITO + TEN_MACHI + 26) {
            for (ServerPlayer p : s.foes()) if (p.position().subtract(center).horizontalDistance() < 3.6) s.hit(1.9).from(Enmoku.mae(p)).style(Hit.Style.HEAVY).knockback(0.2).launch(0.6).apply(p);
            over = t + 12;
        }
        if (over > 0 && t == over) {
            s.clip("kuri_kuzure");
            s.ato("ten_no_jusshi", JutsuRank.S, 24);
        }
        if (over > 0 && t >= over + (found ? 112 : 70)) {
            za.change(foe);
            s.after(140);
        }
    }

    private void poke(ServerPlayer foe, int i, int t) {
        // 奇数の指は、行き先を読んで刺す
        Vec3 v = foe.getDeltaMovement().multiply(1, 0, 1), at = foe.position().add(i % 2 == 1 ? v.normalize().scale(Math.min(3, v.length() * 18)) : Vec3.ZERO);
        at = s.floor(at);
        yubi.add(new Yubi(at, t + TEN_KAGE));
        s.fx("yasha/kuri/yubi").pos(at).params(TEN_KAGE, (float) TEN_YUBI, i).send();
    }

    /** 赤い糸が打たれた。三度で切れる */
    void red(Kugutsu k, ServerPlayer by) {
        if (one != k || over > 0) return;
        k.kizu++;
        Fx.on(k, "yasha/kuri/akaito_kizu").params(k.kizu).range(72).send();
        if (k.kizu < 3) return;
        found = true;
        k.discard();
        one = null;
        over = s.time() + 6;
        s.fx("yasha/kuri/hodoke").send();
        s.wound(0.02F);
    }

    /** 途中で止められた（段が変わった・別れ）時に、残った物を片付ける */
    void cancel() {
        yubi.clear();
        hiki.clear();
        maku.clear();
        men.clear();
        over = 0;
        if (one != null && one.kata() == Kugutsu.AKAITO) one.discard();
        one = null;
    }
}
