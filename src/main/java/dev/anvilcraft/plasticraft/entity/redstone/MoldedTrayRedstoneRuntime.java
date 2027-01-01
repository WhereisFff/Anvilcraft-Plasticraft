package dev.anvilcraft.plasticraft.entity.redstone;

import dev.anvilcraft.plasticraft.entity.UniversalPlasticEntity;
import dev.anvilcraft.plasticraft.entity.chute.MoldedChute;
import dev.anvilcraft.plasticraft.init.PlasticraftMenuTypes;
import dev.anvilcraft.plasticraft.molding.product.MoldedPlasticData;
import dev.anvilcraft.plasticraft.molding.product.MoldedTrayCell;
import dev.anvilcraft.plasticraft.molding.product.MoldedTrayComponent;
import dev.anvilcraft.plasticraft.molding.type.MoldingProductTypes;
import dev.dubhe.anvilcraft.api.item.IDiskCloneable;
import dev.dubhe.anvilcraft.block.entity.AdvancedComparatorBlockEntity;
import dev.dubhe.anvilcraft.block.entity.ItemDetectorBlockEntity;
import dev.dubhe.anvilcraft.block.entity.PulseGeneratorBlockEntity;
import dev.dubhe.anvilcraft.init.item.ModComponents;
import dev.dubhe.anvilcraft.init.item.ModItems;
import dev.dubhe.anvilcraft.inventory.AdvancedComparatorMenu;
import dev.dubhe.anvilcraft.inventory.ItemDetectorMenu;
import dev.dubhe.anvilcraft.inventory.PulseGeneratorMenu;
import dev.dubhe.anvilcraft.item.property.component.DiskData;
import dev.dubhe.anvilcraft.item.utility.DiskItem;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Prediction;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.entity.decoration.ItemFrame;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.SignalGetter;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.storage.TagValueInput;
import net.minecraft.world.level.storage.TagValueOutput;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.ticks.TickPriority;

import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.function.ToIntFunction;

/** 支架元件的加载、行为分派、端口查询与运行状态持久化。 */
public final class MoldedTrayRedstoneRuntime {
    private final UniversalPlasticEntity host;
    private final MoldedTrayRedstoneRuntimeManager manager;
    private final MoldedTrayCell cell;
    private MoldedTrayComponent loadedComponent;
    private BlockEntity blockEntity;
    private int remainingTicks;
    private List<Long> torchToggleTimes = List.of();
    private int detectorOutput;
    private boolean initialized;
    private boolean ticking;

    MoldedTrayRedstoneRuntime(
        UniversalPlasticEntity host,
        MoldedTrayRedstoneRuntimeManager manager,
        MoldedTrayCell cell
    ) {
        this.host = Objects.requireNonNull(host, "host");
        this.manager = Objects.requireNonNull(manager, "manager");
        this.cell = Objects.requireNonNull(cell, "cell");
    }

    public void tick() {
        if (this.host.level().isClientSide() || !(this.host.level() instanceof ServerLevel)) return;
        MoldedTrayComponent component = this.currentComponent();
        if (component == null) {
            MoldedTrayRedstoneScheduler.cancel(this);
            this.removeNetwork();
            return;
        }
        this.ensureLoaded(component);
        MoldedTrayRedstoneScheduler.relocateIfNeeded(this);
        if (this.blockEntity != null) this.blockEntity.setBlockState(this.loadedComponent.state());
        this.ticking = true;
        boolean changed;
        try {
            BlockState state = this.state();
            MoldedTrayRedstoneBehavior behavior = MoldedTrayRedstoneBehaviors.find(state);
            changed = behavior.tick(this, state);
        } finally {
            this.ticking = false;
        }
        MoldedTrayComponent snapshot = this.snapshot();
        this.persistSnapshot(snapshot, changed);
        MoldedTrayRedstoneNetwork.update(this.host, this.cell, snapshot);
    }

    public void flush() {
        MoldedTrayComponent component = this.currentComponent();
        if (component == null) {
            this.removeNetwork();
            return;
        }
        this.ensureLoaded(component);
        MoldedTrayComponent snapshot = this.snapshot();
        this.persistSnapshot(snapshot, true);
        MoldedTrayRedstoneNetwork.update(this.host, this.cell, snapshot);
    }

    public void persist() {
        MoldedTrayComponent component = this.currentComponent();
        if (component == null) return;
        this.ensureLoaded(component);
        this.persistSnapshot(this.snapshot(), true);
    }

    /** 将尚未落盘的倒计时写入即将掉落的物品。 */
    public void applyTo(ItemStack stack) {
        MoldedPlasticData.get(stack)
            .filter(data -> MoldingProductTypes.isTray(data.finalType()))
            .ifPresent(data -> data.contents().trayComponent(this.cell).ifPresent(stored -> {
                MoldedTrayComponent current = this.loadedComponent == null
                    || !sameConfiguration(this.loadedComponent, stored)
                    ? stored
                    : this.snapshot();
                MoldedPlasticData.set(
                    stack,
                    data.withContents(data.contents().withTrayComponent(this.cell, Optional.of(current)))
                );
            }));
    }

    public BlockEntity blockEntity() {
        MoldedTrayComponent component = this.currentComponent();
        if (component == null) return null;
        this.ensureLoaded(component);
        return this.blockEntity;
    }

    public void remove() {
        MoldedTrayRedstoneScheduler.cancel(this);
        this.removeNetwork();
        this.blockEntity = null;
        this.loadedComponent = null;
        this.initialized = false;
    }

    public InteractionResult interact(Player player, InteractionHand hand) {
        MoldedTrayComponent component = this.currentComponent();
        if (component == null) return InteractionResult.PASS;
        this.ensureLoaded(component);
        ItemStack held = player.getItemInHand(hand);
        BlockState state = this.state();
        MoldedTrayRedstoneBehavior behavior = MoldedTrayRedstoneBehaviors.find(state);
        if (behavior.supportsStructureDisk() && held.is(ModItems.DISK.get())) {
            InteractionResult diskResult = this.useDisk(player, hand);
            if (diskResult != InteractionResult.PASS) return diskResult;
        }
        return behavior.interact(this, player, hand, state);
    }

    public boolean extract(Player player) {
        MoldedTrayComponent component = this.currentComponent();
        if (component == null) return false;
        this.ensureLoaded(component);
        ItemStack result = MoldedTrayComponentSupport.extractionStack(
            this.snapshot(),
            this.blockEntity,
            player.level()
        );
        player.getInventory().placeItemBackInInventory(result, Prediction.SERVER_ONLY);
        this.host.plasticraft$clearTrayComponent(this.cell);
        this.remove();
        this.manager.publish();
        return true;
    }

    public boolean isTicking() {
        return this.ticking;
    }

    InteractionResult openMenu(Player player) {
        if (!(player instanceof ServerPlayer serverPlayer) || this.blockEntity == null) {
            return InteractionResult.SUCCESS;
        }
        BlockPos menuPosition = MoldedTrayRedstoneNetwork.componentPosition(this.host, this.cell);
        BlockEntity menuEntity = this.blockEntity;
        MenuProvider provider = new MenuProvider() {
            @Override
            public Component getDisplayName() {
                return menuEntity.getBlockState().getBlock().getName();
            }

            @Override
            public AbstractContainerMenu createMenu(int id, Inventory inventory, Player menuPlayer) {
                if (menuEntity instanceof PulseGeneratorBlockEntity pulse) {
                    return new PulseGeneratorMenu(
                        PlasticraftMenuTypes.TRAY_PULSE_GENERATOR.get(), id, inventory, pulse
                    ) {
                        @Override
                        public boolean stillValid(Player candidate) {
                            return MoldedTrayRedstoneRuntime.this.menuStillValid(candidate, menuEntity);
                        }

                        @Override
                        public void removed(Player candidate) {
                            MoldedTrayRedstoneRuntime.this.closeMenu(menuEntity);
                            super.removed(candidate);
                        }
                    };
                }
                if (menuEntity instanceof ItemDetectorBlockEntity detector) {
                    return new ItemDetectorMenu(
                        PlasticraftMenuTypes.TRAY_ITEM_DETECTOR.get(), id, inventory, detector
                    ) {
                        @Override
                        public boolean stillValid(Player candidate) {
                            return MoldedTrayRedstoneRuntime.this.menuStillValid(candidate, menuEntity);
                        }

                        @Override
                        public void removed(Player candidate) {
                            MoldedTrayRedstoneRuntime.this.closeMenu(menuEntity);
                            super.removed(candidate);
                        }
                    };
                }
                if (menuEntity instanceof AdvancedComparatorBlockEntity comparator) {
                    return new AdvancedComparatorMenu(
                        PlasticraftMenuTypes.TRAY_ADVANCED_COMPARATOR.get(), id, inventory, comparator
                    ) {
                        @Override
                        public boolean stillValid(Player candidate) {
                            return MoldedTrayRedstoneRuntime.this.menuStillValid(candidate, menuEntity);
                        }

                        @Override
                        public void removed(Player candidate) {
                            MoldedTrayRedstoneRuntime.this.closeMenu(menuEntity);
                            super.removed(candidate);
                        }
                    };
                }
                return null;
            }

            @Override
            public void writeClientSideData(ServerPlayer opener, AbstractContainerMenu menu, RegistryFriendlyByteBuf buffer) {
                buffer.writeBlockPos(menuPosition);
                buffer.writeVarInt(MoldedTrayRedstoneRuntime.this.host.getId());
                buffer.writeVarInt(MoldedTrayRedstoneRuntime.this.cell.index());
                MoldedTrayComponent.STREAM_CODEC.encode(buffer, MoldedTrayRedstoneRuntime.this.snapshot());
            }
        };
        serverPlayer.openMenu(provider);
        return InteractionResult.CONSUME;
    }

    UniversalPlasticEntity host() {
        return this.host;
    }

    MoldedTrayCell cell() {
        return this.cell;
    }

    ServerLevel serverLevel() {
        return (ServerLevel) this.host.level();
    }

    MoldedTrayComponent loadedComponent() {
        return this.loadedComponent;
    }

    BlockEntity cachedBlockEntity() {
        return this.blockEntity;
    }

    BlockState state() {
        return this.blockEntity == null ? this.loadedComponent.state() : this.blockEntity.getBlockState();
    }

    void setState(BlockState state) {
        if (this.blockEntity != null) this.blockEntity.setBlockState(state);
        this.loadedComponent = this.loadedComponent.withState(state);
    }

    int remainingTicks() {
        return MoldedTrayRedstoneScheduler.remainingTicks(this, this.remainingTicks);
    }

    void remainingTicks(int ticks) {
        this.remainingTicks = ticks;
    }

    void scheduleTick(int delay, TickPriority priority) {
        this.remainingTicks = delay;
        MoldedTrayRedstoneScheduler.scheduleTick(this, delay, priority);
    }

    void scheduleBlockEvent(int eventId) {
        this.remainingTicks = 0;
        MoldedTrayRedstoneScheduler.scheduleBlockEvent(this, eventId);
    }

    void cancelScheduledAction() {
        this.remainingTicks = 0;
        MoldedTrayRedstoneScheduler.cancel(this);
    }

    List<Long> torchToggleTimes() {
        return this.torchToggleTimes;
    }

    void torchToggleTimes(List<Long> toggleTimes) {
        this.torchToggleTimes = List.copyOf(toggleTimes);
    }

    int detectorOutput() {
        return this.detectorOutput;
    }

    void detectorOutput(int output) {
        this.detectorOutput = Math.clamp(output, 0, 15);
    }

    int inputSignal(Direction localDirection) {
        OptionalInt internal = this.manager.internalSignal(this.cell, localDirection, false);
        if (internal.isPresent()) return internal.getAsInt();
        Direction worldDirection = this.host.getOrientation().worldDirection(localDirection);
        return this.nearestSignal(
            localDirection,
            source -> MoldedTrayRedstoneNetwork.excludingHost(
                this.host,
                () -> MoldedRedstoneSignals.activationSignal(
                    (SignalGetter) this.host.level(),
                    source,
                    worldDirection
                )
            )
        );
    }

    int comparatorInput(Direction localDirection) {
        OptionalInt internal = this.manager.internalSignal(this.cell, localDirection, false);
        if (internal.isPresent()) return internal.getAsInt();
        Direction worldDirection = this.host.getOrientation().worldDirection(localDirection);
        return this.nearestSignal(
            localDirection,
            source -> this.comparatorSignalAt(source, worldDirection)
        );
    }

    int sideSignal(Direction localDirection, boolean diodesOnly) {
        OptionalInt internal = this.manager.internalSignal(this.cell, localDirection, diodesOnly);
        if (internal.isPresent()) return internal.getAsInt();
        Direction worldDirection = this.host.getOrientation().worldDirection(localDirection);
        return this.nearestSignal(
            localDirection,
            source -> MoldedTrayRedstoneNetwork.excludingHost(
                this.host,
                () -> ((SignalGetter) this.host.level()).getControlInputSignal(
                    source,
                    worldDirection,
                    diodesOnly
                )
            )
        );
    }

    boolean shouldPrioritizeDiode(Direction inputDirection) {
        Optional<Boolean> internal = this.manager.internalDiodePriority(this.cell, inputDirection.getOpposite());
        if (internal.isPresent()) return internal.orElseThrow();
        return MoldedTrayRedstoneNetwork.shouldPrioritizeDiode(
            this.host,
            this.cell,
            inputDirection.getOpposite()
        );
    }

    void persistIfChanged() {
        this.persistSnapshot(this.snapshot(), true);
    }

    void persistAndPublish() {
        MoldedTrayComponent snapshot = this.snapshot();
        this.persistSnapshot(snapshot, true);
        MoldedTrayRedstoneNetwork.update(this.host, this.cell, snapshot);
    }

    void publishNetwork() {
        MoldedTrayRedstoneNetwork.update(this.host, this.cell, this.snapshot());
    }

    void runScheduledTick() {
        this.runScheduledAction(null);
    }

    void runBlockEvent(int eventId) {
        this.runScheduledAction(eventId);
    }

    private InteractionResult useDisk(Player player, InteractionHand hand) {
        if (!(this.blockEntity instanceof IDiskCloneable cloneable)) return InteractionResult.PASS;
        if (!player.getAbilities().mayBuild) return InteractionResult.PASS;
        if (player.isShiftKeyDown()) return InteractionResult.FAIL;
        if (player.level().isClientSide()) return InteractionResult.SUCCESS;

        ItemStack disk = player.getItemInHand(hand);
        if (DiskItem.hasDataStored(disk)) {
            CompoundTag data = DiskItem.getData(disk);
            if (!isDiskCompatible(data, this.blockEntity, cloneable)) {
                player.sendOverlayMessage(
                    Component.translatable("message.anvilcraft.disk.data_incompatible")
                        .withStyle(ChatFormatting.RED)
                );
                return InteractionResult.FAIL;
            }
            cloneable.applyDiskData(TagValueInput.create(ProblemReporter.DISCARDING, player.registryAccess(), data));
            player.sendOverlayMessage(
                Component.translatable("message.anvilcraft.disk.data_applied")
            );
        } else {
            TagValueOutput output = TagValueOutput.createWithContext(ProblemReporter.DISCARDING, player.registryAccess());
            cloneable.storeDiskData(output);
            output.store("StoredBlock", BuiltInRegistries.BLOCK.byNameCodec(), this.blockEntity.getBlockState().getBlock());
            CompoundTag data = output.buildResult();
            data.putString(
                "StoredFrom",
                BuiltInRegistries.BLOCK_ENTITY_TYPE.getKey(this.blockEntity.getType()).toString()
            );
            CompoundTag groups = new CompoundTag();
            List<String> compatibleGroups = cloneable.getDiskCompatibleGroups();
            groups.putInt("Size", compatibleGroups.size());
            for (int index = 0; index < compatibleGroups.size(); index++) {
                groups.putString("Group" + index, compatibleGroups.get(index));
            }
            data.put("CompatibleGroups", groups);
            disk.set(ModComponents.DISK_DATA, new DiskData(data));
            player.sendOverlayMessage(
                Component.translatable("message.anvilcraft.disk.data_stored")
            );
        }
        this.persistIfChanged();
        return InteractionResult.SUCCESS;
    }

    private static boolean isDiskCompatible(
        CompoundTag data,
        BlockEntity blockEntity,
        IDiskCloneable cloneable
    ) {
        String targetType = BuiltInRegistries.BLOCK_ENTITY_TYPE.getKey(blockEntity.getType()).toString();
        if (targetType.equals(data.getStringOr("StoredFrom", ""))) return true;
        if (!data.contains("CompatibleGroups")) return false;
        List<String> targetGroups = cloneable.getDiskCompatibleGroups();
        CompoundTag storedGroups = data.getCompoundOrEmpty("CompatibleGroups");
        return storedGroups.keySet().stream()
            .map(key -> storedGroups.getStringOr(key, ""))
            .anyMatch(targetGroups::contains);
    }

    private boolean menuStillValid(Player player, BlockEntity expected) {
        return player.level() == this.host.level()
            && player.distanceToSqr(this.host) <= 64
            && this.ownsMenu(expected);
    }

    private boolean ownsMenu(BlockEntity expected) {
        return this.host.isAlive() && this.blockEntity == expected && this.loadedComponent != null
            && sameConfiguration(this.loadedComponent, this.currentComponent());
    }

    private void closeMenu(BlockEntity expected) {
        if (this.ownsMenu(expected)) {
            this.flush();
        }
    }

    private MoldedTrayComponent currentComponent() {
        return this.host.getMoldedData()
            .filter(data -> MoldingProductTypes.isTray(data.finalType()))
            .flatMap(data -> data.contents().trayComponent(this.cell))
            .orElse(null);
    }

    private void ensureLoaded(MoldedTrayComponent component) {
        boolean configurationChanged = !this.initialized
            || this.loadedComponent == null
            || !sameConfiguration(this.loadedComponent, component);
        if (!configurationChanged) return;

        MoldedTrayRedstoneScheduler.cancel(this);
        this.loadedComponent = component;
        this.remainingTicks = component.scheduledTicks();
        this.torchToggleTimes = List.copyOf(component.torchToggleTimes());
        this.detectorOutput = 0;
        this.blockEntity = MoldedTrayComponentSupport.createBlockEntity(component, this.host, this.cell);
        this.initialized = true;
        if (this.blockEntity != null) this.blockEntity.setBlockState(component.state());
        MoldedTrayRedstoneBehavior behavior = MoldedTrayRedstoneBehaviors.find(component.state());
        behavior.loadRuntime(this, component);
        if (!this.host.level().isClientSide()) behavior.resumeScheduledAction(this, component);
    }

    private void runScheduledAction(Integer eventId) {
        if (!(this.host.level() instanceof ServerLevel) || this.host.isRemoved()) return;
        MoldedTrayComponent component = this.currentComponent();
        if (component == null) {
            this.remove();
            return;
        }
        boolean configurationChanged = !this.initialized
            || this.loadedComponent == null
            || !sameConfiguration(this.loadedComponent, component);
        this.ensureLoaded(component);
        if (configurationChanged) {
            MoldedTrayRedstoneNetwork.update(this.host, this.cell, this.snapshot());
            return;
        }

        this.remainingTicks = 0;
        if (this.blockEntity != null) this.blockEntity.setBlockState(this.loadedComponent.state());
        this.ticking = true;
        try {
            BlockState state = this.state();
            MoldedTrayRedstoneBehavior behavior = MoldedTrayRedstoneBehaviors.find(state);
            if (eventId == null) behavior.scheduledTick(this, state);
            else behavior.blockEvent(this, state, eventId);
        } finally {
            this.ticking = false;
        }
        MoldedTrayComponent snapshot = this.snapshot();
        this.persistSnapshot(snapshot, true);
        MoldedTrayRedstoneNetwork.update(this.host, this.cell, snapshot);
        // 持续零刻的脉冲会在宿主下一次更新前结束，同支架的接收端需在两个边沿立即采样。
        if (this.blockEntity instanceof PulseGeneratorBlockEntity
            && component.state().getValue(BlockStateProperties.POWERED) != snapshot.state().getValue(BlockStateProperties.POWERED)) {
            Direction output = snapshot.state().getValue(BlockStateProperties.HORIZONTAL_FACING).getOpposite();
            this.cell.relative(output).ifPresent(cell -> this.manager.runtime(cell).receivePulse());
        }
    }

    private void receivePulse() {
        MoldedTrayComponent component = this.currentComponent();
        if (component == null || this.ticking) {
            return;
        }
        var behavior = MoldedTrayRedstoneBehaviors.find(component.state());
        if (behavior.isDiode() || behavior instanceof MoldedTrayPulseGeneratorBehavior
            || behavior instanceof MoldedTrayAdvancedComparatorBehavior) {
            this.tick();
        }
    }

    private static boolean sameConfiguration(MoldedTrayComponent first, MoldedTrayComponent second) {
        return first.hasSameConfiguration(second);
    }

    private int nearestSignal(
        Direction localDirection,
        ToIntFunction<BlockPos> signalAt
    ) {
        for (List<BlockPos> layer : MoldedTrayRedstoneNetwork.inputCandidateLayers(
            this.host,
            this.cell,
            localDirection
        )) {
            int signal = 0;
            for (BlockPos position : layer) {
                signal = Math.max(signal, Math.clamp(signalAt.applyAsInt(position), 0, 15));
            }
            if (signal > 0) return signal;
        }
        return 0;
    }

    private int comparatorSignalAt(BlockPos source, Direction worldDirection) {
        int signal = MoldedTrayRedstoneNetwork.excludingHost(
            this.host,
            () -> MoldedRedstoneSignals.activationSignal(
                (SignalGetter) this.host.level(),
                source,
                worldDirection
            )
        );
        BlockState sourceState = this.host.level().getBlockState(source);
        if (sourceState.hasAnalogOutputSignal()) {
            return Math.clamp(sourceState.getAnalogOutputSignal(this.host.level(), source, worldDirection), 0, 15);
        }
        signal = MoldedChute.comparatorSignal(this.host.level(), source, signal);
        if (signal >= 15 || !sourceState.isRedstoneConductor(this.host.level(), source)) {
            return Math.clamp(signal, 0, 15);
        }

        BlockPos secondary = source.relative(worldDirection);
        BlockState secondaryState = this.host.level().getBlockState(secondary);
        ItemFrame frame = this.singleItemFrame(secondary, worldDirection);
        int frameOutput = frame == null ? Integer.MIN_VALUE : frame.getAnalogOutput();
        int blockOutput = secondaryState.hasAnalogOutputSignal()
            ? secondaryState.getAnalogOutputSignal(this.host.level(), secondary, worldDirection)
            : Integer.MIN_VALUE;
        int analogOutput = Math.max(frameOutput, blockOutput);
        return analogOutput == Integer.MIN_VALUE ? signal : Math.clamp(analogOutput, 0, 15);
    }

    private ItemFrame singleItemFrame(BlockPos position, Direction direction) {
        List<ItemFrame> frames = this.host.level().getEntitiesOfClass(
            ItemFrame.class,
            new AABB(position),
            frame -> frame.getDirection() == direction
        );
        return frames.size() == 1 ? frames.getFirst() : null;
    }

    private MoldedTrayComponent snapshot() {
        if (this.loadedComponent == null) return this.currentComponent();
        BlockState state = this.state();
        CompoundTag data = this.loadedComponent.blockEntityData().copy();
        if (this.blockEntity != null) {
            data = this.blockEntity.saveWithoutMetadata(this.host.registryAccess());
        }
        MoldedTrayRedstoneBehaviors.find(state).writeSnapshotData(this, data);
        return this.loadedComponent.replace(state, data, this.remainingTicks(), this.torchToggleTimes);
    }

    private void persistSnapshot(MoldedTrayComponent next, boolean includeRuntimeState) {
        MoldedTrayComponent current = this.currentComponent();
        boolean unchanged = current != null && (includeRuntimeState
            ? current.equals(next)
            : sameConfiguration(current, next));
        this.loadedComponent = next;
        if (!unchanged) this.host.plasticraft$replaceTrayComponent(this.cell, next);
    }

    MoldedTrayComponent signalComponent() {
        MoldedTrayComponent current = this.currentComponent();
        if (current == null) return null;
        return this.initialized
            && this.loadedComponent != null
            && sameConfiguration(this.loadedComponent, current)
            ? this.snapshot()
            : current;
    }

    private void removeNetwork() {
        MoldedTrayRedstoneNetwork.remove(this.host, this.cell);
    }
}
