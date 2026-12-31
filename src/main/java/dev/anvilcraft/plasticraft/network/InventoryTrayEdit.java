package dev.anvilcraft.plasticraft.network;

import dev.anvilcraft.lib.v2.network.packet.IPacket;
import dev.anvilcraft.lib.v2.network.packet.IServerboundPacket;
import dev.anvilcraft.plasticraft.AnvilcraftPlasticraft;
import dev.anvilcraft.plasticraft.entity.redstone.MoldedTrayComponentSupport;
import dev.anvilcraft.plasticraft.inventory.InventoryWindowSession;
import dev.anvilcraft.plasticraft.molding.product.MoldedPlasticData;
import dev.anvilcraft.plasticraft.molding.product.MoldedTrayCell;
import dev.anvilcraft.plasticraft.molding.product.MoldedTrayComponent;
import dev.anvilcraft.plasticraft.molding.type.MoldingProductTypes;
import dev.dubhe.anvilcraft.block.entity.AdvancedComparatorBlockEntity;
import dev.dubhe.anvilcraft.block.entity.ItemDetectorBlockEntity;
import dev.dubhe.anvilcraft.block.entity.PulseGeneratorBlockEntity;
import dev.dubhe.anvilcraft.init.block.ModBlocks;
import dev.dubhe.anvilcraft.network.AdvancedComparatorUpdatePacket;
import dev.dubhe.anvilcraft.network.PulseGeneratorUpdatePacket;
import io.netty.handler.codec.DecoderException;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import org.jspecify.annotations.Nullable;

import java.util.Optional;

/** 只传递目标格与可编辑字段，服务端基于最新支架写回该格，避免同层窗口相互覆盖。 */
public record InventoryTrayEdit(long source, int cell, Change change) implements IServerboundPacket {
    public static final Type<InventoryTrayEdit> TYPE = IPacket.type(AnvilcraftPlasticraft.of("inventory_tray_edit"));
    private static final StreamCodec<RegistryFriendlyByteBuf, ItemStack> FILTER_STACK =
        ItemStack.validatedStreamCodec(ItemStack.OPTIONAL_UNTRUSTED_STREAM_CODEC);
    public static final StreamCodec<RegistryFriendlyByteBuf, InventoryTrayEdit> STREAM_CODEC = StreamCodec.of(
        InventoryTrayEdit::encode, InventoryTrayEdit::decode
    );

    public static boolean supports(MoldedTrayComponent component) {
        var state = component.state();
        return state.is(ModBlocks.PULSE_GENERATOR.get()) || state.is(ModBlocks.ADVANCED_COMPARATOR.get())
            || state.is(ModBlocks.ITEM_DETECTOR.get());
    }

    private static void encode(RegistryFriendlyByteBuf buffer, InventoryTrayEdit edit) {
        buffer.writeLong(edit.source);
        buffer.writeVarInt(edit.cell);
        switch (edit.change) {
            case Pulse pulse -> {
                buffer.writeByte(0);
                PulseGeneratorUpdatePacket.STREAM_CODEC.encode(buffer, pulse.settings);
            }
            case Comparator comparator -> {
                buffer.writeByte(1);
                AdvancedComparatorUpdatePacket.STREAM_CODEC.encode(buffer, comparator.settings);
            }
            case Detector detector -> {
                buffer.writeByte(2);
                buffer.writeVarInt(detector.range);
                buffer.writeEnum(detector.mode);
                buffer.writeEnum(detector.output);
            }
            case Filter filter -> {
                buffer.writeByte(3);
                buffer.writeVarInt(filter.index);
                FILTER_STACK.encode(buffer, filter.item);
            }
        }
    }

    private static InventoryTrayEdit decode(RegistryFriendlyByteBuf buffer) {
        long source = buffer.readLong();
        int cell = buffer.readVarInt();
        Change change = switch (buffer.readByte()) {
            case 0 -> new Pulse(PulseGeneratorUpdatePacket.STREAM_CODEC.decode(buffer));
            case 1 -> new Comparator(AdvancedComparatorUpdatePacket.STREAM_CODEC.decode(buffer));
            case 2 -> new Detector(buffer.readVarInt(), buffer.readEnum(ItemDetectorBlockEntity.Mode.class),
                buffer.readEnum(ItemDetectorBlockEntity.OutputMode.class));
            case 3 -> new Filter(buffer.readVarInt(), FILTER_STACK.decode(buffer));
            default -> throw new DecoderException("Unknown tray component change");
        };
        return new InventoryTrayEdit(source, cell, change);
    }

    @Override
    public Type<InventoryTrayEdit> type() {
        return TYPE;
    }

    @Override
    public void handleOnServer(Player player) {
        if (player instanceof ServerPlayer serverPlayer) {
            InventoryWindowSession.editTray(serverPlayer, this);
        }
    }

    public @Nullable MoldedPlasticData apply(ServerPlayer player, MoldedPlasticData data) {
        if (!MoldingProductTypes.isTray(data.finalType()) || this.cell < 0 || this.cell >= MoldedTrayCell.CELL_COUNT) {
            return null;
        }
        var target = MoldedTrayCell.fromIndex(this.cell);
        var component = data.contents().trayComponent(target).orElse(null);
        if (component == null || !supports(component)) {
            return null;
        }
        var detached = MoldedTrayComponentSupport.inventoryComponent(component, player.level());
        if (detached == null || !this.change.apply(player, detached)) {
            return null;
        }
        var changed = component.withBlockEntityData(detached.saveWithoutMetadata(player.registryAccess()));
        return data.withContents(data.contents().withTrayComponent(target, Optional.of(changed)));
    }

    /** 各元件只接受与其方块实体相符的设置，禁止直接替换元件存档。 */
    public sealed interface Change {
        boolean apply(ServerPlayer player, BlockEntity entity);
    }

    public record Pulse(PulseGeneratorUpdatePacket settings) implements Change {
        @Override
        public boolean apply(ServerPlayer player, BlockEntity entity) {
            if (!(entity instanceof PulseGeneratorBlockEntity pulse)
                || this.settings.startMode() < 0 || this.settings.startMode() >= PulseGeneratorBlockEntity.Mode.values().length) {
                return false;
            }
            pulse.setStartMode(this.settings.startMode());
            pulse.setOutputMode(this.settings.outputInvert());
            pulse.setWaitingTime(this.settings.waitingTime());
            pulse.setSignalDuration(this.settings.signalDuration());
            return true;
        }
    }

    public record Comparator(AdvancedComparatorUpdatePacket settings) implements Change {
        @Override
        public boolean apply(ServerPlayer player, BlockEntity entity) {
            if (!(entity instanceof AdvancedComparatorBlockEntity comparator)
                || this.settings.compareMode() < 0 || this.settings.compareMode() >= AdvancedComparatorBlockEntity.Mode.values().length
                || this.settings.lowLimit() < 0 || this.settings.highLimit() > 15 || this.settings.lowLimit() > this.settings.highLimit()) {
                return false;
            }
            comparator.setCompareMode(AdvancedComparatorBlockEntity.Mode.fromIndex(this.settings.compareMode()));
            comparator.setOutputInvert(this.settings.outputInvert());
            comparator.setRedstoneControl(this.settings.redstoneControl());
            comparator.setHighLimit(this.settings.highLimit());
            comparator.setLowLimit(this.settings.lowLimit());
            comparator.setHighOutput(this.settings.highOutput());
            comparator.setLowOutput(this.settings.lowOutput());
            return true;
        }
    }

    public record Detector(int range, ItemDetectorBlockEntity.Mode mode, ItemDetectorBlockEntity.OutputMode output) implements Change {
        @Override
        public boolean apply(ServerPlayer player, BlockEntity entity) {
            if (!(entity instanceof ItemDetectorBlockEntity detector)) {
                return false;
            }
            detector.setRange(this.range);
            detector.setFilterMode(this.mode);
            detector.setOutputMode(this.output);
            return true;
        }
    }

    public record Filter(int index, ItemStack item) implements Change {
        @Override
        public boolean apply(ServerPlayer player, BlockEntity entity) {
            if (!(entity instanceof ItemDetectorBlockEntity detector) || this.index < 0 || this.index >= 9
                || this.index >= detector.getFilter().getContainerSize()
                || !this.allowed(player, detector.getFilter().getItem(this.index))) {
                return false;
            }
            detector.getFilter().setItem(this.index, this.item.copy());
            return true;
        }

        private boolean allowed(ServerPlayer player, ItemStack previous) {
            if (this.item.isEmpty()) {
                return true;
            }
            if (this.item.getCount() > this.item.getMaxStackSize() || !this.item.isItemEnabled(player.level().enabledFeatures())
                || MoldedPlasticData.get(this.item).filter(data -> MoldingProductTypes.isTray(data.finalType())).isPresent()) {
                return false;
            }
            if (player.hasInfiniteMaterials() || ItemStack.isSameItemSameComponents(previous, this.item)
                || ItemStack.isSameItemSameComponents(player.containerMenu.getCarried(), this.item)) {
                return true;
            }
            for (int slot = 0; slot < Inventory.SELECTION_SIZE; slot++) {
                if (ItemStack.isSameItemSameComponents(player.getInventory().getItem(slot), this.item)) {
                    return true;
                }
            }
            return ItemStack.isSameItemSameComponents(player.getOffhandItem(), this.item);
        }
    }
}
