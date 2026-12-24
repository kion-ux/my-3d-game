package dev.kiso.ninkai.client.fx;

import java.lang.reflect.Method;
import net.minecraft.client.GraphicsStatus;
import net.minecraft.client.Minecraft;
import net.neoforged.fml.ModList;

/** 品質の段階と、今どの機能を使うか。設定・影MOD・シェーダーの成否をまとめて判断する唯一の場所。 */
public enum FxQuality {
    LOW(900), MEDIUM(2500), HIGH(6000);

    public final int maxParticles;
    private static FxQuality override;
    private static Method irisInUse;
    private static Object irisApi;
    private static boolean irisChecked, shaderPack;

    FxQuality(int maxParticles) {
        this.maxParticles = maxParticles;
    }

    public static FxQuality current() {
        if (override != null) return override;
        FxQuality q = FxConfig.loaded() ? FxConfig.QUALITY.get() : HIGH;
        // 「処理優先」を選んだ人には最高品質を押し付けない
        return FxGovernor.limit(q == HIGH && Minecraft.getInstance().options.graphicsMode().get() == GraphicsStatus.FAST ? MEDIUM : q);
    }

    /** 撮影・検証で品質を固定しているか */
    static boolean pinned() {
        return override != null;
    }

    /** 撮影・検証用。null で設定に戻す */
    static void override(FxQuality q) {
        override = q;
    }

    static int particleBudget() {
        return (int) (current().maxParticles * (FxConfig.loaded() ? FxConfig.PARTICLES.get() : 1.0));
    }

    /** 毎tick1回。影MOD(Iris/Oculus)のシェーダーパックが有効か */
    static void refresh() {
        if (!irisChecked) {
            irisChecked = true;
            if (ModList.get().isLoaded("iris") || ModList.get().isLoaded("oculus")) {
                try {
                    Class<?> c = Class.forName("net.irisshaders.iris.api.v0.IrisApi");
                    irisApi = c.getMethod("getInstance").invoke(null);
                    irisInUse = c.getMethod("isShaderPackInUse");
                } catch (ReflectiveOperationException | LinkageError e) {
                    irisInUse = null;
                }
            }
        }
        if (irisInUse != null) {
            try {
                shaderPack = (Boolean) irisInUse.invoke(irisApi);
            } catch (ReflectiveOperationException e) {
                shaderPack = false;
            }
        }
    }

    /** シェーダーパック使用中は、完成した画面に粒子とメッシュだけを重ねる */
    static boolean shaderPack() {
        return shaderPack;
    }

    static boolean softEdges() {
        return current() != LOW;
    }

    static boolean refraction() {
        return current() != LOW;
    }

    static boolean bloom() {
        return current() != LOW && !shaderPack && (!FxConfig.loaded() || FxConfig.BLOOM.get());
    }

    static boolean distortion() {
        return current() != LOW && (!FxConfig.loaded() || FxConfig.DISTORTION.get());
    }

    static boolean lights() {
        return current() != LOW && !shaderPack && (!FxConfig.loaded() || FxConfig.LIGHTS.get());
    }

    static boolean decals() {
        return FxPipeline.INSTANCE.decalsUsable();
    }

    static int maxLights() {
        return current() == HIGH ? 24 : 8;
    }

    static int maxDebris() {
        return switch (current()) {
            case LOW -> 40;
            case MEDIUM -> 120;
            case HIGH -> 260;
        };
    }
}
