package dev.kiso.ninkai.client.jutsu.mokuton;

import static dev.kiso.ninkai.jutsu.pack.mokuton.JujishiAoarashi.*;

import dev.kiso.ninkai.client.camera.CutList;
import dev.kiso.ninkai.client.fx.Curve;
import dev.kiso.ninkai.client.fx.FxAnchor;
import dev.kiso.ninkai.client.fx.FxContext;
import dev.kiso.ninkai.client.fx.FxDraw;
import dev.kiso.ninkai.client.fx.FxGround;
import dev.kiso.ninkai.client.fx.FxModel;
import dev.kiso.ninkai.client.fx.FxRamp;
import dev.kiso.ninkai.client.fx.FxRegistry;
import dev.kiso.ninkai.client.fx.FxScreen;
import dev.kiso.ninkai.client.fx.FxStyle;
import dev.kiso.ninkai.client.fx.stage.Kage;
import dev.kiso.ninkai.client.fx.stage.Sakuga;
import dev.kiso.ninkai.client.fx.stage.SkyTone;
import dev.kiso.ninkai.client.fx.stage.Stage;
import dev.kiso.ninkai.client.jutsu.BodyFx;
import dev.kiso.ninkai.client.jutsu.CoreCurve;
import dev.kiso.ninkai.client.sound.LoopSound;
import dev.kiso.ninkai.combat.Targets;
import dev.kiso.ninkai.combat.entity.JutsuSerpent;
import dev.kiso.ninkai.jutsu.JutsuRank;
import java.util.ArrayList;
import java.util.List;
import javax.annotation.Nullable;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

/**
 * 樹獅子・青嵐の見た目。
 * 題: 五月の風と獅子舞。朱塗りの木彫りの頭が、青葉を葺いた長い幕を引き、幕の中を根の足が駆ける。
 * 流れ: 術者の背で根が土を割る(0-10) → 獅子が躍り出て(10-20)、術者の頭を軽く噛む(21) → S字に舞い、三度噛む(35・45・55、三度目は影絵)
 *       → 弧を描いて伸び上がり、振り返って見得(68) → 幕の葉が一枚残らず剥がれ、青葉の嵐になって風下へ流れる(79-)。
 * 見せ場: 術者の後ろに口を開けて立つ獅子の1枚と、高みから睨む見得の1枚。一人称は、金の歯が視界の上下から噛み合う1枚。
 */
final class JujishiFx {
    private static final Vec3 UP = new Vec3(0, 1, 0);
    private static final FxRamp KIN = FxRamp.stops(0F, 0x4A2808, 0.35F, 0xB87420, 0.65F, 0xF0C04A, 0.88F, 0xFFECA8, 1F, 0xFFFDF0);
    private static final FxRamp SHU = FxRamp.stops(0F, 0x3A0A0A, 0.35F, 0x9C1E16, 0.65F, 0xDC4A2C, 0.88F, 0xFFA880, 1F, 0xFFF0E0);
    private static final FxRamp KIKUZU = FxRamp.stops(0F, 0x3A2416, 0.4F, 0x8A5C34, 0.75F, 0xD0A060, 1F, 0xF8E4B0);
    private static final FxRamp KAZE = FxRamp.stops(0F, 0x2A6A58, 0.4F, 0x8CCBA4, 0.75F, 0xE2F6D0, 1F, 0xFFFFFF);
    private static final FxRamp WAZAWAI = FxRamp.stops(0F, 0x08040E, 0.4F, 0x2A1240, 0.75F, 0x7A4AA0, 1F, 0xE8C8F4);
    /** 青嵐の空: 雨あがりの青磁に、流れる白い雲 */
    private static final SkyTone AOARASHI = SkyTone.of(0x1E6484, 0x6FB8AE, 0xF4ECC0).cloud(0.62F, 0x5C9AA0, 0xFFFDEB).streak(0xF6FFDC, 0.35F).glow(0xFFF6C8, 0.42F).land(0xF0F6D2, 0.26F, 0.10F);
    private static final Kage KAGE = Kage.of(0xD8391F, 0x140608, 0xFFE27A, 2).flip(1);

    private static final List<Shishi> LIVE = new ArrayList<>();

    private JujishiFx() {}

    static void register() {
        FxRegistry.registerEntity("mokuton/jujishi_aoarashi/shishi", (JutsuSerpent e) -> new Shishi(e));
        FxRegistry.register("mokuton/jujishi_aoarashi/wareru", JujishiFx::wareru);
        FxRegistry.register("mokuton/jujishi_aoarashi/kamu", JujishiFx::kamu);
        FxRegistry.register("mokuton/jujishi_aoarashi/yaku", JujishiFx::yaku);
        FxRegistry.register("mokuton/jujishi_aoarashi/chiru", JujishiFx::chiru);
    }

    @Nullable
    private static Shishi of(@Nullable Entity owner) {
        for (int i = LIVE.size() - 1; i >= 0; i--) if (LIVE.get(i).mine(owner)) return LIVE.get(i);
        return null;
    }

    private static Vec3 flat(Vec3 v) {
        Vec3 f = v.multiply(1, 0, 1);
        return f.lengthSqr() < 1.0E-6 ? new Vec3(0, 0, 1) : f.normalize();
    }

    // ------------------------------------------------------------ 一: 根が土を割る

    private static void wareru(FxContext c) {
        Vec3 at = c.pos, way = flat(c.dir), side = way.cross(UP);
        FxStyle crack = FxStyle.sprite("rock_crack_2").ramp(FxRamp.stops(0F, 0x0C0806, 0.5F, 0x2A1C12, 1F, 0x5A4430)).matte();
        float yaw = Te.hash((int) at.x * 7 + 3) * 360;
        c.draw(DERU, (d, t, age) -> d.decal(crack.frameAt(0.2F + 0.75F * t), at, 1.2F + 2.4F * CoreCurve.out(t), yaw, 1.6F));
        c.after(DERU, () -> c.decal(crack.frameAt(0.95F), at, 3.6F, yaw, 90));
        roots(c, at);
        c.every(DERU, i -> {
            if (i % 2 != 0) return;
            c.debris(at.add(0, 0.2, 0), UP, 60, 0.14F + 0.02F * i, 3 + i / 2, 0.16F);
            c.emit("smoke_poof").ramp(Te.DUST).matte().soft(0.6F).at(at.add(0, 0.15, 0)).ring(0.6F + 0.2F * i, 0.4F).outward().speed(0.06F, 0.16F).lift(0.03F).drag(0.88F).life(10, 18).size(0.4F, 0.8F).rotation(-40, 40).burst(3);
        });
        c.after(DERU, () -> {
            Te.burst(c, at, 2.8F, 24);
            FxGround g = c.ground(9);
            FxStyle dust = FxStyle.tile("smoke", "noise").uvA(8, 0.8F).uvB(11, 1).warp(0.3F).ramp(Te.DUST).matte().alpha(0.8F).edgeSoft(0.4F);
            c.draw(14, (d, t, k) -> d.groundRing(dust.erode(0.35F + 0.65F * t), at, 0.8F + 6.2F * CoreCurve.out(t), 2.0F + 7.6F * CoreCurve.out(t), 1.1F * (1 - t) + 0.1F, g));
            Te.leaves(c, "leaf_1", Te.AO).at(at.add(0, 1.4, 0)).sphere(1.4F).upward(50).speed(0.25F, 0.60F).life(24, 44).size(0.10F, 0.22F).burst(26);
            FxScreen.shake(0.7F, 12, at, 26);
        });
        if (!(c.entity() instanceof LivingEntity who)) return;
        Vec3 me = who.position(), focus = c.target;
        Stage.sky(me, 95, AOARASHI, 6, CHIRU + 6, 26).glowAt(focus.add(way.scale(70)).add(side.scale(26)).add(0, 34, 0));
        Stage.shine(() -> {
            Shishi s = of(who);
            return s == null ? at.add(0, 2, 0) : s.mouth(0.6F);
        }, 40, 0xFFE79A, 0.55F, 6, CHIRU - 4, 16);
        cuts(c, who, me, way, side, focus);
    }

    /** 穴のふちから外へめくれる太い根 */
    private static void roots(FxContext c, Vec3 at) {
        Mori m = new Mori(at, 7);
        Mori.Iro hi = Te.hi(c.level);
        m.base[0] = at;
        m.plant(1, () -> {
            Ki k = new Ki(at.hashCode() * 31L + 7);
            Ki.Shape thin = new Ki.Shape();
            thin.flare = 0;
            for (int i = 0; i < 9; i++) {
                float a = (i + 0.6F * (float) k.rnd.nextDouble()) * Mth.TWO_PI / 9, fat = 0.20F + 0.12F * (float) k.rnd.nextDouble(), high = 0.9F + 1.0F * (float) k.rnd.nextDouble(), far = 2.6F + 1.2F * (float) k.rnd.nextDouble(), curl = (i % 2 == 0 ? 1 : -1) * 0.7F;
                int n = 16;
                Vector3f[] p = new Vector3f[n + 1];
                for (int j = 0; j <= n; j++) {
                    float u = j / (float) n, r = 0.9F + (far - 0.9F) * u, an = a + curl * u * u;
                    p[j] = new Vector3f(Mth.cos(an) * r, -0.8F + (high + 0.8F) * Mth.sin(Math.min(1, u * 1.35F) * Mth.HALF_PI) * (1 - 0.55F * u * u), Mth.sin(an) * r);
                }
                k.vine(0, thin, p, null, j -> fat * (float) Math.pow(1 - j / (float) n * 0.96F, 0.6), 7, 0, 0.85F);
            }
            return k;
        });
        c.draw(72, (d, t, age) -> {
            m.iro.set(hi);
            m.time = age;
            m.grow[0] = 1.1F * CoreCurve.out((age - 2) / 10);
            m.crumble[0] = CoreCurve.smooth((age - 50) / 20);
        });
        c.after(72, m::kill);
    }

    private static void cuts(FxContext c, LivingEntity who, Vec3 me, Vec3 way, Vec3 side, Vec3 focus) {
        double gap = focus.subtract(me).multiply(1, 0, 1).length();
        CutList l = CutList.of(who, JutsuRank.A);
        Ato ato = new Ato(me.subtract(way.scale(3)).add(0, 2.2, 0), focus);
        // 獅子の口もと。まだ現れていなければ背中の空、散ったあとは最後にいた所
        java.util.function.Supplier<Vec3> lion = () -> {
            Shishi s = of(who);
            if (s != null) ato.mouth = s.mouth(0.5F);
            return ato.mouth;
        };
        // 一: 術者の正面、低くから。背中で獅子が立ち、頭を噛む
        l.cut(YAKU + 3).from(CutList.at(me.add(way.scale(4.6)).add(side.scale(1.5)).add(0, 0.55, 0))).to(CutList.at(me.add(way.scale(6.0)).add(side.scale(2.5)).add(0, 1.0, 0))).look(() -> me.add(0, 1.5, 0).lerp(lion.get(), 0.45)).fov(0.10F, 0.24F).roll(-5, 1).ease(CutList::out).free();
        // 二: 真横の高みから、S字の舞いを追う
        Vec3 c2 = me.add(way.scale(gap * 0.55));
        l.cut(KAMI3 + 6 - YAKU - 3).from(CutList.at(c2.subtract(side.scale(14.5)).subtract(way.scale(4)).add(0, 6.4, 0))).to(CutList.at(c2.subtract(side.scale(13.5)).add(way.scale(gap * 0.45 - 5)).add(0, 3.8, 0))).look(() -> focus.add(0, 1.6, 0).lerp(lion.get(), 0.62)).fov(0.14F, 0.04F).roll(5, -3).ease(CutList::linear).free();
        // 三: 根もとから見上げる見得。そのまま葉の嵐をかぶる
        l.cut(CHIRU + 10 - KAMI3 - 6).from(() -> bow(who, ato, 7.6, 6.4, 0.7)).to(() -> bow(who, ato, 9.8, 8.2, 1.1)).look(() -> ato.stand.add(0, 4.4, 0).lerp(lion.get(), 0.6)).fov(0.16F, 0.22F).roll(-6, 4).ease(CutList::out).free().wipe(Sakuga.Wipe.HARAI, 6, 0xCFEB8E);
        l.out(9);
        l.gaze(DERU + 1, 7, () -> me.add(way.scale(1.8)).add(0, 3.0, 0), 0.85F, 3, -0.1F).gaze(YAKU + 3, 6, () -> focus.add(0, 3, 0), 0.75F).gaze(KAMI1 - 3, 6, lion::get, 0.55F, 4, 0).gaze(KAMI2 - 2, 6, lion::get, 0.6F, -4, 0).gaze(KAMI3 - 2, 5, lion::get, 0.7F).gaze(KAMI3 + 5, 8, lion::get, 0.85F, 0, 0.15F).gaze(CHIRU + 8, 9, null, 0);
        l.play();
        if (!c.mine()) return;
        c.after(KAMI3 - 4, () -> Stage.hush(4));
        c.after(KAMI3, () -> Stage.kage(KAGE, lion::get));
        c.after(MIE - 5, () -> Stage.hush(5));
    }

    /** 獅子が散ったあとも画が跳ばないための控え: 最後の口もと、見得の足もと、胴のない側 */
    private static final class Ato {
        Vec3 mouth, stand;
        int hand = 1;

        Ato(Vec3 mouth, Vec3 stand) {
            this.mouth = mouth;
            this.stand = stand;
        }
    }

    /** 見得の足もとの、術者の側。引きずる胴と反対へ回りこんで、顔を隠さない */
    private static Vec3 bow(LivingEntity who, Ato ato, double back, double right, double up) {
        Shishi s = of(who);
        Vec3 b = flat(who.position().subtract(ato.stand)), r = b.cross(UP);
        if (s != null && s.stand != null && ato.stand != s.stand) {
            ato.stand = s.stand;
            b = flat(who.position().subtract(ato.stand));
            r = b.cross(UP);
            ato.hand = s.tail.dot(r) > 0 ? -1 : 1;
        }
        return ato.stand.add(b.scale(back)).add(r.scale(right * ato.hand)).add(0, up, 0);
    }

    // ------------------------------------------------------------ 二: 獅子

    /** 幕に葺く葉の並び: 行の間隔と、1行の枚数 */
    private static final float GYOU = 0.56F;
    private static final int MAI = 15, GYO = (int) (NAGASA / GYOU) + 1, ASHI = 12;

    private static final class Shishi extends BodyFx<JutsuSerpent> {
        private final FxModel kao = new FxModel("jutsu/jujishi").play("deru");
        private final FxStyle hada = kao.plain().lit(0.8F).soft(0), maku = Ha.style(), shita = FxStyle.texture(Ha.MAKU).lit(0.7F).soft(0).solid(true), eye = FxStyle.glow().ramp(KIN).glow(1).heat(0.9F).bloom(0.9F).soft(0);
        private final FxModel[] ashi = new FxModel[ASHI];
        private final FxStyle ne;
        private final Ha ha = new Ha(GYO * (MAI + 2));
        /** 背骨の刻み: 芯・右・上・進む向き */
        private final Vec3[] mid = new Vec3[GYO + 1], right = new Vec3[GYO + 1], top = new Vec3[GYO + 1], way = new Vec3[GYO + 1];
        private final float[] fat = new float[GYO + 1];
        private int rows, clip;
        private float speed;
        @Nullable private Vec3 stand;
        private boolean gone;
        /** 見得へ伸び上がる時に、胴が残っている向き */
        private Vec3 tail = new Vec3(0, 0, 1);
        private Vec3 face = new Vec3(0, 1, 0);

        Shishi(JutsuSerpent e) {
            super(e);
            for (int i = 0; i < ASHI; i++) ashi[i] = new FxModel("jutsu/jujishi_ashi");
            ne = ashi[0].plain().lit(0.8F).soft(0);
            LIVE.removeIf(s -> s.e.isRemoved());
            LIVE.add(this);
            LoopSound.follow(e, "mokuton.jujishi_aoarashi.kakeru", 1.5F, () -> !e.ending()).fade(3, 5);
        }

        boolean mine(@Nullable Entity owner) {
            return owner != null && e.owner() == owner;
        }

        /** 口もと。k=頭から口への割合 */
        Vec3 mouth(float k) {
            return e.getPosition(net.minecraft.client.Minecraft.getInstance().getTimer().getGameTimeDeltaPartialTick(true)).add(face.scale(KUCHI * k));
        }

        @Override
        protected void update() {
            int t = age + DERU;
            // 足は一本ずつ、半歩ずらして駆け出す
            for (int i = 0; i < ASHI; i++) if (age == (i % 2 * 3 + i / 2 * 2) % 7) ashi[i].play("hashiru", 1.7F);
            if (clip == 0 && t >= YAKU + 5) {
                clip = 1;
                kao.play("mau", 1.4F);
            }
            for (int k : new int[] {KAMI1, KAMI2, KAMI3}) {
                if (t == k - 5) kao.play("kamu");
                if (t == k + 7 && k != KAMI3) kao.play("mau", 1.4F);
            }
            if (t == KAMI3 + 1) {
                tail = flat(e.velocity()).scale(-1);
                Vec3 p = e.position().subtract(tail.scale(KUCHI));
                double y = Targets.groundY(c.level, p.x, p.y, p.z, 2, 9);
                stand = new Vec3(p.x, Double.isNaN(y) ? p.y - TAKASA : y, p.z);
            }
            if (t == MIE - 13) kao.play("mie");
            if (t == MIE) mie();
            if (e.ending()) {
                if (!gone) chiraru();
                return;
            }
            speed = Mth.lerp(0.4F, speed, (float) e.velocity().length());
            Vec3 cam = Te.cam();
            // 幕の裾からこぼれる葉
            if (age > 2 && rows > 4) for (int i = 0; i < 2; i++) {
                int r = 2 + c.random.nextInt(rows - 3);
                if (mid[r] != null && mid[r].distanceTo(cam) > 4) Te.leaves(c, i == 0 ? "leaf_1" : "leaf_2", Te.AO).at(mid[r].add(right[r].scale(c.random.nextBoolean() ? 1.6 : -1.6)).add(0, -0.6, 0)).sphere(0.5F).upward(120).speed(0.03F, 0.12F).inherit(way[r].scale(speed * 0.25)).life(22, 40).size(0.09F, 0.17F).burst(1);
            }
            // 根の足が蹴る土。踏んだ所から草が芽を出す
            if (age > 3 && t < KAMI3 + 6) for (int i = age % 2; i < ASHI; i += 2) {
                int r = Math.round((1.6F + i / 2 * 2.7F) / GYOU);
                if (r >= rows || mid[r] == null) continue;
                Vec3 p = mid[r].add(right[r].scale(i % 2 == 0 ? 1 : -1));
                double y = Targets.groundY(c.level, p.x, p.y, p.z, 1, 5);
                if (Double.isNaN(y) || (age + i * 3) % 5 != 0) continue;
                Vec3 g = new Vec3(p.x, y + 0.1, p.z);
                c.emit("dust_kick").ramp(c.dustRamp(g)).matte().at(g).dir(way[r].scale(-1).add(0, 0.6, 0), 24).speed(0.08F, 0.22F).drag(0.88F).life(9, 17).size(0.35F, 0.7F).burst(1);
                c.emit("rock_pebble").ramp(Te.DUST).matte().at(g).dir(way[r].scale(-1).add(0, 1, 0), 30).speed(0.10F, 0.26F).gravity(0.035F).bounce(0.3F).life(12, 22).size(0.04F, 0.09F).burst(2);
            }
            // 頭が切る風
            if (age % 2 == 0 && speed > 0.8F && t < MIE - 6) c.emit("wind_streak").ramp(KAZE).glow(0.2F).alpha(0.5F, Curve.BELL).at(e.position().add(face.scale(2)).add(0, 0.6, 0)).sphere(2.6F, 0.8F).dir(face.scale(-1), 6).speed(0.10F, 0.3F).life(6, 10).size(0.3F, 0.7F).streak(2.2F).burst(1);
        }

        /** 見得: ぴたり。太鼓の一打で、幕の葉がいっせいに逆立つ */
        private void mie() {
            Vec3 at = e.position(), g = stand == null ? at : stand;
            FxScreen.shake(0.55F, 7, g, 34);
            FxStyle ring = FxStyle.brushRing(0.86F, 0.10F).ramp(KIN).glow(0.35F).bloom(0.4F).soft(0);
            c.draw(9, (d, t, a) -> d.push().at(at.subtract(face.scale(1.6))).face(face).quad(ring.brush(CoreCurve.out(t * 1.8F), 0.12F).erode(CoreCurve.smooth(t * 1.3F - 0.3F)).alpha(1 - 0.5F * t), 4.6F + 3.0F * CoreCurve.out(t), 4.6F + 3.0F * CoreCurve.out(t)).pop());
            Te.leaves(c, "leaf_1", Te.AO).at(at).sphere(2.2F, 1).outward().speed(0.12F, 0.30F).life(16, 30).size(0.10F, 0.20F).burst(22);
            c.emit(FxStyle.spark()).ramp(KIN).glow(1).bloom(0.7F).at(at.add(face.scale(3.6))).sphere(1).outward().speed(0.12F, 0.34F).drag(0.88F).life(6, 12).size(0.02F, 0.05F).streak(1.6F).burst(16);
        }

        // -------------------------------------------------------- 幕

        /** 背骨を頭から尾へたどり、ねじれない枠を作る */
        private void spine(float partial, float t) {
            float len = (float) e.visibleLength(partial);
            rows = Mth.clamp((int) (len / GYOU), 0, GYO);
            Vec3 r = null;
            for (int i = 0; i <= rows; i++) {
                float s = i * GYOU + 0.1F;
                Vec3 p = e.along(s, partial), f = e.tangent(s, partial);
                if (r == null) r = Math.abs(f.y) > 0.97 ? new Vec3(-face.z, 0, face.x) : f.cross(UP);
                r = r.subtract(f.scale(r.dot(f)));
                // 起き直る力: 上下が逆さにならない限り、背は空を向く
                Vec3 flat = f.cross(UP);
                if (flat.lengthSqr() > 0.06) r = r.normalize().lerp(flat.normalize().scale(r.dot(flat) < 0 && i > 0 && flat.lengthSqr() < 0.4 ? -1 : 1), 0.35);
                r = r.lengthSqr() < 1.0E-5 ? new Vec3(1, 0, 0) : r.normalize();
                float u = s / NAGASA, wave = Mth.sin(s * 0.75F - t * 0.55F);
                way[i] = f;
                right[i] = r;
                top[i] = r.cross(f).normalize();
                mid[i] = p.add(top[i].scale(0.22 * wave * Math.min(1, s * 0.4))).add(r.scale(0.18 * Mth.sin(s * 0.5F - t * 0.4F) * Math.min(1, s * 0.3)));
                fat[i] = (1.42F + 0.36F * Mth.sin(Math.min(1, u * 3.2F) * Mth.PI * 0.5F)) * (1 - 0.72F * (float) Math.pow(u, 2.6)) * (len < NAGASA - 0.5F ? Mth.clamp((len - s) / 2.2F, 0.05F, 1) : 1);
            }
        }

        /** 幕の表の点。q=-1..1 で左の裾から背を越えて右の裾まで */
        private Vec3 skin(int i, float q, float t, float out) {
            float f = fat[i], a = Math.abs(q), sg = Math.signum(q);
            float arch = Math.min(1, a / 0.58F) * Mth.HALF_PI * 1.08F, hang = Math.max(0, (a - 0.58F) / 0.42F);
            double x = Mth.sin(arch) * f * (1.02 + out * 0.5), y = Mth.cos(arch) * f * 0.92 + out * Mth.cos(arch);
            float s = i * GYOU, flap = Mth.sin(s * 1.15F - t * 0.62F + sg) * 0.28F + Mth.sin(s * 2.7F - t * 0.9F) * 0.10F;
            float down = 1.55F * hang * Math.min(1, f / 1.2F);
            Vec3 p = mid[i].add(right[i].scale(sg * (x + hang * (flap + 0.16)))).add(top[i].scale(y - down * 0.35));
            // 裾は重さで垂れ、走れば後ろへなびく
            return p.add(way[i].scale(-hang * hang * Math.min(1.1F, speed * 0.55F))).add(0, -down * 0.65 + hang * 0.10 * Mth.cos(s * 1.15F - t * 0.62F), 0);
        }

        private void manto(FxDraw d, Vec3 o, float t) {
            float perk = stand == null ? 0 : CoreCurve.back((t + DERU - MIE + 1) / 3);
            // 下地
            d.at(o).cloth(shita.window(0.876F, 0, 0.999F, rows * GYOU / 2), 12, rows, (u, v, n) -> {
                Vec3 p = skin(Math.min(rows, Math.round(v * rows)), u * 2 - 1, t, -0.06F);
                n.set((float) (p.x - o.x), (float) (p.y - o.y), (float) (p.z - o.z));
            });
            ha.clear(o);
            for (int i = rows - 1; i >= 0; i--) {
                Vec3 back = way[i].scale(-1);
                for (int j = 0; j < MAI; j++) {
                    int id = i * 31 + j * 7;
                    float h = Te.hash(id + 5), q = ((j + (i % 2 == 0 ? 0.25F : 0.75F)) / MAI * 2 - 1) * 0.97F, a = Math.abs(q), sg = Math.signum(q);
                    Vec3 p = skin(i, q, t, 0.02F), pq = skin(i, Mth.clamp(q + 0.06F * sg, -1, 1), t, 0.02F);
                    Vec3 slope = pq.subtract(p);
                    slope = slope.lengthSqr() < 1.0E-6 ? right[i].scale(sg) : slope.normalize();
                    Vec3 nor = slope.cross(back).scale(-sg).normalize();
                    if (nor.dot(p.subtract(mid[i])) < 0) nor = nor.scale(-1);
                    float flut = 0.10F * Mth.sin(t * 0.8F + id * 1.7F) * (0.4F + Math.min(1, speed)), lift = 0.16F + 0.12F * h + flut + 0.55F * perk;
                    Vec3 along = back.scale(0.95 - 0.55 * a).add(slope.scale(0.25 + 0.85 * a + 0.3 * (h - 0.5))).add(nor.scale(lift)).normalize();
                    float grow = fat[i] / 1.7F, len = (1.02F + 0.34F * h + (a > 0.88F ? 0.35F : 0)) * Math.max(0.35F, grow), wide = len * 0.56F;
                    int cell = h > 0.94F ? 5 : a > 0.80F ? 3 + (id & 1) : h < 0.16F ? 6 : (id * 5 >> 1) % 5 % 4;
                    ha.put(p, along, nor, len, wide, 0.10F + 0.10F * h, cell, Mth.clamp(1.02F - 0.42F * Math.max(0, a - 0.35F) + 0.10F * (h - 0.5F), 0.4F, 1));
                }
                // 背筋に立つ、紅の差した新芽
                for (int j = 0; j < 2; j++) {
                    float h = Te.hash(i * 13 + j + 90), lean = (j == 0 ? 1 : -1) * (0.22F + 0.2F * h);
                    Vec3 p = skin(i, 0.02F, t, 0), along = top[i].scale(1).add(back.scale(0.65 + Math.min(0.9, speed * 0.4) - 0.5 * perk)).add(right[i].scale(lean + 0.12 * Mth.sin(t * 0.7F + i))).normalize(), across = way[i].lerp(right[i], 0.55).normalize(), nor = along.cross(across).normalize();
                    ha.put(p, along, nor, (0.95F + 0.45F * h) * Math.max(0.4F, fat[i] / 1.7F), 0.5F, 0.12F, h > 0.55F ? 5 : 4, 1);
                }
            }
            ha.draw(d, maku);
        }

        private void legs(FxDraw d, float t) {
            boolean up = stand != null && t + DERU > KAMI3 + 4;
            for (int i = 0; i < ASHI; i++) {
                float s = 1.6F + i / 2 * 2.7F;
                int r = Math.round(s / GYOU);
                if (r > rows || t < 1) continue;
                float sg = i % 2 == 0 ? 1 : -1;
                Vec3 p = mid[r].add(right[r].scale(sg * fat[r] * 0.62)).add(top[r].scale(-0.15)), f = flat(way[r].lengthSqr() < 0.01 ? face : way[r]);
                double y = Targets.groundY(c.level, p.x, p.y, p.z, 1, 6);
                float size = Double.isNaN(y) ? 1.35F : Mth.clamp((float) (p.y - y) / 1.87F, 0.7F, 1.9F);
                // 伸び上がった胴の足は宙を掻く
                FxDraw q = d.push().at(p);
                if (Double.isNaN(y) || up && p.y - y > 3.8) q.face(way[r]);
                else q.face(f);
                q.rotZ(-sg * 9);
                ashi[i].draw(q, size, ne);
                d.pop();
            }
        }

        @Override
        public void render(FxDraw d, float partial) {
            if (gone) return;
            float t = Math.max(0, age - 1 + partial);
            Vec3 o = e.getPosition(partial), v = e.tangent(0, partial);
            face = face.lerp(v, 0.45).normalize();
            spine(partial, t);
            if (rows > 0) {
                legs(d, t);
                manto(d, o, t);
            }
            // 頭。曲がる側へ傾ける
            Vec3 later = e.tangent(3.2, partial);
            float bank = (float) Mth.clamp(later.cross(face).y * 34, -28, 28);
            boolean near = e.owner() != null && FxAnchor.firstPerson(e.owner()) && t + DERU < YAKU + 8;
            d.push().at(o).face(face).rotZ(bank);
            kao.draw(d, SIZE, near ? hada.copy().front() : hada);
            d.pop();
            for (String s : new String[] {"me_r", "me_l"}) {
                Vec3 p = kao.at(s);
                if (p != null) d.billboard(eye.alpha(0.30F + 0.10F * Mth.sin(t * 0.5F)), p, 0.62F, 0);
            }
            d.light(o.add(face.scale(4)), 7, 0xFFDC8A, 0.6F);
        }

        // -------------------------------------------------------- 散る

        /** 幕の葉が一枚残らず剥がれ、渦を巻いて風下へ流れる */
        private void chiraru() {
            gone = true;
            LIVE.remove(this);
            int n = ha.count();
            Vec3 o = e.position(), eye = stand == null ? o : stand, wind = flat(flat(face).scale(-1).add(right[0] == null ? Vec3.ZERO : right[0].scale(0.8)));
            float[] from = ha.roots(eye);
            FxStyle s = Ha.style();
            float[] v = new float[n * 24];
            c.draw(58, (d, u, age) -> {
                for (int i = 0; i < n; i++) {
                    float h = (i * 0.6180F) % 1, g = Te.hash(i * 3 + 1), w = Te.hash(i * 7 + 2), td = Math.max(0, age - 2.5F * h);
                    double x0 = from[i * 4], y0 = from[i * 4 + 1], z0 = from[i * 4 + 2], r0 = Math.sqrt(x0 * x0 + z0 * z0);
                    double turn = Math.atan2(z0, x0) + (0.34 - 0.16 * g) * (td - 7 * (1 - Math.exp(-td / 7))), r = Mth.lerp(CoreCurve.smooth(td / 16), r0, 2.2 + 7.0 * g) * (1 + 0.010 * td), y = Mth.lerp(CoreCurve.smooth(td / 18), y0, 0.8 + 8.4 * w * w + 1.2 * Math.sin(td * 0.16 + h * 9));
                    double drift = Math.pow(Math.max(0, td - 16 - 8 * w) / 14, 2) * 9;
                    double x = Math.cos(turn) * r + wind.x * drift, z = Math.sin(turn) * r + wind.z * drift;
                    y += drift * 0.10;
                    float size = (0.40F + 0.22F * g) * (1 - CoreCurve.smooth((td - 34 - 12 * h) / 12)), a1 = td * (0.30F + 0.25F * g) + h * 20, a2 = td * (0.22F + 0.2F * w) + g * 20;
                    // 舞う向き: 進む向きへ寝ながら、くるくる裏返る
                    float ex = Mth.cos(a1), ey = Mth.sin(a1) * 0.7F, ez = Mth.sin(a1 * 0.7F + 1), fl = Mth.sin(a2);
                    Vector3f a = new Vector3f(ex, ey, ez).normalize(), b = new Vector3f(-ez, fl, ex).cross(a);
                    if (b.lengthSquared() < 1.0E-4F) b.set(0, 1, 0);
                    b.normalize().mul(size * 0.56F);
                    a.mul(size);
                    float cu = from[i * 4 + 3] / 8F + 0.002F, cv = cu + 0.121F;
                    int k = i * 24;
                    corner(v, k, x - a.x - b.x, y - a.y - b.y, z - a.z - b.z, cu, 0);
                    corner(v, k + 6, x - a.x + b.x, y - a.y + b.y, z - a.z + b.z, cv, 0);
                    corner(v, k + 12, x + a.x + b.x, y + a.y + b.y, z + a.z + b.z, cv, 1);
                    corner(v, k + 18, x + a.x - b.x, y + a.y - b.y, z + a.z - b.z, cu, 1);
                }
                d.at(eye).mesh(s, v);
            });
            // 頭は木屑と金箔に割れる
            FxStyle ware = kao.plain().lit(0.8F).soft(0);
            Vec3 f = face;
            c.draw(9, (d, u, age) -> {
                d.push().at(o.add(0, -0.03 * age * age, 0)).face(f);
                kao.draw(d, SIZE * (1 + 0.05F * age / 9), ware.erode(CoreCurve.smooth(u * 1.05F)));
                d.pop();
            });
            c.emit("rock_pebble").ramp(KIKUZU).matte().at(o.add(f.scale(2.2))).sphere(1.8F).outward().speed(0.14F, 0.42F).gravity(0.030F).bounce(0.3F).life(18, 36).size(0.05F, 0.16F).burst(40);
            c.emit("rock_pebble").ramp(SHU).matte().at(o.add(f.scale(2.2))).sphere(1.8F).outward().speed(0.12F, 0.36F).gravity(0.028F).bounce(0.3F).life(18, 36).size(0.05F, 0.14F).burst(26);
            c.emit("rock_pebble").ramp(KIN).glow(0.25F).bloom(0.3F).at(o.add(f.scale(3))).sphere(1.4F).outward().speed(0.10F, 0.30F).gravity(0.006F).drag(0.94F).turbulence(0.01F, 0.4F).life(26, 50).size(0.04F, 0.09F).tumble().burst(22);
        }

        private static void corner(float[] v, int k, double x, double y, double z, float u, float w) {
            v[k] = (float) x;
            v[k + 1] = (float) y;
            v[k + 2] = (float) z;
            v[k + 3] = u;
            v[k + 4] = w;
            v[k + 5] = 1;
        }
    }

    // ------------------------------------------------------------ 三: 噛む

    private static void kamu(FxContext c) {
        int n = (int) c.param(0, 0), eaten = (int) c.param(1, 0);
        Vec3 at = c.pos, dir = flat(c.dir), side = dir.cross(UP);
        float big = n == 2 ? 1.35F : 1;
        // 宙に残る金の歯形。上下が噛み合って、木の音とともに砕ける
        FxStyle ha = FxStyle.tile("flow", "noise").uvA(1, 1).calm(0.8F).ramp(KIN).glow(0.25F).bloom(0.35F).lit(0.2F).soft(0).solid(true), kuro = FxStyle.tile("noise").calm(0.8F).ramp(FxRamp.stops(0F, 0x0C0608, 0.6F, 0x2A1518, 1F, 0x6A3A34)).glow(0).lit(0.3F).soft(0);
        c.draw(11, (d, u, age) -> {
            float shut = CoreCurve.in(Math.min(1, (age + 1) / 1.6F)), bite = 0.62F * (1 - shut) + 0.05F + 0.10F * CoreCurve.smooth((age - 2) / 9), fade = CoreCurve.smooth((u - 0.30F) / 0.7F);
            d.push().at(at).face(dir).scale(big);
            for (int row = -1; row <= 1; row += 2) for (int i = 0; i < 11; i++) {
                float a = (i - 5) * 17F, r = 1.62F, y = row * (bite + 0.30F);
                d.push().rotY(a).move(0, y, r).rotX(row * (6 + 20 * bite));
                boolean fang = i == 2 || i == 8;
                d.scale(1, fang ? 1.45F : 1, 1).box(ha.erode(fade).alpha(1), 0.19F, 0.27F, 0.10F);
                d.move(0, row * 0.33F, -0.02F).box(kuro.erode(fade), 0.24F, 0.08F, 0.15F);
                d.pop();
            }
            d.pop();
        });
        // 拍子木のような衝撃: 横一文字の光と、輪
        FxStyle line = FxStyle.strip().ramp(KIN).glow(0.6F).heat(1.1F).bloom(0.8F).soft(0);
        c.draw(1, 6, (d, u, age) -> {
            float w = (3.0F + 1.5F * CoreCurve.out(u)) * big;
            d.beam(line, at.subtract(side.scale(w)), at.add(side.scale(w)), 0.34F * big * (1 - u) * (1 - u));
        });
        Te.leaves(c, "leaf_1", Te.AO).at(at).sphere(1.2F).outward().speed(0.16F, 0.46F * big).inherit(dir.scale(0.12)).life(18, 36).size(0.10F, 0.21F).burst(n == 2 ? 34 : 20);
        c.emit("rock_pebble").ramp(KIKUZU).matte().at(at).sphere(0.6F).outward().speed(0.14F, 0.40F * big).lift(0.08F).gravity(0.035F).bounce(0.35F).life(12, 24).size(0.04F, 0.10F).burst(n == 2 ? 22 : 12);
        c.emit(FxStyle.spark()).ramp(KIN).glow(1).bloom(0.8F).at(at).sphere(0.5F).outward().speed(0.2F, 0.55F * big).drag(0.88F).life(5, 11).size(0.025F, 0.06F).streak(1.7F).core().burst(n == 2 ? 24 : 14);
        FxGround g = c.ground(8);
        FxStyle dust = FxStyle.tile("smoke", "noise").uvA(8, 0.8F).uvB(11, 1).warp(0.3F).ramp(c.dustRamp(at)).matte().alpha(0.7F).edgeSoft(0.4F);
        c.draw(12, (d, t, k) -> d.groundRing(dust.erode(0.40F + 0.60F * t), at, 0.6F + 4.6F * big * CoreCurve.out(t), 1.6F + 5.6F * big * CoreCurve.out(t), 0.7F * (1 - t) + 0.08F, g));
        FxScreen.shake(n == 2 ? 0.75F : 0.42F, n == 2 ? 10 : 6, at, 26);
        // 食べられる災い: 紫の煙が、獅子の喉へ吸い込まれる
        if (eaten > 0) {
            Entity who = c.entity();
            c.emit("shadow_wisp").ramp(WAZAWAI).matte().lit(0.1F).at(at).sphere(1.1F).outward().speed(0.05F, 0.14F).attract(() -> {
                Shishi s = of(who);
                return s == null ? at.add(0, 3, 0) : s.mouth(0.7F);
            }, 0.10F, 0.6F).drag(0.92F).life(10, 18).size(0.3F, 0.6F).burst(8 + 3 * Math.min(4, eaten));
        }
    }

    // ------------------------------------------------------------ 厄除け

    private static void yaku(FxContext c) {
        if (!(c.entity() instanceof LivingEntity who)) return;
        boolean fp = c.mine() && FxAnchor.firstPerson(who);
        int n = (int) c.param(0, 0);
        double h = who.getBbHeight();
        FxStyle ring = FxStyle.brushRing(0.86F, 0.07F).ramp(KIN).glow(0.4F).bloom(0.4F).soft(0.2F);
        if (!fp) c.draw(16, (d, t, age) -> d.push().at(who.getPosition(d.partial()).add(0, h * (1.12 - 1.0 * CoreCurve.smooth(t)), 0)).rotX(-90).quad(ring.brush(1, 0.2F).alpha(1 - t * t).erode(CoreCurve.smooth(t * 1.4F - 0.4F)), 0.75F + 0.35F * t, 0.75F + 0.35F * t).pop());
        Te.leaves(c, "leaf_2", Te.AO).at(who.position().add(0, h + 0.3, 0)).ring(0.7F, 0.4F).upward(160).speed(0.03F, 0.09F).life(24, 44).size(0.08F, 0.14F).burst(fp ? 5 : 9);
        c.emit(FxStyle.spark()).ramp(KIN).glow(1).bloom(0.7F).at(who.position().add(0, h, 0)).ring(0.6F, 0.3F).upward(60).speed(0.05F, 0.14F).drag(0.92F).life(10, 20).size(0.02F, 0.045F).burst(fp ? 5 : 10);
        // 落ちた厄は、足もとで土に還る
        if (n > 0) c.emit("shadow_wisp").ramp(WAZAWAI).matte().lit(0.1F).at(who.position().add(0, h * 0.5, 0)).body(who).upward(170).speed(0.04F, 0.10F).gravity(0.01F).drag(0.93F).life(12, 22).size(0.2F, 0.4F).burst(6 + 3 * Math.min(4, n));
        if (fp) FxScreen.shake(0.16F, 5);
    }

    // ------------------------------------------------------------ 四: 青葉の嵐

    private static void chiru(FxContext c) {
        Vec3 at = c.pos;
        // 根もとから渦を巻いて立つ風
        FxStyle wind = FxStyle.tile("wind", "smoke").uvA(4, 1).scrollA(-0.05F, 0.01F).uvB(3, 1).calm(0.5F).ramp(KAZE).glow(0.12F).bloom(0.1F).soft(1).edge(0.02F, 0.40F).edgeSoft(0.6F);
        for (int i = 0; i < 3; i++) {
            int n = i;
            c.draw(i * 2, 24, (d, t, age) -> d.push().at(at.add(0, 0.1 + n * 1.6, 0)).rotY(age * (17 - 3 * n) + n * 120).tornado(wind.alpha(0.42F * (1 - t)).erode(0.25F + 0.75F * t), 1.2F + 2.6F * CoreCurve.out(t), 3.0F + (4.6F + n) * CoreCurve.out(t), 4.6F + 2.0F * n, 0.3F, 0.6F).pop());
        }
        FxGround g = c.ground(12);
        FxStyle dust = FxStyle.tile("smoke", "noise").uvA(9, 0.8F).uvB(13, 1).warp(0.3F).ramp(c.dustRamp(at)).matte().alpha(0.7F).edgeSoft(0.4F);
        c.draw(18, (d, t, k) -> d.groundRing(dust.erode(0.40F + 0.60F * t), at, 1 + 8 * CoreCurve.out(t), 2.4F + 9.4F * CoreCurve.out(t), 1.2F * (1 - t) + 0.1F, g));
        Te.leaves(c, "leaf_1", Te.AO).at(at.add(0, 2.5, 0)).box(3, 3, 3).tangent().speed(0.25F, 0.55F).orbit(5).turbulence(0.02F, 0.3F).drag(0.965F).life(36, 70).size(0.10F, 0.22F).burst(70);
        Te.leaves(c, "leaf_2", Te.AO).at(at.add(0, 5, 0)).box(4, 4, 4).tangent().speed(0.15F, 0.45F).orbit(4).turbulence(0.02F, 0.3F).drag(0.965F).life(40, 80).size(0.10F, 0.20F).burst(46);
        FxScreen.shake(0.6F, 12, at, 30);
        c.light(9, 0xDFF6A0, 1.6F, 12);
        // 静まった跡に、双葉が輪になって残る
        c.draw(10, 90, (d, t, age) -> {
            for (int i = 0; i < 9; i++) {
                float a = i * 0.698F + Te.hash(i) * 0.5F, r = 1.4F + 2.2F * Te.hash(i + 20);
                double x = at.x + Mth.cos(a) * r, z = at.z + Mth.sin(a) * r;
                Te.sprout(d, new Vec3(x, g.height(x, z), z), CoreCurve.back((age - i * 1.3F) / 7), age + i * 9, 0.30F + 0.16F * Te.hash(i + 40), 1 - CoreCurve.smooth((age - 72) / 16));
            }
        });
    }
}
