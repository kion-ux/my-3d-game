package dev.kiso.ninkai.client.item;

import dev.kiso.ninkai.client.fx.Curve;
import dev.kiso.ninkai.client.fx.FxAnchor;
import dev.kiso.ninkai.client.fx.FxContext;
import dev.kiso.ninkai.client.fx.FxDraw;
import dev.kiso.ninkai.client.fx.FxEmitter;
import dev.kiso.ninkai.client.fx.FxGlyph;
import dev.kiso.ninkai.client.fx.FxPath;
import dev.kiso.ninkai.client.fx.FxPose;
import dev.kiso.ninkai.client.fx.FxRamp;
import dev.kiso.ninkai.client.fx.FxRegistry;
import dev.kiso.ninkai.client.fx.FxScreen;
import dev.kiso.ninkai.client.fx.FxStyle;
import dev.kiso.ninkai.client.jutsu.CoreCurve;
import dev.kiso.ninkai.combat.Targets;
import dev.kiso.ninkai.item.scroll.MakimonoItem;
import dev.kiso.ninkai.jutsu.HandSign;
import dev.kiso.ninkai.jutsu.School;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

/**
 * 巻物を読み解く儀の見た目。
 * 題: 焼き印。紙の上に印の字が一画ずつ灯る → 紙が系統の色で燃え上がり、字が紙を離れて読み手のまわりを巡る →
 * 12t で字も紋も胸へ叩き込まれ、背に系統の紋が光背となって開く → 地に焼き紋が残り、燃え残りの紙片が降る。
 * 等級が上がるほど: 紋が大きくなり、火の柱が立ち(A)、足元に十二支の輪が灯る(S)。
 */
final class ScrollFx {
    /** 紋が身に焼き付く瞬間(tick)。音 item.scroll_burn の打ちに合わせてある */
    private static final int SLAM = 12;
    private static final String ZODIAC = "子丑寅卯辰巳午未申酉戌亥";

    private ScrollFx() {}

    static void register() {
        FxRegistry.register("item/scroll/read", ScrollFx::read);
        FxRegistry.register("item/scroll/burn", ScrollFx::burn);
    }

    /** 印の字の並び。送られて来なければ十二支から選ぶ */
    private static char[] letters(FxContext c) {
        int n = 0;
        while (n < 12 && c.param(2 + n, -1) >= 0) n++;
        char[] out = new char[n == 0 ? 5 : n];
        int from = c.random.nextInt(12);
        for (int i = 0; i < out.length; i++) out[i] = n == 0 ? ZODIAC.charAt((from + i * 5) % 12) : HandSign.values()[Mth.clamp((int) c.param(2 + i, 0), 0, 12)].kanji.charAt(0);
        return out;
    }

    /** 紙の上の i 番目の字の場所。右から左へ書く */
    private static float column(int i, int n) {
        return n == 1 ? 0 : 0.76F - 1.52F * i / (n - 1);
    }

    private static float letterSize(int n) {
        return Math.min(2.9F, 6.9F / Math.max(1, n - 1)); // 隣の字と重ならない大きさ
    }

    // ------------------------------------------------------------ 読む: 字が一つずつ灯る

    private static void read(FxContext c) {
        if (!(c.entity() instanceof AbstractClientPlayer who)) return;
        School s = c.school(0, School.NINPO);
        FxRamp fire = ItemBrush.fire(s);
        char[] text = letters(c);
        int n = text.length;
        FxStyle ink = FxStyle.sprite("glyph").ramp(ItemBrush.SUMI).glow(0).bloom(0).soft(0).front().bias(0.02F), lit = FxStyle.sprite("glyph").ramp(fire).glow(0.35F).bloom(0.8F).soft(0).front().bias(0.03F);
        FxStyle halo = FxStyle.glow().ramp(fire).heat(0.6F).bloom(0.3F).soft(0).front();
        FxPose p = new FxPose();
        float px = letterSize(n);
        boolean[] rang = new boolean[n];
        float[] gone = {0};
        c.draw(MakimonoItem.END + 4, (d, t, age) -> {
            boolean on = OpenScroll.reading(who);
            if (!on || age > MakimonoItem.BURN + 1) gone[0] += 0.12F;
            if (gone[0] >= 1) return;
            float now = on ? OpenScroll.age(who, d.partial()) : age;
            for (int i = 0; i < n; i++) {
                float k = (now - MakimonoItem.letterAt(i, n)) / 6F;
                if (k <= 0) continue;
                OpenScroll.Spot at = OpenScroll.spot(who, d.partial(), column(i, n), 0, 0.5F), up = OpenScroll.spot(who, d.partial(), column(i, n), 0, 8F);
                if (at == null || up == null) return;
                p.set(at.view(), at.pos().x, at.pos().y, at.pos().z).look(up.pos().x - at.pos().x, up.pos().y - at.pos().y, up.pos().z - at.pos().z);
                int f = Math.max(0, FxGlyph.ORDER.indexOf(text[i]));
                float size = px * at.px(), flare = Math.max(0, 1 - Math.abs(k - 0.9F) / 1.1F), breath = 0.10F * Mth.sin(now * 0.35F + i);
                FxDraw o = d.anchor(p);
                ItemBrush.plate(o, ink.frame(f).erode(Math.max(gone[0], 1 - Math.min(1, k))), size, size);
                ItemBrush.plate(o, lit.frame(f).heat(0.62F + breath + 0.75F * flare).alpha(0.75F + 0.25F * flare).erode(Math.max(gone[0], 1 - Math.min(1, k))), size, size);
                if (flare > 0) o.billboard(halo.alpha(0.42F * flare), at.pos(), size * 2.1F, 0);
                if (!rang[i] && k > 0.7F) {
                    rang[i] = true;
                    // 書き終わりの筆先から、墨と火の粉がわずかに跳ねる
                    float q = at.view() ? 0.35F : 1F;
                    FxAnchor a = (pp, oo) -> {
                        oo.set(at.view(), at.pos().x, at.pos().y, at.pos().z);
                        return true;
                    };
                    c.emit("fire_spark").ramp(fire).glow(0.8F).bloom(0.7F).at(a).sphere(size * 0.6F).outward().speed(0.008F * q, 0.03F * q).gravity(-0.0012F * q).life(8, 16).size(0.012F * q + 0.004F, 0.028F * q + 0.004F).sizeCurve(Curve.SHRINK).burst(5);
                }
            }
        });
    }

    // ------------------------------------------------------------ 焼き付く

    private static void burn(FxContext c) {
        Entity e = c.entity();
        if (e == null) return;
        School s = c.school(0, School.NINPO);
        int rank = Mth.clamp((int) c.param(1, 0), 0, 5);
        float grand = rank / 5F;
        FxRamp fire = ItemBrush.fire(s);
        char[] text = letters(c);
        boolean fp = FxAnchor.firstPerson(e);
        paper(c, e, fire, fp);
        fly(c, e, s, fire, text, fp, grand);
        c.after(SLAM, () -> slam(c, e, s, fire, rank, fp));
        for (int i = 0; i < (rank >= 4 ? 3 : rank >= 2 ? 2 : 1); i++) band(c, e, s, fire, i, grand);
        if (rank == 5) zodiac(c, e, fire);
    }

    /** 紙から上がる系統色の火と、焼けて舞う紙片 */
    private static void paper(FxContext c, Entity e, FxRamp fire, boolean fp) {
        AbstractClientPlayer who = e instanceof AbstractClientPlayer a ? a : null;
        FxStyle tongue = ItemBrush.flame(fire, 1.2F, 0.6F, 0.09F).edge(0.08F, 0).soft(0).front().heat(1.1F);
        FxPose p = new FxPose();
        FxAnchor sheet = (pp, o) -> {
            OpenScroll.Spot q = who == null ? null : OpenScroll.spot(who, pp, 0, 1, 0.6F);
            if (q != null) o.set(q.view(), q.pos().x, q.pos().y, q.pos().z);
            else if (fp) o.set(true, 0, -0.32, -0.75);
            else {
                Vec3 v = e.getPosition(pp).add(0, e.getBbHeight() * 0.72, 0).add(Vec3.directionFromRotation(0, e.getYRot()).scale(0.5));
                o.set(false, v.x, v.y, v.z);
            }
            return true;
        };
        float k = fp ? 0.42F : 1F;
        c.draw(15, (d, t, age) -> {
            if (!sheet.resolve(d.partial(), p)) return;
            FxDraw o = d.anchor(p);
            Vec3 at = p.pos(), right = o.right();
            float rise = CoreCurve.out(age / 4F), out = CoreCurve.smooth((age - 7) / 8F);
            for (int i = 0; i < 9; i++) {
                float u = (i - 4) / 4F, h = (0.52F - 0.24F * u * u) * k * rise * (0.75F + 0.35F * Mth.sin(age * 0.9F + i * 2.1F)), w = 0.15F * k;
                Vec3 root = at.add(right.scale(u * 0.36F * k * (1 - 0.4F * out))).add(0, -0.10 * k, 0);
                float z = 0.01F * i * k, lean = 0.09F * k * Mth.sin(age * 0.7F + i * 1.3F);
                o.at(root).faceCamera().cloth(tongue.erode(out), 3, 6, (a, v, q) -> {
                    float body = (float) Math.sin(Math.PI * Math.min(1, 0.25 + v * 0.75)) * (1 - 0.35F * v);
                    q.set((a - 0.5F) * 2 * w * body + lean * v * v, h * v, z);
                    q.heat = 1.15F - 0.65F * v;
                    q.erode = 0.55F * v * v;
                });
            }
            o.light(at, fp ? 2.5F : 6, fire.at(0.6F), 1.8F * rise * (1 - out));
        });
        FxEmitter bits = ItemBrush.scraps(c, 0.030F * (fp ? 0.6F : 1), 0.075F * (fp ? 0.6F : 1)).at(sheet).box(0.32F * k, 0.05F * k, 0.05F * k).upward(50).speed(0.03F * k, 0.13F * k);
        if (fp) bits.gravity(0.002F);
        bits.burst(fp ? 10 : 18);
        c.emit("fire_ember").ramp(fire).glow(0.7F).bloom(0.6F).at(sheet).box(0.32F * k, 0.05F * k, 0.05F * k).upward(35).speed(0.02F * k, 0.09F * k).gravity(-0.002F * k).turbulence(0.01F * k, 1.2F).life(14, 30).size(0.018F * k + 0.004F, 0.042F * k + 0.004F).rate(2.2F, 8);
        if (!fp) c.emit("smoke_steam").ramp(ItemBrush.KEMURI).matte().at(sheet).sphere(0.2F).upward(20).speed(0.02F, 0.05F).life(20, 32).size(0.12F, 0.24F).sizeCurve(Curve.of(0, 0.5F, 1, 1.5F)).alpha(0.45F, Curve.PUFF).after(5).burst(4);
    }

    /** 一人称と三人称で共通の「読み手から見た座標」。x=右 y=上 z=前。三人称の原点は足元 */
    private static void place(FxPose p, Entity e, float partial, boolean fp, double x, double y, double z) {
        if (fp) {
            p.set(true, x, y, -z);
            return;
        }
        Vec3 v = e.getPosition(partial);
        float yaw = (e instanceof LivingEntity l ? Mth.rotLerp(partial, l.yBodyRotO, l.yBodyRot) : e.getViewYRot(partial)) * Mth.DEG_TO_RAD;
        double fx = -Mth.sin(yaw), fz = Mth.cos(yaw);
        p.set(false, v.x - fz * x + fx * z, v.y + y, v.z + fx * x + fz * z);
    }

    /** 字が紙を離れ、まわりを一巡りして胸へ飛び込む。紋も紙から浮き上がって後を追う */
    private static void fly(FxContext c, Entity e, School s, FxRamp fire, char[] text, boolean fp, float grand) {
        int n = text.length;
        FxStyle ink = FxStyle.sprite("glyph").ramp(ItemBrush.SUMI).glow(0).bloom(0).soft(0).front(), lit = FxStyle.sprite("glyph").ramp(fire).glow(0.45F).bloom(0.9F).soft(0).front().bias(0.02F);
        FxStyle tail = FxStyle.strip().ramp(fire).heat(0.85F).glow(0.45F).bloom(0.6F).soft(0).front(), under = FxStyle.strip().ramp(fire).heat(0.22F).glow(0).bloom(0).soft(0).front();
        FxStyle mon = ItemBrush.mon(s, fire).glow(0.35F).bloom(0.7F).soft(0).front().bias(0.06F), shade = ItemBrush.mon(s, ItemBrush.SUMI).glow(0).bloom(0).soft(0).front();
        FxPose p = new FxPose();
        FxPath path = new FxPath(), wide = new FxPath();
        float big = fp ? 0.075F : 0.17F;
        c.draw(SLAM + 2, (d, t, age) -> {
            for (int i = 0; i < n; i++) {
                float end = SLAM - 1.5F + 1.5F * i / Math.max(1, n - 1), k = Mth.clamp(age / end, 0, 1);
                if (k >= 1) continue;
                path.clear();
                wide.clear();
                FxDraw o = null;
                for (int j = 7; j >= 0; j--) {
                    letter(p, e, d.partial(), fp, i, n, Math.max(0, k - j * 0.030F), grand);
                    float w = (fp ? 0.013F : 0.034F) * (1 - j / 7F) * Math.min(1, k * 5);
                    path.add(p.x, p.y, p.z, w, 1);
                    wide.add(p.x, p.y, p.z, w * 2.4F, 0.8F);
                }
                p.rot.identity();
                o = d.anchor(p);
                o.ribbon(under, wide);
                o.ribbon(tail, path);
                int f = Math.max(0, FxGlyph.ORDER.indexOf(text[i]));
                float size = big * (0.8F + 0.9F * (float) Math.sin(Math.PI * Math.min(1, k * 1.15))) * (1 - 0.6F * CoreCurve.smooth((k - 0.82F) / 0.18F)), tilt = 14 * Mth.sin(age * 0.5F + i * 2);
                Vec3 at = p.pos();
                o.billboard(ink.frame(f).erode(0), at.add(o.right().scale(size * 0.07)).add(o.up().scale(-size * 0.07)), size * 1.06F, tilt);
                o.billboard(lit.frame(f).heat(0.85F + 0.45F * k), at, size, tilt);
            }
            // 紋: 紙の上に燃え出て、胸の前で一度止まり、打ち込まれる
            float up = CoreCurve.back(age / 5F), hit = CoreCurve.in((age - SLAM + 3.5F) / 3.5F);
            if (age < SLAM + 0.5F) {
                if (fp) place(p, e, d.partial(), true, 0, Mth.lerp(hit, -0.10, -0.46), Mth.lerp(hit, 1.05, 0.42));
                else place(p, e, d.partial(), false, 0, 1.50 - 0.25 * hit, 0.92 - 0.80 * hit);
                p.rot.identity();
                FxDraw o = d.anchor(p);
                float size = (fp ? 0.19F : 0.34F + 0.16F * grand) * up * (1 - 0.35F * hit), turn = (1 - CoreCurve.out(age / 6F)) * -110;
                o.billboard(shade.erode(1 - Math.min(1, age / 3F)), p.pos().add(o.up().scale(-size * 0.05)), size * 1.06F, turn);
                o.billboard(mon.heat(0.75F + 0.8F * hit).erode(1 - Math.min(1, age / 3F)), p.pos(), size, turn);
            }
        });
    }

    /** 字 i の道筋。k=0 紙の上 → 横へ飛び出し、読み手を巡り → k=1 胸 */
    private static void letter(FxPose p, Entity e, float partial, boolean fp, int i, int n, float k, float grand) {
        float side = i % 2 == 0 ? 1 : -1, u = column(i, n), q = CoreCurve.smooth(k), wrap = (float) Math.sin(Math.PI * q);
        if (fp) {
            // 視界の縁を巡り、真ん中は空ける
            double a = Math.toRadians(-90 + side * (30 + 230 * q) + i * 24);
            double x = Mth.lerp(wrap, u * 0.30 * (1 - q), Math.cos(a) * 0.78), y = Mth.lerp(wrap, -0.24 - 0.24 * q, Math.sin(a) * 0.40 + 0.02);
            place(p, e, partial, true, x, y, 0.82 + 0.25 * wrap - 0.42 * q * q);
            return;
        }
        double a = side * (0.25 + 5.6 * q) + u * 0.5, r = 0.50 + (0.62 + 0.35 * grand) * wrap - 0.42 * q * q;
        place(p, e, partial, false, Math.sin(a) * r + u * 0.30 * (1 - q), 1.32 + 0.62 * wrap * Math.sin(q * 5 + i * 1.7) + 0.15 * wrap, Math.cos(a) * r);
    }

    /** 足元から巻き上がる系統の帯 */
    private static void band(FxContext c, Entity e, School s, FxRamp fire, int i, float grand) {
        FxStyle st = tile(s, fire).edge(0.10F, 0.20F).soft(0.3F);
        float turn = i * 360F / 3 + c.rand(0, 40), h = 1.5F + 1.6F * grand, r0 = 0.95F + 0.5F * grand;
        int life = SLAM + 16;
        // 一人称では帯を腰より下に留めて、前を塞がない
        boolean low = FxAnchor.firstPerson(e);
        c.draw(3 + i * 2, life, (d, t, age) -> {
            float head = 1.35F * CoreCurve.out(age / (SLAM + 2F)), gone = CoreCurve.smooth((age - SLAM) / 14F);
            d.at(e.getPosition(d.partial())).rotY(turn + age * 9).cloth(st.erode(gone), 26, 3, (u, v, o) -> {
                float k = u * 1.15F, a = k * 4.9F, r = r0 * (1 - 0.35F * k) + 0.10F * v + 0.25F * gone, w = (0.16F + 0.14F * grand) * (float) Math.sin(Math.PI * Math.min(1, u * 0.97F + 0.03F));
                o.set(Mth.sin(a) * r, 0.06F + (low ? 0.55F * k * k : h * k * k * 0.9F) + (v - 0.5F) * 2 * w, Mth.cos(a) * r);
                o.heat = 0.42F + 0.55F * u - 0.25F * Math.abs(v - 0.5F);
                o.erode = Mth.clamp((u - head) * 5 + 0.2F, 0, 1);
            });
        });
    }

    private static FxStyle tile(School s, FxRamp fire) {
        FxStyle st = switch (s) {
            case FUTON, TAIJUTSU, KENJUTSU, NINPO -> FxStyle.tile("wind", "noise").uvA(1.6F, 1).scrollA(-0.05F, 0);
            case SUITON -> FxStyle.tile("water", "foam").uvA(2.2F, 1).scrollA(-0.05F, 0).uvB(3, 1).scrollB(-0.07F, 0);
            case HYOTON -> FxStyle.tile("noise", "crack").uvA(1.6F, 1).scrollA(-0.02F, 0).uvB(2, 1);
            case DOTON, SATON, KUCHIYOSE -> FxStyle.tile("smoke", "noise").uvA(1.8F, 1).scrollA(-0.04F, 0);
            case EITON -> FxStyle.tile("smoke", "flow").uvA(1.4F, 1).scrollA(-0.03F, 0).uvB(2, 1).scrollB(-0.05F, 0);
            case RAITON -> FxStyle.tile("crack", "flow").uvA(2.4F, 1).scrollA(-0.09F, 0).uvB(2, 1);
            case MOKUTON, FUUIN, DOUJUTSU -> FxStyle.tile("flow", "noise").uvA(1.8F, 1).scrollA(-0.04F, 0);
            default -> FxStyle.tile("flame", "noise").uvA(1.6F, 1).scrollA(-0.06F, 0);
        };
        return st.warp(0.3F).calm(0.55F).ramp(fire).glow(0.15F).bloom(0.35F).edgeSoft(0.12F).heat(1.05F);
    }

    // ------------------------------------------------------------ 打ち込まれた瞬間

    private static void slam(FxContext c, Entity e, School s, FxRamp fire, int rank, boolean fp) {
        float grand = rank / 5F, big = 0.95F + 1.15F * grand;
        Vec3 at = e.position();
        double g = Targets.groundY(c.level, at.x, at.y + 0.2, at.z, 0, 3);
        Vec3 foot = new Vec3(at.x, Double.isNaN(g) ? at.y : g, at.z), chest = at.add(0, e.getBbHeight() * 0.72, 0);
        FxContext o = c.with(chest, Vec3.directionFromRotation(0, e.getYRot()), 1);
        FxPose p = new FxPose();
        // 胸の焼き紋と、輪になって走る筆の円
        FxStyle ring = FxStyle.brushRing(0.88F, 0.06F).ramp(fire).heat(0.7F).glow(0.3F).bloom(0.6F).soft(0).front(), core = FxStyle.glow().ramp(fire).heat(1.1F).bloom(0.8F).soft(0).front();
        FxStyle star = FxStyle.sprite("blast_spike").ramp(fire).glow(0.4F).bloom(0.7F).soft(0).front();
        c.draw(12, (d, t, age) -> {
            if (fp) p.set(true, 0, -0.50, -0.62);
            else place(p, e, d.partial(), false, 0, 1.28, 0.16);
            p.rot.identity();
            FxDraw q = d.anchor(p);
            float k = CoreCurve.out(t), z = fp ? 0.40F : 1F;
            q.billboard(core.alpha(0.7F * (1 - t)), p.pos(), (0.45F + 0.5F * grand) * z * (0.6F + 0.7F * k), 0);
            if (age < 7) q.billboard(star.frameAt(0.02F + age / 20F), p.pos(), (0.62F + 0.4F * grand) * z, 20);
            q.billboard(ring.brush(1, 0.1F).erode(CoreCurve.smooth(t * 1.5F - 0.1F)), p.pos(), (0.5F + (1.0F + 0.8F * grand) * k) * z, 40);
        });
        // 光背: 背に開く系統の紋
        FxStyle shade = ItemBrush.mon(s, ItemBrush.SUMI).glow(0).bloom(0).soft(0.2F), mon = ItemBrush.mon(s, fire).glow(0.18F).bloom(0.55F).soft(0.2F).bias(0.06F);
        FxStyle petals = ItemBrush.flame(fire, 1.0F, 0.6F, 0.05F).edge(0.08F, 0).heat(0.95F);
        int hold = 22 + rank * 5;
        // 白に近い系統の色は、地面を白く飛ばさないよう灯りを絞る
        float dim = 1.25F - 0.75F * ((s.main >> 16 & 255) + (s.main >> 8 & 255) + (s.main & 255)) / 765F;
        c.draw(hold, (d, t, age) -> {
            float open = CoreCurve.back(age / 7F), gone = CoreCurve.smooth((age - hold + 13F) / 13F);
            place(p, e, d.partial(), false, 0, 1.42 + 0.18 * grand, -0.55);
            Vec3 face = Vec3.directionFromRotation(0, Mth.rotLerp(d.partial(), e.yRotO, e.getYRot()));
            float r = big * open;
            FxDraw q = d.at(p.pos()).face(e instanceof LivingEntity l ? Vec3.directionFromRotation(0, Mth.rotLerp(d.partial(), l.yBodyRotO, l.yBodyRot)) : face);
            // 紋を縁取る火炎の舌
            int n = 11 + rank * 2;
            q.push().rotX(90).rotY(age * 0.8F).petals(petals.erode(Math.max(gone, 0.05F)), n, r * 0.80F, r * (0.46F + 0.06F * Mth.sin(age * 0.6F)), r * 0.34F, 6, 18, 0.2F, 0.7F, 0.25F).pop();
            ItemBrush.plate(q.push().move(0, -0.02 * big, -0.03), shade.alpha(0.85F).erode(gone), r * 1.03F, r * 1.03F).pop();
            ItemBrush.plate(q, mon.heat(0.60F + 0.7F * (1 - CoreCurve.out(age / 9F)) + 0.05F * Mth.sin(age * 0.5F)).erode(gone), r, r);
            d.light(p.pos(), 5 + 5 * grand, fire.at(0.6F), (1.5F + 0.6F * grand) * dim * (1 - gone) * Math.min(1, age / 2F));
        });
        // 地に焼き付く紋と、走る輪
        o.decal(FxStyle.sprite("ink_blot").ramp(ItemBrush.SOOT).glow(0).bloom(0).lit(0.7F).alpha(0.75F).frameAt(0.9F), foot, big * 1.05F, c.rand(0, 360), 90 + rank * 12);
        FxStyle brand = ItemBrush.mon(s, fire).glow(0.08F).bloom(0.35F);
        c.draw(46 + rank * 8, (d, t, age) -> d.decal(brand.heat(0.82F - 0.54F * CoreCurve.smooth(t * 1.3F)).erode(CoreCurve.smooth(t * 1.5F - 0.5F)), foot, big * 1.15F * CoreCurve.back(age / 5F), 180 - e.getYRot(), 1.2F));
        FxStyle run = tile(s, fire).edge(0, 0.3F).soft(0.2F);
        var ground = o.ground(5);
        c.draw(13, (d, t, age) -> {
            float r = 0.6F + (2.2F + 2.2F * grand) * CoreCurve.out(t);
            d.groundRing(run.erode(0.1F + 0.9F * t), foot, Math.max(0.1F, r - 0.55F), r, 0.22F * (1 - t) + 0.05F, ground);
        });
        c.emit("dust_kick").ramp(o.dustRamp(foot)).matte().soft(0.5F).at(foot.add(0, 0.15, 0)).ring(0.6F, 0.3F).outward().speed(0.10F, 0.22F + 0.1F * grand).drag(0.88F).life(14, 26).size(0.22F, 0.42F).sizeCurve(Curve.of(0, 0.5F, 1, 1.4F)).alpha(0.7F, Curve.PUFF).burst(8 + rank * 2);
        motif(o, s, fire, foot, grand);
        ItemBrush.scraps(c, 0.035F, 0.08F).at(chest).sphere(0.4F).outward().speed(0.08F, 0.22F + 0.08F * grand).lift(0.10F).burst(8 + rank * 3);
        c.emit("fire_ember").ramp(fire).glow(0.7F).bloom(0.6F).at(foot.add(0, 0.2, 0)).ring(0.9F, 0.8F).upward(16).speed(0.04F, 0.13F).gravity(-0.002F).turbulence(0.01F, 0.8F).life(22, 48).size(0.02F, 0.05F).rate(1.2F + rank * 0.5F, 16 + rank * 3);
        if (rank >= 4) pillar(c, e, s, fire, rank == 5);
        if (rank >= 3) {
            c.draw(9, (d, t, age) -> d.warpRing(chest, 3.5F + grand, 0.1F + 0.85F * t, 0.12F, 0.5F * (1 - t)));
        }
        float near = FxScreen.near(at, 12);
        if (near > 0) FxScreen.shake((0.10F + 0.28F * grand) * near, 6 + rank);
        if (c.mine()) {
            FxScreen.vignette(FxRamp.mix(s.dark, s.main, 0.5F), 0.25F + 0.35F * grand, 6 + rank * 2, 16);
            if (rank == 5) FxScreen.impact(2, false);
            if (rank >= 4) FxScreen.radialBlur(0.35F, 7);
            FxScreen.flash(s.bright, 0.10F + 0.14F * grand, 5);
        }
    }

    /** A・S の巻物: 系統の柱が天へ抜ける */
    private static void pillar(FxContext c, Entity e, School s, FxRamp fire, boolean top) {
        FxStyle out = tile(s, fire).edge(0, 0.30F).soft(0.5F).heat(0.95F), in = ItemBrush.flame(fire, 2, 1.6F, 0.12F).heat(1.3F).edge(0, 0.35F).glow(0.25F);
        float h = top ? 11 : 6.5F, r = top ? 1.35F : 1.05F;
        Vec3 foot = e.position();
        c.draw(top ? 30 : 22, (d, t, age) -> {
            float up = CoreCurve.out(age / 5F), gone = CoreCurve.smooth((age - 7) / (top ? 23F : 15F));
            boolean fp = FxAnchor.firstPerson(e);
            // 根元と中ほどは空けて、立つ姿と視界を隠さない
            d.at(foot).rotY(age * 7).lathe(out.erode(gone), 20, 9, (u, v, o) -> {
                float swirl = 0.5F + 0.5F * Mth.sin(u * Mth.TWO_PI * 3 + v * 7);
                o.set(r * (1.35F - 0.45F * v) * (1 + 0.5F * gone), h * v * up, 1, 0.35F + 0.5F * swirl);
                o.erode = Mth.clamp((swirl < 0.45F ? 0.9F : 0.18F) + 0.7F * v * v + (fp ? 0.45F : 0) + 0.9F * open(h * v), 0, 1);
                o.du = v * 0.6F;
            });
            if (!fp) d.at(foot).rotY(-age * 11).lathe(in.erode(Math.min(1, gone * 1.2F)), 14, 8, (u, v, o) -> {
                float swirl = 0.5F + 0.5F * Mth.sin(u * Mth.TWO_PI * 2 - v * 9);
                o.set(r * (0.95F - 0.6F * v), h * 0.86F * v * up, 1, 0.9F - 0.5F * v);
                o.erode = Mth.clamp((swirl < 0.62F ? 1.0F : 0.2F) + 0.6F * v * v + 1.2F * open(h * v), 0, 1);
            });
            d.light(foot.add(0, 3, 0), top ? 12 : 9, fire.at(0.5F), 1.3F * (1 - gone));
        });
    }

    /** 高さ y に立つ人の姿があるか 0..1。そこは柱を割って見せる */
    private static float open(float y) {
        return Mth.clamp((y - 0.25F) / 0.35F, 0, 1) * Mth.clamp((2.7F - y) / 0.8F, 0, 1);
    }

    /** S の巻物: 足元に十二支の字が時計回りに灯る */
    private static void zodiac(FxContext c, Entity e, FxRamp fire) {
        FxStyle ink = FxStyle.sprite("glyph").ramp(ItemBrush.SUMI).glow(0).bloom(0), lit = FxStyle.sprite("glyph").ramp(fire).glow(0.10F).bloom(0.5F);
        FxStyle circle = FxStyle.brushRing(0.90F, 0.045F).ramp(fire).heat(0.6F).glow(0.1F).bloom(0.4F), inner = FxStyle.brushRing(0.66F, 0.03F).ramp(ItemBrush.SUMI).glow(0).bloom(0);
        Vec3 at = e.position();
        double g = Targets.groundY(c.level, at.x, at.y + 0.2, at.z, 0, 3);
        Vec3 foot = new Vec3(at.x, Double.isNaN(g) ? at.y : g, at.z);
        c.draw(66, (d, t, age) -> {
            float gone = CoreCurve.smooth((age - 46) / 20F), spin = age * 0.5F;
            d.decal(circle.brush(CoreCurve.out(age / 11F), 0.75F).erode(gone), foot, 3.75F, spin, 1.5F);
            d.decal(inner.brush(CoreCurve.out(age / 13F), 0.25F).alpha(0.8F).erode(gone), foot, 3.75F, -spin, 1.5F);
            for (int i = 0; i < 12; i++) {
                float k = (age - i * 0.85F) / 3F;
                if (k <= 0) continue;
                double a = Math.toRadians(i * 30 + spin);
                Vec3 q = foot.add(Math.sin(a) * 2.95, 0, -Math.cos(a) * 2.95);
                int f = FxGlyph.ORDER.indexOf(ZODIAC.charAt(i));
                float hit = Math.max(0, 1 - Math.abs(age - SLAM - 1) / 6F), size = 0.42F * CoreCurve.back(k);
                d.decal(ink.frame(f).alpha(0.9F).erode(gone), q, size * 1.08F, -i * 30 - spin, 1.5F);
                d.decal(lit.frame(f).heat(0.58F + 0.5F * Math.max(hit, 1 - Math.min(1, k * 0.5F))).erode(gone), q, size, -i * 30 - spin, 1.5F);
            }
        });
    }

    /** 系統ごとの名残。紋が打ち込まれた瞬間に四方へ散る */
    private static void motif(FxContext c, School s, FxRamp fire, Vec3 foot, float grand) {
        int n = 8 + Math.round(10 * grand);
        float v = 0.12F + 0.10F * grand;
        Vec3 mid = foot.add(0, 1.0, 0);
        switch (s) {
            case KATON, YOTON -> {
                c.emit(s == School.KATON ? "fire_tongue" : "lava_blob").ramp(fire).glow(0.2F).bloom(0.4F).at(foot.add(0, 0.25, 0)).ring(0.9F, 0.4F).outward().speed(v * 0.6F, v * 1.4F).lift(0.09F).gravity(s == School.KATON ? -0.002F : 0.018F).drag(0.92F).life(16, 30).size(0.12F, 0.26F).sizeCurve(Curve.SHRINK).burst(n);
            }
            case RAITON -> {
                FxStyle bolt = FxStyle.strip().ramp(fire).heat(1.2F).bloom(0.8F).soft(0), edge = FxStyle.strip().ramp(fire).heat(0.35F).glow(0).bloom(0).soft(0);
                boolean near = FxAnchor.firstPerson(c.entity());
                int k = 5 + Math.round(4 * grand), seed = c.random.nextInt(9999);
                c.draw(12, (d, t, age) -> {
                    int beat = (int) (age / 2);
                    for (int i = 0; i < k; i++) {
                        if ((i + beat) % 3 == 0) continue;
                        double a = i * Mth.TWO_PI / k + 0.3;
                        float r = 1.5F + 1.4F * grand;
                        Vec3 to = foot.add(Math.cos(a) * r, 0.06, Math.sin(a) * r);
                        // 一人称では目の前を塞がないよう、足元の外側から走らせる
                        Vec3 from = near ? foot.add(Math.cos(a) * 1.0, 0.1, Math.sin(a) * 1.0) : mid;
                        d.bolt(edge, from, to, 0.07F * (1 - t), 0.35F, 0, seed + i * 31 + beat);
                        d.bolt(bolt, from, to, 0.026F * (1 - t), 0.35F, 1, seed + i * 31 + beat);
                    }
                });
                ItemBrush.sparks(c, fire).at(mid).outward().speed(0.12F, 0.36F).burst(n + 6);
            }
            case DOTON -> {
                c.debris(foot, new Vec3(0, 1, 0), 62, 0.32F + 0.2F * grand, n, 0.14F);
                c.decal(FxStyle.sprite("rock_crack_2").ramp(ItemBrush.SOOT).glow(0).bloom(0).frameAt(0.95F), foot, 1.4F + grand, c.rand(0, 360), 90);
            }
            case SUITON -> {
                c.emit("water_droplet").ramp(FxRamp.WATER).glow(0.1F).at(foot.add(0, 0.2, 0)).ring(0.9F, 0.3F).outward().speed(v * 0.5F, v).lift(0.22F).gravity(0.022F).life(18, 30).size(0.04F, 0.09F).burst(n * 2);
                c.draw(18, (d, t, age) -> d.at(foot).rotY(20).billboard(WATER.frameAt(t), foot.add(0, 0.75 + 0.3 * grand, 0), 1.3F + 0.8F * grand, 0));
            }
            case HYOTON -> {
                FxStyle ice = FxStyle.tile("noise", "crack").uvA(0.7F, 0.9F).ramp(FxRamp.FROST).glow(0.05F).bloom(0.2F).calm(0.4F).lit(0.4F).solid(true);
                int k = 9 + Math.round(5 * grand);
                c.draw(40, (d, t, age) -> {
                    for (int i = 0; i < k; i++) {
                        float h = Mth.frac(i * 0.618F), up = CoreCurve.back((age - h * 3) / 4F), gone = CoreCurve.smooth((age - 26 - h * 6) / 9F);
                        if (up <= 0) continue;
                        d.at(foot).rotY(i * 360F / k).move(0, -0.08, 1.25 + 0.7 * grand + 0.2 * h).rotX(24 + 14 * h).spike(ice.heat(0.9F).erode(gone), 0.10F + 0.05F * h, (0.45F + 0.5F * h) * up, 5, 0, 0);
                    }
                });
                c.emit("ice_snowflake").ramp(FxRamp.FROST).glow(0.3F).at(mid).sphere(0.8F).outward().speed(0.02F, v * 0.7F).drag(0.92F).gravity(0.003F).turbulence(0.008F, 1).life(26, 48).size(0.05F, 0.11F).spin(-4, 4).burst(n + 4);
            }
            case FUTON -> blown(c, new String[] {"wind_leaf", "leaf_1"}, fire, mid, n, v);
            case MOKUTON -> blown(c, new String[] {"leaf_2", "leaf_3"}, fire, mid, n + 4, v);
            case NINPO -> blown(c, new String[] {"leaf_4", "paper_crane"}, FxRamp.GREY, mid, n, v);
            case DOUJUTSU -> blown(c, new String[] {"petal_1", "petal_2"}, fire, mid, n + 4, v);
            case KUCHIYOSE -> {
                c.emit("smoke_poof").ramp(ItemBrush.KEMURI).matte().soft(0.8F).at(foot.add(0, 0.4, 0)).ring(1.0F, 0.4F).outward().speed(0.05F, 0.13F).drag(0.88F).life(18, 30).size(0.45F, 0.75F).rotation(-40, 40).burst(9);
                blown(c, new String[] {"feather"}, fire, mid, n / 2 + 3, v);
            }
            case EITON -> c.emit("shadow_flame").ramp(fire).glow(0).bloom(0.1F).at(foot.add(0, 0.25, 0)).ring(1.2F + 0.6F * grand, 0.5F).upward(12).speed(0.02F, 0.07F).life(22, 40).size(0.22F, 0.42F).sizeCurve(Curve.SHRINK).burst(n);
            case SATON -> {
                c.emit("sand_swirl").ramp(fire).matte().soft(0.4F).at(foot.add(0, 0.3, 0)).ring(1.0F, 0.4F).tangent().speed(0.05F, 0.14F).orbit(6).life(18, 32).size(0.35F, 0.65F).alpha(0.7F, Curve.PUFF).burst(7);
                c.emit("sand_grain").ramp(fire).matte().at(foot.add(0, 0.3, 0)).ring(0.9F, 0.4F).outward().speed(v * 0.5F, v).lift(0.12F).gravity(0.014F).life(20, 34).size(0.02F, 0.045F).burst(n * 2);
            }
            case FUUIN -> c.emit("talisman").ramp(FxRamp.GREY).matte().at(mid).ring(0.7F, 0.2F).outward().speed(0.10F, 0.20F).lift(0.05F).drag(0.88F).orbit(5).tumble().life(34, 52).size(0.13F, 0.17F).erode(Curve.of(0, 0, 0.7F, 0, 1, 1)).burst(6 + Math.round(6 * grand));
            case TAIJUTSU, KENJUTSU -> {
                FxStyle wave = FxStyle.tile("wind", "noise").uvA(3, 1).scrollA(0.02F, 0.05F).ramp(fire).glow(0.15F).bloom(0.3F).edge(0, 0.3F).calm(0.5F);
                c.draw(12, (d, t, age) -> d.at(foot.add(0, 0.05, 0)).wave(wave.erode(t), 0.6F + (2.2F + grand) * CoreCurve.out(t), 0.5F, 0.8F * (1 - t)));
                ItemBrush.sparks(c, fire).at(mid).outward().speed(0.14F, 0.34F).burst(n);
            }
        }
    }

    private static final FxStyle WATER = FxStyle.sprite("water_crown").ramp(FxRamp.WATER).glow(0.1F).bloom(0.3F).soft(0.4F);

    private static void blown(FxContext c, String[] sprites, FxRamp r, Vec3 mid, int n, float v) {
        for (String s : sprites) {
            FxEmitter e = c.emit(s).ramp(r).matte().at(mid).ring(0.7F, 0.4F).outward().speed(v * 0.5F, v * 1.2F).lift(0.08F).orbit(5).drag(0.93F).gravity(0.006F).turbulence(0.014F, 0.7F).tumble().slide().life(34, 60).size(0.06F, 0.11F).erode(Curve.of(0, 0, 0.7F, 0, 1, 1));
            e.burst(Math.max(4, n / sprites.length + 1));
        }
    }
}
