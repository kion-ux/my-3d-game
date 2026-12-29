package dev.kiso.ninkai.entity.yasha;

import dev.kiso.ninkai.entity.look.NpcLook;
import dev.kiso.ninkai.util.NkId;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.storage.loot.LootTable;

/**
 * 夜叉ひとり分の台本の表紙。数と見た目と褒美だけを決め、戦いそのものは {@link #enter} が返す {@link Shibai} が書く。
 * {@link Yakushas} に一行足せば、果たし状・星・体力帯・到着から別れまでが付いてくる（docs/YASHA.md）。
 */
public abstract class Yakusha {
    public final Hoshi star;
    /** 名前と文言の鍵。ローマ字 */
    public final String id;

    protected Yakusha(Hoshi star, String id) {
        this.star = star;
        this.id = id;
    }

    public abstract NpcLook look();

    /** 手に持つ物 */
    public abstract ItemStack held();

    /** 初めて勝った時に残していく得物 */
    public abstract ItemStack reward();

    /** 初めて勝った時に渡る物すべて。得物のほかにもある夜叉だけが直す */
    public java.util.List<ItemStack> okurimono() {
        return java.util.List.of(reward());
    }

    /** 星に見合う忍が一人で挑んだ時の体力 */
    public abstract float health();

    /** 同じく、攻撃力（打ちの威力 1.0 のとき） */
    public abstract float attack();

    /** 果たし状が燃え尽きてから、礼を始めるまで。full=初めて会う時の長い登場 */
    public abstract int arrivalTicks(boolean full);

    /** 段 to へ移る見せ場の長さ */
    public abstract int shiftTicks(int to);

    /** 負けを認めてから消えるまで */
    public abstract int farewellTicks();

    /** 勝った者が立ち去る夜叉の一言から消えるまで */
    public int leaveTicks() {
        return 70;
    }

    /** 礼の長さ。この間に打たれなければ、向こうから始める */
    public int bowTicks() {
        return 40;
    }

    /** 挑む者からどれだけ離れて現れるか */
    public double distance() {
        return 13;
    }

    public abstract Shibai enter(Yasha self);

    /** 名（鞘鳴りの篠突） */
    public MutableComponent title() {
        return Component.translatable("yasha.ninkai." + id);
    }

    /** 二度目からの勝ちの品 */
    public ResourceKey<LootTable> loot() {
        return ResourceKey.create(Registries.LOOT_TABLE, NkId.of("entities/yasha_" + id));
    }

    /** 台詞の鍵 */
    public String line(String key) {
        return "yasha.ninkai." + id + "." + key;
    }
}
