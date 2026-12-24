package dev.kiso.ninkai.client.jutsu.doton;

import dev.kiso.ninkai.client.fx.Curve;
import dev.kiso.ninkai.client.fx.FxAnchor;
import dev.kiso.ninkai.client.fx.FxContext;
import dev.kiso.ninkai.client.fx.FxDebris;
import dev.kiso.ninkai.client.fx.FxDraw;
import dev.kiso.ninkai.client.fx.FxGround;
import dev.kiso.ninkai.client.fx.FxPose;
import dev.kiso.ninkai.client.fx.FxRamp;
import dev.kiso.ninkai.client.fx.FxRegistry;
import dev.kiso.ninkai.client.fx.FxScreen;
import dev.kiso.ninkai.client.fx.FxStyle;
import dev.kiso.ninkai.client.jutsu.BodyFx;
import dev.kiso.ninkai.client.jutsu.CoreCurve;
import dev.kiso.ninkai.client.model.BoneSources;
import dev.kiso.ninkai.client.sound.LoopSound;
import dev.kiso.ninkai.combat.Targets;
import dev.kiso.ninkai.combat.entity.JutsuZone;
import dev.kiso.ninkai.jutsu.pack.doton.Moguri;
import java.util.ArrayDeque;
import java.util.HashSet;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.RenderLivingEvent;
import net.neoforged.neoforge.common.NeoForge;
import org.joml.Matrix4f;

/**
 * 土遁・土竜潜りの見た目。
 * 題: 土竜。土を固めた大きな掻き爪と、草を割って盛り上がる土竜の道。
 * 流れ: 両手に土の爪が固まり、頭から飛び込む(0〜7) → 土が花のように開いて閉じる → 盛り土の頭の両脇で爪が交互に土を掻き、後ろに芝の割れた畝が伸びる(〜80) → 地面が割れ、岩の柱に乗った土竜の手が天を突き(2)、術者がその上を昇る → 手は爪から砕け落ちる。
 * 見せ場: うねる畝の先で爪が土を掻き上げる1枚と、大きな土竜の手が昇り拳を押し上げる1枚。
 */
final class MoguriFx {
    private static final Vec3 UP = new Vec3(0, 1, 0);
    /** 地中に居る者（体を描かない） */
    private static final Set<Integer> BURIED = new HashSet<>();
    /** mogura の部品のうち爪（白い石で塗る） */
    private static final int CLAWS = 0b1111100;

    private MoguriFx() {}

    static void register() {
        FxRegistry.registerEntity("doton/moguri/tunnel", (JutsuZone e) -> new Tunnel(e));
        FxRegistry.register("doton/moguri/dive", MoguriFx::dive);
        FxRegistry.register("doton/moguri/burst", MoguriFx::burst);
        FxRegistry.register("doton/moguri/pass", MoguriFx::pass);
        NeoForge.EVENT_BUS.addListener(RenderLivingEvent.Pre.class, e -> {
            if (!BURIED.isEmpty() && BURIED.contains(e.getEntity().getId())) e.setCanceled(true);
        });
        MoguriRide.init();
    }

    static boolean buried(Entity e) {
        return BURIED.contains(e.getId());
    }

    /** 地表の肌。草地は芝、ほかはその場のブロック */
    private static FxStyle turf(FxContext c, Vec3 at) {
        BlockState s = FxDebris.below(c.level, at);
        return s == null || s.is(Blocks.GRASS_BLOCK) ? RockMesh.skin(Blocks.MOSS_BLOCK.defaultBlockState(), at).tint(0xF4FFC8) : RockMesh.skin(s, at);
    }

    private static FxStyle claw(Vec3 at) {
        return RockMesh.skin(Blocks.CALCITE.defaultBlockState(), at).tint(0xE9D6B0);
    }

    // ------------------------------------------------------------ 飛び込む

    private static void dive(FxContext c) {
        Entity who = c.entity();
        if (who == null) return;
        Vec3 f = new Vec3(c.dir.x, 0, c.dir.z).normalize(), hole = c.pos.add(f.scale(0.75));
        FxGround g = c.with(hole, UP, 1).ground(4);
        FxRamp dust = RockMesh.dust(c, c.pos);
        FxStyle soil = RockMesh.skin(RockMesh.soil(c, c.pos.add(0, 0.2, 0)), c.pos), nail = claw(c.pos), grass = turf(c, c.pos.add(0, 0.2, 0));
        boolean fp = FxAnchor.firstPerson(who);
        int seed = c.raw.seed();
        RockMesh paw = RockMesh.of("mogura");
        // 両手に固まる土の爪
        if (!fp) c.draw(Moguri.DIVE + 1, (d, t, age) -> {
            float k = CoreCurve.back((age + 0.6F) / 2.6F);
            Matrix4f m = new Matrix4f();
            Vec3 feet = who.getPosition(d.partial());
            for (int h = 0; h < 2; h++) {
                if (!BoneSources.matrix(who, h == 0 ? "hand_r" : "hand_l", d.partial(), m)) continue;
                d.at(feet).litFrom(feet.add(0, 1.4, 0));
                d.matrix().mul(m).translate(0, 1, 0).rotateX(Mth.HALF_PI).rotateZ(h == 0 ? Mth.HALF_PI : -Mth.HALF_PI).scale(16 * 0.50F * k);
                paw.draw(d, soil, nail, CLAWS);
            }
        });
        c.emit("rock_pebble").ramp(dust).matte().at(c.pos.add(0, 0.1, 0)).ring(0.9F, 0.5F).upward(20).speed(0.18F, 0.36F).gravity(0.045F).life(12, 22).size(0.03F, 0.08F).playSpeed().randomStart().burst(12);
        // 頭が土に入る瞬間
        c.after(Moguri.DIVE - 1, () -> {
            splash(c, hole, g, dust, soil, grass, seed, fp);
            FxScreen.shake(0.32F, 7, hole, 10);
            if (fp) FxScreen.vignette(0x1A0E06, 0.85F, 3, 14);
        });
    }

    /** 土が花のように開いて、吸い込まれるように閉じる */
    private static void splash(FxContext c, Vec3 hole, FxGround g, FxRamp dust, FxStyle soil, FxStyle grass, int seed, boolean fp) {
        c.draw(26, (d, t, age) -> {
            float lift = CoreCurve.back((age + 0.5F) / 3F) * (1 - CoreCurve.in((age - (fp ? 2 : 8)) / (fp ? 4F : 14F)));
            if (lift > 0.02F) for (int i = 0; i < 12; i++) {
                float h = RockMesh.hash(seed + i * 3), a = i * 30 + 16 * h, ring = 0.75F + 0.35F * h + 0.25F * lift;
                Vec3 p = hole.add(Mth.sin(a * Mth.DEG_TO_RAD) * ring, 0, Mth.cos(a * Mth.DEG_TO_RAD) * ring);
                d.at(p.x, g.height(p.x, p.z) - 0.12, p.z).litFrom(p.add(0, 1, 0)).rotY(a).rotX(62 - 40 * lift + 10 * h).scale(0.55F + 0.2F * h, (0.45F + 0.40F * h) * lift, 0.8F);
                RockMesh.of("ita_" + (1 + i % 3)).draw(d, i % 3 == 0 ? grass : soil);
            }
        });
        FxStyle dark = FxStyle.sprite("shadow_pool").ramp(FxRamp.stops(0F, 0x1E120A, 0.5F, 0x3C281A, 1F, 0x5E4228)).glow(0).bloom(0).lit(1);
        c.draw(70, (d, t, age) -> d.decal(dark.frameAt(0.5F).erode(CoreCurve.smooth((t - 0.35F) / 0.65F)), hole, 1.5F * CoreCurve.out(age / 3F), 40, 1.2F));
        FxStyle wave = FxStyle.tile("smoke", "noise").uvA(8, 1).uvB(5, 1).scrollA(0, -0.02F).ramp(dust).matte().edge(0, 0.48F).edgeSoft(0.2F).soft(0.4F);
        c.draw(13, (d, t, age) -> {
            float k = 0.5F + 2.2F * CoreCurve.out(t);
            d.groundRing(wave.erode(0.1F + 0.9F * t).alpha(0.9F), hole, k * 0.62F, k, 0.5F * (1 - t) + 0.05F, g);
        });
        c.emit("smoke_billow").ramp(dust).matte().soft(0.6F).at(hole.add(0, 0.2, 0)).ring(0.9F, 0.3F).outward().speed(0.06F, 0.16F).lift(0.04F).drag(0.85F).life(14, 26).size(0.3F, 0.75F).sizeCurve(Curve.of(0, 0.45F, 0.4F, 1, 1, 1.25F)).erode(Curve.of(0, 0, 0.4F, 0.15F, 1, 1)).rotation(-50, 50).burst(fp ? 3 : 6);
        c.emit("rock_pebble").ramp(dust).matte().at(hole.add(0, 0.2, 0)).ring(0.5F, 0.3F).upward(26).speed(0.25F, 0.55F).gravity(0.045F).bounce(0.35F).life(18, 34).size(0.04F, 0.10F).playSpeed().randomStart().burst(20);
        c.debris(hole.add(0, 0.2, 0), UP, 0.7F, 0.42F, 10, 0.17F);
    }

    // ------------------------------------------------------------ 地中を走る

    /** 畝の一節 */
    private record Ridge(Vec3 at, float yaw, float pitch, int born, int kind, FxStyle soil, FxStyle turf) {}

    private static final class Tunnel extends BodyFx<JutsuZone> {
        private static final float STEP = 0.80F;
        /** 畝が沈み始めるまで */
        private static final int STAY = 30, SINK = 16;
        private final ArrayDeque<Ridge> path = new ArrayDeque<>();
        private final FxRamp dust = RockMesh.dust(c, e.position());
        private final FxPose view = new FxPose();
        private Vec3 last, dir = new Vec3(0, 0, 1), dirO = dir;
        private FxStyle soil, grass, nail = claw(e.position());
        private boolean under;
        private float speed;
        private int since = -1, hid = -1;

        Tunnel(JutsuZone e) {
            super(e);
        }

        private Entity who() {
            return e.host() != null ? e.host() : e.owner();
        }

        @Override
        protected void update() {
            Entity who = who();
            under = e.fxParam() > 0 && !e.ending();
            while (!path.isEmpty() && age - path.peekFirst().born > STAY + SINK) path.pollFirst();
            if (!under || who == null) {
                if (hid >= 0) BURIED.remove(hid);
                hid = -1;
                return;
            }
            if (since < 0) {
                LoopSound.follow(who, "doton.moguri.loop", 1.2F, () -> !e.isRemoved() && !e.ending()).fade(4, 6);
                dirO = dir = flat(who.getViewVector(1));
            }
            since++;
            hid = who.getId();
            BURIED.add(hid);
            Vec3 at = who.position();
            if (last == null) last = at;
            Vec3 mv = at.subtract(last);
            speed = (float) Mth.lerp(0.4, speed, Math.min(1, mv.horizontalDistance()));
            dirO = dir;
            if (soil == null || age % 5 == 0) {
                soil = RockMesh.skin(RockMesh.soil(c, at.add(0, 0.2, 0)), at);
                grass = turf(c, at.add(0, 0.2, 0));
            }
            boolean fp = FxAnchor.firstPerson(who);
            double far = mv.horizontalDistance();
            if (far > 0.02 && far < 3) dir = flat(dir.scale(0.5).add(mv.normalize().scale(0.5)));
            if (far >= 3) last = at; // 壁の下を抜けた
            else if (far >= STEP) {
                float yaw = (float) Math.toDegrees(Math.atan2(mv.x, mv.z)), pitch = (float) Math.toDegrees(-Math.atan2(mv.y, far));
                int n = (int) (far / STEP);
                for (int i = 1; i <= n; i++) {
                    Vec3 p = last.add(mv.scale(i * STEP / far));
                    double y = Targets.groundY(c.level, p.x, p.y + 0.3, p.z, 2, 3);
                    path.addLast(new Ridge(new Vec3(p.x, Double.isNaN(y) ? p.y : y, p.z), yaw + c.rand(-7, 7), Mth.clamp(pitch, -30, 30), age, 1 + c.random.nextInt(3), soil, grass));
                }
                last = last.add(mv.scale(n * STEP / far));
                while (path.size() > 24) path.pollFirst();
            }
            // 掻き上げる土
            if (speed > 0.08F || since < 6) {
                Vec3 side = new Vec3(dir.z, 0, -dir.x).scale(age / 5 % 2 == 0 ? 0.75 : -0.75), nose = at.add(dir.scale(fp ? 1.4 : 0.8)).add(side);
                c.emit("rock_pebble").ramp(dust).matte().at(nose.add(0, 0.15, 0)).sphere(0.2F).dir(dir.scale(-0.7).add(0, 1, 0).add(side.scale(0.5)), 28).speed(0.14F, 0.34F).gravity(0.045F).bounce(0.3F).life(14, 26).size(0.03F, 0.085F).playSpeed().randomStart().burst(3);
                if (age % 2 == 0) c.emit("smoke_billow").ramp(dust).matte().soft(0.5F).at(at.add(dir.scale(fp ? 1.2 : -0.3)).add(side.scale(fp ? 1.5 : 1.0)).add(0, 0.2, 0)).sphere(0.25F).dir(dir.scale(-1).add(0, 0.6, 0), 40).speed(0.04F, 0.12F).drag(0.86F).life(12, 22).size(0.22F, 0.55F).sizeCurve(Curve.of(0, 0.45F, 0.4F, 1, 1, 1.25F)).erode(Curve.of(0, 0, 0.4F, 0.15F, 1, 1)).rotation(-50, 50).burst(1);
                if (age % 5 == 0) c.debris(nose.add(0, 0.2, 0), dir.scale(-0.4).add(0, 1, 0), 0.5F, 0.26F, 2, 0.13F);
            }
            if (fp) {
                FxScreen.vignette(0x1C0F07, 0.55F, 3, 8);
                if (age % 5 == 0) FxScreen.shake(0.07F + 0.10F * speed, 5);
            } else if (age % 6 == 0) FxScreen.shake(0.12F, 7, at, 9);
        }

        private static Vec3 flat(Vec3 v) {
            return new Vec3(v.x, 0, v.z).normalize();
        }

        /** 掻く手の動き。0=前へ伸ばす 0.45=掻き終わり 1=土の中を戻る */
        private void paw(FxDraw d, Vec3 at, Vec3 f, float cycle, int side, float size, float wide, float ahead, float low) {
            float t = Mth.frac(cycle), out = t < 0.12F ? CoreCurve.out(t / 0.12F) : t < 0.55F ? 1 : 1 - CoreCurve.smooth((t - 0.55F) / 0.45F), pull = CoreCurve.smooth((t - 0.10F) / 0.45F);
            Vec3 right = new Vec3(-f.z, 0, f.x);
            Vec3 p = at.add(f.scale(ahead + 0.75 - 1.15 * pull)).add(right.scale(side * (wide + 0.35 * pull))).add(0, low + (0.42 + 0.22 * Mth.sin(pull * Mth.PI)) * out - 0.35, 0);
            d.at(p).litFrom(p.add(0, 1.2, 0)).face(f).rotY(side * (-18 - 46 * pull)).rotX(-34 + 62 * pull).rotZ(side * (18 + 22 * pull)).scale(size);
            RockMesh.of("mogura").draw(d, soil, nail, CLAWS);
        }

        @Override
        public void render(FxDraw d, float partial) {
            float a = age + partial;
            Entity who = who();
            boolean fp = who != null && FxAnchor.firstPerson(who);
            for (Ridge r : path) {
                float old = a - r.born, up = CoreCurve.back(old / 3.2F) * (1 - CoreCurve.in((old - STAY) / SINK));
                if (e.ending()) up *= 1 - CoreCurve.in((e.fade(partial) * 56 - 26) / 26F);
                if (up < 0.03F || fp && old < 2) continue;
                d.at(r.at.add(0, -0.42 + 0.40 * up, 0)).litFrom(r.at.add(0, 1.1, 0)).rotY(r.yaw).rotX(r.pitch).scale(1.0F, 1.15F * up, 1.02F);
                RockMesh.of("une_" + r.kind).draw(d, r.soil, r.turf, 0b01100);
            }
            if (!under || who == null || soil == null) return;
            Vec3 at = who.getPosition(partial), f = flat(dirO.lerp(dir, partial));
            float in = CoreCurve.back((since + partial) / 4F), beat = a / 9F;
            if (fp) {
                paw(d, at, f, beat, 1, 0.52F, 0.80F, 1.0F, -0.12F);
                paw(d, at, f, beat + 0.5F, -1, 0.52F, 0.80F, 1.0F, -0.12F);
                rim(d, a);
                return;
            }
            // 先頭の盛り土。息づくように脈打つ
            float heave = 1 + 0.10F * Mth.sin(a * 1.4F), yaw = (float) Math.toDegrees(Math.atan2(f.x, f.z));
            for (int i = 0; i < 2; i++) {
                d.at(at.add(f.scale(0.35 - 0.75 * i)).add(0, -0.30, 0)).litFrom(at.add(0, 1.3, 0)).rotY(yaw + (i == 0 ? 0 : 180)).rotX(i == 0 ? 16 : 6).scale(1.28F - 0.08F * i, (1.75F - 0.25F * i) * heave * in, 1.15F);
                RockMesh.of("une_" + (1 + i)).draw(d, soil, grass, 0b01100);
            }
            paw(d, at, f, beat, 1, 1.15F * in, 0.95F, 0.45F, 0.12F);
            paw(d, at, f, beat + 0.5F, -1, 1.15F * in, 0.95F, 0.45F, 0.12F);
        }

        /** 地面すれすれの目線: 画面の縁に土の割れ口が並び、走るほど震える */
        private void rim(FxDraw world, float a) {
            float in = CoreCurve.out((since + 1) / 5F), jolt = 0.012F + 0.02F * speed;
            for (int i = 0; i < 16; i++) {
                float h = RockMesh.hash(e.seed() + i * 13), h2 = RockMesh.hash(e.seed() + i * 29);
                // 下に厚く、上に薄い輪
                float an = i * 22.5F + 8 * h, s = Mth.sin(an * Mth.DEG_TO_RAD), k = Mth.cos(an * Mth.DEG_TO_RAD);
                float x = s * 1.42F, y = -k * 0.86F, push = (k > 0.3F ? 0.06F : k < -0.3F ? -0.10F : 0.0F) + 0.02F * Mth.sin(a * 1.1F + i * 2) * speed;
                view.set(true, x * (1 + 0.5F * (1 - in)), y * (1 + 0.6F * (1 - in)) + jolt * Mth.sin(a * 2.3F + i * 1.7F), -0.92);
                FxDraw d = world.anchor(view);
                // 板の根元(-Y)が画面の外、先が中央を向く
                d.rotZ(an + (h - 0.5F) * 26).rotX(-22 + 20 * h2).move(0, push - 0.30F, 0).scale(0.40F + 0.10F * h, 0.34F + 0.10F * h2, 0.34F);
                RockMesh.of("ita_" + (1 + i % 3)).draw(d, k < -0.55F ? grass : soil);
            }
        }

        @Override
        public void end() {
            if (hid >= 0) BURIED.remove(hid);
        }
    }

    /** 壁の下をくぐる */
    private static void pass(FxContext c) {
        FxRamp dust = RockMesh.dust(c, c.pos);
        for (Vec3 p : new Vec3[] {c.pos, c.target}) {
            c.emit("smoke_billow").ramp(dust).matte().soft(0.5F).at(p.add(0, 0.25, 0)).ring(0.6F, 0.4F).outward().speed(0.05F, 0.14F).drag(0.86F).life(12, 24).size(0.3F, 0.65F).erode(Curve.of(0, 0, 0.4F, 0.15F, 1, 1)).rotation(-50, 50).burst(5);
            c.debris(p.add(0, 0.2, 0), UP, 0.7F, 0.3F, 6, 0.15F);
        }
        FxStyle crack = FxStyle.sprite("rock_crack_1").ramp(FxRamp.INK).glow(0).bloom(0).lit(1).alpha(0.9F).frame(11.9F);
        c.decal(crack, c.pos.add(c.dir.scale(0.6)).add(0, 0.4, 0), c.dir.scale(-1), 1.1F, c.rand(0, 360), 60);
        FxScreen.shake(0.25F, 6, c.pos, 8);
    }

    // ------------------------------------------------------------ 飛び出す

    private static void burst(FxContext c) {
        Vec3 f = new Vec3(c.dir.x, 0, c.dir.z).normalize();
        FxGround g = c.ground(6);
        FxRamp dust = RockMesh.dust(c, c.pos);
        BlockState stone = IwayariFx.stone(c, c.pos.add(0, 0.2, 0));
        FxStyle soil = RockMesh.skin(RockMesh.soil(c, c.pos.add(0, 0.2, 0)), c.pos), rock = RockMesh.skin(stone, c.pos), nail = claw(c.pos), grass = turf(c, c.pos.add(0, 0.2, 0));
        boolean fp = c.entity() != null && FxAnchor.firstPerson(c.entity());
        int seed = c.raw.seed(), hold = 13, fall = 30;
        RockMesh paw = RockMesh.of("mogura");
        Vec3 light = c.pos.add(0, 1.6, 0);
        // 土竜の手が、岩の腕ごと天へ突き上がる
        c.draw(hold + fall, (d, t, age) -> {
            float up = age < 3 ? 1.12F * CoreCurve.out(age / 3F) : 1.12F - 0.12F * CoreCurve.smooth((age - 3) / 4F), jolt = age > hold - 4 && age < hold ? 0.03F * Mth.sin(age * 9) : 0;
            float high = 3.0F * up, size = 1.55F;
            float gone = age - hold;
            if (gone < 0) d.at(c.pos.add(jolt, -0.6, 0)).litFrom(light).crag(rock, 0.80F, high + 0.5F, 7, 0.1F, -0.1F, seed);
            else if (gone < 9) d.at(c.pos.add(0, -0.6 - 0.40 * gone * gone * 0.1, 0)).litFrom(light).crag(rock, 0.80F, (high + 0.5F) * (1 - CoreCurve.in(gone / 9F)), 7, 0.1F, -0.1F, seed);
            // 手首から先: 爪を上へ、掌を前へ。昇りながら半回転ひねる
            d.at(c.pos.add(jolt, high - 0.35, 0)).face(f).litFrom(light).rotY(150 * (1 - CoreCurve.out(age / 4.5F))).rotX(-82).scale(size);
            if (gone < 0) paw.draw(d, soil, nail, CLAWS);
            else paw.shatter(d, soil, gone, fall, new Vec3(0, 0, 0.03), 0.10F, new Vec3(0, -Mth.cos(82 * Mth.DEG_TO_RAD), -Mth.sin(82 * Mth.DEG_TO_RAD)), seed);
        });
        // めくれ上がる芝と土の大輪。二重
        c.draw(64, (d, t, age) -> {
            for (int row = 0; row < 2; row++) {
                float a = age - row * 0.8F, lift = CoreCurve.back((a + 0.3F) / 3.2F) * (1 - CoreCurve.in((a - 42 - row * 5) / 14F));
                if (lift < 0.02F) continue;
                int n = 10 + 4 * row;
                for (int i = 0; i < n; i++) {
                    float h = RockMesh.hash(seed + i * 3 + row * 57), an = (i + 0.5F * row) * 360F / n + 12 * h, ring = 1.35F + 0.85F * row + 0.25F * h;
                    Vec3 p = c.pos.add(Mth.sin(an * Mth.DEG_TO_RAD) * ring, 0, Mth.cos(an * Mth.DEG_TO_RAD) * ring);
                    d.at(p.x, Math.max(g.height(p.x, p.z), c.pos.y - 0.3) - 0.15, p.z).litFrom(p.add(0, 1.2, 0)).rotY(an).rotX(66 - 38 * lift + 12 * h + 10 * row).scale(0.80F + 0.3F * h, (0.95F - 0.30F * row + 0.40F * h) * lift, 1.0F);
                    RockMesh.of("ita_" + (1 + i % 3)).draw(d, (i + row) % 3 == 0 ? grass : i % 4 == 1 ? rock : soil);
                }
            }
        });
        FxStyle crack = FxStyle.sprite("rock_crack_2").ramp(FxRamp.INK).glow(0).bloom(0).lit(1).alpha(0.9F);
        float yaw = c.rand(0, 360);
        c.draw(150, (d, t, age) -> d.decal(crack.frameAt(Math.min(0.99F, age / 3F)).erode(CoreCurve.smooth((t - 0.7F) / 0.3F)), c.pos, 3.6F, yaw, 2.0F));
        // 吹き上がる土の柱: 千切れた幕が開いて落ちる
        FxStyle spray = FxStyle.tile("smoke", "noise").uvA(5, 1.1F).uvB(3, 0.8F).scrollA(0.01F, -0.05F).scrollB(0, -0.03F).ramp(dust).matte().calm(0.25F).edge(0, 0.40F).edgeSoft(0.16F).soft(0.5F);
        c.draw(17, (d, t, age) -> {
            float o = CoreCurve.out(age / 7F);
            for (int k = 0; k < 2; k++) {
                float r0 = 0.9F + 0.35F * k, tall = (3.6F - 1.3F * k) * o * (1 - 0.45F * t * t);
                int q = k;
                d.at(c.pos).lathe(spray.erode(0.22F + 0.10F * k + 0.70F * CoreCurve.smooth((t - 0.15F) / 0.85F)), 28, 7, (u, v, n) -> {
                    float rag = 1 + 0.22F * Mth.sin(u * Mth.TWO_PI * 5 + q * 2 + seed) + 0.12F * Mth.sin(u * Mth.TWO_PI * 11 + seed);
                    n.set(r0 + (1.1F + 0.9F * q) * o * v * v, tall * v * rag, 1, 0.42F + 0.45F * v);
                });
            }
        });
        FxStyle wave = FxStyle.tile("smoke", "noise").uvA(11, 1).uvB(7, 1).scrollA(0, -0.02F).ramp(dust).matte().edge(0, 0.48F).edgeSoft(0.2F).soft(0.5F);
        c.draw(16, (d, t, age) -> {
            float k = 0.8F + 4.6F * CoreCurve.out(t);
            d.groundRing(wave.erode(0.12F + 0.88F * t).alpha(0.9F), c.pos, k * 0.66F, k, 0.75F * (1 - t) + 0.07F, g);
            if (age < 8) d.warpRing(c.pos.add(0, 1.4, 0), 6, age / 8F, 0.2F, 1.2F * (1 - age / 8F));
        });
        c.emit("smoke_billow").ramp(dust).matte().soft(0.6F).at(c.pos.add(0, 0.3, 0)).ring(1.5F, 0.4F).outward().speed(0.10F, 0.28F).lift(0.04F).drag(0.85F).life(20, 38).size(0.45F, 1.15F).sizeCurve(Curve.of(0, 0.45F, 0.4F, 1, 1, 1.25F)).erode(Curve.of(0, 0, 0.45F, 0.15F, 1, 1)).rotation(-50, 50).burst(fp ? 5 : 9);
        c.emit("rock_pebble").ramp(dust).matte().at(c.pos.add(0, 0.3, 0)).ring(0.8F, 0.5F).upward(24).speed(0.35F, 0.85F).gravity(0.045F).bounce(0.4F).life(26, 46).size(0.045F, 0.13F).playSpeed().randomStart().burst(26);
        FxDebris.burst(c.level, stone, c.pos.add(0, 0.4, 0), UP, 0.6F, 0.65F, 8, 0.24F, c.random);
        c.debris(c.pos.add(0, 0.4, 0), UP, 0.7F, 0.6F, 14, 0.20F);
        // 手が砕け落ちる
        c.after(hold, () -> {
            for (int i = 0; i < 3; i++) c.emit("smoke_poof_b").ramp(dust).matte().soft(0.5F).at(c.pos.add(0, 0.9 + 1.1 * i, 0)).sphere(0.7F).speed(0.02F, 0.09F).drag(0.87F).gravity(0.004F).life(18, 34).size(0.45F, 0.95F).erode(Curve.of(0, 0, 0.45F, 0.15F, 1, 1)).rotation(-40, 40).burst(fp ? 1 : 2);
            FxDebris.burst(c.level, stone, c.pos.add(0, 1.6, 0), UP, 1.3F, 0.12F, 7, 0.26F, c.random);
        });
        FxScreen.shake(0.6F, 11, c.pos, 16);
        if (fp) FxScreen.speedLines(0.4F, 7, 0xE8D8B8);
    }
}
