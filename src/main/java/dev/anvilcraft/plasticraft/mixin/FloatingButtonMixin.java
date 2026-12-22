package dev.anvilcraft.plasticraft.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import dev.anvilcraft.plasticraft.client.gui.ContainerButton;
import dev.anvilcraft.plasticraft.client.gui.floating.FloatingScreens;
import dev.dubhe.anvilcraft.client.gui.component.category.CategoryButton;
import dev.dubhe.anvilcraft.client.gui.component.category.CategoryList;
import dev.dubhe.anvilcraft.client.gui.screen.CategorySettingsScreen;
import net.minecraft.client.gui.components.events.GuiEventListener;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** 分类界面仍按容器编号处理鼠标按键。 */
@Mixin(value = {CategorySettingsScreen.class, CategoryList.class, CategoryButton.class}, remap = false)
abstract class FloatingButtonMixin {
    // 各控件可独立改用原版左右键判断。只转换旧输入方法直接读取的键号，跳过本体自己的转换方法。
    @ModifyExpressionValue(
        method = {
            "mouseClicked(Lnet/minecraft/client/input/MouseButtonEvent;Z)Z",
            "mouseReleased(Lnet/minecraft/client/input/MouseButtonEvent;)Z",
            "onPress(Lnet/minecraft/client/input/InputWithModifiers;)V",
            "isValidClickButton(Lnet/minecraft/client/input/MouseButtonInfo;)Z"
        },
        at = {
            @At(value = "INVOKE", target = "Lnet/minecraft/client/input/MouseButtonEvent;button()I"),
            @At(value = "INVOKE", target = "Lnet/minecraft/client/input/MouseButtonInfo;button()I")
        },
        require = 0,
        expect = 0
    )
    private int plasticraft$containerButton(int button) {
        if (!FloatingScreens.owns((GuiEventListener) (Object) this)) {
            return button;
        }
        return ContainerButton.fromMouse(button);
    }
}
