package dev.kiso.ninkai.client.jutsu.doton;

import dev.kiso.ninkai.client.fx.Curve;
import dev.kiso.ninkai.client.fx.FxAnchor;
import dev.kiso.ninkai.client.fx.FxContext;
import dev.kiso.ninkai.client.fx.FxDraw;
import dev.kiso.ninkai.client.fx.FxGround;
import dev.kiso.ninkai.client.fx.FxPath;
import dev.kiso.ninkai.client.fx.FxRamp;
import dev.kiso.ninkai.client.fx.FxRegistry;
import dev.kiso.ninkai.client.fx.FxScreen;
import dev.kiso.ninkai.client.fx.FxStyle;
import dev.kiso.ninkai.client.jutsu.BodyFx;
import dev.kiso.ninkai.client.jutsu.CoreCurve;
import dev.kiso.ninkai.combat.entity.JutsuProjectile;
import dev.kiso.ninkai.jutsu.pack.doton.Ishitsubute;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

/**
 * 土遁・石礫の見た目。
 * 題: 川原の丸石。大小6つの角の取れた石が、掌のまわりに虹の弧を描いて浮く。
 * 流れ: 足元が割れて石が跳ね上がる(4) → 弧に並んで砂をこぼしながら回る → 引いて弾かれ、1つずつ土煙の尾を引いて飛ぶ → 跳ねて転がり、砂に還る。
 * 見せ場: 三人称は弧の石が欠けていくたび土の尾が伸びる瞬間。一人称は石の弧が的を縁取る1枚。
 */
final class IshitsubuteFx {
    private static final Vec3 UP = new Vec3(0, 1, 0);

    private IshitsubuteFx() {}

    static void register() {
        FxRegistry.registerEntity("doton/ishitsubute/stone", (JutsuProjectile e) -> new Stone(e));
        FxRegistry.register("doton/ishitsubute/rise", IshitsubuteFx::rise);
        FxRegistry.register("doton/ishitsubute/flick", IshitsubuteFx::flick);
        FxRegistry.register("doton/ishitsubute/tap", IshitsubuteFx::tap);
        FxRegistry.register("doton/ishitsubute/hit", IshitsubuteFx::hit);
    }

    private static RockMesh mesh(int i) {
        return RockMesh.of("tsubute_" + (1 + Math.floorMod(i, 3)));
    }

    /** 石は術者の足元から掘り出した物なので、どこへ飛んでも術者の地面の石のまま */
    private static BlockState stone(FxContext c) {
        return IwayariFx.stone(c, c.entity() == null ? c.pos : c.entity().position());
    }

    /** 欠けらの色。少し明るくして空や草に沈まないようにする */
    private static FxRamp chip(FxContext c, BlockState s) {
        return FxRamp.from(s.getMapColor(c.level, BlockPos.containing(c.pos)).col);
    }

    // ------------------------------------------------------------ 地面から跳ね上がって弧に並ぶ

    private static void rise(FxContext c) {
        Entity who = c.entity();
        if (who == null) return;
        BlockState stone = stone(c);
        FxStyle skin = RockMesh.skin(stone, c.pos), soil = RockMesh.skin(RockMesh.soil(c, c.pos), c.pos);
        FxRamp dust = c.dustRamp(c.pos), chip = chip(c, stone);
        FxGround g = c.ground(3);
        Vec3 f0 = c.dir.normalize();
        int seed = c.raw.seed(), n = Ishitsubute.STONES;
        boolean fp = FxAnchor.firstPerson(who);
        Vec3[] from = new Vec3[n];
        for (int i = 0; i < n; i++) {
            Vec3 s = Ishitsubute.slot(Vec3.ZERO, f0, i);
            Vec3 at = c.pos.add(s.x * 0.86, 0, s.z * 0.86).add(f0.scale(i == n - 1 ? 0.35 : 0.0));
            from[i] = new Vec3(at.x, g.height(at.x, at.z), at.z);
        }
        c.draw(Ishitsubute.shotAt(n - 1) + 1, (d, t, age) -> {
            Vec3 feet = who.getPosition(d.partial());
            float yaw = who.getViewYRot(d.partial()) * Mth.DEG_TO_RAD;
            Vec3 f = new Vec3(-Mth.sin(yaw), 0, Mth.cos(yaw));
            for (int i = 0; i < n; i++) {
                float shot = Ishitsubute.shotAt(i), a = age - 0.35F * i * 0.6F;
                if (age >= shot + 0.6F || a <= 0) continue;
                // 勢いよく飛び出して行き過ぎ、ふわりと戻る。撃つ直前に半歩だけ引く
                float k = CoreCurve.back(a / 4.6F), settle = CoreCurve.smooth(a / 4F), pull = CoreCurve.smooth((age - shot + 2) / 1.6F);
                Vec3 to = Ishitsubute.slot(feet, f, i).add(0, 0.045 * Mth.sin(age * 0.55F + i * 1.7F) * settle, 0).subtract(f.scale(0.26 * pull));
                Vec3 p = new Vec3(Mth.lerp(settle, from[i].x, to.x), Mth.lerp(k, from[i].y - 0.2, to.y), Mth.lerp(settle, from[i].z, to.z));
                float h = RockMesh.hash(seed + i * 7), spin = age * (26 - 18 * settle) * (i % 2 == 0 ? 1 : -1);
                d.at(p).rotY(h * 360 + spin).rotX(20 + spin * 0.6F).scale(Ishitsubute.size(i) * (0.55F + 0.45F * CoreCurve.out(a / 2)));
                mesh(i).draw(d, skin);
            }
            // 石が抜けた穴のふちで、土の板がめくれて戻る
            float lift = CoreCurve.back(age / 3F) * (1 - CoreCurve.in((age - 10) / 7F));
            if (lift > 0.02F) for (int i = 0; i < n; i++) for (int q = 0; q < 3; q++) {
                float a = (q * 2.1F + RockMesh.hash(seed + i * 5 + q) * 1.2F) * Mth.RAD_TO_DEG, z = Ishitsubute.size(i);
                d.at(from[i].subtract(0, 0.06, 0)).rotY(a).move(0, 0, z * 0.62F).rotX(58 - 20 * lift).scale(z * 0.55F, z * 0.62F * lift, z * 0.55F);
                RockMesh.of("ita_" + (1 + (i + q) % 3)).draw(d, soil);
            }
        });
        FxStyle crack = FxStyle.sprite("rock_crack_2").ramp(FxRamp.INK).glow(0).bloom(0).lit(1).alpha(0.8F).frame(11.9F);
        for (int i = 0; i < n; i++) {
            Vec3 at = from[i];
            float z = Ishitsubute.size(i);
            c.decal(crack, at, z * 1.7F, c.rand(0, 360), 60);
            c.emit("smoke_poof_b").ramp(dust).matte().soft(0.3F).at(at.add(0, 0.1, 0)).ring(z * 0.3F, 0.1F).upward(26).speed(0.05F, 0.17F).drag(0.82F).life(9, 18).size(z * 0.42F, z * 0.85F).rotation(-40, 40).burst(fp ? 1 : 2);
            c.emit("rock_pebble").ramp(chip).matte().at(at.add(0, 0.1, 0)).ring(z * 0.4F, 0.2F).upward(26).speed(0.12F, 0.30F).gravity(0.04F).drag(0.98F).bounce(0.4F).life(14, 28).size(0.025F, 0.065F).playSpeed().randomStart().burst(4);
            c.debris(at.add(0, 0.12, 0), UP, 0.5F, 0.15F, 1, 0.09F);
        }
        // 踏み込みの土の輪
        FxStyle wave = FxStyle.tile("smoke", "noise").uvA(6, 1).uvB(4, 1).scrollA(0, -0.02F).ramp(dust).matte().edge(0, 0.48F).edgeSoft(0.2F).soft(0.3F);
        c.draw(10, (d, t, age) -> {
            float k = 0.35F + 1.35F * CoreCurve.out(t);
            d.groundRing(wave.erode(0.1F + 0.9F * t).alpha(0.85F), c.pos, k * 0.62F, k, 0.24F * (1 - t) + 0.04F, g);
        });
        // 浮いた石からこぼれる砂
        c.every(Ishitsubute.shotAt(n - 1), age -> {
            if (age < 3 || !who.isAlive()) return;
            float yaw = who.getYRot() * Mth.DEG_TO_RAD;
            Vec3 f = new Vec3(-Mth.sin(yaw), 0, Mth.cos(yaw));
            int i = age * 5 % n;
            if (age < Ishitsubute.shotAt(i)) c.emit("sand_grain").ramp(dust).matte().at(Ishitsubute.slot(who.position(), f, i).add(0, -Ishitsubute.size(i) * 0.3, 0)).sphere(0.08F).speed(0, 0.02F).gravity(0.02F).life(10, 18).size(0.02F, 0.045F).burst(2);
        });
    }

    // ------------------------------------------------------------ 弾いた瞬間

    private static void flick(FxContext c) {
        Vec3 f = c.dir.normalize();
        float s = c.scale;
        boolean fp = c.entity() != null && FxAnchor.firstPerson(c.entity());
        FxRamp dust = c.dustRamp(c.entity() == null ? c.pos : c.entity().position());
        // 石の通った跡に残る土の筋。手元から千切れていく
        FxStyle streak = FxStyle.tile("smoke", "noise").uvA(2.2F, 0.7F).uvB(1.3F, 0.6F).scrollA(-0.02F, 0).ramp(dust).matte().calm(0.6F).edge(0.16F, 0.46F).edgeSoft(0.28F).soft(0.2F);
        FxPath way = new FxPath();
        float long_ = s > 0.5F ? 5.4F : 4.4F, off = fp ? 1.6F : 0.1F, wob = c.rand(0, 6);
        c.draw(13, (d, t, age) -> {
            way.clear();
            float head = Math.min(long_, off + 1.7F * (age + 0.4F));
            for (int k = 0; k <= 8; k++) {
                float u = k / 8F, l = Mth.lerp(u, off, head), z = s * (fp ? 0.42F : 0.62F) * (0.35F + 0.65F * Mth.sin(3.0F * u + 0.14F)) * (1 + 0.9F * t);
                way.add(c.pos.x + f.x * l, c.pos.y + f.y * l + 0.05F * t * Mth.sin(u * 7 + wob) - 0.0005 * l * l, c.pos.z + f.z * l, z, 1 - 0.4F * u);
            }
            d.ribbon(streak.erode(0.12F + 0.88F * CoreCurve.smooth((t - 0.15F) / 0.85F)).alpha(fp ? 0.6F : 0.92F), way);
        });
        // 弾いた後ろへ、つぶれた土の輪がひとつ抜ける
        FxStyle ring = FxStyle.tile("smoke", "noise").uvA(3, 1).uvB(2, 1).scrollA(0.02F, 0).ramp(dust).matte().calm(0.6F).edge(0, 0.45F).edgeSoft(0.2F).soft(0);
        if (!fp || s > 0.5F) c.draw(fp ? 5 : 7, (d, t, age) -> {
            float r = s * (0.45F + (fp ? 0.5F : 1.15F) * CoreCurve.out(t));
            d.at(c.pos.add(f.scale(fp ? 0.5 + 0.8 * t : -0.1 - 0.25 * t))).standOn(f).wave(ring.erode(0.1F + 0.9F * t).alpha(fp ? 0.45F : 0.9F), r, r * (fp ? 0.25F : 0.5F), s * 0.25F);
        });
        c.emit("smoke_poof_small").ramp(dust).matte().at(c.pos).sphere(s * 0.2F).dir(f.scale(-1), 34).speed(0.03F, 0.10F).drag(0.84F).life(7, 13).size(s * 0.30F, s * 0.62F).rotation(-40, 40).burst(fp ? 0 : 3);
        if (s > 0.5F && c.mine()) FxScreen.shake(0.16F, 4);
    }

    // ------------------------------------------------------------ 飛ぶ石

    private static final class Stone extends BodyFx<JutsuProjectile> {
        private static final int KEEP = 8;
        private final int i = Math.round(e.fxParam());
        private final RockMesh mesh = mesh(i);
        private final FxStyle skin = RockMesh.skin(stone(c), e.position());
        private final FxRamp dust = c.dustRamp(c.entity() == null ? e.position() : c.entity().position());
        private final FxStyle tail = FxStyle.tile("smoke", "noise").uvA(1.4F, 0.8F).uvB(0.9F, 0.7F).scrollA(-0.06F, 0).ramp(dust).matte().calm(0.62F).edge(0.30F, 0.42F).edgeSoft(0.25F).soft(0);
        private final FxStyle line = FxStyle.strip().ramp(FxRamp.stops(0F, 0x4A3A2A, 0.4F, 0xB59A74, 0.75F, 0xF1E2C4, 1F, 0xFFFBF0)).heat(0.85F).glow(0.15F).bloom(0).soft(0);
        private final Vec3[] past = new Vec3[KEEP];
        private final FxPath path = new FxPath();
        private int count;

        Stone(JutsuProjectile e) {
            super(e);
        }

        @Override
        protected void update() {
            System.arraycopy(past, 0, past, 1, KEEP - 1);
            past[0] = e.position();
            count = Math.min(KEEP, count + 1);
            float s = e.fxScale();
            if (age > 0) c.emit("smoke_poof_small").ramp(dust).matte().at(e.position()).sphere(s * 0.15F).speed(0, 0.03F).inherit(e.velocity().scale(0.10)).drag(0.86F).life(10, 20).size(s * 0.42F, s * 0.95F).sizeCurve(Curve.of(0, 0.5F, 0.3F, 1, 1, 1.2F))
                .erode(Curve.of(0, 0.1F, 1, 1)).rotation(-40, 40).burst(1);
        }

        @Override
        public void render(FxDraw d, float partial) {
            Vec3 at = e.at(partial), v = e.velocity();
            float s = e.fxScale(), t = Math.max(0, age - 1 + partial);
            path.clear();
            for (int k = count - 1; k >= 1; k--) path.add(past[k].x, past[k].y, past[k].z, s * 0.85F * (float) Math.pow(1 - k / (float) KEEP, 0.8), 1 - k / (float) KEEP);
            path.add(at.x, at.y, at.z, s * 0.34F, 1);
            if (path.size() > 1) d.ribbon(tail.alpha(0.8F), path);
            // 石の縁から流れる細い速度の筋
            if (v.lengthSqr() > 0.2 && t > 0.3F) {
                Vec3 f = v.normalize(), r = new Vec3(-f.z, 0, f.x).normalize(), u = r.cross(f);
                for (int k = 0; k < 3; k++) {
                    float a = k * 2.1F + i + t * 0.25F;
                    Vec3 o = at.add(r.scale(Mth.cos(a) * s * 0.46)).add(u.scale(Mth.sin(a) * s * 0.40));
                    path.clear();
                    path.add(o.x - f.x * (1.1 + 0.4 * k), o.y - f.y * (1.1 + 0.4 * k), o.z - f.z * (1.1 + 0.4 * k), 0.004F, 0.2F);
                    path.add(o.x - f.x * 0.4, o.y - f.y * 0.4, o.z - f.z * 0.4, 0.022F, 0.9F);
                    path.add(o.x, o.y, o.z, 0.008F, 1);
                    d.ribbon(line, path);
                }
            }
            d.at(at);
            if (v.lengthSqr() > 1e-4) d.face(v);
            d.rotX(t * (s > 0.5F ? 38 : 58)).rotZ(20 + i * 50).scale(s);
            mesh.draw(d, skin);
        }
    }

    // ------------------------------------------------------------ 跳ねる・当たる・転がる

    private static void tap(FxContext c) {
        Vec3 n = c.dir.normalize();
        float s = c.scale;
        FxRamp dust = c.dustRamp(c.pos);
        FxStyle crack = FxStyle.sprite("rock_crack_" + (1 + c.random.nextInt(3))).ramp(FxRamp.INK).glow(0).bloom(0).lit(1).alpha(0.8F).frame(11.9F);
        c.decal(crack, c.pos, n, s * 1.3F, c.rand(0, 360), 50);
        c.emit("smoke_poof_b").ramp(dust).matte().soft(0.2F).at(c.pos.add(n.scale(0.08))).sphere(0.06F).dir(n, 55).speed(0.04F, 0.14F).drag(0.82F).life(9, 17).size(s * 0.45F, s * 0.95F).rotation(-40, 40).burst(3);
        c.debris(c.pos.add(n.scale(0.1)), n, 0.8F, 0.15F, 2, 0.08F);
    }

    private static void hit(FxContext c) {
        int i = Math.round(c.param(0, 0)), seed = c.raw.seed();
        float s = c.scale;
        boolean big = s > 0.5F;
        BlockState stone = stone(c);
        FxStyle skin = RockMesh.skin(stone, c.pos);
        FxRamp dust = c.dustRamp(c.entity() == null ? c.pos : c.entity().position()), chip = chip(c, stone);
        Vec3 f = c.dir.lengthSqr() < 1e-6 ? UP.scale(-1) : c.dir.normalize(), back = f.scale(-1);
        // 当たりの一瞬: 石の粉が星形に弾ける
        FxStyle star = FxStyle.tile("smoke", "noise").uvA(1, 0.7F).uvB(0.8F, 0.5F).ramp(FxRamp.stops(0F, 0x5A4630, 0.35F, 0xA88A62, 0.65F, 0xE4CFA4, 1F, 0xFFF9E8)).calm(0.7F).matte().glow(0.1F).soft(0);
        int rays = big ? 9 : 6;
        float turn = c.rand(0, 360);
        c.draw(big ? 9 : 6, (d, t, age) -> {
            float open = CoreCurve.out(age / 2.2F);
            d.at(c.pos).standOn(back).rotY(turn);
            for (int k = 0; k < rays; k++) {
                float l = s * (1.6F + 1.3F * RockMesh.hash(seed + k)) * open;
                d.push().rotY(k * 360F / rays + 14 * RockMesh.hash(seed + k + 40)).move(0, 0, s * 0.3F * open).petal(star.heat(1.15F - 0.5F * t), l, l * 0.17F, 26, -10, 0.2F, 0.3F, CoreCurve.smooth((t - 0.2F) / 0.8F)).pop();
            }
        });
        c.emit("smoke_poof_b").ramp(dust).matte().soft(0.3F).at(c.pos).sphere(s * 0.3F).dir(back, 80).speed(0.04F, 0.16F).drag(0.84F).life(11, 22).size(s * 0.62F, s * 1.45F).rotation(-40, 40).erode(Curve.of(0, 0, 0.5F, 0.15F, 1, 1)).burst(big ? 7 : 3);
        c.emit("rock_pebble").ramp(chip).matte().at(c.pos).sphere(s * 0.25F).dir(back, 70).speed(0.12F, 0.34F).gravity(0.045F).drag(0.98F).bounce(0.45F).life(18, 34).size(0.03F, 0.075F).playSpeed().randomStart().burst(big ? 14 : 8);
        if (big) {
            FxGround g = c.ground(4);
            c.draw(8, (d, t, age) -> d.warpRing(c.pos, 2.2F, t, 0.22F, 0.6F * (1 - t)));
            FxScreen.shake(0.22F, 5, c.pos, 10);
            FxStyle wave = FxStyle.tile("smoke", "noise").uvA(7, 1).uvB(5, 1).ramp(dust).matte().edge(0, 0.48F).edgeSoft(0.2F).soft(0.3F);
            c.draw(11, (d, t, age) -> {
                float k = 0.3F + 1.9F * CoreCurve.out(t);
                d.groundRing(wave.erode(0.1F + 0.9F * t).alpha(0.85F), c.pos, k * 0.62F, k, 0.3F * (1 - t) + 0.05F, g);
            });
        }
        roll(c, skin, mesh(i), s, back, dust);
    }

    /** 石は砕けずに跳ね返り、地面を転がって止まり、砂に還る */
    private static void roll(FxContext c, FxStyle skin, RockMesh mesh, float s, Vec3 back, FxRamp dust) {
        FxGround g = c.ground(5);
        double[] q = {c.pos.x, c.pos.y, c.pos.z, c.pos.x, c.pos.y, c.pos.z, back.x * 0.11 + c.rand(-0.07F, 0.07F), 0.20 + c.rand(0, 0.08F), back.z * 0.11 + c.rand(-0.07F, 0.07F)};
        float[] turn = {0, 0};
        int stay = 34 + c.random.nextInt(14);
        c.every(stay + 8, age -> {
            q[0] = q[3];
            q[1] = q[4];
            q[2] = q[5];
            turn[0] = turn[1];
            double sp = Math.sqrt(q[6] * q[6] + q[8] * q[8]);
            turn[1] += (float) (sp / s * 115);
            q[3] += q[6];
            q[4] += q[7];
            q[5] += q[8];
            q[7] -= 0.045;
            double floor = g.height(q[3], q[5]) + s * 0.30;
            if (q[4] <= floor) {
                q[4] = floor;
                if (q[7] < -0.12) c.emit("smoke_poof_small").ramp(dust).matte().soft(0.2F).at(new Vec3(q[3], floor - s * 0.25, q[5])).ring(s * 0.3F, 0.1F).outward().speed(0.02F, 0.07F).drag(0.85F).life(8, 14).size(s * 0.3F, s * 0.6F).burst(2);
                q[7] = q[7] < -0.12 ? -q[7] * 0.42 : 0;
                q[6] *= 0.80;
                q[8] *= 0.80;
            }
            if (age == stay) c.emit("sand_grain").ramp(dust).matte().at(new Vec3(q[3], q[4], q[5])).sphere(s * 0.35F).speed(0.01F, 0.05F).gravity(0.02F).life(12, 22).size(0.025F, 0.06F).burst(12);
            if (age == stay + 1) c.emit("smoke_poof_small").ramp(dust).matte().soft(0.3F).at(new Vec3(q[3], q[4] - s * 0.2, q[5])).sphere(s * 0.2F).upward(60).speed(0.01F, 0.04F).drag(0.88F).life(12, 20).size(s * 0.4F, s * 0.7F).burst(2);
        });
        float yaw = (float) Math.toDegrees(Math.atan2(q[6], q[8]));
        c.draw(stay + 8, (d, t, age) -> {
            float p = d.partial(), gone = CoreCurve.in((age - stay) / 8F);
            d.at(Mth.lerp(p, q[0], q[3]), Mth.lerp(p, q[1], q[4]) - s * 0.5 * gone, Mth.lerp(p, q[2], q[5])).rotY(yaw).rotX(Mth.lerp(p, turn[0], turn[1])).scale(s * (1 - 0.35F * gone));
            mesh.draw(d, skin);
        });
    }
}
