package dev.kiso.ninkai.entity;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.kiso.ninkai.combat.clash.Pattern;
import dev.kiso.ninkai.combat.clash.Rank;
import dev.kiso.ninkai.jutsu.Jutsu;
import dev.kiso.ninkai.jutsu.NkJutsu;
import dev.kiso.ninkai.jutsu.School;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import javax.annotation.Nullable;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;

/**
 * 人型の敵の職能。{@code data/<名前空間>/ninkai/npc/<id>.json}。体格・得物・術の組・性格・レベルをここだけで決める。
 * まだ無いアイテムや術の名を書いてもよい（ある物だけが使われる）。
 */
public record ShinobiProfile(String faction, Role role, Build build, Body body, Arms arms, Arts arts, Temper temper, String signature) {
    /** 戦いの中での持ち場 */
    public enum Role {
        /** 前へ出て打ち合う */
        GRUNT,
        /** 味方の後ろで印を結ぶ */
        CASTER,
        /** 高い所や背後を取る */
        SHADOW,
        /** 重く、受けられない攻めを混ぜる */
        BRUTE,
        /** 離れて射る */
        ARCHER,
        /** 束ねる者 */
        CAPTAIN;

        public static final Codec<Role> CODEC = Codec.STRING.xmap(s -> valueOf(s.toUpperCase(Locale.ROOT)), r -> r.name().toLowerCase(Locale.ROOT));
    }

    /** 体つき。声と足音が変わる */
    public enum Build {
        YASE, NAMI, OO;

        public static final Codec<Build> CODEC = Codec.STRING.xmap(s -> valueOf(s.toUpperCase(Locale.ROOT)), r -> r.name().toLowerCase(Locale.ROOT));

        /** 声の音 ID の頭 */
        public String voice() {
            return "people." + name().toLowerCase(Locale.ROOT) + ".";
        }
    }

    /** 基準 + 1レベルごとの伸び */
    public record Grow(float base, float per) {
        public static final Codec<Grow> CODEC = Codec.FLOAT.listOf(1, 2).xmap(l -> new Grow(l.get(0), l.size() > 1 ? l.get(1) : 0F), g -> List.of(g.base, g.per));

        public float at(int level) {
            return base + per * (level - 1);
        }
    }

    public record Span(int min, int max) {
        public static final Codec<Span> CODEC = Codec.INT.listOf(2, 2).xmap(l -> new Span(l.get(0), Math.max(l.get(0), l.get(1))), s -> List.of(s.min, s.max));

        int clampLevel(int v) {
            return Mth.clamp(v, min, max);
        }

        public int pick(RandomSource r) {
            return Mth.nextInt(r, min, max);
        }
    }

    public record Body(Span level, Grow health, Grow damage, Grow armor, float speed, float scale, float steady) {
        static final Codec<Body> CODEC = RecordCodecBuilder.create(i -> i.group(
            Span.CODEC.fieldOf("level").forGetter(Body::level),
            Grow.CODEC.fieldOf("health").forGetter(Body::health),
            Grow.CODEC.fieldOf("damage").forGetter(Body::damage),
            Grow.CODEC.optionalFieldOf("armor", new Grow(0, 0)).forGetter(Body::armor),
            Codec.FLOAT.optionalFieldOf("speed", 0.30F).forGetter(Body::speed),
            Codec.FLOAT.optionalFieldOf("scale", 1F).forGetter(Body::scale),
            Codec.FLOAT.optionalFieldOf("steady", 0F).forGetter(Body::steady)
        ).apply(i, Body::new));
    }

    /** 得物の候補。先に書いた物から順に、いまのゲームに在る物を使う */
    public record Weapon(List<ResourceLocation> items, int weight) {
        static final Codec<Weapon> CODEC = RecordCodecBuilder.create(i -> i.group(
            ResourceLocation.CODEC.listOf().fieldOf("items").forGetter(Weapon::items),
            Codec.INT.optionalFieldOf("weight", 1).forGetter(Weapon::weight)
        ).apply(i, Weapon::new));

        Item item() {
            for (ResourceLocation id : items) {
                Optional<Item> it = BuiltInRegistries.ITEM.getOptional(id);
                if (it.isPresent()) return it.get();
            }
            return Items.AIR;
        }
    }

    /** 投げる忍具。fan 本まで扇に投げる */
    public record Tool(ResourceLocation item, Span fan, int level, int weight) {
        static final Codec<Tool> CODEC = RecordCodecBuilder.create(i -> i.group(
            ResourceLocation.CODEC.fieldOf("id").forGetter(Tool::item),
            Span.CODEC.optionalFieldOf("fan", new Span(1, 1)).forGetter(Tool::fan),
            Codec.INT.optionalFieldOf("level", 1).forGetter(Tool::level),
            Codec.INT.optionalFieldOf("weight", 1).forGetter(Tool::weight)
        ).apply(i, Tool::new));
    }

    /** 得物と打ち合い。rank=腕前(genin/chuunin/jounin/boss)、patterns=攻めの型、pace=拍の速さ(小さいほど速い) */
    public record Arms(String rank, float pace, List<String> patterns, List<Weapon> weapons, List<Tool> tools, Span throwPause) {
        static final Codec<Arms> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.STRING.optionalFieldOf("rank", "genin").forGetter(Arms::rank),
            Codec.FLOAT.optionalFieldOf("pace", 1F).forGetter(Arms::pace),
            Codec.STRING.listOf().optionalFieldOf("patterns", List.of()).forGetter(Arms::patterns),
            Weapon.CODEC.listOf().optionalFieldOf("weapons", List.of()).forGetter(Arms::weapons),
            Tool.CODEC.listOf().optionalFieldOf("tools", List.of()).forGetter(Arms::tools),
            Span.CODEC.optionalFieldOf("throw_pause", new Span(90, 160)).forGetter(Arms::throwPause)
        ).apply(i, Arms::new));
    }

    /** range を書かなければ、術に書かれた間合いを使う */
    public record Technique(ResourceLocation id, int level, int weight, Optional<Span> range) {
        static final Codec<Technique> CODEC = RecordCodecBuilder.create(i -> i.group(
            ResourceLocation.CODEC.fieldOf("id").forGetter(Technique::id),
            Codec.INT.optionalFieldOf("level", 1).forGetter(Technique::level),
            Codec.INT.optionalFieldOf("weight", 2).forGetter(Technique::weight),
            Span.CODEC.optionalFieldOf("range").forGetter(Technique::range)
        ).apply(i, Technique::new));

        @Nullable
        public Jutsu jutsu() {
            return NkJutsu.REGISTRY.getOptional(id).orElse(null);
        }
    }

    /** 術。schools から count 系統を持って生まれ、その系統の術だけを使う。sign=1印の tick（レベルの低い時, 高い時） */
    public record Arts(List<String> schools, int count, List<Technique> techniques, Span sign, Span pause) {
        static final Arts NONE = new Arts(List.of(), 0, List.of(), new Span(6, 10), new Span(100, 180));
        static final Codec<Arts> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.STRING.listOf().optionalFieldOf("schools", List.of()).forGetter(Arts::schools),
            Codec.INT.optionalFieldOf("count", 1).forGetter(Arts::count),
            Technique.CODEC.listOf().fieldOf("techniques").forGetter(Arts::techniques),
            Span.CODEC.optionalFieldOf("sign", new Span(6, 10)).forGetter(Arts::sign),
            Span.CODEC.optionalFieldOf("pause", new Span(100, 180)).forGetter(Arts::pause)
        ).apply(i, Arts::new));

        /** 今のゲームに術が一つでもある系統 */
        public List<School> open() {
            List<School> out = new ArrayList<>();
            for (String s : schools) {
                School k;
                try {
                    k = School.valueOf(s.toUpperCase(Locale.ROOT));
                } catch (IllegalArgumentException e) {
                    continue;
                }
                for (Technique t : techniques) {
                    Jutsu j = t.jutsu();
                    if (j != null && j.school() == k) {
                        out.add(k);
                        break;
                    }
                }
            }
            return out;
        }
    }

    /**
     * 性格。
     *
     * @param courage    仲間が倒れても退かない度合い 0..1
     * @param guard      寄られた時に受ける割合
     * @param dodge      寄られた時に跳び退く割合
     * @param substitute 変わり身の回数
     * @param smoke      追い詰められて煙で退く割合
     * @param sight      見える距離
     */
    public record Temper(float courage, float guard, float dodge, int substitute, float smoke, float sight) {
        static final Temper PLAIN = new Temper(0.5F, 0.3F, 0.3F, 0, 0.3F, 24F);
        static final Codec<Temper> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.FLOAT.optionalFieldOf("courage", 0.5F).forGetter(Temper::courage),
            Codec.FLOAT.optionalFieldOf("guard", 0.3F).forGetter(Temper::guard),
            Codec.FLOAT.optionalFieldOf("dodge", 0.3F).forGetter(Temper::dodge),
            Codec.INT.optionalFieldOf("substitute", 0).forGetter(Temper::substitute),
            Codec.FLOAT.optionalFieldOf("smoke", 0.3F).forGetter(Temper::smoke),
            Codec.FLOAT.optionalFieldOf("sight", 24F).forGetter(Temper::sight)
        ).apply(i, Temper::new));
    }

    public static final Codec<ShinobiProfile> CODEC = RecordCodecBuilder.create(i -> i.group(
        Codec.STRING.fieldOf("faction").forGetter(ShinobiProfile::faction),
        Role.CODEC.fieldOf("role").forGetter(ShinobiProfile::role),
        Build.CODEC.optionalFieldOf("build", Build.NAMI).forGetter(ShinobiProfile::build),
        Body.CODEC.fieldOf("body").forGetter(ShinobiProfile::body),
        Arms.CODEC.fieldOf("arms").forGetter(ShinobiProfile::arms),
        Arts.CODEC.optionalFieldOf("arts", Arts.NONE).forGetter(ShinobiProfile::arts),
        Temper.CODEC.optionalFieldOf("temper", Temper.PLAIN).forGetter(ShinobiProfile::temper),
        Codec.STRING.optionalFieldOf("signature", "").forGetter(ShinobiProfile::signature)
    ).apply(i, ShinobiProfile::new));

    /** 読み込みに失敗しても立っていられるだけの、素手の下っ端 */
    static final ShinobiProfile FALLBACK = new ShinobiProfile("kokujou", Role.GRUNT, Build.NAMI, new Body(new Span(1, 10), new Grow(20, 1), new Grow(5, 0.3F), new Grow(0, 0), 0.3F, 1F, 0F),
        new Arms("genin", 1.15F, List.of(), List.of(), List.of(), new Span(90, 160)), Arts.NONE, Temper.PLAIN, "");

    /** 打ち合いの腕前。レベルが職能の幅の上半分に入ると、一段強く弾く */
    public Rank rank(int level, float eager) {
        Rank base = switch (arms.rank) {
            case "chuunin" -> Rank.CHUUNIN;
            case "jounin" -> Rank.JOUNIN;
            case "boss" -> Rank.BOSS;
            default -> Rank.GENIN;
        };
        List<Pattern> own = new ArrayList<>();
        for (String s : arms.patterns) {
            Pattern p = Patterns.get(s);
            if (p != null) own.add(p);
        }
        float skill = Mth.clamp((level - body.level.min) / (float) Math.max(1, body.level.max - body.level.min), 0F, 1F);
        // 実戦の者は、稽古の木人より よく弾き、息継ぎが短い
        return new Rank(base.name(), Math.min(0.92F, base.deflect() * 0.85F + 0.17F + 0.12F * skill), Math.min(0.95F, base.block() * 0.8F + 0.2F + 0.1F * skill), Math.max(1, base.strongMin() - 1), base.strongMax(), Math.round(base.restMin() * (0.72F - 0.22F * skill)),
            Math.round(base.restMax() * (0.72F - 0.22F * skill)), arms.pace * (1F - 0.12F * skill) * eager, own.isEmpty() ? base.patterns() : own);
    }
}
