package dev.kiso.ninkai.client.input.move;

import dev.kiso.ninkai.client.anim.AnimDispatch;
import dev.kiso.ninkai.client.fx.FxRegistry;
import dev.kiso.ninkai.fx.FxPayload;
import dev.kiso.ninkai.mobility.MobilityNet.ActionPayload;
import dev.kiso.ninkai.mobility.MoveAction;
import dev.kiso.ninkai.mobility.MoveCues;
import dev.kiso.ninkai.sound.NkSounds;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.PacketDistributor;

/** 自分の動きの演出を先読みで再生し、同じ動きをサーバーへ申告する。 */
public final class MoveFx {
    private MoveFx() {}

    public static void register() {
    }

    static void act(LocalPlayer p, MoveAction action, Vec3 dir, float power) {
        MoveCues.Cue cue = MoveCues.of(p, action, dir, power);
        if (cue.clip() != null) AnimDispatch.handle(MoveCues.anim(p, cue.clip()));
        for (FxPayload fx : cue.fx()) FxRegistry.handle(fx);
        if (cue.sound() != null) NkSounds.play(p.level(), p.position(), cue.sound(), cue.volume(), cue.pitch(), 0.05F);
        PacketDistributor.sendToServer(new ActionPayload(action, dir, power));
    }

    static void wallTouch(LocalPlayer p, Direction wall) {
    }

    static void tick(LocalPlayer p) {
    }
}
