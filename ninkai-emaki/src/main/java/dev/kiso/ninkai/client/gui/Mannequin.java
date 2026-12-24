package dev.kiso.ninkai.client.gui;

import com.mojang.blaze3d.systems.RenderSystem;
import dev.kiso.ninkai.client.anim.clip.Clip;
import dev.kiso.ninkai.client.anim.clip.ClipLibrary;
import dev.kiso.ninkai.client.anim.human.HumanAnimator;
import dev.kiso.ninkai.client.gui.kit.Ink;
import dev.kiso.ninkai.client.gui.kit.Motion;
import dev.kiso.ninkai.jutsu.HandSign;
import dev.kiso.ninkai.jutsu.Jutsu;
import java.util.List;
import javax.annotation.Nullable;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.player.RemotePlayer;
import net.minecraft.resources.ResourceLocation;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.lwjgl.opengl.GL11;

/** 手本の人形。本人と同じ姿で、術の印と構えを順に演じて見せる。ワールドには居ない。 */
final class Mannequin {
    static final float SIGN = 0.46F;
    private static final float REST = 0.55F;
    @Nullable private RemotePlayer body;

    @Nullable
    private RemotePlayer body() {
        LocalPlayer p = Minecraft.getInstance().player;
        if (p == null) return null;
        if (body == null || body.level() != p.level()) {
            body = new RemotePlayer(p.clientLevel, p.getGameProfile());
            var look = p.getEntityData().getNonDefaultValues(); // 肌の重ね着の表示などを本人に合わせる
            if (look != null) body.getEntityData().assignValues(look);
            body.setPose(net.minecraft.world.entity.Pose.STANDING);
        }
        body.setPos(p.getX(), p.getY() - 500D, p.getZ()); // 遠くに居ることにして、名札を出させない
        return body;
    }

    /** 演じる長さ（秒）。印 → 構え → ひと呼吸 */
    static float length(Jutsu j) {
        Clip c = clip(j);
        return j.signs().size() * SIGN + (c == null ? 0.8F : c.length / 20F) + REST;
    }

    /** いま見せている印の番号。構えの間は -1 */
    static int sign(Jutsu j, float time) {
        int i = (int) (time % length(j) / SIGN);
        return i < j.signs().size() ? i : -1;
    }

    @Nullable
    private static Clip clip(Jutsu j) {
        ResourceLocation id = HumanAnimator.resolve(dev.kiso.ninkai.util.NkId.of(j.pose()));
        return ClipLibrary.has(id) ? ClipLibrary.get(id) : null;
    }

    /** 四角 (x,y,w,h) の中に描く。はみ出しは呼ぶ側で切る */
    void draw(Ink ink, Jutsu j, float time, float x, float y, float w, float h) {
        RemotePlayer p = body();
        if (p == null) return;
        ink.flush();
        float all = length(j), t = time % all, signs = j.signs().size() * SIGN;
        List<HandSign> list = j.signs();
        int now = sign(j, time);
        Clip c = clip(j);
        HumanAnimator a = HumanAnimator.of(p);
        if (now >= 0) a.freeze(p, list.get(now), null, 0F);
        else a.freeze(p, null, c == null ? null : HumanAnimator.resolve(dev.kiso.ninkai.util.NkId.of(j.pose())), Math.min((t - signs) * 20F, c == null ? 0F : c.length - 0.05F));
        // 印の間は胸元へ寄り、構えでは全身を見せる
        float near = list.isEmpty() ? 0F : 1F - Motion.smooth(Motion.span(t, signs - 0.10F, signs + 0.14F)) + Motion.smooth(Motion.span(t, all - 0.16F, all));
        float size = h * (0.36F + 0.17F * near), feet = y + h * (0.90F + 0.33F * near);
        Quaternionf turn = new Quaternionf().rotateZ((float) Math.PI).mul(new Quaternionf().rotateX((float) Math.toRadians(-4F)));
        float yaw = 180F + 24F - 14F * near;
        p.yBodyRot = p.yBodyRotO = yaw;
        p.setYRot(yaw);
        p.yRotO = yaw;
        p.setXRot(0F);
        p.xRotO = 0F;
        p.yHeadRot = p.yHeadRotO = yaw;
        InventoryScreen.renderEntityInInventory(ink.gui(), x + w / 2F, feet, size, new Vector3f(), turn, null, p);
        RenderSystem.clear(GL11.GL_DEPTH_BUFFER_BIT, Minecraft.ON_OSX); // 後から重ねる墨が人形の奥に隠れないように
    }
}
