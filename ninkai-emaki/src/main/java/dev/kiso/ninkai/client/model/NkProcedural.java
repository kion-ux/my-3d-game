package dev.kiso.ninkai.client.model;

/** クリップでは作れない動き（呼吸、地面合わせ、狙い、変形）を骨に足す差し込み口。クリップと首振りの後、揺れ骨の前に毎フレーム呼ばれる。 */
@FunctionalInterface
public interface NkProcedural {
    /** @param dt 前回からの経過tick */
    void apply(NkModelInstance model, NkMotion motion, double time, float dt);
}
