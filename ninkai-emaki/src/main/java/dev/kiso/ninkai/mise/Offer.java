package dev.kiso.ninkai.mise;

import java.util.List;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.item.ItemStack;

/**
 * 棚の品ひとつ。
 *
 * @param key   品の名札。同じ日・同じ店なら同じ物を指す
 * @param stack 一口ぶん（個数は一口の数）
 * @param price 一口の値（掛け値なしの元値・文）
 * @param stock その日の数。負なら尽きない
 * @param shelf 棚の名（巻物は系統、ほかは品の種類）。画面の札になる
 * @param mark  {@link #DAILY} など
 */
public record Offer(String key, ItemStack stack, int price, int stock, String shelf, int mark) {
    /** 本日の入荷 / 本日の掘り出し物（一点） */
    public static final int DAILY = 1, RARE = 2;

    public static final StreamCodec<RegistryFriendlyByteBuf, Offer> STREAM_CODEC = StreamCodec.of((b, o) -> {
        b.writeUtf(o.key);
        ItemStack.STREAM_CODEC.encode(b, o.stack);
        b.writeVarInt(o.price);
        b.writeVarInt(o.stock + 1);
        b.writeUtf(o.shelf);
        b.writeByte(o.mark);
    }, b -> new Offer(b.readUtf(), ItemStack.STREAM_CODEC.decode(b), b.readVarInt(), b.readVarInt() - 1, b.readUtf(), b.readByte()));
    public static final StreamCodec<RegistryFriendlyByteBuf, List<Offer>> LIST = STREAM_CODEC.apply(ByteBufCodecs.list());

    public boolean rare() {
        return (mark & RARE) != 0;
    }

    public boolean daily() {
        return (mark & (DAILY | RARE)) != 0;
    }
}
