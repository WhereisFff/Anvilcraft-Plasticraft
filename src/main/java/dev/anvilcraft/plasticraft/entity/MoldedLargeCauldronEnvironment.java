package dev.anvilcraft.plasticraft.entity;

import dev.anvilcraft.plasticraft.block.IgnitedFluidEffects;
import dev.anvilcraft.plasticraft.block.entity.BondedEntityBlockEntity;
import dev.anvilcraft.plasticraft.block.entity.UniversalPlasticMeltBlockEntity;
import dev.anvilcraft.plasticraft.entity.collision.BondedPlasticShapeIndex;
import dev.anvilcraft.plasticraft.entity.collision.PlasticEntityContactResolver;
import dev.anvilcraft.plasticraft.fluid.FluidTransfer;
import dev.anvilcraft.plasticraft.item.PlasticMeltColor;
import dev.anvilcraft.plasticraft.material.PlasticMaterial;
import dev.dubhe.anvilcraft.AnvilCraft;
import dev.dubhe.anvilcraft.api.fluid.LargeCauldronFluidHandler;
import dev.dubhe.anvilcraft.init.block.ModFluids;
import dev.dubhe.anvilcraft.util.ExperienceMending;
import dev.dubhe.anvilcraft.util.FireReforgingUtil;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.BucketPickup;
import net.minecraft.world.level.block.CampfireBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.fluids.FluidInstance;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.transfer.fluid.FluidResource;
import net.neoforged.neoforge.transfer.fluid.FluidUtil;
import net.neoforged.neoforge.transfer.transaction.Transaction;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/** 大型塑料锅的源流体吸收、分层接触效果和锅壁攀爬。 */
public final class MoldedLargeCauldronEnvironment {
    private static final double EPSILON = 1.0E-5;

    private MoldedLargeCauldronEnvironment() {
    }

    public static void absorbSources(UniversalPlasticEntity pot) {
        if (pot.getOrientation().attachmentFace() != Direction.UP) {
            return;
        }
        AABB inside = pot.cauldronFluidArea(1);
        Level level = pot.level();
        var handler = pot.getMoldedFluidHandler();
        for (BlockPos pos : BlockPos.betweenClosed(
            BlockPos.containing(inside.minX + EPSILON, inside.maxY + EPSILON, inside.minZ + EPSILON),
            BlockPos.containing(inside.maxX - EPSILON, inside.maxY + EPSILON, inside.maxZ - EPSILON)
        )) {
            if (!level.hasChunkAt(pos)) {
                continue;
            }
            BlockState state = level.getBlockState(pos);
            FluidState fluid = state.getFluidState();
            if (fluid.isEmpty() || !fluid.isSource() || !(state.getBlock() instanceof BucketPickup pickup)) {
                continue;
            }
            if (level.getBlockEntity(pos) instanceof UniversalPlasticMeltBlockEntity melt) {
                // 原版流体状态不携带染色组件，必须在移除熔体方块前构造带色的流体资源。
                FluidStack bucket = new FluidStack(fluid.getType(), FluidInstance.BUCKET_VOLUME);
                PlasticMeltColor.set(bucket, melt.getColor());
                try (var tx = Transaction.openRoot()) {
                    if (handler.insert(FluidResource.of(bucket), bucket.getAmount(), tx) == bucket.getAmount()
                        && !pickup.pickupBlock(null, level, pos, state).isEmpty()) {
                        tx.commit();
                    }
                }
            } else {
                FluidUtil.tryPickupFluid(handler, null, level, pos, null);
            }
        }
    }

    public static void tick(UniversalPlasticEntity pot) {
        if (!(pot.level() instanceof ServerLevel level) || pot.getOrientation().attachmentFace() != Direction.UP) {
            return;
        }
        List<FluidStack> fluids = pot.getMoldedFluidHandler().copyFluids();
        if (!fluids.isEmpty()) {
            applyFluidEffects(pot, level, fluids);
            repairInputs(pot, level);
        }
        int campfireDamage = 0;
        for (BlockPos pos : PlasticCauldronWorkBlockFinder.findWorkBlockPositions(pot)) {
            if (!level.hasChunkAt(pos)) {
                continue;
            }
            BlockState state = level.getBlockState(pos);
            if (CampfireBlock.isLitCampfire(state)) {
                campfireDamage = Math.max(campfireDamage, state.is(Blocks.SOUL_CAMPFIRE) ? 2 : 1);
            }
        }
        if (campfireDamage > 0) {
            for (LivingEntity entity : level.getEntitiesOfClass(LivingEntity.class, pot.cauldronFluidArea(1))) {
                if (!entity.fireImmune() && !entity.isSteppingCarefully()) {
                    entity.hurt(level.damageSources().inFire(), campfireDamage);
                }
            }
        }
    }

    private static void applyFluidEffects(UniversalPlasticEntity pot, ServerLevel level, List<FluidStack> fluids) {
        AABB cavity = pot.cauldronFluidArea(1);
        AABB filled = layerArea(cavity, 0, fluids.stream().mapToInt(FluidStack::getAmount).sum());
        for (Entity entity : level.getEntities(pot, filled, Entity::isAlive)) {
            if (pot.anvilcraft$isIgnited()) {
                IgnitedFluidEffects.hurt(entity, level, pot.plasticraft$ignitionFluid());
                continue;
            }
            int below = 0;
            boolean lava = false;
            FluidStack water = FluidStack.EMPTY;
            FluidStack experience = FluidStack.EMPTY;
            for (FluidStack fluid : fluids) {
                if (layerArea(cavity, below, fluid.getAmount()).intersects(entity.getBoundingBox())) {
                    lava |= fluid.is(Fluids.LAVA);
                    if (fluid.is(ModFluids.EXP_FLUID.get())) {
                        experience = fluid;
                    }
                    if (water.isEmpty() && entity.canFluidExtinguish(fluid.getFluid())) {
                        water = fluid;
                    }
                }
                below += fluid.getAmount();
            }
            if (lava) {
                entity.lavaHurt();
            }
            if (!water.isEmpty() && entity.isOnFire()) {
                if (entity instanceof Player player && player.isCreative()) {
                    entity.clearFire();
                } else if (entity.mayInteract(level, pot.blockPosition()) && water.getAmount() >= 250
                    && consume(pot, water, 250) == 250) {
                    entity.clearFire();
                    fluids = pot.getMoldedFluidHandler().copyFluids();
                }
            } else if (!experience.isEmpty() && entity instanceof Player player) {
                int buckets = Math.min(9, experience.getAmount() / FluidInstance.BUCKET_VOLUME);
                if (buckets > 0) {
                    int used = consume(pot, experience, buckets * FluidInstance.BUCKET_VOLUME);
                    player.giveExperiencePoints(used / FluidInstance.BUCKET_VOLUME * AnvilCraft.CONFIG.world.expFluidXpPerBlock);
                    fluids = pot.getMoldedFluidHandler().copyFluids();
                }
            } else if (!experience.isEmpty() && entity instanceof ItemEntity item) {
                var stack = item.getItem().copy();
                FluidStack layer = experience;
                if (ExperienceMending.repair(stack, level, layer.getAmount(), amount -> consume(pot, layer, amount))) {
                    item.setItem(stack);
                    fluids = pot.getMoldedFluidHandler().copyFluids();
                }
            }
        }
    }

    private static int consume(UniversalPlasticEntity pot, FluidStack layer, int amount) {
        return pot.getMoldedFluidHandler().drain(layer.copyWithAmount(amount), FluidTransfer.EXECUTE).getAmount();
    }

    private static void repairInputs(UniversalPlasticEntity pot, ServerLevel level) {
        boolean lava = false;
        FluidStack experience = FluidStack.EMPTY;
        for (var fluid : pot.getMoldedFluidHandler().copyFluids()) {
            lava |= fluid.is(Fluids.LAVA);
            if (fluid.is(ModFluids.EXP_FLUID.get())) {
                experience = fluid;
            }
        }
        if (!lava && experience.isEmpty()) {
            return;
        }
        var items = pot.getMoldedItemHandler();
        var layout = pot.plasticraft$cauldronLayout();
        List<Integer> damaged = new ArrayList<>();
        for (int slot = layout.outputSlots(); slot < layout.totalSlots(); slot++) {
            if (items.getStackInSlot(slot).isDamaged()) {
                damaged.add(slot);
            }
        }
        // 修补后只会与损坏更少的工具合堆。先处理它们，防止合堆后同一件工具又被修一次。
        damaged.sort(Comparator.comparingInt(slot -> items.getStackInSlot(slot).getDamageValue()));
        for (int slot : damaged) {
            ItemStack stack = items.getStackInSlot(slot);
            boolean reforged = lava && FireReforgingUtil.repair(
                stack, AnvilCraft.CONFIG.equipment.fireReforgingRepairPerTick, level, pot.blockPosition()
            );
            int[] cost = {0};
            boolean mended = !experience.isEmpty() && ExperienceMending.repair(stack, level, experience.getAmount(), amount -> {
                cost[0] = amount;
                return amount;
            });
            if (!reforged && !mended) {
                continue;
            }
            // 修补后同种同组件的工具必须合并，目标槽放不下时保留原物和经验。
            int target = slot;
            for (int other = layout.outputSlots(); other < layout.totalSlots(); other++) {
                ItemStack existing = items.getStackInSlot(other);
                if (other != slot && ItemStack.isSameItemSameComponents(existing, stack)) {
                    stack.grow(existing.getCount());
                    target = other;
                    break;
                }
            }
            if (stack.getCount() > layout.slotLimit(target, stack)) {
                continue;
            }
            if (mended) {
                int used = consume(pot, experience, cost[0]);
                if (used != cost[0]) {
                    throw new IllegalStateException("Experience layer changed during repair in cauldron " + pot.getUUID());
                }
                experience.shrink(used);
            }
            if (target != slot) {
                items.setStackInSlot(slot, ItemStack.EMPTY);
            }
            items.setStackInSlot(target, stack);
        }
    }

    private static AABB layerArea(AABB cavity, int below, int amount) {
        double scale = cavity.getYsize() / LargeCauldronFluidHandler.totalCapacity();
        return new AABB(cavity.minX, cavity.minY + below * scale, cavity.minZ,
            cavity.maxX, cavity.minY + (below + amount) * scale, cavity.maxZ);
    }

    public static boolean insideMelt(UniversalPlasticEntity pot, Entity entity) {
        if (pot.getOrientation().attachmentFace() != Direction.UP) {
            return false;
        }
        int below = 0;
        AABB cavity = pot.cauldronFluidArea(1);
        for (FluidStack fluid : pot.getSyncedFluids()) {
            if (PlasticMaterial.isMelt(fluid) && layerArea(cavity, below, fluid.getAmount()).intersects(entity.getBoundingBox())) {
                return true;
            }
            below += fluid.getAmount();
        }
        return false;
    }

    /** 攀爬和侧推按同一位置区分内外，侧推需要使用移动前的碰撞箱。 */
    public static boolean isInside(Entity target, Entity entity, AABB box) {
        if (!(entity instanceof LivingEntity) || !(target instanceof UniversalPlasticEntity pot)
            || pot.getOrientation().attachmentFace() != Direction.UP || !MoldedLargeCauldronInteraction.applies(pot)
            || box.minY >= pot.getBoundingBox().maxY - EPSILON) {
            return false;
        }
        // 从脚底中心向上略偏，避免站在锅底时因坐标误差采到实心像素。
        Vec3 feet = box.getCenter().with(Direction.Axis.Y, box.minY + EPSILON);
        return pot.getMoldedData().orElseThrow().hasOpenCavityBelow(MoldedLargeCauldronInteraction.localPoint(pot, feet));
    }

    public static boolean canClimb(LivingEntity entity) {
        if (entity.isSpectator()) {
            return false;
        }
        AABB search = entity.getBoundingBox().inflate(PlasticEntityContactResolver.SIDE_CONTACT_DISTANCE);
        for (var pot : entity.level().getEntitiesOfClass(UniversalPlasticEntity.class, search)) {
            if (touchesInnerWall(pot, entity)) {
                return true;
            }
        }
        for (var entry : BondedPlasticShapeIndex.collisionEntries(entity.level(), search)) {
            if (entry.travel() == null && entity.level().hasChunkAt(entry.anchor())
                && entity.level().getBlockEntity(entry.anchor()) instanceof BondedEntityBlockEntity bonded
                && bonded.getOrCreateRenderEntity() instanceof UniversalPlasticEntity pot
                && touchesInnerWall(pot, entity)) {
                return true;
            }
        }
        return false;
    }

    private static boolean touchesInnerWall(UniversalPlasticEntity pot, LivingEntity entity) {
        return isInside(pot, entity, entity.getBoundingBox())
            && PlasticEntityContactResolver.hasLateralContact(
                entity, pot, Direction.DOWN, PlasticEntityContactResolver.SIDE_CONTACT_DISTANCE
            );
    }
}
