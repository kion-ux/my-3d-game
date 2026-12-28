package dev.kiso.ninkai.entity.yasha.tetsu;

import dev.kiso.ninkai.entity.look.NpcLook;
import dev.kiso.ninkai.entity.look.NpcLooks;
import dev.kiso.ninkai.entity.yasha.Hoshi;
import dev.kiso.ninkai.entity.yasha.Shibai;
import dev.kiso.ninkai.entity.yasha.Yakusha;
import dev.kiso.ninkai.entity.yasha.Yasha;
import dev.kiso.ninkai.entity.yasha.YashaItems;
import net.minecraft.world.item.ItemStack;

/** 武曲・笈の鉄心。亡き七人の仲間の得物を背負い、誰も渡らない橋を三十年守っている大男 */
public final class Tetsushin extends Yakusha {
    public Tetsushin() {
        super(Hoshi.MUGOKU, "tetsushin");
    }

    @Override
    public NpcLook look() {
        return NpcLooks.compose("yasha_tetsushin", "homura", 6);
    }

    @Override
    public ItemStack held() {
        return Dougu.Te.KARA.stack();
    }

    @Override
    public ItemStack reward() {
        return YashaItems.NANATSUDOUGU.toStack();
    }

    @Override
    public float health() {
        return 1240;
    }

    @Override
    public float attack() {
        return 16;
    }

    @Override
    public int arrivalTicks(boolean full) {
        return full ? 250 : 84;
    }

    @Override
    public int shiftTicks(int to) {
        return to == 2 ? 112 : 120;
    }

    @Override
    public int bowTicks() {
        return 70;
    }

    @Override
    public int farewellTicks() {
        return 330;
    }

    @Override
    public double distance() {
        return 14;
    }

    @Override
    public Shibai enter(Yasha self) {
        return new TetsuShibai(self);
    }
}
