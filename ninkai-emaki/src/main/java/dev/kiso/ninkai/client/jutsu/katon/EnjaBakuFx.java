package dev.kiso.ninkai.client.jutsu.katon;

import dev.kiso.ninkai.client.fx.Curve;
import dev.kiso.ninkai.client.fx.FxBeasts;
import dev.kiso.ninkai.client.fx.FxContext;
import dev.kiso.ninkai.client.fx.FxDraw;
import dev.kiso.ninkai.client.fx.FxGround;
import dev.kiso.ninkai.client.fx.FxModel;
import dev.kiso.ninkai.client.fx.FxRamp;
import dev.kiso.ninkai.client.fx.FxRegistry;
import dev.kiso.ninkai.client.fx.FxScreen;
import dev.kiso.ninkai.client.fx.FxSerpent;
import dev.kiso.ninkai.client.fx.FxStyle;
import dev.kiso.ninkai.client.jutsu.BodyFx;
import dev.kiso.ninkai.client.jutsu.CoreCurve;
import dev.kiso.ninkai.client.sound.LoopSound;
import dev.kiso.ninkai.combat.entity.JutsuAnchor;
import dev.kiso.ninkai.combat.entity.JutsuSerpent;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

/**
 * 火遁・炎蛇縛の見た目。
 * 題: とぐろを巻く火の大蛇。絵巻の「清姫」が鐘を巻いて焼く場面のように、獲物を柱に見立てて巻き上がる。
 * 流れ: 掌の先の土が割れて頭が飛び出す(2) → 大きく蛇行して這い寄る → 跳びかかって下から二巻き半(14) → 背後から鎌首をもたげ、頭越しに大口で威嚇しながら三度締める → 白く焼けて縮み(8)、とぐろのまま弾け飛んで鱗が舞う → とぐろと蛇行の形の焦げ跡。
 * 見せ場: 縛られた獲物の頭上に、眼の紋の頭巾を広げた大蛇がのしかかる1枚。
 */
final class EnjaBakuFx {
    private static final Vec3 UP = new Vec3(0, 1, 0);
    /** 影は濃い臙脂、鱗は朱と橙、腹は山吹 */
    private static final FxRamp SKIN = FxRamp.stops(0F, 0x1C0306, 0.18F, 0x64100C, 0.38F, 0xC42C0C, 0.58F, 0xF8701A, 0.78F, 0xFFBE4A, 1F, 0xFFF8DC);
    private static final FxRamp FLAME = FxRamp.stops(0F, 0x2A0508, 0.20F, 0x8A150E, 0.42F, 0xE2400F, 0.64F, 0xFF8A22, 0.84F, 0xFFCF60, 1F, 0xFFFAE0);
    private static final FxStyle CHAR = FxStyle.glow().ramp(Homura.SOOT).glow(0).bloom(0).lit(0.7F).alpha(0.72F);
    private static final FxStyle EMBER = FxStyle.glow().ramp(FLAME).heat(0.62F).glow(0.2F).bloom(0.3F).alpha(0.8F);
    private static final float LENGTH = 12F, GIRTH = 0.34F;
    /** 締める時刻と終わり。サーバーの EnjaBaku と同じ値 */
    private static final int[] SQUEEZE = {20, 32, 44};
    private static final int HOLD = 60, WIND = 14;
    /** 這ってきた蛇を、巻きつく蛇へ引き渡す（実体の番号 → 通った道） */
    private static final Map<Integer, Trail> TRAILS = new LinkedHashMap<>() {
        @Override
        protected boolean removeEldestEntry(Map.Entry<Integer, Trail> e) {
            return size() > 24;
        }
    };

    private EnjaBakuFx() {}

    static void register() {
        FxRegistry.registerEntity("katon/enja_baku/hebi", (JutsuSerpent e) -> new Crawl(e));
        FxRegistry.registerEntity("katon/enja_baku/coil", (JutsuAnchor e) -> new Coil(e));
        FxRegistry.register("katon/enja_baku/touch", EnjaBakuFx::touch);
        FxRegistry.register("katon/enja_baku/burst", EnjaBakuFx::burst);
    }

    /** 背は暗く腹は明るい。巻いた胴が重なっても、一巻きずつ境目が読める */
    private static FxSerpent snake(FxModel head, FxStyle back, FxStyle belly) {
        FxStyle flames = Homura.fire(FLAME, 1.4F, 0.7F, 0.07F).calm(0.3F).heat(1.05F).glow(0.3F).bloom(0.6F);
        return new FxSerpent(LENGTH, GIRTH).girth(FxSerpent.SNAKE)
            .back(back).belly(belly)
            .fin(new FxSerpent.Fin(flames).height(GIRTH * 0.95F).range(0.14F, 0.97F).rake(1.3F).flutter(0.35F, 2.2F, 0.45F).heat(0.95F, 0.45F).fray(1F))
            .head(head, 1.25F, FxBeasts.burning(head.skin(SKIN)).heat(0.92F)).slither(0, 4);
    }

    /** 蛇の体と、頭が通った道 */
    private static final class Trail {
        final FxModel head = new FxModel("jutsu/enja").play("slither");
        final FxStyle back = FxSerpent.skin("jutsu/enja_se", SKIN).flow("flame", 0.40F).uvB(1.3F, 0.55F).scrollB(0.006F, 0.045F).heat(0.80F).bloom(0.4F);
        final FxStyle belly = FxSerpent.skin("jutsu/enja_hara", SKIN).flow("flame", 0.30F).uvB(0.8F, 0.6F).scrollB(0, 0.04F).heat(1.45F).bloom(0.6F);
        final FxSerpent body = snake(head, back, belly);
        final List<Vec3> road = new ArrayList<>();

        /** 道の i 番目の区間の途中 k。左右のうねりは道に焼き付いていて動かない */
        Vec3 at(int i, float k) {
            Vec3 a = p(i - 1), b = p(i), c = p(i + 1), d = p(i + 2);
            double k2 = k * k, k3 = k2 * k;
            Vec3 q = b.scale(2).add(c.subtract(a).scale(k)).add(a.scale(2).subtract(b.scale(5)).add(c.scale(4)).subtract(d).scale(k2)).add(b.scale(3).subtract(a).subtract(c.scale(3)).add(d).scale(k3)).scale(0.5);
            Vec3 v = c.subtract(b);
            double l = Math.sqrt(v.x * v.x + v.z * v.z);
            if (l < 1e-4) return q;
            float s = i + k, w = 0.52F * CoreCurve.smooth((s - 3) / 5F) * Mth.sin(s * 0.80F);
            return q.add(-v.z / l * w, 0, v.x / l * w);
        }

        private Vec3 p(int i) {
            return road.get(Mth.clamp(i, 0, road.size() - 1));
        }

        /** 頭を道の end（区間の番号＋途中）に置いて、胴を敷き直す */
        void lay(float end) {
            body.start(at(0, 0), at(0, 0.3F).subtract(at(0, 0)));
            float t = 0;
            for (float s = 0.2F; s < end; s += 0.2F) {
                int i = (int) s;
                body.follow(at(i, s - i), t += 0.35F);
            }
            int i = Math.max(0, Math.min(road.size() - 1, (int) end));
            body.follow(at(i, end - i), t + 0.35F);
        }
    }

    // ------------------------------------------------------------ 這う

    private static final class Crawl extends BodyFx<JutsuSerpent> {
        private final Trail trail = new Trail();
        private int endAge = -1;

        Crawl(JutsuSerpent e) {
            super(e);
            TRAILS.put(e.getId(), trail);
            Vec3 v = e.velocity(), f = new Vec3(v.x, 0, v.z).lengthSqr() < 1e-6 ? new Vec3(0, 0, 1) : new Vec3(v.x, 0, v.z).normalize(), o = e.position();
            // 土の下から弧を描いて出てくる
            trail.road.add(o.add(f.scale(-1.5)).add(0, -2.0, 0));
            trail.road.add(o.add(f.scale(-1.35)).add(0, -1.3, 0));
            trail.road.add(o.add(f.scale(-0.95)).add(0, -0.55, 0));
            trail.road.add(o.add(f.scale(-0.5)).add(0, 0.12, 0));
            LoopSound.follow(e, "katon.enja_baku.slither", 1.3F, () -> endAge < 0).fade(2, 5);
        }

        @Override
        protected void update() {
            if (e.ending()) {
                if (endAge < 0) endAge = age;
                return;
            }
            Vec3 p = e.position();
            // 出だしは伸び上がってから伏せる
            trail.road.add(p.add(0, 0.55 * Math.exp(-age * 0.7), 0));
            int n = trail.road.size();
            if (n < 6) return;
            Vec3 h = trail.at(n - 2, 0.5F), v = e.velocity();
            FxGround g = FxGround.around(e.level(), h, 2);
            Vec3 floor = new Vec3(h.x, g.height(h.x, h.z) + 0.04, h.z);
            for (int k = 0; k < 2; k++) {
                Vec3 q = trail.at(n - 3 + k, 0.5F * k + 0.25F), m = new Vec3(q.x, g.height(q.x, q.z) + 0.04, q.z);
                c.decal(CHAR, m, 0.44F, c.rand(0, 360), 260);
                c.decal(EMBER, m, 0.42F, c.rand(0, 360), 34);
            }
            Vec3 side = new Vec3(-v.z, 0, v.x).normalize();
            if (age % 2 == 0) {
                int k = age % 4 == 0 ? 1 : -1;
                c.emit("smoke_poof").ramp(c.dustRamp(floor)).matte().soft(0.4F).at(floor.add(side.scale(0.3 * k)).add(0, 0.12, 0)).dir(side.scale(k).add(0, 0.5, 0).normalize(), 22).speed(0.05F, 0.12F).drag(0.88F).life(12, 26).size(0.35F, 0.85F).alpha(Curve.of(0, 0.55F, 1, 0.45F)).sizeCurve(Curve.of(0, 0.4F, 0.4F, 1, 1, 1.4F)).erode(Curve.of(0, 0.10F, 0.4F, 0.35F, 1, 1)).burst(1);
            }
            sparks(c, trail.body.at(c.rand(0, 4)), 2);
        }

        @Override
        public void render(FxDraw d, float partial) {
            int n = trail.road.size();
            if (n < 5) return;
            float gone = endAge < 0 ? 0 : CoreCurve.clamp((age - 1 - endAge + partial) / 12F);
            trail.lay(n - 2 + (endAge < 0 ? partial : 1));
            trail.body.dying(gone).draw(d);
            d.light(trail.body.at(0.3F), 6, 0xFF7A2A, 1.9F * (1 - gone));
            d.light(trail.body.at(4), 5, 0xFF5A1C, 1.2F * (1 - gone));
        }
    }

    private static void sparks(FxContext c, Vec3 at, int n) {
        c.emit(FxStyle.spark()).ramp(Homura.SPARKS).glow(1).bloom(0.8F).at(at).sphere(0.3F).upward(50).speed(0.05F, 0.18F).lift(0.012F).drag(0.94F).turbulence(0.015F, 0.8F).life(10, 24).size(0.02F, 0.045F).sizeCurve(Curve.SHRINK).streak(0.9F).burst(n);
    }

    // ------------------------------------------------------------ 巻きつく

    private static final class Coil extends BodyFx<JutsuAnchor> {
        private static final int STEPS = 96;
        private Trail trail;
        private float spin, ground, sweep, r0, a0;
        private final Vec3[] way = new Vec3[STEPS + 1];
        private int endAge = -1;

        Coil(JutsuAnchor e) {
            super(e);
            LoopSound.follow(e, "katon.enja_baku.slither", 1.0F, () -> endAge < 0).fade(2, 6);
        }

        /** 這ってきた蛇を受け取り、巻き方を決める */
        private void seize() {
            Trail t = TRAILS.remove((int) e.fxParam());
            Vec3 b = e.at(1);
            if (t == null) {
                // 途中から見えた時: 術者の側から来たことにする
                t = new Trail();
                Vec3 f = e.owner() == null ? new Vec3(1, 0, 0) : b.subtract(e.owner().position()).multiply(1, 0, 1).normalize();
                for (int i = 0; i < 20; i++) t.road.add(b.add(f.scale(-1.2 - (19 - i) * 0.6)).add(0, 0.3, 0));
            }
            trail = t;
            // 道の終わりは、うねりの分だけずれた今の頭の場所にそろえる
            Vec3 h = trail.at(trail.road.size() - 1, 0).subtract(b);
            r0 = Math.max(0.5F, (float) Math.hypot(h.x, h.z));
            a0 = (float) Mth.atan2(h.z, h.x);
            ground = (float) h.y;
            spin = (e.seed() & 1) == 0 ? 1 : -1;
            // 巻き終わりは獲物の背後。そこから鎌首が立つので、術者には頭巾の眼の紋が正面に見える
            Vec3 o = e.owner() == null ? h : e.owner().position().subtract(b);
            float want = (float) Mth.atan2(o.z, o.x) + Mth.PI - spin * 0.75F, turn = spin * (want - a0);
            while (turn < 0) turn += Mth.TWO_PI;
            while (turn < 1.7F * Mth.TWO_PI) turn += Mth.TWO_PI;
            sweep = turn;
            trail.head.play("bite", 1.2F);
        }

        private static float pulse(float t) {
            return t < 0 ? 0 : t < 2 ? CoreCurve.out(t / 2) : (float) Math.exp(-(t - 2) * 0.42);
        }

        private float tight(float now) {
            float k = 0;
            for (int s : SQUEEZE) k = Math.max(k, 0.16F * pulse(now - s + 2));
            return 1 - Math.max(k, 0.26F * CoreCurve.in((now - (HOLD - 9)) / 9F));
        }

        /** 巻き上がる道。s=0..1 */
        private void wind(Vec3 b, float now) {
            Entity h = e.host();
            float w = h == null ? 0.6F : h.getBbWidth(), tall = h == null ? 1.8F : h.getBbHeight(), k = tight(now);
            float R = (w * 0.5F + GIRTH * 0.95F + 0.05F) * k, top = Math.max(0.8F, tall * 0.68F), lead = Mth.PI * 0.6F;
            float breathe = 0.03F * Mth.sin(now * 0.35F);
            int body = STEPS * 5 / 6;
            for (int i = 0; i <= body; i++) {
                float q = i / (float) body, a = q * sweep, in = CoreCurve.out(a / lead), r = Mth.lerp(in, r0, R + breathe), up = CoreCurve.clamp((a - lead * 0.4F) / (sweep - lead * 0.4F));
                float an = a0 + spin * a;
                way[i] = b.add(Mth.cos(an) * r, Mth.lerp(in, ground, 0.26F) + (top - 0.26F) * up, Mth.sin(an) * r);
            }
            // 鎌首: 獲物の背後でいったん外へ反り、頭越しに術者の側へ身を乗り出す
            float an = a0 + spin * sweep, lean = an + spin * (0.60F + 0.09F * Mth.sin(now * 0.21F)), strike = CoreCurve.smooth((now - (HOLD - 9)) / 7F);
            Vec3 E = way[body], t = E.subtract(way[body - 1]).normalize(), out = new Vec3(Mth.cos(lean), 0, Mth.sin(lean));
            Vec3 H = b.add(out.scale(w * 0.5F + 0.50F - 0.25F * strike)).add(0, tall + 0.98F + 0.05F * Mth.sin(now * 0.3F) - 0.35F * strike, 0), rise = UP.subtract(out.scale(0.75)).normalize();
            Vec3 P1 = E.add(t.scale(0.55)).add(out.scale(0.50)).add(0, 0.1, 0), P2 = H.subtract(rise.scale(1.05));
            for (int i = body + 1; i <= STEPS; i++) {
                double q = (i - body) / (double) (STEPS - body), u = 1 - q;
                way[i] = E.scale(u * u * u).add(P1.scale(3 * u * u * q)).add(P2.scale(3 * u * q * q)).add(H.scale(q * q * q));
            }
        }

        @Override
        protected void update() {
            if (trail == null && (e.fxParam() > 0 || age > 2)) seize();
            if (trail == null) return;
            if (e.ending()) {
                if (endAge < 0) endAge = age;
                return;
            }
            if (age == 9) trail.head.play("ikaku");
            Vec3 b = e.at(1);
            float len = trail.body.shown();
            if (len > 1) {
                sparks(c, trail.body.at(c.rand(0, Math.min(len, 8))), 2);
                Vec3 q = trail.body.at(c.rand(1.5F, Math.min(len, 8)));
                Vec3 o = q.subtract(b).multiply(1, 0, 1).normalize();
                c.emit("fire_tongue").ramp(FLAME).glow(0.15F).bloom(0.4F).at(q.add(o.scale(0.22))).dir(o.scale(0.6).add(UP).normalize(), 18).speed(0.04F, 0.09F).lift(0.006F).drag(0.92F).life(8, 15).size(0.22F, 0.40F).sizeCurve(Curve.of(0, 0.5F, 0.3F, 1, 1, 0.5F)).rotation(-14, 14).burst(1);
            }
            for (int s : SQUEEZE) {
                if (age != s) continue;
                // 締めた瞬間、胴のすき間から火が噴く
                for (int i = 0; i < 6; i++) {
                    float a = c.rand(0, Mth.TWO_PI);
                    Vec3 o = new Vec3(Mth.cos(a), 0, Mth.sin(a));
                    c.emit(FxStyle.spark()).ramp(Homura.SPARKS).glow(1).bloom(0.9F).at(b.add(o.scale(0.6)).add(0, c.rand(0.4F, 1.6F), 0)).dir(o, 26).speed(0.18F, 0.42F).drag(0.90F).gravity(0.02F).life(8, 16).size(0.025F, 0.05F).sizeCurve(Curve.SHRINK).streak(1.2F).burst(3);
                }
                FxScreen.shake(0.12F, 4, b, 8);
            }
            if (age == 6 || age == 12) c.decal(CHAR, b.add(0, 0.05, 0), 1.25F, c.rand(0, 360), 300);
        }

        @Override
        public void render(FxDraw d, float partial) {
            float now = age - 1 + partial;
            if (trail == null) return;
            Vec3 b = e.at(partial);
            wind(b, Math.max(0, now));
            float x = CoreCurve.clamp(now / WIND), go = STEPS * (1 - (float) Math.pow(1 - x, 1.7));
            trail.lay(trail.road.size() - 1);
            float t = 100;
            for (int i = 1; i <= go; i++) trail.body.follow(way[i], t += i > STEPS * 5 / 6 ? 3F : 0.5F);
            int i = Math.min(STEPS - 1, (int) go);
            trail.body.follow(way[i].lerp(way[i + 1], go - i), t + 0.5F);
            float gone = endAge < 0 ? 0 : CoreCurve.clamp((now - endAge + 1) / 9F);
            float hot = CoreCurve.in((now - (HOLD - 9)) / 9F), press = 0;
            for (int s : SQUEEZE) press = Math.max(press, pulse(now - s + 1));
            // 締めるたびに腹と鱗のすき間が内側から光る
            trail.back.heat(0.80F + 0.40F * press + 0.9F * hot).bloom(0.4F + 0.5F * hot);
            trail.belly.heat(1.45F + 0.5F * press + 0.8F * hot).bloom(0.6F + 0.5F * press);
            trail.body.dying(gone).draw(d);
            d.light(b.add(0, 1, 0), 7 + 3 * hot, 0xFF7A2A, (2.0F + 0.3F * Mth.sin(now * 1.1F) + 2.2F * hot) * (1 - gone));
            if (gone < 0.5F) d.warpHeat(b.add(0, 2.4, 0), 1.2F, 0.22F);
        }
    }

    // ------------------------------------------------------------ 掌の先の地割れ

    private static void touch(FxContext c) {
        Vec3 f = c.dir.normalize(), g = c.pos.add(0, 0.05, 0), hole = g.add(f.scale(0.75));
        FxStyle tongue = Homura.fire(FLAME, 1.2F, 0.5F, 0.06F).calm(0.62F).edge(0.05F, 0), lip = FxStyle.glow().ramp(FLAME).heat(0.95F).glow(0.3F).bloom(0.5F);
        c.decal(CHAR, hole, 1.0F, 0, 260);
        c.draw(22, (d, t, age) -> {
            float open = CoreCurve.back(age / 3F), gone = CoreCurve.smooth((t - 0.40F) / 0.60F);
            d.decal(lip.alpha(1 - gone), hole, 0.75F * open, 0, 1);
            // 掌から穴へ走る火の裂け目と、穴のふちで外へめくれる火の舌
            for (int i = 0; i < 9; i++) d.at(hole).rotY(i * 40 + 13 * Mth.sin(i * 7F)).move(0, 0, 0.30F).petal(tongue.heat(1.2F - 0.45F * t), (0.45F + 0.40F * Mth.frac(i * 0.618F)) * open, 0.22F, 62 - 26 * t, -70 - 60 * t, 0.3F, 0.4F, gone);
            d.light(hole.add(0, 0.5, 0), 6, 0xFF8030, 2.2F * (1 - t));
        });
        c.debris(hole.add(0, 0.1, 0), UP.add(f.scale(0.4)), 45, 0.26F, 12, 0.13F);
        c.emit("smoke_poof").ramp(c.dustRamp(g)).matte().soft(0.4F).at(hole).ring(0.4F, 0.1F).upward(60).speed(0.05F, 0.14F).drag(0.88F).life(16, 30).size(0.5F, 1.1F).alpha(Curve.of(0, 0.55F, 1, 0.45F)).sizeCurve(Curve.of(0, 0.4F, 0.4F, 1, 1, 1.4F)).erode(Curve.of(0, 0.10F, 0.4F, 0.35F, 1, 1)).burst(3);
        c.emit(FxStyle.spark()).ramp(Homura.SPARKS).glow(1).bloom(0.8F).at(hole).upward(36).speed(0.18F, 0.45F).drag(0.92F).gravity(0.018F).life(10, 22).size(0.02F, 0.045F).sizeCurve(Curve.SHRINK).streak(1.2F).burst(16);
    }

    // ------------------------------------------------------------ とぐろが弾ける

    private static void burst(FxContext c) {
        float w = c.param(0, 0.6F), tall = c.param(1, 1.9F), R = w * 0.5F + 0.25F, z = c.rand(0, 360);
        Vec3 o = c.pos, mid = o.add(0, tall * 0.5, 0);
        FxGround ground = c.ground(5);
        FxStyle shed = FxStyle.tile("scales", "flame").uvA(1.6F, 18).scrollA(0, 0.02F).uvB(1.1F, 7).scrollB(0.02F, 0.03F).warp(0.12F).calm(0.12F).ramp(SKIN).glow(0.08F).bloom(0.45F).edge(0.20F, 0.04F).edgeSoft(0.08F);
        FxStyle fire = Homura.fire(FLAME, 1.2F, 8, 0.10F).calm(0.35F).edge(0.32F, 0.04F), tongue = Homura.fire(FLAME, 1.2F, 0.5F, 0.06F).calm(0.62F).edge(0.05F, 0), plate = FxStyle.tile("scales").uvA(1, 1).calm(0.5F).ramp(SKIN).glow(0.15F).bloom(0.4F).edgeSoft(0.06F);
        FxStyle flash = FxStyle.flare().ramp(Homura.SPARKS).heat(1).bloom(0.9F).soft(0), dust = FxStyle.tile("smoke", "noise").uvA(6, 0.8F).uvB(9, 1).warp(0.3F).ramp(c.dustRamp(o)).matte().heat(0.7F).alpha(0.75F).edgeSoft(0.4F);
        c.draw(20, (d, t, age) -> {
            float out = CoreCurve.out(age / 9F), gone = CoreCurve.smooth((t - 0.30F) / 0.70F);
            // 抜け殻のように、巻いた形のまま大きくほどけていく
            for (int k = 0; k < 2; k++) {
                int lay = k;
                d.at(o).rotY(z + age * (k == 0 ? 7 : -5));
                d.cloth((k == 0 ? shed : fire).heat((k == 0 ? 1.10F : 1.20F) - 0.55F * t), 6, 64, (u, v, n) -> {
                    float a = v * 2.6F * Mth.TWO_PI * (lay == 0 ? 1 : -1), r = R + (lay == 0 ? 2.3F : 1.6F) * out * (0.40F + 0.70F * Mth.sin(Mth.PI * v)) * (1 + 0.10F * Mth.sin(a * 2.3F + age * 0.5F) + 0.06F * Mth.sin(a * 5.1F - age * 0.8F)) + 0.25F * (float) Math.pow(2 * u - 1, 2);
                    float h = (0.62F + 0.35F * out) * Mth.sin(Mth.PI * Math.min(1, 0.12F + v) ) ;
                    n.set(Mth.cos(a) * r, 0.15F + v * tall * (1 + 0.55F * out) + 0.14F * out * Mth.sin(a * 3.1F + age * 0.6F) + (u - 0.5F) * h, Mth.sin(a) * r);
                    n.erode = Mth.clamp(0.16F * out + gone * 1.1F + 0.30F * Math.abs(2 * v - 1) * out, 0, 1);
                    n.heat = 1.1F - 0.45F * Math.abs(2 * u - 1);
                });
            }
            // 蛇の舌のように外へ反る炎
            for (int i = 0; i < 13; i++) {
                float q = Mth.frac(i * 0.618F), l = (1.0F + 1.5F * q) * CoreCurve.back(age / 3.5F);
                d.at(o).rotY(z + i * 360F / 11 + 10 * q).move(0, 0.1F + tall * 0.55F * q, R * 0.8F + 0.9F * out).petal(tongue.heat(1.3F - 0.6F * t), l, l * 0.26F, 30 + 34 * q, -40 - 50 * t, 0.3F, 0.4F, gone);
            }
            if (age < 3) d.billboard(flash.alpha(1 - age / 3F), mid, 1.7F + age * 0.3F, z);
            if (age < 12) d.groundRing(dust.erode(0.28F + 0.72F * CoreCurve.smooth(age / 12F)), o, R + 2.6F * out * 0.8F, R + 0.7F + 2.9F * out, 0.45F, ground);
            d.light(mid, 11, 0xFF8234, 3.6F * (1 - t) * (1 - t));
        });
        // 剥がれて飛ぶ鱗
        int n = 22;
        Vec3[] dir = new Vec3[n];
        for (int i = 0; i < n; i++) dir[i] = new Vec3(c.random.nextGaussian(), c.rand(0.1F, 1.3F), c.random.nextGaussian()).normalize();
        c.draw(34, (d, t, age) -> {
            for (int i = 0; i < n; i++) {
                float q = Mth.frac(i * 0.618F), far = (1.6F + 2.2F * q) * CoreCurve.out(age / 15F), s = 0.20F + 0.16F * q;
                Vec3 p = mid.add(dir[i].scale(R + far)).add(0, (tall * 0.6) * (Mth.frac(i * 0.37F) - 0.5) - 0.0055 * age * age, 0);
                double y = ground.height(p.x, p.z) + 0.05;
                if (p.y < y) p = new Vec3(p.x, y, p.z);
                d.at(p).rotY(i * 71 + age * 9 * (1 - t)).rotX(i * 37 + age * 13 * (1 - t)).petal(plate.heat(1.5F - 1.05F * t), s, s * 0.95F, 10, 12, 0.35F, 0.3F, CoreCurve.smooth((t - 0.55F - 0.2F * q) / 0.25F));
            }
        });
        c.draw(9, (d, t, age) -> d.warpRing(mid, 4.5F, t, 0.22F, 1.2F * (1 - t)));
        // とぐろの形の焦げ跡
        for (int i = 0; i < 3; i++) c.decal(FxStyle.brushRing(0.86F, 0.15F).brush(0.86F, i * 0.31F).ramp(Homura.SOOT).glow(0).bloom(0).lit(0.6F).alpha(0.9F), o.add(0, 0.05, 0), 0.75F + 0.62F * i, z + i * 110, 320);
        c.decal(FxStyle.glow().ramp(FLAME).heat(0.85F).glow(0.3F).bloom(0.3F), o.add(0, 0.05, 0), 1.6F, z, 50);
        c.emit("smoke_billow").ramp(Homura.SOOT).matte().lit(0.7F).soft(0.7F).at(mid).sphere(0.7F).upward(50).speed(0.05F, 0.14F).drag(0.92F).gravity(-0.004F).life(34, 60).size(0.6F, 1.6F).alpha(Curve.of(0, 0.8F, 1, 0.7F)).sizeCurve(Curve.of(0, 0.35F, 0.4F, 1, 1, 1.5F)).erode(Curve.of(0, 0.22F, 0.35F, 0.42F, 1, 1)).spin(-2, 2).after(5).burst(3);
        c.emit(FxStyle.spark()).ramp(Homura.SPARKS).glow(1).bloom(0.9F).at(mid).sphere(0.5F).upward(85).speed(0.2F, 0.65F).drag(0.92F).gravity(0.016F).life(14, 32).size(0.025F, 0.06F).sizeCurve(Curve.SHRINK).streak(1.3F).burst(34);
        c.debris(o.add(0, 0.1, 0), UP, 60, 0.32F, 10, 0.13F);
        FxScreen.shake(0.42F, 9, o, 14);
    }
}
