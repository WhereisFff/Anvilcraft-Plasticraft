package dev.anvilcraft.plasticraft.entity.adhesive;

import dev.anvilcraft.plasticraft.block.AbstractPlasticEntityBlock;
import dev.anvilcraft.plasticraft.block.BlockAdhesionState;
import dev.anvilcraft.plasticraft.block.BondedFallingBlockInfo;
import dev.anvilcraft.plasticraft.block.BondedFallingBlocks;
import dev.anvilcraft.plasticraft.block.ResinPatch;
import dev.anvilcraft.plasticraft.block.entity.BondedEntityBlockEntity;
import dev.anvilcraft.plasticraft.block.piston.PistonAdhesionController;
import dev.anvilcraft.plasticraft.entity.AbstractPlasticEntity;
import dev.anvilcraft.plasticraft.entity.PlasticEntityOrientation;
import dev.anvilcraft.plasticraft.init.PlasticraftAttachments;
import dev.anvilcraft.plasticraft.init.item.PlasticraftItems;
import dev.anvilcraft.plasticraft.item.HighViscosityResinBucketItem;
import dev.dubhe.anvilcraft.block.state.Cube3x3PartHalf;
import dev.dubhe.anvilcraft.block.workstation.GiantAnvilBlock;
import dev.dubhe.anvilcraft.entity.FallingGiantAnvilEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.FallingBlockEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.AnvilBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.FallingBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.PushReaction;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.WeakHashMap;

/** 高粘性树脂桶选择、固定和释放实体的服务端逻辑。 */
public final class AdhesiveBondingService {
    private static final String TAG_BLOCKIFICATION_HANDOFF =
        "anvilcraftplasticraft:adhesive_blockification_handoff";
    private static final int MIN_TRANSIT_TICKS = 8;
    private static final int MAX_TRANSIT_TICKS = 32;
    private static final double MIN_TRANSIT_DISTANCE = 2.0D;
    private static final double TRANSIT_COLLISION_SAMPLE_STEP = 0.05D;
    private static final int TRANSIT_COLLISION_REFINEMENT_STEPS = 8;
    private static final double TRANSIT_PATH_ALIGNMENT_DISTANCE_SQR = 0.25D;
    private static final double TRANSIT_PATH_PROGRESS_EPSILON = 1.0E-6D;
    private static final double MAX_PLAN_START_DISPLACEMENT_SQR = 4.0D;
    private static final double PLAN_START_EPSILON_SQR = 1.0E-8D;
    private static final double ELASTIC_SPRING = 0.42D;
    private static final double ELASTIC_DAMPING = 0.76D;
    private static final double ELASTIC_MAX_SPEED = 2.5D;
    private static final double PLACEMENT_COLLISION_EPSILON = 1.0E-5D;
    public static final double MIN_ELASTIC_KNOCKBACK = 0.5D;
    private static final Map<Entity, TransitValidation> TRANSIT_VALIDATIONS = new WeakHashMap<>();

    private AdhesiveBondingService() {
    }

    public static boolean select(Player player, InteractionHand hand, Entity target) {
        if (!canSelect(player, hand, target)) return false;
        AdhesiveSelectionManager.select(player, target);
        return true;
    }

    public static boolean select(
        Player player,
        InteractionHand hand,
        Entity target,
        Direction clickedWorldFace
    ) {
        if (!canSelect(player, hand, target)) return false;
        AdhesiveSelectionManager.select(player, target, clickedWorldFace);
        return true;
    }

    private static boolean canSelect(Player player, InteractionHand hand, Entity target) {
        if (player.isShiftKeyDown()
            || !player.getItemInHand(hand).is(PlasticraftItems.LIQUID_HIGH_VISCOSITY_RESIN_BUCKET.get())) return false;
        if (!target.isAlive()
            || target == player
            || target.hasData(PlasticraftAttachments.ADHESIVE_TRANSIT)) {
            return false;
        }
        return player.isWithinEntityInteractionRange(target, 0.0D);
    }

    public static boolean bondSelected(
        Player player,
        InteractionHand hand,
        BlockPos supportPos,
        Direction attachmentFace
    ) {
        ItemStack bucket = player.getItemInHand(hand);
        if (player.isShiftKeyDown() || !bucket.is(PlasticraftItems.LIQUID_HIGH_VISCOSITY_RESIN_BUCKET.get())) return false;
        if (!(player.level() instanceof ServerLevel level)) {
            return false;
        }
        if (reclaimClickedPatch(player, level, supportPos, attachmentFace)) {
            AdhesiveSelectionManager.clear(player);
            return true;
        }
        if (!canUseSupport(player, level, supportPos, attachmentFace)) return false;

        Entity target = AdhesiveSelectionManager.resolveServerSelection(player);
        if (target == null) return false;
        if (target.hasData(PlasticraftAttachments.ENTITY_ADHESION)
            || target.hasData(PlasticraftAttachments.ADHESIVE_TRANSIT)) {
            return false;
        }
        Direction selectedFace = AdhesiveSelectionManager.getSelectedFace(player);
        AdhesivePathPlanner.Plan plan = AdhesivePathPlanner.plan(
            level,
            target,
            player,
            supportPos,
            attachmentFace,
            selectedFace
        );
        if (!plan.valid()) {
            if (AdhesivePathPlanner.isOutOfRange(plan.directDistance())) {
                AdhesiveSelectionManager.clear(player);
            }
            return false;
        }
        return applyBlockPlan(player, hand, level, target, supportPos, attachmentFace, plan);
    }

    static boolean bondSelectedWithPlan(
        Player player,
        InteractionHand hand,
        BlockPos supportPos,
        Direction attachmentFace,
        AdhesivePathPlanner.Plan plan
    ) {
        return bondSelectedWithPlan(player, hand, supportPos, attachmentFace, plan, null);
    }

    static boolean bondSelectedWithPlan(
        Player player,
        InteractionHand hand,
        BlockPos supportPos,
        Direction attachmentFace,
        AdhesivePathPlanner.Plan plan,
        @Nullable Vec3 expectedStart
    ) {
        ItemStack bucket = player.getItemInHand(hand);
        if (player.isShiftKeyDown() || !bucket.is(PlasticraftItems.LIQUID_HIGH_VISCOSITY_RESIN_BUCKET.get())) return false;
        if (!(player.level() instanceof ServerLevel level)) return false;
        if (reclaimClickedPatch(player, level, supportPos, attachmentFace)) {
            AdhesiveSelectionManager.clear(player);
            return true;
        }
        if (!canUseSupport(player, level, supportPos, attachmentFace)) return false;
        Entity target = AdhesiveSelectionManager.resolveServerSelection(player);
        if (target == null
            || target.hasData(PlasticraftAttachments.ENTITY_ADHESION)
            || target.hasData(PlasticraftAttachments.ADHESIVE_TRANSIT)) {
            return false;
        }
        Direction selectedFace = AdhesiveSelectionManager.getSelectedFace(player);
        if (!plan.valid()
            || plan.sourceFace() != (target instanceof AbstractPlasticEntity ? selectedFace : attachmentFace.getOpposite())
            || !plan.occupiedPos().equals(supportPos.relative(attachmentFace))) {
            return false;
        }
        if (!AdhesiveGroupTransform.isPlanClear(level, target, plan, player)) return false;
        if (!snapToPlanStart(level, target, plan, expectedStart)) return false;
        return applyBlockPlan(player, hand, level, target, supportPos, attachmentFace, plan);
    }

    private static boolean applyBlockPlan(
        Player player,
        InteractionHand hand,
        ServerLevel level,
        Entity target,
        BlockPos supportPos,
        Direction attachmentFace,
        AdhesivePathPlanner.Plan plan
    ) {
        if (!plan.valid() || !AdhesiveGroupTransform.isPlanClear(level, target, plan, player)) return false;
        EntityBondManager.prepareAlignedLeader(level, target);
        boolean plastic = target instanceof AbstractPlasticEntity;
        byte startOrientation = plastic
            ? ((AbstractPlasticEntity) target).getOrientation().pack()
            : PlasticEntityOrientation.DEFAULT.pack();
        byte targetOrientation = plan.targetOrientation() == null
            ? PlasticEntityOrientation.DEFAULT.pack()
            : plan.targetOrientation().pack();
        AdhesiveTransit transit = new AdhesiveTransit(
            supportPos,
            attachmentFace,
            BuiltInRegistries.BLOCK.getKey(level.getBlockState(supportPos).getBlock()),
            plan.sourceFace(),
            Optional.empty(),
            -1,
            Vec3.ZERO,
            plan.points(),
            level.getGameTime(),
            transitDuration(plan),
            target.isNoGravity(),
            plastic,
            startOrientation,
            targetOrientation
        );
        target.setData(PlasticraftAttachments.ADHESIVE_TRANSIT, transit);
        target.setNoGravity(true);
        target.setDeltaMovement(Vec3.ZERO);
        target.fallDistance = 0.0F;
        target.needsSync = true;
        target.syncVelocity = true;
        AdhesiveSelectionManager.clear(player);
        HighViscosityResinBucketItem.consumeGlue(player, hand);
        return true;
    }

    public static boolean placePatch(
        Player player,
        InteractionHand hand,
        BlockPos supportPos,
        Direction face
    ) {
        return placePatch(player, hand, supportPos, face, Vec3.ZERO);
    }

    public static boolean placePatch(Player player, InteractionHand hand, BlockPos supportPos, Direction face, Vec3 offset) {
        ItemStack bucket = player.getItemInHand(hand);
        if (player.isShiftKeyDown() || !bucket.is(PlasticraftItems.LIQUID_HIGH_VISCOSITY_RESIN_BUCKET.get())) {
            return false;
        }
        if (!(player.level() instanceof ServerLevel level)
            || AdhesiveSelectionManager.hasSelection(player)) {
            return false;
        }
        if (!canUseSupport(player, level, supportPos, face)) {
            return false;
        }
        // 服务端已按视线校验命中面，台阶等方块只占据相邻格的一部分。
        if (!BondedFallingBlocks.putPatch(level, supportPos, face, offset, player)) {
            return false;
        }
        HighViscosityResinBucketItem.consumeGlue(player, hand);
        level.playSound(
            null,
            supportPos,
            SoundEvents.HONEY_BLOCK.placeSound().orElseThrow(),
            SoundSource.PLAYERS,
            1.0F,
            0.9F + level.getRandom().nextFloat() * 0.2F
        );
        return true;
    }

    public static boolean hasAdhesiveOnFace(Entity target, Direction clickedWorldFace) {
        EntityAdhesion adhesion = target.getExistingDataOrNull(PlasticraftAttachments.ENTITY_ADHESION.get());
        if (adhesion != null && adhesion.attachmentFace().getOpposite() == clickedWorldFace) return true;
        return EntityBondManager.isFaceOccupied(target, AdhesiveFaces.storedFace(target, clickedWorldFace));
    }

    public static boolean reclaimEntity(
        Player player,
        InteractionHand hand,
        Entity target,
        Direction clickedWorldFace
    ) {
        if (player.isShiftKeyDown()
            || !player.getItemInHand(hand).is(PlasticraftItems.LIQUID_HIGH_VISCOSITY_RESIN_BUCKET.get())
            || !target.isAlive()
            || target == player
            || !player.isWithinEntityInteractionRange(target, 0.0D)
            || !hasAdhesiveOnFace(target, clickedWorldFace)) {
            return false;
        }
        if (!(player.level() instanceof ServerLevel level)) return true;

        EntityAdhesion adhesion = target.getExistingDataOrNull(PlasticraftAttachments.ENTITY_ADHESION.get());
        if (adhesion != null && adhesion.attachmentFace().getOpposite() == clickedWorldFace) {
            release(target);
            Entity leader = EntityBondManager.resolveLeader(level, target);
            if (leader != null && EntityBondManager.hasBonds(target)) EntityBondManager.prepareLeader(level, leader);
        } else {
            EntityBondManager.disconnectFace(
                level,
                target,
                AdhesiveFaces.storedFace(target, clickedWorldFace)
            );
            if (target.hasData(PlasticraftAttachments.ENTITY_ADHESION)) target.setNoGravity(true);
        }
        AdhesiveSelectionManager.clear(player);
        level.playSound(
            null,
            target.blockPosition(),
            SoundEvents.HONEY_BLOCK.breakSound().orElseThrow(),
            SoundSource.PLAYERS,
            1.0F,
            0.9F + level.getRandom().nextFloat() * 0.2F
        );
        return true;
    }

    public static boolean reclaimPatch(Player player, InteractionHand hand, SurfaceAdhesiveService.PatchHit target) {
        if (!(player.level() instanceof ServerLevel level) || player.isShiftKeyDown() || player.isSpectator()
            || !player.getItemInHand(hand).is(PlasticraftItems.LIQUID_HIGH_VISCOSITY_RESIN_BUCKET.get())
            || AdhesiveSelectionManager.hasSelection(player)) {
            return false;
        }
        var pos = target.pos();
        var patch = target.patch();
        var state = BondedFallingBlocks.getAdhesion(level, pos);
        double reach = player.blockInteractionRange() + 0.01;
        if (state == null || !state.matches(level.getBlockState(pos)) || !player.getAbilities().mayBuild
            || !level.getWorldBorder().isWithinBounds(pos) || !level.mayInteract(player, pos)
            || player.getEyePosition().distanceToSqr(target.point()) > reach * reach) {
            return false;
        }
        if (!state.patches().contains(patch)) {
            return patch.offset().equals(Vec3.ZERO) && reclaimClickedPatch(player, level, pos, patch.face());
        }
        if (!patch.canEditContacts(level, player, pos) || !BondedFallingBlocks.replacePatch(level, pos, patch, null)) {
            return false;
        }
        for (var id : patch.entities()) {
            var entity = level.getEntity(id);
            if (entity == null) {
                continue;
            }
            var adhesion = entity.getExistingDataOrNull(PlasticraftAttachments.ENTITY_ADHESION.get());
            if (adhesion != null && adhesion.supportPos().equals(pos) && adhesion.attachmentFace() == patch.face()
                && adhesion.patchOffset().filter(patch.offset()::equals).isPresent()) {
                release(entity, adhesion);
            }
        }
        if (patch.touches(patch.face()) && !BondedFallingBlocks.hasBlockBond(level, pos, patch.face())) {
            releaseBondedBlockAt(level, pos.relative(patch.face()), pos);
        }
        playReclaimSound(level, pos);
        return true;
    }

    private static boolean reclaimClickedPatch(
        Player player,
        ServerLevel level,
        BlockPos clickedPos,
        Direction clickedFace
    ) {
        BlockAdhesionState state = BondedFallingBlocks.getAdhesion(level, clickedPos);
        if (state == null || !state.hasDirectAdhesive(clickedFace) || !canUseSupport(player, level, clickedPos, clickedFace)) {
            return false;
        }
        reclaimFace(level, clickedPos, clickedFace);
        playReclaimSound(level, clickedPos);
        return true;
    }

    private static void playReclaimSound(ServerLevel level, BlockPos clickedPos) {
        level.playSound(
            null,
            clickedPos,
            SoundEvents.HONEY_BLOCK.breakSound().orElseThrow(),
            SoundSource.PLAYERS,
            1.0F,
            0.9F + level.getRandom().nextFloat() * 0.2F
        );
    }

    private static void reclaimFace(ServerLevel level, BlockPos supportPos, Direction face) {
        BlockAdhesionState state = BondedFallingBlocks.getAdhesion(level, supportPos);
        if (state == null) {
            return;
        }
        if (state.hasDirectEntityBond(face)) {
            List<Entity> attached = new ArrayList<>();
            for (Entity entity : level.getAllEntities()) {
                EntityAdhesion adhesion = entity.getExistingDataOrNull(PlasticraftAttachments.ENTITY_ADHESION.get());
                if (adhesion != null
                    && adhesion.supportPos().equals(supportPos)
                    && adhesion.attachmentFace() == face && adhesion.patchOffset().isEmpty()) {
                    attached.add(entity);
                }
            }
            for (Entity entity : attached) {
                release(entity);
            }
            BondedFallingBlocks.setEntityBond(level, supportPos, face, false);
        }
        if (state.hasDirectBond(face)) {
            BlockPos otherPos = supportPos.relative(face);
            BondedFallingBlocks.disconnect(level, supportPos, face);
            if (!BondedFallingBlocks.hasBlockBond(level, supportPos, face)) {
                releaseBondedBlockAt(level, supportPos, otherPos);
                releaseBondedBlockAt(level, otherPos, supportPos);
            }
        }
    }

    private static void releaseBondedBlockAt(ServerLevel level, BlockPos pos, BlockPos supportPos) {
        if (level.getBlockEntity(pos) instanceof BondedEntityBlockEntity bonded
            && bonded.isInitialized()
            && bonded.getSupportPos().equals(supportPos)) {
            bonded.release();
        }
    }

    public static boolean bondSelectedToEntity(
        Player player,
        InteractionHand hand,
        Entity supportEntity,
        Direction supportWorldFace
    ) {
        ItemStack bucket = player.getItemInHand(hand);
        if (player.isShiftKeyDown() || !bucket.is(PlasticraftItems.LIQUID_HIGH_VISCOSITY_RESIN_BUCKET.get())) return false;
        if (!(player.level() instanceof ServerLevel level)
            || !supportEntity.isAlive()
            || supportEntity.hasData(PlasticraftAttachments.ADHESIVE_TRANSIT)
            || !player.isWithinEntityInteractionRange(supportEntity, 0.0D)) {
            return false;
        }
        Entity selected = AdhesiveSelectionManager.resolveServerSelection(player);
        if (selected == null || selected == supportEntity || selected.hasData(PlasticraftAttachments.ADHESIVE_TRANSIT)) {
            return false;
        }
        Direction selectedFace = AdhesiveSelectionManager.getSelectedFace(player);
        Entity movingEntity = selected;
        Entity anchorEntity = supportEntity;
        Direction anchorWorldFace = supportWorldFace;
        Direction movingStoredFace = selectedFace;
        if (selected.hasData(PlasticraftAttachments.ENTITY_ADHESION)) {
            if (supportEntity.hasData(PlasticraftAttachments.ENTITY_ADHESION)) return false;
            movingEntity = supportEntity;
            anchorEntity = selected;
            anchorWorldFace = AdhesiveFaces.worldFace(selected, selectedFace);
            movingStoredFace = AdhesiveFaces.storedFace(supportEntity, supportWorldFace);
            if (hasAdhesiveOnFace(selected, anchorWorldFace)) return false;
        }
        AdhesivePathPlanner.Plan plan = AdhesivePathPlanner.planToEntity(
            level,
            movingEntity,
            player,
            anchorEntity,
            anchorWorldFace,
            movingStoredFace
        );
        if (!plan.valid()) {
            if (AdhesivePathPlanner.isOutOfRange(plan.directDistance())) {
                AdhesiveSelectionManager.clear(player);
            }
            return false;
        }
        return applyEntityPlan(
            player,
            hand,
            level,
            movingEntity,
            anchorEntity,
            anchorWorldFace,
            plan,
            null
        );
    }

    static boolean bondSelectedToEntityWithPlan(
        Player player,
        InteractionHand hand,
        Entity supportEntity,
        Direction supportWorldFace,
        AdhesivePathPlanner.Plan plan
    ) {
        return bondSelectedToEntityWithPlan(
            player,
            hand,
            supportEntity,
            supportWorldFace,
            plan,
            null,
            null
        );
    }

    static boolean bondSelectedToEntityWithPlan(
        Player player,
        InteractionHand hand,
        Entity supportEntity,
        Direction supportWorldFace,
        AdhesivePathPlanner.Plan plan,
        @Nullable Vec3 expectedMovingStart,
        @Nullable Vec3 expectedSupportStart
    ) {
        ItemStack bucket = player.getItemInHand(hand);
        if (player.isShiftKeyDown() || !bucket.is(PlasticraftItems.LIQUID_HIGH_VISCOSITY_RESIN_BUCKET.get())) return false;
        if (!(player.level() instanceof ServerLevel level)
            || !supportEntity.isAlive()
            || supportEntity.hasData(PlasticraftAttachments.ADHESIVE_TRANSIT)
            || !player.isWithinEntityInteractionRange(supportEntity, 0.0D)) {
            return false;
        }
        Entity selected = AdhesiveSelectionManager.resolveServerSelection(player);
        if (selected == null || selected == supportEntity || selected.hasData(PlasticraftAttachments.ADHESIVE_TRANSIT)) {
            return false;
        }
        Direction selectedFace = AdhesiveSelectionManager.getSelectedFace(player);
        Entity movingEntity = selected;
        Entity anchorEntity = supportEntity;
        Direction anchorWorldFace = supportWorldFace;
        Direction movingStoredFace = selectedFace;
        if (selected.hasData(PlasticraftAttachments.ENTITY_ADHESION)) {
            if (supportEntity.hasData(PlasticraftAttachments.ENTITY_ADHESION)) return false;
            movingEntity = supportEntity;
            anchorEntity = selected;
            anchorWorldFace = AdhesiveFaces.worldFace(selected, selectedFace);
            movingStoredFace = AdhesiveFaces.storedFace(supportEntity, supportWorldFace);
            if (hasAdhesiveOnFace(selected, anchorWorldFace)) return false;
        }
        if (!plan.valid()
            || plan.sourceFace() != (movingEntity instanceof AbstractPlasticEntity
                ? movingStoredFace
                : anchorWorldFace.getOpposite())) {
            return false;
        }
        if (!AdhesiveGroupTransform.isPlanClear(level, movingEntity, plan, player)) return false;
        if (!snapToPlanStart(level, movingEntity, plan, expectedMovingStart)) return false;
        return applyEntityPlan(
            player,
            hand,
            level,
            movingEntity,
            anchorEntity,
            anchorWorldFace,
            plan,
            expectedSupportStart
        );
    }

    private static boolean applyEntityPlan(
        Player player,
        InteractionHand hand,
        ServerLevel level,
        Entity movingEntity,
        Entity anchorEntity,
        Direction anchorWorldFace,
        AdhesivePathPlanner.Plan plan,
        @Nullable Vec3 supportStartPosition
    ) {
        if (!plan.valid() || !AdhesiveGroupTransform.isPlanClear(level, movingEntity, plan, player)) {
            return false;
        }
        EntityBondManager.prepareAlignedLeader(level, movingEntity);
        boolean plastic = movingEntity instanceof AbstractPlasticEntity;
        byte startOrientation = plastic
            ? ((AbstractPlasticEntity) movingEntity).getOrientation().pack()
            : PlasticEntityOrientation.DEFAULT.pack();
        byte targetOrientation = plan.targetOrientation() == null
            ? PlasticEntityOrientation.DEFAULT.pack()
            : plan.targetOrientation().pack();
        AdhesiveTransit transit = new AdhesiveTransit(
            anchorEntity.blockPosition(),
            anchorWorldFace,
            BuiltInRegistries.BLOCK.getKey(Blocks.AIR),
            plan.sourceFace(),
            Optional.of(anchorEntity.getUUID()),
            anchorEntity.getId(),
            supportStartPosition == null ? anchorEntity.position() : supportStartPosition,
            plan.points(),
            level.getGameTime(),
            transitDuration(plan),
            movingEntity.isNoGravity(),
            plastic,
            startOrientation,
            targetOrientation
        );
        movingEntity.setData(PlasticraftAttachments.ADHESIVE_TRANSIT, transit);
        movingEntity.setNoGravity(true);
        movingEntity.setDeltaMovement(Vec3.ZERO);
        movingEntity.fallDistance = 0.0F;
        movingEntity.needsSync = true;
        movingEntity.syncVelocity = true;
        AdhesiveSelectionManager.clear(player);
        HighViscosityResinBucketItem.consumeGlue(player, hand);
        return true;
    }

    private static boolean snapToPlanStart(
        ServerLevel level,
        Entity entity,
        AdhesivePathPlanner.Plan plan,
        @Nullable Vec3 expectedStart
    ) {
        if (plan.points().isEmpty()) return false;
        Vec3 planStart = plan.points().getFirst();
        if (expectedStart != null && expectedStart.distanceToSqr(planStart) > PLAN_START_EPSILON_SQR) {
            return false;
        }
        Vec3 displacement = planStart.subtract(entity.position());
        if (displacement.lengthSqr() > MAX_PLAN_START_DISPLACEMENT_SQR) return false;
        AdhesiveGroupTransform.Projection startProjection = AdhesiveGroupTransform.project(entity, planStart, null);
        if (!AdhesiveGroupTransform.isProjectionClearOfBlocks(level, startProjection)) return false;
        if (displacement.lengthSqr() <= PLAN_START_EPSILON_SQR) return true;

        EntityBondManager.prepareAlignedLeader(level, entity);
        for (Entity member : EntityBondManager.component(level, entity)) {
            member.setPos(member.position().add(displacement));
            member.setDeltaMovement(Vec3.ZERO);
            member.fallDistance = 0.0F;
            member.needsSync = true;
            member.syncVelocity = true;
        }
        EntityBondManager.updateLeaderOffsets(level, entity);
        return true;
    }

    public static void tickAdhesiveTransit(Entity entity, boolean validateAndComplete) {
        // 跨维度传送移除旧实体后仍会触发刻后事件，此时不能再为它投影牵引碰撞形状。
        if (entity.isRemoved()) {
            if (!entity.level().isClientSide()) TRANSIT_VALIDATIONS.remove(entity);
            return;
        }
        AdhesiveTransit transit = entity.getExistingDataOrNull(PlasticraftAttachments.ADHESIVE_TRANSIT.get());
        if (tickBlockificationHandoff(entity, transit, validateAndComplete)) return;
        if (transit == null) return;

        Entity supportEntity = resolveSupportEntity(entity, transit);
        if (transit.hasEntityTarget() && (supportEntity == null || !supportEntity.isAlive())) {
            if (validateAndComplete && !entity.level().isClientSide()) cancelTransit(entity, transit);
            return;
        }

        if (!validateAndComplete
            && !entity.level().isClientSide()
            && applyCachedTransitProjection(entity, transit, supportEntity)) {
            return;
        }

        if (validateAndComplete && !entity.level().isClientSide() && !transit.hasEntityTarget()) {
            BlockState supportState = entity.level().getBlockState(transit.supportPos());
            if (!transit.supportBlockId().equals(BuiltInRegistries.BLOCK.getKey(supportState.getBlock()))) {
                cancelTransit(entity, transit);
                return;
            }
        }

        double rawProgress = transit.rawProgress(entity.level().getGameTime(), 0.0F);
        double movementProgress = transit.easedProgress(entity.level().getGameTime(), 0.0F);
        Vec3 position = transit.positionAt(movementProgress, supportEntity);
        boolean reachesEndpoint = validateAndComplete
            && !entity.level().isClientSide()
            && rawProgress >= 1.0D;
        if (reachesEndpoint && transit.plastic()) {
            TRANSIT_VALIDATIONS.remove(entity);
            PlasticEntityOrientation targetOrientation = PlasticEntityOrientation.unpack(
                transit.targetOrientation()
            );
            AdhesiveGroupTransform.Projection targetProjection = AdhesiveGroupTransform.project(
                entity,
                position,
                targetOrientation
            );
            if (!AdhesiveGroupTransform.isProjectionClearOfBlocksAtFinalContact(
                entity.level(),
                targetProjection
            )) {
                cancelTransit(entity, transit);
                return;
            }
            applyTransitProjection(entity, position, transit.targetOrientation());
            completeTransit(entity, transit, supportEntity);
            return;
        }
        byte orientation = transit.plastic()
            && entity instanceof AbstractPlasticEntity plasticEntity
            && plasticEntity.getOrientation().pack() == transit.targetOrientation()
            ? transit.targetOrientation()
            : transit.startOrientation();
        if (!applyTransitProjectionSafely(entity, transit, position, movementProgress, supportEntity, orientation)) return;
        if (validateAndComplete && !entity.level().isClientSide() && rawProgress < 1.0D) {
            byte appliedOrientation = entity instanceof AbstractPlasticEntity plasticEntity
                ? plasticEntity.getOrientation().pack()
                : orientation;
            TRANSIT_VALIDATIONS.put(
                entity,
                new TransitValidation(
                    transit,
                    entity.level().getGameTime(),
                    supportEntity == null ? Vec3.ZERO : supportEntity.position(),
                    entity.position(),
                    appliedOrientation
                )
            );
        }
        if (reachesEndpoint) {
            TRANSIT_VALIDATIONS.remove(entity);
            completeTransit(entity, transit, supportEntity);
        }
    }

    private static boolean applyCachedTransitProjection(
        Entity entity,
        AdhesiveTransit transit,
        @Nullable Entity supportEntity
    ) {
        TransitValidation validation = TRANSIT_VALIDATIONS.get(entity);
        if (validation == null
            || validation.transit() != transit
            || validation.gameTime() != entity.level().getGameTime()
            || supportEntity != null
                && supportEntity.position().distanceToSqr(validation.supportPosition()) > 1.0E-10D) {
            return false;
        }
        applyTransitProjection(entity, validation.position(), validation.orientation());
        return true;
    }

    private static boolean applyTransitProjectionSafely(
        Entity entity,
        AdhesiveTransit transit,
        Vec3 desiredPosition,
        double desiredProgress,
        @Nullable Entity supportEntity,
        byte orientation
    ) {
        if (entity.level().isClientSide()) {
            applyTransitProjection(entity, desiredPosition, orientation);
            return true;
        }
        TransitAdvance advance = findTransitAdvance(
            entity,
            transit,
            desiredPosition,
            desiredProgress,
            supportEntity,
            orientation
        );
        if (!advance.blocked()) {
            applyTransitProjection(entity, desiredPosition, orientation);
            return true;
        }
        if (transit.plastic() && orientation != transit.targetOrientation()) {
            TransitAdvance rotatedAdvance = findTransitAdvance(
                entity,
                transit,
                desiredPosition,
                desiredProgress,
                supportEntity,
                transit.targetOrientation()
            );
            if (!rotatedAdvance.blocked()) {
                applyTransitProjection(entity, desiredPosition, transit.targetOrientation());
                return true;
            }
        }
        byte stopOrientation = isTransitProjectionClear(entity, advance.position(), transit.startOrientation())
            ? transit.startOrientation()
            : orientation;
        cancelTransit(entity, transit, advance.position(), stopOrientation);
        return false;
    }

    private static TransitAdvance findTransitAdvance(
        Entity entity,
        AdhesiveTransit transit,
        Vec3 desiredPosition,
        double desiredProgress,
        @Nullable Entity supportEntity,
        byte orientation
    ) {
        Vec3 currentPosition = entity.position();
        if (!isTransitProjectionClear(entity, transit, currentPosition, orientation)) {
            return new TransitAdvance(currentPosition, true);
        }

        double currentProgress = transit.closestPathProgress(currentPosition, supportEntity);
        Vec3 currentPathPosition = transit.positionAt(currentProgress, supportEntity);
        if (currentProgress <= desiredProgress + TRANSIT_PATH_PROGRESS_EPSILON
            && currentPosition.distanceToSqr(currentPathPosition) <= TRANSIT_PATH_ALIGNMENT_DISTANCE_SQR) {
            return findTransitAdvanceAlongPath(
                entity,
                transit,
                currentPosition,
                currentPathPosition,
                currentProgress,
                desiredPosition,
                desiredProgress,
                supportEntity,
                orientation
            );
        }
        return findStraightTransitAdvance(entity, currentPosition, desiredPosition, orientation, transit);
    }

    private static TransitAdvance findTransitAdvanceAlongPath(
        Entity entity,
        AdhesiveTransit transit,
        Vec3 currentPosition,
        Vec3 currentPathPosition,
        double currentProgress,
        Vec3 desiredPosition,
        double desiredProgress,
        @Nullable Entity supportEntity,
        byte orientation
    ) {
        TransitAdvance alignment = findStraightTransitAdvance(
            entity,
            currentPosition,
            currentPathPosition,
            orientation,
            null
        );
        if (alignment.blocked() || desiredProgress - currentProgress <= TRANSIT_PATH_PROGRESS_EPSILON) {
            return alignment;
        }

        double pathDistance = transit.pathLength() * (desiredProgress - currentProgress);
        int steps = Math.max(1, (int) Math.ceil(pathDistance / TRANSIT_COLLISION_SAMPLE_STEP));
        double lastClearProgress = currentProgress;
        for (int step = 1; step <= steps; step++) {
            double candidateProgress = currentProgress
                + (desiredProgress - currentProgress) * step / (double) steps;
            Vec3 candidate = transit.positionAt(candidateProgress, supportEntity);
            if (isTransitProjectionClear(entity, transit, candidate, orientation)) {
                lastClearProgress = candidateProgress;
                continue;
            }
            return new TransitAdvance(
                refineTransitStopProgress(
                    entity,
                    transit,
                    lastClearProgress,
                    candidateProgress,
                    supportEntity,
                    orientation
                ),
                true
            );
        }
        return new TransitAdvance(desiredPosition, false);
    }

    private static TransitAdvance findStraightTransitAdvance(
        Entity entity,
        Vec3 currentPosition,
        Vec3 desiredPosition,
        byte orientation,
        @Nullable AdhesiveTransit transit
    ) {
        double distance = currentPosition.distanceTo(desiredPosition);
        if (distance <= 1.0E-10D) return new TransitAdvance(currentPosition, false);

        int steps = Math.max(1, (int) Math.ceil(distance / TRANSIT_COLLISION_SAMPLE_STEP));
        Vec3 lastClear = currentPosition;
        for (int step = 1; step <= steps; step++) {
            Vec3 candidate = currentPosition.lerp(desiredPosition, step / (double) steps);
            if (isTransitProjectionClear(entity, transit, candidate, orientation)) {
                lastClear = candidate;
                continue;
            }
            return new TransitAdvance(
                refineTransitStopPosition(entity, lastClear, candidate, orientation, transit),
                true
            );
        }
        return new TransitAdvance(desiredPosition, false);
    }

    private static Vec3 refineTransitStopProgress(
        Entity entity,
        AdhesiveTransit transit,
        double clearProgress,
        double blockedProgress,
        @Nullable Entity supportEntity,
        byte orientation
    ) {
        double clear = clearProgress;
        double blocked = blockedProgress;
        for (int step = 0; step < TRANSIT_COLLISION_REFINEMENT_STEPS; step++) {
            double candidate = (clear + blocked) * 0.5D;
            if (isTransitProjectionClear(entity, transit, transit.positionAt(candidate, supportEntity), orientation)) {
                clear = candidate;
            } else {
                blocked = candidate;
            }
        }
        return transit.positionAt(clear, supportEntity);
    }

    private static Vec3 refineTransitStopPosition(
        Entity entity,
        Vec3 clearPosition,
        Vec3 blockedPosition,
        byte orientation,
        @Nullable AdhesiveTransit transit
    ) {
        Vec3 clear = clearPosition;
        Vec3 blocked = blockedPosition;
        for (int step = 0; step < TRANSIT_COLLISION_REFINEMENT_STEPS; step++) {
            Vec3 candidate = clear.lerp(blocked, 0.5D);
            if (isTransitProjectionClear(entity, transit, candidate, orientation)) {
                clear = candidate;
            } else {
                blocked = candidate;
            }
        }
        return clear;
    }

    private static boolean isTransitProjectionClear(Entity entity, Vec3 position, byte orientation) {
        return isTransitProjectionClear(entity, null, position, orientation);
    }

    private static boolean isTransitProjectionClear(
        Entity entity,
        @Nullable AdhesiveTransit transit,
        Vec3 position,
        byte orientation
    ) {
        PlasticEntityOrientation rootOrientation = entity instanceof AbstractPlasticEntity
            ? PlasticEntityOrientation.unpack(orientation)
            : null;
        AdhesiveGroupTransform.Projection projection = AdhesiveGroupTransform.project(entity, position, rootOrientation);
        return transit != null && position.distanceToSqr(transit.targetPosition()) < 1.0E-8D
            ? AdhesiveGroupTransform.isProjectionClearOfBlocksAtFinalContact(entity.level(), projection)
            : AdhesiveGroupTransform.isProjectionClearOfBlocks(entity.level(), projection);
    }

    private record TransitAdvance(Vec3 position, boolean blocked) {
    }

    private record TransitValidation(
        AdhesiveTransit transit,
        long gameTime,
        Vec3 supportPosition,
        Vec3 position,
        byte orientation
    ) {
    }

    private static void completeTransit(
        Entity entity,
        AdhesiveTransit transit,
        Entity supportEntity
    ) {
        if (!(entity.level() instanceof ServerLevel level)) return;
        if (transit.hasEntityTarget()) {
            if (supportEntity == null) {
                cancelTransit(entity, transit);
                return;
            }
            if (entity instanceof AbstractPlasticEntity plasticEntity
                && !plasticEntity.plasticraft$canOccupyBlocks(
                    plasticEntity.getOrientation(),
                    plasticEntity.position()
                )) {
                cancelTransit(entity, transit);
                return;
            }
            Direction supportStoredFace = AdhesiveFaces.storedFace(supportEntity, transit.attachmentFace());
            if (AdhesiveGroupBlockifier.shouldBlockifyEntityTarget(level, entity, supportEntity)) {
                if (!AdhesiveGroupBlockifier.blockifyEntityTarget(
                    level,
                    entity,
                    supportEntity,
                    transit.originalNoGravity()
                )) {
                    cancelTransit(entity, transit);
                    return;
                }
                level.playSound(
                    null,
                    supportEntity.blockPosition(),
                    SoundEvents.HONEY_BLOCK.placeSound().orElseThrow(),
                    SoundSource.PLAYERS,
                    1.0F,
                    0.9F + level.getRandom().nextFloat() * 0.2F
                );
                return;
            }
            if (!EntityBondManager.connect(
                level,
                entity,
                transit.sourceFace(),
                supportEntity,
                supportStoredFace,
                transit.originalNoGravity()
            )) {
                cancelTransit(entity, transit);
                return;
            }
            Entity leader = EntityBondManager.resolveLeader(level, supportEntity);
            if (leader != null) EntityBondManager.prepareAlignedLeader(level, leader);
            entity.removeData(PlasticraftAttachments.ADHESIVE_TRANSIT);
            level.playSound(
                null,
                supportEntity.blockPosition(),
                SoundEvents.HONEY_BLOCK.placeSound().orElseThrow(),
                SoundSource.PLAYERS,
                1.0F,
                0.9F + level.getRandom().nextFloat() * 0.2F
            );
            return;
        }
        if (entity instanceof AbstractPlasticEntity plasticEntity
            && AdhesiveGroupBlockifier.isPlasticGroup(level, plasticEntity)) {
            if (!AdhesiveGroupBlockifier.blockifyPlasticGroup(level, plasticEntity, transit)) {
                cancelTransit(entity, transit);
                return;
            }
            level.playSound(
                null,
                transit.supportPos(),
                SoundEvents.HONEY_BLOCK.placeSound().orElseThrow(),
                SoundSource.PLAYERS,
                1.0F,
                0.9F + level.getRandom().nextFloat() * 0.2F
            );
            return;
        }
        if (entity instanceof FallingGiantAnvilEntity giantAnvil) {
            if (!bondGiantAnvil(
                level,
                giantAnvil,
                transit.supportPos(),
                transit.attachmentFace(),
                null
            )) {
                cancelTransit(entity, transit);
                return;
            }
            markBlockificationHandoff(entity);
            level.playSound(
                null,
                transit.supportPos(),
                SoundEvents.HONEY_BLOCK.placeSound().orElseThrow(),
                SoundSource.PLAYERS,
                1.0F,
                0.9F + level.getRandom().nextFloat() * 0.2F
            );
            return;
        }
        boolean blockifies = AdhesiveFallingBlockBehavior.canBlockifyComponent(level, entity);
        if (!blockifies) entity.removeData(PlasticraftAttachments.ADHESIVE_TRANSIT);
        boolean bonded = blockifies && entity instanceof AbstractPlasticEntity plasticEntity
            ? bondPlasticEntity(
                level,
                plasticEntity,
                transit.supportPos(),
                transit.attachmentFace(),
                PlasticEntityOrientation.unpack(transit.targetOrientation()),
                transit.sourceFace(),
                transit.originalNoGravity(),
                null
            )
            : blockifies
                ? bondFallingBlock(
                    level,
                    (FallingBlockEntity) entity,
                    transit.supportPos(),
                    transit.attachmentFace(),
                    null
                )
                : bondOrdinaryEntity(level, entity, transit);
        if (!bonded) {
            cancelTransit(entity, transit);
            return;
        }

        if (blockifies) {
            // 先让目标方块同步一整刻，再移除实体，避免客户端在两种渲染之间出现空帧。
            markBlockificationHandoff(entity);
        }

        level.playSound(
            null,
            transit.supportPos(),
            SoundEvents.HONEY_BLOCK.placeSound().orElseThrow(),
            SoundSource.PLAYERS,
            1.0F,
            0.9F + level.getRandom().nextFloat() * 0.2F
        );
    }

    private static int transitDuration(AdhesivePathPlanner.Plan plan) {
        double pathLength = 0.0D;
        for (int index = 1; index < plan.points().size(); index++) {
            pathLength += plan.points().get(index - 1).distanceTo(plan.points().get(index));
        }
        double normalizedDistance = Math.clamp(
            (pathLength - MIN_TRANSIT_DISTANCE)
                / (AdhesivePathPlanner.MAX_DISTANCE - MIN_TRANSIT_DISTANCE),
            0.0D,
            1.0D
        );
        return MIN_TRANSIT_TICKS
            + (int) Math.ceil(normalizedDistance * (MAX_TRANSIT_TICKS - MIN_TRANSIT_TICKS));
    }

    /** 方块已经持有库存，旧实体只在方块更新送达前保留一帧显示。 */
    public static boolean isBlockified(Entity entity) {
        return (entity instanceof FallingBlockEntity || entity instanceof FallingGiantAnvilEntity)
            && entity.level() instanceof ServerLevel && entity.getPersistentData().contains(TAG_BLOCKIFICATION_HANDOFF);
    }

    private static boolean tickBlockificationHandoff(
        Entity entity,
        @Nullable AdhesiveTransit transit,
        boolean validateAndComplete
    ) {
        if (!isBlockified(entity)) {
            return false;
        }
        CompoundTag persistentData = entity.getPersistentData();

        if (transit == null) {
            holdAtCurrentPosition(entity);
        } else {
            holdAtTransitTarget(entity, transit);
        }
        long blockPlacedGameTime = persistentData.getLongOr(TAG_BLOCKIFICATION_HANDOFF, 0L);
        if (validateAndComplete && entity.level().getGameTime() > blockPlacedGameTime) {
            persistentData.remove(TAG_BLOCKIFICATION_HANDOFF);
            entity.removeData(PlasticraftAttachments.ADHESIVE_TRANSIT);
            entity.discard();
        }
        return true;
    }

    static void markBlockificationHandoff(Entity entity) {
        if (!(entity.level() instanceof ServerLevel level)) return;
        onBlockified(entity);
        entity.getPersistentData().putLong(TAG_BLOCKIFICATION_HANDOFF, level.getGameTime());
        holdAtCurrentPosition(entity);
    }

    static void onBlockified(Entity entity) {
        if (!entity.level().isClientSide()) TRANSIT_VALIDATIONS.remove(entity);
        if (entity.hasData(PlasticraftAttachments.ADHESIVE_TRANSIT)) {
            entity.removeData(PlasticraftAttachments.ADHESIVE_TRANSIT);
        }
    }

    public static void onEntityRemoved(Entity entity, Entity.RemovalReason reason) {
        if (!(entity.level() instanceof ServerLevel level)) {
            return;
        }
        TRANSIT_VALIDATIONS.remove(entity);
        if (!reason.shouldDestroy() && reason != Entity.RemovalReason.CHANGED_DIMENSION) {
            return;
        }
        entity.removeData(PlasticraftAttachments.ADHESIVE_TRANSIT);
        EntityAdhesion adhesion = entity.getExistingDataOrNull(PlasticraftAttachments.ENTITY_ADHESION.get());
        if (adhesion != null) {
            release(entity, adhesion);
        }
        if (EntityBondManager.hasBonds(entity)) {
            EntityBondManager.disconnectEntity(level, entity);
        }
    }

    private static void holdAtCurrentPosition(Entity entity) {
        entity.setNoGravity(true);
        entity.setDeltaMovement(Vec3.ZERO);
        entity.setOnGround(false);
        entity.fallDistance = 0.0F;
        entity.needsSync = true;
        entity.syncVelocity = true;
    }

    private static void holdAtTransitTarget(Entity entity, AdhesiveTransit transit) {
        entity.setNoGravity(true);
        entity.setDeltaMovement(Vec3.ZERO);
        entity.setOnGround(false);
        entity.fallDistance = 0.0F;
        applyTransitProjection(entity, transit.targetPosition(), transit.targetOrientation());
    }

    private static Entity resolveSupportEntity(Entity movingEntity, AdhesiveTransit transit) {
        if (!transit.hasEntityTarget()) return null;
        Entity byId = movingEntity.level().getEntity(transit.supportEntityId());
        if (byId != null
            && transit.supportEntityUuid().filter(byId.getUUID()::equals).isPresent()) {
            return byId;
        }
        return movingEntity.level() instanceof ServerLevel serverLevel
            ? transit.supportEntityUuid().map(serverLevel::getEntity).orElse(null)
            : null;
    }

    public static void tickBondedEntity(Entity entity, boolean validateSupport) {
        Entity elasticRoot = elasticRoot(entity);
        AdhesiveElasticMotion elastic = elasticRoot.getExistingDataOrNull(
            PlasticraftAttachments.ADHESIVE_ELASTIC_MOTION.get()
        );
        if (elastic != null) {
            if (elasticRoot == entity && validateSupport && !entity.level().isClientSide()) {
                tickElasticMotion(elasticRoot, elastic);
            }
            return;
        }

        EntityAdhesion adhesion = entity.getExistingDataOrNull(PlasticraftAttachments.ENTITY_ADHESION.get());
        if (adhesion == null) return;

        PistonAdhesionController.MotionTarget pistonTarget = PistonAdhesionController.entityTarget(entity, adhesion);
        if (pistonTarget != null) {
            enforce(entity, pistonTarget.position());
            return;
        }

        if (validateSupport
            && !entity.level().isClientSide()) {
            boolean movedAway = elastic == null
                && entity.position().distanceToSqr(adhesion.fixedPosition()) > 0.25D;
            boolean supportChanged = entity.level().hasChunkAt(adhesion.supportPos())
                && !adhesion.supportBlockId().equals(BuiltInRegistries.BLOCK.getKey(
                    entity.level().getBlockState(adhesion.supportPos()).getBlock()
                ));
            if (!supportChanged && adhesion.patchOffset().isPresent() && entity.level().hasChunkAt(adhesion.supportPos())) {
                var patch = adhesion.patch(entity.level());
                supportChanged = patch == null || !patch.entities().contains(entity.getUUID());
            }
            if (movedAway || supportChanged) {
                release(entity, adhesion);
                return;
            }
        }
        enforce(entity, adhesion);
    }

    public static boolean beginElasticMotion(Entity entity) {
        return beginElasticMotion(entity, MIN_ELASTIC_KNOCKBACK);
    }

    public static boolean beginElasticMotion(Entity entity, double knockbackStrength) {
        Entity reboundRoot = prepareKnockback(entity, knockbackStrength);
        return reboundRoot.hasData(PlasticraftAttachments.ADHESIVE_ELASTIC_MOTION);
    }

    public static boolean isElasticMotion(Entity entity) {
        return entity.hasData(PlasticraftAttachments.ADHESIVE_ELASTIC_MOTION);
    }

    public static boolean isGroupElasticMotion(Entity entity) {
        return elasticRoot(entity).hasData(PlasticraftAttachments.ADHESIVE_ELASTIC_MOTION);
    }

    public static Entity prepareKnockback(Entity entity, double knockbackStrength) {
        if (!(entity.level() instanceof ServerLevel level)) return entity;

        Entity blockAnchor = findBlockAnchor(entity);
        if (blockAnchor == null) {
            if (EntityBondManager.hasBonds(entity)) EntityBondManager.prepareLeader(level, entity);
            return entity;
        }

        if (EntityBondManager.hasBonds(blockAnchor)) EntityBondManager.prepareLeader(level, blockAnchor);
        if (knockbackStrength < MIN_ELASTIC_KNOCKBACK) return blockAnchor;

        EntityAdhesion adhesion = blockAnchor.getExistingDataOrNull(PlasticraftAttachments.ENTITY_ADHESION.get());
        if (adhesion == null) return blockAnchor;
        AdhesiveElasticMotion current = blockAnchor.getExistingDataOrNull(
            PlasticraftAttachments.ADHESIVE_ELASTIC_MOTION.get()
        );
        long gameTime = blockAnchor.level().getGameTime();
        int duration = elasticDuration(knockbackStrength);
        AdhesiveElasticMotion motion = current == null
            ? new AdhesiveElasticMotion(
                adhesion.fixedPosition(),
                gameTime,
                duration,
                blockAnchor.isNoGravity()
            )
            : current.restarted(gameTime, duration);
        blockAnchor.setData(PlasticraftAttachments.ADHESIVE_ELASTIC_MOTION, motion);
        blockAnchor.setNoGravity(true);
        blockAnchor.needsSync = true;
        blockAnchor.syncVelocity = true;
        return blockAnchor;
    }

    public static void applyKnockback(Entity entity, double strength, double ratioX, double ratioZ) {
        if (entity instanceof LivingEntity living) {
            living.knockback(strength, ratioX, ratioZ, entity.damageSources().generic(), 0);
        } else {
            entity.push(-ratioX * strength, 0.1D, -ratioZ * strength);
        }
        entity.needsSync = true;
        entity.syncVelocity = true;
    }

    private static void tickElasticMotion(Entity entity, AdhesiveElasticMotion motion) {
        Vec3 anchor = elasticAnchor(entity, motion);
        long elapsed = entity.level().getGameTime() - motion.startedGameTime();
        Vec3 displacement = entity.position().subtract(anchor);
        if (elapsed >= motion.durationTicks()
            || elapsed >= 4
                && displacement.lengthSqr() < 2.5E-3D
                && entity.getDeltaMovement().lengthSqr() < 2.5E-3D) {
            finishElasticMotion(entity, motion, anchor);
            return;
        }

        Vec3 velocity = entity.getDeltaMovement()
            .scale(ELASTIC_DAMPING)
            .add(displacement.scale(-ELASTIC_SPRING));
        double speed = velocity.length();
        if (speed > ELASTIC_MAX_SPEED) velocity = velocity.scale(ELASTIC_MAX_SPEED / speed);
        entity.setDeltaMovement(velocity);
        entity.setNoGravity(true);
        entity.fallDistance = 0.0F;
        entity.needsSync = true;
        entity.syncVelocity = true;
    }

    private static int elasticDuration(double knockbackStrength) {
        double ratio = Math.max(1.0D, knockbackStrength / MIN_ELASTIC_KNOCKBACK);
        return Math.min(20, 9 + (int) Math.ceil(Math.log(ratio) * 4.0D));
    }

    private static void finishElasticMotion(Entity entity, AdhesiveElasticMotion motion, Vec3 anchor) {
        entity.setPos(anchor);
        entity.setDeltaMovement(Vec3.ZERO);
        entity.removeData(PlasticraftAttachments.ADHESIVE_ELASTIC_MOTION);
        entity.setNoGravity(motion.originalNoGravity());
        entity.fallDistance = 0.0F;
        EntityBondManager.synchronizeComponent(entity);
        entity.needsSync = true;
        entity.syncVelocity = true;
    }

    private static Entity elasticRoot(Entity entity) {
        Entity leader = EntityBondManager.resolveLeader(entity.level(), entity);
        return leader == null || !leader.isAlive() ? entity : leader;
    }

    private static @Nullable Entity findBlockAnchor(Entity entity) {
        if (entity.hasData(PlasticraftAttachments.ENTITY_ADHESION)) return entity;
        for (Entity member : EntityBondManager.component(entity.level(), entity)) {
            if (member.hasData(PlasticraftAttachments.ENTITY_ADHESION)) return member;
        }
        return null;
    }

    private static Vec3 elasticAnchor(Entity entity, AdhesiveElasticMotion motion) {
        EntityAdhesion adhesion = entity.getExistingDataOrNull(PlasticraftAttachments.ENTITY_ADHESION.get());
        if (adhesion != null) return adhesion.fixedPosition();
        EntityBondState bonds = EntityBondManager.get(entity);
        if (bonds != null && !bonds.leaderUuid().equals(entity.getUUID())) {
            Entity leader = EntityBondManager.resolveLeader(entity.level(), entity);
            if (leader != null) return leader.position().add(bonds.offsetFromLeader());
        }
        return motion.anchor();
    }

    public static void release(Entity entity) {
        AdhesiveTransit transit = entity.getExistingDataOrNull(PlasticraftAttachments.ADHESIVE_TRANSIT.get());
        if (transit != null) cancelTransit(entity, transit);
        EntityAdhesion adhesion = entity.getExistingDataOrNull(PlasticraftAttachments.ENTITY_ADHESION.get());
        if (adhesion != null) release(entity, adhesion);
    }

    private static boolean connectPlaced(ServerLevel level, BlockPos support, BlockPos placed, @Nullable ResinPatch patch) {
        if (patch == null) {
            return BondedFallingBlocks.connect(level, support, placed);
        }
        BondedFallingBlocks.blockPlaced(level, placed);
        var state = BondedFallingBlocks.getAdhesion(level, support);
        var current = state == null ? null : state.patch(patch.face(), patch.offset());
        return current != null && (current.touches(patch.face()) || BondedFallingBlocks.attachBlock(level, support, current, placed));
    }

    private static boolean bondPlasticEntity(
        ServerLevel level,
        AbstractPlasticEntity entity,
        BlockPos supportPos,
        Direction attachmentFace,
        PlasticEntityOrientation orientation,
        Direction localFace,
        boolean originalNoGravity,
        @Nullable ResinPatch patch
    ) {
        BlockPos occupiedPos = supportPos.relative(attachmentFace);
        BlockState replacedState = level.getBlockState(occupiedPos);
        if (!replacedState.canBeReplaced()) return false;

        BlockState displayState = entity.getDisplayState();
        if (!(displayState.getBlock() instanceof AbstractPlasticEntityBlock<?>)) return false;
        BlockState fixedState = orientation.applyToState(displayState)
            .setValue(AbstractPlasticEntityBlock.BONDED, true);
        Set<UUID> ignoredEntities = new HashSet<>();
        for (Entity member : EntityBondManager.component(level, entity)) {
            ignoredEntities.add(member.getUUID());
        }
        Vec3 targetPosition = entity.plasticraft$placementPosition(occupiedPos, orientation, localFace);
        VoxelShape targetCollision = entity.plasticraft$getGeometry()
            .collisionBoxAt(targetPosition, orientation)
            .shape();
        if (!isPlasticPlacementUnobstructed(level, targetCollision, ignoredEntities)) return false;
        if (!level.setBlock(occupiedPos, fixedState, Block.UPDATE_ALL)) return false;
        if (!(level.getBlockEntity(occupiedPos) instanceof BondedEntityBlockEntity bonded)
            || !bonded.initialize(entity, displayState, attachmentFace, orientation, originalNoGravity)) {
            level.setBlock(occupiedPos, replacedState, Block.UPDATE_ALL);
            return false;
        }
        if (!connectPlaced(level, supportPos, occupiedPos, patch)) {
            level.setBlock(occupiedPos, replacedState, Block.UPDATE_ALL);
            return false;
        }
        EntityBondManager.disconnectEntity(level, entity);
        return true;
    }

    private static boolean bondFallingBlock(
        ServerLevel level,
        FallingBlockEntity entity,
        BlockPos supportPos,
        Direction attachmentFace,
        @Nullable ResinPatch patch
    ) {
        BlockPos occupiedPos = supportPos.relative(attachmentFace);
        BlockState replacedState = level.getBlockState(occupiedPos);
        if (!replacedState.canBeReplaced()) return false;

        BlockState fixedState = entity.blockState;
        if (!isPlacementUnobstructed(level, entity, occupiedPos, fixedState)) return false;
        boolean pistonMovable = fixedState.getPistonPushReaction() == PushReaction.PUSH_PULL
            && entity.getPistonPushReaction() == PushReaction.PUSH_PULL
            && !(fixedState.getBlock() instanceof AnvilBlock);
        if (!level.setBlock(occupiedPos, fixedState, Block.UPDATE_ALL)) {
            return false;
        }
        BondedFallingBlocks.put(level, occupiedPos, new BondedFallingBlockInfo(
            fixedState,
            supportPos,
            BuiltInRegistries.BLOCK.getKey(level.getBlockState(supportPos).getBlock()),
            pistonMovable
        ));
        if (!connectPlaced(level, supportPos, occupiedPos, patch)) {
            BondedFallingBlocks.remove(level, occupiedPos);
            level.setBlock(occupiedPos, replacedState, Block.UPDATE_ALL);
            return false;
        }
        return true;
    }

    private static boolean bondOrdinaryEntity(
        ServerLevel level,
        Entity target,
        AdhesiveTransit transit
    ) {
        if (!level.hasChunkAt(transit.supportPos())
            || !transit.supportBlockId().equals(BuiltInRegistries.BLOCK.getKey(
                level.getBlockState(transit.supportPos()).getBlock()
            ))) {
            return false;
        }
        AABB box = target.getBoundingBox();
        Vec3 fixedPosition = transit.targetPosition();
        AABB movedBox = box.move(fixedPosition.subtract(target.position()));
        if (!level.getWorldBorder().isWithinBounds(movedBox)) return false;
        if (!level.noCollision(target, movedBox.deflate(1.0E-5D))) return false;

        EntityAdhesion adhesion = new EntityAdhesion(
            transit.supportPos(),
            transit.attachmentFace(),
            transit.supportBlockId(),
            fixedPosition,
            transit.originalNoGravity()
        );
        target.setData(PlasticraftAttachments.ENTITY_ADHESION, adhesion);
        if (!BondedFallingBlocks.setEntityBond(level, transit.supportPos(), transit.attachmentFace(), true)) {
            target.removeData(PlasticraftAttachments.ENTITY_ADHESION);
            return false;
        }
        enforce(target, adhesion);
        return true;
    }

    public static boolean bondEntityFromPatch(
        ServerLevel level,
        Entity target,
        BlockPos supportPos,
        Direction attachmentFace
    ) {
        var state = BondedFallingBlocks.getAdhesion(level, supportPos);
        if (state != null) {
            for (var patch : state.patches()) {
                if (patch.face() == attachmentFace && bondEntityFromPatch(level, target, supportPos, patch)) {
                    return true;
                }
            }
        }
        return false;
    }

    static boolean bondEntityFromPatch(ServerLevel level, Entity target, BlockPos supportPos, ResinPatch patch) {
        Direction attachmentFace = patch.face();
        if (!target.isAlive()
            || target instanceof Player
            || target.hasData(PlasticraftAttachments.ENTITY_ADHESION)
            || target.hasData(PlasticraftAttachments.ADHESIVE_TRANSIT)
            || EntityBondManager.hasBonds(target)
            || !SurfaceAdhesiveService.hasUncoveredContact(level, target, supportPos, attachmentFace, patch.exposedBounds(supportPos))) {
            return false;
        }
        Vec3 offset = patch.offset();
        // 内凹面与相邻方块格之间有空隙，保留实体形态才能贴住实际表面。
        boolean flush = Math.abs(offset.get(attachmentFace.getAxis())) < 1e-6;
        boolean bonded;
        switch (target) {
            case FallingGiantAnvilEntity giantAnvil when flush ->
                bonded = bondGiantAnvil(level, giantAnvil, supportPos, attachmentFace, patch);
            case AbstractPlasticEntity plasticEntity when flush -> bonded = bondPlasticEntity(
                level,
                plasticEntity,
                supportPos,
                attachmentFace,
                plasticEntity.getOrientation(),
                plasticEntity.getOrientation().localDirection(attachmentFace.getOpposite()),
                plasticEntity.isNoGravity(),
                patch
            );
            case FallingBlockEntity fallingBlock when flush ->
                bonded = bondFallingBlock(level, fallingBlock, supportPos, attachmentFace, patch);
            default -> {
                Vec3 fixedPosition = alignToSupportFace(target, supportPos, attachmentFace, offset);
                EntityAdhesion adhesion = new EntityAdhesion(
                    supportPos,
                    attachmentFace,
                    BuiltInRegistries.BLOCK.getKey(level.getBlockState(supportPos).getBlock()),
                    fixedPosition,
                    target.isNoGravity(),
                    patch.invisible(),
                    Optional.of(offset)
                );
                target.setData(PlasticraftAttachments.ENTITY_ADHESION, adhesion);
                bonded = BondedFallingBlocks.replacePatch(level, supportPos, patch, patch.withEntity(target.getUUID(), true));
                if (bonded) {
                    enforce(target, adhesion);
                } else {
                    target.removeData(PlasticraftAttachments.ENTITY_ADHESION);
                }
            }
        }
        if (!bonded) {
            return false;
        }

        if (flush && target instanceof FallingBlockEntity) {
            target.discard();
        }
        level.playSound(
            null,
            supportPos,
            SoundEvents.HONEY_BLOCK.placeSound().orElseThrow(),
            SoundSource.BLOCKS,
            0.8F,
            0.9F + level.getRandom().nextFloat() * 0.2F
        );
        return true;
    }

    private static Vec3 alignToSupportFace(Entity entity, BlockPos supportPos, Direction face, Vec3 patchOffset) {
        AABB box = entity.getBoundingBox();
        double plane = Vec3.atCenterOf(supportPos).relative(face, 0.5).add(patchOffset).get(face.getAxis());
        double offset = switch (face.getAxis()) {
            case X -> plane - (face == Direction.EAST ? box.minX : box.maxX);
            case Y -> plane - (face == Direction.UP ? box.minY : box.maxY);
            case Z -> plane - (face == Direction.SOUTH ? box.minZ : box.maxZ);
        };
        return entity.position().add(
            face.getAxis() == Direction.Axis.X ? offset : 0.0D,
            face.getAxis() == Direction.Axis.Y ? offset : 0.0D,
            face.getAxis() == Direction.Axis.Z ? offset : 0.0D
        );
    }

    private static boolean bondGiantAnvil(
        ServerLevel level,
        FallingGiantAnvilEntity entity,
        BlockPos supportPos,
        Direction attachmentFace,
        @Nullable ResinPatch patch
    ) {
        if (!(entity.getBlockState().getBlock() instanceof GiantAnvilBlock giantAnvil)
            || EntityBondManager.component(level, entity).size() != 1) {
            return false;
        }
        BlockPos bottomCenter = BlockPos.containing(
            entity.getX(),
            entity.getBoundingBox().minY + 1.0E-4D,
            entity.getZ()
        );
        BlockPos adhesivePart = supportPos.relative(attachmentFace);
        Map<BlockPos, BlockState> placedStates = new LinkedHashMap<>();
        Map<BlockPos, BlockState> replacedStates = new LinkedHashMap<>();
        Set<UUID> ignored = Set.of(entity.getUUID());
        BlockState baseState = entity.getBlockState();
        for (Cube3x3PartHalf part : giantAnvil.getParts()) {
            BlockPos pos = bottomCenter.offset(part.getOffset());
            BlockState replaced = level.getBlockState(pos);
            BlockState placed = giantAnvil.placedState(part, baseState);
            if (!level.hasChunkAt(pos)
                || !level.getWorldBorder().isWithinBounds(pos)
                || !replaced.canBeReplaced()
                || !isPlacementUnobstructed(level, pos, placed, ignored)) {
                return false;
            }
            placedStates.put(pos.immutable(), placed);
            replacedStates.put(pos.immutable(), replaced);
        }
        if (!placedStates.containsKey(adhesivePart)) return false;

        List<BlockPos> placed = new ArrayList<>();
        boolean previousSuppressDrops = GiantAnvilBlock.SUPPRESS_DROPS.get();
        GiantAnvilBlock.SUPPRESS_DROPS.set(true);
        try {
            for (Map.Entry<BlockPos, BlockState> entry : placedStates.entrySet()) {
                if (!level.setBlock(entry.getKey(), entry.getValue(), Block.UPDATE_CLIENTS, 0)) {
                    rollbackGiantAnvil(level, placed, replacedStates);
                    return false;
                }
                placed.add(entry.getKey());
            }
            if (!connectPlaced(level, supportPos, adhesivePart, patch)) {
                rollbackGiantAnvil(level, placed, replacedStates);
                return false;
            }
            for (BlockPos pos : placed) {
                BlockState state = level.getBlockState(pos);
                BlockState replaced = replacedStates.getOrDefault(pos, Blocks.AIR.defaultBlockState());
                level.sendBlockUpdated(pos, replaced, state, Block.UPDATE_ALL);
                state.updateNeighbourShapes(level, pos, Block.UPDATE_ALL);
                level.updateNeighborsAt(pos, state.getBlock());
            }
            return true;
        } finally {
            GiantAnvilBlock.SUPPRESS_DROPS.set(previousSuppressDrops);
        }
    }

    private static void rollbackGiantAnvil(
        ServerLevel level,
        List<BlockPos> placed,
        Map<BlockPos, BlockState> replacedStates
    ) {
        boolean previousSuppressDrops = GiantAnvilBlock.SUPPRESS_DROPS.get();
        GiantAnvilBlock.SUPPRESS_DROPS.set(true);
        try {
            for (BlockPos pos : placed) {
                BondedFallingBlocks.removeAll(level, pos);
                level.setBlock(
                    pos,
                    replacedStates.getOrDefault(pos, Blocks.AIR.defaultBlockState()),
                    Block.UPDATE_CLIENTS,
                    0
                );
            }
            for (BlockPos pos : placed) {
                BlockState state = level.getBlockState(pos);
                state.updateNeighbourShapes(level, pos, Block.UPDATE_ALL);
                level.updateNeighborsAt(pos, state.getBlock());
            }
        } finally {
            GiantAnvilBlock.SUPPRESS_DROPS.set(previousSuppressDrops);
        }
    }

    static boolean canUseSupport(
        Player player,
        ServerLevel level,
        BlockPos supportPos,
        Direction attachmentFace
    ) {
        if (!level.isLoaded(supportPos) || level.getBlockState(supportPos).isAir()) {
            return false;
        }
        BlockPos occupiedPos = supportPos.relative(attachmentFace);
        if (!level.isLoaded(occupiedPos)
            || !level.getWorldBorder().isWithinBounds(occupiedPos)
            || !level.mayInteract(player, supportPos)
            || !level.mayInteract(player, occupiedPos)
            || !player.getAbilities().mayBuild) {
            return false;
        }
        return player.isWithinBlockInteractionRange(supportPos, 0);
    }

    private static boolean isPlacementUnobstructed(
        ServerLevel level,
        Entity target,
        BlockPos occupiedPos,
        BlockState fixedState
    ) {
        return isPlacementUnobstructed(level, occupiedPos, fixedState, Set.of(target.getUUID()));
    }

    private static boolean isPlacementUnobstructed(
        ServerLevel level,
        BlockPos occupiedPos,
        BlockState fixedState,
        Set<UUID> ignoredEntities
    ) {
        VoxelShape collision = fixedState.getCollisionShape(level, occupiedPos);
        if (collision.isEmpty()) return true;
        for (AABB localBounds : collision.toAabbs()) {
            AABB bounds = localBounds.move(occupiedPos.getX(), occupiedPos.getY(), occupiedPos.getZ());
            if (!level.getEntities(
                (Entity) null,
                bounds,
                candidate -> candidate.isAlive()
                    && candidate.blocksBuilding
                    && !ignoredEntities.contains(candidate.getUUID())
            ).isEmpty()) {
                return false;
            }
        }
        return true;
    }

    private static boolean isPlasticPlacementUnobstructed(
        ServerLevel level,
        VoxelShape collision,
        Set<UUID> ignoredEntities
    ) {
        if (collision.isEmpty()) return true;
        if (!level.getWorldBorder().isWithinBounds(collision.bounds())) return false;
        for (AABB component : collision.toAabbs()) {
            AABB probe = component.deflate(Math.min(
                PLACEMENT_COLLISION_EPSILON,
                Math.min(component.getXsize(), Math.min(component.getYsize(), component.getZsize())) * 0.25D
            ));
            if (!hasLoadedPlacementBlocks(level, probe) || !level.noBlockCollision(null, probe)) return false;
            if (!level.getEntities(
                (Entity) null,
                probe,
                candidate -> candidate.isAlive()
                    && candidate.blocksBuilding
                    && !ignoredEntities.contains(candidate.getUUID())
            ).isEmpty()) {
                return false;
            }
        }
        return true;
    }

    private static boolean hasLoadedPlacementBlocks(ServerLevel level, AABB bounds) {
        int minX = Mth.floor(bounds.minX);
        int maxX = Mth.floor(bounds.maxX - PLACEMENT_COLLISION_EPSILON);
        int minZ = Mth.floor(bounds.minZ);
        int maxZ = Mth.floor(bounds.maxZ - PLACEMENT_COLLISION_EPSILON);
        int y = Mth.floor(bounds.minY);
        for (int x = minX; x <= maxX; x++) {
            for (int z = minZ; z <= maxZ; z++) {
                if (!level.hasChunkAt(new BlockPos(x, y, z))) return false;
            }
        }
        return true;
    }

    private static void enforce(Entity entity, EntityAdhesion adhesion) {
        enforce(entity, adhesion.fixedPosition());
    }

    private static void enforce(Entity entity, Vec3 fixedPosition) {
        entity.setNoGravity(true);
        entity.setDeltaMovement(Vec3.ZERO);
        entity.fallDistance = 0.0F;
        if (entity.position().distanceToSqr(fixedPosition) > 1.0E-10D) {
            entity.setPos(fixedPosition);
        }
        entity.needsSync = true;
        entity.syncVelocity = true;
    }

    private static void release(Entity entity, EntityAdhesion adhesion) {
        entity.removeData(PlasticraftAttachments.ADHESIVE_ELASTIC_MOTION);
        entity.removeData(PlasticraftAttachments.ENTITY_ADHESION);
        if (entity.level() instanceof ServerLevel level) {
            if (adhesion.patchOffset().isPresent()) {
                var patch = adhesion.patch(level);
                if (patch != null && patch.entities().contains(entity.getUUID())) {
                    BondedFallingBlocks.replacePatch(level, adhesion.supportPos(), patch, patch.withEntity(entity.getUUID(), false));
                }
            } else if (!hasAttachedEntity(level, adhesion.supportPos(), adhesion.attachmentFace())) {
                BondedFallingBlocks.setEntityBond(level, adhesion.supportPos(), adhesion.attachmentFace(), false);
            }
            BlockState supportState = level.getBlockState(adhesion.supportPos());
            if (supportState.getBlock() instanceof FallingBlock) {
                level.scheduleTick(adhesion.supportPos(), supportState.getBlock(), 1);
            }
        }
        entity.setNoGravity(adhesion.originalNoGravity());
        entity.setDeltaMovement(Vec3.ZERO);
        entity.fallDistance = 0.0F;
        entity.needsSync = true;
        entity.syncVelocity = true;
    }

    private static boolean hasAttachedEntity(ServerLevel level, BlockPos supportPos, Direction attachmentFace) {
        for (Entity candidate : level.getAllEntities()) {
            EntityAdhesion adhesion = candidate.getExistingDataOrNull(PlasticraftAttachments.ENTITY_ADHESION.get());
            if (adhesion != null
                && adhesion.supportPos().equals(supportPos)
                && adhesion.attachmentFace() == attachmentFace && adhesion.patchOffset().isEmpty()) {
                return true;
            }
        }
        return false;
    }

    private static void cancelTransit(Entity entity, AdhesiveTransit transit) {
        cancelTransit(entity, transit, entity.position(), transit.startOrientation());
    }

    private static void cancelTransit(Entity entity, AdhesiveTransit transit, Vec3 stopPosition) {
        cancelTransit(entity, transit, stopPosition, transit.startOrientation());
    }

    private static void cancelTransit(Entity entity, AdhesiveTransit transit, Vec3 stopPosition, byte orientation) {
        TRANSIT_VALIDATIONS.remove(entity);
        entity.removeData(PlasticraftAttachments.ADHESIVE_TRANSIT);
        applyTransitProjection(entity, stopPosition, orientation);
        entity.setNoGravity(transit.originalNoGravity());
        entity.setDeltaMovement(Vec3.ZERO);
        entity.fallDistance = 0.0F;
        entity.needsSync = true;
        entity.syncVelocity = true;
    }

    private static void applyTransitProjection(Entity entity, Vec3 rootPosition, byte orientation) {
        PlasticEntityOrientation rootOrientation = entity instanceof AbstractPlasticEntity
            ? PlasticEntityOrientation.unpack(orientation)
            : null;
        PlasticEntityOrientation currentOrientation = entity instanceof AbstractPlasticEntity plastic
            ? plastic.getOrientation()
            : null;
        AdhesiveGroupTransform.Projection projection = AdhesiveGroupTransform.project(
            entity,
            rootPosition,
            rootOrientation
        );
        if (currentOrientation != null
            && rootOrientation != null
            && !currentOrientation.equals(rootOrientation)) {
            EntityBondManager.transformOrdinaryMemberFaces(
                entity.level(),
                entity,
                currentOrientation,
                rootOrientation
            );
        }
        for (AdhesiveGroupTransform.Member member : projection.members()) {
            if (member.entity() instanceof AbstractPlasticEntity plastic
                && member.orientation() != null
                && !plastic.getOrientation().equals(member.orientation())) {
                plastic.setOrientation(member.orientation());
            }
        }
        for (AdhesiveGroupTransform.Member member : projection.members()) {
            Entity projectedEntity = member.entity();
            projectedEntity.setNoGravity(true);
            projectedEntity.setDeltaMovement(Vec3.ZERO);
            projectedEntity.fallDistance = 0.0F;
            if (projectedEntity.position().distanceToSqr(member.position()) > 1.0E-10D) {
                projectedEntity.setPos(member.position());
            }
            projectedEntity.needsSync = true;
            projectedEntity.syncVelocity = true;
        }
        EntityBondManager.updateLeaderOffsets(entity.level(), entity);
    }
}
