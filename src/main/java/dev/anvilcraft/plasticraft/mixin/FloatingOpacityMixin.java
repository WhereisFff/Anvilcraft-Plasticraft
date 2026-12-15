package dev.anvilcraft.plasticraft.mixin;

import com.llamalad7.mixinextras.sugar.Local;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.anvilcraft.plasticraft.client.gui.floating.WindowOpacity;
import net.minecraft.client.gui.render.GuiRenderer;
import net.minecraft.client.renderer.state.gui.GuiElementRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

import java.util.function.Consumer;

@Mixin(GuiRenderer.class)
abstract class FloatingOpacityMixin {
    @Unique
    private float plasticraft$opacity = 1;

    @ModifyArg(
        method = "addElementsToMeshes",
        at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/state/gui/GuiRenderState;"
            + "forEachElement(Ljava/util/function/Consumer;Lnet/minecraft/client/renderer/state/gui/GuiRenderState$TraverseRange;)V"),
        index = 0
    )
    private Consumer<GuiElementRenderState> plasticraft$readOpacity(Consumer<GuiElementRenderState> draw) {
        this.plasticraft$opacity = 1;
        return element -> {
            if (element instanceof WindowOpacity opacity) {
                this.plasticraft$opacity = opacity.value();
            } else {
                draw.accept(element);
            }
        };
    }

    @ModifyArg(
        method = "addElementToMesh",
        at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/state/gui/GuiElementRenderState;"
            + "buildVertices(Lcom/mojang/blaze3d/vertex/VertexConsumer;)V")
    )
    private VertexConsumer plasticraft$fade(VertexConsumer buffer, @Local(argsOnly = true) GuiElementRenderState element) {
        return WindowOpacity.vertices(buffer, element, this.plasticraft$opacity);
    }
}
