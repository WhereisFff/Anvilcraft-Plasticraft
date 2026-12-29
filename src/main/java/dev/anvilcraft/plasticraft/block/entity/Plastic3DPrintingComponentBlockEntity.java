package dev.anvilcraft.plasticraft.block.entity;

import dev.anvilcraft.plasticraft.init.block.PlasticraftBlockEntities;
import dev.anvilcraft.plasticraft.material.PlasticMaterial;
import dev.anvilcraft.plasticraft.molding.machine.MeltLayers;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;

/** 保存单件打印制品所需的塑料熔体，并只允许下方成型舱驱动转移。 */
public final class Plastic3DPrintingComponentBlockEntity extends BlockEntity {
    public static final int CAPACITY = 8192;
    private static final String TAG_TANK = "Tank";

    private final MoldingMeltTank tank = new MoldingMeltTank(CAPACITY, this::syncContents, PlasticMaterial::isMelt);

    public Plastic3DPrintingComponentBlockEntity(BlockPos pos, BlockState state) {
        this(PlasticraftBlockEntities.PLASTIC_3D_PRINTING_COMPONENT.get(), pos, state);
    }

    public Plastic3DPrintingComponentBlockEntity(BlockEntityType<?> type, BlockPos pos, BlockState state) {
        super(type, pos, state);
    }

    public int capacity() {
        boolean expanded = this.level != null
            && this.level.getBlockEntity(this.worldPosition.below()) instanceof PlasticMoldingChamberBlockEntity chamber
            && chamber.hasSpaceOvercompressor();
        return expanded || this.fluidAmount() > CAPACITY ? MeltLayers.MAX_BANDS : CAPACITY;
    }

    MoldingMeltTank tank() {
        this.tank.setCapacity(this.capacity());
        return this.tank;
    }

    public MeltLayers layers() {
        return this.tank.layers();
    }

    public FluidStack fluid() {
        return this.tank.getFluid();
    }

    public int fluidAmount() {
        return this.tank.getFluidAmount();
    }

    public int fillFromChamber(FluidStack resource, IFluidHandler.FluidAction action) {
        return this.tank().fill(resource, action);
    }

    public FluidStack consumeForPrinting(int amount, IFluidHandler.FluidAction action) {
        return this.tank.drain(amount, action);
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider provider) {
        super.saveAdditional(tag, provider);
        tag.put(TAG_TANK, MeltLayers.BATCH_CODEC.encodeStart(
            provider.createSerializationContext(NbtOps.INSTANCE), this.tank.layers()
        ).getOrThrow());
    }

    @Override
    public void loadAdditional(CompoundTag tag, HolderLookup.Provider provider) {
        super.loadAdditional(tag, provider);
        var ops = provider.createSerializationContext(NbtOps.INSTANCE);
        this.tank.load(MeltLayers.BATCH_CODEC.parse(ops, tag.get(TAG_TANK)).result().orElse(MeltLayers.EMPTY), MeltLayers.EMPTY);
    }

    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider provider) {
        CompoundTag tag = super.getUpdateTag(provider);
        tag.put(TAG_TANK, MeltLayers.BATCH_CODEC.encodeStart(
            provider.createSerializationContext(NbtOps.INSTANCE), this.tank.layers()
        ).getOrThrow());
        return tag;
    }

    @Override
    public Packet<ClientGamePacketListener> getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }

    private void syncContents() {
        this.setChanged();
        if (this.level == null || this.level.isClientSide) return;
        BlockState state = this.getBlockState();
        this.level.sendBlockUpdated(this.worldPosition, state, state, Block.UPDATE_CLIENTS);
    }
}
