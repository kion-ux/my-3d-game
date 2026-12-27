package dev.kiso.ninkai.client.jutsu.mokuton;

import dev.kiso.ninkai.client.fx.FxContext;
import dev.kiso.ninkai.client.fx.FxDraw;
import dev.kiso.ninkai.client.fx.FxGround;
import dev.kiso.ninkai.client.fx.FxModel;
import dev.kiso.ninkai.client.fx.FxRamp;
import dev.kiso.ninkai.client.fx.FxRegistry;
import dev.kiso.ninkai.client.fx.FxScreen;
import dev.kiso.ninkai.client.fx.FxStyle;
import dev.kiso.ninkai.client.jutsu.BodyFx;
import dev.kiso.ninkai.client.jutsu.CoreCurve;
import dev.kiso.ninkai.client.model.BoneSources;
import dev.kiso.ninkai.combat.Targets;
import dev.kiso.ninkai.combat.entity.JutsuZone;
import dev.kiso.ninkai.jutsu.pack.mokuton.Takageta;
import dev.kiso.ninkai.sound.NkSounds;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

/**
 * 高下駄の見た目。
 * 題: 桐の白木と朱の鼻緒。望遠鏡のように入れ子で伸びる一本歯と、踏み鳴らすと地面から起き上がる歯の輪。
 * 歩みは嘘をつかない: 歯の先は地に着いた所から動かず、体のほうがその上を越えていく。着くたびに、右がカラン、左がコロン。
 */
final class GetaFx {
    private static final FxRamp KIKUZU = FxRamp.stops(0F, 0x3A2416, 0.4F, 0x8A5C34, 0.75F, 0xD0A060, 1F, 0xF8E4B0);
    private static final float FUSHI = 9 / 16F, DAI = 2.6F / 16;

    private GetaFx() {}

    static void register() {
        TakagetaAruki.init();
        FxRegistry.registerEntity("mokuton/takageta/geta", (JutsuZone e) -> new Haku(e));
        FxRegistry.register("mokuton/takageta/wa", GetaFx::wa);
    }

    private static final class Ashi {
        Vec3 sakiO = Vec3.ZERO, saki = Vec3.ZERO;
        boolean tsuku;
        int fumikae;
    }

    /** 履いている間の下駄 */
    private static final class Haku extends BodyFx<JutsuZone> {
        private final FxModel dai = new FxModel("jutsu/takageta"), ha = new FxModel("jutsu/takageta_ha");
        private final FxStyle hada = dai.plain().lit(0.9F).soft(0), ki = ha.plain().lit(0.9F).soft(0);
        private final Ashi[] ashi = {new Ashi(), new Ashi()};
        private Vec3 last;
        private boolean pata;

        Haku(JutsuZone e) {
            super(e);
        }

        private Entity who() {
            Entity h = e.host();
            return h != null ? h : e.owner();
        }

        private static float yawOf(Entity h, float p) {
            return h instanceof LivingEntity l ? Mth.rotLerp(p, l.yBodyRotO, l.yBodyRot) : h.getViewYRot(p);
        }

        /** 足の裏の真ん中。i=0 右 / 1 左 */
        private static Vec3 ura(Entity h, int i, float p) {
            return BoneSources.pos(h, i == 0 ? "shin_r" : "shin_l", p, 0, -6, 0);
        }

        private double yuka(Vec3 p, double or) {
            double y = Targets.groundY(c.level, p.x, p.y - 0.15, p.z, 1, 7);
            return Double.isNaN(y) ? or : y;
        }

        @Override
        protected void update() {
            Entity h = who();
            if (h == null) return;
            Vec3 at = h.position(), v = last == null ? Vec3.ZERO : at.subtract(last);
            last = at;
            if (v.lengthSqr() > 9) v = Vec3.ZERO;
            Vec3 way = v.multiply(1, 0, 1);
            Vec3[] u = {ura(h, 0, 1), ura(h, 1, 1)};
            double hikui = Math.min(u[0].y, u[1].y);
            for (int i = 0; i < 2; i++) {
                Ashi a = ashi[i];
                double yuka = yuka(u[i], at.y - Takageta.TAKASA);
                boolean chuu = u[i].y - yuka > Takageta.TAKASA + 0.75;
                Vec3 saki = u[i].add(way.scale(3.4));
                Vec3 yoko = u[i].subtract(u[1 - i]).multiply(1, 0, 1);
                if (yoko.lengthSqr() > 1.0E-4) saki = saki.add(yoko.normalize().scale(0.10));
                saki = new Vec3(saki.x, yuka(new Vec3(saki.x, u[i].y, saki.z), yuka), saki.z);
                a.sakiO = a.saki;
                if (age == 0) {
                    a.saki = a.sakiO = saki;
                    a.tsuku = true;
                    c.emit("smoke_poof_small").ramp(KIKUZU).matte().soft(0.5F).at(saki.add(0, 0.1, 0)).ring(0.3F, 0.1F).outward().speed(0.03F, 0.09F).drag(0.86F).life(8, 15).size(0.16F, 0.32F).burst(5);
                    continue;
                }
                if (chuu) { // 宙: 歯は足の下へまっすぐ、動きに少し遅れる
                    a.saki = a.saki.add(v).lerp(u[i].add(-v.x * 1.2, -Takageta.TAKASA, -v.z * 1.2), 0.5);
                    a.tsuku = false;
                    continue;
                }
                double zure = a.saki.subtract(u[i]).horizontalDistance();
                if (a.fumikae > 0) a.fumikae--;
                boolean ageru = u[i].y - hikui > 0.075 && way.length() > 0.04;
                if (a.tsuku && !ageru && zure > 0.95) a.fumikae = 3; // 体に置いていかれた: 踏み替える
                if (a.tsuku && !ageru && way.length() < 0.04 && zure > 0.42 && ashi[1 - i].tsuku) a.fumikae = 3;
                if (ageru || a.fumikae > 0) {
                    a.tsuku = false;
                    Vec3 to = saki.add(0, 0.30, 0);
                    a.saki = a.saki.add(way.scale(0.6)).lerp(to, 0.5);
                } else if (!a.tsuku) {
                    a.tsuku = true;
                    a.saki = saki;
                    if (!e.ending()) oto(i, saki, way.length());
                } else a.saki = new Vec3(a.saki.x, yuka(new Vec3(a.saki.x, u[i].y, a.saki.z), a.saki.y), a.saki.z);
            }
            if (e.ending() && !pata && hikui - yuka(u[0], hikui - 9) < 0.35) {
                pata = true;
                c.emit("smoke_poof_small").ramp(KIKUZU).matte().soft(0.5F).at(at.add(0, 0.1, 0)).ring(0.4F, 0.1F).outward().speed(0.05F, 0.12F).drag(0.86F).life(8, 16).size(0.2F, 0.4F).burst(8);
                Te.leaves(c, "leaf_1", Te.AO).at(at.add(0, 0.2, 0)).ring(0.4F, 0.1F).upward(40).speed(0.05F, 0.14F).life(16, 30).size(0.06F, 0.12F).burst(5);
            }
        }

        /** 右がカラン、左がコロン */
        private void oto(int i, Vec3 p, double speed) {
            c.level.playLocalSound(p.x, p.y, p.z, NkSounds.of(i == 0 ? "mokuton.takageta.karan" : "mokuton.takageta.koron"), SoundSource.PLAYERS, 0.55F + (float) Math.min(0.4, speed), 0.96F + 0.08F * c.random.nextFloat(), false);
            c.emit("smoke_poof_small").ramp(Te.DUST).matte().soft(0.5F).at(p.add(0, 0.08, 0)).ring(0.16F, 0.08F).outward().speed(0.02F, 0.07F).drag(0.84F).life(7, 13).size(0.12F, 0.24F).burst(3);
        }

        @Override
        public void render(FxDraw d, float partial) {
            Entity h = who();
            if (h == null || age == 0) return;
            float kieru = e.ending() ? CoreCurve.clamp((e.endAge(partial) - 5) / 4F) : 0;
            if (kieru >= 1) return;
            float yaw = yawOf(h, partial);
            for (int i = 0; i < 2; i++) {
                Vec3 u = ura(h, i, partial), s = ashi[i].sakiO.lerp(ashi[i].saki, partial), jiku = u.subtract(s);
                double nagasa = jiku.length();
                if (nagasa < 0.12 || jiku.y < 0.05) {
                    jiku = new Vec3(0, 1, 0);
                    nagasa = 0.12;
                } else jiku = jiku.scale(1 / nagasa);
                float soto = i == 0 ? -9 : 9, l = (float) Math.max(0, nagasa - DAI), futosa = Math.max(1, l / (FUSHI * 3.9F)), kuri = Math.max(0, (l - FUSHI * futosa) / 3);
                d.push().at(u).litFrom(u.add(0, 0.5, 0)).standOn(jiku).rotY(-yaw + soto);
                dai.draw(d, 1, hada.erode(kieru));
                if (l > 0.05F) for (int k = 0; k < 4; k++) {
                    float hoso = 1 - 0.055F * k, naga = Math.min(1, l / FUSHI);
                    d.push().move(0, -DAI - kuri * k, 0).scale(hoso, futosa * naga, hoso);
                    ha.draw(d, 1, ki.erode(kieru));
                    d.pop();
                    if (kuri <= 0) break;
                }
                d.pop();
            }
        }
    }

    /** 踏み鳴らし: 歯の輪が三重に、外へ向かってカタカタと起き上がって寝る */
    private static void wa(FxContext c) {
        Vec3 at = c.pos;
        float power = c.scale, r = Takageta.WA * (0.6F + 0.4F * power);
        FxModel ha = new FxModel("jutsu/takageta_ha");
        FxStyle ki = ha.plain().lit(0.9F).soft(0);
        FxGround g = c.ground(6);
        int n = power > 0.6F ? 4 : 3;
        c.draw(24, (d, t, age) -> {
            for (int w = 0; w < n; w++) {
                float rr = r * (w + 0.9F) / n, a = age - rr / Takageta.HAYASA + 1.4F;
                if (a <= 0 || a > 11) continue;
                float okiru = CoreCurve.back(CoreCurve.clamp(a / 2.6F)), neru = CoreCurve.in(CoreCurve.clamp((a - 5) / 5F));
                int k = 6 + 6 * w;
                for (int i = 0; i < k; i++) {
                    float q = Mth.TWO_PI * (i + 0.5F * (w % 2)) / k, zure = 0.10F * (Te.hash(w * 31 + i) - 0.5F), size = (0.72F + 0.14F * w) * (0.9F + 0.25F * Te.hash(w * 17 + i));
                    double x = at.x + Mth.sin(q) * (rr + zure), z = at.z + Mth.cos(q) * (rr + zure), y = g.height(x, z);
                    float dasu = FUSHI * size * (okiru - 1.15F * neru);
                    if (dasu <= 0.01F) continue;
                    // 逆さに起こす: 朱の帯が上に来る
                    d.push().at(x, y + dasu, z).litFrom(new Vec3(x, y + 0.6, z)).rotY(q * Mth.RAD_TO_DEG).move(0, -dasu, 0).rotX(8 + 26 * neru).move(0, dasu - FUSHI * size, 0).rotX(180);
                    ha.draw(d, size, ki);
                    d.pop();
                }
            }
        });
        FxStyle dust = FxStyle.tile("smoke", "noise").uvA(9, 0.8F).uvB(12, 1).warp(0.3F).ramp(KIKUZU).matte().alpha(0.75F).edgeSoft(0.4F);
        c.draw(11, (d, t, k) -> d.groundRing(dust.erode(0.4F + 0.6F * t), at, 0.4F + r * CoreCurve.out(t) * 0.86F, 0.9F + r * CoreCurve.out(t) * 1.05F, 0.55F * (1 - t) + 0.05F, g));
        c.debris(at.add(0, 0.2, 0), new Vec3(0, 1, 0), 58, 0.28F, Math.round(6 + 8 * power), 0.16F);
        for (int w = 0; w < n; w++) {
            float rr = r * (w + 0.9F) / n;
            c.after(Math.max(0, (int) (rr / Takageta.HAYASA - 1)), () -> c.emit("smoke_poof_small").ramp(Te.DUST).matte().soft(0.5F).at(at.add(0, 0.12, 0)).ring(rr, 0.15F).upward(40).speed(0.02F, 0.08F).drag(0.86F).life(8, 15).size(0.16F, 0.34F).burst(Math.round(5 + 4 * rr)));
        }
        FxScreen.shake(0.18F + 0.32F * power, 7, at, 16);
    }
}
