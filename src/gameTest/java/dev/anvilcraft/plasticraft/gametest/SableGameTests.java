package dev.anvilcraft.plasticraft.gametest;

import dev.anvilcraft.plasticraft.block.AbstractPlasticEntityBlock;
import dev.anvilcraft.plasticraft.block.entity.BondedEntityBlockEntity;
import dev.anvilcraft.plasticraft.button.ButtonCap;
import dev.anvilcraft.plasticraft.button.ButtonCaps;
import dev.anvilcraft.plasticraft.compat.sable.SablePlacement;
import dev.anvilcraft.plasticraft.entity.PlasticEntityOrientation;
import dev.anvilcraft.plasticraft.entity.UniversalPlasticEntity;
import dev.anvilcraft.plasticraft.entity.collision.BondedPlasticShapeIndex;
import dev.anvilcraft.plasticraft.init.PlasticraftDataComponents;
import dev.anvilcraft.plasticraft.init.item.PlasticraftItems;
import dev.anvilcraft.plasticraft.material.PlasticMaterial;
import dev.anvilcraft.plasticraft.molding.imprint.EntityStickerTarget;
import dev.anvilcraft.plasticraft.molding.imprint.ImprintPattern;
import dev.anvilcraft.plasticraft.molding.model.EditableMoldingModel;
import dev.anvilcraft.plasticraft.molding.model.MoldingElement;
import dev.anvilcraft.plasticraft.molding.model.MoldingVec3;
import dev.anvilcraft.plasticraft.molding.type.MoldingBottleCap;
import dev.anvilcraft.plasticraft.network.SwitchPlacedButtonPacket;
import dev.dubhe.anvilcraft.block.BigRedButtonBlock;
import dev.dubhe.anvilcraft.block.entity.BigRedButtonBlockEntity;
import dev.dubhe.anvilcraft.init.block.ModBlocks;
import dev.ryanhcode.sable.api.SubLevelAssemblyHelper;
import dev.ryanhcode.sable.Sable;
import dev.ryanhcode.sable.companion.math.BoundingBox3d;
import dev.ryanhcode.sable.api.sublevel.ServerSubLevelContainer;
import dev.ryanhcode.sable.api.sublevel.SubLevelContainer;
import dev.ryanhcode.sable.companion.math.BoundingBox3i;
import dev.ryanhcode.sable.sublevel.ServerSubLevel;
import dev.ryanhcode.sable.sublevel.storage.SubLevelRemovalReason;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.entity.projectile.Snowball;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.Shapes;
import net.neoforged.testframework.annotation.TestHolder;
import net.neoforged.testframework.gametest.EmptyTemplate;
import net.neoforged.testframework.gametest.ExtendedGameTestHelper;
import org.joml.Quaterniond;

import java.util.List;
import java.util.Objects;
import java.util.Comparator;

/**
 * 用真实船体验证主世界与子世界之间的放置和命中。
 * 每次组装独立成批，避免同刻拆船后复用地块时，区块缓存仍指向上一艘船。
 */
public final class SableGameTests {
    private SableGameTests() {
    }

    @GameTest(batch = "sable_frame_placement", timeoutTicks = 20)
    @EmptyTemplate(value = "12x11x12", floor = true)
    @TestHolder(description = "甲板转动后，石块仍能填入门框空洞且不能穿过框边")
    static void sableFramePlacement(ExtendedGameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos base = helper.absolutePos(new BlockPos(5, 4, 5));
        Player player = helper.makeMockPlayer(GameType.CREATIVE);
        player.setPos(Vec3.atBottomCenterOf(base.north(3)));
        EditableMoldingModel frameModel = EditableMoldingModel.empty().withElements(List.of(
            MoldingElement.cube("左", MoldingVec3.ZERO, new MoldingVec3(4, 32, 16)),
            MoldingElement.cube("右", new MoldingVec3(28, 0, 0), new MoldingVec3(32, 32, 16)),
            MoldingElement.cube("顶", new MoldingVec3(4, 28, 0), new MoldingVec3(28, 32, 16))
        ));
        try (Ship ship = assemble(level, base)) {
            BlockPos deck = ship.origin();
            UniversalPlasticEntity frame = PlasticConvexCollisionGameTests.createDynamicPlastic(
                helper, new Vec3(5.5, 5, 5.5), frameModel
            );
            for (int angle : List.of(0, 45)) {
                ship.rotate(angle);
                Vec3 center = ship.toWorld(deck.above().getCenter());
                AABB bounds = frame.getBoundingBox();
                frame.setPos(frame.position().add(center.x - bounds.getCenter().x,
                    center.y - 0.5 - bounds.minY, center.z - bounds.getCenter().z));
                if (!place(player, deck, new ItemStack(Items.STONE)) || !level.getBlockState(deck.above()).is(Blocks.STONE)) {
                    throw new GameTestAssertException(angle + " 度甲板拒绝填入框中空洞 " + frameStatus(level, deck, ship, frame));
                }
                Vec3 afterPlacement = ship.toWorld(deck.above().getCenter());
                check(level.removeBlock(deck.above(), false) && level.getBlockState(deck.above()).isAir(),
                    "未能移除洞中石块");
                Vec3 afterRemoval = ship.toWorld(deck.above().getCenter());
                // 添加或移除甲板上的石块会重算船的质心。按移除后的姿态把一根框边移到石块中心。
                var leftPost = frame.plasticraft$getCollisionBox().convexComponents().stream()
                    .min(Comparator.comparingDouble(part -> part.bounds().getCenter().x)).orElseThrow();
                frame.setPos(frame.position().add(afterRemoval.subtract(leftPost.bounds().getCenter())));
                check(frame.plasticraft$getCollisionBox().convexComponents().stream().anyMatch(part -> part.contains(afterRemoval, 1e-6)),
                    "测试石块的中心未进入塑料框的实心部分");
                AABB queryBounds = new AABB(deck.above());
                AABB worldBounds = new BoundingBox3d(queryBounds).transform(ship.level.logicalPose(), new BoundingBox3d()).toMojang();
                if (!level.getEntities((Entity) null, worldBounds).contains(frame)) {
                    throw new GameTestAssertException("测试世界在甲板位置尚未登记门框实体 " + frameStatus(level, deck, ship, frame));
                }
                boolean placedIntoEdge = place(player, deck, new ItemStack(Items.STONE));
                if (placedIntoEdge || !level.getBlockState(deck.above()).isAir()) {
                    throw new GameTestAssertException(angle + " 度甲板允许石块穿过框边，初始=" + center + " 放入后=" + afterPlacement
                        + " 移除后=" + afterRemoval + " 放置=" + placedIntoEdge + " " + frameStatus(level, deck, ship, frame));
                }
            }
        }
        helper.succeed();
    }

    private static String frameStatus(ServerLevel level, BlockPos deck, Ship ship, UniversalPlasticEntity frame) {
        var cell = new AABB(deck.above());
        var query = Shapes.create(cell);
        var pose = ship.level.logicalPose();
        var world = new BoundingBox3d(cell).transform(pose, new BoundingBox3d()).toMojang();
        var expanded = new BoundingBox3d(frame.getBoundingBox().inflate(1.5));
        boolean shipNear = false;
        for (var intersecting : Sable.HELPER.getAllIntersecting(level, expanded)) {
            shipNear |= intersecting == ship.level;
        }
        return "甲板=" + deck + " 世界中心=" + ship.toWorld(cell.getCenter()) + " 世界盒=" + world
            + " 框盒=" + frame.getBoundingBox() + " 实体=" + frame.getId() + " 建筑障碍=" + frame.blocksBuilding
            + " 局部候选=" + level.getEntities((Entity) null, cell).stream().map(Entity::getId).toList()
            + " 世界候选=" + level.getEntities((Entity) null, world).stream().map(Entity::getId).toList()
            + " 船与框相邻=" + shipNear + " 结构匹配=" + (Sable.HELPER.getContaining(level, cell.getCenter()) == ship.level)
            + " 凸形相交=" + SablePlacement.intersects(query, frame, frame)
            + " 阻挡=" + !level.isUnobstructed(null, query);
    }

    @GameTest(batch = "sable_deck_rejects_overlapping_plastic", timeoutTicks = 20)
    @EmptyTemplate(value = "10x8x10", floor = true)
    @TestHolder(description = "甲板同一位置不能连续放下两个塑料实体")
    static void sableDeckRejectsOverlappingPlastic(ExtendedGameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos base = helper.absolutePos(new BlockPos(5, 3, 5));
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        player.setPos(Vec3.atBottomCenterOf(base.north(3)));
        try (Ship ship = assemble(level, base)) {
            BlockPos deck = ship.origin();
            Vec3 position = ship.toWorld(Vec3.atBottomCenterOf(deck.above()));
            ItemStack first = PlasticMaterial.UNIVERSAL.productStack(DyeColor.WHITE);
            ItemStack second = first.copy();
            check(place(player, deck, first), "甲板上的首次放置失败");
            check(!place(player, deck, second) && !second.isEmpty(), "重复放置塑料成功或消耗了物品");
            var placed = level.getEntitiesOfClass(UniversalPlasticEntity.class, new AABB(position, position).inflate(0.4));
            check(placed.size() == 1 && placed.getFirst().position().distanceTo(position) < 0.01,
                "甲板上没有唯一的塑料实体");
        }
        helper.succeed();
    }

    @GameTest(batch = "sable_projectile_hits_world_plastic", timeoutTicks = 20)
    @EmptyTemplate(value = "12x11x12", floor = true)
    @TestHolder(description = "从转动甲板发射的投射物能命中主世界的塑料实体表面")
    static void sableProjectileHitsWorldPlastic(ExtendedGameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        try (Ship ship = assemble(level, helper.absolutePos(new BlockPos(5, 4, 5)))) {
            ship.rotate(45);
            Vec3 start = ship.origin().above().getCenter();
            Vec3 end = start.add(3, 0, 0);
            UniversalPlasticEntity target = PlasticConvexCollisionGameTests.createDynamicPlastic(
                helper, new Vec3(5.5, 5, 5.5), PlasticConvexCollisionGameTests.cubeModel(16)
            );
            Vec3 center = ship.toWorld(start.lerp(end, 0.5));
            target.setPos(target.position().add(center.subtract(target.getBoundingBox().getCenter())));
            var projectile = new Snowball(EntityType.SNOWBALL, level);
            projectile.setPos(start);
            var hit = ProjectileUtil.getEntityHitResult(level, projectile, start, end, new AABB(start, end).inflate(1),
                entity -> entity == target, 0);
            check(hit != null && hit.getEntity() == target
                && hit.getLocation().distanceTo(center) > 0.4
                && hit.getLocation().distanceTo(center) < 0.8, "船上的射线未命中世界塑料的真实表面");
        }
        helper.succeed();
    }

    @GameTest(batch = "sable_front_occlusion", timeoutTicks = 20)
    @EmptyTemplate(value = "12x13x12", floor = true)
    @TestHolder(description = "射线优先命中前方船体石块，不会穿透并选中后方主世界的粘合塑料")
    static void sableFrontOcclusion(ExtendedGameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        var slope = PlasticConvexCollisionGameTests.createBondedSlope(helper, new BlockPos(5, 3, 5));
        AABB bounds = slope.collisionShape().bounds();
        BlockPos front = BlockPos.containing(bounds.getCenter()).above(2);
        Vec3 from = front.getCenter().add(0, 1, 0);
        Vec3 to = new Vec3(from.x, bounds.minY - 0.1, from.z);
        var projectile = new Snowball(EntityType.SNOWBALL, level);
        try (Ship ship = assemble(level, front)) {
            for (var mode : List.of(ClipContext.Block.OUTLINE, ClipContext.Block.COLLIDER)) {
                var hit = level.clip(new ClipContext(from, to, mode, ClipContext.Fluid.NONE, projectile));
                check(hit.getType() == HitResult.Type.BLOCK && hit.getBlockPos().equals(ship.origin()),
                    mode + " 未被前方船体遮挡");
            }
        }
        helper.succeed();
    }

    @GameTest(batch = "sable_mounted_cap", timeoutTicks = 20)
    @EmptyTemplate(value = "12x11x12", floor = true)
    @TestHolder(description = "从主世界可以命中甲板上的按钮瓶盖")
    static void sableMountedCap(ExtendedGameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        var projectile = new Snowball(EntityType.SNOWBALL, level);
        try (Ship ship = assemble(level, helper.absolutePos(new BlockPos(5, 4, 5)))) {
            BlockPos pos = ship.origin().above();
            level.setBlockAndUpdate(pos, ModBlocks.BIG_RED_BUTTON.getDefaultState().setValue(BigRedButtonBlock.FACING, Direction.UP));
            var button = (BigRedButtonBlockEntity) level.getBlockEntity(pos);
            ButtonCaps.set(button, ButtonCap.BASE, null, PlasticConvexCollisionGameTests.bottleCap(MoldingBottleCap.defaultModel()));
            ship.level.updateBoundingBox();
            Vec3 center = ship.toWorld(pos.getCenter());
            for (var mode : List.of(ClipContext.Block.OUTLINE, ClipContext.Block.COLLIDER)) {
                var hit = level.clip(new ClipContext(center.add(0, 1, 0), center.add(0, -1, 0),
                    mode, ClipContext.Fluid.NONE, projectile));
                check(hit.getType() == HitResult.Type.BLOCK && hit.getBlockPos().equals(pos)
                    && hit.getLocation().distanceTo(pos.getCenter()) < 0.001, mode + " 未命中船上的盖面");
            }
            Player player = helper.makeMockPlayer(GameType.SURVIVAL);
            player.setPos(center.add(0, 2, 0));
            BlockPos obstruction = BlockPos.containing(center).above(2);
            var remove = new SwitchPlacedButtonPacket(pos, pos.getCenter(), false);
            level.setBlockAndUpdate(obstruction, Blocks.STONE.defaultBlockState());
            remove.handleOnServer(player);
            check(!ButtonCaps.isBare(button.components()), "服务器允许穿过主世界遮挡拆卸船上瓶盖");
            level.removeBlock(obstruction, false);
            remove.handleOnServer(player);
            check(ButtonCaps.isBare(button.components()), "服务器拒绝拆卸近处船上的瓶盖");
        }
        helper.succeed();
    }

    @GameTest(batch = "sable_bonded_projectile", timeoutTicks = 20)
    @EmptyTemplate(value = "12x11x12", floor = true)
    @TestHolder(description = "从主世界投掷的雪球在甲板上的实心粘合塑料表面停止")
    static void sableBondedProjectile(ExtendedGameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        var product = PlasticConvexCollisionGameTests.createDynamicPlastic(
            helper, new Vec3(3.5, 5, 3.5), PlasticConvexCollisionGameTests.cubeModel(16)
        );
        var state = product.getDisplayState();
        try (Ship ship = assemble(level, helper.absolutePos(new BlockPos(5, 4, 5)))) {
            BlockPos pos = ship.origin().above();
            level.setBlockAndUpdate(pos, state.setValue(AbstractPlasticEntityBlock.BONDED, true));
            var bonded = (BondedEntityBlockEntity) level.getBlockEntity(pos);
            check(bonded != null && bonded.initialize(product, state, Direction.UP, PlasticEntityOrientation.DEFAULT, true),
                "未能在甲板上粘合塑料");
            product.discard();
            ship.level.updateBoundingBox();
            var entry = Objects.requireNonNull(BondedPlasticShapeIndex.entryAt(level, pos));
            Vec3 center = ship.toWorld(entry.collisionShape().bounds().getCenter());
            var ball = new Snowball(EntityType.SNOWBALL, level);
            ball.setNoGravity(true);
            ball.setPos(center.add(0, 1, 0));
            check(level.addFreshEntity(ball), "未能在主世界生成雪球");
            ball.setDeltaMovement(0, -1.2, 0);
            var hit = level.clip(new ClipContext(ball.position(), ball.position().add(ball.getDeltaMovement()),
                ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, ball));
            check(hit.getType() == HitResult.Type.BLOCK && hit.getBlockPos().equals(pos),
                "雪球射线未返回船上塑料的位置，实际命中 " + hit);
            ball.tick();
            check(ball.isRemoved(), "雪球进入了船上粘合塑料内部");
        }
        helper.succeed();
    }

    @GameTest(batch = "sable_bonded_sticker", timeoutTicks = 20)
    @EmptyTemplate(value = "12x12x12", floor = true)
    @TestHolder(description = "玩家可在转动甲板上的粘合塑料表面贴纸和刮除，主世界遮挡时保留贴纸")
    static void sableBondedSticker(ExtendedGameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        var product = PlasticConvexCollisionGameTests.createDynamicPlastic(
            helper, new Vec3(3.5, 5, 3.5), PlasticConvexCollisionGameTests.cubeModel(16)
        );
        var state = product.getDisplayState();
        var hand = InteractionHand.MAIN_HAND;
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        try (Ship ship = assemble(level, helper.absolutePos(new BlockPos(5, 4, 5)))) {
            BlockPos pos = ship.origin().above();
            level.setBlockAndUpdate(pos, state.setValue(AbstractPlasticEntityBlock.BONDED, true));
            var bonded = (BondedEntityBlockEntity) level.getBlockEntity(pos);
            check(bonded != null && bonded.initialize(product, state, Direction.UP, PlasticEntityOrientation.DEFAULT, true),
                "未能初始化甲板上的贴纸宿主");
            product.discard();
            ship.rotate(45);
            var target = new EntityStickerTarget((UniversalPlasticEntity) bonded.getOrCreateRenderEntity(), bonded);
            Vec3 center = ship.toWorld(pos.getCenter());
            player.setPos(center.add(0, 2, 0));
            player.setXRot(90);
            ItemStack sticker = PlasticraftItems.PLASTIC_STICKER.asStack();
            sticker.set(PlasticraftDataComponents.IMPRINT_PATTERN.get(), new ImprintPattern(1, 1, new int[]{-1}));
            player.setItemInHand(hand, sticker);
            BlockPos obstacle = BlockPos.containing(center).above(2);
            level.setBlockAndUpdate(obstacle, Blocks.STONE.defaultBlockState());
            check(!target.use(player, hand, 0, 0, false) && !sticker.isEmpty() && target.entity().stickers().isEmpty(),
                "贴纸穿过主世界的石块贴到了船上");
            level.removeBlock(obstacle, false);
            check(target.use(player, hand, 0, 0, false) && sticker.isEmpty() && target.entity().stickers().size() == 1,
                "近处甲板上的粘合塑料无法贴纸");
            player.setItemInHand(hand, new ItemStack(Items.IRON_AXE));
            check(target.use(player, hand, 0, 0, false) && target.entity().stickers().isEmpty(), "斧头无法刮除船上的贴纸");
        }
        helper.succeed();
    }

    private static boolean place(Player player, BlockPos base, ItemStack stack) {
        player.setItemInHand(InteractionHand.MAIN_HAND, stack);
        var hit = new BlockHitResult(Vec3.atBottomCenterOf(base.above()), Direction.UP, base, false);
        return stack.useOn(new UseOnContext(player, InteractionHand.MAIN_HAND, hit)).consumesAction();
    }

    private static Ship assemble(ServerLevel level, BlockPos pos) {
        level.setBlockAndUpdate(pos, Blocks.STONE.defaultBlockState());
        var bounds = new BoundingBox3i(pos.getX(), pos.getY(), pos.getZ(), pos.getX(), pos.getY(), pos.getZ());
        var ship = SubLevelAssemblyHelper.assembleBlocks(level, pos, List.of(pos), bounds);
        ship.updateBoundingBox();
        return new Ship(Objects.requireNonNull(SubLevelContainer.getContainer(level)), ship);
    }

    private static void check(boolean condition, String message) {
        if (!condition) {
            throw new GameTestAssertException(message);
        }
    }

    private record Ship(ServerSubLevelContainer container, ServerSubLevel level) implements AutoCloseable {
        BlockPos origin() {
            return level.getPlot().getCenterBlock();
        }

        Vec3 toWorld(Vec3 local) {
            return level.logicalPose().transformPosition(local);
        }

        void rotate(int degrees) {
            var pose = level.logicalPose();
            pose.orientation().set(new Quaterniond().rotateY(Math.toRadians(degrees)));
            container.physicsSystem().getPhysicsHandle(level).teleport(pose.position(), pose.orientation());
            level.updateLastPose();
            level.updateBoundingBox();
        }

        @Override
        public void close() {
            if (!level.isRemoved()) {
                container.removeSubLevel(level, SubLevelRemovalReason.REMOVED);
            }
        }
    }
}
