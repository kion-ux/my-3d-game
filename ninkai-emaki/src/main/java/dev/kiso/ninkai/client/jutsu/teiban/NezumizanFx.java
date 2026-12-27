package dev.kiso.ninkai.client.jutsu.teiban;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.kiso.ninkai.client.camera.CutList;
import dev.kiso.ninkai.client.fx.Curve;
import dev.kiso.ninkai.client.fx.FxAnchor;
import dev.kiso.ninkai.client.fx.FxCapture;
import dev.kiso.ninkai.client.fx.FxContext;
import dev.kiso.ninkai.client.fx.FxDraw;
import dev.kiso.ninkai.client.fx.FxEngine;
import dev.kiso.ninkai.client.fx.FxGround;
import dev.kiso.ninkai.client.fx.FxModel;
import dev.kiso.ninkai.client.fx.FxNode;
import dev.kiso.ninkai.client.fx.FxPath;
import dev.kiso.ninkai.client.fx.FxRamp;
import dev.kiso.ninkai.client.fx.FxRegistry;
import dev.kiso.ninkai.client.fx.FxScreen;
import dev.kiso.ninkai.client.fx.FxStyle;
import dev.kiso.ninkai.client.fx.stage.Kage;
import dev.kiso.ninkai.client.fx.stage.Sakuga;
import dev.kiso.ninkai.client.fx.stage.SkyTone;
import dev.kiso.ninkai.client.fx.stage.Stage;
import dev.kiso.ninkai.client.jutsu.CoreCurve;
import dev.kiso.ninkai.combat.Targets;
import dev.kiso.ninkai.jutsu.JutsuRank;
import dev.kiso.ninkai.jutsu.pack.teiban.Nezumizan;
import dev.kiso.ninkai.ninja.MoveState;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import javax.annotation.Nullable;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;

import static dev.kiso.ninkai.jutsu.pack.teiban.Nezumizan.*;

/**
 * 忍法・鼠算「千人分身」の見た目。
 * 題: 大算盤と、版ずれの木版画。流れ: 拍子木ごとに体が朱と藍へずれて倍になる(6〜28) → 号令(38) → 渦になって駆け寄り、一人ずつ打っては玉になって軸へ収まる(46〜70)
 * → 三十二番目の玉＝本物が算盤ごと降る(80) → 玉と枠が跳ね散り、手のひと払いで「ご破算」(96)。
 * 見せ場: 屋根の上まで埋める同じ顔、頭上でそろう三十一の玉。
 */
public final class NezumizanFx {
    /** 版ずれの二色と、墨、和紙、朱漆 */
    private static final FxRamp SHU = FxRamp.stops(0F, 0x4A120A, 0.35F, 0xA83020, 0.65F, 0xD8553A, 0.85F, 0xF09A78, 1F, 0xFBE0CC);
    private static final FxRamp AI = FxRamp.stops(0F, 0x0C1630, 0.35F, 0x22407A, 0.65F, 0x4A78B0, 0.85F, 0x94B8D4, 1F, 0xE0EEF4);
    private static final FxRamp SUMI = FxRamp.stops(0F, 0x0A0807, 0.45F, 0x1C1714, 0.75F, 0x3C332C, 1F, 0x82745F);
    private static final FxRamp WASHI = FxRamp.stops(0F, 0x7A705E, 0.3F, 0xB0A48C, 0.6F, 0xDDD2B8, 1F, 0xFBF5E4);
    private static final FxRamp TSUGE = FxRamp.stops(0F, 0x4A2A10, 0.35F, 0x9A6630, 0.7F, 0xD8A860, 1F, 0xFFF0C8);
    private static final SkyTone BOKASHI = SkyTone.of(0x1E2A4C, 0x9AA59C, 0xEBC79A).glow(0xF6DDB0, 0.35F).cloud(0.35F, 0x6E7480, 0xF2DDB8).land(0xF0DCC0, 0.26F, 0.16F);
    private static final Kage SHIME_KAGE = Kage.of(0xEDE3CC, 0x15100E, 0xC23A22, 2).then(0xC23A22, 0x15100E, 0xF4EAD4, 1);
    private static final String[] KAMAE = {"jutsu_nezumi_a", "jutsu_nezumi_b", "jutsu_nezumi_c", "jutsu_nezumi_d"};
    /** 打ち方と、当たりのコマ */
    private static final String[] WAZA = {"combo_1", "combo_f1", "combo_2", "tai_shouryuu", "combo_3", "combo_f2", "combo_b2", "air_combo_1", "combo_4", "combo_f3", "kick_launch", "air_combo_2"};
    private static final Map<Integer, Gun> GUN = new HashMap<>();
    /** 算盤の大きさ: 模型 16px が何ブロックか */
    private static final float OO = 2F;

    private NezumizanFx() {}

    public static void register() {
        Tuti.oku();
        Utsushi.init();
        FxRegistry.register("ninpo/nezumizan/fueru", c -> {
            if (!(c.entity() instanceof LivingEntity e)) return;
            Gun old = GUN.remove(e.getId());
            if (old != null) old.kill();
            GUN.put(e.getId(), FxEngine.add(new Gun(c, e)));
        });
        FxRegistry.register("ninpo/nezumizan/kakare", c -> {
            Gun g = gun(c);
            if (g != null) g.kakare(c.raw.params(), c.target);
        });
        FxRegistry.register("ninpo/nezumizan/irekae", c -> {
            Gun g = gun(c);
            if (g != null) g.irekae(Math.round(c.param(0, 0)), c.pos, c.target);
        });
        FxRegistry.register("ninpo/nezumizan/noboru", c -> {
            Gun g = gun(c);
            if (g != null) g.noboru(c.pos, c.target);
        });
        FxRegistry.register("ninpo/nezumizan/gohasan", NezumizanFx::gohasan);
    }

    @Nullable
    private static Gun gun(FxContext c) {
        return c.entity() == null ? null : GUN.get(c.entity().getId());
    }

    // ============================================================ 版ずれ

    /** 体が朱と藍に刷りずれて、横へ抜ける */
    private static void zure(FxContext c, Entity e, Vec3 side, float wide, int life) {
        FxCapture cap = FxCapture.entity(e, 1);
        if (cap.isEmpty()) return;
        Vec3 at = e.position();
        FxStyle a = FxStyle.ghost(cap.texture).ramp(SHU).glow(0.05F).lit(0.5F).edgeSoft(0.1F), b = FxStyle.ghost(cap.texture).ramp(AI).glow(0.05F).lit(0.5F).edgeSoft(0.1F);
        c.draw(life, (d, t, age) -> {
            float go = CoreCurve.out(t), er = 0.12F + 0.88F * t * t;
            d.at(at.add(side.scale(wide * go))).captured(a.erode(er).alpha(0.85F), cap);
            d.at(at.add(side.scale(-wide * 0.7 * go)).add(0, 0.03, 0)).captured(b.erode(er).alpha(0.85F), cap);
        });
    }

    // ============================================================ 分身ひとり

    private static final class Hitori {
        final int i;
        final Utsushi u;
        final int umare;
        /** 割れて出る横の向き / 立つ場所 */
        Vec3 deru, basho;
        Vec3 kara;
        int hashiru = 999, waza = -1;
        double r0, a0, mawari;
        float utsu;
        boolean kieta, tatta;

        Hitori(int i, Utsushi u, Vec3 basho) {
            this.i = i;
            this.u = u;
            this.basho = basho;
            umare = BAI[haku(i)];
            utsu = Nezumizan.utsu(i);
        }
    }

    /** 飛んでいく玉 */
    private static final class Tama {
        int i, age;
        Vec3 kara, fukurami;
    }

    /** 散る玉と枠の欠片 */
    private static final class Kake {
        Vec3 p, po, v;
        float rx, ry, spin, spinO, haya, size;
        int kata;
        boolean suwaru;
    }

    // ============================================================ 群

    private static final class Gun extends FxNode {
        final FxContext c;
        final LivingEntity me;
        final Vec3 moto, fwd, side;
        final Hitori[] hito = new Hitori[KAZU + 1];
        final List<Tama> tobu = new ArrayList<>();
        final List<Kake> kake = new ArrayList<>();
        final float[] haitta = new float[KAZU + 1];
        final Vec3[] ana = new Vec3[KAZU + 1];
        final FxModel waku = new FxModel("jutsu/soroban_waku"), tama = new FxModel("jutsu/soroban_tama"), ore = new FxModel("jutsu/soroban_ore");
        final FxStyle wakuS = waku.plain().lit(0.75F), tamaS = tama.plain().lit(0.75F), oreS = ore.plain().lit(1), kariS = tama.skin(SUMI).glow(0).lit(0).solid(false), wakuSumi = waku.skin(SUMI).glow(0).lit(0).solid(false);
        final FxPath michi = new FxPath();
        final FxStyle suji = FxStyle.sprite("ink_stroke_2").ramp(SUMI).glow(0).lit(0.2F).edge(0.02F, 0.3F);
        float[] ids;
        Vec3 mato, matoO;
        double takasa = 5.6;
        boolean noboru, owari;
        int harau = 999, t;
        float yure, yureO;

        Gun(FxContext c, LivingEntity me) {
            super(-1);
            this.c = c;
            this.me = me;
            moto = c.pos;
            fwd = c.dir.multiply(1, 0, 1).normalize();
            side = new Vec3(-fwd.z, 0, fwd.x);
            mato = matoO = c.target;
            for (int i = 0; i <= KAZU; i++) haitta[i] = -1;
            Utsushi.KAKUSU.add(me);
            c.entity();
            butai();
        }

        // -------------------------------------------------------- 舞台

        private void butai() {
            Stage.sky(moto.lerp(mato, 0.5).add(0, 6, 0), 80, BOKASHI, 14, SHIME - 6, 30).glowAt(() -> moto.add(fwd.scale(60)).add(0, 10, 0));
            if (!c.mine()) return;
            CutList l = CutList.of(me, JutsuRank.A);
            // 一: 足もとから見上げる。拍子木ごとに、左右へ同じ顔が増える
            l.cut(27).from(l.me(0.9, 0.5, 4.4)).to(l.me(0.2, 0.7, 6.6)).look(l.me(0, 1.9, 0)).lookTo(l.me(0, 2.9, 0)).fov(0.10F, 0.24F).roll(-3, 0);
            // 二: 正面の低い空。埋めつくした顔が、号令でこちらへ駆け抜ける
            l.cut(23).from(l.me(-3.4, 3.6, 11.5)).to(l.me(-2.4, 1.9, 9.0)).look(l.me(0, 2.7, -0.6)).fov(0.22F, 0.14F).roll(3, -1).wipe(Sakuga.Wipe.HARAI, 6, 0x1C1714);
            // 三: 的の横。渦と、頭上でそろっていく玉。最後は降ってくる一人を追う
            int s = l.side(mato, 8, 1.4, 3.5);
            l.cut(SHIME + 14 - 50).from(l.aim(mato, s * 9.6, 1.3, 5.0)).to(l.aim(mato, s * 7.6, 0.9, 4.0)).look(() -> mato.add(0, t < NOBORU ? 2.9 : t < SHIME ? 3.4 : 1.7, 0)).fov(0.24F, 0.20F).roll(-2, 2).free();
            l.gaze(6, 4, () -> moto.add(side.scale(3)).add(fwd.scale(2)).add(0, 1.4, 0), 0.34F, 4, 0).gaze(13, 4, () -> moto.add(side.scale(-3.4)).add(fwd.scale(2)).add(0, 1.4, 0), 0.40F, -4, 0).gaze(23, 5, () -> moto.add(fwd.scale(3)).add(0, 6, 0), 0.40F)
                .gaze(34, 4, () -> mato.add(0, 1.2, 0), 0.75F).gaze(52, 10, () -> mato.add(0, 3.4, 0), 0.62F).gaze(NOBORU, 3, () -> mato, 0.9F, 0, 0).gaze(SHIME, 3, () -> mato.add(fwd.scale(2)), 0.6F, 3, 0.2F).gaze(SHIME + 13, 9, null, 0);
            l.play();
        }

        // -------------------------------------------------------- 毎tick

        @Override
        protected void tick() {
            t++;
            matoO = mato;
            if (ids != null && ids.length > 0 && ids[0] >= 0 && c.level.getEntity((int) ids[0]) instanceof LivingEntity e && e.isAlive() && t < SHIME) {
                Vec3 d = e.position().subtract(mato);
                mato = mato.add(d.x * 0.5, d.y * (d.y > 0 ? 0.12 : 0.5), d.z * 0.5);
            }
            yureO = yure;
            yure *= 0.72F;
            boolean yameru = me.isRemoved() || !me.isAlive() || t > KAKARE + 10 && ids == null;
            if (yameru && !owari) {
                owari = true;
                for (int i = 1; i <= KAZU; i++) if (hito[i] != null && !hito[i].kieta) kieru(hito[i]);
                if (t < SHIME) for (int i = 0; i <= KAZU; i++) kobore(i, 0.15F);
                harau = t + 24;
            }
            if (!owari) for (int k = 0; k < BAI.length; k++) if (t == BAI[k]) fueru(k);
            for (int i = 1; i <= KAZU; i++) if (hito[i] != null && !hito[i].kieta) susumu(hito[i]);
            for (int n = tobu.size() - 1; n >= 0; n--) {
                Tama a = tobu.get(n);
                if (++a.age < 8) continue;
                tobu.remove(n);
                haitta[a.i] = t;
                yure += (a.i % 2 == 0 ? 1 : -1) * 1.3F;
                if (ana[a.i] != null) {
                    c.emit(FxStyle.spark()).ramp(TSUGE).glow(0.7F).at(ana[a.i]).sphere(0.1F).outward().speed(0.08F, 0.2F).drag(0.85F).life(5, 9).size(0.02F, 0.04F).sizeCurve(Curve.SHRINK).streak(1.4F).burst(4);
                }
            }
            for (Kake k : kake) korogaru(k);
            if (t == harau) harai();
            if (t > SHIME + 16 || owari) Utsushi.KAKUSU.remove(me);
            if (t > (owari ? harau : OWARI) + 34) {
                kill();
                GUN.remove(me.getId(), this);
            }
        }

        /** 拍: 今いる全員が割れる */
        private void fueru(int k) {
            Vec3 kao = moto;
            yure += (k % 2 == 0 ? 1 : -1) * 3F;
            for (int i = 1 << k; i < Math.min(KAZU + 1, 2 << k); i++) {
                int o = oya(i);
                LivingEntity oyaE = o == 0 || hito[o] == null ? me : hito[o].u.e;
                Utsushi u = Utsushi.of(me);
                if (u == null) return;
                Vec3 spot = moto.add(hiraku(c.param(i * 2 - 2, 0), c.param(i * 2 - 1, 0)));
                Hitori h = new Hitori(i, u, spot);
                Vec3 go = spot.subtract(oyaE.position()).multiply(1, 0, 1);
                double yoko = go.dot(side);
                h.deru = side.scale(yoko >= 0 ? 1 : -1);
                h.kara = oyaE.position();
                u.oku(h.kara, oyaE.yBodyRot);
                hito[i] = h;
                if (!(oyaE == me && FxAnchor.firstPerson(me))) zure(c, oyaE, h.deru, 0.85F, 8);
            }
            // 足もとへ、刷毛で掃いたような二色の輪
            FxStyle a = FxStyle.brushRing(0.86F, 0.07F).ramp(k % 2 == 0 ? SHU : AI).glow(0.05F).lit(0.6F), b = FxStyle.brushRing(0.80F, 0.05F).ramp(SUMI).glow(0).lit(0.6F);
            float r = 1.6F + k * 1.3F, st = c.rand(0, 1);
            c.draw(10, (d, tt, age) -> {
                float go = CoreCurve.out(tt), er = 0.1F + 0.9F * tt * tt;
                d.at(kao.add(0.06, 0.07, 0.04)).floor(a.brush(Math.min(1, age / 3.5F), st).erode(er), r * (0.5F + 0.6F * go), r * (0.5F + 0.6F * go));
                d.at(kao.add(0, 0.08, 0)).floor(b.brush(Math.min(1, age / 3F), st + 0.05F).erode(er), r * (0.5F + 0.6F * go), r * (0.5F + 0.6F * go));
            });
            if (c.mine()) FxScreen.shake(0.10F + 0.03F * k, 5, moto, 14);
        }

        private void susumu(Hitori h) {
            int a = t - h.umare;
            Utsushi u = h.u;
            Vec3 now = u.e.position();
            float mae = yaw(mato.subtract(now));
            if (t >= h.hashiru) {
                hashiru(h, now);
                return;
            }
            if (a <= 4) { // ずるり: 本人と同じ形のまま横へ
                float k = CoreCurve.out(a / 4F);
                if (t < KAKARE - 5) u.katameru("jutsu_nezumizan", t);
                u.ugoku(h.kara.add(h.deru.scale(0.85 * k)), u.e.yBodyRot, 0, true, MoveState.NONE);
                return;
            }
            int hop = 4 + Math.max(3, Math.min(6, (int) Math.round(3 + h.basho.distanceTo(h.kara) * 0.35)));
            Vec3 p0 = h.kara.add(h.deru.scale(0.85));
            if (a <= hop) { // 跳んで持ち場へ
                u.katameru(null, 0);
                float k = (a - 4) / (float) (hop - 4);
                double up = Math.max(0, h.basho.y - p0.y), ko = 0.6 + 0.35 * up + 0.08 * h.basho.distanceTo(p0);
                Vec3 p = p0.lerp(h.basho, k).add(0, 4 * ko * k * (1 - k) + (up > 0 ? up * (Math.sin(k * Math.PI / 2) - k) : 0), 0);
                u.ugoku(p, k < 0.7F ? yaw(h.basho.subtract(p0)) : mae, 0, false, h.basho.distanceTo(p0) > 2.6 ? MoveState.AIR_JUMP : MoveState.FLOW_AIR);
                return;
            }
            if (!h.tatta) {
                h.tatta = true;
                if (h.i % 5 != 0) u.kamaeru(KAMAE[(h.i * 7 + h.i / 4) % 4]);
                c.emit("dust_kick").ramp(Tuti.iro(c, h.basho)).matte().soft(0.4F).at(h.basho.add(0, 0.08, 0)).ring(0.2F, 0.1F).outward().speed(0.05F, 0.12F).drag(0.86F).life(8, 14).size(0.16F, 0.30F).burst(3);
            }
            u.ugoku(h.basho, mae, 0, true, MoveState.NONE);
        }

        // -------------------------------------------------------- かかれ

        void kakare(float[] to, Vec3 at) {
            ids = to;
            if (to.length == 0 || to[0] < 0) mato = at;
            Vec3 g = at.add(0, 0.6, 0);
            HitResult r = c.level.clip(new ClipContext(g, g.add(0, 9, 0), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, CollisionContext.empty()));
            if (r.getType() != HitResult.Type.MISS) takasa = Mth.clamp(r.getLocation().y - at.y - 1.4, 1.6, 5.6); // 天井の下に収める
            for (int i = 1; i <= KAZU; i++) {
                Hitori h = hito[i];
                if (h == null) continue;
                h.hashiru = Math.min(t + 1 + (i * 5) % 7, (int) h.utsu - 5);
            }
            // 号令の一筆: 術者から的へ、地を走る墨
            Vec3 a = me.position().add(0, 1.3, 0), b = mato.add(0, 1.0, 0);
            FxPath p = new FxPath();
            c.draw(16, (d, tt, age) -> {
                float hea = CoreCurve.out(age / 5F), er = CoreCurve.smooth((age - 4) / 12F);
                p.clear();
                for (int n = 0; n <= 14; n++) {
                    float u = n / 14F * hea;
                    p.add(a.lerp(b, u).add(side.scale(0.5 * Math.sin(u * 3.1))).add(0, 0.7 * Math.sin(u * Math.PI), 0), 0.26F * (0.25F + (float) Math.sin(Math.PI * Math.min(1, n / 14F * 0.86F + 0.14F))));
                }
                d.ribbon(suji.erode(0.06F + 0.94F * er), p);
            });
            if (c.mine()) {
                FxScreen.shake(0.3F, 8, me.position(), 20);
                if (FxAnchor.firstPerson(me)) FxScreen.speedLines(0.5F, 14, 0x2A211C);
            }
        }

        /** 渦を巻いて寄り、跳びかかって一打、玉になる */
        private void hashiru(Hitori h, Vec3 now) {
            Utsushi u = h.u;
            LivingEntity foe = ids != null && ids.length >= h.i && ids[h.i - 1] >= 0 && c.level.getEntity((int) ids[h.i - 1]) instanceof LivingEntity l && l.isAlive() ? l : null;
            Vec3 at = foe == null ? mato : foe.position();
            double chikai = 1.05 + (foe == null ? 0.3 : foe.getBbWidth() * 0.5);
            if (t == h.hashiru) {
                u.tomeru();
                u.katameru(null, 0);
                Vec3 d = now.subtract(at);
                h.r0 = Math.max(d.horizontalDistance(), 0.5);
                h.a0 = Math.atan2(d.z, d.x);
                double want = 0.66 * (h.utsu - 4 - t) - Math.max(0, h.r0 - chikai - 1.6);
                h.mawari = Mth.clamp(want / ((h.r0 + chikai + 1.6) * 0.5), 0.15, 4.2);
            }
            float left = h.utsu - t;
            if (left > 4) {
                float k = Mth.clamp((t - h.hashiru + 1) / (h.utsu - 4 - h.hashiru), 0, 1), kk = k * k * 0.35F + k * 0.65F;
                double r = Mth.lerp(kk, h.r0, chikai + 1.6), a = h.a0 + h.mawari * kk;
                double x = at.x + Math.cos(a) * r, z = at.z + Math.sin(a) * r, g = Targets.groundY(c.level, x, now.y + 0.3, z, 3, 9);
                double y = Double.isNaN(g) ? Mth.lerp(0.3, now.y, at.y) : g > now.y ? Math.min(g, now.y + 0.75) : Math.max(g, now.y - 0.55 - 0.05 * (t - h.hashiru));
                Vec3 p = new Vec3(x, y, z);
                boolean ji = y - g < 0.1;
                u.ugoku(p, yaw(p.subtract(now)), 0, ji, ji ? MoveState.NINJA_RUN : MoveState.FLOW_AIR);
                if (ji && (t + h.i) % 4 == 0) c.emit("dust_kick").ramp(Tuti.iro(c, p)).matte().soft(0.4F).at(p.add(0, 0.06, 0)).sphere(0.1F).dir(now.subtract(p).add(0, 0.1, 0), 24).speed(0.06F, 0.14F).drag(0.86F).life(8, 13).size(0.14F, 0.28F).burst(1);
                return;
            }
            double an = h.a0 + h.mawari;
            if (h.waza < 0) {
                h.waza = h.i % WAZA.length;
                u.enjiru(WAZA[h.waza], 1.35F);
            }
            float k = Mth.clamp(1 - left / 4F, 0, 1);
            double r = Mth.lerp(CoreCurve.out(k), chikai + 1.6, chikai), taka = h.i % 3 == 0 ? 1.0 + 0.8 * (h.i % 2) : 0.15;
            Vec3 p = new Vec3(at.x + Math.cos(an) * r, Mth.lerp(k, Math.max(now.y, at.y), at.y + (h.i % 3 == 0 ? 0.5 : 0)) + taka * Math.sin(k * Math.PI) * 0.6, at.z + Math.sin(an) * r);
            u.ugoku(p, yaw(at.subtract(p)), 0, h.i % 3 != 0, MoveState.NONE);
            if (left <= 0) {
                ippatsu(h, foe == null ? at.add(0, 1.1, 0) : at.add(0, foe.getBbHeight() * (0.35 + 0.5 * ((h.i * 0.37) % 1)), 0));
                if (left <= -2) kieru(h);
            }
        }

        private void ippatsu(Hitori h, Vec3 at) {
            if (h.utsu < 0) return;
            if (t - h.utsu >= 1) return;
            FxStyle s = FxStyle.sprite("ink_stroke_" + (1 + h.i % 6)).ramp(h.i % 3 == 0 ? SHU : h.i % 3 == 1 ? SUMI : AI).glow(0).lit(0.25F).bias(0.7F);
            float rot = c.rand(0, 360), size = c.rand(0.55F, 0.95F);
            Vec3 mae = h.u.e.position().add(0, 1, 0).subtract(at).normalize().scale(0.45);
            c.draw(9, (d, tt, age) -> {
                float go = CoreCurve.out(age / 2.2F);
                d.at(at.add(mae)).faceCamera().rotZ(rot).quad(s.erode(0.05F + 0.95F * CoreCurve.smooth((age - 2) / 7F)), size * (0.35F + 0.75F * go), size * 0.34F);
            });
            c.emit("ink_drip").ramp(SUMI).glow(0).lit(0.4F).at(at.add(mae)).sphere(0.08F).dir(mae.scale(-1).add(0, 0.25, 0), 55).speed(0.12F, 0.30F).drag(0.88F).gravity(0.03F).life(8, 15).size(0.03F, 0.07F).burst(4);
        }

        /** 縮んで墨の筋を引き、玉になって飛ぶ */
        private void kieru(Hitori h) {
            h.kieta = true;
            Vec3 p = h.u.e.position(), mune = p.add(0, 1.05, 0);
            FxCapture cap = FxCapture.entity(h.u.e, 1);
            if (!cap.isEmpty()) {
                FxStyle s = FxStyle.ghost(cap.texture).ramp(SUMI).glow(0).lit(0.3F).edgeSoft(0.1F);
                float yaw = c.rand(-60, 60);
                c.draw(5, (d, tt, age) -> {
                    float k = 1 - 0.86F * CoreCurve.in(tt);
                    d.at(p.add(0, 1.05 * (1 - k), 0)).rotY(yaw * tt).scale(k, k, k).captured(s.erode(0.10F + 0.5F * tt), cap);
                });
            }
            c.emit("ink_splash_" + (1 + h.i % 5)).ramp(SUMI).glow(0).lit(0.4F).at(mune).sphere(0.1F).speed(0, 0.02F).life(6, 9).size(0.45F, 0.65F).rotation(-180, 180).erode(Curve.of(0, 0.15F, 1, 1)).burst(1);
            if (owari) return;
            Tama a = new Tama();
            a.i = h.i;
            a.kara = mune;
            Vec3 soto = mune.subtract(mato).multiply(1, 0, 1);
            a.fukurami = (soto.lengthSqr() < 1.0E-3 ? side : soto.normalize()).scale(1.6 + 0.9 * (h.i % 3)).add(0, 1.0, 0);
            tobu.add(a);
        }

        // -------------------------------------------------------- 入れ替わり

        void irekae(int i, Vec3 was, Vec3 to) {
            Hitori h = i >= 1 && i <= KAZU ? hito[i] : null;
            Vec3 d = to.subtract(was).multiply(1, 0, 1), s = d.lengthSqr() < 1.0E-3 ? side : new Vec3(-d.normalize().z, 0, d.normalize().x);
            if (h != null) {
                zure(c, h.u.e, s, 0.9F, 9);
                h.basho = was;
                h.kara = was;
                h.u.oku(was, h.u.e.yBodyRot);
                zure(c, h.u.e, s, 0.9F, 9);
            }
            // 二人のあいだに、ひと刷毛の墨が残る
            FxPath p = new FxPath();
            Vec3 a = was.add(0, 0.9, 0), b = to.add(0, 0.9, 0);
            FxStyle ai = FxStyle.sprite("ink_stroke_5").ramp(AI).glow(0.05F).lit(0.4F);
            c.draw(12, (dd, tt, age) -> {
                p.clear();
                for (int n = 0; n <= 10; n++) p.add(a.lerp(b, n / 10.0).add(0, Math.sin(n / 10.0 * Math.PI) * 0.6, 0), 0.30F * (float) Math.sin(Math.PI * (0.1 + 0.8 * n / 10.0)));
                dd.ribbon(ai.erode(0.1F + 0.9F * tt), p);
            });
            if (c.mine()) {
                Sakuga.wipe(Sakuga.Wipe.HARAI, 5, 0x22407A);
                FxScreen.shake(0.12F, 4, to, 10);
            }
        }

        // -------------------------------------------------------- 締め

        void noboru(Vec3 from, Vec3 g) {
            noboru = true;
            mato = matoO = g;
            FxCapture cap = FxCapture.entity(me, 1);
            if (cap.isEmpty() || FxAnchor.firstPerson(me)) return;
            FxStyle s = FxStyle.ghost(cap.texture).ramp(SHU).glow(0.05F).lit(0.4F).edgeSoft(0.1F);
            c.draw(9, (d, tt, age) -> d.at(from.add(0, 1.6 * CoreCurve.in(tt), 0)).scale(1 - 0.3F * tt, 1 + 1.2F * tt, 1 - 0.3F * tt).captured(s.erode(0.1F + 0.9F * tt), cap));
        }

        /** 算盤が砕け、玉が跳ねる */
        void kudakeru(Vec3 g) {
            haitta[0] = t;
            for (int i = 0; i <= KAZU; i++) kobore(i, 0.42F);
            for (int n = 0; n < 11; n++) {
                Kake k = new Kake();
                double an = n * 0.571 + 0.3, r = 0.6 + (n % 4) * 1.1;
                k.p = k.po = g.add(Math.cos(an) * r, 0.5, Math.sin(an) * r);
                k.v = new Vec3(Math.cos(an) * c.rand(0.10F, 0.30F), c.rand(0.32F, 0.62F), Math.sin(an) * c.rand(0.10F, 0.30F));
                k.kata = 1;
                k.size = c.rand(1.5F, 2.2F);
                mawasu(k);
                kake.add(k);
            }
            harau = t + 16;
        }

        /** 玉 i が枠からこぼれる */
        private void kobore(int i, float power) {
            if (haitta[i] < 0 && i != 0 || ana[i] == null) return;
            Kake k = new Kake();
            Vec3 soto = ana[i].subtract(mato).multiply(1, 0, 1);
            soto = soto.lengthSqr() < 1.0E-3 ? side : soto.normalize();
            k.p = k.po = ana[i];
            k.v = soto.scale(power * c.rand(0.25F, 0.95F)).add(c.rand(-0.06F, 0.06F), power * c.rand(0.8F, 1.8F), c.rand(-0.06F, 0.06F));
            k.size = OO * 0.54F;
            mawasu(k);
            kake.add(k);
            haitta[i] = -2;
        }

        private void mawasu(Kake k) {
            k.rx = c.rand(-60, 60);
            k.ry = c.rand(0, 360);
            k.haya = c.rand(14, 34) * (c.random.nextBoolean() ? 1 : -1);
        }

        private void korogaru(Kake k) {
            k.po = k.p;
            k.spinO = k.spin;
            if (k.suwaru && t < harau) return;
            k.v = k.v.add(0, -0.052, 0).scale(0.985);
            Vec3 p = k.p.add(k.v);
            double r = k.kata == 1 ? 0.10 * k.size : 0.24, g = k.v.y > 0 ? Double.NaN : Targets.groundY(c.level, p.x, Math.max(k.p.y, p.y) + 0.4, p.z, 1, 3);
            if (!Double.isNaN(g) && p.y < g + r) {
                p = new Vec3(p.x, g + r, p.z);
                boolean yowai = k.v.y > -0.12;
                k.v = new Vec3(k.v.x * 0.7, yowai ? 0 : -k.v.y * 0.42, k.v.z * 0.7);
                k.haya *= 0.66F;
                if (yowai && k.v.horizontalDistance() < 0.03) k.suwaru = true;
                if (!yowai && k.kata == 0 && kake.indexOf(k) % 5 == 0) dev.kiso.ninkai.sound.NkSounds.play(c.level, p, "ninpo.nezumizan.koro", 0.5F, 0.85F + 0.3F * c.random.nextFloat());
            }
            k.p = p;
            k.spin += k.haya;
        }

        /** ひと払い: 玉も欠片も、墨の風に掃かれて消える */
        private void harai() {
            Vec3 at = owari ? mato : me.position(), f = Vec3.directionFromRotation(0, me.yBodyRot), migi = new Vec3(-f.z, 0, f.x);
            for (Kake k : kake) {
                k.suwaru = false;
                k.v = migi.scale(c.rand(0.20F, 0.46F)).add(f.scale(c.rand(-0.1F, 0.16F))).add(0, c.rand(0.10F, 0.30F), 0);
                k.haya = c.rand(24, 44);
            }
            if (owari) return;
            FxStyle s = FxStyle.sprite("ink_stroke_4").ramp(SUMI).glow(0).lit(0.2F).bias(0.4F), w = FxStyle.tile("slash", "noise").ramp(WASHI).glow(0.2F).lit(0.4F).edge(0.05F, 0.3F).bias(0.5F);
            c.draw(16, (d, tt, age) -> {
                float go = CoreCurve.out(age / 5F), er = CoreCurve.smooth((age - 4) / 12F);
                d.at(at.add(0, 1.05, 0)).face(f).rotZ(-5).slash(s.erode(0.04F + 0.96F * er), 1.5F, 3.4F, -105, -105 + 215 * go);
                d.at(at.add(0, 1.09, 0)).face(f).rotZ(-5).slash(w.erode(0.2F + 0.8F * CoreCurve.smooth((age - 2) / 9F)), 2.1F, 2.6F, -98, -98 + 200 * go);
            });
            c.emit("kaishi").ramp(WASHI).matte().at(at.add(0, 0.6, 0)).ring(2.2F, 1.5F).dir(migi.add(0, 0.4, 0), 40).speed(0.10F, 0.28F).drag(0.93F).gravity(0.004F).turbulence(0.02F, 0.5F).life(26, 44).size(0.07F, 0.14F).tumble().erode(Curve.of(0, 0, 0.7F, 0, 1, 1)).burst(12);
        }

        // -------------------------------------------------------- 描く

        @Override
        protected void solid(PoseStack ps, MultiBufferSource buffers, FxDraw d, float partial) {
            for (int i = 1; i <= KAZU; i++) if (hito[i] != null && !hito[i].kieta && !jama(hito[i].u.e.getPosition(partial).add(0, 1.3, 0), 1.7)) hito[i].u.egaku(ps, buffers, partial);
        }

        @Override
        protected void render(FxDraw d, float age) {
            float p = d.partial(), a = t + p;
            if (t < SHIME + 8 && !owari) soroban(d, a, p); // 砕ける合図が遅れても、消えて見えないように
            for (Tama b : tobu) {
                Vec3 to = ana[b.i];
                if (to == null) continue;
                float k = Mth.clamp((b.age + p) / 8F, 0, 1), kk = k * k * (1.6F - 0.6F * k);
                Vec3 at = tobi(b, to, kk);
                michi.clear();
                for (int n = 0; n <= 7; n++) michi.add(tobi(b, to, Math.max(0, kk - 0.42F * (1 - n / 7F))), 0.17F * n / 7F);
                d.ribbon(suji.erode(0.10F), michi);
                tama.draw(d.at(at).rotY(a * 40).rotX(50 * (1 - kk) + a * 24 * (1 - kk)), OO * 0.54F * CoreCurve.back(k * 3), tamaS.erode(0));
            }
            if (kake.isEmpty()) return;
            float er = CoreCurve.smooth((a - harau - 5) / 13F);
            if (er >= 1) return;
            for (Kake k : kake) {
                Vec3 at = k.po.lerp(k.p, p);
                if (jama(at, 1.2 + 0.7 * k.size)) continue;
                d.at(at).rotY(k.ry).rotX(k.rx + Mth.lerp(p, k.spinO, k.spin));
                if (k.kata == 1) ore.draw(d, k.size, oreS.erode(er));
                else tama.draw(d, k.size, tamaS.erode(er));
            }
        }

        private static Vec3 tobi(Tama b, Vec3 to, float k) {
            return b.kara.lerp(to, k).add(b.fukurami.scale(4 * k * (1 - k) * 0.6));
        }

        /** 一人称の目の前を塞ぐ物か */
        private boolean jama(Vec3 at, double near) {
            return FxAnchor.firstPerson(me) && at.distanceToSqr(Minecraft.getInstance().gameRenderer.getMainCamera().getPosition()) < near * near;
        }

        private void soroban(FxDraw d, float a, float p) {
            float deru = CoreCurve.back(Mth.clamp((a - 3) / 9F, 0, 1));
            if (a < 3) return;
            Vec3 m = matoO.lerp(mato, p), ushiro = moto.add(fwd.scale(-1.9)).add(0, Mth.lerp(deru, -3.6, 2.7), 0), ue = m.add(0, takasa, 0);
            float iku = CoreCurve.smooth((a - KAKARE) / 11F), fuse = CoreCurve.smooth((a - NOBORU) / 5F);
            Vec3 at = ushiro.lerp(ue, iku).add(0, 3.2 * Math.sin(iku * Math.PI), 0);
            float tilt = Mth.lerp(iku, 6, 62) + 28 * fuse, oti = noboru ? Mth.clamp((a - NOBORU - 3) / (SHIME - NOBORU - 3F), 0, 1) : 0;
            if (oti > 0) at = m.add(0, Mth.lerp((float) Math.pow(oti, 1.7), (float) takasa, 0.35F), 0);
            float gata = Mth.lerp(p, yureO, yure), yaw = 0.7F * Math.max(0, a - KAKARE - 9) + (float) Math.sin(a * 0.07) * 1.5F;
            float sumi = 1 - CoreCurve.smooth((a - 4) / 10F);
            // 枠の芯（模型の高さの真ん中）で回す
            d.at(at).face(fwd).rotY(yaw).rotX(tilt).rotZ(gata).move(0, -23.3F / 16F * OO * (iku), 0);
            waku.draw(d, OO, wakuS.erode(sumi));
            if (sumi > 0.02F) waku.draw(d, OO * 1.004F, wakuSumi.erode(1 - sumi));
            float px = OO / 16F;
            for (int i = 0; i <= KAZU; i++) {
                int bou = i / 4, dan = i % 4;
                float x = (bou - 3.5F) * 9.6F * px, y0 = (6.0F + dan * 4.1F) * px, y1 = (20.2F + dan * 4.1F) * px;
                float kazu = i == 0 ? 0 : a - BAI[haku(i)] - (i & 7) * 0.25F; // 数えた玉は、墨の影のまま上へ弾かれる
                boolean honmono = haitta[i] >= 0;
                float ageru = CoreCurve.back(Mth.clamp(kazu / 3F, 0, 1)), y = Mth.lerp(ageru, y0, y1) + (honmono ? 0.10F * (float) Math.exp(-(a - haitta[i]) * 0.5F) * Mth.sin((a - haitta[i]) * 2.4F) : 0);
                d.push().move(x, y, 0);
                ana[i] = d.toWorld(0, 0, 0);
                if (honmono) tama.draw(d, OO * 0.54F, tamaS.erode(0));
                else if (a > 5) tama.draw(d, OO * 0.54F, kariS.erode(0.30F + 0.7F * sumi - (kazu > 0 && kazu < 4 ? 0.2F : 0)).alpha(0.9F));
                d.pop();
            }
        }
    }

    private static float yaw(Vec3 d) {
        return (float) (Mth.atan2(d.z, d.x) * Mth.RAD_TO_DEG) - 90F;
    }

    // ============================================================ ご破算

    private static void gohasan(FxContext c) {
        Vec3 g = c.pos;
        Gun gun = gun(c);
        if (gun != null) gun.kudakeru(g);
        if (c.mine()) {
            Stage.kage(SHIME_KAGE, () -> g.add(0, 1.2, 0));
            c.after(3, () -> Sakuga.look(Sakuga.Look.HANGA, 1, 8, 6, 0x1C1512, 0xE9D9B4));
        }
        Stage.shine(() -> g.add(0, 1.6, 0), 20, 0xFFE0A8, 0.8F, 1, 3, 14);
        FxScreen.shake(0.75F, 16, g, 30);
        FxGround near = c.ground(9);
        FxRamp tuti = Tuti.iro(c, g);
        FxStyle wa = FxStyle.tile("smoke", "noise").uvA(5, 1).uvB(3, 0.7F).scrollA(0.004F, -0.03F).warp(0.4F).calm(0.55F).ramp(tuti).matte().soft(0.5F).edge(0.02F, 0.35F), sumi = FxStyle.brushRing(0.86F, 0.10F).ramp(SUMI).glow(0).lit(0.4F);
        c.draw(20, (d, t, age) -> {
            float k = 1.2F + 5.6F * CoreCurve.out(t);
            d.groundRing(wa.erode(0.08F + 0.92F * t), g, k * 0.62F, k, 1.5F * (1 - t) + 0.12F, near);
        });
        c.draw(13, (d, t, age) -> {
            float k = 1.6F + 5.2F * CoreCurve.out(t);
            d.at(g.add(0, 0.12, 0)).floor(sumi.brush(1, 0.2F).erode(0.08F + 0.92F * t), k, k);
            d.warpRing(g.add(0, 1, 0), 6, 0.2F + 0.7F * CoreCurve.out(t), 0.16F, 0.6F * (1 - t));
        });
        c.emit("smoke_billow").ramp(tuti).matte().soft(0.8F).at(g.add(0, 0.3, 0)).ring(1.4F, 0.6F).outward().lift(0.05F).speed(0.14F, 0.34F).drag(0.86F).life(20, 36).size(0.5F, 1.1F).sizeCurve(Curve.of(0, 0.4F, 0.3F, 1, 1, 1.35F)).erode(Curve.of(0, 0.02F, 0.4F, 0.25F, 1, 1)).rotation(-50, 50).burst(14);
        for (int i = 1; i <= 5; i++)
            c.emit("ink_splash_" + i).ramp(SUMI).glow(0).lit(0.5F).at(g.add(0, 0.9, 0)).sphere(0.4F).outward().lift(0.06F).speed(0.10F, 0.30F).drag(0.84F).life(9, 16).size(0.5F, 1.0F).rotation(-180, 180).erode(Curve.of(0, 0.05F, 0.4F, 0.3F, 1, 1)).burst(2);
        c.emit("rock_pebble").ramp(tuti).matte().at(g.add(0, 0.2, 0)).ring(1.2F, 0.6F).outward().lift(0.22F).speed(0.10F, 0.34F).gravity(0.045F).bounce(0.4F).life(22, 40).size(0.05F, 0.13F).playSpeed().randomStart().burst(22);
        c.debris(g.add(0, 0.4, 0), new Vec3(0, 1, 0), 0.9F, 0.55F, 16, 0.32F);
        c.decal(FxStyle.sprite("rock_crack_2").ramp(FxRamp.INK).glow(0).bloom(0).lit(1).alpha(0.8F).frame(11.9F), g, 4.2F, c.rand(0, 360), 110);
        c.decal(FxStyle.sprite("ink_splash_3").ramp(SUMI).glow(0).bloom(0).lit(1).alpha(0.75F).frameAt(0.7F), g, 3.0F, c.rand(0, 360), 90);
    }
}
