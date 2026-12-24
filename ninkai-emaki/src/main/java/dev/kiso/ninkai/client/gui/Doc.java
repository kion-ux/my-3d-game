package dev.kiso.ninkai.client.gui;

import dev.kiso.ninkai.client.gui.kit.Ink;
import dev.kiso.ninkai.client.gui.kit.InkFont;
import dev.kiso.ninkai.client.gui.kit.Kit;
import dev.kiso.ninkai.client.gui.kit.KitDraw;
import dev.kiso.ninkai.client.gui.kit.KitSprites;
import dev.kiso.ninkai.jutsu.School;
import dev.kiso.ninkai.util.NkId;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.ShapedRecipe;

/** 頁の中身。段を上から積み、入り切らなければ次の頁へ送る。 */
final class Doc {
    interface Block {
        void draw(NkScreen screen, Ink ink, float x, float y, float w, float a);
    }

    /**
     * @param keep 次の段と離さない（見出し）
     * @param topic 項目の頭ならその番号。それ以外は -1
     */
    private record Item(float h, boolean keep, int topic, Block block) {
        Item(float h, boolean keep, Block block) {
            this(h, keep, -1, block);
        }
    }

    /** 1頁ぶん。topics はこの頁で始まる項目の番号 */
    record Page(List<Float> tops, List<Block> blocks, List<Integer> topics) {
        void draw(NkScreen screen, Ink ink, float x, float y, float w, float a) {
            for (int i = 0; i < blocks.size(); i++) blocks.get(i).draw(screen, ink, x, y + tops.get(i), w, a);
        }
    }

    private static final int INK = JutsuScrollScreen.INK, DIM = JutsuScrollScreen.INK_DIM;

    private final Ink ink;
    private final float w, h;
    private final List<Item> items = new ArrayList<>();
    private int turnAt = -1;

    Doc(Ink ink, float w, float h) {
        this.ink = ink;
        this.w = w;
        this.h = h;
    }

    /** 項目の頭。大きな筆の見出しが付く。前の項目が頁の上の方で終わっていなければ、新しい頁から始める */
    void topic(int number, String title) {
        float size = ink.fit(InkFont.FUDE, title, Math.min(20F, h * 0.115F), w - 20F);
        items.add(new Item(size + 11F, true, number, (screen, i, x, y, ww, a) -> {
            KitSprites k = KitSprites.get();
            i.reveal(a).center(k.splashWide, x + ww * 0.45F, y + size * 0.55F, ww * 0.9F, size * 1.5F, Kit.alpha(0xFFC79A45, 0.22F * a));
            KitDraw.roundSeal(i, Integer.toString(number + 1), x + 6F, y + size * 0.55F, 12F, Kit.SHU, a);
            i.brush(a, 0.1F);
            i.text(InkFont.FUDE, title, x + 16F, y + size * 0.55F, size, Kit.alpha(INK, a));
            i.plain();
            KitDraw.divider(i, x + ww / 2F, y + size + 5F, ww, Kit.alpha(0xFF8A6A3C, 0.9F * a), a);
        }));
    }

    void head(String text) {
        items.add(new Item(14F, true, (screen, i, x, y, ww, a) -> {
            KitSprites k = KitSprites.get();
            i.draw(k.tick, x - 1F, y + 3F, 7F, 7F, Kit.alpha(Kit.SHU, a));
            i.text(InkFont.MIDASHI, text, x + 8F, y + 6.5F, i.fit(InkFont.MIDASHI, text, 9F, ww - 8F), Kit.alpha(0xFF7A2A20, a));
        }));
    }

    void para(String text) {
        para(text, INK);
        gap(3F);
    }

    void para(String text, int color) {
        List<Flow.Line> lines = Flow.wrap(ink, text, w);
        for (int n = 0; n < lines.size(); n++) {
            Flow.Line l = lines.get(n);
            items.add(new Item(Flow.LINE, tied(n, lines.size()), (screen, i, x, y, ww, a) -> l.draw(i, x, y + 5.5F, color, a)));
        }
    }

    /** 段落の最初と最後の1行だけが、頁の端に取り残されないように */
    private static boolean tied(int n, int size) {
        return size > 1 && (n == 0 || n == size - 2);
    }

    /** 次の段を新しい頁から始める */
    void turn() {
        turnAt = items.size();
    }

    /** ・で始まる箇条書き */
    void dot(String text) {
        List<Flow.Line> lines = Flow.wrap(ink, text, w - 9F);
        for (int n = 0; n < lines.size(); n++) {
            Flow.Line l = lines.get(n);
            boolean first = n == 0;
            items.add(new Item(Flow.LINE, tied(n, lines.size()), (screen, i, x, y, ww, a) -> {
                if (first) i.center(KitSprites.get().dot, x + 3F, y + 5.5F, 4F, 4F, Kit.alpha(Kit.SHU, a));
                l.draw(i, x + 9F, y + 5.5F, INK, a);
            }));
        }
        gap(2F);
    }

    void gap(float size) {
        items.add(new Item(size, false, (screen, i, x, y, ww, a) -> {}));
    }

    /** 挿絵 textures/gui/screen/guide/名前.png（横2:縦1） */
    void figure(String name) {
        float fh = Math.min(w * 0.5F, h * 0.42F), fw = fh * 2F;
        items.add(new Item(fh + 4F, false, (screen, i, x, y, ww, a) -> Art.draw(i, "guide/" + name, x + (ww - fw) / 2F, y, fw, fh, Kit.alpha(0xFFFFFFFF, a))));
    }

    void block(float height, Block b) {
        items.add(new Item(height, false, b));
    }

    /** 五行の輪。矢印の先へ強い */
    void wheel() {
        float d = Math.min(w * 0.62F, h * 0.46F);
        items.add(new Item(d + 6F, false, (screen, i, x, y, ww, a) -> {
            School[] order = {School.SUITON, School.KATON, School.RAITON, School.FUTON, School.DOTON};
            float cx = x + ww / 2F, cy = y + d / 2F + 1F, r = d * 0.36F;
            i.center(KitSprites.get().enso, cx, cy, d * 0.86F, d * 0.86F, Kit.alpha(INK, 0.20F * a));
            for (int n = 0; n < 5; n++) {
                double t = Math.PI * 2 * n / 5 - Math.PI / 2, m = t + Math.PI / 5;
                i.rotated(KitSprites.get().chevron, cx + (float) Math.cos(m) * r, cy + (float) Math.sin(m) * r, d * 0.075F, d * 0.11F, (float) Math.toDegrees(m) + 180F, Kit.alpha(Kit.SHU, a));
                KitDraw.schoolIcon(i, order[n], cx + (float) Math.cos(t) * r, cy + (float) Math.sin(t) * r, d * 0.22F, 0F, a, true);
            }
            i.textCenter(InkFont.FUDE, "相剋", cx, cy, d * 0.13F, Kit.alpha(INK, 0.85F * a));
        }));
    }

    /** 実際のレシピをそのまま図にする（データパックで変えられていても合う）。広ければ2つ並べる */
    void recipes(String... ids) {
        List<CraftingRecipe> found = new ArrayList<>();
        var manager = Minecraft.getInstance().level.getRecipeManager();
        for (String id : ids) {
            RecipeHolder<?> r = manager.byKey(NkId.of(id)).orElse(null);
            if (r != null && r.value() instanceof CraftingRecipe c) found.add(c);
        }
        int cols = w >= 142F ? 2 : 1;
        for (int n = 0; n < found.size(); n += cols) {
            List<CraftingRecipe> row = found.subList(n, Math.min(found.size(), n + cols));
            items.add(new Item(49F, false, (screen, i, x, y, ww, a) -> {
                for (int c = 0; c < row.size(); c++) recipe(screen, i, row.get(c), x + c * ww / cols, y, ww / cols - 4F, a);
            }));
        }
    }

    private static void recipe(NkScreen screen, Ink ink, CraftingRecipe r, float x, float y, float w, float a) {
        ItemStack out = r.getResultItem(Minecraft.getInstance().level.registryAccess());
        String name = out.getHoverName().getString();
        ink.text(InkFont.MIDASHI, name, x + 1F, y + 4F, ink.fit(InkFont.MIDASHI, name, 7.5F, w), Kit.alpha(INK, a));
        float cell = 12F, top = y + 10F;
        ink.fill(x, top, cell * 3F, cell * 3F, Kit.alpha(0xFFCDBB95, 0.55F * a));
        for (int i = 0; i <= 3; i++) {
            ink.fill(x + i * cell, top, 0.6F, cell * 3F, Kit.alpha(0xFF8F7A55, 0.8F * a));
            ink.fill(x, top + i * cell, cell * 3F, 0.6F, Kit.alpha(0xFF8F7A55, 0.8F * a));
        }
        float cx = x + cell * 3F + 3F, mid = top + cell * 1.5F;
        ink.rotated(KitSprites.get().chevron, cx + 4F, mid, 10F, 7F, 90F, Kit.alpha(Kit.SHU, a));
        ink.center(KitSprites.get().disc, cx + 20F, mid, 23F, 23F, Kit.alpha(0xFFB9A37A, 0.6F * a));
        if (a < 0.6F) return;
        List<Ingredient> in = r.getIngredients();
        int width = r instanceof ShapedRecipe s ? s.getWidth() : in.size() <= 4 ? 2 : 3;
        long step = System.currentTimeMillis() / 1200L;
        for (int i = 0; i < in.size(); i++) {
            ItemStack[] any = in.get(i).getItems();
            if (any.length > 0) screen.item(ink, any[(int) (step % any.length)], x + (i % width) * cell + cell / 2F, top + (i / width) * cell + cell / 2F, 10.5F, false);
        }
        screen.item(ink, out, cx + 20F, mid, 16F, true);
    }

    // ------------------------------------------------------------ 頁に割る

    List<Page> pages() {
        List<Page> pages = new ArrayList<>();
        List<Float> tops = new ArrayList<>();
        List<Block> blocks = new ArrayList<>();
        List<Integer> topics = new ArrayList<>();
        float y = 0F;
        for (int i = 0; i < items.size(); i++) {
            Item it = items.get(i);
            float need = it.h;
            for (int n = i; items.get(n).keep && n + 1 < items.size(); n++) need += items.get(n + 1).h;
            if (y > 0F && (y + need > h + 0.5F || i == turnAt || it.topic >= 0 && y > h * 0.34F)) {
                pages.add(new Page(tops, blocks, topics));
                tops = new ArrayList<>();
                blocks = new ArrayList<>();
                topics = new ArrayList<>();
                y = 0F;
            } else if (it.topic >= 0 && y > 0F) {
                y += 8F;
            }
            if (it.topic >= 0) topics.add(it.topic);
            tops.add(y);
            blocks.add(it.block);
            y += it.h;
        }
        if (!blocks.isEmpty()) pages.add(new Page(tops, blocks, topics));
        return pages;
    }
}
