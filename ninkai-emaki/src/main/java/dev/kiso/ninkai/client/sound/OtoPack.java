package dev.kiso.ninkai.client.sound;

import dev.kiso.ninkai.Ninkai;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.SequenceInputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import javax.annotation.Nullable;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.PackLocationInfo;
import net.minecraft.server.packs.PackResources;
import net.minecraft.server.packs.PackSelectionConfig;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.metadata.MetadataSectionSerializer;
import net.minecraft.server.packs.repository.Pack;
import net.minecraft.server.packs.repository.PackCompatibility;
import net.minecraft.server.packs.repository.PackSource;
import net.minecraft.server.packs.resources.IoSupplier;
import net.minecraft.world.flag.FeatureFlagSet;
import net.neoforged.fml.ModContainer;
import net.neoforged.neoforge.event.AddPackFindersEvent;

/**
 * 配る jar の中の音。ogg は一つずつ同じ「頭」(符号帳 3.6KB)を持つので、配る時は頭を外して一つにまとめ（tools/release/shrink.py の oto/）、
 * 読む時にここで継ぎ直す。中身は元の ogg と1バイトも違わない。開発中の起動には oto/ が無く、何もしない。
 */
public final class OtoPack implements PackResources {
    private static final String ID = Ninkai.MOD_ID + "_oto";
    private final PackLocationInfo info;
    private final Map<ResourceLocation, IoSupplier<InputStream>> files;

    private OtoPack(PackLocationInfo info, Map<ResourceLocation, IoSupplier<InputStream>> files) {
        this.info = info;
        this.files = files;
    }

    /** 音の置き場を足す。他のリソースパックが同じ音を差し替えていれば、そちらが勝つ */
    public static void add(AddPackFindersEvent e, ModContainer mod) {
        if (e.getPackType() != PackType.CLIENT_RESOURCES) return;
        var jar = mod.getModInfo().getOwningFile().getFile();
        Path list = jar.findResource("oto", "mokuroku.txt");
        if (!Files.exists(list)) return;
        Map<ResourceLocation, IoSupplier<InputStream>> files = new HashMap<>();
        try {
            // 一行に一つ: 頭の番号 と 名
            byte[][] heads = new byte[10][];
            for (String line : Files.readAllLines(list, StandardCharsets.UTF_8)) {
                int h = line.charAt(0) - '0';
                String name = line.substring(2);
                if (heads[h] == null) heads[h] = Files.readAllBytes(jar.findResource("oto", "atama" + h));
                byte[] head = heads[h];
                Path body = jar.findResource(("oto/" + name + ".oto").split("/"));
                files.put(ResourceLocation.fromNamespaceAndPath(Ninkai.MOD_ID, "sounds/" + name + ".ogg"),
                    () -> new SequenceInputStream(new ByteArrayInputStream(head), Files.newInputStream(body)));
            }
        } catch (IOException x) {
            throw new IllegalStateException("忍界絵巻: 音の目録が読めない", x);
        }
        PackLocationInfo info = new PackLocationInfo(ID, Component.literal("忍界絵巻の音"), PackSource.BUILT_IN, Optional.empty());
        Pack.Metadata meta = new Pack.Metadata(Component.literal("忍界絵巻の音"), PackCompatibility.COMPATIBLE, FeatureFlagSet.of(), List.of(), true);
        Pack pack = new Pack(info, new Pack.ResourcesSupplier() {
            @Override
            public PackResources openPrimary(PackLocationInfo i) {
                return new OtoPack(i, files);
            }

            @Override
            public PackResources openFull(PackLocationInfo i, Pack.Metadata m) {
                return new OtoPack(i, files);
            }
        }, meta, new PackSelectionConfig(true, Pack.Position.BOTTOM, false));
        e.addRepositorySource(c -> c.accept(pack));
    }

    @Override
    @Nullable
    public IoSupplier<InputStream> getRootResource(String... path) {
        return null;
    }

    @Override
    @Nullable
    public IoSupplier<InputStream> getResource(PackType type, ResourceLocation id) {
        return type == PackType.CLIENT_RESOURCES ? files.get(id) : null;
    }

    @Override
    public void listResources(PackType type, String namespace, String path, ResourceOutput out) {
        if (type != PackType.CLIENT_RESOURCES || !namespace.equals(Ninkai.MOD_ID)) return;
        String under = path + "/";
        files.forEach((id, f) -> {
            if (id.getPath().startsWith(under)) out.accept(id, f);
        });
    }

    @Override
    public Set<String> getNamespaces(PackType type) {
        return type == PackType.CLIENT_RESOURCES ? Set.of(Ninkai.MOD_ID) : Set.of();
    }

    @Override
    @Nullable
    public <T> T getMetadataSection(MetadataSectionSerializer<T> s) {
        return null;
    }

    @Override
    public PackLocationInfo location() {
        return info;
    }

    @Override
    public void close() {}
}
