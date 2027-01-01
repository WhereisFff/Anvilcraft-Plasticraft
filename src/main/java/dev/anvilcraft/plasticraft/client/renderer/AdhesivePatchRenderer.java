package dev.anvilcraft.plasticraft.client.renderer;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.anvilcraft.plasticraft.AnvilcraftPlasticraft;
import dev.anvilcraft.plasticraft.block.BlockAdhesionState;
import dev.anvilcraft.plasticraft.block.BondedFallingBlockInfo;
import dev.anvilcraft.plasticraft.block.BondedFallingBlocks;
import dev.anvilcraft.plasticraft.block.BondedFallingChunkData;
import dev.anvilcraft.plasticraft.block.entity.BondedEntityBlockEntity;
import dev.anvilcraft.plasticraft.block.piston.PistonAdhesionController;
import dev.anvilcraft.plasticraft.client.event.AdhesiveSelectionClientHandler;
import dev.anvilcraft.plasticraft.client.hud.ImprintHud;
import dev.anvilcraft.plasticraft.client.renderer.entity.PlasticEntityRenderTransforms;
import dev.anvilcraft.plasticraft.entity.AbstractPlasticEntity;
import dev.anvilcraft.plasticraft.entity.PlasticEntityOrientation;
import dev.anvilcraft.plasticraft.entity.adhesive.AdhesiveFaces;
import dev.anvilcraft.plasticraft.entity.adhesive.AdhesiveSelectionManager;
import dev.anvilcraft.plasticraft.entity.adhesive.EntityAdhesion;
import dev.anvilcraft.plasticraft.entity.adhesive.EntityBondLink;
import dev.anvilcraft.plasticraft.entity.adhesive.EntityBondManager;
import dev.anvilcraft.plasticraft.entity.adhesive.EntityBondState;
import dev.anvilcraft.plasticraft.entity.adhesive.SlidingAdhesionData;
import dev.anvilcraft.plasticraft.entity.adhesive.SurfaceAdhesiveService;
import dev.anvilcraft.plasticraft.init.PlasticraftAttachments;
import dev.anvilcraft.plasticraft.item.HighViscosityResinBucketItem;
import dev.anvilcraft.plasticraft.item.ResinAnvilHammerItem;
import dev.dubhe.anvilcraft.entity.SlidingBlockEntity;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.Sheets;
import net.minecraft.client.renderer.block.dispatch.BlockStateModel;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.util.context.ContextKey;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.piston.PistonMovingBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ExtractLevelRenderStateEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import org.joml.Matrix3f;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** 在同步的粘合状态存在时渲染高粘性树脂胶面。 */
@EventBusSubscriber(modid = AnvilcraftPlasticraft.MOD_ID, value = Dist.CLIENT)
public final class AdhesivePatchRenderer {
    public static final PlasticBlockModel MODEL = new PlasticBlockModel(
        AnvilcraftPlasticraft.of("block/high_viscosity_resin_adhesive")
    );
    private static final int CHUNK_RADIUS = 8;
    private static ClientLevel cachedLevel;
    private static long cachedGameTime = Long.MIN_VALUE;
    private static ChunkPos cachedCameraChunk;
    private static List<Patch> cachedBlockPatches = List.of();
    private static List<BondedFace> cachedBondedFaces = List.of();
    private static final double STRETCH_EPSILON = 0.035D;
    private static final double OUTLINE_OFFSET = 0.004D;
    private static final int OUTLINE_ORANGE = 0xFFFF8018;
    private static final int WRAP_SEGMENTS = 6;

    private AdhesivePatchRenderer() {
    }

    private static final ContextKey<PlasticRenderGeometry> GEOMETRY = new ContextKey<>(AnvilcraftPlasticraft.of("adhesive_patches"));

    @SubscribeEvent
    public static void extract(ExtractLevelRenderStateEvent event) {
        Minecraft minecraft = Minecraft.getInstance();
        ClientLevel level = event.getLevel();
        if (level == null) return;
        PoseStack pose = new PoseStack();
        Vec3 camera = event.getCamera().position();
        PlasticRenderGeometry buffers = new PlasticRenderGeometry();
        pose.pushPose();
        pose.translate(-camera.x, -camera.y, -camera.z);
        float partialTick = event.getDeltaTracker().getGameTimeDeltaPartialTick(minecraft.isPaused());
        renderContents(level, pose, buffers, camera, partialTick);
        renderPreview(minecraft, level, pose, buffers);
        pose.popPose();
        event.getRenderState().setRenderData(GEOMETRY, buffers);
    }

    @SubscribeEvent
    public static void renderExtracted(RenderLevelStageEvent.AfterOpaqueFeatures event) {
        var state = event.getLevelRenderState();
        var geometry = state.getRenderData(GEOMETRY);
        if (geometry != null) {
            var buffers = Minecraft.getInstance().renderBuffers().bufferSource();
            geometry.draw(event.getPoseStack(), buffers, state.cameraRenderState);
            buffers.endBatch();
        }
    }

    private static void renderPreview(Minecraft minecraft, ClientLevel level, PoseStack pose, MultiBufferSource buffers) {
        var player = minecraft.player;
        if (player == null || player.isSpectator() || player.isShiftKeyDown() || !minecraft.hasAltDown()
            || minecraft.screen != null || AdhesiveSelectionManager.hasSelection(player) || ImprintHud.placingSheet(player)
            || !(player.getMainHandItem().getItem() instanceof HighViscosityResinBucketItem
                || player.getOffhandItem().getItem() instanceof HighViscosityResinBucketItem)) {
            return;
        }
        var target = AdhesiveSelectionClientHandler.pointedPatch(minecraft, player);
        var outline = new ArrayList<ThickLineRenderer.Segment>();
        if (target != null) {
            var bounds = target.patch().bounds(target.pos());
            addFaceOutline(outline, bounds, Direction.DOWN, false);
            addFaceOutline(outline, bounds, Direction.UP, false);
            for (int i = 0; i < 4; i++) {
                outline.add(new ThickLineRenderer.Segment(outline.get(i).from(), outline.get(i + 4).from()));
            }
            ThickLineRenderer.renderSegments(pose, buffers, outline, OUTLINE_ORANGE, 0.0125);
            return;
        }
        if (!(minecraft.hitResult instanceof BlockHitResult hit) || hit.getType() != HitResult.Type.BLOCK) {
            return;
        }
        BlockPos pos = hit.getBlockPos();
        Direction face = hit.getDirection();
        Vec3 offset = SurfaceAdhesiveService.offset(hit, minecraft.hasControlDown());
        boolean valid = player.getAbilities().mayBuild && level.getWorldBorder().isWithinBounds(pos.relative(face));
        if (valid) {
            renderPatch(level, pose, buffers, pos, face, offset);
        }
        addFaceOutline(outline, SurfaceAdhesiveService.patchBounds(pos, face, offset), face, valid);
        ThickLineRenderer.renderSegments(pose, buffers, outline, valid ? 0xFF80FF80 : 0xFFFF4040, 0.0125);
    }

    public static void renderContents(
        ClientLevel level,
        PoseStack pose,
        MultiBufferSource buffers,
        Vec3 camera,
        float partialTick
    ) {
        Set<PatchKey> slidingPatchKeys = new HashSet<>();
        for (Entity entity : level.entitiesForRendering()) {
            if (!entity.isAlive()) continue;
            if (entity instanceof SlidingBlockEntity slidingBlock) {
                renderSlidingPatches(level, pose, buffers, slidingBlock, partialTick, slidingPatchKeys);
            }
            EntityAdhesion adhesion = entity.getExistingDataOrNull(PlasticraftAttachments.ENTITY_ADHESION.get());
            if (adhesion != null) {
                renderEntityAdhesive(
                    level,
                    pose,
                    buffers,
                    entity,
                    adhesion,
                    partialTick,
                    PistonAdhesionController.movementOffset(level, entity, adhesion, partialTick)
                );
            }
            EntityBondState bonds = EntityBondManager.get(entity);
            if (bonds == null) continue;
            for (EntityBondLink link : bonds.links()) {
                Entity other = EntityBondManager.resolve(level, link);
                if (other == null || entity.getUUID().compareTo(other.getUUID()) >= 0) continue;
                renderEntityBond(level, pose, buffers, entity, link, other, partialTick);
            }
        }

        for (Patch patch : blockPatches(level, camera)) {
            if (!slidingPatchKeys.isEmpty() && slidingPatchKeys.contains(patch.key())) {
                continue;
            }
            renderPatch(
                level,
                pose,
                buffers,
                patch.supportPos(),
                patch.face(),
                patch.movementOffset(partialTick).add(patch.offset())
            );
        }
        renderBondedFaceOutlines(level, pose, buffers, partialTick);
    }

    private static void renderSlidingPatches(
        ClientLevel level,
        PoseStack pose,
        MultiBufferSource buffers,
        SlidingBlockEntity entity,
        float partialTick,
        Set<PatchKey> renderedPatches
    ) {
        SlidingAdhesionData data = entity.getExistingDataOrNull(PlasticraftAttachments.SLIDING_BLOCK_ADHESION.get());
        if (data == null || data.parts().isEmpty()) return;

        BlockPos origin = entity.getStartPos();
        Vec3 interpolatedOrigin = entity.getPosition(partialTick).add(-0.5D, 0.0D, -0.5D);
        Vec3 movementOffset = interpolatedOrigin.subtract(
            origin.getX(),
            origin.getY(),
            origin.getZ()
        );
        for (SlidingAdhesionData.Part part : data.parts()) {
            BlockPos ownerPos = origin.offset(part.relativePos());
            BlockAdhesionState state = part.state();
            for (var patch : state.patches()) {
                if (!patch.invisible() && renderedPatches.add(new PatchKey(ownerPos, patch.face(), patch.offset()))) {
                    renderPatch(level, pose, buffers, ownerPos, patch.face(), movementOffset.add(patch.offset()));
                }
            }
            for (Direction face : Direction.values()) {
                if (state.hasDirectBond(face) && !state.isInvisible(face) && ownerPos.asLong() < ownerPos.relative(face).asLong()
                    && renderedPatches.add(new PatchKey(ownerPos, face, Vec3.ZERO))) {
                    renderPatch(level, pose, buffers, ownerPos, face, movementOffset);
                }
            }
        }
    }

    private static List<Patch> blockPatches(ClientLevel level, Vec3 camera) {
        ChunkPos cameraChunk = ChunkPos.containing(BlockPos.containing(camera));
        long gameTime = level.getGameTime();
        if (cachedLevel == level
            && cachedGameTime == gameTime
            && cameraChunk.equals(cachedCameraChunk)) {
            return cachedBlockPatches;
        }

        var player = Minecraft.getInstance().player;
        boolean outlines = player != null && player.getItemBySlot(EquipmentSlot.HEAD).getItem() instanceof ResinAnvilHammerItem;
        Set<Patch> patches = new HashSet<>();
        Set<BondedFace> bondedFaces = new HashSet<>();
        for (int chunkX = cameraChunk.x() - CHUNK_RADIUS; chunkX <= cameraChunk.x() + CHUNK_RADIUS; chunkX++) {
            for (int chunkZ = cameraChunk.z() - CHUNK_RADIUS; chunkZ <= cameraChunk.z() + CHUNK_RADIUS; chunkZ++) {
                LevelChunk chunk = level.getChunkSource().getChunk(chunkX, chunkZ, false);
                if (chunk == null) continue;
                BondedFallingChunkData data = chunk.getExistingDataOrNull(
                    PlasticraftAttachments.BONDED_FALLING_BLOCKS.get()
                );
                if (data == null) continue;
                for (Map.Entry<BlockPos, BlockAdhesionState> entry : data.adhesions().entrySet()) {
                    BlockPos ownerPos = entry.getKey();
                    BlockAdhesionState state = entry.getValue();
                    boolean hasModel = !state.patches().isEmpty() || state.blockBondMask() != 0;
                    if (!outlines && !hasModel) {
                        continue;
                    }
                    var piston = hasModel ? findMovingPiston(level, ownerPos, state.blockId()) : null;
                    for (var patch : state.patches()) {
                        if (!patch.invisible() && !(patch.touches(patch.face()) && isDeflectedBlockSeal(level, ownerPos, patch.face()))) {
                            patches.add(new Patch(ownerPos, patch.face(), ownerPos, patch.offset(), piston));
                        }
                        if (outlines && patch.contacts() != 0) {
                            bondedFaces.add(new BondedFace(ownerPos, patch.face()));
                        }
                    }
                    if (!outlines && state.blockBondMask() == 0) {
                        continue;
                    }
                    for (Direction face : Direction.values()) {
                        if (outlines && (state.hasBlockBond(face) || state.hasEntityBond(face))) {
                            bondedFaces.add(new BondedFace(ownerPos, face));
                        }
                        if (state.hasDirectBond(face) && !state.isInvisible(face) && ownerPos.asLong() < ownerPos.relative(face).asLong()
                            && !isDeflectedBlockSeal(level, ownerPos, face)) {
                            patches.add(new Patch(ownerPos, face, ownerPos, Vec3.ZERO, piston));
                        }
                    }
                }
                for (Map.Entry<BlockPos, BondedFallingBlockInfo> entry : data.entries().entrySet()) {
                    BondedFallingBlockInfo info = entry.getValue();
                    Direction face = Direction.getNearest(
                        entry.getKey().getX() - info.supportPos().getX(),
                        entry.getKey().getY() - info.supportPos().getY(),
                        entry.getKey().getZ() - info.supportPos().getZ(), null
                    );
                    BlockAdhesionState state = data.getAdhesion(entry.getKey());
                    if (face != null && (state == null || !state.linksTo(entry.getKey(), info.supportPos()))) {
                        patches.add(new Patch(
                            info.supportPos(),
                            face,
                            entry.getKey(),
                            Vec3.ZERO,
                            findMovingPiston(level, entry.getKey(), info.blockState())
                        ));
                    }
                }
            }
        }
        cachedLevel = level;
        cachedGameTime = gameTime;
        cachedCameraChunk = cameraChunk;
        cachedBlockPatches = List.copyOf(patches);
        cachedBondedFaces = List.copyOf(bondedFaces);
        return cachedBlockPatches;
    }

    private static void renderPatch(
        ClientLevel level,
        PoseStack pose,
        MultiBufferSource buffers,
        BlockPos supportPos,
        Direction face
    ) {
        renderPatch(level, pose, buffers, supportPos, face, Vec3.ZERO);
    }

    private static void renderEntityPatch(
        ClientLevel level,
        PoseStack pose,
        MultiBufferSource buffers,
        Entity entity,
        Direction storedFace,
        float partialTick
    ) {
        Direction worldFace = AdhesiveFaces.worldFace(entity, storedFace);
        Vec3 surfaceCenter = AdhesiveFaces.storedFaceAlignmentPoint(entity, storedFace)
            .add(entity.getPosition(partialTick).subtract(entity.position()));
        pose.pushPose();
        pose.translate(surfaceCenter.x, surfaceCenter.y, surfaceCenter.z);
        pose.mulPose(rotationFromUp(worldFace));
        pose.translate(-0.5D, 0.001D, -0.5D);
        renderPatchModel(
            level,
            pose,
            buffers,
            entity.blockPosition(),
            LevelRenderer.getLightCoords(level, entity.blockPosition())
        );
        pose.popPose();
    }

    private static void renderEntityAdhesive(
        ClientLevel level,
        PoseStack pose,
        MultiBufferSource buffers,
        Entity entity,
        EntityAdhesion adhesion,
        float partialTick,
        Vec3 movementOffset
    ) {
        var state = BondedFallingBlocks.getAdhesion(level, adhesion.supportPos());
        var patch = state == null || adhesion.patchOffset().isEmpty() ? null
            : state.patch(adhesion.attachmentFace(), adhesion.patchOffset().get());
        if (adhesion.invisible() || (patch != null ? patch.invisible() : state != null && state.isInvisible(adhesion.attachmentFace()))) {
            return;
        }
        Vec3 offset = adhesion.patchOffset().orElse(Vec3.ZERO);
        Vec3 anchor = adhesionAnchor(entity, adhesion, offset).add(movementOffset);
        Vec3 currentPosition = entity.getPosition(partialTick);
        Vec3 attachedPoint = anchor.add(currentPosition.subtract(adhesion.fixedPosition()));
        if (anchor.distanceToSqr(attachedPoint) <= STRETCH_EPSILON * STRETCH_EPSILON) {
            if (adhesion.patchOffset().isEmpty()) {
                renderPatch(level, pose, buffers, adhesion.supportPos(), adhesion.attachmentFace(), movementOffset.add(offset));
            }
            return;
        }
        renderStretchSegment(level, pose, buffers, anchor, attachedPoint, Vec3.ZERO);
    }

    private static Vec3 adhesionAnchor(Entity entity, EntityAdhesion adhesion, Vec3 offset) {
        if (!offset.equals(Vec3.ZERO)) {
            return Vec3.atCenterOf(adhesion.supportPos()).add(offset).relative(adhesion.attachmentFace(), 0.5);
        }
        AABB restBox = entity.getBoundingBox().move(adhesion.fixedPosition().subtract(entity.position()));
        BlockPos supportPos = adhesion.supportPos();
        Direction face = adhesion.attachmentFace();
        double x = overlapCenter(restBox.minX, restBox.maxX, supportPos.getX() + 0.25D, supportPos.getX() + 0.75D);
        double y = overlapCenter(restBox.minY, restBox.maxY, supportPos.getY() + 0.25D, supportPos.getY() + 0.75D);
        double z = overlapCenter(restBox.minZ, restBox.maxZ, supportPos.getZ() + 0.25D, supportPos.getZ() + 0.75D);
        return switch (face) {
            case EAST -> new Vec3(supportPos.getX() + 1.0D, y, z);
            case WEST -> new Vec3(supportPos.getX(), y, z);
            case UP -> new Vec3(x, supportPos.getY() + 1.0D, z);
            case DOWN -> new Vec3(x, supportPos.getY(), z);
            case SOUTH -> new Vec3(x, y, supportPos.getZ() + 1.0D);
            case NORTH -> new Vec3(x, y, supportPos.getZ());
        };
    }

    private static double overlapCenter(double firstMin, double firstMax, double secondMin, double secondMax) {
        double min = Math.max(firstMin, secondMin);
        double max = Math.min(firstMax, secondMax);
        if (max > min) return (min + max) * 0.5D;
        return Math.clamp((firstMin + firstMax) * 0.5D, secondMin, secondMax);
    }

    private static void renderEntityBond(
        ClientLevel level,
        PoseStack pose,
        MultiBufferSource buffers,
        Entity entity,
        EntityBondLink link,
        Entity other,
        float partialTick
    ) {
        if (link.invisible()) {
            return;
        }
        Vec3 firstPoint = entityBondSurfacePoint(entity, link.face(), partialTick);
        Vec3 secondPoint = entityBondSurfacePoint(other, link.otherFace(), partialTick);
        if (firstPoint.distanceToSqr(secondPoint) <= STRETCH_EPSILON * STRETCH_EPSILON) {
            renderEntityPatch(level, pose, buffers, entity, link.face(), partialTick);
            return;
        }
        renderStretchSegment(level, pose, buffers, firstPoint, secondPoint, Vec3.ZERO);
    }

    private static Vec3 entityBondSurfacePoint(Entity entity, Direction storedFace, float partialTick) {
        if (!(entity instanceof AbstractPlasticEntity plasticEntity)) {
            return entitySurfacePoint(entity, storedFace, partialTick);
        }
        AbstractPlasticEntity.HammerRotationAnimation animation =
            plasticEntity.getHammerRotationAnimation(partialTick);
        PlasticEntityOrientation from = animation == null ? plasticEntity.getOrientation() : animation.from();
        PlasticEntityOrientation to = animation == null ? from : animation.to();
        float progress = animation == null ? 0.0F : animation.progress();
        return entity.getPosition(partialTick).add(PlasticEntityRenderTransforms.faceAlignmentOffset(
            plasticEntity,
            storedFace,
            from,
            to,
            progress
        ));
    }

    private static Vec3 entitySurfacePoint(Entity entity, Direction face, float partialTick) {
        AABB box = entity.getBoundingBox().move(entity.getPosition(partialTick).subtract(entity.position()));
        Vec3 center = box.getCenter();
        return switch (face) {
            case EAST -> new Vec3(box.maxX, center.y, center.z);
            case WEST -> new Vec3(box.minX, center.y, center.z);
            case UP -> new Vec3(center.x, box.maxY, center.z);
            case DOWN -> new Vec3(center.x, box.minY, center.z);
            case SOUTH -> new Vec3(center.x, center.y, box.maxZ);
            case NORTH -> new Vec3(center.x, center.y, box.minZ);
        };
    }

    private static void renderStretchSegment(
        ClientLevel level,
        PoseStack pose,
        MultiBufferSource buffers,
        Vec3 from,
        Vec3 to,
        Vec3 worldOffset
    ) {
        Vec3 difference = to.subtract(from);
        double distance = difference.length();
        if (distance <= 1.0E-5D) return;
        Vec3 middle = from.add(to).scale(0.5D);
        Quaternionf rotation = new Quaternionf().rotationTo(
            new Vector3f(0.0F, 1.0F, 0.0F),
            new Vector3f((float) difference.x, (float) difference.y, (float) difference.z).normalize()
        );
        pose.pushPose();
        pose.translate(middle.x, middle.y, middle.z);
        pose.mulPose(rotation);
        pose.scale(0.58F, (float) ((distance + 0.12D) / 0.375D), 0.58F);
        pose.translate(-0.5D, 0.0D, -0.5D);
        renderPatchModel(
            pose,
            buffers,
            null,
            Sheets.translucentBlockSheet(),
            stretchedAdhesiveLight(level, middle.add(worldOffset))
        );
        pose.popPose();
    }

    private static int stretchedAdhesiveLight(ClientLevel level, Vec3 worldPosition) {
        BlockPos center = BlockPos.containing(worldPosition);
        int packedLight = LevelRenderer.getLightCoords(level, center);
        for (Direction direction : Direction.values()) {
            packedLight = maxPackedLight(
                packedLight,
                LevelRenderer.getLightCoords(level, center.relative(direction))
            );
        }
        return packedLight;
    }

    private static int maxPackedLight(int first, int second) {
        return LightCoordsUtil.pack(
            Math.max(LightCoordsUtil.block(first), LightCoordsUtil.block(second)),
            Math.max(LightCoordsUtil.sky(first), LightCoordsUtil.sky(second))
        );
    }

    private static void renderPatch(
        ClientLevel level,
        PoseStack pose,
        MultiBufferSource buffers,
        BlockPos supportPos,
        Direction face,
        Vec3 movementOffset
    ) {
        BlockPos lightPos = supportPos.relative(face);
        pose.pushPose();
        pose.translate(
            supportPos.getX() + movementOffset.x,
            supportPos.getY() + movementOffset.y,
            supportPos.getZ() + movementOffset.z
        );
        renderPatchModel(
            level,
            pose,
            buffers,
            supportPos,
            face,
            LevelRenderer.getLightCoords(level, lightPos)
        );
        pose.popPose();
    }

    private static void renderAttachedPatch(
        ClientLevel level,
        PoseStack pose,
        MultiBufferSource buffers,
        BlockPos renderOrigin,
        BlockPos supportPos,
        Direction face,
        int packedLight
    ) {
        pose.pushPose();
        pose.translate(
            supportPos.getX() - renderOrigin.getX(),
            supportPos.getY() - renderOrigin.getY(),
            supportPos.getZ() - renderOrigin.getZ()
        );
        renderPatchModel(level, pose, buffers, supportPos, face, packedLight);
        pose.popPose();
    }

    public static void renderAttachedBlockAdhesive(
        ClientLevel level,
        PoseStack pose,
        MultiBufferSource buffers,
        BondedEntityBlockEntity blockEntity,
        int packedLight,
        float partialTick
    ) {
        BlockPos blockPos = blockEntity.getBlockPos();
        BlockAdhesionState adhesion = BondedFallingBlocks.getAdhesion(level, blockEntity.getSupportPos());
        Direction face = blockEntity.getAttachmentFace();
        if (adhesion != null && adhesion.hasDirectBond(face) && adhesion.isInvisible(face)) {
            return;
        }
        if (!(blockEntity.getOrCreateRenderEntity() instanceof AbstractPlasticEntity entity)
            || !blockEntity.isHammerDeflected()) {
            if (adhesion != null && !adhesion.hasDirectBond(face)) {
                return;
            }
            renderAttachedPatch(
                level,
                pose,
                buffers,
                blockPos,
                blockEntity.getSupportPos(),
                blockEntity.getAttachmentFace(),
                packedLight
            );
            return;
        }

        BondedEntityBlockEntity.HammerRotationAnimation animation =
            blockEntity.getHammerRotationAnimation(partialTick);
        PlasticEntityOrientation from = animation == null
            ? blockEntity.getPlasticOrientation()
            : animation.from();
        PlasticEntityOrientation to = animation == null
            ? from
            : animation.to();
        float progress = animation == null ? 0.0F : animation.progress();
        Direction localFace = blockEntity.getAdhesiveLocalFace();
        Vec3 fromPosition = entity.plasticraft$placementPosition(blockPos, from, localFace);
        Vec3 toPosition = entity.plasticraft$placementPosition(blockPos, to, localFace);
        Vec3 entityPosition = fromPosition.lerp(toPosition, progress);
        Vec3 attachedPoint = entityPosition.add(PlasticEntityRenderTransforms.faceAlignmentOffset(
            entity,
            localFace,
            from,
            to,
            progress
        ));
        Vec3 origin = Vec3.atLowerCornerOf(blockPos);
        if (adhesion != null && !adhesion.hasDirectBond(face)) {
            for (var patch : adhesion.patches()) {
                if (patch.face() == face && patch.touches(face) && !patch.invisible()) {
                    renderWrappedAdhesive(level, pose, buffers, blockPos, patch.center(blockEntity.getSupportPos()).subtract(origin),
                        attachedPoint.subtract(origin), Vec3.atCenterOf(blockPos).subtract(origin));
                }
            }
            return;
        }
        var anchor = Vec3.atCenterOf(blockEntity.getSupportPos()).relative(face, 0.5);
        renderWrappedAdhesive(level, pose, buffers, blockPos, anchor.subtract(origin),
            attachedPoint.subtract(origin), Vec3.atCenterOf(blockPos).subtract(origin));
    }

    private static boolean isDeflectedBlockSeal(ClientLevel level, BlockPos firstPos, Direction firstFace) {
        BlockPos secondPos = firstPos.relative(firstFace);
        return isDeflectedBlockEntity(level, firstPos, secondPos)
            || isDeflectedBlockEntity(level, secondPos, firstPos);
    }

    private static boolean isDeflectedBlockEntity(ClientLevel level, BlockPos entityPos, BlockPos supportPos) {
        return level.getBlockEntity(entityPos) instanceof BondedEntityBlockEntity bonded
            && bonded.isInitialized()
            && bonded.isPlastic()
            && bonded.isHammerDeflected()
            && bonded.getSupportPos().equals(supportPos);
    }

    private static void renderWrappedAdhesive(
        ClientLevel level,
        PoseStack pose,
        MultiBufferSource buffers,
        BlockPos renderOrigin,
        Vec3 from,
        Vec3 to,
        Vec3 blockCenter
    ) {
        Vec3 firstNormal = from.subtract(blockCenter).normalize();
        Vec3 secondNormal = to.subtract(blockCenter).normalize();
        Vec3 middleNormal = firstNormal.add(secondNormal);
        if (middleNormal.lengthSqr() < 1.0E-6D) {
            middleNormal = firstNormal.cross(new Vec3(0.0D, 1.0D, 0.0D));
            if (middleNormal.lengthSqr() < 1.0E-6D) middleNormal = firstNormal.cross(new Vec3(1.0D, 0.0D, 0.0D));
        }
        Vec3 control = blockCenter.add(middleNormal.normalize().scale(0.88D));
        Vec3 previous = from;
        for (int segment = 1; segment <= WRAP_SEGMENTS; segment++) {
            double progress = segment / (double) WRAP_SEGMENTS;
            double inverse = 1.0D - progress;
            Vec3 current = from.scale(inverse * inverse)
                .add(control.scale(2.0D * inverse * progress))
                .add(to.scale(progress * progress));
            renderStretchSegment(
                level,
                pose,
                buffers,
                previous,
                current,
                Vec3.atLowerCornerOf(renderOrigin)
            );
            previous = current;
        }
    }

    private static void renderBondedFaceOutlines(
        ClientLevel level,
        PoseStack pose,
        MultiBufferSource buffers,
        float partialTick
    ) {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.player == null
            || !(minecraft.player.getItemBySlot(EquipmentSlot.HEAD).getItem() instanceof ResinAnvilHammerItem)) {
            return;
        }

        List<ThickLineRenderer.Segment> outlineSegments = new ArrayList<>();
        for (Entity entity : level.entitiesForRendering()) {
            if (!entity.isAlive()) continue;
            Set<Direction> faces = new HashSet<>();
            EntityAdhesion adhesion = entity.getExistingDataOrNull(PlasticraftAttachments.ENTITY_ADHESION.get());
            if (adhesion != null) {
                faces.add(adhesion.attachmentFace().getOpposite());
            }
            EntityBondState bonds = EntityBondManager.get(entity);
            if (bonds != null) {
                for (EntityBondLink link : bonds.links()) {
                    faces.add(AdhesiveFaces.worldFace(entity, link.face()));
                }
            }
            if (faces.isEmpty()) continue;
            AABB box = entity.getBoundingBox().move(entity.getPosition(partialTick).subtract(entity.position()));
            for (Direction face : faces) {
                addFaceOutline(outlineSegments, box, face, false);
            }
        }
        for (BondedFace bondedFace : cachedBondedFaces) {
            addFaceOutline(outlineSegments, new AABB(bondedFace.pos()), bondedFace.face(), false);
        }
        ThickLineRenderer.renderSegments(
            pose,
            buffers,
            outlineSegments,
            OUTLINE_ORANGE,
            ThickLineRenderer.SELECTION_WIDTH
        );
    }

    static void addFaceOutline(
        List<ThickLineRenderer.Segment> outlineSegments,
        AABB box,
        Direction face,
        boolean contact
    ) {
        // 绿线贴在接触面，仍向胶块一侧偏移，避免线框埋进支撑方块。
        Direction side = contact ? face.getOpposite() : face;
        double plane = (side.getAxisDirection() == Direction.AxisDirection.POSITIVE ? box.max(face.getAxis()) : box.min(face.getAxis()))
            + face.getAxisDirection().getStep() * OUTLINE_OFFSET;
        Vec3 first;
        Vec3 second;
        Vec3 third;
        Vec3 fourth;
        switch (face.getAxis()) {
            case X -> {
                first = new Vec3(plane, box.minY, box.minZ);
                second = new Vec3(plane, box.maxY, box.minZ);
                third = new Vec3(plane, box.maxY, box.maxZ);
                fourth = new Vec3(plane, box.minY, box.maxZ);
            }
            case Y -> {
                first = new Vec3(box.minX, plane, box.minZ);
                second = new Vec3(box.maxX, plane, box.minZ);
                third = new Vec3(box.maxX, plane, box.maxZ);
                fourth = new Vec3(box.minX, plane, box.maxZ);
            }
            case Z -> {
                first = new Vec3(box.minX, box.minY, plane);
                second = new Vec3(box.maxX, box.minY, plane);
                third = new Vec3(box.maxX, box.maxY, plane);
                fourth = new Vec3(box.minX, box.maxY, plane);
            }
            default -> throw new MatchException(null, null);
        }
        outlineSegments.add(new ThickLineRenderer.Segment(first, second));
        outlineSegments.add(new ThickLineRenderer.Segment(second, third));
        outlineSegments.add(new ThickLineRenderer.Segment(third, fourth));
        outlineSegments.add(new ThickLineRenderer.Segment(fourth, first));
    }

    private static void renderPatchModel(
        ClientLevel level,
        PoseStack pose,
        MultiBufferSource buffers,
        BlockPos supportPos,
        Direction face,
        int packedLight
    ) {
        pose.translate(0.5D, 0.5D, 0.5D);
        pose.mulPose(rotationFromUp(face));
        // 模型底面位于局部 Y=0，将它移到支撑方块正面的外侧。
        pose.translate(-0.5D, 0.5D, -0.5D);
        renderPatchModel(level, pose, buffers, supportPos, packedLight);
    }

    private static void renderPatchModel(
        ClientLevel level,
        PoseStack pose,
        MultiBufferSource buffers,
        BlockPos statePos,
        int packedLight
    ) {
        renderPatchModel(
            pose,
            buffers,
            level.getBlockState(statePos),
            Sheets.translucentBlockSheet(),
            packedLight
        );
    }

    private static void renderPatchModel(
        PoseStack pose,
        MultiBufferSource buffers,
        @Nullable BlockState state,
        RenderType renderType,
        int packedLight
    ) {
        Minecraft minecraft = Minecraft.getInstance();
        BlockStateModel model = MODEL.baked();
        PlasticBlockModel.render(
            pose.last(),
            buffers.getBuffer(renderType),
            model,
            1.0F,
            1.0F,
            1.0F,
            packedLight,
            OverlayTexture.NO_OVERLAY
        );
    }

    private static @Nullable PistonMovingBlockEntity findMovingPiston(
        ClientLevel level,
        BlockPos ownerPos,
        BlockState movedState
    ) {
        PistonMovingBlockEntity atDestination = matchingPiston(level, ownerPos, movedState);
        if (atDestination != null) return atDestination;
        for (Direction direction : Direction.values()) {
            BlockPos candidatePos = ownerPos.relative(direction);
            PistonMovingBlockEntity candidate = matchingPiston(level, candidatePos, movedState);
            if (candidate == null) continue;
            Direction movement = candidate.isExtending()
                ? candidate.getDirection()
                : candidate.getDirection().getOpposite();
            if (candidatePos.relative(movement.getOpposite()).equals(ownerPos)) return candidate;
        }
        return null;
    }

    private static @Nullable PistonMovingBlockEntity findMovingPiston(
        ClientLevel level,
        BlockPos ownerPos,
        Identifier movedBlockId
    ) {
        PistonMovingBlockEntity atDestination = matchingPiston(level, ownerPos, movedBlockId);
        if (atDestination != null) return atDestination;
        for (Direction direction : Direction.values()) {
            BlockPos candidatePos = ownerPos.relative(direction);
            PistonMovingBlockEntity candidate = matchingPiston(level, candidatePos, movedBlockId);
            if (candidate == null) continue;
            Direction movement = candidate.isExtending()
                ? candidate.getDirection()
                : candidate.getDirection().getOpposite();
            if (candidatePos.relative(movement.getOpposite()).equals(ownerPos)) return candidate;
        }
        return null;
    }

    private static @Nullable PistonMovingBlockEntity matchingPiston(
        ClientLevel level,
        BlockPos pos,
        BlockState movedState
    ) {
        if (!level.hasChunkAt(pos)) return null;
        BlockEntity blockEntity = level.getBlockEntity(pos);
        if (!(blockEntity instanceof PistonMovingBlockEntity piston)
            || piston.isSourcePiston()
            || !piston.getMovedState().is(movedState.getBlock())) {
            return null;
        }
        return piston;
    }

    private static @Nullable PistonMovingBlockEntity matchingPiston(
        ClientLevel level,
        BlockPos pos,
        Identifier movedBlockId
    ) {
        if (!level.hasChunkAt(pos)) return null;
        BlockEntity blockEntity = level.getBlockEntity(pos);
        if (!(blockEntity instanceof PistonMovingBlockEntity piston)
            || piston.isSourcePiston()
            || !movedBlockId.equals(BuiltInRegistries.BLOCK.getKey(piston.getMovedState().getBlock()))) {
            return null;
        }
        return piston;
    }

    private static Quaternionf rotationFromUp(Direction face) {
        Direction yAxis = face;
        Direction zAxis = face.getAxis() == Direction.Axis.Z ? Direction.UP : Direction.SOUTH;
        if (yAxis.getAxis() == zAxis.getAxis()) zAxis = Direction.EAST;
        Direction xAxis = cross(yAxis, zAxis);
        zAxis = cross(xAxis, yAxis);
        Matrix3f basis = new Matrix3f()
            .setColumn(0, xAxis.getStepX(), xAxis.getStepY(), xAxis.getStepZ())
            .setColumn(1, yAxis.getStepX(), yAxis.getStepY(), yAxis.getStepZ())
            .setColumn(2, zAxis.getStepX(), zAxis.getStepY(), zAxis.getStepZ());
        return new Quaternionf().setFromNormalized(basis);
    }

    private static Direction cross(Direction first, Direction second) {
        Direction result = Direction.getNearest(
            first.getStepY() * second.getStepZ() - first.getStepZ() * second.getStepY(),
            first.getStepZ() * second.getStepX() - first.getStepX() * second.getStepZ(),
            first.getStepX() * second.getStepY() - first.getStepY() * second.getStepX(), null
        );
        if (result == null) throw new IllegalArgumentException("Directions must be perpendicular");
        return result;
    }

    private record Patch(
        BlockPos supportPos,
        Direction face,
        BlockPos ownerPos,
        Vec3 offset,
        @Nullable PistonMovingBlockEntity movingPiston
    ) {
        private Patch {
            supportPos = supportPos.immutable();
            ownerPos = ownerPos.immutable();
        }

        private Vec3 movementOffset(float partialTick) {
            if (this.movingPiston == null) return Vec3.ZERO;
            BlockPos pistonPos = this.movingPiston.getBlockPos();
            return new Vec3(
                pistonPos.getX() - this.ownerPos.getX() + this.movingPiston.getXOff(partialTick),
                pistonPos.getY() - this.ownerPos.getY() + this.movingPiston.getYOff(partialTick),
                pistonPos.getZ() - this.ownerPos.getZ() + this.movingPiston.getZOff(partialTick)
            );
        }

        private PatchKey key() {
            return new PatchKey(this.supportPos, this.face, this.offset);
        }
    }

    private record PatchKey(BlockPos supportPos, Direction face, Vec3 offset) {
        private PatchKey {
            supportPos = supportPos.immutable();
        }
    }

    private record BondedFace(BlockPos pos, Direction face) {
        private BondedFace {
            pos = pos.immutable();
        }
    }
}
