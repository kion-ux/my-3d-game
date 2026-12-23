package dev.kiso.ninkai.client.fx.gl;

import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.logging.LogUtils;
import dev.kiso.ninkai.util.NkId;
import java.io.IOException;
import java.io.InputStream;
import java.nio.FloatBuffer;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;
import javax.annotation.Nullable;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import org.joml.Matrix4f;
import org.lwjgl.opengl.GL20C;
import org.lwjgl.system.MemoryStack;
import org.slf4j.Logger;

/**
 * FX専用のGLプログラム。バニラの ShaderInstance を使わないのは、頂点形式が独自なことと、
 * コンパイルに失敗しても例外でゲームを止めず「その機能だけ消える」ようにするため。
 */
public final class FxShader {
    private static final Logger LOG = LogUtils.getLogger();
    private final int id;
    private final Map<String, Integer> locations = new HashMap<>();

    private FxShader(int id) {
        this.id = id;
    }

    /** 失敗時は null（理由はログに1回出す） */
    @Nullable
    public static FxShader load(ResourceManager rm, String vsh, String fsh, String... defines) {
        int v = 0, f = 0, p = 0;
        try {
            v = compile(rm, GL20C.GL_VERTEX_SHADER, "shaders/core/" + vsh + ".vsh", defines);
            f = compile(rm, GL20C.GL_FRAGMENT_SHADER, "shaders/core/" + fsh + ".fsh", defines);
            p = GL20C.glCreateProgram();
            GL20C.glAttachShader(p, v);
            GL20C.glAttachShader(p, f);
            GL20C.glLinkProgram(p);
            if (GL20C.glGetProgrami(p, GL20C.GL_LINK_STATUS) == 0) {
                throw new IOException("link: " + GL20C.glGetProgramInfoLog(p, 4096));
            }
            GL20C.glDetachShader(p, v);
            GL20C.glDetachShader(p, f);
            return new FxShader(p);
        } catch (IOException | RuntimeException e) {
            LOG.error("ninkai: FXシェーダー {} / {} {} を使えません（この機能なしで続行）: {}", vsh, fsh, String.join(",", defines), e.getMessage());
            if (p != 0) GL20C.glDeleteProgram(p);
            return null;
        } finally {
            if (v != 0) GL20C.glDeleteShader(v);
            if (f != 0) GL20C.glDeleteShader(f);
        }
    }

    private static int compile(ResourceManager rm, int type, String path, String[] defines) throws IOException {
        StringBuilder src = new StringBuilder();
        for (String line : read(rm, NkId.of(path)).split("\n")) {
            if (line.startsWith("#moj_import <")) {
                ResourceLocation inc = ResourceLocation.parse(line.substring(13, line.indexOf('>')));
                src.append(read(rm, inc.withPrefix("shaders/include/"))).append('\n');
            } else {
                src.append(line).append('\n');
                if (line.startsWith("#version")) {
                    for (String d : defines) src.append("#define ").append(d).append('\n');
                }
            }
        }
        int s = GL20C.glCreateShader(type);
        GL20C.glShaderSource(s, src);
        GL20C.glCompileShader(s);
        if (GL20C.glGetShaderi(s, GL20C.GL_COMPILE_STATUS) == 0) {
            String log = GL20C.glGetShaderInfoLog(s, 4096);
            GL20C.glDeleteShader(s);
            throw new IOException(path + ": " + log);
        }
        return s;
    }

    private static String read(ResourceManager rm, ResourceLocation id) throws IOException {
        try (InputStream in = rm.open(id)) {
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }
    }

    public void use() {
        GlStateManager._glUseProgram(id);
    }

    public void delete() {
        GL20C.glDeleteProgram(id);
    }

    private int loc(String name) {
        Integer l = locations.get(name);
        if (l == null) locations.put(name, l = GL20C.glGetUniformLocation(id, name));
        return l;
    }

    public FxShader set(String name, int v) {
        GL20C.glUniform1i(loc(name), v);
        return this;
    }

    public FxShader set(String name, float v) {
        GL20C.glUniform1f(loc(name), v);
        return this;
    }

    public FxShader set(String name, float x, float y) {
        GL20C.glUniform2f(loc(name), x, y);
        return this;
    }

    public FxShader set(String name, float x, float y, float z) {
        GL20C.glUniform3f(loc(name), x, y, z);
        return this;
    }

    public FxShader set(String name, float x, float y, float z, float w) {
        GL20C.glUniform4f(loc(name), x, y, z, w);
        return this;
    }

    public FxShader set(String name, float[] v4) {
        return set(name, v4[0], v4[1], v4[2], v4[3]);
    }

    public FxShader setArray4(String name, float[] values) {
        GL20C.glUniform4fv(loc(name), values);
        return this;
    }

    public FxShader set(String name, Matrix4f m) {
        try (MemoryStack stack = MemoryStack.stackPush()) {
            FloatBuffer fb = stack.mallocFloat(16);
            GL20C.glUniformMatrix4fv(loc(name), false, m.get(fb));
        }
        return this;
    }
}
