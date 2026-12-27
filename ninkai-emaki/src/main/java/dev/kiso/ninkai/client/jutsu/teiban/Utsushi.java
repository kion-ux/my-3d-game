package dev.kiso.ninkai.client.jutsu.teiban;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.kiso.ninkai.client.anim.human.HumanAnimator;
import dev.kiso.ninkai.ninja.MoveState;
import dev.kiso.ninkai.ninja.NinjaStatus;
import dev.kiso.ninkai.util.NkId;
import java.util.Collections;
import java.util.Set;
import java.util.WeakHashMap;
import javax.annotation.Nullable;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.player.RemotePlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.RenderNameTagEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.util.TriState;

/** 本人の写し。姿も得物も同じ人形で、世界には居ない（狙えず、ぶつからず、名札も出ない）。動かす側が毎tick {@link #ugoku} を呼び、FxNode の solid で {@link #egaku} を呼ぶ。 */
final class Utsushi {
    private static final Set<Entity> IRU = Collections.newSetFromMap(new WeakHashMap<>());
    private static int ban = -760000;
    /** 本物の名札も、写しが出ている間は隠す（見分けが付いてしまう） */
    static final Set<Entity> KAKUSU = Collections.newSetFromMap(new WeakHashMap<>());

    final LivingEntity e;
    private final NinjaStatus st;
    @Nullable private String kamae;

    private Utsushi(LivingEntity e, LivingEntity moto) {
        this.e = e;
        st = NinjaStatus.of(e);
        NinjaStatus was = NinjaStatus.of(moto);
        st.ninjaMode = true;
        st.back = was.back;
        st.backInk = was.backInk;
        st.carry = was.carry;
        st.cloak = was.cloak;
    }

    static void init() {
        NeoForge.EVENT_BUS.addListener(RenderNameTagEvent.class, ev -> {
            if (IRU.contains(ev.getEntity()) || KAKUSU.contains(ev.getEntity())) ev.setCanRender(TriState.FALSE);
        });
    }

    /** 写しを1人作る。作れない相手なら null */
    @Nullable
    static Utsushi of(LivingEntity moto) {
        LivingEntity e;
        if (moto instanceof AbstractClientPlayer p) e = new RemotePlayer((ClientLevel) p.level(), p.getGameProfile());
        else if (moto.getType().create(moto.level()) instanceof LivingEntity l) e = l;
        else return null;
        var look = moto.getEntityData().getNonDefaultValues();
        if (look != null) e.getEntityData().assignValues(look);
        e.setId(ban--);
        if (ban < -790000) ban = -760000;
        e.setSilent(true);
        e.setPose(Pose.STANDING);
        for (EquipmentSlot s : EquipmentSlot.values()) if (e.canUseSlot(s) || moto instanceof AbstractClientPlayer) e.setItemSlot(s, moto.getItemBySlot(s).copy());
        IRU.add(e);
        Utsushi u = new Utsushi(e, moto);
        u.oku(moto.position(), moto.yBodyRot);
        return u;
    }

    /** いきなりそこへ置く */
    void oku(Vec3 p, float yaw) {
        e.setPos(p);
        muku(yaw, 360);
        e.setOldPosAndRot();
        e.yBodyRotO = e.yBodyRot;
        e.yHeadRotO = e.yHeadRot;
    }

    private void muku(float yaw, float most) {
        float y = Mth.approachDegrees(e.yBodyRot, yaw, most);
        e.setYRot(y);
        e.yBodyRot = y;
        e.yHeadRot = y;
    }

    /** 1tickぶん動く */
    void ugoku(Vec3 p, float yaw, float pitch, boolean ground, MoveState move) {
        e.setOldPosAndRot();
        e.yBodyRotO = e.yBodyRot;
        e.yHeadRotO = e.yHeadRot;
        Vec3 d = p.subtract(e.position());
        e.setPos(p);
        e.setDeltaMovement(d);
        muku(yaw, 50);
        e.setXRot(pitch);
        e.setOnGround(ground);
        e.walkAnimation.update(ground ? Math.min(1, (float) d.horizontalDistance() * 4) : 0, 0.4F);
        e.tickCount++;
        st.move = move;
        HumanAnimator.tickPlayer(e);
    }

    /** 術の1コマで固める（本人と同じ形で割れて出る時） */
    void katameru(@Nullable String clip, float time) {
        HumanAnimator.of(e).freeze(e, null, clip == null ? null : NkId.of(clip), time);
    }

    void enjiru(String clip, float speed) {
        tomeru();
        HumanAnimator.of(e).play(e, NkId.of(clip), speed);
    }

    /** 輪の構えに入る。{@link #tomeru} まで続く */
    void kamaeru(String clip) {
        enjiru(clip, 0.85F + 0.3F * e.getRandom().nextFloat());
        kamae = clip;
    }

    void tomeru() {
        if (kamae != null) HumanAnimator.of(e).stop(HumanAnimator.resolve(NkId.of(kamae)));
        kamae = null;
    }

    void egaku(PoseStack ps, MultiBufferSource buffers, float partial) {
        Minecraft mc = Minecraft.getInstance();
        var cam = mc.gameRenderer.getMainCamera();
        Vec3 o = e.getPosition(partial).subtract(cam.getPosition());
        double far = o.length(), front = o.x * cam.getLookVector().x + (o.y + 1) * cam.getLookVector().y + o.z * cam.getLookVector().z;
        if (far > 96 || far > 4 && front < 0) return;
        var disp = mc.getEntityRenderDispatcher();
        disp.render(e, o.x, o.y, o.z, Mth.rotLerp(partial, e.yRotO, e.getYRot()), partial, ps, buffers, disp.getPackedLightCoords(e, partial));
    }
}
