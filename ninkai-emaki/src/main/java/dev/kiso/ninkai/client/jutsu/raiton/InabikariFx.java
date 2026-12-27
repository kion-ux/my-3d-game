package dev.kiso.ninkai.client.jutsu.raiton;

import dev.kiso.ninkai.client.fx.Curve;
import dev.kiso.ninkai.client.fx.FxAnchor;
import dev.kiso.ninkai.client.fx.FxCapture;
import dev.kiso.ninkai.client.fx.FxContext;
import dev.kiso.ninkai.client.fx.FxDraw;
import dev.kiso.ninkai.client.fx.FxPose;
import dev.kiso.ninkai.client.fx.FxRamp;
import dev.kiso.ninkai.client.fx.FxRegistry;
import dev.kiso.ninkai.client.fx.FxScreen;
import dev.kiso.ninkai.client.fx.FxStyle;
import dev.kiso.ninkai.client.fx.stage.Kage;
import dev.kiso.ninkai.client.fx.stage.Stage;
import dev.kiso.ninkai.client.jutsu.CoreCurve;
import dev.kiso.ninkai.jutsu.pack.raiton.Inabikari;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;

/** 稲光・影焼き: 高く挙げた手が鳴り、世界が白く飛ぶ。敵の影だけが、その時の姿のまま地と壁に焼き付く */
final class InabikariFx {
    private static final FxRamp INA = TengenFx.INA;
    /** 焼けた影: 墨の身。縁と、焼けたばかりの間だけ紫から白へ熱い */
    private static final FxRamp KOGE = FxRamp.stops(0F, 0x040308, 0.42F, 0x0B0812, 0.60F, 0x2C1650, 0.76F, 0x6A3AB8, 0.90F, 0xC8A8FF, 1F, 0xFFFFFF);
    private static final Kage SHIRO = Kage.of(0xF6F8FF, 0x0C0A1E, 0xFFFFFF, 3);

    private InabikariFx() {}

    static void register() {
        FxRegistry.register("raiton/inabikari/hikari", InabikariFx::hikari);
        FxRegistry.register("raiton/inabikari/kage", InabikariFx::kage);
        FxRegistry.register("raiton/inabikari/utsu", InabikariFx::utsu);
    }

    /** 挙げた手に光が一点へ縮み、鳴った瞬間に広がって、ゆっくり引く。明滅はさせない */
    private static void hikari(FxContext c) {
        Entity w = c.entity();
        if (w == null) return;
        FxAnchor te = c.bone("hand_r");
        FxPose p = new FxPose();
        boolean fp = FxAnchor.firstPerson(w);
        FxStyle hoshi = FxStyle.flare().ramp(INA).heat(1.3F).glow(1).bloom(1).soft(0), halo = FxStyle.glow().ramp(INA).heat(1.2F).bloom(1).soft(0.4F), nuri = RaiBolt.paint(INA);
        int seed = c.random.nextInt(9999), h = Inabikari.HIKARU;
        c.draw(h, (d, t, age) -> {
            if (!te.resolve(d.partial(), p)) return;
            Vec3 a = RaiBolt.world(p);
            // 周りの光が、細い雷になって指へ吸いこまれる
            for (int i = 0; i < 6; i++) {
                double b = i * 1.047 + RaiBolt.hash(seed + i), r = (fp ? 0.5 : 1.5) * (1 - 0.75 * t);
                Vec3 o = a.add(Math.cos(b) * r, 0.5 * Math.sin(b * 2.3) * r, Math.sin(b) * r);
                RaiBolt.line(d, nuri, RaiBolt.kink(o, a, 5, 0.10, seed + i * 31 + (int) (age / 2) * 7), 0.008F, fp ? 0.012F : 0.035F, 0.4F * t, 1);
            }
            d.billboard(hoshi.alpha(0.9F), a, (fp ? 0.05F : 0.14F) * (0.5F + t), age * 13);
        });
        c.draw(h, 16, (d, t, age) -> {
            if (!te.resolve(d.partial(), p)) return;
            Vec3 a = RaiBolt.world(p);
            float k = 1 - CoreCurve.smooth(t);
            d.light(a, 26, 0xF0F2FF, 5.5F * k * k);
            if (age > 9) return;
            float u = age / 9;
            d.billboard(halo.alpha((1 - u) * 0.9F), a, (fp ? 0.5F : 2.6F) * (0.6F + 0.6F * CoreCurve.out(u)), 0);
            d.billboard(hoshi.alpha(1 - u), a, (fp ? 0.6F : 2.2F) * (1 - 0.6F * u), 22);
        });
        c.after(h, () -> {
            if (c.mine()) Stage.kage(SHIRO, () -> w.position().add(c.dir.scale(6)).add(0, 1, 0));
            Entity me = Minecraft.getInstance().player;
            // 見ている者には、白い残像だけの優しい光。近いほど白い
            float near = FxScreen.near(w.position(), 26);
            if (near > 0) FxScreen.flash(0xF4F6FF, (me == w ? 0.55F : 0.75F) * near, me == w ? 9 : 16);
        });
    }

    /** 光った瞬間の姿を採って、地面へ寝かせ、壁へ立ち上げて、焼き付ける */
    private static void kage(FxContext c) {
        Entity foe = c.targetEntity();
        if (foe == null) return;
        FxCapture sugata = FxCapture.entity(foe, 1);
        if (sugata.isEmpty()) return;
        boolean kabe = c.param(0, 0) > 0.5F;
        float saki = c.param(1, 0), nobi = c.scale, oru = kabe ? saki / nobi : 99;
        int life = Math.round(c.param(4, Inabikari.NOKORU));
        Vec3 f = c.dir, n = new Vec3(c.param(2, 0), 0, c.param(3, 0)), at = c.pos, w0 = at.add(f.scale(saki)).add(n.scale(0.035));
        FxStyle hada = FxStyle.ghost(sugata.texture).ramp(KOGE).glow(0).bloom(0).lit(0).soft(0).solid(true).bias(0.25F);
        FxStyle fuchi = FxStyle.ghost(sugata.texture).ramp(KOGE).glow(0.5F).bloom(0.4F).lit(0).soft(0).solid(true).bias(0.16F);
        Matrix4f yuka = new Matrix4f(1, 0, 0, 0, (float) f.x * nobi, 0.004F, (float) f.z * nobi, 0, 0, 0, 1, 0, 0, 0, 0, 1);
        // 壁: 奥行きをつぶし、床で折れた高さから立ち上げる
        Vec3 r = new Vec3(-n.z, 0, n.x);
        float rx = (float) r.x, rz = (float) r.z;
        Matrix4f tate = new Matrix4f(rx * rx + 0.004F * Math.abs((float) n.x), 0, rx * rz, 0, 0, 1, 0, 0, rx * rz, 0, rz * rz + 0.004F * Math.abs((float) n.z), 0, 0, -oru, 0, 1);
        // 光を浴びた側の地面と壁は、白く焼けてしばらく淡く光る。夜でも影の形が読める
        FxStyle shiro = FxStyle.glow().ramp(INA).heat(0.95F).bloom(0.15F).soft(0);
        float se = foe.getBbHeight(), nagasa = kabe ? saki : nobi * se, hiro = foe.getBbWidth() + 1.1F, ue = kabe ? Math.max(0.2F, se - oru) : 0;
        Matrix4f jimen = new Matrix4f((float) -f.z, 0, (float) f.x, 0, (float) f.x, 0, (float) f.z, 0, 0, 1, 0, 0, 0, 0, 0, 1);
        Matrix4f hekimen = new Matrix4f(rx, 0, rz, 0, 0, 1, 0, 0, (float) n.x, 0, (float) n.z, 0, 0, 0, 0, 1);
        c.draw(life, (d, t, age) -> {
            float hi = (0.34F + 0.66F * (1 - CoreCurve.out(Math.min(1, age / 20)))) * (1 - CoreCurve.smooth((age - (life - 16)) / 16));
            d.at(at.add(f.scale(nagasa * 0.5)).add(0, 0.016, 0)).push();
            d.matrix().mul(jimen);
            d.quad(shiro.alpha(0.62F * hi), hiro * 0.85F, nagasa * 0.8F + 0.4F);
            d.pop();
            if (!kabe) return;
            d.at(w0.add(n.scale(-0.02)).add(0, ue * 0.5, 0)).push();
            d.matrix().mul(hekimen);
            d.quad(shiro.alpha(0.62F * hi), hiro * 0.85F, ue * 0.8F + 0.4F);
            d.pop();
        });
        c.draw(life, (d, t, age) -> {
            // 焼けたては白熱、すぐ紫に冷えて、墨になる。最後は端からはがれる
            float atsui = 1 - CoreCurve.out(Math.min(1, age / 13)), kake = CoreCurve.smooth((age - (life - 14)) / 14);
            hada.heat(0.30F + 0.75F * atsui).erode(kake);
            fuchi.heat(1.15F + 0.5F * atsui).erode(Math.min(1, kake * 1.3F));
            for (int k = 0; k < 2; k++) {
                FxStyle s = k == 0 ? fuchi : hada;
                float big = k == 0 ? 1.10F : 1;
                d.at(at.add(0, k == 0 ? 0.022 : 0.034, 0)).push();
                d.matrix().mul(yuka).scale(big, 1 + (big - 1) * 0.5F, big);
                d.captured(s, sugata, kabe ? (x, y, z) -> CoreCurve.clamp((y - oru) * 6 + 0.35F) : null);
                d.pop();
                if (!kabe) continue;
                d.at(w0.add(n.scale(k * 0.012))).push();
                d.matrix().mul(tate).scale(big, 1, big);
                d.captured(s, sugata, (x, y, z) -> CoreCurve.clamp((oru - y) * 6 + 0.35F));
                d.pop();
            }
        });
        // 焼けた縁から、細い煙と紫の火の粉
        float len = nobi * foe.getBbHeight();
        c.after(3, () -> {
            for (int i = 0; i < 5; i++) {
                Vec3 q = at.add(f.scale(Math.min(kabe ? saki : 99, len * (0.1 + 0.2 * i)))).add(0, 0.06, 0);
                c.emit(FxStyle.spark()).ramp(KOGE).heat(1).glow(0.8F).bloom(0.6F).at(q).sphere(0.25F).upward(30).speed(0.02F, 0.09F).gravity(-0.001F).turbulence(0.006F, 0.6F).drag(0.95F).life(12, 26).size(0.014F, 0.030F).streak(0.8F).burst(4);
                c.emit("smoke_trail").ramp(FxRamp.INK).glow(0).lit(0.5F).at(q).sphere(0.2F).upward(12).speed(0.012F, 0.035F).drag(0.97F).turbulence(0.004F, 0.5F).life(20, 38).size(0.08F, 0.18F).alpha(0.40F, Curve.HOLD_FADE).erode(Curve.of(0, 0.2F, 0.5F, 0.4F, 1, 1)).burst(1);
            }
        });
        // くらんだ目: 本人の頭のまわりを、小さな光の残像が回る
        FxStyle zan = FxStyle.sprite("raigasa_tama").ramp(INA).glow(0.1F).bloom(0.3F).soft(0);
        c.draw(34, (d, t, age) -> {
            if (!foe.isAlive() || FxAnchor.firstPerson(foe)) return;
            Vec3 o = foe.getPosition(d.partial()).add(0, foe.getBbHeight() + 0.18, 0);
            for (int i = 0; i < 3; i++) {
                double a = age * 0.32 + i * 2.094;
                d.billboard(zan.frame((int) (age / 3 + i) & 3).alpha(1 - t * t), o.add(Math.cos(a) * 0.42, 0.05 * Math.sin(a * 2), Math.sin(a) * 0.42), 0.075F, 0);
            }
        });
    }

    /** 影が割れて紫に光り、同じ瞬間、離れた本人の胸に同じ形の傷が光る */
    private static void utsu(FxContext c) {
        Entity foe = c.targetEntity();
        FxStyle ha = FxStyle.sprite("senri_wa").ramp(KOGE).heat(1.1F).glow(0.3F).bloom(0.6F).soft(0), nuri = RaiBolt.paint(INA);
        int seed = c.random.nextInt(9999);
        c.draw(11, (d, t, age) -> {
            float k = CoreCurve.out(t);
            d.at(c.pos.add(0, 0.04, 0)).rotX(90).rotZ(seed % 360).quad(ha.frame(Math.min(3, (int) (t * 4))).alpha(1 - t * t), 0.5F + 1.0F * k, 0.5F + 1.0F * k);
            for (int i = 0; i < 5; i++) {
                double a = i * 1.257 + RaiBolt.swing(seed + i) * 0.4;
                Vec3 e = c.pos.add(Math.cos(a) * 1.5, 0.06, Math.sin(a) * 1.5);
                RaiBolt.line(d, nuri, RaiBolt.kink(c.pos.add(0, 0.06, 0), e, 6, 0.2, seed + i * 31), 0.07F * (1 - t), 0.01F, CoreCurve.smooth(t * 1.5F - 0.5F), CoreCurve.out(t * 3));
            }
            if (foe == null) return;
            Vec3 o = foe.getPosition(d.partial()).add(0, foe.getBbHeight() * 0.6, 0);
            d.billboard(ha.frame(Math.min(3, (int) (t * 4))).alpha(1 - t * t), o, 0.4F + 0.7F * k, seed % 360);
            // 傷: 影を打った向きのままの、折れた一筋
            Vec3 s = d.right().scale(0.75).add(d.up().scale(0.55));
            RaiBolt.line(d, nuri, RaiBolt.kink(o.subtract(s), o.add(s), 7, 0.16, seed), 0.11F * (1 - t), 0.03F * (1 - t), CoreCurve.smooth(t * 1.6F - 0.6F), CoreCurve.out(t * 4));
            d.light(o, 6, 0xB090FF, 1.6F * (1 - t));
        });
        if (foe != null) c.emit(FxStyle.spark()).ramp(KOGE).heat(1.1F).glow(0.9F).bloom(0.7F).at(foe.position().add(0, foe.getBbHeight() * 0.6, 0)).sphere(0.2F).outward().speed(0.10F, 0.36F).gravity(0.02F).drag(0.92F).life(6, 15).size(0.016F, 0.036F).streak(1.4F).burst(16);
        c.debris(c.pos, new Vec3(0, 1, 0), 40, 0.24F, 5, 0.12F);
    }
}
