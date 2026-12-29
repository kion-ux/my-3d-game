package dev.kiso.ninkai.client.keshin;

import dev.kiso.ninkai.client.fx.FxContext;
import dev.kiso.ninkai.client.fx.FxDraw;
import dev.kiso.ninkai.client.fx.FxEmitter;
import dev.kiso.ninkai.client.fx.FxRamp;
import dev.kiso.ninkai.client.fx.FxScreen;
import dev.kiso.ninkai.client.fx.FxStyle;
import dev.kiso.ninkai.client.camera.CutList;
import dev.kiso.ninkai.client.fx.stage.Kage;
import dev.kiso.ninkai.client.fx.stage.Sakuga;
import dev.kiso.ninkai.client.fx.stage.SkyTone;
import dev.kiso.ninkai.client.fx.stage.Stage;
import dev.kiso.ninkai.client.jutsu.CoreCurve;
import dev.kiso.ninkai.keshin.Furi;
import dev.kiso.ninkai.keshin.KeshinLogic;
import dev.kiso.ninkai.sound.NkSounds;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

/** 一柱ごとの手ざわり: 持ち物・裾の下の力・舞の当たり・舞納めの絵。踊り手（{@link Odori}）が一つずつ持つ */
abstract class Hashira {
    static final Vec3 UP = new Vec3(0, 1, 0);

    /** 仕立ての違い。胴の太さ・袖の垂れ・袖の幅・裳の長さ・布の重さ・裾の広がり・背の結びの大きさ */
    record Shitate(float wide, float drop, float cuff, float train, float heavy, float hem, float bow) {}

    static final Shitate PLAIN = new Shitate(1, 1, 1, 1, 1, 1, 1);
    final Odori o;
    final FxRamp ramp, deep;
    final String tile;
    /** 照らす色、名乗りの版木の墨と地、切り替えの紙の色 */
    int lamp = 0xFF8A34, ink = 0x1A0508, paper = 0xFFB45A;
    protected final FxStyle hemFront, hemBack;

    Hashira(Odori o, FxRamp ramp, FxRamp deep, String tile) {
        this.o = o;
        this.ramp = ramp;
        this.deep = deep;
        this.tile = tile;
        hemFront = paint(false, 7, 1, 0.012F).uvA(7, 1.1F).scrollA(0.006F, 0.050F).uvB(5, 1.6F).scrollB(-0.004F, 0.075F).edge(0, 0.30F);
        hemBack = paint(true, 5, 1, 0.010F).uvA(5, 0.9F).scrollA(-0.005F, 0.036F).uvB(4, 1.3F).scrollB(0.006F, 0.055F).edge(0, 0.34F).glow(0.05F);
    }

    static Hashira of(Odori o) {
        return switch (o.kind) {
            case CHIHAYA -> new Kaze(o);
            case MIO -> new Shigure(o);
            case TOONARI -> new Enrai(o);
            case IWATO -> new Iwa(o);
            case HOKUSHIN -> new Yoru(o);
            default -> new Hi(o);
        };
    }

    /** 塗りの模様。模様は根元から先へ流れる */
    final FxStyle paint(boolean dark, float u, float v, float speed) {
        return FxStyle.tile(tile, "noise").uvA(u, v).scrollA(speed, 0.003F).uvB(u * 1.4F, v + 1).scrollB(speed * 1.5F, -0.005F).warp(0.45F).calm(0.45F).ramp(dark ? deep : ramp).glow(dark ? 0.04F : 0.12F).bloom(dark ? 0.15F : 0.35F).edgeSoft(0.08F);
    }

    final FxContext at(Vec3 pos, Vec3 dir) {
        return DancerFx.at(o, pos, dir);
    }

    final Vec3 forward() {
        return Vec3.directionFromRotation(0, o.yaw());
    }

    final LivingEntity who() {
        return o.who;
    }

    final void sound(String id, float volume, float pitch) {
        NkSounds.play(o.who, "keshin." + o.kind.id + "." + id, volume, pitch);
    }

    final void sound(Vec3 at, String id, float volume, float pitch) {
        NkSounds.play(o.who.level(), at, "keshin." + o.kind.id + "." + id, volume, pitch);
    }

    abstract SkyTone sky();

    /** この柱の力のかけら（火の粉・木の葉・しぶき・火花・小石）。向きと数は呼ぶ側で足す */
    abstract FxEmitter mote(FxContext c);

    /** 持ち物の、毎tickの揺れ */
    void tick() {}

    /** 持ち物を描く。f は道具の絵を貼る筆 */
    abstract void props(Nui.Fude f, float partial, float ox, float oy, float oz);

    /** 立っている間ずっと漏れる物 */
    abstract void living(int age);

    /** 舞の始まり。当たりの絵もここから時を合わせて出す */
    void act(Furi f) {
        FxContext c = at(o.rootAt(1), UP);
        switch (f) {
            case NAGI, KAESHI -> {
                sound("furi", 1.2F, f == Furi.NAGI ? 1F : 1.08F);
                c.after(f.hit - 1, () -> sweep(f == Furi.NAGI ? 1 : -1));
            }
            case OTOSHI -> {
                sound("tame", 1.1F, 1F);
                c.after(f.hit, this::slam);
            }
            case SUSO -> NkSounds.play(o.who, "keshin.suso", 1.0F, 1F);
            case SODE -> NkSounds.play(o.who, "keshin.sode", 0.9F, 1F);
            case HAJIKI -> sound("uke", 1.2F, 1F);
            default -> { }
        }
    }

    /** 薙ぎの当たり。side=1 は右から左 */
    abstract void sweep(int side);

    abstract void slam();

    /** 顕現の足拍子 */
    void stamp() {
        DancerFx.stamp(this);
    }

    abstract void fall();

    /** 盾が受けた: 面を走る波紋と、弾かれたかけら */
    void shield(FxContext c) {
        Vec3 at = c.pos, n = c.dir;
        float hard = 0.5F + 0.5F * Mth.clamp(c.param(1, 5) / 12F, 0, 1);
        FxStyle wave = paint(false, 7, 1, 0).scrollA(0, 0.08F).edge(0.05F, 0.35F).glow(0.25F).bloom(0.6F);
        c.draw(11, (d, t, age) -> {
            for (int i = 0; i < 2; i++) {
                float g = CoreCurve.out(Mth.clamp(t * 1.3F - 0.22F * i, 0, 1)), r = (0.4F + 2.9F * g) * hard + 0.2F;
                d.at(at).face(n).rotX(90).ring(wave.erode(0.1F + 0.9F * CoreCurve.smooth(t)), Math.max(0, r - 0.55F), r);
            }
        });
        c.draw(7, (d, t, age) -> d.warpRing(at, 3.4F * hard, CoreCurve.out(t) * 0.9F, 0.2F, 0.5F * (1 - t)));
        c.emit("spark").ramp(FxRamp.SPARK).at(at).sphere(0.4F).dir(n, 62).speed(0.35F, 1.0F).gravity(0.03F).drag(0.93F).life(8, 20).size(0.03F, 0.07F).streak(2.0F).burst((int) (34 * hard));
        mote(c).at(at).sphere(0.7F).dir(n, 70).speed(0.1F, 0.5F).turbulence(0.03F, 0.5F).drag(0.92F).life(14, 34).burst((int) (24 * hard));
        c.light(8, lamp, 2.4F * hard, 7);
        if (c.mine()) FxScreen.shake(0.25F * hard, 5);
    }

    /** 裾の下・灯り・振りの跡 */
    void render(FxDraw d, float age, Vec3 r, float p, Hone now) {
        if (p > 0.02F && o.fallAge < 0) {
            Vec3 at = r.add(0, Math.max(0.12, o.floor() + 0.12), 0);
            float rad = 2.05F * (1 + 0.8F * Math.max(0, now.flare));
            under(d, at, rad, now.flare, age, p);
            d.light(r.add(0, 1.2, 0), 9, lamp, 0.75F * p);
            d.light(r.add(0, 7.2, 0), 10, lamp, 0.55F * p);
        }
        trails(d, age, r, now);
    }

    /** 裾の下で衣を支えている力 */
    void under(FxDraw d, Vec3 at, float rad, float flare, float age, float p) {
        Honoo.hem(d, hemBack, at, rad * 0.92F, 2.0F + flare, age, p);
        Honoo.hem(d, hemFront, at, rad * 0.74F, 1.5F + flare, age + 40, p);
    }

    void trails(FxDraw d, float age, Vec3 r, Hone now) {}

    /** 舞納め */
    abstract void osame(FxContext c);

    // ---- 舞納めの舞台

    static final int HIT = KeshinLogic.MAI_HIT;

    /** 空の色・静けさ・止め・影絵・版画。当たりは {@link #HIT}。本人の画面なら true（カットを組んでよい） */
    final boolean stage(FxContext c, SkyTone sky, Kage kage, String hit) {
        Vec3 at = c.target, dir = c.dir;
        FxContext a = at(at, dir);
        sound("osame", 1.5F, 1F);
        a.after(HIT, () -> sound(at.add(0, 3, 0), hit, 2.0F, 1F));
        Stage.sky(at, 120, sky, 12, HIT + 8, 30).glowAt(() -> at.add(dir.scale(50)).add(0, 20, 0));
        if (!c.mine()) return false;
        Stage.quiet(KeshinLogic.MAI_TICKS);
        a.after(HIT - 4, () -> Stage.hush(4));
        a.after(HIT - 1, () -> Sakuga.hold(2, 0.03F));
        a.after(HIT + 1, () -> Stage.kage(kage, () -> at.add(0, 4, 0)));
        a.after(HIT + 5, () -> Sakuga.look(Sakuga.Look.HANGA, 1, 7, 6, ink, paper));
        return true;
    }

    /** 落ちる衣を見上げる、最後のカット */
    final CutList farewell(CutList l, Sakuga.Wipe wipe) {
        l.cut(20).from(l.me(3.4, 1.0, 8.6)).to(l.me(2.6, 0.8, 9.8)).look(l.me(-2.8, 5.6, -1.2)).lookTo(l.me(-2.8, 3.6, -1.2)).fov(0.06F, 0.10F).roll(-3, 0).wipe(wipe, 7, paper);
        return l.out(12);
    }

    /** 舞い手から見た的のまわりの点。right は右、back は手前 */
    static Vec3 rel(Vec3 at, Vec3 dir, double right, double up, double fwd) {
        return at.add(-dir.z * right + dir.x * fwd, up, dir.x * right + dir.z * fwd);
    }

    // ---- 小道具

    /** 空の襟の口、袖口（世界） */
    final Vec3 collar() {
        Vector3f n = o.hone.neck;
        return o.rootAt(1).add(n.x, n.y - 0.1, n.z);
    }

    final Vec3 cuff(int s) {
        Vector3f q = new Vector3f();
        o.koromo.cuff(s, 0.5F, q);
        return o.rootAt(1).add(q.x, q.y, q.z);
    }
}
