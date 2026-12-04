package dev.anvilcraft.plasticraft.mixin;

import dev.anvilcraft.plasticraft.entity.redstone.MoldedPlasticRedstoneConductor;
import dev.anvilcraft.plasticraft.entity.redstone.PlasticWireInputs;
import it.unimi.dsi.fastutil.longs.LongArrays;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;

/** 同一网络从一格塑料上的多根导线取电时，只采样一次支撑格。 */
@Mixin(targets = "dev.dubhe.anvilcraft.block.RedstoneWireNetworkManager$Network")
abstract class AnvilWireNetworkInputsMixin implements PlasticWireInputs {
    @Unique
    private @Nullable LongOpenHashSet plasticraft$supports;
    @Unique
    private int plasticraft$nonDustSupportPower;

    @Unique
    private long[] plasticraft$samplingPositions = LongArrays.EMPTY_ARRAY;
    @Unique
    private BlockPos.@Nullable MutableBlockPos plasticraft$supportCursor;
    @Unique
    private BlockPos.@Nullable MutableBlockPos plasticraft$sourceCursor;

    @Override
    public void plasticraft$addSupport(BlockPos support) {
        if (this.plasticraft$supports == null) {
            this.plasticraft$supports = new LongOpenHashSet(2);
        }
        if (this.plasticraft$supports.add(support.asLong())) {
            this.plasticraft$samplingPositions = LongArrays.EMPTY_ARRAY;
        }
    }

    @Override
    public int plasticraft$sampleSupports(ServerLevel level) {
        if (this.plasticraft$supports == null) {
            return 0;
        }
        if (this.plasticraft$samplingPositions.length == 0) {
            this.plasticraft$samplingPositions = this.plasticraft$supports.toLongArray();
        }
        if (this.plasticraft$supportCursor == null || this.plasticraft$sourceCursor == null) {
            this.plasticraft$supportCursor = new BlockPos.MutableBlockPos();
            this.plasticraft$sourceCursor = new BlockPos.MutableBlockPos();
        }
        int total = 0;
        int nonDust = 0;
        for (long position : this.plasticraft$samplingPositions) {
            int signal = MoldedPlasticRedstoneConductor.wireInput(
                level, this.plasticraft$supportCursor.set(position), this.plasticraft$sourceCursor
            );
            total = Math.max(total, signal & 15);
            nonDust = Math.max(nonDust, signal >>> 4);
            if (nonDust == 15) {
                break;
            }
        }
        this.plasticraft$nonDustSupportPower = nonDust;
        return total;
    }

    @Override
    public int plasticraft$nonDustSupportPower() {
        return this.plasticraft$nonDustSupportPower;
    }
}
