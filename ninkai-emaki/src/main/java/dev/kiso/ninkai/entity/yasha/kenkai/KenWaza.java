package dev.kiso.ninkai.entity.yasha.kenkai;

import dev.kiso.ninkai.combat.Guard;
import dev.kiso.ninkai.combat.Hit;
import dev.kiso.ninkai.combat.clash.Midare;
import dev.kiso.ninkai.combat.effect.NkEffects;
import dev.kiso.ninkai.entity.yasha.Enmoku;
import dev.kiso.ninkai.entity.yasha.Migaru;
import dev.kiso.ninkai.entity.yasha.Yasha;
import dev.kiso.ninkai.jutsu.JutsuRank;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.phys.Vec3;

/**
 * 硯海の返しと、遠間の手と、A級・S級の技。時刻の定数は見せる側（{@code client.yasha.kenkai}）と分け合う。
 * <ul>
 * <li>返し: 墨はね 留守 朱入れ
 * <li>遠間: 走り書き 墨つぶて
 * <li>A級: 四字 山水 墨流し
 * <li>S級: 天地書き（二の段の幕開け） 紺紙金泥（三の段の幕開け）
 * </ul>
 */
public final class KenWaza {
    public static final int HANE = 10, RUSU = 11, SHUIRE = 12, HASHIRI = 13, TSUBUTE = 14, YOJI = 15, SANSUI = 16, NAGASHI = 17, TENCHI = 18, KONDEI = 19;

    /** 墨はね: 当たり */
    public static final int HANE_ATARI = 9;
    /** 留守: 消える・背に立つ・振り下ろしの当たり */
    public static final int RUSU_KIE = 12, RUSU_DERU = 18, RUSU_UCHI = 14;
    /** 朱入れ: 輪が足元を追うのをやめる・閉じる・広さ */
    public static final int SHU_TOME = 15, SHU_TOJI = 32;
    public static final double SHU_HIRO = 2.7;
    /** 走り書き: 走り出す・一tickに進む長さ・届く先・うねりの幅と長さ */
    public static final int HASHI_DERU = 13;
    public static final double HASHI_HAYASA = 0.92, HASHI_SAKI = 23, HASHI_UNERI = 1.5, HASHI_NAMI = 6.5;
    /** 墨つぶて: 放つ三度・着くまで・染みの広さ・染みの残る長さ */
    public static final int[] TSUBU = {9, 18, 27};
    public static final int TSUBU_TOBU = 13, TSUBU_NOKORU = 90;
    public static final double TSUBU_HIRO = 1.7;
    /** 四字: カット・一度目・書き上がるまで（だんだん速く）・書いてから本当になるまで・次まで・枡の広さ */
    public static final int YOJI_CUT = 54, YOJI_HAJIME = 62, YOJI_AKERU = 15;
    public static final int[] YOJI_KAKU = {22, 18, 14, 12}, YOJI_MATSU = {24, 20, 17, 15};
    public static final double YOJI_HIRO = 11;
    /** 山水: カット・山の立つ三度・印が出てから立つまで・横一文字を振る・一tickに走る長さ・山の太さ */
    public static final int SAN_CUT = 40, SAN_KAGE = 18, SAN_FURU = 122;
    public static final int[] SAN_YAMA = {52, 66, 80};
    public static final double SAN_HAYASA = 1.15, SAN_SAKI = 24, SAN_FUTOSA = 1.7;
    /** 墨流し: カット（この間は一滴目が広がっているだけ）・終い */
    public static final int NAGA_CUT = 44, NAGA_OWARI = 200;
    /** 天地書き: カット・一字目・見せる長さ・一画の間・筆が画を引く長さ・字と字の間・字の一辺・画の幅の半分 */
    public static final int TEN_CUT = 108, TEN_HAJIME = 118, TEN_MISERU = 30, TEN_KAKU = 14, TEN_HIKU = 9, TEN_AIDA = 14;
    public static final double TEN_ICHIJI = 15, TEN_HABA = 1.45;
    /** 紺紙金泥: カット・一つ目・字が書かれる長さ・来るまでの間（だんだん詰まる）・数 */
    public static final int KON_CUT = 104, KON_HAJIME = 116, KON_KAKU = 9;
    public static final int[] KON_MACHI = {34, 31, 28, 28, 25, 25, 22, 22, 20, 20};
    public static final double KON_HIRO = 15, KON_TAKASA = 1.55, KON_HIKUSA = 0.38;
    /** 紺紙金泥の命じる字 */
    public static final int HIDARI = 0, MIGI = 1, UE = 2, SHITA = 3, FU = 4;
    public static final String KON_JI = "左右上下";

    private static final char[][] TENCHI_JI = {{'十', '二'}, {'川', '山', '三'}, {'口', '大'}, {'田'}};

    private record Tama(Vec3 from, Vec3 to, int due) {}

    private record Kaku(Unpitsu.Kaku kaku, Vec3 o, Vec3 up, int due) {}

    private final KenShibai s;
    private final Yasha self;
    private final RandomSource random;
    private Vec3 from = Vec3.ZERO, center = Vec3.ZERO, line = Vec3.ZERO;
    private boolean broke;
    private int over, seed;
    private final List<Tama> tama = new ArrayList<>();
    private final List<Tama> shimi = new ArrayList<>();
    /** 四字: 各度の四つの字と、効く時 */
    private final int[][] yoji = new int[4][4];
    private final int[] yojiDue = new int[4];
    private final List<Vec3> yama = new ArrayList<>();
    private final List<Kaku> kaku = new ArrayList<>();
    private final List<Integer> kin = new ArrayList<>();
    private final List<Integer> kinDue = new ArrayList<>();
    private List<Suminagashi.Shizuku> nagare = List.of();

    KenWaza(KenShibai s) {
        this.s = s;
        self = s.body();
        random = self.getRandom();
    }

    static boolean is(int move) {
        return move >= HANE && move <= KONDEI;
    }

    static boolean big(int move) {
        return move >= YOJI && move <= KONDEI;
    }

    private int phase() {
        return Mth.clamp(self.phase(), 1, 3) - 1;
    }

    // ------------------------------------------------------------ 始める

    boolean kaeshi(ServerPlayer foe, Migaru.How how) {
        double d = self.distanceTo(foe);
        begin(switch (how) {
            case MIKIRI, HAJIKI -> d < 5 ? HANE : SHUIRE;
            case HAIGO -> RUSU;
            default -> d < 10 ? SHUIRE : HASHIRI;
        }, foe);
        return true;
    }

    /** 眠らせた相手を、大筆の一振りで起こす */
    void okosu(ServerPlayer foe) {
        begin(RUSU, foe);
    }

    void begin(int move, ServerPlayer foe) {
        self.getNavigation().stop();
        broke = false;
        over = 0;
        tama.clear();
        yama.clear();
        kaku.clear();
        kin.clear();
        kinDue.clear();
        from = self.position();
        center = foe.position();
        if (big(move)) {
            s.ji.clear();
            // 場の端で始めても、技は場の中に収める
            Vec3 c = center.subtract(self.home()).multiply(1, 0, 1);
            if (c.horizontalDistance() > 11) center = s.floor(self.home().add(c.normalize().scale(11)));
        }
        s.act(move);
        s.face(foe.position(), 360);
        line = s.way(foe);
        switch (move) {
            case HANE -> {
                s.clip("ken_sumihane");
                s.warn(self, foe, HANE_ATARI, 0);
            }
            case RUSU -> s.clip("ken_rusu");
            case SHUIRE -> {
                s.clip("ken_shuire");
                s.fx("yasha/ken/shuire").pos(center).target(foe).params(SHU_TOME, SHU_TOJI, (float) SHU_HIRO).send();
            }
            case HASHIRI -> s.clip("ken_hashiri");
            case TSUBUTE -> s.clip("ken_tsubute");
            case YOJI -> {
                s.clip("ken_yoji");
                s.waza("yoji", JutsuRank.A, YOJI_CUT);
                retreat(foe, 9);
                kubaru();
            }
            case SANSUI -> {
                s.clip("ken_sansui");
                s.waza("sansui", JutsuRank.A, SAN_CUT);
                retreat(foe, 12);
                sueru(foe);
            }
            case NAGASHI -> {
                s.clip("ken_nagashi");
                s.waza("suminagashi", JutsuRank.A, NAGA_CUT);
                seed = random.nextInt(4096);
                nagare = Suminagashi.nagare(seed);
                center = s.floor(self.home());
                s.fx("yasha/ken/nagashi").pos(center).params(seed).send();
            }
            case TENCHI -> {
                s.clip("ken_ten_e");
                s.waza("tenchi", JutsuRank.S, TEN_CUT);
                retreat(foe, 13);
                tenchi(foe);
            }
            case KONDEI -> {
                s.clip("ken_kondei");
                s.waza("kondei", JutsuRank.S, KON_CUT);
                retreat(foe, 12);
                kondei();
            }
            default -> { }
        }
    }

    /** 大技の前に、相手から r だけ離れた所へ（カットの間に立ち位置を替える） */
    private void retreat(ServerPlayer foe, double r) {
        Vec3 w = s.way(center, self.position());
        for (float a : new float[] {0, 0.6F, -0.6F, 1.3F, -1.3F, 2.2F, -2.2F}) {
            Vec3 p = s.stand(center.add(w.yRot(a).scale(r)));
            if (p == null || p.subtract(self.home()).horizontalDistance() > 17) continue;
            self.teleportTo(p.x, p.y, p.z);
            break;
        }
        s.face(center, 360);
        line = s.way(self.position(), center);
    }

    void cancel() {
        tama.clear();
        shimi.clear();
        kaku.clear();
        self.setNoGravity(false);
    }

    // ------------------------------------------------------------ 毎tick

    void tick(ServerPlayer foe) {
        int t = s.time();
        switch (self.move()) {
            case HANE -> hane(foe, t);
            case RUSU -> rusu(foe, t);
            case SHUIRE -> shuire(foe, t);
            case HASHIRI -> hashiri(foe, t);
            case TSUBUTE -> tsubute(foe, t);
            case YOJI -> yoji(foe, t);
            case SANSUI -> sansui(foe, t);
            case NAGASHI -> nagashi(foe, t);
            case TENCHI -> tenchi(foe, t);
            case KONDEI -> kondei(foe, t);
            default -> { }
        }
    }

    /** 打ち込んでよい時。技を出し切った後には、必ずある */
    boolean open() {
        int t = s.time();
        return switch (self.move()) {
            case HANE -> t > HANE_ATARI + 4;
            case RUSU -> t > RUSU_DERU + RUSU_UCHI + 4;
            case SHUIRE -> t > SHU_TOJI + 3;
            case HASHIRI -> t > HASHI_DERU + 12;
            case TSUBUTE -> t > TSUBU[2] + 6;
            case YOJI -> t > yojiDue[yojis() - 1] + 4;
            case SANSUI -> t > SAN_FURU + 16;
            case NAGASHI -> t > Suminagashi.UTSUSU[2] + 6;
            case TENCHI -> over > 0 && t > over + 14;
            case KONDEI -> t > last() + 6;
            default -> false;
        };
    }

    float hurt(float amount) {
        if (self.move() == RUSU && s.time() >= RUSU_KIE && s.time() < RUSU_DERU) return 0;
        return big(self.move()) && !open() ? amount * 0.4F : amount;
    }

    // ------------------------------------------------------------ 返し

    /** 筆先の墨をはね上げる。浴びると、墨染みで息が重くなる */
    private void hane(ServerPlayer foe, int t) {
        if (t < 6) s.face(foe.position(), 18);
        if (t == HANE_ATARI) {
            s.fx("yasha/ken/hane").dir(Vec3.directionFromRotation(0, self.getYRot())).send();
            Vec3 look = Vec3.directionFromRotation(0, self.getYRot());
            for (ServerPlayer p : s.foes()) {
                Vec3 d = p.position().subtract(self.position());
                if (d.horizontalDistance() > 5.4 || Math.abs(d.y) > 3 || look.dot(d.multiply(1, 0, 1).normalize()) < 0.45) continue;
                s.hit(0.8).style(Hit.Style.LIGHT).knockback(0.5).effect(NkEffects.SUMIZOMI, 120).then((w, r) -> broke |= r.guard() == Guard.Result.PARRIED).apply(p);
            }
        }
        if (t >= 32) s.back(24);
    }

    /** 「留守」と書き残して消え、背から来る */
    private void rusu(ServerPlayer foe, int t) {
        if (t < RUSU_KIE) s.face(foe.position(), 12);
        if (t == RUSU_KIE) {
            s.fx("yasha/ken/rusu").pos(self.position()).dir(s.way(foe)).send();
        }
        if (t == RUSU_DERU) {
            Vec3 b = Vec3.directionFromRotation(0, foe.getYRot()).scale(-1);
            for (float a : new float[] {0, 0.6F, -0.6F, 1.3F, -1.3F, 2.4F, -2.4F, 3.1F}) {
                Vec3 p = s.stand(foe.position().add(b.yRot(a).scale(3.4)));
                if (p == null) continue;
                self.teleportTo(p.x, p.y, p.z);
                break;
            }
            s.face(foe.position(), 360);
            s.clip("ken_tate");
            s.warn(self, foe, RUSU_UCHI, 1);
            s.fx("yasha/ken/deru").pos(self.position()).send();
        }
        if (t > RUSU_DERU && t < RUSU_DERU + 8) s.face(foe.position(), 10);
        if (t == RUSU_DERU + RUSU_UCHI) broke = s.cut(self, 1.4, 5.2, 0.35, 0.1, Hit.Style.HEAVY);
        if (t >= RUSU_DERU + 40) s.back(26);
    }

    /** 足元に朱の輪が描かれ、つながった時に中を断つ */
    private void shuire(ServerPlayer foe, int t) {
        if (t < SHU_TOME) center = foe.position();
        s.face(center, 12);
        if (t == SHU_TOJI) {
            s.fx("yasha/ken/shu_toji").pos(s.floor(center)).params((float) SHU_HIRO).send();
            for (ServerPlayer p : s.foes()) {
                Vec3 d = p.position().subtract(center);
                if (d.horizontalDistance() > SHU_HIRO || Math.abs(d.y) > 3) continue;
                s.hit(1.2).from(Enmoku.mae(p)).style(Hit.Style.SLASH).knockback(0.1).launch(0.3).then((w, r) -> broke |= r.guard() == Guard.Result.PARRIED).apply(p);
            }
        }
        if (t >= 50) s.back(24);
    }

    // ------------------------------------------------------------ 遠間

    /** 走り書きの筋。起点から along 進んだ所の、横のずれ。見せる側も同じ式を使う */
    public static double uneri(double along) {
        return HASHI_UNERI * Math.min(1, along / 5) * Math.sin(along * Math.PI * 2 / HASHI_NAMI);
    }

    /** 地を這う一本の草書。うねりながら追ってくるので、跳び越えるか、谷へ入る */
    private void hashiri(ServerPlayer foe, int t) {
        if (t < HASHI_DERU - 3) {
            s.face(foe.position(), 18);
            line = s.way(foe);
        }
        if (t == HASHI_DERU) {
            from = self.position().add(line.scale(1.6));
            s.fx("yasha/ken/hashiri").pos(from).dir(line).params(phase()).send();
        }
        int n = phase() >= 2 ? 3 : phase() == 1 ? 2 : 1;
        double run = (t - HASHI_DERU) * HASHI_HAYASA;
        if (run > 0 && run < HASHI_SAKI) for (int i = 0; i < n; i++) {
            Vec3 d = suji(line, i, n), r = new Vec3(-d.z, 0, d.x);
            for (ServerPlayer p : s.foes()) {
                Vec3 q = p.position().subtract(from);
                double along = q.dot(d);
                if (Math.abs(along - run) > 1.0 || Math.abs(q.dot(r) - uneri(run)) > 0.95 || s.uki(p) > 0.5 || Math.abs(q.y) > 3) continue;
                s.hit(1.1).from(p.position().subtract(d.scale(2))).dir(d).style(Hit.Style.SLASH).knockback(0.3).launch(0.42).every("ken_hashiri", 24).apply(p);
            }
        }
        if (t >= 46) s.back(24);
    }

    /** 走り書きの、i 本目の向き */
    public static Vec3 suji(Vec3 line, int i, int n) {
        return line.yRot((i - (n - 1) / 2F) * 0.42F);
    }

    /** 三つの点。落ちた所は、しばらく墨だまりになる。弾けば、本人の顔へ */
    private void tsubute(ServerPlayer foe, int t) {
        s.face(foe.position(), 16);
        for (int h : TSUBU) if (t == h) {
            Vec3 lead = foe.getDeltaMovement().multiply(1, 0, 1).scale(TSUBU_TOBU * 0.6), to = s.floor(foe.position().add(lead.length() > 4 ? lead.normalize().scale(4) : lead));
            Vec3 a = self.getEyePosition().add(Vec3.directionFromRotation(0, self.getYRot()).scale(1.2));
            tama.add(new Tama(a, to, t + TSUBU_TOBU));
            s.fx("yasha/ken/tsubute").pos(a).target(to).params(TSUBU_TOBU, (float) TSUBU_HIRO, TSUBU_NOKORU).send();
        }
        for (Tama x : List.copyOf(tama)) if (x.due == t) {
            tama.remove(x);
            shimi.add(x);
            for (ServerPlayer p : s.foes()) {
                Vec3 d = p.position().subtract(x.to);
                if (d.horizontalDistance() > TSUBU_HIRO || Math.abs(d.y) > 2.4) continue;
                s.hit(0.8).from(p.position().subtract(s.way(x.from, x.to).scale(2))).style(Hit.Style.LIGHT).knockback(0.3).effect(NkEffects.SUMIZOMI, 100).then((w, r) -> {
                    if (r.guard() != Guard.Result.PARRIED) return;
                    s.fx("yasha/ken/kaesareta").pos(p.getEyePosition()).target(self).send();
                    Midare.add(self, 14, p);
                }).apply(p);
            }
        }
        if (t >= 52) {
            shimi.clear();
            s.back(20);
        }
    }

    // ------------------------------------------------------------ 四字

    /** 段ごとの度数 */
    private int yojis() {
        return phase() == 0 ? 3 : 4;
    }

    /** 四つの枡に、四つの字。ひとつだけが無。無のある枡は、続けて同じにならない */
    private void kubaru() {
        List<Integer> warui = new ArrayList<>(List.of(Moji.MOERU.ordinal(), Moji.OMOI.ordinal(), Moji.SAKASA.ordinal()));
        int was = -1, t = YOJI_HAJIME;
        for (int k = 0; k < yojis(); k++) {
            Collections.shuffle(warui, new java.util.Random(random.nextLong()));
            int nashi = random.nextInt(4);
            if (nashi == was) nashi = (nashi + 1 + random.nextInt(3)) % 4;
            was = nashi;
            for (int i = 0, j = 0; i < 4; i++) yoji[k][i] = i == nashi ? Moji.NASHI.ordinal() : warui.get(j++);
            yojiDue[k] = t + YOJI_KAKU[k] + YOJI_MATSU[k];
            t = yojiDue[k] + YOJI_AKERU;
        }
    }

    /** 枡 i は、中心から見て line の向きを基に、左奥・右奥・右前・左前 */
    public static int masu(Vec3 center, Vec3 line, Vec3 p) {
        Vec3 d = p.subtract(center);
        double f = d.x * line.x + d.z * line.z, r = d.x * -line.z + d.z * line.x;
        return f < 0 ? r > 0 ? 0 : 1 : r > 0 ? 3 : 2;
    }

    public static Vec3 masuCenter(Vec3 center, Vec3 line, int i, double r) {
        double f = i < 2 ? -1 : 1, q = i == 0 || i == 3 ? 1 : -1;
        return center.add(line.scale(f * r)).add(-line.z * q * r, 0, line.x * q * r);
    }

    /** 地に十字を引き、四つの枡に一字ずつ書く。無の枡だけに、何も起こらない */
    private void yoji(ServerPlayer foe, int t) {
        s.face(center, 8);
        if (t == 1) s.fx("yasha/ken/masu").pos(center).dir(line).params(yojiDue[yojis() - 1] + 6).send();
        for (int k = 0; k < yojis(); k++) {
            int kaki = yojiDue[k] - YOJI_KAKU[k] - YOJI_MATSU[k];
            if (t == kaki) {
                if (k > 0) s.clip(k % 2 == 1 ? "ken_sora" : "ken_kaku", 1.4F);
                int[] y = yoji[k];
                s.fx("yasha/ken/yoji").pos(center).dir(line).params(y[0], y[1], y[2], y[3], YOJI_KAKU[k], YOJI_MATSU[k], k).send();
            }
            if (t != yojiDue[k]) continue;
            for (ServerPlayer p : s.foes()) {
                Vec3 d = p.position().subtract(center);
                if (d.horizontalDistance() > YOJI_HIRO * 1.5 || Math.abs(d.y) > 6) continue;
                Moji m = Moji.at(yoji[k][masu(center, line, p.position())]);
                switch (m) {
                    case MOERU -> s.hit(1.2).from(Enmoku.mae(p)).style(Hit.Style.HEAVY).knockback(0.2).launch(0.3).fire(40).apply(p);
                    case OMOI -> s.hit(1.3).from(Enmoku.mae(p)).style(Hit.Style.HEAVY).knockback(0).push(new Vec3(0, -0.8, 0)).apply(p);
                    case SAKASA -> s.hit(1.1).from(Enmoku.mae(p)).style(Hit.Style.HEAVY).knockback(0).launch(1.05).apply(p);
                    default -> { }
                }
            }
        }
        int end = yojiDue[yojis() - 1];
        if (t == end + 6) s.clip("ken_kuzure");
        if (t >= end + 66) s.after(s.between(130, 180));
    }

    // ------------------------------------------------------------ 山水

    /** 山の据え所。相手を囲む三方で、硯海の方には置かない */
    private void sueru(ServerPlayer foe) {
        float a = s.chance(0.5) ? 1 : -1;
        yama.add(s.floor(center.add(line.yRot(1.25F * a).scale(4.6))));
        yama.add(s.floor(center.add(line.yRot(-1.15F * a).scale(5.4))));
        yama.add(s.floor(center.add(line.scale(-0.2)).add(line.yRot(0.25F * a).scale(-4.4))));
    }

    /** 三つの山を描き、横一文字に払う。山の陰にいた者だけが、残る */
    private void sansui(ServerPlayer foe, int t) {
        s.face(center, 10);
        for (int i = 0; i < 3; i++) {
            Vec3 at = yama.get(i);
            if (t == SAN_YAMA[i] - SAN_KAGE) s.fx("yasha/ken/yama").pos(at).dir(line).params(SAN_KAGE, SAN_FURU - t, i, (float) SAN_HAYASA).send();
            if (t != SAN_YAMA[i]) continue;
            for (ServerPlayer p : s.foes()) {
                Vec3 d = p.position().subtract(at);
                if (d.horizontalDistance() > SAN_FUTOSA + 0.7 || Math.abs(d.y) > 3) continue;
                Vec3 w = d.horizontalDistance() < 0.1 ? line : d.multiply(1, 0, 1).normalize();
                s.hit(0.9).from(at).dir(w).style(Hit.Style.HEAVY).knockback(1.1).launch(0.5).apply(p);
            }
        }
        if (t == SAN_FURU - 40) s.clip("ken_sansui_harai");
        if (t == SAN_FURU - 14) {
            s.say("harau", 200);
            s.fx("yasha/ken/harai_mae").pos(self.position()).dir(line).params(14).send();
        }
        if (t == SAN_FURU) {
            from = self.position();
            s.fx("yasha/ken/ichimonji").pos(from).dir(line).params((float) SAN_HAYASA, (float) SAN_SAKI).send();
        }
        double run = (t - SAN_FURU) * SAN_HAYASA;
        if (run >= 0 && run < SAN_SAKI) for (ServerPlayer p : s.foes()) {
            Vec3 d = p.position().subtract(from);
            double r = d.horizontalDistance();
            if (r > run + 0.6 || r < run - 1.4 || Math.abs(d.y) > 7 || s.front(d) < 0.1 || kage(p.position())) continue;
            s.hit(1.9).dir(d.multiply(1, 0, 1).normalize()).style(Hit.Style.SLASH).knockback(1.4).launch(0.3).every("ken_sansui", 40).apply(p);
        }
        if (t == SAN_FURU + 18) s.clip("ken_kuzure");
        if (t >= SAN_FURU + 78) s.after(s.between(130, 180));
    }

    /** 硯海から見て、山の陰にいるか */
    private boolean kage(Vec3 p) {
        Vec3 d = p.subtract(from).multiply(1, 0, 1);
        double r = d.length();
        if (r < 0.1) return false;
        d = d.scale(1 / r);
        for (Vec3 y : yama) {
            Vec3 q = y.subtract(from).multiply(1, 0, 1);
            double along = q.dot(d), side = Math.abs(q.x * d.z - q.z * d.x);
            if (along > 0 && along < r + 0.4 && side < SAN_FUTOSA + 0.35) return true;
        }
        return false;
    }

    // ------------------------------------------------------------ 墨流し

    /** 地が水盤になり、墨と白が押し合って流れる。紙が伏せられる時、墨の上にいた者は写し取られる */
    private void nagashi(ServerPlayer foe, int t) {
        s.face(foe.position(), 6);
        if (t == Suminagashi.MAZE - 16) s.clip("ken_shuire");
        for (int i = 0; i < 3; i++) if (t == Suminagashi.UTSUSU[i]) for (ServerPlayer p : s.foes()) {
            Vec3 d = p.position().subtract(center);
            if (d.horizontalDistance() > 26 || Math.abs(d.y) > 5) continue;
            if (!Suminagashi.kuro(nagare, d.x, d.z, t)) continue;
            s.hit(i == 2 ? 1.5 : 1.2).from(Enmoku.mae(p)).style(Hit.Style.HEAVY).knockback(0).push(new Vec3(0, -0.4, 0)).effect(NkEffects.SUMIZOMI, 160).apply(p);
        }
        if (t == Suminagashi.UTSUSU[2] + 6) s.clip("ken_kuzure");
        if (t >= NAGA_OWARI + 46) s.after(s.between(130, 180));
    }

    // ------------------------------------------------------------ 天地書き

    /** 書く字を決め、画ごとの落ちる時刻を並べる。字の枡は、その時の相手の足元 */
    private void tenchi(ServerPlayer foe) {
        int t = TEN_HAJIME;
        for (int i = 0; i < TENCHI_JI.length; i++) {
            char[] c = TENCHI_JI[i];
            kin.add((int) c[random.nextInt(c.length)]);
            kinDue.add(t);
            t += TEN_MISERU + TEN_KAKU * Unpitsu.of((char) (int) kin.get(i)).size() + TEN_AIDA;
        }
        over = 0;
        seed = t;
    }

    /** 投げ上げた大筆が天ほどに育ち、升の中に字を書く。先に見せられる字の、次の画を読んで空いた所へ */
    private void tenchi(ServerPlayer foe, int t) {
        s.face(center, 8);
        for (int i = 0; i < kin.size(); i++) if (t == kinDue.get(i)) {
            char c = (char) (int) kin.get(i);
            Vec3 o = foe.position().subtract(self.home()).multiply(1, 0, 1);
            o = s.floor(self.home().add(o.horizontalDistance() > 9 ? o.normalize().scale(9) : o));
            Vec3 up = s.way(o, self.position());
            s.fx("yasha/ken/tenchi").pos(o).dir(up).params(c, TEN_MISERU, i, i == kin.size() - 1 ? 1 : 0).send();
            int d = t + TEN_MISERU;
            for (Unpitsu.Kaku k : Unpitsu.of(c)) {
                kaku.add(new Kaku(k, o, up, d));
                d += TEN_KAKU;
            }
        }
        for (Kaku k : kaku) {
            int u = t - k.due;
            if (u <= 0 || u > TEN_HIKU) continue;
            float[] a = k.kaku.at((u - 1) / (float) TEN_HIKU), b = k.kaku.at(u / (float) TEN_HIKU);
            Vec3 p = Unpitsu.on(k.o, k.up, TEN_ICHIJI, a[0], a[1]), q = Unpitsu.on(k.o, k.up, TEN_ICHIJI, b[0], b[1]);
            for (ServerPlayer w : s.foes()) {
                if (Math.abs(w.getY() - k.o.y) > 5 || seg(w.position(), p, q) > TEN_HABA) continue;
                Vec3 yoko = s.way(p, q).yRot(random.nextBoolean() ? 1.57F : -1.57F);
                s.hit(1.4).from(Enmoku.mae(w)).dir(yoko).style(Hit.Style.HEAVY).knockback(0.6).launch(0.4).every("ken_tenchi", TEN_KAKU - 2).apply(w);
            }
        }
        if (over == 0 && t == seed) {
            over = t;
            s.clip("ken_uketoru");
            s.fx("yasha/ken/tenchi_owari").pos(center).send();
        }
        if (over > 0 && t == over + 14) {
            s.clip("ken_kuzure");
            s.ato("tenchi", JutsuRank.S, 0);
        }
        if (over > 0 && t >= over + 78) s.after(s.between(140, 190));
    }

    private static double seg(Vec3 p, Vec3 a, Vec3 b) {
        double dx = b.x - a.x, dz = b.z - a.z, l = dx * dx + dz * dz, u = l < 1.0E-6 ? 0 : Mth.clamp(((p.x - a.x) * dx + (p.z - a.z) * dz) / l, 0, 1);
        return Math.hypot(p.x - a.x - dx * u, p.z - a.z - dz * u);
    }

    // ------------------------------------------------------------ 紺紙金泥

    private int last() {
        return kinDue.isEmpty() ? KON_HAJIME : kinDue.get(kinDue.size() - 1);
    }

    /** 命じる字の並び。はじめの四つは素の左右上下、後の方に「不」が付く */
    private void kondei() {
        List<Integer> l = new ArrayList<>(List.of(HIDARI, MIGI, UE, SHITA));
        Collections.shuffle(l, new java.util.Random(random.nextLong()));
        int t = KON_HAJIME, was = l.get(3);
        for (int i = 0; i < KON_MACHI.length; i++) {
            int k = i < 4 ? l.get(i) : random.nextInt(4);
            if (i >= 4 && k == (was & 3)) k = (k + 1 + random.nextInt(3)) % 4;
            was = k;
            if (i >= 5 && (i == 5 || random.nextFloat() < 0.5F)) k |= FU;
            kin.add(k);
            t += KON_MACHI[i];
            kinDue.add(t);
        }
    }

    /** 不が付けば、裏を返す */
    public static int ura(int k) {
        return (k & FU) == 0 ? k : k & 3 ^ 1;
    }

    /** 金の字の指す所へ、刃が来る。左と書かれれば左が、上と書かれれば頭の高さが断たれる。不と付けば、その裏 */
    private void kondei(ServerPlayer foe, int t) {
        s.face(center, 6);
        for (int i = 0; i < kin.size(); i++) {
            int due = kinDue.get(i), k = kin.get(i), at = ura(k);
            if (t == due - KON_MACHI[i]) s.fx("yasha/ken/kondei").pos(center).dir(line).params(k, KON_KAKU, KON_MACHI[i], i).send();
            if (t != due) continue;
            for (ServerPlayer p : s.foes()) {
                Vec3 d = p.position().subtract(center);
                if (d.horizontalDistance() > KON_HIRO * 1.5 || Math.abs(d.y) > 7) continue;
                // 左右は、硯海の方を向いた者から見て
                double r = d.x * line.z - d.z * line.x;
                boolean hit = switch (at) {
                    case HIDARI -> r < -0.15;
                    case MIGI -> r > 0.15;
                    case UE -> s.uki(p) + p.getBbHeight() > KON_TAKASA;
                    default -> s.uki(p) < KON_HIKUSA;
                };
                if (hit) s.hit(1.3).from(Enmoku.mae(p)).style(at == SHITA ? Hit.Style.LIGHT : Hit.Style.SLASH).knockback(0.2).launch(at == SHITA ? 0.35 : 0.1).apply(p);
            }
        }
        int end = last();
        if (t == end + 8) {
            s.fx("yasha/ken/kondei_owari").pos(center).dir(line).send();
            s.clip("ken_kuzure");
        }
        if (t >= end + 72) s.after(s.between(140, 190));
    }
}
