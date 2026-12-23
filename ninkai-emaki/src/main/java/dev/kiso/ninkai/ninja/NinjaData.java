package dev.kiso.ninkai.ninja;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.kiso.ninkai.core.NkAttachments;
import dev.kiso.ninkai.jutsu.School;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import javax.annotation.Nullable;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;

/**
 * プレイヤーの忍としての成長記録（保存され、本人のクライアントへ同期される）。
 * <b>読むのは自由、書くのは {@link NinjaLogic} だけ。</b> クライアントでは本人の分だけが正しい値を持つ。
 */
public final class NinjaData {
    /** 忍レベル 1..100 */
    public int level = 1;
    /** 現レベルに入ってから貯めた経験値。次のレベルまでの必要量は {@link NinjaLogic#expToNext} */
    public int exp;
    /** 未使用の修練点 */
    public int points;
    /** 能力値（修練点の振り分け）。{@link NinjaStat} の順 */
    public final int[] stats = new int[NinjaStat.values().length];
    public float chakra = 100F;
    public float stamina = 100F;
    /** 習得済みの術 → 熟練度 0..1000 */
    public final Map<ResourceLocation, Integer> learned = new LinkedHashMap<>();
    /** 術 → クールダウンが明けるゲーム時刻 */
    public final Map<ResourceLocation, Long> cooldownUntil = new LinkedHashMap<>();
    /** 術 → 直近のクールダウンの全長(tick)。HUD の帯の分母 */
    public final Map<ResourceLocation, Integer> cooldownTotal = new LinkedHashMap<>();
    /** 勢力ID → 評判 -1000..1000 */
    public final Map<String, Integer> reputation = new LinkedHashMap<>();
    /** 所持金（文） */
    public int mon;
    /** 適性の系統（威力+10%・消費-10%）。未定なら null */
    @Nullable public School affinity;
    /** 初めての術・場所・敵の記録。{@link NinjaLogic#firstTime} が使う。クライアントへは送らない */
    final Set<String> firsts = new LinkedHashSet<>();

    // ---- 以下は保存しない実行時の値（両サイドで同じ計算をするために持つ）

    /** 装備などによる最大チャクラの加算（属性 {@code ninkai:max_chakra}）。毎tick更新される */
    float bonusMaxChakra;
    /** 自然回復が再開するまでのtick */
    int chakraDelay, staminaDelay;
    /** チャクラを練り始めてからのtick */
    int kneadTicks;
    /** 次の一括送信で送る内容（サーバー） */
    int dirty;
    static final int DIRTY_ALL = 1, DIRTY_VITALS = 2, DIRTY_PROGRESS = 4;

    public static NinjaData of(Player player) {
        return player.getData(NkAttachments.NINJA);
    }

    public boolean knows(ResourceLocation jutsu) {
        return learned.containsKey(jutsu);
    }

    public int stat(NinjaStat stat) {
        return stats[stat.ordinal()];
    }

    public float maxChakra() {
        return 100F + level * 4F + stats[NinjaStat.KI.ordinal()] * 12F + bonusMaxChakra;
    }

    public float maxStamina() {
        return 100F + stats[NinjaStat.HAYA.ordinal()] * 6F;
    }

    /** 熟練度 0..1000（未習得は0） */
    public int mastery(ResourceLocation jutsu) {
        return learned.getOrDefault(jutsu, 0);
    }

    public Mastery masteryStage(ResourceLocation jutsu) {
        return Mastery.of(mastery(jutsu));
    }

    public NinjaTitle title() {
        return NinjaTitle.of(level);
    }

    /** クールダウンの残りtick。{@code now} は {@code level.getGameTime()} */
    public int cooldownLeft(ResourceLocation jutsu, long now) {
        Long until = cooldownUntil.get(jutsu);
        return until == null || until <= now ? 0 : (int) Math.min(Integer.MAX_VALUE, until - now);
    }

    /** クールダウンの残り割合 1→0（帯の描画用。partial で滑らかになる） */
    public float cooldownFraction(ResourceLocation jutsu, long now, float partial) {
        int left = cooldownLeft(jutsu, now);
        return left <= 0 ? 0F : Mth.clamp((left - partial) / Math.max(1, cooldownTotal.getOrDefault(jutsu, left)), 0F, 1F);
    }

    /** 記録済みの「初めて」か。鍵は {@link NinjaLogic#firstTime} と同じ */
    public boolean hasDone(String key) {
        return firsts.contains(key);
    }

    // ------------------------------------------------------------ 保存

    private static final Codec<Map<String, Integer>> INT_MAP = Codec.unboundedMap(Codec.STRING, Codec.INT);

    /** 保存形式。キーは変えない（既存ワールドが壊れる）。未知・不正な値があっても残りは読めるようにすべて省略可能にする */
    public static final Codec<NinjaData> CODEC = RecordCodecBuilder.create(i -> i.group(
        Codec.INT.optionalFieldOf("level", 1).forGetter(d -> d.level),
        Codec.INT.optionalFieldOf("exp", 0).forGetter(d -> d.exp),
        Codec.INT.optionalFieldOf("points", 0).forGetter(d -> d.points),
        INT_MAP.optionalFieldOf("stats", Map.of()).forGetter(NinjaData::statMap),
        Codec.FLOAT.optionalFieldOf("chakra", 100F).forGetter(d -> d.chakra),
        Codec.FLOAT.optionalFieldOf("stamina", 100F).forGetter(d -> d.stamina),
        Codec.unboundedMap(ResourceLocation.CODEC, Codec.INT).optionalFieldOf("learned", Map.of()).forGetter(d -> d.learned),
        Codec.unboundedMap(ResourceLocation.CODEC, Codec.LONG).optionalFieldOf("cooldowns", Map.of()).forGetter(d -> d.cooldownUntil),
        Codec.unboundedMap(ResourceLocation.CODEC, Codec.INT).optionalFieldOf("cooldown_total", Map.of()).forGetter(d -> d.cooldownTotal),
        INT_MAP.optionalFieldOf("reputation", Map.of()).forGetter(d -> d.reputation),
        Codec.INT.optionalFieldOf("mon", 0).forGetter(d -> d.mon),
        School.CODEC.optionalFieldOf("affinity").forGetter(d -> Optional.ofNullable(d.affinity)),
        Codec.STRING.listOf().optionalFieldOf("firsts", List.of()).forGetter(d -> new ArrayList<>(d.firsts))
    ).apply(i, NinjaData::load));

    private Map<String, Integer> statMap() {
        Map<String, Integer> m = new LinkedHashMap<>();
        for (NinjaStat s : NinjaStat.values()) m.put(s.id, stat(s));
        return m;
    }

    private static NinjaData load(int level, int exp, int points, Map<String, Integer> stats, float chakra, float stamina,
                                  Map<ResourceLocation, Integer> learned, Map<ResourceLocation, Long> cooldowns, Map<ResourceLocation, Integer> totals,
                                  Map<String, Integer> reputation, int mon, Optional<School> affinity, List<String> firsts) {
        NinjaData d = new NinjaData();
        d.level = Math.max(1, level);
        d.exp = Math.max(0, exp);
        d.points = Math.max(0, points);
        for (NinjaStat s : NinjaStat.values()) d.stats[s.ordinal()] = Math.max(0, stats.getOrDefault(s.id, 0));
        d.chakra = Float.isFinite(chakra) ? Math.max(0F, chakra) : 0F;
        d.stamina = Float.isFinite(stamina) ? Math.max(0F, stamina) : 0F;
        learned.forEach((k, v) -> d.learned.put(k, Mth.clamp(v, 0, Mastery.MAX)));
        d.cooldownUntil.putAll(cooldowns);
        d.cooldownTotal.putAll(totals);
        d.reputation.putAll(reputation);
        d.mon = Math.max(0, mon);
        d.affinity = affinity.orElse(null);
        d.firsts.addAll(firsts);
        return d;
    }

    // ------------------------------------------------------------ 同期

    /** 本人へ送る全体像。{@link #firsts} は含まない */
    public static final StreamCodec<FriendlyByteBuf, NinjaData> STREAM_CODEC = StreamCodec.of((b, d) -> {
        b.writeVarInt(d.level);
        b.writeVarInt(d.exp);
        b.writeVarInt(d.points);
        for (int v : d.stats) b.writeVarInt(v);
        b.writeFloat(d.chakra);
        b.writeFloat(d.stamina);
        b.writeFloat(d.bonusMaxChakra);
        b.writeMap(d.learned, FriendlyByteBuf::writeResourceLocation, FriendlyByteBuf::writeVarInt);
        b.writeMap(d.cooldownUntil, FriendlyByteBuf::writeResourceLocation, FriendlyByteBuf::writeVarLong);
        b.writeMap(d.cooldownTotal, FriendlyByteBuf::writeResourceLocation, FriendlyByteBuf::writeVarInt);
        b.writeMap(d.reputation, FriendlyByteBuf::writeUtf, FriendlyByteBuf::writeInt);
        b.writeVarInt(d.mon);
        b.writeByte(d.affinity == null ? -1 : d.affinity.ordinal());
    }, b -> {
        NinjaData d = new NinjaData();
        d.level = b.readVarInt();
        d.exp = b.readVarInt();
        d.points = b.readVarInt();
        for (int i = 0; i < d.stats.length; i++) d.stats[i] = b.readVarInt();
        d.chakra = b.readFloat();
        d.stamina = b.readFloat();
        d.bonusMaxChakra = b.readFloat();
        d.learned.putAll(b.readMap(FriendlyByteBuf::readResourceLocation, FriendlyByteBuf::readVarInt));
        d.cooldownUntil.putAll(b.readMap(FriendlyByteBuf::readResourceLocation, FriendlyByteBuf::readVarLong));
        d.cooldownTotal.putAll(b.readMap(FriendlyByteBuf::readResourceLocation, FriendlyByteBuf::readVarInt));
        d.reputation.putAll(b.readMap(FriendlyByteBuf::readUtf, FriendlyByteBuf::readInt));
        d.mon = b.readVarInt();
        int a = b.readByte();
        d.affinity = a < 0 || a >= School.values().length ? null : School.values()[a];
        return d;
    });

    /** 受け取った全体像で上書きする（HUD などが握っている参照を生かすため、オブジェクトは差し替えない） */
    public void copyFrom(NinjaData o) {
        level = o.level;
        exp = o.exp;
        points = o.points;
        System.arraycopy(o.stats, 0, stats, 0, stats.length);
        chakra = o.chakra;
        stamina = o.stamina;
        bonusMaxChakra = o.bonusMaxChakra;
        replace(learned, o.learned);
        replace(cooldownUntil, o.cooldownUntil);
        replace(cooldownTotal, o.cooldownTotal);
        replace(reputation, o.reputation);
        mon = o.mon;
        affinity = o.affinity;
    }

    private static <K, V> void replace(Map<K, V> to, Map<K, V> from) {
        to.clear();
        to.putAll(from);
    }
}
