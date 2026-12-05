package dev.anvilcraft.plasticraft.mixin;

import dev.anvilcraft.plasticraft.button.ButtonCaps;
import dev.anvilcraft.plasticraft.button.ButtonDisplayPower;
import dev.anvilcraft.plasticraft.button.MountedBottleCap;
import dev.anvilcraft.plasticraft.button.MountedButtonBlock;
import dev.anvilcraft.plasticraft.client.button.MountedButtonAnimation;
import dev.anvilcraft.plasticraft.compat.sable.InteractionSpace;
import dev.dubhe.anvilcraft.api.power.PowerGrid;
import dev.dubhe.anvilcraft.block.entity.BigRedButtonBlockEntity;
import dev.dubhe.anvilcraft.block.BigRedButtonBlock;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.Map;
import java.util.UUID;

@Mixin(BigRedButtonBlockEntity.class)
abstract class ButtonBlockEntityMixin extends BlockEntity implements ButtonDisplayPower {
    @Shadow
    @Final
    private Map<UUID, Long> holders;
    @Unique
    private boolean plasticraft$powered;
    @Unique
    private boolean plasticraft$powerChecked;

    protected ButtonBlockEntityMixin(BlockEntityType<?> type, BlockPos pos, BlockState state) {
        super(type, pos, state);
    }

    @Unique
    private MountedBottleCap plasticraft$plasticCap() {
        return MountedBottleCap.get((BigRedButtonBlockEntity) (Object) this);
    }

    @Override
    public void refreshPower() {
        if (this.level == null || this.level.isClientSide()) {
            return;
        }
        var mounted = MountedButtonBlock.get(this.components());
        this.plasticraft$powered = mounted != null && mounted.usesGridPower()
            && PowerGrid.findPowerGridContains(this.level, this.worldPosition.getCenter()).filter(PowerGrid::isWorking).isPresent();
        this.plasticraft$powerChecked = true;
    }

    @Override
    public void tickPower() {
        if (this.level == null || this.plasticraft$powerChecked && (this.level.getGameTime() - 1) % PowerGrid.gridInterval() != 0) {
            return;
        }
        boolean before = this.plasticraft$powered;
        this.refreshPower();
        if (before != this.plasticraft$powered) {
            this.level.sendBlockUpdated(this.worldPosition, this.getBlockState(), this.getBlockState(), Block.UPDATE_CLIENTS);
        }
    }

    @Override
    public boolean isDisplayPowered() {
        return this.plasticraft$powered;
    }

    @Override
    public boolean isHeldBy(Player player) {
        return this.getBlockState().getValue(BigRedButtonBlock.PRESSED) && this.holders.containsKey(player.getUUID());
    }

    @Override
    public void releaseHolders() {
        this.holders.clear();
        ((BigRedButtonBlockEntity) (Object) this).checkPressed();
    }

    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        CompoundTag tag = this.saveWithoutMetadata(registries);
        tag.putBoolean("GridPowered", this.plasticraft$powered);
        tag.putFloat("plasticraft_cap_travel", this.plasticraft$plasticCap().currentProgress());
        return tag;
    }

    @Override
    public Packet<ClientGamePacketListener> getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }

    @Override
    public void onDataPacket(Connection net, ClientboundBlockEntityDataPacket packet, HolderLookup.Provider registries) {
        this.handleUpdateTag(packet.getTag(), registries);
    }

    @Override
    public void handleUpdateTag(CompoundTag tag, HolderLookup.Provider registries) {
        super.handleUpdateTag(tag, registries);
        this.plasticraft$powered = tag.getBoolean("GridPowered");
        var cap = this.plasticraft$plasticCap();
        cap.refresh();
        cap.syncProgress(tag.getFloat("plasticraft_cap_travel"));
    }

    @Inject(method = "onLoad", at = @At("TAIL"))
    private void plasticraft$loadCap(CallbackInfo ci) {
        this.plasticraft$plasticCap().refresh();
    }

    @Override
    public void setRemoved() {
        if (this.level != null && this.level.isClientSide()) {
            MountedButtonAnimation.remove((BigRedButtonBlockEntity) (Object) this);
        }
        this.plasticraft$plasticCap().remove();
        super.setRemoved();
    }

    @Inject(method = "press", at = @At("HEAD"), cancellable = true)
    private void plasticraft$blockBarePress(Player player, CallbackInfoReturnable<Boolean> cir) {
        if (ButtonCaps.isBare(this.components())) {
            cir.setReturnValue(false);
        }
    }

    @Inject(method = "checkPressed", at = @At("HEAD"))
    private void plasticraft$releaseBareBase(CallbackInfo ci) {
        if (!this.holders.isEmpty() && ButtonCaps.isBare(this.components())) {
            this.holders.clear();
        }
    }

    @Redirect(method = "lambda$checkPressed$0", at = @At(value = "INVOKE",
        target = "Lnet/minecraft/world/entity/player/Player;canInteractWithBlock(Lnet/minecraft/core/BlockPos;D)Z"))
    private boolean plasticraft$canReachMount(Player player, BlockPos pos, double margin) {
        var level = player.level();
        var space = InteractionSpace.at(level, Vec3.atCenterOf(pos), 1);
        Vec3 eye = InteractionSpace.world(level, player.getEyePosition(), 1);
        Vec3 local = space.local(eye);
        var bounds = this.getBlockState().getShape(level, pos).bounds().move(pos);
        Vec3 closest = new Vec3(Mth.clamp(local.x, bounds.minX, bounds.maxX), Mth.clamp(local.y, bounds.minY, bounds.maxY),
            Mth.clamp(local.z, bounds.minZ, bounds.maxZ));
        return eye.distanceToSqr(space.world(closest))
            <= Mth.square(player.blockInteractionRange() + margin);
    }
}
