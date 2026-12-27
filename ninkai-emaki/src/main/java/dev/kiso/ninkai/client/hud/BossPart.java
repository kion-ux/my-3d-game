package dev.kiso.ninkai.client.hud;

import static dev.kiso.ninkai.client.hud.Hud.art;
import static dev.kiso.ninkai.client.hud.Hud.ink;

import dev.kiso.ninkai.client.gui.kit.InkFont;
import dev.kiso.ninkai.client.gui.kit.Kit;
import dev.kiso.ninkai.client.gui.kit.KitDraw;
import dev.kiso.ninkai.client.gui.kit.Motion;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.LerpingBossEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.world.BossEvent;
import net.neoforged.neoforge.client.event.CustomizeGuiOverlayEvent;

/** この作品のボスの体力帯。名は筆文字、段（NOTCHED）は墨の切れ目で示す。バニラや他MODのボスはそのまま。 */
final class BossPart {
    private static final class Seen {
        String name;
        boolean own;
        float health = -1F, trail, age, hurt;
        Component source;
        int epoch;
    }

    private static final Map<UUID, Seen> SEEN = new HashMap<>();
    private static float bottomNow, dx, dy;
    private static boolean placed;

    private BossPart() {}

    /** ボス欄を描く直前。左上の列と重なるなら、欄ごと空いた所へずらす */
    static void before(GuiGraphics g) {
        float w = Hud.w = g.guiWidth(), x0 = w / 2F - 100F, tx = 0F, ty = 0F;
        if (Hud.headerRight > x0) {
            if (Hud.headerRight + 206F < w - 30F) {
                tx = Hud.headerRight + 6F - x0;
            } else {
                ty = Hud.headerRowBottom - 2F;
                if (Hud.infoRight > x0) tx = Math.min(Hud.infoRight + 4F, w - 206F) - x0;
            }
        }
        if (!placed || Hud.bossBottom <= 0F) {
            dx = tx;
            dy = ty;
            placed = true;
        }
        dx = Motion.approach(dx, tx, Hud.dt, 14F);
        dy = Motion.approach(dy, ty, Hud.dt, 14F);
        bottomNow = 0F;
        g.pose().pushPose();
        g.pose().translate(Math.round(dx), Math.round(dy), 0F);
    }

    static void after(GuiGraphics g) {
        g.pose().popPose();
        Hud.bossBottom = Math.max(bottomNow, NinkaiHud.reserved);
    }

    static void bar(CustomizeGuiOverlayEvent.BossEventProgress e) {
        LerpingBossEvent b = e.getBossEvent();
        Seen s = SEEN.computeIfAbsent(b.getId(), k -> new Seen());
        if (s.source != b.getName() || s.epoch != Kit.epoch()) {
            s.source = b.getName();
            s.epoch = Kit.epoch();
            s.name = b.getName().getString();
            s.own = own(b.getName());
        }
        bottomNow = e.getY() + dy + 6F;
        if (!s.own || !HudConfig.BOSS_BAR.get() || !Hud.ready()) return;
        e.setCanceled(true);
        e.setIncrement(27);
        float p = b.getProgress();
        if (s.health < 0F) s.health = s.trail = p;
        if (p < s.health - 0.002F) s.hurt = 0.5F;
        s.health = Motion.approach(s.health, p, Hud.dt, 16F);
        s.hurt -= Hud.dt;
        s.age += Hud.dt;
        if (s.hurt <= 0F || s.trail < s.health) s.trail = Motion.approach(s.trail, s.health, Hud.dt, 4F);
        Hud.on(e.getGuiGraphics());
        float w = 200F, x = e.getWindow().getGuiScaledWidth() / 2F - w / 2F, y = e.getY() + 7F, open = Motion.outCubic(s.age / 0.8F);
        float size = ink.fit(InkFont.FUDE, s.name, 14F, w - 30F), nw = ink.width(InkFont.FUDE, s.name, size), cx = x + w / 2F;
        ink.draw(art.smudge, cx - nw / 2F - 26F, y - 16F, nw + 52F, 24F, Kit.alpha(Kit.SUMI, 0.62F));
        ink.outline(Kit.alpha(0xFF0C0A10, 0.9F), 0.7F);
        ink.brush(open, 0F).textCenter(InkFont.FUDE, s.name, cx, y - 5.5F, size, Kit.WASHI);
        ink.brush(1F, 0F);
        float shake = Motion.shake(0.5F - s.hurt, 0.25F) * 1.2F;
        KitDraw.bar(ink, x + shake, y + 4F, w * open, 7.5F, s.health, s.trail, tone(b.getColor()), false);
        // 両端に朱の留め
        ink.center(art.knob, x - 1F, y + 7.6F, 9F, 9F, Kit.KIN);
        ink.center(art.knob, x + w * open + 1F, y + 7.6F, 9F, 9F, Kit.KIN);
        int parts = switch (b.getOverlay()) {
            case PROGRESS -> 0;
            case NOTCHED_6 -> 6;
            case NOTCHED_10 -> 10;
            case NOTCHED_12 -> 12;
            case NOTCHED_20 -> 20;
        };
        for (int i = 1; i < parts; i++) ink.rotated(art.tick, x + w * open * i / parts, y + 7.8F, 8F, 1.6F, 78F, Kit.alpha(0xFF0C0A10, 0.9F));
        ink.flush();
        bottomNow = e.getY() + dy + 17F;
    }

    private static int tone(BossEvent.BossBarColor c) {
        return switch (c) {
            case PINK -> 0xFFD87A98;
            case BLUE -> 0xFF4E8FD0;
            case RED -> 0xFFCB4030;
            case GREEN -> 0xFF6DA65A;
            case YELLOW -> Kit.KIN;
            case PURPLE -> 0xFF8A5BC0;
            case WHITE -> 0xFFDCE8F2;
        };
    }

    private static boolean own(Component name) {
        if (name.getContents() instanceof TranslatableContents t && t.getKey().startsWith("entity.ninkai.")) return true;
        for (int i = 0; i < NinkaiHud.BOSSES.size(); i++) if (NinkaiHud.BOSSES.get(i).test(name)) return true;
        return false;
    }

    static void clear() {
        SEEN.clear();
        placed = false;
    }
}
