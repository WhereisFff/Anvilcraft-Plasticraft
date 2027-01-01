package dev.anvilcraft.plasticraft.entity.chute;

import dev.anvilcraft.plasticraft.molding.product.ChuteContents;
import dev.dubhe.anvilcraft.api.itemhandler.FilteredItemStackHandler;
import dev.dubhe.anvilcraft.init.block.ModBlockEntities;
import dev.dubhe.anvilcraft.init.block.ModBlocks;
import dev.dubhe.anvilcraft.init.item.ModComponents;
import dev.dubhe.anvilcraft.init.item.ModItems;
import dev.dubhe.anvilcraft.item.property.component.DiskData;
import dev.dubhe.anvilcraft.item.utility.DiskItem;
import net.minecraft.ChatFormatting;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

/** 磁盘与本体溜槽交换九格过滤配置，物品和依赖具体模型的管口方向留在原制品上。 */
public final class ChuteDisk {
    private static final String GROUP = "anvilcraft:has_filter";

    private ChuteDisk() {
    }

    public static InteractionResult use(Player player, ItemStack disk, ChuteInventory inventory) {
        if (!player.getAbilities().mayBuild || player.isShiftKeyDown()) {
            return InteractionResult.PASS;
        }
        if (player.level().isClientSide()) {
            return InteractionResult.SUCCESS;
        }
        if (!DiskItem.hasDataStored(disk)) {
            var ops = player.registryAccess().createSerializationContext(NbtOps.INSTANCE);
            var tag = new CompoundTag();
            tag.store("StoredFrom", BuiltInRegistries.BLOCK_ENTITY_TYPE.byNameCodec(), ops, ModBlockEntities.CHUTE.get());
            tag.store("StoredBlock", BuiltInRegistries.BLOCK.byNameCodec(), ops, ModBlocks.CHUTE.get());
            tag.store("Filtering", FilteredItemStackHandler.CODEC.codec(), ops, inventory);
            var groups = new CompoundTag();
            groups.putInt("Size", 1);
            groups.putString("Group0", GROUP);
            tag.put("CompatibleGroups", groups);
            disk.set(ModComponents.DISK_DATA, new DiskData(tag));
            player.sendOverlayMessage(Component.translatable("message.anvilcraft.disk.data_stored"));
            return InteractionResult.SUCCESS;
        }
        return apply(player, disk, inventory);
    }

    /** 塑料制品直接生成实体，不会触发本体磁盘监听的方块放置事件。 */
    public static void onPlaced(Player player, ChuteInventory inventory) {
        var disk = player.getOffhandItem();
        if (disk.is(ModItems.DISK) && DiskItem.hasDataStored(disk)) {
            apply(player, disk, inventory);
        }
    }

    private static InteractionResult apply(Player player, ItemStack disk, ChuteInventory inventory) {
        var ops = player.registryAccess().createSerializationContext(NbtOps.INSTANCE);
        var tag = DiskItem.getData(disk);
        var groups = tag.getCompoundOrEmpty("CompatibleGroups");
        var filters = tag.read("Filtering", FilteredItemStackHandler.CODEC.codec(), ops).orElse(null);
        if (groups.keySet().stream().noneMatch(key -> GROUP.equals(groups.getStringOr(key, "")))
            || filters == null || filters.size() != ChuteContents.SLOTS || filters.getDisabled().size() != ChuteContents.SLOTS
            || filters.getSlotLimits().size() != ChuteContents.SLOTS || filters.getSlotLimits().stream().anyMatch(i -> i < 1 || i > 64)) {
            player.sendOverlayMessage(Component.translatable("message.anvilcraft.disk.data_incompatible").withStyle(ChatFormatting.RED));
            return InteractionResult.FAIL;
        }
        inventory.setFilterEnabled(filters.isFilterEnabled());
        for (int i = 0; i < inventory.size(); i++) {
            inventory.setSlotDisabled(i, filters.getDisabled().get(i));
            inventory.setFilter(i, filters.getFilter(i));
            inventory.setSlotLimit(i, filters.getSlotLimit(i));
        }
        inventory.publish();
        player.sendOverlayMessage(Component.translatable("message.anvilcraft.disk.data_applied"));
        return InteractionResult.SUCCESS;
    }
}
