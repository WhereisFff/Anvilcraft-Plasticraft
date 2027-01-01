package dev.anvilcraft.plasticraft.inventory;

import dev.anvilcraft.plasticraft.block.entity.BondedEntityBlockEntity;
import dev.anvilcraft.plasticraft.entity.PlasticEntityOrientation;
import dev.anvilcraft.plasticraft.entity.UniversalPlasticEntity;
import dev.anvilcraft.plasticraft.entity.chute.ChuteInventory;
import dev.anvilcraft.plasticraft.entity.chute.ChuteLayout;
import dev.anvilcraft.plasticraft.init.PlasticraftMenuTypes;
import dev.anvilcraft.plasticraft.item.PlasticItemData;
import dev.anvilcraft.plasticraft.molding.bake.ChutePort;
import dev.anvilcraft.plasticraft.molding.product.ChuteContents;
import dev.anvilcraft.plasticraft.molding.product.ChuteMode;
import dev.anvilcraft.plasticraft.molding.product.MoldedPlasticData;
import dev.dubhe.anvilcraft.api.itemhandler.FilteredItemStackHandler;
import dev.dubhe.anvilcraft.api.itemhandler.SlotItemHandlerWithFilter;
import dev.dubhe.anvilcraft.block.entity.IFilterBlockEntity;
import dev.dubhe.anvilcraft.init.item.ModItems;
import dev.dubhe.anvilcraft.inventory.IFilterMenu;
import dev.dubhe.anvilcraft.item.utility.FilterItem;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.transfer.item.ItemResource;
import net.neoforged.neoforge.transfer.transaction.Transaction;
import org.jspecify.annotations.Nullable;

import java.util.List;

/** 世界和物品栏共用九格操作，服务端只允许修改仍属于当前菜单的溜槽。 */
public final class PlasticChuteMenu extends AbstractContainerMenu implements IFilterMenu {
    public static final int FILTER = 0;
    public static final int FIRST_PORT = 1 + ChuteContents.SLOTS * 64;
    public static final int FIRST_SLOT = Inventory.INVENTORY_SIZE;
    private final Inventory playerInventory;
    private final Target target;
    private @Nullable UniversalPlasticEntity host;
    private ItemStack stack;
    private List<ChutePort> ports;
    private final ChuteInventory items;
    private final Filters filters = new Filters();
    private ChuteContents lastContents;

    public PlasticChuteMenu(MenuType<?> type, int id, Inventory inventory, RegistryFriendlyByteBuf buffer) {
        this(type, id, inventory, buffer.readBoolean() ? new Target(-1, buffer.readBlockPos())
            : new Target(buffer.readVarInt(), null), ItemStack.EMPTY);
    }

    private PlasticChuteMenu(MenuType<?> type, int id, Inventory inventory, Target target, ItemStack portable) {
        super(type, id);
        this.playerInventory = inventory;
        this.target = target;
        this.host = target.resolve(inventory.player.level());
        this.stack = this.host == null ? portable.copy() : this.host.getCompletePickResult();
        this.lastContents = ChuteContents.get(this.stack);
        this.ports = this.host == null ? MoldedPlasticData.get(this.stack).map(MoldedPlasticData::chutePorts).orElse(List.of())
            : this.host.chute().ports();
        this.items = this.host != null && !inventory.player.level().isClientSide()
            ? this.host.chute().inventory() : new ChuteInventory(this.lastContents, contents -> contents.applyTo(this.stack));
        this.addStandardInventorySlots(inventory, 8, 84);
        for (int index = 0; index < ChuteContents.SLOTS; index++) {
            this.addSlot(new SlotItemHandlerWithFilter(this.items, this.items::set, index, 62 + index % 3 * 18, 18 + index / 3 * 18) {
                @Override
                public int getMaxStackSize() {
                    return items.getSlotLimit(this.getContainerSlot());
                }

                @Override
                public boolean mayPlace(ItemStack stack) {
                    return !stack.isEmpty() && items.isValid(this.getContainerSlot(), ItemResource.of(stack));
                }
            });
        }
    }

    public static PlasticChuteMenu inInventory(Inventory inventory, ItemStack stack) {
        return new PlasticChuteMenu(PlasticraftMenuTypes.PLASTIC_CHUTE.get(), -1, inventory, new Target(-1, null), stack);
    }

    public static void open(ServerPlayer player, UniversalPlasticEntity entity, @Nullable BlockPos anchor) {
        var target = new Target(entity.getId(), anchor);
        player.openMenu(new SimpleMenuProvider(
            (id, inventory, ignored) -> new PlasticChuteMenu(
                PlasticraftMenuTypes.PLASTIC_CHUTE.get(), id, inventory, target, ItemStack.EMPTY),
            entity.getDisplayName()
        ) {
            @Override
            public void writeClientSideData(ServerPlayer opener, AbstractContainerMenu menu, RegistryFriendlyByteBuf buffer) {
                buffer.writeBoolean(anchor != null);
                if (anchor == null) {
                    buffer.writeVarInt(entity.getId());
                } else {
                    buffer.writeBlockPos(anchor);
                }
            }
        });
    }

    public ItemStack stack() {
        return this.stack;
    }

    public ChuteInventory items() {
        return this.items;
    }

    public List<ChutePort> ports() {
        return this.ports;
    }

    public PlasticEntityOrientation orientation() {
        return this.host == null ? PlasticEntityOrientation.DEFAULT : this.host.getOrientation();
    }

    public boolean magnetic() {
        return this.host == null ? PlasticItemData.isMagnetized(this.stack) : this.host.isMagnetized();
    }

    public List<ChuteMode> modes() {
        if (this.host != null) {
            return this.host.chute().layout().modes();
        }
        return ChuteLayout.resolve(this.ports, new Vec3(0, -1, 0), this.magnetic(), this.items.modes()).modes();
    }

    /** 粘合方块收到同步包后会重建显示实体，界面的槽位仍绑定原有的本地副本。 */
    public void refresh() {
        var player = this.playerInventory.player;
        if (!player.level().isClientSide()) {
            return;
        }
        if (this.containerId < 0) {
            this.setCarried(player.containerMenu.getCarried().copy());
            return;
        }
        var current = this.target.resolve(player.level());
        if (current != null) {
            if (current != this.host || PlasticItemData.isMagnetized(this.stack) != current.isMagnetized()) {
                this.stack = current.getCompletePickResult();
                this.ports = current.chute().ports();
                this.host = current;
            }
            var contents = current.chuteContents();
            if (contents != this.lastContents) {
                this.items.restore(contents);
                this.lastContents = contents;
            }
        }
    }

    @Override
    public boolean stillValid(Player player) {
        if (player != this.playerInventory.player || !player.isAlive() || player.isSpectator()) {
            return false;
        }
        return this.containerId < 0 || player.level().isClientSide() || this.host != null
            && this.target.resolve(player.level()) == this.host && this.host.chute().inventory() == this.items
            && this.host.getBoundingBox().distanceToSqr(player.position()) <= 64;
    }

    @Override
    public boolean clickMenuButton(Player player, int button) {
        if (button < 0 || !this.stillValid(player)) {
            return false;
        }
        if (button == FILTER) {
            this.setFilterEnabled(!this.isFilterEnabled());
        } else if (button < FIRST_PORT) {
            this.setSlotLimit((button - 1) / 64, (button - 1) % 64 + 1);
        } else {
            int port = button - FIRST_PORT;
            if (!this.magnetic() || port >= this.ports.size()) {
                return false;
            }
            this.items.cyclePort(this.modes(), port);
        }
        return true;
    }

    @Override
    public boolean canTakeItemForPickAll(ItemStack carried, Slot target) {
        return (this.containerId >= 0 || target.index >= FIRST_SLOT) && super.canTakeItemForPickAll(carried, target);
    }

    @Override
    public void clicked(int slot, int button, ContainerInput input, Player player) {
        if (!this.stillValid(player) || slot >= this.slots.size()
            || input == ContainerInput.SWAP && (!Inventory.isHotbarSlot(button) && button != Inventory.SLOT_OFFHAND || slot < 0)
            || input == ContainerInput.QUICK_CRAFT && getQuickcraftHeader(button) == 1 && slot < 0) {
            return;
        }
        if (slot >= FIRST_SLOT) {
            int index = slot - FIRST_SLOT;
            ItemStack existing = this.getSlot(slot).getItem();
            if (input == ContainerInput.QUICK_MOVE && existing.isEmpty()) {
                this.setSlotDisabled(index, this.getCarried().isEmpty() && !this.isSlotDisabled(index));
                return;
            }
            if (this.isFilterEnabled() && (input == ContainerInput.PICKUP || input == ContainerInput.SWAP)) {
                var incoming = input == ContainerInput.SWAP ? player.getInventory().getItem(button) : this.getCarried();
                if (!incoming.isEmpty() && (existing.isEmpty() || !ItemStack.isSameItemSameComponents(incoming, existing))) {
                    if (input == ContainerInput.PICKUP && !existing.isEmpty() && !incoming.is(ModItems.FILTER)
                        && incoming.getCount() > this.getSlot(slot).getMaxStackSize(incoming)) {
                        return;
                    }
                    var previous = this.getFilter(index);
                    this.setFilter(index, incoming);
                    if (incoming.is(ModItems.FILTER) && (previous.isEmpty() || !FilterItem.filter(previous, incoming))) {
                        return;
                    }
                }
            }
        }
        super.clicked(slot, button, input, player);
    }

    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        Slot slot = this.getSlot(index);
        if (!slot.hasItem() || !slot.mayPickup(player)) {
            return ItemStack.EMPTY;
        }
        ItemStack stack = slot.getItem();
        final ItemStack original = stack.copy();
        if (index < FIRST_SLOT) {
            try (Transaction transaction = Transaction.openRoot()) {
                int accepted = this.items.insert(ItemResource.of(stack), stack.getCount(), transaction);
                if (accepted <= 0) {
                    return ItemStack.EMPTY;
                }
                transaction.commit();
                stack.shrink(accepted);
            }
        } else if (!this.moveItemStackTo(stack, 0, FIRST_SLOT, false)) {
            return ItemStack.EMPTY;
        }
        slot.setByPlayer(stack.isEmpty() ? ItemStack.EMPTY : stack);
        slot.onTake(player, stack);
        return original;
    }

    @Override
    public IFilterBlockEntity getFilterBlockEntity() {
        return this.filters;
    }

    @Override
    public int getFilterSlotIndex(Slot slot) {
        return slot.index - FIRST_SLOT;
    }

    private final class Filters implements IFilterBlockEntity {
        @Override
        public FilteredItemStackHandler getFilteredItemStackHandler() {
            return items;
        }

        @Override
        public void filterChanged() {
            items.publish();
        }

        @Override
        public void setFilterEnabled(boolean enabled) {
            if (stillValid(playerInventory.player)) {
                IFilterBlockEntity.super.setFilterEnabled(enabled);
            }
        }

        @Override
        public boolean setFilter(int slot, ItemStack filter) {
            return stillValid(playerInventory.player) && slot >= 0 && slot < items.size()
                && IFilterBlockEntity.super.setFilter(slot, filter);
        }

        @Override
        public void setSlotDisabled(int slot, boolean disabled) {
            if (stillValid(playerInventory.player) && slot >= 0 && slot < items.size() && items.getResource(slot).isEmpty()) {
                IFilterBlockEntity.super.setSlotDisabled(slot, disabled);
            }
        }

        @Override
        public void setSlotLimit(int slot, int limit) {
            if (stillValid(playerInventory.player) && slot >= 0 && slot < items.size() && limit >= 1 && limit <= 64) {
                IFilterBlockEntity.super.setSlotLimit(slot, limit);
            }
        }
    }

    private record Target(int entityId, @Nullable BlockPos anchor) {
        private @Nullable UniversalPlasticEntity resolve(Level level) {
            var entity = this.anchor == null ? level.getEntity(this.entityId)
                : level.isLoaded(this.anchor) && level.getBlockEntity(this.anchor) instanceof BondedEntityBlockEntity block
                    ? block.getOrCreateRenderEntity() : null;
            return entity instanceof UniversalPlasticEntity plastic && plastic.isAlive() && plastic.isMoldedChute() ? plastic : null;
        }
    }
}
