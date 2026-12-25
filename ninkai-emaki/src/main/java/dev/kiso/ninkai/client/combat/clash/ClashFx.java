package dev.kiso.ninkai.client.combat.clash;

import dev.kiso.ninkai.client.camera.CameraKick;
import dev.kiso.ninkai.client.fx.Curve;
import dev.kiso.ninkai.client.fx.FxAnchor;
import dev.kiso.ninkai.client.fx.FxContext;
import dev.kiso.ninkai.client.fx.FxPose;
import dev.kiso.ninkai.client.fx.FxDraw;
import dev.kiso.ninkai.client.fx.FxPath;
import dev.kiso.ninkai.client.fx.FxRamp;
import dev.kiso.ninkai.client.fx.FxRegistry;
import dev.kiso.ninkai.client.fx.FxScreen;
import dev.kiso.ninkai.client.fx.FxStyle;
import dev.kiso.ninkai.combat.clash.Beat;
import dev.kiso.ninkai.combat.clash.Clash;
import dev.kiso.ninkai.combat.clash.Midare;
import dev.kiso.ninkai.combat.clash.Quarter;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

/** 弾き合いの見た目。火花・一筋の光・薄煙・白い三日月・迫る輪・決め手の墨 */
final class ClashFx {
    /** 鋼の火花: 冷えると赤黒くなる */
    private static final FxRamp IRON = FxRamp.stops(0F, 0x5A1604, 0.28F, 0xD8560E, 0.55F, 0xFF9A35, 0.8F, 0xFFE2A0, 1F, 0xFFFFFF);
    /** 素手の気: 青みの白 */
    private static final FxRamp CHI = FxRamp.stops(0F, 0x1E3A5C, 0.3F, 0x5E9AD0, 0.6F, 0xB4DCF8, 0.85F, 0xEEFAFF, 1F, 0xFFFFFF);
    /** 樫の芯が擦れる火花 */
    private static final FxRamp WOOD = FxRamp.stops(0F, 0x4A2508, 0.3F, 0xB5701E, 0.6F, 0xF2B45A, 0.85F, 0xFFEBC0, 1F, 0xFFFFFF);
    private static final FxRamp CHIP = FxRamp.stops(0F, 0x2E1B0C, 0.5F, 0x8A5A2C, 1F, 0xD9AE72);
    private static final FxRamp WARA = FxRamp.stops(0F, 0x5A4420, 0.5F, 0xB8965A, 1F, 0xE8D29A);
    /** 三日月: 縁に墨の薄い影を残した白 */
    private static final FxRamp CRESCENT = FxRamp.stops(0F, 0x8FA0B4, 0.25F, 0xC9D5E2, 0.5F, 0xF4F8FC, 1F, 0xFFFFFF);
    private static final FxRamp SHU = FxRamp.stops(0F, 0x4A0A06, 0.35F, 0xA81C10, 0.7F, 0xE2401F, 1F, 0xFF7A4A);
    private static final int CRESCENT_LIFE = 7;

    /** 今の一振り。弾かれたら、刃のぶつかった所で弧を止める */
    private static final class Swing {
        boolean stopped;
    }

    private static final Map<Entity, Swing> SWINGS = new WeakHashMap<>();

    private ClashFx() {}

    static void register() {
        FxRegistry.register("clash/deflect", c -> deflect(c, false));
        FxRegistry.register("clash/strong", c -> deflect(c, true));
        FxRegistry.register("clash/block", ClashFx::block);
        FxRegistry.register("clash/evade", ClashFx::evade);
        FxRegistry.register("clash/kuzure", ClashFx::kuzure);
        FxRegistry.register("clash/swing", ClashFx::swing);
        FxRegistry.register("clash/warn", ClashFx::warn);
        FxRegistry.register("clash/kimete", ClashFx::kimete);
    }

    static void clear() {
        SWINGS.clear();
    }

    private static float out(float t) {
        float k = 1 - Mth.clamp(t, 0, 1);
        return 1 - k * k * k;
    }

    private static float ease(float t) {
        t = Mth.clamp(t, 0, 1);
        return t * t * (3 - 2 * t);
    }

    private static Vec3 right(Vec3 f) {
        return new Vec3(-f.z, 0, f.x);
    }

    private static Vec3 flat(Vec3 v) {
        Vec3 f = new Vec3(v.x, 0, v.z);
        return f.lengthSqr() < 1.0E-4 ? new Vec3(0, 0, 1) : f.normalize();
    }

    private static boolean firstPerson(Entity e) {
        Minecraft mc = Minecraft.getInstance();
        return e != null && e == mc.getCameraEntity() && mc.options.getCameraType().isFirstPerson();
    }

    private static Entity camera() {
        return Minecraft.getInstance().getCameraEntity();
    }

    // ------------------------------------------------------------ 弾き

    private static void deflect(FxContext c, boolean strong) {
        int tier = Mth.clamp((int) c.param(0, 1), 1, 5);
        Quarter q = Quarter.by((int) c.param(1, 0));
        Clash.Matter mat = Clash.Matter.values()[Mth.clamp((int) c.param(2, 0), 0, 2)];
        Entity foe = c.param(3, -1) < 0 ? null : c.level.getEntity((int) c.param(3, -1));
        Swing sw = foe == null ? null : SWINGS.get(foe);
        if (sw != null) sw.stopped = true;
        Entity who = c.entity();
        boolean own = firstPerson(who);
        Vec3 pos = c.pos;
        if (own) {
            // 一人称では、画面の中央のすぐ前で当てる
            Vec3 look = who.getLookAngle(), r = right(flat(look));
            Vec3 want = who.getEyePosition().add(look.scale(1.25)).add(r.scale(q.side * 0.2)).add(0, q.height > 0 ? 0.02 : -0.26, 0);
            pos = pos.lerp(want, 0.8);
        }
        final Vec3 at = pos;
        // 目の前で弾かれた時は、近すぎて画面を塗りつぶさない大きさに
        boolean near = !own && foe != null && firstPerson(foe);
        final float s = c.scale * (0.86F + 0.07F * tier) * (strong ? 1.25F : 1F) * (own ? 0.42F : near ? 0.5F : 1F);
        FxRamp ramp = mat == Clash.Matter.CHI ? CHI : mat == Clash.Matter.WOOD ? WOOD : IRON;

        // 芯: 白い星。1コマ目がいちばん大きい
        FxStyle star = FxStyle.sprite("blast_flash").ramp(ramp).heat(strong ? 1.1F : 1.3F).glow(0.9F).bloom(strong ? 0.75F : 1.05F).soft(0).bias(0.7F).front();
        float rot = c.rand(0, 360);
        c.draw(strong ? 6 : 4, (d, t, age) -> d.billboard(star.frameAt(0.1F + t * 0.9F), at, (strong ? 0.60F : 0.64F) * s * (1 - 0.35F * t), rot));
        FxStyle dot = FxStyle.glow().ramp(ramp).heat(1.7F).glow(1).bloom(1.3F).soft(0).bias(0.8F).front();
        c.draw(3, (d, t, age) -> d.billboard(dot.alpha(1 - t * 0.6F), at, (strong ? 0.30F : 0.34F) * s * (1 - 0.5F * t), 0));

        // 横一筋の光。画面に対して真横へ、強い弾きは3ブロック
        float reach = (strong ? 1.75F : 0.80F + 0.12F * tier) * c.scale * (own || near ? 0.7F : 1F), lean = c.rand(-5, 5) * (strong ? 0.4F : 1F);
        int hold = strong ? 9 : 5;
        FxStyle streak = FxStyle.strip().ramp(ramp).heat(1.5F).glow(1).bloom(1.3F).soft(0).bias(0.75F).front();
        FxPath path = new FxPath();
        c.draw(hold, (d, t, age) -> {
            float open = out((age + 0.7F) / 1.5F), thin = 1 - ease(t);
            line(path, at, lean, reach * open * (1 + 0.15F * t), (strong ? 0.075F : 0.04F) * s * thin);
            d.ribbon(streak, path);
        });

        // 火花の線。ぶつかった向きへ扇に開き、落ちて跳ねる
        int n = strong ? 46 : 24 + tier * 4;
        FxStyle spark = FxStyle.spark();
        Vec3 fan = c.dir.add(0, 0.3, 0);
        c.emit(spark).ramp(ramp).glow(1).bloom(1).at(at).dir(fan, strong ? 62 : 50).speed(0.12F, (strong ? 0.62F : 0.36F + 0.04F * tier)).gravity(0.038F).drag(0.94F).bounce(0.46F)
            .life(8, strong ? 24 : 18).size(0.024F * c.scale, 0.046F * c.scale).sizeCurve(Curve.SHRINK).alpha(Curve.ONE).streak(1.7F).burst(n);
        // 遅れて舞う火の粉。橙に冷えながら、しばらく宙に残る
        c.emit(spark).ramp(ramp).heat(0.8F).glow(1).bloom(0.8F).at(at).dir(fan, 85).speed(0.06F, 0.24F).gravity(0.009F).drag(0.93F).life(14, strong ? 38 : 28).size(0.016F * c.scale, 0.030F * c.scale)
            .sizeCurve(Curve.SHRINK).alpha(Curve.ONE).streak(0.7F).burst(strong ? 22 : 8 + tier * 2);
        // 刃をこすって走る、速くて短い火花
        Vec3 along = right(flat(c.dir)).scale(q.side).add(0, 0.5 * q.height, 0);
        c.emit(spark).ramp(ramp).glow(1).bloom(1.1F).at(at).dir(along, 16).speed(0.35F, 0.7F).gravity(0.02F).drag(0.86F).life(4, 8).size(0.02F * c.scale, 0.03F * c.scale).sizeCurve(Curve.SHRINK)
            .alpha(Curve.ONE).streak(1.8F).burst(6 + tier);

        // 薄い煙が糸のように残る
        c.emit("smoke_poof_small").ramp(FxRamp.SMOKE).matte().at(at).dir(c.dir.add(0, 0.6, 0), 60).speed(0.02F, 0.07F).drag(0.9F).lift(0.002F).life(12, 22).size(0.10F * s, 0.2F * s)
            .sizeCurve(Curve.of(0, 0.5F, 1, 1.5F)).alpha(own ? 0.2F : 0.42F, Curve.HOLD_FADE).rotation(0, 360).burst(strong ? 7 : 3);

        if (mat == Clash.Matter.CHI && who != null) sleeve(c, q.side < 0 ? "l" : "r", strong, own);

        // 弾いた側の刃が残す三日月
        if (who != null && !strong) crescent(c, who, flat(at.subtract(who.position())), -q.side * 0.75F, q.side, q.height > 0 ? 34 * q.side : -26 * q.side, 1.5F * c.scale, 0.15F, q.height > 0 ? 0.76F : 0.56F, 0, null, own ? 0.3F : 0.72F);
        if (strong) strong(c, at, who, foe, q, ramp, s, own);
        if (mat == Clash.Matter.WOOD) chips(c, at, strong ? 14 : 7, own ? 0.6F : 1F);
        c.light((strong ? 7F : 3.6F + 0.4F * tier) * c.scale, mat == Clash.Matter.CHI ? 0xCDE8FF : 0xFFC98A, strong ? 2.6F : 1.2F + 0.15F * tier, strong ? 7 : 4);

        // 当たった側へ、頭がわずかに持っていかれる
        Entity cam = camera();
        if (cam != null && (cam == who || cam == foe)) {
            float k = (cam == who ? 1F : 0.7F) * (strong ? 2.1F : 0.75F + 0.12F * tier);
            int side = cam == who ? q.side : -q.side;
            CameraKick.add(-0.35F * q.height * k, side * 0.9F * k, side * 0.8F * k);
            if (strong) FxScreen.radialBlur(0.22F, 4);
        }
        FxScreen.shake(strong ? 0.24F : 0.05F + 0.02F * tier, strong ? 6 : 3, at, 9);
    }

    /** 素手の弾き: 前腕に薄い気がまといつき、手首の先へ千切れて抜ける */
    private static void sleeve(FxContext c, String side, boolean strong, boolean own) {
        FxAnchor hand = c.bone("hand_" + side), fore = c.bone("forearm_" + side);
        FxPose h = new FxPose(), f = new FxPose();
        FxStyle wrap = FxStyle.tile("slash", "noise").uvA(0.7F, 1.2F).uvB(1.8F, 1.1F).warp(0.12F).calm(0.3F).ramp(CHI).glow(0.35F).bloom(0.35F).lit(0).edge(0.12F, 0.1F).edgeSoft(0.4F).soft(0.05F).bias(0.15F);
        FxPath path = new FxPath();
        float s = (strong ? 1.25F : 1F) * (own ? 0.55F : 1F);
        c.draw(strong ? 10 : 7, (d, t, age) -> {
            if (!hand.resolve(d.partial(), h) || !fore.resolve(d.partial(), f)) return;
            Vec3 to = h.pos(), way = to.subtract(f.pos());
            if (way.lengthSqr() < 0.01) way = h.forward().scale(0.3);
            way = way.normalize().scale(0.36 * (own ? 0.7 : 1));
            path.clear();
            for (int i = 0; i <= 10; i++) {
                float u = i / 10F;
                Vec3 v = to.add(way.scale(u * 1.55 - 1.0 + 0.35 * t));
                path.add(v.x, v.y, v.z, (0.17F + 0.03F * Mth.sin(age * 2.1F + u * 7)) * s * (float) Math.pow(Math.sin(Math.PI * Mth.clamp(0.12F + u * 0.88F, 0, 0.99F)), 0.6), 1);
            }
            d.anchor(h).ribbon(wrap.alpha(0.8F).erode(ease(t * 1.3F - 0.2F)), path);
        });
    }

    private static void strong(FxContext c, Vec3 at, Entity who, Entity foe, Quarter q, FxRamp ramp, float s, boolean own) {
        // 千切れた小さな輪が一度だけ開く
        FxStyle ring = FxStyle.brushRing(0.86F, 0.055F).ramp(ramp).heat(0.95F).glow(0.8F).bloom(0.5F).soft(0).bias(0.5F).edgeSoft(0.08F);
        float start = c.rand(0, 1);
        c.draw(8, (d, t, age) -> d.billboard(ring.brush(0.5F + 0.32F * out(t * 2), start).erode(0.42F + 0.58F * ease(t * 1.2F)), at, (0.22F + 0.55F * out(t)) * s, 0));
        c.draw(7, (d, t, age) -> d.warpRing(at, 2F * s, t * 0.9F, 0.2F, 0.7F * (1 - t)));
        // 大きく跳ね上げた刃の跡
        if (who != null) crescent(c, who, flat(c.dir), -0.55F, 1, 74, 2.35F * c.scale, 0.27F, 0.62F, 0, null, own ? 0.32F : 0.92F);
        if (foe != null) {
            // よろけた足が土を擦る
            Vec3 f = foe.position().add(0, 0.08, 0);
            c.emit("smoke_poof_b").ramp(c.dustRamp(f)).matte().at(f).dir(c.dir, 40).speed(0.05F, 0.16F).drag(0.86F).life(12, 22).size(0.16F, 0.32F).alpha(0.7F, Curve.HOLD_FADE).rotation(0, 360).burst(6);
        }
    }

    private static void chips(FxContext c, Vec3 at, int n, float s) {
        for (int i = 0; i < n; i++) {
            // 細く裂けた木端と、巻いた藁の切れ端
            boolean straw = i % 3 == 0;
            c.emit(straw ? "leaf_2" : "rock_chip_" + (1 + i % 4)).ramp(straw ? WARA : CHIP).matte().at(at).dir(c.dir.add(0, 0.9, 0), 60).speed(0.07F, 0.24F).gravity(0.035F).drag(0.95F).bounce(0.3F).life(14, 26)
                .size(0.024F * s, 0.055F * s).tumble().spin(-24, 24).burst(1);
        }
    }

    /** 画面に水平な、中央が太く両端が針の線 */
    private static void line(FxPath p, Vec3 mid, float lean, float half, float w) {
        Camera cam = Minecraft.getInstance().gameRenderer.getMainCamera();
        org.joml.Vector3f l = cam.getLeftVector(), u = cam.getUpVector();
        double cs = Math.cos(Math.toRadians(lean)), sn = Math.sin(Math.toRadians(lean));
        Vec3 a = new Vec3(l.x() * cs + u.x() * sn, l.y() * cs + u.y() * sn, l.z() * cs + u.z() * sn);
        p.clear();
        for (int i = 0; i <= 12; i++) {
            float k = i / 12F, x = (k * 2 - 1) * half;
            Vec3 v = mid.add(a.scale(x));
            float e = 1 - Math.abs(k * 2 - 1);
            p.add(v.x, v.y, v.z, w * (0.04F + 0.96F * e * e), 1);
        }
    }

    // ------------------------------------------------------------ 白い三日月

    /**
     * 体の前を回る三日月。振り抜いた後 0.35 秒残り、尾の側から筆のかすれのように千切れて消える。
     *
     * @param from  始まり（ラジアン。0=正面、+=本人の右）の割合。1 で約110度
     * @param to    終わり
     * @param tilt  面の傾き（度）。+ で本人の右が上がる
     * @param tall  体の高さに対する中心の高さ
     * @param delay 振り始めるまでの tick
     * @param stop  弾かれたかを見る物。無ければ振り抜く
     */
    private static void crescent(FxContext c, Entity who, Vec3 fwd, float from, float to, float tilt, float radius, float width, float tall, int delay, Swing stop, float alpha) {
        FxStyle body = FxStyle.tile("slash", "noise").uvA(1.0F, 1).uvB(2.2F, 0.7F).warp(0.05F).calm(0.62F).ramp(CRESCENT).glow(0.24F).bloom(0.3F).lit(0).edge(0.02F, 0.12F).edgeSoft(0.12F).soft(0.05F).bias(0.2F);
        FxStyle core = FxStyle.strip().ramp(CRESCENT).heat(1.4F).glow(0.55F).bloom(0.5F).soft(0).bias(0.25F);
        FxPath path = new FxPath();
        float a0 = from * 110 * Mth.DEG_TO_RAD, a1 = to * 110 * Mth.DEG_TO_RAD, roll = tilt * Mth.DEG_TO_RAD;
        Vec3 r = right(fwd), side = r.scale(Mth.cos(roll)).add(0, Mth.sin(roll), 0), up = side.cross(fwd).normalize();
        Vec3 lift = up.y < 0 ? up.scale(-1) : up;
        float sweepTicks = 1.7F;
        c.draw(delay, CRESCENT_LIFE + 2, (d, t, age) -> {
            float head = out((age + 0.35F) / sweepTicks);
            if (stop != null && stop.stopped) head = Math.min(head, 0.62F);
            float dying = ease((age - sweepTicks) / (CRESCENT_LIFE + 1.4F - sweepTicks));
            float tail = Math.max(0, dying * 0.8F - 0.12F) * head;
            if (head - tail < 0.03F) return;
            Vec3 mid = who.getPosition(d.partial()).add(0, who.getBbHeight() * tall, 0);
            float w = width * radius * (1 - 0.55F * dying);
            final float h = head, tl = tail;
            d.at(mid).cloth(body.alpha(alpha).erode(0.75F * dying), 26, 3, (u, v, o) -> {
                float k = tl + (h - tl) * u, ang = a0 + (a1 - a0) * k;
                float thick = w * (float) Math.pow(Math.sin(Math.PI * Math.pow(Mth.clamp(u, 0.004F, 0.996F), 1.35)), 0.75);
                float rad = radius - thick * (1 - v) + thick * 0.18F;
                Vec3 p = fwd.scale(Mth.cos(ang) * rad).add(side.scale(Mth.sin(ang) * rad)).add(lift.scale(0.1 * radius * Mth.cos(ang) * v));
                o.set((float) p.x, (float) p.y, (float) p.z);
                o.heat = 0.5F + 0.5F * v;
            });
            // 刃の通った縁だけ、細く明るい
            path.clear();
            for (int i = 0; i <= 22; i++) {
                float u = i / 22F, k = tl + (h - tl) * u, ang = a0 + (a1 - a0) * k;
                Vec3 p = mid.add(fwd.scale(Mth.cos(ang) * radius)).add(side.scale(Mth.sin(ang) * radius)).add(lift.scale(0.1 * radius * Mth.cos(ang)));
                path.add(p.x, p.y, p.z, 0.024F * radius * (float) Math.sin(Math.PI * Mth.clamp(u, 0.01F, 0.99F)) * (1 - dying), alpha);
            }
            d.ribbon(core, path);
        });
    }

    /** 打ち合いの頭が振る一打。params: 当たりまで, 来る側, 種類, 重い, 得物 */
    private static void swing(FxContext c) {
        Entity e = c.entity();
        if (e == null) return;
        int hit = (int) c.param(0, 4);
        Quarter q = Quarter.by((int) c.param(1, 0));
        Beat.Kind kind = Beat.Kind.values()[Mth.clamp((int) c.param(2, 0), 0, 3)];
        boolean heavy = c.param(3, 0) > 0;
        Clash.Matter mat = Clash.Matter.values()[Mth.clamp((int) c.param(4, 0), 0, 2)];
        Swing sw = new Swing();
        SWINGS.put(e, sw);
        int delay = Math.max(0, hit - 1);
        Vec3 f = flat(c.dir);
        float size = Mth.clamp(e.getBbHeight() / 1.9F, 0.7F, 2.2F), a = mat == Clash.Matter.STEEL ? 0.95F : 0.62F;
        // 弧は相手の体の手前を通る（背中まで回り込ませない）
        Entity at = c.targetEntity();
        if (at != null) size = Math.min(size, Math.max(0.5F, (float) (Math.sqrt(at.distanceToSqr(e)) - 0.55F) / 2.15F));
        // 受ける人の左へ来る一打は、打つ人の右から出る
        float s = -q.side;
        switch (kind) {
            case THRUST -> thrust(c, e, f, delay, size);
            case SWEEP -> crescent(c, e, f, s, -s * 0.9F, 0, 1.9F * size, 0.2F, 0.12F, delay, sw, 0.8F);
            case GRAB -> { }
            default -> {
                if (heavy) crescent(c, e, f, s * 0.95F, -s * 0.62F, s * 68, 2.45F * size, 0.3F, 0.68F, delay, sw, a);
                else if (q.height > 0) crescent(c, e, f, s * 0.9F, -s * 0.72F, s * 36, 2.15F * size, 0.21F, 0.66F, delay, sw, a);
                else crescent(c, e, f, s * 0.95F, -s * 0.85F, -s * 8, 2.15F * size, 0.2F, 0.52F, delay, sw, a);
            }
        }
    }

    /** 突き: まっすぐな白い針 */
    private static void thrust(FxContext c, Entity e, Vec3 f, int delay, float size) {
        FxStyle core = FxStyle.strip().ramp(CRESCENT).heat(1.3F).glow(0.5F).bloom(0.5F).soft(0).bias(0.2F);
        FxPath p = new FxPath();
        c.draw(delay, 7, (d, t, age) -> {
            float run = out((age + 0.4F) / 1.6F), tail = ease((age - 1) / 6);
            Vec3 o = e.getPosition(d.partial()).add(0, e.getBbHeight() * 0.68, 0);
            p.clear();
            for (int i = 0; i <= 14; i++) {
                float k = i / 14F, x = (0.5F + 2.9F * (tail * 0.9F + (run - tail * 0.9F) * k)) * size;
                Vec3 v = o.add(f.scale(x));
                p.add(v.x, v.y, v.z, 0.11F * size * (float) Math.pow(Math.sin(Math.PI * Mth.clamp(k, 0.01F, 0.99F)), 1.4) * (1 - t), 1);
            }
            d.ribbon(core, p);
        });
    }

    // ------------------------------------------------------------ 受けられない技

    /** 朱の円相。墨を含んだ太い入りから細り、終わりは筆の毛筋に割れて掠れる。輪は閉じ切らず、終わりがわずかに外へ抜ける */
    private static final class Enso {
        private static final int N = 44;
        /** 掠れの段: ここまでを、この欠け方で塗る。奥の段ほど長く、よく掠れる */
        private static final float[][] LAYERS = {{1F, 0.66F}, {0.84F, 0.48F}, {0.68F, 0.28F}, {0.5F, 0F}};
        private final FxStyle ink;
        private final FxPath path = new FxPath();

        Enso(float bias) {
            ink = FxStyle.tile("fude", "noise").uvA(0.9F, 0.8F).uvB(2.2F, 0.7F).calm(0.45F).ramp(SHU).heat(0.95F).glow(0.08F).bloom(0.18F).lit(0).edge(0.02F, 0.1F).edgeSoft(0.08F).soft(0).bias(bias);
        }

        /** start=書き始めの角 0..1、progress=書き進み、dry=終わりの掠れ 0..1 */
        void draw(FxDraw d, Vec3 at, float radius, float width, float start, float progress, float alpha, float dry) {
            Vec3 to = net.minecraft.client.Minecraft.getInstance().gameRenderer.getMainCamera().getPosition().subtract(at).normalize();
            Vec3 x = Math.abs(to.y) > 0.98 ? new Vec3(1, 0, 0) : new Vec3(0, 1, 0).cross(to).normalize(), y = to.cross(x);
            for (float[] l : LAYERS) {
                float end = Math.min(l[0], progress);
                path.clear();
                for (int i = 0; i <= N; i++) {
                    float u = end * i / N, an = Mth.TWO_PI * (start - u * 0.955F);
                    float r = radius * (0.97F + 0.05F * u + 0.022F * Mth.sin(u * 9F + start * 7F));
                    float press = Math.min(1, u / 0.035F) * (0.42F + 0.75F * (float) Math.exp(-u * 3.4F) + 0.16F * u * u);
                    path.add(at.x + (x.x * Mth.cos(an) + y.x * Mth.sin(an)) * r, at.y + (x.y * Mth.cos(an) + y.y * Mth.sin(an)) * r, at.z + (x.z * Mth.cos(an) + y.z * Mth.sin(an)) * r, width * press, 1);
                }
                d.ribbon(ink.erode(l[1] * dry).alpha(alpha), path);
            }
        }
    }

    /** 朱の輪が得物のまわりへ静かに締まる。params: 当たりまで, 種類 */
    private static void warn(FxContext c) {
        Entity e = c.entity();
        if (e == null) return;
        int hit = Math.max(4, (int) c.param(0, 14));
        Beat.Kind kind = Beat.Kind.values()[Mth.clamp((int) c.param(1, 1), 0, 3)];
        float size = Mth.clamp(e.getBbHeight() / 1.9F, 0.8F, 2F), start = c.rand(0, 1);
        Enso ring = new Enso(1.2F);
        Vec3 f = flat(c.dir), r = right(f);
        c.draw(hit + 1, (d, t, age) -> {
            float k = Mth.clamp(age / hit, 0, 1);
            Vec3 o = e.getPosition(d.partial()).add(0, e.getBbHeight() * (kind == Beat.Kind.SWEEP ? 0.32 : 0.6), 0).add(f.scale(0.42 * size)).add(r.scale((kind == Beat.Kind.GRAB ? -0.3 : 0.34) * size));
            float radius = size * Mth.lerp(ease(k), 1.05F, 0.2F);
            // 締まるほど太く濃く、当たる間際に墨を含み直す
            ring.draw(d, o, radius, radius * 0.09F + 0.05F * k * size, start, Math.min(1, 0.2F + age / 4F), 0.7F + 0.3F * k, 1 - 0.6F * k);
        });
    }

    // ------------------------------------------------------------ 受け・かわし・崩れ

    private static void block(FxContext c) {
        Clash.Matter mat = Clash.Matter.values()[Mth.clamp((int) c.param(1, 0), 0, 2)];
        FxRamp ramp = mat == Clash.Matter.CHI ? CHI : IRON;
        boolean own = firstPerson(c.entity());
        float s = c.scale * (own ? 0.7F : 1F);
        FxStyle star = FxStyle.sprite("blast_flash").ramp(ramp).glow(0.7F).bloom(0.6F).soft(0).bias(0.4F);
        float rot = c.rand(0, 360);
        c.draw(3, (d, t, age) -> d.billboard(star.frameAt(0.3F + 0.7F * t), c.pos, 0.24F * s, rot));
        c.emit(FxStyle.spark()).ramp(ramp).glow(1).bloom(0.8F).dir(c.dir.add(0, 0.2, 0), 70).speed(0.08F, 0.26F).gravity(0.035F).drag(0.92F).bounce(0.4F).life(5, 11).size(0.016F, 0.028F).sizeCurve(Curve.SHRINK)
            .streak(1.3F).burst(9);
        c.emit("smoke_poof_small").ramp(FxRamp.SMOKE).matte().dir(c.dir, 80).speed(0.03F, 0.08F).drag(0.84F).life(8, 14).size(0.1F * s, 0.18F * s).alpha(0.45F, Curve.HOLD_FADE).burst(3);
        c.light(2.2F, 0xFFC890, 0.6F, 3);
        if (c.entity() == camera()) CameraKick.add(-0.7F, 0, 0.3F);
    }

    private static void evade(FxContext c) {
        FxStyle ring = FxStyle.brushRing(0.8F, 0.1F).ramp(FxRamp.WIND).glow(0.2F).soft(0.1F);
        float start = c.rand(0, 1);
        c.draw(9, (d, t, age) -> d.at(c.pos).standOn(new Vec3(0, 1, 0)).ring(ring.brush(out(t * 2), start).erode(ease(t * 1.5F - 0.5F)), 0.5F + 0.6F * out(t), 0.62F + 0.7F * out(t)));
        c.emit("smoke_poof_small").ramp(FxRamp.WIND).matte().dir(c.dir, 50).speed(0.06F, 0.2F).drag(0.84F).life(8, 14).size(0.14F, 0.26F).alpha(0.6F, Curve.HOLD_FADE).burst(6);
    }

    /** 構え崩れ: 気がほどけ、胸に朱の筆で印が入る。踏み込めば決め手が入る印 */
    private static void kuzure(FxContext c) {
        if (!(c.entity() instanceof LivingEntity e)) return;
        float s = c.scale;
        Vec3 at = e.position().add(0, e.getBbHeight() * 0.62, 0);
        FxStyle ring = FxStyle.brushRing(0.86F, 0.06F).ramp(CRESCENT).glow(0.3F).bloom(0.4F).soft(0);
        float start = c.rand(0, 1);
        c.draw(10, (d, t, age) -> d.billboard(ring.brush(Math.min(0.85F, t * 4), start).erode(0.4F + 0.6F * ease(t * 1.2F)), at, (0.3F + 0.6F * out(t)) * s, 0));
        c.emit("smoke_poof_b").ramp(c.dustRamp(e.position())).matte().at(e.position().add(0, 0.1, 0)).ring(0.35F, 0.2F).outward().speed(0.04F, 0.12F).drag(0.86F).after(8).life(14, 24).size(0.2F, 0.36F)
            .alpha(0.7F, Curve.HOLD_FADE).rotation(0, 360).burst(8);
        if (e == camera()) {
            FxScreen.vignette(0x3A0A08, 0.4F, 14, 16);
            CameraKick.add(-2F, 0, 2.2F);
        }
        // 自分に付く印は、自分には見せない（一人称）
        FxStyle stroke = FxStyle.sprite("ink_stroke_3").ramp(SHU).heat(0.8F).glow(0.12F).bloom(0.15F).soft(0).bias(0.9F);
        Enso circle = new Enso(0.9F);
        c.draw(5, 44, (d, t, age) -> {
            if (!Midare.broken(e) || !e.isAlive() || firstPerson(e)) return;
            Vec3 cam = net.minecraft.client.Minecraft.getInstance().gameRenderer.getMainCamera().getPosition();
            Vec3 o = e.getPosition(d.partial()).add(0, e.getBbHeight() * 0.6, 0);
            Vec3 to = flat(cam.subtract(o));
            o = o.add(to.scale(e.getBbWidth() * 0.5 + 0.22));
            float pulse = 1 + 0.05F * Mth.sin(age * 0.55F), size = 0.25F * s * pulse;
            circle.draw(d, o, size * 0.86F, size * 0.17F, 0.62F, ease(age / 5F), 1, 1);
            if (age > 4) d.billboard(stroke.alpha(ease((age - 4) / 2F)), o, size * 0.62F, -58);
        });
    }

    // ------------------------------------------------------------ 決め手

    private static void kimete(FxContext c) {
        boolean blade = c.param(0, 1) > 0;
        int variant = (int) c.param(1, 0);
        float s = c.scale;
        Entity who = c.entity(), foe = c.targetEntity();
        Vec3 f = flat(c.dir);
        boolean own = firstPerson(who);
        if (blade && who != null) {
            if (variant == 0) crescent(c, who, f, -1.05F, 1.1F, 5, 2.9F * s, 0.3F, 0.6F, 0, null, own ? 0.5F : 1F);
            else crescent(c, who, f, -0.6F, 1.05F, 84, 2.9F * s, 0.32F, 0.55F, 0, null, own ? 0.5F : 1F);
        }
        // 斬り口を貫く一条
        FxStyle cut = FxStyle.strip().ramp(FxRamp.WHITE).heat(1.6F).glow(1).bloom(1.2F).soft(0).bias(0.9F).front();
        FxPath p = new FxPath();
        float lean = blade ? variant == 0 ? 4 : -72 : 0;
        c.draw(blade ? 10 : 6, (d, t, age) -> {
            line(p, c.pos, lean, 2.1F * s * out((age + 0.6F) / 1.6F), 0.09F * s * (1 - ease(t)));
            d.ribbon(cut, p);
        });
        // 墨の飛沫。血は描かない
        for (int i = 0; i < 3; i++) {
            FxStyle ink = FxStyle.sprite("ink_splash_" + (1 + c.random.nextInt(5))).ramp(FxRamp.INK).glow(0).lit(0.3F).soft(0.1F);
            float rot = c.rand(0, 360), size = c.rand(0.55F, 0.95F) * s, run = c.rand(0.4F, 1.3F);
            Vec3 way = f.scale(run).add(right(f).scale(c.rand(-0.7F, 0.7F))).add(0, c.rand(-0.1F, 0.7F), 0);
            c.draw(i, 20, (d, t, age) -> d.billboard(ink.frameAt(Math.min(1, t * 1.6F)).erode(ease(t * 1.5F - 0.5F)), c.pos.add(way.scale(out(t * 2))), size * (0.55F + 0.6F * out(t * 2)), rot));
        }
        c.emit("ink_blot").ramp(FxRamp.INK).matte().dir(f.add(0, 0.4, 0), 46).speed(0.12F, 0.5F).gravity(0.04F).drag(0.95F).life(12, 26).size(0.03F * s, 0.09F * s).randomStart().burst(26);
        c.emit(FxStyle.spark()).ramp(blade ? IRON : CHI).glow(1).bloom(1).dir(f.add(0, 0.3, 0), 50).speed(0.2F, 0.7F).gravity(0.035F).drag(0.93F).bounce(0.45F).life(8, 20).size(0.02F * s, 0.04F * s).sizeCurve(Curve.SHRINK).streak(1.5F).burst(22);
        if (!blade) {
            FxStyle ring = FxStyle.brushRing(0.84F, 0.12F).ramp(CHI).heat(1.2F).glow(0.7F).bloom(0.6F).soft(0);
            float start = c.rand(0, 1);
            for (int i = 0; i < 2; i++) {
                float far = 0.3F + 0.9F * i;
                c.draw(i * 2, 9, (d, t, age) -> d.at(c.pos.add(f.scale(far * out(t)))).face(f).quad(ring.brush(1, start).erode(ease(t * 1.4F - 0.3F)), (0.4F + 1.1F * out(t)) * s, (0.4F + 1.1F * out(t)) * s));
            }
        }
        Vec3 feet = foe == null ? c.pos : foe.position().add(0, 0.1, 0);
        c.emit("smoke_poof_b").ramp(c.dustRamp(feet)).matte().at(feet).dir(f, 60).speed(0.08F, 0.26F).drag(0.86F).life(14, 26).size(0.24F * s, 0.5F * s).alpha(0.8F, Curve.HOLD_FADE).rotation(0, 360).burst(10);
        c.draw(8, (d, t, age) -> d.warpRing(c.pos, 2.8F * s, t * 0.95F, 0.18F, 1.1F * (1 - t)));
        Entity cam = camera();
        if (cam != null && (cam == who || cam == foe)) {
            FxScreen.impact(2, false);
            FxScreen.radialBlur(0.4F, 7);
            CameraKick.add(blade && variant == 1 ? -2.2F : 0.8F, blade && variant == 0 ? 2.2F : 0, blade ? 1.6F : 0);
        }
        FxScreen.shake(0.34F, 8, c.pos, 12);
    }
}
