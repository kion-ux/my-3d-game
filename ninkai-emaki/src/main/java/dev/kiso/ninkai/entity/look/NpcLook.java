package dev.kiso.ninkai.entity.look;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import io.netty.buffer.ByteBuf;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import javax.annotation.Nullable;
import net.minecraft.network.VarInt;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.syncher.EntityDataSerializer;
import net.minecraft.util.Mth;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.entity.EntityDimensions;

/**
 * 人ひとりの見た目。体つき・背丈・色・柄・顔・身に着けた部品の一覧だけを持つ、書き換えられないデータ。
 * 役と種から組むのは {@link NpcLooks#compose}、手で決めるのは {@link #builder}。形と絵にするのは描く側の仕事（client.entity.look）。
 * 保存は {@link #CODEC}、同期は {@link #SERIALIZER}（1人あたり 100〜130 バイト）。
 */
public final class NpcLook {
    /** 体つき。背丈は {@link #height} で別に決まる */
    public enum Build implements StringRepresentable {
        SLIM, NORMAL, BURLY, /** 大男。背丈は 1.35 前後を合わせる */ GIANT, /** 子ども。背丈は 0.62〜0.76 */ CHILD,
        /** 体を描かず着る物だけ（プレイヤーや防具立てに着せる） */ WEAR, /** 同じく、細腕の体に着せる */ WEAR_SLIM;

        static final Codec<Build> CODEC = StringRepresentable.fromEnum(Build::values);

        public boolean bodyless() {
            return this == WEAR || this == WEAR_SLIM;
        }

        @Override
        public String getSerializedName() {
            return name().toLowerCase(Locale.ROOT);
        }
    }

    /** どんな人か。名前・声・口調を選ぶ側が使う */
    public enum Who implements StringRepresentable {
        MAN, WOMAN, OLD_MAN, OLD_WOMAN, BOY, GIRL;

        static final Codec<Who> CODEC = StringRepresentable.fromEnum(Who::values);

        public boolean female() {
            return this == WOMAN || this == OLD_WOMAN || this == GIRL;
        }

        public boolean child() {
            return this == BOY || this == GIRL;
        }

        public boolean old() {
            return this == OLD_MAN || this == OLD_WOMAN;
        }

        @Override
        public String getSerializedName() {
            return name().toLowerCase(Locale.ROOT);
        }
    }

    /** 衣の柄。color が負なら地の色を少し明るくした共柄 */
    public record Pattern(String name, int color) {
        static final Codec<Pattern> CODEC = RecordCodecBuilder.create(i -> i.group(Codec.STRING.fieldOf("name").forGetter(Pattern::name),
            Codec.INT.optionalFieldOf("color", -1).forGetter(Pattern::color)).apply(i, Pattern::new));
    }

    /** @param wide 目の離れ 0..1 / rise 目の高さ -1(上)..1(下)。どちらも顔の絵の画素 */
    public record Face(String eye, String brow, String mouth, List<String> marks, int wide, int rise) {
        public static final Face PLAIN = new Face("brave", "flat", "line", List.of(), 0, 0);
        static final Codec<Face> CODEC = RecordCodecBuilder.create(i -> i.group(Codec.STRING.fieldOf("eye").forGetter(Face::eye), Codec.STRING.fieldOf("brow").forGetter(Face::brow),
            Codec.STRING.fieldOf("mouth").forGetter(Face::mouth), Codec.STRING.listOf().optionalFieldOf("marks", List.of()).forGetter(Face::marks),
            Codec.intRange(0, 1).optionalFieldOf("wide", 0).forGetter(Face::wide), Codec.intRange(-1, 1).optionalFieldOf("rise", 0).forGetter(Face::rise)).apply(i, Face::new));

        public Face {
            wide = Mth.clamp(wide, 0, 1);
            rise = Mth.clamp(rise, -1, 1);
            marks = List.copyOf(marks);
        }
    }

    private static final int MAX_PARTS = 40, MAX_MARKS = 12;

    public static final NpcLook EMPTY = builder().make();

    private static final Codec<Slot> SLOT = Codec.STRING.comapFlatMap(s -> {
        Slot v = Slot.of(s);
        return v == null ? com.mojang.serialization.DataResult.error(() -> "色の枠がありません: " + s) : com.mojang.serialization.DataResult.success(v);
    }, Slot::key);

    public static final Codec<NpcLook> CODEC = RecordCodecBuilder.create(i -> i.group(
        Build.CODEC.optionalFieldOf("build", Build.NORMAL).forGetter(l -> l.build), Who.CODEC.optionalFieldOf("who", Who.MAN).forGetter(l -> l.who),
        Codec.floatRange(0.3F, 3F).optionalFieldOf("height", 1F).forGetter(l -> l.height), Codec.floatRange(0F, 60F).optionalFieldOf("stoop", 0F).forGetter(l -> l.stoop),
        Codec.unboundedMap(SLOT, Codec.INT).optionalFieldOf("colors", Map.of()).forGetter(NpcLook::colorMap),
        Codec.unboundedMap(SLOT, Pattern.CODEC).optionalFieldOf("patterns", Map.of()).forGetter(l -> l.patterns),
        Codec.STRING.listOf().optionalFieldOf("parts", List.of()).forGetter(l -> l.parts), Face.CODEC.optionalFieldOf("face", Face.PLAIN).forGetter(l -> l.face)
    ).apply(i, NpcLook::new));

    public static final StreamCodec<ByteBuf, NpcLook> STREAM_CODEC = StreamCodec.of((b, l) -> l.write(b), NpcLook::read);
    /** {@code SynchedEntityData} 用。登録は entity.look.LookInit */
    public static final EntityDataSerializer<NpcLook> SERIALIZER = EntityDataSerializer.forValueType(STREAM_CODEC);

    public final Build build;
    public final Who who;
    /** 背丈の倍率。1 = プレイヤーと同じ */
    public final float height;
    /** 腰の曲がり(度) */
    public final float stoop;
    private final int[] colors;
    public final Map<Slot, Pattern> patterns;
    public final List<String> parts;
    public final Face face;
    private final int hash;

    private NpcLook(Build build, Who who, float height, float stoop, Map<Slot, Integer> colors, Map<Slot, Pattern> patterns, List<String> parts, Face face) {
        this.build = build;
        this.who = who;
        this.height = height;
        this.stoop = stoop;
        this.colors = new int[Slot.ALL.length];
        for (Slot s : Slot.ALL) this.colors[s.ordinal()] = colors.getOrDefault(s, s.fallback) & 0xFFFFFF;
        Map<Slot, Pattern> p = new LinkedHashMap<>();
        for (Slot s : Slot.PATTERNED) if (patterns.get(s) != null) p.put(s, patterns.get(s));
        this.patterns = Collections.unmodifiableMap(p);
        this.parts = List.copyOf(parts.size() > MAX_PARTS ? parts.subList(0, MAX_PARTS) : parts);
        this.face = face;
        this.hash = Objects.hash(build, who, height, stoop, Arrays.hashCode(this.colors), this.patterns, this.parts, face);
    }

    public int color(Slot slot) {
        return colors[slot.ordinal()];
    }

    public boolean has(String part) {
        return parts.contains(part);
    }

    /** この背丈と体つきに合う当たり判定。実体の {@code getDefaultDimensions} から使う */
    public EntityDimensions dimensions() {
        float w = build == Build.GIANT ? 0.72F : build == Build.BURLY ? 0.66F : 0.6F;
        return EntityDimensions.scalable(w * (build == Build.CHILD ? height * 1.2F : height), 1.8F * height * (build == Build.CHILD ? 1.12F : 1F))
            .withEyeHeight((build == Build.CHILD ? 1.78F : 1.62F) * height);
    }

    private Map<Slot, Integer> colorMap() {
        Map<Slot, Integer> m = new EnumMap<>(Slot.class);
        for (Slot s : Slot.ALL) if (color(s) != s.fallback) m.put(s, color(s));
        return m;
    }

    @Override
    public boolean equals(Object o) {
        return this == o || o instanceof NpcLook l && hash == l.hash && build == l.build && who == l.who && height == l.height && stoop == l.stoop && Arrays.equals(colors, l.colors)
            && parts.equals(l.parts) && face.equals(l.face) && patterns.equals(l.patterns);
    }

    @Override
    public int hashCode() {
        return hash;
    }

    @Override
    public String toString() {
        return "NpcLook[" + build + " " + who + " x" + height + " " + parts + " " + face + "]";
    }

    // ---------------------------------------------------------------- 同期

    private void write(ByteBuf b) {
        b.writeByte(build.ordinal() | who.ordinal() << 3);
        b.writeShort(Math.round(height * 1000F));
        b.writeByte(Math.round(stoop * 4F));
        int mask = 0;
        for (Slot s : Slot.ALL) if (color(s) != s.fallback) mask |= 1 << s.ordinal();
        b.writeMedium(mask);
        for (Slot s : Slot.ALL) if ((mask >> s.ordinal() & 1) != 0) b.writeMedium(color(s));
        int pm = 0;
        for (int i = 0; i < Slot.PATTERNED.length; i++) if (patterns.containsKey(Slot.PATTERNED[i])) pm |= 1 << i;
        b.writeByte(pm);
        for (Slot s : Slot.PATTERNED) {
            Pattern p = patterns.get(s);
            if (p == null) continue;
            LookNames.PATTERNS.write(b, p.name);
            b.writeBoolean(p.color >= 0);
            if (p.color >= 0) b.writeMedium(p.color);
        }
        VarInt.write(b, parts.size());
        for (String p : parts) LookNames.PARTS.write(b, p);
        LookNames.EYES.write(b, face.eye);
        LookNames.BROWS.write(b, face.brow);
        LookNames.MOUTHS.write(b, face.mouth);
        int n = Math.min(face.marks.size(), MAX_MARKS);
        b.writeByte(n | face.wide << 4 | face.rise + 1 << 5);
        for (int i = 0; i < n; i++) LookNames.MARKS.write(b, face.marks.get(i));
    }

    private static NpcLook read(ByteBuf b) {
        int head = b.readUnsignedByte();
        Builder o = builder().build(Build.values()[Math.min(head & 7, Build.values().length - 1)]).who(Who.values()[Math.min(head >> 3, Who.values().length - 1)]);
        o.height(b.readUnsignedShort() / 1000F).stoop(b.readUnsignedByte() / 4F);
        int mask = b.readUnsignedMedium();
        for (Slot s : Slot.ALL) if ((mask >> s.ordinal() & 1) != 0) o.color(s, b.readUnsignedMedium());
        int pm = b.readUnsignedByte();
        for (int i = 0; i < Slot.PATTERNED.length; i++) {
            if ((pm >> i & 1) == 0) continue;
            String name = LookNames.PATTERNS.read(b);
            o.pattern(Slot.PATTERNED[i], name, b.readBoolean() ? b.readUnsignedMedium() : -1);
        }
        int n = VarInt.read(b);
        if (n < 0 || n > MAX_PARTS) throw new io.netty.handler.codec.DecoderException("部品が多すぎる: " + n);
        for (int i = 0; i < n; i++) o.part(LookNames.PARTS.read(b));
        o.eye(LookNames.EYES.read(b)).brow(LookNames.BROWS.read(b)).mouth(LookNames.MOUTHS.read(b));
        int m = b.readUnsignedByte();
        o.place(m >> 4 & 1, (m >> 5) - 1);
        for (int i = m & 15; i > 0; i--) o.mark(LookNames.MARKS.read(b));
        return o.make();
    }

    // ---------------------------------------------------------------- 手で決める

    public static Builder builder() {
        return new Builder();
    }

    /** この見た目を少し変えた物を作る */
    public Builder toBuilder() {
        Builder b = builder().build(build).who(who).height(height).stoop(stoop).eye(face.eye).brow(face.brow).mouth(face.mouth).place(face.wide, face.rise);
        for (Slot s : Slot.ALL) b.color(s, color(s));
        b.patterns.putAll(patterns);
        b.parts.addAll(parts);
        b.marks.addAll(face.marks);
        return b;
    }

    /**
     * <pre>{@code
     * NpcLook osa = NpcLook.builder().build(Build.SLIM).who(Who.WOMAN).color(Slot.CLOTH, 0xA8321F).pattern(Slot.HAORI, "uroko", 0xB23A28)
     *     .eye("glam").brow("arch").mouth("smirk").part("hair/halfup", "top/robe", "bottom/hakama", "obi/sash", "outer/haori", "feet/shiro").make();
     * }</pre>
     */
    public static final class Builder {
        private Build build = Build.NORMAL;
        private Who who = Who.MAN;
        private float height = 1F, stoop;
        private int wide, rise;
        private final Map<Slot, Integer> colors = new EnumMap<>(Slot.class);
        private final Map<Slot, Pattern> patterns = new EnumMap<>(Slot.class);
        private final List<String> parts = new ArrayList<>(), marks = new ArrayList<>();
        private String eye = "brave", brow = "flat", mouth = "line";

        private Builder() {}

        public Builder build(Build v) {
            build = v;
            return this;
        }

        public Builder who(Who v) {
            who = v;
            return this;
        }

        public Builder height(float v) {
            height = Mth.clamp(v, 0.3F, 3F);
            return this;
        }

        public Builder stoop(float v) {
            stoop = Mth.clamp(v, 0F, 60F);
            return this;
        }

        public Builder color(Slot slot, int rgb) {
            colors.put(slot, rgb & 0xFFFFFF);
            return this;
        }

        /** @param rgb 柄の色。負なら共柄 */
        public Builder pattern(Slot slot, @Nullable String name, int rgb) {
            if (name == null || name.isEmpty()) patterns.remove(slot);
            else patterns.put(slot, new Pattern(name, rgb < 0 ? -1 : rgb & 0xFFFFFF));
            return this;
        }

        public Builder part(String... names) {
            for (String n : names) if (!n.isEmpty() && !parts.contains(n)) parts.add(n);
            return this;
        }

        /** 部品を外す。{@code "head/"} のように / で終われば、その種を全部 */
        public Builder remove(String name) {
            parts.removeIf(p -> name.endsWith("/") ? p.startsWith(name) : p.equals(name));
            return this;
        }

        public Builder eye(String v) {
            eye = v;
            return this;
        }

        public Builder brow(String v) {
            brow = v;
            return this;
        }

        public Builder mouth(String v) {
            mouth = v;
            return this;
        }

        /** 目の離れ 0..1 と高さ -1(上)..1(下) */
        public Builder place(int wide, int rise) {
            this.wide = wide;
            this.rise = rise;
            return this;
        }

        public Builder mark(String... names) {
            for (String n : names) if (!n.isEmpty() && !marks.contains(n)) marks.add(n);
            return this;
        }

        public NpcLook make() {
            return new NpcLook(build, who, height, stoop, colors, patterns, parts, new Face(eye, brow, mouth, marks, wide, rise));
        }
    }
}
