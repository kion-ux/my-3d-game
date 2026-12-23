package dev.kiso.ninkai.client.gui.kit;

import com.mojang.blaze3d.platform.InputConstants;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import javax.annotation.Nullable;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.language.I18n;

/** 「いま割り当てられているキー」の札に書く文字。設定で変えられたら、画面の案内も必ず変わる。 */
public final class KeyLabels {
    private static final Map<String, Entry> CACHE = new HashMap<>();
    private static int epoch = -1;

    private static final class Entry {
        KeyMapping mapping;
        InputConstants.Key key;
        String label;
        String fallback;
    }

    private KeyLabels() {}

    /**
     * @param mapping  KeyMapping の名前。例 {@code key.ninkai.mode}
     * @param fallback その名前のキーが無い時に出す文字
     */
    public static String of(String mapping, String fallback) {
        return entry(mapping, fallback).label;
    }

    /** マウスのボタンなら 0=左 1=右 2=中 …、キーボードなら -1 */
    public static int mouse(String mapping) {
        Entry e = entry(mapping, "");
        return e.key != null && e.key.getType() == InputConstants.Type.MOUSE ? e.key.getValue() : -1;
    }

    private static Entry entry(String name, String fallback) {
        if (epoch != Kit.epoch()) {
            epoch = Kit.epoch();
            CACHE.clear();
        }
        Entry e = CACHE.get(name);
        if (e == null) {
            e = new Entry();
            e.mapping = find(name);
            e.fallback = fallback;
            CACHE.put(name, e);
        }
        InputConstants.Key now = e.mapping == null ? null : e.mapping.getKey();
        if (e.label == null || e.key != now) {
            e.key = now;
            e.label = now == null ? e.fallback : shorten(now);
        }
        return e;
    }

    @Nullable
    private static KeyMapping find(String name) {
        for (KeyMapping k : Minecraft.getInstance().options.keyMappings) if (k.getName().equals(name)) return k;
        return null;
    }

    /** 札に収まる短い書き方にする */
    private static String shorten(InputConstants.Key key) {
        if (key.equals(InputConstants.UNKNOWN)) return "—";
        String alt = "hud.ninkai.key." + key.getName();
        if (I18n.exists(alt)) return I18n.get(alt);
        String s = key.getDisplayName().getString();
        return s.length() == 1 ? s.toUpperCase(Locale.ROOT) : s;
    }
}
