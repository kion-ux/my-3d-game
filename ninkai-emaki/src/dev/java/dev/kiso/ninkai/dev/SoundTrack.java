package dev.kiso.ninkai.dev;

import java.io.IOException;
import java.io.InputStream;
import java.io.PrintWriter;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.Sound;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.sound.PlaySoundEvent;
import net.neoforged.neoforge.common.NeoForge;

/** 撮影中に鳴った音（時刻・種類・位置・大きさ）と聞き手の向きを書き出す。{@code tools/dev/film_audio.py} がこれを元に音声を組み立てる。 */
final class SoundTrack {
    private final PrintWriter events, listener;
    private final Path files;
    private final double fps;
    private long frame;

    SoundTrack(Path out, String name, double fps) throws IOException {
        this.fps = fps;
        files = out.resolve("sounds");
        events = new PrintWriter(Files.newBufferedWriter(out.resolve(name + ".sounds.tsv")));
        listener = new PrintWriter(Files.newBufferedWriter(out.resolve(name + ".listener.tsv")));
        NeoForge.EVENT_BUS.addListener(this::played);
    }

    void frame(long n) {
        frame = n;
        Camera c = Minecraft.getInstance().gameRenderer.getMainCamera();
        Vec3 p = c.getPosition();
        listener.printf(Locale.ROOT, "%.4f\t%.3f\t%.3f\t%.3f\t%.4f\t%.4f\t%.4f%n", n / fps, p.x, p.y, p.z, c.getLeftVector().x, c.getLeftVector().y, c.getLeftVector().z);
    }

    private void played(PlaySoundEvent e) {
        SoundInstance s = e.getSound();
        if (s == null) return;
        Minecraft mc = Minecraft.getInstance();
        ResourceLocation path = null;
        float volume = 1F, pitch = 1F, range = 16F;
        if (s.resolve(mc.getSoundManager()) != null && s.getSound() != null) {
            Sound f = s.getSound();
            path = f.getPath();
            volume = s.getVolume();
            pitch = s.getPitch();
            range = Math.max(volume, 1F) * f.getAttenuationDistance();
            Path to = files.resolve(path.getNamespace()).resolve(path.getPath());
            if (!Files.exists(to)) {
                try (InputStream in = mc.getResourceManager().open(path)) {
                    Files.createDirectories(to.getParent());
                    Files.copy(in, to);
                } catch (IOException x) {
                    path = null;
                }
            }
        }
        events.printf(Locale.ROOT, "%.4f\t%s\t%s\t%.4f\t%.4f\t%.2f\t%.3f\t%.3f\t%.3f\t%s\t%s%n", frame / fps, s.getLocation(), path == null ? "-" : path.getNamespace() + "/" + path.getPath(), volume, pitch,
            s.getAttenuation() == SoundInstance.Attenuation.NONE ? 0F : range, s.getX(), s.getY(), s.getZ(), s.isRelative(), s.getSource().getName());
    }

    void close() {
        events.close();
        listener.close();
    }
}
