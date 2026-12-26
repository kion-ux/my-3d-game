package dev.kiso.ninkai.client.jutsu.mokuton;

import java.util.concurrent.CompletableFuture;
import java.util.function.Supplier;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

/**
 * 木立ひとつぶん。{@link Ki} が作った木々を GPU に載せ、毎フレームここの値を書き換えるだけで、伸ばす・太らせる・色づかせる・散らす・土へ還すができる。
 * レシピの中で {@code new Mori(...)} して {@link #plant} し、使い終わったら {@link #kill}。描くのは {@link MoriGl}。
 */
final class Mori {
    static final int MAX = 48;

    /** 光と色。季節や時刻ごとに作り、{@link #mix} で移り変わらせる */
    static final class Iro {
        /** 日の光 / 天からの光 / 地からの照り返し / 靄 / 影の色（地面に掛ける） / 樹皮の暗・中・明 */
        final float[] v = new float[32];

        static Iro of(int sun, float power, int sky, int land, int fog, float haze, int shade, int bark0, int bark1, int bark2) {
            Iro o = new Iro();
            o.rgb(0, sun, power).rgb(3, sky, 1).rgb(6, land, 1).rgb(9, fog, 1).rgb(12, shade, 1).rgb(15, bark0, 1).rgb(18, bark1, 1).rgb(21, bark2, 1);
            o.v[24] = haze;
            return o;
        }

        /** 苔 0..1 / 雪 0..1 / 光の筋 0..1 */
        Iro cover(float moss, float snow, float rays) {
            v[25] = moss;
            v[26] = snow;
            v[27] = rays;
            return this;
        }

        private Iro rgb(int i, int c, float k) {
            for (int n = 0; n < 3; n++) v[i + n] = (c >> 16 - n * 8 & 255) / 255F * k;
            return this;
        }

        Iro set(Iro o) {
            System.arraycopy(o.v, 0, v, 0, v.length);
            return this;
        }

        Iro mix(Iro o, float t) {
            for (int i = 0; i < v.length; i++) v[i] += (o.v[i] - v[i]) * t;
            return this;
        }

        Iro sun(float k) {
            for (int i = 0; i < 3; i++) v[i] *= k;
            return this;
        }
    }

    /** 木ごと: 根元、伸び 0..1.2、大きさ、太り、別の形への移り 0..1、崩れ 0..1 */
    final Vec3[] base = new Vec3[MAX];
    final float[] grow = new float[MAX], size = new float[MAX], thick = new float[MAX], morph = new float[MAX], crumble = new float[MAX], lift = new float[MAX];
    /** 色の偏り 0..1（紅葉の赤と金など） */
    final float[] hue = new float[MAX];
    int trees;
    final Iro iro = new Iro();
    /** 光の来る向き */
    Vec3 sun = new Vec3(0.3, 0.8, 0.4).normalize();
    /** 風: 向きと強さ。1で大風 */
    Vec3 windDir = new Vec3(1, 0, 0);
    float wind = 0.25F;
    /** 葉: 今の種類と次の種類（{@link MoriGl} の絵の列）、次へ移った割合 0..1、開き 0..1 */
    int leafA, leafB;
    float turn, open;
    /** 移り変わりの波が進む向き（強さ0なら一斉） */
    float sweep = 0.5F;
    /** 葉が枝を離れて嵐になる時刻（{@link #time} で測る）と、全部が離れるまでの tick。負なら離れない */
    float shed = -1, shedSpan = 14;
    /** 嵐が収まり、葉が地に落ち始める時刻。負なら舞い続ける */
    float settle = -1;
    /** 地に落ちた葉が雪に埋もれる・土に還る 0..1 */
    float bury;
    /** 葉の閉じ具合 0..1（合歓） */
    float fold;
    /** 経過 tick（毎フレーム書き換える） */
    float time;
    /** 森の中心と、影と光の筋を描く半径 */
    final Vec3 center;
    final float radius;
    float tall = 44;
    /** 影を落とすか（重い。見せ場の森だけ） */
    boolean shadows;
    /** 影と光の筋の濃さ 0..1 */
    float veil = 1;
    boolean dead;
    /** この木立が別の森の中にある時、その森の影を受ける */
    Mori under;
    org.joml.Matrix4f light;

    CompletableFuture<Ki> mesh;
    MoriGl.Mesh wood, leaf;

    Mori(Vec3 center, float radius) {
        this.center = center;
        this.radius = radius;
        for (int i = 0; i < MAX; i++) {
            base[i] = center;
            size[i] = thick[i] = 1;
        }
    }

    /** 設計図を別の糸で作り、できしだい描き始める */
    Mori plant(int trees, Supplier<Ki> plan) {
        this.trees = Math.min(MAX, trees);
        mesh = CompletableFuture.supplyAsync(plan);
        MoriGl.add(this);
        return this;
    }

    void kill() {
        dead = true;
    }

    boolean ready() {
        return wood != null || leaf != null;
    }

    static float ramp(float t, float from, float to) {
        t = Mth.clamp((t - from) / (to - from), 0, 1);
        return t * t * (3 - 2 * t);
    }
}
