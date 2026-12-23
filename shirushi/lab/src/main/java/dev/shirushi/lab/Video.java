package dev.shirushi.lab;

import java.awt.image.BufferedImage;
import java.io.BufferedOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;

/** 撮ったコマを ffmpeg へ流して mp4 にする。 */
final class Video implements AutoCloseable {
    private final Process p;
    private final OutputStream out;
    private final Path file;
    private final byte[] row;
    private final int w, h;
    int frames;

    Video(Path file, int w, int h, int fps) throws IOException {
        this.file = file; this.w = w & ~1; this.h = h & ~1;
        Files.createDirectories(file.toAbsolutePath().getParent());
        p = new ProcessBuilder("ffmpeg", "-y", "-loglevel", "error", "-f", "rawvideo", "-pix_fmt", "rgb24", "-s", this.w + "x" + this.h, "-r", "" + fps, "-i", "-",
                "-c:v", "libx264", "-preset", "medium", "-crf", "17", "-pix_fmt", "yuv420p", "-movflags", "+faststart", file.toString()).inheritIO().redirectInput(ProcessBuilder.Redirect.PIPE).start();
        out = new BufferedOutputStream(p.getOutputStream(), 1 << 20);
        row = new byte[this.w * 3];
    }

    void add(BufferedImage im) throws IOException {
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) { int c = im.getRGB(x, y); row[x * 3] = (byte) (c >> 16); row[x * 3 + 1] = (byte) (c >> 8); row[x * 3 + 2] = (byte) c; }
            out.write(row);
        }
        frames++;
    }

    @Override public void close() throws Exception {
        out.close();
        if (p.waitFor() != 0) throw new IOException("ffmpeg が失敗しました");
        System.out.println("保存 " + file.toAbsolutePath() + "  " + w + "x" + h + "  " + frames + "コマ");
    }
}
