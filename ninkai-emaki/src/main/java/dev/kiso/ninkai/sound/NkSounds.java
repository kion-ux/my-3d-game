package dev.kiso.ninkai.sound;

import dev.kiso.ninkai.util.NkId;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/**
 * 効果音の窓口。レジストリ登録は不要で、{@code src/main/sounds/<分野>.json} に定義を書けば ID だけで鳴らせる。
 * 例: {@code NkSounds.play(level, pos, "katon.burst_large", 1.5F, 1F)}
 */
public final class NkSounds {
    private static final Map<String, SoundEvent> CACHE = new ConcurrentHashMap<>();

    private NkSounds() {}

    public static SoundEvent of(String id) {
        return CACHE.computeIfAbsent(id, k -> SoundEvent.createVariableRangeEvent(NkId.of(k)));
    }

    /** サーバーから呼ぶと周囲全員に聞こえる。クライアントから呼んだ場合はその場だけ。volume&gt;1 で到達距離が伸びる */
    public static void play(Level level, Vec3 pos, String id, float volume, float pitch) {
        if (level.isClientSide) {
            level.playLocalSound(pos.x, pos.y, pos.z, of(id), SoundSource.PLAYERS, volume, pitch, false);
        } else {
            level.playSound(null, pos.x, pos.y, pos.z, of(id), SoundSource.PLAYERS, volume, pitch);
        }
    }

    /** ピッチを ±jitter 揺らす */
    public static void play(Level level, Vec3 pos, String id, float volume, float pitch, float jitter) {
        play(level, pos, id, volume, pitch + (level.random.nextFloat() * 2F - 1F) * jitter);
    }

    public static void play(Entity at, String id, float volume, float pitch) {
        play(at.level(), at.position().add(0, at.getBbHeight() * 0.5, 0), id, volume, pitch);
    }
}
