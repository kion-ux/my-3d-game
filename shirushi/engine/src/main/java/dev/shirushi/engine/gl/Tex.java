package dev.shirushi.engine.gl;

import dev.shirushi.engine.res.ResourceSource;
import org.lwjgl.stb.STBImage;
import org.lwjgl.system.MemoryStack;
import org.lwjgl.system.MemoryUtil;

import java.nio.ByteBuffer;
import java.nio.IntBuffer;

import static org.lwjgl.opengl.GL32C.*;

/** 2Dテクスチャ。 */
public final class Tex implements AutoCloseable {
    public final int id, width, height;

    public Tex(int id, int width, int height) { this.id = id; this.width = width; this.height = height; }

    public static Tex load(ResourceSource src, String path, boolean linear, boolean repeat, boolean mipmap) {
        byte[] raw = src.bytes(path);
        ByteBuffer in = MemoryUtil.memAlloc(raw.length);
        in.put(raw).flip();
        try (MemoryStack st = MemoryStack.stackPush()) {
            IntBuffer w = st.mallocInt(1), h = st.mallocInt(1), c = st.mallocInt(1);
            ByteBuffer px = STBImage.stbi_load_from_memory(in, w, h, c, 4);
            if (px == null) throw new IllegalStateException("画像を読めません: " + path + " / " + STBImage.stbi_failure_reason());
            Tex t = of(px, w.get(0), h.get(0), linear, repeat, mipmap);
            STBImage.stbi_image_free(px);
            return t;
        } finally {
            MemoryUtil.memFree(in);
        }
    }

    public static Tex of(ByteBuffer rgba, int w, int h, boolean linear, boolean repeat, boolean mipmap) {
        int id = glGenTextures();
        glBindTexture(GL_TEXTURE_2D, id);
        glPixelStorei(GL_UNPACK_ALIGNMENT, 1); glPixelStorei(GL_UNPACK_ROW_LENGTH, 0);
        glPixelStorei(GL_UNPACK_SKIP_PIXELS, 0); glPixelStorei(GL_UNPACK_SKIP_ROWS, 0);
        glTexImage2D(GL_TEXTURE_2D, 0, GL_RGBA8, w, h, 0, GL_RGBA, GL_UNSIGNED_BYTE, rgba);
        int mag = linear ? GL_LINEAR : GL_NEAREST;
        int min = mipmap ? (linear ? GL_LINEAR_MIPMAP_LINEAR : GL_NEAREST_MIPMAP_LINEAR) : mag;
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MAG_FILTER, mag);
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MIN_FILTER, min);
        int wrap = repeat ? GL_REPEAT : GL_CLAMP_TO_EDGE;
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_WRAP_S, wrap);
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_WRAP_T, wrap);
        if (mipmap) glGenerateMipmap(GL_TEXTURE_2D);
        else glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MAX_LEVEL, 0);
        return new Tex(id, w, h);
    }

    public void bind(int unit) {
        glActiveTexture(GL_TEXTURE0 + unit);
        glBindTexture(GL_TEXTURE_2D, id);
    }

    @Override public void close() { glDeleteTextures(id); }
}
