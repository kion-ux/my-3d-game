package dev.kiso.ninkai.combat.terrain;

/** 術による地形変化の扱い */
public enum TerrainMode {
    /** 破壊しない（土壁など、術として立ち上げた物だけは一時的に現れる） */
    OFF,
    /** 壊れるが、しばらくすると元に戻る */
    TEMPORARY,
    /** 戻らない（立ち上げた物は増殖を防ぐため、このときも一時的） */
    PERMANENT
}
