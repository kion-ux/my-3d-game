package dev.kiso.ninkai.dev.yasha;

import com.mojang.logging.LogUtils;
import dev.kiso.ninkai.combat.Guard;
import dev.kiso.ninkai.combat.clash.Midare;
import dev.kiso.ninkai.combat.melee.Melee;
import dev.kiso.ninkai.dev.clash.ClashDebug;
import dev.kiso.ninkai.entity.yasha.Migaru;
import dev.kiso.ninkai.entity.yasha.Yasha;
import dev.kiso.ninkai.entity.yasha.shino.ShinoShibai;
import dev.kiso.ninkai.entity.yasha.shino.ShinoWaza;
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
 * attack=歩み寄って斬るだけ、good [しくじる割合]=弾き、技ごとの見切り方を守り、隙に斬る、flee=逃げ続ける、dance=見切り方だけ（撮影用）。10 秒ごとに体力・応え・返し・隙・空中戦の数を記録へ書く（{@code [YASHA] …}）。
 */
public final class YashaBot {
    private static String mode = "off";
    private static boolean ready;
    private static int clock, blows, deaths, mark;
    private static float slip = 0.15F;
    private static int guarding;
    private static float foe = -1, me = -1, dealt, taken, lastDealt;

    private YashaBot() {}

    public static void play(String[] a) {
        mode = a.length > 0 ? a[0] : "attack";
        slip = a.length > 1 ? Float.parseFloat(a[1]) : mode.equals("dance") ? 0 : 0.15F;
        clock = blows = deaths = mark = 0;
        foe = me = -1;
        dealt = taken = lastDealt = 0;
        ClashDebug.auto(new String[] {mode.equals("good") ? "on" : "off", "999999"});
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
        for (KeyMapping k : new KeyMapping[] {o.keyUp, o.keyDown, o.keyLeft, o.keyRight, o.keyJump, o.keyShift}) k.setDown(false);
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
        if (mode.equals("good") || mode.equals("dance")) parry(p, y);
    }

    /** 技ごとの刃が届く tick の少し前に構える。しくじることもある */
    private static void parry(ServerPlayer p, Yasha y) {
        if (guarding > 0 && --guarding == 0) Guard.set(p, false);
        int t = (int) y.moveAge() + 2;
        boolean now = false;
        switch (y.move()) {
            case ShinoShibai.KIRU -> now = t == ShinoShibai.CLICK;
            case ShinoShibai.AMADOME -> now = t == ShinoShibai.CUT;
            case ShinoWaza.SODESURI -> now = t == 9;
            case ShinoWaza.SENARI -> now = t == 12;
            case ShinoWaza.TSUKAATE -> now = t == 7 || t == 18;
            case ShinoWaza.OTOSHI -> now = t == 17;
            case ShinoWaza.HASHIRI -> now = t == ShinoWaza.HASHIRU + (int) (p.distanceTo(y) / ShinoWaza.HAYASA);
            case ShinoWaza.TSUBAME -> {
                int first = (y.moveArg() >= 1 ? ShinoWaza.TSUBAME_CUT : 12) + ShinoWaza.TSUBAME_KURU, gap = y.moveArg() >= 1 ? ShinoWaza.TSUBAME_AIDA : 7;
                now = t >= first - 2 && (t - first + 2) % gap == 0;
            }
            case ShinoWaza.YAE -> now = t == ShinoWaza.YAE_HA;
            case ShinoWaza.GINCHIKU -> now = t == ShinoWaza.GIN_HA;
            case ShinoWaza.KUMOI -> {
                for (int k : ShinoWaza.KUMO_KOI) now |= t == k + 14;
            }
            default -> { }
        }
        if (!now || p.getRandom().nextFloat() < slip) return;
        Melee.cancel(p);
        Guard.set(p, false);
        Midare.of(p).calm();
        Guard.set(p, true);
        guarding = 5;
    }

    /** 見切り方: 立つ所へ歩き、高い筋はしゃがみ、低い筋は跳ぶ。用が無ければ false */
    private static boolean dodge(Minecraft mc, LocalPlayer p, Yasha y) {
        var server = mc.getSingleplayerServer();
        if (server == null || !(server.getLevel(mc.level.dimension()).getEntity(y.getId()) instanceof Yasha real) || !(real.shibai() instanceof ShinoShibai s)) return false;
        float t = y.moveAge();
        if (y.move() == ShinoWaza.OTO) {
            int line = s.suji(), in = ShinoWaza.OTO_OKURE - ((int) t - ShinoWaza.OTO_SUJI) % ShinoWaza.OTO_AIDA;
            mc.options.keyShift.setDown(line == 1 && in < 9);
            mc.options.keyJump.setDown(line == 0 && in > 3 && in < 7);
            face(p, y);
            return true;
        }
        Vec3 to = s.shelter(p.position());
        if (to == null && y.move() == ShinoWaza.YAE && t > ShinoWaza.YAE_CUT + 30 && !mode.equals("dance")) to = y.position();
        if (to == null && y.move() == ShinoShibai.SAKASA) to = p.position().add(new Vec3(y.getZ() - p.getZ(), 0, p.getX() - y.getX()).normalize().scale(3));
        if (to == null) return false;
        face(p, y);
        Vec3 d = to.subtract(p.position()).multiply(1, 0, 1);
        if (d.length() > 0.45) {
            // 相手を見たまま、足だけで寄る
            float turn = Mth.wrapDegrees((float) (Mth.atan2(-d.x, d.z) * Mth.RAD_TO_DEG) - p.getYRot());
            mc.options.keyUp.setDown(Math.abs(turn) < 67);
            mc.options.keyDown.setDown(Math.abs(turn) > 113);
            mc.options.keyRight.setDown(turn > 23 && turn < 157);
            mc.options.keyLeft.setDown(turn < -23 && turn > -157);
        }
        return true;
    }

    private static void face(LocalPlayer p, Yasha y) {
        Vec3 to = y.position().subtract(p.position());
        p.setYRot(Mth.approachDegrees(p.getYRot(), (float) (Mth.atan2(-to.x, to.z) * Mth.RAD_TO_DEG), 16));
    }

    private static void tick() {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer p = mc.player;
        if (p == null || mode.equals("off")) return;
        Yasha y = null;
        for (var e : mc.level.entitiesForRendering()) if (e instanceof Yasha q) y = q;
        loose();
        if (y == null || !p.isAlive() || y.scene() != Yasha.Scene.FIGHT) return;
        if (mode.equals("good") || mode.equals("dance")) {
            boolean busy = dodge(mc, p, y);
            if (!busy) face(p, y);
            // 弾きの手（ClashDebug）の歩きは残す
            if (!busy && mode.equals("good") && p.distanceTo(y) > 3) mc.options.keyUp.setDown(true);
            return;
        }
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
