package dev.kiso.ninkai.client.jutsu.eiton;

import static dev.kiso.ninkai.jutsu.pack.eiton.Kageboushi.*;

import dev.kiso.ninkai.client.fx.Curve;
import dev.kiso.ninkai.client.fx.FxAnchor;
import dev.kiso.ninkai.client.fx.FxCapture;
import dev.kiso.ninkai.client.fx.FxContext;
import dev.kiso.ninkai.client.fx.FxDraw;
import dev.kiso.ninkai.client.fx.FxRamp;
import dev.kiso.ninkai.client.fx.FxRegistry;
import dev.kiso.ninkai.client.fx.FxScreen;
import dev.kiso.ninkai.client.fx.FxStyle;
import dev.kiso.ninkai.client.jutsu.BodyFx;
import dev.kiso.ninkai.client.jutsu.CoreCurve;
import dev.kiso.ninkai.combat.entity.JutsuZone;
import dev.kiso.ninkai.jutsu.School;
import java.util.ArrayDeque;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/** 影法師の見た目。三人とも術者の少し前の姿そのもの。日の高さで背が変わる */
final class KageboushiFx {
    private static final FxRamp SHU = FxRamp.stops(0F, 0x6A0E10, 0.4F, 0xC02A20, 0.8F, 0xF0583C, 1F, 0xFFC8A8);
    /** 殴りに出ている影: 術者 → 影ごとの（相手、始まり、遅れ） */
    private record Fumikomi(Entity t, float hajime, float okure) {}

    private static final Map<Integer, Fumikomi[]> DERU = new HashMap<>();

    private KageboushiFx() {}

    static void register() {
        FxRegistry.registerEntity("eiton/kageboushi/mure", (JutsuZone e) -> new Mure(e));
        FxRegistry.register("eiton/kageboushi/naguru", KageboushiFx::naguru);
        FxRegistry.register("eiton/kageboushi/kagee", KageboushiFx::kagee);
        FxRegistry.register("eiton/kageboushi/kabau", KageboushiFx::kabau);
    }

    /** 日が低いほど高い。真昼 0.62、夕暮れ 1.55、夜 1.2 */
    static float sei(Level l, float partial) {
        float hi = Mth.cos(l.getSunAngle(partial));
        return hi > 0 ? Mth.lerp(CoreCurve.smooth(Math.min(1, hi / 0.85F)), 1.55F, 0.62F) : Mth.lerp(CoreCurve.smooth(Math.min(1, -hi / 0.4F)), 1.55F, 1.2F);
    }

    private static float ima(Level l, float partial) {
        return l.getGameTime() % 1000000 + partial;
    }

    private static final class Mure extends BodyFx<JutsuZone> {
        private record Koma(float t, FxCapture c, Vec3 p, float yaw) {}

        /** 術者の少し前の姿。新しい順 */
        private final ArrayDeque<Koma> koma = new ArrayDeque<>();
        private final FxStyle ike = FxStyle.sprite("ink_blot").ramp(Kage.SUMI).glow(0).lit(0), obi = FxStyle.tile("nuno").uvA(1, 1).ramp(SHU).glow(0.08F).bloom(0.05F).lit(0).soft(0);
        private int maeno = 7;
        private final float[] kie = {-1, -1, -1};

        Mure(JutsuZone e) {
            super(e);
        }

        private Entity who() {
            return e.host() != null ? e.host() : e.owner();
        }

        @Override
        protected void update() {
            Entity w = who();
            if (w == null) return;
            int now = (int) e.fxParam();
            for (int i = 0; i < 3; i++) if ((maeno >> i & 1) != 0 && (now >> i & 1) == 0) kie[i] = age;
            maeno = now;
            // 足もとの輪郭は、いつも少しにじんでいる
            if (age > OKIRU - 6 && !e.ending() && age % 4 == 0) for (int i = 0; i < 3; i++) {
                if ((now >> i & 1) == 0) continue;
                c.emit("shadow_flame").ramp(Kage.SUMI).glow(0).lit(0).at(tokoro(w, i, 1)).ring(0.35F, 0.6F).upward(10).speed(0.01F, 0.04F).life(10, 18).size(0.2F, 0.5F).erode(Curve.of(0, 0.05F, 0.6F, 0.2F, 1, 1)).playSpeed().burst(1);
            }
        }

        private Vec3 tokoro(Entity w, int i, float partial) {
            Vec3 f = Vec3.directionFromRotation(0, w.getViewYRot(partial)), r = new Vec3(-f.z, 0, f.x), p = w.getPosition(partial).add(r.scale(TOKORO[i][0])).add(f.scale(TOKORO[i][1]));
            return new Vec3(p.x, Kage.takasa(c.level, p, p.y), p.z);
        }

        @Override
        public void render(FxDraw d, float partial) {
            Entity w = who();
            if (w == null || w.isRemoved() || w.isInvisible()) return;
            float t = age + partial, now = ima(c.level, partial), out = 1 - e.fade(partial), sei = sei(c.level, partial);
            koma.addFirst(new Koma(t, Kage.utsushi(w, partial), w.getPosition(partial), w.getViewYRot(partial)));
            while (koma.size() > 2 && koma.getLast().t < t - 13) koma.removeLast();
            Fumikomi[] deru = DERU.get(w.getId());
            Vec3 ashi = w.getPosition(partial);
            ashi = new Vec3(ashi.x, Kage.takasa(c.level, ashi, ashi.y), ashi.z);
            for (int i = 0; i < 3; i++) {
                boolean iru = (maeno >> i & 1) != 0;
                float kieru = iru ? 0 : kie[i] < 0 ? 1 : CoreCurve.clamp((t - kie[i]) / 8);
                if (kieru >= 1) continue;
                Koma k = koma.getLast();
                for (Koma x : koma) if (x.t <= t - OKURE[i]) {
                    k = x;
                    break;
                }
                float nobi = CoreCurve.out(t / NOBIRU), oki = CoreCurve.smooth((t - NOBIRU - i * 1.5F) / (OKIRU - NOBIRU - 3F)) * (1 - CoreCurve.smooth(out * 1.6F));
                Vec3 p = tokoro(w, i, partial), muki = p.subtract(ashi).multiply(1, 0, 1).normalize();
                // 生まれる時と帰る時は、足もとから伸びた一枚の影
                p = ashi.lerp(p, CoreCurve.smooth((t - NOBIRU) / 9F) * (1 - CoreCurve.smooth((out - 0.4F) / 0.6F)));
                float te = 0;
                if (deru != null && deru[i] != null && oki > 0.9F) {
                    Fumikomi x = deru[i];
                    float q = now - x.hajime - (x.okure - 4);
                    te = q < 0 || q > 13 || x.t.isRemoved() ? 0 : CoreCurve.out(q / 3.5F) * (1 - CoreCurve.smooth((q - 6) / 7));
                    if (te > 0) {
                        Vec3 a = x.t.getPosition(partial), s = a.subtract(p).multiply(1, 0, 1);
                        double len = s.length(), stop = Math.max(0, len - 1.15 - x.t.getBbWidth() * 0.5);
                        p = p.add(s.scale(stop / Math.max(0.01, len) * te));
                        p = new Vec3(p.x, Kage.takasa(c.level, p, p.y), p.z);
                    }
                }
                float stand = oki * (1 - 0.94F * CoreCurve.in(kieru)), hiro = 1 + 1.3F * CoreCurve.out(kieru);
                d.decal(ike, p, (0.55F + 0.35F * te) * nobi * (iru ? 1 : 1 + 1.6F * kieru) * (1 - 0.9F * out) * (1 - CoreCurve.in(kieru)), i * 2F, 0.8F);
                if (k.c.isEmpty()) continue;
                // 起きるまでは長く伸びた影、起きたら墨一色の立ち姿
                float se = Mth.lerp(stand, 1, sei);
                kageSei(d, k.c, p, muki, (2.3 - 1.0 * out) * nobi, stand, 0.5F + 0.5F * se, se, hiro, CoreCurve.in(kieru) * 0.9F);
                if (stand > 0.85F && kieru < 0.3F) musubi(d, p, k.yaw, se, t, i);
            }
        }

        /** 背丈を変えて描く影法師 */
        private static void kageSei(FxDraw d, FxCapture c, Vec3 p, Vec3 muki, double len, float tatsu, float yoko, float tate, float hiro, float kake) {
            float l = (float) (len * (1 - tatsu)), up = Math.max(0.004F, tatsu * tate), w = yoko * hiro;
            d.at(p.add(0, 0.035, 0)).push();
            d.matrix().mul(new org.joml.Matrix4f(w, 0, 0, 0, (float) muki.x * l, up, (float) muki.z * l, 0, 0, 0, w, 0, 0, 0, 0, 1));
            d.captured(Kage.hada(c).erode(kake).bias(tatsu < 0.5F ? 0.25F : 0), c);
            d.pop();
        }

        /** 腰の朱い結び目。輪が二つ、端が二本、風に揺れる */
        private void musubi(FxDraw d, Vec3 p, float yaw, float sei, float t, int i) {
            Vec3 b = Vec3.directionFromRotation(0, yaw).scale(-1), r = new Vec3(-b.z, 0, b.x);
            Vec3 q = p.add(0, 0.82 * sei, 0).add(b.scale(0.17 * (0.5 + 0.5 * sei)));
            for (int s = -1; s <= 1; s += 2) {
                int m = s;
                float yure = Mth.sin(t * 0.17F + i * 2 + s);
                d.at(q).cloth(obi, 1, 6, (u, v, o) -> {
                    double x = m * (0.03 + 0.26 * v), y = 0.13 * Math.sin(v * Math.PI) + (u - 0.5) * 0.15 * Math.sin(Math.PI * (0.15 + 0.85 * v)) - 0.02;
                    o.set((float) (r.x * x + b.x * 0.05), (float) y, (float) (r.z * x + b.z * 0.05));
                });
                d.at(q).cloth(obi, 1, 7, (u, v, o) -> {
                    double x = m * (0.03 + 0.10 * v) + (u - 0.5) * 0.10, y = -0.56 * v, z = 0.05 + 0.20 * v * v + 0.09 * yure * v;
                    o.set((float) (r.x * x + b.x * z), (float) y, (float) (r.z * x + b.z * z));
                });
            }
        }
    }

    private static void naguru(FxContext c) {
        int i = (int) c.param(0, 0);
        Entity t = c.entity() == null ? null : c.targetEntity();
        if (t == null) return;
        float o = c.param(1, 5);
        DERU.computeIfAbsent(c.raw.entityId(), k -> new Fumikomi[3])[i] = new Fumikomi(t, ima(c.level, 0), o);
        c.after((int) o, () -> {
            Vec3 p = t.position().add(0, t.getBbHeight() * 0.6, 0);
            c.emit("ink_splash_4").ramp(Kage.SUMI).glow(0).at(p).sphere(0.2F, 1).speed(0.10F, 0.28F).drag(0.9F).life(7, 12).size(0.35F, 0.8F).playSpeed().burst(4);
            c.emit(FxStyle.spark()).ramp(Kage.HA).glow(1).bloom(0.8F).at(p).sphere(0.1F, 1).speed(0.15F, 0.4F).drag(0.9F).life(5, 10).size(0.02F, 0.05F).sizeCurve(Curve.SHRINK).streak(1.5F).burst(8);
        });
    }

    /** 系統ごとの影絵。色は無い。墨の形と、紫の縁だけ */
    private static String e(School s) {
        return switch (s) {
            case KATON, YOTON -> "fire_ball";
            case FUTON -> "wind_crescent";
            case RAITON -> "bolt_orb";
            case DOTON, SATON -> "rock_chip_1";
            case SUITON -> "water_ball";
            case HYOTON -> "ice_shard";
            case MOKUTON -> "leaf_1";
            default -> "kage_shuriken";
        };
    }

    private static void kagee(FxContext c) {
        float tobu = c.param(1, 8);
        School s = School.values()[Mth.clamp((int) c.param(2, 0), 0, School.values().length - 1)];
        FxStyle k = FxStyle.sprite(e(s)).ramp(FxRamp.stops(0F, 0x040308, 0.5F, 0x120D22, 0.8F, 0x4A3488, 1F, 0xB490F4)).glow(0.05F).bloom(0.15F).lit(0).soft(0), ato = FxStyle.tile("fude", "noise").uvA(1, 1).uvB(2, 2).calm(0.4F).ramp(Kage.SUMI).glow(0).lit(0).soft(0).edge(0, 0.3F).edgeSoft(0.08F);
        Entity foe = c.targetEntity();
        c.draw((int) tobu, (d, t, age) -> {
            Vec3 to = foe != null && !foe.isRemoved() && foe.position().distanceTo(c.target) < 6 ? foe.getPosition(d.partial()).add(0, foe.getBbHeight() * 0.55, 0) : c.target;
            float q = CoreCurve.clamp(age / tobu);
            Vec3 p = c.pos.lerp(to, q), v = to.subtract(c.pos).normalize(), r = new Vec3(-v.z, 0, v.x).normalize();
            d.billboard(k.frameAt(Mth.frac(age * 0.08F)), p, 0.95F * CoreCurve.back(age / 3), age * 24);
            float len = (float) Math.min(2.8, p.distanceTo(c.pos));
            d.at(p).cloth(ato, 2, 8, (u, w, o) -> {
                double z = -len * w, x = (u - 0.5) * 1.0 * (1 - w) + 0.12 * Math.sin(w * 7 + age);
                o.set((float) (v.x * z + r.x * x), (float) (v.y * z), (float) (v.z * z + r.z * x));
            });
        });
        c.after((int) tobu, () -> {
            Vec3 p = foe != null && !foe.isRemoved() && foe.position().distanceTo(c.target) < 6 ? foe.position().add(0, foe.getBbHeight() * 0.55, 0) : c.target;
            c.emit("ink_splash_1").ramp(Kage.SUMI).glow(0).at(p).sphere(0.3F, 1).speed(0.14F, 0.36F).drag(0.9F).life(9, 16).size(0.6F, 1.4F).playSpeed().burst(9);
            c.emit("shadow_wisp").ramp(Kage.HA).heat(0.7F).glow(0.1F).at(p).sphere(0.3F, 1).speed(0.10F, 0.26F).drag(0.92F).life(10, 18).size(0.4F, 0.9F).playSpeed().burst(7);
            FxScreen.shake(0.2F, 5, p, 24);
        });
    }

    /** 割って入った影が、水たまりのように地へ広がる */
    private static void kabau(FxContext c) {
        Vec3 p = c.pos.add(c.dir.scale(0.9));
        c.emit("ink_splash_4").ramp(Kage.SUMI).glow(0).at(p.add(0, 1.1, 0)).dir(c.dir.scale(-1).add(0, 0.2, 0), 60).speed(0.12F, 0.36F).drag(0.92F).gravity(0.03F).life(10, 18).size(0.5F, 1.2F).playSpeed().burst(11);
        Kage.mizu(c, new Vec3(p.x, Kage.takasa(c.level, p, p.y), p.z), 1.5F, 2, 24);
        Entity e = c.entity();
        if (e != null && FxAnchor.firstPerson(e)) FxScreen.vignette(0x020204, 0.6F, 2, 8);
    }
}
