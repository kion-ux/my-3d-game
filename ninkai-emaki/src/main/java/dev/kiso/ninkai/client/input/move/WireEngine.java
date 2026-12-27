package dev.kiso.ninkai.client.input.move;

import dev.kiso.ninkai.util.NkId;
import dev.kiso.ninkai.anim.AnimPayload;
import dev.kiso.ninkai.client.anim.AnimDispatch;
import dev.kiso.ninkai.client.camera.CameraKick;
import dev.kiso.ninkai.client.fx.wind.WireFx;
import dev.kiso.ninkai.client.fx.wind.Wires;
import dev.kiso.ninkai.client.input.ManualWeave;
import dev.kiso.ninkai.client.input.MoveClientConfig;
import dev.kiso.ninkai.mobility.LeafPass;
import dev.kiso.ninkai.mobility.Mobility;
import dev.kiso.ninkai.mobility.MobilityConfig;
import dev.kiso.ninkai.mobility.WallProbe;
import dev.kiso.ninkai.mobility.wire.WireKind;
import dev.kiso.ninkai.mobility.wire.WireNet;
import dev.kiso.ninkai.mobility.wire.WireRules;
import dev.kiso.ninkai.mobility.wire.WireStyle;
import dev.kiso.ninkai.ninja.MoveState;
import dev.kiso.ninkai.ninja.NinjaData;
import javax.annotation.Nullable;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * 鉤糸の先読み。振り子は「手の点」が糸の長さの球の上を動く物として、弧に沿って正確に進める
 * （まっすぐ進めてから引き戻す方法では、速いほど勢いが逃げてしまうため）。
 */
public final class WireEngine {
    private static final class Line {
        boolean on, attached;
        WireKind kind = WireKind.BLOCK;
        Vec3 at = Vec3.ZERO;
        BlockPos block = BlockPos.ZERO;
        int entity = -1;
        int fly, age, bends;
        /** いまの糸の長さと、落ち着かせたい長さ（底で地面をこすらない長さ） */
        double len, goal;
        /** 振り子の中心。鉤の先を、進む線の側へ寄せた点（壁に掛けても、体は壁へ吸い込まれず大路に沿って振れる） */
        Vec3 pivot = Vec3.ZERO;
        /** 地面から掛けた直後、弧に乗る前に体を引き上げている残り */
        int haul;
    }

    private static final Line[] LINES = {new Line(), new Line()};
    private static final double MIN_LEN = 2.6;

    private static int next;
    private static boolean wasDown, flight;
    private static int pegs, sinceRelease = 100, reelTicks, tapTicks, buffer, styleCount, stuck;
    private static boolean bow;
    private static int knownLevel = -1;
    private static int bowTicks;
    private static int scanAt;
    @Nullable private static WireSearch.Spot spot;

    private WireEngine() {}

    // ------------------------------------------------------------ 読む側

    public static boolean any() {
        return LINES[0].on || LINES[1].on;
    }

    /** 糸が体を支えている（跳躍・しゃがみのキーは巻き取りと繰り出しになる） */
    static boolean swinging() {
        return MoveEngine.state() == MoveState.SWING;
    }

    /** 糸から飛び出して、まだ降りていない */
    static boolean flying() {
        return flight;
    }

    /** いま鉤が掛かる一番良い所（HUD の印）。探していない時は null */
    @Nullable
    public static WireSearch.Spot spot() {
        return spot;
    }

    public static int pegsLeft() {
        return Math.max(0, MobilityConfig.wirePegs() - pegs);
    }

    // ------------------------------------------------------------ 操作

    /** 毎tick、キーの様子を受け取る。pressed=このtickに押された down=押されている */
    public static void key(LocalPlayer p, boolean pressed, boolean down) {
        boolean toggle = MoveClientConfig.WIRE_TOGGLE.get();
        if (ManualWeave.active() || !MobilityConfig.wire()) pressed = down = false;
        if (pressed && !WireRules.learned(p)) {
            p.displayClientMessage(Component.translatable("msg.ninkai.wire.level", MobilityConfig.wireLevel()), true);
            pressed = down = false;
        }
        if (pressed) buffer = 4;
        if (buffer > 0) {
            buffer--;
            if ((down || pressed || toggle) && MoveEngine.eligible(p) && Mobility.canAct(p) && !p.isUsingItem() && shoot(p, toggle)) buffer = 0;
        }
        if (!toggle && !down && !pressed && wasDown && any()) release(p, true);
        wasDown = down || pressed;
    }

    /** @return 押した分を使ったか（少し待てば掛かるかもしれない時は false） */
    private static boolean shoot(LocalPlayer p, boolean toggle) {
        if (!toggle && any()) release(p, false);
        int hand = next;
        boolean pull = MoveEngine.forward < -0.1F;
        if (pull && !any()) {
            WireSearch.Spot r = WireSearch.find(p, 0, true), l = WireSearch.find(p, 1, true);
            if (r != null && l != null) {
                put(p, 0, r);
                put(p, 1, l);
                bow = true;
                bowTicks = 0;
                return true;
            }
        }
        WireSearch.Spot s = WireSearch.enemy(p);
        if (s != null && !paid(p, MobilityConfig.wirePegChakra())) s = null;
        if (s == null) s = WireSearch.find(p, hand, false);
        if (s == null && !p.onGround() && pegs < MobilityConfig.wirePegs()) {
            if (!paid(p, MobilityConfig.wirePegChakra())) {
                tell(p, "msg.ninkai.wire.chakra");
                return true;
            }
            s = WireSearch.peg(p, hand);
            if (s != null) pegs++;
        }
        if (s == null) {
            if (buffer > 0) return false;
            tell(p, p.onGround() || pegsLeft() > 0 || MobilityConfig.wirePegs() == 0 ? "msg.ninkai.wire.none" : "msg.ninkai.wire.no_peg");
            WireFx.nothing(p);
            return true;
        }
        // 掛ける所が体の反対側なら、そちらの手で放つ（腕が体を横切らない）
        if (s.kind() != WireKind.ENTITY) {
            Vec3 d = s.at().subtract(p.position());
            Vec3 right = Vec3.directionFromRotation(0, p.getYRot() + 90);
            double side = (d.x * right.x + d.z * right.z) / Math.max(1, d.length());
            if (Math.abs(side) > 0.22 && !LINES[side > 0 ? 0 : 1].on) hand = side > 0 ? 0 : 1;
        }
        put(p, hand, s);
        next = 1 - hand;
        return true;
    }

    private static boolean paid(LocalPlayer p, float chakra) {
        return p.isCreative() || NinjaData.of(p).chakra >= chakra;
    }

    private static void put(LocalPlayer p, int h, WireSearch.Spot s) {
        Line l = LINES[h];
        double dist = WireRules.grip(p).distanceTo(s.at());
        l.on = true;
        l.attached = false;
        l.kind = s.kind();
        l.at = s.at();
        l.block = s.block();
        l.entity = s.entity() == null ? -1 : s.entity().getId();
        l.fly = WireRules.flight(dist);
        l.age = l.bends = l.haul = 0;
        l.pivot = l.at;
        l.len = l.goal = dist;
        bow = false;
        Wires.shoot(p, h, l.kind, l.at, l.entity, l.fly);
        PacketDistributor.sendToServer(new WireNet.Shot((byte) h, l.kind, l.at, l.block, l.entity));
        boolean yank = s.entity() != null && WireRules.light(s.entity());
        anim(p, yank ? "wire_yank" : "wire_shoot");
        CameraKick.add(-0.8F, h == 0 ? 0.5F : -0.5F, h == 0 ? 0.8F : -0.8F);
    }

    private static void anim(LocalPlayer p, String clip) {
        AnimDispatch.handle(new AnimPayload(p.getId(), NkId.of(clip), 1F, false));
    }

    private static void tell(LocalPlayer p, String key) {
        p.displayClientMessage(Component.translatable(key), true);
    }

    /** サーバーが認めなかった・切った */
    public static void refused(int h) {
        LocalPlayer p = Minecraft.getInstance().player;
        if (p != null && LINES[h].on) cut(p, h, true, false);
    }

    /** 糸だけを終わらせる */
    private static void cut(LocalPlayer p, int h, boolean snapped, boolean report) {
        Line l = LINES[h];
        if (!l.on) return;
        l.on = l.attached = false;
        sinceRelease = 0;
        Wires.release(p, h, snapped);
        if (report) PacketDistributor.sendToServer(new WireNet.Release((byte) h, (byte) -1));
        if (!any() && MoveEngine.state() == MoveState.SWING) {
            flight = true;
            MoveEngine.momentum = true;
            MoveEngine.setState(MoveState.WIRE_AIR);
        }
    }

    /** ほかの動き（瞬身・術の突進・拘束）に移る。姿はつけない */
    static void drop(LocalPlayer p) {
        for (int h = 0; h < 2; h++) cut(p, h, false, true);
        bow = false;
    }

    /** 自分から離す。勢いのまま、少し上へ押し上げて飛び出す */
    private static void release(LocalPlayer p, boolean style) {
        boolean swung = MoveEngine.state() == MoveState.SWING && !p.onGround();
        boolean dived = false;
        Vec3 v = p.getDeltaMovement(), mid = Vec3.ZERO;
        int n = 0;
        for (Line l : LINES) {
            if (!l.on) continue;
            dived |= l.kind == WireKind.ENTITY;
            if (l.attached) {
                mid = mid.add(l.at);
                n++;
            }
        }
        WireStyle s = null;
        if (swung && n > 0 && !dived) {
            Vec3 look = p.getLookAngle();
            if (bow) {
                double c = bowCharge();
                Vec3 dir = mid.scale(1.0 / n).subtract(WireRules.grip(p)).normalize().scale(0.55).add(look.scale(0.6)).normalize();
                v = dir.scale(cap(0.75 + 1.15 * c)).add(0, 0.10 + 0.12 * c, 0);
                s = WireStyle.SPREAD;
                CameraKick.fov(0.10F, 8);
                WireFx.sling(p, dir, (float) c);
            } else {
                double speed = v.length();
                Vec3 flat = new Vec3(v.x, 0, v.z);
                // 上り際に離すほど大きく押し上がる。下りの途中で離しても、勢いは失わない
                double lift = v.y > 0.1 ? 0.20 : 0.10;
                v = v.scale(1.05).add(flat.lengthSqr() > 1.0E-4 ? flat.normalize().scale(0.05) : Vec3.ZERO).add(0, lift, 0);
                if (v.length() > cap(9)) v = v.normalize().scale(cap(9));
                if (speed > 0.42 && height(p) > 2.5) s = pick(v);
            }
            p.setDeltaMovement(v);
            MoveEngine.launched();
        }
        byte code = (byte) (s == null || !style && s != WireStyle.SPREAD ? -1 : s.ordinal());
        for (int h = 0; h < 2; h++) {
            Line l = LINES[h];
            if (!l.on) continue;
            l.on = l.attached = false;
            Wires.release(p, h, false);
            PacketDistributor.sendToServer(new WireNet.Release((byte) h, code));
        }
        bow = false;
        sinceRelease = 0;
        if (swung) {
            flight = true;
            MoveEngine.momentum = true;
            MoveEngine.setState(MoveState.WIRE_AIR);
            if (code >= 0) anim(p, s.clip);
            WireFx.leave(p, v);
        }
    }

    private static double height(LocalPlayer p) {
        return WallProbe.groundBelow(p, p.getBoundingBox(), 3);
    }

    /** 高く上がる時は前宙か大の字、横へ流れる時はひねり。同じ姿が続かないように回す */
    private static WireStyle pick(Vec3 v) {
        styleCount++;
        if (v.y > 0.62) return (styleCount & 1) == 0 ? WireStyle.SPREAD : WireStyle.FLIP;
        return switch (styleCount % 3) {
            case 0 -> WireStyle.TWIST;
            case 1 -> WireStyle.FLIP;
            default -> WireStyle.SPREAD;
        };
    }

    private static double cap(double v) {
        return Math.min(v, MobilityConfig.wireSpeed());
    }

    // ------------------------------------------------------------ 移動（MoveEngine から毎tick）

    /** 糸が体を動かしたら true */
    static boolean step(LocalPlayer p, Vec3 v, boolean ground) {
        sinceRelease++;
        if (ground || p.isInWater() || Mobility.onWall(p)) {
            pegs = 0;
            if (sinceRelease > 2) flight = false;
        }
        if (!any()) return false;
        for (int h = 0; h < 2; h++) line(p, LINES[h], h, ground);
        if (!any()) return false;
        Line main = null;
        for (Line l : LINES) if (l.on && l.attached && (main == null || l.age < main.age)) main = l;
        if (main == null) return false;
        if (main.age == 0) { // このtickに掛かった: 蹴り出した勢いから始める
            v = p.getDeltaMovement();
            ground = p.onGround();
        }
        if (MoveClientConfig.WIRE_TOGGLE.get()) {
            // 切替式では、跳躍キーの短い一押しで離す
            if (MoveEngine.jumpHeld) tapTicks++;
            else {
                if (tapTicks > 0 && tapTicks < 5 && main.age > 4) {
                    tapTicks = 0;
                    release(p, true);
                    return false;
                }
                tapTicks = 0;
            }
        }
        if (main.kind == WireKind.ENTITY) return dive(p, v, main);
        if (bow && LINES[0].attached && LINES[1].attached) return aim(p, v);
        return swing(p, v, main, ground);
    }

    /** 糸1本の世話: 届く・切れる・角に掛かる */
    private static void line(LocalPlayer p, Line l, int h, boolean ground) {
        if (!l.on) return;
        l.age++;
        Entity t = l.kind == WireKind.ENTITY ? p.level().getEntity(l.entity) : null;
        if (l.kind == WireKind.ENTITY) {
            if (!(t instanceof LivingEntity e) || !e.isAlive()) {
                cut(p, h, false, true);
                return;
            }
            l.at = WireRules.chest(e);
        } else if (l.kind == WireKind.BLOCK && !WireRules.holds(p.level(), l.block)) {
            cut(p, h, true, true); // つかまっていたブロックが動いた・壊れた
            return;
        }
        if (!l.attached) {
            if (--l.fly > 0) return;
            l.attached = true;
            l.age = 0;
            grab(p, l, h, ground);
            return;
        }
        if (l.kind == WireKind.BLOCK) corner(p, l, h);
    }

    /** 鉤が掛かった */
    private static void grab(LocalPlayer p, Line l, int h, boolean ground) {
        Vec3 grip = WireRules.grip(p);
        l.pivot = l.kind == WireKind.ENTITY ? l.at : centre(p, l);
        l.len = l.goal = Math.max(MIN_LEN, grip.distanceTo(l.pivot));
        reelTicks = tapTicks = stuck = 0;
        if (l.kind == WireKind.ENTITY) {
            if (p.level().getEntity(l.entity) instanceof LivingEntity t && WireRules.light(t)) {
                CameraKick.add(1.6F, -1.2F, -1.4F);
                return;
            }
            MoveEngine.setState(MoveState.SWING);
            return;
        }
        // 掛け替えなら、前の手はここで離れる
        if (!bow) for (int o = 0; o < 2; o++) if (o != h) cut(p, o, false, true);
        MoveEngine.airReset(l.kind == WireKind.BLOCK);
        MoveEngine.setState(MoveState.SWING);
        MoveEngine.momentum = true;
        // 弧の底で足が地面をこすらない長さまで、振られながら自動で縮める
        Vec3 d = l.at.subtract(grip), dir = new Vec3(d.x, 0, d.z);
        double room = l.at.y - WireRules.GRIP - 2.3, crown = room - floor(p, dir, CollisionContext.empty());
        // 梢の上を渡る。ただし枝葉がすぐ下まで茂る並木では、弧が潰れるので、葉を抜けて地面の上を大きく振る
        l.goal = Mth.clamp(crown >= 9 ? crown : Math.min(9, room - floor(p, dir, LeafPass.PIERCE)), 3.5, l.len);
        if (ground) { // 立ったまま放った: 地を蹴って弧に乗る
            Vec3 flat = dir.lengthSqr() > 0.01 ? dir.normalize() : Vec3.ZERO;
            Vec3 v = p.getDeltaMovement();
            l.haul = 8;
            p.setDeltaMovement(v.x + flat.x * 0.26, 0.46, v.z + flat.z * 0.26);
            p.setOnGround(false);
            MoveEngine.launched();
        }
    }

    /** 弧の通り道で、一番高い足場の高さ */
    private static double floor(LocalPlayer p, Vec3 dir, CollisionContext seen) {
        double floor = -1.0E9;
        for (int i = 0; i <= 4; i++) {
            Vec3 q = p.position().add(dir.scale(i * 0.4)).add(0, 1, 0);
            BlockHitResult r = p.level().clip(new ClipContext(q, q.add(0, -60, 0), ClipContext.Block.COLLIDER, ClipContext.Fluid.ANY, seen));
            if (r.getType() != HitResult.Type.MISS && r.getLocation().y < q.y - 0.01) floor = Math.max(floor, r.getLocation().y);
        }
        return floor;
    }

    /** いまの進みたい向きから見て、鉤の先の横のずれを三割まで詰めた点 */
    private static Vec3 centre(LocalPlayer p, Line l) {
        Vec3 v = p.getDeltaMovement(), dir = MoveEngine.wish.lengthSqr() > 1.0E-4 ? MoveEngine.wish : Vec3.directionFromRotation(0, p.getYRot());
        dir = dir.normalize().scale(0.6).add(new Vec3(v.x, 0, v.z));
        if (dir.lengthSqr() < 1.0E-4) return l.at;
        dir = dir.normalize();
        Vec3 d = l.at.subtract(WireRules.grip(p));
        double side = d.x * -dir.z + d.z * dir.x;
        return l.at.add(dir.z * side * 0.72, 0, -dir.x * side * 0.72);
    }

    /** 速さを保ったまま、水平の向きを行きたい方へ少しずつ回す */
    private static Vec3 steer(Vec3 v, double max) {
        Vec3 w = MoveEngine.wish;
        double h = v.horizontalDistance();
        if (w.lengthSqr() < 1.0E-4 || h < 0.2) return v;
        double turn = Mth.wrapDegrees(Math.toDegrees(Math.atan2(w.z, w.x) - Math.atan2(v.z, v.x)));
        if (Math.abs(turn) > 110) return v; // 戻りたい時は、振り子が返るのに任せる
        double a = Math.toRadians(Mth.clamp(turn * 0.22, -max, max)), c = Math.cos(a), s = Math.sin(a);
        return new Vec3(v.x * c - v.z * s, v.y, v.x * s + v.z * c);
    }

    /** 糸が建物の角に触れたら、そこを新しい支点にする */
    private static void corner(LocalPlayer p, Line l, int h) {
        Vec3 grip = WireRules.grip(p);
        if (WireSearch.clear(p, grip, l.at)) return;
        BlockHitResult r = p.level().clip(new ClipContext(grip, l.at, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, LeafPass.PIERCE));
        Vec3 at = r.getLocation().add(Vec3.atLowerCornerOf(r.getDirection().getNormal()).scale(0.08));
        double cut = at.distanceTo(l.at);
        if (cut < 0.5) return;
        if (++l.bends > 5 || at.distanceTo(grip) < 1.6 || at.y < grip.y - 0.5) {
            cut(p, h, true, true);
            return;
        }
        l.at = at;
        l.block = r.getBlockPos();
        l.pivot = centre(p, l);
        l.len = Math.max(MIN_LEN, l.pivot.distanceTo(grip));
        l.goal = Math.max(MIN_LEN, Math.min(l.goal, l.len));
        Wires.bend(p, h, at);
        PacketDistributor.sendToServer(new WireNet.Shot((byte) h, WireKind.BEND, l.at, l.block, -1));
    }

    // ------------------------------------------------------------ 振り子

    private static boolean swing(LocalPlayer p, Vec3 v, Line l, boolean ground) {
        int h = l == LINES[0] ? 0 : 1;
        Vec3 grip = WireRules.grip(p);
        double was = grip.distanceTo(l.pivot);
        l.pivot = l.pivot.lerp(centre(p, l), 0.18);
        Vec3 r = grip.subtract(l.pivot);
        double d = Math.max(r.length(), 0.01);
        l.len = Math.max(MIN_LEN, l.len + d - was); // 中心が動いた分は、糸を引かずに長さで受ける
        double before = l.len;
        v = steer(v, 4.5);
        boolean reel = MoveEngine.jumpHeld && !(MoveClientConfig.WIRE_TOGGLE.get() && tapTicks < 5);
        reelTicks = reel ? reelTicks + 1 : 0;
        MoveEngine.jumpBuffer = 0;
        if (reel) {
            l.len = Math.max(MIN_LEN, l.len - Math.min(0.62, 0.16 + reelTicks * 0.06));
            l.goal = Math.min(l.goal, l.len);
        } else if (MoveEngine.sneakHeld) {
            l.len = l.goal = Math.min(MobilityConfig.wireRange(), l.len + 0.42);
        } else if (l.len > l.goal) {
            l.len = Math.max(l.goal, l.len - Mth.clamp((l.len - l.goal) * 0.20, 0.10, Math.max(0.75, -v.y)));
        }
        if (l.haul > 0) { // 地を蹴った直後: 糸に引かれて斜め上へ浮き、そのまま弧へ入る
            if (--l.haul < 6 && ground || MoveEngine.sneakHeld) l.haul = 0;
            Vec3 pull = r.scale(-1 / d);
            Vec3 m = v.add(pull.scale(0.075)).add(MoveEngine.wish.scale(0.03));
            MoveEngine.setState(MoveState.SWING);
            MoveEngine.momentum = true;
            Vec3 from = p.position();
            p.setDeltaMovement(m);
            p.move(MoverType.SELF, m);
            Vec3 got = p.position().subtract(from);
            if (got.distanceToSqr(m) > 1.0E-5) m = slide(p, l, m, got, m);
            p.setDeltaMovement(m.x, m.y - MoveEngine.gravity(p) * 0.6, m.z);
            l.len = Math.min(l.len, Math.max(MIN_LEN, WireRules.grip(p).distanceTo(l.pivot)));
            Wires.feel(p, h, WireRules.grip(p).distanceTo(l.at), 1F);
            Wires.mode(p, true, false);
            return true;
        }
        if (ground && !reel && d <= l.len + 0.05) { // 足がついていて糸が緩い: 普通に歩ける
            Wires.feel(p, h, l.len, 0F);
            Wires.mode(p, false, false);
            return false;
        }
        MoveEngine.setState(MoveState.SWING);
        MoveEngine.momentum = true;
        if (d < MIN_LEN + 0.9 && (reel || v.y > 0.2) && l.age > 4) { // 巻き切った: 縁の上へ飛び出す
            Vec3 up = MoveEngine.wish.scale(0.18);
            p.setDeltaMovement(v.x * 0.7 + up.x, Math.max(v.y, 0.62), v.z * 0.7 + up.z);
            release(p, true);
            return false;
        }

        Vec3 n = r.scale(1 / d);
        double out = v.dot(n);
        boolean taut = d + out > l.len - 0.02;
        Vec3 move, after;
        if (taut) {
            Vec3 t = v.subtract(n.scale(out));
            double s = t.length();
            // 掛かった瞬間、糸に取られる分の勢いは弧の向きへ移す
            if (l.age <= 2 && s > 0.12) s = Math.max(s, Math.min(v.length() * 0.96, s * 1.5));
            t = s > 1.0E-4 ? t.normalize() : Vec3.ZERO;
            // 漕ぎ: 弧に沿った成分だけが効く
            Vec3 push = MoveEngine.wish.subtract(n.scale(MoveEngine.wish.dot(n))).scale(0.024);
            Vec3 vel = t.scale(s).add(push);
            if (MoveEngine.forward > 0 && vel.y < 0.05 && s < 0.9) vel = vel.scale(1.012);
            // 手繰るほど腕が短くなり、速く回る（回る勢いは変わらない）
            if (reel && before > l.len) vel = vel.scale(Math.min(1.05, before / l.len));
            s = Math.min(vel.length(), cap(9));
            t = s > 1.0E-4 ? vel.normalize() : Vec3.ZERO;
            double a = s / d, cos = Math.cos(a), sin = Math.sin(a);
            Vec3 n2 = n.scale(cos).add(t.scale(sin));
            double pull = Mth.clamp(d - l.len, -0.2, 1.1), dist = d - Math.max(pull, 0);
            move = l.pivot.add(n2.scale(dist)).subtract(grip);
            after = t.scale(cos).subtract(n.scale(sin)).scale(s).subtract(n2.scale(reel ? Math.max(pull, 0) * 0.75 : Math.max(pull, 0) * 0.25));
        } else {
            move = after = v.add(MoveEngine.wish.scale(0.018));
        }
        Vec3 from = p.position();
        p.setDeltaMovement(move);
        p.move(MoverType.SELF, move);
        Vec3 got = p.position().subtract(from);
        boolean bump = got.distanceToSqr(move) > 1.0E-5;
        if (bump) after = slide(p, l, move, got, after);
        else stuck = 0;
        p.setDeltaMovement(after.x * 0.9985, (after.y - MoveEngine.gravity(p)) * 0.9985, after.z * 0.9985);
        MoveEngine.onWater = false;
        double now = WireRules.grip(p).distanceTo(l.at), loose = Math.max(0, l.len - WireRules.grip(p).distanceTo(l.pivot));
        if (now > MobilityConfig.wireRange() + 6) {
            release(p, true);
            return true;
        }
        Wires.feel(p, h, now + loose, taut ? 1F : Mth.clamp((float) (1 - loose * 0.5), 0F, 0.6F));
        Wires.mode(p, reel && taut && reelTicks > 3 && got.normalize().dot(l.at.subtract(grip).normalize()) > 0.5, false);
        return true;
    }

    /** 壁や地面に当たった: 止まらず、面に沿って流れる */
    private static Vec3 slide(LocalPlayer p, Line l, Vec3 move, Vec3 got, Vec3 after) {
        double before = after.length();
        double x = Math.abs(got.x - move.x) > 1.0E-3 ? 0 : after.x, y = Math.abs(got.y - move.y) > 1.0E-3 ? 0 : after.y, z = Math.abs(got.z - move.z) > 1.0E-3 ? 0 : after.z;
        Vec3 left = new Vec3(x, y, z);
        double keep = left.length();
        if (y == 0 && move.y < 0) l.goal = Math.max(MIN_LEN, Math.min(l.goal, l.len - 0.5)); // 床をこすった: 糸を詰めて浮かせる
        if (got.lengthSqr() < 0.0025) {
            if (++stuck > 8) l.len = l.goal = Math.max(l.len, WireRules.grip(p).distanceTo(l.pivot)); // 引っ掛かったまま引き続けない
        } else stuck = 0;
        if (keep < 1.0E-3) return after.scale(-0.12);
        if (keep > before * 0.45) return left.scale(Math.min(before * 0.93, keep * 1.4) / keep);
        // 正面からぶつかった: 壁を蹴って、余った勢いを上へ逃がす
        double up = Math.min(0.5, before * 0.45);
        return new Vec3((x == 0 ? -Math.signum(move.x) * 0.10 : x), Math.max(y, up), (z == 0 ? -Math.signum(move.z) * 0.10 : z));
    }

    // ------------------------------------------------------------ 両の糸（弓張り）

    private static double bowCharge() {
        double t = Mth.clamp(bowTicks / 16.0, 0, 1);
        return t * (2 - t);
    }

    /** 左右の糸を弦にして、体を後ろへ引いて溜める */
    private static boolean aim(LocalPlayer p, Vec3 v) {
        bowTicks++;
        MoveEngine.setState(MoveState.SWING);
        MoveEngine.jumpBuffer = 0;
        Vec3 mid = LINES[0].at.add(LINES[1].at).scale(0.5), back = WireRules.grip(p).subtract(mid);
        back = new Vec3(back.x, 0, back.z);
        back = back.lengthSqr() > 0.01 ? back.normalize() : p.getLookAngle().scale(-1);
        double c = bowCharge();
        Vec3 move = v.scale(0.72).add(back.scale(0.055 * (1 - c))).add(0, bowTicks < 8 && p.onGround() ? 0.03 : 0, 0);
        move = new Vec3(move.x, Mth.clamp(move.y, -0.12, 0.2), move.z);
        p.setDeltaMovement(move);
        p.move(MoverType.SELF, move);
        for (int h = 0; h < 2; h++) Wires.feel(p, h, WireRules.grip(p).distanceTo(LINES[h].at), 1F);
        Wires.mode(p, false, true);
        if (bowTicks > 60) release(p, true);
        return true;
    }

    // ------------------------------------------------------------ 糸引き

    /** 軽い相手はサーバーが引き寄せる。重い相手へは自分が飛び込み、懐で止まって次の一撃へつなぐ */
    private static boolean dive(LocalPlayer p, Vec3 v, Line l) {
        int h = l == LINES[0] ? 0 : 1;
        if (!(p.level().getEntity(l.entity) instanceof LivingEntity t)) return false;
        double reach = 1.7 + t.getBbWidth() * 0.5;
        if (WireRules.light(t)) {
            Wires.feel(p, h, t.distanceTo(p), 1F);
            if (t.distanceTo(p) < reach + 0.9 || l.age > 20) cut(p, h, false, true);
            return false;
        }
        Vec3 d = WireRules.chest(t).subtract(WireRules.grip(p));
        if (d.length() < reach + 0.4 || l.age > 32) {
            cut(p, h, false, true);
            Vec3 flat = new Vec3(d.x, 0, d.z).normalize();
            p.setDeltaMovement(flat.scale(0.22).add(0, 0.14, 0));
            return false;
        }
        MoveEngine.setState(MoveState.SWING);
        MoveEngine.momentum = true;
        double s = Math.min(Math.min(0.55 + l.age * 0.20, cap(1.75)), Math.max(0.4, d.length() - reach));
        Vec3 move = v.scale(0.25).add(d.normalize().scale(s)).add(0, 0.05, 0);
        if (move.length() > s) move = move.normalize().scale(s);
        p.setDeltaMovement(move);
        p.move(MoverType.SELF, move);
        Wires.feel(p, h, d.length(), 1F);
        Wires.mode(p, true, false);
        return true;
    }

    // ------------------------------------------------------------ 毎tickの終わり

    static void landed() {
        flight = false;
    }

    static void afterTick(LocalPlayer p) {
        if (!MoveEngine.eligible(p) && any()) drop(p);
        int level = NinjaData.of(p).level, need = MobilityConfig.wireLevel();
        if (knownLevel > 0 && knownLevel < need && level >= need && MobilityConfig.wire()) {
            p.displayClientMessage(Component.translatable("msg.ninkai.wire.learned", dev.kiso.ninkai.client.input.NinjaKeys.WIRE.getTranslatedKeyMessage()), false);
        }
        knownLevel = level;
        boolean want = MoveClientConfig.WIRE_MARK.get() && MobilityConfig.wire() && WireRules.learned(p) && MoveEngine.eligible(p) && !ManualWeave.active() && (MoveEngine.airborne() || MoveEngine.running || any());
        if (!want) {
            spot = null;
        } else if (--scanAt <= 0) {
            scanAt = 2;
            WireSearch.Spot e = WireSearch.enemy(p);
            spot = e != null ? e : WireSearch.find(p, next, false);
        }
    }

    static void reset() {
        for (Line l : LINES) l.on = l.attached = false;
        flight = wasDown = bow = false;
        pegs = buffer = 0;
        knownLevel = -1;
        spot = null;
    }
}
