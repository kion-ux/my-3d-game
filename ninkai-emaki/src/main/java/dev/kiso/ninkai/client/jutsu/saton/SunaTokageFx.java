package dev.kiso.ninkai.client.jutsu.saton;

import static dev.kiso.ninkai.jutsu.pack.saton.SunaTokage.*;

import dev.kiso.ninkai.client.fx.Curve;
import dev.kiso.ninkai.client.fx.FxAnchor;
import dev.kiso.ninkai.client.fx.FxCapture;
import dev.kiso.ninkai.client.fx.FxContext;
import dev.kiso.ninkai.client.fx.FxGround;
import dev.kiso.ninkai.client.fx.FxModel;
import dev.kiso.ninkai.client.fx.FxPath;
import dev.kiso.ninkai.client.fx.FxRamp;
import dev.kiso.ninkai.client.fx.FxRegistry;
import dev.kiso.ninkai.client.fx.FxStyle;
import dev.kiso.ninkai.client.jutsu.CoreCurve;
import dev.kiso.ninkai.sound.NkSounds;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.RenderLivingEvent;
import net.neoforged.neoforge.common.NeoForge;

/** 砂遁・砂蜥蜴の見た目。時刻は SunaTokage（サーバー）と同じ数を読む。蜥蜴は術者の居場所に付いて走り、尾は置いていかれる */
final class SunaTokageFx {
    static final FxRamp SUNA = FxRamp.stops(0F, 0x3E2814, 0.3F, 0x8E6A3C, 0.6F, 0xD0A868, 0.85F, 0xF2D8A0, 1F, 0xFFF6DC);
    /** 蜥蜴になっている者（番号 → 戻る時刻） */
    private static final Map<Integer, Long> TOKAGE = new HashMap<>();
    private static boolean utsushi;

    private SunaTokageFx() {}

    static void register() {
        FxRegistry.register("saton/suna_tokage/hashiru", SunaTokageFx::hashiru);
        FxRegistry.register("saton/suna_tokage/shippo", SunaTokageFx::shippo);
        FxRegistry.register("saton/suna_tokage/wa", SunaTokageFx::wa);
        NeoForge.EVENT_BUS.addListener(RenderLivingEvent.Pre.class, SunaTokageFx::kakusu);
    }

    private static void kakusu(RenderLivingEvent.Pre<?, ?> e) {
        if (TOKAGE.isEmpty() || utsushi) return;
        Long until = TOKAGE.get(e.getEntity().getId());
        if (until == null) return;
        long now = e.getEntity().level().getGameTime();
        if (now >= until || until - now > 40) TOKAGE.remove(e.getEntity().getId());
        else e.setCanceled(true);
    }

    private static float smooth(float t) {
        return CoreCurve.smooth(t);
    }

    private static FxCapture utsusu(LivingEntity who) {
        utsushi = true;
        try {
            return FxCapture.entity(who, 1);
        } finally {
            utsushi = false;
        }
    }

    // ------------------------------------------------------------ 崩れる・走る・戻る

    private static void hashiru(FxContext c) {
        if (!(c.entity() instanceof LivingEntity me)) return;
        Vec3 at = c.pos, f = c.dir.multiply(1, 0, 1).normalize();
        boolean fp = FxAnchor.firstPerson(me);
        float tall = me.getBbHeight();
        NkSounds.play(c.level, at.add(0, 0.8, 0), "saton.tokage.kuzureru", 2F, 1);
        // 崩れる: 体の上から砂になって落ちる。人の色のまま、縁だけが砂
        FxCapture cap = utsusu(me);
        TOKAGE.put(me.getId(), c.level.getGameTime() + MODORU + 4);
        if (!fp && !cap.isEmpty() && cap.texture != null) {
            FxStyle hito = FxStyle.texture(cap.texture).lit(1).glow(0).bloom(0).soft(0), suna = FxStyle.ghost(cap.texture).ramp(SUNA).glow(0).bloom(0).lit(1).soft(0);
            float yaw = me.yBodyRot;
            Vec3 p = me.position();
            c.draw(HASHIRU + 4, (d, t, age) -> {
                float k = age / 5.5F, sink = smooth(k);
                for (int pass = 0; pass < 2; pass++) {
                    float lag = pass == 0 ? 0 : 0.20F;
                    d.at(p.add(f.scale(0.35 * sink))).rotY(-yaw).scale(1 + 0.35F * sink, Math.max(0.05F, 1 - 0.75F * sink), 1 + 0.35F * sink).rotY(yaw);
                    d.captured(pass == 0 ? suna : hito, cap, (x, y, z) -> CoreCurve.clamp((k * 1.35F + lag - (1 - y / tall)) * 2.4F));
                }
            });
        }
        c.emit("sand_grain").ramp(SUNA).lit(0.8F).at(at.add(0, tall * 0.55, 0)).box(0.32F, tall * 0.42F, 0.32F).dir(f.add(0, -0.4, 0), 40).speed(0.03F, 0.14F).gravity(0.04F).bounce(0.25F).life(8, 18).size(0.03F, 0.08F).pickFrame().burst(80);
        c.emit("smoke_sand").ramp(SUNA).matte().at(at.add(0, 0.25, 0)).ring(0.7F, 0.5F).outward().speed(0.05F, 0.13F).drag(0.9F).life(12, 20).size(0.35F, 0.8F).sizeCurve(Curve.POP).alpha(0.5F, Curve.HOLD_FADE).erode(Curve.of(0, 0, 0.3F, 0.1F, 1, 1)).burst(7);
        // 蜥蜴: 本人の居場所を追う。壁では頭を上へ向ける
        FxModel mo = new FxModel("jutsu/suna_tokage").wind(0);
        Vec3[] was = {me.position(), f, new Vec3(0, 1, 0)};
        c.draw(HASHIRU - 1, NAGASA + 5, (d, t, age) -> {
            Vec3 p = me.getPosition(d.partial()), v = p.subtract(was[0]);
            if (v.lengthSqr() > 0.0016) {
                Vec3 to = v.normalize();
                boolean wall = to.y > 0.8;
                was[1] = was[1].lerp(to, 0.35).normalize();
                was[2] = was[2].lerp(wall ? f.scale(-1) : new Vec3(0, 1, 0), 0.35).normalize();
                was[0] = p;
            }
            float on = CoreCurve.back(age / 3F), off = smooth((age - NAGASA - 0.5F) / 3.5F);
            Vec3 n = was[1], u = was[2];
            // 蜥蜴の頭は原点より前。背を壁や地面の外へ向ける
            Vec3 o = p.add(u.y > 0.6 ? new Vec3(0, 0.03, 0) : f.scale(me.getBbWidth() * 0.5));
            float pitch = (float) Math.toDegrees(Math.asin(Mth.clamp(n.y, -1, 1))), yaw = (float) Math.toDegrees(Mth.atan2(f.x, f.z));
            mo.play("suna_tokage/hashiru", 1.15F);
            d.at(o).rotY(yaw).rotX(-pitch).scale(0.35F + 0.65F * on, (0.35F + 0.65F * on) * (1 - 0.6F * off), 0.35F + 0.65F * on);
            FxStyle s = mo.skin(SUNA).heat(1.32F).lit(1).glow(0).bloom(0).soft(0).edge(0.02F, 0.30F).edgeSoft(0.15F).erode(Math.max(1 - on, off));
            mo.draw(d, 0.86F, s);
        });
        // 走った跡: 足もとから左右へ切れ上がる砂と、地面に残るくねり
        c.every(MODORU, t -> {
            if (t < HASHIRU) return;
            Vec3 p = me.position(), r = new Vec3(-f.z, 0, f.x);
            boolean wall = me.getDeltaMovement().y > 0.4 || p.y - me.yo > 0.4;
            Vec3 up = wall ? f.scale(-1) : new Vec3(0, 1, 0), go = wall ? new Vec3(0, 1, 0) : f;
            for (int s = -1; s <= 1; s += 2) c.emit("sand_grain").ramp(SUNA).lit(0.8F).at(p.add(up.scale(0.12)).add(r.scale(0.35 * s))).sphere(0.12F).dir(go.scale(-0.7).add(up.scale(0.55)).add(r.scale(0.9 * s)), 18).speed(0.12F, 0.30F).gravity(0.035F).bounce(0.3F).life(8, 15).size(0.03F, 0.07F).streak(1.1F).pickFrame().burst(7);
            c.emit("smoke_sand").ramp(SUNA).matte().at(p.add(up.scale(0.2))).sphere(0.2F).dir(up, 40).speed(0.03F, 0.08F).drag(0.92F).life(10, 18).size(0.25F, 0.6F).sizeCurve(Curve.POP).alpha(0.45F, Curve.HOLD_FADE).erode(Curve.of(0, 0, 0.3F, 0.1F, 1, 1)).burst(1);
        });
        FxPath sen = new FxPath();
        java.util.List<Vec3> trail = new java.util.ArrayList<>();
        FxGround g = FxGround.around(c.level, at.add(f.scale(4)), 7);
        c.every(MODORU + 2, t -> {
            if (t >= HASHIRU - 1) trail.add(me.position());
        });
        FxStyle mizo = FxStyle.tile("noise", "flow").uvA(6, 1).ramp(FxRamp.stops(0F, 0x4A3520, 0.6F, 0x9C7A4C, 1F, 0xD8BC88)).glow(0).bloom(0).lit(0.6F).soft(0).edge(0.12F, 0.4F).edgeSoft(0.2F);
        // 尾を引いた、くねる溝
        c.draw(HASHIRU, 46, (d, t, age) -> {
            if (trail.size() < 3) return;
            float gone = smooth((t - 0.45F) / 0.5F);
            Vec3 r = new Vec3(-f.z, 0, f.x);
            sen.clear();
            int n = (trail.size() - 1) * 4;
            for (int i = 0; i <= n; i++) {
                float q = i / 4F;
                int a = Math.min((int) q, trail.size() - 2);
                Vec3 p = trail.get(a).lerp(trail.get(a + 1), q - a).add(r.scale(0.20 * Mth.sin(i * 0.8F)));
                double y = g.height(p.x, p.z);
                if (Math.abs(y - p.y) > 0.6) continue;
                sen.add(p.x, y + 0.03, p.z, 0.10F, 1);
            }
            if (sen.size() > 2) d.ribbon(mizo.erode(gone), sen);
        });
        // 戻る: 足もとから砂が立って、人の形を満たす
        c.after(MODORU - 1, () -> {
            Vec3 p = me.position();
            NkSounds.play(c.level, p.add(0, 0.8, 0), "saton.tokage.modoru", 2F, 1);
            FxCapture now = utsusu(me);
            TOKAGE.put(me.getId(), c.level.getGameTime() + 5);
            FxPath uzu = new FxPath();
            FxStyle obi = FxStyle.tile("flow", "noise").uvA(3, 1).uvB(2, 1).scrollA(-0.14F, 0).warp(0.3F).ramp(SUNA).glow(0).bloom(0).lit(0.85F).soft(0.2F).edge(0.16F, 0.3F).edgeSoft(0.2F);
            c.draw(9, (d, t, age) -> {
                Vec3 q = me.getPosition(d.partial());
                for (int k = 0; k < 3; k++) {
                    uzu.clear();
                    for (int i = 0; i <= 16; i++) {
                        float u = i / 16F, a = -age * 0.75F + k * 2.09F + u * 2.6F, h = tall * 1.05F * Math.min(1, age / 6F) - u * 0.9F, rr = 0.75F - 0.25F * age / 9F + 0.15F * u;
                        uzu.add(q.x + Mth.cos(a) * rr, q.y + Math.max(0.04, h), q.z + Mth.sin(a) * rr, 0.16F * Math.min(1, 0.3F + Math.min(i, 16 - i) / 5F), 1);
                    }
                    d.ribbon(obi.erode(smooth((t - 0.4F) / 0.6F)), uzu);
                }
            });
            if (!fp && !now.isEmpty() && now.texture != null) {
                FxStyle suna = FxStyle.ghost(now.texture).ramp(SUNA).glow(0).bloom(0).lit(1).soft(0);
                c.draw(11, (d, t, age) -> {
                    d.at(me.getPosition(d.partial())).scale(1.025F);
                    d.captured(suna, now, (x, y, z) -> age < 6 ? CoreCurve.clamp((y / tall - age / 5F) * 3 + 0.2F) : CoreCurve.clamp((age - 6) / 4F + 0.5F * (1 - y / tall) * (age - 6) / 4F));
                });
            }
            c.emit("sand_grain").ramp(SUNA).lit(0.8F).at(p.add(0, 0.1, 0)).ring(0.7F, 0.5F).upward(24).speed(0.10F, 0.28F).orbit(6).gravity(0.02F).life(8, 16).size(0.03F, 0.07F).pickFrame().burst(44);
            c.emit("sand_grain").ramp(SUNA).lit(0.8F).at(p.add(0, tall * 0.6, 0)).box(0.3F, 0.6F, 0.3F).speed(0, 0.03F).gravity(0.035F).bounce(0.3F).life(12, 22).size(0.025F, 0.055F).pickFrame().after(4).burst(26);
        });
    }

    // ------------------------------------------------------------ 尾

    private static void shippo(FxContext c) {
        Vec3 f = c.dir.multiply(1, 0, 1).normalize(), at = c.pos;
        FxModel mo = new FxModel("jutsu/tokage_o").wind(0);
        float yaw = (float) Math.toDegrees(Mth.atan2(-f.x, -f.z));
        int len = SHIPPO - 2;
        c.draw(2, len, (d, t, age) -> {
            // 切れた時に高く跳ね、あとは暴れ、だんだん疲れて、最後にひと跳ね
            float tsukare = 1 - 0.55F * smooth((age - 24) / 30F), last = age > len - 16 ? Mth.sin(CoreCurve.clamp((age - len + 16) / 7F) * Mth.PI) : 0, hop = age < 9 ? Mth.sin(age / 9F * Mth.PI) : 0;
            float off = smooth((age - len + 7) / 7F);
            mo.play("tokage_o/haneru", 0.55F + 0.9F * tsukare);
            d.at(at.add(0, 0.02 + 0.85 * hop + 0.5 * last, 0)).rotY(yaw + 300 * smooth(age / 9F) + 16 * Mth.sin(age * 0.21F)).rotZ(360 * CoreCurve.out(age / 9F) * (age < 9 ? 1 : 0)).scale(1, 1 - 0.7F * off, 1);
            mo.draw(d, 0.86F, mo.skin(SUNA).heat(1.32F).lit(1).glow(0).bloom(0).soft(0).edge(0.02F, 0.3F).edgeSoft(0.15F).erode(off));
        });
        c.every(len, t -> {
            if (t < 2 || t % 4 != 0) return;
            float k = 1 - 0.5F * t / len;
            c.emit("sand_grain").ramp(SUNA).lit(0.8F).at(at.add(0, 0.08, 0)).sphere(0.35F).upward(55).speed(0.05F, 0.16F * k).gravity(0.03F).bounce(0.35F).life(7, 14).size(0.025F, 0.055F).pickFrame().burst((int) (9 * k));
            if (t % 12 == 0) NkSounds.play(c.level, at, "saton.tokage.haneru", 1.4F * k, 0.92F + 0.16F * c.random.nextFloat());
        });
        c.after(len - 2, () -> c.emit("sand_grain").ramp(SUNA).lit(0.8F).at(at.add(0, 0.15, 0)).box(0.7F, 0.1F, 0.7F).speed(0, 0.03F).gravity(0.02F).life(12, 22).size(0.03F, 0.06F).pickFrame().burst(40));
    }

    /** 触れた者の足もとで、砂の輪が締まる */
    private static void wa(FxContext c) {
        if (!(c.entity() instanceof LivingEntity who)) return;
        Vec3 at = who.position();
        float w = who.getBbWidth() * 0.5F + 0.16F;
        NkSounds.play(c.level, at, "saton.tokage.wa", 2F, 1);
        FxStyle hada = FxStyle.tile("noise", "flow").uvA(5, 1.5F).uvB(3, 1).scrollA(-0.02F, 0.01F).ramp(SUNA).glow(0).bloom(0).lit(0.9F).soft(0).solid(true);
        FxPath p = new FxPath();
        c.draw(WA + 6, (d, t, age) -> {
            float in = CoreCurve.back(age / 5F), off = smooth((age - WA) / 6F);
            for (int k = 0; k < 2; k++) {
                p.clear();
                float r = Mth.lerp(in, 1.5F + 0.5F * k, w + 0.05F * (1 - k)), spin = (k == 0 ? 1 : -1) * (age < 6 ? age * 0.6F : 3.6F);
                for (int i = 0; i <= 24; i++) {
                    float a = Mth.TWO_PI * i / 24F + spin;
                    p.add(who.getX() + Mth.cos(a) * r, who.getY() + 0.10 + 0.24 * k + 0.05 * Mth.sin(a * 3 + k), who.getZ() + Mth.sin(a) * r, 0.105F - 0.02F * k, 1);
                }
                d.tube(hada.erode(Math.max(off, 0.5F * (1 - in))), p, 7);
            }
        });
        c.emit("sand_grain").ramp(SUNA).lit(0.8F).at(at.add(0, 0.1, 0)).ring(1.6F, 0.3F).outward().speed(-0.22F, -0.10F).lift(0.03F).gravity(0.012F).life(6, 11).size(0.03F, 0.07F).pickFrame().burst(36);
        c.after(4, () -> c.emit("sand_grain").ramp(SUNA).lit(0.8F).at(at.add(0, 0.2, 0)).ring(w, 0.1F).upward(40).speed(0.05F, 0.16F).gravity(0.03F).bounce(0.3F).life(8, 14).size(0.03F, 0.06F).pickFrame().burst(22));
    }
}
