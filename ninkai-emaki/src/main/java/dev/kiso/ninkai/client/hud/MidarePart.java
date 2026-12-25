package dev.kiso.ninkai.client.hud;

import static dev.kiso.ninkai.client.hud.Hud.art;
import static dev.kiso.ninkai.client.hud.Hud.dt;
import static dev.kiso.ninkai.client.hud.Hud.ink;
import static dev.kiso.ninkai.client.hud.Hud.now;

import dev.kiso.ninkai.client.gui.kit.InkFont;
import dev.kiso.ninkai.client.gui.kit.Kit;
import dev.kiso.ninkai.client.gui.kit.KitDraw;
import dev.kiso.ninkai.client.gui.kit.Motion;
import dev.kiso.ninkai.combat.Boss;
import dev.kiso.ninkai.combat.clash.Beat;
import dev.kiso.ninkai.combat.clash.Midare;
import java.util.Iterator;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;

/**
 * 構えの乱れの目盛り。中央から左右へ伸びる細い筆の線で、銀 → 金 → 朱と変わり、満ちる直前に震える。
 * 自分のは下中央、相手のは頭の上、ボスのは体力帯の下。乱れていなければ何も出さない。
 */
final class MidarePart {
    private static final int SILVER = 0xFFD5DBE2, GOLD = 0xFFE3B24C, SHU = 0xFFE24A30, EDGE = 0xFF0C0A10;
    private static final double RANGE = 22;

    private static final class Line {
        float value, was, show, bump = 9F, broken = 9F, warn;
        int kind;
        boolean open, seen;
    }

    private static final Line OWN = new Line();
    private static final Map<LivingEntity, Line> FOES = new WeakHashMap<>();
    private static String finisher = "";
    private static int epoch = -1;

    private MidarePart() {}

    /** 自分の目盛り。バニラの段の上に載せるので、段の層の後に描く */
    static void own(GuiGraphics g) {
        update(OWN, Hud.player, 1F);
        float a = OWN.show * Hud.mode;
        if (a <= 0.01F) return;
        Hud.on(g).alpha(a * HudConfig.opacity());
        var gui = Hud.MC.gui;
        float y = Hud.h - Math.max(gui.leftHeight, gui.rightHeight) - 3.5F - HudConfig.GAUGE_Y.get();
        int up = Math.round(8F * OWN.show);
        gui.leftHeight += up;
        gui.rightHeight += up;
        line(OWN, Hud.w / 2F + HudConfig.GAUGE_X.get(), y, 74F, 3.8F);
        ink.flush();
    }

    /** 相手の目盛り。名札のすぐ下に付く */
    static void foes(GuiGraphics g) {
        if (Hud.mode <= 0.01F || Hud.MC.level == null) {
            FOES.clear();
            return;
        }
        for (Entity e : Hud.MC.level.entitiesForRendering()) {
            if (!(e instanceof LivingEntity l) || l == Hud.player || !l.isAlive() || HudWorld.distance(l) > RANGE) continue;
            Midare m = Midare.get(l);
            if (m != null && (Midare.ratio(l) > 0.01F || Midare.broken(l) || Midare.warning(l) != Beat.Kind.NORMAL)) FOES.computeIfAbsent(l, k -> new Line());
        }
        if (FOES.isEmpty()) return;
        if (epoch != Kit.epoch()) {
            epoch = Kit.epoch();
            finisher = I18n.get("gui.ninkai.hud.kimete");
        }
        Hud.on(g);
        for (Iterator<Map.Entry<LivingEntity, Line>> it = FOES.entrySet().iterator(); it.hasNext();) {
            Map.Entry<LivingEntity, Line> en = it.next();
            LivingEntity e = en.getKey();
            Line l = en.getValue();
            boolean here = !e.isRemoved() && e.isAlive() && HudWorld.distance(e) < RANGE;
            update(l, e, here ? 1F : 0F);
            if (l.show <= 0F && l.seen && l.value <= 0F || e.isRemoved()) {
                it.remove();
                continue;
            }
            l.seen = true;
            foe(e, l);
        }
        ink.flush();
    }

    private static void foe(LivingEntity e, Line l) {
        boolean boss = Boss.is(e);
        HudWorld.project(e, e.getBbHeight() + 0.35);
        if (!HudWorld.front && !boss) return;
        float x = HudWorld.x, y = HudWorld.y, half = 33F, k = 1F;
        if (boss) {
            x = Hud.w / 2F;
            y = Math.max(10F, Hud.bossBottom + 5F);
            half = 88F;
        } else if (NameplatePart.shows(e)) {
            x = NameplatePart.x();
            y = NameplatePart.y() + 6.2F;
            half = 42F;
        } else {
            // 名札の無い遠い相手には、細く短く
            k = Motion.clamp(HudWorld.unit / 34F);
            half *= 0.55F + 0.45F * k;
            y = Math.max(NameplatePart.top(x, half) - 14F, y);
        }
        ink.alpha(l.show * Hud.mode * HudConfig.opacity() * (0.45F + 0.55F * k));
        if (l.value > 0.004F || l.broken < 2F || l.open) line(l, x, y, half, 3.2F);
        // 受けられない技: 朱の印に、よけ方の一字
        if (l.warn > 0.01F && l.kind > 0) {
            ink.alpha(Hud.mode * HudConfig.opacity() * l.warn);
            float pop = HudConfig.calm() ? 1F : Motion.stamp(Motion.clamp(l.warn * 1.2F));
            float sx = boss ? x + half + 16F : x, sy = boss ? y : y - (NameplatePart.shows(e) ? 28F : 14F);
            KitDraw.roundSeal(ink, l.kind == Beat.Kind.THRUST.ordinal() ? "突" : l.kind == Beat.Kind.SWEEP.ordinal() ? "払" : "掴", sx, sy, 17F * pop, Kit.SHU, 1F);
        }
        // 決め手を入れられる
        if (l.open && Hud.player.distanceToSqr(e) < 7 * 7) {
            ink.alpha(l.show * Hud.mode * HudConfig.opacity());
            float w = ink.width(InkFont.MIDASHI, finisher, 9F), lx = x - (w + 13F) / 2F, ly = y + 10F;
            Hud.outline();
            KitDraw.mouse(ink, 0, lx, ly, 11F, Motion.pulse(now, 0.4F) > 0.5F, 1F);
            ink.text(InkFont.MIDASHI, finisher, lx + 13F, ly, 9F, Kit.WASHI);
        }
    }

    private static void update(Line l, LivingEntity e, float on) {
        float v = Midare.ratio(e);
        boolean open = Midare.broken(e);
        if (open && !l.open) l.broken = 0F;
        l.open = open;
        if (v > l.was + 0.015F) l.bump = 0F;
        l.was = v;
        l.bump += dt;
        l.broken += dt;
        l.value = Motion.approach(l.value, v, dt, v > l.value ? 26F : 12F);
        if (v <= 0F && l.value < 0.004F) l.value = 0F;
        l.show = Motion.toward(l.show, on > 0F && (l.value > 0.004F || open || l.broken < 0.5F) ? 1F : 0F, dt * (on > 0F && l.value > 0F ? 9F : 3F));
        Beat.Kind k = Midare.warning(e);
        if (k != Beat.Kind.NORMAL) l.kind = k.ordinal();
        l.warn = Motion.toward(l.warn, k != Beat.Kind.NORMAL ? 1F : 0F, dt * 9F);
    }

    private static int tone(float v) {
        return v < 0.5F ? Kit.mix(SILVER, GOLD, Motion.smooth(v / 0.5F)) : Kit.mix(GOLD, SHU, Motion.smooth(Motion.span(v, 0.55F, 0.88F)));
    }

    private static void line(Line l, float cx, float y, float half, float h) {
        boolean calm = HudConfig.calm();
        float v = l.open ? 1F : l.value;
        // 満ちる直前は、弦を張ったように震える
        if (!calm && v > 0.8F && !l.open) {
            float k = Motion.span(v, 0.8F, 1F);
            cx += (float) Math.sin(now * 71F) * 0.9F * k;
            y += (float) Math.sin(now * 53F + 1F) * 0.6F * k;
        }
        float pop = calm ? 0F : 1F - Motion.outCubic(l.bump / 0.22F), t = h * (1F + 0.75F * pop);
        int col = tone(v);
        if (pop > 0F) col = Kit.mix(col, 0xFFFFFFFF, 0.55F * pop);
        // 地: 消え入る墨の細線。先に、満ちる所の小さな留め
        side(cx, y, half, h * 0.5F, 1F, Kit.alpha(EDGE, 0.62F));
        for (int s = -1; s <= 1; s += 2) ink.rotated(art.tick, cx + s * (half + 1.5F), y, h * 1.9F, 1.3F, 90F, Kit.alpha(v > 0.8F || l.open ? SHU : Kit.WASHI_DIM, 0.75F));
        if (l.open) {
            // 崩れた: 線が真ん中から裂けて開き、朱に明滅する
            float gap = 5F + 3F * Motion.outExpo(l.broken / 0.3F), beat = calm ? 0.8F : 0.6F + 0.4F * Motion.pulse(now, 0.5F);
            float flash = 1F - Motion.outCubic(l.broken / 0.35F);
            for (int s = -1; s <= 1; s += 2) stroke(cx + s * gap, y + s * 0.8F, half - gap, h * (1F + 1.4F * flash), 1F, Kit.alpha(Kit.mix(SHU, 0xFFFFFFFF, flash), beat), s);
            ink.center(art.blot, cx, y, 9F + 10F * flash, 6F + 7F * flash, Kit.alpha(SHU, 0.5F + 0.5F * flash));
        } else if (v > 0.004F) {
            side(cx, y, half, t + 1.1F, v, Kit.alpha(EDGE, 0.85F));
            side(cx, y, half, t, v, col);
            ink.center(art.bead, cx, y, h * (1.45F + pop), h * (1.45F + pop), col);
        }
    }

    /** 中央から左右へ。筆の先は細い */
    private static void side(float cx, float y, float half, float h, float v, int argb) {
        stroke(cx, y, half, h, v, argb, 1);
        stroke(cx, y, half, h, v, argb, -1);
    }

    private static void stroke(float x, float y, float w, float h, float v, int argb, int dir) {
        ink.reveal(0F, Motion.clamp(v), v >= 0.999F ? 0 : 12);
        if (dir > 0) ink.draw(art.bar, x, y - h / 2F, w, h, argb);
        else ink.flipped(art.bar, x - w, y - h / 2F, w, h, argb);
    }

    static void clear() {
        FOES.clear();
    }
}
