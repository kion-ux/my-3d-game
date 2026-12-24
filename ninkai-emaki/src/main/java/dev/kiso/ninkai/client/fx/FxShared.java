package dev.kiso.ninkai.client.fx;

/** 舞台装置（client.fx.stage）がエンジンの内側から借りる物だけを並べた窓口 */
public final class FxShared {
    private FxShared() {}

    /** 敷き詰め模様の束（GL_TEXTURE_2D_ARRAY）。R=熱 G=加算 B=侵食順 A=濃さ */
    public static int tiles() {
        return FxTextures.tileTex;
    }

    public static int tileLayer(String name) {
        return FxTextures.tile(name);
    }

    public static boolean ready() {
        return FxPipeline.INSTANCE.ready();
    }

    /** 影MODのシェーダーパックを使っている間は、画面全体の処理を止めて加算の板で代える */
    public static boolean shaderPack() {
        return FxQuality.shaderPack();
    }

    public static boolean bloom() {
        return FxQuality.bloom();
    }

    public static boolean lights() {
        return FxQuality.lights();
    }

    public static boolean photosensitive() {
        return FxConfig.photosensitive();
    }

    /** 自前の描画を終えたら必ず呼び、GL をバニラの既定へ戻す */
    public static void restore() {
        FxPipeline.INSTANCE.restore();
    }
}
