package dev.kiso.ninkai.client.yasha.shino;

import dev.kiso.ninkai.client.jutsu.CoreCurve;
import dev.kiso.ninkai.client.fx.FxContext;
import dev.kiso.ninkai.client.fx.FxGround;
import dev.kiso.ninkai.client.fx.FxRegistry;
import dev.kiso.ninkai.client.fx.FxScreen;
import dev.kiso.ninkai.client.fx.FxStyle;
import dev.kiso.ninkai.client.fx.stage.Sakuga;
import dev.kiso.ninkai.client.yasha.Ame;
import dev.kiso.ninkai.entity.yasha.shino.Ito;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

/** 長刀「雨止み」の見た目。閉じる輪と、線の上にだけ止まる雨粒 */
final class AmayamiFx {
    private static final FxStyle WA = FxStyle.tile("fude", "noise").ramp(ShinoButai.MIZU).glow(0.25F).bloom(0.25F).uvA(4, 1).uvB(7, 1).edge(0, 0.3F).soft(0),
        TSUBU = FxStyle.spark().ramp(ShinoButai.MIZU).glow(0.45F).bloom(0.25F).soft(0), SEN = FxStyle.strip().ramp(ShinoButai.MIZU).glow(0.75F).bloom(0.6F).soft(0);
    /** 誰の輪が、いま何番目か。番号が変われば前の輪は消える */
    private static final Map<Integer, Integer> TURN = new HashMap<>();
    private static int turns;

    private AmayamiFx() {}

    static void register() {
        FxRegistry.register("yasha/shino/wa", AmayamiFx::wa);
        FxRegistry.register("yasha/shino/amayami", AmayamiFx::ittou);
    }

    private static void wa(FxContext c) {
        Entity who = c.entity();
        if (who == null) return;
        int my = ++turns, close = Math.round(c.param(0, 0));
        if (TURN.size() > 64) TURN.clear();
        TURN.put(who.getId(), my);
        if (close <= 0) return;
        FxGround g = c.ground(5);
        boolean own = c.mine() && Minecraft.getInstance().options.getCameraType().isFirstPerson();
        // 自分の目で見る時は、足元の輪が見えない。粒を目の前へ集める
        int n = own ? 64 : 34;
        float ahead = (who.getYRot() + 90) * Mth.DEG_TO_RAD;
        float[] gone = {-1}, seed = new float[n * 3];
        for (int i = 0; i < n; i++) {
            seed[i * 3] = own ? ahead + c.rand(-0.95F, 0.95F) : c.rand(0, Mth.TWO_PI);
            seed[i * 3 + 1] = own ? c.rand(1.5F, 4.2F) : c.rand(0.75F, 1.9F);
            seed[i * 3 + 2] = c.rand(0.1F, own ? 3.0F : 2.2F);
        }
        c.draw(124, (d, t, a) -> {
            boolean on = TURN.getOrDefault(who.getId(), 0) == my && who.isAlive();
            if (!on && gone[0] < 0) gone[0] = a;
            float out = gone[0] < 0 ? 0 : CoreCurve.clamp((a - gone[0]) / 7F);
            if (out >= 1) return;
            float in = CoreCurve.clamp(a / close), r = Mth.lerp(CoreCurve.out(in), 3.4F, 0.85F) + out * 1.2F, full = CoreCurve.clamp((a - close) / 3F);
            Vec3 at = who.getPosition(Mth.frac(a));
            d.groundRing(WA.erode(0.10F + 0.35F * (1 - in) + 0.9F * out).alpha(0.75F + 0.25F * full), at, r - 0.05F, r + 0.10F + 0.05F * full, 0.03F, g);
            // 輪が閉じるほど、まわりに雨粒が一粒ずつ現れて、落ちずに待つ
            for (int i = 0; i < n; i++) {
                float show = CoreCurve.clamp((in * 1.25F - i / (float) n * 0.8F) * 4F) * (1 - out);
                if (show <= 0) continue;
                float q = seed[i * 3], s = seed[i * 3 + 1], h = seed[i * 3 + 2] - out * out * 1.6F;
                d.billboard(TSUBU.alpha(show), at.add(Mth.cos(q) * s, Math.max(0.03, h), Mth.sin(q) * s), 0.020F + 0.012F * full, 0);
            }
        });
    }

    private static void ittou(FxContext c) {
        int hit = Math.max(1, Math.round(c.param(0, 5)));
        Ito i = new Ito(c.pos.subtract(0, 0, 0), c.dir, 0, c.param(1, 5));
        Ame.line(i, hit, 150);
        Vec3 a = c.pos.subtract(c.dir.scale(i.half())).add(0, 1.15, 0), b = c.pos.add(c.dir.scale(i.half())).add(0, 1.15, 0);
        c.draw(hit, 13, (d, t, age) -> {
            float run = CoreCurve.out(CoreCurve.clamp((age + 0.7F) / 1.6F));
            d.beam(SEN.alpha(1 - t).erode(t * 0.75F), a, a.lerp(b, run), 0.085F * (1 - t * 0.7F));
            d.beam(SEN.alpha(0.6F * (1 - t)).erode(t * 0.8F), a.add(0, -1.1, 0), a.lerp(b, run).add(0, -1.1, 0), 0.035F);
        });
        c.after(hit, () -> {
            c.emit(FxStyle.spark().ramp(ShinoButai.MIZU)).glow(0.7F).bloom(0.3F).at(a).line(b, 0.35F).upward(50).speed(0.03F, 0.14F).gravity(0.02F).drag(0.93F).life(9, 18).size(0.018F, 0.040F).streak(1.4F).burst(46);
            c.light(6, 0xBFE4F2, 1.2F, 6);
            if (c.mine()) {
                Sakuga.hold(2, 0.03F);
                FxScreen.shake(0.22F, 4, c.pos, 20);
            }
        });
    }
}
