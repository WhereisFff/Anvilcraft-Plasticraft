package dev.anvilcraft.plasticraft.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import dev.anvilcraft.plasticraft.block.PlasticMoldingChamberStructure;
import dev.anvilcraft.plasticraft.block.PlasticMoldingRegionBlock;
import dev.anvilcraft.plasticraft.block.entity.PlasticMoldingChamberBlockEntity;
import dev.dubhe.anvilcraft.init.block.ModBlockTags;
import dev.dubhe.anvilcraft.item.tool.AnvilHammerItem;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;

/** 加工区域没有独立掉落物，拆卸权限、破坏事件和回收物品都以主机为准。 */
@Mixin(value = AnvilHammerItem.class, remap = false)
abstract class MoldingChamberHammerMixin {
    @WrapMethod(method = "breakBlock")
    private static void plasticraft$dismantleChamber(
        ServerPlayer player, BlockPos pos, ServerLevel level, ItemStack tool, Operation<Void> original
    ) {
        var state = level.getBlockState(pos);
        if (state.getBlock() instanceof PlasticMoldingRegionBlock) {
            var part = state.getValue(PlasticMoldingRegionBlock.PART);
            var controller = PlasticMoldingChamberStructure.controllerPos(pos, state.getValue(PlasticMoldingRegionBlock.FACING), part);
            if (!state.is(ModBlockTags.HAMMER_REMOVABLE)
                || !PlasticMoldingChamberStructure.isValidPart(level, pos, state)
                || !level.mayInteract(player, controller)
                || !(level.getBlockEntity(controller) instanceof PlasticMoldingChamberBlockEntity chamber)
                || !chamber.hasFormingRegionShape(part)) {
                return;
            }
            pos = controller;
        }
        original.call(player, pos, level, tool);
    }
}
