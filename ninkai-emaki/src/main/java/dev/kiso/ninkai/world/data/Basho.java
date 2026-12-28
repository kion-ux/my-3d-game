package dev.kiso.ninkai.world.data;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;

/**
 * 人が何かをする場所。設計図の目印 {@code c.mark("seat", x, y, z, face="south")} が建物の情報の points へ並び、町を置く時に世界の座標になる。
 *
 * <p>種類: {@code seat} 腰かける / {@code ogamu} 社に手を合わせる / {@code mizu} 井戸をのぞく / {@code kaimono} 店先に立つ / {@code asobu} 子どもの遊び場 / {@code kado} 建物の戸口（役のある建物には自動で付く）
 *
 * @param pos  足元のブロック
 * @param face そこに居る人が向く方角
 */
public record Basho(String kind, BlockPos pos, Direction face) {
    /** 雛形の中の1点 */
    public record Point(BlockPos at, Direction face) {
        public static final Codec<Point> CODEC = RecordCodecBuilder.create(i -> i.group(
            BlockPos.CODEC.fieldOf("at").forGetter(Point::at),
            Direction.CODEC.optionalFieldOf("face", Direction.SOUTH).forGetter(Point::face)
        ).apply(i, Point::new));
    }

    /** 種類 → 点 */
    public static final Codec<Map<String, List<Point>>> POINTS = Codec.unboundedMap(Codec.STRING, Point.CODEC.listOf());

    public static ListTag save(List<Basho> all) {
        ListTag l = new ListTag();
        for (Basho b : all) {
            CompoundTag t = new CompoundTag();
            t.putString("k", b.kind);
            t.putLong("p", b.pos.asLong());
            t.putByte("f", (byte) b.face.get3DDataValue());
            l.add(t);
        }
        return l;
    }

    public static List<Basho> load(CompoundTag from, String key) {
        ListTag l = from.getList(key, Tag.TAG_COMPOUND);
        List<Basho> out = new ArrayList<>(l.size());
        for (int i = 0; i < l.size(); i++) {
            CompoundTag t = l.getCompound(i);
            out.add(new Basho(t.getString("k"), BlockPos.of(t.getLong("p")), Direction.from3DDataValue(t.getByte("f"))));
        }
        return List.copyOf(out);
    }
}
