package dev.anvilcraft.plasticraft.inventory;

import dev.anvilcraft.plasticraft.block.PlasticMoldingMachineState;
import dev.anvilcraft.plasticraft.block.entity.PlasticMoldingChamberBlockEntity;
import dev.anvilcraft.plasticraft.init.PlasticraftMenuTypes;
import dev.anvilcraft.plasticraft.init.block.PlasticraftBlocks;
import dev.anvilcraft.plasticraft.material.PlasticMaterial;
import dev.anvilcraft.plasticraft.molding.blueprint.MoldingBlueprintDisk;
import dev.anvilcraft.plasticraft.molding.blueprint.MoldingBlueprintSummary;
import dev.anvilcraft.plasticraft.molding.imprint.ImprintPalette;
import dev.anvilcraft.plasticraft.molding.imprint.ImprintPattern;
import dev.anvilcraft.plasticraft.molding.machine.MoldingFormingMode;
import dev.anvilcraft.plasticraft.molding.machine.MoldingProductionMode;
import dev.anvilcraft.plasticraft.molding.machine.MoldingResourceFilter;
import dev.anvilcraft.plasticraft.molding.machine.MoldingWaitReason;
import dev.anvilcraft.plasticraft.molding.model.EditableMoldingModel;
import dev.anvilcraft.plasticraft.molding.model.MoldingCommand;
import dev.anvilcraft.plasticraft.molding.model.MoldingModelStreams;
import dev.anvilcraft.plasticraft.molding.session.MoldingSessionSnapshot;
import dev.anvilcraft.plasticraft.network.MoldingSessionStatusPacket;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.ContainerData;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.inventory.SimpleContainerData;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.jspecify.annotations.Nullable;

import java.util.List;
import java.util.UUID;
import java.util.function.IntSupplier;

/** 成型舱界面菜单；模型编辑本身通过带修订号的语义命令同步。 */
public class PlasticMoldingChamberMenu extends AbstractContainerMenu {
    public static final int MACHINE_SLOT_COUNT = 4;
    public static final int PLAYER_SLOT_START = MACHINE_SLOT_COUNT;
    public static final int PLAYER_SLOT_END = PLAYER_SLOT_START + 36;
    private static final int PIGMENT_MASK_DATA = 22;
    private static final int IMPRINT_BASE_COLOR_DATA = 23;
    private static final int IMPRINT_MATERIAL_DATA = 24;
    private static final int RESOURCE_EFFECT_PULSE_DATA = 28;
    private static final int RESOURCE_DATA_STRIDE = 4;
    private static final PlasticMaterial[] IMPRINT_MATERIALS = PlasticMaterial.values();
    private final BlockPos chamberPos;
    private final Player player;
    private final ContainerData machineData;
    @Nullable
    private final PlasticMoldingChamberBlockEntity chamber;
    private UUID sessionId;
    private boolean writable;
    private String writerName;
    private long revision;
    private EditableMoldingModel model;
    private ImprintPattern imprintPattern;
    private boolean imprintWallpaper;
    private long imprintSnapshotGeneration;
    private long imprintResponseGeneration;
    private boolean imprintPaletteReady;
    private int predictedPigments;
    private final int[] initialResourceEffectPulses = {-1, -1};
    private List<MoldingBlueprintSummary> blueprints = List.of();
    private String selectedBlueprintFileId = "";
    private long blueprintListGeneration;
    private Component titleMessage = Component.empty();
    private long titleMessageGeneration;

    public PlasticMoldingChamberMenu(
        MenuType<?> type,
        int containerId,
        Inventory playerInventory,
        PlasticMoldingChamberBlockEntity chamber,
        MoldingSessionSnapshot snapshot
    ) {
        super(type, containerId);
        this.player = playerInventory.player;
        this.chamber = chamber;
        this.chamberPos = chamber.getBlockPos();
        this.sessionId = snapshot.sessionId();
        this.writable = snapshot.writable();
        this.writerName = snapshot.writerName();
        this.revision = snapshot.revision();
        this.model = snapshot.model();
        this.imprintPattern = snapshot.imprintPattern();
        this.imprintWallpaper = snapshot.imprintWallpaper();
        this.machineData = chamber.menuData();
        for (int index = 0; index < this.initialResourceEffectPulses.length; index++) {
            this.initialResourceEffectPulses[index] = this.resourceEffectPulse(index);
        }
        this.imprintPaletteReady = true;
        this.addSlots(chamber.inventory(), playerInventory);
        this.addDataSlots(this.machineData);
    }

    public PlasticMoldingChamberMenu(
        MenuType<?> type,
        int containerId,
        Inventory playerInventory,
        RegistryFriendlyByteBuf buffer
    ) {
        super(type, containerId);
        this.player = playerInventory.player;
        this.chamber = null;
        this.chamberPos = buffer.readBlockPos();
        this.sessionId = buffer.readUUID();
        this.writable = buffer.readBoolean();
        this.writerName = buffer.readUtf(64);
        this.revision = buffer.readVarLong();
        this.model = MoldingModelStreams.readModel(buffer);
        this.imprintPattern = ImprintPattern.STREAM_CODEC.decode(buffer);
        this.imprintWallpaper = buffer.readBoolean();
        this.machineData = new SimpleContainerData(PlasticMoldingChamberBlockEntity.MENU_DATA_COUNT);
        this.machineData.set(IMPRINT_BASE_COLOR_DATA, -1);
        for (int index = 0; index < this.initialResourceEffectPulses.length; index++) {
            this.machineData.set(26 + index * RESOURCE_DATA_STRIDE, PlasticMoldingChamberBlockEntity.DEFAULT_RESOURCE_LIMIT);
            this.machineData.set(RESOURCE_EFFECT_PULSE_DATA + index * RESOURCE_DATA_STRIDE, -1);
        }
        this.addSlots(PlasticMoldingChamberBlockEntity.createInventory(), playerInventory);
        this.addDataSlots(this.machineData);
    }

    public static void open(
        ServerPlayer player,
        PlasticMoldingChamberBlockEntity chamber,
        MoldingSessionSnapshot snapshot
    ) {
        player.openMenu(
            new SimpleMenuProvider(
                (containerId, inventory, ignored) -> new PlasticMoldingChamberMenu(
                    PlasticraftMenuTypes.PLASTIC_MOLDING_CHAMBER.get(),
                    containerId,
                    inventory,
                    chamber,
                    snapshot
                ),
                Component.translatable("container.anvilcraftplasticraft.plastic_molding_chamber")
            ),
            buffer -> {
                buffer.writeBlockPos(chamber.getBlockPos());
                buffer.writeUUID(snapshot.sessionId());
                buffer.writeBoolean(snapshot.writable());
                buffer.writeUtf(snapshot.writerName(), 64);
                buffer.writeVarLong(snapshot.revision());
                MoldingModelStreams.writeModel(buffer, snapshot.model());
                ImprintPattern.STREAM_CODEC.encode(buffer, snapshot.imprintPattern());
                buffer.writeBoolean(snapshot.imprintWallpaper());
            }
        );
    }

    public BlockPos chamberPos() {
        return this.chamberPos;
    }

    public UUID sessionId() {
        return this.sessionId;
    }

    public boolean writable() {
        return this.writable;
    }

    public ImprintPattern imprintPattern() {
        return this.imprintPattern;
    }

    public boolean imprintWallpaper() {
        return this.imprintWallpaper;
    }

    public long imprintSnapshotGeneration() {
        return this.imprintSnapshotGeneration;
    }

    public int pigmentMask() {
        return this.machineData.get(PIGMENT_MASK_DATA) & ImprintPalette.ALL_PIGMENTS;
    }

    public int effectivePigmentMask() {
        return ImprintPalette.effectivePigmentMask(this.imprintBaseColor(), this.pigmentMask());
    }

    public @Nullable DyeColor imprintBaseColor() {
        int color = this.machineData.get(IMPRINT_BASE_COLOR_DATA);
        return color < 0 ? null : DyeColor.byId(color);
    }

    public PlasticMaterial imprintMaterial() {
        return IMPRINT_MATERIALS[this.machineData.get(IMPRINT_MATERIAL_DATA)];
    }

    public void applyImprint(long revision, ImprintPattern pattern, boolean wallpaper) {
        this.revision = revision;
        this.imprintPattern = pattern;
        this.imprintWallpaper = wallpaper;
        this.imprintSnapshotGeneration++;
    }

    public void applyImprintResponse(long revision, ImprintPattern pattern, boolean wallpaper) {
        this.applyImprint(revision, pattern, wallpaper);
        this.imprintResponseGeneration++;
    }

    public long imprintResponseGeneration() {
        return this.imprintResponseGeneration;
    }

    public String writerName() {
        return this.writerName;
    }

    public long revision() {
        return this.revision;
    }

    public EditableMoldingModel model() {
        return this.model;
    }

    public List<MoldingBlueprintSummary> blueprints() {
        return this.blueprints;
    }

    public String selectedBlueprintFileId() {
        return this.selectedBlueprintFileId;
    }

    public long blueprintListGeneration() {
        return this.blueprintListGeneration;
    }

    public Component titleMessage() {
        return this.titleMessage;
    }

    public long titleMessageGeneration() {
        return this.titleMessageGeneration;
    }

    public void showTitleMessage(Component message) {
        this.titleMessage = message.copy();
        this.titleMessageGeneration++;
    }

    public static boolean showTitleMessage(Player player, BlockPos chamberPos, Component message) {
        if (!(player.containerMenu instanceof PlasticMoldingChamberMenu menu)
            || !menu.chamberPos.equals(chamberPos)) {
            return false;
        }
        menu.showTitleMessage(message);
        return true;
    }

    public void applyBlueprintList(List<MoldingBlueprintSummary> summaries, String selectedFileId) {
        this.blueprints = List.copyOf(summaries);
        this.selectedBlueprintFileId = selectedFileId;
        this.blueprintListGeneration++;
    }

    public PlasticMoldingMachineState machineState() {
        PlasticMoldingMachineState[] values = PlasticMoldingMachineState.values();
        return values[Math.clamp(this.machineData.get(0), 0, values.length - 1)];
    }

    public MoldingProductionMode productionMode() {
        MoldingProductionMode[] values = MoldingProductionMode.values();
        return values[Math.clamp(this.machineData.get(1), 0, values.length - 1)];
    }

    public MoldingFormingMode formingMode() {
        MoldingFormingMode[] values = MoldingFormingMode.values();
        return values[Math.clamp(this.machineData.get(15), 0, values.length - 1)];
    }

    public MoldingFormingMode cycleFormingMode() {
        MoldingFormingMode[] values = MoldingFormingMode.values();
        return values[Math.clamp(this.machineData.get(16), 0, values.length - 1)];
    }

    public boolean imprinting() {
        MoldingFormingMode mode = this.machineState() == PlasticMoldingMachineState.EDITABLE
            ? this.formingMode() : this.cycleFormingMode();
        return this.imprintPaletteReady && mode == MoldingFormingMode.IMPRINTING;
    }

    public int printingProgress() {
        return this.machineData.get(18);
    }

    public int printingTotal() {
        return this.machineData.get(19);
    }

    public boolean printingComponentPresent() {
        return this.machineData.get(17) != 0;
    }

    public boolean printingDischargeOpen() {
        return this.machineData.get(20) != 0;
    }

    public MoldingWaitReason waitReason() {
        MoldingWaitReason[] values = MoldingWaitReason.values();
        return values[Math.clamp(this.machineData.get(2), 0, values.length - 1)];
    }

    public int clayLimit() {
        return Math.clamp(
            this.machineData.get(3),
            PlasticMoldingChamberBlockEntity.CLAY_LIMIT_MIN,
            PlasticMoldingChamberBlockEntity.CLAY_LIMIT_MAX
        );
    }

    public MoldingResourceFilter resourceFilter(int index) {
        return MoldingResourceFilter.fromProtocolId(this.machineData.get(25 + index * RESOURCE_DATA_STRIDE));
    }

    public int resourceLimit(int index) {
        return this.machineData.get(26 + index * RESOURCE_DATA_STRIDE);
    }

    public int resourceEffectKind(int index) {
        return this.machineData.get(27 + index * RESOURCE_DATA_STRIDE);
    }

    /** 客户端收到首个服务端计数之前返回 -1。 */
    public int resourceEffectPulse(int index) {
        return this.machineData.get(RESOURCE_EFFECT_PULSE_DATA + index * RESOURCE_DATA_STRIDE);
    }

    /** 首次渲染前可能已收到资源生效包，保留打开菜单时的计数以区分历史脉冲。 */
    public int initialResourceEffectPulse(int index) {
        return this.initialResourceEffectPulses[index];
    }

    public int moldedClayBalls() {
        return this.machineData.get(4);
    }

    public int requiredClayBalls() {
        return this.machineData.get(5);
    }

    public int moldFillProgress() {
        return this.machineData.get(6);
    }

    public int stagingFluidAmount() {
        return this.machineData.get(7);
    }

    public int batchFluidAmount() {
        return this.machineData.get(8);
    }

    public int batchFluidCapacity() {
        return this.machineData.get(9);
    }

    public int energyStored() {
        return this.machineData.get(10);
    }

    public boolean structureComplete() {
        return (this.machineData.get(11) & PlasticMoldingChamberBlockEntity.FLAG_STRUCTURE_COMPLETE) != 0;
    }

    public boolean gridCharging() {
        return (this.machineData.get(11) & PlasticMoldingChamberBlockEntity.FLAG_GRID_CHARGING) != 0;
    }

    public boolean canUndo() {
        return this.machineData.get(12) != 0;
    }

    public boolean canRedo() {
        return this.machineData.get(21) != 0;
    }

    public boolean typeOverrideCommitted() {
        return this.machineData.get(13) != 0;
    }

    public boolean creativeOverrideLocked() {
        return this.machineData.get(14) != 0;
    }

    public boolean modelEditable() {
        return this.machineState() == PlasticMoldingMachineState.EDITABLE
            && (this.chamber != null && this.player instanceof ServerPlayer serverPlayer
                ? this.chamber.isWriter(serverPlayer, this.sessionId) : this.writable);
    }

    public void applySnapshot(MoldingSessionSnapshot snapshot) {
        this.sessionId = snapshot.sessionId();
        this.writable = snapshot.writable();
        this.writerName = snapshot.writerName();
        this.model = snapshot.model();
        this.applyImprint(snapshot.revision(), snapshot.imprintPattern(), snapshot.imprintWallpaper());
    }

    public void applyWriterStatus(@Nullable UUID writerId, String currentWriterName) {
        this.writerName = currentWriterName;
        this.writable = writerId != null && writerId.equals(this.player.getUUID());
    }

    public boolean applyDelta(long baseRevision, long newRevision, MoldingCommand command) {
        if (this.revision != baseRevision || newRevision != baseRevision + 1L) return false;
        try {
            this.model = command.apply(this.model);
            this.revision = newRevision;
            return true;
        } catch (RuntimeException exception) {
            return false;
        }
    }

    @Override
    public boolean stillValid(Player player) {
        return (this.chamber == null || !this.chamber.isRemoved()
            && this.chamber.getLevel() == player.level()
            && player.level().getBlockEntity(this.chamberPos) == this.chamber)
            && player.level().getBlockState(this.chamberPos).is(PlasticraftBlocks.PLASTIC_MOLDING_CHAMBER.get())
            && player.distanceToSqr(this.chamberPos.getCenter()) <= 64.0D;
    }

    public boolean isForChamber(BlockPos pos) {
        return this.chamberPos.equals(pos);
    }

    @Override
    public void setData(int id, int value) {
        super.setData(id, value);
        if (id == PIGMENT_MASK_DATA) {
            this.predictedPigments &= ~value;
        } else if (id == IMPRINT_MATERIAL_DATA) {
            // 首次同步会依次下发颜料、熔体底色和材料，此时才能按本机色板恢复编辑颜色。
            this.imprintPaletteReady = true;
        } else if (id == RESOURCE_EFFECT_PULSE_DATA || id == RESOURCE_EFFECT_PULSE_DATA + RESOURCE_DATA_STRIDE) {
            int index = (id - RESOURCE_EFFECT_PULSE_DATA) / RESOURCE_DATA_STRIDE;
            if (this.initialResourceEffectPulses[index] < 0) {
                this.initialResourceEffectPulses[index] = value;
            }
        }
    }

    @Override
    public void setItem(int slot, int stateId, ItemStack stack) {
        super.setItem(slot, stateId, stack);
        DyeColor dye = PlasticMoldingChamberBlockEntity.imprintDyeColor(stack);
        if (dye != null) {
            this.predictedPigments &= ~(1 << dye.getId());
        }
    }

    @Override
    public void initializeContents(int stateId, List<ItemStack> stacks, ItemStack carried) {
        super.initializeContents(stateId, stacks, carried);
        this.predictedPigments = 0;
    }

    @Override
    public void clicked(int slotIndex, int button, ClickType input, Player player) {
        if (this.chamber != null && !this.stillValid(player)) {
            return;
        }
        if (slotIndex == PlasticMoldingChamberBlockEntity.DISK_SLOT && !this.getSlot(slotIndex).isActive()) {
            return;
        }
        if (slotIndex == PlasticMoldingChamberBlockEntity.CLAY_SLOT || slotIndex == PlasticMoldingChamberBlockEntity.RESOURCE_SLOT
            || slotIndex == PlasticMoldingChamberBlockEntity.RESOURCE_SLOT_2) {
            Slot slot = this.getSlot(slotIndex);
            ItemStack stored = slot.getItem();
            // 数字键会将整组直接写入背包，扩容槽只能交换玩家可持有的一组。
            if (input == ClickType.SWAP && (button >= 0 && button < 9 || button == 40)
                && stored.getCount() > stored.getMaxStackSize()) {
                if (player.getInventory().getItem(button).isEmpty() && slot.mayPickup(player)) {
                    player.getInventory().setItem(button, slot.safeTake(stored.getMaxStackSize(), Integer.MAX_VALUE, player));
                }
                return;
            }
        }
        super.clicked(slotIndex, button, input, player);
    }

    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        if (this.chamber != null && !this.stillValid(player)) {
            return ItemStack.EMPTY;
        }
        Slot slot = this.slots.get(index);
        if (!slot.hasItem()) {
            return ItemStack.EMPTY;
        }
        ItemStack stack = slot.getItem();
        if (index >= MACHINE_SLOT_COUNT && this.formingMode() == MoldingFormingMode.IMPRINTING && this.modelEditable()) {
            DyeColor dye = PlasticMoldingChamberBlockEntity.imprintDyeColor(stack);
            if (dye != null) {
                this.quickMovePigment(player, slot, stack, dye);
                // 原版会在返回同类物品时重复快捷移动，投入染料只处理一次。
                return ItemStack.EMPTY;
            }
        }
        ItemStack copy = stack.copy();
        if (index < MACHINE_SLOT_COUNT) {
            if (!slot.mayPickup(player)) {
                return ItemStack.EMPTY;
            }
            if (!this.moveItemStackTo(stack, PLAYER_SLOT_START, PLAYER_SLOT_END, true)) {
                return ItemStack.EMPTY;
            }
        } else if (stack.is(Items.CLAY_BALL)) {
            this.getSlot(PlasticMoldingChamberBlockEntity.CLAY_SLOT).safeInsert(stack);
        } else if (MoldingBlueprintDisk.isStructureDisk(stack)) {
            if (!this.getSlot(PlasticMoldingChamberBlockEntity.DISK_SLOT).mayPlace(stack)
                || !this.moveItemStackTo(stack, PlasticMoldingChamberBlockEntity.DISK_SLOT, 2, false)) {
                return ItemStack.EMPTY;
            }
        } else {
            Slot first = this.getSlot(PlasticMoldingChamberBlockEntity.RESOURCE_SLOT);
            Slot second = this.getSlot(PlasticMoldingChamberBlockEntity.RESOURCE_SLOT_2);
            if (!first.hasItem() && ItemStack.isSameItemSameComponents(second.getItem(), stack)) {
                second.safeInsert(stack);
                first.safeInsert(stack);
            } else {
                first.safeInsert(stack);
                second.safeInsert(stack);
            }
        }
        if (stack.getCount() == copy.getCount()) {
            return ItemStack.EMPTY;
        }
        if (stack.isEmpty()) {
            slot.setByPlayer(ItemStack.EMPTY);
        } else {
            slot.setChanged();
        }
        return copy;
    }

    private void quickMovePigment(Player player, Slot slot, ItemStack stack, DyeColor dye) {
        if (this.chamber == null) {
            int pigment = 1 << dye.getId();
            if (this.printingDischargeOpen() || player.hasInfiniteMaterials()
                || ((this.pigmentMask() | this.predictedPigments) & pigment) != 0) {
                return;
            }
            this.predictedPigments |= pigment;
            stack.shrink(1);
        } else if (!(player instanceof ServerPlayer serverPlayer)
            || !this.chamber.addPigmentFromStack(serverPlayer, this.sessionId, stack)) {
            return;
        }
        slot.setByPlayer(stack.isEmpty() ? ItemStack.EMPTY : stack);
        if (this.chamber != null) {
            this.broadcastChanges();
        }
    }

    @Override
    public void removed(Player player) {
        super.removed(player);
        if (player instanceof ServerPlayer serverPlayer && this.chamber != null) {
            if (this.chamber.releaseSession(serverPlayer, this.sessionId)) {
                MoldingSessionStatusPacket.broadcast(serverPlayer.serverLevel(), this.chamber);
            }
        }
    }

    private void addSlots(Container machine, Inventory inventory) {
        this.addSlot(new FilteredSlot(
            machine,
            PlasticMoldingChamberBlockEntity.CLAY_SLOT,
            -10000,
            -10000,
            Filter.CLAY,
            () -> PlasticMoldingChamberBlockEntity.clayCapacity(this.clayLimit(), this.stagingFluidAmount())
        ));
        this.addSlot(new FilteredSlot(
            machine,
            PlasticMoldingChamberBlockEntity.DISK_SLOT,
            288,
            171,
            Filter.DISK,
            () -> 1
        ));
        this.addSlot(new ResourceSlot(machine, PlasticMoldingChamberBlockEntity.RESOURCE_SLOT, 42, 180, 0));
        this.addSlot(new ResourceSlot(machine, PlasticMoldingChamberBlockEntity.RESOURCE_SLOT_2, 64, 180, 1));
        for (int row = 0; row < 3; row++) {
            for (int column = 0; column < 9; column++) {
                this.addSlot(new Slot(inventory, column + row * 9 + 9, 94 + column * 18, 144 + row * 18));
            }
        }
        for (int column = 0; column < 9; column++) {
            this.addSlot(new Slot(inventory, column, 94 + column * 18, 202));
        }
    }

    private enum Filter {
        CLAY,
        DISK
    }

    private final class FilteredSlot extends Slot {
        private final Filter filter;
        private final IntSupplier limit;

        private FilteredSlot(
            Container container,
            int slot,
            int x,
            int y,
            Filter filter,
            IntSupplier limit
        ) {
            super(container, slot, x, y);
            this.filter = filter;
            this.limit = limit;
        }

        @Override
        public boolean mayPlace(ItemStack stack) {
            return switch (this.filter) {
                case CLAY -> stack.is(Items.CLAY_BALL) && this.getItem().getCount() < this.getMaxStackSize()
                    && (this.getItem().getCount() <= this.getItem().getMaxStackSize()
                    || ItemStack.isSameItemSameComponents(this.getItem(), stack));
                case DISK -> this.isActive() && MoldingBlueprintDisk.isStructureDisk(stack);
            };
        }

        @Override
        public boolean isActive() {
            return this.filter != Filter.DISK || !imprinting() || modelEditable();
        }

        @Override
        public ItemStack remove(int amount) {
            return super.remove(this.filter == Filter.CLAY ? Math.min(amount, this.getItem().getMaxStackSize()) : amount);
        }

        @Override
        public boolean mayPickup(Player player) {
            return this.isActive() && super.mayPickup(player);
        }

        @Override
        public int getMaxStackSize() {
            return this.limit.getAsInt();
        }

        @Override
        public int getMaxStackSize(ItemStack stack) {
            return this.limit.getAsInt();
        }
    }

    /** 拖拽分配与点击投料均使用成型舱设定的容量。 */
    public final class ResourceSlot extends Slot {
        private final int resourceIndex;

        private ResourceSlot(Container container, int slot, int x, int y, int resourceIndex) {
            super(container, slot, x, y);
            this.resourceIndex = resourceIndex;
        }

        @Override
        public ItemStack safeInsert(ItemStack stack, int increment) {
            // 降低上限不会移除已有存货，原版负余量会反向增加光标堆叠。
            if (this.getItem().getCount() >= this.getMaxStackSize(stack)) {
                return stack;
            }
            return super.safeInsert(stack, increment);
        }

        @Override
        public boolean mayPlace(ItemStack stack) {
            ItemStack stored = this.getItem();
            // 光标交换也会在单格拖拽结束时触发，超出单组时只允许合堆。
            return resourceFilter(this.resourceIndex).matches(stack) && (stored.getCount() <= stored.getMaxStackSize()
                || ItemStack.isSameItemSameComponents(stored, stack));
        }

        @Override
        public int getMaxStackSize() {
            return resourceLimit(this.resourceIndex);
        }

        @Override
        public int getMaxStackSize(ItemStack stack) {
            return resourceLimit(this.resourceIndex);
        }

        @Override
        public ItemStack remove(int amount) {
            return super.remove(Math.min(amount, this.getItem().getMaxStackSize()));
        }

        @Override
        public boolean mayPickup(Player player) {
            return !creativeOverrideLocked() || !PlasticMoldingChamberBlockEntity.isCreativeGenerator(this.getItem());
        }
    }
}
