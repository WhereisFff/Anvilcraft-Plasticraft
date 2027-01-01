package dev.anvilcraft.plasticraft.gametest;

import dev.anvilcraft.plasticraft.block.AbstractPlasticEntityBlock;
import dev.anvilcraft.plasticraft.block.UniversalPlasticMeltFluidBlock;
import dev.anvilcraft.plasticraft.block.UniversalPlasticSolidification;
import dev.anvilcraft.plasticraft.block.entity.BondedEntityBlockEntity;
import dev.anvilcraft.plasticraft.block.entity.UniversalPlasticMeltBlockEntity;
import dev.anvilcraft.plasticraft.entity.AbstractPlasticEntity;
import dev.anvilcraft.plasticraft.entity.ClearPlasticBeaconInteraction;
import dev.anvilcraft.plasticraft.entity.ClearPlasticEntity;
import dev.anvilcraft.plasticraft.entity.PlasticEntityOrientation;
import dev.anvilcraft.plasticraft.entity.ResinAnvilEntity;
import dev.anvilcraft.plasticraft.entity.UniversalPlasticEntity;
import dev.anvilcraft.plasticraft.entity.adhesive.EntityBondManager;
import dev.anvilcraft.plasticraft.entity.collision.PlasticEntityCollisionBox;
import dev.anvilcraft.plasticraft.entity.collision.PlasticEntityGeometry;
import dev.anvilcraft.plasticraft.fluid.FluidTransfer;
import dev.anvilcraft.plasticraft.init.PlasticraftDataComponents;
import dev.anvilcraft.plasticraft.init.block.PlasticraftBlocks;
import dev.anvilcraft.plasticraft.init.block.PlasticraftFluids;
import dev.anvilcraft.plasticraft.init.entity.PlasticraftEntities;
import dev.anvilcraft.plasticraft.init.item.PlasticraftItems;
import dev.anvilcraft.plasticraft.item.AbstractPlasticEntityItem;
import dev.anvilcraft.plasticraft.item.DyeableMaterial;
import dev.anvilcraft.plasticraft.item.MoldedPlasticDemoItemStacks;
import dev.anvilcraft.plasticraft.item.PlasticItemData;
import dev.anvilcraft.plasticraft.item.PlasticMeltColor;
import dev.anvilcraft.plasticraft.material.PlasticMaterial;
import dev.anvilcraft.plasticraft.molding.bake.BakedMoldingModel;
import dev.anvilcraft.plasticraft.molding.bake.MoldingModelBaker;
import dev.anvilcraft.plasticraft.molding.model.EditableMoldingModel;
import dev.anvilcraft.plasticraft.molding.model.MoldingElement;
import dev.anvilcraft.plasticraft.molding.model.MoldingTransform;
import dev.anvilcraft.plasticraft.molding.model.MoldingVec3;
import dev.anvilcraft.plasticraft.molding.product.MoldedPlasticData;
import dev.anvilcraft.plasticraft.molding.type.MoldingProductTypes;
import dev.anvilcraft.plasticraft.network.LockPlasticPlacementPacket;
import dev.dubhe.anvilcraft.api.fluid.network.FluidNetworkScanner;
import dev.dubhe.anvilcraft.block.RedstoneWireBlock;
import dev.dubhe.anvilcraft.block.RedstoneWireNetworkManager;
import dev.dubhe.anvilcraft.block.entity.CreativeLaserBlockEntity;
import dev.dubhe.anvilcraft.block.fluid.PipeBlock;
import dev.dubhe.anvilcraft.block.laser.CreativeLaserBlock;
import dev.dubhe.anvilcraft.block.logistics.sliding.SlidingRailBlock;
import dev.dubhe.anvilcraft.block.power.consumer.HeaterBlock;
import dev.dubhe.anvilcraft.init.block.ModBlocks;
import dev.dubhe.anvilcraft.init.item.ModItems;
import dev.dubhe.anvilcraft.item.tool.MultitoolItem;
import dev.dubhe.anvilcraft.item.tool.MultitoolMode;
import dev.dubhe.anvilcraft.util.AccelerateManager;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.resources.Identifier;
import net.minecraft.server.commands.FillBiomeCommand;
import net.minecraft.util.CommonColors;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.decoration.ItemFrame;
import net.minecraft.world.entity.decoration.LeashFenceKnotEntity;
import net.minecraft.world.entity.item.FallingBlockEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.LeadItem;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CampfireBlock;
import net.minecraft.world.level.block.ObserverBlock;
import net.minecraft.world.level.block.entity.BeaconBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.RedstoneSide;
import net.minecraft.world.level.block.state.properties.SlabType;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.BooleanOp;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.transfer.fluid.FluidStacksResourceHandler;
import net.neoforged.testframework.annotation.TestHolder;
import net.neoforged.testframework.gametest.EmptyTemplate;
import net.neoforged.testframework.gametest.ExtendedGameTestHelper;
import net.neoforged.testframework.gametest.GameTest;
import net.neoforged.testframework.gametest.GameTestPlayer;

import java.util.ArrayList;
import java.util.List;

/** TODO-00 通用塑料块、物品、实体、固化和公共物理的回归测试。 */
public final class UniversalPlasticGameTests {
    private static final double EPSILON = 1.0E-6D;

    private UniversalPlasticGameTests() {
    }

    @GameTest(timeoutTicks = 20)
    @EmptyTemplate(value = "3x4x3", floor = true)
    @TestHolder(description = "五种塑料粒都能用主手和副手持续盘动，松手后保留原有颜色和数量")
    static void rollPlasticGranules(ExtendedGameTestHelper helper) {
        var player = helper.makeMockPlayer(GameType.SURVIVAL);
        for (var material : PlasticMaterial.values()) {
            for (var hand : InteractionHand.values()) {
                var stack = new ItemStack(material.granule(), 7);
                PlasticMeltColor.set(stack, DyeColor.CYAN);
                var original = stack.copy();
                player.setItemInHand(hand, stack);
                var result = stack.use(helper.getLevel(), player, hand);
                check(result.consumesAction() && player.isUsingItem() && player.getUsedItemHand() == hand,
                    material.key() + " 没有从 " + hand + " 开始盘动");
                player.releaseUsingItem();
                check(!player.isUsingItem() && ItemStack.matches(original, player.getItemInHand(hand)),
                    material.key() + " 停止盘动后改变了 " + hand + " 的物品");
            }
        }
        helper.succeed();
    }

    @GameTest(timeoutTicks = 110)
    @EmptyTemplate(value = "7x7x3", floor = true)
    @TestHolder(description = "弹性塑料粒落地后逐次弹低并停稳，蜂蜜块会吸收回弹，拾取后保留颜色与数量")
    static void droppedElasticGranulesBounce(ExtendedGameTestHelper helper) {
        var original = new ItemStack(PlasticMaterial.ELASTIC.granule(), 7);
        PlasticMeltColor.set(original, DyeColor.CYAN);
        var level = helper.getLevel();
        Vec3 start = helper.absoluteVec(new Vec3(1.5, 5, 1.5));
        double floor = helper.absolutePos(new BlockPos(1, 2, 1)).getY();
        var surface = new BlockPos(5, 2, 1);
        helper.setBlock(surface, Blocks.STONE_SLAB.defaultBlockState().setValue(BlockStateProperties.WATERLOGGED, true));
        var wet = new ItemEntity(level, start.x + 4, floor + 1.1, start.z, original.copy(), 0, -0.7, 0);
        wet.tick();
        helper.assertTrue(close(wet.getY(), floor + 0.5) && wet.getDeltaMovement().y <= 0, "弹性塑料粒入水当刻从含水台阶上弹起");
        helper.setBlock(surface, Blocks.HONEY_BLOCK);
        var elastic = new ItemEntity(level, start.x, start.y, start.z, original.copy(), 0, 0, 0);
        var ordinary = new ItemEntity(level, start.x + 2, start.y, start.z, new ItemStack(PlasticMaterial.UNIVERSAL.granule()), 0, 0, 0);
        var honey = new ItemEntity(level, start.x + 4, start.y, start.z, original.copy(), 0, 0, 0);
        for (var drop : List.of(elastic, ordinary, honey)) {
            helper.assertTrue(level.addFreshEntity(drop), "塑料粒掉落物生成失败");
        }
        var peaks = new ArrayList<Double>();
        helper.startSequence().thenExecuteFor(80, () -> {
            helper.assertTrue(ordinary.getDeltaMovement().y <= 0, "通用塑料粒在普通地面上弹起");
            helper.assertTrue(honey.getDeltaMovement().y <= 0, "弹性塑料粒在蜂蜜块上弹起");
            double height = elastic.getY() - floor;
            if (close(elastic.yo, floor) && height > EPSILON) {
                peaks.add(height);
            } else if (!peaks.isEmpty() && height > peaks.getLast()) {
                peaks.set(peaks.size() - 1, height);
            }
        }).thenExecute(() -> {
            helper.assertTrue(peaks.size() >= 2 && peaks.getFirst() > 0.5, "弹性塑料粒落地后没有连续弹起");
            for (int i = 1; i < peaks.size(); i++) {
                helper.assertTrue(peaks.get(i) < peaks.get(i - 1), "弹性塑料粒的回弹高度没有逐次降低");
            }
        }).thenExecuteFor(16, () -> {
            helper.assertTrue(elastic.onGround() && close(elastic.getY(), floor), "弹性塑料粒停稳后又开始跳动");
        }).thenExecute(() -> {
            var player = helper.makeMockPlayer(GameType.SURVIVAL);
            elastic.playerTouch(player);
            helper.assertTrue(ItemStack.matches(original, findInventoryStack(player, original.getItem())), "拾取的弹性塑料粒颜色或数量改变");
        }).thenSucceed();
    }

    @GameTest(timeoutTicks = 20)
    @EmptyTemplate(value = "11x5x9", floor = true)
    @TestHolder(description = "Ordinary and gamma lasers pass through clear plastic and stop at and destroy opaque plastic")
    static void nativeLaserModesRespectPlasticTargets(ExtendedGameTestHelper helper) {
        for (boolean gamma : new boolean[]{false, true}) {
            String mode = gamma ? "gamma laser" : "ordinary laser";
            int z = gamma ? 6 : 2;
            BlockPos origin = helper.absolutePos(new BlockPos(1, 2, z));
            BlockPos clearPos = helper.absolutePos(new BlockPos(3, 2, z));
            BlockPos targetPos = helper.absolutePos(new BlockPos(5, 2, z));
            helper.getLevel().setBlockAndUpdate(origin, ModBlocks.CREATIVE_LASER.getDefaultState()
                .setValue(CreativeLaserBlock.FACING, Direction.EAST));
            helper.setBlock(new BlockPos(9, 2, z), Blocks.BEDROCK);
            check(helper.getLevel().getBlockEntity(origin) instanceof CreativeLaserBlockEntity,
                mode + " emitter was not created");
            CreativeLaserBlockEntity laser = (CreativeLaserBlockEntity) helper.getLevel().getBlockEntity(origin);
            laser.setConfiguredLevel(5);
            laser.setGamma(gamma);
            UniversalPlasticEntity clear = PlasticMaterial.CLEAR.createEntity(
                helper.getLevel(), Vec3.atBottomCenterOf(clearPos), PlasticMaterial.CLEAR.displayState(DyeColor.WHITE),
                PlasticMaterial.CLEAR.productStack(DyeColor.WHITE), PlasticEntityOrientation.DEFAULT
            );
            clear.setNoGravity(true);
            check(helper.getLevel().addFreshEntity(clear), mode + " clear target did not spawn");
            UniversalPlasticEntity opaque = createUniversal(helper, Vec3.atBottomCenterOf(targetPos),
                PlasticraftBlocks.UNIVERSAL_PLASTIC.getDefaultState(), PlasticraftBlocks.UNIVERSAL_PLASTIC.asStack());
            opaque.setNoGravity(true);
            var protectedTarget = helper.spawnWithNoFreeWill(EntityTypes.CREEPER, new Vec3(7.5D, 2d, z + 0.5D));
            protectedTarget.setNoGravity(true);
            float health = protectedTarget.getHealth();
            laser.tick(helper.getLevel());
            check(clear.isAlive(), mode + " damaged transparent plastic");
            check(opaque.isAlive(), mode + " destroyed its opaque plastic target on the first hit");
            check(targetPos.equals(laser.getIrradiateBlockPos()), mode + " did not stop at the opaque plastic surface");
            check(protectedTarget.getHealth() == health, mode + " damaged a mob behind the opaque plastic blocker");
            laser.tick(helper.getLevel());
            check(opaque.isRemoved(), mode + " did not destroy its opaque plastic target on the second hit");
            check(clear.isAlive() && protectedTarget.getHealth() == health, mode + " damaged an entity outside its target");
            helper.getLevel().removeBlock(origin, false);
        }
        helper.succeed();
    }

    @GameTest(timeoutTicks = 20)
    @EmptyTemplate(value = "7x5x7", floor = true)
    @TestHolder(description = "Creative attacks remove plastic entities without item drops")
    static void creativeEntityDestructionHasNoDrop(ExtendedGameTestHelper helper) {
        BlockPos occupied = new BlockPos(3, 2, 3);
        ItemStack drop = PlasticraftBlocks.UNIVERSAL_PLASTIC.asStack();
        PlasticMeltColor.set(drop, DyeColor.CYAN);
        UniversalPlasticEntity entity = createUniversal(
            helper,
            Vec3.atCenterOf(helper.absolutePos(occupied)).add(0d, -0.5D, 0d),
            PlasticraftBlocks.UNIVERSAL_PLASTIC.get().defaultBlockState(),
            drop
        );
        entity.setNoGravity(true);
        Player player = helper.makeMockPlayer(GameType.CREATIVE);

        check(entity.hurtServer(helper.getLevel(), player.damageSources().playerAttack(player), 1.0F),
            "creative attack did not destroy the plastic entity");
        check(entity.isRemoved(), "creative attack left the plastic entity alive");
        check(helper.getLevel().getEntitiesOfClass(
            ItemEntity.class,
            new AABB(helper.absolutePos(occupied)).inflate(1.0D),
            item -> item.getItem().is(PlasticraftBlocks.UNIVERSAL_PLASTIC.asItem())
        ).isEmpty(), "creative attack dropped the plastic entity item");
        helper.succeed();
    }

    @GameTest(timeoutTicks = 30)
    @EmptyTemplate(value = "7x5x7", floor = true)
    @TestHolder(description = "Survival attacks break plastic entities only on a follow-up hit within ten ticks")
    static void survivalEntityDestructionRequiresTwoHits(ExtendedGameTestHelper helper) {
        var level = helper.getLevel();
        BlockPos pos = helper.absolutePos(new BlockPos(3, 2, 3));
        UniversalPlasticEntity entity = createUniversal(helper, Vec3.atBottomCenterOf(pos),
            PlasticraftBlocks.UNIVERSAL_PLASTIC.getDefaultState(), PlasticraftBlocks.UNIVERSAL_PLASTIC.asStack());
        entity.setNoGravity(true);
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        var attack = level.damageSources().playerAttack(player);
        AABB bounds = new AABB(pos).inflate(1);

        helper.startSequence()
            .thenExecute(() -> {
                check(entity.hurtServer(level, attack, 1f) && entity.isAlive(), "first survival hit destroyed the plastic entity");
                check(level.getEntitiesOfClass(ItemEntity.class, bounds).isEmpty(), "first survival hit dropped items");
            })
            .thenExecuteAfter(11, () -> {
                check(entity.hurtServer(level, attack, 1f) && entity.isAlive(), "an expired hit still counted toward destruction");
                check(level.getEntitiesOfClass(ItemEntity.class, bounds).isEmpty(), "a hit after expiry dropped items");
            })
            .thenExecuteAfter(10, () -> {
                check(entity.hurtServer(level, attack, 1f) && entity.isRemoved(), "follow-up hit at ten ticks did not destroy plastic");
                var drops = level.getEntitiesOfClass(ItemEntity.class, bounds);
                check(drops.size() == 1 && drops.getFirst().getItem().is(PlasticraftBlocks.UNIVERSAL_PLASTIC.asItem())
                    && drops.getFirst().getItem().getCount() == 1, "destruction did not drop exactly one plastic entity item");
            })
            .thenSucceed();
    }

    @GameTest(timeoutTicks = 20)
    @EmptyTemplate(value = "9x5x7", floor = true)
    @TestHolder(description = "Explosion and invulnerability-bypassing damage destroy plastic entities on the first hit")
    static void specialDamageImmediatelyDestroysPlasticEntities(ExtendedGameTestHelper helper) {
        var level = helper.getLevel();
        var sources = level.damageSources();
        var damage = List.of(sources.explosion(null, null), sources.genericKill());
        for (int index = 0; index < damage.size(); index++) {
            BlockPos pos = helper.absolutePos(new BlockPos(2 + index * 4, 2, 3));
            UniversalPlasticEntity entity = createUniversal(helper, Vec3.atBottomCenterOf(pos),
                PlasticraftBlocks.UNIVERSAL_PLASTIC.getDefaultState(), PlasticraftBlocks.UNIVERSAL_PLASTIC.asStack());
            var source = damage.get(index);
            entity.setPermanentlyInvulnerable(source == sources.genericKill());
            check(entity.hurtServer(level, source, 1f) && entity.isRemoved(),
                source.getMsgId() + " did not destroy plastic immediately");
        }
        helper.succeed();
    }

    @GameTest(timeoutTicks = 20)
    @EmptyTemplate(value = "13x7x7", floor = true)
    @TestHolder(description = "Molded tanks and cauldrons retain lava in free and bonded forms")
    static void moldedFluidContainersRetainLava(ExtendedGameTestHelper helper) {
        assertMoldedTankRetainsLava(helper, PlasticMaterial.UNIVERSAL, new BlockPos(2, 2, 3));
        assertMoldedTankRetainsLava(helper, PlasticMaterial.HEAT_RESISTANT, new BlockPos(6, 2, 3));
        assertBondedMoldedTankRetainsLava(helper, new BlockPos(10, 2, 3));
        assertBondedMoldedCauldronRetainsLava(helper, new BlockPos(10, 2, 5));
        helper.succeed();
    }

    @GameTest(timeoutTicks = 20)
    @EmptyTemplate(value = "7x6x7", floor = true)
    @TestHolder(description = "先铺竖管再放两个成型储罐，接收罐粘合后管网仍能自动输水")
    static void tanksJoinExistingPipe(ExtendedGameTestHelper helper) {
        var level = helper.getLevel();
        var bottom = new BlockPos(3, 2, 3);
        helper.setBlock(bottom.above(), ModBlocks.PIPE_STRAIGHT.getDefaultState().setValue(PipeBlock.AXIS, Direction.Axis.Y));
        var source = newMoldedProduct(helper, PlasticMaterial.CLEAR, bottom.above(2), MoldingProductTypes.TANK_ID, "上罐");
        var target = newMoldedProduct(helper, PlasticMaterial.UNIVERSAL, bottom, MoldingProductTypes.TANK_ID, "下罐");
        source.setPos(source.position().add(0, 0.125, 0));
        var water = new FluidStack(Fluids.WATER, 375);
        source.getMoldedFluidHandler().setFluids(List.of(water));
        helper.startSequence()
            .thenExecuteAfter(2, () -> helper.assertTrue(level.addFreshEntity(source) && level.addFreshEntity(target), "储罐生成失败"))
            .thenWaitUntil(() -> helper.assertTrue(source.getMoldedFluidHandler().getBottomFluid().isEmpty()
                && FluidStack.matches(target.getMoldedFluidHandler().getBottomFluid(), water), "预先铺设的竖管未将上罐的水全部输送到下罐"))
            .thenExecute(() -> {
                helper.setBlock(bottom, target.getDisplayState().setValue(AbstractPlasticEntityBlock.BONDED, true));
                var bonded = (BondedEntityBlockEntity) level.getBlockEntity(helper.absolutePos(bottom));
                helper.assertTrue(bonded != null
                    && bonded.initialize(target, target.getDisplayState(), Direction.UP, PlasticEntityOrientation.DEFAULT, true), "下罐粘合失败");
                target.discard();
                source.getMoldedFluidHandler().setFluids(List.of(water));
            })
            .thenWaitUntil(() -> {
                var bonded = (BondedEntityBlockEntity) level.getBlockEntity(helper.absolutePos(bottom));
                var fluids = bonded == null ? null : bonded.getCapabilityFluidHandler();
                helper.assertTrue(fluids != null && fluids.getAmountAsInt(0) == 2 * water.getAmount()
                    && source.getMoldedFluidHandler().getBottomFluid().isEmpty(), "下罐粘合后管网未继续输水或水量不守恒");
            })
            .thenSucceed();
    }

    @GameTest(timeoutTicks = 20)
    @EmptyTemplate(value = "9x6x7", floor = true)
    @TestHolder(description = "跨格储罐的侧壁能接收管道进液，移开后断开，粘合到原位后重新接通")
    static void tankPipeAtOuterWall(ExtendedGameTestHelper helper) {
        var anchor = new BlockPos(4, 2, 3);
        var model = EditableMoldingModel.empty().withRequestedType(MoldingProductTypes.TANK_ID).withElements(List.of(
            MoldingElement.cube("底板", MoldingVec3.ZERO, new MoldingVec3(48, 1, 16)),
            MoldingElement.cube("顶板", new MoldingVec3(0, 15, 0), new MoldingVec3(48, 16, 16)),
            MoldingElement.cube("西壁", new MoldingVec3(0, 1, 0), new MoldingVec3(1, 15, 16)),
            MoldingElement.cube("东壁", new MoldingVec3(47, 1, 0), new MoldingVec3(48, 15, 16)),
            MoldingElement.cube("北壁", new MoldingVec3(1, 1, 0), new MoldingVec3(47, 15, 1)),
            MoldingElement.cube("南壁", new MoldingVec3(1, 1, 15), new MoldingVec3(47, 15, 16))
        ));
        var tank = moldedSupport(helper, anchor.above(), model, PlasticEntityOrientation.DEFAULT);
        var level = helper.getLevel();
        var wall = helper.absolutePos(anchor).west();
        var pipe = wall.west();
        level.setBlockAndUpdate(pipe, ModBlocks.PIPE_STRAIGHT.getDefaultState().setValue(PipeBlock.AXIS, Direction.Axis.X));
        var network = FluidNetworkScanner.scan(level, pipe);
        var water = new FluidStack(Fluids.WATER, 250);
        var source = new FluidStacksResourceHandler(1, 500);
        FluidTransfer.EXECUTE.fill(source, water.copyWithAmount(500));
        helper.assertTrue(network != null && wall.equals(network.pushExact(source, pipe.west(), pipe, pipe.getY() + 1, water))
            && FluidStack.matches(tank.getMoldedFluidHandler().getBottomFluid(), water), "管道未向实体储罐的跨格侧壁注水");
        tank.setPos(tank.position().add(0, 0, 2));
        helper.assertTrue(network.pushExact(source, pipe.west(), pipe, pipe.getY() + 1, water) == null
            && source.getAmountAsInt(0) == 250, "实体储罐移开后仍从原管口接收流体");
        helper.setBlock(anchor, tank.getDisplayState().setValue(AbstractPlasticEntityBlock.BONDED, true));
        var bonded = (BondedEntityBlockEntity) level.getBlockEntity(helper.absolutePos(anchor));
        helper.assertTrue(bonded != null
            && bonded.initialize(tank, tank.getDisplayState(), Direction.UP, PlasticEntityOrientation.DEFAULT, true), "储罐粘合失败");
        tank.discard();
        var connected = FluidNetworkScanner.scan(level, pipe);
        var fluids = bonded.getCapabilityFluidHandler();
        helper.assertTrue(connected != null && wall.equals(connected.pushExact(source, pipe.west(), pipe, pipe.getY() + 1, water))
            && fluids != null && fluids.getAmountAsInt(0) == 500 && source.getAmountAsInt(0) == 0, "粘合储罐未从跨格侧壁继续进液");
        helper.succeed();
    }

    @GameTest(timeoutTicks = 20)
    @EmptyTemplate(value = "7x6x7", floor = true)
    @TestHolder(description = "手持桶只能从成型储罐顶层取液，顶层不足一桶时不得穿过它抽取底层")
    static void tankBucketUsesOnlyTheTopLayer(ExtendedGameTestHelper helper) {
        var tank = newMoldedProduct(helper, PlasticMaterial.UNIVERSAL, new BlockPos(3, 2, 3), MoldingProductTypes.TANK_ID, "储罐");
        check(helper.getLevel().addFreshEntity(tank), "成型储罐生成失败");
        var fluids = tank.getMoldedFluidHandler();
        fluids.setFluids(List.of(new FluidStack(Fluids.WATER, 1000), new FluidStack(Fluids.LAVA, 500)));
        var player = helper.makeMockPlayer(GameType.SURVIVAL);
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.BUCKET));
        tank.interact(player, InteractionHand.MAIN_HAND);
        check(player.getMainHandItem().is(Items.BUCKET) && fluids.getFluidInTank(0).getAmount() == 1000
            && fluids.getFluidInTank(1).getAmount() == 500, "顶层不足一桶时改变了桶或储罐分层");
        check(fluids.fill(new FluidStack(Fluids.LAVA, 500), FluidTransfer.EXECUTE) == 500, "未能补足顶层熔岩");
        tank.interact(player, InteractionHand.MAIN_HAND);
        check(player.getMainHandItem().is(Items.LAVA_BUCKET) && fluids.getFluidInTank(1).isEmpty()
            && fluids.getFluidInTank(0).is(Fluids.WATER) && fluids.getFluidInTank(0).getAmount() == 1000,
            "空桶未取出顶层熔岩或错误消耗了底层水");
        tank.interact(player, InteractionHand.MAIN_HAND);
        check(player.getMainHandItem().is(Items.BUCKET) && fluids.getFluidInTank(1).is(Fluids.LAVA)
            && fluids.getFluidInTank(1).getAmount() == 1000, "倒回熔岩时未恢复原分层");
        helper.succeed();
    }

    @GameTest(timeoutTicks = 20)
    @EmptyTemplate(value = "11x6x7", floor = true)
    @TestHolder(description = "Two heat exposures from lit campfires and active electric heaters destroy non-heat-resistant plastic")
    static void hotSupportsDamagePlasticEntities(ExtendedGameTestHelper helper) {
        assertHeatSourceDamage(
            helper,
            new BlockPos(2, 2, 3),
            Blocks.CAMPFIRE.defaultBlockState().setValue(CampfireBlock.LIT, true),
            "campfire"
        );
        assertHeatSourceDamage(
            helper,
            new BlockPos(5, 2, 3),
            Blocks.SOUL_CAMPFIRE.defaultBlockState().setValue(CampfireBlock.LIT, true),
            "soul campfire"
        );
        assertHeatSourceDamage(
            helper,
            new BlockPos(8, 2, 3),
            ModBlocks.HEATER.get().defaultBlockState()
                .setValue(HeaterBlock.POWERED, false)
                .setValue(HeaterBlock.OVERLOAD, false),
            "electric heater"
        );
        helper.succeed();
    }

    @GameTest(timeoutTicks = 20)
    @EmptyTemplate(value = "5x5x5", floor = true)
    @TestHolder(description = "Every clear plastic dye state provides its matching beacon beam color")
    static void clearPlasticDyeStatesTintBeaconBeams(ExtendedGameTestHelper helper) {
        BlockPos relativePos = new BlockPos(2, 2, 2);
        BlockPos pos = helper.absolutePos(relativePos);
        BlockPos beaconPos = pos.below();
        for (DyeColor color : DyeColor.values()) {
            helper.setBlock(
                relativePos,
                PlasticraftBlocks.CLEAR_PLASTIC.get().defaultBlockState().setValue(DyeableMaterial.COLOR, color)
            );
            Integer beamColor = helper.getLevel()
                .getBlockState(pos)
                .getBeaconColorMultiplier(helper.getLevel(), pos, beaconPos);
            check(
                Integer.valueOf(CommonColors.TEXTURE_TINT_COLORS.pick(color)).equals(beamColor),
                "clear plastic " + color.getName() + " did not match its beacon beam color"
            );
        }
        helper.succeed();
    }

    @GameTest(timeoutTicks = 100)
    @EmptyTemplate(value = "5x7x5", floor = true)
    @TestHolder(description = "A placed clear plastic entity tints a beacon beam above the world surface")
    static void placedClearPlasticTintsBeaconBeam(ExtendedGameTestHelper helper) {
        BlockPos beaconPos = new BlockPos(2, 2, 2);
        BlockPos plasticPos = new BlockPos(2, 4, 2);
        for (int x = 1; x <= 3; x++) {
            for (int z = 1; z <= 3; z++) {
                helper.setBlock(new BlockPos(x, 1, z), Blocks.IRON_BLOCK);
            }
        }
        helper.setBlock(beaconPos, Blocks.BEACON);
        BlockState displayState = PlasticraftBlocks.CLEAR_PLASTIC.get().defaultBlockState()
            .setValue(DyeableMaterial.COLOR, DyeColor.YELLOW);
        ItemStack drop = PlasticraftBlocks.CLEAR_PLASTIC.asStack();
        PlasticMeltColor.set(drop, DyeColor.YELLOW);
        ClearPlasticEntity plastic = new ClearPlasticEntity(
            PlasticraftEntities.CLEAR_PLASTIC.get(),
            helper.getLevel(),
            Vec3.atCenterOf(helper.absolutePos(plasticPos)).add(0.75D, -0.5D, 0d),
            displayState,
            drop,
            PlasticEntityOrientation.DEFAULT
        );
        plastic.setNoGravity(true);
        check(helper.getLevel().addFreshEntity(plastic), "failed to add clear plastic entity above beacon");

        helper.runAfterDelay(1, () -> {
            BlockPos absolutePlasticPos = helper.absolutePos(plasticPos);
            check(
                plastic.getBoundingBox().intersects(new AABB(absolutePlasticPos)),
                "edge-overlapping clear plastic entity did not enter the beacon block"
            );
            check(
                ClearPlasticBeaconInteraction.beamColorAt(helper.getLevel(), absolutePlasticPos) == null,
                "edge-overlapping clear plastic entity unexpectedly tinted the beacon beam"
            );
            plastic.setPos(Vec3.atCenterOf(absolutePlasticPos).add(0d, -0.5D, 0d));
        });

        helper.runAfterDelay(90, () -> {
            check(helper.getLevel().getBlockState(helper.absolutePos(plasticPos)).isAir(),
                "clear plastic entity unexpectedly left a block placeholder");
            check(
                plastic.getDisplayState().getValue(DyeableMaterial.COLOR) == DyeColor.YELLOW,
                "clear plastic entity lost its yellow display state"
            );
            check(helper.getLevel().getBlockEntity(helper.absolutePos(beaconPos)) instanceof BeaconBlockEntity,
                "beacon block entity was not created");
            BeaconBlockEntity beacon = (BeaconBlockEntity) helper.getLevel().getBlockEntity(helper.absolutePos(beaconPos));
            check(!beacon.getBeamSections().isEmpty(), "beacon did not find the clear plastic entity");
            int expectedColor = CommonColors.TEXTURE_TINT_COLORS.pick(DyeColor.YELLOW);
            String sectionColors = beacon.getBeamSections().stream()
                .map(section -> String.format("%08X", section.getColor()))
                .toList()
                .toString();
            check(
                beacon.getBeamSections().getLast().getColor() == expectedColor,
                "clear plastic entity did not produce the yellow stained-glass beam colour: expected=%08X, actual=%08X, "
                    .formatted(
                        expectedColor,
                        beacon.getBeamSections().getLast().getColor()
                    )
                    + "sections=" + sectionColors
                    + ", entityColor=%08X".formatted(
                        ClearPlasticBeaconInteraction.beamColorAt(
                            helper.getLevel(),
                            helper.absolutePos(plasticPos)
                        )
                    )
            );
            helper.succeed();
        });
    }

    @GameTest(timeoutTicks = 20)
    @EmptyTemplate(value = "7x6x7", floor = true)
    @TestHolder(description = "Every world melt solidifies into its own colour-preserving 16x16x14 product once")
    static void solidificationTransaction(ExtendedGameTestHelper helper) {
        BlockPos relativePos = new BlockPos(3, 2, 3);
        BlockPos pos = helper.absolutePos(relativePos);
        for (PlasticMaterial material : PlasticMaterial.values()) {
            helper.getLevel().setBlockAndUpdate(pos, material.meltBlock().defaultBlockState());
            check(helper.getLevel().getBlockEntity(pos) instanceof UniversalPlasticMeltBlockEntity,
                material.key() + " melt block entity was not created");
            ((UniversalPlasticMeltBlockEntity) helper.getLevel().getBlockEntity(pos)).setColor(DyeColor.PURPLE);
            check(UniversalPlasticSolidification.solidify(helper.getLevel(), pos), material.key() + " melt did not solidify");
            check(!UniversalPlasticSolidification.solidify(helper.getLevel(), pos), material.key() + " melt solidified twice");
            assertCooledProduct(helper, pos, material, DyeColor.PURPLE).discard();
        }
        assertNoGranules(helper);
        helper.succeed();
    }

    @GameTest(timeoutTicks = 20)
    @EmptyTemplate(value = "7x6x7", floor = true)
    @TestHolder(description = "Engineering melt solidifies into a 16x16x14 engineering product with its colour")
    static void engineeringSolidificationPreservesMaterial(ExtendedGameTestHelper helper) {
        BlockPos relativePos = new BlockPos(3, 2, 3);
        BlockPos pos = helper.absolutePos(relativePos);
        helper.getLevel().setBlockAndUpdate(
            pos,
            PlasticraftBlocks.ENGINEERING_PLASTIC_MELT.get().defaultBlockState()
        );
        check(helper.getLevel().getBlockEntity(pos) instanceof UniversalPlasticMeltBlockEntity,
            "engineering melt block entity was not created");
        ((UniversalPlasticMeltBlockEntity) helper.getLevel().getBlockEntity(pos)).setColor(DyeColor.LIGHT_BLUE);

        check(UniversalPlasticSolidification.solidify(helper.getLevel(), pos), "engineering melt did not solidify");
        assertCooledProduct(helper, pos, PlasticMaterial.ENGINEERING, DyeColor.LIGHT_BLUE);
        assertNoGranules(helper);
        helper.succeed();
    }

    @GameTest(timeoutTicks = 20)
    @EmptyTemplate(value = "11x7x7", floor = true)
    @TestHolder(description = "Rain, adjacent water, and coolant tags all use the same block result")
    static void allWorldCoolingTriggers(ExtendedGameTestHelper helper) {
        BlockPos waterMelt = new BlockPos(2, 2, 3);
        placeMelt(helper, waterMelt, DyeColor.CYAN);
        helper.setBlock(waterMelt.east(), Blocks.WATER);
        check(
            UniversalPlasticMeltFluidBlock.trySolidifyFromEnvironment(
                helper.getLevel(),
                helper.absolutePos(waterMelt)
            ),
            "adjacent water did not trigger solidification"
        );

        BlockPos coolantMelt = new BlockPos(5, 2, 3);
        placeMelt(helper, coolantMelt, DyeColor.RED);
        helper.setBlock(coolantMelt.east(), Blocks.ICE);
        check(
            UniversalPlasticMeltFluidBlock.trySolidifyFromEnvironment(
                helper.getLevel(),
                helper.absolutePos(coolantMelt)
            ),
            "PLASTIC_MELT_COOLANTS block did not trigger solidification"
        );

        BlockPos rainMelt = helper.getLevel().getHeightmapPos(
            Heightmap.Types.MOTION_BLOCKING,
            helper.absolutePos(new BlockPos(8, 0, 3))
        );
        placeMeltAt(helper, rainMelt, DyeColor.LIME);
        // 测试结构上方的降水采样点可能在模板之外，按实际采样格设置群系。
        BlockPos precipitationPos = rainMelt.above();
        final var originalBiome = helper.getLevel().getBiome(precipitationPos);
        var plains = helper.getLevel().registryAccess().lookupOrThrow(Registries.BIOME).getOrThrow(Biomes.PLAINS);
        FillBiomeCommand.fill(helper.getLevel(), precipitationPos, precipitationPos, plains);
        helper.getLevel().getServer().setWeatherParameters(0, 20, true, false);
        helper.getLevel().setRainLevel(1.0F);
        try {
            check(helper.getLevel().isRaining(), "rain level was not active");
            check(helper.getLevel().canSeeSky(precipitationPos), "rain test position could not see the sky");
            check(
                helper.getLevel().getHeightmapPos(Heightmap.Types.MOTION_BLOCKING, precipitationPos).getY()
                    <= precipitationPos.getY(),
                "rain test position was below the motion-blocking heightmap"
            );
            check(
                helper.getLevel().getBiome(precipitationPos).value().getPrecipitationAt(precipitationPos, helper.getLevel().getSeaLevel())
                    == Biome.Precipitation.RAIN,
                "rain test biome did not produce rain"
            );
            check(
                helper.getLevel().isRainingAt(precipitationPos),
                "rain test position was not exposed to precipitation"
            );
            check(
                UniversalPlasticMeltFluidBlock.trySolidifyFromEnvironment(
                    helper.getLevel(),
                    rainMelt
                ),
                "rain did not trigger solidification"
            );
        } finally {
            // 天气属于整张测试维度；立即恢复，避免影响并行的其他 GameTest。
            helper.getLevel().getServer().setWeatherParameters(6_000, 0, false, false);
            helper.getLevel().setRainLevel(0);
            FillBiomeCommand.fill(helper.getLevel(), precipitationPos, precipitationPos, originalBiome);
        }

        assertCooledProduct(
            helper,
            helper.absolutePos(waterMelt),
            PlasticMaterial.UNIVERSAL,
            DyeColor.CYAN
        );
        assertCooledProduct(
            helper,
            helper.absolutePos(coolantMelt),
            PlasticMaterial.UNIVERSAL,
            DyeColor.RED
        );
        assertCooledProduct(helper, rainMelt, PlasticMaterial.UNIVERSAL, DyeColor.LIME);
        assertNoGranules(helper);
        helper.succeed();
    }

    @GameTest(timeoutTicks = 20)
    @EmptyTemplate(value = "9x6x9", floor = true)
    @TestHolder(description = "Every plastic preserves material data across placement, persistence, magnetism and hammer recovery")
    static void itemEntityAndHammerRoundTrip(ExtendedGameTestHelper helper) {
        for (PlasticMaterial material : PlasticMaterial.values()) {
            assertItemEntityAndHammerRoundTrip(helper, material);
        }
        helper.succeed();
    }

    private static void assertItemEntityAndHammerRoundTrip(ExtendedGameTestHelper helper, PlasticMaterial material) {
        BlockPos support = new BlockPos(4, 1, 4);
        helper.setBlock(support, Blocks.STONE);
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        ItemStack stack = material.productStack(DyeColor.MAGENTA);
        DyeColor expectedDisplayColor = DyeableMaterial.supportsDyeing(PlasticItemData.getMaterial(stack))
            ? DyeColor.MAGENTA
            : DyeColor.WHITE;
        player.setItemInHand(InteractionHand.MAIN_HAND, stack);
        BlockHitResult hit = new BlockHitResult(
            Vec3.atCenterOf(helper.absolutePos(support)),
            Direction.UP,
            helper.absolutePos(support),
            false
        );
        InteractionResult placement = stack.useOn(new UseOnContext(
            helper.getLevel(),
            player,
            InteractionHand.MAIN_HAND,
            stack,
            hit
        ));
        check(placement.consumesAction(), material.key() + " item did not place its entity");
        UniversalPlasticEntity entity = helper.getLevel().getEntitiesOfClass(
            UniversalPlasticEntity.class,
            new AABB(helper.absolutePos(support.above())).inflate(0.2D),
            candidate -> candidate.getType() == material.entityType()
        ).stream().findFirst().orElseThrow(() ->
            helper.assertionException("placed " + material.key() + " entity was not found")
        );
        entity.setNoGravity(true);

        check(
            entity.getOrientation().equals(PlasticEntityOrientation.forPlacement(Direction.UP, player)),
            "universal plastic did not use the common floor placement orientation"
        );
        check(close(entity.getBbWidth(), 1.0D), "entity width is not 16 px");
        check(close(entity.getBbHeight(), 1.0D), "entity broad-phase height is not one full block");
        AABB collision = entity.plasticraft$getCollisionBox().bounds();
        check(close(collision.getXsize(), 1.0D), "entity collision width drifted from the model");
        check(close(collision.getYsize(), 1.0D), "entity collision height drifted from the model");
        check(close(collision.getZsize(), 1.0D), "entity collision length drifted from the model");
        check(sameBounds(entity.getBoundingBox(), collision), "entity broad-phase box did not follow its geometry");
        check(
            entity.getDisplayState().getValue(DyeableMaterial.COLOR) == expectedDisplayColor,
            "placed entity display state did not follow the material colour capability"
        );
        check(PlasticMeltColor.get(entity.getDropStack()) == DyeColor.MAGENTA, "placed entity drop lost its colour");

        var menuBefore = player.containerMenu;
        player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
        check(entity.interact(player, InteractionHand.MAIN_HAND) == InteractionResult.PASS, "entity consumed normal use");
        check(player.containerMenu == menuBefore, "functionless universal product opened a menu");

        check(!AccelerateManager.canBeAccelerated(entity), "unmagnetized universal product entered acceleration");
        player.setItemInHand(InteractionHand.MAIN_HAND, ModItems.MAGNET.asStack());
        entity.interact(player, InteractionHand.MAIN_HAND, Vec3.ZERO);
        check(!entity.isMagnetized(), material.key() + " 未潜行时被磁化");
        player.setShiftKeyDown(true);
        check(entity.interact(player, InteractionHand.MAIN_HAND, Vec3.ZERO).consumesAction(), material.key() + " 未响应生存模式手持磁铁");
        check(entity.getDisplayState().getValue(AbstractPlasticEntityBlock.MAGNETIZED), material.key() + " 磁化后未切换外观");
        check(AccelerateManager.canBeAccelerated(entity), "magnetized universal product was rejected by acceleration");
        check(PlasticItemData.isMagnetized(entity.getDropStack()), "magnetized state was absent from the drop");

        CompoundTag saved = PlasticraftTestData.save(entity);
        UniversalPlasticEntity loaded = material.entityType().create(helper.getLevel(), EntitySpawnReason.TRIGGERED);
        check(loaded != null, material.key() + " entity could not be created for reload");
        PlasticraftTestData.read(loaded.registryAccess(), saved, loaded::load);
        check(
            loaded.getDisplayState().getValue(DyeableMaterial.COLOR) == expectedDisplayColor,
            "saved entity display state did not preserve the material colour capability"
        );
        check(PlasticMeltColor.get(loaded.getDropStack()) == DyeColor.MAGENTA, "saved entity drop lost its colour");
        check(PlasticItemData.getMaterial(loaded.getDropStack()).equals(material.key()),
            material.key() + " reload lost the saved material identity");

        check(loaded.isMagnetized(), material.key() + " 重载后丢失磁性");
        player.setItemInHand(InteractionHand.OFF_HAND, ModItems.MULTITOOL_ITEM.asStack());
        MultitoolItem.setMode(player, InteractionHand.OFF_HAND, MultitoolMode.SHEARS);
        loaded.interact(player, InteractionHand.OFF_HAND);
        check(loaded.isMagnetized(), material.key() + " 被剪刀模式的多用途工具消磁");
        MultitoolItem.setMode(player, InteractionHand.OFF_HAND, MultitoolMode.MAGNET);
        check(loaded.interact(player, InteractionHand.OFF_HAND, Vec3.ZERO).consumesAction(), material.key() + " 未响应副手磁铁模式");
        check(!loaded.isMagnetized() && !PlasticItemData.isMagnetized(loaded.getDropStack()), material.key() + " 消磁后仍有磁性");

        player.setItemInHand(InteractionHand.MAIN_HAND, PlasticraftItems.RESIN_ANVIL_HAMMER.asStack());
        check(entity.interact(player, InteractionHand.MAIN_HAND).consumesAction(), "hammer did not recover the product");
        ItemStack recovered = findInventoryStack(player, material.productBlock().asItem());
        check(!recovered.isEmpty(), "hammer recovery did not return the product item");
        check(PlasticMeltColor.get(recovered) == DyeColor.MAGENTA, "hammer recovery lost the colour");
        check(PlasticItemData.isMagnetized(recovered), "hammer recovery lost magnetization");
    }

    @GameTest(timeoutTicks = 20)
    @EmptyTemplate(value = "7x7x7", floor = true)
    @TestHolder(description = "通用塑料不能放进下方栅栏伸出的碰撞区域")
    static void itemPlacementChecksOverhangingFence(ExtendedGameTestHelper helper) {
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        ItemStack stack = PlasticraftBlocks.UNIVERSAL_PLASTIC.asStack();
        player.setItemInHand(InteractionHand.MAIN_HAND, stack);
        BlockPos support = new BlockPos(3, 2, 3);
        helper.setBlock(support, Blocks.OAK_FENCE);
        BlockPos absolute = helper.absolutePos(support);
        BlockHitResult hit = new BlockHitResult(Vec3.atCenterOf(absolute).add(0, 0.5, 0), Direction.UP, absolute, false);
        InteractionResult result = stack.useOn(new UseOnContext(helper.getLevel(), player, InteractionHand.MAIN_HAND, stack, hit));
        check(!result.consumesAction() && stack.getCount() == 1, "栅栏上方放置发生碰撞却消耗了塑料");
        helper.succeed();
    }

    @GameTest(timeoutTicks = 20)
    @EmptyTemplate("9x9x9")
    @TestHolder(description = "塑料制品存取后保留固定朝向，解除固定后重新按点击面放置")
    static void itemPlacementUsesEveryClickedFace(ExtendedGameTestHelper helper) {
        BlockPos clicked = new BlockPos(4, 4, 4);
        helper.setBlock(clicked, Blocks.STONE);
        BlockPos absoluteClicked = helper.absolutePos(clicked);
        for (Direction face : Direction.values()) {
            Player player = helper.makeMockPlayer(GameType.SURVIVAL);
            player.setYRot(0.0F);
            ItemStack stack = PlasticraftBlocks.UNIVERSAL_PLASTIC.asStack();
            player.setItemInHand(InteractionHand.MAIN_HAND, stack);
            BlockHitResult hit = new BlockHitResult(
                Vec3.atCenterOf(absoluteClicked),
                face,
                absoluteClicked,
                false
            );

            InteractionResult result = stack.useOn(new UseOnContext(
                helper.getLevel(),
                player,
                InteractionHand.MAIN_HAND,
                stack,
                hit
            ));
            check(result.consumesAction(), "universal plastic placement failed on " + face);

            PlasticEntityOrientation expected = PlasticEntityOrientation.forPlacement(face, player);
            BlockPos occupied = absoluteClicked.relative(face);
            UniversalPlasticEntity placed = helper.getLevel().getEntitiesOfClass(
                UniversalPlasticEntity.class,
                new AABB(occupied).inflate(0.1D)
            ).stream().findFirst().orElseThrow(() ->
                helper.assertionException("universal plastic entity was not created on " + face)
            );
            AABB exactCollision = placed.plasticraft$getCollisionBox().bounds();
            check(placed.getOrientation().equals(expected), "universal plastic ignored clicked face " + face);
            check(
                close(attachmentContact(exactCollision, face), clickedFaceCoordinate(absoluteClicked, face)),
                "universal plastic bottom did not touch clicked face " + face
            );
            check(
                contains(placed.getBoundingBox(), exactCollision),
                "rotated collision escaped the broad-phase box on " + face
            );
            placed.discard();
            player.discard();
        }
        checkLockedPlacement(helper, absoluteClicked);
        helper.succeed();
    }

    private static void checkLockedPlacement(ExtendedGameTestHelper helper, BlockPos clicked) {
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        var ops = helper.getLevel().registryAccess().createSerializationContext(NbtOps.INSTANCE);
        var stacks = List.of(PlasticraftBlocks.UNIVERSAL_PLASTIC.asStack(), PlasticraftBlocks.RESIN_ANVIL.asStack(),
            PlasticraftBlocks.HARDEND_RESIN_ANVIL.asStack(), PlasticraftBlocks.HARDEND_RESIN_CAULDRON.asStack(),
            MoldedPlasticDemoItemStacks.product(PlasticMaterial.CLEAR, MoldingProductTypes.SEAT_ID).orElseThrow());
        var component = PlasticraftDataComponents.PLACEMENT_ORIENTATION.get();
        for (ItemStack product : stacks) {
            Item item = product.getItem();
            for (Direction attachment : Direction.values()) {
                for (int turn = 0; turn < 4; turn++) {
                    var expected = new PlasticEntityOrientation(attachment, turn);
                    String sample = product.getHoverName().getString() + " " + attachment + " " + turn;
                    Direction hitFace = (turn & 1) == 0 ? attachment.getOpposite() : expected.orthogonalAxis();
                    var hand = (turn & 1) == 0 ? InteractionHand.MAIN_HAND : InteractionHand.OFF_HAND;
                    var stack = product.copyWithCount(2);
                    player.setItemInHand(hand, stack);
                    byte slot = (byte) player.getInventory().getSelectedSlot();
                    new LockPlasticPlacementPacket(hand, slot, item, (byte) -1).handleOnServer(player);
                    check(!stack.has(component), sample + " 接受了无效朝向");
                    new LockPlasticPlacementPacket(hand, slot, item, expected.pack()).handleOnServer(player);
                    var savedStack = ItemStack.CODEC.parse(ops, ItemStack.CODEC.encodeStart(ops, stack).getOrThrow()).getOrThrow();
                    player.setItemInHand(hand, savedStack);
                    Vec3 normal = new Vec3(hitFace.getStepX(), hitFace.getStepY(), hitFace.getStepZ());
                    var hit = new BlockHitResult(Vec3.atCenterOf(clicked).add(normal.scale(0.5)), hitFace, clicked, false);
                    var result = savedStack.useOn(new UseOnContext(helper.getLevel(), player, hand, savedStack, hit));
                    check(result.consumesAction() && savedStack.getCount() == 1, sample + " 锁定后未能从其他面放置");
                    var placed = helper.getLevel().getEntitiesOfClass(
                        AbstractPlasticEntity.class, new AABB(clicked.relative(hitFace))
                    ).stream().findFirst().orElseThrow(() -> helper.assertionException(sample + " 放置后找不到实体"));
                    check(expected.equals(placed.getOrientation()), sample + " 放置姿态与锁定值不同");
                    check(expected.equals(savedStack.get(component)), sample + " 放置后剩余物品失去锁定");
                    check(expected.equals(placed.getDropStack().get(component)), sample + " 回收物品失去锁定");
                    var bounds = placed.plasticraft$getCollisionBox().bounds();
                    check(close(attachmentContact(bounds, hitFace), clickedFaceCoordinate(clicked, hitFace)),
                        sample + " 锁定姿态没有贴合点击面");
                    placed.discard();

                    var locked = savedStack.copy();
                    new LockPlasticPlacementPacket(hand, slot, item, (byte) -1).handleOnServer(player);
                    check(expected.equals(savedStack.get(component)), sample + " 无效朝向解除了固定");
                    if (hand == InteractionHand.MAIN_HAND) {
                        LockPlasticPlacementPacket.unlock(hand, (byte) (slot + 1), item).handleOnServer(player);
                        check(expected.equals(savedStack.get(component)), sample + " 物品栏位置不匹配时解除了固定");
                    }
                    LockPlasticPlacementPacket.unlock(hand, slot, item).handleOnServer(player);
                    var unlocked = ((AbstractPlasticEntityItem<?>) item).placementOrientation(savedStack, hit, player);
                    check(!savedStack.has(component) && unlocked.attachmentFace() == hitFace,
                        sample + " 解除固定后没有按点击面放置");
                    new LockPlasticPlacementPacket(hand, slot, item, expected.pack()).handleOnServer(player);
                    check(ItemStack.matches(savedStack, locked), sample + " 解除并重新固定朝向改变了物品数量或其他组件");
                }
            }
        }
        player.discard();
    }

    @GameTest(timeoutTicks = 20)
    @EmptyTemplate("9x6x7")
    @TestHolder(description = "Hammer rotation to west matches directly placed universal plastic collision")
    static void hammerRotationMatchesDirectWestCollision(ExtendedGameTestHelper helper) {
        BlockState state = PlasticraftBlocks.UNIVERSAL_PLASTIC.get().defaultBlockState();
        ItemStack drop = PlasticraftBlocks.UNIVERSAL_PLASTIC.asStack();
        UniversalPlasticEntity rotated = createUniversal(
            helper,
            helper.absoluteVec(new Vec3(2.5D, 1.0D, 3.5D)),
            state,
            drop,
            PlasticEntityOrientation.DEFAULT
        );
        rotated.setNoGravity(true);
        AABB uprightCollision = rotated.plasticraft$getCollisionBox().bounds();
        PlasticEntityOrientation west = new PlasticEntityOrientation(Direction.WEST, 0);
        UniversalPlasticEntity directlyPlaced = createUniversal(
            helper,
            helper.absoluteVec(new Vec3(6.5D, 1.0D, 3.5D)),
            state,
            drop,
            west
        );
        directlyPlaced.setNoGravity(true);

        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        player.setPos(helper.absoluteVec(new Vec3(4.5D, 3.0D, 1.5D)));
        player.setItemInHand(InteractionHand.MAIN_HAND, PlasticraftItems.RESIN_ANVIL_HAMMER.asStack());
        check(
            rotated.plasticraft$rotateWithHammer(player, InteractionHand.MAIN_HAND, west),
            "hammer rotation to west was rejected"
        );
        check(rotated.getOrientation().equals(west), "hammer rotation did not apply the west orientation");

        AABB rotatedCollision = rotated.plasticraft$getCollisionBox().bounds();
        AABB directCollision = directlyPlaced.plasticraft$getCollisionBox().bounds()
            .move(rotated.position().subtract(directlyPlaced.position()));
        check(sameBounds(rotatedCollision, directCollision), "hammer rotation changed the precise collision bounds");
        check(close(rotatedCollision.getXsize(), 1.0D), "west collision is not 16 px wide");
        check(close(rotatedCollision.getYsize(), 1.0D), "west collision is not 16 px tall");
        check(
            close(rotatedCollision.getCenter().y, uprightCollision.getCenter().y),
            "hammer rotation moved the universal plastic collision center"
        );
        player.discard();
        helper.succeed();
    }

    @GameTest(timeoutTicks = 20)
    @EmptyTemplate(value = "7x5x7", floor = true)
    @TestHolder(description = "Full-sized universal plastic rotates around its bounds centre without shifting")
    static void centeredHammerRotationUsesActualBounds(ExtendedGameTestHelper helper) {
        UniversalPlasticEntity entity = createUniversal(
            helper,
            helper.absoluteVec(new Vec3(3.5D, 2.0D, 3.5D)),
            PlasticraftBlocks.UNIVERSAL_PLASTIC.get().defaultBlockState(),
            PlasticraftBlocks.UNIVERSAL_PLASTIC.asStack(),
            new PlasticEntityOrientation(Direction.DOWN, 0)
        );
        entity.setNoGravity(true);
        double floorTop = helper.absolutePos(new BlockPos(3, 2, 3)).getY();
        entity.setPos(entity.position().add(
            0.0D,
            floorTop - entity.plasticraft$getCollisionBox().bounds().minY,
            0.0D
        ));

        PlasticEntityGeometry geometry = entity.plasticraft$getGeometry();
        AABB localBounds = geometry.localBounds();
        Vec3 localCenter = localBounds.getCenter();
        check(geometry.rotationPivot().equals(localCenter), "default geometry pivot is not the actual bounds center");

        AABB upsideDown = entity.plasticraft$getCollisionBox().bounds();
        AABB upright = geometry.collisionBoxAt(entity.position(), PlasticEntityOrientation.DEFAULT).bounds();
        check(sameBounds(upsideDown, upright), "up/down rotation moved the full-cube collision");
        check(
            entity.plasticraft$getRotationCenter().equals(upsideDown.getCenter()),
            "universal plastic world rotation center differs from its collision center"
        );
        check(entity.canHammerRotateTo(PlasticEntityOrientation.DEFAULT), "centered up/down rotation was rejected");

        PlasticEntityOrientation west = new PlasticEntityOrientation(Direction.WEST, 0);
        AABB westBounds = geometry.collisionBoxAt(entity.position(), west).bounds();
        check(sameBounds(westBounds, upright), "side rotation moved the full-cube collision");
        check(entity.canHammerRotateTo(west), "clear full-cube side rotation was rejected");

        entity.discard();
        helper.succeed();
    }

    @GameTest(timeoutTicks = 35)
    @EmptyTemplate(value = "7x8x7", floor = true)
    @TestHolder(description = "A falling anvil settles on a full-sized plastic entity")
    static void fallingAnvilBreaksOnFourteenPixelPlastic(ExtendedGameTestHelper helper) {
        UniversalPlasticEntity support = createUniversal(
            helper,
            helper.absoluteVec(new Vec3(3.5D, 2.0D, 3.5D)),
            PlasticraftBlocks.UNIVERSAL_PLASTIC.get().defaultBlockState(),
            PlasticraftBlocks.UNIVERSAL_PLASTIC.asStack()
        );
        support.setNoGravity(true);
        BlockPos sourcePos = new BlockPos(3, 5, 3);
        helper.setBlock(sourcePos, Blocks.ANVIL);
        FallingBlockEntity falling = FallingBlockEntity.fall(
            helper.getLevel(),
            helper.absolutePos(sourcePos),
            Blocks.ANVIL.defaultBlockState()
        );
        falling.setDeltaMovement(0.0D, -0.4D, 0.0D);

        helper.runAfterDelay(20, () -> {
            check(!falling.isAlive(), "falling anvil remained an entity after hitting full-sized plastic");
            check(
                helper.getBlockState(new BlockPos(3, 3, 3)).is(Blocks.ANVIL),
                "falling anvil did not settle on full-sized plastic"
            );
            int drops = helper.getLevel().getEntitiesOfClass(
                ItemEntity.class,
                support.getBoundingBox().inflate(3.0D),
                item -> item.getItem().is(Items.ANVIL)
            ).stream().mapToInt(item -> item.getItem().getCount()).sum();
            check(drops == 0, "full-sized plastic collision produced " + drops + " anvil drops");
            helper.succeed();
        });
    }

    @GameTest(timeoutTicks = 35)
    @EmptyTemplate(value = "11x7x7", floor = true)
    @TestHolder(description = "普通铁砧和树脂砧放在标准塑料上保持承托，移走塑料后开始下落")
    static void placedAnvilWaitsForFourteenPixelPlasticToLeave(ExtendedGameTestHelper helper) {
        UniversalPlasticEntity support = createUniversal(
            helper,
            helper.absoluteVec(new Vec3(3.5D, 2.0D, 3.5D)),
            PlasticraftBlocks.UNIVERSAL_PLASTIC.get().defaultBlockState(),
            PlasticraftBlocks.UNIVERSAL_PLASTIC.asStack()
        );
        support.setNoGravity(true);
        BlockPos placedPos = new BlockPos(3, 3, 3);
        helper.setBlock(placedPos, Blocks.ANVIL);

        UniversalPlasticEntity resinSupport = createUniversal(
            helper,
            helper.absoluteVec(new Vec3(7.5D, 2.0D, 3.5D)),
            PlasticraftBlocks.UNIVERSAL_PLASTIC.getDefaultState(),
            PlasticraftBlocks.UNIVERSAL_PLASTIC.asStack()
        );
        resinSupport.setNoGravity(true);
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        player.setShiftKeyDown(true);
        ItemStack resinStack = PlasticraftBlocks.RESIN_ANVIL.asStack();
        player.setItemInHand(InteractionHand.MAIN_HAND, resinStack);
        AABB supportBounds = resinSupport.plasticraft$getCollisionBox().bounds();
        Vec3 topFace = new Vec3(supportBounds.getCenter().x, supportBounds.maxY, supportBounds.getCenter().z);
        InteractionResult placement = resinSupport.interactAt(
            player, topFace.subtract(resinSupport.position()), InteractionHand.MAIN_HAND
        );
        check(placement.consumesAction() && resinStack.isEmpty(),
            "placing a resin anvil on the solid plastic top face failed or did not consume one item");
        ResinAnvilEntity resinAnvil = helper.getLevel().getEntitiesOfClass(
            ResinAnvilEntity.class, new AABB(resinSupport.blockPosition().above()).inflate(0.1D)
        ).stream().findFirst().orElseThrow(() ->
            helper.assertionException("top-face placement did not create a resin anvil entity")
        );

        helper.startSequence()
            .thenIdle(8)
            .thenExecute(() -> {
                check(resinAnvil.isAlive()
                        && Math.abs(resinAnvil.plasticraft$getCollisionBox().bounds().minY - supportBounds.maxY) < 0.01D,
                    "placed resin anvil did not remain supported by the solid plastic top face");
                check(helper.getBlockState(placedPos).is(Blocks.ANVIL), "placed anvil fell through the occupied cell");
                check(
                    helper.getLevel().getEntitiesOfClass(
                        FallingBlockEntity.class,
                        new AABB(helper.absolutePos(placedPos)).inflate(2.0D),
                        entity -> entity.getBlockState().is(Blocks.ANVIL)
                    ).isEmpty(),
                    "placed anvil became a falling entity while plastic still occupied the cell below"
                );
            })
            .thenExecute(() -> {
                support.discard();
                resinSupport.discard();
            })
            .thenIdle(4)
            .thenExecute(() -> {
                check(resinAnvil.isAlive()
                        && resinAnvil.plasticraft$getCollisionBox().bounds().minY < supportBounds.maxY - 0.1D,
                    "placed resin anvil did not start falling after its plastic support was removed");
                check(helper.getBlockState(placedPos).isAir(), "placed anvil remained fixed after the cell became empty");
                check(
                    !helper.getLevel().getEntitiesOfClass(
                        FallingBlockEntity.class,
                        new AABB(helper.absolutePos(placedPos)).inflate(2.0D),
                        entity -> entity.getBlockState().is(Blocks.ANVIL)
                    ).isEmpty(),
                    "placed anvil did not begin falling after the plastic entity left"
                );
            })
            .thenSucceed();
    }

    @GameTest(timeoutTicks = 20)
    @EmptyTemplate(value = "7x8x7", floor = true)
    @TestHolder(description = "A player remains supported by an upside-down universal plastic bonded top-to-top")
    static void upsideDownBondedPlasticSupportsPlayer(ExtendedGameTestHelper helper) {
        BlockState state = PlasticraftBlocks.UNIVERSAL_PLASTIC.get().defaultBlockState();
        ItemStack drop = PlasticraftBlocks.UNIVERSAL_PLASTIC.asStack();
        Vec3 lowerPosition = helper.absoluteVec(new Vec3(3.5D, 1.0D, 3.5D));
        UniversalPlasticEntity lower = createUniversal(
            helper,
            lowerPosition,
            state,
            drop,
            PlasticEntityOrientation.DEFAULT
        );
        lower.setNoGravity(true);
        UniversalPlasticEntity upper = createUniversal(
            helper,
            lowerPosition.add(0.0D, 1.0D, 0.0D),
            state,
            drop,
            new PlasticEntityOrientation(Direction.DOWN, 0)
        );
        AABB lowerCollision = lower.plasticraft$getCollisionBox().bounds();
        AABB upperCollision = upper.plasticraft$getCollisionBox().bounds();
        upper.setPos(upper.position().add(0.0D, lowerCollision.maxY - upperCollision.minY, 0.0D));
        upperCollision = upper.plasticraft$getCollisionBox().bounds();

        check(
            EntityBondManager.connect(
                helper.getLevel(),
                upper,
                Direction.DOWN,
                lower,
                Direction.UP,
                true
            ),
            "universal plastic top faces could not be bonded"
        );
        check(
            contains(upper.getBoundingBox(), upperCollision),
            "upside-down collision escaped the entity broad-phase box"
        );

        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        player.setPos(upper.getX(), upperCollision.maxY, upper.getZ());
        double standingY = player.getY();
        player.move(MoverType.SELF, new Vec3(0.0D, -0.08D, 0.0D));
        check(close(player.getY(), standingY), "player fell through the upside-down universal plastic");
        check(player.verticalCollisionBelow, "upside-down universal plastic did not report lower collision");
        player.discard();
        helper.succeed();
    }

    @GameTest(timeoutTicks = 20)
    @EmptyTemplate(value = "9x6x7", floor = true)
    @TestHolder(description = "Stepping onto a raised member does not push the bonded plastic component")
    static void steppingOntoRaisedBondedPlasticDoesNotPushIt(ExtendedGameTestHelper helper) {
        BlockState state = PlasticraftBlocks.UNIVERSAL_PLASTIC.get().defaultBlockState();
        ItemStack drop = PlasticraftBlocks.UNIVERSAL_PLASTIC.asStack();
        UniversalPlasticEntity lower = createUniversal(
            helper,
            helper.absoluteVec(new Vec3(3.5D, 2.0D, 3.5D)),
            state,
            drop
        );
        UniversalPlasticEntity raised = createUniversal(
            helper,
            helper.absoluteVec(new Vec3(4.5D, 2.125D, 3.5D)),
            state,
            drop
        );
        lower.setNoGravity(true);
        raised.setNoGravity(true);
        check(
            EntityBondManager.connect(
                helper.getLevel(),
                lower,
                Direction.EAST,
                raised,
                Direction.WEST,
                true
            ),
            "raised universal plastic could not be bonded"
        );

        GameTestPlayer player = helper.makeTickingMockServerPlayerInLevel(GameType.SURVIVAL);
        AABB lowerBounds = lower.plasticraft$getCollisionBox().bounds();
        AABB raisedBounds = raised.plasticraft$getCollisionBox().bounds();
        player.snapTo(
            lowerBounds.maxX - player.getBbWidth() * 0.5D - 0.05D,
            lowerBounds.maxY,
            lowerBounds.getCenter().z
        );
        player.setOnGround(true);
        Vec3 lowerStart = lower.position();
        Vec3 raisedStart = raised.position();
        Vec3 playerStart = player.position();

        player.move(MoverType.SELF, new Vec3(0.55D, -0.08D, 0.0D));

        check(close(lower.position().distanceToSqr(lowerStart), 0.0D), "lower bonded plastic was pushed");
        check(close(raised.position().distanceToSqr(raisedStart), 0.0D), "raised bonded plastic was pushed");
        check(player.getX() > playerStart.x + 0.35D, "raised plastic blocked the player's step");
        check(player.getY() >= raisedBounds.maxY - EPSILON, "player did not step onto the raised plastic");
        player.discard();
        helper.succeed();
    }

    @GameTest(timeoutTicks = 30)
    @EmptyTemplate(value = "9x6x7", floor = true)
    @TestHolder(description = "A player walks smoothly across a one-pixel raised bonded universal plastic member")
    static void walkingAcrossOnePixelRaisedBondedPlasticIsSmooth(ExtendedGameTestHelper helper) {
        BlockState state = PlasticraftBlocks.UNIVERSAL_PLASTIC.get().defaultBlockState();
        ItemStack drop = PlasticraftBlocks.UNIVERSAL_PLASTIC.asStack();
        UniversalPlasticEntity lower = createUniversal(
            helper,
            helper.absoluteVec(new Vec3(3.5D, 2.0D, 3.5D)),
            state,
            drop
        );
        UniversalPlasticEntity raised = createUniversal(
            helper,
            helper.absoluteVec(new Vec3(4.5D, 2.0D + 1.0D / 16.0D, 3.5D)),
            state,
            drop
        );
        lower.setNoGravity(true);
        raised.setNoGravity(true);
        check(
            EntityBondManager.connect(
                helper.getLevel(),
                lower,
                Direction.EAST,
                raised,
                Direction.WEST,
                true
            ),
            "one-pixel raised universal plastic could not be bonded"
        );

        GameTestPlayer player = helper.makeTickingMockServerPlayerInLevel(GameType.SURVIVAL);
        AABB lowerBounds = lower.plasticraft$getCollisionBox().bounds();
        AABB raisedBounds = raised.plasticraft$getCollisionBox().bounds();
        player.snapTo(
            lowerBounds.maxX - player.getBbWidth() * 0.5D - 0.05D,
            lowerBounds.maxY,
            lowerBounds.getCenter().z
        );
        player.setOnGround(true);
        Vec3 lowerStart = lower.position();
        Vec3 raisedStart = raised.position();
        double[] previousX = {player.getX()};

        helper.startSequence()
            .thenExecuteFor(8, () -> {
                player.move(MoverType.SELF, new Vec3(0.12D, -0.08D, 0.0D));
                check(
                    player.getX() > previousX[0] + 0.10D,
                    "one-pixel raised plastic interrupted the player's forward step"
                );
                check(
                    player.getY() >= raisedBounds.maxY - EPSILON,
                    "one-pixel raised plastic dropped the player below its top"
                );
                check(
                    close(lower.position().distanceToSqr(lowerStart), 0.0D),
                    "lower bonded plastic was pushed while the player stepped"
                );
                check(
                    close(raised.position().distanceToSqr(raisedStart), 0.0D),
                    "raised bonded plastic was pushed while the player stepped"
                );
                previousX[0] = player.getX();
            })
            .thenSucceed();
    }

    @GameTest(timeoutTicks = 20)
    @EmptyTemplate(value = "9x6x7", floor = true)
    @TestHolder(description = "A player steps directly onto a nine-pixel raised bonded universal plastic member")
    static void bondedUniversalPlasticStepsUpNinePixels(ExtendedGameTestHelper helper) {
        BlockState state = PlasticraftBlocks.UNIVERSAL_PLASTIC.get().defaultBlockState();
        ItemStack drop = PlasticraftBlocks.UNIVERSAL_PLASTIC.asStack();
        UniversalPlasticEntity lower = createUniversal(
            helper,
            helper.absoluteVec(new Vec3(3.5D, 2.0D, 3.5D)),
            state,
            drop
        );
        UniversalPlasticEntity raised = createUniversal(
            helper,
            helper.absoluteVec(new Vec3(4.5D, 2.0D + 9.0D / 16.0D, 3.5D)),
            state,
            drop
        );
        lower.setNoGravity(true);
        raised.setNoGravity(true);
        check(
            EntityBondManager.connect(
                helper.getLevel(),
                lower,
                Direction.EAST,
                raised,
                Direction.WEST,
                true
            ),
            "nine-pixel raised universal plastic could not be bonded"
        );

        GameTestPlayer player = helper.makeTickingMockServerPlayerInLevel(GameType.SURVIVAL);
        AABB lowerBounds = lower.plasticraft$getCollisionBox().bounds();
        AABB raisedBounds = raised.plasticraft$getCollisionBox().bounds();
        player.snapTo(
            lowerBounds.maxX - player.getBbWidth() * 0.5D - 0.05D,
            lowerBounds.maxY,
            lowerBounds.getCenter().z
        );
        player.setOnGround(true);
        Vec3 lowerStart = lower.position();
        Vec3 raisedStart = raised.position();
        Vec3 playerStart = player.position();

        player.move(MoverType.SELF, new Vec3(0.55D, -0.08D, 0.0D));

        check(player.getX() > playerStart.x + 0.35D, "nine-pixel raised plastic blocked the player's step");
        check(player.getY() >= raisedBounds.maxY - EPSILON, "player did not step onto nine-pixel raised plastic");
        check(close(lower.position().distanceToSqr(lowerStart), 0.0D), "lower bonded plastic was pushed");
        check(close(raised.position().distanceToSqr(raisedStart), 0.0D), "raised bonded plastic was pushed");
        player.discard();
        helper.succeed();
    }

    @GameTest(timeoutTicks = 20)
    @EmptyTemplate(value = "9x6x7", floor = true)
    @TestHolder(description = "A supported player pushes an unbonded low universal plastic member instead of stepping onto it")
    static void unbondedRaisedUniversalPlasticIsPushedBeforeStepping(ExtendedGameTestHelper helper) {
        BlockState state = PlasticraftBlocks.UNIVERSAL_PLASTIC.get().defaultBlockState();
        ItemStack drop = PlasticraftBlocks.UNIVERSAL_PLASTIC.asStack();
        UniversalPlasticEntity target = createUniversal(
            helper,
            helper.absoluteVec(new Vec3(3.5D, 2.0D + 2.0D / 16.0D, 3.5D)),
            state,
            drop
        );
        UniversalPlasticEntity support = createUniversal(
            helper,
            helper.absoluteVec(new Vec3(4.5D, 2.0D, 3.5D)),
            state,
            drop
        );
        target.setNoGravity(true);
        support.setNoGravity(true);

        GameTestPlayer player = helper.makeTickingMockServerPlayerInLevel(GameType.SURVIVAL);
        AABB supportBounds = support.plasticraft$getCollisionBox().bounds();
        player.snapTo(
            supportBounds.minX + player.getBbWidth() * 0.5D,
            supportBounds.maxY,
            supportBounds.getCenter().z
        );
        player.setOnGround(true);
        Vec3 targetStart = target.position();
        double standingY = player.getY();

        player.move(MoverType.SELF, new Vec3(-0.30D, -0.08D, 0.0D));

        check(target.getX() < targetStart.x - 0.20D, "unbonded raised plastic was not pushed");
        check(Math.abs(player.getY() - standingY) < EPSILON, "player stepped onto a pushable raised plastic member");
        player.discard();
        helper.succeed();
    }

    @GameTest(timeoutTicks = 20)
    @EmptyTemplate(value = "9x5x7", floor = true)
    @TestHolder(description = "A side-pushed full-size plastic reaches an observer and triggers its vanilla pulse")
    static void sidePushedPlasticSnapsToAndTriggersObserver(ExtendedGameTestHelper helper) {
        BlockPos observerPos = new BlockPos(5, 2, 3);
        helper.setBlock(
            observerPos,
            Blocks.OBSERVER.defaultBlockState().setValue(ObserverBlock.FACING, Direction.WEST)
        );
        double initialGap = 0.25D;
        UniversalPlasticEntity target = createUniversal(
            helper,
            helper.absoluteVec(new Vec3(4.5D - initialGap, 2.0D, 3.5D)),
            PlasticraftBlocks.UNIVERSAL_PLASTIC.get().defaultBlockState(),
            PlasticraftBlocks.UNIVERSAL_PLASTIC.asStack()
        );
        target.setNoGravity(true);
        GameTestPlayer player = helper.makeTickingMockServerPlayerInLevel(GameType.SURVIVAL);
        AABB targetBounds = target.plasticraft$getCollisionBox().bounds();
        player.snapTo(
            targetBounds.minX - player.getBbWidth() * 0.5D,
            targetBounds.minY,
            targetBounds.getCenter().z
        );
        BlockPos absoluteObserverPos = helper.absolutePos(observerPos);
        double targetStartX = target.getX();

        helper.startSequence()
            .thenIdle(5)
            .thenExecute(() -> {
                check(!helper.getBlockState(observerPos).getValue(ObserverBlock.POWERED),
                    "observer did not settle before the plastic push");
                check(!helper.getLevel().getBlockTicks().hasScheduledTick(absoluteObserverPos, Blocks.OBSERVER),
                    "observer retained an unrelated scheduled pulse before the plastic push");
                player.setOnGround(true);
                player.move(MoverType.SELF, new Vec3(0.12D, -0.08D, 0.0D));
                double advance = target.getX() - targetStartX;
                check(advance > 0.10D && advance < initialGap - 0.02D,
                    "plastic did not complete the first side-push step: " + advance);
            })
            .thenIdle(1)
            .thenExecute(() -> {
                player.setOnGround(true);
                player.move(MoverType.SELF, new Vec3(0.12D, -0.08D, 0.0D));
                AABB movedBounds = target.plasticraft$getCollisionBox().bounds();
                double remainingGap = absoluteObserverPos.getX() - movedBounds.maxX;
                check(target.getX() - targetStartX > 0.20D,
                    "plastic did not reach the nearby observer during the side push");
                check(remainingGap >= -EPSILON && remainingGap <= 1.0E-5D,
                    "plastic left a visible gap before the observer: " + remainingGap);
                check(helper.getLevel().getBlockTicks().hasScheduledTick(absoluteObserverPos, Blocks.OBSERVER),
                    "plastic contact did not schedule the observer pulse");
            })
            .thenIdle(2)
            .thenExecute(() -> check(
                helper.getBlockState(observerPos).getValue(ObserverBlock.POWERED),
                "observer did not power after detecting the plastic contact"
            ))
            .thenExecute(() -> {
                target.discard();
                player.discard();
            })
            .thenSucceed();
    }

    @GameTest(timeoutTicks = 40)
    @EmptyTemplate(value = "9x5x7", floor = true)
    @TestHolder(description = "Reloading a plastic that already touches an observer does not retrigger its pulse")
    static void reloadedPlasticContactDoesNotRetriggerObserver(ExtendedGameTestHelper helper) {
        BlockPos observerPos = new BlockPos(5, 2, 3);
        helper.setBlock(
            observerPos,
            Blocks.OBSERVER.defaultBlockState().setValue(ObserverBlock.FACING, Direction.WEST)
        );
        BlockPos absoluteObserverPos = helper.absolutePos(observerPos);
        UniversalPlasticEntity[] plastic = new UniversalPlasticEntity[1];

        helper.startSequence()
            .thenIdle(5)
            .thenExecute(() -> {
                check(!helper.getBlockState(observerPos).getValue(ObserverBlock.POWERED),
                    "observer did not settle before the plastic spawn");
                check(!helper.getLevel().getBlockTicks().hasScheduledTick(absoluteObserverPos, Blocks.OBSERVER),
                    "observer retained an unrelated scheduled pulse before the plastic spawn");
                plastic[0] = createUniversal(
                    helper,
                    helper.absoluteVec(new Vec3(4.5D, 2.0D, 3.5D)),
                    PlasticraftBlocks.UNIVERSAL_PLASTIC.get().defaultBlockState(),
                    PlasticraftBlocks.UNIVERSAL_PLASTIC.asStack()
                );
                plastic[0].setNoGravity(true);
            })
            .thenIdle(3)
            .thenExecute(() -> check(
                helper.getBlockState(observerPos).getValue(ObserverBlock.POWERED),
                "fresh plastic contact did not power the observer"
            ))
            .thenIdle(2)
            .thenExecute(() -> {
                check(!helper.getBlockState(observerPos).getValue(ObserverBlock.POWERED),
                    "observer did not finish its fresh-contact pulse before reload");
                check(!helper.getLevel().getBlockTicks().hasScheduledTick(absoluteObserverPos, Blocks.OBSERVER),
                    "observer retained a scheduled pulse before reload");
                UniversalPlasticEntity previous = plastic[0];
                CompoundTag saved = PlasticraftTestData.save(previous);
                previous.remove(Entity.RemovalReason.UNLOADED_TO_CHUNK);
                UniversalPlasticEntity loaded = new UniversalPlasticEntity(
                    PlasticraftEntities.UNIVERSAL_PLASTIC.get(),
                    helper.getLevel()
                );
                PlasticraftTestData.read(loaded.registryAccess(), saved, loaded::load);
                loaded.setNoGravity(true);
                check(helper.getLevel().addFreshEntity(loaded), "failed to restore the saved plastic entity");
                plastic[0] = loaded;
            })
            .thenIdle(5)
            .thenExecute(() -> {
                check(!helper.getBlockState(observerPos).getValue(ObserverBlock.POWERED),
                    "reloaded plastic contact powered the observer");
                check(!helper.getLevel().getBlockTicks().hasScheduledTick(absoluteObserverPos, Blocks.OBSERVER),
                    "reloaded plastic contact scheduled an observer pulse");
                plastic[0].discard();
            })
            .thenIdle(2)
            .thenExecute(() -> check(
                helper.getBlockState(observerPos).getValue(ObserverBlock.POWERED),
                "leaving a rehydrated plastic contact did not power the observer"
            ))
            .thenSucceed();
    }

    @GameTest(timeoutTicks = 30)
    @EmptyTemplate(value = "9x7x7", floor = true)
    @TestHolder(description = "Pushing away from a plastic support leaves enough room for the player to fall")
    static void sidePushFromPlasticEdgeLeavesFallClearance(ExtendedGameTestHelper helper) {
        BlockState state = PlasticraftBlocks.UNIVERSAL_PLASTIC.get().defaultBlockState();
        ItemStack drop = PlasticraftBlocks.UNIVERSAL_PLASTIC.asStack();
        UniversalPlasticEntity support = createUniversal(
            helper,
            helper.absoluteVec(new Vec3(3.5D, 2.0D, 3.5D)),
            state,
            drop
        );
        UniversalPlasticEntity target = createUniversal(
            helper,
            helper.absoluteVec(new Vec3(4.5D, 2.0D + 2.0D / 16.0D, 3.5D)),
            state,
            drop
        );
        support.setNoGravity(true);
        target.setNoGravity(true);

        GameTestPlayer player = helper.makeTickingMockServerPlayerInLevel(GameType.SURVIVAL);
        AABB supportBounds = support.plasticraft$getCollisionBox().bounds();
        player.snapTo(
            supportBounds.maxX - player.getBbWidth() * 0.5D,
            supportBounds.maxY,
            supportBounds.getCenter().z
        );
        player.setOnGround(true);
        double startY = player.getY();
        double targetStartX = target.getX();

        StringBuilder pushProgress = new StringBuilder();
        for (int step = 0; step < 5; step++) {
            player.move(MoverType.SELF, new Vec3(0.12D, -0.08D, 0.0D));
            pushProgress.append(step).append(':').append(target.getX() - targetStartX).append(' ');
        }
        check(
            target.getX() > targetStartX + 0.59D,
            "plastic target stopped before the player left its support: target=" + target.position()
                + ", start=" + targetStartX + ", player=" + player.position()
                + ", playerBox=" + player.getBoundingBox()
                + ", supportBox=" + support.plasticraft$getCollisionBox().bounds()
                + ", progress=" + pushProgress
        );

        player.move(MoverType.SELF, new Vec3(0.0D, -0.30D, 0.0D));
        check(player.getY() < startY - 0.20D, "edge push left too little space for the player to fall");
        player.discard();
        helper.succeed();
    }

    @GameTest(timeoutTicks = 20)
    @EmptyTemplate(value = "7x7x7", floor = true)
    @TestHolder(description = "Bonded universal plastic preserves display, collision, and recovered colour")
    static void bondedStatePreservesColour(ExtendedGameTestHelper helper) {
        BlockPos relativePos = new BlockPos(3, 2, 3);
        BlockPos pos = helper.absolutePos(relativePos);
        helper.setBlock(relativePos.below(), Blocks.STONE);
        BlockState displayState = PlasticraftBlocks.UNIVERSAL_PLASTIC.get()
            .defaultBlockState()
            .setValue(DyeableMaterial.COLOR, DyeColor.BLUE);
        ItemStack drop = PlasticraftBlocks.UNIVERSAL_PLASTIC.asStack();
        PlasticMeltColor.set(drop, DyeColor.BLUE);
        UniversalPlasticEntity source = createUniversal(helper, Vec3.atCenterOf(pos).add(0d, -0.5D, 0d), displayState, drop);
        source.setNoGravity(true);

        BlockState fixedState = displayState.setValue(AbstractPlasticEntityBlock.BONDED, true);
        helper.setBlock(relativePos, fixedState);
        check(
            helper.getLevel().getBlockEntity(pos) instanceof BondedEntityBlockEntity,
            "bonded universal block did not create its block entity"
        );
        BondedEntityBlockEntity bonded = (BondedEntityBlockEntity) helper.getLevel().getBlockEntity(pos);
        check(
            bonded.initialize(
                source,
                displayState,
                Direction.UP,
                PlasticEntityOrientation.DEFAULT,
                source.isNoGravity()
            ),
            "bonded universal block could not capture its entity"
        );
        source.discard();

        Entity renderEntity = bonded.getOrCreateRenderEntity();
        check(renderEntity instanceof UniversalPlasticEntity, "bonded state restored the wrong entity type");
        UniversalPlasticEntity restored = (UniversalPlasticEntity) renderEntity;
        check(
            restored.getDisplayState().getValue(DyeableMaterial.COLOR) == DyeColor.BLUE,
            "bonded display state lost its colour"
        );
        check(PlasticMeltColor.get(restored.getDropStack()) == DyeColor.BLUE, "bonded drop stack lost its colour");
        VoxelShape shape = helper.getLevel().getBlockState(pos).getCollisionShape(helper.getLevel(), pos);
        check(close(shape.bounds().getYsize(), 1.0D), "bonded collision no longer matches the full-cube model");
        check(
            shape == helper.getLevel().getBlockState(pos).getCollisionShape(helper.getLevel(), pos),
            "bonded collision shape was rebuilt for an unchanged model"
        );
        helper.succeed();
    }

    @GameTest(timeoutTicks = 20)
    @EmptyTemplate("9x9x9")
    @TestHolder(description = "Plastic geometry supports large concave products and interaction-only planes")
    static void generalizedEntityGeometry(ExtendedGameTestHelper helper) {
        VoxelShape concave = Shapes.or(
            Shapes.box(0.0D, 0.0D, 0.0D, 3.0D, 1.0D, 1.0D),
            Shapes.box(0.0D, 0.0D, 2.0D, 3.0D, 1.0D, 3.0D),
            Shapes.box(0.0D, 0.0D, 1.0D, 1.0D, 1.0D, 2.0D)
        );
        Vec3 pivot = new Vec3(1.5D, 1.5D, 1.5D);
        Vec3 origin = new Vec3(1.5D, 0.0D, 1.5D);
        PlasticEntityGeometry geometry = PlasticEntityGeometry.of(concave, concave, pivot, origin);
        BlockPos occupied = helper.absolutePos(new BlockPos(4, 2, 4));

        Vec3 floorPosition = geometry.placementPosition(occupied, PlasticEntityOrientation.DEFAULT);
        PlasticEntityCollisionBox floorBox = geometry.collisionBoxAt(
            floorPosition,
            PlasticEntityOrientation.DEFAULT
        );
        check(close(floorBox.bounds().getXsize(), 3.0D), "large geometry width was clamped to one block");
        check(close(floorBox.bounds().getYsize(), 1.0D), "large geometry height changed");
        check(close(floorBox.bounds().getZsize(), 3.0D), "large geometry length was clamped to one block");
        check(close(floorBox.bounds().minY, occupied.getY()), "large geometry did not touch the floor face");
        check(
            close(floorBox.bounds().getCenter().x, occupied.getX() + 0.5D)
                && close(floorBox.bounds().getCenter().z, occupied.getZ() + 0.5D),
            "large geometry was not centered on the clicked cell"
        );

        Vec3 translation = floorPosition.subtract(origin);
        VoxelShape hollowProbe = Shapes.box(1.25D, 0.2D, 1.25D, 2.75D, 0.8D, 1.75D)
            .move(translation.x, translation.y, translation.z);
        check(
            !Shapes.joinIsNotEmpty(floorBox.shape(), hollowProbe, BooleanOp.AND),
            "concave geometry filled its empty interior"
        );

        for (Direction face : Direction.values()) {
            for (int turn = 0; turn < 4; turn++) {
                PlasticEntityOrientation orientation = new PlasticEntityOrientation(face, turn);
                check(
                    geometry.oriented(orientation) == geometry.oriented(orientation),
                    "oriented geometry was not cached for " + face + "/" + turn
                );
            }
        }

        PlasticEntityOrientation east = new PlasticEntityOrientation(Direction.EAST, 0);
        Vec3 eastPosition = geometry.placementPosition(occupied, east);
        AABB eastBounds = geometry.boundingBoxAt(eastPosition, east);
        check(close(eastBounds.minX, occupied.getX()), "large wall geometry did not touch the east face");
        check(close(eastBounds.getXsize(), 1.0D), "large wall rotation used the old unit-cube bounds");
        check(close(eastBounds.getYsize(), 3.0D), "large wall rotation lost its vertical extent");

        VoxelShape planeInteraction = Shapes.box(0.0D, 1.499D, 0.0D, 3.0D, 1.501D, 3.0D);
        PlasticEntityGeometry plane = PlasticEntityGeometry.of(Shapes.empty(), planeInteraction, pivot, origin);
        PlasticEntityCollisionBox planeBox = plane.collisionBoxAt(
            plane.placementPosition(occupied, PlasticEntityOrientation.DEFAULT),
            PlasticEntityOrientation.DEFAULT
        );
        check(planeBox.shape().isEmpty(), "interaction-only plane gained physical collision");
        check(planeBox.components().isEmpty(), "interaction-only plane created collision boxes");
        check(close(planeBox.bounds().getXsize(), 3.0D), "interaction-only plane lost its query bounds");
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        Vec3 requested = new Vec3(0.35D, -0.2D, 0.1D);
        check(
            planeBox.collide(player, requested, helper.getLevel(), List.of()).equals(requested),
            "interaction-only plane clipped physical movement"
        );
        player.discard();
        helper.succeed();
    }

    @GameTest(timeoutTicks = 30)
    @EmptyTemplate("11x7x7")
    @TestHolder(description = "Universal plastic inherits buoyancy and sliding-rail transport")
    static void commonPlasticPhysics(ExtendedGameTestHelper helper) {
        for (int y = 1; y <= 4; y++) {
            for (int x = 1; x <= 4; x++) {
                for (int z = 1; z <= 4; z++) helper.setBlock(new BlockPos(x, y, z), Blocks.WATER);
            }
        }
        BlockState cyanState = PlasticraftBlocks.UNIVERSAL_PLASTIC.get()
            .defaultBlockState()
            .setValue(DyeableMaterial.COLOR, DyeColor.CYAN);
        ItemStack cyanDrop = PlasticraftBlocks.UNIVERSAL_PLASTIC.asStack();
        PlasticMeltColor.set(cyanDrop, DyeColor.CYAN);
        UniversalPlasticEntity floating = createUniversal(
            helper,
            helper.absoluteVec(new Vec3(2.5D, 1.2D, 2.5D)),
            cyanState,
            cyanDrop
        );
        double startY = floating.getY();

        for (int x = 5; x <= 9; x++) {
            helper.setBlock(
                new BlockPos(x, 1, 5),
                ModBlocks.SLIDING_RAIL.get().defaultBlockState().setValue(SlidingRailBlock.AXIS, Direction.Axis.X)
            );
        }
        UniversalPlasticEntity sliding = createUniversal(
            helper,
            helper.absoluteVec(new Vec3(6.5D, 2.0D, 5.5D)),
            cyanState,
            cyanDrop
        );
        sliding.setDeltaMovement(0.22D, 0.0D, 0.0D);

        helper.runAfterDelay(10, () -> {
            check(floating.getY() > startY + 0.1D, "universal plastic did not rise in water");
            check(sliding.getDeltaMovement().x > 0.20D, "universal plastic lost speed on a sliding rail");
            check(Math.abs(sliding.getDeltaMovement().z) < EPSILON, "universal plastic drifted across the rail");
            helper.succeed();
        });
    }

    @GameTest(timeoutTicks = 40)
    @EmptyTemplate(value = "7x7x7", floor = true)
    @TestHolder(description = "A resting plastic entity resumes falling once its supporting block is removed")
    static void restingPlasticResumesFallingWhenSupportIsRemoved(ExtendedGameTestHelper helper) {
        BlockPos supportPos = new BlockPos(3, 2, 3);
        helper.setBlock(supportPos, Blocks.STONE);
        UniversalPlasticEntity plastic = createUniversal(
            helper,
            helper.absoluteVec(new Vec3(3.5D, 3.0D, 3.5D)),
            PlasticraftBlocks.UNIVERSAL_PLASTIC.get().defaultBlockState(),
            PlasticraftBlocks.UNIVERSAL_PLASTIC.asStack()
        );
        double restY = plastic.getY();

        helper.startSequence()
            .thenIdle(8)
            .thenExecute(() -> {
                check(plastic.plasticraft$isResting(), "block-supported plastic never entered rest");
                // 抽掉支撑与唤醒断言必须在同一刻完成，否则无法区分「即时唤醒」和「靠错峰复核兜底」。
                helper.setBlock(supportPos, Blocks.AIR);
                check(!plastic.plasticraft$isResting(), "plastic stayed asleep after its support block was removed");
            })
            .thenIdle(10)
            .thenExecute(() -> {
                check(plastic.getY() < restY - 0.5D, "woken plastic did not resume falling");
                check(plastic.plasticraft$isResting(), "plastic never settled again on the floor");
            })
            .thenSucceed();
    }

    @GameTest(timeoutTicks = 40)
    @EmptyTemplate(value = "16x6x6", floor = true)
    @TestHolder(description = "栓绳能牵动休眠中的塑料实体，拉断后只掉落一根栓绳")
    static void leashPullsRestingPlastic(ExtendedGameTestHelper helper) {
        var player = helper.makeTickingMockServerPlayerInLevel(GameType.SURVIVAL);
        var start = helper.absoluteVec(new Vec3(1.5, 2, 3.5));
        var plastic = createUniversal(helper, start, PlasticraftBlocks.UNIVERSAL_PLASTIC.get().defaultBlockState(),
            PlasticraftBlocks.UNIVERSAL_PLASTIC.asStack());
        player.setPos(start.add(3, 0, 0));
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.LEAD));
        helper.startSequence()
            .thenIdle(8)
            .thenExecute(() -> {
                check(plastic.plasticraft$isResting(), "牵引前塑料实体未静止");
                check(plastic.interactAt(player, Vec3.ZERO, InteractionHand.MAIN_HAND).consumesAction()
                    && plastic.getLeashHolder() == player && player.getMainHandItem().isEmpty(), "拴住塑料实体未消耗栓绳");
                player.setPos(start.add(8, 0, 0));
            })
            .thenIdle(3)
            .thenExecute(() -> {
                check(plastic.getX() > start.x + 0.2 && plastic.getLeashHolder() == player, "绳索拉紧后塑料实体没有跟随玩家");
                player.setPos(start.add(14, 0, 0));
            })
            .thenIdle(2)
            .thenExecute(() -> {
                check(!plastic.isLeashed(), "超出牵引距离仍保留栓绳");
                plastic.discard();
                var drops = helper.getLevel().getEntitiesOfClass(ItemEntity.class, plastic.getBoundingBox().inflate(3));
                check(drops.stream().filter(drop -> drop.getItem().is(Items.LEAD)).mapToInt(drop -> drop.getItem().getCount()).sum() == 1,
                    "栓绳拉断后掉落数量错误");
            })
            .thenSucceed();
    }

    @GameTest(timeoutTicks = 30)
    @EmptyTemplate(value = "7x6x7", floor = true)
    @TestHolder(description = "栓绳优先于制品的右键操作，重载后仍能解开")
    static void moldedPlasticKeepsLeash(ExtendedGameTestHelper helper) {
        var player = helper.makeTickingMockServerPlayerInLevel(GameType.SURVIVAL);
        player.setPos(helper.absoluteVec(new Vec3(3.5, 2, 1.5)));
        for (var material : PlasticMaterial.values()) {
            var crate = newMoldedProduct(helper, material, new BlockPos(3, 2, 4), MoldingProductTypes.CRATE_ID, "板条箱");
            check(helper.getLevel().addFreshEntity(crate), "牵引测试板条箱创建失败");
            player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.LEAD));
            check(crate.interactAt(player, Vec3.ZERO, InteractionHand.MAIN_HAND).consumesAction()
                && crate.getLeashHolder() == player, material.key() + " 板条箱优先执行了仓储操作");
            var saved = PlasticraftTestData.save(crate);
            crate.remove(Entity.RemovalReason.UNLOADED_TO_CHUNK);
            var loaded = material.createEntity(helper.getLevel(), crate.position(), crate.getDisplayState(),
                crate.getDropStack(), PlasticEntityOrientation.DEFAULT);
            PlasticraftTestData.read(loaded.registryAccess(), saved, loaded::load);
            check(helper.getLevel().addFreshEntity(loaded), "牵引测试板条箱重载失败");
            loaded.tick();
            check(loaded.getLeashHolder() == player, material.key() + " 板条箱重载后丢失牵引关系");
            check(loaded.interact(player, InteractionHand.MAIN_HAND).consumesAction() && !loaded.isLeashed(),
                material.key() + " 板条箱未能空手解绳");
            loaded.discard();
        }
        var creative = helper.makeTickingMockServerPlayerInLevel(GameType.CREATIVE);
        creative.setPos(helper.absoluteVec(new Vec3(3.5, 2, 1.5)));
        var elastic = newMoldedProduct(helper, PlasticMaterial.ELASTIC, new BlockPos(3, 2, 4),
            MoldingProductTypes.CRATE_ID, "弹性塑料板条箱");
        check(helper.getLevel().addFreshEntity(elastic), "创造测试的板条箱创建失败");
        creative.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.LEAD));
        BlockPos fence = new BlockPos(4, 2, 2);
        helper.setBlock(fence, Blocks.OAK_FENCE);
        for (int i = 0; i < 2; i++) {
            elastic.interactAt(creative, Vec3.ZERO, InteractionHand.MAIN_HAND);
            check(elastic.getLeashHolder() == creative && creative.getMainHandItem().is(Items.LEAD), "创造模式拴绳失败或消耗了栓绳");
            if (i == 0) {
                check(LeadItem.bindPlayerMobs(creative, helper.getLevel(), helper.absolutePos(fence)).consumesAction()
                    && elastic.getLeashHolder() instanceof LeashFenceKnotEntity, "已拴的板条箱无法转系到栅栏");
                var knot = LeashFenceKnotEntity.getKnot(helper.getLevel(), helper.absolutePos(fence)).orElseThrow();
                knot.interact(creative, InteractionHand.MAIN_HAND, Vec3.ZERO);
                check(elastic.getLeashHolder() == creative, "未能从栅栏重新牵回板条箱");
            }
            elastic.interactAt(creative, Vec3.ZERO, InteractionHand.MAIN_HAND);
            check(!elastic.isLeashed() && creative.getMainHandItem().getCount() == 1, "创造模式解绳后状态错误");
        }
        helper.succeed();
    }

    @GameTest(timeoutTicks = 40)
    @EmptyTemplate(value = "7x7x7", floor = true)
    @TestHolder(description = "A block write next to a resting plastic entity wakes it and it settles again")
    static void restingPlasticWakesOnNeighbourBlockWriteAndSettlesAgain(ExtendedGameTestHelper helper) {
        UniversalPlasticEntity plastic = createUniversal(
            helper,
            helper.absoluteVec(new Vec3(3.5D, 2.0D, 3.5D)),
            PlasticraftBlocks.UNIVERSAL_PLASTIC.get().defaultBlockState(),
            PlasticraftBlocks.UNIVERSAL_PLASTIC.asStack()
        );
        double restY = plastic.getY();
        double restX = plastic.getX();

        helper.startSequence()
            .thenIdle(8)
            .thenExecute(() -> {
                check(plastic.plasticraft$isResting(), "block-supported plastic never entered rest");
                helper.setBlock(new BlockPos(4, 2, 3), Blocks.STONE);
                check(!plastic.plasticraft$isResting(), "plastic stayed asleep after a neighbouring block write");
            })
            .thenIdle(10)
            .thenExecute(() -> {
                // 唤醒后必须重新收敛。若这里仍然清醒，说明唤醒与休眠在互相打架。
                check(plastic.plasticraft$isResting(), "plastic never returned to rest after being woken");
                check(close(plastic.getY(), restY), "woken plastic drifted vertically");
                check(close(plastic.getX(), restX), "woken plastic drifted horizontally");
            })
            .thenSucceed();
    }

    @GameTest(timeoutTicks = 50)
    @EmptyTemplate(value = "7x7x7", floor = true)
    @TestHolder(description = "Moving one plastic entity wakes the resting plastic entity beside it")
    static void restingPlasticWakesWhenAdjacentPlasticMoves(ExtendedGameTestHelper helper) {
        BlockState state = PlasticraftBlocks.UNIVERSAL_PLASTIC.get().defaultBlockState();
        ItemStack drop = PlasticraftBlocks.UNIVERSAL_PLASTIC.asStack();
        UniversalPlasticEntity mover = createUniversal(
            helper,
            helper.absoluteVec(new Vec3(2.5D, 2.0D, 3.5D)),
            state,
            drop
        );
        UniversalPlasticEntity neighbour = createUniversal(
            helper,
            helper.absoluteVec(new Vec3(3.5D, 2.0D, 3.5D)),
            state,
            drop
        );
        double neighbourY = neighbour.getY();

        helper.startSequence()
            .thenIdle(8)
            .thenExecute(() -> {
                check(mover.plasticraft$isResting(), "the moving side of the pair never entered rest");
                check(neighbour.plasticraft$isResting(), "the neighbouring side of the pair never entered rest");
                mover.setPos(mover.position().add(0.0D, 1.0D, 0.0D));
                check(!neighbour.plasticraft$isResting(), "a resting plastic ignored its neighbour moving away");
            })
            .thenIdle(14)
            .thenExecute(() -> {
                check(mover.plasticraft$isResting(), "the displaced plastic never settled back onto the floor");
                check(neighbour.plasticraft$isResting(), "the woken neighbour never returned to rest");
                check(close(neighbour.getY(), neighbourY), "the woken neighbour was displaced by its neighbour moving");
            })
            .thenSucceed();
    }

    @GameTest(timeoutTicks = 40)
    @EmptyTemplate(value = "7x7x7", floor = true)
    @TestHolder(description = "活塞推走休眠塑料后，原位失去支撑的红石粉脱落")
    static void restingPlasticIsStillMovedByAPiston(ExtendedGameTestHelper helper) {
        BlockPos pistonPos = new BlockPos(1, 2, 2);
        BlockPos occupied = new BlockPos(2, 2, 2);
        helper.setBlock(
            pistonPos,
            Blocks.PISTON.defaultBlockState().setValue(BlockStateProperties.FACING, Direction.EAST)
        );
        UniversalPlasticEntity plastic = createUniversal(
            helper,
            helper.absoluteVec(new Vec3(2.5D, 2.0D, 2.5D)),
            PlasticraftBlocks.UNIVERSAL_PLASTIC.get().defaultBlockState(),
            PlasticraftBlocks.UNIVERSAL_PLASTIC.asStack()
        );

        BlockPos dust = occupied.above();
        useOnTop(helper.makeMockPlayer(GameType.SURVIVAL), plastic, new ItemStack(Items.REDSTONE));
        check(helper.getBlockState(dust).is(Blocks.REDSTONE_WIRE), "活塞启动前红石粉未放在塑料上");

        helper.startSequence()
            .thenIdle(8)
            .thenExecute(() -> {
                check(plastic.plasticraft$isResting(), "block-supported plastic never entered rest");
                // 从活塞背面供电，避免红石方块本身落在休眠实体的登记格内而混淆唤醒来源。
                helper.getLevel().setBlockAndUpdate(
                    helper.absolutePos(pistonPos.west()),
                    Blocks.REDSTONE_BLOCK.defaultBlockState()
                );
            })
            .thenIdle(8)
            .thenExecute(() -> {
                check(plastic.plasticraft$getAnchorBlockPos().equals(helper.absolutePos(occupied.east())),
                    "a resting plastic entity was not pushed by the piston");
                check(helper.getBlockState(dust).isAir(), "活塞推走塑料后红石粉仍悬空");
                AABB dropArea = new AABB(helper.absolutePos(dust)).inflate(1.5);
                check(redstoneDrops(helper, dropArea) == 1, "活塞推走塑料后红石粉未恰好掉落一份");
            })
            .thenSucceed();
    }

    @GameTest(timeoutTicks = 30)
    @EmptyTemplate(value = "7x7x7", floor = true)
    @TestHolder(description = "A resting plastic entity still carries a standing player")
    static void restingPlasticKeepsSupportingAStandingPlayer(ExtendedGameTestHelper helper) {
        UniversalPlasticEntity plastic = createUniversal(
            helper,
            helper.absoluteVec(new Vec3(3.5D, 2.0D, 3.5D)),
            PlasticraftBlocks.UNIVERSAL_PLASTIC.get().defaultBlockState(),
            PlasticraftBlocks.UNIVERSAL_PLASTIC.asStack()
        );

        helper.startSequence()
            .thenIdle(8)
            .thenExecute(() -> {
                check(plastic.plasticraft$isResting(), "block-supported plastic never entered rest");
                AABB collision = plastic.plasticraft$getCollisionBox().bounds();
                Player player = helper.makeMockPlayer(GameType.SURVIVAL);
                player.setPos(plastic.getX(), collision.maxY, plastic.getZ());
                double standingY = player.getY();
                player.move(MoverType.SELF, new Vec3(0.0D, -0.08D, 0.0D));
                check(close(player.getY(), standingY), "player fell through a resting plastic entity");
                check(player.verticalCollisionBelow, "a resting plastic entity reported no lower collision");
                player.discard();
            })
            .thenSucceed();
    }

    @GameTest(timeoutTicks = 40)
    @EmptyTemplate(value = "9x7x9", floor = true)
    @TestHolder(description = "A resting plastic entity wakes on a raw velocity write and on a pushing entity")
    static void restingPlasticWakesOnExternalImpulse(ExtendedGameTestHelper helper) {
        BlockState state = PlasticraftBlocks.UNIVERSAL_PLASTIC.get().defaultBlockState();
        ItemStack drop = PlasticraftBlocks.UNIVERSAL_PLASTIC.asStack();
        UniversalPlasticEntity impulsed = createUniversal(
            helper,
            helper.absoluteVec(new Vec3(1.5D, 2.0D, 1.5D)),
            state,
            drop
        );
        UniversalPlasticEntity pushed = createUniversal(
            helper,
            helper.absoluteVec(new Vec3(6.5D, 2.0D, 6.5D)),
            state,
            drop
        );
        double impulsedX = impulsed.getX();

        helper.startSequence()
            .thenIdle(8)
            .thenExecute(() -> {
                check(impulsed.plasticraft$isResting(), "the impulse target never entered rest");
                check(pushed.plasticraft$isResting(), "the push target never entered rest");
                // 爆炸击退与命令只写速度，既不经过 push(Entity) 也不改变错峰复核关心的任何条件。
                impulsed.push(0.4D, 0.0D, 0.0D);
                check(!impulsed.plasticraft$isResting(), "a resting plastic entity swallowed a raw velocity impulse");
                Player player = helper.makeMockPlayer(GameType.SURVIVAL);
                AABB collision = pushed.plasticraft$getCollisionBox().bounds();
                player.setPos(collision.maxX + 0.4D, collision.minY, pushed.getZ());
                pushed.push(player);
                check(!pushed.plasticraft$isResting(), "a resting plastic entity ignored a pushing entity");
                player.discard();
            })
            .thenIdle(4)
            .thenExecute(() -> check(
                impulsed.getX() > impulsedX + 0.1D,
                "a woken plastic entity did not travel under its impulse"
            ))
            .thenSucceed();
    }

    @GameTest(timeoutTicks = 60)
    @EmptyTemplate(value = "7x7x7", floor = true)
    @TestHolder(description = "An entity-supported plastic stays awake and a settled one stops broadcasting motion")
    static void entitySupportedPlasticStaysAwakeWithoutMotionSpam(ExtendedGameTestHelper helper) {
        BlockState state = PlasticraftBlocks.UNIVERSAL_PLASTIC.get().defaultBlockState();
        ItemStack drop = PlasticraftBlocks.UNIVERSAL_PLASTIC.asStack();
        UniversalPlasticEntity lower = createUniversal(
            helper,
            helper.absoluteVec(new Vec3(3.5D, 2.0D, 3.5D)),
            state,
            drop
        );
        UniversalPlasticEntity upper = createUniversal(
            helper,
            helper.absoluteVec(new Vec3(3.5D, 3.0D, 3.5D)),
            state,
            drop
        );
        double upperY = upper.getY();

        helper.startSequence()
            .thenIdle(10)
            .thenExecute(() -> {
                check(lower.plasticraft$isResting(), "the block-supported carrier never entered rest");
                check(!upper.plasticraft$isResting(), "an entity-supported plastic entered rest");
                // 重力每刻给速度加负值又被 move() 裁回零，逐刻置位 syncVelocity 会让每个静止实体
                // 每秒广播二十个运动包。清醒但静止的实体同样不允许广播。
                helper.failIfEver(() -> {
                    check(!upper.plasticraft$isResting(), "an entity-supported plastic entered rest");
                    check(!upper.syncVelocity, "a settled plastic entity broadcast a motion packet while standing still");
                    check(!lower.syncVelocity, "a resting plastic entity broadcast a motion packet");
                });
            })
            .thenIdle(20)
            .thenExecute(() -> check(close(upper.getY(), upperY), "an entity-supported plastic slid off its carrier"))
            .thenSucceed();
    }

    @GameTest(timeoutTicks = 40)
    @EmptyTemplate(value = "7x7x7", floor = true)
    @TestHolder(description = "A resting plastic entity still holds a vanilla falling block above it")
    static void restingPlasticKeepsSupportingFallingBlocks(ExtendedGameTestHelper helper) {
        UniversalPlasticEntity plastic = createUniversal(
            helper,
            helper.absoluteVec(new Vec3(3.5D, 2.0D, 3.5D)),
            PlasticraftBlocks.UNIVERSAL_PLASTIC.get().defaultBlockState(),
            PlasticraftBlocks.UNIVERSAL_PLASTIC.asStack()
        );
        BlockPos sandPos = new BlockPos(3, 3, 3);

        helper.startSequence()
            .thenIdle(8)
            .thenExecute(() -> {
                check(plastic.plasticraft$isResting(), "block-supported plastic never entered rest");
                helper.setBlock(sandPos, Blocks.SAND);
            })
            .thenIdle(12)
            .thenExecute(() -> {
                check(plastic.plasticraft$isResting(), "plastic never returned to rest under the sand");
                check(helper.getBlockState(sandPos).is(Blocks.SAND), "sand fell through a resting plastic entity");
                check(
                    helper.getLevel().getEntitiesOfClass(
                        FallingBlockEntity.class,
                        new AABB(helper.absolutePos(sandPos)).inflate(2.0D),
                        entity -> entity.getBlockState().is(Blocks.SAND)
                    ).isEmpty(),
                    "sand became a falling entity above a resting plastic entity"
                );
            })
            .thenSucceed();
    }

    @GameTest(timeoutTicks = 30)
    @EmptyTemplate(value = "11x7x11", floor = true)
    @TestHolder(description = "玩家在完整塑料顶面放置依附方块，移走支撑后各方块脱落")
    static void attachmentsSurviveOnPlastic(ExtendedGameTestHelper helper) {
        List<Block> blocks = List.of(Blocks.REDSTONE_WIRE, Blocks.REPEATER, Blocks.COMPARATOR, Blocks.RAIL,
            Blocks.TORCH, Blocks.CARPET.pick(DyeColor.WHITE), Blocks.SNOW);
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        List<UniversalPlasticEntity> supports = new ArrayList<>();
        for (int index = 0; index < blocks.size(); index++) {
            BlockPos pos = new BlockPos(2 + (index % 3) * 3, 3, 2 + (index / 3) * 3);
            UniversalPlasticEntity support = fullSupport(helper, pos);
            supports.add(support);
            Block block = blocks.get(index);
            ItemStack stack = new ItemStack(block.asItem());
            check(useOnTop(player, support, stack).consumesAction() && stack.isEmpty()
                && helper.getBlockState(pos).is(block), "顶面放置失败：" + block);
        }
        helper.startSequence().thenIdle(4).thenExecute(() -> {
            for (int index = 0; index < supports.size(); index++) {
                UniversalPlasticEntity support = supports.get(index);
                check(helper.getLevel().getBlockState(support.blockPosition().above()).is(blocks.get(index)),
                    "静止塑料上的方块脱落：" + blocks.get(index));
                support.discard();
            }
        }).thenIdle(4).thenExecute(() -> {
            for (UniversalPlasticEntity support : supports) {
                check(helper.getLevel().isEmptyBlock(support.blockPosition().above()), "失去塑料支撑后方块仍在原处");
            }
        }).thenSucceed();
    }

    @GameTest(timeoutTicks = 30)
    @EmptyTemplate(value = "11x7x11", floor = true)
    @TestHolder(description = "塑料支撑按水平和垂直对齐范围更新，同格的其他支撑可接替")
    static void movingPlasticUpdatesAttachments(ExtendedGameTestHelper helper) {
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        List<UniversalPlasticEntity> supports = new ArrayList<>();
        List<BlockPos> positions = new ArrayList<>();
        Direction[] directions = Direction.values();
        for (int index = 0; index < directions.length + 2; index++) {
            BlockPos pos = new BlockPos(2 + (index % 3) * 3, 4, 2 + (index / 3) * 3);
            positions.add(pos);
            UniversalPlasticEntity support = fullSupport(helper, pos);
            supports.add(support);
            useOnTop(player, support, new ItemStack(Items.REDSTONE));
            check(helper.getBlockState(pos).is(Blocks.REDSTONE_WIRE), "移动前红石粉放置失败：" + index);
            if (index < directions.length) {
                if (directions[index] != Direction.UP) {
                    useOnFace(player, support, new ItemStack(Items.STONE_BUTTON), directions[index]);
                }
                support.setPos(support.position().add(directions[index].getUnitVec3().scale(0.0625)));
            }
        }
        fullSupport(helper, positions.get(6));
        helper.setBlock(positions.get(7).below(), Blocks.STONE);
        helper.startSequence().thenIdle(3).thenExecute(() -> {
            for (int index = 0; index < supports.size(); index++) {
                UniversalPlasticEntity support = supports.get(index);
                BlockPos pos = positions.get(index);
                check(helper.getBlockState(pos).is(Blocks.REDSTONE_WIRE) && redstoneDrops(helper, pos) == 0,
                    "容差范围内红石粉脱落：" + index);
                if (index == 2) {
                    support.setOrientation(new PlasticEntityOrientation(Direction.WEST, 0));
                    check(helper.getBlockState(pos).is(Blocks.REDSTONE_WIRE), "整格立方体旋转后丢失顶面支撑");
                }
                Vec3 delta = index < directions.length
                    ? directions[index].getUnitVec3().scale(0.0005) : new Vec3(2, 0, 0);
                if (index < directions.length && directions[index] != Direction.UP) {
                    BlockPos button = pos.below().relative(directions[index]);
                    check(helper.getBlockState(button).is(Blocks.STONE_BUTTON), "容差边界上的按钮未保持附着：" + directions[index]);
                    support.setPos(support.position().add(delta));
                    check(helper.getBlockState(button).isAir(), "超出容差的按钮仍然附着：" + directions[index]);
                } else {
                    support.setPos(support.position().add(delta));
                }
                check(redstoneDrops(helper, pos) == (index < directions.length ? 1 : 0),
                    "越过容差或替换支撑后掉落数量错误：" + index);
            }
        }).thenIdle(3).thenExecute(() -> {
            for (int index = 0; index < positions.size(); index++) {
                check(helper.getBlockState(positions.get(index)).is(Blocks.REDSTONE_WIRE) == (index >= directions.length),
                    "移动后支撑结果错误：" + index);
            }
            ItemStack dust = new ItemStack(Items.REDSTONE);
            useOnTop(player, supports.get(3), dust);
            check(dust.getCount() == 1 && helper.getBlockState(positions.get(3)).isAir(), "未对齐的塑料允许再次放置红石粉");
        }).thenSucceed();
    }

    @GameTest(timeoutTicks = 20)
    @EmptyTemplate(value = "11x7x11", floor = true)
    @TestHolder(description = "成型件的完整水平顶面承托红石粉，缺边、中空和斜顶无法放置")
    static void moldedTopFaceChangesWithRotation(ExtendedGameTestHelper helper) {
        BlockPos above = new BlockPos(3, 4, 3);
        EditableMoldingModel model = EditableMoldingModel.empty().withElements(List.of(
            MoldingElement.cube("左底板", MoldingVec3.ZERO, new MoldingVec3(8, 8, 16)),
            MoldingElement.cube("右底板", new MoldingVec3(8, 0, 0), new MoldingVec3(16, 4, 16)),
            MoldingElement.cube("窄顶", new MoldingVec3(1, 8, 0), new MoldingVec3(16, 16, 16))
        ));
        UniversalPlasticEntity support = moldedSupport(helper, above, model, new PlasticEntityOrientation(Direction.DOWN, 0));
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        useOnTop(player, support, new ItemStack(Items.REDSTONE));
        check(helper.getBlockState(above).is(Blocks.REDSTONE_WIRE), "同高度拼接的完整底面不能承托红石粉");
        BlockPos ringPos = above.east(2);
        EditableMoldingModel ring = EditableMoldingModel.empty().withElements(List.of(
            MoldingElement.cube("左边", MoldingVec3.ZERO, new MoldingVec3(4, 16, 16)),
            MoldingElement.cube("右边", new MoldingVec3(12, 0, 0), new MoldingVec3(16, 16, 16)),
            MoldingElement.cube("前边", new MoldingVec3(4, 0, 0), new MoldingVec3(12, 16, 4)),
            MoldingElement.cube("后边", new MoldingVec3(4, 0, 12), new MoldingVec3(12, 16, 16))
        ));
        UniversalPlasticEntity ringSupport = moldedSupport(helper, ringPos, ring, PlasticEntityOrientation.DEFAULT);
        ItemStack ringDust = new ItemStack(Items.REDSTONE);
        player.setItemInHand(InteractionHand.MAIN_HAND, ringDust);
        ringSupport.interact(player, InteractionHand.MAIN_HAND, topFace(ringSupport).add(0.375, 0, 0));
        check(ringDust.getCount() == 1 && helper.getBlockState(ringPos).isAir(), "中心开孔的顶面允许放置红石粉");

        for (int step : List.of(1, 2)) {
            BlockPos stepPos = new BlockPos(7 + step, 4, 2);
            EditableMoldingModel stepped = EditableMoldingModel.empty().withElements(List.of(
                MoldingElement.cube("高台", MoldingVec3.ZERO, new MoldingVec3(8, 16, 16)),
                MoldingElement.cube("低台", new MoldingVec3(step == 1 ? 0 : 8, 0, 0), new MoldingVec3(16, 16 - step, 16))
            ));
            UniversalPlasticEntity steps = moldedSupport(helper, stepPos, stepped, PlasticEntityOrientation.DEFAULT);
            ItemStack dust = new ItemStack(Items.REDSTONE);
            useOnTop(player, steps, dust);
            check(dust.getCount() == 1 && helper.getBlockState(stepPos).isAir(), "不同高度的台阶被拼为完整顶面：" + step);
        }
        BlockPos cooledPos = new BlockPos(8, 4, 5);
        BlockPos absolute = helper.absolutePos(cooledPos);
        placeMeltAt(helper, absolute, DyeColor.WHITE);
        check(UniversalPlasticSolidification.solidify(helper.getLevel(), absolute), "未能生成冷却塑料");
        UniversalPlasticEntity cooled = assertCooledProduct(helper, absolute, PlasticMaterial.UNIVERSAL, DyeColor.WHITE);
        cooled.setNoGravity(true);
        AABB bounds = cooled.plasticraft$getCollisionBox().bounds();
        cooled.setPos(cooled.position().add(Vec3.atBottomCenterOf(absolute)
            .subtract(new Vec3(bounds.getCenter().x, bounds.minY, bounds.getCenter().z))));
        for (Direction face : List.of(Direction.EAST, Direction.UP, Direction.DOWN)) {
            ItemStack button = new ItemStack(Items.STONE_BUTTON);
            useOnFace(player, cooled, button, face);
            boolean expected = face == Direction.DOWN;
            check(button.isEmpty() == expected && helper.getBlockState(cooledPos.relative(face)).is(Blocks.STONE_BUTTON) == expected,
                "底面对齐的 14px 冷却塑料支撑结果错误：" + face);
        }
        BlockPos ridgePos = new BlockPos(3, 4, 7);
        double halfWidth = 4 * Math.sqrt(2);
        MoldingElement ridge = rotatedCube("斜顶", new MoldingVec3(24 - halfWidth, 24 - halfWidth, 16),
            new MoldingVec3(24 + halfWidth, 24 + halfWidth, 32), new MoldingVec3(0, 0, 45));
        UniversalPlasticEntity slope = moldedSupport(helper, ridgePos, EditableMoldingModel.empty().withElements(List.of(ridge)),
            PlasticEntityOrientation.DEFAULT);
        AABB ridgeBounds = slope.plasticraft$getCollisionBox().bounds();
        check(close(ridgeBounds.getXsize(), 1) && close(ridgeBounds.getZsize(), 1)
            && close(ridgeBounds.maxY, helper.absolutePos(ridgePos).getY()), "斜顶包围盒未覆盖完整方格");
        ItemStack ridgeDust = new ItemStack(Items.REDSTONE);
        useOnTop(player, slope, ridgeDust);
        check(ridgeDust.getCount() == 1 && helper.getBlockState(ridgePos).isAir(), "斜顶的包围盒误充当水平顶面");

        BlockPos joinedPos = new BlockPos(7, 4, 7);
        List<MoldingElement> tiles = new ArrayList<>();
        // 两个菱形在目标单元内沿对角线相接，各自覆盖半格。
        double tileHalfWidth = 8 * Math.sqrt(2);
        for (int center : List.of(16, 32)) {
            tiles.add(rotatedCube("菱形", new MoldingVec3(center - tileHalfWidth, 0, center - tileHalfWidth),
                new MoldingVec3(center + tileHalfWidth, 16, center + tileHalfWidth), new MoldingVec3(0, 45, 0)));
        }
        UniversalPlasticEntity joined = moldedSupport(helper, joinedPos, EditableMoldingModel.empty().withElements(tiles),
            PlasticEntityOrientation.DEFAULT);
        ItemStack joinedDust = new ItemStack(Items.REDSTONE);
        useOnTop(player, joined, joinedDust);
        check(joinedDust.isEmpty() && helper.getBlockState(joinedPos).is(Blocks.REDSTONE_WIRE),
            "共面三角区域沿对角线拼满一格后无法承托红石粉");
        support.setOrientation(PlasticEntityOrientation.DEFAULT);
        helper.runAfterDelay(3, () -> {
            check(helper.getBlockState(above).isAir(), "翻回缺边顶面后红石粉仍在原处");
            ItemStack dust = new ItemStack(Items.REDSTONE);
            useOnTop(player, support, dust);
            check(dust.getCount() == 1 && helper.getBlockState(above).isAir(), "缺边顶面允许再次放置红石粉");
            helper.succeed();
        });
    }

    @GameTest(timeoutTicks = 30)
    @EmptyTemplate(value = "11x7x11", floor = true)
    @TestHolder(description = "导线在六面放置，按钮等方块在侧面和底面放置，卸载和重载后保持附着")
    static void reloadedPlasticSupportsAttachments(ExtendedGameTestHelper helper) {
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        List<BlockPos> centers = List.of(new BlockPos(2, 4, 2), new BlockPos(7, 4, 2), new BlockPos(2, 4, 7));
        List<UniversalPlasticEntity> supports = new ArrayList<>();
        List<BlockPos> positions = new ArrayList<>();
        List<Block> blocks = new ArrayList<>();
        for (int index = 0; index < centers.size(); index++) {
            BlockPos center = centers.get(index);
            UniversalPlasticEntity support = fullSupport(helper, center.above());
            supports.add(support);
            for (Direction face : Direction.values()) {
                Block block = switch (index) {
                    case 0 -> ModBlocks.REDSTONE_WIRE.get();
                    case 1 -> switch (face) {
                        case UP, DOWN, NORTH -> Blocks.STONE_BUTTON;
                        case SOUTH -> Blocks.WALL_TORCH;
                        case WEST -> Blocks.LADDER;
                        case EAST -> Blocks.OAK_WALL_SIGN;
                    };
                    default -> switch (face) {
                        case DOWN -> Blocks.LANTERN;
                        case UP -> Blocks.REDSTONE_WIRE;
                        case EAST -> Blocks.LEVER;
                        default -> null;
                    };
                };
                if (block == null) {
                    continue;
                }
                BlockPos target = center.relative(face);
                ItemStack stack = new ItemStack(block.asItem());
                check(useOnFace(player, support, stack, face).consumesAction() && stack.isEmpty(),
                    "玩家未能在塑料表面放置：" + block + face);
                BlockState state = helper.getBlockState(target);
                check(state.is(block) && (index != 0 || state.getValue(RedstoneWireBlock.ATTACHMENT) == face.getOpposite()),
                    "放置方块或导线附着方向错误：" + face);
                positions.add(target);
                blocks.add(block);
            }
        }
        BlockPos offsetCenter = new BlockPos(7, 4, 7);
        UniversalPlasticEntity offset = fullSupport(helper, offsetCenter.above());
        offset.setPos(offset.position().add(0.0625, -0.0625, 0));
        ItemStack ladder = new ItemStack(Items.LADDER);
        UniversalPlasticEntity obstruction = fullSupport(helper, offsetCenter.east().above());
        useOnFace(player, offset, ladder, Direction.EAST);
        check(ladder.getCount() == 1 && helper.getBlockState(offsetCenter.east()).isAir(), "支撑面容差绕过了目标格内的其他实体");
        obstruction.discard();
        useOnFace(player, offset, ladder, Direction.EAST);
        ItemStack lantern = new ItemStack(Items.LANTERN);
        useOnFace(player, offset, lantern, Direction.DOWN);
        check(ladder.isEmpty() && helper.getBlockState(offsetCenter.east()).is(Blocks.LADDER), "容差边界上梯子未贴到正确的侧面格");
        check(lantern.isEmpty() && helper.getBlockState(offsetCenter.below()).is(Blocks.LANTERN), "容差边界上悬灯未挂到正确的底面格");
        List<CompoundTag> saved = new ArrayList<>();
        helper.startSequence().thenIdle(3).thenExecute(() -> {
            for (UniversalPlasticEntity support : supports) {
                saved.add(PlasticraftTestData.save(support));
                support.remove(Entity.RemovalReason.UNLOADED_TO_CHUNK);
            }
            supports.clear();
        }).thenIdle(3).thenExecute(() -> {
            for (int index = 0; index < positions.size(); index++) {
                check(helper.getBlockState(positions.get(index)).is(blocks.get(index)), "卸载导致附着方块脱落：" + positions.get(index));
            }
            check(redstoneDrops(helper, centers.get(2).above()) == 0, "卸载支撑时产生了额外的红石粉掉落物");
            for (CompoundTag tag : saved) {
                UniversalPlasticEntity loaded = new UniversalPlasticEntity(PlasticraftEntities.UNIVERSAL_PLASTIC.get(), helper.getLevel());
                PlasticraftTestData.read(loaded.registryAccess(), tag, loaded::load);
                check(helper.getLevel().addFreshEntity(loaded), "恢复支撑实体失败");
                supports.add(loaded);
            }
        }).thenIdle(3).thenExecute(() -> {
            for (int index = 0; index < positions.size(); index++) {
                check(helper.getBlockState(positions.get(index)).is(blocks.get(index)), "重载导致附着方块脱落：" + positions.get(index));
            }
            check(redstoneDrops(helper, centers.get(2).above()) == 0, "重载支撑时产生了额外的红石粉掉落物");
            supports.forEach(Entity::discard);
            check(redstoneDrops(helper, centers.get(2).above()) == 1, "恢复后破坏塑料没有恰好掉落一份红石粉");
        }).thenIdle(3).thenExecute(() -> {
            for (BlockPos pos : positions) {
                check(helper.getBlockState(pos).isAir(), "恢复后破坏塑料未使附着方块脱落：" + pos);
            }
        }).thenSucceed();
    }

    @GameTest(timeoutTicks = 60)
    @EmptyTemplate(value = "11x7x9", floor = true)
    @TestHolder(description = "地线沿塑料侧面爬升，通过顶面绕角接通侧面导线，塑料移走和移回后电路刷新")
    static void wiresClimbAndWrapPlastic(ExtendedGameTestHelper helper) {
        final Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        BlockPos center = new BlockPos(5, 3, 4);
        BlockPos lower = center.west();
        BlockPos upper = center.above();
        final BlockPos wall = center.east();
        UniversalPlasticEntity support = fullSupport(helper, upper);
        final Vec3 initial = support.position();
        helper.setBlock(lower.below(), Blocks.STONE);
        helper.setBlock(lower, ModBlocks.REDSTONE_WIRE.getDefaultState().setValue(RedstoneWireBlock.ATTACHMENT, Direction.DOWN));
        helper.setBlock(lower.west(), Blocks.REDSTONE_BLOCK);
        useOnFace(player, support, ModBlocks.REDSTONE_WIRE.asStack(), Direction.UP);
        useOnFace(player, support, ModBlocks.REDSTONE_WIRE.asStack(), Direction.EAST);
        helper.startSequence().thenIdle(6).thenExecute(() -> {
            check(helper.getBlockState(lower).getValue(RedstoneWireBlock.EAST) == RedstoneWireBlock.ConnectionType.UP
                && helper.getBlockState(upper).getValue(RedstoneWireBlock.EAST) == RedstoneWireBlock.ConnectionType.SIDE
                && helper.getBlockState(wall).getValue(RedstoneWireBlock.NORTH) == RedstoneWireBlock.ConnectionType.CORNER
                && RedstoneWireNetworkManager.getPower(helper.getLevel(), helper.absolutePos(wall)) > 0,
                "地线经塑料顶面和侧面未能传导电源");
            ItemStack tool = ModBlocks.REDSTONE_WIRE.asStack();
            player.setItemInHand(InteractionHand.MAIN_HAND, tool);
            check(helper.getBlockState(upper).getValue(RedstoneWireBlock.NORTH) == RedstoneWireBlock.ConnectionType.NONE,
                "编辑前顶面导线的北端已有连接");
            InteractionResult edited = player.interactOn(support, InteractionHand.MAIN_HAND, topFace(support).add(0, 0, -0.375));
            check(edited.consumesAction() && tool.getCount() == 1
                && helper.getBlockState(upper).getValue(RedstoneWireBlock.NORTH) != RedstoneWireBlock.ConnectionType.NONE,
                "再次点击顶面导线未打开北端或错误消耗物品");
            support.setPos(initial.add(0, 0, 2));
        }).thenIdle(5).thenExecute(() -> {
            check(helper.getBlockState(upper).isAir() && helper.getBlockState(wall).isAir(), "移出塑料后悬空导线仍存在");
            check(helper.getBlockState(lower).is(ModBlocks.REDSTONE_WIRE.get())
                && RedstoneWireNetworkManager.getPower(helper.getLevel(), helper.absolutePos(wall)) == 0,
                "失去塑料后地线或侧面信号状态错误");
            support.setPos(initial);
            useOnFace(player, support, ModBlocks.REDSTONE_WIRE.asStack(), Direction.UP);
            useOnFace(player, support, ModBlocks.REDSTONE_WIRE.asStack(), Direction.EAST);
        }).thenIdle(5).thenExecute(() -> {
            check(helper.getBlockState(lower).getValue(RedstoneWireBlock.EAST) == RedstoneWireBlock.ConnectionType.UP
                && helper.getBlockState(upper).getValue(RedstoneWireBlock.EAST) == RedstoneWireBlock.ConnectionType.SIDE
                && helper.getBlockState(wall).getValue(RedstoneWireBlock.NORTH) == RedstoneWireBlock.ConnectionType.CORNER
                && RedstoneWireNetworkManager.getPower(helper.getLevel(), helper.absolutePos(wall)) > 0,
                "移回塑料并补线后电路没有重新导通");
            helper.setBlock(lower.west(), Blocks.AIR);
        }).thenIdle(5).thenExecute(() -> {
            check(RedstoneWireNetworkManager.getPower(helper.getLevel(), helper.absolutePos(wall)) == 0,
                "切断地线电源后侧面导线仍带电");
        }).thenSucceed();
    }

    @GameTest(timeoutTicks = 50)
    @EmptyTemplate(value = "11x7x9", floor = true)
    @TestHolder(description = "按钮和拉杆强充能塑料并给对面的导线供电，释放后电平归零")
    static void attachedSourcesPowerWireAcrossPlastic(ExtendedGameTestHelper helper) {
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        List<BlockPos> centers = List.of(new BlockPos(3, 4, 3), new BlockPos(7, 4, 6));
        for (int index = 0; index < centers.size(); index++) {
            BlockPos center = centers.get(index);
            UniversalPlasticEntity support = fullSupport(helper, center.above());
            Item source = index == 0 ? Items.STONE_BUTTON : Items.LEVER;
            useOnFace(player, support, new ItemStack(source), Direction.WEST);
            useOnFace(player, support, ModBlocks.REDSTONE_WIRE.asStack(), Direction.EAST);
            check(helper.getBlockState(center.west()).is(index == 0 ? Blocks.STONE_BUTTON : Blocks.LEVER)
                && helper.getBlockState(center.east()).is(ModBlocks.REDSTONE_WIRE.get()), "供电测试元件放置失败：" + center);
        }
        helper.startSequence().thenIdle(2).thenExecute(() -> {
            for (BlockPos center : centers) {
                assertAttachedSourcePower(helper, center, 0);
                clickAttachedSource(helper, player, center.west());
            }
        }).thenIdle(4).thenExecute(() -> {
            for (BlockPos center : centers) {
                assertAttachedSourcePower(helper, center, 15);
            }
            clickAttachedSource(helper, player, centers.get(1).west());
        }).thenIdle(3).thenExecute(() -> {
            assertAttachedSourcePower(helper, centers.get(0), 15);
            assertAttachedSourcePower(helper, centers.get(1), 0);
        }).thenIdle(17).thenExecute(() -> assertAttachedSourcePower(helper, centers.get(0), 0)).thenSucceed();
    }

    @GameTest(timeoutTicks = 40)
    @EmptyTemplate(value = "11x7x11", floor = true)
    @TestHolder(description = "导线和红石粉保留各自支撑时，移动塑料桥面仍会刷新爬升连接")
    static void movingPlasticBridgeUpdatesWires(ExtendedGameTestHelper helper) {
        BlockPos wire = new BlockPos(4, 3, 3);
        BlockPos dust = new BlockPos(4, 3, 7);
        List<UniversalPlasticEntity> bridges = new ArrayList<>();
        for (BlockPos lower : List.of(wire, dust)) {
            BlockPos bridge = lower.east();
            helper.setBlock(lower.below(), Blocks.STONE);
            helper.setBlock(bridge, Blocks.SMOOTH_STONE_SLAB.defaultBlockState().setValue(BlockStateProperties.SLAB_TYPE, SlabType.TOP));
            Block block = lower.equals(wire) ? ModBlocks.REDSTONE_WIRE.get() : Blocks.REDSTONE_WIRE;
            helper.setBlock(lower, block);
            helper.setBlock(bridge.above(), block);
            helper.setBlock(lower.west(), Blocks.REDSTONE_BLOCK);
            bridges.add(fullSupport(helper, bridge.east(2).above()));
        }
        helper.startSequence().thenIdle(4).thenExecute(() -> {
            check(helper.getBlockState(wire).getValue(RedstoneWireBlock.EAST) != RedstoneWireBlock.ConnectionType.UP,
                "只有上半砖时导线穿过了不完整侧面");
            for (UniversalPlasticEntity bridge : bridges) {
                bridge.setPos(bridge.position().add(-2, 0, 0));
            }
        }).thenIdle(5).thenExecute(() -> {
            check(helper.getBlockState(wire).getValue(RedstoneWireBlock.EAST) == RedstoneWireBlock.ConnectionType.UP
                && RedstoneWireNetworkManager.getPower(helper.getLevel(), helper.absolutePos(wire.east().above())) > 0,
                "移入完整侧面后已有导线未爬升通电");
            check(helper.getBlockState(dust).getValue(BlockStateProperties.EAST_REDSTONE) == RedstoneSide.UP
                && helper.getBlockState(dust.east().above()).getValue(BlockStateProperties.POWER) > 0,
                "移入完整侧面后红石粉的爬升外观与通电状态不一致");
            for (UniversalPlasticEntity bridge : bridges) {
                bridge.setPos(bridge.position().add(2, 0, 0));
            }
        }).thenIdle(5).thenExecute(() -> {
            check(helper.getBlockState(wire.east().above()).is(ModBlocks.REDSTONE_WIRE.get())
                && helper.getBlockState(wire).getValue(RedstoneWireBlock.EAST) != RedstoneWireBlock.ConnectionType.UP
                && RedstoneWireNetworkManager.getPower(helper.getLevel(), helper.absolutePos(wire.east().above())) == 0,
                "移出完整侧面后仍有支撑的导线没有断开");
            check(helper.getBlockState(dust).getValue(BlockStateProperties.EAST_REDSTONE) != RedstoneSide.UP,
                "移出塑料后红石粉仍显示完整侧面的爬升外观");
        }).thenSucceed();
    }

    private static void clickAttachedSource(ExtendedGameTestHelper helper, Player player, BlockPos relative) {
        BlockPos pos = helper.absolutePos(relative);
        player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
        BlockHitResult hit = new BlockHitResult(Vec3.atCenterOf(pos), Direction.WEST, pos, false);
        check(helper.getBlockState(relative).useWithoutItem(helper.getLevel(), player, hit).consumesAction(),
            "未能触发附着的信号源：" + relative);
    }

    private static void assertAttachedSourcePower(ExtendedGameTestHelper helper, BlockPos relative, int expected) {
        BlockPos center = helper.absolutePos(relative);
        int direct = helper.getLevel().getDirectSignal(center.west(), Direction.WEST);
        int received = RedstoneWireNetworkManager.getPower(helper.getLevel(), center.east());
        check(direct == expected && received == expected,
            "塑料两侧电平错误：" + relative + "，预期 " + expected + "，信号源直供 " + direct + "，导线 " + received);
    }

    private static InteractionResult useOnFace(Player player, UniversalPlasticEntity support, ItemStack stack, Direction face) {
        AABB bounds = support.plasticraft$getCollisionBox().bounds();
        Vec3 normal = face.getUnitVec3();
        final Vec3 hit = bounds.getCenter().add(normal.multiply(bounds.getXsize(), bounds.getYsize(), bounds.getZsize()).scale(0.5));
        player.setItemInHand(InteractionHand.MAIN_HAND, stack);
        player.setXRot(face == Direction.UP ? 90 : face == Direction.DOWN ? -90 : 0);
        if (face.getAxis().isHorizontal()) {
            player.setYRot(face.getOpposite().toYRot());
        }
        return player.interactOn(support, InteractionHand.MAIN_HAND, hit.subtract(support.position()));
    }

    @GameTest(timeoutTicks = 20)
    @EmptyTemplate(value = "11x8x9", floor = true)
    @TestHolder(description = "普通塑料支持放置盔甲架和刷怪蛋，板条箱优先交互并支持潜行放置")
    static void plasticFaceItemInteractions(ExtendedGameTestHelper helper) {
        GameTestPlayer player = helper.makeTickingMockServerPlayerInLevel(GameType.SURVIVAL);
        player.setPos(helper.absoluteVec(new Vec3(5.5, 2, 4.5)));
        BlockPos standPos = new BlockPos(2, 3, 2);
        BlockPos pigPos = new BlockPos(6, 3, 2);
        for (BlockPos pos : List.of(standPos, pigPos)) {
            boolean stand = pos.equals(standPos);
            ItemStack stack = new ItemStack(stand ? Items.ARMOR_STAND : Items.PIG_SPAWN_EGG);
            UniversalPlasticEntity support = fullSupport(helper, pos);
            check(useOnTop(player, support, stack).consumesAction() && stack.isEmpty(), "塑料顶面未消耗物品：" + pos);
            check(helper.getLevel().getEntities(support, new AABB(helper.absolutePos(pos)),
                entity -> entity.getType() == (stand ? EntityTypes.ARMOR_STAND : EntityTypes.PIG)).size() == 1,
                "塑料顶面未生成预期实体：" + pos);
        }
        BlockPos railPos = new BlockPos(8, 3, 5);
        UniversalPlasticEntity railSupport = fullSupport(helper, railPos);
        useOnTop(player, railSupport, new ItemStack(Items.RAIL));
        ItemStack cart = new ItemStack(Items.MINECART);
        check(useOnTop(player, railSupport, cart).consumesAction() && cart.isEmpty()
            && helper.getLevel().getEntities(railSupport, new AABB(helper.absolutePos(railPos)),
                entity -> entity.getType() == EntityTypes.MINECART).size() == 1, "矿车未放在塑料上方的铁轨上");

        BlockPos firePos = new BlockPos(2, 3, 6);
        UniversalPlasticEntity fireSupport = fullSupport(helper, firePos);
        useOnTop(player, fireSupport, new ItemStack(Items.FLINT_AND_STEEL));
        check(helper.getBlockState(firePos).is(Blocks.FIRE), "打火石未点燃塑料顶面的相邻格");

        BlockPos framePos = railSupport.blockPosition().east();
        ItemStack frame = new ItemStack(Items.ITEM_FRAME);
        player.setItemInHand(InteractionHand.MAIN_HAND, frame);
        player.interactOn(railSupport, InteractionHand.MAIN_HAND, new Vec3(0.5, 0.5, 0));
        check(frame.isEmpty() && helper.getLevel().getEntities(railSupport, new AABB(framePos),
            entity -> entity.getType() == EntityTypes.ITEM_FRAME).size() == 1, "展示框未附着在塑料侧面");

        ItemFrame display = helper.getLevel().getEntitiesOfClass(ItemFrame.class, new AABB(framePos)).getFirst();
        railSupport.setPos(railSupport.position().add(0, 0, 0.063));
        check(!display.survives(), "整格塑料横移超限后仍按侧面中心承托展示框");

        UniversalPlasticEntity crate = newMoldedProduct(helper, PlasticMaterial.UNIVERSAL, new BlockPos(4, 2, 6),
            MoldingProductTypes.CRATE_ID, "板条箱");
        check(helper.getLevel().addFreshEntity(crate), "板条箱实体创建失败");
        ItemStack stone = new ItemStack(Items.STONE);
        BlockPos target = crate.placementHit(topFace(crate)).getBlockPos();
        check(useOnTop(player, crate, stone).consumesAction() && stone.getCount() == 1
            && helper.getLevel().isEmptyBlock(target) && crate.getMoldedItemHandler().crateStorage(false).isPresent(),
            "普通右击板条箱未优先打开仓储");
        player.setShiftKeyDown(true);
        check(useOnTop(player, crate, stone).consumesAction() && stone.isEmpty()
            && helper.getLevel().getBlockState(target).is(Blocks.STONE), "潜行右击板条箱未放置方块");
        helper.succeed();
    }

    @GameTest(timeoutTicks = 20)
    @EmptyTemplate(value = "9x7x7", floor = true)
    @TestHolder(description = "黏合后的跨格塑料继续支撑锚点外的红石粉，拆除锚点后只掉落一份")
    static void bondedOverhangSupportsDust(ExtendedGameTestHelper helper) {
        BlockPos anchor = new BlockPos(4, 2, 3);
        BlockPos above = anchor.east().above();
        EditableMoldingModel model = EditableMoldingModel.empty().withElements(List.of(
            MoldingElement.cube("平台", MoldingVec3.ZERO, new MoldingVec3(48, 16, 16))
        ));
        UniversalPlasticEntity source = moldedSupport(helper, anchor.above(), model, PlasticEntityOrientation.DEFAULT);
        BlockState display = source.getDisplayState();
        helper.setBlock(anchor, display.setValue(AbstractPlasticEntityBlock.BONDED, true));
        BlockPos absolute = helper.absolutePos(anchor);
        check(helper.getLevel().getBlockEntity(absolute) instanceof BondedEntityBlockEntity, "黏合平台缺少方块实体");
        BondedEntityBlockEntity bonded = (BondedEntityBlockEntity) helper.getLevel().getBlockEntity(absolute);
        check(bonded.initialize(source, display, Direction.UP, PlasticEntityOrientation.DEFAULT, true), "黏合平台初始化失败");
        source.discard();
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        ItemStack dust = new ItemStack(Items.REDSTONE);
        player.setItemInHand(InteractionHand.MAIN_HAND, dust);
        BlockPos clicked = helper.absolutePos(above.north());
        helper.setBlock(above.north(), Blocks.STONE);
        BlockHitResult hit = new BlockHitResult(Vec3.atCenterOf(clicked).add(0, 0, 0.5), Direction.SOUTH, clicked, false);
        dust.useOn(new UseOnContext(helper.getLevel(), player, InteractionHand.MAIN_HAND, dust, hit));
        check(dust.isEmpty() && helper.getBlockState(above).is(Blocks.REDSTONE_WIRE), "黏合平台伸出锚点的部分未承托红石粉");
        helper.setBlock(anchor, Blocks.AIR);
        check(helper.getBlockState(above).isAir() && redstoneDrops(helper, above) == 1, "移除黏合平台后红石粉未恰好掉落一份");
        helper.succeed();
    }

    private static MoldingElement rotatedCube(String name, MoldingVec3 from, MoldingVec3 to, MoldingVec3 rotation) {
        MoldingElement cube = MoldingElement.cube(name, from, to);
        MoldingTransform transform = new MoldingTransform(MoldingVec3.ZERO, rotation, MoldingVec3.ONE, cube.transform().pivot());
        return new MoldingElement(cube.id(), name, cube.groupId(), from, to, transform, cube.visible(), cube.locked());
    }

    private static UniversalPlasticEntity moldedSupport(
        ExtendedGameTestHelper helper, BlockPos above, EditableMoldingModel model, PlasticEntityOrientation orientation
    ) {
        BakedMoldingModel baked = MoldingModelBaker.bake(model);
        int amount = (baked.analysis().volume() + 3) / 4;
        FluidStack melt = new FluidStack(PlasticraftFluids.UNIVERSAL_PLASTIC_MELT.get(), amount);
        MoldedPlasticData data = MoldedPlasticData.manufacture(model, baked, melt, amount);
        ItemStack stack = PlasticraftBlocks.UNIVERSAL_PLASTIC.asStack();
        MoldedPlasticData.set(stack, data);
        Vec3 target = Vec3.atBottomCenterOf(helper.absolutePos(above));
        UniversalPlasticEntity support = createUniversal(helper, target,
            PlasticraftBlocks.UNIVERSAL_PLASTIC.getDefaultState(), stack, orientation);
        support.setNoGravity(true);
        AABB bounds = support.plasticraft$getCollisionBox().bounds();
        Vec3 currentTop = new Vec3(bounds.getCenter().x, bounds.maxY, bounds.getCenter().z);
        support.setPos(support.position().add(target.subtract(currentTop)));
        return support;
    }

    private static int redstoneDrops(ExtendedGameTestHelper helper, BlockPos pos) {
        return redstoneDrops(helper, new AABB(helper.absolutePos(pos)).inflate(0.25));
    }

    private static int redstoneDrops(ExtendedGameTestHelper helper, AABB area) {
        return helper.getLevel().getEntitiesOfClass(ItemEntity.class, area, item -> item.getItem().is(Items.REDSTONE))
            .stream().mapToInt(item -> item.getItem().getCount()).sum();
    }

    private static UniversalPlasticEntity fullSupport(ExtendedGameTestHelper helper, BlockPos above) {
        UniversalPlasticEntity support = createUniversal(helper, Vec3.atBottomCenterOf(helper.absolutePos(above.below())),
            PlasticraftBlocks.UNIVERSAL_PLASTIC.getDefaultState(), PlasticraftBlocks.UNIVERSAL_PLASTIC.asStack());
        support.setNoGravity(true);
        return support;
    }

    private static InteractionResult useOnTop(Player player, UniversalPlasticEntity support, ItemStack stack) {
        player.setItemInHand(InteractionHand.MAIN_HAND, stack);
        return player.interactOn(support, InteractionHand.MAIN_HAND, topFace(support));
    }

    private static Vec3 topFace(UniversalPlasticEntity support) {
        AABB bounds = support.plasticraft$getCollisionBox().bounds();
        return new Vec3(bounds.getCenter().x, bounds.maxY, bounds.getCenter().z).subtract(support.position());
    }

    private static void placeMelt(ExtendedGameTestHelper helper, BlockPos relativePos, DyeColor color) {
        placeMeltAt(helper, helper.absolutePos(relativePos), color);
    }

    private static void assertMoldedTankRetainsLava(
        ExtendedGameTestHelper helper,
        PlasticMaterial material,
        BlockPos relativePos
    ) {
        UniversalPlasticEntity tank = newMoldedProduct(
            helper,
            material,
            relativePos,
            MoldingProductTypes.TANK_ID,
            "tank"
        );
        check(helper.getLevel().addFreshEntity(tank), "failed to add " + material.key() + " molded tank entity");
        int capacity = tank.getMoldedFluidHandler().getTankCapacity(0);
        int water = capacity / 2;
        check(tank.getMoldedFluidHandler().fill(new FluidStack(Fluids.WATER, water), FluidTransfer.EXECUTE)
                == water,
            material.key() + " molded tank rejected water before lava");
        check(tank.getMoldedFluidHandler().fill(
            new FluidStack(Fluids.LAVA, capacity - water),
            FluidTransfer.EXECUTE
        ) == capacity - water, material.key() + " molded tank reported the wrong lava transfer");
        check(!tank.isRemoved(), material.key() + " molded tank was destroyed by lava");
        check(tank.getMoldedFluidHandler().getFluidInTank(0).is(Fluids.WATER),
            material.key() + " molded tank lost water after filling lava");
        check(tank.getMoldedFluidHandler().getFluidInTank(1).is(Fluids.LAVA),
            material.key() + " molded tank did not retain lava");
    }

    private static void assertBondedMoldedTankRetainsLava(ExtendedGameTestHelper helper, BlockPos relativePos) {
        BlockPos pos = helper.absolutePos(relativePos);
        BlockState fixedState = PlasticraftBlocks.UNIVERSAL_PLASTIC.get().defaultBlockState()
            .setValue(AbstractPlasticEntityBlock.BONDED, true);
        helper.setBlock(relativePos, fixedState);
        check(helper.getLevel().getBlockEntity(pos) instanceof BondedEntityBlockEntity,
            "bonded molded tank block entity was not created");
        BondedEntityBlockEntity bonded = (BondedEntityBlockEntity) helper.getLevel().getBlockEntity(pos);
        UniversalPlasticEntity source = newMoldedProduct(
            helper,
            PlasticMaterial.UNIVERSAL,
            relativePos,
            MoldingProductTypes.TANK_ID,
            "tank"
        );
        check(bonded.initialize(
            source,
            source.getDisplayState(),
            Direction.UP,
            PlasticEntityOrientation.DEFAULT,
            true
        ), "bonded molded tank could not be initialized");

        PlasticraftTestData.FluidsView fluids = PlasticraftTestData.fluids(bonded.getCapabilityFluidHandler());
        check(fluids != null, "bonded molded tank did not expose its fluid handler");
        int capacity = fluids.getTankCapacity(0);
        int water = capacity / 2;
        check(fluids.fill(new FluidStack(Fluids.WATER, water), FluidTransfer.EXECUTE) == water,
            "bonded molded tank rejected water before lava");
        check(fluids.fill(new FluidStack(Fluids.LAVA, capacity - water), FluidTransfer.EXECUTE)
                == capacity - water,
            "bonded molded tank reported the wrong lava transfer");
        bonded.tickFunctionalEntity();
        check(helper.getBlockState(relativePos).is(fixedState.getBlock()), "bonded molded tank was destroyed by lava");
        check(fluids.getFluidInTank(0).is(Fluids.WATER), "bonded molded tank lost water after filling lava");
        check(fluids.getFluidInTank(1).is(Fluids.LAVA), "bonded molded tank did not retain lava");
    }

    private static void assertBondedMoldedCauldronRetainsLava(ExtendedGameTestHelper helper, BlockPos relativePos) {
        BlockPos pos = helper.absolutePos(relativePos);
        BlockState fixedState = PlasticraftBlocks.UNIVERSAL_PLASTIC.get().defaultBlockState()
            .setValue(AbstractPlasticEntityBlock.BONDED, true);
        helper.setBlock(relativePos, fixedState);
        check(helper.getLevel().getBlockEntity(pos) instanceof BondedEntityBlockEntity,
            "bonded molded cauldron block entity was not created");
        BondedEntityBlockEntity bonded = (BondedEntityBlockEntity) helper.getLevel().getBlockEntity(pos);
        UniversalPlasticEntity source = newMoldedProduct(
            helper,
            PlasticMaterial.UNIVERSAL,
            relativePos,
            MoldingProductTypes.CAULDRON_ID,
            "cauldron"
        );
        check(bonded.initialize(
            source,
            source.getDisplayState(),
            Direction.UP,
            PlasticEntityOrientation.DEFAULT,
            true
        ), "bonded molded cauldron could not be initialized");

        PlasticraftTestData.FluidsView fluids = PlasticraftTestData.fluids(bonded.getCapabilityFluidHandler());
        check(fluids != null, "bonded molded cauldron did not expose its fluid handler");
        int amount = Math.min(1000, fluids.getTankCapacity(0));
        check(amount > 0, "bonded molded cauldron had no usable fluid capacity");
        FluidStack lava = new FluidStack(Fluids.LAVA, amount);
        check(fluids.fill(lava, FluidTransfer.SIMULATE) == amount,
            "bonded molded cauldron reported the wrong simulated lava transfer");
        check(fluids.fill(lava, FluidTransfer.EXECUTE) == amount,
            "bonded molded cauldron reported the wrong lava transfer");
        bonded.tickFunctionalEntity();
        check(helper.getBlockState(relativePos).is(fixedState.getBlock()),
            "bonded molded cauldron was destroyed by lava");
        check(fluids.getFluidInTank(0).is(Fluids.LAVA)
                && fluids.getFluidInTank(0).getAmount() == amount,
            "bonded molded cauldron did not retain lava");
    }

    private static void assertHeatSourceDamage(
        ExtendedGameTestHelper helper,
        BlockPos relativeSource,
        BlockState sourceState,
        String sourceName
    ) {
        helper.setBlock(relativeSource, sourceState);
        for (PlasticMaterial material : PlasticMaterial.values()) {
            UniversalPlasticEntity plastic = createPlasticOnHeatSource(helper, material, relativeSource);
            plastic.tick();
            check(plastic.isAlive(), sourceName + " destroyed " + material.key() + " plastic on the first exposure");
            plastic.tick();
            if (material == PlasticMaterial.HEAT_RESISTANT) {
                check(!plastic.isRemoved(), sourceName + " destroyed heat-resistant plastic");
                plastic.discard();
            } else {
                check(plastic.isRemoved(), sourceName + " did not destroy " + material.key() + " plastic");
            }
        }
    }

    private static UniversalPlasticEntity createPlasticOnHeatSource(
        ExtendedGameTestHelper helper,
        PlasticMaterial material,
        BlockPos relativeSource
    ) {
        BlockPos source = helper.absolutePos(relativeSource);
        BlockState sourceState = helper.getLevel().getBlockState(source);
        UniversalPlasticEntity entity = material.createEntity(
            helper.getLevel(),
            new Vec3(source.getX() + 0.5D, source.getY() + 1.0D, source.getZ() + 0.5D),
            material.displayState(DyeColor.WHITE),
            material.productStack(DyeColor.WHITE),
            PlasticEntityOrientation.DEFAULT
        );
        entity.setNoGravity(true);
        double sourceTop = source.getY() + sourceState.getCollisionShape(helper.getLevel(), source).bounds().maxY;
        entity.setPos(entity.getX(), entity.getY() + sourceTop - entity.getBoundingBox().minY, entity.getZ());
        entity.setStartPos(entity.blockPosition());
        check(helper.getLevel().addFreshEntity(entity), "failed to add plastic above " + sourceState.getBlock());
        return entity;
    }

    private static UniversalPlasticEntity newMoldedProduct(
        ExtendedGameTestHelper helper,
        PlasticMaterial material,
        BlockPos relativePos,
        Identifier type,
        String productName
    ) {
        ItemStack stack = MoldedPlasticDemoItemStacks.product(material, type).orElseThrow(
            () -> helper.assertionException(material.key() + " " + productName + " demonstration stack was unavailable")
        );
        MoldedPlasticData data = MoldedPlasticData.get(stack).orElseThrow(
            () -> helper.assertionException(material.key() + " " + productName + " demonstration stack lost molded data")
        );
        UniversalPlasticEntity product = material.createEntity(
            helper.getLevel(),
            data.geometry().placementPosition(helper.absolutePos(relativePos), PlasticEntityOrientation.DEFAULT),
            material.displayState(DyeColor.WHITE),
            stack,
            PlasticEntityOrientation.DEFAULT
        );
        product.setNoGravity(true);
        return product;
    }

    private static void placeMeltAt(ExtendedGameTestHelper helper, BlockPos pos, DyeColor color) {
        helper.getLevel().setBlockAndUpdate(pos, PlasticraftBlocks.UNIVERSAL_PLASTIC_MELT.get().defaultBlockState());
        check(
            helper.getLevel().getBlockEntity(pos) instanceof UniversalPlasticMeltBlockEntity,
            "melt block entity was not created"
        );
        ((UniversalPlasticMeltBlockEntity) helper.getLevel().getBlockEntity(pos)).setColor(color);
    }

    private static UniversalPlasticEntity createUniversal(
        ExtendedGameTestHelper helper,
        Vec3 position,
        BlockState state,
        ItemStack drop
    ) {
        return createUniversal(helper, position, state, drop, PlasticEntityOrientation.DEFAULT);
    }

    private static UniversalPlasticEntity createUniversal(
        ExtendedGameTestHelper helper,
        Vec3 position,
        BlockState state,
        ItemStack drop,
        PlasticEntityOrientation orientation
    ) {
        UniversalPlasticEntity entity = new UniversalPlasticEntity(
            PlasticraftEntities.UNIVERSAL_PLASTIC.get(),
            helper.getLevel(),
            position,
            state,
            drop,
            orientation
        );
        check(helper.getLevel().addFreshEntity(entity), "failed to add universal plastic entity");
        return entity;
    }

    private static UniversalPlasticEntity assertCooledProduct(
        ExtendedGameTestHelper helper,
        BlockPos pos,
        PlasticMaterial material,
        DyeColor color
    ) {
        check(
            !helper.getLevel().getBlockState(pos).is(material.meltBlock()),
            material.key() + " cooling left the melt block in place"
        );
        List<UniversalPlasticEntity> products = helper.getLevel().getEntitiesOfClass(
            UniversalPlasticEntity.class,
            new AABB(pos).inflate(0.25D),
            entity -> entity.getType() == material.entityType()
        );
        check(products.size() == 1, material.key() + " cooling did not create exactly one product entity");
        UniversalPlasticEntity product = products.getFirst();
        check(product.getDisplayState().is(material.productBlock()), material.key() + " cooling used the wrong block");
        check(
            product.getDisplayState().getValue(DyeableMaterial.COLOR) == color,
            material.key() + " cooling lost the display colour"
        );
        ItemStack drop = product.getDropStack();
        check(drop.is(material.productBlock().asItem()), material.key() + " cooled product used the wrong drop item");
        check(
            PlasticItemData.getMaterial(drop).equals(material.key()),
            material.key() + " cooled product lost its material key"
        );
        check(PlasticMeltColor.get(drop) == color, material.key() + " cooled product lost its item colour");
        MoldedPlasticData data = MoldedPlasticData.get(drop).orElseThrow(() ->
            helper.assertionException(material.key() + " cooled product has no molded data")
        );
        check(data.material().getFluid() == material.melt(), material.key() + " cooled product used the wrong melt");
        check(
            PlasticMeltColor.get(data.material()) == color,
            material.key() + " cooled product lost its molded colour"
        );
        AABB bounds = data.surfaceBounds();
        check(close(bounds.getXsize(), 1.0D), material.key() + " cooled product width is not 16 px");
        check(close(bounds.getYsize(), 0.875D), material.key() + " cooled product height is not 14 px");
        check(close(bounds.getZsize(), 1.0D), material.key() + " cooled product length is not 16 px");
        AABB collision = product.plasticraft$getCollisionBox().bounds();
        check(close(collision.getXsize(), 1.0D), material.key() + " cooled collision width is not 16 px");
        check(close(collision.getYsize(), 0.875D), material.key() + " cooled collision height is not 14 px");
        check(close(collision.getZsize(), 1.0D), material.key() + " cooled collision length is not 16 px");
        return product;
    }

    private static void assertNoGranules(ExtendedGameTestHelper helper) {
        AABB bounds = new AABB(
            helper.absoluteVec(Vec3.ZERO),
            helper.absoluteVec(new Vec3(11.0D, 8.0D, 11.0D))
        );
        int granules = helper.getLevel().getEntitiesOfClass(
            ItemEntity.class,
            bounds,
            item -> PlasticMaterial.fromGranule(item.getItem()).isPresent()
        ).stream().mapToInt(item -> item.getItem().getCount()).sum();
        check(granules == 0, "world solidification produced " + granules + " plastic granules");
    }

    private static ItemStack findInventoryStack(Player player, Item item) {
        for (int slot = 0; slot < player.getInventory().getContainerSize(); slot++) {
            ItemStack stack = player.getInventory().getItem(slot);
            if (stack.is(item)) return stack;
        }
        return ItemStack.EMPTY;
    }

    private static boolean close(double first, double second) {
        return Math.abs(first - second) <= EPSILON;
    }

    private static boolean contains(AABB outer, AABB inner) {
        return inner.minX >= outer.minX - EPSILON
            && inner.minY >= outer.minY - EPSILON
            && inner.minZ >= outer.minZ - EPSILON
            && inner.maxX <= outer.maxX + EPSILON
            && inner.maxY <= outer.maxY + EPSILON
            && inner.maxZ <= outer.maxZ + EPSILON;
    }

    private static boolean sameBounds(AABB first, AABB second) {
        return close(first.minX, second.minX)
            && close(first.minY, second.minY)
            && close(first.minZ, second.minZ)
            && close(first.maxX, second.maxX)
            && close(first.maxY, second.maxY)
            && close(first.maxZ, second.maxZ);
    }

    private static double attachmentContact(AABB bounds, Direction attachmentFace) {
        return switch (attachmentFace) {
            case DOWN -> bounds.maxY;
            case UP -> bounds.minY;
            case NORTH -> bounds.maxZ;
            case SOUTH -> bounds.minZ;
            case WEST -> bounds.maxX;
            case EAST -> bounds.minX;
        };
    }

    private static double clickedFaceCoordinate(BlockPos clicked, Direction face) {
        return switch (face) {
            case DOWN -> clicked.getY();
            case UP -> clicked.getY() + 1.0D;
            case NORTH -> clicked.getZ();
            case SOUTH -> clicked.getZ() + 1.0D;
            case WEST -> clicked.getX();
            case EAST -> clicked.getX() + 1.0D;
        };
    }

    private static void check(boolean condition, String message) {
        if (!condition) throw new PlasticraftTestFailure(message);
    }
}
