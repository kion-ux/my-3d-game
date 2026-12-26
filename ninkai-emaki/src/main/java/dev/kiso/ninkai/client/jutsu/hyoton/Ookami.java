package dev.kiso.ninkai.client.jutsu.hyoton;

import net.minecraft.util.Mth;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/**
 * 氷から割り出した狼。毛はなく、鬣も尾も、風下へ寝た氷の針でできている。+Z が前、足の裏が高さ0、大きさ1で肩の高さおよそ 1.1 ブロック。
 * 骨ごとの部品を {@link #pose} で一つの型（{@link #kata}）にまとめる。割る時はその型をそのまま {@link Kudake} へ渡す。
 */
final class Ookami {
    final Kata kata = new Kata(), me = new Kata();
    private final Kata chest = part(), hip = part(), neck = part(), head = part(), jaw = part(), thigh = part(), shin = part(), arm = part(), fore = part(), tail = part(), eye = new Kata();
    private final Matrix4f body = new Matrix4f(), m = new Matrix4f(), h = new Matrix4f();
    private final int seed;

    private static Kata part() {
        return new Kata().sheet(1.5F);
    }

    Ookami(int seed) {
        this.seed = seed;
        chest.paint(1, 1.15F, 1).loft(6, 0.22F, seed, -0.10F, 0.02F, 0.17F, 0.19F, 0.18F, 0.02F, 0.24F, 0.27F, 0.42F, 0.03F, 0.22F, 0.25F, 0.60F, 0.09F, 0.12F, 0.14F);
        hip.paint(1, 1.10F, 1).loft(6, 0.22F, seed + 1, -0.66F, 0.03F, 0.10F, 0.12F, -0.48F, 0.02F, 0.19F, 0.20F, -0.20F, 0.03F, 0.16F, 0.165F, 0.04F, 0.02F, 0.16F, 0.17F);
        neck.paint(1, 1.15F, 1).loft(6, 0.20F, seed + 2, -0.10F, -0.02F, 0.16F, 0.20F, 0.16F, 0.04F, 0.14F, 0.17F, 0.36F, 0.07F, 0.11F, 0.12F);
        head.paint(1, 1.25F, 1).loft(6, 0.12F, seed + 3, -0.12F, 0.02F, 0.10F, 0.10F, 0.02F, 0.03F, 0.155F, 0.135F, 0.17F, 0.02F, 0.13F, 0.105F, 0.24F, -0.015F, 0.075F, 0.065F, 0.47F, -0.045F, 0.050F, 0.040F);
        jaw.paint(1, 1.15F, 1).loft(4, 0.10F, seed + 4, 0, -0.01F, 0.085F, 0.032F, 0.20F, -0.02F, 0.055F, 0.026F, 0.36F, -0.015F, 0.035F, 0.018F);
        for (int s = -1; s <= 1; s += 2) {
            head.paint(1, 1.5F, 1).toge(new Vector3f(s * 0.085F, 0.11F, -0.02F), new Vector3f(s * 0.135F, 0.37F, -0.12F), 0.062F, 4, 1, 0, 0.2F, 0.006F, seed + s);
            // 頬から後ろへ流れる針
            for (int i = 0; i < 3; i++) head.paint(1, 1.4F, 1).toge(new Vector3f(s * 0.12F, 0.02F - 0.045F * i, -0.02F), new Vector3f(s * (0.22F - 0.02F * i), -0.02F - 0.09F * i, -0.26F + 0.04F * i), 0.035F, 3, 1, 0, 0.2F, 0, seed + i * 3 + s);
            head.paint(1, 3.2F, 1).toge(new Vector3f(s * 0.034F, -0.07F, 0.43F), new Vector3f(s * 0.034F, -0.155F, 0.44F), 0.014F, 3, 1, 0, 0, 0, seed);
            head.toge(new Vector3f(s * 0.048F, -0.07F, 0.32F), new Vector3f(s * 0.046F, -0.115F, 0.32F), 0.012F, 3, 1, 0, 0, 0, seed);
            jaw.paint(1, 3.2F, 1).toge(new Vector3f(s * 0.030F, 0, 0.32F), new Vector3f(s * 0.030F, 0.075F, 0.33F), 0.012F, 3, 1, 0, 0, 0, seed);
            // 目: 額の下で細く光る
            float a = s * 0.128F, b = s * 0.098F;
            eye.cell(24, 24, 8, 8, 64).paint(1, 1, 1).quad(a, 0.030F, 0.125F, b, 0.018F, 0.215F, b, 0.048F, 0.212F, a, 0.085F, 0.115F);
        }
        // 鬣: 首から背へ、後ろほど短く寝る
        for (int i = 0; i < 15; i++) {
            float t = i / 14F, x = 0.10F * (Koori.hash(seed + i * 7) - 0.5F) * 2, l = 0.40F - 0.12F * t + 0.12F * Koori.hash(seed + i * 5);
            Kata k = i < 8 ? neck : chest;
            float z = i < 8 ? 0.34F - 0.055F * i : 0.50F - 0.075F * (i - 7), y = i < 8 ? 0.15F + 0.03F * t : 0.23F;
            k.paint(1, 1.55F, 1).toge(new Vector3f(x, y, z), new Vector3f(x * 2.4F, y + l * 0.62F, z - l * 0.85F), 0.050F, 4, 1, 0, 0.3F, 0.005F, seed + i * 11);
        }
        for (int i = 0; i < 5; i++) hip.paint(1, 1.4F, 1).toge(new Vector3f(0.05F * (i % 2 * 2 - 1), 0.17F, 0.02F - 0.13F * i), new Vector3f(0.07F * (i % 2 * 2 - 1), 0.30F - 0.02F * i, -0.18F - 0.13F * i), 0.035F, 3, 1, 0, 0.3F, 0, seed + i * 13);
        for (int i = 0; i < 7; i++) {
            float a = i * 0.9F, r = i == 0 ? 0 : 0.10F, l = i == 0 ? 0.72F : 0.44F + 0.16F * Koori.hash(seed + i * 17);
            tail.paint(1, 1.45F, 1).toge(new Vector3f(r * 0.3F * Mth.sin(a), r * 0.3F * Mth.cos(a), 0.02F - 0.03F * i), new Vector3f(r * 1.5F * Mth.sin(a), r * 1.5F * Mth.cos(a), -l), 0.060F, 4, 2, 0, 0.3F, 0.005F, seed + i * 19);
        }
        thigh.paint(1, 1.05F, 1).toge(new Vector3f(0, 0.08F, 0), new Vector3f(0, -0.40F, 0.06F), 0.155F, 5, 2, 0.42F, 0.25F, 0.006F, seed + 21);
        shin.paint(1, 1.15F, 1).toge(new Vector3f(0, 0.03F, 0), new Vector3f(0, -0.40F, 0.02F), 0.070F, 4, 1, 0.55F, 0.2F, 0.005F, seed + 22);
        shin.paint(1, 1.3F, 1).box(0, -0.42F, 0.075F, 0.062F, 0.038F, 0.105F);
        arm.paint(1, 1.05F, 1).toge(new Vector3f(0, 0.08F, 0), new Vector3f(0, -0.38F, -0.04F), 0.125F, 5, 2, 0.48F, 0.25F, 0.006F, seed + 23);
        fore.paint(1, 1.15F, 1).toge(new Vector3f(0, 0.03F, 0), new Vector3f(0, -0.40F, 0.03F), 0.064F, 4, 1, 0.60F, 0.2F, 0.005F, seed + 24);
        fore.paint(1, 1.3F, 1).box(0, -0.42F, 0.085F, 0.062F, 0.038F, 0.105F);
        for (int s = -1; s <= 1; s++) {
            shin.paint(1, 2.8F, 1).toge(new Vector3f(s * 0.035F, -0.43F, 0.17F), new Vector3f(s * 0.040F, -0.45F, 0.235F), 0.014F, 3, 1, 0, 0, 0, seed);
            fore.paint(1, 2.8F, 1).toge(new Vector3f(s * 0.035F, -0.43F, 0.18F), new Vector3f(s * 0.040F, -0.45F, 0.245F), 0.014F, 3, 1, 0, 0, 0, seed);
        }
    }

    /**
     * 姿勢を作る。
     * @param run 走りの位相（1周=2π） @param go 走りの大きさ 0..1 @param leap 跳びかかりの伸び 0..1 @param pitch 体の上下の傾き（ラジアン、+で鼻先が上） @param bite 口の開き 0..1
     */
    void pose(float run, float go, float leap, float pitch, float bite) {
        kata.clear();
        me.clear();
        float flex = 0.34F * go * Mth.sin(run) - 0.16F * leap, bob = 0.07F * go * Mth.sin(run + 0.6F), sway = 0.05F * Mth.sin(run * 0.5F + seed);
        body.translation(0, 0.86F + bob - 0.10F * go, 0).rotateX(-pitch - 0.05F * go).rotateZ(sway * go);
        // 胸と腰は背骨の真ん中で折れて、縮み、伸びる
        m.set(body).translate(0, 0.05F * flex, 0.05F).rotateX(0.55F * flex);
        kata.add(chest, m);
        h.set(m).translate(0, 0.14F, 0.50F).rotateX(-0.42F - 0.75F * flex + 0.34F * leap + 0.12F * go);
        kata.add(neck, h);
        h.translate(0, 0.10F, 0.36F).rotateX(0.40F + 0.30F * flex - 0.22F * leap - 0.10F * bite);
        kata.add(head, h);
        me.add(eye, h);
        h.translate(0, -0.065F, 0.08F).rotateX(0.10F + 0.72F * bite);
        kata.add(jaw, h);
        for (int s = -1; s <= 1; s += 2) {
            float p = run + (s > 0 ? 0.55F : 0), a = go * (-0.10F - 1.02F * Mth.sin(p)), k = go * (0.35F + 0.85F * Math.max(0, Mth.cos(p)));
            a = Mth.lerp(leap, a, -1.45F + 0.16F * s);
            k = Mth.lerp(leap, k, 0.25F);
            h.set(m).translate(s * 0.165F, -0.06F, 0.40F).rotateX(a);
            kata.add(arm, h);
            h.translate(0, -0.38F, -0.04F).rotateX(k);
            kata.add(fore, h);
        }
        m.set(body).translate(0, 0.05F * flex, -0.05F).rotateX(-0.80F * flex);
        kata.add(hip, m);
        for (int s = -1; s <= 1; s += 2) {
            float p = run + Mth.PI + (s > 0 ? 0.45F : 0), a = go * (0.10F - 1.05F * Mth.sin(p)) - 0.12F, k = 0.22F + go * (0.50F * Math.max(0, Mth.cos(p)));
            a = Mth.lerp(leap, a, 1.15F + 0.14F * s);
            k = Mth.lerp(leap, k, 0.30F);
            h.set(m).translate(s * 0.150F, -0.02F, -0.42F).rotateX(a);
            kata.add(thigh, h);
            h.translate(0, -0.40F, 0.06F).rotateX(k);
            kata.add(shin, h);
        }
        h.set(m).translate(0, 0.10F, -0.60F).rotateX(-0.30F + 0.30F * go + 0.55F * flex + 0.20F * leap).rotateY(0.30F * Mth.sin(run * 0.5F));
        kata.add(tail, h);
    }
}
