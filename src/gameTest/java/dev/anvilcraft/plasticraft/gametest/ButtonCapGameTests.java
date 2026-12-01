package dev.anvilcraft.plasticraft.gametest;

import dev.anvilcraft.plasticraft.button.ButtonCaps;
import dev.anvilcraft.plasticraft.item.MoldedPlasticDemoItemStacks;
import dev.anvilcraft.plasticraft.material.PlasticMaterial;
import dev.anvilcraft.plasticraft.molding.type.MoldingProductTypes;
import dev.anvilcraft.plasticraft.network.SwitchButtonBasePacket;
import dev.anvilcraft.plasticraft.network.SwitchPlacedButtonPacket;
import dev.dubhe.anvilcraft.block.entity.BigRedButtonBlockEntity;
import dev.dubhe.anvilcraft.block.utility.redstone.BigRedButtonBlock;
import dev.dubhe.anvilcraft.init.block.ModBlocks;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.testframework.annotation.TestHolder;
import net.neoforged.testframework.gametest.EmptyTemplate;
import net.neoforged.testframework.gametest.ExtendedGameTestHelper;
import net.neoforged.testframework.gametest.GameTest;

import java.util.List;

public final class ButtonCapGameTests {
    private ButtonCapGameTests() {
    }

    @GameTest(timeoutTicks = 30)
    @EmptyTemplate(value = "5x6x5", floor = true)
    @TestHolder(description = "不同颜色的底座接受自定义安装物，拆卸、复制和破坏时保留材料及原物品组件")
    static void buttonCapReturnsMaterial(ExtendedGameTestHelper helper) {
        BlockPos pos = helper.absolutePos(new BlockPos(2, 2, 2));
        ServerPlayer player = helper.makeTickingMockServerPlayerInLevel(GameType.SURVIVAL);
        player.setPos(pos.getBottomCenter().add(0, 1, 0));
        var hand = InteractionHand.MAIN_HAND;
        for (DyeColor color : DyeColor.values()) {
            ItemStack stack = ModBlocks.BIG_RED_BUTTON.asStack();
            if (color != DyeColor.RED) {
                stack.set(DataComponents.BASE_COLOR, color);
            }
            player.setItemInHand(hand, stack);
            new SwitchButtonBasePacket(hand, color, false).handleOnServer(player);
            helper.assertTrue(ButtonCaps.isBare(stack), color.getName() + "按钮拆盖后没有变为底座");
            new SwitchButtonBasePacket(hand, color, true).handleOnServer(player);
            helper.assertTrue(!ButtonCaps.isBare(stack) && stack.getOrDefault(DataComponents.BASE_COLOR, DyeColor.RED) == color,
                color.getName() + "按钮恢复原装盖时改变了颜色");
        }
        var base = ModBlocks.BIG_RED_BUTTON.asStack();
        base.set(DataComponents.BASE_COLOR, DyeColor.BLUE);
        player.setItemInHand(hand, base);
        new SwitchButtonBasePacket(hand, DyeColor.BLUE, false).handleOnServer(player);
        var level = helper.getLevel();
        var floor = new BlockHitResult(pos.getBottomCenter(), Direction.UP, pos.below(), false);
        helper.assertTrue(player.gameMode.useItemOn(player, level, base, hand, floor).consumesAction(), "生存模式无法放置蓝色底座");
        var button = (BigRedButtonBlockEntity) level.getBlockEntity(pos);
        helper.assertTrue(button != null && ButtonCaps.isBare(button.components()), "放置时遗失底座帽型");
        ItemStack log = new ItemStack(Items.OAK_LOG);
        log.set(DataComponents.CUSTOM_NAME, Component.literal("定制木盖"));
        var plastic = MoldedPlasticDemoItemStacks.product(
            PlasticMaterial.UNIVERSAL, MoldingProductTypes.BOTTLE_CAP_ID, DyeColor.LIME
        ).orElseThrow();
        for (var original : List.of(log, plastic)) {
            player.setItemInHand(hand, original.copy());
            var baseHit = pick(player, pos);
            helper.assertTrue(player.gameMode.useItemOn(player, level, player.getMainHandItem(), hand, baseHit).consumesAction()
                && player.getMainHandItem().isEmpty(), "安装后没有消耗手持材料");
            var state = level.getBlockState(pos);
            var picked = state.getBlock().getCloneItemStack(level, pos, state, false, player);
            var drops = Block.getDrops(state, level, pos, button);
            helper.assertTrue(drops.size() == 2
                && drops.stream().anyMatch(stack -> ItemStack.matches(stack, original))
                && drops.stream().anyMatch(stack -> stack.is(ModBlocks.BIG_RED_BUTTON.asItem())
                    && stack.get(DataComponents.BASE_COLOR) == DyeColor.BLUE && ButtonCaps.material(stack) == null),
                "破坏已安装的按钮时没有分别返还带组件的材料和蓝色按钮");
            player.setItemInHand(hand, picked);
            int before = inventoryCount(player, original);
            new SwitchButtonBasePacket(hand, DyeColor.BLUE, false).handleOnServer(player);
            helper.assertTrue(ButtonCaps.isBare(picked) && inventoryCount(player, original) == before + 1,
                "手持已安装的按钮拆盖时没有返还原材料");
            player.setItemInHand(hand, ItemStack.EMPTY);
            helper.assertTrue(button.press(player), "装盖按钮应能由玩家按住");
            var remove = new SwitchPlacedButtonPacket(pos, pick(player, pos).getLocation(), false);
            before = inventoryCount(player, original);
            remove.handleOnServer(player);
            helper.assertTrue(!level.getBlockState(pos).getValue(BigRedButtonBlock.PRESSED), "拆下按住的盖子后底座仍然通电");
            remove.handleOnServer(player);
            helper.assertTrue(ButtonCaps.isBare(button.components()) && inventoryCount(player, original) == before + 1,
                "已放置的按钮拆盖时遗失或重复返还了材料");
        }
        helper.succeed();
    }

    private static BlockHitResult pick(ServerPlayer player, BlockPos pos) {
        Vec3 eye = player.getEyePosition();
        return player.level().clip(new ClipContext(eye, pos.getBottomCenter(), ClipContext.Block.OUTLINE, ClipContext.Fluid.NONE, player));
    }

    private static int inventoryCount(ServerPlayer player, ItemStack expected) {
        int count = 0;
        var inventory = player.getInventory();
        for (int slot = 0; slot < inventory.getContainerSize(); slot++) {
            var item = inventory.getItem(slot);
            if (ItemStack.isSameItemSameComponents(item, expected)) {
                count += item.getCount();
            }
        }
        return count;
    }
}
