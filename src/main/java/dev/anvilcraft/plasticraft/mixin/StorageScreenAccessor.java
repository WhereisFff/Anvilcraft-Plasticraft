package dev.anvilcraft.plasticraft.mixin;

import dev.dubhe.anvilcraft.client.gui.screen.StorageScreen;
import it.unimi.dsi.fastutil.ints.IntList;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
import org.spongepowered.asm.mixin.gen.Invoker;

/** 在仓储操作完成前保持窗口有效，让鼠标物品的服务端结果能返回原界面。 */
@Mixin(StorageScreen.class)
public interface StorageScreenAccessor {
    @Accessor("interactionPending")
    boolean plasticraft$interactionPending();

    @Accessor("order")
    IntList plasticraft$order();

    @Accessor("displayOrder")
    IntList plasticraft$displayOrder();

    @Invoker("reorder")
    void plasticraft$reorder();

    @Invoker("isBulkActionDown")
    boolean plasticraft$bulkActionDown();

    @Invoker("isOrderPreserveKey")
    boolean plasticraft$orderKey(int key);

    @Invoker("queueQuickMove")
    void plasticraft$queueQuickMove(int slot);

    @Invoker("getStorageSlot")
    @Nullable Integer plasticraft$storageSlot(double x, double y);

    @Accessor("quickMoveDragging")
    boolean plasticraft$quickMoveDragging();

    @Invoker("finishQuickMove")
    void plasticraft$finishQuickMove();
}
