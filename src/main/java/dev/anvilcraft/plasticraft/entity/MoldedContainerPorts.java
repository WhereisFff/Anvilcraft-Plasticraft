package dev.anvilcraft.plasticraft.entity;

import dev.anvilcraft.plasticraft.block.entity.BondedEntityBlockEntity;
import dev.anvilcraft.plasticraft.entity.collision.BondedPlasticShapeIndex;
import dev.anvilcraft.plasticraft.molding.type.MoldingProductTypes;
import dev.dubhe.anvilcraft.api.fluid.network.FluidNetworkManager;
import dev.dubhe.anvilcraft.api.fluid.network.FluidNetworkScanner;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent;
import org.jspecify.annotations.Nullable;

import java.util.HashSet;
import java.util.Set;
import java.util.function.Predicate;

/** 储罐和大型炼药锅可以跨格，管网登记和连接复查都以管口前方的容器外壁为准。 */
public final class MoldedContainerPorts {
    private static final double EPSILON = 1.0E-4;
    private static final Direction[] SIDES = Direction.values();

    private @Nullable AABB bounds;
    private @Nullable PlasticEntityOrientation orientation;
    private Set<Port> connected = Set.of();

    MoldedContainerPorts() {
    }

    public static boolean applies(UniversalPlasticEntity container) {
        var data = container.getMoldedData().orElse(null);
        return data != null && (MoldingProductTypes.isTank(data.finalType()) || MoldingProductTypes.isLargeCauldron(data.finalType()));
    }

    public static void registerCapabilities(RegisterCapabilitiesEvent event) {
        // 仅为空气或水中伸出的部件提供有方向的接口，其他方块继续使用自身的能力。
        Block[] spaces = {Blocks.AIR, Blocks.CAVE_AIR, Blocks.VOID_AIR, Blocks.WATER};
        event.registerBlock(Capabilities.ItemHandler.BLOCK, (level, pos, state, block, side) -> {
            UniversalPlasticEntity pot = connectedContainer(level, pos, side, MoldedLargeCauldronInteraction::applies);
            return pot == null || side == null ? null
                : MoldedLargeCauldronInteraction.itemAccess(pot, side, Vec3.atCenterOf(pos).relative(side, 0.5));
        }, spaces);
        event.registerBlock(Capabilities.FluidHandler.BLOCK, (level, pos, state, block, side) -> {
            UniversalPlasticEntity container = connectedContainer(level, pos, side, MoldedContainerPorts::applies);
            return container == null ? null : container.getAutomationFluidHandler(side);
        }, spaces);
    }

    private static @Nullable UniversalPlasticEntity connectedContainer(
        Level level, BlockPos pos, @Nullable Direction side, Predicate<UniversalPlasticEntity> accepts
    ) {
        if (side == null) {
            return null;
        }
        AABB cell = new AABB(pos).deflate(EPSILON);
        UniversalPlasticEntity found = null;
        for (var entry : BondedPlasticShapeIndex.extendedCollisionEntries(level, cell)) {
            if (entry.travel() != null || !level.hasChunkAt(entry.anchor())
                || !(level.getBlockEntity(entry.anchor()) instanceof BondedEntityBlockEntity bonded)
                || bonded.isRemoved() || !(bonded.getOrCreateRenderEntity() instanceof UniversalPlasticEntity container)
                || !accepts.test(container) || !hasPort(container, pos, side)) {
                continue;
            }
            if (found != null) {
                return null;
            }
            found = container;
        }
        return found;
    }

    public static boolean hasPort(UniversalPlasticEntity container, BlockPos pos, Direction side) {
        var shape = container.plasticraft$getCollisionBox();
        AABB cell = new AABB(pos).deflate(EPSILON);
        // 大锅可以从开口上方注液，密闭储罐的每个方向都要有罐壁。
        return shape.bounds().intersects(cell)
            && !shape.bounds().intersects(new AABB(pos.relative(side)).deflate(EPSILON))
            && (container.isMoldedCauldron() && side == container.getOrientation().attachmentFace()
                || shape.components().stream().anyMatch(cell::intersects));
    }

    void update(UniversalPlasticEntity container) {
        AABB box = container.getBoundingBox();
        var rotation = container.getOrientation();
        boolean rotated = !rotation.equals(this.orientation);
        if (box.equals(this.bounds) && !rotated) {
            return;
        }
        Level level = container.level();
        Set<Port> next = new HashSet<>();
        var pipe = new BlockPos.MutableBlockPos();
        var min = BlockPos.containing(box.minX + EPSILON, box.minY + EPSILON, box.minZ + EPSILON);
        var max = BlockPos.containing(box.maxX - EPSILON, box.maxY - EPSILON, box.maxZ - EPSILON);
        for (var cell : BlockPos.betweenClosed(min, max)) {
            for (Direction side : SIDES) {
                pipe.setWithOffset(cell, side);
                if (pipe.getX() >= min.getX() && pipe.getX() <= max.getX()
                    && pipe.getY() >= min.getY() && pipe.getY() <= max.getY()
                    && pipe.getZ() >= min.getZ() && pipe.getZ() <= max.getZ()) {
                    continue;
                }
                if (level.isLoaded(pipe) && FluidNetworkScanner.hasAnyConnectionToward(level.getBlockState(pipe), side.getOpposite())
                    && hasPort(container, cell, side)) {
                    next.add(new Port(cell.immutable(), side));
                }
            }
        }
        this.bounds = box;
        if (rotated || !next.equals(this.connected)) {
            this.clear(level);
            for (Port port : next) {
                FluidNetworkManager.INSTANCE.addContainer(level, port.cell());
            }
            this.connected = next;
            this.orientation = rotation;
        }
    }

    void clear(Level level) {
        if (!this.connected.isEmpty()) {
            // 粘合时方块可能已登记在原格。让管网重扫时剔除空格，直接注销会一并取消新容器的登记。
            FluidNetworkManager.INSTANCE.markDirty(level);
            this.connected = Set.of();
        }
    }

    private record Port(BlockPos cell, Direction side) {
    }
}
