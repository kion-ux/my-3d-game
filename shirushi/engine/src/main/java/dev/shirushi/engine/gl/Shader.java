package dev.shirushi.engine.gl;

import dev.shirushi.engine.res.ResourceSource;
import it.unimi.dsi.fastutil.objects.Object2IntOpenHashMap;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.lwjgl.system.MemoryStack;

import java.util.HashSet;
import java.util.Set;

import static org.lwjgl.opengl.GL32C.*;

/**
 * GLSL 1.50 のシェーダ。shaders/fx/名前.vert と .frag を読む。
 * #include &lt;file.glsl&gt; で shaders/fx/ の共通コードを取り込める。
 */
public final class Shader implements AutoCloseable {
    public static final String[] ATTRS = {"aPos", "aUv", "aColor", "aNormal", "aData"};
    public final String name;
    private final int program;
    private final Object2IntOpenHashMap<String> loc = new Object2IntOpenHashMap<>();

    public Shader(ResourceSource src, String vert, String frag, String... defines) {
        this.name = vert + "|" + frag;
        int v = compile(GL_VERTEX_SHADER, vert + ".vert", preprocess(src, vert + ".vert", defines));
        int f = compile(GL_FRAGMENT_SHADER, frag + ".frag", preprocess(src, frag + ".frag", defines));
        program = glCreateProgram();
        glAttachShader(program, v);
        glAttachShader(program, f);
        for (int i = 0; i < ATTRS.length; i++) glBindAttribLocation(program, i, ATTRS[i]);
        glBindFragDataLocation(program, 0, "fragColor");
        glLinkProgram(program);
        if (glGetProgrami(program, GL_LINK_STATUS) == 0)
            throw new IllegalStateException("シェーダのリンク失敗 " + name + "\n" + glGetProgramInfoLog(program));
        glDeleteShader(v);
        glDeleteShader(f);
        loc.defaultReturnValue(-2);
    }

    private static String preprocess(ResourceSource src, String file, String[] defines) {
        StringBuilder out = new StringBuilder("#version 150 core\n");
        for (String d : defines) out.append("#define ").append(d.replaceFirst("=", " ")).append('\n');
        include(src, file, out, new HashSet<>());
        return out.toString();
    }

    private static void include(ResourceSource src, String file, StringBuilder out, Set<String> done) {
        if (!done.add(file)) return;
        for (String line : src.text("shaders/fx/" + file).split("\n", -1)) {
            String s = line.trim();
            if (s.startsWith("#version")) continue;
            if (s.startsWith("#include")) {
                int a = s.indexOf('<'), b = s.indexOf('>');
                if (a < 0 || b < 0) throw new IllegalStateException(file + ": #include <…> の書式が不正: " + s);
                include(src, s.substring(a + 1, b), out, done);
            } else out.append(line).append('\n');
        }
    }

    private static int compile(int type, String file, String code) {
        int id = glCreateShader(type);
        glShaderSource(id, code);
        glCompileShader(id);
        if (glGetShaderi(id, GL_COMPILE_STATUS) == 0) {
            String log = glGetShaderInfoLog(id);
            StringBuilder sb = new StringBuilder("シェーダのコンパイル失敗: " + file + "\n" + log + "\n");
            String[] lines = code.split("\n");
            for (int i = 0; i < lines.length; i++) sb.append(String.format("%4d| %s%n", i + 1, lines[i]));
            throw new IllegalStateException(sb.toString());
        }
        return id;
    }

    public Shader use() { glUseProgram(program); return this; }

    private int at(String n) {
        int l = loc.getInt(n);
        if (l == -2) { l = glGetUniformLocation(program, n); loc.put(n, l); }
        return l;
    }

    public Shader set(String n, int v) { int l = at(n); if (l >= 0) glUniform1i(l, v); return this; }

    public Shader set(String n, float v) { int l = at(n); if (l >= 0) glUniform1f(l, v); return this; }

    public Shader set(String n, float x, float y) { int l = at(n); if (l >= 0) glUniform2f(l, x, y); return this; }

    public Shader set(String n, float x, float y, float z) { int l = at(n); if (l >= 0) glUniform3f(l, x, y, z); return this; }

    public Shader set(String n, float x, float y, float z, float w) { int l = at(n); if (l >= 0) glUniform4f(l, x, y, z, w); return this; }

    public Shader set(String n, Vector3f v) { return set(n, v.x, v.y, v.z); }

    /** 0xRRGGBB の色に強さを掛けて渡す（HDR）。 */
    public Shader rgb(String n, int hex, float power) {
        return set(n, ((hex >> 16) & 255) / 255f * power, ((hex >> 8) & 255) / 255f * power, (hex & 255) / 255f * power);
    }

    public Shader set(String n, Matrix4f m) {
        int l = at(n);
        if (l >= 0) try (MemoryStack st = MemoryStack.stackPush()) { glUniformMatrix4fv(l, false, m.get(st.mallocFloat(16))); }
        return this;
    }

    public Shader set(String n, Matrix3f m) {
        int l = at(n);
        if (l >= 0) try (MemoryStack st = MemoryStack.stackPush()) { glUniformMatrix3fv(l, false, m.get(st.mallocFloat(9))); }
        return this;
    }

    @Override public void close() { glDeleteProgram(program); }
}
