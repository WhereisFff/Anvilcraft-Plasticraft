package dev.anvilcraft.plasticraft.gametest;

import dev.anvilcraft.plasticraft.block.AbstractPlasticEntityBlock;
import dev.anvilcraft.plasticraft.block.entity.BondedEntityBlockEntity;
import dev.anvilcraft.plasticraft.entity.BondedSeatEntity;
import dev.anvilcraft.plasticraft.entity.PlasticEntityOrientation;
import dev.anvilcraft.plasticraft.entity.UniversalPlasticEntity;
import dev.anvilcraft.plasticraft.init.block.PlasticraftBlocks;
import dev.anvilcraft.plasticraft.init.block.PlasticraftFluids;
import dev.anvilcraft.plasticraft.init.entity.PlasticraftEntities;
import dev.anvilcraft.plasticraft.molding.bake.MoldingModelBaker;
import dev.anvilcraft.plasticraft.molding.model.EditableMoldingModel;
import dev.anvilcraft.plasticraft.molding.model.MoldingElement;
import dev.anvilcraft.plasticraft.molding.model.MoldingVec3;
import dev.anvilcraft.plasticraft.molding.product.MoldedPlasticData;
import dev.anvilcraft.plasticraft.molding.type.MoldingProductTypes;
import dev.anvilcraft.plasticraft.molding.type.MoldingSeat;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.testframework.annotation.TestHolder;
import net.neoforged.testframework.gametest.EmptyTemplate;
import net.neoforged.testframework.gametest.ExtendedGameTestHelper;

import java.util.List;

/** 成型座位的实际骑乘、碰撞捕获和离座行为。 */
public final class MoldedPlasticSeatGameTests {
    private MoldedPlasticSeatGameTests() {
    }

    @GameTest(timeoutTicks = 20)
    @EmptyTemplate(value = "7x6x7", floor = true)
    @TestHolder(description = "右击坐在单人椅的坐板上，潜行和满座时保留原乘客")
    static void sitOnChair(ExtendedGameTestHelper helper) {
        var chair = seat(helper, MoldingSeat.defaultModel(), 3, 2);
        var player = helper.makeMockPlayer(GameType.SURVIVAL);
        helper.setBlock(new BlockPos(3, 4, 3), Blocks.IRON_BLOCK);
        player.setShiftKeyDown(true);
        chair.interactAt(player, Vec3.ZERO, InteractionHand.MAIN_HAND);
        helper.assertTrue(!player.isPassenger(), "潜行时意外入座");
        player.setShiftKeyDown(false);
        chair.interactAt(player, Vec3.ZERO, InteractionHand.MAIN_HAND);
        helper.assertTrue(player.getVehicle() == chair, "右击后玩家没有坐上椅子");
        chair.positionRider(player);
        var point = player.position().add(player.getVehicleAttachmentPoint(chair));
        helper.assertTrue(Math.abs(point.y - chair.getBoundingBox().minY - 9d / 16) < 1e-5, "玩家坐在靠背上或坐板下方");
        Vec3 local = chair.plasticraft$getGeometry().localPointAt(chair.position(), chair.getOrientation(), point).scale(16);
        helper.assertTrue(Math.abs(local.x - 24) < 1e-5 && Math.abs(local.z - 25) < 1e-5, "默认椅坐点偏离坐板中心 " + local);
        var other = helper.spawnWithNoFreeWill(EntityType.CHICKEN, new Vec3(3.5, 2, 4.1));
        chair.tick();
        helper.assertTrue(!other.isPassenger() && player.getVehicle() == chair, "单人椅重复载客或替换了玩家");
        player.stopRiding();
        helper.assertTrue(other.startRiding(chair), "玩家离座后座位没有释放");
        helper.assertTrue(!helper.makeMockPlayer(GameType.SURVIVAL).startRiding(chair), "靠背被识别成第二个坐点");
        helper.succeed();
    }

    @GameTest(timeoutTicks = 20)
    @EmptyTemplate(value = "13x7x7", floor = true)
    @TestHolder(description = "从侧面接近、站上坐板或被下落的椅子碰到都会自动入座")
    static void contactFromAllSides(ExtendedGameTestHelper helper) {
        var side = seat(helper, MoldingSeat.defaultModel(), 2, 2);
        var top = seat(helper, MoldingSeat.defaultModel(), 6, 2);
        var falling = seat(helper, MoldingSeat.defaultModel(), 10, 5);
        var nearby = helper.spawnWithNoFreeWill(EntityType.ZOMBIE, new Vec3(3.5, 2, 3.5));
        var standing = helper.spawnWithNoFreeWill(EntityType.CHICKEN, new Vec3(6.5, 2 + 9d / 16, 3.5));
        var below = helper.spawnWithNoFreeWill(EntityType.ZOMBIE, new Vec3(10.5, 2, 3.5));
        falling.setNoGravity(false);
        falling.setDeltaMovement(0, -1.5, 0);
        helper.runAfterDelay(3, () -> {
            helper.assertTrue(nearby.getVehicle() == side, "侧面接近的生物没有入座");
            helper.assertTrue(standing.getVehicle() == top, "站在坐板上的生物没有入座");
            helper.assertTrue(below.getVehicle() == falling, "下落的座位没有接住下方生物");
            helper.succeed();
        });
    }

    @GameTest(timeoutTicks = 20)
    @EmptyTemplate(value = "7x6x7", floor = true)
    @TestHolder(description = "长凳保留两个独立坐点，玩家插队和离座不挪动另一位乘客")
    static void stablePlaces(ExtendedGameTestHelper helper) {
        var bench = seat(helper, platform(32, 14), 3, 2);
        var mob = helper.spawnWithNoFreeWill(EntityType.ZOMBIE, new Vec3(4.2, 2, 3.5));
        bench.tick();
        helper.assertTrue(mob.getVehicle() == bench, "长凳没有吸附第一位乘客");
        Vec3 first = bench.getPassengerRidingPosition(mob);
        var player = helper.makeMockPlayer(GameType.SURVIVAL);
        bench.interactAt(player, new Vec3(-0.75, 0, 0), InteractionHand.MAIN_HAND);
        helper.assertTrue(player.getVehicle() == bench && bench.getPassengerRidingPosition(player).x < first.x,
            "长凳未把玩家安排在点击的一端");
        helper.assertTrue(!helper.makeMockPlayer(GameType.SURVIVAL).startRiding(bench), "长凳超载");
        player.stopRiding();
        helper.assertTrue(first.equals(bench.getPassengerRidingPosition(mob)), "玩家离座时另一位乘客换座");
        bench.setOrientation(new PlasticEntityOrientation(Direction.UP, 1));
        bench.setPos(bench.position().add(1, 0, 0));
        Vec3 moved = bench.getPassengerRidingPosition(mob);
        helper.assertTrue(Math.abs(moved.z - first.z) > 0.4 && Math.abs(moved.x - bench.getX()) < 1e-5, "坐点未跟随移动和旋转");
        helper.succeed();
    }

    @GameTest(timeoutTicks = 20)
    @EmptyTemplate(value = "7x6x7", floor = true)
    @TestHolder(description = "带乘客的长凳重载后仍保留乘客原来的坐点")
    static void seatReload(ExtendedGameTestHelper helper) {
        var bench = seat(helper, platform(32, 14), 3, 2);
        var mob = helper.spawnWithNoFreeWill(EntityType.ZOMBIE, new Vec3(4.2, 2, 3.5));
        helper.assertTrue(mob.startRiding(bench), "重载前未能入座");
        Vec3 point = bench.getPassengerRidingPosition(mob);
        helper.assertTrue(point.x > bench.getX(), "重载前没有选中右侧坐点");
        var saved = bench.saveWithoutId(new CompoundTag());
        saved.putString("id", "anvilcraftplasticraft:universal_plastic");
        bench.discard();
        mob.discard();
        var loaded = EntityType.loadEntityRecursive(saved, helper.getLevel(),
            entity -> entity);
        helper.assertTrue(loaded instanceof UniversalPlasticEntity && loaded.getFirstPassenger() != null, "长凳重载后丢失乘客");
        helper.assertTrue(point.distanceToSqr(loaded.getPassengerRidingPosition(loaded.getFirstPassenger())) < 1e-6,
            "长凳重载后乘客从右侧换到了左侧");
        helper.succeed();
    }

    @GameTest(timeoutTicks = 20)
    @EmptyTemplate(value = "10x6x7", floor = true)
    @TestHolder(description = "成年疣猪兽只会坐上有足够宽度的坐面")
    static void hoglinNeedsRoom(ExtendedGameTestHelper helper) {
        var narrow = seat(helper, MoldingSeat.defaultModel(), 2, 2);
        var wide = seat(helper, platform(32, 32), 7, 2);
        var hoglin = helper.spawnWithNoFreeWill(EntityType.HOGLIN, new Vec3(2.5, 2, 3.5));
        hoglin.setBaby(false);
        narrow.tick();
        helper.assertTrue(!hoglin.isPassenger(), "窄椅容纳了成年疣猪兽");
        hoglin.setPos(wide.getBoundingBox().getCenter());
        wide.tick();
        helper.assertTrue(hoglin.getVehicle() == wide, "宽座位未吸附成年疣猪兽");
        helper.assertTrue(!helper.makeMockPlayer(GameType.SURVIVAL).startRiding(wide), "相邻坐点与疣猪兽重叠");
        helper.succeed();
    }

    @GameTest(timeoutTicks = 20)
    @EmptyTemplate(value = "7x6x7", floor = true)
    @TestHolder(description = "鳕鱼即使离水并接触坐板也不会自动入座")
    static void aquaticMobDoesNotBoard(ExtendedGameTestHelper helper) {
        var chair = seat(helper, MoldingSeat.defaultModel(), 3, 2);
        var fish = helper.spawnWithNoFreeWill(EntityType.COD, new Vec3(3.5, 2 + 9d / 16, 3.5));
        chair.tick();
        helper.assertTrue(!fish.isPassenger(), "鳕鱼被干燥的座位自动吸附");
        helper.succeed();
    }

    @GameTest(timeoutTicks = 20)
    @EmptyTemplate(value = "7x6x7", floor = true)
    @TestHolder(description = "水接触座位当刻释放乘客且在水中不会重新吸附")
    static void waterEjectsRiders(ExtendedGameTestHelper helper) {
        var chair = seat(helper, MoldingSeat.defaultModel(), 3, 2);
        var mob = helper.spawnWithNoFreeWill(EntityType.ZOMBIE, new Vec3(3.5, 2, 3.5));
        chair.tick();
        helper.assertTrue(mob.getVehicle() == chair, "入水前未吸附生物");
        helper.setBlock(new BlockPos(3, 2, 3), Blocks.WATER);
        chair.tick();
        helper.assertTrue(!mob.isPassenger(), "进水后生物仍在座位上");
        var next = helper.spawnWithNoFreeWill(EntityType.CHICKEN, new Vec3(3.5, 2.5, 3.5));
        chair.tick();
        helper.assertTrue(!next.isPassenger(), "水中座位再次吸附了生物");
        helper.succeed();
    }

    @GameTest(timeoutTicks = 20)
    @EmptyTemplate(value = "7x6x7", floor = true)
    @TestHolder(description = "座位粘成方块后仍能右击入座和吸附生物，移除后释放乘客")
    static void bondedSeat(ExtendedGameTestHelper helper) {
        var chair = seat(helper, MoldingSeat.defaultModel(), 3, 2);
        var occupied = new BlockPos(3, 2, 3);
        helper.setBlock(occupied, chair.getDisplayState().setValue(AbstractPlasticEntityBlock.BONDED, true));
        var block = (BondedEntityBlockEntity) helper.getLevel().getBlockEntity(helper.absolutePos(occupied));
        helper.assertTrue(block != null && block.initialize(chair, chair.getDisplayState(), Direction.UP, chair.getOrientation(), false),
            "座位方块化失败");
        chair.discard();
        var player = helper.makeMockPlayer(GameType.SURVIVAL);
        BlockPos anchor = helper.absolutePos(occupied);
        var hit = new BlockHitResult(anchor.getCenter().add(0, 1d / 16, 0), Direction.UP, anchor, false);
        helper.assertTrue(helper.getBlockState(occupied).useWithoutItem(helper.getLevel(), player, hit).consumesAction()
            && player.getVehicle() instanceof BondedSeatEntity, "右击粘合座位后玩家未入座");
        player.stopRiding();
        var mob = helper.spawnWithNoFreeWill(EntityType.ZOMBIE, new Vec3(3.5, 2, 4.2));
        block.tickFunctionalEntity();
        helper.assertTrue(mob.getVehicle() instanceof BondedSeatEntity, "粘合座位未吸附生物");
        helper.setBlock(occupied, Blocks.AIR);
        helper.runAfterDelay(2, () -> {
            helper.assertTrue(!mob.isPassenger(), "已移除的粘合座位仍持有乘客");
            helper.succeed();
        });
    }

    private static EditableMoldingModel platform(int width, int depth) {
        var surface = MoldingElement.cube("坐板", new MoldingVec3(24 - width / 2, 8, 24 - depth / 2),
            new MoldingVec3(24 + width / 2, 10, 24 + depth / 2));
        return EditableMoldingModel.empty().withRequestedType(MoldingProductTypes.SEAT_ID).withElements(List.of(surface));
    }

    private static UniversalPlasticEntity seat(ExtendedGameTestHelper helper, EditableMoldingModel model, int x, int y) {
        var baked = MoldingModelBaker.bake(model);
        int amount = baked.analysis().minimumMeltMillibuckets();
        var data = MoldedPlasticData.manufacture(model, baked,
            new FluidStack(PlasticraftFluids.UNIVERSAL_PLASTIC_MELT.get(), amount), amount);
        var stack = PlasticraftBlocks.UNIVERSAL_PLASTIC.asStack();
        MoldedPlasticData.set(stack, data);
        var seat = new UniversalPlasticEntity(PlasticraftEntities.UNIVERSAL_PLASTIC.get(), helper.getLevel(), Vec3.ZERO,
            PlasticraftBlocks.UNIVERSAL_PLASTIC.get().defaultBlockState(), stack, PlasticEntityOrientation.DEFAULT);
        seat.setPos(seat.plasticraft$placementPosition(helper.absolutePos(new BlockPos(x, y, 3)), seat.getOrientation()));
        seat.setNoGravity(true);
        helper.assertTrue(helper.getLevel().addFreshEntity(seat), "放置座位失败");
        return seat;
    }
}
