package dev.kiso.ninkai.client.jutsu.hiden.hiryuu;

import dev.kiso.ninkai.client.camera.CutList;
import dev.kiso.ninkai.client.fx.Curve;
import dev.kiso.ninkai.client.fx.FxContext;
import dev.kiso.ninkai.client.fx.FxModel;
import dev.kiso.ninkai.client.fx.FxRamp;
import dev.kiso.ninkai.client.fx.FxRegistry;
import dev.kiso.ninkai.client.fx.FxScreen;
import dev.kiso.ninkai.client.fx.FxStyle;
import dev.kiso.ninkai.client.fx.stage.Bakuen;
import dev.kiso.ninkai.client.fx.stage.BrushTrail;
import dev.kiso.ninkai.client.fx.stage.Kage;
import dev.kiso.ninkai.client.fx.stage.Stage;
import dev.kiso.ninkai.client.jutsu.CoreCurve;
import dev.kiso.ninkai.jutsu.JutsuRank;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

import static dev.kiso.ninkai.jutsu.hiden.hiryuu.TentouYari.*;

/** 天投: 緋の星になって昇り、落ち、火柱になる槍 */
final class TentouFx {
    private static final Kage AKA = Kage.of(0xC8281A, 0x14040A, 0xFFE9B0, 1).flip(1);

    private TentouFx() {}

    static void register() {
        FxRegistry.register("hiden/tentou_yari/call", TentouFx::call);
        FxRegistry.register("hiden/tentou_yari/pillar", TentouFx::pillar);
    }

    private static void call(FxContext c) {
        Entity e = c.entity();
        if (e == null) return;
        HiryuusouFx.leave(e, THROW, BACK);
        Vec3 at = c.target, me = c.pos, over = me.lerp(at, 0.5), way = at.subtract(me).multiply(1, 0, 1);
        double up = TenshouFx.room(c, me.add(0, 2, 0), new Vec3(0, 1, 0), 26);
        Vec3 top = new Vec3(over.x, me.y + 2 + up * 0.95, over.z);
        FxModel spear = new FxModel("item/hiryuusou");
        BrushTrail red = HiryuusouFx.hi(12), gold = HiryuusouFx.kin(9);
        FxStyle halo = FxStyle.glow().ramp(HiryuusouFx.HONO).heat(0.9F).bloom(0.9F).soft(0), star = FxStyle.flare().ramp(HiryuusouFx.KIN).glow(1).bloom(1.2F).soft(0), mark = FxStyle.brushRing(0.86F, 0.10F).ramp(HiryuusouFx.HONO).glow(0.5F).bloom(0.7F);
        Vec3[] hand = new Vec3[1];
        c.draw(BACK + 8, (d, t, age) -> {
            if (age < THROW) {
                Vec3 p = HiryuusouFx.spot(e, "kubi");
                if (p != null) hand[0] = p;
                return;
            }
            Vec3 from = hand[0] == null ? me.add(0, 2.4, 0) : hand[0], p, dir;
            float heat;
            if (age < FALL) {
                // 昇る: 速く離れて、天で細くなる
                float u = CoreCurve.out((age - THROW) / (FALL - THROW));
                p = from.lerp(top, u);
                // 天でくるりと返り、穂先を的へ向ける
                float turn = CoreCurve.smooth((age - THROW - 3) / (FALL - THROW - 3));
                Vec3 rise = top.subtract(from).normalize(), plunge = at.subtract(top).normalize(), out = way.lengthSqr() < 1 ? c.dir : way.normalize();
                double a0 = Math.atan2(rise.y, rise.dot(out)), a1 = Math.atan2(plunge.y, plunge.dot(out)), a = a0 + (a1 + Math.PI * 4 - a0) * turn;
                if (a1 + Math.PI * 4 - a0 > Math.PI * 4) a = a0 + (a1 + Math.PI * 2 - a0) * turn;
                dir = out.scale(Math.cos(a)).add(0, Math.sin(a), 0);
                heat = 0.4F + 0.6F * u;
            } else if (age < LAND) {
                float u = (age - FALL) / (LAND - FALL);
                Vec3 in = at.subtract(top).normalize();
                p = top.lerp(at.subtract(in.scale(1.6)), u * u * (0.4 + 0.6 * u));
                dir = in;
                heat = 1;
            } else if (age < LEAVE) {
                Vec3 in = at.subtract(top).normalize();
                p = at.subtract(in.scale(1.6));
                dir = in.add(0.05 * Mth.sin(age * 2.4F) * Math.exp(-(age - LAND) * 0.35), 0, 0);
                heat = 1 - 0.6F * CoreCurve.smooth((age - LAND) / 11);
            } else if (age < BACK) {
                // 火の尾を引いて、弧を描いて手へ
                float u = CoreCurve.smooth((age - LEAVE) / (BACK - LEAVE));
                Vec3 home = e.getPosition(d.partial()).add(0, 1.1, 0), side = new Vec3(-way.z, 0, way.x).normalize();
                p = at.add(0, 1.4, 0).lerp(home, u).add(0, Mth.sin(u * Mth.PI) * (2 + way.length() * 0.14), 0).add(side.scale(Mth.sin(u * Mth.PI) * 1.4));
                dir = home.subtract(at).multiply(1, 0, 1).normalize().scale(-1).yRot(age * 0.9F);
                heat = 0.5F * (1 - u);
            } else {
                red.lift();
                gold.lift();
                red.draw(d);
                gold.draw(d);
                return;
            }
            // 落ちる所が敵にも見える印
            if (age < LAND) {
                float m = CoreCurve.smooth((age - THROW) / 6), k = CoreCurve.clamp((age - FALL) / (LAND - FALL));
                d.decal(mark.brush(m, 0.1F).heat(0.5F + 0.8F * k).alpha(0.85F), at, 4.6F * (1.15F - 0.15F * m), age * 3, 2.5F);
                d.decal(mark.brush(m, 0.6F).heat(0.5F + 1.0F * k), at, 4.6F * (1 - 0.8F * k), -age * 5, 2.5F);
            }
            boolean fly = age < LAND || age >= LEAVE;
            Vec3 across = dir.cross(d.right().cross(d.up()));
            if (fly && across.lengthSqr() > 1.0E-3) {
                float w = age >= LEAVE ? 0.6F : 1;
                red.add(d.time(), p, across, 0.60F * w);
                gold.add(d.time(), p, across, 0.20F * w);
            } else {
                red.lift();
                gold.lift();
            }
            red.draw(d);
            gold.draw(d);
            HiryuusouFx.spear(d, spear, p, dir, age < LAND ? 1.25F : 1.0F, heat);
            if (age < LAND) {
                float tw = 1 + 0.25F * Mth.sin(age * 2.7F);
                d.billboard(halo.alpha(0.5F * heat), p, 1.9F * tw, 0);
                d.billboard(star.alpha(heat), p.add(dir.scale(1.8)), 2.2F * tw * heat, age * 4);
            }
            d.light(p, 9, 0xFF7A30, 1 + 1.5F * heat);
        });
        c.after(THROW, () -> {
            Vec3 p = hand[0] == null ? me.add(0, 2.4, 0) : hand[0];
            HiryuusouFx.sparks(c, p, new Vec3(0, 1, 0), 18, 1.4F);
            c.emit("dust_kick").ramp(c.dustRamp(me)).matte().at(me.add(0, 0.12, 0)).ring(0.7F, 0.4F).outward().speed(0.08F, 0.2F).drag(0.86F).life(10, 20).size(0.3F, 0.6F).burst(7);
            FxScreen.shake(0.2F, 5, me, 12);
        });
        c.after(BACK, () -> HiryuusouFx.sparks(c, e.position().add(e.getForward().scale(0.5)).add(0, 1.2, 0), new Vec3(0, 1, 0), 10, 0.8F));
        if (c.mine() && e instanceof LivingEntity l) {
            c.after(LAND, () -> Stage.kage(AKA, () -> at.add(0, 2, 0)));
            CutList cut = CutList.of(l, JutsuRank.A);
            int lr = cut.side(at, 7, 1.6, 6, at.add(0, 5, 0));
            // 投げる背と天 → 落ちる的を低く
            cut.cut(THROW + 3).from(cut.me(1.5, 0.5, -2.9)).to(cut.me(1.8, 0.35, -3.3)).look(cut.me(0.1, 1.9, 0.8)).lookTo(cut.me(0.2, 3.4, 2.2)).roll(-3, 2).fov(0.05F, 0.20F);
            // 天: 返る槍と、空に円を描く吹き流し
            Vec3 out = way.lengthSqr() < 1 ? c.dir : way.normalize(), over2 = out.cross(new Vec3(0, 1, 0)).scale(-lr);
            cut.cut(FALL - THROW - 2).from(CutList.at(top.add(over2.scale(4.6)).add(out.scale(-3.2)).add(0, -5.5, 0))).to(CutList.at(top.add(over2.scale(5.4)).add(out.scale(-1.2)).add(0, -3.0, 0))).look(CutList.at(top.add(0, -1.6, 0))).lookTo(CutList.at(top.add(0, -0.3, 0))).roll(-10, 6).fov(0.02F, 0.10F).free();
            // 落ちる槍を天から追い、的で止まる
            cut.cut(LAND - FALL - 1).from(cut.aim(at, lr * 6.3, 0.9, 5.3)).to(cut.aim(at, lr * 6.5, 1.0, 5.5)).look(CutList.at(at.add(0, 8.5, 0))).lookTo(CutList.at(at.add(0, 4.6, 0))).ease(CutList::linear).fov(0.18F, 0.16F).roll(6, 4).free();
            cut.cut(14).from(cut.aim(at, lr * 6.5, 1.0, 5.5)).to(cut.aim(at, lr * 8.0, 1.8, 7.0)).look(CutList.at(at.add(0, 4.6, 0))).lookTo(CutList.at(at.add(0, 4.0, 0))).fov(0.16F, 0.20F).roll(4, 0).free();
            cut.out(9);
            cut.gaze(THROW, 5, () -> top, 0.72F, -2, 0).gaze(FALL, 7, () -> at.add(0, 1.2, 0), 0.9F).gaze(LAND + 10, 10, null, 0);
            cut.play();
        }
    }

    /** 突き立った所から昇る火柱。芯は白金、縁は緋、上へ千切れる */
    private static void pillar(FxContext c) {
        Vec3 at = c.pos;
        FxScreen.shake(0.7F, 12, at, 40);
        Bakuen.saku(c, at.add(0, 0.8, 0), 3.6F, Bakuen.KAEN);
        HirinFx.ring(c, at.add(0, 0.05, 0), 6.5F, 12, 1.2F, 1);
        Stage.shine(() -> at.add(0, 3, 0), 26, 0xFF8A38, 0.8F, 2, 22, 18);
        double up = TenshouFx.room(c, at.add(0, 1, 0), new Vec3(0, 1, 0), 15);
        FxStyle out = FxStyle.tile("flame", "noise").uvA(3, 1.6F).scrollA(0.02F, 0.11F).uvB(5, 2).scrollB(-0.03F, 0.16F).warp(0.5F).ramp(HiryuusouFx.HONO).glow(0.15F).bloom(0.5F).edge(0, 0.24F).edgeSoft(0.16F).soft(0.4F), core = FxStyle.tile("flame", "flow").uvA(2, 1).scrollA(-0.03F, 0.16F).uvB(3, 1).scrollB(0.02F, 0.2F).warp(0.4F).ramp(HiryuusouFx.KIN).glow(0.6F).bloom(1).edge(0, 0.3F).edgeSoft(0.2F).soft(0.3F);
        BrushTrail[] curl = {HiryuusouFx.hi(9), HiryuusouFx.kin(9), HiryuusouFx.hi(9)};
        c.draw(34, (d, t, age) -> {
            float rise = CoreCurve.out(age / 7), gone = CoreCurve.smooth((age - 16) / 17), thin = 1 - 0.55F * CoreCurve.smooth((age - 5) / 24);
            float h = (float) up * rise, wob = 0.07F * Mth.sin(age * 1.3F);
            d.at(at.subtract(0, 0.3, 0)).tornado(out.heat(1.35F - 0.75F * gone).erode(0.06F + 0.94F * gone), 1.9F * thin, (1.15F + wob) * thin, h, 0.35F, 0.7F);
            d.at(at.subtract(0, 0.3, 0)).tornado(core.heat(1.5F - 0.9F * gone).erode(gone), 1.05F * thin, 0.5F * thin, h * 0.9F, 0.25F, 1.1F);
            // 柱に巻きつく筆の筋
            for (int i = 0; i < 3; i++) {
                double y = Math.min(age * (0.62 + 0.1 * i), up), a = age * 0.62 + i * 2.1, r = (2.1 + 0.25 * i) * thin;
                Vec3 p = at.add(Math.cos(a) * r, 0.3 + y, Math.sin(a) * r);
                if (age < 20) curl[i].add(d.time(), p, new Vec3(0, 1, 0), i == 1 ? 0.16F : 0.40F);
                else curl[i].lift();
                curl[i].draw(d);
            }
            d.light(at.add(0, 2 + h * 0.3, 0), 14, 0xFF8A38, 3.2F * (1 - gone));
        });
        c.emit("fire_ember").ramp(HiryuusouFx.HONO).glow(1).bloom(0.9F).at(at.add(0, 1, 0)).ring(1.6F, 1.2F).upward(16).speed(0.12F, 0.5F).gravity(-0.002F).turbulence(0.02F, 0.6F).drag(0.96F).life(22, 56).size(0.05F, 0.18F).sizeCurve(Curve.SHRINK).rotation(0, 360).rate(3.2F, 16);
        c.emit("smoke_trail").ramp(FxRamp.stops(0F, 0x0C0608, 0.5F, 0x2C1412, 0.8F, 0x7A2A18, 1F, 0xE0702C)).glow(0.03F).bloom(0.1F).lit(0.7F).soft(0.8F).at(at.add(0, 1, 0)).ring(2.2F, 0.8F).outward().speed(0.05F, 0.2F).lift(0.09F).drag(0.92F).life(24, 46).size(0.5F, 1.5F).heat(Curve.of(0, 1, 0.3F, 0.55F, 1, 0.2F)).erode(Curve.of(0, 0, 0.4F, 0.2F, 1, 1)).rotation(-40, 40).after(3).burst(12);
        c.debris(at.add(0, 0.3, 0), new Vec3(0, 1, 0), 0.8F, 0.6F, 16, 0.16F);
    }
}
