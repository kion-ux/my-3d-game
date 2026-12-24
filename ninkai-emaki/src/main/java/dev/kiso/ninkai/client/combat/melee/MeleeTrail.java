package dev.kiso.ninkai.client.combat.melee;

/** 型ごとの軌跡。振り始めに1度呼ばれ、{@link MeleeCut#draw} で絵を足す */
@FunctionalInterface
public interface MeleeTrail {
    void play(MeleeCut cut);
}
