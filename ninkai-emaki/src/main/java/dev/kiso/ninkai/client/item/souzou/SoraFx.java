package dev.kiso.ninkai.client.item.souzou;

import dev.kiso.ninkai.client.fx.Curve;
import dev.kiso.ninkai.client.fx.FxAnchor;
import dev.kiso.ninkai.client.fx.FxCapture;
import dev.kiso.ninkai.client.fx.FxContext;
import dev.kiso.ninkai.client.fx.FxGround;
import dev.kiso.ninkai.client.fx.FxPose;
import dev.kiso.ninkai.client.fx.FxRamp;
import dev.kiso.ninkai.client.fx.FxRegistry;
import dev.kiso.ninkai.client.fx.FxScreen;
import dev.kiso.ninkai.client.fx.FxStyle;
import dev.kiso.ninkai.client.fx.stage.Stage;
import dev.kiso.ninkai.client.item.ItemBrush;
import dev.kiso.ninkai.client.jutsu.CoreCurve;
import dev.kiso.ninkai.client.model.NkModelInstance;
import dev.kiso.ninkai.item.souzou.SouzouNet;
import dev.kiso.ninkai.item.souzou.SunadokeiItem;
import java.util.Map;
import java.util.WeakHashMap;
import javax.annotation.Nullable;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.RenderFrameEvent;
import net.neoforged.neoforge.common.NeoForge;

/** 砂時計・鈴・刷毛を使った時の見た目と、空を毎フレーム滑らかに回す仕事 */
final class SoraFx {
    private static final FxRamp GOFUN = FxRamp.stops(0F, 0xA89E8C, 0.4F, 0xDCD4C2, 0.8F, 0xF6F1E4, 1F, 0xFFFFFF);
    private static final FxRamp SUNA = FxRamp.stops(0F, 0x4A3010, 0.4F, 0xB98632, 0.75F, 0xF0CC78, 1F, 0xFFF6D8);
    private static final int[] HIKARI = {0xFFD9A0, 0xFFF6D8, 0xFF9A5C, 0x9CB4FF};
    /** 砂時計を返した時刻 */
    static final Map<LivingEntity, Long> TURNED = new WeakHashMap<>();
    @Nullable private static SouzouNet.SkyTurn turn;
    private static double began;

    private SoraFx() {}

    static void init() {
        SouzouNet.skyTurn = m -> {
            turn = m;
            began = clock();
        };
        NeoForge.EVENT_BUS.addListener(RenderFrameEvent.Pre.class, e -> frame());
        FxRegistry.register("souzou/kokuten", SoraFx::kokuten);
        FxRegistry.register("souzou/tenki", SoraFx::tenki);
        FxRegistry.register("souzou/suzu_katsu", SoraFx::katsu);
        FxRegistry.register("souzou/iyasu", SoraFx::iyasu);
        FxRegistry.register("souzou/suzu_satsu", SoraFx::satsu);
        FxRegistry.register("souzou/kaeru", SoraFx::kaeru);
        FxRegistry.register("souzou/hake", SoraFx::hake);
        FxRegistry.register("souzou/hake_yameru", c -> {
            if (c.entity() != null) STOP.put(c.entity(), c.level.getGameTime());
        });
        FxRegistry.register("souzou/fue", SoraFx::fue);
        FxRegistry.register("souzou/hakushi", SoraFx::hakushi);
    }

    private static double clock() {
        Minecraft mc = Minecraft.getInstance();
        return mc.level == null ? 0 : mc.level.getGameTime() + (double) mc.getTimer().getGameTimeDeltaPartialTick(false);
    }

    /** サーバーと同じ緩急で、空だけは毎フレーム回す */
    private static void frame() {
        ClientLevel l = Minecraft.getInstance().level;
        if (turn == null || l == null) return;
        double t = (clock() - began) / turn.ticks();
        if (t < 0 || t >= 1.02) {
            turn = null;
            return;
        }
        l.setDayTime(turn.from() + (long) ((turn.to() - turn.from()) * (double) SunadokeiItem.ease((float) t)));
    }

    /** 砂時計の返り具合。0→1 で半回転 */
    static void glass(NkModelInstance m, @Nullable LivingEntity holder, Map<NkModelInstance, float[]> state) {
        float[] v = state.computeIfAbsent(m, k -> {
            float[] a = {1};
            k.animator.add((mm, motion, time, dt) -> {
                float s = a[0], flip = CoreCurve.back(Mth.clamp((s * 36 - 5) / 8F, 0, 1)), run = Mth.clamp((s * 36 - 9) / 24F, 0, 1);
                // 返した直後は、上に砂が満ちている。落ち切れば、また返せる
                mm.rotate(mm.bone("waku"), 0F, 0F, s >= 1 ? 0 : (flip - 1) * 180F);
                float up = s >= 1 ? 1 : s * 36 < 9 ? 0.15F + 0.85F * flip : Mth.lerp(run, 1, 0.35F);
                mm.scale(mm.bone("suna_u"), 0.35F + 0.65F * up, Math.max(0.05F, up), 0.35F + 0.65F * up);
                float down = s >= 1 ? 0.55F : Mth.lerp(run, 0.2F, 1);
                mm.scale(mm.bone("suna_s"), 0.6F + 0.4F * down, down, 0.6F + 0.4F * down);
            });
            return a;
        });
        Long at = holder == null ? null : TURNED.get(holder);
        double t = at == null ? 99 : clock() - at;
        v[0] = t < 0 || t > 36 ? 1 : (float) t / 36F;
        m.visible("suji", t > 9 && t < 34);
    }

    /** 笛の向き（呼ぶ相手の口が前へ来る）と、人数の珠 */
    static void whistle(NkModelInstance m, int choice, Map<NkModelInstance, float[]> state) {
        float[] v = state.computeIfAbsent(m, k -> {
            float[] a = {choice / 3, choice / 3}; // 目標, いま
            k.animator.add((mm, motion, time, dt) -> {
                a[1] += (a[0] - a[1]) * (1 - (float) Math.exp(-Math.min(dt, 0.1) * 14));
                mm.rotate(mm.bone("fue"), 0F, 180F * a[1], 40F * Mth.sin(Mth.PI * a[1]));
            });
            return a;
        });
        v[0] = choice / 3;
        for (int i = 0; i < 3; i++) m.visible("tama_" + (i + 1), i <= choice % 3);
    }

    private static void fue(FxContext c) {
        if (!(c.entity() instanceof LivingEntity e)) return;
        boolean oni = c.param(0, 0) > 0, fp = FxAnchor.firstPerson(e);
        int wait = (int) c.param(1, 6);
        FxRamp r = oni ? ItemBrush.SHU : ItemBrush.SUMI;
        // 笛の声は、筆で払った弓なりの弧になって、左右へ開きながら前へ飛ぶ。黒縄衆は墨、鬼哭党は朱
        FxStyle arc = FxStyle.tile("fude", "noise").uvA(1, 1).uvB(3, 1).warp(0.2F).ramp(r).glow(oni ? 0.25F : 0).lit(0.4F).edge(0.04F, 0.16F).edgeSoft(0.2F).soft(0);
        for (int i = 0; i < 5; i++) {
            c.draw(wait + i * 3, 14, (d, t, age) -> {
                Vec3 look = e.getViewVector(d.partial()), side = new Vec3(-look.z, 0, look.x).normalize(), at = e.getEyePosition(d.partial()).add(0, fp ? -0.25 : -0.18, 0);
                float far = (fp ? 1.8F : 0.7F) + 6.5F * CoreCurve.out(t), half = 14 + 16 * t;
                for (int s = -1; s <= 1; s += 2) {
                    int m = s;
                    d.at(at).cloth(arc.erode(CoreCurve.in(t)).alpha((fp ? 0.6F : 0.9F) * (1 - t * t)), 14, 2, (u, v, q) -> {
                        float a = (u - 0.5F) * 2 * half * Mth.DEG_TO_RAD, thick = 0.05F + 0.10F * Mth.sin(Mth.PI * u) * (1 + t), w = far * (0.20F + 0.10F * t) + (v - 0.5F) * thick;
                        Vec3 o = look.scale(far * Mth.cos(a) - 0.25F * far * (1 - Mth.cos(a))).add(side.scale(m * w * Mth.cos(a * 1.6F))).add(0, Mth.sin(a) * far * 0.55F, 0);
                        q.set((float) o.x, (float) o.y, (float) o.z);
                    });
                }
            });
        }
        c.after(wait, () -> ItemBrush.scraps(c, 0.02F, 0.05F).ramp(r).at(e.getEyePosition().add(e.getLookAngle().scale(1.1))).dir(e.getLookAngle(), 24).speed(0.10F, 0.26F).drag(0.9F).life(10, 20).rate(2, 14));
    }

    // ------------------------------------------------------------ 刻転

    private static void kokuten(FxContext c) {
        if (!(c.entity() instanceof LivingEntity e)) return;
        TURNED.put(e, c.level.getGameTime());
        int hour = Mth.clamp((int) c.param(0, 0), 0, 3);
        boolean fp = FxAnchor.firstPerson(e);
        FxAnchor hand = c.bone("hand_r");
        FxPose p = new FxPose();
        FxRamp r = SUNA;
        // 砂時計の口から金の砂がこぼれ、日輪の道のように弧を描いて頭上を渡る
        FxStyle path = FxStyle.tile("smoke", "noise").uvA(5, 1).scrollA(0.05F, 0).uvB(9, 1).scrollB(0.09F, 0).warp(0.35F).ramp(r).glow(0.6F).bloom(0.6F).edge(0.12F, 0.45F).edgeSoft(0.6F).soft(0),
            orb = FxStyle.disc().ramp(hour == 3 ? FxRamp.stops(0F, 0x5C74B8, 0.5F, 0xC8D8FF, 1F, 0xFFFFFF) : FxRamp.stops(0F, 0xB8401C, 0.5F, 0xFFB050, 1F, 0xFFF8DC)).glow(0.7F).bloom(1).soft(0), halo = FxStyle.glow().ramp(r).bloom(0.6F).soft(0);
        Vec3 fore = Vec3.directionFromRotation(0, e.getYRot()), side = new Vec3(-fore.z, 0, fore.x);
        c.draw(6, 32, (d, t, age) -> {
            float k = SunadokeiItem.ease((age + 6) / SunadokeiItem.TURN), out = CoreCurve.in((t - 0.7F) / 0.3F), rad = fp ? 2.2F : 1.75F;
            Vec3 at = e.getPosition(d.partial()).add(fp ? fore.scale(2.4) : Vec3.ZERO).add(0, fp ? 1.1 : 1.15, 0);
            float from = -100, to = -100 + 200 * k;
            d.at(at).cloth(path.erode(out), 40, 2, (u, v, q) -> {
                float a = Mth.lerp(u, Math.max(from, to - 150), to) * Mth.DEG_TO_RAD, w = rad + (v - 0.5F) * 0.26F * Mth.sin(Mth.PI * Math.min(1, u * 1.1F + 0.05F));
                q.set((float) (side.x * Mth.sin(a) * w), Mth.cos(a) * w, (float) (side.z * Mth.sin(a) * w));
                q.alpha = u;
            });
            float a = to * Mth.DEG_TO_RAD;
            Vec3 head = at.add(side.scale(Mth.sin(a) * rad)).add(0, Mth.cos(a) * rad, 0);
            d.billboard(halo.alpha(0.6F * (1 - out)), head, 0.42F, 0);
            d.billboard(orb.alpha(1 - out), head, 0.13F, 0);
            d.light(head, 7, HIKARI[hour], 1.8F * (1 - out));
        });
        c.draw(8, 26, (d, t, age) -> {
            if (!hand.resolve(d.partial(), p)) return;
            d.anchor(p).billboard(halo.alpha(0.35F * (1 - t)), p.pos(), fp ? 0.14F : 0.45F, 0);
        });
        c.after(8, () -> c.emit("sand_grain").ramp(SUNA).glow(0.5F).bloom(0.4F).at(hand).sphere(fp ? 0.02F : 0.12F).outward().speed(0.01F, 0.05F).gravity(0.004F).life(14, 26).size(fp ? 0.006F : 0.02F, fp ? 0.012F : 0.035F).rate(3, 20));
        if (c.mine()) FxScreen.shake(0.06F, 6);
    }

    private static void tenki(FxContext c) {
        if (!(c.entity() instanceof LivingEntity e)) return;
        TURNED.put(e, c.level.getGameTime());
        int next = Mth.clamp((int) c.param(0, 0), 0, 2);
        FxRamp r = next == 0 ? SUNA : next == 1 ? FxRamp.stops(0F, 0x26384C, 0.5F, 0x6C8CA8, 1F, 0xE4F2FA) : FxRamp.stops(0F, 0x1A1630, 0.45F, 0x5A54A0, 0.8F, 0xC0C4FF, 1F, 0xFFFFFF);
        FxStyle cloud = FxStyle.tile("smoke", "noise").uvA(3, 1).scrollA(0.03F, 0).uvB(5, 1).scrollB(0.05F, 0.01F).warp(0.5F).ramp(r).glow(0.15F).lit(0.4F).edge(0.1F, 0.4F).edgeSoft(0.7F).soft(0.4F);
        c.draw(6, 26, (d, t, age) -> {
            float k = CoreCurve.out(t);
            d.at(e.getPosition(d.partial()).add(0, 2.4 + 2.6 * k, 0)).rotY(age * 11).ring(cloud.alpha(0.8F * (1 - t * t)).erode(t * t), 0.3F + 1.2F * k, 1.0F + 3.4F * k);
        });
        if (next == 0) Stage.shine(() -> e.position().add(0, 3, 0), 7, 0xFFE8B0, 0.7F, 4, 6, 14);
        c.emit(next == 0 ? "sand_grain" : next == 1 ? "water_droplet" : "fire_spark").ramp(r).glow(next == 1 ? 0.2F : 0.7F).bloom(0.5F).ring(0.7F, 0.3F).upward(14).speed(0.10F, 0.24F).orbit(5).drag(0.95F).life(14, 26).size(0.025F, 0.05F).rate(4, 8);
    }

    // ------------------------------------------------------------ 活

    private static void katsu(FxContext c) {
        Entity e = c.entity();
        if (e == null) return;
        FxStyle ring = FxStyle.tile("water", "noise").uvA(6, 1).uvB(4, 1).warp(0.3F).ramp(ItemBrush.KINTSUGI).glow(0.7F).bloom(0.7F).edge(0, 0.45F).edgeSoft(0.4F).soft(0.3F);
        FxGround g = c.ground(13);
        FxAnchor hand = c.bone("hand_r");
        // 鈴の三度の音に合わせ、三つの輪
        int[] at = {4, 9, 14};
        for (int i = 0; i < 3; i++) {
            float far = 5 + 3.5F * i;
            c.draw(at[i], 18, (d, t, age) -> {
                float r = 0.6F + far * CoreCurve.out(t);
                d.groundRing(ring.alpha(0.85F * (1 - t)).erode(t * t), c.pos, r * 0.90F, r, 0.16F * (1 - t) + 0.03F, g);
                d.light(e.getPosition(d.partial()).add(0, 1.6, 0), 9, 0xFFE0A0, 1.9F * (1 - t));
            });
        }
        // 鈴の一振りごとに、金の粒が手元から散る
        for (int k : at) c.after(k, () -> c.emit("light_sparkle").ramp(ItemBrush.KINTSUGI).glow(1).bloom(0.8F).at(hand).sphere(0.10F).outward().speed(0.06F, 0.20F).drag(0.86F).gravity(0.006F).life(10, 20).size(0.02F, 0.055F).sizeCurve(Curve.SHRINK).burst(12));
        // 桜の花が舞い降りる
        c.after(8, () -> c.emit("hanabira").pickFrame().tint(0xFFD9E4, 0xFFC2D4, 0xFFF0F2).matte().at(c.pos.add(0, 3.4, 0)).ring(2.6F, 2.4F).upward(180).speed(0.005F, 0.03F).gravity(0.0016F).drag(0.97F).turbulence(0.012F, 0.5F).tumble().life(50, 90).size(0.06F, 0.11F).slide().rate(7, 24));
        Stage.shine(() -> e.position().add(0, 2.2, 0), 7, 0xFFE8B8, 0.65F, 6, 10, 16);
    }

    /** 癒えた者ひとりずつ */
    private static void iyasu(FxContext c) {
        Entity e = c.entity();
        if (e == null) return;
        int wait = 6 + (int) c.param(0, 0);
        float h = e.getBbHeight(), w = e.getBbWidth();
        boolean fp = FxAnchor.firstPerson(e);
        FxStyle veil = FxStyle.tile("water", "noise").uvA(3, 1.4F).scrollA(0.01F, 0.05F).uvB(4, 2).scrollB(-0.01F, 0.08F).warp(0.35F).ramp(ItemBrush.KINTSUGI).glow(0.8F).bloom(0.5F).edge(0, 0.45F).edgeSoft(0.5F).soft(0.3F);
        if (!fp) c.draw(wait, 20, (d, t, age) -> d.at(e.getPosition(d.partial()).add(0, h * 0.9 * CoreCurve.out(t) - 0.1, 0)).cylinder(veil.alpha(0.7F * (1 - t)).erode(t * 0.8F), w * 0.85F, w * 0.95F, h * 0.45F));
        c.after(wait, () -> c.emit("light_sparkle").ramp(ItemBrush.KINTSUGI).glow(1).bloom(0.8F).ring(w * 0.9F, 0.2F).upward(8).speed(0.03F, 0.08F).life(14, 26).size(0.03F, 0.07F).sizeCurve(Curve.BELL).rate(2, 9));
    }

    // ------------------------------------------------------------ 殺

    private static void satsu(FxContext c) {
        Entity e = c.entity();
        if (e == null) return;
        FxGround g = c.ground(16);
        FxStyle wave = FxStyle.tile("fude", "noise").uvA(9, 1).uvB(5, 1).warp(0.5F).ramp(ItemBrush.SUMI).glow(0).lit(0.5F).edge(0, 0.35F).edgeSoft(0.25F).soft(0.3F), lip = FxStyle.tile("water", "noise").uvA(9, 1).uvB(6, 1).warp(0.3F).ramp(ItemBrush.SHU).glow(0.35F).bloom(0.4F).edge(0, 0.45F).edgeSoft(0.3F).soft(0.3F);
        c.draw(4, 17, (d, t, age) -> {
            float r = 0.8F + (float) dev.kiso.ninkai.item.souzou.SuzuItem.SPEED * age;
            d.groundRing(wave.alpha(0.95F).erode(0.1F + 0.9F * t * t), c.pos, r * 0.80F, r, 0.9F * (1 - t) + 0.25F, g);
            d.groundRing(lip.alpha(0.9F * (1 - t)).erode(t * t), c.pos, r * 0.96F, r * 1.01F, 0.3F * (1 - t) + 0.08F, g);
        });
        FxStyle cut = FxStyle.tile("fude", "noise").uvA(1, 1).uvB(3, 1).warp(0.2F).ramp(ItemBrush.SUMI).glow(0).edge(0.05F, 0.2F).edgeSoft(0.15F).soft(0);
        if (!FxAnchor.firstPerson(e)) c.draw(2, 12, (d, t, age) -> d.at(e.getPosition(d.partial()).add(0, 1.25, 0)).rotY(-e.getYRot()).slash(cut.erode(CoreCurve.in(t)), 1.0F, 1.9F, -110, -110 + 220 * CoreCurve.out(age / 4F)));
        if (c.mine()) FxScreen.shake(0.16F, 6);
    }

    /** 敵が墨にほどける */
    private static void kaeru(FxContext c) {
        Entity e = c.entity();
        if (e == null) return;
        float w = c.param(0, 0.6F), h = c.param(1, 1.9F);
        FxStyle ink = FxContext.ghostStyle(ItemBrush.SUMI, 0).fresnel(0, 0).lit(0.4F);
        c.ghost(e, ink, 20);
        Vec3 mid = e.position().add(0, h * 0.5, 0);
        c.emit("ink_cloud").ramp(ItemBrush.SUMI).glow(0).lit(0.6F).at(mid).box(w * 0.5F, h * 0.45F, w * 0.5F).outward().speed(0.008F, 0.04F).lift(0.03F).drag(0.93F).life(18, 34).size(0.16F + 0.12F * w, 0.28F + 0.22F * w).sizeCurve(Curve.POP).alpha(0.85F, Curve.BELL).erode(Curve.of(0, 0, 0.35F, 0.1F, 1, 1)).soft(0.4F).burst((int) Mth.clamp(8 + 6 * w * h, 8, 40));
        c.emit("ink_splash_4").ramp(ItemBrush.SUMI).glow(0).at(mid).sphere(w * 0.4F).outward().speed(0.05F, 0.16F).gravity(0.015F).pickFrame().life(10, 20).size(0.05F, 0.12F).burst(7);
        c.decal(FxStyle.sprite("ink_blot").ramp(ItemBrush.SUMI).glow(0).lit(0.7F), e.position(), 0.5F + w * 0.6F, c.rand(0, 360), 60);
    }

    // ------------------------------------------------------------ 白紙還し

    private static final Map<Entity, Long> STOP = new WeakHashMap<>();

    private static void hake(FxContext c) {
        Entity e = c.entity();
        if (e == null) return;
        int life = (int) c.param(0, 60);
        long born = c.level.getGameTime();
        boolean fp = FxAnchor.firstPerson(e);
        FxStyle white = FxStyle.tile("fude", "noise").uvA(0.35F, 0.5F).uvB(2, 1).warp(0.08F).ramp(FxRamp.stops(0F, 0xE9E2D2, 0.3F, 0xF6F2E8, 1F, 0xFFFFFF)).heat(2.3F).glow(0.45F).lit(0.05F).edge(0F, 0.03F).edgeSoft(0.06F).soft(0);
        Vec3 fore = Vec3.directionFromRotation(0, e.getYRot()), side = new Vec3(-fore.z, 0, fore.x);
        float[] gone = {0};
        // 刷毛の動き(16tで片道)に合わせ、白い帯が一段ずつ目の前へ塗られていく
        c.draw(life + 14, (d, t, age) -> {
            boolean stop = STOP.getOrDefault(e, -1L) >= born;
            if (stop || age > life) gone[0] = Math.min(1, gone[0] + (stop ? 0.07F : 0.09F));
            if (gone[0] >= 1) return;
            Vec3 at = fp ? e.getEyePosition(d.partial()).add(fore.scale(1.5)).add(0, -0.85, 0) : e.getPosition(d.partial()).add(0, 0.25, 0);
            for (int i = 0; i < 4; i++) {
                float k = CoreCurve.smooth((age - i * 15F) / 15F);
                if (k <= 0) continue;
                int s = i % 2 == 0 ? 1 : -1, row = i;
                float rad = fp ? 1.25F : 1.05F, tall = fp ? 0.42F : 0.46F;
                // 三人称では、塗った帯は次の一塗りのうちに乾いて消え、白く変わった体が見える
                float dry = fp ? 0 : CoreCurve.in((age - i * 15F - 9F) / 15F);
                if (dry >= 1) continue;
                d.at(at).cloth(white.erode(Math.max(gone[0], dry)).alpha(fp ? 0.80F : 1), 26, 2, (u, v, q) -> {
                    float a = (-75 + 150 * u * k) * s * Mth.DEG_TO_RAD, x = Mth.sin(a) * rad, z = fp ? 0.25F * Mth.cos(a) : Mth.cos(a) * rad;
                    q.set((float) (side.x * x + fore.x * z), row * (tall * 0.86F) + v * tall + 0.05F * Mth.sin(u * 4 + row), (float) (side.z * x + fore.z * z));
                });
            }
        });
        // 体が端から白い紙へ変わっていく
        if (!fp) c.draw(life + 10, (d, t, age) -> {
            if (gone[0] >= 1 || e.isInvisible()) return;
            FxCapture body = FxCapture.entity(e, d.partial());
            if (body.isEmpty()) return;
            FxStyle paper = FxStyle.ghost(body.texture).uvB(2.2F, 2.2F).ramp(FxRamp.stops(0F, 0xCFC6B4, 0.5F, 0xEDE7DA, 1F, 0xFFFFFF)).heat(1.25F).glow(0.10F).lit(0.55F).soft(0).bias(0.02F);
            // 足先・手先・頭の天辺から胸へ、白が寄っていく
            float k = Math.min(1, age / (life - 6F)), front = 1.35F - 1.65F * k, mid = e.getBbHeight() * 0.70F;
            d.at(e.getPosition(d.partial())).captured(paper.erode(gone[0]), body, (x, y, z) -> Mth.clamp((front - Mth.sqrt(x * x * 2.2F + (y - mid) * (y - mid) * (y > mid ? 2.6F : 0.9F) + z * z * 0.5F)) / 0.30F + 0.5F, 0, 1));
        });
        // 覚えた事が、墨の字屑になって体から剥がれ落ちる
        c.emit("glyph").ramp(ItemBrush.SUMI).glow(0).lit(0.4F).pickFrame().body(e).outward().speed(0.01F, 0.04F).gravity(0.003F).drag(0.95F).turbulence(0.008F, 0.8F).rotation(0, 360).life(18, 34).size(0.05F, 0.10F).erode(Curve.of(0, 0, 0.4F, 0.1F, 1, 1)).rate(fp ? 1 : 2, life);
    }

    private static void hakushi(FxContext c) {
        Entity e = c.entity();
        if (e == null) return;
        boolean fp = FxAnchor.firstPerson(e);
        if (c.mine()) {
            FxScreen.flash(0xFFFBF0, 0.55F, 12);
            FxScreen.shake(0.12F, 6);
        }
        FxStyle fall = FxStyle.tile("fude", "noise").uvA(1, 1).uvB(3, 1).warp(0.18F).ramp(GOFUN).heat(1.15F).glow(0.12F).lit(0.35F).edge(0.02F, 0.10F).edgeSoft(0.12F).soft(0.1F);
        if (!fp) c.draw(5, 24, (d, t, age) -> d.at(e.getPosition(d.partial())).faceCamera().move(0, 0, 0.7).cloth(fall.erode(CoreCurve.in(t)), 18, 3, (u, v, q) -> q.set((v - 0.5F) * 1.5F, 2.5F - 2.5F * u * CoreCurve.out(age / 3F), 0)));
        ItemBrush.scraps(c, 0.04F, 0.09F).ramp(GOFUN).ring(0.7F, 0.4F).upward(50).speed(0.05F, 0.16F).burst(24);
        c.emit("glyph").ramp(ItemBrush.SUMI).glow(0).lit(0.4F).pickFrame().at(e.position().add(0, 1.1, 0)).sphere(0.6F).outward().speed(0.06F, 0.18F).drag(0.88F).gravity(0.002F).rotation(0, 360).life(16, 30).size(0.06F, 0.13F).erode(Curve.of(0, 0, 0.3F, 0.1F, 1, 1)).burst(26);
        FxGround g = c.ground(6);
        FxStyle ring = FxStyle.tile("smoke", "noise").uvA(6, 1).uvB(3, 1).warp(0.3F).ramp(GOFUN).matte().edge(0, 0.4F).edgeSoft(0.5F).soft(0.4F);
        c.draw(6, 16, (d, t, age) -> d.groundRing(ring.alpha(0.7F * (1 - t)).erode(t), c.pos, 2.4F * CoreCurve.out(t), 0.6F + 3.2F * CoreCurve.out(t), 0.2F, g));
    }
}
