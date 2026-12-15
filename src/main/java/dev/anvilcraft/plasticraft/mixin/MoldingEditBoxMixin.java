package dev.anvilcraft.plasticraft.mixin;

import dev.anvilcraft.plasticraft.client.gui.screen.MoldingEditBox;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import org.joml.Vector2f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArgs;
import org.spongepowered.asm.mixin.injection.invoke.arg.Args;

/** 输入法候选窗和预编辑文字在界面矩阵弹出后显示，需要把光标位置转换为窗口坐标。 */
@Mixin(EditBox.class)
abstract class MoldingEditBoxMixin {
    @ModifyArgs(
        method = "extractWidgetRenderState",
        at = @At(value = "INVOKE", target = "Lcom/mojang/blaze3d/platform/TextInputManager;setTextInputArea(IIII)V")
    )
    private void plasticraft$inputArea(Args args, GuiGraphicsExtractor graphics) {
        if ((Object) this instanceof MoldingEditBox) {
            plasticraft$transform(args, 0, graphics);
            plasticraft$transform(args, 2, graphics);
        }
    }

    @ModifyArgs(
        method = "extractWidgetRenderState",
        at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/components/IMEPreeditOverlay;updateInputPosition(II)V")
    )
    private void plasticraft$preeditPosition(Args args, GuiGraphicsExtractor graphics) {
        if ((Object) this instanceof MoldingEditBox) {
            plasticraft$transform(args, 0, graphics);
        }
    }

    @Unique
    private static void plasticraft$transform(Args args, int index, GuiGraphicsExtractor graphics) {
        int x = args.get(index);
        int y = args.get(index + 1);
        Vector2f point = graphics.pose().transformPosition(x, y, new Vector2f());
        args.set(index, Math.round(point.x));
        args.set(index + 1, Math.round(point.y));
    }
}
