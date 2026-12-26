package dev.kiso.ninkai.dev.gaitou;

import dev.kiso.ninkai.item.gaitou.Gaitou;
import dev.kiso.ninkai.item.gaitou.GaitouColor;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;

/** 外套の撮影用。台本から {@code call dev.kiso.ninkai.dev.gaitou.GaitouStage#wear hi} のように呼ぶ */
public final class GaitouStage {
    private GaitouStage() {}

    /** 羽織る。名前は yoiyami / hi / tokiwa / karecha / shironeri、off で脱ぐ */
    public static void wear(String... a) {
        String color = a[0];
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer p = mc.player;
        if (p == null || mc.getSingleplayerServer() == null) return;
        mc.getSingleplayerServer().execute(() -> {
            ServerPlayer s = mc.getSingleplayerServer().getPlayerList().getPlayer(p.getUUID());
            if (s == null) return;
            ItemStack stack = ItemStack.EMPTY;
            for (GaitouColor c : GaitouColor.values()) if (c.id.equals(color)) stack = Gaitou.ITEM.get().dyed(c);
            Gaitou.wear(s, stack);
        });
    }

    /** 布の重さ: 前に呼んだ時からの、1人1こまの平均を記録に書く */
    public static void cost() {
        long n = dev.kiso.ninkai.client.cloth.Cloths.drawn, t = dev.kiso.ninkai.client.cloth.Cloths.spent, q = dev.kiso.ninkai.client.cloth.Cloths.solved;
        com.mojang.logging.LogUtils.getLogger().info("[布] {} 人こま, 平均 {} マイクロ秒（うち計算 {}）", n, n == 0 ? 0 : t / n / 1000, n == 0 ? 0 : q / n / 1000);
        dev.kiso.ninkai.client.cloth.Cloths.drawn = dev.kiso.ninkai.client.cloth.Cloths.spent = dev.kiso.ninkai.client.cloth.Cloths.solved = 0;
    }

    /** 本人を右(+)か左(-)へ、1tick に deg 度ずつ ticks のあいだ回す */
    public static void turn(String... a) {
        rate = Float.parseFloat(a[0]);
        left = Integer.parseInt(a[1]);
        hook();
    }

    /** 見る高さを pitch へ、ticks かけて移す */
    public static void pitch(String... a) {
        LocalPlayer p = Minecraft.getInstance().player;
        if (p == null) return;
        pitchLeft = Math.max(1, Integer.parseInt(a[1]));
        pitchRate = (Float.parseFloat(a[0]) - p.getXRot()) / pitchLeft;
        hook();
    }

    private static float rate, pitchRate;
    private static int left, pitchLeft;
    private static boolean hooked;

    private static void hook() {
        if (hooked) return;
        hooked = true;
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.addListener(net.neoforged.neoforge.client.event.ClientTickEvent.Pre.class, e -> {
            LocalPlayer p = Minecraft.getInstance().player;
            if (p == null) return;
            if (left > 0) {
                left--;
                p.turn(rate / 0.15F, 0);
            }
            if (pitchLeft > 0) {
                pitchLeft--;
                p.turn(0, pitchRate / 0.15F);
            }
        });
    }
}
