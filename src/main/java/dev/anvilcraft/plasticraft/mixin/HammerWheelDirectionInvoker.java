package dev.anvilcraft.plasticraft.mixin;

import dev.anvilcraft.lib.v2.wheel.api.WheelFocusSelection;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.Property;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

import java.util.List;

/** 安装在按钮上的方块沿用铁砧锤的输出方向和同向变体分组。 */
@Mixin(targets = "dev.dubhe.anvilcraft.client.event.HammerWheelDirection", remap = false)
public interface HammerWheelDirectionInvoker {
    @Invoker("selection")
    static @Nullable WheelFocusSelection plasticraft$selection(List<BlockState> states, Property<?> property, BlockState initial) {
        throw new AssertionError();
    }
}
