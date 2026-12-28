package dev.kiso.ninkai.client.input;

import com.mojang.blaze3d.platform.InputConstants;
import dev.kiso.ninkai.jutsu.School;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.KeyMapping;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import org.lwjgl.glfw.GLFW;

/** 忍モードのキー割り当て。名前は {@code key.ninkai.<x>}、設定画面では1つの分類にまとまる。 */
public final class NinjaKeys {
    private static final List<NinjaKey> ALL = new ArrayList<>();

    public static final NinjaKey MODE = key("mode", GLFW.GLFW_KEY_R, true);
    public static final NinjaKey BOOK = key("book", GLFW.GLFW_KEY_H, true);
    /** 15系統。添字は {@link School} の順 */
    public static final List<NinjaKey> SCHOOLS = schools();
    public static final NinjaKey WEAVE = key("weave", GLFW.GLFW_KEY_G, false);
    public static final NinjaKey DASH = key("dash", GLFW.GLFW_KEY_Q, false);
    public static final NinjaKey WIRE = key("wire", GLFW.GLFW_KEY_C, false);
    public static final NinjaKey GUARD = key("guard", GLFW.GLFW_KEY_F, false);
    public static final NinjaKey PREV = key("prev", GLFW.GLFW_KEY_Z, false);
    /** 刀の構え。はじめは PREV と同じ Z で、刀を手にしている間はこちらが先（しゃがんで押せば直前の術） */
    public static final NinjaKey KAMAE = key("kamae", GLFW.GLFW_KEY_Z, false);
    public static final NinjaKey CANCEL = key("cancel", GLFW.GLFW_KEY_X, false);
    public static final NinjaKey VIEW = key("view", GLFW.GLFW_KEY_V, false);
    public static final NinjaKey CHAKRA = key("chakra", GLFW.GLFW_KEY_LEFT_ALT, false);
    public static final NinjaKey LIST = key("list", GLFW.GLFW_KEY_TAB, false);
    /** 化身の面を着ける */
    public static final NinjaKey KESHIN = key("keshin", GLFW.GLFW_KEY_COMMA, false);
    public static final NinjaKey LOCK = add(new NinjaKey("lock", InputConstants.Type.MOUSE, GLFW.GLFW_MOUSE_BUTTON_MIDDLE, false));

    private NinjaKeys() {}

    private static List<NinjaKey> schools() {
        List<NinjaKey> list = new ArrayList<>();
        for (School s : School.values()) list.add(key("school_" + (s.ordinal() + 1), s.defaultKey, false));
        return List.copyOf(list);
    }

    private static NinjaKey key(String name, int code, boolean always) {
        return add(new NinjaKey(name, InputConstants.Type.KEYSYM, code, always));
    }

    private static NinjaKey add(NinjaKey k) {
        ALL.add(k);
        return k;
    }

    public static NinjaKey school(School s) {
        return SCHOOLS.get(s.ordinal());
    }

    public static List<NinjaKey> all() {
        return ALL;
    }

    /** 刀の構えと直前の術は、持っている物で使い分けるので同じキーでよい */
    static boolean shares(KeyMapping a, KeyMapping b) {
        return a == KAMAE && b == PREV || a == PREV && b == KAMAE;
    }

    static void register(RegisterKeyMappingsEvent e) {
        for (KeyMapping k : ALL) e.register(k);
    }

    /**
     * 初めのベータ版では口寄せが C だった。その設定が残っていて、C を使う別の忍のキーとぶつかる時だけ、今の初期値へ移す。
     * 遊ぶ人が自分で選んだ割り当て（ぶつからない物）には触らない。
     */
    static void settle(net.minecraft.client.Options options) {
        NinjaKey summon = school(School.KUCHIYOSE);
        InputConstants.Key old = InputConstants.Type.KEYSYM.getOrCreate(GLFW.GLFW_KEY_C);
        if (!summon.getKey().equals(old)) return;
        for (NinjaKey k : ALL) {
            if (k == summon || !k.getKey().equals(old)) continue;
            summon.setKey(summon.getDefaultKey());
            KeyMapping.resetMapping();
            options.save();
            return;
        }
    }
}
