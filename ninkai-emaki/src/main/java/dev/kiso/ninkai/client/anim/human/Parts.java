package dev.kiso.ninkai.client.anim.human;

import java.util.Map;
import java.util.WeakHashMap;
import javax.annotation.Nullable;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.IllagerModel;
import net.minecraft.client.model.Model;
import net.minecraft.client.model.geom.ModelPart;

/** バニラの人型模型の6つの部品 */
public record Parts(ModelPart head, ModelPart body, ModelPart rightArm, ModelPart leftArm, ModelPart rightLeg, ModelPart leftLeg, @Nullable ModelPart hat, @Nullable ModelPart crossed) {
    private static final Map<Model, Parts> ILLAGERS = new WeakHashMap<>();

    static Parts of(HumanoidModel<?> m) {
        return new Parts(m.head, m.body, m.rightArm, m.leftArm, m.rightLeg, m.leftLeg, m.hat, null);
    }

    static Parts of(IllagerModel<?> m) {
        return ILLAGERS.computeIfAbsent(m, k -> {
            ModelPart r = m.root();
            return new Parts(m.getHead(), r.getChild("body"), r.getChild("right_arm"), r.getChild("left_arm"), r.getChild("right_leg"), r.getChild("left_leg"), null, r.getChild("arms"));
        });
    }

    ModelPart[] all() {
        return hat != null ? new ModelPart[] {head, body, rightArm, leftArm, rightLeg, leftLeg, hat}
            : crossed != null ? new ModelPart[] {head, body, rightArm, leftArm, rightLeg, leftLeg, crossed} : new ModelPart[] {head, body, rightArm, leftArm, rightLeg, leftLeg};
    }
}
