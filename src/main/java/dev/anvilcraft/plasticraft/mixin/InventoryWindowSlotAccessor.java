package dev.anvilcraft.plasticraft.mixin;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
import org.spongepowered.asm.mixin.gen.Invoker;

/** 复用原界面的实际命中检测，避免在配方书盖住物品栏时操作隐藏的槽位。 */
@Mixin(AbstractContainerScreen.class)
public interface InventoryWindowSlotAccessor {
    @Accessor("doubleclick")
    boolean plasticraft$isDoubleClick();

    @Accessor("lastQuickMoved")
    void plasticraft$setLastQuickMoved(ItemStack stack);

    @Invoker("findSlot")
    @Nullable Slot plasticraft$slotAt(double x, double y);

    @Invoker("isHovering")
    boolean plasticraft$hovering(Slot slot, double x, double y);

    @Invoker("renderFloatingItem")
    void plasticraft$renderItem(GuiGraphics graphics, ItemStack stack, int x, int y, @Nullable String count);
}
