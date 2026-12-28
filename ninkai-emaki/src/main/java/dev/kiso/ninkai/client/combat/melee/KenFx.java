package dev.kiso.ninkai.client.combat.melee;

import dev.kiso.ninkai.client.anim.human.HumanAnimator;
import dev.kiso.ninkai.client.camera.CameraKick;
import dev.kiso.ninkai.client.fx.Curve;
import dev.kiso.ninkai.client.fx.FxAnchor;
import dev.kiso.ninkai.client.fx.FxContext;
import dev.kiso.ninkai.client.fx.FxNode;
import dev.kiso.ninkai.client.fx.FxPath;
import dev.kiso.ninkai.client.fx.FxPose;
import dev.kiso.ninkai.client.fx.FxRamp;
import dev.kiso.ninkai.client.fx.FxRegistry;
import dev.kiso.ninkai.client.fx.FxStyle;
import dev.kiso.ninkai.client.fx.stage.Sakuga;
import dev.kiso.ninkai.client.fx.stage.Stage;
import dev.kiso.ninkai.sound.NkSounds;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

/** 刀の構えの絵: 居合の息の輪、澄んだ一太刀の静けさ、受け流しの火花 */
public final class KenFx {
    /** 息の色。墨の芯に白い縁 */
    private static final FxRamp IKI = FxRamp.stops(0F, 0x8FA0B4, 0.5F, 0xDCE4EC, 1F, 0xFFFFFF);
    private static final FxRamp HAGANE = FxRamp.stops(0F, 0x9A3A12, 0.35F, 0xF08A2C, 0.7F, 0xFFE2A0, 1F, 0xFFFFFF);

    private KenFx() {}

    public static void register() {
        FxRegistry.register("melee/iai_iki", KenFx::iki);
        FxRegistry.register("melee/iai_kiwami", KenFx::kiwami);
        FxRegistry.register("clash/nagashi", KenFx::nagashi);
    }

    private static boolean own(LivingEntity who) {
        return FxAnchor.firstPerson(who);
    }

    private static float ease(float t) {
        t = Mth.clamp(t, 0, 1);
        return t * t * (3 - 2 * t);
    }

    /** 溜めている間、細い筆の輪がゆっくり閉じる。閉じきる所で鯉口が鳴り、柄もとに小さな光。離すのはその時 */
    private static void iki(FxContext c) {
        if (!(c.entity() instanceof LivingEntity who)) return;
        int first = (int) c.param(0, 24), breath = Math.max(8, (int) c.param(1, 20));
        FxStyle ring = FxStyle.ring(0.94F, 0.035F).ramp(IKI).heat(0.9F).glow(0.55F).bloom(0.25F).soft(0);
        FxStyle glint = FxStyle.sprite("blast_flash").ramp(IKI).glow(1).bloom(0.9F).soft(0).front();
        FxAnchor hand = FxAnchor.bone(who, "hand_r");
        FxPose pose = new FxPose();
        FxNode[] me = {null};
        float[] end = {-1}, turn = {c.rand(0, 360)};
        me[0] = c.draw(130, (d, t, age) -> {
            HumanAnimator a = HumanAnimator.peek(who);
            if (end[0] < 0 && age > 5 && (a == null || !a.playing("sword_tame_hold"))) end[0] = age;
            float fade = end[0] < 0 ? 1 : 1 - (age - end[0]) / 2F;
            if (fade <= 0) {
                me[0].kill();
                return;
            }
            float into = age < first ? age / first : ((age - first) % breath) / breath;
            boolean again = age >= first;
            // 吸う息は速く入り、閉じ際はゆっくり待たせない: 一定の速さで閉じる（目で合わせられるように）
            float open = 1 - into, show = ease(into * 5) * fade;
            Vec3 at;
            float r;
            if (own(who)) {
                Vec3 look = who.getViewVector(d.partial());
                at = who.getEyePosition(d.partial()).add(look.scale(2.2));
                r = 0.05F + 0.62F * open;
            } else {
                at = who.getPosition(d.partial()).add(0, who.getBbHeight() * 0.56, 0);
                r = 0.10F + 1.25F * open;
            }
            float thin = Mth.lerp(open, 0.10F, 0.022F);
            d.billboard(ring.a(0.94F, thin).alpha(show * (0.35F + 0.6F * into)), at, r, turn[0]);
            // 鳴った瞬間の光（前後 3tick）
            float since = again ? (age - first) % breath : 99;
            if (since < 3.2F && hand.resolve(d.partial(), pose)) d.anchor(pose).faceCamera().billboard(glint.frameAt(0.1F + since * 0.22F).alpha(fade), (pose.view ? 0.10F : 0.26F) * (1 - since / 4F), 20);
            if (since < 3.2F && own(who)) d.billboard(glint.frameAt(0.1F + since * 0.22F).alpha(fade * 0.9F), at, 0.16F * (1 - since / 4F), 20);
        });
        for (int i = 0; i < 5; i++) {
            int when = first + breath * i;
            c.after(when, () -> {
                if (end[0] < 0 && who.isAlive()) NkSounds.play(who, "sword.koiguchi", 1F, 1.05F);
            });
        }
    }

    /** 澄んだ一太刀: 色と音が退き、当たる瞬間に白い一線が場を貫く。params = [当たるまで, 形] */
    private static void kiwami(FxContext c) {
        if (!(c.entity() instanceof LivingEntity who)) return;
        int hit = Math.max(1, (int) c.param(0, 5)), kind = (int) c.param(1, 0);
        if (c.mine()) {
            Stage.hush(hit + 4);
            Sakuga.arm(hit + 12);
            c.after(Math.max(0, hit - 2), () -> Sakuga.look(Sakuga.Look.GENGA, 1, 4, 5, 0x14171E, 0xF2F4F6));
        }
        Vec3 flat = new Vec3(c.dir.x, 0, c.dir.z).normalize(), right = new Vec3(-flat.z, 0, flat.x);
        FxStyle core = FxStyle.strip().ramp(FxRamp.WHITE).heat(1.6F).glow(1).bloom(1.2F).soft(0).bias(0.6F);
        FxStyle edge = FxStyle.strip().ramp(FxRamp.stops(0F, 0x10131C, 1F, 0x2A3348)).glow(0).bloom(0).soft(0);
        FxPath path = new FxPath();
        c.after(hit, () -> {
            Vec3 eye = who.position().add(0, who.getBbHeight() * (own(who) ? 0.80 : 0.66), 0), mid = eye.add(flat.scale(own(who) ? 2.6 : 1.7));
            // 一文字・抜け=横一線、昇り=縦一線
            Vec3 way = kind == 2 ? new Vec3(0, 1, 0).add(right.scale(0.12)).normalize() : right.add(0, 0.05, 0).normalize();
            double reach = kind == 1 ? 9 : 7;
            c.draw(9, (d, t, age) -> {
                float open = 1 - (float) Math.pow(1 - Mth.clamp((age + 0.6F) / 1.6F, 0, 1), 3), thin = 1 - ease((age - 2F) / 7F);
                if (thin <= 0) return;
                for (int pass = 0; pass < 2; pass++) {
                    path.clear();
                    for (int i = 0; i <= 20; i++) {
                        double u = i / 10.0 - 1;
                        float w = (float) Math.pow(1 - Math.abs(u), 0.55) * thin;
                        path.add(mid.x + way.x * u * reach * open, mid.y + way.y * u * reach * open, mid.z + way.z * u * reach * open, (pass == 0 ? 0.085F : 0.032F) * w, 1);
                    }
                    d.ribbon(pass == 0 ? edge : core, path);
                }
            });
            if (who == Minecraft.getInstance().getCameraEntity()) CameraKick.add(0, 0, kind == 2 ? 0 : -1.2F);
        });
    }

    /** 受け流し: 刃の上を滑った火花が、相手の抜けていく側へ長い尾を引く。params = [体の逃げた側] */
    private static void nagashi(FxContext c) {
        if (!(c.entity() instanceof LivingEntity who)) return;
        boolean own = own(who);
        Vec3 dir = c.dir, at = c.pos;
        if (own) {
            Vec3 look = who.getLookAngle();
            at = who.getEyePosition().add(look.scale(1.15)).add(0, 0.16, 0);
        }
        Vec3 from = at.subtract(dir.scale(own ? 0.35 : 0.5));
        float s = own ? 0.55F : 1F;
        FxStyle spark = FxStyle.spark().ramp(HAGANE).glow(1).bloom(0.9F);
        for (int i = 0; i < 5; i++) {
            float k = i / 4F;
            Vec3 p = from.add(dir.scale(k * (own ? 0.8 : 1.15)));
            c.after(i, () -> c.emit(spark).at(p).dir(dir.add(0, 0.28, 0), 16).speed(0.20F, 0.62F * s).gravity(0.035F).drag(0.92F).bounce(0.45F).life(6, 15).size(0.014F * s, 0.032F * s)
                .sizeCurve(Curve.SHRINK).alpha(Curve.ONE).streak(1.6F).burst(7));
        }
        // 刃に沿って走る一筋の光
        FxStyle line = FxStyle.strip().ramp(HAGANE).heat(1.3F).glow(1).bloom(0.9F).soft(0).front();
        FxPath path = new FxPath();
        Vec3 start = from, way = dir.scale(own ? 0.8 : 1.15);
        c.draw(6, (d, t, age) -> {
            float head = Mth.clamp((age + 0.8F) / 3.2F, 0, 1), tail = Mth.clamp((age - 1.4F) / 4F, 0, 1);
            path.clear();
            for (int i = 0; i <= 8; i++) {
                float u = Mth.lerp(i / 8F, tail, head);
                path.add(start.x + way.x * u, start.y + way.y * u, start.z + way.z * u, 0.030F * s * Mth.sin(Mth.PI * (0.08F + 0.88F * i / 8F)), 1);
            }
            if (head > tail + 0.02F) d.ribbon(line, path);
        });
        c.light(2.6F, 0xFFC27A, 0.8F, 5);
        if (who == Minecraft.getInstance().getCameraEntity()) CameraKick.add(-0.5F, 0, c.param(0, 1) * 1.6F);
    }
}
