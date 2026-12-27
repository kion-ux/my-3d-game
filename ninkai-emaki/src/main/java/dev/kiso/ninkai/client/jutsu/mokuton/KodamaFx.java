package dev.kiso.ninkai.client.jutsu.mokuton;

import static dev.kiso.ninkai.jutsu.pack.mokuton.Kodama.*;

import dev.kiso.ninkai.client.fx.Curve;
import dev.kiso.ninkai.client.fx.FxContext;
import dev.kiso.ninkai.client.fx.FxGround;
import dev.kiso.ninkai.client.fx.FxModel;
import dev.kiso.ninkai.client.fx.FxPath;
import dev.kiso.ninkai.client.fx.FxRamp;
import dev.kiso.ninkai.client.fx.FxRegistry;
import dev.kiso.ninkai.client.fx.FxStyle;
import dev.kiso.ninkai.client.jutsu.CoreCurve;
import dev.kiso.ninkai.sound.NkSounds;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

/** 木遁・木霊の癒しの見た目: 輪になって小枝の手を打つ切り株の子と、拍ごとに広がる年輪、傷へ飛んでいく若葉の灯 */
final class KodamaFx {
    private static final Vec3 UP = new Vec3(0, 1, 0);
    /** 日なたの若葉から、花粉の金へ */
    private static final FxRamp HI = FxRamp.stops(0F, 0x2E6A1E, 0.35F, 0x7CC43A, 0.62F, 0xD4EE74, 0.85F, 0xFFF6B4, 1F, 0xFFFFF0);
    /** 輪の一人ずつの音の高さ（五音） */
    private static final float[] OTO = {1F, 1.1225F, 1.3348F, 1.4983F, 1.7818F, 0.8909F};
    private static final String[] TOP = {"top_ha", "top_hana", "top_kinoko"};

    private KodamaFx() {}

    static void register() {
        FxRegistry.register("mokuton/kodama/wa", KodamaFx::wa);
        FxRegistry.register("mokuton/kodama/morau", KodamaFx::morau);
    }

    private static Vec3 seki(FxContext c, Vec3 at, int i) {
        return at.add(c.param(i * 3, 0), c.param(i * 3 + 1, 0), c.param(i * 3 + 2, 0));
    }

    /** 一人ぶん */
    private static final class Ko {
        final FxModel m = new FxModel("jutsu/kodama");
        final FxStyle hada = m.plain().glow(0.10F).soft(0);
        final Vec3 at, face;
        final float size;
        final int no, deru, utau;
        int kaeru = -1;

        Ko(Vec3 at, Vec3 face, float size, int no, int top) {
            this.at = at;
            this.face = face;
            this.size = size;
            this.no = no;
            deru = DERU + 2 * no;
            utau = deru + 20 + (no * 3 - (deru + 20) % 20 + 40) % 20;
            for (int i = 0; i < TOP.length; i++) m.body.visible(TOP[i], i == top);
        }
    }

    private static void wa(FxContext c) {
        Vec3 at = c.pos;
        Entity who = c.entity();
        FxGround g = c.ground(9);
        int n = 0;
        while (n < KAZU && (c.param(n * 3, 0) != 0 || c.param(n * 3 + 2, 0) != 0)) n++;
        Ko[] ko = new Ko[n];
        int top = c.random.nextInt(3);
        for (int i = 0; i < n; i++) {
            Vec3 p = seki(c, at, i), in = at.subtract(p).multiply(1, 0, 1);
            ko[i] = new Ko(p, in.lengthSqr() < 0.01 ? c.dir : in.normalize(), 0.82F + 0.34F * c.random.nextFloat(), i, (top + i) % 3);
        }
        boolean[] owari = {false};
        c.every(SHIME + 34, t -> {
            // 術者がいなくなったら、すぐ土へ帰る
            if (!owari[0] && (t >= SHIME + 6 || who instanceof LivingEntity l && !l.isAlive() || who != null && who.isRemoved())) {
                owari[0] = true;
                for (Ko k : ko) k.kaeru = t < k.deru ? t - 40 : t + k.no;
            }
            for (Ko k : ko) ugoku(c, k, t, owari[0]);
            if (owari[0]) return;
            if (t == KAESU1 || t == KAESU2) for (Ko k : ko) if (k.no % 2 == (t == KAESU1 ? 0 : 1)) NkSounds.play(c.level, k.at.add(0, 0.6, 0), "mokuton.kodama.kon", 0.55F, OTO[k.no] * 0.75F);
            if (t >= HAKU && t < SHIME && t % HAKU == 0) nami(c, at, g, 0.75F);
            if (t == SHIME) {
                nami(c, at, g, 1);
                NkSounds.play(c.level, at.add(0, 0.6, 0), "mokuton.kodama.musubi", 1.2F, 1);
                for (Ko k : ko) hibi(c, k, 1.6F);
            }
        });
        for (Ko k : ko) c.draw(k.deru, SHIME + 40 - k.deru, (d, u, age) -> {
            float t = age + k.deru;
            if (k.kaeru >= 0 && t > k.kaeru + 25 || k.kaeru < -1) return;
            k.m.draw(d.push().at(k.at).face(k.face), k.size, k.hada);
            d.pop();
        });
        // 手を打った所から、呼びかけが地面を渡っていく
        c.after(TE1, () -> nami(c, at, g, 0.45F));
        c.after(TE2, () -> nami(c, at, g, 0.45F));
    }

    private static void ugoku(FxContext c, Ko k, int t, boolean owari) {
        if (t == k.deru - 1 && !owari) k.m.play("deru");
        if (t == k.deru && !owari) {
            NkSounds.play(c.level, k.at, "mokuton.kodama.mori", 0.5F, 0.92F + 0.05F * k.no);
            mori(c, k, 3);
        }
        if (t == k.deru + 7 && !owari) {
            // ぽんと跳ね出る
            NkSounds.play(c.level, k.at.add(0, 0.5, 0), "mokuton.kodama.pon", 0.8F, OTO[k.no]);
            mori(c, k, 9);
            Te.leaves(c, "leaf_1", Te.AO).at(k.at.add(0, 0.3, 0)).sphere(0.3F).upward(40).speed(0.08F, 0.20F).life(18, 34).size(0.06F, 0.11F).burst(6);
        }
        if (t == k.deru + 14 && !owari) c.emit("smoke_poof").ramp(Te.DUST).matte().soft(0.5F).at(k.at.add(0, 0.08, 0)).ring(0.35F, 0.1F).outward().speed(0.03F, 0.07F).drag(0.86F).life(9, 15).size(0.12F, 0.24F).burst(5);
        if (t == k.utau && !owari) k.m.play("utau");
        if (t >= k.utau && !owari && t < SHIME - 6) {
            int q = (t - k.utau) % 40;
            if (q == 4 || q == 24 || q == 28) {
                NkSounds.play(c.level, k.at.add(0, 0.6, 0), "mokuton.kodama.kon", q == 28 ? 0.35F : 0.5F, OTO[k.no] * (q == 28 ? 1.4983F : 1));
                hibi(c, k, q == 28 ? 0.7F : 1);
            }
        }
        if (t == k.kaeru) k.m.play("kaeru");
        if (t == k.kaeru + 18 && k.kaeru >= 0) {
            NkSounds.play(c.level, k.at, "mokuton.kodama.mori", 0.5F, 1.1F);
            mori(c, k, 6);
            // あとに芽がひとつ残る
            float s = 0.26F + 0.10F * Te.hash(k.no);
            c.draw(70, (d, u, age) -> Te.sprout(d, k.at, CoreCurve.back(age / 8F), age, s, 1 - CoreCurve.smooth((age - 54) / 16F)));
        }
    }

    private static void mori(FxContext c, Ko k, int stones) {
        c.emit("rock_pebble").ramp(Te.DUST).matte().at(k.at.add(0, 0.08, 0)).ring(0.32F, 0.15F).upward(34).speed(0.06F, 0.15F).gravity(0.03F).bounce(0.3F).life(12, 22).size(0.03F, 0.08F).burst(stones);
        c.emit("smoke_poof").ramp(Te.DUST).matte().soft(0.5F).at(k.at.add(0, 0.1, 0)).ring(0.3F, 0.1F).outward().speed(0.02F, 0.06F).drag(0.88F).life(10, 18).size(0.14F, 0.28F).burst(3);
    }

    /** 打った小枝の手から、小さな音の輪と葉の灯 */
    private static void hibi(FxContext c, Ko k, float much) {
        Vec3 te = k.at.add(k.face.scale(0.62 * k.size)).add(0, 0.42 * k.size, 0);
        FxStyle ring = FxStyle.brushRing(0.85F, 0.09F).ramp(HI).glow(0.35F).bloom(0.2F).soft(0);
        c.draw(7, (d, t, age) -> d.billboard(ring.erode(0.25F + 0.75F * t).alpha(0.55F), te, (0.10F + 0.20F * CoreCurve.out(t)) * much, 0));
        c.emit(FxStyle.glow()).ramp(HI).glow(0.7F).bloom(0.35F).at(te).sphere(0.12F).dir(UP, 50).speed(0.02F, 0.06F).lift(0.015F).drag(0.93F).turbulence(0.01F, 0.4F).life(14, 28).size(0.018F, 0.04F).burst(Math.round(3 * much));
    }

    /** 年輪のように、二重の輪が地を渡る */
    private static void nami(FxContext c, Vec3 at, FxGround g, float a) {
        FxStyle line = FxStyle.tile("flow", "noise").uvA(16, 1).uvB(9, 1).calm(0.5F).ramp(HI).glow(0.35F).bloom(0.15F).soft(0.2F).edge(0.3F, 0.4F).edgeSoft(0.6F);
        c.draw(24, (d, t, age) -> {
            for (int i = 0; i < 2; i++) {
                float q = 0.7F + ((float) R - 0.9F) * CoreCurve.out(t) - i * 0.55F * (0.4F + t), w = 0.16F - 0.06F * i;
                if (q > 0.3F) d.groundRing(line.alpha(a * (1 - 0.45F * i) * (1 - t * t)).erode(0.15F + 0.75F * t), at, q - w, q + w, 0.03F, g);
            }
        });
    }

    // ------------------------------------------------------------ 傷へ

    /** 席の一つ一つから若葉の灯が弧を描いて飛び、胸で小さくひらく */
    private static void morau(FxContext c) {
        if (!(c.entity() instanceof LivingEntity me)) return;
        Vec3 at = c.target;
        boolean kizu = c.scale > 0.8F;
        FxStyle tail = FxStyle.tile("flow").uvA(1, 1).calm(0.6F).ramp(HI).glow(0.5F).bloom(0.3F).soft(0.1F).edge(0.2F, 0.4F).edgeSoft(0.6F), leaf = FxStyle.sprite("leaf_1").ramp(HI).glow(0.35F).bloom(0.2F).soft(0);
        int n = 0;
        while (n < KAZU && (c.param(n * 3, 0) != 0 || c.param(n * 3 + 2, 0) != 0)) n++;
        for (int i = 0; i < n; i++) {
            if (!kizu && i % 2 == 1) continue;
            Vec3 from = seki(c, at, i).add(0, 0.7, 0), side = new Vec3(from.z - at.z, 0, at.x - from.x).normalize();
            float bow = 0.5F + 0.6F * c.random.nextFloat(), high = 0.7F + 0.8F * c.random.nextFloat(), spin = c.rand(0, 360);
            FxPath p = new FxPath();
            c.draw(i, 13, (d, t, age) -> {
                Vec3 to = me.getPosition(d.partial()).add(0, me.getBbHeight() * 0.58, 0);
                float head = CoreCurve.smooth(Math.min(1, age / 10F)), foot = CoreCurve.smooth(Mth.clamp((age - 3.5F) / 9F, 0, 1));
                p.clear();
                for (int j = 0; j <= 9; j++) {
                    float u = Mth.lerp(j / 9F, foot, head);
                    Vec3 q = from.lerp(to, u).add(side.scale(bow * Mth.sin(u * Mth.PI))).add(0, high * Mth.sin(u * Mth.PI), 0);
                    p.add(q, 0.055F * Mth.sin(j / 9F * Mth.PI * 0.85F));
                }
                if (head - foot > 0.02F) d.ribbon(tail.alpha(0.85F), p);
                if (age < 10) d.billboard(leaf.frameAt((age * 0.12F) % 1), p.point(9), 0.12F, spin + age * 22);
            });
        }
        if (!kizu) return;
        FxStyle ring = FxStyle.brushRing(0.86F, 0.10F).ramp(HI).glow(0.3F).bloom(0.2F).soft(0.1F);
        c.after(9, () -> {
            if (!me.isAlive()) return;
            c.draw(12, (d, t, age) -> d.push().at(me.getPosition(d.partial()).add(0, 0.12 + 1.5 * CoreCurve.out(t), 0)).rotX(-90).quad(ring.alpha(0.7F * (1 - t)).erode(t), 0.62F + 0.2F * t, 0.62F + 0.2F * t).pop());
            c.emit(FxStyle.glow()).ramp(HI).glow(0.7F).bloom(0.35F).at(me.position().add(0, 0.7, 0)).ring(0.45F, 0.15F).lift(0.03F).speed(0.02F, 0.05F).drag(0.95F).life(14, 26).size(0.02F, 0.045F).burst(8);
            Te.leaves(c, "leaf_1", HI).at(me.position().add(0, 0.5, 0)).ring(0.5F, 0.15F).dir(UP, 20).speed(0.04F, 0.09F).life(16, 28).size(0.05F, 0.09F).burst(4);
            NkSounds.play(c.level, me.position().add(0, 1, 0), "mokuton.kodama.iyasu", 0.45F, c.rand(0.97F, 1.03F));
        });
    }
}
