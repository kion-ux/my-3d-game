package dev.kiso.ninkai.jutsu;

import dev.kiso.ninkai.ninja.Mastery;
import java.util.IdentityHashMap;
import java.util.Map;
import java.util.function.Supplier;
import javax.annotation.Nullable;

/**
 * 術1回分の記録（サーバー側）。印の開始から、持続・切替・術装・追撃が終わるまで同じ物が使われる。
 * {@link Jutsu} は全術者で共有される1個のオブジェクトなので、<b>術者ごとの値を術のフィールドに置いてはいけない</b>。
 * 代わりに {@link #data} を使う。
 */
public final class CastRun {
    public final Jutsu jutsu;
    /** 威力倍率（補正済み） */
    public final float power;
    /** 手動結印で発動した */
    public final boolean manual;
    /** 熟練度の段階 */
    public final Mastery mastery;
    /** 溜め率 0..1 */
    public float charge = 1F;
    /** 持続・切替・術装の経過tick */
    public int ticks;
    /** 死亡・気絶・離脱など、本人の意思によらず終わった */
    public boolean aborted;

    int cooldown;
    float paid;
    boolean fizzled;
    @Nullable CastFail failure;
    private final Map<Class<?>, Object> data = new IdentityHashMap<>();

    public CastRun(Jutsu jutsu, float power, boolean manual, Mastery mastery) {
        this.jutsu = jutsu;
        this.power = power;
        this.manual = manual;
        this.mastery = mastery;
    }

    /** この1回だけの状態。例: {@code State s = ctx.data(State.class, State::new)}。追撃でも同じ物が得られる */
    public <T> T data(Class<T> type, Supplier<T> create) {
        return type.cast(data.computeIfAbsent(type, k -> create.get()));
    }

    /** まだ作られていなければ null */
    @Nullable
    public <T> T data(Class<T> type) {
        return type.cast(data.get(type));
    }
}
