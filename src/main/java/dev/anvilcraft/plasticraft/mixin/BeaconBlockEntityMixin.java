package dev.anvilcraft.plasticraft.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.anvilcraft.plasticraft.entity.ClearPlasticBeaconInteraction;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.entity.BeaconBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** 让信标将无方块占位的透明塑料实体视作对应颜色的染色玻璃。 */
@Mixin(BeaconBlockEntity.class)
abstract class BeaconBlockEntityMixin {
    @WrapOperation(
        method = "tick",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/world/level/Level;getHeight"
                + "(Lnet/minecraft/world/level/levelgen/Heightmap$Types;II)I"
        )
    )
    private static int plasticraft$extendBeamScanForClearPlastic(
        Level level,
        Heightmap.Types heightmapType,
        int x,
        int z,
        Operation<Integer> original
    ) {
        return ClearPlasticBeaconInteraction.scanHeight(level, x, z, original.call(level, heightmapType, x, z));
    }

    @WrapOperation(
        method = "tick",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/world/level/block/state/BlockState;getBeaconColorMultiplier"
                + "(Lnet/minecraft/world/level/LevelReader;Lnet/minecraft/core/BlockPos;"
                + "Lnet/minecraft/core/BlockPos;)Ljava/lang/Integer;"
        )
    )
    private static @Nullable Integer plasticraft$readClearPlasticBeamColor(
        BlockState state,
        LevelReader levelReader,
        BlockPos beamPos,
        BlockPos beaconPos,
        Operation<@Nullable Integer> original
    ) {
        Integer color = original.call(state, levelReader, beamPos, beaconPos);
        if (color != null || !(levelReader instanceof Level level)) {
            return color;
        }
        return ClearPlasticBeaconInteraction.beamColorAt(level, beamPos);
    }
}
