package dev.kiso.ninkai.client.item.soubi;

import dev.kiso.ninkai.item.soubi.Kaburi;
import dev.kiso.ninkai.item.soubi.KaburiItem;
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

/** 持ち物の画面の「面の枠」。背の枠のすぐ上。左クリックで着け外し、右クリックで面の上げ下げ、Shift で直に出し入れ */
final class KaburiSlot {
    private static final ResourceLocation SURVIVAL = ResourceLocation.withDefaultNamespace("textures/gui/container/inventory.png");
    private static final ResourceLocation CREATIVE = ResourceLocation.withDefaultNamespace("textures/gui/container/creative_inventory/tab_inventory.png");
    private static final ResourceLocation EMPTY = NkId.of("textures/gui/slot_kaburi.png");

    private KaburiSlot() {}

    static void init() {
        var bus = NeoForge.EVENT_BUS;
        bus.addListener(ContainerScreenEvent.Render.Background.class, e -> back(e.getContainerScreen(), e.getGuiGraphics()));
        bus.addListener(ContainerScreenEvent.Render.Foreground.class, e -> front(e.getContainerScreen(), e.getGuiGraphics(), e.getMouseX(), e.getMouseY()));
        bus.addListener(ScreenEvent.Render.Post.class, e -> tip(e.getScreen(), e.getGuiGraphics(), e.getMouseX(), e.getMouseY()));
        bus.addListener(ScreenEvent.MouseButtonPressed.Pre.class, e -> {
            if (e.getButton() <= 1 && press(e.getScreen(), e.getMouseX(), e.getMouseY(), e.getButton())) e.setCanceled(true);
        });
        bus.addListener(ScreenEvent.MouseButtonReleased.Pre.class, e -> {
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
        return creative(s) ? 146 : 77;
    }

    private static int y(Screen s) {
        return creative(s) ? 20 : 26;
    }

    private static boolean over(Screen s, double mx, double my) {
        if (!shown(s) || !(s instanceof AbstractContainerScreen<?> c)) return false;
        double a = mx - c.getGuiLeft() - x(s), b = my - c.getGuiTop() - y(s);
        return a >= -1 && a < 17 && b >= -1 && b < 17;
    }

    private static ItemStack stack() {
        LocalPlayer p = Minecraft.getInstance().player;
        return p == null ? ItemStack.EMPTY : Kaburi.slot(p);
    }

    private static void back(AbstractContainerScreen<?> s, GuiGraphics g) {
        if (!shown(s)) return;
        int x = s.getGuiLeft() + x(s), y = s.getGuiTop() + y(s);
        if (creative(s)) g.blit(CREATIVE, x - 1, y - 1, 34, 19, 18, 18);
        else g.blit(SURVIVAL, x - 1, y - 1, 76, 61, 18, 18);
        g.blit(EMPTY, x, y, 0, 0, 16, 16, 16, 16);
    }

    private static void front(AbstractContainerScreen<?> s, GuiGraphics g, int mx, int my) {
        if (!shown(s)) return;
        int x = x(s), y = y(s);
        ItemStack in = stack();
        if (!in.isEmpty()) {
            if (creative(s)) g.blit(CREATIVE, x, y, 35, 20, 16, 16);
            else g.blit(SURVIVAL, x, y, 77, 62, 16, 16);
            g.renderItem(in, x, y);
        }
        if (over(s, mx, my)) g.fillGradient(RenderType.guiOverlay(), x, y, x + 16, y + 16, 0x80FFFFFF, 0x80FFFFFF, 0);
    }

    private static void tip(Screen s, GuiGraphics g, int mx, int my) {
        if (!over(s, mx, my) || !((AbstractContainerScreen<?>) s).getMenu().getCarried().isEmpty()) return;
        ItemStack in = stack();
        if (in.isEmpty()) g.renderTooltip(Minecraft.getInstance().font, Component.translatable("gui.ninkai.kaburi_slot"), mx, my);
        else g.renderTooltip(Minecraft.getInstance().font, in, mx, my);
    }

    private static boolean press(Screen s, double mx, double my, int button) {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer p = mc.player;
        if (p == null || !shown(s) || !(s instanceof AbstractContainerScreen<?> c)) return false;
        ItemStack in = Kaburi.slot(p), held = c.getMenu().getCarried();
        if (!over(s, mx, my)) {
            // Shift+クリックで、持ち物から直に着ける
            Slot slot = c.getSlotUnderMouse();
            if (!(s instanceof InventoryScreen) || !Screen.hasShiftDown() || slot == null || !held.isEmpty() || !in.isEmpty() || !Kaburi.fits(slot.getItem()) || slot.index < 9 || mc.gameMode == null) return false;
            mc.gameMode.handleInventoryMouseClick(c.getMenu().containerId, slot.index, 0, ClickType.PICKUP, p);
            swap(p, c, c.getMenu().getCarried(), in);
            return true;
        }
        if (button == 1 && held.isEmpty()) {
            flip(p);
            return true;
        }
        if (creative(s)) {
            if (!held.isEmpty() && !Kaburi.fits(held) || held.isEmpty() && in.isEmpty()) return true;
            ItemStack put = held.copyWithCount(1);
            PacketDistributor.sendToServer(new Kaburi.Click(Kaburi.CREATIVE, put));
            c.getMenu().setCarried(Screen.hasShiftDown() ? ItemStack.EMPTY : in.copy());
            Kaburi.mirror(p, put);
            return true;
        }
        if (Screen.hasShiftDown() && held.isEmpty()) {
            if (!in.isEmpty()) PacketDistributor.sendToServer(new Kaburi.Click(Kaburi.STOW, ItemStack.EMPTY));
            return true;
        }
        if (!held.isEmpty() && !Kaburi.fits(held) || held.isEmpty() && in.isEmpty()) return true;
        swap(p, c, held, in);
        return true;
    }

    private static void swap(LocalPlayer p, AbstractContainerScreen<?> c, ItemStack held, ItemStack in) {
        PacketDistributor.sendToServer(new Kaburi.Click(Kaburi.SWAP, ItemStack.EMPTY));
        c.getMenu().setCarried(in.copy());
        Kaburi.mirror(p, held.copy());
    }

    /** 着けている面を上げ下げする。面を着けていなければ false */
    static boolean flip(LocalPlayer p) {
        ItemStack s = Kaburi.worn(p);
        if (!(s.getItem() instanceof KaburiItem k) || k.style != KaburiItem.Style.MEN) return false;
        PacketDistributor.sendToServer(new Kaburi.Click(Kaburi.FLIP, ItemStack.EMPTY));
        return true;
    }
}
