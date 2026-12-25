package dev.kiso.ninkai.client.item.gaitou;

import dev.kiso.ninkai.client.cloth.ClothState;
import dev.kiso.ninkai.client.cloth.Cloths;
import dev.kiso.ninkai.client.fx.FxContext;
import dev.kiso.ninkai.client.fx.FxPath;
import dev.kiso.ninkai.client.fx.FxRamp;
import dev.kiso.ninkai.client.fx.FxStyle;
import dev.kiso.ninkai.client.sound.LoopSound;
import dev.kiso.ninkai.jutsu.School;
import dev.kiso.ninkai.fx.FxPayload;
import dev.kiso.ninkai.item.gaitou.Gaitou;
import dev.kiso.ninkai.util.NkId;
import java.util.ArrayDeque;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

/** 翼の先が引く、系統の色の細い風の筋と、はためきの音 */
final class WingFx {
    private static final float KEEP = 13F;
    private static final FxRamp KAZE = FxRamp.stops(0F, 0x8FA2B4, 0.5F, 0xDCE6EC, 1F, 0xFFFFFF);

    private record Mark(Vec3 at, float age, float power) {}

    private WingFx() {}

    static void open(LivingEntity e) {
        School school = Gaitou.glow(e);
        FxRamp ramp = school == null ? KAZE : FxRamp.school(school);
        FxStyle line = FxStyle.strip().ramp(ramp).heat(1.15F).glow(0.55F).bloom(0.5F).soft(0F).bias(0.05F);
        FxContext c = new FxContext(new FxPayload(NkId.of("move/wings"), e.position(), e.getLookAngle(), Vec3.ZERO, 1F, -1, e.getId(), -1, e.getRandom().nextInt(), new float[0]));
        ArrayDeque<Mark>[] tips = marks();
        FxPath path = new FxPath();
        boolean[] done = {false};
        LoopSound.follow(e, "item.gaitou_loop", 0.7F, () -> Glide.flying(e)).pitch(() -> 0.82 + 0.40 * Mth.clamp(e.getDeltaMovement().length() / 1.4, 0, 1))
            .swell(() -> 0.35 + 0.65 * Mth.clamp(e.getDeltaMovement().length() / 1.2, 0, 1)).fade(5, 5);
        c.draw(20 * 600, (d, u, age) -> {
            if (done[0]) return;
            boolean fly = Glide.flying(e) && !e.isRemoved();
            ClothState s = Cloths.state(e, GaitouCloth.OUTFIT);
            Vec3 feet = e.getPosition(d.partial());
            float power = fly && s != null ? Mth.clamp((s.speed() - 9F) / 14F + 0.35F * Math.abs(s.mem[GaitouCloth.BANK]), 0F, 1F) * Mth.clamp(s.mem[GaitouCloth.OPEN], 0F, 1F) : 0F;
            int alive = 0;
            for (int i = 0; i < 2; i++) {
                ArrayDeque<Mark> m = tips[i];
                if (fly && s != null && s.fresh()) {
                    float[] p = s.grids[i].shown;
                    int o = p.length - 3;
                    Vec3 at = feet.add(p[o], p[o + 1], p[o + 2]);
                    if (m.isEmpty() || m.peekLast().at.distanceToSqr(at) > 0.004) m.addLast(new Mark(at, age, power));
                }
                while (!m.isEmpty() && age - m.peekFirst().age > KEEP) m.pollFirst();
                alive += m.size();
                if (m.size() < 3) continue;
                path.clear();
                int n = 0;
                for (Mark k : m) {
                    float a = 1F - (age - k.age) / KEEP;
                    path.add(k.at.x, k.at.y, k.at.z, 0.012F + 0.030F * a * k.power, 0.62F * a * a * k.power * Math.min(1F, (m.size() - 1 - n) / 2F + 0.3F));
                    n++;
                }
                d.ribbon(line, path);
            }
            if (!fly && alive == 0) done[0] = true;
        });
    }

    @SuppressWarnings("unchecked")
    private static ArrayDeque<Mark>[] marks() {
        return new ArrayDeque[] {new ArrayDeque<Mark>(), new ArrayDeque<Mark>()};
    }
}
