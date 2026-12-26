package dev.kiso.ninkai.client.input.move;

import dev.kiso.ninkai.client.anim.body.BodyFx;
import dev.kiso.ninkai.client.fx.Curve;
import dev.kiso.ninkai.client.fx.FxConfig;
import dev.kiso.ninkai.client.fx.FxContext;
import dev.kiso.ninkai.client.fx.FxDebris;
import dev.kiso.ninkai.client.fx.FxNode;
import dev.kiso.ninkai.client.fx.FxRamp;
import dev.kiso.ninkai.client.fx.FxScreen;
import dev.kiso.ninkai.client.fx.FxStyle;
import dev.kiso.ninkai.mobility.WaterSurface;
import dev.kiso.ninkai.sound.NkSounds;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

/**
 * 瞬身の演出: 裂けた地面、胸で割れる風、薄れていく分身、足の削り跡（docs/MOTION.md 3-1）。
 * すべて「その人の体」と受け取った向きだけから作るので、自分でも他人でも同じに見える。
 */
final class DashFx {
    /** 残像。墨の濃淡に、わずかに月の青を差す */
    private static final FxRamp GHOST = FxRamp.stops(0F, 0x0C0D16, 0.45F, 0x24283A, 0.8F, 0x66708C, 1F, 0xDCE4F2);
    private static final FxRamp SOIL = FxRamp.stops(0F, 0x2A1D13, 0.45F, 0x47331F, 1F, 0x6B5236);
    private static final Vec3 UP = new Vec3(0, 1, 0);

    private DashFx() {}

    /** params = [稲妻走りの何度目か 0..2, 宙か, 体に対する向き(度)] */
    static void dash(FxContext c) {
        Entity e = c.entity();
        boolean first = c.mine() && Minecraft.getInstance().options.getCameraType().isFirstPerson(), air = c.param(1, 0) > 0.5F;
        int link = (int) c.param(0, 0);
        float side = c.param(2, 0), a = Math.abs(side), k = c.scale;
        Vec3 dir = new Vec3(c.dir.x, 0, c.dir.z).normalize(), feet = e == null ? c.pos.add(0, -0.9, 0) : e.position(), chest = feet.add(0, 0.95, 0);
        boolean front = a <= 67.5F, back = a > 112.5F, wet = e != null && WaterSurface.standing(e, 0.6);

        if (air) {
            // 出だしの宙に、風の輪だけが残る
            MoveFx.windRing(c, chest, dir, 1.75F * k, 13);
            c.after(1, () -> MoveFx.windRing(c, chest.add(dir.scale(0.8)), dir, 1.0F * k, 10));
            c.draw(9, (d, t, age) -> d.warpRing(chest, 2.0F, t, 0.20F, 0.6F * (1 - t)));
            c.emit("smoke_poof_small").ramp(FxRamp.SMOKE).matte().alpha(0.5F, Curve.HOLD_FADE).at(chest).sphere(0.3F).dir(dir.scale(-1), 34).speed(0.10F, 0.24F).drag(0.82F).life(8, 13).size(0.12F, 0.24F).burst(first ? 4 : 9);
        } else if (wet) {
            water(c, feet, dir, k);
        } else {
            tear(c, feet, dir, k, front ? 1F : back ? 0.7F : 0.85F);
            if (link == 2) MoveFx.tornRing(c, feet.add(0, 0.04, 0), 0.42F, 11);
        }
        if (!back || air) bow(c, e, dir, front ? 1F * k : 0.72F * k, front ? 9 : 7, first);
        if (!first) lines(c, chest, dir, front ? 7.2 : 5.2, 7 + link * 3); // 一人称では照準の前を横切るので、視界の縁の線だけにする
        if (e == null) return;

        if (!first) {
            FxStyle ink = FxContext.ghostStyle(GHOST, 0.06F).lit(0.4F).fresnel(0.22F, 0.35F);
            for (int i = 0; i < 3; i++) {
                int n = i;
                c.after(1 + i * 2 - (front ? 0 : i / 2), () -> c.ghost(e, ink.alpha(0.46F + n * 0.12F), 8 + n));
            }
        }
        if (!air && !wet) {
            // 走り抜けた足もと
            if (front) {
                c.after(3, () -> step(c, e, dir, 0.85F * k));
                c.after(6, () -> step(c, e, dir, 0.7F * k));
            } else {
                skid(c, e, back ? 4 : 2, back ? 11 : 9, side, k);
                // 着いた足が押し出す土煙。跳び退きは着地の一打、横は滑り出し
                c.after(back ? 6 : 3, () -> {
                    if (!e.onGround()) return;
                    Vec3 at = e.position().add(dir.scale(0.35)).add(0, 0.04, 0);
                    BodyFx.sand(c, at, dir, 1.1F * k);
                    c.emit("smoke_poof_small").ramp(c.dustRamp(at)).matte().alpha(0.62F, Curve.HOLD_FADE).at(at).dir(dir.add(0, 0.18, 0), 38).speed(0.08F, 0.34F * k).drag(0.80F).life(11, 20).size(0.13F, 0.34F * k).burst((int) (8 * k));
                });
            }
        }
        if (c.mine()) {
            if (first && front) FxScreen.speedLines(0.32F, 7, 0xF4F1EA);
            if (first && front && !FxConfig.photosensitive()) FxScreen.radialBlur(0.13F, 6);
        }
    }

    /** 踏み切りの一歩: 地面がえぐれ、土くれと砂が後ろへ噴き出す */
    private static void tear(FxContext c, Vec3 feet, Vec3 dir, float k, float power) {
        BlockState ground = FxDebris.below(c.level, feet);
        if (ground == null || ground.isAir()) return;
        Vec3 back = dir.scale(-1), foot = feet.add(back.scale(0.35)).add(0, 0.03, 0), cross = new Vec3(-dir.z, 0, dir.x);
        FxRamp dust = c.dustRamp(feet);
        boolean soft = soft(ground);
        groove(c, foot.add(dir.scale(0.25)), foot.add(back.scale(0.85 * power * k)), soft ? 0.15F * k : 0.10F, soft ? 0.8F : 0.42F, 90);
        FxStyle crack = FxStyle.sprite("rock_crack_" + (1 + c.random.nextInt(3))).ramp(soft ? SOIL : FxRamp.INK).glow(0).lit(1).alpha(soft ? 0.6F : 0.5F);
        c.decal(crack, foot, 0.62F * k * power, c.rand(0, 360), 70);
        FxDebris.burst(c.level, ground, foot.add(0, 0.08, 0), back.add(0, 0.85, 0).normalize(), 0.42F, 0.34F * k, (int) (9 * k * power), 0.09F, c.random);
        FxDebris.burst(c.level, ground, foot.add(0, 0.05, 0), back.scale(1.6).add(0, 0.55, 0).normalize(), 0.3F, 0.46F * k, (int) (6 * k * power), 0.05F, c.random);
        // 砂の幕: 足の左右へ割れながら後ろへ噴く
        for (int h = -1; h <= 1; h++) {
            Vec3 way = back.add(cross.scale(h * 0.5)).add(0, 0.34 - 0.08 * Math.abs(h), 0).normalize();
            c.emit("sand_grain").ramp(dust).matte().at(foot).dir(way, 13).speed(0.22F * k, 0.66F * k).drag(0.88F).gravity(0.017F).heat(1.2F).streak(3.2F).life(7, 14).size(0.018F, 0.045F).burst((int) (13 * k * power));
        }
        FxStyle fan = FxStyle.tile("slash", "noise").uvA(3, 1).scrollA(0.01F, -0.05F).uvB(5, 1.4F).scrollB(-0.01F, -0.03F).calm(0.45F).ramp(dust).matte().heat(1.25F).edge(0.22F, 0.35F);
        float ph = c.rand(0, 6.28F);
        c.draw(12, (d, t, age) -> d.at(foot).face(back).cloth(fan.erode(0.16F + 0.80F * t), 14, 5, (u, v, q) -> {
            float out = 1 - (1 - t) * (1 - t) * (1 - t), w = (u - 0.5F) * 2, jag = 0.5F + 0.5F * (float) (Math.sin(u * 17 + ph) * 0.6 + Math.sin(u * 31 - ph) * 0.4);
            float reach = (0.35F + 2.5F * out * (0.55F + 0.45F * jag)) * k * power * v;
            q.set(w * (0.12F + 0.52F * reach), (0.12F + 0.85F * k * (float) Math.sin(Math.PI * Math.min(1, t + 0.18F)) * (1 - w * w * 0.7F)) * v * v, reach);
            q.alpha = 0.9F * (1 - 0.5F * v * t);
            q.heat = 1.1F - 0.4F * v;
        }));
        MoveFx.kick(c, foot, back, 1.15F * k * power);
        // 地を這って後ろへ残る土煙
        c.emit("smoke_poof_small").ramp(dust).matte().alpha(0.72F, Curve.HOLD_FADE).at(foot).dir(back.add(0, 0.16, 0), 24).speed(0.12F * k, 0.52F * k).drag(0.80F).gravity(-0.0008F).life(13, 24).size(0.16F, 0.42F * k).burst((int) (12 * k * power));
    }

    private static void step(FxContext c, Entity e, Vec3 dir, float k) {
        if (!e.onGround() || WaterSurface.standing(e, 0.6)) return;
        Vec3 at = e.position().add(0, 0.03, 0);
        BodyFx.sand(c, at, dir.scale(-1), k);
        MoveFx.kick(c, at, dir.scale(-1), 0.52F * k);
        c.emit("smoke_poof_small").ramp(c.dustRamp(at)).matte().alpha(0.5F, Curve.HOLD_FADE).at(at).dir(dir.scale(-1).add(0, 0.22, 0), 26).speed(0.05F, 0.22F * k).drag(0.82F).life(10, 18).size(0.10F, 0.28F * k).burst(3);
        BlockState g = FxDebris.below(c.level, at);
        if (g != null && !g.isAir()) FxDebris.burst(c.level, g, at, dir.scale(-1).add(0, 1, 0).normalize(), 0.4F, 0.2F * k, 3, 0.06F, c.random);
    }

    private static void water(FxContext c, Vec3 feet, Vec3 dir, float k) {
        Vec3 at = feet.add(0, 0.04, 0), back = dir.scale(-1);
        FxStyle crown = FxStyle.sprite("water_crown").ramp(FxRamp.WATER).glow(0.05F).lit(0.9F).heat(1.15F), ring = FxStyle.sprite("water_ripple").ramp(FxRamp.WATER).glow(0).lit(1).heat(1.25F).alpha(0.9F).soft(0.05F).bias(0.03F);
        c.draw(15, (d, t, age) -> d.billboard(crown.frameAt(t), at.add(back.scale(0.3)).add(0, 0.5 * k, 0), 0.9F * k, 0));
        c.draw(20, (d, t, age) -> d.at(at).floor(ring.frameAt(t), 1.5F * k, 1.5F * k));
        c.emit("water_droplet").ramp(FxRamp.WATER).matte().heat(1.35F).pickFrame().at(at).dir(back.add(0, 0.6, 0), 34).speed(0.22F * k, 0.56F * k).gravity(0.045F).life(10, 18).size(0.03F, 0.09F).burst((int) (26 * k));
        NkSounds.play(c.level, at, "move.slide_water", 0.8F, 1.1F, 0.08F);
    }

    /** 胸の前で風が割れ、体の両脇を後ろへ流れる。一人称では見せない（視界の縁の線だけ） */
    private static void bow(FxContext c, @javax.annotation.Nullable Entity e, Vec3 dir, float k, int life, boolean first) {
        if (first) return;
        FxStyle air = wind();
        float turn = c.rand(0, 360);
        c.draw(life, (d, t, age) -> cone(d, air, e == null ? c.pos : e.getPosition(d.partial()).add(0, 0.82, 0), dir, turn + age * 7, k, (float) Math.sin(Math.PI * Math.min(1, t * 1.25F + 0.2F)), t));
    }

    private static FxStyle wind() {
        return FxStyle.tile("slash", "noise").uvA(4, 0.8F).scrollA(0.004F, -0.12F).uvB(6, 1.1F).scrollB(-0.006F, -0.07F).calm(0.30F).ramp(FxRamp.WHITE).glow(0.32F).lit(0.4F).bloom(0.08F).edge(0, 0.34F);
    }

    /** 先の尖った、後ろへ開く風の皮。show=濃さ、gone=千切れ具合 0..1 */
    private static void cone(dev.kiso.ninkai.client.fx.FxDraw d, FxStyle s, Vec3 at, Vec3 dir, float turn, float k, float show, float gone) {
        if (show <= 0.02F) return;
        d.at(at.add(dir.scale(1.02 * k))).face(dir.scale(-1)).rotZ(turn).rotX(90).lathe(s.alpha(0.80F * show).erode(0.20F + 0.70F * gone), 30, 7, (u, v, o) -> {
            float a = u * 6.2832F, jag = (float) (Math.sin(a * 5) * 0.5 + Math.sin(a * 9 + 1.3) * 0.5);
            o.set((0.06F + 0.80F * (float) Math.pow(v, 0.62)) * k, v * (1.75F + 0.30F * jag) * k, (1 - v * v) * Math.min(1, v * 5), 1.2F - 0.4F * v);
        });
    }

    private static void lines(FxContext c, Vec3 at, Vec3 dir, double reach, int n) {
        FxStyle line = FxStyle.strip().ramp(FxRamp.WHITE).glow(0.35F).bloom(0.15F).edgeSoft(0.5F);
        float[] a = new float[n * 4];
        for (int i = 0; i < a.length; i++) a[i] = c.random.nextFloat();
        Vec3 side = new Vec3(-dir.z, 0, dir.x);
        c.draw(11, (d, t, age) -> {
            for (int i = 0; i < n; i++) {
                double y = -0.80 + 1.7 * a[i * 4], x = (a[i * 4 + 1] - 0.5) * 1.7, u = (age - a[i * 4 + 2] * 3.5) / 7;
                if (u <= 0 || u >= 1) continue;
                double head = reach * (1 - (1 - u) * (1 - u)), len = (1.6 + 1.8 * a[i * 4 + 3]) * Math.sin(Math.PI * u);
                Vec3 o = at.add(side.scale(x)).add(0, y, 0);
                d.beam(line.alpha((float) (0.6 * Math.sin(Math.PI * u))), o.add(dir.scale(Math.max(0, head - len))), o.add(dir.scale(head)), 0.012F + 0.014F * a[i * 4 + 3]);
            }
        });
    }

    // ------------------------------------------------------------ 削り跡

    private static boolean soft(BlockState s) {
        return s.getSoundType() == net.minecraft.world.level.block.SoundType.GRASS || s.is(net.minecraft.tags.BlockTags.DIRT) || s.is(net.minecraft.tags.BlockTags.SAND);
    }

    /** 地面に沈んだ一本の溝 */
    private static void groove(FxContext c, Vec3 a, Vec3 b, float wide, float dark, int life) {
        Vec3 d0 = b.subtract(a);
        float len = (float) d0.horizontalDistance();
        if (len < 0.04F) return;
        FxStyle s = FxStyle.sprite("shadow_pool").ramp(SOIL).glow(0).bloom(0).lit(1).alpha(dark);
        float yaw = (float) (Mth.atan2(d0.x, d0.z) * Mth.RAD_TO_DEG);
        Vec3 mid = a.add(d0.scale(0.5));
        c.draw(life, (d, t, age) -> d.decal(s.frameAt(0.5F).erode(Mth.clamp((t - 0.55F) / 0.45F, 0F, 1F)), mid, UP, wide, len / 2 + 0.10F, yaw, 0.5F));
    }

    /** 滑る足の跡: 2本の溝が伸び、砂の筋が進む向きへ流れ、土くれが転がる */
    private static void skid(FxContext c, Entity e, int from, int to, float side, float k) {
        Vec3[] was = {null};
        for (int i = from; i <= to; i++) {
            int n = i;
            c.after(i, () -> {
                Vec3 now = e.position(), old = was[0];
                was[0] = e.onGround() ? now : null;
                if (old == null || !e.onGround() || WaterSurface.standing(e, 0.6)) return;
                Vec3 go = now.subtract(old).multiply(1, 0, 1);
                double s = go.length();
                if (s < 0.05 || s > 2.5) return;
                Vec3 dir = go.scale(1 / s), cross = new Vec3(-dir.z, 0, dir.x);
                BlockState g = FxDebris.below(c.level, now);
                if (g == null || g.isAir()) return;
                boolean soft = soft(g);
                float fade = 1F - 0.6F * (n - from) / (float) Math.max(1, to - from);
                for (int h = -1; h <= 1; h += 2) groove(c, old.add(cross.scale(h * 0.24)).add(0, 0.02, 0), now.add(cross.scale(h * 0.24)).add(0, 0.02, 0), soft ? 0.085F : 0.06F, (soft ? 0.66F : 0.36F) * (0.5F + 0.5F * fade), 70);
                Vec3 at = now.add(dir.scale(0.25)).add(0, 0.04, 0);
                if (n % 2 == 0) BodyFx.sand(c, at, dir, (0.7F + 0.5F * fade) * k);
                FxRamp dust = c.dustRamp(at);
                c.emit("sand_grain").ramp(dust).matte().at(at).dir(dir.add(0, 0.42, 0), 30).speed(0.10F, 0.10F + (float) Math.min(0.5, s * 0.5)).inherit(go.scale(0.35)).drag(0.89F).gravity(0.018F).heat(1.2F).streak(2.8F).life(6, 12).size(0.016F, 0.04F).burst((int) (8 * fade) + 2);
                FxDebris.burst(c.level, g, at, dir.add(0, 0.8, 0).normalize(), 0.5F, 0.18F * k * fade, soft ? 2 : 1, 0.055F, c.random);
            });
        }
    }

    /** 踏ん張り: 踵が土を押し、低い砂の波が前へ走って崩れる。scale=速さ、params=[向き] */
    static void brake(FxContext c) {
        Entity e = c.entity();
        if (e == null) return;
        Vec3 dir = new Vec3(c.dir.x, 0, c.dir.z).normalize(), at = e.position().add(dir.scale(0.55)).add(0, 0.04, 0);
        float k = 0.75F + 0.5F * Math.min(1F, c.scale);
        if (WaterSurface.standing(e, 0.6)) {
            water(c, e.position(), dir.scale(-1), 0.8F * k);
            return;
        }
        skid(c, e, 0, 7, c.param(0, 0), k);
        FxRamp dust = c.dustRamp(at);
        FxStyle wave = FxStyle.tile("slash", "noise").uvA(3, 1).scrollA(0.01F, 0.03F).uvB(5, 1.4F).scrollB(-0.01F, 0.02F).calm(0.45F).ramp(dust).matte().heat(1.25F).edge(0.25F, 0.35F);
        float ph = c.rand(0, 6.28F);
        Vec3[] heel = {at};
        c.draw(13, (d, t, age) -> {
            if (age < 6) heel[0] = e.getPosition(d.partial()).add(dir.scale(0.5)).add(0, 0.03, 0);
            d.at(heel[0]).face(dir).cloth(wave.erode(0.18F + 0.78F * t), 16, 4, (u, v, q) -> {
                float w = (u - 0.5F) * 2, out = 1 - (1 - t) * (1 - t), jag = 0.5F + 0.5F * (float) (Math.sin(u * 19 + ph) * 0.6 + Math.sin(u * 33 - ph) * 0.4);
                q.set(w * (0.45F + 0.75F * out) * k, v * v * 0.55F * k * (float) Math.sin(Math.PI * Math.min(1, t * 0.9F + 0.15F)) * (0.45F + 0.55F * jag) * (1 - w * w * 0.75F), (0.15F + 0.75F * out) * k * (1 - w * w * 0.6F) + v * 0.35F * k);
                q.alpha = 0.85F * (1 - t * 0.5F);
                q.heat = 1.05F;
            });
        });
        BlockState g = FxDebris.below(c.level, at);
        if (g != null && !g.isAir()) FxDebris.burst(c.level, g, at, dir.add(0, 0.9, 0).normalize(), 0.5F, 0.26F * k, 6, 0.075F, c.random);
    }

    // ------------------------------------------------------------ 疾駆の間

    /** 疾駆の風。人ごとに1枚を持ち、速さが落ちるまで胸の前に張り続ける */
    private static final class Bow {
        int last;
        float show, showO;
        Vec3 dir = Vec3.ZERO;
        @javax.annotation.Nullable FxNode node;
    }

    private static final Map<Player, Bow> BOWS = new WeakHashMap<>();

    /** 速く駆けている人に毎 tick 呼ぶ */
    static void running(Player p, Vec3 v, double speed, boolean first) {
        float want = (float) Mth.clamp((speed - 0.60) / 0.22, 0, 1);
        Bow b = BOWS.get(p);
        if (b == null && want <= 0) return;
        if (b == null) BOWS.put(p, b = new Bow());
        if (p.tickCount - b.last > 2) b.show = b.showO = 0;
        b.last = p.tickCount;
        b.showO = b.show;
        b.show += (want - b.show) * 0.35F;
        if (speed > 0.2) b.dir = new Vec3(v.x / speed, 0, v.z / speed);
        if (want > 0 && b.node == null && !first) {
            Bow w = b;
            FxStyle air = wind();
            FxContext c = MoveFx.context(p, p.position(), v);
            float turn = c.rand(0, 360);
            b.node = c.draw(-1, (d, t, age) -> {
                if (p.isRemoved() || p.tickCount - w.last > 2 || w.show < 0.02F && w.showO < 0.02F) {
                    w.show = w.showO = 0;
                    if (w.node != null) w.node.kill();
                    w.node = null;
                    return;
                }
                if (p == Minecraft.getInstance().player && Minecraft.getInstance().options.getCameraType().isFirstPerson()) return;
                cone(d, air, p.getPosition(d.partial()).add(0, 0.78, 0), w.dir, turn + age * 8, 0.92F, Mth.lerp(d.partial(), w.showO, w.show) * 0.8F, 0.12F + 0.08F * Mth.sin(age * 0.7F));
            });
        }
        if (want > 0.3F && p.onGround() && p.tickCount % 3 == 0) {
            FxContext c = MoveFx.context(p, p.position().subtract(v.scale(0.6)), v);
            step(c, p, b.dir, 0.62F * want);
        }
    }
}
