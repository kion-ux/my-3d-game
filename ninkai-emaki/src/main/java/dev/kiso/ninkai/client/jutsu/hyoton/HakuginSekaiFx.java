package dev.kiso.ninkai.client.jutsu.hyoton;

import dev.kiso.ninkai.client.camera.CutList;
import dev.kiso.ninkai.client.fx.Curve;
import dev.kiso.ninkai.client.fx.FxAnchor;
import dev.kiso.ninkai.client.fx.FxCapture;
import dev.kiso.ninkai.client.fx.FxContext;
import dev.kiso.ninkai.client.fx.FxDraw;
import dev.kiso.ninkai.client.fx.FxGround;
import dev.kiso.ninkai.client.fx.FxPath;
import dev.kiso.ninkai.client.fx.FxRegistry;
import dev.kiso.ninkai.client.fx.FxScreen;
import dev.kiso.ninkai.client.fx.FxStyle;
import dev.kiso.ninkai.client.fx.stage.Sky;
import dev.kiso.ninkai.client.fx.stage.SkyTone;
import dev.kiso.ninkai.client.fx.stage.Sakuga;
import dev.kiso.ninkai.client.fx.stage.Stage;
import dev.kiso.ninkai.client.jutsu.CoreCurve;
import dev.kiso.ninkai.jutsu.JutsuRank;
import dev.kiso.ninkai.jutsu.pack.hyoton.HakuginSekai;
import dev.kiso.ninkai.sound.NkSounds;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import org.joml.Vector3f;

/**
 * 白銀世界。
 * 題: 氷の五重塔と、ひとつだけ赤い椿。
 * 流れ: 柏手(3) → 霜の羽が地を走り、木も敵も凍る(〜54) → 塔が一重ずつ育つ(54〜104) → 音のない世界を二歩(104〜130) → 背を向け、拍子木(142) → 雫・椿・塔に罅(147〜166) → 砕ける(167) → 天の柱と幻日、戻ってくる色。
 * 見せ場: 三人称は、氷の中の敵の肩越しに、小さな術者と、その背に立つ43ブロックの塔。一人称は、敵の向こうに塔が育ち、宙に止まった雪の間から見上げる。
 */
final class HakuginSekaiFx {
    private static final int CLAP = HakuginSekai.CLAP, KUDAKE = HakuginSekai.KUDAKE, TOU = 46, KANE = TOU + 43, END = KUDAKE + 74;
    private static final double SPEED = HakuginSekai.SPEED;
    static final SkyTone GIN = SkyTone.of(0x131C2C, 0x4F6A86, 0xDCE8F0).glow(0xFAFDFF, 0.50F).streak(0xB9D2E4, 0.05F).cloud(0, 0x46658A, 0xDDEEFA).stars(0.06F).land(0xC6DAEC, 0.72F, 0.22F).dim(0.04F).haze(0.42F);
    private static final Map<Integer, Sekai> NOW = new HashMap<>();
    private static final int GLOW = 0xCFE8FF;

    private HakuginSekaiFx() {}

    static void register() {
        FxRegistry.register("hyoton/hakugin_sekai/call", c -> new Sekai(c).start());
        FxRegistry.register("hyoton/hakugin_sekai/kudake", c -> {
            Sekai w = c.entity() == null ? null : NOW.get(c.entity().getId());
            if (w != null) w.kudaku();
        });
        FxRegistry.register("hyoton/hakugin_sekai/toraware", HakuginSekaiFx::toraware);
    }

    /** at から to へ、壁に当たるまでの距離（最大 max）。葉は数えない */
    static double room(FxContext c, Vec3 at, Vec3 to, double max) {
        HitResult r = c.level.clip(new ClipContext(at, at.add(to.scale(max)), ClipContext.Block.VISUAL, ClipContext.Fluid.NONE, CollisionContext.empty()));
        return r.getType() == HitResult.Type.MISS || c.level.getBlockState(BlockPos.containing(r.getLocation().add(to.scale(0.1)))).is(BlockTags.LEAVES) ? max : r.getLocation().distanceTo(at);
    }

    static Vec3 ground(FxContext c, Vec3 p, double up, double down) {
        HitResult r = c.level.clip(new ClipContext(p.add(0, up, 0), p.add(0, -down, 0), ClipContext.Block.COLLIDER, ClipContext.Fluid.ANY, CollisionContext.empty()));
        return r.getType() == HitResult.Type.MISS ? p : r.getLocation();
    }

    // ------------------------------------------------------------ 世界

    private static final class Sekai {
        final FxContext c;
        final Vec3 at, f, right, foe, base, facing, flower, bead, petalUp;
        final boolean one;
        final float size;
        final int seed;
        final Touba tou;
        final FxGround land;
        final float[] g = new float[7];
        final Juhyou juhyou;
        final Tsubaki tsubaki;
        final FxStyle ice = Touba.hada(), yuki = Touba.yuki(), clear = Koori.usu(), leaf = Touba.yuki().solid(false), crackLine = FxStyle.strip().ramp(Koori.SHIMO).heat(1.4F).bloom(1).soft(0).glow(0.75F), crackDark = FxStyle.strip().ramp(Koori.ATSUI).heat(0.25F).bloom(0).soft(0).glow(0);
        final float[][] hibi;
        final Kata wIce = new Kata(), wYuki = new Kata();
        final FxStyle niji = Koori.niji();
        Kudake kIce, kYuki, kLeaf;
        float age, broken = -1;
        Sky sky;
        FxScreen.Mode iro;

        Sekai(FxContext c) {
            this.c = c;
            seed = c.raw.seed() & 1023;
            Entity e = c.entity();
            at = ground(c, e == null ? c.pos : e.position(), 0.6, 8);
            Vec3 d = c.dir.multiply(1, 0, 1);
            f = d.lengthSqr() < 1e-4 ? new Vec3(1, 0, 0) : d.normalize();
            right = new Vec3(-f.z, 0, f.x);
            foe = c.target;
            one = e != null && c.mine() && FxAnchor.firstPerson(e);
            // 三人称では術者の背後に、一人称では敵の向こうに立つ。壁や天井があれば、収まる大きさまで縮む
            Vec3 way = one ? f : f.scale(-1), chest = at.add(0, 1.4, 0);
            double deep = room(c, chest, way, 46), up = room(c, at.add(way.scale(Math.min(12, deep * 0.6))).add(0, 2, 0), new Vec3(0, 1, 0), 46);
            float s = (float) Mth.clamp(Math.min(up + 2, 46) / 44, 0.16, 1);
            s = (float) Mth.clamp(Math.min(s, deep / (one ? 27 : 25)), 0.16, 1);
            size = s;
            double away = one ? Math.min(Math.max(deep - 9.5 * s, 9 * s + 4), Math.max(30 * s + 4, foe.subtract(at).horizontalDistance() + 20 * s)) : 9.5 * s + 17.5 * s;
            base = ground(c, at.add(way.scale(away)), 8, 14).subtract(0, 0.05, 0);
            facing = one ? f.scale(-1) : f;
            land = FxGround.around(c.level, at, 27);
            tou = new Touba(seed);
            hibi = tou.crack();
            juhyou = new Juhyou(c, at, 25, CLAP, SPEED, 520);
            tsubaki = new Tsubaki(seed);
            // 椿は合わせた手のわき、術者の歩く道をふさがない所に止まる。一人称では右下へ寄せて的を隠さない
            flower = at.add(f.scale(one ? 1.35 : 0.88)).add(right.scale(one ? 0.50 : 0.76)).add(0, one ? 1.34 : 1.24, 0);
            // 雫は、背を向け終えた術者の目の前に浮く
            bead = at.add(f.scale(0.92)).add(right.scale(-0.26)).add(0, 1.56, 0);
            petalUp = (one ? f.scale(-0.75).add(right.scale(-0.25)).add(0, 0.45, 0) : right.scale(0.75).add(f.scale(0.30)).add(0, 0.55, 0)).normalize();
        }

        boolean over() {
            return broken >= 0;
        }

        void start() {
            Entity e = c.entity();
            if (e != null) NOW.put(e.getId(), this);
            Vec3 top = base.add(0, 34 * size, 0), sunAt = base.add(facing.scale(-14 * size)).add(0, 30 * size, 0);
            sky = Stage.sky(at, 150, GIN, 26, KUDAKE + 6, 70).glowAt(sunAt);
            Stage.shine(() -> sunAt, 120, GLOW, 0.55F, 30, KUDAKE - 24, 40);
            if (c.mine()) {
                Stage.quiet(KUDAKE + 50);
                Shijima.fall(c, 34, KUDAKE - 1, 0.10F, this::over);
                for (int t : new int[]{100, 116, 132, 148}) c.after(t, () -> {
                    if (!over()) Sakuga.sound("hyoton.hakugin_sekai.kodou", 1);
                });
                for (int t : new int[]{100, 116, 132}) c.after(t, () -> {
                    if (!over() && one) FxScreen.vignette(0x0A1A33, 0.32F, 2, 9);
                });
                c.after(18, () -> FxScreen.frost(one ? 0.55F : 0.28F, KUDAKE - 24, 40));
                c.after(HakuginSekai.AYUMI + 38, () -> {
                    if (!over()) Sakuga.sound("hyoton.hakugin_sekai.hyoushigi", 1);
                });
            }
            // 色が失われる。残るのは銀と、ひとつの赤
            if (net.minecraft.client.Minecraft.getInstance().gameRenderer.getMainCamera().getPosition().distanceTo(at) < 40) {
                iro = FxScreen.mode(FxScreen.Grade.FROST, 34, KUDAKE - 28, 60);
                iro.power = 0.60F;
                iro.red = 1;
            }
            clap();
            shimo();
            scene();
            c.after(KANE, () -> {
                if (over()) return;
                Stage.bloom(c, () -> top, 120, GLOW, 0.45F, 5, 26, 30);
            });
            if (e instanceof LivingEntity who) {
                ayumi(who);
                if (!one) noki();
                cuts(who);
            }
        }

        // -------------------------------------------------------- 柏手と霜

        void clap() {
            Vec3 hands = at.add(f.scale(0.55)).add(0, 1.3, 0);
            c.after(CLAP, () -> {
                NkSounds.play(c.level, hands, "hyoton.hakugin_sekai.kashiwade", 3F, 1F);
                NkSounds.play(c.level, at, "hyoton.hakugin_sekai.shimo", 2.4F, 1F);
                if (c.mine()) FxScreen.shake(0.25F, 6);
                FxStyle ring = FxStyle.ring(0.90F, 0.05F).ramp(Koori.SHIMO).glow(0.5F).bloom(0.6F).soft(0), thin = FxStyle.ring(0.94F, 0.025F).ramp(Koori.SHIMO).glow(0.5F).bloom(0.4F).soft(0);
                FxStyle wall = FxStyle.tile("koori", "noise").uvA(26, 0.7F).uvB(5, 0.3F).ramp(Koori.USUI).heat(1.3F).glow(0.15F).bloom(0.3F).lit(0).soft(0.8F).edge(0, 0.34F).alpha(0.62F), powder = FxStyle.tile("smoke", "noise").uvA(15, 1).scrollA(0, 0.02F).uvB(4, 0.5F).calm(0.45F).ramp(Koori.KEMURI).glow(0).bloom(0).lit(0.4F).soft(1).edge(0, 0.45F);
                FxGround gr = land;
                c.draw(26, (d, t, age) -> {
                    float r = (float) (age * SPEED) + 0.6F, dim = 1 - t * t;
                    // 音の輪: 手から縦と横に開く二つの輪と、空気の歪み
                    if (age < 9) {
                        float k = CoreCurve.out(age / 9);
                        d.at(hands).face(f).quad(ring.alpha(1 - k), 0.3F + 3.4F * k, 0.3F + 3.4F * k);
                        d.at(hands).face(f).quad(thin.alpha(1 - k), 0.2F + 5.2F * k, 0.2F + 5.2F * k);
                        d.warpRing(hands, 1 + 7 * k, 0.8F, 0.16F, 0.8F * (1 - k));
                    }
                    // 地を走る霜の壁: 低い氷の波と、その前を行く粉雪
                    d.groundRing(powder.alpha(0.75F * dim).erode(0.25F + 0.5F * t), at, r + 0.2F, r + 1.6F, 1.1F + 0.7F * t, gr);
                    d.groundRing(wall.alpha(0.62F * dim).erode(0.55F * t), at, r - 0.5F, r + 0.45F, 0.75F + 0.35F * Mth.sin(age), gr);
                });
            });
            // 椿がひとつ、落ちてきて、宙で止まる
            c.draw(KUDAKE + 70, (d, t, age) -> {
                if (over() && broken + 60 < age) return;
                float fall = CoreCurve.clamp(age / CLAP), y = 1.25F * (1 - fall * fall), frost = CoreCurve.smooth((age - CLAP) / 16);
                float stop = age < CLAP ? 0 : 0.05F * (float) (Math.exp(-(age - CLAP) * 0.3) * Math.sin((age - CLAP) * 0.9));
                Vec3 p = flower.add(0, y + stop, 0);
                float spin = 24 + 0.10F * age + (1 - fall) * 160, sz = one ? 0.17F : 0.18F;
                Vec3 sun = sun(age);
                boolean yori = !one && age > KUDAKE - 22;
                if (!over()) tsubaki.draw(d, p, petalUp, spin, sz, frost, yori, clear.alpha(one ? 0.36F : yori ? 0.09F : 0.26F).erode(0), sun);
                if (!over() && age > KUDAKE - 13) hanaHibi(d, p, sz, CoreCurve.clamp((age - KUDAKE + 13) / 3));
                else tsubaki.drawBroken(d, p, petalUp, spin, sz, age - broken, clear.alpha(0.55F), sun);
            });
        }

        /** 椿の殻に走る罅。花の芯から縁へ、三筋 */
        void hanaHibi(FxDraw d, Vec3 p, float sz, float run) {
            Vec3 a = petalUp, b = a.cross(new Vec3(0, 1, 0)).normalize(), u = b.cross(a);
            for (int i = 0; i < 3; i++) {
                double an = 0.6 + i * 2.2;
                Vec3 q = p.add(a.scale(sz * 1.10));
                for (int j = 1; j <= 5; j++) {
                    if (j > run * 5 + 0.01) break;
                    double k = j / 5.0, w = an + 0.55 * (Koori.hash(seed + i * 11 + j) - 0.5);
                    Vec3 n = p.add(a.scale(sz * (1.12 - 0.62 * k * k))).add(b.scale(Math.cos(w) * sz * 1.18 * k)).add(u.scale(Math.sin(w) * sz * 1.18 * k));
                    d.beam(crackLine.bias(0.05F), q, n, 0.0065F * (1.3F - 0.6F * (float) k));
                    q = n;
                }
            }
        }

        /** きらめきの光の向き。ゆっくり巡るので、止まった世界でも氷だけが瞬く */
        Vec3 sun(float age) {
            double a = 0.5 + age * 0.012;
            return facing.scale(-0.45).add(new Vec3(-facing.z, 0, facing.x).scale(0.9 * Math.sin(a))).add(0, 0.75, 0).normalize();
        }

        /** 地面を走る霜の羽 */
        void shimo() {
            int life = KUDAKE + 40;
            // 足元の大きな株と、前へ走る羽の列
            c.after(CLAP, () -> Koori.hana(c, at.add(f.scale(0.3)), 3.4F, 0, 9, life));
            float yaw = (float) Math.toDegrees(Math.atan2(-f.x, -f.z));
            FxStyle run = FxStyle.sprite("shimo_hashiri").ramp(Koori.SHIMO).glow(0.10F).lit(0.30F);
            for (int i = 0; i < 16; i++) {
                float ahead = 1.4F + i * 1.25F, side = (Koori.hash(seed + i) - 0.5F) * 3.4F, yw = yaw + (Koori.hash(seed + i * 3) - 0.5F) * 50 + side * 8, sz = 1.1F + 0.8F * Koori.hash(seed + i * 5);
                boolean stay = stays(ahead, side);
                Vec3 p = floor(at.add(f.scale(ahead)).add(right.scale(side)));
                c.draw(CLAP + (int) (ahead / SPEED), life, (d, t, age) -> d.decal(etched(run, age, stay).erode(1 - Koori.smoothOut(age / 9)), p, sz, yw, 1.4F));
            }
            for (int i = 0; i < 46; i++) {
                double r = 3 + 19 * Math.sqrt((i + 0.5) / 46), a = i * 2.39996 + c.random.nextDouble() * 0.7;
                Vec3 p = floor(at.add(Math.cos(a) * r, 0, Math.sin(a) * r));
                FxStyle st = Koori.shimo(c.random.nextInt(3));
                float yw = c.rand(0, 360), sz = c.rand(1.2F, 2.5F);
                c.draw(CLAP + (int) (r / SPEED), life, (d, t, age) -> d.decal(etched(st, age, false).erode(1 - Koori.smoothOut(age / 10)), p, sz, yw, 1.4F));
            }
            // 葉が凍る小さな鈴の音
            int n = 0;
            for (Juhyou.Ha h : juhyou.ha) if (n++ % 9 == 0 && n < 200) c.after((int) h.when(), () -> NkSounds.play(c.level, h.at(), "hyoton.hakugin_sekai.chirin", 0.55F, 0.8F + 0.7F * c.random.nextFloat()));
            // 前へ走る粉と、逃げる冷気
            c.emit("ice_dust").ramp(Koori.SHIMO).glow(0.5F).bloom(0.5F).at(at.add(0, 0.2, 0)).ring(1, 0.6F).outward().speed(0.7F, 1.15F).lift(0.03F).drag(0.965F).life(16, 28).size(0.05F, 0.14F).alpha(Curve.HOLD_FADE).after(CLAP).burst(60);
        }

        /** 道や石畳のように、雪に変わらない地面か */
        boolean stays(float ahead, float side) {
            Vec3 p = floor(at.add(f.scale(ahead)).add(right.scale(side)));
            BlockPos b = BlockPos.containing(p.x, p.y - 0.05, p.z);
            return !c.level.getBlockState(b).isCollisionShapeFullBlock(c.level, b);
        }

        /** 霜の羽は白く走り、下が雪になると、雪に彫られた薄青い紋になって残る */
        FxStyle etched(FxStyle s, float age, boolean stay) {
            float k = CoreCurve.smooth((age - 13) / 7);
            return stay ? s.heat(1.02F).alpha((1 - 0.25F * k) * fadeEnd()) : s.heat(1.08F - 0.60F * k).alpha((1 - 0.52F * k) * fadeEnd());
        }

        Vec3 floor(Vec3 p) {
            return new Vec3(p.x, land.height(p.x, p.z), p.z);
        }

        float fadeEnd() {
            return over() ? Mth.clamp(1 - (age - broken - 40) / 28, 0, 1) : 1;
        }

        // -------------------------------------------------------- 塔と、止まった雪

        void scene() {
            for (int i = 0; i < 5; i++) {
                int k = i;
                c.after(TOU + 6 + i * 7, () -> {
                    if (over()) return;
                    Vec3 p = base.add(0, (Touba.floor(k) + 5.2) * size, 0);
                    NkSounds.play(c.level, base.lerp(at, 0.5), "hyoton.hakugin_sekai.sodatsu", 4F, 0.74F + 0.09F * k);
                    FxScreen.shake(0.26F + 0.03F * k, 6, at, 70);
                    // 軒が開く勢いで、氷の粉が四方へ飛ぶ
                    c.emit("smoke_poof").ramp(Koori.KEMURI).glow(0).lit(0).bloom(0.05F).soft(2).at(p).ring(5.5F * size, 1).outward().speed(0.10F * size, 0.34F * size).lift(0.01F).drag(0.90F).life(16, 30).size(1.3F * size, 2.7F * size).sizeCurve(Curve.of(0, 0.4F, 0.4F, 1, 1, 1.5F)).heat(1.05F).alpha(0.75F, Curve.HOLD_FADE).erode(Curve.of(0, 0, 0.4F, 0.2F, 1, 1)).rotation(0, 360).after(3).burst(12);
                    c.emit("ice_shard").ramp(Koori.USUI).glow(0.4F).bloom(0.4F).lit(0).at(p).ring(7 * size, 1).outward().speed(0.15F * size, 0.5F * size).lift(0.12F).gravity(0.035F).drag(0.97F).life(24, 44).size(0.12F, 0.42F).spin(-20, 20).rotation(0, 360).pickFrame().after(3).burst(18);
                });
            }
            c.after(TOU, () -> {
                if (over()) return;
                FxScreen.shake(0.4F, 14, at, 70);
                Koori.yukikemuri(c, base, 8.5F * size, 18, 0.5F * size);
                NkSounds.play(c.level, base.lerp(at, 0.5), "hyoton.hakugin_sekai.jihibiki", 4F, 1F);
            });
            c.after(KANE + 2, () -> {
                if (!over()) NkSounds.play(c.level, base.lerp(at, 0.6), "hyoton.hakugin_sekai.sourin", 4F, 1F);
            });
            FxStyle halo = FxStyle.sprite("gennichi").ramp(Koori.SHIMO).glow(0.85F).bloom(0.5F).lit(0).soft(0);
            FxStyle[] kes = new FxStyle[5];
            for (int i = 0; i < 5; i++) kes[i] = Koori.rikka(i);
            Yuki[] flakes = flakes();
            c.draw(END, (d, t, now) -> {
                age = now;
                float gone = over() ? now - broken : 0;
                Vec3 sun = sun(now), away = base.add(facing.scale(-60 * size)).add(0, 21 * size, 0);
                // 幻日: 塔の頂の後ろに開く暈。砕けた後は、そこに日の柱だけが残る
                float hi = CoreCurve.smooth((now - KANE - 2) / 14) * (over() ? 0.62F + 0.28F * CoreCurve.smooth(gone / 14) : 0.52F) * (1 - CoreCurve.smooth((now - END + 26) / 24));
                if (hi > 0.01F) d.billboard(halo.alpha(hi).heat(over() ? 1.25F : 1.0F), away, (72 + 6 * CoreCurve.out((now - KANE) / 40)) * Math.max(0.5F, size), 0);
                // 凍った葉
                if (!over()) {
                    juhyou.freeze(now, 0);
                    Koori.facets(d.at(at), leaf, juhyou.kata, sun, 0);
                } else if (kLeaf != null) kLeaf.draw(d.at(at), leaf, gone, 0.1F, 0, 1, 0, 0);
                // 塔
                if (!over()) {
                    grow(now);
                    float run = CoreCurve.clamp((now - KUDAKE + 9) / 8);
                    tou.draw(d, base, facing, size, g, now, ice.heat(1.20F + 0.35F * run + 0.6F * growFlash(now)), yuki, sun, 1.1F);
                    if (run > 0) crack(d, run);
                } else if (kIce != null) {
                    d.at(base).face(facing).scale(size);
                    kYuki.draw(d, yuki.erode(CoreCurve.clamp((gone - 26) / 24)), gone, 0, 0, 1, 0, 0);
                    kIce.draw(d, ice.heat(1.26F).erode(CoreCurve.clamp((gone - 48) / 26)), gone, 0.9F, (float) sun.x, (float) sun.y, (float) sun.z, 2.0F);
                    kIce.niji(d, niji.alpha(0.9F).erode(CoreCurve.clamp((gone - 48) / 26)), 2, 0.09F);
                }
                // 雪あかり: 色を失った世界でも、術者の顔だけは沈ませない
                if (c.entity() != null && !one) {
                    float lamp = CoreCurve.smooth((now - 24) / 20) * (over() ? 1 - CoreCurve.clamp(gone / 30) : 1);
                    Vec3 who = c.entity().getPosition(d.partial()).add(0, 1.7, 0);
                    d.light(who.add(f.scale(-1.7)).add(right.scale(-0.7)), 4.6F, 0xFFE9DC, 1.5F * lamp);
                    d.light(who.add(f.scale(1.9)).add(right.scale(0.8)), 4.6F, 0xFFF0E6, 1.2F * lamp);
                }
                for (Yuki y : flakes) y.draw(d, kes[y.kind], now, over() ? gone : -1);
                shizuku(d, now, sun);
                kagami(d, now, sun);
            });
            // 止まった空気の中の、光の粒
            c.emit(FxStyle.flare()).ramp(Koori.SHIMO).glow(1).bloom(0.9F).lit(0).at(at.add(f.scale(3)).add(0, 3, 0)).box(15, 3.6F, 15).speed(0, 0.003F).life(20, 50).size(0.03F, 0.085F).alpha(Curve.BELL).after(24).rate(3.4F, KUDAKE - 30);
            LivingEntity who = c.entity() instanceof LivingEntity l ? l : null;
            for (int i = 26; i < KUDAKE; i += 24) c.after(i, () -> {
                if (who != null && !over()) Koori.iki(c, who.getEyePosition().add(f.scale(one ? 0.5 : 0.32)).add(0, one ? -0.34 : -0.12, 0), f, one ? 0.20F : 0.30F);
            });
        }

        /** 今の tick の育ち具合。どの重も、閉じた蕾のように立ち上がってから屋根が行き過ぎて開く */
        void grow(float now) {
            g[6] = CoreCurve.back((now - TOU) / 7);
            for (int i = 0; i < 5; i++) {
                float k = (now - TOU - 6 - i * 7) / 9.5F;
                g[i] = k <= 0 ? 0 : k >= 1 ? 1 : k < 0.55F ? k : Math.min(1.10F, 0.55F + (k - 0.55F) * 1.45F - 0.45F * Math.max(0, k - 0.80F) * 1.0F);
                if (k >= 1 && k < 1.9F) g[i] = 1 + 0.10F * (float) Math.exp(-(k - 1) * 4) * Mth.cos((k - 1) * 9);
            }
            g[5] = CoreCurve.back((now - KANE) / 6);
        }

        float growFlash(float now) {
            float k = (now - TOU - 6) % 7 / 7;
            return now > TOU + 6 && now < KANE + 7 ? (1 - k) * 0.5F : 0;
        }

        final FxPath path = new FxPath();

        void crack(FxDraw d, float run) {
            float head = 1 - (1 - run) * (1 - run) * 0.6F - 0.4F * (1 - run);
            Touba.trace(path, hibi, base, facing, size, head, 0.30F * size);
            d.ribbon(crackDark.bias(0.4F), path);
            Touba.trace(path, hibi, base, facing, size, head, 0.17F * size);
            d.ribbon(crackLine.bias(0.8F), path);
            // 枝: 幹が通り過ぎた後から横へ
            for (int i = 2; i < hibi.length - 2; i++) {
                float a = head * (hibi.length - 1) - i;
                if (a <= 0) continue;
                float k = Math.min(1, a / 3), sg = i % 2 == 0 ? 1 : -1, l = (1.2F + 2.6F * Koori.hash(seed + i * 5)) * size * k;
                Vec3 p = world(hibi[i]), q = p.add(new Vec3(facing.z, 0, -facing.x).scale(sg * l)).add(0, (Koori.hash(seed + i * 9) - 0.6F) * l, 0), m = p.lerp(q, 0.5).add(0, 0.25 * l * (Koori.hash(seed + i) - 0.5), 0);
                d.beam(crackLine, p, m, 0.10F * size);
                d.beam(crackLine, m, q, 0.055F * size);
            }
            Vec3 tip = path.size() > 0 ? path.point(path.size() - 1) : base;
            d.light(tip, 14 * size, GLOW, 2.2F);
        }

        Vec3 world(float[] p) {
            return base.add((facing.z * p[0] + facing.x * p[2]) * size, p[1] * size, (-facing.x * p[0] + facing.z * p[2]) * size);
        }

        // -------------------------------------------------------- 雫（世界を逆さに映す一粒）

        private final Kata tiny = new Kata(), tinyYuki = new Kata();
        private Kudake kBead;
        private final FxStyle soko = FxStyle.ring(0.48F, 0.50F).ramp(Koori.ATSUI).heat(0.34F).glow(0).bloom(0).lit(0).soft(0), fuchi = FxStyle.ring(0.88F, 0.09F).ramp(Koori.SHIMO).glow(0.35F).bloom(0.5F).lit(0).soft(0), hoshi = FxStyle.flare().ramp(Koori.SHIMO).glow(1).bloom(0.8F).lit(0).soft(0);
        private final Kata shell = new Kata().sheet(1.6F).paint(1, 1, 1).lathe(0, 0, 9, 0, 0.02F, -1, 0.42F, -0.90F, 0.80F, -0.58F, 0.98F, -0.10F, 0.86F, 0.42F, 0.52F, 0.86F, 0.20F, 1.24F, 0.02F, 1.62F);

        void shizuku(FxDraw d, float now, Vec3 sun) {
            float in = CoreCurve.smooth((now - 118) / 12);
            if (one || in <= 0 || over() && now - broken > 26) return;
            float r = 0.115F;
            float gone = over() ? now - broken : now >= KUDAKE - 18 ? 0 : -1;
            Vec3 p = bead;
            if (!over()) {
                if (tiny.n == 0) {
                    grow(KUDAKE - 20);
                    tou.collect(tiny, tinyYuki, g);
                }
                // 中に逆さの塔と、逆さの雪原。縁は光を集めて白い
                Vec3 eye = net.minecraft.client.Minecraft.getInstance().gameRenderer.getMainCamera().getPosition();
                d.billboard(soko.alpha(0.88F * in), p.add(p.subtract(eye).normalize().scale(r * 0.9)), r * 1.24F, 0);
                d.billboard(fuchi.alpha(0.95F * in), p, r * 1.10F, 0);
                d.billboard(hoshi.alpha(in), p.add(0, r * 0.45, 0).add(right.scale(-r * 0.42)), r * 0.42F, 0);
                d.at(p.add(0, r * 0.66, 0)).face(facing).rotZ(180).scale(r * 1.18F / Touba.H);
                Koori.facets(d, Touba.hada().bias(0.03F), tiny, sun, 0.8F);
                Koori.facets(d, Touba.yuki().bias(0.03F), tinyYuki, sun, 0);
                d.at(p).rotY(now * 0.15F).scale(r);
                Koori.facets(d, clear.alpha(0.30F).erode(1 - in).bias(0.12F), shell, sun, 2.0F);
                float w = now - (KUDAKE - 19);
                if (w > 0) {
                    Vec3 cam = net.minecraft.client.Minecraft.getInstance().gameRenderer.getMainCamera().getPosition(), v = cam.subtract(p).normalize(), s = new Vec3(-v.z, 0, v.x).normalize();
                    float k = Math.min(1, w / 2.2F);
                    Vec3 q = p.add(v.scale(r * 1.02)).add(0, r * 1.1, 0);
                    for (int i = 0; i < 7; i++) {
                        if (i > k * 7) break;
                        Vec3 n = q.add(s.scale(r * 0.75 * (Koori.hash(seed + i * 3) - 0.5))).add(0, -r * 0.34, 0);
                        d.beam(crackLine.bias(0.3F), q, n, r * 0.055F);
                        if (i % 2 == 1) d.beam(crackLine, q, q.add(s.scale(r * (i % 4 == 1 ? 0.7 : -0.7))).add(0, -r * 0.2, 0), r * 0.03F);
                        q = n;
                    }
                }
            } else {
                if (kBead == null) {
                    kBead = new Kudake(shell, 0.4F, 90, seed, (x, y, z, i, o) -> {
                        o[0] = x * 0.10F;
                        o[1] = 0.05F + y * 0.05F;
                        o[2] = z * 0.10F;
                    });
                }
                kBead.draw(d.at(p).scale(r), clear.alpha(0.6F).erode(CoreCurve.clamp((gone - 12) / 12)), gone, 1, (float) sun.x, (float) sun.y, (float) sun.z, 2);
            }
        }

        // -------------------------------------------------------- 二歩の足元と、氷に映る顔

        private final FxStyle oku = FxStyle.tile("koori", "noise").uvB(0.4F, 0.4F).ramp(Koori.ATSUI).heat(0.50F).glow(0.02F).bloom(0).lit(0).soft(0).alpha(0.90F).edgeSoft(0.1F);
        private final Kata ita = new Kata().sheet(0.5F), kazari = new Kata();
        private Vec3 mirror, normal;

        void ayumi(LivingEntity who) {
            for (int i = 0; i < 2; i++) {
                int i0 = i;
                double go = i == 0 ? 0.62 : 1.45, side = i == 0 ? 0.13 : -0.13;
                c.after(HakuginSekai.AYUMI + (i == 0 ? 5 : 15), () -> {
                    if (over()) return;
                    Vec3 p = floor(at.add(f.scale(go)).add(right.scale(side)));
                    // 踏んだ所から霜の花が開く。二歩だけの音
                    // 白い雪の上でも見えるよう、深い青緑の線で
                    FxStyle ao = Koori.shimo(i0).ramp(Koori.ATSUI).heat(0.52F).glow(0).lit(0.2F), wa = FxStyle.ring(0.90F, 0.05F).ramp(Koori.ATSUI).heat(0.55F).glow(0).lit(0.2F);
                    float yaw = c.rand(0, 360);
                    c.draw(KUDAKE - HakuginSekai.AYUMI, (d, t, age) -> {
                        d.decal(ao.erode(1 - Koori.smoothOut(age / 5)).alpha(1 - CoreCurve.smooth((t - 0.8F) / 0.2F)), p, 1.15F, yaw, 0.8F);
                        if (age < 9) d.decal(wa.alpha(1 - age / 9), p, 0.3F + 1.6F * CoreCurve.out(age / 9), 0, 0.8F);
                    });
                    c.emit(FxStyle.flare()).ramp(Koori.SHIMO).glow(1).bloom(1).lit(0).at(p.add(0, 0.06, 0)).ring(0.22F, 0.1F).outward().speed(0.015F, 0.05F).lift(0.02F).drag(0.92F).life(12, 24).size(0.02F, 0.05F).alpha(Curve.BELL).burst(14);
                    if (c.mine()) Sakuga.sound("hyoton.hakugin_sekai.chirin", 0.8F + 0.25F * (float) go);
                });
            }
            // 道のわきに立つ氷の板。面の向きは、目と板とカメラで決まる
            mirror = at.add(f.scale(2.30)).add(right.scale(-0.90)).add(0, 1.55, 0);
            Vec3 a = at.add(f.scale(1.1)).add(0, 1.55, 0).subtract(mirror).normalize(), b = eyeAt().subtract(mirror).normalize();
            normal = a.add(b).multiply(1, 0, 1).normalize();
            float[][] w = {{-1.62F, 0.62F}, {-0.7F, 0.80F}, {0.35F, 0.72F}, {0.95F, 0.46F}, {1.35F, 0.10F}};
            for (int i = 0; i + 1 < w.length; i++) {
                float y0 = w[i][0], y1 = w[i + 1][0], x0 = w[i][1], x1 = w[i + 1][1], lean = 0.05F * i;
                ita.paint(1, 1, 1).quad(-x0 + lean, y0, 0, x0 + lean, y0, 0, x1 + lean, y1, 0, -x1 + lean, y1, 0);
                for (int sd = -1; sd <= 1; sd += 2) kazari.sheet(0.7F).paint(1, 1.7F, 1).quad(sd * x0 + lean, y0, 0.02F, sd * (x0 + 0.10F) + lean, y0, -0.14F, sd * (x1 + 0.07F) + lean, y1, -0.14F, sd * x1 + lean, y1, 0.02F);
            }
        }

        Vec3 eyeAt() {
            return at.add(f.scale(1.90)).add(right.scale(0.35)).add(0, 1.62, 0);
        }

        void kagami(FxDraw d, float now, Vec3 sun) {
            float t = now - HakuginSekai.AYUMI - 9;
            if (one || mirror == null || t < -1 || t > 12 || over() || !(c.entity() instanceof LivingEntity who)) return;
            Vec3 ent = who.getPosition(d.partial()), rel = ent.subtract(mirror), side = new Vec3(normal.z, 0, -normal.x), eye = net.minecraft.client.Minecraft.getInstance().gameRenderer.getMainCamera().getPosition().subtract(mirror);
            d.at(mirror).face(normal);
            Koori.facets(d, oku, ita, sun, 0);
            FxCapture cap = FxCapture.entity(who, d.partial());
            if (!cap.isEmpty()) {
                FxStyle utsuri = FxStyle.ghost(cap.texture).ramp(Koori.USUI).heat(1.25F).glow(0.10F).bloom(0.15F).alpha(0.92F).edgeSoft(0.2F);
                double en = eye.dot(normal);
                d.at(mirror).matrix().reflect((float) normal.x, (float) normal.y, (float) normal.z, 0).translate((float) rel.x, (float) rel.y, (float) rel.z);
                d.captured(utsuri, cap, (x, y, z) -> {
                    // 板の縁からはみ出す所は映さない
                    Vec3 v = rel.add(x, y, z);
                    double vn = v.dot(normal);
                    Vec3 m = v.subtract(normal.scale(2 * vn)), hit = eye.lerp(m, en / Math.max(0.05, en + vn));
                    double u = Math.abs(hit.dot(side)), h = hit.y;
                    return (float) Mth.clamp(Math.max((u - 0.62 + Math.max(0, h - 0.3) * 0.5) / 0.14, (Math.abs(h + 0.15) - 1.35) / 0.14), 0, 1);
                });
            }
            d.at(mirror.add(normal.scale(0.01))).face(normal);
            Koori.facets(d, clear.alpha(0.24F).erode(0), ita, sun, 1.2F);
            Koori.facets(d, clear.alpha(0.85F), kazari, sun, 1.6F);
            // 縁から内へ育つ霜の羽
            for (int i = 0; i < 6; i++) {
                int sd = i % 2 == 0 ? 1 : -1;
                d.at(mirror.add(normal.scale(0.02))).face(normal).move(sd * (0.60 - 0.05 * i), -1.15 + 0.42 * i, 0).rotZ(sd * (58 + 9 * i)).quad(Koori.shimo(i).heat(1.15F).alpha(0.9F).erode(1 - 0.75F * Koori.smoothOut((t + 3) / 9)), 0.42F, 0.42F);
            }
        }

        /** 軒の氷柱が、ひとつずつ鳴る。鳴った先に小さな音の輪 */
        void noki() {
            FxStyle wa = FxStyle.ring(0.90F, 0.05F).ramp(Koori.SHIMO).glow(0.7F).bloom(0.7F).lit(0).soft(0);
            for (int i = 0; i < 4; i++) {
                double sd = (i % 2 == 0 ? 1 : -1) * (0.7 + 0.75 * i);
                Vec3 p = base.add(facing.scale(9.0 * size)).add(new Vec3(-facing.z, 0, facing.x).scale(sd * size)).add(0, 5.25 * size, 0);
                float pitch = 0.9F + 0.16F * i;
                c.after(HakuginSekai.AYUMI + 19 + i * 2, () -> {
                    if (over()) return;
                    if (c.mine()) Sakuga.sound("hyoton.hakugin_sekai.chirin", pitch);
                    c.draw(9, (d, t, age) -> {
                        float k = CoreCurve.out(t);
                        d.billboard(wa.alpha(1 - t), p, (0.15F + 1.1F * k) * size, 0);
                        d.billboard(hoshi.alpha(1 - t), p, 0.8F * size * (1 - 0.6F * t), 0);
                        d.light(p, 5 * size, GLOW, 1.2F * (1 - t));
                    });
                });
            }
        }

        // -------------------------------------------------------- 宙に止まった雪

        private Yuki[] flakes() {
            Yuki[] a = new Yuki[118];
            for (int i = 0; i < a.length; i++) {
                boolean big = i < 14;
                double x, z, y;
                if (big) {
                    // 前後の道ぞいに、視界の縁へ来るよう左右へ振って置く
                    x = -5 + i * 1.25 + c.random.nextDouble();
                    z = (i % 2 == 0 ? 1 : -1) * (0.95 + 1.5 * c.random.nextDouble());
                    y = 0.7 + 2.1 * c.random.nextDouble();
                } else {
                    x = -9 + 28 * c.random.nextDouble();
                    z = (c.random.nextDouble() - 0.5) * 24;
                    y = 0.4 + 7.5 * Math.pow(c.random.nextDouble(), 1.3);
                }
                Vec3 p = at.add(f.scale(x)).add(right.scale(z)).add(0, y, 0);
                a[i] = new Yuki(p, big ? c.rand(0.15F, 0.32F) : c.rand(0.045F, 0.14F), c.random.nextInt(5), c.rand(0, 360), c.rand(-70, 70), CLAP + 3 + (float) (Math.sqrt(x * x + z * z) / SPEED), c.rand(-0.35F, 0.35F), (float) land.height(p.x, p.z), i);
            }
            // 静寂のあいだ眺める、いちばん大きなひとつ
            Vec3 p = hoshi();
            a[0] = new Yuki(p, 0.34F, 4, 20, 8, 20, 0.45F, (float) land.height(p.x, p.z), 0);
            return a;
        }

        Vec3 hoshi() {
            return at.add(f.scale(one ? 2.1 : 2.6)).add(right.scale(one ? -1.05 : -1.3)).add(0, one ? 1.95 : 2.1, 0);
        }

        // -------------------------------------------------------- 砕ける

        void kudaku() {
            if (over()) return;
            broken = Math.max(age, 1);
            Entity e = c.entity();
            if (e != null) NOW.remove(e.getId(), this);
            boolean early = age < KUDAKE - 4;
            if (sky != null && early) sky.end();
            if (iro != null && early) iro.end();
            tsubaki.crack(seed);
            grow(broken);
            tou.settle(g);
            tou.collect(wIce, wYuki, g);
            // 初めは大きな塊のまま: 相輪が傾き、屋根が二つに割れて滑り落ちる。欠片になるのは、宙で耐えきれなくなった時か、地を打った時
            Kudake.Push bara = (x, y, z, i, o) -> {
                float h = Koori.hash(seed + i * 3), q = Koori.hash(seed + i * 7), a = Koori.hash(seed + i * 11), t = 6.283F * q;
                o[0] = Mth.sin(t) * (0.03F + 0.15F * h);
                o[1] = 0.03F + 0.13F * a * a;
                o[2] = Mth.cos(t) * (0.03F + 0.15F * h) + 0.10F * q * q;
                o[4] = 0.06F + 0.22F * q;
            };
            kIce = new Kudake(wIce, 1.05F, 5200, seed, bara);
            kYuki = new Kudake(wYuki, 1.3F, 1500, seed + 1, bara);
            kIce.gravity = kYuki.gravity = 0.050F;
            kIce.floor = kYuki.floor = 0;
            Kudake.Katamari k = kIce.matomeru(Touba.KATAMARI, Touba::katamari, (g, x, y, z, o) -> {
                float h = Koori.hash(seed + g * 3), q = Koori.hash(seed + g * 7), l = Mth.sqrt(x * x + z * z) + 0.3F;
                int kai = g / 4;
                boolean yane = g < 20 && g % 4 < 2;
                o[0] = x / l * (yane ? 0.11F + 0.07F * h : 0.05F) + (g == 20 ? 0.10F : 0);
                o[1] = yane ? 0.05F * h : 0;
                o[2] = z / l * (yane ? 0.10F + 0.07F * q : 0.04F) + (yane ? 0.09F + 0.10F * h : 0.04F) + (g == 20 ? 0.20F : 0);
                o[3] = g == 20 ? 1 : g == 21 ? 26 : (4 - kai) * 3.4F + 2.5F * h + (yane ? 0.5F : 3.5F);
                // 外へ倒れる向き
                o[4] = g == 20 ? 0.075F : g == 21 ? 0 : (yane ? 0.034F : 0.022F) + 0.02F * q;
                o[5] = z / l + 0.35F + (g == 20 ? 1 : 0);
                o[6] = 0.25F * (h - 0.5F);
                o[7] = -x / l - (g == 20 ? 0.4F : 0);
                float n = Mth.sqrt(o[5] * o[5] + o[6] * o[6] + o[7] * o[7]);
                for (int j = 5; j < 8; j++) o[j] /= n;
                o[8] = yane || g == 20 ? 999 : 9 + 7 * h;
            }, null);
            kYuki.matomeru(Touba.KATAMARI, Touba::katamari, null, k);
            for (int g = 0; g < Touba.KATAMARI - 1; g++) {
                if (!k.hit[g]) continue;
                Vec3 p = world(k.at[g]);
                int big = g;
                c.after(Math.round(k.when[g]), () -> {
                    Koori.yukikemuri(c, new Vec3(p.x, base.y, p.z), 3.4F * size, 9, 0.45F * size);
                    Koori.kona(c, new Vec3(p.x, base.y + 1.2 * size, p.z), new Vec3(0, 1, 0), 3.2F * size, 14);
                    FxScreen.shake(0.42F, 6, at, 60);
                    if (big % 2 == 0) NkSounds.play(c.level, p.lerp(at, 0.5), "hyoton.shatter", 2.2F, 0.55F + 0.18F * Koori.hash(big));
                });
            }
            kLeaf = new Kudake(juhyou.kata, 1.2F, 1600, seed + 2, (x, y, z, i, o) -> {
                float h = Koori.hash(seed + i * 13);
                o[0] = (h - 0.5F) * 0.12F;
                o[1] = 0.05F * h;
                o[2] = (Koori.hash(seed + i * 17) - 0.5F) * 0.12F;
                o[3] = 1 + 10 * Koori.hash(seed + i * 19);
            });
            kLeaf.gravity = 0.03F;
            kLeaf.floor = 0;
            Vec3 heart = base.add(0, 14 * size, 0);
            FxScreen.shake(1.0F, 26, at, 80);
            Koori.yukikemuri(c, base, 9 * size, 22, 0.75F * size);
            c.after(12, () -> Koori.yukikemuri(c, base.add(facing.scale(6 * size)), 8 * size, 20, 0.9F * size));
            c.after(22, () -> Koori.yukikemuri(c, base.add(facing.scale(9 * size)), 6 * size, 14, 1.0F * size));
            // 銀の幕: 術者とカメラのまわりにも、近く大きく、遠く小さく降る
            c.emit("ice_shard").ramp(Koori.USUI).glow(0.45F).bloom(0.6F).lit(0).at(at.add(f.scale(2)).add(0, 10, 0)).box(15, 4, 15).upward(180).speed(0.02F, 0.10F).gravity(0.030F).drag(0.985F).bounce(0.2F).life(38, 74).size(0.07F, 0.36F).spin(-26, 26).rotation(0, 360).pickFrame().rate(11, 15);
            c.emit(FxStyle.spark()).ramp(Koori.SHIMO).glow(1).bloom(0.8F).lit(0).at(at.add(f.scale(2)).add(0, 9, 0)).box(15, 5, 15).upward(180).speed(0.08F, 0.2F).gravity(0.018F).drag(0.98F).life(26, 46).size(0.03F, 0.06F).streak(2.2F).alpha(Curve.BELL).rate(5, 15);
            c.light(FxAnchor.at(heart), 60 * size, GLOW, 2.6F, 14);
            if (c.mine()) {
                if (!early) {
                    c.after(2, () -> Sakuga.look(Sakuga.Look.HANGA, 1, 8, 7, 0x0B1A36, 0xE6F4FF));
                } else FxScreen.flash(0xE8F6FF, 0.35F, 6);
                FxScreen.chroma(0.5F, 8);
                FxScreen.radialBlur(0.35F, 10);
            }
            // 名残: 日の柱の下を、ダイヤモンドダストがゆっくり降る
            c.after(26, () -> {
                c.emit(FxStyle.flare()).ramp(Koori.SHIMO).glow(1).bloom(1).lit(0).at(at.add(0, 4.5, 0)).box(13, 4, 13).upward(180).speed(0.004F, 0.02F).gravity(0.0006F).turbulence(0.004F, 0.4F).drag(0.98F).life(30, 80).size(0.025F, 0.075F).alpha(Curve.BELL).rate(4, 26);
                c.emit(FxStyle.sprite("petal_2")).ramp(Tsubaki.BENI).glow(0).lit(0).at(at.add(f.scale(1.2)).add(0, 3.2, 0)).box(5, 1.6F, 5).upward(180).speed(0.01F, 0.03F).gravity(0.0016F).turbulence(0.010F, 0.6F).drag(0.96F).life(50, 90).size(0.05F, 0.09F).tumble().erode(Curve.of(0, 0, 0.8F, 0, 1, 1)).burst(9);
            });
        }

        // -------------------------------------------------------- カット割り

        void cuts(LivingEntity e) {
            CutList l = CutList.of(e, JutsuRank.S);
            float s = size;
            Vec3 foeAt = ground(c, foe, 1.5, 4);
            Vec3 low = base.add(facing.scale(9.6 * s)).add(right.scale(8.6 * s));
            // 一: 合わせる掌と、落ちてきて止まる椿
            l.cut(11).from(l.me(1.25, 1.05, 2.45)).to(l.me(0.95, 1.12, 2.05)).look(l.me(0.12, 1.40, 0.45)).lookTo(l.me(0.22, 1.32, 0.60)).fov(-0.10F, -0.18F).roll(-4, 1);
            // 二: 地を這って、霜の羽の先頭を追う
            l.cut(15).from(l.me(0.9, 0.50, 1.6)).to(l.me(0.4, 0.62, 7.4)).look(l.me(0.2, 0.05, 5.6)).lookTo(l.me(0, 0.75, 14)).ease(CutList::linear).roll(5, -2).fov(0.10F, 0.18F).free().wipe(Sakuga.Wipe.HIKARI, 5, 0xDDF2FF);
            // 三: 動きの途中で、足元から頭まで凍る敵
            l.cut(20).from(l.aim(foeAt, 2.3, 0.55, 2.7)).to(l.aim(foeAt, 0.5, 1.25, 3.3)).look(CutList.at(foeAt.add(0, 0.9, 0))).lookTo(CutList.at(foeAt.add(0, 1.35, 0))).fov(-0.02F, -0.10F).roll(3, -1).free();
            // 四: 塔の軒下。一重ずつ、頭の上へ開いていく
            l.cut(24).from(CutList.at(low.add(0, 0.7 * s + 0.3, 0))).to(CutList.at(low.add(facing.scale(2.6 * s)).add(right.scale(0.8 * s)).add(0, 1.1 * s + 0.4, 0))).look(CutList.at(base.add(0, 4.5 * s, 0))).lookTo(CutList.at(base.add(0, 21 * s, 0))).roll(-7, -3).fov(0.12F, 0.26F).free().wipe(Sakuga.Wipe.SUMI, 7, 0xBFE0F6);
            // 五: 氷の中の敵の頭越しに、小さな術者と、天を突く塔
            l.cut(28).from(l.aim(foeAt, 1.0, 1.75, -2.9)).to(l.aim(foeAt, 1.35, 2.35, -4.7)).look(CutList.at(at.lerp(base, 0.5).add(0, 13 * s, 0))).lookTo(CutList.at(at.lerp(base, 0.5).add(0, 16 * s, 0))).fov(0.10F, 0.20F).free().wipe(Sakuga.Wipe.HARAI, 6, 0xE4F3FC);
            // 六: 音のない世界を、二歩。踏むたび足元に霜の花が開く
            l.cut(9).from(l.me(1.25, 0.30, 1.85)).to(l.me(1.05, 0.26, 1.95)).look(l.me(0, 0.30, 0.25)).lookTo(l.me(0, 0.26, 0.45)).ease(CutList::linear).fov(-0.34F, -0.38F).roll(-4, -1).free();
            // 六の二: 道わきの氷に映る、自分の顔
            l.cut(10).from(CutList.at(eyeAt())).to(CutList.at(eyeAt().add(f.scale(0.10)).add(right.scale(-0.08)))).look(CutList.at(mirror)).lookTo(CutList.at(mirror.add(0, 0.04, 0))).fov(-0.34F, -0.42F).roll(2, 0).free().wipe(Sakuga.Wipe.HARAI, 4, 0xE4F3FC);
            // 六の三: 塔の軒の内から。氷柱がひとつずつ鳴り、その下に小さな背中
            l.cut(9).from(CutList.at(base.add(facing.scale(4.5 * s)).add(right.scale(1.3 * s)).add(0, 4.1 * s, 0))).to(CutList.at(base.add(facing.scale(4.9 * s)).add(right.scale(0.7 * s)).add(0, 4.0 * s, 0))).look(CutList.at(at.add(0, 3.4 * s, 0))).fov(0.04F, 0.08F).roll(-3, 0).free();
            // 七: 背を向ける。拍子木
            l.cut(15).from(l.me(-1.6, 0.42, 5.0)).to(l.me(-1.35, 0.40, 4.7)).look(CutList.at(at.add(f.scale(1.4)).lerp(base, 0.36).add(0, 9.5 * s, 0))).fov(0.16F, 0.12F).roll(3, 1);
            // 八・九・十: 目の前の雫、椿、塔。罅が三つ
            l.cut(6).from(CutList.at(bead.add(f.scale(-0.50)).add(right.scale(-0.10)).add(0, 0.03, 0))).to(CutList.at(bead.add(f.scale(-0.42)).add(right.scale(-0.07)).add(0, 0.02, 0))).look(CutList.at(bead.add(0, 0.01, 0))).fov(-0.26F, -0.32F).free().wipe(Sakuga.Wipe.KIRI, 4, 0xE9F6FF);
            l.cut(6).from(CutList.at(flower.add(f.scale(0.10)).add(right.scale(0.74)).add(0, 0.30, 0))).to(CutList.at(flower.add(f.scale(0.08)).add(right.scale(0.64)).add(0, 0.27, 0))).look(CutList.at(flower.add(f.scale(0.05)))).fov(-0.20F, -0.26F).roll(-6, -8).free().wipe(Sakuga.Wipe.KIRI, 4, 0xFFE4E0);
            l.cut(8).from(CutList.at(base.add(facing.scale(17 * s)).add(right.scale(-6 * s)).add(0, 24 * s, 0))).to(CutList.at(base.add(facing.scale(19 * s)).add(right.scale(-5 * s)).add(0, 12 * s, 0))).look(CutList.at(base.add(0, 33 * s, 0))).lookTo(CutList.at(base.add(0, 10 * s, 0))).ease(CutList::in).fov(0, 0.06F).roll(5, -2).free().wipe(Sakuga.Wipe.KIRI, 4, 0xE9F6FF);
            // 十一: 銀の幕。世界が破れて落ちてくる
            l.cut(30).from(l.me(3.4, 0.7, 7.0)).to(l.me(4.2, 1.3, 9.5)).look(CutList.at(at.lerp(base, 0.5).add(0, 14 * s, 0))).lookTo(CutList.at(at.lerp(base, 0.4).add(0, 6.5 * s, 0))).fov(0.24F, 0.18F).roll(-4, 0).free().wipe(Sakuga.Wipe.YABURE, 5, 0xF2FAFF);
            // 十二: 残心。日の柱
            l.cut(28).from(l.me(-1.3, 0.55, 4.8)).to(l.me(-1.0, 0.75, 5.8)).look(CutList.at(at.add(f.scale(1.4)).lerp(base, 0.30).add(0, 5.2 * Math.max(s, 0.4), 0))).fov(0.02F, 0.08F).roll(2, 0).wipe(Sakuga.Wipe.SUMI, 9, 0xCFE4F4);
            l.out(5);
            // 一人称: 手元の椿 → 走る霜 → 凍る敵 → 育つ塔を下から上へ → 静寂 → 椿の罅 → 砕ける塔
            l.gaze(1, 4, () -> flower, 0.66F, 0, -0.1F).gaze(8, 7, () -> at.add(f.scale(9)), 0.72F, 0, -0.1F).gaze(20, 9, () -> foeAt.add(0, 1.1, 0), 0.82F, 2, -0.25F)
                .gaze(TOU, 7, () -> base.add(0, 7 * s, 0), 0.90F, -2, 0.2F).gaze(TOU + 16, 22, () -> base.add(0, 21 * s, 0), 0.92F, 0, 0.35F).gaze(96, 9, () -> hoshi(), 0.80F, 2, -0.15F).gaze(114, 12, () -> foeAt.add(0, 5.5 * s, 0), 0.80F, 0, 0)
                .gaze(HakuginSekai.AYUMI + 40, 6, () -> flower, 0.86F, 3, -0.40F).gaze(153, 6, () -> base.add(0, 24 * s, 0), 0.90F, -3, 0).gaze(KUDAKE, 5, () -> base.add(0, 14 * s, 0), 0.88F, 2, 0.9F).gaze(KUDAKE + 18, 14, () -> base.add(0, 9 * s, 0), 0.6F, 0, 0.2F).gaze(KUDAKE + 40, 18, null, 0);
            l.play();
            if (!c.mine()) return;
            c.after(141, () -> {
                if (!over()) Sakuga.sound("hyoton.hakugin_sekai.hibi", 1.12F);
            });
            c.after(147, () -> {
                if (!over()) Sakuga.sound("hyoton.hakugin_sekai.hibi", 0.94F);
            });
            c.after(153, () -> {
                if (!over()) Sakuga.sound("hyoton.hakugin_sekai.hibi_dai", 1);
            });
            c.after(KUDAKE - 4, () -> {
                if (!over()) Stage.hush(4);
            });
            c.after(KUDAKE - 3, () -> {
                if (!over()) Sakuga.hold(3, 0.06F);
            });
        }
    }

    /** 宙に止まった結晶ひとつ */
    private record Yuki(Vec3 p, float size, int kind, float yaw, float tilt, float born, float spin, float floor, int id) {
        void draw(FxDraw d, FxStyle s, float age, float gone) {
            float in = CoreCurve.back((age - born) / 7);
            if (in <= 0) return;
            double y = p.y;
            float er = 0, turn = age * spin;
            if (gone >= 0) {
                float t = Math.max(0, gone - 3 - 7 * Koori.hash(id));
                y -= 0.010 * t * t;
                turn += t * (6 + 16 * Koori.hash(id * 3));
                if (y < floor + 0.05) {
                    y = floor + 0.05;
                    er = CoreCurve.clamp((t - 14) / 14);
                }
                er = Math.max(er, CoreCurve.clamp((gone - 44) / 16));
                if (er >= 1) return;
            }
            d.at(p.x, y, p.z).rotY(yaw + turn).rotX(tilt + (gone > 0 ? turn * 0.7F : 0)).rotZ(yaw * 3).quad(s.erode(er), size * in, size * in);
        }
    }

    // ------------------------------------------------------------ 囚われた者

    /** 透きとおった氷の塊。中の姿がそのまま見える。params: 砕けるまでの tick */
    static void toraware(FxContext c) {
        Entity e = c.entity();
        if (e == null) return;
        int life = (int) c.param(0, 100), seed = c.raw.seed() & 0xFFFF;
        float w = e.getBbWidth(), h = e.getBbHeight();
        Kata k = kori(w, h, seed);
        FxStyle ice = Koori.hada().alpha(0.36F).heat(1.35F);
        Vec3 at = e.position();
        Kudake[] ware = {null};
        float[] cut = {-1};
        dev.kiso.ninkai.client.combat.FrostLayer.clear(e, life + 20);
        Koori.hana(c, at, 1.4F + w, 0, 6, life + 30);
        Koori.kona(c, at.add(0, h * 0.4, 0), new Vec3(0, 1, 0), 0.7F + w, 8);
        c.draw(life + 60, (d, t, age) -> {
            boolean gone = e.isRemoved() || !dev.kiso.ninkai.combat.CombatState.has(e, dev.kiso.ninkai.combat.effect.NkEffects.FROZEN);
            if (cut[0] < 0 && age > 16 && gone) {
                cut[0] = age;
                ware[0] = new Kudake(k, 0.55F, 420, seed, (x, y, z, i, o) -> {
                    float q = Koori.hash(seed + i * 5), r = Mth.sqrt(x * x + z * z) + 0.2F;
                    o[0] = x / r * (0.05F + 0.20F * q);
                    o[1] = 0.05F + 0.22F * Koori.hash(seed + i * 9);
                    o[2] = z / r * (0.05F + 0.20F * q);
                    o[3] = 1.5F * q;
                });
                ware[0].floor = 0;
                Koori.kona(c, at.add(0, h * 0.5, 0), new Vec3(0, 1, 0), 1.2F + w, 16);
            }
            Vec3 sun = new Vec3(0.4, 0.8, 0.3 * Mth.sin(age * 0.05F)).normalize();
            if (cut[0] >= 0) {
                ware[0].draw(d.at(at), ice.erode(CoreCurve.clamp((age - cut[0] - 22) / 18)), age - cut[0], 1, (float) sun.x, (float) sun.y, (float) sun.z, 2.2F);
                return;
            }
            // 足元から頭へ、行き過ぎて育つ
            float up = CoreCurve.back((age - 3) / 11), wide = 0.72F + 0.28F * CoreCurve.out(age / 9);
            if (up <= 0.01F) return;
            d.at(e.isRemoved() ? at : e.getPosition(d.partial())).scale(wide, up, wide);
            Koori.facets(d, ice.erode(0), k, sun, 1.3F);
        });
    }

    /** 体を包む原石と、足元から斜めに突き出す針 */
    static Kata kori(float w, float h, int seed) {
        Kata k = new Kata().sheet(0.34F).paint(1, 1, 1);
        float r = w * 0.82F + 0.52F;
        k.toge(new Vector3f(0, -0.15F, 0), new Vector3f(0.10F * (Koori.hash(seed) - 0.5F), h + 0.55F, 0.08F), r, 6, 3, 0.42F, 0.34F, 0.028F, seed);
        for (int i = 0; i < 9; i++) {
            float a = i * 0.698F + Koori.hash(seed + i), l = 0.5F + 1.0F * Koori.hash(seed + i * 3) * (0.6F + h * 0.25F), x = Mth.sin(a), z = Mth.cos(a);
            k.toge(new Vector3f(x * r * 0.8F, -0.15F, z * r * 0.8F), new Vector3f(x * (r + l * 0.75F), l * 0.9F, z * (r + l * 0.75F)), 0.10F + 0.13F * l, 5, 2, 0.04F, 0.4F, 0.016F, seed + i * 7);
        }
        return k;
    }
}
