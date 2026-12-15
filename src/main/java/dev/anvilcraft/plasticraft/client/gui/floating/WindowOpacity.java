package dev.anvilcraft.plasticraft.client.gui.floating;

import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.navigation.ScreenRectangle;
import net.minecraft.client.gui.render.TextureSetup;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.state.gui.GuiElementRenderState;
import net.minecraft.util.ARGB;
import net.neoforged.neoforge.client.model.pipeline.VertexConsumerWrapper;
import org.jspecify.annotations.Nullable;

/** 在独立绘制层记录透明度变化，待物品图集、字形和实体预览转成顶点后统一应用。 */
public record WindowOpacity(float value) implements GuiElementRenderState {
    private static final ScreenRectangle BOUNDS = new ScreenRectangle(0, 0, 1, 1);

    static void begin(GuiGraphicsExtractor graphics, float opacity) {
        graphics.nextStratum();
        graphics.submitGuiElementRenderState(new WindowOpacity(opacity));
        graphics.nextStratum();
    }

    @Override
    public RenderPipeline pipeline() {
        return RenderPipelines.GUI;
    }

    @Override
    public TextureSetup textureSetup() {
        return TextureSetup.noTexture();
    }

    @Override
    public ScreenRectangle bounds() {
        return BOUNDS;
    }

    @Override
    public @Nullable ScreenRectangle scissorArea() {
        return null;
    }

    @Override
    public void buildVertices(VertexConsumer buffer) {
        // 仅标明两层之间的透明度切换，本身没有几何图形。
    }

    public static VertexConsumer vertices(VertexConsumer buffer, GuiElementRenderState element, float opacity) {
        if (opacity >= 1) {
            return buffer;
        }
        // 物品图集使用预乘透明度，必须同比缩小颜色分量，否则淡入时物品会发亮。
        boolean premultiplied = element.pipeline() == RenderPipelines.GUI_TEXTURED_PREMULTIPLIED_ALPHA;
        return new VertexConsumerWrapper(buffer) {
            @Override
            public VertexConsumer setColor(int color) {
                return this.setColor(ARGB.red(color), ARGB.green(color), ARGB.blue(color), ARGB.alpha(color));
            }

            @Override
            public VertexConsumer setColor(int r, int g, int b, int a) {
                if (premultiplied) {
                    r = Math.round(r * opacity);
                    g = Math.round(g * opacity);
                    b = Math.round(b * opacity);
                }
                this.parent.setColor(r, g, b, Math.round(a * opacity));
                return this;
            }
        };
    }
}
