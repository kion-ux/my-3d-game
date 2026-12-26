package dev.kiso.ninkai.client.jutsu.hyoton;

import dev.kiso.ninkai.client.fx.Curve;
import dev.kiso.ninkai.client.fx.FxAnchor;
import dev.kiso.ninkai.client.fx.FxCapture;
import dev.kiso.ninkai.client.fx.FxContext;
import dev.kiso.ninkai.client.fx.FxDraw;
import dev.kiso.ninkai.client.fx.FxGround;
import dev.kiso.ninkai.client.fx.FxPath;
import dev.kiso.ninkai.client.fx.FxRegistry;
import dev.kiso.ninkai.client.fx.FxScreen;
import dev.kiso.ninkai.client.fx.FxStyle;
import dev.kiso.ninkai.client.jutsu.BodyFx;
import dev.kiso.ninkai.client.jutsu.CoreCurve;
import dev.kiso.ninkai.client.sound.LoopSound;
import dev.kiso.ninkai.combat.entity.JutsuZone;
import dev.kiso.ninkai.jutsu.pack.hyoton.Fubuki;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

/**
 * 吹雪。題: 白い獣の群れのような地吹雪。雪煙の筒が渦を巻いて伸び、地面では雪の蛇が何匹も這う。
 * 浴びた者には、風上へ向かって伸びる樹氷（海老の尻尾）が一房ずつ育つ。
 */
final class FubukiFx {
    private static final float TAN = (float) Math.tan(Math.toRadians(Fubuki.SPREAD));

    private FubukiFx() {}

    static void register() {
        FxRegistry.registerEntity("hyoton/fubuki/kaze", (JutsuZone e) -> new Kaze(e));
        FxRegistry.register("hyoton/fubuki/juhyou", FubukiFx::juhyou);
        FxRegistry.register("hyoton/fubuki/gust", FubukiFx::gust);
    }

    private static final class Kaze extends BodyFx<JutsuZone> {
        private final FxStyle haze = FxStyle.tile("smoke", "noise").uvA(3, 0.8F).scrollA(0.012F, -0.075F).uvB(4, 1.2F).scrollB(-0.010F, -0.11F).calm(0.30F).ramp(Koori.KEMURI).heat(1.12F).glow(0).bloom(0.05F).lit(0.45F).edge(0, 0.26F).edgeSoft(0.24F).soft(0.9F);
        private final FxStyle line = FxStyle.tile("fude", "noise").uvA(1.2F, 0.8F).scrollA(-0.12F, 0).uvB(1.6F, 0.7F).scrollB(-0.15F, 0).calm(0.2F).ramp(Koori.YUKI).heat(1.35F).glow(0.05F).bloom(0.2F).lit(0.35F).edge(0.06F, 0.16F).edgeSoft(0.12F).soft(0.3F);
        private final FxStyle hebi = FxStyle.tile("smoke", "noise").uvA(1.4F, 0.6F).scrollA(-0.10F, 0).uvB(2.1F, 0.9F).scrollB(-0.13F, 0).calm(0.25F).ramp(Koori.YUKI).heat(1.2F).glow(0).lit(0.5F).edge(0.10F, 0.30F).edgeSoft(0.22F).soft(0.6F);
        private final FxPath path = new FxPath();
        private Vec3 f, fO, r = new Vec3(1, 0, 0), measured = Vec3.ZERO;
        private FxGround ground;
        private int stop = -1;

        Kaze(JutsuZone e) {
            super(e);
            LivingEntity o = e.owner();
            f = fO = o == null ? new Vec3(0, 0, 1) : o.getLookAngle();
            LoopSound.follow(e, "hyoton.fubuki.loop", 1.5F, () -> !e.ending()).fade(4, 12);
        }

        private boolean fp() {
            LivingEntity o = e.owner();
            return o != null && FxAnchor.firstPerson(o);
        }

        private Vec3 from(float partial) {
            LivingEntity o = e.owner();
            Vec3 at = o == null ? e.getPosition(partial).add(0, 1.27, 0) : o.getEyePosition(partial).subtract(0, 0.35, 0);
            return at.add(fO.lerp(f, partial).scale(0.4));
        }

        @Override
        protected void update() {
            fO = f;
            LivingEntity o = e.owner();
            if (o != null) f = f.lerp(o.getLookAngle(), 0.35).normalize();
            if (e.ending() && stop < 0) stop = age;
            if (stop >= 0) return;
            r = Math.abs(f.y) > 0.97 ? new Vec3(1, 0, 0) : new Vec3(0, 1, 0).cross(f).normalize();
            Vec3 at = from(1), up = f.cross(r);
            if (ground == null || at.distanceToSqr(measured) > 9) {
                ground = FxGround.around(c.level, at, 17);
                measured = at;
            }
            boolean fp = fp();
            float reach = (float) Math.min(Fubuki.REACH, 1 + age * 1.1);
            // 牡丹雪・粉雪・氷の粒。渦に乗って流れる
            for (int i = 0; i < 9; i++) {
                float s = 0.8F + (reach - 0.8F) * c.random.nextFloat() * 0.75F, a = c.rand(0, Mth.TWO_PI), q = (float) Math.sqrt(c.random.nextFloat()) * s * TAN;
                if (fp) q = Math.max(q, s * TAN * 0.35F);
                Vec3 side = r.scale(Mth.cos(a)).add(up.scale(Mth.sin(a))), turn = r.scale(-Mth.sin(a)).add(up.scale(Mth.cos(a)));
                Vec3 p = at.add(f.scale(s)).add(side.scale(q)), v = f.add(side.scale(TAN * 0.35)).add(turn.scale(0.35));
                if (i < 2) c.emit("ice_snowflake").ramp(Koori.SHIMO).glow(0.15F).lit(0.4F).at(p).dir(v, 10).speed(0.45F, 0.75F).drag(0.98F).turbulence(0.03F, 0.6F).life(10, 18).size(0.05F, 0.11F).tumble().rotation(0, 360).alpha(Curve.HOLD_FADE).burst(1);
                else c.emit(FxStyle.flare()).ramp(Koori.YUKI).heat(1.3F).glow(0.25F).bloom(0.2F).lit(0.4F).at(p).dir(v, 7).speed(0.65F, 1.15F).drag(0.98F).turbulence(0.025F, 0.5F).life(7, 14).size(0.022F, 0.05F).streak(1.6F).alpha(Curve.HOLD_FADE).burst(2);
            }
            // 先で膨らむ雪煙
            Vec3 tip = at.add(f.scale(reach * c.rand(0.55F, 0.95F))).add(r.scale(c.rand(-0.8F, 0.8F) * reach * TAN)).add(up.scale(c.rand(-0.6F, 0.5F) * reach * TAN));
            c.emit("smoke_billow").ramp(Koori.KEMURI).matte().glow(0).soft(1.4F).at(tip).dir(f, 16).speed(0.25F, 0.5F).drag(0.92F).life(12, 22).size(0.8F, 1.6F).sizeCurve(Curve.of(0, 0.4F, 0.4F, 1, 1, 1.45F)).alpha(fp ? 0.32F : 0.55F, Curve.of(0, 0, 0.2F, 1, 1, 0)).erode(Curve.of(0, 0, 0.5F, 0.2F, 1, 1)).rotation(-40, 40).burst(1);
            if (age % 6 == 3) {
                float s = c.rand(2, reach), a = c.rand(-1, 1) * TAN * s;
                Vec3 g = at.add(f.multiply(1, 0, 1).normalize().scale(s)).add(r.scale(a));
                Koori.hana(c, new Vec3(g.x, ground.height(g.x, g.z), g.z), c.rand(0.9F, 1.8F), 0, 7, 70);
            }
            if (age % 5 == 0) FxScreen.shake(0.10F, 7, at, 12);
            // 視界の縁から霜が張ってくる
            if (o == Minecraft.getInstance().player && age % 8 == 4) FxScreen.frost(Math.min(0.62F, 0.12F + age * 0.007F), 9, 26);
        }

        @Override
        public void render(FxDraw d, float partial) {
            float a = age + partial, te = stop < 0 ? 0 : a - stop, gone = CoreCurve.smooth(te / 15F);
            if (gone >= 1) return;
            boolean fp = fp();
            Vec3 at = from(partial), dir = fO.lerp(f, partial).normalize();
            float front = (float) Math.min(Fubuki.REACH, 1 + a * 1.15F), tail = te * 1.1F;
            // 雪煙の筒: 内と外が逆へ巻き、切れ間から向こうが覗く
            for (int k = 0; k < 3; k++) {
                float wide = 1.14F - 0.33F * k, ph = k * 2.1F, z0 = Math.max(fp ? 2.6F : 0.7F, tail);
                if (front - z0 < 1) break;
                d.at(at).standOn(dir).rotY(a * (k % 2 == 0 ? 4.5F : -6F)).lathe(haze.alpha((fp ? 0.26F : 0.62F) - 0.08F * k).erode(0.10F + 0.08F * k + 0.8F * gone), 36, 11, (u, v, o) -> {
                    float s = Mth.lerp(v, z0, front + 0.8F), lump = 1 + 0.11F * Mth.sin(u * 3 * Mth.TWO_PI + s * 0.9F - a * 0.6F + ph) + 0.05F * Mth.sin(u * 7 * Mth.TWO_PI - s * 1.4F + ph);
                    o.set((0.10F + s * TAN * wide) * lump, s, 1, 0.72F + 0.34F * v + 0.12F * Mth.sin(u * 2 * Mth.TWO_PI + ph));
                    o.erode = Mth.clamp(0.22F + 0.42F * Mth.sin(u * 2 * Mth.TWO_PI + s * 0.45F - a * 0.35F + ph) + 0.8F * v * v * v * v, 0, 1);
                });
            }
            // 渦を描く雪の筋
            Vec3 x = r, y = dir.cross(x);
            for (int i = 0; i < 13; i++) {
                float cyc = 15 + 4 * Koori.hash(i * 7), born = i * 1.6F, t = a - born;
                if (t < 0) continue;
                int turn = (int) (t / cyc);
                float q = t / cyc - turn, h = Koori.hash(i * 31 + turn * 17), s1 = 0.5F + (front + 1) * CoreCurve.out(q), len = 2.2F + 3.2F * h, ph = h * Mth.TWO_PI, off = 0.45F + 0.6F * Koori.hash(i * 13 + turn);
                if (te > 0 && t - te < turn * cyc) continue;
                path.clear();
                for (int j = 0; j <= 12; j++) {
                    float w = j / 12F, s = s1 - len * (1 - w);
                    if (s < (fp ? 1.6F : 0.4F)) continue;
                    float an = ph + s * 0.42F, rad = s * TAN * off;
                    Vec3 p = at.add(dir.scale(s)).add(x.scale(Mth.cos(an) * rad)).add(y.scale(Mth.sin(an) * rad));
                    path.add(p.x, p.y, p.z, (0.07F + 0.022F * s) * (float) Math.sin(Math.PI * Math.min(1, w * 0.92F + 0.08F)), (1 - q) * (1 - gone));
                }
                if (path.size() > 2) d.ribbon(line, path);
            }
            // 地を這う雪の蛇
            if (ground != null) {
                Vec3 flat = dir.multiply(1, 0, 1);
                if (flat.lengthSqr() > 0.05) {
                    flat = flat.normalize();
                    Vec3 side = new Vec3(-flat.z, 0, flat.x);
                    for (int i = 0; i < 9; i++) {
                        float lane = (i - 4) / 4.4F, ph = i * 1.7F, head = Math.min(front, 1 + Math.max(0, a - i % 3 * 3) * (0.9F + 0.25F * Koori.hash(i)));
                        path.clear();
                        for (int j = 0; j <= 18; j++) {
                            float s = Mth.lerp(j / 18F, Math.max(1.4F, tail), head);
                            double lat = lane * s * TAN + 0.35 * Mth.sin(s * 0.95F - a * 0.55F + ph) * Math.min(1, s / 4), px = at.x + flat.x * s + side.x * lat, pz = at.z + flat.z * s + side.z * lat;
                            double gy = ground.height(px, pz);
                            float near = Mth.clamp(1.6F - (float) Math.abs(at.y + dir.y * s - gy) / (1.0F + s * TAN), 0, 1), e1 = (float) Math.sin(Math.PI * Math.pow(j / 18.0, 0.7));
                            path.add(px, gy + 0.16 + 0.07 * Mth.sin(s * 1.7F - a * 0.8F + ph), pz, 0.16F + 0.028F * s, near * e1 * (1 - gone));
                        }
                        d.ribbon(hebi.alpha(fp ? 0.6F : 0.85F), path);
                    }
                }
            }
            if (te <= 0) d.warpHeat(at.add(dir.scale(Math.min(front, 5))), 3, 0.30F);
        }
    }

    /** 樹氷: 体の風上の面から、風へ向かって霜の羽が育つ。獲物が動けば一緒に動く */
    private static void juhyou(FxContext c) {
        if (!(c.entity() instanceof LivingEntity e)) return;
        FxCapture cap = FxCapture.entity(e, Minecraft.getInstance().getTimer().getGameTimeDeltaPartialTick(false));
        float[] f = cap.faces();
        if (f.length < 32) return;
        int seed = c.raw.seed() & 1023;
        Vec3 w = c.dir.multiply(1, 0.3, 1).normalize();
        Kata k = new Kata().sheet(1.6F);
        int made = 0, faces = f.length / 32;
        float[] born = new float[96];
        int[] end = new int[96];
        for (int n = 0; n < 900 && made < 96; n++) {
            int o = (int) (Koori.hash(seed + n * 5) * faces) * 32;
            float facing = -(f[o + 5] * (float) w.x + f[o + 6] * (float) w.y + f[o + 7] * (float) w.z);
            if (facing < 0.25F) continue;
            float a = Koori.hash(seed + n * 7), b = Koori.hash(seed + n * 11);
            float[] p = new float[3];
            for (int j = 0; j < 3; j++) p[j] = Mth.lerp(b, Mth.lerp(a, f[o + j], f[o + 8 + j]), Mth.lerp(a, f[o + 24 + j], f[o + 16 + j]));
            float l = (0.10F + 0.26F * Koori.hash(seed + n * 13)) * (0.5F + 0.5F * facing), h = 0.22F;
            Vector3f tip = new Vector3f(p[0] - (float) w.x * l + h * l * (Koori.hash(seed + n * 17) - 0.5F), p[1] - (float) w.y * l + l * 0.12F, p[2] - (float) w.z * l + h * l * (Koori.hash(seed + n * 19) - 0.5F));
            k.paint(1, 1.35F, 1).toge(new Vector3f(p[0], p[1], p[2]), tip, 0.030F + 0.10F * l, 4, 2, 0.35F, 0.5F, 0.010F, seed + n);
            born[made] = 2 + 34 * Koori.hash(seed + n * 23) + (p[1] < 0.5F ? 6 : 0);
            end[made++] = k.n;
        }
        if (made == 0) return;
        int total = made;
        float yaw0 = e.yBodyRot;
        FxStyle rime = FxStyle.tile("koori", "noise").uvB(0.6F, 0.6F).ramp(Koori.YUKI).heat(1.45F).glow(0.06F).bloom(0.2F).lit(0.35F).soft(0).edgeSoft(0.1F).solid(true);
        c.draw(170, (d, t, age) -> {
            if (e.isRemoved()) return;
            float gone = Math.max(CoreCurve.clamp((age - 148) / 22), e.isDeadOrDying() ? CoreCurve.clamp(e.deathTime / 10F) : 0);
            for (int i = 0, v = 0; i < total; i++) {
                float er = Math.max(1 - CoreCurve.out(CoreCurve.clamp((age - born[i]) / 14)), gone);
                for (; v < end[i]; v += 9) k.v[v + 8] = er;
            }
            d.at(e.getPosition(d.partial())).rotY(yaw0 - Mth.rotLerp(d.partial(), e.yBodyRotO, e.yBodyRot));
            Koori.facets(d, rime, k, new Vec3(0.4, 0.8, 0.4).normalize(), 0.6F);
        });
        c.every(60, i -> {
            if (i % 5 == 0 && !e.isRemoved()) c.emit(FxStyle.flare()).ramp(Koori.SHIMO).glow(1).bloom(1).lit(0).at(e.position().add(0, e.getBbHeight() * c.random.nextFloat(), 0).subtract(w.scale(0.3))).sphere(0.3F).speed(0, 0.02F).life(5, 10).size(0.04F, 0.09F).alpha(Curve.BELL).burst(2);
        });
    }

    /** 吹き終わり: 溜まった雪が一つの壁になって駆け抜け、後に静かな粉雪が残る */
    private static void gust(FxContext c) {
        Vec3 at = c.pos, f = c.dir.normalize(), r = Math.abs(f.y) > 0.97 ? new Vec3(1, 0, 0) : new Vec3(0, 1, 0).cross(f).normalize(), u = f.cross(r);
        boolean fp = c.entity() != null && FxAnchor.firstPerson(c.entity());
        FxStyle wall = FxStyle.tile("smoke", "noise").uvA(4, 1.1F).scrollA(0.01F, 0.05F).uvB(6, 1.5F).scrollB(-0.012F, 0.08F).calm(0.35F).ramp(Koori.YUKI).heat(1.25F).glow(0.03F).bloom(0.15F).lit(0.4F).edge(0, 0.22F).edgeSoft(0.18F).soft(0.7F);
        c.draw(16, (d, t, age) -> {
            for (int k = 0; k < 2; k++) {
                float s = 1 + 1.75F * age - k * 1.6F, big = 0.4F + s * TAN * 1.15F, ph = k * 2.7F, over = CoreCurve.smooth((s - 11) / 8);
                if (s < 1 || over >= 1) continue;
                d.at(at.add(f.scale(s))).standOn(f).rotY(age * (k == 0 ? 7 : -9)).lathe(wall.alpha(fp ? 0.55F : 0.95F).erode(0.04F + 0.96F * over), 48, 9, (q, v, o) -> {
                    float lump = 1 + 0.10F * Mth.sin(q * 5 * Mth.TWO_PI + ph + age * 0.7F) + 0.06F * Mth.sin(q * 11 * Mth.TWO_PI - ph), w = 0.12F + 0.88F * v;
                    o.set(big * w * lump, big * (0.7F * (1 - w * w) - (v > 0.8F ? (v - 0.8F) * 1.6F : 0)), 1, 0.62F + 0.6F * v);
                    o.erode = Mth.clamp((fp ? 0.9F : 0.30F) * (1 - v) + 0.18F * Mth.sin(q * 3 * Mth.TWO_PI + ph), 0, 1);
                });
                if (k == 0) d.warpRing(at.add(f.scale(s)), big * 1.3F, 0.75F, 0.18F, 0.7F * (1 - over));
            }
        });
        c.every(9, i -> {
            float s = 1.5F + 1.75F * i;
            for (int j = 0; j < 5; j++) {
                float a = j * 1.257F + i, q = s * TAN * c.rand(0.4F, 1);
                Vec3 p = at.add(f.scale(s)).add(r.scale(Mth.cos(a) * q)).add(u.scale(Mth.sin(a) * q));
                c.emit("smoke_billow").ramp(Koori.KEMURI).matte().glow(0).soft(1.4F).at(p).dir(f, 24).speed(0.3F, 0.7F).drag(0.9F).life(14, 28).size(0.6F + s * 0.05F, 1.1F + s * 0.09F).sizeCurve(Curve.of(0, 0.4F, 0.4F, 1, 1, 1.45F)).alpha(0.75F, Curve.HOLD_FADE).erode(Curve.of(0, 0, 0.5F, 0.15F, 1, 1)).rotation(-40, 40).burst(1);
                c.emit("ice_shard").ramp(Koori.USUI).glow(0.35F).bloom(0.4F).at(p).dir(f, 18).speed(0.6F, 1.2F).gravity(0.03F).drag(0.95F).bounce(0.2F).life(14, 28).size(0.05F, 0.13F).spin(-20, 20).rotation(0, 360).pickFrame().burst(2);
            }
        });
        // 余韻: 風が止み、舞い上がった粉雪がゆっくり降りる
        c.after(8, () -> {
            for (int i = 0; i < 14; i++) {
                float s = 1.5F + i;
                c.emit("ice_snowflake").ramp(Koori.SHIMO).glow(0.12F).lit(0.45F).at(at.add(f.scale(s)).add(0, 0.8 + s * 0.12, 0)).sphere(0.6F + s * TAN * 0.8F).speed(0, 0.03F).gravity(0.0022F).drag(0.95F).turbulence(0.006F, 0.5F).life(34, 62).size(0.04F, 0.09F).tumble().rotation(0, 360).alpha(Curve.of(0, 0, 0.2F, 1, 0.7F, 1, 1, 0)).burst(5);
            }
        });
        FxScreen.shake(0.55F, 10, at, 18);
        if (c.mine()) {
            FxScreen.radialBlur(0.30F, 9);
            FxScreen.frost(0.7F, 8, 30);
        }
    }
}
