package dev.anvilcraft.plasticraft.block.entity;

import dev.anvilcraft.plasticraft.AnvilcraftPlasticraft;
import dev.anvilcraft.plasticraft.block.MoldingRegionPart;
import dev.anvilcraft.plasticraft.block.PlasticMoldingChamberBlock;
import dev.anvilcraft.plasticraft.block.PlasticMoldingChamberStructure;
import dev.anvilcraft.plasticraft.block.PlasticMoldingMachineState;
import dev.anvilcraft.plasticraft.entity.UniversalPlasticEntity;
import dev.anvilcraft.plasticraft.fluid.FluidTransfer;
import dev.anvilcraft.plasticraft.init.PlasticraftDataComponents;
import dev.anvilcraft.plasticraft.init.block.PlasticraftBlockEntities;
import dev.anvilcraft.plasticraft.init.block.PlasticraftBlocks;
import dev.anvilcraft.plasticraft.inventory.PlasticMoldingChamberMenu;
import dev.anvilcraft.plasticraft.item.PlasticMeltColor;
import dev.anvilcraft.plasticraft.material.PlasticMaterial;
import dev.anvilcraft.plasticraft.molding.bake.BakedMoldingModel;
import dev.anvilcraft.plasticraft.molding.bake.MoldingModelBaker;
import dev.anvilcraft.plasticraft.molding.blueprint.MoldingBlueprintDisk;
import dev.anvilcraft.plasticraft.molding.imprint.ImprintCycle;
import dev.anvilcraft.plasticraft.molding.imprint.ImprintPalette;
import dev.anvilcraft.plasticraft.molding.imprint.ImprintPattern;
import dev.anvilcraft.plasticraft.molding.machine.MeltLayers;
import dev.anvilcraft.plasticraft.molding.machine.MoldingCycleFeedback;
import dev.anvilcraft.plasticraft.molding.machine.MoldingFormingMode;
import dev.anvilcraft.plasticraft.molding.machine.MoldingMachineAction;
import dev.anvilcraft.plasticraft.molding.machine.MoldingPowerBridge;
import dev.anvilcraft.plasticraft.molding.machine.MoldingPrinterMotion;
import dev.anvilcraft.plasticraft.molding.machine.MoldingPrintingDoorState;
import dev.anvilcraft.plasticraft.molding.machine.MoldingPrintingMotionPhase;
import dev.anvilcraft.plasticraft.molding.machine.MoldingPrintingPlan;
import dev.anvilcraft.plasticraft.molding.machine.MoldingPrintingVoxel;
import dev.anvilcraft.plasticraft.molding.machine.MoldingProcessSnapshot;
import dev.anvilcraft.plasticraft.molding.machine.MoldingProductionMode;
import dev.anvilcraft.plasticraft.molding.machine.MoldingResourceFilter;
import dev.anvilcraft.plasticraft.molding.machine.MoldingWaitReason;
import dev.anvilcraft.plasticraft.molding.machine.PlasticMoldingAnvilProcessor;
import dev.anvilcraft.plasticraft.molding.machine.PrintingPalette;
import dev.anvilcraft.plasticraft.molding.model.EditableMoldingModel;
import dev.anvilcraft.plasticraft.molding.model.MoldingCommand;
import dev.anvilcraft.plasticraft.molding.model.MoldingModelBounds;
import dev.anvilcraft.plasticraft.molding.model.MoldingModelPersistence;
import dev.anvilcraft.plasticraft.molding.model.MoldingVec3;
import dev.anvilcraft.plasticraft.molding.product.MoldedPlasticData;
import dev.anvilcraft.plasticraft.molding.session.MoldingSessionSnapshot;
import dev.anvilcraft.plasticraft.molding.type.MoldingProductPreview;
import dev.anvilcraft.plasticraft.molding.type.MoldingProductTypes;
import dev.anvilcraft.plasticraft.molding.type.MoldingTypeValidation;
import dev.anvilcraft.plasticraft.network.MoldingPrinterMotionPacket;
import dev.anvilcraft.plasticraft.network.MoldingSessionStatusPacket;
import dev.dubhe.anvilcraft.api.injection.tooltip.ITooltipProviderExtension;
import dev.dubhe.anvilcraft.api.item.IFullCapacitor;
import dev.dubhe.anvilcraft.api.itemhandler.ItemHandlerUtil;
import dev.dubhe.anvilcraft.api.power.IPowerConsumer;
import dev.dubhe.anvilcraft.api.power.PowerGrid;
import dev.dubhe.anvilcraft.init.block.ModBlocks;
import dev.dubhe.anvilcraft.init.item.ModItems;
import dev.dubhe.anvilcraft.item.ingredients.CapacitorItem;
import dev.dubhe.anvilcraft.item.ingredients.SuperCapacitorItem;
import dev.dubhe.anvilcraft.util.UnitUtil;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderGetter;
import net.minecraft.core.NonNullList;
import net.minecraft.core.UUIDUtil;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Prediction;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.ContainerHelper;
import net.minecraft.world.Containers;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.inventory.ContainerData;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.DyeItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.TagValueOutput;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.EntityCollisionContext;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.fluids.FluidInstance;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.transfer.CombinedResourceHandler;
import net.neoforged.neoforge.transfer.ResourceHandler;
import net.neoforged.neoforge.transfer.ResourceHandlerUtil;
import net.neoforged.neoforge.transfer.access.ItemAccess;
import net.neoforged.neoforge.transfer.energy.EnergyHandler;
import net.neoforged.neoforge.transfer.fluid.FluidResource;
import net.neoforged.neoforge.transfer.fluid.FluidUtil;
import net.neoforged.neoforge.transfer.item.ItemResource;
import net.neoforged.neoforge.transfer.item.ItemStackResourceHandler;
import net.neoforged.neoforge.transfer.item.ItemStacksResourceHandler;
import net.neoforged.neoforge.transfer.transaction.SnapshotJournal;
import net.neoforged.neoforge.transfer.transaction.Transaction;
import net.neoforged.neoforge.transfer.transaction.TransactionContext;
import org.jspecify.annotations.Nullable;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** 保存成型舱模型、生产资源、自动化状态和单写者编辑租约。 */
public class PlasticMoldingChamberBlockEntity extends BlockEntity
    implements IPowerConsumer, ITooltipProviderExtension {
    public static final int CLAY_SLOT = 0;
    public static final int DISK_SLOT = 1;
    public static final int RESOURCE_SLOT = 2;
    public static final int RESOURCE_SLOT_2 = 3;
    public static final int INVENTORY_SIZE = 4;
    public static final int HISTORY_LIMIT = 10;
    public static final long LEASE_TICKS = 200L;
    public static final int CLAY_LIMIT_MIN = 1;
    public static final int CLAY_LIMIT_MAX = 250;
    public static final int DEFAULT_CLAY_LIMIT = CLAY_LIMIT_MAX;
    public static final int RESOURCE_LIMIT_MIN = 1;
    public static final int RESOURCE_LIMIT_MAX = 256;
    public static final int DEFAULT_RESOURCE_LIMIT = 64;
    public static final int CLAY_COLLECTION_INTERVAL = 40;
    public static final int MOLD_FILL_LAYERS = 3;
    public static final int MOLD_FILL_LAYER_TICKS = 4;
    public static final int MOLD_FILL_TICKS = MOLD_FILL_LAYERS * MOLD_FILL_LAYER_TICKS;
    public static final int STAGING_TANK_CAPACITY = MeltLayers.STAGING_CAPACITY;
    public static final int MOLDING_PUMP_RATE = FluidInstance.BUCKET_VOLUME / 4;
    public static final int PRINTING_PUMP_RATE = MOLDING_PUMP_RATE;
    public static final int PRINTING_CONSUMPTION_RATE = 1;
    public static final int MINIMUM_PROCESS_MELT = 250;
    public static final int PRINTING_DOOR_ANIMATION_TICKS = 10;
    public static final int MENU_DATA_COUNT = 33;
    public static final int FLAG_STRUCTURE_COMPLETE = 1;
    public static final int FLAG_GRID_CHARGING = 2;
    private static final int REPAIR_INTERVAL = 20;
    private static final int CLIENT_SYNC_INTERVAL = 4;
    private static final String TAG_MODEL = "EditableModel";
    private static final String TAG_PRODUCTION_ONLY = "ProductionOnly";
    private static final String TAG_REVISION = "ModelRevision";
    private static final String TAG_MACHINE_STATE = "MachineState";
    private static final String TAG_INVENTORY = "Inventory";
    private static final String TAG_CLAY_COUNT = "ClayCount";
    private static final String[] TAG_RESOURCE_COUNT = {"ResourceCount", "ResourceCount2"};
    private static final String[] TAG_RESOURCE_FILTER = {"ResourceFilter", "ResourceFilter2"};
    private static final String[] TAG_RESOURCE_LIMIT = {"ResourceLimit", "ResourceLimit2"};
    private static final String TAG_STRUCTURE_COMPLETE = "StructureComplete";
    private static final String TAG_CLAY_LIMIT = "ClayLimit";
    private static final String TAG_MOLDED_CLAY = "MoldedClay";
    private static final String TAG_REQUIRED_CLAY = "RequiredClay";
    private static final String TAG_FILL_PROGRESS = "MoldFillProgress";
    private static final String TAG_MELT_LIMITS = "MeltLimits";
    private static final String TAG_STAGING_TANK = "StagingTank";
    private static final String TAG_BATCH_TANK = "BatchTank";
    private static final String TAG_ENERGY = "Energy";
    private static final String TAG_SELECTED_MODE = "SelectedMode";
    private static final String TAG_CYCLE_MODE = "CycleMode";
    private static final String TAG_REDSTONE_POWERED = "RedstonePowered";
    private static final String TAG_WAIT_REASON = "WaitReason";
    private static final String TAG_TYPE_OVERRIDE = "TypeOverrideCommitted";
    private static final String TAG_CREATIVE_OVERRIDE = "CreativeOverrideLocked";
    private static final String TAG_CYCLE_FORMING_MODE = "CycleFormingMode";
    private static final String TAG_PRINTING_PROGRESS = "PrintingProgress";
    private static final String TAG_PROCESSING_SPEED = "ProcessingSpeed";
    private static final String TAG_PRINTING_TOTAL = "PrintingTotal";
    private static final String TAG_PRINTING_MATERIAL = "PrintingMaterial";
    private static final String TAG_PRINTING_MELT_CONSUMED = "PrintingMeltConsumed";
    private static final String TAG_PRINTING_MOTION_PHASE = "PrintingMotionPhase";
    private static final String TAG_PRINTING_MOTION_FROM_X = "PrintingMotionFromX";
    private static final String TAG_PRINTING_MOTION_FROM_Y = "PrintingMotionFromY";
    private static final String TAG_PRINTING_MOTION_FROM_Z = "PrintingMotionFromZ";
    private static final String TAG_PRINTING_MOTION_TO_X = "PrintingMotionToX";
    private static final String TAG_PRINTING_MOTION_TO_Y = "PrintingMotionToY";
    private static final String TAG_PRINTING_MOTION_TO_Z = "PrintingMotionToZ";
    private static final String TAG_PRINTING_MOTION_START = "PrintingMotionStart";
    private static final String TAG_PRINTING_MOTION_DURATION = "PrintingMotionDuration";
    private static final String TAG_PRINTING_MOTION_REMAINING = "PrintingMotionRemaining";
    private static final String TAG_PRINTING_DISCHARGE_OPEN = "PrintingDischargeOpen";
    private static final String TAG_PRINTING_DISCHARGE_PRODUCT = "PrintingDischargeProduct";
    private static final String TAG_PRINTING_DOOR_STATE = "PrintingDoorState";
    private static final String TAG_PRINTING_DOOR_START = "PrintingDoorStart";
    private static final String TAG_PRINTING_DOOR_DURATION = "PrintingDoorDuration";
    private static final String TAG_PRINTING_DOOR_REMAINING = "PrintingDoorRemaining";

    private final SimpleContainer inventory = new MoldingInventory() {
        @Override
        public boolean canPlaceItem(int slot, ItemStack stack) {
            if (slot == RESOURCE_SLOT || slot == RESOURCE_SLOT_2) {
                return resourceFilter(slot - RESOURCE_SLOT).accepts(stack, formingMode());
            }
            return super.canPlaceItem(slot, stack);
        }

        @Override
        public void setChanged() {
            super.setChanged();
            PlasticMoldingChamberBlockEntity.this.setChanged();
        }
    };
    private final Deque<EditableMoldingModel> undoHistory = new ArrayDeque<>();
    private final Deque<EditableMoldingModel> redoHistory = new ArrayDeque<>();
    private final MoldingMeltTank stagingTank = new MoldingMeltTank(
        STAGING_TANK_CAPACITY, this::onFluidChanged, this::isCompatibleStagingFluid
    );
    private final MoldingMeltTank batchTank = new MoldingMeltTank(0, this::onFluidChanged, PlasticMaterial::isMelt);
    private int pendingUnlock = -1;
    private long unlockDeadline;
    private final ResourceHandler<FluidResource> fluidHandler = new ChamberFluidHandler();
    private final ResourceHandler<ItemResource> clayItemHandler = new ChamberItemSlot(CLAY_SLOT);
    private final ResourceHandler<ItemResource> itemHandler = new CombinedResourceHandler<>(
        this.clayItemHandler, new ChamberItemSlot(RESOURCE_SLOT), new ChamberItemSlot(RESOURCE_SLOT_2)
    );
    private final EnergyHandler energyStorage = new ChamberEnergyStorage();
    private final ContainerData menuData = new ChamberMenuData();
    private EditableMoldingModel model = EditableMoldingModel.empty();
    private ImprintPattern imprintPattern = ImprintPattern.EMPTY;
    private @Nullable ImprintCycle imprintCycle;
    private boolean imprintWallpaper;
    private BakedMoldingModel bakedModel = MoldingModelBaker.bake(this.model);
    private PlasticMoldingMachineState machineState = PlasticMoldingMachineState.EDITABLE;
    private MoldingProductionMode selectedMode = MoldingProductionMode.REDSTONE;
    private MoldingProductionMode cycleMode = MoldingProductionMode.REDSTONE;
    private MoldingFormingMode cycleFormingMode = MoldingFormingMode.CASTING;
    private MoldingWaitReason waitReason = MoldingWaitReason.NONE;
    private MoldingWaitReason announcedStallReason = MoldingWaitReason.NONE;
    private long revision;
    private long lastBroadcastRevision = -1;
    private boolean structureComplete;
    private boolean redstonePowered;
    private int repairCountdown;
    private int clayCollectionCountdown = CLAY_COLLECTION_INTERVAL;
    private long lastClientSyncGameTime = Long.MIN_VALUE;
    private boolean clientSyncPending;
    private int clayLimit = DEFAULT_CLAY_LIMIT;
    private final MoldingResourceFilter[] resourceFilters = {MoldingResourceFilter.NONE, MoldingResourceFilter.NONE};
    private final int[] resourceLimits = {DEFAULT_RESOURCE_LIMIT, DEFAULT_RESOURCE_LIMIT};
    private final MoldingResourceFilter[] resourceEffectKinds = {MoldingResourceFilter.NONE, MoldingResourceFilter.NONE};
    private final int[] resourceEffectPulses = new int[2];
    private boolean gridCharging;
    private int moldedClayBalls;
    private int requiredClayBalls;
    private int moldFillProgress;
    private int energy;
    private boolean typeOverrideCommitted;
    private boolean creativeOverrideLocked;
    private int printingProgress;
    private int lastProcessingSpeed = 1;
    private boolean expandedPrinting;
    private boolean compressedPrint;
    private int printingTotal;
    private MeltLayers printingMaterial = MeltLayers.EMPTY;
    private int printingMeltConsumed;
    private MoldingPrintingMotionPhase printingMotionPhase = MoldingPrintingMotionPhase.IDLE;
    private MoldingPrinterMotion printingMotion = MoldingPrinterMotion.stationary(
        MoldingPrinterMotion.DEFAULT_POSITION,
        0L
    );
    private int printingMotionStepsRemaining;
    private boolean printingDischargeOpen;
    private MoldingPrintingDoorState printingDoorState = MoldingPrintingDoorState.CLOSED;
    private long printingDoorStartGameTime;
    private int printingDoorDuration = PRINTING_DOOR_ANIMATION_TICKS;
    private int printingDoorTicksRemaining;
    @Nullable
    private UUID printingDischargeProductId;
    @Nullable
    private MoldingPrintingPlan printingPlan;
    @Nullable
    private MoldingProcessSnapshot processingSnapshot;
    @Nullable
    private PowerGrid grid;
    @Nullable
    private UUID writerPlayerId;
    @Nullable
    private UUID writerSessionId;
    private String writerName = "";
    private long leaseExpiresAt;

    public PlasticMoldingChamberBlockEntity(BlockPos pos, BlockState state) {
        this(PlasticraftBlockEntities.PLASTIC_MOLDING_CHAMBER.get(), pos, state);
    }

    public PlasticMoldingChamberBlockEntity(BlockEntityType<?> type, BlockPos pos, BlockState state) {
        super(type, pos, state);
    }

    public static void serverTick(
        Level level,
        BlockPos pos,
        BlockState state,
        PlasticMoldingChamberBlockEntity chamber
    ) {
        if (chamber.expireLease(level.getGameTime()) && level instanceof ServerLevel serverLevel) {
            MoldingSessionStatusPacket.broadcast(serverLevel, chamber);
        }
        if (chamber.repairCountdown-- <= 0) {
            chamber.repairCountdown = REPAIR_INTERVAL;
            boolean complete = PlasticMoldingChamberStructure.repair(
                level,
                pos,
                state.getValue(PlasticMoldingChamberBlock.FACING)
            );
            if (complete != chamber.structureComplete) {
                chamber.structureComplete = complete;
                chamber.setChanged();
            }
        }
        chamber.tickClayCollection();
        chamber.tickRedstone(level);
        chamber.tickResourceSlot();
        chamber.gridCharging = chamber.tickGridCharging();
        if (!chamber.tickPrintingDischarge()) {
            chamber.tickMachine();
        }
        boolean expanded = chamber.hasSpaceOvercompressor();
        if (expanded != chamber.expandedPrinting) {
            chamber.expandedPrinting = expanded;
            chamber.requestClientSync();
        }
        int speed = chamber.processingSpeedMultiplier();
        if (speed != chamber.lastProcessingSpeed) {
            chamber.lastProcessingSpeed = speed;
            chamber.requestClientSync();
        }
        chamber.tickCycleFeedback();
        chamber.flushClientSync();
        chamber.syncPowerState();
    }

    @Override
    public void onLoad() {
        super.onLoad();
        if (this.level != null && !this.level.isClientSide()) {
            if (this.machineState == PlasticMoldingMachineState.PROCESSING) {
                if (this.cycleFormingMode == MoldingFormingMode.IMPRINTING) {
                    this.syncProductionState(false);
                    return;
                }
                if (this.isPrintingProcess()
                    && this.processingSnapshot != null) {
                    this.reconcilePrintingMotionTime();
                    this.syncProductionState(false);
                    return;
                }
                this.energy = Math.min(
                    MoldingPowerBridge.capacity(),
                    this.energy + MoldingPowerBridge.energyPerWorkingTick()
                );
                this.updateReadyState();
                return;
            }
            if (this.printingDischargeOpen) this.reconcilePrintingDoorTime();
            this.syncProductionState(this.formingRegionLayers() > 0);
        }
    }

    public EditableMoldingModel model() {
        return this.model;
    }

    public BakedMoldingModel bakedModel() {
        return this.bakedModel;
    }

    public long revision() {
        return this.revision;
    }

    public PlasticMoldingMachineState machineState() {
        return this.machineState;
    }

    public MoldingProductionMode selectedMode() {
        return this.selectedMode;
    }

    public MoldingProductionMode cycleMode() {
        return this.cycleMode;
    }

    public MoldingFormingMode formingMode() {
        if (this.imprintingComponentPresent()) {
            return MoldingFormingMode.IMPRINTING;
        }
        return this.printingComponentPresent()
            ? MoldingFormingMode.PRINTING
            : MoldingFormingMode.CASTING;
    }

    public MoldingFormingMode cycleFormingMode() {
        return this.cycleFormingMode;
    }

    public boolean printingComponentPresent() {
        return this.printingComponent() != null;
    }

    public boolean imprintingComponentPresent() {
        return this.imprintingComponent() != null;
    }

    private @Nullable PlasticImprintingComponentBlockEntity imprintingComponent() {
        if (this.level == null) {
            return null;
        }
        BlockPos pos = this.worldPosition.above();
        return this.level.getBlockState(pos).is(PlasticraftBlocks.PLASTIC_IMPRINTING_COMPONENT.get())
            && this.level.getBlockEntity(pos) instanceof PlasticImprintingComponentBlockEntity component ? component : null;
    }

    public int pigmentMask() {
        var component = this.imprintingComponent();
        return component == null ? 0 : component.pigmentMask();
    }

    public ImprintPattern imprintPattern() {
        return this.imprintPattern;
    }

    public @Nullable ImprintCycle imprintCycle() {
        return this.imprintCycle;
    }

    private @Nullable Plastic3DPrintingComponentBlockEntity printingComponent() {
        if (this.level == null
            || !this.level.getBlockState(this.worldPosition.above())
                .is(PlasticraftBlocks.PLASTIC_3D_PRINTING_COMPONENT.get())) {
            return null;
        }
        return this.level.getBlockEntity(this.worldPosition.above())
            instanceof Plastic3DPrintingComponentBlockEntity component ? component : null;
    }

    public boolean isPrintingProcess() {
        return this.machineState == PlasticMoldingMachineState.PROCESSING
            && this.cycleFormingMode == MoldingFormingMode.PRINTING;
    }

    public int printingProgress() {
        return this.printingProgress;
    }

    public int printingTotal() {
        return this.printingTotal;
    }

    public MoldingPrinterMotion printingMotion() {
        return this.printingMotion;
    }

    public MoldingPrintingMotionPhase printingMotionPhase() {
        return this.printingMotionPhase;
    }

    public MoldingPrintingDoorState printingDoorState() {
        return this.printingDoorState;
    }

    public float printingDoorProgress(float partialTick) {
        if (this.level == null) return this.printingDoorState == MoldingPrintingDoorState.OPEN ? 1.0F : 0.0F;
        float linear = Math.clamp(
            (this.level.getGameTime() - this.printingDoorStartGameTime + partialTick)
                / this.printingDoorDuration,
            0.0F,
            1.0F
        );
        float eased = (float) MoldingPrinterMotion.easeInOutQuadratic(linear);
        return switch (this.printingDoorState) {
            case CLOSED -> 0.0F;
            case OPENING -> eased;
            case OPEN -> 1.0F;
            case CLOSING -> 1.0F - eased;
        };
    }

    public MoldingPrintingPlan printingPlan() {
        if (this.printingPlan == null) {
            this.printingPlan = MoldingPrintingPlan.create(this.model, this.bakedModel);
        }
        return this.printingPlan;
    }

    public Optional<MoldingPrintingVoxel> currentPrintingVoxel() {
        if (!this.isPrintingProcess() || this.printingProgress >= this.printingTotal) return Optional.empty();
        return Optional.of(this.printingPlan().voxelAt(this.printingProgress));
    }

    public void applyClientPrinterMotion(
        MoldingPrintingMotionPhase phase,
        MoldingPrinterMotion motion,
        int completedProgress
    ) {
        if (this.level == null || !this.level.isClientSide()) return;
        this.printingMotionPhase = phase;
        this.printingMotion = motion;
        this.printingProgress = Math.clamp(completedProgress, 0, this.printingTotal);
    }

    public MoldingWaitReason waitReason() {
        return this.waitReason;
    }

    public boolean structureComplete() {
        return this.structureComplete;
    }

    public boolean isLocked() {
        return this.machineState != PlasticMoldingMachineState.EDITABLE;
    }

    public boolean hasMoldCollision() {
        return !this.printingDischargeOpen
            && this.cycleFormingMode == MoldingFormingMode.CASTING
            && switch (this.machineState) {
                case MOLD_FILLING, MOLD_READY, PROCESS_READY -> true;
                case EDITABLE, WAITING_TO_LOCK, PROCESSING, WAITING_NEXT_CYCLE -> false;
            };
    }

    public boolean hasFormingRegionShape(MoldingRegionPart part) {
        return part.up() < this.formingRegionLayers();
    }

    public boolean hasEnclosedFormingRegion() {
        return this.activeFormingMode() == MoldingFormingMode.PRINTING && this.printingComponentPresent();
    }

    public boolean hasImprintPlatformRegion() {
        return this.activeFormingMode() == MoldingFormingMode.IMPRINTING && this.imprintingComponentPresent();
    }

    public boolean canInstallComponent(MoldingFormingMode mode) {
        if (this.printingDischargeOpen || this.isLocked() && this.cycleFormingMode != mode) {
            return false;
        }
        return mode != MoldingFormingMode.PRINTING || !(this.level instanceof ServerLevel) || this.regionIsClear();
    }

    /** 出料只对当前这件塑料制品放开成型区碰撞，舱顶和其他实体仍站得住。 */
    public boolean ignoresFormingRegionCollision(CollisionContext context) {
        if (!this.printingDischargeOpen || this.printingDischargeProductId == null) return false;
        Entity entity = context instanceof EntityCollisionContext entityContext
            ? entityContext.getEntity()
            : null;
        return entity != null && entity.getUUID().equals(this.printingDischargeProductId);
    }

    public boolean printingDischargeOpen() {
        return this.printingDischargeOpen;
    }

    /** 打印出料未完成前不显示世界投影，避免与下落制品重叠。 */
    public boolean showsWorldProjection() {
        MoldingFormingMode formingMode = this.isLocked()
            ? this.cycleFormingMode()
            : this.formingMode();
        if (formingMode == MoldingFormingMode.IMPRINTING) {
            return false;
        }
        if (formingMode == MoldingFormingMode.PRINTING) {
            return !this.isPrintingProcess() && !this.printingDischargeOpen;
        }
        return this.machineState == PlasticMoldingMachineState.EDITABLE
            || this.machineState == PlasticMoldingMachineState.WAITING_TO_LOCK
            || this.machineState == PlasticMoldingMachineState.MOLD_FILLING;
    }

    public void refreshFormingRegionShapes() {
        if (this.level == null || this.level.isClientSide()) {
            return;
        }
        if (!this.printingComponentPresent()) {
            for (int index = 0; index < this.resourceFilters.length; index++) {
                if (this.resourceFilters[index] == MoldingResourceFilter.SPACE_OVERCOMPRESSOR) {
                    this.setResourceFilter(index, MoldingResourceFilter.NONE, this.revision);
                }
            }
        }
        this.stopInterruptedPrinting();
        if (this.cycleFormingMode == MoldingFormingMode.IMPRINTING && this.isLocked() && !this.imprintingComponentPresent()) {
            this.endImprint();
        }
        this.syncProductionState(true);
    }

    public float moldFillFraction(float partialTick) {
        if (this.cycleFormingMode == MoldingFormingMode.PRINTING) return 0.0F;
        if (this.machineState == PlasticMoldingMachineState.MOLD_FILLING) {
            int completedLayers = this.moldFillProgress / MOLD_FILL_LAYER_TICKS;
            return Math.clamp((float) completedLayers / MOLD_FILL_LAYERS, 0.0F, 1.0F);
        }
        return hasMoldCollision() ? 1.0F : 0.0F;
    }

    public static SimpleContainer createInventory() {
        return new MoldingInventory();
    }

    public static boolean isResourceInput(ItemStack stack) {
        return capacitorEnergy(stack) > 0
            || isPlasticMeltContainer(stack)
            || isCreativeGenerator(stack)
            || isMultiphaseTranscendium(stack)
            || isSpacetimeSupercomputer(stack)
            || MoldingResourceFilter.SPACE_OVERCOMPRESSOR.matches(stack);
    }

    public boolean hasSpaceOvercompressor() {
        if (this.level != null && this.level.isClientSide()) {
            return this.expandedPrinting;
        }
        return this.findResourceSlot(MoldingResourceFilter.SPACE_OVERCOMPRESSOR) >= 0 && this.printingComponentPresent();
    }

    public boolean printsAsItem() {
        return MoldingResourceFilter.SPACE_OVERCOMPRESSOR.matches(this.inventory.getItem(RESOURCE_SLOT))
            && MoldingResourceFilter.SPACE_OVERCOMPRESSOR.matches(this.inventory.getItem(RESOURCE_SLOT_2));
    }

    public boolean compressedPrint() {
        return this.compressedPrint;
    }

    public int processingSpeedMultiplier() {
        return processingSpeedMultiplier(this.inventory.getItem(RESOURCE_SLOT), this.inventory.getItem(RESOURCE_SLOT_2));
    }

    public static int processingSpeedMultiplier(ItemStack first, ItemStack second) {
        return processingSpeedMultiplier(first) * processingSpeedMultiplier(second);
    }

    public static int processingSpeedMultiplier(ItemStack resource) {
        return isSpacetimeSupercomputer(resource) ? 4 : 1;
    }

    public MoldingResourceFilter resourceFilter() {
        return this.resourceFilter(0);
    }

    public MoldingResourceFilter resourceFilter(int index) {
        return this.resourceFilters[index];
    }

    public int resourceLimit() {
        return this.resourceLimit(0);
    }

    public int resourceLimit(int index) {
        return this.resourceLimits[index];
    }

    public int clayLimit() {
        return this.clayLimit;
    }

    public MeltLayers stagingLayers() {
        return this.stagingTank.layers();
    }

    public MeltLayers meltLimits() {
        return this.stagingTank.limits();
    }

    public void restoreMeltLimits(ItemStack stack) {
        MeltLayers limits = stack.getOrDefault(PlasticraftDataComponents.MELT_LIMITS.get(), MeltLayers.EMPTY);
        if (!limits.isEmpty() && this.stagingLayers().isEmpty()) {
            this.stagingTank.load(MeltLayers.EMPTY, limits);
            this.syncProductionState(false);
        }
    }

    private MachineOutcome toggleMeltLimit(ServerPlayer player, int value) {
        int pending = this.pendingUnlock;
        this.pendingUnlock = -1;
        if (!player.containerMenu.getCarried().isEmpty() || value < 0 || value >= MeltLayers.COLORS) {
            return MachineOutcome.rejected("invalid_machine_action");
        }
        DyeColor color = DyeColor.byId(value);
        boolean lock = this.meltLimits().amount(color) == 0;
        long now = player.level().getGameTime();
        if (!lock && (pending != value || now > this.unlockDeadline)) {
            this.pendingUnlock = value;
            this.unlockDeadline = now + 60;
            return MachineOutcome.rejected("confirm_melt_unlock");
        }
        if (!this.stagingTank.setLimit(color, lock)) {
            return MachineOutcome.rejected("fluid_interaction_failed");
        }
        this.syncProductionState(false);
        return MachineOutcome.success();
    }

    public int moldedClayBalls() {
        return this.moldedClayBalls;
    }

    public int requiredClayBalls() {
        return this.requiredClayBalls;
    }

    public int moldFillProgress() {
        return this.moldFillProgress;
    }

    public int energyStored() {
        return this.energy;
    }

    public int stagingFluidAmount() {
        return this.stagingTank.getFluidAmount();
    }

    public int batchFluidAmount() {
        return this.formingFluidAmount();
    }

    public int batchFluidCapacity() {
        return this.bakedModel.analysis().minimumMeltMillibuckets();
    }

    public int requiredProcessMelt() {
        return this.activeFormingMode() == MoldingFormingMode.PRINTING
            ? this.batchFluidCapacity()
            : MINIMUM_PROCESS_MELT;
    }

    public boolean typeOverrideCommitted() {
        return this.typeOverrideCommitted;
    }

    public boolean creativeOverrideLocked() {
        return this.creativeOverrideLocked;
    }

    public boolean modelFitsWorkspace() {
        return this.modelFitsWorkspace(this.formingMode());
    }

    public boolean modelFitsWorkspace(MoldingFormingMode formingMode) {
        return MoldingModelBounds.all(this.model)
            .map(bounds -> formingMode == MoldingFormingMode.PRINTING
                ? bounds.fitsPrintingWorkspace(this.hasSpaceOvercompressor())
                : bounds.fitsWorkspaceSize())
            .orElse(true);
    }

    public boolean willCurrentResultDowngrade() {
        if (this.activeFormingMode() == MoldingFormingMode.PRINTING
            || this.batchTank.getFluidAmount() < MINIMUM_PROCESS_MELT
            || MoldingProductTypes.NORMAL_ID.equals(this.model.requestedType())
            || this.typeOverrideCommitted || this.creativeOverrideLocked) {
            return false;
        }
        return MoldingProductPreview.evaluate(
            this.model,
            this.bakedModel,
            this.batchTank.getFluidAmount()
        ).downgraded();
    }

    public FluidStack stagingFluid() {
        return this.stagingTank.getFluid();
    }

    public FluidStack batchFluid() {
        return this.batchLayers().get(0);
    }

    public MeltLayers printingLayers() {
        return this.printingMaterial;
    }

    public FluidStack printingMaterial() {
        return this.printingMaterial.get(0);
    }

    public SimpleContainer inventory() {
        return this.inventory;
    }

    public ResourceHandler<ItemResource> itemHandler() {
        return this.itemHandler;
    }

    public ResourceHandler<ItemResource> clayItemHandler() {
        return this.clayItemHandler;
    }

    public ResourceHandler<FluidResource> fluidHandler() {
        return this.fluidHandler;
    }

    public EnergyHandler energyStorage() {
        return this.energyStorage;
    }

    public ContainerData menuData() {
        return this.menuData;
    }

    public void openMenu(ServerPlayer player) {
        MoldingSessionSnapshot snapshot = this.openSession(player, false);
        PlasticMoldingChamberMenu.open(player, this, snapshot);
        MoldingSessionStatusPacket.broadcast(player.level(), this);
    }

    public MoldingSessionSnapshot openSession(ServerPlayer player, boolean forceTakeover) {
        long now = player.level().getGameTime();
        this.expireLease(now);
        boolean available = this.writerPlayerId == null || this.writerPlayerId.equals(player.getUUID());
        boolean writable = available || forceTakeover;
        UUID session = UUID.randomUUID();
        if (writable) {
            this.writerPlayerId = player.getUUID();
            this.writerSessionId = session;
            this.pendingUnlock = -1;
            this.writerName = player.getGameProfile().name();
            this.leaseExpiresAt = now + LEASE_TICKS;
            this.undoHistory.clear();
            this.redoHistory.clear();
        }
        return new MoldingSessionSnapshot(
            session,
            writable,
            this.writerName,
            this.revision,
            this.model,
            this.imprintPattern,
            this.imprintWallpaper
        );
    }

    public boolean heartbeat(ServerPlayer player, UUID sessionId) {
        if (!this.isWriter(player, sessionId)) return false;
        this.leaseExpiresAt = player.level().getGameTime() + LEASE_TICKS;
        return true;
    }

    public MoldingSessionSnapshot sessionSnapshot(ServerPlayer player, UUID sessionId) {
        return new MoldingSessionSnapshot(
            sessionId,
            this.isWriter(player, sessionId),
            this.writerName,
            this.revision,
            this.model,
            this.imprintPattern,
            this.imprintWallpaper
        );
    }

    public String writerName() {
        return this.writerName;
    }

    @Nullable
    public UUID writerPlayerId() {
        return this.writerPlayerId;
    }

    public boolean releaseSession(ServerPlayer player, UUID sessionId) {
        if (!this.isWriter(player, sessionId)) return false;
        this.clearLease();
        return true;
    }

    public EditOutcome applyEditorCommand(
        ServerPlayer player,
        UUID sessionId,
        long baseRevision,
        MoldingCommand command
    ) {
        if (!this.isWriter(player, sessionId)) return EditOutcome.rejected("invalid_session", this);
        if (baseRevision != this.revision) return EditOutcome.rejected("stale_revision", this);
        if (this.formingMode() == MoldingFormingMode.IMPRINTING) {
            return EditOutcome.rejected("not_editable", this);
        }
        if (this.machineState != PlasticMoldingMachineState.EDITABLE) {
            return EditOutcome.rejected("not_editable", this);
        }

        try {
            EditableMoldingModel next;
            if (command instanceof MoldingCommand.Undo) {
                if (this.undoHistory.isEmpty()) return EditOutcome.rejected("nothing_to_undo", this);
                next = this.undoHistory.removeFirst();
                pushHistory(this.redoHistory, this.model);
            } else if (command instanceof MoldingCommand.Redo) {
                if (this.redoHistory.isEmpty()) return EditOutcome.rejected("nothing_to_redo", this);
                next = this.redoHistory.removeFirst();
                pushHistory(this.undoHistory, this.model);
            } else {
                next = command.apply(this.model);
                if (MoldingProductTypes.isImprint(next.requestedType())) {
                    return EditOutcome.rejected("type_requires_imprinting", this);
                }
                if (MoldingModelBaker.bake(next).budgetExceeded()) {
                    return EditOutcome.rejected("model_too_complex", this);
                }
                pushHistory(this.undoHistory, this.model);
                this.redoHistory.clear();
            }
            this.applyModel(next, true);
            this.leaseExpiresAt = player.level().getGameTime() + LEASE_TICKS;
            return EditOutcome.accepted(this);
        } catch (RuntimeException exception) {
            AnvilcraftPlasticraft.LOGGER.debug("Rejected molding edit at {}", this.worldPosition, exception);
            return EditOutcome.rejected("invalid_command", this);
        }
    }

    public MachineOutcome toggleLock(long baseRevision) {
        if (baseRevision != this.revision) return MachineOutcome.rejected("stale_revision");
        if (this.printingDischargeOpen) return MachineOutcome.rejected("printing_output_pending");
        if (this.canImprint()) {
            return this.imprint();
        }
        return this.machineState == PlasticMoldingMachineState.EDITABLE
            ? this.requestLock()
            : this.unlock();
    }

    public MachineOutcome requestLock() {
        if (this.printingDischargeOpen) return MachineOutcome.rejected("printing_output_pending");
        if (this.machineState != PlasticMoldingMachineState.EDITABLE) {
            return MachineOutcome.rejected("already_locked");
        }
        return this.prepareCurrentModelForCycle();
    }

    private int findResourceSlot(MoldingResourceFilter filter) {
        for (int slot = RESOURCE_SLOT; slot <= RESOURCE_SLOT_2; slot++) {
            if (filter.matches(this.inventory.getItem(slot))) {
                return slot;
            }
        }
        return -1;
    }

    private MachineOutcome prepareCurrentModelForCycle() {
        if (this.formingMode() == MoldingFormingMode.IMPRINTING || MoldingProductTypes.isImprint(this.model.requestedType())) {
            return MachineOutcome.rejected("not_editable");
        }
        if (this.bakedModel.budgetExceeded()) {
            return MachineOutcome.rejected("model_too_complex");
        }
        if (this.bakedModel.analysis().empty()) return MachineOutcome.rejected("empty_model");
        boolean creativeOverride = this.findResourceSlot(MoldingResourceFilter.CREATIVE_GENERATOR) >= 0;
        int alloySlot = this.findResourceSlot(MoldingResourceFilter.MULTIPHASE_TRANSCENDIUM);
        MoldingFormingMode formingMode = this.formingMode();
        boolean printing = formingMode == MoldingFormingMode.PRINTING;
        if (MoldingProductTypes.requiresPrinting(this.model.requestedType()) && !printing) {
            return MachineOutcome.rejected("missing_printing_component");
        }
        if (!this.modelFitsWorkspace(formingMode) && !creativeOverride) {
            return MachineOutcome.rejected("model_too_large");
        }
        MoldingTypeValidation typeValidation = MoldingProductTypes.validate(
            this.model.requestedType(),
            this.model,
            this.bakedModel
        );
        boolean typeOverride = !typeValidation.valid() && (creativeOverride || alloySlot >= 0);
        if (!typeValidation.valid() && !typeOverride) {
            return MachineOutcome.rejected("type_" + typeValidation.reason());
        }
        try {
            MoldedPlasticData product = MoldedPlasticData.manufacture(
                this.model, this.bakedModel, this.stagingFluid(), this.batchFluidCapacity(), typeOverride, creativeOverride
            );
            product.plasticSurfaces();
            product.geometry();
        } catch (RuntimeException exception) {
            AnvilcraftPlasticraft.LOGGER.debug(
                "Rejected over-complex molding model at {}",
                this.worldPosition,
                exception
            );
            return MachineOutcome.rejected("model_too_complex");
        }
        if (typeOverride && !creativeOverride) {
            this.inventory.removeItem(alloySlot, 1);
            this.recordResourceEffect(alloySlot - RESOURCE_SLOT, MoldingResourceFilter.MULTIPHASE_TRANSCENDIUM);
        }
        this.typeOverrideCommitted = typeOverride;
        this.creativeOverrideLocked = creativeOverride;
        this.requiredClayBalls = printing ? 0 : this.bakedModel.analysis().clayBallRequirement();
        this.moldedClayBalls = 0;
        this.moldFillProgress = 0;
        this.cycleMode = this.selectedMode;
        this.cycleFormingMode = formingMode;
        this.compressedPrint = printing && this.hasSpaceOvercompressor()
            && MoldingModelBounds.all(this.model).filter(bounds -> bounds.fitsWorkspace() && !bounds.fitsPrintingWorkspace()).isPresent();
        this.printingPlan = printing ? MoldingPrintingPlan.create(this.model, this.bakedModel) : null;
        this.printingProgress = 0;
        this.printingTotal = printing ? this.printingPlan().size() : 0;
        this.printingMaterial = MeltLayers.EMPTY;
        this.printingMeltConsumed = 0;
        this.resetPrintingMotion();
        this.setMachineState(PlasticMoldingMachineState.WAITING_TO_LOCK);
        this.setWaitReason(MoldingWaitReason.NONE);
        return MachineOutcome.success();
    }

    public MachineOutcome unlock() {
        if (this.printingDischargeOpen) {
            return MachineOutcome.rejected("printing_output_pending");
        }
        if (this.machineState == PlasticMoldingMachineState.EDITABLE) {
            return MachineOutcome.rejected("not_locked");
        }
        if (this.machineState == PlasticMoldingMachineState.PROCESSING) {
            return MachineOutcome.rejected("processing");
        }
        if (this.cycleFormingMode == MoldingFormingMode.IMPRINTING) {
            this.endImprint();
            return MachineOutcome.success();
        }
        if (!this.returnBatchMelt()) {
            return MachineOutcome.rejected("drain_batch_first");
        }
        this.returnMoldedClay();
        this.requiredClayBalls = 0;
        this.moldFillProgress = 0;
        this.printingProgress = 0;
        this.printingTotal = 0;
        this.printingMaterial = MeltLayers.EMPTY;
        this.printingMeltConsumed = 0;
        this.resetPrintingMotion();
        this.typeOverrideCommitted = false;
        this.creativeOverrideLocked = false;
        this.setMachineState(PlasticMoldingMachineState.EDITABLE);
        this.setWaitReason(MoldingWaitReason.NONE);
        return MachineOutcome.success();
    }

    public MachineOutcome setProductionMode(MoldingProductionMode mode, long baseRevision) {
        if (baseRevision != this.revision) {
            return MachineOutcome.rejected("stale_revision");
        }
        if (this.selectedMode == mode) {
            return MachineOutcome.success();
        }
        this.selectedMode = mode;
        PlasticMoldingMachineState next = this.machineState;
        if (this.printingDischargeOpen) {
            this.cycleMode = mode;
            next = mode == MoldingProductionMode.CONTINUOUS
                ? PlasticMoldingMachineState.WAITING_NEXT_CYCLE
                : PlasticMoldingMachineState.EDITABLE;
        } else if (this.machineState == PlasticMoldingMachineState.EDITABLE) {
            this.cycleMode = mode;
        } else if (this.machineState == PlasticMoldingMachineState.WAITING_NEXT_CYCLE
            && mode != MoldingProductionMode.CONTINUOUS) {
            this.cycleMode = mode;
            this.cycleFormingMode = this.formingMode();
            next = PlasticMoldingMachineState.EDITABLE;
            this.setWaitReason(MoldingWaitReason.NONE);
        }
        if (next == this.machineState) {
            this.syncProductionState(false);
        } else {
            this.setMachineState(next);
        }
        return MachineOutcome.success();
    }

    public MachineOutcome setClayLimit(int limit, long baseRevision) {
        if (baseRevision != this.revision) return MachineOutcome.rejected("stale_revision");
        if (limit < CLAY_LIMIT_MIN || limit > CLAY_LIMIT_MAX) {
            return MachineOutcome.rejected("invalid_clay_limit");
        }
        if (this.clayLimit == limit) return MachineOutcome.success();
        this.clayLimit = limit;
        this.setChanged();
        return MachineOutcome.success();
    }

    public MachineOutcome setResourceFilter(MoldingResourceFilter filter, long baseRevision) {
        return this.setResourceFilter(0, filter, baseRevision);
    }

    public MachineOutcome setResourceFilter(int index, MoldingResourceFilter filter, long baseRevision) {
        if (baseRevision != this.revision) {
            return MachineOutcome.rejected("stale_revision");
        }
        if (filter == MoldingResourceFilter.SPACE_OVERCOMPRESSOR && !filter.selectable(this.formingMode())) {
            return MachineOutcome.rejected("missing_printing_component");
        }
        if (this.resourceFilters[index] != filter) {
            this.resourceFilters[index] = filter;
            this.setChanged();
        }
        return MachineOutcome.success();
    }

    public MachineOutcome setResourceLimit(int limit, long baseRevision) {
        return this.setResourceLimit(0, limit, baseRevision);
    }

    public MachineOutcome setResourceLimit(int index, int limit, long baseRevision) {
        if (baseRevision != this.revision) {
            return MachineOutcome.rejected("stale_revision");
        }
        if (limit < RESOURCE_LIMIT_MIN || limit > RESOURCE_LIMIT_MAX) {
            return MachineOutcome.rejected("invalid_resource_limit");
        }
        if (this.resourceLimits[index] != limit) {
            this.resourceLimits[index] = limit;
            this.setChanged();
        }
        return MachineOutcome.success();
    }

    public MachineOutcome applyMachineAction(
        ServerPlayer player,
        UUID sessionId,
        long baseRevision,
        MoldingMachineAction action,
        int value
    ) {
        if (!this.isWriter(player, sessionId)) return MachineOutcome.rejected("invalid_session");
        if (baseRevision != this.revision) return MachineOutcome.rejected("stale_revision");
        this.leaseExpiresAt = player.level().getGameTime() + LEASE_TICKS;
        try {
            return switch (action) {
                case ADD_PIGMENT -> this.addPigment(player, player.containerMenu.getCarried());
                case TOGGLE_LOCK -> this.toggleLock(baseRevision);
                case SET_MODE -> this.setProductionMode(MoldingProductionMode.fromProtocolId(value), baseRevision);
                case SET_CLAY_LIMIT -> this.setClayLimit(value, baseRevision);
                case SET_RESOURCE_FILTER, SET_RESOURCE_FILTER_2 -> this.setResourceFilter(
                    action == MoldingMachineAction.SET_RESOURCE_FILTER ? 0 : 1,
                    MoldingResourceFilter.fromProtocolId(value),
                    baseRevision
                );
                case SET_RESOURCE_LIMIT, SET_RESOURCE_LIMIT_2 -> this.setResourceLimit(
                    action == MoldingMachineAction.SET_RESOURCE_LIMIT ? 0 : 1, value, baseRevision
                );
                case TOGGLE_MELT_LIMIT -> this.toggleMeltLimit(player, value);
                case INTERACT_STAGING_FLUID -> this.interactWithCarriedFluid(player)
                    ? MachineOutcome.success()
                    : MachineOutcome.rejected("fluid_interaction_failed");
                case SET_FORMING_MODE -> MachineOutcome.success();
                default -> MachineOutcome.rejected("unsupported_machine_action");
            };
        } catch (IllegalArgumentException exception) {
            return MachineOutcome.rejected("invalid_machine_action");
        }
    }

    public MachineOutcome editImprint(ServerPlayer player, UUID sessionId, long baseRevision,
                                      ImprintPattern pattern, boolean wallpaper) {
        MachineOutcome access = this.validateBlueprintSession(player, sessionId, baseRevision);
        if (!access.accepted()) {
            return access;
        }
        if (!this.canImprint()) {
            return MachineOutcome.rejected("not_editable");
        }
        if (!this.imprintPattern.equals(pattern) && !this.allowsImprint(pattern, this.imprintPattern)) {
            return MachineOutcome.rejected("imprint_palette_locked");
        }
        this.imprintPattern = pattern.equals(ImprintPattern.EMPTY) ? ImprintPattern.EMPTY : pattern;
        this.imprintWallpaper = wallpaper;
        this.revision++;
        this.requestClientSync();
        return MachineOutcome.success();
    }

    private boolean canImprint() {
        return this.machineState == PlasticMoldingMachineState.EDITABLE && !this.printingDischargeOpen
            && this.imprintingComponentPresent();
    }

    private boolean allowsImprint(ImprintPattern pattern, @Nullable ImprintPattern previous) {
        FluidStack melt = this.stagingTank.getFluid();
        var material = PlasticMaterial.fromMelt(melt);
        return ImprintPalette.allows(pattern, previous, material.orElse(PlasticMaterial.UNIVERSAL),
            material.isPresent() ? PlasticMeltColor.get(melt) : null, this.pigmentMask());
    }

    public static @Nullable DyeColor imprintDyeColor(ItemStack stack) {
        if (!(stack.getItem() instanceof DyeItem)
            || !BuiltInRegistries.ITEM.getKey(stack.getItem()).getNamespace().equals("minecraft")) {
            return null;
        }
        return stack.get(DataComponents.DYE);
    }

    public boolean addPigmentFromStack(ServerPlayer player, UUID sessionId, ItemStack stack) {
        return this.heartbeat(player, sessionId) && this.addPigment(player, stack).accepted();
    }

    private MachineOutcome addPigment(ServerPlayer player, ItemStack stack) {
        var component = this.imprintingComponent();
        if (component == null || this.machineState != PlasticMoldingMachineState.EDITABLE || this.printingDischargeOpen) {
            return MachineOutcome.rejected("not_editable");
        }
        DyeColor color = imprintDyeColor(stack);
        if (color == null) {
            return MachineOutcome.rejected("imprint_missing_dye");
        }
        if (!component.addPigment(color)) {
            return MachineOutcome.rejected("imprint_duplicate_dye");
        }
        if (!player.hasInfiniteMaterials()) {
            stack.shrink(1);
        }
        this.requestClientSync();
        return MachineOutcome.success();
    }

    private MachineOutcome imprint() {
        if (this.machineState != PlasticMoldingMachineState.EDITABLE) {
            return MachineOutcome.rejected("not_editable");
        }
        return this.startImprint();
    }

    private MachineOutcome startImprint() {
        if (!(this.level instanceof ServerLevel server) || this.printingDischargeOpen || !this.imprintingComponentPresent()
            || (this.machineState != PlasticMoldingMachineState.EDITABLE
                && this.machineState != PlasticMoldingMachineState.WAITING_NEXT_CYCLE)) {
            return MachineOutcome.rejected("not_editable");
        }
        Direction front = this.getBlockState().getValue(PlasticMoldingChamberBlock.FACING);
        if (!PlasticMoldingChamberStructure.isComplete(server, this.worldPosition, front)) {
            return MachineOutcome.rejected("imprint_incomplete");
        }
        int amount = this.imprintPattern.meltCost();
        if (amount == 0) {
            return MachineOutcome.rejected("imprint_empty");
        }
        FluidStack melt = this.stagingTank.getFluid();
        if (melt.getAmount() < amount) {
            return MachineOutcome.rejected("imprint_missing_melt");
        }
        if (!this.allowsImprint(this.imprintPattern, null)) {
            return MachineOutcome.rejected("imprint_palette_locked");
        }
        var bounds = this.imprintPattern.croppedBounds();
        int totalTicks = Math.ceilDiv(ImprintCycle.DURATION, this.processingSpeedMultiplier());
        var cycle = new ImprintCycle(bounds.pattern(), bounds.originX(), bounds.originY(), this.imprintWallpaper,
            PlasticMaterial.fromMelt(melt).orElseThrow(), PlasticMeltColor.get(melt), server.getGameTime(), totalTicks);
        try (var tx = Transaction.openRoot()) {
            if (this.stagingTank.extract(0, FluidResource.of(melt), amount, tx) != amount) {
                return MachineOutcome.rejected("imprint_missing_melt");
            }
            tx.commit();
        }
        this.imprintCycle = cycle;
        this.cycleMode = this.selectedMode;
        this.cycleFormingMode = MoldingFormingMode.IMPRINTING;
        this.setWaitReason(MoldingWaitReason.PROCESSING);
        this.setMachineState(PlasticMoldingMachineState.PROCESSING);
        return MachineOutcome.success();
    }

    private void tickImprint(ServerLevel server, ImprintCycle cycle) {
        Direction front = this.getBlockState().getValue(PlasticMoldingChamberBlock.FACING);
        if (!this.imprintingComponentPresent()) {
            this.endImprint();
            return;
        }
        if (!PlasticMoldingChamberStructure.isComplete(server, this.worldPosition, front)) {
            // 跨区块时，必须等整个加工区域加载后才能判定结构损坏。
            if (PlasticMoldingChamberStructure.regionPositions(this.worldPosition, front).stream().allMatch(server::isLoaded)) {
                this.endImprint();
            }
            return;
        }
        long elapsed = server.getGameTime() - cycle.startGameTime();
        int liftTick = Math.max(1, Math.round((float) ImprintCycle.LIFT_END * cycle.totalTicks() / ImprintCycle.DURATION));
        if (elapsed == liftTick || elapsed == liftTick + Math.max(1, cycle.totalTicks() / 20)) {
            this.releaseImprintParticles(server, cycle, front);
        }
        if (elapsed < cycle.totalTicks()) {
            return;
        }
        var output = Vec3.atCenterOf(this.worldPosition).add(0, 1, 0).relative(front, 0.75);
        var product = new ItemEntity(server, output.x, output.y, output.z, cycle.product());
        product.setDeltaMovement(front.getStepX() * 0.1, 0.08, front.getStepZ() * 0.1);
        product.setDefaultPickUpDelay();
        if (server.addFreshEntity(product)) {
            MoldingCycleFeedback.success(server, this.worldPosition);
            if (this.selectedMode == MoldingProductionMode.CONTINUOUS && this.imprintingComponentPresent()) {
                this.imprintCycle = null;
                this.cycleMode = MoldingProductionMode.CONTINUOUS;
                this.setWaitReason(MoldingWaitReason.NONE);
                this.setMachineState(PlasticMoldingMachineState.WAITING_NEXT_CYCLE);
            } else {
                this.endImprint();
            }
        }
    }

    private void releaseImprintParticles(ServerLevel server, ImprintCycle cycle, Direction front) {
        var bed = Vec3.atBottomCenterOf(this.worldPosition.relative(front.getOpposite(), 2)).add(0, 0.30, 0);
        var right = PlasticMoldingChamberStructure.right(front);
        var random = server.getRandom();
        double pixel = ImprintCycle.PLATEN_PIXEL / 16d;
        for (int i = 0; i < 6; i++) {
            double x = cycle.originX() + random.nextDouble() * cycle.cropped().width() - ImprintPattern.SIZE * 0.5;
            double y = cycle.originY() + random.nextDouble() * cycle.cropped().height() - ImprintPattern.SIZE * 0.5;
            var point = bed.relative(right, x * pixel).relative(front, y * pixel);
            // 数量为零的粒子包会把三个分量作为单颗粒子的初速度，保留向上的速度。
            server.sendParticles(i == 0 ? ParticleTypes.PORTAL : ParticleTypes.REVERSE_PORTAL, point.x, point.y, point.z,
                0, random.triangle(0, 0.01), 0.02 + 0.03 * random.nextDouble(), random.triangle(0, 0.01), 1);
        }
    }

    private void endImprint() {
        this.imprintCycle = null;
        this.cycleMode = this.selectedMode;
        this.cycleFormingMode = this.formingMode();
        this.setWaitReason(MoldingWaitReason.NONE);
        this.setMachineState(PlasticMoldingMachineState.EDITABLE);
    }

    private boolean interactWithCarriedFluid(ServerPlayer player) {
        ItemStack carried = player.containerMenu.getCarried();
        if (carried.isEmpty()) return false;
        var access = (player.hasInfiniteMaterials() ? ItemAccess.forInfiniteMaterials(player, carried)
            : ItemAccess.forPlayerCursor(player, player.containerMenu)).oneByOne();
        var container = access.getCapability(Capabilities.Fluid.ITEM);
        if (container == null) return false;
        FluidResource fluid;
        boolean pickup;
        try (var tx = Transaction.openRoot()) {
            var moved = ResourceHandlerUtil.moveFirst(this.stagingTank, container, resource -> true, Integer.MAX_VALUE, tx);
            pickup = moved != null;
            if (!pickup) {
                moved = ResourceHandlerUtil.moveFirst(container, this.stagingTank, resource -> true, Integer.MAX_VALUE, tx);
            }
            if (moved == null) {
                return false;
            }
            fluid = moved.resource();
            tx.commit();
        }
        FluidUtil.triggerSoundAndGameEvent(fluid, player.level(), player.position(), player, pickup);
        player.containerMenu.broadcastChanges();
        return true;
    }

    public MachineOutcome validateBlueprintSession(
        ServerPlayer player,
        UUID sessionId,
        long baseRevision
    ) {
        if (!this.isWriter(player, sessionId)) return MachineOutcome.rejected("invalid_session");
        if (baseRevision != this.revision) return MachineOutcome.rejected("stale_revision");
        this.leaseExpiresAt = player.level().getGameTime() + LEASE_TICKS;
        return MachineOutcome.success();
    }

    public MachineOutcome replaceEditableModel(EditableMoldingModel replacement, long baseRevision) {
        if (baseRevision != this.revision) return MachineOutcome.rejected("stale_revision");
        if (this.formingMode() == MoldingFormingMode.IMPRINTING || MoldingProductTypes.isImprint(replacement.requestedType())) {
            return MachineOutcome.rejected("not_editable");
        }
        if (this.machineState != PlasticMoldingMachineState.EDITABLE) {
            return MachineOutcome.rejected("not_editable");
        }
        if (this.moldedClayBalls != 0) return MachineOutcome.rejected("reserved_clay");
        if (this.formingFluidAmount() != 0) return MachineOutcome.rejected("drain_batch_first");
        try {
            if (MoldingModelBaker.bake(replacement).budgetExceeded()) {
                return MachineOutcome.rejected("model_too_complex");
            }
            this.undoHistory.clear();
            this.redoHistory.clear();
            this.applyModel(replacement, true);
            return MachineOutcome.success();
        } catch (RuntimeException exception) {
            AnvilcraftPlasticraft.LOGGER.debug("Rejected molding model replacement at {}", this.worldPosition, exception);
            return MachineOutcome.rejected("invalid_model");
        }
    }

    public Optional<MoldingProcessSnapshot> beginProcessing() {
        if (this.cycleFormingMode != MoldingFormingMode.CASTING || this.formingMode() != MoldingFormingMode.CASTING
            || MoldingProductTypes.requiresPrinting(this.model.requestedType())) {
            return Optional.empty();
        }
        return this.beginProcessingTransaction();
    }

    private Optional<MoldingProcessSnapshot> beginProcessingTransaction() {
        if (this.printingDischargeOpen
            || this.machineState != PlasticMoldingMachineState.PROCESS_READY
            || !this.structureComplete
            || !this.creativeOverrideLocked && this.formingFluidAmount() < this.requiredProcessMelt()
            || this.cycleFormingMode == MoldingFormingMode.PRINTING && !this.printingComponentPresent()
            || !this.hasWorkingEnergy()) {
            return Optional.empty();
        }
        int creativeSlot = this.findResourceSlot(MoldingResourceFilter.CREATIVE_GENERATOR);
        if (this.creativeOverrideLocked && creativeSlot < 0) {
            return Optional.empty();
        }
        MoldingProcessSnapshot snapshot = new MoldingProcessSnapshot(
            this.revision,
            this.model,
            this.bakedModel,
            this.batchLayers(),
            this.moldedClayBalls,
            this.cycleMode,
            this.cycleFormingMode,
            this.typeOverrideCommitted,
            this.creativeOverrideLocked,
            this.printingProgress,
            this.printingTotal
        );
        if (!this.consumeWorkingEnergy()) {
            return Optional.empty();
        }
        if (this.creativeOverrideLocked) {
            this.inventory.removeItem(creativeSlot, 1);
            this.recordResourceEffect(creativeSlot - RESOURCE_SLOT, MoldingResourceFilter.CREATIVE_GENERATOR);
        }
        this.processingSnapshot = snapshot;
        this.printingProgress = snapshot.printingProgress();
        this.printingTotal = snapshot.printingTotal();
        if (snapshot.formingMode() == MoldingFormingMode.PRINTING) {
            this.printingMaterial = snapshot.batchLayers();
            this.printingMeltConsumed = 0;
            this.resetPrintingMotion();
        }
        this.setMachineState(PlasticMoldingMachineState.PROCESSING);
        this.setWaitReason(MoldingWaitReason.PROCESSING);
        return Optional.of(snapshot);
    }

    public Optional<MoldingProcessSnapshot> activeProcessingSnapshot() {
        return Optional.ofNullable(this.processingSnapshot);
    }

    public void rejectPrintingOutput(MoldingProcessSnapshot snapshot) {
        if (this.abortProcessing(snapshot)) {
            this.printingProgress = 0;
            this.setWaitReason(MoldingWaitReason.INVALID_MODEL);
            this.syncProductionState(false);
        }
    }

    public void waitForPrintingOutput() {
        if (this.isPrintingProcess() && this.printingProgress >= this.printingTotal) {
            this.setWaitReason(MoldingWaitReason.REGION_BLOCKED);
        }
    }

    public boolean advancePrintingTick() {
        if (!this.isPrintingProcess() || this.processingSnapshot == null) {
            return false;
        }
        int speed = this.processingSpeedMultiplier();
        int initialConsumption = this.printingMeltConsumed;
        MoldingPrinterMotion previousMotion = this.printingMotion;
        if (this.printingMotionStepsRemaining > 0 && speed != this.lastProcessingSpeed && this.level != null) {
            long now = this.level.getGameTime();
            // 装卸超算时从画面上的当前位置继续，已走过的工作步不再计入余程。
            this.printingMotion = new MoldingPrinterMotion(previousMotion.position(now), previousMotion.to(), now,
                Math.ceilDiv(this.printingMotionStepsRemaining, speed));
        }
        MoldingPrinterMotion motionAtStart = this.printingMotion;
        boolean finished = false;
        for (int step = 0; step < speed; step++) {
            finished = this.advancePrintingStep(this.printingMeltConsumed == initialConsumption);
            if (finished || this.waitReason != MoldingWaitReason.PROCESSING) {
                break;
            }
        }
        if (motionAtStart != this.printingMotion && this.printingMotionStepsRemaining > 0) {
            MoldingPrinterMotion motion = this.printingMotion;
            int distance = MoldingPrinterMotion.travelTicks(motion.from(), motion.to(), 1);
            int advanced = distance - this.printingMotionStepsRemaining;
            if (advanced > 0) {
                // 本刻的剩余工作步已进入下一段，客户端从实际走到的位置插值余程。
                double elapsed = (double) advanced * motion.durationTicks() / distance;
                this.printingMotion = new MoldingPrinterMotion(
                    motion.position(motion.startGameTime() + elapsed), motion.to(), motion.startGameTime(),
                    Math.ceilDiv(this.printingMotionStepsRemaining, speed)
                );
            }
        }
        if (previousMotion != this.printingMotion) {
            this.syncPrinterMotion();
        }
        return finished;
    }

    private boolean advancePrintingStep(boolean chargeEnergy) {
        if (this.printingProgress >= this.printingTotal
            && this.printingMotionPhase == MoldingPrintingMotionPhase.IDLE) {
            if (this.printingMotion.to().equals(MoldingPrinterMotion.DEFAULT_POSITION)) {
                return true;
            }
            this.startPrintingMotion(MoldingPrintingMotionPhase.RETURNING, MoldingPrinterMotion.DEFAULT_POSITION);
            return false;
        }
        if (this.printingMotionPhase == MoldingPrintingMotionPhase.RETURNING) {
            if (!this.advancePrintingMotion()) {
                return false;
            }
            this.completePrintingMotion(MoldingPrintingMotionPhase.IDLE);
            return true;
        }
        if (this.printingProgress >= this.printingTotal) {
            return false;
        }
        MoldingVec3 target = printingPosition(this.printingPlan().voxelAt(this.printingProgress));
        if (this.printingMotionPhase == MoldingPrintingMotionPhase.IDLE) {
            this.startPrintingMotion(MoldingPrintingMotionPhase.MOVING_TO_VOXEL, target);
            return false;
        }
        if (this.printingMotionPhase == MoldingPrintingMotionPhase.MOVING_TO_VOXEL) {
            if (!this.advancePrintingMotion()) {
                return false;
            }
            this.completePrintingMotion(MoldingPrintingMotionPhase.PRINTING_VOXEL);
        }
        if (this.printingMotionPhase != MoldingPrintingMotionPhase.PRINTING_VOXEL) {
            return false;
        }
        Plastic3DPrintingComponentBlockEntity component = this.printingComponent();
        if (component == null) {
            this.setWaitReason(MoldingWaitReason.MISSING_PRINTING_COMPONENT);
            return false;
        }
        int requiredMelt = this.requiredProcessMelt();
        int nextProgress = this.printingProgress + 1;
        int targetConsumed = (int) Math.ceil((double) nextProgress * requiredMelt / this.printingTotal);
        int remainingConsumption = targetConsumed - this.printingMeltConsumed;
        int consumption = Math.min(PRINTING_CONSUMPTION_RATE, remainingConsumption);
        FluidStack simulated = FluidStack.EMPTY;
        if (!this.creativeOverrideLocked && consumption > 0) {
            simulated = component.consumeForPrinting(
                consumption,
                FluidTransfer.SIMULATE
            );
            if (simulated.getAmount() != consumption
                || !this.printingMaterial.matchesAt(this.printingMeltConsumed, simulated)) {
                this.setWaitReason(MoldingWaitReason.MOLD_READY);
                return false;
            }
        }
        if (chargeEnergy && consumption > 0 && !this.consumeWorkingEnergy()) {
            this.setWaitReason(MoldingWaitReason.MISSING_POWER);
            return false;
        }
        if (!this.creativeOverrideLocked && consumption > 0) {
            FluidStack consumed = component.consumeForPrinting(
                consumption,
                FluidTransfer.EXECUTE
            );
            if (consumed.getAmount() != consumption
                || !FluidStack.isSameFluidSameComponents(simulated, consumed)) {
                if (chargeEnergy) {
                    this.energy += MoldingPowerBridge.energyPerWorkingTick();
                }
                this.setWaitReason(MoldingWaitReason.MOLD_READY);
                return false;
            }
        }
        this.printingMeltConsumed = Math.min(requiredMelt, this.printingMeltConsumed + consumption);
        if (this.printingMeltConsumed < targetConsumed) {
            this.setWaitReason(MoldingWaitReason.PROCESSING);
            return false;
        }
        this.printingProgress = nextProgress;
        this.setWaitReason(MoldingWaitReason.PROCESSING);
        if (this.printingProgress < this.printingTotal) {
            this.startPrintingMotion(
                MoldingPrintingMotionPhase.MOVING_TO_VOXEL,
                printingPosition(this.printingPlan().voxelAt(this.printingProgress))
            );
        } else {
            this.startPrintingMotion(MoldingPrintingMotionPhase.RETURNING, MoldingPrinterMotion.DEFAULT_POSITION);
        }
        return false;
    }

    private void startPrintingMotion(MoldingPrintingMotionPhase phase, MoldingVec3 target) {
        if (this.level == null) {
            return;
        }
        long now = this.level.getGameTime();
        MoldingVec3 from = this.printingMotion.position(now);
        this.printingMotionPhase = phase;
        this.printingMotion = MoldingPrinterMotion.between(from, target, now, this.processingSpeedMultiplier());
        // 服务端按普通工作步计距离，客户端按游戏刻插值，避免两个时钟重复应用倍率。
        this.printingMotionStepsRemaining = MoldingPrinterMotion.travelTicks(from, target, 1);
    }

    private void completePrintingMotion(MoldingPrintingMotionPhase nextPhase) {
        this.printingMotion = MoldingPrinterMotion.stationary(
            this.printingMotion.to(),
            this.level == null ? 0L : this.level.getGameTime()
        );
        this.printingMotionPhase = nextPhase;
        this.printingMotionStepsRemaining = 0;
    }

    private void resetPrintingMotion() {
        long gameTime = this.level == null ? 0L : this.level.getGameTime();
        this.printingMotionPhase = MoldingPrintingMotionPhase.IDLE;
        this.printingMotion = MoldingPrinterMotion.stationary(MoldingPrinterMotion.DEFAULT_POSITION, gameTime);
        this.printingMotionStepsRemaining = 0;
    }

    private boolean advancePrintingMotion() {
        if (this.printingMotionStepsRemaining > 0) {
            this.printingMotionStepsRemaining--;
        }
        return this.printingMotionStepsRemaining == 0;
    }

    private void reconcilePrintingMotionTime() {
        if (this.level == null || this.printingMotionStepsRemaining == 0) {
            return;
        }
        long elapsed = Math.max(0L, this.level.getGameTime() - this.printingMotion.startGameTime());
        int duration = this.printingMotion.durationTicks();
        int remaining = Math.clamp((duration - Math.min(elapsed, duration)) * this.lastProcessingSpeed, 0, Integer.MAX_VALUE);
        this.printingMotionStepsRemaining = Math.min(this.printingMotionStepsRemaining, remaining);
    }

    private void syncPrinterMotion() {
        this.setChanged();
        if (!(this.level instanceof ServerLevel serverLevel)) return;
        PacketDistributor.sendToPlayersTrackingChunk(
            serverLevel,
            ChunkPos.containing(this.worldPosition),
            new MoldingPrinterMotionPacket(
                this.worldPosition,
                this.printingMotionPhase,
                this.printingMotion,
                this.printingProgress
            )
        );
    }

    private MoldingVec3 printingPosition(MoldingPrintingVoxel voxel) {
        if (this.compressedPrint) {
            return new MoldingVec3(
                MoldingModelBounds.PRINTING_WORKSPACE_HORIZONTAL_MIN + Math.floor(voxel.x() * MoldingModelBounds.PRINT_SCALE),
                MoldingModelBounds.PRINTING_WORKSPACE_VERTICAL_MIN + Math.floor(voxel.y() * MoldingModelBounds.PRINT_SCALE),
                MoldingModelBounds.PRINTING_WORKSPACE_HORIZONTAL_MIN + Math.floor(voxel.z() * MoldingModelBounds.PRINT_SCALE)
            );
        }
        return new MoldingVec3(voxel.x(), voxel.y(), voxel.z());
    }

    public boolean finishProcessing(MoldingProcessSnapshot snapshot, boolean success) {
        if (!success) return this.abortProcessing(snapshot);
        boolean printing = snapshot.formingMode() == MoldingFormingMode.PRINTING;
        if (!this.isActiveProcessingSnapshot(snapshot)
            || printing && (this.printingProgress < this.printingTotal
                || this.printingMeltConsumed < this.requiredProcessMelt())
            || snapshot.modelRevision() != this.revision
            || !snapshot.bakedModel().modelHash().equals(this.bakedModel.modelHash())
            || snapshot.moldedClayBalls() != this.moldedClayBalls
            || snapshot.cycleMode() != this.cycleMode
            || snapshot.formingMode() != this.cycleFormingMode
            || snapshot.typeOverride() != this.typeOverrideCommitted
            || snapshot.creativeOverride() != this.creativeOverrideLocked
            || printing && !snapshot.batchLayers().equals(this.printingMaterial)
            || !printing && !snapshot.batchLayers().equals(this.batchTank.layers())) {
            return false;
        }
        this.processingSnapshot = null;
        if (!printing && !snapshot.creativeOverride()) {
            this.batchTank.setLayers(MeltLayers.EMPTY);
        }
        this.moldedClayBalls = 0;
        this.requiredClayBalls = 0;
        this.moldFillProgress = 0;
        this.printingProgress = 0;
        this.printingTotal = 0;
        this.printingMaterial = MeltLayers.EMPTY;
        this.printingMeltConsumed = 0;
        this.resetPrintingMotion();
        this.typeOverrideCommitted = false;
        this.creativeOverrideLocked = false;
        MoldingProductionMode completedMode = this.selectedMode;
        this.cycleMode = this.selectedMode;
        this.cycleFormingMode = this.formingMode();
        this.setMachineState(completedMode == MoldingProductionMode.CONTINUOUS
            ? PlasticMoldingMachineState.WAITING_NEXT_CYCLE
            : PlasticMoldingMachineState.EDITABLE);
        this.setWaitReason(completedMode == MoldingProductionMode.CONTINUOUS
            ? MoldingWaitReason.WAITING_FOR_CLEAR_REGION
            : MoldingWaitReason.NONE);
        return true;
    }

    public boolean openPrintingDischarge(Entity product) {
        if (this.printingDischargeOpen || !product.isAlive()) return false;
        this.compressedPrint = this.compressedPrint && product instanceof UniversalPlasticEntity;
        this.printingDischargeProductId = product.getUUID();
        this.setPrintingDischargeOpen(true);
        this.setPrintingDoorState(MoldingPrintingDoorState.OPENING);
        if (product instanceof UniversalPlasticEntity plastic) {
            plastic.holdForPrinting(this.printingDoorDuration);
        }
        this.setWaitReason(MoldingWaitReason.PRINTING_OUTPUT_PENDING);
        return true;
    }

    /** 事务提交失败时恢复冻结批次；暂存罐和加工期间的外部输入不受影响。 */
    public boolean abortProcessing(MoldingProcessSnapshot snapshot) {
        if (!this.isActiveProcessingSnapshot(snapshot)) return false;
        if (!snapshot.creativeOverride()) {
            if (snapshot.formingMode() == MoldingFormingMode.PRINTING) {
                Plastic3DPrintingComponentBlockEntity component = this.printingComponent();
                if (component == null) return false;
                component.tank().setLayers(snapshot.batchLayers());
            } else {
                this.batchTank.setLayers(snapshot.batchLayers());
            }
        }
        this.moldedClayBalls = snapshot.moldedClayBalls();
        this.requiredClayBalls = Math.max(this.requiredClayBalls, this.moldedClayBalls);
        this.cycleMode = snapshot.cycleMode();
        this.cycleFormingMode = snapshot.formingMode();
        this.printingProgress = snapshot.printingProgress();
        this.printingTotal = snapshot.printingTotal();
        this.printingMaterial = MeltLayers.EMPTY;
        this.printingMeltConsumed = 0;
        this.resetPrintingMotion();
        this.energy = Math.min(
            MoldingPowerBridge.capacity(),
            this.energy + MoldingPowerBridge.energyPerWorkingTick()
        );
        this.processingSnapshot = null;
        this.updateReadyState();
        return true;
    }

    private boolean isActiveProcessingSnapshot(MoldingProcessSnapshot snapshot) {
        MoldingProcessSnapshot active = this.processingSnapshot;
        return this.machineState == PlasticMoldingMachineState.PROCESSING
            && active != null
            && snapshot.modelRevision() == active.modelRevision()
            && snapshot.bakedModel().modelHash().equals(active.bakedModel().modelHash())
            && snapshot.moldedClayBalls() == active.moldedClayBalls()
            && snapshot.cycleMode() == active.cycleMode()
            && snapshot.formingMode() == active.formingMode()
            && snapshot.typeOverride() == active.typeOverride()
            && snapshot.creativeOverride() == active.creativeOverride()
            && snapshot.batchLayers().equals(active.batchLayers());
    }

    public void applyClientSnapshot(long newRevision, EditableMoldingModel newModel) {
        if (newRevision < this.revision) return;
        this.model = newModel;
        this.bakedModel = MoldingModelBaker.bake(newModel);
        this.printingPlan = null;
        this.batchTank.setCapacity(this.bakedModel.analysis().minimumMeltMillibuckets());
        this.revision = newRevision;
    }

    public boolean applyClientDelta(long baseRevision, long newRevision, MoldingCommand command) {
        if (this.revision != baseRevision || newRevision != baseRevision + 1L) return false;
        try {
            EditableMoldingModel next = command.apply(this.model);
            this.model = next;
            this.bakedModel = MoldingModelBaker.bake(next);
            this.printingPlan = null;
            this.batchTank.setCapacity(this.bakedModel.analysis().minimumMeltMillibuckets());
            this.revision = newRevision;
            return true;
        } catch (RuntimeException exception) {
            return false;
        }
    }

    public void dropContents() {
        if (this.level == null || this.level.isClientSide()) return;
        if (this.printingDischargeOpen && this.level instanceof ServerLevel server) {
            if (this.findPrintingDischargeProduct(server) instanceof UniversalPlasticEntity product) {
                product.releaseFromPrinter();
                product.setExpansionDoor(null);
            }
        }
        for (int slot = 0; slot < this.inventory.getContainerSize(); slot++) {
            ItemStack stack = this.inventory.getItem(slot);
            while (!stack.isEmpty()) {
                Containers.dropItemStack(this.level, this.worldPosition.getX(), this.worldPosition.getY(), this.worldPosition.getZ(),
                    stack.split(stack.getMaxStackSize()));
            }
        }
        this.inventory.clearContent();
        this.dropClayInRegion(this.moldedClayBalls);
        this.moldedClayBalls = 0;
        this.requiredClayBalls = 0;
        this.stagingTank.setLayers(MeltLayers.EMPTY);
        this.batchTank.setLayers(MeltLayers.EMPTY);
        this.energy = 0;
        this.printingProgress = 0;
        this.printingTotal = 0;
        this.printingMaterial = MeltLayers.EMPTY;
        this.printingMeltConsumed = 0;
        this.resetPrintingMotion();
        this.printingDischargeOpen = false;
        this.printingDoorState = MoldingPrintingDoorState.CLOSED;
        this.printingDoorStartGameTime = 0L;
        this.printingDoorTicksRemaining = 0;
        this.printingDischargeProductId = null;
        this.processingSnapshot = null;
        this.imprintCycle = null;
        this.typeOverrideCommitted = false;
        this.creativeOverrideLocked = false;
    }

    @Override
    public int getInputPower() {
        return this.energy < MoldingPowerBridge.capacity() ? MoldingPowerBridge.RATED_POWER_KW : 0;
    }

    @Override
    public @Nullable Level getCurrentLevel() {
        return this.level;
    }

    @Override
    public BlockPos getPos() {
        return this.worldPosition;
    }

    @Override
    public void setGrid(@Nullable PowerGrid grid) {
        this.grid = grid;
    }

    @Override
    public @Nullable PowerGrid getGrid() {
        return this.grid;
    }

    @Override
    public List<Component> anvilcraft$getTooltip() {
        List<Component> lines = new ArrayList<>();
        MoldingFormingMode displayedMode = this.isLocked()
            ? this.cycleFormingMode
            : this.formingMode();
        lines.add(Component.translatable(
            "tooltip.anvilcraftplasticraft.molding.state",
            Component.translatable("screen.anvilcraftplasticraft.molding.state." + this.machineState.getSerializedName())
        ).withStyle(ChatFormatting.BLUE));
        lines.add(Component.translatable(
            "tooltip.anvilcraftplasticraft.molding.energy",
            this.energy,
            MoldingPowerBridge.capacity(),
            MoldingPowerBridge.RATED_POWER_KW
        ).withStyle(ChatFormatting.GRAY));
        lines.add(Component.translatable(
            displayedMode == MoldingFormingMode.PRINTING
                ? "tooltip.anvilcraftplasticraft.molding.printing_fluids"
                : "tooltip.anvilcraftplasticraft.molding.fluids",
            UnitUtil.fluidUnit(this.stagingTank.getFluidAmount(), false),
            UnitUtil.fluidUnit(STAGING_TANK_CAPACITY, false),
            UnitUtil.fluidUnit(this.formingFluidAmount(), false),
            UnitUtil.fluidUnit(this.batchFluidCapacity(), false)
        ).withStyle(ChatFormatting.GRAY));
        lines.add(Component.translatable(
            "screen.anvilcraftplasticraft.molding.forming",
            Component.translatable(
                "screen.anvilcraftplasticraft.molding.forming." + displayedMode.getSerializedName()
            )
        ).withStyle(ChatFormatting.GRAY));
        if (displayedMode == MoldingFormingMode.PRINTING) {
            lines.add(Component.translatable(
                "tooltip.anvilcraftplasticraft.molding.printing_rates",
                PRINTING_PUMP_RATE * this.lastProcessingSpeed,
                PRINTING_CONSUMPTION_RATE * this.lastProcessingSpeed
            ).withStyle(ChatFormatting.GRAY));
        }
        if (displayedMode == MoldingFormingMode.CASTING) {
            lines.add(Component.translatable(
                "tooltip.anvilcraftplasticraft.molding.clay",
                this.inventory.getItem(CLAY_SLOT).getCount(),
                this.moldedClayBalls,
                this.requiredClayBalls
            ).withStyle(ChatFormatting.GRAY));
        } else if (this.printingTotal > 0) {
            lines.add(Component.translatable(
                "screen.anvilcraftplasticraft.molding.printing_progress",
                this.printingProgress,
                this.printingTotal
            ).withStyle(ChatFormatting.GRAY));
        }
        return lines;
    }

    private boolean hasRedstoneSignal(Level level) {
        if (level.hasNeighborSignal(this.worldPosition)) {
            return true;
        }
        BlockPos top = this.worldPosition.above();
        BlockState component = level.getBlockState(top);
        return (component.is(PlasticraftBlocks.PLASTIC_3D_PRINTING_COMPONENT.get())
            || component.is(PlasticraftBlocks.PLASTIC_IMPRINTING_COMPONENT.get())) && level.hasNeighborSignal(top);
    }

    private void tickRedstone(Level level) {
        boolean powered = this.hasRedstoneSignal(level);
        boolean rising = powered && !this.redstonePowered;
        if (powered != this.redstonePowered) {
            this.redstonePowered = powered;
            this.setChanged();
        }
        if (rising
            && this.selectedMode == MoldingProductionMode.REDSTONE
            && this.machineState == PlasticMoldingMachineState.EDITABLE
            && !this.printingDischargeOpen) {
            if (this.canImprint()) {
                this.imprint();
            } else {
                this.requestLock();
            }
        }
    }

    private boolean tickPrintingDischarge() {
        if (!this.printingDischargeOpen) return false;
        this.setWaitReason(MoldingWaitReason.PRINTING_OUTPUT_PENDING);
        if (!(this.level instanceof ServerLevel serverLevel)) return true;
        if (this.printingDoorState == MoldingPrintingDoorState.OPENING) {
            if (!this.printingDoorAnimationComplete()) return true;
            if (this.findPrintingDischargeProduct(serverLevel) instanceof UniversalPlasticEntity product) {
                product.releaseFromPrinter();
            }
            this.setPrintingDoorState(MoldingPrintingDoorState.OPEN);
            return true;
        }
        if (this.printingDoorState == MoldingPrintingDoorState.CLOSING) {
            if (!this.printingDoorAnimationComplete()) return true;
            this.printingDischargeProductId = null;
            this.printingDoorState = MoldingPrintingDoorState.CLOSED;
            this.printingDoorTicksRemaining = 0;
            this.setPrintingDischargeOpen(false);
            if (this.machineState == PlasticMoldingMachineState.WAITING_NEXT_CYCLE) {
                this.setWaitReason(MoldingWaitReason.WAITING_FOR_CLEAR_REGION);
            } else {
                this.setWaitReason(MoldingWaitReason.NONE);
            }
            MoldingCycleFeedback.success(serverLevel, this.worldPosition);
            return true;
        }
        Entity product = this.findPrintingDischargeProduct(serverLevel);
        if (product == null && !this.regionEntitiesLoaded(serverLevel)) {
            return true;
        }
        if (product != null && this.isInsideFormingRegion(product)) {
            return true;
        }
        if (product instanceof UniversalPlasticEntity plastic) {
            plastic.setExpansionDoor(null);
        }
        this.setPrintingDoorState(MoldingPrintingDoorState.CLOSING);
        return true;
    }

    private @Nullable Entity findPrintingDischargeProduct(ServerLevel level) {
        if (this.printingDischargeProductId == null) return null;
        Entity product = level.getEntity(this.printingDischargeProductId);
        return product != null && product.isAlive() ? product : null;
    }

    private boolean regionEntitiesLoaded(ServerLevel server) {
        BlockPos center = this.worldPosition.relative(this.getBlockState().getValue(PlasticMoldingChamberBlock.FACING).getOpposite(), 2);
        for (int x = (center.getX() - 1) >> 4; x <= (center.getX() + 1) >> 4; x++) {
            for (int z = (center.getZ() - 1) >> 4; z <= (center.getZ() + 1) >> 4; z++) {
                if (!server.areEntitiesLoaded(ChunkPos.pack(x, z))) {
                    return false;
                }
            }
        }
        return true;
    }

    private boolean isInsideFormingRegion(Entity product) {
        AABB bounds = PlasticMoldingChamberStructure.regionBounds(
            this.worldPosition,
            this.getBlockState().getValue(PlasticMoldingChamberBlock.FACING)
        );
        return product.getBoundingBox().intersects(bounds);
    }

    private void setPrintingDischargeOpen(boolean open) {
        if (this.printingDischargeOpen == open) return;
        this.printingDischargeOpen = open;
        this.syncProductionState(true);
    }

    private void setPrintingDoorState(MoldingPrintingDoorState state) {
        if (this.level == null) return;
        this.printingDoorState = state;
        this.printingDoorStartGameTime = this.level.getGameTime();
        this.printingDoorDuration = Math.max(1, PRINTING_DOOR_ANIMATION_TICKS / this.processingSpeedMultiplier());
        this.printingDoorTicksRemaining = switch (state) {
            case OPENING, CLOSING -> this.printingDoorDuration;
            case CLOSED, OPEN -> 0;
        };
        this.syncProductionState(false);
    }

    private boolean printingDoorAnimationComplete() {
        if (this.printingDoorTicksRemaining > 0) this.printingDoorTicksRemaining--;
        return this.printingDoorTicksRemaining == 0;
    }

    private void reconcilePrintingDoorTime() {
        if (this.level == null || this.printingDoorTicksRemaining == 0) return;
        long elapsed = Math.max(0L, this.level.getGameTime() - this.printingDoorStartGameTime);
        this.printingDoorTicksRemaining = Math.max(
            0,
            this.printingDoorDuration - (int) Math.min(Integer.MAX_VALUE, elapsed)
        );
    }

    private boolean tickGridCharging() {
        if (!this.isGridWorking() || this.getInputPower() == 0) {
            return false;
        }
        int accepted = Math.min(
            MoldingPowerBridge.energyPerWorkingTick(),
            MoldingPowerBridge.capacity() - this.energy
        );
        if (accepted <= 0) {
            return false;
        }
        this.energy += accepted;
        this.setChanged();
        return true;
    }

    private void tickResourceSlot() {
        for (int index = 0; index < this.resourceFilters.length; index++) {
            this.tickResourceSlot(index);
        }
    }

    private void tickResourceSlot(int index) {
        ItemStack input = this.inventory.getItem(RESOURCE_SLOT + index);
        if (input.isEmpty() || isCreativeGenerator(input) || isMultiphaseTranscendium(input)
            || isSpacetimeSupercomputer(input) || MoldingResourceFilter.SPACE_OVERCOMPRESSOR.matches(input)) {
            return;
        }
        if (this.tryEmptyResourceFluidContainer(index, input)) {
            this.recordResourceEffect(index, MoldingResourceFilter.PLASTIC_MELT);
            return;
        }

        int capacitorEnergy = capacitorEnergy(input);
        if (capacitorEnergy <= 0 || MoldingPowerBridge.capacity() - this.energy < capacitorEnergy) {
            return;
        }
        if (!(input.getItem() instanceof IFullCapacitor capacitor)) {
            return;
        }
        ItemStack emptyCapacitor = capacitor.getEmpty(input.copyWithCount(1));
        MoldingResourceFilter kind = input.getItem() instanceof SuperCapacitorItem
            ? MoldingResourceFilter.SUPER_CAPACITOR : MoldingResourceFilter.CAPACITOR;
        this.energy += capacitorEnergy;
        this.finishResourceInput(index, emptyCapacitor);
        this.recordResourceEffect(index, kind);
    }

    private void recordResourceEffect(int index, MoldingResourceFilter kind) {
        this.resourceEffectKinds[index] = kind;
        this.resourceEffectPulses[index] = (this.resourceEffectPulses[index] + 1) & 0x7fff;
    }

    private static ItemAccess singleItemAccess(ItemStack input) {
        var single = new ItemStacksResourceHandler(1);
        single.set(0, ItemResource.of(input), 1);
        return ItemAccess.forHandlerIndexStrict(single, 0);
    }

    public static boolean isFluidContainer(ItemStack stack) {
        return !stack.isEmpty() && singleItemAccess(stack).getCapability(Capabilities.Fluid.ITEM) != null;
    }

    private boolean tryEmptyResourceFluidContainer(int index, ItemStack input) {
        var access = singleItemAccess(input);
        var container = access.getCapability(Capabilities.Fluid.ITEM);
        if (container == null) {
            return false;
        }
        FluidStack contained = FluidUtil.getFirstStackContained(input.copyWithCount(1));
        if (!isPlasticMelt(contained)) {
            return false;
        }
        try (var tx = Transaction.openRoot()) {
            FluidResource resource = FluidResource.of(contained);
            int amount = contained.getAmount();
            if (container.extract(resource, amount, tx) != amount || this.stagingTank.insert(resource, amount, tx) != amount) {
                return false;
            }
            tx.commit();
        }
        this.finishResourceInput(index, access.getResource().toStack(access.getAmount()));
        return true;
    }

    private void finishResourceInput(int index, ItemStack output) {
        int slot = RESOURCE_SLOT + index;
        ItemStack remainingInput = this.inventory.getItem(slot);
        remainingInput.shrink(1);
        if (remainingInput.isEmpty()) {
            this.inventory.setItem(slot, output);
            return;
        }
        this.inventory.setChanged();
        if (output.isEmpty()) {
            return;
        }
        ServerPlayer player = this.findResourceReturnPlayer();
        if (player != null) {
            player.getInventory().placeItemBackInInventory(output, Prediction.SERVER_ONLY);
        } else if (this.level != null) {
            Containers.dropItemStack(
                this.level,
                this.worldPosition.getX() + 0.5D,
                this.worldPosition.getY() + 0.5D,
                this.worldPosition.getZ() + 0.5D,
                output
            );
        }
    }

    @Nullable
    private ServerPlayer findResourceReturnPlayer() {
        if (!(this.level instanceof ServerLevel serverLevel)) return null;
        ServerPlayer fallback = null;
        for (ServerPlayer player : serverLevel.players()) {
            if (!(player.containerMenu instanceof PlasticMoldingChamberMenu menu)
                || !menu.isForChamber(this.worldPosition)) {
                continue;
            }
            if (player.getUUID().equals(this.writerPlayerId)) return player;
            fallback = player;
        }
        return fallback;
    }

    private void tickMachine() {
        if (this.isLocked() && this.machineState != PlasticMoldingMachineState.WAITING_NEXT_CYCLE) {
            if (this.cycleFormingMode == MoldingFormingMode.CASTING && this.formingMode() != MoldingFormingMode.CASTING) {
                this.setWaitReason(MoldingWaitReason.STRUCTURE_INCOMPLETE);
                return;
            }
            if (this.cycleFormingMode == MoldingFormingMode.PRINTING) {
                if (this.waitReason == MoldingWaitReason.INVALID_MODEL || this.stopInterruptedPrinting()) {
                    return;
                }
                if (this.compressedPrint && !this.hasSpaceOvercompressor() && this.printingComponentPresent()) {
                    this.setWaitReason(MoldingWaitReason.MISSING_OVERCOMPRESSOR);
                    return;
                }
                if (this.level == null || !PlasticMoldingChamberStructure.isComplete(
                    this.level, this.worldPosition, this.getBlockState().getValue(PlasticMoldingChamberBlock.FACING)
                )) {
                    this.setWaitReason(MoldingWaitReason.STRUCTURE_INCOMPLETE);
                    return;
                }
            }
        }
        switch (this.machineState) {
            case EDITABLE -> {
            }
            case PROCESSING -> {
                if (!(this.level instanceof ServerLevel serverLevel)) {
                    return;
                }
                if (this.imprintCycle != null) {
                    this.tickImprint(serverLevel, this.imprintCycle);
                } else if (this.isPrintingProcess()) {
                    if (!this.regionIsClear()) {
                        this.setWaitReason(MoldingWaitReason.REGION_BLOCKED);
                        return;
                    }
                    if (this.waitReason == MoldingWaitReason.REGION_BLOCKED || this.waitReason == MoldingWaitReason.STRUCTURE_INCOMPLETE
                        || this.waitReason == MoldingWaitReason.MISSING_OVERCOMPRESSOR) {
                        this.setWaitReason(MoldingWaitReason.PROCESSING);
                    }
                    PlasticMoldingAnvilProcessor.tickPrinting(serverLevel, this);
                }
            }
            case WAITING_TO_LOCK -> this.tickWaitingToLock();
            case MOLD_FILLING -> this.tickMoldFilling();
            case MOLD_READY -> this.tickMeltPump();
            case PROCESS_READY -> {
                if (this.cycleFormingMode == MoldingFormingMode.PRINTING) {
                    this.tickPrintingStart();
                } else {
                    this.tickMeltPump();
                }
            }
            case WAITING_NEXT_CYCLE -> this.tickWaitingNextCycle();
        }
    }

    private void tickCycleFeedback() {
        if (!(this.level instanceof ServerLevel serverLevel)) return;
        MoldingWaitReason stalled = this.cycleStallReason();
        if (stalled != MoldingWaitReason.NONE && stalled != this.announcedStallReason) {
            MoldingCycleFeedback.stalled(serverLevel, this.worldPosition);
        }
        this.announcedStallReason = stalled;
    }

    private MoldingWaitReason cycleStallReason() {
        if (!this.isLocked() || this.printingDischargeOpen) return MoldingWaitReason.NONE;
        return switch (this.waitReason) {
            case MISSING_CLAY,
                 MISSING_PRINTING_COMPONENT,
                 MISSING_OVERCOMPRESSOR,
                 MISSING_POWER,
                 STRUCTURE_INCOMPLETE,
                 REGION_BLOCKED,
                 INVALID_MODEL,
                 BATCH_FULL -> this.waitReason;
            case MOLD_READY -> this.machineState == PlasticMoldingMachineState.PROCESSING
                || this.stagingTank.getFluidAmount() == 0 ? this.waitReason : MoldingWaitReason.NONE;
            case PROCESS_READY -> this.cycleFormingMode == MoldingFormingMode.CASTING
                ? this.waitReason
                : MoldingWaitReason.NONE;
            default -> MoldingWaitReason.NONE;
        };
    }

    private void tickPrintingStart() {
        if (!this.structureComplete) {
            this.setWaitReason(MoldingWaitReason.STRUCTURE_INCOMPLETE);
            return;
        }
        this.updateReadyState();
        if (this.machineState != PlasticMoldingMachineState.PROCESS_READY) {
            return;
        }
        if (!this.regionIsClear()) {
            this.setWaitReason(MoldingWaitReason.REGION_BLOCKED);
            return;
        }
        if (this.beginProcessingTransaction().isEmpty() && !this.hasWorkingEnergy()) {
            this.setWaitReason(MoldingWaitReason.MISSING_POWER);
        }
    }

    private void tickWaitingToLock() {
        if (!this.structureComplete) {
            this.setWaitReason(MoldingWaitReason.STRUCTURE_INCOMPLETE);
            return;
        }
        if (this.bakedModel.analysis().empty()) {
            this.setWaitReason(MoldingWaitReason.INVALID_MODEL);
            return;
        }
        if (!this.regionIsClear()) {
            this.setWaitReason(MoldingWaitReason.REGION_BLOCKED);
            return;
        }
        if (this.cycleFormingMode == MoldingFormingMode.PRINTING) {
            if (!this.printingComponentPresent()) {
                this.setWaitReason(MoldingWaitReason.MISSING_PRINTING_COMPONENT);
                return;
            }
            if (!this.hasWorkingEnergy()) {
                this.setWaitReason(MoldingWaitReason.MISSING_POWER);
                return;
            }
            this.setMachineState(PlasticMoldingMachineState.MOLD_READY);
            this.tickMeltPump();
            return;
        }
        int firstClayTarget = clayTargetForLayer(1, this.requiredClayBalls);
        if (this.inventory.getItem(CLAY_SLOT).getCount() < firstClayTarget) {
            this.setWaitReason(MoldingWaitReason.MISSING_CLAY);
            return;
        }
        if (!this.hasWorkingEnergy()) {
            this.setWaitReason(MoldingWaitReason.MISSING_POWER);
            return;
        }
        this.setMachineState(PlasticMoldingMachineState.MOLD_FILLING);
        this.tickMoldFilling();
    }

    private void tickMoldFilling() {
        if (!this.structureComplete) {
            this.setWaitReason(MoldingWaitReason.STRUCTURE_INCOMPLETE);
            return;
        }
        if (this.moldFillProgress >= MOLD_FILL_TICKS) {
            this.setMachineState(PlasticMoldingMachineState.MOLD_READY);
            this.setWaitReason(MoldingWaitReason.MOLD_READY);
            return;
        }
        int targetProgress = Math.min(MOLD_FILL_TICKS, this.moldFillProgress + this.processingSpeedMultiplier());
        int nextProgress = this.moldFillProgress;
        int clayTarget = this.moldedClayBalls;
        int availableClay = clayTarget + this.inventory.getItem(CLAY_SLOT).getCount();
        while (nextProgress < targetProgress) {
            int nextLayer = (nextProgress + 1) / MOLD_FILL_LAYER_TICKS;
            int requiredClay = clayTargetForLayer(nextLayer, this.requiredClayBalls);
            if (requiredClay > availableClay) {
                break;
            }
            clayTarget = requiredClay;
            nextProgress++;
        }
        if (nextProgress == this.moldFillProgress) {
            this.setWaitReason(MoldingWaitReason.MISSING_CLAY);
            return;
        }
        if (!this.consumeWorkingEnergy()) {
            this.setWaitReason(MoldingWaitReason.MISSING_POWER);
            return;
        }
        int toConsume = Math.max(0, clayTarget - this.moldedClayBalls);
        if (toConsume > 0) {
            ItemStack previous = this.inventory.getItem(CLAY_SLOT).copy();
            ItemStack removed = this.inventory.removeItem(CLAY_SLOT, toConsume);
            if (removed.getCount() != toConsume) {
                this.inventory.setItem(CLAY_SLOT, previous);
                this.energy = Math.min(
                    MoldingPowerBridge.capacity(),
                    this.energy + MoldingPowerBridge.energyPerWorkingTick()
                );
                this.setWaitReason(MoldingWaitReason.MISSING_CLAY);
                return;
            }
            this.moldedClayBalls += toConsume;
        }
        int previousRegionLayers = this.formingRegionLayers();
        this.moldFillProgress = nextProgress;
        if (this.moldFillProgress >= MOLD_FILL_TICKS && this.moldedClayBalls >= this.requiredClayBalls) {
            this.setMachineState(PlasticMoldingMachineState.MOLD_READY);
            this.setWaitReason(MoldingWaitReason.MOLD_READY);
        } else {
            this.setWaitReason(nextProgress < targetProgress ? MoldingWaitReason.MISSING_CLAY : MoldingWaitReason.MOLD_FILLING);
        }
        this.syncProductionState(previousRegionLayers != this.formingRegionLayers());
    }

    private void tickMeltPump() {
        this.updateReadyState();
        if (!this.structureComplete) {
            this.setWaitReason(MoldingWaitReason.STRUCTURE_INCOMPLETE);
            return;
        }
        if (this.creativeOverrideLocked) {
            this.setWaitReason(MoldingWaitReason.PROCESS_READY);
            return;
        }
        if (this.cycleFormingMode == MoldingFormingMode.PRINTING && !this.printingComponentPresent()) {
            this.setWaitReason(MoldingWaitReason.MISSING_PRINTING_COMPONENT);
            return;
        }
        int remaining = this.batchFluidCapacity() - this.formingFluidAmount();
        if (remaining <= 0) {
            this.setWaitReason(this.machineState == PlasticMoldingMachineState.PROCESS_READY
                ? MoldingWaitReason.PROCESS_READY
                : MoldingWaitReason.BATCH_FULL);
            return;
        }
        if (this.stagingTank.getFluidAmount() == 0) {
            this.setWaitReason(this.machineState == PlasticMoldingMachineState.PROCESS_READY
                ? MoldingWaitReason.PROCESS_READY
                : MoldingWaitReason.MOLD_READY);
            return;
        }
        int pumpRate = this.cycleFormingMode == MoldingFormingMode.PRINTING
            ? PRINTING_PUMP_RATE
            : MOLDING_PUMP_RATE;
        int transfer = Math.min(pumpRate * this.processingSpeedMultiplier(), Math.min(remaining, this.stagingTank.getFluidAmount()));
        MoldingMeltTank target = this.formingTank();
        if (target == null) {
            this.setWaitReason(MoldingWaitReason.MISSING_PRINTING_COMPONENT);
            return;
        }
        boolean colorPrinting = this.cycleFormingMode == MoldingFormingMode.PRINTING && !this.model.textures().isEmpty()
            && !MoldingModelBaker.createManufacturedGeometry(this.model, 1).printFaces().isEmpty();
        // 大批次分两段备料，先腾出足够的空间，再按已泵入的原色配额补齐整件。
        int needed = remaining > STAGING_TANK_CAPACITY ? remaining - STAGING_TANK_CAPACITY : remaining;
        if (colorPrinting && this.stagingFluidAmount() < needed) {
            this.setWaitReason(MoldingWaitReason.MOLD_READY);
            return;
        }
        MeltLayers requested = colorPrinting
            ? PrintingPalette.pump(this.batchFluidCapacity(), this.stagingLayers(), target.layers(), transfer)
            : this.stagingLayers().first(transfer);
        int energyBefore = this.energy;
        if (!this.consumeWorkingEnergy()) {
            this.setWaitReason(MoldingWaitReason.MISSING_POWER);
            return;
        }
        if (!this.stagingTank.moveTo(target, requested)) {
            this.energy = energyBefore;
            this.setWaitReason(MoldingWaitReason.BATCH_FULL);
            return;
        }
        this.updateReadyState();
        this.setWaitReason(this.machineState == PlasticMoldingMachineState.PROCESS_READY
            ? MoldingWaitReason.PROCESS_READY
            : MoldingWaitReason.PUMPING);
    }

    private void tickWaitingNextCycle() {
        if (this.cycleFormingMode == MoldingFormingMode.IMPRINTING && !this.imprintingComponentPresent()) {
            this.endImprint();
            return;
        }
        if (!this.structureComplete) {
            this.setWaitReason(MoldingWaitReason.STRUCTURE_INCOMPLETE);
            return;
        }
        if (this.formingMode() == MoldingFormingMode.IMPRINTING) {
            MachineOutcome outcome = this.startImprint();
            if (!outcome.accepted()) {
                this.setWaitReason(switch (outcome.reason()) {
                    case "imprint_missing_melt" -> MoldingWaitReason.MOLD_READY;
                    case "imprint_incomplete" -> MoldingWaitReason.STRUCTURE_INCOMPLETE;
                    default -> MoldingWaitReason.INVALID_MODEL;
                });
            }
            return;
        }
        if (!this.regionIsClear()) {
            this.setWaitReason(MoldingWaitReason.WAITING_FOR_CLEAR_REGION);
            return;
        }
        MachineOutcome outcome = this.prepareCurrentModelForCycle();
        if (!outcome.accepted()) {
            this.setWaitReason("missing_printing_component".equals(outcome.reason())
                ? MoldingWaitReason.MISSING_PRINTING_COMPONENT : MoldingWaitReason.INVALID_MODEL);
        }
    }

    private boolean stopInterruptedPrinting() {
        if (!this.isPrintingProcess() || this.printingComponentPresent()) return false;
        this.processingSnapshot = null;
        this.requiredClayBalls = 0;
        this.moldedClayBalls = 0;
        this.moldFillProgress = 0;
        this.printingPlan = null;
        this.printingProgress = 0;
        this.printingTotal = 0;
        this.printingMaterial = MeltLayers.EMPTY;
        this.printingMeltConsumed = 0;
        this.resetPrintingMotion();
        this.typeOverrideCommitted = false;
        this.creativeOverrideLocked = false;
        this.cycleMode = this.selectedMode;
        this.cycleFormingMode = this.formingMode();
        this.announcedStallReason = MoldingWaitReason.NONE;
        this.setMachineState(PlasticMoldingMachineState.EDITABLE);
        this.setWaitReason(MoldingWaitReason.NONE);
        return true;
    }

    private void updateReadyState() {
        if (this.cycleFormingMode == MoldingFormingMode.PRINTING && !this.printingComponentPresent()) {
            this.setMachineState(PlasticMoldingMachineState.MOLD_READY);
            this.setWaitReason(MoldingWaitReason.MISSING_PRINTING_COMPONENT);
            return;
        }
        PlasticMoldingMachineState next = this.creativeOverrideLocked
            || this.formingFluidAmount() >= this.requiredProcessMelt()
            ? PlasticMoldingMachineState.PROCESS_READY
            : PlasticMoldingMachineState.MOLD_READY;
        this.setMachineState(next);
        this.setWaitReason(next == PlasticMoldingMachineState.PROCESS_READY
            ? MoldingWaitReason.PROCESS_READY
            : MoldingWaitReason.MOLD_READY);
    }

    private boolean regionIsClear() {
        if (!(this.level instanceof ServerLevel serverLevel)) return false;
        AABB bounds = PlasticMoldingChamberStructure.regionBounds(
            this.worldPosition,
            this.getBlockState().getValue(PlasticMoldingChamberBlock.FACING)
        );
        return serverLevel.getEntities(
            (Entity) null,
            bounds,
            entity -> entity.isAlive() && !entity.isSpectator()
        ).isEmpty();
    }

    private void tickClayCollection() {
        if (--this.clayCollectionCountdown > 0) {
            return;
        }
        this.clayCollectionCountdown = CLAY_COLLECTION_INTERVAL;
        if (this.level == null || this.level.isClientSide()
            || this.inventory.getItem(CLAY_SLOT).getCount() >= this.clayLimit()) {
            return;
        }
        Direction front = this.getBlockState().getValue(PlasticMoldingChamberBlock.FACING);
        AABB bounds = PlasticMoldingChamberStructure.clayCollectionBounds(this.worldPosition, front);
        List<ItemEntity> clayEntities = this.level.getEntitiesOfClass(
            ItemEntity.class,
            bounds,
            entity -> entity.isAlive() && entity.getItem().is(Items.CLAY_BALL)
        );
        for (ItemEntity entity : clayEntities) {
            ItemStack remainder = ItemHandlerUtil.insertItem(this.clayItemHandler, entity.getItem(), false);
            if (remainder.isEmpty()) {
                entity.remove(Entity.RemovalReason.DISCARDED);
            } else {
                entity.setItem(remainder);
            }
            if (this.inventory.getItem(CLAY_SLOT).getCount() >= this.clayLimit()) {
                return;
            }
        }
    }

    private boolean hasWorkingEnergy() {
        return this.energy >= MoldingPowerBridge.energyPerWorkingTick();
    }

    private boolean consumeWorkingEnergy() {
        int required = MoldingPowerBridge.energyPerWorkingTick();
        if (this.energy < required) return false;
        this.energy -= required;
        this.setChanged();
        this.syncPowerState();
        return true;
    }

    private void returnMoldedClay() {
        if (this.moldedClayBalls <= 0) {
            return;
        }
        ItemStack current = this.inventory.getItem(CLAY_SLOT);
        int room = Math.max(0, this.clayLimit() - current.getCount());
        int returned = Math.min(room, this.moldedClayBalls);
        if (returned > 0) {
            if (current.isEmpty()) {
                this.inventory.setItem(CLAY_SLOT, new ItemStack(Items.CLAY_BALL, returned));
            } else {
                current.grow(returned);
            }
        }
        this.dropClayInRegion(this.moldedClayBalls - returned);
        this.moldedClayBalls = 0;
    }

    private boolean returnBatchMelt() {
        MoldingMeltTank batch = this.formingTank();
        return batch == null || batch.layers().isEmpty() || batch.returnTo(this.stagingTank);
    }

    private void dropClayInRegion(int amount) {
        if (amount <= 0 || this.level == null || this.level.isClientSide()) return;
        Direction front = this.getBlockState().getValue(PlasticMoldingChamberBlock.FACING);
        List<BlockPos> positions = PlasticMoldingChamberStructure.regionPositions(this.worldPosition, front);
        int dropped = 0;
        int index = 0;
        while (dropped < amount) {
            int count = Math.min(Items.CLAY_BALL.getDefaultMaxStackSize(), amount - dropped);
            BlockPos pos = positions.get(index++ % positions.size());
            Containers.dropItemStack(
                this.level,
                pos.getX() + 0.5D,
                pos.getY() + 0.5D,
                pos.getZ() + 0.5D,
                new ItemStack(Items.CLAY_BALL, count)
            );
            dropped += count;
        }
    }

    private void applyModel(EditableMoldingModel next, boolean incrementRevision) {
        this.model = next;
        this.bakedModel = MoldingModelBaker.bake(next);
        this.printingPlan = null;
        this.batchTank.setCapacity(this.bakedModel.analysis().minimumMeltMillibuckets());
        if (incrementRevision) this.revision++;
        this.syncModel();
    }

    private void setMachineState(PlasticMoldingMachineState next) {
        if (this.machineState == next) return;
        int previousRegionLayers = this.formingRegionLayers();
        this.machineState = next;
        this.syncProductionState(previousRegionLayers != this.formingRegionLayers());
    }

    private void setWaitReason(MoldingWaitReason reason) {
        if (this.waitReason == reason) return;
        this.waitReason = reason;
        this.setChanged();
    }

    private void syncProductionState(boolean collisionChanged) {
        this.setChanged();
        if (this.level == null) return;
        BlockState state = this.getBlockState();
        boolean locked = this.isLocked();
        boolean powered = this.energy > 0;
        BlockState nextState = state;
        if (state.hasProperty(PlasticMoldingChamberBlock.LOCKED)
            && state.getValue(PlasticMoldingChamberBlock.LOCKED) != locked) {
            nextState = nextState.setValue(PlasticMoldingChamberBlock.LOCKED, locked);
        }
        if (state.hasProperty(PlasticMoldingChamberBlock.POWERED)
            && state.getValue(PlasticMoldingChamberBlock.POWERED) != powered) {
            nextState = nextState.setValue(PlasticMoldingChamberBlock.POWERED, powered);
        }
        if (nextState != state) {
            this.level.setBlock(this.worldPosition, nextState, Block.UPDATE_ALL);
        } else {
            this.level.sendBlockUpdated(this.worldPosition, state, state, Block.UPDATE_CLIENTS);
        }
        this.clientSyncPending = false;
        this.lastClientSyncGameTime = this.level.getGameTime();
        if (collisionChanged) {
            Direction front = state.getValue(PlasticMoldingChamberBlock.FACING);
            for (BlockPos region : PlasticMoldingChamberStructure.regionPositions(this.worldPosition, front)) {
                BlockState regionState = this.level.getBlockState(region);
                this.level.sendBlockUpdated(region, regionState, regionState, Block.UPDATE_ALL);
            }
        }
    }

    private void syncPowerState() {
        if (this.level == null || this.level.isClientSide()) return;
        BlockState state = this.getBlockState();
        if (!state.hasProperty(PlasticMoldingChamberBlock.POWERED)) return;
        boolean powered = this.energy > 0;
        if (state.getValue(PlasticMoldingChamberBlock.POWERED) != powered) {
            this.level.setBlock(
                this.worldPosition,
                state.setValue(PlasticMoldingChamberBlock.POWERED, powered),
                Block.UPDATE_ALL
            );
        }
    }

    private void onFluidChanged() {
        this.requestClientSync();
    }

    private void requestClientSync() {
        this.setChanged();
        if (this.level == null || this.level.isClientSide()) return;
        this.clientSyncPending = true;
        this.flushClientSync();
    }

    private void flushClientSync() {
        if (!this.clientSyncPending || this.level == null || this.level.isClientSide()) return;
        long gameTime = this.level.getGameTime();
        if (this.lastClientSyncGameTime != Long.MIN_VALUE
            && gameTime - this.lastClientSyncGameTime < CLIENT_SYNC_INTERVAL) {
            return;
        }
        this.syncProductionState(false);
    }

    private @Nullable MoldingMeltTank formingTank() {
        if (this.activeFormingMode() != MoldingFormingMode.PRINTING) {
            return this.batchTank;
        }
        var component = this.printingComponent();
        return component == null ? null : component.tank();
    }

    public MeltLayers batchLayers() {
        MoldingMeltTank tank = this.formingTank();
        return tank == null ? MeltLayers.EMPTY : tank.layers();
    }

    private int formingFluidAmount() {
        return this.batchLayers().amount();
    }

    private MoldingFormingMode activeFormingMode() {
        return this.machineState == PlasticMoldingMachineState.EDITABLE
            ? this.formingMode()
            : this.cycleFormingMode;
    }

    private boolean isCompatibleStagingFluid(FluidStack stack) {
        return this.batchLayers().accepts(stack) && this.printingMaterial.accepts(stack);
    }

    private static boolean isPlasticMelt(FluidStack stack) {
        return PlasticMaterial.isMelt(stack);
    }

    public static boolean isPlasticMeltContainer(ItemStack stack) {
        return isPlasticMelt(FluidUtil.getFirstStackContained(stack.copyWithCount(1)));
    }

    private static int capacitorEnergy(ItemStack stack) {
        if (stack.getItem() instanceof SuperCapacitorItem) return SuperCapacitorItem.ENERGY;
        if (stack.getItem() instanceof CapacitorItem) return CapacitorItem.ENERGY;
        return 0;
    }

    public static boolean isCreativeGenerator(ItemStack stack) {
        return !stack.isEmpty() && stack.is(ModBlocks.CREATIVE_GENERATOR.asItem());
    }

    public static boolean isSpacetimeSupercomputer(ItemStack stack) {
        return !stack.isEmpty() && stack.is(ModBlocks.SPACETIME_SUPERCOMPUTER.asItem());
    }

    public static boolean isMultiphaseTranscendium(ItemStack stack) {
        return !stack.isEmpty() && stack.is(ModItems.MULTIPHASE_TRANSCENDIUM.get());
    }

    private static int clayTargetForLayer(int layer, int total) {
        return (total * Math.clamp(layer, 0, MOLD_FILL_LAYERS) + MOLD_FILL_LAYERS - 1) / MOLD_FILL_LAYERS;
    }

    private int formingRegionLayers() {
        if (this.hasEnclosedFormingRegion()) {
            return MOLD_FILL_LAYERS;
        }
        return this.hasImprintPlatformRegion() ? 1 : this.completedMoldLayers();
    }

    private int completedMoldLayers() {
        if (this.machineState == PlasticMoldingMachineState.MOLD_FILLING) {
            return Math.clamp(this.moldFillProgress / MOLD_FILL_LAYER_TICKS, 0, MOLD_FILL_LAYERS);
        }
        if (this.cycleFormingMode != MoldingFormingMode.CASTING) return 0;
        return switch (this.machineState) {
            case MOLD_READY, PROCESS_READY -> MOLD_FILL_LAYERS;
            case EDITABLE, WAITING_TO_LOCK, MOLD_FILLING, PROCESSING, WAITING_NEXT_CYCLE -> 0;
        };
    }

    public boolean isWriter(ServerPlayer player, UUID sessionId) {
        this.expireLease(player.level().getGameTime());
        return this.writerPlayerId != null
            && this.writerSessionId != null
            && this.writerPlayerId.equals(player.getUUID())
            && this.writerSessionId.equals(sessionId);
    }

    private boolean expireLease(long gameTime) {
        if (this.writerPlayerId == null || gameTime <= this.leaseExpiresAt) return false;
        this.clearLease();
        return true;
    }

    private void clearLease() {
        this.writerPlayerId = null;
        this.writerSessionId = null;
        this.pendingUnlock = -1;
        this.writerName = "";
        this.leaseExpiresAt = 0L;
        this.undoHistory.clear();
        this.redoHistory.clear();
    }

    private static void pushHistory(Deque<EditableMoldingModel> history, EditableMoldingModel model) {
        history.addFirst(model);
        while (history.size() > HISTORY_LIMIT) history.removeLast();
    }

    private void syncModel() {
        this.setChanged();
    }

    @Override
    public void preRemoveSideEffects(BlockPos pos, BlockState state) {
        super.preRemoveSideEffects(pos, state);
        if (this.level instanceof ServerLevel serverLevel) {
            this.dropContents();
            PlasticMoldingChamberStructure.removeParts(serverLevel, pos, state.getValue(PlasticMoldingChamberBlock.FACING));
        }
    }

    @Override
    protected void saveAdditional(ValueOutput tag) {
        super.saveAdditional(tag);
        tag.store(TAG_MODEL, CompoundTag.CODEC, MoldingModelPersistence.save(this.model));
        tag.putLong(TAG_REVISION, this.revision);
        this.saveInventory(tag.child(TAG_INVENTORY));
        tag.putInt(TAG_CLAY_COUNT, this.inventory.getItem(CLAY_SLOT).getCount());
        for (int index = 0; index < this.resourceFilters.length; index++) {
            tag.putInt(TAG_RESOURCE_COUNT[index], this.inventory.getItem(RESOURCE_SLOT + index).getCount());
        }
        this.saveProduction(tag);
    }

    @Override
    protected void loadAdditional(ValueInput tag) {
        super.loadAdditional(tag);
        if (tag.getBooleanOr(TAG_PRODUCTION_ONLY, false)) {
            this.lastProcessingSpeed = Math.clamp(tag.getIntOr(TAG_PROCESSING_SPEED, 1), 1, 16);
            this.loadProduction(tag);
            return;
        }
        this.lastBroadcastRevision = -1;
        try {
            this.model = tag.keySet().contains(TAG_MODEL)
                ? MoldingModelPersistence.load(tag.read(TAG_MODEL, CompoundTag.CODEC).orElseGet(CompoundTag::new))
                : EditableMoldingModel.empty();
            this.bakedModel = MoldingModelBaker.bake(this.model);
        } catch (RuntimeException exception) {
            AnvilcraftPlasticraft.LOGGER.error("Invalid molding model at {}; resetting draft", this.worldPosition, exception);
            this.model = EditableMoldingModel.empty();
            this.bakedModel = MoldingModelBaker.bake(this.model);
        }
        this.batchTank.setCapacity(this.bakedModel.analysis().minimumMeltMillibuckets());
        this.revision = Math.max(0L, tag.getLongOr(TAG_REVISION, 0L));
        this.loadInventory(tag);
        this.lastProcessingSpeed = Math.clamp(tag.getIntOr(TAG_PROCESSING_SPEED, 1), 1, 16);
        this.imprintPattern = tag.read("ImprintPattern", ImprintPattern.CODEC).orElse(ImprintPattern.EMPTY);
        this.imprintWallpaper = tag.getBooleanOr("ImprintWallpaper", false);
        this.loadProduction(tag);
        this.clearLease();
    }

    private void saveInventory(ValueOutput output) {
        NonNullList<ItemStack> savedItems = NonNullList.withSize(INVENTORY_SIZE, ItemStack.EMPTY);
        for (int slot = 0; slot < INVENTORY_SIZE; slot++) {
            ItemStack stack = this.inventory.getItem(slot);
            // 可扩容槽的数量独立保存，避免超过物品堆编解码器的上限。
            savedItems.set(slot, slot == DISK_SLOT ? stack.copy() : stack.copyWithCount(1));
        }
        ContainerHelper.saveAllItems(output, savedItems);
    }

    private void loadInventory(ValueInput tag) {
        this.inventory.clearContent();
        if (tag.keySet().contains(TAG_INVENTORY)) {
            ContainerHelper.loadAllItems(
                tag.childOrEmpty(TAG_INVENTORY), this.inventory.getItems()
            );
        }
        ItemStack clay = this.inventory.getItem(CLAY_SLOT);
        int clayCount = Math.clamp(tag.getIntOr(TAG_CLAY_COUNT, 0), 0, CLAY_LIMIT_MAX);
        if (clayCount == 0 || !clay.is(Items.CLAY_BALL)) {
            this.inventory.getItems().set(CLAY_SLOT, ItemStack.EMPTY);
        } else {
            clay.setCount(clayCount);
        }
        for (int index = 0; index < this.resourceFilters.length; index++) {
            int slot = RESOURCE_SLOT + index;
            ItemStack resource = this.inventory.getItem(slot);
            int count = Math.clamp(tag.getIntOr(TAG_RESOURCE_COUNT[index], 0), 0, RESOURCE_LIMIT_MAX);
            if (count == 0) {
                this.inventory.getItems().set(slot, ItemStack.EMPTY);
            } else if (!resource.isEmpty()) {
                resource.setCount(count);
            }
        }
    }

    @Override
    public CompoundTag getUpdateTag(HolderGetter.Provider provider) {
        TagValueOutput tag = TagValueOutput.createWithContext(ProblemReporter.DISCARDING, provider);
        tag.store(TAG_MODEL, CompoundTag.CODEC, MoldingModelPersistence.save(this.model));
        tag.putLong(TAG_REVISION, this.revision);
        this.saveProduction(tag);
        return tag.buildResult();
    }

    private void saveProduction(ValueOutput tag) {
        tag.putInt(TAG_PROCESSING_SPEED, this.lastProcessingSpeed);
        tag.putBoolean("ExpandedPrinting", this.hasSpaceOvercompressor());
        tag.putBoolean("CompressedPrint", this.compressedPrint);
        if (this.imprintPattern != ImprintPattern.EMPTY) {
            tag.store("ImprintPattern", ImprintPattern.CODEC, this.imprintPattern);
        }
        tag.putBoolean("ImprintWallpaper", this.imprintWallpaper);
        if (this.imprintCycle != null) {
            tag.store("ImprintCycle", ImprintCycle.CODEC, this.imprintCycle);
        }
        tag.putString(TAG_MACHINE_STATE, this.machineState.getSerializedName());
        tag.putBoolean(TAG_STRUCTURE_COMPLETE, this.structureComplete);
        tag.putInt(TAG_CLAY_LIMIT, this.clayLimit);
        for (int index = 0; index < this.resourceFilters.length; index++) {
            tag.putString(TAG_RESOURCE_FILTER[index], this.resourceFilters[index].getSerializedName());
            tag.putInt(TAG_RESOURCE_LIMIT[index], this.resourceLimits[index]);
        }
        tag.putInt(TAG_MOLDED_CLAY, this.moldedClayBalls);
        tag.putInt(TAG_REQUIRED_CLAY, this.requiredClayBalls);
        tag.putInt(TAG_FILL_PROGRESS, this.moldFillProgress);
        tag.store(TAG_STAGING_TANK, MeltLayers.CODEC, this.stagingLayers());
        tag.store(TAG_MELT_LIMITS, MeltLayers.LIMITS_CODEC, this.meltLimits());
        tag.store(TAG_BATCH_TANK, MeltLayers.BATCH_CODEC, this.batchTank.layers());
        tag.putInt(TAG_ENERGY, this.energy);
        tag.putString(TAG_SELECTED_MODE, this.selectedMode.getSerializedName());
        tag.putString(TAG_CYCLE_MODE, this.cycleMode.getSerializedName());
        tag.putString(TAG_CYCLE_FORMING_MODE, this.cycleFormingMode.getSerializedName());
        tag.putInt(TAG_PRINTING_PROGRESS, this.printingProgress);
        tag.putInt(TAG_PRINTING_TOTAL, this.printingTotal);
        tag.store(TAG_PRINTING_MATERIAL, MeltLayers.BATCH_CODEC, this.printingMaterial);
        tag.putInt(TAG_PRINTING_MELT_CONSUMED, this.printingMeltConsumed);
        tag.putString(TAG_PRINTING_MOTION_PHASE, this.printingMotionPhase.name());
        tag.putDouble(TAG_PRINTING_MOTION_FROM_X, this.printingMotion.from().x());
        tag.putDouble(TAG_PRINTING_MOTION_FROM_Y, this.printingMotion.from().y());
        tag.putDouble(TAG_PRINTING_MOTION_FROM_Z, this.printingMotion.from().z());
        tag.putDouble(TAG_PRINTING_MOTION_TO_X, this.printingMotion.to().x());
        tag.putDouble(TAG_PRINTING_MOTION_TO_Y, this.printingMotion.to().y());
        tag.putDouble(TAG_PRINTING_MOTION_TO_Z, this.printingMotion.to().z());
        tag.putLong(TAG_PRINTING_MOTION_START, this.printingMotion.startGameTime());
        tag.putInt(TAG_PRINTING_MOTION_DURATION, this.printingMotion.durationTicks());
        tag.putInt(TAG_PRINTING_MOTION_REMAINING, this.printingMotionStepsRemaining);
        tag.putBoolean(TAG_PRINTING_DISCHARGE_OPEN, this.printingDischargeOpen);
        tag.putString(TAG_PRINTING_DOOR_STATE, this.printingDoorState.name());
        tag.putLong(TAG_PRINTING_DOOR_START, this.printingDoorStartGameTime);
        tag.putInt(TAG_PRINTING_DOOR_DURATION, this.printingDoorDuration);
        tag.putInt(TAG_PRINTING_DOOR_REMAINING, this.printingDoorTicksRemaining);
        if (this.printingDischargeProductId != null) {
            tag.store(TAG_PRINTING_DISCHARGE_PRODUCT, UUIDUtil.CODEC, this.printingDischargeProductId);
        }
        tag.putBoolean(TAG_REDSTONE_POWERED, this.redstonePowered);
        tag.putString(TAG_WAIT_REASON, this.waitReason.name());
        tag.putBoolean(TAG_TYPE_OVERRIDE, this.typeOverrideCommitted);
        tag.putBoolean(TAG_CREATIVE_OVERRIDE, this.creativeOverrideLocked);
    }

    private void loadProduction(ValueInput tag) {
        this.expandedPrinting = tag.getBooleanOr("ExpandedPrinting", false);
        this.compressedPrint = tag.getBooleanOr("CompressedPrint", false);
        this.processingSnapshot = null;
        this.machineState = PlasticMoldingMachineState.fromSerializedName(tag.getStringOr(TAG_MACHINE_STATE, ""));
        this.structureComplete = tag.getBooleanOr(TAG_STRUCTURE_COMPLETE, false);
        for (int index = 0; index < this.resourceFilters.length; index++) {
            this.resourceFilters[index] = MoldingResourceFilter.fromSerializedName(tag.getStringOr(TAG_RESOURCE_FILTER[index], "none"));
            this.resourceLimits[index] = Math.clamp(tag.getIntOr(TAG_RESOURCE_LIMIT[index], DEFAULT_RESOURCE_LIMIT),
                RESOURCE_LIMIT_MIN, RESOURCE_LIMIT_MAX);
        }
        this.clayLimit = tag.keySet().contains(TAG_CLAY_LIMIT)
            ? Math.clamp(tag.getIntOr(TAG_CLAY_LIMIT, 0), CLAY_LIMIT_MIN, CLAY_LIMIT_MAX)
            : DEFAULT_CLAY_LIMIT;
        this.moldedClayBalls = Math.max(0, tag.getIntOr(TAG_MOLDED_CLAY, 0));
        this.requiredClayBalls = Math.max(this.moldedClayBalls, tag.getIntOr(TAG_REQUIRED_CLAY, 0));
        this.moldFillProgress = Math.clamp(tag.getIntOr(TAG_FILL_PROGRESS, 0), 0, MOLD_FILL_TICKS);
        this.stagingTank.load(
            tag.read(TAG_STAGING_TANK, MeltLayers.CODEC).orElse(MeltLayers.EMPTY),
            tag.read(TAG_MELT_LIMITS, MeltLayers.LIMITS_CODEC).orElse(MeltLayers.EMPTY)
        );
        this.batchTank.load(tag.read(TAG_BATCH_TANK, MeltLayers.BATCH_CODEC).orElse(MeltLayers.EMPTY), MeltLayers.EMPTY);
        this.energy = Math.clamp(tag.getIntOr(TAG_ENERGY, 0), 0, MoldingPowerBridge.capacity());
        this.selectedMode = MoldingProductionMode.fromSerializedName(tag.getStringOr(TAG_SELECTED_MODE, ""));
        this.cycleMode = MoldingProductionMode.fromSerializedName(tag.getStringOr(TAG_CYCLE_MODE, ""));
        this.cycleFormingMode = MoldingFormingMode.fromSerializedName(tag.getStringOr(TAG_CYCLE_FORMING_MODE, ""));
        this.imprintCycle = null;
        if (this.machineState == PlasticMoldingMachineState.PROCESSING && this.cycleFormingMode == MoldingFormingMode.IMPRINTING) {
            this.imprintCycle = tag.read("ImprintCycle", ImprintCycle.CODEC).orElse(null);
            if (this.imprintCycle == null) {
                this.machineState = PlasticMoldingMachineState.EDITABLE;
            }
        }
        if (this.cycleFormingMode != MoldingFormingMode.PRINTING) {
            this.printingPlan = null;
        } else {
            String modelHash = this.bakedModel.modelHash();
            if (this.printingPlan == null || !modelHash.equals(this.printingPlan.modelHash())) {
                this.printingPlan = MoldingPrintingPlan.create(this.model, this.bakedModel);
            }
        }
        int printingPlanSize = this.printingPlan == null ? 0 : this.printingPlan.size();
        this.printingTotal = Math.clamp(
            tag.keySet().contains(TAG_PRINTING_TOTAL) ? tag.getIntOr(TAG_PRINTING_TOTAL, 0) : 0,
            0,
            printingPlanSize
        );
        this.printingProgress = Math.clamp(
            tag.keySet().contains(TAG_PRINTING_PROGRESS) ? tag.getIntOr(TAG_PRINTING_PROGRESS, 0) : 0,
            0,
            this.printingTotal
        );
        this.printingMaterial = tag.read(TAG_PRINTING_MATERIAL, MeltLayers.BATCH_CODEC).orElse(MeltLayers.EMPTY);
        this.printingMeltConsumed = Math.clamp(
            tag.getIntOr(TAG_PRINTING_MELT_CONSUMED, 0),
            0,
            this.batchFluidCapacity()
        );
        try {
            this.printingMotionPhase = MoldingPrintingMotionPhase.valueOf(
                tag.getStringOr(TAG_PRINTING_MOTION_PHASE, "")
            );
        } catch (IllegalArgumentException exception) {
            this.printingMotionPhase = MoldingPrintingMotionPhase.IDLE;
        }
        MoldingVec3 motionFrom = tag.keySet().contains(TAG_PRINTING_MOTION_FROM_X)
            ? new MoldingVec3(
                tag.getDoubleOr(TAG_PRINTING_MOTION_FROM_X, 0d),
                tag.getDoubleOr(TAG_PRINTING_MOTION_FROM_Y, 0d),
                tag.getDoubleOr(TAG_PRINTING_MOTION_FROM_Z, 0d)
            )
            : MoldingPrinterMotion.DEFAULT_POSITION;
        MoldingVec3 motionTo = tag.keySet().contains(TAG_PRINTING_MOTION_TO_X)
            ? new MoldingVec3(
                tag.getDoubleOr(TAG_PRINTING_MOTION_TO_X, 0d),
                tag.getDoubleOr(TAG_PRINTING_MOTION_TO_Y, 0d),
                tag.getDoubleOr(TAG_PRINTING_MOTION_TO_Z, 0d)
            )
            : motionFrom;
        this.printingMotion = new MoldingPrinterMotion(
            motionFrom,
            motionTo,
            tag.getLongOr(TAG_PRINTING_MOTION_START, 0L),
            Math.max(0, tag.getIntOr(TAG_PRINTING_MOTION_DURATION, 0))
        );
        this.printingMotionStepsRemaining = Math.clamp(
            tag.getIntOr(TAG_PRINTING_MOTION_REMAINING, 0),
            0,
            Math.clamp((long) this.printingMotion.durationTicks() * this.lastProcessingSpeed, 0, Integer.MAX_VALUE)
        );
        this.printingDischargeOpen = tag.getBooleanOr(TAG_PRINTING_DISCHARGE_OPEN, false);
        try {
            this.printingDoorState = MoldingPrintingDoorState.valueOf(tag.getStringOr(TAG_PRINTING_DOOR_STATE, ""));
        } catch (IllegalArgumentException exception) {
            this.printingDoorState = this.printingDischargeOpen
                ? MoldingPrintingDoorState.OPEN
                : MoldingPrintingDoorState.CLOSED;
        }
        this.printingDoorStartGameTime = tag.getLongOr(TAG_PRINTING_DOOR_START, 0L);
        this.printingDoorDuration = Math.clamp(tag.getIntOr(TAG_PRINTING_DOOR_DURATION, PRINTING_DOOR_ANIMATION_TICKS),
            1, PRINTING_DOOR_ANIMATION_TICKS);
        this.printingDoorTicksRemaining = Math.clamp(
            tag.getIntOr(TAG_PRINTING_DOOR_REMAINING, 0),
            0,
            this.printingDoorDuration
        );
        this.printingDischargeProductId = tag.read(TAG_PRINTING_DISCHARGE_PRODUCT, UUIDUtil.CODEC).orElse(null);
        this.redstonePowered = tag.getBooleanOr(TAG_REDSTONE_POWERED, false);
        this.typeOverrideCommitted = tag.getBooleanOr(TAG_TYPE_OVERRIDE, false);
        this.creativeOverrideLocked = tag.getBooleanOr(TAG_CREATIVE_OVERRIDE, false);
        try {
            this.waitReason = MoldingWaitReason.valueOf(tag.getStringOr(TAG_WAIT_REASON, ""));
        } catch (IllegalArgumentException exception) {
            this.waitReason = MoldingWaitReason.NONE;
        }
        if (this.machineState == PlasticMoldingMachineState.EDITABLE) {
            this.moldedClayBalls = 0;
            this.requiredClayBalls = 0;
            this.moldFillProgress = 0;
            this.printingProgress = 0;
            this.printingTotal = 0;
            this.printingMaterial = MeltLayers.EMPTY;
            this.printingMeltConsumed = 0;
            this.resetPrintingMotion();
            this.cycleFormingMode = MoldingFormingMode.CASTING;
            this.typeOverrideCommitted = false;
            this.creativeOverrideLocked = false;
        } else if (this.machineState == PlasticMoldingMachineState.PROCESSING
            && this.cycleFormingMode == MoldingFormingMode.PRINTING
            && this.printingTotal == this.printingPlan().size()) {
            this.processingSnapshot = new MoldingProcessSnapshot(
                this.revision,
                this.model,
                this.bakedModel,
                this.printingMaterial,
                this.moldedClayBalls,
                this.cycleMode,
                this.cycleFormingMode,
                this.typeOverrideCommitted,
                this.creativeOverrideLocked,
                this.printingProgress,
                this.printingTotal
            );
        }
    }

    @Override
    public Packet<ClientGamePacketListener> getUpdatePacket() {
        // 新跟踪区块的玩家通过 getUpdateTag 获得完整蓝图。泵送和打印进度只需更新机器状态。
        if (this.lastBroadcastRevision != this.revision) {
            this.lastBroadcastRevision = this.revision;
            return ClientboundBlockEntityDataPacket.create(this);
        }
        return ClientboundBlockEntityDataPacket.create(this, (entity, provider) -> {
            TagValueOutput tag = TagValueOutput.createWithContext(ProblemReporter.DISCARDING, provider);
            tag.putBoolean(TAG_PRODUCTION_ONLY, true);
            this.saveProduction(tag);
            return tag.buildResult();
        });
    }

    public record EditOutcome(
        boolean accepted,
        String reason,
        long revision,
        EditableMoldingModel model
    ) {
        private static EditOutcome accepted(PlasticMoldingChamberBlockEntity chamber) {
            return new EditOutcome(true, "", chamber.revision, chamber.model);
        }

        private static EditOutcome rejected(String reason, PlasticMoldingChamberBlockEntity chamber) {
            return new EditOutcome(false, reason, chamber.revision, chamber.model);
        }
    }

    public record MachineOutcome(boolean accepted, String reason) {
        public static MachineOutcome success() {
            return new MachineOutcome(true, "");
        }

        public static MachineOutcome rejected(String reason) {
            return new MachineOutcome(false, reason);
        }
    }

    private static class MoldingInventory extends SimpleContainer {
        private MoldingInventory() {
            super(INVENTORY_SIZE);
        }

        @Override
        public int getMaxStackSize() {
            return RESOURCE_LIMIT_MAX;
        }

        @Override
        public int getMaxStackSize(ItemStack stack) {
            if (stack.is(Items.CLAY_BALL)) {
                return CLAY_LIMIT_MAX;
            }
            return isResourceInput(stack) ? RESOURCE_LIMIT_MAX : stack.getMaxStackSize();
        }

        @Override
        public boolean canPlaceItem(int slot, ItemStack stack) {
            return switch (slot) {
                case CLAY_SLOT -> stack.is(Items.CLAY_BALL);
                case DISK_SLOT -> MoldingBlueprintDisk.isStructureDisk(stack);
                case RESOURCE_SLOT, RESOURCE_SLOT_2 -> isResourceInput(stack);
                default -> false;
            };
        }
    }

    private final class ChamberItemSlot extends ItemStackResourceHandler {
        private final int slot;

        private ChamberItemSlot(int slot) {
            this.slot = slot;
        }

        @Override
        protected ItemStack getStack() {
            return inventory.getItem(this.slot);
        }

        @Override
        protected void setStack(ItemStack stack) {
            inventory.setItem(this.slot, stack, true);
        }

        @Override
        protected void onRootCommit(ItemStack previous) {
            inventory.setChanged();
        }

        @Override
        protected boolean isValid(ItemResource resource) {
            return inventory.canPlaceItem(this.slot, resource.toStack(1));
        }

        @Override
        protected int getCapacity(ItemResource resource) {
            return this.slot == CLAY_SLOT ? clayLimit() : resourceLimit(this.slot - RESOURCE_SLOT);
        }

        @Override
        public int extract(int index, ItemResource resource, int amount, TransactionContext transaction) {
            if (this.slot != CLAY_SLOT && creativeOverrideLocked && resource.is(ModBlocks.CREATIVE_GENERATOR.asItem())) {
                return 0;
            }
            return super.extract(index, resource, amount, transaction);
        }
    }

    private final class ChamberFluidHandler implements ResourceHandler<FluidResource> {
        @Override
        public int size() {
            return MeltLayers.COLORS + Math.max(1, batchLayers().size());
        }

        @Override
        public FluidResource getResource(int index) {
            return index < MeltLayers.COLORS ? stagingTank.getResource(index)
                : FluidResource.of(batchLayers().get(index - MeltLayers.COLORS));
        }

        @Override
        public long getAmountAsLong(int index) {
            return index < MeltLayers.COLORS ? stagingTank.getAmountAsLong(index) : batchLayers().amountAt(index - MeltLayers.COLORS);
        }

        @Override
        public long getCapacityAsLong(int index, FluidResource resource) {
            if (index < MeltLayers.COLORS) {
                return stagingTank.getCapacityAsLong(index, resource);
            }
            var tank = formingTank();
            return tank == null ? 0 : tank.getCapacityAsLong(index - MeltLayers.COLORS, resource);
        }

        @Override
        public boolean isValid(int index, FluidResource resource) {
            return index < MeltLayers.COLORS && stagingTank.isValid(index, resource);
        }

        @Override
        public int insert(int index, FluidResource resource, int amount, TransactionContext tx) {
            return index < MeltLayers.COLORS ? stagingTank.insert(index, resource, amount, tx) : 0;
        }

        @Override
        public int insert(FluidResource resource, int amount, TransactionContext tx) {
            return stagingTank.insert(resource, amount, tx);
        }

        @Override
        public int extract(int index, FluidResource resource, int amount, TransactionContext tx) {
            if (index < MeltLayers.COLORS) {
                return stagingTank.extract(index, resource, amount, tx);
            }
            var tank = formingTank();
            if (tank == null || machineState == PlasticMoldingMachineState.PROCESSING) {
                return 0;
            }
            return tank.extract(index - MeltLayers.COLORS, resource, amount, tx);
        }

        @Override
        public int extract(FluidResource resource, int amount, TransactionContext tx) {
            var tank = formingTank();
            if (machineState != PlasticMoldingMachineState.PROCESSING && tank != null) {
                int extracted = tank.extract(resource, amount, tx);
                if (extracted > 0) {
                    return extracted;
                }
            }
            return stagingTank.extract(resource, amount, tx);
        }
    }

    private final class ChamberEnergyStorage extends SnapshotJournal<Integer> implements EnergyHandler {
        @Override
        public long getAmountAsLong() {
            return energy;
        }

        @Override
        public long getCapacityAsLong() {
            return MoldingPowerBridge.capacity();
        }

        @Override
        public int insert(int amount, TransactionContext tx) {
            int accepted = Math.clamp(getCapacityAsLong() - energy, 0, amount);
            if (accepted > 0) {
                updateSnapshots(tx);
                energy += accepted;
            }
            return accepted;
        }

        @Override
        public int extract(int amount, TransactionContext tx) {
            return 0;
        }

        @Override
        protected Integer createSnapshot() {
            return energy;
        }

        @Override
        protected void revertToSnapshot(Integer snapshot) {
            energy = snapshot;
        }

        @Override
        protected void onRootCommit(Integer previous) {
            setChanged();
            syncPowerState();
        }
    }

    private final class ChamberMenuData implements ContainerData {
        @Override
        public int get(int index) {
            return switch (index) {
                case 0 -> PlasticMoldingChamberBlockEntity.this.machineState.ordinal();
                case 1 -> PlasticMoldingChamberBlockEntity.this.selectedMode.ordinal();
                case 2 -> PlasticMoldingChamberBlockEntity.this.waitReason.ordinal();
                case 3 -> PlasticMoldingChamberBlockEntity.this.clayLimit;
                case 4 -> PlasticMoldingChamberBlockEntity.this.moldedClayBalls;
                case 5 -> PlasticMoldingChamberBlockEntity.this.requiredClayBalls;
                case 6 -> PlasticMoldingChamberBlockEntity.this.moldFillProgress;
                case 7 -> PlasticMoldingChamberBlockEntity.this.stagingTank.getFluidAmount();
                case 8 -> PlasticMoldingChamberBlockEntity.this.formingFluidAmount();
                case 9 -> PlasticMoldingChamberBlockEntity.this.batchFluidCapacity();
                case 10 -> PlasticMoldingChamberBlockEntity.this.energy;
                case 11 -> (structureComplete ? FLAG_STRUCTURE_COMPLETE : 0) | (gridCharging ? FLAG_GRID_CHARGING : 0);
                case 12 -> PlasticMoldingChamberBlockEntity.this.undoHistory.isEmpty() ? 0 : 1;
                case 13 -> PlasticMoldingChamberBlockEntity.this.typeOverrideCommitted ? 1 : 0;
                case 14 -> PlasticMoldingChamberBlockEntity.this.creativeOverrideLocked ? 1 : 0;
                case 15 -> PlasticMoldingChamberBlockEntity.this.formingMode().ordinal();
                case 16 -> PlasticMoldingChamberBlockEntity.this.cycleFormingMode.ordinal();
                case 17 -> PlasticMoldingChamberBlockEntity.this.printingComponentPresent() ? 1 : 0;
                case 18 -> PlasticMoldingChamberBlockEntity.this.printingProgress;
                case 19 -> PlasticMoldingChamberBlockEntity.this.printingTotal;
                case 20 -> PlasticMoldingChamberBlockEntity.this.printingDischargeOpen ? 1 : 0;
                case 21 -> PlasticMoldingChamberBlockEntity.this.redoHistory.isEmpty() ? 0 : 1;
                case 22 -> PlasticMoldingChamberBlockEntity.this.pigmentMask();
                case 23 -> {
                    FluidStack melt = PlasticMoldingChamberBlockEntity.this.stagingTank.getFluid();
                    yield PlasticMaterial.isMelt(melt) ? PlasticMeltColor.get(melt).getId() : -1;
                }
                case 24 -> PlasticMaterial.fromMelt(PlasticMoldingChamberBlockEntity.this.stagingTank.getFluid())
                    .orElse(PlasticMaterial.UNIVERSAL).ordinal();
                case 25, 29 -> resourceFilters[(index - 25) / 4].protocolId();
                case 26, 30 -> resourceLimits[(index - 25) / 4];
                case 27, 31 -> resourceEffectKinds[(index - 25) / 4].protocolId();
                case 28, 32 -> resourceEffectPulses[(index - 25) / 4];
                default -> 0;
            };
        }

        @Override
        public void set(int index, int value) {
        }

        @Override
        public int getCount() {
            return MENU_DATA_COUNT;
        }
    }
}
