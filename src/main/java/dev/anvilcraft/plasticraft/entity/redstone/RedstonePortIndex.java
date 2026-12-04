package dev.anvilcraft.plasticraft.entity.redstone;

import it.unimi.dsi.fastutil.longs.Long2IntOpenHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.redstone.NeighborUpdater;
import org.jspecify.annotations.Nullable;

import java.util.Map;

/** 多个宿主或方向可以投影到同一格，最后一个端口移除后才删除该格。 */
final class RedstonePortIndex {
    private final Long2IntOpenHashMap sourceCounts = new Long2IntOpenHashMap();

    boolean contains(BlockPos pos) {
        return this.sourceCounts.containsKey(pos.asLong());
    }

    void replace(Map<SignalKey, ?> previous, Map<SignalKey, ?> replacement) {
        for (SignalKey port : previous.keySet()) {
            if (!replacement.containsKey(port)) {
                long pos = port.sourcePos.asLong();
                if (this.sourceCounts.addTo(pos, -1) == 1) {
                    this.sourceCounts.remove(pos);
                }
            }
        }
        for (SignalKey port : replacement.keySet()) {
            if (!previous.containsKey(port)) {
                this.sourceCounts.addTo(port.sourcePos.asLong(), 1);
            }
        }
    }

    record SignalKey(BlockPos sourcePos, Direction queryDirection) {
        SignalKey {
            sourcePos = sourcePos.immutable();
        }

        void notifyNeighbors(ServerLevel level, Block block, boolean removing) {
            notifyNeighbors(level, this.sourcePos, block, null, removing);
            notifyNeighbors(level, this.receiverPos(), block, this.queryDirection, removing);
        }

        private static void notifyNeighbors(ServerLevel level, BlockPos pos, Block block, @Nullable Direction skip, boolean removing) {
            int x = pos.getX();
            int z = pos.getZ();
            if (!removing || level.hasChunksAt(x - 1, z - 1, x + 1, z + 1)) {
                if (skip == null) {
                    level.updateNeighborsAt(pos, block);
                } else {
                    level.updateNeighborsAtExceptFromFacing(pos, block, skip);
                }
                return;
            }
            // 区块边界的接收方仍须撤销旧信号，只向保留加载的邻格派发更新。
            for (Direction side : NeighborUpdater.UPDATE_ORDER) {
                if (side != skip) {
                    BlockPos neighbor = pos.relative(side);
                    if (level.hasChunkAt(neighbor)) {
                        level.neighborChanged(neighbor, block, pos);
                    }
                }
            }
        }

        BlockPos receiverPos() {
            return this.sourcePos.relative(this.queryDirection.getOpposite());
        }
    }
}
