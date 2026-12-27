package dev.kiso.ninkai.client.gui;

import com.mojang.blaze3d.platform.InputConstants;
import dev.kiso.ninkai.client.gui.kit.Ink;
import dev.kiso.ninkai.client.gui.kit.InkFont;
import dev.kiso.ninkai.client.gui.kit.Kit;
import dev.kiso.ninkai.client.gui.kit.KitDraw;
import dev.kiso.ninkai.client.gui.kit.Motion;
import dev.kiso.ninkai.client.gui.kit.UiSounds;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import javax.annotation.Nullable;
import net.minecraft.Util;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import org.lwjgl.glfw.GLFW;

/**
 * この作品の画面の土台。
 * <ul>
 * <li>座標は「仮想の画面」{@link #vw}×{@link #vh}。GUIスケールがとても小さい時は整数倍に拡大し、いつも読める大きさにする</li>
 * <li>押せる場所は描くたびに {@link #zone} で届け出る。当たり判定と見た目がずれない</li>
 * <li>開いたキーをもう一度押すと閉じる</li>
 * </ul>
 */
public abstract class NkScreen extends Screen {
    /** 押せる場所 */
    record Zone(String id, float x, float y, float w, float h, @Nullable Runnable left, @Nullable Runnable right) {
        boolean has(double mx, double my) {
            return mx >= x && my >= y && mx < x + w && my < y + h;
        }
    }

    /** 仮想の画面の大きさ */
    protected float vw, vh;
    /** 仮想の1単位が何GUI単位か */
    protected float k = 1F;
    /** 開いてからの秒数と、前の描画からの秒数 */
    protected float time, dt;
    protected float mx, my;
    /** 最後に押したキーと一緒に押されていた修飾キー */
    protected boolean shift, control;

    /** 開いたキー。無ければ Esc だけで閉じる */
    @Nullable private final KeyMapping toggle;
    private boolean armed;
    private long openedAt = -1L, lastAt;
    private List<Zone> zones = new ArrayList<>(), next = new ArrayList<>();
    private final Map<String, Float> heat = new HashMap<>();
    @Nullable private String hover, sounded;
    @Nullable private ItemStack tip;
    private final ArrayDeque<float[]> clips = new ArrayDeque<>();
    private float clipTop = Float.NEGATIVE_INFINITY, clipBottom = Float.POSITIVE_INFINITY;

    protected NkScreen(Component title, @Nullable KeyMapping toggle) {
        super(title);
        this.toggle = toggle;
    }

    // ------------------------------------------------------------ 組み立て

    @Override
    protected void init() {
        if (openedAt < 0L) {
            openedAt = lastAt = Util.getMillis();
            armed = toggle == null || !held(toggle);
            UiSounds.OPEN.play();
        }
        double gs = minecraft.getWindow().getGuiScale();
        int want = (int) Math.min(minecraft.getWindow().getWidth() / 560F, minecraft.getWindow().getHeight() / 315F);
        k = (float) Math.max(1D, want / gs);
        Flow.tune(gs * k);
        vw = width / k;
        vh = height / k;
    }

    private static boolean held(KeyMapping m) {
        InputConstants.Key key = m.getKey();
        long window = net.minecraft.client.Minecraft.getInstance().getWindow().getWindow();
        return key.getType() == InputConstants.Type.KEYSYM && key.getValue() >= 0 && InputConstants.isKeyDown(window, key.getValue());
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public void onClose() {
        UiSounds.CLOSE.play();
        super.onClose();
    }

    // ------------------------------------------------------------ 描く

    protected abstract void paint(Ink ink);

    /** 開き具合。約6tickで 1 になる */
    protected float open() {
        return Motion.outCubic(time / 0.3F);
    }

    @Override
    public void renderBackground(GuiGraphics g, int mouseX, int mouseY, float partial) {
        renderBlurredBackground(partial);
        Ink ink = Ink.on(g).alpha(Motion.clamp(time / 0.2F));
        Art.shade(ink, 0, 0, width, height, 0xB80E0D14, 0xD0100E16);
        ink.flush();
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partial) {
        long now = Util.getMillis();
        dt = Math.min(0.1F, (now - lastAt) / 1000F);
        lastAt = now;
        time = (now - openedAt) / 1000F;
        mx = mouseX / k;
        my = mouseY / k;
        super.render(g, mouseX, mouseY, partial);

        next.clear();
        tip = null;
        g.pose().pushPose();
        g.pose().scale(k, k, 1F);
        Ink ink = Ink.on(g).zoom(k);
        paint(ink);
        ink.flush();
        g.pose().popPose();
        if (tip != null) g.renderTooltip(font, tip, mouseX, mouseY);
        List<Zone> t = zones;
        zones = next;
        next = t;

        Zone z = at(mx, my);
        String id = z == null || z.left == null && z.right == null ? null : z.id;
        if (id != null && !id.equals(sounded)) UiSounds.SELECT.play(1.1F);
        sounded = hover = id;
        heat.replaceAll((key, v) -> Motion.approach(v, key.equals(hover) ? 1F : 0F, dt, 16F));
        heat.values().removeIf(v -> v <= 0F);
        if (hover != null) heat.putIfAbsent(hover, 0.02F);
    }

    @Nullable
    private Zone at(double x, double y) {
        for (int i = zones.size() - 1; i >= 0; i--) if (zones.get(i).has(x, y)) return zones.get(i);
        return null;
    }

    /** 押せる場所を届け出る。戻り値はかざし具合 0..1 */
    protected float zone(String id, float x, float y, float w, float h, @Nullable Runnable left) {
        return zone(id, x, y, w, h, left, null);
    }

    protected float zone(String id, float x, float y, float w, float h, @Nullable Runnable left, @Nullable Runnable right) {
        float top = Math.max(y, clipTop), bottom = Math.min(y + h, clipBottom);
        if (bottom > top) next.add(new Zone(id, x, top, w, bottom - top, left, right));
        return heat.getOrDefault(id, 0F);
    }

    protected boolean hovered(String id) {
        return id.equals(hover);
    }

    /** この四角の中だけに描く（仮想の座標） */
    protected void clip(Ink ink, float x, float y, float w, float h) {
        ink.flush();
        ink.gui().enableScissor(Math.round(x * k), Math.round(y * k), Math.round((x + w) * k), Math.round((y + h) * k));
        clips.push(new float[] {clipTop, clipBottom});
        clipTop = Math.max(clipTop, y);
        clipBottom = Math.min(clipBottom, y + h);
    }

    protected void unclip(Ink ink) {
        ink.flush();
        ink.gui().disableScissor();
        float[] back = clips.pop();
        clipTop = back[0];
        clipBottom = back[1];
    }

    /** アイテムを中心 (cx,cy)、1辺 size で描く。かざすと名前と説明が出る */
    void item(Ink ink, ItemStack stack, float cx, float cy, float size, boolean count) {
        ink.flush();
        GuiGraphics g = ink.gui();
        g.pose().pushPose();
        g.pose().translate(cx, cy, 0F);
        g.pose().scale(size / 16F, size / 16F, 1F);
        g.pose().translate(-8F, -8F, 0F);
        g.renderItem(stack, 0, 0);
        if (count) g.renderItemDecorations(font, stack, 0, 0);
        g.pose().popPose();
        if (Math.abs(mx - cx) < size / 2F && Math.abs(my - cy) < size / 2F) tip = stack;
    }

    /** 下端の操作案内。鍵=割り当て名（"Esc" のように名前でなければそのまま）、文=言語キー を交互に */
    protected void hints(Ink ink, float cx, float y, String... pairs) {
        float w = 0F, h = 9F, size = 7F;
        for (int i = 0; i < pairs.length; i += 2) w += chip(ink, pairs[i], 0F, 0F, h, 0F) + 3F + ink.width(InkFont.MIDASHI, Lang.of(pairs[i + 1]), size) + 9F;
        w -= 9F;
        float s = Math.min(1F, (vw - 12F) / w);
        float x = cx - w * s / 2F;
        for (int i = 0; i < pairs.length; i += 2) {
            x += chip(ink, pairs[i], x, y, h * s, 0.9F) + 3F * s;
            x += ink.text(InkFont.MIDASHI, Lang.of(pairs[i + 1]), x, y, size * s, Kit.alpha(Kit.WASHI_DIM, 0.85F)) + 9F * s;
        }
    }

    private static float chip(Ink ink, String key, float x, float y, float h, float alpha) {
        if (alpha <= 0F) return key.startsWith("key.") ? Flow.keyWidth(ink, key, h) : KitDraw.keyWidth(ink, key, h);
        return key.startsWith("key.") ? KitDraw.binding(ink, key, "", x, y, h, false, alpha) : KitDraw.key(ink, key, x, y, h, false, alpha);
    }

    // ------------------------------------------------------------ 入力

    @Override
    public boolean mouseClicked(double x, double y, int button) {
        if (toggle != null && armed && toggle.matchesMouse(button)) {
            onClose();
            return true;
        }
        Zone z = at(x / k, y / k);
        if (z != null) {
            Runnable r = button == 0 ? z.left : button == 1 ? z.right : null;
            if (r != null) r.run();
            return true;
        }
        return super.mouseClicked(x, y, button);
    }

    @Override
    public boolean keyPressed(int key, int scan, int mods) {
        if (toggle != null && toggle.matches(key, scan)) {
            if (armed) onClose();
            return true;
        }
        shift = (mods & GLFW.GLFW_MOD_SHIFT) != 0;
        control = (mods & GLFW.GLFW_MOD_CONTROL) != 0;
        if (pressed(key, scan)) return true;
        return key == GLFW.GLFW_KEY_TAB || super.keyPressed(key, scan, mods);
    }

    /** 画面ごとのキー。Esc も先にここへ来る。処理したら true */
    protected boolean pressed(int key, int scan) {
        return false;
    }

    @Override
    public boolean keyReleased(int key, int scan, int mods) {
        if (toggle != null && toggle.matches(key, scan)) armed = true;
        return super.keyReleased(key, scan, mods);
    }
}
