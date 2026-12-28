package dev.kiso.ninkai.entity.yasha.tamao;

import dev.kiso.ninkai.combat.Hit;
import dev.kiso.ninkai.entity.yasha.Enmoku;
import dev.kiso.ninkai.entity.yasha.Migaru;
import dev.kiso.ninkai.entity.yasha.Yasha;
import dev.kiso.ninkai.jutsu.JutsuRank;
import dev.kiso.ninkai.mixin.input.ServerFlyingAccess;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import javax.annotation.Nullable;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

/**
 * 玉緒の返しと、遠間の手と、A級・S級の技。時刻の定数は見せる側（{@code client.yasha.tamao}）と分け合う。
 * <ul>
 * <li>返し: 爆竹 煙玉 手筒
 * <li>遠間: 鼠花火 龍勢
 * <li>A級: 乱れ筒 滝仕掛け 尺玉返し
 * <li>S級: 昇り灯籠（二の段の幕開け） 逆さ花火（三の段の幕開け）
 * </ul>
 */
public final class TamaoWaza {
    public static final int BAKU = 10, KEMURI = 11, TEZUTSU = 12, NEZUMI = 13, RYUU = 14, MIDARE = 15, TAKI = 16, SHAKU = 17, NOBORI = 18, SAKASA = 19;

    /** 爆竹: 落とす・鳴りはじめ・鳴り終わり・広さ */
    public static final int BAKU_OTO = 8, BAKU_NARU = 18, BAKU_YAMU = 42;
    public static final double BAKU_HIRO = 2.3;
    /** 煙玉: 消える・真上に出る・影が追うのをやめる・落ちはじめ・着く・広さ・高さ */
    public static final int KEMU_KIE = 6, KEMU_DERU = 15, KEMU_TOME = 27, KEMU_OCHI = 30, KEMU_TSUKU = 37;
    public static final double KEMU_HIRO = 2.7, KEMU_TAKASA = 9;
    /** 手筒: 火を噴く・止む・長さ */
    public static final int TEZU_FUKU = 16, TEZU_YAMU = 44;
    public static final double TEZU_NAGASA = 8.5;
    /** 鼠花火: 一匹目・間・走る長さ */
    public static final int NEZU_HAJIME = 12, NEZU_AIDA = 5, NEZU_NAGA = 96;
    /** 龍勢: 三本の放つ時 */
    public static final int[] RYUU_HANATSU = {14, 24, 34};
    /** 乱れ筒: カット・一度目の筒が並ぶ */
    public static final int MIDA_CUT = 46, MIDA_HAJIME = 52;
    /** 滝仕掛け: カット・一本目が動く */
    public static final int TAKI_CUT = 44, TAKI_HAJIME = 58;
    /** 尺玉返し: カット・投げる・返る長さ・落ちてから割れるまで・落ちてくる長さ（回を追うごとに）・打てる高さ */
    public static final int SHAKU_CUT = 44, SHAKU_NAGE = 54, SHAKU_KAERU = 18, SHAKU_JIRI = 18;
    public static final int[] SHAKU_OCHI = {46, 40, 35, 31, 28, 26};
    public static final double SHAKU_UTSU = 3.6;
    /** 昇り灯籠: カット・灯籠が昇りはじめる・導火線の長さ（昇りはじめから） */
    public static final int NOBO_CUT = 104, NOBO_HAJIME = 70, NOBO_NAGA = 380;
    /** 逆さ花火: カット・連れて行く時・落ちはじめる */
    public static final int SAKA_CUT = 108, SAKA_AGARU = 62;

    private final TamaoShibai s;
    private final Yasha self;
    private final RandomSource random;
    private Vec3 center = Vec3.ZERO, line = new Vec3(0, 0, 1), from = Vec3.ZERO;
    private int seed, over, kazu, okori;
    @Nullable private Tama shaku;
    private final List<Sora.Tsutsu> tsutsu = new ArrayList<>();
    private List<Sora.Taki> taki = List.of();
    /** 揚げ薬や逆さ花火で空にいる者: 落ちても傷まない残り */
    private final Map<UUID, Integer> fuwa = new HashMap<>();
    /** 逆さ花火で、どの層まで抜けたか。-1=もう地に着いた */
    private final Map<UUID, Integer> sou = new HashMap<>();
    private boolean soko;

    TamaoWaza(TamaoShibai s) {
        this.s = s;
        self = s.body();
        random = self.getRandom();
    }

    static boolean is(int move) {
        return move >= BAKU && move <= SAKASA;
    }

    static boolean big(int move) {
        return move >= MIDARE && move <= SAKASA;
    }

    private int phase() {
        return Mth.clamp(self.phase(), 1, 3) - 1;
    }

    // ------------------------------------------------------------ 始める

    boolean kaeshi(ServerPlayer foe, Migaru.How how) {
        begin(switch (how) {
            case MIKIRI, HAJIKI -> s.chance(0.5) ? BAKU : TEZUTSU;
            case HAIGO -> KEMURI;
            default -> s.chance(0.5) ? TEZUTSU : KEMURI;
        }, foe);
        return true;
    }

    void begin(int move, ServerPlayer foe) {
        self.getNavigation().stop();
        over = 0;
        kazu = 0;
        okori = 0;
        shaku = null;
        soko = false;
        tsutsu.clear();
        sou.clear();
        from = self.position();
        center = s.floor(foe.position());
        seed = random.nextInt(4096);
        if (big(move)) {
            s.clear();
            Vec3 c = center.subtract(self.home()).multiply(1, 0, 1);
            if (c.horizontalDistance() > 9) center = s.floor(self.home().add(c.normalize().scale(9)));
        }
        s.act(move);
        s.face(foe.position(), 360);
        line = s.way(foe);
        switch (move) {
            case BAKU -> s.clip("tamao_bakuchiku");
            case KEMURI -> s.clip("tamao_kemuri");
            case TEZUTSU -> {
                s.clip("tamao_tezutsu");
                s.fx("yasha/tama/tezutsu_mae").params(TEZU_FUKU).send();
            }
            case NEZUMI -> s.clip("tamao_nezumi");
            case RYUU -> s.clip("tamao_ryuu");
            case MIDARE -> {
                s.clip("tamao_midare");
                s.waza("midare", JutsuRank.A, MIDA_CUT);
                hanareru(9, 7.5);
            }
            case TAKI -> {
                s.clip("tamao_taki");
                s.waza("taki", JutsuRank.A, TAKI_CUT);
                hanareru(11, 6.5);
                float yaw = (float) (Mth.atan2(-line.x, line.z) * Mth.RAD_TO_DEG);
                taki = Sora.taki(seed, yaw, TAKI_HAJIME);
                s.fx("yasha/tama/taki").pos(center).params(seed, yaw).send();
            }
            case SHAKU -> {
                s.clip("tamao_shaku");
                s.waza("shaku", JutsuRank.A, SHAKU_CUT);
                hanareru(10, 3.2);
            }
            case NOBORI -> {
                s.clip("tamao_nobori");
                s.waza("nobori", JutsuRank.S, NOBO_CUT);
                center = s.floor(self.home());
                hanareru(9.5, 9);
                s.fx("yasha/tama/nobori").pos(center).params(NOBO_HAJIME, NOBO_NAGA).send();
            }
            case SAKASA -> {
                s.clip("tamao_sakasa");
                s.waza("sakasa", JutsuRank.S, SAKA_CUT);
                center = s.floor(self.home());
                s.fx("yasha/tama/sakasa").pos(center).params(seed, SAKA_AGARU, SAKA_CUT).send();
            }
            default -> { }
        }
    }

    /** 大技の前に、真ん中から r だけ離れた、高さ h の空へ移る（カットの間に） */
    private void hanareru(double r, double h) {
        s.takai = false;
        Vec3 w = s.way(center, self.position()), p = center.add(w.scale(r));
        self.teleportTo(p.x, s.ground(p).y + h, p.z);
        s.oku(self.position());
        s.face(center, 360);
        line = s.way(self.position(), center);
    }

    void cancel() {
        tsutsu.clear();
        shaku = null;
        if (self.move() == SAKASA) for (ServerPlayer p : s.foes()) fuwa.put(p.getUUID(), 200);
    }

    /** 芸の外でも続くもの: 空へ上げた者を、落ちた傷から守る */
    void always() {
        if (fuwa.isEmpty()) return;
        for (ServerPlayer p : s.foes()) {
            Integer n = fuwa.get(p.getUUID());
            if (n == null) continue;
            p.fallDistance = 0;
            ((ServerFlyingAccess) p.connection).ninkai$aboveGroundTicks(0);
            if (n <= 0 || n < 150 && p.onGround()) fuwa.remove(p.getUUID());
            else fuwa.put(p.getUUID(), n - 1);
        }
    }

    // ------------------------------------------------------------ 毎tick

    void tick(ServerPlayer foe) {
        int t = s.time();
        switch (self.move()) {
            case BAKU -> baku(foe, t);
            case KEMURI -> kemuri(foe, t);
            case TEZUTSU -> tezutsu(foe, t);
            case NEZUMI -> nezumi(foe, t);
            case RYUU -> ryuu(foe, t);
            case MIDARE -> midare(foe, t);
            case TAKI -> taki(foe, t);
            case SHAKU -> shaku(foe, t);
            case NOBORI -> nobori(foe, t);
            case SAKASA -> sakasa(foe, t);
            default -> { }
        }
    }

    /** 打ち込んでよい時。技を出し切った後には、必ずある */
    boolean open() {
        int t = s.time();
        return switch (self.move()) {
            case BAKU -> t > BAKU_YAMU;
            case KEMURI -> t > KEMU_TSUKU + 3;
            case TEZUTSU -> t > TEZU_YAMU + 2;
            case NEZUMI, RYUU -> t > 44;
            default -> big(self.move()) && over > 0 && t > over;
        };
    }

    float hurt(DamageSource source, float amount) {
        int m = self.move(), t = s.time();
        if (m == KEMURI && t >= KEMU_KIE && t < KEMU_DERU) return 0;
        if (m == SAKASA && over == 0 && source.getEntity() instanceof ServerPlayer p && sou.getOrDefault(p.getUUID(), 0) >= Sora.SOU && !soko) {
            // 空の底で待つ凧へ、真っ逆さまの一撃
            soko = true;
            s.fx("yasha/tama/soko").pos(self.position()).entity(p).send();
            fuwa.put(p.getUUID(), 200);
            s.kizu(TamaoShibai.YABURE);
            return amount * 2.5F;
        }
        if (!big(m) || open()) return amount;
        if (source.getEntity() instanceof LivingEntity by && by.distanceTo(self) < 5) s.kizu(TamaoShibai.KIZU_KIRI);
        return amount * 0.4F;
    }

    /** 大技の後。火薬が尽きて、低い所で一息つく。ここは打ち込める */
    private void iki(int t, int naga, int wait) {
        if (t == over + 1) s.clip("tamao_iki");
        Vec3 p = self.position(), g = s.floor(p);
        s.tobu(new Vec3(p.x, g.y + TamaoShibai.UKI, p.z), 0.5, 0.25);
        if (t < over + naga) return;
        s.after(wait);
        s.agaru(s.between(150, 200));
    }

    // ------------------------------------------------------------ 返し

    /** 足元に爆竹の束。落として、上へ退く */
    private void baku(ServerPlayer foe, int t) {
        if (t < BAKU_OTO) s.face(foe.position(), 20);
        if (t == BAKU_OTO) {
            center = s.floor(foe.position());
            s.fx("yasha/tama/baku").pos(center).params(BAKU_NARU - BAKU_OTO, BAKU_YAMU - BAKU_OTO).send();
        }
        if (t >= BAKU_OTO) {
            Vec3 b = from.subtract(line.scale(3.4));
            s.tobu(new Vec3(b.x, s.floor(b).y + 2.2, b.z), 0.5, 0.35);
        }
        if (t >= BAKU_NARU && t < BAKU_YAMU && t % 6 == 0) for (ServerPlayer p : s.foes()) {
            Vec3 d = p.position().subtract(center);
            if (d.horizontalDistance() < BAKU_HIRO && Math.abs(d.y) < 1.7) s.hit(0.28).from(Enmoku.mae(p)).style(Hit.Style.LIGHT).knockback(0.05).fire(20).apply(p);
        }
        if (t >= BAKU_YAMU + 14) s.back(20);
    }

    /** 煙に消えて、真上から凧ごと落ちる */
    private void kemuri(ServerPlayer foe, int t) {
        if (t == KEMU_KIE) s.fx("yasha/tama/kemuri").pos(self.position()).send();
        if (t >= KEMU_KIE && t < KEMU_TOME) center = s.floor(foe.position());
        if (t == KEMU_DERU) {
            self.teleportTo(center.x, center.y + KEMU_TAKASA, center.z);
            s.clip("tamao_otoshi");
            s.fx("yasha/tama/otoshi").target(foe).params(KEMU_TOME - KEMU_DERU, KEMU_TSUKU - KEMU_DERU, (float) KEMU_HIRO).send();
            s.warn(self, foe, KEMU_TSUKU - KEMU_DERU, 1);
        }
        if (t < KEMU_DERU) {
            s.oku(self.position());
            return;
        }
        double u = Mth.clamp((double) (t - KEMU_OCHI) / (KEMU_TSUKU - KEMU_OCHI), 0, 1);
        if (t <= KEMU_TSUKU) s.oku(new Vec3(center.x, center.y + Mth.lerp(u * u, KEMU_TAKASA, TamaoShibai.UKI), center.z));
        if (t == KEMU_TSUKU) {
            s.fx("yasha/tama/otosu").pos(center).params((float) KEMU_HIRO).send();
            for (ServerPlayer p : s.foes()) {
                Vec3 d = p.position().subtract(center);
                if (d.horizontalDistance() < KEMU_HIRO && Math.abs(d.y) < 2.6) s.hit(1.35).from(Enmoku.mae(p)).style(Hit.Style.HEAVY).knockback(0.6).launch(0.45).apply(p);
            }
        }
        if (t >= KEMU_TSUKU + 34) s.back(26);
    }

    /** 抱えた手筒から、火の粉の柱。勢いで、本人は後ろへ滑る */
    private void tezutsu(ServerPlayer foe, int t) {
        s.face(foe.position(), t < TEZU_FUKU - 3 ? 16 : 2.0F);
        Vec3 f = Vec3.directionFromRotation(0, self.getYRot());
        if (t == TEZU_FUKU) s.fx("yasha/tama/tezutsu").params(TEZU_YAMU - TEZU_FUKU).send();
        if (t >= TEZU_FUKU && t < TEZU_YAMU) {
            Vec3 p = self.position().subtract(f.scale(0.10));
            s.tobu(new Vec3(p.x, s.takai ? p.y : s.floor(p).y + TamaoShibai.UKI, p.z), 0.12, 0.5);
            if ((t - TEZU_FUKU) % 5 == 0) for (ServerPlayer p2 : s.foes()) {
                Vec3 d = p2.position().add(0, 0.9, 0).subtract(self.position().add(0, 1.0, 0));
                if (d.length() > TEZU_NAGASA || Math.abs(d.y) > 2.2 + (s.takai ? 5 : 0) || f.dot(d.multiply(1, 0, 1).normalize()) < 0.92) continue;
                s.hit(0.3).style(Hit.Style.LIGHT).knockback(0.22).fire(60).apply(p2);
            }
        } else s.oku(self.position());
        if (t >= TEZU_YAMU + 16) s.back(24);
    }

    // ------------------------------------------------------------ 遠間

    private void nezumi(ServerPlayer foe, int t) {
        s.face(foe.position(), 12);
        hover(foe);
        int k = t - NEZU_HAJIME;
        if (k >= 0 && k % NEZU_AIDA == 0 && k / NEZU_AIDA < 3 + phase()) {
            Tama n = Tama.put(self, Sora.NEZUMI, self.position().add(line.scale(0.8)));
            n.run = s.way(foe).yRot((float) ((k / NEZU_AIDA - 1) * 0.55));
            n.go(Tama.HASHIRU, NEZU_NAGA, n.position(), n.position());
            s.add(n);
        }
        if (t >= 58) s.back(24);
    }

    private void ryuu(ServerPlayer foe, int t) {
        s.face(foe.position(), 16);
        hover(foe);
        for (int h : RYUU_HANATSU) if (t == h) ya(foe);
        if (t >= 58) s.back(24);
    }

    /** 火矢を一本。相手の行く先へ */
    private void ya(ServerPlayer foe) {
        Vec3 h = self.position().add(s.way(foe).scale(0.7)).add(0, 1.3, 0);
        int d = Mth.clamp((int) (h.distanceTo(foe.position()) / 0.95), 11, 24);
        Vec3 at = foe.position().add(foe.getDeltaMovement().multiply(1, 0, 1).scale(d * 0.55)).add(0, 0.9, 0);
        Tama y = Tama.put(self, Sora.YA, h);
        y.fly(Tama.TOBU, h, at, 0.9, d);
        s.add(y);
        s.fx("yasha/tama/ryuusei").pos(h).dir(at.subtract(h).normalize()).params(d).target(foe).send();
        s.warn(self, foe, d, 0);
    }

    private void hover(ServerPlayer foe) {
        if (s.takai) s.mawaru(foe, 8.5, TamaoShibai.TAKASA, 0.2);
        else {
            Vec3 p = self.position();
            s.tobu(new Vec3(p.x, s.floor(p).y + TamaoShibai.UKI, p.z), 0.3, 0.3);
        }
    }

    // ------------------------------------------------------------ A級

    /** 地に筒が並ぶ。白は揚げ薬で、乗れば空へ。赤は玉。立っている所は、必ず赤になる */
    private void midare(ServerPlayer foe, int t) {
        int u = t - MIDA_HAJIME;
        if (over == 0) {
            s.mawaru(foe, 7.5, 7.6, 0.16);
            s.face(foe.position(), 8);
        }
        if (u >= 0 && u % Sora.TSUTSU_AIDA == 0 && u / Sora.TSUTSU_AIDA < Sora.TSUTSU_DO) {
            int n = u / Sora.TSUTSU_AIDA;
            Vec3 c = s.floor(foe.position()), h = c.subtract(self.home()).multiply(1, 0, 1);
            if (h.horizontalDistance() > 14) c = s.floor(self.home().add(h.normalize().scale(14)));
            tsutsu.addAll(Sora.tsutsu(seed, n, c));
            s.fx("yasha/tama/tsutsu").pos(c).params(seed, n).send();
            s.clip("tamao_sasu");
        }
        for (Sora.Tsutsu k : tsutsu) {
            if (u != k.due()) continue;
            Vec3 at = s.floor(k.at());
            for (ServerPlayer p : s.foes()) {
                double d = p.position().subtract(at).horizontalDistance();
                if (k.shiro()) {
                    if (d > Sora.SHIRO_HIRO || s.uki(p) > 1.3) continue;
                    // 揚げ薬に乗った。空へ
                    p.setDeltaMovement(p.getDeltaMovement().x * 0.4, 1.62, p.getDeltaMovement().z * 0.4);
                    p.hurtMarked = true;
                    fuwa.put(p.getUUID(), 200);
                    s.fx("yasha/tama/agaru").pos(at).target(p).send();
                } else if (d < Sora.AKA_HIRO && s.uki(p) < 3.2 && Math.abs(p.getY() - at.y) < 5)
                    s.hit(1.05).from(at).style(Hit.Style.HEAVY).knockback(0.4).launch(0.6).fire(40).every("yasha_tsutsu", 8).apply(p);
            }
        }
        int end = Sora.TSUTSU_AIDA * (Sora.TSUTSU_DO - 1) + Sora.TSUTSU_AKA + 8;
        if (over == 0 && u >= end) over = t;
        if (over > 0) iki(t, 74, 120);
    }

    /** 火の滝が、場を横切る。縄は低く張られ、上はいつも空いている */
    private void taki(ServerPlayer foe, int t) {
        if (over == 0) {
            s.mawaru(foe, 10, 8.2, 0.18);
            s.face(foe.position(), 8);
        }
        for (Sora.Taki k : taki) {
            double u = (t - k.due()) * Sora.TAKI_HAYASA;
            if (u < 0 || u > Sora.TAKI_TOKU * 2) continue;
            Vec3 f = Vec3.directionFromRotation(0, k.yaw()), r = new Vec3(-f.z, 0, f.x);
            for (ServerPlayer p : s.foes()) {
                Vec3 d = p.position().subtract(center);
                double a = d.dot(f) + Sora.TAKI_TOKU - u;
                if (Math.abs(a) > Sora.TAKI_ATSU || Math.abs(d.dot(r)) > Sora.TAKI_HABA || d.y < -2 || d.y > k.take() - 0.25) continue;
                s.hit(0.95).from(p.position().subtract(f)).style(Hit.Style.HEAVY).knockback(0.5).fire(60).every("yasha_taki", 14).apply(p);
            }
        }
        int end = TAKI_HAJIME + 122 + Sora.TAKI_NAGA + 6;
        if (over == 0 && t >= end) over = t;
        if (over > 0) iki(t, 70, 120);
    }

    /** 尺玉の打ち合い。落ちてくる間に打ち返す。返すたびに速くなり、逃した方の頭で開く */
    private void shaku(ServerPlayer foe, int t) {
        if (over == 0) {
            Vec3 a = foe.position().subtract(s.way(foe).scale(10));
            s.tobu(new Vec3(a.x, s.ground(a).y + 3.2, a.z), 0.22, 0.14);
            s.face(foe.position(), 14);
        }
        if (t == SHAKU_NAGE) {
            shaku = Tama.put(self, Sora.SHAKU, self.position().add(0, 2.2, 0));
            s.add(shaku);
            otosu(foe, 0);
        }
        if (okori > 0 && t == okori) otosu(foe, kazu);
        if (okori > 0 && t == okori - 7) s.clip("tamao_utsu");
        if (over > 0) iki(t, 60, 130);
    }

    /** n 度目。相手の頭の上へ、高い弧で落とす */
    private void otosu(ServerPlayer foe, int n) {
        if (shaku == null) return;
        okori = 0;
        int d = SHAKU_OCHI[Math.min(n, SHAKU_OCHI.length - 1)];
        Vec3 h = self.position().add(0, 1.8, 0), g = s.floor(foe.position().add(foe.getDeltaMovement().multiply(1, 0, 1).scale(6)));
        shaku.fly(Tama.TOBU, h, g.add(0, shaku.futosa(), 0), 7.5, d);
        s.fx("yasha/tama/kage").pos(g).params(d, 2.2F).send();
        s.sound("yasha.tama.utsu", 1, 1 + 0.05F * n);
        s.warn(self, foe, d - 4, 1);
    }

    /** 尺玉・四尺玉が、打たれずに着いた */
    void tsuita(Tama t) {
        if (t.shu() == Sora.YONSHAKU) {
            if (t.mode() == Tama.OCHIRU) s.yonOchita(t);
            else if (t.mode() == Tama.TOBU) t.fly(Tama.MATSU, t.to(), t.to(), 0, 1);
            return;
        }
        if (t.mode() == Tama.OCHIRU) {
            // 昇り灯籠の、間に合わなかった玉
            chiYaku(t);
            return;
        }
        t.go(Tama.JIRI, SHAKU_JIRI, t.to(), t.to());
        s.soundAt(t.position(), "yasha.tama.jiri", 1.2F, 0.7F);
        shaku = null;
        if (self.move() == SHAKU && over == 0) {
            over = s.time() + SHAKU_JIRI + 6;
            s.clip("tamao_warau");
        }
    }

    /** 尺玉が打たれた */
    boolean utareta(Tama t, ServerPlayer by) {
        if (t.shu() == Sora.YONSHAKU) return s.yonUtareta(t, by);
        if (t.mode() == Tama.MATSU) {
            // 昇り灯籠の、天の玉
            if (by.distanceTo(t) > 6) return false;
            s.fx("yasha/tama/kaesu").pos(t.position()).entity(by).params(Sora.SHAKU).send();
            fuwa.put(by.getUUID(), 260);
            t.fly(Tama.KAESU, t.position(), self.position(), 0.6, 13);
            return true;
        }
        if (t.mode() == Tama.TOBU && t.getY() > s.floor(t.position()).y + SHAKU_UTSU + (by.getY() - s.floor(by.position()).y)) return false;
        s.fx("yasha/tama/kaesu").pos(t.position()).entity(by).params(Sora.SHAKU).send();
        shaku = t;
        over = 0;
        t.fly(Tama.KAESU, t.position(), self.position(), 2.4, Math.max(10, SHAKU_KAERU - kazu));
        return true;
    }

    /** 打ち返した尺玉が、玉緒の所へ着いた */
    void kaetta(Tama t) {
        if (self.move() == NOBORI) {
            s.fx("yasha/tama/hana").pos(self.position().add(0, 1, 0)).params(Sora.SHAKU, t.tane(), 1).send();
            s.kesu(t);
            self.setHealth(self.getHealth() - self.getMaxHealth() * 0.05F);
            s.kizu(TamaoShibai.YABURE);
            return;
        }
        if (self.move() == SHAKU && ++kazu < 3 + phase()) {
            // まだまだ。打ち返してくる
            okori = s.time() + 8;
            t.fly(Tama.MATSU, self.position().add(0, 2.0, 0), self.position().add(0, 2.0, 0), 0, 20);
            s.fx("yasha/tama/uketa").pos(self.position().add(0, 1.8, 0)).params(kazu).send();
            return;
        }
        s.fx("yasha/tama/hana").pos(self.position().add(0, 1, 0)).params(Sora.SHAKU, t.tane(), 1).send();
        s.kesu(t);
        self.setHealth(self.getHealth() - self.getMaxHealth() * 0.05F);
        s.kizu(TamaoShibai.YABURE);
    }

    // ------------------------------------------------------------ S級

    /** 灯籠が一斉に昇る。乗って渡り、天の玉の導火線が尽きる前に、上で打つ */
    private void nobori(ServerPlayer foe, int t) {
        int u = t - NOBO_HAJIME;
        if (over == 0) {
            double a = u * 0.012 + seed, h = 8.5 + 2.2 * Math.sin(u * 0.02);
            Vec3 p = center.add(Math.cos(a) * 11.5, h, Math.sin(a) * 11.5);
            if (t > NOBO_CUT) s.tobu(p, 0.36, 0.12);
            else s.oku(self.position());
            s.face(foe.position(), 10);
        }
        if (u == 0) {
            shaku = Tama.put(self, Sora.SHAKU, center.add(0, Sora.TEN, 0));
            shaku.go(Tama.MATSU, NOBO_NAGA, center.add(0, Sora.TEN, 0), center.add(0, Sora.TEN, 0));
            s.add(shaku);
        }
        if (u < 0) return;
        for (ServerPlayer p : s.foes()) {
            if (nottaka(p, u)) fuwa.put(p.getUUID(), 200);
        }
        // 昇ってくる者へ、ときどき火矢
        if (t > NOBO_CUT + 30 && over == 0 && u < NOBO_NAGA - 40 && t % (phase() >= 2 ? 52 : 66) == 0) {
            s.clip("tamao_ryuu_ichi");
            ya(foe);
        }
        if (u == NOBO_NAGA && shaku != null && !shaku.isRemoved() && shaku.mode() == Tama.MATSU) {
            Vec3 at = shaku.position();
            shaku.fly(Tama.OCHIRU, at, center.add(0, 0.7, 0), 0, 14);
            over = t + 40;
        }
        if (over > 0 && t > over) iki(t, 70, 140);
    }

    /** その人は、灯籠に乗っているか */
    private boolean nottaka(ServerPlayer p, double u) {
        for (int i = 0; i < Sora.TOUROU; i++) {
            Vec3 d = p.position().subtract(Sora.tourou(center, i, u));
            if (Math.abs(d.x) < Sora.NORU + 0.4 && Math.abs(d.z) < Sora.NORU + 0.4 && d.y > -0.6 && d.y < 2.4) return true;
        }
        return false;
    }

    /** 天の玉が落ちて、地を焼く。灯籠の上にいれば届かない */
    private void chiYaku(Tama t) {
        s.fx("yasha/tama/chiyaku").pos(center).params(t.tane()).send();
        for (ServerPlayer p : s.foes()) {
            Vec3 d = p.position().subtract(center);
            if (d.horizontalDistance() > 17 || s.uki(p) > 2.6) continue;
            s.hit(1.6).from(center).style(Hit.Style.HEAVY).knockback(0.8).launch(0.5).fire(80).apply(p);
        }
        s.kesu(t);
        shaku = null;
    }

    /** 空高く連れて行かれ、花火を上から見ながら落ちる。花の輪の空いた所を抜け、底で待つ凧へ一撃 */
    private void sakasa(ServerPlayer foe, int t) {
        if (t < SAKA_AGARU) {
            s.oku(self.position().add(0, t > 20 ? 0.10 : 0, 0));
            return;
        }
        if (t == SAKA_AGARU) {
            int i = 0;
            for (ServerPlayer p : s.foes()) {
                double a = i++ * 2.4;
                Vec3 at = center.add(i == 1 ? 0 : Math.cos(a) * 1.6, Sora.TAKASA, i == 1 ? 0 : Math.sin(a) * 1.6);
                p.teleportTo(at.x, at.y, at.z);
                sou.put(p.getUUID(), 0);
                fuwa.put(p.getUUID(), 400);
            }
        }
        if (over == 0) {
            // 凧は先に下りて、空の底で待つ
            double u = Mth.clamp((t - SAKA_CUT) / 60.0, 0, 1);
            Vec3 b = center.add(Math.cos(t * 0.05) * 1.4, Mth.lerp(u, 16, Sora.SOKO), Math.sin(t * 0.05) * 1.4);
            s.oku(b);
            s.face(foe.position(), 12);
        }
        boolean all = true;
        for (ServerPlayer p : s.foes()) {
            Integer k = sou.get(p.getUUID());
            if (k == null || k < 0) continue;
            p.fallDistance = 0;
            ((ServerFlyingAccess) p.connection).ninkai$aboveGroundTicks(0);
            if (t < SAKA_CUT) {
                all = false;
                continue;
            }
            double h = p.getY() - center.y;
            if (k < Sora.SOU && h <= Sora.sou(k)) {
                Vec3 d = p.position().subtract(center.add(Sora.ana(seed, k)));
                boolean ok = d.horizontalDistance() < Sora.ANA + 0.35;
                s.fx("yasha/tama/kuguru").pos(new Vec3(p.getX(), center.y + Sora.sou(k), p.getZ())).target(p).params(k, ok ? 1 : 0).send();
                if (!ok) s.hit(0.5).from(p.position().add(0, -1, 0)).style(Hit.Style.LIGHT).knockback(0).fire(40).apply(p);
                sou.put(p.getUUID(), k + 1);
            }
            if (p.onGround() || h < 0.6) sou.put(p.getUUID(), -1);
            else all = false;
        }
        int end = SAKA_CUT + (int) (Sora.TAKASA / Sora.OCHIRU) + 60;
        if (over == 0 && (all || t >= end)) {
            over = t;
            if (!soko) s.say("oshii", 1);
        }
        if (over > 0) iki(t, 56, 140);
    }
}
