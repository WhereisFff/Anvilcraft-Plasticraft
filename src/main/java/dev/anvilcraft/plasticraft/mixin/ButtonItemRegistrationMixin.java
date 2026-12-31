package dev.anvilcraft.plasticraft.mixin;

import dev.anvilcraft.lib.v2.registrum.builders.BlockBuilder;
import dev.anvilcraft.lib.v2.registrum.builders.ItemBuilder;
import dev.anvilcraft.plasticraft.item.BigRedButtonBlockItem;
import dev.dubhe.anvilcraft.init.block.ModBlocks;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.level.block.Block;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.Slice;

@Mixin(value = ModBlocks.class, remap = false)
abstract class ButtonItemRegistrationMixin {
    @Redirect(method = "<clinit>",
        slice = @Slice(from = @At(value = "CONSTANT", args = "stringValue=big_red_button"),
            to = @At(value = "FIELD", target = "Ldev/dubhe/anvilcraft/init/block/ModBlocks;BIG_RED_BUTTON:"
                + "Ldev/anvilcraft/lib/v2/registrum/util/entry/BlockEntry;")),
        at = @At(value = "INVOKE", target = "Ldev/anvilcraft/lib/v2/registrum/builders/BlockBuilder;item()"
            + "Ldev/anvilcraft/lib/v2/registrum/builders/ItemBuilder;"))
    private static <T extends Block, P> ItemBuilder<BlockItem, BlockBuilder<T, P>> plasticraft$buttonItem(BlockBuilder<T, P> builder) {
        return builder.item(BigRedButtonBlockItem::new);
    }
}
