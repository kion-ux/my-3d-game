package dev.kiso.ninkai.block;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import net.minecraft.util.GsonHelper;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.Property;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.level.material.PushReaction;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import javax.annotation.Nullable;

/** 建材1つの定義。{@code ninkai_blocks/*.json} の1項目（書くのは tools/blocks/build.py） */
public record BlockSpec(String id, JsonObject json) {
    private static final Map<String, SoundType> SOUNDS = Map.ofEntries(
        Map.entry("wood", SoundType.WOOD), Map.entry("bamboo", SoundType.BAMBOO_WOOD), Map.entry("stone", SoundType.STONE),
        Map.entry("tile", SoundType.DECORATED_POT), Map.entry("plaster", SoundType.CALCITE), Map.entry("mud", SoundType.PACKED_MUD),
        Map.entry("brick", SoundType.MUD_BRICKS), Map.entry("gravel", SoundType.GRAVEL), Map.entry("sand", SoundType.SAND),
        Map.entry("metal", SoundType.LANTERN), Map.entry("cloth", SoundType.WOOL), Map.entry("straw", SoundType.GRASS), Map.entry("copper", SoundType.COPPER),
        Map.entry("paper", SoundType.CHERRY_WOOD), Map.entry("masonry", SoundType.DEEPSLATE_BRICKS));

    public String kind() { return GsonHelper.getAsString(json, "kind"); }

    public String str(String key, String or) { return GsonHelper.getAsString(json, key, or); }

    public float num(String key, float or) { return GsonHelper.getAsFloat(json, key, or); }

    public boolean flag(String key) { return GsonHelper.getAsBoolean(json, key, false); }

    /** 当たり判定。{@code "boxes": [[x0,y0,z0,x1,y1,z1], …]}（px、facing=north の向き）。無ければ立方体 */
    public VoxelShape shape() {
        VoxelShape s = shape("boxes");
        return s == null ? Shapes.block() : s;
    }

    /** 別名の当たり判定（{@code boxes_wall} {@code boxes_1} など）。無ければ null */
    @Nullable
    public VoxelShape shape(String key) {
        JsonArray a = GsonHelper.getAsJsonArray(json, key, null);
        if (a == null) {
            return null;
        }
        VoxelShape s = Shapes.empty();
        for (JsonElement e : a) {
            List<JsonElement> b = e.getAsJsonArray().asList();
            s = Shapes.or(s, Block.box(b.get(0).getAsDouble(), b.get(1).getAsDouble(), b.get(2).getAsDouble(),
                b.get(3).getAsDouble(), b.get(4).getAsDouble(), b.get(5).getAsDouble()));
        }
        return s.optimize();
    }

    /** 点の並び {@code [[x,y,z], …]}（px） */
    public double[][] points(String key) {
        JsonArray a = GsonHelper.getAsJsonArray(json, key, new JsonArray());
        double[][] r = new double[a.size()][];
        for (int i = 0; i < r.length; i++) {
            List<JsonElement> b = a.get(i).getAsJsonArray().asList();
            r[i] = new double[]{b.get(0).getAsDouble(), b.get(1).getAsDouble(), b.get(2).getAsDouble()};
        }
        return r;
    }

    public BlockBehaviour.Properties properties() {
        SoundType sound = SOUNDS.getOrDefault(str("sound", "stone"), SoundType.STONE);
        float hard = num("hardness", 1.5F);
        BlockBehaviour.Properties p = BlockBehaviour.Properties.of().strength(hard, num("resistance", hard * 2)).sound(sound).mapColor(color(str("map", "stone")));
        if (flag("needs_tool")) {
            p.requiresCorrectToolForDrops();
        }
        if (flag("open")) {
            p.noOcclusion().isViewBlocking((s, l, b) -> false).isSuffocating((s, l, b) -> false);
        }
        if (flag("no_collision")) {
            p.noCollission();
        }
        if (flag("fragile")) {
            p.pushReaction(PushReaction.DESTROY);
        }
        if (json.has("fire")) {
            p.ignitedByLava();
        }
        if (json.has("light")) {
            JsonElement l = json.get("light");
            if (l.isJsonPrimitive()) {
                int level = l.getAsInt();
                p.lightLevel(s -> level);
            } else {
                int level = l.getAsJsonObject().get("level").getAsInt();
                JsonObject when = l.getAsJsonObject().getAsJsonObject("when");
                p.lightLevel(s -> matches(s, when) ? level : 0);
            }
        }
        return p;
    }

    private static boolean matches(BlockState s, JsonObject when) {
        for (Map.Entry<String, JsonElement> e : when.entrySet()) {
            // 状態を組み立てている最中にも呼ばれるので、ブロックの定義ではなく状態そのものに尋ねる
            Property<?> p = s.getProperties().stream().filter(x -> x.getName().equals(e.getKey())).findFirst().orElse(null);
            if (p == null || !s.getValue(p).toString().toLowerCase(Locale.ROOT).equals(e.getValue().getAsString())) {
                return false;
            }
        }
        return true;
    }

    private static MapColor color(String name) {
        return switch (name) {
            case "snow" -> MapColor.SNOW;
            case "sand" -> MapColor.SAND;
            case "dirt" -> MapColor.DIRT;
            case "wood" -> MapColor.WOOD;
            case "podzol" -> MapColor.PODZOL;
            case "brown" -> MapColor.COLOR_BROWN;
            case "black" -> MapColor.COLOR_BLACK;
            case "red" -> MapColor.COLOR_RED;
            case "blue" -> MapColor.COLOR_BLUE;
            case "purple" -> MapColor.COLOR_PURPLE;
            case "gray" -> MapColor.COLOR_GRAY;
            case "cyan" -> MapColor.COLOR_CYAN;
            case "teal" -> MapColor.WARPED_NYLIUM;
            case "copper" -> MapColor.WARPED_STEM;
            case "yellow" -> MapColor.TERRACOTTA_YELLOW;
            case "orange" -> MapColor.TERRACOTTA_ORANGE;
            case "light_blue" -> MapColor.TERRACOTTA_LIGHT_BLUE;
            case "green" -> MapColor.PLANT;
            case "deepslate" -> MapColor.DEEPSLATE;
            default -> MapColor.STONE;
        };
    }
}
