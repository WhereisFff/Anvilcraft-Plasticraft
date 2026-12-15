package dev.anvilcraft.plasticraft.mixin;

import net.minecraft.world.entity.player.Inventory;
import net.neoforged.neoforge.transfer.item.PlayerInventoryWrapper;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** 通过事务包装的背包查找当前菜单，以便在仓储转移时保留该菜单的槽位限制。 */
@Mixin(value = PlayerInventoryWrapper.class, remap = false)
public interface CrateInventoryAccessor {
    @Accessor("inventory")
    Inventory plasticraft$inventory();
}
