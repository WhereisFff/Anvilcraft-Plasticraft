package dev.anvilcraft.plasticraft.mixin;

import net.minecraft.client.gui.components.inventory.SlotWidget;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

import java.util.Set;

/** 从背包拖入浮窗时，释放事件由浮窗处理，原菜单需要同时结束分堆。 */
@Mixin(AbstractContainerScreen.class)
public interface FloatingContainerAccessor {
    @Accessor("isQuickCrafting")
    void plasticraft$quickCrafting(boolean active);

    @Accessor("quickCraftSlots")
    Set<SlotWidget> plasticraft$quickCraftSlots();
}
