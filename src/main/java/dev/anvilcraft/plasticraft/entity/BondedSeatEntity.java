package dev.anvilcraft.plasticraft.entity;

import dev.anvilcraft.plasticraft.block.entity.BondedEntityBlockEntity;
import dev.anvilcraft.plasticraft.init.entity.PlasticraftEntities;
import net.minecraft.core.BlockPos;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.Vec3;

/** 粘合方块的展示实体未加入世界，只在有人入座时为坐点创建实际载具。 */
public final class BondedSeatEntity extends Entity {
    private BlockPos anchor = BlockPos.ZERO;
    private byte orientation;
    private String productId = "";

    public BondedSeatEntity(EntityType<? extends BondedSeatEntity> type, Level level) {
        super(type, level);
        this.noPhysics = true;
    }

    static boolean mount(LivingEntity rider, BlockPos anchor, UniversalPlasticEntity product, Vec3 point) {
        var seat = new BondedSeatEntity(PlasticraftEntities.BONDED_SEAT.get(), rider.level());
        seat.anchor = anchor.immutable();
        seat.orientation = product.getOrientation().pack();
        seat.productId = product.getStringUUID();
        seat.setPos(point);
        if (!rider.level().addFreshEntity(seat)) {
            return false;
        }
        if (!rider.startRiding(seat)) {
            seat.discard();
            return false;
        }
        seat.playSound(SoundEvents.CUSHION_SIT);
        return true;
    }

    boolean belongsTo(BlockPos position) {
        return this.anchor.equals(position);
    }

    @Override
    public void tick() {
        if (!(this.level() instanceof ServerLevel level)) {
            return;
        }
        Entity rider = this.getFirstPassenger();
        if (rider == null || !(level.getBlockEntity(this.anchor) instanceof BondedEntityBlockEntity block)
            || block.getPlasticOrientation().pack() != this.orientation
            || !(block.getOrCreateRenderEntity() instanceof UniversalPlasticEntity product) || !product.isMoldedSeat()
            || !this.productId.equals(product.getStringUUID())
            || MoldedSeat.touchesWater(level, product.getBoundingBox()) || MoldedSeat.touchesWater(level, rider.getBoundingBox())) {
            this.discard();
        }
    }

    @Override
    public Vec3 getPassengerRidingPosition(Entity passenger) {
        return this.position();
    }

    @Override
    protected void removePassenger(Entity passenger) {
        super.removePassenger(passenger);
        if (!this.level().isClientSide() && !this.isRemoved()) {
            this.playSound(SoundEvents.CUSHION_GET_UP);
        }
    }

    @Override
    public boolean hurtServer(ServerLevel level, DamageSource source, float damage) {
        return false;
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
    }

    @Override
    protected void addAdditionalSaveData(ValueOutput output) {
        output.store("Anchor", BlockPos.CODEC, this.anchor);
        output.putByte("Orientation", this.orientation);
        output.putString("Product", this.productId);
    }

    @Override
    protected void readAdditionalSaveData(ValueInput input) {
        this.anchor = input.read("Anchor", BlockPos.CODEC).orElse(BlockPos.ZERO);
        this.orientation = input.getByteOr("Orientation", (byte) 0);
        this.productId = input.getStringOr("Product", "");
    }
}
