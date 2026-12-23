package dev.kiso.ninkai.client.hud;

import static dev.kiso.ninkai.client.hud.Hud.art;
import static dev.kiso.ninkai.client.hud.Hud.dt;
import static dev.kiso.ninkai.client.hud.Hud.ink;

import dev.kiso.ninkai.client.core.CastFeedback;
import dev.kiso.ninkai.client.gui.kit.InkFont;
import dev.kiso.ninkai.client.gui.kit.Kit;
import dev.kiso.ninkai.client.gui.kit.KitDraw;
import dev.kiso.ninkai.client.gui.kit.Motion;
import dev.kiso.ninkai.client.gui.kit.UiSounds;
import dev.kiso.ninkai.jutsu.CastFail;
import dev.kiso.ninkai.jutsu.Jutsu;
import javax.annotation.Nullable;
import net.minecraft.client.gui.GuiGraphics;

/** 照準の下の案内: 追撃「左クリック — 砂葬」と、失敗の理由。 */
final class PromptPart {
    private static float follow, readyAge = 9F, usedAge = 9F;
    private static boolean wasReady;
    @Nullable private static Jutsu jutsu;
    private static String name = "";
    private static float left;

    private static long failAt;
    private static String failText = "";
    private static CastFail.Reason reason = CastFail.Reason.BUSY;
    private static float failAge = 99F;

    private PromptPart() {}

    static void render(GuiGraphics g) {
        CastFeedback.FollowPrompt p = CastFeedback.followPrompt();
        boolean has = p != null && Hud.status.ninjaMode;
        if (has) {
            jutsu = p.jutsu();
            name = HudText.of(p.langKey());
            left = p.ready() ? p.fraction(Hud.partial) : 1F;
            if (p.ready() && !wasReady) readyAge = 0F;
            wasReady = p.ready();
            usedAge = 9F;
        } else {
            if (wasReady && left > 0.08F) usedAge = 0F;
            wasReady = false;
        }
        readyAge += dt;
        usedAge += dt;
        follow = Motion.toward(follow, has ? 1F : 0F, dt * (has ? 8F : 5F));
        CastFeedback.Failure f = CastFeedback.failure();
        if (f != null && f.at() != failAt) {
            failAt = f.at();
            failText = f.text().getString();
            reason = f.reason();
            failAge = f.age() < 1500 ? 0F : 99F;
            if (failAge == 0F) {
                UiSounds.DENY.play();
                HeaderPart.poke();
                if (reason == CastFail.Reason.NO_CHAKRA || reason == CastFail.Reason.DRAINED) GaugePart.refuse();
            }
        }
        if (f == null) failAge = Math.max(failAge, 1.5F);
        failAge += dt;
        boolean failing = failAge < 1.8F && Hud.mode > 0F;
        if (follow <= 0F && !failing) return;
        Hud.on(g);
        float k = HudConfig.CENTER_SCALE.get().floatValue();
        if (follow > 0F && jutsu != null) follow(k);
        if (failing) fail(k);
        ink.flush();
    }

    private static void follow(float k) {
        float a = Motion.outCubic(follow);
        ink.alpha(HudConfig.opacity() * a * (wasReady || !(jutsu != null && follow >= 1F) ? 1F : 0.55F));
        int main = Kit.rgb(jutsu.school().main), bright = Kit.rgb(jutsu.school().bright);
        float size = ink.fit(InkFont.FUDE, name, 17F * k, Hud.w * 0.5F);
        float icon = 18F * k, nw = ink.width(InkFont.FUDE, name, size), w = icon + 7F * k + nw;
        float cy = Hud.h / 2F + Hud.below + 11F * k, x = Hud.w / 2F - w / 2F;
        float used = Motion.outCubic(usedAge / 0.25F);
        ink.reveal(0F, a, 20).draw(art.fat, x - 20F * k, cy - 14F * k, w + 40F * k, 28F * k, Kit.alpha(Kit.mix(Kit.SUMI, Kit.rgb(jutsu.school().dark), 0.55F), 0.90F));
        float ix = x + icon / 2F;
        // 受付の残りは、輪が減ることで示す
        ink.center(art.ringTrack, ix, cy, icon * 1.28F, icon * 1.28F, Kit.alpha(0xFF0C0A10, 0.75F));
        ink.reveal(0F, left, 2).center(art.ringBrush, ix, cy, icon * 1.28F, icon * 1.28F, left < 0.3F ? Kit.SHU_BRIGHT : bright);
        if (readyAge < 0.5F) {
            float q = Motion.outCubic(readyAge / 0.5F);
            ink.center(art.halo, ix, cy, icon * (1.3F + 1.2F * q), icon * (1.3F + 1.2F * q), Kit.alpha(bright, 1F - q));
        }
        if (usedAge < 0.25F) ink.center(art.glow, Hud.w / 2F, cy, w * 1.4F, 40F * k, Kit.alpha(main, 1F - used));
        float mh = 11.5F * k * (1F + 0.12F * Motion.pulse(Hud.now, 0.55F) * (wasReady ? 1F : 0F));
        int m = dev.kiso.ninkai.client.gui.kit.KeyLabels.mouse(HudKeys.ATTACK);
        if (m >= 0) KitDraw.mouse(ink, m, ix - mh * 0.47F, cy, mh, true, 1F);
        else KitDraw.binding(ink, HudKeys.ATTACK, "", ix - 5F * k, cy, 10F * k, true, 1F);
        ink.outline(Kit.alpha(0xFF0C0A10, 0.85F), 0.7F);
        ink.text(InkFont.FUDE, name, x + icon + 7F * k, cy, size, Kit.WASHI);
        Hud.below += 27F * k * a;
        ink.flush();
        ink.plain();
    }

    private static void fail(float k) {
        float in = Motion.outCubic(failAge / 0.12F), out = 1F - Motion.span(failAge, 1.4F, 1.8F);
        ink.alpha(HudConfig.opacity() * Math.min(in, out));
        float s = ink.fit(InkFont.MIDASHI, failText, 10F * k, Hud.w * 0.7F);
        float tw = ink.width(InkFont.MIDASHI, failText, s), w = tw + 14F * k;
        float cy = Hud.h / 2F + Hud.below + 7F * k, x = Hud.w / 2F - w / 2F + Motion.shake(failAge, 0.3F) * 3F;
        ink.draw(art.smudge, x - 16F, cy - 11F * k, w + 32F, 22F * k, Kit.alpha(Kit.SUMI, 0.78F));
        boolean water = reason == CastFail.Reason.NO_CHAKRA || reason == CastFail.Reason.DRAINED;
        if (water) ink.center(art.chakra, x + 4F * k, cy, 10F * k, 10F * k, Kit.SHU_BRIGHT);
        else if (reason == CastFail.Reason.COOLDOWN) ink.reveal(0F, 0.7F, 2).center(art.ringBrush, x + 4F * k, cy, 10F * k, 10F * k, Kit.SHU_BRIGHT);
        else ink.center(art.cross, x + 4F * k, cy, 8.5F * k, 8.5F * k, Kit.SHU_BRIGHT);
        Hud.outline();
        ink.text(InkFont.MIDASHI, failText, x + 13F * k, cy, s, Kit.mix(Kit.WASHI, Kit.SHU_BRIGHT, 0.25F));
        Hud.below += 17F * k * out;
    }
}
