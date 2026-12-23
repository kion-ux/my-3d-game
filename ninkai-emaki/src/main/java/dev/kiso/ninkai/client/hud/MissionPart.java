package dev.kiso.ninkai.client.hud;

import static dev.kiso.ninkai.client.hud.Hud.art;
import static dev.kiso.ninkai.client.hud.Hud.dt;
import static dev.kiso.ninkai.client.hud.Hud.ink;

import dev.kiso.ninkai.client.gui.kit.InkFont;
import dev.kiso.ninkai.client.gui.kit.Kit;
import dev.kiso.ninkai.client.gui.kit.Motion;
import java.util.List;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.scores.DisplaySlot;

/** 右上の任務の控え。3件まで。得点板が出ている時は1件に縮める。 */
final class MissionPart {
    private static List<NinkaiHud.Mission> list = List.of();
    private static final String[] title = new String[3], goal = new String[3], count = new String[3], range = new String[3];
    private static final float[] value = new float[3], flash = new float[3];
    private static final int[] progress = new int[3], dist = {-1, -1, -1};
    private static float show;

    private MissionPart() {}

    static void tick() {
        List<NinkaiHud.Mission> now = HudConfig.MISSIONS.get() ? NinkaiHud.missions.missions() : List.of();
        int n = Math.min(3, now.size());
        for (int i = 0; i < n; i++) {
            NinkaiHud.Mission m = now.get(i);
            if (now != list) {
                title[i] = m.title().getString();
                goal[i] = m.objective().getString();
                count[i] = m.goal() > 1 ? m.progress() + "/" + m.goal() : "";
                if (progress[i] != m.progress()) flash[i] = 1F;
                progress[i] = m.progress();
            }
            BlockPos t = m.target();
            int d = t == null ? -1 : (int) Math.sqrt(Hud.player.distanceToSqr(t.getX() + 0.5, Hud.player.getY(), t.getZ() + 0.5));
            if (d != dist[i] || range[i] == null) {
                dist[i] = d;
                range[i] = d < 0 ? "" : d + "m";
            }
        }
        list = now;
    }

    static void render(GuiGraphics g) {
        int n = Math.min(3, list.size());
        show = Motion.toward(show, n > 0 && !Hud.debugOpen() && SignPart.manual() <= 0F ? 1F : 0F, dt * 5F);
        if (show <= 0F || n == 0) return;
        if (Hud.MC.level.getScoreboard().getDisplayObjective(DisplaySlot.SIDEBAR) != null) n = 1;
        Hud.on(g).alpha(show * HudConfig.opacity());
        float w = Math.min(132F, Hud.w * 0.3F), x = Hud.w - w - 8F + (1F - Motion.outCubic(show)) * 20F, y = Math.max(8F, Hud.effectBottom + 5F);
        float h = 0F;
        for (int i = 0; i < n; i++) h += 27F;
        ink.slice(art.panelSoft, x - 14F, y - 9F, w + 36F, h + 16F, Kit.alpha(Kit.SUMI, 0.55F));
        Hud.outline();
        for (int i = 0; i < n; i++) {
            NinkaiHud.Mission m = list.get(i);
            flash[i] = Math.max(0F, flash[i] - dt);
            boolean done = m.goal() > 0 && m.progress() >= m.goal();
            float cy = y + 5F;
            ink.center(art.seal, x + 5F, cy + 6F, 13F, 13F, done ? 0xFF3E7D5A : Kit.SHU);
            if (done) ink.center(art.check, x + 5F, cy + 6F, 9F, 9F, Kit.WASHI);
            else ink.textCenter(InkFont.FUDE, "任", x + 5F, cy + 6F, 8.6F, Kit.WASHI);
            float tx = x + 15F, room = w - 15F;
            float dw = range[i].isEmpty() ? 0F : ink.width(InkFont.MIDASHI, range[i], 7F) + 11F;
            ink.text(InkFont.MIDASHI, title[i], tx, cy, ink.fit(InkFont.MIDASHI, title[i], 9F, room - dw), Kit.WASHI);
            if (dw > 0F && m.target() != null) {
                ink.textRight(InkFont.MIDASHI, range[i], x + w, cy, 7F, Kit.alpha(Kit.KIN_BRIGHT, 0.95F));
                float yaw = (float) Math.toDegrees(Math.atan2(m.target().getZ() + 0.5 - Hud.player.getZ(), m.target().getX() + 0.5 - Hud.player.getX()));
                float deg = Mth.wrapDegrees(yaw - Hud.player.getViewYRot(Hud.partial) - 180F);
                ink.rotated(art.chevron, x + w - dw + 5F, cy, 7F, 7F, deg, Kit.KIN_BRIGHT);
            }
            float cw = count[i].isEmpty() ? 0F : ink.width(InkFont.MIDASHI, count[i], 8F) + 4F;
            float gy = cy + 11F;
            ink.text(InkFont.MIDASHI, goal[i], tx, gy, ink.fit(InkFont.MIDASHI, goal[i], 7.6F, room - cw), Kit.alpha(Kit.WASHI, 0.85F));
            if (cw > 0F) ink.textRight(InkFont.MIDASHI, count[i], x + w, gy, 8F, Kit.mix(Kit.WASHI, Kit.KIN_BRIGHT, Math.max(flash[i], done ? 1F : 0F)));
            if (m.goal() > 1) {
                value[i] = Motion.approach(value[i], Motion.clamp(m.progress() / (float) m.goal()), dt, 8F);
                ink.draw(art.line, tx, cy + 16.6F, room, 1.8F, Kit.alpha(Kit.WASHI, 0.22F));
                ink.reveal(0F, value[i], 10).draw(art.line, tx, cy + 16.4F, room, 2.2F, done ? 0xFF7DBB8A : Kit.KIN);
            }
            y += 27F;
        }
        ink.flush();
    }
}
