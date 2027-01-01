package dev.anvilcraft.plasticraft.entity;

import dev.anvilcraft.plasticraft.api.entity.CarrierMovableEntity;
import dev.anvilcraft.plasticraft.api.entity.PlasticGravityTypeProvider;
import dev.anvilcraft.plasticraft.api.entity.ShapedCollisionEntity;
import dev.anvilcraft.plasticraft.block.AbstractPlasticEntityBlock;
import dev.anvilcraft.plasticraft.block.piston.PlasticPistonOccupancy;
import dev.anvilcraft.plasticraft.entity.adhesive.AdhesiveBondingService;
import dev.anvilcraft.plasticraft.entity.adhesive.AdhesiveFaces;
import dev.anvilcraft.plasticraft.entity.adhesive.EntityBondManager;
import dev.anvilcraft.plasticraft.entity.adhesive.EntityBondState;
import dev.anvilcraft.plasticraft.entity.collision.PlasticCarrierPrediction;
import dev.anvilcraft.plasticraft.entity.collision.PlasticConvexShape;
import dev.anvilcraft.plasticraft.entity.collision.PlasticEntityCollisionBox;
import dev.anvilcraft.plasticraft.entity.collision.PlasticEntityContactResolver;
import dev.anvilcraft.plasticraft.entity.collision.PlasticEntityGeometry;
import dev.anvilcraft.plasticraft.entity.collision.PlasticPushChain;
import dev.anvilcraft.plasticraft.entity.physics.PlasticBlockEpoch;
import dev.anvilcraft.plasticraft.entity.physics.PlasticEntityGridSnapping;
import dev.anvilcraft.plasticraft.entity.physics.PlasticEntityPhysics;
import dev.anvilcraft.plasticraft.entity.physics.PlasticEntityRestState;
import dev.anvilcraft.plasticraft.entity.physics.PlasticFaceSupport;
import dev.anvilcraft.plasticraft.entity.physics.PlasticFluidPhysics;
import dev.anvilcraft.plasticraft.entity.physics.PlasticMagnetism;
import dev.anvilcraft.plasticraft.entity.physics.PlasticRestIndex;
import dev.anvilcraft.plasticraft.entity.physics.PlasticSlidingRailPhysics;
import dev.anvilcraft.plasticraft.entity.physics.PlasticWallSnapping;
import dev.anvilcraft.plasticraft.entity.redstone.PlasticObserverContact;
import dev.anvilcraft.plasticraft.init.PlasticraftDataComponents;
import dev.anvilcraft.plasticraft.item.DyeableMaterial;
import dev.anvilcraft.plasticraft.item.PlasticItemData;
import dev.anvilcraft.plasticraft.molding.imprint.EntitySticker;
import dev.anvilcraft.plasticraft.recipe.HardenedResinCauldronSupport;
import dev.dubhe.anvilcraft.api.event.AnvilEvent;
import dev.dubhe.anvilcraft.init.ModSoundEvents;
import dev.dubhe.anvilcraft.item.tool.AnvilHammerItem;
import dev.dubhe.anvilcraft.item.tool.MultitoolItem;
import dev.dubhe.anvilcraft.item.tool.MultitoolMode;
import dev.dubhe.anvilcraft.item.utility.MagnetItem;
import dev.dubhe.anvilcraft.util.AccelerateManager;
import dev.dubhe.anvilcraft.util.GravityManager;
import dev.dubhe.anvilcraft.util.GravityType;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.core.PositionAndRotation;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundAddEntityPacket;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.util.Mth;
import net.minecraft.util.Prediction;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.EntityEvent;
import net.minecraft.world.entity.EntitySelector;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Leashable;
import net.minecraft.world.entity.InterpolationHandler;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.PositionPath;
import net.minecraft.world.entity.item.FallingBlockEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.vehicle.boat.AbstractBoat;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.entity.EntityInLevelCallback;
import net.minecraft.world.level.gameevent.GameEvent;
import net.minecraft.world.level.gamerules.GameRules;
import net.minecraft.world.level.material.PushReaction;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.neoforged.neoforge.common.ItemAbilities;
import net.neoforged.neoforge.common.NeoForge;
import org.joml.Vector3f;
import org.joml.Vector3fc;
import org.jspecify.annotations.Nullable;

import java.util.Arrays;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/**
 * 可移动塑料制品共用的持久化落方块实现。
 *
 * <p>此处不能使用原版落方块的刻逻辑，因为它最终会变回方块，
 * 而这些制品必须保持为可碰撞、可推动的实体。此刻逻辑保留 AnvilCraft 的重力和加速入口点，
 * 同时明确管理这一不同的生命周期。</p>
 */
public abstract class AbstractPlasticEntity extends FallingBlockEntity
    implements PlasticGravityTypeProvider, CarrierMovableEntity, ShapedCollisionEntity, Leashable {
    public static final float COLLISION_SIZE = 1.0F;
    public static final float WOBBLE_DURATION_TICKS = 5f;

    private boolean processingMovement;
    private @Nullable LeashData leashData;
    private @Nullable BlockPos pendingRecipeDamage;

    private static final long HIT_BREAK_WINDOW_TICKS = 10L;
    private static final double AIR_DRAG = 0.98D;
    private static final double FLUID_VERTICAL_DRAG = 0.82D;
    private static final double FLUID_HORIZONTAL_DRAG = 0.86D;
    private static final EntityDataAccessor<Byte> ORIENTATION = SynchedEntityData.defineId(
        AbstractPlasticEntity.class,
        EntityDataSerializers.BYTE
    );
    private static final EntityDataAccessor<BlockState> DISPLAY_STATE = SynchedEntityData.defineId(
        AbstractPlasticEntity.class,
        EntityDataSerializers.BLOCK_STATE
    );
    private static final EntityDataAccessor<Boolean> MAGNETIZED = SynchedEntityData.defineId(
        AbstractPlasticEntity.class,
        EntityDataSerializers.BOOLEAN
    );
    private static final EntityDataAccessor<Byte> HAMMER_STABLE_ORIENTATION = SynchedEntityData.defineId(
        AbstractPlasticEntity.class,
        EntityDataSerializers.BYTE
    );
    private static final EntityDataAccessor<Byte> HAMMER_RETURN_FROM = SynchedEntityData.defineId(
        AbstractPlasticEntity.class,
        EntityDataSerializers.BYTE
    );
    private static final EntityDataAccessor<Long> HAMMER_RETURN_STARTED = SynchedEntityData.defineId(
        AbstractPlasticEntity.class,
        EntityDataSerializers.LONG
    );
    /** 客户端 Ctrl 中键需要完整物品状态，不能依赖仅用于显示的方块状态。 */
    private static final EntityDataAccessor<ItemStack> PICK_STACK = SynchedEntityData.defineId(
        AbstractPlasticEntity.class,
        EntityDataSerializers.ITEM_STACK
    );
    private static final EntityDataAccessor<Integer> HEAD_CARRIER = SynchedEntityData.defineId(
        AbstractPlasticEntity.class, EntityDataSerializers.INT
    );
    private static final EntityDataAccessor<Integer> HEAD_FOLLOWER = SynchedEntityData.defineId(
        AbstractPlasticEntity.class, EntityDataSerializers.INT
    );
    private static final EntityDataAccessor<Vector3fc> HEAD_OFFSET = SynchedEntityData.defineId(
        AbstractPlasticEntity.class, EntityDataSerializers.VECTOR3
    );
    private static final String TAG_HAMMER_STABLE_ORIENTATION = "HammerStableOrientation";
    private static final String TAG_HAMMER_RETURN_AT = "HammerReturnAt";
    private static final String TAG_HAMMER_RETURN_FROM = "HammerReturnFrom";
    private static final String TAG_HAMMER_RETURN_STARTED = "HammerReturnStarted";
    private static final byte NO_HAMMER_ORIENTATION = -1;
    private static final int HAMMER_DEFLECTION_HOLD_TICKS = 2;
    private static final double HAMMER_ROTATION_COLLISION_EPSILON = 1.0E-6D;
    private static final double CLIENT_HARD_CORRECTION_DISTANCE = 16.0D;
    private static final double CLIENT_MAX_PREDICTION_DISTANCE_SQR = 4.0D;
    private static final double CLIENT_MAX_PREDICTION_TRAVEL = 4.0D;
    private static final long CLIENT_PREDICTION_TIMEOUT_TICKS = 10L;
    public static final int HAMMER_RETURN_ANIMATION_TICKS = 5;

    private ItemStack dropStack = ItemStack.EMPTY;
    private PlasticEntityPhysics.SupportObservation supportObservation;
    private Vec3 headTravel = Vec3.ZERO;
    private @Nullable Vec3 clearHeadMovement;
    private long headTravelTime = Long.MIN_VALUE;
    private double clientHeadFallSpeed;
    private boolean clientHeadReleased;
    private Direction supportDirection;
    private Direction effectiveGravityDirection;
    private float directionalFallDistance;
    private int blockContactMask;
    private boolean carrierMoveInProgress;
    private boolean impactTrackingArmed;
    private boolean accelerationPositionCapture;
    private boolean accelerationMoveInProgress;
    private Vec3 accelerationRequestedMovement = Vec3.ZERO;
    private Vec3 accelerationActualMovement = Vec3.ZERO;
    private int impactContactMask;
    private int previousImpactContactMask;
    private int impactSoundTick = Integer.MIN_VALUE;
    private int impactSoundMask;
    private UUID lastSidePushCarrierId;
    private long lastSidePushCarrierGameTime = Long.MIN_VALUE;
    private boolean sideEntityPushInProgress;
    private final PlasticSlidingRailPhysics.State slidingRailState = new PlasticSlidingRailPhysics.State();
    private PlasticFaceSupport.@Nullable Registration faceSupport;
    private boolean clientSnapshotPending;
    private int clientSnapshotSteps;
    private float clientSnapshotYRot;
    private float clientSnapshotXRot;
    private boolean clientServerPositionInitialized;
    private double clientServerX;
    private double clientServerY;
    private double clientServerZ;
    private Vec3 clientPendingServerMovement = Vec3.ZERO;
    private final PlasticCarrierPrediction clientCarrierPrediction = new PlasticCarrierPrediction();
    private boolean clientSnapshotHardCorrection;
    private long clientLastPredictionConfirmationGameTime = Long.MIN_VALUE;
    private long clientCarrierMoveGameTime = Long.MIN_VALUE;
    private double clientCarrierMoveStartX;
    private double clientCarrierMoveStartY;
    private double clientCarrierMoveStartZ;
    private long hammerReturnAt = -1L;
    private long lastHit = Long.MIN_VALUE / 2;
    private boolean plasticGeometryReady;
    private PlasticEntityGeometry cachedGeometry;
    private PlasticEntityOrientation cachedGeometryOrientation;
    private PlasticEntityGeometry.Oriented cachedOrientedGeometry;
    private Vec3 cachedCollisionBoxPosition;
    private PlasticEntityCollisionBox cachedCollisionBox;
    private Vec3 cachedInteractionShapePosition;
    private VoxelShape cachedInteractionShape = Shapes.empty();
    private Set<BlockPos> observerContacts = Set.of();
    private boolean observerContactsDirty = true;
    private boolean silentObserverContactHydration;
    private long supportCacheGameTime = Long.MIN_VALUE;
    private long supportCacheBlockEpoch = Long.MIN_VALUE;
    private Vec3 supportCachePosition;
    private byte supportCacheOrientation;
    private final Entity[] cachedFindSupport = new Entity[6];
    private final boolean[] cachedFindSupportReady = new boolean[6];
    private final byte[] cachedHasBlockSupport = new byte[6];
    private Vec3 lastBroadcastDeltaMovement = Vec3.ZERO;
    private boolean lastFluidContact;
    private final PlasticEntityRestState restState = new PlasticEntityRestState();

    protected AbstractPlasticEntity(
        EntityType<? extends AbstractPlasticEntity> entityType,
        Level level
    ) {
        super(entityType, level);
        this.blocksBuilding = true;
        this.setNoGravity(false);
        this.plasticGeometryReady = true;
        this.refreshDimensions();
    }

    protected AbstractPlasticEntity(
        EntityType<? extends AbstractPlasticEntity> entityType,
        Level level,
        Vec3 position,
        BlockState displayState,
        ItemStack dropStack,
        PlasticEntityOrientation orientation
    ) {
        this(entityType, level);
        this.initializePlacement(position, displayState, dropStack, orientation);
    }

    final void initializePlacement(Vec3 position, BlockState displayState, ItemStack dropStack, PlasticEntityOrientation orientation) {
        this.setDisplayState(displayState);
        this.setOrientation(orientation);
        this.setDropStack(dropStack);
        this.setMagnetized(PlasticItemData.isMagnetized(dropStack == null ? ItemStack.EMPTY : dropStack));
        this.setPos(position);
        this.xo = position.x;
        this.yo = position.y;
        this.zo = position.z;
        this.setStartPos(this.blockPosition());
        this.impactTrackingArmed = false;
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(ORIENTATION, (byte) PlasticEntityOrientation.DEFAULT.pack())
            .define(DISPLAY_STATE, Blocks.SAND.defaultBlockState())
            .define(MAGNETIZED, false)
            .define(HAMMER_STABLE_ORIENTATION, NO_HAMMER_ORIENTATION)
            .define(HAMMER_RETURN_FROM, (byte) PlasticEntityOrientation.DEFAULT.pack())
            .define(HAMMER_RETURN_STARTED, -1L)
            .define(PICK_STACK, ItemStack.EMPTY)
            .define(HEAD_CARRIER, 0)
            .define(HEAD_FOLLOWER, 0)
            .define(HEAD_OFFSET, new Vector3f());
    }

    public final BlockState getDisplayState() {
        return this.entityData.get(DISPLAY_STATE);
    }

    /** 保持渲染、AnvilCraft 配方、生成数据包和后续运行时变体变化同步。 */
    /**
     * 撤销 AnvilCraft 对 {@link #blockState} 的传送门改写。
     * 必须在 {@code changeDimension} 保存实体前调用，否则新维度会读到末地尘。
     */
    public final void rejectPortalConversion() {
        if (this.level().isClientSide()) return;
        BlockState display = this.getDisplayState();
        if (this.blockState.equals(display)) return;
        this.blockState = display;
        this.blockData = null;
    }

    public final void setDisplayState(BlockState state) {
        BlockState displayState = Objects.requireNonNull(state, "state");
        this.blockState = displayState;
        this.entityData.set(DISPLAY_STATE, displayState);
        if (displayState.hasProperty(AbstractPlasticEntityBlock.MAGNETIZED)) {
            this.entityData.set(
                MAGNETIZED,
                displayState.getValue(AbstractPlasticEntityBlock.MAGNETIZED)
            );
        }
        this.invalidatePlasticGeometry();
    }

    @Override
    public void onSyncedDataUpdated(EntityDataAccessor<?> key) {
        super.onSyncedDataUpdated(key);
        if (HEAD_CARRIER.equals(key)) {
            this.clientHeadReleased = false;
            this.clientHeadFallSpeed = 0;
        }
        if (DISPLAY_STATE.equals(key)) {
            this.blockState = this.entityData.get(DISPLAY_STATE);
        }
        if (ORIENTATION.equals(key) || DISPLAY_STATE.equals(key)) {
            this.invalidatePlasticGeometry();
        }
    }

    @Override
    public void onSyncedDataUpdated(List<SynchedEntityData.DataValue<?>> updates) {
        super.onSyncedDataUpdated(updates);
        int id = this.entityData.get(HEAD_CARRIER);
        if (id == 0 || !this.level().isClientSide() || this.isNoGravity()) {
            return;
        }
        // 承载者和接触偏移分开同步。整批数据生效后，先结束接住前的下落插值，
        // 否则空中接住的第一步横移会把旧高度误判为玩家已从制品下方飞出。
        for (var update : updates) {
            if (update.id() == HEAD_CARRIER.id() && this.level().getEntity(id) instanceof Player player
                && player.isAlive() && !player.isSpectator()) {
                this.startClientHeadCarry(player);
                return;
            }
        }
    }

    @Override
    public final BlockState getBlockState() {
        return this.getDisplayState();
    }

    @Override
    public void recreateFromPacket(ClientboundAddEntityPacket packet) {
        super.recreateFromPacket(packet);
        this.setDisplayState(this.blockState);
        this.resetClientSnapshots();
    }

    private void resetClientSnapshots() {
        this.clientSnapshotYRot = this.getYRot();
        this.clientSnapshotXRot = this.getXRot();
        this.clientSnapshotPending = false;
        this.clientSnapshotSteps = 0;
        this.clientServerPositionInitialized = true;
        this.clientServerX = this.getX();
        this.clientServerY = this.getY();
        this.clientServerZ = this.getZ();
        this.clientPendingServerMovement = Vec3.ZERO;
        this.clientCarrierPrediction.clear();
        this.clientSnapshotHardCorrection = false;
        this.clientLastPredictionConfirmationGameTime = Long.MIN_VALUE;
    }

    @Override
    protected InterpolationHandler createInterpolationHandler() {
        if (!this.level().isClientSide()) {
            return InterpolationHandler.NO_OP;
        }
        // 实体刻会先核对承载预测再进行插值，原版逐刻插值和位移预测不能再叠加一次。
        return new InterpolationHandler.NoOpInterpolationHandler() {
            @Override
            public PositionAndRotation target() {
                Vec3 position = clientServerPositionInitialized
                    ? new Vec3(clientServerX, clientServerY, clientServerZ)
                    : AbstractPlasticEntity.this.position();
                boolean active = this.hasActiveInterpolation();
                return new PositionAndRotation.Immutable(position,
                    active ? clientSnapshotYRot : getYRot(), active ? clientSnapshotXRot : getXRot());
            }

            @Override
            public boolean interpolateTo(@Nullable PositionPath path, float yaw, float pitch, boolean hasRotation) {
                PositionAndRotation previous = this.target();
                Vec3 end = path == null ? previous.position() : path.endPosition();
                acceptServerSnapshot(end.x, end.y, end.z,
                    hasRotation ? yaw : previous.yRot(), hasRotation ? pitch : previous.xRot());
                return true;
            }

            @Override
            public boolean hasActiveInterpolation() {
                return clientSnapshotPending || clientSnapshotSteps > 0;
            }

            @Override
            public void cancel() {
                resetClientSnapshots();
            }
        };
    }

    private void acceptServerSnapshot(double x, double y, double z, float yRot, float xRot) {
        Vec3 serverMovement = this.clientServerPositionInitialized
            ? new Vec3(x - this.clientServerX, y - this.clientServerY, z - this.clientServerZ)
            : Vec3.ZERO;
        if (this.clientCarrierPrediction.resetIfDiscontinuous(
            serverMovement,
            CLIENT_HARD_CORRECTION_DISTANCE
        )) {
            this.clientPendingServerMovement = Vec3.ZERO;
            this.clientLastPredictionConfirmationGameTime = Long.MIN_VALUE;
            this.clientSnapshotHardCorrection = true;
        } else {
            // 零位移快照可能只是服务端尚未处理本地推动；交给有序路径和超时逻辑决定是否回正。
            this.clientPendingServerMovement = this.clientPendingServerMovement.add(serverMovement);
        }
        this.clientServerPositionInitialized = true;
        this.clientServerX = x;
        this.clientServerY = y;
        this.clientServerZ = z;
        this.clientSnapshotYRot = yRot;
        this.clientSnapshotXRot = xRot;
        this.clientSnapshotSteps = 3;
        this.clientSnapshotPending = true;
    }

    private boolean clearExpiredClientPrediction() {
        if (this.clientCarrierPrediction.isEmpty()
            || !this.clientServerPositionInitialized
            || this.level().getGameTime() - this.clientLastPredictionConfirmationGameTime
                <= CLIENT_PREDICTION_TIMEOUT_TICKS) {
            return false;
        }
        this.clientCarrierPrediction.clear();
        this.clientLastPredictionConfirmationGameTime = Long.MIN_VALUE;
        return true;
    }

    private boolean shouldHardCorrectClientSnapshot(Vec3 snapshotPosition) {
        return !Double.isFinite(snapshotPosition.x)
            || !Double.isFinite(snapshotPosition.y)
            || !Double.isFinite(snapshotPosition.z)
            || this.position().distanceToSqr(snapshotPosition)
                > CLIENT_HARD_CORRECTION_DISTANCE * CLIENT_HARD_CORRECTION_DISTANCE;
    }

    public final PlasticEntityOrientation getOrientation() {
        return PlasticEntityOrientation.unpack(Byte.toUnsignedInt(this.entityData.get(ORIENTATION)));
    }

    public final void setOrientation(PlasticEntityOrientation orientation) {
        this.entityData.set(ORIENTATION, (byte) Objects.requireNonNull(orientation, "orientation").pack());
        this.invalidatePlasticGeometry();
    }

    public final boolean isHammerDeflected() {
        return this.entityData.get(HAMMER_STABLE_ORIENTATION) != NO_HAMMER_ORIENTATION
            || this.entityData.get(HAMMER_RETURN_STARTED) >= 0L;
    }

    public final HammerRotationAnimation getHammerRotationAnimation(float partialTick) {
        long returnStarted = this.entityData.get(HAMMER_RETURN_STARTED);
        if (returnStarted < 0L) return null;
        float progress = Math.clamp(
            (this.level().getGameTime() + partialTick - returnStarted) / HAMMER_RETURN_ANIMATION_TICKS,
            0.0F,
            1.0F
        );
        return new HammerRotationAnimation(
            PlasticEntityOrientation.unpack(Byte.toUnsignedInt(this.entityData.get(HAMMER_RETURN_FROM))),
            this.getOrientation(),
            progress
        );
    }

    public final boolean startHammerDeflection(PlasticEntityOrientation targetOrientation) {
        PlasticEntityOrientation target = Objects.requireNonNull(targetOrientation, "targetOrientation");
        if (!this.canHammerRotateTo(target)) return false;
        byte pendingStable = this.entityData.get(HAMMER_STABLE_ORIENTATION);
        byte stableOrientation = pendingStable == NO_HAMMER_ORIENTATION
            ? this.entityData.get(ORIENTATION)
            : pendingStable;
        byte packedTarget = target.pack();
        if (packedTarget == stableOrientation) return false;

        this.entityData.set(HAMMER_STABLE_ORIENTATION, stableOrientation);
        this.setOrientation(target);
        this.entityData.set(HAMMER_RETURN_FROM, packedTarget);
        this.entityData.set(HAMMER_RETURN_STARTED, -1L);
        this.hammerReturnAt = this.level().getGameTime() + HAMMER_DEFLECTION_HOLD_TICKS;
        this.needsSync = true;
        this.syncVelocity = true;
        return true;
    }

    public final boolean isMagnetized() {
        return this.entityData.get(MAGNETIZED);
    }

    public final int getDisplayTint() {
        if (!this.supportsDyeing()) return 0xFFFFFF;
        return DyeableMaterial.tint(this.getDisplayState());
    }

    public final void setMagnetized(boolean magnetized) {
        this.entityData.set(MAGNETIZED, magnetized);
        BlockState state = this.getDisplayState();
        if (state.hasProperty(AbstractPlasticEntityBlock.MAGNETIZED)
            && state.getValue(AbstractPlasticEntityBlock.MAGNETIZED) != magnetized) {
            this.blockState = state.setValue(AbstractPlasticEntityBlock.MAGNETIZED, magnetized);
            this.entityData.set(DISPLAY_STATE, this.blockState);
        }
    }

    @Override
    public final boolean anvilcraft$isMagnetized() {
        return this.isMagnetized();
    }

    @Override
    public final boolean anvilcraft$canCollisionCraft() {
        // 水平碰撞合成属于铁砧行为；塑料实体改用下方带方向的落地钩子。
        return false;
    }

    public final ItemStack getDropStack() {
        ItemStack stack = this.dropStack.isEmpty() ? this.createDefaultDropStack() : this.dropStack;
        if (stack == null || stack.isEmpty()) return ItemStack.EMPTY;
        ItemStack copy = stack.copy();
        PlasticItemData.setMaterial(copy, this.materialKey());
        if (!this.supportsDyeing()) PlasticItemData.clearColor(copy);
        PlasticItemData.setMagnetized(copy, this.isMagnetized());
        return this.prepareDropStack(copy);
    }

    public final List<EntitySticker> stickers() {
        return this.entityData.get(PICK_STACK).getOrDefault(PlasticraftDataComponents.ENTITY_STICKERS.get(), List.of());
    }

    public final void setStickers(List<EntitySticker> stickers) {
        ItemStack stack = this.dropStack.isEmpty() ? this.createDefaultDropStack() : this.dropStack.copy();
        if (stickers.isEmpty()) {
            stack.remove(PlasticraftDataComponents.ENTITY_STICKERS.get());
        } else {
            stack.set(PlasticraftDataComponents.ENTITY_STICKERS.get(), List.copyOf(stickers));
        }
        // 贴纸只改变表面，保留成型库存和托盘的运行状态。
        this.dropStack = stack;
        this.entityData.set(PICK_STACK, stack.copy());
    }

    public final void setDropStack(ItemStack stack) {
        this.dropStack = stack == null ? ItemStack.EMPTY : stack.copy();
        if (this.dropStack.getCount() > 1) {
            this.dropStack.setCount(1);
        }
        if (!this.dropStack.isEmpty()) {
            if (this.dropStack.getOrDefault(PlasticraftDataComponents.ENTITY_STICKERS.get(), List.of()).isEmpty()) {
                this.dropStack.remove(PlasticraftDataComponents.ENTITY_STICKERS.get());
            }
            PlasticItemData.setMaterial(this.dropStack, this.materialKey());
            if (!this.supportsDyeing()) PlasticItemData.clearColor(this.dropStack);
        }
        this.entityData.set(PICK_STACK, this.dropStack.copy());
        this.onDropStackChanged(this.dropStack.copy());
    }

    /** 只有内容另有同步字段时才能单独更新掉落物，避免每次液位变化都重发成型网格。 */
    protected final void replaceDropContents(ItemStack stack) {
        this.dropStack = stack.copy();
    }

    /** 子类可在回收前把当前实体状态写回物品组件。 */
    protected ItemStack prepareDropStack(ItemStack stack) {
        return stack;
    }

    /** 子类可把物品携带的动态数据同步给客户端，但不得依赖渲染状态。 */
    protected void onDropStackChanged(ItemStack stack) {
    }

    protected abstract ItemStack createDefaultDropStack();

    /** 用于迁移仅含旧颜色数据物品堆的材料标识。 */
    protected String materialKey() {
        return "hardened_resin";
    }

    /** 固定颜色树脂制品有意不提供调色板能力。 */
    protected boolean supportsDyeing() {
        return DyeableMaterial.supportsDyeing(this.materialKey());
    }

    @Override
    public GravityType plasticraft$getGravityType() {
        return GravityType.NORMAL;
    }

    @Override
    protected Component getTypeName() {
        return this.getDisplayState().getBlock().getName();
    }

    @Override
    public Vec3 anvilcraft$getAdditionalGravity(double baseGravity) {
        return PlasticMagnetism.calculatePointGravity(this, baseGravity);
    }

    protected boolean isBuoyantInFluids() {
        return true;
    }

    protected double getFluidBuoyancyAcceleration(PlasticFluidPhysics.FluidContact contact, Vec3 gravity) {
        if (!contact.isPresent()) return 0.0D;
        // 塑料实体半浸没时达到中性浮力，使质心停留在流体表面，
        // 而不会在数刻后被弹出水面。
        return Math.abs(gravity.y) * 2.0D * contact.submergedFraction();
    }

    /** 渲染器读取当前实体的有效重力，不把液面逻辑写入物理或渲染状态。 */
    public final Vec3 plasticraft$getEffectiveGravityVector() {
        if (this.isNoGravity() || AccelerateManager.isControlledByRing(this)) return Vec3.ZERO;
        Vec3 gravity = GravityManager.getNetGravityVectorForFallingBlock(this);
        if (!this.isBuoyantInFluids()) return gravity;
        PlasticFluidPhysics.FluidContact contact = PlasticFluidPhysics.sample(this);
        return gravity.add(0.0D, this.getFluidBuoyancyAcceleration(contact, gravity), 0.0D);
    }

    /**
     * AnvilCraft 的落地配方约定以世界向下为方向：使用方会检查
     * {@code event.pos.below()}。其他冲击方向仍是有效的物理接触，
     * 但若作为该事件发布就会指向错误的方块。
     */
    protected boolean triggersAnvilCraftLandingEvents(Direction impactDirection) {
        // AnvilCraft 的公开落地上下文以世界向下为基准，配方会使用 "below" 偏移，
        // 因此必须同时满足该方向和实际底面条件。
        return impactDirection == Direction.DOWN
            && impactDirection == this.getOrientation().attachmentFace().getOpposite();
    }

    /** 后续塑料类型可用自身的损坏状态或耐久模型替代销毁行为。 */
    protected void handleAnvilCraftLandingDamage(BlockPos centerPos) {
        this.requestRecipeDamage(centerPos);
    }

    /** 功能类型可在逐格落砧事件之前执行只按整次落地生效的流程。 */
    protected void handleLandingOnce(BlockPos centerPos, float fallDistance) {
    }

    /** 功能类型可在普通落砧配方发布前执行并消费单格落地流程。 */
    protected boolean handleAdditionalAnvilCraftLanding(AnvilEvent.OnLand event) {
        return false;
    }

    public boolean isProcessingImpact() {
        return this.processingMovement;
    }

    /** 同一轮移动可同时触发实体接触和方块落砧，全部加工后统一结算损伤。 */
    public void requestRecipeDamage(BlockPos pos) {
        if (this.processingMovement) {
            this.pendingRecipeDamage = pos;
        } else {
            this.applyAnvilCraftRecipeDamage(pos);
        }
    }

    /** 不伪造落地事件，直接应用 DamageAnvil 配方结果。 */
    public void applyAnvilCraftRecipeDamage(BlockPos pos) {
        if (!this.isSilent()) {
            this.level().levelEvent(1029, pos, 0);
        }
        this.discard();
    }

    /** 后续变体可自定义加速来源，同时保留感知碰撞的位置修正。 */
    protected void applyAnvilCraftAcceleration() {
        AccelerateManager.handleAcceleration(this);
    }

    @Override
    public void setPos(double x, double y, double z) {
        Vec3 previousPosition = this.position();
        if (!this.accelerationPositionCapture || this.accelerationMoveInProgress) {
            super.setPos(x, y, z);
            this.markObserverContactsDirty(previousPosition);
            return;
        }

        Vec3 requestedMovement = new Vec3(x - this.getX(), y - this.getY(), z - this.getZ());
        if (!Double.isFinite(requestedMovement.lengthSqr())
            || requestedMovement.lengthSqr()
                <= PlasticEntityPhysics.FACE_EPSILON * PlasticEntityPhysics.FACE_EPSILON) {
            super.setPos(x, y, z);
            this.markObserverContactsDirty(previousPosition);
            return;
        }

        Vec3 startPosition = this.position();
        this.accelerationRequestedMovement = this.accelerationRequestedMovement.add(requestedMovement);
        this.accelerationMoveInProgress = true;
        try {
            // AccelerateManager 使用 setPos 将高速砧重新居中。
            // 仅通过 Entity.move 重放这次局部修正，使普通传送仍保持原有语义。
            this.move(MoverType.SELF, requestedMovement);
        } finally {
            this.accelerationActualMovement = this.accelerationActualMovement.add(
                this.position().subtract(startPosition)
            );
            this.accelerationMoveInProgress = false;
        }
        this.markObserverContactsDirty(previousPosition);
    }

    private void markObserverContactsDirty(Vec3 previousPosition) {
        if (this.position().equals(previousPosition)) return;
        this.observerContactsDirty = true;
        // 自身移动会改变周围实体的支撑与侧向接触关系。索引登记时已外扩一格，
        // 因此用移动后的包围盒直接查询即可命中所有一格内的休眠实体（含自身）。
        if (!this.level().isClientSide()) {
            PlasticRestIndex.wakeInBounds(this.level(), this.getBoundingBox());
        }
    }

    /**
     * 支撑查询在单次 {@code tick} 内会被重复问到五六次，这里按刻记忆化。
     *
     * <p>缓存键取 {@code (gameTime, 方块纪元, position() 引用, 朝向)}：{@code Entity#setPosRaw} 只在坐标真正
     * 变化时才新建 {@link Vec3}，因此引用比较就是一次零成本的「本实体是否移动过」判定。实体逐个 tick，
     * 本实体不动时其它实体也不可能被本实体的推挤链移动，所以引用未变即代表可见的实体布局未变；
     * 方块纪元额外覆盖刻内的方块写入。几何体（含显示状态）变化经 {@link #invalidatePlasticGeometry()} 失效。</p>
     */
    private void ensureSupportCacheValid() {
        long gameTime = this.level().getGameTime();
        long blockEpoch = PlasticBlockEpoch.current();
        Vec3 position = this.position();
        byte orientation = (byte) this.getOrientation().pack();
        if (this.supportCacheGameTime == gameTime
            && this.supportCacheBlockEpoch == blockEpoch
            && this.supportCachePosition == position
            && this.supportCacheOrientation == orientation) {
            return;
        }
        this.supportCacheGameTime = gameTime;
        this.supportCacheBlockEpoch = blockEpoch;
        this.supportCachePosition = position;
        this.supportCacheOrientation = orientation;
        Arrays.fill(this.cachedFindSupport, null);
        Arrays.fill(this.cachedFindSupportReady, false);
        Arrays.fill(this.cachedHasBlockSupport, (byte) 0);
    }

    /**
     * {@code null} 是合法结果，因此用单独的就绪标记区分「未算过」和「算过且没有支撑」。
     *
     * <p>撞击回调（锅体配方、铁砧砸伤）可能在同一刻内移除支撑实体，而本实体位置并未改变。
     * {@code findSupport} 本身会过滤已移除实体，这里对缓存值补一次同样的判定以保持行为一致。</p>
     */
    private Entity cachedFindSupport(Direction gravityDirection) {
        this.ensureSupportCacheValid();
        int index = gravityDirection.ordinal();
        Entity cached = this.cachedFindSupport[index];
        if (!this.cachedFindSupportReady[index] || (cached != null && cached.isRemoved())) {
            cached = PlasticEntityPhysics.findSupport(this, gravityDirection);
            this.cachedFindSupport[index] = cached;
            this.cachedFindSupportReady[index] = true;
        }
        return cached;
    }

    /** 0 未算过、1 无支撑、2 有支撑。 */
    private boolean cachedHasBlockSupport(Direction gravityDirection) {
        this.ensureSupportCacheValid();
        int index = gravityDirection.ordinal();
        byte cached = this.cachedHasBlockSupport[index];
        if (cached != 0) return cached == 2;
        boolean supported = PlasticEntityPhysics.hasBlockSupport(this, gravityDirection);
        this.cachedHasBlockSupport[index] = (byte) (supported ? 2 : 1);
        return supported;
    }

    @Override
    public void tick() {
        // 落方块不走 Entity.baseTick，拉力要在休眠判断前写入速度。
        if (this.leashData != null && this.level() instanceof ServerLevel level) {
            Entity holder = this.leashData.leashHolder;
            if (holder != null && holder.level() != level) {
                this.dropLeash();
            } else {
                Leashable.tickLeash(level, this);
            }
        }
        PlasticPistonOccupancy.MotionTarget pistonTarget = PlasticPistonOccupancy.movementTarget(this);
        if (pistonTarget != null) {
            // 活塞分支在休眠检查之前返回，若不在此唤醒，被推动的休眠实体会留下过期的索引登记。
            this.plasticraft$wakeFromRest();
            this.tickPistonMovement(pistonTarget);
            this.refreshObserverContacts();
            return;
        }
        if (this.level().isClientSide()) {
            // ClientLevel 会在每个实体执行刻逻辑前记录旧坐标。本地玩家可能在同一轮实体处理中更早推动该实体，
            // 因此保留推动前位置，让原版局部刻渲染器绘制这段位移，而不是将其隐藏。
            if (this.clientCarrierMoveGameTime == this.level().getGameTime()) {
                this.xOld = this.xo = this.clientCarrierMoveStartX;
                this.yOld = this.yo = this.clientCarrierMoveStartY;
                this.zOld = this.zo = this.clientCarrierMoveStartZ;
            }
            if (this.entityData.get(HEAD_CARRIER) != 0 && !this.clientHeadReleased) {
                ClientHeadCarry.defer(this);
            } else {
                this.tickClientSnapshot();
            }
            this.firstTick = false;
            return;
        }

        if (this.restState.isResting() && !this.tickWhileResting()) return;

        this.processingMovement = true;
        try {
            this.tickServerMovement();
        } finally {
            this.processingMovement = false;
            BlockPos damagePos = this.pendingRecipeDamage;
            this.pendingRecipeDamage = null;
            if (damagePos != null && !this.isRemoved()) {
                this.applyAnvilCraftRecipeDamage(damagePos);
            }
        }
    }

    private void tickClientSnapshot() {
        boolean receivedSnapshot = this.clientSnapshotPending;
        if (receivedSnapshot) {
            if (this.clientCarrierPrediction.reconcile(this.clientPendingServerMovement)) {
                this.clientLastPredictionConfirmationGameTime = this.level().getGameTime();
            }
            this.clientPendingServerMovement = Vec3.ZERO;
            this.clientSnapshotPending = false;
        }
        boolean predictionCleared = this.clearExpiredClientPrediction();
        if (predictionCleared && this.clientSnapshotSteps == 0) {
            this.clientSnapshotSteps = 1;
        }
        // 服务端确认量与本刻本地推动在同一处归并，避免包处理顺序让链尾实体重复前进。
        if (this.clientServerPositionInitialized
            && (receivedSnapshot || predictionCleared || this.clientSnapshotSteps > 0)) {
            Vec3 snapshotPosition = new Vec3(
                this.clientServerX,
                this.clientServerY,
                this.clientServerZ
            ).add(this.clientCarrierPrediction.pendingMovement());
            if (this.clientSnapshotHardCorrection || this.shouldHardCorrectClientSnapshot(snapshotPosition)) {
                this.setPos(snapshotPosition);
                this.setRot(this.clientSnapshotYRot, this.clientSnapshotXRot);
                this.clientSnapshotSteps = 0;
                this.xOld = this.xo = this.getX();
                this.yOld = this.yo = this.getY();
                this.zOld = this.zo = this.getZ();
            } else {
                int interpolationSteps = Math.max(1, this.clientSnapshotSteps);
                this.setPos(this.position().lerp(snapshotPosition, 1.0D / interpolationSteps));
                this.setRot(
                    this.getYRot()
                        + Mth.wrapDegrees(this.clientSnapshotYRot - this.getYRot()) / interpolationSteps,
                    this.getXRot()
                        + Mth.wrapDegrees(this.clientSnapshotXRot - this.getXRot()) / interpolationSteps
                );
                this.clientSnapshotSteps = interpolationSteps - 1;
            }
            this.clientSnapshotHardCorrection = false;
        }
        // 仅重建本地玩家碰撞预测所需的支撑关系，实体运动仍由服务端快照决定。
        this.refreshClientSupportObservation();
    }

    private void tickServerMovement() {
        // FallingBlockEntity.tick 有意跳过 Entity#baseTick。
        // 此处保留通常由 baseTick 推进的插值和边沿触发状态。
        this.xo = this.getX();
        this.yo = this.getY();
        this.zo = this.getZ();
        this.xRotO = this.getXRot();
        this.yRotO = this.getYRot();
        this.previousImpactContactMask = this.impactContactMask;
        this.impactContactMask = 0;
        this.tickHammerDeflection();
        // AnvilCraft 会把下落方块的 blockState 改成末地尘等传送门产物。
        // 塑料实体必须保持自身展示方块并正常传送，因此这里写回被改掉的字段。
        this.rejectPortalConversion();

        // FallingBlockEntity 使用精简的生命周期，不调用 Entity#baseTick。
        // 浮力依赖 NeoForge 的流体映射，因此需要显式刷新流体占用情况。
        this.updateFluidInteraction();
        // 首刻之后仍保持持久化实体的流体和熔岩生命周期一致；
        // 原版 FallingBlockEntity 通常会在此差异产生影响前消失。
        this.firstTick = false;

        if (this.time < Integer.MAX_VALUE) {
            this.time++;
        }

        Vec3 velocityBeforeAcceleration = this.getDeltaMovement();
        Vec3 positionBeforeAcceleration = this.position();
        AABB boxBeforeAcceleration = this.getBoundingBox();
        this.accelerationRequestedMovement = Vec3.ZERO;
        this.accelerationActualMovement = Vec3.ZERO;
        this.accelerationPositionCapture = true;
        try {
            this.applyAnvilCraftAcceleration();
        } finally {
            this.accelerationPositionCapture = false;
        }
        Vec3 accelerationRequestedMovement = this.accelerationRequestedMovement;
        Vec3 accelerationActualMovement = this.accelerationActualMovement;
        boolean onSlidingRail = this.slidingRailState.tick(this);
        boolean controlledByRing = AccelerateManager.isControlledByRing(this);
        boolean accelerationChangedMovement = !this.getDeltaMovement().equals(velocityBeforeAcceleration)
            || accelerationActualMovement.lengthSqr()
                > PlasticEntityPhysics.FACE_EPSILON * PlasticEntityPhysics.FACE_EPSILON;
        PlasticFluidPhysics.FluidContact fluidContact = PlasticFluidPhysics.sample(this);
        Vec3 gravity = this.isNoGravity()
            ? Vec3.ZERO
            : GravityManager.getNetGravityVectorForFallingBlock(this);
        double buoyancy = !controlledByRing && this.isBuoyantInFluids()
            ? this.getFluidBuoyancyAcceleration(fluidContact, gravity)
            : 0.0D;
        Vec3 effectiveGravity = controlledByRing
            ? Vec3.ZERO
            : gravity.add(0.0D, buoyancy, 0.0D);
        if (!this.isNoGravity() && !controlledByRing) {
            this.setDeltaMovement(this.getDeltaMovement().add(effectiveGravity));
        }
        Direction gravityDirection = controlledByRing
            ? null
            : PlasticEntityPhysics.directionOrNull(effectiveGravity);
        this.updateEffectiveGravityDirection(gravityDirection);
        this.releaseHeadCarryIfSeparated(gravityDirection);
        if (accelerationRequestedMovement.lengthSqr()
            > PlasticEntityPhysics.FACE_EPSILON * PlasticEntityPhysics.FACE_EPSILON) {
            boolean hadBlockSupportBeforeAcceleration = gravityDirection != null
                && PlasticEntityPhysics.hasBlockSupport(this, boxBeforeAcceleration, gravityDirection);
            Entity accelerationSupport = gravityDirection == null
                ? null
                : PlasticEntityPhysics.findSupport(this, boxBeforeAcceleration, gravityDirection);
            Entity accelerationPostSupport = gravityDirection == null
                ? null
                : this.cachedFindSupport(gravityDirection);
            this.handleEntityImpact(
                gravityDirection,
                accelerationPostSupport,
                accelerationRequestedMovement,
                accelerationActualMovement,
                hadBlockSupportBeforeAcceleration,
                accelerationSupport != null
                && PlasticEntityPhysics.hasImmediateEntityContact(
                        this,
                        boxBeforeAcceleration,
                        accelerationSupport,
                        gravityDirection
                    )
            );
            this.setDeltaMovement(this.resolveCollisionVelocity(
                accelerationRequestedMovement,
                accelerationActualMovement,
                this.getDeltaMovement(),
                gravityDirection
            ));
            this.handleNewCollisionContacts(accelerationRequestedMovement, accelerationActualMovement);
            PlasticEntityGridSnapping.applyAfterMove(
                this,
                accelerationRequestedMovement,
                accelerationActualMovement
            );
            this.updateLandingState(
                gravityDirection,
                accelerationRequestedMovement,
                accelerationActualMovement,
                accelerationPostSupport != null
                    && PlasticEntityPhysics.hasImmediateEntityContact(
                        this,
                        accelerationPostSupport,
                        gravityDirection
                    ),
                gravityDirection != null
                    && PlasticEntityPhysics.hasImmediateBlockContact(this, boxBeforeAcceleration, gravityDirection)
            );
            if (this.isRemoved()) return;
        } else {
            this.initializeExistingBlockContact(gravityDirection);
        }
        this.handleSweptCauldronImpact(positionBeforeAcceleration, accelerationActualMovement);
        if (this.isRemoved()) return;
        Entity support = gravityDirection == null
            ? null
            : this.cachedFindSupport(gravityDirection);
        PlasticEntityPhysics.SupportObservation preMoveObservation = support == null
            ? null
            : PlasticEntityPhysics.SupportObservation.capture(support);

        Vec3 observedCarrierMovement = preMoveObservation == null
            ? Vec3.ZERO
            : PlasticEntityPhysics.carriedMovement(
                this.supportObservation,
                preMoveObservation,
                gravityDirection
        );
        this.moveWithCarrierDisplacement(support, observedCarrierMovement);
        if (this.isRemoved()) return;

        support = gravityDirection == null
            ? null
            : this.cachedFindSupport(gravityDirection);
        boolean hadBlockSupportBeforeMove = gravityDirection != null
            && this.cachedHasBlockSupport(gravityDirection);
        boolean hadBlockContactBeforeMove = gravityDirection != null
            && PlasticEntityPhysics.hasImmediateBlockContact(this, gravityDirection);
        boolean hadEntitySupportBeforeMove = support != null
            && PlasticEntityPhysics.hasImmediateEntityContact(this, support, gravityDirection);

        Vec3 requestedMovement = this.getDeltaMovement();
        Vec3 positionBeforeMove = this.position();
        this.move(MoverType.SELF, requestedMovement);
        if (this.isRemoved()) return;
        this.handlePortal();
        if (this.isRemoved()) return;
        Vec3 actualMovement = this.position().subtract(positionBeforeMove);
        PlasticEntityGridSnapping.applyAfterMove(this, requestedMovement, actualMovement);
        // Entity.move 和 AnvilCraft 的 EntityMixin 负责碰撞轴清零、扫掠重力速度冲量、
        // 天体裁剪和圆环偏转。读取移动后的速度可保留这四种处理结果。
        Vec3 velocityAfterMove = PlasticEntityPhysics.removeClippedVelocity(
            this.getDeltaMovement(),
            requestedMovement,
            actualMovement
        );
        Entity entitySupportAfterMove = gravityDirection == null
            ? null
            : this.cachedFindSupport(gravityDirection);
        boolean entitySupportCollision = gravityDirection != null
            && entitySupportAfterMove != null
            && PlasticEntityPhysics.collidedAlongGravity(requestedMovement, actualMovement, gravityDirection)
            && !this.cachedHasBlockSupport(gravityDirection);
        // 下降后重新落到同一玩家头上时消去法向冲量，避免弹性制品反复弹起并向下推玩家。
        boolean backOnHead = entitySupportCollision && gravityDirection == Direction.DOWN
            && this.carriesOnHead(entitySupportAfterMove, entitySupportAfterMove.getBoundingBox());
        velocityAfterMove = this.resolveCollisionVelocity(
            backOnHead ? requestedMovement.with(Direction.Axis.Y, actualMovement.y) : requestedMovement,
            actualMovement,
            velocityAfterMove,
            gravityDirection
        );
        if (entitySupportCollision) {
            velocityAfterMove = PlasticEntityPhysics.removeIntoSupportVelocity(velocityAfterMove, gravityDirection);
            this.handleEntityImpact(
                gravityDirection,
                entitySupportAfterMove,
                requestedMovement,
                actualMovement,
                hadBlockSupportBeforeMove,
                hadEntitySupportBeforeMove
            );
        }
        this.handleNewCollisionContacts(requestedMovement, actualMovement);
        this.handleSweptCauldronImpact(positionBeforeMove, actualMovement);
        if (this.isRemoved()) return;
        PlasticFluidPhysics.FluidContact postMoveFluid = PlasticFluidPhysics.sample(this);
        boolean onSlidingRailAfterMove = this.slidingRailState.isOnSlidingRail(this);
        double horizontalDrag = postMoveFluid.isPresent()
            ? FLUID_HORIZONTAL_DRAG
            : onSlidingRail || onSlidingRailAfterMove ? 1.0D : AIR_DRAG;
        double verticalDrag = postMoveFluid.isPresent() ? FLUID_VERTICAL_DRAG : AIR_DRAG;
        this.setDeltaMovement(new Vec3(
            velocityAfterMove.x * horizontalDrag,
            velocityAfterMove.y * verticalDrag,
            velocityAfterMove.z * horizontalDrag
        ));
        if (!onSlidingRailAfterMove) {
            this.applySurfaceFriction(gravityDirection);
        }

        Direction postMoveGravityDirection = this.isNoGravity() || AccelerateManager.isControlledByRing(this)
            ? null
            : PlasticEntityPhysics.directionOrNull(
                GravityManager.getNetGravityVectorForFallingBlock(this)
                    .add(0.0D, this.getFluidBuoyancyAcceleration(postMoveFluid,
                        GravityManager.getNetGravityVectorForFallingBlock(this)), 0.0D)
            );
        if (postMoveGravityDirection != gravityDirection) {
            gravityDirection = postMoveGravityDirection;
            this.updateEffectiveGravityDirection(gravityDirection);
            // 移动期间被忽略的方向不可能存在已追踪的支撑边沿。
            hadBlockContactBeforeMove = false;
        }
        Entity postMoveSupport = gravityDirection == null
            ? null
            : this.cachedFindSupport(gravityDirection);
        boolean touchingSupport = postMoveSupport != null
            && PlasticEntityPhysics.hasImmediateEntityContact(this, postMoveSupport, gravityDirection);
        if (touchingSupport && gravityDirection == Direction.DOWN && postMoveSupport instanceof Player player
            && this.getDeltaMovement().y <= PlasticEntityPhysics.FACE_EPSILON) {
            this.observeHeadCarry(player, this);
        }
        this.updateLandingState(
            gravityDirection,
            requestedMovement,
            actualMovement,
            touchingSupport,
            hadBlockContactBeforeMove
        );
        if (this.isRemoved()) {
            return;
        }
        this.supportObservation = postMoveSupport == null
            ? null
            : PlasticEntityPhysics.SupportObservation.capture(postMoveSupport);
        this.supportDirection = postMoveSupport == null ? null : gravityDirection;

        if (accelerationChangedMovement) {
            this.needsSync = true;
            this.syncVelocity = true;
        }

        Direction pushGravityDirection = gravityDirection == null ? Direction.DOWN : gravityDirection;
        if (PlasticEntityPhysics.tangentialMovement(requestedMovement, pushGravityDirection).lengthSqr()
            > PlasticEntityPhysics.FACE_EPSILON * PlasticEntityPhysics.FACE_EPSILON) {
            this.sideEntityPushInProgress = true;
            try {
                PlasticEntityPhysics.pushSideEntities(
                    this,
                    gravityDirection,
                    this.supportObservation == null ? null : this.supportObservation.entityId()
                );
            } finally {
                this.sideEntityPushInProgress = false;
            }
        }
        // 原版 ServerEntity 对 syncVelocity 无条件每刻广播一次运动包。重力每刻给 y 加 -0.04 又被
        // move() 裁回 0，令 actualMovement 与 requestedMovement 对任何静止实体永远不等，若照此
        // 置位会持续每刻广播。改为仅当广播用速度实质变化、或流体接触状态翻转时才广播。
        boolean fluidContactChanged = postMoveFluid.isPresent() != this.lastFluidContact;
        this.lastFluidContact = postMoveFluid.isPresent();
        Vec3 broadcastMovement = this.getDeltaMovement();
        if (fluidContactChanged
            || broadcastMovement.distanceToSqr(this.lastBroadcastDeltaMovement)
                > PlasticEntityPhysics.FACE_EPSILON * PlasticEntityPhysics.FACE_EPSILON) {
            this.lastBroadcastDeltaMovement = broadcastMovement;
            this.needsSync = true;
            this.syncVelocity = true;
        }
        this.refreshObserverContacts();
        this.checkBelowWorld();
        this.evaluateRestEntry(
            gravityDirection,
            postMoveFluid,
            onSlidingRail || onSlidingRailAfterMove,
            accelerationRequestedMovement
        );
    }

    /**
     * 休眠期间跳过整条支撑、移动与碰撞流水线，只推进插值与边沿状态记账。
     *
     * <p>返回 {@code true} 表示错峰复核判定必须唤醒，本刻继续按完整流水线执行。</p>
     */
    private boolean tickWhileResting() {
        if (this.restState.shouldAudit(this.level().getGameTime(), this.getId())
            && this.restState.auditRequiresWake(this)) {
            this.plasticraft$wakeFromRest();
            return true;
        }
        this.xo = this.getX();
        this.yo = this.getY();
        this.zo = this.getZ();
        this.xRotO = this.getXRot();
        this.yRotO = this.getYRot();
        this.previousImpactContactMask = this.impactContactMask;
        this.impactContactMask = 0;
        if (this.time < Integer.MAX_VALUE) {
            this.time++;
        }
        return false;
    }

    /**
     * 只有「完全静止 + 纯方块支撑 + 无任何外力来源」的实体才允许休眠。
     *
     * <p>实体支撑链（{@link #supportObservation} 非空）与胶合组件保持清醒，因为 {@code carriedMovement}
     * 和组件领导者位移都依赖逐刻观察，休眠会破坏其语义。加速请求需连续为零若干刻，避免加速环边界
     * 抖动时反复进出休眠。</p>
     */
    private void evaluateRestEntry(
        Direction gravityDirection,
        PlasticFluidPhysics.FluidContact fluidContact,
        boolean onSlidingRail,
        Vec3 accelerationRequestedMovement
    ) {
        boolean calm = accelerationRequestedMovement.lengthSqr()
            <= PlasticEntityPhysics.FACE_EPSILON * PlasticEntityPhysics.FACE_EPSILON;
        if (!this.restState.updateCalmStreak(calm)
            || this.isRemoved()
            || gravityDirection == null
            || this.supportObservation != null
            || this.entityData.get(HEAD_CARRIER) != 0
            || this.observerContactsDirty
            || fluidContact.isPresent()
            || onSlidingRail
            || this.isHammerDeflected()
            || this.hammerReturnAt >= 0L
            || EntityBondManager.hasBonds(this)
            || PlasticPistonOccupancy.isMoving(this)) {
            return;
        }
        Vec3 velocity = this.getDeltaMovement();
        if (Math.abs(velocity.x) >= PlasticEntityPhysics.FACE_EPSILON
            || Math.abs(velocity.y) >= PlasticEntityPhysics.FACE_EPSILON
            || Math.abs(velocity.z) >= PlasticEntityPhysics.FACE_EPSILON
            || !this.cachedHasBlockSupport(gravityDirection)) {
            return;
        }
        // 休眠期间速度不再被重力与阻力刷新，这里归零以免残留量在唤醒后被当成真实冲量。
        this.setDeltaMovement(Vec3.ZERO);
        this.restState.enter(this, gravityDirection);
    }

    /** 休眠中的实体跳过物理流水线，托盘光源等只依赖位置与朝向的派生状态可以一并省掉刷新。 */
    public final boolean plasticraft$isResting() {
        return this.restState.isResting();
    }

    /**
     * 退出休眠并恢复到「与从未休眠完全一致」的起点：清空支撑观察、强制重算观察者接触、
     * 作废按刻记忆化的支撑缓存（唤醒原因往往正是世界发生了变化）。
     */
    public final void plasticraft$wakeFromRest() {
        if (!this.restState.isResting()) return;
        this.restState.exit(this);
        this.supportObservation = null;
        this.supportDirection = null;
        this.observerContactsDirty = true;
        this.supportCacheGameTime = Long.MIN_VALUE;
    }

    private void refreshObserverContacts() {
        if (this.level().isClientSide() || this.isRemoved() || !this.observerContactsDirty) return;
        PlasticObserverContact.ScanResult scan = PlasticObserverContact.scan(this);
        if (this.silentObserverContactHydration) {
            this.observerContacts = scan.contacts();
            if (!scan.complete()) return;
            this.silentObserverContactHydration = false;
            this.observerContactsDirty = false;
            return;
        }
        if (!scan.complete()) return;
        this.observerContacts = PlasticObserverContact.emitTransitions(
            this.level(),
            this.observerContacts,
            scan.contacts()
        );
        this.observerContactsDirty = false;
    }

    /** 从件没有独立重力，复用整组下落裁剪时查到的实体，静止的玩家也能托住整组。 */
    public final void plasticraft$observeFollowerSupport(AbstractPlasticEntity follower, List<Entity> obstacles) {
        if (!this.processingMovement || this.effectiveGravityDirection != Direction.DOWN || this.entityData.get(HEAD_CARRIER) != 0) {
            return;
        }
        for (Entity obstacle : obstacles) {
            if (obstacle instanceof Player player && PlasticEntityPhysics.hasImmediateEntityContact(follower, player, Direction.DOWN)
                && !this.carrierStandsOnBondedComponent(player, player.getBoundingBox())) {
                this.observeHeadCarry(player, follower);
                return;
            }
        }
    }

    // 只在真实接触时记录支撑面偏移，斜面、凹面和实体外框的最低点可以相差很远。
    final void observeHeadCarry(Player player, AbstractPlasticEntity contact) {
        if (this.entityData.get(HEAD_CARRIER) == player.getId() || this.isNoGravity()) {
            return;
        }
        this.clearHeadCarry();
        this.entityData.set(HEAD_OFFSET, new Vector3f(
            (float) (this.getX() - player.getX()),
            (float) (this.getY() - player.getBoundingBox().maxY),
            (float) (this.getZ() - player.getZ())
        ));
        this.entityData.set(HEAD_FOLLOWER, contact == this ? 0 : contact.getId());
        this.entityData.set(HEAD_CARRIER, player.getId());
        if (!EntityBondManager.hasBonds(this) && this.getOrientation().attachmentFace() == Direction.DOWN
            && PlasticCauldrons.isCauldron(this)) {
            CauldronCover.attach(player, this.getId());
        }
    }

    // 胶合组只有主件受重力和客户端预测驱动，脱离高度取实际顶在头上的那一件。
    private AbstractPlasticEntity headRoot() {
        return EntityBondManager.isFollower(this)
            && EntityBondManager.resolveLeader(this.level(), this) instanceof AbstractPlasticEntity leader ? leader : this;
    }

    final double headContactY() {
        return this.getY() - this.entityData.get(HEAD_OFFSET).y();
    }

    private @Nullable AABB headLoadBounds() {
        int id = this.entityData.get(HEAD_FOLLOWER);
        Entity contact = id == 0 ? this : this.level().getEntity(id);
        if (contact == null || (contact != this && !EntityBondManager.areInSameComponent(this, contact))) {
            return null;
        }
        return contact.getBoundingBox();
    }

    private boolean belowHeadLoad(double headY) {
        return this.belowHeadLoad(headY, this.headLoadBounds());
    }

    private boolean belowHeadLoad(double headY, @Nullable AABB bounds) {
        return bounds == null || headY < bounds.minY - PlasticEntityPhysics.FACE_EPSILON
            && this.headContactY() - headY > PlasticEntityPhysics.HEAD_CARRY_GAP + PlasticEntityPhysics.FACE_EPSILON;
    }

    private static boolean overlapsHorizontally(AABB player, AABB load) {
        return player.minX < load.maxX && player.maxX > load.minX && player.minZ < load.maxZ && player.maxZ > load.minZ;
    }

    /** 起身会直接改变碰撞箱高度，必须先抬起头顶制品，顶到天花板时保留原姿态。 */
    public static Pose liftForPose(Player player, Pose pose) {
        double height = player.getDimensions(pose).height();
        if (height <= player.getBbHeight()) {
            return pose;
        }
        AABB box = player.getBoundingBox();
        double newTop = player.getY() + height;
        for (Entity entity : player.level().getEntities(player, box.expandTowards(0, height - player.getBbHeight(), 0))) {
            if (entity instanceof AbstractPlasticEntity plastic && plastic.carriesOnHead(player, box)) {
                AbstractPlasticEntity root = plastic.headRoot();
                double rise = newTop - root.headContactY();
                if (rise > 0 && !root.moveForPose(player, rise)) {
                    return player.getPose();
                }
            }
        }
        return pose;
    }

    final boolean moveForPose(Player player, double dy) {
        if (Math.abs(dy) < PlasticEntityPhysics.FACE_EPSILON) {
            return true;
        }
        Vec3 movement = new Vec3(0, dy, 0);
        var plan = PlasticPushChain.create(this, player, movement);
        if (plan == null) {
            return false;
        }
        plan.move(this, player);
        Vec3 actual = EntityBondManager.hasBonds(this)
            ? this.moveBondedComponentWithCarrier(player, movement)
            : this.moveWithCarrierDisplacement(player, movement);
        this.supportObservation = null;
        return Math.abs(actual.y - dy) < PlasticEntityPhysics.FACE_EPSILON;
    }

    final boolean carriesOnHead(Entity carrier, AABB box) {
        if (!(carrier instanceof Player)) {
            return false;
        }
        if (this.isNoGravity()) {
            AbstractPlasticEntity root = this.headRoot();
            return root != this && !root.isNoGravity() && root.entityData.get(HEAD_FOLLOWER) == this.getId()
                && root.carriesOnHead(carrier, box);
        }
        if (this.clientHeadReleased || this.entityData.get(HEAD_CARRIER) != carrier.getId()
            || !carrier.isAlive() || carrier.isSpectator()) {
            return false;
        }
        Vector3fc offset = this.entityData.get(HEAD_OFFSET);
        return Math.abs(this.getX() - (box.minX + box.maxX) * 0.5 - offset.x()) < PlasticEntityPhysics.FACE_EPSILON
            && Math.abs(this.getZ() - (box.minZ + box.maxZ) * 0.5 - offset.z()) < PlasticEntityPhysics.FACE_EPSILON
            && !this.belowHeadLoad(box.maxY)
            && box.maxY + offset.y() <= this.getY() + PlasticEntityPhysics.FACE_EPSILON;
    }

    private void releaseHeadCarryIfSeparated(@Nullable Direction gravity) {
        int id = this.entityData.get(HEAD_CARRIER);
        if (id == 0) {
            return;
        }
        Entity player = this.level().getEntity(id);
        if (gravity == Direction.DOWN && player != null && this.carriesOnHead(player, player.getBoundingBox())) {
            return;
        }
        this.clearHeadCarry();
    }

    private void clearHeadCarry() {
        int id = this.entityData.get(HEAD_CARRIER);
        if (id == 0 || this.level().isClientSide()) {
            return;
        }
        if (this.level().getEntity(id) instanceof Player player) {
            CauldronCover.detach(player, this.getId());
        }
        this.entityData.set(HEAD_CARRIER, 0);
        this.entityData.set(HEAD_FOLLOWER, 0);
        this.headTravel = Vec3.ZERO;
        this.clearHeadMovement = null;
    }

    private void startClientHeadCarry(Player player) {
        Vector3fc offset = this.entityData.get(HEAD_OFFSET);
        double height = player.getBoundingBox().maxY - player.getY() + offset.y();
        double y = player.getY() + height;
        // 确认可能晚到数刻，只重放本地玩家最后一步下降，不能把多刻缓降的累计落差当成一次俯冲。
        if (player.isLocalPlayer() && this.clientServerPositionInitialized && player.yo > player.getY() && this.clientServerY > y) {
            double startY = Math.min(player.yo + height, this.clientServerY);
            AABB bounds = this.headLoadBounds();
            AABB box = player.getBoundingBox().move(
                this.getX() - this.clientServerX, this.getY() - startY, this.getZ() - this.clientServerZ
            );
            if (bounds != null && this.belowHeadLoad(box.maxY, bounds)) {
                this.clientHeadReleased = !overlapsHorizontally(box, bounds);
                return;
            }
            y = this.clientFallTo(startY, y);
        }
        this.yOld = player.yOld + height;
        this.yo = player.yo + height;
        this.alignClientHeadLoad(player, offset, y);
    }

    // 普通位置包会滞后数刻，托举期间按承载者和首次接触偏移绘制，下降独立积分。
    final void tickClientHeadCarry() {
        int id = this.entityData.get(HEAD_CARRIER);
        if (id == 0 || this.clientHeadReleased || this.isNoGravity()
            || !(this.level().getEntity(id) instanceof Player player) || !player.isAlive() || player.isSpectator()) {
            this.clientHeadFallSpeed = 0;
            this.tickClientSnapshot();
            return;
        }
        Vector3fc offset = this.entityData.get(HEAD_OFFSET);
        AABB playerBox = player.getBoundingBox();
        double contactY = playerBox.maxY + offset.y();
        boolean covered = player.hasPose(Pose.SWIMMING) && CauldronCover.hidesPlayer(player, this.getId());
        AABB bounds = this.headLoadBounds();
        if (!covered && this.belowHeadLoad(playerBox.maxY, bounds)) {
            // 远端玩家插值不经过移动碰撞。仅在本刻从制品下方飞出时锁定脱离，避免误判初次同步的落差。
            if (bounds != null && !overlapsHorizontally(playerBox, bounds)) {
                AABB previous = playerBox.move(player.xo - player.getX(), 0, player.zo - player.getZ());
                this.clientHeadReleased = overlapsHorizontally(previous, bounds);
            }
            this.clientHeadFallSpeed = 0;
            this.tickClientSnapshot();
            return;
        }
        // 本地先趴下、服务端稍后确认隐身。等待期间锅沿也不能穿进脚下的地面。
        double floorY = this.getY() + (player.getY() - this.getBoundingBox().minY);
        if (covered) {
            this.clientHeadFallSpeed = 0;
            this.alignClientHeadLoad(player, offset, floorY);
            return;
        }
        double supportY = player.onGround() ? Math.max(floorY, contactY) : contactY;
        this.alignClientHeadLoad(player, offset, this.clientFallTo(this.getY(), supportY));
    }

    private double clientFallTo(double startY, double supportY) {
        double y = Math.max(supportY, startY + this.clientHeadFallSpeed - this.getGravity());
        this.clientHeadFallSpeed = y > supportY ? (y - startY) * AIR_DRAG : 0;
        return y;
    }

    private void alignClientHeadLoad(Player player, Vector3fc offset, double y) {
        // 实体渲染读 xOld，透明外壳和选取读 xo。两条路径都使用玩家本刻的起点，竖直方向保留制品自己的落差。
        this.xOld = player.xOld + offset.x();
        this.zOld = player.zOld + offset.z();
        this.xo = player.xo + offset.x();
        this.zo = player.zo + offset.z();
        this.setPos(player.getX() + offset.x(), y, player.getZ() + offset.z());
        EntityBondManager.alignClientHeadLoad(this);
        this.clientCarrierPrediction.clear();
        this.clientPendingServerMovement = Vec3.ZERO;
        this.clientSnapshotPending = false;
        this.clientSnapshotSteps = 0;
        this.clientSnapshotHardCorrection = false;
    }

    private void refreshClientSupportObservation() {
        Direction gravityDirection = null;
        if (EntityBondManager.isFollower(this)) {
            gravityDirection = this.currentPushGravityDirection();
        } else if (!this.isNoGravity() && !AccelerateManager.isControlledByRing(this)) {
            Vec3 gravity = GravityManager.getNetGravityVectorForFallingBlock(this);
            PlasticFluidPhysics.FluidContact fluidContact = PlasticFluidPhysics.sample(this);
            double buoyancy = this.isBuoyantInFluids()
                ? this.getFluidBuoyancyAcceleration(fluidContact, gravity)
                : 0.0D;
            gravityDirection = PlasticEntityPhysics.directionOrNull(gravity.add(0.0D, buoyancy, 0.0D));
        }
        Entity support = gravityDirection == null
            ? null
            : this.cachedFindSupport(gravityDirection);
        this.supportObservation = support == null
            ? null
            : PlasticEntityPhysics.SupportObservation.capture(support);
        this.supportDirection = support == null ? null : gravityDirection;
    }

    private void applySurfaceFriction(Direction gravityDirection) {
        if (gravityDirection == null) return;
        AbstractPlasticEntity frictionMember = this.findSurfaceFrictionMember(gravityDirection);
        if (frictionMember == null) return;
        BlockPos supportPos = PlasticEntityPhysics.landingPosition(
            frictionMember,
            gravityDirection
        ).relative(gravityDirection);
        BlockState supportState = this.level().getBlockState(supportPos);
        float friction = supportState.getFriction(this.level(), supportPos, frictionMember);
        double retention;
        if (friction >= 0.9F) {
            retention = 0.96D;
        } else if (friction >= 0.75F) {
            retention = 0.45D;
        } else {
            retention = 0.08D;
        }

        Vec3 velocity = this.getDeltaMovement();
        Vec3 normal = Vec3.atLowerCornerOf(gravityDirection.getUnitVec3i());
        double normalVelocity = velocity.dot(normal);
        Vec3 tangential = velocity.subtract(normal.scale(normalVelocity)).scale(retention);
        if (tangential.lengthSqr() < 1.0E-5D) tangential = Vec3.ZERO;
        this.setDeltaMovement(tangential.add(normal.scale(normalVelocity)));
    }

    private AbstractPlasticEntity findSurfaceFrictionMember(Direction gravityDirection) {
        if (this.cachedHasBlockSupport(gravityDirection)) return this;
        if (!EntityBondManager.hasBonds(this) || EntityBondManager.isFollower(this)) return null;
        for (Entity member : EntityBondManager.component(this.level(), this)) {
            if (!(member instanceof AbstractPlasticEntity plastic) || plastic == this) continue;
            EntityBondState bonds = EntityBondManager.get(plastic);
            if (bonds == null || !bonds.leaderUuid().equals(this.getUUID())) continue;
            Direction memberGravityDirection = plastic.plasticraft$currentPushGravityDirection();
            if (memberGravityDirection != gravityDirection) continue;
            Vec3 expectedPosition = this.position().add(bonds.offsetFromLeader());
            AABB expectedBounds = plastic.getBoundingBox().move(expectedPosition.subtract(plastic.position()));
            if (PlasticEntityPhysics.hasBlockSupport(plastic, expectedBounds, gravityDirection)) return plastic;
        }
        return null;
    }

    protected final boolean isOnSlidingRail() {
        return this.slidingRailState.isOnSlidingRail(this);
    }

    private void updateLandingState(
        Direction gravityDirection,
        Vec3 requestedMovement,
        Vec3 actualMovement,
        boolean hasEntitySupport,
        boolean hadBlockContactBeforeMove
    ) {
        if (gravityDirection == null) {
            this.directionalFallDistance = 0.0F;
            this.blockContactMask = 0;
            return;
        }

        Vec3 normal = Vec3.atLowerCornerOf(gravityDirection.getUnitVec3i());
        double fallStep = actualMovement.dot(normal);
        if (fallStep > 0.0D) {
            this.directionalFallDistance += (float) fallStep;
            if (!hadBlockContactBeforeMove) {
                this.impactTrackingArmed = true;
            }
        }

        int directionMask = PlasticEntityPhysics.directionMask(gravityDirection);
        // 宽支撑探针只用于移动稳定性；落砧必须等到实际接触，不能吞掉短于探针深度的下落。
        boolean blockContact = PlasticEntityPhysics.hasImmediateBlockContact(this, gravityDirection);
        boolean gainedBlockContact = blockContact && !hadBlockContactBeforeMove;
        boolean newImpact = blockContact
            && (this.blockContactMask & directionMask) == 0
            && this.impactTrackingArmed
            && (gainedBlockContact
                || PlasticEntityPhysics.collidedAlongGravity(requestedMovement, actualMovement, gravityDirection));
        if (newImpact) {
            this.playImpactSound(gravityDirection, requestedMovement.length());
            this.postLandingEvent(gravityDirection);
            this.directionalFallDistance = 0.0F;
            this.impactTrackingArmed = false;
        } else if (hasEntitySupport) {
            this.directionalFallDistance = 0.0F;
            this.impactTrackingArmed = false;
        } else if (!blockContact && fallStep < -PlasticEntityPhysics.FACE_EPSILON) {
            this.directionalFallDistance = 0.0F;
            this.impactTrackingArmed = false;
        }
        this.blockContactMask = blockContact ? directionMask : 0;
    }

    /** 在通用落地状态清除下落边沿前处理新遇到的实体支撑。 */
    private void handleEntityImpact(
        Direction gravityDirection,
        Entity support,
        Vec3 requestedMovement,
        Vec3 actualMovement,
        boolean hadBlockSupportBeforeMove,
        boolean hadEntitySupportBeforeMove
    ) {
        if (gravityDirection == null
            || support == null
            || hadBlockSupportBeforeMove
            || hadEntitySupportBeforeMove
            || this.cachedHasBlockSupport(gravityDirection)
            || !PlasticEntityPhysics.collidedAlongGravity(requestedMovement, actualMovement, gravityDirection)) {
            return;
        }

        Vec3 normal = Vec3.atLowerCornerOf(gravityDirection.getUnitVec3i());
        double fallStep = actualMovement.dot(normal);
        float impactDistance = this.directionalFallDistance + (float) Math.max(0.0D, fallStep);
        if (impactDistance <= PlasticEntityPhysics.FACE_EPSILON
            || (!this.impactTrackingArmed && fallStep <= PlasticEntityPhysics.FACE_EPSILON)) {
            return;
        }

        this.directionalFallDistance = 0.0F;
        this.impactTrackingArmed = false;
    }

    /** 有效重力面首次与另一实体碰撞时调用一次。 */
    protected void onEntityImpact(Entity support, Direction impactDirection, float fallDistance) {
        PlasticCauldron pot = PlasticCauldrons.of(support);
        if (pot != null) {
            pot.processAnvilImpact(this, impactDirection);
        }
    }

    private void tickPistonMovement(PlasticPistonOccupancy.MotionTarget target) {
        Vec3 targetPosition = target.position();
        Vec3 start = this.position();
        AABB startBox = this.getBoundingBox();
        Vec3 movement = targetPosition.subtract(start);
        this.xOld = this.xo = start.x;
        this.yOld = this.yo = start.y;
        this.zOld = this.zo = start.z;
        this.setPos(targetPosition);
        PlasticEntityGridSnapping.applyAtRest(this);
        if (movement.lengthSqr() > PlasticEntityPhysics.FACE_EPSILON * PlasticEntityPhysics.FACE_EPSILON) {
            this.displaceEntitiesFromPistonOccupancy(startBox, movement);
        }
        this.setDeltaMovement(target.velocity());
        this.supportObservation = null;
        this.supportDirection = null;
        this.blockContactMask = 0;
        this.previousImpactContactMask = 0;
        this.impactContactMask = 0;
        this.needsSync = true;
        this.syncVelocity = true;
        this.firstTick = false;
        if (this.time < Integer.MAX_VALUE) this.time++;
    }

    /** 占位跟随用 setPos 传送，站在顶上或被叠进碰撞里的实体不会走 Entity.move，需要按同一位移推开。 */
    private void displaceEntitiesFromPistonOccupancy(AABB startBox, Vec3 movement) {
        AABB query = startBox.minmax(this.getBoundingBox()).inflate(PlasticEntityPhysics.SUPPORT_PROBE_DEPTH);
        for (Entity entity : this.level().getEntities(this, query, this::canDisplaceFromPistonOccupancy)) {
            AABB box = entity.getBoundingBox();
            boolean standingOn = box.minY >= startBox.maxY - PlasticEntityPhysics.SUPPORT_PROBE_DEPTH
                && box.minY <= startBox.maxY + PlasticEntityPhysics.SUPPORT_PROBE_DEPTH
                && box.intersects(startBox.inflate(PlasticEntityPhysics.SUPPORT_PROBE_DEPTH));
            if (standingOn || box.intersects(this.getBoundingBox())) {
                entity.move(MoverType.PISTON, movement);
            }
        }
    }

    private boolean canDisplaceFromPistonOccupancy(Entity entity) {
        if (!entity.isAlive() || entity.isSpectator() || entity.isPassenger()) return false;
        if (entity.getPistonPushReaction() == PushReaction.IGNORE_ENTITY) {
            return false;
        }
        if (entity instanceof AbstractPlasticEntity plastic && PlasticPistonOccupancy.isMoving(plastic)) {
            return false;
        }
        return EntitySelector.NO_SPECTATORS.test(entity);
    }

    private void handleNewCollisionContacts(Vec3 requested, Vec3 actual) {
        int contacts = PlasticEntityPhysics.clippedDirectionMask(requested, actual, 0.04D);
        int newContacts = contacts & ~this.previousImpactContactMask & ~this.impactContactMask;
        this.impactContactMask |= contacts;
        if (newContacts == 0) return;
        for (Direction direction : Direction.values()) {
            if ((newContacts & PlasticEntityPhysics.directionMask(direction)) == 0) continue;
            this.playImpactSound(direction, Math.abs(requested.get(direction.getAxis())));
            if (direction == this.getOrientation().attachmentFace().getOpposite() && !PlasticCauldrons.isCauldron(this)) {
                for (PlasticCauldron pot : HardenedResinCauldronSupport.findImpactTargets(this, direction)) {
                    if (!EntityBondManager.areInSameComponent(this, pot.plasticraft$cauldronEntity())) {
                        pot.processAnvilImpact(this, direction);
                    }
                }
            }
            if (this.cachedHasBlockSupport(direction)) {
                continue;
            }
            Entity contact = this.cachedFindSupport(direction);
            if (contact != null && !PlasticCauldrons.isCauldron(contact)) {
                this.onEntityImpact(contact, direction, (float) Math.abs(requested.get(direction.getAxis())));
            }
        }
    }

    /** 真实凹形碰撞允许砧底进入锅口，因此配方碰撞单独按两个功能平面的穿越判断。 */
    private void handleSweptCauldronImpact(Vec3 startPosition, Vec3 movement) {
        PlasticCauldron self = PlasticCauldrons.of(this);
        Direction opening = this.getOrientation().attachmentFace();
        Direction face = self == null ? opening.getOpposite() : opening;
        if (movement.get(face.getAxis()) * face.getAxisDirection().getStep() <= PlasticEntityPhysics.FACE_EPSILON) {
            return;
        }
        Vec3 endPosition = startPosition.add(movement);
        AABB sweptBounds = this.plasticraft$getCollisionBox().bounds()
            .move(startPosition.subtract(this.position()))
            .expandTowards(movement)
            .inflate(PlasticEntityPhysics.FACE_EPSILON);
        if (self != null) {
            for (AbstractPlasticEntity anvil : this.level().getEntitiesOfClass(
                AbstractPlasticEntity.class,
                sweptBounds,
                candidate -> candidate != this && candidate.isAlive() && !EntityBondManager.areInSameComponent(this, candidate)
            )) {
                self.processSweptAnvilImpact(
                    anvil,
                    anvil.position(),
                    anvil.position(),
                    startPosition,
                    endPosition
                );
            }
            return;
        }
        for (PlasticCauldron pot : HardenedResinCauldronSupport.findCauldrons(this.level(), sweptBounds)) {
            if (EntityBondManager.areInSameComponent(this, pot.plasticraft$cauldronEntity())) {
                continue;
            }
            pot.processSweptAnvilImpact(
                this,
                startPosition,
                endPosition,
                pot.position(),
                pot.position()
            );
        }
    }

    protected void playImpactSound(Direction direction, double speed) {
        if (this.level().isClientSide() || this.isSilent()) return;
        if (this.impactSoundTick != this.tickCount) {
            this.impactSoundTick = this.tickCount;
            this.impactSoundMask = 0;
        }
        int directionMask = PlasticEntityPhysics.directionMask(direction);
        if ((this.impactSoundMask & directionMask) != 0) return;
        this.impactSoundMask |= directionMask;
        float volume = (float) Math.min(0.9D, 0.48D + speed * 0.12D);
        float pitch = 0.96F + this.random.nextFloat() * 0.12F;
        this.impactSound().ifPresent(sound ->
            this.level().playSound(null, this.blockPosition(), sound, SoundSource.BLOCKS,
                volume, pitch));
    }

    protected Optional<Holder<SoundEvent>> impactSound() {
        return SoundEvents.BONE_BLOCK.placeSound();
    }

    /**
     * 在不改变共用移动和落地生命周期的前提下，为材料变体提供碰撞后速度钩子。
     * 默认实现有意与原始可移动砧行为完全一致。
     */
    protected Vec3 resolveCollisionVelocity(
        Vec3 requestedMovement,
        Vec3 actualMovement,
        Vec3 velocityAfterMove,
        Direction gravityDirection
    ) {
        return velocityAfterMove;
    }

    private void updateEffectiveGravityDirection(Direction gravityDirection) {
        if (this.effectiveGravityDirection != gravityDirection) {
            this.directionalFallDistance = 0.0F;
            this.blockContactMask = 0;
            this.impactTrackingArmed = false;
        }
        this.effectiveGravityDirection = gravityDirection;
    }

    private void initializeExistingBlockContact(Direction gravityDirection) {
        if (gravityDirection != null
            && this.blockContactMask == 0
            && this.directionalFallDistance <= PlasticEntityPhysics.FACE_EPSILON
            && PlasticEntityPhysics.hasImmediateBlockContact(this, gravityDirection)) {
            this.blockContactMask = PlasticEntityPhysics.directionMask(gravityDirection);
        }
    }

    private void postLandingEvent(Direction gravityDirection) {
        if (this.level().isClientSide() || !this.triggersAnvilCraftLandingEvents(gravityDirection)) return;
        List<BlockPos> landingPositions = PlasticEntityPhysics.landingPositions(this, gravityDirection);
        if (landingPositions.isEmpty()) {
            return;
        }
        BlockPos centerPos = landingPositions.getFirst();
        float fallDistance = this.directionalFallDistance;
        this.handleLandingOnce(centerPos, fallDistance);
        boolean anvilDamage = false;
        for (BlockPos landingPos : landingPositions) {
            // 逐格配方可能直接销毁制品，剩余格不能再拿已移除的实体当落砧来源。
            if (this.isRemoved()) break;
            AnvilEvent.OnLand event = new AnvilEvent.OnLand(
                (ServerLevel) this.level(),
                this.level().getBlockState(landingPos).is(BlockTags.CAULDRONS) ? landingPos.above() : landingPos,
                this,
                fallDistance
            );
            if (!this.handleAdditionalAnvilCraftLanding(event)) {
                NeoForge.EVENT_BUS.post(event);
            }
            anvilDamage |= event.isAnvilDamage();
        }
        if (anvilDamage) {
            this.handleAnvilCraftLandingDamage(centerPos);
        }
    }

    @Override
    public double anvilcraft$getFallDistance() {
        return this.directionalFallDistance;
    }

    @Override
    public boolean plasticraft$canMoveWithCarrier(Entity carrier, Vec3 requestedMovement) {
        if (this.carrierMoveInProgress) return false;
        return this.carrierTransfer(
            carrier,
            carrier.getBoundingBox(),
            requestedMovement
        ) != null;
    }

    @Override
    public void plasticraft$moveWithCarrier(Entity carrier, Vec3 actualMovement) {
        Vec3 checked = this.clearHeadMovement;
        this.clearHeadMovement = null;
        if (actualMovement.lengthSqr() <= PlasticEntityPhysics.FACE_EPSILON * PlasticEntityPhysics.FACE_EPSILON) {
            return;
        }

        AABB previousCarrierBox = carrier.getBoundingBox().move(actualMovement.scale(-1.0D));
        CarrierTransfer transfer = this.carrierTransfer(carrier, previousCarrierBox, actualMovement);
        if (transfer == null) {
            return;
        }
        AbstractPlasticEntity root = this.headRoot();
        boolean head = transfer.isCarried() && this.carriesOnHead(carrier, previousCarrierBox);
        if (head && root.belowHeadLoad(carrier.getBoundingBox().maxY)) {
            if (this.level().isClientSide()) {
                // 潜降脱离后立即回升时，旧同步数据不能把已飞离的制品拉回来。
                root.clientHeadReleased = true;
            } else {
                // 脱离只继承上一段实际水平行程，俯冲时的新方向不会继续牵引制品。
                if (root.headTravelTime >= this.level().getGameTime() - 1) {
                    root.setDeltaMovement(root.getDeltaMovement().add(root.headTravel.x, 0, root.headTravel.z));
                }
                root.clearHeadCarry();
            }
            return;
        }
        Vec3 transferredMovement = transfer.targetMovement();
        if (!transfer.isCarried()) {
            transferredMovement = PlasticWallSnapping.extendToNearbyBlock(this, transferredMovement);
        }

        if (transferredMovement.lengthSqr() <= PlasticEntityPhysics.FACE_EPSILON * PlasticEntityPhysics.FACE_EPSILON) {
            return;
        }
        // 仅复用本次预检放行的独立位移，实际 move 仍会处理沿途的方块和实体碰撞。
        if (checked == null || !head
            || checked.distanceToSqr(transferredMovement) > PlasticEntityPhysics.FACE_EPSILON * PlasticEntityPhysics.FACE_EPSILON) {
            PlasticPushChain.ClippedPlan clipped = PlasticPushChain.clip(this, carrier, transferredMovement);
            transferredMovement = clipped.movement();
            if (head && Math.abs(transferredMovement.x - actualMovement.x) + Math.abs(transferredMovement.z - actualMovement.z)
                > PlasticEntityPhysics.FACE_EPSILON) {
                // 平底制品被墙挡住，玩家仍能走开。客户端也需立刻停止跟随。
                root.clientHeadReleased = this.level().isClientSide();
                root.clearHeadCarry();
                head = false;
            }
            if (transferredMovement.lengthSqr() <= PlasticEntityPhysics.FACE_EPSILON * PlasticEntityPhysics.FACE_EPSILON) {
                return;
            }
            clipped.plan().move(this, carrier);
        }

        Vec3 moved = EntityBondManager.hasBonds(this)
            ? this.moveBondedComponentWithCarrier(carrier, transferredMovement)
            : this.moveWithCarrierDisplacement(carrier, transferredMovement);
        if (transfer.isCarried()) {
            if (head) {
                root.headTravel = moved;
                root.headTravelTime = this.level().getGameTime();
                for (Entity passenger : this.getPassengers()) {
                    this.positionRider(passenger);
                }
            }
            // 同时顶住接缝时，主件下一刻不能再按上次观测重复补偿同一段位移。
            var observation = PlasticEntityPhysics.SupportObservation.capture(carrier);
            this.supportObservation = root.supportObservation = observation;
            this.supportDirection = root.supportDirection = transfer.supportDirection();
            return;
        }
        Entity leader = root == this && EntityBondManager.hasBonds(this) ? EntityBondManager.resolveLeader(this.level(), this) : root;
        if (leader instanceof AbstractPlasticEntity plasticLeader) {
            plasticLeader.finishTransferredSidePush(carrier, moved);
        }
    }

    @Override
    public Vec3 plasticraft$clampCarrierMovement(Entity carrier, Vec3 requestedMovement) {
        this.clearHeadMovement = null;
        CarrierTransfer transfer = this.carrierTransfer(
            carrier,
            carrier.getBoundingBox(),
            requestedMovement
        );
        if (this.carrierMoveInProgress || transfer == null) {
            return requestedMovement;
        }
        boolean head = this.carriesOnHead(carrier, carrier.getBoundingBox());
        if (head) {
            if (this.headRoot().belowHeadLoad(carrier.getBoundingBox().maxY + requestedMovement.y)) {
                return requestedMovement;
            }
            if (this.clearHeadPath(carrier, transfer.targetMovement())) {
                this.clearHeadMovement = transfer.targetMovement();
                return requestedMovement;
            }
        }
        Vec3 allowedTargetMovement = PlasticPushChain.clip(
            this,
            carrier,
            transfer.targetMovement()
        ).movement();
        // 头伸进锅沿或椅腿之间时，墙体也限制水平移动。平底承载物被挡住时仍可从下方走出。
        boolean inside = head && carrier.getBoundingBox().maxY > this.getBoundingBox().minY + PlasticEntityPhysics.FACE_EPSILON;
        if (transfer.isCarried() && !(carrier instanceof AbstractPlasticEntity) && !inside) {
            return clampLivingHeadCarry(
                requestedMovement,
                transfer.targetMovement(),
                allowedTargetMovement,
                transfer.supportDirection()
            );
        }
        return transfer.clampCarrierMovement(requestedMovement, allowedTargetMovement);
    }

    // 空中通常只有玩家和头顶制品，直接扫掠凸体即可，碰到障碍再建立整条推挤链。
    private boolean clearHeadPath(Entity carrier, Vec3 movement) {
        if (EntityBondManager.hasBonds(this)) {
            return false;
        }
        var box = this.plasticraft$getCollisionBox();
        return box.hasConvexComponents()
            && box.collide(this, movement, this.level(), List.of(), other -> other != carrier)
                .distanceToSqr(movement) <= PlasticEntityPhysics.FACE_EPSILON * PlasticEntityPhysics.FACE_EPSILON;
    }

    private static Vec3 clampLivingHeadCarry(
        Vec3 carrierMovement,
        Vec3 requestedTargetMovement,
        Vec3 allowedTargetMovement,
        Direction supportDirection
    ) {
        Vec3 limited = PlasticEntityPhysics.clampCarrierMovement(
            carrierMovement,
            requestedTargetMovement,
            allowedTargetMovement
        );
        return PlasticEntityPhysics.tangentialMovement(carrierMovement, supportDirection)
            .add(limited.subtract(PlasticEntityPhysics.tangentialMovement(limited, supportDirection)));
    }

    public boolean plasticraft$isSupportedBy(Entity support) {
        return support != null && this.isCurrentSupport(support, support.getBoundingBox());
    }

    private Vec3 moveBondedComponentWithCarrier(Entity ignored, Vec3 movement) {
        Entity leader = EntityBondManager.resolveLeader(this.level(), this);
        if (leader == null || !leader.isAlive()) return Vec3.ZERO;
        Vec3 start = leader.position();
        EntityBondManager.runPreclippedComponentMovement(this, ignored, () -> {
            if (leader instanceof AbstractPlasticEntity plasticLeader) {
                plasticLeader.moveWithCarrierDisplacement(null, movement);
            } else {
                leader.move(MoverType.SELF, movement);
            }
        });
        Vec3 moved = leader.position().subtract(start);
        EntityBondManager.synchronizeComponent(leader);
        return moved;
    }

    private void finishTransferredSidePush(Entity carrier, Vec3 moved) {
        if (moved.lengthSqr() <= PlasticEntityPhysics.FACE_EPSILON * PlasticEntityPhysics.FACE_EPSILON) {
            return;
        }
        this.lastSidePushCarrierId = carrier.getUUID();
        this.lastSidePushCarrierGameTime = this.level().getGameTime();
        this.slidingRailState.reapplyPoweredDrive(this);
        this.needsSync = true;
        this.syncVelocity = true;
    }

    private CarrierTransfer carrierTransfer(Entity carrier, AABB carrierBox, Vec3 requestedMovement) {
        if (this.carriesOnHead(carrier, carrierBox)) {
            double gap = this.headRoot().headContactY() - carrierBox.maxY;
            return CarrierTransfer.carried(
                requestedMovement.with(Direction.Axis.Y, Math.max(0, requestedMovement.y - Math.max(0, gap))),
                Direction.DOWN
            );
        }
        if (!PlasticEntityPhysics.isWithinCarryDistance(requestedMovement)) {
            return null;
        }
        if (this.carrierStandsOnBondedComponent(carrier, carrierBox)) {
            return null;
        }
        Direction carrierSupportDirection = this.carrierSupportDirection(carrier, carrierBox);
        if (carrierSupportDirection != null
            && PlasticEntityPhysics.canMoveWithCarrier(
                this,
                carrier,
                carrierBox,
                carrierSupportDirection,
                requestedMovement
            )) {
            return CarrierTransfer.carried(
                PlasticEntityPhysics.carriedMovement(requestedMovement, carrierSupportDirection),
                carrierSupportDirection
            );
        }
        if (!this.transfersSidePushWithCarrier(carrier)) return null;
        Direction gravityDirection = this.currentPushGravityDirection();
        PlasticEntityContactResolver.PushContact sidePush = PlasticEntityPhysics.sidePushContact(
            this,
            carrier,
            carrierBox,
            gravityDirection,
            requestedMovement
        );
        return sidePush == null ? null : CarrierTransfer.pushed(sidePush);
    }

    private boolean carrierStandsOnBondedComponent(Entity carrier, AABB carrierBox) {
        if (!EntityBondManager.hasBonds(this)) return false;
        Entity leader = EntityBondManager.resolveLeader(this.level(), this);
        if (leader == null || !leader.isAlive()) return false;
        Direction gravityDirection = PlasticEntityPhysics.gravityDirection(carrier);
        for (Entity member : EntityBondManager.component(this.level(), leader)) {
            if (PlasticEntityPhysics.hasSurfaceSupport(
                carrier,
                carrierBox,
                member,
                gravityDirection
            )) {
                return true;
            }
        }
        return false;
    }

    private record CarrierTransfer(
        Vec3 targetMovement,
        Direction supportDirection,
        PlasticEntityContactResolver.PushContact sidePush
    ) {
        private static CarrierTransfer carried(Vec3 movement, Direction supportDirection) {
            return new CarrierTransfer(movement, supportDirection, null);
        }

        private static CarrierTransfer pushed(PlasticEntityContactResolver.PushContact sidePush) {
            return new CarrierTransfer(sidePush.targetMovement(), null, sidePush);
        }

        private boolean isCarried() {
            return this.supportDirection != null;
        }

        private Vec3 clampCarrierMovement(Vec3 carrierMovement, Vec3 allowedTargetMovement) {
            if (this.sidePush != null) {
                return this.sidePush.clampCarrierMovement(carrierMovement, allowedTargetMovement);
            }
            return PlasticEntityPhysics.clampCarrierMovement(
                carrierMovement,
                this.targetMovement,
                allowedTargetMovement
            );
        }
    }

    private boolean isCurrentSupport(Entity carrier, AABB carrierBox) {
        if (this.carriesOnHead(carrier, carrierBox)) {
            return true;
        }
        Direction observedDirection = this.supportDirection;
        return this.supportObservation != null
            && observedDirection != null
            && this.supportObservation.entityId().equals(carrier.getUUID())
            && PlasticEntityPhysics.hasImmediateEntityContact(
                this,
                this.getBoundingBox(),
                carrier,
                carrierBox,
                observedDirection
            );
    }

    private Direction carrierSupportDirection(Entity carrier, AABB carrierBox) {
        if (this.isCurrentSupport(carrier, carrierBox)) return this.supportDirection;
        if (carrier instanceof AbstractPlasticEntity) {
            Direction gravityDirection = this.currentPushGravityDirection();
            return PlasticEntityPhysics.hasImmediateEntityContact(
                this,
                this.getBoundingBox(),
                carrier,
                carrierBox,
                gravityDirection
            ) ? gravityDirection : null;
        }
        if (!EntityBondManager.isFollower(this)) return null;
        Direction gravityDirection = this.currentPushGravityDirection();
        return PlasticEntityPhysics.hasImmediateEntityContact(
            this,
            this.getBoundingBox(),
            carrier,
            carrierBox,
            gravityDirection
        )
            ? gravityDirection
            : null;
    }

    private Vec3 moveWithCarrierDisplacement(Entity ignoredCollision, Vec3 movement) {
        if (movement.lengthSqr() <= PlasticEntityPhysics.FACE_EPSILON * PlasticEntityPhysics.FACE_EPSILON) {
            return Vec3.ZERO;
        }
        Vec3 velocity = this.getDeltaMovement();
        Vec3 start = this.position();
        this.carrierMoveInProgress = true;
        try {
            // AnvilCraft 的碰撞事件会在 Entity.move 内读取增量位移。
            // 临时公开此位移，使其速度和命中位置保持为有限值。
            this.setDeltaMovement(movement);
            if (ignoredCollision == null) {
                this.move(MoverType.SELF, movement);
            } else {
                EntityBondManager.runPreclippedComponentMovement(
                    this,
                    ignoredCollision,
                    () -> this.move(MoverType.SELF, movement)
                );
            }
        } finally {
            this.setDeltaMovement(velocity);
            this.carrierMoveInProgress = false;
        }
        Vec3 actualMovement = this.position().subtract(start);
        PlasticEntityGridSnapping.applyAfterMove(this, movement, actualMovement);
        actualMovement = this.position().subtract(start);
        if (!this.level().isClientSide()
            && actualMovement.lengthSqr()
                > PlasticEntityPhysics.FACE_EPSILON * PlasticEntityPhysics.FACE_EPSILON) {
            this.observerContactsDirty = true;
            this.refreshObserverContacts();
        }
        if (this.level().isClientSide()
            && actualMovement.lengthSqr()
                > PlasticEntityPhysics.FACE_EPSILON * PlasticEntityPhysics.FACE_EPSILON) {
            long gameTime = this.level().getGameTime();
            if (this.clientCarrierMoveGameTime != gameTime) {
                this.clientCarrierMoveGameTime = gameTime;
                this.clientCarrierMoveStartX = start.x;
                this.clientCarrierMoveStartY = start.y;
                this.clientCarrierMoveStartZ = start.z;
            }
            if (this.entityData.get(HEAD_CARRIER) != 0) {
                return actualMovement;
            }
            boolean predictionWasEmpty = this.clientCarrierPrediction.isEmpty();
            this.clientCarrierPrediction.add(actualMovement);
            Vec3 predictedMovement = this.clientCarrierPrediction.pendingMovement();
            if (!Double.isFinite(predictedMovement.lengthSqr())
                || predictedMovement.lengthSqr() > CLIENT_MAX_PREDICTION_DISTANCE_SQR
                || this.clientCarrierPrediction.remainingTravel() > CLIENT_MAX_PREDICTION_TRAVEL) {
                this.clientCarrierPrediction.clear();
                this.clientLastPredictionConfirmationGameTime = Long.MIN_VALUE;
                if (this.clientServerPositionInitialized) {
                    this.clientSnapshotSteps = 1;
                    this.clientSnapshotPending = true;
                    this.clientSnapshotHardCorrection = true;
                }
                return actualMovement;
            }
            if (predictionWasEmpty) {
                this.clientLastPredictionConfirmationGameTime = this.level().getGameTime();
            }
        }
        return actualMovement;
    }

    @Override
    public void push(Entity entity) {
        // 相接的塑料实体静止时保持稳定。其主动位移由 PlasticPushChain 传播一次；
        // 原版相互冲量会在下一次连续推动前制造间隙。
        if (entity instanceof AbstractPlasticEntity) return;
        this.plasticraft$wakeFromRest();
        if (this.wasRecentlyMovedBySidePushCarrier(entity)) return;
        if (this.isCurrentSupport(entity, entity.getBoundingBox())) {
            return;
        }
        Direction gravityDirection = this.currentPushGravityDirection();
        if (PlasticEntityPhysics.isSupportCandidate(this, entity, gravityDirection)
            || !PlasticEntityPhysics.isSideContact(this, entity, gravityDirection)) return;
        // 玩家与其他受支撑实体的主动移动均由同一连续侧推接管，避免静止接触产生额外冲量。
        if (!this.sideEntityPushInProgress
            && this.transfersSidePushWithCarrier(entity)
            && PlasticEntityPhysics.isContinuousSidePushCarrier(this, entity, entity.getBoundingBox())) return;
        super.push(entity);
    }

    @Override
    public void setDeltaMovement(Vec3 deltaMovement) {
        // 爆炸击退、命令与外部模组都直接写速度，既不经过 push(Entity) 也不改变重力场、加速环、
        // 流体或方块支撑，因此错峰复核发现不了。休眠分支不读速度，这里是唯一的唤醒出口。
        if (deltaMovement.lengthSqr()
            > PlasticEntityPhysics.FACE_EPSILON * PlasticEntityPhysics.FACE_EPSILON) {
            this.plasticraft$wakeFromRest();
        }
        super.setDeltaMovement(deltaMovement);
    }

    private boolean wasRecentlyMovedBySidePushCarrier(Entity entity) {
        if (this.lastSidePushCarrierId == null || !this.lastSidePushCarrierId.equals(entity.getUUID())) {
            return false;
        }
        long elapsed = this.level().getGameTime() - this.lastSidePushCarrierGameTime;
        // 承载目标通常在推动者移动后的同刻或下一刻处理侧面互推。
        return elapsed >= 0L && elapsed <= 1L;
    }

    private Direction currentPushGravityDirection() {
        if (this.effectiveGravityDirection != null) {
            return this.effectiveGravityDirection;
        }
        if (this.isNoGravity() || AccelerateManager.isControlledByRing(this)) {
            return Direction.DOWN;
        }
        Vec3 gravity = GravityManager.getNetGravityVectorForFallingBlock(this);
        double buoyancy = this.isBuoyantInFluids()
            ? this.getFluidBuoyancyAcceleration(PlasticFluidPhysics.sample(this), gravity)
            : 0.0D;
        Direction direction = PlasticEntityPhysics.directionOrNull(
            gravity.add(0.0D, buoyancy, 0.0D)
        );
        return direction == null ? Direction.DOWN : direction;
    }

    public final Direction plasticraft$currentPushGravityDirection() {
        return this.currentPushGravityDirection();
    }

    public final void plasticraft$applyTransferredPush(Entity pusher, Vec3 movement) {
        if (!EntityBondManager.hasBonds(this)) {
            this.finishTransferredSidePush(pusher, this.moveWithCarrierDisplacement(pusher, movement));
            return;
        }
        Vec3 moved = this.moveBondedComponentWithCarrier(pusher, movement);
        Entity leader = EntityBondManager.resolveLeader(this.level(), this);
        if (leader instanceof AbstractPlasticEntity plasticLeader) {
            plasticLeader.finishTransferredSidePush(pusher, moved);
        }
    }

    @Override
    public void setLevelCallback(EntityInLevelCallback callback) {
        if (callback == EntityInLevelCallback.NULL) {
            super.setLevelCallback(callback);
            return;
        }
        if (this.faceSupport == null) {
            this.faceSupport = new PlasticFaceSupport.Registration();
        }
        // 原版只在原始坐标改变时通知区段索引，同一回调也覆盖传送和活塞移动。
        super.setLevelCallback(new EntityInLevelCallback() {
            @Override
            public void onMove() {
                callback.onMove();
                AbstractPlasticEntity.this.updateFaceSupport();
            }

            @Override
            public void onRemove(RemovalReason reason) {
                callback.onRemove(reason);
            }
        });
    }

    @Override
    public void onAddedToLevel() {
        super.onAddedToLevel();
        this.updateFaceSupport();
    }

    public boolean hasFullPatch(Vec3 center, Direction side) {
        return this.faceSupport != null && this.faceSupport.hasFullPatch(center, side);
    }

    public boolean suppliesFace(BlockPos pos, Direction side) {
        return this.faceSupport != null && this.faceSupport.has(pos, side);
    }

    private void updateFaceSupport() {
        if (this.faceSupport != null) {
            this.faceSupport.update(this);
        }
    }

    @Override
    public void onRemoval(RemovalReason reason) {
        PlasticFaceSupport.Registration registration = this.faceSupport;
        this.faceSupport = null;
        if (registration != null) {
            boolean notify = reason != RemovalReason.UNLOADED_TO_CHUNK && reason != RemovalReason.UNLOADED_WITH_PLAYER;
            registration.clear(this.level(), notify);
        }
        super.onRemoval(reason);
    }

    /** 侧面接触是否参与共用的连续承载移动。 */
    protected boolean transfersSidePushWithCarrier(Entity carrier) {
        return true;
    }

    @Override
    public void remove(RemovalReason reason) {
        if (this.level() instanceof ServerLevel level) {
            if (reason.shouldDestroy() && this.leashData != null) {
                // 重载后到找到持绳者之前，原版的 dropLeash 还不能释放栓绳。
                if (this.isAddedToLevel() && this.leashData.delayedLeashInfo != null) {
                    this.leashData = null;
                    this.spawnAtLocation(level, Items.LEAD);
                } else {
                    this.dropLeash();
                }
            }
            // 索引持有实体强引用，注销必须先于移除；同时唤醒周围实体重算失去本实体后的接触关系。
            this.plasticraft$wakeFromRest();
            PlasticRestIndex.wakeInBounds(this.level(), this.getBoundingBox());
            if (reason.shouldDestroy() && !this.observerContacts.isEmpty()) {
                PlasticObserverContact.clear(this.level(), this.observerContacts);
                this.observerContacts = Set.of();
            }
        }
        super.remove(reason);
    }

    /**
     * 区块卸载走 {@code setRemoved(UNLOADED_TO_CHUNK)}，不经过 {@link #remove}，因此注销必须挂在这里：
     * 本方法是所有移除路径的共同出口，能确保索引不会残留实体强引用。
     */
    @Override
    public void onRemovedFromLevel() {
        this.clearHeadCarry();
        this.plasticraft$wakeFromRest();
        super.onRemovedFromLevel();
    }

    @Override
    public boolean isAlive() {
        return super.isAlive() && !AdhesiveBondingService.isBlockified(this);
    }

    @Override
    public boolean isAttackable() {
        return this.isAlive();
    }

    @Override
    public boolean isPickable() {
        return this.isAlive();
    }

    @Override
    public boolean canBeCollidedWith(@Nullable Entity other) {
        return true;
    }

    @Override
    public boolean isPushable() {
        return true;
    }

    @Override
    public boolean canCollideWith(Entity entity) {
        return !EntityBondManager.areInSameComponent(this, entity)
            && AbstractBoat.canVehicleCollide(this, entity);
    }

    @Override
    public final EntityDimensions getDimensions(Pose pose) {
        // EntityDimensions 仅保留给原版眼高等 API；真实宽阶段范围由 makeBoundingBox 按几何生成。
        return EntityDimensions.scalable(COLLISION_SIZE, COLLISION_SIZE);
    }

    @Override
    protected final AABB makeBoundingBox(Vec3 position) {
        if (!this.plasticGeometryReady) return super.makeBoundingBox(position);
        return this.currentGeometry().boundingBoxAt(position, this.getOrientation());
    }

    /** 子类返回不可变几何；动态模型数据变化后必须调用 {@link #invalidatePlasticGeometry()}。 */
    protected abstract PlasticEntityGeometry getLocalGeometry();

    public final PlasticEntityGeometry plasticraft$getGeometry() {
        return this.currentGeometry();
    }

    /** 供后续由同步模型数据派生几何的实体主动刷新碰撞和宽阶段范围。 */
    protected final void invalidatePlasticGeometry() {
        this.clearHeadCarry();
        // 几何体变化会改写碰撞子盒，已登记的休眠格随之失效；这里统一覆盖锤击旋转、
        // 展示方块替换、托盘内容变化等所有几何来源，无需在各调用点单独挂唤醒钩子。
        this.plasticraft$wakeFromRest();
        this.cachedGeometry = null;
        this.cachedGeometryOrientation = null;
        this.cachedOrientedGeometry = null;
        this.cachedCollisionBoxPosition = null;
        this.cachedCollisionBox = null;
        this.cachedInteractionShapePosition = null;
        this.cachedInteractionShape = Shapes.empty();
        this.observerContactsDirty = true;
        // 几何体变化会改变碰撞子盒，位置与朝向却可能都没动，必须显式作废支撑缓存。
        this.supportCacheGameTime = Long.MIN_VALUE;
        if (this.plasticGeometryReady) {
            this.setBoundingBox(this.makeBoundingBox());
            if (this.faceSupport != null) {
                this.faceSupport.update(this, true);
            }
        }
    }

    @Override
    public final PlasticEntityCollisionBox plasticraft$getCollisionBox() {
        PlasticEntityGeometry geometry = this.currentGeometry();
        PlasticEntityOrientation orientation = this.getOrientation();
        this.currentOrientedGeometry(geometry, orientation);
        Vec3 position = this.position();
        if (!position.equals(this.cachedCollisionBoxPosition)) {
            this.cachedCollisionBoxPosition = position;
            this.cachedCollisionBox = geometry.collisionBoxAt(position, orientation);
        }
        return Objects.requireNonNull(this.cachedCollisionBox, "collision box");
    }

    @Override
    public final VoxelShape plasticraft$getInteractionShape() {
        PlasticEntityGeometry geometry = this.currentGeometry();
        PlasticEntityOrientation orientation = this.getOrientation();
        this.currentOrientedGeometry(geometry, orientation);
        Vec3 position = this.position();
        if (!position.equals(this.cachedInteractionShapePosition)) {
            this.cachedInteractionShapePosition = position;
            this.cachedInteractionShape = geometry.interactionShapeAt(position, orientation);
        }
        return this.cachedInteractionShape;
    }

    /** 返回该朝向贴住指定首格时的实体位置。 */
    public final Vec3 plasticraft$placementPosition(
        BlockPos occupiedPos,
        PlasticEntityOrientation orientation
    ) {
        return this.currentGeometry().placementPosition(occupiedPos, orientation);
    }

    /** 返回让指定局部面贴住方块单元对应面时的实体位置。 */
    public final Vec3 plasticraft$placementPosition(
        BlockPos occupiedPos,
        PlasticEntityOrientation orientation,
        Direction localFace
    ) {
        return this.currentGeometry().placementPosition(occupiedPos, orientation, localFace);
    }

    /** 返回不会因碰撞外包围盒偏心而漂移的模型旋转中心。 */
    public final Vec3 plasticraft$getRotationCenter() {
        return this.currentGeometry().rotationCenterAt(this.position());
    }

    /** 返回权限、回收和单点玩法使用的稳定模型锚点。 */
    public final BlockPos plasticraft$getAnchorBlockPos() {
        return BlockPos.containing(this.plasticraft$getRotationCenter());
    }

    private PlasticEntityGeometry currentGeometry() {
        return Objects.requireNonNull(this.getLocalGeometry(), "local geometry");
    }

    private PlasticEntityGeometry.Oriented currentOrientedGeometry(
        PlasticEntityGeometry geometry,
        PlasticEntityOrientation orientation
    ) {
        if (geometry != this.cachedGeometry || !orientation.equals(this.cachedGeometryOrientation)) {
            this.cachedGeometry = geometry;
            this.cachedGeometryOrientation = orientation;
            this.cachedOrientedGeometry = geometry.oriented(orientation);
            this.cachedCollisionBoxPosition = null;
            this.cachedCollisionBox = null;
            this.cachedInteractionShapePosition = null;
            this.cachedInteractionShape = Shapes.empty();
        }
        return Objects.requireNonNull(this.cachedOrientedGeometry, "oriented geometry");
    }

    @Override
    public PushReaction getPistonPushReaction() {
        return PushReaction.PUSH_PULL;
    }

    @Override
    public ItemStack getPickResult() {
        return this.prepareInitialPickResult(this.getCompletePickResult());
    }

    /** 返回 Ctrl 中键使用的完整物品状态。 */
    public ItemStack getCompletePickResult() {
        if (!this.level().isClientSide()) return this.getDropStack();
        ItemStack synchronizedStack = this.entityData.get(PICK_STACK);
        if (synchronizedStack.isEmpty()) return this.getDropStack();
        ItemStack result = synchronizedStack.copyWithCount(1);
        PlasticItemData.setMaterial(result, this.materialKey());
        if (!this.supportsDyeing()) PlasticItemData.clearColor(result);
        PlasticItemData.setMagnetized(result, this.isMagnetized());
        return this.prepareDropStack(result);
    }

    /** 普通中键从完整结果中去除可变内容，材料、颜色和磁化状态仍由完整物品保留。 */
    protected ItemStack prepareInitialPickResult(ItemStack stack) {
        return stack;
    }

    @Override
    public @Nullable LeashData getLeashData() {
        return this.leashData;
    }

    @Override
    public void setLeashData(@Nullable LeashData data) {
        this.leashData = data;
    }

    @Override
    public void setDelayedLeashHolderId(int id) {
        if (id == 0) {
            this.leashData = null;
        } else {
            Leashable.super.setDelayedLeashHolderId(id);
        }
    }

    @Override
    public boolean canBeLeashed() {
        // 粘合方块也用塑料实体执行交互，其内部副本不能接受栓绳。
        return this.isAddedToLevel() && (this.leashData == null || this.isLeashed());
    }

    @Override
    public Vec3 getLeashOffset(float partialTicks) {
        // 渲染器还会转到实体朝向，先将世界坐标的形心偏移还原到其局部坐标。
        return this.getBoundingBox().getCenter().subtract(this.position()).yRot(this.getPreciseBodyRotation(partialTicks) * Mth.DEG_TO_RAD);
    }

    @Override
    public boolean checkElasticInteractions(Entity holder, LeashData data) {
        if (!EntityBondManager.isFollower(this)) {
            return Leashable.super.checkElasticInteractions(holder, data);
        }
        // 从属实体的速度会被胶合约束重置。仍按拴住的成员计算原版拉力，由基准实体带动整组碰撞。
        Entity leader = EntityBondManager.resolveLeader(this.level(), this);
        if (leader == null || !leader.isAlive()) {
            return false;
        }
        Vec3 before = this.getDeltaMovement();
        if (!Leashable.super.checkElasticInteractions(holder, data)) {
            return false;
        }
        leader.addDeltaMovement(this.getDeltaMovement().subtract(before));
        this.setDeltaMovement(before);
        return true;
    }

    private InteractionResult interactLeash(Player player, InteractionHand hand, Vec3 location) {
        ItemStack held = player.getItemInHand(hand);
        if (!this.isAddedToLevel() || this.leashData == null && !held.is(Items.LEAD)
            && !player.isSecondaryUseActive() && !held.canPerformAction(ItemAbilities.SHEARS_HARVEST)) {
            return InteractionResult.PASS;
        }
        int count = held.getCount();
        InteractionResult result = super.interact(player, hand, location);
        if (player.hasInfiniteMaterials() && held.getCount() < count) {
            held.setCount(count);
        }
        return result;
    }

    @Override
    public final InteractionResult interact(Player player, InteractionHand hand, Vec3 location) {
        return this.interactAt(player, location, hand);
    }

    public final InteractionResult interact(Player player, InteractionHand hand) {
        if (!this.isAlive()) {
            return InteractionResult.FAIL;
        }
        InteractionResult leash = this.interactLeash(player, hand, Vec3.ZERO);
        if (leash.consumesAction()) {
            return leash;
        }
        ItemStack stack = player.getItemInHand(hand);
        if (player.isShiftKeyDown()) {
            if (stack.getItem() instanceof AnvilHammerItem) {
                return this.pickUpWithAnvilHammer(player);
            }
            if (this.anvilcraft$acceptMagnetization(player, stack)) {
                return InteractionResult.SUCCESS;
            }
            return InteractionResult.PASS;
        }
        return this.interactNormally(player, hand);
    }

    private InteractionResult pickUpWithAnvilHammer(Player player) {
        BlockPos occupiedPos = this.plasticraft$getAnchorBlockPos();
        if (!player.getAbilities().mayBuild || !this.level().mayInteract(player, occupiedPos)) {
            return InteractionResult.PASS;
        }

        if (this.getDropStack().isEmpty()) return InteractionResult.FAIL;
        if (this.level().isClientSide()) return InteractionResult.SUCCESS;

        this.prepareAnvilHammerPickup(player);
        ItemStack drop = this.getDropStack();
        if (drop.isEmpty()) return InteractionResult.FAIL;
        player.getInventory().placeItemBackInInventory(drop, Prediction.SERVER_ONLY);
        this.getDisplayState().getSounds(this.level()).breakSound().ifPresent(sound ->
            this.level().playSound(null, occupiedPos, sound, SoundSource.BLOCKS,
                0.8F, 1f));
        this.gameEvent(GameEvent.ENTITY_INTERACT, player);
        this.discard();
        return InteractionResult.CONSUME;
    }

    /** 在铁砧锤回收前让容器实体转移自身额外保存的物品。 */
    protected void prepareAnvilHammerPickup(Player player) {
    }

    @Override
    public final boolean anvilcraft$acceptMagnetization(Player player, ItemStack stack) {
        if (!player.isShiftKeyDown() || player.isSpectator() || !isMagnetizationTool(stack)) {
            return false;
        }
        if (!this.level().isClientSide()) {
            this.plasticraft$wakeFromRest();
            boolean magnetized = !this.isMagnetized();
            this.setMagnetized(magnetized);
            this.needsSync = true;
            this.syncVelocity = true;
            player.getCooldowns().addCooldown(stack, 5);
            this.level().playSound(
                null,
                this.blockPosition(),
                SoundEvents.LODESTONE_COMPASS_LOCK,
                SoundSource.PLAYERS,
                0.8F,
                magnetized ? 1.15F : 0.85F
            );
            this.gameEvent(GameEvent.ENTITY_INTERACT, player);
        }
        return true;
    }

    protected boolean supportsHammerRotation() {
        return true;
    }

    public final boolean supportsAnvilHammerOrientationMenu() {
        return this.supportsHammerRotation();
    }

    public final boolean canHammerRotateTo(PlasticEntityOrientation targetOrientation) {
        return this.canHammerRotateTo(targetOrientation, this.position(), Set.of());
    }

    /** 检查当前几何能否在指定姿态和位置占据世界，用于放置等非旋转入口。 */
    public final boolean plasticraft$canOccupy(
        PlasticEntityOrientation targetOrientation,
        Vec3 targetPosition
    ) {
        return this.isGeometryUnobstructed(targetOrientation, targetPosition, Set.of());
    }

    /** 检查目标姿态是否会穿入方块或越过世界边界，不把尚未同步的粘连成员视为障碍。 */
    public final boolean plasticraft$canOccupyBlocks(
        PlasticEntityOrientation targetOrientation,
        Vec3 targetPosition
    ) {
        return this.plasticraft$canOccupyBlocks(targetOrientation, targetPosition, Set.of());
    }

    /** 检查目标姿态能否占据世界，并允许制造流程忽略自身的结构占位方块。 */
    public final boolean plasticraft$canOccupyBlocks(
        PlasticEntityOrientation targetOrientation,
        Vec3 targetPosition,
        Set<BlockPos> ignoredBlocks
    ) {
        Objects.requireNonNull(ignoredBlocks, "ignoredBlocks");
        PlasticEntityCollisionBox targetBox = this.currentGeometry().collisionBoxAt(targetPosition, targetOrientation);
        return this.hasUnobstructedBlocks(targetBox, ignoredBlocks);
    }

    /** 固定制品校验目标格时忽略承载自身数据的方块。 */
    public final boolean canHammerRotateTo(
        PlasticEntityOrientation targetOrientation,
        Vec3 targetPosition,
        BlockPos ignoredBlock
    ) {
        return this.canHammerRotateTo(targetOrientation, targetPosition, Set.of(ignoredBlock.immutable()));
    }

    private boolean canHammerRotateTo(
        PlasticEntityOrientation targetOrientation,
        Vec3 targetPosition,
        Set<BlockPos> ignoredBlocks
    ) {
        PlasticEntityOrientation target = Objects.requireNonNull(targetOrientation, "targetOrientation");
        Vec3 position = Objects.requireNonNull(targetPosition, "targetPosition");
        Objects.requireNonNull(ignoredBlocks, "ignoredBlocks");
        if (!this.supportsHammerRotation()) return false;
        if (target.equals(this.getOrientation()) && position.equals(this.position())) return true;

        return this.isGeometryUnobstructed(target, position, ignoredBlocks);
    }

    private boolean isGeometryUnobstructed(
        PlasticEntityOrientation target,
        Vec3 position,
        Set<BlockPos> ignoredBlocks
    ) {
        PlasticEntityCollisionBox targetBox = this.currentGeometry().collisionBoxAt(position, target);
        if (!this.hasUnobstructedBlocks(targetBox, ignoredBlocks)) return false;
        List<AABB> probes = targetBox.components().stream()
            .map(AbstractPlasticEntity::hammerRotationProbe)
            .toList();

        if (probes.isEmpty()) return true;
        List<Entity> candidates = this.level().getEntities(
            this,
            targetBox.bounds().inflate(HAMMER_ROTATION_COLLISION_EPSILON),
            other -> EntitySelector.NO_SPECTATORS.test(other) && this.canCollideWith(other)
        );
        for (Entity candidate : candidates) {
            List<AABB> candidateComponents = candidate instanceof ShapedCollisionEntity shaped
                ? shaped.plasticraft$getCollisionBox().components()
                : List.of(candidate.getBoundingBox());
            if (intersectsAny(probes, candidateComponents)) return false;
        }
        return true;
    }

    private boolean hasUnobstructedBlocks(PlasticEntityCollisionBox targetBox, Set<BlockPos> ignoredBlocks) {
        List<AABB> probes = targetBox.components().stream()
            .map(AbstractPlasticEntity::hammerRotationProbe)
            .toList();
        if (!this.level().getWorldBorder().isWithinBounds(targetBox.bounds())) return false;

        CollisionContext context = CollisionContext.of(this);
        Map<Long, List<AABB>> blockCollisions = new HashMap<>();
        BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();
        for (AABB probe : probes) {
            int minX = Mth.floor(probe.minX);
            int minY = Mth.floor(probe.minY);
            int minZ = Mth.floor(probe.minZ);
            int maxX = Mth.floor(probe.maxX);
            int maxY = Mth.floor(probe.maxY);
            int maxZ = Mth.floor(probe.maxZ);
            // 栅栏、墙等邻格方块的碰撞体可以伸进目标格。
            for (int x = minX - 1; x <= maxX + 1; x++) {
                for (int y = minY - 1; y <= maxY + 1; y++) {
                    for (int z = minZ - 1; z <= maxZ + 1; z++) {
                        cursor.set(x, y, z);
                        if (ignoredBlocks.contains(cursor)) {
                            continue;
                        }
                        boolean adjacent = x < minX || x > maxX || y < minY || y > maxY || z < minZ || z > maxZ;
                        if (!this.level().hasChunkAt(cursor)) {
                            if (!adjacent) {
                                return false;
                            }
                            continue;
                        }
                        long key = cursor.asLong();
                        List<AABB> collision = blockCollisions.get(key);
                        if (collision == null) {
                            BlockState state = this.level().getBlockState(cursor);
                            if (adjacent && !state.hasLargeCollisionShape() && !state.is(Blocks.MOVING_PISTON)) {
                                continue;
                            }
                            collision = state.getCollisionShape(this.level(), cursor, context)
                                .move(x, y, z)
                                .toAabbs();
                            blockCollisions.put(key, collision);
                        }
                        for (AABB box : collision) {
                            if (probe.intersects(box)) return false;
                        }
                    }
                }
            }
        }
        return true;
    }

    private static boolean intersectsAny(List<AABB> first, List<AABB> second) {
        for (AABB firstBox : first) {
            for (AABB secondBox : second) {
                if (firstBox.intersects(secondBox)) return true;
            }
        }
        return false;
    }

    private static AABB hammerRotationProbe(AABB component) {
        double maxInset = Math.min(
            component.getXsize(),
            Math.min(component.getYsize(), component.getZsize())
        ) * 0.25D;
        return component.deflate(Math.min(HAMMER_ROTATION_COLLISION_EPSILON, maxInset));
    }

    /** 执行铁砧锤快速释放时的默认实体交互。 */
    public final InteractionResult plasticraft$useAnvilHammer(
        Player player,
        InteractionHand hand,
        Direction interactionFace
    ) {
        if (player.isShiftKeyDown()
            || !(player.getItemInHand(hand).getItem() instanceof AnvilHammerItem)) {
            return InteractionResult.PASS;
        }
        return this.interactWithAnvilHammer(player, hand, interactionFace);
    }

    /** 子类可在此实现铁砧锤快速释放行为，例如切换釜的输出口。 */
    protected InteractionResult interactWithAnvilHammer(
        Player player,
        InteractionHand hand,
        Direction interactionFace
    ) {
        return this.interactNormally(player, hand);
    }

    /** 铁砧锤允许在同一附着面内旋转，胶粘实体偏转后恢复原朝向。 */
    public final boolean plasticraft$rotateWithHammer(
        Player player,
        InteractionHand hand,
        PlasticEntityOrientation target
    ) {
        ItemStack stack = player.getItemInHand(hand);
        BlockPos occupiedPos = this.plasticraft$getAnchorBlockPos();
        if (player.isShiftKeyDown()
            || !(stack.getItem() instanceof AnvilHammerItem)
            || !this.supportsHammerRotation()
            || !player.getAbilities().mayBuild
            || !this.level().mayInteract(player, occupiedPos)) {
            return false;
        }

        if (this.getOrientation().equals(target)) {
            return true;
        }
        if (!this.canHammerRotateTo(target)) {
            return false;
        }
        if (!EntityBondManager.hasBonds(this) || !this.startHammerDeflection(target)) {
            this.setOrientation(target);
        }
        this.needsSync = true;
        this.syncVelocity = true;
        this.level().playSound(
            null,
            this.blockPosition(),
            ModSoundEvents.ANVIL_HAMMER_ROTATE_BLOCK.get(),
            SoundSource.BLOCKS,
            2.0F,
            1.0F
        );
        this.gameEvent(GameEvent.ENTITY_INTERACT, player);
        return true;
    }

    private static boolean isMagnetizationTool(ItemStack stack) {
        return stack.getItem() instanceof MagnetItem
            || stack.getItem() instanceof MultitoolItem
                && MultitoolItem.getMode(stack) == MultitoolMode.MAGNET;
    }

    protected InteractionResult interactNormally(Player player, InteractionHand hand) {
        return InteractionResult.PASS;
    }

    public final InteractionResult interactAt(Player player, Vec3 location, InteractionHand hand) {
        if (!this.isAlive()) {
            return InteractionResult.FAIL;
        }
        // 大型锅和支架在精确命中时就会处理物品，牵引交互必须先于这些部件。
        InteractionResult leash = this.interactLeash(player, hand, location);
        if (leash.consumesAction()) {
            return leash;
        }
        InteractionResult aimed = this.interactAtHit(player, location, hand);
        if (aimed != InteractionResult.PASS) {
            return aimed;
        }
        InteractionResult action = this.interactBeforeSurfaceUse(player, hand);
        if (action != InteractionResult.PASS) {
            return action;
        }
        if (!this.allowsSurfaceUse(player, hand, location)) {
            return player.getItemInHand(hand).isEmpty() ? InteractionResult.PASS : InteractionResult.CONSUME.withoutItem();
        }
        return PlasticSurfaceUse.use(this, player, hand, location);
    }

    /** 粘合方块与活动实体共用命中部位的操作，随后由各自的载体处理菜单和物品放置。 */
    public InteractionResult interactAtHit(Player player, Vec3 location, InteractionHand hand) {
        this.plasticraft$wakeFromRest();
        if (!player.isShiftKeyDown() && player.getItemInHand(hand).getItem() instanceof AnvilHammerItem) {
            return this.plasticraft$useAnvilHammer(player, hand, this.nearestInteractionFace(location));
        }
        return InteractionResult.PASS;
    }

    protected InteractionResult interactBeforeSurfaceUse(Player player, InteractionHand hand) {
        return this.interact(player, hand);
    }

    public boolean allowsSurfaceUse(Player player, InteractionHand hand, Vec3 location) {
        ItemStack stack = player.getItemInHand(hand);
        return !stack.isEmpty() && !(stack.getItem() instanceof AnvilHammerItem);
    }

    /** 实体表面的放置命中使用实际几何外侧单元，供交互与放置预览共用。 */
    public final BlockHitResult placementHit(Vec3 relativeLocation) {
        Vec3 absoluteHit = this.position().add(relativeLocation);
        Direction face = this.nearestInteractionFace(relativeLocation);
        Direction precise = null;
        // 斜面上的实际命中点可能与外包围盒表面相隔数格，物品应从玩家点中的位置使用。
        for (PlasticConvexShape component : this.plasticraft$getCollisionBox().convexComponents()) {
            if (component.isAxisAlignedBox() || !component.contains(absoluteHit, PlasticEntityPhysics.FACE_EPSILON)) {
                continue;
            }
            for (PlasticConvexShape.Face surface : component.faces()) {
                if (Math.abs(surface.signedDistance(absoluteHit)) <= PlasticEntityPhysics.FACE_EPSILON) {
                    precise = Direction.getApproximateNearest(surface.normal());
                    if (precise == face) {
                        return new BlockHitResult(absoluteHit, face, this.outsideFaceBlockPos(absoluteHit, face), false);
                    }
                }
            }
        }
        if (precise != null) {
            return new BlockHitResult(absoluteHit, precise, this.outsideFaceBlockPos(absoluteHit, precise), false);
        }
        Vec3 faceLocation = AdhesiveFaces.faceLocation(this, absoluteHit, face);
        return new BlockHitResult(faceLocation, face, this.outsideFaceBlockPos(faceLocation, face), false);
    }

    public final Direction nearestInteractionFace(Vec3 relativeLocation) {
        Vec3 absolute = this.position().add(relativeLocation);
        return AdhesiveFaces.hitFace(this, absolute);
    }

    private BlockPos outsideFaceBlockPos(Vec3 faceLocation, Direction face) {
        if (this.faceSupport != null) {
            BlockPos outside = this.faceSupport.outside(faceLocation, face);
            if (outside != null) {
                return outside;
            }
        }
        int x = Mth.floor(faceLocation.x);
        int y = Mth.floor(faceLocation.y);
        int z = Mth.floor(faceLocation.z);
        int outside = face.getAxisDirection() == Direction.AxisDirection.POSITIVE
            ? Mth.floor(faceLocation.get(face.getAxis()) - PlasticEntityPhysics.FACE_EPSILON) + 1
            : Mth.floor(faceLocation.get(face.getAxis()) + PlasticEntityPhysics.FACE_EPSILON) - 1;
        return switch (face.getAxis()) {
            case X -> new BlockPos(outside, y, z);
            case Y -> new BlockPos(x, outside, z);
            case Z -> new BlockPos(x, y, outside);
        };
    }

    @Override
    public boolean hurtServer(ServerLevel level, DamageSource source, float amount) {
        if (!this.isAlive() || this.isInvulnerableToBase(source)) {
            return false;
        }
        boolean creative = isCreativePlayerDamage(source);
        long gameTime = level.getGameTime();
        if (!creative
            && !source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)
            && !source.is(DamageTypeTags.IS_EXPLOSION)
            && gameTime - this.lastHit > HIT_BREAK_WINDOW_TICKS) {
            this.lastHit = gameTime;
            level.broadcastEntityEvent(this, EntityEvent.ARMORSTAND_WOBBLE);
            this.gameEvent(GameEvent.ENTITY_DAMAGE, source.getEntity());
            return true;
        }
        this.onBeforeDestroy(level, source);
        this.playBlockBreakEffect();
        if (!creative && level.getGameRules().get(GameRules.ENTITY_DROPS)) {
            this.spawnDropAtGeometry(this.getDropStack());
        }
        this.discard();
        return true;
    }

    /** 允许子类在实体移除前处理其持有的内容物。 */
    protected void onBeforeDestroy(ServerLevel level, DamageSource source) {}

    @Override
    public void handleEntityEvent(byte event) {
        if (event != EntityEvent.ARMORSTAND_WOBBLE) {
            super.handleEntityEvent(event);
            return;
        }
        if (this.level().isClientSide()) {
            this.lastHit = this.level().getGameTime();
            Vec3 center = this.getBoundingBox().getCenter();
            this.getDisplayState().getSounds(this.level()).hitSound().ifPresent(sound ->
                this.level().playLocalSound(center.x, center.y, center.z, sound.value(), this.getSoundSource(), 0.7f,
                    0.95f + this.random.nextFloat() * 0.1f, false));
        }
    }

    /** 客户端记录收到事件的世界时刻，使完整晃动不受传输延迟影响。 */
    public long lastHit() {
        return this.lastHit;
    }

    @Override
    public boolean hurtClient(DamageSource source) {
        if (this.isInvulnerableToBase(source)) {
            return false;
        }
        this.markHurt();
        return true;
    }

    /** 在真实几何中心播放当前显示方块状态的原版破坏效果。 */
    private void playBlockBreakEffect() {
        if (this.isRemoved()) return;
        BlockPos effectPos = BlockPos.containing(this.getBoundingBox().getCenter());
        this.level().levelEvent(2001, effectPos, Block.getId(this.getDisplayState()));
    }

    private static boolean isCreativePlayerDamage(DamageSource source) {
        return source.getEntity() instanceof Player causingPlayer && causingPlayer.isCreative()
            || source.getDirectEntity() instanceof Player directPlayer && directPlayer.isCreative();
    }

    /** 偏置模型的实体原点可能位于真实几何之外，破坏掉落必须改用几何中心并避开支撑面。 */
    private void spawnDropAtGeometry(ItemStack stack) {
        if (stack.isEmpty()) return;
        AABB geometryBounds = this.getBoundingBox();
        Vec3 itemCenter = geometryBounds.getCenter();
        ItemEntity item = new ItemEntity(
            this.level(),
            itemCenter.x,
            itemCenter.y,
            itemCenter.z,
            stack
        );
        Direction awayFromSupport = this.getOrientation().attachmentFace();
        Vec3 outward = Vec3.atLowerCornerOf(awayFromSupport.getUnitVec3i());
        double halfExtent = awayFromSupport.getAxis() == Direction.Axis.Y
            ? item.getBbHeight() * 0.5D
            : item.getBbWidth() * 0.5D;
        double clearance = switch (awayFromSupport.getAxis()) {
            case X -> geometryBounds.getXsize() * 0.5D;
            case Y -> geometryBounds.getYsize() * 0.5D;
            case Z -> geometryBounds.getZsize() * 0.5D;
        };
        double correction = halfExtent + PlasticEntityPhysics.FACE_EPSILON - clearance;
        if (correction > 0.0D) itemCenter = itemCenter.add(outward.scale(correction));
        item.setPos(itemCenter.x, itemCenter.y - item.getBbHeight() * 0.5D, itemCenter.z);
        item.setDefaultPickUpDelay();
        Collection<ItemEntity> capturedDrops = this.captureDrops();
        if (capturedDrops == null) {
            this.level().addFreshEntity(item);
        } else {
            capturedDrops.add(item);
        }
    }

    @Override
    protected void addAdditionalSaveData(ValueOutput tag) {
        super.addAdditionalSaveData(tag);
        this.writeLeashData(tag, this.leashData);
        ItemStack stack = this.getDropStack();
        if (!stack.isEmpty()) {
            tag.store("DropStack", ItemStack.CODEC, stack);
        }
        PlasticEntityOrientation orientation = this.getOrientation();
        tag.putString("AttachmentFace", orientation.attachmentFace().getName());
        tag.putInt("InPlaneRotation", orientation.quarterTurn());
        tag.putFloat("DirectionalFallDistance", this.directionalFallDistance);
        tag.putInt("BlockContactMask", this.blockContactMask);
        tag.putBoolean("ImpactTrackingArmed", this.impactTrackingArmed);
        tag.putBoolean("Magnetized", this.isMagnetized());
        byte stableOrientation = this.entityData.get(HAMMER_STABLE_ORIENTATION);
        if (stableOrientation != NO_HAMMER_ORIENTATION) {
            tag.putByte(TAG_HAMMER_STABLE_ORIENTATION, stableOrientation);
            tag.putLong(TAG_HAMMER_RETURN_AT, this.hammerReturnAt);
        }
        long hammerReturnStarted = this.entityData.get(HAMMER_RETURN_STARTED);
        if (hammerReturnStarted >= 0L) {
            tag.putByte(TAG_HAMMER_RETURN_FROM, this.entityData.get(HAMMER_RETURN_FROM));
            tag.putLong(TAG_HAMMER_RETURN_STARTED, hammerReturnStarted);
        }
        if (this.effectiveGravityDirection != null) {
            tag.putString("EffectiveGravityDirection", this.effectiveGravityDirection.getName());
        }
        this.slidingRailState.save(tag);
    }

    @Override
    protected void readAdditionalSaveData(ValueInput tag) {
        // 存档与区块加载共用这条 NBT 路径；已有接触只能恢复边沿，不能当成新接触发脉冲。
        this.silentObserverContactHydration = true;
        super.readAdditionalSaveData(tag);
        this.readLeashData(tag);
        this.setDisplayState(this.blockState);

        tag.read("DropStack", ItemStack.CODEC).ifPresent(this::setDropStack);

        Direction attachmentFace = Direction.byName(tag.getStringOr("AttachmentFace", ""));
        if (attachmentFace != null && tag.keySet().contains("InPlaneRotation")) {
            this.setOrientation(new PlasticEntityOrientation(attachmentFace, tag.getIntOr("InPlaneRotation", 0)));
        } else {
            this.setOrientation(PlasticEntityOrientation.fromLegacyState(this.getBlockState()));
        }

        this.directionalFallDistance = Math.max(0.0F, tag.getFloatOr("DirectionalFallDistance", 0f));
        this.blockContactMask = Math.max(0, tag.getIntOr("BlockContactMask", 0));
        this.impactTrackingArmed = tag.getBooleanOr("ImpactTrackingArmed", false);
        this.setMagnetized(tag.getBooleanOr("Magnetized", false));
        this.entityData.set(
            HAMMER_STABLE_ORIENTATION,
            tag.getByteOr(TAG_HAMMER_STABLE_ORIENTATION, NO_HAMMER_ORIENTATION)
        );
        this.hammerReturnAt = tag.getLongOr(TAG_HAMMER_RETURN_AT, -1L);
        this.entityData.set(
            HAMMER_RETURN_FROM,
            tag.getByteOr(TAG_HAMMER_RETURN_FROM, this.entityData.get(ORIENTATION))
        );
        this.entityData.set(
            HAMMER_RETURN_STARTED,
            tag.getLongOr(TAG_HAMMER_RETURN_STARTED, -1L)
        );
        this.slidingRailState.load(tag);
        this.effectiveGravityDirection = Direction.byName(tag.getStringOr("EffectiveGravityDirection", ""));
        if (this.effectiveGravityDirection == null) {
            this.directionalFallDistance = 0.0F;
            this.blockContactMask = 0;
            this.impactTrackingArmed = false;
        }
    }

    private void tickHammerDeflection() {
        long gameTime = this.level().getGameTime();
        byte stableOrientation = this.entityData.get(HAMMER_STABLE_ORIENTATION);
        if (stableOrientation != NO_HAMMER_ORIENTATION && gameTime >= this.hammerReturnAt) {
            this.entityData.set(HAMMER_RETURN_FROM, this.entityData.get(ORIENTATION));
            this.setOrientation(PlasticEntityOrientation.unpack(Byte.toUnsignedInt(stableOrientation)));
            this.entityData.set(HAMMER_STABLE_ORIENTATION, NO_HAMMER_ORIENTATION);
            this.entityData.set(HAMMER_RETURN_STARTED, gameTime);
            this.hammerReturnAt = -1L;
            this.needsSync = true;
            this.syncVelocity = true;
            return;
        }
        long returnStarted = this.entityData.get(HAMMER_RETURN_STARTED);
        if (returnStarted >= 0L && gameTime - returnStarted >= HAMMER_RETURN_ANIMATION_TICKS) {
            this.entityData.set(HAMMER_RETURN_STARTED, -1L);
        }
    }

    public record HammerRotationAnimation(
        PlasticEntityOrientation from,
        PlasticEntityOrientation to,
        float progress
    ) {
    }
}
