package dev.anvilcraft.plasticraft.fluid;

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

import java.util.Objects;

/** 普通炼药锅的管道接口，按液位整层转移，并保留颜色和高热燃料的耗尽状态。 */
public final class LayeredCauldronFluids implements IFluidHandler {
    private final Level level;
    private final BlockPos pos;

    private LayeredCauldronFluids(Level level, BlockPos pos) {
        this.level = level;
        this.pos = pos.immutable();
    }

    public static void register(RegisterCapabilitiesEvent event) {
        event.registerBlock(Capabilities.FluidHandler.BLOCK,
            (level, pos, state, block, side) -> new LayeredCauldronFluids(level, pos),
            Blocks.CAULDRON, PlasticraftBlocks.HIGH_HEAT_FUEL_CAULDRON.get());
        for (var material : PlasticMaterial.values()) {
            event.registerBlock(Capabilities.FluidHandler.BLOCK,
                (level, pos, state, block, side) -> new LayeredCauldronFluids(level, pos), material.meltCauldron());
        }
    }

    /** 三层水锅按相邻液位的毫桶差扣量，整锅汽化后正好消耗一桶。 */
    public static FluidStack evaporatingLayer(ServerLevel level, BlockPos pos) {
        var layers = level.getChunkAt(pos).getExistingDataOrNull(PlasticraftAttachments.EVAPORATING_LAYERS.get());
        FluidStack remaining = layers == null ? null : layers.get(pos.asLong());
        if (remaining != null) {
            return remaining;
        }
        BlockState state = level.getBlockState(pos);
        if (state.is(Blocks.CAULDRON) || HighHeatFuelCauldronBlock.isSpent(level, pos)) {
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

    public static FluidStack evaporate(ServerLevel level, BlockPos pos, FluidStack request, FluidAction action) {
        var layer = evaporatingLayer(level, pos);
        if (!FluidStack.isSameFluidSameComponents(layer, request) || layer.getAmount() < request.getAmount()) {
            return FluidStack.EMPTY;
        }
        if (action == FluidAction.EXECUTE) {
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
            chunk.setUnsaved(true);
        }
        return request.copy();
    }

    public static void clearEvaporatingLayer(LevelChunk chunk, BlockPos pos) {
        var layers = chunk.getExistingDataOrNull(PlasticraftAttachments.EVAPORATING_LAYERS.get());
        if (layers != null && layers.remove(pos.asLong()) != null) {
            chunk.setUnsaved(true);
        }
    }

    @Override
    public int getTanks() {
        return 1;
    }

    @Override
    public int getTankCapacity(int tank) {
        Objects.checkIndex(tank, 1);
        var content = CauldronFluidContent.getForBlock(this.level.getBlockState(this.pos).getBlock());
        return content == null ? 0 : content.totalAmount;
    }

    @Override
    public FluidStack getFluidInTank(int tank) {
        Objects.checkIndex(tank, 1);
        return this.stored(this.level.getBlockState(this.pos));
    }

    @Override
    public boolean isFluidValid(int tank, FluidStack resource) {
        Objects.checkIndex(tank, 1);
        return representable(resource);
    }

    @Override
    public int fill(FluidStack resource, FluidAction action) {
        return this.transfer(resource, true, action);
    }

    @Override
    public FluidStack drain(FluidStack resource, FluidAction action) {
        return resource.copyWithAmount(this.transfer(resource, false, action));
    }

    @Override
    public FluidStack drain(int amount, FluidAction action) {
        if (amount <= 0) {
            return FluidStack.EMPTY;
        }
        return this.drain(this.getFluidInTank(0).copyWithAmount(amount), action);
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

    private int transfer(FluidStack fluid, boolean filling, FluidAction action) {
        BlockState current = this.level.getBlockState(this.pos);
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
        if (increments <= 0 || !action.execute()) {
            return increments * volume;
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
        return this.level.setBlockAndUpdate(this.pos, next) ? increments * volume : 0;
    }
}
