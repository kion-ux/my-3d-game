package dev.kiso.ninkai.client.jutsu.teiban;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import dev.kiso.ninkai.client.anim.human.AnimWorld;
import dev.kiso.ninkai.client.camera.CutList;
import dev.kiso.ninkai.client.fx.Curve;
import dev.kiso.ninkai.client.fx.FxAnchor;
import dev.kiso.ninkai.client.fx.FxContext;
import dev.kiso.ninkai.client.fx.FxDraw;
import dev.kiso.ninkai.client.fx.FxEngine;
import dev.kiso.ninkai.client.fx.FxGround;
import dev.kiso.ninkai.client.fx.FxModel;
import dev.kiso.ninkai.client.fx.FxNode;
import dev.kiso.ninkai.client.fx.FxRamp;
import dev.kiso.ninkai.client.fx.FxRegistry;
import dev.kiso.ninkai.client.fx.FxScreen;
import dev.kiso.ninkai.client.fx.FxSerpent;
import dev.kiso.ninkai.client.fx.FxStyle;
import dev.kiso.ninkai.client.jutsu.CoreCurve;
import dev.kiso.ninkai.combat.Targets;
import dev.kiso.ninkai.jutsu.JutsuRank;
import dev.kiso.ninkai.jutsu.pack.teiban.Izunaotoshi.Michi;
import java.util.ArrayList;
import java.util.List;
import javax.annotation.Nullable;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.MovementInputUpdateEvent;
import net.neoforged.neoforge.client.event.RenderLivingEvent;
import net.neoforged.neoforge.common.NeoForge;
import org.joml.Quaternionf;

import static dev.kiso.ninkai.jutsu.pack.teiban.Izunaotoshi.*;

/**
 * 体術・飯綱落としの見た目。
 * 題: 飯綱の風、管狐。流れ: 蹴り上げ(3) → 背へ回って抱える(12) → 天地が返る(17) → 三匹の管狐が風の筒になって巻き、きりもみで落ちる(27) → 擂鉢と土の冠。一匹が土煙から逃げていく。
 * 二人の体は、描く時に一つの塊として回す。
 */
public final class IzunaotoshiFx {
    /** 管狐の毛: 風の藍 → 若草がかった白 */
    static final FxRamp KUDA = FxRamp.stops(0F, 0x2C4650, 0.3F, 0x5E8C8E, 0.58F, 0xA6CDBE, 0.8F, 0xDDEFD8, 1F, 0xFBFFF2);
    private static final FxRamp KAZE = FxRamp.stops(0F, 0x4E7276, 0.35F, 0x8FB8B0, 0.7F, 0xCFE6D6, 1F, 0xF8FFF4);
    private static final List<Kumi> IMA = new ArrayList<>();

    private IzunaotoshiFx() {}

    public static void register() {
        Tuti.oku();
        FxRegistry.register("taijutsu/izunaotoshi/kumu", c -> {
            if (!(c.entity() instanceof LivingEntity me) || !(c.level.getEntity((int) c.param(5, -1)) instanceof LivingEntity e)) return;
            Vec3 b = c.target;
            Michi m = new Michi(c.pos, b, b.add(c.param(0, 0), c.param(1, 0), c.param(2, 0)), b.y + c.param(3, 6), c.scale, c.param(4, 0) > 0.5F);
            IMA.removeIf(k -> k.me == me || k.teki == e);
            IMA.add(FxEngine.add(new Kumi(c, me, e, m)));
        });
        FxRegistry.register("taijutsu/izunaotoshi/hodoku", c -> {
            for (Kumi k : IMA) if (k.me == c.entity()) k.kill();
            IMA.removeIf(k -> k.me == c.entity());
        });
        FxRegistry.register("taijutsu/izunaotoshi/otosu", IzunaotoshiFx::otosu);
        NeoForge.EVENT_BUS.addListener(RenderLivingEvent.Pre.class, IzunaotoshiFx::mae);
        NeoForge.EVENT_BUS.addListener(RenderLivingEvent.Post.class, e -> modosu());
        NeoForge.EVENT_BUS.addListener(MovementInputUpdateEvent.class, e -> {
            if (kumi(e.getEntity()) == null) return;
            var in = e.getInput();
            in.forwardImpulse = in.leftImpulse = 0;
            in.jumping = in.shiftKeyDown = false;
        });
        NeoForge.EVENT_BUS.addListener(net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent.LoggingOut.class, e -> IMA.clear());
    }

    @Nullable
    private static Kumi kumi(Entity e) {
        for (Kumi k : IMA) if (k.me == e || k.teki == e) return k;
        return null;
    }

    // ------------------------------------------------------------ 二人の体を一つにして回す

    private record Moto(LivingEntity e, float by, float byo, float hy, float hyo, float x, float xo, int death, int hurt) {}

    @Nullable private static Moto moto;

    private static void modosu() {
        if (moto == null) return;
        LivingEntity e = moto.e;
        e.yBodyRot = moto.by;
        e.yBodyRotO = moto.byo;
        e.yHeadRot = moto.hy;
        e.yHeadRotO = moto.hyo;
        e.setXRot(moto.x);
        e.xRotO = moto.xo;
        e.deathTime = moto.death;
        e.hurtTime = moto.hurt;
        moto = null;
    }

    private static void mae(RenderLivingEvent.Pre<?, ?> ev) {
        modosu();
        LivingEntity x = ev.getEntity();
        Kumi k = IMA.isEmpty() ? null : kumi(x);
        if (k == null || !AnimWorld.inWorld()) return;
        float p = ev.getPartialTick(), t = k.toki(p);
        boolean teki = x == k.teki;
        if (!teki && t > ORITATU || teki && k.m.omoi()) return;
        PoseStack ps = ev.getPoseStack();
        Vec3 want = teki ? k.m.teki(t) : k.m.me(t), is = new Vec3(Mth.lerp(p, x.xOld, x.getX()), Mth.lerp(p, x.yOld, x.getY()), Mth.lerp(p, x.zOld, x.getZ()));
        Vec3 off = want.subtract(is).scale(teki ? Mth.clamp(TAORE + 2 - t, 0, 1) : Mth.clamp(ORITATU - t, 0, 1));
        if (off.lengthSqr() < 64) ps.translate(off.x, off.y, off.z);
        if (teki && FxAnchor.firstPerson(k.me)) { // 一人称では、抱えた相手を視界の下の縁へ寄せる
            float in = CoreCurve.smooth((t - KERI) / 6F) * (1 - CoreCurve.smooth((t - HANARE) / 3F));
            Vec3 f = k.m.f();
            ps.translate(f.x * 0.75 * in, -0.35 * in * Math.cos(k.m.sakasa(t, true) * Mth.DEG_TO_RAD), f.z * 0.75 * in);
        }
        // 抱えている間は二人の芯で、離れてからはめいめいの芯で回る
        boolean kumu = !k.m.omoi() && t < HANARE;
        double h = kumu || teki ? k.m.takasa() * 0.5 : 0.95;
        Vec3 f = k.m.f(), shin = kumu && !teki ? k.m.teki(t).subtract(k.m.me(t)).add(0, h, 0) : new Vec3(0, h, 0);
        float sakasa = k.m.sakasa(t, teki), spin = teki || t < (k.m.omoi() ? OTIRU : HANARE) ? k.m.mawari(t) : 0;
        if (sakasa != 0 || spin != 0) {
            ps.translate(shin.x, shin.y, shin.z);
            ps.mulPose(Axis.YP.rotationDegrees(spin));
            ps.mulPose(new Quaternionf().rotationAxis(sakasa * Mth.DEG_TO_RAD, (float) f.z, 0, (float) -f.x));
            ps.translate(-shin.x, -shin.y, -shin.z);
        }
        moto = new Moto(x, x.yBodyRot, x.yBodyRotO, x.yHeadRot, x.yHeadRotO, x.getXRot(), x.xRotO, x.deathTime, x.hurtTime);
        float yaw = (float) (Mth.atan2(-f.x, f.z) * Mth.RAD_TO_DEG);
        if (teki && t < DAKU) yaw = Mth.rotLerp(CoreCurve.smooth((t - KERI) / 7F), Mth.rotLerp(p, x.yBodyRotO, x.yBodyRot), yaw); // 背を向けさせられる
        x.yBodyRot = x.yBodyRotO = x.yHeadRot = x.yHeadRotO = yaw;
        x.setXRot(teki && t > DAKU ? 20 : 0);
        x.xRotO = x.getXRot();
        if (teki && t < TAORE) x.deathTime = x.hurtTime = 0;
    }

    // ------------------------------------------------------------ 管狐

    /** 管狐を一匹作る。長さと太さ（ブロック） */
    static FxSerpent kitsune(float nagasa, float futosa) {
        FxModel atama = new FxModel("jutsu/kudagitsune"), o = new FxModel("jutsu/kudagitsune_o");
        return new FxSerpent(nagasa, futosa).girth(u -> u < 0.12F ? 0.72F + 1.6F * u : 0.92F - 0.34F * u)
            .back(FxSerpent.skin("jutsu/kudagitsune_se", KUDA).glow(0.16F).lit(0.4F)).belly(FxSerpent.skin("jutsu/kudagitsune_hara", KUDA).glow(0.2F).lit(0.4F))
            .head(atama, atama.skin(KUDA).glow(0.16F).lit(0.4F)).tail(o, 1.5F, o.skin(KUDA).glow(0.18F).lit(0.4F)).swim(futosa * 1.1F, nagasa * 0.55F, 0.55F);
    }

    // ------------------------------------------------------------ 組んでいる間

    private static final class Kumi extends FxNode {
        final FxContext c;
        final LivingEntity me, teki;
        final Michi m;
        final FxSerpent[] kuda = new FxSerpent[3];
        final FxStyle tutu = FxStyle.tile("slash", "noise").uvA(2, 1).uvB(3, 1).scrollA(0.16F, 0.05F).warp(0.3F).calm(0.3F).ramp(KAZE).glow(0.35F).lit(0.2F).edge(0, 0.3F).soft(0.3F),
            suji = FxStyle.tile("slash", "noise").uvA(1, 1).ramp(KAZE).glow(0.3F).lit(0.3F).edge(0.05F, 0.3F);
        int t;

        Kumi(FxContext c, LivingEntity me, LivingEntity teki, Michi m) {
            super(-1);
            this.c = c;
            this.me = me;
            this.teki = teki;
            this.m = m;
            if (c.mine()) kamera();
        }

        float toki(float partial) {
            return t + partial;
        }

        private float ima() {
            return toki(Minecraft.getInstance().getTimer().getGameTimeDeltaPartialTick(false));
        }

        /** 二人の芯 */
        private Vec3 shin(float x) {
            return m.omoi() ? m.me(x).add(0, 0.95, 0) : m.teki(x).add(0, m.takasa() * 0.5, 0);
        }

        private void kamera() {
            CutList l = CutList.of(me, JutsuRank.B);
            // 天へ追って、画面ごと返り、地が上から迫る
            Vec3 f = m.f(), s = new Vec3(-f.z, 0, f.x);
            l.cut(HANARE - 9).from(() -> shin(0).add(s.scale(4.2)).add(f.scale(-1.6)).add(0, 0.2, 0)).to(() -> shin(ima()).add(s.scale(4.6)).add(f.scale(-0.8)).add(0, -0.6, 0)).look(() -> shin(ima())).fov(0.08F, 0.16F).roll(0, -8).ease(CutList::linear).free();
            l.cut(OTIRU - HANARE + 9).from(() -> shin(ima()).add(s.scale(3.9)).add(0, 1.0, 0)).to(() -> shin(ima()).add(s.scale(3.6)).add(0, 1.9, 0)).look(() -> shin(ima())).fov(0.26F, 0.34F).roll(150, 196).ease(CutList::linear).free();
            l.cut(10).from(() -> m.jimen().add(s.scale(4.8)).add(f.scale(-2.2)).add(0, 0.9, 0)).to(() -> m.jimen().add(s.scale(5.2)).add(f.scale(-2.6)).add(0, 1.2, 0)).look(() -> m.jimen().add(0, 1.0, 0)).fov(0.12F, 0.08F).roll(4, 0).free();
            l.gaze(1, 3, () -> shin(ima()), 0.8F).gaze(TOBU, 5, () -> shin(ima()).add(0, 0.8, 0), 0.8F).gaze(DAKU, 5, () -> m.jimen().add(f.scale(0.8)), 0.92F, 180, 0).gaze(HANARE, 6, () -> m.jimen(), 0.7F, 360, 0.1F).gaze(ORITATU, 8, null, 0, 360, 0);
            l.play();
        }

        @Override
        protected void tick() {
            t++;
            if (t > TAORE + 3 || me.isRemoved() || teki.isRemoved()) {
                kill();
                IMA.remove(this);
                return;
            }
            LocalPlayer p = Minecraft.getInstance().player;
            if (p != null && (p == me && t <= ORITATU || p == teki && !m.omoi() && t >= KERI && t < TAORE - 1)) {
                p.setPos(p == me ? m.me(t) : m.teki(t));
                p.setDeltaMovement(Vec3.ZERO);
                p.resetFallDistance();
            }
            Vec3 f = m.f(), s = shin(t);
            if (t == KERI) keri(s, f);
            if (t == TOBU) {
                Vec3 g = m.me(t);
                c.emit("dust_kick").ramp(Tuti.iro(c, g)).matte().soft(0.4F).at(g.add(0, 0.08, 0)).ring(0.3F, 0.2F).outward().speed(0.10F, 0.22F).drag(0.86F).life(10, 17).size(0.22F, 0.42F).burst(9);
            }
            if (t == DAKU) {
                for (int i = 0; i < kuda.length; i++) kuda[i] = kitsune(4.6F, 0.13F);
                FxStyle ring = FxStyle.brushRing(0.85F, 0.08F).ramp(KAZE).glow(0.2F).lit(0.3F);
                c.draw(9, (d, tt, age) -> d.at(s).faceCamera().quad(ring.brush(1, 0.3F).erode(0.1F + 0.9F * tt), 0.8F + 1.9F * CoreCurve.out(tt), 0.8F + 1.9F * CoreCurve.out(tt)));
            }
            if (t > KAERU && t < OTIRU) {
                // 置いていかれた風の糸
                c.emit("wind_streak").ramp(KAZE).glow(0.2F).lit(0.4F).at(s.add(0, 1.0, 0)).ring(1.3F, 0.4F).dir(new Vec3(0, 1, 0), 8).speed(0.10F, 0.3F).drag(0.88F).life(6, 10).size(0.16F, 0.30F).burst(3);
                if (c.mine()) FxScreen.shake(0.10F + 0.03F * (t - KAERU), 3, s, 12);
            }
            if (t == HANARE && !m.omoi()) {
                Vec3 g = m.me(t).add(0, 0.9, 0);
                c.emit("smoke_poof_small").ramp(KAZE).matte().soft(0.4F).at(g).sphere(0.3F).dir(f, 30).speed(0.12F, 0.24F).drag(0.86F).life(8, 14).size(0.2F, 0.4F).erode(Curve.of(0, 0.1F, 1, 1)).burst(6);
            }
            if (t == ORITATU) {
                Vec3 g = m.oriru();
                c.emit("dust_kick").ramp(Tuti.iro(c, g)).matte().soft(0.4F).at(g.add(0, 0.08, 0)).ring(0.3F, 0.2F).outward().speed(0.07F, 0.16F).drag(0.86F).life(9, 15).size(0.2F, 0.36F).burst(7);
            }
        }

        private void keri(Vec3 s, Vec3 f) {
            float tilt = c.rand(-10, 10);
            Vec3 o = m.teki(KERI).add(f.scale(-0.7)).add(0, 0.9, 0);
            c.draw(10, (d, tt, age) -> {
                float go = CoreCurve.out(age / 3.2F), er = CoreCurve.smooth((age - 2.5F) / 7.5F);
                d.at(o).face(f).rotZ(90 + tilt).slash(suji.erode(0.06F + 0.94F * er), 0.9F, 1.9F, -80, -80 + 190 * go);
                d.at(o).face(f).rotZ(90 + tilt).slash(suji.erode(0.2F + 0.8F * er), 2.0F, 2.15F, -60, -60 + 170 * go);
            });
            c.emit("dust_kick").ramp(Tuti.iro(c, m.teki())).matte().soft(0.4F).at(m.teki().add(0, 0.08, 0)).ring(0.3F, 0.2F).outward().lift(0.06F).speed(0.08F, 0.18F).drag(0.86F).life(10, 16).size(0.2F, 0.4F).burst(8);
            FxScreen.shake(0.35F, 6, o, 14);
        }

        @Override
        protected void render(FxDraw d, float age) {
            float a = toki(d.partial());
            if (a < DAKU || a > OTIRU + 3) return;
            float in = CoreCurve.smooth((a - DAKU) / 4F), out = CoreCurve.smooth((a - OTIRU) / 3F), haya = CoreCurve.smooth((a - KAERU) / 6F);
            Vec3 s = shin(Math.min(a, OTIRU));
            boolean fp = FxAnchor.firstPerson(me);
            // 三匹が、間をあけて同じ筒を巻く。落ちるほど細く速く、鼻先は二人より先に地へ向かう
            for (int i = 0; i < kuda.length; i++) {
                if (kuda[i] == null) continue;
                float an = i * 120 + (a - DAKU) * (26 + 14 * haya), r = Mth.lerp(haya, 1.55F, 0.98F) * (0.4F + 0.6F * in), y = Mth.lerp(haya, -0.2F + 0.4F * i, -1.0F - 0.25F * i);
                Vec3 at = s.add(Mth.cos(an * Mth.DEG_TO_RAD) * r, y, Mth.sin(an * Mth.DEG_TO_RAD) * r);
                kuda[i].dying(out);
                kuda[i].follow(at, d.time());
                if (!fp || i == 0) kuda[i].draw(d);
            }
            // 風の筒: 下が窄まり、上へ開いてほどける
            if (haya > 0.02F) for (int n = 0; n < 2; n++) {
                float w = n == 0 ? 1.15F : 1.6F;
                d.at(s.add(0, -1.5, 0)).rotY(a * (n == 0 ? 34 : -21)).cylinder(tutu.erode(1 - (0.40F - 0.12F * n) * haya * (1 - out)).alpha(fp ? 0.30F : 0.55F - 0.15F * n), w * 0.55F, w * 1.35F, 3.0F + 1.2F * haya);
            }
        }
    }

    // ------------------------------------------------------------ 落ちた

    private static void otosu(FxContext c) {
        Vec3 g = c.pos;
        boolean omoi = c.param(0, 0) > 0.5F;
        FxRamp tuti = Tuti.iro(c, omoi ? c.pos.add(0, -2, 0) : g);
        FxScreen.shake(0.75F, 13, g, 24);
        c.draw(11, (d, t, age) -> d.warpRing(g.add(0, 0.6, 0), 4.6F, 0.15F + 0.75F * CoreCurve.out(t), 0.18F, 0.7F * (1 - t)));
        FxStyle kaze = FxStyle.brushRing(0.85F, 0.10F).ramp(KAZE).glow(0.15F).lit(0.4F);
        c.draw(12, (d, t, age) -> {
            float r = 1.0F + 3.8F * CoreCurve.out(t);
            d.at(g.add(0, 0.14, 0)).rotY(age * 9).floor(kaze.brush(1, 0.2F).erode(0.08F + 0.92F * t), r, r);
        });
        if (omoi) {
            c.emit("wind_streak").ramp(KAZE).glow(0.3F).at(g).sphere(0.3F).outward().speed(0.2F, 0.5F).drag(0.84F).life(7, 13).size(0.16F, 0.3F).burst(14);
            return;
        }
        FxGround near = c.ground(6);
        FxStyle kanmuri = FxStyle.tile("smoke", "noise").uvA(6, 1).uvB(4, 0.7F).scrollA(0.01F, -0.05F).warp(0.4F).calm(0.5F).ramp(tuti).matte().soft(0.4F).edge(0.02F, 0.4F);
        c.draw(18, (d, t, age) -> { // 土の冠: 立ち上がって外へ倒れる
            float r = 1.0F + 2.3F * CoreCurve.out(t);
            d.groundRing(kanmuri.erode(0.22F + 0.78F * t), g, r * 0.7F, r, 1.7F * Mth.sin(Math.min(1, age / 8F) * 2.3F) * (1 - 0.5F * t) + 0.1F, near);
        });
        c.emit("smoke_billow").ramp(tuti).matte().soft(0.7F).at(g.add(0, 0.2, 0)).ring(0.9F, 0.4F).outward().lift(0.06F).speed(0.10F, 0.26F).drag(0.86F).life(18, 32).size(0.35F, 0.7F).sizeCurve(Curve.of(0, 0.4F, 0.3F, 1, 1, 1.35F)).erode(Curve.of(0, 0.10F, 0.4F, 0.35F, 1, 1)).rotation(-50, 50).burst(9);
        c.emit("rock_pebble").ramp(tuti).matte().at(g.add(0, 0.2, 0)).ring(0.8F, 0.4F).outward().lift(0.24F).speed(0.08F, 0.26F).gravity(0.045F).bounce(0.4F).life(20, 36).size(0.05F, 0.13F).playSpeed().randomStart().burst(20);
        c.debris(g.add(0, 0.3, 0), new Vec3(0, 1, 0), 0.7F, 0.6F, 16, 0.32F);
        c.decal(FxStyle.sprite("rock_crack_3").ramp(FxRamp.INK).glow(0).bloom(0).lit(1).alpha(0.8F).frame(11.9F), g, 3.2F, c.rand(0, 360), 110);
        nigeru(c, g);
    }

    /** 土煙から一匹、地面を縫って逃げ、振り向いて、風にほどける */
    private static void nigeru(FxContext c, Vec3 g) {
        FxSerpent k = kitsune(3.0F, 0.11F);
        Vec3 f = c.dir.multiply(1, 0, 1).normalize(), s = new Vec3(-f.z, 0, f.x);
        float muki = c.random.nextBoolean() ? 1 : -1;
        double[] y = {g.y, g.y};
        k.start(g.add(0, 0.4, 0), f.scale(0.6).add(0, 1, 0));
        c.after(9, () -> dev.kiso.ninkai.sound.NkSounds.play(c.level, g.add(f.scale(2)), "taijutsu.izunaotoshi.nigeru", 0.9F, 1));
        c.draw(6, 44, (d, t, age) -> {
            float u = CoreCurve.smooth(age / 36F) * 0.7F + 0.3F * Math.min(1, age / 36F);
            double go = 0.6 + 7.4 * u, yoko = muki * (1.1 * Math.sin(u * 7.5) + 1.6 * u);
            Vec3 p = g.add(f.scale(go)).add(s.scale(yoko));
            double q = Targets.groundY(c.level, p.x, y[0] + 0.6, p.z, 2, 4);
            y[0] = Double.isNaN(q) ? y[0] : q;
            y[1] += (y[0] - y[1]) * 0.35;
            double hop = 0.22 + 0.95 * Math.max(0, Math.sin(Math.min(1, age / 9F) * Math.PI)) + 0.34 * Math.abs(Math.sin(u * 11));
            k.dying(CoreCurve.smooth((age - 30) / 13F));
            k.follow(p.x, y[1] + hop, p.z, d.time());
            k.draw(d);
        });
    }
}
