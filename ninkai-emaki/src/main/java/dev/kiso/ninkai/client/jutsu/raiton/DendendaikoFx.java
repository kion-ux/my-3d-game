package dev.kiso.ninkai.client.jutsu.raiton;

import dev.kiso.ninkai.client.fx.Curve;
import dev.kiso.ninkai.client.fx.FxAnchor;
import dev.kiso.ninkai.client.fx.FxContext;
import dev.kiso.ninkai.client.fx.FxDraw;
import dev.kiso.ninkai.client.fx.FxModel;
import dev.kiso.ninkai.client.fx.FxPose;
import dev.kiso.ninkai.client.fx.FxRamp;
import dev.kiso.ninkai.client.fx.FxRegistry;
import dev.kiso.ninkai.client.fx.FxStyle;
import dev.kiso.ninkai.client.jutsu.BodyFx;
import dev.kiso.ninkai.client.jutsu.ChargeFx;
import dev.kiso.ninkai.client.jutsu.CoreCurve;
import dev.kiso.ninkai.combat.entity.JutsuZone;
import dev.kiso.ninkai.jutsu.pack.raiton.Dendendaiko;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/** 雷でんでん: 手の中の小さな太鼓と、打つたびに右へ左へ跳ぶ短い雷 */
final class DendendaikoFx {
    private static final FxRamp INA = TengenFx.INA;
    private static final int BLUE = 0xA8B4FF;

    private DendendaikoFx() {}

    static void register() {
        ChargeFx.register("raiton/dendendaiko", (c, nodes, level) -> {});     // 手に持つ物が主役。共通の溜めの雷は出さない
        FxRegistry.registerEntity("raiton/dendendaiko/taiko", (JutsuZone e) -> new Taiko(e));
        FxRegistry.register("raiton/dendendaiko/naru", DendendaikoFx::naru);
    }

    private static final class Taiko extends BodyFx<JutsuZone> {
        private final FxModel taiko = new FxModel("jutsu/dendendaiko").wind(0.3F).play("dendendaiko/furu");
        private final FxStyle hada = taiko.plain().lit(0.75F).glow(0.03F).bloom(0.05F).soft(0), mine = taiko.plain().lit(0.75F).glow(0.03F).bloom(0.05F).soft(0).front();
        private final FxStyle nami = FxStyle.sprite("senri_wa").ramp(INA).glow(0.15F).heat(1).bloom(0.4F).soft(0), halo = FxStyle.glow().ramp(INA).heat(0.9F).bloom(0.7F).soft(0);
        private final FxPose pose = new FxPose();
        private int hanashi = -1;

        Taiko(JutsuZone e) {
            super(e);
        }

        @Override
        protected void update() {
            if (hanashi < 0 && e.fxParam() >= Dendendaiko.HANASHITA) {
                hanashi = age;
                taiko.play("dendendaiko/shime");
            }
        }

        /** 直前の一打からの tick。打つ前なら 99 */
        private float uttekara(float t) {
            float r = 99;
            if (hanashi >= 0) {
                float h = t - hanashi;
                return h < Dendendaiko.DE ? 99 : h < Dendendaiko.DEN ? h - Dendendaiko.DE : h - Dendendaiko.DEN;
            }
            for (int u : Dendendaiko.UCHI) if (t >= u) r = t - u;
            return r;
        }

        @Override
        public void render(FxDraw world, float partial) {
            Entity w = e.host();
            if (w == null || w.isInvisible() || w.isRemoved() || !FxAnchor.bone(w, "hand_r").resolve(partial, pose)) return;
            float t = Math.max(0, age - 1 + partial), gone = e.ending() ? e.fade(partial) : 0, u = uttekara(t);
            boolean fp = pose.view;
            Vector3f up = new Vector3f(-0.10F, 1, 0.10F), front = new Vector3f(0, 0, 1);
            if (!fp) {
                Vec3 v = w.getViewVector(partial).multiply(1, 0, 1).normalize();
                up.set((float) v.x * 0.42F, 1, (float) v.z * 0.42F);
                front.set((float) v.x, 0, (float) v.z);
            }
            pose.rot.set(new Quaternionf().rotationTo(new Vector3f(0, 1, 0), up.normalize()));
            FxDraw d = world.anchor(pose);
            d.rotY((float) Math.toDegrees(Math.atan2(front.x, front.z)));
            float s = (fp ? 0.40F : 0.95F) * (1 + 0.10F * Math.max(0, 1 - u / 2)) * CoreCurve.out(Math.min(1, t / 2.5F));
            taiko.draw(d, s, (fp ? mine : hada).erode(CoreCurve.smooth(gone)));
            // 打った瞬間だけ、皮から雷の輪が一つ出る
            if (u < 4) {
                boolean shime = hanashi >= 0 && t - hanashi >= Dendendaiko.DEN;
                d.push();
                d.move(0, 10.6 / 16 * s, 0);
                float k = u / 4;
                d.billboard(nami.frame(Math.min(3, (int) u)).alpha(1 - k * k), (0.34F + (shime ? 0.62F : 0.26F) * CoreCurve.out(k)) * s, t * 20);
                d.pop();
                if (!fp) world.light(d.toWorld(0, 0.66F * s, 0), shime ? 7 : 4, BLUE, (shime ? 1.6F : 0.7F) * (1 - k));
            }
        }
    }

    /** 太鼓から、その側へふくらんで敵へ跳ぶ短い雷。着いた所で小さく弾ける */
    private static void naru(FxContext c) {
        Entity me = c.entity(), foe = c.targetEntity();
        if (me == null) return;
        float side = c.param(0, 1);
        boolean shime = c.param(1, 0) > 0.5F, fp = FxAnchor.firstPerson(me);
        Vec3 r = new Vec3(-c.dir.z, 0, c.dir.x).scale(side);
        FxAnchor te = c.bone("hand_r");
        FxPose p = new FxPose();
        FxStyle nuri = RaiBolt.paint(INA), shin = RaiBolt.light(INA), ha = FxStyle.sprite("senri_wa").ramp(INA).glow(0.2F).heat(1).bloom(0.5F).soft(0);
        int seed = c.random.nextInt(9999);
        float w = shime ? 0.13F : 0.075F;
        c.draw(shime ? 9 : 6, (d, t, age) -> {
            if (!te.resolve(d.partial(), p)) return;
            Vec3 a = RaiBolt.world(p).add(0, fp ? 0.15 : 0.62, 0), b = foe == null ? c.pos : foe.getPosition(d.partial()).add(0, foe.getBbHeight() * 0.55, 0);
            double len = a.distanceTo(b);
            // 横へふくらむ弧を、折れ線で描く
            Vec3[] q = RaiBolt.kink(a, b, 9, 0.13 * Math.min(2, len * 0.35), seed + (int) (age / 2) * 31);
            for (int i = 0; i < q.length; i++) {
                double u = i / (q.length - 1.0), m = Math.sin(Math.PI * u);
                q[i] = q[i].add(r.scale(m * Math.min(1.9, len * 0.30))).add(0, m * 0.45, 0);
            }
            float k = CoreCurve.smooth((t - 0.45F) / 0.55F);
            RaiBolt.line(d, nuri, q, w * 0.7F, w * 1.25F, k, 1);
            if (shime) RaiBolt.forks(d, nuri, q, 4, 0.8, 0.16, 0.05F * (1 - t), seed + 5);
            if (age < 3) RaiBolt.line(d, shin, q, w * 0.35F, w * 0.5F, 0, 1);
            d.billboard(ha.frame(Math.min(3, (int) (t * 4))).alpha(1 - t * t), b, (shime ? 0.55F : 0.28F) + (shime ? 0.65F : 0.28F) * CoreCurve.out(t), seed % 360);
            d.light(b, shime ? 7 : 4, BLUE, (shime ? 1.8F : 0.8F) * (1 - t));
        });
        c.emit(FxStyle.spark()).ramp(INA).glow(0.9F).bloom(0.7F).at(c.pos).sphere(0.15F).outward().speed(0.10F, shime ? 0.42F : 0.26F).gravity(0.022F).drag(0.92F).bounce(0.4F).life(5, 13).size(0.015F, 0.034F).streak(1.3F).burst(shime ? 18 : 6);
        if (foe == null) {
            Vec3 g = c.pos;
            c.emit("dust_kick").ramp(c.dustRamp(g)).matte().at(g.add(0, 0.06, 0)).ring(0.15F, 0.1F).outward().speed(0.06F, 0.16F).drag(0.86F).life(7, 13).size(0.12F, 0.24F).erode(Curve.of(0, 0, 0.5F, 0.2F, 1, 1)).burst(6);
        }
    }
}
