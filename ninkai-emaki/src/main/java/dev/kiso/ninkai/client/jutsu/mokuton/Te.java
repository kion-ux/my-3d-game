package dev.kiso.ninkai.client.jutsu.mokuton;

import dev.kiso.ninkai.client.fx.Curve;
import dev.kiso.ninkai.client.fx.FxAnchor;
import dev.kiso.ninkai.client.fx.FxContext;
import dev.kiso.ninkai.client.fx.FxDraw;
import dev.kiso.ninkai.client.fx.FxPath;
import dev.kiso.ninkai.client.fx.FxPose;
import dev.kiso.ninkai.client.fx.FxRamp;
import dev.kiso.ninkai.client.fx.FxStyle;
import dev.kiso.ninkai.client.jutsu.CoreCurve;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

/** 木遁の小道具箱: 場所の割り出し、芽、土ぼこり */
final class Te {
    static final FxRamp WAKABA = FxRamp.stops(0F, 0x1E4A16, 0.30F, 0x4B9426, 0.58F, 0x8CCB3E, 0.82F, 0xD0EF7C, 1F, 0xFBFFD8);

    /** 掘り起こした湿った土の煙 */
    static final FxRamp DUST = FxRamp.stops(0F, 0x1C130C, 0.25F, 0x3A2A1C, 0.5F, 0x5C4631, 0.75F, 0x80684C, 1F, 0xA68E6C);

    private static final Mori.Iro HIRU = Mori.Iro.of(0xFFF3DC, 1.05F, 0xA8BCC8, 0x7C7860, 0xD0D8D8, 0, 0x8C96A4, 0x1A1210, 0x5E4230, 0xB48E64).cover(0.55F, 0, 0);
    private static final Mori.Iro YORU = Mori.Iro.of(0x9CB4F0, 0.46F, 0x34426E, 0x1C2440, 0x18214A, 0, 0x6A74A0, 0x0E0C10, 0x342E38, 0x6A6470).cover(0.5F, 0, 0);
    /** 生木の色の幹や枝 */
    static final FxRamp KI = FxRamp.stops(0F, 0x1E130C, 0.3F, 0x4E3522, 0.55F, 0x80593A, 0.8F, 0xB88E5C, 1F, 0xE8CC94);
    /** 枯れた茎と葉 */
    static final FxRamp KARE = FxRamp.stops(0F, 0x24170C, 0.35F, 0x5E4220, 0.65F, 0x9A7438, 0.88F, 0xCCA860, 1F, 0xEAD8A0);
    /** 青葉の粒 */
    static final FxRamp AO = FxRamp.stops(0F, 0x0F2C18, 0.35F, 0x2F7A2C, 0.65F, 0x78BC40, 0.88F, 0xD2EC86, 1F, 0xFCFFE0);

    private Te() {}

    /** いまの空に合わせた、小さな術の木肌の光 */
    static Mori.Iro hi(net.minecraft.client.multiplayer.ClientLevel level) {
        return new Mori.Iro().set(YORU).mix(HIRU, Mth.clamp((level.getSkyDarken(1) - 0.2F) / 0.7F, 0, 1));
    }

    static Vec3 cam() {
        return Minecraft.getInstance().gameRenderer.getMainCamera().getPosition();
    }

    /** 骨の場所を世界の座標で。一人称では目の前の手の場所になる */
    static Vec3 bone(Entity who, String bone, float partial) {
        FxPose p = new FxPose();
        if (!FxAnchor.bone(who, bone).resolve(partial, p)) return who.getEyePosition(partial);
        if (!p.view) return p.pos();
        Camera c = Minecraft.getInstance().gameRenderer.getMainCamera();
        Vector3f l = c.getLeftVector(), u = c.getUpVector(), f = c.getLookVector();
        return c.getPosition().add(-l.x * p.x + u.x * p.y - f.x * p.z, -l.y * p.x + u.y * p.y - f.y * p.z, -l.z * p.x + u.z * p.y - f.z * p.z);
    }

    static float hash(int i) {
        return Mth.frac(Math.abs(Mth.sin(i * 12.9898F) * 43758.547F));
    }

    /** p の真下の地面の高さ。無ければ or */
    static double ground(Level level, Vec3 p, double or) {
        BlockPos.MutableBlockPos b = BlockPos.containing(p).mutable();
        for (int i = 0; i < 8; i++, b.move(0, -1, 0)) {
            BlockState s = level.getBlockState(b);
            var shape = s.getCollisionShape(level, b);
            if (!shape.isEmpty()) return b.getY() + shape.max(net.minecraft.core.Direction.Axis.Y);
        }
        return or;
    }

    private static FxStyle stem, leaf;

    /** 双葉。根元から茎が起き、二枚の葉がひらく。k=育ち 0..1 keep=残り 0..1 */
    static void sprout(FxDraw d, Vec3 at, float k, float t, float size, float keep) {
        if (k <= 0.02F || keep <= 0.02F) return;
        if (stem == null) {
            stem = FxStyle.tile("flow").uvA(2, 1).calm(0.75F).ramp(FxRamp.stops(0F, 0x2A4A14, 0.4F, 0x6FA32C, 0.75F, 0xBEE06A, 1F, 0xF6FFC8)).glow(0.05F).lit(0.35F).soft(0).solid(true);
            leaf = FxStyle.tile("flow", "noise").uvA(1.4F, 1).uvB(2, 2).calm(0.78F).ramp(WAKABA).glow(0.06F).bloom(0.1F).lit(0.35F).soft(0).solid(true);
        }
        float h = size * k, lean = 0.10F * Mth.sin(t * 0.13F);
        FxPath p = new FxPath();
        for (int i = 0; i <= 6; i++) {
            float u = i / 6F;
            p.add(at.x + Mth.sin(u * 2.4F) * 0.10F * h + lean * u * u * h, at.y - 0.02 + u * h, at.z, size * 0.055F * (1 - 0.35F * u), 1);
        }
        d.tube(stem.erode(1 - keep), p, 6);
        Vec3 top = p.point(6);
        float open = Mth.lerp(CoreCurve.clamp(k), 82, 24) + 4 * Mth.sin(t * 0.17F);
        for (int i = 0; i < 2; i++) d.push().at(top).rotY(35 + i * 180).petal(leaf.erode(1 - keep), size * 0.95F * k, size * 0.62F * k, open, -34, 0.22F, 0.95F, 0).pop();
    }

    /** 根や幹が地を破る: 土くれと土煙 */
    static void burst(FxContext c, Vec3 at, float size, int stones) {
        FxRamp dust = DUST;
        if (stones > 0) c.debris(at.add(0, 0.2, 0), new Vec3(0, 1, 0), 46, 0.24F + 0.10F * size, stones, 0.12F + 0.10F * size);
        c.emit("smoke_poof").ramp(dust).matte().soft(0.5F).at(at.add(0, 0.15, 0)).ring(0.45F * size, 0.3F).outward().speed(0.05F, 0.16F * size).lift(0.03F).drag(0.86F).life(12, 22).size(0.25F * size, 0.55F * size).rotation(-40, 40).burst(3 + (int) (2 * size));
        c.emit("rock_pebble").ramp(dust).matte().at(at.add(0, 0.1, 0)).ring(0.3F * size, 0.3F).upward(34).speed(0.10F, 0.24F + 0.06F * size).gravity(0.035F).bounce(0.3F).life(16, 30).size(0.05F, 0.12F).burst(5 + (int) (4 * size));
    }

    /** 舞い落ちる葉や花びら */
    static dev.kiso.ninkai.client.fx.FxEmitter leaves(FxContext c, String sprite, FxRamp ramp) {
        return c.emit(sprite).ramp(ramp).glow(0).bloom(0).lit(0.55F).soft(0).turbulence(0.012F, 0.35F).gravity(0.0035F).drag(0.96F).playSpeed().randomStart().rotation(0, 360).alpha(Curve.of(0, 0, 0.08F, 1, 0.9F, 1, 1, 0));
    }
}
