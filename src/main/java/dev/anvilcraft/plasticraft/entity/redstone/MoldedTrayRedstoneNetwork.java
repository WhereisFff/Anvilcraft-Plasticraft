package dev.anvilcraft.plasticraft.entity.redstone;

import dev.anvilcraft.plasticraft.entity.PlasticEntityOrientation;
import dev.anvilcraft.plasticraft.entity.UniversalPlasticEntity;
import dev.anvilcraft.plasticraft.entity.redstone.RedstonePortIndex.SignalKey;
import dev.anvilcraft.plasticraft.init.block.PlasticraftBlockTags;
import dev.anvilcraft.plasticraft.molding.product.MoldedPlasticData;
import dev.anvilcraft.plasticraft.molding.product.MoldedTrayCell;
import dev.anvilcraft.plasticraft.molding.product.MoldedTrayComponent;
import dev.anvilcraft.plasticraft.molding.product.MoldedTrayComponentGeometry;
import dev.anvilcraft.plasticraft.molding.product.MoldedTrayComponentPlacement;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.SignalGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DiodeBlock;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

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

/** 将移动支架的方向性输入输出映射到元件真实表面附近的方块格。 */
public final class MoldedTrayRedstoneNetwork {
    private static final Direction[] FACES = Direction.values();
    private static final double FACE_EPSILON = 1.0E-5D;
    private static final Map<Level, Network> NETWORKS = new WeakHashMap<>();
    /** 输出投影可能落入同一宿主的输入候选格，查询期间必须排除自身以免发生回灌。 */
    private static final ThreadLocal<UUID> EXCLUDED_HOST = new ThreadLocal<>();

    private MoldedTrayRedstoneNetwork() {
    }

    public static void update(UniversalPlasticEntity host, MoldedTrayComponent component) {
        update(host, MoldedTrayCell.CENTER, component);
    }

    public static void update(
        UniversalPlasticEntity host,
        MoldedTrayCell cell,
        MoldedTrayComponent component
    ) {
        if (!(host.level() instanceof ServerLevel level)) return;
        long gameTime = level.getGameTime();
        String shapeHash = host.getMoldedData().map(MoldedPlasticData::shapeHash).orElse("");
        int occupiedCellMask = occupiedCellMask(host);
        EntryKey key = new EntryKey(host.getUUID(), cell);
        Entry previous;
        synchronized (NETWORKS) {
            Network network = NETWORKS.computeIfAbsent(level, ignored -> new Network());
            previous = network.entries.get(key);
            if (previous != null && previous.matches(host, component, shapeHash, occupiedCellMask)) {
                network.entries.put(key, previous.refreshed(gameTime));
                return;
            }
        }
        Entry replacement = Entry.create(host, cell, component, shapeHash, occupiedCellMask, gameTime);
        synchronized (NETWORKS) {
            Network network = NETWORKS.computeIfAbsent(level, ignored -> new Network());
            previous = network.entries.put(key, replacement);
            network.sourceIndex.replace(key, previous == null ? Map.of() : previous.ports, replacement.ports);
        }
        notifyChangedPorts(level, previous, replacement);
    }

    public static void remove(UniversalPlasticEntity host) {
        List<Entry> removed = new ArrayList<>();
        synchronized (NETWORKS) {
            Network network = NETWORKS.get(host.level());
            if (network != null) {
                network.entries.entrySet().removeIf(entry -> {
                    boolean matches = entry.getKey().hostId.equals(host.getUUID())
                        && entry.getValue().belongsTo(host);
                    if (matches) {
                        removed.add(entry.getValue());
                        network.sourceIndex.replace(entry.getKey(), entry.getValue().ports, Map.of());
                    }
                    return matches;
                });
            }
        }
        if (host.level() instanceof ServerLevel level) {
            for (Entry entry : removed) notifyChangedPorts(level, entry, null);
        }
    }

    public static void remove(UniversalPlasticEntity host, MoldedTrayCell cell) {
        Entry removed = null;
        EntryKey key = new EntryKey(host.getUUID(), cell);
        synchronized (NETWORKS) {
            Network network = NETWORKS.get(host.level());
            Entry current = network == null ? null : network.entries.get(key);
            if (current != null && current.belongsTo(host)) {
                removed = network.entries.remove(key);
                network.sourceIndex.replace(key, current.ports, Map.of());
            }
        }
        if (removed != null && host.level() instanceof ServerLevel level) {
            notifyChangedPorts(level, removed, null);
        }
    }

    public static int weakSignal(SignalGetter getter, BlockPos sourcePos, Direction queryDirection) {
        return signal(getter, sourcePos, queryDirection, SignalKind.WEAK);
    }

    public static int directSignal(SignalGetter getter, BlockPos sourcePos, Direction queryDirection) {
        return signal(getter, sourcePos, queryDirection, SignalKind.DIRECT);
    }

    public static int controlSignal(
        SignalGetter getter,
        BlockPos sourcePos,
        Direction queryDirection,
        boolean diodesOnly
    ) {
        return signal(
            getter,
            sourcePos,
            queryDirection,
            diodesOnly ? SignalKind.DIODE_CONTROL : SignalKind.WEAK
        );
    }

    /** 返回元件面中心略向内侧所在的方块格。 */
    public static BlockPos componentCell(UniversalPlasticEntity host, Direction localFace) {
        return componentCell(host, MoldedTrayCell.CENTER, localFace);
    }

    public static BlockPos componentCell(
        UniversalPlasticEntity host,
        MoldedTrayCell cell,
        Direction localFace
    ) {
        return faceCenterCell(host, cell, localFace, -FACE_EPSILON);
    }

    /** 返回元件面中心略向外侧首先接触的方块格。 */
    public static BlockPos adjacentCell(UniversalPlasticEntity host, Direction localFace) {
        return adjacentCell(host, MoldedTrayCell.CENTER, localFace);
    }

    public static BlockPos adjacentCell(
        UniversalPlasticEntity host,
        MoldedTrayCell cell,
        Direction localFace
    ) {
        return faceCenterCell(host, cell, localFace, FACE_EPSILON);
    }

    public static BlockPos componentPosition(UniversalPlasticEntity host, MoldedTrayCell cell) {
        MoldedPlasticData data = host.getMoldedData().orElseThrow();
        Vec3 center = MoldedTrayComponentGeometry.localBounds(data, cell).getCenter();
        return BlockPos.containing(host.plasticraft$getGeometry().worldPointAt(
            host.position(),
            host.getOrientation(),
            center
        ));
    }

    /**
     * 返回输入端口由近到远的两个候选层。同层方块都与同一真实面区域相交，
     * 用于非网格对齐时覆盖一个面同时接触的多个方块格。
     */
    public static List<List<BlockPos>> inputCandidateLayers(
        UniversalPlasticEntity host,
        Direction localFace
    ) {
        return inputCandidateLayers(host, MoldedTrayCell.CENTER, localFace);
    }

    public static List<List<BlockPos>> inputCandidateLayers(
        UniversalPlasticEntity host,
        MoldedTrayCell cell,
        Direction localFace
    ) {
        Direction worldFace = host.getOrientation().worldDirection(localFace);
        AABB bounds = host.getMoldedData()
            .map(data -> MoldedTrayComponentGeometry.localBounds(data, cell))
            .map(local -> MoldedTrayPressurePlateSupport.worldBounds(host, local))
            .orElseGet(host::getBoundingBox);
        return MoldedRedstonePortGeometry.candidateLayers(bounds, worldFace);
    }

    /** 返回接收方查询的虚拟信号源位置。支架之间也可以通过未放置方块的格子传递信号。 */
    public static List<BlockPos> outputSourceCells(
        UniversalPlasticEntity host,
        Direction localFace
    ) {
        return outputSourceCells(host, MoldedTrayCell.CENTER, localFace);
    }

    public static List<BlockPos> outputSourceCells(
        UniversalPlasticEntity host,
        MoldedTrayCell cell,
        Direction localFace
    ) {
        Direction worldFace = host.getOrientation().worldDirection(localFace);
        OutputProjection output = outputProjection(host, cell, localFace, null);
        return List.of(output.receiver.relative(worldFace.getOpposite()));
    }

    static boolean shouldPrioritizeDiode(UniversalPlasticEntity host, Direction localOutputFace) {
        return shouldPrioritizeDiode(host, MoldedTrayCell.CENTER, localOutputFace);
    }

    static boolean shouldPrioritizeDiode(
        UniversalPlasticEntity host,
        MoldedTrayCell cell,
        Direction localOutputFace
    ) {
        Direction worldOutputFace = host.getOrientation().worldDirection(localOutputFace);
        OutputProjection output = outputProjection(host, cell, localOutputFace, null);
        if (!output.connected) {
            return false;
        }
        BlockState state = host.level().getBlockState(output.receiver);
        return DiodeBlock.isDiode(state)
            && state.getValue(BlockStateProperties.HORIZONTAL_FACING) != worldOutputFace;
    }

    public static AABB outputRange(UniversalPlasticEntity host, Direction localFace) {
        return outputRange(host, MoldedTrayCell.CENTER, localFace);
    }

    public static AABB outputRange(
        UniversalPlasticEntity host,
        MoldedTrayCell cell,
        Direction localFace
    ) {
        MoldedPlasticData data = host.getMoldedData().orElseThrow();
        AABB localRange = MoldedTrayComponentGeometry.localOutputRange(data, cell, localFace);
        return MoldedTrayPressurePlateSupport.worldBounds(host, localRange);
    }

    public static AABB forwardRange(UniversalPlasticEntity host, Direction localFace, int distance) {
        return forwardRange(host, MoldedTrayCell.CENTER, localFace, distance);
    }

    public static AABB forwardRange(
        UniversalPlasticEntity host,
        MoldedTrayCell cell,
        Direction localFace,
        int distance
    ) {
        if (distance < 1) throw new IllegalArgumentException("Tray component range must be positive");
        BlockPos first = adjacentCell(host, cell, localFace);
        BlockPos last = first.relative(
            host.getOrientation().worldDirection(localFace),
            distance - 1
        );
        return AABB.encapsulatingFullBlocks(first, last);
    }

    static int excludingHost(UniversalPlasticEntity host, IntSupplier query) {
        UUID previous = EXCLUDED_HOST.get();
        EXCLUDED_HOST.set(host.getUUID());
        try {
            return query.getAsInt();
        } finally {
            if (previous == null) EXCLUDED_HOST.remove();
            else EXCLUDED_HOST.set(previous);
        }
    }

    private static BlockPos faceCenterCell(
        UniversalPlasticEntity host,
        MoldedTrayCell cell,
        Direction localFace,
        double offset
    ) {
        PlasticEntityOrientation orientation = host.getOrientation();
        Direction worldFace = orientation.worldDirection(localFace);
        Vec3 localSurface = host.getMoldedData()
            .map(data -> MoldedTrayComponentGeometry.localFaceCenter(data, cell, localFace))
            .orElseGet(() -> host.plasticraft$getGeometry().surfaceCenter(localFace));
        Vec3 surface = host.plasticraft$getGeometry().worldPointAt(
            host.position(),
            orientation,
            localSurface
        );
        return BlockPos.containing(surface.add(
            worldFace.getStepX() * offset,
            worldFace.getStepY() * offset,
            worldFace.getStepZ() * offset
        ));
    }

    private static int containingMinimum(double coordinate) {
        return (int) Math.floor(coordinate + FACE_EPSILON);
    }

    private static int containingMaximum(double coordinate) {
        return (int) Math.floor(coordinate - FACE_EPSILON);
    }

    private static OutputProjection outputProjection(
        UniversalPlasticEntity host,
        MoldedTrayCell cell,
        Direction localFace,
        @Nullable Map<BlockPos, Boolean> receiverStates
    ) {
        Direction worldFace = host.getOrientation().worldDirection(localFace);
        AABB range = outputRange(host, cell, localFace);
        Vec3 faceCenter = range.getCenter().relative(worldFace, -0.5);
        MoldedPlasticData data = host.getMoldedData().orElseThrow();
        // 侧装的薄元件贴近板面，其实际输出轴线会偏离整格中心。
        Vec3 outputCenter = data.contents().trayComponent(cell)
            .map(component -> MoldedTrayComponentGeometry.localInteractionShape(
                data, cell, component.state(), host.level(), host.blockPosition()
            ))
            .filter(shape -> !shape.isEmpty())
            .map(shape -> host.plasticraft$getGeometry()
                .worldPointAt(host.position(), host.getOrientation(), shape.bounds().getCenter()))
            .orElse(faceCenter)
            .with(worldFace.getAxis(), faceCenter.get(worldFace.getAxis()));
        BlockPos front = BlockPos.containing(outputCenter.relative(worldFace, FACE_EPSILON));
        BlockPos next = front.relative(worldFace);
        BlockPos nearest = null;
        boolean nearestAhead = false;
        double nearestDistance = Double.POSITIVE_INFINITY;
        for (BlockPos candidate : BlockPos.betweenClosed(
            containingMinimum(range.minX),
            containingMinimum(range.minY),
            containingMinimum(range.minZ),
            containingMaximum(range.maxX),
            containingMaximum(range.maxY),
            containingMaximum(range.maxZ)
        )) {
            BlockPos position = candidate.immutable();
            boolean receiver = isOutputReceiver(host, position);
            if (receiverStates != null) {
                receiverStates.put(position, receiver);
            }
            boolean ahead = position.equals(front) || position.equals(next);
            if (!receiver || nearestAhead && !ahead) {
                continue;
            }
            double distance = new AABB(position).distanceToSqr(outputCenter);
            if (nearest == null || ahead && !nearestAhead
                || distance < nearestDistance
                || distance == nearestDistance && comparePositions(position, nearest) < 0) {
                nearest = position;
                nearestAhead = ahead;
                nearestDistance = distance;
            }
        }
        return nearest == null ? new OutputProjection(front, false) : new OutputProjection(nearest, true);
    }

    private static boolean isOutputReceiver(UniversalPlasticEntity host, BlockPos position) {
        BlockState state = host.level().getBlockState(position);
        return !state.isAir() && !isFluidBlock(state)
            && !(state.is(PlasticraftBlockTags.PLASTIC_PRODUCTS)
                && position.equals(host.plasticraft$getAnchorBlockPos()));
    }

    private static int comparePositions(BlockPos first, BlockPos second) {
        int x = Integer.compare(first.getX(), second.getX());
        if (x != 0) return x;
        int y = Integer.compare(first.getY(), second.getY());
        return y != 0 ? y : Integer.compare(first.getZ(), second.getZ());
    }

    private static boolean isFluidBlock(BlockState state) {
        return state.getBlock() instanceof LiquidBlock || state.is(Blocks.BUBBLE_COLUMN)
            || !state.getFluidState().isEmpty()
            && state.getFluidState().createLegacyBlock().is(state.getBlock());
    }

    private static int occupiedCellMask(UniversalPlasticEntity host) {
        return host.getMoldedData()
            .map(MoldedPlasticData::contents)
            .map(contents -> contents.trayComponents().stream()
                .map(MoldedTrayComponentPlacement::cell)
                .mapToInt(MoldedTrayCell::bit)
                .reduce(0, (left, right) -> left | right))
            .orElse(0);
    }

    private static int signal(SignalGetter getter, BlockPos sourcePos, Direction queryDirection, SignalKind kind) {
        if (!(getter instanceof Level level)) {
            return 0;
        }
        int available = indexedSignal(level, sourcePos, queryDirection, kind);
        if (available == 0 || EXCLUDED_HOST.get() != null) {
            return available;
        }
        BlockPos source = sourcePos.immutable();
        // 原版接收格读取可能同步加载区块并改变投影；返回前再查询当前已发布的端口。
        if (isFluidBlock(level.getBlockState(source.relative(queryDirection.getOpposite())))) {
            return 0;
        }
        return indexedSignal(level, source, queryDirection, kind);
    }

    private static int indexedSignal(Level level, BlockPos sourcePos, Direction queryDirection, SignalKind kind) {
        synchronized (NETWORKS) {
            Network network = NETWORKS.get(level);
            List<EntryKey> candidates = network == null ? null : network.sourceIndex.candidates(sourcePos, queryDirection);
            if (candidates == null) {
                return 0;
            }
            UUID excludedHost = EXCLUDED_HOST.get();
            long gameTime = level.getGameTime();
            SignalKey key = new SignalKey(sourcePos, queryDirection);
            int result = 0;
            for (int index = 0; index < candidates.size(); index++) {
                EntryKey owner = candidates.get(index);
                if (owner.hostId.equals(excludedHost)) {
                    continue;
                }
                Entry entry = network.entries.get(owner);
                if (gameTime - entry.lastSeenGameTime > 1L) {
                    continue;
                }
                PortSignal port = entry.ports.get(key);
                if (port == null || kind == SignalKind.DIODE_CONTROL && !entry.diode) {
                    continue;
                }
                result = Math.max(result, kind == SignalKind.DIRECT ? port.direct : port.weak);
                if (result >= 15) {
                    return 15;
                }
            }
            return result;
        }
    }

    private static void notifyChangedPorts(
        ServerLevel level,
        Entry previous,
        Entry replacement
    ) {
        Map<SignalKey, PortSignal> before = previous == null ? Map.of() : previous.ports;
        Map<SignalKey, PortSignal> after = replacement == null ? Map.of() : replacement.ports;
        Set<SignalKey> connectedBefore = previous == null ? Set.of() : previous.connectedPorts;
        Set<SignalKey> connectedAfter = replacement == null ? Set.of() : replacement.connectedPorts;
        if (before.equals(after) && connectedBefore.equals(connectedAfter)) return;
        Set<SignalKey> changedPorts = new HashSet<>();
        for (Map.Entry<SignalKey, PortSignal> entry : before.entrySet()) {
            if (!entry.getValue().equals(after.get(entry.getKey()))) {
                changedPorts.add(entry.getKey());
            }
        }
        for (Map.Entry<SignalKey, PortSignal> entry : after.entrySet()) {
            if (!entry.getValue().equals(before.get(entry.getKey()))) {
                changedPorts.add(entry.getKey());
            }
        }
        for (SignalKey key : connectedBefore) {
            if (!connectedAfter.contains(key)) changedPorts.add(key);
        }
        for (SignalKey key : connectedAfter) {
            if (!connectedBefore.contains(key)) changedPorts.add(key);
        }
        Block notifyingBlock = replacement != null
            ? replacement.componentBlock
            : previous.componentBlock;
        for (SignalKey key : changedPorts) {
            if (!connectedBefore.contains(key) && !connectedAfter.contains(key)
                && (replacement != null || level.hasChunkAt(key.receiverPos()))
                && isFluidBlock(level.getBlockState(key.receiverPos()))) {
                continue;
            }
            key.notifyNeighbors(level, notifyingBlock, replacement == null);
        }
    }

    private enum SignalKind {
        WEAK,
        DIRECT,
        DIODE_CONTROL
    }

    private static final class Network {
        private final RedstonePortIndex<EntryKey> sourceIndex = new RedstonePortIndex<>();
        private final Map<EntryKey, Entry> entries = new HashMap<>();
    }

    private record Entry(
        WeakReference<UniversalPlasticEntity> owner,
        MoldedTrayCell cell,
        Vec3 hostPosition,
        PlasticEntityOrientation orientation,
        String shapeHash,
        int occupiedCellMask,
        MoldedTrayComponent sourceComponent,
        Map<BlockPos, Boolean> receiverStates,
        Block componentBlock,
        boolean diode,
        long lastSeenGameTime,
        Map<SignalKey, PortSignal> ports,
        Set<SignalKey> connectedPorts
    ) {
        private static Entry create(
            UniversalPlasticEntity host,
            MoldedTrayCell cell,
            MoldedTrayComponent component,
            String shapeHash,
            int occupiedCellMask,
            long gameTime
        ) {
            Map<SignalKey, PortSignal> ports = new HashMap<>();
            Set<SignalKey> connectedPorts = new HashSet<>();
            Map<BlockPos, Boolean> receiverStates = new HashMap<>();
            PlasticEntityOrientation orientation = host.getOrientation();
            MoldedTrayRedstoneBehavior behavior = MoldedTrayRedstoneBehaviors.find(component.state());
            for (Direction worldQueryDirection : FACES) {
                Direction localQueryDirection = orientation.localDirection(worldQueryDirection);
                Direction outputFace = localQueryDirection.getOpposite();
                int weak = behavior.weakSignal(component, localQueryDirection);
                int direct = behavior.directSignal(component, localQueryDirection, weak);
                if (weak <= 0 && direct <= 0) continue;
                if (cell.relative(outputFace)
                    .filter(neighbor -> (occupiedCellMask & neighbor.bit()) != 0)
                    .isPresent()) {
                    continue;
                }
                PortSignal signal = new PortSignal(weak, direct);
                OutputProjection projection = outputProjection(host, cell, outputFace, receiverStates);
                SignalKey key = new SignalKey(projection.receiver.relative(worldQueryDirection), worldQueryDirection);
                ports.merge(key, signal, PortSignal::maximum);
                if (projection.connected) connectedPorts.add(key);
            }
            return new Entry(
                new WeakReference<>(host),
                cell,
                host.position(),
                orientation,
                shapeHash,
                occupiedCellMask,
                component,
                Map.copyOf(receiverStates),
                component.state().getBlock(),
                behavior.isDiode(),
                gameTime,
                Map.copyOf(ports),
                Set.copyOf(connectedPorts)
            );
        }

        private boolean matches(
            UniversalPlasticEntity host,
            MoldedTrayComponent component,
            String currentShapeHash,
            int currentOccupiedCellMask
        ) {
            if (!this.belongsTo(host)
                || !this.hostPosition.equals(host.position())
                || !this.orientation.equals(host.getOrientation())
                || !this.shapeHash.equals(currentShapeHash)
                || this.occupiedCellMask != currentOccupiedCellMask
                || !this.sourceComponent.hasSameSignalState(component)) {
                return false;
            }
            for (Map.Entry<BlockPos, Boolean> entry : this.receiverStates.entrySet()) {
                if (isOutputReceiver(host, entry.getKey()) != entry.getValue()) {
                    return false;
                }
            }
            return true;
        }

        private boolean belongsTo(UniversalPlasticEntity host) {
            return this.owner.get() == host;
        }

        private Entry refreshed(long gameTime) {
            return new Entry(
                this.owner,
                this.cell,
                this.hostPosition,
                this.orientation,
                this.shapeHash,
                this.occupiedCellMask,
                this.sourceComponent,
                this.receiverStates,
                this.componentBlock,
                this.diode,
                gameTime,
                this.ports,
                this.connectedPorts
            );
        }
    }

    private record EntryKey(UUID hostId, MoldedTrayCell cell) {
    }

    private record OutputProjection(BlockPos receiver, boolean connected) {
    }

    private record PortSignal(int weak, int direct) {
        private PortSignal {
            weak = Math.clamp(weak, 0, 15);
            direct = Math.clamp(direct, 0, 15);
        }

        private PortSignal maximum(PortSignal other) {
            return new PortSignal(Math.max(this.weak, other.weak), Math.max(this.direct, other.direct));
        }
    }
}
