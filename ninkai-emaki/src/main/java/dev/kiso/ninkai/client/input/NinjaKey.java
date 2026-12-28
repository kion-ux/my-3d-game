package dev.kiso.ninkai.client.input;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.KeyMapping;
import net.neoforged.neoforge.client.settings.KeyModifier;

/**
 * 忍モード用のキー。押した瞬間・離した瞬間を取りこぼさず数える。
 * 同じキーに割り当てられたバニラや他MODの動作を、有効な間だけ {@link KeyRouter} が黙らせる。
 */
public final class NinjaKey extends KeyMapping {
    public static final String CATEGORY = "key.categories.ninkai";

    /** 忍モードでなくても効くキー（切替・忍の書） */
    private final boolean always;
    private int presses;
    private boolean raw;

    NinjaKey(String name, InputConstants.Type type, int code, boolean always) {
        super("key.ninkai." + name, always ? NinjaKeyContext.WORLD : NinjaKeyContext.NINJA, type, code, CATEGORY);
        this.always = always;
    }

    public boolean usable() {
        return always ? NinjaKeyContext.WORLD.isActive() : NinjaKeyContext.NINJA.isActive();
    }

    /** 修飾キーつきの割り当ては、その修飾が押されている時だけ反応する */
    boolean accepts(InputConstants.Key key) {
        return getKey().equals(key) && !isUnbound() && (getKeyModifier() == KeyModifier.NONE || getKeyModifier().isActive(getKeyConflictContext()));
    }

    void press() {
        presses++;
        raw = true;
    }

    /** 押された回数を1つ受け取る */
    public boolean takePress() {
        if (presses == 0) return false;
        presses--;
        return true;
    }

    void forget() {
        presses = 0;
        raw = false;
        super.setDown(false);
    }

    @Override
    public void setDown(boolean down) {
        super.setDown(down);
        raw = down;
    }

    /** 忍モードの外では、物理的に押されていても押していない扱いにする */
    @Override
    public boolean isDown() {
        return raw && usable();
    }

    @Override
    public boolean same(KeyMapping other) {
        if (NinjaKeys.shares(this, other)) return false;
        return other instanceof NinjaKey && super.same(other);
    }
}
