package dev.kiso.ninkai.dev;

import com.mojang.blaze3d.pipeline.RenderTarget;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.channels.Channels;
import java.nio.channels.WritableByteChannel;
import java.nio.file.Path;
import java.util.BitSet;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.locks.LockSupport;
import javax.annotation.Nullable;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.server.IntegratedServer;
import net.minecraft.util.TimeSource;
import org.lwjgl.BufferUtils;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL12;

/**
 * 映像の撮影。撮っている間はゲームの時計（{@link Util#timeSource}）を「1枚描くごとに 1/fps 秒」進む物へ差し替える。
 * クライアント・内部サーバー・HUD のすべてがこの時計で動くので、描画がどれだけ遅くてもコマ落ちのない等速の映像になる。
 * 使うコマが決まっている時は {@code picks} で渡すと、ほかのコマは描かずに時計だけ進める（一覧を作る時に数倍速い）。
 */
public final class FilmRecorder {
    private static TimeSource.NanoTimeSource real;
    private static volatile boolean active;
    private static volatile long base, shift, frames;
    private static double step;
    /** 内部サーバーが終えた tick の数 */
    static volatile int serverTicks;
    private static int serverBase;

    private final Process ffmpeg;
    private final WritableByteChannel pipe;
    private final ArrayBlockingQueue<ByteBuffer> free = new ArrayBlockingQueue<>(3), full = new ArrayBlockingQueue<>(4);
    private final Thread writer;
    private final int w, h;
    private final String name;
    private final SoundTrack sounds;
    private final long started = System.nanoTime();
    @Nullable private final BitSet picks;

    private static long now() {
        return active ? base + (long) (frames * step) : real.getAsLong() + shift;
    }

    /** 時計を「1枚ごとに 1/fps 秒」へ切り替える */
    static void clock(double fps) {
        if (real == null) {
            real = Util.timeSource;
            Util.timeSource = FilmRecorder::now;
        }
        long t = now();
        step = 1.0E9 / fps;
        frames = 0;
        base = t;
        serverBase = serverTicks;
        active = true;
    }

    static void unclock() {
        shift = now() - real.getAsLong(); // 先に実時計のずれを決めてから切り替える（逆だと一瞬だけ未来の時刻が見え、サーバーが止まる）
        active = false;
    }

    /** 描かずに1枚ぶん進める。一瞬で過ぎるので、内部サーバーが同じ所まで来るのを待つ */
    static void advance() {
        frames++;
        IntegratedServer s = Minecraft.getInstance().getSingleplayerServer();
        if (s == null) return;
        int want = serverBase + (int) (frames * step / 1.0E9 * s.tickRateManager().tickrate()) - 1;
        long limit = System.nanoTime() + 250_000_000L;
        while (serverTicks < want && System.nanoTime() < limit) LockSupport.parkNanos(200_000L);
    }

    FilmRecorder(Path out, String name, double fps, int crf, @Nullable BitSet picks) throws IOException {
        this.picks = picks;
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
        clock(fps);
        Minecraft.getInstance().noRender = !needed();
    }

    /** 次の1枚を描くか。使うコマの1つ前も描いておくと、なめらかに追従する物（揺れ・手の遅れ）が落ち着く */
    private boolean needed() {
        return picks == null || picks.get((int) frames) || picks.get((int) frames + 1);
    }

    /** 描かなかった1枚 */
    void skip() {
        sounds.frame(frames);
        advance();
        Minecraft.getInstance().noRender = !needed();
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
        if (picks != null && !picks.get((int) frames)) {
            sounds.frame(frames);
            frames++;
            Minecraft.getInstance().noRender = !needed();
            return;
        }
        try {
            ByteBuffer b = free.take();
            b.clear();
            Minecraft.getInstance().getMainRenderTarget().bindRead();
            GL11.glPixelStorei(GL11.GL_PACK_ALIGNMENT, 4);
            GL11.glGetTexImage(GL11.GL_TEXTURE_2D, 0, GL12.GL_BGRA, GL11.GL_UNSIGNED_BYTE, b);
            full.put(b);
            sounds.frame(frames);
            frames++;
            Minecraft.getInstance().noRender = !needed();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    void stop() {
        unclock();
        Minecraft.getInstance().noRender = false;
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
