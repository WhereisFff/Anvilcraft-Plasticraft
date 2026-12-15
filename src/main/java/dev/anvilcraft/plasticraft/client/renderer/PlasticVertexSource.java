package dev.anvilcraft.plasticraft.client.renderer;

import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.rendertype.RenderType;

/** 让模型提取与物品分层共用顶点写入方式，绘制顺序由接收几何的场景决定。 */
@FunctionalInterface
public interface PlasticVertexSource {
    VertexConsumer getBuffer(RenderType type);
}
