package dev.anvilcraft.plasticraft.client.renderer;

import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.anvilcraft.lib.v2.cube.client.CubeSelection;
import dev.anvilcraft.plasticraft.AnvilcraftPlasticraft;
import dev.anvilcraft.plasticraft.block.UniversalPlasticShape;
import dev.anvilcraft.plasticraft.compat.sable.InteractionSpace;
import dev.anvilcraft.plasticraft.init.PlasticraftDataComponents;
import dev.anvilcraft.plasticraft.item.ImprintedSheetItem;
import dev.anvilcraft.plasticraft.molding.imprint.ImprintPattern;
import dev.anvilcraft.plasticraft.molding.imprint.ImprintPlacement;
import dev.anvilcraft.plasticraft.molding.imprint.ImprintTile;
import dev.anvilcraft.plasticraft.molding.imprint.ImprintedSurfaces;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.block.BlockModelShaper;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.FastColor.ARGB32;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.AddSectionGeometryEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.InputEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;

import static dev.anvilcraft.plasticraft.client.renderer.ImprintCorners.coordinate;

/** 将已贴图案烘焙进区块网格，手持物品的预览使用同一组像素坐标。 */
@EventBusSubscriber(modid = AnvilcraftPlasticraft.MOD_ID, value = Dist.CLIENT)
public final class ImprintedSurfaceRenderer {
    // 简易溜槽等模型略大于原版选框。绘制正面时越过这层微小偏差，命中和碰撞仍使用原平面。
    private static final double SURFACE_BIAS = 1d / 512;
    private static final Direction[] DIRECTIONS = Direction.values();
    private static final double WALLPAPER_COVER_BIAS = 1d / 8192;
    private static final ResourceLocation PIXEL =
        ResourceLocation.fromNamespaceAndPath(AnvilcraftPlasticraft.MOD_ID, "block/imprint_pixel");
    private static @Nullable Preview cached;
    private static final ImprintAim AIM = new ImprintAim();
    private static final EntityStickerAim ENTITY_AIM = new EntityStickerAim();

    private ImprintedSurfaceRenderer() {
    }

    public static void clearEntityAim() {
        ENTITY_AIM.clear();
        AIM.clear();
        cached = null;
    }

    @SubscribeEvent
    public static void addGeometry(AddSectionGeometryEvent event) {
        BlockPos origin = event.getSectionOrigin();
        ImprintedSurfaces data = ImprintedSurfaces.get(event.getLevel(), origin);
        if (data == null) {
            return;
        }
        var tiles = data.section(origin.getY());
        if (tiles.isEmpty()) {
            return;
        }
        var minecraft = Minecraft.getInstance();
        var atlas = minecraft.getTextureAtlas(InventoryMenu.BLOCK_ATLAS);
        var models = minecraft.getBlockRenderer().getBlockModelShaper();
        var ink = atlas.apply(PIXEL);
        var level = event.getLevel();
        var nearby = neighboringTiles(origin, tiles, edge -> ImprintedSurfaces.get(level, edge));
        event.addRenderer(context -> renderSection(origin, tiles, nearby, ink, atlas, models,
            context.getRegion(), context::getOrCreateChunkBuffer));
    }

    static void renderSection(BlockPos origin, List<ImprintTile> tiles, Map<BlockPos, List<ImprintTile>> nearby, TextureAtlasSprite ink,
                              Function<ResourceLocation, TextureAtlasSprite> materialSprites, BlockModelShaper models,
                              BlockAndTintGetter region, Function<RenderType, VertexConsumer> getBuffer) {
        var section = new ImprintCorners.Section(nearby);
        var occlusion = new ImprintOcclusion();
        Map<BlockPos, Host> hosts = new HashMap<>();
        Map<RenderType, VertexConsumer> layers = new HashMap<>();
        Function<RenderType, VertexConsumer> buffers = layer -> layers.computeIfAbsent(layer, getBuffer);
        Map<ResourceLocation, TextureAtlasSprite> materials = new HashMap<>();
        float[] shades = new float[DIRECTIONS.length];
        int[] tints = new int[DIRECTIONS.length];
        for (var side : DIRECTIONS) {
            shades[side.ordinal()] = region.getShade(side, true);
            tints[side.ordinal()] = shade(-1, shades[side.ordinal()]);
        }
        for (var tile : tiles) {
            var host = hosts.computeIfAbsent(tile.pos(), pos -> {
                var state = region.getBlockState(pos);
                boolean opaque = opaqueState(state, region, pos) && occlusion.opaque(models, pos, state);
                return new Host(Vec3.atLowerCornerOf(pos.subtract(origin)), lights(region, pos), opaque);
            });
            var material = materials.computeIfAbsent(tile.material().sprite(tile.color()), materialSprites);
            boolean hideBack = hidesBack(tile, host.opaque);
            renderTile(tile, host.offset, ink, material, section, buffers, host.lights, tints, shades[tile.face().ordinal()], hideBack);
        }
    }

    static Map<BlockPos, List<ImprintTile>> neighboringTiles(BlockPos origin, List<ImprintTile> tiles,
                                                            Function<BlockPos, @Nullable ImprintedSurfaces> lookup) {
        Map<BlockPos, List<ImprintTile>> neighbors = new HashMap<>();
        for (var tile : tiles) {
            neighbors.computeIfAbsent(tile.pos(), ignored -> new ArrayList<>()).add(tile);
        }
        Set<BlockPos> sections = new HashSet<>();
        for (var pos : neighbors.keySet()) {
            int x = pos.getX() - origin.getX();
            int y = pos.getY() - origin.getY();
            int z = pos.getZ() - origin.getZ();
            for (int dx = x == 0 ? -1 : 0; dx <= (x == 15 ? 1 : 0); dx++) {
                for (int dy = y == 0 ? -1 : 0; dy <= (y == 15 ? 1 : 0); dy++) {
                    for (int dz = z == 0 ? -1 : 0; dz <= (z == 15 ? 1 : 0); dz++) {
                        if (dx != 0 || dy != 0 || dz != 0) {
                            sections.add(origin.offset(dx * 16, dy * 16, dz * 16));
                        }
                    }
                }
            }
        }
        for (var edge : sections) {
            var neighbor = lookup.apply(edge);
            if (neighbor == null) {
                continue;
            }
            for (var tile : neighbor.section(edge.getY())) {
                var pos = tile.pos();
                if (inBorder(pos.getX() - origin.getX()) && inBorder(pos.getY() - origin.getY()) && inBorder(pos.getZ() - origin.getZ())) {
                    neighbors.computeIfAbsent(pos, ignored -> new ArrayList<>()).add(tile);
                }
            }
        }
        return neighbors;
    }

    private static boolean inBorder(int coordinate) {
        return coordinate >= -1 && coordinate <= 16;
    }

    static boolean opaqueState(BlockState state, BlockAndTintGetter region, BlockPos pos) {
        return state.isSolidRender(region, pos) && state.getRenderShape() == RenderShape.MODEL && !state.hasOffsetFunction();
    }

    static boolean hidesBack(ImprintTile tile, boolean opaqueHost) {
        return opaqueHost && !tile.wallpaper() && tile.depth() == 1;
    }

    private static int shade(int color, float shade) {
        return ARGB32.color(ARGB32.alpha(color), (int) (ARGB32.red(color) * shade),
            (int) (ARGB32.green(color) * shade), (int) (ARGB32.blue(color) * shade));
    }

    private static int maxLight(int a, int b) {
        return LightTexture.pack(Math.max(LightTexture.block(a), LightTexture.block(b)),
            Math.max(LightTexture.sky(a), LightTexture.sky(b)));
    }

    private record Host(Vec3 offset, int[] lights, boolean opaque) {
    }

    private static int[] lights(BlockAndTintGetter region, BlockPos pos) {
        int center = LevelRenderer.getLightColor(region, pos);
        int[] result = new int[DIRECTIONS.length];
        for (Direction side : DIRECTIONS) {
            result[side.ordinal()] = maxLight(center, LevelRenderer.getLightColor(region, pos.relative(side)));
        }
        return result;
    }

    static void renderTile(ImprintTile tile, Vec3 offset, TextureAtlasSprite ink, TextureAtlasSprite material,
                           ImprintCorners.Section section, Function<RenderType, VertexConsumer> buffers,
                           int[] lights, int[] tints, float frontShade, boolean hideBack) {
        Direction front = tile.face();
        float u = ink.getU(0.5f);
        float v = ink.getV(0.5f);
        int light = lights[front.ordinal()];
        var corners = section.at(tile.pos());
        drawInk(tile, section.visibleWallpaper(tile), corners, offset, buffers, SURFACE_BIAS, frontShade, light, u, v);
        drawInk(tile, section.coveredWallpaper(tile), corners, offset, buffers,
            SURFACE_BIAS - WALLPAPER_COVER_BIAS, frontShade, light, u, v);
        for (var edge : section.rim(tile)) {
            var buffer = buffers.apply(inkLayer(edge.color()));
            int tint = shade(edge.color(), frontShade);
            corners.emit(tile, edge, SURFACE_BIAS, face -> inkFace(buffer, face, offset, tint, u, v, light));
        }
        if (hideBack) {
            return;
        }
        var plastic = buffers.apply(tile.material().isTransparent() ? RenderType.translucent() : RenderType.solid());
        Direction back = front.getOpposite();
        double backDepth = tile.wallpaper() ? tile.backDepth() : tile.depth();
        for (var area : tile.coverageAreas()) {
            materialFace(plastic, material, back, corners(tile, area, backDepth), true, offset,
                tints[back.ordinal()], lights[back.ordinal()]);
        }
        if (tile.wallpaper()) {
            for (var edge : section.materialRim(tile)) {
                Direction side = edge.side().direction(front);
                materialFace(plastic, material, side, edge.wall(tile, tile.depth(), backDepth), false,
                    offset, tints[side.ordinal()], lights[side.ordinal()]);
            }
        }
    }

    private static void drawInk(ImprintTile tile, List<ImprintTile.Area> areas, ImprintCorners corners, Vec3 offset,
                                Function<RenderType, VertexConsumer> buffers, double bias, float shade,
                                int light, float u, float v) {
        for (var area : areas) {
            var buffer = buffers.apply(inkLayer(area.color()));
            int tint = shade(area.color(), shade);
            var face = corners(tile, area, tile.depth() + bias);
            if (corners.isUnsplitPixel(area)) {
                var normal = tile.face();
                for (var point : face) {
                    vertex(buffer, point, offset, tint, u, v, light, normal.getStepX(), normal.getStepY(), normal.getStepZ());
                }
            } else {
                corners.front(tile, face, bias, patch -> inkFace(buffer, patch, offset, tint, u, v, light));
            }
        }
    }

    private static RenderType inkLayer(int color) {
        return color >>> 24 == 255 ? RenderType.solid() : RenderType.translucent();
    }

    private static void inkFace(VertexConsumer buffer, Vec3[] corners, Vec3 offset, int tint, float u, float v, int light) {
        Vec3 normal = corners[1].subtract(corners[0]).cross(corners[2].subtract(corners[0])).normalize();
        for (Vec3 p : corners) {
            vertex(buffer, p, offset, tint, u, v, light, (float) normal.x, (float) normal.y, (float) normal.z);
        }
    }

    private static Vec3[] corners(ImprintTile tile, ImprintTile.Area area, double depth) {
        return new Vec3[]{tile.point(area.x(), area.y(), depth), tile.point(area.x(), area.endY(), depth),
            tile.point(area.endX(), area.endY(), depth), tile.point(area.endX(), area.y(), depth)};
    }

    private static void materialFace(VertexConsumer buffer, TextureAtlasSprite sprite, Direction face, Vec3[] corners, boolean reverse,
                                     Vec3 offset, int tint, int light) {
        var layout = UniversalPlasticShape.TEXTURE_LAYOUT;
        var region = UniversalPlasticShape.uv(face);
        for (int i = 0; i < corners.length; i++) {
            Vec3 p = corners[reverse ? corners.length - 1 - i : i];
            double u = switch (face) {
                case NORTH -> 1 - p.x;
                case EAST -> 1 - p.z;
                case WEST -> p.z;
                default -> p.x;
            };
            double v = switch (face) {
                case UP -> p.z;
                case DOWN -> 1 - p.z;
                default -> 1 - p.y;
            };
            float atlasU = (float) ((region.x() + Math.clamp(u, 0, 1) * region.width()) / layout.atlasWidth());
            float atlasV = (float) ((region.y() + Math.clamp(v, 0, 1) * region.height()) / layout.atlasHeight());
            vertex(buffer, p, offset, tint, sprite.getU(atlasU), sprite.getV(atlasV), light,
                face.getStepX(), face.getStepY(), face.getStepZ());
        }
    }

    private static void vertex(VertexConsumer buffer, Vec3 p, Vec3 offset, int tint, float u, float v, int light,
        float nx, float ny, float nz) {
        buffer.addVertex(coordinate(p.x, offset.x), coordinate(p.y, offset.y), coordinate(p.z, offset.z),
            tint, u, v, 0, light, nx, ny, nz);
    }

    private static @Nullable UseOnContext aim(Minecraft minecraft) {
        var player = minecraft.player;
        if (player == null || player.isSpectator() || minecraft.screen != null || !minecraft.isWindowActive()) {
            clearEntityAim();
            return null;
        }
        InteractionHand hand = player.getMainHandItem().getItem() instanceof ImprintedSheetItem
            ? InteractionHand.MAIN_HAND : InteractionHand.OFF_HAND;
        var stack = player.getItemInHand(hand);
        var pattern = stack.get(PlasticraftDataComponents.IMPRINT_PATTERN.get());
        if (!(stack.getItem() instanceof ImprintedSheetItem) || pattern == null) {
            clearEntityAim();
            return null;
        }
        if (stack.getItem() instanceof ImprintedSheetItem sheet && !sheet.wallpaper()) {
            var contact = ENTITY_AIM.resolve(minecraft, hand);
            if (contact != null || EntityStickerAim.plasticHit(minecraft)) {
                AIM.clear();
                return null;
            }
        } else {
            ENTITY_AIM.clear();
        }
        BlockHitResult pointed = minecraft.hitResult instanceof BlockHitResult block
            && block.getType() == HitResult.Type.BLOCK
            ? block : null;
        AIM.select(player.level(), hand, player.getInventory().selected, stack);
        float partialTick = minecraft.getTimer().getGameTimeDeltaPartialTick(true);
        BlockHitResult hit = AIM.resolve(pointed, pattern, Screen.hasAltDown(), Screen.hasControlDown(),
            InteractionSpace.eye(player, partialTick), player.getViewVector(partialTick), player.blockInteractionRange(), partialTick);
        return hit == null ? null : new UseOnContext(player, hand, hit);
    }

    @SubscribeEvent
    public static void tick(ClientTickEvent.Post event) {
        aim(Minecraft.getInstance());
    }

    @SubscribeEvent
    public static void key(InputEvent.Key event) {
        if (event.getKey() == InputConstants.KEY_LALT || event.getKey() == InputConstants.KEY_RALT
            || event.getKey() == InputConstants.KEY_LCONTROL || event.getKey() == InputConstants.KEY_RCONTROL) {
            aim(Minecraft.getInstance());
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void useAimedPosition(InputEvent.InteractionKeyMappingTriggered event) {
        if (!event.isUseItem()) {
            return;
        }
        var minecraft = Minecraft.getInstance();
        if (ENTITY_AIM.use(minecraft, event)) {
            return;
        }
        var context = aim(minecraft);
        var player = minecraft.player;
        if (context == null || context.getHand() != event.getHand() || player == null || minecraft.gameMode == null) {
            return;
        }
        final boolean swing = event.shouldSwingHand();
        event.setCanceled(true);
        event.setSwingHand(false);
        if (!canReachTarget(player, context)) {
            return;
        }
        var hit = new BlockHitResult(context.getClickLocation(), context.getClickedFace(), context.getClickedPos(), context.isInside());
        // 复用原版方块交互包，服务器仍以当前手持物、距离及世界形状决定是否放置。
        var result = minecraft.gameMode.useItemOn(player, context.getHand(), hit);
        if (swing && result.shouldSwing()) {
            player.swing(context.getHand());
        }
    }

    private static boolean canReachTarget(Player player, UseOnContext context) {
        double reach = player.blockInteractionRange();
        float partialTick = Minecraft.getInstance().getTimer().getGameTimeDeltaPartialTick(true);
        Vec3 eye = InteractionSpace.world(player.level(), InteractionSpace.eye(player, partialTick), partialTick);
        Vec3 target = InteractionSpace.world(player.level(), context.getClickLocation(), partialTick);
        double distance = eye.distanceTo(target);
        if (distance > reach || !(player.level() instanceof ClientLevel level) || !level.hasChunkAt(context.getClickedPos())) {
            return false;
        }
        Vec3 end = target.add(target.subtract(eye).normalize().scale(0.0001));
        for (var space : InteractionSpace.intersecting(level, new AABB(eye, end).inflate(0.0001), partialTick)) {
            var ray = new ClipContext(space.local(eye), space.local(end), ClipContext.Block.OUTLINE, ClipContext.Fluid.NONE, player);
            boolean blocked = BlockGetter.traverseBlocks(ray.getFrom(), ray.getTo(), level, (world, pos) -> {
                var obstacle = clipTarget(world, pos, ray, partialTick);
                if (obstacle != null && eye.distanceTo(space.world(obstacle.getLocation())) + 0.0001 < distance) {
                    return Boolean.TRUE;
                }
                return null;
            }, world -> Boolean.FALSE);
            if (blocked) {
                return false;
            }
        }
        return true;
    }

    private static @Nullable BlockHitResult clipTarget(ClientLevel level, BlockPos pos, ClipContext ray, float partialTick) {
        var state = level.getBlockState(pos);
        var model = CubeSelection.target(level, pos, state, partialTick);
        if (model == null) {
            return level.clipWithInteractionOverride(ray.getFrom(), ray.getTo(), pos, ray.getBlockShape(state, level, pos), state);
        }
        var closest = model.clip(pos, ray.getFrom(), ray.getTo());
        var surfaces = ImprintedSurfaces.get(level, pos);
        if (surfaces != null) {
            for (var tile : surfaces.tilesAt(pos)) {
                if (!tile.wallpaper()) {
                    continue;
                }
                var hit = tile.selectionShape().clip(ray.getFrom(), ray.getTo(), pos);
                if (hit != null && (closest == null
                    || ray.getFrom().distanceToSqr(hit.getLocation()) < ray.getFrom().distanceToSqr(closest.getLocation()))) {
                    closest = hit;
                }
            }
        }
        return closest;
    }

    @SubscribeEvent
    public static void renderPreview(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_TRANSLUCENT_BLOCKS) {
            return;
        }
        var minecraft = Minecraft.getInstance();
        var buffers = minecraft.renderBuffers().bufferSource();
        var pose = event.getPoseStack();
        if (!minecraft.options.hideGui && EntityStickerAim.plasticHit(minecraft)
            && ENTITY_AIM.preview(minecraft, event.getCamera().getPosition(), pose, buffers)) {
            buffers.endBatch(RenderType.lines());
            cached = null;
            return;
        }
        var context = aim(minecraft);
        if (context == null || minecraft.level == null || minecraft.options.hideGui || minecraft.player == null) {
            cached = null;
            return;
        }
        var stack = context.getItemInHand();
        var pattern = stack.get(PlasticraftDataComponents.IMPRINT_PATTERN.get());
        if (pattern == null || !(stack.getItem() instanceof ImprintedSheetItem item)) {
            return;
        }
        var frame = ImprintPlacement.frame(context, pattern);
        ClientLevel level = minecraft.level;
        long tick = level.getGameTime();
        if (cached == null || cached.level != level || cached.tick != tick || cached.pattern != pattern || cached.item != item
            || !cached.frame.equals(frame)) {
            cached = new Preview(level, tick, frame, pattern, item,
                canReachTarget(minecraft.player, context) && ImprintPlacement.canPlace(context));
        }
        int color = cached.valid ? 0xFF85EBAB : 0xFFEC5951;
        VertexConsumer lines = buffers.getBuffer(RenderType.lines());
        Vec3 origin = Vec3.atLowerCornerOf(frame.pos());
        float partialTick = event.getPartialTick().getGameTimeDeltaPartialTick(true);
        var space = InteractionSpace.at(level, origin, partialTick);
        double endX = frame.x() + pattern.width();
        double endY = frame.y() + pattern.height();
        double depth = frame.depth() + SURFACE_BIAS;
        Vec3 a = ImprintTile.point(frame.face(), frame.x(), frame.y(), depth);
        Vec3 b = ImprintTile.point(frame.face(), frame.x(), endY, depth);
        Vec3 c = ImprintTile.point(frame.face(), endX, endY, depth);
        Vec3 d = ImprintTile.point(frame.face(), endX, frame.y(), depth);
        pose.pushPose();
        try {
            pose.mulPose(space.model(origin, event.getCamera().getPosition()));
            line(pose.last(), lines, a, b, color);
            line(pose.last(), lines, b, c, color);
            line(pose.last(), lines, c, d, color);
            line(pose.last(), lines, d, a, color);
        } finally {
            pose.popPose();
        }
        buffers.endBatch(RenderType.lines());
    }

    private static void line(PoseStack.Pose pose, VertexConsumer lines, Vec3 a, Vec3 b, int color) {
        Vec3 normal = b.subtract(a).normalize();
        lines.addVertex(pose, (float) a.x, (float) a.y, (float) a.z).setColor(color)
            .setNormal(pose, (float) normal.x, (float) normal.y, (float) normal.z);
        lines.addVertex(pose, (float) b.x, (float) b.y, (float) b.z).setColor(color)
            .setNormal(pose, (float) normal.x, (float) normal.y, (float) normal.z);
    }

    private record Preview(ClientLevel level, long tick, ImprintPlacement.Frame frame, ImprintPattern pattern,
                           ImprintedSheetItem item, boolean valid) {
    }
}
