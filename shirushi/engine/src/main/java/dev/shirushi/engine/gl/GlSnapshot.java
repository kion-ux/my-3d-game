package dev.shirushi.engine.gl;

import org.lwjgl.system.MemoryStack;

import java.nio.FloatBuffer;
import java.nio.IntBuffer;

import static org.lwjgl.opengl.GL32C.*;

/**
 * GLの状態を丸ごと覚えて元に戻す。
 * Minecraft は GlStateManager に状態を控えているので、実際の状態を元通りにすれば控えとのずれが起きない。
 */
public final class GlSnapshot {
    private static final int UNITS = 8;

    private int program, vao, vbo, drawFbo, readFbo, activeTexture;
    private final int[] viewport = new int[4], scissor = new int[4], tex2d = new int[UNITS];
    private boolean blend, depthTest, cull, scissorTest, stencil, polyOffset, depthMask;
    private int blendSrcRgb, blendDstRgb, blendSrcA, blendDstA, blendEqRgb, blendEqA, depthFunc, cullMode, unpackAlign, unpackRow, unpackSkipP, unpackSkipR;
    private final boolean[] colorMask = new boolean[4];
    private final float[] clear = new float[4];

    public GlSnapshot capture() {
        try (MemoryStack st = MemoryStack.stackPush()) {
            IntBuffer i4 = st.mallocInt(4);
            FloatBuffer f4 = st.mallocFloat(4);
            program = glGetInteger(GL_CURRENT_PROGRAM);
            vao = glGetInteger(GL_VERTEX_ARRAY_BINDING);
            vbo = glGetInteger(GL_ARRAY_BUFFER_BINDING);
            drawFbo = glGetInteger(GL_DRAW_FRAMEBUFFER_BINDING);
            readFbo = glGetInteger(GL_READ_FRAMEBUFFER_BINDING);
            glGetIntegerv(GL_VIEWPORT, i4); i4.get(0, viewport);
            glGetIntegerv(GL_SCISSOR_BOX, i4); i4.get(0, scissor);
            blend = glIsEnabled(GL_BLEND);
            depthTest = glIsEnabled(GL_DEPTH_TEST);
            cull = glIsEnabled(GL_CULL_FACE);
            scissorTest = glIsEnabled(GL_SCISSOR_TEST);
            stencil = glIsEnabled(GL_STENCIL_TEST);
            polyOffset = glIsEnabled(GL_POLYGON_OFFSET_FILL);
            depthMask = glGetBoolean(GL_DEPTH_WRITEMASK);
            blendSrcRgb = glGetInteger(GL_BLEND_SRC_RGB); blendDstRgb = glGetInteger(GL_BLEND_DST_RGB);
            blendSrcA = glGetInteger(GL_BLEND_SRC_ALPHA); blendDstA = glGetInteger(GL_BLEND_DST_ALPHA);
            blendEqRgb = glGetInteger(GL_BLEND_EQUATION_RGB); blendEqA = glGetInteger(GL_BLEND_EQUATION_ALPHA);
            depthFunc = glGetInteger(GL_DEPTH_FUNC);
            cullMode = glGetInteger(GL_CULL_FACE_MODE);
            unpackAlign = glGetInteger(GL_UNPACK_ALIGNMENT); unpackRow = glGetInteger(GL_UNPACK_ROW_LENGTH);
            unpackSkipP = glGetInteger(GL_UNPACK_SKIP_PIXELS); unpackSkipR = glGetInteger(GL_UNPACK_SKIP_ROWS);
            var bb = st.malloc(4);
            glGetBooleanv(GL_COLOR_WRITEMASK, bb);
            for (int i = 0; i < 4; i++) colorMask[i] = bb.get(i) != 0;
            glGetFloatv(GL_COLOR_CLEAR_VALUE, f4); f4.get(0, clear);
            activeTexture = glGetInteger(GL_ACTIVE_TEXTURE);
            for (int i = 0; i < UNITS; i++) {
                glActiveTexture(GL_TEXTURE0 + i);
                tex2d[i] = glGetInteger(GL_TEXTURE_BINDING_2D);
            }
            glActiveTexture(activeTexture);
        }
        return this;
    }

    public void restore() {
        for (int i = 0; i < UNITS; i++) {
            glActiveTexture(GL_TEXTURE0 + i);
            glBindTexture(GL_TEXTURE_2D, tex2d[i]);
        }
        glActiveTexture(activeTexture);
        glUseProgram(program);
        glBindVertexArray(vao);
        glBindBuffer(GL_ARRAY_BUFFER, vbo);
        glBindFramebuffer(GL_DRAW_FRAMEBUFFER, drawFbo);
        glBindFramebuffer(GL_READ_FRAMEBUFFER, readFbo);
        glViewport(viewport[0], viewport[1], viewport[2], viewport[3]);
        glScissor(scissor[0], scissor[1], scissor[2], scissor[3]);
        toggle(GL_BLEND, blend); toggle(GL_DEPTH_TEST, depthTest); toggle(GL_CULL_FACE, cull);
        toggle(GL_SCISSOR_TEST, scissorTest); toggle(GL_STENCIL_TEST, stencil); toggle(GL_POLYGON_OFFSET_FILL, polyOffset);
        glDepthMask(depthMask);
        glBlendEquationSeparate(blendEqRgb, blendEqA);
        glBlendFuncSeparate(blendSrcRgb, blendDstRgb, blendSrcA, blendDstA);
        glDepthFunc(depthFunc);
        glCullFace(cullMode);
        glColorMask(colorMask[0], colorMask[1], colorMask[2], colorMask[3]);
        glClearColor(clear[0], clear[1], clear[2], clear[3]);
        glPixelStorei(GL_UNPACK_ALIGNMENT, unpackAlign); glPixelStorei(GL_UNPACK_ROW_LENGTH, unpackRow);
        glPixelStorei(GL_UNPACK_SKIP_PIXELS, unpackSkipP); glPixelStorei(GL_UNPACK_SKIP_ROWS, unpackSkipR);
    }

    private static void toggle(int cap, boolean on) { if (on) glEnable(cap); else glDisable(cap); }
}
