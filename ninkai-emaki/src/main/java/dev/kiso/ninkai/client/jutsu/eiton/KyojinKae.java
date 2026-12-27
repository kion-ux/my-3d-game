package dev.kiso.ninkai.client.jutsu.eiton;

import dev.kiso.ninkai.client.fx.FxContext;
import dev.kiso.ninkai.client.fx.FxEngine;
import dev.kiso.ninkai.client.fx.FxModel;
import dev.kiso.ninkai.client.fx.FxRamp;
import dev.kiso.ninkai.client.fx.FxStyle;
import dev.kiso.ninkai.jutsu.pack.eiton.Hoshinomi;
import net.minecraft.world.phys.Vec3;

/** 夜空の窓が使えない時（影MODのシェーダーパックなど）の巨人。同じ模型を、暗い色階段と流れる模様で描く */
final class KyojinKae {
    private static final FxRamp YORU = FxRamp.stops(0F, 0x03040E, 0.35F, 0x070A22, 0.55F, 0x101744, 0.72F, 0x26378C, 0.86F, 0x7E9FEA, 1F, 0xF4F8FF);

    private KyojinKae() {}

    static void kaku(FxContext c, HoshinomiFx.Kyojin g) {
        FxModel m = new FxModel("jutsu/yoru_kyojin");
        m.play("yoru_kyojin/hoshinomi");
        FxStyle s = m.skin(YORU).flow("noise", 0.45F).uvB(1.2F, 1.2F).scrollB(0.002F, 0.004F).glow(0.05F).bloom(0.2F).lit(0).soft(0);
        c.draw(Hoshinomi.OWARI + 6, (d, t, age) -> {
            if (!g.ugoku(FxEngine.ticks() + d.partial(), Vec3.ZERO) || !g.karada) return;
            float gone = Math.max(g.kake, Math.min(1, g.ake / 1.3F));
            if (gone < 1) m.draw(d.at(g.ashi).face(g.f.scale(-1)), 8 * g.k, s.erode(gone));
        });
    }
}
