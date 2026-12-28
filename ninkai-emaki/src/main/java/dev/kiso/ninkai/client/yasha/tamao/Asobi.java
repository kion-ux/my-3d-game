package dev.kiso.ninkai.client.yasha.tamao;

import dev.kiso.ninkai.client.input.move.MoveEngine;
import dev.kiso.ninkai.entity.yasha.tamao.Sora;
import dev.kiso.ninkai.entity.yasha.tamao.Tedutsu;
import javax.annotation.Nullable;
import net.minecraft.client.player.Input;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.MovementInputUpdateEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

/**
 * 玉緒と空で遊ぶための、本人の手元の動き。昇る灯籠に立つ・逆さ花火で落ちながら舵を取る・手筒の勢いで押される。
 * 当たりはサーバーが {@link Sora} の同じ式で見るので、ここは足場と体だけを受け持つ。
 */
final class Asobi {
    /** 昇り灯籠の真ん中と、昇りはじめてからの時 */
    @Nullable private static Vec3 tourou, sora;
    private static int nobori, sagari, hop, osu, dan;
    private static boolean notteru, ochiteru;
    private static double vx, vz;

    private Asobi() {}

    static void register() {
        var before = MoveEngine.carried;
        MoveEngine.carried = q -> before.test(q) || ochiteru;
        NeoForge.EVENT_BUS.addListener(MovementInputUpdateEvent.class, Asobi::input);
        NeoForge.EVENT_BUS.addListener(PlayerTickEvent.Post.class, e -> {
            if (notteru && hop <= 0 && e.getEntity() instanceof LocalPlayer p && p.isLocalPlayer()) p.setOnGround(true);
        });
    }

    /** 灯籠が昇りはじめる（wait tick 後） */
    static void noboru(Vec3 center, int wait) {
        tourou = center;
        nobori = -wait;
    }

    /** 空高くから落ちはじめる（wait tick 後まで、宙で止まる） */
    static void ochiru(Vec3 center, int wait) {
        sora = center;
        sagari = -wait;
        vx = vz = 0;
    }

    static boolean ochiteru() {
        return ochiteru;
    }

    /** いまの、灯籠の時 */
    static int nobori() {
        return nobori;
    }

    static void owaru() {
        tourou = sora = null;
        notteru = ochiteru = false;
    }

    /** 手筒が噴いている間、逆へ押される */
    static void osu(int d, int ticks) {
        dan = d;
        osu = ticks;
    }

    /** ハネで、跳ね上がる */
    static void haneru() {
        LocalPlayer p = net.minecraft.client.Minecraft.getInstance().player;
        if (p == null) return;
        Vec3 v = p.getDeltaMovement(), f = p.getLookAngle();
        p.setDeltaMovement(v.x - f.x * 0.35, Math.max(v.y, 0) * 0.4 + 0.62, v.z - f.z * 0.35);
    }

    private static boolean dame(Player p) {
        return !p.isAlive() || p.isPassenger() || p.isSpectator() || p.getAbilities().flying || p.isFallFlying();
    }

    private static void input(MovementInputUpdateEvent e) {
        if (!(e.getEntity() instanceof LocalPlayer p) || !p.isLocalPlayer()) return;
        if (osu > 0) {
            osu--;
            Vec3 f = p.getLookAngle(), v = p.getDeltaMovement();
            double k = Tedutsu.OSU[dan], h = p.onGround() ? 0.045 : k * 0.8, x = v.x - f.x * h, z = v.z - f.z * h, y = v.y - f.y * k, l = Math.hypot(x, z);
            if (l > 0.62) {
                x *= 0.62 / l;
                z *= 0.62 / l;
            }
            p.setDeltaMovement(x, Mth.clamp(y, -1.2, 0.46), z);
            if (y > -0.5) p.resetFallDistance();
        }
        if (tourou != null) {
            nobori++;
            noru(p, e.getInput());
        } else notteru = false;
        if (sora != null) {
            sagari++;
            oriru(p, e.getInput());
        } else ochiteru = false;
    }

    /** 灯籠の上の面に、足を付ける */
    private static void noru(LocalPlayer p, Input in) {
        if (hop > 0) hop--;
        if (nobori < 0 || dame(p) || hop > 0) {
            notteru = false;
            return;
        }
        Vec3 v = p.getDeltaMovement();
        int best = -1;
        double off = 0;
        for (int i = 0; i < Sora.TOUROU; i++) {
            Vec3 t = Sora.tourou(tourou, i, nobori);
            double y = t.y - p.getY();
            // ひと巡りして地へ戻る灯籠には、付いて行かない
            if (Math.abs(p.getX() - t.x) > Sora.NORU + 0.22 || Math.abs(p.getZ() - t.z) > Sora.NORU + 0.22 || t.y < tourou.y + 0.2) continue;
            if (y > (notteru ? 0.45 : 0.16) || y < (notteru ? -0.45 : Math.min(-0.30, v.y - 0.10)) || v.y > 0.12 && !notteru) continue;
            if (best < 0 || y > off) {
                best = i;
                off = y;
            }
        }
        notteru = best >= 0;
        if (!notteru) return;
        p.resetFallDistance();
        if (in.jumping) {
            hop = 6;
            p.setOnGround(true);
            return;
        }
        Vec3 a = Sora.tourou(tourou, best, nobori), b = Sora.tourou(tourou, best, nobori + 1);
        p.setOnGround(true);
        p.setDeltaMovement(v.x + (b.x - a.x) * 0.45, Mth.clamp(off + (b.y - a.y), -0.4, 0.5), v.z + (b.z - a.z) * 0.45);
    }

    /** 両手を広げて落ちる。前後左右で舵を取る */
    private static void oriru(LocalPlayer p, Input in) {
        double h = p.getY() - sora.y;
        if (dame(p) || sagari > 0 && (h < Sora.sou(Sora.SOU - 1) - 2.2 || p.onGround()) || sagari > 400) {
            if (ochiteru) p.setDeltaMovement(vx, -0.34, vz);
            sora = null;
            ochiteru = false;
            return;
        }
        // 運ばれてくるまでは、待つ
        if (h < Sora.TAKASA - 6 && !ochiteru) return;
        ochiteru = true;
        float yaw = p.getYRot() * Mth.DEG_TO_RAD, s = Mth.sin(yaw), c = Mth.cos(yaw);
        double wx = in.leftImpulse * c - in.forwardImpulse * s, wz = in.forwardImpulse * c + in.leftImpulse * s, l = Math.hypot(wx, wz);
        if (l > 1) {
            wx /= l;
            wz /= l;
        }
        vx = Mth.lerp(0.17, vx, wx * Sora.KAJI);
        vz = Mth.lerp(0.17, vz, wz * Sora.KAJI);
        double r = Math.hypot(p.getX() - sora.x, p.getZ() - sora.z);
        if (r > 13) {
            vx -= (p.getX() - sora.x) / r * 0.05;
            vz -= (p.getZ() - sora.z) / r * 0.05;
        }
        p.setDeltaMovement(sagari < 0 ? 0 : vx, sagari < 0 ? 0 : -Sora.OCHIRU, sagari < 0 ? 0 : vz);
        p.resetFallDistance();
        in.forwardImpulse = in.leftImpulse = 0;
        in.jumping = in.shiftKeyDown = false;
    }
}
