package dev.kiso.ninkai.entity.yasha.nana;

import dev.kiso.ninkai.entity.look.NpcLook;
import dev.kiso.ninkai.entity.look.NpcLooks;
import dev.kiso.ninkai.entity.yasha.Hoshi;
import dev.kiso.ninkai.entity.yasha.Shibai;
import dev.kiso.ninkai.entity.yasha.Yakusha;
import dev.kiso.ninkai.entity.yasha.Yasha;
import dev.kiso.ninkai.entity.yasha.YashaItems;
import dev.kiso.ninkai.item.keshin.OmoteItems;
import dev.kiso.ninkai.keshin.Keshin;
import java.util.List;
import net.minecraft.world.item.ItemStack;

/** 破軍・名無。白い面の、伝説の忍。六つの星が灯った者の前にだけ現れる */
public final class Nanashi extends Yakusha {
    public Nanashi() {
        super(Hoshi.HAGUN, "nanashi");
    }

    @Override
    public NpcLook look() {
        return NpcLooks.compose("yasha_nanashi", "homura", 7);
    }

    @Override
    public ItemStack held() {
        return Nana.Sugata.HAJIME.stack();
    }

    @Override
    public ItemStack reward() {
        return YashaItems.NANASHI.toStack();
    }

    /** 忍刀と、白面（六柱目の化身・北辰の面） */
    @Override
    public List<ItemStack> okurimono() {
        return List.of(reward(), OmoteItems.ALL.get(Keshin.HOKUSHIN).toStack());
    }

    @Override
    public float health() {
        return 1380;
    }

    @Override
    public float attack() {
        return 18;
    }

    @Override
    public int arrivalTicks(boolean full) {
        return full ? 290 : 90;
    }

    @Override
    public int shiftTicks(int to) {
        return to == 2 ? 96 : 150;
    }

    @Override
    public int bowTicks() {
        return 64;
    }

    @Override
    public int farewellTicks() {
        return 470;
    }

    @Override
    public double distance() {
        return 12;
    }

    @Override
    public Shibai enter(Yasha self) {
        return new NanaShibai(self);
    }
}
