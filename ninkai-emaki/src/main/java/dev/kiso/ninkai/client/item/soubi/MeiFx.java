package dev.kiso.ninkai.client.item.soubi;

import dev.kiso.ninkai.client.anim.human.Wield;
import dev.kiso.ninkai.client.combat.melee.BladeTrail;
import dev.kiso.ninkai.client.combat.melee.MeleeCut;
import dev.kiso.ninkai.client.combat.melee.MeleeTrails;
import dev.kiso.ninkai.client.fx.Curve;
import dev.kiso.ninkai.client.fx.FxContext;
import dev.kiso.ninkai.client.fx.FxDraw;
import dev.kiso.ninkai.client.fx.FxGround;
import dev.kiso.ninkai.client.fx.FxRamp;
import dev.kiso.ninkai.client.fx.FxRegistry;
import dev.kiso.ninkai.client.fx.FxScreen;
import dev.kiso.ninkai.client.fx.FxStyle;
import dev.kiso.ninkai.client.model.BoneSources;
import dev.kiso.ninkai.combat.melee.MeleeMove;
import dev.kiso.ninkai.item.buki.Buki;
import dev.kiso.ninkai.item.soubi.Mei;
import dev.kiso.ninkai.item.soubi.MeiStyles;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.registries.DeferredItem;

/** 銘のある得物の、三手目の軌跡と五つの技 */
final class MeiFx {
    private static final FxRamp HI = SoubiFx.HI, MIZU = SoubiFx.MIZU, KAZE = SoubiFx.KAZE, KAMINARI = SoubiFx.KAMINARI,
        TSUCHI = FxRamp.stops(0F, 0x2E261E, 0.4F, 0x7A6A54, 0.75F, 0xC8B690, 1F, 0xF4EAD0), KOGE = FxRamp.stops(0F, 0x0A0608, 0.5F, 0x241416, 1F, 0x4A2A22);
    private static final FxRamp[] RAMP = {HI, MIZU, KAZE, KAMINARI, TSUCHI};

    private MeiFx() {}

    static void register() {
        hold(Mei.OKIBI, "sword", 4.4F, 3F, 18.5F, 0.17F).rest("sword_osame", "sword_run_osame");
        hold(Mei.WASUREJIO, "tanto", 0F, 2.5F, 13F, 0.14F);
        hold(Mei.NOWAKI, "yari", 6F, 15F, 31F, 0.28F);
        hold(Mei.YUKIOKOSHI, "sword", 4.4F, 3F, 16F, 0.12F);
        hold(Mei.YAMANEMURI, "oomono", 6F, 5F, 27F, 0.34F);
        String[] ids = {"mei_okibi", "mei_wasurejio", "mei_nowaki", "mei_yukiokoshi", "mei_yamanemuri"};
        for (int i = 0; i < ids.length; i++) {
            int el = i;
            MeleeTrails.register(ids[i], cut -> {
                MeleeTrails.common().play(cut);
                if (cut.step == 3 && cut.move.kind == MeleeMove.Kind.NORMAL) trail(el, cut);
            });
        }
        FxRegistry.register("soubi/mei_okibi", MeiFx::okibi);
        FxRegistry.register("soubi/mei_wasurejio", MeiFx::shio);
        FxRegistry.register("soubi/mei_nowaki", MeiFx::nowaki);
        FxRegistry.register("soubi/mei_yukiokoshi", MeiFx::kanrai);
        FxRegistry.register("soubi/mei_yamanemuri", MeiFx::yama);
    }

    private static Wield hold(DeferredItem<Buki> item, String clips, float grip, float from, float to, float share) {
        Wield w = new Wield(s -> s.is(item.get())).stance(clips + "_kamae").run(clips + "_run").grip(grip).ninja();
        Wield.register(w);
        MeleeTrails.blade(item, from, to, share);
        return w;
    }

    private static float out(float t) {
        float k = 1 - Mth.clamp(t, 0, 1);
        return 1 - k * k * k;
    }

    // ------------------------------------------------------------ 三手目

    /** 刃の通った面。0度=正面。刃は from から to へ走る。tilt=正面から見た傾き */
    private static Vec3 onArc(Vec3 f, float tilt, double deg, double r) {
        Vec3 right = new Vec3(-f.z, 0, f.x).normalize(), up = right.cross(f);
        double a = Math.toRadians(deg), c = Math.cos(Math.toRadians(tilt)), k = Math.sin(Math.toRadians(tilt));
        return f.scale(Math.cos(a) * r).add(right.scale(Math.sin(a) * r * c)).add(up.scale(Math.sin(a) * r * k));
    }

    private static void band(FxDraw d, FxStyle s, Vec3 at, Vec3 f, float tilt, double r, double fat, float from, float to) {
        d.at(at).cloth(s, 36, 3, (u, v, n) -> {
            double q = r - (1 - v) * fat * Math.pow(Math.sin(Math.PI * Math.pow(Mth.clamp(u, 0.003, 0.997), 1.5)), 0.75);
            Vec3 p = onArc(f, tilt, Mth.lerp(u, from, to), q);
            n.set((float) p.x, (float) p.y, (float) p.z);
            n.heat = 0.35F + 0.75F * v;
        });
    }

    private static FxStyle flow(FxRamp r, float glow) {
        return FxStyle.tile("wind", "noise").uvA(1.6F, 0.7F).uvB(2.6F, 1.0F).calm(0.45F).ramp(r).heat(1.05F).glow(glow).bloom(glow * 0.6F).lit(1 - glow).edge(0.02F, 0.14F).edgeSoft(0.16F).soft(0.06F);
    }

    /** 切っ先の通った1点。a=切っ先の少し先 b=物打ち */
    private record Mark(Vec3 a, Vec3 b, float age) {}

    /** 白い軌跡の外側に、系統の帯がひと筋。そこから火の粉・雫・羽根・稲妻・小石がこぼれる */
    private static void trail(int el, MeleeCut cut) {
        FxContext c = cut.fx;
        FxStyle st = flow(RAMP[el], new float[] {1F, 0.55F, 0.35F, 1F, 0F}[el]);
        if (cut.own()) {
            ahead(el, cut, st);
            return;
        }
        float tip = new float[] {19F, 13.6F, 32F, 16.2F, 28.4F}[el], wide = new float[] {6.5F, 5F, 8F, 3.4F, 10F}[el];
        List<Mark> marks = new ArrayList<>();
        int seed = (int) c.rand(0, 1000);
        cut.draw(9, (d, age) -> {
            if (age >= cut.hit - 3.2F && age <= cut.hit + 2F) {
                Mark last = marks.isEmpty() ? null : marks.get(marks.size() - 1);
                if (last == null || age - last.age > 0.05F) {
                    Mark m = new Mark(BoneSources.pos(cut.who, "item_r", d.partial(), 0, 0, -tip - 1.6F), BoneSources.pos(cut.who, "item_r", d.partial(), 0, 0, -tip + wide), age);
                    if (last != null) fill(marks, last, m, cut.chest(d.partial()));
                    if (last == null || m.a.distanceToSqr(last.a) > 9.0E-4) marks.add(m);
                    if (last != null && m.a.distanceTo(last.a) > 0.12) spill(el, c, m.a, m.a.subtract(last.a).normalize(), Math.min(5, 1 + (int) (m.a.distanceTo(last.a) * 4)));
                }
            }
            float gone = Mth.clamp((age - cut.hit - 1.5F) / 6F, 0, 1);
            if (marks.size() < 4 || gone >= 1) return;
            float from = gone * 0.6F;
            Vec3 o = marks.get(marks.size() - 1).a;
            d.at(o).cloth(st.alpha(0.95F * (1 - gone * 0.4F)).erode(gone), 40, 3, (u, v, n) -> {
                float k = from + (1 - from) * u;
                // 頭が太く、尾は針の先になる。外の縁は切っ先より少し外を流れる
                double w = Math.pow(Math.sin(Math.PI * Math.pow(Mth.clamp(u, 0.004F, 0.996F), 1.7)), 0.7);
                Vec3 a = on(marks, k, true), p = a.lerp(on(marks, k, false), (1 - v) * w).subtract(o);
                n.set((float) p.x, (float) p.y, (float) p.z);
                n.heat = 0.35F + 0.75F * v;
            });
            if (el == 3 && gone < 0.8F) for (int i = 0; i < 4; i++)
                d.bolt(FxStyle.strip().ramp(KAMINARI).heat(1.2F).glow(1).bloom(0.8F).alpha(1 - gone), on(marks, from + (1 - from) * i / 4F, true), on(marks, from + (1 - from) * (i + 0.9F) / 4F, true), 0.03F, 0.22F, 1, seed + (int) (age / 1.5F) * 7 + i);
        });
    }

    /** 1こまで大きく振れた時は、胸のまわりの弧で間を埋める */
    private static void fill(List<Mark> marks, Mark p, Mark q, Vec3 o) {
        int n = (int) Math.min(9, p.a.distanceTo(q.a) / 0.25);
        for (int i = 1; i < n; i++) {
            float k = i / (float) n;
            marks.add(new Mark(round(p.a, q.a, o, k), round(p.b, q.b, o, k), Mth.lerp(k, p.age, q.age)));
        }
    }

    private static Vec3 round(Vec3 a, Vec3 b, Vec3 o, float k) {
        Vec3 v = a.lerp(b, k).subtract(o);
        return v.lengthSqr() < 0.04 ? a.lerp(b, k) : o.add(v.normalize().scale(Mth.lerp(k, a.distanceTo(o), b.distanceTo(o))));
    }

    private static Vec3 on(List<Mark> m, float k, boolean tip) {
        float x = Mth.clamp(k, 0, 1) * (m.size() - 1);
        int i = Math.min(m.size() - 2, (int) x);
        Mark p = m.get(i), q = m.get(i + 1);
        return tip ? p.a.lerp(q.a, x - i) : p.b.lerp(q.b, x - i);
    }

    /** 一人称: 刃の走る向きの弧を、目の前に薄く */
    private static void ahead(int el, MeleeCut cut, FxStyle st) {
        float[] way = BladeTrail.way(cut);
        float tilt = way == null ? 8 : way[0], s = way != null && way[1] > 0 ? 1 : -1;
        double r = new double[] {2.3, 1.9, 3.0, 2.1, 2.9}[el], fat = new double[] {0.42, 0.34, 0.50, 0.24, 0.60}[el];
        cut.draw(9, (d, age) -> {
            float t = age - cut.hit + 1.4F;
            if (t < 0) return;
            float run = out(t / 2.6F), gone = Mth.clamp((t - 3F) / 6F, 0, 1);
            band(d, st.alpha(0.6F * (1 - gone * 0.5F)).erode(gone), cut.chest(d.partial()).add(0, -0.35, 0), cut.who.getViewVector(d.partial()), tilt, r + 0.10 * gone, fat, s * (72 - 50 * gone * gone), s * (72 - 144 * run));
        });
        cut.fx.after(cut.hit, () -> {
            Vec3 at = cut.chest(1).add(0, -0.3, 0), f = cut.who.getLookAngle();
            for (int i = 0; i < 6; i++) spill(el, cut.fx, at.add(onArc(f, tilt, s * (60 - i * 24), r)), onArc(f, tilt, s * (60 - i * 24) - s * 80, 1), 3);
        });
    }

    private static void spill(int el, FxContext c, Vec3 p, Vec3 v, int n) {
        switch (el) {
            case 0 -> c.emit(FxStyle.spark()).ramp(HI).heat(1.1F).glow(1).at(p).dir(v, 26).speed(0.05F, 0.18F).lift(0.004F).drag(0.92F).turbulence(0.03F, 1.4F).streak(1.6F).life(12, 26).size(0.018F, 0.038F).burst(n);
            case 1 -> c.emit(FxStyle.spark()).ramp(MIZU).heat(0.85F).glow(0.5F).at(p).dir(v, 22).speed(0.08F, 0.22F).gravity(0.025F).drag(0.96F).streak(1.6F).life(10, 18).size(0.024F, 0.050F).burst(n);
            case 2 -> {
                c.emit(FxStyle.spark()).ramp(KAZE).heat(0.8F).glow(0.3F).at(p).dir(v, 10).speed(0.16F, 0.32F).drag(0.92F).streak(7F).life(8, 15).size(0.012F, 0.024F).burst(n);
                if (c.rand(0, 1) < 0.2F) c.emit("feather").at(p).dir(v, 40).speed(0.05F, 0.12F).gravity(0.002F).drag(0.93F).turbulence(0.02F, 0.8F).ramp(KAZE).heat(0.75F).life(22, 38).size(0.05F, 0.08F).burst(1);
            }
            case 3 -> c.emit(FxStyle.spark()).ramp(KAMINARI).heat(1.2F).glow(1).at(p).dir(v, 50).speed(0.08F, 0.24F).drag(0.84F).turbulence(0.10F, 2.4F).streak(2.4F).life(5, 11).size(0.012F, 0.024F).burst(n);
            default -> c.debris(p, v, 26, 0.16F, Math.max(1, n / 2), 0.07F);
        }
    }

    // ------------------------------------------------------------ 埋み火

    /** 焦げた一筋が宙に残り、赤い芯が端から走る。十刻めに、筋に沿って炎の花弁が順に開く */
    private static void okibi(FxContext c) {
        Vec3 f = c.dir;
        double r = 2.7;
        FxStyle burnt = flow(KOGE, 0F).lit(0.4F), core = FxStyle.strip().ramp(HI).glow(1).bloom(0.8F), tongue = FxStyle.tile("flame", "noise").uvA(1, 1).uvB(1.6F, 1.2F).ramp(HI).heat(1.15F).glow(1).bloom(0.55F).edge(0.05F, 0.2F).edgeSoft(0.2F).soft(0.2F);
        int seed = (int) c.rand(0, 1000);
        c.draw(15, (d, t, age) -> {
            float run = out(age / 2.4F), gone = Mth.clamp((age - 10F) / 5F, 0, 1);
            band(d, burnt.alpha(0.9F * (1 - gone)).erode(gone), c.pos, f, -6, r, 0.34, 88 , 88 - 176 * run);
            // 芯: ちらちらと明滅しながら、熾きる直前に太る
            float hot = 0.35F + 0.25F * Mth.sin(age * 2.1F) + 0.9F * Mth.clamp((age - 6.5F) / 3.5F, 0, 1);
            Vec3 prev = null;
            for (int i = 0; i <= 24; i++) {
                float u = i / 24F;
                if (u > run) break;
                Vec3 p = c.pos.add(onArc(f, -6, 86 - 172 * u, r - 0.10));
                float w = 0.05F * Mth.sin(Mth.PI * Mth.clamp(u, 0.02F, 0.98F)) * (0.7F + 0.5F * Mth.sin(i * 1.7F + age * 0.9F + seed)) * (1 + hot);
                if (prev != null) d.beam(core.heat(0.5F + 0.5F * hot).alpha(1 - gone), prev, p, Math.max(0.008F, w));
                prev = p;
            }
        });
        c.every(2, i -> {
            if (i < 5) c.emit(FxStyle.spark()).ramp(HI).heat(0.9F).glow(1).at(c.pos.add(onArc(f, -6, c.rand(-80, 80), r))).upward(20).speed(0.01F, 0.04F).lift(0.004F).drag(0.95F).life(10, 18).size(0.012F, 0.024F).burst(2);
        });
        c.after(9, () -> {
            for (int i = 0; i < 9; i++) {
                float a = 76 - i * 19;
                int wait = Math.abs(i - 4) / 2;
                float size = 1.0F - 0.09F * Math.abs(i - 4), roll = c.rand(-12, 12);
                Vec3 p = c.pos.add(onArc(f, -6, a, r * 0.80)), o = onArc(f, -6, a, 1);
                c.draw(wait, 13, (d, t, age) -> {
                    float k = out(t * 2.4F);
                    // 刃の走った先へ、花弁が三枚ずつ立ちあがる
                    for (int j = 0; j < 3; j++) d.at(p).face(o.add(0, 0.75, 0)).rotZ(roll + j * 120).petal(tongue.alpha(1 - t * t).erode(Mth.clamp((t - 0.35F) / 0.65F, 0, 1)), 1.7F * size * (0.35F + 0.65F * k), 0.62F * size, 52 + 26 * k, 0.5F, 0.3F, 1.1F - 0.5F * t, 0.2F);
                });
                c.after(wait, () -> c.emit(FxStyle.spark()).ramp(HI).heat(1.15F).glow(1).at(p).dir(o.add(0, 0.6, 0), 34).speed(0.14F, 0.42F).gravity(0.006F).drag(0.90F).turbulence(0.04F, 1.2F).streak(1.8F).life(12, 28).size(0.018F, 0.042F).burst(9));
            }
            c.emit("smoke_poof").ramp(KOGE).matte().soft(0.6F).at(c.pos.add(f.scale(2.2))).sphere(1.1F).upward(40).speed(0.03F, 0.08F).lift(0.003F).drag(0.92F).life(20, 34).size(0.35F, 0.65F).sizeCurve(Curve.of(0, 0.5F, 0.4F, 1, 1, 1.4F)).erode(Curve.of(0, 0, 0.5F, 0.2F, 1, 1)).burst(9);
            c.draw(9, (d, t, age) -> d.light(c.pos.add(f.scale(2.4)), 9F, 0xFF9A3C, 1.1F * (1 - t)));
            FxScreen.shake(0.30F, 7, c.pos, 18);
        });
    }

    // ------------------------------------------------------------ 引き潮

    /** 薄い水の膜が輪になって寄せ、泡の縁を残して、同じ道を返ってくる */
    private static void shio(FxContext c) {
        float reach = c.scale;
        FxGround g = c.ground(reach + 1);
        FxStyle film = FxStyle.tile("water", "noise").uvA(3F, 1.2F).uvB(5F, 2F).calm(0.45F).ramp(MIZU).heat(0.62F).glow(0.25F).lit(0.6F).edge(0.02F, 0.2F).edgeSoft(0.2F).soft(0.05F),
            foam = FxStyle.tile("foam", "noise").uvA(9F, 1F).uvB(12F, 2F).ramp(MIZU).heat(1.15F).glow(0.35F).lit(0.6F).edge(0.05F, 0.2F).edgeSoft(0.2F).soft(0.03F);
        c.draw(30, (d, t, age) -> {
            float in = Mth.clamp((age - 13F) / 11F, 0, 1);
            float r = age < 13 ? reach * out(age / 11F) : reach * (1 - in * in * 0.93F);
            float a = Mth.clamp((30 - age) / 5F, 0, 1), up = age < 13 ? 0.34F * (1 - age / 16F) + 0.10F : 0.16F + 0.42F * Mth.sin(in * Mth.PI * 0.85F);
            d.groundRing(film.alpha(0.55F * a), c.pos, Math.max(0.1F, r - 2.6F), r, up * 0.55F, g);
            // 波の壁: 寄せは外へ、返しは内へ倒れこむ
            float lean = age < 13 ? 0.55F : -0.75F;
            d.at(c.pos.add(0, 0.02, 0)).cloth(film.heat(0.8F).alpha(0.9F * a), 64, 4, (u, v, n) -> {
                double q = u * Math.PI * 2, wob = 1 + 0.035 * Math.sin(q * 7 + age * 0.35) + 0.02 * Math.sin(q * 13 - age * 0.5);
                double rr = r * wob + lean * up * 1.5 * v * v, h = up * 2.1 * v * (0.80 + 0.20 * Math.sin(q * 9 + age * 0.4)) - 0.4 * up * v * v;
                double x = Math.cos(q) * rr, z = Math.sin(q) * rr;
                n.set((float) x, (float) (g.height(c.pos.x + x, c.pos.z + z) - c.pos.y + h), (float) z);
                n.heat = 0.55F + 0.55F * v;
            });
            d.groundRing(foam.alpha(a), c.pos, Math.max(0.05F, r - 0.34F), r + 0.10F, 0.05F, g);
        });
        for (int k = 0; k < 2; k++) {
            boolean back = k == 1;
            c.after(back ? 14 : 2, () -> {
                for (int i = 0; i < 18; i++) {
                    double a = i * Math.PI / 9 + c.rand(-0.1F, 0.1F), r = back ? reach * 0.86 : reach * 0.55;
                    Vec3 o = new Vec3(Math.cos(a), 0, Math.sin(a)), p = c.pos.add(o.scale(r));
                    c.emit(FxStyle.spark()).ramp(MIZU).heat(0.95F).glow(0.45F).at(new Vec3(p.x, g.height(p.x, p.z) + 0.35, p.z)).dir(o.scale(back ? -1 : 1).add(0, 0.7, 0), 24).speed(0.10F, 0.26F).gravity(0.026F).drag(0.97F).streak(1.5F).life(12, 20).size(0.03F, 0.06F).burst(4);
                }
            });
        }
        c.after(22, () -> {
            if (c.entity() != null) c.emit(FxStyle.spark()).ramp(MIZU).heat(1F).glow(0.5F).at(c.entity().position().add(0, 0.2, 0)).ring(0.7F, 0.2F).upward(16).speed(0.16F, 0.34F).gravity(0.026F).drag(0.97F).streak(1.6F).life(14, 22).size(0.03F, 0.06F).burst(26);
        });
    }

    // ------------------------------------------------------------ 野分立ち

    /** 三重の漏斗が、草と羽根を巻きあげながら前へ歩き、ほどけて散る。params: 長さ, 一刻に進む間合い */
    private static void nowaki(FxContext c) {
        int life = (int) c.param(0, 40);
        float pace = c.param(1, 0.11F), r = c.scale;
        Vec3 f = c.dir;
        FxGround g = c.ground(life * pace + 3);
        FxStyle outer = flow(KAZE, 0.25F).calm(0.30F), inner = flow(KAZE, 0.45F).calm(0.5F).heat(1.25F), dust = flow(c.dustRamp(c.pos), 0F).calm(0.25F);
        c.draw(life + 8, (d, t, age) -> {
            float up = out(age / 8F), gone = Mth.clamp((age - life + 4) / 12F, 0, 1);
            Vec3 p = c.pos.add(f.scale(age * pace));
            Vec3 at = new Vec3(p.x, g.height(p.x, p.z), p.z);
            float h = 4.4F * up;
            d.at(at).rotY(-age * 34).tornado(outer.alpha(0.62F * (1 - gone)).erode(0.10F + 0.9F * gone), 0.42F * r * 0.5F, r * (0.85F + 0.5F * gone), h, 0.35F, 1.3F);
            d.at(at).rotY(-age * 52).tornado(inner.alpha(0.8F * (1 - gone)).erode(gone), 0.22F, r * 0.52F, h * 0.92F, 0.30F, 1.9F);
            d.at(at).rotY(-age * 24).tornado(dust.alpha(0.55F * (1 - gone)).erode(0.15F + 0.85F * gone), r * 0.55F, r * 0.75F, h * 0.34F, 0.12F, 0.9F);
        });
        FxStyle ring = FxStyle.brushRing(0.8F, 0.10F).ramp(KAZE).heat(0.9F).glow(0.3F);
        c.every(3, i -> {
            if (i * 3 > life) return;
            Vec3 p = c.pos.add(f.scale(i * 3 * pace)), at = new Vec3(p.x, g.height(p.x, p.z), p.z);
            c.emit(FxStyle.spark()).ramp(KAZE).heat(0.9F).glow(0.3F).at(at.add(0, 0.3, 0)).ring(r * 0.6F, 0.4F).orbit(16F).lift(0.012F).drag(0.97F).streak(6F).life(12, 22).size(0.012F, 0.026F).burst(5);
            c.debris(at.add(0, 0.15, 0), new Vec3(0, 1, 0), 40, 0.30F, 2, 0.07F);
            if (i % 2 == 0) c.emit("leaf_1").at(at.add(0, 0.4, 0)).ring(r * 0.5F, 0.3F).orbit(15F).lift(0.010F).drag(0.97F).life(22, 40).size(0.05F, 0.09F).burst(3);
            if (i % 3 == 0) {
                c.emit("feather").at(at.add(0, 0.5, 0)).ring(r * 0.5F, 0.3F).orbit(14F).lift(0.008F).drag(0.97F).ramp(KAZE).heat(0.8F).life(22, 36).size(0.06F, 0.10F).burst(1);
                c.draw(12, (d, t, age) -> d.at(at.add(0, 0.05, 0)).rotY(age * 14).ring(ring.alpha(0.55F * (1 - t)).erode(t * 0.9F), r * (0.4F + 0.9F * out(t)), 0.05F));
            }
        });
    }

    // ------------------------------------------------------------ 寒雷

    /** 0: 駆け抜けた跡の、細い折れ線。1: 雪雲のひと片から、相手へ太い稲妻が落ちる */
    private static void kanrai(FxContext c) {
        int seed = (int) c.rand(0, 9999);
        FxStyle bolt = FxStyle.strip().ramp(KAMINARI).heat(1.35F).glow(1).bloom(0.9F), thin = bolt.heat(1F);
        if (c.param(0, 0) < 0.5F) {
            Vec3 b = c.pos.add(0, 0.9, 0), a = b.subtract(c.dir.scale(4.6));
            c.draw(9, (d, t, age) -> {
                for (int i = 0; i < 2; i++) d.bolt(thin.alpha(1 - t), a.add(0, i * 0.3 - 0.1, 0), b, 0.035F * (1 - t), 0.30F, 2, seed + i * 31 + (int) (age / 2) * 7);
            });
            c.emit(FxStyle.spark()).ramp(KAMINARI).heat(1.2F).glow(1).at(b).sphere(0.4F).speed(0.05F, 0.2F).drag(0.86F).turbulence(0.1F, 2.2F).streak(2.2F).life(6, 12).size(0.012F, 0.024F).burst(16);
            return;
        }
        Entity e = c.entity();
        Vec3 foot = c.pos, top = foot.add(c.rand(-0.7F, 0.7F), 7.5, c.rand(-0.7F, 0.7F));
        c.emit("smoke_poof").ramp(FxRamp.stops(0F, 0x1C1E3A, 0.5F, 0x5A6090, 1F, 0xD8DEFA)).matte().soft(0.6F).at(top).ring(0.5F, 0.9F).speed(0.02F, 0.05F).drag(0.92F).life(16, 26).size(0.5F, 0.9F).sizeCurve(Curve.of(0, 0.6F, 0.3F, 1, 1, 1.2F)).erode(Curve.of(0, 0, 0.5F, 0.2F, 1, 1)).burst(8);
        c.draw(11, (d, t, age) -> {
            // 二度またたく: 太い一撃のあと、少し外れた細い筋がもう一度
            boolean again = age > 4.5F;
            float a = again ? Mth.clamp((11 - age) / 6F, 0, 1) * 0.8F : Mth.clamp(1.2F - age / 4.5F, 0, 1);
            int s = seed + (again ? 77 : 0) + (int) (age / 2) * 3;
            d.bolt(bolt.alpha(a), top, foot, again ? 0.07F : 0.20F, again ? 0.9F : 0.55F, again ? 3 : 5, s);
            if (!again) d.bolt(bolt.heat(1.8F).alpha(a), top, foot, 0.08F, 0.55F, 0, s);
            for (int i = 0; i < 5; i++) {
                double q = i * 1.257 + seed;
                d.bolt(thin.alpha(a), foot.add(0, 0.08, 0), foot.add(Math.cos(q) * (0.8 + 0.12 * age), 0.05, Math.sin(q) * (0.8 + 0.12 * age)), 0.035F, 0.22F, 1, s + i * 13);
            }
            d.light(foot.add(0, 1.2, 0), 9F, 0xCFC8FF, 1.3F * a);
        });
        // 雪起こしの名のとおり、雷のあとに粉雪がひとしきり落ちる
        c.emit("ice_dust").at(foot.add(0, 3.6, 0)).ring(0.7F, 1.3F).dir(new Vec3(0, -1, 0), 20).speed(0.03F, 0.08F).drag(0.98F).turbulence(0.02F, 0.9F).life(24, 40).size(0.05F, 0.10F).burst(16);
        c.emit(FxStyle.spark()).ramp(KAMINARI).heat(1.25F).glow(1).at(e == null ? foot : e.position().add(0, 0.8, 0)).sphere(0.4F).speed(0.12F, 0.36F).drag(0.86F).gravity(0.01F).streak(2.4F).life(7, 15).size(0.016F, 0.032F).burst(20);
        FxScreen.shake(0.26F, 6, foot, 18);
    }

    // ------------------------------------------------------------ 山起こし

    /** 三重の連峰。手前は低く奥ほど高く、頂に雪、麓に土煙。しばらく立って、順に沈む */
    private static void yama(FxContext c) {
        Vec3 f = c.dir, right = new Vec3(-f.z, 0, f.x);
        FxGround g = c.ground(10);
        BlockPos under = BlockPos.containing(c.pos.add(0, -0.4, 0));
        BlockState rock = Blocks.ANDESITE.defaultBlockState();
        FxStyle body = FxStyle.block(rock, under).lit(1).glow(0).bloom(0).soft(0).solid(true), foot = FxStyle.block(Blocks.MOSS_BLOCK.defaultBlockState(), under).lit(1).glow(0).bloom(0).soft(0).solid(true),
            snow = FxStyle.block(Blocks.SNOW_BLOCK.defaultBlockState(), under).lit(1).glow(0).bloom(0).soft(0).solid(true);
        FxRamp dust = c.dustRamp(c.pos);
        for (int row = 0; row < 3; row++) {
            double r = (MeiStyles.ROW + row * MeiStyles.STEP);
            int n = 5 + row * 2, at = 1 + row * 4;
            for (int i = 0; i < n; i++) {
                double u = n == 1 ? 0 : i / (n - 1.0) * 2 - 1, a = u * 0.80;
                Vec3 p = c.pos.add(f.scale(Math.cos(a) * r)).add(right.scale(Math.sin(a) * r));
                double y = g.height(p.x, p.z);
                float tall = c.scale * (0.85F + 0.42F * row) * (1.25F - 0.55F * (float) (u * u)) * c.rand(0.75F, 1.2F), fat = 0.62F + 0.15F * row + c.rand(-0.05F, 0.12F);
                int seed = (int) c.rand(0, 9999), wait = at + (int) (Math.abs(u) * 2.4);
                float lx = (float) (f.x * 0.22 + right.x * u * 0.18), lz = (float) (f.z * 0.22 + right.z * u * 0.18);
                Vec3 base = new Vec3(p.x, y - 0.35, p.z);
                boolean white = row > 0;
                int layer = row;
                c.draw(wait, 44 - row * 5, (d, t, age) -> {
                    float k = age < 5 ? 1.12F * out(age / 3.6F) - 0.12F * Mth.clamp((age - 2.5F) / 2.5F, 0, 1) : 1, down = Mth.clamp((t - 0.72F) / 0.28F, 0, 1);
                    float h = (tall + 0.4F) * k;
                    Vec3 b = base.add(0, -down * down * (tall + 0.6F), 0);
                    d.at(b).crag(body, fat, h, 6, lx * h, lz * h, seed);
                    d.at(b).crag(foot, fat * 1.22F, h * (0.62F - 0.12F * layer), 6, lx * h * 0.2F, lz * h * 0.2F, seed + 5);
                    // 雪: 峰の先だけ、同じ形をひとまわり大きく重ねる
                    if (white) d.at(b.add(lx * h * 0.36, h * 0.58, lz * h * 0.36)).crag(snow, fat * 0.60F, h * 0.46F, 6, lx * h * 0.64F, lz * h * 0.64F, seed + 9);
                });
                c.after(wait, () -> {
                    c.debris(new Vec3(p.x, y + 0.2, p.z), new Vec3(0, 1, 0), 34, 0.30F, 4, 0.10F);
                    c.emit("smoke_poof").ramp(dust).matte().soft(0.6F).at(new Vec3(p.x, y + 0.12, p.z)).ring(fat, 0.15F).outward().speed(0.05F, 0.11F).drag(0.87F).life(16, 28).size(0.28F, 0.5F).sizeCurve(Curve.of(0, 0.5F, 0.4F, 1, 1, 1.3F)).erode(Curve.of(0, 0, 0.55F, 0.15F, 1, 1)).burst(3);
                });
            }
            c.after(at, () -> FxScreen.shake(0.36F, 7, c.pos, 22));
        }
    }
}
