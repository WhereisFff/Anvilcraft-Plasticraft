package dev.anvilcraft.plasticraft.mixin;

import net.minecraft.network.chat.Component;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.Property;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

/** 方块的方向与副属性使用铁砧锤轮盘的本地化名称。 */
@Mixin(targets = "dev.dubhe.anvilcraft.client.gui.screen.HammerWheelLabel", remap = false)
public interface HammerWheelLabelInvoker {
    @Invoker("describe")
    static Component plasticraft$describe(BlockState state, Property<?> property) {
        throw new AssertionError();
    }
}
