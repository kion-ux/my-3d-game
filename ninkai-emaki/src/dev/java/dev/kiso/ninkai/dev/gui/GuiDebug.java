package dev.kiso.ninkai.dev.gui;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;

/** 台本から使う画面の操作。`call dev.kiso.ninkai.dev.gui.GuiDebug#drag x y x2 y2 [離さない]` */
public final class GuiDebug {
    private GuiDebug() {}

    public static void drag(String[] a) {
        Screen s = Minecraft.getInstance().screen;
        double x = Double.parseDouble(a[0]), y = Double.parseDouble(a[1]), x2 = Double.parseDouble(a[2]), y2 = Double.parseDouble(a[3]);
        s.mouseClicked(x, y, 0);
        for (int i = 1; i <= 10; i++) s.mouseDragged(x + (x2 - x) * i / 10, y + (y2 - y) * i / 10, 0, (x2 - x) / 10, (y2 - y) / 10);
        if (a.length < 5) s.mouseReleased(x2, y2, 0);
    }

    public static void release(String[] a) {
        Minecraft.getInstance().screen.mouseReleased(Double.parseDouble(a[0]), Double.parseDouble(a[1]), 0);
    }

    /** 修飾キーつきの入力 */
    public static void key(String[] a) {
        Minecraft.getInstance().screen.keyPressed(Integer.parseInt(a[0]), 0, Integer.parseInt(a[1]));
    }

    /** 言語を替えて読み直す */
    public static void lang(String[] a) {
        Minecraft mc = Minecraft.getInstance();
        mc.getLanguageManager().setSelected(a[0]);
        mc.options.languageCode = a[0];
        mc.reloadResourcePacks();
    }
}
