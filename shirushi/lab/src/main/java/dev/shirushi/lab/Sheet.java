package dev.shirushi.lab;

import javax.imageio.ImageIO;
import java.awt.Color;
import java.awt.Font;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import static org.lwjgl.opengl.GL32C.*;

/** 撮った絵を並べて一枚のPNGにする。 */
final class Sheet {
    private final List<BufferedImage> cells = new ArrayList<>();
    private final List<String> labels = new ArrayList<>();

    /** 今束ねているFBOの中身を読み取る。 */
    static BufferedImage grab(int w, int h) {
        ByteBuffer b = org.lwjgl.system.MemoryUtil.memAlloc(w * h * 4);
        glPixelStorei(GL_PACK_ALIGNMENT, 1);
        glReadPixels(0, 0, w, h, GL_RGBA, GL_UNSIGNED_BYTE, b);
        BufferedImage img = new BufferedImage(w, h, BufferedImage.TYPE_INT_RGB);
        int[] row = new int[w];
        for (int y = 0; y < h; y++) {
            int o = (h - 1 - y) * w * 4;
            for (int x = 0; x < w; x++, o += 4) row[x] = (b.get(o) & 255) << 16 | (b.get(o + 1) & 255) << 8 | (b.get(o + 2) & 255);
            img.setRGB(0, y, w, 1, row, 0, w);
        }
        org.lwjgl.system.MemoryUtil.memFree(b);
        return img;
    }

    void add(BufferedImage img, String label) { cells.add(img); labels.add(label); }

    void save(Path out, int cols) throws IOException {
        if (cells.isEmpty()) throw new IllegalStateException("撮影した絵がありません");
        int w = cells.get(0).getWidth(), h = cells.get(0).getHeight();
        cols = Math.max(1, Math.min(cols, cells.size()));
        int rows = (cells.size() + cols - 1) / cols, gap = cells.size() > 1 ? 3 : 0;
        BufferedImage img = new BufferedImage(cols * w + (cols - 1) * gap, rows * h + (rows - 1) * gap, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = img.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        g.setFont(new Font(Font.SANS_SERIF, Font.BOLD, Math.max(11, h / 26)));
        for (int i = 0; i < cells.size(); i++) {
            int x = (i % cols) * (w + gap), y = (i / cols) * (h + gap);
            g.drawImage(cells.get(i), x, y, null);
            String s = labels.get(i);
            if (s != null && !s.isEmpty()) {
                int tw = g.getFontMetrics().stringWidth(s), th = g.getFontMetrics().getHeight();
                g.setColor(new Color(0, 0, 0, 150));
                g.fillRect(x, y + h - th - 2, tw + 10, th + 2);
                g.setColor(Color.WHITE);
                g.drawString(s, x + 5, y + h - 6);
            }
        }
        g.dispose();
        if (out.toAbsolutePath().getParent() != null) Files.createDirectories(out.toAbsolutePath().getParent());
        ImageIO.write(img, "png", out.toFile());
        System.out.println("保存 " + out.toAbsolutePath() + "  " + img.getWidth() + "x" + img.getHeight());
    }
}
