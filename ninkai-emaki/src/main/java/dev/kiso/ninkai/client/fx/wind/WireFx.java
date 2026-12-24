package dev.kiso.ninkai.client.fx.wind;

import dev.kiso.ninkai.util.NkId;
import dev.kiso.ninkai.client.fx.Curve;
import dev.kiso.ninkai.client.fx.FxAnchor;
import dev.kiso.ninkai.client.fx.FxContext;
import dev.kiso.ninkai.client.fx.FxDebris;
import dev.kiso.ninkai.client.fx.FxDraw;
import dev.kiso.ninkai.client.fx.FxNode;
import dev.kiso.ninkai.client.fx.FxPath;
import dev.kiso.ninkai.client.fx.FxPose;
import dev.kiso.ninkai.client.fx.FxRamp;
import dev.kiso.ninkai.client.fx.FxStyle;
import dev.kiso.ninkai.client.model.NkClock;
import dev.kiso.ninkai.fx.FxPayload;
import dev.kiso.ninkai.mobility.wire.WireKind;
import dev.kiso.ninkai.mobility.wire.WireRules;
import dev.kiso.ninkai.sound.NkSounds;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

/**
 * 鋼の糸の絵と、放つ・刺さる・離す時の塵と音。糸は「墨の縁＋鋼の芯＋走る光」の三本重ねで、
 * 明るい空の前でも夜でも細いまま見える。
 */
public final class WireFx extends FxNode {
    private static final FxRamp STEEL = FxRamp.stops(0F, 0x4A4E57, 0.45F, 0xA9AFB8, 0.8F, 0xE9EDF0, 1F, 0xFFFFFF);
    private static final FxRamp CHAKRA = FxRamp.stops(0F, 0x26384A, 0.4F, 0x7F9FB0, 0.75F, 0xDCE9EA, 1F, 0xFFFFFF);
    private static final int POINTS = 30;

    private final FxStyle rim = FxStyle.strip().ramp(FxRamp.INK).glow(0F).bloom(0F).lit(0F).edgeSoft(0.35F);
    private final FxStyle core = FxStyle.strip().ramp(STEEL).glow(0.10F).bloom(0F).lit(0.35F).edgeSoft(0.4F).bias(0.01F);
    private final FxStyle glint = FxStyle.strip().ramp(FxRamp.WHITE).glow(0.75F).bloom(0.35F).edgeSoft(0.6F).bias(0.02F);
    private final FxStyle iron = FxStyle.disc().ramp(STEEL).matte().heat(0.35F);
    private final FxStyle stake = FxStyle.disc().ramp(CHAKRA).glow(0.25F).bloom(0.1F).lit(0.5F);
    private final FxPath path = new FxPath(), spark = new FxPath();
    private final FxPose pose = new FxPose();
    private final Vector3f v = new Vector3f();

    WireFx() {
        super(-1);
    }

    @Override
    protected void tick() {
        WindClient.beat();
    }

    // ------------------------------------------------------------ 毎フレーム

    @Override
    protected void render(FxDraw d, float age) {
        double now = NkClock.now();
        for (Wires w : Wires.all()) {
            for (Strand s : w.loose) one(d, w, s, now);
            for (Strand s : w.hand) if (s != null) one(d, w, s, now);
        }
        WindStreaks.render(d, now);
    }

    private void one(FxDraw d, Wires w, Strand s, double now) {
        float gone = s.gone(now), reach = s.reach(now), partial = d.partial();
        if (gone >= 1F) return;
        Vec3 at = s.at(partial);
        FxAnchor.bone(w.owner, s.hand == 0 ? "hand_r" : "hand_l").resolve(partial, pose);
        Vec3 from = pose.pos();
        FxDraw o = d;
        double nearScale = 1;
        if (pose.view) { // 自分の手は別の視野角で描かれている。糸の先を、手の層で同じ画面の点に来る座標へ直す
            o = d.anchor(pose);
            Camera cam = Minecraft.getInstance().gameRenderer.getMainCamera();
            Vec3 r = at.subtract(cam.getPosition());
            cam.rotation().transformInverse(v.set((float) r.x, (float) r.y, (float) r.z));
            double k = WindLines.handScale();
            if (v.z > -0.35F) { // 先が真横や後ろ: 画面の外へ抜ける線として見せる
                float push = -0.35F - v.z;
                v.z = -0.35F;
                v.y += push * 0.4F;
            }
            at = new Vec3(v.x * k, v.y * k, v.z);
            nearScale = 0.55;
        }
        Vec3 all = at.subtract(from);
        double full = all.length();
        if (full < 0.05) return;
        float ease = gone * gone * (3 - 2 * gone);
        double tip = reach * (1 - ease);
        Vec3 dir = all.scale(1 / full), side = dir.cross(Math.abs(dir.y) > 0.9 ? new Vec3(1, 0, 0) : new Vec3(0, 1, 0)).normalize(), lift = side.cross(dir).normalize();
        float taut = s.taut(partial) * (1 - gone);
        double extra = Math.max(0, s.span - full), slack = (1 - taut) * Math.min(full * 0.22, Math.sqrt(0.375 * full * (extra + 0.02 * full))) * reach * (s.bitten ? 1 : 0.18); // 飛んでいる間は鉤が糸を引くので、垂れない
        double wave = (reach < 1 ? 0.22 * (1 - reach) : 0) + gone * (1 - gone) * 1.5;
        double shake = s.shiver * (0.05 + full * 0.0022) + taut * 0.006;
        path.clear();
        for (int i = 0; i <= POINTS; i++) {
            double t = i / (double) POINTS, hump = 4 * t * (1 - t);
            double ph = t * 9 + s.seed - now * 1.7;
            double a = Math.sin(ph) * wave * hump + Math.sin(t * Math.PI * 3) * Math.sin(now * 5.1 + s.seed) * shake;
            double b = Math.cos(ph * 0.9) * wave * hump * 0.8 + Math.sin(t * Math.PI * 2) * Math.cos(now * 4.3) * shake * 0.7;
            Vec3 p = from.add(all.scale(t * tip)).add(side.scale(a)).add(lift.scale(b)).add(0, -slack * hump, 0);
            path.add(p.x, p.y, p.z, 0F, 1F);
        }
        float alpha = 1 - ease * 0.6F;
        width(o, path, 0.026 * nearScale, 0.0056, alpha * 0.85F);
        o.ribbon(rim, path);
        width(o, path, 0.016 * nearScale, 0.0036, alpha);
        o.ribbon(core, path);
        // 光が手元から先へ走る。張った瞬間は明るい一筋、その後はときおり
        double run = Double.isNaN(s.bite) || !s.bitten ? -1 : (now - s.bite) / 5.0;
        if (run > 1) run = ((now + s.seed) % 26) / 6.0;
        if (gone == 0 && run >= 0 && run <= 1) {
            spark.clear();
            for (int i = 0; i <= 10; i++) {
                double t = Mth.clamp(run * 1.25 - 0.25 + 0.25 * i / 10, 0, 1);
                Vec3 p = path.at((float) t);
                spark.add(p.x, p.y, p.z, 0F, (float) Math.sin(Math.PI * i / 10));
            }
            width(o, spark, 0.026 * nearScale, 0.0052, 1F);
            o.ribbon(glint, spark);
        }
        if (!pose.view || s.kind != WireKind.ENTITY) hook(d, s, s.atO.lerp(s.at, partial), w.owner.getPosition(partial).add(0, WireRules.GRIP, 0), reach, gone, now);
    }

    /** 遠くほど太くして、画面では同じ細さに見せる。中ほどは少し細い */
    private static void width(FxDraw d, FxPath p, double base, double perBlock, float alpha) {
        Vec3 cam = d.hand ? Vec3.ZERO : Minecraft.getInstance().gameRenderer.getMainCamera().getPosition();
        for (int i = 0; i < p.size(); i++) p.weight(i, (float) Math.max(base, p.point(i).distanceTo(cam) * perBlock), alpha);
    }

    /** 三つ爪の鉤。空杭ではチャクラの楔 */
    private void hook(FxDraw d, Strand s, Vec3 at, Vec3 from, float reach, float gone, double now) {
        float ease = gone * gone;
        Vec3 along = at.subtract(from), tip = from.add(along.scale(reach * (1 - ease)));
        Vec3 dir = along.normalize();
        float size = (float) Mth.clamp(tip.distanceTo(Minecraft.getInstance().gameRenderer.getMainCamera().getPosition()) * 0.05, 1, 1.9);
        if (s.kind == WireKind.PEG && s.bitten) {
            float in = Mth.clamp((float) (now - s.bite) / 3F, 0F, 1F), out = 1F - gone;
            FxStyle k = stake.alpha(out);
            d.at(at).standOn(dir).rotY(s.seed * 20F).crystal(k, 0.13F * size * in, 0.95F * size * (1.25F - 0.25F * in), 4);
            for (int i = 0; i < 4; i++) {
                d.at(at).standOn(dir).rotY(s.seed * 20F + i * 90F).move(0, 0.05F, 0.10F * size).rotX(62F).crystal(k, 0.045F * size * in, 0.42F * size * in, 3);
            }
        }
        if (gone > 0.85F) return;
        d.at(tip.subtract(dir.scale(0.10 * size))).standOn(dir);
        for (int i = 0; i < 3; i++) d.push().rotY(i * 120F + s.seed * 10F).move(0, 0, 0.02F).rotX(28F).spike(iron, 0.028F * size, 0.26F * size, 4, 0F, -0.09F * size).pop();
        d.box(iron, 0.03F * size, 0.05F * size, 0.03F * size);
    }

    // ------------------------------------------------------------ 一瞬の出来事

    private static FxContext context(Entity e, Vec3 at, Vec3 dir) {
        return new FxContext(new FxPayload(NkId.of("move/wire"), at, dir, Vec3.ZERO, 1F, -1, e.getId(), -1, e.getRandom().nextInt(), new float[0]));
    }

    /** 掛かる所がなかった: 短い空振りの音と、照準で閉じる爪の印 */
    public static void nothing(Entity e) {
        NkSounds.play(e.level(), WireRules.grip(e), "move.wire_none", 0.7F, 1F, 0.05F);
        WireMark.miss();
    }

    static void shot(Entity e, Strand s) {
        NkSounds.play(e.level(), WireRules.grip(e), "move.wire_shot", 0.75F, 1F, 0.08F);
    }

    static void bite(Entity e, Strand s) {
        Vec3 in = s.at.subtract(WireRules.grip(e)).normalize();
        FxContext c = context(e, s.at, in);
        if (s.kind == WireKind.PEG) {
            FxStyle ring = FxStyle.brushRing(0.72F, 0.10F).ramp(FxRamp.WHITE).glow(0.2F);
            c.draw(9, (d, t, age) -> d.billboard(ring.brush(Math.min(1, t * 2.4F), 0.1F).alpha(1 - t * t), s.at, 0.5F + 1.3F * (1F - (1F - t) * (1F - t) * (1F - t)), 20));
            c.emit(FxStyle.spark()).ramp(FxRamp.WHITE).at(s.at).outward().sphere(0.1F).speed(0.10F, 0.26F).drag(0.82F).life(5, 9).size(0.035F, 0.06F).streak(3F).burst(9);
            NkSounds.play(e.level(), s.at, "move.wire_peg", 1.2F, 1F, 0.05F);
            return;
        }
        // 石や木に鉤が食い込む: 火花が数筋と、その材の色の塵
        c.emit(FxStyle.spark()).ramp(FxRamp.SPARK).at(s.at).dir(in.scale(-1), 55).speed(0.16F, 0.42F).gravity(0.03F).drag(0.88F).life(4, 9).size(0.03F, 0.05F).streak(3.2F).burst(s.kind == WireKind.ENTITY ? 3 : 10);
        c.emit("smoke_poof_small").ramp(c.dustRamp(s.at.add(in.scale(0.3)))).matte().alpha(0.75F, Curve.HOLD_FADE).at(s.at).dir(in.scale(-1), 65).speed(0.03F, 0.10F).drag(0.86F).life(9, 16)
            .size(0.20F, 0.38F).burst(5);
        c.light(3.5F, 0xFFD9A0, 1.1F, 4);
        BlockState b = e.level().getBlockState(BlockPos.containing(s.at.add(in.scale(0.3))));
        if (!b.isAir() && s.kind == WireKind.BLOCK) FxDebris.burst(c.level, b, s.at, in.scale(-1), 0.7F, 0.16F, 4, 0.05F, c.random);
        NkSounds.play(e.level(), s.at, "move.wire_bite", 1.1F, 1F, 0.08F);
        NkSounds.play(e.level(), WireRules.grip(e), "move.wire_taut", 0.55F, 1F, 0.08F);
    }

    /** 角に掛かった */
    static void scrape(Entity e, Vec3 at) {
        FxContext c = context(e, at, new Vec3(0, 1, 0));
        c.emit(FxStyle.spark()).ramp(FxRamp.SPARK).at(at).outward().sphere(0.05F).speed(0.08F, 0.2F).gravity(0.03F).life(3, 6).size(0.02F, 0.035F).streak(3F).burst(4);
        NkSounds.play(e.level(), at, "move.wire_taut", 0.5F, 1.25F, 0.08F);
    }

    /** 切れた */
    static void snapped(Entity e, Strand s) {
        FxContext c = context(e, s.at, new Vec3(0, -1, 0));
        c.emit(FxStyle.spark()).ramp(FxRamp.SPARK).at(s.at).outward().sphere(0.05F).speed(0.1F, 0.25F).gravity(0.03F).life(4, 7).size(0.02F, 0.04F).streak(3F).burst(6);
        NkSounds.play(e.level(), WireRules.grip(e), "move.wire_snap", 0.9F, 1F, 0.06F);
    }

    /** 勢いよく離れた: 体のまわりに薄い風の輪 */
    public static void leave(Entity e, Vec3 v) {
        double sp = v.length();
        NkSounds.play(e.level(), WireRules.grip(e), "move.wire_leave", 0.5F + 0.4F * (float) Math.min(1, sp), 0.92F + 0.12F * (float) Math.min(1.5, sp), 0.05F);
        if (sp < 0.7 || own(e)) return;
        ring(e, v.normalize(), 0.8F, 0.26F);
    }

    /** 両の糸の弦から撃ち出される */
    public static void sling(Entity e, Vec3 dir, float charge) {
        NkSounds.play(e.level(), WireRules.grip(e), "move.wire_sling", 0.8F + 0.5F * charge, 1.05F - 0.12F * charge);
        FxContext c = context(e, e.position(), dir);
        if (e.onGround() || charge > 0.3F) {
            c.emit("smoke_poof_small").ramp(c.dustRamp(e.position().add(0, -0.2, 0))).matte().alpha(0.85F, Curve.HOLD_FADE).at(e.position().add(0, 0.1, 0)).ring(0.5F, 0.3F).dir(dir.scale(-1).add(0, 0.35, 0), 40)
                .speed(0.08F, 0.26F).drag(0.86F).life(10, 18).size(0.3F, 0.55F).burst(8 + (int) (charge * 8));
        }
        if (!own(e)) ring(e, dir, 1.6F + charge, 0.65F);
    }

    /** 振り子や飛翔から降りた: 土煙と短い照り返し */
    static void touchdown(Entity e, Vec3 v) {
        float k = (float) Mth.clamp((v.length() - 0.45) / 1.0, 0, 1);
        Vec3 flat = new Vec3(v.x, 0, v.z), at = e.position().add(0, 0.06, 0);
        FxContext c = context(e, at, flat);
        FxRamp dust = c.dustRamp(e.position().add(0, -0.3, 0));
        c.emit("smoke_poof_small").ramp(dust).matte().alpha(0.85F, Curve.HOLD_FADE).at(at).ring(0.45F, 0.25F).outward().speed(0.07F, 0.17F + 0.12F * k).inherit(flat.scale(0.35)).lift(0.02F).drag(0.85F)
            .life(10, 18).size(0.3F, 0.6F).burst(8 + (int) (10 * k));
        if (k > 0.25F) { // 足が滑った跡へ、前に伸びる砂
            c.emit("smoke_poof_small").ramp(dust).matte().alpha(0.7F, Curve.HOLD_FADE).at(at).dir(flat.normalize().add(0, 0.25, 0), 24).speed(0.12F, 0.32F * k + 0.14F).drag(0.84F).life(8, 14).size(0.22F, 0.42F).burst(7);
            FxDebris.burst(c.level, FxDebris.below(c.level, e.position()), at, new Vec3(0, 1, 0), 0.9F, 0.16F + 0.08F * k, 5, 0.07F, c.random);
        }
        c.light(4F + 2F * k, 0xFFF0D6, 0.7F + 0.8F * k, 5);
        NkSounds.play(e.level(), at, "move.wire_land", 0.6F + 0.6F * k, 1F, 0.05F);
    }

    private static boolean own(Entity e) {
        Minecraft mc = Minecraft.getInstance();
        return e == mc.player && mc.options.getCameraType().isFirstPerson();
    }

    private static void ring(Entity e, Vec3 dir, float size, float alpha) {
        FxContext c = context(e, WireRules.grip(e), dir);
        FxStyle s = FxStyle.brushRing(0.8F, 0.05F).ramp(FxRamp.WHITE).glow(0F).lit(0.6F);
        Vec3 at = c.pos;
        c.draw(9, (d, t, age) -> {
            float r = size * (0.45F + 0.9F * (1F - (1F - t) * (1F - t) * (1F - t)));
            d.at(at).face(dir).quad(s.brush(Math.min(1, t * 3), 0.3F).alpha(alpha * (1 - t) * (1 - t)), r, r);
        });
    }
}
