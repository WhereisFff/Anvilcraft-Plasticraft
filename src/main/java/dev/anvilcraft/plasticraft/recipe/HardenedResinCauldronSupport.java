package dev.anvilcraft.plasticraft.recipe;

import dev.anvilcraft.plasticraft.api.entity.ShapedCollisionEntity;
import dev.anvilcraft.plasticraft.block.entity.BondedEntityBlockEntity;
import dev.anvilcraft.plasticraft.entity.PlasticCauldron;
import dev.anvilcraft.plasticraft.entity.PlasticCauldrons;
import dev.anvilcraft.plasticraft.entity.collision.BondedPlasticShapeIndex;
import dev.anvilcraft.plasticraft.entity.physics.PlasticEntityPhysics;
import dev.anvilcraft.plasticraft.init.block.PlasticraftFluids;
import dev.dubhe.anvilcraft.AnvilCraft;
import dev.dubhe.anvilcraft.init.block.ModFluidTags;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.entity.item.FallingBlockEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.OptionalInt;

/** 给本体喷流静态 API 提供实体炼药锅的兼容查询。 */
public final class HardenedResinCauldronSupport {
    private HardenedResinCauldronSupport() {
    }

    public static boolean isIgnitedOil(Level level, BlockPos pos) {
        PlasticCauldron cauldron = find(level, pos);
        return cauldron != null
            && cauldron.anvilcraft$isIgnited()
            && cauldron.plasticraft$ignitionFluid().is(ModFluidTags.OIL);
    }

    public static Boolean isIgnitedHighHeatFuel(Level level, BlockPos pos) {
        PlasticCauldron cauldron = find(level, pos);
        return cauldron == null ? null : cauldron.anvilcraft$isIgnited()
            && cauldron.plasticraft$ignitionFluid().is(PlasticraftFluids.HIGH_HEAT_FUEL.get());
    }

    public static Boolean hasHighHeatFuel(Level level, BlockPos pos) {
        PlasticCauldron cauldron = find(level, pos);
        return cauldron == null ? null : cauldron.plasticraft$ignitionFluid().is(PlasticraftFluids.HIGH_HEAT_FUEL.get());
    }

    public static Boolean validBase(Level level, BlockPos pos) {
        PlasticCauldron cauldron = find(level, pos);
        if (cauldron == null) return null;
        if (cauldron.getOrientation().attachmentFace() != Direction.UP) return false;
        FluidStack fluid = cauldron.plasticraft$ignitionFluid();
        return fluid.isEmpty() || fluid.is(ModFluidTags.OIL) || fluid.is(PlasticraftFluids.HIGH_HEAT_FUEL.get());
    }

    public static OptionalInt consumeOnce(Level level, BlockPos pos, boolean simulate) {
        PlasticCauldron cauldron = find(level, pos);
        if (cauldron == null) return OptionalInt.empty();
        int amount = AnvilCraft.CONFIG.machines.plasmaJets.fishTankConsumeAmount;
        IFluidHandler handler = cauldron.plasticraft$ignitionFluidAccess();
        FluidStack available = handler.drain(amount, IFluidHandler.FluidAction.SIMULATE);
        if (!available.is(ModFluidTags.OIL) || available.getAmount() != amount) return OptionalInt.empty();
        if (!simulate) {
            FluidStack drained = handler.drain(available, IFluidHandler.FluidAction.EXECUTE);
            if (!FluidStack.matches(drained, available)) return OptionalInt.empty();
        }
        return OptionalInt.of(AnvilCraft.CONFIG.machines.plasmaJets.fishTankExtraDuration);
    }

    public static Boolean consumeHighHeatFuel(Level level, BlockPos pos, int amount) {
        PlasticCauldron cauldron = find(level, pos);
        if (cauldron == null) return null;
        FluidStack available = cauldron.plasticraft$ignitionFluid();
        if (amount <= 0 || !available.is(PlasticraftFluids.HIGH_HEAT_FUEL.get()) || available.getAmount() < amount) return false;
        IFluidHandler handler = cauldron.plasticraft$ignitionFluidAccess();
        FluidStack request = available.copyWithAmount(amount);
        FluidStack simulated = handler.drain(request, IFluidHandler.FluidAction.SIMULATE);
        if (!FluidStack.matches(simulated, request)) return false;
        FluidStack drained = handler.drain(request, IFluidHandler.FluidAction.EXECUTE);
        return FluidStack.matches(drained, request);
    }

    public static Integer fluidAmount(Level level, BlockPos pos) {
        PlasticCauldron cauldron = find(level, pos);
        return cauldron == null ? null : cauldron.plasticraft$ignitionFluid().getAmount();
    }

    /** 返回实际碰撞箱进入当前落砧格的锅，不把工作方块覆盖范围扩展为受击范围。 */
    public static List<PlasticCauldron> findRecipeTargets(Level level, BlockPos pos) {
        return findCauldrons(level, new AABB(pos));
    }

    /** 实体锅与方块化锅共用碰撞范围，方块化锅的库存保存在其功能实体上。 */
    public static List<PlasticCauldron> findCauldrons(Level level, AABB bounds) {
        List<PlasticCauldron> targets = new ArrayList<>(PlasticCauldrons.findIn(level, bounds));
        for (BondedPlasticShapeIndex.Entry entry : BondedPlasticShapeIndex.collisionEntries(level, bounds)) {
            if (level.getBlockEntity(entry.anchor()) instanceof BondedEntityBlockEntity bonded
                && bonded.isInitialized() && bonded.isPlastic()) {
                PlasticCauldron pot = PlasticCauldrons.of(bonded.getOrCreateRenderEntity());
                if (pot != null && pot.getBoundingBox().intersects(bounds) && !targets.contains(pot)) {
                    targets.add(pot);
                }
            }
        }
        targets.sort(Comparator.comparingInt(PlasticCauldron::getId));
        return targets;
    }

    public static List<PlasticCauldron> findImpactTargets(FallingBlockEntity anvil, Direction direction) {
        AABB bounds = ShapedCollisionEntity.collisionBounds(anvil);
        double plane = PlasticEntityPhysics.faceCoordinate(bounds, direction);
        double epsilon = PlasticEntityPhysics.FACE_EPSILON;
        AABB probe = switch (direction.getAxis()) {
            case X -> new AABB(plane - epsilon, bounds.minY, bounds.minZ, plane + epsilon, bounds.maxY, bounds.maxZ);
            case Y -> new AABB(bounds.minX, plane - epsilon, bounds.minZ, bounds.maxX, plane + epsilon, bounds.maxZ);
            case Z -> new AABB(bounds.minX, bounds.minY, plane - epsilon, bounds.maxX, bounds.maxY, plane + epsilon);
        };
        List<PlasticCauldron> targets = findCauldrons(anvil.level(), probe);
        targets.removeIf(pot -> {
            Direction opening = pot.getOrientation().attachmentFace();
            AABB rim = pot.plasticraft$cauldronEntity().plasticraft$getCollisionBox().bounds();
            return opening != direction.getOpposite()
                || Math.abs(PlasticEntityPhysics.faceCoordinate(rim, opening) - plane) > epsilon
                || !PlasticEntityPhysics.overlapsImpactFace(anvil, direction, rim);
        });
        return targets;
    }

    private static @Nullable PlasticCauldron find(Level level, BlockPos pos) {
        PlasticCauldron selected = null;
        for (PlasticCauldron cauldron : PlasticCauldrons.findIn(
            level,
            new AABB(pos),
            candidate -> !candidate.isRemoved()
                && BlockPos.containing(candidate.getBoundingBox().getCenter()).equals(pos)
        )) {
            if (selected == null || cauldron.getId() < selected.getId()) selected = cauldron;
        }
        if (selected != null) return selected;
        if (level.getBlockEntity(pos) instanceof BondedEntityBlockEntity bonded
            && bonded.isInitialized()
            && bonded.isPlastic()) {
            return PlasticCauldrons.of(bonded.getOrCreateRenderEntity());
        }
        return null;
    }
}
