package dev.kiso.ninkai.client.hud;

import static dev.kiso.ninkai.client.hud.Hud.art;
import static dev.kiso.ninkai.client.hud.Hud.data;
import static dev.kiso.ninkai.client.hud.Hud.dt;
import static dev.kiso.ninkai.client.hud.Hud.ink;
import static dev.kiso.ninkai.client.hud.Hud.now;

import dev.kiso.ninkai.client.gui.kit.InkFont;
import dev.kiso.ninkai.client.gui.kit.Kit;
import dev.kiso.ninkai.client.gui.kit.KitDraw;
import dev.kiso.ninkai.client.gui.kit.Motion;
import dev.kiso.ninkai.ninja.MoveState;
import dev.kiso.ninkai.ninja.NinjaLogic;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.GuiGraphics;

/**
 * チャクラとスタミナ。バニラが体力・防具・満腹度・空気・乗り物を描き終えた後の空いた段（leftHeight / rightHeight）に載るので、何も隠さない。
 * 中央の朱印が忍レベル、その外の輪が次のレベルまでの経験値。
 */
final class GaugePart {
    private static float chakra = -1F, stamina = -1F, chakraTrail, staminaTrail, chakraHold, staminaHold;
    private static float refuse = 9F, exp, levelAge = 9F, monAge = 9F;
    private static int level = -1, mon = -1;
    private static float monShown;

    private GaugePart() {}

    static void refuse() {
        refuse = 0F;
    }

    static void render(GuiGraphics g) {
        float a = Hud.mode;
        if (a <= 0.01F) {
            chakra = stamina = -1F;
            return;
        }
        Gui gui = Hud.MC.gui;
        boolean survival = Hud.MC.gameMode.canHurtPlayer();
        boolean jump = Hud.player.jumpableVehicle() != null;
        float left, right;
        if (survival) {
            left = right = Hud.h - Math.max(gui.leftHeight, gui.rightHeight);
            gui.leftHeight = gui.rightHeight = Math.max(gui.leftHeight, gui.rightHeight) + 11;
        } else {
            left = right = Hud.h - (jump ? 41F : 33F);
            gui.leftHeight = gui.rightHeight = jump ? 66 : 58; // クリエイティブの持ち物名は14低く出るので、その分も空ける
        }
        Hud.on(g).alpha(HudConfig.opacity() * a);
        float cx = Hud.w / 2F + HudConfig.GAUGE_X.get(), dy = -HudConfig.GAUGE_Y.get() + (1F - Motion.outCubic(a)) * 6F;

        float maxC = Math.max(1F, data.maxChakra()), maxS = Math.max(1F, data.maxStamina());
        float c = Motion.clamp(data.chakra / maxC), s = Motion.clamp(data.stamina / maxS);
        if (chakra < 0F) {
            chakra = chakraTrail = c;
            stamina = staminaTrail = s;
        }
        if (c < chakra - 0.012F) chakraHold = 0.45F;
        if (s < stamina - 0.012F) staminaHold = 0.35F;
        chakra = Motion.approach(chakra, c, dt, 18F);
        stamina = Motion.approach(stamina, s, dt, 18F);
        chakraHold -= dt;
        staminaHold -= dt;
        if (chakraHold <= 0F || chakraTrail < chakra) chakraTrail = Motion.approach(chakraTrail, chakra, dt, 7F);
        if (staminaHold <= 0F || staminaTrail < stamina) staminaTrail = Motion.approach(staminaTrail, stamina, dt, 7F);
        refuse += dt;

        float w = 80F, h = 5.6F;
        float shake = Motion.shake(refuse, 0.35F) * 2F;
        float lx = cx - 91F + shake, ly = left + dy + 1.9F;
        boolean low = c < 0.2F, knead = Hud.status.move == MoveState.CHAKRA_CHARGE;
        int blue = low ? Kit.mix(Kit.CHAKRA, Kit.SHU_BRIGHT, HudConfig.calm() ? 0.6F : 0.45F + 0.4F * Motion.pulse(now, 0.9F)) : Kit.CHAKRA;
        if (knead) blue = Kit.mix(blue, 0xFFD8F4FF, 0.25F + 0.35F * Motion.pulse(now, 0.7F));
        KitDraw.bar(ink, lx, ly, w, h, chakra, chakraTrail, blue, false);
        // 選んだ術で減る量を、帯の先に薄く示す
        float cost = HeaderPart.cost() / maxC;
        if (Hud.status.mode == null && cost > 0.005F && c >= cost && !Hud.player.isCreative()) {
            ink.reveal(Math.max(0.001F, chakra - cost), chakra, 10).draw(art.bar, lx, ly, w, h, Kit.alpha(0xFFE6FAFF, 0.42F));
        }
        ink.center(art.chakra, lx - 1F, ly + h / 2F, 11.5F, 11.5F, Kit.alpha(0xFF0C0A10, 0.75F));
        ink.center(art.chakra, lx - 1F, ly + h / 2F, 10F, 10F, blue);

        float rx = cx + 11F, ry = right + dy + 1.9F;
        int green = s < 0.2F ? Kit.mix(Kit.STAMINA, Kit.SHU_BRIGHT, 0.5F) : Kit.STAMINA;
        KitDraw.bar(ink, rx, ry, w, h, stamina, staminaTrail, green, true);
        ink.center(art.stamina, rx + w + 1.5F, ry + h / 2F - 0.6F, 11.5F, 11.5F, Kit.alpha(0xFF0C0A10, 0.75F));
        ink.center(art.stamina, rx + w + 1.5F, ry + h / 2F - 0.6F, 10F, 10F, Kit.mix(green, Kit.WASHI, 0.4F));
        ink.outline(Kit.alpha(0xFF0C0A10, 0.95F), 0.55F);
        ink.textRight(InkFont.MIDASHI, HudText.num((int) data.chakra), lx + w - 2F, ly + h / 2F - 0.2F, 7F, Kit.WASHI);
        ink.text(InkFont.MIDASHI, HudText.num((int) data.stamina), rx + 2F, ry + h / 2F - 0.2F, 7F, Kit.WASHI);

        // 忍レベル
        if (level != data.level) {
            if (level > 0) levelAge = 0F;
            level = data.level;
        }
        levelAge += dt;
        float my = Math.min(left, right) + dy + 4.6F;
        float need = Math.max(1, NinjaLogic.expToNext(data.level));
        exp = Motion.approach(exp, Motion.clamp(data.exp / need), dt, 6F);
        float pop = levelAge < 0.5F && !HudConfig.calm() ? Motion.stamp(levelAge / 0.3F) : 1F;
        ink.center(art.ringTrack, cx, my, 19F, 19F, Kit.alpha(0xFF0C0A10, 0.7F));
        ink.reveal(0F, exp, 2).center(art.ringBrush, cx, my, 19F, 19F, Kit.KIN);
        KitDraw.roundSeal(ink, HudText.num(data.level), cx, my, 14.5F * pop, Kit.SHU, 1F);

        // 所持金。増減した時だけ濃く、ふだんは控えめに
        if (mon != data.mon) {
            if (mon >= 0) monAge = 0F;
            else monShown = data.mon;
            mon = data.mon;
        }
        monAge += dt;
        monShown = Motion.approach(monShown, mon, dt, 8F);
        if (Math.abs(monShown - mon) < 0.6F) monShown = mon;
        if (mon > 0 || monAge < 3F) {
            float ma = 0.62F + 0.38F * (1F - Motion.span(monAge, 2F, 3F));
            float mx = rx + w + 11F;
            ink.center(art.mon, mx + 3.5F, ry + h / 2F, 8F, 8F, Kit.alpha(0xFFFFFFFF, ma));
            ink.text(InkFont.MIDASHI, HudText.num(Math.round(monShown)), mx + 9.5F, ry + h / 2F, 7.5F, Kit.alpha(Kit.KIN_BRIGHT, ma));
        }
        ink.flush();
        KeshinPart.render(g, lx, ly + h / 2F);
    }
}
