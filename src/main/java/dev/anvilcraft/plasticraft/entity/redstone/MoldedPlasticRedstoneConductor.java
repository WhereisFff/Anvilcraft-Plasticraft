package dev.anvilcraft.plasticraft.entity.redstone;

import dev.anvilcraft.plasticraft.entity.AbstractPlasticEntity;
import dev.anvilcraft.plasticraft.entity.UniversalPlasticEntity;
import dev.anvilcraft.plasticraft.entity.physics.PlasticFaceSupport;
import dev.anvilcraft.plasticraft.entity.redstone.RedstonePortIndex.SignalKey;
import dev.anvilcraft.plasticraft.init.block.PlasticraftBlocks;
import dev.anvilcraft.plasticraft.material.PlasticMaterial;
import dev.anvilcraft.plasticraft.molding.product.MoldedPlasticData;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.SignalGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.WeakHashMap;
import java.util.function.IntSupplier;

/** 让外形恰好为一格的成型塑料按真实六面接收并传导红石信号。 */
public final class MoldedPlasticRedstoneConductor {
    private static final double SIZE_EPSILON = 1.0E-7D;
    private static final double FACE_EPSILON = 1.0E-5D;
    private static final Direction[] FACES = Direction.values();
    private static final Map<Level, Network> NETWORKS = new WeakHashMap<>();
    /** 输入查询屏蔽同类导体输出，避免相邻导体用上一刻信号形成无源锁存。 */
    private static final ThreadLocal<Boolean> IGNORE_CONDUCTOR_OUTPUTS = new ThreadLocal<>();

    private MoldedPlasticRedstoneConductor() {
    }

    public static boolean isFullBlockSized(AABB bounds) {
        return Math.abs(bounds.getXsize() - 1.0D) <= SIZE_EPSILON
            && Math.abs(bounds.getYsize() - 1.0D) <= SIZE_EPSILON
            && Math.abs(bounds.getZsize() - 1.0D) <= SIZE_EPSILON;
    }

    public static boolean canSupplyWire(AbstractPlasticEntity host) {
        if (!(host instanceof UniversalPlasticEntity plastic) || !conductsRedstone(plastic)) {
            return false;
        }
        AABB localBounds = plastic.getMoldedData()
            .map(MoldedPlasticData::surfaceBounds)
            .orElseGet(() -> plastic.plasticraft$getGeometry().localBounds());
        return isFullBlockSized(localBounds);
    }

    public static void update(UniversalPlasticEntity host) {
        if (!(host.level() instanceof ServerLevel level)) {
            return;
        }
        if (host.isRemoved() || !canSupplyWire(host)) {
            remove(host);
            return;
        }

        Entry replacement = Entry.create(host, level.getGameTime());
        Entry previous;
        synchronized (NETWORKS) {
            Network network = NETWORKS.computeIfAbsent(level, ignored -> new Network());
            previous = network.entries.put(host.getUUID(), replacement);
            network.sourceIndex.replace(host.getUUID(), previous == null ? Map.of() : previous.ports, replacement.ports);
        }
        notifyChangedPorts(level, previous, replacement);
    }

    public static void remove(UniversalPlasticEntity host) {
        if (!(host.level() instanceof ServerLevel level)) return;
        Entry removed = null;
        synchronized (NETWORKS) {
            Network network = NETWORKS.get(level);
            Entry current = network == null ? null : network.entries.get(host.getUUID());
            if (current != null && current.belongsTo(host)) {
                removed = network.entries.remove(host.getUUID());
                network.sourceIndex.replace(host.getUUID(), current.ports, Map.of());
            }
        }
        if (removed != null) notifyChangedPorts(level, removed, null);
    }

    public static int weakSignal(SignalGetter getter, BlockPos sourcePos, Direction queryDirection) {
        if (!(getter instanceof Level level)) return 0;
        long gameTime = level.getGameTime();
        List<Entry> matching;
        synchronized (NETWORKS) {
            Network network = NETWORKS.get(level);
            List<UUID> candidates = network == null ? null : network.sourceIndex.candidates(sourcePos, queryDirection);
            if (candidates == null) {
                return 0;
            }
            if (Boolean.TRUE.equals(IGNORE_CONDUCTOR_OUTPUTS.get())) {
                return 0;
            }
            matching = new ArrayList<>(candidates.size());
            for (UUID candidate : candidates) {
                Entry entry = network.entries.get(candidate);
                if (gameTime - entry.lastSeenGameTime <= 1L) {
                    matching.add(entry);
                }
            }
        }
        int result = 0;
        for (Entry entry : matching) {
            UniversalPlasticEntity owner = entry.owner.get();
            if (owner == null
                || owner.isRemoved()
                || owner.level() != level
                || !conductsRedstone(owner)) continue;
            result = Math.max(result, receivedDirectSignal(owner, entry.bounds));
            if (result >= 15) return 15;
        }
        return result;
    }

    private static boolean conductsRedstone(UniversalPlasticEntity host) {
        if (PlasticMaterial.fromProductBlock(host.getDisplayState())
            .map(PlasticMaterial::isTransparent).orElse(false)) return false;
        return host.getMoldedData()
            .flatMap(data -> PlasticMaterial.fromMelt(data.material()))
            .map(material -> !material.isTransparent())
            .orElse(true);
    }

    /** 低四位是附着导线收到的信号，高四位排除粉线输入，供网络向粉线输出时使用。 */
    public static int wireInput(ServerLevel level, BlockPos support, BlockPos.MutableBlockPos source) {
        if (!PlasticFaceSupport.conducts(level, support)) {
            return 0;
        }
        int total = 0;
        int nonDust = 0;
        for (Direction face : FACES) {
            source.setWithOffset(support, face);
            BlockState state = level.getBlockState(source);
            int signal = state.getDirectSignal(level, source, face);
            total = Math.max(total, signal);
            if (!state.is(Blocks.REDSTONE_WIRE)) {
                nonDust = Math.max(nonDust, signal);
                if (nonDust == 15) {
                    break;
                }
            }
        }
        return total | nonDust << 4;
    }

    private static int receivedDirectSignal(UniversalPlasticEntity host, AABB bounds) {
        SignalGetter getter = host.level();
        int result = 0;
        for (Direction face : FACES) {
            for (List<BlockPos> layer : candidateLayers(bounds, face)) {
                int layerSignal = 0;
                for (BlockPos source : layer) {
                    int signal = withoutConductorFeedback(
                        host,
                        () -> MoldedRedstoneSignals.directSignal(getter, source, face)
                    );
                    layerSignal = Math.max(layerSignal, signal);
                }
                if (layerSignal <= 0) continue;
                result = Math.max(result, layerSignal);
                break;
            }
            if (result >= 15) return 15;
        }
        return result;
    }

    private static int withoutConductorFeedback(UniversalPlasticEntity host, IntSupplier query) {
        Boolean previous = IGNORE_CONDUCTOR_OUTPUTS.get();
        IGNORE_CONDUCTOR_OUTPUTS.set(true);
        try {
            return MoldedTrayRedstoneNetwork.excludingHost(host, query);
        } finally {
            if (previous == null) IGNORE_CONDUCTOR_OUTPUTS.remove();
            else IGNORE_CONDUCTOR_OUTPUTS.set(previous);
        }
    }

    private static OutputProjection outputProjection(Level level, AABB bounds, Direction face) {
        Vec3 surfaceCenter = surfaceCenter(bounds, face);
        List<List<BlockPos>> layers = candidateLayers(bounds, face);
        for (List<BlockPos> layer : layers) {
            BlockPos receiver = closestPosition(
                layer.stream().filter(position -> isOutputReceiver(level, position)).toList(),
                surfaceCenter
            );
            if (receiver != null) {
                return new OutputProjection(receiver.relative(face.getOpposite()), true);
            }
        }
        BlockPos fallback = closestPosition(layers.getFirst(), surfaceCenter);
        return new OutputProjection(fallback.relative(face.getOpposite()), false);
    }

    private static List<List<BlockPos>> candidateLayers(AABB bounds, Direction face) {
        return MoldedRedstonePortGeometry.candidateLayers(bounds, face);
    }

    private static Vec3 surfaceCenter(AABB bounds, Direction face) {
        Vec3 center = bounds.getCenter();
        return switch (face.getAxis()) {
            case X -> new Vec3(
                face.getAxisDirection() == Direction.AxisDirection.POSITIVE ? bounds.maxX : bounds.minX,
                center.y,
                center.z
            );
            case Y -> new Vec3(
                center.x,
                face.getAxisDirection() == Direction.AxisDirection.POSITIVE ? bounds.maxY : bounds.minY,
                center.z
            );
            case Z -> new Vec3(
                center.x,
                center.y,
                face.getAxisDirection() == Direction.AxisDirection.POSITIVE ? bounds.maxZ : bounds.minZ
            );
        };
    }

    private static BlockPos closestPosition(List<BlockPos> positions, Vec3 target) {
        BlockPos closest = null;
        double closestDistance = Double.POSITIVE_INFINITY;
        for (BlockPos position : positions) {
            double distance = Vec3.atCenterOf(position).distanceToSqr(target);
            if (closest == null
                || distance < closestDistance - FACE_EPSILON
                || Math.abs(distance - closestDistance) <= FACE_EPSILON
                    && comparePositions(position, closest) < 0) {
                closest = position;
                closestDistance = distance;
            }
        }
        return closest;
    }

    private static int comparePositions(BlockPos first, BlockPos second) {
        int x = Integer.compare(first.getX(), second.getX());
        if (x != 0) return x;
        int y = Integer.compare(first.getY(), second.getY());
        return y != 0 ? y : Integer.compare(first.getZ(), second.getZ());
    }

    private static boolean isOutputReceiver(Level level, BlockPos position) {
        BlockState state = level.getBlockState(position);
        return !state.isAir()
            && (state.getFluidState().isEmpty()
                || !state.getFluidState().createLegacyBlock().is(state.getBlock()));
    }

    private static void notifyChangedPorts(ServerLevel level, Entry previous, Entry replacement) {
        Map<SignalKey, Integer> before = previous == null ? Map.of() : previous.ports;
        Map<SignalKey, Integer> after = replacement == null ? Map.of() : replacement.ports;
        Set<SignalKey> connectedBefore = previous == null ? Set.of() : previous.connectedPorts;
        Set<SignalKey> connectedAfter = replacement == null ? Set.of() : replacement.connectedPorts;
        if (before.equals(after) && connectedBefore.equals(connectedAfter)) return;

        Set<SignalKey> changed = new HashSet<>();
        before.forEach((key, signal) -> {
            if (!signal.equals(after.get(key))) changed.add(key);
        });
        after.forEach((key, signal) -> {
            if (!signal.equals(before.get(key))) changed.add(key);
        });
        for (SignalKey key : connectedBefore) {
            if (!connectedAfter.contains(key)) changed.add(key);
        }
        for (SignalKey key : connectedAfter) {
            if (!connectedBefore.contains(key)) changed.add(key);
        }

        UniversalPlasticEntity notifyingOwner = replacement == null ? null : replacement.owner.get();
        if (notifyingOwner == null && previous != null) notifyingOwner = previous.owner.get();
        Block notifyingBlock = notifyingOwner == null
            ? PlasticraftBlocks.UNIVERSAL_PLASTIC.get()
            : notifyingOwner.getDisplayState().getBlock();
        for (SignalKey key : changed) {
            key.notifyNeighbors(level, notifyingBlock, replacement == null);
        }
    }

    private static final class Network {
        private final RedstonePortIndex<UUID> sourceIndex = new RedstonePortIndex<>();
        private final Map<UUID, Entry> entries = new HashMap<>();
    }

    private record Entry(
        WeakReference<UniversalPlasticEntity> owner,
        AABB bounds,
        long lastSeenGameTime,
        Map<SignalKey, Integer> ports,
        Set<SignalKey> connectedPorts
    ) {
        private static Entry create(UniversalPlasticEntity host, long gameTime) {
            AABB bounds = host.getBoundingBox();
            int signal = receivedDirectSignal(host, bounds);
            Map<SignalKey, Integer> ports = new HashMap<>();
            Set<SignalKey> connected = new HashSet<>();
            for (Direction outputFace : FACES) {
                OutputProjection projection = outputProjection(host.level(), bounds, outputFace);
                SignalKey key = new SignalKey(projection.sourcePos, outputFace.getOpposite());
                ports.merge(key, signal, Math::max);
                if (projection.connected) connected.add(key);
            }
            return new Entry(
                new WeakReference<>(host),
                bounds,
                gameTime,
                Map.copyOf(ports),
                Set.copyOf(connected)
            );
        }

        private boolean belongsTo(UniversalPlasticEntity host) {
            return this.owner.get() == host;
        }
    }

    private record OutputProjection(BlockPos sourcePos, boolean connected) {
        private OutputProjection {
            sourcePos = sourcePos.immutable();
        }
    }
}
