package dev.kiso.ninkai.client.jutsu.doton;

import dev.kiso.ninkai.client.fx.Curve;
import dev.kiso.ninkai.client.fx.FxContext;
import dev.kiso.ninkai.client.fx.FxDraw;
import dev.kiso.ninkai.client.fx.FxGround;
import dev.kiso.ninkai.client.fx.FxRamp;
import dev.kiso.ninkai.client.fx.FxRegistry;
import dev.kiso.ninkai.client.fx.FxScreen;
import dev.kiso.ninkai.client.fx.FxStyle;
import dev.kiso.ninkai.client.jutsu.CoreCurve;
import dev.kiso.ninkai.jutsu.pack.doton.Tsuchikabe;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

/**
 * 土遁・土壁の見た目。壁そのものは本物のブロックで、ここは彫刻と土煙を受け持つ。
 * 題: 鬼瓦を掲げた築地塀。角のある鬼の顔と、丸瓦の並ぶ屋根。
 * 流れ: 地面に一文字の亀裂が走り小石が踊る(2) → 真ん中から両端へ壁がせり上がる(6) → 鬼の口が土煙を吼える → 12秒そびえる → 顔が割れ落ち、瓦が崩れて土に還る。
 * 見せ場: 土煙を割って鬼の角と目が現れる1枚。
 */
final class TsuchikabeFx {
    private static final Vec3 UP = new Vec3(0, 1, 0);
    private static final int N = Tsuchikabe.HALF, H = Tsuchikabe.HEIGHT, END = Tsuchikabe.STAY + Tsuchikabe.DELAY + 60;
    /** 鬼の眼の底で燃える黄土の火 */
    private static final FxRamp EYE = FxRamp.stops(0F, 0x2A0E02, 0.35F, 0xA8480A, 0.65F, 0xF2A02A, 0.88F, 0xFFE08A, 1F, 0xFFF8DC);
    private static final float FACE = 1.06F;
    /** 鬼瓦のうち素焼きの肌を見せる部品（眉・瞼・頬・鼻・唇）。角・牙・宝珠・地板は灰の釉薬のまま */
    private static final int BARE = 0x5dcb8;

    private TsuchikabeFx() {}

    static void register() {
        FxRegistry.register("doton/tsuchikabe/wall", TsuchikabeFx::wall);
    }

    /** 本物のブロックのせり上がりと同じ緩急（少し行き過ぎて戻る） */
    private static float out(float age, int i) {
        float k = Mth.clamp((age - Tsuchikabe.DELAY - (int) (Math.abs(i) * Tsuchikabe.STAGGER)) / Tsuchikabe.RISE, 0, 1), u = k - 1;
        return 1 + u * u * (2.5F * u + 1.5F);
    }

    private static void wall(FxContext c) {
        Vec3 f = c.dir.normalize(), side = new Vec3(-f.z, 0, f.x);
        BlockState stone = IwayariFx.stone(c, c.pos);
        FxStyle skin = RockMesh.skin(stone, c.pos), soil = RockMesh.skin(RockMesh.soil(c, c.pos), c.pos);
        // 石の肌の時だけ、焼き締めた土の赤茶をのせる（氷や砂岩はその色のまま）
        FxStyle bare = stone.is(net.minecraft.world.level.block.Blocks.STONE) ? skin.copy().tint(0xFFC49C) : skin;
        FxRamp dust = c.dustRamp(c.pos), chip = FxRamp.from(stone.getMapColor(c.level, BlockPos.containing(c.pos)).col);
        FxGround g = c.ground(7);
        int seed = c.raw.seed(), start = Tsuchikabe.DELAY + Tsuchikabe.RISE + 6;
        RockMesh oni = RockMesh.of("onigawara"), roof = RockMesh.of("munagawara"), post = RockMesh.of("hashira"), base = RockMesh.of("ishizue");
        // 崩れ始めた時刻。0..6=屋根 7,8=表と裏の顔。支えのブロックが消えた所から落ちる
        float[] fell = new float[2 * N + 3];
        java.util.Arrays.fill(fell, -1);
        c.every(END, age -> {
            if (age < start) return;
            for (int i = -N; i <= N; i++) if (fell[i + N] < 0 && open(c, c.pos.add(side.scale(i)).add(0, H - 0.5, 0))) {
                fell[i + N] = age;
                crumble(c, c.pos.add(side.scale(i)).add(0, H, 0), dust, chip, stone, 1);
            }
            if (open(c, c.pos.add(0, 1.5, 0)) || open(c, c.pos.add(0, 2.5, 0))) for (int k = 0; k < 2; k++) if (fell[2 * N + 1 + k] < 0) {
                fell[2 * N + 1 + k] = age;
                crumble(c, c.pos.add(f.scale(k == 0 ? 0.9 : -0.9)).add(0, 1.6, 0), dust, chip, stone, 4);
            }
        });
        c.draw(END, (d, t, age) -> {
            float tremble = age > Tsuchikabe.STAY - 14 && age < Tsuchikabe.STAY + 10 ? 0.018F * Mth.sin(age * 8.5F) : 0;
            for (int i = -N; i <= N; i++) {
                float up = out(age, i), gone = fell[i + N];
                if (up <= 0.02F) continue;
                d.at(c.pos.add(side.scale(i + tremble)).add(0, H * up, 0)).face(f).litFrom(c.pos.add(side.scale(i)).add(0, H + 1, 0));
                if (gone < 0) roof.draw(d, skin);
                else roof.shatter(d, skin, age - gone, 34, Vec3.ZERO, 0.10F, new Vec3(0, -1, 0), seed + i);
            }
            float up = out(age, 0);
            if (up > 0.02F) for (int k = 0; k < 2; k++) {
                Vec3 n = k == 0 ? f : f.scale(-1);
                float gone = fell[2 * N + 1 + k];
                d.at(c.pos.add(n.scale(0.50)).add(side.scale(tremble)).add(0, H * (up - 1) + 0.02, 0)).face(n).litFrom(c.pos.add(n.scale(1.6)).add(0, 1.2, 0)).scale(FACE);
                if (gone < 0) oni.draw(d, skin, bare, BARE);
                else oni.shatter(d, skin, age - gone, 40, new Vec3(0, 0.02, 0.09), 0.09F, new Vec3(0, -1, 0), seed + k * 50);
            }
            // 両端の石柱と、裾の石積み
            for (int k = -1; k <= 1; k += 2) for (int i = -N; i <= N; i++) {
                float rise = out(age, i), gone = fell[i + N];
                if (Math.abs(i) < 2 || rise <= 0.02F) continue;
                Vec3 n = f.scale(k), at = c.pos.add(side.scale(i + tremble)).add(n.scale(0.5)).add(0, H * (rise - 1), 0), lit = c.pos.add(side.scale(i)).add(n.scale(1.4)).add(0, 1.2, 0);
                d.at(at).face(n).litFrom(lit);
                if (gone < 0) base.draw(d, skin);
                else base.shatter(d, skin, age - gone, 30, new Vec3(0, 0, 0.05), 0.06F, new Vec3(0, -1, 0), seed + i * 9 + k);
                if (Math.abs(i) < N) continue;
                d.at(at.add(side.scale(i > 0 ? 0.22 : -0.22))).face(n).litFrom(lit);
                if (gone < 0) post.draw(d, skin);
                else post.shatter(d, skin, age - gone, 36, new Vec3(0, 0, 0.07), 0.07F, new Vec3(0, -1, 0), seed + i * 5 + k);
            }
            // 根元でめくれ上がった土の板
            for (int i = 0; i < 18; i++) {
                float u = (i % 9 - 4) * 0.82F + 0.3F * (RockMesh.hash(seed + i) - 0.5F), h = RockMesh.hash(seed + i + 60);
                int k = i < 9 ? 1 : -1;
                float gone = fell[Mth.clamp(Math.round(u), -N, N) + N];
                float lift = CoreCurve.back((age - Tsuchikabe.DELAY - Math.abs(u) * 0.7F) / 4F) * (gone < 0 ? 1 : 1 - CoreCurve.in((age - gone) / 12F));
                if (lift <= 0.02F) continue;
                Vec3 at = c.pos.add(side.scale(u)).add(f.scale(k * (0.62 + 0.14 * h)));
                d.at(at.x, g.height(at.x, at.z) - 0.08, at.z).litFrom(at.add(f.scale(k * 0.8)).add(0, 0.7, 0)).face(f.scale(k)).rotY((h - 0.5F) * 50).rotX(26 + 26 * h).scale(0.55F + 0.25F * h, (0.40F + 0.42F * h) * lift, 0.7F);
                RockMesh.of("ita_" + (1 + i % 3)).draw(d, soil);
            }
            eyes(d, c, f, age, up, fell[2 * N + 1]);
        });
        dustUp(c, f, side, dust, chip, stone, g);
        c.after(9, () -> roar(c, f, dust));
        // 崩れる少し前から砂がこぼれて知らせる
        c.after(Tsuchikabe.STAY - 26, () -> c.every(26, age -> {
            if (!open(c, c.pos.add(0, 2.5, 0))) c.emit("sand_grain").ramp(dust).matte().at(c.pos.add(side.scale(c.rand(-3.4F, 3.4F))).add(0, 3.9, 0).add(f.scale(c.random.nextBoolean() ? 0.8 : -0.8))).sphere(0.12F).speed(0, 0.02F).gravity(0.03F).life(14, 24).size(0.03F, 0.06F).burst(4);
        }));
    }

    private static boolean open(FxContext c, Vec3 at) {
        BlockPos p = BlockPos.containing(at);
        return c.level.getBlockState(p).getCollisionShape(c.level, p).isEmpty();
    }

    private static void eyes(FxDraw d, FxContext c, Vec3 f, float age, float up, float gone) {
        if (up < 0.5F || gone >= 0) return;
        // 現れた時に燃え、吼える時に最も強く、あとは熾火になる
        float flare = CoreCurve.clamp((age - 5) / 3) * (1 - 0.74F * CoreCurve.smooth((age - 16) / 26F)), pulse = 0.92F + 0.08F * Mth.sin(age * 0.21F);
        FxStyle glow = FxStyle.glow().ramp(EYE).heat(0.95F).glow(0.8F).bloom(0.8F).soft(0).bias(0.05F).alpha(flare * pulse), core = FxStyle.disc().ramp(EYE).heat(0.82F).glow(0.25F).bloom(0.35F).soft(0).alpha(Math.min(1, flare * 1.5F)), slit = FxStyle.disc().ramp(FxRamp.INK).glow(0).bloom(0).soft(0).alpha(Math.min(1, flare * 3));
        for (int k = 0; k < 2; k++) {
            Vec3 n = k == 0 ? f : f.scale(-1);
            for (int e = -1; e <= 1; e += 2) {
                d.at(c.pos.add(n.scale(0.50)).add(0, H * (up - 1), 0)).face(n).scale(FACE);
                Vec3 p = d.toWorld(0.53F * e, 1.56F, 0.835F);
                d.at(p).face(n).quad(core, 0.155F, 0.155F);
                d.at(p.add(n.scale(0.012))).face(n).quad(slit, 0.050F, 0.155F);
                d.billboard(glow.alpha(0.42F * flare * pulse), p.add(n.scale(0.05)), 0.42F, 0);
            }
        }
        d.light(c.pos.add(f.scale(1.9)).add(0, 1.7, 0), 4.5F, 0xFFA040, 0.8F * flare);
    }

    // ------------------------------------------------------------ 立ち上がりの土煙

    private static void dustUp(FxContext c, Vec3 f, Vec3 side, FxRamp dust, FxRamp chip, BlockState stone, FxGround g) {
        // 予兆: 一文字に走る亀裂と踊る小石
        FxStyle crack = FxStyle.sprite("rock_crack_1").ramp(FxRamp.INK).glow(0).bloom(0).lit(1).alpha(0.9F);
        for (int i = -N; i <= N; i += 2) {
            Vec3 at = c.pos.add(side.scale(i));
            float yaw = c.rand(0, 360), late = Math.abs(i) * 0.6F;
            c.draw(END - 20, (d, t, age) -> {
                if (age > late) d.decal(crack.frameAt(Math.min(0.99F, (age - late) / 3F)).erode(CoreCurve.smooth((t - 0.9F) / 0.1F)), at, 1.9F, yaw, 2.0F);
            });
        }
        for (int i = -N; i <= N; i++) {
            Vec3 col = c.pos.add(side.scale(i));
            Vec3 at = new Vec3(col.x, g.height(col.x, col.z), col.z);
            int wait = Tsuchikabe.DELAY + (int) (Math.abs(i) * Tsuchikabe.STAGGER);
            c.emit("rock_pebble").ramp(chip).matte().at(at.add(0, 0.06, 0)).ring(0.7F, 0.3F).upward(12).speed(0.10F, 0.20F).gravity(0.045F).bounce(0.5F).life(14, 24).size(0.03F, 0.07F).playSpeed().randomStart().burst(4);
            boolean mid = Math.abs(i) < 2;
            c.after(wait, () -> {
                for (int k = -1; k <= 1; k += 2) {
                    Vec3 n = f.scale(k), p = at.add(n.scale(0.75)).add(0, 0.25, 0);
                    // 根元から外へ巻く大きな塊、壁に沿って引きずられる塊
                    c.emit("smoke_billow").ramp(dust).matte().soft(0.7F).at(p).sphere(0.35F).dir(n.add(0, 0.35, 0), 28).speed(0.10F, 0.24F).drag(0.84F).life(20, 36).size(0.55F, 1.15F).sizeCurve(Curve.of(0, 0.45F, 0.4F, 1, 1, 1.25F)).erode(Curve.of(0, 0, 0.5F, 0.12F, 1, 1)).rotation(-50, 50).burst(2);
                    c.emit("smoke_poof_b").ramp(dust).matte().soft(0.5F).at(p).sphere(0.3F).upward(20).speed(0.18F, 0.42F).drag(0.84F).life(14, 26).size(0.35F, 0.75F).rotation(-40, 40).burst(mid ? 1 : 2);
                }
                c.emit("rock_pebble").ramp(chip).matte().at(at.add(0, 0.3, 0)).ring(0.7F, 0.3F).upward(40).speed(0.2F, 0.5F).gravity(0.045F).drag(0.98F).bounce(0.4F).life(18, 36).size(0.04F, 0.09F).playSpeed().randomStart().burst(4);
                c.debris(at.add(0, 0.4, 0).add(f.scale(0.7)), UP, 0.8F, 0.34F, 2, 0.20F);
                c.debris(at.add(0, 0.4, 0).add(f.scale(-0.7)), UP, 0.8F, 0.30F, 1, 0.18F);
            });
        }
        // 上がり切った時、屋根から砂が流れ落ちる
        c.after(Tsuchikabe.DELAY + Tsuchikabe.RISE, () -> {
            FxScreen.shake(0.42F, 8, c.pos, 16);
            c.every(16, age -> {
                for (int k = 0; k < 2; k++) c.emit("sand_grain").ramp(dust).matte().at(c.pos.add(side.scale(c.rand(-3.5F, 3.5F))).add(f.scale(c.random.nextBoolean() ? 0.95 : -0.95)).add(0, H, 0)).sphere(0.08F).speed(0, 0.02F).gravity(0.03F).life(12, 22).size(0.03F, 0.055F).burst(age < 9 ? 3 : 1);
            });
        });
    }

    /** 鬼の口から土煙の息が吹き出し、地面を這って広がる */
    private static void roar(FxContext c, Vec3 f, FxRamp dust) {
        Vec3 mouth = c.pos.add(f.scale(1.35)).add(0, 0.62, 0);
        // 声の輪: 口から順に押し出される、ちぎれた細い土の輪
        FxStyle breath = FxStyle.tile("smoke", "noise").uvA(5, 1).uvB(3, 1).scrollA(0.03F, 0).ramp(dust).matte().calm(0.55F).edge(0, 0.46F).edgeSoft(0.25F).soft(0.4F);
        for (int i = 0; i < 3; i++) {
            float late = i * 1.8F, wide = 1 + 0.25F * i, turn = i * 70;
            c.draw(13, (d, t, age) -> {
                float a = age - late;
                if (a <= 0) return;
                float k = CoreCurve.out(a / 9F), r = (0.35F + 0.95F * k) * wide;
                d.at(mouth.add(f.scale(0.15 + 2.6 * k)).add(0, 0.40 * k, 0)).standOn(f).rotY(turn).ring(breath.erode(0.15F + 0.85F * CoreCurve.smooth(a / 9.5F)).alpha(0.85F), r * 0.76F, r);
            });
        }
        // 息の本流は地面を這って、前へ三筋に分かれて転がっていく
        for (int i = -1; i <= 1; i++) {
            Vec3 way = f.yRot(i * 0.42F);
            c.emit("smoke_billow").ramp(dust).matte().soft(0.6F).at(c.pos.add(f.scale(1.5)).add(0, 0.35, 0)).sphere(0.25F).dir(way, 9).speed(0.22F, 0.66F).drag(0.88F).life(20, 36).size(0.35F, 0.85F).sizeCurve(Curve.of(0, 0.35F, 0.4F, 1, 1, 1.35F)).erode(Curve.of(0, 0, 0.45F, 0.15F, 1, 1)).rotation(-40, 40).burst(5);
        }
        c.emit("smoke_billow").ramp(dust).matte().soft(0.6F).at(mouth).sphere(0.25F).dir(f, 24).speed(0.26F, 0.62F).drag(0.86F).life(18, 32).size(0.40F, 1.0F).sizeCurve(Curve.of(0, 0.35F, 0.4F, 1, 1, 1.35F)).erode(Curve.of(0, 0, 0.5F, 0.15F, 1, 1)).rotation(-40, 40).burst(6);
        c.emit("rock_pebble").ramp(dust).matte().at(mouth).sphere(0.2F).dir(f, 20).speed(0.4F, 0.8F).gravity(0.035F).drag(0.96F).bounce(0.4F).life(16, 28).size(0.03F, 0.06F).playSpeed().randomStart().burst(10);
        c.draw(9, (d, t, age) -> d.warpRing(mouth.add(f.scale(0.6 + 1.6 * t)), 3.0F, t, 0.22F, 0.8F * (1 - t)));
        FxScreen.shake(0.25F, 8, c.pos, 12);
    }

    private static void crumble(FxContext c, Vec3 at, FxRamp dust, FxRamp chip, BlockState stone, int n) {
        c.emit("smoke_poof_b").ramp(dust).matte().soft(0.5F).at(at).sphere(0.5F).speed(0.02F, 0.10F).drag(0.86F).gravity(0.004F).life(18, 34).size(0.45F, 0.95F).rotation(-40, 40).burst(1 + n);
        c.emit("rock_pebble").ramp(chip).matte().at(at).sphere(0.5F).upward(70).speed(0.05F, 0.2F).gravity(0.045F).bounce(0.4F).life(18, 34).size(0.04F, 0.09F).playSpeed().randomStart().burst(3 * n);
        c.after(9, () -> {
            Vec3 foot = new Vec3(at.x, c.pos.y + 0.25, at.z);
            c.emit("smoke_billow").ramp(dust).matte().soft(0.7F).at(foot).ring(0.6F, 0.3F).outward().speed(0.05F, 0.16F).drag(0.86F).life(22, 40).size(0.5F, 1.05F).sizeCurve(Curve.of(0, 0.45F, 0.4F, 1, 1, 1.25F)).erode(Curve.of(0, 0, 0.5F, 0.15F, 1, 1)).rotation(-40, 40).burst(1 + n / 2);
        });
        if (n > 1) FxScreen.shake(0.2F, 8, c.pos, 12);
    }
}
