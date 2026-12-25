package dev.kiso.ninkai.client.item.gaitou;

import dev.kiso.ninkai.item.gaitou.Gaitou;
import dev.kiso.ninkai.item.gaitou.GaitouNet;
import dev.kiso.ninkai.util.NkId;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.client.event.ContainerScreenEvent;
import net.neoforged.neoforge.client.event.ScreenEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * 持ち物の画面の「背の枠」。左手の枠のすぐ上にある。バニラの入れ物の枠は増やさず、画面の上に重ねて自前で通信するので、
 * 持ち物の並びを変えるほかの MOD とぶつからない。
 */
final class GaitouSlot {
    private static final ResourceLocation SURVIVAL = ResourceLocation.withDefaultNamespace("textures/gui/container/inventory.png");
    private static final ResourceLocation CREATIVE = ResourceLocation.withDefaultNamespace("textures/gui/container/creative_inventory/tab_inventory.png");
    private static final ResourceLocation EMPTY = NkId.of("textures/gui/slot_gaitou.png");

    private GaitouSlot() {}

    static void init() {
        NeoForge.EVENT_BUS.addListener(ContainerScreenEvent.Render.Background.class, e -> back(e.getContainerScreen(), e.getGuiGraphics()));
        NeoForge.EVENT_BUS.addListener(ContainerScreenEvent.Render.Foreground.class, e -> front(e.getContainerScreen(), e.getGuiGraphics(), e.getMouseX(), e.getMouseY()));
        NeoForge.EVENT_BUS.addListener(ScreenEvent.Render.Post.class, e -> tip(e.getScreen(), e.getGuiGraphics(), e.getMouseX(), e.getMouseY()));
        NeoForge.EVENT_BUS.addListener(ScreenEvent.MouseButtonPressed.Pre.class, e -> {
            if (e.getButton() <= 1 && press(e.getScreen(), e.getMouseX(), e.getMouseY())) e.setCanceled(true);
        });
        // 押した指を離した時に、バニラが「画面の外で離した」などと取らないように
        NeoForge.EVENT_BUS.addListener(ScreenEvent.MouseButtonReleased.Pre.class, e -> {
            if (over(e.getScreen(), e.getMouseX(), e.getMouseY())) e.setCanceled(true);
        });
    }

    private static boolean creative(Screen s) {
        return s instanceof CreativeModeInventoryScreen c && c.isInventoryOpen();
    }

    private static boolean shown(Screen s) {
        return s instanceof InventoryScreen || creative(s);
    }

    private static int x(Screen s) {
        return creative(s) ? 127 : 77;
    }

    private static int y(Screen s) {
        return creative(s) ? 20 : 44;
    }

    private static boolean over(Screen s, double mx, double my) {
        if (!shown(s) || !(s instanceof AbstractContainerScreen<?> c)) return false;
        double a = mx - c.getGuiLeft() - x(s), b = my - c.getGuiTop() - y(s);
        return a >= -1 && a < 17 && b >= -1 && b < 17;
    }

    private static ItemStack stack() {
        LocalPlayer p = Minecraft.getInstance().player;
        return p == null ? ItemStack.EMPTY : Gaitou.stack(p);
    }

    private static void back(AbstractContainerScreen<?> s, GuiGraphics g) {
        if (!shown(s)) return;
        int x = s.getGuiLeft() + x(s), y = s.getGuiTop() + y(s);
        // 左手の枠の絵をそのまま写す（画面の絵を替えるリソースパックにも合う）
        if (creative(s)) g.blit(CREATIVE, x - 1, y - 1, 34, 19, 18, 18);
        else g.blit(SURVIVAL, x - 1, y - 1, 76, 61, 18, 18);
        g.blit(EMPTY, x, y, 0, 0, 16, 16, 16, 16);
    }

    /** ここの座標は画面の左上から */
    private static void front(AbstractContainerScreen<?> s, GuiGraphics g, int mx, int my) {
        if (!shown(s)) return;
        int x = x(s), y = y(s);
        ItemStack in = stack();
        if (!in.isEmpty()) {
            // 空の時の影絵を隠す
            if (creative(s)) g.blit(CREATIVE, x, y, 35, 20, 16, 16);
            else g.blit(SURVIVAL, x, y, 77, 62, 16, 16);
            g.renderItem(in, x, y);
        }
        if (over(s, mx, my)) g.fillGradient(RenderType.guiOverlay(), x, y, x + 16, y + 16, 0x80FFFFFF, 0x80FFFFFF, 0);
    }

    private static void tip(Screen s, GuiGraphics g, int mx, int my) {
        if (!over(s, mx, my) || !((AbstractContainerScreen<?>) s).getMenu().getCarried().isEmpty()) return;
        ItemStack in = stack();
        if (in.isEmpty()) g.renderTooltip(Minecraft.getInstance().font, Component.translatable("gui.ninkai.back_slot"), mx, my);
        else g.renderTooltip(Minecraft.getInstance().font, in, mx, my);
    }

    private static boolean press(Screen s, double mx, double my) {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer p = mc.player;
        if (p == null || !shown(s) || !(s instanceof AbstractContainerScreen<?> c)) return false;
        ItemStack in = Gaitou.stack(p), held = c.getMenu().getCarried();
        if (!over(s, mx, my)) {
            // Shift+クリックで、持ち物から直に羽織る
            Slot slot = c.getSlotUnderMouse();
            if (!(s instanceof InventoryScreen) || !Screen.hasShiftDown() || slot == null || !held.isEmpty() || !in.isEmpty() || !slot.getItem().is(Gaitou.ITEM.get()) || mc.gameMode == null) return false;
            mc.gameMode.handleInventoryMouseClick(c.getMenu().containerId, slot.index, 0, ClickType.PICKUP, p);
            swap(p, c, c.getMenu().getCarried(), in);
            return true;
        }
        if (creative(s)) {
            if (!held.isEmpty() && !held.is(Gaitou.ITEM.get()) || held.isEmpty() && in.isEmpty()) return true;
            ItemStack put = held.copyWithCount(1);
            PacketDistributor.sendToServer(new GaitouNet.Click(GaitouNet.CREATIVE, put));
            c.getMenu().setCarried(Screen.hasShiftDown() ? ItemStack.EMPTY : in.copy());
            Gaitou.mirror(p, put);
            return true;
        }
        if (Screen.hasShiftDown() && held.isEmpty()) {
            if (!in.isEmpty()) PacketDistributor.sendToServer(new GaitouNet.Click(GaitouNet.STOW, ItemStack.EMPTY));
            return true;
        }
        if (!held.isEmpty() && !held.is(Gaitou.ITEM.get()) || held.isEmpty() && in.isEmpty()) return true;
        swap(p, c, held, in);
        return true;
    }

    private static void swap(LocalPlayer p, AbstractContainerScreen<?> c, ItemStack held, ItemStack in) {
        PacketDistributor.sendToServer(new GaitouNet.Click(GaitouNet.SWAP, ItemStack.EMPTY));
        c.getMenu().setCarried(in.copy());
        Gaitou.mirror(p, held.copy());
    }
}
