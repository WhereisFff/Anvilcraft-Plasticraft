package dev.anvilcraft.plasticraft.client.renderer;

import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.anvilcraft.plasticraft.init.PlasticraftDataComponents;
import dev.anvilcraft.plasticraft.item.ImprintedSheetItem;
import dev.anvilcraft.plasticraft.molding.imprint.ImprintPattern;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.navigation.ScreenRectangle;
import net.minecraft.client.gui.render.TextureSetup;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.state.gui.GuiElementRenderState;
import net.minecraft.world.item.ItemStack;
import org.joml.Matrix3x2f;
import org.joml.Matrix3x2fc;
import org.jspecify.annotations.Nullable;

/** 两种印品按物品栈中的原始像素和透明度显示，共用磁盘预览的边框。 */
final class ImprintPatternPreview {
    private ImprintPatternPreview() {
    }

    static @Nullable ImprintPattern pattern(ItemStack stack) {
        if (!(stack.getItem() instanceof ImprintedSheetItem)) {
            return null;
        }
        ImprintPattern pattern = stack.get(PlasticraftDataComponents.IMPRINT_PATTERN.get());
        return pattern == null || pattern.meltCost() == 0 ? null : pattern;
    }

    static void render(GuiGraphicsExtractor graphics, ImprintPattern pattern, int x, int y, int size) {
        if (size > 0) {
            graphics.submitGuiElementRenderState(layer(pattern, graphics.pose(), x, y, size, graphics.peekScissorStack()));
        }
    }

    static GuiElementRenderState layer(ImprintPattern pattern, Matrix3x2fc parentPose, int x, int y, int size,
                                       @Nullable ScreenRectangle clip) {
        int inner = size - 2 * Math.min(4, size / 8);
        float scale = (float) inner / Math.max(pattern.width(), pattern.height());
        float width = Math.max(1, pattern.width() * scale);
        float height = Math.max(1, pattern.height() * scale);
        Matrix3x2f pose = new Matrix3x2f(parentPose)
            .translate(x + (size - width) / 2, y + (size - height) / 2)
            .scale(width / pattern.width(), height / pattern.height());
        var bounds = new ScreenRectangle(0, 0, pattern.width(), pattern.height()).transformMaxBounds(pose);
        return new Pixels(pattern, pose, clip, clip == null ? bounds : bounds.intersection(clip));
    }

    private record Pixels(ImprintPattern pattern, Matrix3x2f pose, @Nullable ScreenRectangle scissorArea,
                          @Nullable ScreenRectangle bounds) implements GuiElementRenderState {
        @Override
        public RenderPipeline pipeline() {
            return RenderPipelines.GUI;
        }

        @Override
        public TextureSetup textureSetup() {
            return TextureSetup.noTexture();
        }

        @Override
        public void buildVertices(VertexConsumer buffer) {
            for (int y = 0; y < pattern.height(); y++) {
                for (int x = 0; x < pattern.width();) {
                    int left = x++;
                    int color = pattern.argb(left, y);
                    while (x < pattern.width() && pattern.argb(x, y) == color) {
                        x++;
                    }
                    if ((color >>> 24) != 0) {
                        buffer.addVertexWith2DPose(pose, left, y).setColor(color);
                        buffer.addVertexWith2DPose(pose, left, y + 1).setColor(color);
                        buffer.addVertexWith2DPose(pose, x, y + 1).setColor(color);
                        buffer.addVertexWith2DPose(pose, x, y).setColor(color);
                    }
                }
            }
        }
    }
}
