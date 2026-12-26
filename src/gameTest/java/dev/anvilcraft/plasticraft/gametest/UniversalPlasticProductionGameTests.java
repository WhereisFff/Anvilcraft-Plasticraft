package dev.anvilcraft.plasticraft.gametest;

import dev.anvilcraft.plasticraft.AnvilcraftPlasticraft;
import dev.anvilcraft.plasticraft.block.UniversalPlasticMeltCauldronBlock;
import dev.anvilcraft.plasticraft.entity.HardenedResinAnvilEntity;
import dev.anvilcraft.plasticraft.entity.HardenedResinCauldronEntity;
import dev.anvilcraft.plasticraft.entity.PlasticEntityOrientation;
import dev.anvilcraft.plasticraft.init.block.PlasticraftBlocks;
import dev.anvilcraft.plasticraft.init.block.PlasticraftFluids;
import dev.anvilcraft.plasticraft.init.entity.PlasticraftEntities;
import dev.anvilcraft.plasticraft.init.item.PlasticraftItems;
import dev.anvilcraft.plasticraft.item.PlasticMeltColor;
import dev.anvilcraft.plasticraft.material.PlasticMaterial;
import dev.anvilcraft.plasticraft.network.PlasticOilCatalysisSyncPacket;
import dev.anvilcraft.plasticraft.recipe.CondenserTowerProcess;
import dev.dubhe.anvilcraft.api.event.AnvilEvent;
import dev.dubhe.anvilcraft.api.fluid.LargeCauldronFluidHandler;
import dev.dubhe.anvilcraft.block.LargeCauldronBlock;
import dev.dubhe.anvilcraft.block.cauldron.Layered4LevelCauldronBlock;
import dev.dubhe.anvilcraft.block.entity.BurningHeaterBlockEntity;
import dev.dubhe.anvilcraft.block.entity.LargeCauldronBlockEntity;
import dev.dubhe.anvilcraft.block.state.Cube3x3PartHalf;
import dev.dubhe.anvilcraft.block.state.GiantAnvilCube;
import dev.dubhe.anvilcraft.block.workstation.GiantAnvilBlock;
import dev.dubhe.anvilcraft.init.block.ModBlocks;
import dev.dubhe.anvilcraft.init.block.ModFluids;
import dev.dubhe.anvilcraft.init.item.ModItems;
import dev.dubhe.anvilcraft.recipe.FluidMixingRecipe;
import io.netty.buffer.Unpooled;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.item.FallingBlockEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.network.connection.ConnectionType;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.items.IItemHandler;
import net.neoforged.neoforge.transfer.fluid.FluidResource;
import net.neoforged.neoforge.transfer.transaction.Transaction;
import net.neoforged.testframework.annotation.TestHolder;
import net.neoforged.testframework.gametest.EmptyTemplate;
import net.neoforged.testframework.gametest.ExtendedGameTestHelper;
import net.neoforged.testframework.gametest.GameTest;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/** TODO-00 中保留塑料粒的生产路径及珠宝商交易回归测试。 */
public final class UniversalPlasticProductionGameTests {
    private static final int BUCKET = 1_000;
    private static final int GRANULES = 16;
    private static final int JEWELER_GRANULE_COST = 8;
    private static final int JEWELER_EMERALD_PAYMENT = 2;

    private UniversalPlasticProductionGameTests() {
    }

    @GameTest(timeoutTicks = 500)
    @EmptyTemplate("17x6x14")
    @TestHolder(description = "Cold oil accepts resin materials and recursively crafted processors without consuming catalysts")
    static void resinItemsAndProcessorProductsCatalyzeColdOil(ExtendedGameTestHelper helper) {
        List<ItemStack> catalysts = List.of(
            ModItems.RESIN.asStack(),
            ModItems.HARDEND_RESIN.asStack(),
            ModBlocks.RESIN_BLOCK.asStack(),
            PlasticraftItems.LIQUID_HIGH_VISCOSITY_RESIN_BUCKET.asStack(),
            PlasticraftBlocks.HIGH_VISCOSITY_RESIN_BLOCK.asStack(),
            PlasticraftBlocks.RESIN_ANVIL.asStack(),
            PlasticraftBlocks.HARDEND_RESIN_ANVIL.asStack(),
            PlasticraftBlocks.HARDEND_RESIN_CAULDRON.asStack(),
            PlasticraftItems.RESIN_ANVIL_HAMMER.asStack(),
            ModItems.PROCESSOR.asStack(),
            ModBlocks.SMART_BLOCK_PLACER.asStack(),
            ModBlocks.STRUCTURE_SCANNER.asStack(),
            PlasticraftBlocks.PLASTIC_MOLDING_CHAMBER.asStack(),
            ModItems.CAPACITOR.asStack(),
            Items.COMPARATOR.getDefaultInstance()
        );
        List<BlockPos> positions = new ArrayList<>();
        for (int index = 0; index < catalysts.size(); index++) {
            BlockPos pos = new BlockPos(2 + index % 4 * 3, 2, 2 + index / 4 * 3);
            positions.add(pos);
            helper.setBlock(pos.below(), Blocks.ICE);
            helper.setBlock(pos, PlasticraftBlocks.PLASTIC_OIL_CAULDRON.getDefaultState()
                .setValue(Layered4LevelCauldronBlock.LEVEL, 3));
            spawnCatalyst(helper, pos, catalysts.get(index).copy());
        }
        BlockPos copperPos = new BlockPos(14, 2, 11);
        helper.setBlock(copperPos.below(), Blocks.ICE);
        helper.setBlock(copperPos, PlasticraftBlocks.PLASTIC_OIL_CAULDRON.getDefaultState());
        spawnCatalyst(helper, copperPos, Items.COPPER_INGOT.getDefaultInstance());

        helper.runAfterDelay(450, () -> {
            for (int index = 0; index < catalysts.size(); index++) {
                BlockPos pos = positions.get(index);
                ItemStack catalyst = catalysts.get(index);
                BlockState result = helper.getBlockState(pos);
                check(result.is(PlasticMaterial.ELASTIC.meltCauldron()),
                    "cold resin catalyst failed to produce elastic melt: " + catalyst.getItem());
                check(result.getValue(Layered4LevelCauldronBlock.LEVEL) == 3,
                    "elastic catalysis changed the oil amount for " + catalyst.getItem());
                int retained = helper.getLevel().getEntitiesOfClass(
                    ItemEntity.class,
                    new AABB(helper.absolutePos(pos)),
                    item -> item.getItem().is(catalyst.getItem())
                ).stream().mapToInt(item -> item.getItem().getCount()).sum();
                check(retained == catalyst.getCount(), "elastic catalysis consumed " + catalyst.getItem());
            }
            check(helper.getBlockState(copperPos).is(PlasticraftBlocks.PLASTIC_OIL_CAULDRON.get()),
                "resin processing incorrectly turned basic copper into a resin catalyst");
            helper.succeed();
        });
    }

    @GameTest(timeoutTicks = 520)
    @EmptyTemplate("5x6x5")
    @TestHolder(description = "树脂锅仅在底部寒冷时催化自身塑料油，并保持流体数量")
    static void resinContainersCatalyzeTheirOwnOilOnlyOverCold(ExtendedGameTestHelper helper) {
        BlockPos cauldronPos = new BlockPos(2, 2, 2);
        helper.setBlock(cauldronPos.below(), Blocks.STONE);
        HardenedResinCauldronEntity cauldron = spawnCauldron(helper, cauldronPos);
        check(PlasticraftTestData.fluids(cauldron.getFluidHandler()).fill(
            new FluidStack(PlasticraftFluids.PLASTIC_OIL.get(), 750), IFluidHandler.FluidAction.EXECUTE
        ) == 750, "树脂锅未接受自催化所需的塑料油");

        helper.startSequence()
            .thenExecuteAfter(40, () -> {
                check(PlasticraftTestData.fluids(cauldron.getFluidHandler()).getFluidInTank(0).is(PlasticraftFluids.PLASTIC_OIL.get()),
                    "树脂锅在底部不寒冷时催化了塑料油");
                helper.setBlock(cauldronPos.below(), Blocks.ICE);
            })
            .thenExecuteAfter(120, () -> {
                check(PlasticraftTestData.fluids(cauldron.getFluidHandler()).getFluidInTank(0).is(PlasticraftFluids.PLASTIC_OIL.get()),
                    "树脂锅在催化所需时间前完成了反应");
            })
            .thenExecuteAfter(310, () -> {
                FluidStack result = PlasticraftTestData.fluids(cauldron.getFluidHandler()).getFluidInTank(0);
                check(result.is(PlasticMaterial.ELASTIC.melt()) && result.getAmount() == 750,
                    "树脂锅自催化未生成等量弹性塑料熔体");
            })
            .thenSucceed();
    }

    @GameTest(timeoutTicks = 840)
    @EmptyTemplate("10x6x8")
    @TestHolder(description = "移动和读档保留原锅的催化进度，同址新锅和换量后的油必须独立催化")
    static void resinCatalysisFollowsContainer(ExtendedGameTestHelper helper) {
        BlockPos origin = new BlockPos(2, 2, 2);
        BlockPos moved = origin.east(3);
        BlockPos resized = origin.south(3);
        for (BlockPos pos : List.of(origin, moved, resized)) {
            helper.setBlock(pos.below(), Blocks.ICE);
        }
        var old = spawnCauldron(helper, origin);
        var second = spawnCauldron(helper, resized);
        var oil = new FluidStack(PlasticraftFluids.PLASTIC_OIL.get(), 750);
        var secondTank = PlasticraftTestData.fluids(second.getFluidHandler());
        helper.assertTrue(PlasticraftTestData.fluids(old.getFluidHandler()).fill(oil, IFluidHandler.FluidAction.EXECUTE) == 750
            && secondTank.fill(oil, IFluidHandler.FluidAction.EXECUTE) == 750, "准备塑料油失败");
        helper.runAfterDelay(350, () -> {
            var progress = old.getCatalysisProgress();
            helper.assertTrue(progress != null, "未记录实体锅反应进度");
            var packet = new PlasticOilCatalysisSyncPacket(
                old.blockPosition(), Optional.of(old.getUUID()), Optional.of(progress.reaction()),
                0.875f, 0.0025f, helper.getLevel().getGameTime());
            var buffer = new RegistryFriendlyByteBuf(Unpooled.buffer(), helper.getLevel().registryAccess(), ConnectionType.NEOFORGE);
            try {
                PlasticOilCatalysisSyncPacket.STREAM_CODEC.encode(buffer, packet);
                var decoded = PlasticOilCatalysisSyncPacket.STREAM_CODEC.decode(buffer);
                var reaction = decoded.reaction().orElseThrow();
                helper.assertTrue(decoded.owner().equals(packet.owner()) && reaction.matches(0, oil) && !reaction.matches(1, oil)
                    && reaction.result().is(PlasticMaterial.ELASTIC.melt()) && reaction.result().getAmount() == oil.getAmount()
                    && decoded.progress() == packet.progress() && decoded.progressPerTick() == packet.progressPerTick()
                    && !buffer.isReadable(),
                    "催化同步包丢失锅标识、反应层、进度或实际产物");
            } finally {
                buffer.release();
            }
            var saved = PlasticraftTestData.save(old);
            old.discard();
            var loaded = new HardenedResinCauldronEntity(PlasticraftEntities.HARDEND_RESIN_CAULDRON.get(), helper.getLevel());
            PlasticraftTestData.read(loaded.registryAccess(), saved, loaded::load);
            loaded.setPos(loaded.position().add(3, 0, 0));
            helper.assertTrue(helper.getLevel().addFreshEntity(loaded), "无法在移动后恢复原锅");
            var fresh = spawnCauldron(helper, origin);
            var freshTank = PlasticraftTestData.fluids(fresh.getFluidHandler());
            helper.assertTrue(freshTank.fill(oil, IFluidHandler.FluidAction.EXECUTE) == 750, "新锅加入同量油失败");
            helper.assertTrue(secondTank.drain(150, IFluidHandler.FluidAction.EXECUTE).getAmount() == 150, "修改另一锅的油量失败");
            helper.startSequence()
                .thenExecuteAfter(70, () -> {
                    helper.assertTrue(FluidStack.matches(freshTank.getFluidInTank(0), oil), "新锅继承了旧锅的催化进度");
                    helper.assertTrue(FluidStack.matches(secondTank.getFluidInTank(0), oil.copyWithAmount(600)), "更改油量后沿用了旧进度");
                    var result = PlasticraftTestData.fluids(loaded.getFluidHandler()).getFluidInTank(0);
                    helper.assertTrue(result.is(PlasticMaterial.ELASTIC.melt()) && result.getAmount() == 750, "原锅移动或读档时丢失催化进度");
                })
                .thenExecuteAfter(350, () -> {
                    helper.assertTrue(freshTank.getFluidInTank(0).is(PlasticMaterial.ELASTIC.melt()), "新锅未能完成独立反应");
                    var result = secondTank.getFluidInTank(0);
                    helper.assertTrue(result.is(PlasticMaterial.ELASTIC.melt()) && result.getAmount() == 600, "更改油量后不能重新反应");
                })
                .thenSucceed();
        });
    }

    @GameTest(timeoutTicks = 820)
    @EmptyTemplate("5x6x5")
    @TestHolder(description = "普通锅更换熔体颜色后独立催化，仍按新颜色产出")
    static void catalysisChecksInputColor(ExtendedGameTestHelper helper) {
        BlockPos pos = new BlockPos(2, 2, 2);
        helper.setBlock(pos.below(), Blocks.ICE);
        helper.setBlock(pos, universalMeltCauldron(DyeColor.CYAN));
        spawnCatalyst(helper, pos, ModItems.ROYAL_STEEL_INGOT.asStack());
        helper.startSequence()
            .thenExecuteAfter(350, () -> helper.setBlock(pos, universalMeltCauldron(DyeColor.RED)))
            .thenExecuteAfter(70, () -> helper.assertTrue(helper.getBlockState(pos).is(PlasticMaterial.UNIVERSAL.meltCauldron()),
                "新颜色继承了原熔体的反应进度"))
            .thenExecuteAfter(350, () -> {
                var result = helper.getBlockState(pos);
                helper.assertTrue(result.is(PlasticMaterial.ENGINEERING.meltCauldron())
                    && result.getValue(UniversalPlasticMeltCauldronBlock.COLOR) == DyeColor.RED, "更换颜色后未按新原料完成反应");
            })
            .thenSucceed();
    }

    @GameTest(timeoutTicks = 865)
    @EmptyTemplate("12x7x6")
    @TestHolder(description = "普通锅拆换或切换产物后重新催化，暂时移走冷源仍保留进度")
    static void catalysisDistinguishesReplacementFromPause(ExtendedGameTestHelper helper) {
        var replaced = new BlockPos(2, 2, 2);
        var paused = replaced.east(3);
        var rerouted = replaced.east(6);
        var original = universalMeltCauldron(DyeColor.BLUE);
        for (var pos : List.of(replaced, paused)) {
            helper.setBlock(pos.below(), Blocks.BLUE_ICE);
            helper.setBlock(pos, original);
            spawnCatalyst(helper, pos, ModItems.ROYAL_STEEL_INGOT.asStack());
        }
        helper.setBlock(rerouted.below(), Blocks.BLUE_ICE);
        helper.setBlock(rerouted, PlasticraftBlocks.PLASTIC_OIL_CAULDRON.get().fullFilled());
        spawnCatalyst(helper, rerouted, ModItems.RESIN.asStack());
        spawnCatalyst(helper, rerouted, ModItems.ROYAL_STEEL_INGOT.asStack());
        helper.startSequence()
            .thenExecuteAfter(350, () -> {
                helper.setBlock(replaced, Blocks.AIR);
                helper.setBlock(replaced, original);
                helper.setBlock(paused.below(), Blocks.STONE);
                helper.setBlock(rerouted.below(), ModBlocks.BURNING_HEATER.getDefaultState());
                var heater = (BurningHeaterBlockEntity) helper.getLevel().getBlockEntity(helper.absolutePos(rerouted.below()));
                helper.assertTrue(heater != null && IItemHandler.of(heater.getItemHandler())
                    .insertItem(0, Items.LAVA_BUCKET.getDefaultInstance(), false).isEmpty(), "无法给加热器添加燃料");
            })
            .thenExecuteAfter(80, () -> {
                helper.assertTrue(helper.getBlockState(replaced) == original, "同址新锅继承了旧反应");
                helper.assertTrue(helper.getBlockState(paused) == original, "没有冷源时仍然推进催化");
                helper.assertTrue(helper.getBlockState(rerouted).is(PlasticraftBlocks.PLASTIC_OIL_CAULDRON.get()), "切换路线后保留了旧进度");
                helper.setBlock(paused.below(), Blocks.BLUE_ICE);
            })
            .thenExecuteAfter(70, () -> helper.assertTrue(helper.getBlockState(paused).is(PlasticMaterial.ENGINEERING.meltCauldron()),
                "重新提供冷源后未继续原反应"))
            .thenExecuteAfter(300, () -> {
                helper.assertTrue(helper.getBlockState(replaced).is(PlasticMaterial.ENGINEERING.meltCauldron()), "新锅未完成独立反应");
                helper.assertTrue(helper.getBlockState(rerouted).is(PlasticMaterial.UNIVERSAL.meltCauldron()), "改变路线后未产出通用熔体");
            })
            .thenSucceed();
    }

    @GameTest(timeoutTicks = 520)
    @EmptyTemplate("5x6x5")
    @TestHolder(description = "Royal steel converts universal melt only while the block below is cold")
    static void royalSteelEngineeringCatalysisRequiresColdBelow(ExtendedGameTestHelper helper) {
        BlockPos cauldronPos = new BlockPos(2, 2, 2);
        helper.setBlock(cauldronPos.below(), Blocks.STONE);
        helper.setBlock(cauldronPos, universalMeltCauldron(DyeColor.CYAN));
        spawnCatalyst(helper, cauldronPos, ModItems.ROYAL_STEEL_INGOT.asStack());

        helper.startSequence()
            .thenExecuteAfter(40, () -> {
                check(
                    helper.getBlockState(cauldronPos).is(PlasticraftBlocks.UNIVERSAL_PLASTIC_MELT_CAULDRON.get()),
                    "royal steel reacted without cold below"
                );
                helper.setBlock(cauldronPos.below(), Blocks.ICE);
            })
            .thenExecuteAfter(430, () -> {
                BlockState result = helper.getBlockState(cauldronPos);
                check(result.is(PlasticraftBlocks.ENGINEERING_PLASTIC_MELT_CAULDRON.get()),
                    "royal steel did not produce engineering melt over cold");
                check(result.getValue(UniversalPlasticMeltCauldronBlock.COLOR)
                    == DyeColor.CYAN, "royal-steel catalysis lost the melt colour");
            })
            .thenSucceed();
    }

    @GameTest(timeoutTicks = 860)
    @EmptyTemplate("5x6x5")
    @TestHolder(description = "Frost metal converts universal melt without a cold block")
    static void frostMetalEngineeringCatalysisNeedsNoCold(ExtendedGameTestHelper helper) {
        BlockPos cauldronPos = new BlockPos(2, 2, 2);
        helper.setBlock(cauldronPos.below(), Blocks.STONE);
        helper.setBlock(cauldronPos, universalMeltCauldron(DyeColor.MAGENTA));
        spawnCatalyst(helper, cauldronPos, ModItems.FROST_METAL_INGOT.asStack());

        helper.startSequence()
            .thenExecuteAfter(820, () -> {
                BlockState result = helper.getBlockState(cauldronPos);
                check(result.is(PlasticraftBlocks.ENGINEERING_PLASTIC_MELT_CAULDRON.get()),
                    "frost metal did not produce engineering melt without cold");
                check(result.getValue(UniversalPlasticMeltCauldronBlock.COLOR)
                    == DyeColor.MAGENTA, "frost-metal catalysis lost the melt colour");
            })
            .thenSucceed();
    }

    @GameTest(timeoutTicks = 940)
    @EmptyTemplate("5x6x5")
    @TestHolder(description = "Frost metal continues directly from heated plastic oil to engineering melt")
    static void frostMetalCatalysisContinuesAcrossBothStages(ExtendedGameTestHelper helper) {
        BlockPos cauldronPos = new BlockPos(2, 2, 2);
        helper.setBlock(cauldronPos.below(), ModBlocks.BURNING_HEATER.getDefaultState());
        check(
            helper.getLevel().getBlockEntity(helper.absolutePos(cauldronPos.below())) instanceof BurningHeaterBlockEntity heater
                && IItemHandler.of(heater.getItemHandler()).insertItem(0, Items.LAVA_BUCKET.getDefaultInstance(), false).isEmpty(),
            "failed to fuel the burning heater"
        );
        helper.setBlock(
            cauldronPos,
            PlasticraftBlocks.PLASTIC_OIL_CAULDRON.get().defaultBlockState()
                .setValue(Layered4LevelCauldronBlock.LEVEL, 4)
        );
        for (ItemStack catalyst : List.of(
            ModItems.FROST_METAL_INGOT.asStack(),
            ModItems.FROST_METAL_NUGGET.asStack(),
            ModItems.FROST_METAL_PICKAXE.asStack(),
            ModItems.FROST_METAL_AXE.asStack(),
            ModItems.FROST_METAL_SHOVEL.asStack(),
            ModItems.FROST_METAL_HOE.asStack(),
            ModItems.FROST_METAL_SWORD.asStack(),
            ModItems.FROST_ANVIL_HAMMER.asStack()
        )) {
            spawnCatalyst(helper, cauldronPos, catalyst);
        }

        helper.startSequence()
            .thenExecuteAfter(450, () -> {
                BlockState intermediate = helper.getBlockState(cauldronPos);
                check(
                    intermediate.is(PlasticraftBlocks.UNIVERSAL_PLASTIC_MELT_CAULDRON.get()),
                    "frost catalysts did not finish the plastic-oil stage; found " + intermediate
                );
            })
            .thenExecuteAfter(450, () -> {
                BlockState result = helper.getBlockState(cauldronPos);
                check(
                    result.is(PlasticraftBlocks.ENGINEERING_PLASTIC_MELT_CAULDRON.get()),
                    "frost catalysts did not continue through both reaction stages; found " + result
                );
            })
            .thenSucceed();
    }

    private static FluidMixingRecipe fluidMixingRecipe(ExtendedGameTestHelper helper, String name) {
        RecipeHolder<?> holder = helper.getLevel().recipeAccess()
            .byKey(ResourceKey.create(Registries.RECIPE, AnvilcraftPlasticraft.of("fluid_mixing/" + name)))
            .orElseThrow(() -> helper.assertionException(name + " recipe was not loaded"));
        check(holder.value() instanceof FluidMixingRecipe, name + " did not load as fluid mixing");
        return (FluidMixingRecipe) holder.value();
    }

    private static void assertFluidMixingDefinition(
        FluidMixingRecipe recipe,
        Fluid coolant,
        String name,
        Level level
    ) {
        check(recipe.getFluidIngredients().size() == 2, name + " recipe has the wrong ingredient count");
        check(
            recipe.getFluidIngredients().stream().allMatch(ingredient -> ingredient.amount() == BUCKET),
            name + " recipe does not consume two one-bucket ingredients"
        );
        check(
            recipe.matches(new FluidMixingRecipe.Input(List.of(
                coloredMelt(BUCKET, DyeColor.BROWN),
                new FluidStack(coolant, BUCKET)
            )), level),
            name + " recipe rejected coloured melt and its coolant"
        );
        check(recipe.getItemResults().size() == 1, name + " recipe has the wrong result count");
        ItemStack result = recipe.getItemResults().getFirst();
        check(result.is(PlasticraftItems.UNIVERSAL_PLASTIC_GRANULE.get()), name + " recipe returns the wrong item");
        check(result.getCount() == GRANULES, name + " recipe returns the wrong granule count");
    }

    @GameTest(timeoutTicks = 20)
    @EmptyTemplate(value = "8x7x7", floor = true)
    @TestHolder(description = "普通炼药锅注入和分次抽取五种有色熔体时保留颜色，模拟不改变实际液位")
    static void coloredMeltCauldronTransfers(ExtendedGameTestHelper helper) {
        var level = helper.getLevel();
        var pos = helper.absolutePos(new BlockPos(3, 2, 3));
        for (var material : PlasticMaterial.values()) {
            level.setBlockAndUpdate(pos, Blocks.CAULDRON.defaultBlockState());
            var blue = new FluidStack(material.melt(), 1000);
            PlasticMeltColor.set(blue, DyeColor.BLUE);
            var empty = PlasticraftTestData.fluids(level.getCapability(Capabilities.Fluid.BLOCK, pos, Direction.DOWN));
            helper.assertTrue(empty != null && empty.fill(blue, IFluidHandler.FluidAction.SIMULATE) == 1000
                && level.getBlockState(pos).is(Blocks.CAULDRON), "模拟注入有色熔体改变了空锅");
            helper.assertTrue(empty.fill(blue, IFluidHandler.FluidAction.EXECUTE) == 1000, material.key() + "未装入空锅");
            var handler = PlasticraftTestData.fluids(level.getCapability(Capabilities.Fluid.BLOCK, pos, Direction.DOWN));
            helper.assertTrue(handler != null && FluidStack.matches(handler.getFluidInTank(0), blue), "空锅注入熔体后丢色");
            var top = level.getCapability(Capabilities.Fluid.BLOCK, pos, Direction.UP);
            try (var tx = Transaction.openRoot()) {
                helper.assertTrue(top != null && top.extract(FluidResource.of(blue), 250, tx) == 250, "顶部预扣失败");
                var side = level.getCapability(Capabilities.Fluid.BLOCK, pos, Direction.NORTH);
                helper.assertTrue(side != null && side.getAmountAsInt(0) == 750, "另一方向没有读取到本次暂存的液位");
            }
            helper.assertTrue(FluidStack.matches(handler.getFluidInTank(0), blue), "取消事务后熔体颜色或数量发生改变");
            var red = blue.copyWithAmount(250);
            PlasticMeltColor.set(red, DyeColor.RED);
            helper.assertTrue(top.isValid(0, FluidResource.of(red)), "锅内已有蓝色熔体时错误拒绝红色资源类型");
            helper.assertTrue(handler.drain(red, IFluidHandler.FluidAction.EXECUTE).isEmpty(), "管道按错误颜色抽出了熔体");
            helper.assertTrue(FluidStack.matches(handler.drain(250, IFluidHandler.FluidAction.EXECUTE), blue.copyWithAmount(250))
                && FluidStack.matches(handler.getFluidInTank(0), blue.copyWithAmount(750)), "部分抽取后输出或剩余熔体丢色");
            helper.assertTrue(handler.fill(red, IFluidHandler.FluidAction.EXECUTE) == 0, "混入了另一种颜色的熔体");
            helper.assertTrue(FluidStack.matches(handler.drain(blue, IFluidHandler.FluidAction.EXECUTE), blue.copyWithAmount(750))
                && level.getBlockState(pos).is(Blocks.CAULDRON), "排空后熔体数量或锅状态错误");
        }
        var pipe = level.getCapability(Capabilities.Fluid.BLOCK, pos, Direction.DOWN);
        var tintedWater = new FluidStack(Fluids.WATER, 1000);
        PlasticMeltColor.set(tintedWater, DyeColor.RED);
        var invalid = FluidResource.of(tintedWater);
        helper.assertTrue(pipe != null && !pipe.isValid(0, invalid) && pipe.getCapacityAsLong(0, invalid) == 0,
            "无法存储的带色水仍有正容量");
        try (var tx = Transaction.openRoot()) {
            helper.assertTrue(pipe.insert(FluidResource.of(Fluids.WATER), 1000, tx) == 1000, "未能预留一桶水");
            level.setBlockAndUpdate(pos, Blocks.STONE.defaultBlockState());
            tx.commit();
        }
        helper.assertTrue(level.getBlockState(pos).is(Blocks.STONE), "管道提交覆盖了已被替换的方块");
        level.setBlockAndUpdate(pos, Blocks.CAULDRON.defaultBlockState());
        var water = PlasticraftTestData.fluids(level.getCapability(Capabilities.Fluid.BLOCK, pos, Direction.DOWN));
        helper.assertTrue(water != null && water.fill(new FluidStack(Fluids.WATER, 1000), IFluidHandler.FluidAction.EXECUTE) == 1000
            && level.getBlockState(pos).is(Blocks.WATER_CAULDRON), "熔体接口妨碍了普通空锅装水");
        helper.succeed();
    }

    @GameTest(timeoutTicks = 20)
    @EmptyTemplate(value = "19x11x9", floor = true)
    @TestHolder(description = "本体大锅消耗红色熔体后按预检颜色造粒，满槽仅有同色合并空间时不丢产物")
    static void mixedGranulesKeepTheirReservedColor(ExtendedGameTestHelper helper) {
        for (int mode = 0; mode < 3; mode++) {
            var pot = placeLargeCauldron(helper, new BlockPos(3 + mode * 6, 2, 4));
            var output = IItemHandler.of(pot.getOutputHandler());
            var red = coloredMelt(1000, DyeColor.RED);
            var water = new FluidStack(Fluids.WATER, 1000);
            if (mode == 2) {
                pot.getFluids().setFluids(List.of(coloredMelt(500, DyeColor.BLUE), red, water));
            } else {
                pot.getFluids().setFluids(List.of(red, water));
            }
            if (mode == 1) {
                for (int slot = 0; slot < output.getSlots(); slot++) {
                    ItemStack stack = slot == 0 ? coloredGranules(DyeColor.RED) : new ItemStack(Items.STONE, 64);
                    helper.assertTrue(output.insertItem(slot, stack, false).isEmpty(), "无法准备仅剩同色合并空间的大锅");
                }
            }
            processLargeCauldron(pot);
            helper.assertTrue(pot.getFluids().getTotalAmount() == (mode == 2 ? 500 : 0), "混合加工扣液数量不符");
            if (mode == 1) {
                var stack = output.getStackInSlot(0);
                helper.assertTrue(stack.getCount() == 2 * GRANULES && PlasticMeltColor.get(stack) == DyeColor.RED,
                    "大锅仅剩同色合并空间时未交付全部红粒");
            } else {
                assertInventoryGranules(output, DyeColor.RED, "大锅混合冷却");
            }
        }
        helper.succeed();
    }

    @GameTest(timeoutTicks = 20)
    @EmptyTemplate(value = "13x11x9", floor = true)
    @TestHolder(description = "本体大锅固液冷却只从足量的实际原料层取色")
    static void cooledGranulesUseMatchingLayer(ExtendedGameTestHelper helper) {
        for (int mode = 0; mode < 2; mode++) {
            var pot = placeLargeCauldron(helper, new BlockPos(3 + mode * 6, 2, 4));
            var blue = coloredMelt(500, DyeColor.BLUE);
            var red = coloredMelt(1000, DyeColor.RED);
            pot.getFluids().setFluids(mode == 0 ? List.of(blue, red) : List.of(red, blue));
            var input = IItemHandler.of(pot.getInputHandler());
            helper.assertTrue(input.insertItem(0, new ItemStack(Items.ICE), false).isEmpty(), "无法向大锅加入冰块");
            processLargeCauldron(pot);
            helper.assertTrue(input.getStackInSlot(0).isEmpty() && pot.getFluids().getTotalAmount() == 500,
                "本体大锅遗漏了足量的非底层熔体");
            assertInventoryGranules(IItemHandler.of(pot.getOutputHandler()), DyeColor.RED, "大锅固液冷却");
        }
        helper.succeed();
    }

    @GameTest(timeoutTicks = 20)
    @EmptyTemplate(value = "19x11x9", floor = true)
    @TestHolder(description = "本体大锅熔体染色按层合并，同色和满层不多扣染料")
    static void largeCauldronDyeChecksCapacity(ExtendedGameTestHelper helper) {
        for (int mode = 0; mode < 3; mode++) {
            var pot = placeLargeCauldron(helper, new BlockPos(3 + mode * 6, 2, 4));
            var blue = coloredMelt(1000, DyeColor.BLUE);
            var red = coloredMelt(mode == 2 ? LargeCauldronFluidHandler.tankCapacity() : 500, DyeColor.RED);
            pot.getFluids().setFluids(mode == 0 ? List.of(red) : List.of(blue, red));
            var input = IItemHandler.of(pot.getInputHandler());
            helper.assertTrue(input.insertItem(0, new ItemStack(Items.RED_DYE, 2), false).isEmpty(), "无法向大锅加入染料");
            int dyes = pot.getRecipePreviews().stream().mapToInt(preview -> preview.inputCounts().getOrDefault(0, 0)).sum();
            helper.assertTrue(dyes == (mode == 1 ? 1 : 0), "染料消耗预览和可染层数不符，情形 " + mode + "，用量 " + dyes);
            processLargeCauldron(pot);
            var layers = pot.getFluids().copyFluids();
            helper.assertTrue(input.getStackInSlot(0).getCount() == (mode == 1 ? 1 : 2), "本体锅重复扣除染料或合并失败仍扣染料，情形 " + mode);
            if (mode == 2) {
                helper.assertTrue(FluidStack.matches(layers.get(0), blue) && FluidStack.matches(layers.get(1), red),
                    "目标层已满时改动了原料");
            } else {
                helper.assertTrue(FluidStack.matches(layers.getFirst(), coloredMelt(mode == 0 ? 500 : 1500, DyeColor.RED))
                    && layers.get(1).isEmpty(), "同色熔体没有合并到同一层");
            }
        }
        helper.succeed();
    }

    @GameTest(timeoutTicks = 20)
    @EmptyTemplate("13x9x10")
    @TestHolder(description = "相邻四口大锅中只有喷流正上方的锅气化，落砧不会额外消耗油品")
    static void giantAnvilDoesNotRunPlasmaBlasting(ExtendedGameTestHelper helper) {
        var base = new BlockPos(6, 3, 3);
        var heated = placeLargeCauldron(helper, base);
        var fuel = placeLargeCauldron(helper, base.east(3));
        var crudeOil = placeLargeCauldron(helper, base.west(3));
        var plasticOil = placeLargeCauldron(helper, base.south(3));
        var oil = new FluidStack(ModFluids.OIL.get(), BUCKET);
        var highHeatFuel = new FluidStack(PlasticraftFluids.HIGH_HEAT_FUEL.get(), 128);
        var inputs = Map.of(
            fuel, highHeatFuel,
            crudeOil, oil,
            plasticOil, new FluidStack(PlasticraftFluids.PLASTIC_OIL.get(), BUCKET)
        );
        heated.getFluids().setFluids(List.of(oil.copy()));
        inputs.forEach((pot, fluid) -> pot.getFluids().setFluids(List.of(fluid.copy())));

        ServerLevel level = helper.getLevel();
        level.setBlock(heated.getBlockPos().below(2).east(), ModBlocks.PLASMA_JETS.getDefaultState(), Block.UPDATE_ALL);
        CondenserTowerProcess.tickLargeCauldron(level, heated);
        var remaining = oil.copyWithAmount(BUCKET - CondenserTowerProcess.VAPORIZATION_PER_JET);
        helper.assertTrue(FluidStack.matches(heated.getTopFluid(), remaining),
            "锅底边缘正下方的喷流没有按正常速率气化原油");
        for (var entry : inputs.entrySet()) {
            var adjacent = entry.getKey();
            var before = entry.getValue();
            CondenserTowerProcess.tickLargeCauldron(level, adjacent);
            helper.assertTrue(FluidStack.matches(adjacent.getTopFluid(), before), "喷流气化扣除了相邻锅的 " + before);
            var previews = adjacent.getRecipePreviews();
            processLargeCauldron(adjacent);
            helper.assertTrue(FluidStack.matches(adjacent.getTopFluid(), before),
                "落砧错误执行了喷流灼烧配方，" + before + " 剩余 " + adjacent.getTopFluid().getAmount() + " mB");
            helper.assertTrue(previews.stream().noneMatch(preview -> "plasma_jet_blasting".equals(preview.categoryPath())),
                "落砧预览将喷流灼烧列为可执行配方，原料为 " + before);
        }

        var essence = new FluidStack(PlasticraftFluids.CRUDE_OIL_ACID.get(), highHeatFuel.getAmount());
        fuel.getFluids().setFluids(List.of(highHeatFuel.copy(), essence));
        processLargeCauldron(fuel);
        helper.assertTrue(FluidStack.matches(fuel.getTopFluid(), highHeatFuel.copyWithAmount(highHeatFuel.getAmount() * 5)),
            "加入原油精华后，落砧没有完整保留增产的高热燃料");
        helper.succeed();
    }

    private static void processLargeCauldron(LargeCauldronBlockEntity cauldron) {
        check(cauldron.getLevel() instanceof ServerLevel, "large cauldron has no server level");
        ServerLevel level = (ServerLevel) cauldron.getLevel();
        BlockPos impactPos = cauldron.getBlockPos().above(3);
        BlockState giantAnvil = ModBlocks.GIANT_ANVIL.getDefaultState()
            .setValue(GiantAnvilBlock.HALF, Cube3x3PartHalf.MID_CENTER)
            .setValue(GiantAnvilBlock.CUBE, GiantAnvilCube.CENTER);
        level.setBlock(impactPos, giantAnvil, Block.UPDATE_ALL);
        check(
            ModBlocks.GIANT_ANVIL.get().getMainPartPos(impactPos, giantAnvil).equals(impactPos),
            "synthetic giant-anvil impact was not placed at its main part"
        );
        FallingBlockEntity impactEntity = new FallingBlockEntity(EntityType.FALLING_BLOCK, level);
        check(
            cauldron.handleGiantAnvilImpact(new AnvilEvent.OnLand(level, impactPos, impactEntity, 1.0F)),
            "large cauldron rejected its giant-anvil impact"
        );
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
        check(
            level.getBlockEntity(base.above()) instanceof LargeCauldronBlockEntity,
            "large cauldron main block entity was not created"
        );
        return (LargeCauldronBlockEntity) level.getBlockEntity(base.above());
    }

    private static HardenedResinCauldronEntity spawnCauldron(
        ExtendedGameTestHelper helper,
        BlockPos relativePos
    ) {
        BlockPos pos = helper.absolutePos(relativePos);
        Vec3 position = PlasticEntityOrientation.DEFAULT.entityPosition(
            pos,
            PlasticraftEntities.HARDEND_RESIN_CAULDRON.get().getWidth(),
            PlasticraftEntities.HARDEND_RESIN_CAULDRON.get().getHeight()
        );
        HardenedResinCauldronEntity cauldron = new HardenedResinCauldronEntity(
            PlasticraftEntities.HARDEND_RESIN_CAULDRON.get(),
            helper.getLevel(),
            position,
            PlasticraftBlocks.HARDEND_RESIN_CAULDRON.get().defaultBlockState(),
            PlasticraftBlocks.HARDEND_RESIN_CAULDRON.asStack(),
            PlasticEntityOrientation.DEFAULT
        );
        cauldron.setNoGravity(true);
        check(helper.getLevel().addFreshEntity(cauldron), "failed to add hardened resin cauldron");
        return cauldron;
    }

    private static HardenedResinAnvilEntity spawnAnvil(
        ExtendedGameTestHelper helper,
        BlockPos relativePos
    ) {
        BlockPos pos = helper.absolutePos(relativePos);
        Vec3 position = PlasticEntityOrientation.DEFAULT.entityPosition(
            pos,
            PlasticraftEntities.HARDEND_RESIN_ANVIL.get().getWidth(),
            PlasticraftEntities.HARDEND_RESIN_ANVIL.get().getHeight()
        );
        HardenedResinAnvilEntity anvil = new HardenedResinAnvilEntity(
            PlasticraftEntities.HARDEND_RESIN_ANVIL.get(),
            helper.getLevel(),
            position,
            PlasticraftBlocks.HARDEND_RESIN_ANVIL.get().defaultBlockState(),
            PlasticraftBlocks.HARDEND_RESIN_ANVIL.asStack(),
            PlasticEntityOrientation.DEFAULT
        );
        anvil.setNoGravity(true);
        check(helper.getLevel().addFreshEntity(anvil), "failed to add hardened resin anvil");
        return anvil;
    }

    private static FluidStack coloredMelt(int amount, DyeColor color) {
        FluidStack melt = new FluidStack(PlasticraftFluids.UNIVERSAL_PLASTIC_MELT.get(), amount);
        PlasticMeltColor.set(melt, color);
        return melt;
    }

    private static BlockState universalMeltCauldron(DyeColor color) {
        return PlasticraftBlocks.UNIVERSAL_PLASTIC_MELT_CAULDRON.get().defaultBlockState()
            .setValue(Layered4LevelCauldronBlock.LEVEL, 4)
            .setValue(UniversalPlasticMeltCauldronBlock.COLOR, color);
    }

    private static void spawnCatalyst(
        ExtendedGameTestHelper helper,
        BlockPos relativePos,
        ItemStack stack
    ) {
        Vec3 center = Vec3.atCenterOf(helper.absolutePos(relativePos)).add(0.0D, 0.2D, 0.0D);
        ItemEntity catalyst = new ItemEntity(helper.getLevel(), center.x, center.y, center.z, stack);
        catalyst.setDeltaMovement(Vec3.ZERO);
        catalyst.setPickUpDelay(Integer.MAX_VALUE);
        check(helper.getLevel().addFreshEntity(catalyst), "failed to spawn catalyst " + stack.getItem());
    }

    private static void assertInventoryGranules(IItemHandler inventory, DyeColor color, String path) {
        int count = 0;
        for (int slot = 0; slot < inventory.getSlots(); slot++) {
            ItemStack stack = inventory.getStackInSlot(slot);
            if (!stack.is(PlasticraftItems.UNIVERSAL_PLASTIC_GRANULE.get())) continue;
            check(PlasticMeltColor.get(stack) == color, path + " produced a wrong-colour stack");
            count += stack.getCount();
        }
        check(count == GRANULES, path + " produced " + count + " granules");
    }

    private static ItemStack coloredGranules(DyeColor color) {
        ItemStack granules = new ItemStack(PlasticraftItems.UNIVERSAL_PLASTIC_GRANULE.get(), GRANULES);
        PlasticMeltColor.set(granules, color);
        return granules;
    }

    private static void check(boolean condition, String message) {
        if (!condition) throw new PlasticraftTestFailure(message);
    }
}
