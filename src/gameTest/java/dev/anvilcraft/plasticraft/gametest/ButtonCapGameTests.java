package dev.anvilcraft.plasticraft.gametest;

import dev.anvilcraft.plasticraft.button.ButtonCap;
import dev.anvilcraft.plasticraft.button.ButtonCaps;
import dev.anvilcraft.plasticraft.button.ButtonDisplayPower;
import dev.anvilcraft.plasticraft.button.MountedButtonBlock;
import dev.anvilcraft.plasticraft.entity.PlasticEntityOrientation;
import dev.anvilcraft.plasticraft.init.PlasticraftDataComponents;
import dev.anvilcraft.plasticraft.init.block.PlasticraftBlocks;
import dev.anvilcraft.plasticraft.item.MoldedPlasticDemoItemStacks;
import dev.anvilcraft.plasticraft.material.PlasticMaterial;
import dev.anvilcraft.plasticraft.molding.product.MoldedPlasticContents;
import dev.anvilcraft.plasticraft.molding.product.MoldedPlasticData;
import dev.anvilcraft.plasticraft.molding.type.MoldingProductTypes;
import dev.anvilcraft.plasticraft.recipe.ButtonDyeingRecipe;
import dev.anvilcraft.plasticraft.network.SwitchButtonBasePacket;
import dev.anvilcraft.plasticraft.network.SwitchPlacedButtonPacket;
import dev.dubhe.anvilcraft.api.power.PowerGrid;
import dev.dubhe.anvilcraft.block.entity.BigRedButtonBlockEntity;
import dev.dubhe.anvilcraft.block.BigRedButtonBlock;
import dev.dubhe.anvilcraft.init.block.ModBlocks;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.DyeItem;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.BlockItemStateProperties;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.testframework.annotation.TestHolder;
import net.neoforged.testframework.gametest.EmptyTemplate;
import net.neoforged.testframework.gametest.ExtendedGameTestHelper;
import net.minecraft.gametest.framework.GameTest;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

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
        var level = helper.getLevel();
        var customName = Component.literal("定制按钮");
        for (DyeColor color : DyeColor.values()) {
            ItemStack stack = ModBlocks.BIG_RED_BUTTON.asStack();
            stack.set(DataComponents.CUSTOM_NAME, customName);
            if (color == DyeColor.RED) {
                stack.set(DataComponents.BASE_COLOR, DyeColor.BLUE);
            }
            ItemStack dye = new ItemStack(DyeItem.byColor(color));
            var input = CraftingInput.of(2, 1, List.of(stack, dye));
            var recipe = level.getRecipeManager().getRecipeFor(RecipeType.CRAFTING, input, level).orElseThrow();
            check(recipe.value() instanceof ButtonDyeingRecipe, color.getName() + "未匹配按钮染色配方");
            stack = recipe.value().assemble(input, level.registryAccess());
            check(stack.is(ModBlocks.BIG_RED_BUTTON.asItem()) && stack.getOrDefault(DataComponents.BASE_COLOR, DyeColor.RED) == color
                && customName.equals(stack.get(DataComponents.CUSTOM_NAME)), color.getName() + "染色后颜色或自定义名称有误");
            if (color == DyeColor.RED) {
                ItemStack original = ModBlocks.BIG_RED_BUTTON.asStack();
                original.set(DataComponents.CUSTOM_NAME, customName);
                check(ItemStack.isSameItemSameComponents(original, stack), "染回红色后无法与同名原装按钮堆叠");
            }
            player.setItemInHand(hand, stack);
            new SwitchButtonBasePacket(hand, color, false).handleOnServer(player);
            check(ButtonCaps.isBare(stack), color.getName() + "按钮拆盖后没有变为底座");
            var bareInput = CraftingInput.of(2, 1, List.of(stack, dye));
            check(level.getRecipeManager().getRecipeFor(RecipeType.CRAFTING, bareInput, level).isEmpty(),
                color.getName() + "底座仍可染色");
            new SwitchButtonBasePacket(hand, color, true).handleOnServer(player);
            check(!ButtonCaps.isBare(stack) && stack.getOrDefault(DataComponents.BASE_COLOR, DyeColor.RED) == color,
                color.getName() + "按钮恢复原装盖时改变了颜色");
        }
        var base = ModBlocks.BIG_RED_BUTTON.asStack();
        base.set(DataComponents.BASE_COLOR, DyeColor.BLUE);
        player.setItemInHand(hand, base);
        new SwitchButtonBasePacket(hand, DyeColor.BLUE, false).handleOnServer(player);
        level.setBlockAndUpdate(pos.below(), Blocks.STONE.defaultBlockState());
        var floor = new BlockHitResult(pos.getBottomCenter(), Direction.UP, pos.below(), false);
        check(player.gameMode.useItemOn(player, level, base, hand, floor).consumesAction(), "生存模式无法放置蓝色底座");
        var button = (BigRedButtonBlockEntity) level.getBlockEntity(pos);
        check(button != null && ButtonCaps.isBare(button.components()), "放置时遗失底座帽型");
        ItemStack log = new ItemStack(Items.OAK_LOG);
        log.set(DataComponents.CUSTOM_NAME, Component.literal("定制木盖"));
        var cap = MoldedPlasticDemoItemStacks.product(
            PlasticMaterial.UNIVERSAL, MoldingProductTypes.BOTTLE_CAP_ID, DyeColor.LIME
        ).orElseThrow();
        var orientation = PlasticraftDataComponents.PLACEMENT_ORIENTATION.get();
        cap.set(orientation, new PlasticEntityOrientation(Direction.NORTH, 2));
        var block = PlasticMaterial.CLEAR.productStack(DyeColor.CYAN);
        var tank = MoldedPlasticDemoItemStacks.product(
            PlasticMaterial.CLEAR, MoldingProductTypes.TANK_ID, DyeColor.BLUE
        ).orElseThrow();
        var data = MoldedPlasticData.get(tank).orElseThrow();
        var contents = new MoldedPlasticContents(data.contents().items(), List.of(new FluidStack(Fluids.WATER, 250)));
        MoldedPlasticData.set(tank, data.withContents(contents));
        var resin = PlasticraftBlocks.RESIN_ANVIL.asStack();
        for (var original : List.of(log, cap, block, tank, resin)) {
            player.setItemInHand(hand, original.copy());
            var baseHit = pick(player, pos);
            check(player.gameMode.useItemOn(player, level, player.getMainHandItem(), hand, baseHit).consumesAction()
                && player.getMainHandItem().isEmpty(), "安装后没有消耗手持材料");
            check(button.press(player), "无法按住安装了 " + original + " 的按钮");
            var installed = ButtonCaps.material(button.components());
            check(installed != null && ItemStack.matches(original, installed.create()),
                "按压后安装物的组件发生变化：" + original);
            check((ButtonCaps.plastic(button.components()) != null) == (original == cap),
                "安装物使用了错误的按钮组件：" + original);
            if (original == log || original == cap) {
                helper.assertTrue(PlasticraftAdvancementGameTests.done(player, "bottle_cap") == (original == cap),
                    "瓶盖进度没有区分木头和塑料瓶盖");
            }
            var state = level.getBlockState(pos);
            var picked = state.getCloneItemStack(baseHit, level, pos, player);
            var complete = picked.copy();
            button.saveToItem(complete, level.registryAccess());
            for (var copy : List.of(picked, complete)) {
                var material = ButtonCaps.material(copy);
                check(material != null && ItemStack.matches(original, material.create()), "中键复制丢失了安装物组件：" + original);
                if (original == cap) {
                    check(PlasticEntityOrientation.forPlacement(Direction.UP, player).equals(copy.get(orientation)),
                        "中键复制未保留瓶盖的安装方向");
                }
            }
            var drops = Block.getDrops(state, level, pos, button);
            check(drops.size() == 2
                && drops.stream().anyMatch(stack -> ItemStack.matches(stack, original))
                && drops.stream().anyMatch(stack -> stack.is(ModBlocks.BIG_RED_BUTTON.asItem())
                    && stack.get(DataComponents.BASE_COLOR) == DyeColor.BLUE && ButtonCaps.material(stack) == null),
                "破坏已安装的按钮时没有分别返还带组件的材料和蓝色按钮");
            player.setItemInHand(hand, picked);
            int before = inventoryCount(player, original);
            new SwitchButtonBasePacket(hand, DyeColor.BLUE, false).handleOnServer(player);
            check(ButtonCaps.isBare(picked) && !picked.has(orientation) && inventoryCount(player, original) == before + 1,
                "手持已安装的按钮拆盖时没有返还原材料");
            player.setItemInHand(hand, ItemStack.EMPTY);
            var remove = new SwitchPlacedButtonPacket(pos, pick(player, pos).getLocation(), false);
            before = inventoryCount(player, original);
            remove.handleOnServer(player);
            check(!level.getBlockState(pos).getValue(BigRedButtonBlock.PRESSED), "拆下按住的盖子后底座仍然通电");
            remove.handleOnServer(player);
            check(ButtonCaps.isBare(button.components()) && inventoryCount(player, original) == before + 1,
                "已放置的按钮拆盖时遗失或重复返还了材料：" + original);
            assertBrokenCopy(helper, player, pos.east(), complete, original);
        }
        helper.succeed();
    }

    private static void assertBrokenCopy(
        ExtendedGameTestHelper helper, ServerPlayer player, BlockPos pos, ItemStack copy, ItemStack original
    ) {
        var level = helper.getLevel();
        level.setBlockAndUpdate(pos.below(), Blocks.STONE.defaultBlockState());
        player.setItemInHand(InteractionHand.MAIN_HAND, copy);
        var floor = new BlockHitResult(pos.getBottomCenter(), Direction.UP, pos.below(), false);
        check(player.gameMode.useItemOn(player, level, copy, InteractionHand.MAIN_HAND, floor).consumesAction(),
            "无法放置复制的按钮：" + original);
        check(level.destroyBlock(pos, true, player), "无法破坏复制的按钮：" + original);
        var drops = level.getEntitiesOfClass(ItemEntity.class, new AABB(pos).inflate(0.25));
        check(drops.stream().anyMatch(drop -> ItemStack.matches(drop.getItem(), original)),
            "破坏复制的按钮后，掉落材料与安装前的物品不一致：" + original);
        drops.forEach(ItemEntity::discard);
    }

    @GameTest(timeoutTicks = 80)
    @EmptyTemplate(value = "7x6x7", floor = true)
    @TestHolder(description = "按钮上的成型舱和打印组件随电网切换展示状态并同步，普通中继器保留红石状态")
    static void mountedMoldingMachinesFollowPowerGrid(ExtendedGameTestHelper helper) {
        var level = helper.getLevel();
        var generator = helper.absolutePos(new BlockPos(3, 2, 3));
        level.setBlockAndUpdate(generator, ModBlocks.CREATIVE_GENERATOR.getDefaultState());
        var player = helper.makeTickingMockServerPlayerInLevel(GameType.SURVIVAL);
        var parts = List.of(PlasticraftBlocks.PLASTIC_MOLDING_CHAMBER.get(),
            PlasticraftBlocks.PLASTIC_3D_PRINTING_COMPONENT.get(), Blocks.REPEATER);
        Map<BigRedButtonBlockEntity, BigRedButtonBlockEntity> observers = new LinkedHashMap<>();
        int wait = PowerGrid.gridInterval() + 3;
        helper.startSequence().thenExecuteAfter(wait, () -> {
            for (int i = 0; i < parts.size(); i++) {
                var pos = generator.offset(i - 1, 0, 1);
                check(PowerGrid.findPowerGridContains(level, pos.getCenter()).filter(PowerGrid::isWorking).isPresent(),
                    "创造发电机没有覆盖底座 " + pos);
                level.setBlockAndUpdate(pos, ModBlocks.BIG_RED_BUTTON.getDefaultState().setValue(BigRedButtonBlock.FACING, Direction.UP));
                if (!(level.getBlockEntity(pos) instanceof BigRedButtonBlockEntity button)) {
                    throw new GameTestAssertException("未放置大红按钮底座");
                }
                ButtonCaps.set(button, ButtonCap.BASE, null, null);
                player.setPos(pos.getBottomCenter().add(0, 1, 0));
                var material = new ItemStack(parts.get(i));
                if (material.is(Items.REPEATER)) {
                    material.set(DataComponents.BLOCK_STATE, BlockItemStateProperties.EMPTY.with(BlockStateProperties.POWERED, true));
                }
                player.setItemInHand(InteractionHand.MAIN_HAND, material);
                player.gameMode.useItemOn(player, level, material, InteractionHand.MAIN_HAND, pick(player, pos));
                var mounted = MountedButtonBlock.get(button.components());
                check(mounted != null && mounted.state().is(parts.get(i)), "底座未安装 " + parts.get(i));
                observers.put(button, new BigRedButtonBlockEntity(pos, button.getBlockState()));
            }
            assertMountedPower(helper, observers, true);
            level.removeBlock(generator, false);
        }).thenExecuteAfter(wait, () -> assertMountedPower(helper, observers, false)).thenSucceed();
    }

    private static void assertMountedPower(
        ExtendedGameTestHelper helper, Map<BigRedButtonBlockEntity, BigRedButtonBlockEntity> observers, boolean supplied
    ) {
        var level = helper.getLevel();
        observers.forEach((button, observer) -> {
            var pos = button.getBlockPos();
            var mounted = MountedButtonBlock.get(button.components());
            var mount = ButtonCaps.mount(level, pos);
            if (mounted == null || mount == null || !(button.getUpdatePacket() instanceof ClientboundBlockEntityDataPacket packet)) {
                throw new GameTestAssertException("底座缺少已安装的方块、展示模型或同步包");
            }
            boolean repeater = mounted.state().is(Blocks.REPEATER);
            boolean gridPowered = supplied && !repeater;
            boolean modelPowered = supplied || repeater;
            var state = mount.parts().get(BlockPos.ZERO);
            check(ButtonDisplayPower.get(button).isDisplayPowered() == gridPowered && state != null
                    && state.getValue(BlockStateProperties.POWERED) == modelPowered,
                "底座展示的 " + mounted.state().getBlock() + " 通电状态应为 " + modelPowered);
            observer.handleUpdateTag(packet.getTag(), level.registryAccess());
            var received = MountedButtonBlock.get(observer.components());
            boolean receivedPower = ButtonDisplayPower.get(observer).isDisplayPowered();
            check(received != null && receivedPower == gridPowered
                    && received.withGridPower(receivedPower).state() == state,
                "同步后 " + mounted.state().getBlock() + " 的展示模型与底座不一致");
        });
    }

    private static BlockHitResult pick(ServerPlayer player, BlockPos pos) {
        Vec3 eye = player.getEyePosition();
        return player.level().clip(new ClipContext(eye, pos.getBottomCenter(), ClipContext.Block.OUTLINE, ClipContext.Fluid.NONE, player));
    }

    private static void check(boolean condition, String message) {
        if (!condition) {
            throw new GameTestAssertException(message);
        }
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
