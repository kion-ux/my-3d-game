package dev.kiso.ninkai.client.sound;

import dev.kiso.ninkai.sound.NkSounds;
import java.util.function.BooleanSupplier;
import java.util.function.DoubleSupplier;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;

/**
 * 実体に付いて鳴り続ける音（溜め・竜巻・飛ぶ火の玉）。alive が偽になると切れずになめらかに消える。
 *
 * <pre>{@code LoopSound.follow(e, "futon.senpuujin.loop", 1.2F, () -> !e.ending()).pitch(() -> 0.9 + 0.2 * level); }</pre>
 */
public final class LoopSound extends AbstractTickableSoundInstance {
    private final Entity on;
    private final BooleanSupplier alive;
    private final float loud;
    private DoubleSupplier tone = () -> 1, swell = () -> 1;
    private float in, out = 1;
    private int fadeIn = 5, fadeOut = 8;

    private LoopSound(Entity on, String id, float loud, BooleanSupplier alive) {
        super(NkSounds.of(id), SoundSource.PLAYERS, SoundInstance.createUnseededRandom());
        this.on = on;
        this.alive = alive;
        this.loud = loud;
        looping = true;
        delay = 0;
        volume = 0.001F;
        place();
    }

    /** 鳴らし始める。loud は音量（1を超えると遠くまで届く） */
    public static LoopSound follow(Entity on, String id, float loud, BooleanSupplier alive) {
        LoopSound s = new LoopSound(on, id, loud, alive);
        // 高さや膨らみを続けて指定できるよう、鳴らすのは次の手番に回す
        Minecraft.getInstance().tell(() -> Minecraft.getInstance().getSoundManager().play(s));
        return s;
    }

    public LoopSound pitch(DoubleSupplier v) {
        tone = v;
        return this;
    }

    public LoopSound swell(DoubleSupplier v) {
        swell = v;
        return this;
    }

    /** 立ち上がりと消え際の長さ（tick） */
    public LoopSound fade(int in, int out) {
        fadeIn = Math.max(1, in);
        fadeOut = Math.max(1, out);
        return this;
    }

    private void place() {
        x = on.getX();
        y = on.getY() + on.getBbHeight() * 0.5;
        z = on.getZ();
    }

    @Override
    public boolean canStartSilent() {
        return true;
    }

    @Override
    public void tick() {
        if (on.isRemoved() || !alive.getAsBoolean()) {
            out -= 1F / fadeOut;
            if (out <= 0) {
                stop();
                return;
            }
        } else {
            place();
        }
        in = Math.min(1, in + 1F / fadeIn);
        volume = Math.max(0.0001F, loud * in * out * (float) swell.getAsDouble());
        pitch = (float) tone.getAsDouble();
    }
}
