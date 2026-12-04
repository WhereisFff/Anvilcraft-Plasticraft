package dev.anvilcraft.plasticraft.mixin;

import dev.anvilcraft.plasticraft.entity.redstone.MoldedPlasticRedstoneConductor;
import dev.anvilcraft.plasticraft.entity.redstone.PlasticWireInputs;
import it.unimi.dsi.fastutil.longs.LongIterator;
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

    @Override
    public void plasticraft$addSupport(BlockPos support) {
        if (this.plasticraft$supports == null) {
            this.plasticraft$supports = new LongOpenHashSet(2);
        }
        this.plasticraft$supports.add(support.asLong());
    }

    @Override
    public int plasticraft$sampleSupports(ServerLevel level) {
        if (this.plasticraft$supports == null) {
            return 0;
        }
        int total = 0;
        int nonDust = 0;
        for (LongIterator it = this.plasticraft$supports.iterator(); it.hasNext();) {
            int signal = MoldedPlasticRedstoneConductor.wireInput(level, BlockPos.of(it.nextLong()));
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
