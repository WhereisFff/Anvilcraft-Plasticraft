package dev.anvilcraft.plasticraft.mixin;

import dev.anvilcraft.lib.v2.wheel.api.WheelMenuModel;
import dev.dubhe.anvilcraft.client.gui.screen.AnvilHammerScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.Property;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

import java.util.List;

/** 从原生锤轮盘取得带模型边界和光照设置的按钮图标。 */
@Mixin(value = AnvilHammerScreen.class, remap = false)
public interface ButtonWheelModelInvoker {
    @Invoker("createModel")
    static WheelMenuModel plasticraft$createModel(BlockPos pos, BlockState initial, Property<?> property, List<BlockState> states) {
        throw new AssertionError();
    }
}
