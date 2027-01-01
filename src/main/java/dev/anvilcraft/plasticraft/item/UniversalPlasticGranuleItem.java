package dev.anvilcraft.plasticraft.item;

import net.minecraft.core.component.DataComponents;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

/**
 * 通过自定义数据从单一物品 ID 中选择十六种染料颜色。
 *
 * <p>默认栈显式记录白色，使村民交易可以用组件谓词准确要求白色塑料粒。</p>
 */
public class UniversalPlasticGranuleItem extends Item implements CreativeColorVariantItem {
    public UniversalPlasticGranuleItem(Properties properties) {
        super(properties.component(
            DataComponents.CUSTOM_DATA,
            PlasticMeltColor.explicitColorData(DyeColor.WHITE)
        ));
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        player.startUsingItem(hand);
        return InteractionResultHolder.consume(player.getItemInHand(hand));
    }

    @Override
    public int getUseDuration(ItemStack stack, LivingEntity user) {
        return 72000;
    }
}
