package dev.kiso.ninkai.dev;

import dev.kiso.ninkai.client.anim.human.HumanAnimator;
import dev.kiso.ninkai.jutsu.HandSign;
import dev.kiso.ninkai.util.NkId;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;

/**
 * 動きの確認用。台本から {@code call dev.kiso.ninkai.dev.AnimDebug#名前 引数…} で呼ぶ。
 * <pre>
 * sign tora          その印で固定（off で解除）
 * clip cast_palm 1.8 クリップの1コマで固定（off で解除）
 * play cast_palm     1回再生
 * </pre>
 */
public final class AnimDebug {
    private AnimDebug() {}

    private static LocalPlayer me() {
        return Minecraft.getInstance().player;
    }

    public static void sign(String[] a) {
        HandSign s = null;
        for (HandSign v : HandSign.values()) if (v.getSerializedName().equals(a[0])) s = v;
        HumanAnimator.of(me()).freeze(me(), s, null, 0F);
    }

    public static void clip(String[] a) {
        boolean off = a[0].equals("off");
        HumanAnimator.of(me()).freeze(me(), null, off ? null : NkId.of(a[0]), off ? 0F : Float.parseFloat(a[1]));
    }

    public static void play(String[] a) {
        HumanAnimator.of(me()).play(me(), NkId.of(a[0]), a.length > 1 ? Float.parseFloat(a[1]) : 1F);
    }
}
