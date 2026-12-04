package dev.anvilcraft.plasticraft.gametest;

import com.mojang.logging.LogUtils;
import com.sun.management.ThreadMXBean;
import dev.anvilcraft.plasticraft.entity.PlasticEntityOrientation;
import dev.anvilcraft.plasticraft.entity.UniversalPlasticEntity;
import dev.anvilcraft.plasticraft.entity.physics.PlasticFaceSupport;
import dev.anvilcraft.plasticraft.entity.redstone.MoldedTrayRedstoneNetwork;
import dev.anvilcraft.plasticraft.init.block.PlasticraftBlocks;
import dev.anvilcraft.plasticraft.init.block.PlasticraftFluids;
import dev.anvilcraft.plasticraft.init.entity.PlasticraftEntities;
import dev.anvilcraft.plasticraft.molding.bake.MoldingModelBaker;
import dev.anvilcraft.plasticraft.molding.model.EditableMoldingModel;
import dev.anvilcraft.plasticraft.molding.model.MoldingElement;
import dev.anvilcraft.plasticraft.molding.model.MoldingVec3;
import dev.anvilcraft.plasticraft.molding.product.MoldedPlasticContents;
import dev.anvilcraft.plasticraft.molding.product.MoldedPlasticData;
import dev.anvilcraft.plasticraft.molding.product.MoldedTrayComponent;
import dev.anvilcraft.plasticraft.molding.type.MoldingProductTypes;
import dev.dubhe.anvilcraft.block.entity.PulseGeneratorBlockEntity;
import dev.dubhe.anvilcraft.init.block.ModBlocks;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.testframework.annotation.TestHolder;
import net.neoforged.testframework.gametest.EmptyTemplate;
import net.neoforged.testframework.gametest.ExtendedGameTestHelper;

import java.lang.management.ManagementFactory;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.function.IntUnaryOperator;

/** 测量真实世界中的支架端口与六面邻居更新。 */
public final class ServerBenchmark {
    private ServerBenchmark() {
    }

    private static boolean enabled() {
        return "1".equals(System.getenv("PLASTICRAFT_SERVER_BENCHMARK"));
    }

    private static void measure(String name, int operations, IntUnaryOperator operation, int expected) {
        boolean benchmark = enabled();
        ThreadMXBean allocation = benchmark ? ManagementFactory.getPlatformMXBean(ThreadMXBean.class) : null;
        if (benchmark) {
            if (allocation == null || !allocation.isThreadAllocatedMemorySupported()) {
                throw new GameTestAssertException("当前 JVM 不支持线程分配字节采样");
            }
            if (!allocation.isThreadAllocatedMemoryEnabled()) {
                allocation.setThreadAllocatedMemoryEnabled(true);
            }
        }
        long[] samples = new long[benchmark ? 9 : 1];
        long[] bytes = new long[samples.length];
        for (int round = benchmark ? -4 : 0; round < samples.length; round++) {
            long bytesBefore = allocation == null ? 0 : allocation.getCurrentThreadAllocatedBytes();
            long start = System.nanoTime();
            int sum = 0;
            for (int i = 0; i < operations; i++) {
                sum += operation.applyAsInt(i);
            }
            long elapsed = System.nanoTime() - start;
            long allocated = allocation == null ? 0 : allocation.getCurrentThreadAllocatedBytes() - bytesBefore;
            if (sum != expected) {
                throw new AssertionError(name + " 结果不符：" + sum + "，期望 " + expected);
            }
            if (round >= 0) {
                samples[round] = elapsed;
                bytes[round] = allocated;
            }
        }
        if (samples.length == 1) {
            return;
        }
        Arrays.sort(samples);
        Arrays.sort(bytes);
        LogUtils.getLogger().info("服务端基准 {} 每批 {} 次，中位 {} ns/op，中位线程分配 {} B/op，各批耗时 ns {}，各批分配字节 {}",
            name, operations, samples[4] / (double) operations, bytes[4] / (double) operations,
            Arrays.toString(samples), Arrays.toString(bytes));
    }

    @GameTest(timeoutTicks = 160)
    @EmptyTemplate(value = "11x8x11", floor = true)
    @TestHolder(description = "稀疏和密集支架端口只向指定方向输出")
    static void benchmarkPorts(ExtendedGameTestHelper helper) {
        BlockPos occupied = new BlockPos(4, 4, 3);
        ServerLevel level = helper.getLevel();
        BlockPos source = helper.absolutePos(occupied);
        int operations = enabled() ? 8192 : 2;
        measure("无塑料源格", operations,
            i -> MoldedTrayRedstoneNetwork.weakSignal(level, source, Direction.NORTH), 0);
        var hosts = new ArrayList<UniversalPlasticEntity>();
        var stack = poweredTray();
        try {
            for (int count : List.of(1, enabled() ? 64 : 2)) {
                for (int index = hosts.size(); index < count; index++) {
                    BlockPos pos = index == 0 ? occupied : new BlockPos(1 + index % 8, 6, 1 + index / 8);
                    var host = spawn(helper, pos, stack.copy(), true);
                    hosts.add(host);
                    host.getMoldedTrayRuntime().tick();
                }
                measure("端口混合命中/错向 " + count, operations,
                    i -> MoldedTrayRedstoneNetwork.weakSignal(level, source,
                        (i & 1) == 0 ? Direction.NORTH : Direction.WEST), operations / 2 * 15);
            }
        } catch (RuntimeException | Error failure) {
            removeTrays(hosts);
            throw failure;
        }
        if (enabled()) {
            helper.runAfterDelay(1, () -> measureServerTick(helper, source, hosts, 0, -1, new long[80]));
        } else {
            removeTrays(hosts);
            helper.succeed();
        }
    }

    private static void measureServerTick(
        ExtendedGameTestHelper helper, BlockPos source, List<UniversalPlasticEntity> hosts,
        int step, int previousTick, long[] samples
    ) {
        var level = helper.getLevel();
        var server = level.getServer();
        int tick = server.getTickCount();
        int warmup = 32;
        int operations = 8192;
        try {
            if (step > 0 && tick != previousTick + 1) {
                throw new GameTestAssertException("整 tick 采样跳过了服务端 tick：" + previousTick + " 到 " + tick);
            }
            if (step > warmup) {
                // 服务端在 tick 末尾发布耗时，因此读取上一次负载所在的环形槽位。
                long[] history = server.getTickTimesNanos();
                long elapsed = history[Math.floorMod(previousTick, history.length)];
                if (elapsed <= 0) {
                    throw new GameTestAssertException("上一服务端 tick 的整 tick 用时缺失：" + previousTick);
                }
                samples[step - warmup - 1] = elapsed;
            }
            if (step == warmup + samples.length) {
                Arrays.sort(samples);
                int middle = samples.length / 2;
                double medianMs = (samples[(samples.length - 1) / 2] + samples[middle]) / 2_000_000d;
                double p95Ms = samples[(int) Math.ceil(samples.length * 0.95) - 1] / 1_000_000d;
                LogUtils.getLogger().info("服务端整 tick 基准：{} 托盘，单源格每 tick {} 次正向/错向各半查询，"
                        + "预热 {} tick，实测 tick {} 至 {} 共 {} tick，p50 {} ms，p95 {} ms",
                    hosts.size(), operations, warmup, tick - samples.length, previousTick, samples.length, medianMs, p95Ms);
                removeTrays(hosts);
                helper.succeed();
                return;
            }
            int total = 0;
            for (int i = 0; i < operations; i++) {
                total += MoldedTrayRedstoneNetwork.weakSignal(level, source, (i & 1) == 0 ? Direction.NORTH : Direction.WEST);
            }
            if (total != operations / 2 * 15) {
                throw new GameTestAssertException("整 tick 查询负载输出错误：" + total);
            }
            helper.runAfterDelay(1, () -> measureServerTick(helper, source, hosts, step + 1, tick, samples));
        } catch (RuntimeException | Error failure) {
            removeTrays(hosts);
            throw failure;
        }
    }

    private static void removeTrays(List<UniversalPlasticEntity> hosts) {
        for (var host : hosts) {
            MoldedTrayRedstoneNetwork.remove(host);
            host.discard();
        }
    }

    @GameTest(timeoutTicks = 20)
    @EmptyTemplate(value = "11x7x11", floor = true)
    @TestHolder(description = "连续跨格时登记新位置并撤销旧位置的六面支撑")
    static void benchmarkMovingSupport(ExtendedGameTestHelper helper) {
        BlockPos center = new BlockPos(4, 3, 4);
        BlockPos first = helper.absolutePos(center);
        BlockPos second = first.east();
        var level = helper.getLevel();
        var support = spawn(helper, center, PlasticraftBlocks.UNIVERSAL_PLASTIC.asStack(), false);
        Vec3 start = support.position();
        Vec3 end = start.add(1, 0, 0);
        int operations = enabled() ? 512 : 2;
        try {
            for (boolean withWire : List.of(false, true)) {
                if (withWire) {
                    for (BlockPos pos : List.of(first.north(), second.north())) {
                        level.setBlockAndUpdate(pos.below(), Blocks.STONE.defaultBlockState());
                        level.setBlockAndUpdate(pos, Blocks.REDSTONE_WIRE.defaultBlockState());
                    }
                }
                measure("六面支撑连续跨格，邻格红石线 " + withWire, operations, i -> {
                    boolean moved = (i & 1) == 0;
                    support.setPos(moved ? end : start);
                    return PlasticFaceSupport.hasAll(level, moved ? second : first)
                        && !PlasticFaceSupport.hasAll(level, moved ? first : second) ? 1 : 0;
                }, operations);
            }
        } finally {
            support.discard();
            for (BlockPos pos : List.of(first.north(), second.north())) {
                level.removeBlock(pos, false);
                level.removeBlock(pos.below(), false);
            }
        }
        helper.succeed();
    }

    private static UniversalPlasticEntity spawn(ExtendedGameTestHelper helper, BlockPos pos, ItemStack stack, boolean tray) {
        var orientation = PlasticEntityOrientation.DEFAULT;
        var worldPos = helper.absolutePos(pos);
        var entity = new UniversalPlasticEntity(PlasticraftEntities.UNIVERSAL_PLASTIC.get(), helper.getLevel(),
            Vec3.atBottomCenterOf(worldPos), PlasticraftBlocks.UNIVERSAL_PLASTIC.getDefaultState(), stack, orientation);
        if (tray) {
            entity.setPos(entity.plasticraft$placementPosition(worldPos, orientation));
            entity.setStartPos(entity.blockPosition());
        }
        entity.setNoGravity(true);
        if (!helper.getLevel().addFreshEntity(entity)) {
            throw new GameTestAssertException("未能生成基准用塑料实体");
        }
        return entity;
    }

    private static ItemStack poweredTray() {
        var body = MoldingElement.cube("Body", new MoldingVec3(16, 0, 16), new MoldingVec3(32, 4, 32));
        var model = new EditableMoldingModel(EditableMoldingModel.CURRENT_FORMAT_VERSION, "Tray regression model",
            MoldingProductTypes.TRAY_ID, List.of(body), List.of());
        var baked = MoldingModelBaker.bake(model);
        int melt = baked.analysis().minimumMeltMillibuckets();
        var fluid = new FluidStack(PlasticraftFluids.UNIVERSAL_PLASTIC_MELT.get(), melt);
        var data = MoldedPlasticData.manufacture(model, baked, fluid, melt);
        if (!MoldingProductTypes.TRAY_ID.equals(data.finalType())) {
            throw new GameTestAssertException("基准用模型未生成支架");
        }
        var settings = new CompoundTag();
        settings.putByte("StartMode", PulseGeneratorBlockEntity.Mode.RISING_EDGE.index());
        settings.putBoolean("OutputMode", true);
        settings.putBoolean("Inputting", false);
        settings.putInt("WaitingTime", 0);
        settings.putInt("SignalDuration", 160);
        var tag = new CompoundTag();
        tag.put("ExtraData", settings);
        var pulse = ModBlocks.PULSE_GENERATOR.get();
        var state = pulse.defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.NORTH)
            .setValue(BlockStateProperties.POWERED, false);
        var component = new MoldedTrayComponent(new ItemStack(pulse), state, tag, 0, List.of());
        var stack = PlasticraftBlocks.UNIVERSAL_PLASTIC.asStack();
        var contents = MoldedPlasticContents.EMPTY.withTrayComponent(Optional.of(component));
        MoldedPlasticData.set(stack, data.withContents(contents));
        return stack;
    }
}
