package dev.kiso.ninkai.client.jutsu.taijutsu;

import static dev.kiso.ninkai.client.jutsu.taijutsu.Sumi.*;

import dev.kiso.ninkai.client.fx.Curve;
import dev.kiso.ninkai.client.fx.FxAnchor;
import dev.kiso.ninkai.client.fx.FxContext;
import dev.kiso.ninkai.client.fx.FxDebris;
import dev.kiso.ninkai.client.fx.FxDraw;
import dev.kiso.ninkai.client.fx.FxGround;
import dev.kiso.ninkai.client.fx.FxNode;
import dev.kiso.ninkai.client.fx.FxRamp;
import dev.kiso.ninkai.client.fx.FxRegistry;
import dev.kiso.ninkai.client.fx.FxScreen;
import dev.kiso.ninkai.client.fx.FxStyle;
import dev.kiso.ninkai.client.jutsu.CoreCurve;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

/**
 * 体術・連牙の見た目。
 * 題: 墨で描いた山犬の顎。一打で牙が1本ずつ生え、最後の掌底で上下の顎が噛み合う。
 * 流れ: 踏み込みの筆線(0〜2) → 四打、弧と牙(2〜10) → 掌底で顎が閉じる(14) → 墨と牙が砕けて散る(〜30) → 土煙。
 * 見せ場: 掌底の瞬間、相手を上下から挟む朱の歯茎と白い牙。一人称では画面の上下の縁から牙が降りる。
 */
final class RengaFx {
    /** 術者ごとの、宙に残っている牙 */
    private static final Map<Entity, List<FxNode>> FANGS = new WeakHashMap<>();
    /** 牙の生える場所 {右, 上}。打った順に 左上・右上・左下・右下 */
    private static final float[][] SOCKET = {{-0.78F, 1}, {0.78F, 1}, {-0.78F, -1}, {0.78F, -1}};

    private RengaFx() {}

    static void register() {
        FxRegistry.register("taijutsu/renga/rush", RengaFx::rush);
        FxRegistry.register("taijutsu/renga/swing", RengaFx::swing);
        FxRegistry.register("taijutsu/renga/blow", RengaFx::blow);
        FxRegistry.register("taijutsu/renga/bite", RengaFx::bite);
        FxRegistry.register("taijutsu/renga/wall", RengaFx::wall);
        FxRegistry.register("taijutsu/renga/break", c -> {
            List<FxNode> old = c.entity() == null ? null : FANGS.remove(c.entity());
            if (old != null) old.forEach(FxNode::kill);
        });
    }

    /** 踏み込み。体の後ろに墨の線が流れる */
    private static void rush(FxContext c) {
        Entity e = c.entity();
        if (e == null) return;
        FANGS.remove(e);
        Vec3 back = c.dir.scale(-1), side = new Vec3(-c.dir.z, 0, c.dir.x), from = e.position();
        boolean own = FxAnchor.firstPerson(e);
        kickDust(c, from, back, 1.1F, 7);
        int n = own ? 0 : 6;
        float[] h = new float[n], s = new float[n], l = new float[n];
        for (int i = 0; i < n; i++) {
            h[i] = 0.25F + 1.45F * i / n + c.rand(-0.08F, 0.08F);
            s[i] = c.rand(-0.35F, 0.35F);
            l[i] = c.rand(0.7F, 1.5F);
        }
        FxStyle line = FxStyle.sprite("ink_trail").ramp(INK).glow(0).bloom(0).soft(0).lit(0.2F);
        c.draw(8, (d, t, age) -> {
            Vec3 now = e.getPosition(d.partial());
            for (int i = 0; i < n; i++) {
                float k = CoreCurve.out(age / 2.5F);
                Vec3 a = now.add(side.scale(s[i])).add(0, h[i], 0).add(back.scale(0.25 + 0.5 * t));
                d.beam(line.erode(CoreCurve.in((t - 0.25F) / 0.75F)).alpha(0.9F), a, a.add(back.scale(l[i] * k)), 0.035F + 0.03F * (i % 3));
            }
        });
    }

    /** 手足の弧。params=[何打目] */
    private static void swing(FxContext c) {
        Entity e = c.entity();
        if (e == null) return;
        int n = (int) c.param(0, 0);
        boolean own = FxAnchor.firstPerson(e), kick = n == 3;
        float yaw = (float) (Mth.atan2(c.dir.x, c.dir.z) * Mth.RAD_TO_DEG);
        FxStyle ink = brush(SHUZUMI);
        float[][] shape = {{12, -125, 12, 1.30F, 0.30F, 1.28F}, {-14, 125, -12, 1.35F, 0.32F, 1.30F}, {-62, -120, 40, 1.25F, 0.40F, 1.20F}, {-14, 150, -85, 2.05F, 0.62F, 1.25F}, {0, 0, 0, 0, 0, 1.2F}};
        float[] q = shape[n];
        if (n == 4) {
            // 掌底: 弧ではなく、掌の後ろへ流れる束
            FxStyle line = FxStyle.sprite("ink_trail").ramp(INK).glow(0).bloom(0).soft(0).lit(0.2F), red = line.copy().ramp(SHU).heat(3);
            Vec3 side = new Vec3(-c.dir.z, 0, c.dir.x);
            float turn = c.rand(0, 6);
            if (!own) c.draw(9, (d, t, age) -> {
                if (age < 1) return;
                Vec3 palm = e.getPosition(d.partial()).add(0, 1.25, 0).add(c.dir.scale(1.0));
                for (int i = 0; i < 7; i++) {
                    float a = turn + i * 0.9F, r = 0.16F + 0.09F * (i % 3);
                    Vec3 p = palm.add(side.scale(Mth.cos(a) * r)).add(0, Mth.sin(a) * r, 0);
                    d.beam((i % 3 == 0 ? red : line).erode(CoreCurve.in((age - 3) / 6)), p, p.subtract(c.dir.scale((0.9 + 0.35 * (i % 3)) * CoreCurve.out((age - 1) / 2))), 0.045F);
                }
            });
            return;
        }
        int[] clock = {0};
        c.every(14, i -> { if (!held(e)) clock[0]++; });
        c.draw(14, (d, t, age) -> {
            float a = Math.min(clock[0] + (held(e) ? 0 : d.partial()), age), head = CoreCurve.out((a - 0.4F) / 1.8F), gone = CoreCurve.smooth((a - 2.6F) / (kick ? 5.5F : 4F));
            if (head <= 0 || gone >= 1) return;
            Vec3 o = e.getPosition(d.partial()).add(0, own ? 1.12 : q[5], 0).add(c.dir.scale(own ? 0.25 : 0.1));
            d.at(o).rotY(yaw).rotZ(q[0]);
            crescent(d, ink, q[3], q[4] * (own ? 0.55F : 1), q[1], q[2], head, gone);
        });
        kickDust(c, e.position(), c.dir.scale(kick ? 0.2 : -1), kick ? 1.1F : 0.6F, kick ? 7 : 3);
    }

    private record Jaw(Vec3 right, Vec3 fwd, float s) {}

    /** 一打。飛沫と空気の輪、そして宙に牙が1本。params=[何打目, 当たったか] */
    private static void blow(FxContext c) {
        int n = (int) c.param(0, 0);
        boolean landed = c.param(1, 1) > 0.5F, kick = n == 3;
        Entity e = c.entity(), foe = c.targetEntity();
        Vec3 at = c.pos.subtract(c.dir.scale(foe == null ? 0 : foe.getBbWidth() * 0.5F));
        if (landed) flash(c, at, c.dir, kick ? 0.95F : 0.55F, kick);
        ring(c, 0, at, c.dir, 0.12F, kick ? 1.15F : 0.62F, 0.35F, kick ? 8 : 6, landed ? 0.95F : 0.5F);
        if (kick && landed) FxScreen.shake(0.22F, 5, c.pos, 12);
        if (e == null || !landed) return;

        Jaw j = new Jaw(new Vec3(-c.dir.z, 0, c.dir.x), c.dir, c.scale);
        Vec3 off = c.pos.subtract(foe == null ? Vec3.ZERO : foe.position());
        FxStyle ivory = paint(KIBA), gum = paint(HAGUKI);
        float seed = c.rand(0, 6);
        List<FxNode> mine = FANGS.computeIfAbsent(e, k -> new ArrayList<>());
        mine.add(c.draw(26, (d, t, age) -> {
            Vec3 o = (foe == null ? Vec3.ZERO : foe.getPosition(d.partial())).add(off);
            float k = CoreCurve.back(age / 2.4F), gone = CoreCurve.smooth((age - 18) / 8);
            float tremble = 0.02F * Mth.sin(age * 2.4F + seed);
            tooth(d, ivory.erode(gone), gum.erode(gone), o, j, SOCKET[n][0], (int) SOCKET[n][1], (SOCKET[n][1] > 0 ? 1.55F : 1.25F) + tremble, 1.5F * k, 0.24F, 0.12F * (n % 2));
        }));
    }

    /** 相手を挟んで生えた牙1本。lat=左右 up=上下 open=歯茎の高さ len=長さ */
    private static void tooth(FxDraw d, FxStyle ivory, FxStyle gum, Vec3 o, Jaw j, float lat, int up, float open, float len, float width, float ahead) {
        float s = j.s;
        Vec3 root = o.add(j.right.scale(lat * s)).add(j.fwd.scale((ahead - 0.18) * s)).add(0, up * open * s, 0);
        Vec3 tip = root.add(0, -up * len * s, 0).add(j.fwd.scale(-0.22 * len * s)).add(j.right.scale(-lat * 0.25 * len * s));
        Vec3 bow = j.fwd.scale(0.20 * len * s).add(j.right.scale(lat * 0.18 * len * s));
        fang(d, ivory, gum, root, tip, bow, width * s);
    }

    /** 顎のU字の上の点。t=-1..1（左の奥歯→前歯→右の奥歯） angle=蝶番の開き */
    private static Vec3 arch(Jaw j, Vec3 hinge, float t, int up, float angle, float lift) {
        float a = t * 1.45F, x = Mth.sin(a) * 0.80F, z = 0.15F + 1.55F * (float) Math.pow(Math.max(0, Mth.cos(a)), 0.7), sn = Mth.sin(angle), cs = Mth.cos(angle);
        return hinge.add(j.right.scale(x * j.s)).add(j.fwd.scale((z * cs - lift * sn) * j.s)).add(0, up * (z * sn + lift * cs) * j.s, 0);
    }

    /** 掌底。顎が噛み合い、砕けて散る */
    private static void bite(FxContext c) {
        Entity e = c.entity();
        boolean landed = c.param(1, 1) > 0.5F;
        if (e != null) {
            List<FxNode> old = FANGS.remove(e);
            if (old != null) old.forEach(FxNode::kill);
        }
        Vec3 at = c.pos;
        Jaw j = new Jaw(new Vec3(-c.dir.z, 0, c.dir.x), c.dir, c.scale * 1.35F);
        FxStyle ivory = paint(KIBA), gum = paint(HAGUKI), eye = paint(KIBA).heat(1.8F), brow = brush(INK);
        // 歯列: 前寄りの犬歯が大きく、奥へ行くほど小さい
        float[] seat = {-0.92F, -0.72F, -0.52F, -0.30F, -0.10F, 0.10F, 0.30F, 0.52F, 0.72F, 0.92F}, len = {0.26F, 0.36F, 0.46F, 1.0F, 0.34F, 0.34F, 1.0F, 0.46F, 0.36F, 0.26F};
        int hold = landed ? 11 : 6;
        c.draw(hold, (d, t, age) -> {
            // 1tickで噛み合い、わずかに跳ね返る。止まっている間は震える
            float shut = age < 1.3F ? CoreCurve.in(age / 1.3F) : 1 - 0.16F * Mth.sin(Math.min(1, (age - 1.3F) / 2.4F) * 3.14F);
            float gone = CoreCurve.in((age - hold + 3.4F) / 3.4F), angle = Mth.lerp(shut, 0.95F, 0.20F) + (age > 1.3F ? 0.012F * Mth.sin(age * 9) : 0) + gone * 0.25F;
            Vec3 hinge = at.subtract(c.dir.scale(1.05 * j.s));
            ivory.erode(gone);
            gum.erode(gone);
            for (int up = -1; up <= 1; up += 2) {
                int w = up;
                for (int i = 0; i < seat.length; i++) {
                    Vec3 root = arch(j, hinge, seat[i], w, angle, 0.40F), tip = arch(j, hinge, seat[i] * 0.94F, w, angle, 0.40F - len[i]);
                    fang(d, ivory, null, root, tip, c.dir.scale(0.12 * len[i] * j.s), (len[i] > 0.9F ? 0.165F : 0.05F + 0.15F * len[i]) * j.s);
                }
                stroke(d, gum, 18, true, u -> arch(j, hinge, u * 2 - 1, w, angle, 0.46F + 0.03F * Mth.sin(u * 40)), u -> (0.10F + 0.09F * Mth.sin(3.14F * u)) * j.s, null);
                // 鼻面の輪郭: 歯茎の外に、墨の太い一筆
                stroke(d, brow.erode(gone), 16, false, u -> arch(j, hinge, u * 1.8F - 0.9F, w, angle, 0.74F - 0.12F * w), u -> (0.05F + 0.13F * Mth.sin(3.14F * u)) * j.s, u -> 0.25F + 0.5F * Math.abs(u * 2 - 1));
            }
            // 山犬の目。上顎の上に吊り上がった二筆
            for (int k = -1; k <= 1; k += 2) {
                int w = k;
                Line lid = u -> hinge.add(j.right.scale(w * (0.20 + 0.40 * u) * j.s)).add(c.dir.scale((0.80 - 0.45 * u) * j.s)).add(0, (Math.sin(angle) * (0.80 - 0.3 * u) + 0.70 + 0.24 * u) * j.s, 0);
                stroke(d, brow, 8, false, u -> lid.at(u * 1.2F - 0.1F).add(0, 0.075 * j.s, 0), u -> 0.12F * j.s * Mth.sin(3.14F * Math.min(1, u * 0.8F + 0.2F)), u -> 0.3F * u);
                stroke(d, eye.erode(gone), 8, true, lid, u -> 0.055F * j.s * (float) Math.pow(Mth.sin(3.14F * Math.min(1, u * 0.86F + 0.1F)), 0.8), null);
            }
        });
        if (landed) flash(c, at.subtract(c.dir.scale(0.3)), c.dir, 1.35F, true);
        ring(c, 0, at, c.dir, 0.2F, 1.7F, 0.9F, 9, 0.95F);
        ring(c, 2, at.add(c.dir.scale(0.5)), c.dir, 0.15F, 1.05F, 2.1F, 9, 0.8F);
        // 砕けた牙の欠片と墨
        c.after(hold - 2, () -> {
            for (int up = -1; up <= 1; up += 2) {
                Vec3 row = at.add(0, up * 0.55 * j.s, 0);
                c.emit("rock_chip_1").ramp(WASHI).matte().lit(0.5F).at(row).box(0.5F * j.s, 0.2F, 0.5F * j.s).dir(c.dir.add(0, 0.5, 0), 65).speed(0.05F, 0.26F).gravity(0.04F).drag(0.97F).bounce(0.35F)
                    .life(14, 30).size(0.04F, 0.11F).playSpeed().randomStart().burst(9);
                c.emit("ink_drip").ramp(INK).matte().lit(0.3F).at(row).box(0.7F * j.s, 0.15F, 0.6F * j.s).dir(c.dir.add(0, 0.2, 0), 60).speed(0.03F, 0.2F).gravity(0.035F).drag(0.95F).life(12, 26).size(0.05F, 0.13F).pickFrame().rotation(0, 360).burst(10);
            }
        });
        if (!landed) return;
        // 足元: 押し出された空気が土を走らせる
        Vec3 feet = e == null ? c.pos.subtract(0, 1, 0) : e.position();
        FxRamp dust = c.dustRamp(feet);
        FxGround g = c.with(feet, c.dir, 1).ground(5);
        FxStyle wave = FxStyle.tile("smoke", "noise").uvA(8, 1).uvB(5, 1).scrollA(0, -0.02F).ramp(dust).matte().edge(0, 0.48F).edgeSoft(0.2F).soft(0.4F);
        c.draw(14, (d, t, age) -> {
            float k = 0.4F + 2.9F * CoreCurve.out(t);
            d.groundRing(wave.erode(0.1F + 0.9F * t).alpha(0.9F), feet, k * 0.62F, k, 0.45F * (1 - t) + 0.05F, g);
        });
        c.emit("smoke_poof_b").ramp(dust).matte().soft(0.4F).at(feet.add(c.dir.scale(0.8)).add(0, 0.15, 0)).ring(0.35F, 0.4F).dir(c.dir.add(0, 0.18, 0), 26).speed(0.12F, 0.46F).drag(0.84F).life(16, 32)
            .size(0.28F, 0.62F).sizeCurve(Curve.of(0, 0.4F, 0.35F, 1, 1, 1.3F)).erode(Curve.of(0, 0, 0.5F, 0.15F, 1, 1)).rotation(-50, 50).burst(11);
        c.debris(feet.add(c.dir.scale(0.7)).add(0, 0.1, 0), c.dir.add(0, 0.8, 0).normalize(), 0.6F, 0.26F, 6, 0.10F);
        FxScreen.shake(0.42F, 8, c.pos, 14);
        // 押し抜いた向きへ、墨の裂け目が地を走る
        FxStyle split = FxStyle.sprite("rock_crack_2").ramp(FxRamp.INK).glow(0).bloom(0).lit(1).alpha(0.95F), blot = FxStyle.sprite("ink_splash_3").ramp(INK).glow(0).bloom(0).lit(1).alpha(0.85F);
        Vec3 mark = feet.add(c.dir.scale(1.5));
        float yaw = c.rand(0, 360);
        c.draw(110, (d, t, age) -> {
            float gone = CoreCurve.smooth((t - 0.7F) / 0.3F), k = Math.min(1, 0.5F + age / 3F);
            d.decal(blot.frameAt(Math.min(0.97F, age / 4F)).erode(Math.min(1, t * 1.3F)), mark, 1.35F * k, yaw + 60, 1.4F);
            d.decal(split.frameAt(Math.min(0.99F, age / 4F)).erode(gone), mark, 1.9F * k, yaw, 1.4F);
        });
    }

    /** 壁に円くひびが入る。dir=壁の法線 */
    private static void wall(FxContext c) {
        float s = c.scale;
        Vec3 in = c.dir.scale(-0.3);
        var state = FxDebris.below(c.level, c.pos.add(in).add(0, 0.5, 0));
        FxStyle crack = FxStyle.sprite("rock_crack_2").ramp(FxRamp.INK).glow(0).bloom(0).lit(1).alpha(0.95F), crack2 = FxStyle.sprite("rock_crack_3").ramp(FxRamp.INK).glow(0).bloom(0).lit(1).alpha(0.8F);
        FxStyle circle = FxStyle.brushRing(0.72F, 0.12F).brush(1, c.rand(0, 1)).ramp(INK).glow(0).bloom(0).lit(1).alpha(0.7F);
        float yaw = c.rand(0, 360);
        c.draw(130, (d, t, age) -> {
            float gone = CoreCurve.smooth((t - 0.75F) / 0.25F), k = Math.min(1, 0.6F + age / 3F);
            d.decal(crack.frameAt(Math.min(0.99F, age / 3F)).erode(gone), c.pos, c.dir, 1.55F * s * k, 1.55F * s * k, yaw, 0.8F);
            d.decal(crack2.frameAt(Math.min(0.99F, age / 4F)).erode(gone), c.pos, c.dir, 1.0F * s * k, 1.0F * s * k, yaw + 77, 0.8F);
            d.decal(circle.erode(gone), c.pos, c.dir, 1.05F * s * k, 1.05F * s * k, 0, 0.8F);
        });
        if (state != null) FxDebris.burst(c.level, state, c.pos.add(c.dir.scale(0.15)), c.dir, 0.9F, 0.24F, 9, 0.15F, c.random);
        FxRamp dust = FxRamp.from(state == null ? 0x9A8F80 : state.getMapColor(c.level, net.minecraft.core.BlockPos.containing(c.pos.add(in))).col);
        c.emit("smoke_poof_b").ramp(dust).matte().soft(0.4F).at(c.pos.add(c.dir.scale(0.2))).sphere(0.4F).dir(c.dir, 70).speed(0.05F, 0.24F).drag(0.84F).life(16, 32).size(0.25F, 0.6F * s)
            .erode(Curve.of(0, 0, 0.5F, 0.15F, 1, 1)).rotation(-50, 50).burst(10);
        flash(c, c.pos.add(c.dir.scale(0.35)), c.dir, 0.8F * s, true);
        FxScreen.shake(0.35F, 7, c.pos, 14);
    }
}
