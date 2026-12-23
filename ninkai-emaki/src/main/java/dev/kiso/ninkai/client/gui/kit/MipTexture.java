package dev.kiso.ninkai.client.gui.kit;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.platform.TextureUtil;
import com.mojang.blaze3d.systems.RenderSystem;
import java.io.IOException;
import java.io.InputStream;
import java.util.HashMap;
import java.util.Map;
import javax.annotation.Nullable;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.AbstractTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL12;
import org.lwjgl.opengl.GL14;
import org.lwjgl.opengl.GL30;

/** 縮小しても潰れない画像。UIはGUIスケール1〜6で描くので、素の最近傍やミップ無しの線形では荒れる。 */
public class MipTexture extends AbstractTexture {
    private static final int LEVELS = 3;
    private static final Map<ResourceLocation, ResourceLocation> ICONS = new HashMap<>();
    protected final ResourceLocation file;

    public MipTexture(ResourceLocation file) {
        this.file = file;
    }

    @Override
    public void load(ResourceManager manager) throws IOException {
        NativeImage image;
        try (InputStream in = manager.open(file)) {
            image = NativeImage.read(in);
        }
        if (RenderSystem.isOnRenderThreadOrInit()) {
            upload(image);
        } else {
            RenderSystem.recordRenderCall(() -> upload(image));
        }
    }

    private void upload(NativeImage image) {
        try (image) {
            int levels = Math.min(LEVELS, Math.max(0, (int) (Math.log(Math.min(image.getWidth(), image.getHeight())) / Math.log(2)) - 2));
            TextureUtil.prepareImage(getId(), levels, image.getWidth(), image.getHeight());
            image.upload(0, 0, 0, 0, 0, image.getWidth(), image.getHeight(), true, true, false, false);
            GL30.glGenerateMipmap(GL11.GL_TEXTURE_2D);
            GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_LINEAR_MIPMAP_LINEAR);
            GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_LINEAR);
            GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_S, GL12.GL_CLAMP_TO_EDGE);
            GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_T, GL12.GL_CLAMP_TO_EDGE);
            GL11.glTexParameterf(GL11.GL_TEXTURE_2D, GL14.GL_TEXTURE_LOD_BIAS, -0.45F);
        }
    }

    /** 画像ファイルをUI用に登録して返す。ファイルが無ければ null（呼び出し側で系統の紋などに置き換える） */
    @Nullable
    public static ResourceLocation icon(ResourceLocation file) {
        if (ICONS.containsKey(file)) return ICONS.get(file);
        ResourceLocation id = null;
        if (Minecraft.getInstance().getResourceManager().getResource(file).isPresent()) {
            id = file.withPrefix("kit/");
            Minecraft.getInstance().getTextureManager().register(id, new MipTexture(file));
        }
        ICONS.put(file, id);
        return id;
    }

    static void forgetIcons() {
        ICONS.forEach((k, v) -> {
            if (v != null) Minecraft.getInstance().getTextureManager().release(v);
        });
        ICONS.clear();
    }
}
