package dev.kiso.ninkai.client.jutsu.hyoton;

import dev.kiso.ninkai.client.fx.FxDraw;
import dev.kiso.ninkai.client.fx.FxRamp;
import dev.kiso.ninkai.client.fx.FxStyle;
import dev.kiso.ninkai.client.jutsu.CoreCurve;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

/**
 * 花氷: 斬られた者の太刀傷から伸びる氷の枝と、そこに咲く五弁の花。原点は胸、+Y が上、寸法はブロック。
 * 枝は根元から先へ伸び、花は蕾のまま待って、鞘の鳴る音で一度に開く。
 */
final class Hanagoori {
    static final FxRamp BENI = FxRamp.stops(0F, 0x4A0B2C, 0.20F, 0x9A2453, 0.40F, 0xDB5F8B, 0.58F, 0xF3A3BB, 0.76F, 0xFFDCE4, 0.90F, 0xFFF6F7, 1F, 0xFFFFFF);
    private static final FxRamp EDA = FxRamp.stops(0F, 0x150B22, 0.28F, 0x33244C, 0.52F, 0x665A8E, 0.76F, 0xB4B2DA, 1F, 0xFBF8FF), SHIBE = FxRamp.stops(0F, 0x6A3A08, 0.4F, 0xD69A32, 0.75F, 0xFFE59A, 1F, 0xFFFFF0);
    private static final int DAN = 6;
    /** 蕾から満開までの六段の形。どの花も同じ型を使う */
    private static Kata[] ben;
    private static Kata shibe;

    /** ひとつの花。o=枝の伸びがここへ届く割合 */
    record Hana(Vec3 at, Vec3 up, float size, float spin, float o, float late) {
        Hana ooki(float k) {
            return new Hana(at, up, size * k, spin, o, late);
        }
    }

    final List<Hana> hana = new ArrayList<>();
    final Kata eda = new Kata().sheet(1.4F);
    private final FxStyle wood = FxStyle.tile("koori", "noise").uvB(0.31F, 0.27F).calm(0.25F).ramp(EDA).heat(1.05F).glow(0.03F).bloom(0.15F).lit(0).soft(0).edgeSoft(0.15F).solid(true);
    private final FxStyle hada = FxStyle.sprite("setsu_ben").ramp(BENI).heat(1.02F).glow(0.03F).bloom(0.20F).lit(0).soft(0).edgeSoft(0.15F).solid(true), kin = FxStyle.tile("nuno").ramp(SHIBE).heat(1.2F).glow(0.10F).bloom(0.3F).lit(0).soft(0).solid(true);
    private final int seed;
    private final float[] work;

    /** nin=同時に咲く者の数。大勢の時は、一人ぶんの花を間引いて重くしない */
    Hanagoori(int seed, float s, int nin) {
        this.seed = seed;
        if (ben == null) kata();
        int n = 8;
        for (int i = 0; i < n; i++) {
            float yaw = (i + 0.7F * (h(i) - 0.5F)) * Mth.TWO_PI / n, up = i % 2 == 0 ? 0.95F + 0.5F * h(i + 20) : 0.25F + 0.45F * h(i + 30);
            Vector3f d = new Vector3f(Mth.sin(yaw), up, Mth.cos(yaw)).normalize();
            eda(new Vector3f(d.x * 0.12F, d.y * 0.10F, d.z * 0.12F), d, (1.55F + 0.85F * h(i + 40)) * s, 0.085F * s, 0, 0, 0.55F, seed + i * 101);
        }
        // 体に直に咲く花
        for (int i = 0; i < 9; i++) {
            float a = i * 2.39996F, y = -0.55F + 1.25F * i / 8F, r = 0.36F;
            Vec3 u = new Vec3(Mth.sin(a), 0.25, Mth.cos(a)).normalize();
            hana.add(new Hana(new Vec3(u.x * r * s, y * s, u.z * r * s), u, (0.20F + 0.10F * h(i + 60)) * s, 360 * h(i + 70), 0.02F, 0.35F * h(i + 80)));
        }
        if (nin > 1) {
            float nokosu = nin == 2 ? 0.75F : nin <= 4 ? 0.55F : 0.35F;
            int[] k = {0};
            hana.removeIf(q -> h(900 + k[0]++) > nokosu);
            for (int i = 0; i < hana.size(); i++) hana.set(i, hana.get(i).ooki(1 + 0.30F * (1 - nokosu)));
        }
        work = new float[eda.n];
    }

    private float h(int i) {
        return Koori.hash(seed * 31 + i);
    }

    /** 節ごとに折れながら伸びる枝。o0..o1=伸びの順番 */
    private void eda(Vector3f p, Vector3f d, float len, float w, int depth, float o0, float span, int sd) {
        int n = depth == 0 ? 5 : 3;
        Vector3f a = new Vector3f(p), dir = new Vector3f(d);
        for (int i = 0; i < n; i++) {
            Vector3f b = new Vector3f(dir).mul(len / n).add(a);
            float o = o0 + span * i / n, w1 = w * 0.76F;
            eda.erode = o;
            eda.paint(1, 0.95F, 1).toge(a, b, w, 5, 1, w1 / w, 0.25F, 0, sd + i);
            if (depth < 2 && i > 0) {
                float t = Koori.hash(sd + i * 7) * Mth.TWO_PI;
                Vector3f side = new Vector3f(Mth.cos(t), 0.35F + 0.4F * Koori.hash(sd + i * 9), Mth.sin(t)).mul(0.95F).add(dir).normalize();
                eda(new Vector3f(b), side, len * (0.40F + 0.16F * Koori.hash(sd + i * 11)), w1 * 0.66F, depth + 1, o + span / n, span * 0.42F, sd + i * 37 + 5);
            }
            if (depth > 0 || i > 1) {
                float t = Koori.hash(sd + i * 13) * Mth.TWO_PI, r = depth == 0 ? 0.40F : 0.33F;
                Vec3 u = new Vec3(b.x * 0.5 + Mth.cos(t) * 0.7, b.y * 0.35 + 0.55 * Koori.hash(sd + i * 15), b.z * 0.5 + Mth.sin(t) * 0.7).normalize();
                hana.add(new Hana(new Vec3(b.x + u.x * 0.05, b.y + u.y * 0.05, b.z + u.z * 0.05), u, r * (0.70F + 0.45F * Koori.hash(sd + i * 17)), 360 * Koori.hash(sd + i * 19), Math.min(0.98F, o + span / n), Koori.hash(sd + i * 21)));
            }
            a = b;
            w = w1;
            dir.add((Koori.hash(sd + i * 23) - 0.5F) * 0.9F, (Koori.hash(sd + i * 25) - 0.35F) * 0.5F, (Koori.hash(sd + i * 27) - 0.5F) * 0.9F).normalize();
        }
    }

    private static void kata() {
        Kata[] k = new Kata[DAN];
        for (int j = 0; j < DAN; j++) {
            float open = Mth.lerp(j / (DAN - 1F), 1.42F, 0.26F), cup = Mth.lerp(j / (DAN - 1F), -0.95F, 0.42F);
            k[j] = new Kata();
            for (int i = 0; i < 5; i++) {
                k[j].mat().rotationY((i + 0.08F * (i % 2)) * Mth.TWO_PI / 5).translate(0, 0.012F * (i % 3), 0.05F);
                bira(k[j], open + 0.06F * (i % 2), cup);
            }
        }
        ben = k;
        // 蕊は細い板を立てて並べ、先に金の粒を一枚ずつ。数が多いので、面は切り詰める
        Kata s = new Kata().sheet(4);
        for (int i = 0; i < 7; i++) {
            float a = i * 2.39996F, r = 0.03F + 0.10F * Mth.sqrt(i / 7F), x = Mth.sin(a), z = Mth.cos(a), y = 0.26F + 0.07F * (i % 3), w = 0.012F, g = 0.036F;
            float bx = x * r * 0.3F, bz = z * r * 0.3F, tx = x * r * 1.5F, tz = z * r * 1.5F;
            s.paint(1, 1, 1).quad(bx - z * w, 0.02F, bz + x * w, bx + z * w, 0.02F, bz - x * w, tx + z * w, y, tz - x * w, tx - z * w, y, tz + x * w);
            s.paint(1, 1.7F, 1).quad(tx - z * g, y - g, tz + x * g, tx + z * g, y - g, tz - x * g, tx + z * g, y + g, tz - x * g, tx - z * g, y + g, tz + x * g);
            s.quad(tx - x * g, y + 0.4F * g, tz - z * g, tx + z * g, y + 0.4F * g, tz - x * g, tx + x * g, y + 0.4F * g, tz + z * g, tx - z * g, y + 0.4F * g, tz + x * g);
        }
        shibe = s;
    }

    /** 花びら一枚。長さ1。縁が持ち上がった浅い匙の形 */
    private static void bira(Kata k, float open, float bend) {
        int rows = 3, cols = 2;
        float[] y = new float[rows + 1], z = new float[rows + 1];
        for (int j = 1; j <= rows; j++) {
            float a = open + bend * ((j - 0.5F) / rows - 0.35F);
            y[j] = y[j - 1] + Mth.sin(a) / rows;
            z[j] = z[j - 1] + Mth.cos(a) / rows;
        }
        for (int j = 0; j < rows; j++) for (int i = 0; i < cols; i++) {
            k.shade = 0.90F + 0.10F * ((i + j) % 2);
            for (int n = 0; n < 4; n++) {
                float u = (i + (n == 1 || n == 2 ? 1 : 0)) / (float) cols, v = (j + (n > 1 ? 1 : 0)) / (float) rows, x = (u - 0.5F) * 1.16F;
                int r = Math.round(v * rows);
                k.put(x, y[r] + x * x * 0.55F * v, z[r], u, 1 - v, 0.86F + 0.20F * v);
            }
        }
        k.shade = 1;
    }

    /** nobi=枝の伸び 0..1 saki=咲き 0..1 chiri=散り 0..1 */
    void draw(FxDraw d, Vec3 at, float nobi, float saki, float chiri, float age, Vec3 sun) {
        float run = nobi * 1.1F, away = CoreCurve.clamp((chiri - 0.25F) / 0.75F);
        d.push().at(at);
        // 型の欠けの値には伸びの順番が入っている。いまの伸びに合わせて欠けへ直す
        System.arraycopy(eda.v, 0, work, 0, eda.n);
        for (int i = 8; i < work.length; i += 9) work[i] = CoreCurve.clamp((work[i] - run) / 0.10F + 1);
        d.facets(wood.erode(away), work, work.length, (float) sun.x, (float) sun.y, (float) sun.z, 1.2F);
        d.pop();
        for (Hana q : hana) {
            float bud = CoreCurve.back((run - q.o) / 0.10F), s = CoreCurve.clamp((saki * 1.5F - q.late * 0.5F));
            float gone = CoreCurve.clamp((chiri * 1.6F - 0.6F * q.late) / 0.5F);
            if (bud <= 0 || gone >= 1) continue;
            int j = Math.min(DAN - 1, (int) (CoreCurve.out(s) * (DAN - 0.01F)));
            float r = q.size * bud * (0.42F + 0.58F * CoreCurve.back(s)) * (1 - gone * gone);
            d.push().at(at.add(q.at)).standOn(q.up).rotY(q.spin + 26 * (1 - s) + 3 * Mth.sin(age * 0.09F + q.spin)).scale(r);
            d.facets(hada.heat(0.62F + 0.40F * s + 0.5F * (float) Math.exp(-Math.abs(s - 0.8F) * 9)), ben[j].v, ben[j].n, (float) sun.x, (float) sun.y, (float) sun.z, 0.5F);
            if (s > 0.5F) d.facets(kin, shibe.v, shibe.n, (float) sun.x, (float) sun.y, (float) sun.z, 0);
            d.pop();
        }
    }

}
