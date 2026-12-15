package dev.anvilcraft.plasticraft.recipe;

import dev.anvilcraft.plasticraft.network.PlasticOilCatalysisSyncPacket;
import dev.anvilcraft.plasticraft.recipe.PlasticOilCatalysis.Progress;
import dev.anvilcraft.plasticraft.recipe.PlasticOilCatalysis.Reaction;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.ChunkPos;
import net.neoforged.neoforge.network.PacketDistributor;
import org.jspecify.annotations.Nullable;

import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.WeakHashMap;

/** 限流并分发塑料油催化的客户端视觉进度。 */
public final class PlasticOilCatalysisVisualSync {
    private static final int MIN_PERIODIC_SYNC_TICKS = 2;
    private static final int MAX_PERIODIC_SYNC_TICKS = 20;
    private static final float MAX_PROGRESS_PER_SYNC = 0.025F;
    private static final float RATE_EPSILON = 1.0E-7F;
    private static final float CORRECTION_EPSILON = 0.005F;
    private static final Map<ServerLevel, Map<Long, LastSync>> LAST_SYNCS = new WeakHashMap<>();

    private static final Map<Entity, LastSync> ENTITY_SYNCS = new WeakHashMap<>();

    private PlasticOilCatalysisVisualSync() {
    }

    static void update(ServerLevel level, BlockPos pos, @Nullable Entity owner, Progress state, double workPerTick) {
        float progress = normalize(state.work());
        float rate = normalize(workPerTick);

        long gameTime = level.getGameTime();
        LastSync previous = owner == null
            ? LAST_SYNCS.getOrDefault(level, Map.of()).get(pos.asLong())
            : ENTITY_SYNCS.get(owner);
        boolean shouldSend = previous == null;
        if (previous != null) {
            float expected = Math.clamp(
                previous.progress() + previous.rate() * (gameTime - previous.gameTime()),
                0.0F,
                1.0F
            );
            shouldSend = Math.abs(previous.rate() - rate) > RATE_EPSILON
                || Math.abs(expected - progress) > CORRECTION_EPSILON
                || gameTime - previous.gameTime() >= syncInterval(rate);
        }
        if (!shouldSend) {
            return;
        }
        var packet = packet(pos, owner, state.reaction(), progress, rate, gameTime);
        PacketDistributor.sendToPlayersTrackingChunk(level, ChunkPos.containing(pos), packet);
        var sent = new LastSync(progress, rate, gameTime);
        if (owner == null) {
            LAST_SYNCS.computeIfAbsent(level, ignored -> new HashMap<>()).put(pos.asLong(), sent);
        } else {
            ENTITY_SYNCS.put(owner, sent);
        }
    }

    static void complete(ServerLevel level, BlockPos pos, @Nullable Entity owner, Reaction reaction) {
        removeLastSync(level, pos, owner);
        PacketDistributor.sendToPlayersTrackingChunk(
            level,
            ChunkPos.containing(pos),
            packet(pos, owner, reaction, 1, 0, level.getGameTime())
        );
    }

    static void clear(ServerLevel level, BlockPos pos, @Nullable Entity owner) {
        removeLastSync(level, pos, owner);
        PacketDistributor.sendToPlayersTrackingChunk(
            level,
            ChunkPos.containing(pos),
            packet(pos, owner, null, 0, 0, level.getGameTime())
        );
    }

    static void sendToPlayer(ServerLevel level, ServerPlayer player, BlockPos pos, Progress state) {
        PacketDistributor.sendToPlayer(
            player,
            packet(pos, null, state.reaction(), normalize(state.work()), 0, level.getGameTime())
        );
    }

    private static PlasticOilCatalysisSyncPacket packet(
        BlockPos pos,
        @Nullable Entity owner,
        @Nullable Reaction reaction,
        float progress,
        float rate,
        long gameTime
    ) {
        return new PlasticOilCatalysisSyncPacket(pos.immutable(), Optional.ofNullable(owner).map(Entity::getUUID),
            Optional.ofNullable(reaction), progress, rate, gameTime);
    }

    private static float normalize(double work) {
        return (float) Math.clamp(work / PlasticOilCatalysis.BASE_WORK, 0.0D, 1.0D);
    }

    private static int syncInterval(float rate) {
        if (rate <= RATE_EPSILON) return MAX_PERIODIC_SYNC_TICKS;
        return Math.clamp(
            Mth.ceil(MAX_PROGRESS_PER_SYNC / rate),
            MIN_PERIODIC_SYNC_TICKS,
            MAX_PERIODIC_SYNC_TICKS
        );
    }

    private static void removeLastSync(ServerLevel level, BlockPos pos, @Nullable Entity owner) {
        if (owner != null) {
            ENTITY_SYNCS.remove(owner);
            return;
        }
        Map<Long, LastSync> levelSyncs = LAST_SYNCS.get(level);
        if (levelSyncs != null) {
            levelSyncs.remove(pos.asLong());
            if (levelSyncs.isEmpty()) {
                LAST_SYNCS.remove(level);
            }
        }
    }

    private record LastSync(float progress, float rate, long gameTime) {
    }
}
