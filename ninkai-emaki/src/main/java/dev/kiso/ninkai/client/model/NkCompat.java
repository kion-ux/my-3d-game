package dev.kiso.ninkai.client.model;

import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import javax.annotation.Nullable;

/** シェーダーパック(Iris系)が有効かどうかだけを調べる。導入されていなくても動くよう、公開APIをリフレクションで呼ぶ。 */
public final class NkCompat {
    @Nullable private static final MethodHandle IN_USE = find();
    private static int checkedFrame = -1;
    private static boolean active;

    private NkCompat() {}

    @Nullable
    private static MethodHandle find() {
        try {
            Class<?> api = Class.forName("net.irisshaders.iris.api.v0.IrisApi");
            MethodHandles.Lookup l = MethodHandles.publicLookup();
            Object instance = l.findStatic(api, "getInstance", MethodType.methodType(api)).invoke();
            return l.findVirtual(api, "isShaderPackInUse", MethodType.methodType(boolean.class)).bindTo(instance);
        } catch (Throwable t) {
            return null; // 入っていないのが普通
        }
    }

    /** シェーダーパック使用中は、独自シェーダーやカメラ前提の間引きを避ける（影の描画は太陽の視点から行われる） */
    public static boolean shaderPack() {
        if (IN_USE == null) return false;
        if (checkedFrame != NkClock.frame()) {
            checkedFrame = NkClock.frame();
            try {
                active = (boolean) IN_USE.invoke();
            } catch (Throwable t) {
                active = false;
            }
        }
        return active;
    }
}
