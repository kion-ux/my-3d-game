package dev.kiso.ninkai.client.mise;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import dev.kiso.ninkai.client.gui.Flow;
import dev.kiso.ninkai.client.gui.NkScreen;
import dev.kiso.ninkai.client.gui.kit.Ink;
import dev.kiso.ninkai.client.gui.kit.InkFont;
import dev.kiso.ninkai.client.gui.kit.Kit;
import dev.kiso.ninkai.client.gui.kit.KitDraw;
import dev.kiso.ninkai.client.gui.kit.KitSprites;
import dev.kiso.ninkai.client.gui.kit.MipTexture;
import dev.kiso.ninkai.client.gui.kit.Motion;
import dev.kiso.ninkai.client.gui.kit.UiSounds;
import dev.kiso.ninkai.item.scroll.JutsuScrolls;
import dev.kiso.ninkai.jutsu.HandSign;
import dev.kiso.ninkai.jutsu.Jutsu;
import dev.kiso.ninkai.jutsu.School;
import dev.kiso.ninkai.mise.Counter;
import dev.kiso.ninkai.mise.Haggle;
import dev.kiso.ninkai.mise.MiseNet;
import dev.kiso.ninkai.mise.MiseNet.Act;
import dev.kiso.ninkai.mise.MiseNet.What;
import dev.kiso.ninkai.mise.MiseNet.Why;
import dev.kiso.ninkai.mise.Offer;
import dev.kiso.ninkai.mise.Shounin;
import dev.kiso.ninkai.ninja.NinjaData;
import dev.kiso.ninkai.util.NkId;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import javax.annotation.Nullable;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.neoforged.neoforge.network.PacketDistributor;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.lwjgl.glfw.GLFW;

/**
 * 勘定台ごしの買い物。店の中は {@link Stage} が立体で描き、紙の値札・品書き・札だけを上から筆で描く。
 * 銭も品もサーバーが動かす。この画面は頼むだけで、答えが届くまで次を頼まない。
 */
final class ShopScreen extends NkScreen {
    private static final int INK = 0xFF2A2226, DIM = 0xFF6E6052, RED = 0xFFA32A20;
    private static final String DAILY = "today", BAG = "bag";

    /** 棚に置いた品1つ */
    private static final class Slot {
        final Offer offer;
        final int index;
        /** 客の持ち物ならそのます */
        final MiseNet.Slot bag;
        final ItemStack stack;
        float x, y, z, size;
        /** 持ち上がり具合、値札の揺れ */
        float lift, sway;

        Slot(Offer offer, int index, MiseNet.Slot bag, ItemStack stack) {
            this.offer = offer;
            this.index = index;
            this.bag = bag;
            this.stack = stack;
        }
    }

    private final MiseNet.Open shop;
    private MiseNet.State state;
    final Stage stage;
    private final List<String> tabs = new ArrayList<>();
    private String tab;
    private final Map<String, List<Integer>> shelves = new LinkedHashMap<>();
    private List<Slot> slots = new ArrayList<>();
    private int page, pages = 1, cols = 4, rows = 3;
    private float shelfFrom, shelfTo;
    private float[] boards = {};
    @Nullable private Slot hover, picked;
    private int count = 1;
    /** 台の上へ出てくる具合 */
    private float out;
    private float waiting, tabAge, noteAge, denied = 9F, stamped = 9F;
    /** 店主の言葉 */
    private String say = "";
    private float sayAge = 99F;
    @Nullable private String rumour;

    // ---- 値切り
    @Nullable private MiseNet.Game game;
    private float gameAge, gameEnd = -1F, near;
    private boolean pressed, won;
    private float stopped;

    // ---- 銭の数え上げ
    private float purse = -1F;
    /** 台から客の手へ飛ぶ品 */
    private ItemStack flying = ItemStack.EMPTY;
    private float flight = 9F;

    ShopScreen(MiseNet.Open shop) {
        super(Component.translatable("mise.trade." + shop.trade().id), Minecraft.getInstance().options.keyInventory);
        this.shop = shop;
        this.state = shop.state();
        Minecraft mc = Minecraft.getInstance();
        stage = new Stage(shop.trade(), mc.level != null && mc.level.getEntity(shop.entity()) instanceof Shounin s ? s : null);
        List<Offer> of = shop.offers();
        for (Offer o : of) if (o.daily()) shelves.computeIfAbsent(DAILY, k -> new ArrayList<>());
        for (int i = 0; i < of.size(); i++) if (!of.get(i).daily()) shelves.computeIfAbsent(of.get(i).shelf(), k -> new ArrayList<>()).add(i);
        for (int i = of.size() - 1; i >= 0; i--) if (of.get(i).daily()) {
            shelves.get(DAILY).addFirst(i);
            shelves.computeIfAbsent(of.get(i).shelf(), k -> new ArrayList<>()).addFirst(i);
        }
        // 系統の札は、最初の一枚の所へ決まった順でまとめる
        List<String> schools = shelves.keySet().stream().filter(t -> school(t) != null).sorted(java.util.Comparator.comparing(ShopScreen::school)).toList();
        for (String t : shelves.keySet()) {
            if (school(t) == null) tabs.add(t);
            else if (t.equals(shelves.keySet().stream().filter(u -> school(u) != null).findFirst().orElse(""))) tabs.addAll(schools);
        }
        tabs.add(BAG);
        // 掘り出し物の札は目を引くが、最初に見せるのは品の多い棚
        tab = tabs.size() > 2 && tabs.getFirst().equals(DAILY) ? tabs.get(1) : tabs.getFirst();
        purse = mon();
    }

    int entity() {
        return shop.entity();
    }

    private static int mon() {
        LocalPlayer p = Minecraft.getInstance().player;
        return p == null ? 0 : NinjaData.of(p).mon;
    }

    // ------------------------------------------------------------ 並べる

    @Override
    protected void init() {
        super.init();
        arrange();
    }

    /** 右の品書きの紙の左端 */
    private float paperX() {
        return vw - paperW() - 6F;
    }

    private float paperW() {
        return Mth.clamp(vw * 0.285F, 112F, 190F);
    }

    private boolean bag() {
        return tab.equals(BAG);
    }

    private static final float[] BOARDS2 = {0.80F, 1.60F}, BOARDS3 = {0.71F, 1.28F, 1.85F};

    private void arrange() {
        stage.frame(vw, vh);
        String keep = picked == null ? null : picked.bag != null ? "b" + picked.bag.slot() : picked.offer.key();
        picked = null;
        hover = null;
        slots = new ArrayList<>();
        float left = Math.max(70F, vw * 0.27F), right = paperX() - 8F, room = right - left;
        Stage.Eye e = Stage.SHELVES;
        stage.keeperX = stage.across(e, left * 0.50F / vw, 1.4F, Stage.KEEPER_Z);
        stage.abacusX = stage.across(e, (left * 0.94F) / vw, Stage.TOP + 0.1F, Stage.ABACUS_Z);
        stage.trayX = stage.across(e, (right - room * 0.17F) / vw, Stage.TOP, Stage.TRAY_Z);
        stage.clothX = stage.across(e, (left + room * 0.50F) / vw, Stage.TOP, Stage.CLOTH_Z);
        shelfFrom = stage.across(e, left / vw, 1.4F, Stage.SHELF_Z);
        shelfTo = stage.across(e, right / vw, 1.4F, Stage.SHELF_Z);
        if (bag()) {
            boards = BOARDS3;
            cols = Mth.clamp((int) (vw * 0.66F / 44F), 5, 9);
            rows = 3;
            int per = cols * rows;
            Inventory inv = minecraft.player.getInventory();
            List<MiseNet.Slot> of = state.bag();
            pages = Math.max(1, (of.size() + per - 1) / per);
            page = Mth.clamp(page, 0, pages - 1);
            Stage.Eye c = Stage.CLOTH;
            for (int i = page * per; i < Math.min(of.size(), (page + 1) * per); i++) {
                MiseNet.Slot b = of.get(i);
                ItemStack s = inv.getItem(b.slot());
                if (s.isEmpty()) continue;
                Slot q = new Slot(null, i, b, s);
                int n = i - page * per;
                q.z = Stage.NUNO_Z + 0.02F + (n / cols - 1) * 0.27F;
                float a = 8F + 40F * 0.5F, z = paperX() - 10F - 20F;
                q.x = stage.across(c, (a + (z - a) * (n % cols + 0.5F) / cols) / vw, Stage.TOP, q.z);
                q.y = Stage.TOP + 0.02F;
                q.size = 0.30F;
                slots.add(q);
            }
        } else {
            List<Integer> of = shelves.getOrDefault(tab, List.of());
            // 並びの少ない棚は、二段に広く置く
            rows = of.size() <= 8 && vh < 400F ? 2 : 3;
            boards = rows == 2 ? BOARDS2 : BOARDS3;
            float want = rows == 2 ? 58F : Math.max(38F, vh * 0.15F);
            cols = Math.max(3, (int) (room / want));
            if (rows == 2) cols = Math.max(3, Math.min(cols, Math.max(3, (of.size() + 1) / 2)));
            int per = cols * rows;
            pages = Math.max(1, (of.size() + per - 1) / per);
            page = Mth.clamp(page, 0, pages - 1);
            for (int i = page * per; i < Math.min(of.size(), (page + 1) * per); i++) {
                Offer o = shop.offers().get(of.get(i));
                Slot q = new Slot(o, of.get(i), null, o.stack());
                int n = i - page * per, r = n / cols;
                q.y = boards[rows - 1 - r];
                q.z = Stage.SHELF_Z - 0.17F;
                int inRow = Math.min(cols, Math.min(of.size(), (page + 1) * per) - page * per - r * cols);
                float at = left + room * (n % cols + 0.5F + (cols - inRow) * 0.5F * (of.size() <= per ? 1F : 0F)) / cols;
                q.x = stage.across(e, at / vw, q.y, q.z);
                q.size = Math.min(rows == 2 ? 0.50F : 0.34F, (stage.across(e, (left + room / cols) / vw, q.y, q.z) - stage.across(e, left / vw, q.y, q.z)) * 0.80F);
                slots.add(q);
            }
        }
        if (keep != null) for (Slot s : slots) if (keep.equals(s.bag != null ? "b" + s.bag.slot() : s.offer.key())) picked = s;
        if (picked == null) {
            out = 0F;
            count = 1;
        } else count = Mth.clamp(count, 1, most(picked));
        stage.sum(picked == null ? 0 : total(picked, count));
    }

    private void open(String t) {
        if (t.equals(tab)) return;
        tab = t;
        page = 0;
        tabAge = 0F;
        picked = null;
        rumour = null;
        UiSounds.TAB.play();
        if (t.equals(BAG)) Zeni.play("mise.nuno", 0.7F, 1F);
        arrange();
    }

    private void turn(int by) {
        int to = Mth.clamp(page + by, 0, pages - 1);
        if (to == page) return;
        page = to;
        tabAge = 0F;
        Zeni.play("mise.toru", 0.4F, 1.1F);
        arrange();
    }

    // ------------------------------------------------------------ 値

    private int price(Offer o, int index) {
        return Counter.price(o.price(), state.rate(), state.cut()[index] == 1);
    }

    private int total(Slot s, int n) {
        return s.bag != null ? Math.max(s.bag.sell(), 0) * n : price(s.offer, s.index) * n;
    }

    private int left(Slot s) {
        return s.offer == null ? s.stack.getCount() : state.left()[s.index];
    }

    /** 一度に頼める数 */
    private int most(Slot s) {
        if (s.bag != null) return Math.max(1, s.stack.getCount());
        int l = left(s), can = Math.max(1, mon() / Math.max(1, price(s.offer, s.index)));
        return Math.max(1, Math.min(Math.min(l < 0 ? 64 : l, can), 64));
    }

    // ------------------------------------------------------------ 頼む

    private void ask(Act act, String key, int a, int b, int expect) {
        if (waiting > 0F && act != Act.PRESS) return;
        waiting = 2F;
        PacketDistributor.sendToServer(new MiseNet.Ask(shop.entity(), act, key, a, b, expect));
    }

    private void pick(@Nullable Slot s) {
        if (game != null) return;
        if (s != null && s.offer != null && left(s) == 0) {
            UiSounds.DENY.play();
            return;
        }
        if (s == picked) return;
        picked = s;
        rumour = null;
        out = 0F;
        count = 1;
        noteAge = 0F;
        stage.sum(s == null ? 0 : total(s, 1));
        if (s == null) return;
        Zeni.play("mise.toru", 0.7F, 1F);
        if (s.bag == null) stage.act(s.index % 3 == 0 ? "mise_susumeru" : "mise_toru");
    }

    private void more(int by) {
        if (picked == null) return;
        int n = Mth.clamp(count + by, 1, most(picked));
        if (n == count) return;
        count = n;
        stage.sum(total(picked, count));
    }

    private void buy() {
        if (picked == null || game != null || waiting > 0F) return;
        if (picked.bag != null) {
            if (picked.bag.sell() > 0) ask(Act.SELL, "", picked.bag.slot(), count, total(picked, count));
            return;
        }
        if (mon() < total(picked, count)) {
            denied = 0F;
            UiSounds.DENY.play();
        }
        ask(Act.BUY, picked.offer.key(), count, 0, total(picked, count));
    }

    private void haggle() {
        if (picked == null || picked.offer == null || game != null || state.tries() <= 0 || state.cut()[picked.index] != 0) return;
        ask(Act.HAGGLE, picked.offer.key(), 0, 0, 0);
    }

    private void press() {
        if (game == null || pressed || gameAge * 1000F < Haggle.FIRST) return;
        pressed = true;
        stopped = gameAge;
        int ms = Math.round(gameAge * 1000F);
        won = Haggle.hit(game.seed(), ms, game.hard());
        Zeni.play(won ? "mise.negiri_pachi" : "mise.negiri_hazure", 0.9F, 1F);
        PacketDistributor.sendToServer(new MiseNet.Ask(shop.entity(), Act.PRESS, "", ms, 0, 0));
        gameEnd = 0F;
    }

    // ------------------------------------------------------------ 答え

    void state(MiseNet.State s) {
        state = s;
        waiting = 0F;
        if (bag()) arrange();
        else if (picked != null) {
            if (left(picked) == 0) pick(null);
            else {
                count = Mth.clamp(count, 1, most(picked));
                stage.sum(total(picked, count));
            }
        }
    }

    void game(MiseNet.Game g) {
        waiting = 0F;
        game = g;
        gameAge = 0F;
        gameEnd = -1F;
        pressed = won = false;
        Zeni.play("mise.negiri_hajime", 0.8F, 1F);
    }

    void done(MiseNet.Done d) {
        waiting = 0F;
        if (d.what() == What.CLOSED) {
            quiet = true;
            onClose();
            return;
        }
        if (d.why() != Why.OK) {
            if (d.what() == What.HAGGLE && d.why() == Why.MISS) {
                stage.act("mise_warau");
                return;
            }
            UiSounds.DENY.play();
            denied = 0F;
            if (d.why() == Why.SHORT) stage.act("mise_kubifuri");
            return;
        }
        stamped = 0F;
        switch (d.what()) {
            case BUY -> {
                stage.pay(d.amount(), true);
                stage.act("mise_ojigi");
                if (picked != null) {
                    flying = picked.stack.copy();
                    flight = 0F;
                }
                Zeni.play("mise.tsutsumu", 0.7F, 1F);
            }
            case SELL -> {
                stage.pay(d.amount(), false);
                stage.act("mise_uketoru");
            }
            case TOGI, NAOSHI -> {
                stage.pay(d.amount(), true);
                stage.act("mise_shigoto_buki_once");
                Zeni.play(d.what() == What.TOGI ? "mise.togu" : "mise.tsuchi", 0.9F, 1F);
            }
            case HAGGLE -> stage.act("mise_maitta");
            case RUMOUR -> {
                stage.pay(d.amount(), true);
                stage.act("mise_mimiuchi");
                picked = null;
                rumour = d.note().getString();
                noteAge = 0F;
                Zeni.play("mise.toru", 0.6F, 0.8F);
            }
            default -> { }
        }
    }

    void say(String text) {
        say = text;
        sayAge = 0F;
    }

    private boolean quiet;

    @Override
    public void onClose() {
        if (!quiet) PacketDistributor.sendToServer(new MiseNet.Ask(shop.entity(), Act.CLOSE, "", 0, 0, 0));
        super.onClose();
    }

    @Override
    public void removed() {
        super.removed();
        stage.close();
    }

    // ------------------------------------------------------------ 描く

    @Override
    public void renderBackground(GuiGraphics g, int mouseX, int mouseY, float partial) {
        g.fill(0, 0, width, height, 0xFF0B080A); // 店の中で埋まる
    }

    @Override
    protected void paint(Ink ink) {
        waiting = Math.max(0F, waiting - dt);
        tabAge += dt;
        noteAge += dt;
        sayAge += dt;
        denied += dt;
        stamped += dt;
        flight += dt;
        out = Motion.approach(out, picked != null ? 1F : 0F, dt, 9F);
        near = Motion.approach(near, game != null ? 1F : 0F, dt, 5F);
        float lean = Motion.outCubic(time / 0.7F);
        float cloth = clothK = Motion.approach(clothK, bag() ? 1F : 0F, dt, 7F);

        // ---- 目
        Stage.Eye to = Stage.SHELVES.mix(Stage.CLOTH, Motion.smooth(cloth));
        Stage.Eye close = new Stage.Eye(stage.abacusX - 0.16F, 1.74F, 2.42F, 3F, -13F, 35F);
        to = to.mix(close, Motion.smooth(near));
        float px = (mx / vw - 0.5F) * (1F - near), py = (my / vh - 0.5F) * (1F - near);
        stage.eye = new Stage.Eye(to.x() + px * 0.10F, to.y() - py * 0.05F + (1F - lean) * 0.10F, to.z() + (1F - lean) * 0.85F, to.yaw() + px * 1.3F, to.pitch() - py * 0.8F, to.fov());
        stage.frame(vw, vh);
        play();

        // ---- 立体の層
        hit();
        ink.flush();
        stage.render(ink.gui(), 1F, time, dt, mx, my, shelfFrom - 0.10F, shelfTo + 0.10F, boards, this::goods);
        light(ink);

        // ---- 紙と筆の層
        float a = Motion.clamp((time - 0.25F) / 0.25F) * (1F - near);
        if (a > 0.01F) {
            ink.alpha(a);
            tags(ink);
            plates(ink);
            paper(ink);
            purse(ink);
            ink.alpha(1F);
        }
        if (near > 0.02F) haggling(ink);
        bubble(ink);
        curtain(ink);
        if (!bag()) hintsRow(ink, a);
    }

    private float clothK;

    private void hintsRow(Ink ink, float a) {
        if (a < 0.5F || vh < 250F) return;
        float cx = (Math.max(70F, vw * 0.27F) + paperX()) / 2F;
        hints(ink, cx, vh - 7F, "Tab", "mise.hint.tab", "Enter", "mise.hint.buy", "H", "mise.hint.haggle");
    }

    /** 鍵盤で選んでいる間は、置いたままの矢印に品書きを取られない */
    private boolean keys;

    @Override
    public void mouseMoved(double x, double y) {
        keys = false;
        super.mouseMoved(x, y);
    }

    /** 指している品を、立体の並びから探す */
    private void hit() {
        hover = null;
        if (keys || game != null || time < 0.35F) return;
        for (Slot s : slots) {
            Vector3f c = stage.project(s.x, s.y + (s.bag != null ? 0.05F : s.size * 0.5F), s.z);
            float w = stage.scale(s.x, s.y, s.z) * s.size * 0.62F;
            float bottom = stage.project(s.x, s.y - (s.bag != null ? 0.02F : 0.12F), s.z + 0.14F).y;
            Slot it = s;
            float top = c.y - w;
            if (zone("slot" + s.index + tab, c.x - w, top, w * 2F, bottom - top + 3F, () -> pick(it)) > 0F && hovered("slot" + s.index + tab)) hover = s;
        }
    }

    /** 棚と台へ品を置く */
    private void goods(Stage.Pen pen) {
        if (clothK > 0.02F) {
            pen.pose.pushPose();
            pen.pose.translate(stage.across(Stage.CLOTH, (8F + (paperX() - 18F) / 2F) / vw, Stage.TOP, Stage.NUNO_Z), Stage.TOP + 0.004F, Stage.NUNO_Z);
            float w = (stage.across(Stage.CLOTH, (paperX() - 12F) / vw, Stage.TOP, Stage.NUNO_Z) - stage.across(Stage.CLOTH, 8F / vw, Stage.TOP, Stage.NUNO_Z)) / (52F / 16F);
            pen.pose.scale(w * Motion.outCubic(clothK), 1F, 0.94F * Motion.outCubic(clothK));
            pen.model(stage.part("furoshiki"), 14);
            pen.pose.popPose();
        } else pen.part("shikimono", stage.clothX, Stage.TOP + 0.002F, Stage.CLOTH_Z, 2F, 15);
        int n = 0;
        for (Slot s : slots) {
            boolean on = s == hover, taken = s == picked;
            s.lift = Motion.approach(s.lift, on || taken ? 1F : 0F, dt, 12F);
            s.sway = Motion.approach(s.sway, on ? 1F : 0F, dt, 10F);
            float in = Motion.outBack(Motion.clamp((tabAge - 0.018F * n++) / 0.28F));
            if (in <= 0F || s.offer != null && left(s) == 0) continue;
            float yaw = on || taken ? Mth.sin(time * 1.9F) * 16F * s.lift : (s.index * 37 % 9 - 4) * 1.6F;
            if (s.bag != null) {
                pen.item(s.stack, s.x, s.y - s.size * 0.34F + 0.05F * s.lift, s.z, s.size * in, yaw * 0.5F, -62F, on || taken ? 15 : 14);
                continue;
            }
            float k = taken ? Motion.smooth(out) : 0F;
            float x = Mth.lerp(k, s.x, stage.clothX), z = Mth.lerp(k, s.z, Stage.CLOTH_Z + 0.15F), y = Mth.lerp(k, s.y + 0.03F * s.lift, Stage.TOP - s.size * 0.24F) + 0.35F * Mth.sin(k * Mth.PI);
            float size = s.size * in * (1F + 0.07F * s.lift) * Mth.lerp(k, 1F, 0.94F);
            int heap = Math.min(3, s.stack.getMaxStackSize() > 1 && s.offer.stack().getCount() > 1 ? 3 : 1);
            for (int h = heap - 1; h >= 0; h--) {
                float o = h == 0 ? 0F : (h == 1 ? -1F : 1F) * size * 0.26F;
                pen.item(s.stack, x + o, y, z - 0.07F * h, size * (h == 0 ? 1F : 0.82F), yaw + h * 14F, -46F * k, on || taken ? 15 : 14);
            }
        }
        if (flight < 0.6F && !flying.isEmpty()) {
            float u = flight / 0.6F, e = u * u;
            pen.item(flying, Mth.lerp(e, stage.clothX, 0.1F), Stage.TOP + 0.05F + 0.55F * Mth.sin(u * 2.2F), Mth.lerp(e, 0.14F, 2.9F), 0.34F, 200F * u, 0F, 15);
        }
    }

    /** 行灯の明かりと、四隅の暗がり */
    private void light(Ink ink) {
        Vector3f l = stage.project(stage.keeperX - 0.66F, Stage.TOP + 0.36F, -0.10F);
        KitSprites k = KitSprites.get();
        float f = 1F + 0.03F * Mth.sin(time * 9F) * Mth.sin(time * 3.1F);
        ink.center(k.glow, l.x, l.y, vh * 1.25F * f, vh * 1.25F * f, 0x30FFB45A);
        ink.flush();
        int d = 0x8C0A0608, n = 0x000A0608;
        gradient(ink, 0F, 0F, vw, vh * 0.22F, 0xB40A0608, 0xB40A0608, n, n);
        gradient(ink, 0F, vh * 0.86F, vw, vh * 0.14F, n, n, d, d);
        gradient(ink, 0F, 0F, vw * 0.10F, vh, d, n, n, d);
        gradient(ink, paperX() - 26F, 0F, vw - paperX() + 26F, vh, n, d, d, n);
    }

    /** 四隅の色を混ぜた面。左上・右上・右下・左下 */
    private static void gradient(Ink ink, float x, float y, float w, float h, int a, int b, int c, int d) {
        ink.flush();
        ink.gui().flush();
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.setShader(GameRenderer::getPositionColorShader);
        BufferBuilder q = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
        Matrix4f m = ink.gui().pose().last().pose();
        q.addVertex(m, x, y, 0F).setColor(a);
        q.addVertex(m, x, y + h, 0F).setColor(d);
        q.addVertex(m, x + w, y + h, 0F).setColor(c);
        q.addVertex(m, x + w, y, 0F).setColor(b);
        BufferUploader.drawWithShader(q.buildOrThrow());
    }

    // ------------------------------------------------------------ 値札

    private void tags(Ink ink) {
        KitSprites k = KitSprites.get();
        boolean narrow = slots.size() > 1 && !bag() && spacing() < 34F;
        int n = 0;
        for (Slot s : slots) {
            float in = Motion.clamp((tabAge - 0.10F - 0.018F * n++) / 0.16F);
            if (in <= 0F) continue;
            if (s.bag != null) {
                Vector3f p = stage.project(s.x, s.y, s.z + 0.13F);
                String t = s.bag.sell() > 0 ? Zeni.number(s.bag.sell()) : I18n.get("mise.tag.service");
                float w = ink.width(InkFont.MIDASHI, t, 7F) + 7F;
                ink.slice(k.slip, p.x - w / 2F, p.y - 2F, w, 10F, Kit.alpha(0xFFFFFFFF, in), 0.3F);
                ink.textCenter(InkFont.MIDASHI, t, p.x, p.y + 3F, 7F, Kit.alpha(s == picked ? RED : INK, in));
                continue;
            }
            Vector3f p = stage.project(s.x, s.y - 0.055F, s.z + 0.34F);
            boolean gone = left(s) == 0, cut = state.cut()[s.index] == 1;
            Jutsu j = JutsuScrolls.jutsu(s.stack);
            float room = Math.min(70F, spacing() - 3F), size = narrow ? 7F : Mth.clamp(vh / 34F, 7.5F, 11F) * (rows == 3 ? 0.9F : 1F);
            String price = Zeni.number(price(s.offer, s.index)), name = j != null ? j.displayName().getString() : s.offer.stack().getHoverName().getString();
            int per = s.offer.stack().getCount();
            if (per > 1) name = name + " ×" + per;
            float nw = ink.fit(InkFont.MIDASHI, name, size * 0.74F, room - 5F);
            float w = Math.min(room, Math.max(ink.width(InkFont.FUDE, price, size) + size + 8F, ink.width(InkFont.MIDASHI, name, nw) + 6F)), h = size * 2.05F;
            float drop = s.sway * Mth.sin(time * 5F) * 1.4F, y = p.y - 1F;
            float shake = s == picked && denied < 0.4F ? Mth.sin(denied * 50F) * 3F * (1F - denied / 0.4F) : 0F;
            var pose = ink.gui().pose();
            ink.flush();
            pose.pushPose();
            pose.translate(p.x + shake, y, 0F);
            pose.mulPose(com.mojang.math.Axis.ZP.rotationDegrees((s.index * 53 % 7 - 3) * 0.7F + drop));
            ink.pose();
            boolean special = s.offer.rare();
            ink.slice(k.slip, -w / 2F, 0F, w, h, Kit.alpha(special ? 0xFFFFD9C2 : s == picked || s == hover ? 0xFFFFFFFF : 0xFFE9E2D2, in), 0.34F);
            ink.textCenter(InkFont.MIDASHI, name, 0F, h * 0.29F, nw, Kit.alpha(DIM, in));
            if (gone) {
                ink.textCenter(InkFont.FUDE, I18n.get("mise.tag.gone"), 0F, h * 0.67F, size * 0.95F, Kit.alpha(0xFF8A7A68, in));
            } else {
                boolean poor = price(s.offer, s.index) > mon();
                int col = poor ? 0xFF9A8878 : cut ? RED : INK;
                float pw = ink.width(InkFont.FUDE, price, size), mw = ink.width(InkFont.MIDASHI, I18n.get("mise.unit"), size * 0.62F);
                ink.text(InkFont.FUDE, price, -(pw + mw + 1.5F) / 2F, h * 0.68F, size, Kit.alpha(col, in));
                ink.text(InkFont.MIDASHI, I18n.get("mise.unit"), -(pw + mw + 1.5F) / 2F + pw + 1.5F, h * 0.73F, size * 0.62F, Kit.alpha(col, in));
            }
            if (j != null && minecraft.player != null && NinjaData.of(minecraft.player).knows(j.id())) KitDraw.roundSeal(ink, I18n.get("mise.tag.known"), w / 2F - 1F, 1F, size * 0.95F, Kit.SHU, in);
            if (s.offer.daily()) {
                ink.center(k.seal, -w / 2F - 1.5F, -1F, size * 0.95F, size * 0.95F, Kit.alpha(special ? Kit.SHU : 0xFF3E6A5A, in));
                ink.textCenter(InkFont.MIDASHI, I18n.get(special ? "mise.tag.rare" : "mise.tag.daily"), -w / 2F - 1.5F, -0.9F, size * 0.55F, Kit.alpha(0xFFFFF4DF, in));
            }
            ink.flush();
            pose.popPose();
            ink.pose();
        }
        if (!bag() && pages > 1) {
            float cx = (Math.max(70F, vw * 0.27F) + paperX() - 8F) / 2F, y = stage.project(0F, Stage.TOP, -0.45F).y - 7F;
            for (int i = 0; i < pages; i++) {
                float x = cx + (i - (pages - 1) / 2F) * 11F;
                int to = i;
                float h = zone("page" + i, x - 5F, y - 5F, 10F, 10F, () -> turn(to - page));
                ink.center(i == page ? k.bead : k.beadRing, x, y, 6F + h * 2F, 6F + h * 2F, i == page ? 0xFFFFFFFF : Kit.alpha(Kit.WASHI, 0.8F));
            }
        }
        if (bag() && slots.isEmpty()) ink.textCenter(InkFont.MIDASHI, I18n.get("mise.bag.empty"), paperX() / 2F, vh * 0.52F, 10F, Kit.alpha(Kit.WASHI, Motion.clamp(tabAge / 0.3F)));
    }

    private float spacing() {
        return (paperX() - 8F - Math.max(70F, vw * 0.27F)) / Math.max(1, cols);
    }

    // ------------------------------------------------------------ 吊り札

    @Nullable
    private static School school(String t) {
        for (School s : School.values()) if (s.getSerializedName().equals(t)) return s;
        return null;
    }

    /** 上に下がる木札。系統の棚は紋、ほかは字 */
    private void plates(Ink ink) {
        KitSprites k = KitSprites.get();
        // 屋号
        String yagou = shop.trade().yagou(shop.yagou()).getString(), trade = shop.trade().label().getString();
        float ns = ink.fit(InkFont.FUDE, yagou, Mth.clamp(vh / 15F, 15F, 24F), Math.max(70F, vw * 0.27F) - 14F);
        ink.outline(0xC0140C0E, 1.2F).text(InkFont.FUDE, yagou, 9F, 5F + ns * 0.55F, ns, 0xFFF6E8CB);
        ink.text(InkFont.MIDASHI, trade, 10F, 8F + ns * 1.25F, 7.5F, 0xFFD8C39A);
        ink.plain();

        boolean icons = icons();
        float left = Math.max(70F, vw * 0.27F) + 2F, right = vw - 6F, x = left;
        float d = 0F, size = 8.6F, room = right - left;
        int marks = 0;
        for (String t : tabs) if (school(t) != null) marks++;
        boolean small = false;
        float words = words(ink, false, size);
        if (marks > 0) {
            small = room - words < marks * 17F; // 系統が増えて並び切らない時は、字の札を短い名にする
            if (small) words = words(ink, true, size = 7.6F);
            d = Mth.clamp((room - words) / marks, 9F, 23F);
        } else if (words > room) size *= room / words;
        for (String t : tabs) {
            boolean on = t.equals(tab);
            School s = icons ? school(t) : null;
            float w = s != null ? d : ink.width(InkFont.MIDASHI, name(t, small), size) + 11F, h = s != null ? d * 0.94F : 15F;
            float hv = zone("tab" + t, x, 0F, w, h + 8F, () -> open(t));
            float y = 4F + (on ? 3F : 0F) + hv * 1.5F + 1.2F * Mth.sin(time * 1.4F + x * 0.05F) * 0.4F;
            ink.fill(x + w * 0.28F, 0F, 0.8F, y + 1F, 0xFF6E2A20);
            ink.fill(x + w * 0.72F, 0F, 0.8F, y + 1F, 0xFF6E2A20);
            if (s != null) {
                KitDraw.schoolIcon(ink, s, x + d / 2F, y + d / 2F, d * 0.86F, on ? 1F : hv * 0.4F, on ? 1F : 0.86F, true);
                if (hv > 0.3F || on) {
                    String l = I18n.get("school.ninkai." + s.getSerializedName());
                    ink.outline(0xE0140C0E, 1.2F).textCenter(InkFont.MIDASHI, l, x + d / 2F, y + d + 5F, 7.5F, Kit.alpha(0xFFF6E8CB, on ? 1F : hv));
                    ink.plain();
                }
                x += d;
            } else {
                ink.slice(k.tab, x, y, w, h, on ? 0xFF7A3A26 : Kit.mix(0xFF3A2A22, 0xFF5A3A2A, hv), 0.4F);
                ink.fill(x + 1F, y + h - 1F, w - 2F, 0.8F, t.equals(DAILY) ? 0xFFE0653C : 0x60F0D8A8);
                ink.textCenter(InkFont.MIDASHI, name(t, small), x + w / 2F, y + h / 2F, size, on ? 0xFFFFF1D2 : 0xFFD8C8A8);
                x += w + 4F;
            }
        }
        if (shop.rumour() > 0 && !state.heard() && !bag()) { // 店主の脇の「うわさ」
            String t = I18n.get("mise.rumour.ask", Zeni.mon(shop.rumour()));
            float w = ink.width(InkFont.MIDASHI, t, 8F) + 14F, bx = 8F, by = vh - 21F;
            float hv = zone("rumour", bx, by, w, 14F, () -> ask(Act.RUMOUR, "", 0, 0, 0));
            ink.slice(k.slip, bx, by, w, 14F, Kit.mix(0xFFE6DCC6, 0xFFFFFFFF, hv), 0.4F);
            ink.textCenter(InkFont.MIDASHI, t, bx + w / 2F, by + 7F, 8F, Kit.mix(INK, RED, hv));
        }
    }

    /** 系統ごとに分けた棚を持つ店か */
    private boolean icons() {
        for (String t : tabs) if (school(t) != null) return true;
        return false;
    }

    /** 字で書いた札をぜんぶ並べた幅 */
    private float words(Ink ink, boolean small, float size) {
        float w = 0F;
        for (String t : tabs) if (school(t) == null) w += ink.width(InkFont.MIDASHI, name(t, small), size) + 15F;
        return w;
    }

    private static String name(String t, boolean small) {
        String key = "mise.shelf." + t;
        return I18n.get(small && I18n.exists(key + ".short") ? key + ".short" : key);
    }

    // ------------------------------------------------------------ 品書きの紙

    private void paper(Ink ink) {
        float w = paperW(), x = paperX(), y = icons() ? 38F : 27F, h = vh - y - 27F;
        KitDraw.washi(ink, x, y, w, h);
        Slot s = hover != null && hover != picked ? hover : picked;
        float ix = x + 9F, iw = w - 18F;
        if (s == null) {
            note(ink, ix, y + 9F, iw, h - 18F);
            return;
        }
        boolean act = s == picked;
        float bottom = y + h - 8F, foot = act ? s.bag != null ? 58F : 62F : 26F;
        float yy = s.offer != null && JutsuScrolls.jutsu(s.stack) != null ? scroll(ink, JutsuScrolls.jutsu(s.stack), ix, y + 9F, iw, bottom - foot) : thing(ink, s, ix, y + 9F, iw, bottom - foot);
        price(ink, s, act, ix, bottom - foot, iw, foot);
    }

    private static final Map<String, List<Flow.Line>> LINES = new LinkedHashMap<>();
    private static int linesEpoch = -1;

    private static List<Flow.Line> wrap(Ink ink, String text, float w) {
        if (linesEpoch != Kit.epoch() || LINES.size() > 200) {
            LINES.clear();
            linesEpoch = Kit.epoch();
        }
        return LINES.computeIfAbsent(Math.round(w) + "|" + Flow.SIZE + "|" + text, k -> Flow.wrap(ink, text, w));
    }

    private static float body(Ink ink, String text, float x, float y, float w, float limit, int color) {
        for (Flow.Line l : wrap(ink, text, w)) {
            if (y + Flow.LINE > limit) {
                ink.text(InkFont.MIDASHI, "…", x, y + 2F, Flow.SIZE, color);
                return limit;
            }
            l.draw(ink, x, y + Flow.LINE * 0.5F, color, 1F);
            y += Flow.LINE;
        }
        return y;
    }

    private static float rule(Ink ink, float x, float y, float w) {
        ink.fill(x, y + 2F, w, Math.max(0.5F, ink.px()), 0xC0B39C78);
        return y + 5F;
    }

    /** 術の巻物: 術の絵・等級・印・覚えているか */
    private float scroll(Ink ink, Jutsu j, float x, float y, float w, float limit) {
        School s = j.school();
        LocalPlayer p = minecraft.player;
        NinjaData d = NinjaData.of(p);
        KitSprites k = KitSprites.get();
        boolean known = d.knows(j.id());
        float ic = 27F;
        ink.center(k.splashWide, x + w * 0.5F, y + 14F, w * 1.02F, 28F, Kit.alpha(Kit.mix(Kit.rgb(s.main), 0xFFF2E6CC, 0.2F), 0.26F));
        ResourceLocation tex = MipTexture.icon(j.icon());
        KitDraw.jutsuIcon(ink, tex, s, x + ic / 2F, y + ic / 2F, ic, 1F);
        KitDraw.rank(ink, j.rank(), x + w - 8F, y + 8F, 15F, 1F);
        float tx = x + ic + 5F;
        ink.text(InkFont.MIDASHI, I18n.get("school.ninkai." + s.getSerializedName()), tx, y + 5F, 7.2F, DIM);
        String name = j.displayName().getString();
        ink.text(InkFont.FUDE, name, tx, y + 17.5F, ink.fit(InkFont.FUDE, name, 13.5F, w - ic - 20F), INK);
        y += ic + 4F;
        String mark = known ? I18n.get("mise.scroll.known") : d.level >= j.rank().level ? I18n.get("mise.scroll.ready") : I18n.get("mise.scroll.level", j.rank().level);
        ink.text(InkFont.MIDASHI, mark, x, y + 4F, ink.fit(InkFont.MIDASHI, mark, 7.6F, w), known ? 0xFF3E6A5A : d.level >= j.rank().level ? DIM : RED);
        y = rule(ink, x, y + 8F, w);
        List<HandSign> signs = j.signs();
        if (!signs.isEmpty()) {
            float box = Math.min(13F, (w + 2F) / signs.size() - 2F);
            for (int i = 0; i < signs.size(); i++) {
                float cx = x + box / 2F + i * (box + 2F);
                boolean last = i == signs.size() - 1;
                ink.center(last ? k.sealRound : k.beadRing, cx, y + box / 2F, box, box, last ? Kit.SHU : 0xFF4A434A);
                ink.textCenter(InkFont.FUDE, signs.get(i).kanji, cx, y + box / 2F, box * 0.64F, last ? 0xFFF9EFD9 : INK);
            }
            y = rule(ink, x, y + box + 1F, w);
        }
        String key = j.langKey() + ".desc";
        return body(ink, I18n.exists(key) ? I18n.get(key) : "", x, y, w, limit, INK);
    }

    /** ふつうの品: 名と、品についている説き書き */
    private float thing(Ink ink, Slot s, float x, float y, float w, float limit) {
        String name = s.stack.getHoverName().getString();
        ink.text(InkFont.FUDE, name, x, y + 8F, ink.fit(InkFont.FUDE, name, 14.5F, w), INK);
        y = rule(ink, x, y + 17F, w);
        List<Component> tip = s.stack.getTooltipLines(Item.TooltipContext.of(minecraft.level), minecraft.player, TooltipFlag.NORMAL);
        List<String> texts = new ArrayList<>();
        for (int i = 1; i < tip.size(); i++) {
            String t = ChatFormatting.stripFormatting(tip.get(i).getString());
            if (t != null && !t.isBlank()) texts.add(t.strip());
        }
        // 折り返した行と通しの一文が両方あれば、通しの方だけ
        for (int i = 0; i < texts.size(); i++) for (int k = 0; k < texts.size(); k++) if (i != k && texts.get(k).contains(texts.get(i)) && (texts.get(k).length() > texts.get(i).length() || k < i)) {
            texts.remove(i--);
            break;
        }
        for (int i = 0; i < texts.size(); i++) {
            y = body(ink, texts.get(i), x, y, w, limit, i == 0 ? INK : DIM);
            if (y >= limit) return y;
        }
        return y;
    }

    /** 値・数・決める札 */
    private void price(Ink ink, Slot s, boolean act, float x, float y, float w, float h) {
        KitSprites k = KitSprites.get();
        rule(ink, x, y - 4F, w);
        boolean sell = s.bag != null;
        int each = sell ? s.bag.sell() : price(s.offer, s.index), n = act ? count : 1, sum = each * n;
        float cy = y + 9F;
        if (!sell || each > 0) {
            ink.text(InkFont.MIDASHI, I18n.get(sell ? "mise.price.sell" : "mise.price.buy"), x, cy, 7.5F, DIM);
            String num = Zeni.number(sum), unit = I18n.get("mise.unit");
            boolean poor = !sell && sum > mon();
            float shake = act && denied < 0.4F ? Mth.sin(denied * 50F) * 3F * (1F - denied / 0.4F) : 0F;
            float uw = ink.width(InkFont.MIDASHI, unit, 8F), nw = ink.width(InkFont.FUDE, num, 16F);
            ink.text(InkFont.FUDE, num, x + w - uw - 2F - nw + shake, cy, 16F, poor ? RED : INK);
            ink.text(InkFont.MIDASHI, unit, x + w - uw + shake, cy + 2F, 8F, poor ? RED : INK);
            if (!sell && sum != s.offer.price() * n) { // 元の値を線で消す
                String was = Zeni.number((long) s.offer.price() * n);
                float ww = ink.width(InkFont.MIDASHI, was, 7F), wx = x + w - uw - 6F - nw - ww;
                ink.text(InkFont.MIDASHI, was, wx, cy + 1F, 7F, 0xFF9A8A78);
                ink.fill(wx - 1F, cy + 0.8F, ww + 2F, Math.max(0.6F, ink.px()), RED);
            }
        }
        if (!act) {
            String t = s.offer != null && left(s) == 0 ? I18n.get("mise.sold_out") : left(s) > 0 && !sell ? I18n.get("mise.left", left(s)) : "";
            ink.text(InkFont.MIDASHI, t, x, y + 21F, 7F, DIM);
            return;
        }
        // 数
        float by = y + h - 17F;
        if (!sell || each > 0) {
            float my = y + 25F;
            ink.text(InkFont.MIDASHI, I18n.get("mise.count"), x, my, 7.5F, DIM);
            int most = most(s);
            float bx = x + w - 62F;
            step(ink, "less", "－", bx, my, count > 1, () -> more(-1), () -> more(-64));
            ink.textCenter(InkFont.FUDE, String.valueOf(count), bx + 31F, my, 12F, INK);
            step(ink, "more", "＋", bx + 48F, my, count < most, () -> more(1), () -> more(64));
            if (!sell && left(s) > 0) ink.text(InkFont.MIDASHI, I18n.get("mise.left", left(s)), x + ink.width(InkFont.MIDASHI, I18n.get("mise.count"), 7.5F) + 4F, my, 6.6F, 0xFF9A8A78);
        }
        if (sell) {
            float bw = s.bag.sell() > 0 ? 1F : 0F, parts = bw + (s.bag.togi() > 0 ? 1F : 0F) + (s.bag.naoshi() > 0 ? 1F : 0F), cw = (w - (parts - 1F) * 3F) / Math.max(1F, parts), bx = x;
            if (s.bag.sell() > 0) {
                button(ink, "sell", I18n.get("mise.do.sell"), null, bx, by, cw, true, true, this::buy);
                bx += cw + 3F;
            }
            if (s.bag.togi() > 0) {
                button(ink, "togi", I18n.get("mise.do.togi"), Zeni.mon(s.bag.togi()), bx, by, cw, mon() >= s.bag.togi(), false, () -> ask(Act.TOGI, "", s.bag.slot(), 0, s.bag.togi()));
                bx += cw + 3F;
            }
            if (s.bag.naoshi() > 0) button(ink, "naoshi", I18n.get("mise.do.naoshi"), Zeni.mon(s.bag.naoshi()), bx, by, cw, mon() >= s.bag.naoshi(), false, () -> ask(Act.NAOSHI, "", s.bag.slot(), 0, s.bag.naoshi()));
            return;
        }
        byte c = state.cut()[s.index];
        float hw = w * 0.40F;
        boolean can = c == 0 && state.tries() > 0;
        String label = c == 1 ? I18n.get("mise.do.cut") : c == 2 ? I18n.get("mise.do.missed") : I18n.get("mise.do.haggle");
        button(ink, "haggle", label, c == 0 ? I18n.get("mise.do.tries", state.tries()) : null, x, by, hw, can, false, this::haggle);
        button(ink, "buy", I18n.get("mise.do.buy"), null, x + hw + 3F, by, w - hw - 3F, sum <= mon(), true, this::buy);
        if (stamped < 1.2F) {
            float z = Motion.stamp(Motion.clamp(stamped / 0.16F));
            KitDraw.roundSeal(ink, I18n.get("mise.stamp"), x + w - 20F, y - 12F, 26F * z, Kit.SHU, Motion.clamp((1.2F - stamped) / 0.4F));
        }
    }

    private void step(Ink ink, String id, String t, float x, float cy, boolean on, Runnable left, Runnable right) {
        float h = zone(id, x, cy - 6.5F, 14F, 13F, on ? left : null, on ? right : null);
        KitSprites k = KitSprites.get();
        ink.center(k.beadRing, x + 7F, cy, 12F + h, 12F + h, Kit.alpha(0xFF4A434A, on ? 1F : 0.35F));
        ink.textCenter(InkFont.MIDASHI, t, x + 7F, cy, 8F, Kit.alpha(Kit.mix(INK, RED, h), on ? 1F : 0.35F));
    }

    private void button(Ink ink, String id, String t, @Nullable String sub, float x, float y, float w, boolean on, boolean strong, Runnable run) {
        KitSprites k = KitSprites.get();
        float hv = zone(id, x, y, w, 17F, run), a = (on ? 1F : 0.45F) * (waiting > 0F && waiting < 1.85F ? 0.6F : 1F);
        int base = strong ? Kit.mix(0xFFA8301F, 0xFFD2452C, hv) : Kit.mix(0xFF3A3238, 0xFF5C4A48, hv);
        ink.slice(k.tab, x, y, w, 17F, Kit.alpha(base, a), 0.45F);
        float cy = y + (sub == null ? 8.5F : 6.2F);
        ink.textCenter(InkFont.MIDASHI, t, x + w / 2F, cy, ink.fit(InkFont.MIDASHI, t, sub == null ? 9.5F : 8F, w - 6F), Kit.alpha(0xFFFFF4DF, Math.max(0.6F, a)));
        if (sub != null) ink.textCenter(InkFont.MIDASHI, sub, x + w / 2F, y + 13F, ink.fit(InkFont.MIDASHI, sub, 5.8F, w - 5F), Kit.alpha(0xFFE8D8B4, Math.max(0.6F, a)));
    }

    /** 何も選んでいない時: 店の口上と、値の事情。噂を買えばそれを */
    private void note(Ink ink, float x, float y, float w, float h) {
        float limit = y + h;
        if (rumour != null) {
            ink.text(InkFont.FUDE, I18n.get("mise.rumour.title"), x, y + 9F, 15F, RED);
            y = rule(ink, x, y + 19F, w);
            body(ink, rumour, x, y + 1F, w, limit, INK);
            return;
        }
        String title = I18n.get(bag() ? "mise.note.bag" : "mise.note.title");
        ink.text(InkFont.FUDE, title, x, y + 8F, ink.fit(InkFont.FUDE, title, 14F, w), INK);
        y = rule(ink, x, y + 17F, w);
        y = body(ink, I18n.get("mise.note." + (bag() ? "bag" : shop.trade().id) + ".text"), x, y, w, limit, INK) + 3F;
        if (bag()) {
            body(ink, I18n.get("mise.note.cash", Zeni.mon(state.cash())), x, y, w, limit, DIM);
            return;
        }
        for (MiseNet.Rate r : state.rates()) {
            int pc = Math.round((r.factor() - 1F) * 100F);
            y = body(ink, I18n.get("mise.rate." + r.why(), (pc > 0 ? "+" : "−") + Math.abs(pc) + "%"), x, y, w, limit, pc > 0 ? RED : 0xFF3E6A5A);
        }
        body(ink, I18n.get("mise.note.haggle", state.tries()), x, y + 2F, w, limit, DIM);
    }

    /** 懐の銭。増えも減りも数えて動く */
    private void purse(Ink ink) {
        int m = mon();
        if (purse < 0F) purse = m;
        float d = m - purse;
        purse = Math.abs(d) < 0.6F ? m : purse + d * (1F - (float) Math.exp(-dt * 7F)) + Math.signum(d) * Math.min(Math.abs(d), dt * 20F);
        KitSprites k = KitSprites.get();
        float w = paperW(), x = paperX(), y = vh - 23F;
        KitDraw.inkPanel(ink, x, y, w, 19F, 0.72F, 1F);
        ink.center(k.mon, x + 13F, y + 9.5F, 13F, 13F, 0xFFFFFFFF);
        ink.text(InkFont.MIDASHI, I18n.get("mise.purse"), x + 23F, y + 9.5F, 7.5F, Kit.WASHI_DIM);
        String t = Zeni.number(Math.round(purse)), unit = I18n.get("mise.unit");
        float uw = ink.width(InkFont.MIDASHI, unit, 8F);
        ink.textRight(InkFont.MIDASHI, unit, x + w - 9F, y + 11F, 8F, Kit.WASHI_DIM);
        ink.textRight(InkFont.FUDE, t, x + w - 11F - uw, y + 9.5F, 14F, d > 1F ? Kit.KIN_BRIGHT : d < -1F ? 0xFFF0A088 : Kit.WASHI);
    }

    // ------------------------------------------------------------ 値切り

    private void play() {
        if (game == null) {
            stage.slide = -1F;
            return;
        }
        gameAge += dt;
        float ms = (pressed ? stopped : gameAge) * 1000F;
        stage.zone = Haggle.mid(game.seed());
        stage.zoneHalf = Haggle.half(game.hard());
        stage.slide = Haggle.at(game.seed(), ms, game.hard());
        if (!pressed && ms > Haggle.LAST) {
            pressed = true;
            stopped = Haggle.LAST / 1000F;
            won = false;
            PacketDistributor.sendToServer(new MiseNet.Ask(shop.entity(), Act.PRESS, "", Haggle.LAST + 1, 0, 0));
            gameEnd = 0F;
        }
        if (gameEnd >= 0F) {
            gameEnd += dt;
            if (gameEnd > 1.25F) game = null;
        }
    }

    private void haggling(Ink ink) {
        KitSprites k = KitSprites.get();
        float a = Motion.smooth(near), bar = vh * 0.105F * a;
        ink.fill(0F, 0F, vw, bar, 0xE6100B0D);
        ink.fill(0F, vh - bar, vw, bar, 0xE6100B0D);
        if (game == null) return;
        zone("press", 0F, 0F, vw, vh, this::press);
        Vector3f p = stage.komaAt();
        if (pressed) {
            float u = Motion.clamp(gameEnd / 0.35F);
            float d = (30F + 60F * Motion.outCubic(u));
            if (won) {
                ink.center(k.glow, p.x, p.y, d * 1.6F, d * 1.6F, Kit.alpha(0xFFFFD98A, (1F - u) * 0.9F));
                ink.rotated(k.splash2, p.x, p.y, d, d, 30F, Kit.alpha(Kit.KIN_BRIGHT, 1F - Motion.span(gameEnd, 0.3F, 0.8F)));
            }
            String t = I18n.get(won ? "mise.haggle.win" : "mise.haggle.miss");
            float z = 34F * Motion.stamp(Motion.clamp(gameEnd / 0.18F)), sx = won ? 0F : Mth.sin(gameEnd * 46F) * 4F * (1F - u);
            ink.outline(0xE0140C0E, 2F).textCenter(InkFont.FUDE, t, vw / 2F + sx, vh * 0.27F, ink.fit(InkFont.FUDE, t, z, vw * 0.8F), won ? 0xFFFFE3A8 : 0xFFD8CDB8);
            ink.plain();
        } else {
            String t = I18n.get("mise.haggle.how");
            ink.textCenter(InkFont.MIDASHI, t, vw / 2F, vh - bar / 2F, ink.fit(InkFont.MIDASHI, t, 10F, vw - 20F), Kit.WASHI);
            ink.center(k.halo, p.x, p.y, 16F, 16F, 0x90FFE0A0);
        }
    }

    // ------------------------------------------------------------ 吹き出し・暖簾

    private void bubble(Ink ink) {
        if (say.isEmpty() || sayAge > 4.2F) return;
        float a = Motion.clamp(sayAge / 0.12F) * Motion.clamp((4.2F - sayAge) / 0.4F);
        int show = Math.min(say.length(), 1 + (int) (sayAge * 26F));
        float max = Math.min(150F, vw * 0.32F);
        List<Flow.Line> all = wrap(ink, say, max);
        float w = 0F;
        for (Flow.Line l : all) w = Math.max(w, l.width());
        w += 16F;
        float h = all.size() * Flow.LINE + 9F;
        Vector3f head = stage.project(stage.keeperX + 0.30F, 1.74F, Stage.KEEPER_Z);
        float x = Mth.clamp(head.x + 6F, 12F, vw - w - 4F), y = Mth.clamp(head.y - h * 0.62F, near > 0.5F ? 28F : 44F, vh - h - 4F);
        KitSprites k = KitSprites.get();
        ink.alpha(a);
        ink.slice(k.slip, x, y, w, h, 0xFFFFFFFF, 0.5F);
        ink.rotated(k.chevron, x - 0.5F, y + h * 0.62F, 8F, 6F, -90F, 0xFFEFE6D2);
        float yy = y + 4.5F;
        int left = show;
        for (Flow.Line l : all) {
            for (Flow.Piece p : l.pieces()) {
                if (left <= 0) break;
                String t = p.text().substring(0, Math.min(left, p.text().length()));
                left -= p.text().length();
                ink.text(InkFont.MIDASHI, t, x + 8F + p.x(), yy + Flow.LINE / 2F, Flow.SIZE, INK);
            }
            yy += Flow.LINE;
        }
        ink.alpha(1F);
    }

    /** 入る時、二枚の暖簾が左右へ分かれて、目の横を抜ける */
    private void curtain(Ink ink) {
        float t = Motion.span(time, 0.05F, 0.62F);
        if (t >= 1F) return;
        ink.flush();
        GuiGraphics g = ink.gui();
        float e = Motion.inCubic(t) * 0.35F + Motion.outCubic(t) * 0.65F, half = vw / 2F;
        ResourceLocation tex = NkId.of("textures/gui/mise/noren_" + shop.trade().id + ".png");
        RenderSystem.enableBlend();
        for (int s = -1; s <= 1; s += 2) {
            g.pose().pushPose();
            g.pose().translate(half + s * (half * 1.05F * e), -vh * 0.10F * e, 0F);
            g.pose().mulPose(com.mojang.math.Axis.ZP.rotationDegrees(s * -13F * e));
            g.pose().scale(half * (1F - 0.25F * e) / 128F, vh * 1.12F / 160F, 1F);
            g.blit(tex, s < 0 ? -128 : 0, 0, s < 0 ? 0 : 128, 0, 128, 160, 256, 160);
            g.pose().popPose();
        }
    }

    // ------------------------------------------------------------ 入力

    @Override
    public boolean mouseScrolled(double x, double y, double dx, double dy) {
        if (game != null || dy == 0) return true;
        int by = dy > 0 ? -1 : 1;
        if (x / k > paperX() && picked != null) more(-by * (hasShiftDown() ? 10 : 1));
        else turn(by);
        return true;
    }

    @Override
    protected boolean pressed(int key, int scan) {
        if (game != null) {
            if (key == GLFW.GLFW_KEY_SPACE || key == GLFW.GLFW_KEY_ENTER || key == GLFW.GLFW_KEY_KP_ENTER || key == GLFW.GLFW_KEY_H) {
                press();
                return true;
            }
            return key != GLFW.GLFW_KEY_ESCAPE;
        }
        switch (key) {
            case GLFW.GLFW_KEY_TAB -> open(tabs.get(Math.floorMod(tabs.indexOf(tab) + (shift ? -1 : 1), tabs.size())));
            case GLFW.GLFW_KEY_LEFT -> move(-1);
            case GLFW.GLFW_KEY_RIGHT -> move(1);
            case GLFW.GLFW_KEY_UP -> move(-cols);
            case GLFW.GLFW_KEY_DOWN -> move(cols);
            case GLFW.GLFW_KEY_PAGE_UP -> turn(-1);
            case GLFW.GLFW_KEY_PAGE_DOWN -> turn(1);
            case GLFW.GLFW_KEY_ENTER, GLFW.GLFW_KEY_KP_ENTER, GLFW.GLFW_KEY_SPACE -> buy();
            case GLFW.GLFW_KEY_H -> haggle();
            case GLFW.GLFW_KEY_KP_ADD, GLFW.GLFW_KEY_EQUAL, GLFW.GLFW_KEY_D -> more(shift ? 10 : 1);
            case GLFW.GLFW_KEY_KP_SUBTRACT, GLFW.GLFW_KEY_MINUS, GLFW.GLFW_KEY_A -> more(shift ? -10 : -1);
            case GLFW.GLFW_KEY_BACKSPACE -> pick(null);
            default -> {
                return false;
            }
        }
        return true;
    }

    /** 矢印で品を選ぶ。端を越えると頁をめくる */
    private void move(int by) {
        if (slots.isEmpty()) return;
        int at = picked == null ? by > 0 ? -1 : slots.size() : slots.indexOf(picked), to = picked == null ? by > 0 ? 0 : slots.size() - 1 : at + by;
        if (to < 0 || to >= slots.size()) {
            if (pages > 1) {
                int was = page;
                turn(by > 0 ? 1 : -1);
                if (page != was && !slots.isEmpty()) pick(slots.get(by > 0 ? 0 : slots.size() - 1));
            }
            return;
        }
        keys = true;
        pick(slots.get(to));
    }

    // ------------------------------------------------------------ 撮影・試し用

    void demo(String what, int n) {
        switch (what) {
            case "tab" -> open(tabs.get(Mth.clamp(n, 0, tabs.size() - 1)));
            case "pick" -> {
                keys = true;
                pick(slots.isEmpty() ? null : slots.get(Mth.clamp(n, 0, slots.size() - 1)));
            }
            case "buy" -> buy();
            case "more" -> more(n);
            case "page" -> turn(n);
            case "haggle" -> haggle();
            case "rumour" -> ask(Act.RUMOUR, "", 0, 0, 0);
            case "win" -> auto = true;
            case "miss" -> press();
            default -> { }
        }
    }

    private boolean auto;

    @Override
    public void tick() {
        super.tick();
        if (auto && game != null && !pressed) {
            // 次の2コマのうちに朱の真ん中へ来る所を待つ
            float ms = gameAge * 1000F;
            if (ms > 900F && Math.abs(Haggle.at(game.seed(), ms, game.hard()) - Haggle.mid(game.seed())) < Haggle.half(game.hard()) * 0.6F) {
                press();
                auto = false;
            }
        }
    }
}
