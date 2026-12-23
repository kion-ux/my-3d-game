package dev.kiso.ninkai.client.anim.human;

import javax.annotation.Nullable;

/** ModelPart に足した「曲げ」。null なら完全にバニラどおり（他のMODの模型には何も起きない） */
public interface Bendable {
    @Nullable PartBend ninkai$bend();

    void ninkai$bend(@Nullable PartBend bend);

    @Nullable PartBend.Mesh ninkai$mesh();

    void ninkai$mesh(PartBend.Mesh mesh);
}
