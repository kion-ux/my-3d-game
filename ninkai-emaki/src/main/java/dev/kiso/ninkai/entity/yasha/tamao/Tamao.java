package dev.kiso.ninkai.entity.yasha.tamao;

import dev.kiso.ninkai.entity.look.NpcLook;
import dev.kiso.ninkai.entity.look.NpcLooks;
import dev.kiso.ninkai.entity.yasha.Hoshi;
import dev.kiso.ninkai.entity.yasha.Shibai;
import dev.kiso.ninkai.entity.yasha.Yakusha;
import dev.kiso.ninkai.entity.yasha.Yasha;
import dev.kiso.ninkai.entity.yasha.YashaItems;
import net.minecraft.world.item.ItemStack;

/** 廉貞・宵花火の玉緒。大凧に立って飛ぶ花火師。地から見上げているだけでは勝てない */
public final class Tamao extends Yakusha {
    public Tamao() {
        super(Hoshi.RENTEI, "tamao");
    }

    @Override
    public NpcLook look() {
        return NpcLooks.compose("yasha_tamao", "homura", 5);
    }

    @Override
    public ItemStack held() {
        return YashaItems.YOIHANABI.toStack();
    }

    @Override
    public ItemStack reward() {
        return YashaItems.YOIHANABI.toStack();
    }

    @Override
    public float health() {
        return 1120;
    }

    @Override
    public float attack() {
        return 15;
    }

    @Override
    public int arrivalTicks(boolean full) {
        return full ? TamaoShibai.KURU + 96 : 84;
    }

    @Override
    public int shiftTicks(int to) {
        return to == 2 ? 112 : 104;
    }

    @Override
    public int bowTicks() {
        return 72;
    }

    @Override
    public int farewellTicks() {
        return Sora.SENKOU_OWARI + 60;
    }

    @Override
    public int leaveTicks() {
        return 90;
    }

    @Override
    public double distance() {
        return 13;
    }

    @Override
    public Shibai enter(Yasha self) {
        return new TamaoShibai(self);
    }
}
