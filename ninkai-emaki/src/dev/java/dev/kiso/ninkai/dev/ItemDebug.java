package dev.kiso.ninkai.dev;

import java.lang.reflect.Field;
import net.minecraft.client.Minecraft;
import net.minecraft.client.MouseHandler;

/** 持ち物欄の確認用: 台本から call dev.kiso.ninkai.dev.ItemDebug#hover x y（GUI座標）でマウスを置く */
public final class ItemDebug {
    private ItemDebug() {}

    public static void hover(String[] a) throws ReflectiveOperationException {
        Minecraft mc = Minecraft.getInstance();
        double k = (double) mc.getWindow().getScreenWidth() / mc.getWindow().getGuiScaledWidth();
        set(mc.mouseHandler, "xpos", Double.parseDouble(a[0]) * k);
        set(mc.mouseHandler, "ypos", Double.parseDouble(a[1]) * k);
    }

    private static void set(MouseHandler m, String name, double v) throws ReflectiveOperationException {
        Field f = MouseHandler.class.getDeclaredField(name);
        f.setAccessible(true);
        f.setDouble(m, v);
    }
}
