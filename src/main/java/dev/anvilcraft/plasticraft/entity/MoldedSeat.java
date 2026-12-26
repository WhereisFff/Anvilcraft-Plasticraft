package dev.anvilcraft.plasticraft.entity;

import dev.anvilcraft.plasticraft.AnvilcraftPlasticraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.FluidTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySelector;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

import java.util.List;

/** 活动制品和粘合方块共用坐面、乘客间距和接触判定。 */
final class MoldedSeat {
    private static final TagKey<EntityType<?>> CANNOT_BOARD_SEATS_AUTOMATICALLY = TagKey.create(
        Registries.ENTITY_TYPE, AnvilcraftPlasticraft.of("cannot_board_seats_automatically")
    );
    private static final double SIDE_REACH = 0.35;
    private static final double CONTACT = 0.125;
    private final UniversalPlasticEntity product;
    private final PlasticEntityOrientation orientation;
    private final List<MoldedSeatLayout.Surface> surfaces;
    private final int capacity;
    private @Nullable Vec3 hit;

    MoldedSeat(UniversalPlasticEntity product) {
        this.product = product;
        this.orientation = product.getOrientation();
        this.surfaces = MoldedSeatLayout.analyze(product.plasticraft$getGeometry(), this.orientation);
        this.capacity = this.surfaces.stream().mapToInt(surface -> surface.places(0).size()).sum();
    }

    boolean matches(PlasticEntityOrientation current) {
        return this.orientation.equals(current);
    }

    InteractionResult interact(Player player, Vec3 target, @Nullable BlockPos anchor) {
        if (player.isSecondaryUseActive() || player.isSpectator() || player.isPassenger()) {
            return InteractionResult.PASS;
        }
        if (this.product.level().isClientSide()) {
            return InteractionResult.CONSUME;
        }
        this.hit = target;
        try {
            return this.board(player, anchor) ? InteractionResult.CONSUME : InteractionResult.PASS;
        } finally {
            this.hit = null;
        }
    }

    void tick(ServerLevel level, @Nullable BlockPos anchor, double fall) {
        if (this.product.isVehicle()) {
            if (touchesWater(level, this.product.getBoundingBox())) {
                this.product.ejectPassengers();
                return;
            }
            for (Entity rider : this.product.getPassengers()) {
                if (!this.product.hasSeatPosition(rider) || touchesWater(level, rider.getBoundingBox())) {
                    rider.stopRiding();
                }
            }
        }
        if (this.product.getFirstPassenger() instanceof Player || this.product.getPassengers().size() >= this.capacity) {
            return;
        }
        // 接触带覆盖坐板上方和下落轨迹，休眠的制品同样要响应走近的生物。
        AABB query = this.product.getBoundingBox().expandTowards(0, fall, 0).inflate(SIDE_REACH, CONTACT, SIDE_REACH);
        var pushable = EntitySelector.pushableBy(this.product);
        for (LivingEntity mob : level.getEntitiesOfClass(LivingEntity.class, query, entity ->
            !(entity instanceof Player) && entity.isAlive() && !entity.isPassenger()
                && !entity.hasPassenger(this.product) && !entity.getType().is(CANNOT_BOARD_SEATS_AUTOMATICALLY)
                && pushable.test(entity))) {
            if (this.touches(mob.getBoundingBox(), fall)) {
                if (this.board(mob, anchor) && this.product.getPassengers().size() >= this.capacity) {
                    break;
                }
            }
        }
    }

    private boolean touches(AABB bounds, double fall) {
        AABB reach = bounds.inflate(SIDE_REACH, CONTACT, SIDE_REACH).expandTowards(0, -fall, 0);
        List<AABB> parts = this.product.plasticraft$getCollisionBox().components();
        if (parts.isEmpty()) {
            return reach.intersects(this.product.getBoundingBox());
        }
        for (AABB part : parts) {
            if (reach.intersects(part)) {
                return true;
            }
        }
        return false;
    }

    private boolean board(LivingEntity rider, @Nullable BlockPos anchor) {
        if (anchor == null) {
            return rider.startRiding(this.product);
        }
        Vec3 point = this.find(rider, anchor);
        return point != null && BondedSeatEntity.mount(rider, anchor, this.product, point);
    }

    @Nullable Vec3 find(Entity rider, @Nullable BlockPos anchor) {
        Level level = this.product.level();
        if (!(rider instanceof LivingEntity) || !rider.isAlive() || rider.isSpectator()
            || touchesWater(level, this.product.getBoundingBox())) {
            return null;
        }
        List<? extends Entity> occupied = anchor == null ? this.product.getPassengers()
            : level.getEntitiesOfClass(BondedSeatEntity.class, this.product.getBoundingBox().inflate(0.1),
                seat -> seat.belongsTo(anchor) && seat.isVehicle());
        if (anchor != null && !(rider instanceof Player)
            && occupied.stream().anyMatch(seat -> seat.getFirstPassenger() instanceof Player)) {
            return null;
        }
        Vec3 target = this.hit == null ? rider.position() : this.hit;
        if (this.product.hasSeatPosition(rider)) {
            target = this.product.getPassengerRidingPosition(rider);
        }
        Vec3 best = null;
        double distance = Double.MAX_VALUE;
        for (var surface : this.surfaces) {
            for (Vec3 offset : surface.places(rider.getBbWidth())) {
                Vec3 point = this.product.position().add(offset);
                double candidate = target.distanceToSqr(point);
                if (candidate >= distance || !this.free(occupied, rider, point)) {
                    continue;
                }
                Vec3 feet = point.subtract(rider.getVehicleAttachmentPoint(this.product));
                AABB body = rider.getBoundingBox().move(feet.subtract(rider.position())).deflate(1e-5);
                // 玩家的骑乘挂点在脚上方，坐下时腿会自然伸入坐板下方。
                AABB space = body.setMinY(Math.max(body.minY, point.y + 1e-5));
                if (!touchesWater(level, body) && !level.getBlockCollisions(rider, space).iterator().hasNext()) {
                    best = point;
                    distance = candidate;
                }
            }
        }
        return best;
    }

    private boolean free(List<? extends Entity> occupied, Entity rider, Vec3 point) {
        for (Entity existing : occupied) {
            if (existing == rider) {
                continue;
            }
            boolean bonded = existing instanceof BondedSeatEntity;
            Entity other = bonded ? existing.getFirstPassenger() : existing;
            if (other == null) {
                continue;
            }
            Vec3 position = bonded ? existing.position() : this.product.getPassengerRidingPosition(existing);
            double separation = Math.max(0.75, (rider.getBbWidth() + other.getBbWidth()) * 0.5);
            if (Math.abs(point.x - position.x) < separation && Math.abs(point.z - position.z) < separation) {
                return false;
            }
        }
        return true;
    }

    static boolean touchesWater(Level level, AABB box) {
        BlockPos min = BlockPos.containing(Math.nextUp(box.minX), Math.nextUp(box.minY), Math.nextUp(box.minZ));
        BlockPos max = BlockPos.containing(Math.nextDown(box.maxX), Math.nextDown(box.maxY), Math.nextDown(box.maxZ));
        for (BlockPos pos : BlockPos.betweenClosed(min, max)) {
            var state = level.getFluidState(pos);
            if (state.is(FluidTags.WATER) && pos.getY() + state.getHeight(level, pos) > box.minY) {
                return true;
            }
        }
        return false;
    }
}
