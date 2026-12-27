package dev.kiso.ninkai.client.jutsu.mokuton;

import static dev.kiso.ninkai.jutsu.pack.mokuton.Mokujin.*;

import dev.kiso.ninkai.client.fx.Curve;
import dev.kiso.ninkai.client.fx.FxContext;
import dev.kiso.ninkai.client.fx.FxDraw;
import dev.kiso.ninkai.client.fx.FxGround;
import dev.kiso.ninkai.client.fx.FxPath;
import dev.kiso.ninkai.client.fx.FxRamp;
import dev.kiso.ninkai.client.fx.FxRegistry;
import dev.kiso.ninkai.client.fx.FxScreen;
import dev.kiso.ninkai.client.fx.FxStyle;
import dev.kiso.ninkai.client.jutsu.CoreCurve;
import dev.kiso.ninkai.jutsu.pack.mokuton.Mokuzou;
import dev.kiso.ninkai.sound.NkSounds;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;

/** 木遁・木人の見た目: 丸太、見えない鉈の三打ち、年輪の拳と盾、最後の根。模型は {@link MokuzouRenderer} */
final class MokujinFx {
    private static final Vec3 UP = new Vec3(0, 1, 0);
    /** 割りたての木 */
    private static final FxRamp KIHADA = FxRamp.stops(0F, 0x5A341C, 0.35F, 0xA8743E, 0.65F, 0xDCAE6C, 0.88F, 0xF6DDA4, 1F, 0xFFF8E0);
    /** 鉈の刃の照り */
    private static final FxRamp HA = FxRamp.stops(0F, 0x6A5A48, 0.4F, 0xD8C49C, 0.75F, 0xFFF4D4, 1F, 0xFFFFFF);

    private MokujinFx() {}

    static void register(IEventBus bus) {
        bus.addListener(EntityRenderersEvent.RegisterRenderers.class, e -> e.registerEntityRenderer(Mokuzou.TYPE.get(), MokuzouRenderer::new));
        FxRegistry.register("mokuton/mokujin/maruta", MokujinFx::maruta);
        FxRegistry.register("mokuton/mokujin/naguru", MokujinFx::naguru);
        FxRegistry.register("mokuton/mokujin/furu", MokujinFx::furu);
        FxRegistry.register("mokuton/mokujin/tate", MokujinFx::tate);
        FxRegistry.register("mokuton/mokujin/kezure", MokujinFx::kezure);
        FxRegistry.register("mokuton/mokujin/ashi", MokujinFx::ashi);
        FxRegistry.register("mokuton/mokujin/ne", MokujinFx::ne);
        FxRegistry.register("mokuton/mokujin/nemaki", MokujinFx::nemaki);
    }

    private static Vec3 flat(Vec3 v) {
        Vec3 f = v.multiply(1, 0, 1);
        return f.lengthSqr() < 1.0E-6 ? new Vec3(0, 0, 1) : f.normalize();
    }

    /** 木っ端: 四角い屑と、くるりと丸まった削り屑 */
    private static void koppa(FxContext c, Vec3 at, Vec3 way, float spread, int n, float speed) {
        c.emit("rock_pebble").ramp(KIHADA).matte().at(at).sphere(0.18F).dir(way, spread).speed(speed * 0.4F, speed).gravity(0.035F).bounce(0.35F).life(14, 30).size(0.03F, 0.10F).burst(n);
        c.emit("petal_1").ramp(KIHADA).glow(0).lit(0.6F).soft(0).at(at).sphere(0.2F).dir(way, spread).speed(speed * 0.3F, speed * 0.8F).lift(0.04F).gravity(0.012F).drag(0.92F).turbulence(0.012F, 0.4F).playSpeed().randomStart().rotation(0, 360).life(20, 38).size(0.07F, 0.14F).alpha(Curve.of(0, 1, 0.85F, 1, 1, 0)).burst(n / 2 + 1);
    }

    /** 年輪: 間のそろわない輪を重ねる。at の面 nor に置く */
    private static void nenrin(FxDraw d, FxStyle[] ring, Vec3 at, Vec3 nor, float r, float erode, float alpha, float turn) {
        d.push().at(at).face(nor).rotZ(turn);
        for (int i = 0; i < ring.length; i++) {
            float k = (i + 1F + 0.22F * Mth.sin(i * 2.1F)) / ring.length;
            d.push().move(0.04 * Mth.sin(i * 1.7F) * r, 0.03 * i * r, 0.01 * i).quad(ring[i].erode(Mth.clamp(erode * 1.3F - 0.3F * (1 - k), 0, 1)).alpha(alpha), r * k, r * k).pop();
        }
        d.pop();
    }

    private static FxStyle[] wa(int n, float width) {
        FxStyle[] s = new FxStyle[n];
        for (int i = 0; i < n; i++) s[i] = FxStyle.brushRing(0.88F, width * n / (i + 1F) * 0.5F).ramp(KIHADA).glow(0.12F).bloom(0.10F).soft(0);
        return s;
    }

    // ------------------------------------------------------------ 彫り出す

    private static void maruta(FxContext c) {
        Vec3 at = c.pos, f = flat(c.dir), r = f.cross(UP);
        FxGround g = c.ground(6);
        FxStyle crack = FxStyle.sprite("rock_crack_2").ramp(FxRamp.stops(0F, 0x0C0806, 0.5F, 0x2A1C12, 1F, 0x5A4430)).matte();
        float yaw = c.rand(0, 360);
        c.draw(6, (d, t, age) -> d.decal(crack.frameAt(0.2F + 0.75F * t), at, 0.8F + 1.1F * CoreCurve.out(t), yaw, 1.2F));
        c.after(6, () -> c.decal(crack.frameAt(0.95F), at, 1.9F, yaw, 110));
        Te.burst(c, at, 1.5F, 8);
        FxStyle dust = FxStyle.tile("smoke", "noise").uvA(8, 0.8F).uvB(11, 1).warp(0.3F).ramp(Te.DUST).matte().alpha(0.75F).edgeSoft(0.4F);
        c.draw(4, 12, (d, t, k) -> d.groundRing(dust.erode(0.35F + 0.65F * t), at, 0.7F + 1.8F * CoreCurve.out(t), 1.4F + 2.4F * CoreCurve.out(t), 0.5F * (1 - t) + 0.05F, g));
        // 立つ丸太から、土と葉がこぼれ落ちる
        c.every(TATSU, i -> {
            Vec3 top = at.add(0, 0.4 + 2.3 * CoreCurve.out(i / (float) TATSU), 0);
            c.emit("rock_pebble").ramp(Te.DUST).matte().at(top).ring(0.8F, 0.2F).outward().speed(0.03F, 0.10F).gravity(0.04F).bounce(0.2F).life(12, 22).size(0.04F, 0.10F).burst(4);
            if (i % 2 == 0) Te.leaves(c, "leaf_1", Te.AO).at(top).ring(0.8F, 0.3F).outward().speed(0.04F, 0.12F).life(24, 44).size(0.07F, 0.13F).burst(2);
        });
        c.after(TATSU, () -> FxScreen.shake(0.30F, 6, at, 16));
        Vec3[] side = {r, r.scale(-1), f};
        int[] when = {KATSU1, KATSU2, KATSU3};
        for (int i = 0; i < 3; i++) {
            Vec3 n = side[i];
            int no = i;
            c.after(when[i] - 2, () -> furu(c, at, n, no));
            c.after(when[i], () -> katsu(c, at, n, no));
            // 殻が倒れて地を打つ
            c.after(when[i] + 8, () -> {
                Vec3 p = at.add(n.scale(2.0));
                for (int j = 0; j < 4; j++) {
                    Vec3 q = at.add(n.scale(1.0 + 0.7 * j));
                    c.emit("smoke_poof").ramp(Te.DUST).matte().soft(0.5F).at(new Vec3(q.x, g.height(q.x, q.z) + 0.15, q.z)).sphere(0.35F).outward().speed(0.04F, 0.12F).lift(0.02F).drag(0.88F).life(12, 22).size(0.25F, 0.5F).rotation(-40, 40).burst(2);
                }
                koppa(c, p.add(0, 0.2, 0), UP, 60, 4, 0.18F);
                FxScreen.shake(0.16F, 5, at, 12);
            });
        }
        // 胸を張る: 体じゅうの木屑を払い落とす
        c.after(HARU - 2, () -> {
            koppa(c, at.add(0, 1.6, 0), f.add(0, 0.5, 0), 70, 16, 0.26F);
            Te.leaves(c, "leaf_2", Te.AO).at(at.add(0, 2.1, 0)).sphere(0.6F).outward().speed(0.10F, 0.22F).life(24, 44).size(0.07F, 0.13F).burst(8);
        });
        c.after(UTSU, () -> {
            Vec3 p = at.add(f.scale(0.95)).add(0, 1.45, 0);
            FxStyle star = FxStyle.spokes(9, 0.06F, 0.7F).ramp(HA).glow(0.5F).bloom(0.3F).soft(0);
            c.draw(3, (d, t, age) -> d.push().at(p).face(f).quad(star.alpha(1 - t), 0.5F + 0.3F * t, 0.5F + 0.3F * t).pop());
            koppa(c, p, f, 60, 5, 0.16F);
        });
    }

    /** 見えない鉈が落ちてくる筋 */
    private static void furu(FxContext c, Vec3 at, Vec3 n, int no) {
        Vec3 hit = at.add(n.scale(0.86)).add(0, 1.75 - 0.15 * no, 0);
        FxStyle edge = FxStyle.tile("wind").uvA(1, 1).calm(0.5F).ramp(HA).glow(0.75F).bloom(0.55F).soft(0).edge(0.15F, 0.45F).edgeSoft(0.5F);
        c.draw(6, (d, t, age) -> {
            float head = CoreCurve.clamp((age + 0.6F) / 2.2F), tail = CoreCurve.clamp((age - 1.2F) / 3.6F);
            if (head <= tail) return;
            FxPath p = new FxPath();
            for (int j = 0; j <= 10; j++) {
                float u = Mth.lerp(j / 10F, tail, head), a = (1 - u) * 1.9F;
                Vec3 q = hit.add(n.scale(1.5 * Mth.sin(a))).add(0, 1.5 * (1 - Mth.cos(a)) + 0.9 * (1 - u), 0);
                p.add(q, 0.30F * Mth.sin(j / 10F * Mth.PI * 0.9F + 0.15F));
            }
            d.ribbon(edge.alpha(1 - 0.5F * t), p);
        });
    }

    /** 刃が木肌に入る。割れ目に光が走り、木っ端が飛び、音の輪が年輪のように広がる */
    private static void katsu(FxContext c, Vec3 at, Vec3 n, int no) {
        Vec3 hit = at.add(n.scale(0.9)).add(0, 1.6 - 0.15 * no, 0), s = n.cross(UP);
        FxStyle star = FxStyle.spokes(10, 0.05F, 0.75F).ramp(HA).glow(0.8F).bloom(0.6F).soft(0), seam = FxStyle.tile("flow").uvA(1, 1).calm(0.7F).ramp(HA).glow(0.9F).bloom(0.7F).soft(0).edge(0.2F, 0.4F).edgeSoft(0.6F);
        float turn = c.rand(0, 360);
        c.draw(4, (d, t, age) -> d.push().at(hit.add(n.scale(0.06))).face(n).rotZ(turn).quad(star.alpha(1 - t * t), 0.9F + 0.5F * t, 0.9F + 0.5F * t).pop());
        // 割れ目: 打ち込んだ所から上下へ
        c.draw(7, (d, t, age) -> {
            float k = CoreCurve.out((age + 0.8F) / 3), w = 0.09F * (1 - t);
            for (int z = -1; z <= 1; z += 2) {
                FxPath p = new FxPath();
                Vec3 from = hit.add(s.scale(0.62 * z)).add(n.scale(-0.12));
                for (int j = 0; j <= 8; j++) {
                    float u = j / 8F * 2 - 1;
                    p.add(from.add(s.scale(0.05 * Mth.sin(j * 2.7F + z))).add(0, (u > 0 ? 1.0 : 1.4) * u * k, 0), w * (1 - u * u) + 0.004F);
                }
                d.ribbon(seam, p);
            }
        });
        FxStyle[] ring = wa(3, 0.035F);
        c.draw(9, (d, t, age) -> nenrin(d, ring, hit.add(n.scale(0.1)), n, 0.5F + 1.7F * CoreCurve.out(t), 0.25F + 0.75F * t, 0.75F * (1 - t), turn));
        koppa(c, hit, n.add(0, 0.35, 0), 46, 14, 0.34F);
        c.light(4, 0xFFE2A8, 1.6F, 5);
        FxScreen.shake(0.26F, 5, at, 14);
    }

    // ------------------------------------------------------------ 戦う

    private static void naguru(FxContext c) {
        Vec3 p = c.pos, f = flat(c.dir);
        boolean hit = c.param(0, 0) > 0;
        float side = c.param(1, 1), turn = c.rand(0, 360);
        FxStyle[] ring = wa(4, 0.05F);
        FxStyle wind = FxStyle.tile("wind").uvA(1, 1).calm(0.4F).ramp(KIHADA).glow(0.2F).bloom(0.1F).soft(0.2F).edge(0.2F, 0.4F).edgeSoft(0.6F);
        Vec3 s = f.cross(UP);
        // 拳の筋
        c.draw(5, (d, t, age) -> {
            FxPath q = new FxPath();
            for (int j = 0; j <= 8; j++) {
                float u = j / 8F;
                q.add(p.subtract(f.scale(1.5 * (1 - u))).add(s.scale(side * 0.55 * (1 - u) * (1 - u) + 0.1 * side)).add(0, 0.12 * (1 - u), 0), 0.30F * Mth.sin(u * Mth.PI * 0.8F) * (1 - 0.6F * t));
            }
            d.ribbon(wind.alpha(0.7F * (1 - t)), q);
        });
        if (!hit) return;
        // 年輪の判を捺したような当たり
        c.draw(10, (d, t, age) -> nenrin(d, ring, p.add(f.scale(0.25)), f, 0.55F + 0.85F * CoreCurve.out(t * 1.6F), CoreCurve.smooth(t * 1.4F - 0.4F), 1, turn));
        koppa(c, p, f.add(0, 0.2, 0), 50, 9, 0.30F);
        c.emit("wind_streak").ramp(KIHADA).glow(0.2F).alpha(0.6F, Curve.BELL).at(p).sphere(0.4F).dir(f, 26).speed(0.3F, 0.6F).life(5, 9).size(0.25F, 0.5F).streak(2).burst(6);
        FxScreen.shake(0.22F, 5, p, 12);
    }

    private static void furu(FxContext c) {
        Vec3 at = c.pos;
        FxGround g = c.ground(5);
        float yaw = c.rand(0, 360);
        FxStyle[] ring = wa(5, 0.05F);
        c.draw(26, (d, t, age) -> {
            float k = CoreCurve.out(age / 5F), gone = CoreCurve.smooth((age - 12) / 14F);
            for (int i = 0; i < ring.length; i++) d.decal(ring[i].erode(Mth.clamp(gone * 1.4F - 0.08F * i, 0, 1)), at.add(0.06 * Mth.sin(i * 2F), 0, 0.05 * i), 2.7F * k * (i + 1F + 0.2F * Mth.sin(i * 2.1F)) / ring.length, yaw, 1.4F);
        });
        FxStyle dust = FxStyle.tile("smoke", "noise").uvA(8, 0.8F).uvB(11, 1).warp(0.3F).ramp(Te.DUST).matte().alpha(0.8F).edgeSoft(0.4F);
        c.draw(13, (d, t, k) -> d.groundRing(dust.erode(0.32F + 0.68F * t), at, 0.4F + 2.2F * CoreCurve.out(t), 1.0F + 2.9F * CoreCurve.out(t), 0.75F * (1 - t) + 0.05F, g));
        Te.burst(c, at, 1.4F, 9);
        koppa(c, at.add(0, 0.3, 0), UP, 60, 8, 0.28F);
        FxScreen.shake(0.42F, 7, at, 16);
    }

    /** 両手のあいだに、年輪がひらいて盾になる */
    private static void tate(FxContext c) {
        if (!(c.entity() instanceof LivingEntity m)) return;
        FxStyle[] ring = wa(6, 0.028F);
        FxStyle board = FxStyle.tile("noise", "flow").uvA(1, 5).uvB(2, 7).calm(0.4F).ramp(KIHADA).glow(0.10F).lit(0.4F).soft(0.2F).edge(0.55F, 0.5F).edgeSoft(0.4F);
        c.draw(42, (d, t, age) -> {
            if (!m.isAlive()) return;
            Vec3 f = Vec3.directionFromRotation(0, m.yBodyRot), at = m.getPosition(d.partial()).add(f.scale(1.05)).add(0, 1.25, 0);
            float open = CoreCurve.back((age - 1) / 5F), gone = CoreCurve.smooth((age - 34) / 8F), beat = 1 + 0.02F * Mth.sin(age * 0.9F);
            nenrin(d, ring, at, f, 1.75F * open * beat, gone, 0.85F, age * 0.8F);
            nenrin(d, ring, at.subtract(f.scale(0.12)), f.scale(-1), 1.75F * open * beat, gone, 0.6F, -age * 0.8F);
            // 縁を締める樹皮の輪
            d.push().at(at).face(f).rotX(90).ring(board.erode(0.25F + 0.75F * gone).alpha(0.8F), 1.55F * open, 1.86F * open).pop();
        });
        Te.burst(c, m.position(), 1.2F, 5);
        Te.leaves(c, "leaf_1", Te.AO).at(m.position().add(0, 1.3, 0)).sphere(1.0F).outward().speed(0.10F, 0.24F).life(18, 34).size(0.07F, 0.13F).burst(10);
        FxScreen.shake(0.24F, 5, m.position(), 12);
    }

    private static void kezure(FxContext c) {
        if (c.entity() == null) return;
        int n = (int) c.param(0, 1);
        Vec3 f = flat(c.dir), s = f.cross(UP), at = c.entity().position().add(0, n <= 2 ? 1.75 : 1.2, 0).add(n == 1 ? s.scale(0.5) : n == 2 ? s.scale(-0.5) : f.scale(-0.4)), way = n == 1 ? s : n == 2 ? s.scale(-1) : f.scale(-1);
        koppa(c, at, way.add(0, 0.6, 0), 50, 18, 0.30F);
        c.emit("smoke_poof").ramp(KIHADA).matte().lit(0.4F).soft(0.5F).at(at).sphere(0.3F).outward().speed(0.03F, 0.10F).drag(0.88F).life(10, 18).size(0.2F, 0.4F).burst(4);
    }

    private static void ashi(FxContext c) {
        boolean big = c.param(0, 0) > 1;
        Te.burst(c, c.pos, big ? 1.3F : 0.45F, big ? 5 : 0);
        if (!big) NkSounds.play(c.level, c.pos, "mokuton.mokujin.ashi", 0.7F, c.rand(0.92F, 1.08F));
        else Te.leaves(c, "leaf_1", Te.AO).at(c.pos.add(0, 0.6, 0)).sphere(0.6F).upward(40).speed(0.10F, 0.24F).life(20, 36).size(0.07F, 0.13F).burst(10);
    }

    // ------------------------------------------------------------ 根を張る

    private static FxStyle ki() {
        return FxStyle.tile("flow", "noise").uvA(5, 1).uvB(8, 2).calm(0.35F).ramp(Te.KI).glow(0.02F).lit(0.75F).soft(0).solid(true);
    }

    /** 足もとから根が這い、やがて像ごと土へ沈んで、若草が残る */
    private static void ne(FxContext c) {
        Vec3 at = c.pos;
        Entity me = c.entity();
        FxStyle root = ki();
        int seed = c.random.nextInt(100);
        FxPath p = new FxPath();
        c.draw(Mokuzou.NE + 16, (d, t, age) -> {
            float gone = CoreCurve.smooth((age - 66) / 26F);
            for (int i = 0; i < 9; i++) {
                float h = Te.hash(seed + i * 5), a = (i + 0.6F * h) * Mth.TWO_PI / 9, far = 1.9F + 1.8F * Te.hash(seed + i * 9 + 2), grown = CoreCurve.out((age - 3 - 2 * h) / 10F), curl = (i % 2 == 0 ? 1 : -1) * (0.4F + 0.5F * h);
                if (grown <= 0.02F) continue;
                p.clear();
                for (int j = 0; j <= 14; j++) {
                    float u = j / 14F * grown, r = 0.35F + far * u, an = a + curl * u * u + 0.10F * Mth.sin(u * 13 + i);
                    double x = at.x + Mth.cos(an) * r, z = at.z + Mth.sin(an) * r, y = Te.ground(c.level, new Vec3(x, at.y + 1.2, z), at.y);
                    p.add(x, y + 0.02 + 0.42 * (1 - u) * (1 - u) * (1 - u) + 0.05 * Mth.sin(u * 17 + i * 2) - 0.12 * gone, z, (0.16F * (1 - 0.85F * u) + 0.012F) * Mth.clamp((grown - u) * 8 + 0.2F, 0, 1), 1);
                }
                d.tube(root.erode(gone), p, 6);
            }
        });
        Te.burst(c, at, 1.4F, 7);
        // 双葉がひらく
        c.after(17, () -> {
            Vec3 top = me == null ? at.add(0, 2.4, 0) : me.position().add(0, 2.3, 0);
            c.emit(FxStyle.glow()).ramp(Te.WAKABA).glow(0.8F).bloom(0.5F).at(top).sphere(0.35F, 0.7F).outward().speed(0.02F, 0.06F).lift(0.02F).drag(0.93F).life(14, 28).size(0.02F, 0.045F).burst(14);
            NkSounds.play(c.level, top, "mokuton.mokujin.futaba", 1.1F, 1);
        });
        // 土へ還る
        c.after(62, () -> {
            Te.burst(c, at, 1.2F, 4);
            for (int j = 0; j < 4; j++) {
                int i = j;
                c.after(4 * i, () -> {
                    Te.leaves(c, i % 2 == 0 ? "leaf_1" : "leaf_2", Te.AO).at(at.add(0, 1.6 - 0.4 * i, 0)).sphere(0.6F).upward(50).speed(0.06F, 0.16F).life(28, 50).size(0.08F, 0.15F).burst(7);
                    koppa(c, at.add(0, 0.3, 0), UP, 60, 3, 0.14F);
                });
            }
        });
        for (int i = 0; i < 5; i++) {
            float a = i * 1.26F + seed, r = 0.7F + 1.1F * Te.hash(seed + i);
            Vec3 q = at.add(Mth.cos(a) * r, 0, Mth.sin(a) * r), g = new Vec3(q.x, Te.ground(c.level, q.add(0, 1.2, 0), at.y), q.z);
            c.draw(68 + 3 * i, 60, (d, t, age) -> Te.sprout(d, g, CoreCurve.back(age / 8F), age, 0.32F, 1 - CoreCurve.smooth((age - 46) / 14F)));
        }
    }

    /** 像の足もとから走ってきた根が、足首から腰へ巻きつく */
    private static void nemaki(FxContext c) {
        if (!(c.entity() instanceof LivingEntity foe)) return;
        Vec3 from = c.target;
        FxStyle root = ki();
        FxPath p = new FxPath();
        int seed = c.random.nextInt(100);
        float wide = foe.getBbWidth() * 0.5F + 0.12F, high = Math.min(1.2F, foe.getBbHeight() * 0.62F);
        c.draw(Mokuzou.SHIBARU + 12, (d, t, age) -> {
            if (!foe.isAlive() && age < Mokuzou.SHIBARU) return;
            Vec3 b = foe.getPosition(d.partial()), way = b.subtract(from), dir = flat(way), s = dir.cross(UP);
            double len = Math.max(0.2, way.horizontalDistance() - wide);
            float gone = CoreCurve.smooth((age - Mokuzou.SHIBARU + 4) / 14F);
            for (int i = 0; i < 3; i++) {
                float grown = CoreCurve.out((age + 1 - i * 0.7F) / 6F), h = Te.hash(seed + i * 7), sg = i % 2 == 0 ? 1 : -1;
                if (grown <= 0.02F) continue;
                p.clear();
                for (int j = 0; j <= 26; j++) {
                    float u = j / 26F * grown;
                    double x, y, z;
                    if (u < 0.45F) {
                        float k = u / 0.45F;
                        Vec3 q = from.add(dir.scale(0.3 + (len - 0.3) * k)).add(s.scale(sg * (0.10 + 0.35 * h) * Mth.sin(k * Mth.PI) + 0.08 * Mth.sin(k * 19 + i) + sg * wide * 0.3 * k));
                        x = q.x;
                        z = q.z;
                        y = Te.ground(c.level, new Vec3(x, Math.max(from.y, b.y) + 1.2, z), Mth.lerp(k, from.y, b.y)) + 0.05 + 0.05 * Mth.sin(k * 15 + i * 2);
                    } else {
                        float k = (u - 0.45F) / 0.55F, a = (float) Math.atan2(-dir.z, -dir.x) + sg * (0.3F + k * (6.2F + 2 * h)), r = wide * (1 - 0.12F * k);
                        x = b.x + Mth.cos(a) * r;
                        z = b.z + Mth.sin(a) * r;
                        y = b.y + 0.05 + (high - 0.12 * i) * k;
                    }
                    p.add(x, y, z, (0.085F * (1 - 0.72F * u) + 0.010F) * Mth.clamp((grown - u) * 10 + 0.2F, 0, 1), 1);
                }
                d.tube(root.erode(gone), p, 6);
            }
        });
        Te.burst(c, foe.position(), 0.7F, 2);
    }
}
