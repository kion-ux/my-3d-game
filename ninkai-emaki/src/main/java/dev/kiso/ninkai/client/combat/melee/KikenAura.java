package dev.kiso.ninkai.client.combat.melee;

import dev.kiso.ninkai.client.fx.Curve;
import dev.kiso.ninkai.client.fx.FxAnchor;
import dev.kiso.ninkai.client.fx.FxContext;
import dev.kiso.ninkai.client.fx.FxDraw;
import dev.kiso.ninkai.client.fx.FxNode;
import dev.kiso.ninkai.client.fx.FxPose;
import dev.kiso.ninkai.client.fx.FxRamp;
import dev.kiso.ninkai.client.fx.FxStyle;
import dev.kiso.ninkai.combat.CombatState;
import dev.kiso.ninkai.fx.FxPayload;
import dev.kiso.ninkai.jutsu.School;
import dev.kiso.ninkai.util.NkId;
import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

/**
 * 気拳の玉（docs/MOTION.md 2-4）。気の乗った素手の両拳に灯る。構えているだけの間は種火ほど、打ち合いの間は拳を包む。
 */
public final class KikenAura {
    private static final Map<Integer, Flame> ALL = new HashMap<>();
    /** 拳の見えていない者（変化で別の姿を借りている など）。どれか一つでも当てはまれば、玉をすぐ消す */
    public static final java.util.List<java.util.function.Predicate<LivingEntity>> HIDDEN = new java.util.concurrent.CopyOnWriteArrayList<>();

    private KikenAura() {}

    private static final class Flame {
        final LivingEntity who;
        final int chi;
        final FxNode[] nodes = new FxNode[2];
        float power, powerO;
        boolean on = true;

        Flame(LivingEntity who, int chi) {
            this.who = who;
            this.chi = chi;
        }
    }

    public static void tick(ClientLevel level) {
        Vec3 cam = Minecraft.getInstance().gameRenderer.getMainCamera().getPosition();
        for (Entity e : level.entitiesForRendering()) {
            int chi = CombatState.chi(e);
            if (chi == 0 || !(e instanceof LivingEntity who) || !who.isAlive() || e.distanceToSqr(cam) > 56 * 56) continue;
            Flame f = ALL.get(e.getId());
            if (f != null && f.who == who && f.chi == chi) continue;
            if (f != null) for (FxNode n : f.nodes) n.kill(); // 色の変わった古い火は、その場で消す
            light(level, who, chi);
        }
        for (Iterator<Flame> it = ALL.values().iterator(); it.hasNext(); ) {
            Flame f = it.next();
            boolean lit = f.on && f.who.isAlive() && !f.who.isRemoved() && !f.who.isInvisible() && CombatState.chi(f.who) == f.chi && Bosom.bare(f.who);
            float want = !lit ? 0 : Bosom.fighting(f.who) ? 1 : 0.34F;
            f.powerO = f.power;
            f.power = Mth.approach(f.power, want, want > f.power ? 0.16F : 0.06F);
            if (HIDDEN.stream().anyMatch(h -> h.test(f.who))) f.power = 0;
            if (f.power <= 0 && (f.who.isRemoved() || CombatState.chi(f.who) != f.chi || !f.on)) {
                for (FxNode n : f.nodes) n.kill();
                it.remove();
            }
        }
    }

    public static void clear() {
        ALL.clear();
    }

    private static void light(ClientLevel level, LivingEntity who, int chi) {
        Flame f = new Flame(who, chi);
        ALL.put(who.getId(), f);
        School school = chi >= 2 && chi - 2 < School.values().length ? School.values()[chi - 2] : null;
        FxRamp ramp = school == null ? Kiken.PLAIN : FxRamp.aura(school);
        FxContext c = new FxContext(new FxPayload(NkId.of("melee/aura"), who.position(), new Vec3(0, 0, 1), who.position(), 1, school == null ? -1 : school.main, who.getId(), -1, who.getId() * 31, new float[0]));
        for (int h = 0; h < 2; h++) f.nodes[h] = orb(c, f, h == 0 ? "hand_r" : "hand_l", ramp);
    }

    private static FxNode orb(FxContext c, Flame f, String bone, FxRamp ramp) {
        FxStyle skin = FxStyle.tile("flame", "noise").uvA(2, 0.7F).scrollA(0.012F, -0.05F).uvB(2.2F, 1.1F).scrollB(-0.01F, -0.03F).calm(0.35F).ramp(ramp).glow(0.35F).bloom(0.5F).lit(0).fresnel(0.25F, 0.8F).soft(0);
        FxStyle core = FxStyle.glow().ramp(ramp).heat(1.25F).bloom(0.8F).soft(0);
        FxStyle tongue = FxStyle.tile("flame", "noise").uvA(1, 0.5F).scrollA(0, -0.07F).uvB(1.4F, 0.9F).scrollB(0, -0.04F).calm(0.45F).ramp(ramp).glow(0.45F).bloom(0.5F).lit(0).edge(0.2F, 0.3F).edgeSoft(0.25F).soft(0);
        FxAnchor hand = FxAnchor.bone(f.who, bone);
        FxPose pose = new FxPose();
        Vec3[] lag = {null, Vec3.ZERO};
        float[] then = {0};
        float phase = bone.endsWith("r") ? 0 : 2.4F;
        return c.draw(-1, (d, t, age) -> {
            float k = Mth.lerp(d.partial(), f.powerO, f.power);
            if (k < 0.01F || !hand.resolve(d.partial(), pose)) return;
            float now = d.time(), dt = Mth.clamp(now - then[0], 0, 4);
            then[0] = now;
            Vec3 at = pose.pos();
            // 拳の動きに遅れて炎が流れる
            if (lag[0] == null || lag[0].distanceToSqr(at) > 9) lag[0] = at;
            lag[0] = lag[0].lerp(at, 1 - Math.exp(-dt * 0.55));
            Vec3 drift = lag[0].subtract(at).add(0, pose.view ? 0.05 : 0.09, 0);
            float s = (pose.view ? 0.115F : 0.215F) * (0.55F + 0.45F * k) * (1 + 0.06F * Mth.sin(now * 0.9F + phase));
            float a = k * (pose.view ? 0.55F : 1);
            Vec3 mid = at.add(pose.forward().scale(-0.35 * s));
            FxPose flat = new FxPose().set(pose.view, mid.x, mid.y, mid.z);
            flat.rot.identity();
            FxDraw o = d.anchor(flat);
            o.billboard(core.alpha(0.8F * a), s * 1.75F, 0);
            o.push();
            o.rotY(now * 7 + phase * 40).rotX(20);
            o.sphere(skin.alpha(a * 0.75F).erode(0.46F + 0.25F * (1 - k)), s);
            o.pop();
            // 流れる舌が五枚
            Vec3 way = drift.normalize();
            float len = (float) Math.min(pose.view ? 0.28 : 0.85, drift.length() * 1.2 + s * (0.9 + 0.35 * Mth.sin(now * 1.1F + phase)));
            o = d.anchor(flat).face(way).rotX(90);
            for (int i = 0; i < 5; i++) o.push().rotY(i * 72 + now * 5 + phase * 30).petal(tongue.alpha(a * 0.9F).erode(0.22F + 0.1F * Mth.sin(now * 0.7F + i * 2 + phase)), len, s * 1.25F, 74, 14, 0.6F, 0.9F, 0.5F).pop();
        });
    }
}
