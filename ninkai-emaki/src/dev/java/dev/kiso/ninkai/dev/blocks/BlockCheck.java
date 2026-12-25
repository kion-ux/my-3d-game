package dev.kiso.ninkai.dev.blocks;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.item.crafting.ShapedRecipe;
import net.minecraft.world.item.crafting.SingleRecipeInput;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * 建材の通し点検。台本から {@code call dev.kiso.ninkai.dev.blocks.BlockCheck#run akari yashiro}（目録の名前）。
 * 本物のプレイヤーの手（ServerPlayerGameMode）で、床・天井・壁へ置く、消す、点ける、合う道具と素手とクリエイティブで壊す、
 * 支えを外す、作業台と石切台で作る、を1つずつ確かめる。平らな世界で、頭上の空いた所に立って呼ぶ。
 */
public final class BlockCheck {
    private static final Logger LOG = LoggerFactory.getLogger("ninkai_dev");
    private static final Item[] TOOLS = {Items.IRON_AXE, Items.IRON_PICKAXE, Items.IRON_SHOVEL, Items.IRON_HOE};
    private final ServerPlayer player;
    private final ServerLevel level;
    private final BlockPos at;
    private final List<String> bad = new ArrayList<>();
    private int placed, broken, lit, crafted;

    private BlockCheck(ServerPlayer p) {
        player = p;
        level = p.serverLevel();
        at = p.blockPosition().offset(0, 3, -6);
    }

    public static void run(String[] families) {
        var server = Objects.requireNonNull(Minecraft.getInstance().getSingleplayerServer());
        server.execute(() -> {
            ServerPlayer p = server.getPlayerList().getPlayers().get(0);
            GameType mode = p.gameMode.getGameModeForPlayer();
            for (String f : families) {
                BlockCheck c = new BlockCheck(p);
                int n = 0;
                for (String id : ids(f)) {
                    n++;
                    try {
                        c.check(id);
                    } catch (RuntimeException e) {
                        c.bad.add(id + ": " + e);
                    }
                }
                c.clear();
                c.bad.forEach(s -> LOG.info("[NKDEV] " + "BLOCK NG {}", s));
                LOG.info("[NKDEV] " + "BLOCK {}: {}種 置く{} 壊す{} 灯す{} 作る{} 不備{}", f, n, c.placed, c.broken, c.lit, c.crafted, c.bad.size());
            }
            p.setGameMode(mode);
            p.setShiftKeyDown(false);
            p.getInventory().clearContent();
        });
    }

    private static List<String> ids(String family) {
        try (Reader r = new InputStreamReader(Objects.requireNonNull(BlockCheck.class.getResourceAsStream("/ninkai_blocks/" + family + ".json"), family), StandardCharsets.UTF_8)) {
            JsonObject o = JsonParser.parseReader(r).getAsJsonObject().getAsJsonObject("blocks");
            return new ArrayList<>(o.keySet());
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }

    /** 試す所を空にして、clicked の面を持つ石だけを置く */
    private void clear() {
        for (BlockPos q : BlockPos.betweenClosed(at.offset(-2, -3, -2), at.offset(2, 5, 2))) {
            level.setBlock(q, Blocks.AIR.defaultBlockState(), 2 | 16);
        }
        items().forEach(ItemEntity::discard);
    }

    private List<ItemEntity> items() { return level.getEntitiesOfClass(ItemEntity.class, new AABB(at).inflate(5)); }

    private void hold(ItemStack s) {
        player.getInventory().clearContent();
        player.setItemInHand(InteractionHand.MAIN_HAND, s);
    }

    private void use(BlockPos p, Direction face) {
        player.gameMode.useItemOn(player, level, player.getMainHandItem(), InteractionHand.MAIN_HAND,
            new BlockHitResult(Vec3.atCenterOf(p).add(Vec3.atLowerCornerOf(face.getNormal()).scale(0.5)), face, p, false));
    }

    /** face の面を持つ石へ置く。置けたマス（丈のある物は全部） */
    private List<BlockPos> place(Block b, Direction face) {
        clear();
        BlockPos stone = at.relative(face.getOpposite());
        level.setBlock(stone, Blocks.STONE.defaultBlockState(), 3);
        player.setShiftKeyDown(false);
        player.setYRot(180);
        hold(new ItemStack(b));
        use(stone, face);
        return cells(b);
    }

    private List<BlockPos> cells(Block b) {
        List<BlockPos> out = new ArrayList<>();
        for (int y = -3; y <= 3; y++) {
            if (level.getBlockState(at.above(y)).is(b)) {
                out.add(at.above(y));
            }
        }
        return out;
    }

    private String drops() {
        StringBuilder s = new StringBuilder();
        items().forEach(e -> s.append(BuiltInRegistries.ITEM.getKey(e.getItem().getItem()).getPath()).append('x').append(e.getItem().getCount()).append(' '));
        return s.toString().trim();
    }

    private void expect(String id, String what, Object want, Object got) {
        if (!want.equals(got)) {
            bad.add(id + " " + what + ": " + want + " のはずが " + (got.equals("") ? "なし" : got));
        }
    }

    private void check(String id) {
        Block b = BuiltInRegistries.BLOCK.get(ResourceLocation.fromNamespaceAndPath("ninkai", id));
        if (b == Blocks.AIR || b.asItem() == Items.AIR) {
            bad.add(id + ": 未登録");
            return;
        }
        String one = id + "x1";
        List<Direction> faces = new ArrayList<>();
        int height = 0;
        for (Direction d : new Direction[]{Direction.UP, Direction.DOWN, Direction.SOUTH}) {
            player.setGameMode(GameType.SURVIVAL);
            List<BlockPos> c = place(b, d);
            if (c.isEmpty()) {
                continue;
            }
            faces.add(d);
            placed++;
            height = Math.max(height, c.size());
            expect(id, d + " 使った数", 0, player.getMainHandItem().getCount());
            BlockState s = level.getBlockState(c.get(0));
            if (s.hasProperty(BlockStateProperties.LIT)) {
                fire(id, b, c);
            }
            // 支えを外す: 残るか、1つだけ落ちるか
            level.removeBlock(at.relative(d.getOpposite()), false);
            int left = cells(b).size();
            expect(id, d + " 支えを外す(残り" + left + ")", left == c.size() ? "" : one, drops());
        }
        if (faces.isEmpty()) {
            bad.add(id + ": どの面にも置けない");
            return;
        }
        Direction d = faces.get(0);
        BlockState s = b.defaultBlockState();
        Item best = Items.AIR;
        float speed = 1.01F;
        for (Item t : TOOLS) {
            float v = new ItemStack(t).getDestroySpeed(s);
            if (v > speed) {
                speed = v;
                best = t;
            }
        }
        if (best == Items.AIR && s.getDestroySpeed(level, at) > 0.5F) {
            bad.add(id + ": 合う道具がない");
        }
        for (int part = 0; part < height; part++) {
            for (int how = 0; how < 3; how++) {
                player.setGameMode(GameType.SURVIVAL);
                List<BlockPos> c = place(b, d);
                if (c.size() != height) {
                    bad.add(id + ": 置き直しで丈が変わる");
                    return;
                }
                hold(how == 0 ? new ItemStack(best) : ItemStack.EMPTY);
                if (how == 2) {
                    player.setGameMode(GameType.CREATIVE);
                }
                player.gameMode.destroyBlock(c.get(part));
                broken++;
                String name = "part" + part + (how == 0 ? " 道具" : how == 1 ? " 素手" : " クリエイティブ");
                expect(id, name + " 落とす物", how == 0 || how == 1 && !s.requiresCorrectToolForDrops() ? one : "", drops());
                expect(id, name + " 残り", 0, cells(b).size());
            }
        }
        player.setGameMode(GameType.SURVIVAL);
        craft(id, b.asItem());
        LOG.info("[NKDEV] " + "BLOCK {} 丈{} 面{} 道具{}{} 固さ{}", id, height, faces, BuiltInRegistries.ITEM.getKey(best).getPath(), s.requiresCorrectToolForDrops() ? "(必須)" : "", s.getDestroySpeed(level, at));
    }

    private boolean all(List<BlockPos> c, boolean on) {
        return c.stream().map(level::getBlockState).allMatch(s -> s.hasProperty(BlockStateProperties.LIT) && s.getValue(BlockStateProperties.LIT) == on && (on || s.getLightEmission() == 0))
            && (!on || c.stream().anyMatch(q -> level.getBlockState(q).getLightEmission(level, q) >= 10));
    }

    /** どのマスからも、素手でしゃがむと消え、火打石・火の玉・松明で点く */
    private void fire(String id, Block b, List<BlockPos> c) {
        expect(id, "置いた時に灯る", true, all(c, true));
        for (BlockPos q : c) {
            for (Item t : new Item[]{Items.FLINT_AND_STEEL, Items.FIRE_CHARGE, Items.TORCH}) {
                hold(ItemStack.EMPTY);
                use(q, Direction.SOUTH);
                expect(id, "立ったまま触っても消えない", true, all(c, true));
                player.setShiftKeyDown(true);
                use(q, Direction.SOUTH);
                player.setShiftKeyDown(false);
                expect(id, "消す", true, all(c, false));
                hold(new ItemStack(t));
                use(q, Direction.SOUTH);
                expect(id, "点ける " + t, true, all(c, true));
                expect(id, "炎や松明が外に出ない " + t, true, cells(b).size() == c.size() && level.getBlockState(q.relative(Direction.SOUTH)).isAir());
                lit++;
            }
        }
    }

    /** 材料を並べて、作業台・石切台が本当にこの品を返すか（ほかのレシピとの取り違えも分かる） */
    private void craft(String id, Item want) {
        int ways = 0;
        for (RecipeHolder<?> h : level.getRecipeManager().getRecipes()) {
            if (!h.value().getResultItem(level.registryAccess()).is(want)) {
                continue;
            }
            List<ItemStack> in = new ArrayList<>();
            for (Ingredient i : h.value().getIngredients()) {
                ItemStack[] o = i.getItems();
                if (!i.isEmpty() && o.length == 0) {
                    bad.add(id + ": 材料が空 " + h.id());
                }
                // 染め直しは、出来上がりと違う物から
                ItemStack pick = ItemStack.EMPTY;
                for (ItemStack x : o) {
                    if (pick.isEmpty() || pick.is(want)) {
                        pick = x;
                    }
                }
                in.add(pick.copyWithCount(1));
            }
            ItemStack got;
            if (h.value().getType() == RecipeType.CRAFTING) {
                int w = h.value() instanceof ShapedRecipe r ? r.getWidth() : Math.min(3, in.size());
                while (in.size() % w != 0) {
                    in.add(ItemStack.EMPTY);
                }
                CraftingInput g = CraftingInput.of(w, in.size() / w, in);
                got = level.getRecipeManager().getRecipeFor(RecipeType.CRAFTING, g, level).map(r -> r.value().assemble(g, level.registryAccess())).orElse(ItemStack.EMPTY);
            } else if (h.value().getType() == RecipeType.STONECUTTING) {
                SingleRecipeInput g = new SingleRecipeInput(in.get(0));
                got = level.getRecipeManager().getRecipesFor(RecipeType.STONECUTTING, g, level).stream().map(r -> r.value().assemble(g, level.registryAccess()))
                    .filter(x -> x.is(want)).findFirst().orElse(ItemStack.EMPTY);
            } else {
                continue;
            }
            ways++;
            if (!got.is(want)) {
                bad.add(id + ": " + h.id() + " で作ると " + got);
            }
        }
        crafted += ways;
        if (ways == 0) {
            bad.add(id + ": 作り方がない");
        }
    }
}
