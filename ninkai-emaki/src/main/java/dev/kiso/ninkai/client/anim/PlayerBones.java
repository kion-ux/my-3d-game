package dev.kiso.ninkai.client.anim;

import dev.kiso.ninkai.client.anim.fp.FirstPerson;
import dev.kiso.ninkai.client.anim.human.HumanAnimator;
import dev.kiso.ninkai.client.anim.human.PlayerPoser;
import dev.kiso.ninkai.client.anim.rig.Pose;
import dev.kiso.ninkai.client.anim.rig.Rig;
import dev.kiso.ninkai.client.fx.FxAnchor;
import dev.kiso.ninkai.client.fx.FxPose;
import dev.kiso.ninkai.client.model.BoneSource;
import dev.kiso.ninkai.client.model.BoneSources;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/** プレイヤーの骨の位置を、モデルやエフェクトの担当へ答える */
final class PlayerBones implements BoneSource {
    private PlayerBones() {}

    static void register() {
        BoneSources.register(e -> e instanceof AbstractClientPlayer, new PlayerBones());
        FxAnchor.addSource(PlayerBones::anchor);
    }

    @Override
    public boolean bone(Entity entity, String bone, float partial, Matrix4f out) {
        boolean mouth = bone.equals("mouth");
        int i = Rig.index(mouth ? "head" : bone);
        if (i < 0) return false;
        Pose p = PlayerPoser.pose((AbstractClientPlayer) entity, partial);
        out.translation(p.wpos[i]).rotate(p.wrot[i]);
        if (mouth) out.translate(0F, 2F, -4.6F);
        return true;
    }

    /** エフェクトの付け先。自分の一人称では、画面に見えている手の位置（視点座標）を返す */
    private static boolean anchor(Entity entity, String bone, float partial, FxPose out) {
        if (!(entity instanceof AbstractClientPlayer p) || HumanAnimator.peek(p) == null) return false;
        if (FxAnchor.firstPerson(p)) return FirstPerson.anchor(bone, out);
        boolean palms = bone.equals("palms");
        Pose pose = PlayerPoser.pose(p, partial);
        Vector3f v = new Vector3f(), d = new Vector3f();
        if (palms) {
            // 両腕の先の真ん中
            for (int h = 0; h < 2; h++) v.add(pose.tip(h, new Vector3f()));
            v.mul(0.5F);
            pose.wrot[Rig.CHEST].transform(d.set(0F, 0F, -1F));
        } else {
            boolean mouth = bone.equals("mouth"), eyes = bone.equals("eyes");
            int i = Rig.index(mouth || eyes ? "head" : bone);
            if (i < 0) return false;
            if (i == Rig.HAND_R || i == Rig.HAND_L) {
                // 腕の先と、腕の指す向き
                pose.tip(i == Rig.HAND_R ? 0 : 1, v);
                pose.wrot[i - 1].transform(d.set(0F, -1F, 0F));
            } else {
                pose.wrot[i].transform(v.set(0F, mouth ? 2F : eyes ? 4F : 0F, mouth ? -4.8F : eyes ? -4.2F : 0F)).add(pose.wpos[i]);
                pose.wrot[i].transform(d.set(0F, 0F, -1F));
            }
        }
        Matrix4f root = new Matrix4f();
        PlayerPoser.root(p, partial, root);
        root.transformPosition(v);
        root.transformDirection(d);
        Vec3 feet = p.getPosition(partial);
        out.set(false, feet.x + v.x, feet.y + v.y, feet.z + v.z).look(d.x, d.y, d.z);
        return true;
    }

    @Override
    public void root(Entity entity, float partial, Matrix4f out) {
        PlayerPoser.root((AbstractClientPlayer) entity, partial, out);
    }
}
