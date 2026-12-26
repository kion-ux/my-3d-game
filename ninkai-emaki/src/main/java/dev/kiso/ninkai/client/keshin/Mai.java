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
    private static final Map<Keshin, Mai> ALL = new EnumMap<>(Keshin.class);

    private Mai(String stand) {
        this.stand = Kata.stand(stand);
    }

    static Mai of(Keshin k) {
        return ALL.computeIfAbsent(k, q -> switch (q) {
            default -> hiougi();
        });
    }

    /** 緋扇: 二枚の舞扇。笑う面が、客を見渡すように回る */
    private static Mai hiougi() {
        Mai m = new Mai("y 0.45 rx -2.75 ry 5.55 rz 0.9 ra -12 rb 14 rc 62 ro 1  lx 2.1 ly 6.75 lz 1.35 la 16 lb 8 lc -28 lo 1  mp 4 fi 1");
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
}
