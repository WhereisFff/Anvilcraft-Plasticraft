package dev.anvilcraft.plasticraft.gametest;

import dev.anvilcraft.plasticraft.block.AbstractPlasticEntityBlock;
import dev.anvilcraft.plasticraft.block.entity.BondedEntityBlockEntity;
import dev.anvilcraft.plasticraft.entity.PlasticEntityOrientation;
import dev.anvilcraft.plasticraft.entity.UniversalPlasticEntity;
import dev.anvilcraft.plasticraft.init.block.PlasticraftBlockEntities;
import dev.anvilcraft.plasticraft.init.block.PlasticraftBlocks;
import dev.anvilcraft.plasticraft.init.block.PlasticraftFluids;
import dev.anvilcraft.plasticraft.init.entity.PlasticraftEntities;
import dev.anvilcraft.plasticraft.inventory.InventoryWindowSession;
import dev.anvilcraft.plasticraft.inventory.PlasticChuteMenu;
import dev.anvilcraft.plasticraft.item.MoldedPlasticDemoItemStacks;
import dev.anvilcraft.plasticraft.item.PlasticItemData;
import dev.anvilcraft.plasticraft.material.PlasticMaterial;
import dev.anvilcraft.plasticraft.molding.bake.MoldingModelBaker;
import dev.anvilcraft.plasticraft.molding.model.EditableMoldingModel;
import dev.anvilcraft.plasticraft.molding.model.MoldingElement;
import dev.anvilcraft.plasticraft.molding.model.MoldingVec3;
import dev.anvilcraft.plasticraft.molding.product.ChuteContents;
import dev.anvilcraft.plasticraft.molding.product.ChuteMode;
import dev.anvilcraft.plasticraft.molding.product.MoldedPlasticData;
import dev.anvilcraft.plasticraft.molding.type.MoldingChute;
import dev.anvilcraft.plasticraft.molding.type.MoldingProductTypes;
import dev.anvilcraft.plasticraft.network.InventoryChuteAction;
import dev.dubhe.anvilcraft.AnvilCraft;
import dev.dubhe.anvilcraft.block.entity.BaseChuteBlockEntity;
import dev.dubhe.anvilcraft.init.block.ModBlocks;
import dev.dubhe.anvilcraft.init.item.ModItems;
import dev.dubhe.anvilcraft.item.DiskItem;
import dev.dubhe.anvilcraft.util.GravityManager;
import io.netty.buffer.Unpooled;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.nbt.NbtOps;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.vehicle.MinecartHopper;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BarrelBlockEntity;
import net.minecraft.world.level.block.entity.ComparatorBlockEntity;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.network.connection.ConnectionType;
import net.neoforged.testframework.annotation.TestHolder;
import net.neoforged.testframework.gametest.EmptyTemplate;
import net.neoforged.testframework.gametest.ExtendedGameTestHelper;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/** 用真实容器检查塑料管口定位、每轮预算和物品守恒。 */
public final class MoldedPlasticChuteGameTests {
    private static final BlockPos CENTER = new BlockPos(3, 3, 3);

    private MoldedPlasticChuteGameTests() {
    }

    @GameTest(timeoutTicks = 40)
    @EmptyTemplate(value = "7x6x7", floor = true)
    @TestHolder(description = "三个入口合并后先均分给两个出口，仅超出两组的部分进入溢流口")
    static void chuteSharesBeforeOverflow(ExtendedGameTestHelper helper) {
        var chute = create(helper, manifold(), CENTER, PlasticEntityOrientation.DEFAULT);
        chute.setMagnetized(true);
        var transport = chute.chute();
        helper.assertTrue(transport.ports().size() == 6, "分支管的六个开口未全部识别");
        transport.inventory().cyclePort(transport.layout().modes(), 2);
        var sources = List.of(barrel(helper, CENTER.above().west()), barrel(helper, CENTER.above()), barrel(helper, CENTER.above().east()));
        final var low = barrel(helper, CENTER.below().west());
        final var next = barrel(helper, CENTER.below());
        final var extra = barrel(helper, CENTER.below().east());
        for (var source : sources) {
            source.setItem(0, new ItemStack(Items.IRON_INGOT, 64));
        }
        tick(helper, chute);
        helper.assertTrue(sources.stream().allMatch(BarrelBlockEntity::isEmpty), "首轮未从每个入口各抽一组");
        helper.assertTrue(low.isEmpty() && next.isEmpty() && extra.isEmpty(), "首轮抽取的物品绕过了缓存");
        sources.get(0).setItem(0, new ItemStack(Items.GOLD_INGOT, 17));
        sources.get(1).setItem(0, new ItemStack(Items.GOLD_INGOT, 14));
        tick(helper, chute);
        helper.assertTrue(low.isEmpty() && !sources.getFirst().isEmpty(), "冷却期间发生了第二次输送");
        int delay = AnvilCraft.CONFIG.machines.chuteMaxCooldown;
        helper.runAfterDelay(delay + 1, () -> {
            helper.assertTrue(low.countItem(Items.IRON_INGOT) == 64 && next.countItem(Items.IRON_INGOT) == 64
                && extra.countItem(Items.IRON_INGOT) == 64, "三组铁锭未按两组普通输出、一组溢流分配");
            helper.assertTrue(sources.stream().allMatch(BarrelBlockEntity::isEmpty), "输出后未抽取后续两份金锭");
        });
        helper.runAfterDelay(2 * delay + 1, () -> {
            helper.assertTrue(low.countItem(Items.GOLD_INGOT) == 16 && next.countItem(Items.GOLD_INGOT) == 15
                && extra.countItem(Items.GOLD_INGOT) == 0 && transport.inventory().isEmpty(), "两份零散物品未先合并再均分");
            helper.succeed();
        });
    }

    @GameTest(timeoutTicks = 20)
    @EmptyTemplate(value = "7x6x7", floor = true)
    @TestHolder(description = "普通出口部分塞满时先补足其他出口，再溢流，全部拒收时保留剩余物品")
    static void chuteRetriesFreeCapacity(ExtendedGameTestHelper helper) {
        var chute = create(helper, manifold(), CENTER, PlasticEntityOrientation.DEFAULT);
        chute.setMagnetized(true);
        var transport = chute.chute();
        var inventory = transport.inventory();
        inventory.cyclePort(transport.layout().modes(), 2);
        final var low = barrel(helper, CENTER.below().west());
        var next = barrel(helper, CENTER.below());
        var extra = barrel(helper, CENTER.below().east());
        for (int i = 0; i < next.getContainerSize(); i++) {
            next.setItem(i, new ItemStack(Items.COBBLESTONE, i == 0 ? 60 : 64));
            extra.setItem(i, new ItemStack(Items.STONE, 64));
        }
        inventory.setStackInSlot(0, new ItemStack(Items.COBBLESTONE, 64));
        inventory.setStackInSlot(1, new ItemStack(Items.COBBLESTONE, 13));
        tick(helper, chute);
        helper.assertTrue(low.countItem(Items.COBBLESTONE) == 64 && next.getItem(0).getCount() == 64,
            "第二口只剩四个空位，第一口未补足一组");
        helper.assertTrue(inventory.getStackInSlot(1).getCount() == 9 && inventory.getStackInSlot(0).isEmpty(), "溢流被拒收时遗失或重复了物品");
        for (int i = 1; i < low.getContainerSize(); i++) {
            low.setItem(i, new ItemStack(Items.STONE, 64));
        }
        inventory.setStackInSlot(0, new ItemStack(Items.COBBLESTONE, 2));
        extra.setItem(0, new ItemStack(Items.COBBLESTONE, 61));
        transport.restoreCooldown(0);
        tick(helper, chute);
        helper.assertTrue(extra.getItem(0).getCount() == 64 && inventory.getStackInSlot(0).isEmpty()
            && inventory.getStackInSlot(1).getCount() == 8, "溢流口只接收三个圆石时，剩余物品没有退回原槽");
        helper.succeed();
    }

    @GameTest(timeoutTicks = 20)
    @EmptyTemplate(value = "7x6x7", floor = true)
    @TestHolder(description = "堵塞的末口不占均分份额，普通口按实际接收能力分配不同堆叠上限的物品")
    static void chuteBalancesAvailableOutlets(ExtendedGameTestHelper helper) {
        var chute = create(helper, manifold(), CENTER, PlasticEntityOrientation.DEFAULT);
        var low = barrel(helper, CENTER.below().west());
        var next = barrel(helper, CENTER.below());
        helper.setBlock(CENTER.below().east(), Blocks.STONE);
        var inventory = chute.chute().inventory();
        for (var item : List.of(Items.IRON_INGOT, Items.ENDER_PEARL, Items.DIAMOND_PICKAXE)) {
            int size = item.getDefaultInstance().getMaxStackSize();
            inventory.setStackInSlot(0, new ItemStack(item, size));
            chute.chute().restoreCooldown(0);
            tick(helper, chute);
            helper.assertTrue(low.countItem(item) == (size + 1) / 2 && next.countItem(item) == size / 2 && inventory.isEmpty(),
                "末口堵塞后两个畅通口未按实际组大小均分 " + item);
        }
        helper.succeed();
    }

    @GameTest(timeoutTicks = 20)
    @EmptyTemplate(value = "7x6x7", floor = true)
    @TestHolder(description = "普通口中的一种物品只能放进指定容器时，为它留出位置后再考虑溢流")
    static void chuteMatchesDifferentItems(ExtendedGameTestHelper helper) {
        var chute = create(helper, manifold(), CENTER, PlasticEntityOrientation.DEFAULT);
        chute.setMagnetized(true);
        var inventory = chute.chute().inventory();
        inventory.cyclePort(chute.chute().layout().modes(), 2);
        final var any = barrel(helper, CENTER.below().west());
        var iron = barrel(helper, CENTER.below());
        final var overflow = barrel(helper, CENTER.below().east());
        for (int i = 0; i < iron.getContainerSize(); i++) {
            iron.setItem(i, new ItemStack(Items.IRON_INGOT, i < 2 ? 32 : 64));
        }
        inventory.setStackInSlot(0, new ItemStack(Items.IRON_INGOT, 64));
        inventory.setStackInSlot(1, new ItemStack(Items.GOLD_INGOT, 64));
        tick(helper, chute);
        helper.assertTrue(any.countItem(Items.GOLD_INGOT) == 64 && iron.getItem(0).getCount() == 64 && iron.getItem(1).getCount() == 64
            && overflow.isEmpty() && inventory.isEmpty(), "普通出口能接收两组时仍有物品进入溢流或滞留");

        var named = new ItemStack(Items.IRON_INGOT, 4);
        named.set(DataComponents.CUSTOM_NAME, Component.literal("精炼铁"));
        any.clearContent();
        iron.clearContent();
        inventory.setStackInSlot(0, named.copy());
        inventory.setStackInSlot(1, new ItemStack(Items.IRON_INGOT, 4));
        chute.chute().restoreCooldown(0);
        tick(helper, chute);
        helper.assertTrue(ItemStack.matches(any.getItem(0), named) && ItemStack.matches(iron.getItem(0), new ItemStack(Items.IRON_INGOT, 4))
            && overflow.isEmpty() && inventory.isEmpty(), "合并时混淆了具有不同组件的铁锭");

        chute.setMagnetized(false);
        any.clearContent();
        for (int i = 0; i < iron.getContainerSize(); i++) {
            iron.setItem(i, new ItemStack(Items.IRON_INGOT, i == 0 ? 32 : 64));
            overflow.setItem(i, new ItemStack(Items.IRON_INGOT, i == 0 ? 32 : 64));
        }
        inventory.setStackInSlot(0, new ItemStack(Items.IRON_INGOT, 64));
        inventory.setStackInSlot(1, new ItemStack(Items.GOLD_INGOT, 64));
        chute.chute().restoreCooldown(0);
        tick(helper, chute);
        helper.assertTrue(any.countItem(Items.GOLD_INGOT) == 64 && iron.getItem(0).getCount() == 64
            && overflow.getItem(0).getCount() == 64 && inventory.isEmpty(), "两个半满的铁锭出口未共同让出唯一能接收金锭的出口");

        for (int slot = 0; slot < iron.getContainerSize(); slot++) {
            iron.setItem(slot, new ItemStack(Items.GOLD_INGOT, slot == 0 ? 48 : 64));
            overflow.setItem(slot, new ItemStack(slot == 0 ? Items.IRON_INGOT : Items.GOLD_INGOT, slot < 2 ? 16 : 64));
        }
        any.clearContent();
        inventory.setStackInSlot(0, new ItemStack(Items.IRON_INGOT, 48));
        inventory.setStackInSlot(1, new ItemStack(Items.GOLD_INGOT, 64));
        inventory.setStackInSlot(2, new ItemStack(Items.GOLD_INGOT, 16));
        chute.chute().restoreCooldown(0);
        tick(helper, chute);
        helper.assertTrue(any.countItem(Items.GOLD_INGOT) == 64 && iron.getItem(0).getCount() == 64
            && overflow.getItem(0).getCount() == 64 && inventory.isEmpty(), "三口合计能送完的物品因分配顺序滞留在缓存中");
        helper.succeed();
    }

    @GameTest(timeoutTicks = 20)
    @EmptyTemplate(value = "7x6x7", floor = true)
    @TestHolder(description = "同一容器前的两个出口共享剩余空间，另一出口仍能接收时不走溢流")
    static void chuteSharesTargetSpace(ExtendedGameTestHelper helper) {
        var model = manifold();
        var walls = new ArrayList<>(model.elements());
        walls.add(part(7, 16, 20, 9, 18, 28));
        var chute = create(helper, model.withElements(walls), CENTER, PlasticEntityOrientation.DEFAULT);
        chute.setMagnetized(true);
        var inventory = chute.chute().inventory();
        inventory.cyclePort(chute.chute().layout().modes(), 3);
        final var shared = barrel(helper, CENTER.below().west());
        final var iron = barrel(helper, CENTER.below());
        final var extra = barrel(helper, CENTER.below().east());
        for (int slot = 1; slot < shared.getContainerSize(); slot++) {
            shared.setItem(slot, new ItemStack(Items.STONE, 64));
            iron.setItem(slot, new ItemStack(Items.IRON_INGOT, slot == 1 ? 32 : 64));
        }
        iron.setItem(0, new ItemStack(Items.IRON_INGOT, 32));
        inventory.setStackInSlot(0, new ItemStack(Items.IRON_INGOT, 64));
        inventory.setStackInSlot(1, new ItemStack(Items.GOLD_INGOT, 64));
        tick(helper, chute);
        helper.assertTrue(shared.countItem(Items.GOLD_INGOT) == 64 && iron.getItem(0).getCount() == 64
            && iron.getItem(1).getCount() == 64 && extra.isEmpty() && inventory.isEmpty(),
            "两个共用木桶的普通出口重复计算了最后一个空槽");
        helper.succeed();
    }

    @GameTest(timeoutTicks = 20)
    @EmptyTemplate(value = "7x6x7", floor = true)
    @TestHolder(description = "欠料裁切和反向体挖穿的管口经过物品保存及网络同步后仍与成型结果一致")
    static void chuteKeepsManufacturedOpenings(ExtendedGameTestHelper helper) {
        var tube = MoldingChute.defaultModel();
        var drilled = tube.withElements(List.of(part(0, 2, 0, 10, 14, 10), part(6, 0, 4, 4, 16, 6)));
        var registry = helper.getLevel().registryAccess();
        var ops = registry.createSerializationContext(NbtOps.INSTANCE);
        for (var model : List.of(tube, drilled)) {
            var baked = MoldingModelBaker.bake(model);
            int amount = model == tube ? 251 : baked.analysis().minimumMeltMillibuckets();
            var data = MoldedPlasticData.manufacture(model, baked, new FluidStack(PlasticraftFluids.UNIVERSAL_PLASTIC_MELT.get(), amount),
                amount);
            helper.assertTrue(MoldingProductTypes.isChute(data.finalType()) && (model != tube || data.volumeMask().volume() == amount * 4),
                "制品类型或欠料计费体积与预览不符");
            var codec = MoldedPlasticData.CODEC;
            var loaded = codec.parse(ops, codec.encodeStart(ops, data).getOrThrow()).getOrThrow();
            var buffer = new RegistryFriendlyByteBuf(Unpooled.buffer(), registry, ConnectionType.NEOFORGE);
            try {
                MoldedPlasticData.STREAM_CODEC.encode(buffer, loaded);
                var synced = MoldedPlasticData.STREAM_CODEC.decode(buffer);
                var ports = synced.chutePorts();
                helper.assertTrue(synced.equals(data) && buffer.readableBytes() == 0,
                    "保存或同步改变了管口、管壁或成型数据");
                helper.assertTrue(ports.size() == 2 && ports.getFirst().face() == Direction.DOWN
                    && ports.getLast().face() == Direction.UP, (model == tube ? "欠料裁切" : "反向挖孔") + "产生错误管口 " + ports);
            } finally {
                buffer.release();
            }
        }
        helper.succeed();
    }

    @GameTest(timeoutTicks = 20)
    @EmptyTemplate(value = "7x6x7", floor = true)
    @TestHolder(description = "强制成型的实心溜槽能通过顶底虚拟口传输，已有支路的模型保留实际管口")
    static void chuteForcedSolid(ExtendedGameTestHelper helper) {
        var solid = MoldingChute.defaultModel().withElements(List.of(part(18, 16, 18, 30, 32, 30)));
        var material = new FluidStack(PlasticraftFluids.UNIVERSAL_PLASTIC_MELT.get(), 1000);
        var sheet = solid.withElements(List.of(part(24, 16, 18, 24, 32, 30)));
        var flat = MoldedPlasticData.manufacture(sheet, MoldingModelBaker.bake(sheet), material, 1000, false, true);
        helper.assertTrue(flat.chutePorts().getFirst().normal().dot(Vec3.atLowerCornerOf(Direction.DOWN.getNormal())) > 0.999
            && flat.chutePorts().getLast().normal().dot(Vec3.atLowerCornerOf(Direction.UP.getNormal())) > 0.999, "竖直薄片的虚拟口没有可用的顶底截面");
        for (boolean creative : List.of(false, true)) {
            var branch = manifold();
            var real = MoldedPlasticData.manufacture(branch, MoldingModelBaker.bake(branch), material, 10000, !creative, creative);
            helper.assertTrue(real.chutePorts().size() == 6, "强制成型覆盖了有效的分支管口");
            var data = MoldedPlasticData.manufacture(solid, MoldingModelBaker.bake(solid), material, 1000, !creative, creative);
            var stack = PlasticraftBlocks.UNIVERSAL_PLASTIC.asStack();
            MoldedPlasticData.set(stack, data);
            var pos = creative ? CENTER.east(2) : CENTER;
            var chute = spawn(helper, stack, pos, PlasticEntityOrientation.DEFAULT);
            var source = barrel(helper, pos.above());
            var target = barrel(helper, pos.below());
            source.setItem(0, new ItemStack(Items.EMERALD, 11));
            tick(helper, chute);
            helper.assertTrue(source.isEmpty() && target.isEmpty(), "顶面虚拟管口未先将物品抽到缓存");
            chute.chute().restoreCooldown(0);
            tick(helper, chute);
            helper.assertTrue(target.countItem(Items.EMERALD) == 11 && chute.chute().inventory().isEmpty(), "底面虚拟管口没有输出");
        }
        helper.succeed();
    }

    @GameTest(timeoutTicks = 20)
    @EmptyTemplate(value = "9x6x7", floor = true)
    @TestHolder(description = "管口沿法线一像素内可接方块与实体容器，超过一像素或仅贴侧壁时不抽取")
    static void chuteConnectionDistance(ExtendedGameTestHelper helper) {
        var chute = create(helper, MoldingChute.defaultModel(), CENTER, PlasticEntityOrientation.DEFAULT);
        var source = barrel(helper, CENTER.above());
        source.setItem(0, new ItemStack(Items.DIAMOND, 3));
        var beside = barrel(helper, CENTER.east());
        beside.setItem(0, new ItemStack(Items.REDSTONE, 6));
        var origin = chute.position();
        chute.setPos(origin.add(0, -0.063, 0));
        tick(helper, chute);
        helper.assertTrue(source.countItem(Items.DIAMOND) == 3, "超过一像素仍抽取了木桶");
        chute.setPos(origin.add(0, -1 / 16d, 0));
        tick(helper, chute);
        helper.assertTrue(source.isEmpty() && beside.countItem(Items.REDSTONE) == 6, "恰好一像素的木桶未连通或误抽侧面容器");

        var right = CENTER.east(3);
        final var second = create(helper, MoldingChute.defaultModel(), right, PlasticEntityOrientation.DEFAULT);
        var cart = new MinecartHopper(EntityType.HOPPER_MINECART, helper.getLevel());
        cart.setNoGravity(true);
        cart.setItem(0, new ItemStack(Items.EMERALD, 7));
        var above = Vec3.atBottomCenterOf(helper.absolutePos(right.above()));
        cart.setPos(above.add(0, 0.063, 0));
        helper.assertTrue(helper.getLevel().addFreshEntity(cart), "创建矿车失败");
        tick(helper, second);
        helper.assertTrue(cart.countItem(Items.EMERALD) == 7, "超过一像素仍抽取实体容器");
        cart.setPos(above.add(0, 1 / 16d, 0));
        tick(helper, second);
        helper.assertTrue(cart.isEmpty() && second.chute().inventory().getStackInSlot(0).getCount() == 7, "一像素内未抽取实体容器");
        var below = Vec3.atBottomCenterOf(helper.absolutePos(right)).subtract(0, cart.getBbHeight(), 0);
        for (double gap : List.of(0.063, 1 / 16d)) {
            cart.setPos(below.subtract(0, gap, 0));
            second.chute().inventory().setStackInSlot(0, new ItemStack(Items.EMERALD, 7));
            second.chute().restoreCooldown(0);
            tick(helper, second);
            helper.assertTrue(cart.countItem(Items.EMERALD) == (gap <= 1 / 16d ? 7 : 0), "实体出口的连接距离错误，间距 " + gap);
        }
        helper.succeed();
    }

    @GameTest(timeoutTicks = 20)
    @EmptyTemplate(value = "7x6x7", floor = true)
    @TestHolder(description = "水平溜槽磁化后才能运行，红石供能时停止，去磁后手动反向失效")
    static void chuteMagneticAndRedstone(ExtendedGameTestHelper helper) {
        var chute = create(helper, MoldingChute.defaultModel(), CENTER, new PlasticEntityOrientation(Direction.EAST, 0));
        var source = barrel(helper, CENTER.east());
        final var target = barrel(helper, CENTER.west());
        source.setItem(0, new ItemStack(Items.REDSTONE, 12));
        tick(helper, chute);
        helper.assertTrue(source.countItem(Items.REDSTONE) == 12, "未磁化的同高管口进行了输送");
        var player = helper.makeMockPlayer(GameType.SURVIVAL);
        player.setShiftKeyDown(true);
        player.setItemInHand(InteractionHand.MAIN_HAND, ModItems.MAGNET.asStack());
        chute.interactAt(player, Vec3.ZERO, InteractionHand.MAIN_HAND);
        helper.assertTrue(chute.isMagnetized(), "手持磁铁未给水平管磁化");
        helper.setBlock(CENTER.north(), Blocks.REDSTONE_BLOCK);
        tick(helper, chute);
        helper.assertTrue(source.countItem(Items.REDSTONE) == 12, "红石锁定时仍抽取了物品");
        helper.setBlock(CENTER.north(), Blocks.AIR);
        tick(helper, chute);
        helper.assertTrue(source.isEmpty(), "撤去红石后磁化管口未抽取物品");
        chute.interactAt(player, Vec3.ZERO, InteractionHand.MAIN_HAND);
        helper.assertTrue(!chute.isMagnetized(), "手持磁铁未给水平管消磁");
        chute.chute().restoreCooldown(0);
        tick(helper, chute);
        helper.assertTrue(target.isEmpty() && chute.chute().inventory().getStackInSlot(0).getCount() == 12, "去磁后同高管口仍在输送");
        chute.interactAt(player, Vec3.ZERO, InteractionHand.MAIN_HAND);
        var transport = chute.chute();
        for (int index : List.of(0, 0, 1)) {
            transport.inventory().cyclePort(transport.layout().modes(), index);
        }
        target.setItem(0, new ItemStack(Items.EMERALD, 1));
        tick(helper, chute);
        helper.assertTrue(source.countItem(Items.REDSTONE) == 12 && target.isEmpty()
            && transport.inventory().getStackInSlot(0).is(Items.EMERALD), "磁化改向后未从原出口抽取并向原入口输送");
        helper.succeed();
    }

    @GameTest(timeoutTicks = 20)
    @EmptyTemplate(value = "9x7x7", floor = true)
    @TestHolder(description = "铁砧工艺的局部引力让未磁化水平管指向引力源，引力反转时输送方向随之改变")
    static void chuteFollowsGravitySource(ExtendedGameTestHelper helper) {
        var chute = create(helper, MoldingChute.defaultModel(), CENTER, new PlasticEntityOrientation(Direction.EAST, 0));
        var level = helper.getLevel();
        var id = helper.absolutePos(CENTER.west(2));
        var field = new GravityManager.GravitySourceType(12d, 4, 0d);
        var center = chute.getBoundingBox().getCenter();
        helper.addEndListener(ignored -> GravityManager.GravitySourceManager.removeSource(level, id));
        var west = barrel(helper, CENTER.west());
        var east = barrel(helper, CENTER.east());
        east.setItem(0, new ItemStack(Items.ENDER_PEARL, 12));
        for (int step : List.of(-1, 1)) {
            GravityManager.GravitySourceManager.upsertSource(level, id, center.add(2 * step, 0, 0), field);
            var from = step < 0 ? east : west;
            var to = step < 0 ? west : east;
            chute.chute().restoreCooldown(0);
            tick(helper, chute);
            helper.assertTrue(from.isEmpty() && to.isEmpty(), "未从背离引力源的管口抽取");
            chute.chute().restoreCooldown(0);
            tick(helper, chute);
            helper.assertTrue(to.countItem(Items.ENDER_PEARL) == 12 && chute.chute().inventory().isEmpty(), "物品未从指向引力源的管口送出");
        }
        helper.succeed();
    }

    @GameTest(timeoutTicks = 20)
    @EmptyTemplate(value = "7x8x7", floor = true)
    @TestHolder(description = "最后一格优先留给高入口，不可均分的余数优先送往低出口")
    static void chutePortPriority(ExtendedGameTestHelper helper) {
        var orientation = PlasticEntityOrientation.fromLongAxis(Direction.EAST, Direction.SOUTH);
        var chute = create(helper, manifold(), CENTER, orientation);
        chute.setMagnetized(true);
        var inventory = chute.chute().inventory();
        inventory.setModes(List.of(ChuteMode.INPUT, ChuteMode.INPUT, ChuteMode.OUTPUT,
            ChuteMode.OVERFLOW, ChuteMode.OUTPUT, ChuteMode.OVERFLOW));
        for (int slot = 1; slot < inventory.getSlots(); slot++) {
            inventory.setSlotDisabled(slot, true);
        }
        var upper = barrel(helper, CENTER.west().above());
        var middle = barrel(helper, CENTER.west());
        final var low = barrel(helper, CENTER.west().below());
        final var next = barrel(helper, CENTER.east());
        upper.setItem(0, new ItemStack(Items.EMERALD, 5));
        middle.setItem(0, new ItemStack(Items.GOLD_INGOT, 8));
        tick(helper, chute);
        helper.assertTrue(upper.isEmpty() && middle.countItem(Items.GOLD_INGOT) == 8, "唯一空槽未优先从高口抽取");
        chute.chute().restoreCooldown(0);
        tick(helper, chute);
        helper.assertTrue(low.countItem(Items.EMERALD) == 3 && next.countItem(Items.EMERALD) == 2 && middle.isEmpty(),
            "低出口未优先分到余数，或本轮空出的槽没有继续进料");
        helper.succeed();
    }

    @GameTest(timeoutTicks = 20)
    @EmptyTemplate(value = "7x8x7", floor = true)
    @TestHolder(description = "两个出口相对时保留上游库存，改回入口后才能继续送入")
    static void chuteOpposedOutputs(ExtendedGameTestHelper helper) {
        var upper = create(helper, MoldingChute.defaultModel(), CENTER.above(), PlasticEntityOrientation.DEFAULT);
        var lower = create(helper, MoldingChute.defaultModel(), CENTER, PlasticEntityOrientation.DEFAULT);
        lower.setMagnetized(true);
        var below = lower.chute().inventory();
        below.cyclePort(lower.chute().layout().modes(), 1);
        var above = upper.chute().inventory();
        above.setStackInSlot(0, new ItemStack(Items.APPLE, 5));
        tick(helper, upper);
        helper.assertTrue(above.getStackInSlot(0).getCount() == 5 && below.isEmpty(), "相对的两个出口绕开方向限制喷出了物品");
        lower.setMagnetized(false);
        tick(helper, upper);
        helper.assertTrue(above.isEmpty() && below.getStackInSlot(0).getCount() == 5, "恢复入口后上游没有继续推送");
        helper.succeed();
    }

    @GameTest(timeoutTicks = 30)
    @EmptyTemplate(value = "7x8x7", floor = true)
    @TestHolder(description = "上下两根管道相接时仅由上游推送，空的下游等待完整冷却后才输出")
    static void chuteChainCooldown(ExtendedGameTestHelper helper) {
        var upper = create(helper, MoldingChute.defaultModel(), CENTER.above(), PlasticEntityOrientation.DEFAULT);
        final var lower = create(helper, MoldingChute.defaultModel(), CENTER, PlasticEntityOrientation.DEFAULT);
        final var output = barrel(helper, CENTER.below());
        var inventory = upper.chute().inventory();
        inventory.setStackInSlot(0, new ItemStack(Items.IRON_INGOT, 64));
        inventory.setStackInSlot(1, new ItemStack(Items.IRON_INGOT, 64));
        tick(helper, upper);
        tick(helper, lower);
        helper.assertTrue(inventory.getStackInSlot(1).getCount() == 64
            && lower.chute().inventory().getStackInSlot(0).getCount() == 64 && output.isEmpty(),
            "串联时下游重复抽取或同轮穿过了两根管道");
        int delay = AnvilCraft.CONFIG.machines.chuteMaxCooldown;
        helper.runAfterDelay(delay - 1, () -> helper.assertTrue(output.isEmpty(), "下游提前结束了冷却"));
        helper.runAfterDelay(delay + 1, () -> {
            helper.assertTrue(output.countItem(Items.IRON_INGOT) == 64, "下游一轮输出没有限制为一组");
            helper.succeed();
        });
    }

    @GameTest(timeoutTicks = 20)
    @EmptyTemplate(value = "7x6x7", floor = true)
    @TestHolder(description = "半格高粘合溜槽仅对实际靠近相邻方块的端口开放自动化能力")
    static void chuteBondedSurfaceAccess(ExtendedGameTestHelper helper) {
        var shortTube = MoldingChute.defaultModel().withElements(List.of(
            part(18, 16, 18, 30, 24, 20), part(18, 16, 28, 30, 24, 30),
            part(18, 16, 20, 20, 24, 28), part(28, 16, 20, 30, 24, 28)
        ));
        var chute = create(helper, shortTube, CENTER, PlasticEntityOrientation.DEFAULT);
        helper.setBlock(CENTER, chute.getDisplayState().setValue(AbstractPlasticEntityBlock.BONDED, true));
        var pos = helper.absolutePos(CENTER);
        var bonded = (BondedEntityBlockEntity) helper.getLevel().getBlockEntity(pos);
        helper.assertTrue(bonded != null && bonded.initialize(chute, chute.getDisplayState(), Direction.UP, chute.getOrientation(), false),
            "半格高溜槽粘合失败");
        chute.discard();
        helper.assertTrue(helper.getLevel().getCapability(Capabilities.ItemHandler.BLOCK, pos, Direction.UP) == null
            && helper.getLevel().getCapability(Capabilities.ItemHandler.BLOCK, pos, Direction.DOWN) != null,
            "上方容器可以隔半格存入物品或下方接触的出口未开放");
        helper.succeed();
    }

    @GameTest(timeoutTicks = 20)
    @EmptyTemplate(value = "7x6x7", floor = true)
    @TestHolder(description = "比较器能读取未粘合溜槽的缓存及禁用格，溜槽移走时撤销读数")
    static void chuteComparatorTracksEntity(ExtendedGameTestHelper helper) {
        var chute = create(helper, MoldingChute.defaultModel(), CENTER, PlasticEntityOrientation.DEFAULT);
        final var inventory = chute.chute().inventory();
        helper.setBlock(CENTER.below(), Blocks.STONE);
        helper.setBlock(CENTER.east().below(), Blocks.STONE);
        helper.setBlock(CENTER.east(), Blocks.COMPARATOR.defaultBlockState()
            .setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.WEST));
        final var comparator = (ComparatorBlockEntity) Objects.requireNonNull(
            helper.getLevel().getBlockEntity(helper.absolutePos(CENTER.east())));
        inventory.setStackInSlot(0, new ItemStack(Items.APPLE, 8));
        inventory.setSlotDisabled(5, true);
        inventory.publish();
        helper.runAfterDelay(4, () -> {
            helper.assertTrue(comparator.getOutputSignal() == 2, "未粘合溜槽没有按占用格和禁用格输出比较器读数");
            inventory.setFilterEnabled(true);
            inventory.publish();
        });
        helper.runAfterDelay(8, () -> {
            helper.assertTrue(comparator.getOutputSignal() == 1, "启用过滤后仍计入了禁用空格");
            chute.setPos(chute.position().add(0, 0, 2));
        });
        helper.runAfterDelay(13, () -> {
            helper.assertTrue(comparator.getOutputSignal() == 0, "溜槽移走后比较器读数未清零");
            helper.succeed();
        });
    }

    @GameTest(timeoutTicks = 20)
    @EmptyTemplate(value = "7x6x7", floor = true)
    @TestHolder(description = "粘合溜槽保留过滤限量，比较器读数反映缓存，回收物品可恢复槽位")
    static void chuteBondedInventory(ExtendedGameTestHelper helper) {
        final var chute = create(helper, MoldingChute.defaultModel(), CENTER, PlasticEntityOrientation.DEFAULT);
        var source = barrel(helper, CENTER.above());
        barrel(helper, CENTER.below());
        source.setItem(0, new ItemStack(Items.STONE, 9));
        source.setItem(1, new ItemStack(Items.COPPER_INGOT, 16));
        var inventory = chute.chute().inventory();
        inventory.setFilterEnabled(true);
        inventory.setFilter(2, new ItemStack(Items.COPPER_INGOT));
        inventory.setSlotLimit(2, 5);
        inventory.publish();
        helper.setBlock(CENTER, chute.getDisplayState().setValue(AbstractPlasticEntityBlock.BONDED, true));
        var pos = helper.absolutePos(CENTER);
        var bonded = (BondedEntityBlockEntity) helper.getLevel().getBlockEntity(pos);
        helper.assertTrue(bonded != null && bonded.initialize(chute, chute.getDisplayState(), Direction.UP, chute.getOrientation(), false),
            "溜槽方块化失败");
        chute.discard();
        bonded.tickFunctionalEntity();
        helper.assertTrue(source.countItem(Items.STONE) == 9 && source.countItem(Items.COPPER_INGOT) == 11, "粘合后未按过滤限量抽取铜锭");
        var state = helper.getLevel().getBlockState(pos);
        var plain = PlasticraftBlocks.UNIVERSAL_PLASTIC.get().defaultBlockState().setValue(AbstractPlasticEntityBlock.BONDED, true);
        helper.assertTrue(!plain.hasAnalogOutputSignal(), "普通粘合塑料错误地覆盖了比较器输入");
        helper.assertTrue(state.hasAnalogOutputSignal() && state.getAnalogOutputSignal(helper.getLevel(), pos) == 1,
            "比较器未读到唯一占用的槽");
        var registry = helper.getLevel().registryAccess();
        var saved = bonded.saveWithoutMetadata(registry);
        var loaded = new BondedEntityBlockEntity(PlasticraftBlockEntities.BONDED_ENTITY.get(), pos, state);
        loaded.setLevel(helper.getLevel());
        loaded.loadWithComponents(saved, registry);
        var restored = (UniversalPlasticEntity) Objects.requireNonNull(loaded.getOrCreateRenderEntity());
        loaded.tickFunctionalEntity();
        helper.assertTrue(restored.chute().inventory().getStackInSlot(2).getCount() == 5
            && restored.chute().inventory().getSlotLimit(2) == 5
            && restored.chute().inventory().isFilterEnabled() && source.countItem(Items.COPPER_INGOT) == 11,
            "粘合溜槽重载后丢失过滤、物品或跳过冷却");
        var stored = loaded.getStoredDropStack();
        helper.assertTrue(stored.getMaxStackSize() == 1 && ChuteContents.get(stored).items().copyOne().isEmpty(), "粘合回收改变了缓存位置");
        var copy = spawn(helper, stored, CENTER.east(2), PlasticEntityOrientation.DEFAULT);
        helper.assertTrue(copy.chute().inventory().getStackInSlot(2).getCount() == 5
            && copy.chute().inventory().getFilter(2).is(Items.COPPER_INGOT),
            "重新放置后丢失过滤或物品");
        helper.assertTrue(ChuteContents.get(copy.getPickResult()).equals(ChuteContents.EMPTY)
            && ChuteContents.get(copy.getCompletePickResult()).equals(ChuteContents.get(stored)), "普通拾取和完整拾取混淆了缓存内容");

        source.clearContent();
        var center = restored.getBoundingBox().getCenter();
        var level = helper.getLevel();
        var inside = new ItemEntity(level, center.x, center.y, center.z, new ItemStack(Items.COPPER_INGOT, 3));
        var above = new ItemEntity(level, center.x, center.y + 1, center.z, new ItemStack(Items.COPPER_INGOT, 8));
        helper.assertTrue(level.addFreshEntity(inside) && level.addFreshEntity(above), "生成管内和入口前的铜锭失败");
        // 下段侧壁在第 30 像素处，贴壁的掉落物仍与较宽的顶圈外接盒重叠。
        var outside = dropAt(helper, restored, 32, 23, 24);
        var straddling = dropAt(helper, restored, 24, 33, 24);
        restored.chute().restoreCooldown(0);
        loaded.tickFunctionalEntity();
        helper.assertTrue(outside.isAlive() && outside.getItem().getCount() == 4, "连接木桶后吸入了贴着外壁的铜锭");
        helper.assertTrue(straddling.isAlive() && straddling.getItem().getCount() == 4, "连接木桶后吸入了只有底部探入管口的铜锭");
        helper.assertTrue(inside.isRemoved() && restored.chute().inventory().getStackInSlot(2).getCount() == 3
            && above.isAlive() && above.getItem().getCount() == 8, "连接木桶时应只吸入管内的铜锭");

        above.setPos(center);
        restored.chute().restoreCooldown(0);
        loaded.tickFunctionalEntity();
        helper.assertTrue(restored.chute().inventory().getStackInSlot(2).getCount() == 5
            && above.isAlive() && above.getItem().getCount() == 3, "铜锭进入管内后未按过滤槽上限吸入");
        helper.succeed();
    }

    @GameTest(timeoutTicks = 20)
    @EmptyTemplate(value = "7x6x7", floor = true)
    @TestHolder(description = "旋转弯管只吸入管腔内的物品，贴着外壁和落在弯管外侧空隙里的物品留在原地")
    static void chuteElbowPickup(ExtendedGameTestHelper helper) {
        var elbow = MoldingChute.defaultModel().withElements(List.of(
            part(8, 10, 18, 40, 22, 20), part(8, 10, 28, 40, 22, 30),
            part(8, 10, 20, 40, 12, 28), part(8, 12, 20, 10, 22, 28), part(18, 20, 20, 40, 22, 28),
            part(8, 22, 18, 20, 38, 20), part(8, 22, 28, 20, 38, 30),
            part(8, 22, 20, 10, 38, 28), part(18, 22, 20, 20, 38, 28)
        ));
        var chute = create(helper, elbow, CENTER, new PlasticEntityOrientation(Direction.UP, 1));
        var bend = dropAt(helper, chute, 14, 16, 24);
        var arm = dropAt(helper, chute, 30, 16, 24);
        var side = dropAt(helper, chute, 22, 30, 24);
        var top = dropAt(helper, chute, 30, 24, 24);
        var gap = dropAt(helper, chute, 30, 30, 24);
        tick(helper, chute);
        helper.assertTrue(side.isAlive() && top.isAlive(), "弯管吸入了紧贴竖段侧壁或横段顶板的物品");
        helper.assertTrue(gap.isAlive(), "弯管吸入了外接盒空角中的物品");
        helper.assertTrue(bend.isRemoved() && arm.isRemoved() && chute.chute().inventory().getStackInSlot(0).getCount() == 8,
            "弯管未收齐拐角和横段内的铜锭");
        helper.succeed();
    }

    @GameTest(timeoutTicks = 20)
    @EmptyTemplate(value = "7x6x7", floor = true)
    @TestHolder(description = "溜槽吸入入口前和管内的散落物，出口封堵时保留缓存，畅通时排出物品")
    static void chuteLooseItems(ExtendedGameTestHelper helper) {
        var chute = create(helper, MoldingChute.defaultModel(), CENTER, PlasticEntityOrientation.DEFAULT);
        var level = helper.getLevel();
        Vec3 position = Vec3.atCenterOf(helper.absolutePos(CENTER.above()));
        var item = new ItemEntity(level, position.x, position.y, position.z, new ItemStack(Items.APPLE, 11));
        var second = new ItemEntity(level, position.x, position.y, position.z, new ItemStack(Items.BREAD, 5));
        helper.assertTrue(level.addFreshEntity(item) && level.addFreshEntity(second), "生成入口掉落物失败");
        var center = chute.getBoundingBox().getCenter();
        var inside = new ItemEntity(level, center.x, center.y, center.z, new ItemStack(Items.CARROT, 3));
        helper.assertTrue(level.addFreshEntity(inside), "生成管内掉落物失败");
        // 物品底面贴住顶圈，只有边缘悬在开口上方。
        var rim = dropAt(helper, chute, 31, 34, 24);
        tick(helper, chute);
        helper.assertTrue(rim.isAlive() && rim.getItem().getCount() == 4, "溜槽吸入了停在入口实心边框上的掉落物");
        helper.assertTrue(item.isRemoved() && second.isRemoved() && chute.chute().inventory().getStackInSlot(0).getCount() == 11
            && chute.chute().inventory().getStackInSlot(1).getCount() == 5, "入口前一格的散落物没有全部进入缓存");
        helper.assertTrue(inside.isRemoved() && chute.chute().inventory().getStackInSlot(2).getCount() == 3,
            "管内的散落物没有与入口前的物品同轮进入缓存");
        helper.setBlock(CENTER.below(), Blocks.STONE);
        chute.chute().restoreCooldown(0);
        tick(helper, chute);
        helper.assertTrue(chute.chute().inventory().getStackInSlot(0).getCount() == 11, "向封堵的出口喷出了物品");
        helper.setBlock(CENTER.below(), Blocks.AIR);
        tick(helper, chute);
        var drops = level.getEntitiesOfClass(ItemEntity.class, new AABB(helper.absolutePos(CENTER.below())),
            entity -> entity.getItem().is(Items.APPLE));
        helper.assertTrue(drops.size() == 1 && drops.getFirst().getItem().getCount() == 11
            && chute.chute().inventory().getStackInSlot(1).getCount() == 5,
            "出口排出的苹果数量与缓存不符");
        var ejected = drops.getFirst();
        ejected.setPos(center);
        chute.chute().restoreCooldown(0);
        tick(helper, chute);
        helper.assertTrue(ejected.isAlive() && ejected.getItem().getCount() == 11, "溜槽立即吸回了刚排出的苹果");
        helper.succeed();
    }

    @GameTest(timeoutTicks = 20)
    @EmptyTemplate(value = "7x6x7", floor = true)
    @TestHolder(description = "实体菜单只允许磁化后切换真实管口，离开或取走溜槽后失效")
    static void chuteMenuAccess(ExtendedGameTestHelper helper) {
        var player = helper.makeTickingMockServerPlayerInLevel(GameType.SURVIVAL);
        var chute = create(helper, manifold(), CENTER, PlasticEntityOrientation.DEFAULT);
        player.setPos(chute.getBoundingBox().getCenter().add(0, 0, 2));
        chute.interact(player, InteractionHand.MAIN_HAND);
        helper.assertTrue(player.containerMenu instanceof PlasticChuteMenu, "右击塑料溜槽未打开菜单");
        var menu = (PlasticChuteMenu) player.containerMenu;
        int first = PlasticChuteMenu.FIRST_PORT;
        helper.assertTrue(!menu.clickMenuButton(player, first), "未磁化的菜单接受了改向");
        chute.setMagnetized(true);
        helper.assertTrue(!menu.clickMenuButton(player, first + 6), "接受了不存在的第七口");
        for (var mode : List.of(ChuteMode.OVERFLOW, ChuteMode.INPUT, ChuteMode.OUTPUT)) {
            helper.assertTrue(menu.clickMenuButton(player, first) && chute.chute().layout().modes().getFirst() == mode,
                "已磁化的第一个管口没有正确切换为 " + mode);
        }
        menu.setCarried(new ItemStack(Items.GOLD_INGOT, 14));
        menu.clicked(PlasticChuteMenu.FIRST_SLOT, 0, ClickType.PICKUP, player);
        helper.assertTrue(menu.getCarried().isEmpty() && chute.chute().inventory().getStackInSlot(0).getCount() == 14, "实体菜单未写入真实缓存");
        player.setPos(player.position().add(0, 12, 0));
        helper.assertTrue(!menu.stillValid(player) && !menu.clickMenuButton(player, first), "离开溜槽后仍能配置管口");
        player.setPos(chute.getBoundingBox().getCenter().add(0, 0, 2));
        chute.discard();
        helper.assertTrue(!menu.stillValid(player), "拆除溜槽后菜单仍有效");
        player.closeContainer();
        helper.succeed();
    }

    @GameTest(timeoutTicks = 20)
    @EmptyTemplate(value = "5x5x5", floor = true)
    @TestHolder(description = "背包溜槽保留物品与过滤配置，快捷移动不能装入自身，旧窗口不能改动替换后的物品")
    static void chutePortableMenu(ExtendedGameTestHelper helper) {
        var player = helper.makeTickingMockServerPlayerInLevel(GameType.SURVIVAL);
        var inventory = player.getInventory();
        var stack = MoldedPlasticDemoItemStacks.product(PlasticMaterial.ENGINEERING, MoldingProductTypes.CHUTE_ID).orElseThrow();
        PlasticItemData.setMagnetized(stack, true);
        inventory.setItem(9, stack.copyWithCount(2));
        long id = InventoryWindowSession.open(player, 0, 9);
        helper.assertTrue(id > 0 && inventory.getItem(9).getCount() == 1 && inventory.countItem(stack.getItem()) == 2,
            "开窗未单独分出一个空溜槽");
        var cycle = new InventoryChuteAction(id, -1, PlasticChuteMenu.FIRST_PORT, ClickType.PICKUP, false, ItemStack.EMPTY);
        var changed = InventoryWindowSession.useChute(player, cycle);
        helper.assertTrue(changed.contents().orElseThrow().modes().getFirst() == ChuteMode.OVERFLOW, "背包设置未写入溢流口");
        var selfMove = new InventoryChuteAction(id, ChuteContents.SLOTS + 9, 0, ClickType.QUICK_MOVE, false, ItemStack.EMPTY);
        helper.assertTrue(InventoryWindowSession.useChute(player, selfMove).contents().isEmpty(), "溜槽允许快捷放入自身");
        InventoryWindowSession.useChute(player, new InventoryChuteAction(id, -1, PlasticChuteMenu.FILTER,
            ClickType.PICKUP, false, ItemStack.EMPTY));
        InventoryWindowSession.useChute(player, new InventoryChuteAction(id, -1, 7, ClickType.PICKUP, false, ItemStack.EMPTY));
        player.containerMenu.setCarried(new ItemStack(Items.EMERALD, 12));
        var click = new InventoryChuteAction(id, 0, 0, ClickType.PICKUP, false, ItemStack.EMPTY);
        var result = InventoryWindowSession.useChute(player, click).contents().orElseThrow();
        helper.assertTrue(result.items().copyOne().getCount() == 7 && result.filters().copyOne().is(Items.EMERALD)
            && player.containerMenu.getCarried().getCount() == 5, "背包过滤或限量没有正确分配鼠标物品");
        player.containerMenu.setCarried(new ItemStack(Items.GOLD_INGOT, 12));
        var refused = InventoryWindowSession.useChute(player, click).contents().orElseThrow();
        helper.assertTrue(refused.equals(result) && player.containerMenu.getCarried().getCount() == 12,
            "超出上限的交换改写了缓存、过滤物或鼠标物品");
        InventoryWindowSession.close(player, id);
        helper.assertTrue(ChuteContents.get(inventory.getItem(9)).equals(result), "关闭随身溜槽后物品或设置丢失");
        helper.assertTrue(InventoryWindowSession.useChute(player, click).contents().isEmpty(), "已关闭的窗口仍修改了物品");
        player.containerMenu.setCarried(ItemStack.EMPTY);
        long reopened = InventoryWindowSession.open(player, 0, 9);
        var take = new InventoryChuteAction(reopened, 0, 0, ClickType.QUICK_MOVE, false, ItemStack.EMPTY);
        helper.assertTrue(InventoryWindowSession.useChute(player, take).contents().orElseThrow().items().getSlots() == 0
            && inventory.countItem(Items.EMERALD) == 7, "从重新打开的背包溜槽快捷取出物品后数量不符");
        inventory.setItem(9, new ItemStack(Items.DIAMOND));
        helper.assertTrue(InventoryWindowSession.useChute(player, take).contents().isEmpty()
            && inventory.getItem(9).is(Items.DIAMOND), "过期请求修改了替换后的物品");
        helper.succeed();
    }

    @GameTest(timeoutTicks = 20)
    @EmptyTemplate(value = "5x5x5", floor = true)
    @TestHolder(description = "随身溜槽按选中的九格拖拽均分，双击只归集缓存且保留物品栏中的同类物品")
    static void chutePortableDragAndGather(ExtendedGameTestHelper helper) {
        var player = helper.makeTickingMockServerPlayerInLevel(GameType.SURVIVAL);
        var inventory = player.getInventory();
        inventory.setItem(9, MoldedPlasticDemoItemStacks.product(PlasticMaterial.UNIVERSAL, MoldingProductTypes.CHUTE_ID).orElseThrow());
        inventory.setItem(10, new ItemStack(Items.APPLE, 9));
        long id = InventoryWindowSession.open(player, 0, 9);
        player.containerMenu.setCarried(new ItemStack(Items.APPLE, 13));
        var drag = new InventoryChuteAction(id, 0b10101, 0, ClickType.QUICK_CRAFT, false, ItemStack.EMPTY);
        var items = InventoryWindowSession.useChute(player, drag).contents().orElseThrow().items();
        var placed = items.stream().toList();
        helper.assertTrue(placed.get(0).getCount() == 4 && placed.get(2).getCount() == 4
            && placed.get(4).getCount() == 4 && player.containerMenu.getCarried().getCount() == 1,
            "拖入三个槽位后缓存或鼠标上的苹果数量有误");
        var gather = new InventoryChuteAction(id, 1, 0, ClickType.PICKUP_ALL, false, ItemStack.EMPTY);
        items = InventoryWindowSession.useChute(player, gather).contents().orElseThrow().items();
        helper.assertTrue(items.getSlots() == 0 && player.containerMenu.getCarried().getCount() == 13
            && inventory.countItem(Items.APPLE) == 9, "双击归集超出随身溜槽的九格范围或遗漏苹果");
        InventoryWindowSession.close(player, id);
        helper.succeed();
    }

    @GameTest(timeoutTicks = 20)
    @EmptyTemplate(value = "9x6x7", floor = true)
    @TestHolder(description = "塑料溜槽磁盘能向铁砧工艺溜槽和另一根塑料管复制过滤配置，保留各自的库存")
    static void chuteFilterDisk(ExtendedGameTestHelper helper) {
        final var player = helper.makeTickingMockServerPlayerInLevel(GameType.SURVIVAL);
        var chute = create(helper, MoldingChute.defaultModel(), CENTER, PlasticEntityOrientation.DEFAULT);
        var source = chute.chute().inventory();
        source.setFilterEnabled(true);
        source.setFilter(5, new ItemStack(Items.GOLD_INGOT));
        source.setSlotLimit(5, 12);
        source.setStackInSlot(5, new ItemStack(Items.GOLD_INGOT, 10));
        var disk = ModItems.DISK.asStack();
        player.setItemInHand(InteractionHand.MAIN_HAND, disk);
        chute.interact(player, InteractionHand.MAIN_HAND);

        var other = create(helper, MoldingChute.defaultModel(), CENTER.east(2), PlasticEntityOrientation.DEFAULT);
        other.interact(player, InteractionHand.MAIN_HAND);
        var target = other.chute().inventory();
        helper.assertTrue(target.isFilterEnabled() && target.getFilter(5).is(Items.GOLD_INGOT) && target.getSlotLimit(5) == 12
            && target.isEmpty() && source.getStackInSlot(5).getCount() == 10, "磁盘复制了库存或丢失过滤条件");
        helper.setBlock(CENTER.west(2), ModBlocks.CHUTE.get());
        var normal = (BaseChuteBlockEntity) Objects.requireNonNull(helper.getLevel().getBlockEntity(helper.absolutePos(CENTER.west(2))));
        var pos = normal.getBlockPos();
        var hit = new BlockHitResult(Vec3.atCenterOf(pos).relative(Direction.UP, 0.5), Direction.UP, pos, false);
        disk.useOn(new UseOnContext(player, InteractionHand.MAIN_HAND, hit));
        helper.assertTrue(normal.isFilterEnabled() && normal.getFilter(5).is(Items.GOLD_INGOT) && normal.getSlotLimit(5) == 12
            && normal.isEmpty(), "铁砧工艺溜槽无法读取塑料溜槽的磁盘配置");
        DiskItem.deleteData(disk);
        normal.setFilter(2, new ItemStack(Items.REDSTONE));
        normal.setSlotLimit(2, 9);
        disk.useOn(new UseOnContext(player, InteractionHand.MAIN_HAND, hit));
        chute.interact(player, InteractionHand.MAIN_HAND);
        helper.assertTrue(source.getFilter(2).is(Items.REDSTONE) && source.getSlotLimit(2) == 9
            && source.getStackInSlot(5).getCount() == 10,
            "塑料溜槽读取本体磁盘时丢失过滤或缓存");

        var site = helper.absolutePos(new BlockPos(3, 2, 5));
        player.setPos(Vec3.atBottomCenterOf(site.east(2)));
        player.setItemInHand(InteractionHand.OFF_HAND, disk);
        var stack = MoldedPlasticDemoItemStacks.product(PlasticMaterial.CLEAR, MoldingProductTypes.CHUTE_ID).orElseThrow();
        player.setItemInHand(InteractionHand.MAIN_HAND, stack);
        var floor = new BlockHitResult(Vec3.atBottomCenterOf(site), Direction.UP, site.below(), false);
        helper.assertTrue(stack.useOn(new UseOnContext(player, InteractionHand.MAIN_HAND, floor)).consumesAction(), "放置透明塑料溜槽失败");
        var placed = helper.getLevel().getEntitiesOfClass(UniversalPlasticEntity.class, new AABB(site),
            UniversalPlasticEntity::isMoldedChute);
        helper.assertTrue(placed.size() == 1 && placed.getFirst().chute().inventory().getFilter(2).is(Items.REDSTONE)
            && placed.getFirst().chute().inventory().getSlotLimit(2) == 9 && placed.getFirst().chute().inventory().isEmpty(),
            "放置时未从副手磁盘读取过滤配置");
        helper.succeed();
    }

    /** 用模型像素坐标指定掉落物中心，物品实体的位置在底面。 */
    private static ItemEntity dropAt(ExtendedGameTestHelper helper, UniversalPlasticEntity chute, int x, int y, int z) {
        var local = new Vec3(x, y, z).scale(1 / 16d);
        var center = chute.plasticraft$getGeometry().worldPointAt(chute.position(), chute.getOrientation(), local);
        var item = new ItemEntity(helper.getLevel(), center.x, center.y, center.z, new ItemStack(Items.COPPER_INGOT, 4));
        item.setPos(center.subtract(0, item.getBbHeight() / 2, 0));
        helper.assertTrue(helper.getLevel().addFreshEntity(item), "生成溜槽附近的铜锭失败");
        return item;
    }

    private static void tick(ExtendedGameTestHelper helper, UniversalPlasticEntity entity) {
        entity.chute().tick(helper.getLevel(), entity.plasticraft$getAnchorBlockPos());
    }

    private static BarrelBlockEntity barrel(ExtendedGameTestHelper helper, BlockPos pos) {
        helper.setBlock(pos, Blocks.BARREL);
        return (BarrelBlockEntity) Objects.requireNonNull(helper.getLevel().getBlockEntity(helper.absolutePos(pos)));
    }

    private static UniversalPlasticEntity create(
        ExtendedGameTestHelper helper, EditableMoldingModel model, BlockPos pos, PlasticEntityOrientation orientation
    ) {
        var baked = MoldingModelBaker.bake(model);
        int amount = baked.analysis().minimumMeltMillibuckets();
        var data = MoldedPlasticData.manufacture(model, baked,
            new FluidStack(PlasticraftFluids.UNIVERSAL_PLASTIC_MELT.get(), amount), amount);
        helper.assertTrue(MoldingProductTypes.isChute(data.finalType()), "有效管道未制成溜槽");
        ItemStack stack = PlasticraftBlocks.UNIVERSAL_PLASTIC.asStack();
        MoldedPlasticData.set(stack, data);
        return spawn(helper, stack, pos, orientation);
    }

    private static UniversalPlasticEntity spawn(
        ExtendedGameTestHelper helper, ItemStack stack, BlockPos pos, PlasticEntityOrientation orientation
    ) {
        var chute = new UniversalPlasticEntity(PlasticraftEntities.UNIVERSAL_PLASTIC.get(), helper.getLevel(), Vec3.ZERO,
            PlasticraftBlocks.UNIVERSAL_PLASTIC.get().defaultBlockState(), stack, orientation);
        chute.setPos(chute.plasticraft$placementPosition(helper.absolutePos(pos), orientation));
        chute.setNoGravity(true);
        helper.assertTrue(helper.getLevel().addFreshEntity(chute), "放置塑料溜槽失败");
        return chute;
    }

    private static EditableMoldingModel manifold() {
        List<MoldingElement> walls = new ArrayList<>();
        walls.add(part(0, 16, 18, 48, 32, 20));
        walls.add(part(0, 16, 28, 48, 32, 30));
        walls.add(part(0, 16, 20, 2, 32, 28));
        walls.add(part(46, 16, 20, 48, 32, 28));
        for (int y : List.of(16, 30)) {
            walls.add(part(2, y, 20, 4, y + 2, 28));
            walls.add(part(12, y, 20, 20, y + 2, 28));
            walls.add(part(28, y, 20, 36, y + 2, 28));
            walls.add(part(44, y, 20, 46, y + 2, 28));
        }
        return MoldingChute.defaultModel().withElements(walls);
    }

    private static MoldingElement part(int x, int y, int z, int endX, int endY, int endZ) {
        return MoldingElement.cube("管壁", new MoldingVec3(x, y, z), new MoldingVec3(endX, endY, endZ));
    }
}
