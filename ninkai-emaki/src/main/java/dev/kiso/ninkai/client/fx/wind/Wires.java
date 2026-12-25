package dev.kiso.ninkai.client.fx.wind;

import dev.kiso.ninkai.client.input.move.WireEngine;
import dev.kiso.ninkai.client.model.NkClock;
import dev.kiso.ninkai.mobility.wire.WireKind;
import dev.kiso.ninkai.mobility.wire.WireNet;
import dev.kiso.ninkai.mobility.wire.WireRules;
import dev.kiso.ninkai.ninja.MoveState;
import dev.kiso.ninkai.ninja.NinjaStatus;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import javax.annotation.Nullable;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

/**
 * 1人ぶんの鉤糸の見た目の状態。自分のは先読み（{@link WireEngine}）が、他人のはサーバーからの知らせが書き込み、
 * 糸の絵・体の姿勢・カメラがここを読む。
 */
public final class Wires {
    private static final Map<Integer, Wires> ALL = new HashMap<>();
    private static final Vec3 UP = new Vec3(0, 1, 0);
    @Nullable private static ClientLevel level;

    public final Entity owner;
    final Strand[] hand = new Strand[2];
    final List<Strand> loose = new ArrayList<>();
    // ---- 体
    private Vec3 up = UP, upO = UP;
    private float phase = 0.3F, phaseO = 0.3F, blend, blendO;
    private boolean zip, bow;
    private Vec3 heading = Vec3.ZERO, before = Vec3.ZERO;
    private boolean aloft;

    private Wires(Entity e) {
        owner = e;
    }

    // ------------------------------------------------------------ 読む側

    @Nullable
    public static Wires peek(Entity e) {
        return ALL.get(e.getId());
    }

    static Iterable<Wires> all() {
        return ALL.values();
    }

    /** いま h の手から出ている糸。縮んでいる途中の物も含む */
    @Nullable
    public Strand strand(int h) {
        if (hand[h] != null) return hand[h];
        for (int i = loose.size() - 1; i >= 0; i--) if (loose.get(i).hand == h) return loose.get(i);
        return null;
    }

    public boolean held() {
        return hand[0] != null && hand[0].bitten || hand[1] != null && hand[1].bitten;
    }

    /** 体を支えている糸の先（2本なら真ん中）。無ければ null */
    @Nullable
    public Vec3 anchor(float partial) {
        Vec3 sum = Vec3.ZERO;
        int n = 0;
        for (Strand s : hand) {
            if (s == null || !s.bitten || s.kind == WireKind.ENTITY && !zip) continue;
            sum = sum.add(s.at(partial));
            n++;
        }
        return n == 0 ? null : sum.scale(1.0 / n);
    }

    public Vec3 up(float partial) {
        return upO.lerp(up, partial).normalize();
    }

    public float blend(float partial) {
        float t = Mth.lerp(partial, blendO, blend);
        return t * t * (3 - 2 * t);
    }

    /** 振り子のどこにいるか 0=入り 0.5=底 1=抜け */
    public float phase() {
        return phase;
    }

    /** 巻き取って一直線に飛んでいる */
    public boolean zip() {
        return zip;
    }

    /** 両の糸で溜めている */
    public boolean bow() {
        return bow;
    }

    /** 体を支えている手が左か */
    public boolean left() {
        Strand r = hand[0], l = hand[1];
        return l != null && (r == null || l.born > r.born);
    }

    // ------------------------------------------------------------ 書く側

    private static Wires of(Entity e) {
        return ALL.computeIfAbsent(e.getId(), k -> new Wires(e));
    }

    public static void shoot(Entity e, int h, WireKind kind, Vec3 at, int entity, int flight) {
        Wires w = of(e);
        w.end(h);
        w.hand[h] = new Strand(h, kind, at, entity, flight, NkClock.now(), e.getRandom().nextFloat() * 50F);
        w.hand[h].span = WireRules.grip(e).distanceTo(at);
        WireFx.shot(e, w.hand[h]);
    }

    /** 角に掛かってつかまる所が移った */
    public static void bend(Entity e, int h, Vec3 at) {
        Wires w = peek(e);
        if (w == null || w.hand[h] == null) return;
        w.hand[h].at = w.hand[h].atO = at;
        w.hand[h].shiver = 0.6F;
        WireFx.scrape(e, at);
    }

    public static void release(Entity e, int h, boolean snapped) {
        Wires w = peek(e);
        if (w == null || w.hand[h] == null) return;
        if (snapped) WireFx.snapped(e, w.hand[h]);
        w.end(h);
    }

    /** 先読みが毎tick書く: 糸の長さ・張り・飛び方 */
    public static void feel(Entity e, int h, double span, float taut) {
        Wires w = peek(e);
        if (w == null || w.hand[h] == null) return;
        w.hand[h].span = span;
        w.tension(w.hand[h], taut);
    }

    public static void mode(Entity e, boolean zip, boolean bow) {
        Wires w = peek(e);
        if (w == null) return;
        w.zip = zip;
        w.bow = bow;
    }

    private void tension(Strand s, float taut) {
        if (taut > s.taut + 0.35F) s.shiver = 1F;
        s.taut += (taut - s.taut) * 0.5F;
    }

    private void end(int h) {
        Strand s = hand[h];
        if (s == null) return;
        s.gone = NkClock.now();
        hand[h] = null;
        loose.add(s);
        if (loose.size() > 4) loose.remove(0);
    }

    /** サーバーからの知らせ */
    public static void receive(WireNet.Line m) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || m.hand() < 0 || m.hand() > 1) return;
        Entity e = mc.level.getEntity(m.player());
        if (e == null) return;
        if (e == mc.player) {
            if (m.op() == WireNet.SNAP) WireEngine.refused(m.hand());
            return;
        }
        switch (m.op()) {
            case WireNet.SHOT -> shoot(e, m.hand(), m.kind(), m.at(), m.entity(), WireRules.flight(WireRules.grip(e).distanceTo(m.at())));
            case WireNet.HELD -> {
                Wires w = of(e);
                if (w.hand[m.hand()] != null) bend(e, m.hand(), m.at());
                else {
                    Strand s = w.hand[m.hand()] = new Strand(m.hand(), m.kind(), m.at(), m.entity(), 0, NkClock.now() - 10, e.getRandom().nextFloat() * 50F);
                    s.bitten = true;
                    s.span = WireRules.grip(e).distanceTo(m.at());
                }
            }
            case WireNet.GONE -> {
                release(e, m.hand(), false);
                if (m.style() >= 0) WireFx.leave(e, new Vec3(e.getX() - e.xo, e.getY() - e.yo, e.getZ() - e.zo));
            }
            case WireNet.SNAP -> release(e, m.hand(), true);
            default -> { }
        }
    }

    // ------------------------------------------------------------ 毎tick

    static void tick(Minecraft mc) {
        if (mc.level != level) {
            level = mc.level;
            ALL.clear();
        }
        if (mc.level == null || mc.isPaused() || !mc.level.tickRateManager().runsNormally()) return;
        double now = NkClock.now();
        for (Iterator<Wires> it = ALL.values().iterator(); it.hasNext();) {
            Wires w = it.next();
            if (w.owner.isRemoved()) {
                it.remove();
                continue;
            }
            w.step(mc, now);
            if (w.hand[0] == null && w.hand[1] == null && w.loose.isEmpty() && w.blend <= 0F && w.blendO <= 0F) it.remove();
        }
    }

    private void step(Minecraft mc, double now) {
        loose.removeIf(s -> s.gone(now) >= 1F);
        boolean mine = owner == mc.player;
        MoveState m = NinjaStatus.of(owner).move;
        Vec3 grip = WireRules.grip(owner), v = new Vec3(owner.getX() - owner.xo, owner.getY() - owner.yo, owner.getZ() - owner.zo);
        for (Strand s : hand) {
            if (s == null) continue;
            s.atO = s.at;
            s.tautO = s.taut;
            s.shiver *= 0.80F;
            if (s.kind == WireKind.ENTITY) {
                Entity t = mc.level.getEntity(s.entity);
                if (t != null) s.at = WireRules.chest(t);
            }
            if (!s.bitten && now - s.born >= s.flight - 0.01) {
                s.bitten = true;
                s.bite = now;
                s.taut = s.tautO = Math.max(s.taut, 0.65F); // 食い込んだ瞬間から張る。一度垂れてから張るようには見せない
                s.shiver = 1F;
                WireFx.bite(owner, s);
            }
            if (!mine) {
                double d = grip.distanceTo(s.at);
                boolean pull = s.bitten && !owner.onGround();
                s.span = pull ? d : Math.max(s.span, d);
                tension(s, pull ? 1F : 0F);
            }
        }
        for (Strand s : loose) {
            s.atO = s.at;
            s.tautO = s.taut;
            s.taut *= 0.5F;
        }
        // ---- 体: 上が糸の先へ向くように吊られ、離した後は進む向きへ前のめりになる
        upO = up;
        phaseO = phase;
        blendO = blend;
        Vec3 a = anchor(1F);
        boolean swing = m == MoveState.SWING && a != null, air = m == MoveState.WIRE_AIR;
        double sp = v.length();
        if (aloft && owner.onGround() && !owner.isInWater() && before.length() > 0.45) WireFx.touchdown(owner, before);
        aloft = (swing || air) && !owner.onGround();
        before = v;
        Vec3 flat = new Vec3(v.x, 0, v.z);
        if (flat.lengthSqr() > 0.01) heading = flat.normalize();
        Vec3 want = UP;
        if (swing) {
            Vec3 rope = a.subtract(grip).normalize();
            want = zip ? rope.scale(0.72).add(v.normalize().scale(0.25)).add(0, 0.12, 0) : rope.scale(0.9).add(0, 0.12, 0);
            // 入りでは前へ伏せ、抜けでは仰け反る。振り子の向きだけより一段深く
            double ahead = a.subtract(grip).dot(heading) / Math.max(1, a.distanceTo(grip));
            want = want.add(heading.scale(ahead * 0.42 + Mth.clamp(sp - 0.4, 0, 1.4) * 0.16));
            if (sp > 0.12) phase += (Mth.clamp((float) (0.5 - ahead * 0.78), 0F, 1F) - phase) * 0.45F;
        } else if (air) {
            double fall = Mth.clamp(-v.y, 0, 1.2);
            want = UP.add(heading.scale(Mth.clamp(sp, 0, 1.6) * 0.42 + fall * 0.75));
            phase += (0.12F - phase) * 0.2F;
        }
        up = up.lerp(want.normalize(), swing ? 0.34 : 0.24).normalize();
        blend = Mth.approach(blend, swing || air ? 1F : 0F, swing ? 0.34F : 0.2F);
        if (!swing) zip = bow = false;
    }
}
