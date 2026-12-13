package dev.anvilcraft.plasticraft.mixin;

import net.neoforged.neoforge.fluids.FluidStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

import java.util.List;

/** 本体预览按候选复制液层，染色模拟只能修改该候选的副本。 */
@Mixin(targets = "dev.dubhe.anvilcraft.block.entity.LargeCauldronBlockEntity$PreviewState")
public interface LargeCauldronPreviewAccessor {
    @Accessor("fluids")
    List<FluidStack> plasticraft$getFluids();
}
