package dev.kiso.ninkai.entity.yasha.daishou;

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

/** 巨門・鐘の大鐘坊。質量と響き。撞きすぎて耳は聞こえず、足の裏で拍を聴く */
public final class Daishoubou extends Yakusha {
    public Daishoubou() {
        super(Hoshi.KOMON, "daishoubou");
    }

    @Override
    public NpcLook look() {
        return NpcLook.builder().build(Build.GIANT).who(Who.MAN).height(1.44F).eye("dai").brow("dai").mouth("dai").mark("dai_shiwa", "dai_hana", "dai_tako", "dai_kizu")
            .color(Slot.SKIN, 0xB87A52).color(Slot.HAIR, 0x4A4442).color(Slot.EYE, 0x3A2A1C).color(Slot.CLOTH, 0x2C2522).color(Slot.CLOTH2, 0x46382C).color(Slot.TRIM, 0xC9A468).color(Slot.OBI, 0x3A2C22)
            .color(Slot.INNER, 0xB8A888).color(Slot.CORD, 0x8C3A22).color(Slot.ACCENT, 0xA85A24).color(Slot.STRAW, 0xA88C58).color(Slot.WRAP, 0xB4A68A).color(Slot.LEATHER, 0x4A3626).color(Slot.SOLE, 0x2A2420)
            .color(Slot.LACQUER, 0x241C1C).color(Slot.FITTING, 0xB08A48).color(Slot.BEARD, 0xA8A098).color(Slot.WOOD, 0x5A3420).color(Slot.METAL, 0x4A4C52)
            .part("hair/shaved", "beard/yasha_dai", "under/cloth", "top/hadanugi", "bottom/kukuri", "arm/wrap", "leg/kyahan", "outer/yasha_kesa", "gear/yasha_kusari", "neck/yasha_juzu").make();
    }

    @Override
    public ItemStack held() {
        return YashaItems.HYAKUHACHI.toStack();
    }

    @Override
    public ItemStack reward() {
        return YashaItems.HYAKUHACHI.toStack();
    }

    @Override
    public float health() {
        return 980;
    }

    @Override
    public float attack() {
        return 11;
    }

    @Override
    public int arrivalTicks(boolean full) {
        return full ? DaiShibai.AGE + 84 : 74;
    }

    @Override
    public int shiftTicks(int to) {
        return to == 2 ? 80 : 104;
    }

    @Override
    public int farewellTicks() {
        return 216;
    }

    @Override
    public Shibai enter(Yasha self) {
        return new DaiShibai(self);
    }
}
