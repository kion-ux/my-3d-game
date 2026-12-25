package dev.kiso.ninkai.client.combat.clash;

import dev.kiso.ninkai.client.camera.CameraKick;
import dev.kiso.ninkai.client.fx.Curve;
import dev.kiso.ninkai.client.fx.FxContext;
import dev.kiso.ninkai.client.fx.FxPath;
import dev.kiso.ninkai.client.fx.FxRamp;
import dev.kiso.ninkai.client.fx.FxRegistry;
import dev.kiso.ninkai.client.fx.FxScreen;
import dev.kiso.ninkai.client.fx.FxStyle;
import dev.kiso.ninkai.client.fx.stage.Kage;
import dev.kiso.ninkai.client.fx.stage.Stage;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

/**
 * 決め手の絵。血は描かず、墨で散らす。決まった瞬間に墨が弾け、二人がゆっくりになる 0.3 秒は宙に漂い、
 * 動きが戻った瞬間にまた走り出して地に染みる。
 */
final class KimeFx {
    /** 朱の地に墨の影。次のこまで入れ替わる */
    private static final Kage SHU = Kage.of(0xB3200F, 0x0B0708, 0xFFE7C4, 1).flip(1);
    private static final FxRamp SUMI = FxRamp.stops(0F, 0x050406, 0.55F, 0x15121A, 0.85F, 0x332D38, 1F, 0x5A525E);
    private static final FxRamp KI = FxRamp.stops(0F, 0x8FA0B4, 0.3F, 0xD4DEE8, 0.7F, 0xFFFFFF, 1F, 0xFFFFFF);

    private KimeFx() {}

    static void register() {
        FxRegistry.register("clash/kage", KimeFx::kage);
        FxRegistry.register("clash/kime_ha", c -> ha(c, false));
        FxRegistry.register("clash/kime_tsuki", c -> ha(c, true));
        FxRegistry.register("clash/kime_te", KimeFx::te);
        FxRegistry.register("clash/kime_ji", KimeFx::ji);
        FxRegistry.register("clash/kime_ashi", KimeFx::ashi);
        FxRegistry.register("clash/kime_chiru", KimeFx::chiru);
    }

    static float ease(float t) {
        t = Mth.clamp(t, 0, 1);
        return t * t * (3 - 2 * t);
    }

    static float out(float t) {
        float k = 1 - Mth.clamp(t, 0, 1);
        return 1 - k * k * k;
    }

    /** この決め手の当人の画面か */
    static boolean ours(FxContext c) {
        Entity cam = Minecraft.getInstance().getCameraEntity();
        return cam != null && (cam == c.entity() || cam == c.targetEntity());
    }

    static boolean firstPerson(Entity e) {
        Minecraft mc = Minecraft.getInstance();
        return e != null && e == mc.getCameraEntity() && mc.options.getCameraType().isFirstPerson();
    }

    private static Vec3 side(Vec3 f) {
        return new Vec3(-f.z, 0, f.x);
    }

    private static void kage(FxContext c) {
        boolean near = firstPerson(c.entity()) || firstPerson(c.targetEntity());
        if (!ours(c) || near != c.param(0, 0) > 0) return;
        Stage.hush(3);
        Stage.kage(SHU, () -> c.pos);
    }

    /** ゆっくりになる間を織り込んだ、墨の進み。弾けて、漂って、また走る */
    private static float run(float age, float slow) {
        return 1.5F * (1 - (float) Math.exp(-age / 0.6F)) + 0.10F * Math.min(age, slow) + Math.max(0, age - slow);
    }

    /** 宙に漂う墨の滴。頭が丸く、尾が細い */
    private static void drops(FxContext c, Vec3 at, Vec3 way, float spread, int n, float power, float slow, float size) {
        Vec3 f = way.normalize(), r = Math.abs(f.y) > 0.95 ? new Vec3(1, 0, 0) : side(new Vec3(f.x, 0, f.z).normalize()), u = r.cross(f).scale(-1);
        FxStyle tail = FxStyle.strip().ramp(SUMI).glow(0).bloom(0).lit(0.25F).soft(0).heat(0.7F), head = FxStyle.sprite("ink_blot").ramp(SUMI).glow(0).bloom(0).lit(0.25F).soft(0);
        for (int i = 0; i < n; i++) {
            float a = c.rand(0, Mth.TWO_PI), w = spread * Mth.sqrt(c.rand(0, 1)), v = power * c.rand(0.35F, 1F) * (1 - 0.35F * w), s = size * c.rand(0.45F, 1F) * (i % 5 == 0 ? 1.7F : 1F);
            Vec3 vel = f.add(r.scale(Math.cos(a) * w)).add(u.scale(Math.sin(a) * w)).normalize().scale(v);
            float frame = c.rand(0, 1), rot = c.rand(0, 360), life = slow + c.rand(9, 17);
            FxPath p = new FxPath();
            c.draw((int) life, (d, t, age) -> {
                float k = run(age, slow), free = Math.max(0, age - slow), fade = 1 - ease((age - slow - 5) / Math.max(1, life - slow - 5));
                float back = 0.35F + 1.0F * Mth.clamp(free / 3F, 0, 1) + (float) Math.exp(-age / 0.8F);
                p.clear();
                for (int j = 0; j <= 4; j++) {
                    float q = Math.max(0, k - back * (1 - j / 4F)), g = Math.max(0, free - back * (1 - j / 4F));
                    Vec3 x = at.add(vel.scale(q)).add(0, -0.02 * g * g, 0);
                    p.add(x.x, x.y, x.z, s * (0.06F + 0.5F * j / 4F) * fade, 1);
                }
                d.ribbon(tail, p);
                Vec3 x = at.add(vel.scale(k)).add(0, -0.02 * free * free, 0);
                d.billboard(head.frameAt(frame), x, s * (0.9F + 0.1F * Mth.sin(age + rot)) * fade, rot);
            });
        }
    }

    /** 地に染みる墨 */
    private static void stain(FxContext c, Vec3 at, Vec3 f, int delay, float size) {
        for (int i = 0; i < 3; i++) {
            Vec3 p = at.add(f.scale(c.rand(-0.2F, 1.1F) * size)).add(side(f).scale(c.rand(-0.7F, 0.7F) * size));
            float s = c.rand(0.5F, 0.95F) * size, yaw = c.rand(0, 360), start = i * 0.07F;
            FxStyle ink = FxStyle.sprite("ink_splash_" + (1 + c.random.nextInt(5))).ramp(SUMI).glow(0).bloom(0).lit(0.6F);
            c.draw(delay + i, 90, (d, t, age) -> d.decal(ink.frameAt(0.35F + 0.6F * out(age / 6F)).alpha(0.86F).erode(ease((t - 0.55F - start) / 0.4F)), p, s, yaw, 0.7F));
        }
    }

    /** 刃: 白い一条が走り、その後を墨の一筆が追う */
    private static void ha(FxContext c, boolean thrust) {
        float power = c.param(0, 0.5F), lean = c.param(1, 0), slow = c.param(2, 0), s = c.scale;
        boolean big = power >= 1F, near = firstPerson(c.entity()) || firstPerson(c.targetEntity());
        Vec3 f = c.dir, at = c.pos;
        // 突きは体を貫く向き。lean 80 は真下へ
        Vec3 axis = thrust ? lean > 45 ? f.scale(0.35).add(0, -1, 0).normalize() : f : f;
        float reach = (big ? 1.7F : 0.8F) * s * (near ? 0.6F : 1F), hold = slow + (big ? 6 : 4);
        FxStyle white = FxStyle.strip().ramp(KI).heat(1.5F).glow(1).bloom(big ? 0.9F : 0.6F).soft(0).bias(0.9F);
        FxPath p = new FxPath();
        if (thrust) {
            c.draw((int) hold, (d, t, age) -> {
                float open = out((age + 0.5F) / 1.4F), thin = 1 - ease((age - slow) / Math.max(1, hold - slow));
                p.clear();
                for (int i = 0; i <= 10; i++) {
                    float k = i / 10F, e = 1 - Math.abs(k * 2 - 1);
                    Vec3 v = at.add(axis.scale((k * 1.25F - 0.55F) * reach * open));
                    p.add(v.x, v.y, v.z, 0.048F * s * thin * (0.05F + e * e), 1);
                }
                d.ribbon(white, p);
            });
        } else {
            c.draw((int) hold, (d, t, age) -> {
                ClashFx.line(p, at, lean, reach * out((age + 0.7F) / 1.5F), (big ? 0.075F : 0.045F) * s * (1 - ease((age - slow * 0.6F) / Math.max(1, hold - slow * 0.6F))));
                d.ribbon(white, p);
            });
            // 墨の縁取り。白い線の後ろに太く引かれ、かすれて消える
            FxStyle brush = FxStyle.strip().ramp(SUMI).heat(0.7F).glow(0).bloom(0).lit(0.2F).soft(0.05F);
            FxPath q = new FxPath();
            Vec3 b = at.add(f.scale(0.12));
            c.draw((int) hold + 5, (d, t, age) -> {
                ClashFx.line(q, b, lean, reach * 0.9F * out(age / 1.8F), (big ? 0.19F : 0.10F) * s * (1 - ease((age - slow) / Math.max(1, hold + 5 - slow))));
                d.ribbon(brush, q);
            });
        }
        if (big) {
            FxStyle star = FxStyle.sprite("blast_flash").ramp(KI).heat(1.2F).glow(0.8F).bloom(0.7F).soft(0).front();
            float rot = c.rand(0, 360);
            c.draw(3, (d, t, age) -> d.billboard(star.frameAt(0.25F + 0.75F * t), at, 0.5F * s * (near ? 0.5F : 1F), rot));
        }
        float ns = near ? 0.6F : 1F;
        Vec3 spray = thrust ? axis.scale(lean > 45 ? -1 : 1) : f.scale(0.6).add(side(f).scale(-Math.cos(Math.toRadians(lean)) * 0.9)).add(0, 0.35 + 0.6 * Math.sin(Math.toRadians(lean)), 0);
        drops(c, at, spray, thrust ? lean > 45 ? 0.75F : 0.32F : 0.62F, big ? 34 : 9, (big ? 0.34F : 0.2F) * s, slow, (big ? 0.085F : 0.05F) * s * ns);
        if (!big) return;
        // 動きが戻る瞬間: もう一度、墨がどっと走る
        int go = (int) slow;
        c.after(go, () -> {
            c.emit("ink_blot").ramp(SUMI).matte().at(at).dir(spray, 38).speed(0.15F, 0.5F).gravity(0.045F).drag(0.95F).life(10, 22).size(0.03F * s, 0.085F * s).randomStart().burst(18);
            c.emit("smoke_poof_small").ramp(SUMI).matte().at(at).dir(spray, 40).speed(0.05F, 0.16F).drag(0.86F).life(10, 18).size(0.12F * s * ns, 0.24F * s * ns).alpha(0.45F, Curve.HOLD_FADE).burst(6);
            if (ours(c)) {
                FxScreen.radialBlur(0.25F, 5);
                CameraKick.add(thrust ? 0.8F : 0.4F, thrust ? 0 : 1.6F, 1.0F);
            }
            FxScreen.shake(0.2F, 6, at, 12);
        });
        stain(c, new Vec3(at.x, c.targetEntity() == null ? at.y - 1 : c.targetEntity().getY(), at.z), f, go + 3, 0.75F * s);
        FxScreen.shake(0.22F, 4, at, 12);
    }

    /** 拳と蹴り: 気の輪が打った向きへ抜け、息と埃が散る */
    private static void te(FxContext c) {
        float power = c.param(0, 0.5F), lean = c.param(1, 0), slow = c.param(2, 0), s = c.scale;
        boolean big = power >= 1F, near = firstPerson(c.entity()) || firstPerson(c.targetEntity());
        Vec3 f = lean > 45 ? new Vec3(0, -1, 0) : c.dir, at = c.pos;
        float ns = near ? 0.6F : 1F;
        FxStyle star = FxStyle.sprite("blast_flash").ramp(ClashFx.CHI).heat(1.2F).glow(0.8F).bloom(0.6F).soft(0).front();
        float rot = c.rand(0, 360);
        c.draw(big ? 5 : 3, (d, t, age) -> d.billboard(star.frameAt(0.2F + 0.8F * t), at, (big ? 0.72F : 0.36F) * s * ns, rot));
        FxStyle ring = FxStyle.brushRing(0.84F, 0.11F).ramp(ClashFx.CHI).heat(1.1F).glow(0.6F).bloom(0.5F).soft(0);
        float start = c.rand(0, 1);
        for (int i = 0; i < (big ? 2 : 0); i++) {
            float far = 0.25F + 0.55F * i, wait = big ? slow * 0.9F : 0;
            c.draw(i, (int) (8 + wait), (d, t, age) -> {
                float k = big ? run(age, wait) / (run(8 + wait, wait)) : out(t);
                d.at(at.add(f.scale(far * k * 1.6))).face(f).quad(ring.brush(1, start + far).alpha(0.75F).erode(0.25F + 0.75F * ease(t * 1.5F - 0.3F)), (0.2F + 0.65F * k) * s * ns, (0.2F + 0.65F * k) * s * ns);
            });
        }
        c.emit("smoke_poof_small").ramp(FxRamp.WIND).matte().dir(f, 60).speed(0.04F, 0.14F).drag(0.84F).life(7, 13).size(0.10F * s * ns, 0.2F * s * ns).alpha(0.55F, Curve.HOLD_FADE).burst(big ? 9 : 4);
        if (big) {
            c.draw(7, (d, t, age) -> d.warpRing(at, 2.6F * s, t * 0.95F, 0.18F, 1.0F * (1 - t)));
            drops(c, at, lean > 45 ? new Vec3(c.dir.x, 0.5, c.dir.z) : f, 0.7F, 16, 0.26F * s, slow, 0.06F * s * ns);
            int go = (int) slow;
            c.after(go, () -> {
                c.emit("smoke_poof_b").ramp(c.dustRamp(at)).matte().at(at).dir(f, 24).speed(0.12F, 0.42F).drag(0.88F).life(12, 22).size(0.18F * s * ns, 0.4F * s * ns).alpha(0.7F, Curve.HOLD_FADE).rotation(0, 360).burst(10);
                if (ours(c)) {
                    FxScreen.radialBlur(0.35F, 6);
                    CameraKick.add(-1.4F, 0, 0.8F);
                }
                FxScreen.shake(0.32F, 8, at, 14);
            });
        } else if (ours(c)) CameraKick.add(0.5F, c.rand(-0.6F, 0.6F), 0.6F);
        FxScreen.shake(big ? 0.3F : 0.12F, 5, at, 12);
    }

    /** 地へ叩きつける: 土が輪になって走り、割れ目に墨がにじむ */
    private static void ji(FxContext c) {
        float power = c.param(0, 0.5F), s = Mth.clamp(c.scale, 0.8F, 1.8F) * (0.55F + 0.55F * power);
        Vec3 at = c.pos;
        FxRamp dust = c.dustRamp(at);
        c.emit("smoke_poof_b").ramp(dust).matte().at(at.add(0, 0.1, 0)).ring(0.35F * s, 0.25F).outward().speed(0.10F, 0.30F * s).lift(0.02F).drag(0.86F).life(14, 28).size(0.22F * s, 0.5F * s).alpha(0.8F, Curve.HOLD_FADE).rotation(0, 360).burst((int) (10 + 12 * power));
        c.debris(at.add(0, 0.15, 0), new Vec3(0, 1, 0), 60, 0.22F + 0.16F * power, (int) (4 + 12 * power), 0.10F * s);
        if (power > 0.7F) {
            FxStyle crack = FxStyle.sprite("rock_crack_" + (1 + c.random.nextInt(3))).ramp(FxRamp.INK).glow(0).bloom(0).lit(1).alpha(0.9F);
            float yaw = c.rand(0, 360);
            c.draw(110, (d, t, age) -> d.decal(crack.frameAt(Math.min(0.99F, age / 3F)).erode(ease((t - 0.7F) / 0.3F)), at, 1.5F * s, yaw, 0.7F));
            stain(c, at, c.dir, 1, 0.8F * s);
            drops(c, at.add(0, 0.15, 0), new Vec3(0, 1, 0), 0.95F, 22, 0.3F * s, power >= 1 ? 2 : 0, 0.06F * s);
            c.draw(8, (d, t, age) -> d.warpRing(at.add(0, 0.2, 0), 3.2F * s, t * 0.95F, 0.16F, 0.9F * (1 - t)));
            if (ours(c)) {
                FxScreen.radialBlur(0.3F, 6);
                CameraKick.add(2.4F, 0, c.rand(-1, 1));
            }
        }
        FxScreen.shake(0.16F + 0.34F * power, 9, at, 14);
    }

    private static void ashi(FxContext c) {
        float power = c.param(0, 0.5F);
        Vec3 at = c.pos;
        c.emit("smoke_poof_b").ramp(c.dustRamp(at)).matte().at(at.add(0, 0.08, 0)).dir(c.dir.scale(-1).add(0, 0.25, 0), 55).speed(0.05F, 0.2F).drag(0.86F).life(10, 20).size(0.14F, 0.18F + 0.2F * power).alpha(0.7F, Curve.HOLD_FADE).rotation(0, 360).burst((int) (4 + 6 * power));
        c.debris(at.add(0, 0.05, 0), c.dir.scale(-0.7).add(0, 0.8, 0), 40, 0.12F, (int) (6 * power), 0.05F);
    }

    /** 倒れた体が墨になって散る */
    private static void chiru(FxContext c) {
        Entity e = c.entity();
        if (e == null) return;
        c.emit("ink_blot").ramp(SUMI).matte().body(e).upward(50).speed(0.01F, 0.07F).gravity(-0.002F).drag(0.95F).life(10, 22).size(0.03F, 0.10F).randomStart().rate(6, 9);
        c.after(7, () -> {
            c.emit("smoke_poof_b").ramp(SUMI).matte().body(e).upward(70).speed(0.01F, 0.05F).drag(0.9F).life(12, 22).size(0.16F, 0.32F).alpha(0.6F, Curve.HOLD_FADE).rotation(0, 360).burst(9);
            c.emit("ink_blot").ramp(SUMI).matte().body(e).upward(60).speed(0.05F, 0.16F).gravity(0.02F).drag(0.94F).life(12, 24).size(0.03F, 0.09F).randomStart().burst(22);
        });
    }
}
