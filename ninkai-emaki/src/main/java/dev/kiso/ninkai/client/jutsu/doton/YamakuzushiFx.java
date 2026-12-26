package dev.kiso.ninkai.client.jutsu.doton;

import dev.kiso.ninkai.client.camera.CutList;
import dev.kiso.ninkai.client.fx.Curve;
import dev.kiso.ninkai.client.fx.FxContext;
import dev.kiso.ninkai.client.fx.FxDebris;
import dev.kiso.ninkai.client.fx.FxDraw;
import dev.kiso.ninkai.client.fx.FxGround;
import dev.kiso.ninkai.client.fx.FxNode;
import dev.kiso.ninkai.client.fx.FxRamp;
import dev.kiso.ninkai.client.fx.FxRegistry;
import dev.kiso.ninkai.client.fx.FxScreen;
import dev.kiso.ninkai.client.fx.FxStyle;
import dev.kiso.ninkai.client.fx.stage.Kage;
import dev.kiso.ninkai.client.fx.stage.SkyTone;
import dev.kiso.ninkai.client.fx.stage.Sakuga;
import dev.kiso.ninkai.client.fx.stage.Stage;
import dev.kiso.ninkai.client.jutsu.BodyFx;
import dev.kiso.ninkai.client.combat.melee.Bosom;
import dev.kiso.ninkai.client.jutsu.ChargeFx;
import dev.kiso.ninkai.client.jutsu.CoreCurve;
import dev.kiso.ninkai.client.sound.LoopSound;
import dev.kiso.ninkai.combat.entity.JutsuZone;
import dev.kiso.ninkai.jutsu.JutsuRank;
import dev.kiso.ninkai.jutsu.pack.doton.Yamakuzushi;
import dev.kiso.ninkai.jutsu.pack.doton.Yamakuzushi.Michi;
import java.util.List;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

/**
 * 題: 掛け軸の山。松と鳥居と注連縄の岩を載せた山水画の山が、絵から抜けて空を渡り、敵の上へ据えられ、割れて崩れる。
 * 流れ: 溜め…背後の地が割れて頂が覗く → 三度に分けて根こそぎ引き抜かれ、土が滝になってこぼれる(0〜30) → 腹を見せて頭上を越え(50)、影が地を走る → 靄をまとって静止、頂の鈴がひとつ(52〜60) → 落ちる(60〜68) → 大地が畳のようにめくれて波打つ → 山はひと呼吸だけ聳え、罅が開き(80〜88) → 山肌が塊ごと滑り、土の波が押し寄せる(〜128) → 瓦礫と傾いた鳥居だけが残り、ゆっくり沈む(〜236)。
 * 見せ場: 背後から山が生える所、頭上を覆う根と土の腹、鈴の鳴る静止、着地で反り返る大地、鳥居ごと流れる山崩れ。
 */
final class YamakuzushiFx {
    private static final int FREE = Yamakuzushi.FREE, OVER = Yamakuzushi.OVER, DROP = Yamakuzushi.DROP, HIT = Yamakuzushi.HIT, SLIDE = Yamakuzushi.SLIDE, REST = Yamakuzushi.REST, GONE = Yamakuzushi.GONE;
    /** 古い絹本の空: 煤けた天、黄土の地平、生成りの靄 */
    private static final SkyTone KINU = SkyTone.of(0x35302A, 0x8A7250, 0xE2C284).cloud(0.55F, 0x5C4C3A, 0xEADDC0).swirl(0.10F).glow(0xFFE6B0, 0.35F).land(0xDCC7A0, 0.50F, 0.16F).dim(0.26F).haze(0.34F);
    /** 落ちた後: 土に煙る空 */
    private static final SkyTone TUTI = SkyTone.of(0x4A3B2C, 0x94754E, 0xC79C60).cloud(0.70F, 0x57442F, 0xC4A06C).swirl(0.05F).glow(0xFFD890, 0.25F).land(0xD0B084, 0.52F, 0.20F).dim(0.30F).haze(0.46F);
    private static final Kage DERU = Kage.of(0xD8B068, 0x150C07, 0xFFF4DC, 2).flip(1), UTU = Kage.of(0xF4E9CE, 0x140B07, 0xB8442A, 2).then(0x140B07, 0xF4E9CE, 0xD8B068, 1);
    /** 靄。下は影に、上は生成り */
    private static final FxRamp MOYA = FxRamp.stops(0F, 0x6A5C4C, 0.3F, 0xA8987E, 0.55F, 0xD9CDB2, 0.8F, 0xF1E9D6, 1F, 0xFFFDF4);

    private YamakuzushiFx() {}

    static void register() {
        FxRegistry.registerEntity("doton/yamakuzushi/yama", (JutsuZone e) -> new Yama(e));
        ChargeFx.register("doton/yamakuzushi", YamakuzushiFx::stir);
    }

    private static float hash(int i) {
        return RockMesh.hash(i);
    }

    // ------------------------------------------------------------ 溜め

    /** 溜めるほど、背後の地が盛り上がって頂の岩が覗く。足もとの小石が浮く */
    private static void stir(FxContext c, List<FxNode> nodes, ChargeFx.Level level) {
        if (!(c.entity() instanceof LivingEntity who)) return;
        Vec3 f = Vec3.directionFromRotation(0, who.getYRot()), src0 = who.position().subtract(f.scale(Yamakuzushi.BEHIND)), src = new Vec3(src0.x, Iwakumi.ground(c.level, src0.add(0, 1, 0), who.getY()), src0.z);
        FxStyle[] skin = Iwakumi.skins(c, src);
        FxRamp dust = RockMesh.dust(c, src.add(0, 0.2, 0));
        Iwakumi yama = Iwakumi.of("yama"), slab = Iwakumi.of("hen_2");
        float s = Yamakuzushi.SIZE;
        nodes.add(c.draw(-1, (d, t, age) -> {
            float k = CoreCurve.smooth(level.at(d.partial()));
            if (k <= 0.02F) return;
            Vec3 at = src.add(Math.sin(age * 2.7) * 0.04, (-19.5 + 5 * k) * s, Math.cos(age * 3.1) * 0.04);
            d.at(at).litFrom(src.add(0, 2, 0)).face(f).scale(s);
            yama.top(d, skin, 13);
            for (int i = 0; i < 9; i++) {
                float a = i * 40 + 22 * hash(i * 5), q = 2.1F * s * (0.5F + 0.5F * k) + 0.3F * hash(i * 3), z = 1.3F + 0.5F * hash(i * 9);
                Vec3 o = new Vec3(Mth.sin(a * Mth.DEG_TO_RAD), 0, Mth.cos(a * Mth.DEG_TO_RAD)), p = src.add(o.scale(q));
                d.at(p.add(0, 0.05, 0)).litFrom(p.add(0, 1.4, 0)).face(o).scale(z).move(0, 0, 1.15).rotX(48 * k + 2 * Mth.sin(age * 1.7F + i)).move(0, 0, -1.15);
                slab.draw(d, skin, 0, false);
            }
        }));
        nodes.add(c.every(-1, a -> {
            float k = level.at(0);
            if (a % 2 == 0) {
                double th = c.rand(0, Mth.TWO_PI), r = c.rand(0.8F, 3.2F);
                Vec3 p = who.position().add(Math.cos(th) * r, 0, Math.sin(th) * r), g = new Vec3(p.x, Iwakumi.ground(c.level, p.add(0, 1, 0), p.y) + 0.06, p.z);
                c.emit("rock_pebble").ramp(dust).matte().at(g).sphere(0.1F).upward(8).speed(0.02F, 0.05F + 0.05F * k).gravity(-0.0012F).drag(0.97F).life(20, 36).size(0.05F, 0.10F + 0.06F * k).playSpeed().randomStart().burst(1 + (int) (2 * k));
                c.emit("smoke_poof_small").ramp(dust).matte().soft(0.4F).at(src.add(0, 0.3, 0)).ring((1.4F + 1.2F * k) * s, 0.4F).upward(40).speed(0.03F, 0.10F).drag(0.9F).life(12, 22).size(0.25F, 0.55F).rotation(-40, 40).burst(2);
            }
            if (a % 5 == 0) FxScreen.shake(0.10F + 0.22F * k, 7, who.position(), 16);
        }));
        LoopSound.follow(who, "doton.yamakuzushi.tame", 0.9F, () -> level.at(0) > 0).fade(10, 5);
    }

    // ------------------------------------------------------------ 山

    /** 崩れる塊ひとつの行き先 */
    private record Kuzure(float start, float time, Vec3 dir, float dist, double floor, float turn, float skew) {}

    private static final class Yama extends BodyFx<JutsuZone> {
        private final Iwakumi yama = Iwakumi.of("yama");
        private final float S;
        private Michi way;
        private Vec3 at, fwd, side;
        private FxStyle[] skin;
        private FxRamp dust, dustAt;
        private FxStyle stream, streamSoft, moya, shadow, front, streak, veil;
        private FxGround near, road;
        private Kuzure[] fall;
        private int endAge = -1;

        Yama(JutsuZone e) {
            super(e);
            S = e.fxScale();
        }

        private void begin() {
            LivingEntity who = e.owner();
            at = e.position();
            double meY = who == null ? at.y : who.getY();
            Michi m = Michi.of(at, e.fxParam(), S, meY, meY);
            way = Michi.of(at, e.fxParam(), S, meY, Iwakumi.ground(c.level, new Vec3(m.src().x, meY + 1, m.src().z), meY));
            fwd = way.fwd();
            side = new Vec3(-fwd.z, 0, fwd.x);
            Vec3 src = way.src();
            skin = Iwakumi.skins(c, src);
            dust = RockMesh.dust(c, src.add(0, 0.2, 0));
            dustAt = RockMesh.dust(c, at.add(0, 0.2, 0));
            stream = FxStyle.tile("smoke", "noise").uvA(1, 1.6F).scrollA(0, 0.11F).uvB(2, 2.6F).scrollB(0.004F, 0.15F).warp(0.25F).calm(0.5F).ramp(dust).matte().edge(0.24F, 0.02F).edgeSoft(0.22F).soft(0.3F);
            streamSoft = FxStyle.tile("smoke", "noise").uvA(1.4F, 1).scrollA(0, 0.07F).uvB(2, 1.8F).scrollB(0.004F, 0.10F).warp(0.4F).calm(0.7F).ramp(dust).matte().alpha(0.55F).edge(0.38F, 0.02F).edgeSoft(0.4F).soft(0.5F);
            moya = FxStyle.tile("smoke", "noise").uvA(3, 0.6F).scrollA(0.0022F, 0).uvB(5, 1.0F).scrollB(-0.0016F, 0.001F).warp(0.3F).calm(0.72F).ramp(MOYA).glow(0.03F).bloom(0).lit(0.6F).edge(0.02F, 0.30F).edgeSoft(0.20F).soft(0.8F);
            shadow = FxStyle.tile("noise").uvA(3, 2).calm(0.92F).ramp(FxRamp.INK).glow(0).bloom(0).lit(1).edge(0, 0.10F).edgeSoft(0.5F).soft(0);
            front = FxStyle.tile("smoke", "noise").uvA(8, 1.3F).scrollA(0.002F, 0.055F).uvB(5, 2).scrollB(-0.004F, 0.08F).warp(0.45F).calm(0.58F).ramp(dustAt).matte().edge(0.04F, 0).edgeSoft(0.22F).soft(0.9F);
            streak = FxStyle.tile("wind", "noise").uvA(1, 0.5F).scrollA(0, -0.16F).uvB(2, 0.8F).scrollB(0, -0.22F).calm(0.4F).ramp(MOYA).glow(0.03F).bloom(0).lit(0.5F).alpha(0.85F).edge(0.30F, 0.34F).edgeSoft(0.12F).soft(0.3F);
            veil = FxStyle.tile("wind", "noise").uvA(6, 0.5F).uvB(4, 1).scrollA(0.004F, 0.03F).calm(0.5F).ramp(dustAt).matte().alpha(0.85F).edge(0.05F, 0.45F).edgeSoft(0.25F).soft(0.4F);
            near = FxGround.around(c.level, at, 26);
            double gap = at.subtract(way.me()).horizontalDistance();
            road = FxGround.around(c.level, src.lerp(at, 0.5), (float) Math.min(44, (gap + Yamakuzushi.BEHIND) * 0.5 + 12));
            plan();
            stage(who);
        }

        /** どの塊が、いつ、どこへ流れるか。根と草の縁は動かず、最後まで山の裾として残る */
        private void plan() {
            fall = new Kuzure[yama.size()];
            for (int i = 0; i < fall.length; i++) {
                float[] h = yama.heart[i];
                if (h[1] < 1.6F) continue;
                Vec3 w = world(h).subtract(at).multiply(1, 0, 1), dir = w.scale(1 / Math.max(1, w.length())).add(fwd.scale(0.55)).add(side.scale((hash(i * 7) - 0.5F) * 1.1)).normalize();
                // 術者の側へは流さない
                double toMe = -dir.dot(fwd);
                if (toMe > 0.45) dir = side.scale(Math.signum(dir.dot(side) + 0.001)).add(fwd.scale(0.12 + 0.5 * hash(i * 9))).normalize();
                float up = Mth.clamp(h[1] / 19F, 0, 1), dist = (5.5F + 9.5F * hash(i * 13 + 2) + 3 * up) * S;
                Vec3 end = at.add(w).add(dir.scale(dist));
                fall[i] = new Kuzure(SLIDE - 5 + 13 * (1 - up) + 9 * hash(i * 17 + 1), 20 + 14 * hash(i * 23 + 4) + 7 * up, dir, dist, near.height(end.x, end.z) + (0.35 + 0.4 * hash(i * 29)) * S, (0.6F + 0.9F * hash(i * 31)) * (150 + 260 * hash(i * 37)), (hash(i * 41) - 0.5F) * 70);
            }
        }

        /** 模型の点 → 着地した後の世界の点 */
        private Vec3 world(float[] p) {
            return at.add(side.scale(-p[0] * S)).add(fwd.scale(p[2] * S)).add(0, p[1] * S, 0);
        }

        // -------------------------------------------------- 舞台

        private void stage(LivingEntity who) {
            Stage.sky(at.lerp(way.src(), 0.5), 170, KINU, 12, HIT - 12, 6).glowAt(() -> at.add(fwd.scale(70)).add(0, 20, 0));
            if (c.mine()) Stage.quiet(HIT + 60);
            if (who == null) return;
            Bosom.keep(who, HIT + 110);
            CutList l = CutList.of(who, JutsuRank.S);
            boolean low = S < Yamakuzushi.SIZE * 0.8F;
            Vec3 src = way.src();
            // 一: 術者の前の地面すれすれから。背後で山が生える
            l.cut(23).from(l.me(2.0, 0.35, 5.2)).to(l.me(1.5, 0.3, 4.2)).look(l.me(-0.2, 1.7, 0)).lookTo(() -> src.add(0, 9 * S, 0).lerp(who.position().add(0, 2, 0), 0.45)).fov(0.10F, 0.26F).roll(-5, -1);
            // 二: 術者の背中越しに見上げる。根と土の腹が頭上を渡る
            l.cut(OVER - 5 - 23).from(l.me(-1.1, 0.4, -3.2)).to(l.me(-1.4, 0.5, -4.0)).look(l.me(0, 7.5, 1.5)).lookTo(() -> centre(0).add(0, 2 * S, 0).lerp(who.position().add(0, 6, 9), 0.4)).fov(0.22F, 0.24F).roll(4, 0).wipe(Sakuga.Wipe.SUMI, 8, 0xD8B068);
            if (low) {
                l.cut(HIT + 16 - (OVER - 5)).from(l.me(1.4, 0.6, -3.4)).to(l.me(1.6, 0.5, -4.4)).look(() -> at.add(0, 4, 0)).fov(0.10F, 0.16F);
                l.cut(40).from(l.me(1.8, 1.0, -4.4)).to(l.me(2.0, 1.6, -5.4)).look(() -> at.add(0, 2.5, 0)).fov(0.10F, 0.06F);
            } else {
                int lr = l.side(at, 27, 4, 8, at.add(0, 16, 0));
                // 三: 横からの引き。靄をまとって浮く山と、豆粒の術者、広がる影
                l.cut(DROP + 1 - (OVER - 5)).from(l.aim(at, lr * 31, 5.0, 15)).to(l.aim(at, lr * 29, 4.2, 14)).look(() -> at.add(0, 13, 0).add(fwd.scale(-3))).fov(0.14F, 0.10F).ease(CutList::linear).free().wipe(Sakuga.Wipe.HARAI, 7, 0xB8863C);
                // 四: 真下に近い地面すれすれ。落ちてくる腹、そして着地
                l.cut(21).from(l.aim(at, lr * 15, 0.7, 11)).to(l.aim(at, lr * 17.5, 1.5, 13)).look(() -> at.add(0, e.age() < HIT ? 9 : 7.5, 0)).fov(0.24F, 0.16F).roll(4, -2).free();
                // 五: 山崩れの行く手から。土の波が迫る
                l.cut(34).from(l.aim(at, lr * 9, 2.6, -21)).to(l.aim(at, lr * 11, 3.6, -26)).look(() -> at.add(0, 7.5, 0)).lookTo(() -> at.add(0, 3.5, 0)).fov(0.16F, 0.12F).roll(-3, 1).free().wipe(Sakuga.Wipe.KIRI, 6, 0xFFE9B8);
            }
            // 六: 残心。土煙の中の術者の背と、瓦礫の山
            l.cut(26).from(l.me(-1.5, 2.9, -4.4)).to(l.me(-2.1, 3.8, -5.6)).look(() -> who.position().add(0, 1.4, 0).lerp(at.add(0, 2.4, 0), 0.55)).roll(3, 0).fov(0.04F, 0.10F).wipe(Sakuga.Wipe.YABURE, 9);
            l.out(12);
            // 一人称: 頭上を渡る腹を仰ぐ → 的の上に据わった山 → 落ちるのを追う → 聳える山 → 崩れる
            l.gaze(FREE + 4, 9, () -> centre(0).add(0, -5 * S, 0), 0.62F, -2, 0).gaze(OVER - 2, 9, () -> at.add(0, 9 * S, 0), 0.62F).gaze(DROP, 6, () -> at.add(0, 6 * S, 0), 0.75F).gaze(HIT, 3, () -> at.add(0, 9 * S, 0), 0.6F, -4, 1.2F).gaze(SLIDE - 6, 12, () -> at.add(0, 6 * S, 0), 0.6F).gaze(REST - 10, 18, null, 0);
            l.play();
        }

        private Vec3 centre(float partial) {
            return way.where(Math.max(0, age - 1 + partial));
        }

        // -------------------------------------------------- 毎 tick

        @Override
        protected void update() {
            if (age == 0) begin();
            if (e.ending() && endAge < 0) endAge = age;
            Vec3 o = way.where(age), src = way.src();
            if (age == 2) {
                crown(src, 5.5F * S, 3.4F, 20, dust);
                FxScreen.shake(0.6F, 14, src, 40);
                c.decal(FxStyle.sprite("rock_crack_1").ramp(FxRamp.INK).glow(0).bloom(0).lit(1).alpha(0.8F).frame(11.9F), src, 11 * S, c.rand(0, 360), GONE);
            }
            if (age == Yamakuzushi.BREAK && c.mine()) Stage.kage(DERU, () -> src.add(0, 7 * S, 0));
            // 三度の引き抜き。そのたびに地が跳ねる
            if (age == 1 || age == 9 || age == 17) {
                crown(src, 7.6F * S, 3.0F + age * 0.08F, 22, dust);
                FxDebris.burst(c.level, RockMesh.soil(c, src.add(0, 0.2, 0)), src.add(0, 0.6, 0), new Vec3(0, 1, 0), 0.9F, 0.75F, 14, 0.55F * S, c.random);
                FxScreen.shake(0.75F, 13, src, 44);
            }
            if (age < FREE + 6) c.emit("smoke_billow").ramp(dust).matte().soft(0.9F).at(src.add(0, 0.5, 0)).ring(8.4F * S, 0.8F).outward().lift(0.03F).speed(0.10F, 0.26F).drag(0.88F).life(22, 40).size(0.7F * S, 1.7F * S).sizeCurve(Curve.of(0, 0.35F, 0.35F, 1, 1, 1.35F)).erode(Curve.of(0, 0, 0.35F, 0.15F, 1, 1)).rotation(-40, 40).burst(4);
            if (age > 6 && age < HIT) shed(o);
            if (age > FREE - 4 && age < HIT) {
                // 影の落ちた地面が、空気に押されて煙る
                Vec3 g = new Vec3(o.x, road.height(o.x, o.z) + 0.1, o.z);
                if (age % 2 == 0) c.emit("dust_kick").ramp(dustAt).matte().soft(0.5F).at(g).ring(8 * S, 1.5F).outward().speed(0.05F, 0.16F).drag(0.9F).life(12, 22).size(0.35F, 0.7F).alpha(Curve.of(0, 0.7F, 0.6F, 0.6F, 1, 0)).burst(3);
                FxScreen.shake(0.16F, 4, o, 34);
            }
            if (age == OVER + 2 && c.mine()) Stage.hush(5);
            if (age == HIT - 3 && c.mine()) Sakuga.hold(3, 0.05F);
            if (age == HIT) hit();
            if (age > HIT + 4 && age < SLIDE + 6 && age % 2 == 0) crumbs(age > HIT + 10 ? 5 : 2);
            if (age == SLIDE - 4) {
                FxScreen.shake(0.8F, 30, at, 48);
                for (int k = 0; k < 8; k++) crumbs(4);
            }
            if (age >= SLIDE && age < SLIDE + 28) rush(age - SLIDE);
            if (age > SLIDE && age < REST + 20 && fall != null) for (int i = age % 3; i < fall.length; i += 3) tumble(i);
        }

        /** 根の土が滝になってこぼれ、松葉と小石が降る */
        private void shed(Vec3 o) {
            float busy = age < FREE + 6 ? 1 : age < OVER ? 0.6F : 0.35F;
            c.emit("rock_pebble").ramp(dust).matte().at(o.add(0, -2.5 * S, 0)).sphere(6.5F * S).dir(new Vec3(0, -1, 0), 20).speed(0.05F, 0.2F).gravity(0.045F).bounce(0.3F).life(26, 44).size(0.08F, 0.24F).playSpeed().randomStart().burst(Math.round(9 * busy));
            if (age % 3 == 0) FxDebris.burst(c.level, RockMesh.soil(c, way.src().add(0, 0.2, 0)), o.add(c.rand(-6, 6) * S, -2.5 * S, c.rand(-6, 6) * S), new Vec3(0, -1, 0), 0.5F, 0.12F, Math.round(3 * busy), 0.42F, c.random);
            if (age > FREE - 8 && age % 2 == 0) c.emit("leaf_" + 1).ramp(FxRamp.stops(0F, 0x16281C, 0.5F, 0x35583A, 1F, 0x7C9C5C)).matte().at(o.add(0, 6 * S, 0)).sphere(7 * S).dir(new Vec3(0, -1, 0), 50).speed(0.03F, 0.10F).gravity(0.006F).drag(0.96F).turbulence(0.02F, 0.5F).life(40, 70).size(0.07F, 0.14F).tumble().randomStart().burst(2);
        }

        /** 罅から噴く土と、こぼれる石 */
        private void crumbs(int n) {
            for (int k = 0; k < n; k++) {
                float a = c.rand(0, Mth.TWO_PI), h = c.rand(1, 13), r = (8.4F - h * 0.45F) * S;
                Vec3 o = new Vec3(Mth.sin(a), 0, Mth.cos(a)), p = at.add(o.scale(r)).add(0, h * S, 0);
                c.emit("smoke_poof_small").ramp(dust).matte().soft(0.5F).at(p).sphere(0.4F).dir(o.add(0, -0.3, 0), 30).speed(0.06F, 0.16F).drag(0.9F).life(14, 26).size(0.4F, 0.9F).rotation(-40, 40).burst(2);
                c.emit("rock_pebble").ramp(dust).matte().at(p).sphere(0.4F).dir(o, 40).speed(0.05F, 0.16F).gravity(0.045F).bounce(0.4F).life(24, 40).size(0.08F, 0.22F).playSpeed().randomStart().burst(3);
            }
        }

        private void hit() {
            if (c.mine()) {
                Stage.kage(UTU, () -> at.add(0, 5 * S, 0));
                c.after(3, () -> Sakuga.look(Sakuga.Look.HANGA, 1, 10, 8, 0x1C0F08, 0xE8BE72));
            }
            Stage.sky(at, 170, TUTI, 3, GONE - HIT - 80, 70);
            Vec3 g = at.add(0, 0.1, 0);
            crown(at, 9.5F * S, 4.6F * S, 34, dustAt);
            crown(at, 13.5F * S, 2.6F * S, 26, dustAt);
            c.draw(16, (d, t, a) -> {
                float k = 9 + 24 * CoreCurve.out(t);
                d.groundRing(veil.erode(0.08F + 0.92F * t), at, k * S * 0.72F, k * S, 1.2F * (1 - t) + 0.1F, near);
            });
            FxDebris.burst(c.level, RockMesh.soil(c, g), g, new Vec3(0, 1, 0), 1.0F, 1.1F, 26, 0.6F * S, c.random);
            for (int i = 0; i < 12; i++) {
                float a = i * 30 + c.rand(-10, 10);
                Vec3 o = new Vec3(Mth.sin(a * Mth.DEG_TO_RAD), 0, Mth.cos(a * Mth.DEG_TO_RAD)), p = at.add(o.scale(9 * S));
                FxDebris.burst(c.level, RockMesh.soil(c, p.add(0, 0.2, 0)), p.add(0, 0.4, 0), o.add(0, 0.9, 0).normalize(), 0.5F, 0.72F, 3, 0.42F * S, c.random);
                c.emit("smoke_billow").ramp(dustAt).matte().soft(1).at(p).sphere(0.8F).dir(o.add(0, 0.18, 0), 16).speed(0.35F, 0.75F).drag(0.88F).life(28, 52).size(1.0F * S, 2.4F * S).sizeCurve(Curve.of(0, 0.35F, 0.35F, 1, 1, 1.4F)).erode(Curve.of(0, 0, 0.35F, 0.12F, 1, 1)).rotation(-40, 40).burst(3);
            }
            c.emit("rock_pebble").ramp(dustAt).matte().at(g).ring(9 * S, 1).outward().lift(0.35F).speed(0.2F, 0.8F).gravity(0.045F).drag(0.98F).bounce(0.4F).life(26, 52).size(0.08F, 0.24F).playSpeed().randomStart().burst(60);
            c.decal(FxStyle.sprite("rock_crack_2").ramp(FxRamp.INK).glow(0).bloom(0).lit(1).alpha(0.9F).frame(11.9F), at, 17 * S, c.rand(0, 360), GONE - HIT);
            c.draw(40, this::ripple);
            c.draw(12, (d, t, a) -> d.warpRing(at.add(0, 2, 0), 18, t, 0.2F, 1.3F * (1 - t)));
            FxScreen.shake(1.3F, 26, at, 70);
            if (FxScreen.near(at, 60) > 0.2F) {
                FxScreen.impact(2, false);
                FxScreen.radialBlur(0.45F, 7);
            }
            c.after(5, () -> FxScreen.shake(0.6F, 26, at, 60));
        }

        /** 大地が畳のようにめくれ、輪になって外へ伝わる */
        private void ripple(FxDraw d, float t, float a) {
            for (int ring = 0; ring < 2; ring++) {
                float own = a - ring * 8;
                if (own <= 0 || own > 24) continue;
                int n = 17 + ring * 5;
                for (int i = 0; i < n; i++) {
                    float k = own - 5 * hash(i * 11 + ring * 70);
                    if (k <= 0 || k > 17) continue;
                    float th = (i + 0.6F * hash(i * 3 + ring * 40)) / n * Mth.TWO_PI, r = (10.4F + 4.6F * ring + 1.7F * hash(i * 7 + ring)) * S;
                    float up = k < 3 ? CoreCurve.out(k / 3) : 1 - CoreCurve.smooth((k - 3) / 13);
                    Vec3 o = new Vec3(Mth.sin(th), 0, Mth.cos(th)), p = at.add(o.scale(r));
                    double g = near.height(p.x, p.z);
                    if (Math.abs(g - at.y) > 4) continue;
                    float z = (2.0F + 0.9F * hash(i * 19)) * S * (1 - 0.18F * ring);
                    d.at(new Vec3(p.x, g + 0.04 - 0.25 * (1 - up), p.z)).litFrom(new Vec3(p.x, g + 2, p.z)).face(o).rotY((hash(i * 5) - 0.5F) * 30).scale(z, z, z * 0.9F).move(0, 0, 1.15).rotX((44 - 10 * ring) * up).move(0, 0, -1.15);
                    Iwakumi.of("hen_" + (1 + i % 3)).draw(d, skin, 0, false);
                }
            }
        }

        /** 押し寄せる土の波の、足もと */
        private void rush(int i) {
            float r = reach(i);
            for (int k = 0; k < 7; k++) {
                Vec3 o = heading(c.rand(-1, 1)), p = at.add(o.scale(r * c.rand(0.82F, 1.05F)));
                p = new Vec3(p.x, near.height(p.x, p.z) + 0.5, p.z);
                c.emit("smoke_billow").ramp(dustAt).matte().soft(1).at(p).sphere(0.8F).dir(o.add(0, 0.35, 0), 22).speed(0.18F, 0.45F).drag(0.88F).life(24, 46).size(0.9F * S, 2.2F * S).sizeCurve(Curve.of(0, 0.35F, 0.35F, 1, 1, 1.4F)).erode(Curve.of(0, 0, 0.35F, 0.12F, 1, 1)).rotation(-40, 40).burst(1);
                c.emit("rock_pebble").ramp(dustAt).matte().at(p).sphere(0.8F).dir(o.add(0, 0.7, 0), 30).speed(0.2F, 0.55F).gravity(0.045F).bounce(0.4F).life(20, 36).size(0.08F, 0.24F).playSpeed().randomStart().burst(2);
                if (k < 2) FxDebris.burst(c.level, IwayariFx.stone(c, p), p, o.add(0, 0.8, 0).normalize(), 0.5F, 0.5F, 1, 0.45F * S, c.random);
            }
            if (i % 5 == 0) FxScreen.shake(0.6F - 0.012F * i, 8, at.add(fwd.scale(r)), 30);
        }

        private float reach(float i) {
            return (7 + 14 * (1 - (float) Math.pow(1 - Math.min(1, i / 26F), 1.7))) * S;
        }

        /** u=-1..1 → 術者の側を除いた向き */
        private Vec3 heading(float u) {
            float a = u * 2.32F;
            return fwd.scale(Mth.cos(a)).add(side.scale(Mth.sin(a)));
        }

        private void tumble(int i) {
            Kuzure k = fall[i];
            if (k == null) return;
            float q = (age - k.start) / k.time;
            if (q <= 0.05F || q >= 1) return;
            Vec3 p = place(i, age);
            c.emit("smoke_poof_small").ramp(dustAt).matte().soft(0.6F).at(p).sphere(0.7F).speed(0.02F, 0.08F).drag(0.9F).life(16, 30).size(0.5F * S, 1.1F * S).rotation(-40, 40).burst(1);
        }

        private Vec3 place(int i, float age) {
            Kuzure k = fall[i];
            Vec3 p = world(yama.heart[i]);
            float q = CoreCurve.clamp((age - k.start) / k.time), run = 1 - (1 - q) * (1 - q);
            double down = Math.pow(1 - q, 1.5), hop = Math.abs(Math.sin(q * Math.PI * 3)) * (1 - q) * 1.7 * S * CoreCurve.clamp(q * 5);
            Vec3 h = p.add(k.dir.scale(k.dist * run));
            return new Vec3(h.x, Mth.lerp(down, k.floor, p.y) + (q > 0 ? hop : 0), h.z);
        }

        // -------------------------------------------------- 描く

        @Override
        public void render(FxDraw d, float partial) {
            if (way == null) return;
            float a = Math.max(0, age - 1 + partial), sink = CoreCurve.in((a - (GONE - 46)) / 46F);
            if (endAge >= 0 && endAge < DROP) sink = 1; // 術者が倒れた: 山は土に還って降る
            Vec3 o = way.where(a);
            shade(d, a, o);
            if (a < FREE + 26) socket(d, a);
            if (a < HIT) {
                streams(d, a, o);
                mist(d, a);
                if (a > DROP - 1) falling(d, a, o);
            }
            if (a >= SLIDE - 2 && a < SLIDE + 44) surge(d, a - SLIDE);
            if (sink >= 1) return;
            if (a < HIT + 8) {
                Vec3 v = way.where(a + 1).subtract(way.where(a - 1)).scale(0.5);
                float lean = (float) Mth.clamp(v.dot(fwd) * 7, -4, 11) * CoreCurve.smooth((a - FREE + 6) / 8);
                float shake = a < FREE ? 0.10F : 0.02F;
                d.at(o.add(Mth.sin(a * 2.3F) * shake, 0, Mth.cos(a * 2.9F) * shake)).litFrom(o.add(0, a < 12 ? 21 * S : 8, 0)).face(fwd).rotX(lean).rotZ(1.6F * Mth.sin(a * 0.13F)).scale(S);
                yama.draw(d, skin);
                return;
            }
            // 着いた後は塊ごと。罅が開き、上から崩れる
            float open = 0.012F + 0.050F * CoreCurve.smooth((a - HIT - 9) / 9F);
            double drop = sink * 6 * S;
            for (int i = 0; i < yama.size(); i++) {
                float[] h = yama.heart[i];
                Vec3 p = world(h).add(o.subtract(at));
                Kuzure k = fall[i];
                if (k == null || a < k.start) {
                    float w = (0.6F + 0.8F * hash(i * 3)) * open * CoreCurve.clamp(h[1] / 3 + 0.6F), tr = a > HIT + 12 && k != null ? 0.05F * Mth.sin(a * 2.6F + i) : 0;
                    p = p.add(side.scale(-h[0] * S * w)).add(fwd.scale(h[2] * S * w)).add(tr, -drop, tr * 0.6);
                    d.at(p).litFrom(p.add(side.scale(-h[0] * 0.2)).add(fwd.scale(h[2] * 0.2)).add(0, 2.5, 0)).face(fwd).scale(S).move(-h[0], -h[1], -h[2]);
                    yama.draw(d, skin, i, k == null ? a > SLIDE : a > HIT + 9);
                } else {
                    float q = CoreCurve.clamp((a - k.start) / k.time), run = 1 - (1 - q) * (1 - q);
                    p = place(i, a).add(0, -drop * 0.55, 0);
                    // 流れる向きへ転がる
                    d.at(p).litFrom(p.add(0, 1.6, 0)).face(k.dir).rotX(k.turn * run).rotZ(k.skew * run).rotY(back(k.dir)).scale(S * (1 - 0.10F * run)).move(-h[0], -h[1], -h[2]);
                    yama.draw(d, skin, i, true);
                }
            }
        }

        /** dir へ向けた後、模型の向き（fwd）へ戻す角度 */
        private float back(Vec3 dir) {
            return (float) Math.toDegrees(Math.atan2(fwd.x, fwd.z) - Math.atan2(dir.x, dir.z));
        }

        /** 地を走る影 */
        private void shade(FxDraw d, float a, Vec3 o) {
            if (a < 8 || a > HIT + 1) return;
            FxGround g = a > OVER - 4 ? near : road;
            float in = CoreCurve.smooth((a - 8) / 10), close = CoreCurve.smooth((a - DROP) / (HIT - DROP)), r = (10.5F - 1.4F * close) * S;
            Vec3 p = new Vec3(o.x, g.height(o.x, o.z), o.z);
            d.groundRing(shadow.alpha((0.34F + 0.30F * close) * in), p, 0, r, 0.03F, g);
            d.groundRing(shadow.alpha((0.16F + 0.14F * close) * in), p, r * 0.98F, r * 1.22F, 0.03F, g);
        }

        /** 抜けた跡: 地の皮が輪になってめくれ上がり、抜け切ると伏せる */
        private void socket(FxDraw d, float a) {
            Vec3 src = way.src();
            int n = 18;
            for (int i = 0; i < n; i++) {
                float own = a - 1.5F - 3 * hash(i * 13), th = (i + 0.5F * hash(i * 7)) / n * Mth.TWO_PI;
                if (own <= 0) continue;
                float up = own < 4 ? 1.25F * CoreCurve.out(own / 4) : 1.25F - 0.25F * CoreCurve.smooth((own - 4) / 6);
                float gone = CoreCurve.smooth((a - FREE - 8) / 16);
                Vec3 o = new Vec3(Mth.sin(th), 0, Mth.cos(th)), p = src.add(o.scale((8.1F + 0.9F * hash(i * 3)) * S));
                double g = road.height(p.x, p.z);
                if (Math.abs(g - src.y) > 4) g = src.y;
                float z = (2.6F + 1.0F * hash(i * 19)) * S;
                d.at(new Vec3(p.x, g + 0.1 - 1.4 * gone, p.z)).litFrom(new Vec3(p.x, g + 2.4, p.z)).face(o).rotY((hash(i * 5) - 0.5F) * 24).scale(z).move(0, 0, 1.15).rotX((38 + 18 * hash(i * 23)) * up * (1 - gone) + 3 * Mth.sin(a * 1.9F + i)).move(0, 0, -1.15);
                Iwakumi.of("hen_" + (1 + i % 3)).draw(d, skin, 0, false);
            }
        }

        /** 根からこぼれる土の滝 */
        private void streams(FxDraw d, float a, Vec3 o) {
            for (int i = 0; i < 9; i++) {
                float in = CoreCurve.smooth((a - 10 - 5 * hash(i)) / 6), out = CoreCurve.smooth((a - (OVER - 8) - 10 * hash(i * 3)) / 12);
                if (in <= 0 || out >= 1) continue;
                float th = (i + 0.7F * hash(i * 7)) / 9F * Mth.TWO_PI, r = (4.5F + 4.0F * hash(i * 11)) * S, w = (0.45F + 0.75F * hash(i * 13)) * S * in;
                Vec3 top = o.add(Mth.sin(th) * r, (-1.6F - 2.2F * (1 - r / (8.5F * S))) * S, Mth.cos(th) * r);
                double g = road.height(top.x, top.z);
                float len = (float) Math.min(top.y - g + 0.3, 17 * S * in);
                if (len < 0.6F) continue;
                // 動いている間は、滝が後ろへたなびく
                Vec3 lag = way.where(a - 9).subtract(o);
                for (int k = 0; k < 2; k++) {
                    float ww = w * (k == 0 ? 1 : 2.3F), tw = th + k * 1.1F;
                    d.at(top).cloth((k == 0 ? stream : streamSoft).erode(0.05F + 0.95F * out), 3, 8, (u, v, q) -> {
                        float x = (u - 0.5F) * 2 * ww * (0.55F + 0.9F * v), s = 0.25F * Mth.sin(v * 5 + a * 0.2F + th * 3) * v;
                        q.set((float) (Mth.cos(tw) * x + s + lag.x * v * v * 0.55), -len * v, (float) (-Mth.sin(tw) * x + s + lag.z * v * v * 0.55));
                        q.heat = 0.74F - 0.24F * Math.abs(u - 0.5F) * 2 + 0.12F * v;
                        q.erode = 0.7F * CoreCurve.smooth((v - 0.55F) / 0.45F);
                    });
                }
            }
        }

        /** 山の腰に巻く靄の帯。山が落ちると、置いて行かれて千切れる */
        private void mist(FxDraw d, float a) {
            float in = CoreCurve.smooth((a - 16) / 16), gone = CoreCurve.smooth((a - DROP - 1) / 8);
            if (in <= 0 || gone >= 1) return;
            float[] hs = {1.8F, 6.6F, 12.2F}, rs = {11.0F, 8.8F, 5.8F}, ws = {1.5F, 1.35F, 1.0F};
            for (int b = 0; b < 3; b++) {
                Vec3 p = way.where(Math.min(a, DROP) - 2.5 - b);
                float z = b * 2.1F + 0.4F, r = rs[b] * S, hh = ws[b] * S, turn = a * (0.012F - 0.004F * b) * (b == 1 ? -1 : 1);
                d.at(p.add(0, hs[b] * S, 0)).cloth(moya.erode(0.16F + 0.84F * Math.max(1 - in, gone)), 40, 4, (u, v, q) -> {
                    float th = u * Mth.TWO_PI + turn, lobe = 0.55F + 0.45F * Mth.sin(th * 3 + z) + 0.22F * Mth.sin(th * 7 - z * 2);
                    float k = Math.max(0.12F, lobe), out = r * (1 + 0.10F * Mth.sin(th * 2 + z)) + 0.8F * S * Mth.sin(v * Mth.PI);
                    q.set(Mth.sin(th) * out, (v - 0.4F) * 2 * hh * k + 0.5F * S * Mth.sin(th * 2 + z), Mth.cos(th) * out);
                    q.heat = 0.52F + 0.42F * v;
                    q.erode = 0.85F * CoreCurve.smooth((0.42F - lobe) / 0.5F);
                });
            }
        }

        /** 落ちる間の、筆の走ったような縦の風 */
        private void falling(FxDraw d, float a, Vec3 o) {
            float k = CoreCurve.clamp((a - DROP) / 5);
            for (int i = 0; i < 14; i++) {
                float th = (i + 0.8F * hash(i * 7)) / 14 * Mth.TWO_PI, r = (9.4F + 1.6F * hash(i * 3)) * S, len = (7 + 9 * hash(i * 5)) * S * k, w = (0.10F + 0.26F * hash(i * 11)) * S;
                Vec3 p = o.add(Mth.sin(th) * r, (1 + 4 * hash(i * 13)) * S, Mth.cos(th) * r);
                d.at(p).cloth(streak, 1, 5, (u, v, q) -> {
                    float x = (u - 0.5F) * 2 * w * (1 - 0.7F * v);
                    q.set(Mth.cos(th) * x, len * v, -Mth.sin(th) * x);
                    q.erode = 0.15F + 0.8F * v * v;
                });
            }
        }

        /** 押し寄せる土の波。前へ巻き込む丸い舌がいくつも連なる */
        private void surge(FxDraw d, float i) {
            float r = reach(Math.max(0, i)), gone = CoreCurve.smooth((i - 20) / 24), up = CoreCurve.out((i + 2) / 8);
            for (int layer = 0; layer < 2; layer++) {
                float z = layer * 2.3F, back = layer * 2.8F * S, tall = 4.4F - 1.2F * layer;
                d.at(at).cloth(front.erode(0.03F + 0.97F * gone), 44, 7, (u, v, q) -> {
                    float w = u * 2 - 1, lobe = 0.62F + 0.28F * Mth.sin(u * 23 + z) + 0.18F * Mth.sin(u * 41 - z * 3 + i * 0.08F), end = CoreCurve.smooth((1 - Math.abs(w)) / 0.22F);
                    Vec3 o = heading(w);
                    float hh = tall * S * lobe * up * end * (1 - 0.45F * gone), roll = v * 2.7F;
                    // 断面: 後ろの裾から立ち上がり、前へ巻いて落ちる
                    float out = r * (0.86F + 0.18F * lobe) - back + (Mth.sin(roll - 1.1F) * 1.15F + 0.5F) * hh * 0.62F, y = hh * (Mth.sin(Math.min(roll, 2.7F)) * 0.92F);
                    double px = at.x + o.x * out, pz = at.z + o.z * out;
                    q.set((float) (o.x * out), (float) (near.height(px, pz) - at.y) + y - 0.15F, (float) (o.z * out));
                    q.heat = 0.42F + 0.50F * Mth.sin(Math.min(roll, 2.2F)) * (0.75F + 0.3F * lobe);
                    q.erode = 0.5F * (1 - end) + 0.35F * CoreCurve.smooth((v - 0.7F) / 0.3F);
                });
            }
        }

        /** 低く外へ割れて倒れる土の冠 */
        private void crown(Vec3 g, float r, float h, int life, FxRamp ramp) {
            FxStyle s = FxStyle.tile("smoke", "noise").uvA(9, 1).scrollA(0.002F, 0.03F).uvB(6, 1.4F).scrollB(-0.003F, 0.05F).warp(0.4F).calm(0.6F).ramp(ramp).matte().edge(0.05F, 0).edgeSoft(0.24F).soft(0.8F);
            float z = c.rand(0, 6);
            int n = 7 + c.random.nextInt(4);
            c.draw(life, (d, t, a) -> {
                float k = CoreCurve.out(a / (life * 0.42F));
                d.at(g).cloth(s.erode(0.04F + 0.96F * CoreCurve.smooth((t - 0.22F) / 0.78F)), 56, 6, (u, v, o) -> {
                    float th = u * Mth.TWO_PI, lobe = 0.60F + 0.36F * Mth.sin(th * n + z) + 0.20F * Mth.sin(th * (n * 2 + 1) - z * 2), y = h * lobe * k * (v - 0.55F * v * v * (0.7F + 1.3F * t));
                    float out = r * (0.86F + 0.24F * CoreCurve.out(t)) + h * (0.25F + 0.95F * lobe) * v * k * (0.7F + 0.8F * t);
                    o.set(Mth.sin(th) * out, y - 0.1F, Mth.cos(th) * out);
                    o.heat = 0.50F + 0.40F * v * (0.6F + 0.5F * lobe);
                    o.erode = 0.6F * CoreCurve.smooth((v - 0.45F) / 0.55F);
                });
            });
        }
    }
}
