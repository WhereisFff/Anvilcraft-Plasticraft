package dev.anvilcraft.plasticraft.gametest;

import dev.anvilcraft.lib.v2.recipe.util.InWorldRecipeContext;
import dev.anvilcraft.lib.v2.util.predicate.BlockStatePredicate;
import dev.anvilcraft.plasticraft.block.AbstractPlasticEntityBlock;
import dev.anvilcraft.plasticraft.block.entity.BondedEntityBlockEntity;
import dev.anvilcraft.plasticraft.block.entity.UniversalPlasticMeltBlockEntity;
import dev.anvilcraft.plasticraft.entity.EngineeringPlasticEntity;
import dev.anvilcraft.plasticraft.entity.MoldedLargeCauldronInteraction;
import dev.anvilcraft.plasticraft.entity.MoldedPlasticAnvilAbilities;
import dev.anvilcraft.plasticraft.entity.PlasticCauldronWorkBlockFinder;
import dev.anvilcraft.plasticraft.entity.PlasticEntityOrientation;
import dev.anvilcraft.plasticraft.entity.UniversalPlasticEntity;
import dev.anvilcraft.plasticraft.fluid.FluidTransfer;
import dev.anvilcraft.plasticraft.init.block.PlasticraftBlocks;
import dev.anvilcraft.plasticraft.init.block.PlasticraftFluids;
import dev.anvilcraft.plasticraft.init.entity.PlasticraftEntities;
import dev.anvilcraft.plasticraft.init.item.PlasticraftItems;
import dev.anvilcraft.plasticraft.inventory.HardenedResinAnvilMenu;
import dev.anvilcraft.plasticraft.inventory.InventoryWindowSession;
import dev.anvilcraft.plasticraft.item.PlasticMeltColor;
import dev.anvilcraft.plasticraft.material.PlasticMaterial;
import dev.anvilcraft.plasticraft.molding.bake.MoldingModelBaker;
import dev.anvilcraft.plasticraft.molding.model.EditableMoldingModel;
import dev.anvilcraft.plasticraft.molding.model.MoldingElement;
import dev.anvilcraft.plasticraft.molding.model.MoldingVec3;
import dev.anvilcraft.plasticraft.molding.product.MoldedPlasticData;
import dev.anvilcraft.plasticraft.molding.type.MoldingProductTypes;
import dev.anvilcraft.plasticraft.network.InventoryAnvilAction;
import dev.anvilcraft.plasticraft.recipe.CauldronImpactRecipeProcessor;
import dev.dubhe.anvilcraft.AnvilCraft;
import dev.dubhe.anvilcraft.api.event.AnvilEvent;
import dev.dubhe.anvilcraft.api.fluid.network.FluidNetworkScanner;
import dev.dubhe.anvilcraft.block.LargeCauldronBlock;
import dev.dubhe.anvilcraft.block.fluid.PipeBlock;
import dev.dubhe.anvilcraft.block.entity.LargeCauldronBlockEntity;
import dev.dubhe.anvilcraft.init.block.ModBlocks;
import dev.dubhe.anvilcraft.init.block.ModFluids;
import dev.dubhe.anvilcraft.init.item.ModComponents;
import dev.dubhe.anvilcraft.init.item.ModItems;
import dev.dubhe.anvilcraft.item.tool.AnvilHammerItem;
import dev.dubhe.anvilcraft.recipe.anvil.predicate.block.HasAnvil;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Unit;
import net.minecraft.world.Container;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.item.FallingBlockEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CampfireBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.transfer.fluid.FluidStacksResourceHandler;
import net.neoforged.testframework.annotation.TestHolder;
import net.neoforged.testframework.gametest.EmptyTemplate;
import net.neoforged.testframework.gametest.ExtendedGameTestHelper;
import net.neoforged.testframework.gametest.GameTest;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;

public final class MoldedPlasticAnvilGameTests {
    /** 木棍数量要多于大型锅的配方次数，剩余输入才能证明多余的通道没有空转。 */
    private static final int RECIPE_INPUT_COUNT = 12;

    private MoldedPlasticAnvilGameTests() {
    }

    @GameTest(timeoutTicks = 20)
    @EmptyTemplate(value = "7x6x7", floor = true)
    @TestHolder(description = "Molded anvils satisfy general anvil predicates and open their plastic GUI")
    static void generalPredicateAndMenu(ExtendedGameTestHelper helper) {
        UniversalPlasticEntity anvil = createProduct(
            helper,
            new BlockPos(3, 2, 3),
            PlasticEntityOrientation.DEFAULT,
            MoldingProductTypes.ANVIL_ID
        );
        anvil.setNoGravity(true);
        check(anvil.isMoldedAnvil(), "manufactured anvil entity lost its final type");

        InWorldRecipeContext context = new InWorldRecipeContext(helper.getLevel(), anvil.position(), anvil);
        check(HasAnvil.DEFAULT.test(context), "default HasAnvil predicate rejected the molded anvil");
        check(!HasAnvil.DEFAULT_INVERTED.test(context), "inverted default HasAnvil predicate accepted the molded anvil");
        check(
            new HasAnvil(BlockStatePredicate.builder().of(Blocks.ANVIL)).test(context),
            "vanilla-anvil predicate rejected the molded anvil"
        );
        check(!HasAnvil.frostOnly().test(context), "frost-only predicate accepted the molded anvil");

        var player = helper.makeTickingMockServerPlayerInLevel(GameType.SURVIVAL);
        helper.runAfterDelay(1, () -> {
            player.snapTo(anvil.getX(), anvil.getY(), anvil.getZ() - 2.0D);
            player.setShiftKeyDown(false);
            player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
            InteractionResult interaction = anvil.interact(player, InteractionHand.MAIN_HAND);
            check(interaction.consumesAction(),
                "molded anvil interaction was not consumed: result=" + interaction
                    + ", molded=" + anvil.isMoldedAnvil()
                    + ", alive=" + anvil.isAlive()
                    + ", shift=" + player.isShiftKeyDown());
            check(player.containerMenu instanceof HardenedResinAnvilMenu,
                "molded anvil did not open its anvil menu");
            HardenedResinAnvilMenu menu = (HardenedResinAnvilMenu) player.containerMenu;
            check(menu.entityId() == anvil.getId(), "molded anvil menu targeted the wrong entity");
            check(menu.isPlasticAnvilTarget(), "molded anvil menu did not select the plastic texture layer");
            check(menu.stillValid(player), "molded anvil menu was immediately invalid");
            player.closeContainer();
            helper.succeed();
        });
    }

    @GameTest(timeoutTicks = 40)
    @EmptyTemplate(value = "5x5x5", floor = true)
    @TestHolder(description = "五种背包砧共享当前容器指针，免费改名并在关窗或来源失效时仅归还一次输入")
    static void inventoryAnvil(ExtendedGameTestHelper helper) {
        var player = helper.makeTickingMockServerPlayerInLevel(GameType.SURVIVAL);
        var inventory = player.getInventory();
        var chest = ChestMenu.threeRows(4, inventory);
        player.containerMenu = chest;
        for (var material : PlasticMaterial.values()) {
            inventory.clearContent();
            var anvil = material.productStack(DyeColor.BLUE);
            MoldedPlasticData.set(anvil, manufacture(MoldingProductTypes.ANVIL_ID, material.melt()));
            inventory.setItem(0, anvil);
            long id = InventoryWindowSession.open(player, chest.containerId, chest.findSlot(inventory, 0).orElseThrow());
            check(id != 0 && player.containerMenu == chest, "开砧替换了底层容器或没有获得授权");
            inventory.setItem(8, new ItemStack(Items.COPPER_INGOT, 7));
            inventory.setItem(35, new ItemStack(Items.GOLD_INGOT, 4));
            var fromSource = new InventoryAnvilAction(id, 3, 0, ContainerInput.QUICK_MOVE, "", false, ItemStack.EMPTY);
            var fromHotbar = new InventoryAnvilAction(id, 3 + 8, 0, ContainerInput.QUICK_MOVE, "", false, ItemStack.EMPTY);
            var fromPack = new InventoryAnvilAction(id, 3 + 35, 0, ContainerInput.QUICK_MOVE, "", false, ItemStack.EMPTY);
            var pickup = new InventoryAnvilAction(id, 3 + 8, 0, ContainerInput.PICKUP, "", false, ItemStack.EMPTY);
            check(InventoryWindowSession.useAnvil(player, fromSource) == null && InventoryWindowSession.useAnvil(player, pickup) == null,
                "背包砧允许转移来源砧或用副菜单拿取背包物品");
            var first = Objects.requireNonNull(InventoryWindowSession.useAnvil(player, fromHotbar));
            var second = Objects.requireNonNull(InventoryWindowSession.useAnvil(player, fromPack));
            check(first.left().is(Items.COPPER_INGOT) && second.right().is(Items.GOLD_INGOT)
                && inventory.getItem(8).isEmpty() && inventory.getItem(35).isEmpty() && chest.getCarried().isEmpty(),
                "快捷转入背包砧时混淆了原容器、快捷栏或背包的槽位");
            InventoryWindowSession.close(player, id);
            check(inventory.countItem(Items.COPPER_INGOT) == 7 && inventory.countItem(Items.GOLD_INGOT) == 4,
                "关窗后快捷转入的材料未全部退回");
            id = InventoryWindowSession.open(player, chest.containerId, chest.findSlot(inventory, 0).orElseThrow());
            chest.setCarried(new ItemStack(Items.DIAMOND, 3));
            var place = new InventoryAnvilAction(id, 0, 0, ContainerInput.PICKUP, "", true, new ItemStack(Items.EMERALD));
            var input = Objects.requireNonNull(InventoryWindowSession.useAnvil(player, place));
            check(input.left().is(Items.DIAMOND) && input.left().getCount() == 3 && chest.getCarried().isEmpty(),
                "背包砧未按真实容器指针存入，或信任了生存玩家上报的创造指针");
            var rename = InventoryAnvilAction.rename(id, "蓝色晶体");
            var renamed = Objects.requireNonNull(InventoryWindowSession.useAnvil(player, rename));
            check(renamed.allowed() && renamed.cost() == 0 && renamed.result().getHoverName().getString().equals("蓝色晶体"),
                "背包砧未沿用免费改名规则");
            for (int slot = 1; slot < Inventory.INVENTORY_SIZE; slot++) {
                inventory.setItem(slot, new ItemStack(Items.STONE, 64));
            }
            inventory.setItem(1, renamed.result().copyWithCount(63));
            var shift = new InventoryAnvilAction(id, 2, 0, ContainerInput.QUICK_MOVE, "", false, ItemStack.EMPTY);
            var blocked = Objects.requireNonNull(InventoryWindowSession.useAnvil(player, shift));
            check(blocked.result().getCount() == 3 && blocked.left().getCount() == 3 && inventory.countItem(Items.DIAMOND) == 63,
                "背包只能接收部分结果时提前结算了整组改名物品");
            inventory.setItem(1, ItemStack.EMPTY);
            var take = new InventoryAnvilAction(id, 2, 0, ContainerInput.PICKUP, "", false, ItemStack.EMPTY);
            check(InventoryWindowSession.useAnvil(player, take) != null && chest.getCarried().getCount() == 3
                && player.inventoryMenu.getCarried().isEmpty(), "背包砧取出结果时写入了错误指针");
            InventoryWindowSession.close(player, id);
            check(chest.getCarried().getCount() == 3 && inventory.countItem(Items.DIAMOND) == 0,
                "关闭浮窗重复归还了鼠标物品");
            check(InventoryWindowSession.useAnvil(player, take) == null, "关窗后仍能使用旧砧");
            long replacement = InventoryWindowSession.open(player, chest.containerId, chest.findSlot(inventory, 0).orElseThrow());
            chest.setCarried(new ItemStack(Items.IRON_INGOT, 17));
            var deposit = new InventoryAnvilAction(replacement, 1, 0, ContainerInput.PICKUP, "", false, ItemStack.EMPTY);
            check(InventoryWindowSession.useAnvil(player, deposit) != null, "第二次开窗后无法放入材料");
            inventory.setItem(0, ItemStack.EMPTY);
            check(InventoryWindowSession.useAnvil(player, deposit) == null, "来源被移走后仍能使用背包砧");
            InventoryWindowSession.close(player, replacement);
            check(inventory.countItem(Items.IRON_INGOT) == 17 && chest.getCarried().isEmpty(), "失效后的砧槽材料未精确归还");
        }
        player.containerMenu = player.inventoryMenu;
        helper.succeed();
    }

    @GameTest(timeoutTicks = 40)
    @EmptyTemplate(value = "5x5x5", floor = true)
    @TestHolder(description = "背包巨型塑料砧在结果取出时才扣除经验与修复材料，关窗归还剩余材料")
    static void inventoryAnvilRepair(ExtendedGameTestHelper helper) {
        var player = helper.makeTickingMockServerPlayerInLevel(GameType.SURVIVAL);
        var inventory = player.getInventory();
        var anvil = PlasticraftBlocks.UNIVERSAL_PLASTIC.asStack();
        MoldedPlasticData.set(anvil, manufactureGiantAnvil());
        inventory.setItem(10, anvil);
        long source = InventoryWindowSession.open(player, 0, 10);
        var tool = new ItemStack(Items.IRON_PICKAXE);
        tool.setDamageValue(20);
        player.inventoryMenu.setCarried(tool);
        var placeTool = new InventoryAnvilAction(source, 0, 0, ContainerInput.PICKUP, "", false, ItemStack.EMPTY);
        check(InventoryWindowSession.useAnvil(player, placeTool) != null, "巨型塑料砧无法放入待修复物品");
        player.inventoryMenu.setCarried(new ItemStack(Items.IRON_INGOT, 3));
        var placeMaterial = new InventoryAnvilAction(source, 1, 0, ContainerInput.PICKUP, "", false, ItemStack.EMPTY);
        var preview = Objects.requireNonNull(InventoryWindowSession.useAnvil(player, placeMaterial));
        check(!preview.allowed() && preview.cost() > 0 && preview.result().getDamageValue() == 0, "修复预览或经验不足判定错误");
        var take = new InventoryAnvilAction(source, 2, 0, ContainerInput.QUICK_MOVE, "", false, ItemStack.EMPTY);
        var denied = Objects.requireNonNull(InventoryWindowSession.useAnvil(player, take));
        check(denied.right().getCount() == 3 && denied.left().getDamageValue() == 20 && inventory.countItem(Items.IRON_PICKAXE) == 0,
            "经验不足仍能取出修复结果或消耗输入");
        player.experienceLevel = 12;
        var taken = Objects.requireNonNull(InventoryWindowSession.useAnvil(player, take));
        check(taken.left().isEmpty() && taken.right().getCount() == 2 && player.experienceLevel == 12 - preview.cost(),
            "取出修复结果后经验或材料扣量错误");
        player.closeContainer();
        check(inventory.countItem(Items.IRON_PICKAXE) == 1 && inventory.countItem(Items.IRON_INGOT) == 2,
            "原菜单关闭后未归还砧槽余料");
        helper.succeed();
    }

    @GameTest(timeoutTicks = 50)
    @EmptyTemplate(value = "23x9x15", floor = true)
    @TestHolder(description = "Every material processes after a short bottom-down landing, while inverted and side-facing shapes do not")
    static void landingRequiresAnvilTypeAndBottomDownOrientation(ExtendedGameTestHelper helper) {
        UniversalPlasticEntity bottomDown = createProduct(
            helper,
            new BlockPos(3, 6, 3),
            PlasticEntityOrientation.DEFAULT,
            MoldingProductTypes.ANVIL_ID
        );
        UniversalPlasticEntity ordinaryProduct = createProduct(
            helper,
            new BlockPos(7, 6, 3),
            PlasticEntityOrientation.DEFAULT,
            MoldingProductTypes.NORMAL_ID
        );
        UniversalPlasticEntity wallOriented = createProduct(
            helper,
            new BlockPos(11, 6, 3),
            new PlasticEntityOrientation(Direction.NORTH, 0),
            MoldingProductTypes.ANVIL_ID
        );
        UniversalPlasticEntity inverted = createProduct(
            helper, new BlockPos(20, 6, 3), new PlasticEntityOrientation(Direction.DOWN, 0), MoldingProductTypes.ANVIL_ID
        );
        helper.setBlock(new BlockPos(3, 1, 3), Blocks.CONCRETE.pick(DyeColor.RED));
        List<UniversalPlasticEntity> shortFalls = new ArrayList<>();
        List<BlockPos> shortTargets = new ArrayList<>();
        int[] shortEvents = new int[PlasticMaterial.values().length];
        for (PlasticMaterial material : PlasticMaterial.values()) {
            BlockPos cell = new BlockPos(2 + material.ordinal() * 4, 2, 11);
            helper.setBlock(cell.below(), Blocks.CONCRETE.pick(DyeColor.RED));
            ItemStack stack = material.productStack(DyeColor.WHITE);
            MoldedPlasticData.set(stack, manufacture(MoldingProductTypes.ANVIL_ID, material.melt()));
            UniversalPlasticEntity falling = material.entityType().create(helper.getLevel(), EntitySpawnReason.TRIGGERED);
            check(falling != null, "failed to create " + material + " short-fall anvil");
            falling.setDropStack(stack);
            falling.setPos(falling.plasticraft$placementPosition(helper.absolutePos(cell), PlasticEntityOrientation.DEFAULT));
            double gap = material.ordinal() % 2 == 0 ? 0.001D : 0.025D;
            double bottom = falling.plasticraft$getCollisionBox().bounds().minY;
            falling.setPos(falling.position().add(0, helper.absolutePos(cell).getY() + gap - bottom, 0));
            falling.setStartPos(falling.blockPosition());
            check(helper.getLevel().addFreshEntity(falling), "failed to spawn " + material + " short-fall anvil");
            shortFalls.add(falling);
            shortTargets.add(cell.below());
        }
        // 40 x 40 底面横跨三格，只砸中中心格的旧行为会让边缘格的加工方块永远不触发。
        BlockPos giantCell = new BlockPos(15, 6, 3);
        UniversalPlasticEntity giant = createGiantProduct(helper, giantCell);
        AtomicInteger bottomDownEvents = new AtomicInteger();
        AtomicInteger ordinaryEvents = new AtomicInteger();
        AtomicInteger wallEvents = new AtomicInteger();
        Set<BlockPos> giantCells = new HashSet<>();
        helper.addTemporaryListener((AnvilEvent.OnLand event) -> {
            check(event.getEntity() != inverted, "inverted molded anvil published a landing event");
            int shortIndex = shortFalls.indexOf(event.getEntity());
            if (shortIndex >= 0) {
                shortEvents[shortIndex]++;
                check(shortFalls.get(shortIndex).plasticraft$getCollisionBox().bounds().minY
                        <= helper.absolutePos(shortTargets.get(shortIndex)).getY() + 1.0001D,
                    "short-fall material " + shortIndex + " processed before actual contact");
            }
            if (event.getEntity() == bottomDown) bottomDownEvents.incrementAndGet();
            if (event.getEntity() == ordinaryProduct) ordinaryEvents.incrementAndGet();
            if (event.getEntity() == wallOriented) wallEvents.incrementAndGet();
            if (event.getEntity() == giant) giantCells.add(event.getPos().immutable());
        });

        helper.runAfterDelay(35, () -> {
            check(bottomDownEvents.get() == 1,
                "single-cell molded anvil published " + bottomDownEvents.get() + " landing events");
            check(ordinaryEvents.get() == 0,
                "ordinary molded product published " + ordinaryEvents.get() + " landing events");
            check(wallEvents.get() == 0,
                "wall-oriented molded anvil published " + wallEvents.get() + " landing events");
            Set<BlockPos> expectedGiantCells = new HashSet<>();
            for (int x = -1; x <= 1; x++) {
                for (int z = -1; z <= 1; z++) {
                    expectedGiantCells.add(helper.absolutePos(
                        new BlockPos(giantCell.getX() + x, 2, giantCell.getZ() + z)
                    ));
                }
            }
            check(giantCells.equals(expectedGiantCells),
                "giant molded anvil struck " + giantCells + " instead of " + expectedGiantCells);
            check(bottomDown.isAlive() && ordinaryProduct.isAlive() && wallOriented.isAlive() && giant.isAlive(),
                "landing unexpectedly removed a molded product");
            check(helper.getBlockState(new BlockPos(3, 1, 3)).is(Blocks.CONCRETE.pick(DyeColor.LIME)),
                "long-fall molded anvil did not process its struck block");
            for (PlasticMaterial material : PlasticMaterial.values()) {
                int index = material.ordinal();
                check(shortEvents[index] == 1, material + " short fall published " + shortEvents[index] + " impacts");
                check(helper.getBlockState(shortTargets.get(index)).is(Blocks.CONCRETE.pick(DyeColor.LIME)),
                    material + " short fall did not process its struck block");
            }
            helper.succeed();
        });
    }

    @GameTest(timeoutTicks = 20)
    @EmptyTemplate(value = "11x6x7", floor = true)
    @TestHolder(description = "Engineering molded anvils use Silk Touch while universal anvils keep normal drops")
    static void engineeringAnvilUsesRoyalSilkTouchBreaking(ExtendedGameTestHelper helper) {
        BlockPos universalTarget = new BlockPos(3, 2, 3);
        BlockPos engineeringTarget = new BlockPos(7, 2, 3);
        helper.setBlock(universalTarget.below(), Blocks.STONECUTTER);
        helper.setBlock(engineeringTarget.below(), Blocks.STONECUTTER);
        helper.setBlock(universalTarget, Blocks.GLASS);
        helper.setBlock(engineeringTarget, Blocks.GLASS);

        UniversalPlasticEntity universal = createProduct(
            helper,
            new BlockPos(2, 4, 3),
            PlasticEntityOrientation.DEFAULT,
            MoldingProductTypes.ANVIL_ID
        );
        EngineeringPlasticEntity engineering = createEngineeringProduct(
            helper,
            new BlockPos(8, 4, 3),
            PlasticEntityOrientation.DEFAULT,
            MoldingProductTypes.ANVIL_ID
        );
        universal.setNoGravity(true);
        engineering.setNoGravity(true);

        check(handleGiantLanding(helper, universal, universalTarget.above(), 2.0F),
            "universal anvil did not consume its stonecutter break");
        check(handleGiantLanding(helper, engineering, engineeringTarget.above(), 2.0F),
            "engineering anvil did not consume its stonecutter break");
        check(helper.getBlockState(universalTarget).isAir(), "universal anvil did not break glass");
        check(helper.getBlockState(engineeringTarget).isAir(), "engineering anvil did not break glass");

        int universalGlass = helper.getLevel().getEntitiesOfClass(
            ItemEntity.class,
            new AABB(helper.absolutePos(universalTarget)).inflate(1.0D),
            item -> item.getItem().is(Blocks.GLASS.asItem())
        ).stream().mapToInt(item -> item.getItem().getCount()).sum();
        int engineeringGlass = helper.getLevel().getEntitiesOfClass(
            ItemEntity.class,
            new AABB(helper.absolutePos(engineeringTarget)).inflate(1.0D),
            item -> item.getItem().is(Blocks.GLASS.asItem())
        ).stream().mapToInt(item -> item.getItem().getCount()).sum();
        check(universalGlass == 0, "universal anvil unexpectedly used Silk Touch");
        check(engineeringGlass == 1, "engineering anvil did not produce one Silk Touch glass drop");
        helper.succeed();
    }

    @GameTest(timeoutTicks = 20)
    @EmptyTemplate(value = "7x6x7", floor = true)
    @TestHolder(description = "An exact 40 x 40 bottom grants molded giant-anvil ability")
    static void exactFortyPixelBottomIsGiant(ExtendedGameTestHelper helper) {
        UniversalPlasticEntity anvil = createGiantProduct(helper, new BlockPos(3, 2, 3));
        anvil.setNoGravity(true);
        check(anvil.isMoldedAnvil(), "40 x 40 molded product lost its anvil type");
        check(anvil.isMoldedGiantAnvil(), "exact 40 x 40 bottom did not grant giant-anvil ability");
        helper.succeed();
    }

    @GameTest(timeoutTicks = 20)
    @EmptyTemplate(value = "13x9x13", floor = true)
    @TestHolder(description = "A molded giant anvil crafts a 3 x 3 x 3 coal multiblock")
    static void giantAnvilCraftsMultiblock(ExtendedGameTestHelper helper) {
        BlockPos platformCenter = new BlockPos(7, 5, 7);
        for (int x = -1; x <= 1; x++) {
            for (int z = -1; z <= 1; z++) {
                for (int y = -3; y <= -1; y++) {
                    helper.setBlock(platformCenter.offset(x, y, z), Blocks.COAL_BLOCK);
                }
                helper.setBlock(
                    platformCenter.offset(x, 0, z),
                    x == 0 && z == 0 ? ModBlocks.SPACE_OVERCOMPRESSOR.get() : Blocks.CRAFTING_TABLE
                );
            }
        }
        UniversalPlasticEntity anvil = createGiantProduct(helper, new BlockPos(2, 7, 2));
        anvil.setNoGravity(true);

        boolean consumed = handleGiantLanding(helper, anvil, platformCenter.above(), 4.0F);
        check(!consumed, "multiblock landing was incorrectly consumed as a Large Cauldron impact");
        for (int x = -1; x <= 1; x++) {
            for (int z = -1; z <= 1; z++) {
                for (int y = -3; y <= -1; y++) {
                    check(helper.getBlockState(platformCenter.offset(x, y, z)).isAir(),
                        "coal multiblock input was not consumed");
                }
            }
        }
        BlockPos absoluteDropCenter = helper.absolutePos(platformCenter.below());
        int diamonds = helper.getLevel().getEntitiesOfClass(
            ItemEntity.class,
            new AABB(absoluteDropCenter).inflate(2.0D),
            entity -> entity.getItem().is(Blocks.DIAMOND_BLOCK.asItem())
        ).stream().mapToInt(entity -> entity.getItem().getCount()).sum();
        check(diamonds == 1, "coal multiblock produced " + diamonds + " diamond blocks");
        helper.succeed();
    }

    @GameTest(timeoutTicks = 20)
    @EmptyTemplate(value = "13x9x13", floor = true)
    @TestHolder(description = "A molded giant anvil converts the large-cake multiblock")
    static void giantAnvilConvertsMultiblock(ExtendedGameTestHelper helper) {
        BlockPos platformCenter = new BlockPos(7, 5, 7);
        for (int x = -1; x <= 1; x++) {
            for (int z = -1; z <= 1; z++) {
                helper.setBlock(platformCenter.offset(x, 0, z), Blocks.CRAFTING_TABLE);
                helper.setBlock(platformCenter.offset(x, -3, z), ModBlocks.CAKE_BLOCK.get());
            }
        }
        helper.setBlock(platformCenter.offset(0, -2, 0), ModBlocks.BERRY_CAKE_BLOCK.get());
        helper.setBlock(platformCenter.offset(-1, -2, 0), ModBlocks.BERRY_CAKE_BLOCK.get());
        helper.setBlock(platformCenter.offset(1, -2, 0), ModBlocks.BERRY_CAKE_BLOCK.get());
        helper.setBlock(platformCenter.offset(0, -2, -1), ModBlocks.BERRY_CAKE_BLOCK.get());
        helper.setBlock(platformCenter.offset(0, -2, 1), ModBlocks.BERRY_CAKE_BLOCK.get());
        helper.setBlock(platformCenter.offset(0, -1, 0), ModBlocks.CHOCOLATE_CAKE_BLOCK.get());
        UniversalPlasticEntity anvil = createGiantProduct(helper, new BlockPos(2, 7, 2));
        anvil.setNoGravity(true);

        handleGiantLanding(helper, anvil, platformCenter.above(), 4.0F);
        for (int x = -1; x <= 1; x++) {
            for (int z = -1; z <= 1; z++) {
                for (int y = -3; y <= -1; y++) {
                    check(helper.getBlockState(platformCenter.offset(x, y, z)).is(ModBlocks.LARGE_CAKE),
                        "large-cake conversion left an incorrect multiblock part");
                }
            }
        }
        helper.succeed();
    }

    @GameTest(timeoutTicks = 20)
    @EmptyTemplate(value = "13x6x13", floor = true)
    @TestHolder(description = "A molded giant anvil triggers a Heavy Iron Block ground shock")
    static void giantAnvilTriggersGroundShock(ExtendedGameTestHelper helper) {
        BlockPos shockCenter = new BlockPos(6, 1, 6);
        helper.setBlock(shockCenter, ModBlocks.HEAVY_IRON_BLOCK.get());
        for (Direction direction : Direction.Plane.HORIZONTAL) {
            helper.setBlock(shockCenter.relative(direction), Blocks.ANVIL);
        }
        for (int x : List.of(-1, 1)) {
            for (int z : List.of(-1, 1)) {
                helper.setBlock(shockCenter.offset(x, 0, z), Blocks.OBSIDIAN);
            }
        }
        BlockPos target = shockCenter.above().east(2);
        helper.setBlock(target, Blocks.STONE);
        UniversalPlasticEntity anvil = createGiantProduct(helper, new BlockPos(2, 4, 2));
        anvil.setNoGravity(true);

        handleGiantLanding(helper, anvil, shockCenter.above(), 3.0F);
        check(helper.getBlockState(target).isAir(), "molded giant anvil did not trigger ground-shock mining");
        helper.succeed();
    }

    @GameTest(timeoutTicks = 20)
    @EmptyTemplate(value = "13x10x13", floor = true)
    @TestHolder(description = "A molded giant anvil processes fluid mixing in a Large Cauldron")
    static void giantAnvilProcessesLargeCauldron(ExtendedGameTestHelper helper) {
        BlockPos cauldronBase = new BlockPos(7, 1, 7);
        LargeCauldronBlockEntity cauldron = placeLargeCauldron(helper, cauldronBase);
        check(PlasticraftTestData.fluids(cauldron.getFluids()).fill(
            new FluidStack(PlasticraftFluids.UNIVERSAL_PLASTIC_MELT.get(), 1000),
            FluidTransfer.EXECUTE
        ) == 1000, "failed to fill plastic melt into the Large Cauldron");
        check(PlasticraftTestData.fluids(cauldron.getFluids()).fill(
            new FluidStack(Fluids.WATER, 1000),
            FluidTransfer.EXECUTE
        ) == 1000, "failed to fill water into the Large Cauldron");
        UniversalPlasticEntity anvil = createGiantProduct(helper, new BlockPos(2, 7, 2));
        anvil.setNoGravity(true);

        boolean consumed = handleGiantLanding(helper, anvil, cauldronBase.above(3), 4.0F);
        check(consumed, "Large Cauldron impact did not consume the ordinary landing event");
        check(cauldron.getFluids().getTotalAmount() == 0, "Large Cauldron retained mixed input fluids");
        check(outputCount(cauldron, PlasticraftBlocks.UNIVERSAL_PLASTIC.asItem()) == 0,
            "Large Cauldron produced plastic blocks instead of granules");
        check(outputCount(cauldron, PlasticraftItems.UNIVERSAL_PLASTIC_GRANULE.get()) == 16,
            "Large Cauldron did not produce 16 universal plastic granules");
        helper.succeed();
    }

    @GameTest(timeoutTicks = 20)
    @EmptyTemplate(value = "13x8x13", floor = true)
    @TestHolder(description = "One large cauldron impact processes at most nine normal stacks without duplicating inputs or reprocessing fresh outputs")
    static void moldedCauldronRecipePassesFollowTier(ExtendedGameTestHelper helper) {
        UniversalPlasticEntity anvil = createProduct(
            helper,
            new BlockPos(1, 6, 1),
            PlasticEntityOrientation.DEFAULT,
            MoldingProductTypes.ANVIL_ID
        );
        anvil.setNoGravity(true);
        UniversalPlasticEntity ordinary = createCauldronProduct(
            helper,
            new BlockPos(2, 2, 2),
            17,
            12,
            12,
            MoldingProductTypes.CAULDRON_ID
        );
        UniversalPlasticEntity large = createCauldronProduct(
            helper,
            new BlockPos(7, 2, 7),
            2,
            41,
            8,
            MoldingProductTypes.LARGE_CAULDRON_ID
        );
        loadCauldronInput(ordinary);
        PlasticraftTestData.items(large.getItemHandler()).insertItem(32, new ItemStack(Items.STICK, 576), false);

        CauldronImpactRecipeProcessor.process(helper.getLevel(), anvil, ordinary);
        CauldronImpactRecipeProcessor.process(helper.getLevel(), anvil, large);

        checkRecipePasses(ordinary, "ordinary");
        check(countItem(PlasticraftTestData.items(large.getItemHandler()), Items.STICK) == 0,
            "large cauldron failed to consume nine stacks of input");
        check(countItem(PlasticraftTestData.items(large.getItemHandler()), Items.DIAMOND) == 576,
            "large cauldron lost or duplicated its nine batches");
        check(countItem(PlasticraftTestData.items(large.getItemHandler()), Items.EMERALD) == 0,
            "large cauldron reprocessed fresh outputs during the same impact");
        CauldronImpactRecipeProcessor.process(helper.getLevel(), anvil, large);
        check(countItem(PlasticraftTestData.items(large.getItemHandler()), Items.DIAMOND) == 576,
            "duplicate landing cells processed the same pot twice");
        helper.succeed();
    }

    @GameTest(timeoutTicks = 20)
    @EmptyTemplate(value = "9x8x9", floor = true)
    @TestHolder(description = "Large cauldron floor cells independently insert and extract their inputs in every orientation and persist oversized stacks")
    static void largeCauldronInteractionCellsAndPersistence(ExtendedGameTestHelper helper) {
        UniversalPlasticEntity pot = createCauldronProduct(helper, new BlockPos(4, 2, 4), 2, 41, 32, MoldingProductTypes.LARGE_CAULDRON_ID);
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        Item[] items = {Items.IRON_INGOT, Items.COPPER_INGOT, Items.COAL, Items.CHARCOAL,
            Items.COBBLESTONE, Items.DIRT, Items.SAND, Items.GRAVEL};
        for (Direction opening : Direction.values()) {
            for (int turn = 0; turn < 4; turn++) {
                pot.setOrientation(new PlasticEntityOrientation(opening, turn));
                for (int slot = 0; slot < 8; slot++) {
                    Vec3 point = MoldedLargeCauldronInteraction.localPoint(pot, MoldedLargeCauldronInteraction.inputPosition(pot, slot));
                    player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(items[slot], 64));
                    check(clickLarge(pot, player, point, point.add(0, 2, 0)).consumesAction(), "large pot rejected floor insertion at " + opening + "/" + turn + "/" + slot);
                    check(PlasticraftTestData.items(pot.getItemHandler()).getStackInSlot(32 + slot).getCount() == 64, "floor click selected the wrong input cell");
                }
                pot.insertRecipeOutput(new ItemStack(Items.DIAMOND, 3));
                for (int slot = 0; slot < 8; slot++) {
                    Vec3 point = MoldedLargeCauldronInteraction.localPoint(pot, MoldedLargeCauldronInteraction.inputPosition(pot, slot));
                    player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
                    clickLarge(pot, player, point, point.add(0, 2, 0));
                    check(player.getMainHandItem().is(items[slot]) && player.getMainHandItem().getCount() == 64, "floor cell did not return its own input to the hand");
                    check(countItem(PlasticraftTestData.items(pot.getItemHandler()), Items.DIAMOND) == 3,
                        "input extraction also removed output items");
                }
                player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
                Vec3 center = MoldedLargeCauldronInteraction.localPoint(pot, MoldedLargeCauldronInteraction.inputPosition(pot, -1));
                clickLarge(pot, player, center, center.add(0, 2, 0));
                check(player.getMainHandItem().is(Items.DIAMOND) && player.getMainHandItem().getCount() == 3, "center floor did not return outputs");
            }
        }
        pot.setOrientation(PlasticEntityOrientation.DEFAULT);
        PlasticraftTestData.items(pot.getItemHandler()).insertItem(32, new ItemStack(Items.IRON_INGOT, 576), false);
        CompoundTag saved = PlasticraftTestData.save(pot);
        pot.discard();
        UniversalPlasticEntity loaded = new UniversalPlasticEntity(PlasticraftEntities.UNIVERSAL_PLASTIC.get(), helper.getLevel());
        PlasticraftTestData.read(loaded.registryAccess(), saved, loaded::load);
        check(PlasticraftTestData.items(loaded.getItemHandler()).getStackInSlot(32).getCount() == 576, "saving oversized large-cauldron input lost its count");
        player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
        Vec3 input = MoldedLargeCauldronInteraction.localPoint(loaded, MoldedLargeCauldronInteraction.inputPosition(loaded, 0));
        clickLarge(loaded, player, input, input.add(0, 2, 0));
        check(countInventoryItem(player, Items.IRON_INGOT) == 576, "oversized input extraction lost inventory stacks");
        check(PlasticraftTestData.items(loaded.getItemHandler()).getStackInSlot(32).isEmpty(), "oversized input extraction left items behind");
        player.discard();
        helper.succeed();
    }

    @GameTest(timeoutTicks = 20)
    @EmptyTemplate(value = "9x8x9", floor = true)
    @TestHolder(description = "Large cauldron automation separates input sides from the output bottom and fluid containers select layers by height")
    static void largeCauldronAutomationAndFluidInteractions(ExtendedGameTestHelper helper) {
        UniversalPlasticEntity pot = createCauldronProduct(helper, new BlockPos(4, 2, 4), 2, 41, 32, MoldingProductTypes.LARGE_CAULDRON_ID);
        PlasticraftTestData.ItemsView top = PlasticraftTestData.items(pot.getCapability(Capabilities.Item.ENTITY_AUTOMATION, Direction.UP));
        var bottom = PlasticraftTestData.items(pot.getCapability(Capabilities.Item.ENTITY_AUTOMATION, Direction.DOWN));
        check(top != null && bottom != null, "large pot did not expose sided automation");
        check(top.insertItem(0, new ItemStack(Items.IRON_INGOT), false).isEmpty(), "top automation rejected input");
        check(top.extractItem(0, 64, false).isEmpty(), "top automation extracted an input");
        check(bottom.insertItem(0, new ItemStack(Items.DIRT), false).getCount() == 1, "bottom automation inserted into outputs");
        pot.insertRecipeOutput(new ItemStack(Items.DIAMOND, 2));
        check(bottom.extractItem(0, 64, false).getCount() == 2, "bottom automation could not extract outputs");
        pot.getMoldedFluidHandler().fill(new FluidStack(Fluids.WATER, 32_000), FluidTransfer.EXECUTE);
        pot.getMoldedFluidHandler().fill(new FluidStack(Fluids.LAVA, 16_000), FluidTransfer.EXECUTE);
        check(PlasticraftTestData.fluids(pot.getCapability(Capabilities.Fluid.ENTITY,
            Direction.UP)).drain(1000, FluidTransfer.SIMULATE).is(Fluids.LAVA), "top fluid capability did not expose top layer");
        check(PlasticraftTestData.fluids(pot.getCapability(Capabilities.Fluid.ENTITY,
            Direction.DOWN)).drain(1000, FluidTransfer.SIMULATE).is(Fluids.WATER), "bottom fluid capability did not expose bottom layer");
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        AABB bounds = pot.plasticraft$getGeometry().localBounds();
        AABB cavity = MoldedLargeCauldronInteraction.cavity(pot);
        Vec3 low = new Vec3(bounds.minX, cavity.minY + cavity.getYsize() * 16000 / 512000, bounds.getCenter().z);
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.BUCKET));
        clickLarge(pot, player, low, low.add(-2, 0, 0));
        check(player.getMainHandItem().is(Items.WATER_BUCKET), "low side bucket drained the wrong layer");
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.BUCKET));
        Vec3 high = new Vec3(bounds.minX, cavity.maxY, bounds.getCenter().z);
        clickLarge(pot, player, high, high.add(-2, 0, 0));
        check(player.getMainHandItem().is(Items.LAVA_BUCKET), "high side bucket drained the wrong layer");
        pot.getMoldedFluidHandler().discardFluids();
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.BUCKET));
        clickLarge(pot, player, high, high.add(-2, 0, 0));
        check(countItem(PlasticraftTestData.items(pot.getItemHandler()), Items.BUCKET) == 0,
            "failed fluid interaction inserted its bucket into input");
        pot.getMoldedFluidHandler().fill(new FluidStack(Fluids.WATER, 1000), FluidTransfer.EXECUTE);
        pot.getMoldedFluidHandler().fill(new FluidStack(PlasticraftFluids.HIGH_HEAT_FUEL.get(), 1000), FluidTransfer.EXECUTE);
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.FLINT_AND_STEEL));
        clickLarge(pot, player, high, high.add(-2, 0, 0));
        check(pot.anvilcraft$isIgnited(), "large pot could not ignite fuel above water");
        pot.getMoldedFluidHandler().fill(new FluidStack(Fluids.LAVA, 1000), FluidTransfer.EXECUTE);
        pot.plasticraft$tickBonded();
        check(!pot.anvilcraft$isIgnited(), "covering fuel with a nonflammable layer did not extinguish the large pot");
        player.setItemInHand(InteractionHand.MAIN_HAND, ModBlocks.MENGER_SPONGE.asStack());
        clickLarge(pot, player, high, high.add(-2, 0, 0));
        check(pot.getMoldedFluidHandler().copyFluids().isEmpty(), "Menger sponge did not empty all fluid layers");
        BlockPos bondedPos = pot.blockPosition();
        helper.getLevel().setBlock(bondedPos, pot.getDisplayState().setValue(AbstractPlasticEntityBlock.BONDED, true), Block.UPDATE_ALL);
        BondedEntityBlockEntity bonded = (BondedEntityBlockEntity) helper.getLevel().getBlockEntity(bondedPos);
        check(bonded != null && bonded.initialize(pot, pot.getDisplayState(), Direction.UP, PlasticEntityOrientation.DEFAULT, true), "large pot could not enter bonded form");
        pot.discard();
        UniversalPlasticEntity fixed = (UniversalPlasticEntity) bonded.getOrCreateRenderEntity();
        fixed.insertRecipeOutput(new ItemStack(Items.DIAMOND, 3));
        var bondedBottom = PlasticraftTestData.items(helper.getLevel().getCapability(Capabilities.Item.BLOCK, bondedPos, Direction.DOWN));
        check(bondedBottom != null && countItem(bondedBottom, Items.IRON_INGOT) == 0, "bonded bottom exposed input inventory");
        check(countItem(bondedBottom, Items.DIAMOND) == 3, "bonded bottom did not expose output inventory");
        player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
        Vec3 fixedCenter = MoldedLargeCauldronInteraction.inputPosition(fixed, -1);
        player.snapTo(fixedCenter.add(0, 2, 0));
        check(bonded.interact(player, InteractionHand.MAIN_HAND, new BlockHitResult(fixedCenter, Direction.UP, bondedPos, false)).consumesAction(), "bonded floor did not accept an output extraction click");
        check(player.getMainHandItem().is(Items.DIAMOND) && player.getMainHandItem().getCount() == 3, "bonded floor click lost output items");
        player.discard();
        helper.succeed();
    }

    @GameTest(timeoutTicks = 30)
    @EmptyTemplate(value = "27x9x9", floor = true)
    @TestHolder(description = "五种大型塑料锅混合和固液冷却都从实际扣量的熔体层取色")
    static void largeCauldronColorsFollowConsumption(ExtendedGameTestHelper helper) {
        PlasticMaterial[] materials = PlasticMaterial.values();
        for (int index = 0; index < materials.length; index++) {
            PlasticMaterial material = materials[index];
            BlockPos pos = new BlockPos(3 + index * 5, 2, 4);
            UniversalPlasticEntity pot = createCauldronProduct(
                helper, pos, 2, 41, 8, MoldingProductTypes.LARGE_CAULDRON_ID, false, material
            );
            var items = pot.getMoldedItemHandler();
            var fluids = pot.getMoldedFluidHandler();
            FluidStack bottom = dyedMelt(material, DyeColor.BLUE, 500);
            for (int mode = 0; mode < 3; mode++) {
                boolean mixing = mode == 0;
                PlasticMaterial source = mode == 2 ? materials[(index + 1) % materials.length] : material;
                FluidStack red = dyedMelt(source, DyeColor.RED, 1000);
                fluids.setFluids(mixing ? List.of(bottom, red, new FluidStack(Fluids.WATER, 1000)) : List.of(bottom, red));
                items.setStackInSlot(0, ItemStack.EMPTY);
                if (!mixing) {
                    items.setStackInSlot(32, new ItemStack(Items.ICE));
                }
                var anvil = createGiantProduct(helper, pos.above(4));
                CauldronImpactRecipeProcessor.process(helper.getLevel(), anvil, pot);
                anvil.discard();
                String phase = material.key() + (mixing ? "加水" : "加冰") + source.key();
                var result = items.getStackInSlot(0);
                check(result.is(source.granule()) && result.getCount() == 16 && PlasticMeltColor.get(result) == DyeColor.RED,
                    phase + "未按消耗的红色层造粒");
                check(fluids.copyFluids().size() == 1 && FluidStack.matches(fluids.getBottomFluid(), bottom)
                    && items.getStackInSlot(32).isEmpty(), phase + "扣错液层或冷却原料");
            }
        }
        helper.succeed();
    }

    private static FluidStack dyedMelt(PlasticMaterial material, DyeColor color, int amount) {
        var melt = new FluidStack(material.melt(), amount);
        PlasticMeltColor.set(melt, color);
        return melt;
    }

    @GameTest(timeoutTicks = 510)
    @EmptyTemplate(value = "16x10x10", floor = true)
    @TestHolder(description = "跳过缺少催化剂的下层，已开始反应时暂停保留进度")
    static void largeCauldronSelectsActiveReaction(ExtendedGameTestHelper helper) {
        var cell = new BlockPos(4, 2, 4);
        var upper = createCauldronProduct(helper, cell, 2, 41, 16, MoldingProductTypes.LARGE_CAULDRON_ID);
        var paused = createCauldronProduct(helper, cell.east(7), 2, 41, 16, MoldingProductTypes.LARGE_CAULDRON_ID);
        var melt = dyedMelt(PlasticMaterial.UNIVERSAL, DyeColor.BLUE, 1000);
        var oil = new FluidStack(PlasticraftFluids.PLASTIC_OIL.get(), 600);
        for (var pot : List.of(upper, paused)) {
            helper.getLevel().setBlockAndUpdate(pot.blockPosition().below(), Blocks.BLUE_ICE.defaultBlockState());
            pot.getMoldedItemHandler().setStackInSlot(32, ModItems.RESIN.asStack());
            pot.getMoldedFluidHandler().setFluids(List.of(melt, oil));
        }
        paused.getMoldedItemHandler().setStackInSlot(33, ModItems.ROYAL_STEEL_INGOT.asStack());
        helper.startSequence()
            .thenExecuteAfter(350, () -> paused.getMoldedItemHandler().setStackInSlot(33, ItemStack.EMPTY))
            .thenExecuteAfter(70, () -> {
                var fluids = upper.getMoldedFluidHandler();
                helper.assertTrue(FluidStack.matches(fluids.getBottomFluid(), melt)
                    && FluidStack.matches(fluids.getFluidInTank(1), new FluidStack(PlasticMaterial.ELASTIC.melt(), 600)),
                    "无法反应的底层阻挡了上层塑料油催化");
                paused.getMoldedItemHandler().setStackInSlot(33, ModItems.ROYAL_STEEL_INGOT.asStack());
            })
            .thenExecuteAfter(70, () -> {
                var fluids = paused.getMoldedFluidHandler();
                helper.assertTrue(FluidStack.matches(fluids.getBottomFluid(), dyedMelt(PlasticMaterial.ENGINEERING, DyeColor.BLUE, 1000))
                    && FluidStack.matches(fluids.getFluidInTank(1), oil), "暂停时反应被另一层抢占，未能恢复此前进度");
            })
            .thenSucceed();
    }

    @GameTest(timeoutTicks = 490)
    @EmptyTemplate(value = "16x10x10", floor = true)
    @TestHolder(description = "大型塑料锅粘合后延续催化且不移动燃料层，目标层满时保留原料并在腾空后完成")
    static void largeCauldronCatalysisPreservesLayers(ExtendedGameTestHelper helper) {
        BlockPos start = new BlockPos(4, 2, 4);
        var moving = createCauldronProduct(helper, start, 2, 41, 16, MoldingProductTypes.LARGE_CAULDRON_ID);
        var full = createCauldronProduct(helper, start.east(7), 2, 41, 16, MoldingProductTypes.LARGE_CAULDRON_ID);
        var melt = dyedMelt(PlasticMaterial.UNIVERSAL, DyeColor.BLUE, 1000);
        var product = dyedMelt(PlasticMaterial.ENGINEERING, DyeColor.BLUE, 1000);
        var fuel = new FluidStack(PlasticraftFluids.HIGH_HEAT_FUEL.get(), 1000);
        var fullTank = full.getMoldedFluidHandler();
        var maximum = product.copyWithAmount(fullTank.getTankCapacity(0));
        for (var pot : List.of(moving, full)) {
            helper.getLevel().setBlockAndUpdate(pot.blockPosition().below(), Blocks.BLUE_ICE.defaultBlockState());
            pot.getMoldedItemHandler().setStackInSlot(32, ModItems.ROYAL_STEEL_INGOT.asStack());
            pot.getMoldedFluidHandler().setFluids(pot == moving ? List.of(melt, fuel) : List.of(melt, maximum, fuel));
            pot.anvilcraft$setIgnited(true);
        }
        helper.runAfterDelay(350, () -> {
            var progress = moving.getCatalysisProgress();
            helper.assertTrue(progress != null && progress.reaction().matches(0, melt) && !progress.reaction().matches(1, melt)
                && !progress.reaction().matches(0, dyedMelt(PlasticMaterial.UNIVERSAL, DyeColor.RED, 1000))
                && FluidStack.matches(progress.reaction().result(), product), "催化选中了错误剂量、颜色或层位");
            var pos = moving.blockPosition();
            var level = helper.getLevel();
            level.setBlockAndUpdate(pos, moving.getDisplayState().setValue(AbstractPlasticEntityBlock.BONDED, true));
            var anchor = (BondedEntityBlockEntity) level.getBlockEntity(pos);
            helper.assertTrue(anchor != null && anchor.initialize(moving, moving.getDisplayState(),
                Direction.UP, PlasticEntityOrientation.DEFAULT, true), "无法粘合反应中的大锅");
            moving.discard();
            var fixed = (UniversalPlasticEntity) anchor.getOrCreateRenderEntity();
            helper.startSequence()
                .thenExecuteAfter(70, () -> {
                    helper.assertTrue(fixed != null && FluidStack.matches(fixed.getMoldedFluidHandler().getBottomFluid(), product)
                        && fixed.anvilcraft$isIgnited() && FluidStack.matches(fixed.plasticraft$ignitionFluid(), fuel),
                        "粘合后丢失了反应进度、底层颜色或顶层火焰");
                    helper.assertTrue(FluidStack.matches(fullTank.getBottomFluid(), melt)
                        && FluidStack.matches(fullTank.getFluidInTank(1), maximum), "产物层已满仍改动了反应原料");
                    fullTank.setFluids(List.of(melt, maximum.copyWithAmount(maximum.getAmount() - 1000), fuel));
                })
                .thenExecuteAfter(3, () -> helper.assertTrue(fullTank.copyFluids().size() == 2
                    && FluidStack.matches(fullTank.getBottomFluid(), maximum)
                    && FluidStack.matches(fullTank.getFluidInTank(1), fuel), "产物有空间后没有原位合并"))
                .thenSucceed();
        });
    }

    @GameTest(timeoutTicks = 20)
    @EmptyTemplate(value = "11x9x9", floor = true)
    @TestHolder(description = "大锅原位染色保留燃料层序，合并后超容量时不耗染料")
    static void largeCauldronDyePreservesLayers(ExtendedGameTestHelper helper) {
        var pot = createCauldronProduct(helper, new BlockPos(5, 2, 4), 2, 41, 8, MoldingProductTypes.LARGE_CAULDRON_ID);
        var bottom = dyedMelt(PlasticMaterial.UNIVERSAL, DyeColor.BLUE, 1000);
        var fuel = new FluidStack(PlasticraftFluids.HIGH_HEAT_FUEL.get(), 1000);
        var fluids = pot.getMoldedFluidHandler();
        var items = pot.getMoldedItemHandler();
        fluids.setFluids(List.of(bottom, fuel));
        pot.anvilcraft$setIgnited(true);
        items.setStackInSlot(32, new ItemStack(Items.DYE.pick(DyeColor.RED), 2));
        CauldronImpactRecipeProcessor.process(helper.getLevel(), createGiantProduct(helper, new BlockPos(3, 6, 4)), pot);
        pot.plasticraft$tickBonded();
        check(PlasticMeltColor.get(fluids.getBottomFluid()) == DyeColor.RED && FluidStack.matches(fuel, pot.plasticraft$ignitionFluid())
            && pot.anvilcraft$isIgnited(), "底层染色改变了顶部燃料或熄灭了火焰");
        check(items.getStackInSlot(32).getCount() == 1, "熔体已染成红色后继续扣除红色染料");
        var full = dyedMelt(PlasticMaterial.UNIVERSAL, DyeColor.RED, fluids.getTankCapacity(0));
        fluids.setFluids(List.of(bottom, full));
        items.setStackInSlot(32, new ItemStack(Items.DYE.pick(DyeColor.RED)));
        CauldronImpactRecipeProcessor.process(helper.getLevel(), createGiantProduct(helper, new BlockPos(7, 6, 4)), pot);
        check(items.getStackInSlot(32).is(Items.DYE.pick(DyeColor.RED)) && FluidStack.matches(bottom, fluids.getFluidInTank(0))
            && FluidStack.matches(full, fluids.getFluidInTank(1)), "合并目标已满仍消耗了染料或移动了熔体");
        fluids.setFluids(List.of(dyedMelt(PlasticMaterial.UNIVERSAL, DyeColor.RED, 500), bottom));
        CauldronImpactRecipeProcessor.process(helper.getLevel(), createGiantProduct(helper, new BlockPos(5, 6, 4)), pot);
        check(items.getStackInSlot(32).isEmpty() && fluids.copyFluids().size() == 1
            && FluidStack.matches(dyedMelt(PlasticMaterial.UNIVERSAL, DyeColor.RED, 1500), fluids.getBottomFluid()),
            "目标颜色已存在时未选择异色层或合并数量错误");
        helper.succeed();
    }

    @GameTest(timeoutTicks = 20)
    @EmptyTemplate(value = "15x9x9", floor = true)
    @TestHolder(description = "压缩和液态魔咒加工都在下一次消耗超出单组预算时停止")
    static void largeCauldronGroupStopsBeforeOverspend(ExtendedGameTestHelper helper) {
        int oldLimit = AnvilCraft.CONFIG.machines.largeCauldronMaxProcessEfficiency;
        try {
            AnvilCraft.CONFIG.machines.largeCauldronMaxProcessEfficiency = 1;
            var anvil = createGiantProduct(helper, new BlockPos(7, 6, 4));
            var pot = createCauldronProduct(helper, new BlockPos(4, 2, 4), 2, 41, 8, MoldingProductTypes.LARGE_CAULDRON_ID);
            pot.getMoldedItemHandler().setStackInSlot(32, new ItemStack(Items.BAMBOO, 72));
            CauldronImpactRecipeProcessor.process(helper.getLevel(), anvil, pot);
            check(pot.getMoldedItemHandler().getStackInSlot(32).getCount() == 9
                && pot.getMoldedItemHandler().getStackInSlot(0).getCount() == 7, "单组竹子压缩越过普通堆叠预算");
            var magic = createCauldronProduct(helper, new BlockPos(10, 2, 4), 2, 41, 8, MoldingProductTypes.LARGE_CAULDRON_ID);
            magic.getMoldedItemHandler().setStackInSlot(32, new ItemStack(Items.LAPIS_LAZULI, 66));
            magic.getMoldedFluidHandler().setFluids(List.of(new FluidStack(ModFluids.EXP_FLUID.get(), 44000)));
            CauldronImpactRecipeProcessor.process(helper.getLevel(), anvil, magic);
            check(magic.getMoldedItemHandler().getStackInSlot(32).getCount() == 3, "单组液态魔咒加工消耗了超额青金石");
        } finally {
            AnvilCraft.CONFIG.machines.largeCauldronMaxProcessEfficiency = oldLimit;
        }
        helper.succeed();
    }

    @GameTest(timeoutTicks = 20)
    @EmptyTemplate(value = "9x8x9", floor = true)
    @TestHolder(description = "营火上的大锅可压缩旧产物，但不会把原料当成旧产物")
    static void largeCauldronCompressesOnlyPriorOutputsOnCampfire(ExtendedGameTestHelper helper) {
        BlockPos fire = new BlockPos(4, 2, 4);
        helper.setBlock(fire, Blocks.CAMPFIRE);
        var pot = createCauldronProduct(helper, fire.above(), 2, 41, 8, MoldingProductTypes.LARGE_CAULDRON_ID);
        placeCauldronBottomOnWorkBlock(pot, helper.absolutePos(fire));
        pot.insertRecipeOutput(new ItemStack(Items.BAMBOO, 9));
        pot.getMoldedItemHandler().setStackInSlot(32, new ItemStack(Items.BAMBOO, 9));
        var anvil = createGiantProduct(helper, fire.above(4));
        CauldronImpactRecipeProcessor.process(helper.getLevel(), anvil, pot);
        check(countItem(PlasticraftTestData.items(pot.getMoldedItemHandler()), Items.BAMBOO_BLOCK) == 1
            && pot.getMoldedItemHandler().getStackInSlot(32).getCount() == 9, "有效工作方块没有正确区分原料和旧产物");
        helper.succeed();
    }

    @GameTest(timeoutTicks = 20)
    @EmptyTemplate(value = "9x8x9", floor = true)
    @TestHolder(description = "Large molded cauldron mixing preserves melt color and leaves fluids intact when outputs cannot fit")
    static void largeCauldronMixingPreservesResources(ExtendedGameTestHelper helper) {
        UniversalPlasticEntity pot = createCauldronProduct(helper, new BlockPos(4, 2, 4), 2, 41, 8, MoldingProductTypes.LARGE_CAULDRON_ID);
        UniversalPlasticEntity anvil = createProduct(helper, new BlockPos(1, 6, 1), PlasticEntityOrientation.DEFAULT, MoldingProductTypes.ANVIL_ID);
        FluidStack melt = new FluidStack(PlasticraftFluids.UNIVERSAL_PLASTIC_MELT.get(), 1000);
        PlasticMeltColor.set(melt, DyeColor.BLUE);
        pot.getMoldedFluidHandler().fill(melt, FluidTransfer.EXECUTE);
        pot.getMoldedFluidHandler().fill(new FluidStack(Fluids.WATER, 1000), FluidTransfer.EXECUTE);
        for (int slot = 0; slot < 32; slot++) pot.getMoldedItemHandler().setStackInSlot(slot, new ItemStack(Items.BARRIER, 64));
        CauldronImpactRecipeProcessor.process(helper.getLevel(), anvil, pot);
        check(pot.getMoldedFluidHandler().copyFluids().stream().mapToInt(FluidStack::getAmount).sum() == 2000, "full output consumed mixing fluids");
        pot.getMoldedItemHandler().setStackInSlot(0, ItemStack.EMPTY);
        UniversalPlasticEntity nextAnvil = createProduct(helper, new BlockPos(2, 6, 1), PlasticEntityOrientation.DEFAULT, MoldingProductTypes.ANVIL_ID);
        CauldronImpactRecipeProcessor.process(helper.getLevel(), nextAnvil, pot);
        check(pot.getMoldedFluidHandler().copyFluids().isEmpty(), "large plastic pot did not consume the mixing inputs");
        ItemStack result = PlasticraftTestData.items(pot.getItemHandler()).getStackInSlot(0);
        check(result.is(PlasticraftItems.UNIVERSAL_PLASTIC_GRANULE.get()) && result.getCount() == 16, "large plastic pot mixing produced the wrong output");
        check(PlasticMeltColor.get(result) == DyeColor.BLUE, "large plastic pot mixing lost the melt color");
        int anvilX = 3;
        for (var fluid : List.of(PlasticraftFluids.PLASTIC_OIL.get(), PlasticraftFluids.HIGH_HEAT_FUEL.get())) {
            pot.getMoldedFluidHandler().setFluids(List.of(
                new FluidStack(fluid, 9), new FluidStack(PlasticraftFluids.CRUDE_OIL_ACID.get(), 6)
            ));
            UniversalPlasticEntity impact = createProduct(helper, new BlockPos(anvilX++, 6, 1),
                PlasticEntityOrientation.DEFAULT, MoldingProductTypes.ANVIL_ID);
            CauldronImpactRecipeProcessor.process(helper.getLevel(), impact, pot);
            var layers = pot.getMoldedFluidHandler().copyFluids().stream().filter(stack -> !stack.isEmpty()).toList();
            check(layers.size() == 1 && layers.getFirst().is(fluid) && layers.getFirst().getAmount() == 33,
                "大型成型锅未消耗 6 mB 原油精华并按最大批次增产 " + fluid);
        }
        helper.succeed();
    }

    @GameTest(timeoutTicks = 20)
    @EmptyTemplate(value = "9x8x9", floor = true)
    @TestHolder(description = "Large molded cauldrons perform liquid enchantment without consuming unrelated layers")
    static void largeCauldronLiquidEnchantment(ExtendedGameTestHelper helper) {
        UniversalPlasticEntity pot = createCauldronProduct(helper, new BlockPos(4, 2, 4), 2, 41, 8, MoldingProductTypes.LARGE_CAULDRON_ID);
        UniversalPlasticEntity anvil = createProduct(helper, new BlockPos(1, 6, 1), PlasticEntityOrientation.DEFAULT, MoldingProductTypes.ANVIL_ID);
        pot.getMoldedFluidHandler().fill(new FluidStack(Fluids.WATER, 1000), FluidTransfer.EXECUTE);
        pot.getMoldedFluidHandler().fill(new FluidStack(ModFluids.EXP_FLUID.get(), 2000), FluidTransfer.EXECUTE);
        PlasticraftTestData.items(pot.getItemHandler()).insertItem(32, new ItemStack(Items.LAPIS_LAZULI, 3), false);
        CauldronImpactRecipeProcessor.process(helper.getLevel(), anvil, pot);
        check(countItem(PlasticraftTestData.items(pot.getItemHandler()), Items.LAPIS_LAZULI) == 0,
            "liquid enchantment did not consume lapis");
        check(pot.getMoldedFluidHandler().drain(new FluidStack(ModFluids.LIQUID_ENCHANTMENT.get(),
            1), FluidTransfer.SIMULATE).getAmount() == 1, "large plastic pot did not create blank liquid enchantment");
        check(pot.getMoldedFluidHandler().getBottomFluid().is(Fluids.WATER) && pot.getMoldedFluidHandler().getBottomFluid().getAmount() == 1000, "liquid enchantment consumed an unrelated layer");
        helper.succeed();
    }

    private static InteractionResult clickLarge(UniversalPlasticEntity pot, Player player, Vec3 point, Vec3 eye) {
        Vec3 world = pot.plasticraft$getGeometry().worldPointAt(pot.position(), pot.getOrientation(), point);
        Vec3 worldEye = pot.plasticraft$getGeometry().worldPointAt(pot.position(), pot.getOrientation(), eye);
        player.snapTo(worldEye.add(0, -player.getEyeHeight(), 0));
        return pot.interactAt(player, world.subtract(pot.position()), InteractionHand.MAIN_HAND);
    }

    @GameTest(timeoutTicks = 20)
    @EmptyTemplate(value = "13x8x9", floor = true)
    @TestHolder(description = "Large cauldron recipes roll back failed branches, consume nonbottom layers and commit multiple fluids atomically")
    static void largeCauldronLayeredRecipeTransactions(ExtendedGameTestHelper helper) {
        UniversalPlasticEntity anvil = createProduct(helper, new BlockPos(1, 6, 1), PlasticEntityOrientation.DEFAULT, MoldingProductTypes.ANVIL_ID);
        for (boolean full : new boolean[]{false, true}) {
            UniversalPlasticEntity pot = createCauldronProduct(helper, new BlockPos(full ? 9 : 4, 2, 4), 2, 41, 8, MoldingProductTypes.LARGE_CAULDRON_ID);
            // 不足一桶的经验不会触发本体经验宝石配方，保留它作为事务无关层。
            pot.getMoldedFluidHandler().fill(new FluidStack(ModFluids.EXP_FLUID.get(), 500), FluidTransfer.EXECUTE);
            pot.getMoldedFluidHandler().fill(new FluidStack(ModFluids.OIL.get(), full ? 64_000 : 500), FluidTransfer.EXECUTE);
            pot.getMoldedFluidHandler().fill(new FluidStack(Fluids.WATER, 1000), FluidTransfer.EXECUTE);
            PlasticraftTestData.items(pot.getItemHandler()).insertItem(32, new ItemStack(Items.PRISMARINE_SHARD), false);
            CauldronImpactRecipeProcessor.process(helper.getLevel(), anvil, pot);
            check(countItem(PlasticraftTestData.items(pot.getItemHandler()), Items.PRISMARINE_SHARD) == (full ? 1 : 0),
                "layered recipe consumed the wrong input count with full=" + full);
            check(countItem(PlasticraftTestData.items(pot.getItemHandler()), Items.NETHER_STAR) == (full ? 0 : 1),
                "layered recipe did not commit its output with full=" + full);
            check(pot.getMoldedFluidHandler().drain(new FluidStack(Fluids.WATER, 1000), FluidTransfer.SIMULATE).getAmount() == 1000,
                "failed branch or full-layer check lost water with full=" + full);
            check(pot.getMoldedFluidHandler().drain(new FluidStack(ModFluids.OIL.get(),
                64_000), FluidTransfer.SIMULATE).getAmount() == (full ? 64_000 : 1500),
                "layered recipe duplicated or lost a fluid output with full=" + full);
            check(pot.getMoldedFluidHandler().getBottomFluid().is(ModFluids.EXP_FLUID.get())
                && pot.getMoldedFluidHandler().getBottomFluid().getAmount() == 500, "layered recipe consumed unrelated experience fluid with full=" + full);
        }
        helper.succeed();
    }

    @GameTest(timeoutTicks = 20)
    @EmptyTemplate(value = "9x8x9", floor = true)
    @TestHolder(description = "Large-cauldron output reprocessing preserves fresh items merged into a preexisting output slot")
    static void largeCauldronReprocessingPreservesFreshOutputs(ExtendedGameTestHelper helper) {
        UniversalPlasticEntity pot = createCauldronProduct(helper, new BlockPos(4, 2, 4), 2, 41, 8, MoldingProductTypes.LARGE_CAULDRON_ID);
        UniversalPlasticEntity anvil = createProduct(helper, new BlockPos(1, 6, 1), PlasticEntityOrientation.DEFAULT, MoldingProductTypes.ANVIL_ID);
        pot.insertRecipeOutput(new ItemStack(Items.DIAMOND));
        PlasticraftTestData.items(pot.getItemHandler()).insertItem(32, new ItemStack(Items.STICK), false);
        CauldronImpactRecipeProcessor.process(helper.getLevel(), anvil, pot);
        check(countItem(PlasticraftTestData.items(pot.getItemHandler()), Items.STICK) == 0,
            "large pot skipped inputs while reprocessing outputs");
        check(countItem(PlasticraftTestData.items(pot.getItemHandler()), Items.DIAMOND) == 1,
            "large pot reprocessed or overwrote a fresh merged output");
        check(countItem(PlasticraftTestData.items(pot.getItemHandler()), Items.EMERALD) == 1,
            "large pot did not reprocess exactly the preexisting output");
        helper.succeed();
    }

    @GameTest(timeoutTicks = 20)
    @EmptyTemplate(value = "9x8x9", floor = true)
    @TestHolder(description = "大型塑料锅允许用锹熄火、吸收液态经验和修补物品")
    static void largeCauldronExperienceAndExtinguishing(ExtendedGameTestHelper helper) {
        var level = helper.getLevel();
        var pot = createCauldronProduct(helper, new BlockPos(4, 2, 4), 2, 41, 32, MoldingProductTypes.LARGE_CAULDRON_ID);
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        var fluids = pot.getMoldedFluidHandler();
        var items = pot.getMoldedItemHandler();
        fluids.setFluids(List.of(new FluidStack(PlasticraftFluids.HIGH_HEAT_FUEL.get(), 1000)));
        items.setStackInSlot(33, new ItemStack(Items.TORCH));
        pot.anvilcraft$setIgnited(true);
        var shovel = new ItemStack(Items.IRON_SHOVEL);
        player.setItemInHand(InteractionHand.MAIN_HAND, shovel);
        Vec3 center = MoldedLargeCauldronInteraction.inputPosition(pot, -1);
        Vec3 local = MoldedLargeCauldronInteraction.localPoint(pot, center);
        check(clickLarge(pot, player, local, local.add(0, 3, 0)).consumesAction(), "未能用锹熄灭大锅");
        pot.plasticraft$tickBonded();
        check(!pot.anvilcraft$isIgnited() && shovel.getDamageValue() == 1 && fluids.getBottomFluid().getAmount() == 1000,
            "锹熄火后重燃、额外消耗燃料或锹耐久错误");
        var copied = PlasticMaterial.UNIVERSAL.createEntity(level, pot.position(), pot.getDisplayState(),
            pot.getCompletePickResult(), pot.getOrientation());
        copied.plasticraft$tickBonded();
        check(!copied.anvilcraft$isIgnited() && copied.getMoldedItemHandler().getStackInSlot(33).is(Items.TORCH),
            "复制手动熄灭的锅后重新消耗了锅里的火把");
        player.snapTo(center);
        check(level.addFreshEntity(player), "经验测试玩家未加入世界");
        fluids.setFluids(List.of(new FluidStack(ModFluids.EXP_FLUID.get(), 10000)));
        int xp = player.totalExperience;
        pot.plasticraft$tickBonded();
        check(player.totalExperience - xp == 9 * AnvilCraft.CONFIG.world.expFluidXpPerBlock
            && fluids.getBottomFluid().getAmount() == 1000, "玩家接触液态经验时获得的经验与剩余液量不符");
        player.discard();
        var tool = new ItemStack(Items.DIAMOND_PICKAXE);
        tool.setDamageValue(20);
        tool.enchant(level.registryAccess().lookupOrThrow(Registries.ENCHANTMENT).getOrThrow(Enchantments.MENDING), 1);
        items.setStackInSlot(32, tool);
        pot.plasticraft$tickBonded();
        check(items.getStackInSlot(32).getDamageValue() < 20 && fluids.getBottomFluid().getAmount() < 1000,
            "经验修补未按实际修复量扣除液态经验");
        int repair = AnvilCraft.CONFIG.equipment.fireReforgingRepairPerTick;
        var reforged = new ItemStack(Items.DIAMOND_PICKAXE);
        reforged.set(ModComponents.FIRE_REFORGING, Unit.INSTANCE);
        reforged.setDamageValue(2 * repair);
        items.setStackInSlot(32, reforged);
        reforged.setDamageValue(repair);
        items.setStackInSlot(33, reforged);
        fluids.setFluids(List.of(new FluidStack(Fluids.LAVA, 1000)));
        pot.plasticraft$tickBonded();
        check(items.getStackInSlot(32).getDamageValue() == repair && items.getStackInSlot(33).getDamageValue() == 0,
            "火炼工具合并时在同一刻被重复修补");
        helper.succeed();
    }

    @GameTest(timeoutTicks = 20)
    @EmptyTemplate(value = "13x9x13", floor = true)
    @TestHolder(description = "管网可向成型大锅的跨格侧壁注液，移开锅后原管口立即失效")
    static void largeCauldronPipeInput(ExtendedGameTestHelper helper) {
        var level = helper.getLevel();
        var pot = createCauldronProduct(helper, new BlockPos(6, 2, 6), 2, 41, 40, MoldingProductTypes.LARGE_CAULDRON_ID);
        var bounds = pot.getBoundingBox();
        var wall = BlockPos.containing(bounds.minX + 0.01, bounds.maxY - 0.1, bounds.getCenter().z);
        var pipe = wall.west();
        level.setBlockAndUpdate(pipe, ModBlocks.PIPE_STRAIGHT.getDefaultState().setValue(PipeBlock.AXIS, Direction.Axis.X));
        var network = FluidNetworkScanner.scan(level, pipe);
        var source = new FluidStacksResourceHandler(1, 2000);
        var water = new FluidStack(Fluids.WATER, 1000);
        FluidTransfer.EXECUTE.fill(source, water.copyWithAmount(2000));
        helper.assertTrue(network != null && wall.equals(network.pushExact(source, pipe.west(), pipe, pipe.getY() + 1, water))
            && FluidStack.matches(pot.getMoldedFluidHandler().getBottomFluid(), water), "管道未能向实体大锅的跨格侧壁注水");
        pot.setPos(pot.position().add(2, 0, 0));
        helper.assertTrue(network.pushExact(source, pipe.west(), pipe, pipe.getY() + 1, water) == null
            && source.getAmountAsInt(0) == 1000, "移开的实体大锅仍从原管口收水");
        helper.succeed();
    }

    @GameTest(timeoutTicks = 20)
    @EmptyTemplate(value = "11x12x11", floor = true)
    @TestHolder(description = "先铺竖管再放上下两口塑料大锅，管网自动从上锅底部向下锅开口输水")
    static void largeCauldronJoinsExistingPipe(ExtendedGameTestHelper helper) {
        var lower = new BlockPos(5, 2, 5);
        helper.setBlock(lower.above(3), ModBlocks.PIPE_STRAIGHT.getDefaultState().setValue(PipeBlock.AXIS, Direction.Axis.Y));
        var top = createCauldronProduct(helper, lower.above(4), 2, 41, 40, MoldingProductTypes.LARGE_CAULDRON_ID);
        var bottom = createCauldronProduct(helper, lower, 2, 41, 40, MoldingProductTypes.LARGE_CAULDRON_ID);
        top.getMoldedFluidHandler().fill(new FluidStack(Fluids.WATER, 1000), FluidTransfer.EXECUTE);
        helper.succeedWhen(() -> {
            var received = bottom.plasticraft$bottomFluid();
            helper.assertTrue(received.is(Fluids.WATER) && received.getAmount() + top.plasticraft$bottomFluid().getAmount() == 1000,
                "预先铺设的竖管未连接两口大锅，或传输前后水量不守恒");
        });
    }

    @GameTest(timeoutTicks = 20)
    @EmptyTemplate(value = "11x9x11", floor = true)
    @TestHolder(description = "粘合大锅仅内壁可攀爬，物品与流体接口按实际接触格定位并随拆除失效")
    static void bondedLargeCauldronExposesWallCells(ExtendedGameTestHelper helper) {
        var level = helper.getLevel();
        BlockPos cell = new BlockPos(5, 2, 5);
        BlockPos anchor = helper.absolutePos(cell);
        var source = createCauldronProduct(helper, cell, 2, 41, 40, MoldingProductTypes.LARGE_CAULDRON_ID);
        var bounds = source.getBoundingBox();
        helper.setBlock(cell, source.getDisplayState().setValue(AbstractPlasticEntityBlock.BONDED, true));
        var bonded = (BondedEntityBlockEntity) level.getBlockEntity(anchor);
        helper.assertTrue(bonded != null
            && bonded.initialize(source, source.getDisplayState(), Direction.UP, PlasticEntityOrientation.DEFAULT, true),
            "大锅无法粘合到地面");
        source.discard();
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        player.snapTo(bounds.minX - player.getBbWidth() / 2, bounds.minY + 0.4, bounds.getCenter().z);
        check(level.addFreshEntity(player), "粘合大锅测试玩家未加入世界");
        check(!player.onClimbable(), "粘合大锅的跨格外壁允许攀爬");
        player.snapTo(bounds.minX + 1d / 16 + player.getBbWidth() / 2, player.getY(), player.getZ());
        check(player.onClimbable(), "粘合大锅的跨格内壁无法攀爬");
        var wall = BlockPos.containing(bounds.minX + 0.01, bounds.maxY - 0.1, bounds.getCenter().z);
        var lower = new BlockPos(wall.getX(), anchor.getY(), wall.getZ());
        var side = PlasticraftTestData.items(level.getCapability(Capabilities.Item.BLOCK, wall, Direction.WEST));
        var bottom = PlasticraftTestData.items(level.getCapability(Capabilities.Item.BLOCK, lower, Direction.WEST));
        var fluid = PlasticraftTestData.fluids(level.getCapability(Capabilities.Fluid.BLOCK, wall, Direction.WEST));
        helper.assertTrue(side != null && bottom != null && fluid != null, "跨格外壁未暴露自动化接口");
        helper.assertTrue(side.insertItem(0, new ItemStack(Items.DIAMOND, 2), false).isEmpty()
            && side.extractItem(0, 1, false).is(Items.DIAMOND), "外壁上部没有选中对应原料槽");
        var stored = (UniversalPlasticEntity) bonded.getOrCreateRenderEntity();
        helper.assertTrue(stored.getMoldedItemHandler().getStackInSlot(32).getCount() == 1, "西侧中间的外壁物品传输选错原料区");
        var supply = createCauldronProduct(helper, cell.west(2).above(2), 17, 12, 12, MoldingProductTypes.CAULDRON_ID);
        supply.setPos(supply.plasticraft$placementPosition(wall.west(), PlasticEntityOrientation.DEFAULT));
        player.setItemInHand(InteractionHand.MAIN_HAND, ModItems.ANVIL_HAMMER.asStack());
        helper.assertTrue(supply.plasticraft$useAnvilHammer(player, InteractionHand.MAIN_HAND, Direction.EAST).consumesAction()
            && supply.getOutletDirection() == Direction.EAST, "相邻锅未开启出料口");
        helper.assertTrue(supply.insertRecipeOutput(new ItemStack(Items.DIAMOND, 2)).isEmpty(), "相邻锅拒绝了要输出的物品");
        helper.assertTrue(stored.getMoldedItemHandler().getStackInSlot(32).getCount() == 3,
            "相邻锅未按出料口方向向跨格侧壁输送原料，接收格 " + wall + "，来源 " + supply.getBoundingBox()
                + "，来源剩余 " + supply.getMoldedItemHandler().getStackInSlot(0) + "，收到 " + stored.getSyncedItems());
        stored.insertRecipeOutput(new ItemStack(Items.GOLD_INGOT));
        helper.assertTrue(bottom.extractItem(0, 1, false).is(Items.GOLD_INGOT), "下部侧壁没有输出产物");
        helper.assertTrue(fluid.fill(new FluidStack(Fluids.WATER, 1000), FluidTransfer.EXECUTE) == 1000
            && stored.getMoldedFluidHandler().getBottomFluid().is(Fluids.WATER), "外壁流体未进入同一口锅");
        helper.assertTrue(level.getCapability(Capabilities.Item.BLOCK, wall.west(), Direction.WEST) == null,
            "隔着空气仍能访问大锅");
        level.removeBlock(anchor, false);
        helper.assertTrue(level.getCapability(Capabilities.Item.BLOCK, wall, Direction.WEST) == null, "移除锚点后外壁仍暴露接口");
        helper.succeed();
    }

    @GameTest(timeoutTicks = 20)
    @EmptyTemplate(value = "9x8x9", floor = true)
    @TestHolder(description = "玩家能沿一像素厚的内壁连续爬出大锅，只有从外侧才能推动锅")
    static void largeCauldronInnerWallClimbing(ExtendedGameTestHelper helper) {
        // 西壁高于其余三壁，越过最低锅沿后仍要能沿西壁向上爬。
        var pot = createCauldronProduct(
            helper, new BlockPos(4, 2, 4), 2, 41, 12, 40, MoldingProductTypes.LARGE_CAULDRON_ID, false, PlasticMaterial.UNIVERSAL
        );
        var player = helper.makeTickingMockServerPlayerInLevel(GameType.SURVIVAL);
        AABB bounds = pot.getBoundingBox();
        Vec3 start = pot.position();
        Vec3 floor = MoldedLargeCauldronInteraction.inputPosition(pot, -1);
        double innerX = bounds.minX + 1d / 16 + player.getBbWidth() / 2;
        player.snapTo(innerX + 0.05, floor.y, floor.z);
        player.setOnGround(true);
        for (int step = 0; step < 24 && player.getY() < bounds.maxY; step++) {
            double previousY = player.getY();
            player.setDeltaMovement(-0.1, player.getDeltaMovement().y, 0);
            player.travel(Vec3.ZERO);
            Vec3 velocity = player.getDeltaMovement();
            pot.push(player);
            check(player.getDeltaMovement().equals(velocity), "大锅把玩家推离内壁，第 " + step + " 步");
            check(step == 0 || player.getY() > previousY, "玩家在内壁攀爬中途停滞，第 " + step + " 步");
            check(pot.position().equals(start) && pot.getDeltaMovement().horizontalDistanceSqr() == 0,
                "攀爬内壁时推动了大锅，第 " + step + " 步");
        }
        check(player.getY() >= bounds.maxY && !player.onClimbable(), "玩家未能越过锅沿并脱离攀爬");

        player.snapTo(bounds.minX - player.getBbWidth() / 2, bounds.minY, floor.z);
        player.setDeltaMovement(Vec3.ZERO);
        player.setOnGround(true);
        player.move(MoverType.SELF, new Vec3(0.15, 0, 0));
        check(pot.getX() > start.x && !player.onClimbable(), "玩家从外侧未能正常推锅");
        helper.succeed();
    }

    @GameTest(timeoutTicks = 20)
    @EmptyTemplate(value = "9x8x9", floor = true)
    @TestHolder(description = "大锅吸收锅口的流体源，用水灭火，外壁和锅中央不能攀爬")
    static void largeCauldronEnvironmentalBehavior(ExtendedGameTestHelper helper) {
        UniversalPlasticEntity pot = createCauldronProduct(helper, new BlockPos(4, 2, 4), 2, 41, 32, MoldingProductTypes.LARGE_CAULDRON_ID);
        AABB bounds = pot.getBoundingBox();
        BlockPos source = BlockPos.containing(bounds.getCenter().x, bounds.maxY, bounds.getCenter().z);
        helper.getLevel().setBlock(source, PlasticraftBlocks.UNIVERSAL_PLASTIC_MELT.get().defaultBlockState(), Block.UPDATE_ALL);
        var melt = (UniversalPlasticMeltBlockEntity) helper.getLevel().getBlockEntity(source);
        check(melt != null, "锅口未生成熔体源");
        melt.setColor(DyeColor.RED);
        pot.getMoldedFluidHandler().setFluids(List.of(dyedMelt(PlasticMaterial.UNIVERSAL, DyeColor.WHITE, 64000)));
        pot.plasticraft$tickBonded();
        check(helper.getLevel().getFluidState(source).isEmpty() && FluidStack.matches(
            pot.getMoldedFluidHandler().getFluidInTank(1), dyedMelt(PlasticMaterial.UNIVERSAL, DyeColor.RED, 1000)
        ), "大锅吸收有色熔体源时丢色，或被满载的白色层阻挡");
        pot.getMoldedFluidHandler().discardFluids();
        helper.getLevel().setBlock(source, Blocks.WATER.defaultBlockState(), Block.UPDATE_ALL);
        pot.plasticraft$tickBonded();
        check(helper.getLevel().getFluidState(source).isEmpty() && pot.getMoldedFluidHandler().getBottomFluid().getAmount() == 1000, "large pot failed to absorb its opening water source");
        pot.getMoldedFluidHandler().fill(new FluidStack(Fluids.WATER, 63_000), FluidTransfer.EXECUTE);
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        Vec3 floor = MoldedLargeCauldronInteraction.inputPosition(pot, -1);
        player.snapTo(floor);
        helper.getLevel().addFreshEntity(player);
        player.igniteForSeconds(8);
        pot.plasticraft$tickBonded();
        check(!player.isOnFire() && pot.getMoldedFluidHandler().getBottomFluid().getAmount() == 63_750, "large-pot water did not extinguish the player for 250 mB");
        player.snapTo(bounds.minX - player.getBbWidth() / 2.0, floor.y + 0.05, bounds.getCenter().z);
        check(!player.onClimbable(), "一像素厚的大锅外壁允许攀爬");
        player.snapTo(floor.add(0, 0.3, 0));
        check(!player.onClimbable(), "large plastic pot allowed climbing in midair away from walls");
        Player other = helper.makeMockPlayer(GameType.SURVIVAL);
        other.snapTo(floor.add(0.5, 0, 0));
        player.snapTo(floor.add(-0.5, 0, 0));
        check(helper.getLevel().addFreshEntity(other), "未能添加第二位玩家");
        player.igniteForSeconds(8);
        other.igniteForSeconds(8);
        pot.getMoldedFluidHandler().setFluids(List.of(new FluidStack(Fluids.WATER, 250)));
        pot.plasticraft$tickBonded();
        check(player.isOnFire() != other.isOnFire() && pot.getMoldedFluidHandler().getBottomFluid().isEmpty(),
            "同一刻内重复使用已经耗尽的水灭火");
        other.discard();
        player.discard();
        helper.succeed();
    }

    @GameTest(timeoutTicks = 20)
    @EmptyTemplate(value = "13x8x7", floor = true)
    @TestHolder(description = "Molded cauldrons use processing blocks below their complete physical bottom for Anvil Hammer recipes")
    static void moldedCauldronRecipesUseBottomWorkBlock(ExtendedGameTestHelper helper) {
        BlockPos shortWork = new BlockPos(3, 2, 3);
        BlockPos tallWork = new BlockPos(9, 2, 3);
        BlockState litCampfire = Blocks.CAMPFIRE.defaultBlockState().setValue(CampfireBlock.LIT, true);
        helper.setBlock(shortWork, litCampfire);
        helper.setBlock(shortWork.east(), Blocks.STONE);
        helper.setBlock(tallWork, litCampfire);

        UniversalPlasticEntity shortPot = createCauldronProduct(
            helper,
            shortWork,
            17,
            12,
            8,
            MoldingProductTypes.CAULDRON_ID
        );
        UniversalPlasticEntity tallPot = createCauldronProduct(
            helper,
            tallWork,
            17,
            12,
            32,
            MoldingProductTypes.CAULDRON_ID
        );
        placeCauldronBottomOnWorkBlock(shortPot, helper.absolutePos(shortWork));
        placeCauldronBottomOnWorkBlock(tallPot, helper.absolutePos(tallWork));
        AABB shortBounds = shortPot.plasticraft$getCollisionBox().bounds();
        double centerX = helper.absolutePos(shortWork).getX() + 1.25D;
        shortPot.setPos(shortPot.position().add(centerX - shortBounds.getCenter().x, 0.0D, 0.0D));
        shortPot.setStartPos(shortPot.blockPosition());
        shortBounds = shortPot.plasticraft$getCollisionBox().bounds();
        check(
            BlockPos.containing(shortBounds.getCenter()).equals(helper.absolutePos(shortWork.east())),
            "9 px molded cauldron center did not move above the non-processing block"
        );
        check(
            shortBounds.minX < helper.absolutePos(shortWork).getX() + 1.0D
                && shortBounds.maxX > helper.absolutePos(shortWork).getX() + 1.0D,
            "9 px molded cauldron no longer covered the campfire at its bottom edge"
        );
        check(
            PlasticCauldronWorkBlockFinder.findWorkBlockPositions(shortPot).contains(helper.absolutePos(shortWork)),
            "9 px molded cauldron did not expose the edge campfire as a work-block candidate"
        );

        Player shortPlayer = helper.makeMockPlayer(GameType.SURVIVAL);
        Player tallPlayer = helper.makeMockPlayer(GameType.SURVIVAL);
        processCampfireResinRecipe(
            shortPlayer,
            shortPot,
            helper.absolutePos(shortWork),
            "9 px cauldron with an edge campfire",
            false
        );
        processCampfireResinRecipe(
            tallPlayer,
            tallPot,
            helper.absolutePos(tallWork),
            "tall cauldron",
            true
        );
        shortPlayer.discard();
        tallPlayer.discard();
        helper.succeed();
    }

    @GameTest(timeoutTicks = 20)
    @EmptyTemplate(value = "9x7x9", floor = true)
    @TestHolder(description = "An Anvil Hammer impact processes only the struck molded cauldron when multiple share a campfire cell")
    static void moldedCauldronHammerProcessesOnlyStruckEntity(ExtendedGameTestHelper helper) {
        BlockPos impactCell = new BlockPos(4, 2, 4);
        BlockPos workBlock = impactCell.below();
        helper.setBlock(
            workBlock,
            Blocks.CAMPFIRE.defaultBlockState().setValue(CampfireBlock.LIT, true)
        );
        for (int x = impactCell.getX() - 1; x <= impactCell.getX() + 1; x++) {
            for (int z = impactCell.getZ() - 1; z <= impactCell.getZ() + 1; z++) {
                if (x != impactCell.getX() || z != impactCell.getZ()) {
                    helper.setBlock(new BlockPos(x, workBlock.getY(), z), Blocks.AIR);
                }
            }
        }
        List<UniversalPlasticEntity> pots = List.of(
            createCauldronProduct(helper, impactCell, 17, 12, 12, MoldingProductTypes.CAULDRON_ID),
            createCauldronProduct(helper, impactCell, 17, 12, 12, MoldingProductTypes.CAULDRON_ID),
            createCauldronProduct(helper, impactCell, 17, 12, 12, MoldingProductTypes.CAULDRON_ID),
            createCauldronProduct(helper, impactCell, 17, 12, 12, MoldingProductTypes.CAULDRON_ID)
        );
        List<Vec3> offsets = List.of(
            new Vec3(-0.51D, 0.0D, -0.51D),
            new Vec3(0.51D, 0.0D, -0.51D),
            new Vec3(-0.51D, 0.0D, 0.51D),
            new Vec3(0.51D, 0.0D, 0.51D)
        );
        AABB impactBounds = new AABB(helper.absolutePos(impactCell));
        for (int index = 0; index < pots.size(); index++) {
            UniversalPlasticEntity pot = pots.get(index);
            placeCauldronBottomOnWorkBlock(pot, helper.absolutePos(workBlock));
            pot.setPos(pot.position().add(offsets.get(index)));
            pot.setStartPos(pot.blockPosition());
            check(pot.getBoundingBox().intersects(impactBounds),
                "molded cauldron " + index + " did not enter the shared anvil landing cell");
            int firstInput = pot.plasticraft$cauldronLayout().outputSlots();
            check(PlasticraftTestData.items(pot.getItemHandler()).insertItem(firstInput, new ItemStack(ModItems.RESIN.get(), 64), false).isEmpty(),
                "molded cauldron " + index + " rejected resin input");
        }

        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        player.setItemInHand(InteractionHand.MAIN_HAND, ModItems.ANVIL_HAMMER.asStack());
        UniversalPlasticEntity struck = pots.getFirst();
        player.attack(struck);

        for (int index = 0; index < pots.size(); index++) {
            UniversalPlasticEntity pot = pots.get(index);
            if (pot == struck) {
                check(countItem(PlasticraftTestData.items(pot.getItemHandler()), ModItems.RESIN.get()) == 0,
                    "struck molded cauldron retained resin after the hammer impact");
                check(countItem(PlasticraftTestData.items(pot.getItemHandler()), ModItems.HARDENED_RESIN.get()) == 64,
                    "struck molded cauldron did not turn its full resin stack into hardened resin");
            } else {
                check(countItem(PlasticraftTestData.items(pot.getItemHandler()), ModItems.RESIN.get()) == 64,
                    "unstruck molded cauldron " + index + " was processed by the hammer impact");
                check(countItem(PlasticraftTestData.items(pot.getItemHandler()), ModItems.HARDENED_RESIN.get()) == 0,
                    "unstruck molded cauldron " + index + " produced hardened resin");
            }
            pot.discard();
        }
        player.discard();
        helper.succeed();
    }

    @GameTest(timeoutTicks = 30)
    @EmptyTemplate(value = "11x6x7", floor = true)
    @TestHolder(description = "Molded cauldrons accept held items and fluids, survive hammer impacts, and return only items on pickup")
    static void moldedCauldronPlayerInteractionAndHammerRecovery(ExtendedGameTestHelper helper) {
        UniversalPlasticEntity recipePot = createCauldronProduct(
            helper,
            new BlockPos(3, 2, 3),
            17,
            12,
            12,
            MoldingProductTypes.CAULDRON_ID
        );
        Player recipePlayer = helper.makeMockPlayer(GameType.SURVIVAL);
        recipePlayer.snapTo(recipePot.position().add(0.0D, 0.0D, -2.0D));
        recipePlayer.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.STICK));
        check(recipePot.interact(recipePlayer, InteractionHand.MAIN_HAND).consumesAction(),
            "right-clicking the molded cauldron did not insert the held item");
        check(recipePlayer.getMainHandItem().isEmpty(), "molded cauldron insertion did not consume the held stick");
        check(countItem(PlasticraftTestData.items(recipePot.getItemHandler()), Items.STICK) == 1,
            "molded cauldron did not retain the inserted stick");

        ItemStack recipeHammer = ModItems.ANVIL_HAMMER.asStack();
        recipePlayer.setItemInHand(InteractionHand.MAIN_HAND, recipeHammer);
        recipePlayer.attack(recipePot);
        check(recipePot.isAlive(), "anvil hammer attack destroyed the molded cauldron");
        check(countItem(PlasticraftTestData.items(recipePot.getItemHandler()), Items.STICK) == 0,
            "anvil hammer attack did not consume the molded cauldron recipe input");
        check(countItem(PlasticraftTestData.items(recipePot.getItemHandler()), Items.DIAMOND) == 1,
            "anvil hammer attack did not return the recipe output to the molded cauldron");
        check(recipeHammer.getDamageValue() == 1, "molded cauldron impact consumed the wrong hammer durability");

        recipePlayer.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
        check(recipePot.interact(recipePlayer, InteractionHand.MAIN_HAND).consumesAction(),
            "empty-hand interaction did not retrieve the molded cauldron output");
        check(countInventoryItem(recipePlayer, Items.DIAMOND) == 1,
            "empty-hand interaction did not return the molded cauldron output to the player");
        recipePot.discard();
        recipePlayer.discard();

        UniversalPlasticEntity recoveryPot = createCauldronProduct(
            helper,
            new BlockPos(7, 2, 3),
            17,
            12,
            12,
            MoldingProductTypes.CAULDRON_ID
        );
        BlockPos recoveryCell = CauldronImpactRecipeProcessor.recipePotCell(recoveryPot);
        Player recoveryPlayer = helper.makeMockPlayer(GameType.SURVIVAL);
        recoveryPlayer.snapTo(recoveryPot.position().add(0.0D, 0.0D, -2.0D));
        recoveryPlayer.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.WATER_BUCKET));
        check(recoveryPot.interact(recoveryPlayer, InteractionHand.MAIN_HAND).consumesAction(),
            "water bucket did not interact with the molded cauldron");
        check(PlasticraftTestData.fluids(recoveryPot.getFluidHandler()).getFluidInTank(0).is(Fluids.WATER)
                && PlasticraftTestData.fluids(recoveryPot.getFluidHandler()).getFluidInTank(0).getAmount() == 1000,
            "molded cauldron did not retain one bucket of water");

        recoveryPlayer.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.IRON_INGOT, 64));
        check(recoveryPot.interact(recoveryPlayer, InteractionHand.MAIN_HAND).consumesAction(),
            "right-clicking the filled molded cauldron did not insert iron ingots");
        check(recoveryPlayer.getMainHandItem().isEmpty(), "molded cauldron did not consume the inserted iron stack");
        check(countItem(PlasticraftTestData.items(recoveryPot.getItemHandler()), Items.IRON_INGOT) == 64,
            "molded cauldron did not retain the inserted iron stack");

        ItemStack recoveryHammer = ModItems.ANVIL_HAMMER.asStack();
        recoveryPlayer.setItemInHand(InteractionHand.MAIN_HAND, recoveryHammer);
        recoveryPlayer.attack(recoveryPot);
        check(recoveryPot.isAlive(), "hammering a filled molded cauldron destroyed it");
        check(countItem(PlasticraftTestData.items(recoveryPot.getItemHandler()), Items.IRON_INGOT) == 64,
            "a non-matching hammer impact removed molded cauldron items");
        check(PlasticraftTestData.fluids(recoveryPot.getFluidHandler()).getFluidInTank(0).is(Fluids.WATER)
                && PlasticraftTestData.fluids(recoveryPot.getFluidHandler()).getFluidInTank(0).getAmount() == 1000,
            "a non-matching hammer impact removed molded cauldron fluid");

        recoveryPlayer.setShiftKeyDown(true);
        check(recoveryPot.interact(recoveryPlayer, InteractionHand.MAIN_HAND).consumesAction(),
            "sneak-using an anvil hammer did not recover the molded cauldron");
        check(!recoveryPot.isAlive(), "recovered molded cauldron remained in the level");
        check(countInventoryItem(recoveryPlayer, Items.IRON_INGOT) == 64,
            "hammer recovery did not return every molded cauldron item");
        check(helper.getLevel().getFluidState(recoveryCell).isEmpty(),
            "hammer recovery placed the discarded cauldron water into the world");

        ItemStack recovered = findMoldedProduct(recoveryPlayer, MoldingProductTypes.CAULDRON_ID);
        MoldedPlasticData recoveredData = MoldedPlasticData.get(recovered).orElseThrow(() ->
            new PlasticraftTestFailure("hammer recovery did not return a molded cauldron item")
        );
        check(recoveredData.storageId().isEmpty(), "empty recovered cauldron retained an external storage id");
        check(recoveredData.contents().items().isEmpty() && recoveredData.contents().fluids().isEmpty(),
            "recovered cauldron item retained items or fluid");
        recoveryPlayer.discard();
        helper.succeed();
    }

    @GameTest(timeoutTicks = 20)
    @EmptyTemplate(value = "11x7x9", floor = true)
    @TestHolder(description = "跨格大型锅从外壁向相邻箱子出料，不会将产物送回自身")
    static void largeCauldronOutletReachesBeyondWall(ExtendedGameTestHelper helper) {
        var pot = createCauldronProduct(helper, new BlockPos(4, 2, 4), 2, 41, 8, MoldingProductTypes.LARGE_CAULDRON_ID);
        var pos = BlockPos.containing(pot.getBoundingBox().getCenter()).east(2);
        helper.getLevel().setBlockAndUpdate(pos, Blocks.CHEST.defaultBlockState());
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        player.snapTo(pot.position().add(0, 0, -2));
        player.setItemInHand(InteractionHand.MAIN_HAND, ModItems.ANVIL_HAMMER.asStack());
        check(pot.plasticraft$useAnvilHammer(player, InteractionHand.MAIN_HAND, Direction.EAST).consumesAction()
            && pot.getOutletDirection() == Direction.EAST, "无法开启东出口");
        check(pot.insertRecipeOutput(new ItemStack(Items.DIAMOND, 3)).isEmpty(), "大型锅无法接收产物");
        check(helper.getLevel().getBlockEntity(pos) instanceof Container chest && countContainerItem(chest, Items.DIAMOND) == 3,
            "外壁旁的箱子未收到大型锅的全部产物");
        helper.succeed();
    }

    @GameTest(timeoutTicks = 20)
    @EmptyTemplate(value = "9x6x7", floor = true)
    @TestHolder(description = "Molded cauldron outlets, ignition, fluid contents and orientation survive entity persistence")
    static void moldedCauldronOutletAndPersistence(ExtendedGameTestHelper helper) {
        UniversalPlasticEntity pot = createCauldronProduct(
            helper,
            new BlockPos(4, 2, 3),
            17,
            12,
            12,
            MoldingProductTypes.CAULDRON_ID
        );
        helper.setBlock(new BlockPos(5, 2, 3), Blocks.CHEST);
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        player.snapTo(pot.position().add(0.0D, 0.0D, -2.0D));
        player.setItemInHand(InteractionHand.MAIN_HAND, ModItems.ANVIL_HAMMER.asStack());
        check(pot.plasticraft$useAnvilHammer(player, InteractionHand.MAIN_HAND, Direction.EAST).consumesAction(),
            "anvil hammer did not open a molded cauldron outlet");
        check(pot.getOutletDirection() == Direction.EAST, "molded cauldron outlet opened on the wrong side");
        check(pot.insertRecipeOutput(new ItemStack(Items.DIAMOND, 3)).isEmpty(),
            "molded cauldron rejected recipe output with an open outlet");
        check(helper.getLevel().getBlockEntity(helper.absolutePos(new BlockPos(5, 2, 3))) instanceof Container chest
                && countContainerItem(chest, Items.DIAMOND) == 3,
            "molded cauldron outlet did not transfer output into the adjacent chest");

        check(PlasticraftTestData.fluids(pot.getFluidHandler()).fill(
            new FluidStack(PlasticraftFluids.HIGH_HEAT_FUEL.get(), 1000),
            FluidTransfer.EXECUTE
        ) == 1000, "molded cauldron rejected high-heat fuel");
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.FLINT_AND_STEEL));
        check(pot.interact(player, InteractionHand.MAIN_HAND).consumesAction(),
            "flint and steel did not interact with the molded cauldron");
        check(pot.anvilcraft$isIgnited(), "flint and steel did not ignite the molded cauldron");

        CompoundTag saved = PlasticraftTestData.save(pot);
        pot.discard();
        UniversalPlasticEntity loaded = new UniversalPlasticEntity(
            PlasticraftEntities.UNIVERSAL_PLASTIC.get(),
            helper.getLevel()
        );
        PlasticraftTestData.read(loaded.registryAccess(), saved, loaded::load);
        check(loaded.isMoldedCauldron(), "persisted molded cauldron lost its product type");
        check(loaded.getOutletDirection() == Direction.EAST, "molded cauldron outlet did not survive persistence");
        check(loaded.anvilcraft$isIgnited(), "molded cauldron ignition did not survive persistence");
        check(loaded.plasticraft$bottomFluid().is(PlasticraftFluids.HIGH_HEAT_FUEL.get())
                && loaded.plasticraft$bottomFluid().getAmount() == 1000,
            "molded cauldron fluid did not survive persistence");
        loaded.getMoldedFluidHandler().discardFluids();
        player.discard();
        helper.succeed();
    }

    @GameTest(timeoutTicks = 20)
    @EmptyTemplate(value = "7x6x7", floor = true)
    @TestHolder(description = "A bonded molded cauldron accepts held items and processes them through an anvil-hammer block impact")
    static void bondedMoldedCauldronProcessesHammerImpact(ExtendedGameTestHelper helper) {
        BlockPos relativePos = new BlockPos(3, 2, 3);
        BlockPos pos = helper.absolutePos(relativePos);
        UniversalPlasticEntity source = createCauldronProduct(
            helper,
            relativePos,
            17,
            12,
            12,
            MoldingProductTypes.CAULDRON_ID
        );
        BlockState fixedState = source.getDisplayState().setValue(AbstractPlasticEntityBlock.BONDED, true);
        helper.setBlock(relativePos, fixedState);
        check(helper.getLevel().getBlockEntity(pos) instanceof BondedEntityBlockEntity,
            "bonded molded cauldron block entity was not created");
        BondedEntityBlockEntity bonded = (BondedEntityBlockEntity) helper.getLevel().getBlockEntity(pos);
        check(bonded.initialize(
            source,
            source.getDisplayState(),
            Direction.UP,
            PlasticEntityOrientation.DEFAULT,
            true
        ), "bonded molded cauldron could not capture its entity");
        source.discard();

        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        player.snapTo(Vec3.atCenterOf(pos).add(0d, 0d, -2d));
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.STICK));
        BlockHitResult hit = new BlockHitResult(Vec3.atCenterOf(pos), Direction.UP, pos, false);
        check(bonded.interact(player, InteractionHand.MAIN_HAND, hit).consumesAction(),
            "bonded molded cauldron did not accept the held stick");
        PlasticraftTestData.ItemsView items = PlasticraftTestData.items(bonded.getItemHandler());
        check(items != null && countItem(items, Items.STICK) == 1,
            "bonded molded cauldron did not retain the inserted stick");

        player.setItemInHand(InteractionHand.MAIN_HAND, ModItems.ANVIL_HAMMER.asStack());
        check(AnvilHammerItem.dropAnvil(player, helper.getLevel(), pos),
            "anvil hammer did not publish a block impact for the bonded molded cauldron");
        items = PlasticraftTestData.items(bonded.getItemHandler());
        check(items != null && countItem(items, Items.STICK) == 0,
            "bonded molded cauldron did not consume its recipe input");
        check(items != null && countItem(items, Items.DIAMOND) == 1,
            "bonded molded cauldron did not retain its recipe output");
        check(helper.getBlockState(relativePos).is(PlasticraftBlocks.UNIVERSAL_PLASTIC.get())
                && helper.getBlockState(relativePos).getValue(AbstractPlasticEntityBlock.BONDED),
            "anvil-hammer processing removed the bonded molded cauldron block");

        clearItems(items);
        player.discard();
        helper.succeed();
    }

    @GameTest(timeoutTicks = 45)
    @EmptyTemplate(value = "8x9x8", floor = true)
    @TestHolder(description = "原版铁砧落到同格四口矮锅时，各锅只用自己的原料在共用篝火上加工")
    static void fallingAnvilProcessesFourShortCauldrons(ExtendedGameTestHelper helper) {
        BlockPos cell = new BlockPos(4, 2, 4);
        helper.setBlock(cell.below(), Blocks.CAMPFIRE.defaultBlockState().setValue(CampfireBlock.LIT, true));
        Vec3 center = Vec3.atBottomCenterOf(helper.absolutePos(cell));
        List<UniversalPlasticEntity> pots = new ArrayList<>();
        for (int i = 0; i < 4; i++) {
            UniversalPlasticEntity pot = createCauldronProduct(helper, cell, 20, 5, 6, MoldingProductTypes.CAULDRON_ID, true, true);
            AABB box = pot.plasticraft$getCollisionBox().bounds();
            Vec3 target = center.add(i % 2 == 0 ? -0.25 : 0.25, 0, i < 2 ? -0.25 : 0.25);
            pot.setPos(pot.position().add(target.x - box.getCenter().x, target.y - box.minY, target.z - box.getCenter().z));
            int slot = pot.plasticraft$cauldronLayout().outputSlots();
            check(PlasticraftTestData.items(pot.getItemHandler()).insertItem(slot,
                new ItemStack(ModItems.RESIN.get(), i + 1), false).isEmpty(), "矮锅无法装入树脂");
            pots.add(pot);
        }
        BlockPos start = cell.above(4);
        helper.setBlock(start, Blocks.ANVIL);
        FallingBlockEntity.fall(helper.getLevel(), helper.absolutePos(start), Blocks.ANVIL.defaultBlockState());
        helper.runAfterDelay(30, () -> {
            for (int i = 0; i < pots.size(); i++) {
                PlasticraftTestData.ItemsView inventory = PlasticraftTestData.items(pots.get(i).getItemHandler());
                int hardened = countItem(inventory, ModItems.HARDENED_RESIN.get());
                int resin = countItem(inventory, ModItems.RESIN.get());
                check(hardened == i + 1 && resin == 0,
                    "同格矮锅 " + i + " 的硬化树脂数量错误: hardened=" + hardened + " resin=" + resin);
            }
            helper.succeed();
        });
    }

    @GameTest(timeoutTicks = 45)
    @EmptyTemplate(value = "11x9x11", floor = true)
    @TestHolder(description = "成型巨砧跨四口成型大锅下落时，各锅独立提交物品和流体产出")
    static void moldedGiantAnvilProcessesFourLargeCauldrons(ExtendedGameTestHelper helper) {
        BlockPos corner = new BlockPos(5, 2, 5);
        Vec3 center = Vec3.atBottomCenterOf(helper.absolutePos(corner));
        List<UniversalPlasticEntity> pots = new ArrayList<>();
        for (int i = 0; i < 4; i++) {
            UniversalPlasticEntity pot = createCauldronProduct(helper, corner, 2, 41, 8, MoldingProductTypes.LARGE_CAULDRON_ID);
            AABB box = pot.plasticraft$getCollisionBox().bounds();
            Vec3 target = center.add(i % 2 == 0 ? -1.5 : 1.5, 0, i < 2 ? -1.5 : 1.5);
            pot.setPos(pot.position().add(target.x - box.getCenter().x, target.y - box.minY, target.z - box.getCenter().z));
            pot.getMoldedFluidHandler().fill(new FluidStack(Fluids.WATER, 1000), FluidTransfer.EXECUTE);
            int slot = pot.plasticraft$cauldronLayout().outputSlots();
            check(PlasticraftTestData.items(pot.getItemHandler()).insertItem(slot,
                new ItemStack(Items.PRISMARINE_SHARD), false).isEmpty(), "大锅无法装入海晶碎片");
            pots.add(pot);
        }
        UniversalPlasticEntity anvil = createGiantProduct(helper, corner.above(4));
        AABB bounds = anvil.plasticraft$getCollisionBox().bounds();
        anvil.setPos(anvil.position().add(center.x - bounds.getCenter().x, 0, center.z - bounds.getCenter().z));
        helper.runAfterDelay(30, () -> {
            for (UniversalPlasticEntity pot : pots) {
                PlasticraftTestData.ItemsView inventory = PlasticraftTestData.items(pot.getItemHandler());
                check(countItem(inventory, Items.NETHER_STAR) == 1 && countItem(inventory, Items.PRISMARINE_SHARD) == 0,
                    "大锅 " + pot.position() + " 的下界之星数量错误");
                check(pot.getMoldedFluidHandler().drain(new FluidStack(ModFluids.OIL.get(), 2000),
                    FluidTransfer.SIMULATE).getAmount() == 1000, "大锅 " + pot.position() + " 的油量错误");
            }
            helper.succeed();
        });
    }

    /** 完整底面加四壁、仅顶面开放；`interiorSize` 同时决定开口面积，因此也决定是否升级为大型锅。 */
    static UniversalPlasticEntity createCauldronProduct(
        ExtendedGameTestHelper helper,
        BlockPos occupiedPos,
        int min,
        int interiorSize,
        int wallHeight,
        Identifier expectedType
    ) {
        return createCauldronProduct(helper, occupiedPos, min, interiorSize, wallHeight, expectedType, false, false);
    }

    static UniversalPlasticEntity createCauldronProduct(
        ExtendedGameTestHelper helper, BlockPos occupiedPos, int min, int interiorSize, int wallHeight,
        Identifier expectedType, boolean typeOverride, boolean heatResistant
    ) {
        return createCauldronProduct(helper, occupiedPos, min, interiorSize, wallHeight, expectedType, typeOverride,
            heatResistant ? PlasticMaterial.HEAT_RESISTANT : PlasticMaterial.UNIVERSAL);
    }

    private static UniversalPlasticEntity createCauldronProduct(
        ExtendedGameTestHelper helper, BlockPos occupiedPos, int min, int interiorSize, int wallHeight,
        Identifier expectedType, boolean typeOverride, PlasticMaterial material
    ) {
        return createCauldronProduct(helper, occupiedPos, min, interiorSize, wallHeight, wallHeight, expectedType, typeOverride, material);
    }

    private static UniversalPlasticEntity createCauldronProduct(
        ExtendedGameTestHelper helper, BlockPos occupiedPos, int min, int interiorSize, int wallHeight, int westHeight,
        Identifier expectedType, boolean typeOverride, PlasticMaterial material
    ) {
        int outer = min + interiorSize + 2;
        int innerMin = min + 1;
        int innerMax = min + interiorSize + 1;
        int top = 1 + wallHeight;
        EditableMoldingModel model = new EditableMoldingModel(
            EditableMoldingModel.CURRENT_FORMAT_VERSION,
            "Molded cauldron impact test",
            MoldingProductTypes.CAULDRON_ID,
            List.of(
                MoldingElement.cube("Floor", vec(min, 0, min), vec(outer, 1, outer)),
                MoldingElement.cube("West", vec(min, 1, min), vec(innerMin, 1 + westHeight, outer)),
                MoldingElement.cube("East", vec(innerMax, 1, min), vec(outer, top, outer)),
                MoldingElement.cube("North", vec(innerMin, 1, min), vec(innerMax, top, innerMin)),
                MoldingElement.cube("South", vec(innerMin, 1, innerMax), vec(innerMax, top, outer))
            ),
            List.of()
        );
        var baked = MoldingModelBaker.bake(model);
        int melt = baked.analysis().minimumMeltMillibuckets();
        Fluid meltFluid = material.melt();
        MoldedPlasticData data = MoldedPlasticData.manufacture(
            model,
            baked,
            new FluidStack(meltFluid, melt),
            melt, typeOverride, false
        );
        // 开口够大的模型出锅即为大型锅，因此这里断言最终类型而不是请求类型。
        check(expectedType.equals(data.finalType()),
            "molded cauldron became " + data.finalType() + " instead of " + expectedType);
        ItemStack stack = material.productStack(DyeColor.WHITE);
        MoldedPlasticData.set(stack, data);
        UniversalPlasticEntity pot = material.createEntity(
            helper.getLevel(), Vec3.ZERO, material.displayState(DyeColor.WHITE), stack, PlasticEntityOrientation.DEFAULT
        );
        pot.setPos(pot.plasticraft$placementPosition(helper.absolutePos(occupiedPos), PlasticEntityOrientation.DEFAULT));
        pot.setStartPos(pot.blockPosition());
        check(helper.getLevel().addFreshEntity(pot), "未能放置" + material.key() + "炼药锅");
        pot.setNoGravity(true);
        check(pot.isMoldedCauldron(), "manufactured cauldron entity lost its cauldron behavior");
        return pot;
    }

    private static void loadCauldronInput(UniversalPlasticEntity pot) {
        // 槽序是「先输出后输入」，第一个输入槽的编号正好等于输出槽数量。
        int firstInput = pot.plasticraft$cauldronLayout().outputSlots();
        ItemStack rejected = PlasticraftTestData.items(pot.getItemHandler()).insertItem(
            firstInput,
            new ItemStack(Items.STICK, RECIPE_INPUT_COUNT),
            false
        );
        check(rejected.isEmpty(), "molded cauldron rejected " + rejected.getCount() + " of its recipe inputs");
    }

    private static void placeCauldronBottomOnWorkBlock(UniversalPlasticEntity pot, BlockPos workBlock) {
        double lift = workBlock.getY() + 7.0D / 16.0D - pot.getBoundingBox().minY;
        pot.setPos(pot.position().add(0.0D, lift, 0.0D));
        pot.setStartPos(pot.blockPosition());
    }

    private static void processCampfireResinRecipe(
        Player player,
        UniversalPlasticEntity pot,
        BlockPos workBlock,
        String name,
        boolean verifyPrimaryWorkBlock
    ) {
        if (verifyPrimaryWorkBlock) {
            check(CauldronImpactRecipeProcessor.recipePotCell(pot).equals(workBlock.above()),
                name + " did not map its physical-bottom campfire to the recipe work position");
        }
        int firstInput = pot.plasticraft$cauldronLayout().outputSlots();
        ItemStack rejected = PlasticraftTestData.items(pot.getItemHandler()).insertItem(firstInput, ModItems.RESIN.asStack(), false);
        check(rejected.isEmpty(), name + " rejected its resin recipe input");
        player.setItemInHand(InteractionHand.MAIN_HAND, ModItems.ANVIL_HAMMER.asStack());
        player.attack(pot);
        check(countItem(PlasticraftTestData.items(pot.getItemHandler()), ModItems.RESIN.get()) == 0,
            name + " retained resin after the campfire hammer recipe");
        check(countItem(PlasticraftTestData.items(pot.getItemHandler()), ModItems.HARDENED_RESIN.get()) == 1,
            name + " did not produce hardened resin from the campfire hammer recipe");
    }

    /** 测试配方每次执行只把一根木棍换成一颗钻石，因此产出数量就是这次撞击实际执行的配方次数。 */
    private static void checkRecipePasses(UniversalPlasticEntity pot, String tier) {
        int passes = pot.plasticraft$cauldronLayout().recipePasses();
        int diamonds = countItem(PlasticraftTestData.items(pot.getItemHandler()), Items.DIAMOND);
        int sticks = countItem(PlasticraftTestData.items(pot.getItemHandler()), Items.STICK);
        check(diamonds == passes,
            tier + " molded cauldron ran " + diamonds + " recipe passes instead of " + passes);
        check(sticks == RECIPE_INPUT_COUNT - passes,
            tier + " molded cauldron left " + sticks + " inputs instead of " + (RECIPE_INPUT_COUNT - passes));
    }

    static UniversalPlasticEntity createProduct(
        ExtendedGameTestHelper helper,
        BlockPos occupiedPos,
        PlasticEntityOrientation orientation,
        Identifier type
    ) {
        MoldedPlasticData data = manufacture(type);
        ItemStack stack = PlasticraftBlocks.UNIVERSAL_PLASTIC.asStack();
        MoldedPlasticData.set(stack, data);
        UniversalPlasticEntity entity = new UniversalPlasticEntity(
            PlasticraftEntities.UNIVERSAL_PLASTIC.get(),
            helper.getLevel(),
            Vec3.ZERO,
            PlasticraftBlocks.UNIVERSAL_PLASTIC.get().defaultBlockState(),
            stack,
            orientation
        );
        Vec3 position = entity.plasticraft$placementPosition(helper.absolutePos(occupiedPos), orientation);
        entity.setPos(position);
        entity.setStartPos(entity.blockPosition());
        check(helper.getLevel().addFreshEntity(entity), "failed to add molded plastic product");
        return entity;
    }

    static UniversalPlasticEntity createGiantProduct(
        ExtendedGameTestHelper helper,
        BlockPos occupiedPos
    ) {
        return createProduct(
            helper,
            occupiedPos,
            PlasticEntityOrientation.DEFAULT,
            manufactureGiantAnvil()
        );
    }

    private static EngineeringPlasticEntity createEngineeringProduct(
        ExtendedGameTestHelper helper,
        BlockPos occupiedPos,
        PlasticEntityOrientation orientation,
        Identifier type
    ) {
        MoldedPlasticData data = manufacture(type, PlasticraftFluids.ENGINEERING_PLASTIC_MELT.get());
        ItemStack stack = PlasticraftBlocks.ENGINEERING_PLASTIC.asStack();
        MoldedPlasticData.set(stack, data);
        EngineeringPlasticEntity entity = new EngineeringPlasticEntity(
            PlasticraftEntities.ENGINEERING_PLASTIC.get(),
            helper.getLevel(),
            Vec3.ZERO,
            PlasticraftBlocks.ENGINEERING_PLASTIC.get().defaultBlockState(),
            stack,
            orientation
        );
        Vec3 position = entity.plasticraft$placementPosition(helper.absolutePos(occupiedPos), orientation);
        entity.setPos(position);
        entity.setStartPos(entity.blockPosition());
        check(helper.getLevel().addFreshEntity(entity), "failed to add engineering molded product");
        return entity;
    }

    private static UniversalPlasticEntity createProduct(
        ExtendedGameTestHelper helper,
        BlockPos occupiedPos,
        PlasticEntityOrientation orientation,
        MoldedPlasticData data
    ) {
        ItemStack stack = PlasticraftBlocks.UNIVERSAL_PLASTIC.asStack();
        MoldedPlasticData.set(stack, data);
        UniversalPlasticEntity entity = new UniversalPlasticEntity(
            PlasticraftEntities.UNIVERSAL_PLASTIC.get(),
            helper.getLevel(),
            Vec3.ZERO,
            PlasticraftBlocks.UNIVERSAL_PLASTIC.get().defaultBlockState(),
            stack,
            orientation
        );
        Vec3 position = entity.plasticraft$placementPosition(helper.absolutePos(occupiedPos), orientation);
        entity.setPos(position);
        entity.setStartPos(entity.blockPosition());
        check(helper.getLevel().addFreshEntity(entity), "failed to add molded plastic product");
        return entity;
    }

    private static MoldedPlasticData manufacture(Identifier type) {
        return manufacture(type, PlasticraftFluids.UNIVERSAL_PLASTIC_MELT.get());
    }

    private static MoldedPlasticData manufacture(Identifier type, Fluid material) {
        return manufacture(new EditableMoldingModel(
            EditableMoldingModel.CURRENT_FORMAT_VERSION,
            "Molded anvil behavior test",
            type,
            List.of(
                MoldingElement.cube("Bottom", vec(1, 0, 1), vec(17, 3, 17)),
                MoldingElement.cube("Middle", vec(4, 3, 4), vec(14, 6, 14)),
                MoldingElement.cube("Top", vec(0, 6, 0), vec(18, 11, 18))
            ),
            List.of()
        ), material);
    }

    private static MoldedPlasticData manufactureGiantAnvil() {
        return manufacture(new EditableMoldingModel(
            EditableMoldingModel.CURRENT_FORMAT_VERSION,
            "Exact 40 x 40 molded giant anvil test",
            MoldingProductTypes.ANVIL_ID,
            List.of(
                MoldingElement.cube("Bottom", vec(4, 0, 4), vec(44, 3, 44)),
                MoldingElement.cube("Middle", vec(8, 3, 8), vec(40, 6, 40)),
                MoldingElement.cube("Top", vec(3, 6, 3), vec(45, 11, 45))
            ),
            List.of()
        ));
    }

    private static MoldedPlasticData manufacture(EditableMoldingModel model) {
        return manufacture(model, PlasticraftFluids.UNIVERSAL_PLASTIC_MELT.get());
    }

    private static MoldedPlasticData manufacture(EditableMoldingModel model, Fluid material) {
        var baked = MoldingModelBaker.bake(model);
        int melt = baked.analysis().minimumMeltMillibuckets();
        MoldedPlasticData data = MoldedPlasticData.manufacture(
            model,
            baked,
            new FluidStack(material, melt),
            melt
        );
        check(model.requestedType().equals(data.finalType()),
            "manufactured product changed type from " + model.requestedType() + " to " + data.finalType());
        return data;
    }

    static boolean handleGiantLanding(
        ExtendedGameTestHelper helper,
        UniversalPlasticEntity anvil,
        BlockPos landingPos,
        float fallDistance
    ) {
        BlockPos absoluteLandingPos = helper.absolutePos(landingPos);
        MoldedPlasticAnvilAbilities.handleLandingOnce(anvil, absoluteLandingPos, fallDistance);
        return MoldedPlasticAnvilAbilities.handleLanding(
            anvil,
            new AnvilEvent.OnLand(helper.getLevel(), absoluteLandingPos, anvil, fallDistance)
        );
    }

    static LargeCauldronBlockEntity placeLargeCauldron(
        ExtendedGameTestHelper helper,
        BlockPos base
    ) {
        Level level = helper.getLevel();
        LargeCauldronBlock block = ModBlocks.LARGE_CAULDRON.get();
        BlockPos absoluteBase = helper.absolutePos(base);
        BlockState state = block.defaultBlockState();
        level.setBlock(absoluteBase, state, Block.UPDATE_ALL);
        block.setPlacedBy(level, absoluteBase, state, null, ItemStack.EMPTY);
        if (!(level.getBlockEntity(absoluteBase.above()) instanceof LargeCauldronBlockEntity cauldron)) {
            throw helper.assertionException("Large Cauldron main block entity was not created");
        }
        return cauldron;
    }

    private static int outputCount(LargeCauldronBlockEntity cauldron, Item item) {
        return countItem(PlasticraftTestData.items(cauldron.getOutputHandler()), item);
    }

    private static int countItem(PlasticraftTestData.ItemsView handler, Item item) {
        int count = 0;
        for (int slot = 0; slot < handler.getSlots(); slot++) {
            ItemStack stack = handler.getStackInSlot(slot);
            if (stack.is(item)) count += stack.getCount();
        }
        return count;
    }

    private static int countInventoryItem(Player player, Item item) {
        int count = 0;
        for (int slot = 0; slot < player.getInventory().getContainerSize(); slot++) {
            ItemStack stack = player.getInventory().getItem(slot);
            if (stack.is(item)) count += stack.getCount();
        }
        return count;
    }

    private static int countContainerItem(Container container, Item item) {
        int count = 0;
        for (int slot = 0; slot < container.getContainerSize(); slot++) {
            ItemStack stack = container.getItem(slot);
            if (stack.is(item)) count += stack.getCount();
        }
        return count;
    }

    private static ItemStack findMoldedProduct(Player player, Identifier type) {
        for (int slot = 0; slot < player.getInventory().getContainerSize(); slot++) {
            ItemStack stack = player.getInventory().getItem(slot);
            if (MoldedPlasticData.get(stack).filter(data -> type.equals(data.finalType())).isPresent()) {
                return stack;
            }
        }
        return ItemStack.EMPTY;
    }

    private static void clearItems(PlasticraftTestData.ItemsView handler) {
        for (int slot = 0; slot < handler.getSlots(); slot++) {
            while (!handler.extractItem(slot, Integer.MAX_VALUE, false).isEmpty()) {
                // 大型锅输入槽允许超过一个原版堆叠，必须抽到该槽为空。
            }
        }
    }

    private static MoldingVec3 vec(double x, double y, double z) {
        return new MoldingVec3(x, y, z);
    }

    private static void check(boolean condition, String message) {
        if (!condition) throw new PlasticraftTestFailure(message);
    }
}
