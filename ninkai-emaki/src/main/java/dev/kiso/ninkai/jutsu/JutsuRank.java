package dev.kiso.ninkai.jutsu;

import net.minecraft.util.StringRepresentable;

/** 術の等級。{@code level}=習得に必要な忍レベル、{@code baseDamage}=威力の目安（ハート2個=4.0）。 */
public enum JutsuRank implements StringRepresentable {
    E("e", 1, 4F, 0xB8B8B8),
    D("d", 3, 6F, 0x8FD16A),
    C("c", 8, 9F, 0x58B5F0),
    B("b", 18, 14F, 0xB07CF0),
    A("a", 32, 22F, 0xF0A63C),
    S("s", 50, 36F, 0xF04848);

    private final String id;
    public final int level;
    public final float baseDamage;
    public final int color;

    JutsuRank(String id, int level, float baseDamage, int color) {
        this.id = id;
        this.level = level;
        this.baseDamage = baseDamage;
        this.color = color;
    }

    @Override
    public String getSerializedName() {
        return id;
    }
}
