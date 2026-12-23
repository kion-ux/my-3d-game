package dev.kiso.ninkai.client.fx;

import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/** 場所と向き。{@code view} が真なら一人称の視点座標（右+X 上+Y 奥-Z、ブロック単位）、偽ならワールド座標。+Z が正面。 */
public final class FxPose {
    public boolean view;
    public double x, y, z;
    public final Quaternionf rot = new Quaternionf();

    public FxPose set(boolean view, double x, double y, double z) {
        this.view = view;
        this.x = x;
        this.y = y;
        this.z = z;
        rot.identity();
        return this;
    }

    public Vec3 pos() {
        return new Vec3(x, y, z);
    }

    public Vec3 forward() {
        Vector3f v = rot.transform(new Vector3f(0, 0, 1));
        return new Vec3(v.x, v.y, v.z);
    }

    /** +Z を dir へ向ける */
    public FxPose look(double dx, double dy, double dz) {
        rot.identity().rotateY((float) Math.atan2(dx, dz)).rotateX((float) -Math.atan2(dy, Math.sqrt(dx * dx + dz * dz)));
        return this;
    }
}
