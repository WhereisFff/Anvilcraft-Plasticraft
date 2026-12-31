package dev.anvilcraft.plasticraft.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import dev.anvilcraft.plasticraft.block.UniversalPlasticBlock;
import dev.anvilcraft.plasticraft.entity.AbstractPlasticEntity;
import dev.anvilcraft.plasticraft.molding.product.MoldedPlasticData;
import dev.anvilcraft.plasticraft.molding.type.MoldingProductTypes;
import net.minecraft.core.BlockPos;
import net.minecraft.network.protocol.game.ServerboundPickItemFromEntityPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** 中键将塑料制品转换成可重新放置的物品。 */
@Mixin(ServerGamePacketListenerImpl.class)
abstract class PlasticEntityPickBlockMixin {
    @WrapOperation(
        method = "handlePickItemFromBlock",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/server/network/ServerGamePacketListenerImpl;addBlockDataToItem("
                     + "Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/server/level/ServerLevel;"
                     + "Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/item/ItemStack;)V"
        )
    )
    private void plasticraft$keepDetachedTankPick(
        BlockState state, ServerLevel level, BlockPos pos, ItemStack stack, Operation<Void> original
    ) {
        // 实体物品组件已含独立流体快照，绑定块的额外数据仍引用原仓储。
        if (state.getBlock() instanceof UniversalPlasticBlock
            && MoldedPlasticData.get(stack).filter(data -> MoldingProductTypes.isTank(data.finalType())).isPresent()) {
            return;
        }
        original.call(state, level, pos, stack);
    }

    @WrapOperation(
        method = "handlePickItemFromEntity",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/world/entity/Entity;"
                     + "getPickResult()Lnet/minecraft/world/item/ItemStack;"
        )
    )
    private ItemStack plasticraft$preservePlasticEntityDataWhenControlDown(
        Entity entity,
        Operation<ItemStack> original,
        @Local(argsOnly = true) ServerboundPickItemFromEntityPacket packet
    ) {
        if (packet.includeData() && entity instanceof AbstractPlasticEntity plastic) {
            return plastic.getCompletePickResult();
        }
        return original.call(entity);
    }
}
