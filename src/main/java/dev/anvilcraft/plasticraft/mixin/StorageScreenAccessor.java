package dev.anvilcraft.plasticraft.mixin;

import dev.anvilcraft.lib.v2.util.Scrollable;
import dev.dubhe.anvilcraft.client.gui.screen.StorageScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.gen.Accessor;

/** 在仓储操作完成前保持窗口有效，让鼠标物品的服务端结果能返回原界面。 */
@Mixin(StorageScreen.class)
public interface StorageScreenAccessor {
    @Accessor("interactionPending")
    boolean plasticraft$interactionPending();

    @Accessor("storageScrollable")
    Scrollable plasticraft$storageScroll();

    @Mutable
    @Accessor("storageScrollable")
    void plasticraft$storageScroll(Scrollable scroll);
}
