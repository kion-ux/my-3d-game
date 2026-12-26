package dev.kiso.ninkai.client.jutsu.yoton;

import dev.kiso.ninkai.client.fx.FxContext;
import dev.kiso.ninkai.client.fx.FxGround;
import dev.kiso.ninkai.client.fx.FxPath;
import dev.kiso.ninkai.client.fx.FxScreen;
import dev.kiso.ninkai.client.fx.FxStyle;
import dev.kiso.ninkai.client.jutsu.CoreCurve;
import dev.kiso.ninkai.jutsu.pack.yoton.Dan;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

/** 弧を描いて落ちる熔岩の弾（{@link Dan}）。割れた黒い殻の隙間から光が漏れ、煙を引き、着いた所に冠の飛沫と熔岩だまりを残す。 */
final class DanFx {
    private DanFx() {}

    static void dan(FxContext c) {
        Vec3 land = c.pos, top = c.target == null ? land.add(0, 14, 0) : c.target;
        int fly = Math.max(6, Math.round(c.param(0, 30)));
        float big = c.scale, spin = c.rand(8, 17), high = c.param(1, 8);
        Yougan.Hori h = Yougan.hori("dan_" + (1 + c.random.nextInt(3)));
        FxStyle skin = Yougan.hada().lit(0.5F).uvA(1, 1), side = Yougan.kuti(), core = Yougan.nagare(2, 1, 0.01F).heat(1.3F).solid(true);
        FxStyle fire = FxStyle.tile("you_nagare", "noise").uvA(1.2F, 1).scrollA(-0.09F, 0).uvB(1.6F, 1).scrollB(-0.12F, 0).warp(0.2F).calm(0.25F).ramp(Yougan.MITSU).glow(0.35F).bloom(0.7F).lit(0).edge(0.16F, 0.20F).edgeSoft(0.08F).soft(0);
        FxStyle smoke = FxStyle.sprite("smoke_billow").ramp(Yougan.KEMURI).glow(0).bloom(0).lit(0.3F).soft(0.6F), glowing = FxStyle.sprite("smoke_billow").ramp(Yougan.HARA).glow(0.1F).bloom(0.3F).lit(0).soft(0.6F);
        FxPath p = new FxPath();
        c.draw(fly + 34, (d, t, age) -> {
            float k = Math.min(1, age / fly);
            // 煙の尾。通った所に塊で残り、膨らみながら風に千切れる
            for (int i = 0; i < 17; i++) {
                float u = (i + 0.6F * Yougan.hash(i * 7 + 3)) / 17F, old = age - u * fly, life = 20 + 14 * Yougan.hash(i * 5 + 1);
                if (old < 0 || old > life) continue;
                Vec3 a = Dan.arc(top, land, high, u);
                float z = old / life, near = CoreCurve.clamp(1 - old / 5);
                FxStyle st = near > 0 ? glowing.heat(0.45F + 0.5F * near) : smoke.heat(0.62F - 0.2F * z);
                d.billboard(st.frame(Mth.clamp(2 + z * 13, 0, 15)).erode(CoreCurve.clamp(0.06F + 0.94F * z * z)), a.add(0.9 * z * (Yougan.hash(i) - 0.3), 1.1 * z, 0.9 * z * (Yougan.hash(i * 3) - 0.3)), big * (0.40F + 1.35F * CoreCurve.out(z * 1.6F)), i * 67 + 30 * z);
            }
            if (age >= fly) return;
            p.clear();
            for (int i = 0; i <= 8; i++) {
                float u = Math.max(0, k - 0.15F * (1 - i / 8F));
                Vec3 a = Dan.arc(top, land, high, u);
                p.add(a.x, a.y, a.z, big * (0.12F + 0.85F * (i / 8F)), 1);
            }
            d.ribbon(fire.heat(1.35F), p);
            Vec3 a = Dan.arc(top, land, high, k);
            d.at(a).litFrom(a).rotY(spin * age).rotX(spin * 1.3F * age);
            Yougan.dama(d, skin.heat(1.05F), side.heat(1.25F), core, h, big * 0.92F, 0.12F, age);
            d.light(a, 7, Yougan.GLOW, 1.6F);
        });
        c.every(fly, a -> {
            if (a % 2 == 0) Yougan.hinoko(c, Dan.arc(top, land, high, a / (float) fly), big * 0.5F, 0.10F, 2);
        });
        c.after(fly, () -> {
            Vec3 at = land.add(0, 0.1, 0);
            FxScreen.shake(0.45F * big, 9, land, 26);
            Yougan.kanmuri(c, at, big * 1.9F, 2.1F + big, 11, 24);
            Yougan.tuti(c, at, 1, 0.6F, 14, 0.36F);
            Yougan.doen(c, at, 1.6F * big, 0.30F, 10, Yougan.KEMURI);
            Yougan.hinoko(c, at.add(0, 0.5, 0), 0.6F, 0.6F, 18);
            Yougan.damari(c, at, 1.3F + 0.9F * big, 190, FxGround.around(c.level, at, 5));
            FxStyle crack = FxStyle.sprite("rock_crack_" + (1 + c.random.nextInt(3))).ramp(Yougan.KARA).heat(1.0F).glow(0.45F).bloom(0.5F).lit(0.4F);
            c.decal(crack, at, 3.6F * big, c.rand(0, 360), 220);
        });
    }
}
