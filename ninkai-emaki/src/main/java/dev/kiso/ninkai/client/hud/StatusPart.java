package dev.kiso.ninkai.client.hud;

import static dev.kiso.ninkai.client.hud.Hud.art;
import static dev.kiso.ninkai.client.hud.Hud.dt;
import static dev.kiso.ninkai.client.hud.Hud.ink;
import static dev.kiso.ninkai.client.hud.Hud.now;

import dev.kiso.ninkai.Ninkai;
import dev.kiso.ninkai.client.gui.kit.InkFont;
import dev.kiso.ninkai.client.gui.kit.Kit;
import dev.kiso.ninkai.client.gui.kit.KitDraw;
import dev.kiso.ninkai.client.gui.kit.Motion;
import dev.kiso.ninkai.jutsu.Jutsu;
import dev.kiso.ninkai.jutsu.JutsuMath;
import dev.kiso.ninkai.jutsu.JutsuModes;
import dev.kiso.ninkai.jutsu.NkJutsu;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;

/** 持続中の術（あと何秒もつか）と、この作品の状態異常。 */
final class StatusPart {
    private static final int MAX = 12;
    private static final Jutsu[] toggles = new Jutsu[MAX];
    private static final float[] toggleIn = new float[MAX];
    private static int toggleCount;
    private static float drain;
    private static int seconds = -1;
    private static String remain = "";

    private static final Map<MobEffect, Mark> MARKS = new HashMap<>();
    private static final Mark[] active = new Mark[MAX];
    private static final int[] left = new int[MAX], total = new int[MAX], amp = new int[MAX];
    private static final float[] in = new float[MAX];
    private static int count, epoch = -1;

    private static final class Mark {
        MobEffect effect;
        String kanji, name;
        int color, seenTotal;
    }

    private StatusPart() {}

    static void tick() {
        if (epoch != Kit.epoch()) {
            epoch = Kit.epoch();
            MARKS.clear();
            java.util.Arrays.fill(active, null);
        }
        int n = 0;
        drain = 0F;
        for (ResourceLocation id : Hud.status.toggles) {
            Jutsu j = NkJutsu.REGISTRY.get(id);
            if (j == null || n >= MAX) continue;
            if (toggles[n] != j) toggleIn[n] = 0F;
            toggles[n++] = j;
            drain += JutsuMath.upkeepPerTick(Hud.player, j) * 20F;
        }
        toggleCount = n;
        if (Hud.status.mode != null) {
            Jutsu m = JutsuModes.jutsuOf(Hud.status.mode);
            if (m != null) drain += JutsuMath.upkeepPerTick(Hud.player, m) * 20F;
        }
        int s = drain <= 0.01F ? -1 : (int) (Hud.data.chakra / drain);
        if (s != seconds) {
            seconds = s;
            remain = s < 0 ? "" : s >= 60 ? s / 60 + ":" + (s % 60 < 10 ? "0" : "") + s % 60 : Integer.toString(s);
        }

        n = 0;
        for (MobEffectInstance e : Hud.player.getActiveEffects()) {
            Mark m = mark(e);
            if (m == null || n >= MAX) continue;
            if (active[n] != m) in[n] = 0F;
            active[n] = m;
            left[n] = e.isInfiniteDuration() ? -1 : e.getDuration();
            if (left[n] > m.seenTotal) m.seenTotal = left[n];
            total[n] = Math.max(1, m.seenTotal);
            amp[n++] = e.getAmplifier();
        }
        for (int i = n; i < MAX; i++) {
            if (active[i] != null && i >= n) active[i].seenTotal = 0;
            active[i] = null;
        }
        count = n;
    }

    private static Mark mark(MobEffectInstance e) {
        MobEffect f = e.getEffect().value();
        Mark m = MARKS.get(f);
        if (m == null) {
            m = new Mark();
            m.effect = f;
            ResourceLocation id = BuiltInRegistries.MOB_EFFECT.getKey(f);
            if (id != null && id.getNamespace().equals(Ninkai.MOD_ID)) {
                m.name = f.getDisplayName().getString();
                String k = HudText.orNull("hud.ninkai.effect." + id.getPath());
                m.kanji = k != null ? k : m.name.substring(0, 1);
                m.color = Kit.rgb(f.getColor());
            }
            MARKS.put(f, m);
        }
        return m.kanji == null ? null : m;
    }

    /** 左上の情報の下: オンになっている術と、維持できる残り時間 */
    static void toggles(GuiGraphics g) {
        if (toggleCount == 0 || !HudConfig.STATUS.get() || Hud.debugOpen()) return;
        float y = (Hud.headerBottom > 0F ? Hud.headerBottom : HudConfig.HEADER_Y.get()) + 11F, x = HudConfig.HEADER_X.get() + 1F;
        Hud.on(g).alpha(HudConfig.opacity());
        float w = toggleCount * 19F + 40F;
        ink.draw(art.smudge, x - 12F, y - 13F, w + 34F, 26F, Kit.alpha(Kit.SUMI, 0.60F));
        for (int i = 0; i < toggleCount; i++) {
            toggleIn[i] += dt;
            Jutsu j = toggles[i];
            float s = HudConfig.calm() ? 1F : Motion.outBack(toggleIn[i] / 0.25F), cx = x + 8F + i * 19F;
            ink.center(art.halo, cx, y, 25F * s, 25F * s, Kit.alpha(Kit.rgb(j.school().main), 0.35F + 0.25F * Motion.pulse(now + i * 0.3F, 2F)));
            KitDraw.jutsuIcon(ink, HudText.view(j).icon, j.school(), cx, y, 15.5F * s, 1F);
        }
        if (seconds >= 0) {
            boolean low = seconds < 6;
            float tx = x + toggleCount * 19F + 3F;
            int c = low ? Kit.mix(Kit.SHU_BRIGHT, Kit.WASHI, Motion.pulse(now, 0.6F) * 0.5F) : Kit.WASHI;
            Hud.outline();
            ink.center(art.chakra, tx + 3F, y, 8F, 8F, low ? Kit.SHU_BRIGHT : Kit.CHAKRA);
            tx += 9F;
            tx += ink.text(InkFont.MIDASHI, remain, tx, y, 9.5F, c) + 1F;
            ink.text(InkFont.MIDASHI, HudText.of("hud.ninkai.seconds"), tx, y + 0.6F, 7F, Kit.alpha(Kit.WASHI, seconds >= 60 ? 0F : 0.8F));
        }
        ink.flush();
        Hud.headerBottom = y + 11F;
    }

    /** ゲージの上: 状態異常。印章の字で一目に分かり、輪が残り時間 */
    static void effects(GuiGraphics g) {
        if (count == 0 || !HudConfig.STATUS.get() || !Hud.MC.gameMode.canHurtPlayer() && Hud.mode <= 0F) return;
        Hud.on(g).alpha(HudConfig.opacity());
        float pitch = 23F, y = Hud.h - Math.max(Hud.MC.gui.leftHeight, Hud.MC.gui.rightHeight) - 24F, x = Hud.w / 2F - pitch * (count - 1) / 2F;
        for (int i = 0; i < count; i++) {
            Mark m = active[i];
            in[i] += dt;
            float s = HudConfig.calm() ? 1F : Motion.stamp(in[i] / 0.2F), cx = x + i * pitch, r = left[i] < 0 ? 1F : Motion.clamp((left[i] - Hud.partial) / total[i]);
            boolean ending = left[i] >= 0 && left[i] < 40;
            float a = ending && !HudConfig.calm() ? 0.6F + 0.4F * Motion.pulse(now, 0.4F) : 1F;
            int c = Kit.mix(m.color, 0xFFFFFFFF, 0.12F);
            ink.center(art.disc, cx, y, 19F, 19F, Kit.alpha(0xFF0C0A10, 0.62F));
            ink.center(art.sealRound, cx, y, 15F * s, 15F * s, Kit.alpha(Kit.mix(m.color, 0xFF1A1218, 0.42F), a));
            ink.center(art.ringTrack, cx, y, 19.5F, 19.5F, Kit.alpha(0xFF0C0A10, 0.6F));
            ink.reveal(0F, r, 2).center(art.ringBrush, cx, y, 19.5F, 19.5F, Kit.alpha(c, a));
            ink.textCenter(InkFont.FUDE, m.kanji, cx, y, 10F * s, Kit.alpha(Kit.WASHI, a));
            ink.outline(Kit.alpha(0xFF0C0A10, 0.9F), 0.55F);
            ink.textCenter(InkFont.MIDASHI, m.name, cx, y + 13F, ink.fit(InkFont.MIDASHI, m.name, 6.2F, pitch - 1F), Kit.alpha(Kit.WASHI, 0.92F));
            if (amp[i] > 0) ink.text(InkFont.MIDASHI, HudText.num(amp[i] + 1), cx + 5.5F, y + 5.5F, 7F, Kit.KIN_BRIGHT);
            ink.outline(0, 0F);
        }
        Hud.MC.gui.leftHeight = Hud.MC.gui.rightHeight = Math.max(Hud.MC.gui.leftHeight, Hud.MC.gui.rightHeight) + 34;
        ink.flush();
    }
}
