package dev.anvilcraft.plasticraft.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.mojang.blaze3d.platform.InputConstants;
import dev.anvilcraft.plasticraft.client.gui.floating.FloatingScreens;
import dev.dubhe.anvilcraft.client.gui.component.SwitchableButton;
import dev.dubhe.anvilcraft.client.gui.component.category.CategoryButton;
import dev.dubhe.anvilcraft.client.gui.component.category.CategoryList;
import dev.dubhe.anvilcraft.client.gui.screen.AdvancedComparatorScreen;
import dev.dubhe.anvilcraft.client.gui.screen.CategorySettingsScreen;
import net.minecraft.client.gui.components.events.GuiEventListener;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** 仅为按容器编号处理输入的分类和比较器控件转换鼠标按键。 */
@Mixin(
    value = {
        CategorySettingsScreen.class, AdvancedComparatorScreen.class,
        CategoryList.class, CategoryButton.class, SwitchableButton.class
    },
    remap = false
)
abstract class FloatingButtonMixin {
    @ModifyExpressionValue(
        method = "*",
        at = {
            @At(value = "INVOKE", target = "Lnet/minecraft/client/input/MouseButtonEvent;button()I"),
            @At(value = "INVOKE", target = "Lnet/minecraft/client/input/MouseButtonInfo;button()I")
        }
    )
    private int plasticraft$containerButton(int button) {
        if (!FloatingScreens.owns((GuiEventListener) (Object) this)) {
            return button;
        }
        return switch (button) {
            case InputConstants.MOUSE_BUTTON_LEFT -> 0;
            case InputConstants.MOUSE_BUTTON_RIGHT -> 1;
            default -> button;
        };
    }
}
