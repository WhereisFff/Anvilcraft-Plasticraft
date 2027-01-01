package dev.anvilcraft.plasticraft.fluid;

import com.google.common.collect.MapMaker;
import com.google.common.math.IntMath;
import dev.anvilcraft.plasticraft.block.HighHeatFuelCauldronBlock;
import dev.anvilcraft.plasticraft.block.UniversalPlasticMeltCauldronBlock;
import dev.anvilcraft.plasticraft.init.PlasticraftAttachments;
import dev.anvilcraft.plasticraft.init.block.PlasticraftBlocks;
import dev.anvilcraft.plasticraft.item.PlasticMeltColor;
import dev.anvilcraft.plasticraft.material.PlasticMaterial;
import dev.dubhe.anvilcraft.init.block.ModBlocks;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent;
import net.neoforged.neoforge.fluids.CauldronFluidContent;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.transfer.ResourceHandler;
import net.neoforged.neoforge.transfer.TransferPreconditions;
import net.neoforged.neoforge.transfer.fluid.FluidResource;
import net.neoforged.neoforge.transfer.transaction.SnapshotJournal;
import net.neoforged.neoforge.transfer.transaction.TransactionContext;
import org.jspecify.annotations.Nullable;

import java.util.Map;
import java.util.Objects;

/** 普通炼药锅的管道接口，按液位整层转移，并保留颜色和高热燃料的耗尽状态。 */
public final class LayeredCauldronFluids extends SnapshotJournal<@Nullable BlockState> implements ResourceHandler<FluidResource> {
    // 同一事务从不同方向查询时必须看到同一个暂存液位。
    private static final Map<Location, LayeredCauldronFluids> HANDLERS = new MapMaker().weakValues().makeMap();
    private @Nullable BlockState initial;
    private @Nullable BlockState pending;

    private record Location(Level level, BlockPos pos) {
    }

    private final Level level;
    private final BlockPos pos;

    private LayeredCauldronFluids(Level level, BlockPos pos) {
        this.level = level;
        this.pos = pos.immutable();
    }

    public static void register(RegisterCapabilitiesEvent event) {
        event.registerBlock(Capabilities.Fluid.BLOCK,
            (level, pos, state, block, side) -> get(level, pos),
            Blocks.CAULDRON, PlasticraftBlocks.HIGH_HEAT_FUEL_CAULDRON.get());
        for (var material : PlasticMaterial.values()) {
            event.registerBlock(Capabilities.Fluid.BLOCK,
                (level, pos, state, block, side) -> get(level, pos), material.meltCauldron());
        }
    }

    private static LayeredCauldronFluids get(Level level, BlockPos pos) {
        return HANDLERS.computeIfAbsent(new Location(level, pos.immutable()), key -> new LayeredCauldronFluids(key.level(), key.pos()));
    }

    /** 喷流在管道事务结束后再扣层，避免同一份燃料同时被两端取走。 */
    public static boolean hasPendingTransfer(Level level, BlockPos pos) {
        var handler = HANDLERS.get(new Location(level, pos));
        return handler != null && handler.pending != null;
    }

    /** 三层水锅按相邻液位的毫桶差扣量，整锅汽化后正好消耗一桶。 */
    public static FluidStack evaporatingLayer(ServerLevel level, BlockPos pos) {
        var layers = level.getChunkAt(pos).getExistingDataOrNull(PlasticraftAttachments.EVAPORATING_LAYERS.get());
        FluidStack remaining = layers == null ? null : layers.get(pos.asLong());
        if (remaining != null) {
            return remaining;
        }
        BlockState state = level.getBlockState(pos);
        if (state.is(Blocks.CAULDRON) || hasPendingTransfer(level, pos) || HighHeatFuelCauldronBlock.isSpent(level, pos)) {
            return FluidStack.EMPTY;
        }
        var content = CauldronFluidContent.getForBlock(
            state.is(ModBlocks.FIRE_CAULDRON) ? ModBlocks.OIL_CAULDRON.get() : state.getBlock()
        );
        if (content == null) {
            return FluidStack.EMPTY;
        }
        int height = content.currentLevel(state);
        int amount = content.totalAmount * height / content.maxLevel - content.totalAmount * (height - 1) / content.maxLevel;
        return new FluidStack(content.fluid, amount);
    }

    public static FluidStack evaporate(ServerLevel level, BlockPos pos, FluidStack request, IFluidHandler.FluidAction action) {
        var layer = evaporatingLayer(level, pos);
        if (!FluidStack.isSameFluidSameComponents(layer, request) || layer.getAmount() < request.getAmount()) {
            return FluidStack.EMPTY;
        }
        if (action == IFluidHandler.FluidAction.EXECUTE) {
            LevelChunk chunk = level.getChunkAt(pos);
            var layers = chunk.getData(PlasticraftAttachments.EVAPORATING_LAYERS);
            if (!layers.containsKey(pos.asLong())) {
                BlockState state = level.getBlockState(pos);
                var content = CauldronFluidContent.getForFluid(layer.getFluid());
                if (content == null) {
                    return FluidStack.EMPTY;
                }
                int height = content.currentLevel(state);
                BlockState next = height > 1 && content.levelProperty != null
                    ? state.setValue(content.levelProperty, height - 1) : Blocks.CAULDRON.defaultBlockState();
                if (!level.setBlockAndUpdate(pos, next)) {
                    return FluidStack.EMPTY;
                }
            }
            int left = layer.getAmount() - request.getAmount();
            if (left > 0) {
                layers.put(pos.asLong(), layer.copyWithAmount(left));
            } else {
                layers.remove(pos.asLong());
            }
            chunk.markUnsaved();
        }
        return request.copy();
    }

    public static void clearEvaporatingLayer(LevelChunk chunk, BlockPos pos) {
        var layers = chunk.getExistingDataOrNull(PlasticraftAttachments.EVAPORATING_LAYERS.get());
        if (layers != null && layers.remove(pos.asLong()) != null) {
            chunk.markUnsaved();
        }
    }

    private BlockState state() {
        return this.pending == null ? this.level.getBlockState(this.pos) : this.pending;
    }

    @Override
    public int size() {
        return 1;
    }

    @Override
    public FluidResource getResource(int index) {
        Objects.checkIndex(index, 1);
        return FluidResource.of(this.stored(this.state()));
    }

    @Override
    public long getAmountAsLong(int index) {
        Objects.checkIndex(index, 1);
        return this.stored(this.state()).getAmount();
    }

    @Override
    public long getCapacityAsLong(int index, FluidResource resource) {
        Objects.checkIndex(index, 1);
        if (!resource.isEmpty() && !this.isValid(index, resource)) {
            return 0;
        }
        var content = CauldronFluidContent.getForFluid(resource.getFluid());
        return content == null ? 0 : content.totalAmount;
    }

    @Override
    public boolean isValid(int index, FluidResource resource) {
        Objects.checkIndex(index, 1);
        TransferPreconditions.checkNonEmpty(resource);
        return representable(resource.toStack(1));
    }

    @Override
    public int insert(int index, FluidResource resource, int amount, TransactionContext tx) {
        Objects.checkIndex(index, 1);
        TransferPreconditions.checkNonEmptyNonNegative(resource, amount);
        return this.transfer(resource.toStack(amount), true, tx);
    }

    @Override
    public int extract(int index, FluidResource resource, int amount, TransactionContext tx) {
        Objects.checkIndex(index, 1);
        TransferPreconditions.checkNonEmptyNonNegative(resource, amount);
        return this.transfer(resource.toStack(amount), false, tx);
    }

    @Override
    protected @Nullable BlockState createSnapshot() {
        return this.pending;
    }

    @Override
    protected void revertToSnapshot(@Nullable BlockState previous) {
        this.pending = previous;
        if (previous == null) {
            this.initial = null;
        }
    }

    @Override
    protected void onRootCommit(@Nullable BlockState original) {
        BlockState next = this.pending;
        BlockState expected = this.initial;
        this.pending = null;
        this.initial = null;
        // 燃尽只更新方块实体的标记，不能仅比较液位。
        if (next != null && this.level.getBlockState(this.pos) == expected && !HighHeatFuelCauldronBlock.isSpent(this.level, this.pos)) {
            this.level.setBlockAndUpdate(this.pos, next);
        }
    }

    private FluidStack stored(BlockState state) {
        var content = CauldronFluidContent.getForBlock(state.getBlock());
        if (content == null || state.is(Blocks.CAULDRON) || HighHeatFuelCauldronBlock.isSpent(this.level, this.pos)) {
            return FluidStack.EMPTY;
        }
        var fluid = new FluidStack(content.fluid, content.totalAmount * content.currentLevel(state) / content.maxLevel);
        if (state.getBlock() instanceof UniversalPlasticMeltCauldronBlock && state.hasProperty(UniversalPlasticMeltCauldronBlock.COLOR)) {
            PlasticMeltColor.set(fluid, state.getValue(UniversalPlasticMeltCauldronBlock.COLOR));
        }
        return fluid;
    }

    private static boolean representable(FluidStack incoming) {
        if (incoming.isEmpty()) {
            return false;
        }
        var content = CauldronFluidContent.getForFluid(incoming.getFluid());
        if (content == null) {
            return false;
        }
        var represented = new FluidStack(content.fluid, 1);
        if (content.block instanceof UniversalPlasticMeltCauldronBlock) {
            PlasticMeltColor.set(represented, PlasticMeltColor.get(incoming));
        }
        return FluidStack.isSameFluidSameComponents(represented, incoming);
    }

    private int transfer(FluidStack fluid, boolean filling, TransactionContext tx) {
        BlockState current = this.state();
        if (fluid.isEmpty() || (current.is(Blocks.CAULDRON)
            ? !filling || !representable(fluid)
            : !FluidStack.isSameFluidSameComponents(this.stored(current), fluid))) {
            return 0;
        }
        var content = CauldronFluidContent.getForFluid(fluid.getFluid());
        if (content == null) {
            return 0;
        }
        // 只有整层且能表示为整数毫桶的数量才能提交，原版三层水锅仍然整桶转移。
        int divisor = IntMath.gcd(content.totalAmount, content.maxLevel);
        int volume = content.totalAmount / divisor;
        int step = content.maxLevel / divisor;
        int layers = current.is(Blocks.CAULDRON) ? 0 : content.currentLevel(current);
        int increments = Math.min(fluid.getAmount() / volume, (filling ? content.maxLevel - layers : layers) / step);
        if (increments <= 0) {
            return 0;
        }
        int nextLevel = layers + (filling ? increments : -increments) * step;
        BlockState next = Blocks.CAULDRON.defaultBlockState();
        if (nextLevel > 0) {
            next = layers == 0 ? content.block.defaultBlockState() : current;
            if (content.levelProperty != null) {
                next = next.setValue(content.levelProperty, nextLevel);
            }
            if (next.getBlock() instanceof UniversalPlasticMeltCauldronBlock && next.hasProperty(UniversalPlasticMeltCauldronBlock.COLOR)) {
                next = next.setValue(UniversalPlasticMeltCauldronBlock.COLOR, PlasticMeltColor.get(fluid));
            }
        }
        this.updateSnapshots(tx);
        if (this.pending == null) {
            this.initial = current;
        }
        this.pending = next;
        return increments * volume;
    }
}
