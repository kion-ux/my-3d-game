package dev.kiso.ninkai.entity.yasha.kenkai;

import dev.kiso.ninkai.entity.look.NpcLook;
import dev.kiso.ninkai.entity.look.NpcLooks;
import dev.kiso.ninkai.entity.yasha.Hoshi;
import dev.kiso.ninkai.entity.yasha.Shibai;
import dev.kiso.ninkai.entity.yasha.Yakusha;
import dev.kiso.ninkai.entity.yasha.Yasha;
import dev.kiso.ninkai.entity.yasha.YashaItems;
import net.minecraft.world.item.ItemStack;

/** 文曲・言霊の硯海。書いた字が本当になる老書家。読めれば避けられ、読み違えれば当たる */
public final class Kenkai extends Yakusha {
    public Kenkai() {
        super(Hoshi.MONGOKU, "kenkai");
    }

    @Override
    public NpcLook look() {
        return NpcLooks.compose("yasha_kenkai", "homura", 4);
    }

    @Override
    public ItemStack held() {
        return YashaItems.KENKAI.toStack();
    }

    @Override
    public ItemStack reward() {
        return YashaItems.KENKAI.toStack();
    }

    @Override
    public float health() {
        return 930;
    }

    @Override
    public float attack() {
        return 13;
    }

    @Override
    public int arrivalTicks(boolean full) {
        return full ? 212 : 70;
    }

    @Override
    public int shiftTicks(int to) {
        return to == 2 ? 104 : 96;
    }

    @Override
    public int bowTicks() {
        return 76;
    }

    @Override
    public int farewellTicks() {
        return 236;
    }

    @Override
    public Shibai enter(Yasha self) {
        return new KenShibai(self);
    }
}
