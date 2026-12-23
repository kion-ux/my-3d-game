package dev.shirushi.engine.gl;

import java.nio.ByteBuffer;

import static org.lwjgl.opengl.GL32C.*;

/** 描き込み先。色一枚と、必要なら深度。 */
public final class Fbo implements AutoCloseable {
    public final int colorFormat;
    public final boolean withDepth, linear;
    public int fbo, color, depth, width, height;

    /** @param colorFormat GL_RGBA16F など。0なら色なし（深度の複製専用）。 */
    public Fbo(int colorFormat, boolean withDepth, boolean linear) {
        this.colorFormat = colorFormat; this.withDepth = withDepth; this.linear = linear;
    }

    public Fbo resize(int w, int h) {
        w = Math.max(1, w); h = Math.max(1, h);
        if (fbo != 0 && w == width && h == height) return this;
        close();
        width = w; height = h;
        fbo = glGenFramebuffers();
        glBindFramebuffer(GL_FRAMEBUFFER, fbo);
        if (colorFormat != 0) {
            color = glGenTextures();
            glBindTexture(GL_TEXTURE_2D, color);
            boolean half = colorFormat == GL_RGBA16F || colorFormat == GL_RG16F || colorFormat == GL_R11F_G11F_B10F;
            int fmt = colorFormat == GL_RG16F ? GL_RG : (colorFormat == GL_R11F_G11F_B10F || colorFormat == GL_RGB8) ? GL_RGB : GL_RGBA;
            glTexImage2D(GL_TEXTURE_2D, 0, colorFormat, w, h, 0, fmt, half ? GL_HALF_FLOAT : GL_UNSIGNED_BYTE, (ByteBuffer) null);
            params(linear ? GL_LINEAR : GL_NEAREST);
            glFramebufferTexture2D(GL_FRAMEBUFFER, GL_COLOR_ATTACHMENT0, GL_TEXTURE_2D, color, 0);
        } else {
            glDrawBuffer(GL_NONE);
            glReadBuffer(GL_NONE);
        }
        if (withDepth) {
            depth = glGenTextures();
            glBindTexture(GL_TEXTURE_2D, depth);
            glTexImage2D(GL_TEXTURE_2D, 0, GL_DEPTH_COMPONENT32F, w, h, 0, GL_DEPTH_COMPONENT, GL_FLOAT, (ByteBuffer) null);
            params(GL_NEAREST);
            glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_COMPARE_MODE, GL_NONE);
            glFramebufferTexture2D(GL_FRAMEBUFFER, GL_DEPTH_ATTACHMENT, GL_TEXTURE_2D, depth, 0);
        }
        int st = glCheckFramebufferStatus(GL_FRAMEBUFFER);
        if (st != GL_FRAMEBUFFER_COMPLETE) throw new IllegalStateException("FBOが不完全: 0x" + Integer.toHexString(st));
        return this;
    }

    private static void params(int filter) {
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MIN_FILTER, filter);
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MAG_FILTER, filter);
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_WRAP_S, GL_CLAMP_TO_EDGE);
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_WRAP_T, GL_CLAMP_TO_EDGE);
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MAX_LEVEL, 0);
    }

    public void bind() {
        glBindFramebuffer(GL_FRAMEBUFFER, fbo);
        glViewport(0, 0, width, height);
    }

    public void bindColor(int unit) { glActiveTexture(GL_TEXTURE0 + unit); glBindTexture(GL_TEXTURE_2D, color); }

    public void bindDepth(int unit) { glActiveTexture(GL_TEXTURE0 + unit); glBindTexture(GL_TEXTURE_2D, depth); }

    public void clear(float r, float g, float b, float a) {
        bind();
        glColorMask(true, true, true, true);
        glClearColor(r, g, b, a);
        glClear(GL_COLOR_BUFFER_BIT);
    }

    @Override public void close() {
        if (fbo != 0) glDeleteFramebuffers(fbo);
        if (color != 0) glDeleteTextures(color);
        if (depth != 0) glDeleteTextures(depth);
        fbo = color = depth = 0;
    }
}
