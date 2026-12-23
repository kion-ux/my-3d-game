package dev.kiso.ninkai.client.fx;

import dev.kiso.ninkai.combat.entity.JutsuSerpent;
import dev.kiso.ninkai.util.NkId;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;

/**
 * 術でできた長い生き物（龍・大蛇・大百足）。頭の場所を毎フレーム渡すと、胴が通った跡をなめらかにたどり、泳ぐようにうねる。
 * 背と腹は別の絵、背びれ・たてがみ・脚・尾びれは部品として足す。
 *
 * <pre>{@code
 * FxModel head = new FxModel("jutsu/suiryuu").play("fly");
 * FxSerpent ryuu = new FxSerpent(18F, 0.8F)
 *     .back(FxSerpent.skin("jutsu/suiryuu_se", RAMP).flow("water", 0.5F).uvB(0.8F, 1).scrollB(0.02F, 0))
 *     .belly(FxSerpent.skin("jutsu/suiryuu_hara", RAMP))
 *     .fin(new FxSerpent.Fin(FxSerpent.skin("jutsu/suiryuu_hire", RAMP)).height(0.9F).range(0.02F, 0.9F))
 *     .head(head, head.skin(RAMP).flow("water", 0.5F))
 *     .swim(0.7F, 7F, 0.22F);
 * // 実体に付ける時は毎フレーム
 * ryuu.follow(serpentEntity, d.partial()).draw(d);
 * }</pre>
 * 1体につき1つ作って使い回す。毎フレームのごみは出ない。座標は世界座標、長さはブロック。
 */
public final class FxSerpent {
    /** 太さの形（0=頭の付け根 → 1=尾の先）。龍: 首がやや細く、胸で太り、長く細って終わる */
    public static final Curve DRAGON = u -> (0.80F + 0.24F * smooth(0F, 0.16F, u)) * (float) Math.pow(Math.max(0F, 1F - u), 0.62F * smooth(0.10F, 0.65F, u) + 1e-3F) * taper(u);
    /** 大蛇: 首がくびれ、中ほどが太い */
    public static final Curve SNAKE = u -> (0.66F + 0.42F * smooth(0F, 0.30F, u)) * (1F - 0.72F * smooth(0.45F, 1F, u)) * taper(u);
    /** 百足・縄: 端まで同じ太さ */
    public static final Curve EVEN = FxSerpent::taper;

    private static final int BACK = 8, BELLY = 4, NET = FxDraw.NET;
    /** 背の絵が受け持つ角度（背筋から左右へ、ラジアン） */
    private static final float BACK_ARC = 2.02F;
    /** 頭の模型の首の太さ（半径 px）。頭・尾・脚の模型はこの約束で作ってあるので、大きさは胴に自動で合う */
    public static final float NECK_PX = 6F;

    private final float length, radius;
    private final int rows;
    private Curve girth = DRAGON;
    private FxStyle back, belly;
    private final List<Fin> fins = new ArrayList<>();
    private final List<Part> parts = new ArrayList<>();
    private Part headPart;

    // うねり
    private float amp, wave = 6F, speed = 0.2F, lift = 0.45F, headSway = 0.12F, breath = 0.03F, rear, rearNeck = 1F;
    private boolean slither;
    private float dying, visible = -1F, bank = 1F;

    // 頭が通った跡（等間隔の輪）
    private final float gap;
    private final double[] tx, ty, tz;
    private final float[] tu;
    private int at = -1, count;
    private double hx, hy, hz, since, odo;
    private float dx = 0, dy = 0, dz = 1, ux = 0, uy = 1, uz = 0, turn;
    private float last = Float.NaN;

    // このフレームの背骨
    private final double[] px, py, pz, qx, qy, qz;
    /** 前・上・左の軸、太さ、頭からの距離、絵の長さ方向の座標、欠け */
    private final float[] ax, radii, dist, tex, gone;
    private final float[] net;
    private float shown;
    private final Matrix4f pose = new Matrix4f();

    /** @param length 全長 @param radius 一番太い所の半径（どちらもブロック） */
    public FxSerpent(float length, float radius) {
        this.length = length;
        this.radius = radius;
        int n = Mth.clamp((int) (length / (radius * 0.30F)), 24, 88);
        rows = FxQuality.current().ordinal() == 0 ? n * 2 / 3 : n;
        gap = Math.max(0.10F, length / 150F);
        int cap = (int) (length / gap) + 12;
        tx = new double[cap];
        ty = new double[cap];
        tz = new double[cap];
        tu = new float[cap * 3];
        px = new double[rows + 1];
        py = new double[rows + 1];
        pz = new double[rows + 1];
        qx = new double[rows + 1];
        qy = new double[rows + 1];
        qz = new double[rows + 1];
        ax = new float[(rows + 1) * 9];
        radii = new float[rows + 1];
        dist = new float[rows + 1];
        tex = new float[rows + 1];
        gone = new float[rows + 1];
        net = new float[(rows + 1) * (BACK + 1) * NET];
    }

    /** 灰色で描いた胴・ひれの絵（textures/nk/ の下。横=頭から尾、縦=幅）を色階段で染める素材 */
    public static FxStyle skin(String texture, FxRamp ramp) {
        return FxStyle.ghost(NkId.of("textures/nk/" + texture + ".png")).ramp(ramp).glow(0.5F).solid(true);
    }

    // ------------------------------------------------------------ 姿を決める

    public FxSerpent girth(Curve c) { girth = c; return this; }
    /** 背の皮。{@link #skin} のほか、FxStyle.tile("scales", "flame") なども使える（u=長さ, v=背をまたぐ向き。v=0.5 が背筋） */
    public FxSerpent back(FxStyle s) { back = s; return this; }
    public FxSerpent belly(FxStyle s) { belly = s; return this; }
    /** 背びれ・たてがみ・脇びれ。何本でも */
    public FxSerpent fin(Fin f) { fins.add(f); return this; }

    /** 頭。大きさは首の太さに合わせる。layers は奥から */
    public FxSerpent head(FxModel m, FxStyle... layers) { return head(m, 1F, layers); }
    public FxSerpent head(FxModel m, float scale, FxStyle... layers) {
        headPart = new Part(m, 0F, 0F, scale, layers);
        return this;
    }

    /** 尾びれ（模型の原点が付け根、+Z=後ろへ伸びる形） */
    public FxSerpent tail(FxModel m, float scale, FxStyle... layers) {
        parts.add(new Part(m, 0.955F, 0F, scale, layers));
        return this;
    }

    /** 胴の途中に模型を付ける（脚・翼・節）。where=0 頭…1 尾、angle=0 背 / 90 左 / -90 右 / 180 腹。原点が胴の芯に来る */
    public FxSerpent attach(FxModel m, float where, float angle, float scale, FxStyle... layers) {
        parts.add(new Part(m, where, angle, scale, layers));
        return this;
    }

    /** 泳ぐうねり。振れ幅（ブロック）、波の長さ（ブロック）、速さ（ラジアン/tick）。後ろへ波が送られる */
    public FxSerpent swim(float amplitude, float waveLength, float radPerTick) {
        amp = amplitude;
        wave = waveLength;
        speed = radPerTick;
        slither = false;
        lift = 0.45F;
        headSway = 0.12F;
        return this;
    }

    /** 地を這ううねり。波は地面に貼りつき、胴は前の胴が通った所をそのまま通る（蛇行の跡が1本になる） */
    public FxSerpent slither(float amplitude, float waveLength) {
        amp = amplitude;
        wave = waveLength;
        slither = true;
        lift = 0F;
        headSway = 0.45F;
        return this;
    }

    /** うねりの上下の割合と、頭の揺れの割合（0=渡した場所からずれない） */
    public FxSerpent sway(float vertical, float head) { lift = vertical; headSway = head; return this; }
    /**
     * 鎌首をもたげる。amount 0..1（1で約75度まで起きる）、neck=立ち上がる長さ（ブロック。太さの8倍ほど）。
     * 頭は渡した場所の真上へ上がり、首は長さを変えずに弧を描く。頭の模型は首の向きに付くので、前を向かせるのは模型のクリップの役目
     */
    public FxSerpent rear(float amount, float neck) { rear = Mth.clamp(amount, 0F, 1F); rearNeck = neck; return this; }
    /** 曲がる時に体を内へ傾ける量（既定1） */
    public FxSerpent bank(float v) { bank = v; return this; }
    /** 尾から欠けて消える進み 0..1（1で頭まで消える） */
    public FxSerpent dying(float p) { dying = Mth.clamp(p, 0F, 1F); return this; }
    /** 見えている長さを決める。負なら進んだ分だけ伸びる（既定） */
    public FxSerpent visible(float blocks) { visible = blocks; return this; }

    // ------------------------------------------------------------ 動かす

    /** 最初の場所と向き。省くと最初に動いた向きになる */
    public FxSerpent start(Vec3 pos, Vec3 dir) {
        count = 0;
        at = -1;
        since = odo = 0;
        turn = 0;
        hx = pos.x;
        hy = pos.y;
        hz = pos.z;
        double l = dir.length();
        if (l > 1e-6) {
            dx = (float) (dir.x / l);
            dy = (float) (dir.y / l);
            dz = (float) (dir.z / l);
        }
        level();
        push(hx, hy, hz);
        last = Float.NaN;
        return this;
    }

    /** 頭をここへ。毎フレーム1回呼ぶ。now は {@code d.time()} */
    public FxSerpent follow(Vec3 head, float now) {
        return follow(head.x, head.y, head.z, now);
    }

    public FxSerpent follow(double x, double y, double z, float now) {
        if (count == 0) {
            hx = x;
            hy = y;
            hz = z;
            level();
            push(x, y, z);
        }
        float dt = Float.isNaN(last) ? 0F : Mth.clamp(now - last, 0F, 5F);
        last = now;
        double mx = x - hx, my = y - hy, mz = z - hz, len = Math.sqrt(mx * mx + my * my + mz * mz);
        if (len > 1e-4) {
            float nx = (float) (mx / len), ny = (float) (my / len), nz = (float) (mz / len);
            if (odo == 0 && count <= 1) {
                dx = nx;
                dy = ny;
                dz = nz;
                level();
                keepUp();
            } else {
                aim(nx, ny, nz, (float) len);
            }
            roll(dt);
            double left = len, ox = hx, oy = hy, oz = hz, done = 0;
            while (since + left >= gap) {
                double go = gap - since;
                done += go;
                left -= go;
                since = 0;
                double k = done / len;
                push(ox + mx * k, oy + my * k, oz + mz * k);
            }
            since += left;
            odo += len;
            hx = x;
            hy = y;
            hz = z;
        }
        return this;
    }

    /** {@link JutsuSerpent} に付ける。途中から見えた時も、通った跡を実体から受け取って正しい形で現れる */
    public FxSerpent follow(JutsuSerpent e, float partial) {
        double seen = e.visibleLength(partial);
        if (count == 0) {
            Vec3 tail = e.along(seen, partial);
            start(tail, e.tangent(seen, partial));
            for (double s = seen - gap; s > 0; s -= gap) {
                Vec3 p = e.along(s, partial);
                follow(p.x, p.y, p.z, 0F);
            }
            last = Float.NaN;
        }
        double x = Mth.lerp(partial, e.xo, e.getX()), y = Mth.lerp(partial, e.yo, e.getY()), z = Mth.lerp(partial, e.zo, e.getZ());
        visible = (float) seen;
        return follow(x, y, z, e.tickCount + partial);
    }

    /** 体ごと平行にずらす（巻きついた相手が動いた時など） */
    public FxSerpent shift(double x, double y, double z) {
        for (int i = 0; i < tx.length; i++) {
            tx[i] += x;
            ty[i] += y;
            tz[i] += z;
        }
        hx += x;
        hy += y;
        hz += z;
        return this;
    }

    /** 進む向きを変え、背の向きを捻れないように運ぶ */
    private void aim(float nx, float ny, float nz, float len) {
        // 折れ線の角を鈍らせる: 太さの半分ほど進む間に新しい向きへ寄せる
        float k = 1F - (float) Math.exp(-len / Math.max(0.05F, radius * 0.5F));
        float x = dx + (nx - dx) * k, y = dy + (ny - dy) * k, z = dz + (nz - dz) * k, l = x * x + y * y + z * z;
        if (l < 1e-5F) {
            x = nx;
            y = ny;
            z = nz;
            l = 1F;
        }
        l = Mth.invSqrt(l);
        x *= l;
        y *= l;
        z *= l;
        // 左右どちらへ曲がったか（背の向きを軸にした回り）。体を内へ傾けるのに使う
        float cx = dy * z - dz * y, cy = dz * x - dx * z, cz = dx * y - dy * x;
        turn += ((cx * ux + cy * uy + cz * uz) / Math.max(len, 1e-3F) - turn) * Math.min(1F, len * 0.9F);
        dx = x;
        dy = y;
        dz = z;
        keepUp();
    }

    /** 背の向きを進行方向と直角に保つ */
    private void keepUp() {
        float d = ux * dx + uy * dy + uz * dz, x = ux - dx * d, y = uy - dy * d, z = uz - dz * d, l = x * x + y * y + z * z;
        if (l < 1e-6F) {
            level();
            return;
        }
        l = Mth.invSqrt(l);
        ux = x * l;
        uy = y * l;
        uz = z * l;
    }

    /** 背を空へ向ける（向きが真上の時は手前へ） */
    private void level() {
        if (Math.abs(dy) > 0.98F) {
            ux = -Math.signum(dy) * dx;
            uy = 0;
            uz = -Math.signum(dy) * 1F;
        } else {
            ux = 0;
            uy = 1;
            uz = 0;
        }
        float d = ux * dx + uy * dy + uz * dz;
        ux -= dx * d;
        uy -= dy * d;
        uz -= dz * d;
        float l = Mth.invSqrt(ux * ux + uy * uy + uz * uz + 1e-9F);
        ux *= l;
        uy *= l;
        uz *= l;
    }

    /** 宙返りの後などに、背をゆっくり空の側へ戻す。向きが縦の間は何もしない（だから急に裏返らない） */
    private void roll(float dt) {
        float flat = 1F - dy * dy;
        if (flat < 0.05F || dt <= 0F) return;
        // 目標: 真上を進行方向に直角にした物を、曲がる側へ傾ける
        float inv = Mth.invSqrt(flat), wx = -dx * dy * inv, wy = (1F - dy * dy) * inv, wz = -dz * dy * inv;
        float lx = wy * dz - wz * dy, ly = wz * dx - wx * dz, lz = wx * dy - wy * dx; // 左
        float tilt = Mth.clamp(turn * radius * 1.4F * bank, -0.75F, 0.75F), c = Mth.cos(tilt), s = Mth.sin(tilt);
        wx = wx * c + lx * s;
        wy = wy * c + ly * s;
        wz = wz * c + lz * s;
        float cos = ux * wx + uy * wy + uz * wz;
        float sin = (uy * wz - uz * wy) * dx + (uz * wx - ux * wz) * dy + (ux * wy - uy * wx) * dz;
        float ang = (float) Mth.atan2(sin, cos);
        if (cos < -0.95F) ang = Math.abs(ang); // 真裏では回る向きを1つに決める
        float step = ang * (1F - (float) Math.exp(-0.16F * flat * dt));
        c = Mth.cos(step);
        s = Mth.sin(step);
        float vx = dy * uz - dz * uy, vy = dz * ux - dx * uz, vz = dx * uy - dy * ux;
        ux = ux * c + vx * s;
        uy = uy * c + vy * s;
        uz = uz * c + vz * s;
        keepUp();
    }

    private void push(double x, double y, double z) {
        at = (at + 1) % tx.length;
        tx[at] = x;
        ty[at] = y;
        tz[at] = z;
        tu[at * 3] = ux;
        tu[at * 3 + 1] = uy;
        tu[at * 3 + 2] = uz;
        if (count < tx.length) count++;
    }

    // ------------------------------------------------------------ 描く

    /** 今の姿勢で描く。{@link #follow} の後に1フレーム1回 */
    public FxSerpent draw(FxDraw d) {
        if (count == 0) return this;
        shown = Math.min(length, visible >= 0F ? visible : (float) odo);
        if (shown < radius * 0.5F) shown = radius * 0.5F;
        float time = d.time();
        spine(time);
        d.at(px[rows / 2], py[rows / 2], pz[rows / 2]);
        if (belly != null || back != null) {
            if (belly != null) tube(d, belly, BACK_ARC, Mth.TWO_PI - BACK_ARC, BELLY);
            if (back != null) tube(d, back, -BACK_ARC, BACK_ARC, BACK);
        }
        for (int i = 0; i < fins.size(); i++) {
            d.at(px[rows / 2], py[rows / 2], pz[rows / 2]);
            fin(d, fins.get(i), time);
        }
        for (int i = 0; i < parts.size(); i++) part(d, parts.get(i));
        if (headPart != null) part(d, headPart);
        return this;
    }

    /** 頭の付け根から distance ブロック後ろの芯の位置（直前の {@link #draw} の姿勢）。火の粉や泡を胴から出す時に */
    public Vec3 at(float distance) {
        float f = Mth.clamp(distance / Math.max(shown, 1e-3F), 0F, 1F) * rows;
        int i = Math.min(rows - 1, (int) f);
        float k = f - i;
        return new Vec3(px[i] + (px[i + 1] - px[i]) * k, py[i] + (py[i + 1] - py[i]) * k, pz[i] + (pz[i + 1] - pz[i]) * k);
    }

    /** そこでの胴の太さ */
    public float radiusAt(float distance) {
        return radii[Mth.clamp(Math.round(distance / Math.max(shown, 1e-3F) * rows), 0, rows)];
    }

    /** 今見えている長さ */
    public float shown() {
        return shown;
    }

    /** 頭の向き */
    public Vec3 heading() {
        return new Vec3(ax[0], ax[1], ax[2]);
    }

    private static float smooth(float a, float b, float x) {
        float t = Mth.clamp((x - a) / (b - a), 0F, 1F);
        return t * t * (3F - 2F * t);
    }

    private static float taper(float u) {
        float t = Mth.clamp((1F - u) / 0.12F, 0F, 1F);
        return (float) Math.sqrt(t * (2F - t));
    }

    private void spine(float time) {
        int n = rows;
        float ds = shown / n, neck = Math.min(rearNeck, shown), way = 0F;
        for (int j = 0; j <= n; j++) {
            float s = j * ds;
            dist[j] = s;
            if (rear > 0F) {
                // 首が起きた分だけ、跡をたどる距離は短くなる
                if (j > 0) way += ds * Mth.cos(rise(s - ds * 0.5F, neck));
                s = way;
            }
            double f = s < since ? 0 : (s - since) / gap;
            int i = (int) f;
            double k = f - i;
            int o = j * 9;
            if (s < since) {
                double w = since < 1e-6 ? 1 : s / since;
                px[j] = hx + (tx[at] - hx) * w;
                py[j] = hy + (ty[at] - hy) * w;
                pz[j] = hz + (tz[at] - hz) * w;
                ax[o + 3] = ux;
                ax[o + 4] = uy;
                ax[o + 5] = uz;
            } else {
                int a = idx(Math.min(i, count - 1)), b = idx(Math.min(i + 1, count - 1));
                px[j] = tx[a] + (tx[b] - tx[a]) * k;
                py[j] = ty[a] + (ty[b] - ty[a]) * k;
                pz[j] = tz[a] + (tz[b] - tz[a]) * k;
                for (int c = 0; c < 3; c++) ax[o + 3 + c] = tu[a * 3 + c] + (tu[b * 3 + c] - tu[a * 3 + c]) * (float) k;
            }
            // 太さ。見えている端は丸く閉じる
            s = dist[j];
            float r = radius * girth.at(s / length);
            float end = Mth.clamp((shown - s) / (radius * 1.8F), 0F, 1F);
            radii[j] = r * (float) Math.sqrt(end * (2F - end)) * (1F + breath * Mth.sin(s * 1.3F - time * 0.22F));
            gone[j] = dying <= 0F ? 0F : Mth.clamp((dying * 1.38F - (1F - j / (float) n)) / 0.38F, 0F, 1F);
        }
        if (rear > 0F) {
            float up = 0F;
            for (int j = n - 1; j >= 0; j--) {
                up += ds * Mth.sin(rise((j + 0.5F) * ds, neck));
                py[j] += up;
            }
        }
        // 通った跡の角を丸める（太い体ほど広く）
        float sigma = 0.15F + radius * 0.45F;
        int passes = Mth.clamp((int) (2F * sigma * sigma / (ds * ds)), 1, 14);
        for (int p = 0; p < passes; p++) {
            double lx = px[0], ly = py[0], lz = pz[0];
            for (int j = 1; j < n; j++) {
                double x = px[j], y = py[j], z = pz[j];
                px[j] = (lx + x * 2 + px[j + 1]) * 0.25;
                py[j] = (ly + y * 2 + py[j + 1]) * 0.25;
                pz[j] = (lz + z * 2 + pz[j + 1]) * 0.25;
                lx = x;
                ly = y;
                lz = z;
            }
        }
        frames(n);
        // うねり
        if (amp > 0F) {
            float k = Mth.TWO_PI / wave, base = slither ? (float) (odo % wave) * k : -time * speed;
            for (int j = 0; j <= n; j++) {
                int o = j * 9;
                float s = dist[j], u = s / length;
                float env = amp * (headSway + (1F - headSway) * smooth(0F, 0.28F, u)) * (slither ? 1F : 0.85F + 0.5F * u);
                float ph = slither ? base - s * k : s * k + base;
                float a = env * Mth.sin(ph), b = env * lift * Mth.sin(ph * 0.62F + 1.1F + time * speed * 0.14F);
                qx[j] = px[j] + ax[o + 6] * a + ax[o + 3] * b;
                qy[j] = py[j] + ax[o + 7] * a + ax[o + 4] * b;
                qz[j] = pz[j] + ax[o + 8] * a + ax[o + 5] * b;
            }
            System.arraycopy(qx, 0, px, 0, n + 1);
            System.arraycopy(qy, 0, py, 0, n + 1);
            System.arraycopy(qz, 0, pz, 0, n + 1);
            frames(n);
        }
        // 絵の座標: 細い所ほど鱗も細かく
        float t = 0F;
        for (int j = 0; j <= n; j++) {
            float r = Math.max(radius * 0.30F, radius * girth.at(dist[j] / length));
            if (j > 0) t += ds / r;
            tex[j] = t;
        }
    }

    /** 頭から s の所の首の起き上がりの角度 */
    private float rise(float s, float neck) {
        return rear * 1.31F * (1F - smooth(neck * 0.42F, neck, s));
    }

    private int idx(int back) {
        return Math.floorMod(at - back, tx.length);
    }

    /** 各段の 前・上・左。上は通った時の背の向きを受け継ぐので、裏返りも捻れの跳びも起きない */
    private void frames(int n) {
        for (int j = 0; j <= n; j++) {
            int a = Math.max(0, j - 1), b = Math.min(n, j + 1), o = j * 9;
            if (j == 0) b = Math.min(n, 2);
            double x = px[a] - px[b], y = py[a] - py[b], z = pz[a] - pz[b], l = x * x + y * y + z * z;
            float fx, fy, fz;
            if (l < 1e-9) {
                fx = j == 0 ? dx : ax[o - 9];
                fy = j == 0 ? dy : ax[o - 8];
                fz = j == 0 ? dz : ax[o - 7];
            } else {
                l = 1 / Math.sqrt(l);
                fx = (float) (x * l);
                fy = (float) (y * l);
                fz = (float) (z * l);
            }
            float vx = ax[o + 3], vy = ax[o + 4], vz = ax[o + 5], d = vx * fx + vy * fy + vz * fz;
            vx -= fx * d;
            vy -= fy * d;
            vz -= fz * d;
            float m = vx * vx + vy * vy + vz * vz;
            if (m < 1e-5F && j > 0) {
                vx = ax[o - 6];
                vy = ax[o - 5];
                vz = ax[o - 4];
                m = 1F;
            }
            m = Mth.invSqrt(m + 1e-9F);
            vx *= m;
            vy *= m;
            vz *= m;
            ax[o] = fx;
            ax[o + 1] = fy;
            ax[o + 2] = fz;
            ax[o + 3] = vx;
            ax[o + 4] = vy;
            ax[o + 5] = vz;
            ax[o + 6] = vy * fz - vz * fy;
            ax[o + 7] = vz * fx - vx * fz;
            ax[o + 8] = vx * fy - vy * fx;
        }
    }

    /** 筒の一部。a0→a1 は背筋からの角度 */
    private void tube(FxDraw d, FxStyle s, float a0, float a1, int cols) {
        boolean self = s.mode != FxStyle.GHOST;
        float around = (a1 - a0);
        int w = 0;
        for (int j = 0; j <= rows; j++) {
            int o = j * 9;
            float r = radii[j], slope = j == 0 || j == rows ? 0F : (radii[j + 1] - radii[j - 1]) / Math.max(1e-3F, dist[j + 1] - dist[j - 1]);
            for (int i = 0; i <= cols; i++) {
                float v = i / (float) cols, a = a0 + around * v, c = Mth.cos(a), n = Mth.sin(a);
                // 背は少し高く、腹は少し平たい
                float h = c > 0 ? 1.04F : 0.90F;
                float nx = ax[o + 3] * c + ax[o + 6] * n + ax[o] * slope, ny = ax[o + 4] * c + ax[o + 7] * n + ax[o + 1] * slope, nz = ax[o + 5] * c + ax[o + 8] * n + ax[o + 2] * slope;
                float l = Mth.invSqrt(nx * nx + ny * ny + nz * nz + 1e-9F);
                net[w] = (float) (px[j] + (ax[o + 3] * c * h + ax[o + 6] * n) * r - d.camX);
                net[w + 1] = (float) (py[j] + (ax[o + 4] * c * h + ax[o + 7] * n) * r - d.camY);
                net[w + 2] = (float) (pz[j] + (ax[o + 5] * c * h + ax[o + 8] * n) * r - d.camZ);
                net[w + 3] = nx * l;
                net[w + 4] = ny * l;
                net[w + 5] = nz * l;
                net[w + 6] = tex[j] / around; // 絵1枚が正方形に見える長さ
                net[w + 7] = v;
                net[w + 8] = 1F;
                net[w + 9] = gone[j];
                net[w + 10] = self ? 0.80F + 0.28F * ny * l : 1F;
                w += NET;
            }
        }
        d.net(s, net, cols, rows, true);
    }

    private void fin(FxDraw d, Fin f, float time) {
        int j0 = (int) (f.from * rows), j1 = Math.min(rows, (int) Math.ceil(f.to * rows));
        // 縮んでいる間は見えている端まで
        float cut = length / Math.max(shown, 1e-3F);
        j0 = Math.min(rows, (int) (j0 * cut));
        j1 = Math.min(rows, (int) (j1 * cut));
        int n = j1 - j0;
        if (n < 2) return;
        float ca = Mth.cos(f.angle), sa = Mth.sin(f.angle), len = f.tile > 0 ? f.tile : f.height * 2F, u0 = 0F;
        boolean cutout = f.style.mode != FxStyle.TILE;
        int cols = 3, w = 0;
        for (int j = j0; j <= j1; j++) {
            int o = j * 9;
            float u = dist[j] / length, t = Mth.clamp((u - f.from) / Math.max(1e-3F, f.to - f.from), 0F, 1F);
            float r = radii[j], h = f.height * f.shape.at(t) * Math.min(1F, r / Math.max(1e-3F, radius * 0.45F));
            float ox = ax[o + 3] * ca + ax[o + 6] * sa, oy = ax[o + 4] * ca + ax[o + 7] * sa, oz = ax[o + 5] * ca + ax[o + 8] * sa;
            // ひれの面に直角な向き（揺れる向き）
            float bx = -ax[o + 3] * sa + ax[o + 6] * ca, by = -ax[o + 4] * sa + ax[o + 7] * ca, bz = -ax[o + 5] * sa + ax[o + 8] * ca;
            if (j > j0) u0 += (dist[j] - dist[j - 1]) / (len * Math.max(0.35F, h / Math.max(1e-3F, f.height)));
            for (int i = 0; i <= cols; i++) {
                float v = i / (float) cols, bend = h * f.flutter * v * v * Mth.sin(dist[j] * f.wave - time * f.freq - v * 1.4F + f.phase);
                float rise = r * (f.angle > 1.7F || f.angle < -1.7F ? 0.86F : 0.98F) - 0.02F + h * v * (1F - 0.25F * v * f.flutter), rake = -h * f.rake * v * v, side = bend;
                net[w] = (float) (px[j] + ox * rise + ax[o] * rake + bx * side - d.camX);
                net[w + 1] = (float) (py[j] + oy * rise + ax[o + 1] * rake + by * side - d.camY);
                net[w + 2] = (float) (pz[j] + oz * rise + ax[o + 2] * rake + bz * side - d.camZ);
                net[w + 3] = bx;
                net[w + 4] = by;
                net[w + 5] = bz;
                net[w + 6] = u0;
                net[w + 7] = cutout ? 1F - v : v;
                net[w + 8] = 1F;
                net[w + 9] = Math.max(gone[j], f.fray * v * v);
                net[w + 10] = f.heatRoot + (f.heatTip - f.heatRoot) * v;
                w += NET;
            }
        }
        d.net(f.style, net, cols, n, false);
    }

    private void part(FxDraw d, Part p) {
        float s = p.where * length;
        if (s > shown * 0.985F && p.where > 0F) {
            if (p.where < 0.9F) return; // まだ出ていない脚
            s = shown * 0.955F;
        }
        float f = Mth.clamp(s / shown, 0F, 1F) * rows;
        int j = Math.min(rows, Math.round(f)), i = Math.min(rows - 1, (int) f), o = j * 9;
        float k = f - i, grow = p.where > 0.9F ? Math.min(1F, shown / length * 1.6F) : 1F;
        float r = p.where > 0.9F ? radius : radius * girth.at(p.where);
        float size = r * 16F / NECK_PX * p.scale * grow;
        // +X=左 +Y=上 +Z=前
        pose.set(ax[o + 6], ax[o + 7], ax[o + 8], 0F, ax[o + 3], ax[o + 4], ax[o + 5], 0F, ax[o], ax[o + 1], ax[o + 2], 0F, 0F, 0F, 0F, 1F);
        d.at(px[i] + (px[i + 1] - px[i]) * k, py[i] + (py[i + 1] - py[i]) * k, pz[i] + (pz[i + 1] - pz[i]) * k);
        d.matrix().mul(pose);
        if (p.angle != 0F) d.rotZ(-p.angle);
        float e = gone[j];
        if (e >= 1F) return;
        if (e > 0F) {
            for (int q = 0; q < p.layers.length; q++) {
                p.keep[q] = p.layers[q].erode;
                p.layers[q].erode = 1F - (1F - e) * (1F - p.keep[q]);
            }
        }
        p.model.draw(d, size, p.layers);
        if (e > 0F) for (int q = 0; q < p.layers.length; q++) p.layers[q].erode = p.keep[q];
    }

    private static final class Part {
        final FxModel model;
        final float where, angle, scale;
        final FxStyle[] layers;
        final float[] keep;

        Part(FxModel m, float where, float angle, float scale, FxStyle[] layers) {
            this.model = m;
            this.where = where;
            this.angle = angle;
            this.scale = scale;
            this.layers = layers;
            this.keep = new float[layers.length];
        }
    }

    /**
     * 胴に沿って立つ帯。背びれ・鬣・炎の舌・脇びれ。根元は胴に付き、先が遅れてはためく。
     * 絵は横=頭から尾、下端=根元、上端=先（透ける所を抜いて輪郭を作る）。tile("flame") なら {@link #fray} で先をほつれさせる。
     */
    public static final class Fin {
        final FxStyle style;
        float angle, from = 0F, to = 0.95F, height = 0.5F, rake = 0.8F, flutter = 0.35F, wave = 1.6F, freq = 0.35F, phase, fray, tile, heatRoot = 1F, heatTip = 1F;
        Curve shape = t -> smooth(0F, 0.10F, t) * (1F - 0.75F * smooth(0.35F, 1F, t));

        public Fin(FxStyle style) { this.style = style; }
        /** 付く場所。0=背筋 90=左脇 -90=右脇 180=腹（度） */
        public Fin angle(float deg) { angle = deg * Mth.DEG_TO_RAD; phase = deg * 0.02F; return this; }
        /** 体のどこからどこまで（0=頭 1=尾） */
        public Fin range(float a, float b) { from = a; to = b; return this; }
        public Fin height(float blocks) { height = blocks; return this; }
        /** 高さの形（0=始まり 1=終わり → 0..1） */
        public Fin shape(Curve c) { shape = c; return this; }
        /** 後ろへ寝る量（高さに対する割合） */
        public Fin rake(float v) { rake = v; return this; }
        /** はためき。大きさ（高さに対する割合）、波の細かさ（ラジアン/ブロック）、速さ（ラジアン/tick） */
        public Fin flutter(float amount, float waves, float radPerTick) { flutter = amount; wave = waves; freq = radPerTick; return this; }
        /** 先のほつれ 0..1 */
        public Fin fray(float v) { fray = v; return this; }
        /** 絵1枚ぶんの長さ（ブロック）。省略で高さの2倍 */
        public Fin tile(float blocks) { tile = blocks; return this; }
        /** 根元と先の熱 */
        public Fin heat(float root, float tip) { heatRoot = root; heatTip = tip; return this; }
    }
}
