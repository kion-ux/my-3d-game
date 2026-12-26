package dev.kiso.ninkai.client.jutsu.eiton;

import static dev.kiso.ninkai.jutsu.pack.eiton.Kagegui.*;

import dev.kiso.ninkai.client.camera.CutList;
import dev.kiso.ninkai.client.fx.Curve;
import dev.kiso.ninkai.client.fx.FxAnchor;
import dev.kiso.ninkai.client.fx.FxContext;
import dev.kiso.ninkai.client.fx.FxDraw;
import dev.kiso.ninkai.client.fx.FxNode;
import dev.kiso.ninkai.client.fx.FxRamp;
import dev.kiso.ninkai.client.fx.FxRegistry;
import dev.kiso.ninkai.client.fx.FxScreen;
import dev.kiso.ninkai.client.fx.FxStyle;
import dev.kiso.ninkai.client.fx.stage.Sakuga;
import dev.kiso.ninkai.client.fx.stage.SkyTone;
import dev.kiso.ninkai.client.fx.stage.Stage;
import dev.kiso.ninkai.client.jutsu.ChargeFx;
import dev.kiso.ninkai.client.jutsu.CoreCurve;
import dev.kiso.ninkai.client.sound.LoopSound;
import dev.kiso.ninkai.jutsu.JutsuRank;
import dev.kiso.ninkai.sound.NkSounds;
import dev.kiso.ninkai.util.NkId;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.neoforged.neoforge.client.event.RenderLivingEvent;
import net.neoforged.neoforge.common.NeoForge;

/** 影喰いの舞台。時刻はすべて放ってからの tick で、{@code Kagegui}（サーバー）と同じ数。 */
final class KageguiFx {
    private static final ResourceLocation OBI = NkId.of("textures/jutsu/kagegui_obi.png"), IRO = NkId.of("textures/jutsu/kagegui_iro.png");
    private static final SkyTone TASOGARE = SkyTone.of(0x2A2C40, 0x6A5C70, 0xC89A86).cloud(0.60F, 0x2C2838, 0xD8A890).swirl(0.12F).glow(0xFFC8A0, 0.20F).land(0xB0A4B8, 0.42F, 0.24F).dim(0.30F);
    private static final FxRamp SUMI = FxRamp.stops(0F, 0x030206, 0.4F, 0x0A0812, 0.75F, 0x1A1626, 1F, 0x34304C), INOCHI = FxRamp.stops(0F, 0x4A0818, 0.4F, 0xB01C30, 0.75F, 0xF05A48, 1F, 0xFFD0A0);
    /** 口の中にいる者。姿も影も描かない */
    private static final Map<Integer, Long> NAKA = new HashMap<>();
    /** 吐く時の頭の大きさ */
    private static final float HAKU_OOKISA = 1.05F;

    private KageguiFx() {}

    static void register() {
        FxRegistry.register("eiton/kagegui/kuchi", KageguiFx::kuchi);
        FxRegistry.register("eiton/kagegui/nomu", KageguiFx::nomu);
        FxRegistry.register("eiton/kagegui/ubau", KageguiFx::ubau);
        ChargeFx.register("eiton/kagegui", KageguiFx::tame);
        NeoForge.EVENT_BUS.addListener(RenderLivingEvent.Pre.class, KageguiFx::kakusu);
    }

    private static void kakusu(RenderLivingEvent.Pre<?, ?> e) {
        if (NAKA.isEmpty()) return;
        Long since = NAKA.get(e.getEntity().getId());
        if (since == null) return;
        long age = e.getEntity().level().getGameTime() - since;
        // 呑まれてすぐは、姿を消す知らせがまだ届いていないことがある
        if (age < 0 || age > HAKU - KAMU + 20 || age > 4 && !e.getEntity().isInvisible()) NAKA.remove(e.getEntity().getId());
        else e.setCanceled(true);
    }

    private static void nomu(FxContext c) {
        for (float id : c.raw.params()) NAKA.put((int) id, c.level.getGameTime());
    }

    // ------------------------------------------------------------ 影の帯

    /** 術者の足元から口まで、地面に沿う道 */
    private static final class Obi {
        final Vec3 base, f, r;
        final double len;
        final double[] y;

        Obi(FxContext c, Vec3 base, Vec3 to) {
            this.base = base;
            Vec3 d = to.subtract(base).multiply(1, 0, 1);
            len = d.length();
            f = d.normalize();
            r = new Vec3(-f.z, 0, f.x);
            y = new double[(int) (len * 2) + 4];
            double last = 0;
            for (int i = 0; i < y.length; i++) {
                Vec3 p = base.add(f.scale(i * 0.5)).add(0, last, 0);
                HitResult h = c.level.clip(new ClipContext(p.add(0, 1.6, 0), p.add(0, -4, 0), ClipContext.Block.COLLIDER, ClipContext.Fluid.ANY, CollisionContext.empty()));
                if (h.getType() != HitResult.Type.MISS) last = h.getLocation().y - base.y;
                y[i] = last;
            }
        }

        double up(double s) {
            double q = Mth.clamp(s * 2, 0, y.length - 1.001);
            int i = (int) q;
            return Mth.lerp(q - i, y[i], y[i + 1]);
        }

        Vec3 at(double s, double lat) {
            return base.add(f.scale(s)).add(r.scale(lat)).add(0, up(s) + 0.03, 0);
        }
    }

    /** a から b まで。瘤（kobu の位置）の所で膨らみ、縁は水のように揺れる */
    private static void obi(FxDraw d, Obi o, double a, double b, double kobu, float t) {
        if (b - a < 0.2) return;
        int rows = Mth.clamp((int) ((b - a) * 2), 2, 60);
        FxStyle s = FxStyle.texture(OBI).lit(0).soft(0).solid(true).window(0, (float) (a * 0.12 - t * 0.02), 1, (float) (b * 0.12 - t * 0.02));
        d.at(o.base).cloth(s, 6, rows, (u, v, n) -> {
            double q = a + (b - a) * v, g = Math.exp(-(q - kobu) * (q - kobu) / 1.8), tip = Math.min(1, (b - q) * 0.9 + 0.12);
            double w = (0.62 + 0.13 * Math.sin(q * 1.9 - t * 0.9) + 1.1 * g) * tip, lat = (u - 0.5) * 2 * w + 0.16 * Math.sin(q * 0.9 + t * 0.35) * Math.min(1, q * 0.4);
            double k = 1 - (u - 0.5) * (u - 0.5) * 4;
            n.set((float) (o.f.x * q + o.r.x * lat), (float) (o.up(q) + 0.035 + k * (0.05 + 0.75 * g)), (float) (o.f.z * q + o.r.z * lat));
        });
    }

    // ------------------------------------------------------------ 喉

    /**
     * 地面に開いた、底の深い喉。穴は掘れないので、地中の輪を見る人の目から地面へ投げ写して描く。覗き込む角度を変えると、奥の壁がちゃんとずれて見える。
     * @param a 横の半径 @param b 向き f の方の半径 @param open 0..1
     */
    private static void nodo(FxDraw d, Vec3 at, Vec3 f, double a, double b, float open, float t) {
        if (open <= 0.01F) return;
        Vec3 cam = Minecraft.getInstance().gameRenderer.getMainCamera().getPosition().subtract(at), r = new Vec3(-f.z, 0, f.x);
        double h = cam.y, ox = cam.dot(r) / a, oz = cam.dot(f) / b;
        boolean deep = h > 0.25;
        int rings = deep ? 11 : 1, seg = 26;
        float[] v = new float[rings * seg * 24];
        double pcx = 0, pcz = 0, pr = open;
        int i = 0;
        for (int k = 0; k < rings; k++) {
            double dep = k == 0 ? 0 : (0.18 + 0.42 * k) * a * 0.36, q = h / (h + dep), wob = 1 + 0.035 * Math.sin(k * 1.25 + t * 0.55);
            double cx = ox * (1 - q), cz = oz * (1 - q), rad = open * (1 - 0.052 * k) * wob * q;
            // 色: 影の縁 → 歯茎 → 緋と陰が交互に、奥ほど暗い
            int col = !deep ? 0 : k == 0 ? 0 : k == 1 ? 2 : k < 5 ? 3 + (k & 1) : k < 8 ? 4 + (k & 1) : k < 10 ? 6 : 7;
            float uu = (col * 4 + 2) / 32F;
            double[] px = new double[seg + 1], pz = new double[seg + 1];
            double mx = 0, mz = 0;
            for (int j = 0; j <= seg; j++) {
                double g = j * Math.PI * 2 / seg, x = cx + Math.cos(g) * rad * (1 + 0.02 * Math.sin(g * 7 + k)), z = cz + Math.sin(g) * rad * (1 + 0.02 * Math.sin(g * 7 + k));
                // 手前の輪の外へは見えない
                double ex = x - pcx, ez = z - pcz, el = Math.sqrt(ex * ex + ez * ez), lim = pr * (k == 0 ? 1.06 : 0.985);
                if (k > 0 && el > lim) {
                    x = pcx + ex * lim / el;
                    z = pcz + ez * lim / el;
                }
                // 口の縁の外へは、喉の壁を見せない
                double fr = Math.sqrt(x * x + z * z), fl = open * (k == 0 ? 1.06 : 0.985);
                if (fr > fl) {
                    x *= fl / fr;
                    z *= fl / fr;
                }
                px[j] = x;
                pz[j] = z;
                if (j < seg) {
                    mx += x / seg;
                    mz += z / seg;
                }
            }
            float y = 0.045F + 0.004F * k;
            for (int j = 0; j < seg; j++) {
                double[][] c4 = {{mx, mz}, {mx, mz}, {px[j + 1], pz[j + 1]}, {px[j], pz[j]}};
                for (double[] e : c4) {
                    v[i++] = (float) (r.x * e[0] * a + f.x * e[1] * b);
                    v[i++] = y;
                    v[i++] = (float) (r.z * e[0] * a + f.z * e[1] * b);
                    v[i++] = uu;
                    v[i++] = 0.5F;
                    v[i++] = 1F;
                }
            }
            if (k > 0) {
                pcx = cx;
                pcz = cz;
                pr = rad;
            }
        }
        d.at(at).mesh(FxStyle.texture(IRO).lit(0).soft(0).solid(true), v);
    }

    // ------------------------------------------------------------ 溜め

    /** 溜めるほど、足元の影が丸く広がり、縁に小さな歯が覗く */
    private static void tame(FxContext c, List<FxNode> nodes, ChargeFx.Level level) {
        Entity e = c.entity();
        if (e == null) return;
        Ayakashi ko = new Ayakashi("jutsu/kage_ago").play("kage_ago/hiraku", 0.55F);
        ko.body.visible("shita_1", false);
        FxStyle iki = FxStyle.sprite("ink_blot").ramp(SUMI).glow(0);
        nodes.add(c.draw(-1, (d, t, age) -> {
            float k = level.at(d.partial()), o = CoreCurve.back(Math.min(1, k * 2.2F));
            Vec3 p = e.getPosition(d.partial()), f = Vec3.directionFromRotation(0, e.getViewYRot(d.partial()));
            float s = 0.62F + 0.16F * k;
            if (!e.onGround()) return;
            d.decal(iki.alpha(0.9F), p, s * 2.7F * o * (1 + 0.04F * Mth.sin(age * 0.8F)), age * 0.01F, 0.8F);
            nodo(d, p, f, YOKO / 16 * s * 0.92, TATE / 16 * s * 0.92, o, age);
            ko.tsuki = null;
            ko.draw(d.at(p.add(0, 0.03, 0)).face(f), s * Math.min(1, o));
        }));
        nodes.add(c.emit("shadow_wisp").ramp(SUMI).glow(0).at(c.bone("root")).ring(1.2F, 0.4F).upward(16).speed(0.02F, 0.07F).drag(0.96F).life(14, 26).size(0.25F, 0.6F).erode(Curve.of(0, 0.1F, 0.6F, 0.3F, 1, 1)).playSpeed().rate(0.7F, -1));
        LoopSound.follow(e, "eiton.kagegui.tame", 0.9F, () -> level.at(1) > 0 && e.isAlive()).fade(4, 4);
    }

    // ------------------------------------------------------------ 本番

    private static void kuchi(FxContext c) {
        Obi o = new Obi(c, c.pos, c.target);
        Vec3 at = c.target, f = o.f;
        float size = c.scale;
        double a = YOKO / 16 * size, b = TATE / 16 * size;
        Ayakashi n = new Ayakashi("jutsu/kage_ago").play("kage_ago/hiraku", 0.0001F), ko = new Ayakashi("jutsu/kage_ago").play("kage_ago/oyogu");
        c.after(HIRAKU, () -> n.play("kage_ago/hiraku", 1.6F));
        c.after(KAMU - 2, () -> n.play("kage_ago/kamu"));
        c.after(HAKU - 7, () -> ko.play("kage_ago/haku"));
        double fuchi = o.len - b * 0.7;
        // 帯
        c.draw(0, OWARI + 6, (d, t, age) -> {
            double head = o.len * CoreCurve.smooth(age / (HIRAKU + 2F)), kobu = kobu(age, fuchi), tail = age < MODORU ? head : Math.min(head, kobu + 1.6);
            if (age > HAKU + 8) tail *= 1 - CoreCurve.smooth((age - HAKU - 8) / 14);
            obi(d, o, 0.15, tail, age < MODORU + 1 || age > DERU + 2 ? -99 : kobu, age);
        });
        // 口: 円い影 → 喉と歯 → 閉じた頭 → 沈む
        FxStyle iki = FxStyle.sprite("ink_blot").ramp(SUMI).glow(0);
        c.draw(HIRAKU, MODORU + 12 - HIRAKU, (d, t, age) -> {
            float now = age + HIRAKU, open = CoreCurve.back(CoreCurve.clamp(age / 7)), gone = CoreCurve.smooth((now - MODORU - 3) / 8);
            d.decal(iki.alpha(0.95F), at, (float) (b * 2.75) * open * (1 - gone), 0.7F + now * 0.004F, 2.5F);
            if (now < KAMU + 0.5F) nodo(d, at, f, a * 0.93, b * 0.93, Math.min(open, 1.02F), now);
            else if (gone < 1) nodo(d, at, f, a * 0.93 * (1 - gone), b * 0.93 * (1 - gone), 1, 0);
            if (now < MODORU + 7) n.draw(d.at(at.add(0, 0.02, 0)).face(f.scale(-1)), size * Math.max(0.05F, Math.min(1, open)));
        });
        // 帯を泳いで戻り、術者の前でふくれて吐く
        c.draw(MODORU + 1, OWARI - MODORU, (d, t, age) -> {
            float now = age + MODORU + 1, big = CoreCurve.smooth((now - DERU + 2) / 5), in = CoreCurve.clamp(age / 3);
            double s = kobu(now, fuchi);
            Vec3 p = o.at(s, 0.16 * Math.sin(s * 0.9 + now * 0.35) * Math.min(1, s * 0.4)), who = c.entity() == null ? o.base : c.entity().getPosition(d.partial());
            Vec3 g = o.f;
            if (now > DERU && c.entity() != null) g = Vec3.directionFromRotation(0, c.entity().getViewYRot(d.partial()));
            Vec3 mae = who.add(g.scale(MAE)).add(0, o.up(MAE) + 0.03, 0);
            p = p.lerp(mae, big);
            // 頭はいったん術者と目を合わせてから、くるりと前を向く
            float turn = CoreCurve.smooth((now - DERU - 3) / 4);
            if (now > DERU - 2) d.decal(iki.alpha(0.95F), mae, 5.2F * big * (1 - CoreCurve.smooth((now - HAKU - 12) / 8)), now * 0.01F, 1.2F);
            ko.draw(d.at(p).face(o.f.scale(-1)).rotY(180 * turn), Mth.lerp(big, 0.95F, HAKU_OOKISA) * in);
        });
        shio(c, o, at, a, b, fuchi);
        Stage.sky(at, 110, TASOGARE, 8, MODORU, 26);
        oto(c, o, at);
        if (c.mine()) {
            Stage.quiet(MODORU);
            c.after(KAMU - 4, () -> Stage.hush(3));
            c.after(KAMU - 1, () -> Sakuga.hold(3, 0.06F));
            c.after(KAMU + 3, () -> Sakuga.look(Sakuga.Look.HANGA, 0, 4, 4, 0x08040C, 0xE8564C));
        }
        if (c.entity() instanceof LivingEntity e) cuts(e, o, at, size, fuchi, ko);
    }

    /** 瘤の位置（術者から前へ） */
    private static double kobu(double t, double fuchi) {
        double q = CoreCurve.smooth((float) ((t - MODORU - 1) / (DERU - MODORU - 1)));
        return Mth.lerp(q, fuchi, MAE) + 0.25 * Math.sin(t * 1.5) * q * (1 - q) * 4;
    }

    /** 影の飛沫、噛んだ時の地の割れ、吐いた墨 */
    private static void shio(FxContext c, Obi o, Vec3 at, double a, double b, double fuchi) {
        FxRamp dust = c.dustRamp(at);
        float m = (float) ((a + b) / 2);
        // 走る影の両脇に草と塵が分かれる
        for (int i = 1; i * 1.5 < o.len; i++) {
            double s = i * 1.5;
            c.emit("dust_kick").ramp(dust).matte().at(o.at(s, 0)).ring(0.5F, 0.3F).outward().lift(0.02F).speed(0.05F, 0.12F).drag(0.88F).life(8, 14).size(0.3F, 0.7F).alpha(Curve.HOLD_FADE).playSpeed().after((int) (s / o.len * (HIRAKU + 1))).burst(3);
        }
        // 縁から立つ影の炎
        c.emit("shadow_flame").ramp(SUMI).glow(0).at(at).ring(m * 1.08F, 0.12F).upward(10).speed(0.02F, 0.08F).life(9, 16).size(0.7F, 1.7F).erode(Curve.of(0, 0.05F, 0.6F, 0.2F, 1, 1)).playSpeed().after(HIRAKU + 4).rate(2.2F, KAMU - HIRAKU - 4);
        c.after(KAMU, () -> {
            FxScreen.shake(0.95F, 16, at, 60);
            c.emit("dust_ring_side").ramp(dust).matte().at(at.add(0, 0.3, 0)).ring(m * 0.95F, 0.4F).outward().speed(0.22F, 0.46F).drag(0.88F).life(16, 28).size(1.5F, 3.0F).sizeCurve(Curve.of(0, 0.35F, 0.3F, 0.85F, 1, 1)).alpha(Curve.HOLD_FADE).playSpeed().burst(20);
            c.emit("ink_splash_2").ramp(SUMI).glow(0).at(at).ring(m, 0.3F).outward().lift(0.18F).speed(0.18F, 0.42F).gravity(0.03F).drag(0.94F).life(12, 20).size(0.8F, 2.0F).playSpeed().burst(14);
            c.emit("rock_chip_1").ramp(dust).matte().at(at).ring(m, 0.4F).upward(34).speed(0.3F, 0.8F).gravity(0.05F).bounce(0.4F).tumble().spin(-20, 20).life(30, 50).size(0.15F, 0.42F).burst(18);
        });
        for (int t : new int[] {KAMU + 9, KAMU + 14}) {
            c.after(t, () -> {
                FxScreen.shake(0.30F, 6, at, 40);
                c.emit("ink_splash_1").ramp(SUMI).glow(0).at(at.add(0, b * 0.9, 0)).ring(m * 0.35F, 0.6F).outward().lift(0.12F).speed(0.10F, 0.24F).gravity(0.03F).life(10, 16).size(0.4F, 1.0F).playSpeed().burst(5);
            });
        }
        c.after(NOMU, () -> FxScreen.shake(0.45F, 10, at, 50));
        // 沈んだ所から輪が広がり、瘤が帯の墨をはねて進む
        c.after(MODORU + 3, () -> c.emit("dust_ring_side").ramp(dust).matte().at(at.add(0, 0.2, 0)).ring(m * 0.7F, 0.4F).outward().speed(0.10F, 0.22F).drag(0.9F).life(12, 22).size(0.9F, 1.8F).alpha(Curve.HOLD_FADE).playSpeed().burst(12));
        c.every(1, i -> {
            if (i < MODORU + 1 || i > DERU) return;
            Vec3 p = o.at(kobu(i, fuchi), 0);
            c.emit("ink_splash_3").ramp(SUMI).glow(0).at(p).ring(0.8F, 0.3F).outward().lift(0.10F).speed(0.08F, 0.20F).gravity(0.03F).life(8, 14).size(0.35F, 0.9F).playSpeed().burst(2);
            c.emit("dust_kick").ramp(dust).matte().at(p).ring(1.0F, 0.3F).outward().speed(0.05F, 0.12F).drag(0.88F).life(8, 14).size(0.3F, 0.7F).alpha(Curve.HOLD_FADE).playSpeed().burst(2);
        });
        c.after(HAKU, () -> {
            Entity e = c.entity();
            Vec3 who = e == null ? o.base : e.position(), g = e == null ? o.f : Vec3.directionFromRotation(0, e.getYRot());
            Vec3 q = who.add(g.scale(MAE + 0.6)).add(0, o.up(MAE) + 1.1, 0);
            FxScreen.shake(0.5F, 9, q, 30);
            c.emit("ink_splash_4").ramp(SUMI).glow(0).at(q).dir(g.add(0, 0.45, 0), 26).speed(0.25F, 0.65F).gravity(0.035F).drag(0.95F).life(12, 22).size(0.5F, 1.6F).playSpeed().burst(16);
            c.emit("ink_blot").ramp(SUMI).glow(0).at(q).dir(g.add(0, 0.6, 0), 34).speed(0.30F, 0.80F).gravity(0.05F).life(14, 26).size(0.10F, 0.30F).sizeCurve(Curve.SHRINK).streak(1.2F).burst(26);
            for (int i = 0; i < 5; i++) {
                Vec3 w = q.add(g.scale(1.2 + i * 1.1)).add(o.r.scale((i * 37 % 5 - 2) * 0.55)).add(0, -1.1, 0);
                c.decal(FxStyle.sprite("ink_splash_" + (1 + i % 5)).frameAt(0.75F).ramp(SUMI).glow(0), w, 1.0F + 0.35F * (i % 3), i * 1.3F, 50);
            }
        });
    }

    /** 奪った命が、吐いた口から術者の影へ流れ込む */
    private static void ubau(FxContext c) {
        Entity e = c.entity();
        if (e == null) return;
        FxStyle s = FxStyle.sprite("shadow_wisp").ramp(INOCHI).glow(0.35F).bloom(0.5F);
        int n = Mth.clamp(6 + (int) c.param(0, 0), 6, 14), seed = c.raw.seed();
        c.draw(22, (d, t, age) -> {
            Vec3 who = e.getPosition(d.partial()).add(0, 1.0, 0), g = Vec3.directionFromRotation(0, e.getViewYRot(d.partial())), r = new Vec3(-g.z, 0, g.x), q = who.add(g.scale(MAE)).add(0, 0.7, 0);
            for (int i = 0; i < n; i++) {
                float k = CoreCurve.clamp((age - i * 0.7F) / 11);
                if (k <= 0 || k >= 1) continue;
                double w = Mth.sin(k * Mth.PI), side = (Math.floorMod(i * 7 + seed, 5) - 2) * 0.55;
                Vec3 p = q.lerp(who, k * k * (3 - 2 * k)).add(r.scale(side * w)).add(0, w * (0.5 + 0.12 * (i % 4)), 0);
                d.billboard(s.frameAt(k), p, 0.34F + 0.20F * (float) w, 40 * side > 0 ? 30 : -30);
            }
            d.light(who, 5, 0xE84838, 1.3F * Mth.sin(t * Mth.PI));
        });
        Stage.shine(() -> e.position().add(0, 0.4, 0), 6, 0xF05040, 0.8F, 5, 6, 12);
    }

    private static void oto(FxContext c, Obi o, Vec3 at) {
        c.after(HIRAKU + 1, () -> NkSounds.play(c.level, at, "eiton.kagegui.ha", 2.4F, 1F));
        c.after(KAMU + 7, () -> NkSounds.play(c.level, at, "eiton.kagegui.mogu", 2.4F, 1F));
        c.after(NOMU - 1, () -> NkSounds.play(c.level, at, "eiton.kagegui.nomu", 3F, 1F));
        c.after(MODORU + 1, () -> NkSounds.play(c.level, o.at(o.len * 0.5, 0), "eiton.kagegui.oyogu", 2.4F, 1F));
        c.after(HAKU - 2, () -> NkSounds.play(c.level, o.at(MAE, 0), "eiton.kagegui.haku", 2.4F, 1F));
    }

    private static void cuts(LivingEntity e, Obi o, Vec3 at, float size, double fuchi, Ayakashi ko) {
        CutList k = CutList.of(e, JutsuRank.A);
        Vec3 f = o.f, r = o.r;
        // 一: 足元すれすれ。影が術者の足から抜けて、敵へ走る
        k.cut(13).from(CutList.at(o.at(-1.9, 1.15).add(0, 0.42, 0))).to(CutList.at(o.at(o.len * 0.30, 1.5).add(0, 0.62, 0))).look(CutList.at(o.at(2.6, 0).add(0, 0.2, 0))).lookTo(CutList.at(at.add(0, 0.9, 0))).roll(9, 3).fov(0.10F, 0.04F);
        // 二: 高みから。敵の足元に円い口が開き、縁から歯が立つ
        k.cut(9).from(CutList.at(at.subtract(f.scale(size * 2.7)).add(r.scale(size * 1.5)).add(0, size * 2.3, 0))).to(CutList.at(at.subtract(f.scale(size * 2.3)).add(r.scale(size * 1.0)).add(0, size * 1.9, 0))).look(CutList.at(at.add(0, 0.6, 0))).roll(-8, -3).fov(0.04F, 0.0F).free().wipe(Sakuga.Wipe.SUMI, 5, 0x9C1A2C);
        // 三: 口の中から。舌の上の敵の向こうで、歯の壁が起き上がって空を閉じ、細い空を残して止まる
        k.cut(7).from(CutList.at(at.subtract(f.scale(size * 1.25)).add(r.scale(0.5)).add(0, 0.55, 0))).to(CutList.at(at.subtract(f.scale(size * 1.05)).add(r.scale(0.2)).add(0, 0.65, 0))).look(CutList.at(at.add(f.scale(size * 1.2)).add(0, size * 1.05, 0))).roll(-7, 3).fov(0.24F, 0.30F).ease(CutList::out).free();
        // 四: 逆さの顔が正面で閉じる
        k.cut(9).from(CutList.at(at.subtract(f.scale(size * 2.7)).subtract(r.scale(size * 0.35)).add(0, 0.7, 0))).to(CutList.at(at.subtract(f.scale(size * 3.3)).subtract(r.scale(size * 0.15)).add(0, 0.9, 0))).look(CutList.at(at.add(0, size * 1.0, 0))).roll(-5, 0).fov(0.06F, 0.02F).free();
        // 五: 横へ回り込みながら、もぐもぐ、ごくり
        k.cut(15).from(CutList.at(at.subtract(f.scale(size * 2.3)).add(r.scale(size * 2.3)).add(0, 1.0, 0))).to(CutList.at(at.subtract(f.scale(size * 2.4)).add(r.scale(size * 0.7)).add(0, 1.9, 0))).look(CutList.at(at.add(0, size * 1.05, 0))).lookTo(CutList.at(at.add(0, size * 0.75, 0))).roll(8, -3).fov(0.02F, -0.10F).free();
        k.out(7);
        // 一人称: 走る影 → 立つ歯 → 噛んだ顔 → 戻って来る瘤 → 吐かれた先
        k.gaze(1, 6, CutList.at(at.add(0, 0.8, 0)), 0.85F).gaze(KAMU + 1, 6, CutList.at(at.add(0, size * 0.95, 0)), 0.85F, 3, 0.3F).gaze(NOMU, 5, CutList.at(at.add(0, size * 0.8, 0)), 0.8F, -2, 0).gaze(MODORU + 1, 7, () -> ko.at("body"), 0.75F, 3, 0).gaze(HAKU - 3, 5, k.me(0, 1.2, 4), 0.8F, 0, 0.4F).gaze(OWARI - 6, 8, null, 0);
        k.play();
    }
}
