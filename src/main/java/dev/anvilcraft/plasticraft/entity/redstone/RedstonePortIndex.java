package dev.anvilcraft.plasticraft.entity.redstone;

import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.redstone.NeighborUpdater;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/** 按读取方向和源格记录所有投影到该端口的支架元件。 */
final class RedstonePortIndex<K> {
    private final Map<Direction, Long2ObjectOpenHashMap<List<K>>> sources = new EnumMap<>(Direction.class);

    RedstonePortIndex() {
        for (Direction direction : Direction.values()) {
            this.sources.put(direction, new Long2ObjectOpenHashMap<>());
        }
    }

    @Nullable List<K> candidates(BlockPos pos, Direction direction) {
        return this.sources.get(direction).get(pos.asLong());
    }

    void replace(K owner, Map<SignalKey, ?> previous, Map<SignalKey, ?> replacement) {
        for (SignalKey port : previous.keySet()) {
            if (!replacement.containsKey(port)) {
                var sources = this.sources.get(port.queryDirection);
                long pos = port.sourcePos.asLong();
                List<K> owners = sources.get(pos);
                owners.remove(owner);
                if (owners.isEmpty()) {
                    sources.remove(pos);
                }
            }
        }
        for (SignalKey port : replacement.keySet()) {
            if (!previous.containsKey(port)) {
                this.sources.get(port.queryDirection)
                    .computeIfAbsent(port.sourcePos.asLong(), pos -> new ArrayList<>(1)).add(owner);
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
