package dev.kiso.ninkai.client.jutsu.eiton;

import static dev.kiso.ninkai.jutsu.pack.eiton.Kagenekomata.*;

import dev.kiso.ninkai.client.fx.Curve;
import dev.kiso.ninkai.client.fx.FxCapture;
import dev.kiso.ninkai.client.fx.FxContext;
import dev.kiso.ninkai.client.fx.FxDraw;
import dev.kiso.ninkai.client.fx.FxRamp;
import dev.kiso.ninkai.client.fx.FxRegistry;
import dev.kiso.ninkai.client.fx.FxStyle;
import dev.kiso.ninkai.client.jutsu.BodyFx;
import dev.kiso.ninkai.client.jutsu.CoreCurve;
import dev.kiso.ninkai.client.sound.LoopSound;
import dev.kiso.ninkai.combat.entity.JutsuZone;
import java.util.HashMap;
import java.util.Map;
import javax.annotation.Nullable;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;

/** 影猫又の見た目。影に開く六つの目、二股の尾の黒猫三匹、咥えられた得物の影 */
final class KagenekomataFx {
    private static final FxRamp KIN = FxRamp.stops(0F, 0x0A0608, 0.25F, 0x8A5410, 0.55F, 0xF0B02C, 0.85F, 0xFFE88A, 1F, 0xFFFFF0);
    private static final float OOKISA = 1.05F;
    /** 猫（領域の id）が咥えている物の id。0 で何も無し */
    private static final Map<Integer, Integer> KUWAETA = new HashMap<>();

    private KagenekomataFx() {}

    static void register() {
        FxRegistry.registerEntity("eiton/kagenekomata/neko", (JutsuZone e) -> new Neko(e));
        FxRegistry.register("eiton/kagenekomata/me", KagenekomataFx::me);
        FxRegistry.register("eiton/kagenekomata/kaku", KagenekomataFx::kaku);
        FxRegistry.register("eiton/kagenekomata/kuwaeru", c -> {
            int id = c.raw.entityId(), item = (int) c.param(0, 0);
            if (item == 0) KUWAETA.remove(id);
            else KUWAETA.put(id, item);
            Kage.shizuku(c, c.pos, new Vec3(0, 1, 0), 70, 0.16F, 5);
        });
    }

    private static float yaw(Vec3 f) {
        return (float) Mth.atan2(f.x, f.z) * Mth.RAD_TO_DEG;
    }

    /** 影が足もとに広がり、金の目が三対、ずれて開いて一度まばたく */
    private static void me(FxContext c) {
        Vec3 f = c.dir, r = new Vec3(-f.z, 0, f.x), at = c.pos;
        FxStyle ike = FxStyle.sprite("ink_blot").ramp(Kage.SUMI).glow(0).lit(0), me = FxStyle.sprite("neko_me").ramp(KIN).glow(0.55F).bloom(0.5F).lit(0).soft(0);
        int life = ME + 26;
        c.draw(life, (d, t, age) -> {
            float k = CoreCurve.back(age / 5) * (1 - CoreCurve.smooth((age - life + 9) / 9));
            d.decal(ike, at.add(f.scale(0.9)), 3.4F * k, 0.6F, 1.6F);
            for (int i = 0; i < 3; i++) {
                float q = age - 1.5F - i * 1.6F, deru = ME + i * 3;
                float aki = CoreCurve.back(q / 2.5F) * (1 - 0.92F * Mth.sin(Mth.PI * CoreCurve.clamp((q - 4.2F) / 2.4F))) * (1 - CoreCurve.smooth((age - deru) / 3));
                if (q < 0 || aki < 0.03F) continue;
                Vec3 p = at.add(r.scale((i - 1) * 1.55)).add(f.scale(i == 1 ? 1.75 : 1.05));
                for (int s = -1; s <= 1; s += 2) d.decal(me, p.add(r.scale(s * 0.27)), new Vec3(0, 1, 0), 0.25F, 0.21F * aki, yaw(f) + 180, 1.2F);
            }
        });
    }

    /** 顔を引っ掻く三本の筋 */
    private static void kaku(FxContext c) {
        int n = (int) c.param(0, 0);
        FxStyle tsume = FxStyle.sprite("shadow_claw").ramp(Kage.HA).heat(1.05F).glow(0.35F).bloom(0.35F).lit(0).soft(0).bias(0.5F);
        Vec3 p = c.pos.add(c.dir.scale(0.32 * c.scale));
        c.draw(7, (d, t, age) -> d.billboard(tsume.frameAt(t).erode(CoreCurve.smooth((t - 0.45F) / 0.55F)), p, (0.62F + 0.1F * CoreCurve.out(t)) * c.scale, n % 2 == 0 ? 28 : -118));
        c.emit(FxStyle.spark()).ramp(Kage.HA).glow(1).bloom(0.7F).at(p).sphere(0.1F, 1).speed(0.10F, 0.28F).drag(0.9F).life(4, 9).size(0.015F, 0.035F).sizeCurve(Curve.SHRINK).streak(1.4F).burst(5);
        Kage.shizuku(c, p, c.dir.add(0, 0.3, 0), 50, 0.15F, 4);
    }

    private static final class Neko extends BodyFx<JutsuZone> {
        private final Ayakashi neko = new Ayakashi("jutsu/kage_nekomata");
        private final FxStyle hikari = FxStyle.glow().ramp(KIN).glow(1).bloom(0.6F).soft(0), ike = FxStyle.sprite("ink_blot").ramp(Kage.SUMI).glow(0).lit(0), ashi = FxStyle.sprite("neko_ashi").ramp(Kage.SUMI).glow(0).lit(0.2F);
        private int you = -1, ato = -1;
        private String clip = "";
        private Vec3 dir, dirO, fumi;
        private int hidari = 1;
        private float pitch, pitchO;
        private int mono;
        @Nullable private FxCapture katachi;

        Neko(JutsuZone e) {
            super(e);
            Vec3 v = e.velocity().multiply(1, 0, 1);
            dir = dirO = v.lengthSqr() < 1e-10 ? new Vec3(0, 0, 1) : v.normalize();
            fumi = e.position();
            neko.tsuki = new Vec3(0.3, 1, 0.2);
            neko.fuchi = 0x8E74E8;
            Kage.mizu(c, e.position(), 1.0F, 0, 24);
            LoopSound.follow(e, "eiton.kagenekomata.nodo", 0.8F, () -> !e.ending() && you >= KUTSUROGU).fade(12, 8);
        }

        private int ima() {
            return (int) e.fxParam() & 7;
        }

        @Nullable
        private Entity aite() {
            return ima() == KAKU ? c.level.getEntity((int) e.fxParam() >> 3) : null;
        }

        private void odoru(String k, float speed) {
            if (k.equals(clip)) return;
            clip = k;
            neko.play("kage_nekomata/" + k, speed);
        }

        @Override
        protected void update() {
            you = ima();
            if (e.ending() && ato < 0) {
                ato = age;
                Vec3 p = e.position();
                Kage.mizu(c, new Vec3(p.x, Kage.takasa(c.level, p, p.y), p.z), 1.0F, 0, 22);
                KUWAETA.remove(e.getId());
            }
            Vec3 v = e.velocity(), flat = v.multiply(1, 0, 1);
            double sp = flat.length();
            switch (you) {
                case OKIRU -> odoru("okiru", 1.05F);
                case HASHIRU -> odoru("hashiru", 1.1F);
                case TOBU -> odoru("tobu", 1.0F);
                case KAKU -> odoru("kaku", 1F);
                case HAKOBU -> odoru(sp > 0.42 ? "hashiru" : "hakobu", sp > 0.42 ? 1.1F : 1.25F);
                case KUTSUROGU -> odoru("kutsurogu", 1F);
                default -> odoru("arau", 1F);
            }
            dirO = dir;
            pitchO = pitch;
            Entity t = aite();
            if (t instanceof LivingEntity l) dir = dir.lerp(Vec3.directionFromRotation(0, l.yBodyRot), 0.6).normalize();
            else if (flat.lengthSqr() > 1e-10) dir = dir.lerp(flat.normalize(), you == OKIRU ? 1 : 0.5).normalize();
            float up = sp > 0.08 && you != TOBU ? (float) Mth.atan2(v.y, sp + 0.1) * Mth.RAD_TO_DEG : 0;
            pitch += (Mth.clamp(up, -60, 78) - pitch) * 0.45F;
            if (e.ending()) return;
            // 墨の足跡
            Vec3 at = e.position();
            if ((you == HASHIRU || you == HAKOBU) && at.distanceTo(fumi) > (sp > 0.42 ? 0.8 : 0.45)) {
                fumi = at;
                hidari = -hidari;
                Vec3 p = at.add(new Vec3(-dir.z, 0, dir.x).scale(0.14 * hidari));
                c.decal(ashi, new Vec3(p.x, Kage.takasa(c.level, p, p.y), p.z), 0.17F, yaw(dir) + 180, 44);
            }
            if (sp > 0.3 && age % 2 == 0) c.emit("shadow_wisp").ramp(Kage.SUMI).glow(0).lit(0).at(at.add(dir.scale(-0.7)).add(0, 0.7, 0)).sphere(0.15F, 1).speed(0.01F, 0.04F).inherit(v.scale(0.35)).life(6, 12).size(0.25F, 0.5F).playSpeed().erode(Curve.of(0, 0.1F, 0.5F, 0.3F, 1, 1)).burst(1);
        }

        @Override
        public void render(FxDraw d, float partial) {
            float t = age + partial, end = e.ending() ? e.fade(partial) : 0, deru = CoreCurve.out(t / 9);
            float fukasa = 1 - deru * (1 - CoreCurve.in(end));
            Vec3 at = e.at(partial), f = dirO.lerp(dir, partial).normalize();
            Entity a = aite();
            if (a instanceof LivingEntity l && !a.isRemoved()) at = a.getPosition(partial).add(0, a.getBbHeight() * 0.80 - 0.20, 0).subtract(Vec3.directionFromRotation(0, Mth.rotLerp(partial, l.yBodyRotO, l.yBodyRot)).scale(a.getBbWidth() * 0.45));
            else if (you != TOBU) {
                double y = Kage.takasa(c.level, at, at.y);
                if (Math.abs(y - at.y) < 0.5) at = new Vec3(at.x, y, at.z);
                d.decal(ike, at, 0.62F * (1 - fukasa), yaw(f) * 0.02F, 0.6F);
            }
            if (!Ayakashi.mieru(at, 1.6)) return;
            // 影から出る時と帰る時は、背が縮んで黒い面へ溶ける
            neko.kake = Mth.clamp((fukasa - 0.55F) * 1.6F, 0, 1);
            neko.sumi = Mth.clamp(fukasa * 1.6F, 0, 1);
            d.at(at.add(0, -0.95 * OOKISA * fukasa, 0)).face(f).push();
            d.rotX(-Mth.lerp(partial, pitchO, pitch));
            neko.draw(d, OOKISA);
            d.pop();
            if (fukasa < 0.4F && you < KUTSUROGU) for (int s = 0; s < 2; s++) {
                Vec3 m = neko.at(s == 0 ? "me_r" : "me_l");
                if (m != null) d.billboard(hikari.alpha(0.5F), m.add(f.scale(0.06)), 0.13F, 0);
            }
            mono(d, f);
        }

        /** 咥えた物。色を失った影の形で */
        private void mono(FxDraw d, Vec3 f) {
            int id = KUWAETA.getOrDefault(e.getId(), 0);
            if (id != mono) {
                mono = id;
                katachi = null;
                ItemStack s = new ItemStack(Item.byId(id));
                if (id != 0 && !s.isEmpty()) {
                    katachi = new FxCapture().model((ps, buf) -> Minecraft.getInstance().getItemRenderer().renderStatic(s, ItemDisplayContext.NONE, LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY, ps, buf, c.level, 0));
                    katachi.texture = InventoryMenu.BLOCK_ATLAS;
                }
            }
            Vec3 m = katachi == null || katachi.isEmpty() ? null : neko.at("jaw");
            if (m == null) return;
            d.at(m.add(f.scale(0.20)).add(0, -0.02, 0)).face(f).rotZ(45).push();
            d.scale(0.85F);
            d.captured(FxStyle.ghost(katachi.texture).ramp(Kage.HA).heat(0.62F).glow(0.05F).bloom(0.1F).lit(0).soft(0).solid(true), katachi);
            d.pop();
        }
    }
}
