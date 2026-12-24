package dev.kiso.ninkai.jutsu.hiden;

import dev.kiso.ninkai.util.NkId;
import java.util.Locale;
import javax.annotation.Nullable;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

/**
 * 秘伝の流派。流派ごとに得物がひとつ決まっていて、秘伝の術はその得物を利き手に持っている時だけ使える。
 * 術は {@code Jutsu.props(School.HIDEN, …).style(HidenStyle.SUMIZOME)} で流派に入れる。
 * 言語キー: {@code style.ninkai.<id>}（流派の名）
 */
public enum HidenStyle {
    /** 大筆 */
    SUMIZOME("oofude", 0x17141C, 0xC23A2C, 0xF3EAD6),
    /** 長針と短針 */
    JUUNIKOKU("kokushin", 0x3A2A10, 0xC79A45, 0xF7E6A8),
    /** 鏡の破片 */
    KYOUEI("kagamiba", 0x24313C, 0xA9C4CF, 0xF6FBFF),
    /** 吹き流しの槍 */
    HIRYUU("hiryuusou", 0x5A0F12, 0xE0402A, 0xFFD27A);

    public final String id = name().toLowerCase(Locale.ROOT);
    /** 得物の登録名 */
    public final ResourceLocation weapon;
    public final int dark, main, bright;

    HidenStyle(String weapon, int dark, int main, int bright) {
        this.weapon = NkId.of(weapon);
        this.dark = dark;
        this.main = main;
        this.bright = bright;
    }

    /** 流派の得物。まだ登録されていなければ null */
    @Nullable
    public Item item() {
        return BuiltInRegistries.ITEM.getOptional(weapon).orElse(null);
    }

    public boolean is(ItemStack stack) {
        return !stack.isEmpty() && stack.getItem() == item();
    }

    /** 得物を利き手に構えているか */
    public boolean wields(LivingEntity who) {
        return is(who.getMainHandItem());
    }

    public MutableComponent displayName() {
        return Component.translatable("style.ninkai." + id);
    }
}
