package dev.kiso.ninkai.client.anim.human;

import javax.annotation.Nullable;

/** ModelPart に足した「曲げ」。null なら完全にバニラどおり（他のMODの模型には何も起きない） */
public interface Bendable {
    @Nullable PartBend ninkai$bend();

    void ninkai$bend(@Nullable PartBend bend);

    /** 輪切りにした箱の控え。0=三人称 / 1=一人称 */
    @Nullable PartBend.Mesh ninkai$mesh(int slot);

    void ninkai$mesh(int slot, PartBend.Mesh mesh);
}
