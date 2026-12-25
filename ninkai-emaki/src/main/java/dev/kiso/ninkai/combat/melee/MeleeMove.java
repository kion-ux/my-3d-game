package dev.kiso.ninkai.combat.melee;

import dev.kiso.ninkai.combat.Hit;

/**
 * 型の1手。{@link #strike} などで作り、続けて値を書く。書かなかった値は並の一撃になる。
 * <pre>{@code MeleeMove.strike("sword_1", Hit.Style.SLASH).power(1.2).reach(3.6).arc(75).step(0.3).track(5.5).crowd(0.8)}</pre>
 * 当たる時刻は型の間（{@link MeleeStyle.Timing}）が決める。クリップは "hit" イベントがその時刻に来る速さで再生される。
 */
public final class MeleeMove {
    public enum Kind { NORMAL, LAUNCH, SLAM, SPRINT, AIR, CHARGED }

    /** 全身の動き（{@code nk_anims/player/<anim>.json}） */
    public final String anim;
    public final Kind kind;
    public Hit.Style style;
    /** 基本威力への倍率 */
    float power = 1.2F;
    /** 目から相手の箱まで届く距離 */
    double reach = 3;
    /** 当たる角度（片側・度） */
    double arc = 60;
    /** 相手がいない時の踏み込みの速さ */
    double step = 0.22;
    /** この距離までの相手へ踏み込む */
    double track = 5;
    /** 主目標以外に当たる割合（0=単体） */
    float crowd = 0.4F;
    double knockback = 0.12, launch;
    float stamina = 3;
    /** 締めの手。止めが長く、残心がある */
    boolean finisher;
    /** 足が地を踏み割る手。当たっても空振りでも地面を打つ（半径。0=しない） */
    float quake;
    /** 当たるまで / 次へ移れるまで / 構えが解けるまで（いずれも当たりを含む絶対tick）。0=型の間に従う */
    int hit, chain, end;
    /** 相手の横をすり抜け、この距離(ブロック)だけ先まで滑る。0=手前で止まる */
    double through;
    /** 続けて当てる追い打ちの時刻（当たりからの tick） */
    int[] again = {};
    /** 風切り音。null=型に従う */
    String whoosh;
    /** 軌跡を描く骨と、骨の先の範囲(px)。クライアントの軌跡が読む。null=型に従う */
    public String edge;

    private MeleeMove(String anim, Kind kind, Hit.Style style) {
        this.anim = anim;
        this.kind = kind;
        this.style = style;
    }

    public static MeleeMove strike(String anim, Hit.Style style) {
        return new MeleeMove(anim, Kind.NORMAL, style);
    }

    /** 相手を大きく飛ばす締めの手 */
    public static MeleeMove finish(String anim, Hit.Style style) {
        MeleeMove m = new MeleeMove(anim, Kind.NORMAL, style);
        m.finisher = true;
        m.knockback = 1.2;
        m.launch = 0.25;
        m.stamina = 6;
        return m;
    }

    /** しゃがみ攻撃: 真上へ打ち上げ、続けて押せば追いかける */
    public static MeleeMove launcher(String anim) {
        MeleeMove m = new MeleeMove(anim, Kind.LAUNCH, Hit.Style.HEAVY);
        m.knockback = 0.06;
        m.launch = 0.78;
        m.stamina = 6;
        return m;
    }

    public static MeleeMove air(String anim, Hit.Style style) {
        MeleeMove m = new MeleeMove(anim, Kind.AIR, style);
        m.knockback = 0.05;
        m.launch = 0.30;
        return m;
    }

    /** 空中から叩き落とす */
    public static MeleeMove slam(String anim) {
        MeleeMove m = new MeleeMove(anim, Kind.SLAM, Hit.Style.HEAVY);
        m.knockback = 0.25;
        m.stamina = 5;
        m.finisher = true;
        return m;
    }

    /** 走り込みからの一撃 */
    public static MeleeMove sprint(String anim, Hit.Style style) {
        MeleeMove m = new MeleeMove(anim, Kind.SPRINT, style);
        m.knockback = 1.2;
        m.launch = 0.25;
        m.stamina = 5.5F;
        return m;
    }

    /** 左クリックの長押しで溜め、離して打つ。溜めの間は {@code <anim>_hold} を繰り返す */
    public static MeleeMove charged(String anim, Hit.Style style) {
        MeleeMove m = new MeleeMove(anim, Kind.CHARGED, style);
        m.finisher = true;
        m.knockback = 1.5;
        m.launch = 0.35;
        m.stamina = 8;
        return m;
    }

    public MeleeMove power(double v) { power = (float) v; return this; }
    public MeleeMove reach(double v) { reach = v; return this; }
    public MeleeMove arc(double deg) { arc = deg; return this; }
    public MeleeMove step(double v) { step = v; return this; }
    public MeleeMove track(double v) { track = v; return this; }
    public MeleeMove crowd(double v) { crowd = (float) v; return this; }
    public MeleeMove knockback(double v) { knockback = v; return this; }
    public MeleeMove launch(double v) { launch = v; return this; }
    public MeleeMove stamina(double v) { stamina = (float) v; return this; }
    public MeleeMove quake(double radius) { quake = (float) radius; return this; }
    /** 走り抜ける手。相手の横をすり抜けて beyond ブロック先で止まる */
    public MeleeMove through(double beyond) { through = beyond; return this; }
    /** 二の太刀: 当たりの後、書いた tick ごとにもう一度当てる（威力は {@link #power} を手数で割って書く） */
    public MeleeMove again(int... after) { again = after; return this; }
    public MeleeMove whoosh(String sound) { whoosh = sound; return this; }
    /** @param bone "item_r" "hand_l" "foot_r" など。{@code "item_r:4,22"} で骨の先 4〜22px を刃とする */
    public MeleeMove edge(String bone) { edge = bone; return this; }
    /** 型の間によらず、この手だけの時刻を決める（いずれも動き出しからの tick） */
    public MeleeMove timing(int hit, int chain, int end) { this.hit = hit; this.chain = chain; this.end = end; return this; }

    public boolean isFinisher() { return finisher; }
    public float quake() { return quake; }
    public double reach() { return reach; }
    public int[] again() { return again; }
}
