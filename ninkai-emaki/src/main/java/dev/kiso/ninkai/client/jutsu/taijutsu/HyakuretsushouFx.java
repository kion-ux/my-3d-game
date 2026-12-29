package dev.kiso.ninkai.client.jutsu.taijutsu;

import dev.kiso.ninkai.client.fx.Curve;
import dev.kiso.ninkai.client.fx.FxAnchor;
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
import dev.kiso.ninkai.client.model.NkClock;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;

/**
 * 体術・百裂掌の見た目。
 * 題: 手が足りないなら、描き足せばいい。
 * 流れ: 肩から墨の腕が次々に生えて、扇のように掌を打ち込む → 打点に骨の白の花がひらき、墨の手形が宙に残って増えていく → 放すと腕がすべて体へ吸い込まれ、
 *   両の掌が打ち込まれた瞬間、手形の群れが相手を突き抜けて背の向こうで輪になって散り、大きな墨の手形が二つ、宙に押される。
 * 見せ場: 溜まった手形が、締めの一打でいっせいに抜ける所。
 */
final class HyakuretsushouFx {
    private static final Map<Integer, Te> IMA = new HashMap<>();
    /** 気の色。骨の白から淡い金 */
    private static final FxRamp KI = FxRamp.stops(0F, 0x7A5A2E, 0.3F, 0xC89A54, 0.6F, 0xF2D9A0, 0.85F, 0xFFF4DC, 1F, 0xFFFFFF);
    /** 水をたっぷり含ませた、いちばん淡い墨 */
    private static final FxRamp ASAZUMI = FxRamp.stops(0F, 0x5A5660, 0.35F, 0x9A948F, 0.7F, 0xD8CFBC, 1F, 0xFFF8E8);
    private static final int UDE = 16, KATA = 64;
    /** 腕ひとつが伸びて戻るまで（tick） */
    private static final float MAWARI = 5.2F;

    private HyakuretsushouFx() {}

    static void register() {
        FxRegistry.register("taijutsu/hyakuretsushou/hajimeru", c -> {
            if (c.entity() == null) return;
            Te n = new Te(c, c.entity());
            Te was = IMA.put(n.id, n);
            if (was != null) was.kill();
            FxEngine.add(n);
            Sumi.kickDust(c, c.entity().position(), c.dir.scale(-1), 0.9F, 6);
        });
        FxRegistry.register("taijutsu/hyakuretsushou/utu", c -> {
            Te n = c.entity() == null ? null : IMA.get(c.entity().getId());
            if (n != null) n.utu(c);
        });
        FxRegistry.register("taijutsu/hyakuretsushou/tameru", c -> {
            Te n = c.entity() == null ? null : IMA.get(c.entity().getId());
            if (n != null) n.tameta = n.t;
        });
        FxRegistry.register("taijutsu/hyakuretsushou/sime", c -> {
            Te n = c.entity() == null ? null : IMA.get(c.entity().getId());
            if (n != null) n.simeru(c);
        });
    }

    private static float hash(int n) {
        float x = Mth.sin(n * 12.9898F) * 43758.547F;
        return x - Mth.floor(x);
    }

    private static final class Te extends FxNode {
        final FxContext c;
        final int id;
        final Entity me;
        final boolean own;
        final FxModel ude = new FxModel("jutsu/zan_ude");
        final FxCapture kata = new FxCapture();
        final FxStyle sumi = ude.skin(Sumi.INK).lit(0.6F).soft(0.12F), usu = ude.skin(Sumi.USUZUMI).lit(0.7F).soft(0.12F), asa = ude.skin(ASAZUMI).lit(0.7F).soft(0.12F), tegata = FxStyle.sprite("tegata").ramp(Sumi.INK).glow(0).bloom(0).lit(0.7F), siro = FxStyle.sprite("tegata").ramp(KI).heat(1.5F).glow(0.5F).bloom(0.4F).lit(0);
        /** 手形: 相手の中心からのずれ・回り・大きさ・押された時 */
        final float[][] te = new float[KATA][6];
        int n, t, tameta = -1, simeta = -1, saigo;
        boolean totta;
        Entity mato;
        Vec3 dir, dir0, at, sime = Vec3.ZERO;
        float tuyosa = 1;

        Te(FxContext c, Entity me) {
            super(-1);
            this.c = c;
            this.me = me;
            id = me.getId();
            own = FxAnchor.firstPerson(me);
            dir = dir0 = c.dir.lengthSqr() < 0.01 ? new Vec3(0, 0, 1) : c.dir.normalize();
            at = me.position().add(0, 1.15, 0).add(dir.scale(1.6));
        }

        /** 相手の今の中心（手形の寄る辺） */
        private Vec3 moto(float p) {
            return mato == null || mato.isRemoved() ? at : mato.getPosition(p).add(0, mato.getBbHeight() * 0.5, 0).subtract(dir.scale(mato.getBbWidth() * 0.5 + 0.05));
        }

        void utu(FxContext k) {
            saigo = t;
            at = k.pos;
            dir = k.dir.lengthSqr() < 0.01 ? dir : k.dir.normalize();
            int i = Math.round(k.param(0, 1)), e = Math.round(k.param(1, -1));
            mato = e < 0 ? null : c.level.getEntity(e);
            if (mato == null) return;
            float h = k.param(3, 1), an = i * 2.399F, r = 0.62F * Mth.sqrt(hash(i * 3 + 1));
            float[] q = te[n++ % KATA];
            q[0] = Mth.cos(an) * r * (0.75F + 0.35F * h);
            q[1] = Mth.sin(an) * r * h;
            q[2] = -0.10F - 0.34F * hash(i + 70);
            q[3] = 70 * (hash(i + 30) - 0.5F) + (k.param(2, 1) > 0 ? 8 : -8);
            q[4] = (0.17F + 0.06F * hash(i + 50)) * (k.param(2, 1) > 0 ? 1 : -1);
            q[5] = t;
            Vec3 s = new Vec3(-dir.z, 0, dir.x), p = k.pos.add(s.scale(q[0])).add(0, q[1], 0);
            // 気の花がひらく
            FxStyle hana = FxStyle.sprite("ki_hana").ramp(KI).heat(1.25F).glow(0.42F).bloom(0.35F).lit(0).bias(0.3F);
            float mawari = 45 * hash(i), oo = (0.19F + 0.09F * hash(i + 9)) * (own ? 0.75F : 1);
            Vec3 f = dir;
            c.draw(7, (d, u, a) -> d.at(p.subtract(f.scale(0.22))).face(f.scale(-1)).rotZ(mawari + 26 * CoreCurve.out(u)).quad(hana.erode(CoreCurve.clamp(u * 1.5F - 0.5F)), oo * (0.35F + 0.85F * CoreCurve.out(u * 1.6F)), oo * (0.35F + 0.85F * CoreCurve.out(u * 1.6F))));
            c.emit("water_droplet").ramp(Sumi.INK).matte().lit(0.3F).at(p).sphere(0.08F).dir(f.add(0, 0.2, 0), 62).speed(0.10F, 0.30F).gravity(0.035F).drag(0.92F).life(6, 13).size(0.025F, 0.075F).sizeCurve(Curve.SHRINK).streak(0.6F).pickFrame().burst(own ? 2 : 4);
            if (i % 5 == 0) Sumi.ring(c, 0, p, f, 0.25F, 0.95F, 0.45F, 6, 0.7F);
        }

        void simeru(FxContext k) {
            simeta = t;
            if (tameta < 0) tameta = t - 4;
            tuyosa = k.param(0, 1);
            boolean atatta = k.param(1, 0) > 0.5F;
            sime = k.pos;
            dir = k.dir.lengthSqr() < 0.01 ? dir : k.dir.normalize();
            Vec3 f = dir, p = sime;
            FxScreen.shake(0.35F + 0.55F * tuyosa, 9, p, 32);
            if (atatta) Sumi.flash(c, p.subtract(f.scale(0.45)), f, (0.55F + 0.40F * tuyosa) * (own ? 0.7F : 1), true);
            for (int i = 0; i < 3; i++) Sumi.ring(c, 1 + i * 2, p.add(f.scale(0.5 + i * 0.9)), f, 0.4F, (1.3F + 0.75F * i) * (0.6F + 0.5F * tuyosa), 1.3F, 9, 0.95F - 0.2F * i);
            // 背の向こうの宙に、大きな墨の手形が二つ
            FxStyle b = FxStyle.sprite("tegata").ramp(Sumi.INK).glow(0).bloom(0).lit(0.6F), b2 = FxStyle.sprite("tegata").ramp(KI).heat(1.4F).glow(0.5F).bloom(0.45F).lit(0);
            Vec3 s = new Vec3(-f.z, 0, f.x);
            float oo = 0.75F + 0.55F * tuyosa;
            for (int i = -1; i <= 1; i += 2) {
                int q = i;
                c.draw(1, 20, (d, u, a) -> {
                    float w = oo * (0.55F + 0.45F * CoreCurve.back(CoreCurve.clamp(a / 3))) * (1 + 0.10F * u);
                    Vec3 o = p.add(f.scale(1.0 + 1.5 * CoreCurve.out(u * 1.4F))).add(s.scale(0.62 * oo * q)).add(0, 0.16 * oo * q, 0);
                    d.at(o).face(f.scale(-1)).rotZ(q * -9).scale(-q, 1, 1);
                    d.quad(b.frameAt(q > 0 ? 0.1F : 0.5F).erode(CoreCurve.clamp((u - 0.35F) * 1.6F)), w, w);
                    if (a < 5) d.quad(b2.frameAt(q > 0 ? 0.1F : 0.5F).alpha(1 - a / 5), w * 1.05F, w * 1.05F);
                });
            }
            Vec3 g = new Vec3(p.x, me.getY(), p.z);
            Sumi.kickDust(c, g, f, 1.4F, 14);
            c.draw(7, (d, u, a) -> d.light(p, 6, 0xFFE0A0, 0.9F * tuyosa * (1 - u)));
        }

        @Override
        protected void tick() {
            t++;
            if (t == 1) saigo = 1;
            boolean owari = simeta >= 0 ? t > simeta + 16 : tameta >= 0 ? t > tameta + 12 : t > saigo + 14;
            if (owari || me.isRemoved()) {
                kill();
                IMA.remove(id, this);
            }
        }

        // -------------------------------------------------------- 描く

        @Override
        protected void render(FxDraw d, float age) {
            float p = d.partial(), a = t + p - 1, sm = simeta < 0 ? -1 : a - simeta;
            if (!totta) {
                Matrix4f m = new Matrix4f().rotationY(Mth.PI).scale(1 / 16F);
                ude.body.update(NkClock.now(), at, new Matrix4f(), 0);
                kata.shape(ude.body, m);
                totta = true;
            }
            if (sm < 0) udeBurn(d, a, p);
            te(d, a, p, sm);
        }

        /** 扇にひらいた残像の腕 */
        private void udeBurn(FxDraw d, float a, float p) {
            float tame = tameta < 0 ? 0 : CoreCurve.clamp((a - tameta) / 3.5F), hajime = CoreCurve.clamp(a / 5);
            if (tame >= 1) return;
            Vec3 s = new Vec3(-dir.z, 0, dir.x), kata0 = me.getPosition(p).add(0, own ? 1.22 : me.getBbHeight() * 0.72, 0), o = moto(p);
            float tooi = (float) Mth.clamp(o.subtract(kata0).dot(dir), 1.2, 2.6);
            for (int j = 0; j < UDE; j++) {
                float x = a / MAWARI + j * 0.6180F;
                int w = Mth.floor(x);
                float u = x - w;
                if (a < 3 && j % 3 != 0) continue;
                int k = j * 131 + w * 17;
                int q = j % 2 == 0 ? 1 : -1;
                // 打ち出しは一瞬、引きはゆっくり
                float nobi = u < 0.24F ? (float) Math.pow(u / 0.24F, 2.2) : 1 - CoreCurve.smooth((u - 0.32F) / 0.68F), an = 6.283F * hash(k), r = 0.34F + 0.74F * Mth.sqrt(hash(k + 1));
                float yo = Math.abs(Mth.cos(an)) * r * q + q * 0.10F, ta = Mth.sin(an) * r * 0.95F - (own ? 0.05F : 0);
                Vec3 ne = kata0.add(s.scale(q * (own ? 0.42 : 0.30) + yo * 0.62)).add(0, ta * 0.72 + (own ? -0.18 : 0), 0).add(dir.scale(own ? 0.30 : 0.05));
                Vec3 saki = kata0.add(dir.scale(tooi * (0.52 + 0.48 * nobi) - 0.10)).add(s.scale(yo * 0.80)).add(0, ta * 0.92 + (o.y - kata0.y) * 0.8, 0);
                Vec3 v = saki.subtract(ne);
                float l = (float) v.length(), er = Mth.clamp(0.16F + 0.80F * (1 - nobi) + 0.5F * (1 - hajime) + tame, 0, 1);
                if (own) er = Math.min(1, er + 0.12F);
                if (er >= 0.97F || l < 0.2F) continue;
                FxStyle st = j % 4 == 0 ? sumi : j % 4 == 2 ? asa : usu;
                d.push().at(ne.lerp(kata0, tame * 0.8)).litFrom(ne).face(v.scale(1 / l)).rotZ(q * 14 + 24 * (hash(k + 2) - 0.5F)).scale(0.66F * q, 0.66F, l / 1.06F);
                d.captured(st.erode(er), kata);
                d.pop();
            }
        }

        /** 宙に残る手形。締めでいっせいに抜ける */
        private void te(FxDraw d, float a, float p, float sm) {
            Vec3 s = new Vec3(-dir.z, 0, dir.x), o = sm < 0 ? moto(p) : sime;
            int m = Math.min(n, KATA);
            for (int i = 0; i < m; i++) {
                float[] q = te[i];
                float b = a - q[5], oo = Math.abs(q[4]) * (1 + 0.55F * (float) Math.exp(-b / 1.2F)), er, x = q[0], y = q[1], z = q[2];
                if (sm < 0) er = CoreCurve.clamp((b - 34) / 14F);
                else { // 相手を突き抜け、背の向こうで輪になって散る
                    float w = Math.max(0, sm - 0.35F * hash(i + 5)), k = CoreCurve.out(w / 10), hiraku = CoreCurve.smooth((w - 1.5F) / 9), an = (float) Mth.atan2(y, x) + 0.5F * hiraku, r = Mth.lerp(hiraku, Mth.sqrt(x * x + y * y), (1.2F + 1.1F * hash(i + 90)) * (0.6F + 0.6F * tuyosa));
                    x = Mth.cos(an) * r;
                    y = Mth.sin(an) * r;
                    z = z + (3.2F + 2.8F * hash(i + 60)) * k * (0.6F + 0.5F * tuyosa);
                    er = CoreCurve.clamp((w - 4) / 9F);
                    oo *= 1 + 0.5F * k;
                }
                if (er >= 1) continue;
                Vec3 at = o.add(s.scale(x)).add(0, y, 0).add(dir.scale(z));
                d.push().at(at).litFrom(at).face(dir.scale(-1)).rotZ(q[3]).scale(q[4] > 0 ? 1 : -1, 1, 1);
                d.quad(tegata.frame(i % 3).erode(er).alpha(0.96F), oo, oo);
                float hi = sm < 0 ? 1 - b / 3 : 1 - sm / 6;
                if (hi > 0) d.quad(siro.frame(i % 3).erode(er).alpha(hi), oo * 1.03F, oo * 1.03F);
                d.pop();
            }
        }
    }
}
