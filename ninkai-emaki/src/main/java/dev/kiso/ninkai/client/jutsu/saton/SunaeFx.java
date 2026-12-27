package dev.kiso.ninkai.client.jutsu.saton;

import static dev.kiso.ninkai.jutsu.pack.saton.Sunae.*;

import dev.kiso.ninkai.client.fx.Curve;
import dev.kiso.ninkai.client.fx.FxAnchor;
import dev.kiso.ninkai.client.fx.FxCapture;
import dev.kiso.ninkai.client.fx.FxContext;
import dev.kiso.ninkai.client.fx.FxDraw;
import dev.kiso.ninkai.client.fx.FxGround;
import dev.kiso.ninkai.client.fx.FxPath;
import dev.kiso.ninkai.client.fx.FxRamp;
import dev.kiso.ninkai.client.fx.FxRegistry;
import dev.kiso.ninkai.client.fx.FxScreen;
import dev.kiso.ninkai.client.fx.FxStyle;
import dev.kiso.ninkai.client.fx.stage.Stage;
import dev.kiso.ninkai.client.jutsu.CoreCurve;
import dev.kiso.ninkai.jutsu.pack.saton.Sunae;
import dev.kiso.ninkai.sound.NkSounds;
import dev.kiso.ninkai.util.NkId;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.RenderLivingEvent;
import net.neoforged.neoforge.common.NeoForge;

/** 砂遁・砂絵 払いの見た目。時刻は Sunae（サーバー）と同じ数を読む。絵は一枚の布として地面に置き、線の順と風の順で点ごとに欠けさせる */
final class SunaeFx {
    private static final ResourceLocation[] E = {gara("tori"), gara("nami"), gara("hana"), gara("tsuki")};
    /** 五色: 青緑・朱・山吹・白・墨紫 */
    private static final FxRamp[] IRO = {
        FxRamp.stops(0F, 0x12363C, 0.4F, 0x2F7F88, 0.8F, 0x74C0C0, 1F, 0xD2F2EC), FxRamp.stops(0F, 0x5A1610, 0.4F, 0xCC4630, 0.8F, 0xF08A5E, 1F, 0xFFDCC0), FxRamp.stops(0F, 0x6E4408, 0.4F, 0xE9B23C, 0.8F, 0xFBD980, 1F, 0xFFF6D8),
        FxRamp.stops(0F, 0x9C8A68, 0.4F, 0xF0E2C4, 0.8F, 0xFBF4E2, 1F, 0xFFFFFF), FxRamp.stops(0F, 0x120A1C, 0.4F, 0x37284A, 0.8F, 0x6E5890, 1F, 0xC2B0DC)};
    /** 絵になっている者（番号 → 戻る時刻）。本人の姿は描かない */
    private static final Map<Integer, Long> EMAKI = new HashMap<>();
    private static final int M = 46;

    private SunaeFx() {}

    private static ResourceLocation gara(String n) {
        return NkId.of("textures/jutsu/saton/sunae_" + n + ".png");
    }

    static void register() {
        FxRegistry.register("saton/sunae/egaku", SunaeFx::egaku);
        FxRegistry.register("saton/sunae/haru", SunaeFx::haru);
        FxRegistry.register("saton/sunae/harau", SunaeFx::harau);
        NeoForge.EVENT_BUS.addListener(RenderLivingEvent.Pre.class, SunaeFx::kakusu);
    }

    private static void kakusu(RenderLivingEvent.Pre<?, ?> e) {
        if (EMAKI.isEmpty()) return;
        Long until = EMAKI.get(e.getEntity().getId());
        if (until == null) return;
        if (e.getEntity().level().getGameTime() >= until || !e.getEntity().isAlive()) EMAKI.remove(e.getEntity().getId());
        else e.setCanceled(true);
    }

    private static float smooth(float t) {
        return CoreCurve.smooth(t);
    }

    /** いま線が置かれている半径 */
    private static float hashi(float t) {
        float u = Mth.clamp((t - EGAKU) / (NURI - EGAKU), 0, 1);
        return (float) HIROSA * (1 - (float) Math.pow(u, 1 / 0.86));
    }

    /** 五つの筆（砂の落ち口）の向き。描くほど速く回る */
    private static float fude(int k, float t) {
        return Mth.TWO_PI * k / 5 + 0.085F * t + 0.0022F * t * t;
    }

    private static FxStyle kami(FxContext c) {
        return FxStyle.texture(E[Mth.clamp((int) c.param(0, 0), 0, 3)]).lit(0.85F).soft(0).glow(0).bloom(0).edgeSoft(0.12F);
    }

    // ------------------------------------------------------------ 描く

    private static void egaku(FxContext c) {
        Vec3 at = c.pos;
        FxGround g = FxGround.around(c.level, at, (float) HIROSA + 1);
        Vec3 f = c.dir.multiply(1, 0, 1).normalize();
        FxStyle e = kami(c);
        float[] take = new float[(M + 1) * (M + 1)], umare = new float[take.length];
        for (int j = 0; j <= M; j++) {
            for (int i = 0; i <= M; i++) {
                float x = (i / (float) M * 2 - 1) * (float) HIROSA, z = (j / (float) M * 2 - 1) * (float) HIROSA, r = Mth.sqrt(x * x + z * z);
                take[j * (M + 1) + i] = (float) (g.height(at.x + x, at.z + z) - at.y) + 0.035F;
                // 五本の筆が通った順。同じ輪の上でも、筆の向きだけ遅れて現れる
                float t = (float) Sunae.egaku(r), w = (float) Mth.atan2(z, x) - fude(0, t);
                umare[j * (M + 1) + i] = t - 2.2F + 3.4F * Mth.positiveModulo(-w / Mth.TWO_PI * 5, 1);
            }
        }
        c.draw(HARAU + 1, (d, t, age) -> d.at(at).cloth(e, M, M, (u, v, n) -> {
            int k = Math.round(v * M) * (M + 1) + Math.round(u * M);
            n.set((u * 2 - 1) * (float) HIROSA, take[k], (v * 2 - 1) * (float) HIROSA);
            n.erode = 1 - CoreCurve.clamp((age - umare[k]) / 1.6F);
        }));
        uzu(c, at, g);
        NkSounds.play(c.level, at.add(0, 1, 0), "saton.sunae.egaku", 3F, 1);
        // 最後の一粒
        Vec3 naka = new Vec3(at.x, g.height(at.x, at.z), at.z).add(f.scale(0.75));
        FxAnchor hand = c.bone("hand_r");
        c.after(TSUBU - 4, () -> c.emit("sand_grain").ramp(IRO[2]).glow(0.7F).bloom(0.6F).at(hand).speed(0, 0).gravity(0.055F).life(7, 7).size(0.055F).core().burst(1));
        c.after(TSUBU, () -> {
            NkSounds.play(c.level, naka, "saton.sunae.tsubu", 3F, 1);
            if (c.mine()) Stage.hush(HARAU - TSUBU - 1);
            FxStyle wa = FxStyle.ring(0.93F, 0.06F).ramp(IRO[3]).glow(0.75F).bloom(0.5F), ko = FxStyle.glow().ramp(IRO[2]).glow(1).bloom(0.6F);
            c.draw(9, (d, t, age) -> {
                d.decal(wa.alpha(0.75F * (1 - t)), at, 0.4F + ((float) HIROSA - 0.2F) * CoreCurve.out(t), 0, 2);
                d.billboard(ko.alpha(1 - t), naka.add(0, 0.12, 0), 0.32F * (1 - t), 0);
            });
        });
        // 止まった間、絵の上を細かい光がひと撫で
        c.after(TSUBU + 1, () -> c.emit("sand_grain").ramp(IRO[3]).glow(0.8F).bloom(0.6F).at(at.add(0, 0.12, 0)).ring(4.5F, 3.4F).upward(10).speed(0.004F, 0.014F).life(6, 10).size(0.02F, 0.045F).pickFrame().alpha(Curve.BELL).burst(46));
    }

    /** 頭上を巡る五色の砂と、そこから線の先へ落ちる五つの筋 */
    private static void uzu(FxContext c, Vec3 at, FxGround g) {
        FxStyle[] obi = new FxStyle[5], suji = new FxStyle[5];
        for (int k = 0; k < 5; k++) {
            obi[k] = FxStyle.tile("flow", "noise").uvA(3, 1).uvB(2, 1).scrollA(-0.10F, 0).warp(0.3F).ramp(IRO[k]).glow(0).bloom(0).lit(0.75F).soft(0.3F).edge(0.16F, 0.28F).edgeSoft(0.2F);
            suji[k] = FxStyle.tile("flow", "noise").uvA(2.5F, 1).uvB(1, 1).scrollA(-0.22F, 0).ramp(IRO[k]).glow(0).bloom(0).lit(0.8F).soft(0).edge(0.04F, 0.34F).edgeSoft(0.15F);
        }
        FxPath p = new FxPath();
        c.draw(NURI + 6, (d, t, age) -> {
            float on = CoreCurve.out(age / 6F), off = smooth((age - NURI + 3) / 8F), q = hashi(age);
            for (int k = 0; k < 5; k++) {
                float a = fude(k, age), high = 3.4F + 0.35F * Mth.sin(age * 0.23F + k * 1.7F), rr = Math.min(q, 5.2F) * 0.62F + 0.9F;
                // 帯: 筆の後ろへ長く引く
                p.clear();
                for (int i = 0; i <= 18; i++) {
                    float u = i / 18F, b = a - 1.15F * u, r = rr * (0.72F + 0.30F * u);
                    p.add(at.x + Mth.cos(b) * r, at.y + Mth.lerp(on, 0.6F, high) + 0.45F * u, at.z + Mth.sin(b) * r, 0.36F * on * Math.min(1, 0.35F + Math.min(i, 18 - i) / 6F), 1);
                }
                d.ribbon(obi[k].erode(off), p);
                if (age < EGAKU || off > 0.6F) continue;
                // 落ちる砂: 帯の先から線の先へ
                double x = at.x + Mth.cos(a) * q, z = at.z + Mth.sin(a) * q, y = g.height(x, z);
                p.clear();
                for (int i = 0; i <= 12; i++) {
                    float u = i / 12F, r = Mth.lerp(u, rr * 0.72F, q), b = a + 0.12F * (1 - u);
                    p.add(at.x + Mth.cos(b) * r, Mth.lerp(u * u, at.y + high, y + 0.04), at.z + Mth.sin(b) * r, 0.15F - 0.06F * u, 1);
                }
                d.ribbon(suji[k].erode(0.15F + off), p);
            }
        });
        c.every(NURI + 2, t -> {
            if (t < EGAKU) return;
            float q = hashi(t);
            for (int k = 0; k < 5; k++) {
                float a = fude(k, t);
                double x = at.x + Mth.cos(a) * q, z = at.z + Mth.sin(a) * q;
                c.emit("sand_grain").ramp(IRO[k]).lit(0.8F).at(new Vec3(x, g.height(x, z) + 0.05, z)).sphere(0.12F).upward(46).speed(0.03F, 0.11F).gravity(0.02F).life(6, 12).size(0.025F, 0.06F).pickFrame().burst(3);
            }
        });
        for (int k = 0; k < 5; k++) c.emit("sand_grain").ramp(IRO[k]).lit(0.8F).at(c.bone(k % 2 == 0 ? "hand_r" : "hand_l")).sphere(0.1F).upward(60).speed(0.03F, 0.12F).gravity(0.012F).life(8, 14).size(0.02F, 0.05F).pickFrame().rate(1.2F, NURI - 4);
        for (int k = 0; k < 5; k++) c.emit("sand_grain").ramp(IRO[k]).lit(0.8F).at(at.add(0, 0.3, 0)).ring(2.2F, 1.8F).upward(20).speed(0.12F, 0.30F).orbit(9).life(8, 14).size(0.03F, 0.08F).streak(1.4F).pickFrame().burst(22);
    }

    // ------------------------------------------------------------ 張り付く

    /** 平たい絵になる。param: 残り tick、絵の中心 */
    private static void haru(FxContext c) {
        Entity e = c.entity();
        if (!(e instanceof LivingEntity who) || who.getBbHeight() > 4.2F) return;
        float stay = c.param(0, 20);
        Vec3 at = who.position(), mid = new Vec3(c.param(1, 0), c.param(2, 0), c.param(3, 0));
        FxCapture cap = FxCapture.entity(who, 1);
        if (cap.isEmpty() || cap.texture == null) return;
        // 払いの風が届くまで。向きは払う時に決まるので、ここでは長めに持ち、harau が短くする
        EMAKI.put(who.getId(), c.level.getGameTime() + Math.round(stay) + 1);
        NkSounds.play(c.level, at, "saton.sunae.haru", 2F, 1);
        FxStyle hada = FxStyle.texture(cap.texture).lit(1).glow(0).bloom(0).soft(0).solid(true), fuchi = FxStyle.ghost(cap.texture).ramp(FxRamp.stops(0F, 0xE8DAB8, 1F, 0xFFF8E6)).glow(0).bloom(0).lit(1).soft(0);
        float yaw = who.yBodyRot, tall = who.getBbHeight();
        FxGround g = FxGround.around(c.level, at, 3);
        double y = g.height(at.x, at.z);
        c.draw(Math.round(stay) + 8, (d, t, age) -> {
            if (!EMAKI.containsKey(who.getId())) return;
            float k = CoreCurve.back(age / 4F), thin = Mth.lerp(CoreCurve.out(age / 3F), 1, 0.035F);
            for (int pass = 0; pass < 2; pass++) {
                float s = pass == 0 ? 1.09F : 1;
                d.at(new Vec3(at.x, y + 0.05 + 0.03 * pass, at.z)).rotY(-yaw).rotX(-90 * Math.min(k, 1.06F)).move(0, -tall * 0.5F * Math.min(k, 1) * s, 0).scale(s, s, thin).rotY(yaw);
                d.captured(pass == 0 ? fuchi : hada, cap);
            }
        });
        for (int k = 0; k < 5; k++) c.emit("sand_grain").ramp(IRO[k]).lit(0.8F).at(at.add(0, 0.15, 0)).ring(tall * 0.4F, 0.3F).outward().lift(0.05F).speed(0.06F, 0.2F).gravity(0.02F).life(8, 14).size(0.03F, 0.07F).pickFrame().burst(7);
    }

    // ------------------------------------------------------------ 払う

    private static void harau(FxContext c) {
        Vec3 at = c.pos, f = c.dir.multiply(1, 0, 1).normalize(), r = new Vec3(-f.z, 0, f.x);
        FxGround g = FxGround.around(c.level, at, (float) HIROSA + 1);
        FxStyle e = kami(c);
        NkSounds.play(c.level, at.add(f.scale(3)), "saton.sunae.harau", 5F, 1);
        FxScreen.shake(0.45F, 10, at, 40);
        if (c.mine()) FxScreen.radialBlur(0.16F, 6);
        // 絵の者たちは、風が届いた瞬間に元の姿で飛ばされる
        long now = c.level.getGameTime();
        for (Map.Entry<Integer, Long> q : EMAKI.entrySet()) {
            Entity w = c.level.getEntity(q.getKey());
            if (w == null || w.position().distanceTo(at) > HIROSA + 2) continue;
            double s = w.position().subtract(at).dot(f);
            int in = Math.max(0, (int) Math.floor((s + HIROSA) / KAZE));
            q.setValue(now + in);
            Vec3 p = w.position().add(0, 0.5, 0);
            c.after(in, () -> {
                for (int k = 0; k < 5; k++) c.emit("sand_grain").ramp(IRO[k]).lit(0.8F).at(p).sphere(0.6F).dir(f.add(0, 0.7, 0), 40).speed(0.2F, 0.6F).gravity(0.02F).drag(0.95F).life(12, 24).size(0.04F, 0.10F).streak(1.2F).pickFrame().burst(14);
            });
        }
        float[] take = new float[(M + 1) * (M + 1)];
        for (int j = 0; j <= M; j++) for (int i = 0; i <= M; i++) take[j * (M + 1) + i] = (float) (g.height(at.x + (i / (float) M * 2 - 1) * HIROSA, at.z + (j / (float) M * 2 - 1) * HIROSA) - at.y) + 0.035F;
        // 絵が、風の来た端からめくれ上がり、色のまま千切れていく
        c.draw(20, (d, t, age) -> d.at(at).cloth(e, M, M, (u, v, n) -> {
            int k = Math.round(v * M) * (M + 1) + Math.round(u * M);
            float x = (u * 2 - 1) * (float) HIROSA, z = (v * 2 - 1) * (float) HIROSA, s = (float) (x * f.x + z * f.z), side = (float) (x * r.x + z * r.z);
            float w = (-(float) HIROSA + age * (float) KAZE - s) / (float) KAZE, h = SunaNami.hash(k);
            if (w <= 0) {
                n.set(x, take[k], z);
                return;
            }
            float go = 0.42F * (float) Math.pow(w, 1.7), up = 2.6F * smooth(w / 6.5F) * (0.8F + 0.35F * Mth.sin(side * 0.9F + w * 0.6F)) + 0.10F * h * w, cur = 0.5F * Mth.sin(s * 0.8F - w * 0.7F) * smooth(w / 4F);
            n.set(x + (float) f.x * go + (float) r.x * cur, take[k] + up, z + (float) f.z * go + (float) r.z * cur);
            n.erode = CoreCurve.clamp((w - 1.2F - 1.6F * h) / 6.5F);
        }));
        // 五色の帯が束になって駆ける
        FxStyle[] obi = new FxStyle[5];
        for (int k = 0; k < 5; k++) obi[k] = FxStyle.tile("flow", "noise").uvA(4, 1).uvB(2, 1).scrollA(-0.20F, 0).warp(0.45F).ramp(IRO[k]).glow(0).bloom(0).lit(0.8F).soft(0.5F).edge(0.22F, 0.34F).edgeSoft(0.22F);
        FxPath p = new FxPath();
        c.draw(22, (d, t, age) -> {
            for (int k = 0; k < 10; k++) {
                float h = SunaNami.hash(k + 5), head = (age - 0.4F * (k % 5)) * (float) KAZE * (0.82F + 0.2F * h), len = 8 + 5 * h, lane = (k - 4.5F) * 1.45F;
                float er = smooth((age - 7 - 3 * h) / 11F);
                if (head <= 0 || er >= 1) continue;
                head = Math.min(head, 27) ;
                p.clear();
                for (int i = 0; i <= 22; i++) {
                    float u = i / 22F, s = head - len * u;
                    if (s < 0) break;
                    float open = s / 26F, tw = s * 0.42F + k * 1.3F - age * 0.25F;
                    double y = 0.5 + 3.8 * open * open + (0.7 + 1.5 * open) * (1 + Math.sin(tw)) + 0.8 * h;
                    Vec3 q = at.add(f.scale(s - HIROSA)).add(r.scale(lane * (0.75 + 0.75 * open) + (0.7 + open) * Math.cos(tw)));
                    p.add(q.x, q.y + y, q.z, (0.55F + 0.9F * open) * Math.min(1, 0.2F + Math.min(i, 22 - i) / 6F), 1);
                }
                if (p.size() > 2) d.ribbon(obi[k % 5].erode(0.08F + er), p);
            }
        });
        c.every(9, t -> {
            double s = -HIROSA + (t + 0.5) * KAZE;
            for (int k = 0; k < 5; k++) {
                double half = Math.sqrt(Math.max(4, HIROSA * HIROSA - s * s));
                for (int i = 0; i < 2; i++) {
                    Vec3 q = at.add(f.scale(s)).add(r.scale(c.rand(-1, 1) * half));
                    q = new Vec3(q.x, g.height(q.x, q.z) + 0.2, q.z);
                    c.emit("sand_grain").ramp(IRO[k]).lit(0.8F).at(q).sphere(0.9F).dir(f.add(0, 0.42, 0), 26).speed(0.35F, 0.95F).gravity(0.016F).drag(0.95F).turbulence(0.02F, 0.4F).life(16, 34).size(0.04F, 0.12F).streak(1.0F).pickFrame().burst(8);
                    c.emit("smoke_sand").ramp(IRO[k]).matte().at(q.add(0, 0.4, 0)).sphere(0.7F).dir(f.add(0, 0.35, 0), 24).speed(0.45F, 1.05F).drag(0.93F).turbulence(0.012F, 0.4F).life(9, 20).size(0.28F, 0.70F).sizeCurve(Curve.POP).alpha(0.55F, Curve.HOLD_FADE).erode(Curve.of(0, 0.10F, 0.3F, 0.35F, 1, 1)).burst(1);
                    c.emit("sand_grain").ramp(IRO[k]).lit(0.85F).at(q.add(0, 0.3, 0)).sphere(0.8F).dir(f.add(0, 0.30, 0), 18).speed(0.55F, 1.35F).drag(0.94F).turbulence(0.02F, 0.5F).gravity(0.006F).life(12, 26).size(0.05F, 0.14F).streak(1.6F).pickFrame().alpha(Curve.HOLD_FADE).burst(7);
                }
            }
        });
        // あとに、行き場のない五色の粒がゆっくり降る
        for (int k = 0; k < 5; k++) c.emit("sand_grain").ramp(IRO[k]).lit(0.85F).at(at.add(f.scale(8)).add(0, 5, 0)).box(8, 2, 8).upward(180).speed(0.01F, 0.05F).gravity(0.006F).drag(0.97F).turbulence(0.006F, 0.3F).life(24, 44).size(0.03F, 0.07F).pickFrame().alpha(Curve.HOLD_FADE).after(8).rate(3, 12);
        FxStyle wa = FxStyle.tile("noise", "flow").uvA(5, 1).ramp(IRO[3]).glow(0.2F).bloom(0).lit(0.6F).soft(0.4F).edge(0.2F, 0.4F);
        c.draw(8, (d, t, age) -> d.at(at.add(0, 0.9, 0)).face(f).slash(wa.alpha(0.8F * (1 - t)).erode(t * t), 1.2F + 5 * t, 2.2F + 7 * t, 80, -80));
    }
}
