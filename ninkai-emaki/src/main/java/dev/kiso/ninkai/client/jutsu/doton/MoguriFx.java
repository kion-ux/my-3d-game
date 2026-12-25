package dev.kiso.ninkai.client.jutsu.doton;

import dev.kiso.ninkai.client.fx.Curve;
import dev.kiso.ninkai.client.fx.FxAnchor;
import dev.kiso.ninkai.client.fx.FxContext;
import dev.kiso.ninkai.client.fx.FxDebris;
import dev.kiso.ninkai.client.fx.FxDraw;
import dev.kiso.ninkai.client.fx.FxGround;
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
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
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
 * 本人の目: 頭ごと土に潜り、坑道の壁と垂れた根が後ろへ流れる。薄い土の天井ごしに空と敵の足の裏が透け、足音の波紋が居場所を教える。
 */
final class MoguriFx {
    private static final Vec3 UP = new Vec3(0, 1, 0);
    /** 地中に居る者（体を描かない） */
    private static final Set<Integer> BURIED = new HashSet<>();
    /** mogura の部品のうち爪（白い石で塗る） */
    private static final int CLAWS = 0b1111100;

    /** 裏から見た天井の土 */
    private static final FxRamp ROOF = FxRamp.stops(0F, 0x120A05, 0.3F, 0x2E1C10, 0.55F, 0x523720, 0.78F, 0x7C5A36, 1F, 0xA68654),
        SHAFT = FxRamp.stops(0F, 0x3A2A14, 0.5F, 0xC9A468, 1F, 0xFFF0C8), SENSE = FxRamp.stops(0F, 0x5A2C08, 0.4F, 0xC47820, 0.75F, 0xFFC860, 1F, 0xFFF4D0);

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
    static FxStyle turf(FxContext c, Vec3 at) {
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
        /** 土の天井。穴から空が透ける */
        private final FxStyle roof = FxStyle.tile("noise", "crack").uvA(4, 4).uvB(7, 7).ramp(ROOF).calm(0.35F).matte().edgeSoft(0.05F).glow(0).bloom(0).lit(1).soft(0),
            veil = FxStyle.tile("smoke", "noise").uvA(5, 1).uvB(3, 1).ramp(ROOF).calm(0.45F).matte().glow(0).bloom(0).lit(1).soft(0), shaft = FxStyle.glow().ramp(SHAFT).glow(0.55F).bloom(0.2F).soft(0),
            wave = FxStyle.ring(0.86F, 0.10F).ramp(SENSE).glow(0.55F).bloom(0.5F).soft(0);
        private final List<Entity> feet = new ArrayList<>();
        /** 坑道を進んだ道のり */
        private float gone, goneO;
        private Vec3 last, dir = new Vec3(0, 0, 1), dirO = dir;
        private FxStyle soil, grass, nail = claw(e.position()), dim, pebble = RockMesh.skin(Blocks.ANDESITE.defaultBlockState(), e.position()).tint(0x94836C), root = RockMesh.skin(Blocks.STRIPPED_OAK_WOOD.defaultBlockState(), e.position()).tint(0xE8D2A8);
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
            speed = (float) Mth.lerp(0.4, speed, Math.min(1, who.position().subtract(who.xOld, who.yOld, who.zOld).horizontalDistance()));
            goneO = gone;
            gone += speed;
            dirO = dir;
            if (soil == null || age % 5 == 0) {
                soil = RockMesh.skin(RockMesh.soil(c, at.add(0, 0.2, 0)), at);
                grass = turf(c, at.add(0, 0.2, 0));
                dim = RockMesh.skin(RockMesh.soil(c, at.add(0, 0.2, 0)), at).tint(0xA08C78);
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
                Vec3 side = new Vec3(dir.z, 0, -dir.x).scale(age / 5 % 2 == 0 ? 0.75 : -0.75), nose = at.add(dir.scale(0.8)).add(side);
                if (fp) {
                    Vec3 eye = at.add(0, MoguriRide.EYE, 0), dig = eye.add(dir.scale(1.5)).add(side.scale(0.9)).add(0, -0.35, 0);
                    c.emit("rock_pebble").ramp(dust).matte().at(dig).sphere(0.18F).dir(dir.scale(-0.8).add(0, 0.8, 0).add(side.scale(0.4)), 30).speed(0.07F, 0.18F).gravity(0.03F).life(9, 16).size(0.018F, 0.05F).playSpeed().randomStart().burst(4);
                    // 天井からこぼれる土
                    if (age % 2 == 0) c.emit("rock_pebble").ramp(dust).matte().at(eye.add(dir.scale(1.6)).add(0, 0.62, 0)).ring(0.9F, 0.7F).speed(0, 0.02F).gravity(0.03F).life(8, 14).size(0.015F, 0.04F).playSpeed().randomStart().burst(2);
                } else {
                    c.emit("rock_pebble").ramp(dust).matte().at(nose.add(0, 0.15, 0)).sphere(0.2F).dir(dir.scale(-0.7).add(0, 1, 0).add(side.scale(0.5)), 28).speed(0.14F, 0.34F).gravity(0.045F).bounce(0.3F).life(14, 26).size(0.03F, 0.085F).playSpeed().randomStart().burst(3);
                    if (age % 2 == 0) c.emit("smoke_billow").ramp(dust).matte().soft(0.5F).at(at.add(dir.scale(-0.3)).add(side).add(0, 0.2, 0)).sphere(0.25F).dir(dir.scale(-1).add(0, 0.6, 0), 40).speed(0.04F, 0.12F).drag(0.86F).life(12, 22).size(0.22F, 0.55F).sizeCurve(Curve.of(0, 0.45F, 0.4F, 1, 1, 1.25F)).erode(Curve.of(0, 0, 0.4F, 0.15F, 1, 1)).rotation(-50, 50).burst(1);
                    if (age % 5 == 0) c.debris(nose.add(0, 0.2, 0), dir.scale(-0.4).add(0, 1, 0), 0.5F, 0.26F, 2, 0.13F);
                }
            }
            if (fp) {
                if (age % 3 == 0) {
                    feet.clear();
                    feet.addAll(c.level.getEntities(who, who.getBoundingBox().inflate(16, 5, 16), t -> t instanceof LivingEntity && t.isAlive() && t.onGround() && !t.isInvisible()));
                    if (feet.size() > 8) feet.subList(8, feet.size()).clear();
                }
                FxScreen.vignette(0x140A04, 0.62F, 3, 8);
                if (age % 5 == 0) FxScreen.shake(0.05F + 0.08F * speed, 5);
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
            if (!(fp && under)) for (Ridge r : path) {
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
                burrow(d, at, f, a, partial);
                Vec3 eye = at.add(0, MoguriRide.EYE - 0.72, 0);
                paw(d, eye, f, beat, 1, 0.62F, 0.62F, 1.05F, 0.10F);
                paw(d, eye, f, beat + 0.5F, -1, 0.62F, 0.62F, 1.05F, 0.10F);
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

        /** 土の中の目: 坑道の壁・崩れる切羽・透ける天井・垂れる根・光の筋・足音の波紋 */
        private void burrow(FxDraw d, Vec3 at, Vec3 f, float a, float partial) {
            float run = Mth.lerp(partial, goneO, gone), open = CoreCurve.out((since + partial) / 6F), yaw = (float) Math.toDegrees(Math.atan2(f.x, f.z));
            Vec3 eye = at.add(0, MoguriRide.EYE, 0), sky = at.add(0, 1.2, 0), under = eye;
            // 壁。進んだ分だけ後ろへ流れる
            int first = Mth.floor(run);
            for (int i = 0; i <= 3; i++) {
                int s = first + i;
                float z = s - run - 0.1F, h = RockMesh.hash(e.seed() + s * 31);
                d.at(under.add(f.scale(z)).add(0, -0.05 * i, 0)).litFrom(sky).rotY(yaw).rotZ(8 * (h - 0.5F)).scale(1 + 0.10F * h, 1.0F + 0.2F * (1 - open), 1);
                RockMesh m = RockMesh.of("ana_" + (1 + Math.floorMod(s * 7 + e.seed(), 3)));
                m.draw(d, dim, 0);
                if (i > 0) m.draw(d, pebble, 1);
            }
            // 掘り崩す切羽
            float jolt = 0.05F * Mth.sin(a * 0.7F) * Math.min(1, speed * 3);
            d.at(under.add(f.scale(2.55 + jolt)).add(0, -0.12 + 0.03 * Mth.sin(a * 1.4F) * speed, 0)).litFrom(sky).rotY(yaw).scale(1.05F, 1, 1);
            RockMesh.of("kiriha").draw(d, dim, pebble, 0b10);
            // 掘る先にほのかな灯り。地脈の黄土の光が、爪の先の土くれを下から照らす
            float beat = 0.85F + 0.15F * Mth.sin(a * 0.35F);
            Vec3 vein = under.add(f.scale(1.75)).add(0, -0.30, 0);
            d.light(vein, 4.2F, 0xE8A850, 1.5F * open * beat);
            d.light(under.add(f.scale(0.4)).add(0, 0.2, 0), 2.6F, 0xD8B080, 0.6F * open);
            // 天井。格子を世界に留めるので、模様は進むほど後ろへ流れる
            double gx = Math.floor(eye.x / 4) * 4, gz = Math.floor(eye.z / 4) * 4;
            float top = (float) at.y - 0.06F;
            Vec3 o = new Vec3(gx, top, gz);
            d.at(o).litFrom(sky).cloth(roof.erode(0.08F), 24, 24, (u, v, n) -> {
                float x = -8 + 20 * u, z = -8 + 20 * v, dx = (float) (gx + x - eye.x), dz = (float) (gz + z - eye.z), far = Mth.sqrt(dx * dx + dz * dz);
                double lump = Mth.sin((float) (gx + x) * 2.3F) * Mth.cos((float) (gz + z) * 1.9F);
                n.set(x, (float) (0.05 * lump), z);
                n.heat = 0.56F + 0.18F * (float) lump + 0.03F * far;
                n.alpha = 0.97F * (1 - CoreCurve.smooth((far - 4) / 3.5F));
                n.erode = 0.30F + 0.34F * CoreCurve.smooth(far / 6F);
            });
            // 目の前の土ぼこりの幕。正面ほど薄い
            float turn = (float) Math.toRadians(yaw);
            d.at(eye).litFrom(sky).lathe(veil, 40, 4, (u, v, n) -> {
                float an = Mth.wrapDegrees((u * Mth.TWO_PI - turn) * Mth.RAD_TO_DEG), side = Math.min(1, Math.abs(an) / 95F);
                n.set(2.9F, -0.5F + 1.9F * v, 0.08F + 0.55F * side * side, 0.50F);
                n.erode = 0.20F + 0.45F * v * (1 - side);
                n.du = -run * 0.10F * (an > 0 ? 1 : -1) * side;
            });
            // 根と光の筋。1マスごとに決まった場所
            int cx = Mth.floor(eye.x), cz = Mth.floor(eye.z);
            for (int i = -5; i <= 5; i++) for (int j = -5; j <= 5; j++) {
                float h = RockMesh.hash((cx + i) * 73 + (cz + j) * 179), h2 = RockMesh.hash((cx + i) * 131 + (cz + j) * 57);
                double x = cx + i + h2, z = cz + j + h, dx = x - eye.x, dz = z - eye.z, far = Math.sqrt(dx * dx + dz * dz), ahead = dx * f.x + dz * f.z;
                if (far > 5.5 || ahead < -1 || far < 0.5) continue;
                if (h < 0.34F) {
                    d.at(x, top + 0.04, z).litFrom(sky).rotY(h2 * 360).rotX(-(8 + 22 * speed) * lean(h2)).scale(0.8F + 0.7F * h2, 0.55F + 0.55F * h2, 0.8F + 0.7F * h2);
                    RockMesh.of("ne_" + (h2 < 0.5F ? 1 : 2)).draw(d, root, dim, 0b10);
                } else if (h > 0.90F) d.beam(shaft.alpha((float) (0.30 * (1 - far / 5.5)) * open), new Vec3(x + 0.10, top + 0.1, z), new Vec3(x - 0.5, top - 1.5, z - 0.3), 0.16F + 0.14F * h2);
            }
            // 足音: 踏む者の足の裏から、天井の土を黄土の波紋が走る
            for (Entity t : feet) {
                if (!t.isAlive()) continue;
                Vec3 p = t.getPosition(partial);
                for (int k = 0; k < 2; k++) {
                    float w = Mth.frac(a / 22F + t.getId() * 0.37F + k * 0.5F), r = 0.35F + 1.5F * CoreCurve.out(w);
                    d.at(p.x, p.y - 0.03, p.z).floor(wave.heat(1.1F - 0.5F * w).erode(CoreCurve.smooth((w - 0.35F) / 0.65F)).alpha(0.85F), r, r);
                }
            }
        }

        private static float lean(float h) {
            return 0.6F + 0.4F * h;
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
            float high = 3.7F * up, size = 1.95F;
            float gone = age - hold;
            if (gone < 0) d.at(c.pos.add(jolt, -0.6, 0)).litFrom(light).crag(rock, 1.02F, high + 0.5F, 7, 0.1F, -0.1F, seed);
            else if (gone < 9) d.at(c.pos.add(0, -0.6 - 0.40 * gone * gone * 0.1, 0)).litFrom(light).crag(rock, 1.02F, (high + 0.5F) * (1 - CoreCurve.in(gone / 9F)), 7, 0.1F, -0.1F, seed);
            // 手首から先: 爪を上へ、掌を前へ。昇りながら半回転ひねる
            d.at(c.pos.add(jolt, high - 0.35, 0)).face(f).litFrom(light).rotY(150 * (1 - CoreCurve.out(age / 4.5F))).rotX(-82).scale(size);
            if (gone < 0) paw.draw(d, soil, nail, CLAWS);
            else paw.shatter(d, soil, nail, CLAWS, gone, fall, new Vec3(0, 0, 0.03), 0.10F, new Vec3(0, -Mth.cos(82 * Mth.DEG_TO_RAD), -Mth.sin(82 * Mth.DEG_TO_RAD)), seed);
        });
        // 一緒に噴き上がる土の柱。太さも高さも不揃いに、順に突き出ては沈む
        c.draw(34, (d, t, age) -> {
            for (int i = 0; i < 9; i++) {
                float h = RockMesh.hash(seed + i * 41), h2 = RockMesh.hash(seed + i * 67 + 9), a = age - 0.6F - 1.8F * h, tall = (1.1F + 1.9F * h2) * (i % 3 == 0 ? 1.3F : 1), up = a <= 0 ? 0 : CoreCurve.back(a / 3.2F) * (1 - CoreCurve.in((a - 9 - 5 * h) / 11F));
                if (up < 0.03F) continue;
                float an = (i * 40 + 22 * h) * Mth.DEG_TO_RAD, q = 1.35F + 0.75F * h2;
                double x = c.pos.x + Mth.sin(an) * q, z = c.pos.z + Mth.cos(an) * q;
                d.at(x, g.height(x, z) - 0.4, z).litFrom(new Vec3(x, c.pos.y + 1.6, z)).crag(i % 3 == 1 ? rock : soil, 0.26F + 0.22F * h, (tall + 0.4F) * up, 6, Mth.sin(an) * 0.35F, Mth.cos(an) * 0.35F, seed + i);
            }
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
