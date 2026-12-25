package dev.kiso.ninkai.client.cloth;

import dev.kiso.ninkai.item.hiden.HidenItems;
import net.minecraft.world.entity.EquipmentSlot;

/** 出来合いの布。首巻の垂れなど、小物に付ける物はここへ足す */
public final class Nuno {
    /** 墨の首巻の、背へ流れる長短二本 */
    static final ClothOutfit KUBIMAKI = ClothOutfit.plain("kubimaki", "nk/wear/kubimaki_nuno",
        ClothSheet.strip("chest", 1.6F, 5.0F, 4.7F, 5.2F, 40F).uv(0F, 0F, 16F / 64F, 120F / 128F, 16F / 64F, 0F, 32F / 64F, 120F / 128F).thick(0.3F, 0.4F).weight(1.25F),
        ClothSheet.strip("chest", -2.0F, 4.7F, 4.4F, 4.5F, 28F).uv(32F / 64F, 0F, 46F / 64F, 84F / 128F, 46F / 64F, 0F, 60F / 64F, 84F / 128F).thick(0.3F, 0.4F).weight(1.1F).phase(2.4F)).over(1.9F);

    private Nuno() {}

    public static void init() {
        Cloths.provide((e, out) -> {
            if (e.getItemBySlot(EquipmentSlot.HEAD).is(HidenItems.SUMI_NO_KUBIMAKI.get())) out.accept(KUBIMAKI);
        });
    }
}
