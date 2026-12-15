package dev.anvilcraft.plasticraft.entity;

import dev.anvilcraft.plasticraft.api.entity.ShapedCollisionEntity;
import dev.anvilcraft.plasticraft.api.item.EntityFacePlaceableItem;
import dev.anvilcraft.plasticraft.block.entity.BondedEntityBlockEntity;
import dev.anvilcraft.plasticraft.entity.collision.BondedPlasticShapeIndex;
import dev.anvilcraft.plasticraft.entity.collision.PlasticConvexCollisionResolver;
import dev.anvilcraft.plasticraft.entity.collision.PlasticConvexShape;
import dev.anvilcraft.plasticraft.entity.collision.PlasticEntityCollisionBox;
import dev.anvilcraft.plasticraft.entity.physics.PlasticEntityPhysics;
import dev.anvilcraft.plasticraft.entity.physics.PlasticFaceSupport;
import dev.dubhe.anvilcraft.item.block.PipeBlockItem;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.MinecartItem;
import net.minecraft.world.item.SpawnEggItem;
import net.minecraft.world.item.StandingAndWallBlockItem;
import net.minecraft.world.item.component.TypedEntityData;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.BooleanOp;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jspecify.annotations.Nullable;

/** 将实体几何表面的命中转换为物品使用和预览共用的方块命中。 */
public final class PlasticSurfaceUse extends UseOnContext {
    // 实体交互返回 FAIL 时客户端仍会空中使用物品，可能再次射线选中塑料后面的方块。
    private static final InteractionResult REJECTED = InteractionResult.CONSUME.withoutItem();

    private PlasticSurfaceUse(Player player, InteractionHand hand, ItemStack stack, BlockHitResult hit) {
        // 命中点来自实体表面，保留该坐标以免 AnvilCraft 按世界方块轮廓再次选取。
        super(player.level(), player, hand, stack, hit);
    }

    public static @Nullable BlockHitResult hit(AbstractPlasticEntity entity, Player player, InteractionHand hand, Vec3 location) {
        ItemStack stack = player.getItemInHand(hand);
        BlockHitResult outside = entity.placementHit(location);
        Direction face = outside.getDirection();
        BlockPos target = outside.getBlockPos();
        BlockPos support = target.relative(face.getOpposite());
        Level level = entity.level();
        if (player.isSpectator() || !stack.isItemEnabled(level.enabledFeatures()) || player.getCooldowns().isOnCooldown(stack)
            || !level.isInWorldBounds(target) || !level.getWorldBorder().isWithinBounds(target)
            || !level.mayInteract(player, support) || !level.mayInteract(player, target)
            || !player.mayUseItemAt(target, face, stack)) {
            return null;
        }
        if (stack.getItem() instanceof SpawnEggItem) {
            EntityType<?> type = TypedEntityData.getType(stack);
            if (type == null || !type.canSpawn(level) || !level.getBlockState(target).canBeReplaced()) {
                return null;
            }
            Vec3 spawn = Vec3.atBottomCenterOf(target);
            AABB box = type.getDimensions().makeBoundingBox(spawn.x, spawn.y, spawn.z);
            double descent = Shapes.collide(Direction.Axis.Y, box.move(0, 1, 0), level.getCollisions(null, new AABB(target)), -1);
            PlasticConvexShape spawned = PlasticConvexShape.box(box.move(0, 1 + descent, 0));
            return PlasticConvexCollisionResolver.intersects(spawned,
                PlasticConvexCollisionResolver.collisionShapes(entity, entity.getBoundingBox())) ? null : outside;
        }
        if (stack.getItem() instanceof EntityFacePlaceableItem) {
            return level.getBlockState(target).canBeReplaced() ? outside : null;
        }
        if (stack.getItem() instanceof MinecartItem) {
            return outside;
        }
        return new SurfaceHit(outside.getLocation(), face, support);
    }

    static InteractionResult use(AbstractPlasticEntity entity, Player player, InteractionHand hand, Vec3 location) {
        BlockHitResult hit = hit(entity, player, hand, location);
        if (hit == null) {
            return REJECTED;
        }
        ItemStack stack = player.getItemInHand(hand);
        InteractionResult result = stack.getItem() instanceof EntityFacePlaceableItem item
            ? item.plasticraft$placeOnEntityFace(entity.level(), player, hand, stack, hit)
            : stack.useOn(new PlasticSurfaceUse(player, hand, stack, hit));
        return result == InteractionResult.FAIL ? REJECTED : result;
    }

    /** 只豁免支撑面伸进放置格的薄层，其他实体和超出容差的碰撞仍会挡住放置。 */
    public static boolean clearsSupport(BlockPlaceContext context, BlockState state) {
        Level level = context.getLevel();
        Direction side = context.getClickedFace();
        BlockPos pos = context.getClickedPos();
        if (!PlasticFaceSupport.hasAdjacent(level, pos, side.getOpposite())) {
            return false;
        }
        CollisionContext collision;
        if (context.getItemInHand().getItem() instanceof StandingAndWallBlockItem) {
            collision = CollisionContext.empty();
        } else if (context.getItemInHand().getItem() instanceof PipeBlockItem) {
            collision = context.getPlayer() == null ? CollisionContext.empty() : CollisionContext.of(context.getPlayer());
        } else {
            collision = CollisionContext.placementContext(context.getPlayer());
        }
        VoxelShape placed = state.getCollisionShape(level, pos, collision).move(pos);
        if (placed.isEmpty()) {
            return false;
        }
        BlockPos support = pos.relative(side.getOpposite());
        double tolerance = PlasticFaceSupport.GRID_TOLERANCE;
        Vec3 normal = side.getUnitVec3();
        AABB allowed = new AABB(pos).contract(normal.x * (1 - tolerance),
            normal.y * (1 - tolerance), normal.z * (1 - tolerance));
        AABB bounds = placed.bounds();
        boolean touched = false;
        for (Entity obstacle : level.getEntities(null, bounds)) {
            if (obstacle.isRemoved() || !obstacle.blocksBuilding) {
                continue;
            }
            VoxelShape overlap = Shapes.joinUnoptimized(placed, ShapedCollisionEntity.collisionShape(obstacle), BooleanOp.AND);
            if (!overlap.isEmpty()) {
                if (!(obstacle instanceof AbstractPlasticEntity plastic) || !plastic.suppliesFace(support, side)
                    || !contains(allowed, overlap.bounds())) {
                    return false;
                }
                touched = true;
            }
        }
        return touched;
    }

    private static boolean contains(AABB allowed, AABB overlap) {
        return allowed.minX <= overlap.minX && allowed.minY <= overlap.minY && allowed.minZ <= overlap.minZ
            && allowed.maxX >= overlap.maxX && allowed.maxY >= overlap.maxY && allowed.maxZ >= overlap.maxZ;
    }

    /** 展示框和画在原版支撑检查失败时查找与对应格面接触的塑料。 */
    public static boolean supports(Level level, BlockPos pos, Direction face) {
        if (PlasticFaceSupport.has(level, pos, face)) {
            return true;
        }
        if (face == Direction.UP) {
            return false;
        }
        Vec3 normal = Vec3.atLowerCornerOf(face.getUnitVec3i());
        Vec3 center = Vec3.atCenterOf(pos).add(normal.scale(0.5));
        Vec3 offset = normal.scale(PlasticEntityPhysics.FACE_EPSILON);
        Vec3 inner = center.subtract(offset);
        Vec3 outer = center.add(offset);
        AABB sample = new AABB(inner, outer).inflate(PlasticEntityPhysics.FACE_EPSILON);
        for (var entry : BondedPlasticShapeIndex.collisionEntries(level, sample)) {
            if (entry.travel() == null && contacts(entry.collisionBox(), center, normal, inner, outer)
                && level.getBlockEntity(entry.anchor()) instanceof BondedEntityBlockEntity bonded && !bonded.hasFullPatch(center, face)) {
                return true;
            }
        }
        for (AbstractPlasticEntity entity : level.getEntitiesOfClass(AbstractPlasticEntity.class, sample)) {
            if (!entity.hasFullPatch(center, face) && contacts(entity.plasticraft$getCollisionBox(), center, normal, inner, outer)) {
                return true;
            }
        }
        return false;
    }

    private static boolean contacts(PlasticEntityCollisionBox collision, Vec3 center, Vec3 normal, Vec3 inner, Vec3 outer) {
        boolean supported = false;
        if (collision.hasConvexComponents()) {
            for (PlasticConvexShape shape : collision.convexComponents()) {
                if (shape.contains(outer, 0)) {
                    return false;
                }
                if (!shape.contains(inner, 0)) {
                    continue;
                }
                for (PlasticConvexShape.Face face : shape.faces()) {
                    if (face.normal().dot(normal) > 1 - 1.0E-9
                        && Math.abs(face.signedDistance(center)) <= PlasticEntityPhysics.FACE_EPSILON) {
                        supported = true;
                        break;
                    }
                }
            }
        } else {
            for (AABB box : collision.components()) {
                if (box.contains(outer)) {
                    return false;
                }
                supported |= box.contains(inner);
            }
        }
        return supported;
    }

    /** 实体所在的世界方块可为空气，方块放置上下文仍应选择命中面外侧。 */
    public static final class SurfaceHit extends BlockHitResult {
        private SurfaceHit(Vec3 location, Direction direction, BlockPos support) {
            super(location, direction, support, false);
        }
    }
}
