package dev.kiso.ninkai.client.mise;

import dev.kiso.ninkai.sound.NkSounds;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.client.resources.language.I18n;

/** 画面の音と、銭の書き方 */
final class Zeni {
    private Zeni() {}

    static void play(String id, float volume, float pitch) {
        Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(NkSounds.of(id), pitch, volume));
    }

    /** 1,234 */
    static String number(long n) {
        String s = Long.toString(Math.abs(n));
        StringBuilder b = new StringBuilder(n < 0 ? "-" : "");
        for (int i = 0; i < s.length(); i++) {
            if (i > 0 && (s.length() - i) % 3 == 0) b.append(',');
            b.append(s.charAt(i));
        }
        return b.toString();
    }

    /** 1,234文 */
    static String mon(long n) {
        return I18n.get("mise.mon", number(n));
    }
}
