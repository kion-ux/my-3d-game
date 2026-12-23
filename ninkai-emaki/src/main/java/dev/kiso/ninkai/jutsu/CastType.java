package dev.kiso.ninkai.jutsu;

/** 印を結び終えたあとの発動方式。 */
public enum CastType {
    /** 即時発動。execute が1回呼ばれる */
    INSTANT,
    /** 発動キーを押し続けて溜め、離すと execute。ctx.charge() が 0..1 */
    CHARGE,
    /** 押している間 channelTick が毎tick呼ばれ、離す/チャクラ切れで channelEnd */
    CHANNEL,
    /** 発動するたびにオン/オフ。オンの間 toggleTick が毎tick呼ばれ、チャクラを維持消費する */
    TOGGLE,
    /** 術装モードに入る（大扇・墨鷹騎乗など）。JutsuMode を参照 */
    MODE
}
