package dev.shirushi.lab;

import org.lwjgl.glfw.GLFWErrorCallback;
import org.lwjgl.opengl.GL;

import static org.lwjgl.glfw.GLFW.*;
import static org.lwjgl.opengl.GL32C.*;

/** 見えない窓でGLを用意する。Minecraftと同じ OpenGL 3.2 core。 */
final class GlWindow implements AutoCloseable {
    private final long win;

    GlWindow() {
        GLFWErrorCallback.createPrint(System.err).set();
        if (!glfwInit()) throw new IllegalStateException("GLFWを初期化できません（Xvfb は動いていますか）");
        glfwWindowHint(GLFW_CONTEXT_VERSION_MAJOR, 3);
        glfwWindowHint(GLFW_CONTEXT_VERSION_MINOR, 2);
        glfwWindowHint(GLFW_OPENGL_PROFILE, GLFW_OPENGL_CORE_PROFILE);
        glfwWindowHint(GLFW_OPENGL_FORWARD_COMPAT, GLFW_TRUE);
        glfwWindowHint(GLFW_VISIBLE, GLFW_FALSE);
        win = glfwCreateWindow(64, 64, "shirushi lab", 0, 0);
        if (win == 0) throw new IllegalStateException("窓を作れません");
        glfwMakeContextCurrent(win);
        GL.createCapabilities();
    }

    static void check(String where) {
        int e;
        boolean bad = false;
        while ((e = glGetError()) != GL_NO_ERROR) { System.err.println("GLエラー 0x" + Integer.toHexString(e) + " @ " + where); bad = true; }
        if (bad) throw new IllegalStateException("GLエラー @ " + where);
    }

    @Override public void close() { glfwDestroyWindow(win); glfwTerminate(); }
}
