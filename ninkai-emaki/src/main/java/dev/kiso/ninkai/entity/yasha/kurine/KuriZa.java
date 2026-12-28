package dev.kiso.ninkai.entity.yasha.kurine;

import dev.kiso.ninkai.anim.NkAnim;
import dev.kiso.ninkai.combat.Hit;
import dev.kiso.ninkai.combat.effect.NkEffects;
import dev.kiso.ninkai.entity.yasha.Yasha;
import dev.kiso.ninkai.fx.Fx;
import java.util.ArrayList;
import java.util.List;
import javax.annotation.Nullable;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.phys.Vec3;

/**
 * 繰音の一座。六体の傀儡と、まぎれるための黒衣たちの頭。
 * <ul>
 * <li>荒武者: 担いで、一度止まってから落とす。もう一つは独楽の横薙ぎ
 * <li>花笠: 傘を開いて三度まわりながら寄る
 * <li>白狐: 頭の上を越えて、背から
 * <li>翁: 鈴の輪が地を走る。跳ぶか、振り切る前に糸を切る
 * <li>赤鬼: 跳んで地を打つ。輪がもう一つ
 * <li>茶運び: ゆっくり寄って、茶を差し出し、弾ける
 * </ul>
 * 打ってくる傀儡の糸だけが光る。打っている間に打たれるか、弾かれると糸が切れて崩れる。
 */
final class KuriZa {
    /** 地を走る輪 */
    private record Wa(Vec3 at, int born, double far, double run, double power) {}

    /** 段ごとの顔ぶれ。拍子木が鳴るたびに次へ */
    private static final int[][][] KAO = {
        {{Kugutsu.MUSHA, Kugutsu.HANA}, {Kugutsu.KITSUNE, Kugutsu.OKINA}, {Kugutsu.MUSHA, Kugutsu.KITSUNE}, {Kugutsu.HANA, Kugutsu.OKINA}},
        {{Kugutsu.ONI, Kugutsu.KITSUNE, Kugutsu.OKINA}, {Kugutsu.MUSHA, Kugutsu.HANA, Kugutsu.CHA}, {Kugutsu.ONI, Kugutsu.HANA, Kugutsu.KITSUNE}, {Kugutsu.MUSHA, Kugutsu.OKINA, Kugutsu.CHA}},
        {{Kugutsu.ONI, Kugutsu.KITSUNE, Kugutsu.HANA, Kugutsu.CHA}, {Kugutsu.MUSHA, Kugutsu.ONI, Kugutsu.OKINA, Kugutsu.KITSUNE}, {Kugutsu.MUSHA, Kugutsu.HANA, Kugutsu.KITSUNE, Kugutsu.CHA}}};
    /** 崩れてから掛け直されるまで（段ごと）・打ちの合間 */
    private static final int[] NEMURI = {190, 160, 130}, AIDA = {40, 30, 24};
    /** 黒衣の輪の広さと、まぎれている長さ */
    static final double KURO_WA = 8.2;

    private final KuriShibai s;
    private final Yasha self;
    private final RandomSource random;
    final Kugutsu[] za = new Kugutsu[6];
    final List<Kugutsu> kuro = new ArrayList<>();
    private final List<Wa> wa = new ArrayList<>();
    /** 舞台に出ている顔ぶれの印 */
    private int deru, kao = -1, ma = 50, last = -1, now;
    /** 黒衣の輪の回り（度）と、本人の番 */
    private float mawari;
    private int banme;

    KuriZa(KuriShibai s) {
        this.s = s;
        self = s.body();
        random = self.getRandom();
    }

    private int phase() {
        return Mth.clamp(self.phase(), 1, 3) - 1;
    }

    // ------------------------------------------------------------ 出入り

    /** その傀儡。居なければ天の上に用意する */
    Kugutsu get(int i) {
        if (za[i] == null || za[i].isRemoved()) {
            za[i] = Kugutsu.summon(self, i, self.position().add(0, Kugutsu.SORA, 0));
            za[i].setItemSlot(EquipmentSlot.MAINHAND, Kugutsu.held(i));
        }
        return za[i];
    }

    boolean out(int i) {
        return (deru >> i & 1) != 0;
    }

    /** 糸に吊られて、at へ降りてくる */
    void enter(int i, Vec3 at, int dur) {
        Kugutsu k = get(i);
        deru |= 1 << i;
        k.kizu = 0;
        Vec3 g = s.floor(at);
        k.setPos(g.add(0, Kugutsu.SORA, 0));
        k.carry(g.add(0, Kugutsu.SORA, 0), g, 0, dur);
        k.mode(Kugutsu.ORIRU, dur);
        NkAnim.play(k, "kugutsu_okiru", 24F / Math.max(12, dur));
    }

    /** 天へ吊り上がって消える */
    void exit(int i) {
        deru &= ~(1 << i);
        Kugutsu k = za[i];
        if (k == null || k.isRemoved() || k.mode() == Kugutsu.KAKURE || k.mode() == Kugutsu.NOBORU) return;
        k.teru(0);
        k.carry(k.position(), k.position().add(0, Kugutsu.SORA, 0), 0, 18);
        k.mode(Kugutsu.NOBORU, 18);
        NkAnim.play(k, "kugutsu_tatsu");
    }

    void exitAll() {
        for (int i = 0; i < 6; i++) exit(i);
        wa.clear();
    }

    /** 次の顔ぶれへ。残る者はそのまま、去る者は天へ、来る者は天から */
    void change(ServerPlayer foe) {
        int[][] l = KAO[phase()];
        kao = (kao + 1) % l.length;
        int want = 0;
        for (int i : l[kao]) want |= 1 << i;
        for (int i = 0; i < 6; i++) if (out(i) && (want >> i & 1) == 0) exit(i);
        int n = 0;
        for (int i : l[kao]) if (!out(i)) enter(i, slot(foe, n++, l[kao].length), 20 + 5 * n);
        ma = 50;
    }

    /** 段が変わった。顔ぶれは初めから */
    void phase(int n) {
        kao = -1;
    }

    void dismiss() {
        for (Kugutsu k : za) if (k != null) k.discard();
        kuro.forEach(Kugutsu::discard);
        kuro.clear();
    }

    /** 舞台の上で、糸の付いている者がひとりでも居るか */
    boolean standing() {
        for (int i = 0; i < 6; i++) if (out(i) && za[i] != null && za[i].mode() != Kugutsu.KUZURE) return true;
        return false;
    }

    /** いま糸で動かせる一体。居なければ null */
    @Nullable
    Kugutsu ready() {
        List<Kugutsu> l = new ArrayList<>();
        for (int i = 0; i < 6; i++) if (out(i) && za[i] != null && za[i].mode() == Kugutsu.TSURI) l.add(za[i]);
        return l.isEmpty() ? null : l.get(random.nextInt(l.size()));
    }

    // ------------------------------------------------------------ 毎tick

    /** attack=打たせてよい */
    void tick(ServerPlayer foe, boolean attack) {
        now++;
        int busy = 0;
        for (int i = 0; i < 6; i++) {
            Kugutsu k = za[i];
            if (k == null || k.isRemoved()) continue;
            step(k, foe, i);
            if (k.mode() == Kugutsu.WAZA) busy++;
        }
        ripple();
        if (!attack || busy >= (phase() == 2 ? 2 : 1) || --ma > 0) return;
        List<Kugutsu> l = new ArrayList<>();
        for (int i = 0; i < 6; i++) if (out(i) && za[i] != null && za[i].mode() == Kugutsu.TSURI && za[i].distanceTo(foe) < 13) l.add(za[i]);
        if (l.size() > 1) l.removeIf(k -> k.kata() == last);
        if (l.isEmpty()) return;
        Kugutsu k = l.get(random.nextInt(l.size()));
        last = k.kata();
        play(k, random.nextInt(2));
        ma = between(AIDA[phase()], AIDA[phase()] + 16) * (self.serious() ? 3 : 4) / 4;
    }

    /** 打ち始める */
    void play(Kugutsu k, int n) {
        k.waza = n;
        k.t = 0;
        k.start = k.position();
        k.mode(Kugutsu.WAZA, 60);
        k.teru(switch (k.kata()) {
            case Kugutsu.HANA -> 54;
            case Kugutsu.OKINA -> 60;
            case Kugutsu.ONI -> 32;
            case Kugutsu.CHA -> 110;
            default -> 27;
        });
        s.soundAt(k.position().add(0, 2.4, 0), "yasha.kuri.itohari", 0.9F, 0.9F + 0.2F * random.nextFloat());
    }

    private void step(Kugutsu k, ServerPlayer foe, int i) {
        int age = (int) k.age(0);
        switch (k.mode()) {
            case Kugutsu.ORIRU -> {
                k.turnTo(foe.position(), 20);
                if (age >= k.dur()) rest(k);
            }
            case Kugutsu.NOBORU -> {
                if (age >= k.dur()) k.mode(Kugutsu.KAKURE, 1);
            }
            case Kugutsu.OKIRU -> {
                if (age >= 24) rest(k);
            }
            case Kugutsu.KUZURE -> {
                if (--k.wait <= 0 && out(i)) {
                    k.kizu = 0;
                    k.mode(Kugutsu.OKIRU, 24);
                    NkAnim.play(k, "kugutsu_okiru");
                }
            }
            case Kugutsu.FURIKO -> {
                if (age >= k.dur()) {
                    Vec3 p = k.position(), g = s.floor(p);
                    k.carry(p, g, 0, 6);
                    rest(k);
                }
            }
            case Kugutsu.TSURI -> wander(k, foe, i);
            case Kugutsu.WAZA -> {
                k.t++;
                waza(k, foe);
            }
            default -> { }
        }
    }

    void rest(Kugutsu k) {
        k.mode(Kugutsu.TSURI, 1);
        k.teru(0);
    }

    /** 出番を待つ所。相手を囲む輪の上で、繰音と反対の側を空けない */
    private Vec3 slot(ServerPlayer foe, int n, int of) {
        Vec3 d = s.way(foe.position(), self.position());
        float a = (n - (of - 1) / 2F) * (of > 3 ? 1.05F : 1.25F);
        return foe.position().add(d.yRot(a).scale(5.0 + 0.7 * (n % 2)));
    }

    private void wander(Kugutsu k, ServerPlayer foe, int i) {
        k.turnTo(foe.position(), 9);
        if (k.michi(0) != null) return;
        int n = Integer.bitCount(deru & (1 << i) - 1), of = Integer.bitCount(deru);
        Vec3 want = slot(foe, n, of), d = want.subtract(k.position()).multiply(1, 0, 1);
        double far = d.horizontalDistance();
        if (far > 7.5) {
            k.carry(k.position(), s.floor(want), 2.6, 15);
            s.soundAt(k.position().add(0, 1, 0), "yasha.kuri.kata", 0.8F, 0.9F);
        } else if (far > 1.2) move(k, d.normalize().scale(Math.min(0.15, far)));
        else if (Math.abs(s.floor(k.position()).y - k.getY()) > 0.05) k.setPos(s.floor(k.position()));
    }

    private void move(Kugutsu k, Vec3 v) {
        Vec3 g = s.floor(k.position().add(v));
        k.setPos(g.x, Mth.lerp(0.5, k.getY(), g.y), g.z);
    }

    /** 相手へ寄る。near より近ければ止まる */
    private void close(Kugutsu k, ServerPlayer foe, double step, double near) {
        double d = k.distanceTo(foe);
        if (d > near) move(k, s.way(k.position(), foe.position()).scale(Math.min(step, d - near)));
    }

    // ------------------------------------------------------------ 六体の打ち

    private void waza(Kugutsu k, ServerPlayer foe) {
        int t = k.t;
        switch (k.kata()) {
            case Kugutsu.MUSHA -> {
                boolean nagi = k.waza == 1;
                if (t == 1) NkAnim.play(k, nagi ? "musha_nagi" : "musha_oroshi");
                if (t < 14) {
                    k.turnTo(foe.position(), 12);
                    close(k, foe, 0.42, 2.3);
                }
                if (t == 8) s.warn(k, foe, nagi ? 13 : 15, nagi ? 0 : 1);
                if (nagi && t == 21) blow(k, s.cut(k, 1.1, 3.7, -1, 0.1, Hit.Style.SLASH));
                if (!nagi && t == 23) {
                    Fx.on(k, "yasha/kuri/oroshi").pos(k.position().add(ahead(k).scale(2.1))).dir(ahead(k)).range(64).send();
                    blow(k, s.cut(k, 1.5, 3.7, 0.55, 0.1, Hit.Style.HEAVY));
                }
                if (t >= 46) rest(k);
            }
            case Kugutsu.HANA -> {
                if (t == 1) {
                    NkAnim.play(k, "hana_mai");
                    Fx.on(k, "yasha/kuri/hana").params(54).range(64).send();
                }
                if (t < 20) k.turnTo(foe.position(), 10);
                else if (t < 54) close(k, foe, 0.19, 1.2);
                for (int h : new int[] {26, 38, 50}) {
                    if (t == h - 10) s.warn(k, foe, 10, 0);
                    if (t == h) blow(k, s.cut(k, 0.75, 2.8, -1, 0, Hit.Style.SLASH));
                    if (k.mode() != Kugutsu.WAZA) return;
                }
                if (t >= 62) rest(k);
            }
            case Kugutsu.KITSUNE -> {
                if (t == 1) NkAnim.play(k, "kitsune_tobi");
                if (t < 5) k.turnTo(foe.position(), 30);
                if (t == 4) {
                    Vec3 w = s.way(k.position(), foe.position()), to = s.floor(foe.position().add(w.scale(1.9)));
                    k.carry(k.position(), to, 3.7, 17);
                    Fx.on(k, "yasha/kuri/tobi").params(17).range(64).send();
                }
                if (t == 11) s.warn(k, foe, 11, 0);
                if (t > 12 && t < 22) k.turnTo(foe.position(), 40);
                if (t == 22) blow(k, s.cut(k, 1.2, 3.3, 0.1, 0, Hit.Style.SLASH));
                if (t >= 42) rest(k);
            }
            case Kugutsu.OKINA -> {
                if (t == 1) NkAnim.play(k, "okina_suzu");
                k.turnTo(foe.position(), 6);
                for (int n = 0; n < 3; n++) if (t == 16 + 20 * n) ring(k, k.position(), n == 2 ? 13 : 9, 0.52, 0.9);
                if (t >= 78) rest(k);
            }
            case Kugutsu.ONI -> {
                if (t == 1) NkAnim.play(k, "oni_uchi");
                if (t < 18) k.turnTo(foe.position(), 11);
                if (t == 13) s.warn(k, foe, 15, 1);
                if (t == 18) {
                    double d = Math.max(0, Math.min(6, k.distanceTo(foe) - 1.7));
                    k.carry(k.position(), s.floor(k.position().add(ahead(k).scale(d))), 2.0, 10);
                }
                if (t == 28) {
                    Fx.on(k, "yasha/kuri/oni").pos(k.position().add(ahead(k).scale(1.7))).dir(ahead(k)).range(72).send();
                    blow(k, s.cut(k, 1.7, 3.5, 0.3, 0.35, Hit.Style.HEAVY));
                    if (k.mode() != Kugutsu.WAZA) return;
                    ring(k, k.position().add(ahead(k).scale(1.7)), 7.5, 0.6, 0.8);
                }
                if (t >= 54) rest(k);
            }
            default -> cha(k, foe, t);
        }
    }

    /** 茶運び。寄って、差し出して、弾ける */
    private void cha(Kugutsu k, ServerPlayer foe, int t) {
        if (k.waza != 9) {
            if (t == 1) NkAnim.play(k, "cha_hakobu");
            k.turnTo(foe.position(), 7);
            close(k, foe, phase() == 2 ? 0.17 : 0.13, 1.6);
            if (k.distanceTo(foe) > 2.2 && t < 90) return;
            k.waza = 9;
            k.t = 0;
            NkAnim.play(k, "cha_sasu");
            Fx.on(k, "yasha/kuri/fuse").params(26).range(56).send();
            return;
        }
        if (t < 26) return;
        Fx.on(k, "yasha/kuri/hajike").pos(k.position().add(0, 1, 0)).params(3.4F).range(72).send();
        for (ServerPlayer p : s.foes()) if (p.distanceTo(k) < 3.4) s.hit(1.4).via(k).from(k.position()).style(Hit.Style.HEAVY).knockback(0.8).launch(0.4).apply(p);
        fall(k, 220);
    }

    private static Vec3 ahead(Kugutsu k) {
        return Vec3.directionFromRotation(0, k.getYRot());
    }

    /** 弾かれれば、そこで糸が切れる */
    private void blow(Kugutsu k, boolean parried) {
        if (parried && k.mode() == Kugutsu.WAZA) snap(k, null);
    }

    void ring(Kugutsu k, Vec3 at, double far, double run, double power) {
        wa.add(new Wa(at, now, far, run, power));
        Fx.on(k, "yasha/kuri/wa").pos(at).params((float) far, (float) run, k.kata()).range(72).send();
    }

    private void ripple() {
        for (Wa w : wa) {
            double r = 0.8 + (now - w.born) * w.run;
            for (ServerPlayer p : s.foes()) {
                Vec3 d = p.position().subtract(w.at);
                if (Math.abs(d.horizontalDistance() - r) < 0.55 && Math.abs(d.y) < 2 && s.uki(p) < 0.35) s.hit(w.power).from(w.at).dir(d.multiply(1, 0, 1).normalize()).style(Hit.Style.LIGHT).knockback(0.5).launch(0.28).every("kuri_wa", 14).apply(p);
            }
        }
        wa.removeIf(w -> (now - w.born) * w.run > w.far);
    }

    // ------------------------------------------------------------ 糸が切れる

    /** 傀儡が打たれた。打っている間か、四度目なら糸が切れる */
    void struck(Kugutsu k, ServerPlayer by) {
        int m = k.mode();
        if (m == Kugutsu.WAZA || m == Kugutsu.FURIKO || ++k.kizu >= 4) snap(k, by);
        else Fx.on(k, "yasha/kuri/yureru").params(k.kizu).range(48).send();
    }

    /** 糸を切る。返った糸が、繰音の構えも乱す */
    void snap(Kugutsu k, @Nullable ServerPlayer by) {
        boolean cha = k.kata() == Kugutsu.CHA && k.waza == 9;
        fall(k, NEMURI[phase()] + (cha ? 60 : 0));
        s.kire(k, by);
    }

    /** 崩れ落ちる */
    void fall(Kugutsu k, int wait) {
        Vec3 p = k.position(), g = s.floor(p);
        if (p.y - g.y > 0.2) k.carry(p, g, 0, 7);
        else k.drop();
        k.teru(0);
        k.wait = wait;
        k.mode(Kugutsu.KUZURE, 60);
        NkAnim.play(k, "kugutsu_kuzure");
        Fx.on(k, "yasha/kuri/kireru").range(64).send();
    }

    /** 打っている者を、みな手を止めて待たせる */
    void still() {
        for (Kugutsu k : za) if (k != null && k.mode() == Kugutsu.WAZA) {
            NkAnim.play(k, "kugutsu_kamae");
            rest(k);
        }
        wa.clear();
        ma = 40;
    }

    // ------------------------------------------------------------ 黒衣まぎれ

    /** 五人の輪を作り、本人は番目の所へ立つ */
    void hide(ServerPlayer foe) {
        clearKuro(false);
        mawari = random.nextFloat() * 360;
        banme = random.nextInt(5);
        for (int i = 0; i < 5; i++) {
            if (i == banme) continue;
            Kugutsu k = Kugutsu.summon(self, Kugutsu.KURO, kuroAt(foe, i));
            k.mode(Kugutsu.TSURI, 1);
            k.waza = i;
            k.turnTo(foe.position(), 360);
            kuro.add(k);
        }
        Vec3 p = kuroAt(foe, banme);
        self.teleportTo(p.x, p.y, p.z);
    }

    private Vec3 kuroAt(ServerPlayer foe, int i) {
        return s.floor(foe.position().add(new Vec3(0, 0, KURO_WA).yRot((mawari + i * 72) * Mth.DEG_TO_RAD)));
    }

    /** 輪がゆっくり回る。本人も同じ足取りで歩く */
    void kuroTick(ServerPlayer foe) {
        mawari += 0.55F;
        for (Kugutsu k : kuro) {
            k.turnTo(foe.position(), 12);
            Vec3 d = kuroAt(foe, k.waza).subtract(k.position()).multiply(1, 0, 1);
            if (d.horizontalDistance() > 0.05) move(k, d.normalize().scale(Math.min(0.20, d.horizontalDistance())));
        }
        s.face(foe.position(), 12);
        Vec3 d = kuroAt(foe, banme).subtract(self.position()).multiply(1, 0, 1);
        if (d.horizontalDistance() > 0.05) s.drift(d.normalize().scale(Math.min(0.20, d.horizontalDistance())));
        // 本人だけ、指が動いている
        if (now % 40 == 0) NkAnim.play(self, "kuri_ayatsuru");
    }

    /** 違う黒衣を打った。中は空で、糸だけがほどけて絡む */
    void empty(Kugutsu k, ServerPlayer by) {
        Fx.on(k, "yasha/kuri/karappo").target(by).range(64).send();
        s.hit(0.35).via(k).from(k.position()).style(Hit.Style.NONE).knockback(0).effect(NkEffects.BOUND, 24).apply(by);
        kuro.remove(k);
        k.discard();
    }

    void clearKuro(boolean show) {
        for (Kugutsu k : kuro) {
            if (show) Fx.on(k, "yasha/kuri/kemuri").pos(k.position()).range(64).send();
            k.discard();
        }
        kuro.clear();
    }

    private int between(int a, int b) {
        return Mth.nextInt(random, a, b);
    }
}
