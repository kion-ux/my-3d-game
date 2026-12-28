package dev.kiso.ninkai.client.hud;

import static dev.kiso.ninkai.client.hud.Hud.art;
import static dev.kiso.ninkai.client.hud.Hud.dt;
import static dev.kiso.ninkai.client.hud.Hud.ink;

import dev.kiso.ninkai.client.combat.CombatControl;
import dev.kiso.ninkai.client.gui.kit.InkFont;
import dev.kiso.ninkai.client.gui.kit.Kit;
import dev.kiso.ninkai.client.gui.kit.KitDraw;
import dev.kiso.ninkai.client.gui.kit.Motion;
import dev.kiso.ninkai.client.input.InputController;
import dev.kiso.ninkai.combat.melee.Kamae;
import dev.kiso.ninkai.combat.melee.MeleeStyle;
import dev.kiso.ninkai.combat.melee.MeleeStyles;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.AttackIndicatorStatus;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.world.entity.HumanoidArm;

/** 刀の構えの印。ふだんは手持ちの欄の脇に一字だけ。替えた時と選んでいる間は、照準の下に並びが開く */
final class KamaePart {
    private static final String[] JI = {"中", "上", "脇", "居"};
    private static float show, row, slide;
    private static Kamae last = Kamae.CHUUDAN;
    private static float changed = 9F;

    private KamaePart() {}

    static void render(GuiGraphics g) {
        boolean blade = Hud.player != null && Hud.mode > 0.01F && CombatControl.blade(Hud.player);
        show = Motion.toward(show, blade ? 1F : 0F, dt * 6F);
        if (show <= 0.01F || Hud.player == null) {
            changed = 9F;
            row = 0F;
            return;
        }
        MeleeStyle style = MeleeStyles.of(Hud.player);
        Kamae now = CombatControl.shown(Hud.player);
        if (!now.fits(style)) now = Kamae.CHUUDAN;
        if (now != last) {
            last = now;
            changed = 0F;
        }
        changed += dt;
        boolean choosing = blade && InputController.choosingKamae();
        row = Motion.toward(row, choosing || changed < 0.9F ? 1F : 0F, dt * (choosing || changed < 0.9F ? 10F : 4F));
        float base = show * Hud.mode * HudConfig.opacity();
        // 手持ちの欄の脇の一字
        boolean right = Hud.player.getMainArm() == HumanoidArm.RIGHT;
        float away = 91F + 13F + (Hud.MC.options.attackIndicator().get() == AttackIndicatorStatus.HOTBAR ? 22F : 0F);
        float x = Hud.w / 2F + (right ? away : -away), y = Hud.h - 11F, pop = HudConfig.calm() ? 0F : 1F - Motion.outCubic(changed / 0.25F);
        Hud.on(g).alpha(base);
        mark(now, x, y, 17F * (1F + 0.35F * pop), 1F, true);
        if (row > 0.01F) {
            List<Kamae> all = new ArrayList<>();
            for (Kamae k : Kamae.values()) if (k.fits(style)) all.add(k);
            float gap = 21F, left = Hud.w / 2F - gap * (all.size() - 1) / 2F, ry = Hud.h / 2F + 44F;
            float want = all.indexOf(now);
            slide = row < 0.15F ? want : Motion.approach(slide, want, dt, 18F);
            ink.alpha(base * Motion.smooth(row));
            for (int i = 0; i < all.size(); i++) {
                float near = Motion.clamp(1F - Math.abs(slide - i));
                mark(all.get(i), left + gap * i, ry + (1F - row) * 4F, 13F + 6F * near, 0.45F + 0.55F * near, near > 0.5F);
            }
            String name = I18n.get("kamae.ninkai." + now.id);
            Hud.outline();
            ink.textCenter(InkFont.MIDASHI, name, Hud.w / 2F, ry + 16F, 9.5F, Kit.WASHI);
        }
        ink.flush();
    }

    private static void mark(Kamae k, float x, float y, float size, float a, boolean on) {
        ink.center(art.blot, x, y, size * 1.35F, size * 1.35F, Kit.alpha(0xFF0C0A10, 0.55F * a));
        KitDraw.roundSeal(ink, JI[k.ordinal()], x, y, size, on ? Kit.SHU : 0xFF3A3540, a);
    }

    static void clear() {
        show = row = 0F;
        last = Kamae.CHUUDAN;
        changed = 9F;
    }
}
