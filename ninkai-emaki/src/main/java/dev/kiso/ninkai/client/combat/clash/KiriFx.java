package dev.kiso.ninkai.client.combat.clash;

import dev.kiso.ninkai.client.camera.CameraKick;
import dev.kiso.ninkai.client.fx.Curve;
import dev.kiso.ninkai.client.fx.FxContext;
import dev.kiso.ninkai.client.fx.FxPath;
import dev.kiso.ninkai.client.fx.FxRamp;
import dev.kiso.ninkai.client.fx.FxRegistry;
import dev.kiso.ninkai.client.fx.FxScreen;
import dev.kiso.ninkai.client.fx.FxStyle;
import dev.kiso.ninkai.client.camera.CutList;
import dev.kiso.ninkai.client.fx.stage.Kage;
import dev.kiso.ninkai.client.fx.stage.Stage;
import dev.kiso.ninkai.combat.clash.Clash;
import dev.kiso.ninkai.combat.clash.Tsuba;
import dev.kiso.ninkai.jutsu.JutsuRank;
import java.util.Map;
import java.util.WeakHashMap;
import dev.kiso.ninkai.client.combat.melee.MeleeTrails;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.MovementInputUpdateEvent;
import net.neoforged.neoforge.client.event.RenderFrameEvent;

/** 斬り結び・鍔迫り合い・受けられない攻めへの三つの返しの見た目と、競り合う間の視線 */
final class KiriFx {
    /** 影絵の地は黒、二人は白。光の色だけが得物で変わり、次のこまで裏返る */
    private static final Kage HAGANE = Kage.of(0x0A0808, 0xF6F1E6, 0xF08A2A, 1).flip(1), HAGANE3 = Kage.of(0x0A0808, 0xF6F1E6, 0xF08A2A, 2).flip(1);
    private static final Kage KI = Kage.of(0x070A10, 0xF2F6FA, 0x6FB4E4, 1).flip(1), KI3 = Kage.of(0x070A10, 0xF2F6FA, 0x6FB4E4, 2).flip(1);
    private static final FxRamp SUMI = FxRamp.stops(0F, 0x050406, 0.5F, 0x131016, 1F, 0x2A252E);
    private static final FxRamp SHIRO = FxRamp.stops(0F, 0x9FB0C2, 0.4F, 0xE4ECF4, 1F, 0xFFFFFF);

    /** 競り合いの最中の者と、始まった時刻 */
    private static final Map<Entity, long[]> LOCKS = new WeakHashMap<>();
    private static int foe = -1;
    private static long until, lastFrame;
    /** 返しの間だけ、一人称の目が相手を追う */
    private static int seen = -1;
    private static long seenUntil;

    private KiriFx() {}

    static void register() {
        FxRegistry.register("clash/kiri", KiriFx::kiri);
        FxRegistry.register("clash/suberi", KiriFx::suberi);
        FxRegistry.register("clash/tsuba", KiriFx::tsuba);
        FxRegistry.register("clash/tsuba_oshi", KiriFx::oshi);
        FxRegistry.register("clash/tsuba_kachi", KiriFx::kachi);
        FxRegistry.register("clash/tsuba_toke", c -> free(c.entity(), c.targetEntity()));
        FxRegistry.register("clash/mikiri", KiriFx::mikiri);
        FxRegistry.register("clash/fumi", KiriFx::fumi);
        FxRegistry.register("clash/utsusemi", KiriFx::utsusemi);
    }

    static void init(IEventBus bus) {
        // 競り合う間は、足は止まり、目は相手から離れない
        bus.addListener(MovementInputUpdateEvent.class, e -> {
            if (!held()) return;
            var in = e.getInput();
            in.leftImpulse = in.forwardImpulse = 0;
            in.jumping = in.shiftKeyDown = false;
        });
        bus.addListener(RenderFrameEvent.Pre.class, e -> look());
    }

    static void clear() {
        LOCKS.clear();
        foe = seen = -1;
    }

    private static boolean held() {
        Minecraft mc = Minecraft.getInstance();
        return foe >= 0 && mc.level != null && mc.level.getGameTime() < until;
    }

    private static void look() {
        LocalPlayer p = Minecraft.getInstance().player;
        long now = System.nanoTime();
        float dt = Math.min(0.1F, (now - lastFrame) / 1.0E9F);
        lastFrame = now;
        if (p == null || Minecraft.getInstance().isPaused()) return;
        boolean held = held();
        if (!held && (p.level().getGameTime() >= seenUntil || !Minecraft.getInstance().options.getCameraType().isFirstPerson())) return;
        Entity e = p.level().getEntity(held ? foe : seen);
        if (e == null) return;
        float part = Minecraft.getInstance().getTimer().getGameTimeDeltaPartialTick(false);
        Vec3 d = e.getEyePosition(part).add(0, -0.25, 0).subtract(p.getEyePosition(part));
        float k = 1 - (float) Math.exp(-9 * dt), yaw = Mth.wrapDegrees((float) (Mth.atan2(-d.x, d.z) * Mth.RAD_TO_DEG) - p.getYRot()) * k;
        float pitch = ((float) (-Mth.atan2(d.y, Math.sqrt(d.x * d.x + d.z * d.z)) * Mth.RAD_TO_DEG) - p.getXRot()) * k;
        p.setYRot(p.getYRot() + yaw);
        p.yRotO += yaw;
        p.setXRot(p.getXRot() + pitch);
        p.xRotO += pitch;
    }

    private static void follow(FxContext c, int ticks) {
        if (c.entity() != Minecraft.getInstance().player || c.targetEntity() == null) return;
        seen = c.targetEntity().getId();
        seenUntil = c.level.getGameTime() + ticks;
    }

    private static void free(Entity a, Entity b) {
        LOCKS.remove(a);
        LOCKS.remove(b);
        Entity me = Minecraft.getInstance().player;
        if (me != null && (me == a || me == b)) foe = -1;
    }

    private static float out(float t) {
        float k = 1 - Mth.clamp(t, 0, 1);
        return 1 - k * k * k;
    }

    private static float ease(float t) {
        t = Mth.clamp(t, 0, 1);
        return t * t * (3 - 2 * t);
    }

    private static Clash.Matter matter(FxContext c, int i) {
        return Clash.Matter.values()[Mth.clamp((int) c.param(i, 0), 0, 2)];
    }

    private static boolean near(FxContext c) {
        return ClashFx.firstPerson(c.entity()) || ClashFx.firstPerson(c.targetEntity());
    }

    /** 一人称では、目の前の少し下で噛み合わせる */
    private static Vec3 bite(FxContext c, boolean near) {
        Entity cam = Minecraft.getInstance().getCameraEntity();
        if (!near || cam == null) return c.pos;
        return c.pos.lerp(cam.getEyePosition().add(cam.getLookAngle().scale(1.35)).add(0, -0.22, 0), 0.75);
    }

    private static void sparks(FxContext c, Vec3 at, Vec3 way, float cone, FxRamp ramp, int n, float speed, float size) {
        c.emit(FxStyle.spark()).ramp(ramp).glow(1).bloom(1).at(at).dir(way, cone).speed(speed * 0.2F, speed).gravity(0.034F).drag(0.93F).bounce(0.45F).life(8, 22).size(0.020F * size, 0.042F * size)
            .sizeCurve(Curve.SHRINK).alpha(Curve.ONE).streak(1.7F).burst(n);
    }

    // ------------------------------------------------------------ 斬り結び

    /** params: 何合目, 得物, 止まる tick */
    private static void kiri(FxContext c) {
        int count = Mth.clamp((int) c.param(0, 1), 1, 3);
        boolean chi = matter(c, 1) == Clash.Matter.CHI, wide = count >= 3, near = near(c), ours = KimeFx.ours(c);
        int stop = (int) c.param(2, 3);
        if (wide) free(c.entity(), c.targetEntity());
        MeleeTrails.stop(c.entity());
        MeleeTrails.stop(c.targetEntity());
        FxRamp ramp = chi ? ClashFx.CHI : ClashFx.IRON;
        int rgb = chi ? 0x6FB4E4 : 0xF08A2A;
        Vec3 at = bite(c, near), f = c.dir, r = new Vec3(-f.z, 0, f.x);
        float s = c.scale * (wide ? 1.35F : 0.95F + 0.1F * count) * (near ? 0.45F : 1F);
        LocalPlayer me = Minecraft.getInstance().player;
        if (count >= 2 && me != null && (me == c.entity() || me == c.targetEntity()) && c.entity() != null && c.targetEntity() != null) {
            // 二合目からは、背中に隠れる相手も見えるよう真横へ回る。競り合いの構図へそのまま続く
            Entity a = c.entity(), b = c.targetEntity();
            CutList cuts = CutList.of(me, JutsuRank.B);
            cuts.cut(stop + (wide ? 9 : 5)).from(() -> beside(a, b, r, 3.4, 1.0, f, -0.9)).to(() -> beside(a, b, r, wide ? 4.6 : 3.1, 1.1, f, -0.5)).look(() -> beside(a, b, r, 0, 1.1, f, 0)).fov(-0.06F, 0).roll(wide ? 5F : 3F, 0);
            cuts.out(6).play();
        }
        if (ours) {
            Stage.kage(chi ? wide ? KI3 : KI : wide ? HAGANE3 : HAGANE, () -> at);
            FxScreen.speedLines(wide ? 0.85F : 0.55F, stop + (wide ? 8 : 5), rgb);
            FxScreen.radialBlur(wide ? 0.38F : 0.2F, stop + 3);
            CameraKick.add(wide ? -2.2F : -1.1F, 0, c.rand(-1, 1) * (wide ? 3F : 1.6F));
        }
        // 二振りの刃の跡が、当たった点で交わる
        FxStyle blade = FxStyle.strip().ramp(ramp).heat(1.5F).glow(1).bloom(1.1F).soft(0).bias(0.7F).front();
        float lean = c.rand(26, 40);
        for (int i = 0; i < 2; i++) {
            FxPath p = new FxPath();
            float a = i == 0 ? lean : 180 - lean * 0.8F;
            c.draw(stop + 4, (d, t, age) -> {
                ClashFx.line(p, at, a, (wide ? 1.7F : 1.15F) * s * out((age + 0.6F) / 1.4F), 0.055F * s * (1 - ease((age - stop * 0.6F) / (stop * 0.4F + 4))));
                d.ribbon(blade, p);
            });
        }
        FxStyle star = FxStyle.sprite("blast_flash").ramp(ramp).heat(1.2F).glow(0.9F).bloom(0.8F).soft(0).bias(0.7F).front();
        float rot = c.rand(0, 360);
        c.draw(stop + 1, (d, t, age) -> d.billboard(star.frameAt(0.1F + 0.9F * t), at, 0.62F * s * (1 - 0.4F * t), rot));
        // 火花は二人の間から左右へ、板のように薄く開く
        for (int side = -1; side <= 1; side += 2) sparks(c, at, r.scale(side).add(0, 0.35, 0), 34, ramp, wide ? 34 : 18, wide ? 0.66F : 0.46F, near ? 0.7F : 1.1F);
        c.emit(FxStyle.spark()).ramp(ramp).heat(0.8F).glow(1).bloom(0.8F).at(at).dir(new Vec3(0, 1, 0), 90).speed(0.05F, 0.2F).gravity(0.008F).drag(0.93F).life(16, wide ? 40 : 28).size(0.014F, 0.026F).sizeCurve(Curve.SHRINK)
            .alpha(Curve.ONE).streak(0.6F).burst(wide ? 26 : 12);
        c.draw(7, (d, t, age) -> d.warpRing(at, (wide ? 2.8F : 1.7F) * s, t * 0.9F, 0.18F, 0.8F * (1 - t)));
        c.light(wide ? 8 : 5, chi ? 0xCDE8FF : 0xFFC98A, wide ? 2.6F : 1.6F, stop + 3);
        // 足元の土が、押し合う圧で輪に払われる
        Vec3 ground = c.pos.add(0, -1.25, 0);
        c.emit("smoke_poof_b").ramp(c.dustRamp(ground)).matte().at(ground).ring(0.7F, 0.2F).outward().speed(0.06F, wide ? 0.26F : 0.16F).drag(0.86F).life(12, 22).size(0.14F, wide ? 0.34F : 0.24F).alpha(0.6F, Curve.HOLD_FADE)
            .rotation(0, 360).burst(wide ? 14 : 8);
        FxScreen.shake(wide ? 0.34F : 0.18F, wide ? 8 : 5, at, 10);
    }

    /** 踏ん張った両足が、土に二本の筋を残して滑る */
    private static void suberi(FxContext c) {
        boolean wide = c.param(0, 0) > 0;
        int n = wide ? 11 : 8;
        for (Entity e : new Entity[]{c.entity(), c.targetEntity()}) {
            if (e == null) continue;
            float half = e.getBbWidth() * 0.32F;
            FxPath[] track = {new FxPath(), new FxPath()};
            Vec3[] last = {e.position()};
            boolean own = ClashFx.firstPerson(e);
            c.every(1, i -> {
                if (i >= n || !e.onGround()) return;
                Vec3 at = e.position(), way = at.subtract(last[0]);
                last[0] = at;
                if (way.horizontalDistanceSqr() < 0.0016) return;
                Vec3 f = way.normalize(), r = new Vec3(-f.z, 0, f.x);
                for (int k = 0; k < 2; k++) {
                    Vec3 foot = at.add(r.scale(k == 0 ? half : -half)).add(0, 0.03, 0);
                    c.emit("smoke_poof_b").ramp(c.dustRamp(foot)).matte().at(foot.add(0, 0.06, 0)).dir(f.scale(-0.5).add(0, 0.5, 0), 40).speed(0.03F, 0.12F).drag(0.86F).life(9, 18).size(0.09F, own ? 0.14F : wide ? 0.27F : 0.2F)
                        .alpha(own ? 0.4F : 0.65F, Curve.HOLD_FADE).rotation(0, 360).burst(wide ? 2 : 1);
                    if (i % 2 == 0) c.debris(foot, f.scale(0.4).add(0, 1, 0), 34, 0.1F, 1, 0.045F);
                    // 抉れた筋
                    FxStyle cut = FxStyle.sprite("ink_stroke_" + (1 + (i + k) % 6)).ramp(FxRamp.INK).glow(0).bloom(0).lit(1).alpha(0.55F);
                    float yaw = (float) (Mth.atan2(-f.x, f.z) * Mth.RAD_TO_DEG) + 90, len = (float) way.horizontalDistance() * 0.9F + 0.1F;
                    c.draw(70, (d, t, age) -> d.decal(cut.erode(ease((t - 0.6F) / 0.4F)), foot, new Vec3(0, 1, 0), len, 0.09F, yaw, 0.5F));
                }
            });
        }
    }

    // ------------------------------------------------------------ 鍔迫り合い

    /** params: 得物。円相が三度、刃の交わる所へすぼまる。すぼまりきった時が拍 */
    private static void tsuba(FxContext c) {
        Entity a = c.entity(), b = c.targetEntity();
        if (a == null || b == null) return;
        long[] mark = {c.level.getGameTime()};
        LOCKS.put(a, mark);
        LOCKS.put(b, mark);
        FxRamp ramp = matter(c, 0) == Clash.Matter.CHI ? ClashFx.CHI : ClashFx.IRON;
        boolean ours = KimeFx.ours(c);
        LocalPlayer me = Minecraft.getInstance().player;
        if (me != null && (me == a || me == b)) {
            foe = (me == a ? b : a).getId();
            until = mark[0] + 38;
            // 三人称では、押し合う二人を真横から見せる。一人称は自分の目のまま
            Vec3 f = c.dir, r = new Vec3(-f.z, 0, f.x);
            CutList cuts = CutList.of(me, JutsuRank.A);
            cuts.cut(26).from(() -> beside(a, b, r, 3.0, 1.15, f, -0.5)).to(() -> beside(a, b, r, 2.5, 1.0, f, 0.1)).look(() -> beside(a, b, r, 0, 1.12, f, 0)).fov(-0.02F, -0.10F).roll(0, 2.5F);
            cuts.cut(17).from(() -> beside(a, b, r, 2.3, 0.85, f, 0.3)).to(() -> beside(a, b, r, 3.0, 1.0, f, 0.1)).look(() -> beside(a, b, r, 0, 1.12, f, 0)).fov(-0.10F, 0).roll(-3F, 0);
            cuts.out(7).play();
        }
        int end = Tsuba.BEATS[Tsuba.BEATS.length - 1] + 3;
        c.every(1, i -> {
            if (i > end || LOCKS.get(a) != mark || !a.isAlive() || !b.isAlive()) return;
            boolean near = near(c);
            Vec3 at = meet(a, b, 1, near), up = new Vec3(c.rand(-0.5F, 0.5F), 1, c.rand(-0.5F, 0.5F));
            sparks(c, at, up, 40, ramp, i % 3 == 0 ? 4 : 2, 0.22F, near ? 0.55F : 0.9F);
            if (ours && i % 2 == 0) FxScreen.shake(0.035F, 2, at, 6);
            if (i % 6 == 0) for (Entity e : new Entity[]{a, b}) {
                Vec3 foot = e.position().add(0, 0.08, 0);
                c.emit("smoke_poof_b").ramp(c.dustRamp(foot)).matte().at(foot).ring(0.25F, 0.1F).outward().speed(0.02F, 0.06F).drag(0.86F).life(8, 14).size(0.08F, 0.15F).alpha(0.45F, Curve.HOLD_FADE).rotation(0, 360).burst(2);
            }
        });
        FxStyle hot = FxStyle.glow().ramp(ramp).heat(1.4F).glow(1).bloom(1).soft(0).bias(0.7F).front();
        c.draw(end, (d, t, age) -> {
            if (LOCKS.get(a) == mark) d.billboard(hot, meet(a, b, d.partial(), near(c)), (near(c) ? 0.07F : 0.13F) * (1 + 0.35F * Mth.sin(age * 5.3F)), 0);
        });
        // 円相は競り合う本人にだけ見える
        if (!ours) return;
        for (int beat : Tsuba.BEATS) {
            int lead = beat == Tsuba.BEATS[0] ? 11 : 8;
            ClashFx.Enso ring = new ClashFx.Enso(1.4F);
            float start = c.rand(0, 1);
            c.draw(beat - lead, lead + 3, (d, t, age) -> {
                if (LOCKS.get(a) != mark) return;
                boolean near = near(c);
                float k = Mth.clamp(age / lead, 0, 1), after = Mth.clamp((age - lead) / 3F, 0, 1), s = near ? 0.40F : 0.8F;
                float radius = s * Mth.lerp(k * k, 1.0F, 0.2F) * (1 + 0.5F * out(after));
                ring.draw(d, meet(a, b, d.partial(), near), radius, radius * 0.08F + 0.055F * s * k, start, Math.min(1, 0.25F + age / 3F), (0.55F + 0.45F * k) * (1 - after), 1 - 0.7F * k);
            });
        }
    }

    private static Vec3 beside(Entity a, Entity b, Vec3 r, double right, double up, Vec3 f, double fwd) {
        float part = Minecraft.getInstance().getTimer().getGameTimeDeltaPartialTick(false);
        return a.getPosition(part).add(b.getPosition(part)).scale(0.5).add(r.scale(right)).add(f.scale(fwd)).add(0, up, 0);
    }

    private static Vec3 meet(Entity a, Entity b, float part, boolean near) {
        Vec3 at = a.getPosition(part).add(b.getPosition(part)).scale(0.5).add(0, 0.72 * Math.min(a.getBbHeight(), b.getBbHeight()), 0);
        Entity cam = Minecraft.getInstance().getCameraEntity();
        return near && cam != null ? at.lerp(cam.getEyePosition(part).add(cam.getViewVector(part).scale(1.3)).add(0, -0.2, 0), 0.7) : at;
    }

    /** 拍の一押し。params: 出来 0..2, 得物 */
    private static void oshi(FxContext c) {
        int grade = (int) c.param(0, 0);
        boolean near = near(c);
        if (grade == 0) return;
        FxRamp ramp = matter(c, 1) == Clash.Matter.CHI ? ClashFx.CHI : ClashFx.IRON;
        Vec3 at = bite(c, near);
        float s = near ? 0.45F : 1F;
        sparks(c, at, c.dir.add(0, 0.5, 0), 48, ramp, grade == 2 ? 20 : 7, grade == 2 ? 0.42F : 0.26F, near ? 0.6F : 1);
        FxStyle star = FxStyle.sprite("blast_flash").ramp(ramp).glow(0.9F).bloom(0.8F).soft(0).bias(0.8F).front();
        float rot = c.rand(0, 360);
        c.draw(3, (d, t, age) -> d.billboard(star.frameAt(0.2F + 0.8F * t), at, (grade == 2 ? 0.46F : 0.24F) * s, rot));
        if (KimeFx.ours(c) && grade == 2) CameraKick.add(c.entity() == Minecraft.getInstance().getCameraEntity() ? 0.8F : -1.2F, 0, c.rand(-1, 1));
        c.light(3, 0xFFC98A, grade == 2 ? 1.4F : 0.6F, 3);
    }

    /** 押し勝った。相手の刃が跳ね、体ごと後ろへ */
    private static void kachi(FxContext c) {
        free(c.entity(), c.targetEntity());
        boolean chi = matter(c, 0) == Clash.Matter.CHI, near = near(c);
        FxRamp ramp = chi ? ClashFx.CHI : ClashFx.IRON;
        Vec3 at = bite(c, near), f = c.dir;
        float s = near ? 0.5F : 1.1F;
        if (KimeFx.ours(c)) {
            Stage.kage(chi ? KI3 : HAGANE3, () -> at);
            FxScreen.speedLines(0.8F, 10, chi ? 0x6FB4E4 : 0xF08A2A);
            CameraKick.add(c.entity() == Minecraft.getInstance().getCameraEntity() ? 1.8F : -3F, 0, c.rand(-2, 2));
        }
        FxStyle blade = FxStyle.strip().ramp(SHIRO).heat(1.4F).glow(0.8F).bloom(0.7F).soft(0).bias(0.6F).front();
        FxPath p = new FxPath();
        float lean = c.rand(28, 44);
        c.draw(9, (d, t, age) -> {
            ClashFx.line(p, at, lean, 2.1F * s * out((age + 0.5F) / 1.6F), 0.10F * s * (1 - ease((age - 2) / 7)));
            d.ribbon(blade, p);
        });
        sparks(c, at, f.add(0, 0.45, 0), 42, ramp, 52, 0.72F, near ? 0.7F : 1.2F);
        c.draw(8, (d, t, age) -> d.warpRing(at, 2.6F * s, t * 0.9F, 0.18F, 0.8F * (1 - t)));
        c.light(8, chi ? 0xCDE8FF : 0xFFC98A, 2.6F, 6);
        FxScreen.shake(0.34F, 8, at, 11);
    }

    // ------------------------------------------------------------ 三つの返し

    /** 突きを見切って踏む: 得物が地へめり込み、足元から土と墨の輪が弾ける */
    private static void mikiri(FxContext c) {
        follow(c, 10);
        Vec3 at = c.pos, f = c.dir;
        boolean near = near(c);
        FxStyle crack = FxStyle.sprite("rock_crack_" + (1 + c.random.nextInt(3))).ramp(FxRamp.INK).glow(0).bloom(0).lit(1).alpha(0.9F);
        float yaw = c.rand(0, 360), start = c.rand(0, 1);
        c.draw(90, (d, t, age) -> d.decal(crack.frameAt(Math.min(0.99F, age / 2.5F)).erode(ease((t - 0.7F) / 0.3F)), at, 1.15F, yaw, 0.7F));
        FxStyle ring = FxStyle.brushRing(0.84F, 0.09F).ramp(SHIRO).glow(0.35F).bloom(0.3F).soft(0.05F).edgeSoft(0.1F);
        c.draw(9, (d, t, age) -> {
            float o = out(t);
            d.at(at.add(0, 0.04, 0)).standOn(new Vec3(0, 1, 0)).ring(ring.brush(out(t * 2.4F), start).erode(0.15F + 0.85F * ease(t * 1.5F - 0.4F)), 0.3F + 1.25F * o, 0.42F + 1.42F * o);
        });
        c.emit("smoke_poof_b").ramp(c.dustRamp(at)).matte().at(at.add(0, 0.08, 0)).ring(0.3F, 0.15F).outward().speed(0.08F, 0.24F).lift(0.01F).drag(0.85F).life(12, 22).size(0.16F, 0.34F).alpha(0.7F, Curve.HOLD_FADE).rotation(0, 360).burst(10);
        c.debris(at.add(0, 0.1, 0), new Vec3(0, 1, 0), 55, 0.26F, 9, 0.08F);
        // 踏まれた得物が地をこする火花
        sparks(c, at.add(f.scale(0.4)).add(0, 0.06, 0), f.add(0, 0.5, 0), 40, ClashFx.IRON, 16, 0.36F, near ? 0.7F : 1);
        if (KimeFx.ours(c)) {
            boolean mine = c.entity() == Minecraft.getInstance().getCameraEntity();
            CameraKick.add(mine ? 2.6F : 3.4F, 0, mine ? 0.8F : -2F);
            FxScreen.radialBlur(0.22F, 5);
        }
        FxScreen.shake(0.26F, 6, at, 9);
    }

    /** 払いを跳んで、相手の肩を踏む: 足の下で気が潰れ、下向きの筆が走る */
    private static void fumi(FxContext c) {
        follow(c, 17);
        Vec3 at = c.pos;
        boolean near = near(c);
        FxStyle ring = FxStyle.brushRing(0.82F, 0.1F).ramp(ClashFx.CHI).glow(0.5F).bloom(0.35F).soft(0).edgeSoft(0.1F);
        float start = c.rand(0, 1);
        c.draw(8, (d, t, age) -> {
            float o = out(t);
            d.at(at.add(0, 0.05, 0)).standOn(new Vec3(0, 1, 0)).ring(ring.brush(out(t * 2.4F), start).erode(0.1F + 0.9F * ease(t * 1.4F - 0.3F)), 0.12F + 0.62F * o, 0.22F + 0.74F * o);
        });
        // 真下へ抜ける圧
        FxStyle line = FxStyle.strip().ramp(SHIRO).heat(1.2F).glow(0.5F).bloom(0.4F).soft(0);
        for (int i = 0; i < 7; i++) {
            float a = c.rand(0, Mth.TWO_PI), w = c.rand(0.18F, 0.42F), len = c.rand(0.35F, 0.8F), wait = c.rand(0, 1.2F);
            FxPath p = new FxPath();
            c.draw(7, (d, t, age) -> {
                float head = out((age - wait) / 3F), tail = ease((age - wait - 1) / 5);
                p.clear();
                for (int j = 0; j <= 6; j++) {
                    float k = tail + (head - tail) * j / 6F;
                    p.add(at.x + Mth.cos(a) * w, at.y - 0.05 - len * 1.5 * k, at.z + Mth.sin(a) * w, 0.022F * Mth.sin(Mth.PI * Mth.clamp(j / 6F, 0.02F, 0.98F)), 0.9F);
                }
                d.ribbon(line, p);
            });
        }
        c.emit("smoke_poof_b").ramp(ClashFx.CHI).matte().at(at).ring(0.12F, 0.08F).outward().speed(0.06F, 0.16F).drag(0.84F).life(8, 14).size(0.09F, 0.2F).alpha(0.5F, Curve.HOLD_FADE).rotation(0, 360).burst(7);
        if (c.targetEntity() != null) {
            Vec3 foot = c.targetEntity().position().add(0, 0.08, 0);
            c.emit("smoke_poof_b").ramp(c.dustRamp(foot)).matte().at(foot).ring(0.4F, 0.15F).outward().speed(0.06F, 0.18F).drag(0.85F).after(1).life(12, 20).size(0.14F, 0.28F).alpha(0.65F, Curve.HOLD_FADE).rotation(0, 360).burst(9);
        }
        if (KimeFx.ours(c)) {
            CameraKick.add(c.entity() == Minecraft.getInstance().getCameraEntity() ? 2.2F : 4F, 0, 0);
            if (near) FxScreen.radialBlur(0.18F, 4);
        }
        FxScreen.shake(0.16F, 5, at, 8);
    }

    private static <T extends Entity> net.minecraft.resources.ResourceLocation skin(T e) {
        return Minecraft.getInstance().getEntityRenderDispatcher().getRenderer(e).getTextureLocation(e);
    }

    /** 掴みから瞬身で抜けた: 腕の中に残ったのは墨の影だけ。一息おいて、墨の滴になって崩れる */
    private static void utsusemi(FxContext c) {
        follow(c, 14);
        Entity who = c.entity(), foe = c.targetEntity();
        Vec3 at = c.pos;
        float h = who == null ? 1.8F : who.getBbHeight();
        if (who != null && !ClashFx.firstPerson(who)) {
            // 影は本人の姿のまま、掴まれた所に立つ
            var g = dev.kiso.ninkai.client.fx.FxCapture.entity(who, 1);
            if (!g.isEmpty()) {
                FxStyle s = FxStyle.ghost(skin(who)).ramp(SUMI).glow(0).heat(0.5F).fresnel(0.5F, 0.4F);
                c.draw(16, (d, t, age) -> {
                    float melt = ease((age - 7) / 8F);
                    d.at(at.add(0, -0.25 * melt, 0)).captured(s.alpha(0.94F * (1 - melt)).erode(0.05F + 0.85F * melt), g);
                });
            }
        }
        // 立ちのぼっていた影が、輪郭から滴になって落ちる
        c.after(7, () -> {
            for (int i = 0; i < 5; i++) {
                Vec3 o = at.add(0, h * (0.18 + 0.17 * i), 0);
                c.emit("ink_blot").ramp(SUMI).matte().at(o).ring(0.22F, 0.12F).outward().speed(0.02F, 0.12F).gravity(0.036F).drag(0.95F).life(10, 20).size(0.03F, 0.10F).randomStart().burst(8);
                c.emit("smoke_poof_b").ramp(SUMI).matte().at(o).ring(0.18F, 0.1F).outward().speed(0.02F, 0.09F).drag(0.87F).life(9, 17).size(0.14F, 0.3F).alpha(0.72F, Curve.HOLD_FADE).rotation(0, 360).burst(3);
            }
            for (int i = 0; i < 3; i++) {
                FxStyle ink = FxStyle.sprite("ink_splash_" + (1 + c.random.nextInt(5))).ramp(SUMI).glow(0).bloom(0).lit(0.6F);
                Vec3 p = at.add(c.rand(-0.4F, 0.4F), 0.02, c.rand(-0.4F, 0.4F));
                float s = c.rand(0.35F, 0.7F), yaw = c.rand(0, 360);
                c.draw(3 + i, 70, (d, t, age) -> d.decal(ink.frameAt(0.35F + 0.6F * out(age / 5F)).alpha(0.85F).erode(ease((t - 0.55F) / 0.45F)), p, s, yaw, 0.7F));
            }
        });
        // 抜けた側へ、墨の筋が一本流れる
        if (who != null) {
            FxStyle trail = FxStyle.strip().ramp(SUMI).heat(0.7F).glow(0).bloom(0).lit(0.2F).soft(0.05F);
            boolean own = ClashFx.firstPerson(who);
            for (int i = 0; i < 3 && !own; i++) {
                float y = 0.5F + 0.45F * i, bend = c.rand(-0.25F, 0.25F);
                FxPath p = new FxPath();
                c.draw(11, (d, t, age) -> {
                    Vec3 a = at.add(0, y, 0), b = who.getPosition(d.partial()).add(0, y, 0);
                    float tail = ease((age - 2) / 9F);
                    p.clear();
                    for (int j = 0; j <= 12; j++) {
                        float k = tail + (1 - tail) * j / 12F;
                        Vec3 v = a.lerp(b, k).add(0, bend * Mth.sin(Mth.PI * k), 0);
                        p.add(v.x, v.y, v.z, 0.07F * Mth.sin(Mth.PI * Mth.clamp(j / 12F, 0.02F, 0.98F)) * (1 - 0.6F * t), 0.85F);
                    }
                    d.ribbon(trail, p);
                });
            }
        }
        if (foe != null && foe == Minecraft.getInstance().getCameraEntity()) CameraKick.add(1.6F, 0, 2F);
    }
}
