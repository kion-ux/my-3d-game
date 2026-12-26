package dev.kiso.ninkai.client.keshin;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.kiso.ninkai.client.camera.CutList;
import dev.kiso.ninkai.client.fx.Curve;
import dev.kiso.ninkai.client.fx.FxContext;
import dev.kiso.ninkai.client.fx.FxDraw;
import dev.kiso.ninkai.client.fx.FxEngine;
import dev.kiso.ninkai.client.fx.FxGround;
import dev.kiso.ninkai.client.fx.FxNode;
import dev.kiso.ninkai.client.fx.FxRamp;
import dev.kiso.ninkai.client.fx.FxScreen;
import dev.kiso.ninkai.client.fx.FxStyle;
import dev.kiso.ninkai.client.fx.stage.Kage;
import dev.kiso.ninkai.client.fx.stage.Sakuga;
import dev.kiso.ninkai.client.fx.stage.SkyTone;
import dev.kiso.ninkai.client.fx.stage.Stage;
import dev.kiso.ninkai.client.jutsu.CoreCurve;
import dev.kiso.ninkai.jutsu.JutsuRank;
import dev.kiso.ninkai.keshin.Keshin;
import dev.kiso.ninkai.keshin.KeshinLogic;
import dev.kiso.ninkai.sound.NkSounds;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

/**
 * 緋扇の舞納め「焔屏風」。金の六曲屏風が敵の後ろへ立ち、二枚の壁になって打ち合わさる。
 * <pre>
 *   0 扇を畳んで伏せる   14 畳まれた屏風が地から立つ   18 扇が開き、屏風が広がる   36 屏風の内から見る
 *  38 両の翼が閉じ始める  46 打ち合わさる（影絵 → 版画）  58 屏風が焼け落ち、火柱が空を割る   66 衣が落ちる   92 終わり
 * </pre>
 */
final class Byoubu extends FxNode {
    private static final int RISE = 12, OPEN = 18, SHUT = 38, HIT = KeshinLogic.MAI_HIT, BURN = 58, END = 84;
    /** 一枚の幅と高さ、蝶番の背が敵から離れる距離 */
    private static final float WIDE = 3.7F, TALL = 11.2F, BACK = 5.6F;
    private static final SkyTone SKY = SkyTone.of(0x0E0408, 0x3C0A14, 0xC8401E).glow(0xFFB45A, 0.9F).streak(0xFFC46A, 0.5F).cloud(0.8F, 0x180609, 0xD8481E).land(0xFF9050, 0.45F, 0.20F);
    private static final Kage KAGE = Kage.of(0xF3CF6E, 0x1A0408, 0xD8301A, 2).flip(1);
    private static final FxStyle SEAM = FxStyle.strip().ramp(Honoo.FIRE).glow(1).bloom(1).bias(0.35F);
    private final Vec3 at, dir, side;
    private final FxGround ground;
    private final float yaw;
    private final FxStyle lick, deep;

    private Byoubu(Vec3 at, Vec3 dir, FxGround g) {
        super(END);
        this.at = at;
        this.dir = dir;
        side = new Vec3(-dir.z, 0, dir.x);
        ground = g;
        yaw = (float) (Mth.atan2(dir.x, dir.z));
        lick = Honoo.paint(Honoo.FIRE, 1.4F, 0.8F, 0).scrollA(0.003F, 0.075F).scrollB(-0.004F, 0.11F).edge(0, 0.45F).bias(-0.04F);
        deep = Honoo.paint(Honoo.FIRE_DEEP, 1.1F, 0.7F, 0).scrollA(-0.003F, 0.055F).scrollB(0.004F, 0.08F).edge(0, 0.45F).bias(-0.02F);
    }

    static void play(FxContext c) {
        Vec3 at = c.target, dir = c.dir;
        FxGround g = c.ground(16);
        Byoubu b = FxEngine.add(new Byoubu(at, dir, g));
        Vec3 r = b.side;
        NkSounds.play(c.entity() == null ? Minecraft.getInstance().player : c.entity(), "keshin.hiougi.osame", 1.5F, 1F);
        c.after(HIT, () -> NkSounds.play(Minecraft.getInstance().level, at.add(0, 3, 0), "keshin.hiougi.byoubu", 2.0F, 1F));
        Stage.sky(at, 120, SKY, 12, HIT + 8, 30).glowAt(() -> at.add(dir.scale(40)).add(0, 10, 0));
        Stage.shine(() -> at.add(0, 4, 0), 60, 0xFFA850, 0.7F, OPEN, 40, 24);
        c.after(RISE, () -> b.rising(c));
        c.after(OPEN, () -> b.opened(c));
        c.after(HIT, () -> b.clap(c));
        c.after(BURN, () -> b.burst(c));
        if (!c.mine() || c.entity() == null) return;
        Stage.quiet(KeshinLogic.MAI_TICKS);
        c.after(HIT - 4, () -> Stage.hush(4));
        c.after(HIT - 1, () -> Sakuga.hold(2, 0.03F));
        c.after(HIT + 1, () -> Stage.kage(KAGE, () -> at.add(0, 4, 0)));
        c.after(HIT + 5, () -> Sakuga.look(Sakuga.Look.HANGA, 1, 7, 6, 0x1A0508, 0xFFC45A));
        CutList l = CutList.of((net.minecraft.world.entity.LivingEntity) c.entity(), JutsuRank.S);
        // 伏せた扇の奥で笑う面 → 広がる金屏風 → 屏風の内、閉じてくる壁の間の踊り手 → 打ち合わさった一枚 → 落ちる衣
        l.cut(OPEN - 1).from(l.me(1.6, 0.7, 8.2)).to(l.me(0.4, 0.5, 9.4)).look(l.me(-2.8, 6.0, -1.0)).lookTo(l.me(-3.0, 6.8, -1.0)).roll(-6, -2).fov(0.02F, -0.04F).wipe(Sakuga.Wipe.SUMI, 5, 0xFFB45A);
        l.cut(18).from(CutList.at(at.add(dir.scale(-15)).add(r.scale(11)).add(0, 7.2, 0))).to(CutList.at(at.add(dir.scale(-17)).add(r.scale(8)).add(0, 5.2, 0))).look(CutList.at(at.add(dir.scale(1)).add(0, 3.6, 0))).lookTo(CutList.at(at.add(dir.scale(1)).add(0, 4.8, 0))).roll(4, -1).fov(0.16F, 0.08F).free()
            .wipe(Sakuga.Wipe.YABURE, 6, 0xFFD27A);
        l.cut(HIT - 35).from(CutList.at(at.add(dir.scale(-14)).add(r.scale(4.2)).add(0, 0.9, 0))).to(CutList.at(at.add(dir.scale(-10.4)).add(r.scale(1.8)).add(0, 0.8, 0))).look(CutList.at(at.add(dir.scale(2)).add(0, 4.6, 0))).lookTo(CutList.at(at.add(dir.scale(2)).add(0, 5.6, 0))).roll(-5, 0).fov(0.06F, 0.22F).ease(CutList::linear).free();
        l.cut(BURN + 8 - HIT).from(CutList.at(at.add(dir.scale(-9)).add(r.scale(12.5)).add(0, 1.6, 0))).to(CutList.at(at.add(dir.scale(-11.5)).add(r.scale(14.5)).add(0, 1.2, 0))).look(CutList.at(at.add(0, 5.2, 0))).lookTo(CutList.at(at.add(0, 7.0, 0))).fov(0.10F, 0.20F).roll(-3, 0).free();
        l.cut(20).from(l.me(3.4, 1.0, 8.6)).to(l.me(2.6, 0.8, 9.8)).look(l.me(-2.8, 5.6, -1.2)).lookTo(l.me(-2.8, 3.6, -1.2)).fov(0.06F, 0.10F).roll(3, 0).wipe(Sakuga.Wipe.HARAI, 7, 0xE8501E);
        l.out(12);
        l.gaze(2, 8, () -> at.add(0, 3.5, 0), 0.55F).gaze(OPEN, 5, () -> at.add(dir.scale(4)).add(0, 5, 0), 0.8F, 0, -0.2F).gaze(HIT, 3, () -> at.add(0, 5, 0), 0.9F, 0, 0.35F).gaze(BURN, 6, () -> at.add(0, 10, 0), 0.6F).gaze(70, 9, () -> c.entity().position().add(dir.scale(5)).add(0, 6.2, 0), 0.7F).gaze(84, 10, null, 0);
        l.play();
    }

    // ------------------------------------------------------------ 屏風の形

    /** 背の蝶番から外へ、翼ごとに4つの角（ひと翼3枚）。x=右 z=奥 */
    private final float[][] px = new float[2][4], pz = new float[2][4];

    private void fold(float t) {
        float open = CoreCurve.back(CoreCurve.clamp((t - OPEN + 1) / 7F)), shut = CoreCurve.clamp((t - SHUT) / (HIT - SHUT));
        shut = shut * shut * shut;
        float rebound = t > HIT ? 0.05F * (float) Math.exp(-(t - HIT) * 0.35F) * Math.abs(Mth.sin((t - HIT) * 0.9F)) : 0;
        // 閉じる前に、いったん大きく反って溜める
        float wind = Mth.sin(CoreCurve.clamp((t - 30) / 9F) * Mth.PI) * 0.16F;
        for (int s = 0; s < 2; s++) {
            float x = 0.10F, z = BACK;
            px[s][0] = (s == 0 ? 1 : -1) * x;
            pz[s][0] = z;
            for (int j = 0; j < 3; j++) {
                float zig = Mth.lerp(open, 1.46F, 0.20F) * (1 - shut) * (j % 2 == 0 ? 1 : -1), arc = Mth.lerp(shut, 0.12F + 0.52F * j - wind * (j + 1), Mth.HALF_PI - rebound);
                float b = arc * Mth.clamp(open, 0, 1) + (1 - Mth.clamp(open, 0, 1)) * 0.0F + zig;
                x += Mth.cos(b) * WIDE;
                z -= Mth.sin(b) * WIDE;
                px[s][j + 1] = (s == 0 ? 1 : -1) * Math.max(0.07F, x);
                pz[s][j + 1] = z;
            }
        }
    }

    private float up(float t) {
        return CoreCurve.back(CoreCurve.clamp((t - RISE) / 5F));
    }

    @Override
    protected void solid(PoseStack ps, MultiBufferSource buffers, FxDraw d, float partial) {
        float t = age + partial;
        if (t < RISE) return;
        float burn = CoreCurve.clamp((t - BURN) / 20F);
        if (burn >= 1) return;
        Vec3 cam = Minecraft.getInstance().gameRenderer.getMainCamera().getPosition();
        Nui.Fude f = Nui.fude(buffers, Keshin.HIOUGI, Nui.SCREEN, LevelRenderer.getLightColor(Minecraft.getInstance().level, BlockPos.containing(at.add(0, 5, 0))));
        f.inner = 0.5F + 0.5F * CoreCurve.clamp((t - HIT) / 10F);
        fold(t);
        float up = up(t), jolt = t > HIT && t < HIT + 8 ? 0.10F * Mth.sin(t * 2.6F) * (1 - (t - HIT) / 8F) : 0;
        for (int s = 0; s < 2; s++) {
            for (int j = 0; j < 3; j++) {
                Vec3 a = spot(px[s][j] + jolt, pz[s][j]), b = spot(px[s][j + 1] + jolt, pz[s][j + 1]);
                float y = (float) Math.max(at.y - 3, Math.min(ground.height(a.x, a.z), ground.height(b.x, b.z))) + 0.05F;
                // 絵は6枚で一続き。右の翼は 3..5、左の翼は 2..0
                int n = s == 0 ? 3 + j : 2 - j;
                panel(f, a.subtract(cam), b.subtract(cam), y - (float) cam.y, TALL * up, n, s == 0, burn);
            }
        }
    }

    private Vec3 spot(float x, float z) {
        return at.add(side.scale(x)).add(dir.scale(z));
    }

    /** 一枚。表は敵の側（内）。漆の枠と金の角金具が付く */
    private static void panel(Nui.Fude f, Vec3 a, Vec3 b, float y, float h, int n, boolean right, float burn) {
        float dx = (float) (b.x - a.x), dz = (float) (b.z - a.z), l = Mth.sqrt(dx * dx + dz * dz), ux = dx / l, uz = dz / l;
        // 内向きの法線（右の翼なら、進む向きの左手側）
        float nx = right ? uz : -uz, nz = right ? -ux : ux;
        nx = -nx;
        nz = -nz;
        int rows = 8, cols = 3;
        float th = 0.07F;
        for (int back = 0; back < 2; back++) {
            float o = back == 0 ? th : -th, sx = back == 0 ? nx : -nx, sz = back == 0 ? nz : -nz;
            for (int r = 0; r < rows; r++) {
                for (int c = 0; c < cols; c++) {
                    for (int k = 0; k < 4; k++) {
                        float u = (c + (k == 1 || k == 2 ? 1 : 0)) / (float) cols, v = (r + (k >= 2 ? 1 : 0)) / (float) rows;
                        float tu = (n + (right ? u : 1 - u)) / 6F, tv = back == 0 ? 0.001F + v * 0.498F : 0.502F + v * 0.31F;
                        // 上から焼け落ちる。打ち合わせた縁ほど早い
                        float g = Mth.clamp(burn * 1.9F - 0.9F * v * (0.8F + 0.2F * u), 0, 1);
                        f.v((float) a.x + dx * u + nx * o, y + h * (1 - v), (float) a.z + dz * u + nz * o, tu, tv, sx, 0.06F, sz, g, f.inner);
                    }
                }
            }
        }
        float g = Mth.clamp(burn * 1.5F, 0, 1);
        beam(f, (float) a.x, y, (float) a.z, ux, uz, nx, nz, 0, 0.13F, 0, h, g);
        beam(f, (float) a.x, y, (float) a.z, ux, uz, nx, nz, l - 0.13F, l, 0, h, g);
        beam(f, (float) a.x, y, (float) a.z, ux, uz, nx, nz, 0.13F, l - 0.13F, 0, 0.16F, g);
        beam(f, (float) a.x, y, (float) a.z, ux, uz, nx, nz, 0.13F, l - 0.13F, h - 0.16F, h, g);
    }

    /** 枠木 */
    private static void beam(Nui.Fude f, float ax, float y, float az, float ux, float uz, float nx, float nz, float u0, float u1, float y0, float y1, float g) {
        float w = 0.13F;
        float[][] c = {{u0, -w}, {u1, -w}, {u1, w}, {u0, w}};
        for (int i = 0; i < 4; i++) {
            float[] p = c[i], q = c[(i + 1) % 4];
            float ox = (p[0] + q[0]) / 2 - (u0 + u1) / 2, on = (p[1] + q[1]) / 2, vx = ux * ox + nx * on, vz = uz * ox + nz * on, vl = Math.max(1.0E-3F, Mth.sqrt(vx * vx + vz * vz));
            for (int e = 0; e < 3; e++) {
                // 上下の端は金の角金具
                float s0 = e == 0 ? y0 : e == 1 ? Math.min(y1, y0 + 0.9F) : Math.max(y0, y1 - 0.9F), s1 = e == 0 ? Math.min(y1, y0 + 0.9F) : e == 1 ? Math.max(s0, y1 - 0.9F) : y1;
                if (s1 <= s0) continue;
                float tv = e == 1 ? 0.86F : 0.96F;
                f.v(ax + ux * p[0] + nx * p[1], y + s0, az + uz * p[0] + nz * p[1], 0.1F, tv, vx / vl, 0, vz / vl, g, 0.3F);
                f.v(ax + ux * q[0] + nx * q[1], y + s0, az + uz * q[0] + nz * q[1], 0.15F, tv, vx / vl, 0, vz / vl, g, 0.3F);
                f.v(ax + ux * q[0] + nx * q[1], y + s1, az + uz * q[0] + nz * q[1], 0.15F, tv + 0.02F, vx / vl, 0, vz / vl, g, 0.3F);
                f.v(ax + ux * p[0] + nx * p[1], y + s1, az + uz * p[0] + nz * p[1], 0.1F, tv + 0.02F, vx / vl, 0, vz / vl, g, 0.3F);
            }
        }
    }

    @Override
    protected void render(FxDraw d, float age) {
        if (age >= OPEN && age < BURN + 14) {
            fold(age);
            float live = CoreCurve.clamp((age - OPEN - 2) / 6F), gone = CoreCurve.clamp((age - BURN) / 14F), squeeze = CoreCurve.clamp((age - SHUT) / (HIT - SHUT));
            // 描かれた炎が、絵を抜け出して内へ燃える
            for (int s = 0; s < 2; s++) {
                for (int j = 0; j < 3; j++) {
                    Vec3 a = spot(px[s][j], pz[s][j]), b = spot(px[s][j + 1], pz[s][j + 1]), v = b.subtract(a), in = at.subtract(a.add(b).scale(0.5)).multiply(1, 0, 1).normalize();
                    float no = s * 3 + j;
                    for (int q = 0; q < 2; q++) {
                        int layer = q;
                        float out = (0.35F + 0.35F * q) * (1 - 0.8F * squeeze), tall = (q == 0 ? 6.4F : 4.0F) * live * (1 + 0.35F * squeeze);
                        d.at(a).cloth((q == 0 ? deep : lick).erode(0.14F + 0.86F * Math.max(gone, 1 - live)), 12, 7, (u, w, n) -> {
                            float lump = 0.55F + 0.45F * Mth.sin(u * 8 + no * 2.1F + age * 0.21F) * Mth.cos(u * 5 - age * 0.17F + layer);
                            float lean = out + 0.7F * w * w * (1 - squeeze);
                            n.set((float) (v.x * u + in.x * lean), 0.05F + tall * w * (0.5F + 0.6F * lump), (float) (v.z * u + in.z * lean));
                            n.heat = 1.02F - 0.5F * w;
                            n.erode = 0.62F * w * w + (Math.abs(u - 0.5F) > 0.46F ? 0.2F : 0);
                        });
                    }
                }
            }
            d.light(at.add(0, 3, 0), 16, 0xFFA04A, 1.6F * live * (1 - gone));
        }
        // 合わせ目から漏れる光 → 空を割る火柱
        if (age >= HIT && age < END) {
            float t = age - HIT, k = CoreCurve.clamp((age - BURN + 2) / 5F), gone = CoreCurve.clamp((age - BURN - 8) / 16F), thin = CoreCurve.clamp(t / 3F) * (1 - k);
            if (thin > 0) for (int e = 0; e < 2; e++) {
                Vec3 p = spot(0, e == 0 ? BACK : BACK - 3 * WIDE);
                d.beam(SEAM, p.add(0, 0.2, 0), p.add(0, TALL - 0.2, 0), 0.10F + 0.12F * thin * (0.7F + 0.3F * Mth.sin(age * 2)));
            }
            if (k > 0 && gone < 1) for (int q = 0; q < 2; q++) {
                float w = (q == 0 ? 2.3F : 1.4F) * (0.4F + 0.6F * k), h = (q == 0 ? 25 : 20) * CoreCurve.out(k);
                d.at(at.add(dir.scale(0.05))).lathe((q == 0 ? deep : lick).uvA(3, 2.4F).uvB(4, 3.2F).scrollA(0.01F, 0.12F).scrollB(-0.01F, 0.17F).erode(0.05F + 0.95F * gone), 26, 22, (u, v, n) -> {
                    float a = u * Mth.TWO_PI, flat = 1.55F;
                    n.set(w * (v < 0.12F ? 1.5F - 4.0F * v : (float) Math.pow(1 - (v - 0.12F) / 0.88F, 0.55)) * (1 + 0.20F * Mth.sin(v * 17 - age * 1.0F + a * 2)) * (1 + (flat - 1) * Math.abs(Mth.cos(a - yaw + Mth.HALF_PI))), h * v, 1, 1.08F - 0.55F * v);
                    n.dx = 0.5F * v * Mth.sin(v * 6 - age * 0.35F);
                    n.dz = 0.5F * v * Mth.cos(v * 5 - age * 0.30F);
                    n.erode = 0.55F * v * v;
                });
            }
        }
    }

    // ------------------------------------------------------------ まわり

    private void rising(FxContext c) {
        Vec3 b = spot(0, BACK);
        c.debris(b.add(0, 0.2, 0), new Vec3(0, 1, 0), 40, 0.5F, 22, 0.3F);
        c.emit("dust_kick").ramp(c.dustRamp(b)).matte().at(b.add(0, 0.4, 0)).sphere(1.2F).outward().speed(0.2F, 0.5F).drag(0.88F).life(16, 30).size(1.2F, 2.2F).burst(16);
        c.emit("fire_ember").ramp(Honoo.FIRE).glow(0.9F).bloom(0.9F).at(b.add(0, 1, 0)).box(0.8F, 0.6F, 0.8F).upward(20).speed(0.4F, 1.0F).drag(0.92F).life(20, 44).size(0.06F, 0.15F).playSpeed().burst(36);
        FxScreen.shake(0.35F, 8, b, 40);
    }

    private void opened(FxContext c) {
        Vec3 b = spot(0, BACK - 1);
        c.emit("dust_ring_side").ramp(c.dustRamp(b)).matte().at(b.add(0, 0.4, 0)).ring(3, 1).outward().speed(0.4F, 0.8F).drag(0.87F).life(18, 32).size(1.2F, 2.2F).burst(24);
        flakes(c, b.add(0, 6, 0), 8, 4, 60, 0.25F);
        c.light(16, 0xFFC46A, 3.0F, 18);
        FxScreen.shake(0.6F, 10, b, 50);
        if (c.mine()) FxScreen.radialBlur(0.16F, 6);
    }

    /** 金箔の切れ端 */
    private static void flakes(FxContext c, Vec3 p, float wide, float tall, int n, float speed) {
        c.emit("item_scrap").ramp(FxRamp.stops(0F, 0x7A4A12, 0.4F, 0xC8922A, 0.75F, 0xF2D470, 1F, 0xFFF8D0)).glow(0.35F).bloom(0.4F).at(p).box(wide, tall, wide).outward().speed(speed * 0.3F, speed).turbulence(0.03F, 0.4F).gravity(0.006F).drag(0.94F).life(30, 80).size(0.05F, 0.13F).rotation(-40, 40).burst(n);
    }

    private void clap(FxContext c) {
        c.debris(at.add(0, 0.2, 0), new Vec3(0, 1, 0), 70, 0.8F, 40, 0.42F);
        // 閉じた線の両側へ、押し出された風と土煙
        for (int s = -1; s <= 1; s += 2) c.emit("dust_kick").ramp(c.dustRamp(at)).matte().at(at.add(0, 0.7, 0)).box(1.0F, 0.6F, 4.5F).dir(side.scale(s).add(0, 0.25, 0).normalize(), 32).speed(0.5F, 1.2F).drag(0.86F).life(20, 38).size(1.4F, 2.8F).burst(26);
        c.draw(10, (d, t, age) -> d.warpRing(at.add(0, 4, 0), 14, CoreCurve.out(t) * 0.95F, 0.14F, 0.8F * (1 - t)));
        c.emit("fire_ember").ramp(Honoo.FIRE).glow(1).bloom(1).at(at.add(0, 4, 0)).box(0.4F, 4.5F, 4.5F).dir(side, 180).speed(0.4F, 1.6F).turbulence(0.03F, 0.5F).drag(0.90F).life(20, 50).size(0.06F, 0.17F).playSpeed().burst(140);
        c.decal(FxStyle.sprite("rock_crack_2").ramp(FxRamp.stops(0F, 0x080405, 0.5F, 0x1A0D0B, 0.8F, 0x8A2A10, 1F, 0xFFA040)).glow(0.25F), at, 7F, 0, 200);
        c.light(22, 0xFFB45A, 4.0F, 16);
        FxScreen.shake(1.3F, 18, at, 70);
        FxScreen.flash(0xFFF0C8, c.mine() ? 0.35F : 0.18F, 4);
    }

    private void burst(FxContext c) {
        for (int i = 0; i < 4; i++) flakes(c, at.add(0, 2.2 + 2.4 * i, 0), 1.2F, 1.4F, 34, 0.75F);
        c.emit("smoke_billow").ramp(Honoo.SOOT).matte().at(at.add(0, 7, 0)).box(1.5F, 5, 3).upward(24).speed(0.12F, 0.34F).drag(0.95F).life(34, 60).size(1.8F, 3.4F).sizeCurve(Curve.of(0, 0.5F, 1, 1.5F)).erode(Curve.of(0, 0.1F, 0.4F, 0.35F, 1, 1)).alpha(0.7F, Curve.of(0, 0, 0.2F, 1, 1, 0.4F)).burst(12);
        c.emit("fire_ember").ramp(Honoo.FIRE).glow(0.95F).bloom(1).at(at.add(0, 3, 0)).box(1.0F, 3, 3).upward(30).speed(0.4F, 1.5F).gravity(-0.004F).turbulence(0.04F, 0.5F).drag(0.95F).life(40, 100).size(0.06F, 0.17F).playSpeed().burst(120);
        c.light(20, 0xFF9A44, 3.4F, 20);
        FxScreen.shake(0.8F, 14, at, 60);
    }
}
