package dev.anvilcraft.plasticraft.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.mojang.blaze3d.platform.TextInputManager;
import dev.anvilcraft.plasticraft.client.gui.floating.FloatingScreens;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.IMEPreeditOverlay;
import org.joml.Vector2f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** 输入法使用整个屏幕的坐标，浮窗中的光标位置还需应用窗口的位移和缩放。 */
@Mixin({EditBox.class, IMEPreeditOverlay.class})
abstract class FloatingTextInputMixin {
    @WrapOperation(
        method = {"extractWidgetRenderState", "extractRenderState"},
        at = @At(value = "INVOKE", target = "Lcom/mojang/blaze3d/platform/TextInputManager;setTextInputArea(IIII)V")
    )
    private void plasticraft$inputArea(
        TextInputManager manager, int x0, int y0, int x1, int y1, Operation<Void> original,
        @Local(argsOnly = true) GuiGraphicsExtractor graphics
    ) {
        if (FloatingScreens.overlay(graphics) == graphics) {
            original.call(manager, x0, y0, x1, y1);
            return;
        }
        var start = graphics.pose().transformPosition(x0, y0, new Vector2f());
        var end = graphics.pose().transformPosition(x1, y1, new Vector2f());
        original.call(manager, (int) Math.floor(start.x), (int) Math.floor(start.y), (int) Math.ceil(end.x), (int) Math.ceil(end.y));
    }
}
