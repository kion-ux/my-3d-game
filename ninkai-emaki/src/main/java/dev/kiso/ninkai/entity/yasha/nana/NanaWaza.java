package dev.kiso.ninkai.entity.yasha.nana;

import dev.kiso.ninkai.combat.Guard;
import dev.kiso.ninkai.combat.Hit;
import dev.kiso.ninkai.combat.NkDamage;
import dev.kiso.ninkai.combat.clash.Beat;
import dev.kiso.ninkai.combat.clash.Midare;
import dev.kiso.ninkai.combat.effect.NkEffects;
import dev.kiso.ninkai.entity.yasha.Yasha;
import dev.kiso.ninkai.jutsu.Jutsu;
import dev.kiso.ninkai.jutsu.JutsuRank;
import dev.kiso.ninkai.jutsu.School;
import dev.kiso.ninkai.keshin.Furi;
import dev.kiso.ninkai.keshin.KeshinLogic;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import javax.annotation.Nullable;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

/**
 * 名無の返し・遠間の手・映し返し・A級・S級の技。時刻の定数は見せる側（{@code client.yasha.nana}）と分け合う。
 */
public final class NanaWaza {
    /** 返し: 水の身替わり・三つ苦無 / 遠間: 水切り */
    public static final int KAWARI = 10, KUNAI = 11, MIZUKIRI = 12;
    /** 映し返し。{@link Narai} の順に七つ */
    public static final int UTSUSHI = 13;
    /** A級: 鏡走り 水面渡り 印返し 七つ影 昇り星 影写し / S級 星消し / A級 天回り 夜の袖 / S級 星汲み 北斗七つ断ち */
    public static final int KAGAMI = 20, MINAMO = 21, IN = 22, NANATSU = 23, NOBORI = 24, KAGE = 25, HOSHIKESHI = 26, AMAMAWARI = 27, YORU = 28, HOSHIKUMI = 29, NANATACHI = 30;

    /** 身替わり: 溶ける・背に出る・打つ */
    public static final int KAWA_KIE = 4, KAWA_DERU = 13, KAWA_UTSU = 23;
    /** 苦無: 三度の放ち・飛ぶ速さ */
    public static final int[] KUNA = {11, 17, 23};
    public static final double KUNA_HAYASA = 1.7, KUNA_SAKI = 20;
    /** 水切り: 二度・速さ・跳ねる幅 */
    public static final int[] KIRI = {17, 31};
    public static final double KIRI_HAYASA = 0.95, KIRI_SAKI = 21, KIRI_HANE = 4.2;
    /** 映し返し: 星が瞬くまで・それぞれの当たり */
    public static final int U_MAE = 12, U_TOBU_AMI = 24, U_TOBU_OWARI = 36, U_SHUN = 28, U_SUBE = 26, U_JUTSU_OWARI = 58, U_OSU_OWARI = 56;
    public static final int[] U_HAJI_TAME = {10, 18, 28}, U_UKE = {24, 35, 52};
    public static final double U_FUTOKORO = 2.7, U_SHUN_HIRO = 7.5, U_SUBE_HAYASA = 0.72, U_SUBE_SAKI = 13;
    /** 鏡走り: カット・体の来る時・映った姿が先に走る長さ */
    public static final int KAGA_CUT = 46, KAGA_MAE = 17;
    public static final int[] KAGA = {66, 94, 118, 138, 156};
    /** 水面渡り: カット・一度の長さ・沈む・輪が止まる・昇る・降りる */
    public static final int MINA_CUT = 42, MINA_NAGA = 84, MINA_SHIZUMU = 8, MINA_TOMARU = 38, MINA_DERU = 51, MINA_ORIRU = 65;
    public static final double MINA_HIRO = 1.75;
    /** 印返し: カット・三つの印・放つ */
    public static final int IN_CUT = 38, IN_HANATSU = 82;
    public static final int[] INS = {48, 59, 70};
    /** 七つ影: カット・一人目・一人ずつの間・当たりまで */
    public static final int NANA_CUT = 48, NANA_HAJIME = 70, NANA_AIDA = 23, NANA_MAE = 13;
    public static final double NANA_WA = 6.6;
    /** 昇り星: カット・一度の長さ・星が昇る・星の間・潮が満ちる */
    public static final int NOBO_CUT = 42, NOBO_NAGA = 70, NOBO_DERU = 24, NOBO_AIDA = 3, NOBO_SHIO = 52;
    public static final double NOBO_HIRO = 0.98, NOBO_SAKI = 14;
    /** 影写し: カット・終わり */
    public static final int KAGE_CUT = 36, KAGE_OWARI = 128;
    /** 影の一手の、当たり。篠突の一閃 / 大鐘坊の三つの輪 / 繰音の二度の糸 / 硯海の二つの字 / 玉緒の五つの玉 / 鉄心の二度の打ち */
    public static final int K_SHINO = 84, K_DAI_HIROGARU = 1, K_TAMA_TOBU = 24, K_KEN_KAKU = 32;
    public static final int[] K_DAI = {66, 84, 100}, K_KURI = {80, 106}, K_KEN = {52, 74}, K_TAMA = {48, 56, 64, 72, 80}, K_TETSU = {74, 102};
    public static final double K_DAI_HAYASA = 0.85, K_KURI_HABA = 2.5, K_KEN_HIRO = 3.2, K_TAMA_HIRO = 2.7, K_TETSU_FUTOKORO = 3.3, K_TETSU_SAKI = 13;
    /** 星消し: カット・一打目・間・闇の中の足音（打つまで） */
    public static final int KESHI_CUT = 98, KESHI_HAJIME = 134, KESHI_AIDA = 48;
    public static final int[] KESHI_ASHI = {30, 22, 15, 9, 4};
    /** 天回り: カット・回り始め・向きが返る・終わり・芯の袖・輻の数 */
    public static final int AMA_CUT = 46, AMA_HAJIME = 66, AMA_KAESU = 150, AMA_OWARI = 240, AMA_YA = 4;
    public static final int[] AMA_SODE = {100, 136, 172, 208};
    public static final double AMA_UCHI = 2.6, AMA_SOTO = 21, AMA_SODE_HIRO = 4.4;
    /** 夜の袖: 前触れの始まりと当たり（薙ぎ・返し・落とし） */
    public static final int[] YORU_MAE = {8, 44, 84}, YORU_ATARI = {30, 64, 110};
    public static final double YORU_SAKI = 9.5, YORU_OCHI = 4.8;
    /** 星汲み: カット・注ぎ始め・注ぎ終わり・七つの大星 */
    public static final int KUMI_CUT = 128, KUMI_HAJIME = 146, KUMI_OWARI = 276, KUMI_HOSHI = 296, KUMI_AIDA = 9, KUMI_OCHI = 20;
    public static final double KUMI_HIRO = 2.3, KUMI_HAYASA = 0.205, KUMI_HOSHI_HIRO = 2.4;
    /** 北斗七つ断ち: カット・七太刀・前触れ */
    public static final int TACHI_CUT = 90, TACHI_MAE = 15;
    public static final int[] TACHI = {112, 141, 167, 191, 213, 235, 266};

    private final NanaShibai s;
    private final Yasha self;
    private final RandomSource random;
    private Vec3 from = Vec3.ZERO, center = Vec3.ZERO, line = new Vec3(0, 0, 1), to = Vec3.ZERO;
    private int seikai, over, kazu;
    private boolean broke, atta;
    /** 影写しで、前に出た夜叉。同じ影は続けて出ない */
    private int kage = -1, tame;
    private final List<Integer> narabi = new ArrayList<>();
    private final List<Vec3> ato = new ArrayList<>();
    /** その度に、もう打った者 */
    private final List<ServerPlayer> utta = new ArrayList<>();
    @Nullable private School in;
    @Nullable private Narai mae;
    private float kakudo;

    NanaWaza(NanaShibai s) {
        this.s = s;
        self = s.body();
        random = self.getRandom();
    }

    static boolean is(int move) {
        return move >= KAWARI && move <= NANATACHI;
    }

    static boolean big(int move) {
        return move >= KAGAMI && move <= NANATACHI;
    }

    private int dan() {
        return Mth.clamp(self.phase(), 1, 3) - 1;
    }

    private int mashi(int n) {
        return self.serious() ? n + 1 : n;
    }

    // ------------------------------------------------------------ 始める

    void begin(int move, ServerPlayer foe) {
        self.getNavigation().stop();
        seikai = over = kazu = 0;
        broke = atta = false;
        utta.clear();
        ato.clear();
        mae = null;
        from = self.position();
        center = foe.position();
        s.act(move, move == KAGE ? eraberu() : move == IN ? erabuIn() : 0);
        s.face(foe.position(), 360);
        line = s.way(foe);
        if (move >= UTSUSHI && move < UTSUSHI + Narai.KAZU) {
            utsushi(Narai.at(move - UTSUSHI), foe);
            return;
        }
        switch (move) {
            case KAWARI -> {
                s.clip("nana_kawari");
                s.fx("yasha/nana/tokeru").send();
                s.sound("yasha.nana.tokeru", 1, 1);
            }
            case KUNAI -> {
                s.clip("nana_kunai");
                if (self.distanceTo(foe) < 6) for (int i = 0; i < 6; i++) if (!s.drift(line.scale(-0.55))) break;
                from = self.position();
            }
            case MIZUKIRI -> s.clip("nana_mizukiri");
            case KAGAMI -> {
                s.clip("nana_kagami");
                s.waza("kagamibashiri", JutsuRank.A, KAGA_CUT);
                hanareru(foe, 7);
            }
            case MINAMO -> {
                s.clip("nana_minamo");
                s.waza("minamowatari", JutsuRank.A, MINA_CUT);
                hanareru(foe, 6);
            }
            case IN -> {
                s.clip("nana_in");
                s.waza("ingaeshi", JutsuRank.A, IN_CUT);
                hanareru(foe, 9);
            }
            case NANATSU -> {
                s.clip("nana_nanatsu");
                s.waza("nanatsukage", JutsuRank.A, NANA_CUT);
                narabi.clear();
                for (int i = 0; i < 7; i++) narabi.add(i);
                Collections.shuffle(narabi, new java.util.Random(random.nextLong()));
                kakudo = random.nextFloat() * Mth.TWO_PI;
                // 本物は、いちばん終わりに斬る影の所に立つ
                Vec3 p = kageNo(narabi.get(6));
                self.teleportTo(p.x, p.y, p.z);
                s.face(center, 360);
                int v = 0;
                for (int i = 6; i >= 0; i--) v = v * 7 + narabi.get(i);
                s.fx("yasha/nana/nanatsu").pos(center).params(kakudo, v).send();
            }
            case NOBORI -> {
                s.clip("nana_nobori");
                s.waza("noboriboshi", JutsuRank.A, NOBO_CUT);
                hanareru(foe, 9);
            }
            case KAGE -> {
                s.clip("nana_kage");
                s.waza("kageutsushi", JutsuRank.A, KAGE_CUT);
                hanareru(foe, kage == 5 ? 7 : kage == 0 ? 6.5 : 10);
            }
            case HOSHIKESHI -> {
                s.clip("nana_hoshikeshi");
                s.waza("hoshikeshi", JutsuRank.S, KESHI_CUT);
                hanareru(foe, 8);
            }
            case AMAMAWARI -> {
                s.clip("nana_amamawari");
                s.waza("amamawari", JutsuRank.A, AMA_CUT);
                Vec3 h = s.floor(self.home());
                self.teleportTo(h.x, h.y, h.z);
                s.face(center, 360);
                kakudo = (float) Mth.atan2(center.z - h.z, center.x - h.x) + Mth.PI / AMA_YA;
                s.fx("yasha/nana/ama").pos(h).params(kakudo).send();
            }
            case YORU -> {
                s.clip("nana_yoru");
                s.say("say.yoru", 400);
            }
            case HOSHIKUMI -> {
                s.clip("nana_hoshikumi");
                s.waza("hoshikumi", JutsuRank.S, KUMI_CUT);
                hanareru(foe, 11);
                KeshinLogic.mau(self, foe.position());
                s.fx("yasha/nana/kumi").target(foe).send();
            }
            case NANATACHI -> {
                s.clip("nana_nanatachi");
                s.waza("nanatsudachi", JutsuRank.S, TACHI_CUT);
                hanareru(foe, 8);
            }
            default -> { }
        }
    }

    private int eraberu() {
        int k;
        do k = random.nextInt(6);
        while (k == kage);
        return kage = k;
    }

    private int erabuIn() {
        in = s.tokui();
        return in == School.KATON ? 0 : in == School.SUITON ? 1 : in == School.FUTON ? 2 : in == School.RAITON ? 3 : 4;
    }

    /** カットの間に、相手から r だけ離れた所へ立つ */
    private void hanareru(ServerPlayer foe, double r) {
        Vec3 w = s.way(center, self.position());
        for (float a : new float[] {0, 0.6F, -0.6F, 1.3F, -1.3F, 2.2F, -2.2F}) {
            Vec3 p = s.stand(center.add(w.yRot(a).scale(r)));
            if (p == null) continue;
            self.teleportTo(p.x, p.y, p.z);
            break;
        }
        s.face(center, 360);
        from = self.position();
        line = s.way(from, center);
    }

    /** 水の上に収める */
    private Vec3 osameru(Vec3 p) {
        Vec3 d = p.subtract(self.home()).multiply(1, 0, 1);
        double l = d.length();
        return s.floor(l > Nana.BA ? self.home().add(d.scale(Nana.BA / l)) : p);
    }

    private Vec3 kageNo(int i) {
        double a = kakudo + i * Mth.TWO_PI / 7;
        return osameru(center.add(Math.cos(a) * NANA_WA, 0, Math.sin(a) * NANA_WA));
    }

    void cancel() {
        self.setNoGravity(false);
        self.setInvisible(false);
        utta.clear();
        if (big(self.move())) s.fx("yasha/nana/yameru").send();
    }

    // ------------------------------------------------------------ 毎tick

    void tick(ServerPlayer foe) {
        int t = s.time(), m = self.move();
        if (m >= UTSUSHI && m < UTSUSHI + Narai.KAZU) {
            utsusu(Narai.at(m - UTSUSHI), foe, t);
            return;
        }
        switch (m) {
            case KAWARI -> kawari(foe, t);
            case KUNAI -> kunai(foe, t);
            case MIZUKIRI -> mizukiri(foe, t);
            case KAGAMI -> kagami(foe, t);
            case MINAMO -> minamo(foe, t);
            case IN -> in(foe, t);
            case NANATSU -> nanatsu(foe, t);
            case NOBORI -> nobori(foe, t);
            case KAGE -> kage(foe, t);
            case HOSHIKESHI -> hoshikeshi(foe, t);
            case AMAMAWARI -> amamawari(foe, t);
            case YORU -> yoru(foe, t);
            case HOSHIKUMI -> hoshikumi(foe, t);
            case NANATACHI -> nanatachi(foe, t);
            default -> { }
        }
    }

    boolean open() {
        int t = s.time();
        return switch (self.move()) {
            case KAWARI -> t > KAWA_UTSU + 5;
            case KUNAI -> t > KUNA[2] + 6;
            case MIZUKIRI -> t > KIRI[1] + 5;
            default -> over > 0 && t > over;
        };
    }

    float hurt(DamageSource source, float amount) {
        int t = s.time(), m = self.move();
        boolean jutsu = source instanceof NkDamage.Source n && n.jutsu != null;
        if (m == UTSUSHI + Narai.OSU.ordinal() && t >= U_MAE && t < U_OSU_OWARI) {
            if (!atta && source.getEntity() instanceof ServerPlayer p) hajikeru(p);
            return 0;
        }
        if (m == UTSUSHI + Narai.JUTSU.ordinal() && t >= U_MAE && t < U_JUTSU_OWARI && over == 0) {
            if (jutsu) return 0;
            if (source.getEntity() instanceof ServerPlayer p && !atta) {
                atta = true;
                s.fx("yasha/nana/kagami_ware").send();
                s.shiranu(p, Narai.JUTSU);
            }
            return amount;
        }
        if (m == NANATSU && t > NANA_CUT && over == 0) {
            // 水に映るのは、本物だけ
            if (source.getEntity() instanceof ServerPlayer p) {
                s.fx("yasha/nana/kage_kiete").send();
                s.shiranu(p, null);
            }
            return amount * 1.5F;
        }
        return big(m) && !open() ? amount * 0.4F : amount;
    }

    /** 相手が術を放った。印の最中なら、印が打ち消し合う。水鏡の構えなら、返る */
    void cast(ServerPlayer by, Jutsu j) {
        int t = s.time(), m = self.move();
        if (m == IN && t > IN_CUT && t < IN_HANATSU && !atta) {
            atta = true;
            s.fx("yasha/nana/in_keshi").target(by).send();
            s.sound("yasha.nana.in_keshi", 1, 1);
            if (s.mitori.shiru(Narai.JUTSU)) return;
            s.shiranu(by, null);
        }
        if (m == UTSUSHI + Narai.JUTSU.ordinal() && t >= U_MAE && t < U_JUTSU_OWARI && !atta) {
            atta = true;
            s.fx("yasha/nana/kaesu_jutsu").target(by).params(12).send();
            s.sound("yasha.nana.kaesu", 1, 1);
            Vec3 a = self.position();
            dev.kiso.ninkai.combat.Later.run(s.level(), 12, () -> {
                if (self.isRemoved() || self.scene() != Yasha.Scene.FIGHT) return;
                s.hit(1.3).from(a).school(j.school()).style(Hit.Style.HEAVY).knockback(0.9).launch(0.3).apply(by);
            });
        }
    }

    // ------------------------------------------------------------ 共に使う手

    /** a から b までの線の上に居る者を打つ。@return 相手に当たるはずだったか */
    private boolean suji(ServerPlayer foe, Vec3 a, Vec3 b, double haba, double takasa, double power, Hit.Style style) {
        boolean hit = false;
        broke = false;
        for (ServerPlayer p : s.foes()) {
            if (Nana.hedatari(p.position(), a, b) > haba || s.uki(p) > takasa) continue;
            if (p == foe) hit = true;
            s.hit(power).from(p.position().subtract(b.subtract(a).multiply(1, 0, 1).normalize().scale(2))).dir(b.subtract(a).multiply(1, 0, 1).normalize()).style(style).knockback(0.3).launch(0.08)
                .then((w, r) -> broke |= r.guard() == Guard.Result.PARRIED).apply(p);
        }
        return hit;
    }

    /** 輪が r まで来た。跳んでいない者を打つ */
    private void wa(Vec3 c, double r, double haba, double uki, double power, double launch) {
        for (ServerPlayer p : s.foes()) {
            double d = p.position().subtract(c).horizontalDistance();
            if (utta.contains(p) || Math.abs(d - r) > haba) continue;
            utta.add(p);
            if (s.uki(p) > uki) {
                seikai++;
                s.kotae(p);
            } else s.hit(power).from(c).style(Hit.Style.HEAVY).unblockable().knockback(0.5).launch(launch).apply(p);
        }
    }

    /** 円の中の者を打つ */
    private int maru(Vec3 c, double r, double uki, double power, double launch) {
        int n = 0;
        for (ServerPlayer p : s.foes()) {
            if (p.position().subtract(c).horizontalDistance() > r || s.uki(p) > uki) continue;
            n++;
            s.hit(power).from(Enoku.mae(p)).style(Hit.Style.HEAVY).knockback(0.4).launch(launch).then((w, q) -> broke |= q.guard() == Guard.Result.PARRIED).apply(p);
        }
        return n;
    }

    /** {@code Enmoku.mae} の近道 */
    private static final class Enoku {
        static Vec3 mae(LivingEntity p) {
            return dev.kiso.ninkai.entity.yasha.Enmoku.mae(p);
        }
    }

    /** 技が終わった。正しい答えが足りていれば立ち尽くし、足りなければ短く息をつく */
    private boolean shime(ServerPlayer foe, int iru) {
        over = s.time();
        if (seikai < iru) return false;
        s.shiranu(foe, null);
        return true;
    }

    // ------------------------------------------------------------ 返し・遠間

    /** 水になって崩れ、背の水から立ち上がって斬る */
    private void kawari(ServerPlayer foe, int t) {
        if (t == KAWA_KIE) {
            Vec3 b = Vec3.directionFromRotation(0, foe.getYRot()).scale(-1);
            for (double a : new double[] {0, 0.7, -0.7, 1.5, -1.5}) {
                Vec3 p = s.stand(foe.position().add(b.yRot((float) a).scale(2.3)));
                if (p == null) continue;
                to = p;
                break;
            }
            if (to == Vec3.ZERO) to = self.position();
            s.fx("yasha/nana/deru").pos(to).params(KAWA_DERU - KAWA_KIE).send();
        }
        if (t == KAWA_DERU) {
            self.teleportTo(to.x, to.y, to.z);
            s.face(foe.position(), 360);
            s.clip("nana_deru");
            s.warn(self, foe, KAWA_UTSU - KAWA_DERU, 0);
        }
        if (t > KAWA_DERU && t < KAWA_UTSU - 2) s.face(foe.position(), 14);
        if (t == KAWA_UTSU) broke = s.cut(self, 1.0, 3.6, 0.2, 0.12, Hit.Style.SLASH);
        if (t >= 46) s.back(20);
    }

    /** 退きながら、三つ。水に映る苦無が先に届く */
    private void kunai(ServerPlayer foe, int t) {
        if (t < KUNA[2]) s.face(foe.position(), 16);
        for (int i = 0; i < 3; i++) {
            if (t == KUNA[i]) {
                Vec3 a = self.position().add(0, 1.3, 0), d = foe.position().add(0, 1.0, 0).add(s.hayasa().scale(i * 2)).subtract(a).normalize();
                ato.add(a);
                ato.add(d);
                s.fx("yasha/nana/kunai").pos(a).dir(d).params((float) KUNA_HAYASA, (float) KUNA_SAKI, i).send();
                s.sound("yasha.nana.kunai", 0.9F, 1 + 0.06F * i);
            }
            int u = t - KUNA[i];
            if (u <= 0 || u * KUNA_HAYASA > KUNA_SAKI || (kazu & 1 << i) != 0) continue;
            Vec3 a = ato.get(i * 2), d = ato.get(i * 2 + 1), p0 = a.add(d.scale((u - 1) * KUNA_HAYASA)), p1 = a.add(d.scale(u * KUNA_HAYASA));
            for (ServerPlayer p : s.foes()) {
                double h = p1.y - p.getY();
                if (Nana.hedatari(p.position(), p0, p1) > 0.6 || h < -0.1 || h > p.getBbHeight() + 0.2) continue;
                kazu |= 1 << i;
                s.hit(0.45).from(p0).dir(d).style(Hit.Style.SLASH).knockback(0.1).apply(p);
            }
        }
        if (t >= 52) s.back(20);
    }

    /** 三日月の刃が、水の上を跳ねて走る */
    private void mizukiri(ServerPlayer foe, int t) {
        for (int i = 0; i < KIRI.length; i++) {
            if (t == KIRI[i] - 8) s.warn(self, foe, 8, 0);
            if (t > KIRI[i] - 10 && t < KIRI[i]) s.face(foe.position(), 16);
            if (t == KIRI[i]) {
                Vec3 d = s.way(self.position(), foe.position().add(s.hayasa().scale(5)));
                ato.add(self.position().add(d));
                ato.add(d);
                s.fx("yasha/nana/mizukiri").pos(self.position().add(d)).dir(d).params((float) KIRI_HAYASA, (float) KIRI_SAKI, (float) KIRI_HANE, i).send();
                s.sound("yasha.nana.mizukiri", 1, 1 + 0.1F * i);
            }
            double r = (t - KIRI[i]) * KIRI_HAYASA;
            if (t <= KIRI[i] || r > KIRI_SAKI || (kazu & 1 << i) != 0) continue;
            Vec3 a = ato.get(i * 2), d = ato.get(i * 2 + 1), p1 = a.add(d.scale(r));
            for (ServerPlayer p : s.foes()) {
                if (Nana.hedatari(p.position(), p1.subtract(d.scale(KIRI_HAYASA)), p1) > 1.35) continue;
                if (s.uki(p) > 1.5) {
                    s.kotae(p);
                    continue;
                }
                kazu |= 1 << i;
                s.hit(0.8).from(p1.subtract(d)).dir(d).style(Hit.Style.SLASH).knockback(0.5).launch(0.15).apply(p);
            }
        }
        if (t >= 56) s.back(24);
    }

    // ------------------------------------------------------------ 映し返し

    private void utsushi(Narai n, ServerPlayer foe) {
        s.fx("yasha/nana/utsushi").target(foe).params(n.ordinal(), U_MAE).send();
        s.sound("yasha.nana.utsushi", 1, 0.9F + 0.04F * n.ordinal());
        s.clip("nana_u_" + n.id);
        if (n == Narai.HAJIKU) tame = U_MAE + 10 + U_HAJI_TAME[random.nextInt(3)];
    }

    /** 当たりの時が過ぎた。見取った応えでなければ「知らない」 */
    private void hakaru(ServerPlayer foe, Narai n, boolean kuratta) {
        if (atta) return;
        atta = true;
        if (kuratta) return;
        Narai k = s.kotae(foe);
        if (k != n) s.shiranu(foe, n);
    }

    private void utsusu(Narai n, ServerPlayer foe, int t) {
        if (t < U_MAE) s.face(foe.position(), 14);
        switch (n) {
            case HAJIKU -> {
                // 振りかぶったまま、間を溜める。いつ落ちるかは、分からない
                if (t < tame - 3) s.face(foe.position(), 12);
                if (t > U_MAE && t < tame && self.distanceTo(foe) > 2.8) s.drift(s.way(foe).scale(0.10));
                if (t == tame - 5) {
                    s.clip("nana_u_hajiku_otosu");
                    s.sound("yasha.nana.kirameki", 1, 1);
                    s.fx("yasha/nana/kirameki").send();
                }
                if (t == tame) {
                    float was = foe.getHealth();
                    boolean p = s.cut(self, 1.5, 4.0, 0.15, 0.15, Hit.Style.HEAVY);
                    s.fx("yasha/nana/otoshi").params(1).send();
                    hakaru(foe, n, p || foe.getHealth() < was - 0.01F && s.kokoroe.kara(foe, Narai.UKERU) > 1);
                }
                if (t >= tame + 30) s.back(30);
            }
            case TOBU -> {
                // 足を払うふり。跳んだ者を、宙で掴む
                if (t == U_MAE) {
                    s.warn(self, foe, 10, 0);
                    s.fx("yasha/nana/harai_furi").params(10).send();
                }
                if (t >= U_MAE && t < U_TOBU_AMI && self.distanceTo(foe) > 2.6) s.drift(s.way(foe).scale(0.24));
                if (t >= U_TOBU_AMI && t <= U_TOBU_OWARI && !atta) for (ServerPlayer p : s.foes()) if (s.uki(p) > 0.4 && self.distanceTo(p) < 5.5) {
                    atta = true;
                    s.clip("nana_u_tobu_tsukamu");
                    s.fx("yasha/nana/toru").target(p).send();
                    s.hit(1.4).from(self.position()).style(Hit.Style.HEAVY).unblockable().push(new Vec3(0, -1.1, 0)).stagger(16).apply(p);
                    s.tsukau(p, Narai.TOBU, 1);
                    break;
                }
                if (t == U_TOBU_OWARI + 1) hakaru(foe, n, false);
                if (t >= U_TOBU_OWARI + 26) s.back(30);
            }
            case SHUNPO -> {
                // 映った姿が、相手の背と左右に先回りしている。懐だけが空いている
                if (t == U_MAE) {
                    center = foe.position();
                    line = s.way(foe);
                    s.fx("yasha/nana/sakimawari").pos(self.position()).dir(line).params(U_SHUN - U_MAE, (float) U_FUTOKORO, (float) U_SHUN_HIRO).send();
                    s.sound("yasha.nana.sakimawari", 1, 1);
                }
                if (t == U_SHUN) {
                    boolean k = false;
                    for (ServerPlayer p : s.foes()) {
                        double d = p.position().subtract(self.position()).horizontalDistance();
                        if (d < U_FUTOKORO || d > U_SHUN_HIRO) continue;
                        k |= p == foe;
                        s.hit(1.2).from(p.position().add(s.way(self.position(), p.position()))).style(Hit.Style.SLASH).unblockable().knockback(0.3).launch(0.1).apply(p);
                    }
                    s.fx("yasha/nana/sakimawari_utsu").pos(self.position()).dir(line).params((float) U_SHUN_HIRO).send();
                    hakaru(foe, n, k);
                }
                if (t >= U_SHUN + 28) s.back(30);
            }
            case SUBERU -> {
                if (t == U_SUBE) {
                    from = self.position();
                    s.fx("yasha/nana/fuminari").pos(from).params((float) U_SUBE_HAYASA, (float) U_SUBE_SAKI).send();
                    s.sound("yasha.nana.fumu", 1, 1);
                }
                double r = 0.8 + (t - U_SUBE) * U_SUBE_HAYASA;
                if (t < U_SUBE || r > U_SUBE_SAKI) {
                    if (t > U_SUBE + 24) s.back(30);
                    return;
                }
                boolean mada = !utta.contains(foe);
                int was = seikai;
                wa(from, r, 0.75, 0.35, 1.1, 0.35);
                if (mada && utta.contains(foe)) hakaru(foe, n, seikai == was);
            }
            case JUTSU -> {
                // 水を鏡に立てて待つ。術は返る。詰めて打てば、鏡は割れる（hurt）
                if (t == U_MAE) s.fx("yasha/nana/tateru").params(U_JUTSU_OWARI - U_MAE).send();
                if (t > U_MAE && t < U_JUTSU_OWARI) s.face(foe.position(), 6);
                if (t == U_JUTSU_OWARI) over = t;
                if (t >= U_JUTSU_OWARI + 14) s.back(30);
            }
            case UKERU -> {
                for (int i = 0; i < 3; i++) {
                    if (t == U_UKE[i] - (i == 2 ? 14 : 9)) s.warn(self, foe, i == 2 ? 14 : 9, i == 2 ? 1 : 0);
                    // 動きの当たりは、突き 7・止め 14
                    if (t == U_UKE[i] - (i == 2 ? 14 : 7)) s.clip(i == 2 ? "nana_u_ukeru_tome" : "nana_tsuki");
                    if (t > U_UKE[i] - 9 && t < U_UKE[i] - 2) s.face(foe.position(), 14);
                    if (t == U_UKE[i] - 2 && self.distanceTo(foe) > 3) s.stride(0.7);
                    if (t != U_UKE[i]) continue;
                    line = Vec3.directionFromRotation(0, self.getYRot());
                    boolean k = false;
                    broke = false;
                    for (ServerPlayer p : s.foes()) {
                        if (Nana.hedatari(p.position(), self.position(), self.position().add(line.scale(4.6))) > 0.9 || s.uki(p) > 2) continue;
                        s.hit(i == 2 ? 1.2 : 0.6).from(self.position()).dir(line).style(Hit.Style.SLASH).guardBreak(-1F).knockback(i == 2 ? 0.8 : 0.1).then((w, r) -> broke |= r.guard() == Guard.Result.PARRIED).apply(p);
                        k |= p == foe && !broke;
                    }
                    s.fx("yasha/nana/tooshi").pos(self.position()).dir(line).params(i, broke ? 1 : 0).send();
                    if (!k) seikai++;
                }
                if (t == U_UKE[2] + 2 && !atta) {
                    atta = true;
                    if (seikai >= 2) s.shiranu(foe, n);
                }
                if (t >= U_UKE[2] + 26) s.back(30);
            }
            case OSU -> {
                // 立っているのは、水の写し。打たずに待てば、本物が出てくる
                if (t == U_MAE) {
                    from = self.position();
                    s.fx("yasha/nana/mizunomi").pos(from).params(U_OSU_OWARI - U_MAE).send();
                }
                if (t == U_OSU_OWARI && !atta) {
                    atta = true;
                    s.shiranu(foe, n);
                }
                if (atta && t >= over + 30) s.back(30);
            }
        }
    }

    /** 水の写しを打ってしまった。弾けて、水が刺す */
    private void hajikeru(ServerPlayer p) {
        atta = true;
        over = s.time();
        s.fx("yasha/nana/hajikeru").send();
        s.sound("yasha.nana.hajikeru", 1, 1);
        for (ServerPlayer q : s.foes()) if (self.distanceTo(q) < 4.6) s.hit(1.1).from(self.position()).style(Hit.Style.HEAVY).knockback(0.9).launch(0.3).apply(q);
        s.tsukau(p, Narai.OSU, 3);
        Vec3 b = s.stand(p.position().add(Vec3.directionFromRotation(0, p.getYRot()).scale(-3.4)));
        if (b != null) {
            self.teleportTo(b.x, b.y, b.z);
            s.face(p.position(), 360);
            s.fx("yasha/nana/deru").pos(b).params(2).send();
        }
        s.clip("nana_tatsu");
    }

    // ------------------------------------------------------------ 鏡走り

    /** 映った姿が、先に水の上を走る。体は、その線をなぞって来る */
    private void kagami(ServerPlayer foe, int t) {
        int n = mashi(dan() == 0 ? 3 : 4);
        for (int i = 0; i < n; i++) {
            int u = t - KAGA[i];
            if (u == -KAGA_MAE) {
                from = self.position();
                Vec3 sue = foe.position().add(s.hayasa().scale(8)), w = s.way(from, sue);
                to = osameru(sue.add(w.scale(i == n - 1 ? 5.5 : 4.2)));
                line = s.way(from, to);
                s.face(to, 360);
                s.fx("yasha/nana/kagami").pos(from).target(to).params(KAGA_MAE, i).send();
                s.sound("yasha.nana.hashiru", 1, 1 + 0.05F * i);
            }
            if (u == -7) {
                s.clip(i % 2 == 0 ? "nana_hashiri_a" : "nana_hashiri_b");
                s.warn(self, foe, 7, 0);
            }
            if (u >= 0 && u <= 2) {
                Vec3 p = from.lerp(to, (u + 1) / 3F);
                self.teleportTo(p.x, p.y, p.z);
            }
            if (u == 1) {
                boolean au = suji(foe, from, to, 1.05, 1.9, 0.95, Hit.Style.SLASH);
                s.fx("yasha/nana/hashiri").pos(from).target(to).params(i, broke ? 1 : 0).send();
                if (!au || broke) {
                    seikai++;
                    if (!au) s.kotae(foe);
                }
            }
        }
        int end = KAGA[n - 1] + 12;
        if (t == end && shime(foe, n)) return;
        if (t == end) s.clip("nana_iki");
        if (t >= end + 38) s.after(s.between(110, 150));
    }

    // ------------------------------------------------------------ 水面渡り

    /** 水に沈む。輪が足元を追ってきて、止まった所から斬り上がる */
    private void minamo(ServerPlayer foe, int t) {
        int n = mashi(dan() + 2), k = Mth.clamp((t - MINA_CUT) / MINA_NAGA, 0, n - 1), u = t - MINA_CUT - k * MINA_NAGA;
        if (t < MINA_CUT) return;
        if (u == 0) {
            s.clip("nana_shizumu");
            s.sound("yasha.nana.shizumu", 1, 1);
            s.fx("yasha/nana/shizumi").pos(self.position()).params(MINA_SHIZUMU).send();
            to = self.position();
        }
        if (u == MINA_SHIZUMU) {
            self.setInvisible(true);
            s.fx("yasha/nana/ou_wa").pos(self.position()).target(foe).params(MINA_TOMARU - MINA_SHIZUMU, MINA_DERU - MINA_TOMARU, (float) MINA_HIRO).send();
        }
        if (u > MINA_SHIZUMU && u <= MINA_TOMARU) {
            Vec3 d = foe.position().subtract(to).multiply(1, 0, 1);
            double l = d.length(), v = Math.min(l, 0.30 + l * 0.10);
            if (l > 0.01) to = osameru(to.add(d.scale(v / l)));
            self.teleportTo(to.x, to.y, to.z);
        }
        if (u == MINA_TOMARU) {
            s.fx("yasha/nana/tomaru").pos(to).params(MINA_DERU - MINA_TOMARU, (float) MINA_HIRO).send();
            s.sound("yasha.nana.tomaru", 1, 1);
        }
        if (u == MINA_DERU) {
            self.setInvisible(false);
            self.setNoGravity(true);
            s.clip("nana_noboru");
            s.fx("yasha/nana/kiriage").pos(to).params((float) MINA_HIRO).send();
            s.sound("yasha.nana.kiriage", 1, 1);
            broke = false;
            boolean kuu = maru(to, MINA_HIRO, 9, 1.35, 0.85) > 0 && foe.position().subtract(to).horizontalDistance() <= MINA_HIRO;
            if (!kuu || broke) {
                seikai++;
                if (!kuu) s.kotae(foe);
            }
        }
        if (u > MINA_DERU && u <= MINA_ORIRU) {
            double q = (u - MINA_DERU) / (double) (MINA_ORIRU - MINA_DERU);
            self.setPos(to.x, to.y + 3.4 * 4 * q * (1 - q), to.z);
            self.setDeltaMovement(Vec3.ZERO);
            self.fallDistance = 0;
        }
        if (u == MINA_ORIRU) {
            self.setNoGravity(false);
            self.setPos(to.x, to.y, to.z);
            s.fx("yasha/nana/oriru").pos(to).send();
            // 降りた所は、いつも隙
            over = t;
            if (k == n - 1 && shime(foe, n)) return;
        }
        if (k < n - 1 && u == MINA_NAGA - 1) over = 0;
        if (k == n - 1 && u >= MINA_ORIRU + 34) s.after(s.between(110, 150));
    }

    // ------------------------------------------------------------ 印返し

    /** 相手の得意な系統の印を結び、星の水で写した術を放つ。印の間に術を撃てば、打ち消せる */
    private void in(ServerPlayer foe, int t) {
        for (int i = 0; i < 3; i++) if (t == INS[i]) {
            s.fx("yasha/nana/in").target(foe).params((int) self.moveArg(), i, IN_HANATSU - t).send();
            s.sound("yasha.nana.in", 1, 1 + 0.12F * i);
        }
        if (t < IN_HANATSU) s.face(foe.position(), 8);
        if (t == IN_HANATSU) {
            s.clip("nana_in_hanatsu");
            from = self.position();
            line = s.way(foe);
        }
        int u = t - IN_HANATSU;
        if (u < 0) return;
        int end = switch ((int) self.moveArg()) {
            case 0 -> hi(foe, u);
            case 1 -> mizu(foe, u);
            case 2 -> kaze(foe, u);
            case 3 -> kaminari(foe, u);
            default -> tsuchi(foe, u);
        };
        if (u == end) {
            over = t;
            s.clip("nana_iki");
        }
        if (u >= end + 34) s.after(s.between(110, 150));
    }

    /** 印返しの、系統ごとの数。火柱の間・波の時と速さ・風の刃の時・雷の間・牙の時 */
    public static final int HI_KAZU = 7, HI_AIDA = 9, HI_MAE = 16, RAI_KAZU = 9, RAI_AIDA = 8, RAI_MAE = 12;
    public static final int[] MIZU = {4, 30, 52}, KAZE = {8, 24, 40, 54}, KIBA = {6, 28, 50};
    public static final double HI_HIRO = 2.1, MIZU_HAYASA = 0.68, MIZU_SAKI = 24, KAZE_HAYASA = 0.95, KAZE_SAKI = 20, RAI_HIRO = 1.7, KIBA_HAYASA = 1.1, KIBA_SAKI = 18;

    /** 火: 足元を追う、星の火柱 */
    private int hi(ServerPlayer foe, int u) {
        for (int i = 0; i < HI_KAZU; i++) {
            int a = i * HI_AIDA;
            if (u == a) {
                Vec3 p = osameru(foe.position().add(s.hayasa().scale(i % 2 == 0 ? 0 : 12)));
                ato.add(p);
                s.fx("yasha/nana/hi").pos(p).params(HI_MAE, (float) HI_HIRO).send();
            }
            if (u == a + HI_MAE) for (ServerPlayer p : s.foes()) if (p.position().subtract(ato.get(i)).horizontalDistance() < HI_HIRO && s.uki(p) < 5)
                s.hit(0.8).from(Enoku.mae(p)).school(School.KATON).style(Hit.Style.HEAVY).fire(50).launch(0.35).every("nana_hi", 8).apply(p);
        }
        return HI_KAZU * HI_AIDA + HI_MAE;
    }

    /** 水: 端から端までの波。跳び越える */
    private int mizu(ServerPlayer foe, int u) {
        for (int i = 0; i < MIZU.length; i++) {
            if (u == MIZU[i]) {
                Vec3 d = s.way(from, foe.position());
                ato.add(from.subtract(d));
                ato.add(d);
                utta.clear();
                s.fx("yasha/nana/nami").pos(from.subtract(d)).dir(d).params((float) MIZU_HAYASA, (float) MIZU_SAKI, i).send();
                s.sound("yasha.nana.nami", 1, 1);
            }
            double r = (u - MIZU[i]) * MIZU_HAYASA;
            if (u < MIZU[i] || r > MIZU_SAKI || i + 1 < MIZU.length && u >= MIZU[i + 1] && false) continue;
            Vec3 a = ato.get(i * 2), d = ato.get(i * 2 + 1);
            for (ServerPlayer p : s.foes()) {
                double f = p.position().subtract(a).dot(d);
                if (Math.abs(f - r) > 0.6 || s.uki(p) > 0.6) continue;
                s.hit(0.95).from(p.position().subtract(d)).dir(d).school(School.SUITON).style(Hit.Style.HEAVY).unblockable().knockback(1.1).launch(0.25).every("nana_nami" + i, 40).apply(p);
            }
        }
        return MIZU[2] + 30;
    }

    /** 風: 腰の高さの刃。滑るか、弾く */
    private int kaze(ServerPlayer foe, int u) {
        for (int i = 0; i < KAZE.length; i++) {
            if (u == KAZE[i]) {
                Vec3 d = s.way(from, foe.position().add(s.hayasa().scale(6)));
                ato.add(from.add(d));
                ato.add(d);
                s.fx("yasha/nana/kaze").pos(from.add(d)).dir(d).params((float) KAZE_HAYASA, (float) KAZE_SAKI, i).send();
                s.sound("yasha.nana.kaze", 1, 1 + 0.05F * i);
            }
            double r = (u - KAZE[i]) * KAZE_HAYASA;
            if (u <= KAZE[i] || r > KAZE_SAKI || (kazu & 1 << i) != 0) continue;
            Vec3 a = ato.get(i * 2), d = ato.get(i * 2 + 1), at = a.add(d.scale(r)), m = Nana.migi(d);
            double haba = 1.6 + r * 0.16;
            for (ServerPlayer p : s.foes()) {
                Vec3 q = p.position().subtract(at);
                if (Math.abs(q.dot(d)) > 0.8 || Math.abs(q.dot(m)) > haba || s.uki(p) > 1.9) continue;
                kazu |= 1 << i;
                if (p.isCrouching() || NinjaLow.hikui(p)) {
                    s.kotae(p);
                    continue;
                }
                s.hit(0.75).from(p.position().subtract(d)).dir(d).school(School.FUTON).style(Hit.Style.SLASH).knockback(0.7).launch(0.2).apply(p);
            }
        }
        return KAZE[3] + 22;
    }

    private static final class NinjaLow {
        static boolean hikui(ServerPlayer p) {
            return dev.kiso.ninkai.ninja.NinjaStatus.of(p).move == dev.kiso.ninkai.ninja.MoveState.SLIDE;
        }
    }

    /** 雷: 少し前に居た所へ、続けて落ちる。走り続ける */
    private int kaminari(ServerPlayer foe, int u) {
        for (int i = 0; i < RAI_KAZU; i++) {
            int a = i * RAI_AIDA;
            if (u == a) {
                Vec3 p = osameru(foe.position().add(s.hayasa().scale(3)));
                ato.add(p);
                s.fx("yasha/nana/rai").pos(p).params(RAI_MAE, (float) RAI_HIRO).send();
            }
            if (u == a + RAI_MAE) for (ServerPlayer p : s.foes()) if (p.position().subtract(ato.get(i)).horizontalDistance() < RAI_HIRO)
                s.hit(0.7).from(Enoku.mae(p)).school(School.RAITON).style(Hit.Style.HEAVY).stagger(6).apply(p);
        }
        return RAI_KAZU * RAI_AIDA + RAI_MAE;
    }

    /** 土: 三筋の牙が、扇に走る。間に立つ */
    private int tsuchi(ServerPlayer foe, int u) {
        for (int i = 0; i < KIBA.length; i++) {
            if (u == KIBA[i]) {
                Vec3 d = s.way(from, foe.position());
                ato.add(d);
                utta.clear();
                s.fx("yasha/nana/kiba").pos(from).dir(d).params((float) KIBA_HAYASA, (float) KIBA_SAKI, i).send();
                s.sound("yasha.nana.kiba", 1, 1 - 0.05F * i);
            }
            double r = 1 + (u - KIBA[i]) * KIBA_HAYASA;
            if (u < KIBA[i] || r > KIBA_SAKI) continue;
            for (int k = i % 2 == 0 ? -1 : -2; k <= (i % 2 == 0 ? 1 : 2); k++) {
                if (i % 2 != 0 && k == 0) continue;
                Vec3 d = ato.get(i).yRot(k * (i % 2 == 0 ? 0.42F : 0.21F)), at = from.add(d.scale(r));
                for (ServerPlayer p : s.foes()) if (p.position().subtract(at).horizontalDistance() < 1.05 && s.uki(p) < 1.7)
                    s.hit(0.95).from(at.subtract(d.scale(2))).dir(d).school(School.DOTON).style(Hit.Style.HEAVY).knockback(0.3).launch(0.6).guardBreak(1.6F).every("nana_kiba" + i, 30).apply(p);
            }
        }
        return KIBA[2] + 20;
    }

    // ------------------------------------------------------------ 七つ影

    /** 七人の名無が囲む。水に映っているのは、一人だけ */
    private void nanatsu(ServerPlayer foe, int t) {
        for (int i = 0; i < 7; i++) {
            int u = t - NANA_HAJIME - i * NANA_AIDA;
            if (u < -NANA_MAE || u > 0) continue;
            int k = narabi.get(i);
            Vec3 a = kageNo(k);
            if (u == -NANA_MAE) {
                s.fx("yasha/nana/kage_utsu").pos(a).target(foe).params(k, NANA_MAE, i).send();
                Vec3 w = s.way(a, foe.position());
                dev.kiso.ninkai.fx.Fx.at(s.level(), "clash/swing", a.add(0, 1.2, 0)).dir(w).entity(self).params(NANA_MAE, random.nextInt(4), 0, i == 6 ? 1 : 0, s.matter().ordinal()).target(foe).range(56).send();
                if (i == 6) s.clip("nana_otoshi");
            }
            if (u == -4) {
                from = a;
                to = foe.position();
            }
            if (u != 0) continue;
            Vec3 w = s.way(a, to), b = to.add(w.scale(2.2));
            boolean au = suji(foe, a, b, 0.95, 1.8, i == 6 ? 1.5 : 0.7, i == 6 ? Hit.Style.HEAVY : Hit.Style.SLASH);
            s.fx("yasha/nana/kage_ta").pos(a).target(b).params(k, i, broke ? 1 : 0).send();
            if (!au || broke) {
                seikai++;
                if (!au) s.kotae(foe);
            }
            if (i == 6) {
                self.teleportTo(b.x, s.floor(b).y, b.z);
                s.face(foe.position(), 360);
            }
        }
        int end = NANA_HAJIME + 6 * NANA_AIDA + 6;
        if (t == end && shime(foe, 7)) return;
        if (t == end) s.clip("nana_iki");
        if (t >= end + 40) s.after(s.between(110, 150));
    }

    // ------------------------------------------------------------ 昇り星

    /** 足元に北斗が映る。星が昇り、線が立ち、潮が満ちる。升の中だけが、静か */
    private void nobori(ServerPlayer foe, int t) {
        int n = mashi(dan() < 2 ? 2 : 3), k = Mth.clamp((t - NOBO_CUT) / NOBO_NAGA, 0, n - 1), u = t - NOBO_CUT - k * NOBO_NAGA;
        if (t < NOBO_CUT) return;
        if (u == 0) {
            // 升は、相手から少し離れた所に
            float a = random.nextFloat() * Mth.TWO_PI, b = random.nextFloat() * Mth.TWO_PI;
            center = osameru(foe.position().add(Math.cos(a) * 3.6, 0, Math.sin(a) * 3.6));
            line = new Vec3(Math.cos(b), 0, Math.sin(b));
            s.clip("nana_nobori_mata");
            s.fx("yasha/nana/nobori").pos(center).dir(line).params((float) NOBO_HIRO, k).send();
            s.sound("yasha.nana.noboru", 1, 1 + 0.06F * k);
        }
        s.face(center, 6);
        for (int i = 0; i < 7; i++) {
            if (u != NOBO_DERU + i * NOBO_AIDA) continue;
            Vec3 a = Nana.hoshi(center, line, NOBO_HIRO, i);
            for (ServerPlayer p : s.foes()) {
                boolean au = p.position().subtract(a).horizontalDistance() < 1.0 || i > 0 && Nana.hedatari(p.position(), Nana.hoshi(center, line, NOBO_HIRO, i - 1), a) < 0.7;
                if (au && s.uki(p) < 4) s.hit(0.7).from(Enoku.mae(p)).style(Hit.Style.SLASH).launch(0.45).every("nana_nobori", 10).apply(p);
            }
        }
        if (u == NOBO_SHIO) {
            boolean kuu = false;
            for (ServerPlayer p : s.foes()) {
                if (Nana.masu(p.position(), center, line, NOBO_HIRO, 0.0) || p.position().subtract(center).horizontalDistance() > NOBO_SAKI || s.uki(p) > 3.4) continue;
                kuu |= p == foe;
                s.hit(1.4).from(center).style(Hit.Style.HEAVY).unblockable().knockback(0.4).launch(0.7).apply(p);
            }
            if (!kuu) seikai++;
            s.sound("yasha.nana.shio", 1, 1);
        }
        if (k == n - 1 && u == NOBO_SHIO + 12) {
            if (shime(foe, n)) return;
            s.clip("nana_iki");
        }
        if (k == n - 1 && u >= NOBO_SHIO + 50) s.after(s.between(110, 150));
    }

    // ------------------------------------------------------------ 影写し

    /** 水に映った六人の夜叉が、一人ずつ、一手だけ貸す。答えは、もう知っている */
    private void kage(ServerPlayer foe, int t) {
        if (t < KAGE_CUT) return;
        if (t == KAGE_CUT) {
            s.fx("yasha/nana/kage").pos(self.position()).dir(line).target(foe).params(kage).send();
            s.say("kage." + kage, 200);
        }
        switch (kage) {
            case 0 -> {
                // 篠突: 動いた者だけが斬られる
                if (t < K_SHINO - 6) s.face(foe.position(), 8);
                if (t == K_SHINO - 26) s.sound("yasha.shino.koiguchi", 1, 0.9F);
                if (t == K_SHINO) for (ServerPlayer p : s.foes()) {
                    if (p.position().subtract(self.position()).horizontalDistance() > 14 || s.front(p.position().subtract(self.position())) < 0.2) continue;
                    if (s.hayasa().length() < 0.05 && p == foe && s.uki(p) < 0.1) {
                        seikai = 9;
                        continue;
                    }
                    s.hit(1.7).from(self.position()).style(Hit.Style.SLASH).knockback(0.4).launch(0.15).then((w, r) -> seikai = r.guard() == Guard.Result.PARRIED ? 9 : seikai).apply(p);
                }
            }
            case 1 -> {
                for (int i = 0; i < K_DAI.length; i++) {
                    if (t == K_DAI[i]) utta.clear();
                    double r = 1 + (t - K_DAI[i]) * K_DAI_HAYASA;
                    if (t >= K_DAI[i] && r < 20 && (i + 1 == K_DAI.length || t < K_DAI[i + 1])) wa(from, r, 0.7, 0.35, 1.0, 0.4);
                }
                seikai = seikai == 3 ? 9 : seikai;
            }
            case 2 -> {
                for (int i = 0; i < K_KURI.length; i++) {
                    if (t == K_KURI[i] - 26) {
                        // 糸の一本は、必ず相手の足元を通る
                        Vec3 d = i == 0 ? line : Nana.migi(line);
                        ato.add(foe.position());
                        ato.add(d);
                        s.fx("yasha/nana/kage_ito").pos(foe.position()).dir(d).params(26, (float) K_KURI_HABA).send();
                    }
                    if (t != K_KURI[i]) continue;
                    Vec3 c = ato.get(i * 2), m = Nana.migi(ato.get(i * 2 + 1));
                    boolean kuu = false;
                    for (ServerPlayer p : s.foes()) {
                        double x = p.position().subtract(c).dot(m), q = Math.abs(x - Math.round(x / K_KURI_HABA) * K_KURI_HABA);
                        if (q > 0.55 || Math.abs(x) > K_KURI_HABA * 4.5 || s.uki(p) > 2.4) continue;
                        kuu |= p == foe;
                        s.hit(1.1).from(Enoku.mae(p)).style(Hit.Style.SLASH).effect(NkEffects.BOUND, 14).launch(0.2).apply(p);
                    }
                    if (!kuu) seikai++;
                }
                seikai = seikai == 2 ? 9 : seikai;
            }
            case 3 -> {
                for (int i = 0; i < K_KEN.length; i++) {
                    if (t == K_KEN[i]) {
                        ato.add(osameru(foe.position().add(s.hayasa().scale(i * 8))));
                        s.fx("yasha/nana/kage_ji").pos(ato.get(i)).params(K_KEN_KAKU, (float) K_KEN_HIRO, i).send();
                    }
                    if (t != K_KEN[i] + K_KEN_KAKU) continue;
                    boolean kuu = false;
                    for (ServerPlayer p : s.foes()) if (p.position().subtract(ato.get(i)).horizontalDistance() < K_KEN_HIRO && s.uki(p) < 3) {
                        kuu |= p == foe;
                        s.hit(1.0).from(Enoku.mae(p)).style(Hit.Style.HEAVY).unblockable().effect(NkEffects.BOUND, 30).apply(p);
                    }
                    if (!kuu) seikai++;
                }
                seikai = seikai == 2 ? 9 : seikai;
            }
            case 4 -> {
                for (int i = 0; i < K_TAMA.length; i++) {
                    if (t == K_TAMA[i]) {
                        ato.add(osameru(foe.position().add(s.hayasa().scale(i % 2 == 0 ? 2 : 16))));
                        s.fx("yasha/nana/kage_tama").pos(ato.get(i)).params(K_TAMA_TOBU, (float) K_TAMA_HIRO, i).send();
                    }
                    if (t != K_TAMA[i] + K_TAMA_TOBU) continue;
                    if (maru(ato.get(i), K_TAMA_HIRO, 6, 0.9, 0.4) == 0) seikai++;
                }
                seikai = seikai == 5 ? 9 : seikai;
            }
            default -> {
                for (int i = 0; i < K_TETSU.length; i++) {
                    if (t < K_TETSU[i] - 8 && (i == 0 || t > K_TETSU[i - 1] + 4)) s.face(foe.position(), 5);
                    if (t != K_TETSU[i]) continue;
                    boolean kuu = false;
                    for (ServerPlayer p : s.foes()) {
                        double d = p.position().subtract(self.position()).horizontalDistance();
                        if (d < K_TETSU_FUTOKORO || d > K_TETSU_SAKI || s.uki(p) > 1.2) continue;
                        kuu |= p == foe;
                        s.hit(1.5).from(self.position()).style(Hit.Style.HEAVY).guardBreak(3F).knockback(0.9).launch(0.5).apply(p);
                    }
                    if (!kuu) seikai++;
                }
                seikai = seikai == 2 ? 9 : seikai;
            }
        }
        if (t == KAGE_OWARI) {
            if (shime(foe, 9)) return;
            s.clip("nana_iki");
        }
        if (t >= KAGE_OWARI + 34) s.after(s.between(100, 140));
    }

    // ------------------------------------------------------------ 星消し

    /** 星を一つずつ握り消す。闇の中で、水に広がる足音だけが見える */
    private void hoshikeshi(ServerPlayer foe, int t) {
        int n = mashi(5);
        if (t < KESHI_CUT) return;
        if (t == KESHI_CUT) {
            self.setInvisible(true);
            for (int i = 0; i < n; i++) ato.add(new Vec3(random.nextDouble() * Mth.TWO_PI, random.nextBoolean() ? 1 : -1, 0));
        }
        for (int i = 0; i < n; i++) {
            int u = t - KESHI_HAJIME - i * KESHI_AIDA;
            if (u < -KESHI_ASHI[0] - 2 || u > 12) continue;
            double a = ato.get(i).x;
            // 弧を描いて近づく足
            for (int k = 0; k < KESHI_ASHI.length; k++) if (u == -KESHI_ASHI[k]) {
                double q = 1 - k / 4.0, r = 2.2 + 7.5 * q, b = a + ato.get(i).y * 1.5 * q;
                Vec3 p = osameru(foe.position().add(Math.cos(b) * r, 0, Math.sin(b) * r));
                self.teleportTo(p.x, p.y, p.z);
                s.face(foe.position(), 360);
                s.fx("yasha/nana/ashi").pos(p).params(k, KESHI_ASHI[k]).send();
                s.soundAt(p, "yasha.nana.ashi", 1, 0.94F + 0.05F * k);
            }
            if (u == -KESHI_ASHI[4]) {
                self.setInvisible(false);
                s.clip(i % 2 == 0 ? "nana_yami_a" : "nana_yami_b");
            }
            if (u == 0) {
                Vec3 w = s.way(foe);
                boolean au = suji(foe, self.position().subtract(w), self.position().add(w.scale(4)), 1.3, 1.9, 1.15, Hit.Style.SLASH);
                s.fx("yasha/nana/yami_uchi").pos(self.position()).dir(w).params(i, broke ? 1 : 0).send();
                if (!au || broke) {
                    seikai++;
                    if (!au) s.kotae(foe);
                }
            }
            if (u == 9 && i < n - 1) self.setInvisible(true);
        }
        int end = KESHI_HAJIME + (n - 1) * KESHI_AIDA + 14;
        if (t == end) {
            self.setInvisible(false);
            s.fx("yasha/nana/hoshi_modoru").send();
            s.sound("yasha.nana.modoru", 1, 1);
            if (shime(foe, n - 1)) return;
            s.clip("nana_iki");
        }
        if (t >= end + 44) s.after(s.between(110, 150));
    }

    // ------------------------------------------------------------ 天回り

    /** 空ごと回る。u tick 目の、輻の向き（両側で同じ式） */
    public static double mawari(double t) {
        double a = Math.max(0, Math.min(t, AMA_KAESU) - AMA_HAJIME), b = Math.max(0, Math.min(t, AMA_OWARI) - AMA_KAESU);
        // ゆっくり始まり、速まり、止まって、逆へ
        double f = a - 9 * Math.sin(Math.PI * Math.min(a, 84) / 84), g = b - 9 * Math.sin(Math.PI * Math.min(b, 90) / 90);
        return 0.0235 * f * (1 + a / 160) - 0.030 * g * (1 + b / 150);
    }

    private void amamawari(ServerPlayer foe, int t) {
        Vec3 c = self.position();
        if (t < AMA_HAJIME) return;
        if (t == AMA_KAESU - 16) {
            s.fx("yasha/nana/ama_kaesu").send();
            s.sound("yasha.nana.ama_kaesu", 1, 1);
        }
        if (t < AMA_OWARI) for (ServerPlayer p : s.foes()) {
            Vec3 d = p.position().subtract(c);
            double r = d.horizontalDistance();
            if (r < AMA_UCHI || r > AMA_SOTO || s.uki(p) > 1.0) continue;
            double a = Mth.atan2(d.z, d.x) - kakudo - mawari(t), q = Mth.TWO_PI / AMA_YA, x = a - Math.round(a / q) * q;
            if (Math.abs(Math.sin(x)) * r < 0.6 && Math.cos(x) > 0) s.hit(0.75).from(p.position().add(Nana.migi(d.normalize()).scale(t < AMA_KAESU ? -1 : 1))).style(Hit.Style.SLASH).knockback(0.5).launch(0.2).every("nana_ama", 16).apply(p);
        }
        for (int i = 0; i < AMA_SODE.length; i++) {
            if (t == AMA_SODE[i] - 18) s.fx("yasha/nana/ama_sode_mae").pos(c).params(18, (float) AMA_SODE_HIRO).send();
            if (t == AMA_SODE[i] - Furi.SUSO.hit - 1) KeshinLogic.furi(self, Furi.SUSO, self.getYRot(), foe);
            if (t != AMA_SODE[i]) continue;
            s.fx("yasha/nana/ama_sode").pos(c).params((float) AMA_SODE_HIRO).send();
            for (ServerPlayer p : s.foes()) if (p.position().subtract(c).horizontalDistance() < AMA_SODE_HIRO && s.uki(p) < 0.4) s.hit(1.0).from(c).style(Hit.Style.HEAVY).knockback(1.4).launch(0.4).apply(p);
        }
        if (t == AMA_OWARI) {
            over = t;
            s.clip("nana_iki");
        }
        if (t >= AMA_OWARI + 56) s.after(s.between(110, 150));
    }

    // ------------------------------------------------------------ 夜の袖

    /** 化身が三つ舞う。薙ぎは伏せ、返しは跳び、落としは離れる */
    private void yoru(ServerPlayer foe, int t) {
        Furi[] f = {Furi.NAGI, Furi.KAESHI, Furi.OTOSHI};
        for (int i = 0; i < 3; i++) {
            int u = t - YORU_ATARI[i];
            if (t < YORU_ATARI[i] - 8 && (i == 0 || t > YORU_ATARI[i - 1] + 4)) s.face(foe.position(), i == 2 ? 4 : 7);
            if (t == YORU_MAE[i]) {
                from = self.position();
                s.fx("yasha/nana/yoru_mae").target(foe).params(i, YORU_ATARI[i] - YORU_MAE[i], (float) (i == 2 ? YORU_OCHI : YORU_SAKI)).send();
                s.sound("yasha.nana.yoru", 1, 1 - 0.06F * i);
            }
            if (i == 2 && t >= YORU_MAE[2] && u <= -14) to = osameru(foe.position());
            if (i == 2 && u == -14) {
                Vec3 w = s.way(self.position(), to);
                // 落としは、体の前 5 と半分に落ちる
                to = self.position().add(w.scale(Mth.clamp(to.subtract(self.position()).horizontalDistance(), 3.5, 9)));
                s.fx("yasha/nana/yoru_ochi").pos(to).params(14, (float) YORU_OCHI).send();
            }
            if (u == -f[i].hit) KeshinLogic.furi(self, f[i], self.getYRot(), foe);
            if (u != 0) continue;
            line = Vec3.directionFromRotation(0, self.getYRot());
            boolean kuu = false;
            broke = false;
            for (ServerPlayer p : s.foes()) {
                Vec3 d = p.position().subtract(self.position());
                boolean yokeru = i == 0 ? p.isCrouching() || NinjaLow.hikui(p) || s.uki(p) > 2.6 : s.uki(p) > 0.4;
                if (i < 2 ? d.horizontalDistance() > YORU_SAKI || d.dot(line) < -1.2 : p.position().subtract(to).horizontalDistance() > YORU_OCHI) continue;
                if (i < 2 && yokeru) {
                    s.kotae(p);
                    continue;
                }
                s.hit(i == 2 ? 1.7 : 1.15).from(self.position()).style(Hit.Style.HEAVY).knockback(1).launch(i == 2 ? 0.7 : 0.3).guardBreak(1.8F).then((w, r) -> broke |= r.guard() == Guard.Result.PARRIED).apply(p);
                kuu |= p == foe;
            }
            s.fx("yasha/nana/yoru").pos(i == 2 ? to : self.position()).dir(line).params(i).send();
            if (!kuu || broke) seikai++;
        }
        if (t == YORU_ATARI[2] + 10) {
            if (shime(foe, 3)) return;
            s.clip("nana_iki");
        }
        if (t >= YORU_ATARI[2] + 46) s.after(s.between(90, 130));
    }

    // ------------------------------------------------------------ 星汲み

    /** 柄杓が空の星を汲み、傾けて注ぐ。星の滝が足元を追い、最後に七つの大星が落ちる */
    private void hoshikumi(ServerPlayer foe, int t) {
        if (t == KUMI_CUT) to = osameru(foe.position().add(line.scale(5)));
        s.face(foe.position(), 4);
        if (t >= KUMI_HAJIME && t < KUMI_OWARI) {
            Vec3 d = foe.position().subtract(to).multiply(1, 0, 1);
            double l = d.length(), v = Math.min(l, KUMI_HAYASA + 0.0006 * (t - KUMI_HAJIME));
            if (l > 0.01) to = osameru(to.add(d.scale(v / l)));
            if (t % 4 == 0) s.fx("yasha/nana/kumi_taki").pos(to).params(t - KUMI_HAJIME).send();
            for (ServerPlayer p : s.foes()) if (p.position().subtract(to).horizontalDistance() < KUMI_HIRO && s.uki(p) < 8) s.hit(0.6).from(Enoku.mae(p)).style(Hit.Style.HEAVY).knockback(0.1).launch(0.12).every("nana_kumi", 9).apply(p);
        }
        for (int i = 0; i < 7; i++) {
            int a = KUMI_HOSHI + i * KUMI_AIDA;
            if (t == a) {
                ato.add(osameru(foe.position().add(s.hayasa().scale(i % 2 == 0 ? 0 : 15))));
                s.fx("yasha/nana/ooboshi").pos(ato.get(i)).params(KUMI_OCHI, (float) KUMI_HOSHI_HIRO, i).send();
            }
            if (t == a + KUMI_OCHI) maru(ato.get(i), KUMI_HOSHI_HIRO, 5, 1.2, 0.5);
        }
        int end = KUMI_HOSHI + 6 * KUMI_AIDA + KUMI_OCHI + 8;
        if (t == end) {
            over = end;
            s.clip("nana_kuzure");
        }
        if (t >= end + 70) s.after(s.between(110, 150));
    }

    // ------------------------------------------------------------ 北斗七つ断ち

    /** 北斗の線をなぞる七太刀。前の太刀と同じ応えは、もう見られている */
    private void nanatachi(ServerPlayer foe, int t) {
        // 北辰は衣を脱いで天へ退く。七太刀は、名無ひとりの物
        if (t == TACHI_CUT - 2) KeshinLogic.hide(self);
        for (int i = 0; i < 7; i++) {
            int u = t - TACHI[i];
            if (u == -TACHI_MAE) {
                double[] a = Nana.HOKUTO[i], b = Nana.HOKUTO[(i + 1) % 7];
                // 星から星への向きを、そのまま太刀筋にする
                double q = Math.atan2(b[1] - a[1], b[0] - a[0]) + i * 0.35 + (TACHI[0] % 7);
                Vec3 d = new Vec3(Math.cos(q), 0, Math.sin(q));
                center = foe.position();
                from = osameru(center.subtract(d.scale(6.2)));
                to = osameru(center.add(d.scale(5.0)));
                self.teleportTo(from.x, from.y, from.z);
                s.face(to, 360);
                s.clip(i == 6 ? "nana_tachi_tome" : i % 2 == 0 ? "nana_tachi_a" : "nana_tachi_b");
                s.fx("yasha/nana/tachi_mae").pos(from).target(to).params(TACHI_MAE, i, mae == null ? -1 : mae.ordinal()).send();
                s.warn(self, foe, TACHI_MAE, i == 6 ? 1 : 0);
                s.sound("yasha.nana.tachi_mae", 1, 1 + 0.05F * i);
            }
            if (u >= 0 && u <= 2) {
                Vec3 p = from.lerp(to, (u + 1) / 3F);
                self.teleportTo(p.x, p.y, p.z);
            }
            if (u != 1) continue;
            boolean au = suji(foe, from, to, 1.1, 1.9, i == 6 ? 1.4 : 0.85, i == 6 ? Hit.Style.HEAVY : Hit.Style.SLASH);
            Narai k = au && !broke ? s.kokoroe.kara(foe, Narai.UKERU) <= 1 ? Narai.UKERU : null : s.kotae(foe);
            boolean ok = !au || broke || k == Narai.UKERU;
            if (ok && k != null && k == mae) {
                // 同じ応えは、二度続けて通じない
                ok = false;
                s.hit(0.6).from(from).style(Hit.Style.SLASH).unblockable().force().apply(foe);
                s.fx("yasha/nana/mita").target(foe).params(k.ordinal()).send();
            }
            if (ok) seikai++;
            mae = k;
            s.fx("yasha/nana/tachi").pos(from).target(to).params(i, ok ? 1 : 0, k == null ? -1 : k.ordinal()).send();
            s.sound("yasha.nana.tachi", 1, 1 + 0.04F * i);
        }
        int end = TACHI[6] + 14;
        if (t == end) {
            s.fx("yasha/nana/tachi_owari").params(seikai).send();
            if (shime(foe, 5)) return;
            s.clip("nana_kuzure");
        }
        if (t >= end + 60) s.after(s.between(120, 160));
    }

    /** 掴みの予兆を鳴らす */
    static void tsukamu(Yasha y, int ticks) {
        Midare.warn(y, Beat.Kind.GRAB, ticks);
    }
}
