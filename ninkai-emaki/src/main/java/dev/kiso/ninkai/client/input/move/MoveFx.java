package dev.kiso.ninkai.client.input.move;

import dev.kiso.ninkai.client.anim.AnimDispatch;
import dev.kiso.ninkai.client.fx.Curve;
import dev.kiso.ninkai.client.fx.FxContext;
import dev.kiso.ninkai.client.fx.FxDebris;
import dev.kiso.ninkai.client.fx.FxRamp;
import dev.kiso.ninkai.client.fx.FxRegistry;
import dev.kiso.ninkai.client.fx.FxScreen;
import dev.kiso.ninkai.client.fx.FxStyle;
import dev.kiso.ninkai.fx.FxPayload;
import dev.kiso.ninkai.mobility.MobilityNet.ActionPayload;
import dev.kiso.ninkai.mobility.MoveAction;
import dev.kiso.ninkai.mobility.MoveCues;
import dev.kiso.ninkai.mobility.WallProbe;
import dev.kiso.ninkai.mobility.WaterSurface;
import dev.kiso.ninkai.ninja.MoveState;
import dev.kiso.ninkai.ninja.NinjaStatus;
import dev.kiso.ninkai.sound.NkSounds;
import dev.kiso.ninkai.util.NkId;
import java.util.function.Consumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * 機動の演出。自分の動きは先読みで再生し、同じ動きをサーバーへ申告する。足跡・水紋・壁の土煙のように続くものは、
 * 見えている全プレイヤーの {@link NinjaStatus#move} から各クライアントが自分で出す（通信しない）。
 */
public final class MoveFx {
    private static final FxRamp GHOST = FxRamp.stops(0F, 0x0B0A10, 0.55F, 0x23202B, 0.85F, 0x5A5668, 1F, 0xD9D4E2);

    private MoveFx() {}

    public static void register() {
        FxRegistry.register("move/dash", MoveFx::dash);
        FxRegistry.register("move/air_jump", MoveFx::airJump);
        FxRegistry.register("move/wall_jump", MoveFx::wallJump);
        FxRegistry.register("move/charge_jump", MoveFx::chargeJump);
        FxRegistry.register("move/step_dust", c -> kick(c, c.pos, c.dir.scale(-1), 0.45F * c.scale));
        FxRegistry.register("move/land", MoveFx::land);
        FxRegistry.register("move/water_splash", MoveFx::splash);
        FxRegistry.register("move/vault", MoveFx::vault);
        FxRegistry.register("move/slide", MoveFx::slide);
        FxRegistry.register("move/dive", MoveFx::dive);
        FxRegistry.register("move/reappear", MoveFx::reappear);
    }

    /** 他の分野が同じIDを用意していない時だけ、控えの演出を登録する（読み込みの最後に呼ぶ） */
    public static void registerFallbacks() {
        fallback("ninpo/utsusemi/poof", MoveFx::substitute);
        fallback("core/chakra_charge", MoveFx::chakra);
    }

    private static void fallback(String id, Consumer<FxContext> recipe) {
        if (!FxRegistry.ids().contains(NkId.of(id))) FxRegistry.register(id, recipe::accept);
    }

    // ------------------------------------------------------------ 先読みの再生

    static void act(LocalPlayer p, MoveAction action, Vec3 dir, float power) {
        MoveCues.Cue cue = MoveCues.of(p, action, dir, power);
        if (cue.clip() != null) AnimDispatch.handle(MoveCues.anim(p, cue.clip()));
        for (FxPayload fx : cue.fx()) FxRegistry.handle(fx);
        if (cue.sound() != null) NkSounds.play(p.level(), p.position(), cue.sound(), cue.volume(), cue.pitch(), 0.05F);
        PacketDistributor.sendToServer(new ActionPayload(action, dir, power));
    }

    // ------------------------------------------------------------ 続く動き

    static void tick(LocalPlayer self) {
        for (Player p : self.clientLevel.players()) {
            NinjaStatus s = NinjaStatus.of(p);
            if (!s.ninjaMode || s.move == MoveState.NONE || p.distanceToSqr(self) > 48 * 48) continue;
            boolean first = p == self && Minecraft.getInstance().options.getCameraType().isFirstPerson();
            double sx = p.getX() - p.xo, sz = p.getZ() - p.zo, speed = Math.sqrt(sx * sx + sz * sz);
            Vec3 v = new Vec3(sx, p.getY() - p.yo, sz);
            switch (s.move) {
                case NINJA_RUN -> {
                    if (p.onGround() && speed > 0.3 && p.tickCount % 4 == 0) {
                        FxContext c = context(p, p.position().subtract(v.scale(0.8)), v);
                        kick(c, foot(p, c.pos, v), v.normalize().scale(-1), 0.26F);
                    }
                }
                case WATER_RUN -> {
                    int step = speed > 0.3 ? 4 : speed > 0.08 ? 8 : 24;
                    if (p.tickCount % step == 0) waterStep(p, v, speed);
                }
                case WALL_RUN_LEFT, WALL_RUN_RIGHT, WALL_CLIMB -> {
                    if (p.tickCount % 3 == 0) wallStep(p, s.move, v, first);
                }
                case LEAP_CHARGE -> coil(p);
                case SLIDE -> slideStep(p, v, first);
                case DIVE, FLOW_AIR -> {
                    if (!first && v.length() > (s.move == MoveState.DIVE ? 0.5 : 0.85)) trails(p, v);
                }
                default -> { }
            }
        }
    }

    /** 走る足の左右 */
    private static Vec3 foot(Player p, Vec3 at, Vec3 v) {
        Vec3 side = new Vec3(-v.z, 0, v.x).normalize().scale((p.tickCount / 4 & 1) == 0 ? 0.16 : -0.16);
        return at.add(side);
    }

    private static void waterStep(Player p, Vec3 v, double speed) {
        Vec3 at = (speed > 0.08 ? foot(p, p.position(), v) : p.position()).add(0, 0.02, 0);
        FxContext c = context(p, at, v);
        float size = speed > 0.3 ? 0.85F : 0.6F;
        FxStyle ring = FxStyle.sprite("water_ripple").ramp(FxRamp.WATER).glow(0).lit(1).heat(1.25F).alpha(0.8F).soft(0.05F).bias(0.03F);
        c.draw(18, (d, t, age) -> d.at(at).floor(ring.frameAt(t), size, size));
        if (speed > 0.3) {
            FxStyle crown = FxStyle.sprite("water_crown_small").ramp(FxRamp.WATER).glow(0.05F).lit(0.9F).heat(1.2F);
            c.draw(11, (d, t, age) -> d.billboard(crown.frameAt(t), at.add(0, 0.18, 0), 0.32F, 0));
            c.emit("water_droplet").ramp(FxRamp.WATER).matte().heat(1.35F).pickFrame().at(at).dir(new Vec3(-v.x, 0.9, -v.z), 38).speed(0.10F, 0.24F).inherit(v.scale(0.35))
                .gravity(0.045F).life(8, 14).size(0.025F, 0.055F).burst(6);
            NkSounds.play(p.level(), at, "move.water_step", 0.5F, 1F, 0.15F);
        }
    }

    private static void wallStep(Player p, MoveState move, Vec3 v, boolean first) {
        Direction w = WallProbe.find(p, side(p, move), 0.35);
        if (w == null) return;
        Vec3 n = new Vec3(-w.getStepX(), 0, -w.getStepZ());
        Vec3 at = p.position().add(n.scale(-0.24)).add(0, (p.tickCount / 3 & 1) == 0 ? 0.1 : 0.35, 0);
        FxContext c = context(p, at, n);
        c.emit("smoke_poof_small").ramp(blockRamp(c, at.add(n.scale(-0.3)))).matte().alpha(0.7F, Curve.HOLD_FADE).at(at).dir(n.scale(0.6).add(v.scale(-0.8)), 25).speed(0.03F, 0.07F)
            .drag(0.86F).life(8, 13).size(0.14F, 0.24F).burst(first ? 1 : 2);
        FxDebris.burst(c.level, block(c, at.add(n.scale(-0.3))), at.add(n.scale(0.1)), n, 0.5F, 0.12F, 1, 0.05F, c.random);
        NkSounds.play(p.level(), at, "move.wall_step", 0.6F, 1F, 0.1F);
    }

    /** 状態から壁のある側を求める（他人の壁はサーバーから届かないので、体の向きで決める） */
    private static Vec3 side(Player p, MoveState move) {
        float yaw = p.getYRot() + (move == MoveState.WALL_RUN_LEFT ? -90 : move == MoveState.WALL_RUN_RIGHT ? 90 : 0);
        return Vec3.directionFromRotation(0, yaw);
    }

    static void wallTouch(LocalPlayer p, Direction w) {
        Vec3 n = new Vec3(-w.getStepX(), 0, -w.getStepZ());
        Vec3 at = p.position().add(n.scale(-0.28)).add(0, 0.5, 0);
        FxContext c = context(p, at, n);
        c.emit("smoke_poof_small").ramp(blockRamp(c, at.add(n.scale(-0.3)))).matte().at(at).sphere(0.2F).dir(n, 60).speed(0.04F, 0.1F).drag(0.85F).life(8, 14).size(0.16F, 0.26F).burst(4);
        NkSounds.play(p.level(), at, "move.wall_step", 1F, 0.8F, 0.05F);
    }

    // ------------------------------------------------------------ 一瞬の動き

    /** 瞬身: 蹴った場所に土煙、体の軌跡に墨の残像、進む向きに細い風の線 */
    private static void dash(FxContext c) {
        Entity e = c.entity();
        boolean first = c.mine() && Minecraft.getInstance().options.getCameraType().isFirstPerson();
        Vec3 feet = c.pos.add(0, -(e == null ? 0.9 : e.getBbHeight() * 0.5), 0);
        if (e == null || e.onGround()) {
            kick(c, feet, c.dir.scale(-1), 0.75F);
            c.after(3, () -> kick(c, e == null ? feet : e.position(), c.dir.scale(-1), 0.5F));
        }
        windRing(c, c.pos, c.dir, 1.15F, 8);
        if (e != null && !first) {
            FxStyle ink = FxContext.ghostStyle(GHOST, 0F).lit(0.35F).alpha(0.72F).fresnel(0.15F, 0.35F);
            for (int i = 0; i < 4; i++) {
                int k = i;
                c.after(1 + i, () -> c.ghost(e, ink.alpha(0.5F + k * 0.09F), 6 + k));
            }
        }
        FxStyle line = FxStyle.strip().ramp(FxRamp.WHITE).glow(0.35F).bloom(0.15F).edgeSoft(0.5F);
        float[] a = new float[7 * 3];
        for (int i = 0; i < a.length; i++) a[i] = c.random.nextFloat();
        Vec3 side = new Vec3(-c.dir.z, 0, c.dir.x);
        c.draw(9, (d, t, age) -> {
            for (int i = 0; i < 7; i++) {
                double y = -0.75 + 1.6 * a[i * 3], x = (a[i * 3 + 1] - 0.5) * 1.3, delay = a[i * 3 + 2] * 3;
                double u = (age - delay) / 6;
                if (u <= 0 || u >= 1) continue;
                double head = 5.2 * (1 - (1 - u) * (1 - u)), len = 1.9 * Math.sin(Math.PI * u);
                Vec3 o = c.pos.add(side.scale(x)).add(0, y, 0);
                d.beam(line.alpha((float) (0.55 * Math.sin(Math.PI * u))), o.add(c.dir.scale(Math.max(0, head - len))), o.add(c.dir.scale(head)), 0.018F);
            }
        });
        if (c.mine()) {
            FxScreen.speedLines(first ? 0.4F : 0.16F, 7, 0xF4F1EA);
            if (first) FxScreen.radialBlur(0.22F, 6);
        }
    }

    /** 空中跳躍: 足の下に風の足場が開いて散る */
    private static void airJump(FxContext c) {
        Vec3 at = c.pos.add(0, -0.05, 0);
        Vec3 down = new Vec3(c.dir.x * 0.35, 1, c.dir.z * 0.35).normalize();
        windRing(c, at, down, 1.25F, 10);
        c.after(2, () -> windRing(c, at.add(0, -0.15, 0), down, 0.8F, 8));
        c.draw(8, (d, t, age) -> d.warpRing(at, 1.5F, t, 0.22F, 0.5F * (1 - t)));
        c.emit("smoke_poof_small").ramp(FxRamp.SMOKE).matte().alpha(0.55F, Curve.HOLD_FADE).at(at).ring(0.25F, 0.2F).speed(0.12F, 0.2F).drag(0.8F).lift(-0.03F)
            .life(9, 14).size(0.15F, 0.28F).burst(9);
    }

    private static void wallJump(FxContext c) {
        Vec3 n = new Vec3(c.dir.x, 0, c.dir.z);
        n = n.lengthSqr() < 1.0E-4 ? new Vec3(0, 1, 0) : n.normalize();
        Vec3 at = c.pos.add(n.scale(-0.3)).add(0, 0.35, 0);
        windRing(c, at, n, 0.95F, 9);
        c.emit("smoke_poof_small").ramp(blockRamp(c, at.add(n.scale(-0.4)))).matte().at(at).sphere(0.25F).dir(n.scale(0.5), 75).speed(0.06F, 0.16F).drag(0.82F).life(10, 16)
            .size(0.2F, 0.36F).burst(8);
        FxDebris.burst(c.level, block(c, at.add(n.scale(-0.4))), at.add(n.scale(0.15)), n.add(0, 0.3, 0), 0.6F, 0.2F, 5, 0.07F, c.random);
    }

    /** 大跳び: 地を割るような破れた輪と土煙、踏み切った所から体まで引かれる一本の白い筋 */
    private static void chargeJump(FxContext c) {
        float k = Math.min(1F, Math.max(0F, c.scale - 0.6F)), s = 0.7F + c.scale * 0.6F;
        Vec3 at = c.pos.add(0, 0.05, 0);
        FxRamp dust = c.dustRamp(c.pos);
        groundDust(c, at, dust, 1.7F * s, 18);
        c.debris(at, new Vec3(0, 1, 0), 0.9F, 0.24F * s, (int) (4 + 10 * k), 0.09F);
        tornRing(c, at, 0.5F + 0.5F * k, 13);
        if (k < 0.3F) return;
        c.after(3, () -> tornRing(c, at.add(0, 0.1, 0), 0.36F + 0.3F * k, 11));
        c.emit("smoke_billow").ramp(dust).matte().soft(1).at(at.add(0, 0.2, 0)).ring(0.7F, 0.5F).outward().speed(0.16F * s, 0.34F * s).drag(0.84F).lift(0.012F)
            .life(18, 30).size(0.55F * s, 0.95F * s).erode(Curve.of(0, 0, 0.5F, 0.15F, 1, 1)).burst((int) (8 + 8 * k));
        c.draw(9, (d, t, age) -> d.warpRing(at.add(0, 0.2, 0), 3.2F * k, t, 0.24F, 0.8F * (1 - t)));
        c.after(5, () -> windRing(c, at.add(0, 3.4, 0), c.dir, 1.0F * s, 9));
        pillar(c, at, k);
    }

    /** 縁の破れた輪。白い舌が不揃いに立ち、外へ走りながら千切れる */
    private static void tornRing(FxContext c, Vec3 at, float k, int life) {
        FxStyle torn = FxStyle.tile("slash", "noise").uvA(5, 1).scrollA(0.01F, 0.03F).uvB(7, 1.4F).scrollB(-0.01F, 0.02F).calm(0.45F).ramp(FxRamp.WHITE).glow(0.25F).lit(0.35F).edge(0, 0.35F);
        float ph = c.rand(0, 6.28F);
        c.draw(life, (d, t, age) -> {
            float out = 1 - (1 - t) * (1 - t) * (1 - t), r = (0.5F + 4.6F * out) * k, high = 1.05F * k * (float) Math.sin(Math.PI * Math.min(1, t * 0.8F + 0.2F));
            d.at(at).lathe(torn.erode(0.18F + 0.80F * t), 56, 4, (u, v, o) -> {
                float a = u * 6.2832F, jag = 0.5F + 0.5F * (float) (Math.sin(a * 7 + ph) * 0.5 + Math.sin(a * 13 - ph * 2) * 0.3 + Math.sin(a * 23 + ph * 3) * 0.2);
                o.set(r * (0.80F + 0.10F * jag) + v * (0.42F + 0.5F * jag) * k, v * v * high * (0.35F + 0.9F * jag), 0.95F - 0.5F * v * t, 1.25F - 0.5F * v);
            });
        });
    }

    /** 地面から体まで届く、白くまっすぐな筋。下から先に消えて、体へ追いつくように縮む */
    private static void pillar(FxContext c, Vec3 at, float k) {
        Entity e = c.entity();
        FxStyle core = FxStyle.strip().ramp(FxRamp.WHITE).glow(0.45F).bloom(0.25F).edgeSoft(0.35F), veil = FxStyle.strip().ramp(FxRamp.WHITE).glow(0.10F).lit(0.4F).edgeSoft(0.5F);
        Vec3[] top = {at.add(0, 0.6, 0)};
        float[] a = new float[5 * 3];
        for (int i = 0; i < a.length; i++) a[i] = c.random.nextFloat();
        int life = 20;
        c.draw(life, (d, t, age) -> {
            if (e != null && age < 11) top[0] = e.getPosition(d.partial()).add(0, 0.35, 0);
            Vec3 line = top[0].subtract(at);
            double len = line.length();
            if (len < 0.4) return;
            float gone = Math.max(0, (age - 8) / (life - 8)), thin = 1 - gone;
            Vec3 foot = at.add(line.scale(gone * gone * 0.92)), up = line.scale(1 / len), x = up.cross(new Vec3(0.31, 0.2, 0.93)).normalize(), z = up.cross(x);
            d.beam(veil.alpha(0.42F * thin), foot, top[0], (0.34F * k + 0.05F) * (0.5F + 0.5F * thin));
            d.beam(core.alpha(0.95F * thin), foot, top[0], (0.13F * k + 0.02F) * thin);
            for (int i = 0; i < 5; i++) {
                double r = 0.18 + 0.42 * a[i * 3], q = a[i * 3 + 1] * 6.283, from = a[i * 3 + 2] * 0.45;
                Vec3 o = x.scale(Math.cos(q) * r).add(z.scale(Math.sin(q) * r));
                d.beam(core.alpha(0.55F * thin), foot.add(o).add(line.scale(from * (1 - gone))), at.add(line.scale(0.62 + 0.36 * a[i * 3 + 1])).add(o.scale(0.7)), 0.022F);
            }
        });
    }

    /** 大跳びの溜め: 塵と小石が足元へ吸い寄せられ、溜まるほど細かく浮く */
    private static void coil(Player p) {
        FxContext c = context(p, p.position(), new Vec3(0, 1, 0));
        Vec3 at = p.position().add(0, 0.06, 0);
        if (p.tickCount % 2 == 0) {
            c.emit("smoke_poof_small").ramp(c.dustRamp(at)).matte().alpha(0.6F, Curve.of(0, 0, 0.35F, 1, 1, 0.2F)).at(at.add(0, 0.08, 0)).ring(1.5F, 0.25F).inward().speed(0.10F, 0.16F).drag(0.95F)
                .life(8, 12).size(0.16F, 0.30F).burst(3);
        }
        if (p.tickCount % 3 == 0) FxDebris.burst(c.level, block(c, at.add(0, -0.2, 0)), at.add(c.rand(-0.7F, 0.7F), 0.05, c.rand(-0.7F, 0.7F)), new Vec3(0, 1, 0), 0.25F, 0.10F, 1, 0.04F, c.random);
        if (p.tickCount % 14 == 1) NkSounds.play(p.level(), at, "move.leap_charge", 0.7F, 1F, 0.05F);
        if (p.tickCount % 7 == 0) {
            FxStyle ring = FxStyle.sprite("dust_ring").ramp(c.dustRamp(at)).matte();
            float turn = c.rand(0, 360);
            c.draw(9, (d, t, age) -> d.at(at).rotY(turn).floor(ring.frameAt(1 - t * 0.9F).alpha(0.55F * t), 1.5F - 0.8F * t, 1.5F - 0.8F * t));
        }
    }

    /** 滑り込みの入り: 踵が地に刺さり、土か水が扇に跳ねる */
    private static void slide(FxContext c) {
        Entity e = c.entity();
        Vec3 at = c.pos.add(c.dir.scale(0.4)).add(0, 0.05, 0);
        if (e != null && WaterSurface.standing(e, 0.6)) {
            c.emit("water_droplet").ramp(FxRamp.WATER).matte().heat(1.35F).pickFrame().at(at).dir(c.dir.scale(0.6).add(0, 0.7, 0), 48).speed(0.18F, 0.42F).gravity(0.045F).life(12, 20).size(0.03F, 0.08F).burst(26);
            FxStyle crown = FxStyle.sprite("water_crown").ramp(FxRamp.WATER).glow(0.05F).lit(0.9F).heat(1.15F);
            c.draw(14, (d, t, age) -> d.billboard(crown.frameAt(t), at.add(0, 0.42, 0), 0.8F, 0));
            NkSounds.play(e.level(), at, "move.slide_water", 0.9F, 1F, 0.05F);
            return;
        }
        sand(c, at, c.dir, 0.62F + 0.22F * Math.min(2F, c.scale), 34);
        c.debris(at, c.dir.scale(0.7).add(0, 0.8, 0), 0.8F, 0.22F, 7, 0.07F);
    }

    /** 勢いを地に逃がした跡: 地を這う平たい砂の輪と、低く走る砂の筋。煙の玉は出さない */
    private static void sand(FxContext c, Vec3 at, Vec3 dir, float k, int grains) {
        FxRamp dust = c.dustRamp(at);
        FxStyle flat = FxStyle.sprite("dust_ring").ramp(dust).matte();
        FxStyle torn = FxStyle.tile("slash", "noise").uvA(5, 1).scrollA(0.01F, 0.03F).uvB(7, 1.4F).scrollB(-0.01F, 0.02F).calm(0.45F).ramp(dust).matte().heat(1.3F).edge(0, 0.35F);
        Entity e = c.entity(); // 走り抜ける人に置いて行かれないよう、輪も勢いを半分もらって流れる
        Vec3 flow = e == null ? Vec3.ZERO : new Vec3(e.getX() - e.xo, 0, e.getZ() - e.zo).scale(0.62), low = at.add(0, 0.03, 0);
        float ph = c.rand(0, 6.28F), turn = c.rand(0, 360);
        c.draw(15, (d, t, age) -> {
            float out = 1 - (1 - t) * (1 - t) * (1 - t), r = (0.35F + 1.75F * out) * k, high = 0.50F * k * (float) Math.sin(Math.PI * Math.min(1, t * 0.8F + 0.2F));
            Vec3 o = low.add(flow.scale((1 - Math.pow(0.80, age)) / 0.20));
            d.at(o).rotY(turn).floor(flat.frameAt(t).alpha(0.7F * (1 - t)), r * 1.25F, r * 1.25F);
            d.at(o).lathe(torn.erode(0.20F + 0.78F * t), 48, 3, (u, v, p) -> {
                float a = u * 6.2832F, jag = 0.5F + 0.5F * (float) (Math.sin(a * 5 + ph) * 0.5 + Math.sin(a * 11 - ph * 2) * 0.3 + Math.sin(a * 19 + ph * 3) * 0.2);
                p.set(r * (0.82F + 0.10F * jag) + v * (0.35F + 0.55F * jag) * k, v * v * high * (0.3F + 1.0F * jag), 0.9F - 0.5F * v * t, 1.05F);
            });
        });
        streaks(c, low, flow.scale(1.4), dust, k, grains);
    }

    /** 低く速く飛ぶ砂粒。飛ぶ向きへ長く伸びて、筋に見える */
    private static void streaks(FxContext c, Vec3 at, Vec3 dir, FxRamp dust, float k, int n) {
        c.emit("sand_grain").ramp(dust).matte().at(at).ring(0.18F * k, 0.4F).outward().speed(0.20F * k, 0.52F * k).inherit(dir.add(0, 0.03, 0)).heat(1.25F).drag(0.86F).gravity(0.014F).streak(3.4F).life(7, 14).size(0.018F, 0.042F).burst(n);
    }

    /** 滑っている間: 前の踵と後ろの手から、土煙と土くれ（水の上では水しぶき）が筋になって上がる */
    private static void slideStep(Player p, Vec3 v, boolean first) {
        double speed = v.horizontalDistance();
        if (speed < 0.12 || !p.onGround()) return;
        Vec3 dir = new Vec3(v.x / speed, 0, v.z / speed), side = new Vec3(-dir.z, 0, dir.x);
        FxContext c = context(p, p.position(), v);
        Vec3 heel = p.position().add(dir.scale(0.62)).add(side.scale(-0.14)).add(0, 0.05, 0), hand = p.position().add(dir.scale(-0.45)).add(side.scale(0.55)).add(0, 0.05, 0);
        float k = (float) Math.min(1.3, speed / 0.55);
        if (WaterSurface.standing(p, 0.6)) {
            for (int h = -1; h <= 1; h += 2) {
                c.emit("water_droplet").ramp(FxRamp.WATER).matte().heat(1.35F).pickFrame().at(heel).dir(side.scale(h * 0.85).add(dir.scale(0.35)).add(0, 0.62, 0), 20).speed(0.16F * k, 0.40F * k).inherit(v.scale(0.45))
                    .gravity(0.045F).life(10, 18).size(0.03F, 0.09F).burst(9);
                FxStyle fan = FxStyle.sprite("water_spray").ramp(FxRamp.WATER).glow(0.05F).lit(0.9F).heat(1.25F).alpha(0.8F);
                Vec3 o = heel.add(side.scale(h * 0.40)).add(0, 0.34, 0), w = side.scale(h * 0.07).add(v.scale(0.45));
                float tilt = h * c.rand(12, 26);
                c.draw(9, (d, t, age) -> d.billboard(fan.frameAt(t), o.add(w.scale(age)), (0.55F + 0.35F * t) * k, tilt));
            }
            FxStyle ring = FxStyle.sprite("water_ripple").ramp(FxRamp.WATER).glow(0).lit(1).heat(1.1F).soft(0.05F).bias(0.03F);
            if (p.tickCount % 2 == 0) c.draw(14, (d, t, age) -> d.at(hand.x, heel.y, hand.z).floor(ring.frameAt(0.25F + t * 0.75F).alpha(0.45F * (1 - t)), 0.35F + 0.35F * t, 0.35F + 0.35F * t));
            if (p.tickCount % 5 == 0) NkSounds.play(p.level(), heel, "move.slide_water", 0.55F, 1.1F, 0.1F);
            return;
        }
        FxRamp dust = c.dustRamp(heel);
        Vec3 back = v.scale(0.42);
        c.emit("smoke_poof_small").ramp(dust).matte().alpha(0.85F, Curve.HOLD_FADE).at(heel).dir(side.scale(0.5 * (p.tickCount % 2 * 2 - 1)).add(0, 0.55, 0), 40).speed(0.05F, 0.14F).inherit(back).drag(0.86F).lift(0.004F)
            .life(7, 12).size(0.08F * k, 0.17F * k).burst(2);
        c.emit("sand_grain").ramp(dust).matte().at(heel).dir(side.scale(0.55 * (p.tickCount % 2 * 2 - 1)).add(0, 0.30, 0).subtract(dir.scale(0.15)), 30).speed(0.12F * k, 0.34F * k).inherit(v.scale(0.55)).drag(0.90F).gravity(0.016F).streak(2.6F)
            .life(7, 13).size(0.016F, 0.038F).burst(first ? 5 : 9);
        c.emit("smoke_poof_small").ramp(dust).matte().alpha(0.6F, Curve.HOLD_FADE).at(hand).upward(35).speed(0.03F, 0.09F).drag(0.86F).life(8, 13).size(0.08F, 0.15F).burst(1);
        // 一人称では目の前を大きな塊が横切るので、砂だけにする
        if (p != Minecraft.getInstance().player || !Minecraft.getInstance().options.getCameraType().isFirstPerson()) FxDebris.burst(c.level, block(c, heel.add(0, -0.3, 0)), heel, dir.scale(0.5).add(side.scale(c.rand(-0.9F, 0.9F))).add(0, 0.9, 0), 0.6F, 0.16F * k, 1, 0.05F, c.random);
        Wake w = WAKES.get(p);
        if (w == null || p.tickCount - w.last > 1 || w.n >= Wake.MAX) {
            Wake was = w != null && p.tickCount - w.last <= 1 ? w : null;
            WAKES.put(p, w = new Wake(p.tickCount));
            if (was != null) w.add(was.at[was.n - 1], was.side[was.n - 1], p.tickCount - 1);
            w.start(c, p, dust, k);
        }
        w.add(p.position(), side, p.tickCount);
        if (p.tickCount % 4 == 0) NkSounds.play(p.level(), heel, "move.slide_run", 0.55F * Math.min(1F, k), 0.9F + 0.2F * k, 0.08F);
    }

    private static final java.util.Map<Player, Wake> WAKES = new java.util.WeakHashMap<>();

    /** 滑った跡の両側に立つ、低い砂の波。船の引き波のように、後ろほど開いて、崩れて消える */
    private static final class Wake {
        static final int MAX = 24;
        private static final float FADE = 13F;
        final Vec3[] at = new Vec3[MAX + 2], side = new Vec3[MAX + 2];
        final float[] born = new float[MAX + 2];
        final int from;
        int n, last;

        Wake(int from) {
            this.from = from;
        }

        void add(Vec3 p, Vec3 s, int tick) {
            if (n >= at.length) return;
            at[n] = p;
            side[n] = s;
            born[n++] = tick - from + 1; // 描く体は1tick遅れて動く
            last = tick;
        }

        void start(FxContext c, Player p, FxRamp dust, float k) {
            FxStyle sheet = FxStyle.tile("slash", "noise").uvA(1.2F, 5).scrollA(0.02F, 0.01F).uvB(1.6F, 7).scrollB(-0.02F, 0.03F).calm(0.45F).ramp(dust).matte().heat(1.3F).edge(0.25F, 0.4F);
            c.draw(MAX + 15, (d, t, age) -> {
                int m = 0;
                while (m < n && born[m] <= age) m++; // 0..m-1 はもう通り過ぎた所
                boolean live = m < n || age - born[n - 1] < 1.2F && p.tickCount - last <= 1;
                Vec3 head = live ? p.getPosition(d.partial()) : m > 0 ? at[m - 1] : p.getPosition(d.partial());
                if (m == 0) return;
                int points = m, first = live ? 1 : 0, total = points + first;
                if (total < 2) return;
                Vec3 o = head;
                for (int h = -1; h <= 1; h += 2) {
                    int sign = h;
                    d.at(o).cloth(sheet, 5, Math.min(40, total * 2), (u, v, q) -> {
                        float i = v * (total - 1);
                        int a = Math.min((int) i, total - 2);
                        float g = i - a;
                        int ia = points - 1 - (a - first), ib = ia - 1; // 頭から尾へ
                        Vec3 pa = first == 1 && a == 0 ? head : at[ia], pb = at[ib];
                        Vec3 sa = side[Math.min(ia, points - 1)];
                        float old = first == 1 && a == 0 ? 0 : age - born[ia], older = age - born[ib], y = Mth.clamp(old + (older - old) * g, 0, FADE) / FADE;
                        float open = (0.16F + 0.95F * (1 - (1 - y) * (1 - y))) * k, wide = (0.10F + 0.55F * y) * k;
                        float high = 0.46F * k * (float) Math.sin(Math.PI * Math.min(1, y * 0.9F + 0.10F));
                        double x = pa.x + (pb.x - pa.x) * g - o.x + sa.x * sign * (open + wide * u), z = pa.z + (pb.z - pa.z) * g - o.z + sa.z * sign * (open + wide * u);
                        q.set((float) x, (float) (pa.y + (pb.y - pa.y) * g - o.y) + 0.05F + high * u * (0.45F + 0.55F * u), (float) z);
                        q.alpha = 0.9F * Math.min(1, y * 7) * (1 - y * y);
                        q.heat = 1.1F - 0.35F * y;
                        q.erode = 0.22F + 0.72F * y;
                    });
                }
            });
        }
    }

    /** 急降下の入り: 頭の先で風の輪が割れる */
    private static void dive(FxContext c) {
        Vec3 down = c.dir.scale(0.6).add(0, -1, 0).normalize();
        c.after(2, () -> {
            Entity e = c.entity();
            Vec3 at = e == null ? c.pos : e.position().add(0, 0.6, 0);
            windRing(c, at, down, 1.1F, 9);
            c.draw(8, (d, t, age) -> d.warpRing(at, 1.6F, t, 0.2F, 0.5F * (1 - t)));
        });
    }

    /** 速い宙の動き: 手足の先から細い風の糸が残る */
    private static void trails(Player p, Vec3 v) {
        FxContext c = context(p, p.position(), v);
        Vec3 n = v.normalize(), x = n.cross(new Vec3(0, 1, 0));
        x = x.lengthSqr() < 1.0E-3 ? Vec3.directionFromRotation(0, p.getYRot() + 90) : x.normalize();
        Vec3 now = p.position().add(0, 0.8, 0), was = now.subtract(v);
        FxStyle line = FxStyle.strip().ramp(FxRamp.WHITE).glow(0.30F).bloom(0.12F).edgeSoft(0.4F);
        for (int i = -1; i <= 1; i++) {
            Vec3 o = x.scale(i * 0.46).add(0, i == 0 ? 0.35 : -0.1, 0);
            float w = i == 0 ? 0.014F : 0.022F;
            c.draw(7, (d, t, age) -> d.beam(line.alpha(0.55F * (1 - t)), was.add(o), now.add(o), w * (1 - 0.6F * t)));
        }
    }

    /** 跳び越え: 手をついた所の塵と小さな欠片 */
    private static void vault(FxContext c) {
        kick(c, c.pos, c.dir.scale(-1), 0.36F);
        c.after(3, () -> {
            Entity e = c.entity();
            if (e == null) return;
            Vec3 at = e.position().add(0, 0.04, 0);
            c.emit("smoke_poof_small").ramp(blockRamp(c, at.add(0, -0.3, 0))).matte().alpha(0.8F, Curve.HOLD_FADE).at(at).ring(0.25F, 0.4F).upward(60).speed(0.04F, 0.10F).drag(0.84F).life(8, 13).size(0.14F, 0.26F).burst(6);
        });
    }

    private static void land(FxContext c) {
        Vec3 at = c.pos.add(0, 0.05, 0);
        sand(c, at, c.dir, 0.95F * c.scale, (int) (22 * c.scale));
        c.debris(at, new Vec3(0, 1, 0), 0.9F, 0.18F * c.scale, (int) (5 * c.scale), 0.08F);
        if (c.scale > 1.3F) {
            FxStyle crack = FxStyle.sprite("rock_crack_" + (1 + c.random.nextInt(3))).ramp(FxRamp.INK).glow(0).alpha(0.75F);
            c.decal(crack, c.pos, 0.75F * c.scale, c.rand(0, 360), 60);
        }
    }

    /** 着水・水上からの踏み切り */
    private static void splash(FxContext c) {
        float s = Math.max(0.5F, c.scale);
        Vec3 at = c.pos.add(0, 0.03, 0);
        FxStyle crown = FxStyle.sprite("water_crown").ramp(FxRamp.WATER).glow(0.05F).lit(0.9F).heat(1.15F);
        FxStyle ring = FxStyle.sprite("water_ripple").ramp(FxRamp.WATER).glow(0).lit(1).heat(1.25F).alpha(0.9F).soft(0.05F).bias(0.03F);
        c.draw(16, (d, t, age) -> d.billboard(crown.frameAt(t), at.add(0, 0.48 * s, 0), 0.85F * s, 0));
        c.draw(22, (d, t, age) -> d.at(at).floor(ring.frameAt(t), 1.5F * s, 1.5F * s));
        c.emit("water_droplet").ramp(FxRamp.WATER).matte().heat(1.35F).pickFrame().at(at).ring(0.35F * s, 0.2F).upward(32).speed(0.16F * s, 0.36F * s).gravity(0.05F)
            .life(12, 20).size(0.03F, 0.075F).burst((int) (12 * s));
    }

    /** 変わり身の術: 元いた場所に白煙、その中から丸太が転がり落ちる */
    private static void substitute(FxContext c) {
        Vec3 mid = c.pos.add(0, 0.9, 0);
        poof(c, mid, 1.0F);
        FxStyle bark = FxStyle.block(Blocks.OAK_LOG.defaultBlockState(), BlockPos.ZERO);
        double floor = c.ground(1).height(c.pos.x, c.pos.z);
        Vec3 push = c.dir.scale(-0.05);
        float spin = c.rand(-9, 9), yaw = c.rand(0, 360);
        c.draw(34, (d, t, age) -> {
            double y = mid.y + 0.16 * age - 0.024 * age * age;
            double rest = floor + 0.24;
            float fallen = (float) Math.min(1, Math.max(0, (mid.y + 0.1 - y) / Math.max(0.3, mid.y - rest)));
            y = Math.max(rest, y);
            float shrink = t > 0.85F ? (1 - t) / 0.15F : 1;
            d.at(mid.x + push.x * Math.min(age, 14), y, mid.z + push.z * Math.min(age, 14)).rotY(yaw).rotX(90 * fallen).rotZ(spin * Math.min(age, 14) * 0.6F)
                .box(bark, 0.24F * shrink, 0.55F * shrink, 0.24F * shrink);
        });
        c.emit("leaf_1").tint(0x6F8A3A, 0x8FA34A, 0xB99A4C).matte().tumble().at(mid).sphere(0.5F).speed(0.05F, 0.16F).gravity(0.006F).drag(0.92F).turbulence(0.01F, 0.7F)
            .life(24, 40).size(0.07F, 0.11F).burst(9);
    }

    private static void reappear(FxContext c) {
        poof(c, c.pos.add(0, 0.8, 0), 0.62F);
    }

    /** 和紙のように白く、縁に墨の影が落ちた煙 */
    private static void poof(FxContext c, Vec3 mid, float s) {
        FxStyle cloud = FxStyle.sprite("smoke_poof").ramp(FxRamp.SMOKE).matte();
        float turn = c.rand(-25, 25);
        c.draw(19, (d, t, age) -> d.billboard(cloud.frameAt(t), mid.add(0, 0.25 * t, 0), 1.55F * s, turn));
        c.emit("smoke_poof_small").ramp(FxRamp.SMOKE).matte().at(mid).sphere(0.5F * s, 0.6F).speed(0.05F * s, 0.17F * s).drag(0.84F).lift(0.015F).life(12, 21)
            .size(0.35F * s, 0.62F * s).burst((int) (14 * s));
        c.draw(8, (d, t, age) -> d.warpRing(mid, 2.1F * s, t, 0.2F, 0.6F * (1 - t)));
    }

    /** チャクラを練る: 足元から青い気が渦を巻いて立ちのぼる（20tickごとに届く） */
    private static void chakra(FxContext c) {
        Entity e = c.entity();
        if (e == null) return;
        int life = (int) c.param(0, 20);
        FxStyle swirl = FxStyle.sprite("wind_swirl").ramp(FxRamp.stops(0F, 0x16325E, 0.5F, 0x4C9BD6, 0.85F, 0xBCE6FA, 1F, 0xFFFFFF)).glow(0.5F).bloom(0.35F);
        c.draw(life, (d, t, age) -> {
            Vec3 p = e.getPosition(d.partial());
            float fade = Math.min(1, Math.min(age / 4, (life - age) / 4));
            d.at(p.add(0, 0.06, 0)).rotY(age * 9).floor(swirl.frameAt((age / 24F) % 1).alpha(0.6F * fade), 1.05F, 1.05F);
        });
        c.emit("wind_streak").ramp(FxRamp.stops(0F, 0x1D4C86, 0.5F, 0x66B4E6, 1F, 0xF0FBFF)).glow(0.7F).bloom(0.4F).at(e.position()).ring(0.62F, 0.35F).upward(8).speed(0.05F, 0.11F)
            .streak(2).life(10, 17).size(0.13F, 0.22F).orbit(7).rate(1.4F, life);
    }

    // ------------------------------------------------------------ 部品

    /** 向き n を向いた、薄い風の輪 */
    private static void windRing(FxContext c, Vec3 at, Vec3 n, float size, int life) {
        FxStyle s = FxStyle.sprite("wind_ring").ramp(FxRamp.WHITE).glow(0.25F).lit(0.4F).bloom(0.1F).alpha(0.85F);
        float turn = c.rand(0, 360);
        c.draw(life, (d, t, age) -> d.at(at).face(n).rotZ(turn).quad(s.frameAt(t), size, size));
    }

    /** 地面を舐めて広がる土煙 */
    private static void groundDust(FxContext c, Vec3 at, FxRamp dust, float size, int life) {
        FxStyle flat = FxStyle.sprite("dust_ring").ramp(dust).matte().alpha(0.85F);
        FxStyle side = FxStyle.sprite("dust_ring_side").ramp(dust).matte();
        float turn = c.rand(0, 360);
        c.draw(life, (d, t, age) -> {
            d.at(at.add(0, 0.05, 0)).rotY(turn).floor(flat.frameAt(t), size, size);
            d.billboard(side.frameAt(t), at.add(0, 0.12 * size, 0), size * 1.05F, 0);
        });
    }

    /** 足が地面を蹴った土煙。dir=煙の流れる向き */
    private static void kick(FxContext c, Vec3 at, Vec3 dir, float size) {
        FxStyle s = FxStyle.sprite("dust_kick").ramp(c.dustRamp(at)).matte().alpha(0.9F);
        Vec3 flow = new Vec3(dir.x, 0, dir.z);
        c.draw(13, (d, t, age) -> d.billboard(s.frameAt(t), at.add(flow.scale(0.5 * size * t)).add(0, size * 0.42, 0), size, 0));
        c.emit("smoke_poof_small").ramp(c.dustRamp(at)).matte().alpha(0.75F, Curve.HOLD_FADE).at(at.add(0, 0.1, 0)).dir(new Vec3(dir.x, 0.35, dir.z), 28)
            .speed(0.05F, 0.15F).drag(0.84F).life(8, 14).size(0.22F * size, 0.45F * size).burst(size > 0.4F ? 5 : 2);
    }

    private static BlockState block(FxContext c, Vec3 in) {
        return c.level.getBlockState(BlockPos.containing(in));
    }

    /** 壁のブロックの色の塵 */
    private static FxRamp blockRamp(FxContext c, Vec3 in) {
        BlockPos b = BlockPos.containing(in);
        int col = c.level.getBlockState(b).getMapColor(c.level, b).col;
        return FxRamp.from(FxRamp.mix(col == 0 ? 0xB8A98A : col, 0xD9D2C4, 0.45F));
    }

    private static FxContext context(Entity e, Vec3 pos, Vec3 dir) {
        return new FxContext(new FxPayload(NkId.of("move/step"), pos, dir, Vec3.ZERO, 1F, -1, e.getId(), -1, e.getRandom().nextInt(), new float[0]));
    }
}
