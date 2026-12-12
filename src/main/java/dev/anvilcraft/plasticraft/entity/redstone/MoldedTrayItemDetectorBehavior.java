package dev.anvilcraft.plasticraft.entity.redstone;

import dev.anvilcraft.plasticraft.molding.product.MoldedTrayComponent;
import dev.dubhe.anvilcraft.block.LargeCauldronBlock;
import dev.dubhe.anvilcraft.block.entity.ItemDetectorBlockEntity;
import dev.dubhe.anvilcraft.block.entity.LargeCauldronBlockEntity;
import dev.dubhe.anvilcraft.init.block.ModBlocks;
import dev.dubhe.anvilcraft.item.utility.FilterItem;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.transfer.ResourceHandler;
import net.neoforged.neoforge.transfer.item.ItemResource;
import net.neoforged.neoforge.transfer.item.ItemUtil;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** 支架上 AnvilCraft 物品探测器的范围、筛选、容器统计与模拟输出。 */
final class MoldedTrayItemDetectorBehavior implements MoldedTrayRedstoneBehavior {
    @Override
    public boolean supports(BlockState state) {
        return state.is(ModBlocks.ITEM_DETECTOR.get());
    }

    @Override
    public boolean tick(MoldedTrayRedstoneRuntime runtime, BlockState state) {
        if (!(runtime.cachedBlockEntity() instanceof ItemDetectorBlockEntity detector)
            || !(runtime.host().level() instanceof ServerLevel level)) return false;
        Direction facing = state.getValue(BlockStateProperties.HORIZONTAL_FACING);
        AABB range = MoldedTrayRedstoneNetwork.forwardRange(
            runtime.host(),
            runtime.cell(),
            facing,
            detector.getRange()
        );
        int output = detector.getOutputMode().apply(detectorOutput(level, detector, range));
        boolean changed = output != runtime.detectorOutput();
        runtime.detectorOutput(output);
        boolean powered = output > 0;
        if (state.getValue(BlockStateProperties.POWERED) != powered) {
            runtime.setState(runtime.state().setValue(BlockStateProperties.POWERED, powered));
            changed = true;
        }
        return changed;
    }

    @Override
    public InteractionResult interact(
        MoldedTrayRedstoneRuntime runtime,
        Player player,
        InteractionHand hand,
        BlockState state
    ) {
        return runtime.openMenu(player);
    }

    @Override
    public int weakSignal(MoldedTrayComponent component, Direction queryDirection) {
        BlockState state = component.state();
        if (state.getValue(BlockStateProperties.HORIZONTAL_FACING) != queryDirection) return 0;
        return Math.clamp(component.blockEntityData().getIntOr("OutputSignal", 0), 0, 15);
    }

    @Override
    public boolean supportsStructureDisk() {
        return true;
    }

    @Override
    public void loadRuntime(
        MoldedTrayRedstoneRuntime runtime,
        MoldedTrayComponent component
    ) {
        runtime.detectorOutput(component.blockEntityData().getIntOr("OutputSignal", 0));
    }

    @Override
    public void writeSnapshotData(
        MoldedTrayRedstoneRuntime runtime,
        CompoundTag data
    ) {
        data.putInt("OutputSignal", runtime.detectorOutput());
    }

    private static int detectorOutput(
        ServerLevel level,
        ItemDetectorBlockEntity detector,
        AABB range
    ) {
        List<ItemStack> drops = new ArrayList<>();
        List<ResourceHandler<ItemResource>> containers = new ArrayList<>();
        for (Entity entity : level.getEntities((Entity) null, range, Entity::isAlive)) {
            if (entity instanceof ItemEntity item) {
                drops.add(item.getItem());
            } else {
                var inventory = entity.getCapability(Capabilities.Item.ENTITY_AUTOMATION, null);
                if (inventory != null) {
                    containers.add(inventory);
                }
            }
        }
        // 同一口大锅可能有多个部件落在探测范围内，每口锅只统计一次。
        Set<LargeCauldronBlockEntity> cauldrons = new HashSet<>();
        for (BlockPos pos : containedPositions(range)) {
            BlockState state = level.getBlockState(pos);
            if (state.getBlock() instanceof LargeCauldronBlock) {
                var pot = LargeCauldronBlockEntity.getMain(level, pos, state);
                if (pot != null && cauldrons.add(pot)) {
                    containers.add(pot.getInputHandler());
                    containers.add(pot.getOutputHandler());
                }
            } else {
                var inventory = level.getCapability(Capabilities.Item.BLOCK, pos, null);
                if (inventory != null) {
                    containers.add(inventory);
                }
            }
        }
        int minimum = 16;
        boolean hasFilter = false;
        for (ItemStack filter : detector.getFilteredItems()) {
            if (filter.isEmpty()) {
                continue;
            }
            hasFilter = true;
            int signal = signalFor(drops, containers, filter);
            if (signal > 0) {
                minimum = Math.min(minimum, signal);
            } else if (detector.getFilterMode() == ItemDetectorBlockEntity.Mode.ALL) {
                return 0;
            }
        }
        if (!hasFilter) {
            return signalFor(drops, containers, ItemStack.EMPTY);
        }
        return minimum <= 15 ? minimum : 0;
    }

    private static Iterable<BlockPos> containedPositions(AABB range) {
        return BlockPos.betweenClosed(
            (int) Math.floor(range.minX),
            (int) Math.floor(range.minY),
            (int) Math.floor(range.minZ),
            (int) Math.ceil(range.maxX) - 1,
            (int) Math.ceil(range.maxY) - 1,
            (int) Math.ceil(range.maxZ) - 1
        );
    }

    private static int signalFor(List<ItemStack> drops, List<ResourceHandler<ItemResource>> containers, ItemStack filter) {
        int target = Math.max(1, filter.getCount());
        long count = 0;
        for (ItemStack drop : drops) {
            if (!drop.isEmpty() && FilterItem.filter(filter, drop)) {
                count += drop.getCount();
            }
        }
        for (var handler : containers) {
            for (int slot = 0; slot < handler.size(); slot++) {
                ItemStack stack = ItemUtil.getStack(handler, slot);
                if (!stack.isEmpty() && FilterItem.filter(filter, stack)) {
                    count += stack.getCount();
                }
            }
        }
        return count < target ? 0 : (int) Math.min(15, 1 + (count - target) * 14 / (63L * target));
    }
}
