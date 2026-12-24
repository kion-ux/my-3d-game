package dev.kiso.ninkai.client.fx.stage;

import java.util.ArrayList;
import java.util.List;

/**
 * 影絵のこま割り。濃い一色の地に、術者・敵・術の模型だけが影で抜ける。
 *
 * <pre>
 * static final Kage AKA = Kage.of(0xC21A10, 0x120406, 0xFFE9B0, 2).then(0x120406, 0xC21A10, 0xFFE9B0, 1);  // 朱の地に黒 → 反転
 * </pre>
 */
public final class Kage {
    record Koma(int ground, int figure, int light, int ticks, float brush) {}

    final List<Koma> komas = new ArrayList<>();
    private final float brush;

    private Kage(float brush) {
        this.brush = brush;
    }

    /** @param ground 地の色 @param figure 影の色 @param light 術の光と縁の色 @param ticks 1〜3 */
    public static Kage of(int ground, int figure, int light, int ticks) {
        return new Kage(0.30F).then(ground, figure, light, ticks);
    }

    /** 影絵を続ける前のこまは変えず、次のこまを足した新しい物を返す */
    public Kage then(int ground, int figure, int light, int ticks) {
        Kage k = new Kage(brush);
        k.komas.addAll(komas);
        k.komas.add(new Koma(ground, figure, light, ticks, brush));
        return k;
    }

    /** 地と影を入れ替えたこまを足す */
    public Kage flip(int ticks) {
        Koma a = komas.getLast();
        return then(a.figure, a.ground, a.light, ticks);
    }

    int length() {
        int n = 0;
        for (Koma k : komas) n += k.ticks;
        return n;
    }
}
