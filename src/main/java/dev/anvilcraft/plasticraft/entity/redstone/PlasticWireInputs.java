package dev.anvilcraft.plasticraft.entity.redstone;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;

/** 导线网络保存建网时接触的塑料支撑位置。 */
public interface PlasticWireInputs {
    void plasticraft$addSupport(BlockPos support);

    int plasticraft$sampleSupports(ServerLevel level);

    int plasticraft$nonDustSupportPower();
}
