package dev.kiso.ninkai.jutsu;

/**
 * 詠唱の付加条件。NPC・ボス・分身が術を使う時に調整する。
 * <pre>{@code CastManager.begin(boss, jutsu, CastOptions.npc().power(1.3F).charge(1F).signTicks(4F))}</pre>
 */
public final class CastOptions {
    float power = 1F;
    float signTicks = -1F;
    int chargeTicks = -1;
    int channelTicks = -1;
    float charge = 1F;
    boolean free;
    boolean manual;
    boolean instant;
    boolean followUp = true;
    int serial = -1;
    /** プレイヤーのキー操作で始まった（離す操作を待つ） */
    boolean fromInput;
    int headStart;

    private CastOptions() {}

    /** NPC の標準: 印を普通に結び、溜めは最大、持続は最長、追撃も自動で出す */
    public static CastOptions npc() {
        return new CastOptions();
    }

    /** 習得・チャクラ・クールダウンを無視する（コマンド、演出、道具からの発動） */
    public static CastOptions free() {
        CastOptions o = new CastOptions();
        o.free = true;
        return o;
    }

    /** 威力に掛ける倍率（能力値などの補正の上から） */
    public CastOptions power(float v) { this.power = v; return this; }
    /** 1印あたりのtick。強敵ほど小さく（印を見て妨害できるよう 3 以上を推奨） */
    public CastOptions signTicks(float v) { this.signTicks = v; return this; }
    /** CHARGE をどこまで溜めて離すか 0..1 */
    public CastOptions charge(float v) { this.charge = v; return this; }
    /** CHANNEL を続けるtick（省略時は最大） */
    public CastOptions channelTicks(int v) { this.channelTicks = v; return this; }
    /** 印を省いて即発動する */
    public CastOptions noSigns() { this.instant = true; return this; }
    /** 追撃を自動で出すか（プレイヤー以外） */
    public CastOptions followUp(boolean v) { this.followUp = v; return this; }

    static CastOptions input(int serial, boolean manual, int headStart) {
        CastOptions o = new CastOptions();
        o.serial = serial;
        o.manual = manual;
        o.fromInput = true;
        o.headStart = headStart;
        return o;
    }
}
