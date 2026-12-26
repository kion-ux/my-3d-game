package dev.kiso.ninkai.client.item.soubi;

import dev.kiso.ninkai.client.fx.Curve;
import dev.kiso.ninkai.client.fx.FxAnchor;
import dev.kiso.ninkai.client.fx.FxContext;
import dev.kiso.ninkai.client.fx.FxRamp;
import dev.kiso.ninkai.client.fx.FxRegistry;
import dev.kiso.ninkai.client.fx.FxStyle;
import dev.kiso.ninkai.client.jutsu.CoreCurve;
import dev.kiso.ninkai.fx.FxPayload;
import dev.kiso.ninkai.item.soubi.SoubiSet;
import dev.kiso.ninkai.util.NkId;
import java.util.Map;
import java.util.WeakHashMap;
import javax.annotation.Nullable;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.common.NeoForge;

/** 一式の働きの、小さな目印。忍装束の足もとの墨の輪、鎖の火花、胴丸の緒の光、陣羽織の金糸 */
final class SoubiFx {
    /** {@link #flash} の種類 */
    static final int DOUMARU = 0, JINBAORI = 1;
    private static final float[] RISE = {1.2F, 3F}, FADE = {9F, 26F}, PEAK = {0.75F, 1F};
    private static final Map<Entity, float[]> FLASH = new WeakHashMap<>(), STEPS = new WeakHashMap<>();

    static final FxRamp SUMI = FxRamp.stops(0F, 0x07070C, 0.4F, 0x1B1C28, 0.75F, 0x3E4256, 1F, 0x7C8098);
    private static final FxRamp IRON = FxRamp.stops(0F, 0x4A1E0A, 0.3F, 0xC2581A, 0.65F, 0xFFC25A, 1F, 0xFFF6DC), KIN = FxRamp.stops(0F, 0x4A2A0A, 0.35F, 0xB87A22, 0.7F, 0xF4CE72, 1F, 0xFFF8E0);

    private SoubiFx() {}

    static void register() {
        FxRegistry.register("soubi/ashioto", SoubiFx::ripple);
        FxRegistry.register("soubi/kusari", SoubiFx::sparks);
        FxRegistry.register("soubi/doumaru", SoubiFx::plates);
        FxRegistry.register("soubi/doumaru_ochiru", SoubiFx::landing);
        FxRegistry.register("soubi/jinbaori", SoubiFx::threads);
        NeoForge.EVENT_BUS.addListener(ClientTickEvent.Post.class, e -> steps());
    }

    // ------------------------------------------------------------ 衣の光

    /** 衣そのものを光らせる。描く側は {@link #flash} で今の強さを読む */
    static void light(Entity e, int kind) {
        FLASH.computeIfAbsent(e, k -> new float[] {-999F, -999F})[kind] = e.tickCount;
    }

    static float flash(@Nullable Entity e, int kind) {
        float[] at = e == null ? null : FLASH.get(e);
        if (at == null) return 0F;
        float t = e.tickCount + Minecraft.getInstance().getTimer().getGameTimeDeltaPartialTick(true) - at[kind];
        if (t < 0F || t > RISE[kind] + FADE[kind]) return 0F;
        float k = t < RISE[kind] ? t / RISE[kind] : 1F - (t - RISE[kind]) / FADE[kind];
        return PEAK[kind] * k * (0.6F + 0.4F * k);
    }

    // ------------------------------------------------------------ 忍装束

    /** 歩幅ごとに、足の下へ墨の輪をひとつ。音の代わりに見える */
    private static void steps() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null || mc.isPaused()) return;
        for (AbstractClientPlayer p : mc.level.players()) {
            if (!p.onGround() || p.isSpectator() || p.isInvisible() || p.isInWater() || p.distanceToSqr(mc.player) > 24 * 24 || !SoubiSet.SHINOBI.full(p)) continue;
            float[] s = STEPS.computeIfAbsent(p, k -> new float[2]);
            double dx = p.getX() - p.xo, dz = p.getZ() - p.zo, go = Math.sqrt(dx * dx + dz * dz);
            if (go < 0.06) continue;
            s[0] += (float) go;
            if (s[0] < (p.isSprinting() ? 1.7F : 1.25F)) continue;
            s[0] = 0F;
            s[1] = 1F - s[1];
            double side = s[1] > 0.5F ? 0.13 : -0.13;
            Vec3 at = new Vec3(p.getX() - dz / go * side, p.getY(), p.getZ() + dx / go * side);
            FxRegistry.handle(new FxPayload(NkId.of("soubi/ashioto"), at, new Vec3(dx / go, 0, dz / go), Vec3.ZERO, p == mc.player && mc.options.getCameraType().isFirstPerson() ? 0.75F : 1F, -1, p.getId(), -1, p.getRandom().nextInt(), new float[0]));
        }
    }

    private static void ripple(FxContext c) {
        FxStyle ink = FxStyle.brushRing(0.62F, 0.20F).ramp(SUMI).heat(0.5F).glow(0).bloom(0).lit(0.6F), blot = FxStyle.sprite("ink_blot").ramp(SUMI).heat(0.35F).glow(0).bloom(0).lit(0.6F);
        float yaw = c.rand(0, 360), size = 0.42F * c.scale;
        Vec3 at = c.pos.add(0, 0.015, 0);
        c.draw(13, (d, t, age) -> {
            float k = CoreCurve.out(t);
            d.at(at).rotY(yaw).ring(ink.alpha(0.62F * (1 - t * 0.5F)).erode(Mth.clamp(t * 1.25F - 0.25F, 0, 1)), size * (0.35F + 0.65F * k), 0.05F);
        });
        c.decal(blot.alpha(0.5F), at, size * 0.55F, yaw, 16);
    }

    // ------------------------------------------------------------ 鎖帷子

    private static void sparks(FxContext c) {
        c.emit(FxStyle.spark()).ramp(IRON).heat(1.2F).glow(1).at(c.pos).sphere(0.12F).dir(c.dir, 80).speed(0.10F, 0.34F).gravity(0.035F).drag(0.92F).bounce(0.4F)
            .streak(2.2F).life(7, 15).size(0.022F, 0.045F).burst(16);
        FxStyle ring = FxStyle.ring(0.8F, 0.10F).ramp(IRON).heat(0.9F).glow(0.7F).bloom(0.5F);
        float roll = c.rand(0, 360);
        c.draw(6, (d, t, age) -> {
            for (int i = 0; i < 3; i++) d.at(c.pos).face(c.dir).rotY(0).billboard(ring.alpha(1 - t).erode(t), c.pos.add(c.dir.scale(0.02 * i)), 0.16F + 0.34F * CoreCurve.out(t) * (1 + 0.25F * i), roll + 60 * i);
        });
    }

    // ------------------------------------------------------------ 黒鉄の胴丸

    private static void plates(FxContext c) {
        Entity e = c.entity();
        if (e != null) light(e, DOUMARU);
        c.emit(FxStyle.spark()).ramp(IRON).heat(0.9F).glow(1).at(c.pos).sphere(0.1F).dir(c.dir, 65).speed(0.08F, 0.26F).gravity(0.04F).drag(0.92F).bounce(0.4F).streak(1.8F).life(6, 13).size(0.02F, 0.04F).burst(9);
        c.emit("smoke_poof").ramp(c.dustRamp(c.pos)).matte().soft(0.4F).at(c.pos).sphere(0.12F).dir(c.dir, 60).speed(0.02F, 0.07F).drag(0.86F).life(9, 18).size(0.10F * c.scale, 0.24F * c.scale)
            .sizeCurve(Curve.of(0, 0.5F, 0.4F, 1, 1, 1.25F)).erode(Curve.of(0, 0, 0.5F, 0.2F, 1, 1)).burst(4);
    }

    private static void landing(FxContext c) {
        Entity e = c.entity();
        if (e != null) light(e, DOUMARU);
        FxRamp dust = c.dustRamp(c.pos);
        FxStyle ring = FxStyle.tile("smoke", "noise").uvA(6, 1).uvB(9, 2).ramp(dust).matte().calm(0.4F).soft(0.4F).edge(0.02F, 0.4F);
        float r = 1.7F * c.scale;
        c.draw(14, (d, t, age) -> d.groundRing(ring.alpha(0.75F).erode(Mth.clamp(t * 1.2F, 0, 1)), c.pos, r * CoreCurve.out(t) * 0.55F, r * CoreCurve.out(t), 0.16F * (1 - t), c.ground(r)));
        c.emit("smoke_poof").ramp(dust).matte().soft(0.6F).at(c.pos.add(0, 0.1, 0)).ring(0.4F * c.scale, 0.15F).outward().speed(0.06F, 0.16F).drag(0.84F).life(14, 26).size(0.22F, 0.46F)
            .sizeCurve(Curve.of(0, 0.5F, 0.4F, 1, 1, 1.3F)).erode(Curve.of(0, 0, 0.55F, 0.15F, 1, 1)).burst(10);
        c.debris(c.pos.add(0, 0.1, 0), new Vec3(0, 1, 0), 50, 0.16F * c.scale, 6, 0.08F);
    }

    // ------------------------------------------------------------ 上忍の陣羽織

    /** 金糸が光り、裾が煽られて開く。解けた糸が幾筋か舞い上がる */
    private static void threads(FxContext c) {
        Entity e = c.entity();
        if (e == null) return;
        light(e, JINBAORI);
        if (FxAnchor.firstPerson(e)) return;
        c.emit(FxStyle.spark()).ramp(KIN).heat(0.9F).glow(0.9F).at(e.position().add(0, 0.45, 0)).ring(0.42F, 0.2F).upward(35).speed(0.05F, 0.14F).lift(0.004F).drag(0.94F).turbulence(0.02F, 1.2F)
            .streak(1.6F).life(12, 24).size(0.016F, 0.034F).burst(14);
    }
}
