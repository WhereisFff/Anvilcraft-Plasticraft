package dev.anvilcraft.plasticraft.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import dev.anvilcraft.plasticraft.button.ButtonCaps;
import dev.dubhe.anvilcraft.block.entity.BigRedButtonBlockEntity;
import dev.dubhe.anvilcraft.init.item.ModItemTags;
import dev.dubhe.anvilcraft.item.tool.AnvilHammerItem;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(value = AnvilHammerItem.class, remap = false)
abstract class ButtonOffhandMixin {
    @ModifyReturnValue(method = "shouldPlaceOffhandBlock", at = @At("RETURN"))
    private static boolean plasticraft$mountOffhand(boolean original, Player player, Level level, BlockHitResult hit) {
        return original || player.getOffhandItem().getItem() instanceof BlockItem && !player.getOffhandItem().is(ModItemTags.ANVIL_HAMMER)
            && level.getBlockEntity(hit.getBlockPos()) instanceof BigRedButtonBlockEntity button && ButtonCaps.isBare(button.components());
    }
}
