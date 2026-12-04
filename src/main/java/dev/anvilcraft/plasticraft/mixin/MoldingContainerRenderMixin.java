package dev.anvilcraft.plasticraft.mixin;

import dev.anvilcraft.plasticraft.client.gui.screen.PlasticMoldingChamberScreen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.neoforged.neoforge.client.event.ContainerScreenEvent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

@Mixin(value = ContainerScreenEvent.Render.class, remap = false)
abstract class MoldingContainerRenderMixin {
    // 前景和背景事件使用整屏坐标，原版槽位仍使用传给容器的逻辑坐标。
    @ModifyVariable(method = "<init>", at = @At("LOAD"), argsOnly = true, ordinal = 0)
    private int plasticraft$screenMouseX(int mouseX, AbstractContainerScreen<?> container) {
        return container instanceof PlasticMoldingChamberScreen screen ? screen.screenMouseX() : mouseX;
    }

    @ModifyVariable(method = "<init>", at = @At("LOAD"), argsOnly = true, ordinal = 1)
    private int plasticraft$screenMouseY(int mouseY, AbstractContainerScreen<?> container) {
        return container instanceof PlasticMoldingChamberScreen screen ? screen.screenMouseY() : mouseY;
    }
}
