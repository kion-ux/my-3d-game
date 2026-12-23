package dev.kiso.ninkai.dev;

import com.mojang.blaze3d.pipeline.RenderTarget;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.channels.Channels;
import java.nio.channels.WritableByteChannel;
import java.nio.file.Path;
import java.util.concurrent.ArrayBlockingQueue;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.util.TimeSource;
import org.lwjgl.BufferUtils;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL12;

/**
 * 映像の撮影。撮っている間はゲームの時計（{@link Util#timeSource}）を「1枚描くごとに 1/fps 秒」進む物へ差し替える。
 * クライアント・内部サーバー・HUD のすべてがこの時計で動くので、描画がどれだけ遅くてもコマ落ちのない等速の映像になる。
 */
public final class FilmRecorder {
    private static TimeSource.NanoTimeSource real;
    private static volatile boolean active;
    private static volatile long base, shift, frames;
    private static double step;

    private final Process ffmpeg;
    private final WritableByteChannel pipe;
    private final ArrayBlockingQueue<ByteBuffer> free = new ArrayBlockingQueue<>(3), full = new ArrayBlockingQueue<>(4);
    private final Thread writer;
    private final int w, h;
    private final String name;
    private final SoundTrack sounds;
    private final long started = System.nanoTime();

    private static long now() {
        return active ? base + (long) (frames * step) : real.getAsLong() + shift;
    }

    FilmRecorder(Path out, String name, double fps, int crf) throws IOException {
        if (real == null) {
            real = Util.timeSource;
            Util.timeSource = FilmRecorder::now;
        }
        RenderTarget rt = Minecraft.getInstance().getMainRenderTarget();
        w = rt.width;
        h = rt.height;
        this.name = name;
        ffmpeg = new ProcessBuilder("ffmpeg", "-y", "-loglevel", "error", "-f", "rawvideo", "-pix_fmt", "bgra", "-s", w + "x" + h, "-r", String.valueOf(fps), "-i", "-",
            "-vf", "vflip", "-c:v", "libx264", "-preset", "veryfast", "-crf", String.valueOf(crf), "-pix_fmt", "yuv420p", out.resolve(name + ".mkv").toString())
            .redirectErrorStream(true).redirectOutput(out.resolve(name + ".ffmpeg.log").toFile()).start();
        pipe = Channels.newChannel(ffmpeg.getOutputStream());
        for (int i = 0; i < 3; i++) free.add(BufferUtils.createByteBuffer(w * h * 4));
        writer = new Thread(this::write, "film-writer");
        writer.setDaemon(true);
        writer.start();
        Minecraft.getInstance().gui.getChat().clearMessages(false);
        sounds = new SoundTrack(out, name, fps);
        long t = now();
        step = 1.0E9 / fps;
        frames = 0;
        base = t;
        active = true;
    }

    private void write() {
        try {
            while (true) {
                ByteBuffer b = full.take();
                if (b.capacity() == 0) return;
                b.rewind();
                while (b.hasRemaining()) pipe.write(b);
                free.add(b);
            }
        } catch (InterruptedException | IOException e) {
            NinkaiDev.LOG.error("[NKDEV] film write failed", e);
            for (int i = 0; i < 3; i++) free.offer(BufferUtils.createByteBuffer(w * h * 4));
        }
    }

    /** 1枚描き終えるごとに呼ぶ */
    void frame() {
        Minecraft.getInstance().getToasts().clear(); // バニラの進捗の知らせは映さない
        try {
            ByteBuffer b = free.take();
            b.clear();
            Minecraft.getInstance().getMainRenderTarget().bindRead();
            GL11.glPixelStorei(GL11.GL_PACK_ALIGNMENT, 4);
            GL11.glGetTexImage(GL11.GL_TEXTURE_2D, 0, GL12.GL_BGRA, GL11.GL_UNSIGNED_BYTE, b);
            full.put(b);
            sounds.frame(frames);
            frames++;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    void stop() {
        shift = now() - real.getAsLong(); // 先に実時計のずれを決めてから切り替える（逆だと一瞬だけ未来の時刻が見え、サーバーが止まる）
        active = false;
        sounds.close();
        try {
            full.put(ByteBuffer.allocate(0));
            writer.join(20_000);
            pipe.close();
            int code = ffmpeg.waitFor();
            NinkaiDev.log("film {} frames={} code={} real={}s", name, frames, code, (System.nanoTime() - started) / 1_000_000_000L);
        } catch (InterruptedException | IOException e) {
            NinkaiDev.LOG.error("[NKDEV] film close failed", e);
        }
    }
}
