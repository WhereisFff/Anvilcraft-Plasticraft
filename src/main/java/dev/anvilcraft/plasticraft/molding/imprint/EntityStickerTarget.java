package dev.anvilcraft.plasticraft.molding.imprint;

import com.google.common.cache.Cache;
import com.google.common.cache.CacheBuilder;
import dev.anvilcraft.plasticraft.block.entity.BondedEntityBlockEntity;
import dev.anvilcraft.plasticraft.compat.sable.InteractionSpace;
import dev.anvilcraft.plasticraft.entity.AbstractPlasticEntity;
import dev.anvilcraft.plasticraft.entity.PlasticModelPose;
import dev.anvilcraft.plasticraft.entity.collision.BondedPlasticShapeIndex;
import dev.anvilcraft.plasticraft.entity.collision.PlasticEntityGeometry;
import dev.anvilcraft.plasticraft.init.PlasticraftTriggers;
import dev.anvilcraft.plasticraft.item.ImprintedSheetItem;
import dev.anvilcraft.plasticraft.item.PlasticItemData;
import dev.anvilcraft.plasticraft.item.PlasticMeltColor;
import dev.anvilcraft.plasticraft.material.PlasticMaterial;
import dev.anvilcraft.plasticraft.molding.imprint.EntitySticker.Plane;
import dev.anvilcraft.plasticraft.molding.imprint.EntitySticker.Point;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.gameevent.GameEvent;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.joml.Matrix4f;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/** 两端按同一条视线比较可移动实体、方块化模型与前方遮挡物。 */
public record EntityStickerTarget(AbstractPlasticEntity entity, @Nullable BondedEntityBlockEntity bonded) {
    private static final Cache<List<EntitySticker>, Map<Plane, StickerPatchIndex<EntitySticker>>> STICKERS =
        CacheBuilder.newBuilder().weakKeys().build();

    public static boolean isSticker(ItemStack stack) {
        return stack.getItem() instanceof ImprintedSheetItem sheet && !sheet.wallpaper();
    }

    public record Contact(EntityStickerTarget target, StickerSurface.Hit hit, Vec3 position, PlasticModelPose pose, float partialTick) {
        public Plane plane() {
            return hit.plane();
        }

        public @Nullable EntitySticker sticker() {
            var stickers = target.entity.stickers();
            if (stickers.isEmpty()) {
                return null;
            }
            var index = STICKERS.asMap().computeIfAbsent(stickers, EntityStickerTarget::index);
            var sticker = at(index, plane(), hit.point());
            if (sticker != null) {
                return sticker;
            }
            var geometry = target.entity.plasticraft$getGeometry();
            var front = plane();
            Vec3 local = front.point(hit.point().u(), hit.point().v());
            if (geometry.sheetFaces().stream().anyMatch(face -> Math.abs(face.signedDistance(local)) < 1e-8
                && Math.abs(face.normal().dot(front.normal())) > 1 - 1e-8)) {
                Plane reverse = new Plane(front.normal().scale(-1), -front.depth());
                return at(index, reverse, reverse.project(local));
            }
            return null;
        }

        public HitResult selection() {
            if (target.bonded == null) {
                return new EntityHitResult(target.entity, position);
            }
            return new BlockHitResult(position, face(), target.bonded.getBlockPos(), false);
        }

        private Direction face() {
            Vec3 normal = pose.world(plane().normal()).subtract(pose.world(Vec3.ZERO));
            return Direction.getNearest(normal);
        }
    }

    private static Map<Plane, StickerPatchIndex<EntitySticker>> index(List<EntitySticker> stickers) {
        var result = new LinkedHashMap<Plane, StickerPatchIndex<EntitySticker>>();
        for (var sticker : stickers) {
            var plane = result.containsKey(sticker.plane()) ? sticker.plane()
                : result.keySet().stream().filter(sticker.plane()::matches).findFirst().orElse(sticker.plane());
            var index = result.computeIfAbsent(plane, ignored -> new StickerPatchIndex<>());
            for (var patch : sticker.patches()) {
                if ((patch.color() >>> 24) == 0) {
                    continue;
                }
                var ring = patch.vertices();
                if (!plane.equals(sticker.plane())) {
                    ring = ring.stream().map(point -> plane.project(sticker.plane().point(point.u(), point.v()))).toList();
                }
                index.add(sticker, ring);
            }
        }
        return result;
    }

    private static @Nullable EntitySticker at(Map<Plane, StickerPatchIndex<EntitySticker>> index, Plane plane, Point point) {
        var exact = index.get(plane);
        if (exact != null) {
            return exact.at(point);
        }
        for (var entry : index.entrySet()) {
            if (plane.matches(entry.getKey())) {
                return entry.getValue().at(entry.getKey().project(plane.point(point.u(), point.v())));
            }
        }
        return null;
    }

    public record Pick(HitResult selection, @Nullable Contact contact) {
    }

    public static Pick pick(Player player, Vec3 eye, Vec3 look, float partialTick) {
        double reach = Math.max(player.blockInteractionRange(), player.entityInteractionRange());
        var source = InteractionSpace.at(player.level(), eye, partialTick);
        return trace(player, source.world(eye), source.world(eye.add(look.scale(reach))), partialTick);
    }

    private static BlockHitResult clipBlocks(Player player, Vec3 eye, Vec3 end, Set<BlockPos> anchors) {
        var level = player.level();
        var ray = new ClipContext(eye, end, ClipContext.Block.OUTLINE, ClipContext.Fluid.NONE, player) {
            @Override
            public VoxelShape getBlockShape(BlockState state, BlockGetter world, BlockPos pos) {
                if (state.hasBlockEntity() && world.getBlockEntity(pos) instanceof BondedEntityBlockEntity block
                    && block.isInitialized() && block.isPlastic()) {
                    anchors.add(pos.immutable());
                    return Shapes.empty();
                }
                return super.getBlockShape(state, world, pos);
            }
        };
        BlockHitResult hit = InteractionSpace.clipLocal(level, ray);
        AABB bounds = new AABB(eye, end).inflate(0.001);
        AABB search = bounds.inflate(PlasticEntityGeometry.modelSearchMargin());
        for (var entry : BondedPlasticShapeIndex.interactionEntries(level, search)) {
            if (entry.interactionBounds() != null && (entry.interactionBounds().intersects(bounds)
                || level.getBlockEntity(entry.anchor()) instanceof BondedEntityBlockEntity block && block.isHammerDeflected())) {
                anchors.add(entry.anchor());
            }
        }
        return hit;
    }

    private static Pick trace(Player player, Vec3 eye, Vec3 end, float partialTick) {
        var level = player.level();
        var anchors = new HashSet<BlockPos>();
        AABB bounds = new AABB(eye, end).inflate(0.001);
        AABB search = bounds.inflate(PlasticEntityGeometry.modelSearchMargin());
        Direction forward = Direction.getNearest(end.subtract(eye));
        HitResult selection = BlockHitResult.miss(end, forward.getOpposite(), BlockPos.containing(end));
        double nearest = eye.distanceToSqr(end);
        for (var space : InteractionSpace.intersecting(level, search, partialTick)) {
            var block = clipBlocks(player, space.local(eye), space.local(end), anchors);
            if (block.getType() != HitResult.Type.MISS) {
                double distance = eye.distanceToSqr(space.world(block.getLocation()));
                if (distance <= nearest) {
                    selection = block;
                    nearest = distance;
                }
            }
        }
        List<EntityStickerTarget> candidates = new ArrayList<>();
        for (BlockPos anchor : anchors) {
            if (level.getBlockEntity(anchor) instanceof BondedEntityBlockEntity block
                && block.getOrCreateRenderEntity() instanceof AbstractPlasticEntity plastic) {
                candidates.add(new EntityStickerTarget(plastic, block));
            }
        }
        for (var plastic : level.getEntitiesOfClass(AbstractPlasticEntity.class, search, Entity::isPickable)) {
            candidates.add(new EntityStickerTarget(plastic, null));
        }
        for (Entity candidate : level.getEntities(player, bounds.inflate(1),
            entity -> !(entity instanceof AbstractPlasticEntity) && entity.isPickable() && !entity.isSpectator())) {
            var space = InteractionSpace.at(level, candidate.position(), partialTick);
            Vec3 from = space.local(eye);
            AABB box = candidate.getBoundingBox().inflate(candidate.getPickRadius());
            Vec3 point = box.contains(from) ? from : box.clip(from, space.local(end)).orElse(null);
            if (point == null) {
                continue;
            }
            double distance = eye.distanceToSqr(space.world(point));
            if (distance < nearest) {
                nearest = distance;
                selection = new EntityHitResult(candidate, point);
            }
        }
        Contact closest = null;
        for (var target : candidates) {
            var entity = target.entity;
            var pose = PlasticModelPose.of(entity, target.bonded, partialTick);
            var inverse = new Matrix4f(pose.matrix()).invert();
            var geometry = entity.plasticraft$getGeometry();
            var space = InteractionSpace.at(level, pose.position(), partialTick);
            Vec3 localEye = space.local(eye);
            Vec3 localEnd = space.local(end);
            Vec3 start = new Vec3(inverse.transformPosition(localEye.subtract(pose.position()).toVector3f()));
            Vec3 finish = new Vec3(inverse.transformPosition(localEnd.subtract(pose.position()).toVector3f()));
            AABB extent = geometry.localBounds().inflate(1e-6);
            if (!extent.contains(start) && extent.clip(start, finish).isEmpty()) {
                continue;
            }
            var model = StickerSurface.of(geometry);
            if (model.inside(start)) {
                return new Pick(BlockHitResult.miss(eye, forward, BlockPos.containing(eye)), null);
            }
            var hit = model.clip(start, finish);
            if (hit == null) {
                continue;
            }
            Vec3 worldPoint = eye.lerp(end, hit.fraction());
            double distance = eye.distanceToSqr(worldPoint);
            double reach = target.bonded == null ? player.entityInteractionRange() : player.blockInteractionRange();
            if (distance <= nearest) {
                nearest = distance;
                if (distance <= reach * reach) {
                    closest = new Contact(target, hit, localEye.lerp(localEnd, hit.fraction()), pose, partialTick);
                    selection = closest.selection();
                } else {
                    closest = null;
                    selection = BlockHitResult.miss(worldPoint, forward, BlockPos.containing(worldPoint));
                }
            }
        }
        return new Pick(selection, closest);
    }

    public static Point center(Point aimed, ImprintPattern pattern, double offsetRight, double offsetDown, boolean snap) {
        double right = aimed.u() + offsetRight;
        double down = aimed.v() + offsetDown;
        if (snap) {
            right = (Math.round(right * 16 - pattern.width() / 2d) + pattern.width() / 2d) / 16;
            down = (Math.round(down * 16 - pattern.height() / 2d) + pattern.height() / 2d) / 16;
        }
        return new Point(right, down);
    }

    private boolean permitted(Player player, Contact contact, ItemStack held) {
        var level = player.level();
        BlockPos pos = bonded == null ? BlockPos.containing(contact.position) : bonded.getBlockPos();
        return level.hasChunkAt(pos) && level.getWorldBorder().isWithinBounds(pos) && level.mayInteract(player, pos)
            && player.mayUseItemAt(pos, contact.face(), held);
    }

    public boolean canPlace(Player player, Contact contact, ItemStack held, Point center) {
        var pattern = ImprintPlacement.pattern(player, held);
        return pattern != null && validCenter(player, contact, held, center)
            && StickerSurface.of(entity.plasticraft$getGeometry()).touches(contact.plane(), center, pattern);
    }

    public List<EntitySticker.Patch> plan(Player player, Contact contact, ItemStack held, Point center) {
        var pattern = ImprintPlacement.pattern(player, held);
        if (pattern == null || !validCenter(player, contact, held, center)) {
            return List.of();
        }
        return StickerSurface.of(entity.plasticraft$getGeometry()).paint(contact.plane(), center, pattern);
    }

    private boolean validCenter(Player player, Contact contact, ItemStack held, Point center) {
        if (!isSticker(held) || !permitted(player, contact, held) || !Double.isFinite(center.u()) || !Double.isFinite(center.v())) {
            return false;
        }
        Vec3 position = contact.pose.world(contact.plane().point(center.u(), center.v()));
        var level = player.level();
        float partialTick = contact.partialTick();
        var space = InteractionSpace.at(level, contact.pose.position(), partialTick);
        Vec3 world = space.world(position);
        double reach = bonded == null ? player.entityInteractionRange() : player.blockInteractionRange();
        Vec3 eye = InteractionSpace.world(level, InteractionSpace.eye(player, partialTick), partialTick);
        if (!(eye.distanceToSqr(world) <= reach * reach)) {
            return false;
        }
        if (position.distanceToSqr(contact.position) > 1e-8) {
            var obstacle = trace(player, eye, world, partialTick).selection;
            if (eye.distanceTo(InteractionSpace.world(level, obstacle.getLocation(), partialTick)) + 1e-5 < eye.distanceTo(world)) {
                return false;
            }
        }
        return true;
    }

    public boolean use(Player player, InteractionHand hand, double offsetRight, double offsetDown, boolean snap) {
        return use(player, hand, offsetRight, offsetDown, snap, null);
    }

    public boolean use(Player player, InteractionHand hand, double offsetRight, double offsetDown, boolean snap, @Nullable Plane expected) {
        if (!player.isAlive() || player.isSpectator() || player.level().isClientSide() || !entity.isAlive()
            || !Double.isFinite(offsetRight) || !Double.isFinite(offsetDown)) {
            return false;
        }
        Contact contact = pick(player, player.getEyePosition(), player.getLookAngle(), 1).contact;
        ItemStack held = player.getItemInHand(hand);
        if (contact == null || !equals(contact.target) || expected != null && !expected.matches(contact.plane())
            || !permitted(player, contact, held)) {
            return false;
        }
        BlockPos pos = BlockPos.containing(contact.position);
        var level = player.level();
        List<EntitySticker> stickers;
        if (held.is(ItemTags.AXES)) {
            var sticker = contact.sticker();
            if (sticker == null) {
                return false;
            }
            stickers = entity.stickers().stream().filter(sheet -> !sheet.sheetId().equals(sticker.sheetId())).toList();
            held.hurtAndBreak(1, player, LivingEntity.getSlotForHand(hand));
            level.playSound(null, pos, SoundEvents.AXE_SCRAPE, SoundSource.BLOCKS, 1, 1);
            level.gameEvent(player, GameEvent.BLOCK_CHANGE, pos);
        } else {
            var pattern = ImprintPlacement.pattern(player, held);
            if (!isSticker(held) || pattern == null) {
                return false;
            }
            var center = center(contact.hit.point(), pattern, offsetRight, offsetDown, snap);
            var placed = plan(player, contact, held, center);
            if (placed.isEmpty()) {
                return false;
            }
            var material = PlasticMaterial.fromKey(PlasticItemData.getMaterial(held)).orElse(PlasticMaterial.UNIVERSAL);
            var sheet = new EntitySticker(UUID.randomUUID(), material, PlasticMeltColor.get(held), contact.plane(), placed);
            var old = entity.stickers();
            var surface = StickerSurface.of(entity.plasticraft$getGeometry());
            stickers = old.isEmpty() ? List.of(sheet)
                : StickerSurface.overpaint(old, sheet, surface.coverage(contact.plane(), center, pattern));
            held.consume(1, player);
            if (player instanceof ServerPlayer serverPlayer) {
                PlasticraftTriggers.APPLY_STICKER.get().trigger(serverPlayer);
            }
            level.playSound(null, pos, SoundEvents.ITEM_FRAME_PLACE, SoundSource.BLOCKS, 1, 1);
            level.gameEvent(player, GameEvent.BLOCK_PLACE, pos);
        }
        entity.setStickers(stickers);
        if (bonded != null) {
            bonded.captureCachedEntity(true);
        }
        return true;
    }
}
