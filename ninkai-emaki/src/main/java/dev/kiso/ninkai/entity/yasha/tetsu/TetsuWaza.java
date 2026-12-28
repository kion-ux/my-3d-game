package dev.kiso.ninkai.entity.yasha.tetsu;

import dev.kiso.ninkai.combat.Guard;
import dev.kiso.ninkai.combat.Hit;
import dev.kiso.ninkai.combat.clash.Beat;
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
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.phys.Vec3;

/**
 * 鉄心の返しと、遠間の手と、A級・S級の技。得物の技には、その得物の答えがそのまま通じる。
 * 時刻の定数は見せる側（{@code client.yasha.tetsu}）と分け合う。
 */
public final class TetsuWaza {
    /** 返し: 石突き 投げ / 遠間: 投げ得物 跳び込み */
    public static final int ISHI = 10, NAGE = 11, NAGEUCHI = 12, TOBIKOMI = 13;
    /** 得物の芸。{@link Dougu} の順に並ぶ: 月輪薙ぎ 橋割り 星縫い 蛇絡み 関止め 橋鳴り / 月落とし 七人懸かり 千貫 遠矢 橋桁 */
    public static final int GACHIRIN = 14, HASHIWARI = 15, HOSHINUI = 16, JAGARAMI = 17, SEKIDOME = 18, HASHINARI = 19, TSUKI = 20, SHICHININ = 21, SENGAN = 22, TOOYA = 23, KETA = 24;
    /** 順の中で「いま手にしている得物の芸」を指す印 */
    static final int GEI = 40;

    public static final int ISHI_ATARI = 9, NAGE_ATARI = 15;
    /** 投げ得物: 放つ・飛ぶ・縄を引く・戻る */
    public static final int NU_HANATSU = 16, NU_TOBU = 8, NU_HIKU = 42, NU_MODORU = 9;
    /** 跳び込み: 踏み切る・狙いを決める・落ちる・輪の広さ */
    public static final int TOBI_DERU = 14, TOBI_TOME = 26, TOBI_OCHI = 38;
    public static final double TOBI_HIRO = 4.6;
    /** 月輪薙ぎ: カット・輪の出る時・前触れ・輪の速さと届く先 */
    public static final int GACHI_CUT = 46, GACHI_MAE = 15;
    public static final int[] GACHI = {62, 87, 109, 128, 145};
    public static final double GACHI_HAYASA = 0.92, GACHI_SAKI = 15;
    /** 橋割り: カット・踏み切り・落ちる・一度の長さ・板のはね上がる速さと先 */
    public static final int WARI_CUT = 42, WARI_TOBU = 44, WARI_OCHI = 66, WARI_TOME = 11, WARI_AIDA = 44;
    public static final double WARI_HAYASA = 1.35, WARI_SAKI = 24, WARI_HABA = 1.5;
    /** 星縫い: カット・七つの突き（最後だけ、溜める） */
    public static final int NUI_CUT = 46;
    public static final int[] NUI = {60, 76, 90, 101, 111, 120, 142};
    /** 蛇絡み: カット・放つ時・前触れ・届く先 */
    public static final int JA_CUT = 42, JA_MAE = 17;
    public static final int[] JA = {62, 92, 116, 134};
    public static final double JA_SAKI = 15;
    /** 関止め: カット・走り出し・一度の長さ・走る長さ・一tickに進む */
    public static final int SEKI_CUT = 42, SEKI_HAJIME = 58, SEKI_AIDA = 58, SEKI_HASHIRU = 25;
    public static final double SEKI_HAYASA = 1.12;
    /** 橋鳴り: カット・落ちる時・前触れ・懐の広さ・波の速さと先 */
    public static final int NARI_CUT = 42, NARI_MAE = 21;
    public static final int[] NARI = {66, 95, 122, 147};
    public static final double NARI_FUTOKORO = 3.4, NARI_HAYASA = 1.0, NARI_SAKI = 19;
    /** 月落とし: カット・放つ時・狙いが止まる（放つ前）・飛ぶ・広さ */
    public static final int TSU_CUT = 108, TSU_TOME = 11, TSU_TOBU = 3;
    public static final int[] TSU = {136, 166, 192, 216, 238};
    public static final double TSU_HIRO = 2.1;
    /** 七人懸かり: カット・一人目・一人ずつの長さ・跳んで着くまで・当たり */
    public static final int SHI_CUT = 118, SHI_HAJIME = 130, SHI_TOBU = 9, SHI_ATARI = 27;
    public static final int[] SHI_NAGA = {46, 44, 42, 40, 40, 38, 40};
    /** 千貫: カット・拳を合わせられる初め・当たり・届く先と幅 */
    public static final int SEN_CUT = 40, SEN_AU = 58, SEN_ATARI = 68;
    public static final double SEN_SAKI = 24, SEN_HABA = 2.6;
    /** 橋桁: カット・打ち下ろし・一回し・転がす・転がる速さと先 */
    public static final int KETA_CUT = 58, KETA_UTSU = 82, KETA_MAWASU = 116, KETA_MAWARU = 14, KETA_NAGERU = 152;
    public static final double KETA_HAYASA = 0.8, KETA_SAKI = 24;

    private final TetsuShibai s;
    private final Yasha self;
    private final RandomSource random;
    private Vec3 from = Vec3.ZERO, center = Vec3.ZERO, line = new Vec3(0, 0, 1), to = Vec3.ZERO;
    /** 技の始めに手にしていた得物（投げる・遠矢で一度手放す） */
    private Dougu moto = Dougu.SUDE;
    private int seikai, machigai, over;
    private boolean broke, atta;
    private final boolean[] takai = new boolean[GACHI.length];
    private final List<Dougu> narabi = new ArrayList<>();
    /** その度に、もう打った者・答えた者 */
    private final List<ServerPlayer> utta = new ArrayList<>();

    TetsuWaza(TetsuShibai s) {
        this.s = s;
        self = s.body();
        random = self.getRandom();
    }

    static boolean is(int move) {
        return move >= ISHI && move <= KETA;
    }

    static boolean big(int move) {
        return move >= GACHIRIN && move <= KETA && move != TOOYA;
    }

    /** 0〜2 */
    private int dan() {
        return Mth.clamp(self.phase(), 1, 3) - 1;
    }

    /** 得物の芸の、繰り返す数。段が進むと一つ増える */
    private int kazu(int n) {
        return self.serious() ? n + 1 : n;
    }

    // ------------------------------------------------------------ 始める

    boolean kaeshi(ServerPlayer foe, Migaru.How how) {
        double d = self.distanceTo(foe);
        begin(d > 8 ? TOBIKOMI : how == Migaru.How.UKE && s.te() == Dougu.SUDE ? NAGE : s.chance(0.3) ? NAGE : ISHI, foe);
        return true;
    }

    boolean ranged(ServerPlayer foe) {
        Dougu d = s.te();
        begin(self.phase() == 2 && !s.nai(Dougu.YUMI) && s.chance(0.45) ? TOOYA : d != Dougu.SUDE && d != Dougu.YUMI && s.chance(0.55) ? NAGEUCHI : TOBIKOMI, foe);
        return true;
    }

    void begin(int move, ServerPlayer foe) {
        self.getNavigation().stop();
        seikai = machigai = over = 0;
        broke = atta = false;
        utta.clear();
        from = self.position();
        center = foe.position();
        moto = s.te();
        s.act(move);
        s.face(foe.position(), 360);
        line = s.way(foe);
        switch (move) {
            case ISHI -> {
                s.clip(s.te() == Dougu.SUDE ? "tetsu_te_migi" : "tetsu_ishizuki");
                s.warn(self, foe, ISHI_ATARI, 0);
            }
            case NAGE -> {
                s.clip("tetsu_nage");
                Midare.warn(self, Beat.Kind.GRAB, NAGE_ATARI);
                s.fx("clash/warn").dir(line).params(NAGE_ATARI, Beat.Kind.GRAB.ordinal()).range(48).send();
                s.sound("hajiki.taiko", 1, 1);
            }
            case NAGEUCHI -> s.clip("tetsu_nageuchi");
            case TOBIKOMI -> s.clip("tetsu_tobikomi");
            case GACHIRIN -> {
                s.clip("tetsu_gachirin");
                s.waza("gachirin", JutsuRank.A, GACHI_CUT);
                hanareru(foe, 5.5);
                for (int i = 0; i < takai.length; i++) takai[i] = i >= 2 && takai[i - 1] == takai[i - 2] ? !takai[i - 1] : random.nextBoolean();
            }
            case HASHIWARI -> {
                s.clip("tetsu_hashiwari");
                s.waza("hashiwari", JutsuRank.A, WARI_CUT);
                hanareru(foe, 9);
            }
            case HOSHINUI -> {
                s.clip("tetsu_hoshinui");
                s.waza("hoshinui", JutsuRank.A, NUI_CUT);
                hanareru(foe, 4.8);
            }
            case JAGARAMI -> {
                s.clip("tetsu_jagarami");
                s.waza("jagarami", JutsuRank.A, JA_CUT);
                hanareru(foe, 9.5);
            }
            case SEKIDOME -> {
                s.clip("tetsu_sekidome");
                s.waza("sekidome", JutsuRank.A, SEKI_CUT);
                hashizume(foe);
            }
            case HASHINARI -> {
                s.clip("tetsu_hashinari");
                s.waza("hashinari", JutsuRank.A, NARI_CUT);
                hanareru(foe, 9);
            }
            case TSUKI -> {
                s.motsu(Dougu.YUMI);
                s.clip("tetsu_tsukiotoshi");
                s.waza("tsukiotoshi", JutsuRank.S, TSU_CUT);
                hashira(foe);
            }
            case SHICHININ -> {
                s.motsu(Dougu.SUDE);
                s.clip("tetsu_shichinin");
                s.waza("shichinin", JutsuRank.S, SHI_CUT);
                hanareru(foe, 10);
                narabi.clear();
                for (int i = 0; i < Dougu.KAZU; i++) narabi.add(Dougu.at(i));
                Collections.shuffle(narabi, new java.util.Random(random.nextLong()));
                s.fx("yasha/tetsu/shichinin").pos(s.floor(self.home())).dir(s.jiku()).params(SHI_HAJIME).send();
            }
            case SENGAN -> {
                s.clip("tetsu_sengan");
                s.waza("sengan", JutsuRank.A, SEN_CUT);
                hanareru(foe, 7);
            }
            case TOOYA -> {
                s.motsu(Dougu.YUMI);
                s.clip("tetsu_yumi_hanatsu");
            }
            case KETA -> {
                s.clip("tetsu_keta");
                s.waza("hashigeta", JutsuRank.A, KETA_CUT);
                hanareru(foe, 8);
            }
            default -> { }
        }
    }

    /** カットの間に、相手から r だけ離れた所へ立つ。橋から出ない */
    private void hanareru(ServerPlayer foe, double r) {
        Vec3 w = s.way(center, self.position());
        for (float a : new float[] {0, 0.6F, -0.6F, 1.3F, -1.3F, 2.2F, -2.2F}) {
            Vec3 p = s.stand(center.add(w.yRot(a).scale(r)));
            if (p == null || !hashiNoUe(p, 1.5)) continue;
            self.teleportTo(p.x, p.y, p.z);
            break;
        }
        s.face(center, 360);
        from = self.position();
        line = s.way(from, center);
    }

    private boolean hashiNoUe(Vec3 p, double fuchi) {
        Vec3 j = s.jiku();
        return Math.abs(Hashi.yoko(p, self.home(), j)) < Hashi.HABA - fuchi && Math.abs(Hashi.saki(p, self.home(), j)) < 20;
    }

    /** 橋の上の点に収める */
    private Vec3 osameru(Vec3 p, double fuchi) {
        Vec3 j = s.jiku(), h = self.home();
        double f = Mth.clamp(Hashi.saki(p, h, j), -19, 19), r = Mth.clamp(Hashi.yoko(p, h, j), -Hashi.HABA + fuchi, Hashi.HABA - fuchi);
        return s.floor(h.add(j.scale(f)).add(Hashi.migi(j).scale(r)));
    }

    /** 関止め: 橋の端に寄って、相手へ向けて刺股を寝かせる */
    private void hashizume(ServerPlayer foe) {
        Vec3 j = s.jiku(), h = self.home();
        double f = Hashi.saki(center, h, j);
        int d = Hashi.saki(self.position(), h, j) >= f ? -1 : 1;
        line = j.scale(d);
        Vec3 p = s.stand(h.add(j.scale(Mth.clamp(f - d * 13, -18, 18))));
        if (p != null) self.teleportTo(p.x, p.y, p.z);
        from = self.position();
        s.face(from.add(line.scale(10)), 360);
    }

    /** 月落とし: 欄干の柱の頭に立つ */
    private void hashira(ServerPlayer foe) {
        Vec3 j = s.jiku(), h = self.home();
        int d = Hashi.saki(center, h, j) > 0 ? -1 : 1;
        from = s.floor(h.add(j.scale(d * 17)).add(Hashi.migi(j).scale((random.nextBoolean() ? 1 : -1) * Hashi.HABA))).add(0, Hashi.HASHIRA, 0);
        self.setNoGravity(true);
        self.teleportTo(from.x, from.y, from.z);
        s.face(center, 360);
    }

    void cancel() {
        self.setNoGravity(false);
        utta.clear();
        if (moto != Dougu.SUDE && s.te() == Dougu.SUDE && self.move() == NAGEUCHI) s.motsu(moto);
    }

    // ------------------------------------------------------------ 毎tick

    void tick(ServerPlayer foe) {
        int t = s.time();
        switch (self.move()) {
            case ISHI -> ishi(foe, t);
            case NAGE -> nage(foe, t);
            case NAGEUCHI -> nageuchi(foe, t);
            case TOBIKOMI -> tobikomi(foe, t);
            case GACHIRIN -> gachirin(foe, t);
            case HASHIWARI -> hashiwari(foe, t);
            case HOSHINUI -> hoshinui(foe, t);
            case JAGARAMI -> jagarami(foe, t);
            case SEKIDOME -> sekidome(foe, t);
            case HASHINARI -> hashinari(foe, t);
            case TSUKI -> tsuki(foe, t);
            case SHICHININ -> shichinin(foe, t);
            case SENGAN -> sengan(foe, t);
            case TOOYA -> tooya(foe, t);
            case KETA -> keta(foe, t);
            default -> { }
        }
    }

    /** 技を出し切った後には、必ず隙がある */
    boolean open() {
        int t = s.time();
        return switch (self.move()) {
            case ISHI -> t > ISHI_ATARI + 5;
            case NAGE -> t > NAGE_ATARI + 5;
            case NAGEUCHI -> t > NU_HANATSU && t < NU_HIKU;
            case TOBIKOMI -> t > TOBI_OCHI + 3;
            case SENGAN -> t > SEN_ATARI + 6;
            default -> over > 0 && t > over;
        };
    }

    float hurt(DamageSource source, float amount) {
        int t = s.time();
        if (self.move() == SENGAN && t >= SEN_AU && t <= SEN_ATARI + 1 && !atta && source.getEntity() instanceof ServerPlayer p) {
            awaseru(p);
            return amount * 1.5F;
        }
        return big(self.move()) && !open() ? amount * 0.4F : amount;
    }

    /** 技の締め。mu=1 なら、答えられなかった一度があった。すべて正しければ、その場で折れる */
    private boolean kotae(ServerPlayer foe, int kazu) {
        if (machigai == 0 && seikai >= kazu) return s.kakeru(TetsuShibai.ORERU_KAZU, foe);
        return seikai > 0 && s.kakeru(Math.min(5, seikai * 2 - machigai), foe);
    }

    // ------------------------------------------------------------ 返し

    private void ishi(ServerPlayer foe, int t) {
        if (t < 6) s.face(foe.position(), 18);
        if (t == ISHI_ATARI) broke = s.cut(self, 0.7, 4.4, 0.4, 0.1, Hit.Style.HEAVY);
        if (t >= 32) s.back(22);
    }

    /** 掴んで、欄干の方へ放る。瞬歩でだけ抜けられる */
    private void nage(ServerPlayer foe, int t) {
        if (t < NAGE_ATARI - 3) s.face(foe.position(), 16);
        if (t > 4 && t < NAGE_ATARI && self.distanceTo(foe) > 2.6) s.stride(0.26);
        if (t == NAGE_ATARI) for (ServerPlayer p : s.foes()) {
            Vec3 d = p.position().subtract(self.position());
            if (d.horizontalDistance() > 3.8 || Math.abs(d.y) > 2 || s.front(d) < 0.3) continue;
            if (TetsuShibai.shunpo(p)) {
                s.kakeru(1, p);
                continue;
            }
            Vec3 w = d.multiply(1, 0, 1).normalize();
            s.hit(1.2).from(self.position()).unblockable().dir(w).style(Hit.Style.HEAVY).knockback(1.5).launch(0.62).stagger(16).apply(p);
            s.fx("yasha/tetsu/nageta").target(p).send();
        }
        if (t >= 44) s.back(24);
    }

    // ------------------------------------------------------------ 遠間

    /** 縄の付いた得物を投げる。弾けば手元へ弾き返る。かわしても、縄を引けば後ろから戻ってくる */
    private void nageuchi(ServerPlayer foe, int t) {
        if (t < NU_HANATSU) s.face(foe.position(), 16);
        if (t == NU_HANATSU) {
            from = self.position().add(0, 2.2, 0);
            Vec3 w = s.way(foe);
            to = s.floor(foe.position().add(s.hayasa().scale(NU_TOBU * 0.5)).add(w.scale(1.6)));
            line = s.way(from, to);
            s.fx("yasha/tetsu/nageuchi").pos(from).target(to).params(moto.ordinal(), NU_TOBU, NU_HIKU - t, NU_MODORU).send();
            s.motsu(Dougu.SUDE);
        }
        if (t == NU_HANATSU + NU_TOBU) {
            s.soundAt(to, "yasha.tetsu.ita", 1, 1.1F);
            for (ServerPlayer p : s.foes()) if (Hashi.hedatari(p.position(), from, to) < 1.25 && Math.abs(p.getY() - to.y) < 2.4) s.hit(1.1).from(from).style(Hit.Style.SLASH).knockback(0.6).launch(0.2).then((w, r) -> broke |= r.guard() == Guard.Result.PARRIED).apply(p);
            if (broke) {
                s.fx("yasha/tetsu/hajikareta").pos(to.add(0, 1.2, 0)).send();
                over = t;
            }
        }
        if (broke && t == over + NU_MODORU) {
            s.motsu(moto);
            if (s.kakeru(3, foe)) return;
        }
        if (!broke && t == NU_HIKU - 10) s.sound("yasha.tetsu.nawa", 1, 1);
        if (!broke && t > NU_HIKU && t <= NU_HIKU + NU_MODORU) {
            Vec3 a = to.lerp(self.position(), (t - NU_HIKU - 1F) / NU_MODORU), b = to.lerp(self.position(), (t - NU_HIKU) / (float) NU_MODORU);
            for (ServerPlayer p : s.foes()) if (Hashi.hedatari(p.position(), a, b) < 1.0 && s.uki(p) < 1.6) s.hit(0.8).from(a).dir(line.scale(-1)).style(Hit.Style.SLASH).knockback(0.4).every("tetsu_modori", 30).apply(p);
        }
        if (!broke && t == NU_HIKU + NU_MODORU) s.motsu(moto);
        if (t >= (broke ? over + 30 : NU_HIKU + 24)) s.back(24);
    }

    /** 月を背に跳び上がり、相手の上へ落ちる */
    private void tobikomi(ServerPlayer foe, int t) {
        if (t < TOBI_DERU) s.face(foe.position(), 14);
        if (t == TOBI_DERU) {
            from = self.position();
            self.setNoGravity(true);
            s.fx("yasha/tetsu/fumikiri").pos(from).send();
        }
        if (t >= TOBI_DERU && t <= TOBI_TOME) to = osameru(foe.position(), 1);
        if (t == TOBI_TOME) s.fx("yasha/tetsu/kage").pos(to).params(TOBI_OCHI - t, (float) TOBI_HIRO).send();
        if (t > TOBI_DERU && t <= TOBI_OCHI) s.slide(from, to, (t - TOBI_DERU) / (float) (TOBI_OCHI - TOBI_DERU), 7);
        if (t == TOBI_OCHI) {
            self.setNoGravity(false);
            s.fx("yasha/tetsu/chakuchi").pos(to).params((float) TOBI_HIRO).send();
            for (ServerPlayer p : s.foes()) {
                double d = p.position().subtract(to).horizontalDistance();
                if (d > TOBI_HIRO || s.uki(p) > 0.45 && d > 1.4) continue;
                s.hit(d < 1.8 ? 1.6 : 1.0).from(to).style(Hit.Style.HEAVY).knockback(0.7).launch(0.45).apply(p);
            }
        }
        if (t >= 72) s.back(24);
    }

    // ------------------------------------------------------------ 薙刀・月輪薙ぎ

    /** 薙ぐたびに、月の輪が広がる。高い輪は伏せ、低い輪は跳ぶ */
    private void gachirin(ServerPlayer foe, int t) {
        int n = kazu(4);
        for (int i = 0; i < n; i++) {
            if (t == GACHI[i] - GACHI_MAE) {
                s.clip(takai[i] ? "tetsu_gachi_ue" : "tetsu_gachi_shita");
                s.fx("yasha/tetsu/gachi_mae").params(takai[i] ? 1 : 0, GACHI_MAE).send();
            }
            if (t > GACHI[i] - GACHI_MAE && t < GACHI[i] - 4) s.face(foe.position(), 10);
            if (t == GACHI[i]) {
                from = self.position();
                utta.clear();
                s.fx("yasha/tetsu/gachirin").pos(from).params(takai[i] ? 1 : 0, (float) GACHI_HAYASA, (float) GACHI_SAKI, i).send();
            }
            double r = 1.4 + (t - GACHI[i]) * GACHI_HAYASA;
            if (t < GACHI[i] || r > GACHI_SAKI || i + 1 < n && t >= GACHI[i + 1]) continue;
            for (ServerPlayer p : s.foes()) {
                double d = p.position().subtract(from).horizontalDistance();
                if (utta.contains(p) || Math.abs(d - r) > 0.8 && !(d < 1.4 && t == GACHI[i])) continue;
                utta.add(p);
                boolean ok = takai[i] ? p.isCrouching() || TetsuShibai.suberu(p) || s.uki(p) > 2.3 : s.uki(p) > 0.4;
                kotaeta(p, ok);
                if (!ok) s.hit(1.1).from(from).style(Hit.Style.SLASH).knockback(0.5).launch(takai[i] ? 0.1 : 0.4).apply(p);
            }
        }
        int end = GACHI[n - 1] + 17;
        if (t == end) {
            over = end;
            if (kotae(foe, n)) return;
            s.clip("tetsu_kuzure");
        }
        if (t >= end + 50) s.after(s.between(110, 150));
    }

    private void kotaeta(ServerPlayer p, boolean ok) {
        if (ok) {
            seikai++;
            s.fx("yasha/tetsu/kotae").target(p).send();
        } else machigai++;
    }

    // ------------------------------------------------------------ 鉞・橋割り

    /** 跳んで、真っ向から橋を割る。板が筋になってはね上がって走る。横へ外せば、鉞は抜けなくなる */
    private void hashiwari(ServerPlayer foe, int t) {
        int n = kazu(dan() == 0 ? 2 : 3), k = Mth.clamp((t - WARI_TOBU) / WARI_AIDA, 0, n - 1), u = t - WARI_TOBU - k * WARI_AIDA, ochi = WARI_OCHI - WARI_TOBU;
        if (t < WARI_TOBU) return;
        if (u == 0) {
            if (k > 0) s.clip("tetsu_hashiwari_mata");
            from = self.position();
            self.setNoGravity(true);
            utta.clear();
            s.fx("yasha/tetsu/fumikiri").pos(from).send();
        }
        if (u <= ochi - WARI_TOME) {
            Vec3 w = s.way(from, foe.position());
            to = osameru(foe.position().subtract(w.scale(1.9)), 1);
            line = s.way(to, foe.position());
            s.face(foe.position(), 20);
        }
        if (u == ochi - WARI_TOME) s.fx("yasha/tetsu/wari_kage").pos(to).dir(line).params(WARI_TOME, (float) WARI_SAKI, (float) WARI_HABA).send();
        if (u > 0 && u <= ochi) s.slide(from, to, u / (float) ochi, 6.5);
        if (u == ochi) {
            self.setNoGravity(false);
            s.fx("yasha/tetsu/hashiwari").pos(to).dir(line).params((float) WARI_HAYASA, (float) WARI_SAKI, (float) WARI_HABA).send();
        }
        double run = (u - ochi) * WARI_HAYASA;
        if (u >= ochi && run < WARI_SAKI) for (ServerPlayer p : s.foes()) {
            double f = Hashi.saki(p.position(), to, line);
            if (utta.contains(p) || Math.abs(f - run - 1) > 1.5 || Math.abs(Hashi.yoko(p.position(), to, line)) > WARI_HABA + 0.3 || s.uki(p) > 3.2) continue;
            utta.add(p);
            s.hit(run < 3 ? 1.7 : 1.1).from(p.position().subtract(line.scale(2))).dir(line).style(Hit.Style.HEAVY).knockback(0.4).launch(0.85).guardBreak(1.8F).apply(p);
        }
        if (u == ochi + 14) {
            if (utta.contains(foe)) machigai++;
            else {
                kotaeta(foe, true);
            }
            if (k == n - 1) {
                over = t;
                if (kotae(foe, n)) return;
                s.act(TetsuShibai.NUKENU);
                s.clip("tetsu_nukenu");
            }
        }
    }

    // ------------------------------------------------------------ 槍・星縫い

    /** 七つの突きが、宙に北斗を縫う。受けは貫く。弾いた星だけが、ほどける */
    private void hoshinui(ServerPlayer foe, int t) {
        for (int i = 0; i < NUI.length; i++) {
            int u = t - NUI[i], mae = i == 6 ? 18 : i == 0 ? 12 : 8;
            if (u == -mae) {
                s.warn(self, foe, mae, i == 6 ? 1 : 0);
                s.clip(i == 6 ? "tetsu_nui_tome" : i % 2 == 0 ? "tetsu_nui_a" : "tetsu_nui_b", i == 6 || i == 0 ? 1 : 1.15F);
            }
            if (u >= -mae && u < -2) s.face(foe.position(), 14);
            if (u >= -5 && u < 0 && self.distanceTo(foe) > 3.6) s.stride(0.42);
            if (u != 0) continue;
            line = Vec3.directionFromRotation(0, self.getYRot());
            broke = false;
            for (ServerPlayer p : s.foes()) {
                double f = Hashi.saki(p.position(), self.position(), line);
                if (f < -0.5 || f > 7.6 || Math.abs(Hashi.yoko(p.position(), self.position(), line)) > 1.2 || Math.abs(p.getY() - self.getY()) > 2.4) continue;
                s.hit(i == 6 ? 1.4 : 0.65).from(self.position()).dir(line).style(Hit.Style.SLASH).knockback(i == 6 ? 0.9 : 0.08).guardBreak(-1F).then((w, r) -> broke |= r.guard() == Guard.Result.PARRIED).apply(p);
                if (p == foe) kotaeta(p, broke);
            }
            s.fx("yasha/tetsu/hoshi").pos(self.position().add(line.scale(5.4))).dir(line).params(i, broke ? 1 : 0).send();
        }
        int end = NUI[6] + 10;
        if (t == end) {
            over = end;
            if (seikai >= 5 ? s.kakeru(TetsuShibai.ORERU_KAZU, foe) : kotae(foe, 7)) return;
            s.clip("tetsu_kuzure");
        }
        if (t >= end + 46) s.after(s.between(110, 150));
    }

    // ------------------------------------------------------------ 鎖・蛇絡み

    /** 分銅が蛇のように走って絡む。絡まれれば引き寄せられて、蹴られる。瞬歩なら、鎖の間を抜ける */
    private void jagarami(ServerPlayer foe, int t) {
        int n = kazu(3);
        for (int i = 0; i < n; i++) {
            int u = t - JA[i];
            if (u == -JA_MAE) {
                s.clip("tetsu_ja_nage");
                s.fx("yasha/tetsu/ja_mae").target(foe).params(JA_MAE).send();
                Midare.warn(self, Beat.Kind.GRAB, JA_MAE);
                s.sound("yasha.tetsu.kusari_mawasu", 1, 1 + 0.08F * i);
            }
            if (u >= -JA_MAE && u < -3) {
                s.face(foe.position(), 18);
                line = s.way(foe);
            }
            if (u == -4) s.sound("hajiki.taiko", 1, 1.2F);
            if (u == 0) {
                atta = false;
                from = self.position().add(0, 1.8, 0);
                s.fx("yasha/tetsu/ja").pos(from).dir(line).params((float) JA_SAKI, i).send();
            }
            // 三tickの間に届く。その間に瞬歩していれば、抜けた事になる
            if (u >= 0 && u <= 2 && !atta) {
                ServerPlayer hit = null;
                for (ServerPlayer p : s.foes()) {
                    double f = Hashi.saki(p.position(), from, line);
                    if (f < 0 || f > JA_SAKI || Math.abs(Hashi.yoko(p.position(), from, line)) > 1.0 || s.uki(p) > 2.6) continue;
                    if (TetsuShibai.shunpo(p)) {
                        atta = true;
                        kotaeta(p, true);
                        break;
                    }
                    if (u == 2) hit = p;
                }
                if (hit != null) {
                    atta = true;
                    machigai++;
                    s.hit(0.6).from(self.position()).unblockable().style(Hit.Style.LIGHT).pull(self.position().add(line.scale(2.4)), 1.5).effect(NkEffects.BOUND, 16).stagger(20).apply(hit);
                    s.fx("yasha/tetsu/karami").target(hit).params(16).send();
                }
            }
            if (u == 11 && machigai > 0 && self.distanceTo(foe) < 4.2) {
                s.clip("tetsu_te_age");
                s.face(foe.position(), 360);
            }
            if (u == 16 && machigai > 0 && self.distanceTo(foe) < 4.6) s.hit(1.0).from(self.position()).style(Hit.Style.HEAVY).knockback(1.1).launch(0.35).apply(foe);
        }
        int end = JA[n - 1] + 20;
        if (t == end) {
            over = end;
            if (kotae(foe, n)) return;
            s.clip("tetsu_kuzure");
        }
        if (t >= end + 48) s.after(s.between(110, 150));
    }

    // ------------------------------------------------------------ 刺股・関止め

    /** 橋の幅いっぱいを押してくる。滑り込みで下をくぐる。くぐられると勢いが余って、欄干に刺さる */
    private void sekidome(ServerPlayer foe, int t) {
        int n = kazu(dan() == 0 ? 2 : 3);
        for (int i = 0; i < n; i++) {
            int u = t - SEKI_HAJIME - i * SEKI_AIDA;
            if (u == -14) {
                if (i > 0) {
                    s.clip("tetsu_seki_kamae");
                    line = line.scale(-1);
                }
                s.face(self.position().add(line.scale(10)), 360);
                from = self.position();
                utta.clear();
                s.fx("yasha/tetsu/seki_mae").pos(from).dir(line).params(14, (float) (SEKI_HASHIRU * SEKI_HAYASA)).send();
            }
            if (u == 0) {
                s.clip("tetsu_seki_hashiru");
                s.fx("yasha/tetsu/sekidome").dir(line).params(SEKI_HASHIRU, (float) SEKI_HAYASA).send();
            }
            if (u < 0 || u > SEKI_HASHIRU) continue;
            s.stride(SEKI_HAYASA);
            for (ServerPlayer p : s.foes()) {
                double f = Hashi.saki(p.position(), self.position(), line);
                if (utta.contains(p) || f < 0 || f > 3.4 || Math.abs(Hashi.yoko(p.position(), self.position(), line)) > Hashi.HABA + 3) continue;
                boolean ok = TetsuShibai.suberu(p);
                if (!ok && f > 2.3) continue;
                utta.add(p);
                kotaeta(p, ok);
                if (!ok) s.hit(1.3).from(self.position()).dir(line).style(Hit.Style.HEAVY).knockback(1.9).launch(0.3).guardBreak(2F).apply(p);
            }
            if (u == SEKI_HASHIRU) {
                s.clip(i == n - 1 ? "tetsu_seki_sasaru" : "tetsu_seki_tomaru");
                s.fx("yasha/tetsu/seki_tomaru").dir(line).params(i == n - 1 ? 1 : 0).send();
            }
        }
        int end = SEKI_HAJIME + (n - 1) * SEKI_AIDA + SEKI_HASHIRU + 8;
        if (t == end) {
            over = end;
            if (kotae(foe, n)) return;
        }
        if (t >= end + 48) s.after(s.between(110, 150));
    }

    // ------------------------------------------------------------ 金砕棒・橋鳴り

    /** 跳んでは橋を叩く。板が壁になって広がるので、跳んでは越えられない。叩く足元だけが静か */
    private void hashinari(ServerPlayer foe, int t) {
        int n = kazu(dan() == 0 ? 3 : 4) > 4 ? 4 : kazu(dan() == 0 ? 3 : 4);
        for (int i = 0; i < n; i++) {
            int u = t - NARI[i];
            if (u == -NARI_MAE) {
                from = self.position();
                Vec3 w = s.way(foe.position(), from).yRot((s.chance(0.5) ? 1 : -1) * (i == 0 ? 0.2F : 0.9F));
                to = osameru(foe.position().add(w.scale(i == 0 ? 6.5 : 7.5)), 2);
                self.setNoGravity(true);
                utta.clear();
                s.clip("tetsu_nari_tobu");
                s.fx("yasha/tetsu/nari_mae").pos(to).params(NARI_MAE, (float) NARI_FUTOKORO).send();
            }
            if (u > -NARI_MAE && u <= 0) {
                s.slide(from, to, Math.min(1, (u + NARI_MAE) / (float) (NARI_MAE - 1)), 5);
                s.face(foe.position(), 14);
            }
            if (u == 0) {
                self.setNoGravity(false);
                s.fx("yasha/tetsu/hashinari").pos(to).params((float) NARI_FUTOKORO, (float) NARI_HAYASA, (float) NARI_SAKI).send();
                for (ServerPlayer p : s.foes()) if (p.position().subtract(to).horizontalDistance() < NARI_FUTOKORO + 0.4) {
                    utta.add(p);
                    kotaeta(p, true);
                }
            }
            double r = NARI_FUTOKORO + u * NARI_HAYASA;
            if (u < 0 || r > NARI_SAKI) continue;
            for (ServerPlayer p : s.foes()) {
                double d = p.position().subtract(to).horizontalDistance();
                if (utta.contains(p) || Math.abs(d - r) > 0.9 || s.uki(p) > 3.4) continue;
                utta.add(p);
                kotaeta(p, false);
                s.hit(1.3).from(to).style(Hit.Style.HEAVY).knockback(0.5).launch(0.9).guardBreak(1.6F).apply(p);
            }
        }
        int end = NARI[n - 1] + 18;
        if (t == end) {
            over = end;
            if (kotae(foe, n)) return;
            s.clip("tetsu_kuzure");
        }
        if (t >= end + 48) s.after(s.between(110, 150));
    }

    // ------------------------------------------------------------ 弓・月落とし

    /** 一本の矢。{@code u} は放つ時からの tick。狙いが止まった時の勢いの先へ飛ぶので、動きを変えれば当たらない */
    private void ya(ServerPlayer foe, int u, int i, double power) {
        if (u == -TSU_TOME) {
            Vec3 v = s.hayasa(), d = v.scale(TSU_TOME + TSU_TOBU);
            to = s.floor(foe.position().add(d.horizontalDistance() > 7 ? d.normalize().scale(7) : d));
            s.fx("yasha/tetsu/nerai_tome").pos(to).params(TSU_TOME + TSU_TOBU, (float) TSU_HIRO, i).send();
            s.sound("yasha.tetsu.tsuru", 1, 1.2F);
        }
        if (u == 0) {
            s.fx("yasha/tetsu/ya").pos(self.position().add(0, 2.4, 0)).target(to).params(TSU_TOBU, i).send();
            s.sound("yasha.tetsu.hanatsu", 1.2F, 1);
        }
        if (u == TSU_TOBU) {
            boolean hit = false;
            for (ServerPlayer p : s.foes()) {
                if (p.position().subtract(to).horizontalDistance() > TSU_HIRO || s.uki(p) > 3) continue;
                hit |= p == foe;
                s.hit(power).from(to.add(s.way(to, self.position()))).style(Hit.Style.HEAVY).knockback(0.4).launch(0.6).guardBreak(1.6F).apply(p);
            }
            s.fx("yasha/tetsu/ya_sasaru").pos(to).dir(s.way(self.position(), to)).params(i, (float) TSU_HIRO).send();
            kotaeta(foe, !hit);
        }
    }

    /** 月を射落として、闇にする。残った月明かりの筋が、狙いを教える */
    private void tsuki(ServerPlayer foe, int t) {
        int n = TSU.length;
        if (over == 0) {
            self.setPos(from.x, from.y, from.z);
            self.setDeltaMovement(Vec3.ZERO);
            self.fallDistance = 0;
        }
        for (int i = 0; i < n; i++) {
            int u = t - TSU[i];
            if (u == -24) {
                s.clip("tetsu_yumi_hiku");
                s.fx("yasha/tetsu/nerai").target(foe).params(24 - TSU_TOME, i).send();
                s.sound("yasha.tetsu.hiku", 1, 1);
            }
            if (u > -24 && u < 0) s.face(u < -TSU_TOME ? foe.position() : to, 30);
            ya(foe, u, i, 1.3);
        }
        int end = TSU[n - 1] + 16;
        if (t == end) {
            s.fx("yasha/tetsu/tsuki_modoru").send();
            s.clip("tetsu_tobioriru");
            to = osameru(self.position().add(s.way(foe).scale(5)), 3);
            over = end;
            seikai = Math.max(0, seikai);
        }
        if (t > end && t <= end + 14) s.slide(from, to, (t - end) / 14F, 2);
        if (t == end + 15) {
            self.setNoGravity(false);
            s.fx("yasha/tetsu/chakuchi").pos(to).params(2.5F).send();
            // 張り過ぎた弦は、外されるほど傷む
            if (seikai >= 4 ? s.kakeru(TetsuShibai.ORERU_KAZU, foe) : kotae(foe, n)) return;
            s.clip("tetsu_kuzure");
        }
        if (t >= end + 64) s.after(60);
    }

    /** 遠間の一矢 */
    private void tooya(ServerPlayer foe, int t) {
        int h = 36;
        if (t < h - TSU_TOME) s.face(foe.position(), 14);
        if (t == 12) s.fx("yasha/tetsu/nerai").target(foe).params(h - 12 - TSU_TOME, 0).send();
        ya(foe, t - h, 0, 1.0);
        if (t == h + 14) {
            if (seikai > 0 && s.kakeru(2, foe)) return;
            if (moto != Dougu.YUMI) s.motsu(moto);
        }
        if (t >= h + 24) s.back(30);
    }

    // ------------------------------------------------------------ 七人懸かり

    /** 折れた七つを、月の光が継ぐ。持ち主の影が一人ずつ重なって、一打ずつ加勢する。七つの答えの総ざらえ */
    private void shichinin(ServerPlayer foe, int t) {
        int a = SHI_HAJIME;
        for (int k = 0; k < Dougu.KAZU; a += SHI_NAGA[k++]) {
            int u = t - a;
            if (u < 0 || u >= SHI_NAGA[k]) continue;
            hitori(foe, narabi.get(k), u, k);
            return;
        }
        if (t < a) return;
        int u = t - a;
        if (u == 0) {
            over = t;
            self.setNoGravity(false);
            s.motsu(Dougu.SUDE);
            s.clip("tetsu_kuzure");
            s.fx("yasha/tetsu/shichinin_owari").params(seikai).send();
            s.speak(seikai >= 5 ? "migoto" : "tarinu");
        }
        if (u >= (seikai >= 5 ? 96 : 54)) s.after(80);
    }

    /** 一人分。跳んで間合いを取り、{@link #SHI_ATARI} で当たる */
    private void hitori(ServerPlayer foe, Dougu d, int u, int k) {
        if (u == 0) {
            double r = switch (d) {
                case NAGINATA, YARI, MASAKARI -> 4.6;
                case KUSARI -> 7.5;
                case SASUMATA, YUMI -> 11;
                default -> 6.5;
            };
            from = self.position();
            Vec3 w = s.way(foe.position(), from).yRot((k % 2 == 0 ? 1 : -1) * 0.9F);
            if (d == Dougu.SASUMATA) {
                Vec3 j = s.jiku();
                w = j.scale(Hashi.saki(foe.position(), self.home(), j) > 0 ? -1 : 1);
            }
            to = osameru(foe.position().add(w.scale(r)), 1.5);
            utta.clear();
            atta = false;
            takai[0] = random.nextBoolean();
            self.setNoGravity(true);
            s.clip("tetsu_shi_tobu");
            s.fx("yasha/tetsu/kaeri").pos(to).target(foe).params(d.ordinal(), k, SHI_ATARI, takai[0] ? 1 : 0).send();
        }
        if (u > 0 && u <= SHI_TOBU) {
            s.slide(from, to, u / (float) SHI_TOBU, 1.6);
            s.face(foe.position(), 60);
        }
        if (u == SHI_TOBU) {
            self.setNoGravity(false);
            s.motsu(d, false, true);
            s.speak("na." + d.nushi);
            s.clip("tetsu_shi_" + (d == Dougu.NAGINATA ? takai[0] ? "naginata_ue" : "naginata_shita" : d.id));
            line = s.way(foe);
        }
        if (u > SHI_TOBU && u < SHI_ATARI - 6) {
            s.face(foe.position(), 14);
            line = s.way(foe);
        }
        int v = u - SHI_ATARI;
        if (v == -8 && d != Dougu.YUMI) s.warn(self, foe, 8, 1);
        switch (d) {
            case NAGINATA -> {
                if (v == 0) {
                    from = self.position();
                    s.fx("yasha/tetsu/gachirin").pos(from).params(takai[0] ? 1 : 0, 1.3F, 9, k).send();
                    boolean ok = takai[0] ? foe.isCrouching() || TetsuShibai.suberu(foe) : s.uki(foe) > 0.35;
                    sabaku(foe, ok || self.distanceTo(foe) > 9, Hit.Style.SLASH);
                }
            }
            case MASAKARI -> {
                if (v == -6) s.fx("yasha/tetsu/wari_kage").pos(self.position().add(line.scale(1.6))).dir(line).params(6, 9, 1.4F).send();
                if (v == 0) {
                    s.fx("yasha/tetsu/hashiwari").pos(self.position().add(line.scale(1.6))).dir(line).params(2.4F, 11, 1.4F).send();
                    sabaku(foe, Math.abs(Hashi.yoko(foe.position(), self.position(), line)) > 1.7, Hit.Style.HEAVY);
                }
            }
            case YARI -> {
                if (v >= -4 && v < 0 && self.distanceTo(foe) > 4) s.stride(0.5);
                if (v == 0) {
                    boolean[] ok = {false};
                    line = Vec3.directionFromRotation(0, self.getYRot());
                    if (self.distanceTo(foe) < 8 && Math.abs(Hashi.yoko(foe.position(), self.position(), line)) < 1.3) s.hit(1.2).from(self.position()).dir(line).style(Hit.Style.SLASH).knockback(0.5).guardBreak(-1F).then((w, r) -> ok[0] = r.guard() == Guard.Result.PARRIED).apply(foe);
                    else ok[0] = true;
                    s.fx("yasha/tetsu/hoshi").pos(self.position().add(line.scale(5.4))).dir(line).params(k, ok[0] ? 1 : 0).send();
                    owari(foe, ok[0]);
                }
            }
            case KUSARI -> {
                if (v == -8) s.fx("yasha/tetsu/ja_mae").target(foe).params(8).send();
                if (v == 0) {
                    from = self.position().add(0, 1.8, 0);
                    s.fx("yasha/tetsu/ja").pos(from).dir(line).params((float) JA_SAKI, k).send();
                }
                if (v >= 0 && v <= 2 && TetsuShibai.shunpo(foe)) atta = true;
                if (v == 2) {
                    boolean ok = atta || Math.abs(Hashi.yoko(foe.position(), self.position(), line)) > 1.1;
                    if (!ok) s.fx("yasha/tetsu/karami").target(foe).params(12).send();
                    sabaku(foe, ok, Hit.Style.HEAVY);
                }
            }
            case SASUMATA -> {
                if (v == -10) s.fx("yasha/tetsu/sekidome").dir(line).params(14, 1.05F).send();
                if (v >= -10 && v <= 4) {
                    s.stride(1.05);
                    double f = Hashi.saki(foe.position(), self.position(), line);
                    if (!atta && f > 0 && f < 2.6) {
                        atta = true;
                        sabaku(foe, TetsuShibai.suberu(foe), Hit.Style.HEAVY);
                    }
                }
                if (v == 5 && !atta) owari(foe, true);
            }
            case KANABOU -> {
                if (v == -16) s.fx("yasha/tetsu/nari_mae").pos(self.position()).params(16, (float) NARI_FUTOKORO).send();
                if (v == 0) {
                    s.fx("yasha/tetsu/hashinari").pos(self.position()).params((float) NARI_FUTOKORO, 1.6F, 15).send();
                    double r = self.distanceTo(foe);
                    sabaku(foe, r < NARI_FUTOKORO + 0.5 || r > 16, Hit.Style.HEAVY);
                }
            }
            case YUMI -> {
                if (v == -TSU_TOME - 5) s.fx("yasha/tetsu/nerai").target(foe).params(5, k).send();
                int was = seikai + machigai;
                ya(foe, v, k, 1.1);
                if (seikai + machigai != was) s.fx("yasha/tetsu/kudakeru").params(d.ordinal(), k).send();
            }
            default -> { }
        }
        if (v == 7) s.motsu(Dougu.SUDE);
    }

    private void sabaku(ServerPlayer foe, boolean ok, Hit.Style style) {
        if (!ok) s.hit(1.2).from(self.position()).style(style).knockback(0.5).launch(0.35).guardBreak(1.5F).apply(foe);
        owari(foe, ok);
    }

    /** 影の得物は、一打で月の光に砕ける */
    private void owari(ServerPlayer foe, boolean ok) {
        kotaeta(foe, ok);
        s.fx("yasha/tetsu/kudakeru").params(s.te().ordinal(), ok ? 1 : 0).send();
        s.sound("yasha.tetsu.kudakeru", 1, 0.9F + 0.05F * seikai);
    }

    // ------------------------------------------------------------ 素手・千貫

    /** ただの一突き。橋の端まで風が抜ける。当たる間際に打ち込めば、拳と刃が噛み合って、鉄心の方が崩れる */
    private void sengan(ServerPlayer foe, int t) {
        if (t < SEN_ATARI - 9) {
            s.face(foe.position(), 8);
            line = s.way(foe);
        }
        if (t == SEN_CUT) s.fx("yasha/tetsu/sen_tame").params(SEN_ATARI - t, SEN_AU - t).send();
        if (t > SEN_ATARI - 7 && t < SEN_ATARI && self.distanceTo(foe) > 3.4) s.stride(0.5);
        if (atta) return;
        if (t == SEN_ATARI) {
            s.fx("yasha/tetsu/sengan").dir(line).params((float) SEN_SAKI, (float) SEN_HABA).send();
            for (ServerPlayer p : s.foes()) {
                double f = Hashi.saki(p.position(), self.position(), line);
                if (f < -0.5 || f > SEN_SAKI || Math.abs(Hashi.yoko(p.position(), self.position(), line)) > SEN_HABA || Math.abs(p.getY() - self.getY()) > 3.5) continue;
                s.hit(f < 5 ? 2.2 : 1.3).from(self.position()).dir(line).style(Hit.Style.HEAVY).knockback(2.0).launch(0.45).guardBreak(2.4F).apply(p);
            }
        }
        if (t >= 112) s.after(s.between(90, 130));
    }

    /** 拳に、刃を合わせた */
    private void awaseru(ServerPlayer p) {
        atta = true;
        Vec3 at = self.position().lerp(p.position(), 0.5).add(0, 1.6, 0);
        s.fx("yasha/tetsu/awaseru").pos(at).dir(line).target(p).send();
        s.sound("yasha.tetsu.awaseru", 1.3F, 1);
        s.wound(0.03F);
        s.stagger(false);
        s.speak("awaseta");
    }

    // ------------------------------------------------------------ 橋桁

    /** 橋の大木を引き抜いて振る。落ちてくる筋から横へ、一回しは跳び、転がってきたら跳び越える */
    private void keta(ServerPlayer foe, int t) {
        if (t == 1) s.fx("yasha/tetsu/keta").params(KETA_NAGERU).send();
        if (t > KETA_CUT && t < KETA_UTSU - 9) {
            s.face(foe.position(), 12);
            line = s.way(foe);
        }
        if (t == KETA_UTSU - 9) s.fx("yasha/tetsu/wari_kage").pos(self.position()).dir(line).params(9, (float) Hashi.KETA, 1.2F).send();
        if (t == KETA_UTSU) {
            s.fx("yasha/tetsu/keta_utsu").dir(line).params((float) Hashi.KETA).send();
            for (ServerPlayer p : s.foes()) {
                double f = Hashi.saki(p.position(), self.position(), line);
                if (f < -0.5 || f > Hashi.KETA + 0.6 || Math.abs(Hashi.yoko(p.position(), self.position(), line)) > 1.4 || s.uki(p) > 3) continue;
                s.hit(1.7).from(self.position()).style(Hit.Style.HEAVY).knockback(0.4).launch(0.5).guardBreak(2F).apply(p);
            }
        }
        if (t == KETA_MAWASU - 16) {
            s.fx("yasha/tetsu/keta_mae").dir(line).params(16, KETA_MAWARU, (float) Hashi.KETA).send();
            utta.clear();
        }
        // 一回し。桁の先は、向いている方から右回りに走る
        if (t >= KETA_MAWASU && t < KETA_MAWASU + KETA_MAWARU) {
            float u = (t - KETA_MAWASU + 0.5F) / KETA_MAWARU;
            Vec3 k = kakudo(line, u);
            for (ServerPlayer p : s.foes()) {
                Vec3 d = p.position().subtract(self.position());
                if (utta.contains(p) || d.horizontalDistance() > Hashi.KETA + 0.5 || s.uki(p) > 0.55 || Hashi.saki(p.position(), self.position(), k) < 0 || Math.abs(Hashi.yoko(p.position(), self.position(), k)) > 0.5 + d.horizontalDistance() * 0.24) continue;
                utta.add(p);
                s.hit(1.3).from(self.position()).dir(Hashi.migi(k)).style(Hit.Style.HEAVY).knockback(1.2).launch(0.35).guardBreak(1.8F).apply(p);
            }
        }
        if (t > KETA_MAWASU + KETA_MAWARU + 4 && t < KETA_NAGERU - 6) {
            s.face(foe.position(), 14);
            line = s.way(foe);
        }
        if (t == KETA_NAGERU) {
            from = self.position().add(line.scale(1.6));
            utta.clear();
            s.fx("yasha/tetsu/keta_korogaru").pos(from).dir(line).params((float) KETA_HAYASA, (float) KETA_SAKI, (float) Hashi.KETA).send();
        }
        double run = (t - KETA_NAGERU) * KETA_HAYASA;
        if (run >= 0 && run < KETA_SAKI) for (ServerPlayer p : s.foes()) {
            if (utta.contains(p) || Math.abs(Hashi.saki(p.position(), from, line) - run) > 0.85 || Math.abs(Hashi.yoko(p.position(), from, line)) > Hashi.KETA / 2 || s.uki(p) > 0.75) continue;
            utta.add(p);
            s.hit(1.2).from(p.position().subtract(line.scale(2))).dir(line).style(Hit.Style.HEAVY).knockback(1.1).launch(0.5).guardBreak(1.6F).apply(p);
        }
        int end = KETA_NAGERU + 14;
        if (t == end) {
            over = end;
            s.clip("tetsu_kuzure");
        }
        if (t >= end + 54) s.after(s.between(90, 130));
    }

    /** 一回しの、u=0..1 の時の桁の向き */
    public static Vec3 kakudo(Vec3 line, float u) {
        return line.yRot((1 - u * 2) * -Mth.PI * 1.02F);
    }

    /** 相手の目の前から来たことにする（弾けるように） */
    static Vec3 mae(ServerPlayer p) {
        return Enmoku.mae(p);
    }
}
