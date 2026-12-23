package dev.shirushi.engine.model;

/** 頂点の受け口。Minecraftでは VertexConsumer、labでは自前の描画へ流す。四頂点で一枚。 */
public interface VertexSink {
    void vertex(float x, float y, float z, float u, float v, int argb, int light, int overlay, float nx, float ny, float nz);
}
