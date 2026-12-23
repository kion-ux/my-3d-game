package dev.kiso.ninkai.item.tool;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import io.netty.buffer.ByteBuf;
import net.minecraft.core.Direction;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.phys.Vec3;

/** 鋼糸や爆符を留めた一点。{@code face} は留めた面の外向き */
public record WireAnchor(double x, double y, double z, Direction face) {
    public static final Codec<WireAnchor> CODEC = RecordCodecBuilder.create(i -> i.group(
        Codec.DOUBLE.fieldOf("x").forGetter(WireAnchor::x),
        Codec.DOUBLE.fieldOf("y").forGetter(WireAnchor::y),
        Codec.DOUBLE.fieldOf("z").forGetter(WireAnchor::z),
        Direction.CODEC.fieldOf("face").forGetter(WireAnchor::face)).apply(i, WireAnchor::new));
    public static final StreamCodec<ByteBuf, WireAnchor> STREAM_CODEC = StreamCodec.composite(
        ByteBufCodecs.DOUBLE, WireAnchor::x, ByteBufCodecs.DOUBLE, WireAnchor::y, ByteBufCodecs.DOUBLE, WireAnchor::z, Direction.STREAM_CODEC, WireAnchor::face, WireAnchor::new);

    public static WireAnchor of(Vec3 p, Direction face) {
        return new WireAnchor(p.x, p.y, p.z, face);
    }

    public Vec3 pos() {
        return new Vec3(x, y, z);
    }
}
