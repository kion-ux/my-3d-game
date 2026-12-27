package dev.kiso.ninkai.entity.yasha;

import com.mojang.serialization.Codec;
import java.util.Locale;
import javax.annotation.Nullable;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.util.StringRepresentable;

/** 北斗の七つの座。並びは柄杓の口から柄の先へ。番号は保存と通信に使うので入れ替えない */
public enum Hoshi implements StringRepresentable {
    DONROU(15), KOMON(25), ROKUSON(35), MONGOKU(45), RENTEI(60), MUGOKU(75), HAGUN(90);

    public static final Hoshi[] ALL = values();
    public static final Codec<Hoshi> CODEC = StringRepresentable.fromEnum(Hoshi::values);
    /** 七つすべて */
    public static final int FULL = (1 << ALL.length) - 1;

    /** 挑むのにちょうどよい忍レベル */
    public final int level;

    Hoshi(int level) {
        this.level = level;
    }

    public int bit() {
        return 1 << ordinal();
    }

    /** 星の名（貪狼） */
    public MutableComponent title() {
        return Component.translatable("hoshi.ninkai." + getSerializedName());
    }

    public static Hoshi at(int i) {
        return ALL[Math.floorMod(i, ALL.length)];
    }

    @Nullable
    public static Hoshi of(String id) {
        for (Hoshi h : ALL) if (h.getSerializedName().equals(id)) return h;
        return null;
    }

    @Override
    public String getSerializedName() {
        return name().toLowerCase(Locale.ROOT);
    }
}
