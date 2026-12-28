package dev.kiso.ninkai.client.yasha.kenkai;

import dev.kiso.ninkai.client.camera.CutList;
import dev.kiso.ninkai.client.fx.Curve;
import dev.kiso.ninkai.client.fx.FxContext;
import dev.kiso.ninkai.client.fx.FxDraw;
import dev.kiso.ninkai.client.fx.FxModel;
import dev.kiso.ninkai.client.fx.FxRamp;
import dev.kiso.ninkai.client.fx.FxRegistry;
import dev.kiso.ninkai.client.fx.FxScreen;
import dev.kiso.ninkai.client.fx.FxStyle;
import dev.kiso.ninkai.client.fx.stage.Sakuga;
import dev.kiso.ninkai.client.jutsu.CoreCurve;
import dev.kiso.ninkai.client.yasha.Butai;
import dev.kiso.ninkai.client.yasha.YashaOugi;
import dev.kiso.ninkai.entity.yasha.kenkai.KenWaza;
import dev.kiso.ninkai.entity.yasha.kenkai.Moji;
import dev.kiso.ninkai.entity.yasha.kenkai.Suminagashi;
import dev.kiso.ninkai.sound.NkSounds;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

/**
 * 硯海の A級の技。
 * <ul>
 * <li>四字: 地を十字に割り、四つの枡に四つの字。無の枡だけに何も起こらない
 * <li>山水: 三つの岩山が描かれた所から立ち、横一文字がそれを断って走る。山の陰だけが残る
 * <li>墨流し: 地が水盤になる。落ちた滴が前の滴を押しのけて模様になり、紙が伏せられて写し取る
 * </ul>
 */
final class KenOugi {
    private static final Vec3 UP = new Vec3(0, 1, 0);
    /** 立っている山。横一文字の波は、この陰に入らない */
    private static final List<Vec3> YAMA = new ArrayList<>();
    private static long yamaAt;

    private KenOugi() {}

    static void register() {
        FxRegistry.register("yasha/ken/masu", KenOugi::masu);
        FxRegistry.register("yasha/ken/yoji", KenOugi::yoji);
        FxRegistry.register("yasha/ken/yama", KenOugi::yama);
        FxRegistry.register("yasha/ken/harai_mae", KenOugi::haraiMae);
        FxRegistry.register("yasha/ken/ichimonji", KenOugi::ichimonji);
        FxRegistry.register("yasha/ken/nagashi", KenOugi::nagashi);
        YashaOugi.register("kenkai.yoji", KenOugi::yojiCuts);
        YashaOugi.register("kenkai.sansui", KenOugi::sansuiCuts);
        YashaOugi.register("kenkai.suminagashi", KenOugi::nagashiCuts);
    }

    // ------------------------------------------------------------ 四字

    /** 十字と、外の枠。太い一画ずつで引く */
    private static void masu(FxContext c) {
        int life = Math.round(c.param(0, 200));
        float r = (float) KenWaza.YOJI_HIRO;
        Vec3 f = c.dir, s = new Vec3(-f.z, 0, f.x), g = new Vec3(c.pos.x, Kami.top(c.pos) + 0.02, c.pos.z);
        Vec3[][] l = {{f.scale(-r), f.scale(r)}, {s.scale(-r), s.scale(r)}, {f.scale(-r).add(s.scale(-r)), f.scale(-r).add(s.scale(r))}, {f.scale(-r).add(s.scale(r)), f.scale(r).add(s.scale(r))}, {f.scale(r).add(s.scale(r)), f.scale(r).add(s.scale(-r))}, {f.scale(r).add(s.scale(-r)), f.scale(-r).add(s.scale(-r))}};
        for (int i = 0; i < l.length; i++) {
            int k = i;
            float w = i < 2 ? 0.26F : 0.18F;
            Fude.Kata q = Fude.suji(l[i][0], l[i][1], 0, UP, 0, w, 0.08F, w * 1.4F, 0.5F, w * 0.85F, 0.92F, w * 1.35F, 1, w * 0.9F);
            int at = i < 2 ? 14 + 9 * i : 32 + 4 * i;
            c.after(at, () -> NkSounds.play(c.level, c.pos.add(l[k][0].scale(0.4)), "yasha.ken.harau", 0.9F, 0.8F + 0.05F * k));
            c.draw(at, life - at + 24, (d, t, a) -> Fude.hiku(d, g, q, 5 + 13 * k, false, CoreCurve.clamp(a / 7F), CoreCurve.clamp((a - (life - at)) / 24F), Ji.ima(), Ji.teri(), 40));
        }
    }

    /** 枡ひとつの面。i は {@link KenWaza#masu} の番号 */
    private static void men(FxDraw d, Vec3 at, Vec3 f, int i, float r, FxStyle s, float lift, float yure) {
        float sf = i < 2 ? -1 : 1, sr = i == 0 || i == 3 ? 1 : -1;
        d.at(at).cloth(s, 8, 8, (u, v, c) -> {
            float q = (0.02F + 0.98F * u) * r * sf, p = (0.02F + 0.98F * v) * r * sr;
            double x = f.x * q - f.z * p, z = f.z * q + f.x * p;
            c.set((float) x, (float) (Kami.top(at.add(x, 0, z)) - at.y) + lift + (yure > 0 ? yure * Mth.sin(u * 7 + v * 5 + d.time() * 0.8F) : 0), (float) z);
        });
    }

    /** 四つの枡に、四つの字。乾くと、それぞれの字の言うとおりになる */
    private static void yoji(FxContext c) {
        Moji[] m = new Moji[4];
        for (int i = 0; i < 4; i++) m[i] = Moji.at(Math.round(c.param(i, 6)));
        int kaku = Math.round(c.param(4, 18)), matsu = Math.round(c.param(5, 18)), due = kaku + matsu;
        float r = (float) KenWaza.YOJI_HIRO;
        Vec3 f = c.dir, up = f.scale(-1), o = c.pos;
        for (int i = 0; i < 4; i++) {
            int k = i;
            Vec3 at = KenWaza.masuCenter(o, f, i, r * 0.5);
            FxRamp iro = Ji.iro(m[i]);
            char ji = m[i].ji;
            boolean nashi = m[i] == Moji.NASHI;
            c.after(1 + 2 * i, () -> NkSounds.play(c.level, at, "yasha.ken.kaku_haya", 0.8F, 0.85F + 0.08F * k));
            c.draw(due + 26, (d, t, a) -> {
                float p = CoreCurve.clamp((a - 1.5F * k) / (kaku - 5F)), b = a - kaku, q = CoreCurve.smooth(b / (matsu * 0.8F)), gone = CoreCurve.clamp((a - due - 8) / 18F), h = r * 0.36F;
                float hot = a < due ? 0 : (float) Math.exp(-(a - due) * 0.16F);
                // 枡の面に、字の色が差していく
                if (b > 0) men(d, o, f, k, r, FxStyle.tile("noise").ramp(nashi ? FxRamp.WHITE : iro).heat(nashi ? 1.5F : 0.6F).glow(nashi ? 0.6F : 0.25F + 0.5F * hot).bloom(0.4F * hot).uvA(2, 2).edge(0.04F, 0.04F).edgeSoft(0.4F).alpha((nashi ? 0.75F : 0.16F + 0.40F * q + 0.3F * hot) * q * (1 - gone)).soft(0), 0.008F, 0);
                float e = Math.max(Ji.kaki(p), gone);
                Ji.chi(d, at, up, h * 1.05F, h * 1.05F, Ji.sumi(ji).ramp(Kami.kami() == Kami.SHIRO ? Ji.USU : iro).erode(e).alpha(0.35F), 0.012F);
                Ji.chi(d, at, up, h, h, Ji.ima(ji).erode(e), 0.024F);
                if (b > 0 && !nashi) Ji.chi(d, at, up, h, h, Ji.hikaru(ji, iro).glow(0.6F + 0.4F * hot).bloom(0.3F + 0.8F * hot).erode(e).alpha(q * (0.75F + 0.25F * Mth.sin(a * (0.5F + 0.8F * q)))), 0.032F);
                if (a >= due - 7) kiku(d, m[k], at, o, f, k, up, r, h, a - due, gone);
            });
            c.after(due, () -> kiku(c, m[k], at, f, r));
        }
        c.after(due, () -> FxScreen.shake(0.65F, 9, o, 26));
    }

    /** 字が効く瞬間の、形。b=効いてから（負なら、効く前） */
    private static void kiku(FxDraw d, Moji m, Vec3 at, Vec3 o, Vec3 f, int i, Vec3 up, float r, float h, float b, float gone) {
        FxRamp iro = Ji.iro(m);
        Vec3 g = new Vec3(at.x, Kami.top(at), at.z);
        switch (m) {
            case OMOI -> {
                // 字そのものが、天から落ちてくる
                float fall = b < 0 ? 9.0F * (1 - (1 + b / 7) * (1 + b / 7)) : 0;
                for (int j = 0; j < 3; j++) {
                    float y = fall + 0.5F * j * (b < 0 ? 1 : 0);
                    d.at(g.add(0, 0.06 + y, 0)).cloth(Ji.hikaru('重', iro).glow(0.9F).bloom(0.7F).alpha((1 - 0.35F * j) * (1 - gone)).erode(gone), 2, 2, (u, v, c) -> c.set((float) (-up.z * (u * 2 - 1) * h * 1.15F + up.x * (1 - v * 2) * h * 1.15F), 0, (float) (up.x * (u * 2 - 1) * h * 1.15F + up.z * (1 - v * 2) * h * 1.15F)));
                }
                if (b > 0) for (int j = 0; j < 2; j++) {
                    float k = CoreCurve.out(CoreCurve.clamp((b - 2 * j) / 10F));
                    Ji.wa(d, at, r * 0.60F * k, 0.6F, 0, 360, Sumi.obi(iro, 0.9F).uvA(8, 1).erode(0.1F + 0.9F * k).alpha(1 - k), 0.05F);
                }
            }
            case MOERU -> {
                if (b < 0) return;
                float in = CoreCurve.out(CoreCurve.clamp(b / 4F)), out = CoreCurve.clamp((b - 7) / 15F);
                for (int j = 0; j < 9; j++) {
                    Vec3 p = at.add(f.scale((j / 3 - 1) * r * 0.32)).add(-f.z * (j % 3 - 1) * r * 0.32, 0, f.x * (j % 3 - 1) * r * 0.32);
                    float hh = 0.75F + 0.5F * Mth.frac(Mth.sin(j * 12.9F) * 43758.5F);
                    for (int l = 0; l < 2; l++) d.at(p.x, Kami.top(p), p.z).rotY(47 * j + b * (l == 0 ? 8 : -6)).cylinder(FxStyle.tile("flame", "noise").ramp(FxRamp.FIRE).glow(1).bloom(0.6F).uvA(3, 0.8F).uvB(2, 1).scrollA(0, 0.11F).scrollB(0, 0.05F).edge(0, 0.48F).erode(0.12F + 0.12F * l + 0.88F * out).soft(0), r * (0.17F - 0.05F * l), r * (0.09F - 0.05F * l), (2.4F + 1.4F * l) * hh * in);
                }
                Ji.tate(d, g.add(0, 1.4 + 0.16 * b, 0), up.scale(-1), h * 0.8F, Ji.hikaru('燃', FxRamp.FIRE).glow(1).bloom(1).erode(Math.max(out, 0.2F)));
            }
            case SAKASA -> {
                if (b < 0) return;
                float k = CoreCurve.clamp(b / 14F), y = 9 * k * k;
                for (int j = 0; j < 4; j++) d.at(g.add(0, Math.max(0.05, y - 0.9 * j), 0)).rotY(b * 3 * (j + 1)).cloth(Ji.hikaru('逆', iro).glow(0.9F).bloom(0.6F).alpha((1 - 0.22F * j) * (1 - k * k)).erode(0.5F * k), 2, 2, (u, v, c) -> c.set((float) (-up.z * (u * 2 - 1) * h + up.x * (1 - v * 2) * h), 0, (float) (up.x * (u * 2 - 1) * h + up.z * (1 - v * 2) * h)));
                for (int j = 0; j < 3; j++) d.at(g).rotY(40 * j + 9 * b).cylinder(FxStyle.tile("fude", "noise").ramp(iro).glow(0.8F).bloom(0.4F).uvA(7, 1).uvB(5, 1).scrollA(0, 0.16F).edge(0, 0.45F).erode(0.30F + 0.7F * k).alpha(0.45F).soft(0), r * (0.44F - 0.13F * j), r * (0.40F - 0.10F * j), 8.0F * CoreCurve.out(CoreCurve.clamp(b / 5F)));
            }
            default -> {
                if (b < 0) return;
                float k = CoreCurve.out(CoreCurve.clamp(b / 16F));
                Ji.wa(d, at, r * 0.42F * k, 0.10F, 0, 360, FxStyle.strip().ramp(FxRamp.WHITE).glow(0.9F).alpha(1 - k).soft(0), 0.04F);
            }
        }
    }

    private static void kiku(FxContext c, Moji m, Vec3 at, Vec3 f, float r) {
        Vec3 g = new Vec3(at.x, Kami.top(at), at.z);
        NkSounds.play(c.level, at, m == Moji.MOERU ? "yasha.ken.moeagaru" : "yasha.ken.ji." + m.name().toLowerCase(java.util.Locale.ROOT), 1.1F, 1);
        switch (m) {
            case OMOI -> {
                c.emit("dust_kick").ramp(FxRamp.GREY).matte().at(g.add(0, 0.12, 0)).ring(r * 0.35F, 0.4F).outward().speed(0.14F, 0.36F).drag(0.86F).life(12, 26).size(0.4F, 0.9F).playSpeed().alpha(0.7F, Curve.HOLD_FADE).burst(22);
                c.emit(FxStyle.spark().ramp(Ji.iro(m))).glow(1).bloom(0.6F).at(g.add(0, 0.1, 0)).ring(r * 0.35F, 0.8F).upward(80).speed(0.1F, 0.3F).drag(0.9F).life(8, 18).size(0.03F, 0.06F).burst(24);
            }
            case MOERU -> {
                c.emit("fire_ember").ramp(FxRamp.FIRE).glow(1).bloom(0.7F).at(g.add(0, 0.3, 0)).ring(r * 0.36F, 0.9F).upward(30).speed(0.12F, 0.44F).turbulence(0.018F, 0.9F).drag(0.94F).life(18, 44).size(0.03F, 0.07F).playSpeed().burst(46);
                c.emit("smoke_billow").ramp(FxRamp.DARK_SMOKE).matte().soft(0.6F).at(g.add(0, 1.8, 0)).ring(r * 0.3F, 0.8F).upward(18).speed(0.05F, 0.12F).drag(0.95F).life(26, 50).size(1.0F, 2.0F).alpha(0.5F, Curve.HOLD_FADE).playSpeed().after(6).burst(6);
                c.light(r, 0xFF8A3A, 1.8F, 18);
            }
            case SAKASA -> Sumi.tsubu(c, g.add(0, 0.1, 0), r * 0.40F, UP, 6, 0.20F, 0.62F, 0.06F, 0.18F).gravity(-0.02F).life(16, 30).burst(60);
            default -> { }
        }
    }

    private static void yojiCuts(Butai b, CutList l, int n) {
        Vec3 f = b instanceof KenButai k ? k.toward() : b.forward();
        l.gaze(2, 10, () -> b.at(0, 1.6, 0), 0.85F).gaze(n - 8, 8, null, 0);
        l.cut(26).from(() -> b.at(-0.9, 1.45, 1.5)).to(() -> b.at(-0.7, 1.52, 1.25)).look(() -> b.at(0, 1.55, 0)).fov(-0.18F, -0.26F).roll(-3, 0).free();
        // 俯瞰。十字と枠が引かれていく
        l.cut(n - 30).from(l.me(0.6, 11.5, -3.0)).to(l.me(0.4, 13.0, -4.0)).look(l.me(0, 0, 0.6)).fov(0.16F, 0.24F).roll(2, 0).free();
        l.out(4);
    }

    // ------------------------------------------------------------ 山水

    /** 地に山の字と影がにじみ、描かれた山が、立体になって立ち上がる。やがて一文字に断たれて、頂が滑り落ちる */
    private static void yama(FxContext c) {
        int kage = Math.round(c.param(0, 18)), kiru = Math.round(c.param(1, 88)), i = Math.round(c.param(2, 0));
        float haya = c.param(3, 1.15F);
        Vec3 at = c.pos, f = c.dir, g = new Vec3(at.x, Kami.top(at), at.z);
        long now = c.level.getGameTime();
        if (now - yamaAt > 120) YAMA.clear();
        yamaAt = now;
        YAMA.add(at);
        Vec3 ken = c.entity() == null ? at.subtract(f.scale(8)) : c.entity().position();
        int todoku = kiru + Math.round((float) (Math.max(0, at.distanceTo(ken) - 1.5) / haya));
        float h = 1.15F, yaw = c.rand(-30, 30), katamuki = 0.42F;
        FxModel m = new FxModel("yasha/yama_" + (char) ('a' + i % 3)).wind(0.2F);
        float[] suberu = {0};
        m.body.animator.add((b, motion, time, dt) -> {
            int ue = b.bone("ue");
            float s = suberu[0];
            // 断ち口に沿って、斜めに滑る
            b.offset(ue, -30 * s, -30 * katamuki * s - 26 * s * s, 0);
            b.rotate(ue, 0, 0, 26 * s * s);
        });
        NkSounds.play(c.level, at, "yasha.ken.kaku", 1, 0.8F + 0.06F * i);
        int seed = c.random.nextInt(99);
        c.draw(kage + 14, (d, t, a) -> {
            float gone = CoreCurve.clamp((a - kage) / 14F), r = (float) KenWaza.SAN_FUTOSA + 0.7F;
            Ji.chi(d, at, f.scale(-1), r * 1.15F, Sumi.e("ink_blot").frameAt(0.85F * CoreCurve.clamp(a / kage)).alpha(0.55F).erode(gone), 0.010F);
            Ji.chi(d, at, f.scale(-1), r * 0.85F, Ji.ima('山').erode(Math.max(Ji.kaki(a / (kage * 0.7F)), gone)), 0.020F);
            Ji.wa(d, at, r, 0.2F, 90, 360 * CoreCurve.smooth(a / (kage * 0.8F)), Sumi.obi(Ji.ima(), Ji.teri()).erode(gone), 0.022F);
        });
        // 立ち上がる
        FxStyle iwa = m.plain().lit(0.75F).glow(0.02F).solid(true);
        c.draw(kage - 2, todoku - kage + 2 + 74, (d, t, a) -> {
            float in = CoreCurve.back(CoreCurve.clamp(a / 7F)), k = a - (todoku - kage + 2);
            suberu[0] = k < 0 ? 0 : CoreCurve.in(CoreCurve.clamp((k - 3) / 24F)) * 1.05F;
            float gone = CoreCurve.clamp((k - 38) / 30F), ue = CoreCurve.clamp((k - 22) / 14F);
            d.at(g.add(0, -5.8 * h * (1 - in), 0)).face(f).rotY(yaw);
            m.body.visible("ue", ue < 1);
            m.draw(d, h, iwa.erode(Math.max(gone, k > 22 ? ue * 0.5F : 0)));
        });
        c.after(kage - 1, () -> {
            NkSounds.play(c.level, at, "yasha.ken.yama", 1.3F, 0.9F + 0.08F * i);
            Sumi.uchi(c, at, 2.3F);
            c.emit("dust_kick").ramp(FxRamp.GREY).matte().at(g.add(0, 0.12, 0)).ring(1.6F, 0.4F).outward().speed(0.10F, 0.28F).drag(0.86F).life(12, 26).size(0.3F, 0.8F).playSpeed().alpha(0.6F, Curve.HOLD_FADE).burst(18);
            FxScreen.shake(0.6F, 8, at, 22);
        });
        // 断たれる
        c.after(todoku, () -> {
            NkSounds.play(c.level, at, "yasha.ken.tatsu", 1.2F, 0.95F + 0.06F * i);
            Vec3 s = new Vec3(-f.z, 0, f.x).yRot(-yaw * Mth.DEG_TO_RAD), o = g.add(0, 2.56 * h, 0);
            FxStyle hi = FxStyle.strip().ramp(FxRamp.WHITE).glow(1).bloom(1).edge(0.3F, 0.4F).soft(0);
            c.draw(9, (d, t, a) -> d.beam(hi.alpha(1 - t * t), o.add(s.scale(3.4)).add(0, 1.4, 0), o.add(s.scale(-3.4)).add(0, -1.4, 0), 0.16F * (1 - 0.7F * t)));
            Sumi.tsubu(c, o, 1.2F, f, 60, 0.10F, 0.40F, 0.05F, 0.14F).burst(26);
        });
        c.after(todoku + 24, () -> {
            Vec3 s = new Vec3(-f.z, 0, f.x).yRot(-yaw * Mth.DEG_TO_RAD), p = at.add(s.scale(-2.2));
            NkSounds.play(c.level, p, "yasha.ken.kuzureru", 1.1F, 1);
            Sumi.uchi(c, p, 2.0F);
            Sumi.kiri(c, p.add(0, 0.8, 0), 1.2F, 0.9F, 2.0F, 0.6F).burst(12);
            FxScreen.shake(0.4F, 7, p, 18);
        });
    }

    /** 払いの前。腰の高さに、細い一線が光って、断たれる面を見せる */
    private static void haraiMae(FxContext c) {
        int n = Math.round(c.param(0, 14));
        Vec3 f = c.dir, o = c.pos.add(0, 1.15, 0);
        NkSounds.play(c.level, c.pos, "yasha.ken.nuku", 1.2F, 0.8F);
        c.draw(n, (d, t, a) -> {
            float far = (float) KenWaza.SAN_SAKI, in = CoreCurve.out(CoreCurve.clamp(a / 7F));
            FxStyle s = FxStyle.strip().ramp(Kami.kami() == Kami.SHIRO ? Ji.SHU : FxRamp.WHITE).glow(1).bloom(0.5F).edge(0.1F, 0.45F).alpha(0.75F * (0.5F + 0.5F * t)).soft(0);
            d.at(o).cloth(s, 40, 1, (u, v, q) -> {
                float an = (u - 0.5F) * 168 * in * Mth.DEG_TO_RAD, r = 3.0F;
                Vec3 w = f.yRot(an);
                q.set((float) w.x * r, (v - 0.5F) * 0.05F, (float) w.z * r);
            });
            d.at(o.add(0, -1.10, 0)).cloth(Sumi.obi(Kami.kami() == Kami.SHIRO ? Ji.SHU : Ji.ima(), 0.4F).uvA(10, 1).alpha(0.16F + 0.24F * t).edge(0.05F, 0.30F), 40, 3, (u, v, q) -> {
                float an = (u - 0.5F) * 168 * Mth.DEG_TO_RAD, r = 1.5F + v * far * in;
                Vec3 w = f.yRot(an);
                Vec3 p = c.pos.add(w.scale(r));
                q.set((float) (w.x * r), (float) (Kami.top(p) - c.pos.y) + 0.06F, (float) (w.z * r));
            });
        });
    }

    /** 横一文字。墨の大波が半円に走る。山の陰には届かない */
    private static void ichimonji(FxContext c) {
        float haya = c.param(0, 1.15F), saki = c.param(1, 24);
        Vec3 f = c.dir, o = c.pos;
        List<Vec3> yama = List.copyOf(YAMA);
        int run = Math.round(saki / haya);
        NkSounds.play(c.level, o, "yasha.ken.ichimonji", 1.5F, 1);
        FxRamp ink = Ji.ima();
        float teri = Ji.teri();
        for (int j = 0; j < 3; j++) {
            int k = j;
            c.draw(run + 9, (d, t, a) -> {
                float r = Math.max(0.6F, Math.min(saki, a * haya) - 0.9F * k), gone = CoreCurve.clamp((a - run) / 9F), y = 1.15F + 0.28F * (k - 1);
                Fude.Kata q = (u, w) -> {
                    float an = (u - 0.5F) * 168 * Mth.DEG_TO_RAD;
                    Vec3 v = f.yRot(an);
                    float x = (float) v.x * r, z = (float) v.z * r;
                    w[0] = x;
                    w[1] = y + 0.12F * Mth.sin(u * 23 + a * 0.9F + k);
                    w[2] = z;
                    w[3] = 0;
                    w[4] = 0.9F;
                    w[5] = 0;
                    w[6] = kage(yama, o, v, r) * (0.34F + 0.42F * Mth.sin(u * Mth.PI)) * (k == 0 ? 1 : 0.55F) * (1 - 0.4F * gone);
                };
                Fude.hiku(d, o, q, 9 + 7 * k, false, 1, gone * 0.9F + 0.05F * k, ink, teri, 64);
            });
        }
        // 波の立ち上がり。縦の幕
        c.draw(run + 6, (d, t, a) -> {
            float r = Math.max(0.6F, Math.min(saki, a * haya)), gone = CoreCurve.clamp((a - run) / 6F);
            d.at(o).cloth(FxStyle.tile("fude", "noise").ramp(ink).heat(0.9F).glow(0.6F * teri).bloom(0.4F * teri).lit(0.3F * (1 - teri)).uvA(12, 1).uvB(7, 1).calm(0.35F).edge(0.02F, 0.40F).edgeSoft(0.1F).erode(0.16F + 0.84F * gone).soft(0), 72, 4, (u, v, q) -> {
                float an = (u - 0.5F) * 168 * Mth.DEG_TO_RAD;
                Vec3 w = f.yRot(an);
                float kk = kage(yama, o, w, r), hh = (0.4F + 2.1F * v) * (0.55F + 0.45F * Mth.sin(u * Mth.PI)), rr = r - 0.5F * v * v;
                q.set((float) w.x * rr, hh, (float) w.z * rr);
                q.erode = kk < 0.5F ? 1 : 0;
            });
        });
        c.every(1, n -> {
            if (n >= run) return;
            float r = n * haya;
            for (int j = 0; j < 4; j++) {
                Vec3 v = f.yRot(c.rand(-1.4F, 1.4F));
                if (kage(yama, o, v, r) < 0.5F) continue;
                Sumi.tsubu(c, o.add(v.scale(r)).add(0, 1.2, 0), 0.3F, v.add(0, 0.5, 0), 40, 0.10F, 0.34F, 0.05F, 0.14F).burst(3);
            }
        });
        FxScreen.shake(0.9F, 12, o, 34);
    }

    /** その向きの r の所に、波があるか。山の陰なら 0 */
    private static float kage(List<Vec3> yama, Vec3 o, Vec3 v, float r) {
        for (Vec3 y : yama) {
            double x = y.x - o.x, z = y.z - o.z, along = x * v.x + z * v.z, side = Math.abs(x * v.z - z * v.x);
            if (along > 0 && r > along && side < KenWaza.SAN_FUTOSA) return 0;
        }
        return 1;
    }

    private static void sansuiCuts(Butai b, CutList l, int n) {
        l.gaze(2, 10, () -> b.at(0, 1.5, 0), 0.85F).gaze(n - 8, 8, null, 0);
        l.cut(18).from(() -> b.at(1.6, 0.9, 2.4)).to(() -> b.at(1.3, 1.1, 2.1)).look(() -> b.at(0, 1.5, 0)).fov(-0.06F, -0.14F).roll(3, 0).free();
        l.cut(n - 22).from(() -> b.at(-1.9, 2.0, -2.6)).to(() -> b.at(-1.7, 2.5, -3.6)).look(() -> b.at(0.4, 1.0, 9)).fov(0.10F, 0.18F).roll(-2, 0).free();
        l.out(4);
    }

    // ------------------------------------------------------------ 墨流し

    /** 面の高さ */
    @FunctionalInterface
    private interface Men {
        float y(double x, double z);
    }

    /** 染みの無い、紙と水の白 */
    private static final FxRamp SHIRO = FxRamp.stops(0F, 0xEDE5D4, 0.5F, 0xF7F2E6, 1F, 0xFFFDF8);

    /** 模様を一枚、面に沿って描く。後の滴ほど上に重ねる */
    private static void moyou(FxDraw d, List<Suminagashi.Shizuku> l, Vec3 at, float t, Men y, float alpha, boolean nureru) {
        double[] o = new double[2];
        FxStyle kuro = FxStyle.tile("noise").ramp(Ji.KOI).heat(1.0F).glow(0).bloom(0).lit(0.2F).uvA(3, 1).edge(0, 0).edgeSoft(0.5F).erode(1 - alpha).solid(true).soft(0), shiro = FxStyle.tile("noise").ramp(SHIRO).heat(1.7F).glow(0.5F).bloom(0).uvA(3, 1).edge(0, 0).edgeSoft(0.5F).erode(1 - alpha).solid(true).soft(0);
        FxStyle fuchi = FxStyle.strip().ramp(Ji.USU).heat(1.2F).glow(nureru ? 0.35F : 0).edge(0, 0.4F).alpha(0.75F * alpha).soft(0);
        for (int i = 0; i < l.size(); i++) {
            Suminagashi.Shizuku s = l.get(i);
            if (t <= s.at()) continue;
            int k = i;
            float h = 0.006F * i;
            d.at(at).cloth(s.kuro() ? kuro : shiro, 56, 6, (u, v, c) -> {
                Suminagashi.fuchi(l, k, u * Mth.TWO_PI, Math.sqrt(v), t, o);
                c.set((float) o[0], y.y(o[0], o[1]) + h, (float) o[1]);
            });
            d.at(at).cloth(fuchi, 72, 1, (u, v, c) -> {
                Suminagashi.fuchi(l, k, u * Mth.TWO_PI, 0.965 + 0.035 * v, t, o);
                c.set((float) o[0], y.y(o[0], o[1]) + h + 0.0035F, (float) o[1]);
            });
        }
    }

    /** 地が水盤になり、滴が落ちるたびに模様が広がる。三度、大きな紙が伏せられて、墨を写し取る */
    private static void nagashi(FxContext c) {
        int seed = Math.round(c.param(0, 0));
        List<Suminagashi.Shizuku> l = Suminagashi.nagare(seed);
        Vec3 at = new Vec3(c.pos.x, Kami.top(c.pos), c.pos.z);
        float hiro = (float) Suminagashi.HIRO;
        int owari = KenWaza.NAGA_OWARI;
        if (KenButai.of(c) instanceof KenButai b) b.kari(KenButai.SUIBAN, 24, -1, 0, at, true);
        NkSounds.play(c.level, at, "yasha.ken.mizu", 1.3F, 1);
        FxStyle mizu = FxStyle.tile("noise").ramp(SHIRO).heat(1.7F).glow(0.45F).uvA(4, 2).edge(0, 0).edgeSoft(0.5F).soft(0), waku = FxStyle.tile("fude", "noise").ramp(Ji.KOI).heat(0.8F).glow(0).lit(0.2F).uvA(10, 1).uvB(7, 1).calm(0.3F).edge(0, 0.12F).edgeSoft(0.1F).soft(0);
        c.draw(owari + 24, (d, t, a) -> {
            float in = CoreCurve.smooth(a / 14F), gone = CoreCurve.clamp((a - owari) / 24F);
            // 盆の外は、溜めた墨
            d.at(at).cloth(waku.erode(Math.max(1 - in, gone)), 96, 5, (u, v, q) -> {
                float an = u * Mth.TWO_PI, r = hiro - 0.1F + 13.5F * v * in;
                q.set(Mth.sin(an) * r, 0.020F + 0.02F * v, Mth.cos(an) * r);
            });
            Ji.men(d, at, hiro * 1.10F, mizu.alpha(in * (1 - gone)), 0.014F);
            if (gone < 1) moyou(d, l, at, a, (x, z) -> 0.030F, 1 - gone, true);
            // 水の照り。面をゆっくり渡る
            for (int i = 0; i < 3; i++) d.at(at.add(0, 0.13, 0)).rotY(30 * i + a * 0.2F).discFlat(FxStyle.tile("umi_ami", "noise").ramp(FxRamp.WHITE).glow(0.8F).bloom(0.1F).uvA(3.4F + i, 3.4F + i).uvB(2, 2).scrollA(0.0022F * (i - 1), 0.0016F).erode(0.42F).alpha(0.20F * in * (1 - gone)).soft(0), hiro);
        });
        for (Suminagashi.Shizuku s : l) {
            Vec3 p = at.add(s.x(), 0.05, s.z());
            FxRamp iro = s.kuro() ? Ji.KOI : Ji.KAMI;
            // 滴が落ちて、王冠が立ち、輪が走る
            c.draw(Math.max(0, s.at() - 9), 9, (d, t, a) -> d.at(p.add(0, 7.5 * (1 - t * t), 0)).scale(1, 1.35F, 1).sphere(FxStyle.tile("noise").ramp(iro).heat(s.kuro() ? 0.8F : 1.6F).glow(s.kuro() ? 0 : 0.5F).fresnel(0.12F, 3).uvA(2, 1).edge(0, 0).soft(0), 0.42F));
            c.after(s.at(), () -> {
                NkSounds.play(c.level, p, "yasha.ken.shizuku", 1.1F, s.kuro() ? 0.8F : 1.15F);
                int sd = c.random.nextInt(99);
                c.draw(14, (d, t, a) -> {
                    Sumi.kan(d, Sumi.e("ink_drip", iro).frameAt(0.2F), p, 1.3F, Mth.sin(Math.min(1, t * 1.7F) * Mth.HALF_PI), Mth.clamp(t * 1.6F - 0.6F, 0, 1), sd);
                    for (int i = 0; i < 2; i++) Ji.wa(d, p, 0.5F + 5.5F * CoreCurve.out(CoreCurve.clamp((a - 3 * i) / 13F)), 0.12F, 0, 360, FxStyle.strip().ramp(FxRamp.WHITE).glow(0.8F).edge(0, 0.4F).alpha(0.7F * (1 - t)).soft(0), 0.05F);
                });
                c.emit("water_droplet").ramp(iro).glow(s.kuro() ? 0 : 0.4F).lit(0.3F).at(p).sphere(0.2F).upward(36).speed(0.10F, 0.34F).gravity(0.035F).drag(0.95F).life(10, 24).size(0.06F, 0.15F).pickFrame().streak(0.7F).dieOnHit().burst(16);
            });
        }
        // 紙を伏せる。先に影が落ち、写し取った紙が、めくれ上がって散る
        for (int i = 0; i < 3; i++) {
            int due = Suminagashi.UTSUSU[i], k = i;
            c.after(due - 16, () -> NkSounds.play(c.level, at.add(0, 6, 0), "yasha.ken.kami_ochiru", 1.2F, 1 - 0.05F * k));
            float yaw = c.rand(0, 90);
            c.draw(due - 18, 48, (d, t, a) -> {
                float b = a - 18, down = CoreCurve.clamp(a / 18F), y = b < 0 ? 13 * (1 - down * down) : 0.16F + 0.018F * b * b, gone = CoreCurve.clamp((b - 6) / 20F), side = 16;
                FxStyle kami = FxStyle.tile("nuno", "noise").ramp(SHIRO).heat(1.2F).glow(0.35F).lit(0.3F).uvA(5, 5).calm(0.6F).edge(0.02F, 0.02F).edgeSoft(0.3F).erode(gone).alpha(b < 0 ? 0.35F + 0.5F * down : 1).solid(b >= 0).soft(0);
                // 紙のうねりと、四隅のめくれ
                Men men = (x, z) -> {
                    double e = Math.max(Math.abs(x), Math.abs(z)) / side, uu = x / side * 0.5 + 0.5, vv = z / side * 0.5 + 0.5;
                    return (float) (0.55 * Math.sin(uu * 7 + a * 0.35) * Math.cos(vv * 6 - a * 0.28) * (b < 0 ? 1 - down : Math.min(1, b / 8)) + e * e * (b < 0 ? 1.8 * (1 - down) : 0.025 * b * b));
                };
                float si = Mth.sin(yaw * Mth.DEG_TO_RAD), co = Mth.cos(yaw * Mth.DEG_TO_RAD);
                if (b < 0) Ji.men(d, at, hiro * 1.05F, FxStyle.tile("noise").ramp(Ji.KOI).glow(0).alpha(0.34F * down).edge(0, 0).edgeSoft(0.5F).soft(0), 0.12F);
                d.at(at.add(0, y + 0.08, 0)).rotY(yaw).cloth(kami, 18, 18, (u, v, q) -> {
                    float x = (u * 2 - 1) * side, z = (v * 2 - 1) * side;
                    q.set(x, men.y(x, z), z);
                });
                if (b >= 0 && b < 26) moyou(d, l, at, due, (x, z) -> y + 0.10F + men.y(co * x - si * z, si * x + co * z), 1 - gone, false);
            });
            c.after(due, () -> {
                NkSounds.play(c.level, at, "yasha.ken.utsusu", 1.5F, 1 + 0.06F * k);
                FxScreen.flash(0xFFFFFF, 0.30F, 6);
                FxScreen.shake(0.7F, 9, at, 26);
                c.emit("paper_fold").glow(0.3F).lit(0.4F).at(at.add(0, 0.6, 0)).ring(hiro * 0.7F, 0.6F).outward().lift(0.06F).speed(0.05F, 0.2F).drag(0.95F).gravity(0.002F).turbulence(0.01F, 0.6F).life(24, 50).size(0.10F, 0.24F).pickFrame().tumble().spin(-12, 12).burst(26);
            });
        }
    }

    private static void nagashiCuts(Butai b, CutList l, int n) {
        l.gaze(2, 10, () -> b.at(0, 1.3, 0), 0.85F).gaze(n - 8, 8, null, 0);
        l.cut(15).from(() -> b.at(-1.4, 1.2, 2.2)).to(() -> b.at(-1.1, 1.0, 1.9)).look(() -> b.at(0.2, 1.1, 0.8)).fov(-0.08F, -0.16F).roll(-3, 0).free();
        // 真上から。最初の一滴が落ちて、墨の円が開く
        Vec3 h = b.who.home();
        l.cut(n - 19).from(() -> h.add(1.0, 15, 3.0)).to(() -> h.add(0.6, 13, 2.2)).look(() -> h).fov(0.10F, 0.18F).roll(4, 0).free();
        l.out(4);
    }
}
