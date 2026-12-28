package dev.kiso.ninkai.client.yasha.kenkai;

import dev.kiso.ninkai.client.fx.FxScreen;
import dev.kiso.ninkai.client.input.move.MoveEngine;
import dev.kiso.ninkai.entity.yasha.kenkai.Jiba;
import dev.kiso.ninkai.entity.yasha.kenkai.Moji;
import dev.kiso.ninkai.ninja.MoveState;
import dev.kiso.ninkai.ninja.NinjaStatus;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.MovementInputUpdateEvent;
import net.neoforged.neoforge.common.NeoForge;

/**
 * 地の字が、踏んだ本人の足に効く所。重は跳べず足も重い。滑は氷より滑る。止は歩いては進めず、瞬歩か滑り込みでだけ抜けられる。逆は宙へ落ちる。眠はまぶたが下りる。
 * 移動は本人の側で決まるので、ここで直に足へ入れる。傷と眠りはサーバー（{@code KenJi}）が見る。
 */
final class KenAshi {
    /** 逆さの字で浮く高さ */
    private static final double SORA = 3.7;
    private static Vec3 nagare = Vec3.ZERO;
    private static boolean suberu, uku;
    private static float mabuta;
    private static Vec3 was = Vec3.ZERO;

    private KenAshi() {}

    static void register() {
        var before = MoveEngine.carried;
        MoveEngine.carried = p -> before.test(p) || uku;
        NeoForge.EVENT_BUS.addListener(MovementInputUpdateEvent.class, e -> {
            if (e.getEntity() instanceof LocalPlayer p && p == Minecraft.getInstance().player) ashi(p, e.getInput());
        });
        NeoForge.EVENT_BUS.addListener(ClientTickEvent.Post.class, e -> {
            LocalPlayer p = Minecraft.getInstance().player;
            if (p != null && !Minecraft.getInstance().isPaused()) mabuta(p);
        });
    }

    private static void ashi(LocalPlayer p, net.minecraft.client.player.Input in) {
        Jiba j = p.isSpectator() || p.getAbilities().flying ? null : KenMoji.jiba(p.position());
        Moji m = j == null ? null : j.moji();
        if (m != Moji.SUBERU) suberu = false;
        uku = m == Moji.SAKASA;
        if (m == null) return;
        MoveState s = NinjaStatus.of(p).move;
        boolean nukeru = s == MoveState.DASH || s == MoveState.SLIDE;
        Vec3 v = p.getDeltaMovement();
        switch (m) {
            case OMOI -> {
                in.jumping = false;
                in.forwardImpulse *= 0.42F;
                in.leftImpulse *= 0.42F;
                if (!nukeru) p.setDeltaMovement(v.x * 0.8, Math.min(0, v.y) - 0.05, v.z * 0.8);
            }
            case TOMARU -> {
                if (nukeru) return;
                in.forwardImpulse = in.leftImpulse = 0;
                in.jumping = false;
                p.setDeltaMovement(v.x * 0.15, Math.min(0, v.y), v.z * 0.15);
            }
            case SUBERU -> {
                if (nukeru) {
                    suberu = false;
                    return;
                }
                Vec3 h = v.multiply(1, 0, 1), w = Vec3.directionFromRotation(0, p.getYRot());
                Vec3 want = w.scale(in.forwardImpulse).add(w.z * in.leftImpulse, 0, -w.x * in.leftImpulse);
                if (!suberu) {
                    // 踏み込んだ向きへ、足が取られる
                    suberu = true;
                    nagare = h.length() > 0.05 ? h.normalize().scale(Mth.clamp(h.length() * 1.4, 0.20, 0.42)) : want.lengthSqr() > 0.01 ? want.normalize().scale(0.16) : Vec3.ZERO;
                }
                if (p.horizontalCollision) nagare = nagare.scale(-0.35);
                nagare = nagare.scale(0.988).add(want.scale(0.013));
                if (nagare.length() > 0.46) nagare = nagare.normalize().scale(0.46);
                in.forwardImpulse = in.leftImpulse = 0;
                p.setDeltaMovement(nagare.x, v.y, nagare.z);
            }
            case SAKASA -> {
                // 上へ落ちる。上まで行けば、漂う
                double top = j.at().y + SORA, d = top - p.getY(), up = d > 0.5 ? Math.min(0.42, v.y + 0.075) : d * 0.16 + 0.03 * Mth.sin(p.tickCount * 0.12F);
                in.jumping = false;
                p.setDeltaMovement(v.x * 0.94, up, v.z * 0.94);
                p.fallDistance = 0;
                p.setOnGround(false);
            }
            default -> { }
        }
    }

    /** 眠の字の上で立ち止まっていると、まぶたが下りてくる。足を動かせば、また開く */
    private static void mabuta(LocalPlayer p) {
        boolean nemui = KenMoji.at(p.position()) == Moji.NEMURU, tatsu = p.position().distanceToSqr(was) < 0.002;
        was = p.position();
        mabuta = Mth.clamp(mabuta + (nemui ? tatsu ? 1 / 44F : 1 / 90F : -1 / 16F), 0, 1);
        if (mabuta > 0.02F && p.tickCount % 3 == 0) {
            // 落ちかけては、はっと開く
            float iki = 0.5F + 0.5F * Mth.sin(p.tickCount * 0.21F);
            FxScreen.vignette(0x04050E, Mth.clamp(mabuta * (0.75F + 0.45F * iki), 0, 1), 3, 9);
            if (mabuta > 0.5F) FxScreen.wave(0.25F * mabuta, 3, 9);
        }
    }
}
