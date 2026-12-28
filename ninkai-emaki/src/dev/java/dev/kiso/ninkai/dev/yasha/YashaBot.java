package dev.kiso.ninkai.dev.yasha;

import com.mojang.logging.LogUtils;
import dev.kiso.ninkai.dev.clash.ClashDebug;
import dev.kiso.ninkai.entity.yasha.Migaru;
import dev.kiso.ninkai.entity.yasha.Yasha;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Options;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/**
 * どの夜叉にも使える、強さの測り。{@code call dev.kiso.ninkai.dev.yasha.YashaBot#play attack|good|flee|off}。
 * attack=歩み寄って斬るだけ、good=弾いて隙に斬る、flee=逃げ続ける。10 秒ごとに体力・応え・返し・隙・空中戦の数を記録へ書く（{@code [YASHA] …}）。
 */
public final class YashaBot {
    private static String mode = "off";
    private static boolean ready;
    private static int clock, blows, deaths, mark;
    private static float foe = -1, me = -1, dealt, taken, lastDealt;

    private YashaBot() {}

    public static void play(String[] a) {
        mode = a.length > 0 ? a[0] : "attack";
        clock = blows = deaths = mark = 0;
        foe = me = -1;
        dealt = taken = lastDealt = 0;
        ClashDebug.auto(new String[] {mode.equals("good") ? "on" : "off", "99999"});
        if (mode.equals("off")) loose();
        if (ready) return;
        ready = true;
        NeoForge.EVENT_BUS.addListener(ClientTickEvent.Pre.class, e -> tick());
        NeoForge.EVENT_BUS.addListener(ServerTickEvent.Post.class, e -> {
            if (!mode.equals("off") && !e.getServer().getPlayerList().getPlayers().isEmpty()) measure(e.getServer().getPlayerList().getPlayers().get(0));
        });
    }

    private static void loose() {
        Options o = Minecraft.getInstance().options;
        for (KeyMapping k : new KeyMapping[] {o.keyUp, o.keyDown, o.keyLeft, o.keyRight, o.keyJump}) k.setDown(false);
    }

    private static void measure(ServerPlayer p) {
        Yasha y = p.level().getEntitiesOfClass(Yasha.class, p.getBoundingBox().inflate(64)).stream().findFirst().orElse(null);
        if (y == null || y.scene() != Yasha.Scene.FIGHT) {
            foe = me = -1;
            return;
        }
        clock++;
        if (foe >= 0 && y.getHealth() < foe) dealt += foe - y.getHealth();
        if (me >= 0 && p.getHealth() < me) taken += me - p.getHealth();
        if (me > 0 && p.getHealth() <= 0) deaths++;
        if (y.phase() != mark || clock % 200 == 0) {
            mark = y.phase();
            Migaru m = y.shibai().migaru;
            LogUtils.getLogger().info("[YASHA] {} t={}s phase={} foe={}/{} me={} dealt={} (+{}) taken={} deaths={} blows={} answers={} counters={} gaps={} duels={}", mode, clock / 20, y.phase(), (int) y.getHealth(), (int) y.getMaxHealth(), (int) p.getHealth(),
                (int) dealt, (int) (dealt - lastDealt), (int) taken, deaths, blows, m.answers, m.counters, m.gaps, m.duels);
            lastDealt = dealt;
        }
        foe = y.getHealth();
        me = p.getHealth();
    }

    private static void tick() {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer p = mc.player;
        if (p == null || mode.equals("off") || mode.equals("good")) return;
        Yasha y = null;
        for (var e : mc.level.entitiesForRendering()) if (e instanceof Yasha q) y = q;
        loose();
        if (y == null || !p.isAlive() || y.scene() != Yasha.Scene.FIGHT) return;
        Vec3 to = y.position().subtract(p.position());
        double d = to.horizontalDistance();
        boolean flee = mode.equals("flee");
        float yaw = (float) (Mth.atan2(-to.x, to.z) * Mth.RAD_TO_DEG);
        p.setYRot(Mth.approachDegrees(p.getYRot(), flee ? yaw + 180 : yaw, 25));
        p.setXRot((float) Mth.clamp(-to.y * 14, -50, 30));
        mc.options.keyUp.setDown(flee ? d < 18 : d > 2.2);
        if (flee || d > 3.6 || clock % 5 != 0) return;
        blows++;
        KeyMapping.click(mc.options.keyAttack.getKey());
    }
}
