package dev.anvilcraft.plasticraft.mixin;

import com.llamalad7.mixinextras.sugar.Local;
import dev.anvilcraft.plasticraft.entity.MoldedContainerPorts;
import dev.anvilcraft.plasticraft.entity.UniversalPlasticEntity;
import dev.dubhe.anvilcraft.api.fluid.network.FluidContainerLookup;
import dev.dubhe.anvilcraft.api.fluid.network.FluidNetworkScanner;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.function.Predicate;

/** 管道可能接在中心格以外的罐壁或锅壁上，扫描和缓存复查必须识别同一个管口。 */
@Mixin(FluidContainerLookup.class)
abstract class PlasticFluidTransferMixin {
    @ModifyArg(
        method = "findAll(Lnet/minecraft/world/level/Level;Lnet/minecraft/core/BlockPos;Lnet/minecraft/core/Direction;"
            + "Lnet/minecraft/world/level/block/entity/BlockEntity;)Ljava/util/List;",
        at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/Level;getEntitiesOfClass("
            + "Ljava/lang/Class;Lnet/minecraft/world/phys/AABB;Ljava/util/function/Predicate;)Ljava/util/List;"),
        index = 2
    )
    private static Predicate<Entity> plasticraft$findWall(
        Predicate<Entity> original, @Local(argsOnly = true) BlockPos pos, @Local(argsOnly = true) @Nullable Direction side
    ) {
        if (side == null) {
            return original;
        }
        return entity -> entity instanceof UniversalPlasticEntity container && MoldedContainerPorts.applies(container)
            ? container.isAlive() && MoldedContainerPorts.hasPort(container, pos, side)
            : original.test(entity);
    }

    @Inject(method = "isEntityConnectedToPipe", at = @At("HEAD"), cancellable = true)
    private static void plasticraft$checkWall(
        Level level, BlockPos pos, Direction side, Entity entity, CallbackInfoReturnable<Boolean> callback
    ) {
        if (entity instanceof UniversalPlasticEntity container && MoldedContainerPorts.applies(container)) {
            BlockPos pipe = pos.relative(side);
            callback.setReturnValue(container.isAlive() && level.isLoaded(pipe)
                && FluidNetworkScanner.hasAnyConnectionToward(level.getBlockState(pipe), side.getOpposite())
                && MoldedContainerPorts.hasPort(container, pos, side));
        }
    }
}
