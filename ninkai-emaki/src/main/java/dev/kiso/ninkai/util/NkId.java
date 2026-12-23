package dev.kiso.ninkai.util;

import dev.kiso.ninkai.Ninkai;
import net.minecraft.resources.ResourceLocation;

/** {@code ninkai:} 名前空間の ID を作る。すでに ":" を含む文字列はそのまま解釈する。 */
public final class NkId {
    private NkId() {}

    public static ResourceLocation of(String path) {
        return path.indexOf(':') >= 0 ? ResourceLocation.parse(path) : ResourceLocation.fromNamespaceAndPath(Ninkai.MOD_ID, path);
    }
}
