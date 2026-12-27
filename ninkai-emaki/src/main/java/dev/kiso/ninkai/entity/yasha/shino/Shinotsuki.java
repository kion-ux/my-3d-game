package dev.kiso.ninkai.entity.yasha.shino;

import dev.kiso.ninkai.entity.look.NpcLook;
import dev.kiso.ninkai.entity.look.NpcLook.Build;
import dev.kiso.ninkai.entity.look.NpcLook.Who;
import dev.kiso.ninkai.entity.look.Slot;
import dev.kiso.ninkai.entity.yasha.Hoshi;
import dev.kiso.ninkai.entity.yasha.Shibai;
import dev.kiso.ninkai.entity.yasha.Yakusha;
import dev.kiso.ninkai.entity.yasha.Yasha;
import dev.kiso.ninkai.entity.yasha.YashaItems;
import net.minecraft.world.item.ItemStack;

/** 貪狼・鞘鳴りの篠突。雨と居合。決して走らない */
public final class Shinotsuki extends Yakusha {
    public Shinotsuki() {
        super(Hoshi.DONROU, "shinotsuki");
    }

    @Override
    public NpcLook look() {
        return look(true, false);
    }

    /** kasa=笠をかぶっている aku=目を開けている */
    static NpcLook look(boolean kasa, boolean aku) {
        NpcLook.Builder b = NpcLook.builder().build(Build.SLIM).who(Who.WOMAN).height(1.16F).eye(aku ? "shino_aku" : "shino").brow("shino").mouth("shino").mark("shino_hoho", "shino_kizu", "shino_kami")
            .color(Slot.SKIN, 0xE4CDBB).color(Slot.HAIR, 0xC4CED6).color(Slot.EYE, 0x8FD8E8).color(Slot.CLOTH, 0x27303F).color(Slot.CLOTH2, 0x1B212C).color(Slot.TRIM, 0x7E99A8).color(Slot.OBI, 0x3B4C5C)
            .color(Slot.INNER, 0xCED8DC).color(Slot.CORD, 0x8FC3D0).color(Slot.ACCENT, 0x43606F).color(Slot.STRAW, 0x67706A).color(Slot.WRAP, 0x9AA6AA).color(Slot.LEATHER, 0x2A2E36).color(Slot.SOLE, 0x2A2622)
            .color(Slot.LACQUER, 0x14181F).color(Slot.FITTING, 0x8E9AA4).color(Slot.BEARD, 0xB4BEC6)
            .part("hair/tied_long", "under/cloth", "top/kosode", "bottom/kukuri", "obi/kaku", "arm/wrap", "leg/kyahan", "feet/waraji", "neck/wrap", "outer/yasha_mino");
        if (kasa) b.part("head/yasha_kasa");
        return b.make();
    }

    @Override
    public ItemStack held() {
        return YashaItems.AMAYAMI.toStack();
    }

    @Override
    public ItemStack reward() {
        return YashaItems.AMAYAMI.toStack();
    }

    @Override
    public float health() {
        return 240;
    }

    @Override
    public float attack() {
        return 7;
    }

    @Override
    public int arrivalTicks(boolean full) {
        return full ? 168 : 60;
    }

    @Override
    public int shiftTicks(int to) {
        return to == 2 ? 74 : 112;
    }

    @Override
    public int farewellTicks() {
        return 190;
    }

    @Override
    public Shibai enter(Yasha self) {
        return new ShinoShibai(self);
    }
}
