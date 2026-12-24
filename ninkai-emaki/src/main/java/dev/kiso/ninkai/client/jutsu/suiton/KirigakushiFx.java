package dev.kiso.ninkai.client.jutsu.suiton;

import dev.kiso.ninkai.client.fx.Curve;
import dev.kiso.ninkai.client.fx.FxAnchor;
import dev.kiso.ninkai.client.fx.FxCapture;
import dev.kiso.ninkai.client.fx.FxContext;
import dev.kiso.ninkai.client.fx.FxDraw;
import dev.kiso.ninkai.client.fx.FxGround;
import dev.kiso.ninkai.client.fx.FxRamp;
import dev.kiso.ninkai.client.fx.FxRegistry;
import dev.kiso.ninkai.client.fx.FxStyle;
import dev.kiso.ninkai.client.jutsu.BodyFx;
import dev.kiso.ninkai.client.jutsu.CoreCurve;
import dev.kiso.ninkai.client.sound.LoopSound;
import dev.kiso.ninkai.combat.Allies;
import dev.kiso.ninkai.combat.entity.JutsuZone;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * 霧隠れ。
 * 題: 絵巻の「すやり霞」。指のように丸く伸びた霞の帯が何段にもたなびき、奥の景色が墨の濃淡へ溶ける。霧の果てには松林の影が立つ。
 * 流れ: 足元から霧が湧いて走る(16) → 帯が端から端へするすると伸びる(12〜30) → 高さごとに逆向きに流れ続ける(〜200) → 帯が細くちぎれ、地を這って引く(36)
 * 見せ場: 三人称=重なる霞の帯の間に淡く透ける術者。一人称=白い奥行きの中、敵だけが墨の影で浮かぶ
 */
final class KirigakushiFx {
    /** 霞の帯: 半径・高さ・長さ・厚み・流れの速さ(度/tick)・絵・伸び始め */
    private record Band(float r, float y, float len, float h, float spin, int frame, float yaw, int delay) {}

    private static final Band[] BANDS = {
        new Band(5.2F, 0.5F, 8.0F, 1.7F, 0.22F, 0, 20, 6), new Band(6.0F, 2.6F, 7.0F, 1.5F, -0.18F, 1, 200, 10), new Band(5.6F, 1.2F, 7.0F, 1.6F, 0.20F, 2, 150, 9),
        new Band(8.6F, 1.1F, 12.0F, 2.3F, -0.13F, 1, 60, 10), new Band(9.0F, 3.4F, 11.0F, 2.0F, 0.11F, 2, 250, 14), new Band(8.8F, 0.6F, 11.0F, 2.2F, -0.12F, 0, 170, 12), new Band(9.4F, 2.4F, 10.0F, 2.0F, 0.12F, 0, 330, 13),
        new Band(12.4F, 0.9F, 16.0F, 3.0F, 0.08F, 2, 0, 14), new Band(12.8F, 3.2F, 15.0F, 2.7F, -0.07F, 0, 85, 18), new Band(12.6F, 1.6F, 16.0F, 3.0F, 0.08F, 1, 175, 15), new Band(13.0F, 4.4F, 13.0F, 2.4F, -0.07F, 2, 265, 20), new Band(12.2F, 0.4F, 15.0F, 2.8F, 0.08F, 0, 275, 16)
    };
    private static final FxRamp KASUMI = FxRamp.stops(0F, 0x4E6472, 0.30F, 0x6E8A9A, 0.60F, 0xB4C7CE, 0.85F, 0xE8EFEC, 1F, 0xFBFCF7);
    private static final FxRamp TSUTSUMI = FxRamp.stops(0F, 0x9FB2BA, 0.40F, 0xC3D0D3, 0.75F, 0xE6ECEA, 1F, 0xFBFCF9);
    /** 敵の影: 墨 */
    private static final FxRamp SUMI = FxRamp.stops(0F, 0x0A1018, 0.5F, 0x131E2A, 1F, 0x2C3E4E);

    /** 水墨の滲み */
    private static final FxRamp SUIBOKU = FxRamp.stops(0F, 0x46585F, 0.35F, 0x72868E, 0.65F, 0xA9BAC0, 1F, 0xE2EAEA);
    /** 霧の果ての松影 */
    private static final FxRamp MATSU = FxRamp.stops(0F, 0x070D12, 0.45F, 0x1B2A33, 1F, 0x4E626C);
    /** 松の立つ所: 角度・距離・丈・絵・現れる時 */
    private static final float[][] PINES = {{12, 11.5F, 7.6F, 0, 16}, {24, 13.0F, 6.2F, 1, 22}, {78, 12.4F, 7.0F, 2, 19}, {131, 11.8F, 7.8F, 1, 17}, {143, 13.2F, 6.0F, 0, 24}, {202, 12.2F, 7.2F, 2, 18}, {214, 13.4F, 6.4F, 0, 25}, {271, 12.0F, 7.4F, 0, 20}, {322, 12.8F, 6.8F, 1, 21}, {334, 11.6F, 5.8F, 2, 26}};

    private KirigakushiFx() {}

    static void register() {
        Kiri.init();
        FxRegistry.registerEntity("suiton/kirigakushi/mist", (JutsuZone e) -> new Mist(e));
        FxRegistry.register("suiton/kirigakushi/ambush", KirigakushiFx::ambush);
    }

    private static final class Mist extends BodyFx<JutsuZone> {
        private final FxStyle band = FxStyle.sprite("suyari").ramp(KASUMI).matte().glow(0).bloom(0).lit(0.85F).soft(0.5F).alpha(0.96F).edgeSoft(0.18F);
        private final FxStyle bank = FxStyle.tile("smoke", "smoke").scrollA(0.0008F, 0.0010F).scrollB(-0.0010F, 0.0006F).calm(0.88F).ramp(TSUTSUMI).matte().glow(0).bloom(0).lit(0.9F).soft(1.4F);
        private final FxStyle wash = FxStyle.tile("smoke", "smoke").scrollA(0.0006F, 0).scrollB(-0.0009F, 0.0004F).calm(0.45F).ramp(SUIBOKU).matte().glow(0).bloom(0).lit(0.85F).soft(1).edge(0, 0.2F).edgeSoft(0.5F);
        private final FxStyle pine = FxStyle.sprite("matsukage").ramp(MATSU).matte().glow(0).bloom(0).lit(0.8F).soft(0.6F).edgeSoft(0.12F);
        private FxGround ground;

        Mist(JutsuZone e) {
            super(e);
            LoopSound.follow(e, "suiton.kirigakushi.loop", 1.0F, () -> !e.ending()).fade(20, 30);
        }

        @Override
        protected void update() {
            Vec3 at = e.position();
            if (ground == null) ground = FxGround.around(c.level, at.add(0, 0.5, 0), 15);
            LivingEntity who = e.owner();
            if (age == 0) {
                // 足元から湧いて走る
                // 低い霧の堤が輪になって押し寄せ、その上へ柔らかな塊が巻き上がる
                for (int k = 0; k < 2; k++) {
                    c.emit(k == 0 ? "smoke_billow" : "smoke_steam").ramp(TSUTSUMI).matte().soft(1.2F).at(at.add(0, 0.5 + 0.5 * k, 0)).ring(0.9F, 0.4F).outward().speed(0.42F + 0.2F * k, 0.62F + 0.3F * k).drag(0.945F).lift(0.004F + 0.008F * k).life(26, 46).size(1.5F, 2.7F).sizeCurve(Curve.of(0, 0.25F, 0.25F, 0.9F, 1, 1.7F)).alpha(0.62F, Curve.PUFF).erode(Curve.of(0, 0, 0.45F, 0.12F, 1, 1)).rotation(-40, 40).after(k * 2).burst(22);
                }
                Mizu.drops(c, 0.035F).at(at.add(0, 0.6, 0)).ring(0.7F, 0.4F).upward(50).speed(0.08F, 0.22F).burst(16);
            }
            Entity cam = Minecraft.getInstance().getCameraEntity();
            Vec3 eye = Minecraft.getInstance().gameRenderer.getMainCamera().getPosition();
            boolean mine = who != null && cam != null && (cam == who || Allies.isAlly(who, cam));
            double off = Math.hypot(eye.x - at.x, eye.z - at.z);
            if (!e.ending() && off > e.radius() - 1 && off < 70) for (int i = 0; i < 4; i++) {
                // 外からは、縁で湧いては崩れる霧の塊が見える
                double b = c.rand(0, 6.28F), q = e.radius() * Math.sqrt(c.rand(0.25F, 1));
                Vec3 p = new Vec3(at.x + Math.cos(b) * q, 0, at.z + Math.sin(b) * q);
                p = new Vec3(p.x, ground.height(p.x, p.z) + c.rand(0.6F, 3.8F), p.z);
                if (p.distanceToSqr(eye) > 20) c.emit("smoke_steam").ramp(TSUTSUMI).matte().soft(1.6F).at(p).dir(new Vec3(-Math.sin(b), 0.10, Math.cos(b)), 25).speed(0.02F, 0.05F).drag(1).life(40, 64).size(2.4F, 4.4F).sizeCurve(Curve.of(0, 0.5F, 0.4F, 1, 1, 1.3F)).alpha(0.50F, Curve.PUFF).erode(Curve.of(0, 0.3F, 0.3F, 0, 0.6F, 0.1F, 1, 1)).rotation(-40, 40).burst(1);
            }
            if (e.ending()) return;
            if (who != null && e.contains(who.position().add(0, who.getBbHeight() * 0.5, 0)) && age > 5) Kiri.veil(who);
            double dx = eye.x - at.x, dz = eye.z - at.z, edge = Math.min(e.radius() - Math.sqrt(dx * dx + dz * dz), at.y + e.height() + 1 - eye.y);
            if (edge > 0) Kiri.hold(Mth.clamp((float) edge / 2.6F, 0, 1) * Mth.clamp(age / 12F, 0, 1), mine ? 24 : 6.5F);
            // 帯の間を埋める、低くゆっくりした霧。少なく大きく
            float r = e.radius();
            for (int i = 0; i < 2; i++) {
                double a = c.rand(0, 6.28F), q = r * Math.sqrt(c.rand(0.05F, 1)), x = at.x + Math.cos(a) * q, z = at.z + Math.sin(a) * q;
                Vec3 p = new Vec3(x, ground.height(x, z) + c.rand(0.3F, i == 0 ? 1.2F : 3.4F), z);
                if (p.distanceToSqr(eye) < 9) continue;
                c.emit("smoke_steam").ramp(KASUMI).matte().soft(1.2F).at(p).dir(new Vec3(-Math.sin(a), 0.03, Math.cos(a)), 20).speed(0.015F, 0.04F).drag(1).life(44, 70).size(1.7F, 2.9F).sizeCurve(Curve.of(0, 0.6F, 0.4F, 1, 1, 1.3F)).alpha(0.26F, Curve.PUFF).erode(Curve.of(0, 0.35F, 0.3F, 0, 0.6F, 0.1F, 1, 1)).rotation(-40, 40).burst(1);
            }
        }

        @Override
        public void render(FxDraw d, float partial) {
            if (ground == null) return;
            float a = age + partial, f = e.fade(partial);
            Vec3 at = e.at(partial), eye = Minecraft.getInstance().gameRenderer.getMainCamera().getPosition();
            for (int i = 0; i < BANDS.length; i++) {
                Band b = BANDS[i];
                float grow = CoreCurve.out((a - b.delay) / 26F);
                if (grow <= 0) continue;
                // 引き際は外の帯から順に細くちぎれる
                float gone = CoreCurve.smooth(f * 1.7F - 0.05F * i / 2F), span = b.len / b.r, mid = b.yaw * Mth.DEG_TO_RAD + a * b.spin * Mth.DEG_TO_RAD * 0.9F, thin = b.h * (1 - 0.55F * gone);
                for (int k = 0; k < 2; k++) {
                    int kk = k;
                    float r = b.r + k * 0.45F, shade = k == 0 ? 1.16F : 0.70F;
                    d.at(at).cloth(band.frame(b.frame).heat(shade).erode(gone), 26, 2, (u, v, o) -> {
                        float an = mid + (u - 0.5F) * span, rr = r + 0.35F * Mth.sin(an * 3 + a * 0.03F);
                        double x = Mth.cos(an) * rr, z = Mth.sin(an) * rr, y = ground.height(at.x + x, at.z + z) - at.y + b.y + (kk == 0 ? 0 : 0.22F) + 0.16F * Mth.sin(u * 5 + a * 0.045F + b.yaw) + (1 - v) * thin - 0.35F * gone;
                        o.set((float) x, (float) y, (float) z);
                        // 目の前に来るほど薄れ、横切る時はちぎれて道を空ける
                        double near = eye.distanceTo(at.add(x, y, z));
                        o.erode = Mth.clamp(1.15F - (float) (near - 1.6) / 2.8F, 0, 1);
                        // 斜めから見た帯は櫛の歯のような筋に潰れるので、霧へ溶かす
                        double ex = eye.x - at.x - x, ez = eye.z - at.z - z, flat = Math.max(0.01, Math.hypot(ex, ez));
                        o.alpha = CoreCurve.smooth(((float) near - 2.5F) / 6) * CoreCurve.smooth((float) (Math.abs(ex * Mth.cos(an) + ez * Mth.sin(an)) / flat - 0.30) / 0.38F) * (kk == 0 ? 1 - 0.55F * v * v : 0.45F * (1 - v));
                        // 片端から筆で引くように伸びる
                        if (grow < 1) o.erode = Math.max(o.erode, Mth.clamp((u - grow * 1.25F + 0.12F) * 6, 0, 1));
                    });
                }
            }
            // 外から見た霧の塊。低くうねる二重の丘。中へ入るほど薄れ、代わりに視界の霧が包む
            double ox = eye.x - at.x, oz = eye.z - at.z;
            float away = CoreCurve.smooth((float) (Math.max(Math.hypot(ox, oz) - e.radius() + 1, eye.y - at.y - e.height()) / 4));
            if (away > 0.01F) for (int i = 0; i < 3; i++) {
                int k = i;
                float swell = CoreCurve.out((a - 3 - 3 * i) / 26F), gone = CoreCurve.smooth(f * 1.5F - 0.1F * i), rr = (14.5F - 3.2F * i) * swell, tall = (2.0F + 1.2F * i) * CoreCurve.smooth(a / 22F) * (1 - 0.6F * gone);
                float drift = (i % 2 == 0 ? 0.0017F : -0.0022F) * a + i;
                d.at(at).cloth(bank.uvA(5 - i, 1.3F).uvB(7 - i, 1.7F).alpha(0.70F * away).erode(gone), 60, 12, (u, v, o) -> {
                    float an = u * Mth.TWO_PI + drift, lump = 1 + 0.10F * Mth.sin(an * 3 + k) + 0.07F * Mth.sin(an * 7 - k * 2 + a * 0.02F), c0 = (float) Math.pow(Math.max(0, Mth.cos(v * Mth.HALF_PI)), 0.62), s0 = Mth.sin(v * Mth.HALF_PI);
                    float ca = Mth.cos(an), sa = Mth.sin(an), x = rr * lump * c0 * ca, z = rr * lump * c0 * sa, y = tall * s0 * (1 + 0.28F * Mth.sin(an * 4 + k * 2 + v * 3) * Mth.sin(an * 2 + a * 0.015F)) - 0.3F;
                    o.set(x, y, z);
                    o.heat = 0.62F + 0.36F * s0;
                    // 輪郭に近いほど薄く。硬い縁を見せない
                    Vec3 see = eye.subtract(at.x + x, at.y + y, at.z + z).normalize(), up = new Vec3(ca * c0 * tall, s0 * rr, sa * c0 * tall).normalize();
                    o.alpha = CoreCurve.smooth((float) Math.abs(see.dot(up)) * 2.2F);
                });
            }
            // 墨の濃淡の層。大きな滲みが高さを変えながら、互いに逆へゆっくり流れる
            for (int i = 0; i < 3; i++) {
                float come = CoreCurve.smooth((a - 10 - 5 * i) / 24F) * (1 - CoreCurve.smooth(f * 1.4F)), rr = 7.2F + 2.9F * i, tall = 3.4F + 1.3F * i, spin = (i % 2 == 0 ? 1 : -1) * a * (0.0032F - 0.0006F * i) + i * 2;
                if (come <= 0) continue;
                int k = i;
                d.at(at).cloth(wash.uvA(3 + i, 1).uvB(5 + i, 1.6F).heat(1.15F - 0.22F * i), 56, 6, (u, v, o) -> {
                    float an = u * Mth.TWO_PI + spin, q = rr + 0.6F * Mth.sin(an * 2 + a * 0.012F + k), up = 1 - v;
                    double x = Mth.cos(an) * q, z = Mth.sin(an) * q;
                    float swell = 0.62F + 0.38F * Mth.sin(an * 3 + k * 2.1F) * Mth.sin(an + a * 0.01F);
                    o.set((float) x, (float) (ground.height(at.x + x, at.z + z) - at.y) - 0.2F + up * tall * swell, (float) z);
                    double near = Math.hypot(eye.x - at.x - x, eye.z - at.z - z);
                    o.alpha = come * (1 - away) * 0.55F * CoreCurve.smooth(v * 1.5F) * CoreCurve.smooth(((float) near - 2) / 5);
                });
            }
            for (float[] p : PINES) {
                float come = CoreCurve.smooth((a - p[4]) / 18F), gone = CoreCurve.smooth(f * 1.5F), an = p[0] * Mth.DEG_TO_RAD, breath = 0.10F * Mth.sin(a * 0.035F + p[0]);
                if (come <= 0) continue;
                double x = Mth.cos(an) * p[1], z = Mth.sin(an) * p[1];
                Vec3 foot = new Vec3(at.x + x, ground.height(at.x + x, at.z + z) - 0.1, at.z + z), to = eye.subtract(foot);
                double len = Math.max(0.01, Math.hypot(to.x, to.z)), sx = -to.z / len, sz = to.x / len;
                float w = p[2] * 0.42F, near = Mth.clamp(((float) len - 3) / 3, 0, 1);
                if (near <= 0) continue;
                d.at(foot).cloth(pine.frame((int) p[3]).erode(Mth.clamp(1 - come + 0.05F + breath + gone, 0, 1)).alpha(near), 6, 6, (u, v, o) -> {
                    float sway = 0.10F * Mth.sin(a * 0.05F + p[0]) * (1 - v) * (1 - v);
                    o.set((float) (sx * ((u - 0.5F) * 2 * w + sway)), (1 - v) * p[2], (float) (sz * ((u - 0.5F) * 2 * w + sway)));
                });
            }
            figures(d, partial, f);
        }

        /** 霧に紛れた術者と、術者だけに見える敵の影 */
        private void figures(FxDraw d, float partial, float f) {
            LivingEntity who = e.owner();
            if (who == null || f > 0) return;
            Entity cam = Minecraft.getInstance().getCameraEntity();
            if (age > 5 && e.contains(who.position().add(0, who.getBbHeight() * 0.5, 0)) && !FxAnchor.firstPerson(who)) {
                ghost(d, who, partial, g -> g.ramp(KASUMI).heat(1.15F).glow(0.02F).bloom(0).fresnel(0.6F, 0.35F).alpha(cam == who ? 0.62F : 0.38F));
            }
            if (cam == null || cam != who && !Allies.isAlly(who, cam) || !e.contains(cam.getEyePosition(partial))) return;
            float breath = 0.74F + 0.10F * Mth.sin((age + partial) * 0.16F);
            int left = 14;
            for (LivingEntity t : c.level.getEntitiesOfClass(LivingEntity.class, AABB.ofSize(e.position().add(0, 3, 0), 28, 10, 28))) {
                if (t == who || t == cam || t.isInvisible() || !e.contains(t.position().add(0, t.getBbHeight() * 0.5, 0)) || Allies.isAlly(who, t)) continue;
                if (left-- <= 0) break;
                ghost(d, t, partial, g -> g.ramp(SUMI).glow(0).bloom(0).fresnel(0.8F, 0.4F).alpha(breath).soft(0).bias(0.6F));
            }
        }

        private void ghost(FxDraw d, LivingEntity t, float partial, java.util.function.UnaryOperator<FxStyle> dye) {
            Kiri.capturing = true;
            try {
                FxCapture cap = FxCapture.entity(t, partial);
                if (!cap.isEmpty()) d.at(t.getPosition(partial)).captured(dye.apply(FxStyle.ghost(cap.texture)), cap);
            } finally {
                Kiri.capturing = false;
            }
        }
    }

    /** 霧討ち: 霧が一筋に割れ、白い刃の跡と飛沫だけが残る */
    private static void ambush(FxContext c) {
        FxStyle cut = Mizu.claws(3, 0.05F).edge(0.20F, 0), core = Mizu.lines(1.5F, 0.6F, -0.10F, 0).heat(1.8F).edge(0.25F, 0.2F);
        float roll = c.rand(-34, 34), s = c.scale;
        Vec3 dir = c.dir.lengthSqr() < 0.01 ? Mizu.UP : c.dir;
        c.draw(12, (d, t, age) -> {
            float open = CoreCurve.out((age + 1) / 3F), er = CoreCurve.smooth((age - 3) / 9F);
            for (int i = 0; i < 2; i++) {
                float w = i == 0 ? 0.10F : 0.34F;
                int k = i;
                d.at(c.pos).face(dir).rotZ(roll).cloth((i == 0 ? core : cut).erode(er), 22, 2, (u, v, o) -> {
                    float x = (u - 0.5F) * 3.6F * s * open, belly = Mth.sin(u * Mth.PI);
                    o.set(x, (k == 0 ? (v - 0.5F) * 2 * w : 0.05F + v * w) * belly * s, -0.5F * s * belly + 0.2F);
                });
            }
        });
        Mizu.drops(c, 0.05F).at(c.pos).sphere(0.25F * s).dir(dir, 40).speed(0.18F, 0.46F).burst(18);
        Mizu.haze(c, 0.8F * s).at(c.pos).sphere(0.4F).outward().speed(0.08F, 0.18F).burst(5);
    }
}
