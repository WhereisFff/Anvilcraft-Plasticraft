package dev.anvilcraft.plasticraft.gametest;

import dev.anvilcraft.plasticraft.AnvilcraftPlasticraft;
import dev.anvilcraft.plasticraft.block.AbstractPlasticEntityBlock;
import dev.anvilcraft.plasticraft.block.CondenserTowerBlock;
import dev.anvilcraft.plasticraft.block.HighHeatFuelCauldronBlock;
import dev.anvilcraft.plasticraft.block.entity.BondedEntityBlockEntity;
import dev.anvilcraft.plasticraft.block.entity.CondenserTowerBlockEntity;
import dev.anvilcraft.plasticraft.entity.HardenedResinCauldronEntity;
import dev.anvilcraft.plasticraft.entity.MoldedPlasticAnvilAbilities;
import dev.anvilcraft.plasticraft.entity.PlasticEntityOrientation;
import dev.anvilcraft.plasticraft.entity.UniversalPlasticEntity;
import dev.anvilcraft.plasticraft.init.block.PlasticraftBlockEntities;
import dev.anvilcraft.plasticraft.init.block.PlasticraftBlocks;
import dev.anvilcraft.plasticraft.init.block.PlasticraftFluids;
import dev.anvilcraft.plasticraft.init.entity.PlasticraftEntities;
import dev.anvilcraft.plasticraft.init.item.PlasticraftItems;
import dev.anvilcraft.plasticraft.item.PlasticMeltColor;
import dev.anvilcraft.plasticraft.molding.type.MoldingProductTypes;
import dev.anvilcraft.plasticraft.recipe.CondenserGas;
import dev.anvilcraft.plasticraft.recipe.CondenserTowerProcess;
import dev.anvilcraft.plasticraft.recipe.EnhancedPlasmaJets;
import dev.anvilcraft.plasticraft.recipe.EscapingVaporEffects;
import dev.anvilcraft.plasticraft.recipe.GasEnvironment;
import dev.anvilcraft.plasticraft.vapor.IVaporConsumer;
import dev.anvilcraft.plasticraft.vapor.LargeCauldronVaporHost;
import dev.anvilcraft.plasticraft.vapor.VaporAction;
import dev.anvilcraft.plasticraft.vapor.VaporCapabilities;
import dev.anvilcraft.plasticraft.vapor.VaporStack;
import dev.anvilcraft.plasticraft.vapor.VaporizationContext;
import dev.anvilcraft.plasticraft.vapor.VaporizationOffer;
import dev.dubhe.anvilcraft.AnvilCraft;
import dev.dubhe.anvilcraft.api.event.AnvilEvent;
import dev.dubhe.anvilcraft.api.fluid.LargeCauldronFluidHandler;
import dev.dubhe.anvilcraft.block.LargeCauldronBlock;
import dev.dubhe.anvilcraft.block.Layered4LevelCauldronBlock;
import dev.dubhe.anvilcraft.block.entity.FishTankBlockEntity;
import dev.dubhe.anvilcraft.block.entity.LargeCauldronBlockEntity;
import dev.dubhe.anvilcraft.block.entity.PlasmaJetsBlockEntity;
import dev.dubhe.anvilcraft.block.fluid.PipeBlock;
import dev.dubhe.anvilcraft.block.HeaterBlock;
import dev.dubhe.anvilcraft.block.PlasmaJetsBlock;
import dev.dubhe.anvilcraft.block.state.Cube3x3PartHalf;
import dev.dubhe.anvilcraft.block.CorruptedBeaconBlock;
import dev.dubhe.anvilcraft.event.giantanvil.GiantAnvilLandingEventListener;
import dev.dubhe.anvilcraft.init.block.ModBlocks;
import dev.dubhe.anvilcraft.init.block.ModFluidTags;
import dev.dubhe.anvilcraft.init.block.ModFluids;
import dev.dubhe.anvilcraft.init.item.ModItemTags;
import dev.dubhe.anvilcraft.recipe.anvil.outcome.RoyalPreferenceOutcome;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.entity.item.FallingBlockEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.entity.npc.VillagerProfession;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Explosion;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CampfireBlock;
import net.minecraft.world.level.block.LayeredCauldronBlock;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.TrapDoorBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.Half;
import net.minecraft.world.ticks.LevelChunkTicks;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.FluidType;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.testframework.annotation.TestHolder;
import net.neoforged.testframework.gametest.EmptyTemplate;
import net.neoforged.testframework.gametest.ExtendedGameTestHelper;

import java.util.ArrayList;
import java.util.List;

/** 冷凝塔、喷流气化和硬化树脂锅的服务器端回归测试。 */
@EventBusSubscriber(modid = AnvilcraftPlasticraft.MOD_ID + "_tests")
public final class CondenserTowerGameTests {
    private static final int TOWER_CAPACITY = 64 * FluidType.BUCKET_VOLUME;
    private static final IVaporConsumer FULL_SEALED_CONSUMER = new IVaporConsumer() {
        @Override
        public int receiveVapor(VaporStack vapor, VaporAction action, VaporizationContext context) {
            return 0;
        }

        @Override
        public boolean sealsOutlet(VaporizationContext context) {
            return true;
        }
    };

    private CondenserTowerGameTests() {
    }

    @GameTest(timeoutTicks = 20)
    @EmptyTemplate("7x9x7")
    @TestHolder(description = "铁砧锤潜行右击冷凝塔外壁只收回命中的一层")
    static void hammerRemovesOneTowerLayer(ExtendedGameTestHelper helper) {
        var base = helper.absolutePos(new BlockPos(3, 2, 3));
        var lower = placeTower(helper, base);
        var upper = placeTower(helper, base.above(3));
        var player = helper.makeTickingMockServerPlayerInLevel(GameType.SURVIVAL);
        PlasticraftTestData.dismantle(player, upper.getBlockPos().north());
        for (BlockPos pos : BlockPos.betweenClosed(base.offset(-1, 0, -1), base.offset(1, 2, 1))) {
            helper.assertTrue(helper.getLevel().getBlockState(pos.above(3)).isAir(), "拆除冷凝塔后上层残留部件 " + pos.above(3));
            helper.assertTrue(helper.getLevel().getBlockState(pos).is(PlasticraftBlocks.CONDENSER_TOWER.get()), "误拆下层部件 " + pos);
        }
        helper.assertTrue(!lower.isRemoved() && player.getInventory().countItem(PlasticraftBlocks.CONDENSER_TOWER.asItem()) == 1,
            "铁砧锤未完整回收一层冷凝塔");
        helper.succeed();
    }

    @GameTest(timeoutTicks = 20)
    @EmptyTemplate("11x12x11")
    @TestHolder(description = "An open full condenser vents overflow without stopping vaporization")
    static void fullOpenCondenserDoesNotApplyBackpressure(ExtendedGameTestHelper helper) {
        BlockPos base = new BlockPos(5, 2, 5);
        LargeCauldronBlockEntity cauldron = placeLargeCauldron(helper, base);
        cauldron.getFluids().setFluids(List.of(new FluidStack(ModFluids.OIL.get(), 1_000)));
        CondenserTowerBlockEntity tower = placeTower(helper, helper.absolutePos(base).above(3));
        check(tower.collectGas(CondenserGas.GASEOUS_OIL, TOWER_CAPACITY) == TOWER_CAPACITY,
            "failed to fill the condenser's vapor buffer");
        check(tower.collect(new FluidStack(Fluids.WATER, TOWER_CAPACITY)) == TOWER_CAPACITY,
            "failed to block condensation with a full incompatible output tank");
        setJet(helper.getLevel(), cauldron.getBlockPos().below(2));

        CondenserTowerProcess.tickLargeCauldron(
            (ServerLevel) helper.getLevel(),
            cauldron
        );
        check(cauldron.getTopFluid().getAmount() == 995,
            "a full open condenser incorrectly stopped crude-oil vaporization");
        check(tower.getGasAmount() == 0 && GasEnvironment.OIL.contains(helper.getLevel(), tower.getBlockPos().above(2)),
            "塔顶开放后余气未从出口排出");

        CondenserTowerProcess.tickLargeCauldron(
            (ServerLevel) helper.getLevel(),
            cauldron
        );
        check(cauldron.getTopFluid().getAmount() == 990,
            "a full open condenser incorrectly stopped crude-oil vaporization");
        check(tower.getGasAmount() == 0 && GasEnvironment.OIL.contains(helper.getLevel(), tower.getBlockPos().above(2)),
            "塔顶开放后余气未从出口排出");
        helper.succeed();
    }

    @GameTest(timeoutTicks = 20)
    @EmptyTemplate("11x12x11")
    @TestHolder(description = "A full sealed consumer applies backpressure before liquid is consumed")
    static void fullSealedConsumerAppliesBackpressure(ExtendedGameTestHelper helper) {
        BlockPos base = new BlockPos(5, 2, 5);
        LargeCauldronBlockEntity cauldron = placeLargeCauldron(helper, base);
        cauldron.getFluids().setFluids(List.of(new FluidStack(ModFluids.OIL.get(), 1_000)));
        helper.getLevel().setBlock(cauldron.getBlockPos().above(2), Blocks.BARRIER.defaultBlockState(), Block.UPDATE_ALL);
        setJet(helper.getLevel(), cauldron.getBlockPos().below(2));

        CondenserTowerProcess.tickLargeCauldron(
            (ServerLevel) helper.getLevel(),
            cauldron
        );
        check(cauldron.getTopFluid().getAmount() == 1_000,
            "a full sealed consumer allowed crude oil to be consumed");
        helper.succeed();
    }

    @GameTest(timeoutTicks = 20)
    @EmptyTemplate("11x12x11")
    @TestHolder(description = "Nine full blocks above a large cauldron apply physical vapor backpressure")
    static void fullyBlockedOutletAppliesBackpressure(ExtendedGameTestHelper helper) {
        BlockPos base = new BlockPos(5, 2, 5);
        LargeCauldronBlockEntity cauldron = placeLargeCauldron(helper, base);
        cauldron.getFluids().setFluids(List.of(new FluidStack(ModFluids.OIL.get(), 1_000)));
        BlockPos outlet = cauldron.getBlockPos().above(2);
        for (int x = -1; x <= 1; x++) {
            for (int z = -1; z <= 1; z++) {
                helper.getLevel().setBlock(outlet.offset(x, 0, z), Blocks.STONE.defaultBlockState(), Block.UPDATE_ALL);
            }
        }
        setJet(helper.getLevel(), cauldron.getBlockPos().below(2));

        CondenserTowerProcess.tickLargeCauldron((ServerLevel) helper.getLevel(), cauldron);
        check(cauldron.getTopFluid().getAmount() == 1_000,
            "a physically sealed outlet consumed crude oil");
        helper.succeed();
    }

    @GameTest(timeoutTicks = 20)
    @EmptyTemplate("11x16x11")
    @TestHolder(description = "A capped condenser applies backpressure only when its gas and output storages are full")
    static void cappedTowerRequiresBothStoragesForBackpressure(ExtendedGameTestHelper helper) {
        BlockPos base = new BlockPos(5, 2, 5);
        LargeCauldronBlockEntity cauldron = placeLargeCauldron(helper, base);
        cauldron.getFluids().setFluids(List.of(new FluidStack(ModFluids.OIL.get(), 1_000)));
        CondenserTowerBlockEntity tower = placeTower(helper, helper.absolutePos(base).above(3));
        check(tower.collect(new FluidStack(Fluids.WATER, TOWER_CAPACITY)) == TOWER_CAPACITY,
            "failed to fill the capped tower's output storage");
        helper.getLevel().setBlock(tower.getBlockPos().above(2), Blocks.STONE.defaultBlockState(), Block.UPDATE_ALL);
        BlockPos jetPos = cauldron.getBlockPos().below(2);
        setJet(helper.getLevel(), jetPos);

        CondenserTowerProcess.tickLargeCauldron((ServerLevel) helper.getLevel(), cauldron);
        check(cauldron.getTopFluid().getAmount() == 995,
            "a full output storage applied backpressure before the gas storage was full");
        check(tower.getGasAmount() == 5,
            "the capped tower did not buffer vapor after its output storage became full");
        check(helper.getLevel().getBlockState(jetPos).is(ModBlocks.PLASMA_JETS),
            "a full output storage extinguished the jet before the gas storage was full");

        check(tower.collectGas(CondenserGas.GASEOUS_OIL, TOWER_CAPACITY) == TOWER_CAPACITY - 5,
            "failed to fill the capped tower's remaining gas storage");
        CondenserTowerProcess.tickLargeCauldron((ServerLevel) helper.getLevel(), cauldron);
        check(cauldron.getTopFluid().getAmount() == 995,
            "a capped tower with both storages full allowed further vaporization");
        check(helper.getLevel().getBlockState(jetPos).isAir(),
            "backpressure did not extinguish the active plasma jet");
        helper.succeed();
    }

    @GameTest(timeoutTicks = 20)
    @EmptyTemplate("11x20x11")
    @TestHolder(description = "封顶塔中层气满且余量放不下一批时停止气化，腾出整批空间后再恢复")
    static void cappedTowerRequiresCompleteBatch(ExtendedGameTestHelper helper) {
        BlockPos base = new BlockPos(5, 2, 5);
        var level = helper.getLevel();
        var pot = placeLargeCauldron(helper, base);
        pot.getFluids().setFluids(List.of(new FluidStack(ModFluids.OIL.get(), 1000)));
        BlockPos towerBase = helper.absolutePos(base).above(3);
        var first = placeTower(helper, towerBase);
        var middle = placeTower(helper, towerBase.above(3));
        var top = placeTower(helper, towerBase.above(6));
        level.setBlockAndUpdate(top.getBlockPos().above(2), Blocks.STONE.defaultBlockState());
        helper.assertTrue(middle.collectGas(CondenserGas.GASEOUS_OIL, TOWER_CAPACITY) == TOWER_CAPACITY
            && middle.collect(new FluidStack(PlasticraftFluids.PLASTIC_OIL.get(), TOWER_CAPACITY - 10)) == TOWER_CAPACITY - 10,
            "未能装入整罐油气并预留 10 mB 液体空间");
        BlockPos jet = pot.getBlockPos().below(2);
        setJet(level, jet);
        EnhancedPlasmaJets.setEnhanced((PlasmaJetsBlockEntity) level.getBlockEntity(jet), true);
        var context = new VaporizationContext(level, new LargeCauldronVaporHost(pot));
        var gas = new VaporStack(CondenserGas.GASEOUS_OIL, 50);
        helper.assertTrue(CondenserTowerProcess.receiveVapor(first, gas, VaporAction.SIMULATE, context) == 0,
            "背压状态下模拟仍接受油气");
        CondenserTowerProcess.tickLargeCauldron(level, pot);
        helper.assertTrue(pot.getTopFluid().getAmount() == 1000 && level.getBlockState(jet).isAir(),
            "封顶塔剩余容量不足一批时仍消耗原油或未熄灭喷流");
        var handler = middle.getFluidHandler();
        helper.assertTrue(handler.drain(20, IFluidHandler.FluidAction.EXECUTE).getAmount() == 20, "无法腾出一整批空间");
        setJet(level, jet);
        EnhancedPlasmaJets.setEnhanced((PlasmaJetsBlockEntity) level.getBlockEntity(jet), true);
        CondenserTowerProcess.tickLargeCauldron(level, pot);
        helper.assertTrue(middle.getStoredFluid().getAmount() == TOWER_CAPACITY && pot.getTopFluid().getAmount() == 950
            && level.getBlockState(jet).is(ModBlocks.PLASMA_JETS), "腾出整批空间后未恢复冷凝和气化");
        helper.succeed();
    }

    @GameTest(timeoutTicks = 20)
    @EmptyTemplate("11x15x11")
    @TestHolder(description = "喷流同时生成气体和液体时，液体副产物留在锅内")
    static void plasmaRetainsLiquidByproduct(ExtendedGameTestHelper helper) {
        BlockPos base = new BlockPos(5, 2, 5);
        var pot = placeLargeCauldron(helper, base);
        var tower = placeTower(helper, helper.absolutePos(base).above(3));
        helper.getLevel().setBlockAndUpdate(tower.getBlockPos().above(2), Blocks.STONE.defaultBlockState());
        pot.getFluids().setFluids(List.of(new FluidStack(PlasticraftFluids.LIQUID_HIGH_VISCOSITY_RESIN.get(), 50)));
        BlockPos jet = pot.getBlockPos().below(2);
        setJet(helper.getLevel(), jet);
        EnhancedPlasmaJets.setEnhanced((PlasmaJetsBlockEntity) helper.getLevel().getBlockEntity(jet), true);
        CondenserTowerProcess.tickLargeCauldron(helper.getLevel(), pot);
        helper.assertTrue(FluidStack.matches(pot.getTopFluid(), new FluidStack(PlasticraftFluids.PLASTIC_OIL.get(), 40))
            && FluidStack.matches(tower.getStoredFluid(), new FluidStack(PlasticraftFluids.HIGH_HEAT_FUEL.get(), 10)),
            "喷流没有同时交付液体副产物和可冷凝气体");

        var resin = new FluidStack(PlasticraftFluids.LIQUID_HIGH_VISCOSITY_RESIN.get(), 50);
        var full = new FluidStack(PlasticraftFluids.PLASTIC_OIL.get(), LargeCauldronFluidHandler.tankCapacity());
        pot.getFluids().setFluids(List.of(full, resin));
        CondenserTowerProcess.tickLargeCauldron(helper.getLevel(), pot);
        helper.assertTrue(FluidStack.matches(pot.getTopFluid(), resin) && tower.getStoredFluid().getAmount() == 10
            && tower.getGasAmount() == 0, "液体副产物放不下时仍消耗原料或交付气体");

        helper.getLevel().removeBlock(jet, false);
        helper.runAfterDelay(1, () -> {
            pot.getFluids().setFluids(List.of(resin));
            setJet(helper.getLevel(), jet);
            CondenserTowerProcess.tickLargeCauldron(helper.getLevel(), pot);
            var layers = pot.getFluids().copyFluids();
            helper.assertTrue(FluidStack.matches(pot.getTopFluid(), resin.copyWithAmount(45))
                && FluidStack.matches(layers.getFirst(), new FluidStack(PlasticraftFluids.PLASTIC_OIL.get(), 4))
                && tower.getGasAmount() == 1, "普通喷流联产比例错误或副产物遮住了剩余原料");
            for (int step = 1; step < 10; step++) {
                CondenserTowerProcess.tickLargeCauldron(helper.getLevel(), pot);
            }
            helper.assertTrue(pot.getFluids().getLayerCount() == 1 && FluidStack.matches(pot.getTopFluid(), full.copyWithAmount(40))
                && tower.getStoredFluid().getAmount() == 20, "普通喷流未能连续处理整份原料");
            helper.succeed();
        });
    }

    @GameTest(timeoutTicks = 20)
    @EmptyTemplate("11x15x11")
    @TestHolder(description = "强化喷流按液体副产物空间缩减完整批数，不足量的气化请求不扣原料")
    static void vaporizationShrinksToFitLiquidSpace(ExtendedGameTestHelper helper) {
        var base = new BlockPos(5, 2, 5);
        var pot = placeLargeCauldron(helper, base);
        var tower = placeTower(helper, helper.absolutePos(base).above(3));
        helper.getLevel().setBlockAndUpdate(tower.getBlockPos().above(2), Blocks.STONE.defaultBlockState());
        var full = new FluidStack(PlasticraftFluids.PLASTIC_OIL.get(), LargeCauldronFluidHandler.tankCapacity());
        var resin = new FluidStack(PlasticraftFluids.LIQUID_HIGH_VISCOSITY_RESIN.get(), 50);
        pot.getFluids().setFluids(List.of(full.copyWithAmount(full.getAmount() - 4), resin));
        var host = new LargeCauldronVaporHost(pot);
        var excess = new VaporizationOffer(resin.copyWithAmount(60), new VaporStack(CondenserGas.GASEOUS_OIL, 12));
        helper.assertTrue(!host.vaporize(excess, IFluidHandler.FluidAction.EXECUTE)
            && FluidStack.matches(pot.getTopFluid(), resin), "不足整份气化原料时发生部分扣液");
        BlockPos jet = pot.getBlockPos().below(2);
        setJet(helper.getLevel(), jet);
        EnhancedPlasmaJets.setEnhanced((PlasmaJetsBlockEntity) helper.getLevel().getBlockEntity(jet), true);
        CondenserTowerProcess.tickLargeCauldron(helper.getLevel(), pot);
        helper.assertTrue(FluidStack.matches(pot.getTopFluid(), resin.copyWithAmount(45))
            && FluidStack.matches(pot.getFluids().getFluidInTank(0), full)
            && tower.getGasAmount() == 1, "强化喷流未按剩余 4 mB 空间缩减到一个完整批次");
        helper.succeed();
    }

    @GameTest(timeoutTicks = 20)
    @EmptyTemplate("11x16x11")
    @TestHolder(description = "多条强化喷流的余气从塔顶排出，首层分开储存两种冷凝液，原油精华在锅内还原")
    static void refinedFluidsVentAboveLastTower(ExtendedGameTestHelper helper) {
        var level = helper.getLevel();
        var base = new BlockPos(5, 2, 5);
        var pot = placeLargeCauldron(helper, base);
        var first = placeTower(helper, helper.absolutePos(base).above(3));
        var second = placeTower(helper, helper.absolutePos(base).above(6));
        var jet = pot.getBlockPos().below(2);
        var fuel = PlasticraftFluids.HIGH_HEAT_FUEL.get();
        var plastic = PlasticraftFluids.PLASTIC_OIL.get();
        pot.getFluids().setFluids(List.of(new FluidStack(fuel, 125)));
        for (BlockPos pos : List.of(jet, jet.east())) {
            setJet(level, pos);
            EnhancedPlasmaJets.setEnhanced((PlasmaJetsBlockEntity) level.getBlockEntity(pos), true);
        }
        CondenserTowerProcess.tickLargeCauldron(level, pot);
        helper.assertTrue(pot.getTopFluid().getAmount() == 25 && first.getStoredFluid().is(fuel)
            && first.getStoredFluid().getAmount() == 50 && second.getStoredFluids().isEmpty(), "强化喷流未按总速率气化或首层冷凝量错误");
        var outlet = second.getBlockPos().above(2);
        helper.assertTrue(first.getGasAmount() == 0 && GasEnvironment.OIL.contains(level, outlet.offset(4, 4, 4))
            && !GasEnvironment.OIL.contains(level, outlet.east(5)), "高热燃料蒸汽未按实际余量在最高塔口形成油汽");
        var context = new VaporizationContext(level, new LargeCauldronVaporHost(pot));
        var vapor = new VaporStack(CondenserGas.GASEOUS_PLASTIC_OIL, 50);
        helper.assertTrue(CondenserTowerProcess.receiveVapor(first, vapor, VaporAction.SIMULATE, context) == 0,
            "切换蒸汽后重复获得首层冷凝额度");
        level.removeBlock(jet, false);
        level.removeBlock(jet.east(), false);
        helper.runAfterDelay(1, () -> {
            pot.getFluids().setFluids(List.of(new FluidStack(plastic, 50)));
            setJet(level, jet);
            EnhancedPlasmaJets.setEnhanced((PlasmaJetsBlockEntity) level.getBlockEntity(jet), true);
            CondenserTowerProcess.tickLargeCauldron(level, pot);
            helper.assertTrue(first.getStoredFluids().size() == 2 && first.getStoredFluids().stream()
                .anyMatch(f -> f.is(plastic) && f.getAmount() == 50) && pot.getFluids().getTotalAmount() == 0,
                "切换塑料油后未保留两种冷凝液");
            first.collectGas(CondenserGas.GASEOUS_HIGH_HEAT_FUEL, 5);
            first.collectGas(CondenserGas.GASEOUS_PLASTIC_OIL, 10);
            var updateTag = first.getUpdateTag(level.registryAccess());
            var restored = new CondenserTowerBlockEntity(PlasticraftBlockEntities.CONDENSER_TOWER.get(),
                first.getBlockPos(), first.getBlockState());
            restored.loadAdditional(updateTag, level.registryAccess());
            helper.assertTrue(restored.getStoredFluids().size() == 2 && restored.getStoredGases().size() == 2
                && restored.getGasAmount() == 15 && restored.collect(new FluidStack(Fluids.WATER, TOWER_CAPACITY)) == TOWER_CAPACITY - 100,
                "多流体同步后气液混合或总容量错误");
            var output = first.getOutputHandler();
            var request = new FluidStack(plastic, 50);
            helper.assertTrue(FluidStack.matches(output.drain(request, IFluidHandler.FluidAction.EXECUTE), request)
                && first.getStoredFluids().size() == 1 && first.getStoredFluid().is(fuel), "按流体抽取塑料油时误排高热燃料");
            pot.getFluids().setFluids(List.of(new FluidStack(PlasticraftFluids.CRUDE_OIL_ACID.get(), 37)));
            CondenserTowerProcess.tickLargeCauldron(level, pot);
            helper.assertTrue(FluidStack.matches(pot.getTopFluid(), new FluidStack(ModFluids.OIL.get(), 37)),
                "原油精华未直接还原为等量原油，或在同一刻被再次气化");
            helper.succeed();
        });
    }

    @GameTest(timeoutTicks = 20)
    @EmptyTemplate("11x20x11")
    @TestHolder(description = "多条强化喷流的原油按三层额度分离，全部余气从塔顶排出")
    static void excessOilEscapesAfterFractionation(ExtendedGameTestHelper helper) {
        var level = helper.getLevel();
        var base = new BlockPos(5, 2, 5);
        var pot = placeLargeCauldron(helper, base);
        var inlet = helper.absolutePos(base).above(3);
        var first = placeTower(helper, inlet);
        var second = placeTower(helper, inlet.above(3));
        var third = placeTower(helper, inlet.above(6));
        var jet = pot.getBlockPos().below(2);
        for (BlockPos pos : List.of(jet, jet.east(), jet.west())) {
            setJet(level, pos);
            EnhancedPlasmaJets.setEnhanced((PlasmaJetsBlockEntity) level.getBlockEntity(pos), true);
        }
        pot.getFluids().setFluids(List.of(new FluidStack(ModFluids.OIL.get(), 1000)));
        CondenserTowerProcess.tickLargeCauldron(level, pot);
        helper.assertTrue(pot.getTopFluid().getAmount() == 850 && CondenserTowerProcess.countJetsBelow(level, pot.getBlockPos()) == 3,
            "三条强化喷流未按总量气化原油");
        helper.assertTrue(first.getStoredFluid().getAmount() == 10 && second.getStoredFluid().getAmount() == 30
            && third.getStoredFluid().getAmount() == 10, "三层油气分馏比例错误");
        helper.assertTrue(GasEnvironment.OIL.contains(level, third.getBlockPos().above(2).east(5))
            && !GasEnvironment.OIL.contains(level, third.getBlockPos().above(2).east(6)), "分馏后 100 mB 余气的范围错误");
        level.setBlockAndUpdate(third.getBlockPos().above(2), Blocks.STONE.defaultBlockState());
        CondenserTowerProcess.tickLargeCauldron(level, pot);
        helper.assertTrue(pot.getTopFluid().getAmount() == 700 && first.getGasAmount() == 30
            && second.getGasAmount() == 90 && third.getGasAmount() == 30, "本刻冷凝额度耗尽后，封顶塔未按分馏比例缓存全部余气");
        helper.succeed();
    }

    @GameTest(timeoutTicks = 20)
    @EmptyTemplate("11x12x11")
    @TestHolder(description = "单层塔按实际余量形成油汽，普通喷流能回收少量塑料油")
    static void ventedOilUsesRemainingRate(ExtendedGameTestHelper helper) {
        var level = helper.getLevel();
        var base = new BlockPos(5, 2, 5);
        var pot = placeLargeCauldron(helper, base);
        var tower = placeTower(helper, helper.absolutePos(base).above(3));
        var jet = pot.getBlockPos().below(2);
        setJet(level, jet);
        EnhancedPlasmaJets.setEnhanced((PlasmaJetsBlockEntity) level.getBlockEntity(jet), true);
        pot.getFluids().setFluids(List.of(new FluidStack(ModFluids.OIL.get(), 1000)));
        CondenserTowerProcess.tickLargeCauldron(level, pot);
        helper.assertTrue(pot.getTopFluid().getAmount() == 950 && tower.getStoredFluid().getAmount() == 10
            && tower.getGasAmount() == 0 && GasEnvironment.OIL.contains(level, tower.getBlockPos().above(2).east(4)),
            "单层分馏后未排出 40 mB 油汽");
        level.removeBlock(jet, false);
        helper.runAfterDelay(1, () -> {
            setJet(level, jet);
            var plastic = PlasticraftFluids.PLASTIC_OIL.get();
            pot.getFluids().setFluids(List.of(new FluidStack(plastic, 7)));
            CondenserTowerProcess.tickLargeCauldron(level, pot);
            helper.assertTrue(pot.getTopFluid().getAmount() == 2 && tower.getStoredFluids().stream()
                .anyMatch(f -> f.is(plastic) && f.getAmount() == 5), "普通喷流的 5 mB 塑料油未在首层回收");
            helper.succeed();
        });
    }

    @GameTest(timeoutTicks = 20)
    @EmptyTemplate("11x12x11")
    @TestHolder(description = "首层已有两种蒸汽缓存时，气化前后的冷凝合计每刻只处理 50 mB")
    static void firstLayerSharesCondensationRate(ExtendedGameTestHelper helper) {
        var level = helper.getLevel();
        var base = new BlockPos(5, 2, 5);
        var pot = placeLargeCauldron(helper, base);
        var tower = placeTower(helper, helper.absolutePos(base).above(3));
        level.setBlockAndUpdate(tower.getBlockPos().above(2), Blocks.STONE.defaultBlockState());
        tower.collectGas(CondenserGas.GASEOUS_PLASTIC_OIL, 30);
        tower.collectGas(CondenserGas.GASEOUS_HIGH_HEAT_FUEL, 40);
        CondenserTowerProcess.tickLargeCauldron(level, pot);
        helper.assertTrue(tower.getStoredFluids().size() == 2 && tower.getGasAmount() == 20
            && tower.getStoredFluids().stream().mapToInt(FluidStack::getAmount).sum() == 50, "首层不同蒸汽重复冷凝或丢失余量");
        helper.runAfterDelay(1, () -> {
            CondenserTowerProcess.tickLargeCauldron(level, pot);
            helper.assertTrue(tower.getGasAmount() == 0 && tower.getStoredFluids().stream().mapToInt(FluidStack::getAmount).sum() == 70,
                "下一刻未恢复冷凝额度或留有不足一批的气体");
            helper.succeed();
        });
    }

    @GameTest(timeoutTicks = 20)
    @EmptyTemplate("11x11x11")
    @TestHolder(description = "喷流多产物优先合并同类物品，空间不够时保留原料")
    static void plasmaReservesAllItemOutputs(ExtendedGameTestHelper helper) {
        var pot = placeLargeCauldron(helper, new BlockPos(5, 2, 5));
        var input = pot.getInputHandler();
        var output = pot.getOutputHandler();
        helper.assertTrue(input.insertItem(0, new ItemStack(Items.ECHO_SHARD), false).isEmpty(), "未能装入回响碎片");
        for (int slot = 0; slot < output.getSlots(); slot++) {
            var stack = slot == 1 ? new ItemStack(Items.EMERALD, 63) : new ItemStack(Items.STONE, 64);
            helper.assertTrue(output.insertItem(slot, stack, false).isEmpty(), "未能准备满输出槽");
        }
        setJet(helper.getLevel(), pot.getBlockPos().below(2));
        CondenserTowerProcess.tickLargeCauldron(helper.getLevel(), pot);
        helper.assertTrue(input.getStackInSlot(0).is(Items.ECHO_SHARD) && outputCount(pot, Items.EMERALD) == 63,
            "只能放下一种产物时消耗了原料或部分入库");
        output.extractItem(0, 64, false);
        CondenserTowerProcess.tickLargeCauldron(helper.getLevel(), pot);
        helper.assertTrue(input.getStackInSlot(0).isEmpty() && outputCount(pot, Items.EMERALD) == 64
            && outputCount(pot, Items.GOLD_NUGGET) == 1, "前槽为空时未合并后槽的绿宝石或丢失金粒");
        helper.succeed();
    }

    @GameTest(timeoutTicks = 20)
    @EmptyTemplate("11x11x11")
    @TestHolder(description = "塑料大锅一次扣完超过一组的喷流原料，物品配方产生的液层覆盖余料")
    static void plasmaConsumesWholeBatch(ExtendedGameTestHelper helper) {
        var cell = new BlockPos(5, 3, 5);
        var pot = MoldedPlasticAnvilGameTests.createCauldronProduct(
            helper, cell, 0, 46, 31, MoldingProductTypes.LARGE_CAULDRON_ID, false, true
        );
        var input = pot.getMoldedItemHandler().inputView();
        var output = pot.getMoldedItemHandler().outputView();
        helper.assertTrue(input.insertItem(0, new ItemStack(Items.AMETHYST_SHARD, 81), false).isEmpty(), "未能装入大批量原料");
        pot.getMoldedFluidHandler().setFluids(List.of(new FluidStack(Fluids.WATER, 100)));
        setJet(helper.getLevel(), helper.absolutePos(cell).below());
        CondenserTowerProcess.tickPlasticCauldron(helper.getLevel(), pot);
        helper.assertTrue(input.getStackInSlot(0).getCount() == 1 && output.getStackInSlot(0).is(Items.DIAMOND),
            "大锅未一次扣除 80 个紫水晶碎片并产出钻石，输入剩余 " + input.getStackInSlot(0));
        var layers = pot.getMoldedFluidHandler().copyFluids();
        helper.assertTrue(layers.size() == 2 && FluidStack.matches(layers.getFirst(), new FluidStack(Fluids.WATER, 50))
            && FluidStack.matches(layers.getLast(), new FluidStack(Fluids.LAVA, 50)), "物品联产后液体数量或层序错误 " + layers);
        helper.succeed();
    }

    @GameTest(timeoutTicks = 20)
    @EmptyTemplate("11x20x11")
    @TestHolder(description = "A full middle layer in an open condenser lets vapor continue to higher layers")
    static void openFullMiddleTowerPassesVaporUpward(ExtendedGameTestHelper helper) {
        BlockPos base = new BlockPos(5, 2, 5);
        LargeCauldronBlockEntity cauldron = placeLargeCauldron(helper, base);
        cauldron.getFluids().setFluids(List.of(new FluidStack(ModFluids.OIL.get(), 1_000)));
        BlockPos firstBase = helper.absolutePos(base).above(3);
        CondenserTowerBlockEntity first = placeTower(helper, firstBase);
        CondenserTowerBlockEntity second = placeTower(helper, firstBase.above(3));
        CondenserTowerBlockEntity third = placeTower(helper, firstBase.above(6));
        check(second.collectGas(CondenserGas.GASEOUS_OIL, TOWER_CAPACITY) == TOWER_CAPACITY,
            "failed to fill the middle tower's gas storage");
        check(second.collect(new FluidStack(
                PlasticraftFluids.PLASTIC_OIL.get(),
                TOWER_CAPACITY
            )) == TOWER_CAPACITY,
            "failed to fill the middle tower's output storage");

        BlockPos jetPos = cauldron.getBlockPos().below(2);
        setJet(helper.getLevel(), jetPos);
        check(helper.getLevel().getBlockEntity(jetPos) instanceof PlasmaJetsBlockEntity,
            "plasma jet block entity was not created");
        EnhancedPlasmaJets.setEnhanced((PlasmaJetsBlockEntity) helper.getLevel().getBlockEntity(jetPos), true);

        CondenserTowerProcess.tickLargeCauldron((ServerLevel) helper.getLevel(), cauldron);
        check(cauldron.getTopFluid().getAmount() == 950,
            "a full middle tower stopped open-stack vaporization");
        check(first.getStoredFluid().is(PlasticraftFluids.HIGH_HEAT_FUEL.get())
                && first.getStoredFluid().getAmount() == 10,
            "the first tower did not condense its 10 mB share");
        check(second.getGasAmount() == 0 && second.getStoredFluid().getAmount() == TOWER_CAPACITY,
            "开口塔中层未排空余气或丢失已有冷凝液");
        check(third.getStoredFluid().is(PlasticraftFluids.CRUDE_OIL_ACID.get())
                && third.getStoredFluid().getAmount() == 10,
            "vapor did not bypass the full middle tower and reach the third layer");
        helper.succeed();
    }

    @SubscribeEvent
    static void registerTestCapabilities(RegisterCapabilitiesEvent event) {
        event.registerBlock(
            VaporCapabilities.VAPOR_CONSUMER,
            (level, pos, state, blockEntity, side) -> side == null || side == Direction.DOWN
                ? FULL_SEALED_CONSUMER
                : null,
            Blocks.BARRIER
        );
    }

    @GameTest(timeoutTicks = 20)
    @EmptyTemplate("11x26x11")
    @TestHolder(description = """
        Condenser towers expose four output faces, store 64 buckets, \
        and stop at four productive layers""")
    static void condenserTowerLayersAndOutputs(ExtendedGameTestHelper helper) {
        BlockPos cauldronBase = new BlockPos(5, 1, 5);
        LargeCauldronBlockEntity cauldron = placeLargeCauldron(helper, cauldronBase);
        BlockPos cauldronMain = helper.absolutePos(cauldronBase).above();

        List<CondenserTowerBlockEntity> placed = new ArrayList<>();
        BlockPos towerBase = helper.absolutePos(cauldronBase).above(3);
        for (int i = 0; i < 6; i++) {
            placed.add(placeTower(helper, towerBase.above(i * 3)));
        }

        List<CondenserTowerBlockEntity> productive = CondenserTowerProcess.findProductiveTowers(
            helper.getLevel(),
            cauldronMain
        );
        check(productive.size() == 5, "expected five productive tower layers, got " + productive.size());
        BlockState firstTowerState = placed.getFirst().getBlockState();
        BlockState firstTowerWorldState = helper.getLevel().getBlockState(placed.getFirst().getBlockPos());
        BlockState cauldronTopState = helper.getLevel().getBlockState(towerBase.below());
        check(firstTowerWorldState.getValue(CondenserTowerBlock.SEALED),
            "the tower directly above the large cauldron was not sealed; aligned="
                + CondenserTowerBlock.isAlignedWithLargeCauldron(helper.getLevel(), towerBase)
                + ", entity=" + firstTowerState
                + ", world=" + firstTowerWorldState
                + ", below=" + cauldronTopState);
        check(!helper.getLevel().getBlockState(placed.get(1).getBlockPos()).getValue(CondenserTowerBlock.SEALED),
            "a stacked tower was incorrectly marked as a cauldron seal");

        CondenserTowerBlockEntity first = placed.getFirst();
        var vaporConsumer = helper.getLevel().getCapability(
            VaporCapabilities.VAPOR_CONSUMER,
            towerBase,
            Direction.DOWN
        );
        check(vaporConsumer != null, "tower bottom center did not expose vapor capability");
        check(vaporConsumer.receiveVapor(
                new VaporStack(ResourceLocation.fromNamespaceAndPath("test", "custom_vapor"), 250),
                VaporAction.SIMULATE,
                new VaporizationContext((ServerLevel) helper.getLevel(), new LargeCauldronVaporHost(cauldron))
            ) == 250,
            "封顶塔未接受全部自定义蒸汽");
        check(first.getGasAmount() == 0, "simulating vapor input changed the tower gas buffer");
        check(first.getFluidHandler().getTankCapacity(0) == TOWER_CAPACITY,
            "tower tank capacity is not 64 buckets");
        check(first.collect(new FluidStack(Fluids.WATER, 1_000)) == 1_000,
            "tower tank did not accept its internal collection API");

        BlockPos bottomNorth = towerBase.offset(0, 0, -1);
        BlockState bottomNorthState = helper.getLevel().getBlockState(bottomNorth);
        check(CondenserTowerBlockEntity.getMain(helper.getLevel(), bottomNorth, bottomNorthState) == first,
            "a non-center tower part did not resolve the main storage block entity");
        IFluidHandler outward = CondenserTowerBlockEntity.capability(
            helper.getLevel(), bottomNorth, bottomNorthState, null, Direction.NORTH
        );
        IFluidHandler inward = CondenserTowerBlockEntity.capability(
            helper.getLevel(), bottomNorth, bottomNorthState, null, Direction.SOUTH
        );
        BlockPos oldTopNorth = towerBase.offset(0, 2, -1);
        BlockState oldTopNorthState = helper.getLevel().getBlockState(oldTopNorth);
        IFluidHandler oldTop = CondenserTowerBlockEntity.capability(
            helper.getLevel(), oldTopNorth, oldTopNorthState, null, Direction.NORTH
        );
        check(outward != null, "bottom north interface did not expose an outward fluid handler");
        check(inward == null, "bottom north interface exposed an inward fluid handler");
        check(oldTop == null, "old top north interface still exposed a fluid handler");
        check(outward.fill(
                new FluidStack(Fluids.WATER, 1),
                IFluidHandler.FluidAction.EXECUTE
            ) == 0,
            "tower output interface accepted fluid input");
        check(outward.drain(250, IFluidHandler.FluidAction.EXECUTE).getAmount() == 250,
            "tower output interface could not drain stored fluid");
        var updateTag = first.getUpdateTag(helper.getLevel().registryAccess());
        CondenserTowerBlockEntity restored = new CondenserTowerBlockEntity(
            PlasticraftBlockEntities.CONDENSER_TOWER.get(),
            first.getBlockPos(),
            first.getBlockState()
        );
        restored.loadAdditional(updateTag, helper.getLevel().registryAccess());
        check(restored.getStoredFluid().is(Fluids.WATER)
                && restored.getStoredFluid().getAmount() == 750,
            "tower client update tag did not preserve the displayed storage amount");

        check(helper.getLevel().getRecipeManager()
                .byKey(AnvilcraftPlasticraft.of("condenser/gaseous_water_to_water")).isPresent(),
            "condenser collection recipe was not loaded");
        check(helper.getLevel().getRecipeManager()
                .byKey(AnvilcraftPlasticraft.of("condenser/gaseous_experience_to_experience_fluid")).isPresent(),
            "gaseous-experience condensation recipe was not loaded");

        setJet(helper.getLevel(), cauldronMain.below(2));
        check(first.collectGas(CondenserGas.GASEOUS_WATER, 250) == 250,
            "tower did not accept gaseous water");
        check(first.getFluidHandler().fill(
                new FluidStack(Fluids.WATER, 250),
                IFluidHandler.FluidAction.SIMULATE
            ) == 250,
            "tower tank could not simulate adding water before condensation");
        CondenserTowerProcess.tickLargeCauldron(
            (ServerLevel) helper.getLevel(),
            (LargeCauldronBlockEntity) helper.getLevel().getBlockEntity(cauldronMain)
        );
        check(first.getGasAmount() == 200 && first.getStoredFluid().getAmount() == 800,
            "首层每刻只能从缓存中冷凝 50 mB 水");
        helper.succeed();
    }

    @GameTest(timeoutTicks = 20)
    @EmptyTemplate("11x12x11")
    @TestHolder(description = "只有在经验气体内升到或跨过目标等级才完成挑战，直接升级和经验点换级都有效")
    static void levelUpInExperienceVapor(ExtendedGameTestHelper helper) {
        var level = helper.getLevel();
        var pot = placeLargeCauldron(helper, new BlockPos(5, 2, 5));
        var context = new VaporizationContext(level, new LargeCauldronVaporHost(pot));
        release(context, CondenserGas.GASEOUS_EXPERIENCE, 5);
        var player = helper.makeTickingMockServerPlayerInLevel(GameType.SURVIVAL);
        var inside = Vec3.atCenterOf(context.outletPos());
        player.setPos(inside.add(3, 0, 0));
        player.setExperienceLevels(2026);
        player.giveExperienceLevels(1);
        player.setPos(inside);
        player.giveExperienceLevels(1);
        check(!PlasticraftAdvancementGameTests.done(player, "experience_vapor"), "在范围外升到目标等级后进入气体误获挑战");
        player.setExperienceLevels(2026);
        player.giveExperiencePoints(1);
        check(!PlasticraftAdvancementGameTests.done(player, "experience_vapor"), "尚未升级就获得了挑战");
        player.giveExperiencePoints(player.getXpNeededForNextLevel());
        check(PlasticraftAdvancementGameTests.done(player, "experience_vapor"), "在经验气体内通过经验点升级未完成挑战");

        var other = helper.makeTickingMockServerPlayerInLevel(GameType.SURVIVAL);
        other.setPos(inside.add(1, 0, 0));
        other.setExperienceLevels(2026);
        other.giveExperienceLevels(2);
        check(PlasticraftAdvancementGameTests.done(other, "experience_vapor"), "一次跨过目标等级未完成挑战");
        helper.succeed();
    }

    @GameTest(timeoutTicks = 20)
    @EmptyTemplate("13x14x13")
    @TestHolder(description = "经验雾仅在允许无限经验液时增幅经验点和等级，同类范围合并且不改变扣除量")
    static void experienceAmplifiesGains(ExtendedGameTestHelper helper) {
        var level = helper.getLevel();
        var pot = placeLargeCauldron(helper, new BlockPos(4, 2, 6));
        var context = new VaporizationContext(level, new LargeCauldronVaporHost(pot));
        var other = placeLargeCauldron(helper, new BlockPos(8, 2, 6));
        var player = addMockPlayer(helper, context.outletPos().east(2));
        var outside = addMockPlayer(helper, context.outletPos().north(3));
        pot.getFluids().setFluids(List.of(new FluidStack(ModFluids.EXP_FLUID.get(), 10)));
        setJet(level, pot.getBlockPos().below(2));
        setJet(level, pot.getBlockPos().below(2).east());
        CondenserTowerProcess.tickLargeCauldron(level, pot);
        check(pot.getTopFluid().isEmpty() && player.totalExperience == 0, "排气时提前结算了玩家的吸收量");
        var overlap = new VaporizationContext(level, new LargeCauldronVaporHost(other));
        release(overlap, CondenserGas.GASEOUS_EXPERIENCE, 10);
        boolean limited = ModFluids.EXP_FLUID.is(ModFluidTags.CANNOT_BE_INFINITE);
        player.getRandom().setSeed(0);
        int smallest = Integer.MAX_VALUE;
        int largest = 0;
        for (int i = 0; i < 32; i++) {
            int before = player.totalExperience;
            player.giveExperiencePoints(4);
            int gain = player.totalExperience - before;
            check(gain >= 4 && gain <= 8, "同类重叠区域的经验增幅超出一至两倍");
            smallest = Math.min(smallest, gain);
            largest = Math.max(largest, gain);
        }
        if (limited) {
            check(smallest == 4 && largest == 4, "禁止无限经验液时经验雾仍增幅了经验点");
        } else {
            check(smallest < largest, "经验增幅没有随机变化");
        }
        int beforeSingles = player.totalExperience;
        for (int i = 0; i < 64; i++) {
            player.giveExperiencePoints(1);
        }
        int total = player.totalExperience;
        int singles = total - beforeSingles;
        check(limited ? singles == 64 : singles > 64 && singles < 128, "单点经验增幅与经验液无限供给规则不符");
        player.giveExperiencePoints(-7);
        outside.giveExperiencePoints(8);
        check(player.totalExperience == total - 7 && outside.totalExperience == 8, "扣除经验或范围外的经验受到了增幅");
        int previous = player.experienceLevel;
        for (int i = 0; i < 8; i++) {
            player.giveExperienceLevels(1);
        }
        int granted = player.experienceLevel - previous;
        check(limited ? granted == 8 : granted > 8 && granted <= 16, "直接获得的等级增幅与经验液无限供给规则不符");
        player.giveExperienceLevels(-granted);
        check(player.experienceLevel == previous, "扣除等级时重复增幅");
        check(level.getEntitiesOfClass(ExperienceOrb.class, new AABB(pot.getBlockPos()).inflate(4)).isEmpty(),
            "蒸发经验液生成了经验球");
        helper.succeed();
    }

    @GameTest(timeoutTicks = 20)
    @EmptyTemplate("13x14x13")
    @TestHolder(description = "玩家每刻吸收 1 mB 经验雾，离开范围保留进度，重叠区域只吸收一次，禁止无限经验液时按原值结算")
    static void playerAbsorbsExperienceVapor(ExtendedGameTestHelper helper) {
        var level = helper.getLevel();
        var pot = placeLargeCauldron(helper, new BlockPos(4, 2, 6));
        var other = placeLargeCauldron(helper, new BlockPos(8, 2, 6));
        var context = new VaporizationContext(level, new LargeCauldronVaporHost(pot));
        release(context, CondenserGas.GASEOUS_EXPERIENCE, 10);
        release(new VaporizationContext(level, new LargeCauldronVaporHost(other)), CondenserGas.GASEOUS_EXPERIENCE, 10);
        var inside = Vec3.atCenterOf(context.outletPos().east(2));
        var player = helper.makeTickingMockServerPlayerInLevel(GameType.SURVIVAL);
        var spectator = helper.makeTickingMockServerPlayerInLevel(GameType.SPECTATOR);
        player.setPos(inside);
        spectator.setPos(inside);
        player.getRandom().setSeed(0);
        int perBucket = AnvilCraft.CONFIG.world.expFluidXpPerBlock;
        EscapingVaporEffects.tickEntity(player);
        int initial = player.totalExperience;
        player.setPos(inside.add(0, 0, 3));
        for (int i = 0; i < FluidType.BUCKET_VOLUME; i++) {
            EscapingVaporEffects.tickEntity(player);
            EscapingVaporEffects.tickEntity(spectator);
        }
        check(player.totalExperience == initial, "离开经验雾后玩家仍在吸收");
        check(spectator.totalExperience == 0, "旁观者吸收了经验雾");
        player.setPos(inside);
        int gains = initial > 0 ? 1 : 0;
        for (int tick = 2; tick <= FluidType.BUCKET_VOLUME; tick++) {
            int before = player.totalExperience;
            EscapingVaporEffects.tickEntity(player);
            int gain = player.totalExperience - before;
            if (gain != 0) {
                check(gain == 1 || gain == 2, "吸收单点经验时增幅超出范围");
                gains++;
            }
            check(gains == tick * perBucket / FluidType.BUCKET_VOLUME, "玩家在第 " + tick + " 刻换算经验的进度错误");
        }
        if (ModFluids.EXP_FLUID.is(ModFluidTags.CANNOT_BE_INFINITE)) {
            check(player.totalExperience == perBucket, "禁止无限经验液时吸收所得仍被增幅");
        } else if (perBucket >= 32) {
            check(player.totalExperience > perBucket && player.totalExperience < 2 * perBucket, "吸收一桶经验雾时未出现单倍和双倍收益");
        }
        helper.succeed();
    }

    @GameTest(timeoutTicks = 20)
    @EmptyTemplate("13x16x13")
    @TestHolder(description = "封顶塔缓存超出冷凝额度的经验气体，开口后只在塔顶按剩余流量形成环境")
    static void experienceCondenserVentsAtTop(ExtendedGameTestHelper helper) {
        var level = helper.getLevel();
        var base = new BlockPos(6, 2, 6);
        var pot = placeLargeCauldron(helper, base);
        var tower = placeTower(helper, helper.absolutePos(base).above(3));
        var outlet = tower.getBlockPos().above(2);
        level.setBlockAndUpdate(outlet, Blocks.STONE.defaultBlockState());
        pot.getFluids().setFluids(List.of(new FluidStack(ModFluids.EXP_FLUID.get(), 100)));
        var jet = pot.getBlockPos().below(2);
        for (var pos : List.of(jet, jet.east())) {
            setJet(level, pos);
            EnhancedPlasmaJets.setEnhanced((PlasmaJetsBlockEntity) level.getBlockEntity(pos), true);
        }
        CondenserTowerProcess.tickLargeCauldron(level, pot);
        check(pot.getTopFluid().isEmpty() && tower.getStoredFluid().getAmount() == 50 && tower.getGasAmount() == 50
            && !GasEnvironment.EXPERIENCE.contains(level, outlet), "封顶塔未处理全部进气、缓存余气或错误形成环境");
        level.removeBlock(outlet, false);
        CondenserTowerProcess.tickLargeCauldron(level, pot);
        check(tower.getGasAmount() == 0 && GasEnvironment.EXPERIENCE.contains(level, outlet.offset(4, 4, 4))
            && !GasEnvironment.EXPERIENCE.contains(level, outlet.east(5))
            && !GasEnvironment.EXPERIENCE.contains(level, pot.getBlockPos()), "塔顶排气中心或立方体范围错误");
        helper.runAfterDelay(2, () -> {
            check(!GasEnvironment.EXPERIENCE.contains(level, outlet), "停止排气后经验环境仍然生效");
            helper.succeed();
        });
    }

    @GameTest(timeoutTicks = 20)
    @EmptyTemplate("11x12x11")
    @TestHolder(description = "职业村民在经验环境内可晋升大师，离开范围后停止获得经验")
    static void experienceTrainsVillagers(ExtendedGameTestHelper helper) {
        var level = helper.getLevel();
        var pot = placeLargeCauldron(helper, new BlockPos(5, 2, 5));
        var context = new VaporizationContext(level, new LargeCauldronVaporHost(pot));
        Villager villager = new Villager(EntityType.VILLAGER, level);
        villager.setVillagerData(villager.getVillagerData().setProfession(VillagerProfession.FARMER)
            .setLevel(4));
        villager.setVillagerXp(249);
        villager.moveTo(Vec3.atCenterOf(context.outletPos().east(2)));
        check(level.addFreshEntity(villager), "未能放置职业村民");
        release(context, CondenserGas.GASEOUS_EXPERIENCE, 5);
        for (int i = 0; i < 256; i++) {
            EscapingVaporEffects.tickEntity(villager);
        }
        check(villager.getVillagerXp() == 249, "范围外的村民获得了经验");
        villager.moveTo(Vec3.atCenterOf(context.outletPos().above()));
        for (int i = 0; i < 255; i++) {
            EscapingVaporEffects.tickEntity(villager);
        }
        check(villager.getVillagerXp() == 249, "村民吸收不足 256 mB 就获得了职业经验");
        EscapingVaporEffects.tickEntity(villager);
        check(villager.getVillagerData().getLevel() == 5 && villager.getVillagerXp() == 250, "职业村民未能晋升大师");
        helper.succeed();
    }

    @GameTest(timeoutTicks = 20)
    @EmptyTemplate("15x12x15")
    @TestHolder(description = "蓝色通用塑料粒砸入石头或深板岩后，半成品仅在经验环境和点亮信标上完成时移")
    static void lapisOreRequiresExperienceAtWip(ExtendedGameTestHelper helper) {
        var level = helper.getLevel();
        var pot = placeLargeCauldron(helper, new BlockPos(7, 2, 7));
        var context = new VaporizationContext(level, new LargeCauldronVaporHost(pot));
        var positions = List.of(context.outletPos().east(2), context.outletPos().west(2));
        var bases = List.of(Blocks.STONE, Blocks.DEEPSLATE);
        var results = List.of(Blocks.LAPIS_ORE, Blocks.DEEPSLATE_LAPIS_ORE);
        var beacon = ModBlocks.CORRUPTED_BEACON.getDefaultState();
        for (int i = 0; i < positions.size(); i++) {
            var pos = positions.get(i);
            level.setBlockAndUpdate(pos.below(), beacon.setValue(CorruptedBeaconBlock.LIT, true));
            level.setBlockAndUpdate(pos, bases.get(i).defaultBlockState());
            var stack = new ItemStack(PlasticraftItems.UNIVERSAL_PLASTIC_GRANULE.get());
            PlasticMeltColor.set(stack, DyeColor.LIGHT_BLUE);
            var item = new ItemEntity(level, pos.getX() + 0.5, pos.getY() + 1, pos.getZ() + 0.5, stack);
            level.addFreshEntity(item);
            impact(level, pos);
            check(level.getBlockState(pos).is(bases.get(i)) && item.isAlive(), "浅蓝色塑料粒触发了青金石矿加工");
            var blue = stack.copy();
            PlasticMeltColor.set(blue, DyeColor.BLUE);
            item.setItem(blue);
            impact(level, pos);
            check(level.getBlockState(pos).is(ModBlocks.WIP_BLOCK) && (!item.isAlive() || item.getItem().isEmpty()),
                "没有经验环境时蓝色塑料粒未能嵌入 " + bases.get(i));
            impact(level, pos);
            check(level.getBlockState(pos).is(ModBlocks.WIP_BLOCK), "范围外的半成品发生了时移");
        }
        release(context, CondenserGas.GASEOUS_EXPERIENCE, 5);
        impact(level, positions.getFirst());
        check(level.getBlockState(positions.getFirst()).is(ModBlocks.WIP_BLOCK), "经验环境未覆盖半成品却完成了时移");
        release(context, CondenserGas.GASEOUS_EXPERIENCE, 5);
        for (int i = 0; i < positions.size(); i++) {
            var pos = positions.get(i);
            level.setBlockAndUpdate(pos.below(), beacon);
            impact(level, pos);
            check(level.getBlockState(pos).is(ModBlocks.WIP_BLOCK), "未点亮的腐化信标完成了时移");
            level.setBlockAndUpdate(pos.below(), beacon.setValue(CorruptedBeaconBlock.LIT, true));
            impact(level, pos);
            check(level.getBlockState(pos).is(results.get(i)), "半成品时移未得到对应的青金石矿 " + bases.get(i));
        }
        helper.succeed();
    }

    private static void impact(ServerLevel level, BlockPos pos) {
        var anvil = new FallingBlockEntity(EntityType.FALLING_BLOCK, level);
        anvil.blockState = Blocks.ANVIL.defaultBlockState();
        anvil.moveTo(Vec3.atBottomCenterOf(pos.above()));
        NeoForge.EVENT_BUS.post(new AnvilEvent.OnLand(level, pos.above(), anvil, 2));
    }

    private static void release(VaporizationContext context, ResourceLocation type, int amount) {
        CondenserTowerProcess.releaseEscapingVapor(context, new VaporStack(type, amount), FluidStack.EMPTY);
    }

    @GameTest(timeoutTicks = 20)
    @EmptyTemplate("15x12x15")
    @TestHolder(description = "重叠环境只按局部最大逸散速度生效，油品再气化也能提高爆炸威力")
    static void fasterVaporWinsAtExplosion(ExtendedGameTestHelper helper) {
        var level = helper.getLevel();
        var water = placeLargeCauldron(helper, new BlockPos(5, 2, 7));
        var oil = placeLargeCauldron(helper, new BlockPos(9, 2, 7));
        var steam = new VaporizationContext(level, new LargeCauldronVaporHost(water));
        var fuel = new VaporizationContext(level, new LargeCauldronVaporHost(oil));
        var overlap = steam.outletPos().east(2);
        release(steam, CondenserGas.GASEOUS_WATER, 12);
        release(fuel, CondenserGas.GASEOUS_PLASTIC_OIL, 4);
        check(!GasEnvironment.OIL.contains(level, fuel.outletPos()), "低于首档的油汽形成了环境");
        release(fuel, CondenserGas.GASEOUS_HIGH_HEAT_FUEL, 6);
        check(GasEnvironment.WATER.contains(level, overlap) && blast(level, overlap) == 2
            && blast(level, fuel.outletPos()) == 4, "较慢油汽覆盖了水汽或油汽范围内爆炸未增强");
        release(fuel, CondenserGas.GASEOUS_OIL, 2);
        check(GasEnvironment.WATER.contains(level, overlap) && blast(level, overlap) == 2, "流量相等时油汽覆盖了水汽");
        release(fuel, CondenserGas.GASEOUS_OIL, 1);
        check(GasEnvironment.OIL.contains(level, overlap) && blast(level, overlap) == 4
            && blast(level, steam.outletPos()) == 2, "同档位流量变化后未按局部排气速度切换环境");
        helper.succeed();
    }

    @GameTest(timeoutTicks = 20)
    @EmptyTemplate("13x12x13")
    @TestHolder(description = "油汽内新点燃的火焰比范围外的火焰更早获得蔓延机会")
    static void oilAcceleratesFire(ExtendedGameTestHelper helper) {
        var level = helper.getLevel();
        var pot = placeLargeCauldron(helper, new BlockPos(6, 2, 6));
        var context = new VaporizationContext(level, new LargeCauldronVaporHost(pot));
        release(context, CondenserGas.GASEOUS_OIL, 10);
        long inside = nextFireTick(level, context.outletPos().east(2));
        long outside = nextFireTick(level, context.outletPos().west(3));
        check(inside > 0 && inside * 5 < outside, "油汽环境内的火焰未加快蔓延");
        helper.succeed();
    }

    private static long nextFireTick(ServerLevel level, BlockPos pos) {
        level.setBlockAndUpdate(pos.below(), Blocks.NETHERRACK.defaultBlockState());
        level.setBlockAndUpdate(pos, Blocks.FIRE.defaultBlockState());
        var ticks = (LevelChunkTicks<Block>) level.getChunkAt(pos).getBlockTicks();
        return ticks.getAll().filter(tick -> tick.type() == Blocks.FIRE && tick.pos().equals(pos))
            .findFirst().orElseThrow().triggerTick() - level.getGameTime();
    }

    private static float blast(ServerLevel level, BlockPos pos) {
        return new Explosion(level, null, pos.getX(), pos.getY(), pos.getZ(), 2, false, Explosion.BlockInteraction.KEEP).radius();
    }

    @GameTest(timeoutTicks = 20)
    @EmptyTemplate("11x12x11")
    @TestHolder(description = "Escaping water vapor extinguishes fire throughout its outlet range")
    static void escapingWaterVaporExtinguishesOutletRange(ExtendedGameTestHelper helper) {
        BlockPos base = new BlockPos(5, 2, 5);
        LargeCauldronBlockEntity cauldron = placeLargeCauldron(helper, base);
        VaporizationContext context = new VaporizationContext((ServerLevel) helper.getLevel(), new LargeCauldronVaporHost(cauldron));
        BlockPos outlet = context.outletPos();
        for (int x = -1; x <= 1; x++) {
            for (int z = -1; z <= 1; z++) {
                if (x == 0 && z == 0) continue;
                helper.getLevel().setBlock(outlet.offset(x, 0, z), Blocks.STONE.defaultBlockState(), Block.UPDATE_ALL);
            }
        }

        BlockPos firePos = outlet.east(3).above(3);
        helper.getLevel().setBlock(firePos.below(), Blocks.NETHERRACK.defaultBlockState(), Block.UPDATE_ALL);
        helper.getLevel().setBlock(firePos, Blocks.FIRE.defaultBlockState(), Block.UPDATE_ALL);
        BlockPos campfirePos = outlet.west(3);
        helper.getLevel().setBlock(campfirePos, Blocks.CAMPFIRE.defaultBlockState(), Block.UPDATE_ALL);
        Player burningPlayer = addMockPlayer(helper, outlet.above(2));
        burningPlayer.setRemainingFireTicks(100);
        CondenserTowerProcess.releaseEscapingVapor(
            context,
            new VaporStack(CondenserGas.GASEOUS_OIL, 10),
            new FluidStack(ModFluids.OIL.get(), 1)
        );
        check(EscapingVaporEffects.igniteOilVapor((ServerLevel) helper.getLevel(), outlet.getCenter()),
            "failed to prepare an ignited gaseous-oil cloud for water-vapor extinguishing");

        CondenserTowerProcess.releaseEscapingVapor(
            context,
            new VaporStack(CondenserGas.GASEOUS_WATER, 20),
            new FluidStack(Fluids.WATER, 1)
        );

        helper.runAfterDelay(1, () -> {
            check(helper.getLevel().getBlockState(firePos).isAir(), "水汽未扑灭边界的火焰");
            check(!helper.getLevel().getBlockState(campfirePos).getValue(CampfireBlock.LIT), "水汽未熄灭营火");
            check(!burningPlayer.isOnFire(), "水汽未给范围内的实体灭火");
            check(!EscapingVaporEffects.isOilVaporIgnited(helper.getLevel(), cauldron.getBlockPos()), "水汽未熄灭燃烧的油汽");
            helper.succeed();
        });
    }

    @GameTest(timeoutTicks = 20)
    @EmptyTemplate("11x12x11")
    @TestHolder(description = "Flint and steel ignites an active gaseous-oil outlet")
    static void flintAndSteelIgnitesGaseousOilOutlet(ExtendedGameTestHelper helper) {
        BlockPos base = new BlockPos(5, 2, 5);
        LargeCauldronBlockEntity cauldron = placeLargeCauldron(helper, base);
        VaporizationContext context = new VaporizationContext((ServerLevel) helper.getLevel(), new LargeCauldronVaporHost(cauldron));
        CondenserTowerProcess.releaseEscapingVapor(
            context,
            new VaporStack(CondenserGas.GASEOUS_OIL, 10),
            new FluidStack(ModFluids.OIL.get(), 1)
        );

        Player player = addMockPlayer(helper, context.outletPos());
        ItemStack flintAndSteel = new ItemStack(Items.FLINT_AND_STEEL);
        player.setItemInHand(InteractionHand.MAIN_HAND, flintAndSteel);
        BlockPos outlet = context.outletPos();
        BlockHitResult hit = new BlockHitResult(outlet.getBottomCenter(), Direction.UP, outlet.below(), false);
        PlayerInteractEvent.RightClickBlock event = new PlayerInteractEvent.RightClickBlock(
            player,
            InteractionHand.MAIN_HAND,
            outlet.below(),
            hit
        );
        NeoForge.EVENT_BUS.post(event);

        check(event.isCanceled(), "gaseous-oil ignition did not consume the right-click interaction");
        check(EscapingVaporEffects.isOilVaporIgnited((ServerLevel) helper.getLevel(), cauldron.getBlockPos()),
            "flint and steel did not ignite the active gaseous-oil outlet");
        check(flintAndSteel.getCount() == 1 && flintAndSteel.getDamageValue() == 1,
            "gaseous-oil ignition damaged or consumed flint and steel incorrectly");
        helper.succeed();
    }

    @GameTest(timeoutTicks = 20)
    @EmptyTemplate("11x12x11")
    @TestHolder(description = "A fire charge ignites an active gaseous-oil outlet and is consumed")
    static void fireChargeIgnitesGaseousOilOutlet(ExtendedGameTestHelper helper) {
        LargeCauldronBlockEntity cauldron = placeLargeCauldron(helper, new BlockPos(5, 2, 5));
        VaporizationContext context = new VaporizationContext((ServerLevel) helper.getLevel(), new LargeCauldronVaporHost(cauldron));
        CondenserTowerProcess.releaseEscapingVapor(
            context,
            new VaporStack(CondenserGas.GASEOUS_OIL, 10),
            new FluidStack(ModFluids.OIL.get(), 1)
        );

        Player player = addMockPlayer(helper, context.outletPos());
        ItemStack fireCharge = new ItemStack(Items.FIRE_CHARGE);
        player.setItemInHand(InteractionHand.MAIN_HAND, fireCharge);
        BlockPos outlet = context.outletPos();
        PlayerInteractEvent.RightClickBlock event = new PlayerInteractEvent.RightClickBlock(
            player,
            InteractionHand.MAIN_HAND,
            outlet.below(),
            new BlockHitResult(outlet.getBottomCenter(), Direction.UP, outlet.below(), false)
        );
        NeoForge.EVENT_BUS.post(event);

        check(event.isCanceled(), "gaseous-oil ignition did not consume the fire-charge interaction");
        check(EscapingVaporEffects.isOilVaporIgnited((ServerLevel) helper.getLevel(), cauldron.getBlockPos()),
            "a fire charge did not ignite the active gaseous-oil outlet");
        check(fireCharge.isEmpty(), "gaseous-oil ignition did not consume one fire charge");
        helper.succeed();
    }

    @GameTest(timeoutTicks = 20)
    @EmptyTemplate("11x12x11")
    @TestHolder(description = "A thrown torch ignites gaseous oil and is consumed")
    static void thrownTorchIgnitesGaseousOilOutlet(ExtendedGameTestHelper helper) {
        LargeCauldronBlockEntity cauldron = placeLargeCauldron(helper, new BlockPos(5, 2, 5));
        VaporizationContext context = new VaporizationContext((ServerLevel) helper.getLevel(), new LargeCauldronVaporHost(cauldron));
        CondenserTowerProcess.releaseEscapingVapor(
            context,
            new VaporStack(CondenserGas.GASEOUS_OIL, 10),
            new FluidStack(ModFluids.OIL.get(), 1)
        );
        Vec3 outlet = context.outletPos().getCenter();
        ItemEntity torch = new ItemEntity(helper.getLevel(), outlet.x, outlet.y, outlet.z, new ItemStack(Items.TORCH));
        torch.setNoGravity(true);
        check(helper.getLevel().addFreshEntity(torch), "failed to add the thrown torch");

        helper.runAfterDelay(1, () -> {
            check(EscapingVaporEffects.isOilVaporIgnited((ServerLevel) helper.getLevel(), cauldron.getBlockPos()),
                "a thrown torch did not ignite the active gaseous-oil outlet");
            check(!torch.isAlive() || torch.getItem().isEmpty(),
                "the torch remained after igniting gaseous oil");
            helper.succeed();
        });
    }

    @GameTest(timeoutTicks = 20)
    @EmptyTemplate("11x12x11")
    @TestHolder(description = "A thrown high-temperature block ignites gaseous oil without being consumed")
    static void thrownHotBlockIgnitesGaseousOilOutlet(ExtendedGameTestHelper helper) {
        LargeCauldronBlockEntity cauldron = placeLargeCauldron(helper, new BlockPos(5, 2, 5));
        VaporizationContext context = new VaporizationContext((ServerLevel) helper.getLevel(), new LargeCauldronVaporHost(cauldron));
        CondenserTowerProcess.releaseEscapingVapor(
            context,
            new VaporStack(CondenserGas.GASEOUS_OIL, 10),
            new FluidStack(ModFluids.OIL.get(), 1)
        );
        Vec3 outlet = context.outletPos().getCenter();
        ItemStack hotBlock = ModBlocks.REDHOT_NETHERITE_BLOCK.asStack();
        ItemEntity item = new ItemEntity(helper.getLevel(), outlet.x, outlet.y, outlet.z, hotBlock);
        item.setNoGravity(true);
        check(helper.getLevel().addFreshEntity(item), "failed to add the thrown high-temperature block");

        helper.runAfterDelay(1, () -> {
            check(EscapingVaporEffects.isOilVaporIgnited((ServerLevel) helper.getLevel(), cauldron.getBlockPos()),
                "a thrown high-temperature block did not ignite the active gaseous-oil outlet");
            check(item.isAlive() && item.getItem().getCount() == 1,
                "the reusable high-temperature block was consumed by gaseous-oil ignition");
            helper.succeed();
        });
    }

    @GameTest(timeoutTicks = 20)
    @EmptyTemplate("7x7x7")
    @TestHolder(description = "Flint and steel ignites an oil-filled hardened resin cauldron instead of entering it")
    static void flintAndSteelIgnitesHardenedResinCauldron(ExtendedGameTestHelper helper) {
        Level level = helper.getLevel();
        HardenedResinCauldronEntity pot = new HardenedResinCauldronEntity(
            PlasticraftEntities.HARDEND_RESIN_CAULDRON.get(),
            level,
            helper.absoluteVec(new Vec3(3.5D, 2.0D, 3.5D)),
            PlasticraftBlocks.HARDEND_RESIN_CAULDRON.get().defaultBlockState(),
            PlasticraftBlocks.HARDEND_RESIN_CAULDRON.asStack(),
            PlasticEntityOrientation.DEFAULT
        );
        pot.setNoGravity(true);
        pot.getFluidHandler().fill(
            new FluidStack(ModFluids.OIL.get(), 1_000),
            IFluidHandler.FluidAction.EXECUTE
        );
        check(level.addFreshEntity(pot), "failed to add hardened resin cauldron");

        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        ItemStack flintAndSteel = new ItemStack(Items.FLINT_AND_STEEL);
        player.setItemInHand(InteractionHand.MAIN_HAND, flintAndSteel);
        InteractionResult result = pot.interact(player, InteractionHand.MAIN_HAND);

        check(result.consumesAction(), "flint and steel interaction was not handled");
        check(pot.anvilcraft$isIgnited(), "flint and steel did not ignite the oil-filled cauldron");
        check(flintAndSteel.getCount() == 1 && flintAndSteel.getDamageValue() == 1,
            "flint and steel was consumed or damaged incorrectly");
        for (int slot = 0; slot < pot.getInput().getSlots(); slot++) {
            check(pot.getInput().getStackInSlot(slot).isEmpty(),
                "flint and steel was inserted into cauldron input slot " + slot);
        }
        helper.succeed();
    }

    @GameTest(timeoutTicks = 20)
    @EmptyTemplate("24x12x9")
    @TestHolder(description = "鱼缸、硬化树脂锅和塑料小锅允许喷流启动，强化喷流每刻最多向紧贴的塔送入 10 mB 水汽")
    static void smallContainersFeedTower(ExtendedGameTestHelper helper) {
        var level = helper.getLevel();
        var names = List.of("鱼缸", "硬化树脂锅", "塑料小锅", "粘合塑料小锅");
        for (int i = 0; i < names.size(); i++) {
            var cell = new BlockPos(4 + 5 * i, 4, 4);
            var pos = helper.absolutePos(cell);
            var tower = placeTower(helper, pos.above());
            var water = new FluidStack(Fluids.WATER, 1000);
            if (i == 0) {
                level.setBlockAndUpdate(pos, ModBlocks.FISH_TANK.getDefaultState());
                var fish = (FishTankBlockEntity) level.getBlockEntity(pos);
                fish.getFluidHandler().fill(water, IFluidHandler.FluidAction.EXECUTE);
                heatContainer(helper, pos, true);
                helper.assertTrue(fish.getFluidHandler().getFluidInTank(0).getAmount() == 990, "鱼缸扣水量错误");
            } else {
                var pot = i == 1 ? new HardenedResinCauldronEntity(
                    PlasticraftEntities.HARDEND_RESIN_CAULDRON.get(), level, Vec3.atBottomCenterOf(pos),
                    PlasticraftBlocks.HARDEND_RESIN_CAULDRON.getDefaultState(), PlasticraftBlocks.HARDEND_RESIN_CAULDRON.asStack(),
                    PlasticEntityOrientation.DEFAULT
                ) : MoldedPlasticAnvilGameTests.createCauldronProduct(helper, cell, 16, 14, 15, MoldingProductTypes.CAULDRON_ID);
                if (i == 1) {
                    pot.setNoGravity(true);
                    helper.assertTrue(level.addFreshEntity(pot), "无法放置硬化树脂锅");
                }
                pot.getFluidHandler().fill(water, IFluidHandler.FluidAction.EXECUTE);
                if (i == 3) {
                    level.setBlockAndUpdate(pos, pot.getDisplayState().setValue(AbstractPlasticEntityBlock.BONDED, true));
                    var bonded = (BondedEntityBlockEntity) level.getBlockEntity(pos);
                    helper.assertTrue(bonded != null
                        && bonded.initialize(pot, pot.getDisplayState(), Direction.DOWN, PlasticEntityOrientation.DEFAULT, true),
                        "小锅无法粘合到冷凝塔底");
                    pot.discard();
                    heatContainer(helper, pos, true);
                    bonded.tickFunctionalEntity();
                } else {
                    heatContainer(helper, pos, true);
                    pot.tick();
                    helper.assertTrue(pot.plasticraft$bottomFluid().getAmount() == 990, names.get(i) + "扣水量错误");
                }
            }
            helper.assertTrue(FluidStack.matches(tower.getStoredFluid(), water.copyWithAmount(10)), names.get(i) + "未按上限入塔");
        }
        helper.succeed();
    }

    private static void heatContainer(ExtendedGameTestHelper helper, BlockPos pos, boolean enhanced) {
        var level = helper.getLevel();
        BlockPos jet = pos.below();
        for (Direction side : Direction.Plane.HORIZONTAL) {
            level.setBlockAndUpdate(jet.relative(side), Blocks.STONE.defaultBlockState());
        }
        level.setBlockAndUpdate(jet.below(2), ModBlocks.HEATER.getDefaultState().setValue(HeaterBlock.OVERLOAD, false));
        level.setBlockAndUpdate(jet.below(), enhanced
            ? PlasticraftBlocks.HIGH_HEAT_FUEL_CAULDRON.get().fullFilled().setValue(HighHeatFuelCauldronBlock.IGNITED, true)
            : ModBlocks.FIRE_CAULDRON.get().fullFilled());
        helper.assertTrue(PlasmaJetsBlock.trySpawn(jet, level), "容器阻断了喷流启动 " + pos);
        PlasmaJetsBlockEntity.tick(level, jet, level.getBlockState(jet), (PlasmaJetsBlockEntity) level.getBlockEntity(jet));
        helper.assertTrue(level.getBlockState(jet).is(ModBlocks.PLASMA_JETS), "喷流未保持在容器下方 " + pos);
    }

    @GameTest(timeoutTicks = 20)
    @EmptyTemplate("11x12x9")
    @TestHolder(description = "分层锅先扣一层，普通喷流中断后继续蒸发余量，拆锅清空余量")
    static void ordinaryCauldronResumesVaporization(ExtendedGameTestHelper helper) {
        var level = helper.getLevel();
        var pos = helper.absolutePos(new BlockPos(4, 4, 4));
        var tower = placeTower(helper, pos.above());
        level.setBlockAndUpdate(pos, Blocks.WATER_CAULDRON.defaultBlockState().setValue(LayeredCauldronBlock.LEVEL, 3));
        level.setBlockAndUpdate(pos.above(4), Blocks.STONE.defaultBlockState());
        heatContainer(helper, pos, false);
        helper.assertTrue(level.getBlockState(pos).getValue(LayeredCauldronBlock.LEVEL) == 2
            && tower.getStoredFluid().getAmount() == 5, "水锅没有先扣一层再按普通喷流速率入塔");
        level.removeBlock(pos.below(), false);
        heatContainer(helper, pos, true);
        helper.assertTrue(level.getBlockState(pos).getValue(LayeredCauldronBlock.LEVEL) == 2
            && tower.getStoredFluid().getAmount() == 15, "喷流恢复后未接着汽化已扣除的水层");
        level.removeBlock(pos, false);
        level.setBlockAndUpdate(pos, ModBlocks.OIL_CAULDRON.getDefaultState().setValue(Layered4LevelCauldronBlock.LEVEL, 1));
        CondenserTowerProcess.tickSmallContainerAboveJet(level, pos.below());
        helper.assertTrue(level.getBlockState(pos).is(Blocks.CAULDRON)
            && tower.getStoredFluids().stream().anyMatch(fluid -> fluid.is(PlasticraftFluids.HIGH_HEAT_FUEL.get())
                && fluid.getAmount() == 10), "换锅后未按新锅最后一层原油汽化");
        for (int tick = 0; tick < 25; tick++) {
            CondenserTowerProcess.tickSmallContainerAboveJet(level, pos.below());
        }
        helper.assertTrue(tower.getGasAmount() == 240,
            "最后一层扣完后没有继续送完余下的油气，或额外生成了气体");
        helper.succeed();
    }

    @GameTest(timeoutTicks = 20)
    @EmptyTemplate("11x14x11")
    @TestHolder(description = "塑料大锅合并锅底喷流，只蒸发表层并向对齐的多层冷凝塔送气")
    static void moldedLargeCauldronFeedsTower(ExtendedGameTestHelper helper) {
        var level = helper.getLevel();
        var cell = new BlockPos(5, 3, 5);
        var pos = helper.absolutePos(cell);
        var pot = MoldedPlasticAnvilGameTests.createCauldronProduct(
            helper, cell, 0, 46, 31, MoldingProductTypes.LARGE_CAULDRON_ID, false, true
        );
        var bottom = new FluidStack(Fluids.WATER, 500);
        pot.getMoldedFluidHandler().setFluids(List.of(bottom, new FluidStack(ModFluids.OIL.get(), 200)));
        var lower = placeTower(helper, pos.above(2));
        var upper = placeTower(helper, pos.above(5));
        setJet(level, pos.below().west());
        setJet(level, pos.below().east());
        EnhancedPlasmaJets.setEnhanced((PlasmaJetsBlockEntity) level.getBlockEntity(pos.below().east()), true);
        pot.getEntityData().packDirty();
        pot.tick();
        var delta = pot.getEntityData().packDirty();
        helper.assertTrue(delta != null && !delta.isEmpty() && delta.stream().noneMatch(value -> value.value() instanceof ItemStack),
            "塑料大锅汽化后未同步液位或重复发送了完整成型物品");
        helper.assertTrue(FluidStack.matches(bottom, pot.plasticraft$bottomFluid()) && pot.plasticraft$ignitionFluid().getAmount() == 145,
            "塑料大锅未按两道喷流的合计速率蒸发表层");
        helper.assertTrue(lower.getStoredFluid().is(PlasticraftFluids.HIGH_HEAT_FUEL.get())
            && upper.getStoredFluid().is(PlasticraftFluids.PLASTIC_OIL.get()), "塑料大锅的油气未进入两节冷凝塔");
        level.removeBlock(pos.below().east(), false);
        level.setBlockAndUpdate(upper.getBlockPos().above(2), Blocks.STONE.defaultBlockState());
        var resin = new FluidStack(PlasticraftFluids.LIQUID_HIGH_VISCOSITY_RESIN.get(), 50);
        pot.getMoldedFluidHandler().setFluids(List.of(bottom, resin));
        int before = lower.getGasAmount();
        pot.tick();
        var layers = pot.getMoldedFluidHandler().copyFluids();
        helper.assertTrue(layers.size() == 3 && FluidStack.matches(layers.getFirst(), bottom)
            && FluidStack.matches(layers.get(1), new FluidStack(PlasticraftFluids.PLASTIC_OIL.get(), 4))
            && FluidStack.matches(layers.getLast(), resin.copyWithAmount(45)) && lower.getGasAmount() == before + 1,
            "塑料大锅联产配方结算异常，锅内液层 " + layers + "，塔内气体 " + lower.getStoredGases()
                + "，上层气体 " + upper.getStoredGases() + "，锅底喷流 " + level.getBlockState(pos.below().west()));
        helper.succeed();
    }

    @GameTest(timeoutTicks = 20)
    @EmptyTemplate("13x9x13")
    @TestHolder(description = "塑料锅与塔底有缝、越界或未完整覆盖中心格时，气体不能进入冷凝塔")
    static void moldedCauldronMustFitTower(ExtendedGameTestHelper helper) {
        var cell = new BlockPos(6, 3, 6);
        var pos = helper.absolutePos(cell);
        var tower = placeTower(helper, pos.above());
        setJet(helper.getLevel(), pos.below());
        for (int size : new int[]{13, 14, 46}) {
            var type = size == 46 ? MoldingProductTypes.LARGE_CAULDRON_ID : MoldingProductTypes.CAULDRON_ID;
            UniversalPlasticEntity pot = MoldedPlasticAnvilGameTests.createCauldronProduct(helper, cell, 0, size, 15, type);
            pot.getMoldedFluidHandler().fill(new FluidStack(Fluids.WATER, 1000), IFluidHandler.FluidAction.EXECUTE);
            var origin = pot.position();
            for (Direction side : Direction.Plane.HORIZONTAL) {
                pot.setPos(origin.relative(side, 0.0625));
                int before = pot.plasticraft$bottomFluid().getAmount();
                pot.tick();
                helper.assertTrue(pot.plasticraft$bottomFluid().getAmount() < before
                    && tower.getStoredFluid().isEmpty() && tower.getGasAmount() == 0,
                    "偏移的塑料锅应向环境排气 " + size + "，偏移方向 " + side);
            }
            pot.discard();
        }
        var shortPot = MoldedPlasticAnvilGameTests.createCauldronProduct(helper, cell, 0, 30, 14, MoldingProductTypes.CAULDRON_ID);
        shortPot.getMoldedFluidHandler().fill(new FluidStack(Fluids.WATER, 1000), IFluidHandler.FluidAction.EXECUTE);
        setJet(helper.getLevel(), pos.below().east());
        setJet(helper.getLevel(), pos.below().west());
        shortPot.tick();
        helper.assertTrue(shortPot.plasticraft$bottomFluid().getAmount() == 990 && tower.getStoredFluid().isEmpty(),
            "留缝的小锅应合并三道喷流并向环境排出 10 mB 水汽");
        shortPot.setPos(shortPot.position().add(0.5, 0.0625, 0));
        shortPot.tick();
        helper.assertTrue(tower.getStoredFluid().getAmount() == 10, "偏心但完整盖住中心格的塑料锅未能向塔内送气");
        helper.succeed();
    }

    @GameTest(timeoutTicks = 20)
    @EmptyTemplate("9x10x9")
    @TestHolder(description = "封顶冷凝塔满载时保留普通锅的液位，腾出空间后继续冷凝")
    static void ordinaryCauldronBackpressure(ExtendedGameTestHelper helper) {
        var level = helper.getLevel();
        var pos = helper.absolutePos(new BlockPos(4, 3, 4));
        var tower = placeTower(helper, pos.above());
        level.setBlockAndUpdate(pos, Blocks.WATER_CAULDRON.defaultBlockState());
        level.setBlockAndUpdate(pos.above(4), Blocks.STONE.defaultBlockState());
        tower.collect(new FluidStack(Fluids.WATER, TOWER_CAPACITY));
        tower.collectGas(CondenserGas.GASEOUS_WATER, TOWER_CAPACITY);
        setJet(level, pos.below());
        CondenserTowerProcess.tickSmallContainerAboveJet(level, pos.below());
        helper.assertTrue(level.getBlockState(pos).is(Blocks.WATER_CAULDRON) && level.getBlockState(pos.below()).isAir(),
            "封顶满塔仍扣除了普通锅的水层或没有熄灭喷流");
        tower.getFluidHandler().drain(1000, IFluidHandler.FluidAction.EXECUTE);
        setJet(level, pos.below());
        CondenserTowerProcess.tickSmallContainerAboveJet(level, pos.below());
        helper.assertTrue(level.getBlockState(pos).is(Blocks.CAULDRON) && tower.getGasAmount() == TOWER_CAPACITY - 45,
            "解除背压后未先冷凝缓存水汽并接收新的水汽");
        helper.succeed();
    }

    private static LargeCauldronBlockEntity placeLargeCauldron(
        ExtendedGameTestHelper helper,
        BlockPos base
    ) {
        Level level = helper.getLevel();
        LargeCauldronBlock block =
            ModBlocks.LARGE_CAULDRON.get();
        BlockPos absoluteBase = helper.absolutePos(base);
        BlockState state = block.defaultBlockState();
        level.setBlock(absoluteBase, state, Block.UPDATE_ALL);
        block.setPlacedBy(level, absoluteBase, state, null, ItemStack.EMPTY);
        BlockEntityLookup.requireLargeCauldron(level, absoluteBase.above());
        return (LargeCauldronBlockEntity) level.getBlockEntity(absoluteBase.above());
    }

    private static CondenserTowerBlockEntity placeTower(
        ExtendedGameTestHelper helper,
        BlockPos absoluteBase
    ) {
        Level level = helper.getLevel();
        CondenserTowerBlock block = PlasticraftBlocks.CONDENSER_TOWER.get();
        BlockState state = block.defaultBlockState();
        level.setBlock(absoluteBase, state, Block.UPDATE_ALL);
        block.setPlacedBy(level, absoluteBase, state, null, ItemStack.EMPTY);
        BlockPos main = absoluteBase.above();
        return (CondenserTowerBlockEntity) level.getBlockEntity(main);
    }

    private static void setJet(Level level, BlockPos pos) {
        level.setBlock(
            pos,
            ModBlocks.PLASMA_JETS.getDefaultState(),
            Block.UPDATE_ALL
        );
    }

    private static Player addMockPlayer(ExtendedGameTestHelper helper, BlockPos feetPos) {
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        player.moveTo(feetPos.getCenter().subtract(0.0D, 0.5D, 0.0D));
        check(helper.getLevel().addFreshEntity(player), "failed to add a vapor-absorbing mock player");
        return player;
    }

    private static int outputCount(LargeCauldronBlockEntity cauldron, Item item) {
        int count = 0;
        for (int slot = 0; slot < cauldron.getOutputHandler().getSlots(); slot++) {
            ItemStack stack = cauldron.getOutputHandler().getStackInSlot(slot);
            if (stack.is(item)) count += stack.getCount();
        }
        return count;
    }

    private static Item findRoyalPreferredGemBlock(ServerLevel level) {
        for (var holder : BuiltInRegistries.ITEM.getTagOrEmpty(ModItemTags.GEM_BLOCKS)) {
            Item item = holder.value();
            if (RoyalPreferenceOutcome.RoyalPreference.isRoyalPreferred(level, new ItemStack(item))) {
                return item;
            }
        }
        throw new GameTestAssertException("royal preference selected no gem block");
    }

    @GameTest(timeoutTicks = 20)
    @EmptyTemplate("7x7x7")
    @TestHolder(description = "巨型铁砧将四向冷凝塔结构压缩为物品，直管不要求端盖或止回阀")
    public static void condenserStructureCraftsItem(ExtendedGameTestHelper helper) {
        checkCondenserAssembly(helper, false);
        helper.succeed();
    }

    @GameTest(timeoutTicks = 20)
    @EmptyTemplate("7x7x7")
    @TestHolder(description = "巨型铁砧将四向冷凝塔结构原位转化为完整且共用主方块实体的塔层")
    public static void condenserStructureConvertsInPlace(ExtendedGameTestHelper helper) {
        checkCondenserAssembly(helper, true);
        helper.succeed();
    }

    @GameTest(timeoutTicks = 20)
    @EmptyTemplate("7x7x7")
    @TestHolder(description = "冷凝塔结构的管道或活板门状态错误时，两种合成都拒绝执行且保留全部材料")
    public static void invalidCondenserStructureKeepsIngredients(ExtendedGameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos base = helper.absolutePos(new BlockPos(3, 2, 3));
        List<BlockState> invalidStates = List.of(
            pipeState(Direction.Axis.Z, 0),
            pipeState(Direction.Axis.X, 0).setValue(PipeBlock.WATERLOGGED, true),
            trapdoorState(Half.TOP),
            trapdoorState(Half.BOTTOM).setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.SOUTH),
            trapdoorState(Half.BOTTOM).setValue(BlockStateProperties.OPEN, true),
            trapdoorState(Half.BOTTOM).setValue(BlockStateProperties.WATERLOGGED, true)
        );
        for (boolean conversion : List.of(false, true)) {
            for (BlockState invalidState : invalidStates) {
                placeCondenserIngredients(level, base, Rotation.NONE, 0);
                placeCondenserCraftingTables(level, base.above(3), conversion);
                level.setBlock(invalidState.is(ModBlocks.PIPE_STRAIGHT) ? base.west() : base, invalidState, 18);
                List<BlockPos> positions = BlockPos.betweenClosedStream(base.offset(-1, 0, -1), base.offset(1, 3, 1))
                    .map(BlockPos::immutable).toList();
                List<BlockState> before = positions.stream().map(level::getBlockState).toList();
                GiantAnvilLandingEventListener.handleMultiblock(
                    MoldedPlasticAnvilAbilities.createGiantLanding(level, base.above(5), 2)
                );
                String context = (conversion ? "conversion" : "crafting") + " invalid state " + invalidState;
                check(before.equals(positions.stream().map(level::getBlockState).toList()),
                    context + " consumed or converted an invalid structure");
                check(level.getEntitiesOfClass(ItemEntity.class, new AABB(base).inflate(2),
                        entity -> entity.getItem().is(PlasticraftBlocks.CONDENSER_TOWER.asItem())).isEmpty(),
                    context + " produced a tower without valid ingredients");
            }
        }
        helper.succeed();
    }

    private static void checkCondenserAssembly(ExtendedGameTestHelper helper, boolean conversion) {
        ServerLevel level = helper.getLevel();
        BlockPos base = helper.absolutePos(new BlockPos(3, 2, 3));
        BlockPos topCenter = base.above(3);
        var player = helper.makeTickingMockServerPlayerInLevel(GameType.SURVIVAL);
        player.setPos(Vec3.atCenterOf(topCenter.east(2)));
        AABB bounds = new AABB(Vec3.atLowerCornerOf(base.offset(-1, 0, -1)),
            Vec3.atLowerCornerOf(base.offset(2, 3, 2)));
        for (Rotation rotation : Rotation.values()) {
            for (int fittings = 0; fittings < 8; fittings++) {
                String context = (conversion ? "conversion" : "crafting") + " " + rotation + " fittings=" + fittings;
                placeCondenserIngredients(level, base, rotation, fittings);
                placeCondenserCraftingTables(level, topCenter, conversion);
                GiantAnvilLandingEventListener.handleMultiblock(
                    MoldedPlasticAnvilAbilities.createGiantLanding(level, topCenter.above(2), 2)
                );
                List<ItemEntity> drops = level.getEntitiesOfClass(ItemEntity.class, bounds,
                    entity -> entity.getItem().is(PlasticraftBlocks.CONDENSER_TOWER.asItem()));
                if (conversion) {
                    check(drops.isEmpty(), context + " dropped an item instead of converting the structure");
                    CondenserTowerBlockEntity main = null;
                    for (Cube3x3PartHalf part : Cube3x3PartHalf.values()) {
                        BlockPos pos = base.offset(part.getOffset());
                        BlockState state = level.getBlockState(pos);
                        check(state.is(PlasticraftBlocks.CONDENSER_TOWER)
                                && state.getValue(CondenserTowerBlock.HALF) == part,
                            context + " did not form the correct tower part at " + part);
                        CondenserTowerBlockEntity tower = CondenserTowerBlockEntity.getMain(level, pos, state);
                        check(tower != null && (main == null || tower == main),
                            context + " tower parts did not resolve to the same controller at " + part);
                        main = tower;
                    }
                } else {
                    check(drops.stream().mapToInt(entity -> entity.getItem().getCount()).sum() == 1,
                        context + " did not produce exactly one condenser tower item");
                    for (BlockPos pos : BlockPos.betweenClosed(base.offset(-1, 0, -1), base.offset(1, 2, 1))) {
                        check(level.getBlockState(pos).isAir(), context + " left ingredients at " + pos);
                    }
                    drops.forEach(ItemEntity::discard);
                }
            }
        }
        check(PlasticraftAdvancementGameTests.done(player, "condenser_tower"),
            conversion ? "原位转化冷凝塔未解锁进度" : "压制冷凝塔物品未解锁进度");
    }

    private static void placeCondenserCraftingTables(ServerLevel level, BlockPos topCenter, boolean conversion) {
        for (int x = -1; x <= 1; x++) {
            for (int z = -1; z <= 1; z++) {
                level.setBlockAndUpdate(topCenter.offset(x, 0, z),
                    x == 0 && z == 0 && !conversion
                        ? ModBlocks.SPACE_OVERCOMPRESSOR.getDefaultState()
                        : Blocks.CRAFTING_TABLE.defaultBlockState());
            }
        }
    }

    private static void placeCondenserIngredients(ServerLevel level, BlockPos base, Rotation rotation, int fittings) {
        // 独立按玩家提供的结构摆放，避免从待测配方反向生成输入而掩盖配方错误。
        String[][] layers = {{"0A0", "BCB", "0A0"}, {"DED", "E E", "DED"}, {"DED", "EFE", "DED"}};
        for (BlockPos pos : BlockPos.betweenClosed(base.offset(-1, 0, -1), base.offset(1, 2, 1))) {
            level.setBlock(pos, Blocks.AIR.defaultBlockState(), 18);
        }
        for (int y = 0; y < 3; y++) {
            for (int z = 0; z < 3; z++) {
                for (int x = 0; x < 3; x++) {
                    BlockState state = switch (layers[y][z].charAt(x)) {
                        case '0' -> PlasticraftBlocks.HIGH_VISCOSITY_RESIN_BLOCK.getDefaultState();
                        case 'A' -> pipeState(Direction.Axis.Z, fittings);
                        case 'B' -> pipeState(Direction.Axis.X, fittings);
                        case 'C' -> trapdoorState(Half.BOTTOM);
                        case 'D' -> ModBlocks.CUT_BRASS_PILLAR.getDefaultState()
                            .setValue(BlockStateProperties.AXIS, Direction.Axis.Y);
                        case 'E' -> Blocks.GLASS.defaultBlockState();
                        case 'F' -> trapdoorState(Half.TOP);
                        default -> Blocks.AIR.defaultBlockState();
                    };
                    BlockPos pos = base.offset(new BlockPos(x - 1, y, z - 1).rotate(rotation));
                    level.setBlock(pos, state.rotate(rotation), 18);
                }
            }
        }
    }

    private static BlockState pipeState(Direction.Axis axis, int fittings) {
        return ModBlocks.PIPE_STRAIGHT.getDefaultState()
            .setValue(PipeBlock.AXIS, axis)
            .setValue(PipeBlock.HAS_END_START, (fittings & 1) != 0)
            .setValue(PipeBlock.HAS_END_END, (fittings & 2) != 0)
            .setValue(PipeBlock.HAS_CHECK_VALVE, (fittings & 4) != 0)
            .setValue(PipeBlock.WATERLOGGED, false);
    }

    private static BlockState trapdoorState(Half half) {
        return Blocks.COPPER_TRAPDOOR.defaultBlockState()
            .setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.NORTH)
            .setValue(BlockStateProperties.OPEN, false)
            .setValue(TrapDoorBlock.HALF, half)
            .setValue(BlockStateProperties.WATERLOGGED, false);
    }

    private static void check(boolean condition, String message) {
        if (!condition) throw new GameTestAssertException(message);
    }

    /** 避免测试辅助方法中的重复强制转换掩盖结构未成功放置。 */
    private static final class BlockEntityLookup {
        private static void requireLargeCauldron(Level level, BlockPos pos) {
            if (!(level.getBlockEntity(pos) instanceof LargeCauldronBlockEntity)) {
                throw new GameTestAssertException("large cauldron main block entity was not created");
            }
        }
    }
}
