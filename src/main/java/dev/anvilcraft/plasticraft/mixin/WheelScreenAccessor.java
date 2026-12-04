package dev.anvilcraft.plasticraft.mixin;

import dev.anvilcraft.lib.v2.wheel.api.WheelMenuModel;
import dev.anvilcraft.lib.v2.wheel.client.gui.component.WheelWidget;
import dev.anvilcraft.lib.v2.wheel.client.gui.screen.WheelScreen;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
import org.spongepowered.asm.mixin.gen.Invoker;

/** 轮盘的世界预览与松键操作使用砧库当前页面的同一选项。 */
@Mixin(value = WheelScreen.class, remap = false)
public interface WheelScreenAccessor {
    @Accessor("model")
    WheelMenuModel plasticraft$model();

    @Invoker("selectedEntryIndex")
    int plasticraft$selectedEntryIndex();

    @Invoker("selectFocusEntry")
    void plasticraft$selectFocusEntry(int index);

    @Accessor("wheelWidget")
    @Nullable WheelWidget plasticraft$widget();
}
