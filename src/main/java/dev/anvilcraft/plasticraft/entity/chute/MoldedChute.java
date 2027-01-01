package dev.anvilcraft.plasticraft.entity.chute;

import dev.anvilcraft.plasticraft.entity.UniversalPlasticEntity;
import dev.anvilcraft.plasticraft.molding.bake.ChutePort;
import dev.anvilcraft.plasticraft.molding.product.ChuteContents;
import dev.anvilcraft.plasticraft.molding.product.ChuteMode;
import dev.dubhe.anvilcraft.AnvilCraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.protocol.game.ClientboundSetEntityMotionPacket;
import net.minecraft.network.protocol.game.ClientboundTeleportEntityPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.PositionMoveRotation;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.transfer.ResourceHandler;
import net.neoforged.neoforge.transfer.item.ItemResource;
import net.neoforged.neoforge.transfer.transaction.Transaction;
import net.neoforged.neoforge.transfer.transaction.TransactionContext;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;

/** 管口跟随实体姿态，粘合为方块后继续沿用同一组缓存、冷却和传输规则。 */
public final class MoldedChute {
    private final UniversalPlasticEntity host;
    private final List<ChutePort> ports;
    private final ChuteInventory inventory;
    private final List<ItemEntity> ejected = new ArrayList<>();
    private final Map<Direction, Side> sides = new EnumMap<>(Direction.class);
    private long readyAt;
    private @Nullable BlockPos comparatorSource;
    private int lastSignal;
    private Vec3 gravity = Vec3.ZERO;
    private boolean magnetic;
    private List<ChuteMode> settings = List.of();
    private @Nullable ChuteLayout layout;

    public MoldedChute(UniversalPlasticEntity host, ChuteContents contents, Consumer<ChuteContents> changed) {
        this.host = host;
        this.ports = host.getMoldedData().orElseThrow().chutePorts();
        this.inventory = new ChuteInventory(contents, snapshot -> {
            changed.accept(snapshot);
            this.updateComparator(this.host.plasticraft$getAnchorBlockPos());
        });
    }

    UniversalPlasticEntity host() {
        return this.host;
    }

    public List<ChutePort> ports() {
        return this.ports;
    }

    public ChuteInventory inventory() {
        return this.inventory;
    }

    public ChuteLayout layout() {
        Vec3 current = ChuteLayout.localGravity(this.host);
        if (this.layout == null || !current.equals(this.gravity) || this.magnetic != this.host.isMagnetized()
            || this.settings != this.inventory.modes()) {
            this.gravity = current;
            this.magnetic = this.host.isMagnetized();
            this.settings = this.inventory.modes();
            this.layout = ChuteLayout.resolve(this.ports, current, this.magnetic, this.settings);
        }
        return this.layout;
    }

    /** 粘合态由方块直接提供读数，活动实体只占用自身锚点。 */
    public static int comparatorSignal(Level level, BlockPos pos, int original) {
        if (!level.isEmptyBlock(pos)) {
            return original;
        }
        int signal = -1;
        for (var entity : level.getEntitiesOfClass(UniversalPlasticEntity.class, new AABB(pos),
            plastic -> plastic.isAlive() && plastic.isMoldedChute() && plastic.plasticraft$getAnchorBlockPos().equals(pos))) {
            signal = Math.max(signal, entity.chute().inventory.signal());
        }
        return signal < 0 ? original : signal;
    }

    private void updateComparator(BlockPos anchor) {
        if (!this.host.isAddedToLevel() || !(this.host.level() instanceof ServerLevel level)) {
            return;
        }
        int signal = this.inventory.signal();
        if (anchor.equals(this.comparatorSource) && signal == this.lastSignal) {
            return;
        }
        if (!anchor.equals(this.comparatorSource)) {
            this.removeComparatorSource();
        }
        this.comparatorSource = anchor;
        this.lastSignal = signal;
        level.updateNeighbourForOutputSignal(anchor, this.host.getDisplayState().getBlock());
    }

    public void removeComparatorSource() {
        if (this.comparatorSource != null && this.host.level() instanceof ServerLevel level) {
            var pos = this.comparatorSource;
            this.comparatorSource = null;
            if (level.isLoaded(pos)) {
                level.updateNeighbourForOutputSignal(pos, this.host.getDisplayState().getBlock());
            }
        }
    }

    public void tick(ServerLevel level, BlockPos anchor) {
        if (!anchor.equals(this.comparatorSource)) {
            this.updateComparator(anchor);
        }
        this.tickEjected(level);
        if (this.readyAt > level.getGameTime() || level.hasNeighborSignal(anchor)) {
            return;
        }
        ChuteLayout flow = this.layout();
        if (flow.outputs().isEmpty() && flow.overflows().isEmpty() && flow.inputs().isEmpty()) {
            return;
        }
        this.inventory.batch(() -> {
            boolean moved = this.distribute(level, flow.outputs());
            moved |= this.distribute(level, flow.overflows());
            for (int index : flow.inputs()) {
                if (this.inventory.full()) {
                    break;
                }
                moved |= this.endpoint(level, index).receive();
            }
            // 管内掉落物与入口是否接入容器无关，多入口也只检查一次管身。
            if (!this.inventory.full()) {
                moved |= this.collectItems(level.getEntitiesOfClass(ItemEntity.class, this.host.getBoundingBox(),
                    item -> item.isAlive() && this.insideChannel(item.getBoundingBox().getCenter())));
            }
            if (moved) {
                this.delay(level.getGameTime());
            }
        });
    }

    private boolean distribute(ServerLevel level, List<Integer> indices) {
        if (indices.isEmpty() || this.inventory.isEmpty()) {
            return false;
        }
        List<ChuteDistribution.Outlet> outlets = new ArrayList<>(indices.size());
        for (int index : indices) {
            outlets.add(this.endpoint(level, index));
        }
        return ChuteDistribution.distribute(this.inventory, outlets);
    }

    private ChuteEndpoint endpoint(ServerLevel level, int index) {
        return new ChuteEndpoint(level, this, ChuteLayout.worldPort(this.host, this.ports.get(index)));
    }

    void delay(long tick) {
        this.readyAt = tick + AnvilCraft.CONFIG.machines.chuteMaxCooldown;
    }

    public long readyAt() {
        return this.readyAt;
    }

    public void restoreCooldown(long tick) {
        this.readyAt = tick;
    }

    void track(ItemEntity item) {
        this.ejected.add(item);
    }

    private boolean insideChannel(Vec3 center) {
        var local = this.host.plasticraft$getGeometry().localPointAt(this.host.position(), this.host.getOrientation(), center);
        return this.host.getMoldedData().orElseThrow().isInsideCavity(local);
    }

    boolean collectItems(List<ItemEntity> items) {
        boolean moved = false;
        for (var item : items) {
            var stack = item.getItem();
            if (stack.isEmpty() || this.ejected.contains(item)) {
                continue;
            }
            try (Transaction transaction = Transaction.openRoot()) {
                int inserted = this.inventory.insert(ItemResource.of(stack), stack.getCount(), transaction);
                if (inserted > 0) {
                    transaction.commit();
                    if (inserted == stack.getCount()) {
                        item.discard();
                    } else {
                        item.setItem(stack.copyWithCount(stack.getCount() - inserted));
                    }
                    moved = true;
                }
            }
            if (this.inventory.full()) {
                break;
            }
        }
        return moved;
    }

    private void tickEjected(ServerLevel level) {
        if (this.ejected.isEmpty()) {
            return;
        }
        this.ejected.removeIf(item -> {
            if (!item.isAlive() || item.tickCount >= 20 || item.level() != level) {
                return true;
            }
            if (item.onGround()) {
                level.getChunkSource().sendToTrackingPlayersAndSelf(item, ClientboundTeleportEntityPacket.teleport(
                    item.getId(), PositionMoveRotation.of(item), Set.of(), true));
                level.getChunkSource().sendToTrackingPlayersAndSelf(item, new ClientboundSetEntityMotionPacket(item));
                return true;
            }
            return false;
        });
    }

    public @Nullable ResourceHandler<ItemResource> access(@Nullable Direction side, @Nullable BlockPos anchor) {
        if (side == null) {
            return this.inventory;
        }
        var access = this.sides.computeIfAbsent(side, direction -> new Side(direction, anchor));
        return access.allows(true) || access.allows(false) ? access : null;
    }

    // 自动化设备可以缓存能力引用，旋转和改向后仍需以当前管口为准。
    private final class Side implements ResourceHandler<ItemResource> {
        private final Direction direction;

        private final @Nullable AABB adjacent;

        private Side(Direction direction, @Nullable BlockPos anchor) {
            this.direction = direction;
            this.adjacent = anchor == null ? null : new AABB(anchor.relative(direction));
        }

        private boolean allows(boolean input) {
            var layout = layout();
            Direction local = host.getOrientation().localDirection(this.direction);
            for (int index : input ? layout.inputs() : layout.outputs()) {
                var port = ports.get(index);
                if (port.face() == local && (this.adjacent == null
                    || ChuteEndpoint.contacts(ChuteLayout.worldPort(host, port), this.adjacent))) {
                    return true;
                }
            }
            return false;
        }

        @Override
        public int size() {
            return inventory.size();
        }

        @Override
        public ItemResource getResource(int index) {
            return inventory.getResource(index);
        }

        @Override
        public long getAmountAsLong(int index) {
            return inventory.getAmountAsLong(index);
        }

        @Override
        public long getCapacityAsLong(int index, ItemResource resource) {
            return inventory.getCapacityAsLong(index, resource);
        }

        @Override
        public boolean isValid(int index, ItemResource resource) {
            return this.allows(true) && inventory.isValid(index, resource);
        }

        @Override
        public int insert(int index, ItemResource resource, int amount, TransactionContext transaction) {
            return this.allows(true) ? inventory.insert(index, resource, amount, transaction) : 0;
        }

        @Override
        public int extract(int index, ItemResource resource, int amount, TransactionContext transaction) {
            return this.allows(false) ? inventory.extract(index, resource, amount, transaction) : 0;
        }
    }
}
