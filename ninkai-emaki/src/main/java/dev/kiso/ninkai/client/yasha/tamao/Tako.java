package dev.kiso.ninkai.client.yasha.tamao;

import dev.kiso.ninkai.client.fx.Curve;
import dev.kiso.ninkai.client.fx.FxContext;
import dev.kiso.ninkai.client.fx.FxDraw;
import dev.kiso.ninkai.client.fx.FxModel;
import dev.kiso.ninkai.client.fx.FxPath;
import dev.kiso.ninkai.client.fx.FxRamp;
import dev.kiso.ninkai.client.fx.FxStyle;
import dev.kiso.ninkai.client.jutsu.CoreCurve;
import dev.kiso.ninkai.combat.Targets;
import dev.kiso.ninkai.entity.yasha.Migaru;
import dev.kiso.ninkai.entity.yasha.Yasha;
import dev.kiso.ninkai.entity.yasha.Yasha.Scene;
import dev.kiso.ninkai.entity.yasha.tamao.Itomaki;
import dev.kiso.ninkai.entity.yasha.tamao.TamaoShibai;
import dev.kiso.ninkai.entity.yasha.tamao.TamaoWaza;
import javax.annotation.Nullable;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

/** 大凧。玉緒の足の下で風を受けて傾き、傷めば紙が破れ、墜ちれば地に横たわる。三本の尾と、地の糸巻きへ垂れる凧糸も描く */
final class Tako {
    static final float OOKISA = 0.80F;
    private static final FxRamp SHIRO = FxRamp.stops(0F, 0x4A4450, 0.4F, 0xB8AEA8, 0.75F, 0xF2EADC, 1F, 0xFFFFFF), AKA = FxRamp.stops(0F, 0x2E060A, 0.4F, 0xA81C20, 0.75F, 0xE84A34, 1F, 0xFFB49A);
    private static final int ATO = 34;

    private final TamaButai b;
    private final FxModel tako = new FxModel("yasha/tako").wind(1.3F), maki = new FxModel("yasha/itomaki");
    private final Vec3[] ato = new Vec3[ATO];
    private int kazu;
    private Vec3 v = Vec3.ZERO;
    private float bank, pitch, yaw, haba;
    private long last = -1;
    /** 糸の震え・糸巻きの跳ね・紙の赤らみ（残り tick） */
    int furue, hane, moeru;
    /** 張り替えで、紙の戻った枚数 */
    private int hatta = 6;

    Tako(TamaButai b) {
        this.b = b;
    }

    // ------------------------------------------------------------ 居所

    /** 糸が切れて墜ちているか */
    @Nullable
    private Itomaki ito() {
        return Itomaki.of(b.who);
    }

    private boolean ochita() {
        Itomaki i = ito();
        return i != null && i.zan() != null && (b.now() != TamaoShibai.OCHIRU || b.moved(TamaoShibai.OCHI));
    }

    /** 足の下 */
    private Vec3 ashi(float partial) {
        Vec3 p = b.who.getPosition(partial);
        // 跳んでいる間、凧は下で待つ
        if (Migaru.is(b.now())) {
            double g = Targets.groundY(b.who.level(), p.x, p.y, p.z, 2, 6);
            if (!Double.isNaN(g)) return new Vec3(p.x, Math.min(p.y, g + TamaoShibai.UKI) - 0.10, p.z);
        }
        return p.add(0, -0.10, 0);
    }

    void tick() {
        Vec3 p = ashi(1);
        if (kazu == 0 || p.distanceToSqr(ato[0]) > 64) {
            java.util.Arrays.fill(ato, p);
            kazu = ATO;
        }
        v = v.lerp(p.subtract(ato[0]), 0.35);
        System.arraycopy(ato, 0, ato, 1, ATO - 1);
        ato[0] = p;
        if (furue > 0) furue--;
        if (hane > 0) hane--;
        if (moeru > 0) moeru--;
        Vec3 f = b.forward(), r = new Vec3(-f.z, 0, f.x);
        float a = b.who.tickCount;
        boolean low = !b.takai();
        bank += ((float) Mth.clamp(v.dot(r) * 62, -20, 20) + (low ? 1.5F : 4) * Mth.sin(a * 0.11F) - bank) * 0.2F;
        pitch += ((float) Mth.clamp(-6 - v.dot(f) * 26 + v.y * 40, -30, 26) * (low ? 0.4F : 1) + 2 * Mth.sin(a * 0.083F) - pitch) * 0.2F;
        yaw = b.who.yBodyRot;
        haba = (float) v.length();
        // 風が紙を鳴らす
        FxContext c = b.fx(p, Hi.UP);
        if (haba > 0.2F && b.who.tickCount % 2 == 0 && !ochita() && b.scene() != Scene.FAREWELL) c.emit(FxStyle.strip()).ramp(FxRamp.WIND).glow(0.5F).at(p.add(r.scale(c.rand(-1.6F, 1.6F))).add(v.scale(3))).dir(v.scale(-1), 6).speed(0.10F, 0.24F).life(7, 13).size(0.012F, 0.022F).streak(18).alpha(0.35F, Curve.BELL).burst(1);
        // 三の段は、凧の縁が燃えている
        if ((b.dan() >= 3 && b.scene() == Scene.FIGHT || moeru > 0) && !ochita()) {
            Vec3 q = p.subtract(f.scale(1.6));
            for (int i = 0; i < 2; i++) c.emit("fire_ember").ramp(Hi.KIN).glow(1).bloom(0.8F).at(q.add(r.scale(c.rand(-1.3F, 1.3F)))).inherit(v.scale(0.4)).upward(50).speed(0.01F, 0.05F).turbulence(0.010F, 0.7F).gravity(-0.002F).drag(0.95F).life(14, 34).size(0.03F, 0.08F).playSpeed().burst(1);
            if (b.who.tickCount % 3 == 0) c.emit("fire_tongue").ramp(FxRamp.FIRE).glow(1).bloom(0.7F).at(q.add(r.scale(c.rand(-1.3F, 1.3F)))).inherit(v.scale(0.6)).upward(20).speed(0.03F, 0.07F).life(8, 14).size(0.16F, 0.30F).playSpeed().burst(1);
        }
    }

    /** 紙が破れて舞う */
    void yabureru(FxContext c, Vec3 at, int n) {
        for (int i = 0; i < 2; i++) c.emit(FxStyle.tile("nuno", "noise")).ramp(i == 0 ? SHIRO : AKA).glow(0.05F).lit(0.6F).at(at).box(1.5F, 0.2F, 1.8F).upward(80).speed(0.03F, 0.14F).gravity(0.003F).drag(0.94F).turbulence(0.012F, 0.6F).tumble().spin(-14, 14).life(40, 90).size(0.06F, 0.18F).dieOnHit().burst(n);
    }

    // ------------------------------------------------------------ 描く

    void draw(FxDraw d, float a) {
        Scene s = b.scene();
        if (s == null || s == Scene.BURN) return;
        Itomaki i = ito();
        Vec3 zan = i == null ? null : i.zan();
        int kizu = i == null ? 0 : i.kizu();
        float partial = d.partial();
        boolean down = ochita(), hari = i != null && i.mode() == Itomaki.HARIKAE;
        Vec3 at = ashi(partial);
        float y = b.who.tickCount == last ? yaw : yaw, bk = bank, pt = pitch, roll = 0, high = 1;
        if (i != null && i.mode() == Itomaki.OITA) {
            // 降りて、傍に寝かせてある
            Vec3 f = b.forward(), g = b.who.home();
            float t = CoreCurve.smooth(CoreCurve.clamp((b.who.sceneAge() + partial - 40) / 26F));
            Vec3 side = b.at(1.9, 0, -1.6);
            double gy = Targets.groundY(b.who.level(), side.x, side.y, side.z, 3, 6);
            at = at.lerp(new Vec3(side.x, (Double.isNaN(gy) ? side.y : gy) + 0.10, side.z), t);
            y += 34 * t;
            bk *= 1 - t;
            pt *= 1 - t;
        } else if (b.now() == TamaoShibai.OCHIRU && !down) {
            float t = b.who.moveAge() + partial;
            y += t * 34;
            bk = 34 * Mth.sin(t * 0.5F);
            pt = 24 * Mth.cos(t * 0.43F);
        } else if (down && zan != null) {
            float t = hari ? CoreCurve.clamp((i.age(partial) - 16) / 16F) : 0;
            at = zan.add(b.forward().yRot(1.9F).scale(1.4)).add(0, 0.16, 0).lerp(at, CoreCurve.smooth(t));
            y = Mth.rotLerp(CoreCurve.smooth(t), i.getId() * 77 % 360, yaw);
            bk = 7 * (1 - t);
            pt = -5 * (1 - t);
            if (hari) hatta = Mth.clamp((int) ((i.age(partial) - 8) / 3.2F), 0, 6);
        } else hatta = 6;
        if (b.now() == TamaoWaza.SAKASA && b.scene() == Scene.FIGHT) roll = kaeru(b.who.moveAge() + partial);
        // 破れた紙。傷みに応じて、尾の方から順に
        int yabu = hari ? 6 - hatta : (int) Math.ceil(Math.min(100, kizu) / 100F * 6 - 0.01F);
        int[] jun = {1, 4, 2, 5, 0, 3};
        for (int k = 0; k < 6; k++) {
            boolean torn = false;
            for (int j = 0; j < yabu; j++) torn |= jun[j] == k;
            tako.body.visible("k" + k / 2 + k % 2, !torn);
            tako.body.visible("y" + k / 2 + k % 2, torn);
        }
        Vec3 look = Vec3.directionFromRotation(0, y);
        d.at(at).litFrom(at.add(0, 0.6, 0)).face(look).rotZ(roll).rotX(pt).rotZ(bk);
        float uk = down ? 0 : 0.03F * Mth.sin(a * 1.7F) * Math.min(1, haba * 4);
        d.move(0, uk, 0);
        float aka = moeru > 0 ? moeru / 20F : 0;
        tako.draw(d, OOKISA * high, tako.plain().lit(0.62F).glow(0.15F + 0.4F * aka).solid(true));
        if (!down) o(d, a, look, 1);
        itoTo(d, a, i, partial);
    }

    /** 逆さ花火の始まりで、凧ごと裏返る */
    private static float kaeru(float t) {
        float u = CoreCurve.clamp((t - 54) / 10F);
        return 360 * CoreCurve.smooth(u);
    }

    /** 三本の尾。進めば来た道をなぞり、止まれば垂れて揺れる */
    private void o(FxDraw d, float a, Vec3 look, float alpha) {
        String[] from = {"o_l", "o_c", "o_r"};
        Vec3 r = new Vec3(-look.z, 0, look.x);
        float go = CoreCurve.clamp(haba * 5);
        for (int k = 0; k < 3; k++) {
            Vec3 o = tako.at(from[k]);
            if (o == null) continue;
            FxPath p = new FxPath();
            int n = k == 1 ? 20 : 15;
            Vec3[] v = new Vec3[n + 1];
            Vec3 off = o.subtract(ato[0]);
            for (int j = 0; j <= n; j++) {
                float u = j / (float) n, q = Math.min(ATO - 1.01F, j * 1.25F);
                int i0 = (int) q;
                Vec3 h = ato[i0].lerp(ato[i0 + 1], q - i0).add(off).add(0, -0.05 * j, 0);
                Vec3 s = o.subtract(look.scale(0.17 * j)).add(0, -0.115 * j * (0.4 + 0.6 * u), 0);
                double w = 0.05 + 0.26 * u;
                Vec3 yura = r.scale(w * Mth.sin(a * 0.22F - j * 0.62F + k * 2)).add(0, 0.5 * w * Mth.sin(a * 0.19F - j * 0.5F + k), 0);
                v[j] = s.lerp(h, go).add(yura);
            }
            // 急に落ちたり曲がったりしても、布らしく丸くしなる
            for (int g = 0; g < 4; g++) for (int j = 1; j < n; j++) v[j] = v[j].scale(0.5).add(v[j - 1].scale(0.25)).add(v[j + 1].scale(0.25));
            for (int j = 0; j <= n; j++) p.add(v[j], (k == 1 ? 0.15F : 0.10F) * (1 - 0.35F * j / n));
            FxStyle nuno = FxStyle.tile("nuno", "noise").ramp(k == 1 ? AKA : SHIRO).glow(0.14F).lit(0.62F).edge(0.01F, 0.06F).uvA(4, 1).uvB(2, 1).heat(0.95F).solid(true).alpha(alpha);
            d.ribbon(nuno, p);
        }
    }

    // ------------------------------------------------------------ 糸

    /** 凧糸と糸巻き */
    private void itoTo(FxDraw d, float a, @Nullable Itomaki i, float partial) {
        if (i == null || i.mode() == Itomaki.SHIMAU || i.mode() == Itomaki.OITA) return;
        Vec3 g = i.getPosition(partial), top = tako.at("ito_s");
        float pyon = hane > 0 ? 0.5F * Mth.sin(Mth.PI * (12 - hane + partial) / 12F) : 0;
        boolean kire = i.mode() != Itomaki.HIKU;
        Vec3 m = g.add(0, 0.05 + Math.max(0, pyon), 0);
        d.at(m).litFrom(g.add(0, 0.8, 0)).rotY(kire ? i.getId() * 51 : -yaw).rotZ(kire ? 78 : 0);
        d.move(0, kire ? 0.3 : 0, 0);
        maki.draw(d, 0.92F, maki.plain().lit(0.62F).glow(0.12F).solid(true));
        Vec3 e = maki.at("ito");
        if (e == null) return;
        FxPath p = new FxPath();
        float aka = furue / 14F, kz = i.kizu() / 100F;
        if (kire) {
            // 切れた糸が、地に波打つ
            for (int j = 0; j <= 18; j++) p.add(e.x + j * 0.16, Mth.lerp(Math.min(1, j / 3F), e.y, g.y + 0.05), e.z + 0.35 * Mth.sin(j * 0.8F), 0.018F, 1);
        } else {
            if (top == null) return;
            double len = top.distanceTo(e);
            for (int j = 0; j <= 22; j++) {
                float u = j / 22F, b4 = 4 * u * (1 - u);
                Vec3 q = e.lerp(top, u).add(0, -0.10 * len * b4, 0).add(0.05 * b4 * Mth.sin(a * 0.3F + j) + 0.32 * aka * b4 * Mth.sin(a * 2.9F + j * 1.6F), 0, 0.05 * b4 * Mth.cos(a * 0.27F + j) + 0.32 * aka * b4 * Mth.cos(a * 2.6F + j * 1.3F));
                p.add(q, 0.020F + 0.012F * aka);
            }
        }
        d.ribbon(FxStyle.strip().ramp(kz > 0.3F ? Hi.BENI : SHIRO).heat(1.1F).glow(0.45F + 0.5F * aka).bloom(0.4F * kz + 0.6F * aka).lit(0.3F).edge(0, 0.2F).soft(0), p);
        // 糸に結んだ小旗。どこを斬ればよいかが、遠目にも分かる
        if (!kire) for (int j = 2; j < 9; j += 2) {
            Vec3 q = p.point(j);
            float w = 12 * Mth.sin(a * 0.3F + j);
            d.at(q).rotY(-yaw + 20 * Mth.sin(a * 0.13F + j)).rotZ(w).move(0, -0.13, 0).quad(FxStyle.tile("nuno", "noise").ramp(j % 4 == 0 ? AKA : SHIRO).glow(0.25F).lit(0.5F).edge(0.06F, 0.06F).edgeSoft(0.1F).solid(true), 0.05F, 0.14F);
        }
        // 斬れる物には、足元に輪が息をする
        if (!kire && b.scene() == Scene.FIGHT) {
            float iki = 0.5F + 0.5F * Mth.sin(a * 0.16F);
            d.at(g.add(0, 0.04, 0)).ring(FxStyle.strip().ramp(Hi.GIN).glow(0.8F).bloom(0.4F).edge(0, 0.45F).alpha(0.30F + 0.25F * iki).soft(0.3F), 0.62F + 0.06F * iki, 0.74F + 0.06F * iki);
        }
    }
}
