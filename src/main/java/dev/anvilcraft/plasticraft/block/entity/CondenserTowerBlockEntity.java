package dev.anvilcraft.plasticraft.block.entity;

import dev.anvilcraft.plasticraft.block.CondenserTowerBlock;
import dev.anvilcraft.plasticraft.recipe.CondenserGas;
import dev.anvilcraft.plasticraft.recipe.CondenserTowerProcess;
import dev.anvilcraft.plasticraft.vapor.IVaporConsumer;
import dev.anvilcraft.plasticraft.vapor.VaporAction;
import dev.anvilcraft.plasticraft.vapor.VaporStack;
import dev.anvilcraft.plasticraft.vapor.VaporizationContext;
import dev.dubhe.anvilcraft.api.fluid.IFluidHandlerHolder;
import dev.dubhe.anvilcraft.api.fluid.network.FluidNetworkManager;
import dev.dubhe.anvilcraft.api.injection.tooltip.ITooltipProviderExtension;
import dev.dubhe.anvilcraft.block.state.Cube3x3PartHalf;
import dev.dubhe.anvilcraft.util.UnitUtil;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.FluidType;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** 冷凝塔各液层共用 64 B，气体另有 64 B，底层接口只允许排液。 */
public class CondenserTowerBlockEntity extends BlockEntity implements IFluidHandlerHolder, ITooltipProviderExtension {
    public static final int CAPACITY = 64 * FluidType.BUCKET_VOLUME;
    private static final String TAG_TANK = "Tank";
    private static final String TAG_GAS_ID = "GasId";
    private static final String TAG_GAS_AMOUNT = "GasAmount";
    private final CondensateTank tank = new CondensateTank(this::contentsChanged);
    private final IFluidHandler outputHandler = new OutputOnlyHandler(this.tank);
    private final IVaporConsumer vaporConsumer = new IVaporConsumer() {
        @Override
        public int receiveVapor(VaporStack vapor, VaporAction action, VaporizationContext context) {
            return CondenserTowerProcess.receiveVapor(
                CondenserTowerBlockEntity.this,
                vapor,
                action,
                context
            );
        }

        @Override
        public int intakeLimit(VaporizationContext context) {
            return remainingIntake(context.level().getGameTime());
        }

        @Override
        public boolean sealsOutlet(VaporizationContext context) {
            return CondenserTowerProcess.isTowerStackSealed(context);
        }
    };
    private final List<BlockPos> registeredInterfaces = new ArrayList<>();
    private final Map<ResourceLocation, Integer> gases = new LinkedHashMap<>();
    private long intakeTick = Long.MIN_VALUE;
    private int intakeAmount;
    private long condensationTick = Long.MIN_VALUE;
    private int condensedAmount;
    private int gasAmount;
    private long vaporRateTick = Long.MIN_VALUE;
    private int vaporAcceptedThisTick;

    public CondenserTowerBlockEntity(BlockEntityType<?> type, BlockPos pos, BlockState state) {
        super(type, pos, state);
    }

    public static @Nullable CondenserTowerBlockEntity getMain(Level level, BlockPos pos, BlockState state) {
        if (!(state.getBlock() instanceof CondenserTowerBlock block)) return null;
        BlockEntity entity = level.getBlockEntity(block.getMainPartPos(pos, state));
        return entity instanceof CondenserTowerBlockEntity tower ? tower : null;
    }

    @Override
    public void onLoad() {
        super.onLoad();
        if (this.level == null || this.level.isClientSide() || !this.isMainPart()) return;
        this.registeredInterfaces.clear();
        CondenserTowerBlock block = (CondenserTowerBlock) this.getBlockState().getBlock();
        BlockPos base = this.worldPosition.below();
        for (Cube3x3PartHalf part : Cube3x3PartHalf.values()) {
            if (CondenserTowerBlock.outputDirection(block.placedState(part, this.getBlockState())) == null) continue;
            BlockPos interfacePos = base.offset(part.getOffset()).immutable();
            this.registeredInterfaces.add(interfacePos);
            FluidNetworkManager.INSTANCE.addContainer(this.level, interfacePos);
        }
    }

    @Override
    public void setRemoved() {
        if (this.level != null && !this.level.isClientSide()) {
            for (BlockPos pos : this.registeredInterfaces) {
                FluidNetworkManager.INSTANCE.removeContainer(this.level, pos);
            }
            this.registeredInterfaces.clear();
        }
        super.setRemoved();
    }

    public boolean isMainPart() {
        return this.getBlockState().getBlock() instanceof CondenserTowerBlock block
            && block.isMainPart(this.getBlockState());
    }

    @Override
    public IFluidHandler getFluidHandler() {
        CondenserTowerBlockEntity main = this.getMainPart();
        return main.tank;
    }

    public IFluidHandler getOutputHandler() {
        return this.getMainPart().outputHandler;
    }

    /** 仅供冷凝过程写入，外部管道只能排液。 */
    public int collect(FluidStack stack) {
        return this.getMainPart().tank.fill(stack, IFluidHandler.FluidAction.EXECUTE);
    }

    private void contentsChanged() {
        this.setChanged();
        this.sendTankUpdate();
    }

    public int remainingIntake(long time) {
        return Math.max(0, CondenserTowerProcess.INLET_LIMIT - (intakeTick == time ? intakeAmount : 0));
    }

    public void recordIntake(long time, int amount) {
        int remaining = remainingIntake(time);
        intakeAmount = CondenserTowerProcess.INLET_LIMIT - Math.max(0, remaining - amount);
        intakeTick = time;
    }

    public int remainingCondensation(long time) {
        return CondenserTowerProcess.INLET_LIMIT - (condensationTick == time ? condensedAmount : 0);
    }

    public void recordCondensation(long time, int amount) {
        condensedAmount = (condensationTick == time ? condensedAmount : 0) + amount;
        condensationTick = time;
    }

    public int collectGas(ResourceLocation id, int amount) {
        return receiveGas(id, amount, Integer.MAX_VALUE, 0, VaporAction.EXECUTE);
    }

    public int receiveGas(ResourceLocation id, int amount, int rateLimit, long gameTime, VaporAction action) {
        CondenserTowerBlockEntity main = getMainPart();
        int used = main.vaporRateTick == gameTime && rateLimit != Integer.MAX_VALUE ? main.vaporAcceptedThisTick : 0;
        int accepted = Math.min(Math.min(amount, rateLimit - used), CAPACITY - main.gasAmount);
        var key = CondenserGas.canonicalize(id);
        if (key == null || accepted <= 0) {
            return 0;
        }
        if (action == VaporAction.EXECUTE) {
            if (rateLimit != Integer.MAX_VALUE) {
                main.vaporRateTick = gameTime;
                main.vaporAcceptedThisTick = used + accepted;
            }
            main.gases.merge(key, accepted, Integer::sum);
            main.gasAmount += accepted;
            main.contentsChanged();
        }
        return accepted;
    }

    public List<VaporStack> getStoredGases() {
        return getMainPart().gases.entrySet().stream().map(e -> new VaporStack(e.getKey(), e.getValue())).toList();
    }

    public @Nullable ResourceLocation getGasId() {
        var stored = getMainPart().gases;
        return stored.isEmpty() ? null : stored.keySet().iterator().next();
    }

    public int getGasAmount() {
        return getMainPart().gasAmount;
    }

    public int drainGas(ResourceLocation id, int amount) {
        CondenserTowerBlockEntity main = getMainPart();
        var key = CondenserGas.canonicalize(id);
        if (key == null || amount <= 0) {
            return 0;
        }
        int stored = main.gases.getOrDefault(key, 0);
        int drained = Math.min(amount, stored);
        if (drained <= 0) {
            return 0;
        }
        if (drained == stored) {
            main.gases.remove(key);
        } else {
            main.gases.put(key, stored - drained);
        }
        main.gasAmount -= drained;
        main.contentsChanged();
        return drained;
    }

    public List<FluidStack> getStoredFluids() {
        return getMainPart().tank.contents();
    }

    public FluidStack getStoredFluid() {
        var fluids = getStoredFluids();
        return fluids.isEmpty() ? FluidStack.EMPTY : fluids.getFirst();
    }

    public boolean isStorageFull() {
        var main = getMainPart();
        return main.gasAmount >= CAPACITY && main.tank.amount() >= CAPACITY;
    }

    @Override
    public List<Component> anvilcraft$getTooltip() {
        var main = getMainPart();
        List<Component> lines = new ArrayList<>();
        if (main.tank.amount() > 0 || main.gasAmount > 0) {
            lines.add(Component.translatable("tooltip.anvilcraft.fluid_tank.fluid").withStyle(ChatFormatting.BLUE));
        }
        for (var fluid : main.tank.contents()) {
            lines.add(Component.literal("  ").append(fluid.getHoverName())
                .append(" " + UnitUtil.fluidUnit(fluid.getAmount(), false)).withStyle(ChatFormatting.GRAY));
        }
        lines.add(Component.translatable("tooltip.anvilcraft.fluid_tank.capacity").withStyle(ChatFormatting.BLUE));
        lines.add(Component.translatable("tooltip.anvilcraft.fluid_tank.capacity.value",
            UnitUtil.fluidUnit(main.tank.amount(), false), UnitUtil.fluidUnit(CAPACITY, false)).withStyle(ChatFormatting.GRAY));
        for (var gas : main.getStoredGases()) {
            lines.add(Component.translatable("jei.anvilcraftplasticraft.gas." + gas.type().getPath())
                .append(" " + UnitUtil.fluidUnit(gas.amount(), false)).withStyle(ChatFormatting.GRAY));
        }
        return lines;
    }

    public void dropContents() {
        var main = getMainPart();
        main.tank.restore(List.of());
        main.gases.clear();
        main.gasAmount = 0;
    }

    private void loadGas(ResourceLocation id, int amount) {
        int accepted = Math.min(amount, CAPACITY - gasAmount);
        if (accepted > 0) {
            gases.merge(id, accepted, Integer::sum);
            gasAmount += accepted;
        }
    }

    private CondenserTowerBlockEntity getMainPart() {
        if (this.level == null || !(this.getBlockState().getBlock() instanceof CondenserTowerBlock block)) return this;
        BlockEntity entity = this.level.getBlockEntity(block.getMainPartPos(this.worldPosition, this.getBlockState()));
        return entity instanceof CondenserTowerBlockEntity tower ? tower : this;
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider provider) {
        super.saveAdditional(tag, provider);
        if (this.isMainPart()) {
            CompoundTag stored = new CompoundTag();
            int slot = 0;
            for (var stack : tank.contents()) {
                stored.put(slotKey("Fluid", slot++), stack.save(provider));
            }
            tag.put(TAG_TANK, stored);
            int index = 0;
            for (var gas : gases.entrySet()) {
                tag.putString(slotKey(TAG_GAS_ID, index), gas.getKey().toString());
                tag.putInt(slotKey(TAG_GAS_AMOUNT, index), gas.getValue());
                index++;
            }
        }
    }

    private static String slotKey(String key, int slot) {
        return slot == 0 ? key : key + slot;
    }

    @Override
    public void loadAdditional(CompoundTag tag, HolderLookup.Provider provider) {
        super.loadAdditional(tag, provider);
        if (this.isMainPart()) {
            CompoundTag stored = tag.getCompound(TAG_TANK);
            List<FluidStack> liquids = new ArrayList<>();
            for (int slot = 0; stored.contains(slotKey("Fluid", slot)); slot++) {
                FluidStack.parse(provider, stored.getCompound(slotKey("Fluid", slot))).ifPresent(liquids::add);
            }
            tank.restore(liquids);
            gases.clear();
            gasAmount = 0;
            for (int index = 0; gasAmount < CAPACITY; index++) {
                String name = tag.getString(slotKey(TAG_GAS_ID, index));
                if (name.isEmpty()) {
                    break;
                }
                var id = ResourceLocation.tryParse(name);
                if (id == null) {
                    break;
                }
                loadGas(id, tag.getInt(slotKey(TAG_GAS_AMOUNT, index)));
            }
        }
    }

    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider provider) {
        return this.saveWithoutMetadata(provider);
    }

    @Override
    public Packet<ClientGamePacketListener> getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }

    /** 从任意塔部件返回对应的外向端口能力。 */
    public static @Nullable IFluidHandler capability(
        Level level,
        BlockPos pos,
        BlockState state,
        @Nullable BlockEntity ignored,
        @Nullable Direction side
    ) {
        Direction output = CondenserTowerBlock.outputDirection(state);
        if (output == null || side != null && side != output) return null;
        CondenserTowerBlockEntity main = getMain(level, pos, state);
        return main == null ? null : main.outputHandler;
    }

    /** Exposes vapor input only on the bottom-center face connected to a large cauldron. */
    public static @Nullable IVaporConsumer vaporCapability(
        Level level,
        BlockPos pos,
        BlockState state,
        @Nullable BlockEntity ignored,
        @Nullable Direction side
    ) {
        if (!(state.getBlock() instanceof CondenserTowerBlock)
            || !state.hasProperty(CondenserTowerBlock.HALF)
            || state.getValue(CondenserTowerBlock.HALF) != Cube3x3PartHalf.BOTTOM_CENTER
            || side != null && side != Direction.DOWN) {
            return null;
        }
        CondenserTowerBlockEntity main = getMain(level, pos, state);
        return main == null ? null : main.vaporConsumer;
    }

    private static final class OutputOnlyHandler implements IFluidHandler {
        private final IFluidHandler delegate;

        private OutputOnlyHandler(IFluidHandler delegate) {
            this.delegate = delegate;
        }

        @Override
        public int getTanks() {
            return this.delegate.getTanks();
        }

        @Override
        public FluidStack getFluidInTank(int tank) {
            return this.delegate.getFluidInTank(tank);
        }

        @Override
        public int getTankCapacity(int tank) {
            return this.delegate.getTankCapacity(tank);
        }

        @Override
        public boolean isFluidValid(int tank, FluidStack stack) {
            return false;
        }

        @Override
        public int fill(FluidStack resource, FluidAction action) {
            return 0;
        }

        @Override
        public FluidStack drain(FluidStack resource, FluidAction action) {
            return this.delegate.drain(resource, action);
        }

        @Override
        public FluidStack drain(int maxDrain, FluidAction action) {
            return this.delegate.drain(maxDrain, action);
        }
    }

    private void sendTankUpdate() {
        if (this.level == null) return;
        this.level.sendBlockUpdated(
            this.worldPosition,
            this.getBlockState(),
            this.getBlockState(),
            Block.UPDATE_ALL
        );
    }
}
