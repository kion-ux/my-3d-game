package dev.kiso.ninkai.entity.look;

/** 見た目を {@link NpcLook} で持つ実体。描画は client.entity.NpcRenderer が受け持つ */
public interface Dressed {
    /** 今の見た目。同期前なら {@link NpcLook#EMPTY} */
    NpcLook npcLook();
}
