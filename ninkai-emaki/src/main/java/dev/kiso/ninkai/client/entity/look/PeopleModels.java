package dev.kiso.ninkai.client.entity.look;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.platform.TextureUtil;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.logging.LogUtils;
import dev.kiso.ninkai.client.model.NkModel;
import dev.kiso.ninkai.client.model.NkModelAssembler;
import dev.kiso.ninkai.client.model.NkModelAssembler.Capsule;
import dev.kiso.ninkai.client.model.NkModelAssembler.Placed;
import dev.kiso.ninkai.client.model.NkModelAssembler.Warp;
import dev.kiso.ninkai.client.model.NkModelLibrary;
import dev.kiso.ninkai.entity.look.NpcLook;
import dev.kiso.ninkai.util.NkId;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.BitSet;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.Predicate;
import javax.annotation.Nullable;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.texture.AbstractTexture;
import net.minecraft.client.resources.PlayerSkin;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.world.entity.LivingEntity;
import org.slf4j.Logger;

/**
 * {@link NpcLook} → 描けるモデル。初めて見る姿は裏のスレッドで部品を1体に貼り合わせ、色を塗り、大きな絵の一区画へ入れる（それまでの数フレームは映らない）。
 * 32人で1枚の絵を分け合うので、大勢いても描画の切り替えは増えない。しばらく映らなかった姿は捨て、区画を次の人に譲る。描画スレッド専用。
 */
public final class PeopleModels {
    private static final Logger LOG = LogUtils.getLogger();
    private static final String ROOT = "people";
    private static final int CELL_W = 512, CELL_H = 256, COLS = 2, ROWS = 8;
    private static final ResourceLocation NONE = NkId.of(ROOT + "/none");
    private static final long KEEP_MS = 45_000L;

    private static final class Entry {
        final ResourceLocation id;
        final int cell;
        long lastUse;
        @Nullable NkModel model;

        Entry(ResourceLocation id, int cell) {
            this.id = id;
            this.cell = cell;
        }
    }

    private record Done(Entry entry, int epoch, @Nullable NkModel model, @Nullable NativeImage image) {}

    /** 16人ぶんの絵。一区画は、いちばん着込んだ鉄心（七つ道具を背負う）が収まる大きさ */
    private static final class Page extends AbstractTexture {
        final ResourceLocation id;

        Page(int n) {
            id = NkId.of(ROOT + "/page_" + n);
            TextureUtil.prepareImage(getId(), CELL_W * COLS, CELL_H * ROWS);
        }

        @Override
        public void load(ResourceManager manager) {}
    }

    private static final Map<NpcLook, Entry> BY_LOOK = new HashMap<>();
    private static final Map<ResourceLocation, Entry> BY_ID = new HashMap<>();
    private static final List<Page> PAGES = new ArrayList<>();
    private static final BitSet USED = new BitSet();
    private static final ConcurrentLinkedQueue<Done> DONE = new ConcurrentLinkedQueue<>();
    private static final ExecutorService WORKER = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "ninkai-people");
        t.setDaemon(true);
        t.setPriority(Thread.NORM_PRIORITY - 1);
        return t;
    });
    @Nullable private static volatile LookArt art;
    private static volatile int epoch;
    private static int serial, tick;
    /** 1人を組むのに掛かった時間の合計(ns)と人数 */
    static volatile long buildNanos;
    static volatile int built;

    private PeopleModels() {}

    static void init() {
        NkModelLibrary.built(ROOT, PeopleModels::find);
    }

    /** 見た目に対応するモデルの id。毎フレーム呼んでよい（呼ばれている間は捨てられない） */
    public static ResourceLocation model(NpcLook look) {
        if (look.parts.isEmpty()) return NONE; // まだ同期されていない
        Entry e = BY_LOOK.get(look);
        if (e == null) {
            int cell = USED.nextClearBit(0);
            USED.set(cell);
            e = new Entry(NkId.of(ROOT + "/" + ++serial), cell);
            BY_LOOK.put(look, e);
            BY_ID.put(e.id, e);
            LookArt a = art;
            Entry entry = e;
            int now = epoch;
            ResourceLocation page = page(cell / (COLS * ROWS)).id;
            if (a != null) WORKER.execute(() -> bake(a, look, entry, page, now));
        }
        e.lastUse = System.currentTimeMillis();
        return e.id;
    }

    /** {@link dev.kiso.ninkai.client.model.NkWearables} へ渡すための文字の id。look は {@link NpcLook.Build#WEAR} にしておく */
    public static String wear(NpcLook look) {
        return model(look).toString();
    }

    @Nullable
    private static NkModel find(ResourceLocation id) {
        drain();
        Entry e = BY_ID.get(id);
        return e == null ? null : e.model;
    }

    private static Page page(int n) {
        while (PAGES.size() <= n) {
            Page p = new Page(PAGES.size());
            Minecraft.getInstance().getTextureManager().register(p.id, p);
            PAGES.add(p);
        }
        return PAGES.get(n);
    }

    /** 出来上がった姿を絵に写す */
    static void drain() {
        for (Done d; (d = DONE.poll()) != null; ) {
            try (NativeImage image = d.image) {
                if (d.epoch != epoch || image == null || BY_ID.get(d.entry.id) != d.entry) continue;
                int in = d.entry.cell % (COLS * ROWS);
                RenderSystem.assertOnRenderThread();
                PAGES.get(d.entry.cell / (COLS * ROWS)).bind();
                image.upload(0, in % COLS * CELL_W, in / COLS * CELL_H, false);
                d.entry.model = d.model;
            }
        }
    }

    static void tick() {
        drain();
        if (++tick % 40 != 0) return;
        long old = System.currentTimeMillis() - KEEP_MS;
        BY_LOOK.values().removeIf(e -> {
            if (e.lastUse >= old) return false;
            USED.clear(e.cell);
            BY_ID.remove(e.id);
            return true;
        });
    }

    /** F3+T。部品の読み直し */
    static void reload(@Nullable LookArt fresh) {
        art = fresh;
        epoch++;
        BY_LOOK.clear();
        BY_ID.clear();
        USED.clear();
    }

    static int count() {
        return BY_LOOK.size();
    }

    // ---------------------------------------------------------------- 組み立て（裏のスレッド）

    private static final Map<NpcLook.Build, Map<String, Warp>> WARPS = new java.util.EnumMap<>(NpcLook.Build.class);
    private static final Map<String, String> BODY = new LinkedHashMap<>();
    private static final List<Capsule> CAPSULES = List.of(new Capsule("chest", -2.2F, 21F, 0F, 2.2F, 21F, 0F, 2.3F), new Capsule("torso", -2F, 15F, 0F, 2F, 15F, 0F, 2.3F),
        new Capsule("leg_r", 1.95F, 11F, 0F, 1.95F, 7F, 0F, 2.25F), new Capsule("shin_r", 1.95F, 5F, 0F, 1.95F, 1F, 0F, 2.2F));

    static { // tools/nk/content/people.py の WARPS と同じ値
        WARPS.put(NpcLook.Build.SLIM, build(Warp.of(0, 0, .93F, .92F, 0), Warp.of(0, 0, .86F, .90F, 0), Warp.of(6, 0, .80F, .90F, -.55F), Warp.of(1.95F, 0, .95F, .95F, -.05F), 1F));
        WARPS.put(NpcLook.Build.BURLY, build(Warp.of(0, 0, 1.18F, 1.25F, 0), Warp.of(0, 0, 1.17F, 1.27F, 0), Warp.of(6, 0, 1.20F, 1.22F, 1.05F), Warp.of(1.95F, 0, 1.13F, 1.14F, .30F), 1F));
        WARPS.put(NpcLook.Build.GIANT, build(Warp.of(0, 0, 1.24F, 1.32F, 0), Warp.of(0, 0, 1.20F, 1.32F, 0), Warp.of(6, 0, 1.30F, 1.30F, 1.45F), Warp.of(1.95F, 0, 1.16F, 1.18F, .36F), .90F));
        WARPS.put(NpcLook.Build.CHILD, build(Warp.of(0, 0, .94F, .94F, 0), Warp.of(0, 0, .94F, .96F, 0), Warp.of(6, 0, .86F, .92F, -.45F), Warp.of(1.95F, 0, 1, 1, 0), 1.30F));
        // 細腕(3px)の体に着せる時は、腕の物だけを細くして 0.5px 内へ寄せる
        Warp arm = Warp.of(6, 0, .79F, 1, -.5F);
        WARPS.put(NpcLook.Build.WEAR_SLIM, Map.of("arm", arm, "item", Warp.of(6, 0, 1, 1, -.5F)));
        BODY.put("body/head", "");
        BODY.put("body/torso", "torso");
        BODY.put("body/arms", "arms");
        BODY.put("body/hands", "hands");
        BODY.put("body/legs", "legs");
        BODY.put("body/feet", "feet");
    }

    private static Map<String, Warp> build(Warp chest, Warp torso, Warp arm, Warp leg, float head) {
        Map<String, Warp> m = new HashMap<>(Map.of("chest", chest, "torso", torso, "arm", arm, "leg", leg, "item", Warp.of(6, 0, 1, 1, arm.dx())));
        if (head != 1F) m.put("head", new Warp(0, 24, 0, head, head, head, 0));
        return m;
    }

    private static void bake(LookArt art, NpcLook look, Entry entry, ResourceLocation page, int now) {
        if (now != epoch) return;
        long t = System.nanoTime();
        NativeImage image = null;
        try {
            Set<String> covered = new HashSet<>();
            List<Predicate<String>> drop = new ArrayList<>();
            List<String> names = new ArrayList<>();
            for (String p : look.parts) {
                LookArt.Info i = art.parts.get(p);
                if (i == null) continue;
                covered.addAll(i.covers());
                drop.addAll(i.drop());
                names.add(p);
            }
            if (!look.build.bodyless()) BODY.forEach((p, region) -> {
                if (!covered.contains(region)) names.addFirst(p);
            });
            List<LookArt.Piece> pieces = new ArrayList<>();
            List<int[]> sizes = new ArrayList<>();
            for (var it = names.iterator(); it.hasNext(); ) {
                LookArt.Piece p = art.piece(it.next());
                if (p == null) {
                    it.remove();
                    continue;
                }
                pieces.add(p);
                sizes.add(new int[] {p.w, p.h});
            }
            int[][] at = pack(sizes);
            Predicate<String> gone = n -> {
                for (Predicate<String> d : drop) if (d.test(n)) return true;
                return false;
            };
            image = new NativeImage(NativeImage.Format.RGBA, CELL_W, CELL_H, true);
            LookArt.Paint paint = art.new Paint(look);
            int in = entry.cell % (COLS * ROWS), ox = in % COLS * CELL_W, oy = in / COLS * CELL_H;
            List<Placed> placed = new ArrayList<>();
            for (int i = 0; i < pieces.size(); i++) {
                if (at[i] == null) {
                    LOG.warn("ninkai: 人の絵が一区画に収まりません（{} を省きます） {}", names.get(i), look);
                    continue;
                }
                LookArt.Piece p = pieces.get(i);
                LookArt.Info info = art.parts.get(names.get(i));
                int[] px = info != null && !info.face().isEmpty() ? art.face(p, info, look.face) : p.pixels;
                for (int y = 0; y < p.h; y++) for (int x = 0; x < p.w; x++) {
                    int c = px[y * p.w + x];
                    if (c != 0) image.setPixelRGBA(at[i][0] + x, at[i][1] + y, paint.pixel(c));
                }
                placed.add(new Placed(p.shape, ox + at[i][0], oy + at[i][1], gone));
            }
            NkModel m = NkModelAssembler.assemble(entry.id, page, CELL_W * COLS, CELL_H * ROWS, placed, WARPS.getOrDefault(look.build, Map.of()), look.build.bodyless() ? List.of() : CAPSULES);
            DONE.add(new Done(entry, now, m, image));
            buildNanos += System.nanoTime() - t;
            built++;
        } catch (RuntimeException e) {
            if (image != null) image.close();
            LOG.error("ninkai: 人の姿を組めません {}", look, e);
        }
    }

    /** 背の高い順に、いちばん低く置ける所へ詰める。入らなければ null */
    private static int[][] pack(List<int[]> sizes) {
        int step = 8, n = CELL_W / step;
        int[] sky = new int[n];
        Integer[] order = new Integer[sizes.size()];
        Arrays.setAll(order, i -> i);
        Arrays.sort(order, (a, b) -> sizes.get(b)[1] != sizes.get(a)[1] ? sizes.get(b)[1] - sizes.get(a)[1] : sizes.get(b)[0] - sizes.get(a)[0]);
        int[][] out = new int[sizes.size()][];
        for (int i : order) {
            int w = (sizes.get(i)[0] + step - 1) / step, h = sizes.get(i)[1], best = Integer.MAX_VALUE, bx = -1;
            for (int x = 0; x + w <= n; x++) {
                int y = 0;
                for (int k = x; k < x + w; k++) y = Math.max(y, sky[k]);
                if (y < best) {
                    best = y;
                    bx = x;
                }
            }
            if (bx < 0 || best + h > CELL_H) continue;
            for (int k = bx; k < bx + w; k++) sky[k] = best + h;
            out[i] = new int[] {bx * step, best};
        }
        return out;
    }

    /** 腕が 3px の体か（プレイヤーの細腕の姿） */
    public static boolean slim(LivingEntity e) {
        return e instanceof AbstractClientPlayer p && p.getSkin().model() == PlayerSkin.Model.SLIM;
    }

    /** 着る物だけの見た目を作る下ごしらえ。{@code PeopleModels.wear(PeopleModels.garment(slim).color(...).part(...).make())} */
    public static NpcLook.Builder garment(boolean slim) {
        return NpcLook.builder().build(slim ? NpcLook.Build.WEAR_SLIM : NpcLook.Build.WEAR);
    }
}
