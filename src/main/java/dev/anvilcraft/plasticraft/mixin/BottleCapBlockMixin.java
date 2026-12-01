package dev.anvilcraft.plasticraft.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import dev.anvilcraft.plasticraft.button.ButtonDisplayPower;
import dev.anvilcraft.plasticraft.button.MountedBottleCap;
import dev.dubhe.anvilcraft.block.entity.BigRedButtonBlockEntity;
import dev.dubhe.anvilcraft.block.utility.redstone.BigRedButtonBlock;
import dev.dubhe.anvilcraft.init.block.ModBlockEntities;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(BigRedButtonBlock.class)
abstract class BottleCapBlockMixin {
    @ModifyReturnValue(method = {"getShape", "getCollisionShape"}, at = @At("RETURN"))
    private VoxelShape plasticraft$capShape(VoxelShape original, BlockState state, BlockGetter level, BlockPos pos,
                                            CollisionContext context) {
        if (level.getBlockEntity(pos) instanceof BigRedButtonBlockEntity button && MountedBottleCap.get(button).installed()) {
            return MountedBottleCap.get(button).localShape();
        }
        return original;
    }

    @ModifyReturnValue(method = "getTicker", at = @At("RETURN"))
    private <T extends BlockEntity> @Nullable BlockEntityTicker<T> plasticraft$tickButton(
        @Nullable BlockEntityTicker<T> original, Level level, BlockState state, BlockEntityType<T> type
    ) {
        if (level.isClientSide() || type != ModBlockEntities.BIG_RED_BUTTON.get()) {
            return original;
        }
        return (world, pos, current, entity) -> {
            if (original != null) {
                original.tick(world, pos, current, entity);
            }
            if (entity instanceof BigRedButtonBlockEntity button) {
                MountedBottleCap.get(button).tick();
                ButtonDisplayPower.tick(button);
            }
        };
    }
}
