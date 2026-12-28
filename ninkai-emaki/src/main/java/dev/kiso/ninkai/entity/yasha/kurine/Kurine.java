package dev.kiso.ninkai.entity.yasha.kurine;

import dev.kiso.ninkai.entity.look.NpcLook;
import dev.kiso.ninkai.entity.look.NpcLooks;
import dev.kiso.ninkai.entity.yasha.Hoshi;
import dev.kiso.ninkai.entity.yasha.Shibai;
import dev.kiso.ninkai.entity.yasha.Yakusha;
import dev.kiso.ninkai.entity.yasha.Yasha;
import dev.kiso.ninkai.entity.yasha.YashaItems;
import net.minecraft.world.item.ItemStack;

/** 禄存・十指の繰音。黒衣の人形遣い。打ってくるのは糸の先で、本人はいつも一歩うしろにいる */
public final class Kurine extends Yakusha {
    public Kurine() {
        super(Hoshi.ROKUSON, "kurine");
    }

    @Override
    public NpcLook look() {
        return look(false);
    }

    /** age=頭巾の垂れを跳ね上げている。装いは npc_look の一枚で、まぎれる黒衣たちと同じ物を着る */
    static NpcLook look(boolean age) {
        return NpcLooks.compose(age ? "yasha_kurine_age" : "yasha_kugutsu_kuro", "homura", 3);
    }

    @Override
    public ItemStack held() {
        return YashaItems.JUSSHI.toStack();
    }

    @Override
    public ItemStack reward() {
        return YashaItems.JUSSHI.toStack();
    }

    @Override
    public float health() {
        return 860;
    }

    @Override
    public float attack() {
        return 12;
    }

    @Override
    public int arrivalTicks(boolean full) {
        return full ? 204 : 64;
    }

    @Override
    public int shiftTicks(int to) {
        return to == 2 ? 84 : 118;
    }

    @Override
    public int bowTicks() {
        return 62;
    }

    @Override
    public int farewellTicks() {
        return 226;
    }

    @Override
    public Shibai enter(Yasha self) {
        return new KuriShibai(self);
    }
}
