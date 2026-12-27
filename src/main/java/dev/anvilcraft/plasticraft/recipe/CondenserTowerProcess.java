package dev.anvilcraft.plasticraft.recipe;

import dev.anvilcraft.lib.v2.recipe.cache.BlockCache;
import dev.anvilcraft.lib.v2.util.predicate.ChanceItemStack;
import dev.anvilcraft.lib.v2.util.predicate.ItemIngredientPredicate;
import dev.anvilcraft.plasticraft.AnvilcraftPlasticraft;
import dev.anvilcraft.plasticraft.block.CondenserTowerBlock;
import dev.anvilcraft.plasticraft.block.entity.BondedEntityBlockEntity;
import dev.anvilcraft.plasticraft.block.entity.CondenserTowerBlockEntity;
import dev.anvilcraft.plasticraft.entity.PlasticCauldron;
import dev.anvilcraft.plasticraft.entity.PlasticCauldrons;
import dev.anvilcraft.plasticraft.init.PlasticraftParticles;
import dev.anvilcraft.plasticraft.init.PlasticraftRecipeTypes;
import dev.anvilcraft.plasticraft.init.block.PlasticraftFluids;
import dev.anvilcraft.plasticraft.particle.DynamicFluidVaporParticleOptions;
import dev.anvilcraft.plasticraft.vapor.IVaporConsumer;
import dev.anvilcraft.plasticraft.vapor.LargeCauldronVaporHost;
import dev.anvilcraft.plasticraft.vapor.VaporAction;
import dev.anvilcraft.plasticraft.vapor.VaporStack;
import dev.anvilcraft.plasticraft.vapor.VaporizationContext;
import dev.anvilcraft.plasticraft.vapor.VaporizationManager;
import dev.anvilcraft.plasticraft.vapor.event.LargeCauldronProcessEvent;
import dev.dubhe.anvilcraft.AnvilCraft;
import dev.dubhe.anvilcraft.api.block.IIgnitableCauldron;
import dev.dubhe.anvilcraft.api.event.LargeCauldronEvent;
import dev.dubhe.anvilcraft.api.fluid.LargeCauldronFluidHandler;
import dev.dubhe.anvilcraft.api.fluid.network.FluidContainerLookup;
import dev.dubhe.anvilcraft.api.itemhandler.ItemHandlerUtil;
import dev.dubhe.anvilcraft.block.LargeCauldronBlock;
import dev.dubhe.anvilcraft.block.Layered4LevelCauldronBlock;
import dev.dubhe.anvilcraft.block.entity.FishTankBlockEntity;
import dev.dubhe.anvilcraft.block.entity.LargeCauldronBlockEntity;
import dev.dubhe.anvilcraft.block.entity.PlasmaJetsBlockEntity;
import dev.dubhe.anvilcraft.block.state.Cube3x3PartHalf;
import dev.dubhe.anvilcraft.init.block.ModBlocks;
import dev.dubhe.anvilcraft.init.block.ModFluidTags;
import dev.dubhe.anvilcraft.init.block.ModFluids;
import dev.dubhe.anvilcraft.init.item.ModItems;
import dev.dubhe.anvilcraft.init.recipe.ModRecipeTypes;
import dev.dubhe.anvilcraft.recipe.anvil.outcome.RoyalPreferenceOutcome;
import dev.dubhe.anvilcraft.recipe.anvil.wrap.SuperHeatingRecipe;
import dev.dubhe.anvilcraft.recipe.component.HasCauldronSimple;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.BlastingRecipe;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.item.crafting.SingleRecipeInput;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.items.IItemHandler;
import net.neoforged.neoforge.items.ItemHandlerHelper;
import net.neoforged.neoforge.items.ItemStackHandler;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;

/** 等离子喷流对容器的气化、持续加工，以及冷凝塔堆叠识别。 */
public final class CondenserTowerProcess {
    public static final int VAPORIZATION_PER_JET = 5;
    public static final int ENHANCED_VAPORIZATION_PER_JET = 50;
    public static final int MAX_PRODUCTIVE_TOWERS = 5;
    public static final int CONDENSATION_RATE = 50;
    private static final String ACTIVE_BACKPRESSURE = "anvilcraftplasticraft_active_backpressure";
    private static final double LARGE_CAULDRON_MIN_Y = -0.5D + 0.001D;
    private static final double LARGE_CAULDRON_MAX_Y = 1.75D - 0.001D;
    private static final double LARGE_CAULDRON_CONTENT_HEIGHT = 2.25D;
    private static final double LARGE_CAULDRON_VAPOR_HALF_WIDTH = 1.15D;
    private static final double PRESSURIZED_VAPOR_HALF_WIDTH = 0.92D;
    private static final int PRESSURIZED_VAPOR_GRID_SIZE = 3;
    private static final double SMALL_CONTAINER_VAPOR_HALF_WIDTH = 0.11D;
    private CondenserTowerProcess() {
    }

    /** 供测试使用的完整大锅处理入口；运行时由 {@link LargeCauldronEvent.ServerTick} 触发。 */
    public static void tickLargeCauldron(ServerLevel level, LargeCauldronBlockEntity cauldron) {
        VaporizationManager.tick(level, new LargeCauldronVaporHost(cauldron));
    }

    /** 在通用气化事务前处理喷流配方，在事务后推进冷凝。 */
    public static void onLargeCauldronProcess(LargeCauldronProcessEvent event) {
        VaporizationContext context = event.context();
        if (event.phase() == LargeCauldronProcessEvent.Phase.BEFORE_VAPORIZATION) {
            // 先处理已有缓存，避免可冷凝的气体在新蒸汽到达时被误判为溢流。
            processBufferedGas(context);
            int jets = countJetsBelow(context.level(), context.cauldronPos());
            if (LargeCauldronVaporHost.unwrap(context.cauldron()) instanceof LargeCauldronBlockEntity cauldron) {
                boolean backpressured = isBackpressured(context);
                CompoundTag persistentData = cauldron.getPersistentData();
                boolean activeBackpressure = persistentData.getBoolean(ACTIVE_BACKPRESSURE);
                if (backpressured && (jets > 0 || activeBackpressure)) {
                    if (!activeBackpressure) {
                        persistentData.putBoolean(ACTIVE_BACKPRESSURE, true);
                        cauldron.setChanged();
                    }
                    emitPressurizedVaporParticles(context.level(), cauldron, context.topFluid());
                    extinguishJetsBelow(context.level(), context.cauldronPos());
                    return;
                }
                if (activeBackpressure) {
                    persistentData.remove(ACTIVE_BACKPRESSURE);
                    cauldron.setChanged();
                }
                if (jets > 0) {
                    processLargeRecipes(context.level(), cauldron, jets);
                }
            }
        } else {
            // 封顶时，新入塔的余气可以与上刻不足一批的缓存合并。
            processBufferedGas(context);
        }
    }

    /** 普通炼药锅、鱼缸和实体锅只气化，不接入冷凝塔。 */
    public static void tickSmallContainerAboveJet(ServerLevel level, BlockPos jetPos) {
        BlockPos targetPos = jetPos.above();
        BlockState targetState = level.getBlockState(targetPos);
        if (targetState.getBlock() instanceof LargeCauldronBlock
            || targetState.getBlock() instanceof CondenserTowerBlock) {
            return;
        }
        int vaporizationRate = vaporizationRateAt(level, jetPos);

        FluidContainerLookup.Result endpoint = FluidContainerLookup.find(level, targetPos, null);
        boolean bondedCauldron = level.getBlockEntity(targetPos) instanceof BondedEntityBlockEntity bonded
            && bonded.isInitialized()
            && bonded.isPlastic()
            && PlasticCauldrons.isCauldron(bonded.getOrCreateRenderEntity());
        if (endpoint != null && (endpoint.cauldron() || PlasticCauldrons.isCauldron(endpoint.entity())
            || bondedCauldron)) {
            FluidStack stored = findVaporizableFluid(endpoint.handler());
            if (!stored.isEmpty()) {
                FluidStack request = stored.copyWithAmount(Math.min(vaporizationRate, stored.getAmount()));
                FluidStack drained = endpoint.handler().drain(request, IFluidHandler.FluidAction.EXECUTE);
                if (!drained.isEmpty()) {
                    emitSmallContainerVaporParticles(
                        level,
                        smallContainerSurface(level, targetPos, endpoint),
                        drained.getAmount(),
                        drained
                    );
                    return;
                }
            }
        }

        if (!(targetState.getBlock() instanceof IIgnitableCauldron cauldron)) return;
        BlockCache cache = new BlockCache(level);
        Fluid fluid = cauldron.getFluid(cache, targetPos);
        if (!fluid.builtInRegistryHolder().is(ModFluidTags.OIL)) return;
        int consumedAmount = 250 * AnvilCraft.CONFIG.machines.plasmaJets.cauldronConsumeAmount;
        int interval = Math.max(1, Math.ceilDiv(consumedAmount, vaporizationRate));
        if (Math.floorMod(level.getGameTime() + targetPos.asLong(), interval) != 0) return;
        if (cauldron.consumeOnce(cache, targetPos, false).isPresent()) {
            cache.accept();
            emitSmallContainerVaporParticles(
                level,
                ordinaryCauldronSurface(targetPos, targetState),
                vaporizationRate,
                new FluidStack(fluid, consumedAmount)
            );
        }
    }

    public static boolean isPlasmaPassThrough(BlockState state) {
        return state.getBlock() instanceof LargeCauldronBlock
            || state.getBlock() instanceof CondenserTowerBlock;
    }

    public static List<CondenserTowerBlockEntity> findProductiveTowers(Level level, BlockPos cauldronMain) {
        List<CondenserTowerBlockEntity> towers = new ArrayList<>(MAX_PRODUCTIVE_TOWERS);
        BlockPos towerMain = cauldronMain.above(3);
        for (int layer = 0; layer < MAX_PRODUCTIVE_TOWERS; layer++, towerMain = towerMain.above(3)) {
            BlockState state = level.getBlockState(towerMain);
            boolean firstTowerAligned = layer != 0
                || state.hasProperty(CondenserTowerBlock.SEALED) && state.getValue(CondenserTowerBlock.SEALED)
                || CondenserTowerBlock.isAlignedWithLargeCauldron(level, towerMain.below());
            if (!(state.getBlock() instanceof CondenserTowerBlock)
                || !state.hasProperty(CondenserTowerBlock.HALF)
                || state.getValue(CondenserTowerBlock.HALF) != Cube3x3PartHalf.MID_CENTER
                || !firstTowerAligned) {
                break;
            }
            if (!(level.getBlockEntity(towerMain) instanceof CondenserTowerBlockEntity tower)
                || !tower.isMainPart()) break;
            towers.add(tower);
        }
        return List.copyOf(towers);
    }

    public static int countJetsBelow(Level level, BlockPos cauldronMain) {
        int jets = 0;
        BlockPos center = cauldronMain.below(2);
        for (int x = -1; x <= 1; x++) {
            for (int z = -1; z <= 1; z++) {
                if (level.getBlockState(center.offset(x, 0, z)).is(ModBlocks.PLASMA_JETS)) jets++;
            }
        }
        return jets;
    }

    public static int getVaporizationRateBelow(Level level, BlockPos cauldronMain) {
        int rate = 0;
        BlockPos center = cauldronMain.below(2);
        for (int x = -1; x <= 1; x++) {
            for (int z = -1; z <= 1; z++) {
                BlockPos jetPos = center.offset(x, 0, z);
                if (level.getBlockState(jetPos).is(ModBlocks.PLASMA_JETS)) {
                    rate += vaporizationRateAt(level, jetPos);
                }
            }
        }
        return rate;
    }

    private static int vaporizationRateAt(Level level, BlockPos jetPos) {
        return level.getBlockEntity(jetPos) instanceof PlasmaJetsBlockEntity jet
            && EnhancedPlasmaJets.isEnhanced(jet)
            ? ENHANCED_VAPORIZATION_PER_JET
            : VAPORIZATION_PER_JET;
    }

    public static int receiveVapor(
        CondenserTowerBlockEntity entryTower,
        VaporStack vapor,
        VaporAction action,
        VaporizationContext context
    ) {
        if (vapor.isEmpty()) {
            return 0;
        }
        List<CondenserTowerBlockEntity> towers = findProductiveTowers(context.level(), context.cauldronPos());
        if (towers.isEmpty()) {
            towers = List.of(entryTower);
        }
        if (!isOutletBlocked(context.level(), towerOutlet(context, towers))) {
            return condense(context.level(), towers, 0, vapor, action);
        }
        if (hasBlockedTower(context.level(), towers)) {
            return 0;
        }
        // 封顶分馏按各层配方份额分配整轮和余量，避免多喷流产生的余气全部留在首层。
        int[] shares = new int[towers.size()];
        int round = 0;
        for (int i = 0; i < towers.size(); i++) {
            var recipe = findCondenserRecipe(context.level(), vapor.type(), i + 1).orElse(null);
            if (recipe != null) {
                shares[i] = recipe.consume();
                round += shares[i];
            }
        }
        if (round == 0) {
            shares[0] = 1;
            round = 1;
        }
        // 各层能容纳的连续进气量取最小值，保证执行时按模拟所报的缩减量仍能分配到相同塔层。
        int accepted = vapor.amount();
        int offset = 0;
        for (int i = 0; i < towers.size(); i++) {
            if (shares[i] > 0) {
                int space = CondenserTowerBlockEntity.CAPACITY - towers.get(i).getGasAmount();
                long limit = (long) (space / shares[i]) * round + offset + space % shares[i];
                accepted = (int) Math.min(accepted, limit);
                offset += shares[i];
            }
        }
        if (action == VaporAction.EXECUTE) {
            int tail = accepted % round;
            for (int i = 0; i < towers.size(); i++) {
                int extra = Math.min(tail, shares[i]);
                int amount = accepted / round * shares[i] + extra;
                if (amount > 0) {
                    towers.get(i).collectGas(vapor.type(), amount);
                }
                tail -= extra;
            }
        }
        return accepted;
    }

    /** 开放锅口的九个排气位置共用一份流量和一个范围，中心封住时取最近的开放格。 */
    public static void releaseEscapingVapor(VaporizationContext context, VaporStack vapor, FluidStack sourceFluid) {
        if (vapor.isEmpty()) {
            return;
        }
        var towers = findProductiveTowers(context.level(), context.cauldronPos());
        List<BlockPos> outlets = openVaporOutlets(context, towers);
        var type = CondenserGas.canonicalize(vapor.type());
        if (outlets.isEmpty() || type == null) {
            return;
        }
        BlockPos center = towerOutlet(context, towers);
        if (!outlets.contains(center)) {
            center = outlets.stream().min(Comparator.comparingDouble(center::distSqr)).orElseThrow();
        }
        var environment = GasEnvironment.of(type);
        if (environment != null) {
            EscapingVaporEffects.release(context.level(), context.cauldronPos(), center, environment, vapor.amount());
        }
        if (!towers.isEmpty()) {
            emitTowerVaporParticles(context.level(), center, type, sourceFluid, vapor.amount());
        }
    }

    private static BlockPos towerOutlet(
        VaporizationContext context,
        List<CondenserTowerBlockEntity> towers
    ) {
        return towers.isEmpty() ? context.outletPos() : towers.getLast().getBlockPos().above(2);
    }

    public static boolean isTowerStackSealed(VaporizationContext context) {
        List<CondenserTowerBlockEntity> towers = findProductiveTowers(
            context.level(),
            context.cauldronPos()
        );
        if (towers.isEmpty()) return false;
        return isOutletBlocked(context.level(), towerOutlet(context, towers));
    }

    public static boolean isPhysicalOutletBlocked(VaporizationContext context) {
        return openVaporOutlets(context).isEmpty();
    }

    private static List<BlockPos> openVaporOutlets(VaporizationContext context) {
        List<CondenserTowerBlockEntity> towers = findProductiveTowers(
            context.level(),
            context.cauldronPos()
        );
        return openVaporOutlets(context, towers);
    }

    private static List<BlockPos> openVaporOutlets(VaporizationContext context, List<CondenserTowerBlockEntity> towers) {
        if (!towers.isEmpty()) {
            BlockPos outlet = towerOutlet(context, towers);
            return isOutletBlocked(context.level(), outlet) ? List.of() : List.of(outlet);
        }

        List<BlockPos> outlets = new ArrayList<>(9);
        BlockPos center = context.outletPos();
        for (int x = -1; x <= 1; x++) {
            for (int z = -1; z <= 1; z++) {
                BlockPos outlet = center.offset(x, 0, z);
                if (!isOutletBlocked(context.level(), outlet)) outlets.add(outlet.immutable());
            }
        }
        return List.copyOf(outlets);
    }

    private static boolean isOutletBlocked(Level level, BlockPos outlet) {
        return level.getBlockState(outlet).isCollisionShapeFullBlock(level, outlet);
    }

    private static boolean isBackpressured(VaporizationContext context) {
        if (context.topFluid().isEmpty()) return false;
        IVaporConsumer consumer = VaporizationManager.findConsumer(context);
        if (consumer == null) return isPhysicalOutletBlocked(context);
        if (!consumer.sealsOutlet(context)) return false;
        List<CondenserTowerBlockEntity> towers = findProductiveTowers(context.level(), context.cauldronPos());
        return hasBlockedTower(context.level(), towers);
    }

    private static boolean hasBlockedTower(ServerLevel level, List<CondenserTowerBlockEntity> towers) {
        for (int index = 0; index < towers.size(); index++) {
            var tower = towers.get(index);
            if (tower.getGasAmount() < CondenserTowerBlockEntity.CAPACITY) {
                continue;
            }
            boolean canCondense = false;
            for (VaporStack gas : tower.getStoredGases()) {
                var recipe = findCondenserRecipe(level, gas.type(), index + 1).orElse(null);
                if (recipe == null || gas.amount() < recipe.consume()) {
                    continue;
                }
                Fluid output = BuiltInRegistries.FLUID.get(recipe.fluid());
                if (output == null || output == Fluids.EMPTY) {
                    continue;
                }
                if (spaceFor(tower, output, recipe.produce()) == recipe.produce()) {
                    canCondense = true;
                    break;
                }
            }
            if (!canCondense) {
                return true;
            }
        }
        return false;
    }

    private static void extinguishJetsBelow(ServerLevel level, BlockPos cauldronMain) {
        BlockPos center = cauldronMain.below(2);
        for (int x = -1; x <= 1; x++) {
            for (int z = -1; z <= 1; z++) {
                BlockPos jetPos = center.offset(x, 0, z);
                if (level.getBlockState(jetPos).is(ModBlocks.PLASMA_JETS)) {
                    level.removeBlock(jetPos, false);
                }
            }
        }
    }

    private static void processBufferedGas(VaporizationContext context) {
        var level = context.level();
        var towers = findProductiveTowers(level, context.cauldronPos());
        if (towers.isEmpty()) {
            return;
        }
        boolean sealed = isOutletBlocked(level, towerOutlet(context, towers));
        for (int index = 0; index < towers.size(); index++) {
            var tower = towers.get(index);
            if (tower.getGasAmount() == 0) {
                continue;
            }
            for (var gas : tower.getStoredGases()) {
                // 封顶时各层独立保压，不能让上层抽空已堵塞的中间层。
                var path = sealed ? towers.subList(0, index + 1) : towers;
                int condensed = condense(level, path, index, gas, VaporAction.EXECUTE);
                tower.drainGas(gas.type(), sealed ? condensed : gas.amount());
                if (!sealed && condensed < gas.amount()) {
                    releaseEscapingVapor(context, gas.withAmount(gas.amount() - condensed), FluidStack.EMPTY);
                }
            }
        }
    }

    // 模拟与执行使用相同的整批判定。液槽已满的层让余气继续上行，开口塔不占用气体缓存。
    private static int condense(
        ServerLevel level,
        List<CondenserTowerBlockEntity> towers,
        int start,
        VaporStack vapor,
        VaporAction action
    ) {
        int remaining = vapor.amount();
        long time = level.getGameTime();
        boolean fractionating = CondenserGas.GASEOUS_OIL.equals(CondenserGas.canonicalize(vapor.type()));
        for (int index = start; index < towers.size() && remaining > 0; index++) {
            var recipe = findCondenserRecipe(level, vapor.type(), index + 1).orElse(null);
            if (recipe == null) {
                continue;
            }
            var tower = towers.get(index);
            int layerLimit = index == 0 ? CONDENSATION_RATE : Integer.MAX_VALUE;
            int limit = tower.remainingCondensation(time, layerLimit, fractionating ? recipe.consume() : Integer.MAX_VALUE);
            int batches = Math.min(remaining, limit) / recipe.consume();
            Fluid fluid = BuiltInRegistries.FLUID.get(recipe.fluid());
            if (batches == 0 || fluid == null || fluid == Fluids.EMPTY) {
                continue;
            }
            int requested = (int) Math.min(Integer.MAX_VALUE, (long) batches * recipe.produce());
            int produced = spaceFor(tower, fluid, requested) / recipe.produce() * recipe.produce();
            if (produced == 0) {
                continue;
            }
            int consumed = produced / recipe.produce() * recipe.consume();
            if (action == VaporAction.EXECUTE) {
                if (tower.collect(new FluidStack(fluid, produced)) != produced) {
                    throw new IllegalStateException("冷凝液模拟与写入量不一致，塔位置 " + tower.getBlockPos());
                }
                tower.recordCondensation(time, consumed, fractionating);
            }
            remaining -= consumed;
        }
        return vapor.amount() - remaining;
    }

    private static int spaceFor(CondenserTowerBlockEntity tower, Fluid fluid, int amount) {
        return tower.getFluidHandler().fill(new FluidStack(fluid, amount), IFluidHandler.FluidAction.SIMULATE);
    }

    private static Optional<CondenserRecipe> findCondenserRecipe(
        ServerLevel level,
        ResourceLocation gas,
        int towerLevel
    ) {
        return level.getRecipeManager().getAllRecipesFor(PlasticraftRecipeTypes.CONDENSER_TYPE.get()).stream()
            .filter(holder -> holder.value().towerLevel() == towerLevel)
            .filter(holder -> holder.value().gas().equals(CondenserGas.canonicalize(gas)))
            .sorted(Comparator.comparing(holder -> holder.id().toString()))
            .map(RecipeHolder::value)
            .findFirst();
    }

    private static void processLargeRecipes(
        ServerLevel level,
        LargeCauldronBlockEntity cauldron,
        int jets
    ) {
        IItemHandler input = cauldron.getInputHandler();
        IItemHandler output = cauldron.getOutputHandler();
        List<RecipeHolder<PlasmaJetBlastingRecipe>> plasmaRecipes = new ArrayList<>(
            level.getRecipeManager().getAllRecipesFor(
                PlasticraftRecipeTypes.PLASMA_JET_BLASTING_TYPE.get()
            )
        );
        plasmaRecipes.sort(Comparator.comparingInt(
            (RecipeHolder<PlasmaJetBlastingRecipe> holder) -> holder.value().priority()
        ).reversed());
        List<RecipeHolder<SuperHeatingRecipe>> superHeatingRecipes = new ArrayList<>(
            level.getRecipeManager().getAllRecipesFor(
                ModRecipeTypes.SUPER_HEATING_TYPE.get()
            )
        );
        superHeatingRecipes.sort(Comparator.comparingInt(
            (RecipeHolder<SuperHeatingRecipe> holder) -> holder.value().priority()
        ).reversed());
        // 每条喷流每 tick 至多推进一次配方，避免单条喷流瞬间清空整个输入栏。
        for (int operation = 0; operation < jets; operation++) {
            if (processPlasmaRecipe(level, cauldron, input, output, plasmaRecipes)) continue;
            if (processSuperHeatingItemRecipe(level, cauldron, input, output, superHeatingRecipes)) continue;
            if (processVanillaItemRecipe(level, input, output)) continue;
            break;
        }
    }

    private static boolean processPlasmaRecipe(
        ServerLevel level,
        LargeCauldronBlockEntity cauldron,
        IItemHandler input,
        IItemHandler output,
        List<RecipeHolder<PlasmaJetBlastingRecipe>> recipes
    ) {
        for (RecipeHolder<PlasmaJetBlastingRecipe> holder : recipes) {
            PlasmaJetBlastingRecipe recipe = holder.value();
            if (isDirectVaporizationRecipe(recipe)) continue;
            if (applyProcess(level, cauldron, input, output,
                new ItemProcessDefinition(
                    recipe.getInputItems(),
                    recipe.getResultItems(),
                    recipe.getHasCauldron(),
                    recipe.gasOutput(),
                    false
                ))) {
                return true;
            }
        }
        return false;
    }

    private static boolean processSuperHeatingItemRecipe(
        ServerLevel level,
        LargeCauldronBlockEntity cauldron,
        IItemHandler input,
        IItemHandler output,
        List<RecipeHolder<SuperHeatingRecipe>> recipes
    ) {
        for (RecipeHolder<SuperHeatingRecipe> holder : recipes) {
            SuperHeatingRecipe recipe = holder.value();
            if (recipe.getInputItems().isEmpty()) continue;
            if (applyProcess(level, cauldron, input, output,
                new ItemProcessDefinition(
                    recipe.getInputItems(),
                    recipe.getResultItems(),
                    recipe.getHasCauldron(),
                    Optional.empty(),
                    recipe.isHasRoyalPreference() && hasRoyalPreferredInput(level, input)
                ))) {
                return true;
            }
        }
        return false;
    }

    private static boolean processVanillaItemRecipe(
        ServerLevel level,
        IItemHandler input,
        IItemHandler output
    ) {
        for (int slot = 0; slot < input.getSlots(); slot++) {
            ItemStack stack = input.getStackInSlot(slot);
            if (stack.isEmpty()) continue;
            ItemStack result = findVanillaBlastingResult(level, stack);
            if (result.isEmpty()) result = findVanillaSmeltingResult(level, stack);
            if (result.isEmpty()) continue;
            if (!ItemHandlerUtil.insertItem(output, result.copy(), true).isEmpty()) continue;
            input.extractItem(slot, 1, false);
            ItemHandlerUtil.insertItem(output, result.copy(), false);
            return true;
        }
        return false;
    }

    private static boolean applyProcess(
        ServerLevel level,
        LargeCauldronBlockEntity cauldron,
        IItemHandler input,
        IItemHandler output,
        ItemProcessDefinition definition
    ) {
        List<MatchedItem> matched = matchItems(input, definition.items());
        if (matched == null) return false;

        FluidStack fluidInput = resolveFluidInput(cauldron, definition.cauldron());
        if (definition.hasFluidInput() && fluidInput == null) return false;
        FluidStack vaporParticleFluid = fluidInput == null
            ? FluidStack.EMPTY
            : fluidInput.copyWithAmount(1);

        List<ItemStack> results = new ArrayList<>();
        for (ChanceItemStack chance : definition.results()) {
            ItemStack result = chance.getResult(level);
            if (result.isEmpty()) continue;
            results.add(result);
            if (definition.royalPreferenceBonus() && isRoyalSteel(result)) results.add(result.copy());
        }
        PlasmaJetBlastingRecipe.GasOutput gasOutput = definition.gas().orElse(null);
        List<FluidStack> fluidOutputs = definition.cauldron().transforms();
        VaporizationContext vaporContext = null;
        VaporStack vaporOutput = null;
        int gasAmount = 0;
        int acceptedVapor = 0;
        boolean sealedOutlet = false;
        if (gasOutput != null) {
            ResourceLocation vaporType = CondenserGas.canonicalize(gasOutput.id());
            if (vaporType == null || !CondenserGas.isGas(vaporType)) return false;
            gasAmount = gasOutput.amount();
            vaporContext = new VaporizationContext(level, new LargeCauldronVaporHost(cauldron));
            vaporOutput = new VaporStack(vaporType, gasAmount);
            IVaporConsumer consumer = VaporizationManager.findConsumer(vaporContext);
            if (consumer != null) {
                acceptedVapor = Math.clamp(
                    consumer.receiveVapor(vaporOutput, VaporAction.SIMULATE, vaporContext),
                    0,
                    gasAmount
                );
                if (gasAmount > consumer.intakeLimit(vaporContext)) {
                    return false;
                }
                sealedOutlet = consumer.sealsOutlet(vaporContext);
                if (sealedOutlet && acceptedVapor != gasAmount) {
                    return false;
                }
            } else if (isPhysicalOutletBlocked(vaporContext)) {
                return false;
            }
        }
        if (!fluidOutputs.isEmpty() && !canApplyFluidTransforms(
            cauldron,
            fluidInput,
            definition.cauldron().consume(),
            fluidOutputs
        )) {
            return false;
        }
        if (definition.results().isEmpty() && !definition.hasFluidOutput()) return false;
        if (!canInsertAll(output, results)) return false;

        for (MatchedItem item : matched) input.extractItem(item.slot(), item.amount(), false);
        if (fluidInput != null && definition.cauldron().consume() > 0) {
            FluidStack drained = cauldron.getFluids().drainStoredFluid(
                fluidInput.copyWithAmount(definition.cauldron().consume()),
                IFluidHandler.FluidAction.EXECUTE
            );
            if (drained.getAmount() != definition.cauldron().consume()) return false;
        }
        for (ItemStack result : results) {
            ItemHandlerHelper.insertItemStacked(output, result.copy(), false);
        }
        if (gasOutput != null) {
            emitLargeCauldronVaporParticles(
                level,
                largeCauldronSurface(cauldron),
                definition.cauldron().consume(),
                vaporParticleFluid
            );
            if (vaporContext != null && vaporOutput != null && acceptedVapor > 0) {
                int delivered = VaporizationManager.receiveVapor(
                    vaporContext, vaporOutput.withAmount(acceptedVapor), VaporAction.EXECUTE
                );
                if (sealedOutlet && delivered != acceptedVapor) {
                    AnvilcraftPlasticraft.LOGGER.error("Vapor consumer at {} accepted {} mB after simulating {} mB",
                        vaporContext.outletPos(), delivered, acceptedVapor);
                }
                acceptedVapor = delivered;
            }
            if (!sealedOutlet && vaporContext != null && vaporOutput != null && acceptedVapor < gasAmount) {
                releaseEscapingVapor(
                    vaporContext,
                    vaporOutput.withAmount(gasAmount - acceptedVapor),
                    vaporParticleFluid
                );
            }
        }
        for (FluidStack fluidOutput : fluidOutputs) {
            cauldron.getFluids().fill(fluidOutput.copy(), IFluidHandler.FluidAction.EXECUTE);
        }
        return true;
    }

    public static boolean isDirectVaporizationRecipe(PlasmaJetBlastingRecipe recipe) {
        if (!recipe.getInputItems().isEmpty() || !recipe.getResultItems().isEmpty()) {
            return false;
        }
        return recipe.hasFluidInput()
            && recipe.gasOutput().map(gas -> CondenserGas.isGas(gas.id())).orElse(!recipe.getHasCauldron().transforms().isEmpty());
    }

    private static boolean canApplyFluidTransforms(
        LargeCauldronBlockEntity cauldron,
        @Nullable FluidStack input,
        int consume,
        List<FluidStack> outputs
    ) {
        LargeCauldronFluidHandler simulated = new LargeCauldronFluidHandler(() -> {
        });
        simulated.setFluids(cauldron.getFluids().copyFluids());
        if (input != null && consume > 0) {
            FluidStack drained = simulated.drainStoredFluid(
                input.copyWithAmount(consume),
                IFluidHandler.FluidAction.EXECUTE
            );
            if (drained.getAmount() != consume) return false;
        }
        for (FluidStack output : outputs) {
            if (simulated.fill(output.copy(), IFluidHandler.FluidAction.EXECUTE) != output.getAmount()) {
                return false;
            }
        }
        return true;
    }

    private static boolean canInsertAll(IItemHandler output, List<ItemStack> results) {
        if (results.isEmpty()) {
            return true;
        }
        // 本体大锅的输出槽均为普通堆叠。按实际入库顺序逐项试放，保留空槽给后续异种产物。
        var simulated = new ItemStackHandler(output.getSlots());
        for (int slot = 0; slot < output.getSlots(); slot++) {
            ItemStack stack = output.getStackInSlot(slot);
            if (!stack.isEmpty()) {
                simulated.setStackInSlot(slot, stack.copy());
            }
        }
        for (ItemStack result : results) {
            if (!ItemHandlerHelper.insertItemStacked(simulated, result.copy(), false).isEmpty()) {
                return false;
            }
        }
        return true;
    }

    private static boolean hasRoyalPreferredInput(ServerLevel level, IItemHandler input) {
        for (int slot = 0; slot < input.getSlots(); slot++) {
            ItemStack stack = input.getStackInSlot(slot);
            if (!stack.isEmpty() && RoyalPreferenceOutcome.RoyalPreference.isRoyalPreferred(level, stack)) return true;
        }
        return false;
    }

    private static boolean isRoyalSteel(ItemStack stack) {
        return stack.is(ModItems.ROYAL_STEEL_INGOT.get())
            || stack.is(ModBlocks.ROYAL_STEEL_BLOCK.get().asItem());
    }

    private static @Nullable List<MatchedItem> matchItems(
        IItemHandler input,
        List<ItemIngredientPredicate> predicates
    ) {
        if (predicates.isEmpty()) return List.of();
        int[] available = new int[input.getSlots()];
        for (int slot = 0; slot < input.getSlots(); slot++) available[slot] = input.getStackInSlot(slot).getCount();
        List<Integer> order = new ArrayList<>(predicates.size());
        for (int index = 0; index < predicates.size(); index++) order.add(index);
        // Assign the most constrained predicates first; the backtracking fallback handles overlapping tags.
        order.sort(Comparator.comparingInt(index -> countCandidateSlots(input, predicates.get(index), available)));
        List<MatchedItem> matched = new ArrayList<>(predicates.size());
        return matchItems(input, predicates, order, 0, available, matched) ? List.copyOf(matched) : null;
    }

    private static int countCandidateSlots(
        IItemHandler input,
        ItemIngredientPredicate predicate,
        int[] available
    ) {
        int count = 0;
        for (int slot = 0; slot < input.getSlots(); slot++) {
            if (available[slot] >= predicate.count()
                && predicate.test(input.getStackInSlot(slot).copyWithCount(available[slot]))) count++;
        }
        return count;
    }

    private static boolean matchItems(
        IItemHandler input,
        List<ItemIngredientPredicate> predicates,
        List<Integer> order,
        int index,
        int[] available,
        List<MatchedItem> matched
    ) {
        if (index >= order.size()) return true;
        ItemIngredientPredicate predicate = predicates.get(order.get(index));
        for (int slot = 0; slot < input.getSlots(); slot++) {
            if (available[slot] < predicate.count()
                || !predicate.test(input.getStackInSlot(slot).copyWithCount(available[slot]))) continue;
            available[slot] -= predicate.count();
            matched.add(new MatchedItem(slot, predicate.count()));
            if (matchItems(input, predicates, order, index + 1, available, matched)) return true;
            matched.removeLast();
            available[slot] += predicate.count();
        }
        return false;
    }

    private static @Nullable FluidStack resolveFluidInput(
        LargeCauldronBlockEntity cauldron,
        HasCauldronSimple definition
    ) {
        if (!definition.hasFluid()) return null;
        FluidStack top = cauldron.getTopFluid();
        if (top.isEmpty() || definition.consume() <= 0 || top.getAmount() < definition.consume()
            || !definition.fluid().test(top)) {
            return null;
        }
        return top;
    }

    private record MatchedItem(int slot, int amount) {
    }

    private record ItemProcessDefinition(
        List<ItemIngredientPredicate> items,
        List<ChanceItemStack> results,
        HasCauldronSimple cauldron,
        Optional<PlasmaJetBlastingRecipe.GasOutput> gas,
        boolean royalPreferenceBonus
    ) {
        private boolean hasFluidInput() {
            return this.cauldron.hasFluid() && this.cauldron.consume() > 0;
        }

        private boolean hasFluidOutput() {
            return this.gas.isPresent() || this.cauldron.produce() > 0;
        }
    }

    private static ItemStack findVanillaBlastingResult(ServerLevel level, ItemStack input) {
        Optional<RecipeHolder<BlastingRecipe>> holder = level.getRecipeManager().getRecipeFor(
            RecipeType.BLASTING,
            new SingleRecipeInput(input.copyWithCount(1)),
            level
        );
        return holder.map(value -> value.value().assemble(
            new SingleRecipeInput(input.copyWithCount(1)),
            level.registryAccess()
        )).orElse(ItemStack.EMPTY);
    }

    private static ItemStack findVanillaSmeltingResult(ServerLevel level, ItemStack input) {
        return level.getRecipeManager().getRecipeFor(
                RecipeType.SMELTING,
                new SingleRecipeInput(input.copyWithCount(1)),
                level
            )
            .map(value -> value.value().assemble(
                new SingleRecipeInput(input.copyWithCount(1)),
                level.registryAccess()
            ))
            .orElse(ItemStack.EMPTY);
    }

    private static FluidStack findVaporizableFluid(IFluidHandler handler) {
        for (int tank = 0; tank < handler.getTanks(); tank++) {
            FluidStack stored = handler.getFluidInTank(tank);
            if (stored.is(ModFluidTags.OIL)) return stored.copy();
        }
        return FluidStack.EMPTY;
    }

    static Vec3 largeCauldronSurface(LargeCauldronBlockEntity cauldron) {
        float fill = Math.clamp(
            (float) cauldron.getFluids().getTotalAmount() / LargeCauldronFluidHandler.totalCapacity(),
            0.0F,
            1.0F
        );
        // The renderer's pose is rooted at the main block position, not its center.
        return cauldron.getBlockPos().getCenter().add(
            0.0,
            LARGE_CAULDRON_MIN_Y - 0.5D + LARGE_CAULDRON_CONTENT_HEIGHT * fill,
            0.0
        );
    }

    private static Vec3 smallContainerSurface(
        ServerLevel level,
        BlockPos pos,
        FluidContainerLookup.Result endpoint
    ) {
        PlasticCauldron entityPot = PlasticCauldrons.of(endpoint.entity());
        if (entityPot != null) {
            Vec3 center = entityPot.getBoundingBox().getCenter();
            return new Vec3(center.x, entityPot.getFluidSurfaceY(), center.z);
        }
        if (level.getBlockEntity(pos) instanceof BondedEntityBlockEntity bonded
            && bonded.isInitialized()
            && bonded.isPlastic()
            && PlasticCauldrons.of(bonded.getOrCreateRenderEntity()) instanceof PlasticCauldron pot) {
            Vec3 center = pot.getBoundingBox().getCenter();
            return new Vec3(center.x, pot.getFluidSurfaceY(), center.z);
        }
        if (level.getBlockEntity(pos) instanceof FishTankBlockEntity tank) {
            float fill = Math.clamp(
                (float) tank.getFluidHandler().getFluidAmount() / tank.getFluidHandler().getCapacity(),
                0.0F,
                1.0F
            );
            return pos.getBottomCenter().add(0.0, 1.0 / 16.0 + 0.001 + (1.0 - 2.0 / 16.0 - 0.002) * fill, 0.0);
        }
        return ordinaryCauldronSurface(pos, level.getBlockState(pos));
    }

    private static Vec3 ordinaryCauldronSurface(BlockPos pos, BlockState state) {
        double height = 0.75D;
        if (state.getBlock() instanceof Layered4LevelCauldronBlock
            && state.hasProperty(Layered4LevelCauldronBlock.LEVEL)) {
            height = (6.0D + state.getValue(Layered4LevelCauldronBlock.LEVEL) * 2.0D) / 16.0D;
        }
        return pos.getCenter().add(0.0, height - 0.5, 0.0);
    }

    static void emitLargeCauldronVaporParticles(
        ServerLevel level,
        Vec3 surface,
        int vaporizationRate,
        @Nullable FluidStack sourceFluid
    ) {
        emitLargeCauldronVaporParticles(
            level,
            surface,
            vaporizationRate,
            vaporParticle(sourceFluid, vaporizationRate)
        );
    }

    static void emitLargeCauldronExperienceVaporParticles(
        ServerLevel level,
        Vec3 surface,
        int vaporizationRate
    ) {
        emitLargeCauldronVaporParticles(
            level,
            surface,
            vaporizationRate,
            PlasticraftParticles.EXPERIENCE_VAPOR.get()
        );
    }

    private static void emitLargeCauldronVaporParticles(
        ServerLevel level,
        Vec3 surface,
        int vaporizationRate,
        ParticleOptions particle
    ) {
        RandomSource random = level.getRandom();
        int count = vaporParticleCount(vaporizationRate, 28);
        int gridSize = (int) Math.ceil(Math.sqrt(count));
        int phase = Math.floorMod(level.getGameTime(), gridSize);
        for (int index = 0; index < count; index++) {
            int cellX = index % gridSize;
            int band = index / gridSize;
            // 按交错对角线轮换采样，使低粒子数时也能同时覆盖液面两侧。
            int cellZ = Math.floorMod(cellX + band + phase, gridSize);
            double x = surface.x + cellCoordinate(cellX, gridSize, random)
                * LARGE_CAULDRON_VAPOR_HALF_WIDTH;
            double z = surface.z + cellCoordinate(cellZ, gridSize, random)
                * LARGE_CAULDRON_VAPOR_HALF_WIDTH;
            sendVaporParticle(level, particle, random, x, surface.y, z, vaporizationRate);
        }
    }

    static void emitPressurizedVaporParticles(
        ServerLevel level,
        LargeCauldronBlockEntity cauldron,
        FluidStack sourceFluid
    ) {
        if (sourceFluid.isEmpty() || level.getGameTime() % 3 != 0) return;
        Vec3 surface = largeCauldronSurface(cauldron);
        double minY = surface.y + 0.08D;
        double maxY = cauldron.getBlockPos().getY() + LARGE_CAULDRON_MAX_Y - 0.10D;
        if (maxY <= minY) return;
        RandomSource random = level.getRandom();
        ParticleOptions particle = isExperienceFluid(sourceFluid)
            ? PlasticraftParticles.EXPERIENCE_VAPOR.get()
            : new DynamicFluidVaporParticleOptions(sourceFluid, true);
        for (int cellY = 0; cellY < PRESSURIZED_VAPOR_GRID_SIZE; cellY++) {
            for (int cellX = 0; cellX < PRESSURIZED_VAPOR_GRID_SIZE; cellX++) {
                for (int cellZ = 0; cellZ < PRESSURIZED_VAPOR_GRID_SIZE; cellZ++) {
                    double x = surface.x + cellCoordinate(cellX, PRESSURIZED_VAPOR_GRID_SIZE, random)
                        * PRESSURIZED_VAPOR_HALF_WIDTH;
                    double yProgress = (cellY + 0.15D + random.nextDouble() * 0.70D)
                        / PRESSURIZED_VAPOR_GRID_SIZE;
                    double y = minY + (maxY - minY) * yProgress;
                    double z = surface.z + cellCoordinate(cellZ, PRESSURIZED_VAPOR_GRID_SIZE, random)
                        * PRESSURIZED_VAPOR_HALF_WIDTH;
                    level.sendParticles(
                        particle,
                        x,
                        y,
                        z,
                        0,
                        (random.nextDouble() - 0.5D) * 0.002D,
                        0.0005D + random.nextDouble() * 0.0015D,
                        (random.nextDouble() - 0.5D) * 0.002D,
                        1.0D
                    );
                }
            }
        }
    }

    private static void emitSmallContainerVaporParticles(
        ServerLevel level,
        Vec3 surface,
        int vaporizationRate,
        @Nullable FluidStack sourceFluid
    ) {
        RandomSource random = level.getRandom();
        int count = vaporParticleCount(vaporizationRate, 8);
        ParticleOptions particle = vaporParticle(sourceFluid, vaporizationRate);
        for (int i = 0; i < count; i++) {
            double x = surface.x + (random.nextDouble() * 2.0D - 1.0D) * SMALL_CONTAINER_VAPOR_HALF_WIDTH;
            double z = surface.z + (random.nextDouble() * 2.0D - 1.0D) * SMALL_CONTAINER_VAPOR_HALF_WIDTH;
            sendVaporParticle(level, particle, random, x, surface.y, z, vaporizationRate);
        }
    }

    private static int vaporParticleCount(int vaporizationRate, int maximum) {
        return Math.clamp(1 + Math.ceilDiv(Math.max(1, vaporizationRate), VAPORIZATION_PER_JET), 2, maximum);
    }

    private static void emitTowerVaporParticles(
        ServerLevel level,
        BlockPos outlet,
        ResourceLocation vaporType,
        FluidStack sourceFluid,
        int escapingAmount
    ) {
        int count = Math.max(1, vaporParticleCount(escapingAmount, 28) / 2);
        ParticleOptions particle = outletVaporParticle(vaporType, sourceFluid, escapingAmount);
        RandomSource random = level.getRandom();
        double intensity = Math.clamp(escapingAmount / (double) ENHANCED_VAPORIZATION_PER_JET, 0.1D, 1.0D);
        for (int index = 0; index < count; index++) {
            double x = outlet.getX() + 0.25D + random.nextDouble() * 0.5D;
            double y = outlet.getY() + 0.06D + random.nextDouble() * 0.08D;
            double z = outlet.getZ() + 0.25D + random.nextDouble() * 0.5D;
            level.sendParticles(
                particle,
                x,
                y,
                z,
                0,
                (random.nextDouble() - 0.5D) * 0.020D,
                0.050D + random.nextDouble() * 0.025D + intensity * 0.020D,
                (random.nextDouble() - 0.5D) * 0.020D,
                1.0D
            );
        }
    }

    private static ParticleOptions outletVaporParticle(
        ResourceLocation vaporType,
        FluidStack sourceFluid,
        int escapingAmount
    ) {
        if (CondenserGas.GASEOUS_EXPERIENCE.equals(vaporType)) {
            return PlasticraftParticles.EXPERIENCE_VAPOR_OUTLET.get();
        }
        FluidStack particleFluid = sourceFluid.isEmpty()
            ? fallbackVaporFluid(vaporType)
            : sourceFluid.copyWithAmount(1);
        return particleFluid.isEmpty()
            ? ParticleTypes.CLOUD
            : DynamicFluidVaporParticleOptions.atOutlet(particleFluid, escapingAmount);
    }

    private static FluidStack fallbackVaporFluid(ResourceLocation vaporType) {
        if (CondenserGas.GASEOUS_HIGH_HEAT_FUEL.equals(vaporType)) {
            return new FluidStack(PlasticraftFluids.HIGH_HEAT_FUEL.get(), 1);
        }
        if (CondenserGas.GASEOUS_PLASTIC_OIL.equals(vaporType)) {
            return new FluidStack(PlasticraftFluids.PLASTIC_OIL.get(), 1);
        }
        if (CondenserGas.GASEOUS_WATER.equals(vaporType)) return new FluidStack(Fluids.WATER, 1);
        if (CondenserGas.GASEOUS_OIL.equals(vaporType)) return new FluidStack(ModFluids.OIL.get(), 1);
        if (CondenserGas.GASEOUS_EXPERIENCE.equals(vaporType)) return new FluidStack(ModFluids.EXP_FLUID.get(), 1);
        return FluidStack.EMPTY;
    }

    private static ParticleOptions vaporParticle(
        @Nullable FluidStack sourceFluid,
        int vaporizationRate
    ) {
        if (isExperienceFluid(sourceFluid)) return PlasticraftParticles.EXPERIENCE_VAPOR.get();
        return sourceFluid == null || sourceFluid.isEmpty()
            ? ParticleTypes.CLOUD
            : new DynamicFluidVaporParticleOptions(sourceFluid, vaporizationRate);
    }

    private static boolean isExperienceFluid(@Nullable FluidStack fluid) {
        return fluid != null && !fluid.isEmpty() && fluid.is(ModFluids.EXP_FLUID.get());
    }

    private static double cellCoordinate(int cell, int gridSize, RandomSource random) {
        return ((cell + random.nextDouble()) / gridSize) * 2.0D - 1.0D;
    }

    private static void sendVaporParticle(
        ServerLevel level,
        ParticleOptions particle,
        RandomSource random,
        double x,
        double surfaceY,
        double z,
        int vaporizationRate
    ) {
        double intensity = Math.clamp(vaporizationRate / (double) ENHANCED_VAPORIZATION_PER_JET, 0.1D, 1.0D);
        level.sendParticles(
            particle,
            x,
            surfaceY + 0.015D + random.nextDouble() * 0.025D,
            z,
            0,
            (random.nextDouble() - 0.5D) * (0.010D + intensity * 0.008D),
            0.018D + random.nextDouble() * 0.018D
                + intensity * (0.014D + random.nextDouble() * 0.014D),
            (random.nextDouble() - 0.5D) * (0.010D + intensity * 0.008D),
            1.0D
        );
    }

}
