package dev.kiso.ninkai.client.hud;

import static dev.kiso.ninkai.client.hud.Hud.art;
import static dev.kiso.ninkai.client.hud.Hud.dt;
import static dev.kiso.ninkai.client.hud.Hud.ink;

import dev.kiso.ninkai.client.camera.LockOn;
import dev.kiso.ninkai.client.gui.kit.InkFont;
import dev.kiso.ninkai.client.gui.kit.Kit;
import dev.kiso.ninkai.client.gui.kit.KitDraw;
import dev.kiso.ninkai.client.gui.kit.Motion;
import dev.kiso.ninkai.jutsu.School;
import javax.annotation.Nullable;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;

/** 狙っている相手の名札（名・肩書き・レベル・系統・体力の筆の帯）。目を離しても少しの間は残る。 */
final class NameplatePart {
    @Nullable private static LivingEntity target;
    private static String name = "", title = "";
    private static int level;
    @Nullable private static School school;
    private static float show, health, trail, hold, hurt, x, y;
    private static boolean placed;

    private NameplatePart() {}

    static void tick() {
        LivingEntity t = HudConfig.NAMEPLATE.get() && Hud.mode > 0F ? TargetWatch.main() : null;
        if (t != null && t != LockOn.target() && !interesting(t)) t = null;
        for (int i = 0; i < NinkaiHud.OWN.size() && t != null; i++) if (NinkaiHud.OWN.get(i).test(t)) t = null;
        if (t != null) {
            hold = 1.2F;
            if (t != target) {
                target = t;
                health = trail = ratio(t);
                placed = false;
                show = 0F;
                NinkaiHud.Nameplate p = null;
                for (int i = 0; i < NinkaiHud.NAMEPLATES.size() && p == null; i++) p = NinkaiHud.NAMEPLATES.get(i).of(t);
                name = (p == null ? t.getDisplayName() : p.name()).getString();
                level = p == null ? 0 : p.level();
                school = p == null ? null : p.school();
                title = p == null || p.title() == null ? "" : p.title().getString();
            }
        } else {
            hold -= 0.05F;
        }
        if (target != null && (target.isRemoved() || hold <= 0F && show <= 0F)) target = null;
    }

    /** 牛や村人にまで出すと煩いので、敵・プレイヤー・情報を持つ相手・手負いの相手だけ */
    private static boolean interesting(LivingEntity t) {
        if (t instanceof Enemy || t instanceof Player || t.getHealth() < t.getMaxHealth()) return true;
        for (int i = 0; i < NinkaiHud.NAMEPLATES.size(); i++) if (NinkaiHud.NAMEPLATES.get(i).of(t) != null) return true;
        return false;
    }

    /** この相手の名札が出ているか。乱れの目盛りが下に付く */
    static boolean shows(LivingEntity e) {
        return e == target && show > 0.3F && placed;
    }

    /** 左上の情報とボスの体力帯を避けた、いちばん上の高さ */
    static float top(float x, float half) {
        return x - half < Hud.infoRight ? Hud.headerBottom + 26F : Math.max(x - half < Hud.headerRight ? Hud.headerRowBottom + 22F : 26F, Hud.bossBottom + 22F);
    }

    static float x() {
        return x;
    }

    static float y() {
        return y;
    }

    private static float ratio(LivingEntity t) {
        return Motion.clamp(t.getHealth() / Math.max(1F, t.getMaxHealth()));
    }

    static void render(GuiGraphics g) {
        LivingEntity t = target;
        if (t == null) return;
        show = Motion.toward(show, hold > 0F && t.isAlive() ? 1F : 0F, dt * 7F);
        float r = ratio(t);
        if (r < health - 0.004F) hurt = 0.4F;
        health = Motion.approach(health, r, dt, 20F);
        hurt -= dt;
        if (hurt <= 0F || trail < health) trail = Motion.approach(trail, health, dt, 6F);
        HudWorld.project(t, t.getBbHeight() + 0.35);
        float a = show * Hud.mode;
        if (!HudWorld.front || a <= 0.01F) return;
        Hud.on(g).alpha(a * HudConfig.opacity());
        float tx = HudWorld.x, ty = HudWorld.y;
        // 頭上が画面の外なら、上端と左上の情報を避けて止める
        float half = 50F;
        tx = Math.max(half + 6F, Math.min(Hud.w - half - 6F, tx));
        float top = top(tx, half);
        ty = Math.max(top, Math.min(Hud.h / 2F - 26F, ty));
        if (!placed) {
            placed = true;
            x = tx;
            y = ty;
        }
        x = Motion.approach(x, tx, dt, 26F);
        y = Motion.approach(y, ty, dt, 26F);

        float ls = level > 0 ? 13F : 0F;
        float fs = ink.fit(InkFont.MIDASHI, name, 10F, 120F), nw = ink.width(InkFont.MIDASHI, name, fs);
        float iw = school != null ? 12F : 0F, w = Math.max(84F, nw + ls + iw + 6F);
        ink.draw(art.smudge, x - w / 2F - 14F, y - 22F, w + 28F, 30F, Kit.alpha(Kit.SUMI, 0.68F));
        Hud.outline();
        float lx = x - (nw + (ls > 0F ? ls + 3F : 0F) + iw) / 2F, ny = y - 8.5F;
        if (ls > 0F) {
            // 自分より5以上高ければ朱、低ければ墨の印
            int diff = level - Hud.data.level;
            KitDraw.roundSeal(ink, HudText.num(level), lx + ls / 2F, ny, ls, diff >= 5 ? Kit.SHU : diff <= -5 ? 0xFF55505C : 0xFF8C6A28, 1F);
            lx += ls + 3F;
        }
        ink.text(InkFont.MIDASHI, name, lx, ny, fs, Kit.WASHI);
        if (school != null) ink.center(Kit.school(school), lx + nw + 7F, ny, 9F, 9F, Kit.schoolText(school));
        if (!title.isEmpty()) ink.textCenter(InkFont.MIDASHI, title, x, ny - 9F, 6.5F, Kit.alpha(Kit.WASHI_DIM, 0.95F));
        KitDraw.bar(ink, x - w / 2F, y - 2.2F, w, 4.4F, health, trail, t instanceof Enemy || t == LockOn.target() ? Kit.mix(Kit.SHU, Kit.SHU_BRIGHT, 0.25F) : 0xFF8DBB6A, false);
        ink.flush();
    }
}
