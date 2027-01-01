package dev.anvilcraft.plasticraft.gametest;

import dev.anvilcraft.plasticraft.AnvilcraftPlasticraft;
import dev.anvilcraft.plasticraft.block.AbstractPlasticEntityBlock;
import dev.anvilcraft.plasticraft.block.BondedFallingBlocks;
import dev.anvilcraft.plasticraft.block.entity.BondedEntityBlockEntity;
import dev.anvilcraft.plasticraft.entity.MoldedPlasticCauldronState;
import dev.anvilcraft.plasticraft.entity.PlasticEntityOrientation;
import dev.anvilcraft.plasticraft.entity.HardenedResinCrateEntity;
import dev.anvilcraft.plasticraft.entity.UniversalPlasticEntity;
import dev.anvilcraft.plasticraft.entity.adhesive.AdhesiveBondingService;
import dev.anvilcraft.plasticraft.fluid.FluidTransfer;
import dev.anvilcraft.plasticraft.init.PlasticraftDataComponents;
import dev.anvilcraft.plasticraft.init.block.PlasticraftBlocks;
import dev.anvilcraft.plasticraft.init.block.PlasticraftFluids;
import dev.anvilcraft.plasticraft.init.entity.PlasticraftEntities;
import dev.anvilcraft.plasticraft.init.item.PlasticraftItems;
import dev.anvilcraft.plasticraft.inventory.InventoryWindowSession;
import dev.anvilcraft.plasticraft.item.AbstractPlasticEntityItem;
import dev.anvilcraft.plasticraft.item.MoldedPlasticDemoItemStacks;
import dev.anvilcraft.plasticraft.item.PlasticItemData;
import dev.anvilcraft.plasticraft.item.PlasticMeltColor;
import dev.anvilcraft.plasticraft.material.PlasticMaterial;
import dev.anvilcraft.plasticraft.molding.bake.MoldingAnvilShapeAnalysis;
import dev.anvilcraft.plasticraft.molding.bake.MoldingAnvilShapeAnalyzer;
import dev.anvilcraft.plasticraft.molding.bake.MoldingBarrierFace;
import dev.anvilcraft.plasticraft.molding.bake.MoldingCauldronShapeAnalysis;
import dev.anvilcraft.plasticraft.molding.bake.MoldingCauldronShapeAnalyzer;
import dev.anvilcraft.plasticraft.molding.bake.MoldingFaceDirection;
import dev.anvilcraft.plasticraft.molding.bake.MoldingFunctionalAnalysis;
import dev.anvilcraft.plasticraft.molding.bake.MoldingModelBaker;
import dev.anvilcraft.plasticraft.molding.bake.MoldingQuad;
import dev.anvilcraft.plasticraft.molding.bake.MoldingShellAnalyzer;
import dev.anvilcraft.plasticraft.molding.bake.MoldingVolumeMask;
import dev.anvilcraft.plasticraft.molding.imprint.EntitySticker;
import dev.anvilcraft.plasticraft.molding.imprint.EntityStickerTarget;
import dev.anvilcraft.plasticraft.molding.imprint.ImprintPattern;
import dev.anvilcraft.plasticraft.molding.imprint.ImprintPlacement;
import dev.anvilcraft.plasticraft.molding.imprint.ImprintTile;
import dev.anvilcraft.plasticraft.molding.imprint.ImprintedSurfaces;
import dev.anvilcraft.plasticraft.molding.model.EditableMoldingModel;
import dev.anvilcraft.plasticraft.molding.model.MoldingCommand;
import dev.anvilcraft.plasticraft.molding.model.MoldingElement;
import dev.anvilcraft.plasticraft.molding.model.MoldingTransform;
import dev.anvilcraft.plasticraft.molding.model.MoldingVec3;
import dev.anvilcraft.plasticraft.molding.product.MoldedPlasticContentSummary;
import dev.anvilcraft.plasticraft.molding.product.MoldedPlasticContents;
import dev.anvilcraft.plasticraft.molding.product.MoldedPlasticData;
import dev.anvilcraft.plasticraft.molding.product.MoldedPlasticFluidHandler;
import dev.anvilcraft.plasticraft.molding.product.MoldedPlasticItemHandler;
import dev.anvilcraft.plasticraft.molding.product.MoldedTankFluidGeometry;
import dev.anvilcraft.plasticraft.molding.product.PlasticCauldronLayout;
import dev.anvilcraft.plasticraft.molding.product.storage.CrateTerminals;
import dev.anvilcraft.plasticraft.molding.product.storage.InventoryCrateAccess;
import dev.anvilcraft.plasticraft.molding.product.storage.MoldedPlasticCrateAccess;
import dev.anvilcraft.plasticraft.molding.product.storage.MoldedPlasticCrateStorage;
import dev.anvilcraft.plasticraft.molding.product.storage.MoldedPlasticStorageHandle;
import dev.anvilcraft.plasticraft.molding.product.storage.PlasticraftStorages;
import dev.anvilcraft.plasticraft.molding.type.MoldingBottleCap;
import dev.anvilcraft.plasticraft.molding.type.MoldingProductPreview;
import dev.anvilcraft.plasticraft.molding.type.MoldingProductTypes;
import dev.anvilcraft.plasticraft.molding.type.MoldingTypeValidation;
import dev.anvilcraft.plasticraft.network.EntityStickerPacket;
import dev.anvilcraft.plasticraft.network.ImprintRotationPacket;
import dev.dubhe.anvilcraft.AnvilCraft;
import dev.dubhe.anvilcraft.api.TerminalSessions;
import dev.dubhe.anvilcraft.block.entity.storage.CrateBlockEntity;
import dev.dubhe.anvilcraft.block.logistics.chute.ChuteBlock;
import dev.dubhe.anvilcraft.block.logistics.chute.SimpleChuteBlock;
import dev.dubhe.anvilcraft.init.ModAttributes;
import dev.dubhe.anvilcraft.init.block.ModBlocks;
import dev.dubhe.anvilcraft.init.block.ModFluids;
import dev.dubhe.anvilcraft.init.item.ModComponents;
import dev.dubhe.anvilcraft.init.item.ModItems;
import dev.dubhe.anvilcraft.inventory.PocketSlot;
import dev.dubhe.anvilcraft.item.property.component.TerminalBinding;
import dev.dubhe.anvilcraft.rpc.StorageInput;
import dev.dubhe.anvilcraft.rpc.StorageServerStub;
import dev.dubhe.anvilcraft.saved.setting.PlayerSettings;
import dev.dubhe.anvilcraft.saved.storage.BaseStorage;
import dev.dubhe.anvilcraft.saved.storage.CrateStorage;
import dev.dubhe.anvilcraft.saved.storage.ShulkerContainerStorage;
import dev.dubhe.anvilcraft.saved.storage.Storages;
import io.netty.buffer.Unpooled;
import it.unimi.dsi.fastutil.ints.IntList;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.state.properties.SlabType;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.network.connection.ConnectionType;
import net.neoforged.neoforge.network.handling.ServerPayloadContext;
import net.neoforged.neoforge.transfer.ResourceHandlerUtil;
import net.neoforged.neoforge.transfer.access.ItemAccess;
import net.neoforged.neoforge.transfer.fluid.FluidResource;
import net.neoforged.neoforge.transfer.fluid.FluidStacksResourceHandler;
import net.neoforged.neoforge.transfer.item.ItemResource;
import net.neoforged.neoforge.transfer.item.ItemStacksResourceHandler;
import net.neoforged.neoforge.transfer.item.ItemUtil;
import net.neoforged.neoforge.transfer.transaction.Transaction;
import net.neoforged.testframework.annotation.TestHolder;
import net.neoforged.testframework.gametest.EmptyTemplate;
import net.neoforged.testframework.gametest.ExtendedGameTestHelper;
import net.neoforged.testframework.gametest.GameTest;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/** TODO-06 功能类型、容量派生和无菜单能力的服务端回归测试。 */
public final class MoldingProductGameTests {
    private MoldingProductGameTests() {
    }

    @GameTest(timeoutTicks = 30)
    @EmptyTemplate(value = "6x5x5", floor = true)
    @TestHolder(description = "完整墙纸跨过凹面后支撑红石粉，破坏宿主会移除延伸部分")
    static void wallpaperSupportsDust(ExtendedGameTestHelper helper) {
        var level = helper.getLevel();
        BlockPos pos = helper.absolutePos(new BlockPos(2, 2, 2));
        level.setBlockAndUpdate(pos, Blocks.CAULDRON.defaultBlockState());
        var wire = Blocks.REDSTONE_WIRE.defaultBlockState();
        var hit = new BlockHitResult(Vec3.atLowerCornerOf(pos).add(0.95, 1, 0.5), Direction.UP, pos, false);
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        int[] pixels = new int[40 * 16];
        Arrays.fill(pixels, -1);
        pixels[8 * 40 + 8] = 0;
        helper.assertTrue(useSheet(player, hit, PlasticraftItems.PLASTIC_WALLPAPER.asStack(), 40, 16, pixels), "带孔墙纸未能铺在锅沿");
        helper.assertTrue(!wire.canSurvive(level, pos.above()), "有孔的墙纸错误地支撑了红石粉");
        level.removeBlock(pos, false);
        level.setBlockAndUpdate(pos, Blocks.CAULDRON.defaultBlockState());
        pixels[8 * 40 + 8] = -1;
        ItemStack blueSheet = PlasticraftItems.PLASTIC_WALLPAPER.asStack();
        PlasticItemData.setMaterial(blueSheet, PlasticMaterial.ENGINEERING.key());
        PlasticMeltColor.set(blueSheet, DyeColor.BLUE);
        helper.assertTrue(useSheet(player, hit, blueSheet, 40, 16, pixels), "完整墙纸未能跨格铺在锅沿");
        var attached = ImprintedSurfaces.get(level, pos);
        if (attached == null) {
            throw helper.assertionException("完整墙纸未写入宿主");
        }
        var reloaded = ImprintedSurfaces.CODEC.encodeStart(NbtOps.INSTANCE, attached)
            .flatMap(tag -> ImprintedSurfaces.CODEC.parse(NbtOps.INSTANCE, tag)).getOrThrow();
        helper.assertTrue(reloaded.tilesAt(pos).stream().anyMatch(tile -> tile.material() == PlasticMaterial.ENGINEERING
            && tile.color() == DyeColor.BLUE && tile.contains(0.25, 0.25)), "墙纸保存后丢失蓝色工程塑料或亚像素位置");
        helper.assertTrue(level.getBlockState(pos).is(Blocks.CAULDRON), "墙纸替换了宿主炼药锅");
        helper.assertTrue(wire.canSurvive(level, pos.above()) && wire.canSurvive(level, pos.east().above()), "跨格墙纸未提供完整上表面");
        helper.assertTrue(!level.noCollision(new AABB(pos).deflate(0.45, 0, 0.45).move(0, 0.99, 0)), "墙纸未封住锅口的碰撞");
        var dust = new ItemStack(Items.REDSTONE);
        player.setItemInHand(InteractionHand.MAIN_HAND, dust);
        var outerHit = new BlockHitResult(Vec3.atCenterOf(pos.east()).add(0, 0.5, 0), Direction.UP, pos.east(), false);
        helper.assertTrue(dust.useOn(new UseOnContext(player, InteractionHand.MAIN_HAND, outerHit)).consumesAction()
            && level.getBlockState(pos.east().above()).is(Blocks.REDSTONE_WIRE), "红石粉未放置在墙纸延伸格上方");
        level.removeBlock(pos, false);
        helper.assertTrue(level.isEmptyBlock(pos.east().above()), "拆除锚点后延伸格上的红石粉仍留在空中");
        helper.assertTrue(!useSheet(player, hit, PlasticraftItems.PLASTIC_WALLPAPER.asStack(), 1, 1, new int[]{-1}),
            "已经拆除的锚点仍允许墙纸悬空放置");
        level.setBlockAndUpdate(pos, Blocks.OAK_FENCE.defaultBlockState());
        level.setBlockAndUpdate(pos.east(), Blocks.STONE.defaultBlockState());
        level.setBlockAndUpdate(pos.above(), Blocks.CHEST.defaultBlockState());
        Vec3 chestCenter = Vec3.atLowerCornerOf(pos.above()).add(0.5, 0.7, 0.5);
        var chestSide = level.clip(new ClipContext(chestCenter.add(1, 0, 0), chestCenter,
            ClipContext.Block.OUTLINE, ClipContext.Fluid.NONE, player));
        int[] square = new int[16 * 16];
        Arrays.fill(square, -1);
        helper.assertTrue(chestSide.getBlockPos().equals(pos.above()) && chestSide.getDirection() == Direction.EAST
            && !useSheet(player, chestSide, PlasticraftItems.PLASTIC_WALLPAPER.asStack(), 16, 16, square),
            "竖直墙纸穿过了从下方斜邻格伸出的栅栏连接臂");
        level.removeBlock(pos.east(), false);
        helper.assertTrue(useSheet(player, chestSide, PlasticraftItems.PLASTIC_WALLPAPER.asStack(), 16, 16, square),
            "移除横向连接臂后不相交的栅栏柱仍阻挡墙纸");
        helper.succeed();
    }

    @GameTest(timeoutTicks = 20)
    @EmptyTemplate(value = "6x5x5", floor = true)
    @TestHolder(description = "贴纸沿溜槽可见的同高面裁切，墙纸在空间足够时保留准星居中的完整图案")
    static void stickerFollowsCollisionPlane(ExtendedGameTestHelper helper) {
        var level = helper.getLevel();
        BlockPos pos = helper.absolutePos(new BlockPos(2, 2, 2));
        level.setBlockAndUpdate(pos, Blocks.STONE.defaultBlockState());
        level.setBlockAndUpdate(pos.east(), Blocks.OAK_SLAB.defaultBlockState());
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        int[] pixels = new int[32 * 16];
        Arrays.fill(pixels, -1);
        var hit = new BlockHitResult(Vec3.atLowerCornerOf(pos).add(0.95, 1, 0.5), Direction.UP, pos, false);
        helper.assertTrue(useSheet(player, hit, PlasticraftItems.PLASTIC_STICKER.asStack(), 32, 16, pixels), "贴纸未能跳过凹面");
        level.setBlockAndUpdate(pos.east(), Blocks.OAK_SLAB.defaultBlockState().setValue(SlabBlock.TYPE, SlabType.TOP));
        var raised = new BlockHitResult(Vec3.atCenterOf(pos.east()).add(0, 0.5, 0), Direction.UP, pos.east(), false);
        helper.assertTrue(useSheet(player, raised, PlasticraftItems.PLASTIC_STICKER.asStack(), 1, 1, new int[]{-1}), "凹面上方留下了悬空的贴纸");
        level.setBlockAndUpdate(pos, Blocks.OAK_SLAB.defaultBlockState());
        var lower = new BlockHitResult(Vec3.atLowerCornerOf(pos).add(0.95, 0.5, 0.5), Direction.UP, pos, false);
        ItemStack blocked = PlasticraftItems.PLASTIC_WALLPAPER.asStack();
        helper.assertTrue(!useSheet(player, lower, blocked, 32, 16, pixels) && blocked.getCount() == 1, "实体障碍未阻止整张墙纸或物品被提前消耗");
        level.setBlockAndUpdate(pos.above(), Blocks.STONE.defaultBlockState());
        helper.assertTrue(useSheet(player, lower, PlasticraftItems.PLASTIC_STICKER.asStack(), 1, 1, new int[]{-1}), "上方方块遮挡了半砖间隙中的贴面");
        level.setBlockAndUpdate(pos, Blocks.OAK_SLAB.defaultBlockState().setValue(SlabBlock.TYPE, SlabType.TOP));
        level.setBlockAndUpdate(pos, Blocks.OAK_SLAB.defaultBlockState());
        helper.assertTrue(useSheet(player, lower, PlasticraftItems.PLASTIC_STICKER.asStack(), 1, 1, new int[]{-1}), "宿主变形后仍保留旧贴面");
        BlockPos chute = helper.absolutePos(new BlockPos(2, 3, 3));
        level.setBlockAndUpdate(chute, ModBlocks.CHUTE.getDefaultState());
        Vec3 center = Vec3.atCenterOf(chute).add(1d / 32, 0, 1d / 32);
        var underside = level.clip(new ClipContext(center.add(0, -1, 0), center.add(0, 0.4, 0),
            ClipContext.Block.OUTLINE, ClipContext.Fluid.NONE, player));
        helper.assertTrue(underside.getBlockPos().equals(chute) && underside.getDirection() == Direction.DOWN, "下方视线未命中溜槽底面");
        int[] sheet = new int[16 * 16];
        Arrays.fill(sheet, -1);
        helper.assertTrue(useSheet(player, underside, PlasticraftItems.PLASTIC_STICKER.asStack(), 16, 16, sheet), "整格贴纸未附着到溜槽底面");
        helper.assertTrue(useSheet(player, underside, PlasticraftItems.PLASTIC_STICKER.asStack(), 1, 1, new int[]{-1}),
            "新贴纸无法覆盖溜槽底面的旧贴纸");
        Vec3 sideCenter = Vec3.atCenterOf(chute).add(0, 0.036, 0.027);
        var side = level.clip(new ClipContext(sideCenter.add(1, 0, 0), sideCenter,
            ClipContext.Block.OUTLINE, ClipContext.Fluid.NONE, player));
        helper.assertTrue(side.getBlockPos().equals(chute) && side.getDirection() == Direction.EAST
            && useSheet(player, side, PlasticraftItems.PLASTIC_STICKER.asStack(), 16, 16, sheet), "溜槽上沿挡住了下部侧面的整张贴纸");
        var installed = ImprintedSurfaces.get(level, chute);
        helper.assertTrue(installed != null && installed.tilesAt(chute).stream().filter(tile -> tile.face() == Direction.EAST)
            .anyMatch(tile -> tile.contains(8, 8) && !tile.contains(8, 3) && !tile.contains(1, 8)), "贴纸跨过了溜槽下部侧面的凸缘或凹陷");
        level.removeBlock(chute, false);
        level.setBlockAndUpdate(chute, ModBlocks.CHUTE.getDefaultState());
        helper.assertTrue(useSheet(player, underside, PlasticraftItems.PLASTIC_WALLPAPER.asStack(), 16, 16, sheet), "普通溜槽下方的整格墙纸未能铺开");

        BlockPos torch = helper.absolutePos(new BlockPos(1, 3, 1));
        level.setBlockAndUpdate(torch.below(), Blocks.STONE.defaultBlockState());
        level.setBlockAndUpdate(torch, Blocks.TORCH.defaultBlockState());
        Vec3 torchCenter = Vec3.atCenterOf(torch).add(0, -0.18, 0);
        var flameSide = level.clip(new ClipContext(torchCenter.add(0.7, 0, 0), torchCenter,
            ClipContext.Block.OUTLINE, ClipContext.Fluid.NONE, player));
        helper.assertTrue(level.getBlockState(torch).getCollisionShape(level, torch).isEmpty() && flameSide.getBlockPos().equals(torch)
            && useSheet(player, flameSide, PlasticraftItems.PLASTIC_STICKER.asStack(), 1, 1, new int[]{-1}),
            "可点选但没有实体碰撞的火把侧面无法粘贴");

        BlockPos tube = helper.absolutePos(new BlockPos(4, 3, 3));
        level.setBlockAndUpdate(tube.south(), ModBlocks.CHUTE.getDefaultState().setValue(ChuteBlock.FACING, Direction.NORTH));
        level.setBlockAndUpdate(tube, ModBlocks.SIMPLE_CHUTE.getDefaultState().setValue(SimpleChuteBlock.FACING, Direction.NORTH));
        Vec3 crosshair = Vec3.atLowerCornerOf(tube).add(0.5613, 3.975 / 16, 0.5719);
        var tubeHit = new BlockHitResult(crosshair, Direction.DOWN, tube, false);
        int[] corners = new int[16 * 16];
        corners[0] = -1;
        corners[15 * 16 + 15] = -1;
        helper.assertTrue(useSheet(player, tubeHit, PlasticraftItems.PLASTIC_WALLPAPER.asStack(), 16, 16, corners),
            "横向简易溜槽下方有空间，中心透明的墙纸仍无法放置");
        helper.assertTrue(level.getBlockState(tube).is(ModBlocks.SIMPLE_CHUTE.get()), "邻居更新后测试用横向简易溜槽失去送料连接");
        Vec3 firstEdge = crosshair.add(-0.5, 0, 0.5);
        Vec3 on = firstEdge.add(0.002, 0, -0.002);
        Vec3 off = firstEdge.add(-0.002, 0, -0.002);
        helper.assertTrue(ImprintedSurfaces.hitWallpaper(level, new BlockHitResult(on, Direction.DOWN, BlockPos.containing(on), false))
            && !ImprintedSurfaces.hitWallpaper(level, new BlockHitResult(off, Direction.DOWN, BlockPos.containing(off), false)),
            "墙纸边缘未准确跟随亚像素准星中心或越过了跨格裁切边界");
        level.removeBlock(tube, false);
        var horizontal = ModBlocks.SIMPLE_CHUTE.getDefaultState().setValue(SimpleChuteBlock.FACING, Direction.NORTH);
        level.setBlockAndUpdate(tube, horizontal);
        Vec3 pipeCenter = Vec3.atLowerCornerOf(tube).add(0.5, 0.46, 0.29);
        var pipeSide = level.clip(new ClipContext(pipeCenter.add(1, 0, 0), pipeCenter,
            ClipContext.Block.OUTLINE, ClipContext.Fluid.NONE, player));
        helper.assertTrue(pipeSide.getBlockPos().equals(tube) && pipeSide.getDirection() == Direction.EAST
            && useSheet(player, pipeSide, PlasticraftItems.PLASTIC_STICKER.asStack(), 16, 16, sheet), "横向简易溜槽侧面未能附着整格贴纸");
        level.removeBlock(tube, false);
        level.setBlockAndUpdate(tube, horizontal);
        var modelSide = new BlockHitResult(pipeSide.getLocation().add(0.025 / 16, 0, 0), Direction.EAST, tube, false);
        helper.assertTrue(useSheet(player, modelSide, PlasticraftItems.PLASTIC_WALLPAPER.asStack(), 16, 16, sheet), "横向简易溜槽侧面未能铺开整格墙纸");
        helper.succeed();
    }

    @GameTest(timeoutTicks = 20)
    @EmptyTemplate(value = "7x6x7", floor = true)
    @TestHolder(description = "斧头从背面或宿主表面揭下整张印品，保留同一宿主上的另一张贴纸")
    static void axeRemovesHitSheet(ExtendedGameTestHelper helper) {
        helper.catchException(() -> verifyAxeRemoval(helper));
    }

    private static void verifyAxeRemoval(ExtendedGameTestHelper helper) {
        var level = helper.getLevel();
        BlockPos anchor = helper.absolutePos(new BlockPos(3, 4, 3));
        level.setBlockAndUpdate(anchor, Blocks.OAK_LOG.defaultBlockState());
        var player = helper.makeTickingMockServerPlayerInLevel(GameType.SURVIVAL);
        player.setPos(Vec3.atCenterOf(anchor).add(0, -1, -2));
        var top = new BlockHitResult(Vec3.atCenterOf(anchor).add(0, 0.5, 0), Direction.UP, anchor, false);
        int[] paper = new int[48 * 16];
        Arrays.fill(paper, -1);
        check(useSheet(player, top, PlasticraftItems.PLASTIC_WALLPAPER.asStack(), 48, 16, paper), "跨格墙纸铺设失败");
        check(!PlasticraftAdvancementGameTests.done(player, "decorate"), "只贴墙纸就完成了装饰进度");
        var north = new BlockHitResult(Vec3.atCenterOf(anchor).add(0, 0, -0.5), Direction.NORTH, anchor, false);
        check(useSheet(player, north, PlasticraftItems.PLASTIC_STICKER.asStack(), 1, 1, new int[]{-1}), "同一原木的侧面贴纸放置失败");
        check(PlasticraftAdvancementGameTests.done(player, "decorate"), "墙纸和贴纸都贴好后未完成装饰进度");
        var wirePos = anchor.west().above();
        var wire = Blocks.REDSTONE_WIRE.defaultBlockState();
        check(wire.canSurvive(level, wirePos), "跨格墙纸没有提供红石支撑");
        level.setBlockAndUpdate(wirePos, wire);
        var extension = anchor.east();
        var paperFace = new BlockHitResult(Vec3.atCenterOf(extension).add(0, 0.5, 0), Direction.UP, extension, false);
        var paperTile = ImprintedSurfaces.tileAtHit(level, paperFace);
        check(paperTile != null && paperTile.wallpaper(), "墙纸悬空部分未建立可命中的正面");
        check(!useSheet(player, paperFace, PlasticraftItems.PLASTIC_WALLPAPER.asStack(), 1, 1, new int[]{-1}),
            "第二张墙纸覆盖了原墙纸");
        check(useSheet(player, paperFace, PlasticraftItems.PLASTIC_STICKER.asStack(), 1, 1, new int[]{-1}),
            "贴纸无法附在墙纸悬空的正面");
        var first = ImprintedSurfaces.tileAtHit(level, paperFace);
        check(first != null && !first.wallpaper()
            && useSheet(player, paperFace, PlasticraftItems.PLASTIC_STICKER.asStack(), 1, 1, new int[]{0x80ABBCCD}),
            "墙纸上的旧贴纸阻挡了新贴纸");
        var replacement = ImprintedSurfaces.tileAtHit(level, paperFace);
        var present = ImprintedSurfaces.get(level, extension);
        check(replacement != null && !replacement.wallpaper() && !replacement.sheetId().equals(first.sheetId())
            && present != null && present.tilesAt(extension).stream().noneMatch(tile -> tile.sheetId().equals(first.sheetId())),
            "墙纸上的旧贴纸完全覆盖后仍能命中或留有空锚");
        var axe = new ItemStack(Items.IRON_AXE);
        player.setItemInHand(InteractionHand.MAIN_HAND, axe);
        check(player.gameMode.useItemOn(player, level, axe, InteractionHand.MAIN_HAND, paperFace).consumesAction()
            && ImprintedSurfaces.tileAtHit(level, paperFace) == paperTile && wire.canSurvive(level, wirePos),
            "揭掉最上面的贴纸后应直接命中原墙纸，并保留墙纸的红石支撑");
        var paperJoin = new BlockHitResult(top.getLocation().add(0.5d, 0, 0), Direction.UP, anchor, false);
        check(useSheet(player, paperJoin, PlasticraftItems.PLASTIC_STICKER.asStack(), 4, 1, new int[]{-1, -1, -1, -1}),
            "贴纸无法同时附着在墙纸的空中延伸部分和方块上方");
        var onPaper = new BlockHitResult(paperJoin.getLocation().add(1d / 16, 0, 0), Direction.UP, extension, false);
        var attached = ImprintedSurfaces.tileAtHit(level, onPaper);
        check(attached != null && !attached.wallpaper(), "横跨宿主与墙纸的贴纸未覆盖延伸部分");
        Vec3 extensionOrigin = Vec3.atLowerCornerOf(extension);
        var underside = new BlockHitResult(extensionOrigin.add(0.75d, 1 - ImprintTile.THICKNESS, 0.5d),
            Direction.DOWN, extension, false);
        var edge = new BlockHitResult(extensionOrigin.add(0.75d, 1 - ImprintTile.THICKNESS / 2, 1),
            Direction.SOUTH, extension, false);
        check(!useSheet(player, underside, PlasticraftItems.PLASTIC_WALLPAPER.asStack(), 1, 1, new int[]{-1}),
            "墙纸延伸部分的背面允许重叠铺设第二张墙纸");
        check(useSheet(player, underside, PlasticraftItems.PLASTIC_STICKER.asStack(), 1, 1, new int[]{-1})
            && useSheet(player, edge, PlasticraftItems.PLASTIC_STICKER.asStack(), 1, 1, new int[]{-1}),
            "墙纸的背面或薄边未承托裁切后的贴纸");
        player.setItemInHand(InteractionHand.MAIN_HAND, axe);
        var from = Vec3.atCenterOf(extension).add(0, -1.75, 0);
        var ray = new ClipContext(from, from.add(0, 3, 0), ClipContext.Block.OUTLINE, ClipContext.Fluid.NONE, player);
        var up = new Vec3(0, 1, 0);
        level.setBlockAndUpdate(extension.below(), Blocks.STONE.defaultBlockState());
        var obstacle = level.clip(ray);
        check(obstacle.getBlockPos().equals(extension.below())
            && ImprintedSurfaces.pickForAxe(level, from, up, 3, obstacle) == obstacle, "斧头穿过遮挡方块选中了墙纸");
        level.removeBlock(extension.below(), false);
        var back = level.clip(ray);
        check(back.getBlockPos().equals(extension) && back.getDirection() == Direction.DOWN, "未能从下方瞄准墙纸的延伸部分");
        var miss = BlockHitResult.miss(ray.getTo(), Direction.DOWN, BlockPos.containing(ray.getTo()));
        check(ImprintedSurfaces.pickForAxe(level, from, up, 3, miss) instanceof BlockHitResult picked
            && picked.getBlockPos().equals(extension), "宿主模型留空的位置无法用斧头选中墙纸");
        check(player.gameMode.useItemOn(player, level, axe, InteractionHand.MAIN_HAND, back).consumesAction(),
            "斧头未从背面命中墙纸");
        check(level.isEmptyBlock(wirePos) && !wire.canSurvive(level, wirePos), "揭下墙纸后远端仍留下碰撞或红石支撑");
        var onHost = new BlockHitResult(paperJoin.getLocation().add(-1d / 16, 0, 0), Direction.UP, anchor, false);
        var remaining = ImprintedSurfaces.tileAtHit(level, onHost);
        check(remaining != null && remaining.sheetId().equals(attached.sheetId()) && ImprintedSurfaces.tileAtHit(level, onPaper) == null,
            "揭下墙纸后未正确删除失去承托的贴纸，或误删方块承托的部分");
        check(ImprintedSurfaces.tileAtHit(level, underside) == null && ImprintedSurfaces.tileAtHit(level, edge) == null,
            "墙纸背面或薄边的贴纸失去承托后仍留在空中");
        check(player.gameMode.useItemOn(player, level, axe, InteractionHand.MAIN_HAND, north).consumesAction()
            && level.getBlockState(anchor).is(Blocks.OAK_LOG), "揭墙纸破坏了同一宿主的贴纸，或揭贴纸时误剥了树皮");
        check(player.gameMode.useItemOn(player, level, axe, InteractionHand.MAIN_HAND, north).consumesAction()
            && level.getBlockState(anchor).is(Blocks.STRIPPED_OAK_LOG), "贴纸移除后原木未恢复正常的斧头交互");
        assertBlockStickerCoverage(player, anchor, axe);
        player.discard();
        helper.succeed();
    }

    private static void assertBlockStickerCoverage(ServerPlayer player, BlockPos pos, ItemStack axe) {
        var level = player.level();
        var points = new ArrayList<BlockHitResult>();
        for (int index = 6; index <= 10; index++) {
            Vec3 point = Vec3.atLowerCornerOf(pos).add((index + 0.5d) / 16, 1, 0.5d);
            points.add(new BlockHitResult(point, Direction.UP, pos, false));
        }
        var left = points.getFirst();
        var firstCut = points.get(1);
        var hole = points.get(2);
        var right = points.getLast();
        var rightCenter = new BlockHitResult(right.getLocation().add(-1d / 32, 0, 0), Direction.UP, pos, false);
        check(useSheet(player, firstCut, PlasticraftItems.PLASTIC_STICKER.asStack(), 3, 1, new int[]{-1, -1, 0})
            && useSheet(player, rightCenter, PlasticraftItems.PLASTIC_STICKER.asStack(), 2, 1, new int[]{-1, -1}),
            "无法准备同一方块上的两张旧贴纸");
        var oldLeft = ImprintedSurfaces.tileAtHit(level, left);
        var oldRight = ImprintedSurfaces.tileAtHit(level, right);
        check(oldLeft != null && oldRight != null && !oldLeft.sheetId().equals(oldRight.sheetId()), "两张旧贴纸未分别记录");
        check(useSheet(player, hole, PlasticraftItems.PLASTIC_STICKER.asStack(), 5, 1, new int[]{0, 0x80886644, 0, -1, 0}),
            "新贴纸无法覆盖两张旧贴纸的局部");
        var cover = ImprintedSurfaces.tileAtHit(level, firstCut);
        var data = ImprintedSurfaces.get(level, pos);
        var secondCut = points.get(3);
        check(cover != null && data != null && ImprintedSurfaces.tileAtHit(level, secondCut) == cover
            && ImprintedSurfaces.tileAtHit(level, hole) == null, "覆盖区域或透明孔的命中错误");
        check(data.tilesAt(pos).stream().anyMatch(tile -> tile.sheetId().equals(oldLeft.sheetId())
            && tile.contains(6.5d, 8) && !tile.contains(7.5d, 8))
            && data.tilesAt(pos).stream().anyMatch(tile -> tile.sheetId().equals(oldRight.sheetId())
            && tile.contains(10.5d, 8) && !tile.contains(9.5d, 8)), "覆盖后的两张旧贴纸未保留各自标识与精确边界");
        player.setItemInHand(InteractionHand.MAIN_HAND, axe);
        check(player.gameMode.useItemOn(player, level, axe, InteractionHand.MAIN_HAND, firstCut).consumesAction()
            && ImprintedSurfaces.tileAtHit(level, firstCut) == null && ImprintedSurfaces.tileAtHit(level, secondCut) == null
            && ImprintedSurfaces.tileAtHit(level, left) != null && ImprintedSurfaces.tileAtHit(level, right) != null,
            "斧头未一起揭下新贴纸的两个裁片，或被覆盖的旧像素重新出现");
    }

    @GameTest(timeoutTicks = 20)
    @EmptyTemplate(value = "5x5x5", floor = true)
    @TestHolder(description = "旋转放置的贴纸和墙纸保留透明孔，物品堆中的剩余印品保持原图")
    static void rotatedSheetsKeepTheirOriginalPrint(ExtendedGameTestHelper helper) {
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        var level = helper.getLevel();
        var source = new ImprintPattern(3, 1, new int[]{-1, 0, 0x80884422});
        int z = 1;
        for (int degrees : new int[]{1, 45, 90, 359}) {
            var pos = helper.absolutePos(new BlockPos(2, 2, z++));
            for (var item : List.of(PlasticraftItems.PLASTIC_STICKER, PlasticraftItems.PLASTIC_WALLPAPER)) {
                level.setBlockAndUpdate(pos, Blocks.STONE.defaultBlockState());
                var hit = new BlockHitResult(Vec3.atCenterOf(pos).add(0, 0.5, 0), Direction.UP, pos, false);
                var stack = item.asStack(2);
                stack.set(PlasticraftDataComponents.IMPRINT_PATTERN.get(), source);
                player.setItemInHand(InteractionHand.MAIN_HAND, stack);
                new ImprintRotationPacket(degrees).handleOnServer(player);
                var context = new UseOnContext(player, InteractionHand.MAIN_HAND, hit);
                var print = ImprintPlacement.print(player, stack);
                check(print != null && ImprintPlacement.preview(context, ImprintPlacement.frame(context, print.pattern()), print)
                    .equals(ImprintPlacement.Preview.COMPLETE), degrees + "° 完整支撑面未显示整张旋转预览");
                check(stack.useOn(context).consumesAction()
                    && stack.getCount() == 1 && source.equals(stack.get(PlasticraftDataComponents.IMPRINT_PATTERN.get())),
                    degrees + "° 旋转放置后剩余印品的数据或数量错误");
                var data = ImprintedSurfaces.get(level, pos);
                double dx = Math.cos(Math.toRadians(degrees));
                double dy = Math.sin(Math.toRadians(degrees));
                check(data != null && data.tilesAt(pos).stream().anyMatch(tile -> tile.contains(8 - dx, 8 - dy)
                    && tile.contains(8 + dx, 8 + dy) && !tile.contains(8, 8) && !tile.contains(8 - dy, 8 + dx)),
                    degrees + "° 旋转后未保留两端着色像素和透明孔");
                if (item == PlasticraftItems.PLASTIC_WALLPAPER) {
                    new ImprintRotationPacket(0).handleOnServer(player);
                    int[] overlay = new int[16];
                    Arrays.fill(overlay, 0x80992266);
                    check(useSheet(player, hit, PlasticraftItems.PLASTIC_STICKER.asStack(), 4, 4, overlay),
                        "半透明贴纸未能贴在斜放的墙纸上");
                    var covered = ImprintedSurfaces.get(level, pos);
                    check(covered != null && covered.tilesAt(pos).stream().anyMatch(tile -> !tile.wallpaper()
                        && tile.areas().size() == 1 && tile.contains(8, 8)), "斜墙纸与方块重合处重复绘制了半透明贴纸");
                }
                pos = pos.east();
            }
        }
        helper.succeed();
    }

    private static boolean useSheet(Player player, BlockHitResult hit, ItemStack sheet, int width, int height, int[] pixels) {
        sheet.set(PlasticraftDataComponents.IMPRINT_PATTERN.get(), new ImprintPattern(width, height, pixels));
        player.setItemInHand(InteractionHand.MAIN_HAND, sheet);
        return sheet.useOn(new UseOnContext(player, InteractionHand.MAIN_HAND, hit)).consumesAction();
    }

    @GameTest(timeoutTicks = 20)
    @EmptyTemplate(value = "21x5x5", floor = true)
    @TestHolder(description = "跨区块贴纸的空锚保留到最后一个有色裁片被覆盖")
    static void stickerCoverageKeepsCrossChunkAnchor(ExtendedGameTestHelper helper) {
        var level = helper.getLevel();
        var start = helper.absolutePos(new BlockPos(2, 2, 2));
        var anchor = start.east(15 - Math.floorMod(start.getX(), 16));
        var west = anchor.west();
        var east = anchor.east();
        for (var pos : List.of(west, anchor, east)) {
            level.setBlockAndUpdate(pos, Blocks.STONE.defaultBlockState());
        }
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        var center = new BlockHitResult(Vec3.atCenterOf(anchor).add(0, 0.5, 0), Direction.UP, anchor, false);
        int[] pixels = new int[48];
        pixels[7] = -1;
        pixels[39] = -1;
        check(useSheet(player, center, PlasticraftItems.PLASTIC_STICKER.asStack(), 48, 1, pixels), "无法贴放两端着色的跨区块贴纸");
        var anchorData = ImprintedSurfaces.get(level, anchor);
        check(anchorData != null && anchorData.tilesAt(anchor).size() == 1 && anchorData.tilesAt(anchor).getFirst().areas().isEmpty(),
            "透明中心未留下空锚");
        var sheet = anchorData.tilesAt(anchor).getFirst().sheetId();
        var westernPixel = new BlockHitResult(Vec3.atCenterOf(west).add(-1d / 32, 0.5, 0), Direction.UP, west, false);
        var easternPixel = new BlockHitResult(Vec3.atCenterOf(east).add(-1d / 32, 0.5, 0), Direction.UP, east, false);
        check(useSheet(player, westernPixel, PlasticraftItems.PLASTIC_STICKER.asStack(), 1, 1, new int[]{0x804488CC}),
            "西端裁片未被新贴纸覆盖");
        var partialAnchor = ImprintedSurfaces.get(level, anchor);
        var easternFragment = ImprintedSurfaces.tileAtHit(level, easternPixel);
        check(partialAnchor != null && partialAnchor.tilesAt(anchor).stream().anyMatch(tile -> tile.sheetId().equals(sheet))
            && easternFragment != null && easternFragment.sheetId().equals(sheet), "覆盖西端时误删了跨区块残片或空锚");
        check(useSheet(player, easternPixel, PlasticraftItems.PLASTIC_STICKER.asStack(), 1, 1, new int[]{0x804488CC}),
            "东端裁片未被新贴纸覆盖");
        var finishedAnchor = ImprintedSurfaces.get(level, anchor);
        check(finishedAnchor != null && finishedAnchor.tilesAt(anchor).stream().noneMatch(tile -> tile.sheetId().equals(sheet)),
            "最后一个裁片被覆盖后仍保留旧贴纸的空锚");
        check(useSheet(player, center, PlasticraftItems.PLASTIC_STICKER.asStack(), 48, 1, pixels), "无法建立第二张跨区块贴纸");
        level.removeBlock(west, false);
        var partlyRemoved = ImprintedSurfaces.get(level, anchor);
        check(partlyRemoved != null && !partlyRemoved.tilesAt(anchor).isEmpty(), "拆除西端宿主时误删了仍有裁片的空锚");
        level.removeBlock(east, false);
        var fullyRemoved = ImprintedSurfaces.get(level, anchor);
        check(fullyRemoved == null || fullyRemoved.tilesAt(anchor).isEmpty(), "拆除最后一个裁片的宿主后留下了空锚");
        helper.succeed();
    }

    @GameTest(timeoutTicks = 20)
    @EmptyTemplate(value = "7x6x7", floor = true)
    @TestHolder(description = "贴纸沿成型制品的正交面、斜面和零厚度面裁切，保持墙纸与重叠贴放行为")
    static void stickersClipToMoldedFaces(ExtendedGameTestHelper helper) {
        ServerPlayer player = helper.makeTickingMockServerPlayerInLevel(GameType.SURVIVAL);
        MoldingElement cube = MoldingElement.cube("Cube", vec(0, 0, 0), vec(16, 8, 16));
        MoldingElement slope = new MoldingElement(cube.id(), "Slope", cube.groupId(), cube.from(), cube.to(),
            new MoldingTransform(MoldingVec3.ZERO, vec(0, 0, 25), MoldingVec3.ONE, cube.transform().pivot()), true, false);
        MoldingElement plane = MoldingElement.cube("Plane", vec(0, 12, 0), vec(16, 12, 16));
        UniversalPlasticEntity regular = stickerProduct(helper, new BlockPos(2, 2, 2), List.of(cube));
        final UniversalPlasticEntity adjacent = stickerProduct(helper, new BlockPos(3, 2, 2), List.of(cube));
        final UniversalPlasticEntity angled = stickerProduct(helper, new BlockPos(4, 2, 2), List.of(slope));
        final UniversalPlasticEntity thin = stickerProduct(helper, new BlockPos(2, 2, 4), List.of(cube, plane));
        aimStickerDown(player, regular.getBoundingBox().getCenter());
        var blockedSheet = stickerStack(1, 1);
        var blockedPacket = new EntityStickerPacket(regular.getId(), null, InteractionHand.MAIN_HAND,
            stickerContact(helper, player).plane(), 0, 0, false, false);
        BlockPos obstacle = new BlockPos(2, 3, 2);
        helper.setBlock(obstacle, Blocks.STONE);
        player.setItemInHand(InteractionHand.MAIN_HAND, blockedSheet);
        blockedPacket.handleOnServer(player);
        helper.assertTrue(blockedSheet.getCount() == 1 && regular.stickers().isEmpty(), "贴纸交互包穿过了挡在实体前的方块");
        helper.setBlock(obstacle, Blocks.AIR);

        for (UniversalPlasticEntity entity : List.of(regular, angled, thin)) {
            Vec3 center = entity.getBoundingBox().getCenter();
            aimStickerDown(player, center);
            var target = new EntityStickerTarget(entity, null);
            var wallpaper = PlasticraftItems.PLASTIC_WALLPAPER.asStack();
            wallpaper.set(PlasticraftDataComponents.IMPRINT_PATTERN.get(), new ImprintPattern(1, 1, new int[]{-1}));
            player.setItemInHand(InteractionHand.MAIN_HAND, wallpaper);
            helper.assertTrue(!target.use(player, InteractionHand.MAIN_HAND, 0, 0, false)
                && wallpaper.getCount() == 1 && entity.stickers().isEmpty(),
                "成型制品接受或消耗了墙纸");
            ItemStack sheet = stickerStack(32, 32);
            player.setItemInHand(InteractionHand.MAIN_HAND, sheet);
            helper.assertTrue(target.use(player, InteractionHand.MAIN_HAND, 0, 0, false), "成型制品的表面无法贴放图案");
            helper.assertTrue(sheet.isEmpty() && entity.stickers().size() == 1, "贴放后没有消耗物品并记录一张贴纸");
            var original = entity.stickers().getFirst();
            ItemStack duplicate = stickerStack(1, 1);
            player.setItemInHand(InteractionHand.MAIN_HAND, duplicate);
            helper.assertTrue(target.use(player, InteractionHand.MAIN_HAND, 0, 0, false)
                && duplicate.isEmpty() && entity.stickers().size() == 2,
                "新贴纸无法覆盖同一面上的旧贴纸");
            var remaining = entity.stickers().getFirst();
            helper.assertTrue(remaining.sheetId().equals(original.sheetId())
                && Math.abs(stickerArea(remaining) + stickerArea(entity.stickers().getLast()) - stickerArea(original)) < 1e-8,
                "实体旧贴纸未按新贴纸的裁切面积扣除覆盖，或丢失了整张贴纸的标识");
        }
        helper.assertTrue(Math.abs(angled.stickers().getFirst().plane().normal().x) > 0.3d, "斜面贴纸被投影到正交面");
        helper.assertTrue(Math.abs(regular.stickers().stream().mapToDouble(MoldingProductGameTests::stickerArea).sum() - 1) < 0.001d
            && adjacent.stickers().isEmpty(),
            "超出一格表面的图案没有沿边界裁切，或延伸到了相邻实体");
        helper.assertTrue(!thin.stickers().getFirst().plane().matches(regular.stickers().getFirst().plane()),
            "贴纸穿过零厚度表面贴到了下方实体面");

        var front = thin.stickers().getFirst();
        var geometry = thin.plasticraft$getGeometry();
        Vec3 point = geometry.worldPointAt(thin.position(), thin.getOrientation(), front.plane().point(0, 0));
        Vec3 center = thin.getBoundingBox().getCenter();
        Vec3 reverseEye = new Vec3(center.x, point.y - 0.125d, center.z);
        player.setPos(reverseEye.subtract(0, player.getEyeHeight(), 0));
        player.setXRot(-90);
        var back = stickerContact(helper, player);
        helper.assertTrue(front.plane().normal().dot(back.plane().normal()) < -0.99d, "零厚度面的背面未被单独选取");
        ItemStack backSheet = stickerStack(3, 1);
        player.setItemInHand(InteractionHand.MAIN_HAND, backSheet);
        new ImprintRotationPacket(287).handleOnServer(player);
        new EntityStickerPacket(thin.getId(), null, InteractionHand.MAIN_HAND, back.plane(), 0, 0, true, false).handleOnServer(player);
        helper.assertTrue(backSheet.isEmpty() && thin.stickers().size() == 3 && thin.stickers().contains(front),
            "两侧的图案共用同一重叠检查或背面贴放包未生效");
        var applied = thin.stickers().getLast();
        var rotated = applied.patches().getFirst().vertices().stream()
            .map(p -> back.plane().project(applied.plane().point(p.u(), p.v()))).toList();
        var width = rotated.stream().mapToDouble(p -> p.u()).summaryStatistics();
        var height = rotated.stream().mapToDouble(p -> p.v()).summaryStatistics();
        helper.assertTrue(height.getMax() - height.getMin() > width.getMax() - width.getMin()
            && width.getMax() - width.getMin() > 1d / 16,
            "实体表面未按旋转后的宽高贴放");
        new ImprintRotationPacket(0).handleOnServer(player);
        assertStickerSurfaceBoundaries(helper, player, adjacent);
        player.discard();
        helper.succeed();
    }

    private static void assertStickerSurfaceBoundaries(
        ExtendedGameTestHelper helper,
        ServerPlayer player,
        UniversalPlasticEntity flat
    ) {
        var plane = MoldingElement.cube("Plane", vec(0, 12, 0), vec(16, 12, 16));
        var diagonal = new MoldingElement(plane.id(), "Diagonal", plane.groupId(), plane.from(), plane.to(),
            new MoldingTransform(MoldingVec3.ZERO, vec(12, 45, 0), MoldingVec3.ONE, plane.transform().pivot()), true, false);
        var pedestal = MoldingElement.cube("Pedestal", vec(6, 0, 6), vec(10, 4, 10));
        var thin = stickerProduct(helper, new BlockPos(5, 2, 5), List.of(pedestal, diagonal));
        var bounds = thin.getBoundingBox();
        Vec3 corner = new Vec3(bounds.maxX - 0.1d, bounds.getCenter().y, bounds.maxZ - 0.1d);
        aimStickerDown(player, corner);
        ItemStack sheet = stickerStack(1, 1);
        player.setItemInHand(InteractionHand.MAIN_HAND, sheet);
        var thinTarget = new EntityStickerTarget(thin, null);
        helper.assertTrue(!thinTarget.use(player, InteractionHand.MAIN_HAND, 0, 0, false) && sheet.getCount() == 1,
            "射线经过零厚度斜四边形外接盒的空角时仍贴上了贴纸");
        aimStickerDown(player, bounds.getCenter());
        helper.assertTrue(thinTarget.use(player, InteractionHand.MAIN_HAND, 0, 0, false)
                && Math.abs(thin.stickers().getFirst().plane().normal().y) < 0.99d,
            "同一斜四边形的实际表面无法贴放");

        var base = MoldingElement.cube("Base", vec(0, 0, 0), vec(16, 8, 16));
        var raised = MoldingElement.cube("Raised", vec(12, 8, 0), vec(16, 12, 8));
        var stepped = stickerProduct(helper, new BlockPos(5, 2, 3), List.of(base, raised));
        var steppedBounds = stepped.getBoundingBox();
        aimStickerDown(player, steppedBounds.getCenter().add(-0.25d, 0, 0));
        player.setItemInHand(InteractionHand.MAIN_HAND, stickerStack(32, 32));
        helper.assertTrue(new EntityStickerTarget(stepped, null).use(player, InteractionHand.MAIN_HAND, 0, 0, false), "凸台旁的底面无法贴放");
        helper.assertTrue(Math.abs(stickerArea(stepped.stickers().getFirst()) - 0.875d) < 0.001d, "贴纸没有裁掉同一实体凸台覆盖的八分之一格");

        aimStickerDown(player, flat.getBoundingBox().getCenter());
        ItemStack ring = PlasticraftItems.PLASTIC_STICKER.asStack();
        ring.set(PlasticraftDataComponents.IMPRINT_PATTERN.get(), new ImprintPattern(3, 3, new int[]{-1, -1, -1, -1, 0, -1, -1, -1, -1}));
        var flatTarget = new EntityStickerTarget(flat, null);
        player.setItemInHand(InteractionHand.MAIN_HAND, ring);
        helper.assertTrue(flatTarget.use(player, InteractionHand.MAIN_HAND, 0, 0, true), "带孔色块无法贴放");
        ItemStack hole = stickerStack(1, 1);
        player.setItemInHand(InteractionHand.MAIN_HAND, hole);
        helper.assertTrue(flatTarget.use(player, InteractionHand.MAIN_HAND, 0, 0, true) && hole.isEmpty(), "透明孔洞拒绝另一张贴纸填入");
        ItemStack edge = stickerStack(1, 1);
        player.setItemInHand(InteractionHand.MAIN_HAND, edge);
        helper.assertTrue(flatTarget.use(player, InteractionHand.MAIN_HAND, 0.125d, 0, true)
            && edge.isEmpty() && flat.stickers().size() == 3,
            "色块边缘相接时被视为重叠");
        var cover = PlasticraftItems.PLASTIC_STICKER.asStack();
        cover.set(PlasticraftDataComponents.IMPRINT_PATTERN.get(), new ImprintPattern(3, 1, new int[]{0x804488CC, 0, -1}));
        player.setItemInHand(InteractionHand.MAIN_HAND, cover);
        var oldRing = flat.stickers().getFirst();
        var oldHole = flat.stickers().get(1);
        helper.assertTrue(flatTarget.use(player, InteractionHand.MAIN_HAND, 0, 0, true) && cover.isEmpty(), "带透明孔的新贴纸无法覆盖旧贴纸");
        helper.assertTrue(flat.stickers().getFirst().sheetId().equals(oldRing.sheetId())
            && Math.abs(stickerArea(flat.stickers().getFirst()) - 6d / 256) < 1e-8, "新贴纸未扣除带孔旧贴纸的两个着色像素");
        helper.assertTrue(flat.stickers().contains(oldHole), "透明孔改变了下方贴纸的数据");
        var pixel = oldHole.patches().getFirst().vertices();
        double middleU = pixel.stream().mapToDouble(EntitySticker.Point::u).average().orElseThrow();
        double middleV = pixel.stream().mapToDouble(EntitySticker.Point::v).average().orElseThrow();
        var contact = stickerContact(helper, player);
        aimStickerDown(player, contact.pose().world(oldHole.plane().point(middleU, middleV)));
        var axe = new ItemStack(Items.IRON_AXE);
        player.setItemInHand(InteractionHand.MAIN_HAND, axe);
        helper.assertTrue(oldHole.equals(stickerContact(helper, player).sticker()), "透明孔处未命中下方贴纸");
        aimStickerDown(player, flat.getBoundingBox().getCenter());
        player.setItemInHand(InteractionHand.MAIN_HAND, stickerStack(5, 3));
        helper.assertTrue(flatTarget.use(player, InteractionHand.MAIN_HAND, 0, 0, true) && flat.stickers().size() == 1,
            "一张贴纸完全覆盖多张时仍保留旧贴纸");
        player.setItemInHand(InteractionHand.MAIN_HAND, axe);
        helper.assertTrue(flatTarget.use(player, InteractionHand.MAIN_HAND, 0, 0, false)
            && axe.getDamageValue() == 1 && flat.stickers().isEmpty(),
            "揭掉新贴纸后旧贴纸重新出现");
    }

    private static double stickerArea(EntitySticker sticker) {
        double sum = 0;
        for (var patch : sticker.patches()) {
            double twiceArea = 0;
            var vertices = patch.vertices();
            var previous = vertices.getLast();
            for (var point : vertices) {
                twiceArea += previous.u() * point.v() - point.u() * previous.v();
                previous = point;
            }
            sum += Math.abs(twiceArea) / 2;
        }
        return sum;
    }

    @GameTest(timeoutTicks = 20)
    @EmptyTemplate(value = "7x6x7", floor = true)
    @TestHolder(description = "贴纸随塑料制品移动和旋转，胶合状态可继续贴放和单独揭除")
    static void stickersTravelThroughBonding(ExtendedGameTestHelper helper) {
        ServerPlayer player = helper.makeTickingMockServerPlayerInLevel(GameType.SURVIVAL);
        BlockPos start = new BlockPos(2, 2, 2);
        final BlockPos bondedPos = new BlockPos(4, 2, 4);
        UniversalPlasticEntity entity = stickerProduct(helper, start, List.of(MoldingElement.cube("Wide", vec(0, 0, 0), vec(32, 8, 16))));
        aimStickerDown(player, entity.getBoundingBox().getCenter());
        player.setItemInHand(InteractionHand.MAIN_HAND, stickerStack(3, 3));
        check(new EntityStickerTarget(entity, null).use(player, InteractionHand.MAIN_HAND, 0, 0, false), "自由实体贴放失败");
        var original = entity.stickers().getFirst();
        entity.setPos(entity.position().add(2, 0, 2));
        var orientation = new PlasticEntityOrientation(Direction.UP, 1);
        check(entity.startHammerDeflection(orientation) && entity.getOrientation().equals(orientation), "制品未进入锤击旋转姿态");
        check(entity.stickers().equals(List.of(original)), "移动或锤击旋转改变了局部贴纸");

        var level = helper.getLevel();
        var absolute = helper.absolutePos(bondedPos);
        check(BondedFallingBlocks.putPatch(level, absolute.below(), Direction.UP), "胶合测试未能准备支撑面的树脂贴片");
        check(AdhesiveBondingService.bondEntityFromPatch(level, entity, absolute.below(), Direction.UP), "带贴纸的实体无法胶合");
        var state = level.getBlockState(absolute);
        check(state.getValue(AbstractPlasticEntityBlock.BONDED), "树脂胶合未建立方块状态");
        var bonded = (BondedEntityBlockEntity) level.getBlockEntity(absolute);
        var fixed = (UniversalPlasticEntity) bonded.getOrCreateRenderEntity();
        check(fixed.stickers().equals(List.of(original)), "胶合后遗失了原贴纸");
        var bounds = fixed.getBoundingBox();
        Vec3 center = bounds.getCenter();
        Vec3 second = bounds.getXsize() > bounds.getZsize() ? center.add(0.75d, 0, 0) : center.add(0, 0, 0.75d);
        BlockPos through = BlockPos.containing(second);
        check(through.getX() != absolute.getX() || through.getZ() != absolute.getZ(), "竖直射线未离开胶合锚点所在列");
        aimStickerDown(player, second);
        var secondPlane = stickerContact(helper, player).plane();
        var sheet = stickerStack(3, 3);
        player.setItemInHand(InteractionHand.MAIN_HAND, sheet);
        new EntityStickerPacket(-1, absolute, InteractionHand.MAIN_HAND, secondPlane, 0, 0, false, false).handleOnServer(player);
        check(sheet.isEmpty() && fixed.stickers().size() == 2, "胶合制品的贴放包未添加贴纸");
        var secondSticker = fixed.stickers().getLast();
        var covering = stickerStack(3, 3);
        player.setItemInHand(InteractionHand.MAIN_HAND, covering);
        new EntityStickerPacket(-1, absolute, InteractionHand.MAIN_HAND, secondPlane, 0, 0, false, false).handleOnServer(player);
        check(covering.isEmpty() && fixed.stickers().size() == 2 && !fixed.stickers().contains(secondSticker),
            "胶合制品保留了完全覆盖的贴纸");
        ItemStack axe = new ItemStack(Items.IRON_AXE);
        player.setItemInHand(InteractionHand.MAIN_HAND, axe);
        new EntityStickerPacket(-1, absolute, InteractionHand.MAIN_HAND, secondPlane, 0, 0, false, true).handleOnServer(player);
        check(axe.getDamageValue() == 1, "胶合制品的揭除包未扣除一点斧头耐久");
        check(fixed.stickers().equals(List.of(original)), "揭除第二张贴纸时改变了第一张");
        check(!new EntityStickerTarget(fixed, bonded).use(player, InteractionHand.MAIN_HAND, 0, 0, false) && axe.getDamageValue() == 1,
            "斧头未命中时仍拦截交互或扣除耐久");

        var component = PlasticraftDataComponents.ENTITY_STICKERS.get();
        for (boolean includeData : new boolean[]{false, true}) {
            var picked = state.getBlock().getCloneItemStack(level, absolute, state, includeData, player);
            check(List.of(original).equals(picked.get(component)), "胶合制品的创造拾取丢失了贴纸，完整数据模式为 " + includeData);
        }
        var released = (UniversalPlasticEntity) bonded.releaseEntity(null);
        check(released != null && released.stickers().equals(List.of(original)), "拆胶后遗失了原贴纸");
        helper.setBlock(bondedPos, state);
        var rebound = (BondedEntityBlockEntity) level.getBlockEntity(absolute);
        check(rebound.initialize(released, released.getBlockState(), Direction.UP, orientation, true), "制品再次胶合失败");
        released.discard();
        check(level.destroyBlock(absolute, true, player) && level.getEntitiesOfClass(ItemEntity.class, new AABB(absolute).inflate(1))
            .stream().anyMatch(drop -> List.of(original).equals(drop.getItem().get(component))), "胶合制品被破坏后掉落物丢失了贴纸");
        player.discard();
        helper.succeed();
    }

    @GameTest(timeoutTicks = 20)
    @EmptyTemplate(value = "9x6x7", floor = true)
    @TestHolder(description = "贴纸随制品收起、掉落、两种创造拾取和存档往返，空白制品仍可堆叠")
    static void stickersSurviveProductItemRoundTrips(ExtendedGameTestHelper helper) {
        ServerPlayer player = helper.makeTickingMockServerPlayerInLevel(GameType.SURVIVAL);
        BlockPos start = new BlockPos(2, 2, 2);
        UniversalPlasticEntity entity = stickerProduct(helper, start, List.of(MoldingElement.cube("Cube", vec(0, 0, 0), vec(16, 8, 16))));
        var component = PlasticraftDataComponents.ENTITY_STICKERS.get();
        ItemStack blank = entity.getPickResult();
        check(!blank.has(component) && blank.getMaxStackSize() > 1, "无贴纸的制品失去了原有的堆叠能力");
        aimStickerDown(player, entity.getBoundingBox().getCenter());
        player.setItemInHand(InteractionHand.MAIN_HAND, stickerStack(5, 5));
        check(new EntityStickerTarget(entity, null).use(player, InteractionHand.MAIN_HAND, 0, 0, false), "制品贴放失败");
        var sticker = PlasticraftAdvancementGameTests.progress(player, "decorate").getCriterion("sticker");
        check(sticker != null && sticker.isDone(), "贴在制品上的贴纸未计入装饰进度");
        var stickers = List.copyOf(entity.stickers());
        ItemStack initial = entity.getPickResult();
        ItemStack complete = entity.getCompletePickResult();
        check(stickers.equals(initial.get(component)), "普通中键未保留原贴纸");
        check(stickers.equals(complete.get(component)), "Ctrl 中键未保留原贴纸");

        CompoundTag saved = PlasticraftTestData.save(entity);
        var loaded = new UniversalPlasticEntity(PlasticraftEntities.UNIVERSAL_PLASTIC.get(), helper.getLevel());
        PlasticraftTestData.read(loaded.registryAccess(), saved, loaded::load);
        check(loaded.stickers().equals(stickers), "实体 NBT 往返后丢失贴纸");

        player.setShiftKeyDown(true);
        player.setItemInHand(InteractionHand.MAIN_HAND, PlasticraftItems.RESIN_ANVIL_HAMMER.asStack());
        check(entity.interact(player, InteractionHand.MAIN_HAND).consumesAction(), "铁砧锤无法收起带贴纸的制品");
        ItemStack recovered = ItemStack.EMPTY;
        for (int slot = 0; slot < player.getInventory().getContainerSize(); slot++) {
            ItemStack candidate = player.getInventory().getItem(slot);
            if (stickers.equals(candidate.get(component))) {
                recovered = candidate;
                break;
            }
        }
        check(!recovered.isEmpty(), "铁砧锤收起后的物品丢失贴纸");
        player.setShiftKeyDown(false);
        player.setItemInHand(InteractionHand.MAIN_HAND, recovered);
        BlockPos support = helper.absolutePos(new BlockPos(5, 1, 3));
        BlockHitResult hit = new BlockHitResult(Vec3.atCenterOf(support).add(0, 0.5d, 0), Direction.UP, support, false);
        check(recovered.useOn(new UseOnContext(player, InteractionHand.MAIN_HAND, hit)).consumesAction(), "带贴纸的物品无法再次放置");
        var level = helper.getLevel();
        var placed = level.getEntitiesOfClass(UniversalPlasticEntity.class, new AABB(support.above())).stream().findFirst()
            .orElseThrow(() -> helper.assertionException("再次放置后无塑料制品实体"));
        check(placed.stickers().equals(stickers), "重新放置后的实体丢失贴纸");

        var bounds = placed.getBoundingBox().inflate(1);
        var damage = level.damageSources().playerAttack(player);
        placed.hurtServer(level, damage, 1);
        placed.hurtServer(level, damage, 1);
        check(placed.isRemoved() && level.getEntitiesOfClass(ItemEntity.class, bounds).stream()
            .anyMatch(drop -> stickers.equals(drop.getItem().get(component))), "打碎带贴纸的制品后没有掉落保留贴纸的物品");
        player.discard();
        helper.succeed();
    }

    private static UniversalPlasticEntity stickerProduct(
        ExtendedGameTestHelper helper,
        BlockPos pos,
        List<MoldingElement> elements
    ) {
        var model = new EditableMoldingModel(EditableMoldingModel.CURRENT_FORMAT_VERSION, "Sticker test",
            MoldingProductTypes.NORMAL_ID, elements, List.of());
        return createProduct(helper, pos, completeData(model), PlasticMaterial.UNIVERSAL, DyeColor.CYAN);
    }

    private static ItemStack stickerStack(int width, int height) {
        int[] pixels = new int[width * height];
        Arrays.fill(pixels, -1);
        ItemStack stack = PlasticraftItems.PLASTIC_STICKER.asStack();
        stack.set(PlasticraftDataComponents.IMPRINT_PATTERN.get(), new ImprintPattern(width, height, pixels));
        return stack;
    }

    private static void aimStickerDown(Player player, Vec3 target) {
        player.setPos(target.add(0, 0.5d, 0));
        player.setYRot(0);
        player.setXRot(90);
    }

    private static EntityStickerTarget.Contact stickerContact(ExtendedGameTestHelper helper, Player player) {
        var contact = EntityStickerTarget.pick(player, player.getEyePosition(), player.getLookAngle(), 1).contact();
        if (contact == null) {
            throw helper.assertionException("准星未选中任何实体贴纸面");
        }
        return contact;
    }

    @GameTest(timeoutTicks = 20)
    @EmptyTemplate(value = "3x3x3", floor = true)
    @TestHolder(description = "Chest, tank and cauldron capacity boundaries remain exact")
    static void capacityBoundaries(ExtendedGameTestHelper helper) {
        checkCapacity(helper, MoldingProductTypes.CRATE_ID, 1728, 3456, true);
        checkCapacity(helper, MoldingProductTypes.CRATE_ID, 1, 2, true);
        checkCapacity(helper, MoldingProductTypes.CRATE_ID, 0, 0, false);
        checkCapacity(helper, MoldingProductTypes.TANK_ID, 2744, 16, true);
        checkCapacity(helper, MoldingProductTypes.TANK_ID, 171, 1, true);
        checkCapacity(helper, MoldingProductTypes.TANK_ID, 170, 0, false);
        // 炼药锅只按整 B 计量：不足 1 B 也算 1 B，之后每凑满一个 1728 px³ 才多 1 B
        checkCauldronCapacity(stubbedCauldron(12, 12), 1727, 1);
        checkCauldronCapacity(squareCauldron(12, 12), 1728, 1);
        checkCauldronCapacity(stubbedCauldron(12, 24), 3455, 1);
        checkCauldronCapacity(squareCauldron(12, 24), 3456, 2);
        checkCauldronCapacity(stubbedCauldron(12, 36), 5183, 2);
        checkCauldronCapacity(squareCauldron(12, 36), 5184, 3);
        helper.succeed();
    }

    @GameTest(timeoutTicks = 20)
    @EmptyTemplate(value = "3x3x3", floor = true)
    @TestHolder(description = "Cauldrons need a 144 square pixel opening and 8 pixel deep walls, and upgrade past 1600 square pixels")
    static void cauldronShapeBoundaries(ExtendedGameTestHelper helper) {
        MoldingVolumeMask leakingFloor = squareCauldron(13, 8);
        var cells = leakingFloor.copyBits();
        cells.clear(leakingFloor.indexOf(CAULDRON_ORIGIN + 6, 0, CAULDRON_ORIGIN + 6));
        check(!analyzeCauldron(MoldingVolumeMask.fromLongArray(cells.toLongArray())).valid(),
            "底面中央漏一格的炼药锅仍能存放流体");
        MoldingVolumeMask shallow = squareCauldron(12, 3);
        fillBox(shallow, 32, 0, 32, 37, 12, 37);
        var sealed = shallow.copyBits();
        for (int y = 1; y < 11; y++) {
            sealed.clear(shallow.indexOf(34, y, 34));
        }
        check(!analyzeCauldron(MoldingVolumeMask.fromLongArray(sealed.toLongArray())).valid(),
            "无关密闭腔补足了浅锅的壁高");
        // 原版炼药锅内腔 12×12×12：开口 144 px²、深 12 px，正好压在开口与深度两条阈值上
        MoldingCauldronShapeAnalysis vanilla = analyzeCauldron(squareCauldron(12, 12));
        check(vanilla.valid(), "vanilla-shaped cauldron cavity was rejected: " + vanilla.reason());
        check(vanilla.cavityVolume() == 1728 && vanilla.openingArea() == 144 && vanilla.depth() == 12,
            "vanilla-shaped cauldron measured " + vanilla.cavityVolume() + " cubic pixels, opening "
                + vanilla.openingArea() + " and depth " + vanilla.depth());
        check(!vanilla.large(), "a 144 square pixel opening upgraded to a large cauldron");

        // 开口按暴露的像素列数计，不看外接矩形：内腔立柱只吃掉一列，外接矩形仍是 12×12
        checkCauldronRejected(cauldronMask(pillarInterior(12), 12), "cauldron_opening_too_small",
            "a 143 pixel opening whose bounding rectangle is still 12x12");
        checkCauldronRejected(cauldronMask(rectangleInterior(11, 13), 12), "cauldron_opening_too_small",
            "an 11x13 opening");

        // 深度取内腔的整体高度，等价于最矮的一面侧壁
        check(analyzeCauldron(squareCauldron(12, 8)).depth() == 8,
            "8 pixel walls did not measure 8 pixels of depth");
        checkCauldronRejected(squareCauldron(12, 7), "cauldron_too_shallow", "7 pixel walls");

        // 侧壁允许不等高，内腔在最矮的那面封顶
        MoldingCauldronShapeAnalysis uneven = analyzeCauldron(unevenWallCauldron(12, 12, 8));
        check(uneven.valid(), "unevenly walled cauldron was rejected: " + uneven.reason());
        check(uneven.cavityVolume() == 1152 && uneven.openingArea() == 144 && uneven.depth() == 8,
            "unevenly walled cauldron measured " + uneven.cavityVolume() + " cubic pixels, opening "
                + uneven.openingArea() + " and depth " + uneven.depth());
        checkCauldronRejected(unevenWallCauldron(12, 12, 7), "cauldron_too_shallow", "a 7 pixel low wall");

        // 侧壁底层漏一格，内腔就顺着漏孔与外界连通，什么都留不住
        checkCauldronRejected(leakingCauldron(12, 12), "cauldron_not_sealed", "a side wall leak");

        // 圆形开口同样只看面积：直径 14 px 有 156 px²，直径 13 px 只有 137 px²
        MoldingCauldronShapeAnalysis disc = analyzeCauldron(cauldronMask(discInterior(14), 12));
        check(disc.valid(), "a 14 pixel wide round cauldron was rejected: " + disc.reason());
        check(disc.openingArea() == 156, "round cauldron opening measured " + disc.openingArea());
        checkCauldronRejected(cauldronMask(discInterior(13), 12), "cauldron_opening_too_small",
            "a 13 pixel wide round opening");

        // 升级线是严格大于 1600 px²
        MoldingCauldronShapeAnalysis exact = analyzeCauldron(cauldronMask(rectangleInterior(40, 40), 8));
        check(exact.valid() && exact.openingArea() == 1600 && !exact.large(),
            "a 1600 square pixel opening upgraded to a large cauldron: opening " + exact.openingArea()
                + ", large=" + exact.large());
        MoldingTypeValidation exactNormal = MoldingProductTypes.validate(
            MoldingProductTypes.CAULDRON_ID,
            cauldronAnalysis(exact)
        );
        check(exactNormal.valid() && exactNormal.capacity() == 7,
            "a 12800 cubic pixel cavity did not hold 7B: " + exactNormal.capacity());
        MoldingTypeValidation refusedLarge = MoldingProductTypes.validate(
            MoldingProductTypes.LARGE_CAULDRON_ID,
            cauldronAnalysis(exact)
        );
        check(!refusedLarge.valid() && "cauldron_not_large".equals(refusedLarge.reason()),
            "the large cauldron type accepted a 1600 square pixel opening: " + refusedLarge.reason());

        MoldingCauldronShapeAnalysis bumped = analyzeCauldron(cauldronMask(bumpedInterior(40), 8));
        check(bumped.valid() && bumped.openingArea() == 1601 && bumped.large(),
            "a 1601 square pixel opening did not upgrade: opening " + bumped.openingArea()
                + ", large=" + bumped.large());
        MoldingTypeValidation large = MoldingProductTypes.validate(
            MoldingProductTypes.LARGE_CAULDRON_ID,
            cauldronAnalysis(bumped)
        );
        check(large.valid() && large.capacity() == 512,
            "the large cauldron type did not fix its capacity at 512B: " + large.capacity());

        // 完整模型走一遍预览与制造：请求普通锅，开口够大时算升级而不是降级
        EditableMoldingModel largeCauldron = cauldronModel(MoldingProductTypes.CAULDRON_ID, 2, 41, 8);
        var baked = MoldingModelBaker.bake(largeCauldron);
        MoldingProductPreview preview = MoldingProductPreview.evaluate(
            largeCauldron,
            baked,
            baked.analysis().minimumMeltMillibuckets()
        );
        check(MoldingProductTypes.LARGE_CAULDRON_ID.equals(preview.finalType()),
            "a 1681 square pixel model did not preview as a large cauldron: " + preview.finalType());
        check(preview.upgraded() && !preview.downgraded(),
            "the large cauldron upgrade was reported as a downgrade");
        check(preview.capacity() == 512,
            "the previewed large cauldron did not hold 512B: " + preview.capacity());
        MoldedPlasticData data = completeData(largeCauldron);
        check(MoldingProductTypes.LARGE_CAULDRON_ID.equals(data.finalType()) && data.capacity() == 512,
            "manufacturing dropped the large cauldron upgrade: " + data.finalType() + " " + data.capacity());
        assertLargeCauldronConfiguredStorage(helper, data);
        helper.succeed();
    }

    private static void assertLargeCauldronConfiguredStorage(ExtendedGameTestHelper helper, MoldedPlasticData data) {
        int originalLayerCapacity = AnvilCraft.CONFIG.machines.largeCauldronTankCapacity;
        int originalStackMultiplier = AnvilCraft.CONFIG.machines.largeCauldronInputStackMultiplier;
        try {
            AnvilCraft.CONFIG.machines.largeCauldronTankCapacity = 1234;
            AnvilCraft.CONFIG.machines.largeCauldronInputStackMultiplier = 12;
            final MoldedPlasticData[] stored = {data};
            MoldedPlasticFluidHandler fluids = new MoldedPlasticFluidHandler(
                () -> Optional.of(stored[0]), replacement -> stored[0] = replacement
            );
            MoldedPlasticItemHandler items = new MoldedPlasticItemHandler(
                () -> Optional.of(stored[0]), replacement -> stored[0] = replacement
            );
            List<Fluid> layers = List.of(
                Fluids.WATER, Fluids.LAVA, ModFluids.OIL.get(), PlasticraftFluids.HIGH_HEAT_FUEL.get(),
                PlasticraftFluids.PLASTIC_OIL.get(), PlasticraftFluids.UNIVERSAL_PLASTIC_MELT.get(),
                PlasticraftFluids.ENGINEERING_PLASTIC_MELT.get(), PlasticraftFluids.CLEAR_PLASTIC_MELT.get()
            );
            check(fluids.getTanks() == 8, "configured large cauldron lost fluid layers");
            for (int layer = 0; layer < layers.size(); layer++) {
                check(fluids.getTankCapacity(layer) == 1234,
                    "configured large cauldron rounded its layer capacity at layer " + layer);
                check(fluids.fill(new FluidStack(layers.get(layer), 2000), FluidTransfer.EXECUTE) == 1234,
                    "configured large cauldron accepted the wrong fluid amount at layer " + layer);
            }
            check(fluids.copyFluids().stream().mapToInt(FluidStack::getAmount).sum() == 9872,
                "configured large cauldron truncated its eight non-integral-bucket layers");
            int inputSlot = PlasticCauldronLayout.LARGE.outputSlots();
            check(items.insertItem(inputSlot, new ItemStack(Items.STONE, 800), false).getCount() == 32
                    && items.getStackInSlot(inputSlot).getCount() == 768,
                "configured large cauldron input did not honor the twelve-stack limit");
            var ops = helper.getLevel().registryAccess().createSerializationContext(NbtOps.INSTANCE);
            var encoded = MoldedPlasticData.CODEC.encodeStart(ops, stored[0]).getOrThrow();
            stored[0] = MoldedPlasticData.CODEC.parse(ops, encoded).getOrThrow();
            check(stored[0].capacity() == 512 && MoldingProductTypes.isLargeCauldron(stored[0].finalType()),
                "configured capacity invalidated the manufactured large cauldron model");
            check(items.getStackInSlot(inputSlot).getCount() == 768,
                "configured large cauldron codec round trip lost its expanded input stack");
            for (int layer = layers.size() - 1; layer >= 0; layer--) {
                FluidStack beforeDrain = fluids.getFluidInTank(layer).copy();
                FluidStack simulated = fluids.topAccess().drain(2000, FluidTransfer.SIMULATE);
                check(simulated.is(layers.get(layer)) && simulated.getAmount() == 1234
                        && FluidStack.matches(beforeDrain, fluids.getFluidInTank(layer)),
                    "configured top access consumed or truncated simulated layer " + layer);
                FluidStack drained = fluids.topAccess().drain(2000, FluidTransfer.EXECUTE);
                check(drained.is(layers.get(layer)) && drained.getAmount() == 1234,
                    "configured top access lost fluid from layer " + layer);
            }
            check(fluids.copyFluids().isEmpty(), "configured large cauldron retained drained fluid");
            int extracted = 0;
            while (!items.getStackInSlot(inputSlot).isEmpty()) {
                ItemStack stack = items.extractItem(inputSlot, 800, false);
                check(!stack.isEmpty() && stack.getCount() <= 64,
                    "configured large cauldron could not extract a normal stack");
                extracted += stack.getCount();
            }
            check(extracted == 768, "configured large cauldron lost items during extraction");
        } finally {
            AnvilCraft.CONFIG.machines.largeCauldronTankCapacity = originalLayerCapacity;
            AnvilCraft.CONFIG.machines.largeCauldronInputStackMultiplier = originalStackMultiplier;
        }
    }

    @GameTest(timeoutTicks = 20)
    @EmptyTemplate(value = "3x3x3", floor = true)
    @TestHolder(description = "Inward-facing cubes can be contained cavities or walls for chests, tanks and cauldrons")
    static void negativeCubesFillContainerCavities(ExtendedGameTestHelper helper) {
        for (Identifier type : List.of(MoldingProductTypes.CRATE_ID, MoldingProductTypes.TANK_ID)) {
            checkNegativeSealedCavity(type, false);
            checkNegativeSealedCavity(type, true);
            checkNegativeSealedWalls(type);
        }
        checkNegativeCauldronCavity(false, false);
        checkNegativeCauldronCavity(true, false);
        checkNegativeCauldronCavity(false, true);
        checkNegativeCauldronWalls();
        helper.succeed();
    }

    @GameTest(timeoutTicks = 20)
    @EmptyTemplate(value = "3x3x3", floor = true)
    @TestHolder(description = "Anvil type accepts the three-section profile, minimum base, projection/giant bounds, and reversed Ember outline")
    static void anvilShapeBoundaries(ExtendedGameTestHelper helper) {
        MoldingVolumeMask split = new MoldingVolumeMask();
        fillBox(split, 16, 0, 16, 32, 3, 32);
        fillBox(split, 19, 3, 19, 20, 5, 20);
        fillBox(split, 28, 4, 28, 29, 6, 29);
        fillBox(split, 15, 6, 15, 33, 10, 33);
        check(!MoldingAnvilShapeAnalyzer.analyze(split).valid(), "两根互不接触的立柱连接了砧底和砧面");
        MoldingAnvilShapeAnalysis valid = MoldingAnvilShapeAnalyzer.analyze(anvilMask(
            3,
            3,
            5,
            16,
            10,
            18
        ));
        check(valid.valid(), "valid anvil profile was rejected: " + valid);
        check(MoldingAnvilShapeAnalyzer.analyze(expandedBottomUpperLayers()).valid(),
            "valid bottom-section profile with an expanded upper layer was rejected");
        MoldingFunctionalAnalysis functional = new MoldingFunctionalAnalysis(
            new MoldingVolumeMask(),
            0,
            0,
            0,
            false,
            valid
        );
        check(MoldingProductTypes.validate(MoldingProductTypes.ANVIL_ID, functional).valid(),
            "anvil product type rejected a valid shape");

        EditableMoldingModel anvilModel = anvilModel(MoldingProductTypes.ANVIL_ID);
        var baked = MoldingModelBaker.bake(anvilModel);
        check(baked.functionalAnalysis().anvilShape().valid(),
            "baked anvil model did not retain its shape analysis: " + baked.functionalAnalysis().anvilShape());
        MoldingProductPreview preview = MoldingProductPreview.evaluate(
            anvilModel,
            baked,
            baked.analysis().minimumMeltMillibuckets()
        );
        check(!preview.downgraded() && MoldingProductTypes.ANVIL_ID.equals(preview.finalType()),
            "complete baked anvil model was downgraded: " + preview);

        check(MoldingAnvilShapeAnalyzer.analyze(anvilMask(3, 3, 5, 12, 10, 18)).valid(),
            "12 x 12 bottom did not pass the minimum rule");
        check(!MoldingAnvilShapeAnalyzer.analyze(anvilRectMask(11, 12, 9, 10, 18, 18)).valid(),
            "11 x 12 bottom passed the 12 x 12 rule");
        check(!MoldingAnvilShapeAnalyzer.analyze(anvilMask(3, 2, 5, 16, 10, 18)).valid(),
            "2 px middle passed the thickness rule");
        check(!MoldingAnvilShapeAnalyzer.analyze(anvilMask(3, 3, 5, 16, 16, 18)).valid(),
            "middle projection with an equal face passed");
        check(MoldingAnvilShapeAnalyzer.analyze(anvilMask(3, 3, 5, 16, 10, 16)).valid(),
            "top projection with equal area was rejected");
        check(!MoldingAnvilShapeAnalyzer.analyze(anvilMask(4, 3, 4, 16, 10, 18)).valid(),
            "top segment no thicker than bottom passed");

        check(MoldingAnvilShapeAnalyzer.analyze(anvilRectMask(15, 15, 9, 9, 11, 19)).valid(),
            "top projection exactly 16 square pixels smaller than the bottom was rejected");
        check(!MoldingAnvilShapeAnalyzer.analyze(anvilRectMask(15, 15, 9, 9, 13, 16)).valid(),
            "top projection 17 square pixels smaller than the bottom was accepted");
        MoldingAnvilShapeAnalysis belowBoundary = MoldingAnvilShapeAnalyzer.analyze(
            anvilRectMask(39, 40, 30, 30, 41, 42)
        );
        check(belowBoundary.valid(), "39 x 40 anvil profile was rejected");
        check(!belowBoundary.giant(), "39 x 40 bottom gained giant-anvil ability");
        MoldingAnvilShapeAnalysis boundary = MoldingAnvilShapeAnalyzer.analyze(
            anvilRectMask(40, 40, 32, 32, 42, 42)
        );
        check(boundary.valid(), "40 x 40 anvil profile was rejected");
        check(boundary.giant(), "40 x 40 bottom did not gain giant-anvil ability");

        EditableMoldingModel emberAnvil = emberAnvilModel(true);
        var emberBaked = MoldingModelBaker.bake(emberAnvil);
        check(emberBaked.functionalAnalysis().anvilShape().valid(),
            "ember-anvil reversed bottom outline was rejected: " + emberBaked.functionalAnalysis().anvilShape());
        check(MoldingProductTypes.validate(MoldingProductTypes.ANVIL_ID, emberAnvil, emberBaked).valid(),
            "ember-anvil could not be assigned the anvil type");
        check(MoldingModelBaker.bake(emberAnvilModel(false)).functionalAnalysis().anvilShape().valid(),
            "ordinary 12 x 12 bottom did not pass the minimum rule");
        helper.succeed();
    }

    @GameTest(timeoutTicks = 20)
    @EmptyTemplate(value = "3x3x3", floor = true)
    @TestHolder(description = "瓶盖允许底面以上向外延伸，底面任一边达到底座尺寸就降为普通制品")
    static void bottleCapFootprint(ExtendedGameTestHelper helper) {
        Identifier type = MoldingProductTypes.BOTTLE_CAP_ID;
        var selectCap = new MoldingCommand.SetRequestedType(type);
        var model = selectCap.apply(EditableMoldingModel.empty());
        check(model.elements().isEmpty(), "空模型选择瓶盖后出现了额外元素");
        check(type.equals(model.requestedType()), "空模型未记录所选的瓶盖类型");
        check(type.equals(completeData(MoldingBottleCap.defaultModel()).finalType()), "原装尺寸的示例模型未成型为瓶盖");
        MoldingElement top = MoldingElement.cube("外沿", vec(3, 17, 6), vec(34, 25, 23));
        MoldingElement foot = MoldingElement.cube("底面", vec(10, 16, 11), vec(21.85, 17, 20));
        var custom = model.withElements(List.of(foot, top));
        check(selectCap.apply(custom).equals(custom), "选择瓶盖类型覆盖了已有自定义模型");
        check(type.equals(completeData(custom).finalType()), "超过底座宽度的外沿导致瓶盖降级");
        var partial = MoldedPlasticData.manufacture(custom, MoldingModelBaker.bake(custom),
            new FluidStack(PlasticraftFluids.UNIVERSAL_PLASTIC_MELT.get(), 250), 250);
        check(type.equals(partial.finalType()), "以部分熔体成型时，符合底面限制的瓶盖失去了功能");
        for (MoldingVec3 end : List.of(vec(22, 17, 20), vec(18, 17, 23), vec(22.15, 17, 22))) {
            var wide = custom.withElements(List.of(MoldingElement.cube("底面", vec(10, 16, 11), end), top));
            check(MoldingProductTypes.NORMAL_ID.equals(completeData(wide).finalType()),
                "底面延伸至 " + end + " 的模型仍然可以成型为瓶盖");
        }
        helper.succeed();
    }

    @GameTest(timeoutTicks = 20)
    @EmptyTemplate(value = "3x3x3", floor = true)
    @TestHolder(description = "铸造按逐层体积裁切，平移和边界旋转保留模具成本与成品形状")
    static void castingGeometryAndCost(ExtendedGameTestHelper helper) {
        var uneven = EditableMoldingModel.empty().withElements(List.of(
            MoldingElement.cube("底座", vec(0, 0, 0), vec(40, 2, 40)),
            MoldingElement.cube("立柱", vec(0, 2, 0), vec(1, 48, 1))
        ));
        MoldedPlasticData formed = fullData(uneven);
        check(formed.collisionHulls().size() == 1
            && Math.abs(formed.collisionHulls().getFirst().bounds().maximum().y() - 0.625) < 1e-7
            && Math.abs(formed.surfaceBounds().maxY * 16 - 0.625) < 1e-7, "欠料铸造截面超过熔体支付体积");
        var stepped = EditableMoldingModel.empty().withElements(List.of(
            MoldingElement.cube("底脚", vec(0, 0.49, 0), vec(1, 1, 1)),
            MoldingElement.cube("宽板", vec(0, 1, 0), vec(40, 3, 40))
        ));
        check(Math.abs(fullData(stepped).surfaceBounds().maxY * 16 - (1 + 999d / 1600)) < 1e-7,
            "底脚高度偏移抬高了上层宽板的铸造截面");
        var raised = EditableMoldingModel.empty().withElements(List.of(
            MoldingElement.cube("垫高的底板", vec(0, 0.49, 0), vec(48, 2.49, 48))
        ));
        double top = fullData(raised).collisionHulls().getFirst().bounds().maximum().y();
        check(Math.abs((top - 0.49) * 48 * 48 - 1000) < 1e-7, "非整数高度的底面使铸造截面偏移");
        var cube = EditableMoldingModel.empty().withElements(List.of(
            MoldingElement.cube("方块", vec(0, 0, 0), vec(16, 16, 16))
        ));
        var shifted = cube.withElements(List.of(MoldingElement.cube("偏移", vec(33, 0, 0), vec(49, 16, 16))));
        check(MoldingModelBaker.bake(cube).analysis().clayBallRequirement()
            == MoldingModelBaker.bake(shifted).analysis().clayBallRequirement(), "偏移模型改变了粘土用量");
        var turned = cube.withElements(List.of(new MoldingElement(
            UUID.randomUUID(), "旋转", Optional.empty(), vec(0, 0, 0), vec(16, 16, 16),
            new MoldingTransform(MoldingVec3.ZERO, vec(0, 180, 0), MoldingVec3.ONE, vec(8, 8, 8)), true, false
        )));
        check(completeData(turned).surfaceBounds().equals(completeData(cube).surfaceBounds()),
            "贴近边界的方块旋转半周后成品范围改变");
        helper.succeed();
    }

    @GameTest(timeoutTicks = 20)
    @EmptyTemplate(value = "3x3x3", floor = true)
    @TestHolder(description = "Partial molding revalidates functional types before manufacture")
    static void partialTypeDowngrade(ExtendedGameTestHelper helper) {
        var negativePot = EditableMoldingModel.empty().withRequestedType(MoldingProductTypes.CAULDRON_ID)
            .withElements(List.of(
                MoldingElement.cube("外壳", vec(0, 0, 0), vec(16, 16, 16)),
                MoldingElement.cube("反向开口", vec(15, 16, 15), vec(1, 1, 1))
            ));
        var clippedPot = MoldedPlasticData.manufacture(negativePot, MoldingModelBaker.bake(negativePot),
            new FluidStack(PlasticraftFluids.UNIVERSAL_PLASTIC_MELT.get(), 768), 768);
        check(MoldingProductTypes.CAULDRON_ID.equals(clippedPot.finalType())
            && clippedPot.cavityMask().volume() == 14 * 11 * 14,
            "欠料铸造未保留反向开口炼药锅在截面下的内腔");

        EditableMoldingModel model = largeModel(MoldingProductTypes.CRATE_ID);
        var baked = MoldingModelBaker.bake(model);
        MoldingProductPreview complete = MoldingProductPreview.evaluate(
            model,
            baked,
            baked.analysis().minimumMeltMillibuckets()
        );
        check(!complete.downgraded() && complete.capacity() == 8192,
            "complete shell did not retain chest type: " + complete);
        MoldingProductPreview partial = MoldingProductPreview.evaluate(model, baked, 250);
        check(partial.downgraded(), "partial open shell retained chest type");
        MoldedPlasticData result = MoldedPlasticData.manufacture(
            model,
            baked,
            new FluidStack(PlasticraftFluids.UNIVERSAL_PLASTIC_MELT.get(), 250),
            250
        );
        check(MoldingProductTypes.NORMAL_ID.equals(result.finalType()) && result.capacity() == 0,
            "manufactured partial result was not downgraded");
        helper.succeed();
    }

    @GameTest(timeoutTicks = 20)
    @EmptyTemplate(value = "3x3x3", floor = true)
    @TestHolder(description = "Creative override derives forced storage capacity from the complete outer bounds")
    static void creativeOverrideUsesCompleteBoundingVolume(ExtendedGameTestHelper helper) {
        EditableMoldingModel model = new EditableMoldingModel(
            EditableMoldingModel.CURRENT_FORMAT_VERSION,
            "Creative oversized chest",
            MoldingProductTypes.CRATE_ID,
            List.of(MoldingElement.cube("Solid", vec(0, 0, 0), vec(100, 100, 100))),
            List.of()
        );
        var baked = MoldingModelBaker.bake(model);
        check(baked.volumeMask().sizeX() == 100
                && baked.volumeMask().sizeY() == 100
                && baked.volumeMask().sizeZ() == 100,
            "oversized model did not preserve its 100 px manufacturing bounds");
        check(!MoldingProductTypes.validate(MoldingProductTypes.CRATE_ID, baked.functionalAnalysis()).valid(),
            "solid oversized cube unexpectedly passed ordinary chest validation");

        MoldingProductPreview preview = MoldingProductPreview.evaluate(model, baked, 0, false, true);
        check(MoldingProductTypes.CRATE_ID.equals(preview.finalType()),
            "creative override did not retain the forced chest type");
        check(preview.capacity() == 2_000_000,
            "creative override did not derive two storage units per cubic pixel: " + preview.capacity());
        check(preview.analysis().cavityVolume() == 1_000_000,
            "creative override did not treat the complete outer bounds as usable space");
        check(preview.formedVolume().volume() == 1_000_000,
            "creative override did not manufacture the complete model without melt");

        MoldedPlasticData product = MoldedPlasticData.manufacture(
            model,
            baked,
            FluidStack.EMPTY,
            0,
            false,
            true
        );
        check(MoldingProductTypes.CRATE_ID.equals(product.finalType()) && product.capacity() == 2_000_000,
            "manufactured creative chest lost its forced type or maximum capacity");
        check(product.limitOverride(), "manufactured creative chest lost its limit-override marker");
        check(product.volumeMask().sizeX() == 100
                && product.volumeMask().sizeY() == 100
                && product.volumeMask().sizeZ() == 100,
            "manufactured creative chest lost its oversized dimensions");
        helper.succeed();
    }

    @GameTest(timeoutTicks = 20)
    @EmptyTemplate(value = "3x3x3", floor = true)
    @TestHolder(description = "Forced tanks retain fluid storage without rendering internal fluid geometry")
    static void forcedTankStoresFluidWithoutRendering(ExtendedGameTestHelper helper) {
        for (int x : List.of(0, 47, 48)) {
            var flat = EditableMoldingModel.empty().withRequestedType(MoldingProductTypes.TANK_ID)
                .withElements(List.of(MoldingElement.cube("薄片", vec(x, 0, 0), vec(x, 16, 16))));
            var forced = MoldingProductPreview.evaluate(flat, MoldingModelBaker.bake(flat), 250, true, false);
            check(forced.capacity() == 1, "薄片储罐移至边界后丢失容量 " + x);
        }
        var solid = EditableMoldingModel.empty().withRequestedType(MoldingProductTypes.TANK_ID)
            .withElements(List.of(MoldingElement.cube("实体", vec(0, 0, 0), vec(16, 16, 16))));
        var partial = MoldingProductPreview.evaluate(solid, MoldingModelBaker.bake(solid), 250, true, false);
        check(partial.capacity() == 23 && partial.formedVolume().volume() == 1000,
            "强制储罐的完整容量或欠料制品体积错误");
        EditableMoldingModel model = new EditableMoldingModel(
            EditableMoldingModel.CURRENT_FORMAT_VERSION,
            "Forced solid tank",
            MoldingProductTypes.TANK_ID,
            List.of(MoldingElement.cube("Solid", vec(0, 0, 0), vec(8, 8, 8))),
            List.of()
        );
        var baked = MoldingModelBaker.bake(model);
        check(!MoldingProductTypes.validate(MoldingProductTypes.TANK_ID, baked.functionalAnalysis()).valid(),
            "solid tank unexpectedly passed ordinary validation");

        MoldedPlasticData forcedTank = MoldedPlasticData.manufacture(
            model,
            baked,
            new FluidStack(PlasticraftFluids.UNIVERSAL_PLASTIC_MELT.get(), 250),
            250,
            true,
            false
        );
        check(forcedTank.limitOverride(), "type-overridden tank lost its limit-override marker");
        check(forcedTank.capacity() == 2, "forced tank did not derive 512 / 171 buckets of capacity");
        final MoldedPlasticData[] stored = {forcedTank};
        MoldedPlasticFluidHandler fluids = new MoldedPlasticFluidHandler(
            () -> Optional.of(stored[0]),
            replacement -> stored[0] = replacement
        );
        check(fluids.fill(new FluidStack(Fluids.WATER, 1500), FluidTransfer.EXECUTE) == 1500,
            "forced tank did not retain its fluid capability");
        check(stored[0].limitOverride(), "updating forced tank contents cleared its limit-override marker");
        check(stored[0].storageId().isPresent(), "forced tank did not allocate an external storage id");
        check(stored[0].contents().fluids().isEmpty(),
            "forced tank kept a render fluid snapshot after inserting fluid");
        check(handleFluids(stored).getFirst().getAmount() == 1500,
            "forced tank did not persist the inserted fluid");
        check(MoldedTankFluidGeometry.solve(stored[0], new Vec3(0.0D, 1.0D, 0.0D)).isEmpty(),
            "forced tank generated internal fluid or free-surface geometry");
        var ops = helper.getLevel().registryAccess().createSerializationContext(NbtOps.INSTANCE);
        var encoded = MoldedPlasticData.CODEC.encodeStart(ops, stored[0]).getOrThrow();
        MoldedPlasticData decoded = MoldedPlasticData.CODEC.parse(ops, encoded).getOrThrow();
        check(decoded.limitOverride(), "forced tank codec round trip cleared its limit-override marker");
        check(decoded.storageId().equals(stored[0].storageId()),
            "forced tank codec round trip changed its storage id");
        check(decoded.contents().fluids().isEmpty(),
            "forced tank codec round trip restored a render fluid snapshot");
        final MoldedPlasticData[] decodedHolder = {decoded};
        check(handleFluids(decodedHolder).getFirst().getAmount() == 1500,
            "forced tank codec round trip lost the stored fluid");
        check(MoldedTankFluidGeometry.solve(decoded, new Vec3(0.0D, 1.0D, 0.0D)).isEmpty(),
            "decoded forced tank generated internal fluid or free-surface geometry");
        helper.succeed();
    }

    @GameTest(timeoutTicks = 20)
    @EmptyTemplate(value = "3x3x3", floor = true)
    @TestHolder(description = "Padding flood scan accepts sealed zero-thickness shells and rejects decorations")
    static void shellAndDecorationBoundaries(ExtendedGameTestHelper helper) {
        MoldingFunctionalAnalysis thick = MoldingShellAnalyzer.analyze(hollowCube(8), Set.of());
        MoldingVolumeMask divided = hollowCube(16);
        fillBox(divided, 8, 1, 1, 9, 15, 15);
        MoldingFunctionalAnalysis two = MoldingShellAnalyzer.analyze(divided, Set.of());
        Set<MoldingBarrierFace> partition = new HashSet<>();
        for (int y = 1; y < 15; y++) {
            for (int z = 1; z < 15; z++) {
                partition.add(new MoldingBarrierFace(MoldingFaceDirection.Axis.X, 8, y, z));
            }
        }
        MoldingFunctionalAnalysis dividedBySheet = MoldingShellAnalyzer.analyze(hollowCube(16), partition);
        for (var type : List.of(MoldingProductTypes.CRATE_ID, MoldingProductTypes.TANK_ID)) {
            check(!MoldingProductTypes.validate(type, thick).valid(), "实体体积超过一半的容器仍通过校验 " + type);
            check(MoldingProductTypes.validate(type, two).valid() && two.cavityVolume() == 2548,
                "实心隔板分隔的两个内腔无法合计容量 " + type);
            check(MoldingProductTypes.validate(type, dividedBySheet).valid() && dividedBySheet.cavityVolume() == 2744,
                "零厚度隔板分隔的两个内腔无法合计容量 " + type);
        }
        MoldingVolumeMask shell = hollowCube(10);
        MoldingFunctionalAnalysis analysis = MoldingShellAnalyzer.analyze(shell, Set.of());
        check(analysis.cavityVolume() == 512,
            "10 cube shell did not expose an 8 cube cavity: " + analysis.cavityVolume()
                + ", shell=" + analysis.shellVolume() + ", cavities=" + analysis.cavityCount());
        check(!analysis.internalDecoration(), "ordinary shell was marked as decorated");
        MoldingVolumeMask decorated = shell.copy();
        decorated.set(4, 4, 4);
        MoldingFunctionalAnalysis decoratedAnalysis = MoldingShellAnalyzer.analyze(decorated, Set.of());
        check(decoratedAnalysis.internalDecoration(), "isolated cavity decoration was accepted");
        MoldingVolumeMask protruding = shell.copy();
        for (int y = 4; y < 6; y++) {
            for (int z = 4; z < 6; z++) protruding.set(1, y, z);
        }
        MoldingFunctionalAnalysis protrudingAnalysis = MoldingShellAnalyzer.analyze(protruding, Set.of());
        check(protrudingAnalysis.internalDecoration(), "cavity-facing protrusion was accepted as shell");

        Set<MoldingBarrierFace> barriers = new HashSet<>();
        barriers.add(new MoldingBarrierFace(MoldingFaceDirection.Axis.X, 0, 0, 0));
        barriers.add(new MoldingBarrierFace(MoldingFaceDirection.Axis.X, 1, 0, 0));
        barriers.add(new MoldingBarrierFace(MoldingFaceDirection.Axis.Y, 0, 0, 0));
        barriers.add(new MoldingBarrierFace(MoldingFaceDirection.Axis.Y, 1, 0, 0));
        barriers.add(new MoldingBarrierFace(MoldingFaceDirection.Axis.Z, 0, 0, 0));
        barriers.add(new MoldingBarrierFace(MoldingFaceDirection.Axis.Z, 1, 0, 0));
        MoldingFunctionalAnalysis flat = MoldingShellAnalyzer.analyze(new MoldingVolumeMask(), barriers);
        check(flat.cavityVolume() == 1 && flat.shellVolume() == 0, "zero-thickness shell was not sealed");

        EditableMoldingModel zeroSealed = zeroThicknessSealedModel(MoldingProductTypes.TANK_ID);
        var zeroBaked = MoldingModelBaker.bake(zeroSealed);
        check(!zeroBaked.barrierFaces().isEmpty(), "zero-thickness seal produced no barriers");
        check(zeroBaked.functionalAnalysis().cavityVolume() == 512,
            "zero-thickness seal exposed the wrong cavity volume: "
                + zeroBaked.functionalAnalysis().cavityVolume());
        Set<MoldingBarrierFace> reconstructed = MoldingModelBaker.barrierFacesFromZeroThickness(
            zeroBaked.surfaceMesh().stream().filter(MoldingQuad::doubleSided).toList()
        );
        check(reconstructed.equals(zeroBaked.barrierFaces()), "persisted zero-thickness barriers changed on rebuild");
        helper.succeed();
    }

    @GameTest(timeoutTicks = 20)
    @EmptyTemplate(value = "3x3x3", floor = true)
    @TestHolder(description = "Storage contents survive capability round trips and every material exposes registered item and entity capabilities")
    static void capabilityRoundTrips(ExtendedGameTestHelper helper) {
        EditableMoldingModel chestModel = model(MoldingProductTypes.CRATE_ID);
        MoldedPlasticData chestData = fullData(chestModel);
        final MoldedPlasticData[] chest = {chestData};
        MoldedPlasticItemHandler items = new MoldedPlasticItemHandler(
            () -> Optional.of(chest[0]),
            replacement -> chest[0] = replacement
        );
        check(items.getSlots() == 1,
            "chest capability did not expose derived slots: type=" + chestData.finalType()
                + ", capacity=" + chestData.capacity());
        check(items.insertItem(0, new ItemStack(Items.DIAMOND, 3), false).isEmpty(),
            "chest capability rejected a valid item");
        check(items.getStackInSlot(0).getCount() == 3, "chest item was not retained");
        check(chest[0].storageId().isPresent(), "chest capability did not allocate an external storage id");
        check(chest[0].contents().items().isEmpty(), "chest capability kept inline item contents");
        check(chest[0].summary().occupiedSlots() == 3, "chest capability did not refresh its content summary");

        EditableMoldingModel tankModel = model(MoldingProductTypes.TANK_ID);
        MoldedPlasticData tankData = fullData(tankModel);
        check(!tankData.limitOverride(), "ordinary tank was marked as limit-overridden");
        var layers = new ArrayList<FluidStack>();
        for (int i = 0; i < MoldedPlasticContents.MAX_STORED_FLUIDS; i++) {
            var layer = new FluidStack(Fluids.WATER, 1);
            layer.set(DataComponents.CUSTOM_NAME, Component.literal("水层" + i));
            layers.add(layer);
        }
        var sample = PlasticraftBlocks.UNIVERSAL_PLASTIC.asStack();
        MoldedPlasticData.set(sample, tankData.withContents(new MoldedPlasticContents(List.of(), layers)));
        var saturated = PlasticraftTestData.fluids(ItemAccess.forStack(sample).getCapability(Capabilities.Fluid.ITEM));
        var extra = new FluidStack(Fluids.LAVA, 1);
        check(saturated.fill(extra, FluidTransfer.SIMULATE) == 0
            && saturated.fill(extra, FluidTransfer.EXECUTE) == 0
            && saturated.fill(layers.getFirst(), FluidTransfer.EXECUTE) == 1
            && saturated.getFluidInTank(0).getAmount() == 2 && saturated.getTanks() == layers.size(),
            "流体条目达到上限后应允许追加原流体，拒绝新增流体");
        final MoldedPlasticData[] tank = {tankData};
        MoldedPlasticFluidHandler fluids = new MoldedPlasticFluidHandler(
            () -> Optional.of(tank[0]),
            replacement -> tank[0] = replacement
        );
        check(fluids.fill(new FluidStack(Fluids.WATER, 1500), FluidTransfer.EXECUTE) == 1500,
            "tank did not accept the first fluid");
        check(fluids.getTanks() == 2 && fluids.isFluidValid(0, new FluidStack(Fluids.LAVA, 100))
            && fluids.isFluidValid(1, new FluidStack(Fluids.LAVA, 100))
            && fluids.fill(new FluidStack(Fluids.LAVA, 100), FluidTransfer.SIMULATE) == 100,
            "储罐未向管道暴露可加入新流体的空层");
        check(fluids.fill(new FluidStack(PlasticraftFluids.UNIVERSAL_PLASTIC_MELT.get(), 600), FluidTransfer.EXECUTE) == 500,
            "tank did not enforce shared capacity");
        check(tank[0].contents().fluids().size() == 2, "tank did not preserve fluid order");
        check(fluids.getTanks() == 2, "tank capability did not expose every fluid layer");
        check(fluids.getFluidInTank(0).is(Fluids.WATER)
            && fluids.getFluidInTank(1).is(PlasticraftFluids.UNIVERSAL_PLASTIC_MELT.get()),
            "tank capability changed fluid layer order");
        check(fluids.drain(250, FluidTransfer.SIMULATE).is(PlasticraftFluids.UNIVERSAL_PLASTIC_MELT.get()),
            "tank amount drain did not start at the top layer");
        check(fluids.drain(new FluidStack(Fluids.WATER, 500), FluidTransfer.EXECUTE)
                .getAmount() == 500,
            "tank did not drain by fluid identity");
        MoldedPlasticData filledTank = tank[0].withContents(new MoldedPlasticContents(
            tank[0].contents().items(),
            List.of(new FluidStack(Fluids.WATER, 1000))
        ));
        for (Vec3 up : List.of(
            new Vec3(0.0D, 1.0D, 0.0D),
            new Vec3(0.0D, 0.8660254D, 0.5D),
            new Vec3(0.7071067D, 0.7071067D, 0.0D),
            new Vec3(1.0D, 0.0D, 0.0D)
        )) {
            check(!MoldedTankFluidGeometry.solve(filledTank, up).isEmpty(),
                "tank liquid solver produced no geometry for gravity " + up);
        }
        MoldedPlasticData partialTank = tank[0].withContents(new MoldedPlasticContents(
            tank[0].contents().items(),
            List.of(new FluidStack(Fluids.WATER, 700))
        ));
        List<MoldedTankFluidGeometry.Layer> partialLayers = MoldedTankFluidGeometry.solve(
            partialTank,
            new Vec3(0.0D, 1.0D, 0.0D)
        );
        List<Vec3> freeSurface = partialLayers.getFirst().polygons().stream()
            .filter(polygon -> polygon.normal().y() > 0.99D)
            .flatMap(polygon -> polygon.vertices().stream())
            .toList();
        check(!freeSurface.isEmpty(), "tank liquid solver did not create a free surface");
        double surfaceY = freeSurface.stream().mapToDouble(Vec3::y).average().orElseThrow();
        check(Math.abs(surfaceY - 3.8D) < 1.0E-5D,
            "axis-aligned liquid volume used the wrong slice integral: " + surfaceY);
        MoldedPlasticData cauldronData = completeData(cauldronModel(MoldingProductTypes.CAULDRON_ID, 17, 12, 12));
        for (PlasticMaterial material : PlasticMaterial.values()) {
            assertRegisteredBucketCapability(material);
            for (MoldedPlasticData template : List.of(chestData, tankData, cauldronData)) {
                assertRegisteredProductCapabilities(helper, material, template);
            }
        }
        helper.succeed();
    }

    @GameTest(timeoutTicks = 40)
    @EmptyTemplate(value = "5x5x5", floor = true)
    @TestHolder(description = "硬化树脂板条箱从随身浮窗放到世界后沿用同一仓储，满箱保留多出的物品")
    static void resinCrateStorage(ExtendedGameTestHelper helper) {
        var player = helper.makeTickingMockServerPlayerInLevel(GameType.SURVIVAL);
        player.setPos(helper.absoluteVec(new Vec3(2.5, 2, 1.5)));
        var inventory = player.getInventory();
        inventory.setItem(9, PlasticraftBlocks.HARDENED_RESIN_CRATE.asStack());
        long source = InventoryWindowSession.open(player, 0, 9);
        validateCrateRequest(player, source);
        var stack = inventory.getItem(9);
        var stored = CrateTerminals.storage(stack);
        check(stored != null && ItemUtil.insertItemReturnRemaining(stored.getItems(), new ItemStack(Items.DIAMOND, 2049),
            false, null).getCount() == 1, "树脂箱应只退回第 2049 个钻石");
        InventoryCrateAccess.close(player, source);
        player.setItemInHand(InteractionHand.MAIN_HAND, inventory.removeItemNoUpdate(9));
        var floor = helper.absolutePos(new BlockPos(2, 1, 3));
        var hit = new BlockHitResult(Vec3.atCenterOf(floor).add(0, 0.5, 0), Direction.UP, floor, false);
        check(player.getMainHandItem().useOn(new UseOnContext(player, InteractionHand.MAIN_HAND, hit)).consumesAction(),
            "装满物品的硬化树脂板条箱没有放置成功");
        var crate = helper.getLevel().getEntitiesOfClass(UniversalPlasticEntity.class, new AABB(floor.above())).getFirst();
        check(crate.getType() == PlasticraftEntities.HARDENED_RESIN_CRATE.get()
            && crate.getMoldedItemHandler().getStackInSlot(0).getCount() == 2048, "树脂箱放置后实体或仓储错误");
        long placed = MoldedPlasticCrateAccess.open(player, crate, null);
        validateCrateRequest(player, placed);
        StorageServerStub.takeStorageItem(player.getUUID(), placed, 0, 0, false, new ItemStack(Items.DIAMOND));
        check(player.containerMenu.getCarried().getCount() == 64
            && crate.getMoldedItemHandler().getStackInSlot(0).getCount() == 1984, "树脂箱界面取出与实体仓储不一致");
        var saved = PlasticraftTestData.save(crate);
        var loaded = new HardenedResinCrateEntity(PlasticraftEntities.HARDENED_RESIN_CRATE.get(), helper.getLevel());
        PlasticraftTestData.read(loaded.registryAccess(), saved, loaded::load);
        check(loaded.getMoldedItemHandler().getStackInSlot(0).getCount() == 1984, "树脂箱重载后丢失库存");
        player.containerMenu.setCarried(ItemStack.EMPTY);
        player.setShiftKeyDown(true);
        player.setItemInHand(InteractionHand.MAIN_HAND, PlasticraftItems.RESIN_ANVIL_HAMMER.asStack());
        check(crate.interact(player, InteractionHand.MAIN_HAND).consumesAction() && crate.isRemoved(), "无法用铁砧锤收起树脂箱");
        var recovered = player.inventoryMenu.slots.stream()
            .filter(slot -> slot.getItem().is(PlasticraftBlocks.HARDENED_RESIN_CRATE.asItem())).findFirst().orElseThrow();
        long reopened = InventoryWindowSession.open(player, 0, recovered.index);
        validateCrateRequest(player, reopened);
        check(StorageServerStub.craftingStorageContents(player.getUUID(), reopened, 0).items().getFirst().count() == 1984,
            "收起树脂箱后浮窗未能读取剩余库存");
        helper.succeed();
    }

    @GameTest(timeoutTicks = 40)
    @EmptyTemplate(value = "5x5x5", floor = true)
    @TestHolder(description = "硬化树脂板条箱拒绝专用槽换装和普通存入终端，鼠标保留原物品")
    static void resinCrateRejectsTerminal(ExtendedGameTestHelper helper) {
        var player = helper.makeTickingMockServerPlayerInLevel(GameType.SURVIVAL);
        var inventory = player.getInventory();
        inventory.setItem(9, PlasticraftBlocks.HARDENED_RESIN_CRATE.asStack());
        long source = InventoryWindowSession.open(player, 0, 9);
        validateCrateRequest(player, source);
        var terminal = ModItems.LOCAL_TERMINAL.asStack();
        player.containerMenu.setCarried(terminal.copy());
        InventoryCrateAccess.swapTerminal(player, source, terminal, ItemStack.EMPTY);
        var stack = inventory.getItem(9);
        check(ItemStack.matches(player.containerMenu.getCarried(), terminal) && CrateTerminals.id(stack) == null,
            "树脂箱安装了终端或吞掉鼠标物品");
        var storage = CrateTerminals.storage(stack);
        check(storage != null && ItemStack.matches(ItemUtil.insertItemReturnRemaining(storage.getItems(), terminal.copy(),
            false, null), terminal), "树脂箱普通仓储允许放入终端");
        helper.succeed();
    }

    @GameTest(timeoutTicks = 40)
    @EmptyTemplate(value = "7x6x7", floor = true)
    @TestHolder(description = "五种塑料板条箱通过本体仓储请求存取、解锁合成并校验移动后的距离")
    static void crateWarehouseAccess(ExtendedGameTestHelper helper) {
        ServerPlayer player = helper.makeTickingMockServerPlayerInLevel(GameType.SURVIVAL);
        player.setPos(helper.absoluteVec(new Vec3(2.5d, 2, 1.5d)));
        ItemStack demonstration = MoldedPlasticDemoItemStacks.product(PlasticMaterial.UNIVERSAL, MoldingProductTypes.CRATE_ID)
            .orElseThrow();
        MoldedPlasticData template = MoldedPlasticData.get(demonstration).orElseThrow();
        for (PlasticMaterial material : PlasticMaterial.values()) {
            ItemStack stack = material.productStack(DyeColor.CYAN);
            MoldedPlasticData.set(stack, template.withMaterial(new FluidStack(material.melt(), template.material().getAmount())));
            UniversalPlasticEntity crate = createProduct(helper, new BlockPos(2, 2, 3), stack, material, DyeColor.CYAN);
            MoldedPlasticItemHandler items = crate.getMoldedItemHandler();
            check(items.insertItem(0, new ItemStack(Items.DIAMOND, 3201), true).getCount() == 1,
                "默认板条箱未按实际内腔提供3200个普通物品的空间");
            check(items.insertItem(0, new ItemStack(Items.DIAMOND, 96), false).isEmpty(), "板条箱未接受合并库存");
            long source = MoldedPlasticCrateAccess.open(player, crate, null);
            validateCrateRequest(player, source);
            check(StorageServerStub.load(player.getUUID(), source).capacity().spaceSize() == template.capacity(),
                "本体仓储界面未使用成型容量");
            validateCrateRequest(player, source);
            check(StorageServerStub.craftingStorageContents(player.getUUID(), source, 0).items().getFirst().count() == 96,
                "仓储请求未读取自动化写入的库存");
            validateCrateRequest(player, source);
            StorageServerStub.takeStorageItem(player.getUUID(), source, 0, 0, false, new ItemStack(Items.DIAMOND));
            check(player.containerMenu.getCarried().getCount() == 64 && items.getStackInSlot(0).getCount() == 32,
                "界面取出与自动化库存不一致");
            player.containerMenu.setCarried(ItemStack.EMPTY);
            MoldedPlasticCrateStorage storage = items.crateStorage(false).orElseThrow();
            ItemUtil.insertItemReturnRemaining(storage.getItems(), new ItemStack(Items.CRAFTING_TABLE), false, null);
            ItemUtil.insertItemReturnRemaining(storage.getItems(), new ItemStack(Items.STONECUTTER), false, null);
            validateCrateRequest(player, source);
            check(StorageServerStub.craftingUnlock(player.getUUID(), source), "塑料板条箱未能解锁本体合成界面");
            check(storage.getRecipeBases() != null, "合成解锁状态未写入本体仓储");
            var ops = helper.getLevel().registryAccess().createSerializationContext(NbtOps.INSTANCE);
            var encoded = BaseStorage.CODEC.codec().encodeStart(ops, storage).getOrThrow();
            var restored = BaseStorage.CODEC.codec().parse(ops, encoded).getOrThrow();
            check(restored instanceof MoldedPlasticCrateStorage && restored.getRecipeBases() != null
                && restored.getItems().getAmountAsInt(0) == 32, "仓储重载丢失类型、内容或合成状态");
            BlockPos neighborPos = new BlockPos(3, 2, 3);
            helper.setBlock(neighborPos, ModBlocks.CRATE.getDefaultState());
            CrateBlockEntity neighbor = (CrateBlockEntity) helper.getLevel().getBlockEntity(helper.absolutePos(neighborPos));
            neighbor.setId(UUID.randomUUID());
            ItemUtil.insertItemReturnRemaining(Storages.get().getOrCreate(neighbor.getId(), CrateStorage.class).getItems(),
                new ItemStack(Items.IRON_INGOT, 3), false, null);
            var settings = PlayerSettings.getSetting(helper.getLevel().registryAccess(), player.getUUID()).storage();
            settings.setSearchContent("iron");
            validateCrateRequest(player, source);
            check(StorageServerStub.craftingStorageContents(player.getUUID(), source, 0).items().stream()
                .anyMatch(item -> item.stack().is(Items.IRON_INGOT) && item.count() == 3),
                "塑料板条箱搜索未包含相邻本体板条箱");
            long neighborSource = helper.absolutePos(neighborPos).asLong();
            validateCrateRequest(player, neighborSource);
            check(StorageServerStub.craftingStorageContents(player.getUUID(), neighborSource, 0).items().stream()
                .anyMatch(item -> item.stack().is(Items.DIAMOND) && item.count() == 32),
                "本体板条箱搜索未包含相邻塑料板条箱");
            settings.setSearchContent("");
            helper.setBlock(neighborPos, Blocks.AIR);
            int remainingSpace = storage.getItems().getSpaceSize() - storage.getItems().getSpace();
            check(items.insertItem(0, new ItemStack(Items.DIAMOND, remainingSpace), true).isEmpty(),
                "板条箱模拟容量与本体仓储不一致");
            check(items.getStackInSlot(0).getCount() == 32, "模拟插入改变了库存");
            check(items.insertItem(0, new ItemStack(Items.DIAMOND, remainingSpace), false).isEmpty(),
                "板条箱未能填满成型容量");
            check(items.insertItem(0, new ItemStack(Items.DIAMOND, 7), false).getCount() == 7,
                "满板条箱错误接收了溢出物品");
            BlockPos voidPos = new BlockPos(1, 2, 3);
            helper.setBlock(voidPos, ModBlocks.VOID_MATTER_BLOCK.getDefaultState());
            check(items.insertItem(0, new ItemStack(Items.DIAMOND, 7), false).isEmpty(),
                "相邻虚空物质未启用溢出销毁：" + material.key());
            check(storage.getItems().getSpace() == storage.getItems().getSpaceSize(), "溢出销毁改变了容量占用");
            helper.setBlock(voidPos, Blocks.AIR);
            check(items.insertItem(0, new ItemStack(Items.DIAMOND), false).getCount() == 1,
                "移除虚空物质后仍销毁溢出物品");
            try (Transaction tx = Transaction.openRoot()) {
                storage.getItems().extract(0, storage.getItems().getResource(0), Integer.MAX_VALUE, tx);
                tx.commit();
            }
            check(items.insertItem(0, new ItemStack(Items.ENDER_PEARL, 801), false).getCount() == 1,
                "16堆叠物品未按每个4单位空间计量");
            check(crate.getMoldedContentSummary().occupiedSlots() == 3200, "板条箱摘要未显示实际空间占用");
            try (Transaction tx = Transaction.openRoot()) {
                storage.getItems().extract(0, storage.getItems().getResource(0), Integer.MAX_VALUE, tx);
                tx.commit();
            }
            check(items.insertItem(0, new ItemStack(Items.DIAMOND_PICKAXE, 51), false).getCount() == 1,
                "不可堆叠物品未按每个64单位空间计量");
            check(items.extractItem(0, 2, false).getCount() == 1, "不可堆叠物品取出时超过自身堆叠上限");
            check(ItemUtil.insertItemReturnRemaining(storage.getItems(), new ItemStack(Items.DIAMOND, 65), false, null).getCount() == 1,
                "取出不可堆叠物品后未释放64单位空间");
            long replacementSource = MoldedPlasticCrateAccess.open(player, crate, null);
            check(!new StorageServerStub.StorageAccessValidator().validate(
                new ServerPayloadContext(player.connection, AnvilcraftPlasticraft.of("crate_test")),
                null, new Object[]{player.getUUID(), source}
            ), "旧板条箱请求未失效");
            check(MoldedPlasticCrateAccess.resolve(player, replacementSource) != null, "新板条箱来源不可访问");
            crate.setPos(crate.position().add(12, 0, 0));
            check(MoldedPlasticCrateAccess.open(player, crate, null) == 0, "玩家超距开启了板条箱");
            check(MoldedPlasticCrateAccess.resolve(player, replacementSource) == null, "远离玩家的板条箱仍可访问");
            crate.discard();
        }
        helper.succeed();
    }

    @GameTest(timeoutTicks = 40)
    @EmptyTemplate(value = "7x6x7", floor = true)
    @TestHolder(description = "黏合塑料板条箱共用本体仓储，方块移除后旧请求失效")
    static void bondedCrateWarehouseAccess(ExtendedGameTestHelper helper) {
        ServerPlayer player = helper.makeTickingMockServerPlayerInLevel(GameType.SURVIVAL);
        player.setPos(helper.absoluteVec(new Vec3(2.5d, 2, 1.5d)));
        ItemStack stack = PlasticraftBlocks.UNIVERSAL_PLASTIC.asStack();
        MoldedPlasticData.set(stack, fullData(model(MoldingProductTypes.CRATE_ID)));
        BlockPos pos = new BlockPos(2, 2, 3);
        UniversalPlasticEntity crate = createProduct(helper, pos, stack);
        crate.getMoldedItemHandler().insertItem(0, new ItemStack(Items.DIAMOND, 12), false);
        UUID id = crate.getMoldedData().orElseThrow().storageId().orElseThrow();
        helper.setBlock(pos, PlasticraftBlocks.UNIVERSAL_PLASTIC.getDefaultState());
        BondedEntityBlockEntity bonded = (BondedEntityBlockEntity) helper.getLevel().getBlockEntity(helper.absolutePos(pos));
        check(bonded.initialize(crate, crate.getBlockState(), Direction.UP, PlasticEntityOrientation.DEFAULT, true),
            "塑料板条箱未能保存黏合实体状态");
        crate.discard();
        UniversalPlasticEntity fixed = (UniversalPlasticEntity) bonded.getOrCreateRenderEntity();
        long source = MoldedPlasticCrateAccess.open(player, fixed, helper.absolutePos(pos));
        validateCrateRequest(player, source);
        check(StorageServerStub.craftingStorageContents(player.getUUID(), source, 0).items().getFirst().count() == 12,
            "黏合板条箱界面丢失原库存");
        var automation = PlasticraftTestData.items(helper.getLevel().getCapability(Capabilities.Item.BLOCK,
            helper.absolutePos(pos), Direction.UP));
        check(automation != null && automation.insertItem(0, new ItemStack(Items.DIAMOND, 5), false).isEmpty(),
            "黏合板条箱自动化未接入仓储");
        validateCrateRequest(player, source);
        check(StorageServerStub.craftingStorageContents(player.getUUID(), source, 0).items().getFirst().count() == 17,
            "黏合板条箱界面缓存未收到自动化更新");
        check(fixed.getMoldedData().orElseThrow().storageId().orElseThrow().equals(id), "黏合切换改变了仓储身份");
        helper.setBlock(pos, Blocks.AIR);
        check(MoldedPlasticCrateAccess.resolve(player, source) == null, "方块已移除但旧仓储请求仍有效");
        helper.succeed();
    }

    @GameTest(timeoutTicks = 40)
    @EmptyTemplate(value = "5x5x5", floor = true)
    @TestHolder(description = "背包板条箱与当前菜单共享指针，分箱、关窗、换物和换菜单后仓储来源保持隔离")
    static void inventoryCrateAccess(ExtendedGameTestHelper helper) {
        ServerPlayer player = helper.makeTickingMockServerPlayerInLevel(GameType.SURVIVAL);
        ItemStack crates = MoldedPlasticDemoItemStacks.product(PlasticMaterial.UNIVERSAL, MoldingProductTypes.CRATE_ID)
            .orElseThrow().copyWithCount(3);
        var inventory = player.getInventory();
        inventory.setItem(9, crates);
        check(InventoryWindowSession.open(player, 0, -1) == 0 && InventoryWindowSession.open(player, 0, 10) == 0,
            "非法背包槽或空槽获得了仓储访问权限");
        for (int slot = 0; slot < Inventory.INVENTORY_SIZE; slot++) {
            if (slot != 9) {
                inventory.setItem(slot, new ItemStack(Items.STONE, 64));
            }
        }
        check(InventoryWindowSession.open(player, 0, 9) == 0 && crates.getCount() == 3
            && MoldedPlasticData.get(crates).orElseThrow().storageId().isEmpty(), "满背包时开箱改变了空箱堆叠");
        inventory.setItem(0, ItemStack.EMPTY);
        long source = InventoryWindowSession.open(player, 0, 9);
        crates = inventory.getItem(9);
        validateCrateRequest(player, source);
        check(StorageServerStub.load(player.getUUID(), source).capacity().spaceSize() > 0, "背包板条箱没有可用容量");
        check(crates.getCount() == 1 && inventory.getItem(0).getCount() == 2
            && MoldedPlasticData.get(inventory.getItem(0)).orElseThrow().storageId().isEmpty(), "空箱分离后数量或仓储身份错误");
        check(!new StorageServerStub.StorageAccessValidator().validate(
            new ServerPayloadContext(player.connection, AnvilcraftPlasticraft.of("crate_test")),
            null, new Object[]{player.getUUID(), source, false, false, List.of(crates.copy())}
        ), "合成填充允许把已打开的箱体放入自身");
        InventoryCrateAccess.creativeCursor(player, source, new ItemStack(Items.EMERALD));
        check(player.inventoryMenu.getCarried().isEmpty(), "生存玩家能用创造物品栏请求改写指针");
        player.inventoryMenu.setCarried(new ItemStack(Items.DIAMOND, 27));
        validateCrateRequest(player, source);
        StorageServerStub.interact(player.getUUID(), source, -1, 0, StorageInput.PICKUP, FluidStack.EMPTY);
        check(player.inventoryMenu.getCarried().isEmpty(), "背包指针物品未存入板条箱");
        InventoryCrateAccess.close(player, source);
        check(MoldedPlasticCrateAccess.resolve(player, source) == null, "关闭后旧来源未失效");

        var chest = ChestMenu.threeRows(4, inventory);
        player.containerMenu = chest;
        check(InventoryWindowSession.open(player, 0, 9) == 0, "旧菜单编号仍能申请仓储来源");
        long reopened = InventoryWindowSession.open(player, chest.containerId, chest.findSlot(inventory, 9).orElseThrow());
        InventoryCrateAccess.close(player, source);
        validateCrateRequest(player, reopened);
        StorageServerStub.takeStorageItem(player.getUUID(), reopened, 0, 1, false, new ItemStack(Items.DIAMOND));
        check(chest.getCarried().getCount() == 14 && player.inventoryMenu.getCarried().isEmpty(),
            "从板条箱取出半组物品时写入了错误菜单的指针");
        validateCrateRequest(player, reopened);
        StorageServerStub.interact(player.getUUID(), reopened, 0, 1, StorageInput.PICKUP, FluidStack.EMPTY);
        check(chest.getCarried().getCount() == 13, "容器内逐个存入未扣除当前菜单指针");
        inventory.setItem(1, new ItemStack(Items.EMERALD, 8));
        inventory.setItem(13, new ItemStack(Items.EMERALD, 2));
        inventory.setItem(14, new ItemStack(Items.GOLD_INGOT, 4));
        inventory.setItem(35, new ItemStack(Items.EMERALD, 6));
        int locked = chest.findSlot(inventory, 15).orElseThrow();
        inventory.setItem(15, new ItemStack(Items.EMERALD, 3));
        chest.slots.set(locked, new Slot(inventory, 15, 0, 0, chest.getSlot(locked).getSection()) {
            @Override
            public boolean mayPickup(Player owner) {
                return false;
            }

            @Override
            public boolean mayPlace(ItemStack stack) {
                return false;
            }
        });
        validateCrateRequest(player, reopened);
        StorageServerStub.interact(player.getUUID(), reopened, 15, 1, StorageInput.QUICK_MOVE_TO_STORAGE, FluidStack.EMPTY);
        check(inventory.getItem(15).getCount() == 3, "单槽快捷操作绕过了原容器的禁取限制");
        validateCrateRequest(player, reopened);
        StorageServerStub.beginUndoGroup(player.getUUID(), reopened);
        validateCrateRequest(player, reopened);
        check(StorageServerStub.quickMoveToStorage(player.getUUID(), reopened, IntList.of(1, 1, 9, 15)),
            "第一次滑动未转移快捷栏物品");
        validateCrateRequest(player, reopened);
        check(StorageServerStub.quickMoveToStorage(player.getUUID(), reopened, IntList.of(14))
            && inventory.getItem(1).isEmpty() && inventory.getItem(14).isEmpty() && inventory.getItem(9) == crates
            && inventory.getItem(15).getCount() == 3 && inventory.countItem(Items.EMERALD) == 11, "滑动存入误动来源或锁定槽");
        validateCrateRequest(player, reopened);
        StorageServerStub.endUndoGroup(player.getUUID(), reopened);
        validateCrateRequest(player, reopened);
        check(StorageServerStub.moveSameToStorage(player.getUUID(), reopened, 13, false) && inventory.countItem(Items.EMERALD) == 3
            && inventory.getItem(15).getCount() == 3, "批量转移没有按原容器的权限收取同类物品");
        var stored = Storages.get().get(MoldedPlasticData.get(crates).orElseThrow().storageId().orElseThrow(),
            MoldedPlasticCrateStorage.class).orElseThrow();
        check(stored.items().stream().filter(entry -> entry.stack().is(Items.EMERALD)).mapToInt(entry -> entry.stack().getCount()).sum() == 16
            && chest.getCarried().getCount() == 13, "连续操作后板条箱物品总数或原菜单指针错误");
        validateCrateRequest(player, reopened);
        check(StorageServerStub.undo(player.getUUID(), reopened).changed() && inventory.countItem(Items.EMERALD) == 11
            && inventory.countItem(Items.GOLD_INGOT) == 0, "撤销批量存入时错误撤销了滑动存入");
        validateCrateRequest(player, reopened);
        check(StorageServerStub.undo(player.getUUID(), reopened).changed() && inventory.countItem(Items.EMERALD) == 19
            && inventory.countItem(Items.GOLD_INGOT) == 4, "一次滑动中分批发送的物品未一起撤销");
        check(inventory.getItem(15).getCount() == 3, "撤销时把同类物品叠进了锁定槽");
        for (int index = 1; index < Inventory.INVENTORY_SIZE; index++) {
            if (index != 9 && index != 15) {
                inventory.setItem(index, new ItemStack(Items.STONE, 64));
            }
        }
        inventory.setItem(15, ItemStack.EMPTY);
        validateCrateRequest(player, reopened);
        check(!StorageServerStub.takeStorageItem(player.getUUID(), reopened, 0, 0, true, new ItemStack(Items.DIAMOND)).changed()
            && inventory.getItem(15).isEmpty(), "唯一空槽禁止放入时仍能快捷取出");
        inventory.setItem(15, new ItemStack(Items.DIAMOND, 3));
        inventory.setItem(16, new ItemStack(Items.DIAMOND, 62));
        validateCrateRequest(player, reopened);
        check(StorageServerStub.takeStorageItem(player.getUUID(), reopened, 0, 0, true, new ItemStack(Items.DIAMOND)).changed()
            && inventory.getItem(15).getCount() == 3 && inventory.getItem(16).getCount() == 64,
            "快捷取出未按原容器实际可放入的数量结算");
        validateCrateRequest(player, reopened);
        StorageServerStub.take(player.getUUID(), reopened);
        check(inventory.getItem(15).getCount() == 3, "补满操作改写了锁定槽");
        inventory.setItem(9, inventory.getItem(0).copyWithCount(1));
        check(MoldedPlasticCrateAccess.resolve(player, reopened) == null, "同槽换箱后仍能操作原库存");
        inventory.setItem(9, crates);
        check(MoldedPlasticCrateAccess.resolve(player, reopened) == null, "放回箱体后旧来源重新生效");
        long current = InventoryWindowSession.open(player, chest.containerId, chest.findSlot(inventory, 9).orElseThrow());
        check(current != 0, "放回原箱后无法重新打开");
        player.containerMenu = player.inventoryMenu;
        check(MoldedPlasticCrateAccess.resolve(player, current) == null, "菜单已切换但旧来源仍然有效");
        InventoryCrateAccess.close(player, current);
        check(chest.getCarried().getCount() == 13, "关窗改变了原菜单指针物品");
        helper.succeed();
    }

    @GameTest(timeoutTicks = 40)
    @EmptyTemplate(value = "5x5x5", floor = true)
    @TestHolder(description = "末影箱和口袋内开箱时保留实际槽位和访问范围")
    static void containerCrateAccess(ExtendedGameTestHelper helper) {
        ServerPlayer player = helper.makeTickingMockServerPlayerInLevel(GameType.SURVIVAL);
        var inventory = player.getInventory();
        var chest = ChestMenu.threeRows(4, inventory, player.getEnderChestInventory());
        player.containerMenu = chest;
        ItemStack crate = MoldedPlasticDemoItemStacks.product(PlasticMaterial.UNIVERSAL, MoldingProductTypes.CRATE_ID).orElseThrow();
        chest.getSlot(0).set(crate.copyWithCount(2));
        inventory.setItem(0, new ItemStack(Items.IRON_INGOT, 2));
        long source = InventoryWindowSession.open(player, chest.containerId, 0);
        validateCrateRequest(player, source);
        check(InventoryCrateAccess.mayTransfer(inventory, 0), "末影箱来源遮蔽了同号快捷栏槽");
        ItemStack opened = player.getEnderChestInventory().getItem(0);
        UUID id = MoldedPlasticData.get(opened).orElseThrow().storageId().orElseThrow();
        check(opened.getCount() == 1 && inventory.getItem(1).getCount() == 1, "末影箱空箱分离未写回原槽");
        check(TerminalSessions.findTerminal(player, id).isEmpty(), "末影箱内的箱子被当成随身终端");
        chest.setCarried(new ItemStack(Items.DIAMOND, 4));
        InventoryWindowSession.insert(player, chest.containerId, 0, new ItemStack(Items.EMERALD));
        check(chest.getCarried().getCount() == 4, "过期指针请求改变了原物品");
        InventoryWindowSession.insert(player, chest.containerId, 0, chest.getCarried().copy());
        check(chest.getCarried().isEmpty() && Storages.get().get(id).orElseThrow().getItems().getAmountAsLong(0) == 4,
            "末影箱物品格右键存入没有正确扣除指针物品");
        chest.getSlot(0).set(ItemStack.EMPTY);
        check(MoldedPlasticCrateAccess.resolve(player, source) == null, "末影箱取走箱体后仍能访问");
        player.containerMenu = player.inventoryMenu;
        player.getAttribute(ModAttributes.POCKET_COUNT).setBaseValue(1);
        Slot pocket = player.inventoryMenu.slots.stream().filter(PocketSlot.class::isInstance).findFirst().orElseThrow();
        pocket.set(opened);
        source = InventoryWindowSession.open(player, player.inventoryMenu.containerId, pocket.index);
        validateCrateRequest(player, source);
        check(TerminalSessions.findTerminal(player, id).isEmpty(), "未装终端的板条箱提供了随身仓储");
        installTerminal(player, source, ModItems.LOCAL_TERMINAL.asStack());
        opened = pocket.getItem();
        check(!TerminalSessions.findTerminal(player, id).isEmpty(), "口袋板条箱未参与随身终端查找");
        long preview = TerminalSessions.open(player, id);
        validateCrateRequest(player, preview);
        check(!new StorageServerStub.StorageAccessValidator().validate(
            new ServerPayloadContext(player.connection, AnvilcraftPlasticraft.of("crate_test")),
            null, new Object[]{player.getUUID(), preview, false, false, List.of(opened.copy())}
        ), "终端预览允许把来源板条箱用作自身合成材料");
        player.getAttribute(ModAttributes.POCKET_COUNT).setBaseValue(0);
        check(!new StorageServerStub.StorageAccessValidator().validate(
            new ServerPayloadContext(player.connection, AnvilcraftPlasticraft.of("crate_test")),
            null, new Object[]{player.getUUID(), preview}
        ), "口袋停用后仍能访问预览来源");
        check(MoldedPlasticCrateAccess.resolve(player, source) == null && TerminalSessions.findTerminal(player, id).isEmpty(),
            "停用的口袋仍允许访问板条箱");
        helper.succeed();
    }

    @GameTest(timeoutTicks = 40)
    @EmptyTemplate(value = "5x5x5", floor = true)
    @TestHolder(description = "配方转移先用背包，再依次从随身板条箱和潜影终端补齐，箱内合成优先使用当前箱")
    static void crateTerminalTransfer(ExtendedGameTestHelper helper) {
        ServerPlayer player = helper.makeTickingMockServerPlayerInLevel(GameType.SURVIVAL);
        var inventory = player.getInventory();
        var playerId = player.getUUID();
        ItemStack crate = MoldedPlasticDemoItemStacks.product(PlasticMaterial.UNIVERSAL, MoldingProductTypes.CRATE_ID).orElseThrow();
        inventory.setItem(0, new ItemStack(Items.IRON_INGOT, 2));
        inventory.setItem(1, ModItems.SHULKER_TERMINAL.asStack());
        inventory.setItem(2, ModBlocks.SHULKER_CONTAINER.asStack());
        var remote = (ShulkerContainerStorage) TerminalSessions.targetStorage(player, inventory.getItem(1), true);
        ItemUtil.insertItemReturnRemaining(remote.getItems(), new ItemStack(Items.IRON_INGOT, 100), false, null);
        inventory.setItem(9, crate.copy());
        inventory.setItem(10, crate.copy());
        long source = 0;
        for (int slot = 9; slot <= 10; slot++) {
            source = InventoryWindowSession.open(player, 0, slot);
            validateCrateRequest(player, source);
            installTerminal(player, source, ModItems.LOCAL_TERMINAL.asStack());
            var storage = TerminalSessions.targetStorage(player, inventory.getItem(slot), false);
            ItemUtil.insertItemReturnRemaining(storage.getItems(), new ItemStack(Items.IRON_INGOT, 2), false, null);
        }
        var first = TerminalSessions.targetStorage(player, inventory.getItem(9), false);
        var second = TerminalSessions.targetStorage(player, inventory.getItem(10), false);
        var targets = CrateTerminals.targets(player, List.of(TerminalSessions.shulkerTerminalId(playerId)));
        check(StorageServerStub.terminalSnapshot(playerId, targets).items().stream()
            .filter(stack -> stack.is(Items.IRON_INGOT)).mapToInt(ItemStack::getCount).sum() == 104,
            "配方预览未合并两个随身板条箱和潜影终端");
        validateCrateRequest(player, source);
        check(StorageServerStub.craftingStorageContents(playerId, source, 0).items().getFirst().count() == 104,
            "板条箱合成预览错误计入了重复来源或遗漏了终端");
        validateCrateRequest(player, source);
        long version = StorageServerStub.load(playerId, source).version();
        var iron = new ItemStack(Items.IRON_INGOT);
        StorageServerStub.terminalRestock(playerId, 0, targets, List.of(iron.copyWithCount(3)));
        validateCrateRequest(player, source);
        check(StorageServerStub.load(playerId, source).version() > version && first.getItems().getAmountAsLong(0) == 1
            && second.getItems().getAmountAsLong(0) == 2, "其他箱取料后合成预览未更新，或随身箱顺序错误");
        validateCrateRequest(player, source);
        check(StorageServerStub.craftingStorageContents(playerId, source, 0).items().getFirst().count() == 103,
            "其他箱取料后合成预览仍包含取出的铁锭");
        StorageServerStub.terminalRestock(playerId, 0, targets, List.of(iron.copyWithCount(9)));
        check(inventory.countItem(Items.IRON_INGOT) == 9 && first.getItems().getAmountAsLong(0) == 0
            && second.getItems().getAmountAsLong(0) == 0 && remote.getItems().getAmountAsLong(0) == 97,
            "转移铁块配方没有按背包、两只板条箱、潜影集装箱的顺序补齐七个铁锭");
        inventory.setItem(0, iron.copyWithCount(2));
        ItemUtil.insertItemReturnRemaining(first.getItems(), iron.copyWithCount(2), false, null);
        ItemUtil.insertItemReturnRemaining(second.getItems(), iron.copyWithCount(2), false, null);
        ItemUtil.insertItemReturnRemaining(second.getItems(), new ItemStack(Items.CRAFTING_TABLE), false, null);
        ItemUtil.insertItemReturnRemaining(second.getItems(), new ItemStack(Items.STONECUTTER), false, null);
        validateCrateRequest(player, source);
        check(StorageServerStub.craftingUnlock(playerId, source), "随身板条箱合成解锁失败");
        validateCrateRequest(player, source);
        check(StorageServerStub.craftingTransfer(playerId, source, false, false, List.of(iron), ItemStack.EMPTY, IntList.of(1))
            && inventory.countItem(Items.IRON_INGOT) == 2 && second.getItems().getAmountAsLong(0) == 1,
            "箱内合成没有优先使用当前箱的铁锭");
        validateCrateRequest(player, source);
        check(StorageServerStub.craftingTransfer(playerId, source, false, false, Collections.nCopies(9, iron), ItemStack.EMPTY,
            IntList.of(1, 1, 1, 1, 1, 1, 1, 1, 1)) && inventory.countItem(Items.IRON_INGOT) == 0
            && second.getCrafting().craftingInput().stream().allMatch(stack -> stack.is(Items.IRON_INGOT))
            && remote.getItems().getAmountAsLong(0) == 94, "箱内合成没有从其余来源补齐九个铁锭");
        InventoryCrateAccess.close(player, source);
        inventory.setItem(1, ItemStack.EMPTY);
        ItemUtil.insertItemReturnRemaining(first.getItems(), iron.copyWithCount(3), false, null);
        ItemUtil.insertItemReturnRemaining(second.getItems(), iron.copyWithCount(4), false, null);
        StorageServerStub.restockHand(player, iron, 0);
        check(inventory.getItem(0).getCount() == 7, "没有普通终端时未从两只板条箱补齐手持物品");
        source = InventoryWindowSession.open(player, 0, 10);
        validateCrateRequest(player, source);
        StorageServerStub.craftingClear(playerId, source, true);
        int before = inventory.countItem(Items.IRON_INGOT);
        validateCrateRequest(player, source);
        var request = new StorageServerStub.RecipeCraftRequest(false, StorageServerStub.CraftDestination.CURSOR, 1,
            List.of(iron), ItemStack.EMPTY, IntList.of(1), ItemStack.EMPTY);
        check(StorageServerStub.craftingExecuteRecipe(playerId, source, request).changed()
            && player.containerMenu.getCarried().is(Items.IRON_NUGGET) && inventory.countItem(Items.IRON_INGOT) == before,
            "直接合成铁粒未优先从当前箱取用铁锭");
        InventoryCrateAccess.close(player, source);
        helper.succeed();
    }

    private static void installTerminal(ServerPlayer player, long source, ItemStack terminal) {
        player.containerMenu.setCarried(terminal);
        InventoryCrateAccess.swapTerminal(player, source, terminal, ItemStack.EMPTY);
        check(player.containerMenu.getCarried().isEmpty(), "终端没有移入专用槽");
    }

    @GameTest(timeoutTicks = 40)
    @EmptyTemplate(value = "5x5x5", floor = true)
    @TestHolder(description = "板条箱专用槽保存终端，浮窗从实际链接仓储取物，换下终端即断开")
    static void crateLinkedStorage(ExtendedGameTestHelper helper) {
        ServerPlayer player = helper.makeTickingMockServerPlayerInLevel(GameType.SURVIVAL);
        var inventory = player.getInventory();
        var id = player.getUUID();
        var menu = player.inventoryMenu;
        inventory.setItem(9, MoldedPlasticDemoItemStacks.product(PlasticMaterial.UNIVERSAL, MoldingProductTypes.CRATE_ID).orElseThrow());
        long source = InventoryWindowSession.open(player, 0, 9);
        var crate = Objects.requireNonNull(CrateTerminals.storage(inventory.getItem(9)));
        var shulker = ModItems.SHULKER_TERMINAL.asStack();
        inventory.setItem(2, ModBlocks.SHULKER_CONTAINER.asStack());
        var remote = Objects.requireNonNull(TerminalSessions.targetStorage(player, shulker, true));
        var diamond = new ItemStack(Items.DIAMOND, 80);
        ItemUtil.insertItemReturnRemaining(remote.getItems(), diamond.copy(), false, null);
        menu.setCarried(diamond.copyWithCount(1));
        InventoryCrateAccess.swapTerminal(player, source, menu.getCarried(), ItemStack.EMPTY);
        check(menu.getCarried().is(Items.DIAMOND) && CrateTerminals.id(inventory.getItem(9)) == null, "普通物品占用了终端槽");
        check(!InventoryCrateAccess.insert(player, menu.getSlot(9), shulker).isEmpty()
            && !ItemUtil.insertItemReturnRemaining(crate.getItems(), shulker.copy(), false, null).isEmpty(), "普通仓储接受了终端");
        installTerminal(player, source, shulker);
        validateCrateRequest(player, source);
        var metadata = StorageServerStub.load(id, source);
        var targets = CrateTerminals.targets(player, List.of());
        var context = new ServerPayloadContext(player.connection, AnvilcraftPlasticraft.of("crate_test"));
        var validator = new StorageServerStub.TerminalRecipeAccessValidator();
        check(validator.validate(context, null, new Object[]{id, targets}), "配方请求未识别已安装的终端");
        check(StorageServerStub.terminalSnapshot(id, targets).items().stream()
            .anyMatch(stack -> stack.is(Items.DIAMOND) && stack.getCount() == 80), "槽内潜影终端未提供配方材料");
        check(StorageServerStub.terminalContentsPage(id, List.of(TerminalSessions.shulkerTerminalId(id)), 0).items().stream()
            .anyMatch(stack -> stack.is(Items.DIAMOND) && stack.getCount() == 80), "配方分页未读取槽内潜影终端");
        validateCrateRequest(player, source);
        var updates = StorageServerStub.sync(id, source, IntList.of(0)).updates();
        check(updates.getFirst().count() == 80 && crate.getItems().getSpace() == 0, "潜影库存未展示或占用了本箱容量");
        validateCrateRequest(player, source);
        check(StorageServerStub.takeStorageItem(id, source, 0, 0, false, diamond.copyWithCount(1)).changed()
            && menu.getCarried().getCount() == 64 && remote.getItems().getAmountAsLong(0) == 16
            && crate.getItems().getSpace() == 0, "浮窗取物没有从潜影集装箱实际扣除");
        validateCrateRequest(player, source);
        check(StorageServerStub.load(id, source).orderVersion() > metadata.orderVersion(), "远端库存变动后浮窗未刷新");
        var hyper = ModItems.HYPERDIMENSION_TERMINAL.asStack();
        hyper.set(ModComponents.TERMINAL_BINDING, new TerminalBinding(Optional.of(UUID.randomUUID())));
        var station = Objects.requireNonNull(TerminalSessions.targetStorage(player, hyper, true));
        ItemUtil.insertItemReturnRemaining(station.getItems(), new ItemStack(Items.EMERALD, 5), false, null);
        menu.setCarried(hyper.copy());
        InventoryCrateAccess.swapTerminal(player, source, hyper, shulker);
        check(ItemStack.matches(menu.getCarried(), shulker), "换装超维终端未返还潜影终端");
        var ops = helper.getLevel().registryAccess().createSerializationContext(NbtOps.INSTANCE);
        var data = MoldedPlasticData.get(inventory.getItem(9)).orElseThrow();
        var saved = MoldedPlasticData.CODEC.encodeStart(ops, data).getOrThrow();
        var loaded = MoldedPlasticData.CODEC.parse(ops, saved).getOrThrow();
        check(ItemStack.matches(loaded.contents().terminal(), hyper), "存档往返丢失了超维终端的绑定信息");
        var buffer = new RegistryFriendlyByteBuf(Unpooled.buffer(), helper.getLevel().registryAccess(), ConnectionType.NEOFORGE);
        try {
            MoldedPlasticData.STREAM_CODEC.encode(buffer, loaded);
            var synced = MoldedPlasticData.STREAM_CODEC.decode(buffer);
            check(ItemStack.matches(synced.contents().terminal(), hyper) && buffer.readableBytes() == 0,
                "同步箱体时未完整保留终端及其绑定");
        } finally {
            buffer.release();
        }
        menu.setCarried(ItemStack.EMPTY);
        validateCrateRequest(player, source);
        check(StorageServerStub.quickMoveFromStorage(id, source, IntList.of(0))
            && inventory.countItem(Items.EMERALD) == 5 && remote.getItems().getAmountAsLong(0) == 16, "换装后没有从超维存储站取物");
        ItemUtil.insertItemReturnRemaining(station.getItems(), new ItemStack(Items.EMERALD), false, null);
        InventoryCrateAccess.swapTerminal(player, source, ItemStack.EMPTY, shulker);
        check(menu.getCarried().isEmpty(), "过期终端快照改变了指针物品");
        InventoryCrateAccess.swapTerminal(player, source, ItemStack.EMPTY, hyper);
        validateCrateRequest(player, source);
        check(ItemStack.matches(menu.getCarried(), hyper) && StorageServerStub.reorder(id, source).isEmpty()
            && CrateTerminals.id(inventory.getItem(9)) == null, "取下终端后板条箱仍能访问链接仓储");
        check(!validator.validate(context, null, new Object[]{id, targets}), "卸下终端后仍接受旧的配方请求");
        InventoryCrateAccess.close(player, source);
        InventoryCrateAccess.swapTerminal(player, source, hyper, ItemStack.EMPTY);
        check(ItemStack.matches(menu.getCarried(), hyper), "已关闭浮窗仍可安装终端");
        helper.succeed();
    }

    private static void validateCrateRequest(ServerPlayer player, long source) {
        ServerPayloadContext context = new ServerPayloadContext(player.connection, AnvilcraftPlasticraft.of("crate_test"));
        check(new StorageServerStub.StorageAccessValidator().validate(context, null, new Object[]{player.getUUID(), source}),
            "本体仓储校验器拒绝合法的塑料板条箱来源");
    }

    private static void assertRegisteredBucketCapability(PlasticMaterial material) {
        ItemStack bucket = new ItemStack(material.bucket());
        PlasticMeltColor.set(bucket, DyeColor.CYAN);
        var inventory = new ItemStacksResourceHandler(1);
        inventory.set(0, ItemResource.of(bucket), 1);
        var access = ItemAccess.forHandlerIndex(inventory, 0);
        var fluids = PlasticraftTestData.fluids(access.getCapability(Capabilities.Fluid.ITEM));
        check(fluids != null, material.key() + " melt bucket has no registered fluid capability");
        FluidStack preview = fluids.drain(1_000, FluidTransfer.SIMULATE);
        check(preview.is(material.melt()) && preview.getAmount() == 1_000
                && PlasticMeltColor.get(preview) == DyeColor.CYAN,
            material.key() + " melt bucket capability lost its material, 1000 mB volume or colour");
        FluidStack drained = fluids.drain(1_000, FluidTransfer.EXECUTE);
        check(FluidStack.isSameFluidSameComponents(preview, drained) && drained.getAmount() == 1_000,
            material.key() + " melt bucket drain disagreed with simulation");
        check(ItemUtil.getStack(inventory, 0).is(Items.BUCKET), material.key() + " drained melt bucket did not return an empty bucket");
        check(fluids.fill(drained, FluidTransfer.EXECUTE) == 1_000,
            material.key() + " melt bucket capability did not refill");
        check(ItemUtil.getStack(inventory, 0).is(material.bucket())
                && PlasticMeltColor.get(ItemUtil.getStack(inventory, 0)) == DyeColor.CYAN,
            material.key() + " refilled melt bucket lost its item or colour");
    }

    private static void assertRegisteredProductCapabilities(
        ExtendedGameTestHelper helper,
        PlasticMaterial material,
        MoldedPlasticData template
    ) {
        String carrier = material.key() + " " + template.finalType();
        ItemStack stack = material.productStack(DyeColor.CYAN);
        FluidStack moldedMaterial = new FluidStack(material.melt(), template.material().getAmount());
        PlasticMeltColor.set(moldedMaterial, DyeColor.CYAN);
        MoldedPlasticData.set(stack, template.withMaterial(moldedMaterial));
        boolean holdsItems = MoldingProductTypes.isCrate(template.finalType())
            || MoldingProductTypes.isCauldron(template.finalType());
        int inputSlot = MoldingProductTypes.isCauldron(template.finalType()) ? 8 : 0;
        if (holdsItems) {
            var items = PlasticraftTestData.items(ItemAccess.forStack(stack).getCapability(Capabilities.Item.ITEM));
            check(items != null, carrier + " has no registered item inventory capability");
            check(items.insertItem(inputSlot, new ItemStack(Items.DIAMOND, 3), false).isEmpty(),
                carrier + " registered item inventory rejected input");
        }
        if (MoldingProductTypes.holdsFluids(template.finalType())) {
            var fluids = PlasticraftTestData.fluids(ItemAccess.forStack(stack).getCapability(Capabilities.Fluid.ITEM));
            check(fluids != null, carrier + " has no registered item fluid capability");
            check(fluids.fill(moldedMaterial.copyWithAmount(500), FluidTransfer.EXECUTE) == 500,
                carrier + " registered item fluid capability rejected melt");
        }

        UniversalPlasticEntity entity = createProduct(helper, new BlockPos(1, 2, 1), stack, material, DyeColor.CYAN);
        if (holdsItems) {
            PlasticraftTestData.ItemsView items = PlasticraftTestData.items(entity.getCapability(Capabilities.Item.ENTITY));
            var automation = PlasticraftTestData.items(entity.getCapability(Capabilities.Item.ENTITY_AUTOMATION, Direction.UP));
            check(items != null && automation != null, carrier + " has no registered entity inventory or automation capability");
            check(items.getStackInSlot(inputSlot).is(Items.DIAMOND) && items.getStackInSlot(inputSlot).getCount() == 3,
                carrier + " entity capability lost the item capability contents");
            check(automation.insertItem(inputSlot, new ItemStack(Items.DIAMOND), false).isEmpty(),
                carrier + " registered automation rejected input");
            check(items.extractItem(inputSlot, 4, false).getCount() == 4,
                carrier + " inventory and automation capabilities did not share the same contents");
        }
        if (MoldingProductTypes.holdsFluids(template.finalType())) {
            var fluids = PlasticraftTestData.fluids(entity.getCapability(Capabilities.Fluid.ENTITY, Direction.UP));
            check(fluids != null, carrier + " has no registered entity fluid capability");
            check(fluids.fill(moldedMaterial.copyWithAmount(500), FluidTransfer.EXECUTE) == 500,
                carrier + " registered entity fluid capability rejected melt");
            FluidStack drained = fluids.drain(1_000, FluidTransfer.EXECUTE);
            check(drained.is(material.melt()) && drained.getAmount() == 1_000
                    && PlasticMeltColor.get(drained) == DyeColor.CYAN,
                carrier + " item-to-entity fluid transfer lost material, amount or colour");
        }
        entity.discard();
    }

    @GameTest(timeoutTicks = 20)
    @EmptyTemplate(value = "3x3x3", floor = true)
    @TestHolder(description = "Molded cauldrons keep their output/input slot split, input stack multiplier and fluid layers")
    static void cauldronCapabilityRoundTrips(ExtendedGameTestHelper helper) {
        MoldedPlasticData ordinaryData = completeData(cauldronModel(MoldingProductTypes.CAULDRON_ID, 17, 12, 12));
        check(MoldingProductTypes.CAULDRON_ID.equals(ordinaryData.finalType()) && ordinaryData.capacity() == 1,
            "the vanilla-shaped cauldron model did not manufacture a 1B cauldron: "
                + ordinaryData.finalType() + " " + ordinaryData.capacity());
        final MoldedPlasticData[] ordinary = {ordinaryData};
        MoldedPlasticItemHandler ordinaryItems = new MoldedPlasticItemHandler(
            () -> Optional.of(ordinary[0]),
            replacement -> ordinary[0] = replacement
        );
        check(ordinaryItems.getSlots() == 16,
            "ordinary cauldron did not expose 8 output and 8 input slots: " + ordinaryItems.getSlots());
        check(!ordinaryItems.insertItem(0, new ItemStack(Items.DIAMOND, 1), false).isEmpty(),
            "ordinary cauldron accepted an insertion into an output slot");
        check(ordinaryItems.getSlotLimit(8) == 64,
            "ordinary cauldron input slot changed its stack limit: " + ordinaryItems.getSlotLimit(8));
        check(ordinaryItems.insertItem(8, new ItemStack(Items.DIAMOND, 64), false).isEmpty(),
            "ordinary cauldron rejected a full stack in its first input slot");
        check(ordinaryItems.getStackInSlot(8).getCount() == 64, "ordinary cauldron lost its input stack");
        check(ordinary[0].storageId().isPresent(),
            "ordinary cauldron did not allocate an external storage id");

        MoldedPlasticFluidHandler ordinaryFluids = new MoldedPlasticFluidHandler(
            () -> Optional.of(ordinary[0]),
            replacement -> ordinary[0] = replacement
        );
        check(ordinaryFluids.getTanks() == 1,
            "ordinary cauldron exposed more than one fluid layer: " + ordinaryFluids.getTanks());
        check(ordinaryFluids.getTankCapacity(0) == 1000,
            "ordinary cauldron layer did not hold its whole 1B: " + ordinaryFluids.getTankCapacity(0));
        check(ordinaryFluids.fill(new FluidStack(Fluids.WATER, 500), FluidTransfer.EXECUTE) == 500,
            "ordinary cauldron rejected its first fluid");
        check(ordinaryFluids.fill(new FluidStack(PlasticraftFluids.PLASTIC_OIL.get(), 500),
            FluidTransfer.EXECUTE) == 0,
            "ordinary cauldron accepted a second fluid layer");
        check(ordinaryFluids.fill(new FluidStack(Fluids.WATER, 700), FluidTransfer.EXECUTE) == 500,
            "ordinary cauldron did not cap its single layer at 1B");
        check(ordinaryFluids.getBottomFluid().is(Fluids.WATER)
                && ordinaryFluids.getBottomFluid().getAmount() == 1000,
            "ordinary cauldron lost its bottom layer");
        check(handleFluids(ordinary).size() == 1,
            "ordinary cauldron did not keep exactly one layer in external storage");

        MoldedPlasticData largeData = completeData(cauldronModel(MoldingProductTypes.CAULDRON_ID, 2, 41, 8));
        check(MoldingProductTypes.LARGE_CAULDRON_ID.equals(largeData.finalType()) && largeData.capacity() == 512,
            "the wide cauldron model did not manufacture a 512B large cauldron: "
                + largeData.finalType() + " " + largeData.capacity());
        final MoldedPlasticData[] large = {largeData};
        MoldedPlasticItemHandler largeItems = new MoldedPlasticItemHandler(
            () -> Optional.of(large[0]),
            replacement -> large[0] = replacement
        );
        check(largeItems.getSlots() == 40,
            "large cauldron did not expose 32 output and 8 input slots: " + largeItems.getSlots());
        check(largeItems.getSlotLimit(0) == 64,
            "large cauldron output slot gained the input stack multiplier: " + largeItems.getSlotLimit(0));
        ItemStack extended = new ItemStack(Items.DIRT, 99);
        extended.set(DataComponents.MAX_STACK_SIZE, 99);
        ItemStack rejected = largeItems.outputView().insertItem(0, extended, false);
        check(largeItems.getStackInSlot(0).getCount() == 64 && rejected.getCount() == 35,
            "定制堆叠物品突破了输出槽容量或遗失了余量");
        check(largeItems.getSlotLimit(32) == 576,
            "large cauldron input slot did not stack 9 times the vanilla limit: " + largeItems.getSlotLimit(32));
        ItemStack overflow = largeItems.insertItem(32, new ItemStack(Items.DIAMOND, 600), false);
        check(overflow.getCount() == 24,
            "large cauldron input slot did not cap at 576 items: " + overflow.getCount());
        check(largeItems.getStackInSlot(32).getCount() == 576, "large cauldron lost its stacked input");
        check(largeItems.extractItem(32, 600, false).getCount() == 64,
            "large cauldron extraction did not cap at a single stack");
        check(largeItems.getStackInSlot(32).getCount() == 512,
            "large cauldron extraction removed the wrong amount: " + largeItems.getStackInSlot(32).getCount());

        MoldedPlasticFluidHandler largeFluids = new MoldedPlasticFluidHandler(
            () -> Optional.of(large[0]),
            replacement -> large[0] = replacement
        );
        check(largeFluids.getTanks() == 8,
            "large cauldron did not expose 8 fluid layers: " + largeFluids.getTanks());
        check(largeFluids.getTankCapacity(0) == 64_000,
            "large cauldron layer did not hold 64B: " + largeFluids.getTankCapacity(0));
        List<Fluid> layers = List.of(
            Fluids.WATER,
            PlasticraftFluids.PLASTIC_OIL.get(),
            PlasticraftFluids.CRUDE_OIL_ACID.get(),
            PlasticraftFluids.HIGH_HEAT_FUEL.get(),
            PlasticraftFluids.UNIVERSAL_PLASTIC_MELT.get(),
            PlasticraftFluids.ENGINEERING_PLASTIC_MELT.get(),
            PlasticraftFluids.HEAT_RESISTANT_PLASTIC_MELT.get(),
            PlasticraftFluids.CLEAR_PLASTIC_MELT.get()
        );
        check(largeFluids.fill(new FluidStack(layers.getFirst(), 70_000), FluidTransfer.EXECUTE) == 64_000,
            "large cauldron bottom layer did not cap at 64B");
        for (int layer = 1; layer < layers.size(); layer++) {
            check(largeFluids.fill(new FluidStack(layers.get(layer), 1000), FluidTransfer.EXECUTE) == 1000,
                "large cauldron rejected fluid layer " + layer);
        }
        check(largeFluids.fill(new FluidStack(PlasticraftFluids.LIQUID_HIGH_VISCOSITY_RESIN.get(), 1000),
            FluidTransfer.EXECUTE) == 0,
            "large cauldron accepted a ninth fluid layer");
        check(!largeFluids.isFluidValid(0, new FluidStack(PlasticraftFluids.LIQUID_HIGH_VISCOSITY_RESIN.get(), 1000))
            && largeFluids.isFluidValid(0, new FluidStack(layers.getLast(), 1000)), "已满八层时流体接口的预检与灌入行为不一致");
        try (var tx = Transaction.openRoot()) {
            var low = largeFluids.sideAccess(500);
            var upper = FluidResource.of(layers.getLast());
            check(low.insert(0, upper, 100, tx) == 100 && low.extract(0, upper, 100, tx) == 0,
                "底层侧面未能补充上层已有流体，或越过点击高度抽取了上层流体");
        }
        check(largeFluids.getFluidInTank(7).getAmount() == 1000, "侧面补液事务取消后未恢复原液量");
        check(largeFluids.getBottomFluid().is(layers.getFirst()),
            "large cauldron changed its bottom layer");
        check(largeFluids.drain(500, FluidTransfer.EXECUTE).is(layers.getLast()),
            "large cauldron amount drain did not start at the top layer");
        check(largeFluids.getFluidInTank(7).getAmount() == 500,
            "large cauldron drained the wrong layer: " + largeFluids.getFluidInTank(7).getAmount());
        check(largeFluids.bottomAccess().drain(1000, FluidTransfer.EXECUTE).is(layers.getFirst()),
            "the bottom layer view drained a different layer");
        check(largeFluids.getFluidInTank(0).getAmount() == 63_000,
            "the bottom layer view drained the wrong amount: " + largeFluids.getFluidInTank(0).getAmount());
        check(handleFluids(large).size() == 8,
            "large cauldron lost a fluid layer in external storage: " + handleFluids(large).size());
        helper.succeed();
    }

    @GameTest(timeoutTicks = 20)
    @EmptyTemplate(value = "13x8x9", floor = true)
    @TestHolder(description = "大型锅完整拾取后通过物品存档与网络同步保留超量堆叠，重复放置的副本相互独立")
    static void copiedLargeCauldronOwnsItsContents(ExtendedGameTestHelper helper) {
        var data = completeData(cauldronModel(MoldingProductTypes.CAULDRON_ID, 2, 41, 8));
        var source = createProduct(helper, new BlockPos(3, 2, 4), data, PlasticMaterial.UNIVERSAL, DyeColor.WHITE);
        source.getMoldedItemHandler().insertItem(32, new ItemStack(Items.STICK, 576), false);
        source.getMoldedFluidHandler().fill(new FluidStack(Fluids.WATER, 1000), FluidTransfer.EXECUTE);
        var ops = helper.getLevel().registryAccess().createSerializationContext(NbtOps.INSTANCE);
        var encoded = ItemStack.CODEC.encodeStart(ops, source.getCompletePickResult()).getOrThrow();
        ItemStack saved = ItemStack.CODEC.parse(ops, encoded).getOrThrow();
        var buffer = new RegistryFriendlyByteBuf(Unpooled.buffer(), helper.getLevel().registryAccess(), ConnectionType.NEOFORGE);
        ItemStack copied;
        try {
            ItemStack.STREAM_CODEC.encode(buffer, saved);
            copied = ItemStack.STREAM_CODEC.decode(buffer);
        } finally {
            buffer.release();
        }
        var clone = createProduct(helper, new BlockPos(9, 2, 4), copied, PlasticMaterial.UNIVERSAL, DyeColor.WHITE);
        check(clone.getMoldedItemHandler().getStackInSlot(32).getCount() == 576, "大锅完整复制后超量堆叠被截断");
        source.getMoldedFluidHandler().drain(1000, FluidTransfer.EXECUTE);
        clone.getMoldedItemHandler().extractItem(32, 3, false);
        check(clone.getMoldedItemHandler().getStackInSlot(32).getCount() == 573
            && source.getMoldedItemHandler().getStackInSlot(32).getCount() == 576, "复制的大锅与原锅共享了物品槽");
        check(source.getMoldedFluidHandler().getBottomFluid().isEmpty()
            && clone.getMoldedFluidHandler().getBottomFluid().getAmount() == 1000, "复制的大锅与原锅互相覆盖流体");
        ItemAccess carrier = ItemAccess.forStack(copied);
        var inventory = PlasticraftTestData.items(carrier.getCapability(Capabilities.Item.ITEM));
        check(inventory != null && inventory.extractItem(32, 1, false).getCount() == 1, "无法操作手持大锅的原料槽");
        var held = carrier.getResource().toStack();
        var item = (AbstractPlasticEntityItem<?>) held.getItem();
        var player = helper.makeMockPlayer(GameType.CREATIVE);
        BlockPos pos = helper.absolutePos(new BlockPos(6, 1, 4));
        var hit = new BlockHitResult(Vec3.atCenterOf(pos), Direction.UP, pos, false);
        var first = (UniversalPlasticEntity) item.createPlacementEntity(helper.getLevel(), player, held, hit);
        var second = (UniversalPlasticEntity) item.createPlacementEntity(helper.getLevel(), player, held, hit);
        if (first == null || second == null) {
            helper.fail("创造玩家未能连续放置两口大锅");
            return;
        }
        first.getMoldedItemHandler().extractItem(32, 1, false);
        check(first.getMoldedItemHandler().getStackInSlot(32).getCount() == 574
            && second.getMoldedItemHandler().getStackInSlot(32).getCount() == 575
            && inventory.getStackInSlot(32).getCount() == 575, "手持大锅被自动化操作后重复放置又共享了库存");
        clone.beginRecipeProcessing();
        try {
            try (var tx = Transaction.openRoot()) {
                clone.getMoldedItemHandler().extract(32, ItemResource.of(Items.STICK), 5, tx);
                check(clone.getMoldedItemHandler().getStackInSlot(32).getCount() == 568, "加工中的暂存扣量不可见");
            }
            check(clone.getMoldedItemHandler().getStackInSlot(32).getCount() == 573, "取消转移后未恢复加工中的库存");
        } finally {
            clone.finishRecipeProcessing();
        }
        clone.beginRecipeProcessing();
        try (var tx = Transaction.openRoot()) {
            try {
                check(clone.getMoldedItemHandler().extract(32, ItemResource.of(Items.STICK), 4, tx) == 4, "大锅暂存取物失败");
            } finally {
                clone.finishRecipeProcessing();
            }
        }
        check(clone.getMoldedItemHandler().getStackInSlot(32).getCount() == 573, "加工先结束时外层取消未撤销物品扣量");
        helper.succeed();
    }

    @GameTest(timeoutTicks = 20)
    @EmptyTemplate(value = "7x5x7", floor = true)
    @TestHolder(description = "Creative pick returns an empty molded cauldron normally and preserves its full state with control")
    static void creativePickSeparatesMoldedCauldronContents(ExtendedGameTestHelper helper) {
        MoldedPlasticData sourceData = completeData(cauldronModel(MoldingProductTypes.CAULDRON_ID, 17, 12, 12));
        UniversalPlasticEntity source = createProduct(
            helper,
            new BlockPos(1, 1, 1),
            sourceData,
            PlasticMaterial.ENGINEERING,
            DyeColor.CYAN
        );
        source.setMagnetized(true);
        check(source.getMoldedItemHandler().insertItem(8, new ItemStack(Items.DIAMOND, 3), false).isEmpty(),
            "molded cauldron rejected a pick-state input item");
        check(source.getMoldedFluidHandler().fill(
            new FluidStack(PlasticraftFluids.HIGH_HEAT_FUEL.get(), 500),
            FluidTransfer.EXECUTE
        ) == 500, "molded cauldron rejected a pick-state fluid");
        source.anvilcraft$setIgnited(true);
        check(source.anvilcraft$isIgnited(), "molded cauldron did not retain its ignited state before pick");

        ItemStack initial = source.getPickResult();
        ItemStack complete = source.getCompletePickResult();
        MoldedPlasticData initialData = MoldedPlasticData.get(initial).orElseThrow(
            () -> helper.assertionException("normal creative pick lost molded cauldron data")
        );
        MoldedPlasticData completeData = MoldedPlasticData.get(complete).orElseThrow(
            () -> helper.assertionException("control creative pick lost molded cauldron data")
        );

        check(initialData.finalType().equals(sourceData.finalType())
                && initialData.capacity() == sourceData.capacity()
                && initialData.modelHash().equals(sourceData.modelHash()),
            "normal creative pick changed the molded cauldron identity");
        check(PlasticItemData.getMaterial(initial).equals(PlasticMaterial.ENGINEERING.key()),
            "normal creative pick changed the plastic material");
        check(PlasticMeltColor.get(initial) == DyeColor.CYAN,
            "normal creative pick changed the plastic color");
        check(PlasticItemData.isMagnetized(initial), "normal creative pick lost magnetization");
        check(initialData.contents().isEmpty()
                && initialData.storageId().isEmpty()
                && initialData.summary().isVacant(),
            "normal creative pick retained molded cauldron contents");
        check(MoldedPlasticCauldronState.get(initial).isEmpty(),
            "normal creative pick retained molded cauldron runtime state");
        check(completeData.storageId().isEmpty(), "完整复制的锅仍引用原锅仓储");
        check(MoldedPlasticCauldronState.get(complete).map(MoldedPlasticCauldronState::ignited).orElse(false),
            "control creative pick did not retain the ignited cauldron state");

        UniversalPlasticEntity restoredComplete = createProduct(
            helper,
            new BlockPos(4, 1, 4),
            complete,
            PlasticMaterial.ENGINEERING,
            DyeColor.CYAN
        );
        check(restoredComplete.getMoldedItemHandler().getStackInSlot(8).is(Items.DIAMOND)
                && restoredComplete.getMoldedItemHandler().getStackInSlot(8).getCount() == 3,
            "control creative pick did not restore molded cauldron items");
        check(restoredComplete.plasticraft$bottomFluid().is(PlasticraftFluids.HIGH_HEAT_FUEL.get())
                && restoredComplete.plasticraft$bottomFluid().getAmount() == 500,
            "control creative pick did not restore molded cauldron fluid");
        check(restoredComplete.anvilcraft$isIgnited(),
            "control creative pick did not restore molded cauldron ignition");
        restoredComplete.getMoldedItemHandler().extractItem(8, 1, false);
        check(source.getMoldedItemHandler().getStackInSlot(8).getCount() == 3, "从复制的锅中取物改变了原锅库存");

        UniversalPlasticEntity restoredInitial = createProduct(
            helper,
            new BlockPos(4, 1, 1),
            initial,
            PlasticMaterial.ENGINEERING,
            DyeColor.CYAN
        );
        check(restoredInitial.getMoldedItemHandler().getStackInSlot(8).isEmpty()
                && restoredInitial.plasticraft$bottomFluid().isEmpty()
                && !restoredInitial.anvilcraft$isIgnited(),
            "normal creative pick did not restore an empty molded cauldron");
        helper.succeed();
    }

    @GameTest(timeoutTicks = 20)
    @EmptyTemplate(value = "7x5x7", floor = true)
    @TestHolder(description = "自由和胶合储罐的两种创造中键都复制独立的流体快照")
    static void creativePickCopiesMoldedTankContents(ExtendedGameTestHelper helper) {
        var data = fullData(model(MoldingProductTypes.TANK_ID));
        var sourcePos = new BlockPos(2, 2, 2);
        var source = createProduct(helper, sourcePos, data, PlasticMaterial.ENGINEERING, DyeColor.CYAN);
        var fluid = source.getMoldedFluidHandler();
        var execute = FluidTransfer.EXECUTE;
        check(fluid.fill(new FluidStack(Fluids.WATER, 400), execute) == 400
            && fluid.fill(new FluidStack(Fluids.LAVA, 200), execute) == 200, "源储罐无法存入两层流体");
        var storage = source.getMoldedData().flatMap(MoldedPlasticData::storageId);
        check(storage.isPresent(), "源储罐未建立仓储");
        List<ItemStack> picks = new ArrayList<>(List.of(source.getPickResult(), source.getCompletePickResult()));
        var level = helper.getLevel();
        var absolute = helper.absolutePos(sourcePos);
        check(BondedFallingBlocks.putPatch(level, absolute.below(), Direction.UP)
            && AdhesiveBondingService.bondEntityFromPatch(level, source, absolute.below(), Direction.UP), "储罐无法胶合");
        var bonded = (BondedEntityBlockEntity) level.getBlockEntity(absolute);
        var fixed = (UniversalPlasticEntity) bonded.getOrCreateRenderEntity();
        var state = level.getBlockState(absolute);
        Player player = helper.makeMockPlayer(GameType.CREATIVE);
        for (boolean complete : new boolean[]{false, true}) {
            picks.add(state.getBlock().getCloneItemStack(level, absolute, state, complete, player));
        }
        for (int index = 0; index < picks.size(); index++) {
            var picked = picks.get(index);
            var snapshot = MoldedPlasticData.get(picked).orElseThrow();
            String mode = switch (index) {
                case 0 -> "自由储罐普通中键";
                case 1 -> "自由储罐 Ctrl 中键";
                case 2 -> "胶合储罐普通中键";
                default -> "胶合储罐 Ctrl 中键";
            };
            var fluids = snapshot.contents().fluids();
            check(snapshot.storageId().isEmpty() && fluids.size() == 2
                && fluids.getFirst().is(Fluids.WATER) && fluids.getFirst().getAmount() == 400
                && fluids.getLast().is(Fluids.LAVA) && fluids.getLast().getAmount() == 200, mode + "丢失流体或仍与源仓储共享 ID");
            var duplicate = createProduct(helper, new BlockPos(4, 2, 4), picked);
            var drained = duplicate.getMoldedFluidHandler().drain(200, execute);
            check(drained.is(Fluids.LAVA) && drained.getAmount() == 200, mode + "放置后的储罐未恢复顶层流体");
            var copiedStorage = duplicate.getMoldedData().flatMap(MoldedPlasticData::storageId);
            check(copiedStorage.isPresent() && !copiedStorage.equals(storage), mode + "修改复制品时复用了源仓储 ID");
            var original = fixed.getMoldedFluidHandler();
            check(original.getFluidInTank(1).getAmount() == 200 && original.getFluidInTank(0).getAmount() == 400
                && fixed.getMoldedData().flatMap(MoldedPlasticData::storageId).equals(storage), mode + "修改了源储罐");
            duplicate.discard();
        }
        helper.succeed();
    }

    @GameTest(timeoutTicks = 20)
    @EmptyTemplate(value = "7x5x7", floor = true)
    @TestHolder(description = "Molded tanks and cauldrons retain lava for every plastic material")
    static void fluidContainersRetainLavaForEveryMaterial(ExtendedGameTestHelper helper) {
        MoldedPlasticData tank = fullData(model(MoldingProductTypes.TANK_ID));
        MoldedPlasticData cauldron = completeData(cauldronModel(MoldingProductTypes.CAULDRON_ID, 17, 12, 12));
        MoldedPlasticData largeCauldron = completeData(cauldronModel(MoldingProductTypes.CAULDRON_ID, 2, 41, 8));
        for (PlasticMaterial material : PlasticMaterial.values()) {
            checkLavaStorage(tank, material, "tank");
            checkLavaStorage(cauldron, material, "cauldron");
            checkLavaStorage(largeCauldron, material, "large cauldron");
            checkCauldronEntityLavaStorage(helper, cauldron, material, "cauldron");
            checkCauldronEntityLavaStorage(helper, largeCauldron, material, "large cauldron");
        }
        helper.succeed();
    }

    /** 普通锅只有一层流体，因此只让可分层的载体预装水来验证熔岩会保留已有内容。 */
    private static void checkLavaStorage(
        MoldedPlasticData template,
        PlasticMaterial material,
        String carrier
    ) {
        final MoldedPlasticData[] holder = {template.withMaterial(new FluidStack(material.melt(), 250))};
        MoldedPlasticFluidHandler fluids = new MoldedPlasticFluidHandler(
            () -> Optional.of(holder[0]),
            replacement -> holder[0] = replacement
        );
        PlasticCauldronLayout layout = PlasticCauldronLayout.of(holder[0].finalType());
        int portion = Math.min(1000, fluids.getTankCapacity(0));
        check(portion > 0, material.key() + " " + carrier + " had no usable capacity");
        int water = layout == null || layout.fluidLayers() > 1 ? portion : 0;
        if (water > 0) {
            check(fluids.fill(new FluidStack(Fluids.WATER, water), FluidTransfer.EXECUTE) == water,
                material.key() + " " + carrier + " rejected water before the lava check");
        }

        check(fluids.fill(new FluidStack(Fluids.LAVA, portion), FluidTransfer.SIMULATE) == portion,
            material.key() + " " + carrier + " reported the wrong simulated lava transfer");
        check(fluids.fill(new FluidStack(Fluids.LAVA, portion), FluidTransfer.EXECUTE) == portion,
            material.key() + " " + carrier + " reported the wrong executed lava transfer");
        check(fluids.getFluidInTank(water > 0 ? 1 : 0).is(Fluids.LAVA),
            material.key() + " " + carrier + " did not retain lava");
        if (water > 0) {
            check(fluids.getFluidInTank(0).is(Fluids.WATER),
                material.key() + " " + carrier + " lost the layer below its lava");
        }
        fluids.discardFluids();
        check(holder[0].storageId().isEmpty(),
            material.key() + " " + carrier + " leaked its storage id after cleanup");
    }

    /** 用真实成型锅验证熔岩存储与外部仓储清理。 */
    private static void checkCauldronEntityLavaStorage(
        ExtendedGameTestHelper helper,
        MoldedPlasticData template,
        PlasticMaterial material,
        String carrier
    ) {
        MoldedPlasticData data = template.withMaterial(new FluidStack(
            material.melt(),
            template.material().getAmount()
        ));
        UniversalPlasticEntity entity = createProduct(
            helper,
            new BlockPos(3, 2, 3),
            data,
            material
        );
        PlasticCauldronLayout layout = PlasticCauldronLayout.of(data.finalType());
        check(layout != null, material.key() + " " + carrier + " lost its cauldron layout");
        check(entity.getMoldedItemHandler().insertItem(
            layout.outputSlots(),
            new ItemStack(Items.DIAMOND),
            false
        ).isEmpty(), material.key() + " " + carrier + " rejected its storage cleanup marker");
        UUID storageId = entity.getMoldedData().flatMap(MoldedPlasticData::storageId).orElseThrow(() ->
            helper.assertionException(material.key() + " " + carrier + " did not allocate external storage")
        );
        var server = helper.getLevel().getServer();
        check(server != null, "game test level has no server");
        check(PlasticraftStorages.get(server).get(storageId).isPresent(),
            material.key() + " " + carrier + " storage marker was not persisted");

        PlasticraftTestData.FluidsView fluids = PlasticraftTestData.fluids(entity.getFluidHandler());
        int portion = Math.min(1000, fluids.getTankCapacity(0));
        check(portion > 0, material.key() + " " + carrier + " entity had no usable fluid capacity");
        FluidStack lava = new FluidStack(Fluids.LAVA, portion);
        check(fluids.fill(lava, FluidTransfer.SIMULATE) == portion,
            material.key() + " " + carrier + " entity reported the wrong simulated lava transfer");
        check(entity.isAlive(), material.key() + " " + carrier + " entity was destroyed by simulated lava");

        check(fluids.fill(lava, FluidTransfer.EXECUTE) == portion,
            material.key() + " " + carrier + " entity reported the wrong executed lava transfer");
        check(entity.isAlive(), material.key() + " " + carrier + " entity was destroyed by lava");
        check(fluids.getFluidInTank(0).is(Fluids.LAVA)
                && fluids.getFluidInTank(0).getAmount() == portion,
            material.key() + " " + carrier + " entity did not retain lava");
        entity.getMoldedItemHandler().extractItem(layout.outputSlots(), 1, false);
        entity.getMoldedFluidHandler().discardFluids();
        check(entity.getMoldedData().flatMap(MoldedPlasticData::storageId).isEmpty(),
            material.key() + " " + carrier + " entity retained its storage id after cleanup");
        entity.discard();
        check(PlasticraftStorages.get(server).get(storageId).isEmpty(),
            material.key() + " " + carrier + " leaked its external storage record");
    }

    @GameTest(timeoutTicks = 20)
    @EmptyTemplate(value = "3x3x3", floor = true)
    @TestHolder(description = "Only empty molded storage products can stack")
    static void storageContentsPreventStacking(ExtendedGameTestHelper helper) {
        MoldedPlasticData chestData = fullData(model(MoldingProductTypes.CRATE_ID));
        ItemStack chest = PlasticraftBlocks.UNIVERSAL_PLASTIC.asStack();
        MoldedPlasticData.set(chest, chestData);
        check(chest.getMaxStackSize() > 1, "empty molded chest could not stack");
        MoldedPlasticItemHandler items = new MoldedPlasticItemHandler(
            () -> MoldedPlasticData.get(chest),
            replacement -> MoldedPlasticData.set(chest, replacement)
        );
        check(items.insertItem(0, new ItemStack(Items.DIAMOND), false).isEmpty(),
            "stacking chest rejected a valid item");
        check(chest.getMaxStackSize() == 1, "non-empty molded chest remained stackable");

        MoldedPlasticData tankData = fullData(model(MoldingProductTypes.TANK_ID));
        ItemStack tank = PlasticraftBlocks.UNIVERSAL_PLASTIC.asStack();
        MoldedPlasticData.set(tank, tankData);
        check(tank.getMaxStackSize() > 1, "empty molded tank could not stack");
        MoldedPlasticFluidHandler fluids = new MoldedPlasticFluidHandler(
            () -> MoldedPlasticData.get(tank),
            replacement -> MoldedPlasticData.set(tank, replacement)
        );
        check(fluids.fill(new FluidStack(Fluids.WATER, 1000), FluidTransfer.EXECUTE) == 1000,
            "stacking tank rejected a valid fluid");
        check(tank.getMaxStackSize() == 1, "non-empty molded tank remained stackable");
        var original = PlasticraftTestData.fluids(ItemAccess.forStack(tank).getCapability(Capabilities.Fluid.ITEM));
        int before = original.getFluidInTank(0).getAmount();
        var external = new FluidStacksResourceHandler(1, 2000);
        try (var tx = Transaction.openRoot()) {
            check(ResourceHandlerUtil.move(original.handler(), external, resource -> true, 1, tx) == 1,
                "成型储罐无法模拟排液");
        }
        check(original.getFluidInTank(0).getAmount() == before && external.getAmountAsInt(0) == 0,
            "模拟排液改变了成型储罐或目标罐");
        external.set(0, FluidResource.of(Fluids.WATER), 100);
        try (var tx = Transaction.openRoot()) {
            check(ResourceHandlerUtil.move(external, original.handler(), resource -> true, 1, tx) == 1,
                "成型储罐无法模拟灌装");
        }
        check(original.getFluidInTank(0).getAmount() == before && external.getAmountAsInt(0) == 100,
            "模拟灌装改变了成型储罐或来源罐");
        var fresh = PlasticraftBlocks.UNIVERSAL_PLASTIC.asStack();
        MoldedPlasticData.set(fresh, tankData);
        var filled = fresh.copy();
        var container = ItemAccess.forStack(filled).getCapability(Capabilities.Fluid.ITEM);
        check(ResourceHandlerUtil.move(external, container, resource -> true, 75, null) == 75
            && external.getAmountAsInt(0) == 25 && MoldedPlasticData.get(filled).orElseThrow().storageId().isEmpty(),
            "单件储罐未随物品携带实际灌入的流体");
        check(ResourceHandlerUtil.move(container, external, resource -> true, 75, null) == 75
            && external.getAmountAsInt(0) == 100 && ItemStack.isSameItemSameComponents(fresh, filled),
            "排空的储罐无法重新与原始空罐合堆");
        checkWorldStorageTransactions(helper);
        helper.succeed();
    }

    private static void checkWorldStorageTransactions(ExtendedGameTestHelper helper) {
        var data = completeData(cauldronModel(MoldingProductTypes.CAULDRON_ID, 17, 12, 12));
        ItemStack product = PlasticraftBlocks.UNIVERSAL_PLASTIC.asStack();
        MoldedPlasticData.set(product, data);
        ItemAccess carrier = ItemAccess.forStack(product);
        var items = new MoldedPlasticItemHandler(carrier);
        var fluids = new MoldedPlasticFluidHandler(carrier);
        var warehouses = PlasticraftStorages.get(helper.getLevel().getServer());
        var iron = ItemResource.of(Items.IRON_INGOT);
        var water = FluidResource.of(Fluids.WATER);
        int slot = PlasticCauldronLayout.NORMAL.outputSlots();

        UUID abandonedId;
        try (var tx = Transaction.openRoot()) {
            check(items.insert(slot, iron, 9, tx) == 9, "新仓储没有接受首批铁锭");
            abandonedId = MoldedPlasticData.get(carrier.getResource().toStack()).orElseThrow().storageId().orElseThrow();
            check(fluids.insert(water, 100, tx) == 100 && items.insert(slot, iron, 3, tx) == 3,
                "两个能力未在同一载体内连续写入");
            checkWorldStorage(carrier, warehouses, abandonedId, slot, 12, 100);
        }
        var empty = MoldedPlasticData.get(carrier.getResource().toStack()).orElseThrow();
        check(warehouses.get(abandonedId).isEmpty() && empty.storageId().isEmpty() && empty.summary().isVacant(),
            "首笔事务回滚后残留新仓储、载体编号或内容摘要");

        try (var tx = Transaction.openRoot()) {
            check(items.insert(slot, iron, 10, tx) == 10 && fluids.insert(water, 100, tx) == 100,
                "成型锅没有同时接收物品与流体");
            tx.commit();
        }
        UUID id = MoldedPlasticData.get(carrier.getResource().toStack()).orElseThrow().storageId().orElseThrow();
        try (var tx = Transaction.openRoot()) {
            check(items.extract(slot, iron, 2, tx) == 2 && items.extract(slot, iron, 3, tx) == 3,
                "同一仓储编号在外层事务中无法连续抽取");
            checkWorldStorage(carrier, warehouses, id, slot, 5, 100);
        }
        checkWorldStorage(carrier, warehouses, id, slot, 10, 100);

        try (var tx = Transaction.openRoot()) {
            check(items.extract(slot, iron, 2, tx) == 2, "外层事务未扣除铁锭");
            try (var nested = Transaction.open(tx)) {
                check(items.extract(slot, iron, 3, nested) == 3 && fluids.extract(water, 40, nested) == 40,
                    "嵌套事务未同时扣除铁锭与水");
                checkWorldStorage(carrier, warehouses, id, slot, 5, 60);
            }
            checkWorldStorage(carrier, warehouses, id, slot, 8, 100);
            tx.commit();
        }
        checkWorldStorage(carrier, warehouses, id, slot, 8, 100);
        try (var tx = Transaction.openRoot()) {
            check(items.extract(slot, iron, 8, tx) == 8 && fluids.extract(water, 100, tx) == 100,
                "已提交的成型锅库存无法取空");
            tx.commit();
        }
        var cleared = MoldedPlasticData.get(carrier.getResource().toStack()).orElseThrow();
        check(warehouses.get(id).isEmpty() && cleared.storageId().isEmpty() && cleared.summary().isVacant(),
            "成型锅取空后残留世界仓储或载体摘要");
    }

    private static void checkWorldStorage(ItemAccess carrier, PlasticraftStorages warehouses, UUID id,
                                          int slot, int iron, int water) {
        var data = MoldedPlasticData.get(carrier.getResource().toStack()).orElseThrow();
        var stored = warehouses.get(id).orElseThrow();
        check(data.storageId().filter(id::equals).isPresent(), "事务改变了载体引用的仓储编号");
        check(stored.itemInSlot(slot).is(Items.IRON_INGOT) && stored.itemInSlot(slot).getCount() == iron,
            "世界仓储中的铁锭数量错误");
        var layers = data.contents().fluids();
        check(stored.fluids().isEmpty() && layers.size() == 1 && layers.getFirst().is(Fluids.WATER)
            && layers.getFirst().getAmount() == water, "流体应随物品事务更新，不能重复写入世界仓储");
        var summary = data.summary();
        check(summary.items().size() == 1 && summary.items().getFirst().count() == iron
            && summary.totalFluid() == water, "载体摘要与世界仓储内容不一致");
    }

    @GameTest(timeoutTicks = 20)
    @EmptyTemplate(value = "8x5x6", floor = true)
    @TestHolder(description = "回收自由储罐和拆除黏合储罐时流体随物品移交，原仓储清空")
    static void tankRecoveryTransfersFluids(ExtendedGameTestHelper helper) {
        var data = fullData(model(MoldingProductTypes.TANK_ID));
        var level = helper.getLevel();
        var player = helper.makeMockPlayer(GameType.SURVIVAL);
        player.setShiftKeyDown(true);
        player.setItemInHand(InteractionHand.MAIN_HAND, PlasticraftItems.RESIN_ANVIL_HAMMER.asStack());
        for (boolean bonded : List.of(false, true)) {
            var pos = new BlockPos(bonded ? 5 : 2, 2, 2);
            var absolute = helper.absolutePos(pos);
            var tank = createProduct(helper, pos, data, PlasticMaterial.ENGINEERING, DyeColor.CYAN);
            check(tank.getMoldedFluidHandler().fill(new FluidStack(Fluids.WATER, 350), FluidTransfer.EXECUTE) == 350,
                "成型储罐未能灌入测试用水");
            var storage = tank.getMoldedData().flatMap(MoldedPlasticData::storageId).orElseThrow();
            ItemStack recovered = ItemStack.EMPTY;
            if (bonded) {
                check(BondedFallingBlocks.putPatch(level, absolute.below(), Direction.UP)
                    && AdhesiveBondingService.bondEntityFromPatch(level, tank, absolute.below(), Direction.UP), "胶合储罐失败");
                check(level.destroyBlock(absolute, true), "拆除黏合储罐失败");
                for (var drop : level.getEntitiesOfClass(ItemEntity.class, new AABB(absolute).inflate(1))) {
                    if (MoldedPlasticData.get(drop.getItem()).isPresent()) {
                        recovered = drop.getItem();
                    }
                }
            } else {
                check(tank.interact(player, InteractionHand.MAIN_HAND).consumesAction(), "锤子回收储罐失败");
                for (int slot = 0; slot < player.getInventory().getContainerSize(); slot++) {
                    var stack = player.getInventory().getItem(slot);
                    if (MoldedPlasticData.get(stack).isPresent()) {
                        recovered = stack;
                    }
                }
            }
            check(MoldedPlasticData.get(recovered).filter(value -> value.storageId().isEmpty()).isPresent()
                && PlasticraftTestData.fluids(ItemAccess.forStack(recovered)
                    .getCapability(Capabilities.Fluid.ITEM)).getFluidInTank(0).getAmount() == 350
                && PlasticraftStorages.get(level.getServer()).get(storage).isEmpty(), "回收储罐丢失流体或残留仓储，黏合 " + bonded);
        }
        helper.succeed();
    }

    @GameTest(timeoutTicks = 20)
    @EmptyTemplate(value = "5x4x5", floor = true)
    @TestHolder(description = "Hammer recovery and placement keep the same molded storage id")
    static void storageIdSurvivesHammerAndPlace(ExtendedGameTestHelper helper) {
        ItemStack stack = PlasticraftBlocks.UNIVERSAL_PLASTIC.asStack();
        MoldedPlasticData.set(stack, fullData(model(MoldingProductTypes.CRATE_ID)));
        MoldedPlasticItemHandler items = new MoldedPlasticItemHandler(
            () -> MoldedPlasticData.get(stack),
            replacement -> MoldedPlasticData.set(stack, replacement)
        );
        check(items.insertItem(0, new ItemStack(Items.DIAMOND, 2), false).isEmpty(),
            "placed chest rejected a valid item");
        UUID storageId = MoldedPlasticData.get(stack).flatMap(MoldedPlasticData::storageId).orElseThrow(
            () -> helper.assertionException("filled chest did not allocate a storage id")
        );

        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        player.setItemInHand(InteractionHand.MAIN_HAND, stack);
        BlockPos clicked = helper.absolutePos(new BlockPos(2, 1, 2));
        InteractionResult placed = stack.useOn(new UseOnContext(
            helper.getLevel(),
            player,
            InteractionHand.MAIN_HAND,
            stack,
            new BlockHitResult(Vec3.atCenterOf(clicked).add(0d, 0.5D, 0d), Direction.UP, clicked, false)
        ));
        check(placed.consumesAction(), "filled chest item was not placed");
        UniversalPlasticEntity entity = helper.getLevel().getEntitiesOfClass(
            UniversalPlasticEntity.class,
            new AABB(clicked.above()).inflate(0.2D)
        ).stream().findFirst().orElseThrow(() ->
            helper.assertionException("placed chest entity was not created")
        );
        check(entity.getMoldedData().flatMap(MoldedPlasticData::storageId).equals(Optional.of(storageId)),
            "placing a filled chest allocated a new storage id");
        check(entity.getMoldedItemHandler().getStackInSlot(0).is(Items.DIAMOND),
            "placed chest lost its stored item");

        player.setShiftKeyDown(true);
        player.setItemInHand(InteractionHand.MAIN_HAND, PlasticraftItems.RESIN_ANVIL_HAMMER.asStack());
        check(entity.interact(player, InteractionHand.MAIN_HAND).consumesAction(),
            "hammer did not recover the placed chest");
        final ItemStack[] recovered = {ItemStack.EMPTY};
        for (int slot = 0; slot < player.getInventory().getContainerSize(); slot++) {
            ItemStack candidate = player.getInventory().getItem(slot);
            if (MoldedPlasticData.get(candidate).isPresent()) {
                recovered[0] = candidate;
                break;
            }
        }
        check(!recovered[0].isEmpty(), "hammer recovery did not return a molded chest");
        check(MoldedPlasticData.get(recovered[0]).flatMap(MoldedPlasticData::storageId).equals(Optional.of(storageId)),
            "hammer recovery allocated a new storage id");
        check(new MoldedPlasticItemHandler(
            () -> MoldedPlasticData.get(recovered[0]),
            replacement -> MoldedPlasticData.set(recovered[0], replacement)
        ).getStackInSlot(0).getCount() == 2, "hammer recovery lost the stored item");
        helper.succeed();
    }

    @GameTest(timeoutTicks = 20)
    @EmptyTemplate(value = "5x4x5", floor = true)
    @TestHolder(description = "Entity summary sync omits full chest slots")
    static void summarySyncOmitsFullSlots(ExtendedGameTestHelper helper) {
        ItemStack stack = PlasticraftBlocks.UNIVERSAL_PLASTIC.asStack();
        EditableMoldingModel chestModel = largeModel(MoldingProductTypes.CRATE_ID);
        var baked = MoldingModelBaker.bake(chestModel);
        int melt = baked.analysis().minimumMeltMillibuckets();
        MoldedPlasticData.set(stack, MoldedPlasticData.manufacture(
            chestModel,
            baked,
            new FluidStack(PlasticraftFluids.UNIVERSAL_PLASTIC_MELT.get(), melt),
            melt
        ));
        MoldedPlasticItemHandler items = new MoldedPlasticItemHandler(
            () -> MoldedPlasticData.get(stack),
            replacement -> MoldedPlasticData.set(stack, replacement)
        );
        List<Item> samples = List.of(
            Items.DIRT,
            Items.COBBLESTONE,
            Items.SAND,
            Items.GRAVEL,
            Items.OAK_LOG,
            Items.SPRUCE_LOG,
            Items.BIRCH_LOG,
            Items.JUNGLE_LOG,
            Items.ACACIA_LOG
        );
        for (int slot = 0; slot < samples.size(); slot++) {
            check(items.insertItem(slot, new ItemStack(samples.get(slot)), false).isEmpty(),
                "summary chest rejected " + samples.get(slot));
        }
        UniversalPlasticEntity entity = createProduct(helper, new BlockPos(2, 2, 2), stack);
        MoldedPlasticContentSummary summary = entity.getMoldedContentSummary();
        check(summary.occupiedSlots() == samples.size(),
            "entity summary lost occupied slot count: " + summary.occupiedSlots());
        check(summary.items().size() == MoldedPlasticContentSummary.MAX_VISIBLE_ENTRIES,
            "entity summary did not cap visible item types");
        check(summary.omittedItemTypes() == 1, "entity summary did not report omitted item types");
        check(entity.getMoldedData().orElseThrow().contents().items().isEmpty(),
            "entity synced the complete chest slot list");
        helper.succeed();
    }

    @GameTest(timeoutTicks = 20)
    @EmptyTemplate(value = "3x3x3", floor = true)
    @TestHolder(description = "板条箱拒绝递归容器，按物品类型合并并保存成型容量")
    static void debugCrateStorageContract(ExtendedGameTestHelper helper) {
        EditableMoldingModel model = new EditableMoldingModel(
            EditableMoldingModel.CURRENT_FORMAT_VERSION,
            "Creative oversized chest",
            MoldingProductTypes.CRATE_ID,
            List.of(MoldingElement.cube("Solid", vec(0, 0, 0), vec(100, 100, 100))),
            List.of()
        );
        MoldedPlasticData product = MoldedPlasticData.manufacture(
            model,
            MoldingModelBaker.bake(model),
            FluidStack.EMPTY,
            0,
            false,
            true
        );
        check(product.capacity() == 2_000_000, "debug crate lost its volume-based storage capacity");
        ItemStack chest = PlasticraftBlocks.UNIVERSAL_PLASTIC.asStack();
        MoldedPlasticData.set(chest, product);
        var ops = helper.getLevel().registryAccess().createSerializationContext(NbtOps.INSTANCE);
        CompoundTag emptyTag = (CompoundTag) MoldedPlasticData.CODEC.encodeStart(ops, product).getOrThrow();
        check(!emptyTag.contains("storage_id"), "empty debug chest allocated a storage id");
        check(!emptyTag.getCompoundOrEmpty("contents").contains("items"),
            "empty debug chest persisted an inline item list");

        MoldedPlasticItemHandler items = new MoldedPlasticItemHandler(
            () -> MoldedPlasticData.get(chest),
            replacement -> MoldedPlasticData.set(chest, replacement)
        );
        ItemStack nested = PlasticraftBlocks.UNIVERSAL_PLASTIC.asStack();
        MoldedPlasticData.set(nested, fullData(model(MoldingProductTypes.CRATE_ID)));
        check(ItemStack.matches(items.insertItem(0, nested, false), nested),
            "debug chest accepted a recursive molded container");
        check(items.insertItem(0, new ItemStack(Items.DIAMOND, 4), false).isEmpty(),
            "板条箱未接受物品");
        check(items.insertItem(0, new ItemStack(Items.DIAMOND, 64), false).isEmpty(),
            "板条箱未合并相同物品");
        check(items.getStackInSlot(0).getCount() == 68, "板条箱未按类型合并超过一组的物品");
        UUID storageId = MoldedPlasticData.get(chest).flatMap(MoldedPlasticData::storageId).orElseThrow();
        MoldedPlasticCrateStorage storage = Storages.get().get(storageId, MoldedPlasticCrateStorage.class).orElseThrow();
        check(storage.getItems().getSpaceSize() == product.capacity(), "仓储容量未使用成型容量");
        var encoded = BaseStorage.CODEC.codec().encodeStart(ops, storage).getOrThrow();
        var restored = (MoldedPlasticCrateStorage) BaseStorage.CODEC.codec().parse(ops, encoded).getOrThrow();
        check(restored.getItems().getAmountAsInt(0) == 68, "仓储重载丢失合并物品");
        check(restored.getItems().getSpaceSize() == storage.getItems().getSpaceSize(), "仓储重载丢失容量");
        check(items.extractItem(0, 64, false).getCount() == 64, "板条箱未取出完整一组");
        check(items.extractItem(0, 4, false).getCount() == 4, "板条箱未取出余量");
        check(MoldedPlasticData.get(chest).flatMap(MoldedPlasticData::storageId).orElseThrow().equals(storageId),
            "板条箱清空后改变了仓储身份");
        check(storage.getItems().getSpace() == 0, "板条箱清空后仍占用容量");
        helper.succeed();
    }

    @GameTest(timeoutTicks = 20)
    @EmptyTemplate(value = "3x3x3", floor = true)
    @TestHolder(description = "Molded product names combine plastic material and final functional type")
    static void productNamesUseMaterialAndFinalType(ExtendedGameTestHelper helper) {
        checkProductName(MoldingProductTypes.NORMAL_ID, "item.anvilcraftplasticraft.molded_product_suffix.block");
        checkProductName(MoldingProductTypes.CRATE_ID, "screen.anvilcraftplasticraft.molding.type.crate");
        checkProductName(MoldingProductTypes.TANK_ID, "screen.anvilcraftplasticraft.molding.type.tank");
        checkProductName(MoldingProductTypes.ANVIL_ID, "screen.anvilcraftplasticraft.molding.type.anvil");
        checkProductName(MoldingProductTypes.CAULDRON_ID, "screen.anvilcraftplasticraft.molding.type.cauldron");
        // 大型锅由普通锅升级得到，名字必须跟随最终类型而不是请求类型
        checkProductName(
            cauldronModel(MoldingProductTypes.CAULDRON_ID, 2, 41, 8),
            "screen.anvilcraftplasticraft.molding.type.large_cauldron"
        );
        checkProductName(MoldingProductTypes.TRAY_ID, "screen.anvilcraftplasticraft.molding.type.tray");
        helper.succeed();
    }

    private static void checkProductName(
        Identifier type,
        String suffixKey
    ) {
        EditableMoldingModel selectedModel;
        if (MoldingProductTypes.ANVIL_ID.equals(type)) {
            selectedModel = anvilModel(type);
        } else if (MoldingProductTypes.TRAY_ID.equals(type)) {
            selectedModel = trayModel(type);
        } else if (MoldingProductTypes.CAULDRON_ID.equals(type)) {
            selectedModel = cauldronModel(type, 17, 12, 12);
        } else {
            selectedModel = model(type);
        }
        checkProductName(selectedModel, suffixKey);
    }

    private static void checkProductName(
        EditableMoldingModel model,
        String suffixKey
    ) {
        ItemStack stack = PlasticraftBlocks.UNIVERSAL_PLASTIC.asStack();
        MoldedPlasticData.set(stack, completeData(model));
        Component expected = Component.translatable(
            "item.anvilcraftplasticraft.molded_product_name",
            Component.translatable("material.anvilcraftplasticraft.universal_plastic"),
            Component.translatable(suffixKey)
        );
        check(stack.getHoverName().equals(expected),
            "molded product name did not combine material and final type: " + stack.getHoverName());
    }

    private static void checkCapacity(
        ExtendedGameTestHelper helper,
        Identifier type,
        int cavity,
        int expectedCapacity,
        boolean expectedValid
    ) {
        MoldingFunctionalAnalysis analysis = new MoldingFunctionalAnalysis(
            new MoldingVolumeMask(),
            1,
            cavity,
            cavity,
            false
        );
        MoldingTypeValidation result = MoldingProductTypes.validate(type, analysis);
        check(result.valid() == expectedValid, "unexpected type validation at cavity " + cavity);
        check(result.capacity() == expectedCapacity, "unexpected capacity at cavity " + cavity);
    }

    private static void checkCauldronCapacity(
        MoldingVolumeMask mask,
        int expectedCavity,
        int expectedCapacity
    ) {
        MoldingCauldronShapeAnalysis shape = analyzeCauldron(mask);
        check(shape.valid(), "cauldron capacity fixture was rejected: " + shape.reason());
        check(shape.cavityVolume() == expectedCavity,
            "cauldron fixture measured " + shape.cavityVolume() + " instead of "
                + expectedCavity + " cubic pixels");
        MoldingTypeValidation result = MoldingProductTypes.validate(
            MoldingProductTypes.CAULDRON_ID,
            cauldronAnalysis(shape)
        );
        check(result.valid(),
            "cauldron type rejected a " + expectedCavity + " cubic pixel cavity: " + result.reason());
        check(result.capacity() == expectedCapacity,
            "cauldron cavity " + expectedCavity + " produced " + result.capacity()
                + "B instead of " + expectedCapacity + "B");
    }

    private static MoldingCauldronShapeAnalysis analyzeCauldron(MoldingVolumeMask mask) {
        return MoldingCauldronShapeAnalyzer.analyze(mask, Set.of());
    }

    /** 炼药锅校验只读 cauldronShape，其余组件按空壳填充即可。 */
    private static MoldingFunctionalAnalysis cauldronAnalysis(MoldingCauldronShapeAnalysis shape) {
        return new MoldingFunctionalAnalysis(
            shape.cavityMask(),
            1,
            shape.cavityVolume(),
            0,
            false
        ).withCauldronShape(shape);
    }

    private static void checkCauldronRejected(MoldingVolumeMask mask, String reason, String description) {
        MoldingCauldronShapeAnalysis shape = analyzeCauldron(mask);
        check(!shape.valid() && reason.equals(shape.reason()),
            "expected " + reason + " for " + description + " but received "
                + shape.reason() + " (valid=" + shape.valid() + ")");
    }

    /** 锅体掩码留出的边距，保证四周的壁和外界洪泛都落在工作区内。 */
    private static final int CAULDRON_ORIGIN = 2;

    /**
     * 开顶锅掩码：内腔由 {@code interior} 的 (x,z) 布尔网格给出，底板铺满内腔投影，
     * 每个与内腔四邻接的非内腔格都立起一道 {@code wallHeight} 高的壁。
     * 从外界到内腔的任何四邻接路径都必须经过这样的格子，所以圆形和异形轮廓无需另写几何。
     */
    private static MoldingVolumeMask cauldronMask(boolean[][] interior, int wallHeight) {
        MoldingVolumeMask mask = new MoldingVolumeMask();
        for (int x = 0; x < interior.length; x++) {
            for (int z = 0; z < interior[x].length; z++) {
                if (!interior[x][z]) continue;
                mask.set(CAULDRON_ORIGIN + x, 0, CAULDRON_ORIGIN + z);
                markCauldronWall(mask, interior, x - 1, z, wallHeight);
                markCauldronWall(mask, interior, x + 1, z, wallHeight);
                markCauldronWall(mask, interior, x, z - 1, wallHeight);
                markCauldronWall(mask, interior, x, z + 1, wallHeight);
            }
        }
        return mask;
    }

    private static void markCauldronWall(
        MoldingVolumeMask mask,
        boolean[][] interior,
        int x,
        int z,
        int wallHeight
    ) {
        if (x >= 0 && x < interior.length && z >= 0 && z < interior[x].length && interior[x][z]) return;
        for (int y = 0; y <= wallHeight; y++) mask.set(CAULDRON_ORIGIN + x, y, CAULDRON_ORIGIN + z);
    }

    private static boolean[][] rectangleInterior(int sizeX, int sizeZ) {
        boolean[][] interior = new boolean[sizeX][sizeZ];
        for (boolean[] row : interior) Arrays.fill(row, true);
        return interior;
    }

    /** 内腔中央立一根通高柱子：开口面积掉到 143 px²，但开口的外接矩形仍是 12×12。 */
    private static boolean[][] pillarInterior(int size) {
        boolean[][] interior = rectangleInterior(size, size);
        interior[size / 2][size / 2] = false;
        return interior;
    }

    /** 圆形开口：格心落在圆内即算内腔，直径 14 px 得 156 px²，直径 13 px 只有 137 px²。 */
    private static boolean[][] discInterior(int diameter) {
        boolean[][] interior = new boolean[diameter][diameter];
        double radius = diameter / 2.0D;
        for (int x = 0; x < diameter; x++) {
            for (int z = 0; z < diameter; z++) {
                double offsetX = x + 0.5D - radius;
                double offsetZ = z + 0.5D - radius;
                interior[x][z] = offsetX * offsetX + offsetZ * offsetZ <= radius * radius;
            }
        }
        return interior;
    }

    /** 1601 是质数，只能在 40×40 的一条边上多凸出一格，才能刚好越过 1600 px² 的升级线。 */
    private static boolean[][] bumpedInterior(int size) {
        boolean[][] interior = new boolean[size + 1][size];
        for (int x = 0; x < size; x++) Arrays.fill(interior[x], true);
        interior[size][0] = true;
        return interior;
    }

    private static MoldingVolumeMask squareCauldron(int interiorSize, int wallHeight) {
        return cauldronMask(rectangleInterior(interiorSize, interiorSize), wallHeight);
    }

    /** 内腔底面立一格凸起，只吃掉 1 px³，用来压容量的整 B 边界。 */
    private static MoldingVolumeMask stubbedCauldron(int interiorSize, int wallHeight) {
        MoldingVolumeMask mask = squareCauldron(interiorSize, wallHeight);
        mask.set(CAULDRON_ORIGIN, 1, CAULDRON_ORIGIN);
        return mask;
    }

    /** 西壁只有 {@code lowWallHeight} 高，其余三面仍是 {@code wallHeight}。 */
    private static MoldingVolumeMask unevenWallCauldron(
        int interiorSize,
        int wallHeight,
        int lowWallHeight
    ) {
        MoldingVolumeMask mask = new MoldingVolumeMask();
        int wallMin = CAULDRON_ORIGIN - 1;
        int wallMax = CAULDRON_ORIGIN + interiorSize;
        fillBox(mask, wallMin, 0, wallMin, wallMax + 1, 1, wallMax + 1);
        fillBox(mask, wallMin, 1, wallMin, wallMin + 1, lowWallHeight + 1, wallMax + 1);
        fillBox(mask, wallMax, 1, wallMin, wallMax + 1, wallHeight + 1, wallMax + 1);
        fillBox(mask, CAULDRON_ORIGIN, 1, wallMin, wallMax, wallHeight + 1, CAULDRON_ORIGIN);
        fillBox(mask, CAULDRON_ORIGIN, 1, wallMax, wallMax, wallHeight + 1, wallMax + 1);
        return mask;
    }

    /** 西壁最底层缺一格，内腔会顺着漏孔与外界连通。 */
    private static MoldingVolumeMask leakingCauldron(int interiorSize, int wallHeight) {
        MoldingVolumeMask mask = new MoldingVolumeMask();
        int wallMin = CAULDRON_ORIGIN - 1;
        int wallMax = CAULDRON_ORIGIN + interiorSize;
        int leakZ = CAULDRON_ORIGIN;
        fillBox(mask, wallMin, 0, wallMin, wallMax + 1, 1, wallMax + 1);
        fillBox(mask, wallMin, 1, wallMin, wallMin + 1, wallHeight + 1, leakZ);
        fillBox(mask, wallMin, 1, leakZ + 1, wallMin + 1, wallHeight + 1, wallMax + 1);
        fillBox(mask, wallMin, 2, leakZ, wallMin + 1, wallHeight + 1, leakZ + 1);
        fillBox(mask, wallMax, 1, wallMin, wallMax + 1, wallHeight + 1, wallMax + 1);
        fillBox(mask, CAULDRON_ORIGIN, 1, wallMin, wallMax, wallHeight + 1, CAULDRON_ORIGIN);
        fillBox(mask, CAULDRON_ORIGIN, 1, wallMax, wallMax, wallHeight + 1, wallMax + 1);
        return mask;
    }

    private static MoldingVolumeMask hollowCube(int size) {
        MoldingVolumeMask mask = new MoldingVolumeMask();
        for (int x = 0; x < size; x++) {
            for (int y = 0; y < size; y++) {
                for (int z = 0; z < size; z++) {
                    if (x == 0 || x == size - 1 || y == 0 || y == size - 1 || z == 0 || z == size - 1) {
                        mask.set(x, y, z);
                    }
                }
            }
        }
        return mask;
    }

    private static MoldingVolumeMask anvilMask(
        int bottomThickness,
        int middleThickness,
        int topThickness,
        int bottomWidth,
        int middleWidth,
        int topWidth
    ) {
        MoldingVolumeMask mask = new MoldingVolumeMask();
        int bottomMin = (48 - bottomWidth) / 2;
        int middleMin = (48 - middleWidth) / 2;
        int topMin = (48 - topWidth) / 2;
        int y = 0;
        fillBox(mask, bottomMin, y, bottomMin, bottomMin + bottomWidth, y + bottomThickness, bottomMin + bottomWidth);
        y += bottomThickness;
        fillBox(mask, middleMin, y, middleMin, middleMin + middleWidth, y + middleThickness, middleMin + middleWidth);
        y += middleThickness;
        fillBox(mask, topMin, y, topMin, topMin + topWidth, y + topThickness, topMin + topWidth);
        return mask;
    }

    private static MoldingVolumeMask anvilRectMask(
        int bottomWidth,
        int bottomDepth,
        int middleWidth,
        int middleDepth,
        int topWidth,
        int topDepth
    ) {
        MoldingVolumeMask mask = new MoldingVolumeMask();
        int bottomMinX = (48 - bottomWidth) / 2;
        int bottomMinZ = (48 - bottomDepth) / 2;
        int middleMinX = (48 - middleWidth) / 2;
        int middleMinZ = (48 - middleDepth) / 2;
        int topMinX = (48 - topWidth) / 2;
        int topMinZ = (48 - topDepth) / 2;
        fillBox(mask, bottomMinX, 0, bottomMinZ, bottomMinX + bottomWidth, 3, bottomMinZ + bottomDepth);
        fillBox(mask, middleMinX, 3, middleMinZ, middleMinX + middleWidth, 6, middleMinZ + middleDepth);
        fillBox(mask, topMinX, 6, topMinZ, topMinX + topWidth, 11, topMinZ + topDepth);
        return mask;
    }

    private static MoldingVolumeMask expandedBottomUpperLayers() {
        MoldingVolumeMask mask = anvilMask(3, 3, 5, 16, 10, 18);
        fillBox(mask, 15, 1, 15, 33, 3, 33);
        return mask;
    }

    private static void fillBox(
        MoldingVolumeMask mask,
        int minX,
        int minY,
        int minZ,
        int maxX,
        int maxY,
        int maxZ
    ) {
        for (int y = minY; y < maxY; y++) {
            for (int x = minX; x < maxX; x++) {
                for (int z = minZ; z < maxZ; z++) mask.set(x, y, z);
            }
        }
    }

    private static EditableMoldingModel model(Identifier type) {
        return new EditableMoldingModel(
            EditableMoldingModel.CURRENT_FORMAT_VERSION,
            "Functional product test",
            type,
            List.of(
                MoldingElement.cube("West", vec(0, 0, 0), vec(1, 10, 10)),
                MoldingElement.cube("East", vec(9, 0, 0), vec(10, 10, 10)),
                MoldingElement.cube("Down", vec(1, 0, 1), vec(9, 1, 9)),
                MoldingElement.cube("Up", vec(1, 9, 1), vec(9, 10, 9)),
                MoldingElement.cube("North", vec(1, 1, 0), vec(9, 9, 1)),
                MoldingElement.cube("South", vec(1, 1, 9), vec(9, 9, 10)
                )
            ),
            List.of()
        );
    }

    private static EditableMoldingModel largeModel(Identifier type) {
        return new EditableMoldingModel(
            EditableMoldingModel.CURRENT_FORMAT_VERSION,
            "Large functional product test",
            type,
            List.of(
                MoldingElement.cube("West", vec(0, 0, 0), vec(1, 18, 18)),
                MoldingElement.cube("East", vec(17, 0, 0), vec(18, 18, 18)),
                MoldingElement.cube("Down", vec(1, 0, 1), vec(17, 1, 17)),
                MoldingElement.cube("Up", vec(1, 17, 1), vec(17, 18, 17)),
                MoldingElement.cube("North", vec(1, 1, 0), vec(17, 17, 1)),
                MoldingElement.cube("South", vec(1, 1, 17), vec(17, 17, 18)
                )
            ),
            List.of()
        );
    }

    private static EditableMoldingModel anvilModel(Identifier type) {
        return new EditableMoldingModel(
            EditableMoldingModel.CURRENT_FORMAT_VERSION,
            "Anvil shape test",
            type,
            List.of(
                MoldingElement.cube("Bottom", vec(16, 0, 16), vec(32, 3, 32)),
                MoldingElement.cube("Middle", vec(19, 3, 19), vec(29, 6, 29)),
                MoldingElement.cube("Top", vec(15, 6, 15), vec(33, 11, 33))
            ),
            List.of()
        );
    }

    private static EditableMoldingModel emberAnvilModel(boolean includeNegativeOutline) {
        List<MoldingElement> elements = new ArrayList<>(List.of(
            MoldingElement.cube("Anvil base", vec(18.5, 16.5, 18.5), vec(29.5, 19.5, 29.5)),
            MoldingElement.cube("Middle", vec(21.5, 19.5, 20.5), vec(26.5, 26.5, 27.5)),
            MoldingElement.cube("Anvil top", vec(19.5, 26.5, 16.5), vec(28.5, 31.5, 31.5))
        ));
        if (includeNegativeOutline) {
            elements.add(MoldingElement.cube(
                "Anvil base_outline",
                vec(29.975, 19.975, 29.975),
                vec(18.025, 16.025, 18.025)
            ));
        }
        return new EditableMoldingModel(
            EditableMoldingModel.CURRENT_FORMAT_VERSION,
            "ember_anvil",
            MoldingProductTypes.ANVIL_ID,
            elements,
            List.of()
        );
    }

    private static EditableMoldingModel trayModel(Identifier type) {
        return new EditableMoldingModel(
            EditableMoldingModel.CURRENT_FORMAT_VERSION,
            "Tray shape test",
            type,
            List.of(MoldingElement.cube("Body", vec(16, 0, 16), vec(32, 4, 32))),
            List.of()
        );
    }

    /**
     * 开顶锅模型：底板加四面等高侧壁，顶面留空，壁厚固定 1 px。
     * {@code min} 是外壁最小角，{@code interiorSize} 是内腔的水平边长。
     */
    static EditableMoldingModel cauldronModel(
        Identifier type,
        int min,
        int interiorSize,
        int wallHeight
    ) {
        int outer = min + interiorSize + 2;
        int innerMin = min + 1;
        int innerMax = min + interiorSize + 1;
        int top = 1 + wallHeight;
        return new EditableMoldingModel(
            EditableMoldingModel.CURRENT_FORMAT_VERSION,
            "Cauldron shape test",
            type,
            List.of(
                MoldingElement.cube("Floor", vec(min, 0, min), vec(outer, 1, outer)),
                MoldingElement.cube("West", vec(min, 1, min), vec(innerMin, top, outer)),
                MoldingElement.cube("East", vec(innerMax, 1, min), vec(outer, top, outer)),
                MoldingElement.cube("North", vec(innerMin, 1, min), vec(innerMax, top, innerMin)),
                MoldingElement.cube("South", vec(innerMin, 1, innerMax), vec(innerMax, top, outer))
            ),
            List.of()
        );
    }

    private static void checkNegativeSealedCavity(Identifier type, boolean partialFill) {
        EditableMoldingModel model = negativeSealedContainerModel(type, partialFill);
        var baked = MoldingModelBaker.bake(model);
        int expectedCavity = 14 * 14 * 14;
        int expectedCapacity = MoldingProductTypes.capacityFor(type, expectedCavity);
        check(baked.functionalAnalysis().cavityVolume() < expectedCavity,
            "raw " + type.getPath() + " analysis counted a " + (partialFill ? "partial" : "full")
                + " inward-facing fill as a cavity");
        MoldingTypeValidation validation = MoldingProductTypes.validate(type, model, baked);
        check(validation.valid() && validation.capacity() == expectedCapacity,
            "inward-facing " + (partialFill ? "partial" : "full") + " fill did not restore the "
                + type.getPath() + " cavity: " + validation);
        MoldingProductPreview preview = MoldingProductPreview.evaluate(
            model,
            baked,
            baked.analysis().minimumMeltMillibuckets()
        );
        check(type.equals(preview.finalType()) && preview.cavityMask().volume() == expectedCavity,
            "preview did not persist the inward-facing " + type.getPath() + " cavity: " + preview);
        MoldedPlasticData product = completeData(model);
        check(type.equals(product.finalType())
                && product.capacity() == expectedCapacity
                && product.cavityMask().volume() == expectedCavity,
            "manufactured inward-facing " + type.getPath() + " lost its cavity or capacity");
    }

    private static void checkNegativeSealedWalls(Identifier type) {
        EditableMoldingModel model = negativeSealedWallContainerModel(type);
        var baked = MoldingModelBaker.bake(model);
        MoldingTypeValidation validation = MoldingProductTypes.validate(type, model, baked);
        check(validation.valid(), "inward-facing " + type.getPath() + " walls were treated only as cavities");
        MoldingProductPreview preview = MoldingProductPreview.evaluate(
            model,
            baked,
            baked.analysis().minimumMeltMillibuckets()
        );
        check(type.equals(preview.finalType()) && preview.cavityMask().volume() == 14 * 14 * 14,
            "inward-facing " + type.getPath() + " walls did not retain their enclosed cavity");
    }

    private static void checkNegativeCauldronCavity(boolean partialFill, boolean splitFill) {
        String fillDescription = splitFill ? "split" : partialFill ? "partial" : "full";
        EditableMoldingModel model = negativeCauldronModel(partialFill, splitFill);
        var baked = MoldingModelBaker.bake(model);
        int expectedCavity = 12 * 12 * 12;
        check(!baked.functionalAnalysis().cauldronShape().valid(),
            "raw cauldron analysis accepted a " + fillDescription + " inward-facing fill");
        MoldingTypeValidation validation = MoldingProductTypes.validate(MoldingProductTypes.CAULDRON_ID, model, baked);
        check(validation.valid() && validation.capacity() == 1,
            "inward-facing " + fillDescription + " fill did not restore the cauldron cavity: " + validation);
        MoldingProductPreview preview = MoldingProductPreview.evaluate(
            model,
            baked,
            baked.analysis().minimumMeltMillibuckets()
        );
        check(MoldingProductTypes.CAULDRON_ID.equals(preview.finalType())
                && preview.cavityMask().volume() == expectedCavity,
            "preview did not persist the inward-facing cauldron cavity: " + preview);
        MoldedPlasticData product = completeData(model);
        check(MoldingProductTypes.CAULDRON_ID.equals(product.finalType())
                && product.capacity() == 1
                && product.cavityMask().volume() == expectedCavity,
            "manufactured inward-facing cauldron lost its cavity or capacity");
    }

    private static void checkNegativeCauldronWalls() {
        EditableMoldingModel model = negativeCauldronWallModel();
        var baked = MoldingModelBaker.bake(model);
        MoldingTypeValidation validation = MoldingProductTypes.validate(MoldingProductTypes.CAULDRON_ID, model, baked);
        check(validation.valid(), "inward-facing cauldron walls were treated only as cavities");
        MoldingProductPreview preview = MoldingProductPreview.evaluate(
            model,
            baked,
            baked.analysis().minimumMeltMillibuckets()
        );
        check(MoldingProductTypes.CAULDRON_ID.equals(preview.finalType())
                && preview.cavityMask().volume() == 12 * 12 * 12,
            "inward-facing cauldron walls did not retain their open cavity");
    }

    private static EditableMoldingModel negativeSealedContainerModel(Identifier type, boolean partialFill) {
        List<MoldingElement> elements = new ArrayList<>(sealedContainerWalls());
        int top = partialFill ? 24 : 31;
        elements.add(MoldingElement.cube(
            "Inner negative volume",
            vec(31, top, 31),
            vec(17, 17, 17)
        ));
        return new EditableMoldingModel(
            EditableMoldingModel.CURRENT_FORMAT_VERSION,
            "Negative cavity container",
            type,
            elements,
            List.of()
        );
    }

    private static EditableMoldingModel negativeSealedWallContainerModel(Identifier type) {
        return new EditableMoldingModel(
            EditableMoldingModel.CURRENT_FORMAT_VERSION,
            "Negative wall container",
            type,
            sealedContainerWalls().stream().map(MoldingProductGameTests::reverseX).toList(),
            List.of()
        );
    }

    private static List<MoldingElement> sealedContainerWalls() {
        return List.of(
            MoldingElement.cube("Floor", vec(16, 16, 16), vec(32, 17, 32)),
            MoldingElement.cube("Ceiling", vec(16, 31, 16), vec(32, 32, 32)),
            MoldingElement.cube("West", vec(16, 17, 16), vec(17, 31, 32)),
            MoldingElement.cube("East", vec(31, 17, 16), vec(32, 31, 32)),
            MoldingElement.cube("North", vec(17, 17, 16), vec(31, 31, 17)),
            MoldingElement.cube("South", vec(17, 17, 31), vec(31, 31, 32))
        );
    }

    private static EditableMoldingModel negativeCauldronModel(boolean partialFill, boolean splitFill) {
        EditableMoldingModel base = cauldronModel(MoldingProductTypes.CAULDRON_ID, 17, 12, 12);
        List<MoldingElement> elements = new ArrayList<>(base.elements());
        if (splitFill) {
            elements.add(MoldingElement.cube("Inner negative volume west", vec(24, 13, 30), vec(18, 1, 18)));
            elements.add(MoldingElement.cube("Inner negative volume east", vec(30, 13, 30), vec(24, 1, 18)));
        } else {
            elements.add(MoldingElement.cube(
                "Inner negative volume",
                vec(30, partialFill ? 7 : 13, 30),
                vec(18, 1, 18)
            ));
        }
        return base.withElements(elements);
    }

    private static EditableMoldingModel negativeCauldronWallModel() {
        EditableMoldingModel base = cauldronModel(MoldingProductTypes.CAULDRON_ID, 17, 12, 12);
        return base.withElements(base.elements().stream().map(MoldingProductGameTests::reverseX).toList());
    }

    private static MoldingElement reverseX(MoldingElement element) {
        return MoldingElement.cube(
            element.name(),
            vec(element.to().x(), element.from().y(), element.from().z()),
            vec(element.from().x(), element.to().y(), element.to().z())
        );
    }

    private static EditableMoldingModel zeroThicknessSealedModel(Identifier type) {
        return new EditableMoldingModel(
            EditableMoldingModel.CURRENT_FORMAT_VERSION,
            "Zero thickness seal test",
            type,
            List.of(
                MoldingElement.cube("East", vec(9, 0, 0), vec(10, 10, 10)),
                MoldingElement.cube("Down", vec(1, 0, 1), vec(9, 1, 9)),
                MoldingElement.cube("Up", vec(1, 9, 1), vec(9, 10, 9)),
                MoldingElement.cube("North", vec(1, 1, 0), vec(9, 9, 1)),
                MoldingElement.cube("South", vec(1, 1, 9), vec(9, 9, 10)),
                MoldingElement.cube("West seal", vec(1, 1, 1), vec(1, 9, 9))
            ),
            List.of()
        );
    }

    private static MoldingVec3 vec(double x, double y, double z) {
        return new MoldingVec3(x, y, z);
    }

    private static List<FluidStack> handleFluids(MoldedPlasticData[] holder) {
        return new MoldedPlasticStorageHandle(
            () -> Optional.of(holder[0]),
            replacement -> holder[0] = replacement
        ).fluids();
    }

    private static UniversalPlasticEntity createProduct(
        ExtendedGameTestHelper helper,
        BlockPos occupiedPos,
        ItemStack stack
    ) {
        MoldedPlasticData data = MoldedPlasticData.get(stack).orElseThrow(
            () -> helper.assertionException("product stack lost molded data")
        );
        BlockPos absolutePos = helper.absolutePos(occupiedPos);
        UniversalPlasticEntity entity = new UniversalPlasticEntity(
            PlasticraftEntities.UNIVERSAL_PLASTIC.get(),
            helper.getLevel(),
            data.geometry().placementPosition(absolutePos, PlasticEntityOrientation.DEFAULT),
            PlasticraftBlocks.UNIVERSAL_PLASTIC.get().defaultBlockState(),
            stack.copy(),
            PlasticEntityOrientation.DEFAULT
        );
        entity.setNoGravity(true);
        check(helper.getLevel().addFreshEntity(entity), "failed to add molded plastic product");
        return entity;
    }

    private static UniversalPlasticEntity createProduct(
        ExtendedGameTestHelper helper,
        BlockPos occupiedPos,
        MoldedPlasticData data,
        PlasticMaterial material,
        DyeColor color
    ) {
        ItemStack stack = material.productStack(color);
        MoldedPlasticData.set(stack, data);
        return createProduct(helper, occupiedPos, stack, material, color);
    }

    private static UniversalPlasticEntity createProduct(
        ExtendedGameTestHelper helper,
        BlockPos occupiedPos,
        ItemStack stack,
        PlasticMaterial material,
        DyeColor color
    ) {
        MoldedPlasticData data = MoldedPlasticData.get(stack).orElseThrow(
            () -> helper.assertionException("product stack lost molded data")
        );
        BlockPos absolutePos = helper.absolutePos(occupiedPos);
        UniversalPlasticEntity entity = material.createEntity(
            helper.getLevel(),
            data.geometry().placementPosition(absolutePos, PlasticEntityOrientation.DEFAULT),
            material.displayState(color),
            stack.copy(),
            PlasticEntityOrientation.DEFAULT
        );
        entity.setNoGravity(true);
        check(helper.getLevel().addFreshEntity(entity), "failed to add " + material.key() + " colored molded product");
        return entity;
    }

    private static UniversalPlasticEntity createProduct(
        ExtendedGameTestHelper helper,
        BlockPos occupiedPos,
        MoldedPlasticData data,
        PlasticMaterial material
    ) {
        ItemStack stack = material.productBlock().asItem().getDefaultInstance();
        MoldedPlasticData.set(stack, data);
        BlockPos absolutePos = helper.absolutePos(occupiedPos);
        UniversalPlasticEntity entity = material.createEntity(
            helper.getLevel(),
            data.geometry().placementPosition(absolutePos, PlasticEntityOrientation.DEFAULT),
            material.productBlock().defaultBlockState(),
            stack,
            PlasticEntityOrientation.DEFAULT
        );
        entity.setNoGravity(true);
        check(helper.getLevel().addFreshEntity(entity), "failed to add " + material.key() + " molded product");
        return entity;
    }

    private static MoldedPlasticData fullData(EditableMoldingModel model) {
        var baked = MoldingModelBaker.bake(model);
        return MoldedPlasticData.manufacture(
            model,
            baked,
            new FluidStack(PlasticraftFluids.UNIVERSAL_PLASTIC_MELT.get(), 250),
            250
        );
    }

    /** 按模型自身的最小熔体量制造，供 250 mB 不够成型的大件使用。 */
    private static MoldedPlasticData completeData(EditableMoldingModel model) {
        var baked = MoldingModelBaker.bake(model);
        int melt = baked.analysis().minimumMeltMillibuckets();
        return MoldedPlasticData.manufacture(
            model,
            baked,
            new FluidStack(PlasticraftFluids.UNIVERSAL_PLASTIC_MELT.get(), melt),
            melt
        );
    }

    private static void check(boolean condition, String message) {
        if (!condition) throw new PlasticraftTestFailure(message);
    }
}
