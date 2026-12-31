package dev.anvilcraft.plasticraft.gametest;

import dev.anvilcraft.pigeonplus.block.BlenderBlock;
import dev.anvilcraft.pigeonplus.block.ElectricBlenderBlock;
import dev.anvilcraft.pigeonplus.fluid.PotionFluidUtil;
import dev.anvilcraft.pigeonplus.init.AddonBlocks;
import dev.anvilcraft.pigeonplus.init.AddonFluids;
import dev.anvilcraft.plasticraft.entity.MoldedPlasticAnvilAbilities;
import dev.anvilcraft.plasticraft.entity.PlasticEntityOrientation;
import dev.anvilcraft.plasticraft.molding.type.MoldingProductTypes;
import dev.anvilcraft.plasticraft.recipe.CauldronImpactRecipeProcessor;
import dev.dubhe.anvilcraft.api.event.AnvilEvent;
import net.minecraft.core.BlockPos;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.item.alchemy.Potions;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.testframework.annotation.TestHolder;
import net.neoforged.testframework.gametest.EmptyTemplate;
import net.neoforged.testframework.gametest.ExtendedGameTestHelper;
import net.neoforged.testframework.gametest.GameTest;

import java.util.List;

/** 用实际落砧加工入口验证鸽+ 的单锅与批量酿造。 */
public final class PigeonBrewingGameTests {
    private PigeonBrewingGameTests() {
    }

    @GameTest
    @EmptyTemplate(value = "13x10x13", floor = true)
    @TestHolder(description = "塑料砧砸小锅整锅酿造，巨砧砸大锅仅转化一批并保留其余液层")
    static void plasticBrewing(ExtendedGameTestHelper helper) {
        for (boolean large : List.of(false, true)) {
            BlockPos base = new BlockPos(large ? 8 : 3, 2, 5);
            helper.setBlock(base, blender(true));
            var pot = large
                ? MoldedPlasticAnvilGameTests.createCauldronProduct(helper, base.above(), 2, 41, 8, MoldingProductTypes.LARGE_CAULDRON_ID)
                : MoldedPlasticAnvilGameTests.createCauldronProduct(helper, base.above(), 17, 12, 12, MoldingProductTypes.CAULDRON_ID);
            var anvil = large
                ? MoldedPlasticAnvilGameTests.createGiantProduct(helper, base.above(5))
                : MoldedPlasticAnvilGameTests.createProduct(helper, base.above(5),
                    PlasticEntityOrientation.DEFAULT, MoldingProductTypes.ANVIL_ID);
            var fluids = pot.getMoldedFluidHandler();
            fluids.setFluids(large
                ? List.of(new FluidStack(Fluids.LAVA, 250), new FluidStack(Fluids.WATER, 10000))
                : List.of(new FluidStack(Fluids.WATER, 750)));
            var input = pot.getMoldedItemHandler().inputView();
            input.insertItem(0, new ItemStack(Items.NETHER_WART, 2), false);
            CauldronImpactRecipeProcessor.process(helper.getLevel(), anvil, pot);
            CauldronImpactRecipeProcessor.process(helper.getLevel(), anvil, pot);
            String name = large ? "塑料大锅" : "塑料小锅";
            helper.assertTrue(input.getStackInSlot(0).getCount() == 1, name + "没有恰好消耗一个下界疣");
            var result = fluids.copyFluids();
            helper.assertTrue(isAwkward(result.getLast(), large ? 8000 : 750), name + "粗制药水数量或组件不符");
            if (large) {
                helper.assertTrue(result.size() == 3 && result.getFirst().is(Fluids.LAVA) && result.getFirst().getAmount() == 250
                    && result.get(1).is(Fluids.WATER) && result.get(1).getAmount() == 2000, "大锅破坏了其他液层或剩余水量");
            }
        }
        helper.succeed();
    }

    @GameTest
    @EmptyTemplate(value = "13x10x13", floor = true)
    @TestHolder(description = "塑料巨砧命中本体大锅时触发一次鸽+ 批量酿造")
    static void giantBrewsInBlockCauldron(ExtendedGameTestHelper helper) {
        BlockPos base = new BlockPos(7, 3, 7);
        var neighbor = MoldedPlasticAnvilGameTests.placeLargeCauldron(helper, base.west(3));
        helper.setBlock(base.west(3).below(), blender(true));
        neighbor.getFluids().setFluids(List.of(new FluidStack(Fluids.WATER, 1000)));
        PlasticraftTestData.items(neighbor.getInputHandler()).insertItem(0, new ItemStack(Items.NETHER_WART), false);
        var pot = MoldedPlasticAnvilGameTests.placeLargeCauldron(helper, base);
        helper.setBlock(base.below(), blender(true));
        pot.getFluids().setFluids(List.of(new FluidStack(Fluids.WATER, 10000)));
        var input = PlasticraftTestData.items(pot.getInputHandler());
        input.insertItem(0, new ItemStack(Items.NETHER_WART, 2), false);
        var giant = MoldedPlasticAnvilGameTests.createGiantProduct(helper, new BlockPos(2, 7, 2));
        helper.assertTrue(MoldedPlasticAnvilGameTests.handleGiantLanding(helper, giant, base.above(3), 4f), "塑料巨砧未命中大锅");
        MoldedPlasticAnvilAbilities.handleLanding(giant,
            new AnvilEvent.OnLand(helper.getLevel(), helper.absolutePos(base.above(3).west()), giant, 4f));
        helper.assertTrue(neighbor.getFluids().copyFluids().getFirst().is(Fluids.WATER), "巨砧边缘误触发相邻大锅");
        helper.assertTrue(pot.getFluids().copyFluids().stream().anyMatch(stack -> isAwkward(stack, 8000))
            && input.getStackInSlot(0).getCount() == 1, "塑料巨砧没有在本体大锅完成一批酿造");
        helper.succeed();
    }

    @GameTest
    @EmptyTemplate(value = "13x10x13", floor = true)
    @TestHolder(description = "塑料大锅缺热时保留酿造材料，非加热搅拌配方仍可加工")
    static void coldBlending(ExtendedGameTestHelper helper) {
        BlockPos base = new BlockPos(5, 2, 5);
        helper.setBlock(base.east(), blender(false));
        var pot = MoldedPlasticAnvilGameTests.createCauldronProduct(helper, base.above(), 2, 41, 8, MoldingProductTypes.LARGE_CAULDRON_ID);
        var fluids = pot.getMoldedFluidHandler();
        fluids.setFluids(List.of(new FluidStack(Fluids.WATER, 1000)));
        var input = pot.getMoldedItemHandler().inputView();
        input.insertItem(0, new ItemStack(Items.NETHER_WART), false);
        var giant = MoldedPlasticAnvilGameTests.createGiantProduct(helper, base.above(5));
        CauldronImpactRecipeProcessor.process(helper.getLevel(), giant, pot);
        helper.assertTrue(input.getStackInSlot(0).is(Items.NETHER_WART) && fluids.getBottomFluid().is(Fluids.WATER),
            "缺热时消耗了酿造材料");
        fluids.setFluids(List.of());
        input.extractItem(0, 1, false);
        input.insertItem(0, new ItemStack(Items.WHEAT, 25), false);
        var anvil = MoldedPlasticAnvilGameTests.createProduct(helper, base.above(4),
            PlasticEntityOrientation.DEFAULT, MoldingProductTypes.ANVIL_ID);
        CauldronImpactRecipeProcessor.process(helper.getLevel(), anvil, pot);
        helper.assertTrue(fluids.getBottomFluid().is(AddonFluids.MIXED_BIOMASS.get()) && input.getStackInSlot(0).isEmpty(),
            "塑料锅未用小麦搅拌出混合生物质");
        helper.succeed();
    }

    @GameTest
    @EmptyTemplate(value = "9x10x9", floor = true)
    @TestHolder(description = "大锅药水层已满时保留全部原料和液层")
    static void brewingNeedsRoom(ExtendedGameTestHelper helper) {
        BlockPos base = new BlockPos(4, 2, 4);
        helper.setBlock(base, blender(true));
        var pot = MoldedPlasticAnvilGameTests.createCauldronProduct(helper, base.above(), 2, 41, 8, MoldingProductTypes.LARGE_CAULDRON_ID);
        var fluids = pot.getMoldedFluidHandler();
        var full = PotionFluidUtil.withContents(new FluidStack(AddonFluids.POTION.get(), fluids.getTankCapacity(0)),
            new PotionContents(Potions.AWKWARD));
        fluids.setFluids(List.of(new FluidStack(Fluids.WATER, 10000), full));
        var input = pot.getMoldedItemHandler().inputView();
        input.insertItem(0, new ItemStack(Items.NETHER_WART), false);
        var giant = MoldedPlasticAnvilGameTests.createGiantProduct(helper, base.above(5));
        CauldronImpactRecipeProcessor.process(helper.getLevel(), giant, pot);
        var after = fluids.copyFluids();
        helper.assertTrue(input.getStackInSlot(0).is(Items.NETHER_WART) && after.size() == 2
            && after.getFirst().is(Fluids.WATER) && after.getFirst().getAmount() == 10000
            && isAwkward(after.getLast(), full.getAmount()), "药水层已满时仍消耗材料或改变液层");
        helper.succeed();
    }

    private static boolean isAwkward(FluidStack stack, int amount) {
        var contents = PotionFluidUtil.getContents(stack);
        return stack.getAmount() == amount && contents != null && contents.potion().filter(Potions.AWKWARD::equals).isPresent();
    }

    private static BlockState blender(boolean heating) {
        return AddonBlocks.ELECTRIC_BLENDER.get().defaultBlockState()
            .setValue(BlenderBlock.HEAD, BlenderBlock.BlenderHead.BLAZE)
            .setValue(BlenderBlock.WORKING, true)
            .setValue(ElectricBlenderBlock.HEATING, heating);
    }
}
