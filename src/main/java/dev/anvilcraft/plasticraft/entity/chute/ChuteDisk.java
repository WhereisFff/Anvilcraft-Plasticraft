package dev.anvilcraft.plasticraft.entity.chute;

import dev.anvilcraft.plasticraft.molding.product.ChuteContents;
import dev.dubhe.anvilcraft.api.itemhandler.FilteredItemStackHandler;
import dev.dubhe.anvilcraft.init.block.ModBlockEntities;
import dev.dubhe.anvilcraft.init.block.ModBlocks;
import dev.dubhe.anvilcraft.init.item.ModItems;
import dev.dubhe.anvilcraft.item.DiskItem;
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
            var tag = DiskItem.createData(disk);
            tag.putString("StoredFrom", BuiltInRegistries.BLOCK_ENTITY_TYPE.getKey(ModBlockEntities.CHUTE.get()).toString());
            tag.putString("StoredBlock", BuiltInRegistries.BLOCK.getKey(ModBlocks.CHUTE.get()).toString());
            tag.put("Filtering", inventory.serializeFiltering());
            var groups = new CompoundTag();
            groups.putString("0", GROUP);
            tag.put("CompatibleGroups", groups);
            player.displayClientMessage(Component.translatable("message.anvilcraft.disk.data_stored"), true);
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
        var tag = DiskItem.getData(disk);
        var groups = tag.getCompound("CompatibleGroups");
        var data = tag.getCompound("Filtering");
        var filters = FilteredItemStackHandler.CODEC.parse(NbtOps.INSTANCE, data).result().orElse(null);
        if (groups.getAllKeys().stream().noneMatch(key -> GROUP.equals(groups.getString(key)))
            || filters == null || filters.getSlots() != ChuteContents.SLOTS || filters.getDisabled().size() != ChuteContents.SLOTS
            || filters.getSlotLimits().size() != ChuteContents.SLOTS || filters.getSlotLimits().stream().anyMatch(i -> i < 1 || i > 64)) {
            player.displayClientMessage(Component.translatable("message.anvilcraft.disk.data_incompatible")
                .withStyle(ChatFormatting.RED), true);
            return InteractionResult.FAIL;
        }
        // 本体的解码构造器只还原槽位，开关由磁盘单独读取。
        inventory.setFilterEnabled(data.getBoolean("filterEnabled"));
        for (int i = 0; i < inventory.getSlots(); i++) {
            inventory.setSlotDisabled(i, filters.getDisabled().get(i));
            inventory.setFilter(i, filters.getFilter(i));
            inventory.setSlotLimit(i, filters.getSlotLimit(i));
        }
        inventory.publish();
        player.displayClientMessage(Component.translatable("message.anvilcraft.disk.data_applied"), true);
        return InteractionResult.SUCCESS;
    }
}
