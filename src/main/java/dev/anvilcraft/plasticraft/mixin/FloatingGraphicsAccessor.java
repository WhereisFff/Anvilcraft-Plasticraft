package dev.anvilcraft.plasticraft.mixin;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.state.gui.GuiRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** 共享本帧的绘制队列，让各浮窗独立提取裁剪、光标和提示框。 */
@Mixin(GuiGraphicsExtractor.class)
public interface FloatingGraphicsAccessor {
    @Accessor("guiRenderState")
    GuiRenderState plasticraft$renderState();
}
