package dev.kiso.ninkai.client.jutsu.teiban;

import static dev.kiso.ninkai.jutsu.pack.teiban.Daidara.*;

import dev.kiso.ninkai.client.camera.CutList;
import dev.kiso.ninkai.client.fx.Curve;
import dev.kiso.ninkai.client.fx.FxAnchor;
import dev.kiso.ninkai.client.fx.FxContext;
import dev.kiso.ninkai.client.fx.FxDebris;
import dev.kiso.ninkai.client.fx.FxDraw;
import dev.kiso.ninkai.client.fx.FxEngine;
import dev.kiso.ninkai.client.fx.FxGround;
import dev.kiso.ninkai.client.fx.FxModel;
import dev.kiso.ninkai.client.fx.FxNode;
import dev.kiso.ninkai.client.fx.FxRamp;
import dev.kiso.ninkai.client.fx.FxRegistry;
import dev.kiso.ninkai.client.fx.FxScreen;
import dev.kiso.ninkai.client.fx.FxStyle;
import dev.kiso.ninkai.client.fx.stage.Kage;
import dev.kiso.ninkai.client.fx.stage.Sakuga;
import dev.kiso.ninkai.client.fx.stage.SkyTone;
import dev.kiso.ninkai.client.fx.stage.Stage;
import dev.kiso.ninkai.client.jutsu.BodyFx;
import dev.kiso.ninkai.client.jutsu.CoreCurve;
import dev.kiso.ninkai.client.model.NkModelInstance;
import dev.kiso.ninkai.client.model.NkWearables;
import dev.kiso.ninkai.client.sound.LoopSound;
import dev.kiso.ninkai.combat.entity.JutsuZone;
import dev.kiso.ninkai.jutsu.JutsuRank;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import javax.annotation.Nullable;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.client.event.RenderNameTagEvent;
import net.neoforged.neoforge.client.event.RenderPlayerEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.util.TriState;

/**
 * 体術・巨身・だいだら法師の見た目。体は本人のまま大きくし、蓑・肩の松・小屋を骨へ重ねる。
 * 肩には絵巻のすやり霞、まわりには鳥。大きさは tick の間もなめらかに描く。
 */
public final class DaidaraFx {
    /** 霞・藁・松葉・湯気・水 */
    private static final FxRamp KASUMI = FxRamp.stops(0F, 0x7E98A0, 0.35F, 0xC2CFC4, 0.7F, 0xEFE6CC, 1F, 0xFFFBEC), YUGE = FxRamp.stops(0F, 0x8E9C9A, 0.4F, 0xC9D0C4, 0.75F, 0xF0EEDE, 1F, 0xFFFFFF),
        HA = FxRamp.stops(0F, 0x10241C, 0.5F, 0x35583A, 1F, 0x8CA45E), WARA = FxRamp.stops(0F, 0x4E3A1C, 0.5F, 0xA98848, 1F, 0xF0E0AC), MIZU = FxRamp.stops(0F, 0x24485C, 0.4F, 0x5E98A6, 0.75F, 0xBCDCD4, 1F, 0xFFFFF4),
        SORA = FxRamp.stops(0F, 0x35507E, 0.35F, 0x7A8CA8, 0.65F, 0xE8A878, 1F, 0xFFE6B0);
    private static final SkyTone MAKI = SkyTone.of(0x2B557E, 0x93B8B0, 0xF0D9A4).glow(0xFFF1CC, 0.32F).cloud(0.45F, 0x7A8F98, 0xF8ECD2).land(0xF4E3BC, 0.20F, 0.12F),
        YUU = SkyTone.of(0x38446F, 0xB98A7E, 0xF8C98A).glow(0xFFDFA0, 0.45F).cloud(0.55F, 0x6A5A72, 0xFFD6A0).land(0xF6CFA0, 0.30F, 0.16F);
    private static final Kage FUKURE_KAGE = Kage.of(0xEBE0C6, 0x18221A, 0xC79A3A, 2).then(0x22301F, 0xF2E6C8, 0xFFFFFF, 1), DOSUN_KAGE = Kage.of(0xF2D9A6, 0x1E1812, 0xB9582A, 3).then(0x2A2018, 0xF8E8C4, 0xFFFFFF, 1);
    /** 巨人の体の 1px が何ブロックか */
    private static final float PX = 24F / 1.8F * 0.9375F / 16F;
    private static final Map<Integer, Karada> KYOJIN = new HashMap<>();

    private DaidaraFx() {}

    public static void register() {
        DaidaraAruki.init();
        FxRegistry.registerEntity("taijutsu/daidara/karada", (JutsuZone z) -> new Karada(z));
        FxRegistry.register("taijutsu/daidara/aruku", c -> {
            if (karada(c) instanceof Karada k) k.aruku(c);
        });
        FxRegistry.register("taijutsu/daidara/ashi", DaidaraFx::ashi);
        FxRegistry.register("taijutsu/daidara/utsu", DaidaraFx::utsu);
        FxRegistry.register("taijutsu/daidara/hiku", c -> {
            if (c.entity() instanceof LivingEntity e) {
                DaidaraAruki.isogashii(e, NAGE_NAGASA);
                FxEngine.add(new Nageru(c, e));
            }
        });
        FxRegistry.register("taijutsu/daidara/suwaru", c -> {
            if (karada(c) instanceof Karada k) k.suwaru(c);
        });
        NkWearables.provide((e, out) -> {
            Karada k = KYOJIN.get(e.getId());
            if (k == null || k.zone().owner() != e) return;
            float s = k.size(0);
            if (s > 2.6F) out.add("jutsu/daidara_yosooi", m -> {
                m.dissolveStyle = NkModelInstance.Dissolve.INK;
                m.dissolve = 1 - CoreCurve.smooth((s - 2.6F) / 4.2F);
            });
        });
        // 属性は2tickおきに届くので、描く時だけ、本当の大きさとの比を掛けてならす
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, RenderPlayerEvent.Pre.class, e -> {
            Karada k = KYOJIN.get(e.getEntity().getId());
            if (k == null) return;
            float s = k.size(e.getPartialTick()) / e.getEntity().getScale();
            e.getPoseStack().pushPose();
            e.getPoseStack().scale(s, s, s);
            k.osu = true;
        });
        NeoForge.EVENT_BUS.addListener(EventPriority.HIGHEST, RenderPlayerEvent.Post.class, e -> {
            Karada k = KYOJIN.get(e.getEntity().getId());
            if (k == null || !k.osu) return;
            k.osu = false;
            e.getPoseStack().popPose();
        });
        NeoForge.EVENT_BUS.addListener(RenderNameTagEvent.class, e -> {
            if (KYOJIN.containsKey(e.getEntity().getId())) e.setCanRender(TriState.FALSE);
        });
    }

    @Nullable
    private static Karada karada(FxContext c) {
        return c.entity() == null ? null : KYOJIN.get(c.entity().getId());
    }

    /** その人の、いまの大きさ。だいだら法師でなければ 0 */
    static float ookisa(Entity e, float partial) {
        Karada k = KYOJIN.get(e.getId());
        return k == null || k.zone().isRemoved() ? 0 : k.size(partial);
    }

    /** 歩いてよい時か（膨れきって、まだ座っていない） */
    static boolean arukeru(Entity e) {
        Karada k = KYOJIN.get(e.getId());
        return k != null && !k.zone().isRemoved() && k.toki() >= UGOKU && k.suwattaAt < 0 && !k.zone().ending() && k.ho < HO;
    }

    // ============================================================ 土と塵

    /** 一周する土の冠。高さがまちまちで、開きながら崩れる */
    private static void kanmuri(FxContext c, Vec3 g, float r, float h, int life, FxRamp ramp) {
        FxStyle s = FxStyle.tile("smoke", "noise").uvA(9, 1).scrollA(0.002F, 0.03F).uvB(6, 1.4F).scrollB(-0.003F, 0.05F).warp(0.4F).calm(0.6F).ramp(ramp).matte().edge(0.05F, 0).edgeSoft(0.24F).soft(0.8F);
        float z = c.rand(0, 6);
        int n = 7 + c.random.nextInt(4);
        c.draw(life, (d, t, a) -> {
            float k = CoreCurve.out(a / (life * 0.42F));
            d.at(g).cloth(s.erode(0.04F + 0.96F * CoreCurve.smooth((t - 0.22F) / 0.78F)), 48, 5, (u, v, o) -> {
                float th = u * Mth.TWO_PI, lobe = 0.60F + 0.36F * Mth.sin(th * n + z) + 0.20F * Mth.sin(th * (n * 2 + 1) - z * 2), y = h * lobe * k * (v - 0.55F * v * v * (0.7F + 1.3F * t));
                float out = r * (0.86F + 0.24F * CoreCurve.out(t)) + h * (0.25F + 0.95F * lobe) * v * k * (0.7F + 0.8F * t);
                o.set(Mth.sin(th) * out, y - 0.1F, Mth.cos(th) * out);
                o.heat = 0.50F + 0.40F * v * (0.6F + 0.5F * lobe);
                o.erode = 0.6F * CoreCurve.smooth((v - 0.45F) / 0.55F);
            });
        });
    }

    /** 重い物が地を打つ: 冠、転がる土煙、本物の土くれ、地を走る皺 */
    private static void dosun(FxContext c, Vec3 at, float r, float tuyosa) {
        FxRamp tuti = c.dustRamp(at);
        FxGround g = FxGround.around(c.level, at, r * 2.6F);
        kanmuri(c, at, r, r * 0.62F, 20, tuti);
        kanmuri(c, at, r * 1.45F, r * 0.32F, 26, tuti);
        FxStyle siwa = FxStyle.tile("smoke", "noise").uvA(7, 1).uvB(5, 1.2F).scrollA(0, 0.04F).calm(0.7F).ramp(tuti).matte().edge(0, 0.3F).edgeSoft(0.2F).soft(0.4F);
        c.draw(14, (d, t, a) -> {
            float k = r * (0.9F + 1.6F * CoreCurve.out(t));
            d.groundRing(siwa.erode(0.10F + 0.90F * t), at, k * 0.80F, k, 0.16F * r * (1 - t) + 0.08F, g);
            if (a < 7) d.warpRing(at.add(0, 0.6, 0), r * 3.4F, 0.2F + 0.7F * a / 7, 0.16F, 0.05F * tuyosa * (1 - a / 7));
        });
        BlockState s = FxDebris.below(c.level, at);
        int n = Math.round(9 + 4 * tuyosa);
        for (int i = 0; i < n; i++) {
            float a = Mth.TWO_PI * i / n + c.rand(-0.2F, 0.2F);
            Vec3 o = new Vec3(Mth.sin(a), 0, Mth.cos(a)), p = at.add(o.scale(r * c.rand(0.5F, 0.95F)));
            p = new Vec3(p.x, g.height(p.x, p.z) + 0.3, p.z);
            if (s != null) FxDebris.burst(c.level, s, p, o.scale(0.7).add(0, 1.1, 0).normalize(), 0.45F, 0.42F + 0.30F * tuyosa, 3, 0.26F + 0.05F * r, c.random);
            c.emit("smoke_billow").ramp(tuti).matte().soft(0.8F).at(p).sphere(0.4F).dir(o.add(0, 0.22, 0), 16).speed(0.16F + 0.10F * tuyosa, 0.34F + 0.22F * tuyosa).drag(0.88F).life(20, 38).size(0.16F * r, 0.40F * r).sizeCurve(Curve.of(0, 0.35F, 0.35F, 1, 1, 1.4F)).erode(Curve.of(0, 0, 0.35F, 0.12F, 1, 1)).rotation(-40, 40).burst(2);
        }
        c.emit("rock_pebble").ramp(tuti).matte().at(at.add(0, 0.2, 0)).ring(r * 0.8F, 0.6F).outward().lift(0.45F).speed(0.2F, 0.4F + 0.3F * tuyosa).gravity(0.05F).drag(0.98F).bounce(0.4F).life(24, 46).size(0.06F, 0.20F).playSpeed().randomStart().burst(24);
        c.decal(FxStyle.sprite("rock_crack_2").ramp(FxRamp.INK).glow(0).bloom(0).lit(1).alpha(0.8F).frame(11.9F), at, r * 2.1F, c.rand(0, 360), 240);
        FxScreen.shake(0.34F + 0.40F * tuyosa, 8 + Math.round(4 * tuyosa), at, 30 + 16 * tuyosa);
    }

    // ============================================================ 巨人

    private record Ato(Vec3 at, Vec3 f, int umare) {}

    private static final class Karada extends BodyFx<JutsuZone> {
        private final FxStyle kumo = FxStyle.sprite("suyari").ramp(KASUMI).matte().glow(0).bloom(0).lit(0.85F).soft(0.6F).edgeSoft(0.16F), tori, sora = FxStyle.tile("noise").uvA(0.5F, 0.5F).calm(0.72F).ramp(SORA).glow(0.10F).bloom(0.08F).lit(0.35F).soft(0).bias(0.10F).edgeSoft(0.10F),
            soraKumo = FxStyle.sprite("suyari").ramp(KASUMI).heat(1.05F).glow(0.05F).bloom(0).lit(0.4F).soft(0).bias(0.14F).edgeSoft(0.14F);
        private final FxModel[] toriM = new FxModel[5];
        private final List<Ato> ato = new ArrayList<>();
        private Vec3 kasumi, kasumiO, moto = Vec3.ZERO, mae = new Vec3(0, 0, 1);
        private int chijimuAt = -1, suwattaAt = -1, yameAt = -1, ho;
        private float yameKara;
        private boolean osu;

        Karada(JutsuZone z) {
            super(z);
            for (int i = 0; i < toriM.length; i++) toriM[i] = new FxModel("jutsu/daidara_tori").play("tobu", 0.9F + 0.08F * i);
            tori = toriM[0].plain().lit(1);
            kasumi = kasumiO = z.position();
        }

        JutsuZone zone() {
            return e;
        }

        int toki() {
            return age;
        }

        /** なめらかな大きさ */
        float size(float partial) {
            float t = Math.max(0, age - 1 + partial);
            if (chijimuAt >= 0) return shibomu(OO, t - chijimuAt, CHIJIMI);
            if (yameAt >= 0) return shibomu(yameKara, t - yameAt, 14);
            return fukuramu(t);
        }

        @Override
        protected void update() {
            if (!(e.owner() instanceof LivingEntity w)) return;
            if (age == 0) {
                KYOJIN.put(w.getId(), this);
                w.noCulling = true;
                moto = w.position();
                mae = Vec3.directionFromRotation(0, w.getYRot());
                hajime(w);
            }
            if (chijimuAt < 0 && e.fxParam() > 1.5F) chijimuAt = age;
            if (e.ending() && chijimuAt < 0 && yameAt < 0) {
                yameKara = fukuramu(age);
                yameAt = age;
            }
            Vec3 at = w.position();
            kasumiO = kasumi;
            kasumi = kasumi.lerp(at, age < UGOKU ? 1 : 0.075); // 霞は、歩く巨人に遅れて付いてくる
            FxRamp tuti = c.dustRamp(at);
            if (age < UGOKU && yameAt < 0) fukure(w, at, tuti);
            float s = size(1);
            boolean tidimi = chijimuAt >= 0 && age < chijimuAt + CHIJIMI + 8 || yameAt >= 0 && age < yameAt + 16;
            if (tidimi) {
                // 湯気とともに縮む。抜けた分だけ、体の輪郭から白く噴く
                for (int i = 0; i < 4; i++) {
                    float a = c.rand(0, Mth.TWO_PI), h = c.rand(0.1F, 1F) * 1.7F * s;
                    Vec3 o = new Vec3(Mth.sin(a), 0, Mth.cos(a)), p = at.add(o.scale(0.34F * s)).add(0, h, 0);
                    c.emit("smoke_billow").ramp(YUGE).matte().lit(0.8F).soft(0.8F).at(p).sphere(0.1F * s).dir(o.add(0, 0.9, 0), 24).speed(0.12F, 0.20F + 0.03F * s).drag(0.92F).life(22, 44).size(0.25F + 0.10F * s, 0.5F + 0.20F * s).sizeCurve(Curve.of(0, 0.35F, 0.4F, 1, 1, 1.5F)).erode(Curve.of(0, 0, 0.35F, 0.15F, 1, 1)).rotation(-50, 50).burst(1);
                }
                if (age % 3 == 0) c.emit("suyari").ramp(YUGE).matte().lit(0.8F).at(at.add(0, s, 0)).ring(0.5F * s, 0.2F).outward().lift(0.4F).speed(0.05F, 0.14F).drag(0.95F).life(26, 40).size(0.24F * s + 0.4F, 0.45F * s + 0.6F).alpha(0.8F, Curve.HOLD_FADE).pickFrame().burst(1);
            }
            // 蓑から、藁くずと松葉がこぼれる
            if (s > 8 && age % 6 == 0) c.emit(age % 12 == 0 ? "leaf_1" : "matsuba").ramp(age % 12 == 0 ? WARA : HA).matte().at(at.add(0, 17, 0)).sphere(5.5F).dir(new Vec3(0, -1, 0), 50).speed(0.02F, 0.08F).gravity(0.005F).drag(0.96F).turbulence(0.03F, 0.4F).life(60, 100).size(0.10F, 0.22F).spin(-6, 6).alpha(Curve.HOLD_FADE).pickFrame().burst(1);
        }

        private void hajime(LivingEntity w) {
            LoopSound.follow(w, "taijutsu.daidara.yama", 1.0F, () -> !e.isRemoved() && !e.ending() && chijimuAt < 0).fade(40, 24).swell(() -> 0.1F + 0.9F * Math.min(1, size(0) / 12));
            Stage.sky(moto.add(0, 10, 0), 130, MAKI, 16, 52, 40).glowAt(() -> moto.add(mae.scale(-70)).add(0, 26, 0));
            if (!c.mine()) return;
            CutList l = CutList.of(w, JutsuRank.S);
            // 一: 足もと。踏みしめた足が、目の前でふくらむ
            l.cut(22).from(l.me(1.5, 0.35, 2.7)).to(l.me(1.9, 0.30, 5.2)).look(l.me(0, 1.0, 0)).lookTo(l.me(0, 3.4, 0)).fov(0.05F, 0.26F).roll(-4, 2);
            // 二: 森の横から。屋根の高さを越える
            l.cut(17).from(l.me(-12.5, 1.5, 10)).to(l.me(-14.5, 1.3, 11)).look(l.me(0, 3.0, 0)).lookTo(l.me(0, 7.0, 0)).fov(0.10F, 0.20F).roll(3, -2).wipe(Sakuga.Wipe.HARAI, 6, 0x2A3A26);
            // 三: 豆粒になった側から、天を見上げる
            l.cut(15).from(l.me(3.4, 1.1, 17)).to(l.me(4.2, 0.9, 20.5)).look(l.me(0, 8.0, 0)).lookTo(l.me(0, 14.0, 0)).fov(0.16F, 0.34F).roll(-3, 3).wipe(Sakuga.Wipe.YABURE, 6, 0xF0E4C8);
            // 四: 雲の上。肩の松と小屋のそばを、鳥が横切る
            l.cut(UGOKU - 54).from(l.me(9.0, 25.5, 11.5)).to(l.me(12.0, 26.5, 9.0)).look(l.me(1.0, 20.0, 0)).fov(0.10F, 0.16F).roll(2, -1).wipe(Sakuga.Wipe.SUMI, 7, 0x1C2420).free();
            l.gaze(3, 4, l.me(0.6, 0, 2.6), 0.55F, 0, 0).gaze(HAKU_1 + 1, 4, l.me(0, 1.2, 9), 0.5F, 3, 0.3F).gaze(20, 5, l.me(1.4, 0, 3.4), 0.6F, -2, 0).gaze(HAKU_2 + 1, 4, l.me(-5, 3, 16), 0.5F, -3, 0.5F).gaze(37, 4, l.me(-1, 0, 6), 0.7F, 2, 0)
                .gaze(HAKU_3 + 2, 6, l.me(0, 21, 60), 0.75F, 0, 0.9F).gaze(52, 7, l.me(3, 0, 13), 0.7F, -3, 0).gaze(UGOKU - 3, 9, null, 0);
            l.play();
        }

        /** 踏ん張ってから、膨れきるまで */
        private void fukure(LivingEntity w, Vec3 at, FxRamp tuti) {
            float s = size(1);
            // 地鳴り: 足もとの小石が、浮いては落ちる
            if (age > 3 && age < HAKU_3) {
                c.emit("rock_pebble").ramp(tuti).matte().at(at.add(0, 0.1, 0)).ring(1.2F + 0.8F * s, 1.6F).upward(12).speed(0.06F, 0.16F + 0.02F * s).gravity(0.028F).bounce(0.3F).life(14, 26).size(0.03F, 0.05F + 0.02F * s).playSpeed().randomStart().burst(3);
                if (age % 2 == 0) FxScreen.shake(0.10F + 0.02F * s, 3, at, 24);
            }
            if (age == 5) {
                c.emit("dust_kick").ramp(tuti).matte().soft(0.5F).at(at.add(0, 0.1, 0)).ring(0.7F, 0.2F).outward().speed(0.10F, 0.22F).drag(0.86F).life(12, 20).size(0.3F, 0.55F).burst(12);
                FxScreen.shake(0.35F, 6, at, 18);
            }
            if (c.mine()) {
                if (age == HAKU_3 - 4) Stage.hush(4);
                if (age == HAKU_3 - 3) Sakuga.hold(3, 0.06F);
            }
            for (int i = 0; i < 3; i++) if (age == haku(i)) {
                float r = 1.6F + 2.3F * i;
                dosun(c, at, r + 0.6F, 0.35F + 0.4F * i);
                int n = i;
                // 膨れた体が押しのけた風が、草を分けて走る
                FxGround g = FxGround.around(c.level, at, 10 + 8 * i);
                FxStyle kaze = FxStyle.tile("flow", "noise").uvA(6, 1).uvB(8, 1.4F).scrollA(0, -0.05F).calm(0.5F).ramp(YUGE).matte().lit(0.8F).alpha(0.7F).edge(0, 0.35F).edgeSoft(0.3F).soft(0.5F);
                c.draw(16, (d, t, a) -> {
                    float k = r + (8 + 7 * n) * CoreCurve.out(t);
                    d.groundRing(kaze.erode(0.30F + 0.70F * t), at, k * 0.72F, k, 0.5F + 0.5F * n, g);
                });
                c.emit("smoke_billow").ramp(YUGE).matte().lit(0.8F).soft(0.6F).at(at.add(0, 0.8 * SUN_[i + 1], 0)).sphere(0.3F * SUN_[i + 1]).outward().lift(0.25F).speed(0.10F + 0.10F * i, 0.24F + 0.16F * i).drag(0.88F).life(16, 30).size(0.3F + 0.4F * i, 0.7F + 0.8F * i).erode(Curve.of(0, 0, 0.35F, 0.15F, 1, 1)).rotation(-40, 40).burst(9);
                if (c.mine()) FxScreen.radialBlur(0.25F + 0.12F * i, 5);
                if (i == 2) {
                    if (c.mine()) {
                        Stage.kage(FUKURE_KAGE, () -> at.add(0, 14, 0));
                        c.after(3, () -> Sakuga.look(Sakuga.Look.HANGA, 1, 7, 6, 0x182018, 0xE8CE94));
                    }
                    Stage.shine(() -> at.add(mae.scale(-10)).add(0, 21, 0), 46, 0xFFE9B8, 0.8F, 6, 14, 26);
                }
            }
            // 雲を割って伸びる間、頭の上から霞の切れ端が流れ落ちる
            if (age > HAKU_3 && age < HAKU_3 + 16 && age % 2 == 0) c.emit("suyari").ramp(KASUMI).matte().lit(0.85F).at(at.add(0, 1.8 * s, 0)).ring(3.4F, 1).outward().lift(-0.5F).speed(0.12F, 0.26F).drag(0.94F).life(24, 40).size(1.2F, 2.4F).alpha(0.9F, Curve.HOLD_FADE).pickFrame().burst(2);
        }

        /** 後ろの足が土を抜ける */
        void aruku(FxContext c) {
            ho = Math.round(c.param(0, 1));
            Vec3 at = c.pos, f = c.dir, side = new Vec3(-f.z, 0, f.x);
            boolean migi = c.param(1, 0) > 0.5F;
            Vec3 asi = at.add(f.scale(-6.8 * PX)).add(side.scale((migi ? 1 : -1) * 3 * PX)), g = new Vec3(asi.x, FxGround.around(c.level, asi, 3).height(asi.x, asi.z), asi.z);
            BlockState s = FxDebris.below(c.level, g);
            for (int i = 0; i < 4; i++) c.after(1 + i * 2, () -> {
                Vec3 p = g.add(0, 1.4, 0);
                if (s != null) FxDebris.burst(c.level, s, p.add(c.rand(-1.6F, 1.6F), 0, c.rand(-1.6F, 1.6F)), new Vec3(0, -1, 0), 0.8F, 0.10F, 3, 0.34F, c.random);
                c.emit("smoke_sand").ramp(c.dustRamp(g)).matte().at(g.add(0, 0.4, 0)).ring(2.0F, 0.5F).outward().lift(0.2F).speed(0.04F, 0.12F).drag(0.92F).life(18, 32).size(0.7F, 1.4F).alpha(0.6F, Curve.HOLD_FADE).burst(2);
            });
            // 踏み越えられた梢から、葉が舞い上がる
            c.every(12, t -> c.emit(t % 2 == 0 ? "leaf_1" : "leaf_3").ramp(HA).matte().at(at.add(f.scale(1 + t * 0.7)).add(0, 4 + 3 * Mth.sin(t), 0)).box(2.4F, 2.5F, 2.4F).upward(60).speed(0.04F, 0.16F).gravity(0.008F).drag(0.95F).turbulence(0.03F, 0.5F).life(34, 60).size(0.08F, 0.17F).spin(-10, 10).alpha(Curve.HOLD_FADE).pickFrame().burst(1));
        }

        void suwaru(FxContext c) {
            suwattaAt = age;
            if (!(e.owner() instanceof LivingEntity w)) return;
            Vec3 at = w.position(), f = c.dir, siri = at.add(f.scale(-1.5));
            if (c.mine()) {
                CutList l = CutList.of(w, JutsuRank.S);
                // 五: 真正面の低い所。空いっぱいの尻もちが降ってくる
                l.cut(24).from(l.me(-5.5, 1.2, 17)).to(l.me(-4.6, 1.0, 14.5)).look(l.me(0, 11, 0)).lookTo(l.me(0, 6.0, 0)).fov(0.30F, 0.18F).roll(3, -2);
                // 六: 高い空から。足跡の池が点々と続く先で、湯気を立てて縮んでいく
                l.cut(CHIJIMU + CHIJIMI - 18).from(l.me(7, 23, 17)).to(l.me(3.0, 9.0, 11.5)).look(l.me(0, 3.0, -9)).lookTo(l.me(0, 1.6, -5)).fov(0.22F, 0.12F).roll(-2, 1).wipe(Sakuga.Wipe.SUMI, 8, 0x2A2430).free();
                l.gaze(1, 6, l.me(0, 30, 24), 0.5F).gaze(DOSUN - 2, 3, l.me(0, 0, 11), 0.75F, 0, 0).gaze(DOSUN + 1, 3, l.me(0, 6, 20), 0.6F, 3, 0.8F).gaze(26, 12, l.me(-6, 0, 16), 0.5F, -2, 0).gaze(CHIJIMU + 4, 14, l.me(4, 0, 10), 0.5F).gaze(CHIJIMU + CHIJIMI, 12, null, 0);
                l.play();
                c.after(DOSUN - 4, () -> Stage.hush(4));
                c.after(DOSUN - 3, () -> Sakuga.hold(3, 0.05F));
                c.after(DOSUN, () -> Stage.kage(DOSUN_KAGE, () -> siri.add(0, 7, 0)));
                c.after(DOSUN + 4, () -> Sakuga.look(Sakuga.Look.HANGA, 1, 8, 7, 0x231A14, 0xF0C688));
            }
            c.after(DOSUN, () -> {
                Stage.sky(at.add(0, 8, 0), 140, YUU, 10, CHIJIMU + CHIJIMI + 10, 70).glowAt(() -> at.add(f.scale(-80)).add(0, 14, 0));
                dosun(c, siri, 6.4F, 1.7F);
                BlockState s = FxDebris.below(c.level, siri);
                FxGround g = FxGround.around(c.level, siri, 20);
                // 輪の地揺れ: 波の頭で、本物の土が跳ねては落ちる
                c.every(9, t -> {
                    float r = 7 + t * 1.9F;
                    int n = 14 + t * 2;
                    for (int i = 0; i < n; i++) {
                        float a = Mth.TWO_PI * (i + c.rand(0, 0.8F)) / n;
                        Vec3 p = siri.add(Mth.sin(a) * r, 0, Mth.cos(a) * r);
                        p = new Vec3(p.x, g.height(p.x, p.z) + 0.2, p.z);
                        BlockState b = FxDebris.below(c.level, p);
                        if (b != null || s != null) FxDebris.launch(b != null ? b : s, p, new Vec3(Mth.sin(a) * 0.06, 0.40 - 0.022 * t + c.rand(0, 0.12F), Mth.cos(a) * 0.06), 0.62F - 0.03F * t, 26, c.random);
                        if (i % 2 == 0) c.emit("smoke_billow").ramp(c.dustRamp(p)).matte().soft(0.8F).at(p).sphere(0.3F).upward(30).speed(0.06F, 0.18F).drag(0.9F).life(18, 32).size(0.7F, 1.5F).erode(Curve.of(0, 0, 0.35F, 0.12F, 1, 1)).rotation(-40, 40).burst(1);
                    }
                });
                FxStyle nami = FxStyle.tile("smoke", "noise").uvA(12, 1).uvB(8, 1.2F).scrollA(0, 0.05F).calm(0.6F).ramp(c.dustRamp(siri)).matte().edge(0, 0.25F).edgeSoft(0.2F).soft(0.6F);
                c.draw(12, (d, t, a) -> {
                    float k = 7 + a * 1.9F;
                    d.groundRing(nami.erode(0.05F + 0.95F * t * t), siri, k - 2.2F, k + 0.6F, 2.0F * (1 - 0.7F * t), g);
                });
                FxScreen.shake(1.6F, 26, at, 64);
            });
        }

        @Override
        public void render(FxDraw d, float partial) {
            if (!(e.owner() instanceof LivingEntity w)) return;
            float t = Math.max(0, age - 1 + partial);
            boolean mine = FxAnchor.firstPerson(w);
            Vec3 at = kasumiO.lerp(kasumi, partial);
            float saru = chijimuAt >= 0 ? CoreCurve.smooth((t - chijimuAt) / 34F) : yameAt >= 0 ? CoreCurve.smooth((t - yameAt) / 22F) : 0;
            // すやり霞: 遠くの空から寄ってきて、肩と胸のまわりに棚引く
            if (saru < 1) for (int k = 0; k < 8; k++) {
                float a = CoreCurve.smooth((t - HAKU_3 + 6 - k * 2) / 24F);
                if (a <= 0) continue;
                float r = 8.4F + 1.5F * (k * 5 % 4) + 22 * (1 - a) + 12 * saru, w0 = 9.5F + 1.7F * (k * 3 % 4), y = mine ? 7.5F + 1.25F * k : 9.5F + 1.45F * k, th0 = k * 2.18F + 0.0042F * t * (k % 2 == 0 ? 1 : -0.7F);
                y += 0.35F * Mth.sin(t * 0.03F + k);
                float yy = y;
                d.at(at).cloth(kumo.frame(k % 3).heat(0.92F + 0.06F * (k % 3)).erode(Mth.clamp(1 - a * 0.94F + saru, 0, 1)), 14, 2, (u, v, o) -> {
                    float th = th0 + (u - 0.5F) * w0 / r;
                    o.set(Mth.sin(th) * r, yy + (0.5F - v) * w0 / 3, Mth.cos(th) * r);
                });
            }
            // 鳥が五羽、頭のまわりを巡る
            if (t > HAKU_3 + 2 && saru < 1) for (int i = 0; i < toriM.length; i++) {
                float a = CoreCurve.smooth((t - HAKU_3 - 2 - i * 3) / 20F), r = 7.5F + 1.7F * i + 18 * (1 - a) + 26 * saru * saru, th = i * 1.9F + t * (0.036F - 0.003F * i), y = 18.5F + 1.6F * (i * 3 % 5) + 1.0F * Mth.sin(t * 0.05F + i * 2) + 8 * saru;
                d.at(at.add(Mth.sin(th) * r, y, Mth.cos(th) * r)).face(new Vec3(Mth.cos(th), 0.12 * Mth.cos(t * 0.05F + i * 2), -Mth.sin(th))).rotZ(-20);
                toriM[i].draw(d, 1.5F, tori.erode(Math.max(1 - a, saru)));
            }
            for (Ato q : ato) ike(d, q, t - q.umare);
        }

        /** 足跡の池。縮み始めると、暮れた空と霞が水面に映る */
        private void ike(FxDraw d, Ato q, float t) {
            if (chijimuAt < 0) return;
            float k = CoreCurve.smooth((age + d.partial() - chijimuAt - 4) / 20F);
            if (k <= 0) return;
            Vec3 f = q.f, s = new Vec3(-f.z, 0, f.x);
            Vec3 m = q.at.add(0, -1.02, 0);
            d.at(m).cloth(sora.erode(1 - 0.96F * k), 18, 5, (u, v, o) -> {
                float th = u * Mth.TWO_PI, uu = Mth.cos(th) * 0.76F * v, vv = Mth.sin(th) * 0.76F * v;
                double x = uu * 3.7, z = vv * (2.15 - 0.30 * Math.cos(uu * 2.6 + 0.4));
                o.set((float) (f.x * x + s.x * z), 0, (float) (f.z * x + s.z * z));
                o.heat = 0.62F + 0.55F * (uu + 0.2F) + 0.05F * Mth.sin(t * 0.12F + v * 9);
                o.erode = 0.7F * CoreCurve.smooth((v - 0.80F) / 0.20F);
            });
            float nagare = 0.5F * Mth.sin(t * 0.02F + q.umare);
            d.at(m.add(f.scale(0.7 + nagare * 0.4)).add(0, 0.02, 0)).face(f).floor(soraKumo.frame(q.umare % 3).erode(1 - 0.92F * k), 2.1F, 0.7F);
            d.at(m.add(f.scale(-1.2 - nagare * 0.4)).add(0, 0.02, 0)).face(f).floor(soraKumo.frame((q.umare + 1) % 3).erode(1 - 0.92F * k), 1.7F, 0.56F);
        }

        @Override
        public void end() {
            Entity w = e.owner();
            if (w == null) {
                KYOJIN.values().removeIf(k -> k == this);
                return;
            }
            if (KYOJIN.remove(w.getId(), this)) w.noCulling = false;
        }
    }

    private static final int HAKU_1 = haku(0), HAKU_2 = haku(1), HAKU_3 = haku(2);
    private static final float[] SUN_ = {1, 3, 7, OO};

    // ============================================================ 足が着く

    private static void ashi(FxContext c) {
        Vec3 g = c.pos, f = c.dir;
        dosun(c, g, 3.4F, 0.75F);
        if (karada(c) instanceof Karada k) k.ato.add(new Ato(g, f, k.toki()));
        // 沈んだ土踏まずから、水が湧く
        Vec3 m = g.add(0, -0.95, 0);
        c.after(10, () -> {
            c.emit("water_crown_small").ramp(MIZU).matte().lit(0.8F).at(m.add(0, 0.1, 0)).ring(1.4F, 0.8F).upward(10).speed(0, 0.02F).life(12, 18).size(0.5F, 1.0F).playSpeed().burst(5);
            c.emit("water_droplet").ramp(MIZU).matte().lit(0.8F).at(m).ring(1.2F, 0.8F).upward(30).speed(0.12F, 0.34F).gravity(0.03F).life(14, 24).size(0.05F, 0.13F).pickFrame().burst(20);
        });
        c.every(70, t -> {
            if (t < 14 || t % 9 != 5) return;
            Vec3 p = m.add(f.scale(c.rand(-1.8F, 1.8F))).add(c.rand(-0.7F, 0.7F), 0.06, c.rand(-0.7F, 0.7F));
            c.emit("water_ripple").ramp(MIZU).matte().lit(0.8F).flat().at(p).speed(0, 0).life(20, 28).size(0.7F, 1.4F).playSpeed().alpha(0.8F, Curve.HOLD_FADE).burst(1);
        });
    }

    // ============================================================ 掌

    private static void utsu(FxContext c) {
        if (!(c.entity() instanceof LivingEntity w)) return;
        DaidaraAruki.isogashii(w, UTU_NAGASA);
        Vec3 at = c.pos, me = w.position(), f = c.dir, side = new Vec3(-f.z, 0, f.x);
        double takai = 23, y0 = at.y - me.y;
        // 振り下ろす掌が、空気を帯にして引きずる
        FxStyle obi = FxStyle.tile("flow", "noise").uvA(1.2F, 3).uvB(2, 4).scrollA(0.02F, -0.10F).calm(0.4F).ramp(YUGE).matte().lit(0.85F).edge(0.12F, 0.12F).edgeSoft(0.3F).soft(0.4F);
        c.draw(5, 13, (d, t, a) -> {
            float atama = Mth.clamp((a + 1) / 4F, 0, 1), siri = Mth.clamp((a - 3) / 7F, 0, 1);
            d.at(me).cloth(obi.erode(0.12F + 0.88F * CoreCurve.smooth((a - 2) / 10F)), 4, 18, (u, v, o) -> {
                float k = Mth.lerp(v, siri, atama), q = k * k * (3 - 2 * k), th = q * 1.75F;
                double z = -3 * (1 - q) + TODOKU * Math.sin(Math.min(1.5708, th)) * 1.12, y = Mth.lerp(q, takai, y0) + 6.5 * Math.sin(q * Math.PI) * (1 - 0.4 * q), x = (u - 0.5) * 4.2 + 2.2 * (1 - q);
                Vec3 p = f.scale(z).add(side.scale(x)).add(0, y, 0);
                o.set((float) p.x, (float) p.y, (float) p.z);
                o.heat = 0.6F + 0.35F * v;
            });
        });
        c.after(UTU, () -> {
            dosun(c, at, 4.2F, 1.0F);
            for (int i = 0; i < 3; i++) kanmuri(c, at, 2.0F + i * 1.1F, 3.4F - i * 0.8F, 14 + i * 3, c.dustRamp(at));
            if (c.mine()) FxScreen.radialBlur(0.3F, 4);
        });
    }

    // ============================================================ 引き抜いて、投げる

    private static final class Nageru extends FxNode {
        final FxContext c;
        final LivingEntity w;
        final Vec3 me, at, saki, f, way, side;
        final boolean ki;
        final int tobu;
        final FxModel m;
        final FxStyle hada;
        final BlockState tuti;
        final FxRamp chiri;
        float mawari;

        Nageru(FxContext c, LivingEntity w) {
            super(-1);
            this.c = c;
            this.w = w;
            me = w.position();
            at = c.pos;
            saki = c.target;
            f = Vec3.directionFromRotation(0, w.getYRot());
            way = saki.subtract(me).multiply(1, 0, 1).normalize();
            side = new Vec3(-way.z, 0, way.x);
            ki = c.param(0, 0) > 0.5F;
            tobu = Math.round(c.param(1, 14));
            m = new FxModel(ki ? "jutsu/daidara_ki" : "jutsu/daidara_iwa");
            hada = m.plain().lit(1);
            tuti = FxDebris.below(c.level, at.add(0, 0.2, 0));
            chiri = c.dustRamp(at);
        }

        /** 握っている物の芯。巨人の足もとから見た（前, 高さ） */
        private Vec3 sin(float t) {
            Vec3 a = at.add(0, ki ? 5 : -0.5, 0), b = me.add(f.scale(0.4)).add(0, ki ? 27.0 : 29.0, 0), e = me.add(way.scale(-6.5)).add(0, 26, 0), g = me.add(way.scale(8.0)).add(0, 24.5, 0);
            if (t < 19) {
                float k = CoreCurve.out((t - NUKU) / 5F);
                return a.lerp(b, k).add(f.scale(4.5 * Math.sin(k * Math.PI)));
            }
            if (t < 22.6F) return b.lerp(e, CoreCurve.smooth((t - 19) / 3.6F));
            if (t < NAGE) {
                float k = (t - 22.6F) / (NAGE - 22.6F);
                return e.lerp(g, k * k).add(0, 2.4 * Math.sin(k * Math.PI), 0);
            }
            float k = Math.min(1, (t - NAGE) / tobu);
            Vec3 z = tukiatari();
            return g.lerp(z, k).add(0, 4 * k * (1 - k) * (2 + 0.10 * z.distanceTo(g)), 0);
        }

        private Vec3 tukiatari() {
            return ki ? saki.subtract(jiku(150).scale(4.4)) : saki.add(0, 1.5, 0);
        }

        /** 倒れ具合（度）。0=直立 90=梢が前 */
        private float katamuki(float t) {
            if (t < 19) return Mth.lerp(CoreCurve.smooth((t - NUKU) / 5F), 0, -66);
            if (t < 22.6F) return Mth.lerp(CoreCurve.smooth((t - 19) / 3.6F), -66, -96);
            if (t < NAGE) return Mth.lerp((t - 22.6F) / (NAGE - 22.6F), -96, -20);
            return Mth.lerp(Math.min(1, (t - NAGE) / tobu), -20, 150 + (tobu > 13 ? 360 : 0));
        }

        private Vec3 jiku(float deg) {
            return way.scale(Mth.sin(deg * Mth.DEG_TO_RAD)).add(0, Mth.cos(deg * Mth.DEG_TO_RAD), 0);
        }

        @Override
        protected void tick() {
            int t = age;
            if (t == TUKAMU || t == TUKAMU + 3) {
                kanmuri(c, at, ki ? 1.6F : 3.0F, 1.2F, 12, chiri);
                FxScreen.shake(0.35F, 6, at, 30);
            }
            if (t >= TUKAMU && t < NUKU && tuti != null) FxDebris.burst(c.level, tuti, at.add(c.rand(-2, 2), 0.3, c.rand(-2, 2)), new Vec3(0, 1, 0), 0.8F, 0.26F, 2, 0.3F, c.random);
            if (t == NUKU) dosun(c, at, ki ? 2.8F : 3.8F, 0.7F);
            if (t > NUKU && t < NAGE + tobu) {
                Vec3 p = sin(t);
                if (tuti != null && t < NAGE + 5) FxDebris.burst(c.level, tuti, p.subtract(ki ? jiku(katamuki(t)).scale(5.5) : new Vec3(0, 2.4, 0)), new Vec3(0, -1, 0), 0.8F, 0.14F, 2, 0.34F, c.random);
                c.emit("rock_pebble").ramp(chiri).matte().at(p.add(0, -1.5, 0)).sphere(2.2F).dir(new Vec3(0, -1, 0), 40).speed(0.04F, 0.16F).gravity(0.045F).bounce(0.3F).life(26, 44).size(0.06F, 0.18F).playSpeed().randomStart().burst(4);
                if (ki) c.emit(t % 2 == 0 ? "matsuba" : "leaf_1").ramp(HA).matte().at(p).sphere(2.8F).outward().speed(0.03F, 0.12F).gravity(0.008F).drag(0.95F).turbulence(0.03F, 0.5F).life(30, 60).size(0.10F, 0.24F).spin(-10, 10).alpha(Curve.HOLD_FADE).pickFrame().burst(3);
                if (t > NAGE) c.emit("smoke_sand").ramp(chiri).matte().at(p).sphere(1.6F).speed(0, 0.05F).drag(0.92F).life(14, 24).size(1.0F, 2.0F).alpha(0.6F, Curve.HOLD_FADE).burst(2);
            }
            if (t == NAGE + tobu) {
                dosun(c, saki, ki ? 4.4F : 5.4F, 1.25F);
                if (ki) {
                    c.emit("leaf_1").ramp(HA).matte().at(saki.add(0, 1.4, 0)).sphere(2.4F).outward().lift(0.3F).speed(0.2F, 0.6F).gravity(0.012F).drag(0.92F).turbulence(0.04F, 0.5F).life(40, 80).size(0.10F, 0.26F).spin(-12, 12).alpha(Curve.HOLD_FADE).pickFrame().burst(46);
                    c.emit("matsuba").ramp(HA).matte().at(saki.add(0, 1.2, 0)).sphere(2).outward().speed(0.2F, 0.5F).gravity(0.02F).drag(0.93F).life(26, 46).size(0.3F, 0.7F).spin(-12, 12).pickFrame().alpha(Curve.HOLD_FADE).burst(16);
                } else if (tuti != null) FxDebris.burst(c.level, net.minecraft.world.level.block.Blocks.MOSSY_COBBLESTONE.defaultBlockState(), saki.add(0, 2, 0), new Vec3(0, 1, 0), 1.0F, 0.9F, 18, 0.6F, c.random);
            }
            if (t == NAGE + tobu + 66) {
                Vec3 p = saki.add(0, ki ? 4 : 1.4, 0);
                if (!ki) FxDebris.burst(c.level, net.minecraft.world.level.block.Blocks.MOSSY_COBBLESTONE.defaultBlockState(), p, new Vec3(0, 1, 0), 1.0F, 0.22F, 26, 0.6F, c.random);
                c.emit("smoke_billow").ramp(chiri).matte().soft(0.8F).at(p).sphere(2.4F).outward().speed(0.03F, 0.12F).drag(0.92F).life(20, 36).size(0.8F, 1.7F).erode(Curve.of(0, 0, 0.35F, 0.12F, 1, 1)).burst(10);
            }
            if (t > NAGE + tobu + 84) kill();
        }

        @Override
        protected void render(FxDraw d, float t) {
            if (t < NUKU) return;
            float tuita = t - NAGE - tobu, er = CoreCurve.smooth((tuita - 64) / 18F);
            if (er >= 1) return;
            Vec3 p = sin(t);
            float k = katamuki(t), oo = ki ? 3.0F : 3.2F;
            if (tuita > 0) k += 7 * Mth.sin(tuita * 1.5F) * (float) Math.exp(-tuita * 0.16F);
            if (ki) d.at(p.subtract(jiku(k).scale(4.4))).face(way).rotX(k);
            else d.at(p).face(way).rotX(t < NAGE ? k * 0.25F : -20 + Math.min(tobu, t - NAGE) * 23);
            m.draw(d, oo, hada.erode(er));
        }
    }
}
