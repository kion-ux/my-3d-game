package dev.kiso.ninkai.client.fx.people;

import dev.kiso.ninkai.client.camera.CutList;
import dev.kiso.ninkai.client.fx.Curve;
import dev.kiso.ninkai.client.fx.FxAnchor;
import dev.kiso.ninkai.client.fx.FxContext;
import dev.kiso.ninkai.client.fx.FxGlyph;
import dev.kiso.ninkai.client.fx.FxPath;
import dev.kiso.ninkai.client.fx.FxRamp;
import dev.kiso.ninkai.client.fx.FxPose;
import dev.kiso.ninkai.client.fx.FxRegistry;
import dev.kiso.ninkai.client.fx.FxScreen;
import dev.kiso.ninkai.client.fx.FxStyle;
import dev.kiso.ninkai.client.hud.NinkaiHud;
import dev.kiso.ninkai.entity.Shinobi;
import dev.kiso.ninkai.jutsu.JutsuRank;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/** 人型の敵の絵: 気配の字・最期・職能の見せ技 */
public final class PeopleFx {
    private static final FxRamp SUMI = FxRamp.stops(0F, 0x050406, 0.55F, 0x15121A, 0.85F, 0x332D38, 1F, 0x5A525E);
    private static final FxRamp KAMI = FxRamp.stops(0F, 0x6E6350, 0.4F, 0xBFB08C, 0.8F, 0xE8DDC0, 1F, 0xFFF9E6);
    private static final FxRamp SHU = FxRamp.stops(0F, 0x3A0A08, 0.4F, 0x9E2219, 0.8F, 0xD9442F, 1F, 0xFF9A78);
    private static final FxRamp SUNA = FxRamp.stops(0F, 0x5E4B30, 0.5F, 0x9C825A, 1F, 0xD8C49A);
    private static final FxRamp NAWA = FxRamp.stops(0F, 0x060507, 0.5F, 0x221D22, 0.85F, 0x4E444A, 1F, 0x857A78);
    private static final FxRamp KAZE = FxRamp.stops(0F, 0x4A4640, 0.5F, 0xB8AF9E, 1F, 0xFFF8E8);

    private PeopleFx() {}

    public static void register() {
        FxRegistry.register("people/utagai", PeopleFx::utagai);
        FxRegistry.register("people/mitsuketa", PeopleFx::mitsuketa);
        FxRegistry.register("people/nanori", PeopleFx::nanori);
        FxRegistry.register("people/yubibue", PeopleFx::yubibue);
        FxRegistry.register("people/chiri", PeopleFx::chiri);
        FxRegistry.register("people/kage", PeopleFx::kage);
        FxRegistry.register("people/shirushi", PeopleFx::shirushi);
        FxRegistry.register("people/nawa_mawasu", PeopleFx::nawaMawasu);
        FxRegistry.register("people/nawa", PeopleFx::nawa);
        FxRegistry.register("people/suna", PeopleFx::suna);
        FxRegistry.register("people/suna_me", PeopleFx::sunaMe);
        FxRegistry.register("people/oomawashi", PeopleFx::oomawashi);
        FxRegistry.register("people/toki", PeopleFx::toki);
    }

    private static Vec3 head(Entity e, float partial, double up) {
        return e.getPosition(partial).add(0, e.getBbHeight() + up, 0);
    }

    /** 頭上の字は、遠くても読める大きさに保つ */
    private static float far(Vec3 at) {
        return Mth.clamp((float) Minecraft.getInstance().gameRenderer.getMainCamera().getPosition().distanceTo(at) / 7F, 1F, 2.6F);
    }

    private static Vec3 hand(Entity e, float partial) {
        FxPose o = new FxPose();
        return FxAnchor.bone(e, "hand_r").resolve(partial, o) && !o.view ? o.pos() : e.getPosition(partial).add(0, e.getBbHeight() * 0.7, 0);
    }

    // ------------------------------------------------------------ 気配

    /** 頭の上に「疑」が、気づかれるにつれて書き上がっていく。書き終わった時が、見つかった時 */
    private static void utagai(FxContext c) {
        if (!(c.entity() instanceof Shinobi e)) return;
        FxStyle back = FxGlyph.style('疑', SUMI).glow(0).lit(0).bias(0.5F), ink = FxGlyph.style('疑', KAMI).glow(0.1F).lit(0).bias(0.55F);
        float[] shown = {0, 0};
        c.draw(900, (d, u0, age) -> {
            boolean on = e.isAlive() && !e.isInvisible() && (e.mood() == Shinobi.Mood.WARY || e.mood() == Shinobi.Mood.SEARCH);
            shown[0] = Mth.lerp(0.12F, shown[0], on ? 1 : 0);
            shown[1] = Mth.lerp(0.2F, shown[1], 0.25F + 0.75F * e.notice());
            if (!on && shown[0] < 0.03F && age > 5) return;
            Vec3 at = head(e, d.partial(), 0.58 + 0.03 * Mth.sin(age * 0.14F));
            float s = 0.25F * (0.8F + 0.2F * shown[0]) * far(at);
            at = at.add(0, s - 0.25, 0);
            d.billboard(back.alpha(0.55F * shown[0]), at, s * 1.1F, -4);
            d.billboard(FxGlyph.write(ink, shown[1]).alpha(shown[0]), at, s, -4);
        });
    }

    /** 朱の「見」が叩きつけられる */
    private static void mitsuketa(FxContext c) {
        if (!(c.entity() instanceof LivingEntity e)) return;
        FxStyle back = FxGlyph.style('見', SUMI).glow(0).lit(0).bias(0.6F), ink = FxGlyph.style('見', SHU).heat(1.15F).glow(0.15F).bloom(0.25F).lit(0).bias(0.7F);
        c.draw(24, (d, u0, age) -> {
            float in = Mth.clamp(age / 3F, 0, 1), out = Mth.clamp((age - 15) / 9F, 0, 1), s = 0.34F * (1 + 1.3F * (1 - in) * (1 - in)) * far(e.position());
            Vec3 at = head(e, d.partial(), 0.34 + 0.34F * far(e.position()));
            d.billboard(back.alpha(in).erode(out), at, s * 1.12F, 5);
            d.billboard(ink.alpha(in).erode(out), at, s, 5);
        });
        c.after(3, () -> c.emit("ink_blot").ramp(SHU).at(FxAnchor.body(e, 1.35F)).speed(0.04F, 0.1F).drag(0.85F).life(6, 12).size(0.02F, 0.05F).randomStart().burst(8));
    }

    /** 頭が名乗る。題字は、狙われた本人だけに */
    private static void nanori(FxContext c) {
        if (!(c.entity() instanceof Shinobi e)) return;
        if (c.targetEntity() == Minecraft.getInstance().player) NinkaiHud.areaTitle(e.personalName(), Component.translatable("people.ninkai.band." + e.faction(), e.shinobiLevel()), null, 0xFFC23A2C);
        if (c.targetEntity() == Minecraft.getInstance().player && c.param(0, 0) > 0.5F && Minecraft.getInstance().player != null) {
            // 足元から見上げて寄る一枚。三人称の時だけ流れ、いつでも抜けられる
            Vec3 f = Vec3.directionFromRotation(0, e.yBodyRot), r = new Vec3(-f.z, 0, f.x);
            float h = e.getBbHeight();
            CutList cuts = CutList.of(Minecraft.getInstance().player, JutsuRank.S);
            cuts.cut(20).from(() -> e.position().add(f.scale(2.5)).add(r.scale(0.9)).add(0, 0.5, 0)).to(() -> e.position().add(f.scale(2.0)).add(r.scale(0.55)).add(0, 0.7, 0)).look(() -> e.position().add(0, h * 0.78, 0)).fov(-0.05F, -0.12F).roll(-3, -1).free();
            cuts.gaze(1, 6, () -> e.getEyePosition(), 0.7F).gaze(16, 6, null, 0).out(6);
            cuts.play();
        }
        c.emit("dust_ring").ramp(c.dustRamp(c.pos)).matte().flat().at(e.position().add(0, 0.05, 0)).speed(0, 0).life(12, 14).size(1.1F).sizeCurve(Curve.POP).burst(1);
    }

    private static void yubibue(FxContext c) {
        if (!(c.entity() instanceof LivingEntity e)) return;
        FxStyle ring = FxStyle.brushRing(0.86F, 0.05F).ramp(KAMI).glow(0.2F).lit(0).bias(0.2F);
        for (int i = 0; i < 3; i++) {
            float turn = c.rand(0, 1);
            c.draw(i * 4, 13, (d, u0, age) -> {
                float k = age / 13F;
                d.billboard(ring.brush(1, turn).alpha(0.7F * (1 - k)).erode(k * 0.7F), head(e, d.partial(), -0.25), 0.25F + 1.5F * k, 0);
            });
        }
    }

    // ------------------------------------------------------------ 最期

    /** 墨の煙に解け、書かれていた紙がちぎれて舞う。骸も血も残さない */
    private static void chiri(FxContext c) {
        Entity e = c.entity();
        if (e == null) return;
        // 倒れた体の線に沿わせる
        c.emit("smoke_poof_b").ramp(SUMI).matte().body(e).upward(60).speed(0.01F, 0.05F).drag(0.9F).gravity(-0.002F).life(16, 28).size(0.2F, 0.42F).alpha(0.75F, Curve.HOLD_FADE).rotation(0, 360).burst(11);
        c.emit("ink_blot").ramp(SUMI).matte().body(e).upward(65).speed(0.05F, 0.18F).gravity(0.02F).drag(0.93F).life(12, 24).size(0.03F, 0.09F).randomStart().burst(20);
        c.emit("ink_trail").ramp(SUMI).matte().body(e).upward(35).speed(0.02F, 0.07F).gravity(-0.003F).turbulence(0.02F, 0.5F).drag(0.95F).life(18, 32).size(0.10F, 0.2F).rotation(0, 360).rate(7, 2);
        c.emit("item_scrap").ramp(KAMI).matte().body(e).upward(40).speed(0.07F, 0.17F).gravity(0.006F).drag(0.93F).turbulence(0.015F, 0.4F).tumble().pickFrame().life(34, 62).size(0.05F, 0.11F).burst(14);
        c.decal(FxStyle.sprite("ink_splash_" + (1 + c.random.nextInt(5))).ramp(SUMI).matte(), c.pos, 0.95F, c.rand(0, 360), 90);
    }

    // ------------------------------------------------------------ 影走り: 影渡り

    /** 足元に墨が広がって沈み、細い染みになって地を走る。params: 沈む tick, 走る tick */
    private static void kage(FxContext c) {
        int sink = (int) c.param(0, 8), run = (int) c.param(1, 26);
        Entity foe = c.targetEntity();
        FxStyle pool = FxStyle.sprite("ink_splash_3").ramp(SUMI).matte().lit(0), tail = FxStyle.sprite("ink_splash_5").ramp(SUMI).matte().lit(0);
        Vec3 from = c.pos;
        Vec3[] at = {from};
        float[] w = {0};
        c.draw(sink + 8, (d, u0, age) -> {
            float in = Mth.clamp(age / sink, 0, 1), out = Mth.clamp((age - sink) / 8F, 0, 1);
            d.decal(pool.erode(out), from, 0.25F + 0.95F * in, 40, 1.2F);
        });
        c.every(sink, i -> {
            if (i % 2 == 0) c.emit("ink_blot").ramp(SUMI).matte().at(from.add(0, 0.05, 0)).ring(0.6F, 0.2F).upward(20).speed(0.05F, 0.11F).gravity(0.02F).life(8, 14).size(0.03F, 0.07F).randomStart().burst(3);
        });
        c.every(sink + run, i -> {
            if (i < sink || foe == null) return;
            // 蛇行しながら背へ回り込む
            float k = (i - sink) / (float) run;
            Vec3 back = foe.position().add(Vec3.directionFromRotation(0, foe.getYRot()).scale(-1.7));
            Vec3 line = back.subtract(from), side = new Vec3(-line.z, 0, line.x).normalize();
            Vec3 p = from.add(line.scale(k)).add(side.scale(Mth.sin(k * Mth.PI) * 2.2 + Mth.sin(k * 14) * 0.35));
            HitResult h = c.level.clip(new ClipContext(p.add(0, 2, 0), p.add(0, -3, 0), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, foe));
            Vec3 g = h.getType() == HitResult.Type.BLOCK ? h.getLocation() : p;
            Vec3 v = g.subtract(at[0]);
            at[0] = g;
            w[0] = (float) (Mth.atan2(v.x, v.z) * Mth.RAD_TO_DEG);
            c.decal(tail.copy(), g, 0.42F, w[0] + c.rand(-20, 20), 9);
            c.emit("ink_blot").ramp(SUMI).matte().at(g.add(0, 0.04, 0)).upward(40).speed(0.03F, 0.08F).gravity(0.02F).life(7, 13).size(0.02F, 0.06F).randomStart().burst(2);
        });
        c.after(sink + run, () -> {
            c.emit("ink_drip").ramp(SUMI).matte().at(at[0].add(0, 0.1, 0)).upward(28).speed(0.14F, 0.3F).gravity(0.03F).drag(0.93F).life(10, 18).size(0.06F, 0.13F).burst(12);
            c.decal(pool.copy().erode(0), at[0], 1.0F, 10, 24);
        });
    }

    // ------------------------------------------------------------ 落ちる所の印

    /** 地面に朱の筆の輪。外から書き始め、書き終わる時に落ちてくる。scale=半径 params: tick */
    private static void shirushi(FxContext c) {
        int hit = Math.max(5, (int) c.param(0, 24));
        float r = c.scale, start = c.rand(0, 1);
        // 朱の筆の輪。外の輪は届く範囲、縮む輪は落ちてくる時。重なった時が当たる時
        FxStyle ring = FxStyle.brushRing(0.9F, r > 2 ? 0.045F : 0.10F).ramp(SHU).heat(0.75F).glow(0.05F).bloom(0).lit(0.35F).edgeSoft(0.06F), shut = FxStyle.brushRing(0.9F, r > 2 ? 0.03F : 0.07F).ramp(SHU).heat(0.55F).glow(0).bloom(0).lit(0.35F);
        c.draw(hit + 5, (d, u0, age) -> {
            float k = Mth.clamp(age / hit, 0, 1), out = Mth.clamp((age - hit) / 5F, 0, 1);
            d.decal(ring.brush(Math.min(1, age / 5F), start).erode(out), c.pos, r * 1.1F, 0, 1.6F);
            if (k < 1) d.decal(shut.brush(0.92F, start + age * 0.01F).erode(0.15F), c.pos, r * 1.1F * Mth.lerp(k * k, 1.55F, 1F), 0, 1.6F);
        });
    }

    // ------------------------------------------------------------ 組頭: 黒縄

    private static void nawaMawasu(FxContext c) {
        if (!(c.entity() instanceof LivingEntity e)) return;
        int wind = (int) c.param(0, 20);
        FxStyle rope = rope();
        FxPath p = new FxPath();
        c.draw(wind, (d, u0, age) -> {
            float in = Math.min(1, age / 5F), a0 = age * (0.5F + 0.35F * age / wind);
            Vec3 o = head(e, d.partial(), 0.42);
            p.clear();
            p.add(hand(e, d.partial()), 0.028F);
            // 手から輪の縁へ上がり、一回り半
            for (int i = 0; i <= 26; i++) {
                float u = i / 26F, a = a0 - u * Mth.TWO_PI * 1.15F, r = (0.25F + 0.75F * Math.min(1, u * 4)) * in;
                p.add(o.add(Mth.cos(a) * r, 0.10 * Mth.sin(a * 2 + age * 0.4F) - 0.12 * u, Mth.sin(a) * r), 0.03F);
            }
            d.ribbon(rope, p);
        });
        c.every(wind, i -> {
            if (i % 3 == 0) c.emit("dust_kick").ramp(c.dustRamp(e.position())).matte().at(e.position().add(0, 0.05, 0)).ring(0.9F, 0.3F).tangent().speed(0.04F, 0.08F).life(8, 14).size(0.1F, 0.2F).alpha(0.5F, Curve.HOLD_FADE).burst(2);
        });
    }

    private static FxStyle rope() {
        return FxStyle.tile("fude", "noise").uvA(6F, 0.9F).uvB(9F, 1F).calm(0.2F).ramp(NAWA).glow(0).lit(0.75F).soft(0);
    }

    /** 縄が走り、当たれば巻き付いて張る。params: 当たったか, 長さ */
    private static void nawa(FxContext c) {
        if (!(c.entity() instanceof LivingEntity e)) return;
        boolean hit = c.param(0, 0) > 0.5F;
        float reach = c.param(1, 11);
        Entity foe = c.targetEntity();
        FxStyle rope = rope();
        FxPath p = new FxPath();
        int life = hit ? 18 : 22;
        Vec3 side = new Vec3(-c.dir.z, 0, c.dir.x);
        c.draw(life, (d, u0, age) -> {
            Vec3 a = hand(e, d.partial());
            float go = Math.min(1, age / 3.5F), back = hit ? 0 : Mth.clamp((age - 8) / 12F, 0, 1);
            Vec3 end = hit && foe != null ? foe.getPosition(d.partial()).add(0, foe.getBbHeight() * 0.6, 0) : c.pos.add(c.dir.scale(reach * (1 - back))).add(0, -1.0 * Mth.clamp((age - 3) / 5F, 0, 1), 0);
            Vec3 tip = a.lerp(end, go);
            float slack = hit ? 0.35F * Mth.clamp(1 - (age - 3) / 4F, 0, 1) : 0.35F + 0.4F * back, fade = Mth.clamp((age - life + 4) / 4F, 0, 1);
            p.clear();
            for (int i = 0; i <= 22; i++) {
                float u = i / 22F, wave = Mth.sin(u * 9 - age * 1.3F) * slack * Mth.sin(u * Mth.PI);
                p.add(a.lerp(tip, u).add(side.scale(wave)).add(0, -0.5 * slack * Mth.sin(u * Mth.PI) + 0.4 * wave, 0), 0.034F);
            }
            d.ribbon(rope.erode(fade), p);
            if (!hit || foe == null || age < 3) return;
            // 胴を三巻き
            p.clear();
            float turns = Math.min(1, (age - 3) / 3F) * 3, w = foe.getBbWidth() * 0.62F;
            for (int i = 0; i <= 48; i++) {
                float u = i / 48F, an = u * turns * Mth.TWO_PI;
                p.add(end.add(Mth.cos(an) * w, 0.24 - 0.42 * u, Mth.sin(an) * w), 0.032F);
            }
            d.ribbon(rope, p);
        });
        if (hit && foe != null && c.targetEntity() == Minecraft.getInstance().player) c.after(4, () -> FxScreen.shake(0.35F, 6));
    }

    // ------------------------------------------------------------ 野盗・金棒・大将

    private static void suna(FxContext c) {
        Vec3 d = c.dir.add(0, 0.42, 0).normalize(), at = c.pos.add(0, 0.15, 0);
        FxRamp ground = c.dustRamp(c.pos);
        c.emit("dust_kick").ramp(ground).matte().at(at).dir(d, 16).speed(0.18F, 0.42F).drag(0.86F).gravity(0.004F).life(14, 26).size(0.18F, 0.42F).sizeCurve(Curve.POP).alpha(0.85F, Curve.HOLD_FADE).rotation(0, 360).burst(14);
        c.emit("ink_blot").ramp(SUNA).matte().at(at).dir(d, 20).speed(0.28F, 0.6F).drag(0.93F).gravity(0.03F).life(10, 20).size(0.02F, 0.045F).randomStart().burst(34);
        c.debris(at, d, 24, 0.32F, 9, 0.06F);
    }

    /** 目に砂。画面の端から砂色にかすむ。真ん中は見えるので、受けることはできる */
    private static void sunaMe(FxContext c) {
        if (c.entity() != Minecraft.getInstance().player || c.entity() == null) return;
        FxScreen.vignette(0x6E5836, 1F, 16, 26);
        FxScreen.wave(0.35F, 10, 20);
        FxScreen.radialBlur(0.5F, 16);
    }

    private static void oomawashi(FxContext c) {
        if (!(c.entity() instanceof LivingEntity e) || c.param(0, 5) != 5) return;
        FxStyle arc = FxStyle.tile("fude", "noise").uvA(1.2F, 0.8F).uvB(2.4F, 0.7F).calm(0.35F).ramp(KAZE).glow(0.1F).lit(0.5F).edge(0.05F, 0.12F).soft(0.2F);
        float from = e.yBodyRot;
        c.draw(9, (d, u0, age) -> {
            float k = Mth.clamp(age / 5F, 0, 1), out = Mth.clamp((age - 3) / 6F, 0, 1);
            d.at(e.getPosition(d.partial()).add(0, 0.75, 0)).rotY(-from).slash(arc.alpha(0.85F).erode(out), 1.7F, 3.2F, 120 - 330 * k, 150);
        });
        c.emit("dust_kick").ramp(c.dustRamp(e.position())).matte().at(e.position().add(0, 0.08, 0)).ring(2.2F, 0.6F).tangent().speed(0.1F, 0.2F).drag(0.88F).life(10, 18).size(0.16F, 0.32F).alpha(0.7F, Curve.HOLD_FADE).burst(12);
    }

    private static void toki(FxContext c) {
        if (!(c.entity() instanceof LivingEntity e)) return;
        Vec3 at = e.position();
        c.emit("dust_ring").ramp(c.dustRamp(at)).matte().flat().at(at.add(0, 0.06, 0)).speed(0, 0).life(14, 16).size(3.4F).sizeCurve(Curve.POP).burst(1);
        c.emit("dust_kick").ramp(c.dustRamp(at)).matte().at(at.add(0, 0.08, 0)).ring(0.8F, 0.3F).outward().speed(0.16F, 0.32F).drag(0.87F).life(12, 22).size(0.18F, 0.36F).alpha(0.8F, Curve.HOLD_FADE).burst(20);
        for (int i = 0; i < 3; i++) c.draw(i * 5, 9, (d, u0, age) -> d.warpRing(head(e, d.partial(), -0.3), 5, 0.1F + age / 10F, 0.12F, 0.5F * (1 - age / 9F)));
        if (Minecraft.getInstance().player != null && Minecraft.getInstance().player.distanceTo(e) < 18) FxScreen.shake(0.4F, 14);
    }
}
