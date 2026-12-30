package dev.anvilcraft.plasticraft.item;

import dev.anvilcraft.plasticraft.block.AbstractPlasticEntityBlock;
import dev.anvilcraft.plasticraft.init.PlasticraftDataComponents;
import dev.dubhe.anvilcraft.block.LargeCauldronBlock;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BucketItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.AbstractCauldronBlock;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.phys.BlockHitResult;
import net.neoforged.neoforge.fluids.FluidUtil;

import java.util.function.Supplier;

/** 用桶内树脂余量绘制耐久条，只有满桶才能放置流体源。 */
public class HighViscosityResinBucketItem extends BucketItem {
    private static final int USES = 20;
    public static final int CAPACITY = 1000;

    public HighViscosityResinBucketItem(Supplier<? extends Fluid> fluid, Properties properties) {
        super(fluid.get(), properties);
    }

    public static int amount(ItemStack stack) {
        return stack.getItem() instanceof HighViscosityResinBucketItem
            ? stack.getOrDefault(PlasticraftDataComponents.RESIN_USES.get(), USES) * (CAPACITY / USES)
            : 0;
    }

    public static void consumeGlue(Player player, InteractionHand hand) {
        if (player.hasInfiniteMaterials()) {
            return;
        }
        ItemStack stack = player.getItemInHand(hand);
        int left = stack.getOrDefault(PlasticraftDataComponents.RESIN_USES.get(), USES) - 1;
        if (left == 0) {
            player.setItemInHand(hand, new ItemStack(Items.BUCKET));
        } else {
            stack.set(PlasticraftDataComponents.RESIN_USES.get(), left);
        }
    }

    @Override
    public boolean isBarVisible(ItemStack stack) {
        return amount(stack) < CAPACITY;
    }

    @Override
    public int getBarWidth(ItemStack stack) {
        return Math.round(13f * amount(stack) / CAPACITY);
    }

    @Override
    public int getBarColor(ItemStack stack) {
        return Mth.hsvToRgb(amount(stack) / (3f * CAPACITY), 1, 1);
    }

    @Override
    public InteractionResult onItemUseFirst(ItemStack stack, UseOnContext context) {
        var player = context.getPlayer();
        var level = context.getLevel();
        var pos = context.getClickedPos();
        var block = level.getBlockState(pos).getBlock();
        // 普通锅要求满桶，大锅和方块化制品按命中的高度选择液层。
        if (player == null || player.isShiftKeyDown() || block instanceof AbstractCauldronBlock
            || block instanceof LargeCauldronBlock || block instanceof AbstractPlasticEntityBlock<?>) {
            return InteractionResult.PASS;
        }
        return FluidUtil.interactWithFluidHandler(player, context.getHand(), level, pos, context.getClickedFace())
            ? InteractionResult.SUCCESS : InteractionResult.PASS;
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (!player.isShiftKeyDown() || amount(stack) != CAPACITY) {
            return InteractionResultHolder.pass(stack);
        }
        return super.use(level, player, hand);
    }

    @Override
    public boolean emptyContents(
        @Nullable Player player, Level level, BlockPos pos, @Nullable BlockHitResult hit, @Nullable ItemStack stack
    ) {
        return stack != null && amount(stack) == CAPACITY && super.emptyContents(player, level, pos, hit, stack);
    }
}
