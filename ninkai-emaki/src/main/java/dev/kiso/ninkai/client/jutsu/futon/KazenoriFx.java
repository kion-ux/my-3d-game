package dev.kiso.ninkai.client.jutsu.futon;

import dev.kiso.ninkai.client.fx.Curve;
import dev.kiso.ninkai.client.fx.FxAnchor;
import dev.kiso.ninkai.client.fx.FxContext;
import dev.kiso.ninkai.client.fx.FxDraw;
import dev.kiso.ninkai.client.fx.FxGround;
import dev.kiso.ninkai.client.fx.FxPath;
import dev.kiso.ninkai.client.fx.FxPose;
import dev.kiso.ninkai.client.fx.FxRamp;
import dev.kiso.ninkai.client.fx.FxRegistry;
import dev.kiso.ninkai.client.fx.FxScreen;
import dev.kiso.ninkai.client.fx.FxStyle;
import dev.kiso.ninkai.client.jutsu.BodyFx;
import dev.kiso.ninkai.client.jutsu.CoreCurve;
import dev.kiso.ninkai.client.sound.LoopSound;
import dev.kiso.ninkai.combat.Targets;
import dev.kiso.ninkai.combat.entity.JutsuZone;
import dev.kiso.ninkai.jutsu.pack.futon.Kazenori;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

/**
 * 風遁・風乗りの見た目。
 * 題: 風神の風袋。両手で口を握った白い大袋が、頭の上で弓なりに膨らむ。朱の紐が後ろへなびく。
 * 流れ: 膝を沈める(3) → 先の巻いた風の柱が足元から立ち、袋がばっと孕む(4) → 滑空。速いほど袋は後ろへ流れ、曲がると傾く → 一息吹くたびに袋が痩せる → 降りると風紋が広がり、袋は布に戻ってほどける(14)
 * 見せ場: 三人称=弧を描いて傾く白い袋と朱の紐。一人称=両端で膨らむ袋の口と紐、傾く地平線、草の上を走る風紋
 */
final class KazenoriFx {
    /** 袋の布: 藍の影 → 生成り → 白。裾の青海波は藍に沈む */
    private static final FxRamp FUKURO = FxRamp.stops(0F, 0x16233F, 0.18F, 0x33507A, 0.32F, 0x8194A0, 0.46F, 0xC9C2AC, 0.64F, 0xEFE5CC, 0.82F, 0xFFFAEC, 1F, 0xFFFFFF);
    private static final FxRamp SHU = FxRamp.stops(0F, 0x4A0F14, 0.30F, 0x9A2420, 0.55F, 0xD2442F, 0.80F, 0xF07A58, 1F, 0xFFD2B8);
    /** 昇る風: 利休鼠 → 白緑 → 胡粉 */
    private static final FxRamp SORA = FxRamp.stops(0F, 0x46524E, 0.22F, 0x84958C, 0.42F, 0xBFCBBE, 0.62F, 0xE9ECDD, 0.84F, 0xFCFCF4, 1F, 0xFFFFFF);
    private static final int KEEP = 18;

    private KazenoriFx() {}

    static void register() {
        KazenoriRide.init();
        FxRegistry.registerEntity("futon/kazenori/bag", (JutsuZone e) -> new Bag(e));
        FxRegistry.register("futon/kazenori/rise", KazenoriFx::rise);
        FxRegistry.register("futon/kazenori/puff", KazenoriFx::puff);
        FxRegistry.register("futon/kazenori/land", KazenoriFx::land);
        FxRegistry.register("futon/kazenori/fold", KazenoriFx::fold);
    }

    private static FxStyle cloth() {
        return FxStyle.tile("nuno").uvA(1, 1).calm(0.10F).ramp(FUKURO).heat(1).glow(0).bloom(0.06F).lit(0.55F).soft(0).solid(true);
    }

    private static final class Bag extends BodyFx<JutsuZone> {
        private final FxStyle cloth = cloth(), cord = Kaze.brush(SHU, 1.2F, 0.5F, 0.02F).edge(0.06F, 0.10F).glow(0).bloom(0).lit(0.6F), hair = Kaze.brush(SORA, 0.8F, 0.5F, 0.05F).edge(0.04F, 0.2F).heat(1.1F), whirl = Kaze.brush(SORA, 1.4F, 0.8F, -0.10F).edge(0.10F, 0.14F).heat(1.05F);
        private final FxPose pose = new FxPose();
        private final FxPath path = new FxPath();
        private final Vec3[][] trail = new Vec3[2][KEEP];
        private final Vec3[] tip = new Vec3[2];
        private int count;
        private Vec3 last, way = new Vec3(0, 0, 1), wayO = way;
        private float speed, speedO, lean, leanO, fall, fallO, fill = 0.02F, fillO, puffed;

        Bag(JutsuZone e) {
            super(e);
            LoopSound.follow(e, "futon.kazenori.loop", 1.0F, () -> !e.ending()).fade(8, 8).pitch(() -> 0.80F + 0.42F * Math.min(1.2F, speed)).swell(() -> 0.22F + 0.78F * Mth.clamp((speed - 0.25F) / 0.9F, 0, 1));
        }

        private Entity rider() {
            Entity h = e.host();
            return h != null ? h : e.owner();
        }

        @Override
        protected void update() {
            Entity h = rider();
            Vec3 at = h != null ? h.position() : e.position();
            if (last == null) {
                last = at;
                float y = h == null ? 0 : h.getYRot() * Mth.DEG_TO_RAD;
                way = wayO = new Vec3(-Mth.sin(y), 0, Mth.cos(y));
            }
            Vec3 step = at.subtract(last);
            last = at;
            boolean jump = step.lengthSqr() > 16;
            if (jump) step = Vec3.ZERO;
            double v = step.horizontalDistance();
            wayO = way;
            speedO = speed;
            leanO = lean;
            fallO = fall;
            fillO = fill;
            speed = Mth.lerp(0.35F, speed, (float) step.length());
            fall = Mth.lerp(0.30F, fall, (float) -step.y);
            if (v > 0.03) {
                Vec3 to = new Vec3(step.x / v, 0, step.z / v);
                lean = Mth.lerp(0.25F, lean, Mth.clamp((float) (way.x * to.z - way.z * to.x) * 4.2F, -0.62F, 0.62F));
                way = way.lerp(to, 0.45).normalize();
            } else lean *= 0.8F;
            // 残りの息だけ膨らむ。吹いた瞬間はぎゅっと絞られ、弾んで戻る
            float left = Mth.clamp(e.fxParam() / Kazenori.BREATHS, 0, 1), want = age < 3 ? 0.10F : e.ending() ? 0.25F : 0.62F + 0.38F * left - 0.28F * Mth.clamp(fall - 0.6F, 0, 1);
            if (left < puffed - 0.01F) fill *= 0.52F;
            puffed = left;
            fill = Mth.lerp(age < 8 ? 0.45F : 0.24F, fill, want);
            for (int k = 0; k < 2; k++) {
                // 描く回数に左右されないよう、袋の肩の場所は体の位置から求める
                tip[k] = at.add(way.scale(-0.55 - 0.7 * Math.min(1, speed))).add(new Vec3(-way.z, 0, way.x).scale((k == 0 ? -1 : 1) * 0.95)).add(0, 2.45 + (k == 0 ? 1 : -1) * lean * 0.7, 0);
                System.arraycopy(trail[k], 0, trail[k], 1, KEEP - 1);
                trail[k][0] = tip[k];
            }
            // 急に向きを変えても折れ線にならないよう、少しずつ均す
            for (int k = 0; k < 2; k++) {
                for (int i = 1; i < Math.min(KEEP, count) - 1; i++) trail[k][i] = trail[k][i].lerp(trail[k][i - 1].add(trail[k][i + 1]).scale(0.5), 0.45);
            }
            count = jump ? 1 : Math.min(KEEP, count + 1);
            if (e.ending() || h == null) return;
            boolean fp = FxAnchor.firstPerson(h);
            // 眼下の風紋。低いほどはっきりする
            double y = Targets.groundY(c.level, at.x, at.y, at.z, 1, 9);
            if (!Double.isNaN(y) && age > 12) {
                float high = (float) (at.y - y), near = Mth.clamp(1 - high / 9, 0, 1);
                Vec3 foot = new Vec3(at.x + step.x * 3, y, at.z + step.z * 3);
                if (age % 7 == 0 && (fall > 0.02F || high < 2.5F)) print(c, foot, 1.3F + 1.5F * near, 0.35F + 0.65F * near, 22);
                if (high < 3.2F && speed > 0.25F) {
                    c.emit("leaf_2").ramp(Kaze.leafy(c, foot)).matte().at(foot.add(0, 0.12, 0)).ring(0.7F, 0.6F).upward(40).speed(0.08F, 0.22F).inherit(step.scale(0.45)).gravity(0.014F).drag(0.92F).turbulence(0.006F, 0.6F).life(18, 32).size(0.05F, 0.10F).tumble().randomStart().burst(3);
                    if (age % 2 == 0) Kaze.dust(c, c.dustRamp(foot), 0.95F).alpha(0.26F, Curve.HOLD_FADE).at(foot.add(0, 0.2, 0)).ring(0.7F, 0.4F).outward().speed(0.06F, 0.14F).inherit(step.scale(0.4)).burst(2);
                }
            }
            if (fp && speed > 0.95F && age % 4 == 0) FxScreen.radialBlur(Math.min(0.20F, (speed - 0.8F) * 0.3F), 6);
        }

        @Override
        public void render(FxDraw d, float partial) {
            Entity h = rider();
            if (h == null || h.isInvisible()) return;
            float a = age + partial, gone = e.fade(partial), sp = Mth.lerp(partial, speedO, speed), ln = Mth.lerp(partial, leanO, lean), fl = Mth.lerp(partial, fallO, fall), full = Mth.lerp(partial, fillO, fill);
            Vec3 f = wayO.lerp(way, partial).normalize(), r = new Vec3(-f.z, 0, f.x);
            boolean fp = FxAnchor.firstPerson(h);
            Vec3 left, right;
            if (fp) {
                Vec3 eye = h.getEyePosition(partial);
                left = eye.add(r.scale(-0.62)).add(0, 0.10, 0);
                right = eye.add(r.scale(0.62)).add(0, 0.10, 0);
                straps(d, h, partial, a, full, sp, gone);
            } else {
                left = hand(h, "hand_l", partial);
                right = hand(h, "hand_r", partial);
            }
            Vec3 span = right.subtract(left), mid = left.add(right).scale(0.5);
            double reach = Math.max(0.35, span.length() / 2);
            Vec3 s = span.lengthSqr() < 0.04 ? r : span.normalize();
            // 袋の立つ向き: 風に押されて後ろへ倒れ、曲がる側へ傾く
            Vec3 up = new Vec3(0, 1, 0).add(f.scale(-0.35 - 0.55 * Math.min(1.2, sp) + 0.25 * Mth.clamp(fl, -1, 1))).add(r.scale(ln * 0.9)).normalize();
            up = up.subtract(s.scale(up.dot(s))).normalize();
            if (!fp || gone > 0) bag(d, mid, s, up, reach, full, a, gone);
            Vec3 back = f.scale(-1).add(0, 0.25 * Mth.clamp(fl, -1, 1) - 0.10, 0);
            if (!fp) {
                for (int k = 0; k < 2; k++) {
                    cords(d, k == 0 ? left : right, back, r.scale(k == 0 ? -1 : 1), a + k * 9, sp, gone, 1);
                }
                // 足元で巻く小さな渦
                Vec3 foot = h.getPosition(partial).add(f.scale(-0.5 * Math.min(1, sp))).add(0, -0.05, 0);
                for (int k = 0; k < 2; k++) Kaze.crescent(d.at(foot.add(0, -0.12 * k, 0)).standOn(up).rotY(-a * 31 + k * 180), whirl.erode(0.10F + 0.9F * gone), 0.52F + 0.12F * k, 0.22F, -80, 80);
            }
            // 袋の両肩から引く風の筋
            float bright = Mth.clamp((sp - 0.35F) / 0.5F, 0, 1) * (1 - gone);
            if (bright > 0.02F && count > 3) {
                for (int k = 0; k < 2; k++) {
                    path.clear();
                    for (int i = count - 1; i >= 0; i--) {
                        Vec3 p = i + 1 < count ? trail[k][i].lerp(trail[k][i + 1], 1 - partial) : trail[k][i];
                        float q = i / (float) KEEP;
                        path.add(p.x, p.y, p.z, 0.075F * (1 - q) * bright + 0.004F, (1 - q) * bright);
                    }
                    d.ribbon(hair, path);
                }
            }
        }

        private Vec3 hand(Entity h, String bone, float partial) {
            FxAnchor.bone(h, bone).resolve(partial, pose);
            return pose.pos();
        }

        /** 口を両手で握った、弓なりの袋。u=胴まわり v=真ん中から手まで */
        private void bag(FxDraw d, Vec3 mid, Vec3 s, Vec3 up, double reach, float full, float a, float gone) {
            Vec3 n = s.cross(up);
            float bow = 0.62F + 0.62F * full, fat = 0.10F + 0.50F * full, out = (float) reach + 0.34F * full, rise = 0.5F * CoreCurve.out(gone);
            cloth.erode(gone < 0.02F ? 0 : 0.10F + 0.90F * CoreCurve.smooth(gone));
            for (int k = 0; k < 2; k++) {
                float side = k == 0 ? -1 : 1;
                d.at(mid).cloth(cloth, 48, 14, (u, v, o) -> {
                    float w = v * v * (3 - 2 * v) * 0.35F + v * 0.65F, phi = w * Mth.HALF_PI, ca = Mth.cos(phi), sa = Mth.sin(phi);
                    // 弧の中心線: 真ん中が一番高く、手元へ絞られる
                    float hx = side * (sa * out - (out - (float) reach) * w * w * w), hy = bow * (float) Math.pow(Math.max(0, ca), 0.72) + rise;
                    float puff = 1 + 0.05F * Mth.sin(a * 0.55F - v * 5 + side) + 0.03F * Mth.sin(a * 0.9F + v * 9), body = fat * puff * (float) Math.pow(Math.max(0, 1 - w * w), 0.62) + 0.045F;
                    // 口に寄る襞
                    float pleat = 1 + (0.05F + 0.24F * w * w) * (1 - 0.35F * full) * Mth.cos(u * 11 * Mth.TWO_PI) * (1 - 0.9F * CoreCurve.smooth((w - 0.93F) / 0.07F));
                    // 手の先で結び目が開く
                    if (v > 0.93F) body += (v - 0.93F) * 1.5F;
                    float an = u * Mth.TWO_PI, kr = body * pleat, cy = Mth.cos(an), cz = Mth.sin(an);
                    // 断面は弧に直角
                    float nx = side * sa * cy, ny = ca * cy;
                    // 腹は風を抱えて内へ凹み、その縁がはためく
                    float hollow = cy < 0 ? cy * cy * (0.25F + 0.75F * ca) : 0, hem = Math.max(0, 1 - Math.abs(cy + 0.25F) * 2.6F) * ca;
                    float px = hx + nx * kr, py = hy + ny * kr + hollow * fat * 1.15F, pz = cz * kr * 1.12F + (0.03F + 0.05F * hem) * Mth.sin(a * 0.95F + v * 9 + u * 6);
                    o.set((float) (s.x * px + up.x * py + n.x * pz), (float) (s.y * px + up.y * py + n.y * pz), (float) (s.z * px + up.z * py + n.z * pz));
                    // 八枚はぎの縫い目
                    float seam = (float) Math.pow(Math.abs(Mth.cos(u * 4 * Mth.TWO_PI)), 22);
                    float light = (float) (s.y * nx + up.y * ny + n.y * cz);
                    o.heat = Mth.clamp(0.90F + 0.26F * light + 0.9F * (pleat - 1) - 0.10F * w - 0.42F * seam - 0.46F * hollow, 0.34F, 1.22F);
                });
            }
        }

        /** 袋の口を結んだ朱の紐。二本が違う長さでなびく */
        private void cords(FxDraw d, Vec3 from, Vec3 back, Vec3 side, float a, float sp, float gone, float size) {
            for (int j = 0; j < 2; j++) {
                float len = (j == 0 ? 1.75F : 1.15F) * size * (0.62F + 0.5F * Math.min(1, sp)), wave = 0.11F * size;
                path.clear();
                for (int i = 0; i <= 14; i++) {
                    float q = i / 14F, sway = Mth.sin(a * (0.62F + 0.3F * sp) - q * 6.5F + j * 2) * wave * (0.25F + 1.6F * q), dip = -0.55F * q * q * len * (1 - Math.min(1, sp * 1.3F)) + Mth.cos(a * 0.5F - q * 5 + j) * wave * q;
                    Vec3 p = from.add(back.scale(q * len)).add(side.scale(sway + 0.10 * j * q)).add(0, dip, 0);
                    path.add(p.x, p.y, p.z, (0.052F - 0.014F * j) * size * (1 - 0.35F * q), 1);
                }
                d.ribbon(cord.erode(CoreCurve.smooth(gone)), path);
            }
        }

        /** 一人称: 握った口から先が、視界の両端で膨らむ */
        private void straps(FxDraw d, Entity h, float partial, float a, float full, float sp, float gone) {
            for (int k = 0; k < 2; k++) {
                float side = k == 0 ? -1 : 1;
                if (!FxAnchor.bone(h, k == 0 ? "hand_l" : "hand_r").resolve(partial, pose) || !pose.view) continue;
                Vec3 p = pose.pos();
                FxDraw v0 = d.anchor(pose);
                cloth.erode(gone < 0.02F ? 0 : 0.10F + 0.90F * CoreCurve.smooth(gone));
                v0.at(p).cloth(cloth, 20, 12, (u, v, o) -> {
                    // 手から外の上へ立ち上がり、画面の外で袋につながる
                    float w = 1 - v, cx = side * (0.06F + 0.46F * w + 0.46F * w * w), cy = 0.02F + 1.10F * w, cz = -0.02F + 0.16F * w, an = u * Mth.TWO_PI;
                    float kr = (0.030F + (0.08F + 0.32F * full) * (float) Math.pow(w, 1.35)) * (1 + (0.24F - 0.16F * w) * Mth.cos(u * 11 * Mth.TWO_PI)) * (1 + 0.05F * Mth.sin(a * 0.6F + w * 6)) + (v > 0.92F ? (v - 0.92F) * 0.7F : 0);
                    float ca = Mth.cos(an), sa = Mth.sin(an);
                    o.set(cx + ca * kr, cy + ca * kr * -0.30F * side, cz + sa * kr);
                    o.heat = Mth.clamp(0.86F + 0.20F * sa - 0.14F * side * ca + 0.16F * Mth.cos(u * 11 * Mth.TWO_PI), 0.42F, 1.2F);
                });
                cordsView(v0, p, side, a + k * 9, sp, gone);
            }
        }

        private void cordsView(FxDraw d, Vec3 from, float side, float a, float sp, float gone) {
            for (int j = 0; j < 2; j++) {
                path.clear();
                float len = 0.62F - 0.18F * j;
                for (int i = 0; i <= 12; i++) {
                    float q = i / 12F;
                    path.add(from.x + side * (0.03 + 0.34 * q * len) + 0.03 * Mth.sin(a * 0.8F - q * 6 + j * 2) * q, from.y - 0.10 * q - 0.20 * q * q * (1 - Math.min(1, sp)) + 0.035 * Mth.cos(a * 0.7F - q * 5 + j) * q, from.z + 0.62 * q * len, 0.016F * (1 - 0.3F * q), 1);
                }
                d.ribbon(cord.erode(CoreCurve.smooth(gone)), path);
            }
        }
    }

    // ------------------------------------------------------------ 風の形

    /** 地面に刷られる風紋。歪んだ三重の輪が、外へ行くほど細く開く */
    static void print(FxContext c, Vec3 foot, float radius, float power, int life) {
        FxGround ground = FxGround.around(c.level, foot, radius * 1.6F + 1);
        FxRamp sand = c.dustRamp(foot);
        FxRamp pale = FxRamp.stops(0F, FxRamp.mix(sand.at(0.2F), 0x1C2A1C, 0.35F), 0.4F, FxRamp.mix(sand.at(0.6F), 0xE8E4D0, 0.35F), 0.75F, 0xF1EEDF, 1F, 0xFFFFFF);
        FxStyle line = Kaze.brush(pale, 4, 0.7F, 0.02F).edge(0, 0.30F).edgeSoft(0.10F).lit(0.6F).soft(0.05F);
        // 木の根元や段差では、帯が引き伸ばされて破れるので投影に替える
        double lo = foot.y, hi = foot.y;
        for (int i = 0; i < 16; i++) {
            double h = ground.height(foot.x + Math.sin(i * 0.785) * radius * (i < 8 ? 0.7 : 1.4), foot.z + Math.cos(i * 0.785) * radius * (i < 8 ? 0.7 : 1.4));
            lo = Math.min(lo, h);
            hi = Math.max(hi, h);
        }
        if (hi - lo > 0.8) {
            FxStyle flat = FxStyle.brushRing(0.86F, 0.10F).ramp(pale).heat(1.1F).glow(0).bloom(0).lit(0.6F).alpha(power);
            c.draw(life, (d, t, age) -> {
                for (int i = 0; i < 3; i++) {
                    float q = CoreCurve.clamp((age - i * 2.4F) / (life - 5F));
                    if (q > 0) d.decal(flat.brush(1, 0).erode(0.10F + 0.90F * CoreCurve.smooth(q)), foot, radius * (0.28F + 1.25F * CoreCurve.out(q)), i * 110, 1.3F);
                }
            });
            return;
        }
        c.draw(life, (d, t, age) -> {
            for (int i = 0; i < 3; i++) {
                float q = age - i * 2.4F;
                if (q < 0) continue;
                float k = radius * (0.25F + 1.15F * CoreCurve.out(q / (life - 5F))), w = radius * (0.13F - 0.025F * i);
                d.groundRing(line.erode(0.22F + 0.16F * i + (0.62F - 0.16F * i) * CoreCurve.smooth(q / (life - 5F))).alpha(power), foot.add(0, 0.03, 0), k - w, k, 0.07F, ground);
            }
        });
    }

    /** 先の巻いた風。根元から伸び上がり、頂でぜんまいのように巻く。head/tail は見えている範囲 */
    private static void curl(FxDraw d, FxStyle s, Vec3 at, float yaw, float root, float height, float roll, float width, float head, float tail, float twist) {
        d.at(at).rotY(yaw).cloth(s, 44, 3, (u, v, o) -> {
            float x, y, q = 0.60F, side = (v - 0.5F) * width * (0.12F + 1.05F * Mth.sin(Mth.PI * Mth.clamp(0.08F + u * 0.88F, 0, 1)));
            if (u < q) {
                float k = u / q;
                x = root * (1 - 0.45F * Mth.sin(k * Mth.PI * 0.8F));
                y = height * (float) Math.pow(k, 1.1);
            } else {
                // 外へ倒れて巻き込む
                float k = (u - q) / (1 - q), an = k * 1.45F * Mth.TWO_PI, r = roll * (1 - 0.80F * k);
                x = root * (1 - 0.45F * Mth.sin(Mth.PI * 0.8F)) + roll - Mth.cos(an) * r;
                y = height + Mth.sin(an) * r;
            }
            float tw = twist * u, cs = Mth.cos(tw), sn = Mth.sin(tw);
            o.set(x * sn + side * cs, y, x * cs - side * sn);
            o.heat = 0.62F + 0.52F * u;
            o.erode = u > head || u < tail ? 1 : Math.max(0, 1 - (head - u) * 9) * 0.5F;
        });
    }

    /** 舞い上がり */
    private static void rise(FxContext c) {
        Vec3 at = c.pos;
        FxStyle stroke = Kaze.brush(SORA, 1.3F, 0.8F, -0.05F).edge(0.02F, 0.12F).heat(1.12F).lit(0.25F), skirt = Kaze.brush(c.dustRamp(at), 3, 0.8F, 0.05F).edge(0, 0.42F).lit(1);
        float yaw = c.rand(0, 360);
        boolean fp = c.entity() != null && FxAnchor.firstPerson(c.entity());
        c.draw(26, (d, t, age) -> {
            for (int i = 0; i < 12; i++) {
                float q = age - (i % 3) * 1.3F, tall = i % 3 == 0 ? 5.6F : i % 3 == 1 ? 3.9F : 2.5F, root = 0.95F + 0.28F * (i % 3);
                if (q < 0) continue;
                float head = 1.05F * CoreCurve.out(q / 9F), tail = CoreCurve.smooth((q - 9) / 13F);
                curl(d, stroke.erode(0.04F + 0.75F * CoreCurve.smooth((q - 11) / 12F)), at, yaw + i * 30 + q * 3.2F, fp ? root + 1.3F : root, tall * (0.75F + 0.25F * CoreCurve.out(q / 14F)), 0.62F - 0.12F * (i % 3), fp ? 0.13F : 0.30F, head, tail, 1.5F);
            }
            d.at(at).rotY(age * 24).lathe(skirt.erode(0.25F + 0.75F * t), 30, 5, (u, v, o) -> o.set(0.7F + (0.5F + 1.9F * CoreCurve.out(t)) * (1 - v), 0.05F + 0.9F * v * v * (1 - 0.6F * t), 1, 0.8F + 0.3F * v));
        });
        print(c, at, 2.7F, 1, 26);
        Kaze.parted(c, at, 1.9F, 54);
        Kaze.dust(c, c.dustRamp(at), 0.85F).alpha(0.62F, Curve.HOLD_FADE).at(at.add(0, 0.25, 0)).ring(0.9F, 0.4F).outward().speed(0.10F, 0.24F).lift(0.03F).burst(9);
        for (int i = 1; i <= 4; i++) c.emit("leaf_" + i).ramp(Kaze.leafy(c, at)).matte().at(at.add(0, 0.3, 0)).ring(0.8F, 0.4F).orbit(Kaze.UP, -9).upward(14).speed(0.24F, 0.62F).drag(0.93F).gravity(0.010F).turbulence(0.008F, 0.6F).life(30, 52).size(0.07F, 0.13F).tumble().randomStart().burst(4);
        c.debris(at.add(0, 0.1, 0), Kaze.UP, 0.5F, 0.26F, 6, 0.12F);
        c.draw(9, (d, t, age) -> d.warpRing(at.add(0, 0.8, 0), 3.6F, t, 0.25F, 1.0F * (1 - t)));
        FxScreen.shake(0.16F, 7, at, 10);
    }

    /** 袋の口から一息。下へ抜ける風と、宙に残る円相 */
    private static void puff(FxContext c) {
        Entity who = c.entity();
        // 吹いた本人の今の場所から。輪は少しだけ付いてきてから宙に残る
        Vec3 at = (who != null ? who.position() : c.pos).add(0, -0.2, 0), run = who == null ? Vec3.ZERO : who.position().subtract(who.xOld, who.yOld, who.zOld).multiply(1, 0, 1), way = c.dir.lengthSqr() < 1.0E-6 ? Kaze.UP : c.dir.normalize().add(0, 0.8, 0).normalize(), down = way.scale(-1);
        FxStyle ring = Kaze.ring(SORA, 5, 0.12F), jet = Kaze.brush(SORA, 2.6F, 1.0F, 0).scrollA(0, -0.15F).edge(0, 0.42F), stroke = Kaze.brush(SORA, 1.3F, 0.8F, -0.05F).edge(0.02F, 0.12F).heat(1.1F);
        float yaw = c.rand(0, 360);
        boolean fp = c.entity() != null && FxAnchor.firstPerson(c.entity());
        c.draw(13, (d, t, age) -> {
            float open = CoreCurve.out(t), er = CoreCurve.smooth((t - 0.35F) / 0.65F);
            Vec3 o = at.add(run.scale(3.2 * open));
            Kaze.torus(d.at(o.add(down.scale(1.4 * open))).standOn(way), ring.erode(0.05F + 0.95F * er), 0.50F + 1.45F * open, 0.17F * (1 - 0.5F * t), 36, 0.12F, age);
            Kaze.torus(d.at(o.add(down.scale(2.5 * open))).standOn(way), ring.erode(0.25F + 0.75F * er), 0.35F + 0.85F * open, 0.12F * (1 - 0.5F * t), 30, 0.14F, age + 4);
            if (!fp) d.at(o).face(down).rotZ(age * 15).cone(jet.erode(0.52F + 0.48F * er).alpha(0.8F), 0.22F, 0.62F, 2.6F * CoreCurve.out(age / 4F));
        });
        c.draw(18, (d, t, age) -> {
            if (fp) return;
            for (int i = 0; i < 6; i++) curl(d, stroke.erode(0.05F + 0.9F * CoreCurve.smooth((t - 0.4F) / 0.6F)), at.add(run.scale(3.2 * CoreCurve.out(t))).add(0, -2.4, 0), yaw + i * 60 + age * 4, 1.5F, 1.3F + 0.5F * (i % 2), 0.40F, 0.15F, 1.05F * CoreCurve.out(age / 7F), CoreCurve.smooth((age - 7) / 11F), 1.1F);
        });
        for (int i = 1; i <= 4; i++) c.emit("feather").ramp(FUKURO).matte().at(at).sphere(0.5F).dir(down, 50).speed(0.08F, 0.26F).lift(0.02F).gravity(0.008F).drag(0.90F).turbulence(0.010F, 0.6F).life(20, 36).size(0.06F, 0.11F).tumble().randomStart().burst(2);
        c.draw(7, (d, t, age) -> d.warpRing(at.add(0, -0.8, 0), 3.0F, t, 0.25F, 0.8F * (1 - t)));
        double y = Targets.groundY(c.level, at.x, at.y, at.z, 1, 7);
        if (!Double.isNaN(y)) print(c, new Vec3(at.x, y, at.z), 2.2F, 0.9F, 22);
        if (c.mine()) {
            FxScreen.shake(0.12F, 5, at, 6);
            FxScreen.speedLines(0.30F, 7, 0xF4F4EA);
            FxScreen.radialBlur(0.16F, 6);
        }
    }

    /** 着地。袋に残った風が四方へ逃げ、先の巻いた風が低く走る */
    private static void land(FxContext c) {
        Vec3 at = c.pos;
        float hard = c.param(0, 0), s = c.scale;
        FxStyle stroke = Kaze.brush(SORA, 1.3F, 0.8F, -0.05F).edge(0.02F, 0.12F).heat(1.1F).lit(0.25F);
        int n = 5 + Math.round(5 * hard);
        boolean fp = c.entity() != null && FxAnchor.firstPerson(c.entity());
        float yaw = c.rand(0, 360);
        c.draw(18, (d, t, age) -> {
            for (int i = 0; i < n; i++) {
                float k = (fp ? 1.9F : 0.5F) * s + 1.8F * s * CoreCurve.out(t);
                Vec3 p = at.add(Mth.sin((yaw + i * 360F / n) * Mth.DEG_TO_RAD) * k, 0.02, Mth.cos((yaw + i * 360F / n) * Mth.DEG_TO_RAD) * k);
                curl(d, stroke.erode(0.04F + 0.96F * CoreCurve.smooth((t - 0.35F) / 0.65F)), p, yaw + i * 360F / n, 0.25F, (0.45F + 0.5F * hard + 0.12F * (i % 2)) * s, (0.24F + 0.06F * (i % 3)) * s, (fp ? 0.09F : 0.20F) * s, 1.05F * CoreCurve.out(age / 6F), CoreCurve.smooth((age - 7) / 11F), 0.3F);
            }
        });
        print(c, at, 2.2F * s, 1, 28);
        Kaze.parted(c, at, 1.6F * s, 50);
        Kaze.dust(c, c.dustRamp(at), 0.75F * s).alpha(0.6F, Curve.HOLD_FADE).at(at.add(0, 0.2, 0)).ring(0.7F * s, 0.4F).outward().speed(0.12F, 0.20F + 0.14F * hard).burst(6 + Math.round(8 * hard));
        c.emit("leaf_2").ramp(Kaze.leafy(c, at)).matte().at(at.add(0, 0.2, 0)).ring(0.6F * s, 0.5F).outward().speed(0.10F, 0.32F).lift(0.10F).gravity(0.016F).drag(0.92F).turbulence(0.008F, 0.6F).life(22, 42).size(0.05F, 0.10F).tumble().randomStart().slide().burst(10 + Math.round(10 * hard));
        if (hard > 0.35F) {
            c.debris(at.add(0, 0.1, 0), Kaze.UP, 0.8F, 0.3F * hard, 8, 0.14F);
            c.draw(8, (d, t, age) -> d.warpRing(at.add(0, 0.6, 0), 4.5F * s, t, 0.22F, 1.1F * (1 - t)));
        }
        FxScreen.shake(0.10F + 0.25F * hard, 7, at, 10);
    }

    /** 途中でほどく: 袋が布きれに戻って風に散る */
    private static void fold(FxContext c) {
        for (int i = 1; i <= 4; i++) c.emit("feather").ramp(FUKURO).matte().at(c.pos.add(0, 1.2, 0)).sphere(0.7F).outward().speed(0.05F, 0.18F).lift(0.03F).gravity(0.006F).drag(0.92F).turbulence(0.010F, 0.6F).life(24, 44).size(0.07F, 0.13F).tumble().randomStart().burst(3);
        c.draw(8, (d, t, age) -> d.warpRing(c.pos.add(0, 1, 0), 2.4F, t, 0.25F, 0.7F * (1 - t)));
    }
}
