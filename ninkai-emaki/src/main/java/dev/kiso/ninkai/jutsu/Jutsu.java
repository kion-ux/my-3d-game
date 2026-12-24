package dev.kiso.ninkai.jutsu;

import dev.kiso.ninkai.jutsu.hiden.HidenStyle;
import dev.kiso.ninkai.util.NkId;
import java.util.List;
import javax.annotation.Nullable;
import net.minecraft.Util;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.ResourceLocation;

/**
 * 忍術1つの定義と動作。<b>全コールバックはサーバー側</b>で呼ばれる。見た目は {@link dev.kiso.ninkai.fx.Fx} でクライアントへ発火する。
 *
 * <pre>
 * 言語キー : jutsu.ninkai.&lt;school&gt;.&lt;name&gt;          術名（「火遁・」等の系統名は付けない）
 *            jutsu.ninkai.&lt;school&gt;.&lt;name&gt;.desc     説明文（1〜2文）
 * アイコン : assets/ninkai/textures/jutsu/&lt;school&gt;/&lt;name&gt;.png （64x64）
 * </pre>
 */
public abstract class Jutsu {
    private final Properties props;
    @Nullable private ResourceLocation id;

    protected Jutsu(Properties props) {
        this.props = props;
    }

    // ------------------------------------------------------------ 定義

    /** 登録ID。例 {@code ninkai:katon/guren_ohdama} */
    public final ResourceLocation id() {
        if (id == null) {
            id = NkJutsu.REGISTRY.getKey(this);
        }
        return id;
    }

    public final School school() { return props.school; }
    /** 秘伝の流派。ふつうの術なら null。流派の得物を持っていなければ使えない */
    @Nullable public final HidenStyle style() { return props.style; }
    public final JutsuRank rank() { return props.rank; }
    public final List<HandSign> signs() { return props.signs; }
    /** 発動時の消費チャクラ（補正前） */
    public final int chakraCost() { return props.chakra; }
    /** CHANNEL / TOGGLE / MODE の毎秒消費チャクラ */
    public final float upkeepPerSecond() { return props.upkeep; }
    public final int cooldownTicks() { return props.cooldown; }
    public final CastType castType() { return props.type; }
    /** CHARGE: 最大まで溜めるのに必要なtick */
    public final int maxChargeTicks() { return props.maxCharge; }
    /** CHANNEL: 最大持続tick */
    public final int maxChannelTicks() { return props.maxChannel; }
    /** 発動時の全身アニメ（{@code assets/ninkai/nk_anims/player/<pose>.json}）。溜め/持続中は {@code <pose>_hold} があればそれを使う */
    public final String pose() { return props.pose; }
    /** NPCが使う間合い（ブロック）。0以下ならNPCは使わない */
    public final float aiMinRange() { return props.aiMin; }
    public final float aiMaxRange() { return props.aiMax; }

    /** 術名のみ（例: 紅蓮大玉） */
    public MutableComponent displayName() {
        return Component.translatable(langKey());
    }

    /** 系統名つき（例: 火遁・紅蓮大玉） */
    public MutableComponent fullName() {
        return Component.translatable("jutsu.ninkai.full", school().displayName(), displayName());
    }

    public MutableComponent description() {
        return Component.translatable(langKey() + ".desc");
    }

    public final String langKey() {
        return Util.makeDescriptionId("jutsu", id()).replace('/', '.');
    }

    public ResourceLocation icon() {
        return NkId.of("textures/jutsu/" + id().getPath() + ".png");
    }

    // ------------------------------------------------------------ 動作（サーバー側）

    /** チャクラ/クールダウン以外の発動条件 */
    public boolean canCast(JutsuContext ctx) { return true; }

    /** INSTANT: 印完了時 / CHARGE: 離した時 / MODE: モード突入時 */
    public void execute(JutsuContext ctx) {}

    public void channelStart(JutsuContext ctx) {}
    /** ctx.tick() = 開始からの経過tick */
    public void channelTick(JutsuContext ctx) {}
    public void channelEnd(JutsuContext ctx) {}

    public void toggleOn(JutsuContext ctx) {}
    public void toggleTick(JutsuContext ctx) {}
    public void toggleOff(JutsuContext ctx) {}

    /** MODE の場合のモード定義 */
    @Nullable public JutsuMode mode() { return null; }

    /** 発動後に左クリックで派生できる追撃技。例: 砂津波 → 砂葬 */
    @Nullable public FollowUp followUp() { return null; }

    /**
     * @param langKey 表示名の言語キー（{@code jutsu.ninkai.<school>.<name>.follow}）
     * @param delayTicks 発動から何tick後に受付を始めるか
     * @param windowTicks 受付時間
     */
    public record FollowUp(String langKey, int delayTicks, int windowTicks, Action action) {
        @FunctionalInterface
        public interface Action {
            void run(JutsuContext ctx);
        }
    }

    // ------------------------------------------------------------ builder

    public static Properties props(School school, JutsuRank rank, HandSign... signs) {
        return new Properties(school, rank, List.of(signs));
    }

    public static final class Properties {
        final School school;
        final JutsuRank rank;
        final List<HandSign> signs;
        int chakra = 20;
        float upkeep;
        int cooldown = 60;
        CastType type = CastType.INSTANT;
        int maxCharge = 40;
        int maxChannel = 100;
        String pose = "cast_palm";
        float aiMin = 0;
        float aiMax = 16;
        @Nullable HidenStyle style;

        Properties(School school, JutsuRank rank, List<HandSign> signs) {
            this.school = school;
            this.rank = rank;
            this.signs = signs;
        }

        public Properties chakra(int cost) { this.chakra = cost; return this; }
        public Properties upkeep(float perSecond) { this.upkeep = perSecond; return this; }
        public Properties cooldown(int ticks) { this.cooldown = ticks; return this; }
        public Properties charge(int maxTicks) { this.type = CastType.CHARGE; this.maxCharge = maxTicks; return this; }
        public Properties channel(int maxTicks, float chakraPerSecond) { this.type = CastType.CHANNEL; this.maxChannel = maxTicks; this.upkeep = chakraPerSecond; return this; }
        public Properties toggle(float chakraPerSecond) { this.type = CastType.TOGGLE; this.upkeep = chakraPerSecond; return this; }
        public Properties mode(float chakraPerSecond) { this.type = CastType.MODE; this.upkeep = chakraPerSecond; return this; }
        public Properties pose(String animation) { this.pose = animation; return this; }
        public Properties ai(float minRange, float maxRange) { this.aiMin = minRange; this.aiMax = maxRange; return this; }
        public Properties style(HidenStyle s) { this.style = s; return this; }
        public Properties noAi() { this.aiMax = 0; return this; }
    }
}
