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

    /** call …ItemDebug#tab souzou: 創造の持ち物欄を、この札を開いた形で出す */
    public static void tab(String[] a) throws ReflectiveOperationException {
        Field f = net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen.class.getDeclaredField("selectedTab");
        f.setAccessible(true);
        f.set(null, net.minecraft.core.registries.BuiltInRegistries.CREATIVE_MODE_TAB.get(net.minecraft.resources.ResourceLocation.parse(a[0].indexOf(':') < 0 ? "ninkai:" + a[0] : a[0])));
        Minecraft mc = Minecraft.getInstance();
        mc.setScreen(new net.minecraft.client.gui.screens.inventory.InventoryScreen(mc.player));
    }

    private static void set(MouseHandler m, String name, double v) throws ReflectiveOperationException {
        Field f = MouseHandler.class.getDeclaredField(name);
        f.setAccessible(true);
        f.setDouble(m, v);
    }
}
