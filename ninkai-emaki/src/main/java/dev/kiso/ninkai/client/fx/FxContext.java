package dev.kiso.ninkai.client.fx;

import dev.kiso.ninkai.fx.FxPayload;
import javax.annotation.Nullable;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

/** レシピに渡される発火情報。FXエンジン担当が便利メソッドを足していく。 */
public class FxContext {
    public final FxPayload raw;
    public final ClientLevel level;
    public final Vec3 pos;
    public final Vec3 dir;
    public final Vec3 target;
    public final float scale;
    public final RandomSource random;

    public FxContext(FxPayload p) {
        this.raw = p;
        this.level = Minecraft.getInstance().level;
        this.pos = p.pos();
        this.dir = p.dir();
        this.target = p.target();
        this.scale = p.scale();
        this.random = RandomSource.create(p.seed());
    }

    @Nullable
    public Entity entity() {
        return raw.entityId() < 0 ? null : level.getEntity(raw.entityId());
    }

    @Nullable
    public Entity targetEntity() {
        return raw.targetId() < 0 ? null : level.getEntity(raw.targetId());
    }

    public float param(int i, float fallback) {
        return i < raw.params().length ? raw.params()[i] : fallback;
    }

    /** 送信側が color を指定していなければ fallback */
    public int color(int fallback) {
        return raw.color() == -1 ? fallback : raw.color();
    }
}
