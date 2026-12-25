package dev.anvilcraft.plasticraft.gametest;

import dev.anvilcraft.pigeonplus.block.NozzleBlock;
import dev.anvilcraft.pigeonplus.block.entity.NozzleExhaustBlockEntity;
import dev.anvilcraft.pigeonplus.init.AddonBlocks;
import dev.anvilcraft.pigeonplus.init.AddonFluids;
import dev.anvilcraft.pigeonplus.util.NozzleExhaustUtil;
import dev.anvilcraft.plasticraft.init.block.PlasticraftFluids;
import dev.dubhe.anvilcraft.block.entity.LargeCauldronBlockEntity;
import dev.dubhe.anvilcraft.init.block.ModBlocks;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.testframework.annotation.TestHolder;
import net.neoforged.testframework.gametest.EmptyTemplate;
import net.neoforged.testframework.gametest.ExtendedGameTestHelper;
import net.neoforged.testframework.gametest.GameTest;

import java.util.List;

/** 安装鸽+ 后在真实喷管上验证高热燃料混合燃烧。 */
public final class PigeonNozzleGameTests {
    private PigeonNozzleGameTests() {
    }

    @GameTest(timeoutTicks = 45)
    @EmptyTemplate("13x9x9")
    @TestHolder(description = "密闭大锅消耗高热燃料与液氧产生白色氢氧尾流，移除喷管后恢复普通燃烧")
    static void highHeatNozzle(ExtendedGameTestHelper helper) {
        var level = helper.getLevel();
        helper.runAfterDelay(20 - level.getGameTime() % 20, () -> {
            BlockPos center = helper.absolutePos(new BlockPos(4, 4, 4));
            var block = ModBlocks.LARGE_CAULDRON.get();
            var state = block.getStateDefinition().getPossibleStates().stream().filter(block::isMainPart).findFirst().orElseThrow();
            level.setBlockAndUpdate(center, state);
            block.setPlacedBy(level, center, state, null, ItemStack.EMPTY);
            var pot = (LargeCauldronBlockEntity) level.getBlockEntity(center);
            var fuel = PlasticraftFluids.HIGH_HEAT_FUEL.get();
            var oxygen = AddonFluids.LIQUID_OXYGEN.get();
            var fluids = pot.getFluids();
            fluids.setFluids(List.of(new FluidStack(oxygen, 1000), new FluidStack(fuel, 1000)));
            pot.setIgnited(true);
            helper.assertTrue(pot.isIgnited() && !NozzleExhaustUtil.hasAnyPropellant(pot), "敞口锅误触发混合燃烧");

            BlockPos pos = center.east(NozzleExhaustUtil.NOZZLE_MAIN_OFFSET_Y);
            var nozzle = AddonBlocks.NOZZLE.get();
            var nozzleState = nozzle.getStateDefinition().getPossibleStates().stream().filter(nozzle::isMainPart)
                .findFirst().orElseThrow().setValue(NozzleBlock.FACING, Direction.EAST);
            level.setBlockAndUpdate(pos, nozzleState);
            nozzle.setPlacedBy(level, pos, nozzleState, null, ItemStack.EMPTY);
            var exhaust = (NozzleExhaustBlockEntity) level.getBlockEntity(pos);
            NozzleExhaustBlockEntity.tick(level, pos, nozzleState, exhaust);
            helper.assertTrue(exhaust.isExhaustStarting() && exhaust.getActivePropellant() == NozzleExhaustUtil.JetPropellant.HYDROGEN,
                "喷管没有启动氢氧尾流");
            helper.assertTrue(fluids.copyFluids().stream().anyMatch(f -> f.is(fuel) && f.getAmount() == 200)
                && fluids.copyFluids().stream().anyMatch(f -> f.is(oxygen) && f.getAmount() == 500), "喷管首批耗量错误");
            helper.runAfterDelay(1, () -> {
                helper.assertTrue(fluids.getTotalAmount() == 700, "一个消耗周期内重复扣料");
            });
            helper.runAfterDelay(21, () -> {
                helper.assertTrue(fluids.getTotalAmount() == 375 && !pot.isIgnited(), "末批燃料未按比例消耗并熄火");
                fluids.setFluids(List.of(new FluidStack(fuel, 1000)));
                helper.assertTrue(!NozzleExhaustUtil.hasAnyPropellant(pot), "缺氧时误启动喷管");
                fluids.setFluids(List.of(new FluidStack(fuel, 1000), new FluidStack(oxygen, 1000)));
                helper.assertTrue(NozzleExhaustUtil.hasAnyPropellant(pot), "交换液层顺序后无法识别燃料");
                level.removeBlock(pos, false);
                helper.assertTrue(!NozzleExhaustUtil.hasAnyPropellant(pot), "移除喷管后仍触发混合燃烧");
                helper.succeed();
            });
        });
    }
}
