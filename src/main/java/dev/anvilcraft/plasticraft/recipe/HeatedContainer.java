package dev.anvilcraft.plasticraft.recipe;

import dev.anvilcraft.plasticraft.block.CondenserTowerBlock;
import dev.anvilcraft.plasticraft.block.entity.CondenserTowerBlockEntity;
import dev.anvilcraft.plasticraft.entity.PlasticCauldron;
import dev.anvilcraft.plasticraft.entity.physics.PlasticEntityPhysics;
import dev.anvilcraft.plasticraft.fluid.LayeredCauldronFluids;
import dev.anvilcraft.plasticraft.molding.product.PlasticCauldronLayout;
import dev.anvilcraft.plasticraft.vapor.LargeCauldronVaporHost;
import dev.anvilcraft.plasticraft.vapor.VaporizationCauldron;
import dev.anvilcraft.plasticraft.vapor.VaporizationOffer;
import dev.dubhe.anvilcraft.block.entity.FishTankBlockEntity;
import dev.dubhe.anvilcraft.init.block.ModBlocks;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.AbstractCauldronBlock;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.BooleanOp;
import net.minecraft.world.phys.shapes.Shapes;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.transfer.ResourceHandler;
import net.neoforged.neoforge.transfer.fluid.FluidResource;
import net.neoforged.neoforge.transfer.fluid.FluidUtil;
import net.neoforged.neoforge.transfer.transaction.Transaction;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

/** 单格容器和可移动锅按实际锅底汇总热源，按锅口定位塔底。普通锅直接从液位扣层。 */
record HeatedContainer(
    ServerLevel level, BlockPos vaporizationPos, BlockPos outletPos, boolean canConnectOutlet,
    @Nullable PlasticCauldron pot, @Nullable ResourceHandler<FluidResource> fluids, List<BlockPos> jets,
    List<CondenserTowerBlockEntity> towers
) implements VaporizationCauldron {
    private static final double EPSILON = PlasticEntityPhysics.FACE_EPSILON;

    static @Nullable HeatedContainer aboveJet(ServerLevel level, BlockPos jet) {
        BlockPos pos = jet.above();
        var state = level.getBlockState(pos);
        @Nullable ResourceHandler<FluidResource> fluids = null;
        if (state.is(ModBlocks.FISH_TANK) && level.getBlockEntity(pos) instanceof FishTankBlockEntity tank) {
            fluids = tank.getFluidHandler();
        } else if (!(state.getBlock() instanceof AbstractCauldronBlock)) {
            return null;
        }
        BlockPos outlet = pos.above();
        var towers = CondenserTowerProcess.towersAbove(level, outlet);
        boolean aligned = !towers.isEmpty() || !(level.getBlockState(outlet).getBlock() instanceof CondenserTowerBlock);
        return new HeatedContainer(level, pos, outlet, aligned, null, fluids, List.of(jet), towers);
    }

    static boolean hasPotAbove(Level level, BlockPos jet) {
        AABB cell = new AABB(jet.above()).deflate(EPSILON);
        for (var pot : HardenedResinCauldronSupport.findCauldrons(level, cell)) {
            if (pot.getOrientation().attachmentFace() == Direction.UP
                && Mth.floor(pot.getBoundingBox().minY + EPSILON) == jet.getY() + 1) {
                return true;
            }
        }
        return false;
    }

    static @Nullable HeatedContainer plastic(ServerLevel level, PlasticCauldron pot) {
        if (pot.getOrientation().attachmentFace() != Direction.UP) {
            return null;
        }
        AABB bounds = pot.getBoundingBox();
        int y = Mth.floor(bounds.minY + EPSILON) - 1;
        int maxX = Mth.floor(bounds.maxX - EPSILON);
        int maxZ = Mth.floor(bounds.maxZ - EPSILON);
        var cursor = new BlockPos.MutableBlockPos();
        @Nullable List<BlockPos> jets = null;
        for (int x = Mth.floor(bounds.minX + EPSILON); x <= maxX; x++) {
            for (int z = Mth.floor(bounds.minZ + EPSILON); z <= maxZ; z++) {
                if (level.getBlockState(cursor.set(x, y, z)).is(ModBlocks.PLASMA_JETS)) {
                    if (jets == null) {
                        jets = new ArrayList<>();
                    }
                    jets.add(cursor.immutable());
                }
            }
        }
        if (jets == null) {
            return null;
        }
        Vec3 center = bounds.getCenter();
        BlockPos outlet = BlockPos.containing(center.x, Mth.ceil(bounds.maxY - EPSILON), center.z);
        var state = level.getBlockState(outlet);
        boolean fits = true;
        List<CondenserTowerBlockEntity> towers = List.of();
        if (state.getBlock() instanceof CondenserTowerBlock tower) {
            outlet = tower.getMainPartPos(outlet, state).below();
            fits = fits(pot, bounds, outlet);
            if (fits) {
                towers = CondenserTowerProcess.towersAbove(level, outlet);
            }
        }
        return new HeatedContainer(level, BlockPos.containing(center), outlet, fits,
            pot, pot.plasticraft$ignitionFluidAccess(), jets, towers);
    }

    private static boolean fits(PlasticCauldron pot, AABB bounds, BlockPos outlet) {
        AABB center = new AABB(outlet);
        if (Math.abs(bounds.maxY - center.minY) > EPSILON
            || bounds.minX < center.minX - 1 - EPSILON || bounds.maxX > center.maxX + 1 + EPSILON
            || bounds.minZ < center.minZ - 1 - EPSILON || bounds.maxZ > center.maxZ + 1 + EPSILON
            || bounds.minX > center.minX + EPSILON || bounds.maxX < center.maxX - EPSILON
            || bounds.minZ > center.minZ + EPSILON || bounds.maxZ < center.maxZ - EPSILON) {
            return false;
        }
        // 异形锅的外接矩形可能跨过缺角，锅壁和锅底的投影合起来才是实际覆盖范围。
        var parts = pot.plasticraft$cauldronEntity().plasticraft$getCollisionBox().components();
        for (AABB part : parts) {
            if (part.minX <= center.minX + EPSILON && part.maxX >= center.maxX - EPSILON
                && part.minZ <= center.minZ + EPSILON && part.maxZ >= center.maxZ - EPSILON) {
                return true;
            }
        }
        var uncovered = Shapes.create(center.deflate(EPSILON));
        for (AABB part : parts) {
            var column = Shapes.box(part.minX, center.minY, part.minZ, part.maxX, center.maxY, part.maxZ);
            uncovered = Shapes.joinUnoptimized(uncovered, column, BooleanOp.ONLY_FIRST);
            if (uncovered.isEmpty()) {
                return true;
            }
        }
        return false;
    }

    boolean large() {
        return this.pot != null && this.pot.plasticraft$cauldronLayout() == PlasticCauldronLayout.LARGE;
    }

    int rate() {
        int rate = 0;
        for (var jet : this.jets) {
            rate += CondenserTowerProcess.vaporizationRateAt(this.level, jet);
        }
        return this.large() ? rate : Math.min(rate, CondenserTowerProcess.SMALL_CONTAINER_LIMIT);
    }

    @Override
    public boolean isMainVaporizationPart() {
        return true;
    }

    @Override
    public FluidStack getTopVaporizationFluid() {
        return this.fluids == null ? LayeredCauldronFluids.evaporatingLayer(this.level, this.vaporizationPos)
            : FluidUtil.getStack(this.fluids, 0);
    }

    @Override
    public FluidStack drainVaporizationFluid(FluidStack resource, IFluidHandler.FluidAction action) {
        if (this.fluids == null) {
            return LayeredCauldronFluids.evaporate(this.level, this.vaporizationPos, resource, action);
        }
        try (var tx = Transaction.openRoot()) {
            int drained = this.fluids.extract(0, FluidResource.of(resource), resource.getAmount(), tx);
            if (action.execute()) {
                tx.commit();
            }
            return resource.copyWithAmount(drained);
        }
    }

    @Override
    public boolean vaporize(VaporizationOffer offer, IFluidHandler.FluidAction action) {
        if (!offer.liquids().isEmpty()) {
            return this.large() && this.fluids != null
                && LargeCauldronVaporHost.vaporizeLayer(this.fluids, 0, this.getTopVaporizationFluid(), offer, action);
        }
        var input = offer.input();
        if (this.fluids == null) {
            return FluidStack.matches(this.drainVaporizationFluid(input, action), input);
        }
        try (var tx = Transaction.openRoot()) {
            if (this.fluids.extract(0, FluidResource.of(input), input.getAmount(), tx) != input.getAmount()) {
                return false;
            }
            if (action == IFluidHandler.FluidAction.EXECUTE) {
                tx.commit();
            }
            return true;
        }
    }
}
