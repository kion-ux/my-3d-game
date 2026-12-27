package dev.kiso.ninkai.client.yasha;

import dev.kiso.ninkai.sound.NkSounds;
import java.util.function.BooleanSupplier;
import java.util.function.DoubleSupplier;
import javax.annotation.Nullable;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.neoforged.neoforge.client.event.SelectMusicEvent;
import net.neoforged.neoforge.common.NeoForge;

/**
 * 果たし合いの曲。同時に鳴るのはいつも一曲だけで、次を始めると前は引いていく。音量は「音楽」のつまみに従う。
 * 鳴っている間、ゲームの曲は黙る。{@link #breath} で、舞台に合わせて曲に息を止めさせられる。
 */
public final class Kyoku {
    @Nullable private static Voice now;
    private static DoubleSupplier breath = () -> 1;

    private Kyoku() {}

    static void init() {
        NeoForge.EVENT_BUS.addListener(SelectMusicEvent.class, e -> {
            if (now != null) e.overrideMusic(null);
        });
    }

    /** 流し始める。alive が偽になると自分で引いていく。同じ曲が鳴っていれば何もしない */
    public static void play(String id, float loud, int in, int out, BooleanSupplier alive) {
        if (now != null && now.name.equals(id) && !now.leaving) return;
        stop(18);
        now = new Voice(id, loud, in, out, alive);
        Voice v = now;
        Minecraft.getInstance().tell(() -> Minecraft.getInstance().getSoundManager().play(v));
    }

    /** 一度だけ流して終わる曲（別れの一節） */
    public static void once(String id, float loud) {
        stop(18);
        Minecraft.getInstance().getSoundManager().play(new SimpleSoundInstance(NkSounds.of(id).getLocation(), SoundSource.MUSIC, loud, 1, SoundInstance.createUnseededRandom(), false, 0, SoundInstance.Attenuation.NONE, 0, 0, 0, true));
    }

    /** 曲に合わせて一打だけ鳴らす（拍で動く戦いの太鼓）。曲は止めない */
    public static void hit(String id, float loud, float pitch) {
        Minecraft.getInstance().getSoundManager().play(new SimpleSoundInstance(NkSounds.of(id).getLocation(), SoundSource.MUSIC, loud, pitch, SoundInstance.createUnseededRandom(), false, 0, SoundInstance.Attenuation.NONE, 0, 0, 0, true));
    }

    /** ticks かけて引く */
    public static void stop(int ticks) {
        if (now == null) return;
        now.leaving = true;
        now.fadeOut = Math.max(1, ticks);
        now = null;
    }

    /** 曲の息。1=ふつう 0=黙る。毎 tick 読まれ、なめらかに追いかける */
    public static void breath(DoubleSupplier v) {
        breath = v;
    }

    static void clear() {
        stop(1);
        breath = () -> 1;
    }

    private static final class Voice extends AbstractTickableSoundInstance {
        private final String name;
        private final float loud;
        private final BooleanSupplier alive;
        private final int fadeIn;
        private int fadeOut;
        private float in, out = 1, air = 1;
        private boolean leaving;

        Voice(String id, float loud, int in, int out, BooleanSupplier alive) {
            super(NkSounds.of(id), SoundSource.MUSIC, SoundInstance.createUnseededRandom());
            name = id;
            this.loud = loud;
            this.alive = alive;
            fadeIn = Math.max(1, in);
            fadeOut = Math.max(1, out);
            looping = true;
            delay = 0;
            relative = true;
            attenuation = Attenuation.NONE;
            volume = 0.001F;
        }

        @Override
        public boolean canStartSilent() {
            return true;
        }

        @Override
        public void tick() {
            if (!leaving && !alive.getAsBoolean()) {
                leaving = true;
                if (now == this) now = null;
            }
            if (leaving && (out -= 1F / fadeOut) <= 0) {
                stop();
                return;
            }
            in = Math.min(1, in + 1F / fadeIn);
            float to = (float) breath.getAsDouble();
            air += Mth.clamp(to - air, -0.10F, 0.05F);
            volume = Math.max(0.0001F, loud * in * out * out * air);
        }
    }
}
