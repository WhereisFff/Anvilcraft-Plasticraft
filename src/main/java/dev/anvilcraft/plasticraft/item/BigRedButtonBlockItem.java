package dev.anvilcraft.plasticraft.item;

import dev.anvilcraft.lib.v2.registrum.util.CreativeVariantPickerItem;
import dev.anvilcraft.lib.v2.registrum.util.CreativeVariantPickerRegistry;
import dev.anvilcraft.plasticraft.button.ButtonCap;
import dev.anvilcraft.plasticraft.button.ButtonCaps;
import dev.anvilcraft.plasticraft.button.MountedButtonBlock;
import dev.anvilcraft.plasticraft.init.PlasticraftDataComponents;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;

import java.util.ArrayList;
import java.util.List;

public class BigRedButtonBlockItem extends BlockItem implements CreativeVariantPickerItem {
    public BigRedButtonBlockItem(Block block, Properties properties) {
        super(block, properties);
    }

    @Override
    public Component getName(ItemStack stack) {
        var plastic = ButtonCaps.plastic(stack);
        if (plastic != null) {
            return Component.translatable(this.getDescriptionId() + ".mounted", plastic.create().getHoverName());
        }
        MountedButtonBlock mounted = MountedButtonBlock.get(stack);
        if (mounted != null) {
            ButtonCap named = mounted.namedCap();
            if (named == ButtonCap.RGB) {
                return Component.translatable(this.getDescriptionId() + ".rgb");
            }
            String suffix = named == null || named == ButtonCap.GIANT_ANVIL ? ".mounted" : ".large";
            return Component.translatable(this.getDescriptionId() + suffix, mounted.material().create().getHoverName());
        }
        ButtonCap cap = stack.get(PlasticraftDataComponents.BUTTON_CAP.get());
        if (cap != null) {
            Block anvil = cap.sourceBlock();
            return anvil == null ? Component.translatable(this.getDescriptionId() + ".base")
                : Component.translatable(this.getDescriptionId() + ".small", anvil.getName());
        }
        DyeColor color = stack.getOrDefault(DataComponents.BASE_COLOR, DyeColor.RED);
        return color == DyeColor.RED ? super.getName(stack) : Component.translatable(this.getDescriptionId() + "." + color.getName());
    }

    @Override
    public List<ItemStack> createCreativePickerVariants(ItemStack source) {
        List<ItemStack> variants = new ArrayList<>();
        for (DyeColor color : CreativeVariantPickerRegistry.colorOrder()) {
            ItemStack stack = this.getDefaultInstance();
            if (color != DyeColor.RED) {
                stack.set(DataComponents.BASE_COLOR, color);
            }
            variants.add(stack);
        }
        return variants;
    }
}
