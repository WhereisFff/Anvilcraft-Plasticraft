package dev.anvilcraft.plasticraft.client.molding.scene;

/** 面顶点的 UV 指向当前帧的图集区域，线框和控件只使用位置与颜色。 */
public record EditorVertex(float x, float y, float z, int color, float u, float v) {
    public EditorVertex(float x, float y, float z, int color) {
        this(x, y, z, color, 0, 0);
    }
}
