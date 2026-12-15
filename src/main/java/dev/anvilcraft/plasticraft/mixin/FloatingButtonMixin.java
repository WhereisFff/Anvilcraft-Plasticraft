package dev.anvilcraft.plasticraft.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.mojang.blaze3d.platform.InputConstants;
import dev.anvilcraft.plasticraft.client.gui.floating.FloatingScreens;
import dev.dubhe.anvilcraft.client.gui.component.SwitchableButton;
import dev.dubhe.anvilcraft.client.gui.component.category.CategoryButton;
import dev.dubhe.anvilcraft.client.gui.component.category.CategoryList;
import dev.dubhe.anvilcraft.client.gui.screen.AdvancedComparatorScreen;
import dev.dubhe.anvilcraft.client.gui.screen.CategorySettingsScreen;
import dev.dubhe.anvilcraft.client.gui.screen.StorageScreen;
import net.minecraft.client.gui.components.events.GuiEventListener;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** 本体仓储和元件控件仍使用容器按键编号。仅转换这些控件读取的值，原版按钮继续接收 SDL 事件。 */
@Mixin(
    value = {
        StorageScreen.class, CategorySettingsScreen.class, AdvancedComparatorScreen.class,
        CategoryList.class, CategoryButton.class, SwitchableButton.class
    },
    targets = "dev.dubhe.anvilcraft.client.gui.screen.StorageScreen$1",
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
