package dev.kiso.ninkai.client.fx.wind;

import dev.kiso.ninkai.mobility.wire.WireKind;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

/** 見えている糸1本。放つ → 刺さる → 張る → 離れて縮む、までを時刻だけで描けるように持つ。 */
public final class Strand {
    /** 離れてから縮み切るまで（tick） */
    static final float GONE = 7F;

    public final int hand;
    public WireKind kind;
    /** 鉤の先（前のtickと今） */
    public Vec3 at, atO;
    public final int entity;
    /** 放った時刻、届くまでのtick、離した時刻（NaN=つながっている） */
    public final double born;
    final int flight;
    double gone = Double.NaN;
    boolean bitten;
    double bite;
    /** 張り具合 0..1 と、繰り出してある糸の長さ */
    float taut, tautO;
    double span;
    /** 急に張った・弾かれた時の震え。時間で収まる */
    float shiver;
    final float seed;

    Strand(int hand, WireKind kind, Vec3 at, int entity, int flight, double born, float seed) {
        this.hand = hand;
        this.kind = kind;
        this.at = atO = at;
        this.entity = entity;
        this.flight = flight;
        this.born = born;
        this.seed = seed;
    }

    public Vec3 at(float partial) {
        return atO.lerp(at, partial);
    }

    /** 鉤が飛んだ割合 0..1 */
    float reach(double now) {
        if (flight <= 0) return 1F;
        float t = Mth.clamp((float) ((now - born) / flight), 0F, 1F);
        return 1F - (1F - t) * (1F - t);
    }

    /** 離れてからの割合 0..1 */
    float gone(double now) {
        return Double.isNaN(gone) ? 0F : Mth.clamp((float) ((now - gone) / GONE), 0F, 1F);
    }

    public boolean live() {
        return Double.isNaN(gone);
    }

    public boolean held() {
        return live() && bitten;
    }

    /** 腕が糸のほうへ伸びる効き 0..1 */
    public float arm(double now) {
        float in = Mth.clamp((float) (now - born) / 1.4F, 0F, 1F), out = live() ? 1F : 1F - Mth.clamp((float) (now - gone) / 4F, 0F, 1F);
        return in * in * (3 - 2 * in) * out * out * (3 - 2 * out);
    }

    float taut(float partial) {
        return Mth.lerp(partial, tautO, taut);
    }
}
