package dev.anvilcraft.plasticraft.button;

import dev.anvilcraft.plasticraft.entity.PlasticEntityOrientation;
import dev.anvilcraft.plasticraft.entity.collision.BondedPlasticShapeIndex;
import dev.anvilcraft.plasticraft.entity.collision.PlasticConvexCollisionResolver;
import dev.anvilcraft.plasticraft.entity.collision.PlasticConvexShape;
import dev.anvilcraft.plasticraft.entity.collision.PlasticEntityCollisionBox;
import dev.anvilcraft.plasticraft.entity.collision.PlasticEntityCollisionShapes;
import dev.anvilcraft.plasticraft.entity.collision.PlasticEntityGeometry;
import dev.anvilcraft.plasticraft.entity.collision.PlasticProjectileCollision;
import dev.anvilcraft.plasticraft.init.PlasticraftDataComponents;
import dev.anvilcraft.plasticraft.molding.model.MoldingVec3;
import dev.anvilcraft.plasticraft.molding.product.MoldedPlasticData;
import dev.anvilcraft.plasticraft.molding.product.MoldedPlasticGeometry;
import dev.anvilcraft.plasticraft.molding.type.MoldingBottleCap;
import dev.dubhe.anvilcraft.block.entity.BigRedButtonBlockEntity;
import dev.dubhe.anvilcraft.block.BigRedButtonBlock;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponentMap;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.BooleanOp;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

/** 将制品的实际底面固定在按钮的座面，并沿座面法线结算活动行程。 */
public final class MountedBottleCap {
    public static final int TRAVEL_EVENT = 84;
    private static final double TRAVEL = 2d / 16;
    private static final float THRESHOLD = 0.1f;
    private static final double EPSILON = 1e-7;
    private final BigRedButtonBlockEntity button;
    private @Nullable MoldedPlasticData data;
    private PlasticEntityOrientation orientation = PlasticEntityOrientation.DEFAULT;
    private Vec3 normal = Vec3.ZERO;
    private Vec3 modelOrigin = Vec3.ZERO;
    private VoxelShape localShape = Shapes.empty();
    private VoxelShape base = Shapes.empty();
    private VoxelShape restCollision = Shapes.empty();
    private List<PlasticConvexShape> restHulls = List.of();
    private List<PlasticConvexShape> depressedHulls = List.of();
    private List<PlasticConvexShape> depressedObstacles = List.of();
    private double travel = TRAVEL;
    private BondedPlasticShapeIndex.@Nullable Entry entry;
    private boolean handPressed;
    private boolean entityPressed;
    private boolean checkNewMount;
    private float previousProgress;
    private float progress;
    private float clientTarget;

    public MountedBottleCap(BigRedButtonBlockEntity button) {
        this.button = button;
    }

    public static MountedBottleCap get(BigRedButtonBlockEntity button) {
        return ((Holder) button).plasticraft$bottleCap();
    }

    public boolean installed() {
        return this.data != null;
    }

    public static Vec3 modelOrigin(MoldedPlasticData data) {
        return MoldingBottleCap.bottomBounds(data.surfaceMesh()).getCenter().scale(1d / 16);
    }

    public Vec3 modelOrigin() {
        return this.modelOrigin;
    }

    public static PlasticEntityOrientation orientation(Direction direction, DataComponentMap components) {
        var installed = components.get(PlasticraftDataComponents.PLACEMENT_ORIENTATION.get());
        if (installed == null) {
            return orientation(direction);
        }
        // 把复制的按钮贴到另一面时，保留瓶盖相对底座的转角。
        return installed.attachmentFace() == direction ? installed : new PlasticEntityOrientation(direction, installed.quarterTurn());
    }

    public static PlasticEntityOrientation orientation(Direction direction) {
        return direction == Direction.DOWN ? PlasticEntityOrientation.fromLongAxis(direction, Direction.NORTH)
            : new PlasticEntityOrientation(direction, 0);
    }

    public static Vec3 mountPoint(Direction facing, float progress) {
        return new Vec3(0.5, 0.5, 0.5).relative(facing, -0.25 - progress * TRAVEL);
    }

    /** 渲染沿用原按钮的两像素行程，薄盖按实际位移换算。 */
    public float progress(float partialTick) {
        return (float) (Mth.lerp(partialTick, this.previousProgress, this.progress) * this.travel / TRAVEL);
    }

    public float currentProgress() {
        return this.progress;
    }

    public void syncProgress(float value) {
        this.clientTarget = Math.clamp(value, 0f, 1f);
    }

    public boolean pressed(boolean handPressed) {
        this.handPressed = handPressed;
        return handPressed || this.entityPressed;
    }

    public void refresh() {
        Level level = this.button.getLevel();
        if (level == null || this.button.isRemoved()) {
            return;
        }
        ButtonMaterial cap = ButtonCaps.plastic(this.button.components());
        MoldedPlasticData next = cap == null ? null : MoldedPlasticData.get(cap.create()).orElse(null);
        Direction direction = this.button.getBlockState().getValue(BigRedButtonBlock.FACING);
        var orientation = orientation(direction, this.button.components());
        if (this.data == next && this.orientation.equals(orientation) && (next == null || this.entry != null)) {
            return;
        }
        this.data = next;
        if (next == null) {
            this.remove();
            this.progress = 0;
            this.previousProgress = 0;
            this.clientTarget = 0;
            if (this.entityPressed) {
                this.entityPressed = false;
                this.button.checkPressed();
            }
            return;
        }
        this.orientation = orientation;
        this.checkNewMount = true;
        this.normal = Vec3.atLowerCornerOf(direction.getNormal());
        this.modelOrigin = modelOrigin(next);
        PlasticEntityGeometry geometry = next.geometry();
        Vec3 anchor = Vec3.atLowerCornerOf(this.button.getBlockPos());
        Vec3 translation = anchor.add(mountPoint(direction, 0)).subtract(this.modelOrigin);
        this.base = ButtonMount.base(direction).move(anchor.x, anchor.y, anchor.z);
        this.restCollision = PlasticEntityCollisionShapes.rotate(geometry.collisionShape(), orientation, this.modelOrigin)
            .move(translation.x, translation.y, translation.z);
        List<PlasticConvexShape> hulls = new ArrayList<>();
        for (PlasticConvexShape shape : geometry.convexShapes()) {
            hulls.add(shape.rotate(orientation, this.modelOrigin).move(translation));
        }
        Vec3 mount = anchor.add(mountPoint(direction, 0));
        Vec3 meshOrigin = mount.subtract(rotate(new MoldingVec3(this.modelOrigin.x, this.modelOrigin.y, this.modelOrigin.z), orientation));
        for (var quad : next.zeroThicknessQuads()) {
            var vertices = List.of(quad.first(), quad.second(), quad.third(), quad.fourth()).stream()
                .map(vertex -> meshOrigin.add(rotate(vertex.scale(1d / 16), orientation))).toList();
            var face = new PlasticConvexShape.Face(vertices, rotate(quad.normal(), orientation));
            var sheet = PlasticConvexShape.thinFace(face, MoldedPlasticGeometry.INTERACTION_EPSILON_PIXELS / 16);
            hulls.add(sheet);
            this.restCollision = Shapes.joinUnoptimized(this.restCollision, Shapes.create(sheet.bounds()), BooleanOp.OR);
        }
        this.restHulls = List.copyOf(hulls);
        // 薄于原盖行程的制品以露出座面的实际高度为行程，压到底时仍能由底座支撑。
        this.travel = Math.min(TRAVEL, hulls.stream().mapToDouble(hull -> hull.project(this.normal).maximum() - mount.dot(this.normal))
            .max().orElse(0));
        Vec3 displacement = this.normal.scale(-this.travel);
        this.depressedHulls = hulls.stream().map(shape -> shape.move(displacement)).toList();
        this.depressedObstacles = this.withBase(this.depressedHulls);
        this.index(level);
    }

    private static Vec3 rotate(MoldingVec3 vector, PlasticEntityOrientation orientation) {
        return Vec3.ZERO.relative(orientation.orthogonalAxis(), vector.x())
            .relative(orientation.attachmentFace(), vector.y()).relative(orientation.longAxis(), vector.z());
    }

    private List<PlasticConvexShape> withBase(List<PlasticConvexShape> cap) {
        List<PlasticConvexShape> shapes = new ArrayList<>(cap.size() + 1);
        shapes.add(PlasticConvexShape.box(this.base.bounds()));
        shapes.addAll(cap);
        return List.copyOf(shapes);
    }

    private void index(Level level) {
        Vec3 offset = this.normal.scale(-this.progress * this.travel);
        VoxelShape collision = Shapes.or(this.base, this.restCollision.move(offset.x, offset.y, offset.z));
        List<PlasticConvexShape> cap = this.restHulls.stream().map(shape -> shape.move(offset)).toList();
        PlasticEntityCollisionBox box = PlasticEntityCollisionBox.atEntityPosition(
            collision, collision, this.withBase(cap), Vec3.ZERO, Vec3.ZERO
        );
        Travel travel = new Travel(this.normal, this.travel * (1 - this.progress), cap, this.depressedObstacles);
        var pos = this.button.getBlockPos();
        this.localShape = collision.move(-pos.getX(), -pos.getY(), -pos.getZ());
        this.entry = BondedPlasticShapeIndex.createEntry(pos, box, collision, travel);
        BondedPlasticShapeIndex.replace(level, pos, this.entry);
    }

    public VoxelShape localShape() {
        return this.localShape;
    }

    public @Nullable BlockHitResult clip(Vec3 start, Vec3 end) {
        if (this.entry == null) {
            return null;
        }
        return PlasticProjectileCollision.clip(this.entry, start, end);
    }

    public void remove() {
        Level level = this.button.getLevel();
        if (level != null && this.entry != null) {
            BondedPlasticShapeIndex.remove(level, this.button.getBlockPos());
        }
        this.entry = null;
        this.localShape = Shapes.empty();
        this.restCollision = Shapes.empty();
        this.restHulls = List.of();
        this.depressedHulls = List.of();
        this.depressedObstacles = List.of();
    }

    public void tick() {
        Level level = this.button.getLevel();
        if (level == null || this.data == null) {
            return;
        }
        if (this.orientation.attachmentFace() != this.button.getBlockState().getValue(BigRedButtonBlock.FACING)) {
            this.refresh();
        }
        this.previousProgress = this.progress;
        if (level.isClientSide()) {
            this.progress = this.clientTarget;
        } else {
            if (!this.checkNewMount && !this.entityPressed && !this.handPressed && this.progress == 0) {
                return;
            }
            this.checkNewMount = false;
            float demand = this.compression(level);
            boolean pressed = demand + EPSILON >= THRESHOLD;
            if (pressed != this.entityPressed) {
                this.entityPressed = pressed;
                this.button.checkPressed();
            }
            float hand = this.handPressed ? Math.min(1, this.progress + 0.5f) : 0;
            this.progress = Math.max(demand, Math.max(hand, this.progress - 0.5f));
        }
        if (this.progress != this.previousProgress) {
            this.updateTravel(level);
        }
    }

    public void contact(Entity mover) {
        Level level = this.button.getLevel();
        if (level == null || this.entry == null || mover.noPhysics || mover.isSpectator()) {
            return;
        }
        float demand = this.compression(mover);
        if (demand <= this.progress) {
            return;
        }
        if (level.isClientSide()) {
            this.clientTarget = demand;
        } else if (!this.entityPressed && demand + EPSILON >= THRESHOLD) {
            this.entityPressed = true;
            this.button.checkPressed();
        }
        this.progress = demand;
        this.updateTravel(level);
    }

    private void updateTravel(Level level) {
        this.index(level);
        if (!level.isClientSide()) {
            level.blockEvent(this.button.getBlockPos(), this.button.getBlockState().getBlock(), TRAVEL_EVENT,
                Math.round(this.progress * 255));
        }
    }

    private float compression(Level level) {
        if (this.restCollision.isEmpty()) {
            return 0;
        }
        Vec3 outward = this.normal.scale(this.travel);
        AABB sweep = this.restCollision.bounds().expandTowards(outward.scale(-1)).inflate(EPSILON);
        float result = 0;
        for (Entity entity : level.getEntities((Entity) null, sweep, candidate ->
            candidate.isAlive() && !candidate.isSpectator() && !candidate.noPhysics)) {
            result = Math.max(result, this.compression(entity));
        }
        return result;
    }

    private float compression(Entity entity) {
        List<PlasticConvexShape> obstacle = PlasticConvexCollisionResolver.collisionShapes(entity, entity.getBoundingBox());
        var contact = PlasticConvexCollisionResolver.sweep(this.depressedHulls, obstacle, this.normal.scale(this.travel));
        return contact == null ? 0 : (float) (1 - contact.time());
    }

    /** 只有沿法线压到活动盖的移动才能使用剩余行程，侧面和底座仍是刚性障碍。 */
    public record Travel(Vec3 normal, double remaining, List<PlasticConvexShape> cap, List<PlasticConvexShape> depressedObstacles) {
        public List<PlasticConvexShape> obstaclesFor(List<PlasticConvexShape> moving, Vec3 movement, List<PlasticConvexShape> current) {
            double inward = -movement.dot(this.normal);
            if (inward < EPSILON || this.remaining <= EPSILON) {
                return current;
            }
            PlasticConvexCollisionResolver.SweepContact hit = PlasticConvexCollisionResolver.sweep(moving, this.cap, movement);
            if (hit == null || hit.normal().dot(this.normal) <= EPSILON) {
                return current;
            }
            double push = inward * (1 - hit.time());
            if (push >= this.remaining) {
                return this.depressedObstacles;
            }
            // 斜向擦过瓶盖时，切向速度不会给盖子增加额外的可压行程。
            List<PlasticConvexShape> shifted = new ArrayList<>(current.size());
            shifted.add(current.getFirst());
            Vec3 offset = this.normal.scale(-push);
            for (PlasticConvexShape shape : this.cap) {
                shifted.add(shape.move(offset));
            }
            return shifted;
        }
    }

    /** 让按钮方块实体持有随其装卸的碰撞和动画状态。 */
    public interface Holder {
        MountedBottleCap plasticraft$bottleCap();
    }
}
