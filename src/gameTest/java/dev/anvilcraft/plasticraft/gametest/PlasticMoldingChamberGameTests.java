package dev.anvilcraft.plasticraft.gametest;

import dev.anvilcraft.plasticraft.AnvilcraftPlasticraft;
import dev.anvilcraft.plasticraft.block.MoldingRegionPart;
import dev.anvilcraft.plasticraft.block.Plastic3DPrintingComponentBlock;
import dev.anvilcraft.plasticraft.block.PlasticImprintingComponentBlock;
import dev.anvilcraft.plasticraft.block.PlasticMoldingChamberBlock;
import dev.anvilcraft.plasticraft.block.PlasticMoldingChamberStructure;
import dev.anvilcraft.plasticraft.block.PlasticMoldingMachineState;
import dev.anvilcraft.plasticraft.block.PlasticMoldingRegionBlock;
import dev.anvilcraft.plasticraft.block.entity.Plastic3DPrintingComponentBlockEntity;
import dev.anvilcraft.plasticraft.block.entity.PlasticImprintingComponentBlockEntity;
import dev.anvilcraft.plasticraft.block.entity.PlasticMoldingChamberBlockEntity;
import dev.anvilcraft.plasticraft.entity.UniversalPlasticEntity;
import dev.anvilcraft.plasticraft.fluid.FluidTransfer;
import dev.anvilcraft.plasticraft.init.PlasticraftDataComponents;
import dev.anvilcraft.plasticraft.init.block.PlasticraftBlockEntities;
import dev.anvilcraft.plasticraft.init.block.PlasticraftBlocks;
import dev.anvilcraft.plasticraft.init.block.PlasticraftFluids;
import dev.anvilcraft.plasticraft.init.item.PlasticraftItems;
import dev.anvilcraft.plasticraft.inventory.PlasticMoldingChamberMenu;
import dev.anvilcraft.plasticraft.item.PlasticItemData;
import dev.anvilcraft.plasticraft.item.PlasticMeltColor;
import dev.anvilcraft.plasticraft.item.PlasticMoldingChamberItem;
import dev.anvilcraft.plasticraft.material.PlasticMaterial;
import dev.anvilcraft.plasticraft.molding.bake.MoldingConvexFace;
import dev.anvilcraft.plasticraft.molding.bake.MoldingConvexHull;
import dev.anvilcraft.plasticraft.molding.bake.MoldingModelBaker;
import dev.anvilcraft.plasticraft.molding.bake.MoldingPreparedHull;
import dev.anvilcraft.plasticraft.molding.bake.MoldingQuad;
import dev.anvilcraft.plasticraft.molding.bake.MoldingVolumeMask;
import dev.anvilcraft.plasticraft.molding.blueprint.BlueprintException;
import dev.anvilcraft.plasticraft.molding.blueprint.MoldingBlueprint;
import dev.anvilcraft.plasticraft.molding.blueprint.MoldingBlueprintCodec;
import dev.anvilcraft.plasticraft.molding.blueprint.MoldingBlueprintDisk;
import dev.anvilcraft.plasticraft.molding.blueprint.MoldingBlueprintDiskAction;
import dev.anvilcraft.plasticraft.molding.blueprint.MoldingBlueprintImporter;
import dev.anvilcraft.plasticraft.molding.blueprint.MoldingBlueprintLibrary;
import dev.anvilcraft.plasticraft.molding.blueprint.MoldingBlueprintService;
import dev.anvilcraft.plasticraft.molding.blueprint.MoldingBlueprintSummary;
import dev.anvilcraft.plasticraft.molding.imprint.ImprintCycle;
import dev.anvilcraft.plasticraft.molding.imprint.ImprintPalette;
import dev.anvilcraft.plasticraft.molding.imprint.ImprintPattern;
import dev.anvilcraft.plasticraft.molding.machine.MoldingFormingMode;
import dev.anvilcraft.plasticraft.molding.machine.MoldingMachineAction;
import dev.anvilcraft.plasticraft.molding.machine.MoldingPowerBridge;
import dev.anvilcraft.plasticraft.molding.machine.MoldingPrintedGeometry;
import dev.anvilcraft.plasticraft.molding.machine.MoldingPrinterMotion;
import dev.anvilcraft.plasticraft.molding.machine.MoldingPrintingDoorState;
import dev.anvilcraft.plasticraft.molding.machine.MoldingPrintingPlan;
import dev.anvilcraft.plasticraft.molding.machine.MoldingPrintingVoxel;
import dev.anvilcraft.plasticraft.molding.machine.MoldingProcessSnapshot;
import dev.anvilcraft.plasticraft.molding.machine.MoldingProductionMode;
import dev.anvilcraft.plasticraft.molding.machine.MoldingResourceFilter;
import dev.anvilcraft.plasticraft.molding.machine.MoldingWaitReason;
import dev.anvilcraft.plasticraft.molding.model.EditableMoldingModel;
import dev.anvilcraft.plasticraft.molding.model.MoldingCommand;
import dev.anvilcraft.plasticraft.molding.model.MoldingCoordinateSystem;
import dev.anvilcraft.plasticraft.molding.model.MoldingElement;
import dev.anvilcraft.plasticraft.molding.model.MoldingModelBounds;
import dev.anvilcraft.plasticraft.molding.model.MoldingTransform;
import dev.anvilcraft.plasticraft.molding.model.MoldingVec3;
import dev.anvilcraft.plasticraft.molding.session.MoldingSessionSnapshot;
import dev.anvilcraft.plasticraft.molding.type.MoldingBottleCap;
import dev.anvilcraft.plasticraft.molding.type.MoldingProductTypes;
import dev.dubhe.anvilcraft.api.power.PowerGrid;
import dev.dubhe.anvilcraft.block.entity.CreativeGeneratorBlockEntity;
import dev.dubhe.anvilcraft.init.block.ModBlocks;
import dev.dubhe.anvilcraft.init.item.ModComponents;
import dev.dubhe.anvilcraft.init.item.ModItems;
import dev.dubhe.anvilcraft.item.property.component.StoredItem;
import dev.dubhe.anvilcraft.item.property.component.StructureDiskData;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.NbtOps;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.Shapes;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.level.block.BreakBlockEvent;
import net.neoforged.neoforge.fluids.FluidInstance;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.transfer.fluid.FluidResource;
import net.neoforged.neoforge.transfer.item.ItemResource;
import net.neoforged.neoforge.transfer.transaction.Transaction;
import net.neoforged.testframework.annotation.TestHolder;
import net.neoforged.testframework.gametest.EmptyTemplate;
import net.neoforged.testframework.gametest.ExtendedGameTestHelper;
import net.neoforged.testframework.gametest.GameTest;
import org.jspecify.annotations.NullMarked;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.function.Consumer;

/** TODO-01 成型舱空间结构、原子占用和编辑租约回归测试。 */
public final class PlasticMoldingChamberGameTests {
    private static final double EPSILON = 1.0E-8D;

    private PlasticMoldingChamberGameTests() {
    }

    @GameTest(timeoutTicks = 20)
    @EmptyTemplate(value = "15x7x15", floor = true)
    @TestHolder(description = "All four chamber facings share the 27-part anchor and collisionless projection mapping")
    static void fourFacingStructureAndProjectionAnchors(ExtendedGameTestHelper helper) {
        List<Placement> placements = List.of(
            new Placement(new BlockPos(3, 2, 3), Direction.NORTH),
            new Placement(new BlockPos(11, 2, 3), Direction.EAST),
            new Placement(new BlockPos(3, 2, 11), Direction.SOUTH),
            new Placement(new BlockPos(11, 2, 11), Direction.WEST)
        );
        for (Placement placement : placements) {
            BlockPos controller = helper.absolutePos(placement.relativeController());
            BlockState controllerState = PlasticraftBlocks.PLASTIC_MOLDING_CHAMBER.get().defaultBlockState()
                .setValue(PlasticMoldingChamberBlock.FACING, placement.front());
            check(
                PlasticMoldingChamberStructure.placeAtomically(helper.getLevel(), controller, controllerState),
                "chamber placement failed for " + placement.front()
            );
            check(
                helper.getLevel().getBlockEntity(controller) instanceof PlasticMoldingChamberBlockEntity,
                "chamber block entity was missing for " + placement.front()
            );
            Set<BlockPos> unique = new HashSet<>();
            for (MoldingRegionPart part : MoldingRegionPart.values()) {
                BlockPos region = PlasticMoldingChamberStructure.regionPos(controller, placement.front(), part);
                check(unique.add(region), "duplicate region coordinate for " + placement.front());
                BlockState state = helper.getLevel().getBlockState(region);
                check(state.is(PlasticraftBlocks.PLASTIC_MOLDING_REGION.get()), "region part was missing at " + region);
                check(state.getValue(PlasticMoldingRegionBlock.FACING) == placement.front(), "region facing drifted");
                check(state.getValue(PlasticMoldingRegionBlock.PART) == part, "region part index drifted");
                check(
                    state.getCollisionShape(helper.getLevel(), region).isEmpty(),
                    "editable region had physical collision"
                );
                check(
                    state.getShape(helper.getLevel(), region).isEmpty(),
                    "editable region still exposed a selection shape"
                );
                check(
                    PlasticMoldingChamberStructure.controllerPos(region, placement.front(), part).equals(controller),
                    "region-to-controller inverse mapping failed"
                );

                Vec3 projectedCenter = PlasticMoldingChamberStructure.regionProjectionOffset(
                    placement.front(),
                    (part.right() + 1.5D) * 16.0D,
                    (part.up() + 0.5D) * 16.0D,
                    (part.depth() - 0.5D) * 16.0D
                ).add(Vec3.atLowerCornerOf(controller));
                check(
                    projectedCenter.distanceTo(Vec3.atCenterOf(region)) <= EPSILON,
                    "projection center did not match region anchor for " + part
                );
            }
            check(unique.size() == PlasticMoldingChamberStructure.PART_COUNT, "region did not contain 27 unique parts");
            Vec3 origin = PlasticMoldingChamberStructure.regionProjectionOffset(
                placement.front(),
                16.0D,
                16.0D,
                16.0D
            );
            Vec3 positiveX = PlasticMoldingChamberStructure.regionProjectionOffset(
                placement.front(),
                32.0D,
                16.0D,
                16.0D
            );
            Vec3 positiveZ = PlasticMoldingChamberStructure.regionProjectionOffset(
                placement.front(),
                16.0D,
                16.0D,
                32.0D
            );
            Direction right = PlasticMoldingChamberStructure.right(placement.front());
            Direction back = PlasticMoldingChamberStructure.back(placement.front());
            check(
                positiveX.subtract(origin).distanceTo(Vec3.atLowerCornerOf(right.getUnitVec3i())) <= EPSILON,
                "local +X was mirrored away from the chamber right side"
            );
            check(
                positiveZ.subtract(origin).distanceTo(Vec3.atLowerCornerOf(back.getUnitVec3i())) <= EPSILON,
                "local +Z was mirrored away from the chamber back side"
            );
        }

        for (Placement placement : placements) {
            BlockPos controller = helper.absolutePos(placement.relativeController());
            List<BlockPos> regions = PlasticMoldingChamberStructure.regionPositions(controller, placement.front());
            check(helper.getLevel().destroyBlock(controller, false), "controller could not be removed");
            for (BlockPos region : regions) {
                check(helper.getLevel().getBlockState(region).isAir(), "controller removal left a region part");
            }
        }
        helper.succeed();
    }

    @GameTest(timeoutTicks = 20)
    @EmptyTemplate(value = "9x7x9", floor = true)
    @TestHolder(description = "铁砧锤可单独回收两种顶装组件，拆除成型舱后清空加工区域")
    static void hammerRemovesChamberAndComponents(ExtendedGameTestHelper helper) {
        var chamber = placeChamber(helper, new BlockPos(4, 2, 2));
        var pos = chamber.getBlockPos();
        var level = helper.getLevel();
        var player = helper.makeTickingMockServerPlayerInLevel(GameType.SURVIVAL);
        for (Block component : List.<Block>of(
            PlasticraftBlocks.PLASTIC_3D_PRINTING_COMPONENT.get(),
            PlasticraftBlocks.PLASTIC_IMPRINTING_COMPONENT.get()
        )) {
            level.setBlockAndUpdate(pos.above(), component.defaultBlockState());
            PlasticraftTestData.dismantle(player, pos.above());
            helper.assertTrue(level.getBlockState(pos.above()).isAir() && player.getInventory().countItem(component.asItem()) == 1,
                "铁砧锤未单独回收组件 " + component);
            helper.assertTrue(level.getBlockEntity(pos) == chamber && chamber.structureComplete(), "拆除组件时损坏成型舱 " + component);
        }
        PlasticraftTestData.dismantle(player, pos);
        helper.assertTrue(level.getBlockState(pos).isAir()
            && player.getInventory().countItem(PlasticraftBlocks.PLASTIC_MOLDING_CHAMBER.asItem()) == 1,
            "铁砧锤未回收成型舱");
        for (var region : PlasticMoldingChamberStructure.regionPositions(pos, Direction.NORTH)) {
            helper.assertTrue(level.getBlockState(region).isAir(), "拆除成型舱后残留区域部件 " + region);
        }
        helper.succeed();
    }

    @GameTest(timeoutTicks = 20)
    @EmptyTemplate(value = "9x7x9", floor = true)
    @TestHolder(description = "铁砧锤命中打印舱外壳时整舱拆除，主机和组件各回收一件")
    static void hammerRemovesPrintingCabin(ExtendedGameTestHelper helper) {
        var chamber = placeChamber(helper, new BlockPos(4, 2, 2));
        var pos = chamber.getBlockPos();
        var level = helper.getLevel();
        level.setBlockAndUpdate(pos.above(), PlasticraftBlocks.PLASTIC_3D_PRINTING_COMPONENT.getDefaultState());
        helper.assertTrue(chamber.hasEnclosedFormingRegion(), "未形成打印舱外壳");
        var player = helper.makeTickingMockServerPlayerInLevel(GameType.SURVIVAL);
        var shell = pos.south().east().above();
        Consumer<BreakBlockEvent> protect = event -> {
            if (event.getPlayer() == player && event.getPos().equals(pos)) {
                event.setCanceled(true);
            }
        };
        NeoForge.EVENT_BUS.addListener(BreakBlockEvent.class, protect);
        try {
            PlasticraftTestData.dismantle(player, shell);
            helper.assertTrue(level.getBlockEntity(pos) == chamber && chamber.structureComplete() && chamber.hasEnclosedFormingRegion(),
                "主机拒绝拆卸时打印舱受损");
        } finally {
            NeoForge.EVENT_BUS.unregister(protect);
        }
        PlasticraftTestData.dismantle(player, shell);
        helper.assertTrue(level.getBlockState(pos).isAir() && level.getBlockState(pos.above()).isAir(), "拆除外壳后主机或组件残留");
        helper.assertTrue(player.getInventory().countItem(PlasticraftBlocks.PLASTIC_MOLDING_CHAMBER.asItem()) == 1,
            "从外壳拆卸时成型舱未进入背包");
        var drops = level.getEntitiesOfClass(ItemEntity.class, new AABB(pos).inflate(2));
        for (var item : List.of(PlasticraftBlocks.PLASTIC_MOLDING_CHAMBER.asItem(),
            PlasticraftBlocks.PLASTIC_3D_PRINTING_COMPONENT.asItem())) {
            int dropped = drops.stream().map(ItemEntity::getItem).filter(stack -> stack.is(item)).mapToInt(ItemStack::getCount).sum();
            helper.assertTrue(player.getInventory().countItem(item) + dropped == 1, "从外壳拆除打印舱时回收数量有误 " + item);
        }
        helper.succeed();
    }

    @GameTest(timeoutTicks = 20)
    @EmptyTemplate(value = "11x7x11", floor = true)
    @TestHolder(description = "Obstructed chamber placement leaves no controller or partial region")
    static void obstructedPlacementIsAtomic(ExtendedGameTestHelper helper) {
        BlockPos controller = helper.absolutePos(new BlockPos(5, 2, 3));
        Direction front = Direction.NORTH;
        MoldingRegionPart obstructionPart = MoldingRegionPart.D2_R1_U1;
        BlockPos obstruction = PlasticMoldingChamberStructure.regionPos(controller, front, obstructionPart);
        helper.getLevel().setBlockAndUpdate(obstruction, Blocks.STONE.defaultBlockState());
        BlockState state = PlasticraftBlocks.PLASTIC_MOLDING_CHAMBER.get().defaultBlockState()
            .setValue(PlasticMoldingChamberBlock.FACING, front);

        check(
            !PlasticMoldingChamberStructure.placeAtomically(helper.getLevel(), controller, state),
            "obstructed chamber placement succeeded"
        );
        check(helper.getLevel().getBlockState(controller).isAir(), "failed placement left the controller");
        for (MoldingRegionPart part : MoldingRegionPart.values()) {
            BlockPos region = PlasticMoldingChamberStructure.regionPos(controller, front, part);
            if (part == obstructionPart) {
                check(helper.getLevel().getBlockState(region).is(Blocks.STONE), "failed placement replaced the obstruction");
            } else {
                check(helper.getLevel().getBlockState(region).isAir(), "failed placement left a partial region");
            }
        }
        helper.succeed();
    }

    @GameTest(timeoutTicks = 20)
    @EmptyTemplate(value = "9x7x9", floor = true)
    @TestHolder(description = "Single-writer sessions reject stale revisions, cap history at ten, and invalidate takeover victims")
    static void authoritativeSessionAndHistory(ExtendedGameTestHelper helper) {
        BlockPos controller = helper.absolutePos(new BlockPos(4, 2, 2));
        BlockState state = PlasticraftBlocks.PLASTIC_MOLDING_CHAMBER.get().defaultBlockState()
            .setValue(PlasticMoldingChamberBlock.FACING, Direction.NORTH);
        check(
            PlasticMoldingChamberStructure.placeAtomically(helper.getLevel(), controller, state),
            "session test chamber placement failed"
        );
        PlasticMoldingChamberBlockEntity chamber = helper.getLevel().getBlockEntity(controller)
            instanceof PlasticMoldingChamberBlockEntity result
            ? result
            : null;
        if (chamber == null) throw new PlasticraftTestFailure("session test chamber block entity was missing");

        ServerPlayer firstPlayer = helper.makeTickingMockServerPlayerInLevel(GameType.SURVIVAL);
        firstPlayer.setPos(Vec3.atCenterOf(controller));
        MoldingSessionSnapshot firstSession = chamber.openSession(firstPlayer, false);
        check(firstSession.writable(), "first chamber session was not writable");

        for (int index = 0; index < 12; index++) {
            MoldingCommand command = new MoldingCommand.AddElement(MoldingElement.cube(
                "Cube " + index,
                new MoldingVec3(20.0D, 20.0D, 20.0D),
                new MoldingVec3(28.0D, 28.0D, 28.0D)
            ));
            PlasticMoldingChamberBlockEntity.EditOutcome outcome = chamber.applyEditorCommand(
                firstPlayer,
                firstSession.sessionId(),
                chamber.revision(),
                command
            );
            check(outcome.accepted(), "valid edit command was rejected");
        }
        check(chamber.menuData().get(12) == 1, "menu did not expose available undo history");
        PlasticMoldingChamberBlockEntity.EditOutcome stale = chamber.applyEditorCommand(
            firstPlayer,
            firstSession.sessionId(),
            0L,
            new MoldingCommand.Undo()
        );
        check(!stale.accepted() && stale.reason().equals("stale_revision"), "stale command was not rejected");

        for (int index = 0; index < PlasticMoldingChamberBlockEntity.HISTORY_LIMIT; index++) {
            PlasticMoldingChamberBlockEntity.EditOutcome undo = chamber.applyEditorCommand(
                firstPlayer,
                firstSession.sessionId(),
                chamber.revision(),
                new MoldingCommand.Undo()
            );
            check(undo.accepted(), "one of the retained ten undo steps was rejected");
        }
        check(chamber.menuData().get(12) == 0, "menu kept undo enabled after history was exhausted");
        PlasticMoldingChamberBlockEntity.EditOutcome exhausted = chamber.applyEditorCommand(
            firstPlayer,
            firstSession.sessionId(),
            chamber.revision(),
            new MoldingCommand.Undo()
        );
        check(!exhausted.accepted() && exhausted.reason().equals("nothing_to_undo"), "undo history exceeded ten steps");
        PlasticMoldingChamberBlockEntity.EditOutcome redo = chamber.applyEditorCommand(
            firstPlayer,
            firstSession.sessionId(),
            chamber.revision(),
            new MoldingCommand.Redo()
        );
        check(redo.accepted(), "redo did not restore a retained step");
        check(chamber.menuData().get(12) == 1, "menu did not re-enable undo after redo");

        ServerPlayer secondPlayer = helper.makeTickingMockServerPlayerInLevel(GameType.SURVIVAL);
        secondPlayer.setPos(Vec3.atCenterOf(controller));
        MoldingSessionSnapshot observer = chamber.openSession(secondPlayer, false);
        check(!observer.writable(), "second simultaneous session was incorrectly writable");
        MoldingSessionSnapshot takeover = chamber.openSession(secondPlayer, true);
        check(takeover.writable(), "explicit takeover did not acquire the lease");
        check(!chamber.heartbeat(firstPlayer, firstSession.sessionId()), "takeover left the previous writer valid");
        check(chamber.heartbeat(secondPlayer, takeover.sessionId()), "takeover writer could not renew the lease");
        firstPlayer.discard();
        secondPlayer.discard();
        helper.succeed();
    }

    @GameTest(timeoutTicks = 20)
    @EmptyTemplate(value = "9x7x9", floor = true)
    @TestHolder(description = "Clay filling settles three complete layers across refills and pumps exactly 250 mB per tick")
    static void clayRefillAndFixedRatePump(ExtendedGameTestHelper helper) {
        PlasticMoldingChamberBlockEntity chamber = placeChamber(helper, new BlockPos(4, 2, 2));
        EditableMoldingModel model = cubeModel(20.0D);
        check(chamber.replaceEditableModel(model, chamber.revision()).accepted(), "production model was rejected");
        check(chamber.requiredClayBalls() == 0, "editable chamber retained a clay reservation");
        check(chamber.clayLimit() == 250, "粘土槽的默认上限应为 250 个");
        check(chamber.setClayLimit(64, chamber.revision()).accepted(), "clay refill limit was rejected");
        check(PlasticraftTestData.charge(chamber.energyStorage(), MoldingPowerBridge.capacity())
            == MoldingPowerBridge.capacity(), "energy buffer did not accept one super-capacitor charge");
        chamber.inventory().setItem(
            PlasticMoldingChamberBlockEntity.CLAY_SLOT,
            new ItemStack(Items.CLAY_BALL, 64)
        );
        check(chamber.requestLock().accepted(), "valid model did not lock");

        tick(chamber, 8);
        check(chamber.machineState() == PlasticMoldingMachineState.MOLD_FILLING,
            "clay animation did not start");
        check(chamber.moldFillProgress() == 7 && chamber.moldedClayBalls() == 34,
            "clay animation did not pause before the second complete layer");
        check(chamber.waitReason() == MoldingWaitReason.MISSING_CLAY, "missing clay pause reason was not retained");
        check(chamber.moldFillFraction(0.0F) == 1.0F / 3.0F
                && chamber.moldFillFraction(0.0F) == chamber.moldFillFraction(0.75F),
            "missing clay pause did not retain exactly one complete layer");
        assertRegionShapes(chamber, 1);
        ItemStack refillRemainder = PlasticraftTestData.items(chamber.clayItemHandler()).insertItem(
            0,
            new ItemStack(Items.CLAY_BALL, 64),
            false
        );
        check(refillRemainder.getCount() == 30, "clay capability exceeded its configured slot limit");
        tick(chamber, 4);
        check(chamber.moldFillProgress() == 11 && chamber.moldedClayBalls() == 68,
            "second layer did not settle as one 34-ball transaction");
        check(chamber.moldFillFraction(0.0F) == 2.0F / 3.0F,
            "second complete layer did not render as two thirds");
        assertRegionShapes(chamber, 2);
        check(PlasticraftTestData.items(chamber.clayItemHandler()).insertItem(0, new ItemStack(Items.CLAY_BALL, 64), false).getCount() == 30,
            "third-layer refill exceeded the configured slot limit");
        tick(chamber, 1);
        check(chamber.machineState() == PlasticMoldingMachineState.MOLD_READY,
            "twelve active ticks did not complete the mold");
        check(chamber.moldedClayBalls() == 101 && chamber.requiredClayBalls() == 101,
            "multi-refill mold did not preserve the exact clay requirement");
        assertRegionShapes(chamber, 3);

        var fluidPort = chamber.fluidHandler();
        var resin = FluidResource.of(PlasticraftFluids.UNIVERSAL_PLASTIC_MELT.get());
        try (var transaction = Transaction.openRoot()) {
            check(fluidPort.insert(0, resin, 500, transaction) == 500, "暂存槽拒绝了试算中的熔体");
            try (var nested = Transaction.open(transaction)) {
                check(fluidPort.extract(0, resin, 200, nested) == 200, "嵌套事务无法取出本次加入的熔体");
            }
            check(chamber.stagingFluidAmount() == 500, "嵌套事务回滚后暂存槽数量错误");
        }
        check(chamber.stagingFluidAmount() == 0, "未提交的熔体进入了成型舱暂存槽");
        PlasticraftTestData.FluidsView fluids = PlasticraftTestData.fluids(chamber.fluidHandler());
        FluidStack melt = new FluidStack(PlasticraftFluids.UNIVERSAL_PLASTIC_MELT.get(), 8000);
        check(fluids.fill(melt, FluidTransfer.EXECUTE) == 8000,
            "剩余粘土球占用了熔体容量");
        tick(chamber, 1);
        check(chamber.batchFluidAmount() == 250 && chamber.stagingFluidAmount() == 7750,
            "melt pump did not transfer exactly 250 mB in one tick");
        check(fluids.fill(melt.copyWithAmount(250), FluidTransfer.EXECUTE) == 250,
            "released staging capacity could not be refilled");
        check(chamber.stagingFluidAmount() == 8000 && chamber.batchFluidAmount() == 250,
            "staging and batch tanks did not retain independent capacities");

        FluidStack redMelt = melt.copyWithAmount(1000);
        PlasticMeltColor.set(redMelt, DyeColor.RED);
        check(fluids.fill(redMelt, FluidTransfer.EXECUTE) == 1000,
            "暂存槽拒绝同一塑料的另一种颜色");
        MoldingProcessSnapshot snapshot = chamber.beginProcessing().orElseThrow(
            () -> new PlasticraftTestFailure("process-ready chamber refused a snapshot")
        );
        int afterBegin = chamber.energyStored();
        check(chamber.finishProcessing(snapshot, false), "failed processing snapshot did not roll back");
        check(chamber.energyStored() == afterBegin + MoldingPowerBridge.energyPerWorkingTick(),
            "failed processing did not refund its preparation energy");
        check(chamber.machineState() == PlasticMoldingMachineState.PROCESS_READY,
            "failed processing did not restore process-ready state");
        helper.succeed();
    }

    @GameTest(timeoutTicks = 20)
    @EmptyTemplate(value = "11x8x11", floor = true)
    @TestHolder(description = "Every two seconds the chamber collects clay balls from the forming region and its one-block ring up to the configured limit")
    static void clayCollectionUsesExpandedRegionAndLimit(ExtendedGameTestHelper helper) {
        PlasticMoldingChamberBlockEntity chamber = placeChamber(helper, new BlockPos(5, 2, 2));
        check(chamber.setClayLimit(70, chamber.revision()).accepted(), "clay collection limit was rejected");
        chamber.inventory().setItem(
            PlasticMoldingChamberBlockEntity.CLAY_SLOT,
            new ItemStack(Items.CLAY_BALL, 60)
        );

        BlockPos controller = chamber.getBlockPos();
        ItemEntity innerClay = addItem(
            helper,
            controller.relative(Direction.SOUTH, 2).above(),
            new ItemStack(Items.CLAY_BALL, 6)
        );
        ItemEntity ringClay = addItem(
            helper,
            controller.relative(Direction.SOUTH, 4).east(2).above(3),
            new ItemStack(Items.CLAY_BALL, 20)
        );
        ItemEntity outsideClay = addItem(
            helper,
            controller.relative(Direction.SOUTH, 5),
            new ItemStack(Items.CLAY_BALL, 7)
        );
        ItemEntity nonClay = addItem(
            helper,
            controller.relative(Direction.SOUTH, 2),
            new ItemStack(Items.STONE, 3)
        );

        tick(chamber, PlasticMoldingChamberBlockEntity.CLAY_COLLECTION_INTERVAL - 2);
        check(chamber.inventory().getItem(PlasticMoldingChamberBlockEntity.CLAY_SLOT).getCount() == 60,
            "chamber collected clay before two seconds elapsed");
        tick(chamber, 1);
        check(chamber.inventory().getItem(PlasticMoldingChamberBlockEntity.CLAY_SLOT).getCount() == 70,
            "chamber did not fill its clay slot to the configured limit");
        int collectedAreaRemainder = (innerClay.isAlive() ? innerClay.getItem().getCount() : 0)
            + (ringClay.isAlive() ? ringClay.getItem().getCount() : 0);
        check(collectedAreaRemainder == 16, "chamber did not leave the exact overflow in its collection area");
        check(outsideClay.isAlive() && outsideClay.getItem().getCount() == 7,
            "chamber collected clay outside the expanded 5x5x5 region");
        check(nonClay.isAlive() && nonClay.getItem().getCount() == 3,
            "chamber collected a non-clay item");

        tick(chamber, PlasticMoldingChamberBlockEntity.CLAY_COLLECTION_INTERVAL);
        check(collectedAreaRemainder == (innerClay.isAlive() ? innerClay.getItem().getCount() : 0)
                + (ringClay.isAlive() ? ringClay.getItem().getCount() : 0),
            "full clay slot continued collecting item entities");
        helper.succeed();
    }

    @GameTest(timeoutTicks = 20)
    @EmptyTemplate(value = "9x7x9", floor = true)
    @TestHolder(description = "Unlock returns the whole batch to staging only when all of it fits")
    static void batchMeltReturnsOnlyWhenStagingFits(ExtendedGameTestHelper helper) {
        PlasticMoldingChamberBlockEntity chamber = placeChamber(helper, new BlockPos(4, 2, 2));
        check(chamber.replaceEditableModel(cubeModel(20.0D), chamber.revision()).accepted(),
            "batch return model was rejected");
        chamber.inventory().setItem(
            PlasticMoldingChamberBlockEntity.CLAY_SLOT,
            new ItemStack(Items.CLAY_BALL, 202)
        );
        PlasticraftTestData.charge(chamber.energyStorage(), MoldingPowerBridge.capacity());
        check(chamber.requestLock().accepted(), "batch return model did not lock");
        tick(chamber, PlasticMoldingChamberBlockEntity.MOLD_FILL_TICKS);

        PlasticraftTestData.FluidsView fluids = PlasticraftTestData.fluids(chamber.fluidHandler());
        FluidStack melt = new FluidStack(PlasticraftFluids.UNIVERSAL_PLASTIC_MELT.get(), 8000);
        check(fluids.fill(melt.copyWithAmount(7400), FluidTransfer.EXECUTE) == 7400,
            "暂存罐未接收第一批熔体");
        tick(chamber, 1);
        check(chamber.batchFluidAmount() == 250 && chamber.stagingFluidAmount() == 7150,
            "batch return setup did not pump 250 mB");
        check(chamber.unlock().accepted(), "batch melt did not return to available staging space");
        check(chamber.batchFluidAmount() == 0 && chamber.stagingFluidAmount() == 7400
            && chamber.inventory().getItem(PlasticMoldingChamberBlockEntity.CLAY_SLOT).getCount() == 202,
            "退回熔体时丢失了成模粘土");
        var region = PlasticMoldingChamberStructure.regionBounds(chamber.getBlockPos(), Direction.NORTH);
        check(helper.getLevel().getEntitiesOfClass(ItemEntity.class, region, item -> item.getItem().is(Items.CLAY_BALL)).isEmpty(),
            "退回熔体时不应挤出粘土");

        check(chamber.requestLock().accepted(), "second batch return cycle did not lock");
        tick(chamber, PlasticMoldingChamberBlockEntity.MOLD_FILL_TICKS + 1);
        check(fluids.fill(melt.copyWithAmount(8850), FluidTransfer.EXECUTE) == 8850,
            "第二次注模释放的暂存空间未接受补料");
        PlasticMoldingChamberBlockEntity.MachineOutcome rejected = chamber.unlock();
        check(!rejected.accepted() && rejected.reason().equals("drain_batch_first"),
            "unlock accepted a batch that could not fully return to staging");
        check(chamber.batchFluidAmount() == 250 && chamber.stagingFluidAmount() == 16000,
            "rejected unlock partially moved or discarded batch melt");
        helper.succeed();
    }

    @GameTest(timeoutTicks = 20)
    @EmptyTemplate(value = "9x7x9", floor = true)
    @TestHolder(description = "Blocked lock starts collision atomically and preserves it through a power pause")
    static void blockedRegionAndPowerPause(ExtendedGameTestHelper helper) {
        PlasticMoldingChamberBlockEntity chamber = placeChamber(helper, new BlockPos(4, 2, 2));
        check(chamber.replaceEditableModel(cubeModel(8.0D), chamber.revision()).accepted(),
            "blocking test model was rejected");
        chamber.inventory().setItem(
            PlasticMoldingChamberBlockEntity.CLAY_SLOT,
            new ItemStack(Items.CLAY_BALL, 64)
        );
        PlasticraftTestData.charge(chamber.energyStorage(), MoldingPowerBridge.energyPerWorkingTick());
        ServerPlayer blocker = helper.makeTickingMockServerPlayerInLevel(GameType.SURVIVAL);
        blocker.setPos(PlasticMoldingChamberStructure.regionBounds(
            chamber.getBlockPos(),
            chamber.getBlockState().getValue(PlasticMoldingChamberBlock.FACING)
        ).getCenter());
        check(chamber.requestLock().accepted(), "blocking test model did not lock");
        tick(chamber, 1);
        check(chamber.machineState() == PlasticMoldingMachineState.WAITING_TO_LOCK,
            "entity obstruction did not hold the pre-animation state");
        check(chamber.waitReason() == MoldingWaitReason.REGION_BLOCKED
                && chamber.moldedClayBalls() == 0
                && !chamber.hasMoldCollision(),
            "blocked region consumed clay or enabled collision");

        blocker.discard();
        tick(chamber, 1);
        check(chamber.machineState() == PlasticMoldingMachineState.MOLD_FILLING,
            "cleared region did not begin molding");
        check(chamber.moldFillProgress() == 1 && chamber.hasMoldCollision(),
            "first animation frame did not atomically enable full collision");
        int molded = chamber.moldedClayBalls();
        tick(chamber, 1);
        check(chamber.moldFillProgress() == 1 && chamber.moldedClayBalls() == molded,
            "power loss advanced animation or consumed more clay");
        check(chamber.waitReason() == MoldingWaitReason.MISSING_POWER && chamber.hasMoldCollision(),
            "power pause did not preserve mold collision and reason");
        check(chamber.moldFillFraction(0.0F) == chamber.moldFillFraction(0.75F),
            "power pause continued to interpolate the mold height");
        helper.succeed();
    }

    @GameTest(timeoutTicks = 20)
    @EmptyTemplate(value = "9x7x9", floor = true)
    @TestHolder(description = "最大模型可以连续补料，暂存槽与铸造批次各自计量")
    static void maximumIndependentFluidCapacity(ExtendedGameTestHelper helper) {
        PlasticMoldingChamberBlockEntity chamber = placeChamber(helper, new BlockPos(4, 2, 2));
        check(chamber.replaceEditableModel(cubeModel(48.0D), chamber.revision()).accepted(),
            "maximum model was rejected");
        PlasticraftTestData.charge(chamber.energyStorage(), MoldingPowerBridge.capacity());
        check(chamber.requestLock().accepted(), "maximum model did not lock");
        tick(chamber, PlasticMoldingChamberBlockEntity.MOLD_FILL_TICKS);
        check(chamber.batchFluidCapacity() == 27648, "maximum model batch capacity was not 27648 mB");

        PlasticraftTestData.FluidsView fluids = PlasticraftTestData.fluids(chamber.fluidHandler());
        FluidStack melt = new FluidStack(PlasticraftFluids.UNIVERSAL_PLASTIC_MELT.get(), 8000);
        check(fluids.fill(melt, FluidTransfer.EXECUTE) == 8000,
            "maximum model staging tank did not fill");
        int previousBatch = 0;
        int guard = 0;
        while (chamber.batchFluidAmount() < chamber.batchFluidCapacity() && guard++ < 128) {
            tick(chamber, 1);
            int transferred = chamber.batchFluidAmount() - previousBatch;
            check(transferred > 0 && transferred <= PlasticMoldingChamberBlockEntity.MOLDING_PUMP_RATE,
                "maximum model exceeded or stalled the fixed pump rate");
            previousBatch = chamber.batchFluidAmount();
            fluids.fill(melt, FluidTransfer.EXECUTE);
        }
        check(chamber.batchFluidAmount() == 27648 && chamber.stagingFluidAmount() == 16000,
            "最大模型泵满后暂存槽未能继续接收熔体");
        helper.succeed();
    }

    @GameTest(timeoutTicks = 20)
    @EmptyTemplate(value = "9x7x9", floor = true)
    @TestHolder(description = "Clay limit persists and redstone mode responds only to new rising edges")
    static void clayLimitPersistenceAndRedstoneEdge(ExtendedGameTestHelper helper) {
        PlasticMoldingChamberBlockEntity chamber = placeChamber(helper, new BlockPos(4, 2, 2));
        check(chamber.clayLimit() == 250, "粘土槽的默认上限应为 250 个");
        ItemStack fullStack = new ItemStack(Items.CLAY_BALL, 250);
        check(PlasticraftTestData.items(chamber.clayItemHandler()).insertItem(0, fullStack, false).isEmpty(),
            "clay capability retained the item default stack limit");
        check(PlasticraftTestData.items(chamber.clayItemHandler()).getStackInSlot(0).getCount() == 250,
            "粘土端口未完整保存 250 个粘土球");
        ItemStack synchronizedStack = new ItemStack(Items.CLAY_BALL, 250);
        var synchronizedInventory = PlasticMoldingChamberBlockEntity.createInventory();
        synchronizedInventory.setItem(PlasticMoldingChamberBlockEntity.CLAY_SLOT, synchronizedStack);
        check(synchronizedInventory.getItem(PlasticMoldingChamberBlockEntity.CLAY_SLOT).getCount() == 250,
            "client-side menu inventory truncated a synchronized clay stack to 64");
        check(PlasticraftTestData.items(chamber.clayItemHandler()).insertItem(0, new ItemStack(Items.CLAY_BALL), false).getCount() == 1,
            "粘土端口超过 250 个默认上限仍可插入");
        PlasticMoldingChamberBlockEntity fullRestored = new PlasticMoldingChamberBlockEntity(
            PlasticraftBlockEntities.PLASTIC_MOLDING_CHAMBER.get(),
            chamber.getBlockPos(),
            chamber.getBlockState()
        );
        PlasticraftTestData.read(helper.getLevel().registryAccess(), chamber.saveWithoutMetadata(helper.getLevel().registryAccess()), fullRestored::loadWithComponents);
        check(fullRestored.inventory().getItem(PlasticMoldingChamberBlockEntity.CLAY_SLOT).getCount() == 250,
            "存档往返截断了 250 个粘土球");
        checkClayMenuTransfers(helper, chamber);
        try (var tx = Transaction.openRoot()) {
            check(chamber.clayItemHandler().extract(0, ItemResource.of(Items.CLAY_BALL), 250, tx) == 250,
                "黏土端口未能取出完整的超大堆叠");
            tx.commit();
        }
        check(chamber.setClayLimit(1, chamber.revision()).accepted(), "valid clay limit was rejected");
        ItemStack remainder = PlasticraftTestData.items(chamber.clayItemHandler()).insertItem(
            0,
            new ItemStack(Items.CLAY_BALL, 2),
            false
        );
        check(remainder.getCount() == 1 && PlasticraftTestData.items(chamber.clayItemHandler()).getStackInSlot(0).getCount() == 1,
            "clay capability inserted a second ball above limit one");
        ItemStack nonClay = new ItemStack(Items.STONE, 1);
        check(ItemStack.matches(PlasticraftTestData.items(chamber.clayItemHandler()).insertItem(0, nonClay, false), nonClay),
            "clay filter accepted another item");

        PlasticMoldingChamberBlockEntity restored = new PlasticMoldingChamberBlockEntity(
            PlasticraftBlockEntities.PLASTIC_MOLDING_CHAMBER.get(),
            chamber.getBlockPos(),
            chamber.getBlockState()
        );
        PlasticraftTestData.read(helper.getLevel().registryAccess(), chamber.getUpdateTag(helper.getLevel().registryAccess()), restored::handleUpdateTag);
        check(restored.clayLimit() == 1, "client/reload tag lost the clay slot limit");

        check(chamber.replaceEditableModel(cubeModel(8.0D), chamber.revision()).accepted(),
            "redstone test model was rejected");
        var registries = helper.getLevel().registryAccess();
        var full = (ClientboundBlockEntityDataPacket) chamber.getUpdatePacket();
        PlasticraftTestData.read(registries, full.getTag(), restored::handleUpdateTag);
        check(restored.model().equals(chamber.model()), "模型更改后未同步新的蓝图");
        var syncedModel = restored.model();
        fillStagingMelt(chamber, 333);
        var delta = (ClientboundBlockEntityDataPacket) chamber.getUpdatePacket();
        PlasticraftTestData.read(registries, delta.getTag(), restored::handleUpdateTag);
        check(restored.model() == syncedModel && restored.stagingLayers().equals(chamber.stagingLayers()),
            "机器更新重新加载了蓝图或遗漏了熔体变化");
        BlockPos signal = chamber.getBlockPos().east();
        helper.getLevel().setBlockAndUpdate(signal, Blocks.REDSTONE_BLOCK.defaultBlockState());
        tick(chamber, 1);
        check(chamber.isLocked(), "redstone rising edge did not latch a lock request");
        check(chamber.unlock().accepted(), "latched redstone request could not be cancelled");
        tick(chamber, 1);
        check(!chamber.isLocked(), "steady high redstone retriggered without a rising edge");
        helper.getLevel().setBlockAndUpdate(signal, Blocks.AIR.defaultBlockState());
        tick(chamber, 1);
        helper.getLevel().setBlockAndUpdate(signal, Blocks.REDSTONE_BLOCK.defaultBlockState());
        tick(chamber, 1);
        check(chamber.isLocked(), "second redstone rising edge did not lock");
        check(chamber.unlock().accepted(), "second redstone request could not be cancelled");
        check(chamber.setProductionMode(MoldingProductionMode.SINGLE, chamber.revision()).accepted(),
            "single mode was rejected");
        helper.getLevel().setBlockAndUpdate(signal, Blocks.AIR.defaultBlockState());
        tick(chamber, 1);
        helper.getLevel().setBlockAndUpdate(signal, Blocks.REDSTONE_BLOCK.defaultBlockState());
        tick(chamber, 1);
        check(!chamber.isLocked(), "single mode responded to redstone");
        helper.succeed();
    }

    @GameTest(timeoutTicks = 20)
    @EmptyTemplate(value = "9x7x9", floor = true)
    @TestHolder(description = "手动和物流投料时，粘土槽和多色熔体槽可以独立装满")
    static void clayAndMeltHaveIndependentCapacity(ExtendedGameTestHelper helper) {
        var chamber = placeChamber(helper, new BlockPos(4, 2, 2));
        var clay = ItemResource.of(Items.CLAY_BALL);
        var melt = FluidResource.of(PlasticraftFluids.UNIVERSAL_PLASTIC_MELT.get());
        var fluids = chamber.fluidHandler();
        var items = chamber.clayItemHandler();
        try (var tx = Transaction.openRoot()) {
            check(items.insert(0, clay, 251, tx) == 250, "水平物流超出粘土数量上限");
            check(fluids.getCapacityAsLong(0, melt) == 16000 && fluids.insert(0, melt, 16001, tx) == 16000,
                "粘土槽装满后熔体槽未保留完整的 16 B 容量");
        }
        try (var tx = Transaction.openRoot()) {
            check(fluids.insert(0, melt, 16000, tx) == 16000, "回滚后暂存罐未恢复完整容量");
            try (var nested = Transaction.open(tx)) {
                check(items.insert(0, clay, 251, nested) == 250, "装满熔体后粘土槽的物流上限发生了变化");
            }
            tx.commit();
        }
        var player = helper.makeTickingMockServerPlayerInLevel(GameType.SURVIVAL);
        player.setPos(Vec3.atCenterOf(chamber.getBlockPos()));
        chamber.openMenu(player);
        var slot = player.containerMenu.getSlot(PlasticMoldingChamberBlockEntity.CLAY_SLOT);
        check(slot.getMaxStackSize() == 250 && slot.safeInsert(new ItemStack(Items.CLAY_BALL, 251)).getCount() == 1
            && slot.getItem().getCount() == 250, "菜单投料受熔体余量影响");
        player.discard();
        helper.succeed();
    }

    @GameTest(timeoutTicks = 20)
    @EmptyTemplate(value = "9x7x9", floor = true)
    @TestHolder(description = "同材质熔体按颜色限量，抽空、保存和拆装后仍需确认才能解除限量")
    static void meltLimitsSurviveEmptyingAndReplacement(ExtendedGameTestHelper helper) {
        var relative = new BlockPos(4, 2, 2);
        var chamber = placeChamber(helper, relative);
        var level = helper.getLevel();
        var pos = chamber.getBlockPos();
        var player = helper.makeTickingMockServerPlayerInLevel(GameType.SURVIVAL);
        player.setPos(Vec3.atCenterOf(pos));
        chamber.openMenu(player);
        var session = ((PlasticMoldingChamberMenu) player.containerMenu).sessionId();
        var fluids = PlasticraftTestData.fluids(chamber.fluidHandler());
        var red = new FluidStack(PlasticMaterial.UNIVERSAL.melt(), 8000);
        PlasticMeltColor.set(red, DyeColor.RED);
        var blue = red.copy();
        PlasticMeltColor.set(blue, DyeColor.BLUE);
        var execute = FluidTransfer.EXECUTE;
        var action = MoldingMachineAction.TOGGLE_MELT_LIMIT;
        int color = DyeColor.RED.getId();
        check(fluids.fill(red, execute) == 8000, "首层红色熔体未能注入");
        check(fluids.fill(new FluidStack(PlasticMaterial.CLEAR.melt(), 1), execute) == 0, "暂存槽混入了另一种塑料");
        check(chamber.applyMachineAction(player, session, chamber.revision(), action, color).accepted(), "空手锁定熔体失败");
        check(fluids.fill(red, execute) == 0 && fluids.fill(blue, execute) == 8000 && fluids.fill(blue, execute) == 0,
            "红色限量挤占了蓝色空间或突破了总容量");
        check(fluids.drain(red, execute).getAmount() == 8000 && chamber.meltLimits().amount(DyeColor.RED) == 8000,
            "抽空红色熔体后限量丢失");
        check(fluids.drain(blue, execute).getAmount() == 8000 && fluids.fill(red.copyWithAmount(9000), execute) == 8000,
            "抽空后补充的红色熔体超过了限量");
        check(fluids.fill(blue.copyWithAmount(500), execute) == 500, "保存前补充第二层失败");
        var registries = level.registryAccess();
        var state = chamber.getBlockState();
        var restored = new PlasticMoldingChamberBlockEntity(pos, state);
        PlasticraftTestData.read(registries, chamber.saveWithoutMetadata(registries), restored::loadWithComponents);
        check(restored.stagingLayers().equals(chamber.stagingLayers()) && restored.meltLimits().equals(chamber.meltLimits()),
            "重新加载后各色熔体的数量、顺序或限量发生了变化");
        player.closeContainer();
        var drops = Block.getDrops(state, level, pos, chamber, null, ItemStack.EMPTY);
        ItemStack drop = drops.stream().filter(stack -> stack.is(state.getBlock().asItem())).findFirst().orElseThrow();
        check(level.destroyBlock(pos, false), "拆除成型舱失败");
        var replaced = placeChamber(helper, relative);
        state.getBlock().setPlacedBy(level, pos, state, player, drop);
        replaced.openMenu(player);
        session = ((PlasticMoldingChamberMenu) player.containerMenu).sessionId();
        check(replaced.meltLimits().amount(DyeColor.RED) == 8000, "成型舱掉落物未携带限量");
        var prompt = replaced.applyMachineAction(player, session, replaced.revision(), action, color);
        check(prompt.reason().equals("confirm_melt_unlock") && replaced.meltLimits().amount(DyeColor.RED) == 8000,
            "首次点击已锁定颜色时未要求再次确认");
        check(replaced.applyMachineAction(player, session, replaced.revision(), action, color).accepted()
            && replaced.meltLimits().isEmpty(), "再次点击原色未解除限量");
        var refill = PlasticraftTestData.fluids(replaced.fluidHandler());
        int capacity = PlasticMoldingChamberBlockEntity.STAGING_TANK_CAPACITY;
        for (var fluid : List.of(red.copyWithAmount(capacity), blue.copyWithAmount(capacity))) {
            int id = PlasticMeltColor.get(fluid).getId();
            check(refill.fill(fluid, execute) == capacity
                && replaced.applyMachineAction(player, session, replaced.revision(), action, id).accepted()
                && refill.drain(fluid, execute).getAmount() == capacity, "未能分别锁定两种颜色的满槽上限");
        }
        var limitTag = replaced.saveWithoutMetadata(registries);
        PlasticraftTestData.read(registries, limitTag, restored::loadWithComponents);
        check(restored.stagingLayers().isEmpty() && restored.meltLimits().equals(replaced.meltLimits()),
            "空色标上限之和超过槽容量时，重载丢失了独立限量");
        var blockItem = Block.getDrops(state, level, pos, replaced, null, ItemStack.EMPTY).stream()
            .filter(stack -> stack.is(state.getBlock().asItem())).findFirst().orElseThrow();
        var ops = registries.createSerializationContext(NbtOps.INSTANCE);
        var savedDrop = ItemStack.CODEC.encodeStart(ops, blockItem).getOrThrow();
        var loadedDrop = ItemStack.CODEC.parse(ops, savedDrop).getOrThrow();
        check(ItemStack.isSameItemSameComponents(blockItem, loadedDrop), "多种满槽限量未能随成型舱物品保存");
        player.discard();
        helper.succeed();
    }

    private static void checkClayMenuTransfers(ExtendedGameTestHelper helper, PlasticMoldingChamberBlockEntity chamber) {
        var player = helper.makeTickingMockServerPlayerInLevel(GameType.SURVIVAL);
        player.setPos(Vec3.atCenterOf(chamber.getBlockPos()));
        chamber.openMenu(player);
        var menu = (PlasticMoldingChamberMenu) player.containerMenu;
        int clay = PlasticMoldingChamberBlockEntity.CLAY_SLOT;
        int total = menu.getSlot(clay).getItem().getCount();
        int stackSize = Items.CLAY_BALL.getDefaultMaxStackSize();
        menu.clicked(clay, 0, ContainerInput.PICKUP, player);
        check(menu.getCarried().is(Items.CLAY_BALL) && menu.getCarried().getCount() == stackSize
            && menu.getSlot(clay).getItem().getCount() == total - stackSize, "左键从熔体槽捞取粘土球时未按一组拆分");
        menu.clicked(clay, 1, ContainerInput.PICKUP, player);
        int stored = total - stackSize + 1;
        check(menu.getCarried().getCount() == stackSize - 1 && menu.getSlot(clay).getItem().getCount() == stored,
            "右键向熔体槽投入粘土球时未精确转移一颗");
        int first = PlasticMoldingChamberMenu.PLAYER_SLOT_START;
        menu.clicked(first, 0, ContainerInput.PICKUP, player);
        menu.clicked(clay, 0, ContainerInput.SWAP, player);
        check(menu.getCarried().isEmpty() && player.getInventory().getItem(0).getCount() == stackSize
            && menu.getSlot(clay).getItem().getCount() == stored - stackSize
            && player.getInventory().countItem(Items.CLAY_BALL) == 2 * stackSize - 1, "数字键取出粘土球时数量有误");
        menu.clicked(clay, 0, ContainerInput.SWAP, player);
        check(player.getInventory().getItem(0).getCount() == stackSize && menu.getSlot(clay).getItem().getCount() == stored - stackSize,
            "已占用的快捷栏与槽内超大粘土球堆叠发生了交换");
        menu.clicked(clay, 0, ContainerInput.QUICK_MOVE, player);
        check(menu.getSlot(clay).getItem().isEmpty() && player.getInventory().countItem(Items.CLAY_BALL) == total
            && menu.getCarried().isEmpty(), "快捷捞取粘土球未将余量全部移入背包");
        for (int index = first; index < PlasticMoldingChamberMenu.PLAYER_SLOT_END; index++) {
            var stack = menu.getSlot(index).getItem();
            if (stack.is(Items.CLAY_BALL)) {
                check(stack.getCount() <= stack.getMaxStackSize(), "快捷捞取粘土球产生了超出上限的背包堆叠");
                menu.clicked(index, 0, ContainerInput.QUICK_MOVE, player);
            }
        }
        check(menu.getSlot(clay).getItem().getCount() == total && player.getInventory().countItem(Items.CLAY_BALL) == 0
            && menu.getCarried().isEmpty(), "从背包快捷投入的粘土球未完整回到熔体槽");
        player.closeContainer();
        player.discard();
    }

    @GameTest(timeoutTicks = 20)
    @EmptyTemplate(value = "9x7x9", floor = true)
    @TestHolder(description = "The chamber fills its printing component, moves to a voxel, then consumes one mB per printing tick")
    static void printingSkipsClayAndStartsAutomatically(ExtendedGameTestHelper helper) {
        PlasticMoldingChamberBlockEntity chamber = placeChamber(helper, new BlockPos(4, 2, 2));
        EditableMoldingModel printingModel = EditableMoldingModel.empty().withElements(List.of(MoldingElement.cube(
            "Printing Cube",
            new MoldingVec3(8.0D, 8.0D, 8.0D),
            new MoldingVec3(19.0D, 19.0D, 19.0D)
        )));
        check(chamber.replaceEditableModel(printingModel, chamber.revision()).accepted(),
            "printing model was rejected");
        check(chamber.formingMode() == MoldingFormingMode.CASTING,
            "chamber without a printing component did not select casting");

        helper.getLevel().setBlockAndUpdate(
            chamber.getBlockPos().above(),
            PlasticraftBlocks.PLASTIC_3D_PRINTING_COMPONENT.get().defaultBlockState()
        );
        check(helper.getLevel().getBlockEntity(chamber.getBlockPos().above())
                instanceof Plastic3DPrintingComponentBlockEntity,
            "printing component did not create its internal melt storage");
        check(
            helper.getLevel().getBlockState(chamber.getBlockPos().above())
                .getValue(Plastic3DPrintingComponentBlock.FACING) == Direction.NORTH,
            "printing component did not copy the chamber facing"
        );
        check(chamber.formingMode() == MoldingFormingMode.PRINTING,
            "installing the printing component did not select printing");
        assertRegionShapes(chamber, 3);
        assertEnclosedCabinSelectionShapes(chamber);
        helper.getLevel().setBlockAndUpdate(chamber.getBlockPos().above(), Blocks.AIR.defaultBlockState());
        check(chamber.formingMode() == MoldingFormingMode.CASTING,
            "removing the printing component did not restore casting");
        assertRegionShapes(chamber, 0);
        helper.getLevel().setBlockAndUpdate(
            chamber.getBlockPos().above(),
            PlasticraftBlocks.PLASTIC_3D_PRINTING_COMPONENT.get().defaultBlockState()
        );
        chamber.inventory().setItem(
            PlasticMoldingChamberBlockEntity.CLAY_SLOT,
            new ItemStack(Items.CLAY_BALL, 64)
        );
        PlasticraftTestData.charge(chamber.energyStorage(), MoldingPowerBridge.capacity());
        check(
            helper.getLevel().getBlockState(chamber.getBlockPos().above())
                .getValue(Plastic3DPrintingComponentBlock.POWERED),
            "printing component did not follow the chamber powered model"
        );
        check(chamber.requestLock().accepted(), "printing model did not lock with its component");
        check(chamber.requiredClayBalls() == 0 && chamber.moldedClayBalls() == 0,
            "printing reserved clay");
        check(chamber.batchFluidCapacity() == 333, "printing model did not calculate its full 333 mB batch");
        check(PlasticraftTestData.fluids(chamber.fluidHandler()).fill(
            new FluidStack(PlasticraftFluids.UNIVERSAL_PLASTIC_MELT.get(), 333),
            FluidTransfer.EXECUTE
        ) == 333, "printing staging tank rejected its melt");

        tick(chamber, 1);
        check(chamber.batchFluidAmount() == 250 && chamber.stagingFluidAmount() == 83,
            "chamber did not pump exactly 250 mB into the printing component");
        check(chamber.machineState() == PlasticMoldingMachineState.MOLD_READY
                && chamber.moldFillProgress() == 0
                && !chamber.hasMoldCollision(),
            "printing entered the clay animation or mold collision state");
        check(chamber.beginProcessing().isEmpty(), "a giant-anvil transaction started printing");
        tick(chamber, 1);
        check(chamber.batchFluidAmount() == chamber.batchFluidCapacity()
                && chamber.stagingFluidAmount() == 0
                && chamber.machineState() == PlasticMoldingMachineState.PROCESS_READY,
            "printing component did not receive the complete model batch");
        var port = PlasticraftTestData.fluids(chamber.fluidHandler());
        var extracted = port.drain(17, FluidTransfer.EXECUTE);
        check(extracted.getAmount() == 17 && port.fill(extracted, FluidTransfer.EXECUTE) == 17,
            "打印就绪时未能抽取并补回熔体");
        tick(chamber, 2);
        check(chamber.batchFluidAmount() == chamber.batchFluidCapacity() && chamber.stagingFluidAmount() == 0,
            "打印就绪后被抽取的熔体未自动补齐");
        tick(chamber, 1);
        check(chamber.batchFluidAmount() == chamber.batchFluidCapacity()
                && chamber.machineState() == PlasticMoldingMachineState.PROCESSING
                && chamber.printingProgress() == 0
                && chamber.printingMotion().to().equals(MoldingPrinterMotion.DEFAULT_POSITION),
            "full printing component did not start automatically without consuming melt early");
        tick(chamber, 1);
        check(chamber.batchFluidAmount() == chamber.batchFluidCapacity()
                && chamber.printingProgress() == 0,
            "printing consumed material before the print head arrived");
        tick(chamber, chamber.printingMotion().durationTicks());
        check(chamber.batchFluidAmount() == chamber.batchFluidCapacity() - 1,
            "printing component did not consume exactly 1 mB after arriving");
        check(chamber.printingProgress() == 1
                && chamber.machineState() == PlasticMoldingMachineState.PROCESSING,
            "printing did not reveal the first voxel after consuming its full material share");
        check(chamber.inventory().getItem(PlasticMoldingChamberBlockEntity.CLAY_SLOT).getCount() == 64
                && chamber.moldedClayBalls() == 0,
            "printing consumed clay after it started");
        helper.getLevel().setBlockAndUpdate(chamber.getBlockPos().above(), Blocks.AIR.defaultBlockState());
        check(chamber.machineState() == PlasticMoldingMachineState.EDITABLE
                && chamber.printingProgress() == 0
                && chamber.printingTotal() == 0
                && chamber.activeProcessingSnapshot().isEmpty(),
            "breaking the active printing component did not stop and clear the interrupted print");
        helper.getLevel().setBlockAndUpdate(
            chamber.getBlockPos().above(),
            PlasticraftBlocks.PLASTIC_3D_PRINTING_COMPONENT.get().defaultBlockState()
        );
        check(chamber.machineState() == PlasticMoldingMachineState.EDITABLE
                && chamber.requestLock().accepted(),
            "a replacement printing component could not start a fresh cycle after interruption");
        chamber.inventory().setItem(PlasticMoldingChamberBlockEntity.RESOURCE_SLOT, ModBlocks.SPACETIME_SUPERCOMPUTER.asStack());
        fillStagingMelt(chamber, 333);
        int beforePump = chamber.energyStored();
        tick(chamber, 1);
        check(chamber.batchFluidAmount() == 333 && chamber.machineState() == PlasticMoldingMachineState.PROCESS_READY
            && chamber.energyStored() == beforePump - MoldingPowerBridge.energyPerWorkingTick(),
            "超算打印泵未以一刻工作电量泵满超过 250 mB 的批次");
        helper.succeed();
    }

    @GameTest(timeoutTicks = 20)
    @EmptyTemplate(value = "17x7x9", floor = true)
    @TestHolder(description = "同格堆叠超算以四倍速注泥，双格超算合并三层注泥并以十六倍速泵至容量上限")
    static void acceleratedCasting(ExtendedGameTestHelper helper) {
        int cost = MoldingPowerBridge.energyPerWorkingTick();
        for (int count : List.of(1, 2)) {
            var chamber = placeChamber(helper, new BlockPos(count == 1 ? 4 : 12, 2, 2));
            check(chamber.replaceEditableModel(cubeModel(28), chamber.revision()).accepted(), "浇铸模型未载入");
            chamber.inventory().setItem(PlasticMoldingChamberBlockEntity.RESOURCE_SLOT, ModBlocks.SPACETIME_SUPERCOMPUTER.asStack(2));
            if (count == 2) {
                chamber.inventory().setItem(PlasticMoldingChamberBlockEntity.RESOURCE_SLOT_2, ModBlocks.SPACETIME_SUPERCOMPUTER.asStack());
            }
            check(chamber.requestLock().accepted(), "超算浇铸未锁定");
            int clay = chamber.requiredClayBalls();
            int claySlot = PlasticMoldingChamberBlockEntity.CLAY_SLOT;
            chamber.inventory().setItem(claySlot, new ItemStack(Items.CLAY_BALL, clay));
            int speed = count == 1 ? 4 : 16;
            int fillTicks = Math.ceilDiv(12, speed);
            int capacity = chamber.batchFluidCapacity();
            int rate = 250 * speed;
            int pumpTicks = Math.ceilDiv(capacity, rate);
            int budget = (fillTicks + pumpTicks) * cost;
            PlasticraftTestData.charge(chamber.energyStorage(), budget);
            for (int step = 1; step <= fillTicks; step++) {
                tick(chamber, 1);
                int progress = Math.min(12, step * speed);
                int consumed = Math.ceilDiv(clay * (progress / 4), 3);
                check(chamber.moldFillProgress() == progress && chamber.moldedClayBalls() == consumed
                    && chamber.inventory().getItem(claySlot).getCount() == clay - consumed
                    && chamber.energyStored() == budget - step * cost, count + " 格超算注泥进度、分层扣泥或单刻用电错误");
            }
            fillStagingMelt(chamber, capacity + 1);
            for (int step = 1; step <= pumpTicks; step++) {
                tick(chamber, 1);
                int pumped = Math.min(capacity, step * rate);
                check(chamber.batchFluidAmount() == pumped && chamber.stagingFluidAmount() == capacity + 1 - pumped
                    && chamber.energyStored() == (pumpTicks - step) * cost, count + " 格超算泵速、批次容量或单刻用电错误");
            }
        }
        helper.succeed();
    }

    @GameTest(timeoutTicks = 20)
    @EmptyTemplate(value = "25x7x9", floor = true)
    @TestHolder(description = "同一模型由单路额定电网供电时，超算打印按资源槽数量加速完成且保留在槽内")
    static void acceleratedPrintingOnRatedGrid(ExtendedGameTestHelper helper) {
        var model = EditableMoldingModel.empty().withElements(List.of(MoldingElement.cube("打印样件",
            new MoldingVec3(16, 16, 16), new MoldingVec3(22, 22, 22))));
        int normalTicks = 0;
        int x = 4;
        for (int speed : List.of(1, 4, 16)) {
            var chamber = placeChamber(helper, new BlockPos(x, 2, 3));
            x += 8;
            var pos = chamber.getBlockPos();
            helper.getLevel().setBlockAndUpdate(pos.above(), PlasticraftBlocks.PLASTIC_3D_PRINTING_COMPONENT.getDefaultState());
            var generatorPos = pos.north();
            helper.getLevel().setBlockAndUpdate(generatorPos, ModBlocks.CREATIVE_GENERATOR.getDefaultState());
            if (!(helper.getLevel().getBlockEntity(generatorPos) instanceof CreativeGeneratorBlockEntity generator)) {
                throw helper.assertionException("未安装单机电网的发电机");
            }
            generator.setPower(MoldingPowerBridge.RATED_POWER_KW);
            new PowerGrid(helper.getLevel()).add(generator, chamber);
            check(chamber.isGridWorking() && chamber.energyStored() == 0, "打印测试未从空缓冲的单路额定电网启动");
            if (speed >= 4) {
                chamber.inventory().setItem(PlasticMoldingChamberBlockEntity.RESOURCE_SLOT, ModBlocks.SPACETIME_SUPERCOMPUTER.asStack());
            }
            if (speed == 16) {
                chamber.inventory().setItem(PlasticMoldingChamberBlockEntity.RESOURCE_SLOT_2, ModBlocks.SPACETIME_SUPERCOMPUTER.asStack());
            }
            check(chamber.replaceEditableModel(model, chamber.revision()).accepted(), "打印模型未载入");
            fillStagingMelt(chamber, chamber.batchFluidCapacity());
            check(chamber.requestLock().accepted(), "打印未锁定");
            int ticks = 0;
            while (!chamber.printingDischargeOpen() && ticks < 600) {
                int before = chamber.energyStored();
                tick(chamber, 1);
                ticks++;
                check(chamber.energyStored() >= before && chamber.waitReason() != MoldingWaitReason.MISSING_POWER,
                    "打印单刻用电超过额定供电");
            }
            var bounds = PlasticMoldingChamberStructure.regionBounds(pos, Direction.NORTH);
            var products = helper.getLevel().getEntitiesOfClass(UniversalPlasticEntity.class, bounds);
            check(chamber.printingDischargeOpen() && products.size() == 1, "打印未产出唯一塑料制品");
            if (speed == 1) {
                normalTicks = ticks;
            } else {
                check(Math.abs(ticks - Math.ceilDiv(normalTicks, speed)) <= 4,
                    speed + " 倍打印耗时偏离预期，普通 " + normalTicks + " 刻，超算 " + ticks + " 刻");
                check(ItemStack.matches(chamber.inventory().getItem(PlasticMoldingChamberBlockEntity.RESOURCE_SLOT),
                    ModBlocks.SPACETIME_SUPERCOMPUTER.asStack()), "打印消耗了时空超算");
                int animation = Math.max(1, PlasticMoldingChamberBlockEntity.PRINTING_DOOR_ANIMATION_TICKS / speed);
                tick(chamber, animation - 1);
                check(chamber.printingDoorState() == MoldingPrintingDoorState.OPENING, "加速出料舱门提前结束开门");
                tick(chamber, 1);
                check(chamber.printingDoorState() == MoldingPrintingDoorState.OPEN, "加速出料舱门未准时打开");
                products.getFirst().discard();
                tick(chamber, 1);
                check(chamber.printingDoorState() == MoldingPrintingDoorState.CLOSING, "出料后未触发关门");
                tick(chamber, animation);
                check(chamber.printingDoorState() == MoldingPrintingDoorState.CLOSED, "加速出料舱门未准时关闭");
            }
        }
        helper.succeed();
    }

    @GameTest(timeoutTicks = 20)
    @EmptyTemplate(value = "9x7x9", floor = true)
    @TestHolder(description = "Right-clicking the printing component opens the chamber GUI")
    static void printingComponentOpensChamberMenu(ExtendedGameTestHelper helper) {
        PlasticMoldingChamberBlockEntity chamber = placeChamber(helper, new BlockPos(4, 2, 2));
        BlockPos componentPos = chamber.getBlockPos().above();
        helper.getLevel().setBlockAndUpdate(
            componentPos,
            PlasticraftBlocks.PLASTIC_3D_PRINTING_COMPONENT.get().defaultBlockState()
        );
        ServerPlayer player = helper.makeTickingMockServerPlayerInLevel(GameType.SURVIVAL);
        player.setPos(Vec3.atCenterOf(componentPos));
        check(
            helper.getLevel().getBlockState(componentPos).useWithoutItem(
                helper.getLevel(),
                player,
                new BlockHitResult(Vec3.atCenterOf(componentPos), Direction.NORTH, componentPos, false)
            ).consumesAction(),
            "printing component interaction was not consumed"
        );
        check(
            player.containerMenu instanceof PlasticMoldingChamberMenu,
            "printing component did not open the chamber GUI"
        );
        player.discard();
        helper.succeed();
    }

    @GameTest(timeoutTicks = 20)
    @EmptyTemplate(value = "9x7x9", floor = true)
    @TestHolder(description = "Printing components install above the chamber from every face without opening its GUI")
    static void printingComponentInstallsFromAnyChamberFace(ExtendedGameTestHelper helper) {
        PlasticMoldingChamberBlockEntity chamber = placeChamber(helper, new BlockPos(4, 2, 2));
        BlockPos pos = chamber.getBlockPos();
        BlockPos componentPos = pos.above();
        ServerPlayer player = helper.makeTickingMockServerPlayerInLevel(GameType.SURVIVAL);
        player.setPos(Vec3.atCenterOf(pos).add(0, 0, -2));
        for (GameType mode : List.of(GameType.SURVIVAL, GameType.CREATIVE)) {
            player.setGameMode(mode);
            for (Direction face : Direction.values()) {
                for (InteractionHand hand : InteractionHand.values()) {
                    for (boolean sneaking : List.of(false, true)) {
                        player.setShiftKeyDown(sneaking);
                        player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
                        player.setItemInHand(InteractionHand.OFF_HAND, ItemStack.EMPTY);
                        ItemStack stack = new ItemStack(PlasticraftBlocks.PLASTIC_3D_PRINTING_COMPONENT.asItem(), 2);
                        player.setItemInHand(hand, stack);
                        BlockHitResult hit = new BlockHitResult(Vec3.atCenterOf(pos).relative(face, 0.5), face, pos, false);
                        if (hand == InteractionHand.OFF_HAND) {
                            check(!player.gameMode.useItemOn(player, helper.getLevel(), player.getMainHandItem(),
                                InteractionHand.MAIN_HAND, hit).consumesAction(), "main hand swallowed offhand installation");
                        }
                        check(player.gameMode.useItemOn(player, helper.getLevel(), stack, hand, hit).consumesAction(),
                            "component installation failed from " + face + " using " + hand + " sneaking=" + sneaking);
                        BlockState installed = helper.getLevel().getBlockState(componentPos);
                        check(installed.is(PlasticraftBlocks.PLASTIC_3D_PRINTING_COMPONENT.get())
                            && installed.getValue(Plastic3DPrintingComponentBlock.FACING)
                                == chamber.getBlockState().getValue(PlasticMoldingChamberBlock.FACING),
                            "component was not installed above and aligned with the chamber");
                        check(stack.getCount() == (mode == GameType.CREATIVE ? 2 : 1), "installation consumed the wrong count");
                        check(player.containerMenu == player.inventoryMenu, "installation opened the chamber GUI");
                        helper.getLevel().removeBlock(componentPos, false);
                    }
                }
            }
        }
        check(PlasticraftAdvancementGameTests.done(player, "printing"), "安装打印组件后未获得打印进度");
        player.setGameMode(GameType.SURVIVAL);
        player.setShiftKeyDown(false);
        player.setItemInHand(InteractionHand.OFF_HAND, ItemStack.EMPTY);
        ItemStack stack = new ItemStack(PlasticraftBlocks.PLASTIC_3D_PRINTING_COMPONENT.asItem(), 2);
        player.setItemInHand(InteractionHand.MAIN_HAND, stack);
        BlockHitResult hit = new BlockHitResult(Vec3.atCenterOf(pos), Direction.NORTH, pos, false);
        helper.getLevel().setBlockAndUpdate(componentPos, Blocks.STONE.defaultBlockState());
        check(player.gameMode.useItemOn(player, helper.getLevel(), stack, InteractionHand.MAIN_HAND, hit)
            == InteractionResult.FAIL, "blocked installation did not fail");
        check(helper.getLevel().getBlockState(componentPos).is(Blocks.STONE)
            && stack.getCount() == 2 && player.containerMenu == player.inventoryMenu,
            "blocked installation replaced the obstruction, consumed an item, or opened the GUI");
        helper.getLevel().setBlockAndUpdate(componentPos, PlasticraftBlocks.PLASTIC_3D_PRINTING_COMPONENT.get().defaultBlockState());
        player.gameMode.useItemOn(player, helper.getLevel(), stack, InteractionHand.MAIN_HAND, hit);
        check(stack.getCount() == 2 && player.containerMenu instanceof PlasticMoldingChamberMenu,
            "an installed component did not preserve the normal chamber GUI interaction");
        player.closeContainer();
        player.discard();
        helper.succeed();
    }

    @GameTest(timeoutTicks = 20)
    @EmptyTemplate(value = "3x3x3", floor = true)
    @TestHolder(description = "Printing voxels scan Y layers with X rows and alternating Z directions")
    static void printingPlanUsesSnakeOrder(ExtendedGameTestHelper helper) {
        EditableMoldingModel model = EditableMoldingModel.empty().withElements(List.of(
            MoldingElement.cube("First", new MoldingVec3(18, 20, 18), new MoldingVec3(19, 21, 19)),
            MoldingElement.cube("First Row End", new MoldingVec3(18, 20, 30), new MoldingVec3(19, 21, 31)),
            MoldingElement.cube("Second Row Start", new MoldingVec3(19, 20, 30), new MoldingVec3(20, 21, 31)),
            MoldingElement.cube("Second Row End", new MoldingVec3(19, 20, 18), new MoldingVec3(20, 21, 19)),
            MoldingElement.cube("Later Y", new MoldingVec3(18, 22, 18), new MoldingVec3(19, 23, 19))
        ));
        MoldingPrintingPlan plan = MoldingPrintingPlan.create(model, MoldingModelBaker.bake(model));
        check(plan.size() == 5, "printing plan added cells outside the model");
        check(plan.voxelAt(0).equals(new MoldingPrintingVoxel(18, 20, 18)),
            "printing plan did not begin at the north end of its first row");
        check(plan.voxelAt(1).equals(new MoldingPrintingVoxel(18, 20, 30)),
            "printing plan did not advance south along the first row");
        check(plan.voxelAt(2).equals(new MoldingPrintingVoxel(19, 20, 30)),
            "printing plan did not move one pixel east at the row end");
        check(plan.voxelAt(3).equals(new MoldingPrintingVoxel(19, 20, 18)),
            "printing plan did not reverse north along the second row");
        check(plan.voxelAt(4).equals(new MoldingPrintingVoxel(18, 22, 18)),
            "printing plan did not advance to the next Y layer last");
        helper.succeed();
    }

    @GameTest(timeoutTicks = 20)
    @EmptyTemplate(value = "3x3x3", floor = true)
    @TestHolder(description = "Printing occupancy, slope fragments, closed pixels, and rotated dihedrals stay exact")
    static void printingGeometryStaysClosedAndMatchesOccupancy(ExtendedGameTestHelper helper) {
        assertPrintingPlanPreservesSlopedPixelGeometry();
        assertPrintingOccupancyAndPrintedSurfaceStayExact();
        assertPrintingPartialSlopeKeepsFragmentArea();
        assertPrintingRotatedCubeDihedralsStayClosed();
        helper.succeed();
    }

    private static void assertPrintingPlanPreservesSlopedPixelGeometry() {
        MoldingElement source = MoldingElement.cube(
            "Sloped Sheet",
            new MoldingVec3(12.0D, 22.5D, 16.0D),
            new MoldingVec3(36.0D, 25.5D, 32.0D)
        );
        MoldingElement sloped = new MoldingElement(
            source.id(),
            source.name(),
            source.groupId(),
            source.from(),
            source.to(),
            new MoldingTransform(
                MoldingVec3.ZERO,
                new MoldingVec3(0.0D, 0.0D, 30.0D),
                MoldingVec3.ONE,
                source.transform().pivot()
            ),
            source.visible(),
            source.locked()
        );
        EditableMoldingModel slopedModel = EditableMoldingModel.empty().withElements(List.of(sloped));
        var slopedBaked = MoldingModelBaker.bake(slopedModel);
        MoldingPrintingPlan slopedPlan = MoldingPrintingPlan.create(slopedModel, slopedBaked);
        check(slopedPlan.size() > slopedBaked.volumeMask().volume(),
            "printing plan still omitted slope intersections without a sampled cell center");

        var sampled = slopedBaked.volumeMask();
        var intersecting = slopedPlan.voxelMask();
        boolean foundBoundaryCell = false;
        for (int index = 0; index < slopedPlan.size(); index++) {
            MoldingPrintingVoxel voxel = slopedPlan.voxelAt(index);
            if (!sampled.get(voxel.x(), voxel.y(), voxel.z())) {
                foundBoundaryCell = true;
                break;
            }
        }
        check(foundBoundaryCell, "printing slope regression did not exercise a boundary-only cell");

        EditableMoldingModel solid = EditableMoldingModel.empty().withElements(List.of(MoldingElement.cube(
            "Solid",
            new MoldingVec3(8.0D, 8.0D, 8.0D),
            new MoldingVec3(40.0D, 40.0D, 40.0D)
        )));
        var solidHull = MoldingModelBaker.createManufacturedGeometry(solid, 1.0D).collisionHulls().getFirst();
        List<MoldingQuad> closedCell = MoldingModelBaker.clipConvexHullToCell(solidHull, 20, 20, 20);
        check(closedCell.size() == 6, "an interior printed pixel was not closed on all six sides");
        Set<MoldingVec3> normals = new HashSet<>();
        closedCell.forEach(quad -> normals.add(quad.normal()));
        check(normals.size() == 6, "an interior printed pixel repeated or omitted a closing face");
        check(intersecting.volume() == slopedPlan.size(), "printing plan and intersecting mask diverged");
    }

    private static void assertPrintingOccupancyAndPrintedSurfaceStayExact() {
        EditableMoldingModel aligned = EditableMoldingModel.empty().withElements(List.of(MoldingElement.cube(
            "Aligned",
            new MoldingVec3(16.0D, 16.0D, 16.0D),
            new MoldingVec3(24.0D, 24.0D, 24.0D)
        )));
        checkIntersectingMaskMatchesCsg(aligned, "aligned cube");

        EditableMoldingModel sloped = rotatedCube(
            "Sloped",
            new MoldingVec3(12.0D, 22.5D, 16.0D),
            new MoldingVec3(36.0D, 25.5D, 32.0D),
            new MoldingVec3(0.0D, 0.0D, 30.0D)
        );
        checkIntersectingMaskMatchesCsg(sloped, "30 degree slope");

        EditableMoldingModel yawed = rotatedCube(
            "Yawed",
            new MoldingVec3(18.0D, 18.0D, 18.0D),
            new MoldingVec3(30.0D, 26.0D, 30.0D),
            new MoldingVec3(0.0D, 45.0D, 0.0D)
        );
        checkIntersectingMaskMatchesCsg(yawed, "yawed cube");

        MoldingConvexHull solidHull = MoldingModelBaker.createManufacturedGeometry(aligned, 1.0D)
            .collisionHulls()
            .getFirst();
        for (MoldingQuad quad : MoldingModelBaker.clipConvexHullToCell(solidHull, 20, 20, 20)) {
            MoldingVec3 cross = quad.second().subtract(quad.first()).cross(quad.third().subtract(quad.first()));
            check(cross.dot(quad.normal()) > 0.0D,
                "clipped interior cell winding disagreed with its face normal");
        }

        var slopedBaked = MoldingModelBaker.bake(sloped);
        MoldingPrintingPlan slopedPlan = MoldingPrintingPlan.create(sloped, slopedBaked);
        MoldingPrintedGeometry printed = MoldingPrintedGeometry.prepare(sloped, slopedPlan);
        printed.advanceTo(slopedPlan.size());
        check(printed.surfaceTriangles().size() >= 12 && printed.surfaceTriangles().size() <= 24,
            "fully printed slope triangle count was " + printed.surfaceTriangles().size());
        check(printed.capTriangles().isEmpty(),
            "fully printed slope kept voxel staircase caps on the exterior");
        double slopedArea = MoldingPrintedGeometry.triangleListArea(printed.surfaceTriangles());
        double slopedFragments = printedFaceFragmentArea(sloped, slopedPlan, slopedPlan.size());
        check(
            Math.abs(slopedArea - slopedFragments) <= Math.max(1.0E-4D, 1.0E-3D * Math.max(slopedArea, slopedFragments)),
            "fully printed slope area diverged: " + slopedArea + " vs " + slopedFragments
        );
        for (MoldingPrintedGeometry.PrintedTriangle triangle : printed.surfaceTriangles()) {
            MoldingVec3 cross = triangle.second().subtract(triangle.first())
                .cross(triangle.third().subtract(triangle.first()));
            check(cross.dot(triangle.normal()) > 0.0D,
                "printed slope winding disagreed with its face normal");
        }

        MoldingPrintingPlan alignedPlan = MoldingPrintingPlan.create(aligned, MoldingModelBaker.bake(aligned));
        MoldingPrintedGeometry alignedPrinted = MoldingPrintedGeometry.prepare(aligned, alignedPlan);
        alignedPrinted.advanceTo(alignedPlan.size());
        check(alignedPrinted.surfaceTriangles().size() == 12,
            "fully printed cube triangle count was " + alignedPrinted.surfaceTriangles().size());
        check(alignedPrinted.capTriangles().isEmpty(),
            "fully printed cube kept interior voxel caps");
        check(
            Math.abs(MoldingPrintedGeometry.triangleListArea(alignedPrinted.surfaceTriangles()) - 384.0D) <= 0.05D,
            "fully printed cube lost original faces"
        );
    }

    private static void assertPrintingPartialSlopeKeepsFragmentArea() {
        EditableMoldingModel sloped = rotatedCube(
            "Sloped",
            new MoldingVec3(12.0D, 22.5D, 16.0D),
            new MoldingVec3(36.0D, 25.5D, 32.0D),
            new MoldingVec3(0.0D, 0.0D, 30.0D)
        );
        MoldingPrintingPlan slopedPlan = MoldingPrintingPlan.create(sloped, MoldingModelBaker.bake(sloped));
        int partial = Math.max(8, slopedPlan.size() / 3);
        MoldingPrintedGeometry printed = MoldingPrintedGeometry.prepare(sloped, slopedPlan);
        printed.advanceTo(partial);
        double printedArea = MoldingPrintedGeometry.triangleListArea(printed.surfaceTriangles());
        double fragmentArea = printedFaceFragmentArea(sloped, slopedPlan, partial);
        check(fragmentArea > 1.0D, "partial slope fragment area was empty: " + fragmentArea);
        check(
            printedArea + 1.0E-3D >= 0.98D * fragmentArea,
            "partial slope printed area was smaller than occupancy fragments: "
                + printedArea + " vs " + fragmentArea
        );
        check(
            printedArea <= fragmentArea * 1.08D + 0.05D,
            "partial slope webbed across unprinted face area: " + printedArea + " vs " + fragmentArea
        );
        for (MoldingPrintedGeometry.PrintedTriangle triangle : printed.surfaceTriangles()) {
            MoldingVec3 cross = triangle.second().subtract(triangle.first())
                .cross(triangle.third().subtract(triangle.first()));
            check(cross.dot(triangle.normal()) > 0.0D,
                "partial printed slope winding disagreed with its face normal");
        }

        EditableMoldingModel concave = EditableMoldingModel.empty().withElements(List.of(
            MoldingElement.cube("ArmX", new MoldingVec3(16.0D, 20.0D, 16.0D), new MoldingVec3(28.0D, 24.0D, 20.0D)),
            MoldingElement.cube("ArmZ", new MoldingVec3(16.0D, 20.0D, 16.0D), new MoldingVec3(20.0D, 24.0D, 28.0D))
        ));
        MoldingPrintingPlan concavePlan = MoldingPrintingPlan.create(concave, MoldingModelBaker.bake(concave));
        int concavePartial = Math.max(8, concavePlan.size() / 2);
        MoldingPrintedGeometry concavePrinted = MoldingPrintedGeometry.prepare(concave, concavePlan);
        concavePrinted.advanceTo(concavePartial);
        double concavePrintedArea = MoldingPrintedGeometry.triangleListArea(concavePrinted.surfaceTriangles());
        double concaveFragments = printedFaceFragmentArea(concave, concavePlan, concavePartial);
        check(
            concavePrintedArea + 1.0E-3D >= 0.98D * concaveFragments,
            "concave occupancy printed area was smaller than fragments: "
                + concavePrintedArea + " vs " + concaveFragments
        );
        check(
            concavePrintedArea <= concaveFragments * 1.08D + 0.05D,
            "concave occupancy webbed across unprinted face area: "
                + concavePrintedArea + " vs " + concaveFragments
        );
    }

    private static void assertPrintingRotatedCubeDihedralsStayClosed() {
        EditableMoldingModel sloped = rotatedCube(
            "Sloped",
            new MoldingVec3(12.0D, 22.5D, 16.0D),
            new MoldingVec3(36.0D, 25.5D, 32.0D),
            new MoldingVec3(0.0D, 0.0D, 30.0D)
        );
        MoldingPrintingPlan plan = MoldingPrintingPlan.create(sloped, MoldingModelBaker.bake(sloped));
        MoldingPrintedGeometry full = MoldingPrintedGeometry.prepare(sloped, plan);
        full.advanceTo(plan.size());
        check(full.capTriangles().isEmpty(), "fully printed rotated cube kept outer voxel caps");
        checkDihedralsCovered(sloped, full.surfaceTriangles(), "full print");
        checkCapsAvoidOriginalFaces(sloped, full.capTriangles(), "full print");

        MoldingPrintedGeometry partial = MoldingPrintedGeometry.prepare(sloped, plan);
        int partialCount = Math.max(8, plan.size() / 3);
        partial.advanceTo(partialCount);
        checkCapsAvoidOriginalFaces(sloped, partial.capTriangles(), "partial print");
        checkPrintedDihedralCellsCovered(sloped, plan, partialCount, partial.surfaceTriangles());
    }

    @GameTest(timeoutTicks = 20)
    @EmptyTemplate(value = "9x7x9", floor = true)
    @TestHolder(description = "Printing accepts only x/z 8..40 and y 1..33")
    static void printingUsesReducedWorkspace(ExtendedGameTestHelper helper) {
        check(MoldingPrinterMotion.DEFAULT_POSITION.equals(new MoldingVec3(16.0D, 32.0D, 16.0D)),
            "printing head did not use the raised default position");
        PlasticMoldingChamberBlockEntity chamber = placeChamber(helper, new BlockPos(4, 2, 2));
        helper.getLevel().setBlockAndUpdate(
            chamber.getBlockPos().above(),
            PlasticraftBlocks.PLASTIC_3D_PRINTING_COMPONENT.get().defaultBlockState()
        );
        Plastic3DPrintingComponentBlockEntity component = helper.getLevel().getBlockEntity(
            chamber.getBlockPos().above()
        ) instanceof Plastic3DPrintingComponentBlockEntity result ? result : null;
        if (component == null) throw new PlasticraftTestFailure("printing component block entity was missing");
        FluidStack fullComponent = new FluidStack(
            PlasticraftFluids.UNIVERSAL_PLASTIC_MELT.get(),
            Plastic3DPrintingComponentBlockEntity.CAPACITY
        );
        check(Plastic3DPrintingComponentBlockEntity.CAPACITY == 8192
                && component.fillFromChamber(fullComponent, FluidTransfer.EXECUTE) == 8192
                && component.fluidAmount() == 8192
                && component.fillFromChamber(
                    fullComponent.copyWithAmount(1),
                    FluidTransfer.EXECUTE
                ) == 0,
            "printing component did not enforce its exact 8192 mB capacity");
        check(component.consumeForPrinting(8192, FluidTransfer.EXECUTE).getAmount() == 8192,
            "printing component could not drain its full 8192 mB capacity");
        var plane = EditableMoldingModel.empty().withElements(List.of(MoldingElement.cube(
            "底部平面", new MoldingVec3(8, 1, 8), new MoldingVec3(40, 1, 40))));
        check(chamber.replaceEditableModel(plane, chamber.revision()).accepted() && chamber.requestLock().accepted(),
            "打印区底面不能锁定");
        var plan = chamber.printingPlan();
        check(plan.size() == 32 * 32, "底面生成了重复或缺失的打印位置");
        for (int step = 0; step < plan.size(); step++) {
            var pixel = plan.voxelAt(step);
            check(pixel.x() >= 8 && pixel.x() < 40 && pixel.z() >= 8 && pixel.z() < 40 && pixel.y() == 1,
                "打印头越过工作区边界 " + pixel);
        }
        check(chamber.unlock().accepted(), "打印底面解锁失败");
        EditableMoldingModel maximum = EditableMoldingModel.empty().withElements(List.of(MoldingElement.cube(
            "Maximum Printing Volume",
            new MoldingVec3(8.0D, 1.0D, 8.0D),
            new MoldingVec3(40.0D, 33.0D, 40.0D)
        )));
        check(chamber.replaceEditableModel(maximum, chamber.revision()).accepted(),
            "maximum printing model could not be staged");
        check(chamber.modelFitsWorkspace() && chamber.requestLock().accepted(),
            "maximum printing volume did not lock");
        check(chamber.printingTotal() == 32768 && chamber.batchFluidCapacity() == 8192,
            "maximum printing volume or melt requirement was incorrect");
        check(chamber.unlock().accepted(), "maximum printing model could not be unlocked");

        EditableMoldingModel tooWide = EditableMoldingModel.empty().withElements(List.of(MoldingElement.cube(
            "Too Wide For Printer",
            new MoldingVec3(7.0D, 1.0D, 8.0D),
            new MoldingVec3(40.0D, 33.0D, 40.0D)
        )));
        check(chamber.replaceEditableModel(tooWide, chamber.revision()).accepted(),
            "oversized printing model could not be staged");
        PlasticMoldingChamberBlockEntity.MachineOutcome wideResult = chamber.requestLock();
        check(!chamber.modelFitsWorkspace()
                && !wideResult.accepted()
                && wideResult.reason().equals("model_too_large"),
            "printing accepted geometry outside the centered 32x32 area");

        EditableMoldingModel tooLow = EditableMoldingModel.empty().withElements(List.of(MoldingElement.cube(
            "Too Low For Printer",
            new MoldingVec3(8.0D, 0.0D, 8.0D),
            new MoldingVec3(40.0D, 33.0D, 40.0D)
        )));
        check(chamber.replaceEditableModel(tooLow, chamber.revision()).accepted(),
            "too-low printing model could not be staged");
        PlasticMoldingChamberBlockEntity.MachineOutcome lowResult = chamber.requestLock();
        check(!chamber.modelFitsWorkspace()
                && !lowResult.accepted()
                && lowResult.reason().equals("model_too_large"),
            "printing accepted geometry below the centered volume");

        EditableMoldingModel tooHigh = EditableMoldingModel.empty().withElements(List.of(MoldingElement.cube(
            "Too High For Printer",
            new MoldingVec3(8.0D, 1.0D, 8.0D),
            new MoldingVec3(40.0D, 34.0D, 40.0D)
        )));
        check(chamber.replaceEditableModel(tooHigh, chamber.revision()).accepted(),
            "too-high printing model could not be staged");
        PlasticMoldingChamberBlockEntity.MachineOutcome highResult = chamber.requestLock();
        check(!chamber.modelFitsWorkspace()
                && !highResult.accepted()
                && highResult.reason().equals("model_too_large"),
            "printing accepted geometry above the centered volume");
        helper.succeed();
    }

    @GameTest(timeoutTicks = 20)
    @EmptyTemplate(value = "9x7x9", floor = true)
    @TestHolder(description = "Structure disks preserve embedded models, clear independent copies, and replace native data atomically")
    static void blueprintDiskAtomicStoreAndOfflineLoad(ExtendedGameTestHelper helper) throws BlueprintException {
        PlasticMoldingChamberBlockEntity chamber = placeChamber(helper, new BlockPos(4, 2, 2));
        ServerPlayer player = helper.makeTickingMockServerPlayerInLevel(GameType.SURVIVAL);
        player.setPos(Vec3.atCenterOf(chamber.getBlockPos()));
        MoldingSessionSnapshot session = chamber.openSession(player, true);
        check(!chamber.inventory().canPlaceItem(
            PlasticMoldingChamberBlockEntity.DISK_SLOT,
            new ItemStack(ModItems.DISK.get())
        ), "ordinary AnvilCraft disk was accepted by the molding chamber");
        ItemStack emptyStructureDisk = new ItemStack(ModItems.STRUCTURE_DISK.get());
        check(!MoldingBlueprintDisk.hasBlueprintData(emptyStructureDisk),
            "empty structure disk was marked as containing a molding blueprint");
        check(chamber.inventory().canPlaceItem(
            PlasticMoldingChamberBlockEntity.DISK_SLOT,
            emptyStructureDisk
        ), "AnvilCraft structure disk was rejected by the molding chamber");
        chamber.inventory().setItem(
            PlasticMoldingChamberBlockEntity.DISK_SLOT,
            emptyStructureDisk
        );
        EditableMoldingModel storedModel = cubeModel(8.0D).withName("Disk Atomic Model");
        check(chamber.replaceEditableModel(storedModel, chamber.revision()).accepted(), "disk model was rejected");
        MoldingBlueprintService.OperationResult stored = MoldingBlueprintService.storeModel(
            player,
            chamber,
            session.sessionId(),
            chamber.revision(),
            "",
            false
        );
        ItemStack disk = chamber.inventory().getItem(PlasticMoldingChamberBlockEntity.DISK_SLOT);
        MoldingBlueprint embedded = MoldingBlueprintDisk.read(disk).orElseThrow(
            () -> new PlasticraftTestFailure("stored disk did not contain a valid embedded blueprint")
        );
        check(MoldingBlueprintDisk.hasBlueprintData(disk),
            "stored structure disk was missing the lightweight molding blueprint marker");
        check(MoldingBlueprintDisk.previewToken(disk).equals(
                MoldingBlueprintDisk.SCHEMA_VERSION + ":" + embedded.modelHash()
            ), "stored structure disk preview token did not track its model hash");
        check(embedded.ownerId().equals(player.getUUID()), "disk owner was not the player who clicked store");
        check(embedded.modelHash().equals(chamber.bakedModel().modelHash()), "disk hash did not match the locked model");
        MoldingBlueprint shared = MoldingBlueprintLibrary.read(
            player.level().getServer(),
            stored.selectedFileId(),
            stored.fileRevision()
        );
        check(shared.ownerId().equals(player.getUUID()), "shared file owner was not the storing player");

        ItemStack originalDisk = disk.copy();
        player.setItemInHand(InteractionHand.MAIN_HAND, disk.copy());
        player.setShiftKeyDown(false);
        PlayerInteractEvent.RightClickItem ordinaryUse = NeoForge.EVENT_BUS.post(
            new PlayerInteractEvent.RightClickItem(player, InteractionHand.MAIN_HAND)
        );
        check(!ordinaryUse.isCanceled() && ItemStack.matches(player.getMainHandItem(), originalDisk),
            "ordinary structure disk use was intercepted or erased the molding model");
        for (InteractionHand hand : InteractionHand.values()) {
            ItemStack independentCopy = originalDisk.copy();
            independentCopy.set(ModComponents.DISPLAY_ITEM, new StoredItem(new ItemStack(Items.STONE)));
            player.setItemInHand(hand, independentCopy);
            player.setShiftKeyDown(true);
            PlayerInteractEvent.RightClickItem clearUse = NeoForge.EVENT_BUS.post(
                new PlayerInteractEvent.RightClickItem(player, hand)
            );
            check(clearUse.isCanceled() && clearUse.getCancellationResult().consumesAction(),
                "sneak-use did not consume the molding disk clear interaction in " + hand);
            check(MoldingBlueprintDisk.isStructureDisk(independentCopy)
                    && !independentCopy.has(ModComponents.DISK_DATA)
                    && !independentCopy.has(ModComponents.DISPLAY_ITEM)
                    && MoldingBlueprintDisk.read(independentCopy).isEmpty()
                    && MoldingBlueprintDisk.stateToken(independentCopy).isEmpty(),
                "sneak-use left data or a display item on the cleared structure disk in " + hand);
            check(MoldingBlueprintDisk.read(originalDisk).orElseThrow().modelHash().equals(embedded.modelHash()),
                "clearing a copied disk changed the original embedded model");
            check(MoldingBlueprintLibrary.read(player.level().getServer(), stored.selectedFileId(), stored.fileRevision())
                    .modelHash().equals(embedded.modelHash()),
                "clearing a disk deleted or changed its shared model");
            player.setItemInHand(hand, ItemStack.EMPTY);
        }
        player.setShiftKeyDown(false);
        check(chamber.replaceEditableModel(cubeModel(4.0D).withName("Replacement Draft"), chamber.revision()).accepted(),
            "replacement draft was rejected");
        String occupiedToken = MoldingBlueprintDisk.stateToken(disk);
        BlueprintException overwriteConfirmation = expectBlueprintFailure(() -> MoldingBlueprintService.storeModel(
            player,
            chamber,
            session.sessionId(),
            chamber.revision(),
            occupiedToken,
            false
        ));
        check(overwriteConfirmation.reason().equals("confirm_disk_overwrite"),
            "occupied disk store did not require confirmation");
        MoldingBlueprintService.OperationResult overwritten = MoldingBlueprintService.storeModel(
            player,
            chamber,
            session.sessionId(),
            chamber.revision(),
            occupiedToken,
            true
        );
        check(MoldingBlueprintDisk.read(chamber.inventory().getItem(PlasticMoldingChamberBlockEntity.DISK_SLOT))
                .orElseThrow(() -> new PlasticraftTestFailure("confirmed store erased the disk blueprint"))
                .modelHash().equals(chamber.bakedModel().modelHash()),
            "confirmed store did not replace the disk model");
        MoldingBlueprintLibrary.delete(player, overwritten.selectedFileId(), overwritten.fileRevision());
        chamber.inventory().setItem(PlasticMoldingChamberBlockEntity.DISK_SLOT, originalDisk);
        ItemStack restoredDisk = chamber.inventory().getItem(PlasticMoldingChamberBlockEntity.DISK_SLOT);

        var originalElement = storedModel.elements().getFirst();
        var changed = new MoldingElement(originalElement.id(), "已锁定", originalElement.groupId(), originalElement.from(),
            originalElement.to(), originalElement.transform(), true, true);
        var newModel = storedModel.withElements(List.of(changed));
        var changedDisk = MoldingBlueprintDisk.writeCopy(
            restoredDisk, embedded.revise(embedded.name(), newModel, System.currentTimeMillis())
        );
        chamber.inventory().setItem(PlasticMoldingChamberBlockEntity.DISK_SLOT, changedDisk);
        var overwrite = expectBlueprintFailure(() -> MoldingBlueprintService.writeSharedModelToDisk(
            player, chamber, session.sessionId(), chamber.revision(), stored.selectedFileId(), stored.fileRevision(),
            MoldingBlueprintDisk.stateToken(changedDisk), false
        ));
        check(overwrite.reason().equals("confirm_disk_overwrite"), "相同几何的共享模型无确认覆盖了不同的锁定和名称");
        chamber.inventory().setItem(PlasticMoldingChamberBlockEntity.DISK_SLOT, restoredDisk);
        ItemStack beforeStaleWrite = restoredDisk.copy();
        BlueprintException staleFile = expectBlueprintFailure(() ->
            MoldingBlueprintService.writeSharedModelToDisk(
                player,
                chamber,
                session.sessionId(),
                chamber.revision(),
                stored.selectedFileId(),
                stored.fileRevision() + 1L,
                MoldingBlueprintDisk.stateToken(restoredDisk),
                true
            )
        );
        check(staleFile.reason().equals("stale_file_revision"), "stale shared write returned the wrong reason");
        check(ItemStack.matches(beforeStaleWrite, chamber.inventory().getItem(PlasticMoldingChamberBlockEntity.DISK_SLOT)),
            "failed shared write damaged the disk");

        MoldingBlueprintLibrary.delete(player, stored.selectedFileId(), stored.fileRevision());
        FluidStack melt = new FluidStack(PlasticraftFluids.UNIVERSAL_PLASTIC_MELT.get(), 500);
        check(PlasticraftTestData.fluids(chamber.fluidHandler()).fill(melt, FluidTransfer.EXECUTE) == 500,
            "staging tank rejected the disk-load preservation fluid");
        String diskToken = MoldingBlueprintDisk.stateToken(restoredDisk);
        var hidden = new MoldingElement(originalElement.id(), originalElement.name(), originalElement.groupId(), originalElement.from(),
            originalElement.to(), originalElement.transform(), false, false);
        check(chamber.replaceEditableModel(storedModel.withElements(List.of(hidden)), chamber.revision()).accepted(), "隐藏草稿载入失败");
        BlueprintException confirmation = expectBlueprintFailure(() -> MoldingBlueprintService.loadDiskModel(
            player,
            chamber,
            session.sessionId(),
            chamber.revision(),
            diskToken,
            false
        ));
        check(confirmation.reason().equals("confirm_model_overwrite"), "draft overwrite did not require confirmation");
        MoldingBlueprintService.loadDiskModel(
            player,
            chamber,
            session.sessionId(),
            chamber.revision(),
            diskToken,
            true
        );
        check(chamber.machineState() == PlasticMoldingMachineState.EDITABLE, "disk load unexpectedly locked the model");
        check(chamber.bakedModel().modelHash().equals(embedded.modelHash()), "disk load lost its embedded geometry");
        check(chamber.stagingFluidAmount() == 500, "disk load changed the independent staging tank");

        EditableMoldingModel oversizedModel = cubeModel(49.0D).withName("Oversized Disk Model");
        MoldingBlueprint oversizedBlueprint = MoldingBlueprint.create(
            oversizedModel,
            player.getUUID(),
            player.getGameProfile().name(),
            System.currentTimeMillis()
        );
        ItemStack blockStructureDisk = originalDisk.copy();
        blockStructureDisk.set(ModComponents.STRUCTURE_DISK_DATA, new StructureDiskData(
            "test_structure.nbt",
            "Test Block Structure",
            player.getUUID(),
            Direction.NORTH,
            5,
            5,
            5,
            false
        ));
        blockStructureDisk.set(ModComponents.DISPLAY_ITEM, new StoredItem(new ItemStack(Items.STONE)));
        ItemStack nativeDisk = blockStructureDisk.copy();
        nativeDisk.remove(ModComponents.DISK_DATA);
        for (ItemStack nativeDataDisk : List.of(nativeDisk, blockStructureDisk)) {
            check(!MoldingBlueprintDisk.hasBlueprintData(nativeDataDisk)
                    && MoldingBlueprintDisk.read(nativeDataDisk).isEmpty()
                    && MoldingBlueprintDisk.previewToken(nativeDataDisk).isEmpty(),
                "native structure data did not take precedence over an embedded molding model");
            ItemStack beforeUse = nativeDataDisk.copy();
            player.setItemInHand(InteractionHand.MAIN_HAND, nativeDataDisk);
            player.setShiftKeyDown(true);
            PlayerInteractEvent.RightClickItem nativeUse = NeoForge.EVENT_BUS.post(
                new PlayerInteractEvent.RightClickItem(player, InteractionHand.MAIN_HAND)
            );
            check(!nativeUse.isCanceled() && ItemStack.matches(beforeUse, nativeDataDisk),
                "molding disk clearing intercepted or modified a native structure disk");
        }
        player.setShiftKeyDown(false);
        player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
        String originalStructureToken = MoldingBlueprintDisk.stateToken(blockStructureDisk);
        ItemStack changedDisplay = blockStructureDisk.copy();
        changedDisplay.set(ModComponents.DISPLAY_ITEM, new StoredItem(new ItemStack(Items.DIRT)));
        check(!originalStructureToken.equals(MoldingBlueprintDisk.stateToken(changedDisplay)),
            "changing the disk display item did not invalidate a pending overwrite");
        ItemStack oversizedDisk = MoldingBlueprintDisk.writeCopy(
            blockStructureDisk,
            oversizedBlueprint
        );
        check(!oversizedDisk.has(ModComponents.STRUCTURE_DISK_DATA)
                && !oversizedDisk.has(ModComponents.DISPLAY_ITEM),
            "molding blueprint disk retained replaced native structure data or its display item");
        check(blockStructureDisk.has(ModComponents.STRUCTURE_DISK_DATA)
                && blockStructureDisk.has(ModComponents.DISPLAY_ITEM)
                && originalStructureToken.equals(MoldingBlueprintDisk.stateToken(blockStructureDisk)),
            "writing the replacement disk mutated its source copy");
        check(MoldingBlueprintDisk.read(oversizedDisk).isPresent(),
            "oversized model could not be stored on a structure disk");
        check(MoldingModelBounds.visible(oversizedModel)
                .orElseThrow()
                .sizeBlocks()
                .equals(new MoldingVec3(3.0625D, 3.0625D, 3.0625D)),
            "oversized disk model dimensions did not preserve the manufactured size");
        chamber.inventory().setItem(PlasticMoldingChamberBlockEntity.DISK_SLOT, oversizedDisk);
        MoldingBlueprintService.loadDiskModel(
            player,
            chamber,
            session.sessionId(),
            chamber.revision(),
            MoldingBlueprintDisk.stateToken(oversizedDisk),
            true
        );
        check(chamber.machineState() == PlasticMoldingMachineState.EDITABLE,
            "oversized structure disk model did not remain editable after loading");
        check(chamber.bakedModel().modelHash().equals(oversizedBlueprint.modelHash()),
            "oversized structure disk model did not replace the current draft");
        check(chamber.stagingFluidAmount() == 500,
            "oversized structure disk load changed the independent staging tank");
        player.discard();
        helper.succeed();
    }

    @GameTest(timeoutTicks = 20)
    @EmptyTemplate(value = "9x7x9", floor = true)
    @TestHolder(description = "菜单与水平物流共用资源过滤，切换和清除过滤保留原有物品")
    static void resourceFiltersApplyToMenuAndAutomation(ExtendedGameTestHelper helper) {
        var chamber = placeChamber(helper, new BlockPos(4, 2, 2));
        var player = helper.makeTickingMockServerPlayerInLevel(GameType.SURVIVAL);
        player.setPos(Vec3.atCenterOf(chamber.getBlockPos()));
        chamber.openMenu(player);
        var menu = (PlasticMoldingChamberMenu) player.containerMenu;
        int index = PlasticMoldingChamberBlockEntity.RESOURCE_SLOT;
        var slot = menu.getSlot(index);
        var port = Objects.requireNonNull(helper.getLevel().getCapability(Capabilities.Item.BLOCK, chamber.getBlockPos(), Direction.EAST));
        check(!MoldingResourceFilter.CREATIVE_GENERATOR.selectable(chamber.formingMode())
            && MoldingResourceFilter.NONE.selectable(chamber.formingMode()),
            "资源槽菜单应隐藏创造发电机，并保留清除过滤选项");
        for (var filter : MoldingResourceFilter.values()) {
            if (filter == MoldingResourceFilter.SPACE_OVERCOMPRESSOR) {
                check(!chamber.applyMachineAction(player, menu.sessionId(), chamber.revision(), MoldingMachineAction.SET_RESOURCE_FILTER,
                    filter.protocolId()).accepted(), "铸造模式接受了空间超压器过滤");
                continue;
            }
            check(chamber.applyMachineAction(player, menu.sessionId(), chamber.revision(), MoldingMachineAction.SET_RESOURCE_FILTER,
                filter.protocolId()).accepted() && menu.resourceFilter(0) == filter, "菜单未同步资源过滤项 " + filter);
            for (var candidate : MoldingResourceFilter.values()) {
                if (candidate == MoldingResourceFilter.NONE) {
                    continue;
                }
                var stack = candidate.displayStack();
                boolean accepts = candidate != MoldingResourceFilter.SPACE_OVERCOMPRESSOR
                    && (filter == MoldingResourceFilter.NONE || candidate == filter);
                check(slot.mayPlace(stack) == accepts && chamber.inventory().canPlaceItem(index, stack) == accepts,
                    filter + " 手动投料错误处理 " + candidate);
                try (var tx = Transaction.openRoot()) {
                    check(port.insert(1, ItemResource.of(stack), 1, tx) == (accepts ? 1 : 0),
                        filter + " 水平物流错误处理 " + candidate);
                }
                check(!slot.hasItem(), "未提交的自动投料改变了资源槽");
            }
        }
        var compressor = ModBlocks.SPACE_OVERCOMPRESSOR.asStack();
        var top = chamber.getBlockPos().above();
        helper.getLevel().setBlockAndUpdate(top, PlasticraftBlocks.PLASTIC_3D_PRINTING_COMPONENT.getDefaultState());
        check(chamber.setResourceFilter(0, MoldingResourceFilter.SPACE_OVERCOMPRESSOR, chamber.revision()).accepted()
            && slot.mayPlace(compressor) && chamber.inventory().canPlaceItem(index, compressor), "打印模式不能设置过滤或放入空间超压器");
        try (var tx = Transaction.openRoot()) {
            check(port.insert(1, ItemResource.of(compressor), 1, tx) == 1, "打印模式物流拒收空间超压器");
            tx.commit();
        }
        helper.getLevel().removeBlock(top, false);
        check(!chamber.hasSpaceOvercompressor() && menu.resourceFilter(0) == MoldingResourceFilter.NONE
            && ItemStack.matches(slot.getItem(), compressor) && slot.mayPickup(player) && !slot.mayPlace(compressor),
            "拆下打印组件后应清除过滤，原槽超压器只能取出");
        helper.getLevel().setBlockAndUpdate(top, PlasticraftBlocks.PLASTIC_IMPRINTING_COMPONENT.getDefaultState());
        check(chamber.formingMode() == MoldingFormingMode.IMPRINTING && !slot.mayPlace(compressor)
            && !chamber.inventory().canPlaceItem(index, compressor)
            && !chamber.setResourceFilter(0, MoldingResourceFilter.SPACE_OVERCOMPRESSOR, chamber.revision()).accepted(),
            "压印模式接受了空间超压器或其过滤");
        check(ItemStack.matches(slot.remove(1), compressor), "压印模式无法回收原槽超压器");
        helper.getLevel().removeBlock(top, false);
        var computer = ModBlocks.SPACETIME_SUPERCOMPUTER.asStack();
        slot.safeInsert(computer.copy());
        check(chamber.setResourceFilter(0, MoldingResourceFilter.PLASTIC_MELT, chamber.revision()).accepted()
            && ItemStack.matches(slot.getItem(), computer), "切换过滤时丢失原有超算");
        try (var tx = Transaction.openRoot()) {
            check(port.insert(1, ItemResource.of(computer), 1, tx) == 0
                && port.extract(1, ItemResource.of(computer), 1, tx) == 1, "切换过滤后旧物品未被限制为只出不进");
            tx.commit();
        }
        var bucket = PlasticraftItems.UNIVERSAL_PLASTIC_MELT_BUCKET.asStack();
        PlasticMeltColor.set(bucket, DyeColor.RED);
        slot.safeInsert(bucket.copy());
        menu.getSlot(PlasticMoldingChamberMenu.PLAYER_SLOT_START).set(bucket.copy());
        menu.quickMoveStack(player, PlasticMoldingChamberMenu.PLAYER_SLOT_START);
        check(ItemStack.matches(slot.getItem(), bucket.copyWithCount(2)), "快捷移动未将同色熔体桶合堆");
        try (var tx = Transaction.openRoot()) {
            check(port.extract(1, ItemResource.of(bucket), 2, tx) == 2, "水平物流未取出完整的同色熔体桶堆叠");
            tx.commit();
        }
        check(chamber.setResourceFilter(0, MoldingResourceFilter.NONE, chamber.revision()).accepted(), "左格未清除熔体过滤");
        var second = menu.getSlot(PlasticMoldingChamberBlockEntity.RESOURCE_SLOT_2);
        check(second.safeInsert(bucket.copy()).isEmpty(), "右格未接收同色熔体桶");
        menu.getSlot(PlasticMoldingChamberMenu.PLAYER_SLOT_START).set(bucket.copy());
        menu.quickMoveStack(player, PlasticMoldingChamberMenu.PLAYER_SLOT_START);
        check(!slot.hasItem() && ItemStack.matches(second.getItem(), bucket.copyWithCount(2)), "左格空闲时快捷投料未优先与右格合堆");
        check(slot.safeInsert(computer.copy()).isEmpty() && ItemStack.matches(slot.getItem(), computer), "清除过滤后未恢复手动投入超算");
        helper.getLevel().removeBlock(chamber.getBlockPos(), false);
        var buckets = helper.getLevel().getEntitiesOfClass(ItemEntity.class, new AABB(chamber.getBlockPos()).inflate(1),
            drop -> drop.getItem().is(bucket.getItem()));
        check(buckets.size() == 2 && buckets.stream().allMatch(drop -> ItemStack.matches(drop.getItem(), bucket)),
            "拆机没有逐个掉落保留颜色的熔体桶");
        placeChamber(helper, new BlockPos(4, 2, 2));
        check(!menu.stillValid(player), "原位置更换成型舱后旧菜单仍指向已移除库存");
        player.discard();
        helper.succeed();
    }

    @GameTest(timeoutTicks = 20)
    @EmptyTemplate(value = "9x7x9", floor = true)
    @TestHolder(description = "接管后旧压印菜单不再允许操作磁盘")
    static void takeoverProtectsImprintDisk(ExtendedGameTestHelper helper) {
        var chamber = placeChamber(helper, new BlockPos(4, 2, 2));
        helper.getLevel().setBlockAndUpdate(chamber.getBlockPos().above(),
            PlasticraftBlocks.PLASTIC_IMPRINTING_COMPONENT.getDefaultState());
        var player = helper.makeTickingMockServerPlayerInLevel(GameType.SURVIVAL);
        player.setPos(Vec3.atCenterOf(chamber.getBlockPos()));
        chamber.openMenu(player);
        var menu = (PlasticMoldingChamberMenu) player.containerMenu;
        var other = helper.makeTickingMockServerPlayerInLevel(GameType.SURVIVAL);
        chamber.openSession(other, true);
        menu.getSlot(PlasticMoldingChamberMenu.PLAYER_SLOT_START).set(ModItems.STRUCTURE_DISK.asStack());
        menu.clicked(PlasticMoldingChamberMenu.PLAYER_SLOT_START, 0, ContainerInput.QUICK_MOVE, player);
        check(chamber.inventory().getItem(PlasticMoldingChamberBlockEntity.DISK_SLOT).isEmpty()
            && menu.getSlot(PlasticMoldingChamberMenu.PLAYER_SLOT_START).hasItem(), "旧作者在被接管后仍能插入压印磁盘");
        player.discard();
        other.discard();
        helper.succeed();
    }

    @GameTest(timeoutTicks = 20)
    @EmptyTemplate(value = "9x7x9", floor = true)
    @TestHolder(description = "资源槽上限约束手动、快捷和水平物流投料，重载保留过滤和超大堆叠")
    static void resourceLimitAndPersistence(ExtendedGameTestHelper helper) {
        var chamber = placeChamber(helper, new BlockPos(4, 2, 2));
        var player = helper.makeTickingMockServerPlayerInLevel(GameType.SURVIVAL);
        player.setPos(Vec3.atCenterOf(chamber.getBlockPos()));
        chamber.openMenu(player);
        var menu = (PlasticMoldingChamberMenu) player.containerMenu;
        var port = Objects.requireNonNull(helper.getLevel().getCapability(Capabilities.Item.BLOCK, chamber.getBlockPos(), Direction.SOUTH));
        var item = ModBlocks.SPACETIME_SUPERCOMPUTER.asStack();
        check(menu.resourceLimit(0) == 64 && menu.resourceLimit(1) == 64
            && chamber.setResourceFilter(0, MoldingResourceFilter.SPACETIME_SUPERCOMPUTER, chamber.revision()).accepted(),
            "新资源槽未使用默认上限或无法设置超算过滤");
        check(chamber.applyMachineAction(player, menu.sessionId(), chamber.revision(), MoldingMachineAction.SET_RESOURCE_FILTER_2,
            MoldingResourceFilter.CREATIVE_GENERATOR.protocolId()).accepted()
            && chamber.applyMachineAction(player, menu.sessionId(), chamber.revision(),
                MoldingMachineAction.SET_RESOURCE_LIMIT_2, 2).accepted(),
            "菜单未独立设置右格的过滤或上限");
        var generator = ModBlocks.CREATIVE_GENERATOR.asStack();
        var second = menu.getSlot(PlasticMoldingChamberBlockEntity.RESOURCE_SLOT_2);
        try (var tx = Transaction.openRoot()) {
            check(port.insert(2, ItemResource.of(item), 1, tx) == 0 && port.insert(2, ItemResource.of(generator), 3, tx) == 2,
                "物流端口 2 未遵守右格过滤或容量");
            tx.commit();
        }
        int index = PlasticMoldingChamberBlockEntity.RESOURCE_SLOT;
        var slot = menu.getSlot(index);
        int playerSlot = PlasticMoldingChamberMenu.PLAYER_SLOT_START;
        for (int limit : List.of(1, 3, 128, 256)) {
            check(chamber.applyMachineAction(player, menu.sessionId(), chamber.revision(), MoldingMachineAction.SET_RESOURCE_LIMIT,
                limit).accepted() && menu.resourceLimit(0) == limit && menu.resourceLimit(1) == 2
                && menu.resourceFilter(1) == MoldingResourceFilter.CREATIVE_GENERATOR && !second.mayPlace(item),
                "菜单资源槽的上限和过滤未独立同步 " + limit);
            slot.set(ItemStack.EMPTY);
            try (var tx = Transaction.openRoot()) {
                check(port.insert(1, ItemResource.of(item), limit + 1, tx) == limit, "自动投料未遵守上限 " + limit);
            }
            slot.set(item.copyWithCount(limit - 1));
            menu.getSlot(playerSlot).set(item.copyWithCount(2));
            menu.quickMoveStack(player, playerSlot);
            check(slot.getItem().getCount() == limit && menu.getSlot(playerSlot).getItem().getCount() == 1,
                "快捷投料未按剩余容量合堆 " + limit);
            check(!slot.safeInsert(item.copy()).isEmpty() && slot.getItem().getCount() == limit, "满格仍允许手动投料");
        }
        slot.set(item.copyWithCount(64));
        menu.getSlot(playerSlot).set(ItemStack.EMPTY);
        menu.setCarried(item.copyWithCount(8));
        menu.clicked(-999, 0, ContainerInput.QUICK_CRAFT, player);
        menu.clicked(index, 1, ContainerInput.QUICK_CRAFT, player);
        menu.clicked(playerSlot, 1, ContainerInput.QUICK_CRAFT, player);
        menu.clicked(-999, 2, ContainerInput.QUICK_CRAFT, player);
        check(slot.getItem().getCount() == 68 && menu.getSlot(playerSlot).getItem().getCount() == 4
            && menu.getCarried().isEmpty(), "拖拽分堆未向已有一组超算的资源槽分配物品");
        try (var tx = Transaction.openRoot()) {
            check(port.insert(1, ItemResource.of(item), 60, tx) == 60, "水平投料未补足 128 个超算");
            tx.commit();
        }
        check(chamber.setResourceLimit(0, 128, chamber.revision()).accepted(), "资源上限无法调整至 128");
        menu.clicked(index, 0, ContainerInput.SWAP, player);
        int moved = player.getInventory().getItem(0).getCount();
        check(moved == item.getMaxStackSize() && slot.getItem().getCount() == 128 - moved,
            "数字键取料时未按原版单组上限拆出超算");
        check(slot.safeInsert(player.getInventory().getItem(0)).isEmpty(), "数字键取出的超算无法重新合堆");
        check(chamber.setResourceLimit(0, 1, chamber.revision()).accepted(), "已有存货时不能下调资源上限");
        menu.setCarried(item.copyWithCount(64));
        menu.clicked(index, 0, ContainerInput.PICKUP, player);
        check(slot.getItem().getCount() == 128 && menu.getCarried().getCount() == 64,
            "下调资源上限后点击同种物品反向合堆");
        menu.setCarried(ItemStack.EMPTY);
        menu.getSlot(playerSlot).set(item.copyWithCount(64));
        menu.quickMoveStack(player, playerSlot);
        check(slot.getItem().getCount() == 128 && menu.getSlot(playerSlot).getItem().getCount() == 64,
            "下调资源上限后快捷投料反向增加了背包堆叠");
        check(chamber.setResourceLimit(0, 128, chamber.revision()).accepted(), "未恢复资源槽上限");
        var registries = helper.getLevel().registryAccess();
        var restored = new PlasticMoldingChamberBlockEntity(chamber.getBlockPos(), chamber.getBlockState());
        PlasticraftTestData.read(registries, chamber.saveWithoutMetadata(registries), restored::loadWithComponents);
        check(restored.resourceFilter(0) == MoldingResourceFilter.SPACETIME_SUPERCOMPUTER && restored.resourceLimit(0) == 128
            && ItemStack.matches(restored.inventory().getItem(index), item.copyWithCount(128)), "重载丢失左格过滤、上限或超大堆叠");
        check(restored.resourceFilter(1) == MoldingResourceFilter.CREATIVE_GENERATOR && restored.resourceLimit(1) == 2
            && ItemStack.matches(restored.inventory().getItem(second.getContainerSlot()), generator.copyWithCount(2)),
            "重载丢失右格的发电机、过滤或上限");
        var synced = PlasticMoldingChamberBlockEntity.createInventory();
        synced.setItem(index, restored.inventory().getItem(index).copy());
        check(synced.getItem(index).getCount() == 128, "客户端菜单容器截断超大资源堆叠");
        player.discard();
        helper.succeed();
    }

    @GameTest(timeoutTicks = 20)
    @EmptyTemplate(value = "9x7x9", floor = true)
    @TestHolder(description = "Resource slot accepts every supported input and consumes at most one capacitor per tick")
    static void resourceSlotAcceptsMeltAndCapacitors(ExtendedGameTestHelper helper) {
        PlasticMoldingChamberBlockEntity chamber = placeChamber(helper, new BlockPos(4, 2, 2));
        check(chamber.inventory().canPlaceItem(
            PlasticMoldingChamberBlockEntity.RESOURCE_SLOT,
            PlasticraftItems.UNIVERSAL_PLASTIC_MELT_BUCKET.asStack()
        ), "resource slot rejected a plastic melt bucket");
        check(chamber.inventory().canPlaceItem(
            PlasticMoldingChamberBlockEntity.RESOURCE_SLOT,
            ModItems.CAPACITOR.asStack()
        ), "resource slot rejected a charged capacitor");
        check(!chamber.inventory().canPlaceItem(
            PlasticMoldingChamberBlockEntity.RESOURCE_SLOT,
            ModItems.CAPACITOR_EMPTY.asStack()
        ), "resource slot accepted an empty capacitor");
        check(chamber.inventory().canPlaceItem(
            PlasticMoldingChamberBlockEntity.RESOURCE_SLOT,
            ModItems.MULTIPHASE_TRANSCENDIUM.asStack()
        ), "resource slot rejected Multiphase Transcendium");
        check(chamber.inventory().canPlaceItem(
            PlasticMoldingChamberBlockEntity.RESOURCE_SLOT,
            ModBlocks.CREATIVE_GENERATOR.asStack()
        ), "resource slot rejected a Creative Generator");

        ItemStack meltBucket = PlasticraftItems.UNIVERSAL_PLASTIC_MELT_BUCKET.asStack();
        PlasticMeltColor.set(meltBucket, DyeColor.RED);
        chamber.inventory().setItem(PlasticMoldingChamberBlockEntity.RESOURCE_SLOT_2, meltBucket);
        ServerPlayer player = helper.makeTickingMockServerPlayerInLevel(GameType.SURVIVAL);
        player.setPos(Vec3.atCenterOf(chamber.getBlockPos()));
        chamber.openMenu(player);
        chamber.inventory().setItem(PlasticMoldingChamberBlockEntity.RESOURCE_SLOT, ModItems.CAPACITOR.asStack(2));
        tick(chamber, 1);
        check(chamber.stagingFluidAmount() == FluidInstance.BUCKET_VOLUME,
            "resource-slot melt bucket did not fill staging");
        check(chamber.inventory().getItem(PlasticMoldingChamberBlockEntity.RESOURCE_SLOT_2).is(Items.BUCKET),
            "resource-slot melt bucket did not leave an empty bucket");
        check(PlasticMeltColor.get(chamber.stagingFluid()) == DyeColor.RED,
            "resource-slot melt bucket lost its colour");

        check(chamber.energyStored() == 8_000_000,
            "resource slot did not apply one normal-capacitor charge");
        check(chamber.inventory().getItem(PlasticMoldingChamberBlockEntity.RESOURCE_SLOT).is(ModItems.CAPACITOR)
                && chamber.inventory().getItem(PlasticMoldingChamberBlockEntity.RESOURCE_SLOT).getCount() == 1,
            "resource slot consumed more than one capacitor in one tick");
        check(player.getInventory().countItem(ModItems.CAPACITOR_EMPTY.get()) == 1,
            "blocked empty capacitor did not return to the active player");

        tick(chamber, 1);
        check(chamber.energyStored() == 16_000_000,
            "second game tick did not consume the second capacitor");
        check(chamber.inventory().getItem(PlasticMoldingChamberBlockEntity.RESOURCE_SLOT)
                .is(ModItems.CAPACITOR_EMPTY),
            "final empty capacitor did not remain in the resource slot");
        player.discard();

        ServerPlayer fullPlayer = helper.makeTickingMockServerPlayerInLevel(GameType.SURVIVAL);
        fullPlayer.setPos(Vec3.atCenterOf(chamber.getBlockPos()));
        chamber.openMenu(fullPlayer);
        for (int slot = 0; slot < fullPlayer.getInventory().getContainerSize(); slot++) {
            fullPlayer.getInventory().setItem(slot, new ItemStack(Items.STONE, 64));
        }
        chamber.inventory().setItem(
            PlasticMoldingChamberBlockEntity.RESOURCE_SLOT,
            ModItems.CAPACITOR.asStack(2)
        );
        tick(chamber, 1);
        List<ItemEntity> dropped = helper.getLevel().getEntitiesOfClass(
            ItemEntity.class,
            new AABB(chamber.getBlockPos()).inflate(3.0D),
            item -> item.getItem().is(ModItems.CAPACITOR_EMPTY)
        );
        check(dropped.stream().mapToInt(item -> item.getItem().getCount()).sum() == 1,
            "full player inventory did not drop the empty capacitor");
        fullPlayer.discard();
        helper.succeed();
    }

    @GameTest(timeoutTicks = 20)
    @EmptyTemplate(value = "15x7x15", floor = true)
    @TestHolder(description = "Crafted chambers inherit full or empty super-capacitor energy")
    static void craftingInheritsSuperCapacitorEnergy(ExtendedGameTestHelper helper) {
        CraftingRecipe recipe = helper.getLevel().recipeAccess()
            .byKey(ResourceKey.create(Registries.RECIPE, AnvilcraftPlasticraft.of("plastic_molding_chamber")))
            .filter(holder -> holder.value() instanceof CraftingRecipe)
            .map(holder -> (CraftingRecipe) holder.value())
            .orElseThrow(() -> new PlasticraftTestFailure("plastic molding chamber recipe was not loaded"));
        CraftingInput chargedInput = moldingChamberCraftingInput(ModItems.SUPER_CAPACITOR.asStack());
        CraftingInput emptyInput = moldingChamberCraftingInput(ModItems.SUPER_CAPACITOR_EMPTY.asStack());
        check(recipe.matches(chargedInput, helper.getLevel()), "charged super-capacitor recipe did not match");
        check(recipe.matches(emptyInput, helper.getLevel()), "empty super-capacitor recipe did not match");

        ItemStack chargedResult = recipe.assemble(chargedInput);
        ItemStack emptyResult = recipe.assemble(emptyInput);
        check(chargedResult.is(PlasticraftBlocks.PLASTIC_MOLDING_CHAMBER.asItem()),
            "charged recipe produced the wrong item");
        check(emptyResult.is(PlasticraftBlocks.PLASTIC_MOLDING_CHAMBER.asItem()),
            "empty recipe produced the wrong item");
        check(PlasticMoldingChamberItem.storedEnergy(chargedResult) == MoldingPowerBridge.capacity(),
            "charged recipe did not store one full chamber buffer");
        check(PlasticMoldingChamberItem.storedEnergy(emptyResult) == 0,
            "empty recipe stored unexpected chamber energy");

        PlasticMoldingChamberBlockEntity chargedChamber = placeChamber(helper, new BlockPos(3, 2, 2));
        check(BlockItem.updateCustomBlockEntityTag(
            helper.getLevel(),
            null,
            chargedChamber.getBlockPos(),
            chargedResult
        ), "charged result did not load its block-entity data");
        tick(chargedChamber, 1);
        check(chargedChamber.energyStored() == MoldingPowerBridge.capacity(),
            "placed charged chamber did not retain full energy");
        check(chargedChamber.getBlockState().getValue(PlasticMoldingChamberBlock.POWERED),
            "placed charged chamber did not select the powered model");

        PlasticMoldingChamberBlockEntity emptyChamber = placeChamber(helper, new BlockPos(11, 2, 2));
        check(!BlockItem.updateCustomBlockEntityTag(
            helper.getLevel(),
            null,
            emptyChamber.getBlockPos(),
            emptyResult
        ), "empty result unexpectedly carried block-entity data");
        tick(emptyChamber, 1);
        check(emptyChamber.energyStored() == 0, "placed empty chamber gained unexpected energy");
        check(!emptyChamber.getBlockState().getValue(PlasticMoldingChamberBlock.POWERED),
            "placed empty chamber selected the powered model");
        helper.succeed();
    }

    @GameTest(timeoutTicks = 20)
    @EmptyTemplate(value = "9x7x9", floor = true)
    @TestHolder(description = "Multiphase Transcendium bypasses type validation but never the chamber size limit")
    static void multiphaseTranscendiumOnlyOverridesType(ExtendedGameTestHelper helper) {
        PlasticMoldingChamberBlockEntity chamber = placeChamber(helper, new BlockPos(4, 2, 2));
        EditableMoldingModel invalidChest = cubeModel(8.0D).withRequestedType(MoldingProductTypes.CRATE_ID);
        check(chamber.replaceEditableModel(invalidChest, chamber.revision()).accepted(),
            "invalid chest model could not be staged for override testing");
        PlasticMoldingChamberBlockEntity.MachineOutcome missingOverride = chamber.requestLock();
        check(!missingOverride.accepted() && missingOverride.reason().equals("type_cavity_too_small"),
            "invalid chest locked without a type override");

        int first = PlasticMoldingChamberBlockEntity.RESOURCE_SLOT;
        int second = PlasticMoldingChamberBlockEntity.RESOURCE_SLOT_2;
        chamber.inventory().setItem(first, ModItems.MULTIPHASE_TRANSCENDIUM.asStack());
        chamber.inventory().setItem(second, ModItems.MULTIPHASE_TRANSCENDIUM.asStack());
        check(chamber.requestLock().accepted(), "Multiphase Transcendium did not bypass type validation");
        check(chamber.typeOverrideCommitted() && !chamber.creativeOverrideLocked(),
            "Multiphase Transcendium committed the wrong override mode");
        check(chamber.inventory().getItem(first).getCount() + chamber.inventory().getItem(second).getCount() == 1,
            "两格多相超越金属应仅消耗一枚用于本轮类型覆写");
        check(chamber.unlock().accepted(), "type-overridden model could not be unlocked");
        check(chamber.inventory().getItem(first).getCount() + chamber.inventory().getItem(second).getCount() == 1,
            "解锁返还了已消耗的多相超越金属");

        EditableMoldingModel oversizedChest = cubeModel(49.0D).withRequestedType(MoldingProductTypes.CRATE_ID);
        check(chamber.replaceEditableModel(oversizedChest, chamber.revision()).accepted(),
            "oversized chest model could not be staged for limit testing");
        PlasticMoldingChamberBlockEntity.MachineOutcome oversized = chamber.requestLock();
        check(!oversized.accepted() && oversized.reason().equals("model_too_large"),
            "Multiphase Transcendium bypassed the chamber size limit");
        check(chamber.inventory().getItem(first).getCount() + chamber.inventory().getItem(second).getCount() == 1,
            "尺寸超限的模型消耗了多相超越金属");
        check(chamber.replaceEditableModel(invalidChest, chamber.revision()).accepted() && chamber.requestLock().accepted()
            && chamber.inventory().getItem(first).isEmpty() && chamber.inventory().getItem(second).isEmpty(),
            "第二轮类型覆写未取用另一格的多相超越金属");
        helper.succeed();
    }

    @GameTest(timeoutTicks = 20)
    @EmptyTemplate(value = "9x7x9", floor = true)
    @TestHolder(description = "Creative Generator bypasses size, type, and melt limits and is consumed when processing starts")
    static void creativeGeneratorIsConsumedAtProcessingStart(ExtendedGameTestHelper helper) {
        PlasticMoldingChamberBlockEntity chamber = placeChamber(helper, new BlockPos(4, 2, 2));
        EditableMoldingModel oversizedChest = cubeModel(49.0D).withRequestedType(MoldingProductTypes.CRATE_ID);
        check(chamber.replaceEditableModel(oversizedChest, chamber.revision()).accepted(),
            "oversized creative model could not be staged");
        PlasticMoldingChamberBlockEntity.MachineOutcome ordinaryLock = chamber.requestLock();
        check(!ordinaryLock.accepted() && ordinaryLock.reason().equals("model_too_large"),
            "oversized model locked without a Creative Generator");

        int first = PlasticMoldingChamberBlockEntity.RESOURCE_SLOT;
        int second = PlasticMoldingChamberBlockEntity.RESOURCE_SLOT_2;
        chamber.inventory().setItem(first, ModItems.MULTIPHASE_TRANSCENDIUM.asStack());
        chamber.inventory().setItem(second, ModBlocks.CREATIVE_GENERATOR.asStack(2));
        check(chamber.requestLock().accepted(), "Creative Generator did not bypass size and type validation");
        check(chamber.creativeOverrideLocked() && chamber.typeOverrideCommitted(),
            "Creative Generator did not commit both overrides");
        var port = Objects.requireNonNull(helper.getLevel().getCapability(Capabilities.Item.BLOCK, chamber.getBlockPos(), Direction.WEST));
        try (var tx = Transaction.openRoot()) {
            check(port.extract(2, ItemResource.of(ModBlocks.CREATIVE_GENERATOR.asItem()), 1, tx) == 0,
                "水平物流从右格取出了加工已锁定的创造发电机");
        }
        check(chamber.inventory().getItem(second).getCount() == 2
            && ItemStack.matches(chamber.inventory().getItem(first), ModItems.MULTIPHASE_TRANSCENDIUM.asStack()),
            "创造覆写在开始加工之前消耗了发电机或合金");
        check(PlasticraftTestData.charge(chamber.energyStorage(), MoldingPowerBridge.capacity())
                == MoldingPowerBridge.capacity(),
            "creative processing test could not charge the chamber");

        tick(chamber, PlasticMoldingChamberBlockEntity.MOLD_FILL_TICKS + 1);
        check(chamber.machineState() == PlasticMoldingMachineState.PROCESS_READY,
            "creative override without melt did not reach process-ready state");
        check(chamber.batchFluidAmount() == 0, "creative override unexpectedly filled the forming batch");
        MoldingProcessSnapshot snapshot = chamber.beginProcessing().orElseThrow(
            () -> new PlasticraftTestFailure("creative override refused a processing snapshot without melt")
        );
        check(snapshot.creativeOverride() && snapshot.typeOverride(),
            "creative processing snapshot lost its overrides");
        check(chamber.inventory().getItem(second).getCount() == 1,
            "processing start did not consume exactly one Creative Generator");
        check(chamber.abortProcessing(snapshot), "creative processing snapshot could not be aborted");
        check(chamber.unlock().accepted(), "aborted creative process could not be unlocked");
        check(chamber.inventory().getItem(second).getCount() == 1,
            "abort or unlock refunded the consumed Creative Generator");
        chamber.inventory().setItem(first, ModBlocks.CREATIVE_GENERATOR.asStack());
        check(chamber.requestLock().accepted(), "双格创造发电机未能锁定超大模型");
        tick(chamber, PlasticMoldingChamberBlockEntity.MOLD_FILL_TICKS + 1);
        check(chamber.beginProcessing().filter(MoldingProcessSnapshot::creativeOverride).isPresent()
            && chamber.inventory().getItem(first).getCount() + chamber.inventory().getItem(second).getCount() == 1,
            "双格创造发电机未按一次加工消耗一台");
        helper.succeed();
    }

    @GameTest(timeoutTicks = 20)
    @EmptyTemplate(value = "9x7x9", floor = true)
    @TestHolder(description = "Vertical faces expose only fluid while GUI cursor buckets ignore the main hand")
    static void verticalFluidCapabilitiesAndCursorBucket(ExtendedGameTestHelper helper) {
        PlasticMoldingChamberBlockEntity chamber = placeChamber(helper, new BlockPos(4, 2, 2));
        PlasticraftTestData.FluidsView top = PlasticraftTestData.fluids(helper.getLevel().getCapability(
            Capabilities.Fluid.BLOCK,
            chamber.getBlockPos(),
            Direction.UP
        ));
        PlasticraftTestData.FluidsView bottom = PlasticraftTestData.fluids(helper.getLevel().getCapability(
            Capabilities.Fluid.BLOCK,
            chamber.getBlockPos(),
            Direction.DOWN
        ));
        PlasticraftTestData.FluidsView horizontal = PlasticraftTestData.fluids(helper.getLevel().getCapability(
            Capabilities.Fluid.BLOCK,
            chamber.getBlockPos(),
            Direction.NORTH
        ));
        final PlasticraftTestData.ItemsView topItems = PlasticraftTestData.items(helper.getLevel().getCapability(
            Capabilities.Item.BLOCK,
            chamber.getBlockPos(),
            Direction.UP
        ));
        final PlasticraftTestData.ItemsView bottomItems = PlasticraftTestData.items(helper.getLevel().getCapability(
            Capabilities.Item.BLOCK,
            chamber.getBlockPos(),
            Direction.DOWN
        ));
        final PlasticraftTestData.ItemsView horizontalItems = PlasticraftTestData.items(helper.getLevel().getCapability(
            Capabilities.Item.BLOCK,
            chamber.getBlockPos(),
            Direction.NORTH
        ));
        check(top != null, "top face did not expose the chamber fluid capability");
        check(bottom != null, "bottom face did not expose the chamber fluid capability");
        check(horizontal == null, "horizontal face exposed the chamber fluid capability");
        check(topItems == null && bottomItems == null, "vertical face exposed the chamber item capability");
        check(horizontalItems != null, "horizontal face did not expose the chamber item capability");

        FluidStack verticalMelt = new FluidStack(PlasticraftFluids.UNIVERSAL_PLASTIC_MELT.get(), 500);
        check(top.fill(verticalMelt, FluidTransfer.EXECUTE) == 500
                && bottom.drain(500, FluidTransfer.EXECUTE).getAmount() == 500,
            "top input or bottom output failed");
        check(bottom.fill(verticalMelt, FluidTransfer.EXECUTE) == 500
                && top.drain(500, FluidTransfer.EXECUTE).getAmount() == 500,
            "bottom input or top output failed");
        check(chamber.stagingFluidAmount() == 0, "vertical capability round trips changed the staging amount");

        ServerPlayer player = helper.makeTickingMockServerPlayerInLevel(GameType.SURVIVAL);
        player.setPos(Vec3.atCenterOf(chamber.getBlockPos()));
        MoldingSessionSnapshot session = chamber.openSession(player, true);
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.STONE));
        ItemStack filledBucket = PlasticraftItems.UNIVERSAL_PLASTIC_MELT_BUCKET.asStack();
        PlasticMeltColor.set(filledBucket, DyeColor.RED);
        player.containerMenu.setCarried(filledBucket);
        check(chamber.applyMachineAction(
            player,
            session.sessionId(),
            chamber.revision(),
            MoldingMachineAction.INTERACT_STAGING_FLUID,
            0
        ).accepted(), "GUI cursor melt bucket was rejected");
        check(chamber.stagingFluidAmount() == 1000, "GUI cursor bucket did not fill the staging tank");
        check(player.containerMenu.getCarried().is(Items.BUCKET), "filled cursor bucket did not become empty");
        check(player.getMainHandItem().is(Items.STONE), "GUI fluid interaction changed the main hand");

        check(chamber.applyMachineAction(
            player,
            session.sessionId(),
            chamber.revision(),
            MoldingMachineAction.INTERACT_STAGING_FLUID,
            0
        ).accepted(), "GUI cursor empty bucket was rejected");
        check(chamber.stagingFluidAmount() == 0, "GUI cursor empty bucket did not drain staging");
        check(player.containerMenu.getCarried().is(PlasticraftItems.UNIVERSAL_PLASTIC_MELT_BUCKET.get())
                && PlasticMeltColor.get(player.containerMenu.getCarried()) == DyeColor.RED,
            "GUI cursor bucket lost its melt colour");
        player.discard();
        helper.succeed();
    }

    @GameTest(timeoutTicks = 20)
    @EmptyTemplate(value = "3x3x3", floor = true)
    @TestHolder(description = "Shared blueprint owners, revisions, copies, pins and filename-synced renames remain player-specific")
    static void sharedBlueprintOwnershipAndPins(ExtendedGameTestHelper helper) throws BlueprintException, IOException {
        ServerPlayer owner = helper.makeTickingMockServerPlayerInLevel(GameType.SURVIVAL);
        ServerPlayer reader = helper.makeTickingMockServerPlayerInLevel(GameType.SURVIVAL);
        String suffix = owner.getUUID().toString().substring(0, 8);
        MoldingBlueprint first = MoldingBlueprint.create(
            "Pin First " + suffix,
            cubeModel(6.0D).withName("Pin First " + suffix),
            owner.getUUID(),
            owner.getGameProfile().name(),
            System.currentTimeMillis()
        );
        MoldingBlueprint second = MoldingBlueprint.create(
            "Pin Second " + suffix,
            cubeModel(7.0D).withName("Pin Second " + suffix),
            owner.getUUID(),
            owner.getGameProfile().name(),
            System.currentTimeMillis()
        );
        MoldingBlueprintLibrary.StoredBlueprint firstFile = MoldingBlueprintLibrary.saveNew(owner.level().getServer(), first);
        MoldingBlueprintLibrary.StoredBlueprint secondFile = MoldingBlueprintLibrary.saveNew(owner.level().getServer(), second);
        MoldingBlueprintLibrary.StoredBlueprint currentFirst = firstFile;
        MoldingBlueprintLibrary.StoredBlueprint copy = null;
        try {
            check(MoldingBlueprintLibrary.togglePin(owner, firstFile.fileId(), firstFile.fileToken()),
                "first pin did not enter the pinned state");
            check(MoldingBlueprintLibrary.togglePin(owner, secondFile.fileId(), secondFile.fileToken()),
                "second pin did not enter the pinned state");
            List<MoldingBlueprintSummary> ownerList = MoldingBlueprintLibrary.list(owner);
            int firstIndex = summaryIndex(ownerList, firstFile.fileId());
            int secondIndex = summaryIndex(ownerList, secondFile.fileId());
            check(firstIndex >= 0 && secondIndex > firstIndex, "multiple pins did not keep their stable insertion order");
            check(ownerList.get(firstIndex).pinned() && ownerList.get(secondIndex).pinned(), "owner pins were not persisted");
            String firstId = firstFile.fileId();
            String secondId = secondFile.fileId();
            check(MoldingBlueprintLibrary.list(reader).stream()
                .filter(summary -> summary.fileId().equals(firstId) || summary.fileId().equals(secondId))
                .noneMatch(MoldingBlueprintSummary::pinned), "one player's pins changed another player's ordering");

            long firstRevision = firstFile.fileToken();
            BlueprintException denied = expectBlueprintFailure(() -> MoldingBlueprintLibrary.delete(
                reader,
                firstId,
                firstRevision
            ));
            check(denied.reason().equals("permission_denied"), "non-owner delete did not fail its permission check");

            String originalFirstId = firstFile.fileId();
            var imported = MoldingBlueprintLibrary.importModels(owner, List.of(first.model(), first.model()));
            check(imported.selectedFileId().equals(originalFirstId) && imported.summaries().size() == ownerList.size(),
                "重复导入同一模型未复用原共享蓝图");
            copy = MoldingBlueprintLibrary.copy(reader, firstFile.fileId(), firstFile.fileToken());
            check(copy.blueprint().ownerId().equals(reader.getUUID()), "shared copy retained the source owner");
            check(copy.blueprint().modelHash().equals(firstFile.blueprint().modelHash()), "shared copy changed model content");
            check(!copy.fileId().equals(firstFile.fileId()), "shared copy overwrote its source file");
            BlueprintException unsafe = expectBlueprintFailure(() ->
                MoldingBlueprintLibrary.read(owner.level().getServer(), "../escape.json", 0L)
            );
            check(unsafe.reason().equals("unsafe_filename"), "path traversal did not return a filename error");

            String renamedName = "Renamed Hat " + suffix;
            String renamedId = renamedName + ".json";
            MoldingBlueprintLibrary.StoredBlueprint renamed = MoldingBlueprintLibrary.rename(
                owner,
                firstFile.fileId(),
                firstFile.fileToken(),
                renamedName
            );
            currentFirst = renamed;
            var replacement = MoldingBlueprintLibrary.saveNew(owner.level().getServer(), first);
            try {
                check(replacement.fileId().equals(firstId), "重建蓝图时未能复用已释放的文件名");
                var stale = expectBlueprintFailure(() -> MoldingBlueprintLibrary.delete(owner, firstId, firstRevision));
                check(stale.reason().equals("stale_file_revision"), "旧列表允许删除同名的新蓝图");
                check(MoldingBlueprintLibrary.list(owner).stream().noneMatch(row -> row.fileId().equals(firstId) && row.pinned()),
                    "重建同名蓝图继承了原文件的置顶");
            } finally {
                MoldingBlueprintLibrary.delete(owner, replacement.fileId(), replacement.fileToken());
            }
            check(renamed.fileId().equals(renamedId), "rename did not preserve the safe filename: " + renamed.fileId());
            check(renamed.blueprint().name().equals(MoldingBlueprintLibrary.displayName(renamedId)),
                "rename did not sync the blueprint name to the filename");
            check(MoldingBlueprintLibrary.list(owner).stream().anyMatch(summary ->
                    summary.fileId().equals(renamedId) && summary.displayName().equals(MoldingBlueprintLibrary.displayName(renamedId))),
                "list did not show the renamed filename");
            check(MoldingBlueprintLibrary.list(owner).stream().noneMatch(summary -> summary.fileId().equals(originalFirstId)),
                "list still showed the old filename after rename");
            check(MoldingBlueprintLibrary.list(owner).stream()
                    .filter(summary -> summary.fileId().equals(renamedId))
                    .allMatch(MoldingBlueprintSummary::pinned),
                "rename dropped the owner's pin");
            BlueprintException deniedRename = expectBlueprintFailure(() -> MoldingBlueprintLibrary.rename(
                reader,
                renamed.fileId(),
                renamed.fileToken(),
                "stolen-hat"
            ));
            check(deniedRename.reason().equals("permission_denied"), "non-owner rename did not fail its permission check");
            BlueprintException taken = expectBlueprintFailure(() -> MoldingBlueprintLibrary.rename(
                owner,
                secondFile.fileId(),
                secondFile.fileToken(),
                renamedName
            ));
            check(taken.reason().equals("blueprint_name_taken"), "conflicting rename did not report a taken filename");

            Path root = MoldingBlueprintLibrary.libraryRoot(owner.level().getServer());
            Path exported = Files.createTempFile(root, "example-", ".json");
            try {
                Files.writeString(exported, MoldingBlueprintCodec.encode(first));
                String exportedId = exported.getFileName().toString();
                var summary = MoldingBlueprintLibrary.list(owner).stream()
                    .filter(item -> item.fileId().equals(exportedId)).findFirst()
                    .orElseThrow(() -> new PlasticraftTestFailure("共享库未列出标准导出文件"));
                var loaded = MoldingBlueprintLibrary.read(owner.level().getServer(), exportedId, summary.fileToken());
                check(loaded.equals(first), "用列表标识读取标准导出文件后模型内容变更");
            } finally {
                Files.deleteIfExists(exported);
            }
            String diskRenamedId = "disk-renamed-" + suffix + ".json";
            Files.move(root.resolve(renamed.fileId()), root.resolve(diskRenamedId), StandardCopyOption.ATOMIC_MOVE);
            currentFirst = new MoldingBlueprintLibrary.StoredBlueprint(diskRenamedId, renamed.documentId(), renamed.blueprint());
            check(MoldingBlueprintLibrary.list(owner).stream().anyMatch(summary -> summary.fileId().equals(diskRenamedId)),
                "list did not pick up a filesystem rename");
            check(MoldingBlueprintLibrary.list(owner).stream().noneMatch(summary -> summary.fileId().equals(renamedId)),
                "list still showed the old filename after a filesystem rename");
        } finally {
            if (copy != null) {
                MoldingBlueprintLibrary.delete(reader, copy.fileId(), copy.fileToken());
            }
            MoldingBlueprintLibrary.delete(owner, currentFirst.fileId(), currentFirst.fileToken());
            MoldingBlueprintLibrary.delete(owner, secondFile.fileId(), secondFile.fileToken());
            owner.discard();
            reader.discard();
        }
        helper.succeed();
    }

    @GameTest(timeoutTicks = 20)
    @EmptyTemplate(value = "3x3x3", floor = true)
    @TestHolder(description = "Canonical, Minecraft and Blockbench imports preserve shape while unsafe or unsupported input is explicit")
    static void blueprintImportFormatsAndLimits(ExtendedGameTestHelper helper) throws BlueprintException {
        EditableMoldingModel source = cubeModel(9.0D).withName("Canonical Round Trip");
        MoldingBlueprint canonical = MoldingBlueprint.create(
            source,
            new UUID(1L, 2L),
            "Importer",
            1234L
        );
        String canonicalText = MoldingBlueprintCodec.encode(canonical);
        check(canonicalText.indexOf("\"blueprint_format\"") < canonicalText.indexOf("\"owner\""),
            "canonical JSON field order was not stable");
        check(MoldingBlueprintCodec.decode(canonicalText).modelHash().equals(canonical.modelHash()),
            "canonical JSON round trip changed the model hash");
        String mismatchedName = canonicalText.replaceFirst(
            "\"name\": \"Canonical Round Trip\"",
            "\"name\": \"Mismatched Name\""
        );
        BlueprintException mismatch = expectBlueprintFailure(() -> MoldingBlueprintCodec.decode(mismatchedName));
        check(mismatch.reason().equals("invalid_blueprint"), "canonical name mismatch was accepted");

        String minecraft = """
            {
              "name": "Java Plane",
              "elements": [
                {
                  "name": "Panel",
                  "from": [-8, 0, 0],
                  "to": [8, 16, 0],
                  "rotation": {"origin": [0, 8, 0], "axis": "y", "angle": 0}
                }
              ]
            }
            """;
        MoldingBlueprintImporter.ImportPreview minecraftPreview = MoldingBlueprintImporter.inspect(
            "plane.json",
            minecraft
        );
        check(!minecraftPreview.translationRequired(), "centered Minecraft plane requested translation");
        MoldingElement importedPanel = minecraftPreview.model().elements().getFirst();
        check(MoldingCoordinateSystem.toDisplay(importedPanel.from()).equals(new MoldingVec3(-8.0D, 0.0D, 0.0D))
                && MoldingCoordinateSystem.toDisplay(importedPanel.to()).equals(new MoldingVec3(8.0D, 16.0D, 0.0D)),
            "Minecraft coordinates did not map around the chamber origin");
        check(importedPanel.from().z() == importedPanel.to().z(), "Minecraft plane gained thickness");
        check(!MoldingBlueprintImporter.finish(minecraftPreview, false, MoldingVec3.ZERO).isEmpty(),
            "centered Minecraft import became empty");

        String localElementsWithExternalParent = """
            {
              "name": "Example",
              "parent": "anvilcraft:block/template_large_block",
              "elements": [
                {"name": "Example", "from": [-1, -1, -1], "to": [17, 17, 17]}
              ]
            }
            """;
        MoldingBlueprintImporter.ImportPreview examplePreview = MoldingBlueprintImporter.inspect(
            "example.json",
            localElementsWithExternalParent
        );
        MoldingElement importedExample = examplePreview.model().elements().getFirst();
        check(!examplePreview.translationRequired(), "centered Java model requested translation");
        check(MoldingCoordinateSystem.toDisplay(importedExample.from()).equals(new MoldingVec3(-1.0D, -1.0D, -1.0D))
                && MoldingCoordinateSystem.toDisplay(importedExample.to()).equals(new MoldingVec3(17.0D, 17.0D, 17.0D)),
            "Java model did not remain in the center cell");

        String blockbench = """
            {
              "name": "Grouped Blockbench",
              "elements": [
                {
                  "uuid": "11111111-1111-1111-1111-111111111111",
                  "type": "cube",
                  "name": "Cube",
                  "from": [0, 0, 0],
                  "to": [16, 16, 16],
                  "origin": [8, 8, 8],
                  "rotation": [0, 0, 0]
                }
              ],
              "outliner": [
                {
                  "uuid": "22222222-2222-2222-2222-222222222222",
                  "name": "Root",
                  "origin": [8, 8, 8],
                  "children": ["11111111-1111-1111-1111-111111111111"]
                }
              ]
            }
            """;
        MoldingBlueprintImporter.ImportPreview blockbenchPreview = MoldingBlueprintImporter.inspect(
            "group.bbmodel",
            blockbench
        );
        check(blockbenchPreview.model().groups().size() == 1, "Blockbench group was discarded");
        check(blockbenchPreview.model().elements().getFirst().groupId().isPresent(),
            "Blockbench cube lost its group membership");
        MoldingElement importedCube = blockbenchPreview.model().elements().getFirst();
        check(MoldingCoordinateSystem.toDisplay(importedCube.from()).equals(MoldingVec3.ZERO),
            "Blockbench 0,0,0 did not map to the chamber 0,0,0");
        check(MoldingCoordinateSystem.toDisplay(importedCube.to()).equals(new MoldingVec3(16.0D, 16.0D, 16.0D)),
            "Blockbench cube dimensions changed during origin mapping");

        String fullBlockbench = """
            {
              "name": "Full Blockbench Cube",
              "elements": [
                {
                  "uuid": "33333333-3333-3333-3333-333333333333",
                  "type": "cube",
                  "name": "Full Cube",
                  "from": [0, 0, 0],
                  "to": [48, 48, 48],
                  "origin": [24, 24, 24],
                  "rotation": [0, 0, 0]
                }
              ],
              "outliner": ["33333333-3333-3333-3333-333333333333"]
            }
            """;
        MoldingBlueprintImporter.ImportPreview fullPreview = MoldingBlueprintImporter.inspect(
            "full.bbmodel",
            fullBlockbench
        );
        check(!fullPreview.translationRequired()
                && fullPreview.minimum().equals(MoldingVec3.ZERO)
                && fullPreview.maximum().equals(new MoldingVec3(48.0D, 48.0D, 48.0D)),
            "48x48x48 Blockbench cube did not fit the complete chamber workspace");
        check(!MoldingBlueprintImporter.finish(fullPreview, false, MoldingVec3.ZERO).isEmpty(),
            "48x48x48 Blockbench cube was not importable");

        BlueprintException mesh = expectBlueprintFailure(() -> MoldingBlueprintImporter.inspect(
            "mesh.bbmodel",
            "{\"elements\":[{\"type\":\"mesh\",\"uuid\":\"mesh-1\"}],\"outliner\":[]}"
        ));
        check(mesh.reason().equals("unsupported_element") && mesh.getMessage().contains("mesh"),
            "unsupported Blockbench mesh was not named in the error");
        BlueprintException parent = expectBlueprintFailure(() -> MoldingBlueprintImporter.inspect(
            "parent.json",
            "{\"parent\":\"example:private_parent\"}"
        ));
        check(parent.reason().equals("unsupported_parent"), "external Java parent was not rejected");
        BlueprintException filename = expectBlueprintFailure(() -> MoldingBlueprintImporter.inspect(
            "../escape.json",
            "{}"
        ));
        check(filename.reason().equals("unsafe_filename"), "upload path traversal was not rejected");
        MoldingBlueprintImporter.ImportPreview tooLarge = MoldingBlueprintImporter.inspect(
            "large.json",
            "{\"elements\":[{\"from\":[0,0,0],\"to\":[49,1,1]}]}"
        );
        check(!tooLarge.fitsChamber(), "oversized import was incorrectly marked as chamber-compatible");
        check(!MoldingBlueprintImporter.finish(tooLarge, false, MoldingVec3.ZERO).isEmpty(),
            "oversized model was not importable into the shared library");
        BlueprintException oversizedText = expectBlueprintFailure(() -> MoldingBlueprintCodec.validateText(
            "x".repeat(MoldingBlueprintCodec.MAX_TEXT_BYTES + 1)
        ));
        check(oversizedText.reason().equals("file_too_large"), "oversized upload did not return a size error");
        String deep = "{\"value\":" + "[".repeat(65) + "0" + "]".repeat(65) + "}";
        BlueprintException depth = expectBlueprintFailure(() -> MoldingBlueprintImporter.inspect("deep.json", deep));
        check(depth.reason().equals("json_too_deep"), "over-deep upload did not return a depth error");
        helper.succeed();
    }

    @GameTest(timeoutTicks = 20)
    @EmptyTemplate(value = "9x7x9", floor = true)
    @NullMarked
    @TestHolder(description = "熔体与颜料共同解锁色域，拆装时压印组件保留颜料，成型舱保留草图")
    static void imprintPigmentsUnlockTheDrawing(ExtendedGameTestHelper helper) throws BlueprintException {
        var chamber = placeChamber(helper, new BlockPos(4, 2, 2));
        helper.getLevel().setBlockAndUpdate(chamber.getBlockPos().above(),
            PlasticraftBlocks.PLASTIC_IMPRINTING_COMPONENT.getDefaultState());
        var player = helper.makeTickingMockServerPlayerInLevel(GameType.SURVIVAL);
        player.setPos(Vec3.atCenterOf(chamber.getBlockPos()));
        chamber.openMenu(player);
        var menu = (PlasticMoldingChamberMenu) player.containerMenu;
        var id = menu.sessionId();
        var pattern = new ImprintPattern(1, 1, new int[]{ImprintPalette.shade(PlasticMaterial.UNIVERSAL, DyeColor.RED, 8)});
        var white = new ImprintPattern(1, 1, new int[]{ImprintPalette.representativeColor(DyeColor.WHITE)});
        check(menu.imprintBaseColor() == null && !chamber.editImprint(player, id, chamber.revision(), white, false).accepted(),
            "空舱无颜料时解锁了白色");
        check(!chamber.editImprint(player, id, chamber.revision(), pattern, false).accepted(), "空颜料罐接受了红色笔画");
        var fluids = PlasticraftTestData.fluids(chamber.fluidHandler());
        var redMelt = new FluidStack(PlasticMaterial.UNIVERSAL.melt(), 1);
        PlasticMeltColor.set(redMelt, DyeColor.RED);
        check(fluids.fill(redMelt, FluidTransfer.EXECUTE) == 1 && menu.imprintBaseColor() == DyeColor.RED
            && menu.pigmentMask() == 0 && chamber.editImprint(player, id, chamber.revision(), pattern, false).accepted(),
            "暂存槽中的红色熔体未独立解锁红色笔画");
        menu.setCarried(new ItemStack(Items.DYE.pick(DyeColor.RED), 2));
        check(chamber.applyMachineAction(player, id, chamber.revision(), MoldingMachineAction.ADD_PIGMENT, 0).accepted(),
            "颜料罐未接受红色染料");
        check(!chamber.applyMachineAction(player, id, chamber.revision(), MoldingMachineAction.ADD_PIGMENT, 0).accepted()
            && menu.getCarried().getCount() == 1, "重复加入的染料被消耗");
        check(fluids.drain(1, FluidTransfer.EXECUTE).getAmount() == 1
            && menu.imprintBaseColor() == null, "排空红色熔体后菜单仍提供底色");
        var smoothRed = new ImprintPattern(1, 1, new int[]{0xFFE02A22});
        var smoothBlue = new ImprintPattern(1, 1, new int[]{0xFF314AE4});
        check(chamber.editImprint(player, id, chamber.revision(), smoothRed, false).accepted(), "已加入红色染料仍无法使用连续红色色域");
        check(!chamber.editImprint(player, id, chamber.revision(), smoothBlue, false).accepted(), "仅加入红色染料却能使用蓝色色域");
        int playerSlot = PlasticMoldingChamberMenu.PLAYER_SLOT_START;
        var dyeSlot = menu.getSlot(playerSlot);
        dyeSlot.set(new ItemStack(Items.DYE.pick(DyeColor.BLUE), 3));
        check(menu.quickMoveStack(player, playerSlot).isEmpty() && dyeSlot.getItem().getCount() == 2,
            "快捷投入蓝色染料未精确消耗一份并结束快捷移动");
        check(chamber.editImprint(player, id, chamber.revision(), smoothBlue, false).accepted(), "快捷投入染料后蓝色色域仍未解锁");
        check(menu.quickMoveStack(player, playerSlot).isEmpty() && dyeSlot.getItem().getCount() == 2,
            "再次快捷投入已解锁的蓝色染料消耗了剩余物品");
        var imported = new ImprintPattern(1, 1, new int[]{0x80345678});
        check(!chamber.editImprint(player, id, chamber.revision(), imported, false).accepted(), "颜料不全时接受了自定义颜色");
        var intermediateDyes = List.of(Items.DYE.pick(DyeColor.BLACK), Items.DYE.pick(DyeColor.GRAY), Items.DYE.pick(DyeColor.LIGHT_GRAY),
            Items.DYE.pick(DyeColor.BROWN), Items.DYE.pick(DyeColor.ORANGE),
                Items.DYE.pick(DyeColor.YELLOW), Items.DYE.pick(DyeColor.LIME),
                Items.DYE.pick(DyeColor.GREEN), Items.DYE.pick(DyeColor.CYAN),
            Items.DYE.pick(DyeColor.LIGHT_BLUE), Items.DYE.pick(DyeColor.PURPLE),
                Items.DYE.pick(DyeColor.MAGENTA), Items.DYE.pick(DyeColor.PINK));
        for (var dye : intermediateDyes) {
            menu.setCarried(new ItemStack(dye));
            check(chamber.applyMachineAction(player, id, chamber.revision(), MoldingMachineAction.ADD_PIGMENT, 0).accepted(),
                "颜料罐拒绝了尚未加入的原版染料");
        }
        check(!chamber.editImprint(player, id, chamber.revision(), imported, false).accepted(), "空舱仅有十五色染料时接受了半透明像素");
        fillStagingMelt(chamber, 1);
        check(menu.effectivePigmentMask() == ImprintPalette.ALL_PIGMENTS
            && chamber.editImprint(player, id, chamber.revision(), imported, false).accepted(), "白色熔体未补齐第十六种颜色");
        check(chamber.editImprint(player, id, chamber.revision(), ImprintPattern.EMPTY, false).accepted()
            && fluids.drain(1, FluidTransfer.EXECUTE).getAmount() == 1
            && !chamber.editImprint(player, id, chamber.revision(), imported, false).accepted(),
            "排空白色熔体后仍可新增半透明像素");
        fillStagingMelt(chamber, 1);
        menu.setCarried(new ItemStack(Items.DYE.pick(DyeColor.WHITE)));
        check(chamber.applyMachineAction(player, id, chamber.revision(), MoldingMachineAction.ADD_PIGMENT, 0).accepted(),
            "颜料罐未接受最后一份白色染料");
        check(fluids.drain(1, FluidTransfer.EXECUTE).getAmount() == 1
            && menu.pigmentMask() == ImprintPalette.ALL_PIGMENTS, "排空熔体后第十六份永久颜料丢失");
        check(chamber.editImprint(player, id, chamber.revision(), imported, true).accepted(), "颜料齐全时无法载入半透明像素");
        var diskSlot = menu.getSlot(PlasticMoldingChamberBlockEntity.DISK_SLOT);
        var disk = ModItems.STRUCTURE_DISK.asStack();
        check(diskSlot.isActive() && diskSlot.mayPlace(disk), "压印模式的磁盘槽不能接收结构磁盘");
        diskSlot.set(disk);
        MoldingBlueprintService.transferImprint(player, chamber, id, chamber.revision(), "", false,
            MoldingBlueprintDiskAction.STORE_IMPRINT);
        check(diskSlot.mayPickup(player) && MoldingBlueprintDisk.readImprint(diskSlot.getItem())
            .filter(image -> imported.equals(image.pattern()) && image.wallpaper()).isPresent(), "磁盘导出丢失半透明像素或制品类型");
        String diskToken = MoldingBlueprintDisk.stateToken(diskSlot.getItem());
        check(expectBlueprintFailure(() -> MoldingBlueprintService.storeModel(player, chamber, id, chamber.revision(), diskToken, true))
            .reason().equals("not_editable"), "切换压印组件后仍可用旧模型操作覆盖图案磁盘");
        check(expectBlueprintFailure(() -> MoldingBlueprintService.writeSharedModelToDisk(player, chamber, id, chamber.revision(),
            "model.json", 1, diskToken, true)).reason().equals("not_editable")
            && diskToken.equals(MoldingBlueprintDisk.stateToken(diskSlot.getItem())), "切换组件后共享模型写盘仍可执行");
        check(chamber.editImprint(player, id, chamber.revision(), ImprintPattern.EMPTY, false).accepted(), "无法清空回读前的画布");
        MoldingBlueprintService.transferImprint(player, chamber, id, chamber.revision(), diskToken, false,
            MoldingBlueprintDiskAction.LOAD_IMPRINT);
        var loaded = chamber.sessionSnapshot(player, id);
        check(loaded.imprintPattern().equals(imported) && loaded.imprintWallpaper(), "磁盘回读未恢复墙纸草图");
        check(chamber.editImprint(player, id, chamber.revision(), imported, false).accepted(), "存档前未能切换为贴纸");
        var restored = new PlasticMoldingChamberBlockEntity(chamber.getBlockPos(), chamber.getBlockState());
        var level = helper.getLevel();
        var registries = level.registryAccess();
        PlasticraftTestData.read(registries, chamber.saveWithoutMetadata(registries), restored::loadWithComponents);
        var snapshot = restored.openSession(player, false);
        check(snapshot.imprintPattern().equals(imported) && !snapshot.imprintWallpaper() && restored.pigmentMask() == 0,
            "单独重载成型舱后，草图、贴纸类型或空颜料状态有误");
        var controllerPos = chamber.getBlockPos();
        var componentPos = controllerPos.above();
        var componentState = level.getBlockState(componentPos);
        var component = Objects.requireNonNull(level.getBlockEntity(componentPos));
        var restoredComponent = new PlasticImprintingComponentBlockEntity(component.getType(), componentPos, componentState);
        PlasticraftTestData.read(registries, component.saveWithoutMetadata(registries), restoredComponent::loadWithComponents);
        check(restoredComponent.pigmentMask() == ImprintPalette.ALL_PIGMENTS, "单独重载压印组件后未保留十六色颜料");

        player.setPos(Vec3.atCenterOf(controllerPos).relative(Direction.NORTH, 2));
        var hit = new BlockHitResult(Vec3.atCenterOf(controllerPos).relative(Direction.NORTH, 0.5), Direction.NORTH, controllerPos, false);
        reinstallImprintingComponent(helper, player, menu, hit);
        var componentItem = PlasticraftBlocks.PLASTIC_IMPRINTING_COMPONENT.asStack();
        check(level.destroyBlock(componentPos, false), "无法取下已恢复颜料的压印组件");
        player.setItemInHand(InteractionHand.MAIN_HAND, componentItem);
        check(player.gameMode.useItemOn(player, level, componentItem, InteractionHand.MAIN_HAND, hit).consumesAction()
            && level.getBlockState(componentPos).is(PlasticraftBlocks.PLASTIC_IMPRINTING_COMPONENT.get())
            && menu.pigmentMask() == 0, "全新压印组件继承了旧组件的颜料");
        check(imported.equals(chamber.imprintPattern())
            && chamber.editImprint(player, id, chamber.revision(), ImprintPattern.EMPTY, true).accepted(), "更换组件后草图丢失或无法清空");
        check(!chamber.editImprint(player, id, chamber.revision(), imported, true).accepted()
            && !chamber.editImprint(player, id, chamber.revision(), smoothRed, true).accepted(), "空组件接受了半透明自定义颜色或红色笔画");
        menu.setCarried(new ItemStack(Items.DYE.pick(DyeColor.RED)));
        check(chamber.applyMachineAction(player, id, chamber.revision(), MoldingMachineAction.ADD_PIGMENT, 0).accepted()
            && chamber.editImprint(player, id, chamber.revision(), smoothRed, true).accepted()
            && !chamber.editImprint(player, id, chamber.revision(), imported, true).accepted(), "重新加入红色染料后解锁的色域有误");
        reinstallImprintingComponent(helper, player, menu, hit);
        var remainingDyes = new ArrayList<>(intermediateDyes);
        remainingDyes.addAll(List.of(Items.DYE.pick(DyeColor.BLUE), Items.DYE.pick(DyeColor.WHITE)));
        for (var dye : remainingDyes) {
            menu.setCarried(new ItemStack(dye));
            check(chamber.applyMachineAction(player, id, chamber.revision(), MoldingMachineAction.ADD_PIGMENT, 0).accepted(),
                "重装的压印组件拒绝了未添加的染料");
        }
        check(chamber.editImprint(player, id, chamber.revision(), imported, true).accepted(), "重新集齐十六色后未解锁半透明自定义颜色");
        player.discard();
        helper.succeed();
    }

    private static void reinstallImprintingComponent(
        ExtendedGameTestHelper helper, ServerPlayer player, PlasticMoldingChamberMenu menu, BlockHitResult hit
    ) {
        var level = helper.getLevel();
        var componentPos = hit.getBlockPos().above();
        int pigments = menu.pigmentMask();
        check(level.destroyBlock(componentPos, true) && menu.pigmentMask() == 0, "拆除压印组件后菜单仍提供颜料");
        var drops = level.getEntitiesOfClass(ItemEntity.class, new AABB(componentPos).inflate(1),
            entity -> entity.getItem().is(PlasticraftBlocks.PLASTIC_IMPRINTING_COMPONENT.asItem()));
        check(drops.size() == 1 && drops.getFirst().getItem().getCount() == 1, "拆下压印组件时未掉落恰好一个组件");
        var recovered = drops.getFirst().getItem().copy();
        drops.getFirst().discard();
        player.setItemInHand(InteractionHand.MAIN_HAND, recovered);
        check(player.gameMode.useItemOn(player, level, recovered, InteractionHand.MAIN_HAND, hit).consumesAction()
            && level.getBlockState(componentPos).is(PlasticraftBlocks.PLASTIC_IMPRINTING_COMPONENT.get())
            && menu.pigmentMask() == pigments, "重装压印组件后颜色发生变化，拆下前的染料种数为 " + Integer.bitCount(pigments));
        check(PlasticraftAdvancementGameTests.done(player, "imprinting"), "安装压印组件后未获得压印进度");
    }

    @GameTest(timeoutTicks = 160)
    @EmptyTemplate(value = "9x7x9", floor = true)
    @TestHolder(description = "压印开始时扣料并锁定草图，结束后输出保留材质、颜色和透明孔洞的贴纸与墙纸")
    static void imprintProducesThePaintedSheet(ExtendedGameTestHelper helper) {
        Direction front = Direction.WEST;
        var chamber = placeChamber(helper, new BlockPos(3, 2, 4), front);
        var player = helper.makeTickingMockServerPlayerInLevel(GameType.SURVIVAL);
        var id = chamber.openSession(player, false).sessionId();
        PlasticMaterial material = PlasticMaterial.ENGINEERING;
        DyeColor dye = DyeColor.BLUE;
        var melt = new FluidStack(material.melt(), 1);
        PlasticMeltColor.set(melt, dye);
        int color = ImprintPalette.shade(material, dye, 7);
        var pattern = new ImprintPattern(5, 2, new int[]{0, 0, 0, 0, 0, 0, color, 0, color, 0});
        check(!chamber.editImprint(player, id, chamber.revision(), pattern, false).accepted(), "未安装组件时接受了压印草图");
        var pos = chamber.getBlockPos();
        player.setPos(Vec3.atCenterOf(pos).relative(front, 2));
        var component = PlasticraftBlocks.PLASTIC_IMPRINTING_COMPONENT.asStack();
        player.setItemInHand(InteractionHand.MAIN_HAND, component);
        var hit = new BlockHitResult(Vec3.atCenterOf(pos).relative(front, 0.5), front, pos, false);
        check(player.gameMode.useItemOn(player, helper.getLevel(), component, InteractionHand.MAIN_HAND, hit).consumesAction()
            && component.isEmpty() && chamber.formingMode() == MoldingFormingMode.IMPRINTING, "从控制器侧面未成功安装压印组件");
        check(helper.getLevel().getBlockState(pos.above()).getValue(PlasticImprintingComponentBlock.FACING) == front,
            "压印组件未对齐下方控制器朝向");
        PlasticraftTestData.charge(chamber.energyStorage(), MoldingPowerBridge.capacity());
        check(helper.getLevel().getBlockState(pos.above()).getValue(PlasticImprintingComponentBlock.POWERED),
            "成型舱通电后压印组件未亮起");
        assertImprintPlatformSelectionShapes(chamber);
        var fluids = PlasticraftTestData.fluids(chamber.fluidHandler());
        fluids.fill(melt.copy(), FluidTransfer.EXECUTE);
        boolean wallpaper = chamber.sessionSnapshot(player, id).imprintWallpaper();
        check(chamber.editImprint(player, id, chamber.revision(), pattern, wallpaper).accepted(), "熔体默认色无法绘制");
        check(!chamber.editImprint(player, id, chamber.revision() - 1, ImprintPattern.EMPTY, true).accepted(),
            "过期修订覆盖了已保存的笔画");
        check(!chamber.applyMachineAction(player, id, chamber.revision(), MoldingMachineAction.TOGGLE_LOCK, 0).accepted()
            && chamber.stagingFluidAmount() == 1, "熔体不足时压印仍然扣料");
        fluids.fill(melt.copyWithAmount(2), FluidTransfer.EXECUTE);
        check(chamber.applyMachineAction(player, id, chamber.revision(), MoldingMachineAction.TOGGLE_LOCK, 0).accepted()
            && chamber.machineState() == PlasticMoldingMachineState.PROCESSING
            && chamber.cycleFormingMode() == MoldingFormingMode.IMPRINTING
            && chamber.stagingFluidAmount() == 1, "压印启动时未按像素扣料或未进入加工态");
        player.containerMenu.setCarried(new ItemStack(Items.DYE.pick(DyeColor.RED)));
        check(!chamber.editImprint(player, id, chamber.revision(), ImprintPattern.EMPTY, true).accepted()
            && !chamber.applyMachineAction(player, id, chamber.revision(), MoldingMachineAction.ADD_PIGMENT, 0).accepted()
            && !chamber.applyMachineAction(player, id, chamber.revision(), MoldingMachineAction.TOGGLE_LOCK, 0).accepted()
            && player.containerMenu.getCarried().is(Items.DYE.pick(DyeColor.RED)) && chamber.stagingFluidAmount() == 1,
            "压印过程中允许修改草图、加颜料或重复扣料");
        var bounds = new AABB(pos).inflate(2);
        var expected = new ImprintPattern(3, 1, new int[]{color, 0, color});
        helper.runAfterDelay(ImprintCycle.DURATION - 1, () -> {
            check(chamber.isLocked() && helper.getLevel().getEntitiesOfClass(ItemEntity.class, bounds,
                entity -> entity.getItem().is(PlasticraftItems.PLASTIC_STICKER.get())).isEmpty(), "压印周期结束前就弹出了贴纸");
            var restored = new PlasticMoldingChamberBlockEntity(pos, chamber.getBlockState());
            var registries = helper.getLevel().registryAccess();
            PlasticraftTestData.read(registries, chamber.getUpdateTag(registries), restored::loadWithComponents);
            var restoredCycle = restored.imprintCycle();
            check(pattern.equals(restored.imprintPattern()) && restoredCycle != null
                && restoredCycle.equals(chamber.imprintCycle()) && restoredCycle.originX() == 1
                && restoredCycle.originY() == 1 && expected.equals(restoredCycle.cropped()),
                "追踪客户端缺少完整草图、加工快照或裁剪前的画布位置");
        });
        helper.runAfterDelay(ImprintCycle.DURATION + 1, () -> {
            var products = helper.getLevel().getEntitiesOfClass(ItemEntity.class, bounds,
                entity -> entity.getItem().is(PlasticraftItems.PLASTIC_STICKER.get()));
            check(products.size() == 1 && chamber.machineState() == PlasticMoldingMachineState.EDITABLE,
                "压印完成后未弹出唯一贴纸并恢复编辑");
            var sticker = products.getFirst().getItem();
            check(expected.equals(sticker.get(PlasticraftDataComponents.IMPRINT_PATTERN.get()))
                && PlasticItemData.getMaterial(sticker).equals(material.key()) && PlasticMeltColor.get(sticker) == dye,
                "贴纸丢失图案边界、透明孔洞、材质或颜色");
            check(chamber.editImprint(player, id, chamber.revision(), pattern, true).accepted(), "无法切换至墙纸类型");
            chamber.inventory().setItem(PlasticMoldingChamberBlockEntity.RESOURCE_SLOT, ModBlocks.SPACETIME_SUPERCOMPUTER.asStack());
            fluids.fill(melt.copy(), FluidTransfer.EXECUTE);
            check(chamber.applyMachineAction(player, id, chamber.revision(), MoldingMachineAction.TOGGLE_LOCK, 0).accepted()
                && chamber.stagingFluidAmount() == 0, "切换墙纸后压印失败");
            var cycle = chamber.imprintCycle();
            check(cycle != null && cycle.totalTicks() == 15, "超算压印未锁定 15 刻周期");
            var restored = new PlasticMoldingChamberBlockEntity(pos, chamber.getBlockState());
            var registries = helper.getLevel().registryAccess();
            PlasticraftTestData.read(registries, chamber.saveWithoutMetadata(registries), restored::loadWithComponents);
            check(cycle != null && cycle.equals(restored.imprintCycle()), "重载未保留加速压印快照");
            fluids.fill(new FluidStack(PlasticMaterial.CLEAR.melt(), 2), FluidTransfer.EXECUTE);
        });
        helper.runAfterDelay(ImprintCycle.DURATION + 1 + 14, () -> {
            check(chamber.isLocked() && helper.getLevel().getEntitiesOfClass(ItemEntity.class, bounds,
                entity -> entity.getItem().is(PlasticraftItems.PLASTIC_WALLPAPER.get())).isEmpty(), "超算压印第 14 刻已提前出料");
        });
        helper.runAfterDelay(ImprintCycle.DURATION + 1 + 15, () -> {
            tick(chamber, 1);
            check(helper.getLevel().getEntitiesOfClass(ItemEntity.class, bounds,
                entity -> entity.getItem().is(PlasticraftItems.PLASTIC_WALLPAPER.get())
                    && expected.equals(entity.getItem().get(PlasticraftDataComponents.IMPRINT_PATTERN.get()))
                    && PlasticItemData.getMaterial(entity.getItem()).equals(material.key())
                    && PlasticMeltColor.get(entity.getItem()) == dye).size() == 1,
                "超算压印第 15 刻未产出保留原图案、材质和颜色的墙纸");
            check(ItemStack.matches(chamber.inventory().getItem(PlasticMoldingChamberBlockEntity.RESOURCE_SLOT),
                ModBlocks.SPACETIME_SUPERCOMPUTER.asStack()), "压印消耗了时空超算");
            var clear = new ImprintPattern(1, 1, new int[]{ImprintPalette.shade(PlasticMaterial.CLEAR, DyeColor.WHITE, 7)});
            chamber.inventory().setItem(PlasticMoldingChamberBlockEntity.RESOURCE_SLOT_2, ModBlocks.SPACETIME_SUPERCOMPUTER.asStack());
            check(chamber.editImprint(player, id, chamber.revision(), clear, true).accepted()
                && chamber.toggleLock(chamber.revision()).accepted(), "补入新熔体后无法开始下一张墙纸");
            var accelerated = chamber.imprintCycle();
            check(accelerated != null && accelerated.totalTicks() == 4, "双格超算未将墙纸加工周期缩短至四刻");
        });
        helper.runAfterDelay(ImprintCycle.DURATION + 1 + 15 + 3, () -> {
            check(chamber.isLocked(), "双格超算在第三刻提前完成墙纸");
        });
        helper.runAfterDelay(ImprintCycle.DURATION + 1 + 15 + 4, () -> {
            tick(chamber, 1);
            var clear = chamber.imprintPattern();
            var wallpapers = helper.getLevel().getEntitiesOfClass(ItemEntity.class, bounds,
                entity -> entity.getItem().is(PlasticraftItems.PLASTIC_WALLPAPER.get())
                    && clear.equals(entity.getItem().get(PlasticraftDataComponents.IMPRINT_PATTERN.get())));
            check(!chamber.isLocked() && wallpapers.size() == 1, "双格超算未在第四刻产出透明材质的墙纸");
            check(chamber.toggleLock(chamber.revision()).accepted(), "剩余熔体未能启动下一轮压印");
            helper.getLevel().removeBlock(pos.above(), false);
            check(chamber.machineState() == PlasticMoldingMachineState.EDITABLE && chamber.imprintCycle() == null
                && chamber.imprintPattern().equals(clear), "拆除压印组件后未取消加工或丢失草图");
            assertRegionShapes(chamber, 0);
            player.discard();
            helper.succeed();
        });
    }

    @GameTest(timeoutTicks = 2 * ImprintCycle.DURATION + 20)
    @EmptyTemplate(value = "9x7x9", floor = true)
    @TestHolder(description = "控制器侧和顶部组件侧各自的红石上升沿只压印一张贴纸")
    static void imprintRedstoneEdges(ExtendedGameTestHelper helper) {
        var chamber = prepareImprint(helper, MoldingProductionMode.REDSTONE, 3);
        var controller = chamber.getBlockPos();
        var sequence = helper.startSequence();
        for (BlockPos input : List.of(controller, controller.above())) {
            String side = input.equals(controller) ? "控制器侧" : "顶部组件侧";
            BlockPos signal = input.east();
            sequence.thenExecute(() -> {
                helper.getLevel().setBlockAndUpdate(signal, Blocks.REDSTONE_BLOCK.defaultBlockState());
                check(input.equals(controller) || !helper.getLevel().hasNeighborSignal(controller),
                    "顶部组件测试的信号同时传到了控制器本体");
                tick(chamber, 1);
                check(chamber.machineState() == PlasticMoldingMachineState.PROCESSING, side + "红石上升沿未启动压印");
            }).thenExecuteAfter(ImprintCycle.DURATION + 3, () -> {
                collectImprintedSticker(helper, chamber, side);
                check(chamber.machineState() == PlasticMoldingMachineState.EDITABLE
                    && chamber.stagingFluidAmount() == (input.equals(controller) ? 2 : 1),
                    side + "保持高电平时重复启动压印或额外扣料");
                helper.getLevel().removeBlock(signal, false);
                tick(chamber, 1);
            });
        }
        sequence.thenSucceed();
    }

    @GameTest(timeoutTicks = 5 * ImprintCycle.DURATION + 30)
    @EmptyTemplate(value = "9x7x9", floor = true)
    @TestHolder(description = "压印连续产出、缺料等待并在补料后续作，解锁、切换模式和拆组件都能退出等待")
    static void imprintContinuousProduction(ExtendedGameTestHelper helper) {
        var chamber = prepareImprint(helper, MoldingProductionMode.CONTINUOUS, 2);
        var blocker = addItem(helper, chamber.getBlockPos().south(2).above(), new ItemStack(Items.STONE));
        blocker.setDeltaMovement(Vec3.ZERO);
        blocker.setNoGravity(true);
        check(chamber.toggleLock(chamber.revision()).accepted(), "循环模式未能启动首轮压印");
        var viewer = helper.makeTickingMockServerPlayerInLevel(GameType.SURVIVAL);
        var pattern = chamber.imprintPattern();
        assertLockedImprintMenu(chamber, viewer, pattern, "加工中");
        viewer.closeContainer();
        int cycle = ImprintCycle.DURATION + 3;
        var sequence = helper.startSequence()
            .thenExecuteAfter(cycle, () -> collectImprintedSticker(helper, chamber, "首轮压印"))
            .thenExecuteAfter(cycle, () -> {
                collectImprintedSticker(helper, chamber, "平台被占用时的连续压印");
                check(chamber.machineState() == PlasticMoldingMachineState.WAITING_NEXT_CYCLE
                    && chamber.waitReason() == MoldingWaitReason.MOLD_READY && chamber.stagingFluidAmount() == 0,
                    "熔体耗尽后未进入缺料等待");
                assertLockedImprintMenu(chamber, viewer, pattern, "等待补料时");
                viewer.closeContainer();
                viewer.discard();
                fillStagingMelt(chamber, 1);
                tick(chamber, 1);
                check(chamber.machineState() == PlasticMoldingMachineState.PROCESSING
                    && chamber.stagingFluidAmount() == 0, "等待补料后的下一刻未自动启动压印");
            });
        sequence.thenExecuteAfter(cycle, () -> {
            collectImprintedSticker(helper, chamber, "等待补料后的自动续压");
            check(chamber.machineState() == PlasticMoldingMachineState.WAITING_NEXT_CYCLE
                && chamber.toggleLock(chamber.revision()).accepted()
                && chamber.machineState() == PlasticMoldingMachineState.EDITABLE, "停止按钮未解除循环压印等待");
            fillStagingMelt(chamber, 1);
            check(chamber.toggleLock(chamber.revision()).accepted(), "解锁后无法重新启动循环压印");
        }).thenExecuteAfter(cycle, () -> {
            collectImprintedSticker(helper, chamber, "停止后重新启动的压印");
            check(chamber.machineState() == PlasticMoldingMachineState.WAITING_NEXT_CYCLE
                && chamber.setProductionMode(MoldingProductionMode.SINGLE, chamber.revision()).accepted()
                && chamber.machineState() == PlasticMoldingMachineState.EDITABLE, "切至单次加工未解除循环压印等待");
            fillStagingMelt(chamber, 1);
            check(chamber.setProductionMode(MoldingProductionMode.CONTINUOUS, chamber.revision()).accepted()
                && chamber.toggleLock(chamber.revision()).accepted(), "切回循环模式后无法重新启动压印");
        }).thenExecuteAfter(cycle, () -> {
            collectImprintedSticker(helper, chamber, "切回循环模式后的压印");
            check(chamber.machineState() == PlasticMoldingMachineState.WAITING_NEXT_CYCLE, "末轮压印完成后未进入等待");
            helper.getLevel().removeBlock(chamber.getBlockPos().above(), false);
            check(chamber.machineState() == PlasticMoldingMachineState.EDITABLE, "拆除组件未解除循环压印等待");
        }).thenSucceed();
    }

    private static void assertLockedImprintMenu(
        PlasticMoldingChamberBlockEntity chamber, ServerPlayer player, ImprintPattern pattern, String phase
    ) {
        player.setPos(Vec3.atBottomCenterOf(chamber.getBlockPos().east(3)));
        chamber.openMenu(player);
        if (!(player.containerMenu instanceof PlasticMoldingChamberMenu menu)) {
            throw new PlasticraftTestFailure(phase + "无法打开成型舱菜单");
        }
        check(menu.imprinting() && !menu.modelEditable() && menu.imprintPattern().equals(pattern),
            phase + "重开菜单未显示原有的只读压印草图");
        var diskSlot = menu.getSlot(PlasticMoldingChamberBlockEntity.DISK_SLOT);
        check(!diskSlot.mayPlace(ModItems.STRUCTURE_DISK.asStack()) && !diskSlot.mayPickup(player),
            phase + "重开菜单仍允许更换压印磁盘");
    }

    private static PlasticMoldingChamberBlockEntity prepareImprint(
        ExtendedGameTestHelper helper, MoldingProductionMode mode, int meltAmount
    ) {
        var chamber = placeChamber(helper, new BlockPos(4, 2, 3));
        helper.getLevel().setBlockAndUpdate(chamber.getBlockPos().above(),
            PlasticraftBlocks.PLASTIC_IMPRINTING_COMPONENT.getDefaultState());
        fillStagingMelt(chamber, meltAmount);
        var player = helper.makeTickingMockServerPlayerInLevel(GameType.SURVIVAL);
        var session = chamber.openSession(player, false).sessionId();
        int white = ImprintPalette.shade(PlasticMaterial.UNIVERSAL, DyeColor.WHITE, 7);
        var pattern = new ImprintPattern(1, 1, new int[]{white});
        check(chamber.editImprint(player, session, chamber.revision(), pattern, false).accepted()
            && chamber.setProductionMode(mode, chamber.revision()).accepted(), "无法设置压印草图或加工模式");
        player.discard();
        return chamber;
    }

    private static void fillStagingMelt(PlasticMoldingChamberBlockEntity chamber, int amount) {
        var melt = new FluidStack(PlasticMaterial.UNIVERSAL.melt(), amount);
        check(PlasticraftTestData.fluids(chamber.fluidHandler()).fill(melt, FluidTransfer.EXECUTE) == amount,
            "暂存槽未收齐本轮熔体");
    }

    private static void collectImprintedSticker(
        ExtendedGameTestHelper helper, PlasticMoldingChamberBlockEntity chamber, String phase
    ) {
        var products = helper.getLevel().getEntitiesOfClass(ItemEntity.class, new AABB(chamber.getBlockPos()).inflate(2),
            entity -> entity.getItem().is(PlasticraftItems.PLASTIC_STICKER.get()));
        check(products.size() == 1 && products.getFirst().getItem().getCount() == 1, phase + "未弹出一张贴纸");
        products.getFirst().discard();
    }

    private static PlasticMoldingChamberBlockEntity placeChamber(
        ExtendedGameTestHelper helper,
        BlockPos relativeController
    ) {
        return placeChamber(helper, relativeController, Direction.NORTH);
    }

    private static PlasticMoldingChamberBlockEntity placeChamber(
        ExtendedGameTestHelper helper,
        BlockPos relativeController,
        Direction front
    ) {
        BlockPos controller = helper.absolutePos(relativeController);
        BlockState state = PlasticraftBlocks.PLASTIC_MOLDING_CHAMBER.get().defaultBlockState()
            .setValue(PlasticMoldingChamberBlock.FACING, front);
        check(PlasticMoldingChamberStructure.placeAtomically(helper.getLevel(), controller, state),
            "production test chamber placement failed");
        PlasticMoldingChamberBlockEntity chamber = helper.getLevel().getBlockEntity(controller)
            instanceof PlasticMoldingChamberBlockEntity result ? result : null;
        if (chamber == null) throw helper.assertionException("production test chamber block entity was missing");
        tick(chamber, 1);
        check(chamber.structureComplete(), "production test chamber structure was incomplete");
        return chamber;
    }

    private static CraftingInput moldingChamberCraftingInput(ItemStack superCapacitor) {
        ItemStack pipe = ModItems.PIPE.asStack();
        return CraftingInput.of(3, 3, List.of(
            ItemStack.EMPTY, pipe.copy(), ItemStack.EMPTY,
            ModBlocks.FLUID_TANK.asStack(), ModBlocks.STRUCTURE_SCANNER.asStack(), superCapacitor,
            ItemStack.EMPTY, pipe.copy(), ItemStack.EMPTY
        ));
    }

    private static ItemEntity addItem(ExtendedGameTestHelper helper, BlockPos pos, ItemStack stack) {
        Vec3 center = Vec3.atCenterOf(pos);
        ItemEntity entity = new ItemEntity(helper.getLevel(), center.x, center.y, center.z, stack);
        helper.getLevel().addFreshEntity(entity);
        return entity;
    }

    @GameTest(timeoutTicks = 20)
    @EmptyTemplate(value = "9x7x9", floor = true)
    @TestHolder(description = "瓶盖必须安装打印组件才能锁定并打印，创造发电机无法绕过组件要求")
    static void bottleCapRequiresPrinter(ExtendedGameTestHelper helper) {
        var chamber = placeChamber(helper, new BlockPos(4, 2, 2));
        check(chamber.replaceEditableModel(MoldingBottleCap.defaultModel(), chamber.revision()).accepted(), "瓶盖模型未载入");
        check(!chamber.requestLock().accepted() && !chamber.isLocked(), "未安装打印组件的瓶盖开始浇铸");
        int slot = PlasticMoldingChamberBlockEntity.RESOURCE_SLOT;
        chamber.inventory().setItem(slot, ModBlocks.CREATIVE_GENERATOR.asStack());
        check(!chamber.requestLock().accepted() && !chamber.isLocked()
            && chamber.inventory().getItem(slot).is(ModBlocks.CREATIVE_GENERATOR.asItem()), "创造发电机绕过了瓶盖组件校验或被消耗");
        chamber.inventory().setItem(slot, ItemStack.EMPTY);
        var printer = PlasticraftBlocks.PLASTIC_3D_PRINTING_COMPONENT.getDefaultState();
        helper.getLevel().setBlockAndUpdate(chamber.getBlockPos().above(), printer);
        fillStagingMelt(chamber, chamber.batchFluidCapacity());
        PlasticraftTestData.charge(chamber.energyStorage(), MoldingPowerBridge.capacity());
        check(chamber.requestLock().accepted() && chamber.cycleFormingMode() == MoldingFormingMode.PRINTING, "安装组件后瓶盖未进入打印");
        for (int i = 0; i < 600 && !chamber.printingDischargeOpen(); i++) {
            tick(chamber, 1);
        }
        var bounds = PlasticMoldingChamberStructure.regionBounds(chamber.getBlockPos(), Direction.NORTH);
        var caps = helper.getLevel().getEntitiesOfClass(UniversalPlasticEntity.class, bounds,
            product -> product.getMoldedData().filter(data -> MoldingProductTypes.BOTTLE_CAP_ID.equals(data.finalType())).isPresent());
        check(chamber.printingDischargeOpen() && caps.size() == 1, "瓶盖打印未产出唯一的瓶盖实体");
        helper.succeed();
    }

    @GameTest(timeoutTicks = 20)
    @EmptyTemplate(value = "17x7x9", floor = true)
    @TestHolder(description = "同种资源投入两格时分别结算，剩余储能不足时保留整枚电容")
    static void pairedConsumables(ExtendedGameTestHelper helper) {
        var chamber = placeChamber(helper, new BlockPos(4, 2, 2));
        int first = PlasticMoldingChamberBlockEntity.RESOURCE_SLOT;
        int second = PlasticMoldingChamberBlockEntity.RESOURCE_SLOT_2;
        var bucket = PlasticraftItems.UNIVERSAL_PLASTIC_MELT_BUCKET.asStack();
        PlasticMeltColor.set(bucket, DyeColor.RED);
        chamber.inventory().setItem(first, bucket.copy());
        chamber.inventory().setItem(second, bucket.copy());
        tick(chamber, 1);
        check(chamber.stagingFluidAmount() == 2 * FluidInstance.BUCKET_VOLUME
            && PlasticMeltColor.get(chamber.stagingFluid()) == DyeColor.RED
            && chamber.inventory().getItem(first).is(Items.BUCKET) && chamber.inventory().getItem(second).is(Items.BUCKET),
            "双格同色熔体桶未在同刻注入两桶并分别返还空桶");
        chamber.inventory().setItem(first, ModItems.CAPACITOR.asStack());
        chamber.inventory().setItem(second, ModItems.CAPACITOR.asStack());
        tick(chamber, 1);
        check(chamber.energyStored() == 16_000_000 && chamber.inventory().getItem(first).is(ModItems.CAPACITOR_EMPTY)
            && chamber.inventory().getItem(second).is(ModItems.CAPACITOR_EMPTY), "两个普通电容未在一刻内充电并各归还空电容");
        var empty = placeChamber(helper, new BlockPos(12, 2, 2));
        empty.inventory().setItem(first, ModItems.SUPER_CAPACITOR.asStack());
        empty.inventory().setItem(second, ModItems.SUPER_CAPACITOR.asStack());
        tick(empty, 1);
        check(empty.energyStored() == MoldingPowerBridge.capacity() && empty.inventory().getItem(first).is(ModItems.SUPER_CAPACITOR_EMPTY)
            && empty.inventory().getItem(second).is(ModItems.SUPER_CAPACITOR), "双超级电容充满储能后未保留第二枚满电电容");
        helper.succeed();
    }

    private static EditableMoldingModel cubeModel(double size) {
        return EditableMoldingModel.empty().withElements(List.of(MoldingElement.cube(
            "Production Cube",
            new MoldingVec3(0.0D, 0.0D, 0.0D),
            new MoldingVec3(size, size, size)
        )));
    }

    private static void tick(PlasticMoldingChamberBlockEntity chamber, int ticks) {
        for (int index = 0; index < ticks; index++) {
            PlasticMoldingChamberBlockEntity.serverTick(
                chamber.getLevel(),
                chamber.getBlockPos(),
                chamber.getBlockState(),
                chamber
            );
        }
    }

    private static void assertEnclosedCabinSelectionShapes(PlasticMoldingChamberBlockEntity chamber) {
        Direction front = chamber.getBlockState().getValue(PlasticMoldingChamberBlock.FACING);
        AABB regionBounds = PlasticMoldingChamberStructure.regionBounds(chamber.getBlockPos(), front);
        for (MoldingRegionPart part : MoldingRegionPart.values()) {
            BlockPos region = PlasticMoldingChamberStructure.regionPos(chamber.getBlockPos(), front, part);
            BlockState state = chamber.getLevel().getBlockState(region);
            AABB selection = state.getShape(chamber.getLevel(), region).bounds();
            AABB expected = regionBounds.move(-region.getX(), -region.getY(), -region.getZ());
            check(
                Math.abs(selection.minX - expected.minX) <= EPSILON
                    && Math.abs(selection.minY - expected.minY) <= EPSILON
                    && Math.abs(selection.minZ - expected.minZ) <= EPSILON
                    && Math.abs(selection.maxX - expected.maxX) <= EPSILON
                    && Math.abs(selection.maxY - expected.maxY) <= EPSILON
                    && Math.abs(selection.maxZ - expected.maxZ) <= EPSILON,
                "加工舱选框未覆盖整个 3×3×3 区域，部件 " + part
            );
            check(
                state.getCollisionShape(chamber.getLevel(), region).equals(Shapes.block()),
                "加工舱部件的碰撞范围与所在格不符，部件 " + part
            );
        }
    }

    private static void assertImprintPlatformSelectionShapes(PlasticMoldingChamberBlockEntity chamber) {
        var level = Objects.requireNonNull(chamber.getLevel());
        Direction front = chamber.getBlockState().getValue(PlasticMoldingChamberBlock.FACING);
        AABB bounds = PlasticMoldingChamberStructure.regionBounds(chamber.getBlockPos(), front);
        AABB platform = new AABB(bounds.minX, bounds.minY, bounds.minZ, bounds.maxX, bounds.minY + 0.25, bounds.maxZ);
        AABB collision = new AABB(0, 0, 0, 1, 0.25, 1);
        for (MoldingRegionPart part : MoldingRegionPart.values()) {
            BlockPos region = PlasticMoldingChamberStructure.regionPos(chamber.getBlockPos(), front, part);
            BlockState state = level.getBlockState(region);
            var selection = state.getShape(level, region);
            var contact = state.getCollisionShape(level, region);
            if (part.up() == 0) {
                AABB expected = platform.move(-region.getX(), -region.getY(), -region.getZ());
                check(selection.toAabbs().equals(List.of(expected)), "压印选区未贴合完整底板，部件 " + part);
                check(contact.toAabbs().equals(List.of(collision)), "压印底层碰撞未贴合本格底板，部件 " + part);
            } else {
                check(selection.isEmpty(), "压印台上方存在选区，部件 " + part);
                check(contact.isEmpty(), "压印台上方存在碰撞，部件 " + part);
            }
        }
    }

    private static void assertRegionShapes(PlasticMoldingChamberBlockEntity chamber, int completeLayers) {
        Direction front = chamber.getBlockState().getValue(PlasticMoldingChamberBlock.FACING);
        for (MoldingRegionPart part : MoldingRegionPart.values()) {
            BlockPos region = PlasticMoldingChamberStructure.regionPos(chamber.getBlockPos(), front, part);
            BlockState state = chamber.getLevel().getBlockState(region);
            boolean expected = part.up() < completeLayers;
            check(!state.getShape(chamber.getLevel(), region).isEmpty() == expected,
                "region selection shape did not match layer " + part);
            check(!state.getCollisionShape(chamber.getLevel(), region).isEmpty() == expected,
                "region collision shape did not match layer " + part);
        }
    }

    private static BlueprintException expectBlueprintFailure(BlueprintOperation operation) {
        try {
            operation.run();
        } catch (BlueprintException exception) {
            return exception;
        }
        throw new PlasticraftTestFailure("Expected blueprint operation to fail");
    }

    private static int summaryIndex(List<MoldingBlueprintSummary> summaries, String fileId) {
        for (int index = 0; index < summaries.size(); index++) {
            if (summaries.get(index).fileId().equals(fileId)) return index;
        }
        return -1;
    }

    private static void check(boolean condition, String message) {
        if (!condition) throw new PlasticraftTestFailure(message);
    }

    private static EditableMoldingModel rotatedCube(
        String name,
        MoldingVec3 from,
        MoldingVec3 to,
        MoldingVec3 rotation
    ) {
        MoldingElement source = MoldingElement.cube(name, from, to);
        MoldingElement rotated = new MoldingElement(
            source.id(),
            source.name(),
            source.groupId(),
            source.from(),
            source.to(),
            new MoldingTransform(
                MoldingVec3.ZERO,
                rotation,
                MoldingVec3.ONE,
                source.transform().pivot()
            ),
            source.visible(),
            source.locked()
        );
        return EditableMoldingModel.empty().withElements(List.of(rotated));
    }

    private static double printedFaceFragmentArea(
        EditableMoldingModel model,
        MoldingPrintingPlan plan,
        int completed
    ) {
        double area = 0.0D;
        MoldingVolumeMask mask = plan.voxelMask();
        int limit = Math.clamp(completed, 0, plan.size());
        List<MoldingConvexHull> hulls = MoldingModelBaker.createManufacturedGeometry(model, 1.0D).collisionHulls();
        for (int index = 0; index < limit; index++) {
            int cell = plan.cellAt(index);
            int x = mask.xOf(cell);
            int y = mask.yOf(cell);
            int z = mask.zOf(cell);
            for (MoldingConvexHull hull : hulls) {
                if (!MoldingPreparedHull.prepare(hull).mayOverlapCell(x, y, z)) continue;
                List<MoldingVec3> vertices = hull.vertices();
                for (MoldingConvexFace face : hull.faces()) {
                    List<MoldingVec3> polygon = new ArrayList<>(face.vertices().size());
                    for (int vertex : face.vertices()) polygon.add(vertices.get(vertex));
                    List<MoldingVec3> clipped = MoldingModelBaker.clipPolygonToCell(polygon, x, y, z);
                    if (clipped.size() < 3) continue;
                    MoldingVec3 accumulator = MoldingVec3.ZERO;
                    for (int vertex = 0; vertex < clipped.size(); vertex++) {
                        accumulator = accumulator.add(clipped.get(vertex).cross(
                            clipped.get((vertex + 1) % clipped.size())
                        ));
                    }
                    area += 0.5D * Math.sqrt(accumulator.lengthSquared());
                }
            }
        }
        return area;
    }

    private static void checkDihedralsCovered(
        EditableMoldingModel model,
        List<MoldingPrintedGeometry.PrintedTriangle> triangles,
        String label
    ) {
        for (EdgeSegment edge : uniqueSourceEdges(model)) {
            double length = Math.sqrt(edge.span().lengthSquared());
            if (length <= 1.0E-4D) continue;
            double covered = coveredLength(edge.start(), edge.end(), triangles);
            check(covered >= 1.8D * length,
                label + " dihedral was not closed by both faces: covered " + covered + " of " + length);
        }
    }

    private static void checkPrintedDihedralCellsCovered(
        EditableMoldingModel model,
        MoldingPrintingPlan plan,
        int completed,
        List<MoldingPrintedGeometry.PrintedTriangle> triangles
    ) {
        MoldingVolumeMask mask = plan.voxelMask();
        int limit = Math.clamp(completed, 0, plan.size());
        List<EdgeSegment> edges = uniqueSourceEdges(model);
        for (int index = 0; index < limit; index++) {
            int cell = plan.cellAt(index);
            int x = mask.xOf(cell);
            int y = mask.yOf(cell);
            int z = mask.zOf(cell);
            for (EdgeSegment edge : edges) {
                EdgeSegment clipped = clipEdgeToCell(edge.start(), edge.end(), x, y, z);
                if (clipped == null) continue;
                double length = Math.sqrt(clipped.span().lengthSquared());
                if (length <= 1.0E-3D) continue;
                double covered = coveredLength(clipped.start(), clipped.end(), triangles);
                check(covered >= 0.9D * length,
                    "partial dihedral gap in cell " + x + "," + y + "," + z
                        + ": covered " + covered + " of " + length);
            }
        }
    }

    private static void checkCapsAvoidOriginalFaces(
        EditableMoldingModel model,
        List<MoldingPrintedGeometry.PrintedTriangle> caps,
        String label
    ) {
        List<MoldingConvexHull> hulls = MoldingModelBaker.createManufacturedGeometry(model, 1.0D).collisionHulls();
        for (MoldingPrintedGeometry.PrintedTriangle cap : caps) {
            for (MoldingConvexHull hull : hulls) {
                List<MoldingVec3> vertices = hull.vertices();
                for (MoldingConvexFace face : hull.faces()) {
                    MoldingVec3 origin = vertices.get(face.vertices().getFirst());
                    MoldingVec3 normal = face.normal();
                    if (Math.abs(cap.normal().dot(normal)) < 0.999D) continue;
                    if (onPlane(cap.first(), origin, normal)
                        && onPlane(cap.second(), origin, normal)
                        && onPlane(cap.third(), origin, normal)) {
                        throw new PlasticraftTestFailure(label + " placed a voxel cap on an original hull face");
                    }
                }
            }
        }
    }

    private static boolean onPlane(MoldingVec3 point, MoldingVec3 origin, MoldingVec3 normal) {
        return Math.abs(point.subtract(origin).dot(normal)) <= 1.0E-4D;
    }

    private static List<EdgeSegment> uniqueSourceEdges(EditableMoldingModel model) {
        List<EdgeSegment> unique = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        for (EdgeSegment edge : sourceEdges(model)) {
            if (seen.add(canonicalEdgeKey(edge.start(), edge.end()))) unique.add(edge);
        }
        return unique;
    }

    private static String canonicalEdgeKey(MoldingVec3 first, MoldingVec3 second) {
        String left = roundedVertex(first);
        String right = roundedVertex(second);
        return left.compareTo(right) <= 0 ? left + ">" + right : right + ">" + left;
    }

    private static String roundedVertex(MoldingVec3 point) {
        return Math.round(point.x() * 1_000_000.0D)
            + "," + Math.round(point.y() * 1_000_000.0D)
            + "," + Math.round(point.z() * 1_000_000.0D);
    }

    private static List<EdgeSegment> sourceEdges(EditableMoldingModel model) {
        List<EdgeSegment> edges = new ArrayList<>();
        for (MoldingConvexHull hull : MoldingModelBaker.createManufacturedGeometry(model, 1.0D).collisionHulls()) {
            List<MoldingVec3> vertices = hull.vertices();
            for (MoldingConvexFace face : hull.faces()) {
                List<Integer> indices = face.vertices();
                for (int index = 0; index < indices.size(); index++) {
                    MoldingVec3 start = vertices.get(indices.get(index));
                    MoldingVec3 end = vertices.get(indices.get((index + 1) % indices.size()));
                    edges.add(new EdgeSegment(start, end));
                }
            }
        }
        return edges;
    }

    private static double coveredLength(
        MoldingVec3 start,
        MoldingVec3 end,
        List<MoldingPrintedGeometry.PrintedTriangle> triangles
    ) {
        double covered = 0.0D;
        for (MoldingPrintedGeometry.PrintedTriangle triangle : triangles) {
            covered += overlapOnSegment(start, end, triangle.first(), triangle.second());
            covered += overlapOnSegment(start, end, triangle.second(), triangle.third());
            covered += overlapOnSegment(start, end, triangle.third(), triangle.first());
        }
        return covered;
    }

    private static double overlapOnSegment(
        MoldingVec3 start,
        MoldingVec3 end,
        MoldingVec3 from,
        MoldingVec3 to
    ) {
        MoldingVec3 span = end.subtract(start);
        double lengthSquared = span.lengthSquared();
        if (lengthSquared <= 1.0E-12D) return 0.0D;
        if (from.subtract(start).cross(span).lengthSquared() > 1.0E-8D * lengthSquared) return 0.0D;
        if (to.subtract(start).cross(span).lengthSquared() > 1.0E-8D * lengthSquared) return 0.0D;
        double first = Math.clamp(from.subtract(start).dot(span) / lengthSquared, 0.0D, 1.0D);
        double second = Math.clamp(to.subtract(start).dot(span) / lengthSquared, 0.0D, 1.0D);
        return Math.abs(second - first) * Math.sqrt(lengthSquared);
    }

    private static EdgeSegment clipEdgeToCell(MoldingVec3 start, MoldingVec3 end, int x, int y, int z) {
        double minT = 0.0D;
        double maxT = 1.0D;
        minT = Math.max(minT, enterT(start.x(), end.x(), x, x + 1.0D));
        maxT = Math.min(maxT, leaveT(start.x(), end.x(), x, x + 1.0D));
        if (minT > maxT) return null;
        minT = Math.max(minT, enterT(start.y(), end.y(), y, y + 1.0D));
        maxT = Math.min(maxT, leaveT(start.y(), end.y(), y, y + 1.0D));
        if (minT > maxT) return null;
        minT = Math.max(minT, enterT(start.z(), end.z(), z, z + 1.0D));
        maxT = Math.min(maxT, leaveT(start.z(), end.z(), z, z + 1.0D));
        if (minT > maxT) return null;
        MoldingVec3 span = end.subtract(start);
        return new EdgeSegment(start.add(span.scale(minT)), start.add(span.scale(maxT)));
    }

    private static double enterT(double start, double end, double min, double max) {
        double delta = end - start;
        if (Math.abs(delta) <= 1.0E-12D) {
            return start >= min - 1.0E-7D && start <= max + 1.0E-7D
                ? Double.NEGATIVE_INFINITY
                : Double.POSITIVE_INFINITY;
        }
        return delta > 0.0D ? (min - start) / delta : (max - start) / delta;
    }

    private static double leaveT(double start, double end, double min, double max) {
        double delta = end - start;
        if (Math.abs(delta) <= 1.0E-12D) {
            return start >= min - 1.0E-7D && start <= max + 1.0E-7D
                ? Double.POSITIVE_INFINITY
                : Double.NEGATIVE_INFINITY;
        }
        return delta > 0.0D ? (max - start) / delta : (min - start) / delta;
    }

    private record EdgeSegment(MoldingVec3 start, MoldingVec3 end) {
        private MoldingVec3 span() {
            return this.end.subtract(this.start);
        }
    }

    private static void checkIntersectingMaskMatchesCsg(EditableMoldingModel model, String label) {
        var baked = MoldingModelBaker.bake(model);
        MoldingVolumeMask optimized = MoldingModelBaker.createIntersectingVolumeMask(model, baked.volumeMask());
        MoldingVolumeMask expected = baked.volumeMask().copy();
        for (MoldingConvexHull hull : MoldingModelBaker.createManufacturedGeometry(model, 1.0D).collisionHulls()) {
            MoldingConvexHull.Bounds bounds = hull.bounds();
            int minX = Math.clamp((int) Math.floor(bounds.minimum().x()), 0, expected.sizeX() - 1);
            int minY = Math.clamp((int) Math.floor(bounds.minimum().y()), 0, expected.sizeY() - 1);
            int minZ = Math.clamp((int) Math.floor(bounds.minimum().z()), 0, expected.sizeZ() - 1);
            int maxX = Math.clamp((int) Math.ceil(bounds.maximum().x()) - 1, 0, expected.sizeX() - 1);
            int maxY = Math.clamp((int) Math.ceil(bounds.maximum().y()) - 1, 0, expected.sizeY() - 1);
            int maxZ = Math.clamp((int) Math.ceil(bounds.maximum().z()) - 1, 0, expected.sizeZ() - 1);
            for (int y = minY; y <= maxY; y++) {
                for (int x = minX; x <= maxX; x++) {
                    for (int z = minZ; z <= maxZ; z++) {
                        if (!expected.get(x, y, z) && MoldingModelBaker.convexHullIntersectsCell(hull, x, y, z)) {
                            expected.set(x, y, z);
                        }
                    }
                }
            }
        }
        check(optimized.volume() == expected.volume(),
            label + " intersecting volume diverged: " + optimized.volume() + " vs " + expected.volume());
        for (int y = 0; y < expected.sizeY(); y++) {
            for (int x = 0; x < expected.sizeX(); x++) {
                for (int z = 0; z < expected.sizeZ(); z++) {
                    check(optimized.get(x, y, z) == expected.get(x, y, z),
                        label + " intersecting cell diverged at " + x + "," + y + "," + z);
                }
            }
        }
    }

    private record Placement(BlockPos relativeController, Direction front) {
    }

    @FunctionalInterface
    private interface BlueprintOperation {
        void run() throws BlueprintException;
    }
}
