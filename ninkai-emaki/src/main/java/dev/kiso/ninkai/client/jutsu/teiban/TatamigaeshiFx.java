package dev.kiso.ninkai.client.jutsu.teiban;

import dev.kiso.ninkai.client.fx.Curve;
import dev.kiso.ninkai.client.fx.FxCapture;
import dev.kiso.ninkai.client.fx.FxContext;
import dev.kiso.ninkai.client.fx.FxDraw;
import dev.kiso.ninkai.client.fx.FxEngine;
import dev.kiso.ninkai.client.fx.FxModel;
import dev.kiso.ninkai.client.fx.FxNode;
import dev.kiso.ninkai.client.fx.FxRamp;
import dev.kiso.ninkai.client.fx.FxRegistry;
import dev.kiso.ninkai.client.fx.FxScreen;
import dev.kiso.ninkai.client.fx.FxStyle;
import dev.kiso.ninkai.client.jutsu.CoreCurve;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import javax.annotation.Nullable;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

import static dev.kiso.ninkai.jutsu.pack.teiban.Tatamigaeshi.*;

/**
 * 忍法・畳返しの見た目。
 * 題: 座敷の畳。流れ: 掌から床へ、い草の目がさらさらと敷き広がる(4) → 三段六枚が「ばたん、ばたん」と立つ(6〜18) → 矢が刺さって震える → もう一度で、奥から順に敵の側へ倒れて埃が舞う。
 * 見せ場: 背丈の倍の畳がしなって立つ瞬間と、倒れた風圧。
 */
public final class TatamigaeshiFx {
    private static final FxRamp IGUSA = FxRamp.stops(0F, 0x4A4A1E, 0.3F, 0x7E8240, 0.6F, 0xB4B468, 0.82F, 0xD8D494, 1F, 0xF4EFC8);
    private static final FxRamp HOKORI = FxRamp.stops(0F, 0x6A5C44, 0.35F, 0x9C8C6C, 0.7F, 0xCDBF9C, 1F, 0xF0E6CC);
    private static final Map<Integer, Zashiki> IMA = new HashMap<>();
    private static final Map<Integer, Kaidan> KAIDAN = new HashMap<>();
    /** 模型の幅 16px を 1.5 ブロックに、長さ 32px を 3 ブロックに */
    private static final float OO = (float) HABA;

    private TatamigaeshiFx() {}

    public static void register() {
        FxRegistry.register("ninpo/tatamigaeshi/tatsu", c -> {
            if (c.entity() == null) return;
            Zashiki old = IMA.get(c.entity().getId());
            if (old != null && old.osu < 0) old.nokosazu();
            yuzuru(c.entity().getId());
            IMA.put(c.entity().getId(), FxEngine.add(new Zashiki(c)));
        });
        FxRegistry.register("ninpo/tatamigaeshi/kaidan", c -> {
            if (c.entity() == null) return;
            Zashiki old = IMA.get(c.entity().getId());
            if (old != null && old.osu < 0) old.nokosazu();
            yuzuru(c.entity().getId());
            KAIDAN.put(c.entity().getId(), FxEngine.add(new Kaidan(c)));
        });
        FxRegistry.register("ninpo/tatamigaeshi/otosu", c -> {
            Kaidan k = c.entity() == null ? null : KAIDAN.get(c.entity().getId());
            if (k != null && k.osu < 0) k.otosu(c);
        });
        FxRegistry.register("ninpo/tatamigaeshi/taosu", c -> {
            Zashiki z = ima(c);
            if (z != null && z.osu < 0) z.osu = z.t;
        });
        FxRegistry.register("ninpo/tatamigaeshi/sasaru", c -> {
            Zashiki z = ima(c);
            if (z != null && c.targetEntity() != null) z.sasaru(c);
        });
    }

    private static void yuzuru(int id) {
        Kaidan k = KAIDAN.get(id);
        if (k != null && k.osu < 0) k.kie = Math.min(k.kie, k.t + 2);
    }

    @Nullable
    private static Zashiki ima(FxContext c) {
        return c.entity() == null ? null : IMA.get(c.entity().getId());
    }

    /** 刺さった物: 畳の面の上の位置（右・上・刺さった向き） */
    private record Ya(FxCapture cap, FxStyle s, int dan, double x, double y, Vec3 zure, int itsu) {}

    private static final class Zashiki extends FxNode {
        final FxContext c;
        final Vec3 f, side;
        final Vec3[] jiku = new Vec3[DAN];
        final float[] nekase = new float[DAN];
        final FxModel ita = new FxModel("jutsu/tatami");
        final FxStyle s = ita.plain().lit(1);
        final List<Ya> ya = new ArrayList<>();
        final float[] furue = new float[DAN];
        int t, osu = -1, kie = NOKORU;

        Zashiki(FxContext c) {
            super(-1);
            this.c = c;
            f = c.dir.multiply(1, 0, 1).normalize();
            side = new Vec3(-f.z, 0, f.x);
            for (int k = 0; k < DAN; k++) {
                double y0 = c.param(k * 2, 0), y1 = c.param(k * 2 + 1, 0);
                jiku[k] = c.pos.add(f.scale(0.8 + NAGA * (k + 1))).add(0, y1 + 0.03, 0);
                nekase[k] = (float) Math.toDegrees(Math.atan2(y1 - y0, NAGA));
            }
        }

        /** 次の畳に場所をゆずる */
        void nokosazu() {
            kie = Math.min(kie, t + 2);
        }

        private int tatsuAt(int k) {
            return TATSU + k * AIDA;
        }

        private int taoruAt(int k) {
            return osu + OSU + (DAN - 1 - k) * OSU_AIDA;
        }

        @Override
        protected void tick() {
            t++;
            for (int k = 0; k < DAN; k++) furue[k] *= 0.80F;
            if (t == TATAKU) tataku();
            for (int k = 0; k < DAN; k++) {
                if (osu < 0 || t < osu) {
                    if (t == tatsuAt(k)) mekuru(k);
                    if (t == tatsuAt(k) + OKIRU) hatan(k);
                } else if (t == osu + OSU) {
                    if (k == 0) FxScreen.shake(0.3F, 6, c.pos, 16);
                } else if (t == taoruAt(k) + TAORERU) taoreta(k);
            }
            if (osu >= 0) kie = Math.min(kie, osu + OSU + 24);
            if (t == kie) for (int k = 0; k < DAN; k++) chiru(k);
            if (t > kie + 16) {
                kill();
                if (c.entity() != null) IMA.remove(c.entity().getId(), this);
            }
        }

        /** 0=寝ている 90=立っている 180=敵の側へ寝ている */
        private float kaku(int k, float a) {
            float tatsu = a - tatsuAt(k);
            if (osu >= 0 && a >= taoruAt(k)) {
                float x = (a - taoruAt(k)) / TAORERU;
                if (x < 1) return 90 + 90 * x * x * (0.55F + 0.45F * x);
                float b = a - taoruAt(k) - TAORERU;
                return 180 - 7 * Math.abs(Mth.sin(b * 0.62F)) * (float) Math.exp(-b * 0.34F);
            }
            if (tatsu <= 0) return -nekase[k];
            float x = tatsu / OKIRU;
            if (x < 1) return Mth.lerp(CoreCurve.out(x) * 0.5F + x * x * 0.5F, -nekase[k], 90);
            float b = tatsu - OKIRU;
            return 90 + 13 * Mth.sin(b * 0.95F) * (float) Math.exp(-b * 0.30F) + 3.5F * furue[k] * Mth.sin(a * 2.4F);
        }

        @Override
        protected void render(FxDraw d, float age) {
            float a = t + d.partial(), er = CoreCurve.smooth((a - kie) / 14F);
            if (a < TATAKU || er >= 1) return;
            for (int k = 0; k < DAN; k++) {
                float shiku = CoreCurve.smooth((a - TATAKU - k * 0.9F) / 2.4F); // 掌から奥へ、敷かれていく
                if (shiku <= 0) continue;
                float ang = kaku(k, a);
                for (int m = -1; m <= 1; m += 2) {
                    // 隣り合う二枚は、わずかに拍がずれて立つ
                    float an = ang + (a > tatsuAt(k) && a < tatsuAt(k) + 12 ? m * 2.2F * Mth.sin((a - tatsuAt(k)) * 0.8F) : 0);
                    // 模型は軸から手前へ伸びる。倒れきると裏が上になるので、厚みの分だけ持ち上げる
                    d.at(jiku[k].add(side.scale(m * HABA * 0.5)).add(0, 0.17 * OO * CoreCurve.smooth((an - 90) / 80F), 0)).face(f.scale(-1)).rotX(-an);
                    ita.draw(d, OO, s.erode(Math.max(er, 1 - shiku)));
                }
            }
            for (Ya y : ya) {
                float ang = kaku(y.dan, a);
                Vec3 n = f.scale(Mth.sin(ang * Mth.DEG_TO_RAD)).add(0, -Mth.cos(ang * Mth.DEG_TO_RAD), 0), up = f.scale(-Mth.cos(ang * Mth.DEG_TO_RAD)).add(0, Mth.sin(ang * Mth.DEG_TO_RAD), 0);
                float b = a - y.itsu;
                d.at(jiku[y.dan].add(side.scale(y.x)).add(up.scale(y.y)).add(n.scale(0.16))).move(y.zure.x, y.zure.y, y.zure.z);
                if (ang > 95) d.rotX(0);
                d.rotX(7 * Mth.sin(b * 2.6F) * (float) Math.exp(-b * 0.35F));
                d.captured(y.s.erode(er), y.cap);
            }
        }

        // ---------------------------------------------------- 節目

        private void tataku() {
            Vec3 te = c.pos.add(f.scale(0.8)).add(0, 0.05, 0);
            FxStyle ring = FxStyle.brushRing(0.84F, 0.09F).ramp(IGUSA).glow(0.05F).lit(0.7F);
            c.draw(9, (d, tt, age) -> d.at(te.add(0, 0.05, 0)).floor(ring.brush(1, 0.2F).erode(0.1F + 0.9F * tt), 0.5F + 1.5F * CoreCurve.out(tt), 0.5F + 1.5F * CoreCurve.out(tt)));
            c.emit("dust_kick").ramp(HOKORI).matte().soft(0.4F).at(te).ring(0.3F, 0.2F).outward().speed(0.08F, 0.18F).drag(0.86F).life(9, 16).size(0.2F, 0.4F).burst(8);
            FxScreen.shake(0.35F, 6, te, 14);
            // 敷かれていく畳の縁を、い草の筋が走る
            for (int m = -1; m <= 1; m++) {
                Vec3 o = te.add(side.scale(m * HABA));
                c.emit("suyari").ramp(IGUSA).glow(0.1F).lit(0.7F).at(o).line(jiku[DAN - 1].add(side.scale(m * HABA)), 0.08F).dir(f, 6).speed(0.12F, 0.30F).drag(0.88F).life(6, 11).size(0.10F, 0.2F).streak(1.2F).burst(9);
            }
        }

        /** 端が持ち上がる: 下から風と埃 */
        private void mekuru(int k) {
            Vec3 te = jiku[k].subtract(f.scale(NAGA)).add(0, 0.1, 0);
            c.emit("smoke_poof_small").ramp(HOKORI).matte().soft(0.5F).at(te).box((float) HABA * 0.9F, 0.05F, (float) HABA * 0.9F).dir(new Vec3(0, 1, 0).add(f.scale(0.5)), 24).speed(0.10F, 0.24F).drag(0.87F).life(10, 18).size(0.25F, 0.5F).erode(Curve.of(0, 0.05F, 0.4F, 0.3F, 1, 1)).rotation(-60, 60).burst(8);
            kuzu(te, f.scale(0.4).add(0, 1, 0), 9, 0.26F);
        }

        /** 立ちきって、ばたん */
        private void hatan(int k) {
            Vec3 o = jiku[k];
            FxStyle kaze = FxStyle.tile("smoke", "noise").uvA(3, 1).warp(0.4F).calm(0.6F).ramp(HOKORI).matte().soft(0.4F).edge(0.12F, 0.35F);
            c.draw(9, (d, tt, age) -> {
                Vec3 p = o.add(f.scale(0.4 + 1.6 * CoreCurve.out(tt))).add(0, 0.05, 0);
                d.at(p).face(f).move(0, 0.55, 0).rotX(-16).quad(kaze.erode(0.15F + 0.85F * tt).alpha(0.8F), (float) HABA * (1 + 0.2F * tt), 0.75F * (1 + 0.5F * tt));
            });
            c.emit("dust_kick").ramp(c.dustRamp(o)).matte().soft(0.4F).at(o.add(0, 0.06, 0)).box((float) HABA, 0.03F, 0.2F).dir(f.add(0, 0.2, 0), 40).speed(0.08F, 0.20F).drag(0.86F).life(10, 17).size(0.2F, 0.4F).burst(7);
            kuzu(o.add(0, NAGA * 0.9, 0), f.add(0, 0.5, 0), 8, 0.14F);
            FxScreen.shake(0.28F - 0.04F * k, 5, o, 14);
            furue[k] = Math.max(furue[k], 0.3F);
        }

        /** 敵の側へ倒れきる: 風圧が四方へ */
        private void taoreta(int k) {
            Vec3 mid = jiku[k].add(f.scale(NAGA * 0.5)).add(0, 0.08, 0);
            c.emit("smoke_billow").ramp(HOKORI).matte().soft(0.7F).at(mid).box((float) HABA, 0.05F, (float) HABA).outward().lift(0.03F).speed(0.14F, 0.30F).drag(0.85F).life(14, 26).size(0.4F, 0.8F).sizeCurve(Curve.of(0, 0.4F, 0.3F, 1, 1, 1.3F)).erode(Curve.of(0, 0.05F, 0.4F, 0.3F, 1, 1)).rotation(-50, 50).burst(9);
            kuzu(mid, new Vec3(0, 1, 0), 16, 0.30F);
            FxStyle ring = FxStyle.brushRing(0.86F, 0.08F).ramp(HOKORI).matte();
            c.draw(10, (d, tt, age) -> d.at(mid.add(0, 0.1, 0)).floor(ring.brush(1, 0.1F * k).erode(0.1F + 0.9F * tt), 1.6F + 1.9F * CoreCurve.out(tt), 1.6F + 1.9F * CoreCurve.out(tt)));
            FxScreen.shake(0.5F, 8, mid, 20);
        }

        /** い草の切れ端 */
        private void kuzu(Vec3 at, Vec3 dir, int n, float v) {
            c.emit("matsuba").ramp(IGUSA).matte().at(at).box((float) HABA * 0.9F, 0.1F, 0.4F).dir(dir, 40).speed(v * 0.5F, v).drag(0.92F).gravity(0.014F).turbulence(0.012F, 0.7F).life(22, 42).size(0.05F, 0.11F).tumble().pickFrame().erode(Curve.of(0, 0, 0.75F, 0, 1, 1)).burst(n);
        }

        private void chiru(int k) {
            Vec3 mid = jiku[k].add(osu >= 0 ? f.scale(NAGA * 0.5) : new Vec3(0, NAGA * 0.5, 0));
            for (int n = 0; n < 3; n++) kuzu(mid.add(side.scale((n - 1) * 0.8)), new Vec3(0, 1, 0), 8, 0.12F);
        }

        /** 矢や手裏剣が刺さって震える */
        void sasaru(FxContext x) {
            Entity e = x.targetEntity();
            FxCapture cap = FxCapture.entity(e, 1);
            int k = Mth.clamp(Math.round(x.param(0, 0)), 0, DAN - 1);
            Vec3 d = x.pos.subtract(jiku[k]);
            furue[k] = 1;
            Vec3 at = x.pos.add(f.scale(0.12));
            c.emit(FxStyle.spark()).ramp(IGUSA).glow(0.1F).lit(0.7F).at(at).sphere(0.03F).dir(f, 50).speed(0.10F, 0.24F).drag(0.86F).life(5, 10).size(0.02F, 0.035F).streak(1.6F).burst(7);
            kuzu(at, f.add(0, 0.3, 0), 4, 0.14F);
            if (cap.isEmpty() || cap.texture == null) return;
            FxStyle s = FxStyle.texture(cap.texture).lit(1);
            ya.add(new Ya(cap, s, k, d.dot(side), Mth.clamp(d.y, 0.1, NAGA - 0.1), new Vec3(0, -e.getBbHeight() * 0.5, 0), t));
        }
    }

    // ------------------------------------------------------------ 壁の階段

    /** い草の切れ端 */
    private static void kuzu(FxContext c, Vec3 at, Vec3 dir, int n, float v) {
        c.emit("matsuba").ramp(IGUSA).matte().at(at).box((float) HABA * 0.45F, 0.1F, (float) HABA * 0.45F).dir(dir, 40).speed(v * 0.5F, v).drag(0.92F).gravity(0.014F).turbulence(0.012F, 0.7F).life(22, 42).size(0.05F, 0.11F).tumble().pickFrame().erode(Curve.of(0, 0, 0.75F, 0, 1, 1)).burst(n);
    }

    /** 壁に貼りついて敷かれた畳が、下の辺から跳ね上がって棚になる。落とす時は上から順に外れる */
    private static final class Kaidan extends FxNode {
        final FxContext c;
        final Vec3 w;
        final Vec3[] ne;
        final float[] taka, furue;
        final FxModel ita = new FxModel("jutsu/tatami");
        final FxStyle s = ita.plain().lit(1);
        int t, osu = -1, kie = NOKORU;

        Kaidan(FxContext c) {
            super(-1);
            this.c = c;
            w = c.dir.multiply(1, 0, 1).normalize();
            ne = new Vec3[Mth.clamp(Math.round(c.param(0, 0)), 0, KAI)];
            taka = new float[ne.length];
            furue = new float[ne.length];
            for (int i = 0; i < ne.length; i++) ne[i] = c.pos.add(c.param(1 + i * 3, 0), c.param(2 + i * 3, 0), c.param(3 + i * 3, 0));
        }

        void otosu(FxContext x) {
            osu = t;
            for (int i = 0; i < ne.length; i++) taka[i] = x.param(i, 1);
        }

        private int deru(int i) {
            return TATSU + i * KAI_AIDA;
        }

        private int hazure(int i) {
            return osu + OSU + (ne.length - 1 - i) * KAI_AIDA;
        }

        private Vec3 naka(int i) {
            return ne[i].add(w.scale(NAGA / 2));
        }

        @Override
        protected void tick() {
            t++;
            for (int i = 0; i < ne.length; i++) furue[i] *= 0.82F;
            if (t == TATAKU) {
                Vec3 te = c.pos.add(0, 1.25, 0).add(w.scale(-1)).add(w.scale(ne[0].subtract(c.pos).dot(w) + 1));
                FxStyle ring = FxStyle.brushRing(0.84F, 0.09F).ramp(IGUSA).glow(0.05F).lit(0.7F);
                c.draw(9, (d, tt, age) -> d.at(te.add(w.scale(0.06))).face(w).quad(ring.brush(1, 0.2F).erode(0.1F + 0.9F * tt), 0.5F + 1.3F * CoreCurve.out(tt), 0.5F + 1.3F * CoreCurve.out(tt)));
                c.emit("dust_kick").ramp(HOKORI).matte().soft(0.4F).at(te).sphere(0.2F).dir(w, 60).speed(0.08F, 0.18F).drag(0.86F).life(9, 16).size(0.2F, 0.4F).burst(7);
                // 壁の上を、い草の筋が階段の形に走る
                for (int i = 0; i < ne.length; i++) c.emit("suyari").ramp(IGUSA).glow(0.1F).lit(0.7F).at(ne[i].add(w.scale(0.08)).add(0, -0.7, 0)).sphere(0.3F).dir(new Vec3(0, 1, 0), 8).speed(0.12F, 0.26F).drag(0.88F).life(6, 11).size(0.10F, 0.2F).streak(1.2F).burst(3);
                FxScreen.shake(0.35F, 6, te, 14);
            }
            for (int i = 0; i < ne.length; i++) {
                if (osu < 0) {
                    if (t == deru(i)) kuzu(c, ne[i].add(w.scale(0.3)).add(0, -1.4, 0), w.add(0, 0.6, 0), 5, 0.22F);
                    if (t == deru(i) + OKIRU) {
                        Vec3 m = naka(i);
                        furue[i] = 1;
                        c.emit("dust_kick").ramp(HOKORI).matte().soft(0.4F).at(ne[i].add(w.scale(0.2))).box((float) HABA * 0.45F, 0.05F, 0.1F).dir(new Vec3(0, -1, 0).add(w), 40).speed(0.05F, 0.14F).drag(0.88F).life(10, 17).size(0.16F, 0.32F).burst(5);
                        kuzu(c, m.add(w.scale(1.2)), w.add(0, 0.3, 0), 4, 0.14F);
                        FxScreen.shake(0.16F, 4, m, 10);
                    }
                } else {
                    if (t == hazure(i)) c.emit("dust_kick").ramp(HOKORI).matte().soft(0.4F).at(ne[i].add(w.scale(0.15))).box((float) HABA * 0.45F, 0.05F, 0.1F).dir(w, 50).speed(0.04F, 0.12F).drag(0.88F).life(9, 15).size(0.16F, 0.3F).burst(5);
                    if (t == hazure(i) + otiru(taka[i])) {
                        Vec3 g = naka(i).add(0, 0.08 - taka[i], 0);
                        c.emit("smoke_billow").ramp(HOKORI).matte().soft(0.7F).at(g).box((float) HABA * 0.7F, 0.05F, (float) HABA * 0.7F).outward().lift(0.03F).speed(0.12F, 0.26F).drag(0.85F).life(14, 24).size(0.35F, 0.7F).sizeCurve(Curve.of(0, 0.4F, 0.3F, 1, 1, 1.3F)).erode(Curve.of(0, 0.05F, 0.4F, 0.3F, 1, 1)).rotation(-50, 50).burst(6);
                        kuzu(c, g, new Vec3(0, 1, 0), 8, 0.26F);
                        FxScreen.shake(0.35F, 6, g, 16);
                    }
                }
            }
            if (osu >= 0 && t == osu + OSU + 40) kie = Math.min(kie, t);
            if (t == kie) for (int i = 0; i < ne.length; i++) kuzu(c, naka(i).add(0, osu >= 0 ? -taka[i] : 0, 0), new Vec3(0, 1, 0), 7, 0.12F);
            if (t > kie + 16 || ne.length == 0) {
                kill();
                if (c.entity() != null) KAIDAN.remove(c.entity().getId(), this);
            }
        }

        @Override
        protected void render(FxDraw d, float age) {
            float a = t + d.partial(), er = CoreCurve.smooth((a - kie) / 14F);
            if (a < TATAKU || er >= 1) return;
            for (int i = 0; i < ne.length; i++) {
                float shiku = CoreCurve.smooth((a - TATAKU - i * 0.7F) / 2.4F);
                if (shiku <= 0) continue;
                float x = (a - deru(i)) / OKIRU, b = a - deru(i) - OKIRU;
                // -90=壁に貼りついて垂れている 0=棚
                float an = x <= 0 ? -90 : x < 1 ? Mth.lerp(CoreCurve.out(x) * 0.5F + x * x * 0.5F, -90, 0) : 9 * Mth.sin(b * 0.95F) * (float) Math.exp(-b * 0.30F) + 1.5F * furue[i] * Mth.sin(a * 2.4F);
                double y = 0, tilt = 0;
                if (osu >= 0 && a > hazure(i)) {
                    float o = a - hazure(i), T = otiru(taka[i]), k = Math.min(1, o / T);
                    y = -taka[i] * k * k;
                    // 付け根が先に外れて、少しおじぎをしながら落ち、床で跳ねて収まる
                    an = k < 1 ? -16 * Mth.sin(k * Mth.PI) : 0;
                    float h = o - T;
                    if (h > 0) y += 0.16 * Math.abs(Mth.sin(h * 0.7F)) * Math.exp(-h * 0.35F);
                }
                d.at(ne[i].add(0, y - ATUSA + 0.01, 0)).face(w).rotX(-an);
                ita.draw(d, OO, s.erode(Math.max(er, 1 - shiku)));
            }
        }
    }
}
