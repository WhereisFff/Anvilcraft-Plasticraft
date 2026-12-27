package dev.anvilcraft.plasticraft.molding.product;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.anvilcraft.lib.v2.util.stack.UnlimitedItemStack;
import dev.dubhe.anvilcraft.item.TerminalItem;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.fluids.FluidStack;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/** 保存终端槽、支架元件和流体快照，完整拾取的炼药锅另带独立的槽位内容。 */
public record MoldedPlasticContents(
    List<StoredItem> items,
    List<FluidStack> fluids,
    List<MoldedTrayComponentPlacement> trayComponents,
    ItemStack terminal
) {
    public static final int MAX_STORED_FLUIDS = 1024;
    public static final MoldedPlasticContents EMPTY = new MoldedPlasticContents(List.of(), List.of());
    private static final Codec<List<FluidStack>> FLUIDS_CODEC = FluidStack.CODEC.listOf()
        .validate(fluids -> fluids.size() <= MAX_STORED_FLUIDS
            ? DataResult.success(fluids)
            : DataResult.error(() -> "Too many molded plastic fluid entries"));
    private static final Codec<List<MoldedTrayComponentPlacement>> TRAY_COMPONENTS_CODEC =
        MoldedTrayComponentPlacement.CODEC.listOf().validate(components ->
            components.size() <= MoldedTrayCell.CELL_COUNT
                ? DataResult.success(components)
                : DataResult.error(() -> "Too many molded tray component entries")
        );
    public static final Codec<MoldedPlasticContents> CODEC = RecordCodecBuilder.create(instance -> instance.group(
        StoredItem.CODEC.listOf(0, PlasticCauldronLayout.LARGE.totalSlots()).optionalFieldOf("items", List.of())
            .forGetter(MoldedPlasticContents::items),
        FLUIDS_CODEC.optionalFieldOf("fluids", List.of()).forGetter(MoldedPlasticContents::fluids),
        TRAY_COMPONENTS_CODEC.optionalFieldOf("tray_components", List.of())
            .forGetter(MoldedPlasticContents::trayComponents),
        MoldedTrayComponent.CODEC.optionalFieldOf("tray_component")
            .forGetter(MoldedPlasticContents::legacyTrayComponent),
        ItemStack.CODEC.optionalFieldOf("terminal", ItemStack.EMPTY).forGetter(MoldedPlasticContents::terminal)
    ).apply(instance, MoldedPlasticContents::decodePersistent));

    public MoldedPlasticContents(List<StoredItem> items, List<FluidStack> fluids) {
        this(items, fluids, List.of());
    }

    public MoldedPlasticContents(
        List<StoredItem> items,
        List<FluidStack> fluids,
        Optional<MoldedTrayComponent> trayComponent
    ) {
        this(
            items,
            fluids,
            trayComponent.map(component -> new MoldedTrayComponentPlacement(MoldedTrayCell.CENTER, component))
                .stream()
                .toList()
        );
    }

    public MoldedPlasticContents(List<StoredItem> items, List<FluidStack> fluids, List<MoldedTrayComponentPlacement> trayComponents) {
        this(items, fluids, trayComponents, ItemStack.EMPTY);
    }

    public MoldedPlasticContents {
        if (!terminal.isEmpty() && (terminal.getCount() != 1 || !(terminal.getItem() instanceof TerminalItem))) {
            throw new IllegalArgumentException("Invalid crate terminal");
        }
        terminal = terminal.copy();
        Objects.requireNonNull(items, "items");
        Objects.requireNonNull(fluids, "fluids");
        Objects.requireNonNull(trayComponents, "trayComponents");
        items = items.stream().sorted(Comparator.comparingInt(StoredItem::slot)).toList();
        fluids = fluids.stream().filter(fluid -> !fluid.isEmpty()).map(FluidStack::copy).toList();
        trayComponents = trayComponents.stream().sorted().toList();
        if (fluids.size() > MAX_STORED_FLUIDS || trayComponents.size() > MoldedTrayCell.CELL_COUNT) {
            throw new IllegalArgumentException("Molded plastic contents exceed their entry limits");
        }
        int previousSlot = -1;
        for (StoredItem item : items) {
            if (item.slot() <= previousSlot) throw new IllegalArgumentException("Duplicate molded plastic item slot");
            // 分层锅输入槽允许多倍堆叠，这里只拦住上界，精确的按槽上限由 MoldedPlasticData 依类型布局校验
            if (item.stack.getCount() > item.stack.getMaxStackSize() * PlasticCauldronLayout.LARGE.inputStackMultiplier()) {
                throw new IllegalArgumentException("Molded plastic stored item exceeds its stack limit");
            }
            previousSlot = item.slot();
        }
        for (int index = 0; index < fluids.size(); index++) {
            FluidStack fluid = fluids.get(index);
            if (fluid.getAmount() <= 0) throw new IllegalArgumentException("Invalid molded plastic fluid amount");
            for (int other = index + 1; other < fluids.size(); other++) {
                if (FluidStack.isSameFluidSameComponents(fluid, fluids.get(other))) {
                    throw new IllegalArgumentException("Duplicate molded plastic fluid entry");
                }
            }
        }
        int previousCell = -1;
        for (MoldedTrayComponentPlacement placement : trayComponents) {
            if (placement.cell().index() <= previousCell) {
                throw new IllegalArgumentException("Duplicate molded tray component cell");
            }
            previousCell = placement.cell().index();
        }
    }

    @Override
    public List<FluidStack> fluids() {
        return this.fluids.stream().map(FluidStack::copy).toList();
    }

    @Override
    public ItemStack terminal() {
        return this.terminal.copy();
    }

    public boolean hasTerminal() {
        return !this.terminal.isEmpty();
    }

    public MoldedPlasticContents withTerminal(ItemStack stack) {
        return new MoldedPlasticContents(this.items, this.fluids, this.trayComponents, stack);
    }

    public boolean isEmpty() {
        return this.items.isEmpty() && this.fluids.isEmpty() && this.trayComponents.isEmpty() && !this.hasTerminal();
    }

    @Override
    public boolean equals(Object other) {
        if (this == other) return true;
        if (!(other instanceof MoldedPlasticContents that)
            || !ItemStack.matches(this.terminal, that.terminal)
            || this.items.size() != that.items.size()
            || this.fluids.size() != that.fluids.size()
            || !this.trayComponents.equals(that.trayComponents)) return false;
        for (int index = 0; index < this.items.size(); index++) {
            StoredItem left = this.items.get(index);
            StoredItem right = that.items.get(index);
            if (left.slot != right.slot || !ItemStack.matches(left.stack, right.stack)) return false;
        }
        for (int index = 0; index < this.fluids.size(); index++) {
            if (!FluidStack.isSameFluidSameComponents(this.fluids.get(index), that.fluids.get(index))
                || this.fluids.get(index).getAmount() != that.fluids.get(index).getAmount()) return false;
        }
        return true;
    }

    @Override
    public int hashCode() {
        int result = this.hasTerminal() ? Objects.hash(this.terminal.getItem(), this.terminal.getComponentsPatch()) : 1;
        for (StoredItem item : this.items) {
            result = 31 * result + item.slot;
            result = 31 * result + Objects.hash(item.stack.getItemHolder().unwrapKey().orElse(null), item.stack.getCount(), item.stack.getComponentsPatch());
        }
        for (FluidStack fluid : this.fluids) {
            result = 31 * result + Objects.hash(fluid.getFluid(), fluid.getAmount(), fluid.getComponentsPatch());
        }
        result = 31 * result + this.trayComponents.hashCode();
        return result;
    }

    public MoldedPlasticContents renderView() {
        return this.items.isEmpty()
            ? this
            : new MoldedPlasticContents(List.of(), this.fluids, this.trayComponents, this.terminal);
    }

    public boolean hasInlineStorage() {
        return !this.items.isEmpty() || !this.fluids.isEmpty();
    }

    private Optional<MoldedTrayComponent> legacyTrayComponent() {
        return Optional.empty();
    }

    private static MoldedPlasticContents decodePersistent(
        List<StoredItem> items,
        List<FluidStack> fluids,
        List<MoldedTrayComponentPlacement> trayComponents,
        Optional<MoldedTrayComponent> legacyTrayComponent,
        ItemStack terminal
    ) {
        if (!trayComponents.isEmpty() || legacyTrayComponent.isEmpty()) {
            return new MoldedPlasticContents(items, fluids, trayComponents, terminal);
        }
        return new MoldedPlasticContents(items, fluids, legacyTrayComponent);
    }

    /** 保留中心格辅助入口，供单格调用方使用。 */
    public Optional<MoldedTrayComponent> trayComponent() {
        return this.trayComponent(MoldedTrayCell.CENTER);
    }

    public Optional<MoldedTrayComponent> trayComponent(MoldedTrayCell cell) {
        return this.trayComponents.stream()
            .filter(placement -> placement.cell().equals(cell))
            .map(MoldedTrayComponentPlacement::component)
            .findFirst();
    }

    public MoldedPlasticContents withTrayComponent(Optional<MoldedTrayComponent> replacement) {
        return this.withTrayComponent(MoldedTrayCell.CENTER, replacement);
    }

    public MoldedPlasticContents withTrayComponent(
        MoldedTrayCell cell,
        Optional<MoldedTrayComponent> replacement
    ) {
        Objects.requireNonNull(cell, "cell");
        Objects.requireNonNull(replacement, "replacement");
        if (this.trayComponent(cell).equals(replacement)) return this;
        List<MoldedTrayComponentPlacement> updated = new ArrayList<>(this.trayComponents.size() + 1);
        for (MoldedTrayComponentPlacement placement : this.trayComponents) {
            if (!placement.cell().equals(cell)) updated.add(placement);
        }
        replacement.ifPresent(component -> updated.add(new MoldedTrayComponentPlacement(cell, component)));
        return new MoldedPlasticContents(this.items, this.fluids, updated);
    }

    public static void encode(RegistryFriendlyByteBuf buffer, MoldedPlasticContents contents) {
        buffer.writeVarInt(contents.items.size());
        for (StoredItem item : contents.items) {
            buffer.writeVarInt(item.slot());
            UnlimitedItemStack.STREAM_CODEC.encode(buffer, new UnlimitedItemStack(item.stack));
        }
        buffer.writeVarInt(contents.fluids.size());
        for (FluidStack fluid : contents.fluids) FluidStack.STREAM_CODEC.encode(buffer, fluid);
        buffer.writeVarInt(contents.trayComponents.size());
        for (MoldedTrayComponentPlacement placement : contents.trayComponents) {
            MoldedTrayComponentPlacement.STREAM_CODEC.encode(buffer, placement);
        }
        ItemStack.OPTIONAL_STREAM_CODEC.encode(buffer, contents.terminal);
    }

    public static MoldedPlasticContents decode(RegistryFriendlyByteBuf buffer) {
        int itemCount = boundedCount(buffer, PlasticCauldronLayout.LARGE.totalSlots(), "cauldron items");
        List<StoredItem> items = new ArrayList<>(itemCount);
        for (int index = 0; index < itemCount; index++) {
            items.add(new StoredItem(buffer.readVarInt(), UnlimitedItemStack.STREAM_CODEC.decode(buffer).toStack()));
        }
        int fluidCount = boundedCount(buffer, MAX_STORED_FLUIDS, "molded plastic fluids");
        List<FluidStack> fluids = new ArrayList<>(fluidCount);
        for (int index = 0; index < fluidCount; index++) {
            fluids.add(FluidStack.STREAM_CODEC.decode(buffer));
        }
        int trayComponentCount = boundedCount(buffer, MoldedTrayCell.CELL_COUNT, "molded tray components");
        List<MoldedTrayComponentPlacement> trayComponents = new ArrayList<>(trayComponentCount);
        for (int index = 0; index < trayComponentCount; index++) {
            trayComponents.add(MoldedTrayComponentPlacement.STREAM_CODEC.decode(buffer));
        }
        return new MoldedPlasticContents(items, fluids, trayComponents, ItemStack.OPTIONAL_STREAM_CODEC.decode(buffer));
    }

    private static int boundedCount(RegistryFriendlyByteBuf buffer, int maximum, String name) {
        int count = buffer.readVarInt();
        if (count < 0 || count > maximum) throw new IllegalArgumentException("Invalid " + name + " count");
        return count;
    }

    public record StoredItem(int slot, ItemStack stack) {
        public static final Codec<StoredItem> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            Codec.INT.fieldOf("slot").forGetter(StoredItem::slot),
            UnlimitedItemStack.CODEC.xmap(UnlimitedItemStack::toStack, UnlimitedItemStack::new)
                .fieldOf("stack").forGetter(StoredItem::stack)
        ).apply(instance, StoredItem::new));

        public StoredItem {
            if (slot < 0) {
                throw new IllegalArgumentException("Molded plastic item slot is outside its limit");
            }
            if (stack.isEmpty()) throw new IllegalArgumentException("Molded plastic stored item must not be empty");
            stack = stack.copy();
        }

        @Override
        public ItemStack stack() {
            return this.stack.copy();
        }
    }
}
