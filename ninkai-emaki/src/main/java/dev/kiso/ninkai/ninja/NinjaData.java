package dev.kiso.ninkai.ninja;

import dev.kiso.ninkai.core.NkAttachments;
import java.util.LinkedHashMap;
import java.util.Map;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Player;

/**
 * プレイヤーの忍としての成長記録（保存され、本人のクライアントへ同期される）。
 * コア担当がコーデック・同期・成長計算を実装する。HUD/GUI はこのフィールド名を読む。
 */
public final class NinjaData {
    /** 忍レベル 1..100 */
    public int level = 1;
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
    /** 勢力ID → 評判 -1000..1000 */
    public final Map<String, Integer> reputation = new LinkedHashMap<>();
    /** 所持金（文） */
    public int mon;

    public static NinjaData of(Player player) {
        return player.getData(NkAttachments.NINJA);
    }

    public boolean knows(ResourceLocation jutsu) {
        return learned.containsKey(jutsu);
    }

    public float maxChakra() {
        return 100F + level * 4F + stats[NinjaStat.KI.ordinal()] * 12F;
    }

    public float maxStamina() {
        return 100F + stats[NinjaStat.HAYA.ordinal()] * 6F;
    }
}
