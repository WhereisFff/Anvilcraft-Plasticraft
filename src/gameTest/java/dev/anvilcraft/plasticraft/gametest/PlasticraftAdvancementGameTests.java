package dev.anvilcraft.plasticraft.gametest;

import dev.anvilcraft.plasticraft.AnvilcraftPlasticraft;
import dev.anvilcraft.plasticraft.init.item.PlasticraftItems;
import dev.anvilcraft.plasticraft.item.MoldedPlasticDemoItemStacks;
import dev.anvilcraft.plasticraft.material.PlasticMaterial;
import dev.anvilcraft.plasticraft.molding.product.MoldedPlasticData;
import dev.anvilcraft.plasticraft.molding.type.MoldingProductTypes;
import net.minecraft.advancements.AdvancementProgress;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.testframework.annotation.TestHolder;
import net.neoforged.testframework.gametest.EmptyTemplate;
import net.neoforged.testframework.gametest.ExtendedGameTestHelper;

import java.util.List;
import java.util.Objects;

/** 通过玩家的服务端进度验证分次收集与制品放置判定。 */
public final class PlasticraftAdvancementGameTests {
    private PlasticraftAdvancementGameTests() {
    }

    @GameTest
    @EmptyTemplate("3x3x3")
    @TestHolder(description = "分馏产物和塑料粒可以分次收集，同种材料的其他形态只解锁材料进度")
    static void collectMaterialsSeparately(ExtendedGameTestHelper helper) {
        var player = helper.makeTickingMockServerPlayerInLevel(GameType.SURVIVAL);
        collect(player, PlasticraftItems.CRUDE_OIL_ACID_BUCKET.asStack());
        collect(player, PlasticraftItems.PLASTIC_OIL_BUCKET.asStack());
        helper.assertTrue(done(player, "plastic_oil") && !done(player, "all_fractions"), "缺少高热燃料时分馏进度判定错误");
        collect(player, PlasticraftItems.HIGH_HEAT_FUEL_BUCKET.asStack());
        helper.assertTrue(done(player, "all_fractions"), "依次换掉三种油桶后未完成收集");

        collect(player, PlasticMaterial.ELASTIC.productStack(DyeColor.RED));
        collect(player, PlasticraftItems.CLEAR_PLASTIC_MELT_BUCKET.asStack());
        helper.assertTrue(done(player, "elastic_plastic") && done(player, "clear_plastic"), "塑料块和熔体桶未解锁对应材料");
        for (PlasticMaterial material : List.of(PlasticMaterial.UNIVERSAL, PlasticMaterial.ENGINEERING,
            PlasticMaterial.HEAT_RESISTANT, PlasticMaterial.ELASTIC, PlasticMaterial.CLEAR)) {
            helper.assertTrue(!done(player, "all_granules"), "尚未收集" + material.key() + "塑料粒就完成了挑战");
            collect(player, new ItemStack(material.granule()));
            helper.assertTrue(done(player, material.key()), material.key() + "塑料粒未解锁对应材料");
        }
        helper.assertTrue(done(player, "all_granules"), "分次收集所有塑料粒后未完成挑战");
        helper.succeed();
    }

    private static void collect(ServerPlayer player, ItemStack stack) {
        player.setItemInHand(InteractionHand.MAIN_HAND, stack);
        player.inventoryMenu.broadcastChanges();
    }

    @GameTest
    @EmptyTemplate(value = "12x5x5", floor = true)
    @TestHolder(description = "普通塑料块不计入成型制品，皇家外形的塑料砧和两种容器分别计入对应进度")
    static void distinguishPlacedProducts(ExtendedGameTestHelper helper) {
        var player = helper.makeTickingMockServerPlayerInLevel(GameType.SURVIVAL);
        player.setPos(Vec3.atBottomCenterOf(helper.absolutePos(new BlockPos(4, 2, 4))));
        var material = PlasticMaterial.UNIVERSAL;
        var anvil = material.productStack(DyeColor.CYAN);
        MoldedPlasticData.set(anvil, MoldedPlasticDemoItemStacks.advancementAnvil());
        var block = material.productStack(DyeColor.WHITE);
        var crate = MoldedPlasticDemoItemStacks.product(material, MoldingProductTypes.CRATE_ID).orElseThrow();
        var tank = MoldedPlasticDemoItemStacks.product(material, MoldingProductTypes.TANK_ID).orElseThrow();
        int x = 1;
        for (var stack : List.of(block, anvil, crate, tank)) {
            player.setItemInHand(InteractionHand.MAIN_HAND, stack);
            var floor = helper.absolutePos(new BlockPos(x, 1, 1));
            x += 3;
            var hit = new BlockHitResult(Vec3.atBottomCenterOf(floor.above()), Direction.UP, floor, false);
            var type = MoldedPlasticData.get(stack).map(MoldedPlasticData::finalType).orElse(MoldingProductTypes.NORMAL_ID);
            helper.assertTrue(stack.useOn(new UseOnContext(player, InteractionHand.MAIN_HAND, hit)).consumesAction(),
                "未能放置制品 " + type);
            helper.assertTrue(done(player, "molded_product") == (stack != block), "成型制品判定错误 " + type);
            helper.assertTrue(done(player, "storage") == (stack == tank), "容器收集判定错误 " + type);
            if (stack == anvil) {
                var placed = progress(player, "workshop").getCriterion("anvil");
                helper.assertTrue(placed != null && placed.isDone() && !done(player, "workshop"), "塑料铁砧应只完成工坊的铁砧条件");
            }
        }
        helper.succeed();
    }

    static boolean done(ServerPlayer player, String id) {
        return progress(player, id).isDone();
    }

    static AdvancementProgress progress(ServerPlayer player, String id) {
        var key = AnvilcraftPlasticraft.of(AnvilcraftPlasticraft.MOD_ID + "/" + id);
        var advancement = player.serverLevel().getServer().getAdvancements().get(key);
        return player.getAdvancements().getOrStartProgress(Objects.requireNonNull(advancement, id));
    }
}
