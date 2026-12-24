package dev.kiso.ninkai.client.item.tool;

import dev.kiso.ninkai.client.fx.Curve;
import dev.kiso.ninkai.client.fx.EntityFx;
import dev.kiso.ninkai.client.fx.FxAnchor;
import dev.kiso.ninkai.client.fx.FxContext;
import dev.kiso.ninkai.client.fx.FxDebris;
import dev.kiso.ninkai.client.fx.FxDraw;
import dev.kiso.ninkai.client.fx.FxGlyph;
import dev.kiso.ninkai.client.fx.FxPath;
import dev.kiso.ninkai.client.fx.FxPose;
import dev.kiso.ninkai.client.fx.FxRamp;
import dev.kiso.ninkai.client.fx.FxRegistry;
import dev.kiso.ninkai.client.fx.FxScreen;
import dev.kiso.ninkai.client.fx.FxStyle;
import dev.kiso.ninkai.client.item.ItemBrush;
import dev.kiso.ninkai.client.jutsu.CoreCurve;
import dev.kiso.ninkai.combat.Targets;
import dev.kiso.ninkai.fx.FxPayload;
import dev.kiso.ninkai.item.tool.ThrownTool;
import dev.kiso.ninkai.item.tool.Windmill;
import dev.kiso.ninkai.util.NkId;
import java.util.ArrayDeque;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

/** 刃物・鋼糸・身代わりの見た目。爆符と玉は {@link BombFx} */
final class ToolFx {
    private static final ResourceLocation BARK = ResourceLocation.withDefaultNamespace("textures/block/spruce_log.png");
    private static final FxRamp WOOD = FxRamp.stops(0F, 0x2A1A10, 0.3F, 0x5E3E24, 0.6F, 0xA87C4C, 0.85F, 0xD8B27C, 1F, 0xF2DDB0);

    private ToolFx() {}

    static void register() {
        BombFx.register();
        FxRegistry.register("item/pierce", ToolFx::pierce);
        FxRegistry.register("item/needle_bind", ToolFx::needleBind);
        FxRegistry.register("item/spark", ToolFx::spark);
        FxRegistry.register("item/stick", ToolFx::stick);
        FxRegistry.register("item/wire_cut", ToolFx::wireCut);
        FxRegistry.register("item/windmill_catch", ToolFx::windmillCatch);
        FxRegistry.register("item/migawari", ToolFx::migawari);
        FxRegistry.registerEntity("item/thrown", (ThrownTool e) -> new Flight(e));
        FxRegistry.registerEntity("item/windmill", (Windmill e) -> new Wheel(e));
    }

    static FxContext context(Entity e, String id) {
        return new FxContext(new FxPayload(NkId.of(id), e.position(), Vec3.ZERO, Vec3.ZERO, 1, -1, e.getId(), -1, e.getId() * 31, new float[0]));
    }

    // ------------------------------------------------------------ 刃

    /** 突き抜ける一筋の光と、朱墨の飛沫 */
    private static void pierce(FxContext c) {
        float s = c.scale;
        Vec3 v = c.dir;
        FxStyle line = FxStyle.strip().ramp(ItemBrush.BLADE).heat(1.1F).glow(0.6F).bloom(0.7F).soft(0), under = FxStyle.strip().ramp(ItemBrush.SHU).heat(0.4F).glow(0).bloom(0).soft(0);
        FxStyle star = FxStyle.sprite("hit_light").ramp(ItemBrush.SHU).heat(1.0F).glow(0.2F).bloom(0.35F).soft(0).bias(0.2F);
        float turn = c.rand(0, 360);
        c.draw(7, (d, t, age) -> {
            float k = CoreCurve.out(t);
            Vec3 a = c.pos.add(v.scale(-0.55 * s * (1 - k))), b = c.pos.add(v.scale((0.35 + 0.75 * k) * s));
            d.beam(under, a, b, 0.055F * s * (1 - t));
            d.beam(line, a, b, 0.022F * s * (1 - t));
            d.billboard(star.frameAt(t), c.pos, 0.42F * s, turn);
        });
        c.emit("ink_drip").ramp(ItemBrush.SHU).matte().at(c.pos).dir(v, 32).speed(0.10F * s, 0.30F * s).gravity(0.028F).drag(0.95F).life(12, 22).size(0.030F * s, 0.060F * s).sizeCurve(Curve.SHRINK).streak(0.8F).stick().burst(Math.max(4, Math.round(9 * s)));
        c.emit("smoke_poof_small").ramp(ItemBrush.SHU).matte().soft(0.3F).at(c.pos).dir(v, 30).speed(0.03F, 0.08F).drag(0.85F).life(8, 13).size(0.10F * s, 0.17F * s).alpha(0.55F, Curve.PUFF).burst(2);
    }

    /** 三本目の千本で経絡を縫われる: 「止」の一字が胸に打たれ、影へ三筋の糸が張る */
    private static void needleBind(FxContext c) {
        Entity e = c.entity();
        if (e == null) return;
        Vec3 at = e.position();
        double g = Targets.groundY(c.level, at.x, at.y + 0.3, at.z, 0, 3);
        Vec3 foot = new Vec3(at.x, Double.isNaN(g) ? at.y : g, at.z);
        float h = e.getBbHeight(), w = Math.max(0.6F, e.getBbWidth()), turn = c.rand(0, 120);
        FxStyle silk = FxStyle.strip().ramp(ItemBrush.BLADE).heat(0.95F).glow(0.4F).bloom(0.4F).soft(0), dark = FxStyle.strip().ramp(ItemBrush.SUMI).glow(0).bloom(0).soft(0);
        FxStyle ink = FxGlyph.style('止', ItemBrush.SUMI).glow(0).bloom(0).soft(0).bias(0.55F), red = FxGlyph.style('止', ItemBrush.SHU).glow(0.15F).bloom(0.3F).soft(0).bias(0.6F);
        FxStyle ring = FxStyle.brushRing(0.86F, 0.10F).ramp(ItemBrush.SHU).glow(0.1F).bloom(0.2F).soft(0).bias(0.5F), blot = FxStyle.sprite("ink_blot").ramp(ItemBrush.SUMI).glow(0).bloom(0).alpha(0.7F);
        c.draw(30, (d, t, age) -> {
            float gone = CoreCurve.smooth((age - 20) / 10F), in = CoreCurve.out(age / 3F);
            Vec3 now = e.getPosition(d.partial()), core = now.add(0, h * 0.62, 0), chest = core.add(Minecraft.getInstance().gameRenderer.getMainCamera().getPosition().subtract(core).normalize().scale(w * 0.5 + 0.35));
            d.decal(blot.frameAt(0.9F).erode(gone), foot, w * 1.5F * CoreCurve.out(age / 5F), turn, 1);
            for (int i = 0; i < 3; i++) {
                double a = Math.toRadians(turn + i * 120);
                Vec3 pin = foot.add(Math.cos(a) * w * 1.7, 0.02, Math.sin(a) * w * 1.7), from = now.add(Math.cos(a + 0.5) * w * 0.35, h * (0.45 + 0.15 * i), Math.sin(a + 0.5) * w * 0.35);
                Vec3 to = from.lerp(pin, in);
                float hum = 1 + 0.35F * Mth.sin(age * 5 + i);
                d.beam(dark.alpha(1 - gone), from, to, 0.030F);
                d.beam(silk.alpha(1 - gone), from, to, 0.012F * hum);
            }
            float s = 0.40F * (1 + 1.5F * (1 - CoreCurve.out(age / 4F)));
            d.billboard(ring.brush(CoreCurve.out(age / 5F), 0.7F).erode(gone), chest, s * 1.35F, 0);
            d.billboard(ink.erode(Math.max(gone, 1 - Math.min(1, age / 2F))), chest, s * 1.07F, 0);
            d.billboard(red.erode(Math.max(gone, 1 - Math.min(1, age / 2F))), chest, s, 0);
        });
        for (int i = 0; i < 3; i++) {
            double a = Math.toRadians(turn + i * 120);
            Vec3 pin = foot.add(Math.cos(a) * w * 1.7, 0.03, Math.sin(a) * w * 1.7);
            c.emit("smoke_poof_small").ramp(c.dustRamp(pin)).matte().at(pin).upward(40).speed(0.02F, 0.06F).drag(0.85F).life(9, 15).size(0.06F, 0.11F).alpha(0.7F, Curve.PUFF).after(3).burst(3);
        }
    }

    /** 弾かれた刃: 打ち合った所の十字の照りと、低く跳ねる火花 */
    private static void spark(FxContext c) {
        float s = c.scale;
        FxStyle star = FxStyle.sprite("blast_flash").ramp(ItemBrush.STEEL).glow(0.7F).bloom(0.8F).soft(0).bias(0.15F), flare = FxStyle.flare().ramp(ItemBrush.STEEL).heat(1.2F).bloom(0.9F).soft(0).bias(0.2F);
        float turn = c.rand(0, 90);
        c.draw(6, (d, t, age) -> {
            d.billboard(star.frameAt(t), c.pos, 0.30F * s * (0.7F + 0.5F * CoreCurve.out(t)), turn);
            d.billboard(flare.alpha(1 - t), c.pos, 0.42F * s * (1 - 0.4F * t), turn + 20);
            d.light(c.pos, 3.2F * s, 0xFFB050, 1.4F * (1 - t));
        });
        ItemBrush.sparks(c, ItemBrush.STEEL).at(c.pos).dir(c.dir, 46).speed(0.12F * s, 0.40F * s).core().burst(Math.round(11 * s));
        c.emit("smoke_steam").ramp(ItemBrush.KEMURI).matte().at(c.pos).dir(c.dir, 30).speed(0.01F, 0.04F).life(12, 20).size(0.05F * s, 0.10F * s).alpha(0.45F, Curve.PUFF).after(2).burst(2);
    }

    /** 地形に突き立つ: 面から欠片と塵が短く吹き、細いひびが残る */
    private static void stick(FxContext c) {
        float s = c.scale;
        Vec3 n = c.dir;
        FxRamp dust = c.dustRamp(c.pos.subtract(n.scale(0.2)).add(0, 0.02, 0));
        var state = c.level.getBlockState(net.minecraft.core.BlockPos.containing(c.pos.subtract(n.scale(0.1))));
        if (!state.isAir()) {
            dust = FxRamp.from(state.getMapColor(c.level, net.minecraft.core.BlockPos.containing(c.pos)).col);
            FxDebris.burst(c.level, state, c.pos.add(n.scale(0.05)), n, 42, 0.16F * s, Math.max(2, Math.round(5 * s)), 0.05F * s, c.random);
        }
        c.decal(FxStyle.sprite("rock_crack_1").ramp(ItemBrush.SOOT).glow(0).bloom(0).lit(0.8F).alpha(0.75F).frameAt(0.75F), c.pos, n, 0.26F * s, c.rand(0, 360), 70);
        c.emit("smoke_poof_small").ramp(dust).matte().soft(0.2F).at(c.pos.add(n.scale(0.04))).dir(n, 48).speed(0.03F * s, 0.10F * s).drag(0.84F).life(9, 17).size(0.07F * s, 0.14F * s).sizeCurve(Curve.POP).alpha(0.75F, Curve.PUFF).burst(Math.max(3, Math.round(5 * s)));
        c.emit("rock_pebble").ramp(dust).matte().at(c.pos.add(n.scale(0.04))).dir(n, 50).speed(0.06F * s, 0.16F * s).gravity(0.03F).bounce(0.35F).life(14, 24).size(0.016F, 0.032F).burst(5);
    }

    /** 張った糸が鳴る: 糸に沿って光が走り、朱の細い線が残る */
    private static void wireCut(FxContext c) {
        Vec3 v = c.dir;
        FxStyle shine = FxStyle.strip().ramp(ItemBrush.BLADE).heat(1.2F).glow(0.8F).bloom(0.9F).soft(0), cut = FxStyle.strip().ramp(ItemBrush.SHU).heat(0.7F).glow(0.1F).bloom(0.2F).soft(0).bias(0.2F);
        c.draw(9, (d, t, age) -> {
            float k = CoreCurve.out(t), hum = 0.035F * (1 - t) * Mth.sin(age * 6);
            for (int i = -1; i <= 1; i += 2) d.beam(shine, c.pos.add(v.scale(i * (0.1 + 1.9 * k) - i * 0.7 * (1 - t))).add(0, hum, 0), c.pos.add(v.scale(i * (0.1 + 1.9 * k))).add(0, -hum, 0), 0.020F * (1 - t));
            d.beam(cut, c.pos.add(v.scale(-0.48 * k)), c.pos.add(v.scale(0.48 * k)), 0.045F * (1 - t));
        });
        for (int i = -1; i <= 1; i += 2) c.emit("ink_drip").ramp(ItemBrush.SHU).matte().at(c.pos).dir(v.scale(i).add(0, 0.35, 0).normalize(), 26).speed(0.06F, 0.18F).gravity(0.026F).life(12, 20).size(0.022F, 0.045F).sizeCurve(Curve.SHRINK).streak(0.8F).stick().burst(5);
    }

    /** 大風車を受け止める: 手元で風の輪がほどけ、踏みしめた足元から塵が走る */
    private static void windmillCatch(FxContext c) {
        Entity e = c.entity();
        if (e == null) return;
        boolean fp = FxAnchor.firstPerson(e);
        FxAnchor hand = c.bone("hand_r");
        FxPose p = new FxPose();
        FxStyle wind = FxStyle.tile("wind", "noise").uvA(1.4F, 1).scrollA(-0.10F, 0).ramp(FxRamp.WIND).glow(0.1F).bloom(0.2F).calm(0.45F).edge(0.25F, 0.3F).soft(0).front();
        FxStyle flare = FxStyle.flare().ramp(ItemBrush.BLADE).heat(1.2F).bloom(0.8F).soft(0).front();
        float k = fp ? 0.42F : 1F;
        c.draw(12, (d, t, age) -> {
            if (!hand.resolve(d.partial(), p)) return;
            Vec3 at = p.pos();
            p.rot.identity();
            FxDraw o = d.anchor(p);
            for (int i = 0; i < 3; i++) {
                float r = (0.42F + 0.18F * i + 0.35F * CoreCurve.out(t)) * k;
                o.push().rotX(62 + i * 14).rotY(i * 120 - age * 34 * (1 - 0.6F * t)).slash(wind.erode(0.1F + 0.9F * t), r * 0.72F, r, -70, 70).pop();
            }
            if (age < 5) o.billboard(flare.alpha(1 - age / 5F), at.add(o.up().scale(0.22 * k)), 0.36F * k, 25);
        });
        ItemBrush.sparks(c, ItemBrush.STEEL).at(hand).outward().speed(0.05F * k, 0.16F * k).size(0.012F * k + 0.004F, 0.024F * k + 0.004F).burst(6);
        Vec3 foot = e.position();
        c.emit("dust_kick").ramp(c.dustRamp(foot)).matte().soft(0.4F).at(foot.add(0, 0.12, 0)).ring(0.4F, 0.2F).outward().speed(0.08F, 0.16F).drag(0.86F).life(12, 20).size(0.18F, 0.30F).alpha(0.7F, Curve.PUFF).burst(9);
        FxScreen.shake(0.16F * FxScreen.near(foot, 6), 5);
    }

    // ------------------------------------------------------------ 身代わり

    /** 煙が弾け、斬られたはずの体は丸太に。札の貼られた丸太がごとりと落ちて転がり、最後に煙へ戻る */
    private static void migawari(FxContext c) {
        FxContext o = c;
        double g = Targets.groundY(c.level, c.pos.x, c.pos.y, c.pos.z, 1, 6);
        double floor = Double.isNaN(g) ? c.pos.y - 1 : g;
        Vec3 foot = new Vec3(c.pos.x, floor, c.pos.z);
        BombFx.poof(o, c.pos, 1.0F);
        FxStyle bark = FxStyle.texture(BARK), butt = FxStyle.sprite("item_log").ramp(WOOD).matte().soft(0), paper = FxStyle.sprite("talisman").ramp(FxRamp.GREY).matte().soft(0).bias(0.02F);
        float yaw = c.rand(0, 360), r = 0.23F, half = 0.52F;
        int life = 74;
        double top = c.pos.y - floor;
        float fall = (float) Math.sqrt(Math.max(0.05, 2 * (top - r) / 0.055));
        c.draw(life, (d, t, age) -> {
            // 立ったまま現れ、傾きながら落ち、二度跳ねて寝る
            float q = age - 3, tilt = 90 * CoreCurve.in(q / fall), y;
            if (q < fall) y = (float) Math.max(r, top - 0.0275 * Math.max(0, q) * Math.max(0, q));
            else {
                float b = (q - fall) / 7F, b2 = (q - fall - 7) / 4F;
                y = r + (b < 1 ? 0.30F * 4 * b * (1 - b) : b2 < 1 ? 0.07F * 4 * b2 * (1 - b2) : 0);
                tilt = 90 + (b < 1 ? 9 * Mth.sin(b * 3.14F) : 0);
            }
            float roll = q < fall ? 0 : 38 * CoreCurve.out((q - fall) / 24F), gone = age > life - 2 ? 1 : 0;
            if (gone > 0) return;
            d.at(new Vec3(foot.x, floor + y, foot.z)).rotY(yaw).move(0, 0, roll * 0.0040).rotX(tilt).rotY(roll);
            d.push().lathe(bark, 10, 1, (u, v, m) -> m.set(r * (1 + 0.04F * Mth.sin(u * Mth.TWO_PI * 3)), (v - 0.5F) * 2 * half, 1, 1)).pop();
            for (int i = -1; i <= 1; i += 2) d.push().move(0, i * half, 0).rotX(-90 * i).quad(butt, r, r).pop();
            ItemBrush.plate(d.push().move(0, 0.05, r + 0.02).rotZ(8), paper, 0.15F, 0.30F).pop();
        });
        c.after(3 + Mth.ceil(fall), () -> {
            c.emit("dust_kick").ramp(c.dustRamp(foot)).matte().soft(0.4F).at(foot.add(0, 0.1, 0)).ring(0.35F, 0.2F).outward().speed(0.06F, 0.14F).drag(0.86F).life(12, 20).size(0.16F, 0.28F).alpha(0.7F, Curve.PUFF).burst(8);
            c.emit("rock_chip_3").ramp(WOOD).matte().at(foot.add(0, 0.2, 0)).upward(60).speed(0.08F, 0.18F).gravity(0.03F).bounce(0.3F).life(16, 28).size(0.03F, 0.055F).burst(7);
        });
        c.after(life - 5, () -> BombFx.poof(o, foot.add(0, 0.25, 0), 0.55F));
        for (String leaf : new String[] {"leaf_1", "leaf_2"}) c.emit(leaf).ramp(FxRamp.stops(0F, 0x24361A, 0.5F, 0x5F7F36, 1F, 0xC6D67E)).matte().at(c.pos).sphere(0.5F).outward().speed(0.06F, 0.16F).lift(0.05F).drag(0.92F).gravity(0.007F).turbulence(0.014F, 0.8F).tumble().slide().life(36, 64).size(0.05F, 0.08F).erode(Curve.of(0, 0, 0.75F, 0, 1, 1)).burst(7);
    }

    // ------------------------------------------------------------ 飛んでいる間

    /** クナイ・手裏剣・千本の航跡。細く短く、刃の色 */
    private static final class Flight implements EntityFx.Instance {
        private final ThrownTool e;
        private final FxContext c;
        private final ArrayDeque<Vec3> trail = new ArrayDeque<>();
        private final FxPath path = new FxPath(), wide = new FxPath();
        private final FxStyle line = FxStyle.strip().ramp(ItemBrush.BLADE).heat(0.85F).glow(0.35F).bloom(0.3F).soft(0), under = FxStyle.strip().ramp(ItemBrush.BLADE).heat(0.18F).glow(0).bloom(0).soft(0).alpha(0.55F);
        private final FxStyle glint = FxStyle.flare().ramp(ItemBrush.BLADE).heat(1.1F).bloom(0.6F).soft(0);
        private final int keep;
        private final float w;
        private int age;

        Flight(ThrownTool e) {
            this.e = e;
            c = context(e, "item/thrown");
            keep = e.kind() == ThrownTool.Kind.SENBON ? 3 : 4;
            w = switch (e.kind()) {
                case SENBON -> 0.012F;
                case SHURIKEN -> 0.045F;
                default -> 0.032F;
            };
        }

        @Override
        public void tick() {
            age++;
            if (e.stuck()) {
                if (!trail.isEmpty()) trail.removeFirst();
            } else {
                trail.addLast(e.position());
                if (trail.size() > keep) trail.removeFirst();
            }
            if (e.kind() == ThrownTool.Kind.BAKUFU_KUNAI && e.fuse() >= 0) BombFx.fuse(c, tail(1), age);
            else if (e.kind() == ThrownTool.Kind.BAKUFU_KUNAI && !e.stuck()) c.emit("smoke_steam").ramp(ItemBrush.KEMURI).matte().at(e.position()).outward().speed(0.004F, 0.015F).life(9, 15).size(0.04F, 0.08F).alpha(0.4F, Curve.PUFF).burst(1);
        }

        /** 柄の尻。札の結んである所 */
        private Vec3 tail(float partial) {
            Entity h = e.host();
            Vec3 at = h == null ? e.getPosition(partial) : e.hostedPos(h.getPosition(partial), ThrownTool.bodyYaw(h));
            Vec3 d = h == null ? Vec3.directionFromRotation(-e.getViewXRot(partial), -e.getViewYRot(partial)) : e.hostedDir(ThrownTool.bodyYaw(h));
            return at.subtract(d.scale(0.62)).subtract(0, 0.10, 0);
        }

        @Override
        public void render(FxDraw d, float partial) {
            if (trail.size() < 2) return;
            boolean fly = !e.stuck();
            path.clear();
            wide.clear();
            int n = trail.size(), i = 0;
            for (Vec3 q : trail) {
                float k = i++ / (float) n;
                path.add(q.x, q.y, q.z, w * k, k);
                wide.add(q.x, q.y, q.z, w * 2.3F * k, k);
            }
            Vec3 now = e.getPosition(partial);
            if (fly) {
                path.add(now.x, now.y, now.z, w, 1);
                wide.add(now.x, now.y, now.z, w * 2.3F, 1);
            }
            d.ribbon(under, wide);
            d.ribbon(line, path);
            if (fly && (e.getId() + age) % 5 == 0) d.billboard(glint.alpha(0.8F), now, 0.16F + w * 2, e.getId() * 40);
        }
    }

    /** 大風車の航跡: 回る刃が引く二重の風の弧と、地面すれすれで巻き上がる塵と草 */
    private static final class Wheel implements EntityFx.Instance {
        private final Windmill e;
        private final FxContext c;
        private final ArrayDeque<Vec3> trail = new ArrayDeque<>();
        private final FxPath path = new FxPath();
        private final FxStyle wind = FxStyle.tile("wind", "noise").uvA(1.2F, 1).scrollA(-0.12F, 0).ramp(FxRamp.WIND).glow(0.08F).bloom(0.2F).calm(0.45F).edge(0.3F, 0.3F), steel = FxStyle.strip().ramp(ItemBrush.BLADE).heat(1.0F).glow(0.5F).bloom(0.5F).soft(0);
        private final FxStyle wake = FxStyle.tile("wind", "noise").uvA(1.6F, 1).scrollA(-0.06F, 0).ramp(FxRamp.WIND).glow(0.06F).bloom(0.1F).calm(0.4F).edge(0.2F, 0.35F).erode(0.25F);
        private int age;

        Wheel(Windmill e) {
            this.e = e;
            c = context(e, "item/windmill");
        }

        @Override
        public void tick() {
            Vec3 at = e.position();
            trail.addLast(at);
            if (trail.size() > 6) trail.removeFirst();
            double g = Targets.groundY(c.level, at.x, at.y, at.z, 0, 3);
            if (!Double.isNaN(g) && age++ % 2 == 0) {
                Vec3 foot = new Vec3(at.x, g + 0.08, at.z);
                c.emit("dust_kick").ramp(c.dustRamp(foot)).matte().soft(0.4F).at(foot).ring(0.4F, 0.3F).tangent().speed(0.05F, 0.12F).drag(0.88F).life(12, 20).size(0.16F, 0.30F).alpha(0.55F, Curve.PUFF).burst(2);
                c.emit("kusa").ramp(FxRamp.stops(0F, 0x2A3C1A, 0.5F, 0x6A8A3A, 1F, 0xC2D486)).matte().at(foot).ring(0.5F, 0.3F).tangent().speed(0.06F, 0.14F).lift(0.08F).gravity(0.012F).tumble().life(16, 28).size(0.03F, 0.05F).burst(1);
            }
        }

        @Override
        public void render(FxDraw d, float partial) {
            Vec3 now = e.getPosition(partial), v = e.getDeltaMovement();
            path.clear();
            int n = trail.size(), i = 0;
            for (Vec3 q : trail) {
                float k = i++ / (float) n;
                path.add(q.x, q.y, q.z, 0.42F * k, 0.6F * k);
            }
            path.add(now.x, now.y, now.z, 0.45F, 0.6F);
            if (path.size() > 2) d.ribbon(wake, path);
            float spin = -e.age(partial) * 52F;
            d.at(now).rotY((float) (Mth.atan2(v.x, v.z) * Mth.RAD_TO_DEG)).rotZ(14);
            for (int k = 0; k < 4; k++) {
                d.push().rotY(spin + k * 90).slash(wind.erode(0.12F), 0.72F, 1.16F, 0, 74).pop();
                d.push().rotY(spin + k * 90).slash(steel, 1.12F, 1.18F, 12, 74).pop();
            }
        }
    }
}
