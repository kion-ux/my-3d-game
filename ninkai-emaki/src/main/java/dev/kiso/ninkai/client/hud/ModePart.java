package dev.kiso.ninkai.client.hud;

import static dev.kiso.ninkai.client.hud.Hud.art;
import static dev.kiso.ninkai.client.hud.Hud.dt;
import static dev.kiso.ninkai.client.hud.Hud.ink;
import static dev.kiso.ninkai.client.hud.Hud.now;

import dev.kiso.ninkai.client.gui.kit.InkFont;
import dev.kiso.ninkai.client.gui.kit.Kit;
import dev.kiso.ninkai.client.gui.kit.KitDraw;
import dev.kiso.ninkai.client.gui.kit.MipTexture;
import dev.kiso.ninkai.client.gui.kit.Motion;
import dev.kiso.ninkai.jutsu.Jutsu;
import dev.kiso.ninkai.jutsu.JutsuMode;
import dev.kiso.ninkai.jutsu.JutsuModes;
import dev.kiso.ninkai.jutsu.School;
import java.util.List;
import javax.annotation.Nullable;
import net.minecraft.resources.ResourceLocation;

/**
 * 術装モード（大扇・墨鷹など）の専用スロット。系統の列と入れ替わる。
 * 操作の説明はスロットの言語キーに {@code .primary} {@code .secondary} {@code .special} を足したもの（無ければ汎用の文）。
 */
final class ModePart {
    private static final float[] sel = new float[9];
    private static final float[] spent = new float[64];
    @Nullable private static ResourceLocation last;
    private static List<JutsuMode.Slot> slots = List.of();
    private static ResourceLocation[] icons = new ResourceLocation[0];
    private static int epoch = -1, lastAmmo;
    private static float slotAge;
    private static int lastSlot = -1;
    private static float open;

    private ModePart() {}

    static void render(float room, float x0, float y0, float k, float slide) {
        JutsuMode mode = JutsuModes.byId(Hud.status.mode);
        ResourceLocation id = mode == null ? last : mode.id();
        if (id == null) return;
        if (mode == null) mode = JutsuModes.byId(id);
        Jutsu j = JutsuModes.jutsuOf(id);
        if (mode == null || j == null) return;
        if (!id.equals(last) || epoch != Kit.epoch()) {
            last = id;
            epoch = Kit.epoch();
            slots = mode.slots();
            icons = new ResourceLocation[slots.size()];
            for (int i = 0; i < icons.length; i++) icons[i] = MipTexture.icon(slots.get(i).icon());
            open = 0F;
        }
        open += dt;
        School s = j.school();
        int main = Kit.rgb(s.main), tone = Kit.schoolText(s);
        int slot = Math.min(Hud.status.modeSlot, Math.max(0, slots.size() - 1));
        if (slot != lastSlot) {
            lastSlot = slot;
            slotAge = 0F;
        }
        slotAge += dt;

        float d = 24F, pitch = 32F, rowY = 34F;
        int n = slots.size();
        String title = HudText.view(j).name;
        String slotName = n == 0 ? "" : HudText.of(slots.get(slot).langKey());
        float nameSize = ink.fit(InkFont.FUDE, slotName, 18F, room - 20F);
        float nameW = ink.width(InkFont.FUDE, slotName, nameSize);
        int max = mode.maxAmmo();
        float nameY = rowY + 32F, ammoY = nameY + 15F, helpY = max > 0 ? ammoY + 13F : nameY + 17F;
        float width = Math.max(pitch * n, Math.max(nameW + 10F, 150F));
        ink.reveal(0F, Motion.outCubic(open / 0.4F), 30).slice(art.panelSoft, -15F, -9F, Math.min(room + 10F, width + 60F), helpY + 24F,
            Kit.alpha(Kit.SUMI, HudConfig.HIGH_CONTRAST.get() ? 0.9F : 0.66F));

        // 見出し: 術装の印と術名
        Hud.outline();
        KitDraw.roundSeal(ink, HudText.of("hud.ninkai.mode.seal"), 8F, 7F, 14F, Kit.SHU, 1F);
        ink.text(InkFont.MIDASHI, title, 18F, 7F, 10F, tone);

        for (int i = 0; i < n; i++) {
            sel[i] = Motion.approach(sel[i], i == slot ? 1F : 0F, dt, 16F);
            float e = sel[i], cx = pitch * (i + 0.5F) - 3F;
            float size = d * (1F + 0.18F * e) * (0.7F + 0.3F * Motion.outBack((open - 0.05F * i) / 0.25F));
            if (e > 0.02F) {
                ink.center(art.halo, cx, rowY, size * 1.54F, size * 1.54F, Kit.alpha(main, e * (0.6F + 0.2F * Motion.pulse(now, 2.4F))));
                ink.center(Kit.frame(s), cx, rowY, size * 1.4444F, size * 1.4444F, Kit.alpha(main, e));
            }
            KitDraw.jutsuIcon(ink, icons[i], s, cx, rowY, size, 0.55F + 0.45F * e);
            String key = HudText.num(i + 1);
            float kh = 8.5F;
            KitDraw.key(ink, key, cx - KitDraw.keyWidth(ink, key, kh) / 2F, rowY + d / 2F + 3F + 1.6F * e, kh, i == slot, 1F);
        }

        // 選択中のスロット名
        float sweep = HudConfig.calm() ? 1F : Motion.outCubic(slotAge / 0.3F);
        ink.outline(Kit.alpha(0xFF0C0A10, 0.8F), 0.7F);
        ink.brush(sweep, 0F).text(InkFont.FUDE, slotName, 1F, nameY, nameSize, Kit.WASHI);
        ink.brush(1F, 0F);
        Hud.outline();

        if (max > 0) ammo(max, Hud.status.modeAmmo, ammoY, s);

        // 操作の1行
        if (HudConfig.SHOW_HINTS.get() && n > 0) {
            String base = slots.get(slot).langKey();
            float x = 1F;
            x = help(HudKeys.ATTACK, "", base + ".primary", "hud.ninkai.mode.primary", x, helpY);
            x = help(HudKeys.USE, "", base + ".secondary", "hud.ninkai.mode.secondary", x, helpY);
            x = help(HudKeys.GUARD, "F", base + ".special", "hud.ninkai.mode.special", x, helpY);
            x = help(HudKeys.CANCEL, "X", null, "hud.ninkai.mode.exit", x, helpY);
            width = Math.max(width, x);
        }
        Hud.headerRight = x0 + pitch * n * k;
        Hud.headerRowBottom = y0 + (rowY + 22F) * k;
        Hud.infoRight = x0 + (width + 6F) * k;
        Hud.headerBottom = y0 + (helpY + 8F) * k;
    }

    /** 説明が空文字なら「その操作は無い」とみなして出さない */
    private static float help(String mapping, String fallback, @Nullable String own, String common, float x, float y) {
        String text = own == null ? null : HudText.orNull(own);
        if (text == null) text = HudText.of(common);
        if (text.isEmpty()) return x;
        x += KitDraw.binding(ink, mapping, fallback, x, y, 8.6F, false, 1F) + 2.5F;
        x += ink.text(InkFont.BODY, text, x, y, 8F, Kit.alpha(Kit.WASHI, 0.88F)) + 7F;
        return x;
    }

    /** 残弾。撃つと玉が弾けて輪だけが残る */
    private static void ammo(int max, int left, float y, School s) {
        if (left < lastAmmo) for (int i = left; i < Math.min(lastAmmo, spent.length); i++) spent[i] = 0F;
        lastAmmo = left;
        float step = Math.min(9F, 130F / max), d = Math.min(8F, step - 0.6F), x = 5F;
        for (int i = 0; i < Math.min(max, spent.length); i++) {
            float cx = x + i * step;
            ink.center(art.beadRing, cx, y, d, d, Kit.alpha(Kit.WASHI_DIM, 0.8F));
            if (i < left) {
                ink.center(art.bead, cx, y, d, d, Kit.mix(Kit.rgb(s.main), Kit.rgb(s.bright), 0.15F));
            } else {
                spent[i] += dt;
                float t = spent[i] / 0.3F;
                if (t < 1F) ink.center(art.blot, cx, y, d * (1F + 2F * Motion.outCubic(t)), d * (1F + 2F * Motion.outCubic(t)), Kit.alpha(Kit.rgb(s.bright), 1F - t));
            }
        }
        float tx = x + step * max + 1F;
        tx += ink.text(InkFont.MIDASHI, HudText.num(left), tx, y, 10F, left == 0 ? Kit.SHU_BRIGHT : Kit.WASHI);
        tx += ink.text(InkFont.MIDASHI, "/", tx + 0.8F, y, 8F, Kit.WASHI_DIM) + 1.6F;
        ink.text(InkFont.MIDASHI, HudText.num(max), tx, y, 8F, Kit.WASHI_DIM);
    }
}
