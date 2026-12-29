package dev.kiso.ninkai.client.keshin;

import dev.kiso.ninkai.keshin.Furi;
import dev.kiso.ninkai.keshin.Keshin;
import java.util.EnumMap;
import java.util.Map;

/** 化身ごとの振付帳。立ち姿・三段の舞・裾払い・盾・印・顕現の見得・舞納め */
final class Mai {
    final float[] stand;
    final Map<Furi, Kata> furi = new EnumMap<>(Furi.class);
    /** 盾を構えている間の姿、足を踏んで見得を切るまで（終わり = 踏んだ瞬間 18 tick 前から）、舞納め、立っている間の気まぐれな所作 */
    Kata guard, mie, osame;
    Kata[] shigusa = {};
    /** 面の内から見ている時だけの、腕の置き所。視野の下の隅に持ち物の頭が覗く */
    String eyes = "";
    /** 目の内から見た盾の構え。無ければ三人称と同じ */
    Kata eyesGuard;
    private static final Map<Keshin, Mai> ALL = new EnumMap<>(Keshin.class);

    private Mai(String stand) {
        this.stand = Kata.stand(stand);
    }

    /** 目の内からの置き所を、立ち姿に重ねる */
    void look(float[] goal) {
        if (eyes.isEmpty()) return;
        String[] w = eyes.trim().split("\\s+");
        for (int i = 0; i + 1 < w.length; i += 2) goal[Kata.Ch.valueOf(w[i].toUpperCase(java.util.Locale.ROOT)).ordinal()] = Float.parseFloat(w[i + 1]);
    }

    static Mai of(Keshin k) {
        return ALL.computeIfAbsent(k, q -> switch (q) {
            case CHIHAYA -> chihaya();
            case MIO -> mio();
            case TOONARI -> toonari();
            case IWATO -> iwato();
            case HOKUSHIN -> hokushin();
            default -> hiougi();
        });
    }

    /** 緋扇: 二枚の舞扇。笑う面が、客を見渡すように回る */
    private static Mai hiougi() {
        Mai m = new Mai("y 0.45 rx -2.75 ry 5.55 rz 0.9 ra -12 rb 14 rc 62 ro 1  lx 2.1 ly 6.75 lz 1.35 la 16 lb 8 lc -28 lo 1  mp 4 fi 1");
        m.eyes = "rx -3.8 ry 3.3 rz 2.6 ra 0 rb 50 rc 30  lx 3.8 ly 3.6 lz 2.7 la 0 lb 48 lc -26";
        // 右から左へ、低く薙ぐ。扇は面を立てて風を押す
        Kata nagi = new Kata(20)
            .k(4.6F, "twist -62 lean -8 sway -10 cr 0.2  rx -2.6 ry 6.5 rz -1.5 ra -128 rb 74 rc 0 rd -78 ro 0.55  lx 1.5 ly 5.7 lz 2.3 la 40 lb 20 lc -20 lo 0.25  my 34 mr -14 mp 4 z -0.7 fl 0.05")
            .k(6.4F, "twist -8 lean 22 cr 1.0  rx -1.9 ry 4.2 rz 2.4 ra -48 rb 96 rd -80 ro 1.03  z 2.6 mz 0.25 mr 6 my 8")
            .k(8.2F, "twist 58 lean 26 cr 1.15 sway 8  rx 1.5 ry 3.7 rz 2.3 ra 62 rb 98 rd -80 ro 1  lx 2.7 ly 6.0 lz -1.2 la 118 lb 40 lo 0.5  my -34 mr 14 z 2.9 fl 0.35 x -0.4")
            .k(11.5F, "twist 66 lean 16 cr 0.7  rx 1.9 ry 4.6 rz 1.6 ra 104 rb 84 rd -72  lx 2.7 ly 6.2 lz -1.3 z 2.2 my -40 mr 18 mp -4 fl 0.15");
        m.furi.put(Furi.NAGI, nagi);
        // 返す刀は左の扇。体ごと回り込む
        Kata kaeshi = new Kata(20)
            .k(3.6F, "twist 70 lean 4 sway 12 cr 0.5  lx 2.5 ly 5.9 lz -1.5 la 128 lb 80 rd 0 ld 78 lo 0.6  rx 1.0 ry 5.2 rz 2.2 ra 60 rb 70 ro 0.5  my -38 mr 16 z 1.4")
            .k(5.6F, "twist 6 lean 20 cr 0.9  lx 1.9 ly 4.8 lz 2.4 la 44 lb 88 ld 80 lo 1.03  z 3.0 mz 0.25 my -4 mr -6")
            .k(7.4F, "twist -66 lean 18 cr 0.8 sway -12  lx -1.6 ly 5.1 lz 2.2 la -66 lb 84 ld 80 lo 1  rx -2.8 ry 6.6 rz -0.9 ra -110 rb 30 ro 1  my 36 mr -16 z 3.2 fl 0.45 x 0.3")
            .k(11F, "twist -72 lean 6 cr 0.3  lx -1.9 ly 6.2 lz 1.5 la -104 lb 62 ld 70  rx -2.9 ry 7.2 rz -0.7 z 2.4 my 42 mr -20 mp -8 fl 0.2");
        m.furi.put(Furi.KAESHI, kaeshi);
        // 両の扇を畳んで天へ、開きながら打ち下ろす
        Kata otoshi = new Kata(28)
            .k(5.5F, "twist 0 lean -20 cr -0.5 y 1.3  rx -0.9 ry 9.4 rz -0.5 ra 0 rb -34 rc 14 rd 0 ro 0.10  lx 0.9 ly 9.4 lz -0.5 la 0 lb -34 lc -14 ld 0 lo 0.10  mp -24 mr 0 my 0 z -0.6 fl 0.30")
            .k(8.6F, "lean -26 y 2.2 rx -1.2 ry 9.7 rz -0.9 rb -50 ro 0.9  lx 1.2 ly 9.7 lz -0.9 lb -50 lo 0.9  mp -30 z 0.4 fl 0.55")
            .k(11.0F, "lean 46 cr 1.9 y 0.3  rx -1.35 ry 2.6 rz 3.7 rb 112 rc 6 ro 1.04  lx 1.35 ly 2.6 lz 3.7 lb 112 lc -6 lo 1.04  mp 16 mz 0.4 z 3.0 fl -0.05")
            .k(14.5F, "lean 42 cr 1.7 rx -1.55 ry 2.7 rz 3.6 rb 104 rc 12 lx 1.55 ly 2.7 lz 3.6 lb 104 lc -12 mp -10 mr 10 z 2.8")
            .k(18F, "lean 24 cr 0.9 rx -2.5 ry 4.4 rz 2.4 rb 60 rc 40 lx 2.5 ly 4.6 lz 2.4 lb 60 lc -40 mp 2 mr 20 z 1.4 y 0.45 ro 1 lo 1");
        m.furi.put(Furi.OTOSHI, otoshi);
        // 裾払い: ひと回りして裾で刈る
        Kata suso = new Kata(12)
            .k(0, "yaw 0").k(1, "yaw 20 lean 10 cr 0.5 fl 0.6 rx -2.9 ry 5.0 rz 0.2 rc 84 lx 2.9 ly 5.0 lz 0.2 lc -84")
            .k(5, "yaw 210 lean 14 fl 1.0 mr 12 cr 0.7").k(9, "yaw 360 lean 6 fl 0.7 mr -8 cr 0.4 rx -2.9 ry 5.4 rz 0.4 rc 84 lx 2.9 ly 5.4 lz 0.4 lc -84").k(12, "yaw 360");
        m.furi.put(Furi.SUSO, suso);
        // 袖で印: 扇を閉じ、袖口を胸の前で合わせ、ぱっと開く
        Kata sode = new Kata(16)
            .k(2.4F, "rx -0.35 ry 6.0 rz 2.2 ra 20 rb 6 rc 0 ro 0.04  lx 0.35 ly 6.0 lz 2.2 la -20 lb 6 lc 0 lo 0.04  lean 8 mp 14 mr 0 my 0")
            .k(4.4F, "rx -0.30 ry 6.1 rz 2.3 lx 0.30 ly 6.1 lz 2.3 lean 10 mp 16 cr 0.3")
            .k(6.4F, "rx -2.9 ry 6.8 rz 1.2 rc 58 ro 1.03 lx 2.9 ly 6.8 lz 1.2 lc -58 lo 1.03 lean -8 mp -12 cr -0.1 fl 0.35")
            .k(9F, "rx -2.8 ry 6.5 rz 1.2 rc 60 ro 1 lx 2.8 ly 6.5 lz 1.2 lc -60 lo 1 mp -4");
        m.furi.put(Furi.SODE, sode);
        // 弾く: 扇を鳴らして跳ね返す
        m.furi.put(Furi.HAJIKI, new Kata(12).k(1, "z -1.0 lean -6 mr 10 mp -8 ro 0.86 lo 0.86").k(3, "z 0.5 lean 26 ro 1.04 lo 1.04 mr -6 mp 4"));
        m.guard = new Kata(6).k(3, "x -2.3 z 1.1 lean 20 cr 1.3  rx -1.35 ry 3.0 rz 3.3 ra 14 rb 6 rc 26 rd 0 ro 1  lx 1.35 ly 3.0 lz 3.5 la -14 lb 6 lc -26 ld 0 lo 1  mp 10 mr -8 fl 0.1").keep();
        // 顕現の見得: 0=袖が通った所。扇で面を隠し → 割って現れ → 足を踏む(26) → 首を回して決める
        m.mie = new Kata(60)
            .k(0, "rx -0.7 ry 7.3 rz 1.9 ra 10 rb 0 rc 24 ro 0.05 lx 0.7 ly 7.3 lz 1.9 la -10 lb 0 lc -24 lo 0.05 mp 26 mr 0 cr 0.6 fl 0")
            .k(6, "rx -0.75 ry 7.2 rz 2.0 rc 22 ro 1.0 lx 0.75 ly 7.2 lz 2.0 lc -22 lo 1.0 mp 24 cr 0.8")
            .k(15, "rx -0.8 ry 7.3 rz 2.0 rc 20 ro 1.0 lx 0.8 ly 7.3 lz 2.0 lc -20 lo 1.0 mp 22 cr 0.7 sway 0 lean 0")
            .k(21, "rx -2.2 ry 8.6 rz 0.8 rc 40 ro 1.0 lx 2.2 ly 8.6 lz 0.8 lc -40 lo 1.0 mp -16 cr -0.6 y 1.7 lean -10 fl 0.5")
            .k(26, "rx -3.0 ry 7.2 rz 0.7 ra -10 rb 8 rc 52 ro 1.04 lx 2.4 ly 4.2 lz 2.3 la 20 lb 46 lc -42 lo 1.04 mp 10 mr 0 my 0 cr 1.6 y 0.1 lean 16 fl 0.55 twist -14")
            .k(31, "mp 14 my 26 mr 22 cr 1.4 fl 0.1").k(35, "mp -10 my 10 mr -4").k(39, "mp -6 my -28 mr -22").k(42, "mp 8 my -6 mr -20 cr 1.3 rx -3.0 ry 7.4 lx 2.4 ly 4.2 y 0.2 lean 14 twist -14")
            .k(50, "mp 8 my -4 mr -18 cr 1.2");
        // 舞納め「焔屏風」: 前 46 tick で大技が決まる
        m.osame = new Kata(92).keep()
            .k(6, "yaw 0 rx -0.6 ry 6.2 rz 2.2 rb 10 rc 6 ro 0.04 lx 0.6 ly 6.2 lz 2.2 lb 10 lc -6 lo 0.04 lean 14 mp 22 cr 0.9 mr 0 my 0")
            .k(12, "yaw 30 rx -0.6 ry 6.2 rz 2.2 lx 0.6 ly 6.2 lz 2.2 cr 1.2 lean 16")
            .k(18, "yaw 360 rx -3.0 ry 7.6 rz 0.3 rc 64 ro 1.04 lx 3.0 ly 7.6 lz 0.3 lc -64 lo 1.04 lean -8 cr -0.3 y 1.6 mp -18 fl 0.9")
            .k(30, "yaw 360 rx -3.1 ry 8.2 rz 0.2 rc 58 lx 3.1 ly 8.2 lz 0.2 lc -58 lean -14 y 2.0 mp -14 mr 10 fl 0.45")
            .k(40, "rx -3.1 ry 8.6 rz -0.3 rc 62 lx 3.1 ly 8.6 lz -0.3 lc -62 lean -20 y 2.2 mp -20 mr 14 fl 0.6")
            .k(46, "rx -0.45 ry 5.6 rz 3.1 ra 0 rb 30 rc 4 ro 0.06 lx 0.45 ly 5.6 lz 3.1 lb 30 lc -4 lo 0.06 lean 34 cr 1.4 y 0.3 mp 14 mr 0 fl -0.05")
            .k(58, "rx -0.6 ry 5.5 rz 2.9 rb 24 lx 0.6 ly 5.5 lz 2.9 lb 24 lean 28 cr 1.3 mp 24 mr 0 y 0.4");
        m.shigusa = new Kata[] {
            // 右の扇を畳んで、指し示すように開き直す
            new Kata(46).k(8, "ro 0.05 rx -1.7 ry 6.4 rz 1.9 ra 0 rb 40 rc 10 mr -10 my 12").k(18, "ro 0.05 rx -1.7 ry 6.5 rz 2.0 rb 44 my 14 mr -12").k(23, "ro 1.04 rx -2.9 ry 6.0 rz 1.4 rb 30 rc 62 my -10 mr 12 twist -12").k(36, "ro 1 rx -2.8 ry 5.8 rz 1.2 rc 64 my -14 mr 14"),
            // 左の扇で口元を隠して、忍び笑い
            new Kata(56).k(10, "lx 0.55 ly 6.9 lz 2.1 la -8 lb -4 lc -14 mp 10 mr 12 my 10").k(18, "mp 14 mr 14 mh -0.05").k(21, "mh 0.10 mp 8").k(24, "mh -0.05 mp 14").k(27, "mh 0.10 mp 8").k(30, "mh -0.04 mp 14").k(42, "lx 0.55 ly 6.9 lz 2.1 la -8 lb -4 lc -14 mp 6 mr 10")
        };
        return m;
    }

    /** 北辰: ほとんど動かない。面は人を見ず、水鏡だけが見ている。動く時は、空ごと回る */
    private static Mai hokushin() {
        Mai m = new Mai("y 0.55 rx -2.55 ry 5.6 rz 1.5 ra -16 rb 12 rc 16 rd 20 ro 1  lx 1.9 ly 5.9 lz 2.2 la 10 lb -24 lc 0 lo 1  mp 3 fi 1");
        // 掬う: 右の低みから左へ。口を行く先へ向けて、夜を一杯に
        m.furi.put(Furi.NAGI, new Kata(20)
            .k(4.6F, "twist -64 lean -6 sway -8 cr 0.5  rx -2.6 ry 5.4 rz -1.3 ra -132 rb 92 rc 0 rd -80 ro 0.2  lx 1.5 ly 6.6 lz 2.4 la -20 lb -10 lo 1.1  my 22 mr -8 z -0.7 fl 0.1")
            .k(6.4F, "twist -8 lean 20 cr 1.1  rx -1.9 ry 4.0 rz 2.4 ra -50 rb 100 rd -84 ro 0.8  z 2.4 my 4 mr 0")
            .k(8.4F, "twist 60 lean 22 cr 1.1 sway 6  rx 1.4 ry 4.1 rz 2.4 ra 66 rb 94 rd -70 ro 1  lx 2.7 ly 6.4 lz -1.0 la 100 lb 0 lo 0.8  my -24 mr 8 z 2.7 fl 0.45")
            .k(12F, "twist 66 lean 10 cr 0.5  rx 1.8 ry 5.4 rz 1.7 ra 108 rb 72 rd -30  lx 2.7 ly 6.6 lz -1.1 z 2.0 my -28 mr 10 fl 0.2"));
        // 返す: 柄杓の背で払う。星の筋が逆へ戻る
        m.furi.put(Furi.KAESHI, new Kata(20)
            .k(3.6F, "twist 72 lean 2 sway 10 cr 0.4  rx 1.7 ry 5.9 rz 1.6 ra 122 rb 80 rc 0 rd 84 ro 1  lx 2.7 ly 6.4 lz -1.2 la 90 lb 0 lo 0.8  my -26 mr 8 z 1.2")
            .k(5.6F, "twist 6 lean 18 cr 0.8  rx -0.4 ry 4.9 rz 2.9 ra 22 rb 92 rd 86 z 2.8 my -2")
            .k(7.4F, "twist -62 lean 16 cr 0.7 sway -10  rx -2.7 ry 5.6 rz 1.2 ra -86 rb 84 rd 80 ro 0.3  lx 0.6 ly 6.2 lz 2.7 la -20 lb -10 lo 1.15  my 24 mr -8 z 3.0 fl 0.5")
            .k(11.5F, "twist -66 lean 6 cr 0.3  rx -2.9 ry 7.0 rz 0.1 ra -118 rb 46 rd 40  lx 0.9 ly 6.6 lz 2.5 my 28 mr -10 mp -4 z 2.2 fl 0.25"));
        // 落とす: 天の星まで掬い上げ、そのまま的へ返す
        m.furi.put(Furi.OTOSHI, new Kata(28)
            .k(5.0F, "twist -10 lean -16 y 1.6  rx -0.9 ry 9.0 rz 0.4 ra 0 rb -30 rc 6 rd 0 ro 1  lx 1.1 ly 8.2 lz 1.0 la 0 lb -60 lo 1.2  mp -22 mr 0 my 0 z -0.5 fl 0.4")
            .k(8.6F, "twist 0 lean -24 y 2.4 rx -0.7 ry 9.7 rz -0.5 rb -58 ro 1  lx 0.9 ly 9.0 lz 0.2 lb -80 mp -28 fl 0.7")
            .k(11.0F, "lean 42 cr 1.7 y 0.4  rx -0.9 ry 4.4 rz 3.6 rb 84 rd 0 ro 0.9  lx 1.9 ly 4.2 lz 2.8 lb 20 lo 1  mp 16 z 2.8 fl 0.05")
            .k(12.6F, "lean 44 cr 1.8 rx -0.9 ry 4.2 rz 3.7 rb 92 rd 176 ro 0.1 z 2.9 mp 18")
            .k(16F, "lean 36 cr 1.4 rx -1.1 ry 4.5 rz 3.4 rb 84 rd 170 ro 0 mp 2 mr 0 z 2.5")
            .k(20F, "lean 14 cr 0.7 rx -2.1 ry 5.4 rz 2.0 rb 40 rc 14 rd 60 ro 0.4 lx 2.1 ly 5.6 lz 2.1 lb -16 mp 4 z 1.2 y 0.5"));
        m.furi.put(Furi.SUSO, new Kata(12)
            .k(0, "yaw 0").k(1, "yaw 22 lean 6 cr 0.3 fl 0.7 rx -2.9 ry 5.2 rz 0.2 ra 0 rb 0 rc 84 rd -80 lx 2.8 ly 5.6 lz 0.4 la 60 lb 0 lo 0.8")
            .k(5, "yaw 210 lean 8 fl 1.15 cr 0.4").k(9, "yaw 360 lean 3 fl 0.8 cr 0.2 rx -2.9 ry 5.5 rz 0.4 rc 80 lx 2.8 ly 5.8 lz 0.5").k(12, "yaw 360"));
        // 印: 鏡に柄杓の先を触れる。水の輪が、最後の印
        m.furi.put(Furi.SODE, new Kata(16)
            .k(2.4F, "rx -1.0 ry 7.0 rz 1.7 ra 24 rb 40 rc 0 rd 0 ro 1  lx 0.5 ly 6.0 lz 2.6 la -10 lb -50 lc 0 lo 1.1  lean 6 mp 14 mr 0 my 0")
            .k(4.4F, "rx -0.9 ry 7.1 rz 1.9 ra 26 rb 62 lx 0.4 ly 6.0 lz 2.7 lb -64 lean 8 mp 18 cr 0.2")
            .k(6.6F, "rx -2.6 ry 7.0 rz 1.0 ra -30 rb 0 rc 34 lx 2.4 ly 7.0 lz 1.9 la 20 lb -20 lo 1.3 lean -6 mp -8 fl 0.4")
            .k(9F, "rx -2.6 ry 6.4 rz 1.2 rc 28 lx 2.3 ly 6.5 lz 1.9 lo 1.1 mp 0"));
        m.furi.put(Furi.HAJIKI, new Kata(12).k(1, "z -0.8 lean -4 lo 2.0 mp -4").k(3, "z 0.4 lean 14 lo 2.7 mp 4"));
        // 盾: 水鏡が大きくなって、前に立つ
        m.eyes = "rx -3.4 ry 3.4 rz 2.6 ra -10 rb 40 rc 14 rd 20  lx 2.9 ly 3.7 lz 3.0 la 6 lb -10 lo 0.8";
        m.eyesGuard = new Kata(6).k(3, "z 0.8 lean 6 cr 0.2  rx -3.2 ry 3.8 rz 2.2 rb 30 rc 20  lx 0.0 ly 5.4 lz 3.4 la 0 lb 0 lc 0 lo 1.9  mp 4 fl 0.2").keep();
        m.guard = new Kata(6).k(3, "x -2.3 z 0.8 lean 8 cr 0.5  rx -2.8 ry 6.6 rz 0.0 ra -40 rb 0 rc 30 rd 0 ro 1  lx 0.2 ly 4.4 lz 3.1 la 0 lb 0 lc 0 lo 2.5  mp 6 mr 0 fl 0.2").keep();
        // 見得: 鏡の中を覗いていた面が、起き上がる。踏む足は、水に輪をひとつ立てるだけ
        m.mie = new Kata(60)
            .k(0, "yaw 0 rx -1.0 ry 5.0 rz 2.2 ra 20 rb 70 rc 0 rd 0 ro 0.1  lx 0.5 ly 5.6 lz 2.6 la -8 lb -66 lc 0 lo 0.9  mp 34 mr 0 cr 0.9")
            .k(12, "rx -1.0 ry 4.8 rz 2.3 rb 78 ro 0.6 lx 0.5 ly 5.7 lz 2.6 lb -68 lo 1.0 mp 36 cr 1.0")
            .k(20, "rx -1.6 ry 8.6 rz 1.0 ra 0 rb -8 rc 10 ro 1  lx 1.7 ly 7.6 lz 1.6 la 10 lb -30 lo 1.1  mp -14 cr -0.4 y 1.7 lean -8 fl 0.6")
            .k(26, "rx -2.7 ry 6.6 rz 1.0 ra -26 rb 14 rc 30 rd 20 ro 1  lx 1.6 ly 5.6 lz 2.6 la 6 lb -14 lo 1.2  mp 6 mr 0 my 0 cr 1.0 y 0.3 lean 8 fl 0.7 twist -8")
            .k(34, "mp 2 my 0 mr 0 cr 0.8 fl 0.2").k(50, "mp 3 my 0 mr 0 cr 0.5 y 0.5 twist -6");
        // 舞納め「星汲み」: 裾の水へ浸し、天へ掲げ、汲み、三度傾ける
        m.osame = new Kata(92).keep()
            .k(6, "yaw 0 rx -1.6 ry 3.2 rz 2.4 ra -10 rb 108 rc 0 rd 0 ro 0.1  lx 2.2 ly 5.4 lz 1.8 la 10 lb -40 lo 1  lean 24 mp 30 cr 1.5 mr 0 my 0")
            .k(11, "yaw 0 rx -1.4 ry 3.6 rz 2.8 rb 96 ro 0.5 lean 22 mp 28 cr 1.5 twist 0")
            .k(18, "yaw 0 rx -1.1 ry 9.4 rz 1.0 ra 0 rb 12 rc 8 ro 1  lx 1.9 ly 7.6 lz 1.4 lb -60 lo 1.2  lean -14 mp -26 cr -0.4 y 1.8 fl 0.6")
            .k(26, "yaw 0 rx -2.4 ry 8.9 rz 0.6 ra 0 rb 6 rc 44 lx 2.4 ly 7.8 lz 1.2 lb -70 lean -14 sway -8 mp -26 mr 0 y 1.9 fl 0.5")
            .k(38, "yaw 0 rx -0.2 ry 9.5 rz 1.0 rb 10 rc -14 lx 2.6 ly 7.2 lz 1.0 lb -60 lean -16 sway 6 mp -26 y 2.1 fl 0.6")
            .k(46, "yaw 0 rx -1.0 ry 8.0 rz 2.3 ra 0 rb 66 rc 0 rd 40 ro 0.7 lean 6 sway 0 cr 0.4 mp -4 y 1.4")
            .k(50, "rb 56 rd 30").k(55, "rx -1.0 ry 7.2 rz 2.8 rb 80 rd 90 ro 0.4 lean 14 cr 0.8 mp 4 y 1.0").k(59, "rb 72 rd 80")
            .k(64, "yaw 0 rx -1.0 ry 4.6 rz 3.5 rb 100 rd 178 ro 0 lx 2.0 ly 4.4 lz 2.6 lean 36 cr 1.6 mp 18 y 0.3 fl 0").k(76, "yaw 0 rx -1.2 ry 4.7 rz 3.2 rb 92 rd 176 lean 28 cr 1.3 mp 26 y 0.4");
        m.shigusa = new Kata[] {
            // 水鏡を覗く。誰が映るのか、確かめるように
            new Kata(64).k(12, "lx 0.6 ly 6.0 lz 2.7 la -8 lb -52 lo 1.15 mp 26 mr 0 my -4 lean 8").k(40, "lx 0.6 ly 6.1 lz 2.7 la -8 lb -54 lo 1.15 mp 28 mr 10 my -4 lean 9").k(48, "mp 24 mr 0"),
            // 器の星を、ひと筋だけ水へこぼす
            new Kata(58).k(12, "rx -2.4 ry 6.4 rz 2.2 ra -10 rb 84 rc 0 rd 0 ro 1 mp 10 my 10").k(24, "rx -2.4 ry 6.4 rz 2.3 rb 88 rd 96 ro 0.5 mp 14 my 12").k(38, "rb 88 rd 104 ro 0.35 mp 14").k(48, "rb 60 rd 40 ro 0.8")
        };
        return m;
    }

    /** 千早: 爪先立ちで回り続ける。腕より先に鈴が、鈴より後に長い緒が来る。面は決して傾かない */
    private static Mai chihaya() {
        Mai m = new Mai("y 0.85 rx -1.5 ry 6.3 rz 2.1 ra -12 rb 22 rc 10 ro 1  lx 2.95 ly 6.5 lz 0.3 la 14 lb 4 lc -74 lo 1  mp 3 fi 1");
        m.furi.put(Furi.NAGI, new Kata(20)
            .k(4.4F, "yaw 0 twist -56 lean -10 y 1.1  rx -2.7 ry 7.2 rz -1.2 ra -120 rb 30 rc 0  lx 1.4 ly 6.2 lz 2.2 la 30 lb 20 lc -30  my 30 z -0.5 fl 0.2")
            .k(6.4F, "yaw 24 twist 0 lean 16 rx -1.8 ry 5.0 rz 2.6 ra -40 rb 92 rc 0 z 2.4 my 6 fl 0.4")
            .k(8.4F, "yaw 60 twist 60 lean 18 y 0.8  rx 1.7 ry 5.0 rz 2.3 ra 74 rb 92  lx 2.9 ly 6.9 lz -1.2 la 130 lb 50 my -30 z 2.6 fl 0.8")
            .k(12F, "yaw 24 twist 58 lean 8 rx 2.1 ry 6.0 rz 1.4 ra 110 rb 70  lx 2.8 ly 7.2 lz -1.0 z 2.0 my -34 fl 0.35").k(20, "yaw 0"));
        m.furi.put(Furi.KAESHI, new Kata(20)
            .k(3.4F, "yaw 0 twist 62 lean -4 y 1.2  lx 2.6 ly 7.2 lz -1.3 la 128 lb 40 lc 0  rx 1.0 ry 6.4 rz 2.1 ra 60 rb 50 my -34 z 1.2")
            .k(5.4F, "yaw -24 twist 4 lean 16 lx 1.8 ly 5.2 lz 2.6 la 40 lb 92 z 2.8 my -4 fl 0.4")
            .k(7.6F, "yaw -70 twist -64 lean 14 y 0.9  lx -1.7 ly 5.6 lz 2.2 la -74 lb 88  rx -2.9 ry 7.4 rz -1.0 ra -110 rb 40 my 34 z 3.0 fl 0.9")
            .k(12F, "yaw -24 twist -60 lean 4 lx -2.1 ly 6.8 lz 1.3 la -110 lb 60 rx -2.9 ry 7.7 rz -0.6 my 36 z 2.2 fl 0.4").k(20, "yaw 0"));
        // 緒を真上へ放り上げ、張り詰めた所で引き落とす
        m.furi.put(Furi.OTOSHI, new Kata(28)
            .k(5.0F, "yaw 0 twist 0 lean -18 y 2.0  rx -0.8 ry 9.6 rz 0.2 ra 0 rb -8 rc 6  lx 0.8 ly 9.6 lz 0.2 la 0 lb -8 lc -6  mp -22 z -0.4 fl 0.5")
            .k(8.8F, "yaw 0 lean -24 y 2.8 rx -1.1 ry 9.9 rz -0.4 rb -26 lx 1.1 ly 9.9 lz -0.4 lb -26 mp -26 fl 0.8")
            .k(11.0F, "yaw 0 lean 44 cr 1.7 y 0.4  rx -1.5 ry 2.9 rz 3.6 rb 118 rc 0  lx 1.5 ly 2.9 lz 3.6 lb 118 lc 0  mp 14 z 2.8 fl 0.1")
            .k(15F, "yaw 0 lean 38 cr 1.5 rx -2.4 ry 3.0 rz 3.0 ra -20 rb 104 lx 2.4 ly 3.0 lz 3.0 la 20 lb 104 mp -6 z 2.6")
            .k(19F, "yaw 0 lean 16 cr 0.6 rx -2.9 ry 5.2 rz 1.4 ra -30 rb 60 lx 2.9 ly 5.2 lz 1.4 la 30 lb 60 mp 2 z 1.2 y 0.8"));
        m.furi.put(Furi.SUSO, new Kata(12)
            .k(0, "yaw 0").k(1, "yaw 24 lean 6 fl 0.8 rx -3.0 ry 6.6 rz 0.2 ra 0 rb 0 rc 88 lx 3.0 ly 6.6 lz 0.2 la 0 lb 0 lc -88 y 1.2")
            .k(5, "yaw 210 lean 8 fl 1.2 y 1.6").k(9, "yaw 360 lean 4 fl 0.8 y 1.1 rx -3.0 ry 6.8 rz 0.4 rc 88 lx 3.0 ly 6.8 lz 0.4 lc -88").k(12, "yaw 360"));
        m.furi.put(Furi.SODE, new Kata(16)
            .k(2.4F, "rx -0.40 ry 6.3 rz 2.2 ra 0 rb 10 rc 8 lx 0.40 ly 6.3 lz 2.2 la 0 lb 10 lc -8 lean 6 mp 10 mr 0 my 0")
            .k(4.4F, "rx -0.36 ry 6.4 rz 2.3 rc 10 lx 0.36 ly 6.4 lz 2.3 lc -10 lean 8 mp 12")
            .k(6.4F, "rx -2.9 ry 7.4 rz 1.0 rc 70 lx 2.9 ly 7.4 lz 1.0 lc -70 lean -8 mp -8 y 1.4 fl 0.5")
            .k(9F, "rx -2.8 ry 7.1 rz 1.0 rc 74 lx 2.8 ly 7.1 lz 1.0 lc -74 mp -2"));
        m.furi.put(Furi.HAJIKI, new Kata(12).k(1, "z -0.9 lean -6 mp -6").k(3, "z 0.5 lean 20 rd 60 ld -60 mp 3"));
        // 盾: 二本の鈴を交え、緒を縦の幕にする
        m.eyes = "rx -2.5 ry 5.5 rz 3.2 ra -6 rb 22 rc 8  lx 2.5 ly 5.0 lz 3.2 la 6 lb 26 lc -10";
        m.eyesGuard = new Kata(6).k(3, "z 1.0 lean 10 cr 0.3 y 0.6  rx 1.3 ry 5.5 rz 3.4 ra 0 rb 8 rc 78  lx -1.3 ly 4.9 lz 3.6 la 0 lb 8 lc -78  mp 6 fl 0.2").keep();
        m.guard = new Kata(6).k(3, "x -2.3 z 1.0 lean 10 cr 0.3 y 0.9  rx 0.9 ry 7.6 rz 2.9 ra 0 rb 8 rc 78  lx -0.9 ly 7.0 lz 3.1 la 0 lb 8 lc -78  mp 6 fl 0.2").keep();
        m.mie = new Kata(60)
            .k(0, "yaw 0 rx -0.4 ry 6.6 rz 2.0 rb 6 rc 4 lx 0.4 ly 6.6 lz 2.0 lb 6 lc -4 mp 24 mr 0 y 1.0")
            .k(8, "yaw 0 rx -0.4 ry 6.8 rz 2.1 lx 0.4 ly 6.8 lz 2.1 mp 22")
            .k(13, "yaw 290 rx -3.0 ry 7.6 rz 0.3 rc 82 lx 3.0 ly 7.6 lz 0.3 lc -82 mp 4 y 2.2 fl 1.0")
            .k(18, "yaw 360 rx -2.0 ry 9.0 rz 0.8 rc 20 lx 2.0 ly 9.0 lz 0.8 lc -20 mp -14 y 2.4 fl 0.7 lean -8")
            .k(26, "yaw 360 rx -2.9 ry 7.6 rz 1.0 ra -10 rb 20 rc 60 lx 1.6 ly 5.0 lz 2.6 la 20 lb 60 lc -30 mp 6 mr 0 my 0 cr 1.2 y 0.3 lean 12 fl 0.5")
            .k(34, "yaw 360 mp 4 my 0 cr 1.0 fl 0.1").k(50, "yaw 360 mp 3 my 0 cr 0.7 y 0.6");
        // 舞納め「鈴の緒断ち」: 鈴を放ち、回りながら緒を渡し、止まって、断つ
        m.osame = new Kata(92).keep()
            .k(5, "yaw 0 rx -0.5 ry 5.6 rz 2.0 rb 30 rc 6 lx 0.5 ly 5.6 lz 2.0 lb 30 lc -6 lean 16 mp 18 cr 0.9 mr 0 my 0")
            .k(9, "yaw 0 rx -2.7 ry 9.0 rz 0.4 rb 0 rc 40 lx 2.7 ly 9.0 lz 0.4 lb 0 lc -40 lean -14 mp -16 cr -0.4 y 2.4 fl 0.8")
            .k(24, "yaw 360 rx -3.0 ry 7.4 rz 0.4 rc 86 lx 3.0 ly 8.2 lz 0.2 lc -86 lean -4 mp -4 y 2.2 fl 1.0")
            .k(37, "yaw 720 rx -3.0 ry 8.0 rz 0.4 rc 80 lx 3.0 ly 8.0 lz 0.4 lc -80 lean -6 mp -6 y 2.4 fl 0.7")
            .k(40, "yaw 720 rx -0.2 ry 8.2 rz 2.4 ra 0 rb 0 rc 60 lx 0.2 ly 7.8 lz 2.6 la 0 lb 0 lc -60 lean 0 mp 0 y 2.0 fl 0.1")
            .k(45, "yaw 720 rx -0.1 ry 8.3 rz 2.4 rc 64 lx 0.1 ly 7.9 lz 2.6 lc -64 mp 2 y 2.0 fl 0")
            .k(47.5F, "yaw 720 rx -3.1 ry 5.6 rz 1.4 ra -20 rb 90 rc 0 lx 3.1 ly 5.6 lz 1.4 la 20 lb 90 lc 0 lean 26 cr 1.0 y 0.6 mp 8 fl 0.5")
            .k(60, "yaw 720 rx -3.0 ry 5.2 rz 1.2 rb 96 lx 3.0 ly 5.2 lz 1.2 lb 96 lean 20 mp 16 y 0.6");
        m.shigusa = new Kata[] {
            // 右の鈴を耳元で、ひとつ振って聴く
            new Kata(48).k(10, "rx -1.3 ry 8.2 rz 1.2 rb 6 rc 20 mr 10 my 14").k(16, "rc 40").k(19, "rc 6").k(22, "rc 34").k(36, "rx -1.3 ry 8.2 rz 1.2 rc 20 mr 10 my 14"),
            // その場でゆっくり、ひと回り
            new Kata(60).k(0, "yaw 0").k(12, "yaw 40 rx -2.9 ry 6.8 rz 0.4 rc 80 lx 2.9 ly 6.8 lz 0.4 lc -80 y 1.3 fl 0.3").k(44, "yaw 330 y 1.3 fl 0.4 rx -2.9 ry 6.9 rc 80 lx 2.9 ly 6.9 lc -80").k(54, "yaw 360 fl 0.1").k(60, "yaw 360")
        };
        return m;
    }

    /** 澪: 右の袖に番傘、左の袖に水の玉。流れるように続き、止まる所がない。伏せれば泣き、仰げば笑う */
    private static Mai mio() {
        Mai m = new Mai("y 0.40 rx -2.5 ry 6.6 rz 1.7 ra -20 rb 10 rc 20 ro 1  lx 2.4 ly 5.6 lz 1.7 la 0 lb 0 lc 0 lo 1  mp 8 mr -8 fi 1");
        // 傘を窄めて、水ごと薙ぐ。抜けた所で開く
        m.furi.put(Furi.NAGI, new Kata(20)
            .k(4.4F, "twist -60 lean -8 cr 0.3  rx -2.6 ry 6.2 rz -1.2 ra -120 rb 60 rc 0 ro 0.08  lx 1.7 ly 5.4 lz 2.3 my 30 mr -16 z -0.6")
            .k(6.4F, "twist -6 lean 20 cr 1.0  rx -1.8 ry 4.4 rz 2.6 ra -44 rb 94 ro 0.10 z 2.4 my 6 mr 0")
            .k(8.6F, "twist 58 lean 22 cr 1.1  rx 1.6 ry 4.2 rz 2.3 ra 66 rb 94 ro 0.6  lx 2.8 ly 6.4 lz -1.0 my -32 mr 16 z 2.8 fl 0.35")
            .k(12F, "twist 62 lean 12 cr 0.6  rx 1.9 ry 5.4 rz 1.8 ra 96 rb 70 ro 1.03 z 2.2 my -36 mr 18 mp 2 fl 0.2"));
        // 左の袖が、水の玉を鞭に伸ばす
        m.furi.put(Furi.KAESHI, new Kata(20)
            .k(3.6F, "twist 66 lean -2 sway 10 cr 0.4  lx 2.6 ly 6.4 lz -1.4  rx 0.6 ry 7.2 rz 1.6 ra 10 rb 6 rc 10 ro 1 my -36 mr 14 z 1.2")
            .k(5.6F, "twist 4 lean 18 cr 0.9  lx 2.0 ly 4.6 lz 2.6 z 2.8 my -4 mr 0")
            .k(7.8F, "twist -62 lean 16 cr 0.8 sway -10  lx -1.8 ly 4.9 lz 2.3  rx -2.7 ry 7.4 rz -0.6 rc 30 my 34 mr -16 z 3.0 fl 0.4")
            .k(12F, "twist -66 lean 4 cr 0.3 lx -2.0 ly 6.4 lz 1.5 rx -2.7 ry 7.6 rz -0.4 my 38 mr -18 mp -4 z 2.2 fl 0.2"));
        // 傘を逆さに掲げて水を受け、ひっくり返して叩き落とす
        m.furi.put(Furi.OTOSHI, new Kata(28)
            .k(5.0F, "twist 0 lean -14 y 1.2  rx -0.5 ry 8.8 rz 0.8 ra 0 rb 180 rc 0 ro 1  lx 1.2 ly 8.2 lz 0.8  mp -24 mr 0 my 0 z -0.4 fl 0.3")
            .k(8.8F, "lean -20 y 2.0 rx -0.7 ry 9.4 rz 0.3 rb 184 ro 1.02 lx 1.3 ly 8.9 lz 0.3 mp -28 fl 0.5")
            .k(11.0F, "lean 42 cr 1.7 y 0.3  rx -0.9 ry 3.6 rz 3.7 rb 24 ro 1.04  lx 1.8 ly 3.0 lz 3.4 mp 16 z 2.8 fl 0")
            .k(15F, "lean 36 cr 1.5 rx -1.0 ry 3.8 rz 3.6 rb 30 lx 2.2 ly 3.2 lz 3.0 mp -8 mr 8 z 2.6")
            .k(19F, "lean 16 cr 0.7 rx -1.7 ry 5.2 rz 2.2 rb 16 rc 16 lx 2.5 ly 4.8 lz 2.0 mp 4 mr -8 z 1.2 y 0.4"));
        m.furi.put(Furi.SUSO, new Kata(12)
            .k(0, "yaw 0").k(1, "yaw 20 lean 10 cr 0.5 fl 0.6 rx -2.4 ry 6.6 rz 0.6 rc 40 lx 2.9 ly 5.2 lz 0.2")
            .k(5, "yaw 210 lean 14 fl 1.0 mr 12 cr 0.7 rd 200").k(9, "yaw 360 lean 6 fl 0.7 mr -8 cr 0.4 rx -2.4 ry 6.4 rz 0.8 rc 34 rd 320 lx 2.9 ly 5.4 lz 0.4").k(12, "yaw 360 rd 360"));
        m.furi.put(Furi.SODE, new Kata(16)
            .k(2.4F, "rx -0.9 ry 7.0 rz 1.8 rb 10 rc 10 ro 0.3 lx 0.6 ly 6.0 lz 2.3 lean 8 mp 16 mr 0 my 0")
            .k(4.4F, "rx -0.9 ry 7.1 rz 1.9 ro 0.15 lx 0.4 ly 6.1 lz 2.4 lean 10 mp 18")
            .k(6.4F, "rx -2.4 ry 7.6 rz 1.0 rc 34 ro 1.03 lx 2.8 ly 6.6 lz 1.6 lean -8 mp -14 fl 0.35")
            .k(9F, "rx -2.3 ry 7.2 rz 1.1 rc 30 ro 1 lx 2.7 ly 6.2 lz 1.6 mp -4"));
        m.furi.put(Furi.HAJIKI, new Kata(12).k(1, "z -1.0 lean -6 ro 0.86 mp -8").k(3, "z 0.5 lean 22 ro 1.04 rd 90 mp 6"));
        // 盾: 傘を前へ倒して広げ、くるくると回す
        m.guard = new Kata(6).k(3, "x -2.3 z 0.8 lean 14 cr 0.9  rx 0.0 ry 4.4 rz 1.9 ra 0 rb 82 rc 0 ro 1  lx 3.0 ly 5.4 lz 1.0  mp 12 mr -10 fl 0.1").keep();
        m.mie = new Kata(60)
            .k(0, "rx -0.6 ry 7.0 rz 1.8 rb 14 rc 6 ro 0.05 lx 1.0 ly 6.2 lz 2.2 mp 30 mr -10 cr 0.5")
            .k(12, "rx -0.6 ry 7.0 rz 1.9 ro 0.05 lx 0.9 ly 6.4 lz 2.3 mp 28 mr -12")
            .k(21, "rx -1.4 ry 8.8 rz 1.0 rb 0 rc 10 ro 0.5 lx 2.6 ly 8.0 lz 1.0 mp -18 mr 0 cr -0.5 y 1.6 lean -10 fl 0.5")
            .k(26, "rx -2.2 ry 7.2 rz 1.2 rb 10 rc 34 ro 1.04 lx 2.8 ly 4.6 lz 2.2 mp 10 mr 0 cr 1.5 y 0.1 lean 14 fl 0.5 twist -10")
            .k(33, "mp 14 my 20 mr 18 cr 1.3 fl 0.1 rd 120").k(42, "mp -8 my -20 mr -18 cr 1.2 rx -2.2 ry 7.3 lx 2.8 ly 4.8 rd 300").k(50, "mp 12 my -6 mr -16 cr 1.0 rd 360");
        // 舞納め「逆さ時雨」: 傘を天へ放ち、昇る雨を仰ぎ、袖を落とす
        m.osame = new Kata(92).keep()
            .k(5, "yaw 0 rx -1.2 ry 4.6 rz 1.8 rb 20 rc 10 ro 0.10 lx 1.4 ly 4.4 lz 2.0 lean 14 mp 24 cr 1.1 mr 0 my 0")
            .k(10, "yaw 0 rx -1.4 ry 9.4 rz 1.6 rb 0 ro 0.10 lx 1.6 ly 8.6 lz 1.4 lean -16 mp -26 cr -0.5 y 1.8 fl 0.6")
            .k(26, "yaw 0 rx -2.8 ry 8.0 rz 1.0 lx 2.8 ly 8.0 lz 1.0 lean -16 mp -26 mr 10 y 1.8 fl 0.4")
            .k(40, "yaw 0 rx -2.5 ry 9.2 rz 0.9 lx 2.5 ly 9.2 lz 0.9 lean -20 mp -28 mr -8 y 2.2 fl 0.6")
            .k(46, "yaw 0 rx -1.6 ry 3.6 rz 3.2 lx 1.6 ly 3.6 lz 3.2 lean 38 cr 1.6 mp 20 mr 0 y 0.2 fl 0")
            .k(60, "yaw 0 rx -1.9 ry 3.9 rz 2.8 lx 1.9 ly 3.9 lz 2.8 lean 28 cr 1.3 mp 28 mr -8 y 0.4");
        m.shigusa = new Kata[] {
            // 傘を傾けて空を見る。雨は下から昇っていく
            new Kata(56).k(12, "rx -2.6 ry 6.4 rz 1.2 rc 58 mp -20 mr 12 my -14 lx 2.6 ly 6.6 lz 2.0").k(38, "rx -2.6 ry 6.4 rz 1.2 rc 60 mp -22 mr 10 my -10 lx 2.6 ly 6.9 lz 2.0"),
            // 涙をぬぐう袖
            new Kata(52).k(12, "lx 0.75 ly 7.3 lz 2.0 mp 22 mr 14 my 8").k(20, "lx 0.60 ly 7.5 lz 2.0 mp 26 mr 16").k(28, "lx 0.95 ly 7.2 lz 2.1 mp 22 mr 12").k(38, "lx 0.75 ly 7.3 lz 2.0 mp 20 mr 12")
        };
        return m;
    }

    /** 遠鳴: 細く、鋭く、拍で動く。打つ前に必ず耳を澄まし、打てば全身が跳ね返る */
    private static Mai toonari() {
        Mai m = new Mai("y 0.55 rx -2.0 ry 6.3 rz 1.6 ra 20 rb 40 rc 20 ro 1  lx 2.2 ly 5.6 lz 1.7 la -24 lb 66 lc -12 lo 1  mp 2 mr 14 my -10 fi 1");
        m.furi.put(Furi.NAGI, new Kata(20)
            .k(4.6F, "twist -48 lean -12 y 0.9  rx -2.6 ry 8.8 rz -0.6 ra -30 rb -50 rc 0  lx 1.8 ly 5.0 lz 2.2 la -10 lb 80  mr 22 my 20 mp -8 z -0.4")
            .k(6.6F, "twist 30 lean 22 cr 0.9  rx -0.4 ry 4.9 rz 2.9 ra 20 rb 104 z 1.4 mr -4 my 0 mp 8")
            .k(8.4F, "twist 40 lean 16 cr 0.7 rx 0.2 ry 5.5 rz 2.8 ra 40 rb 84 z 1.6 mr -10 my -16")
            .k(12F, "twist 34 lean 6 cr 0.3 rx -0.4 ry 7.0 rz 2.2 ra 40 rb 40 mr -14 my -18 z 1.0"));
        m.furi.put(Furi.KAESHI, new Kata(20)
            .k(3.6F, "twist 46 lean -12 y 0.9  lx 2.6 ly 8.8 lz -0.6 la 30 lb -50 lc 0  rx -1.8 ry 5.0 rz 2.2 ra 10 rb 80  mr -22 my -20 mp -8 z 0.6")
            .k(5.6F, "twist -30 lean 22 cr 0.9  lx 0.4 ly 4.9 lz 2.9 la -20 lb 104 z 1.8 mr 4 my 0 mp 8")
            .k(7.4F, "twist -40 lean 16 cr 0.7 lx -0.2 ly 5.5 lz 2.8 la -40 lb 84 z 2.0 mr 10 my 16")
            .k(12F, "twist -34 lean 6 cr 0.3 lx 0.4 ly 7.0 lz 2.2 la -40 lb 40 mr 14 my 18 z 1.2"));
        // 二本を揃えて天に止め、雷ごと落とす
        m.furi.put(Furi.OTOSHI, new Kata(28)
            .k(5.0F, "twist 0 lean -22 y 1.6  rx -1.0 ry 9.4 rz -0.4 ra 0 rb -50 rc 10  lx 1.0 ly 9.4 lz -0.4 la 0 lb -50 lc -10  mp -20 mr 0 my 0 z -0.6")
            .k(8.8F, "lean -28 y 2.4 rx -1.1 ry 9.8 rz -0.8 rb -64 lx 1.1 ly 9.8 lz -0.8 lb -64 mp -24 fl 0.4")
            .k(10.8F, "lean 44 cr 1.8 y 0.2  rx -0.6 ry 4.2 rz 3.4 rb 112 rc 0  lx 0.6 ly 4.2 lz 3.4 lb 112 lc 0  mp 18 z 1.8 fl 0")
            .k(13F, "lean 20 cr 0.6 y 0.9 rx -0.9 ry 6.6 rz 2.8 rb 50 lx 0.9 ly 6.6 lz 2.8 lb 50 mp -14 z 1.4 fl 0.3")
            .k(18F, "lean 10 cr 0.5 rx -2.2 ry 7.6 rz 1.6 ra 20 rb 10 rc 30 lx 2.2 ly 7.6 lz 1.6 la -20 lb 10 lc -30 mp 0 mr 18 z 0.8 y 0.5"));
        m.furi.put(Furi.SUSO, new Kata(12)
            .k(0, "yaw 0").k(1, "yaw 24 lean 14 cr 0.6 fl 0.5 rx -2.9 ry 5.6 rz 0.2 rb 20 rc 80 lx 2.9 ly 5.6 lz 0.2 lb 20 lc -80")
            .k(5, "yaw 220 lean 18 fl 0.9 cr 0.8").k(9, "yaw 360 lean 8 fl 0.5 cr 0.4 rx -2.8 ry 6.0 rc 70 lx 2.8 ly 6.0 lc -70").k(12, "yaw 360"));
        m.furi.put(Furi.SODE, new Kata(16)
            .k(2.4F, "rx -0.7 ry 7.4 rz 2.0 ra 60 rb 40 rc 0 lx 0.7 ly 7.4 lz 2.0 la -60 lb 40 lc 0 lean 4 mp 8 mr 0 my 0")
            .k(4.6F, "rx -0.6 ry 7.5 rz 2.1 lx 0.6 ly 7.5 lz 2.1 lean 6 mp 10")
            .k(6.4F, "rx -0.7 ry 5.0 rz 2.9 ra 0 rb 100 lx 0.7 ly 5.0 lz 2.9 la 0 lb 100 lean 20 cr 0.7 mp 6")
            .k(9F, "rx -1.8 ry 6.8 rz 2.0 ra 20 rb 40 lx 1.8 ly 6.8 lz 2.0 la -20 lb 40 lean 2 mp -4"));
        m.furi.put(Furi.HAJIKI, new Kata(12).k(1, "z -0.9 lean -8 mp -8").k(3, "z 0.4 lean 20 rb 70 lb 70 mp 4"));
        // 盾: 桴を胸の前で交え、太鼓の皮を横一列に立てる
        m.eyes = "rx -2.3 ry 5.6 rz 2.2 ra 20 rb 44 rc 14  lx 2.3 ly 5.2 lz 2.2 la -24 lb 60 lc -10";
        m.guard = new Kata(6).k(3, "x -2.3 z 0.4 lean 6 cr 0.9  rx 0.5 ry 6.4 rz 2.6 ra 0 rb 20 rc -46  lx -0.5 ly 6.4 lz 2.8 la 0 lb 20 lc 46  mp 8 mr 0 fl 0.1").keep();
        m.mie = new Kata(60)
            .k(0, "rx -1.8 ry 5.0 rz 1.6 rb 70 lx 1.8 ly 5.0 lz 1.6 lb 70 mp 26 mr 20 my -20 cr 0.4")
            .k(10, "rx -1.8 ry 5.2 rz 1.6 lx 1.8 ly 5.2 lz 1.6 mp 20 mr 24 my -30")
            .k(20, "rx -1.3 ry 9.5 rz -0.2 rb -40 rc 14 lx 1.3 ly 9.5 lz -0.2 lb -40 lc -14 mp -20 mr 0 my 0 y 1.9 lean -16 cr -0.5 fl 0.4")
            .k(26, "rx -0.7 ry 4.4 rz 3.0 rb 108 rc 0 lx 0.7 ly 4.4 lz 3.0 lb 108 lc 0 mp 14 y 0.1 lean 26 cr 1.7 fl 0.3")
            .k(29, "rx -1.4 ry 7.2 rz 2.4 rb 30 lx 0.7 ly 4.8 lz 3.0 lb 100 lean 14 cr 1.2 mp 4 mr -14")
            .k(33, "rx -2.6 ry 8.6 rz 1.0 rb -10 rc 40 lx 2.2 ly 4.6 lz 2.4 la -30 lb 80 lean 10 cr 1.3 mr -20 my 14").k(50, "rx -2.6 ry 8.4 rz 1.0 rb 0 rc 40 lx 2.2 ly 4.7 lz 2.4 la -30 lb 80 lean 10 cr 1.2 mr -18 my 12 mp 6");
        // 舞納め「遠雷八つ打ち」: 拍は 16 20 24 27 30 33 35 37、止まって、46
        m.osame = new Kata(92).keep()
            .k(6, "yaw 0 rx -1.6 ry 5.2 rz 1.8 rb 60 lx 1.6 ly 5.2 lz 1.8 lb 60 lean 12 mp 20 cr 1.0 mr 22 my -20")
            .k(13, "rx -1.6 ry 8.8 rz 0.4 rb -30 lx 1.6 ly 5.4 lz 2.2 lb 70 lean -8 mp -4 mr 10 y 1.0 my 0")
            .k(16, "rx -0.6 ry 5.0 rz 3.0 rb 104 lx 1.6 ly 8.8 lz 0.4 lb -30 lean 14 mp 6 mr -8 twist 16").k(20, "rx -1.6 ry 8.8 rz 0.4 rb -30 lx 0.6 ly 5.0 lz 3.0 lb 104 lean 14 mr 8 twist -16")
            .k(24, "rx -0.6 ry 5.0 rz 3.0 rb 104 lx 1.6 ly 8.8 lz 0.4 lb -30 lean 16 mr -8 twist 18").k(27, "rx -1.6 ry 8.6 rz 0.6 rb -20 lx 0.6 ly 5.0 lz 3.0 lb 104 lean 16 mr 8 twist -18")
            .k(30, "rx -0.6 ry 5.0 rz 3.0 rb 104 lx 1.5 ly 8.2 lz 0.8 lb -10 lean 18 mr -8 twist 18").k(33, "rx -1.4 ry 8.0 rz 1.0 rb 0 lx 0.6 ly 5.0 lz 3.0 lb 104 lean 18 mr 8 twist -18")
            .k(35, "rx -0.6 ry 5.0 rz 3.0 rb 104 lx 1.3 ly 7.4 lz 1.4 lb 20 lean 20 mr -6 twist 12").k(37, "rx -1.2 ry 7.2 rz 1.6 rb 20 lx 0.6 ly 5.0 lz 3.0 lb 104 lean 20 mr 6 twist -12")
            .k(42, "rx -1.1 ry 9.8 rz -0.8 rb -60 lx 1.1 ly 9.8 lz -0.8 lb -60 lean -28 mp -26 mr 0 twist 0 y 2.4 cr -0.4 fl 0.4")
            .k(46, "rx -0.5 ry 4.0 rz 3.4 rb 116 lx 0.5 ly 4.0 lz 3.4 lb 116 lean 46 mp 18 cr 1.8 y 0.1 fl 0")
            .k(50, "rx -1.0 ry 6.4 rz 2.8 rb 60 lx 1.0 ly 6.4 lz 2.8 lb 60 lean 20 mp -6 cr 0.8 y 0.6").k(62, "rx -2.6 ry 5.6 rz 1.4 rb 70 rc 30 lx 2.6 ly 5.6 lz 1.4 lb 70 lc -30 lean 8 mp 18 mr 18 cr 0.8");
        m.shigusa = new Kata[] {
            // 耳に袖を当てて、遠くの雷を聴く
            new Kata(56).k(10, "rx -1.2 ry 8.0 rz 0.9 ra 40 rb 10 mr 26 my -24 mp 4 lean 6").k(40, "rx -1.2 ry 8.1 rz 0.9 ra 40 rb 10 mr 28 my -30 mp 6 lean 8"),
            // 桴を一本、放って受ける
            new Kata(44).k(8, "rx -1.8 ry 5.6 rz 2.2 rb 60").k(12, "rx -1.8 ry 7.6 rz 2.2 rb -20 mp -14").k(18, "rx -1.8 ry 7.9 rz 2.2 rb -320 mp -18").k(24, "rx -1.8 ry 6.0 rz 2.2 rb -320 mp 6").k(32, "rx -1.9 ry 6.2 rz 2.0 rb -320").k(33, "rb 40")
        };
        return m;
    }

    /** 磐戸: 重い。何をするにも一呼吸おいて、動き出したら止まらない。終わると必ず笑う */
    private static Mai iwato() {
        Mai m = new Mai("y 0.10 cr 0.35 rx -2.9 ry 5.3 rz 0.9 ra 24 rb 0 rc 0 ro 1  lx 2.9 ly 5.3 lz 0.9 la -24 lb 0 lc 0 lo 1  mp 6 mr 6 fi 1");
        // 右の扉ごと、押し寄せる
        m.furi.put(Furi.NAGI, new Kata(20)
            .k(5.0F, "twist -44 lean -10 sway -10 cr 0.7  rx -2.9 ry 5.0 rz -1.0 ra 80 rb 0  lx 2.4 ly 5.2 lz 1.8 my 24 mr -10 z -0.8")
            .k(7.0F, "twist 20 lean 24 cr 1.3  rx -1.4 ry 4.4 rz 3.0 ra 10 rb 6 z 2.2 mr 6 my 0 mp 10")
            .k(9.0F, "twist 46 lean 24 cr 1.3 sway 8  rx 0.6 ry 4.4 rz 3.0 ra -40 rb 6 z 2.6 mr 14 my -20")
            .k(13F, "twist 40 lean 14 cr 0.9 rx 0.8 ry 4.8 rz 2.6 ra -40 z 2.0 mr 16 my -22 mp -6"));
        m.furi.put(Furi.KAESHI, new Kata(20)
            .k(4.0F, "twist 44 lean -8 sway 10 cr 0.7  lx 2.9 ly 5.0 lz -1.0 la -80 lb 0  rx -2.2 ry 5.2 rz 1.8 my -24 mr 10 z 1.0")
            .k(6.0F, "twist -20 lean 24 cr 1.3  lx 1.4 ly 4.4 lz 3.0 la -10 lb 6 z 2.6 mr -6 my 0 mp 10")
            .k(8.0F, "twist -46 lean 24 cr 1.3 sway -8  lx -0.6 ly 4.4 lz 3.0 la 40 lb 6 z 3.0 mr -14 my 20")
            .k(13F, "twist -40 lean 14 cr 0.9 lx -0.8 ly 4.8 lz 2.6 la 40 z 2.2 mr -16 my 22 mp -6"));
        // 二枚を大きく開き、拍手のように打ち合わせる
        m.furi.put(Furi.OTOSHI, new Kata(28)
            .k(5.5F, "twist 0 lean -14 cr 0.2 y 0.6  rx -3.2 ry 6.2 rz -0.4 ra 70 rb 0  lx 3.2 ly 6.2 lz -0.4 la -70 lb 0  mp -14 mr 0 my 0 z -0.8 fl 0.2")
            .k(8.8F, "lean -20 y 1.0 rx -3.3 ry 6.6 rz -0.8 ra 80 lx 3.3 ly 6.6 lz -0.8 la -80 mp -20 fl 0.4")
            .k(11.0F, "lean 30 cr 1.7 y 0  rx -1.16 ry 4.2 rz 3.4 ra 90 rb 0  lx 1.16 ly 4.2 lz 3.4 la -90 lb 0  mp 16 z 2.6 fl 0")
            .k(15F, "lean 26 cr 1.5 rx -1.2 ry 4.2 rz 3.3 ra 90 lx 1.2 ly 4.2 lz 3.3 la -90 mp -8 mr 10 z 2.4")
            .k(20F, "lean 8 cr 0.7 rx -2.8 ry 5.2 rz 1.4 ra 40 lx 2.8 ly 5.2 lz 1.4 la -40 mp 4 mr -8 z 1.0 y 0.1"));
        m.furi.put(Furi.SUSO, new Kata(12)
            .k(0, "yaw 0").k(1, "yaw 16 lean 12 cr 0.9 fl 0.4 rx -3.1 ry 5.0 rz 0.4 ra 10 lx 3.1 ly 5.0 lz 0.4 la -10")
            .k(6, "yaw 220 lean 14 fl 0.7 cr 1.1").k(10, "yaw 360 lean 6 fl 0.4 cr 0.8").k(12, "yaw 360"));
        m.furi.put(Furi.SODE, new Kata(16)
            .k(3.0F, "rx -1.4 ry 5.4 rz 2.8 ra 30 lx 1.4 ly 5.4 lz 2.8 la -30 lean 8 mp 14 mr 0 my 0 cr 0.8")
            .k(5.0F, "rx -1.2 ry 5.5 rz 3.0 ra 10 lx 1.2 ly 5.5 lz 3.0 la -10 lean 10 mp 16 cr 1.0")
            .k(6.8F, "rx -3.1 ry 5.8 rz 1.2 ra 50 lx 3.1 ly 5.8 lz 1.2 la -50 lean -6 mp -10 cr 0.2 fl 0.2")
            .k(10F, "rx -3.0 ry 5.5 rz 1.1 ra 34 lx 3.0 ly 5.5 lz 1.1 la -34 mp -2"));
        m.furi.put(Furi.HAJIKI, new Kata(12).k(1, "z -0.5 lean -4 mr 8").k(3, "z 0.4 lean 20 mr -10 mp -8"));
        // 盾: 門を閉める
        m.eyes = "rx -3.5 ry 4.9 rz 4.5 ra 38 rb 0 rc 0  lx 3.5 ly 4.9 lz 4.5 la -38 lb 0 lc 0";
        m.eyesGuard = new Kata(6).k(3, "z 1.6 lean 12 cr 0.8  rx -1.13 ry 4.3 rz 3.6 ra 0 rb 0 rc 0  lx 1.13 ly 4.3 lz 3.6 la 0 lb 0 lc 0  mp 6 mr 0 fl 0").keep();
        m.guard = new Kata(6).k(3, "x -2.3 z 1.6 lean 12 cr 1.0  rx -1.13 ry 3.4 rz 2.6 ra 0 rb 0 rc 0  lx 1.13 ly 3.4 lz 2.6 la 0 lb 0 lc 0  mp 6 mr 0 fl 0").keep();
        m.mie = new Kata(60)
            .k(0, "rx -1.13 ry 6.4 rz 2.2 ra 0 lx 1.13 ly 6.4 lz 2.2 la 0 mp 10 cr 0.4")
            .k(13, "rx -1.13 ry 6.4 rz 2.3 ra 0 lx 1.13 ly 6.4 lz 2.3 la 0 mp 10 cr 0.5")
            .k(20, "rx -3.2 ry 6.6 rz 0.4 ra 60 lx 3.2 ly 6.6 lz 0.4 la -60 mp -16 y 1.2 lean -12 cr -0.3 fl 0.3")
            .k(26, "rx -3.2 ry 4.6 rz 1.4 ra 40 lx 3.2 ly 4.6 lz 1.4 la -40 mp 8 y -0.1 lean 18 cr 1.8 fl 0.4")
            .k(32, "mp 14 mr 16 cr 1.6").k(37, "mp -8 mr 16 mh 0.05").k(40, "mp 2 mh -0.04 mr 14").k(43, "mp -10 mh 0.06 mr 12").k(46, "mp 0 mh -0.04 mr 12").k(50, "mp -8 mh 0.04 mr 12 rx -3.1 ry 4.8 rz 1.3 lx 3.1 ly 4.8 lz 1.3 cr 1.3 lean 12");
        // 舞納め「地の戸閉て」: 地を撫でて戸を起こし、両手で引き上げ、閉め、その上へ踏み下ろす
        m.osame = new Kata(92).keep()
            .k(6, "yaw 0 rx -1.8 ry 3.4 rz 2.8 ra 0 rb 30 lx 1.8 ly 3.4 lz 2.8 la 0 lb 30 lean 36 mp 14 cr 1.6 mr 0 my 0 y 0")
            .k(14, "rx -1.9 ry 3.2 rz 2.9 lx 1.9 ly 3.2 lz 2.9 lean 38 mp 16 cr 1.7")
            .k(28, "rx -3.1 ry 6.8 rz 1.6 ra 40 rb 0 lx 3.1 ly 6.8 lz 1.6 la -40 lb 0 lean -10 mp -12 cr 0.2 y 0.6 fl 0.2")
            .k(40, "rx -3.2 ry 7.4 rz 0.8 ra 60 lx 3.2 ly 7.4 lz 0.8 la -60 lean -16 mp -16 cr 0 y 1.2 mr 8 fl 0.3")
            .k(46, "rx -1.13 ry 3.4 rz 3.2 ra 0 rb 60 lx 1.13 ly 3.4 lz 3.2 la 0 lb 60 lean 36 mp 16 cr 1.8 y -0.1 mr 0 fl 0")
            .k(52, "rx -2.6 ry 6.6 rz 1.6 rb 0 lx 2.6 ly 6.6 lz 1.6 lb 0 lean -6 mp -10 cr -0.2 y 1.8 fl 0.4")
            .k(56, "rx -3.1 ry 4.4 rz 1.4 ra 30 lx 3.1 ly 4.4 lz 1.4 la -30 lean 20 cr 2.0 y -0.2 mp 10 fl 0.3").k(64, "mp -8 mr 14 cr 1.4 lean 10 rx -3.0 ry 4.6 lx 3.0 ly 4.6");
        m.shigusa = new Kata[] {
            // 肩を揺すって笑う
            new Kata(50).k(8, "mp -12 mr 10 lean -4").k(12, "mh 0.10 y 0.18 mp -16").k(16, "mh -0.04 y 0.06 mp -8").k(20, "mh 0.10 y 0.18 mp -16").k(24, "mh -0.04 y 0.06 mp -8").k(28, "mh 0.08 y 0.16 mp -16").k(40, "mp 2 mr 8"),
            // 扉の陰から、片目で覗く
            new Kata(56).k(12, "rx -0.9 ry 7.0 rz 2.8 ra 0 mr -12 mp 4").k(24, "rx -1.8 ry 6.8 rz 2.6 ra 30 mr -18 my 10").k(40, "rx -1.9 ry 6.8 rz 2.5 ra 34 mr -16 my 12")
        };
        return m;
    }
}
