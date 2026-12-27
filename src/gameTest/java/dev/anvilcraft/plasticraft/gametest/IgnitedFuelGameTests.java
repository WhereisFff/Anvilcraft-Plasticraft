package dev.anvilcraft.plasticraft.gametest;

import dev.anvilcraft.plasticraft.block.AbstractPlasticEntityBlock;
import dev.anvilcraft.plasticraft.block.HighHeatFuelCauldronBlock;
import dev.anvilcraft.plasticraft.block.entity.BondedEntityBlockEntity;
import dev.anvilcraft.plasticraft.entity.HardenedResinCauldronEntity;
import dev.anvilcraft.plasticraft.entity.PlasticEntityOrientation;
import dev.anvilcraft.plasticraft.init.block.PlasticraftBlocks;
import dev.anvilcraft.plasticraft.init.block.PlasticraftFluids;
import dev.anvilcraft.plasticraft.init.entity.PlasticraftEntities;
import dev.anvilcraft.plasticraft.recipe.CondenserGas;
import dev.anvilcraft.plasticraft.recipe.CondenserTowerProcess;
import dev.anvilcraft.plasticraft.recipe.EnhancedPlasmaJetBehavior;
import dev.anvilcraft.plasticraft.recipe.EnhancedPlasmaJetFuel;
import dev.anvilcraft.plasticraft.recipe.EnhancedPlasmaJets;
import dev.anvilcraft.plasticraft.recipe.PlasmaJetAddonFuels;
import dev.anvilcraft.plasticraft.vapor.LargeCauldronVaporHost;
import dev.anvilcraft.plasticraft.vapor.VaporStack;
import dev.anvilcraft.plasticraft.vapor.VaporizationContext;
import dev.dubhe.anvilcraft.AnvilCraft;
import dev.dubhe.anvilcraft.api.fluid.LargeCauldronFluidHandler;
import dev.dubhe.anvilcraft.api.heat.HeaterManager;
import dev.dubhe.anvilcraft.block.LargeCauldronBlock;
import dev.dubhe.anvilcraft.block.entity.FishTankBlockEntity;
import dev.dubhe.anvilcraft.block.entity.LargeCauldronBlockEntity;
import dev.dubhe.anvilcraft.block.entity.PlasmaJetsBlockEntity.TubeWallLayer;
import dev.dubhe.anvilcraft.block.entity.PlasmaJetsBlockEntity;
import dev.dubhe.anvilcraft.block.entity.heatable.HeatableBlockEntity;
import dev.dubhe.anvilcraft.block.power.consumer.HeaterBlock;
import dev.dubhe.anvilcraft.block.special.PlasmaJetsBlock;
import dev.dubhe.anvilcraft.block.state.Cube3x3PartHalf;
import dev.dubhe.anvilcraft.init.block.ModBlocks;
import dev.dubhe.anvilcraft.init.block.ModFluids;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.InsideBlockEffectApplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.transfer.fluid.FluidResource;
import net.neoforged.neoforge.transfer.fluid.FluidStacksResourceHandler;
import net.neoforged.neoforge.transfer.transaction.Transaction;
import net.neoforged.testframework.annotation.TestHolder;
import net.neoforged.testframework.gametest.EmptyTemplate;
import net.neoforged.testframework.gametest.ExtendedGameTestHelper;
import net.neoforged.testframework.gametest.GameTest;

import java.util.List;

/** 高热燃料容器、点火交互和强化喷流的服务器端回归测试。 */
public final class IgnitedFuelGameTests {
    private static final float HIGH_HEAT_TARGET_HEALTH = 12.0F;

    private IgnitedFuelGameTests() {
    }

    @GameTest(timeoutTicks = 20)
    @EmptyTemplate("23x8x7")
    @TestHolder(description = "All high-heat-fuel containers deal the same eight damage to entities")
    static void highHeatFuelContainersShareDamage(ExtendedGameTestHelper helper) {
        Level level = helper.getLevel();

        BlockPos layeredPos = new BlockPos(2, 2, 3);
        BlockState layeredState = PlasticraftBlocks.HIGH_HEAT_FUEL_CAULDRON.get().fullFilled()
            .setValue(HighHeatFuelCauldronBlock.IGNITED, true);
        level.setBlock(layeredPos, layeredState, Block.UPDATE_ALL);
        var layeredTarget = helper.spawnWithNoFreeWill(EntityType.CREEPER, new Vec3(2.5D, 2.1D, 3.5D));
        layeredTarget.setNoGravity(true);
        layeredTarget.invulnerableTime = 0;
        PlasticraftBlocks.HIGH_HEAT_FUEL_CAULDRON.get().entityInside(
            layeredState,
            level,
            helper.absolutePos(layeredPos),
            layeredTarget, new net.minecraft.world.entity.InsideBlockEffectApplier.StepBasedCollector(), true
        );
        checkHealth(layeredTarget.getHealth(), HIGH_HEAT_TARGET_HEALTH, "layered high-heat-fuel cauldron");

        BlockPos fishTankPos = new BlockPos(7, 2, 3);
        BlockPos absoluteFishTankPos = helper.absolutePos(fishTankPos);
        level.setBlock(absoluteFishTankPos, ModBlocks.FISH_TANK.getDefaultState(), Block.UPDATE_ALL);
        check(level.getBlockEntity(absoluteFishTankPos) instanceof FishTankBlockEntity,
            "fish tank block entity was not created");
        FishTankBlockEntity fishTank = (FishTankBlockEntity) level.getBlockEntity(absoluteFishTankPos);
        IFluidHandler.of(fishTank.getFluidHandler()).fill(
            new FluidStack(PlasticraftFluids.HIGH_HEAT_FUEL.get(), IFluidHandler.of(fishTank.getFluidHandler()).getTankCapacity(0)),
            IFluidHandler.FluidAction.EXECUTE
        );
        fishTank.setIgnited(true);
        var fishTarget = helper.spawnWithNoFreeWill(EntityType.CREEPER, new Vec3(7.5D, 2.1D, 3.5D));
        fishTarget.setNoGravity(true);
        fishTarget.invulnerableTime = 0;
        var effects = new InsideBlockEffectApplier.StepBasedCollector();
        fishTank.entityInsideFluidContent(level, absoluteFishTankPos, fishTarget, effects);
        effects.applyAndClear(fishTarget);
        checkHealth(fishTarget.getHealth(), HIGH_HEAT_TARGET_HEALTH, "high-heat-fuel fish tank");

        HardenedResinCauldronEntity plasticCauldron = new HardenedResinCauldronEntity(
            PlasticraftEntities.HARDEND_RESIN_CAULDRON.get(),
            level,
            helper.absoluteVec(new Vec3(12.5D, 2.0D, 3.5D)),
            PlasticraftBlocks.HARDEND_RESIN_CAULDRON.get().defaultBlockState(),
            PlasticraftBlocks.HARDEND_RESIN_CAULDRON.asStack(),
            PlasticEntityOrientation.DEFAULT
        );
        plasticCauldron.setNoGravity(true);
        PlasticraftTestData.fluids(plasticCauldron.getFluidHandler()).fill(
            new FluidStack(PlasticraftFluids.HIGH_HEAT_FUEL.get(), HardenedResinCauldronEntity.CAPACITY),
            IFluidHandler.FluidAction.EXECUTE
        );
        check(level.addFreshEntity(plasticCauldron), "failed to add Plasticraft cauldron");
        plasticCauldron.anvilcraft$setIgnited(true);
        var plasticTarget = helper.spawnWithNoFreeWill(EntityType.CREEPER, new Vec3(12.5D, 2.3D, 3.5D));
        plasticTarget.setNoGravity(true);
        plasticTarget.invulnerableTime = 0;
        plasticCauldron.tick();
        checkHealth(plasticTarget.getHealth(), HIGH_HEAT_TARGET_HEALTH, "high-heat-fuel Plasticraft cauldron");

        LargeCauldronBlockEntity largeCauldron = placeLargeCauldron(helper, new BlockPos(17, 2, 3));
        largeCauldron.getFluids().setFluids(List.of(new FluidStack(
            PlasticraftFluids.HIGH_HEAT_FUEL.get(),
            LargeCauldronFluidHandler.tankCapacity()
        )));
        largeCauldron.setIgnited(true);
        var largeTarget = helper.spawnWithNoFreeWill(EntityType.CREEPER, new Vec3(17.5D, 2.55D, 3.5D));
        largeTarget.setNoGravity(true);
        largeTarget.invulnerableTime = 0;
        LargeCauldronBlockEntity.serverTick(
            level,
            largeCauldron.getBlockPos(),
            largeCauldron.getBlockState(),
            largeCauldron
        );
        checkHealth(largeTarget.getHealth(), HIGH_HEAT_TARGET_HEALTH, "large high-heat-fuel cauldron");
        helper.succeed();
    }

    @GameTest(timeoutTicks = 20)
    @EmptyTemplate("11x8x11")
    @TestHolder(description = "Flint and steel and fire charges ignite a large cauldron from the hand")
    static void handIgnitersLightLargeCauldron(ExtendedGameTestHelper helper) {
        LargeCauldronBlockEntity cauldron = placeLargeCauldron(helper, new BlockPos(5, 2, 5));
        cauldron.getFluids().setFluids(List.of(new FluidStack(
            PlasticraftFluids.HIGH_HEAT_FUEL.get(),
            1_000
        )));
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        BlockPos clickedPos = cauldron.getBlockPos();
        BlockState clickedState = helper.getLevel().getBlockState(clickedPos);
        BlockHitResult hit = new BlockHitResult(clickedPos.getCenter(), Direction.UP, clickedPos, false);

        ItemStack flintAndSteel = new ItemStack(Items.FLINT_AND_STEEL);
        player.setItemInHand(InteractionHand.MAIN_HAND, flintAndSteel);
        InteractionResult flintResult = clickedState.useItemOn(
            flintAndSteel,
            helper.getLevel(),
            player,
            InteractionHand.MAIN_HAND,
            hit
        );
        check(flintResult.consumesAction(), "large cauldron did not handle flint and steel");
        check(cauldron.isIgnited(), "flint and steel did not ignite the large cauldron");
        check(flintAndSteel.getCount() == 1 && flintAndSteel.getDamageValue() == 1,
            "large-cauldron ignition damaged flint and steel incorrectly");

        cauldron.setIgnited(false);
        ItemStack fireCharge = new ItemStack(Items.FIRE_CHARGE);
        player.setItemInHand(InteractionHand.MAIN_HAND, fireCharge);
        InteractionResult chargeResult = clickedState.useItemOn(
            fireCharge,
            helper.getLevel(),
            player,
            InteractionHand.MAIN_HAND,
            hit
        );
        check(chargeResult.consumesAction(), "large cauldron did not handle a fire charge");
        check(cauldron.isIgnited(), "fire charge did not ignite the large cauldron");
        check(fireCharge.isEmpty(), "large-cauldron ignition consumed the wrong number of fire charges");
        helper.succeed();
    }

    @GameTest(timeoutTicks = 20)
    @EmptyTemplate(value = "7x7x7", floor = true)
    @TestHolder(description = "高热燃料耗尽后液位占位期间禁止抽取和补液，喷流移除后恢复空锅")
    static void exhaustedLayerIsNotFuel(ExtendedGameTestHelper helper) {
        var level = helper.getLevel();
        BlockPos pot = helper.absolutePos(new BlockPos(3, 2, 3));
        level.setBlockAndUpdate(pot, PlasticraftBlocks.HIGH_HEAT_FUEL_CAULDRON.get().fullFilled()
            .setValue(HighHeatFuelCauldronBlock.IGNITED, true));
        var cached = PlasticraftTestData.fluids(level.getCapability(Capabilities.Fluid.BLOCK, pot, Direction.DOWN));
        helper.assertTrue(cached != null, "高热燃料锅无流体接口");
        for (int i = 0; i < 3; i++) {
            helper.assertTrue(HighHeatFuelCauldronBlock.consumeLayer(level, pot), "无法消耗燃料层");
        }
        var pipe = level.getCapability(Capabilities.Fluid.BLOCK, pot, Direction.UP);
        var tank = new FluidStacksResourceHandler(1, 1000);
        var resource = FluidResource.of(PlasticraftFluids.HIGH_HEAT_FUEL.get());
        try (var tx = Transaction.openRoot()) {
            helper.assertTrue(pipe != null && pipe.extract(resource, 250, tx) == 250 && tank.insert(resource, 250, tx) == 250,
                "末层预扣或目标罐接收失败");
            helper.assertTrue(EnhancedPlasmaJetFuel.activate(level, pot) == EnhancedPlasmaJetFuel.FuelMode.NONE,
                "管道预扣的末层同时启动了强化喷流");
        }
        helper.assertTrue(tank.getAmountAsInt(0) == 0 && pipe.getAmountAsInt(0) == 250, "管道回滚后两端燃料量异常");
        try (var tx = Transaction.openRoot()) {
            helper.assertTrue(pipe.extract(resource, 250, tx) == 250 && tank.insert(resource, 250, tx) == 250,
                "管道末层转移失败");
            helper.assertTrue(!HighHeatFuelCauldronBlock.consumeLayer(level, pot), "喷流扣除了管道预留的燃料");
            tx.commit();
        }
        helper.assertTrue(tank.getAmountAsInt(0) == 250 && level.getBlockState(pot).is(Blocks.CAULDRON), "末层转移未守恒");
        level.setBlockAndUpdate(pot, PlasticraftBlocks.HIGH_HEAT_FUEL_CAULDRON.get().fullFilled()
            .setValue(HighHeatFuelCauldronBlock.IGNITED, true).setValue(HighHeatFuelCauldronBlock.LEVEL, 1));
        try (var tx = Transaction.openRoot()) {
            helper.assertTrue(tank.extract(resource, 250, tx) == 250 && pipe.insert(resource, 250, tx) == 250, "管道补液失败");
            helper.assertTrue(!HighHeatFuelCauldronBlock.consumeLayer(level, pot), "待提交的补液被提前消耗");
            tx.commit();
        }
        helper.assertTrue(tank.getAmountAsInt(0) == 0 && pipe.getAmountAsInt(0) == 500, "回灌后总油量异常");
        helper.assertTrue(HighHeatFuelCauldronBlock.consumeLayer(level, pot) && HighHeatFuelCauldronBlock.consumeLayer(level, pot),
            "回灌提交后不能正常消耗两层燃料");
        helper.assertTrue(HighHeatFuelCauldronBlock.isSpent(level, pot), "最后一层消耗后未标记耗尽");
        helper.assertTrue(EnhancedPlasmaJetFuel.activate(level, pot) == EnhancedPlasmaJetFuel.FuelMode.NONE,
            "耗尽的普通锅被当作持续供油的容器");
        var current = PlasticraftTestData.fluids(level.getCapability(Capabilities.Fluid.BLOCK, pot, Direction.DOWN));
        helper.assertTrue(current != null, "已耗尽锅的流体接口丢失");
        for (var handler : List.of(cached, current)) {
            helper.assertTrue(handler.getFluidInTank(0).isEmpty() && handler.drain(1000, IFluidHandler.FluidAction.SIMULATE).isEmpty()
                && handler.drain(1000, IFluidHandler.FluidAction.EXECUTE).isEmpty(), "已扣除的最后一层仍能被管道提取");
            var fuel = new FluidStack(PlasticraftFluids.HIGH_HEAT_FUEL.get(), 250);
            helper.assertTrue(handler.fill(fuel, IFluidHandler.FluidAction.SIMULATE) == 0
                && handler.fill(fuel, IFluidHandler.FluidAction.EXECUTE) == 0, "喷流尚未结束时接受了补液");
        }
        HighHeatFuelCauldronBlock.clearSpent(level, pot);
        helper.assertTrue(level.getBlockState(pot).is(Blocks.CAULDRON), "喷流结束后未恢复空锅");
        helper.succeed();
    }

    @GameTest(timeoutTicks = 20)
    @EmptyTemplate(value = "9x15x9", floor = true)
    @TestHolder(description = "已点燃的高热燃料锅在喷流中断、恢复加热后使用剩余燃料重新启动")
    static void enhancedJetResumesWithRemainingFuel(ExtendedGameTestHelper helper) {
        var level = helper.getLevel();
        BlockPos pot = helper.absolutePos(new BlockPos(4, 3, 4));
        for (Direction side : Direction.Plane.HORIZONTAL) {
            level.setBlockAndUpdate(pot.above().relative(side), Blocks.STONE.defaultBlockState());
        }
        level.setBlockAndUpdate(pot, PlasticraftBlocks.HIGH_HEAT_FUEL_CAULDRON.get().fullFilled()
            .setValue(HighHeatFuelCauldronBlock.IGNITED, true));
        BlockState heater = ModBlocks.HEATER.getDefaultState().setValue(HeaterBlock.OVERLOAD, false);
        level.setBlockAndUpdate(pot.below(), heater);
        level.getBlockState(pot).tick(level, pot, level.getRandom());
        var jet = (PlasmaJetsBlockEntity) level.getBlockEntity(pot.above());
        helper.assertTrue(jet != null, "满锅高热燃料未启动喷流");
        EnhancedPlasmaJetBehavior.INSTANCE.onServerTickHead(jet, level);
        helper.assertTrue(level.getBlockState(pot).getValue(HighHeatFuelCauldronBlock.LEVEL) == 3, "喷流启动后未剩下三层燃料");
        level.removeBlock(pot.above(), false);
        level.removeBlock(pot.below(), false);
        level.setBlockAndUpdate(pot.below(), heater);
        level.getBlockState(pot).tick(level, pot, level.getRandom());
        helper.assertTrue(level.getBlockState(pot.above()).is(ModBlocks.PLASMA_JETS.get()), "剩余三层燃料未能重新启动喷流");
        helper.succeed();
    }

    @GameTest(timeoutTicks = 30)
    @EmptyTemplate("11x10x11")
    @TestHolder(description = "An enhanced plasma jet deals thirty-two damage")
    static void enhancedPlasmaJetDealsDoubleDamage(ExtendedGameTestHelper helper) {
        Level level = helper.getLevel();
        BlockPos cauldronPos = helper.absolutePos(new BlockPos(5, 3, 5));
        BlockPos jetPos = cauldronPos.above();
        level.setBlock(
            cauldronPos.below(),
            ModBlocks.HEATER.getDefaultState()
                .setValue(HeaterBlock.OVERLOAD, false),
            Block.UPDATE_ALL
        );
        for (Direction direction : Direction.Plane.HORIZONTAL) {
            level.setBlock(jetPos.relative(direction), Blocks.STONE.defaultBlockState(), Block.UPDATE_ALL);
        }
        level.setBlock(
            jetPos.above(),
            ModBlocks.LARGE_CAULDRON.getDefaultState()
                .setValue(LargeCauldronBlock.HALF, Cube3x3PartHalf.BOTTOM_CENTER),
            Block.UPDATE_ALL
        );
        level.setBlock(
            cauldronPos,
            PlasticraftBlocks.HIGH_HEAT_FUEL_CAULDRON.get().fullFilled()
                .setValue(HighHeatFuelCauldronBlock.IGNITED, true),
            Block.UPDATE_ALL
        );
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        check(player.getAttribute(Attributes.MAX_HEALTH) != null, "mock player has no maximum-health attribute");
        player.getAttribute(Attributes.MAX_HEALTH).setBaseValue(100.0D);
        player.setHealth(100.0F);
        player.setNoGravity(true);
        player.snapTo(helper.absoluteVec(new Vec3(1.5D, 3.0D, 1.5D)));
        check(level.addFreshEntity(player), "failed to add plasma-jet damage target");

        int delay = 10 - (int) Math.floorMod(level.getGameTime(), 10L);
        helper.runAfterDelay(delay, () -> {
            check(Math.floorMod(level.getGameTime(), 10L) == 0L, "damage check did not run on a plasma-jet damage tick");
            level.setBlock(
                jetPos,
                ModBlocks.PLASMA_JETS.getDefaultState(),
                Block.UPDATE_ALL
            );
            check(level.getBlockEntity(jetPos) instanceof PlasmaJetsBlockEntity,
                "plasma jet block entity was not created");
            PlasmaJetsBlockEntity jet = (PlasmaJetsBlockEntity) level.getBlockEntity(jetPos);
            EnhancedPlasmaJets.setEnhanced(jet, true);
            EnhancedPlasmaJets.setUsesLayeredFuel(jet, true);
            player.snapTo(jetPos.getBottomCenter());
            player.clearFire();
            player.invulnerableTime = 0;
            player.setHealth(100.0F);
            PlasmaJetsBlockEntity.tick(level, jetPos, level.getBlockState(jetPos), jet);
            checkHealth(player.getHealth(), 68.0F, "enhanced plasma jet");
            helper.succeed();
        });
    }

    @GameTest(timeoutTicks = 20)
    @EmptyTemplate("11x12x15")
    @TestHolder(description = "普通和强化喷流紧贴大锅时，按磁铁配置加热最多四层完整管壁")
    static void plasmaJetsHeatTubeUpToLargeCauldron(ExtendedGameTestHelper helper) {
        helper.runAfterDelay(1, () -> {
            for (boolean enhanced : List.of(false, true)) {
                int x = enhanced ? 7 : 3;
                checkJetUnderLargeCauldron(helper, new BlockPos(x, 2, 3), enhanced, false, 4);
                checkJetUnderLargeCauldron(helper, new BlockPos(x, 2, 7), enhanced, true, 4);
                checkJetUnderLargeCauldron(helper, new BlockPos(x, 2, 11), enhanced, true, 5);
            }
            helper.succeed();
        });
    }

    @GameTest(timeoutTicks = 20)
    @EmptyTemplate("17x14x13")
    @TestHolder(description = "油汽覆盖的等离子喷流能沿完整管壁升高一半，同样的外部喷流保持原高度")
    static void oilExtendsPlasmaJets(ExtendedGameTestHelper helper) {
        var level = helper.getLevel();
        var source = placeLargeCauldron(helper, new BlockPos(4, 2, 6));
        var context = new VaporizationContext(level, new LargeCauldronVaporHost(source));
        CondenserTowerProcess.releaseEscapingVapor(context, new VaporStack(CondenserGas.GASEOUS_PLASTIC_OIL, 40), FluidStack.EMPTY);
        int height = AnvilCraft.CONFIG.machines.plasmaJets.maxTubeHeight;
        for (boolean inside : List.of(true, false)) {
            BlockPos fuel = helper.absolutePos(new BlockPos(inside ? 8 : 13, 2, 6));
            level.setBlockAndUpdate(fuel.below(), ModBlocks.HEATER.getDefaultState().setValue(HeaterBlock.OVERLOAD, false));
            level.setBlockAndUpdate(fuel, ModBlocks.FIRE_CAULDRON.get().fullFilled());
            for (int layer = 1; layer <= height * 2; layer++) {
                for (Direction side : Direction.Plane.HORIZONTAL) {
                    level.setBlockAndUpdate(fuel.above(layer).relative(side), ModBlocks.TUNGSTEN_BLOCK.getDefaultState());
                }
            }
            check(PlasmaJetsBlock.trySpawn(fuel.above(), level), "完整管壁内未能启动喷流");
            int expected = inside ? height + Math.ceilDiv(height, 2) : height;
            for (int layer = 1; layer <= expected + 1; layer++) {
                var pos = fuel.above(layer);
                if (!(level.getBlockEntity(pos) instanceof PlasmaJetsBlockEntity jet)) {
                    throw new PlasticraftTestFailure("喷流提前停止，位于油汽内 " + inside + "，目标层 " + layer);
                }
                PlasmaJetsBlockEntity.tick(level, pos, level.getBlockState(pos), jet);
            }
            check(level.getBlockState(fuel.above(expected + 1)).is(ModBlocks.PLASMA_JETS), "喷流越过了对应环境的高度限制");
        }
        helper.succeed();
    }

    private static void checkJetUnderLargeCauldron(
        ExtendedGameTestHelper helper,
        BlockPos base,
        boolean enhanced,
        boolean magnetic,
        int height
    ) {
        Level level = helper.getLevel();
        BlockPos fuel = helper.absolutePos(base);
        String source = (enhanced ? "强化喷流" : "普通喷流") + height + "层" + (magnetic ? "磁铁管壁" : "普通管壁");
        level.setBlockAndUpdate(fuel.below(), ModBlocks.HEATER.getDefaultState().setValue(HeaterBlock.OVERLOAD, false));
        level.setBlockAndUpdate(fuel, enhanced
            ? PlasticraftBlocks.HIGH_HEAT_FUEL_CAULDRON.get().fullFilled().setValue(HighHeatFuelCauldronBlock.IGNITED, true)
            : ModBlocks.FIRE_CAULDRON.get().fullFilled());
        for (int layer = 1; layer <= 4; layer++) {
            BlockPos center = fuel.above(layer);
            for (Direction side : Direction.Plane.HORIZONTAL) {
                level.setBlockAndUpdate(center.relative(side), magnetic && side.getAxis() == Direction.Axis.X
                    ? ModBlocks.MAGNET_BLOCK.getDefaultState()
                    : ModBlocks.TUNGSTEN_BLOCK.getDefaultState());
            }
        }
        placeLargeCauldron(helper, base.above(height + 1));
        check(PlasmaJetsBlock.trySpawn(fuel.above(), level), source + "未启动");
        for (int layer = 1; layer <= height; layer++) {
            BlockPos pos = fuel.above(layer);
            if (!(level.getBlockEntity(pos) instanceof PlasmaJetsBlockEntity jet)) {
                throw new PlasticraftTestFailure(source + "未到达第" + layer + "层");
            }
            PlasmaJetsBlockEntity.tick(level, pos, level.getBlockState(pos), jet);
        }
        HeaterManager.getInstance(level).tick();
        Block expected = enhanced ? ModBlocks.INCANDESCENT_TUNGSTEN_BLOCK.get() : ModBlocks.GLOWING_TUNGSTEN_BLOCK.get();
        for (int layer = 1; layer <= 4; layer++) {
            BlockPos wall = fuel.above(layer).north();
            check(level.getBlockState(wall).is(expected), source + "第" + layer + "层钨块未达到目标温度");
            check(level.getBlockEntity(wall) instanceof HeatableBlockEntity heated && heated.getDuration() == (magnetic ? 20 : 2),
                source + "第" + layer + "层钨块加热速率错误");
        }
        BlockPos top = fuel.above(height);
        if (height == 4) {
            level.removeBlock(top.east(), false);
            level.setBlockAndUpdate(top.north(), ModBlocks.TUNGSTEN_BLOCK.getDefaultState());
        } else {
            for (Direction side : Direction.Plane.HORIZONTAL) {
                level.setBlockAndUpdate(top.relative(side), ModBlocks.TUNGSTEN_BLOCK.getDefaultState());
            }
        }
        HeaterManager.getInstance(level).tick();
        check(level.getBlockState(top.north()).is(ModBlocks.TUNGSTEN_BLOCK.get()),
            source + (height == 4 ? "缺一面时仍加热顶层" : "超过高度上限仍加热第五层"));
    }

    @GameTest(timeoutTicks = 20)
    @EmptyTemplate("11x8x11")
    @TestHolder(description = "Enhanced plasma jets heat blocks to incandescent while ordinary jets stop at glowing")
    static void enhancedPlasmaJetReachesIncandescentTemperature(ExtendedGameTestHelper helper) {
        Level level = helper.getLevel();
        HeatingJet ordinary = placeHeatingJet(
            helper,
            new BlockPos(3, 2, 5),
            ModBlocks.FIRE_CAULDRON.get().fullFilled()
        );
        HeatingJet enhanced = placeHeatingJet(
            helper,
            new BlockPos(7, 2, 5),
            PlasticraftBlocks.HIGH_HEAT_FUEL_CAULDRON.get().fullFilled()
                .setValue(HighHeatFuelCauldronBlock.IGNITED, true)
        );

        PlasmaJetsBlockEntity.tick(
            level,
            ordinary.entity().getBlockPos(),
            ordinary.entity().getBlockState(),
            ordinary.entity()
        );
        PlasmaJetsBlockEntity.tick(
            level,
            enhanced.entity().getBlockPos(),
            enhanced.entity().getBlockState(),
            enhanced.entity()
        );
        HeaterManager.getInstance(level).tick();

        check(
            level.getBlockState(ordinary.heatablePos())
                .is(ModBlocks.GLOWING_NETHERITE_BLOCK.get()),
            "ordinary plasma jet heated a heatable block beyond glowing"
        );
        check(
            level.getBlockState(enhanced.heatablePos())
                .is(ModBlocks.INCANDESCENT_NETHERITE_BLOCK.get()),
            "enhanced plasma jet did not heat a heatable block to incandescent"
        );
        check(
            level.getBlockEntity(enhanced.heatablePos()) instanceof HeatableBlockEntity heatable
                && heatable.getDuration() == 2,
            "enhanced plasma jet stacked its ordinary and enhanced heating rates"
        );
        helper.succeed();
    }

    @GameTest(timeoutTicks = 20)
    @EmptyTemplate(value = "9x5x7", floor = true)
    @TestHolder(description = "Entity and bonded resin cauldrons simulate oil fuel without consumption and execute exact transactions")
    static void resinCauldronFuelConsumptionIsTransactional(ExtendedGameTestHelper helper) {
        Level level = helper.getLevel();
        int amount = AnvilCraft.CONFIG.machines.plasmaJets.fishTankConsumeAmount;
        int duration = AnvilCraft.CONFIG.machines.plasmaJets.fishTankExtraDuration;
        for (boolean bondedForm : new boolean[]{false, true}) {
            String form = bondedForm ? "bonded cauldron" : "entity cauldron";
            BlockPos pos = helper.absolutePos(new BlockPos(bondedForm ? 6 : 2, 2, 3));
            HardenedResinCauldronEntity cauldron = new HardenedResinCauldronEntity(
                PlasticraftEntities.HARDEND_RESIN_CAULDRON.get(),
                level,
                pos.getBottomCenter(),
                PlasticraftBlocks.HARDEND_RESIN_CAULDRON.get().defaultBlockState(),
                PlasticraftBlocks.HARDEND_RESIN_CAULDRON.asStack(),
                PlasticEntityOrientation.DEFAULT
            );
            IFluidHandler handler;
            if (bondedForm) {
                level.setBlock(pos, cauldron.getDisplayState().setValue(AbstractPlasticEntityBlock.BONDED, true),
                    Block.UPDATE_ALL);
                check(level.getBlockEntity(pos) instanceof BondedEntityBlockEntity,
                    "fuel test did not create the bonded cauldron");
                BondedEntityBlockEntity bonded = (BondedEntityBlockEntity) level.getBlockEntity(pos);
                check(bonded.initialize(cauldron, cauldron.getDisplayState(), Direction.UP,
                    PlasticEntityOrientation.DEFAULT, true), "fuel test could not initialize the bonded cauldron");
                handler = PlasticraftTestData.fluids(bonded.getFluidHandler());
            } else {
                cauldron.setNoGravity(true);
                check(level.addFreshEntity(cauldron), "fuel test could not spawn the entity cauldron");
                handler = PlasticraftTestData.fluids(cauldron.getFluidHandler());
            }
            int initialAmount = Math.min(HardenedResinCauldronEntity.CAPACITY, amount * 2);
            check(handler.fill(new FluidStack(ModFluids.OIL.get(), initialAmount), IFluidHandler.FluidAction.EXECUTE)
                    == initialAmount, form + " could not store the fuel test oil");
            FluidStack beforeSimulation = handler.getFluidInTank(0).copy();
            check(PlasmaJetAddonFuels.RESIN_CAULDRON.tryConsumeOnce(level, pos, true).orElse(-1) == duration,
                form + " simulated fuel with the wrong burn duration");
            check(FluidStack.matches(beforeSimulation, handler.getFluidInTank(0)),
                form + " simulation consumed oil");
            check(PlasmaJetAddonFuels.RESIN_CAULDRON.tryConsumeOnce(level, pos, false).orElse(-1) == duration,
                form + " executed fuel with the wrong burn duration");
            check(handler.getFluidInTank(0).getAmount() == initialAmount - amount,
                form + " execution consumed the wrong amount of oil");
            handler.drain(Integer.MAX_VALUE, IFluidHandler.FluidAction.EXECUTE);
            handler.fill(new FluidStack(ModFluids.OIL.get(), amount - 1), IFluidHandler.FluidAction.EXECUTE);
            FluidStack insufficient = handler.getFluidInTank(0).copy();
            for (boolean simulate : new boolean[]{true, false}) {
                check(PlasmaJetAddonFuels.RESIN_CAULDRON.tryConsumeOnce(level, pos, simulate).isEmpty()
                        && FluidStack.matches(insufficient, handler.getFluidInTank(0)),
                    form + " accepted or consumed insufficient oil while simulate=" + simulate);
            }
            handler.drain(Integer.MAX_VALUE, IFluidHandler.FluidAction.EXECUTE);
            handler.fill(new FluidStack(Fluids.WATER, amount), IFluidHandler.FluidAction.EXECUTE);
            FluidStack nonFuel = handler.getFluidInTank(0).copy();
            for (boolean simulate : new boolean[]{true, false}) {
                check(PlasmaJetAddonFuels.RESIN_CAULDRON.tryConsumeOnce(level, pos, simulate).isEmpty()
                        && FluidStack.matches(nonFuel, handler.getFluidInTank(0)),
                    form + " accepted or consumed non-oil fluid while simulate=" + simulate);
            }
        }
        helper.succeed();
    }

    private static HeatingJet placeHeatingJet(
        ExtendedGameTestHelper helper,
        BlockPos relativeCauldronPos,
        BlockState cauldronState
    ) {
        Level level = helper.getLevel();
        BlockPos cauldronPos = helper.absolutePos(relativeCauldronPos);
        BlockPos tubeCenter = cauldronPos.above();
        BlockPos jetPos = tubeCenter.above();
        level.setBlock(
            cauldronPos.below(),
            ModBlocks.HEATER.getDefaultState()
                .setValue(HeaterBlock.OVERLOAD, false),
            Block.UPDATE_ALL
        );
        level.setBlock(cauldronPos, cauldronState, Block.UPDATE_ALL);
        for (Direction direction : Direction.Plane.HORIZONTAL) {
            level.setBlock(tubeCenter.relative(direction), Blocks.STONE.defaultBlockState(), Block.UPDATE_ALL);
        }
        BlockPos heatablePos = tubeCenter.north();
        level.setBlock(heatablePos, Blocks.NETHERITE_BLOCK.defaultBlockState(), Block.UPDATE_ALL);
        BlockState jetState = ModBlocks.PLASMA_JETS.getDefaultState();
        level.setBlock(jetPos, jetState, Block.UPDATE_ALL);
        check(level.getBlockEntity(jetPos) instanceof PlasmaJetsBlockEntity,
            "heating test did not create a plasma jet block entity");
        PlasmaJetsBlockEntity jet = (PlasmaJetsBlockEntity) level.getBlockEntity(jetPos);
        jet.setDuration(100);
        jet.getTubeWalls().add(TubeWallLayer.of(tubeCenter));
        return new HeatingJet(jet, heatablePos);
    }

    private record HeatingJet(PlasmaJetsBlockEntity entity, BlockPos heatablePos) {
    }

    private static LargeCauldronBlockEntity placeLargeCauldron(
        ExtendedGameTestHelper helper,
        BlockPos relativeBase
    ) {
        Level level = helper.getLevel();
        LargeCauldronBlock block = ModBlocks.LARGE_CAULDRON.get();
        BlockPos base = helper.absolutePos(relativeBase);
        BlockState state = block.defaultBlockState();
        level.setBlock(base, state, Block.UPDATE_ALL);
        block.setPlacedBy(level, base, state, null, ItemStack.EMPTY);
        check(level.getBlockEntity(base.above()) instanceof LargeCauldronBlockEntity,
            "large cauldron main block entity was not created");
        return (LargeCauldronBlockEntity) level.getBlockEntity(base.above());
    }

    private static void checkHealth(float actual, float expected, String source) {
        check(Math.abs(actual - expected) < 0.0001F,
            source + " left target at " + actual + " health instead of " + expected);
    }

    private static void check(boolean condition, String message) {
        if (!condition) throw new PlasticraftTestFailure(message);
    }
}
