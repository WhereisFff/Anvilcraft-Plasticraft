package dev.anvilcraft.plasticraft.block.entity;

import dev.anvilcraft.plasticraft.molding.imprint.ImprintPalette;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;

/** 保存顶装压印台已投入的颜料。 */
public final class PlasticImprintingComponentBlockEntity extends BlockEntity {
    private static final String TAG_PIGMENT_MASK = "PigmentMask";
    private int pigmentMask;

    public PlasticImprintingComponentBlockEntity(BlockEntityType<?> type, BlockPos pos, BlockState state) {
        super(type, pos, state);
    }

    public int pigmentMask() {
        return this.pigmentMask;
    }

    public boolean addPigment(DyeColor color) {
        int updated = this.pigmentMask | (1 << color.getId());
        if (updated == this.pigmentMask) {
            return false;
        }
        this.setPigmentMask(updated);
        return true;
    }

    public void setPigmentMask(int mask) {
        int updated = mask & ImprintPalette.ALL_PIGMENTS;
        if (updated == this.pigmentMask) {
            return;
        }
        this.pigmentMask = updated;
        this.setChanged();
        if (this.level != null && !this.level.isClientSide) {
            BlockState state = this.getBlockState();
            this.level.sendBlockUpdated(this.worldPosition, state, state, Block.UPDATE_CLIENTS);
        }
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider provider) {
        super.saveAdditional(tag, provider);
        tag.putInt(TAG_PIGMENT_MASK, this.pigmentMask);
    }

    @Override
    public void loadAdditional(CompoundTag tag, HolderLookup.Provider provider) {
        super.loadAdditional(tag, provider);
        this.pigmentMask = tag.getInt(TAG_PIGMENT_MASK) & ImprintPalette.ALL_PIGMENTS;
    }

    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider provider) {
        return this.saveWithoutMetadata(provider);
    }

    @Override
    public ClientboundBlockEntityDataPacket getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }
}
